package com.xiaoming.hunterwildcard.mixin.client;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.xiaoming.hunterwildcard.client.hud.ScreenFx;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs the mod's screen effects right after the world is drawn, where the vanilla post effects run too, so the HUD and
 * screens drawn later stay sharp. A separate chain rather than the vanilla post effect slot, which spectating a creeper
 * or spider uses.
 */
@Mixin(GameRenderer.class)
public abstract class ScreenFxMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private CrossFrameResourcePool resourcePool;

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
    private void hunterwildcard$screenFx(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        ScreenFx.apply(minecraft, resourcePool);
    }
}
