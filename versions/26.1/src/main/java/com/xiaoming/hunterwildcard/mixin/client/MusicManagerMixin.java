package com.xiaoming.hunterwildcard.mixin.client;

import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the game's own music out while the mod's music plays: a song already playing fades out over a second, and no
 * new one starts. The game fades its music through a gain on the whole music category, which would scale the mod's
 * music as well, so that gain goes back to 1 once the song is gone. Afterwards the game picks its music up as usual.
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Unique
    private static final float HUNTERWILDCARD$YIELD_STEP = 0.05F;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private SoundInstance currentMusic;

    @Unique
    private float hunterwildcard$yield = 1.0F;
    @Unique
    private boolean hunterwildcard$yielding;

    @Shadow
    public abstract void stopPlaying();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$yieldToModMusic(CallbackInfo ci) {
        if (!MusicDirector.holdsMusic()) {
            if (hunterwildcard$yielding && currentMusic != null && hunterwildcard$yield < 1.0F) {
                MusicDirector.applyVolume(minecraft, currentMusic, 1.0F);
            }
            hunterwildcard$yielding = false;
            hunterwildcard$yield = 1.0F;
            return;
        }
        ci.cancel();
        if (currentMusic != null) {
            hunterwildcard$yielding = true;
            hunterwildcard$yield = Math.max(0.0F, hunterwildcard$yield - HUNTERWILDCARD$YIELD_STEP);
            if (hunterwildcard$yield > 0.0F) {
                MusicDirector.applyVolume(minecraft, currentMusic, hunterwildcard$yield);
                return;
            }
            stopPlaying();
            hunterwildcard$yield = 1.0F;
            minecraft.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, 1.0F);
        } else if (!hunterwildcard$yielding) {
            hunterwildcard$yielding = true;
            minecraft.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, 1.0F);
        }
    }
}
