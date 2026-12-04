package com.xiaoming.hunterwildcard.mixin.client;

import com.xiaoming.hunterwildcard.client.music.BgmInstance;
import com.xiaoming.hunterwildcard.client.music.MusicEngine;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands the mod's music its channel while {@code play} sets it up, before the stream is opened (so a held track can be
 * kept from starting), and lets the music set channel levels while the game is paused, when the engine does not.
 */
@Mixin(SoundEngine.class)
public abstract class MusicEngineMixin implements MusicEngine {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Shadow
    protected abstract float calculateVolume(SoundInstance instance);

    @Inject(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getStream(Lnet/minecraft/resources/Identifier;Z)Ljava/util/concurrent/CompletableFuture;"))
    private void hunterwildcard$bindMusic(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (instance instanceof BgmInstance music) {
            ChannelAccess.ChannelHandle handle = instanceToChannel.get(instance);
            if (handle != null) {
                music.bind(handle);
            }
        }
    }

    @Override
    public void hunterwildcard$applyVolume(SoundInstance sound, float factor) {
        ChannelAccess.ChannelHandle handle = instanceToChannel.get(sound);
        if (handle != null) {
            float volume = calculateVolume(sound) * factor;
            handle.execute(channel -> channel.setVolume(volume));
        }
    }
}
