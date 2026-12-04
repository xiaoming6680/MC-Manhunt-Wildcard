package com.xiaoming.hunterwildcard.mixin.client;

import com.xiaoming.hunterwildcard.client.hud.TeamMarks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Teammates get the glowing outline on this client only; the outline takes the colour of their scoreboard team. */
@Mixin(Minecraft.class)
public abstract class TeammateGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$teammateGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TeamMarks.glows(entity)) {
            cir.setReturnValue(true);
        }
    }
}
