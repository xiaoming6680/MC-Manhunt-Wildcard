package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.Reach;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Airdrop: a hunter far from every runner receives an airdrop beacon at an interval (at most one held). Using it
 * picks safe ground 40 to 70 blocks from the nearest runner in the same dimension and drops the hunter there after a
 * short delay. The runners near that spot are warned and see the landing point on their compass rail.
 *
 * <p>The beacon is the mod's own item ({@link WildcardItems}) and a card item ({@link CardItems}): it cannot be
 * stored, and every copy is taken back when the card ends. Hunters already within the landing ring cannot use it, since it would not bring them closer.</p>
 *
 * <p>The hunter sees the time to landing under the wildcard card, and so does every warned runner, for the soonest
 * drop coming at them (a countdown meter), refreshed every second; a hunter whose client cannot show it is told the
 * delay in the action bar.</p>
 */
public class AirdropRule implements WildcardRule {
    public static final String CARD_ID = "airdrop";
    /** Runners this close to a landing spot are warned, besides the targeted runner. */
    private static final double WARN_RADIUS = 128.0;
    /** The landing mark stays on the rail this long after the hunter lands. */
    private static final int MARK_AFTER_LANDING_TICKS = 100;
    private final List<Drop> drops = new ArrayList<>();
    private int ticks;

    private static final class Drop {
        final UUID hunter;
        final UUID runner;
        final ResourceKey<Level> dimension;
        BlockPos spot;
        final int landAt;
        /** The delay it was launched with, for the countdown's length. */
        final int delay;
        /** The runners told of it, who see its countdown. */
        final Set<UUID> warned = new HashSet<>();
        boolean landed;

        Drop(UUID hunter, UUID runner, ResourceKey<Level> dimension, BlockPos spot, int landAt, int delay) {
            this.hunter = hunter;
            this.runner = runner;
            this.dimension = dimension;
            this.spot = spot;
            this.landAt = landAt;
            this.delay = delay;
        }
    }

