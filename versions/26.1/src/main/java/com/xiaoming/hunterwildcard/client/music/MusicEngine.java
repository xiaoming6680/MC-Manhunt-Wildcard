package com.xiaoming.hunterwildcard.client.music;

import net.minecraft.client.resources.sounds.SoundInstance;

/** What MusicEngineMixin adds to the sound engine. Render thread only. */
public interface MusicEngine {
    /** Sets the channel of a playing sound to the level the game gives it, times {@code factor}. */
    void hunterwildcard$applyVolume(SoundInstance sound, float factor);
}
