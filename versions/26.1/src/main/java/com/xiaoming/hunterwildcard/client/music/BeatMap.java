package com.xiaoming.hunterwildcard.client.music;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.io.IOException;
import java.io.Reader;
import java.util.Optional;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Where the beats of a track fall and how loud it is over time, from the analysis file scripts/make_music_assets.py
 * writes for it. Times are seconds from the start of the file. {@link #EMPTY} stands in for a track without one: no
 * grid, no energy.
 */
public final class BeatMap {
    public enum Band { LOW, MID, HIGH }

    private static final Gson GSON = new Gson();
    private static final float MIN_BPM = 40.0F, MAX_BPM = 300.0F;

    public static final BeatMap EMPTY = new BeatMap(new Data());

    /** The file's fields; names match the JSON keys. */
    private static final class Data {
        float bpm;
        float offset;
        float duration;
        boolean loop;
        int loopBeats;
        int rate;
        int mainBeat = -1;
        int handoffBeat = -1;
        int[] low = new int[0];
        int[] mid = new int[0];
        int[] high = new int[0];
        float[] kicks = new float[0];
        float[] accents = new float[0];
    }

    private final Data data;

    private BeatMap(Data data) {
        this.data = data;
    }

    static BeatMap load(ResourceManager resources, Track track) {
        Optional<Resource> resource = resources.getResource(track.mapFile());
        if (resource.isEmpty()) {
            return EMPTY;
        }
        try (Reader reader = resource.get().openAsReader()) {
            Data data = GSON.fromJson(reader, Data.class);
            String problem = data == null ? "empty file" : problem(data);
            if (problem != null) {
                HunterWildcardMod.LOGGER.warn("Ignoring the beat map of {}: {}", track.key(), problem);
                return EMPTY;
            }
            return new BeatMap(data);
        } catch (IOException | JsonParseException e) {
            HunterWildcardMod.LOGGER.warn("Could not read the beat map of {}", track.key(), e);
            return EMPTY;
        }
    }

    private static String problem(Data d) {
        if (!(d.bpm >= MIN_BPM && d.bpm <= MAX_BPM)) {
            return "tempo " + d.bpm + " is out of range";
        }
        if (!(d.duration > 0.0F) || !(d.offset >= 0.0F) || d.offset > 60.0F / d.bpm) {
            return "duration or first beat is invalid";
        }
        if (d.low == null || d.mid == null || d.high == null || d.kicks == null || d.accents == null || d.rate < 0) {
            return "an envelope is missing";
        }
        return null;
    }

    /** Whether the track has a beat grid; a track without one cannot be switched on its bar lines. */
    public boolean hasGrid() {
        return data.bpm > 0.0F;
    }

    public float bpm() {
        return data.bpm;
    }

    /** Time of the first beat. */
    public float offset() {
        return data.offset;
    }

    public float duration() {
        return data.duration;
    }

    public boolean loop() {
        return data.loop;
    }

    /** Length of one pass in beats for a loop that is a whole number of beats, otherwise 0. */
    public int loopBeats() {
        return data.loopBeats;
    }

    /** First beat of the song proper after an entrance's lead-in, or -1. */
    public int mainBeat() {
        return data.mainBeat;
    }

    /** First beat of the bar where an entrance hands over to its loop, or -1. */
    public int handoffBeat() {
        return data.handoffBeat;
    }

    public double beatSeconds() {
        return hasGrid() ? 60.0 / data.bpm : 0.0;
    }

    /** Beats since the first beat at a time (negative before it); keeps counting through loops. */
    public double beatAt(double seconds) {
        return hasGrid() ? (seconds - data.offset) / beatSeconds() : 0.0;
    }

    public double secondsAt(double beat) {
        return data.offset + beat * beatSeconds();
    }

    /** A time since the start folded into one pass of a loop. */
    public double wrap(double seconds) {
        if (!data.loop || data.duration <= 0.0F) {
            return seconds;
        }
        double folded = seconds % data.duration;
        return folded < 0.0 ? folded + data.duration : folded;
    }

    /** Loudness of a band at a time, 0 for quiet and 1 for the track's loud end. */
    public float energy(Band band, double seconds) {
        int[] values = switch (band) {
            case LOW -> data.low;
            case MID -> data.mid;
            case HIGH -> data.high;
        };
        if (values.length == 0 || data.rate <= 0) {
            return 0.0F;
        }
        double frame = wrap(seconds) * data.rate;
        if (frame <= 0.0) {
            return values[0] / 255.0F;
        }
        int i = (int) frame;
        if (i >= values.length - 1) {
            return values[values.length - 1] / 255.0F;
        }
        float t = (float) (frame - i);
        return (values[i] * (1.0F - t) + values[i + 1] * t) / 255.0F;
    }

    /** Times of the kick drum hits in one pass. */
    public float[] kicks() {
        return data.kicks.clone();
    }

    /**
     * Seconds since the last kick drum hit at a time, counting back across the loop point of a loop; infinite before
     * the first hit of a track that does not loop, or for a track without kicks.
     */
    public double sinceKick(double seconds) {
        float[] kicks = data.kicks;
        if (kicks.length == 0) {
            return Double.POSITIVE_INFINITY;
        }
        double t = wrap(seconds);
        int i = java.util.Arrays.binarySearch(kicks, (float) t);
        int last = i >= 0 ? i : -i - 2;
        if (last >= 0) {
            return t - kicks[last];
        }
        return data.loop && data.duration > 0.0F ? t + data.duration - kicks[kicks.length - 1] : Double.POSITIVE_INFINITY;
    }

    /** Times of the strongest rises in loudness in one pass: the hits of an entrance's sound effects. */
    public float[] accents() {
        return data.accents.clone();
    }
}
