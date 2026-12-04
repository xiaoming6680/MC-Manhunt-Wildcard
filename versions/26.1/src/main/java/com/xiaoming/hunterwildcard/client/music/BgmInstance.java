package com.xiaoming.hunterwildcard.client.music;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * One track of the mod's music as a sound: streamed, heard the same everywhere, in the music category. Not tickable:
 * the director sets its level every tick itself, because the game does not update sound levels while it is paused.
 *
 * <p>A held instance gets its channel and fills its first buffers like any sound but does not start until
 * {@link #release()}, so it can begin exactly on a bar line of the track before it.
 */
public final class BgmInstance extends AbstractSoundInstance {
    private final boolean held;
    private volatile ChannelAccess.ChannelHandle handle;
    private volatile MusicChannel channel;

    BgmInstance(Track track, boolean loop, float gain, boolean held) {
        super(track.id(), SoundSource.MUSIC, RandomSource.create());
        this.looping = loop;
        this.delay = 0;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.volume = gain;
        this.held = held;
    }

    /** Fades start from silence; without this the engine skips a sound that starts at level zero. */
    @Override
    public boolean canStartSilent() {
        return true;
    }

    /**
     * Called by MusicEngineMixin inside {@code SoundEngine.play}, after the channel is made and before its stream is
     * opened. The sound thread runs channel tasks in order, so the task queued here runs before the one that attaches
     * the stream and starts the channel.
     */
    public void bind(ChannelAccess.ChannelHandle handle) {
        this.handle = handle;
        handle.execute(c -> {
            MusicChannel music = (MusicChannel) c;
            if (held) {
                music.hunterwildcard$hold();
            }
            channel = music;
        });
    }

    /** Starts a held instance now, or as soon as its stream is ready. Any thread. */
    void release() {
        ChannelAccess.ChannelHandle h = handle;
        if (h != null) {
            h.execute(c -> ((MusicChannel) c).hunterwildcard$release());
        }
    }

    /** Whether the engine gave the sound a channel. */
    boolean bound() {
        return handle != null;
    }

    /** Whether the channel has stopped and been given back (or never existed). */
    boolean ended() {
        ChannelAccess.ChannelHandle h = handle;
        return h == null || h.isStopped();
    }

    /** {@link System#nanoTime()} at which the channel started playing, or 0 while it has not. */
    long startedAt() {
        MusicChannel c = channel;
        return c == null ? 0L : c.hunterwildcard$startedAt();
    }

    void gain(float gain) {
        this.volume = gain;
    }
}
