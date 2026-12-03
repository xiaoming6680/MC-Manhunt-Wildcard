package com.xiaoming.hunterwildcard.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The weaker or shorter effect vanilla keeps underneath a stronger one; see RuleEffects.removeOwn. */
@Mixin(MobEffectInstance.class)
public interface MobEffectInstanceAccessor {
    @Accessor("hiddenEffect")
    MobEffectInstance hunterwildcard$hiddenEffect();
}
