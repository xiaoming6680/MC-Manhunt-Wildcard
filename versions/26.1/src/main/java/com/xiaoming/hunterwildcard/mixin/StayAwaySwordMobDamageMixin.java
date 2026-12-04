package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The "Stay away!" sword's Sharpness 255 only counts against players: on any other target (mobs, the ender dragon's
 * parts, armour stands) the swing keeps its base damage, as with a plain golden sword. Crits, Strength and the attack
 * cooldown still apply as usual, because vanilla adds them outside this method. The sword carries no other enchantment
 * that changes damage, so skipping the enchantment bonus removes exactly the Sharpness.
 */
@Mixin(ServerPlayer.class)
public abstract class StayAwaySwordMobDamageMixin {
    @Inject(method = "getEnchantedDamage", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$noSharpnessOnMobs(Entity target, float baseDamage, DamageSource source,
            CallbackInfoReturnable<Float> cir) {
        if (!(target instanceof Player) && StayAwayRule.isStayAwaySword(((ServerPlayer) (Object) this).getWeaponItem())) {
            cir.setReturnValue(baseDamage);
        }
    }
}
