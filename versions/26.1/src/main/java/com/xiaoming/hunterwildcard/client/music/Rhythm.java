package com.xiaoming.hunterwildcard.client.music;

import java.util.Optional;

/**
 * Where the music's beat is now, for screens that move with it. While a track with a beat grid plays, the beat, the
 * loudness of its three bands and the time since its last kick come from the track's beat map. Without one (a public
 * build, music switched off, nothing cued yet) a steady clock at {@value #FALLBACK_BPM} BPM keeps the looping
 * elements moving, with slowly breathing energy and no kicks, so nothing pretends to hit a beat that is not there.
 */
public final class Rhythm {
    public static final double FALLBACK_BPM = 175.0;
    public static final int BEATS_PER_BAR = 4;
    private static final long EPOCH = System.nanoTime();

    private Rhythm() {
    }

    /**
     * @param live      whether a track is playing (false: the steady clock)
     * @param beat      beats since the track's first beat; keeps counting through loops
     * @param seconds   length of one beat in seconds
     * @param sinceKick seconds since the last kick drum hit, infinite without one
     */
    public record Beat(boolean live, double beat, double seconds, float low, float mid, float high, double sinceKick) {
        public int whole() {
            return (int) Math.floor(beat);
        }

        /** How far into the current beat, 0 at the beat line. */
        public double frac() {
            return beat - Math.floor(beat);
        }

        /** Index of the beat in its bar, 0 on the bar line. */
        public int inBar() {
            return Math.floorMod(whole(), BEATS_PER_BAR);
        }

        public int bar() {
            return Math.floorDiv(whole(), BEATS_PER_BAR);
        }

        /** Seconds until the next beat line. */
        public double toNextBeat() {
            return (1.0 - frac()) * seconds;
        }

        /** Milliseconds since the current beat line. */
        public long sinceBeatMs() {
            return Math.round(frac() * seconds * 1000.0);
        }
    }

    public static Beat now() {
        Optional<MusicDirector.Playing> playing = MusicDirector.playing();
        if (playing.isPresent() && playing.get().map().hasGrid()) {
            MusicDirector.Playing p = playing.get();
            BeatMap map = p.map();
            double s = p.seconds();
            return new Beat(true, map.beatAt(s), map.beatSeconds(), map.energy(BeatMap.Band.LOW, s),
                    map.energy(BeatMap.Band.MID, s), map.energy(BeatMap.Band.HIGH, s), map.sinceKick(s));
        }
        double s = (System.nanoTime() - EPOCH) / 1.0e9;
        float breathe = (float) (0.32 + 0.08 * Math.sin(s * 0.9));
        return new Beat(false, s * FALLBACK_BPM / 60.0, 60.0 / FALLBACK_BPM, breathe, breathe * 0.9F, breathe * 0.8F,
                Double.POSITIVE_INFINITY);
    }
}
