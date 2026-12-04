package com.xiaoming.hunterwildcard.client.music;

import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.mixin.client.SoundManagerAccessor;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.util.Mth;

/**
 * Plays the mod's music, one scene at a time. The title screen's music follows the screens by itself and fades out as
 * soon as a world starts loading or a server is joined, well before the game stops every sound on entering the world;
 * the tutorial and the moments of a round are cued by the code that shows them ({@link #cue}, {@link RoundMusic} for a
 * running round) and end with the level.
 *
 * <p>Within a scene one track hands over to the next on a bar line of the first: the next one is set up held a moment
 * before and released by a timer thread exactly when its first beat falls on that bar line. Both start times are taken
 * the same way, when the channel starts, so the output latency cancels out. Every level is a ramp in time, applied each
 * tick; the vanilla music fades out while this plays and comes back once it stops.
 */
public final class MusicDirector {
    public enum Scene { NONE, TITLE, INTRO, LOBBY, LOBBY_COUNTDOWN, HUNTER_WAIT, DUEL, FINALE, TENSION, RESULT_WIN, RESULT_LOSE, PREVIEW }

    /** The track that carries the current scene and how far it has played (seconds since its channel started). */
    public record Playing(Track track, BeatMap map, double seconds) {
        public double beat() {
            return map.beatAt(seconds);
        }

        public float energy(BeatMap.Band band) {
            return map.energy(band, seconds);
        }
    }

    /** One playing or waiting track, for the tests: {@code gain} is the level last set, end fade included. */
    public record VoiceState(Track track, boolean main, long startedAt, float gain) {
    }

