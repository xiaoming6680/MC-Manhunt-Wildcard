package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * At three hearts or less every hit you land is lethal, and you glow for everyone to see. Runners sit that low far
 * more often than hunters, so without the glow the card leaned their way; now a lethal player is also a marked one.
 */
public class BloodRageRule implements WildcardRule {
    private static final float RAGE_HEALTH = 6.0F;
    private static final float LETHAL_DAMAGE = 10_000.0F;
    private static final int CHECK_INTERVAL_TICKS = 5;
    /** Refreshed every check, so the glow ends within half a second of healing above the threshold. */
    private static final int GLOW_TICKS = 10;

    private final Set<UUID> raging = new HashSet<>();

    @Override
    public void onStart(GameContext context) {
        raging.clear();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            boolean low = player.isAlive() && player.getHealth() <= RAGE_HEALTH;
            UUID id = player.getUUID();
            if (low && raging.add(id)) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.blood_rage.armed").withStyle(ChatFormatting.DARK_RED), true);
                player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.2F);
            } else if (!low && raging.remove(id)) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.blood_rage.calmed").withStyle(ChatFormatting.GRAY), true);
            }
            if (low) {
                RuleEffects.refresh(player, MobEffects.GLOWING, 0, GLOW_TICKS, false);
            }
            if (low && player.level() instanceof ServerLevel world) {
                world.sendParticles(ParticleTypes.ANGRY_VILLAGER, player.getX(), player.getY() + 1.2, player.getZ(), 2, 0.3, 0.4, 0.3, 0.0);
            }
        }
    }

    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        // Melee hits on an opposing player only: arrows, other mobs and the ender dragon are out of scope.
        if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
                && victim instanceof ServerPlayer target && attacker != target && attacker.isAlive()
                && attacker.getHealth() <= RAGE_HEALTH && isOpponent(context, attacker, target)) {
            return Math.max(amount, LETHAL_DAMAGE);
        }
        return amount;
    }

    private static boolean isOpponent(GameContext context, ServerPlayer attacker, ServerPlayer target) {
        var teams = context.getTeamManager();
        var a = teams.getRole(attacker);
        var b = teams.getRole(target);
        return a != null && b != null && a != b;
    }

    @Override
    public void onStop(GameContext context) {
        raging.clear();
    }
}
