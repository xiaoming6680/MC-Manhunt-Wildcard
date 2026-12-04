package com.xiaoming.hunterwildcard.mixin.client;

import com.xiaoming.hunterwildcard.client.title.TitleSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands the drawing of a title screen that carries the mod's look to {@link TitleSkin}: the panorama, logo, splash,
 * buttons and version line of the game are not drawn, ours are. The screen, its buttons and their actions stay the
 * game's. Both methods have the same names and descriptors on 26.1 and 26.2.
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin implements TitleSkin.Holder {
    @Unique
    private TitleSkin hunterwildcard$skin;

    @Override
    public TitleSkin hunterwildcard$skin() {
        return hunterwildcard$skin;
    }

    @Override
    public void hunterwildcard$setSkin(TitleSkin skin) {
        hunterwildcard$skin = skin;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (hunterwildcard$skin != null) {
            hunterwildcard$skin.render(g, mouseX, mouseY, partial);
            ci.cancel();
        }
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$background(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (hunterwildcard$skin != null) {
            ci.cancel();
        }
    }
}
