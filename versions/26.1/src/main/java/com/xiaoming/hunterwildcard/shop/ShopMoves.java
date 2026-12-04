package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.respawn.RespawnManager;
import com.xiaoming.hunterwildcard.respawn.RespawnSpotFinder;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/**
 * The offers that move players (server side): the runners' Evac and Recall, the hunters' Raid.
 *
 * <ul>
 *   <li>Evac: after {@link #EVAC_CHANNEL_TICKS} of channelling, the runner lands on safe ground
 *       {@link #EVAC_MIN}–{@link #EVAC_MAX} blocks away in the same dimension, away from the hunters.</li>
 *   <li>Recall: after {@link #RECALL_CHANNEL_TICKS} of channelling, a teammate who is out comes back next to the
 *       runner with one life; each runner can be recalled once per round. Everyone is told.</li>
 *   <li>Damage breaks a channel; the item is used up only when the channel completes.</li>
 *   <li>Raid: the chosen runner is warned {@link #RAID_WARNING_TICKS} ahead, then the hunter lands about
 *       {@link #RAID_DISTANCE} blocks from them. The runner must be in the hunter's dimension when the Raid starts and
 *       when it lands; otherwise the hunter gets the item back.</li>
 * </ul>
 */
final class ShopMoves {
    static final int EVAC_CHANNEL_TICKS = 2 * 20;
    static final int EVAC_MIN = 300;
    static final int EVAC_MAX = 500;
    static final int RECALL_CHANNEL_TICKS = 3 * 20;
    static final int RAID_WARNING_TICKS = 5 * 20;
    static final int RAID_DISTANCE = 60;
    /** Evac keeps at least this far from every hunter when it can. */
    private static final int EVAC_HUNTER_CLEARANCE = 96;

    /** A channel: {@code target} is the teammate a Recall brings back (null for Evac). */
    private record Channel(String offer, Item item, int startTick, int endTick, UUID target) {
    }

    private record Raid(UUID runner, int startTick, int endTick) {
    }

    private final Map<UUID, Channel> channels = new HashMap<>();
    /** Hunter -> their Raid in progress. */
    private final Map<UUID, Raid> raids = new HashMap<>();
    /** Runners who were recalled this round. */
    private final Set<UUID> recalled = new HashSet<>();

    void reset() {
        channels.clear();
        raids.clear();
        recalled.clear();
    }

    boolean busy(ServerPlayer player) {
        return channels.containsKey(player.getUUID()) || raids.containsKey(player.getUUID());
    }

    boolean wasRecalled(UUID runner) {
        return recalled.contains(runner);
    }

    // ---------------------------------------------------------------- channels

    ShopEffects.Use startEvac(GameContext context, ServerPlayer runner) {
        return startChannel(context, runner, "evac", ShopItems.EVAC, EVAC_CHANNEL_TICKS, null);
    }

    ShopEffects.Use startRecall(GameContext context, ServerPlayer runner, ServerPlayer target) {
        return startChannel(context, runner, "recall", ShopItems.RECALL, RECALL_CHANNEL_TICKS, target.getUUID());
    }

    private ShopEffects.Use startChannel(GameContext context, ServerPlayer player, String offer, Item item, int ticks, UUID target) {
        if (busy(player)) {
            return ShopEffects.Use.fail("shop.error.busy");
        }
        int now = context.getServer().getTickCount();
        channels.put(player.getUUID(), new Channel(offer, item, now, now + ticks, target));
        ShopEffects.play(player, SoundEvents.BEACON_AMBIENT, 1.6F);
        player.sendSystemMessage(HunterWildcardText.translatable("shop.notice.channel.start", offerName(offer), ticks / 20)
                .withStyle(ChatFormatting.AQUA), true);
        return ShopEffects.Use.STARTED;
    }

    private static Component offerName(String offer) {
        return Component.translatable(ShopCatalog.get(offer).nameKey());
    }