    private static final long SECOND = 1_000_000_000L;
    private static final long MILLI = 1_000_000L;
    /** A track that takes over on a bar line is set up this long before it: time to open and buffer its stream. */
    private static final long PREPARE = 1_500 * MILLI;
    /** The nearest bar line a switch may land on is at least this far ahead. */
    private static final long MIN_LEAD = 600 * MILLI;
    /** The timer wakes this much early and waits out the rest, since Windows sleeps in steps of about 15 ms. */
    private static final long SPIN = 20 * MILLI;
    private static final long PREVIEW_FADE = 300 * MILLI;
    private static final long SCENE_FADE = 1_500 * MILLI;
    private static final long COUNTDOWN_FADE = 2 * SECOND;
    /** The countdown takes what plays down to this level, in this long, while the entrance waits for its bar line. */
    private static final float COUNTDOWN_DUCK_GAIN = 0.25F;
    private static final long COUNTDOWN_DUCK = 300 * MILLI;
    /** From its bar line the entrance rises to full level over this many beats: one bar. */
    private static final int COUNTDOWN_IN_BEATS = 4;
    /** With nothing on a beat grid playing, the entrance fades in from silence over this long. */
    private static final long COUNTDOWN_FADE_IN = 2 * SECOND;
    private static final long SILENCE_FADE = 500 * MILLI;
    private static final long HUNTER_WAIT_FADE_IN = 2 * SECOND;
    /** A lobby that just opened brings its entrance music in from silence over this long, under the screen's entrance. */
    private static final long LOBBY_FADE_IN = 2 * SECOND;
    /** A looping track stopped from outside (all sounds stopped, the sound device reset) starts again after this. */
    private static final int RETRY_TICKS = 40;
    /** After this many tracks in a row that never started, the scene stays silent until it changes. */
    private static final int MAX_FAILURES = 3;
    /** The tutorial plays the lobby loop under its own sounds and text. */
    private static final float INTRO_GAIN = 0.6F;
    private static final float HUNTER_WAIT_GAIN = 0.4F;
    /** In a running round the music sits under the game's own sounds: footsteps, hits and mobs must stay audible. */
    private static final float DUEL_GAIN = 0.8F;
    private static final float FINALE_GAIN = 0.7F;
    private static final float TENSION_GAIN = 0.45F;

    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "HunterWildcard music timer");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<Track, BeatMap> MAPS = new EnumMap<>(Track.class);
    private static final List<Voice> VOICES = new ArrayList<>();

    private static Voice main;
    private static Scene requested = Scene.NONE;
    private static Scene scene = Scene.NONE;
    private static Track preview;
    private static boolean restartPreview;
    private static boolean introPlayed;
    private static boolean silenced;
    /** A world is loading or a server being joined, with no level yet. */
    private static boolean enteringWorld;
    private static int retryIn = -1;
    private static int failures;

    private MusicDirector() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MusicDirector::tick);
    }

    // ---------------------------------------------------------------- cues

    /** Asks for the music of a moment of the round; ends with {@link #end} or when the level goes. */
    public static void cue(Scene wanted) {
        if (wanted != Scene.TITLE && wanted != Scene.PREVIEW) {
            requested = wanted;
        }
    }

    /** Ends the cued moment if it is one of these; a cue for something else stays. */
    public static void end(Scene... scenes) {
        for (Scene s : scenes) {
            if (requested == s) {
                requested = Scene.NONE;
            }
        }
    }

    /** Plays one track on its own (the console's debug page) until it ends or {@link #silence()}. */
    public static void preview(Track track) {
        if (available(track)) {
            preview = track;
            restartPreview = true;
        }
    }

    /** Fades out what plays and keeps quiet until the scene changes. */
    public static void silence() {
        preview = null;
        restartPreview = false;
        scene = wanted(Minecraft.getInstance());
        silenced = true;
        retryIn = -1;
        fadeAllBut(null, SILENCE_FADE, System.nanoTime());
        main = null;
    }

    // ---------------------------------------------------------------- queries

    /** Whether this build carries the music (private builds only). */
    public static boolean available() {
        for (Track track : Track.values()) {
            if (!available(track)) {
                return false;
            }
        }
        return true;
    }

    public static boolean available(Track track) {
        Minecraft mc = Minecraft.getInstance();
        return track != null && mc.getSoundManager() != null && mc.getSoundManager().getSoundEvent(track.id()) != null;
    }

    /**
     * Whether the game's own music should keep out: something of ours sounds, waits or is about to start again, or the
     * title music has just faded out for a world that is loading (the game would start its menu music there, only to
     * cut it off when the world is entered).
     */
    public static boolean holdsMusic() {
        return !VOICES.isEmpty() || retryIn >= 0 || enteringWorld && DisplayPreferences.get.modMusic && available();
    }

    public static Optional<Playing> playing() {
        Voice v = main;
        if (v == null || !v.started()) {
            return Optional.empty();
        }
        return Optional.of(new Playing(v.track, v.map, (System.nanoTime() - v.startedAt()) / (double) SECOND));
    }

    public static Scene scene() {
        return scene;
    }

    /** The moment of the round last asked for ({@link #cue}), NONE when none. */
    public static Scene requested() {
        return requested;
    }

    public static List<VoiceState> voices() {
        return VOICES.stream().map(v -> new VoiceState(v.track, v == main, v.startedAt(), v.applied)).toList();
    }

    public static BeatMap beatMap(Track track) {
        return MAPS.computeIfAbsent(track, t -> BeatMap.load(Minecraft.getInstance().getResourceManager(), t));
    }

    /** Sets the channel of a playing sound to the level the game gives it, times {@code factor}. */
    public static void applyVolume(Minecraft mc, SoundInstance sound, float factor) {
        ((MusicEngine) ((SoundManagerAccessor) mc.getSoundManager()).hunterwildcard$soundEngine())
                .hunterwildcard$applyVolume(sound, factor);
    }

    // ---------------------------------------------------------------- scenes

    private static void tick(Minecraft mc) {
        if (mc.level == null) {
            requested = Scene.NONE;
        }
        enteringWorld = mc.level == null && enteringWorld(mc);
        long now = System.nanoTime();
        Scene want = wanted(mc);
        if (want != scene || restartPreview) {
            Scene from = scene;
            scene = want;
            restartPreview = false;
            silenced = false;
            failures = 0;
            retryIn = -1;
            enter(mc, from, want, now);
        } else if (retryIn >= 0 && retryIn-- == 0) {
            enter(mc, Scene.NONE, scene, now);
        }
        update(mc, now);
    }

    private static Scene wanted(Minecraft mc) {
        if (!DisplayPreferences.get.modMusic) {
            return Scene.NONE;
        }
        if (preview != null) {
            return Scene.PREVIEW;
        }
        if (mc.level == null) {
            return mc.getOverlay() == null && !enteringWorld ? Scene.TITLE : Scene.NONE;
        }
        return requested;
    }

    /**
     * Whether a world is being loaded (the integrated server exists from the start of the load to the disconnect) or a
     * server joined. The game stops every sound when the world is entered, so the title music has to be gone by then.
     */
    private static boolean enteringWorld(Minecraft client) {
        return client.getSingleplayerServer() != null || client.screen instanceof ConnectScreen
                || client.screen instanceof LevelLoadingScreen;
    }

    private static void enter(Minecraft mc, Scene from, Scene to, long now) {
        long out = exitFade(from);
        switch (to) {
            case NONE -> {
                fadeAllBut(null, out, now);
                main = null;
            }
            case TITLE -> {
                if (!introPlayed && available(Track.MENU_INTRO)) {
                    introPlayed = true;
                    Voice v = startFresh(mc, Track.MENU_INTRO, 1.0F, 0L, out, now);
                    if (v != null) {
                        v.then(Track.MENU_LOOP, v.map.handoffBeat(), 4, 1.0F, 4, 4);
                    }
                } else {
                    keep(mc, Track.MENU_LOOP, 1.0F, beats(Track.MENU_LOOP, 4), out, now);
                }
            }
            case INTRO -> keep(mc, Track.LOBBY_LOOP, INTRO_GAIN, beats(Track.LOBBY_LOOP, 8), out, now);
            case LOBBY -> enterLobby(mc, out, now);
            case LOBBY_COUNTDOWN -> enterCountdown(mc, 1.0F, out, now);
            case HUNTER_WAIT -> keep(mc, Track.LOBBY_LOOP, HUNTER_WAIT_GAIN, HUNTER_WAIT_FADE_IN, out, now);
            case DUEL -> enterCountdown(mc, DUEL_GAIN, out, now);
            case FINALE -> enterFinale(mc, out, now);
            case TENSION -> keep(mc, Track.LOBBY_LOOP, TENSION_GAIN, HUNTER_WAIT_FADE_IN, out, now);
            case RESULT_WIN -> startFresh(mc, Track.VICTORY, 1.0F, 0L, out, now);
            case RESULT_LOSE -> startFresh(mc, Track.DEFEAT, 1.0F, 0L, out, now);
            case PREVIEW -> startFresh(mc, preview, 1.0F, 0L, PREVIEW_FADE, now);
        }
    }

    /** The entrance for 16 bars, then the loop; back from the countdown, the loop from the next 4-bar phrase. */
    private static void enterLobby(Minecraft mc, long out, long now) {
        if (isMain(Track.LOBBY_LOOP)) {
            keep(mc, Track.LOBBY_LOOP, 1.0F, beats(Track.LOBBY_LOOP, 1), out, now);
        } else if (isMain(Track.LOBBY_IN)) {
            fadeAllBut(main, out, now);
            // Back from a countdown that took it down or was still bringing it in.
            main.rampTo(1.0F, beats(Track.LOBBY_IN, 1), now);
            main.then(Track.LOBBY_LOOP, -1, 16, 1.0F, 0, 1);
        } else {
            Voice v = startFresh(mc, Track.LOBBY_IN, 1.0F, LOBBY_FADE_IN, out, now);
            if (v != null) {
                v.then(Track.LOBBY_LOOP, v.map.loopBeats() > 0 ? v.map.loopBeats() : 64, 16, 1.0F, 0, 1);
            }
        }
    }

    /**
     * The entrance track again (the lobby's countdown, a duel): what plays drops back at once, and the entrance comes in
     * from its start on the next bar line and rises to {@code gain} over its first bar. With nothing on a beat grid
     * playing, it fades in from silence.
     */
    private static void enterCountdown(Minecraft mc, float gain, long out, long now) {
        if (main != null && !main.fadingOut && main.started() && main.map.hasGrid()) {
            fadeAllBut(main, out, now);
            main.rampTo(Math.min(COUNTDOWN_DUCK_GAIN, main.gain(now)), COUNTDOWN_DUCK, now);
            main.then(Track.LOBBY_IN, -1, 4, gain, COUNTDOWN_IN_BEATS, 1);
        } else {
            startFresh(mc, Track.LOBBY_IN, gain, COUNTDOWN_FADE_IN, out, now);
        }
    }

    /**
     * The End: the title's entrance from its start, building to its drop, then the title loop from the hand-over beat,
     * as on the first title screen of a session. While the title's music still carries the sound (a duel called off
     * before its entrance came in), it only returns to its level; after a whole duel it starts again from the entrance.
     */
    private static void enterFinale(Minecraft mc, long out, long now) {
        if (isMain(Track.MENU_LOOP) || isMain(Track.MENU_INTRO)) {
            fadeAllBut(main, out, now);
            main.rampTo(FINALE_GAIN, beats(main.track, 4), now);
            return;
        }
        Voice v = startFresh(mc, Track.MENU_INTRO, FINALE_GAIN, 0L, out, now);
        if (v != null) {
            v.then(Track.MENU_LOOP, v.map.handoffBeat(), 4, FINALE_GAIN, 4, 4);
        } else {
            startFresh(mc, Track.MENU_LOOP, FINALE_GAIN, SCENE_FADE, out, now);
        }
    }

    private static long exitFade(Scene from) {
        return switch (from) {
            case PREVIEW -> PREVIEW_FADE;
            case LOBBY_COUNTDOWN -> COUNTDOWN_FADE;
            case HUNTER_WAIT, TENSION -> beats(Track.LOBBY_LOOP, 4);
            default -> SCENE_FADE;
        };
    }

    private static long beats(Track track, int count) {
        double beat = beatMap(track).beatSeconds();
        return beat > 0.0 ? (long) (count * beat * SECOND) : count * SECOND / 2;
    }

    private static boolean isMain(Track track) {
        return main != null && main.track == track && !main.fadingOut && !main.ended();
    }

    /** Keeps the track if it already carries the scene, ramping it to the scene's level; otherwise starts it. */
    private static void keep(Minecraft mc, Track track, float gain, long fadeIn, long out, long now) {
        if (isMain(track)) {
            fadeAllBut(main, out, now);
            main.dropNext();
            main.rampTo(gain, fadeIn, now);
        } else {
            startFresh(mc, track, gain, fadeIn, out, now);
        }
    }

    private static Voice startFresh(Minecraft mc, Track track, float gain, long fadeIn, long out, long now) {
        fadeAllBut(null, out, now);
        main = null;
        if (!available(track)) {
            return null;
        }
        Voice v = Voice.start(mc, track, beatMap(track), fadeIn > 0L ? 0.0F : gain, false);
        if (v == null) {
            failed();
            return null;
        }
        v.rampTo(gain, fadeIn, now);
        VOICES.add(v);
        main = v;
        return v;
    }

    /** Fades out every voice but {@code keep}; one still waiting for its bar line is dropped at once. */
    private static void fadeAllBut(Voice keep, long duration, long now) {
        for (Voice v : VOICES) {
            if (v == keep) {
                continue;
            }
            v.dropNext();
            if (v.held && !v.started()) {
                v.stop(Minecraft.getInstance());
            } else if (!v.fadingOut) {
                v.rampTo(0.0F, duration, now);
                v.fadingOut = true;
            }
        }
    }

    private static void failed() {
        failures++;
        retryIn = failures < MAX_FAILURES && !silenced ? RETRY_TICKS : -1;
    }

    // ---------------------------------------------------------------- every tick

    private static void update(Minecraft mc, long now) {
        handOver(mc, now);
        Voice endedMain = null;
        for (Iterator<Voice> it = VOICES.iterator(); it.hasNext(); ) {
            Voice v = it.next();
            if (v.ended()) {
                it.remove();
                if (v == main) {
                    main = null;
                    endedMain = v;
                }
            } else if (v.fadingOut && now >= v.rampEnd && v.gain(now) <= 0.0F) {
                v.stop(mc);
                it.remove();
            }
        }
        if (endedMain != null) {
            mainEnded(mc, endedMain, now);
        }
        for (Voice v : VOICES) {
            float gain = Mth.clamp(v.gain(now) * v.tail(now), 0.0F, 1.0F);
            if (gain != v.applied) {
                v.applied = gain;
                v.sound.gain(gain);
                applyVolume(mc, v.sound, 1.0F);
            }
        }
    }

    /** Sets up the main voice's successor ahead of its bar line, and makes it the main voice once it starts. */
    private static void handOver(Minecraft mc, long now) {
        Voice a = main;
        if (a == null || a.next == null || !a.started() || !a.map.hasGrid()) {
            return;
        }
        if (a.nextAt == 0L) {
            a.nextAt = a.timeOfBeat(a.targetBeat(now));
        }
        if (a.successor == null && now >= a.nextAt - PREPARE) {
            BeatMap map = beatMap(a.next);
            Voice b = available(a.next) ? Voice.start(mc, a.next, map, 0.0F, true) : null;
            if (b == null) {
                a.next = null;
                return;
            }
            b.releaseAt = a.nextAt - (long) (map.offset() * SECOND);
            b.rampFrom = 0.0F;
            b.rampTo = a.nextGain;
            b.rampStart = b.releaseAt;
            b.rampEnd = a.nextAt + (long) (a.nextIn * map.beatSeconds() * SECOND);
            VOICES.add(b);
            a.successor = b;
            schedule(b);
        }
        Voice b = a.successor;
        if (b != null && (b.cancelled || b.ended())) {
            // Stopped from outside before it took over: this track plays on.
            a.successor = null;
            a.next = null;
        } else if (b != null && now >= b.releaseAt) {
            a.rampTo(0.0F, Math.max(50 * MILLI, (long) (a.nextOut * a.map.beatSeconds() * SECOND)), now, a.nextAt);
            a.fadingOut = true;
            a.successor = null;
            a.next = null;
            main = b;
        }
    }

    private static void schedule(Voice v) {
        long at = v.releaseAt;
        TIMER.schedule(() -> {
            while (System.nanoTime() < at) {
                Thread.onSpinWait();
            }
            if (!v.cancelled) {
                v.sound.release();
            }
        }, Math.max(0L, at - System.nanoTime() - SPIN), TimeUnit.NANOSECONDS);
    }

    private static void mainEnded(Minecraft mc, Voice v, long now) {
        if (v.cancelled) {
            return;
        }
        if (v.next != null && v.successor == null) {
            // No beat grid to hand over on: the next track follows when this one ends.
            startFresh(mc, v.next, v.nextGain, 0L, 0L, now);
        } else if (scene == Scene.PREVIEW) {
            preview = null;
        } else if (!v.started()) {
            failed();
        } else if (v.map.loop() && !silenced) {
            retryIn = RETRY_TICKS;
        }
    }

    // ---------------------------------------------------------------- one track

    private static final class Voice {
        final Track track;
        final BeatMap map;
        final BgmInstance sound;
        final boolean held;
        float rampFrom;
        float rampTo;
        long rampStart;
        long rampEnd;
        float applied = Float.NaN;
        boolean fadingOut;
        /** When a held voice starts. */
        long releaseAt;
        volatile boolean cancelled;
        /** The track that takes over on a bar line, and how. */
        Track next;
        int nextAtBeat;
        int nextEvery;
        float nextGain;
        int nextIn;
        int nextOut;
        long nextAt;
        Voice successor;

        private Voice(Track track, BeatMap map, BgmInstance sound, boolean held, float gain) {
            this.track = track;
            this.map = map;
            this.sound = sound;
            this.held = held;
            this.rampFrom = gain;
            this.rampTo = gain;
        }

        static Voice start(Minecraft mc, Track track, BeatMap map, float gain, boolean held) {
            BgmInstance sound = new BgmInstance(track, map.loop(), gain, held);
            mc.getSoundManager().play(sound);
            return sound.bound() ? new Voice(track, map, sound, held, gain) : null;
        }

        /**
         * Hands over to {@code track} on a bar line: on beat {@code atBeat} if that is still ahead, otherwise on the
         * next multiple of {@code every} beats. The next track reaches {@code gain} {@code inBeats} after the bar line
         * (on it when 0); this one is gone {@code outBeats} after it.
         */
        void then(Track track, int atBeat, int every, float gain, int inBeats, int outBeats) {
            dropNext();
            next = track;
            nextAtBeat = atBeat;
            nextEvery = every;
            nextGain = gain;
            nextIn = inBeats;
            nextOut = outBeats;
        }

        void dropNext() {
            if (successor != null) {
                successor.stop(Minecraft.getInstance());
                successor = null;
            }
            next = null;
            nextAt = 0L;
        }

        long startedAt() {
            return sound.startedAt();
        }

        boolean started() {
            return startedAt() != 0L;
        }

        boolean ended() {
            return sound.ended();
        }

        double beatAt(long time) {
            return map.beatAt((time - startedAt()) / (double) SECOND);
        }

        long timeOfBeat(double beat) {
            return startedAt() + (long) (map.secondsAt(beat) * SECOND);
        }

        double targetBeat(long now) {
            double earliest = beatAt(now + MIN_LEAD);
            if (nextAtBeat >= 0 && nextAtBeat >= earliest) {
                return nextAtBeat;
            }
            int every = nextEvery > 0 ? nextEvery : 4;
            return Math.ceil(earliest / every) * every;
        }

        float gain(long now) {
            if (now <= rampStart) {
                return rampFrom;
            }
            if (now >= rampEnd) {
                return rampTo;
            }
            return Mth.lerp((now - rampStart) / (float) (rampEnd - rampStart), rampFrom, rampTo);
        }

        void rampTo(float to, long duration, long now) {
            rampTo(to, duration, now, now);
        }

        /** A straight ramp from the current level to {@code to}, starting at {@code at} (not before now). */
        void rampTo(float to, long duration, long now, long at) {
            rampFrom = gain(now);
            rampStart = Math.max(now, at);
            rampEnd = rampStart + Math.max(0L, duration);
            rampTo = to;
            fadingOut = false;
        }

        /** The fade a track without an ending of its own gets over its last beats. */
        float tail(long now) {
            if (track.tailBeats <= 0 || !map.hasGrid() || !started()) {
                return 1.0F;
            }
            double length = track.tailBeats * map.beatSeconds();
            double into = (now - startedAt()) / (double) SECOND - (map.duration() - length);
            return into <= 0.0 ? 1.0F : (float) Mth.clamp(1.0 - into / length, 0.0, 1.0);
        }

        void stop(Minecraft mc) {
            cancelled = true;
            dropNext();
            mc.getSoundManager().stop(sound);
        }
    }
}
