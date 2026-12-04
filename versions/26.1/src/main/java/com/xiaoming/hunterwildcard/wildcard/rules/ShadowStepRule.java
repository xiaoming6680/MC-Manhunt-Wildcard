package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.fx.WorldFx;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.FxBurstPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 「移形换影」 (encounter deck): land a hit on another player of the fight and they blink to a safe spot 6 to 16 blocks away; you hit an afterimage. In 2.0 this
 * card also replaces the former hurt-teleport card. At 2 to 8 blocks the attacker was still within reach after a
 * step or two, so a blink bought almost no distance.
 *
 * <p>Each player holds {@link #MAX_CHARGES} blinks and gets one back every {@link #RECHARGE_TICKS}. With only a short
 * cooldown a player could not be hit at all for the whole card; now steady pressure gets through.</p>
 *
 * <p>Each player sees their blinks under the wildcard card (a card meter), sent when they change and once a second; a
 * client without it is told in the action bar.</p>
 */
public class ShadowStepRule implements WildcardRule {
    private static final int STEP_COOLDOWN_TICKS = 10;
    private static final int MAX_CHARGES = 3;
    private static final int RECHARGE_TICKS = 20 * 20;
    /** Blocks searched up and down the target column for a safe spot. */
    private static final int VERTICAL_SEARCH = 8;
    /** Horizontal range of a blink, in blocks from where the player stood. */
    public static final double MIN_DISTANCE = 6.0;
    public static final double MAX_DISTANCE = 16.0;
    private static final int SYNC_INTERVAL_TICKS = 20;

    private final Map<UUID, Integer> lastStepTick = new HashMap<>();
    private final Map<UUID, Integer> charges = new HashMap<>();
    /** Tick at which a player missing a charge gets the next one back. */
    private final Map<UUID, Integer> rechargeAt = new HashMap<>();
    private int ticks;

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        lastStepTick.clear();
        charges.clear();
        rechargeAt.clear();
        context.getParticipants().forEach(this::sync);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        List<UUID> recharged = new ArrayList<>();
        rechargeAt.entrySet().removeIf(entry -> {
            if (ticks < entry.getValue()) {
                return false;
            }
            int now = Math.min(MAX_CHARGES, charges.getOrDefault(entry.getKey(), MAX_CHARGES) + 1);
            charges.put(entry.getKey(), now);
            recharged.add(entry.getKey());
            if (now < MAX_CHARGES) {
                entry.setValue(ticks + RECHARGE_TICKS);
                return false;
            }
            return true;
        });
        for (UUID id : recharged) {
            ServerPlayer player = context.getServer().getPlayerList().getPlayer(id);
            if (player != null && !sync(player)) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.recharged", charges.get(id), MAX_CHARGES), true);
            }
        }
        if (ticks % SYNC_INTERVAL_TICKS == 0) {
            context.getParticipants().forEach(this::sync);
        }
    }

    /**
     * The blink happens before the hit lands: when the target gets away, the damage is cancelled (they were an
     * afterimage). When no safe spot is free the hit lands as usual.
     */
    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayer target) || !(source.getEntity() instanceof ServerPlayer attacker) || target == attacker
                || !GameContext.isInField(target) || !context.includes(target) || !(target.level() instanceof ServerLevel world)) {
            return amount;
        }
        Integer last = lastStepTick.get(target.getUUID());
        if (last != null && ticks - last < STEP_COOLDOWN_TICKS) {
            return amount;
        }
        int left = charges.getOrDefault(target.getUUID(), MAX_CHARGES);
        if (left <= 0 || !blinkRandomly(world, target, context.getRandom())) {
            return amount;
        }
        left--;
        charges.put(target.getUUID(), left);
        rechargeAt.putIfAbsent(target.getUUID(), ticks + RECHARGE_TICKS);
        lastStepTick.put(target.getUUID(), ticks);
        if (!sync(target)) {
            target.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.stepped_charges", left, MAX_CHARGES), true);
        }
        attacker.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.missed"), true);
        return 0.0F;
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        UUID id = player.getUUID();
        lastStepTick.remove(id);
        charges.remove(id);
        rechargeAt.remove(id);
        // Leaving the fight: the meter folds away for this player only.
        HunterWildcardPackets.sendCardMeter(player, WildcardIds.SHADOW_STEP, 0, 1, 0, 1, false);
    }

    @Override
    public void onStop(GameContext context) {
        lastStepTick.clear();
        charges.clear();
        rechargeAt.clear();
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.SHADOW_STEP);
    }

    /** Sends the player's blinks and the time to the next one; false when their client cannot show them. */
    private boolean sync(ServerPlayer player) {
        UUID id = player.getUUID();
        Integer next = rechargeAt.get(id);
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SHADOW_STEP, charges.getOrDefault(id, MAX_CHARGES),
                MAX_CHARGES, next == null ? 0 : next - ticks, RECHARGE_TICKS, GameContext.isInField(player));
    }

    /** Teleports to a safe spot in a random direction; false when the chosen column has none. */
    private static boolean blinkRandomly(ServerLevel world, ServerPlayer player, Random random) {
        double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
        double angle = random.nextDouble() * Math.PI * 2.0;
        BlockPos start = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
        // Nearest safe spot in that column; never the heightmap top (Nether roof, cave to surface).
        BlockPos landing = SafeSpots.nearestInColumn(world, start, VERTICAL_SEARCH);
        if (landing == null) {
            return false;
        }
        Vec3 from = player.position();
        player.stopRiding();
        player.teleportTo(world, landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
        player.fallDistance = 0.0F;
        WorldFx.blink(player, world, from, world, Vec3.atBottomCenterOf(landing), FxBurstPayload.STEP);
        return true;
    }
}
