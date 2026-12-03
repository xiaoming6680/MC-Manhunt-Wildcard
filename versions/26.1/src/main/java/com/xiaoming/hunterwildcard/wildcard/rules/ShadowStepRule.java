package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Land a hit on another player and they blink to a safe spot 2 to 8 blocks away; you hit an afterimage. In 2.0 this
 * card also replaces the former hurt-teleport card.
 *
 * <p>Each player holds {@link #MAX_CHARGES} blinks and gets one back every {@link #RECHARGE_TICKS}. With only a short
 * cooldown a player could not be hit at all for the whole card; now steady pressure gets through.</p>
 */
public class ShadowStepRule implements WildcardRule {
    private static final int STEP_COOLDOWN_TICKS = 10;
    private static final int MAX_CHARGES = 3;
    private static final int RECHARGE_TICKS = 20 * 20;
    /** Blocks searched up and down the target column for a safe spot. */
    private static final int VERTICAL_SEARCH = 8;
    private static final double MIN_DISTANCE = 2.0;
    private static final double MAX_DISTANCE = 8.0;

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
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        rechargeAt.entrySet().removeIf(entry -> {
            if (ticks < entry.getValue()) {
                return false;
            }
            int now = Math.min(MAX_CHARGES, charges.getOrDefault(entry.getKey(), MAX_CHARGES) + 1);
            charges.put(entry.getKey(), now);
            ServerPlayer player = context.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.recharged", now, MAX_CHARGES), true);
            }
            if (now < MAX_CHARGES) {
                entry.setValue(ticks + RECHARGE_TICKS);
                return false;
            }
            return true;
        });
    }

    /**
     * The blink happens before the hit lands: when the target gets away, the damage is cancelled (they were an
     * afterimage). When no safe spot is free the hit lands as usual.
     */
    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayer target) || !(source.getEntity() instanceof ServerPlayer attacker) || target == attacker
                || !GameContext.isInField(target) || !(target.level() instanceof ServerLevel world)) {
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
        target.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.stepped_charges", left, MAX_CHARGES), true);
        attacker.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.shadow_step.missed"), true);
        return 0.0F;
    }

    @Override
    public void onStop(GameContext context) {
        lastStepTick.clear();
        charges.clear();
        rechargeAt.clear();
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
        world.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.6F);
        world.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1.0, from.z, 24, 0.3, 0.6, 0.3, 0.2);
        world.sendParticles(ParticleTypes.PORTAL, landing.getX() + 0.5, landing.getY() + 1.0, landing.getZ() + 0.5, 24, 0.3, 0.6, 0.3, 0.2);
        return true;
    }
}
