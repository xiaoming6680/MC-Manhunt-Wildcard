package com.xiaoming.hunterwildcard.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import com.xiaoming.hunterwildcard.client.music.MusicChannel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the mod's music start a channel on a bar line of the track before it (see MusicDirector): a held channel keeps
 * its first {@code play()} waiting until released. Also notes when each channel starts, which the music's beat clock
 * counts from. Every method runs on the sound thread, where the game drives its channels.
 */
@Mixin(Channel.class)
public abstract class MusicChannelMixin implements MusicChannel {
    @Unique
    private boolean hunterwildcard$held;
    @Unique
    private boolean hunterwildcard$waiting;
    @Unique
    private volatile long hunterwildcard$startedAt;
    @Unique
    private long hunterwildcard$pausedAt;

    @Shadow
    public abstract void play();

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$holdStart(CallbackInfo ci) {
        if (hunterwildcard$held) {
            hunterwildcard$waiting = true;
            ci.cancel();
        }
    }

    @Inject(method = "play", at = @At("TAIL"))
    private void hunterwildcard$noteStart(CallbackInfo ci) {
        hunterwildcard$startedAt = System.nanoTime();
        hunterwildcard$pausedAt = 0L;
    }

    @Inject(method = "pause", at = @At("HEAD"))
    private void hunterwildcard$notePause(CallbackInfo ci) {
        if (hunterwildcard$startedAt != 0L && hunterwildcard$pausedAt == 0L) {
            hunterwildcard$pausedAt = System.nanoTime();
        }
    }

    @Inject(method = "unpause", at = @At("HEAD"))
    private void hunterwildcard$noteUnpause(CallbackInfo ci) {
        if (hunterwildcard$pausedAt != 0L) {
            hunterwildcard$startedAt += System.nanoTime() - hunterwildcard$pausedAt;
            hunterwildcard$pausedAt = 0L;
        }
    }

    @Override
    public void hunterwildcard$hold() {
        hunterwildcard$held = true;
    }

    @Override
    public void hunterwildcard$release() {
        hunterwildcard$held = false;
        if (hunterwildcard$waiting) {
            hunterwildcard$waiting = false;
            play();
        }
    }

    @Override
    public long hunterwildcard$startedAt() {
        return hunterwildcard$startedAt;
    }
}
