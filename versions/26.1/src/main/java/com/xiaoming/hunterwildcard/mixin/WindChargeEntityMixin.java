package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WindChargeBrawlRule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(WindCharge.class)
public class WindChargeEntityMixin {
    @ModifyArg(
            method = "explode",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/util/random/WeightedList;Lnet/minecraft/core/Holder;)V"
            ),
            index = 6
    )
    private float hunterwildcard$boostWindChargeExplosion(float power) {
        GameManager gameManager = GameManager.getInstance();
        // Only charges thrown by players the card plays for; dispensers and breezes keep vanilla power.
        if (!(((WindCharge) (Object) this).getOwner() instanceof ServerPlayer owner) || !gameManager.isWildcardParticipant(owner)) {
            return power;
        }
        // The thrower's fight, else the card the whole round plays (the debug page can start it there).
        WildcardRule rule = gameManager.getEncounterManager().ruleFor(owner);
        if (rule == null) {
            rule = gameManager.getWildcardManager().getActiveRule();
        }
        return rule instanceof WindChargeBrawlRule brawl ? power * brawl.getExplosionPowerMultiplier(gameManager.getConfig()) : power;
    }
}