    /** A beacon whose tooltip gives the delay and the landing ring of {@code config}. */
    public static ItemStack beacon(ModConfig config) {
        ItemStack stack = WildcardItems.create(WildcardItems.AIRDROP_BEACON, HunterWildcardText.translatable(
                "item.card.airdrop_beacon.lore", config.airdropDelaySeconds, config.airdropMinBlocks, config.airdropMaxBlocks));
        return CardItems.tag(stack, CARD_ID);
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        drops.clear();
        grant(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (ticks % ModConfig.ticksOf(context.getConfig().airdropIntervalSeconds) == 0) {
            grant(context);
        }
        land(context);
        if (ticks % 10 == 0) {
            sendHints(context);
        }
        if (ticks % 20 == 0) {
            syncMeters(context);
        }
    }

    @Override
    public void onItemUse(GameContext context, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (!CardItems.isCardItem(stack, CARD_ID) || !context.getTeamManager().isHunter(player)) {
            return;
        }
        for (Drop drop : drops) {
            if (drop.hunter.equals(player.getUUID()) && !drop.landed) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.busy"), true);
                return;
            }
        }
        ModConfig config = context.getConfig();
        ServerPlayer target = nearestSameDimension(player, context.getActiveRunners());
        if (target == null) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.no_target"), true);
            return;
        }
        if (Reach.flat(player, target) <= config.airdropMaxBlocks) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.too_close"), true);
            return;
        }
        BlockPos spot = Landings.ring(target.level(), target.position(), config.airdropMinBlocks, config.airdropMaxBlocks,
                context.getRandom());
        if (spot == null) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.no_spot"), true);
            return;
        }
        stack.shrink(1);
        int delay = ModConfig.ticksOf(config.airdropDelaySeconds);
        Drop drop = new Drop(player.getUUID(), target.getUUID(), target.level().dimension(), spot, ticks + delay, delay);
        drops.add(drop);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 1.0F, 0.8F);
        for (ServerPlayer runner : context.getActiveRunners()) {
            if (runner == target || runner.level() == target.level()
                    && runner.position().distanceTo(Vec3.atBottomCenterOf(spot)) <= WARN_RADIUS) {
                runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.warning", player.getName())
                        .withStyle(ChatFormatting.RED), false);
                PlayerSounds.cue(runner, SoundEvents.NOTE_BLOCK_BELL, 1.0F, 0.6F);
                drop.warned.add(runner.getUUID());
            }
        }
        sendHints(context);
        if (delay == 0) {
            land(context);
        }
        if (!syncMeter(player)) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.pending", config.airdropDelaySeconds), true);
        }
        for (UUID runner : drop.warned) {
            ServerPlayer warned = context.getServer().getPlayerList().getPlayer(runner);
            if (warned != null) {
                syncMeter(warned);
            }
        }
    }

    private void syncMeters(GameContext context) {
        for (ServerPlayer player : context.getParticipants()) {
            syncMeter(player);
        }
    }

    /**
     * The time to the soonest drop still in the air for this player: their own, or one they were warned of. Folds the
     * meter when there is none; false when the player's client cannot show it.
     */
    private boolean syncMeter(ServerPlayer player) {
        UUID id = player.getUUID();
        Drop soonest = null;
        for (Drop drop : drops) {
            if (!drop.landed && (drop.hunter.equals(id) || drop.warned.contains(id))
                    && (soonest == null || drop.landAt < soonest.landAt)) {
                soonest = drop;
            }
        }
        if (soonest == null) {
            return HunterWildcardPackets.sendCardMeter(player, WildcardIds.AIRDROP, HunterWildcardPackets.COUNTDOWN_NEXT, 1, 0, 1, false);
        }
        int phase = soonest.hunter.equals(id) ? HunterWildcardPackets.COUNTDOWN_NEXT : HunterWildcardPackets.COUNTDOWN_INCOMING;
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.AIRDROP, phase, 1, soonest.landAt - ticks, soonest.delay, true);
    }

    @Override
    public void onItemDropped(GameContext context, ServerPlayer player, ItemEntity item) {
        if (CardItems.isCardItem(item.getItem(), CARD_ID)) {
            item.discard();
        }
    }

    @Override
    public void onPlayerDeath(GameContext context, ServerPlayer player) {
        if (drops.removeIf(drop -> drop.hunter.equals(player.getUUID()) && !drop.landed)) {
            syncMeters(context);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, CARD_ID);
        drops.removeIf(drop -> drop.hunter.equals(player.getUUID()));
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        drops.clear();
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.AIRDROP);
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, CARD_ID);
            CardHintsPayload.clear(player);
        }
    }

    /** True when this hunter is far enough from every runner to be handed a beacon. */
    public static boolean eligible(ServerPlayer hunter, List<ServerPlayer> runners, ModConfig config) {
        if (runners.isEmpty() || Reach.nearest(hunter, runners) <= config.airdropTriggerBlocks) {
            return false;
        }
        ServerPlayer sameDimension = nearestSameDimension(hunter, runners);
        return sameDimension == null || Reach.flat(hunter, sameDimension) > config.airdropMaxBlocks;
    }

    private void grant(GameContext context) {
        List<ServerPlayer> runners = context.getActiveRunners();
        for (ServerPlayer hunter : context.getActiveHunters()) {
            if (eligible(hunter, runners, context.getConfig()) && count(hunter) == 0) {
                hunter.getInventory().placeItemBackInInventory(beacon(context.getConfig()));
                hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.granted"), false);
            }
        }
    }

    private void land(GameContext context) {
        MinecraftServer server = context.getServer();
        Random random = context.getRandom();
        ModConfig config = context.getConfig();
        boolean landedNow = false;
        for (Iterator<Drop> it = drops.iterator(); it.hasNext(); ) {
            Drop drop = it.next();
            if (drop.landed) {
                if (ticks - drop.landAt > MARK_AFTER_LANDING_TICKS) {
                    it.remove();
                }
                continue;
            }
            if (ticks < drop.landAt) {
                continue;
            }
            drop.landed = true;
            landedNow = true;
            ServerPlayer hunter = server.getPlayerList().getPlayer(drop.hunter);
            ServerLevel world = server.getLevel(drop.dimension);
            if (hunter == null || world == null || !GameContext.isInField(hunter)) {
                it.remove();
                continue;
            }
            if (!SafeSpots.isSafeStanding(world, drop.spot)) {
                ServerPlayer runner = server.getPlayerList().getPlayer(drop.runner);
                Vec3 center = runner != null && runner.level() == world ? runner.position() : Vec3.atBottomCenterOf(drop.spot);
                drop.spot = Landings.ring(world, center, config.airdropMinBlocks, config.airdropMaxBlocks, random);
                if (drop.spot == null) {
                    hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.no_spot"), true);
                    hunter.getInventory().placeItemBackInInventory(beacon(config));
                    it.remove();
                    continue;
                }
            }
            Landings.teleport(hunter, world, drop.spot);
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.airdrop.landed"), true);
        }
        if (landedNow) {
            syncMeters(context);
        }
    }

    private void sendHints(GameContext context) {
        for (ServerPlayer runner : context.getActiveRunners()) {
            List<CardHintsPayload.Mark> marks = new ArrayList<>();
            for (Drop drop : drops) {
                if (drop.spot != null && drop.dimension == runner.level().dimension()) {
                    marks.add(new CardHintsPayload.Mark(CardHintsPayload.AIRDROP, drop.dimension.identifier().toString(),
                            drop.spot.getX(), drop.spot.getZ(), ""));
                }
            }
            CardHintsPayload.send(runner, marks, "");
        }
    }

    private static ServerPlayer nearestSameDimension(ServerPlayer hunter, List<ServerPlayer> runners) {
        ServerPlayer best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ServerPlayer runner : runners) {
            double distance = Reach.flat(hunter, runner);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = runner;
            }
        }
        return best;
    }

    private static int count(ServerPlayer player) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (CardItems.isCardItem(inventory.getItem(slot), CARD_ID)) {
                count += inventory.getItem(slot).getCount();
            }
        }
        return count;
    }
}
