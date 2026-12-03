package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.mixin.MobEffectInstanceAccessor;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * Status effects a wildcard gives players.
 *
 * <p>Cards apply their effects for a short time and refresh them while the card runs, so anything a missed
 * cleanup leaves behind (disconnect, crash) runs out by itself within a second or two. When a card does remove
 * an effect early it removes only its own instance, recognised by amplifier, and gives back what vanilla had
 * hidden underneath (a longer potion of the same kind); a plain {@code removeEffect} deleted both.</p>
 */
public final class RuleEffects {
    private RuleEffects() {
    }

    /** Applies or extends a card effect without a particle swirl; vanilla keeps a stronger or longer one on top. */
    public static void refresh(LivingEntity entity, Holder<MobEffect> effect, int amplifier, int ticks, boolean showIcon) {
        entity.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, showIcon));
    }

    /** Removes the card's own instance (same amplifier) and restores the effect it was hiding, if any. */
    public static void removeOwn(LivingEntity entity, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = entity.getEffect(effect);
        if (current == null || current.getAmplifier() != amplifier) {
            return;
        }
        MobEffectInstance hidden = ((MobEffectInstanceAccessor) current).hunterwildcard$hiddenEffect();
        entity.removeEffect(effect);
        if (hidden != null) {
            entity.addEffect(new MobEffectInstance(hidden));
        }
    }
}
