package com.xiaoming.hunterwildcard.client.title;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.music.BeatMap;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.Rhythm;
import com.xiaoming.hunterwildcard.client.music.Track;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.Optional;
import net.minecraft.client.Minecraft;

/**
 * Where the title screen's entrance is, in beats of the entrance track (beat 0 is its first beat, {@link #MAIN} the
 * first beat of the song proper). The entrance has two forms:
 *
 * <ul>
 * <li><b>Relay</b>, the first title after the game has loaded: the loading screen is still fading out above the title
 * screen, so the entrance holds on a copy of the loading screen ({@link #HOLD}) until the entrance track starts, then
 * follows the track's own clock. Without the music (a public build, the music switched off) a steady clock at the
 * track's tempo starts once the loading screen is gone.</li>
 * <li><b>Short</b>, every other title (back from a world, after the accessibility onboarding): only the last beat
 * before {@link #MAIN} and what follows, with beat {@link #MAIN} on the next beat line of whatever plays.</li>
 * </ul>
 *
 * <p>A click or key press settles the entrance at once; with reduced motion it is settled from the start.</p>
 */
final class TitleClock {
    /** Before the entrance track starts: the copy of the loading screen. */
    static final double HOLD = -1.0;
    /** First beat of the song proper: the whole title lights up. */
    static final double MAIN = 16.0;
    /** The footer, the icons and the music switch come in once the buttons have arrived. */
    static final double FOOTER = MAIN + 3.0;
    /** The entrance is over: the buttons have arrived and the footer is in. */
    static final double SETTLED = MAIN + 4.0;
    /**
     * The riser before the drop, in beats: the horizon pulses on each, closer and closer together; a beat less than a
     * quarter beat before the breath is left out, so the breath stays still.
     */
    static final double[] RISER = {MAIN - 2.0, MAIN - 1.5, MAIN - 1.0, MAIN - 0.75, MAIN - 0.5};
    /**
     * The hits of the entrance track's two lead-in sections, in beats: the logo cracks, the brand colour recedes, the
     * pieces gather, the letters land, the card flips, the floor unfolds, the chase lights, the breath before the drop.
     * The analysis's accents replace them when one lies close enough; these are its values for the current track.
     */
    static final double[] DEFAULT_HITS = {0.4, 2.7, 5.4, 8.2, 8.9, 12.1, 13.7, 15.6};
    static final int CRACK = 0, RECEDE = 1, GATHER = 2, LAND = 3, FLIP = 4, FLOOR = 5, CHASE = 6, BREATH = 7;
    /** An accent this close to a default hit, in beats, takes its place. */
    private static final double SNAP = 0.75;
    /** How long the relay waits for the entrance track to start before it goes on without it. */
    private static final long WAIT_FOR_MUSIC_MS = 3000L;
    /** The steady clock starts this long after the loading screen is gone, as the track's first beat does. */
    private static final long STEADY_LEAD_MS = 140L;

    /** A beat for the tests' keyframe screenshots; {@code null} for the live clock. */
    static Double frozen;

    private final boolean relay;
    private final double[] hits = DEFAULT_HITS.clone();
    private final long shortMainAt;
    private boolean settled;
    private long overlayGoneAt;
    /** Set once the relay has given up on the music: from then on the steady clock runs, even if the track starts. */
    private long steadyFrom;
    private boolean hitsFromTrack;

    TitleClock(boolean relay) {
        this.relay = relay;
        if (relay) {
            shortMainAt = 0L;
        } else {
            // Beat MAIN on the next beat line of what plays, at least a third of a beat away so the breath shows.
            Rhythm.Beat b = Rhythm.now();
            double next = b.toNextBeat();
            if (next < b.seconds() / 3) {
                next += b.seconds();
            }
            shortMainAt = Ui.now() + Math.round(next * 1000.0);
        }
        if (Ui.reduce()) {
            settled = true;
        }
    }

    boolean relay() {
        return relay;
    }

    void settle() {
        settled = true;
    }

    boolean settled() {
        return beat() >= SETTLED;
    }

    /** One beat in milliseconds at the entrance track's tempo. */
    static double beatMs() {
        return 60_000.0 / Rhythm.FALLBACK_BPM;
    }

    /** The beat of hit {@code index} (one of {@link #CRACK} to {@link #BREATH}). */
    double hit(int index) {
        return hits[index];
    }

    /** Milliseconds since hit {@code index} (negative before it), for the frame-stepped motion of the Ui helpers. */
    long since(int index) {
        return sinceBeat(hits[index]);
    }

    long sinceBeat(double beat) {
        return Math.round((beat() - beat) * beatMs());
    }

    /** Milliseconds since the last beat of the {@link #RISER}, or -1 before the first one and from the breath on. */
    long sinceRiser() {
        double beat = beat();
        double breath = hit(BREATH);
        long since = -1L;
        if (beat >= breath) {
            return since;
        }
        for (double r : RISER) {
            if (r <= breath - 0.25 && beat >= r) {
                since = sinceBeat(r);
            }
        }
        return since;
    }

    double beat() {
        if (frozen != null) {
            return frozen;
        }
        if (settled) {
            return SETTLED;
        }
        long now = Ui.now();
        if (!relay) {
            return MAIN + (now - shortMainAt) / beatMs();
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) {
            return HOLD;
        }
        if (overlayGoneAt == 0L) {
            overlayGoneAt = now;
        }
        if (steadyFrom == 0L) {
            Optional<MusicDirector.Playing> playing = MusicDirector.playing();
            if (playing.isPresent() && playing.get().track() == Track.MENU_INTRO && playing.get().map().hasGrid()) {
                takeHits(playing.get().map());
                return playing.get().beat();
            }
            if (musicExpected() && now - overlayGoneAt < WAIT_FOR_MUSIC_MS) {
                return HOLD;
            }
            steadyFrom = overlayGoneAt + STEADY_LEAD_MS;
        }
        return (now - steadyFrom) / beatMs();
    }

    private static boolean musicExpected() {
        return DisplayPreferences.get.modMusic && MusicDirector.available(Track.MENU_INTRO)
                && MusicDirector.scene() == MusicDirector.Scene.TITLE;
    }

    /** Moves each default hit onto the track's nearest accent within {@link #SNAP} beats. */
    private void takeHits(BeatMap map) {
        if (hitsFromTrack) {
            return;
        }
        hitsFromTrack = true;
        float[] accents = map.accents();
        for (int i = 0; i < hits.length; i++) {
            double best = DEFAULT_HITS[i];
            double bestGap = SNAP;
            for (float accent : accents) {
                double beat = map.beatAt(accent);
                double gap = Math.abs(beat - DEFAULT_HITS[i]);
                if (gap < bestGap) {
                    bestGap = gap;
                    best = beat;
                }
            }
            hits[i] = best;
        }
        // Keep them in order, whatever the analysis found.
        for (int i = 1; i < hits.length; i++) {
            hits[i] = Math.max(hits[i], hits[i - 1] + 0.25);
        }
    }
}