    /** The player took damage: their channel breaks and they keep the item. */
    void interrupt(ServerPlayer player) {
        Channel channel = channels.remove(player.getUUID());
        if (channel != null) {
            ShopEffects.play(player, SoundEvents.BEACON_DEACTIVATE, 1.2F);
            player.sendSystemMessage(HunterWildcardText.translatable("shop.notice.channel.broken", offerName(channel.offer()))
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    private void tickChannels(GameContext context, RespawnManager respawns, long round, int now) {
        Iterator<Map.Entry<UUID, Channel>> it = channels.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Channel> entry = it.next();
            Channel channel = entry.getValue();
            ServerPlayer player = context.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || !GameContext.isInField(player)) {
                it.remove();
                continue;
            }
            if (now % 5 == 0) {
                player.level().sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.5, 0.8, 0.5, 0.4);
            }
            if (now < channel.endTick()) {
                continue;
            }
            it.remove();
            if (channel.target() == null) {
                completeEvac(context, player, round);
            } else {
                completeRecall(context, respawns, player, channel.target(), round);
            }
        }
    }

    private void completeEvac(GameContext context, ServerPlayer runner, long round) {
        ServerLevel level = runner.level();
        BlockPos spot = RespawnSpotFinder.find(level, runner.position(), EVAC_MIN, EVAC_MAX, context.getHunters(),
                EVAC_HUNTER_CLEARANCE, context.getRandom());
        if (spot == null) {
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.error.evac_no_ground").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!ShopItems.takeOne(runner, ShopItems.EVAC, round)) {
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.error.item_gone").withStyle(ChatFormatting.RED), true);
            return;
        }
        Vec3 from = runner.position();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1.0, from.z, 60, 0.4, 1.0, 0.4, 0.1);
        teleport(runner, level, spot);
        ShopEffects.play(runner, SoundEvents.PLAYER_TELEPORT, 1.0F);
        for (ServerPlayer teammate : context.getRunners()) {
            HunterWildcardPackets.sendHudFeedback(teammate, HunterWildcardText.spec("shop.notice.evac.title"),
                    HunterWildcardText.spec("shop.notice.evac.line", PlayerUtil.displayNameSpec(runner),
                            PlayerUtil.roundDistance(from.distanceTo(runner.position()))), "", "runner");
        }
    }

    private void completeRecall(GameContext context, RespawnManager respawns, ServerPlayer runner, UUID targetId, long round) {
        ServerPlayer target = context.getServer().getPlayerList().getPlayer(targetId);
        if (target == null || !respawns.isOut(target) || recalled.contains(targetId)) {
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.error.recall_gone").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!ShopItems.takeOne(runner, ShopItems.RECALL, round)) {
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.error.item_gone").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!respawns.recall(context, target, runner)) {
            ShopItems.giveBack(runner, ShopItems.RECALL, round);
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.error.recall_gone").withStyle(ChatFormatting.RED), true);
            return;
        }
        recalled.add(targetId);
        runner.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, runner.getX(), runner.getY() + 1.0, runner.getZ(), 40, 0.6, 1.0, 0.6, 0.3);
        ShopEffects.play(runner, SoundEvents.TOTEM_USE, 1.0F);
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.recall.title"),
                HunterWildcardText.spec("shop.notice.recall.line", PlayerUtil.displayNameSpec(runner), PlayerUtil.displayNameSpec(target)),
                HunterWildcardText.spec("shop.notice.recall.lives"), "runner");
    }

    // ---------------------------------------------------------------- Raid

    /** Starts a Raid on {@code runner}; the caller has checked the runner is a target and takes the item on success. */
    ShopEffects.Use startRaid(GameContext context, ServerPlayer hunter, ServerPlayer runner) {
        if (busy(hunter)) {
            return ShopEffects.Use.fail("shop.error.busy");
        }
        if (runner.level() != hunter.level()) {
            return ShopEffects.Use.fail("shop.error.raid_dimension", PlayerUtil.displayNameSpec(runner));
        }
        int now = context.getServer().getTickCount();
        raids.put(hunter.getUUID(), new Raid(runner.getUUID(), now, now + RAID_WARNING_TICKS));
        HunterWildcardPackets.sendHudFeedback(runner, HunterWildcardText.spec("shop.notice.raid.warning_title"),
                HunterWildcardText.spec("shop.notice.raid.warning", PlayerUtil.displayNameSpec(hunter), RAID_WARNING_TICKS / 20), "", "hunter");
        ShopEffects.play(runner, SoundEvents.RAID_HORN.value(), 1.2F);
        hunter.sendSystemMessage(HunterWildcardText.translatable("shop.notice.raid.started", PlayerUtil.displayNameText(runner),
                RAID_WARNING_TICKS / 20).withStyle(ChatFormatting.GOLD), true);
        ShopEffects.play(hunter, SoundEvents.EVOKER_PREPARE_SUMMON, 1.0F);
        return ShopEffects.Use.DONE;
    }

    private void tickRaids(GameContext context, long round, int now) {
        Iterator<Map.Entry<UUID, Raid>> it = raids.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Raid> entry = it.next();
            Raid raid = entry.getValue();
            if (now < raid.endTick()) {
                continue;
            }
            it.remove();
            ServerPlayer hunter = context.getServer().getPlayerList().getPlayer(entry.getKey());
            ServerPlayer runner = context.getServer().getPlayerList().getPlayer(raid.runner());
            if (hunter == null) {
                continue;
            }
            if (!GameContext.isInField(hunter) || runner == null || !GameContext.isInField(runner) || runner.level() != hunter.level()) {
                ShopItems.giveBack(hunter, ShopItems.RAID, round);
                hunter.sendSystemMessage(HunterWildcardText.translatable("shop.error.raid_cancelled").withStyle(ChatFormatting.RED), true);
                continue;
            }
            ServerLevel level = runner.level();
            BlockPos spot = RespawnSpotFinder.find(level, runner.position(), RAID_DISTANCE - 5, RAID_DISTANCE + 5, List.of(), 0.0,
                    context.getRandom());
            if (spot == null) {
                ShopItems.giveBack(hunter, ShopItems.RAID, round);
                hunter.sendSystemMessage(HunterWildcardText.translatable("shop.error.raid_no_ground").withStyle(ChatFormatting.RED), true);
                continue;
            }
            Vec3 from = hunter.position();
            hunter.level().sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1.0, from.z, 60, 0.4, 1.0, 0.4, 0.1);
            teleport(hunter, level, spot);
            ShopEffects.play(hunter, SoundEvents.PLAYER_TELEPORT, 0.8F);
            HunterWildcardPackets.sendHudFeedback(runner, HunterWildcardText.spec("shop.notice.raid.landed_title"),
                    HunterWildcardText.spec("shop.notice.raid.landed", PlayerUtil.displayNameSpec(hunter), RAID_DISTANCE), "", "hunter");
        }
    }

    private static void teleport(ServerPlayer player, ServerLevel level, BlockPos spot) {
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.<Relative>of(), player.getYRot(), player.getXRot(), true);
        player.fallDistance = 0.0;
    }

    void tick(GameContext context, RespawnManager respawns, long round) {
        int now = context.getServer().getTickCount();
        tickChannels(context, respawns, round, now);
        tickRaids(context, round, now);
    }

    /** This player's HUD rows of these offers. */
    void bars(GameContext context, ServerPlayer player, int now, List<ShopPayloads.Bar> out) {
        Channel channel = channels.get(player.getUUID());
        if (channel != null) {
            ServerPlayer target = channel.target() == null ? null : context.getServer().getPlayerList().getPlayer(channel.target());
            out.add(new ShopPayloads.Bar(channel.offer(), ShopPayloads.State.CHANNEL, channel.endTick() - now,
                    channel.endTick() - channel.startTick(), target == null ? "" : PlayerUtil.displayNameSpec(target)));
        }
        Raid own = raids.get(player.getUUID());
        if (own != null) {
            ServerPlayer runner = context.getServer().getPlayerList().getPlayer(own.runner());
            out.add(new ShopPayloads.Bar("raid", ShopPayloads.State.TIMER, own.endTick() - now, own.endTick() - own.startTick(),
                    runner == null ? "" : PlayerUtil.displayNameSpec(runner)));
        }
        for (Map.Entry<UUID, Raid> entry : raids.entrySet()) {
            Raid raid = entry.getValue();
            if (raid.runner().equals(player.getUUID())) {
                ServerPlayer hunter = context.getServer().getPlayerList().getPlayer(entry.getKey());
                out.add(new ShopPayloads.Bar("raid", ShopPayloads.State.WARNING, raid.endTick() - now, raid.endTick() - raid.startTick(),
                        hunter == null ? "" : PlayerUtil.displayNameSpec(hunter)));
            }
        }
    }
}
