package com.xiaoming.hunterwildcard.client.music;

/** What MusicChannelMixin adds to an OpenAL channel. The hold methods run on the sound thread only. */
public interface MusicChannel {
    /** Makes the coming {@code play()} wait for {@link #hunterwildcard$release()}. */
    void hunterwildcard$hold();

    /** Starts the channel if its {@code play()} is waiting; otherwise lets the coming one through. */
    void hunterwildcard$release();

    /** {@link System#nanoTime()} at which the channel started, moved on by the time it spent paused; 0 before. */
    long hunterwildcard$startedAt();
}
