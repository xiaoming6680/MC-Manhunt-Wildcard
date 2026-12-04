package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.intro.IntroScreen;
import com.xiaoming.hunterwildcard.client.music.BeatMap;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.MusicDirector.Scene;
import com.xiaoming.hunterwildcard.client.music.MusicDirector.VoiceState;
import com.xiaoming.hunterwildcard.client.music.Track;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.Arrays;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;

/**
 * The mod's music ({@code HW_MUSIC_TEST_ONLY=1} runs only this). A build without the private music stays silent and
 * leaves the game's own music alone. A build with it plays the title music and fades it out while the world loads (gone
 * before the world is entered, with the game's own music kept out meanwhile); hands over from one track to the next on
 * a bar line of the first, to within a few milliseconds, and lets the next track go when the handover is called off
 * before the bar line; plays the result track of the own side and fades it out when the result
 * ends, fades the defeat track over its last bar and does not start it again; stops when the music switch is turned
 * off; plays the lobby loop, quieter, while the tutorial is open and fades it out when it closes; and on the title
 * screen again fades the title loop in.
 */
public final class MusicClientGameTest implements FabricClientGameTest {
    /** How far the second track's first beat may land from the first track's bar line. */
    private static final double HANDOVER_TOLERANCE_MS = 5.0;
    /** What the client saw on each tick while the world loaded, recorded by a tick listener. */
    private static volatile boolean watchingLoad;
    private static int loadingTicks;
    private static boolean titleWhileLoading;
    private static boolean gameMusicWhileLoading;
    private static float lastLoadingGain = -1.0F;
    private static boolean listening;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_MUSIC_TEST_ONLY")) {
            return;
        }
        if (!c.computeOnClient(client -> MusicDirector.available())) {
            withoutMusic(c);
            return;
        }
        title(c);
        watchLoading(c);
        try (TestSingleplayerContext world = c.worldBuilder().create()) {
            loadedWorld(c);
            world.getClientLevel().waitForChunksRender();
            waitFor(c, "the title music to stop in a world", client -> MusicDirector.voices().isEmpty(), 100);
            barLineHandover(c);
            cancelledHandover(c);
            result(c);
            switchedOff(c);
            c.runOnClient(client -> MusicDirector.end(Scene.HUNTER_WAIT));
            tutorial(c);
        }
        waitFor(c, "the title loop to start again", client -> mainStarted(Track.MENU_LOOP), 200);
    }

    /** Builds without the music: no track resolves, nothing plays and the game's own music is not held back. */
    private static void withoutMusic(ClientGameTestContext c) {
        HunterWildcardMod.LOGGER.info("Music test: this build has no music, so only the silent path is checked");
        c.waitTicks(40);
        require(c, "no track resolves without the music",
                client -> Arrays.stream(Track.values()).noneMatch(MusicDirector::available));
        require(c, "nothing plays and the game's music is not held back",
                client -> MusicDirector.voices().isEmpty() && !MusicDirector.holdsMusic());
    }

    /** The title screen plays the entrance or (after it) the loop, its beat clock runs, and the game's music keeps out. */
    private static void title(ClientGameTestContext c) {
        waitFor(c, "the title music to start",
                client -> mainStarted(Track.MENU_INTRO) || mainStarted(Track.MENU_LOOP), 200);
        double first = c.computeOnClient(client -> MusicDirector.playing().orElseThrow().beat());
        c.waitTicks(40);
        double second = c.computeOnClient(client -> MusicDirector.playing().orElseThrow().beat());
        double beats = second - first;
        double expected = 2.0 / c.computeOnClient(client -> MusicDirector.beatMap(Track.MENU_LOOP)).beatSeconds();
        if (Math.abs(beats - expected) > 0.6) {
            throw new AssertionError("Music: the beat clock moved " + beats + " beats in two seconds, not about " + expected);
        }
        require(c, "the game's own music keeps out while the title music plays",
                client -> client.getMusicManager().getCurrentMusicTranslationKey() == null);
    }

    /**
     * Starts recording, on every client tick while a world loads (no level yet, the integrated server up), the scene,
     * whether the game's own music plays and the level of the title music.
     */
    private static void watchLoading(ClientGameTestContext c) {
        c.runOnClient(client -> {
            loadingTicks = 0;
            titleWhileLoading = false;
            gameMusicWhileLoading = false;
            lastLoadingGain = -1.0F;
            watchingLoad = true;
            if (!listening) {
                listening = true;
                ClientTickEvents.END_CLIENT_TICK.register(MusicClientGameTest::recordLoading);
            }
        });
    }

    private static void recordLoading(Minecraft client) {
        if (!watchingLoad || client.level != null || client.getSingleplayerServer() == null) {
            return;
        }
        loadingTicks++;
        titleWhileLoading |= MusicDirector.scene() == Scene.TITLE;
        gameMusicWhileLoading |= client.getMusicManager().getCurrentMusicTranslationKey() != null;
        lastLoadingGain = (float) MusicDirector.voices().stream()
                .filter(v -> v.track() == Track.MENU_INTRO || v.track() == Track.MENU_LOOP)
                .mapToDouble(VoiceState::gain).max().orElse(0.0);
    }

    /**
     * The world has loaded: the title music faded out while it loaded instead of being cut off when the game stopped
     * every sound on entering it, and the game's own menu music did not start in between.
     */
    private static void loadedWorld(ClientGameTestContext c) {
        c.runOnClient(client -> watchingLoad = false);
        int ticks = c.computeOnClient(client -> loadingTicks);
        float gain = c.computeOnClient(client -> lastLoadingGain);
        HunterWildcardMod.LOGGER.info("Music test: the world loaded in {} ticks; the title music was at {} on the last one",
                ticks, String.format("%.3f", gain));
        require(c, "the title music is not wanted while the world loads", client -> !titleWhileLoading);
        require(c, "the game's own music keeps out while the world loads", client -> !gameMusicWhileLoading);
        // The fade takes 1.5 s; a load that short cannot show the end of it.
        if (ticks > 40 && gain > 0.02F) {
            throw new AssertionError("Music: the title music was still at " + gain + " when the world was entered");
        }
    }

    /** The tutorial plays the lobby loop at its quieter level while it is open, and lets it go when it closes. */
    private static void tutorial(ClientGameTestContext c) {
        waitFor(c, "the waiting music to fade out", client -> MusicDirector.voices().isEmpty(), 100);
        c.runOnClient(client -> client.setScreen(new IntroScreen()));
        waitFor(c, "the tutorial's music to start", client -> MusicDirector.scene() == Scene.INTRO
                && mainStarted(Track.LOBBY_LOOP), 100);
        waitFor(c, "the tutorial's music to reach its level", client -> MusicDirector.voices().stream()
                .anyMatch(v -> v.main() && v.track() == Track.LOBBY_LOOP && v.gain() > 0.55F && v.gain() <= 0.61F), 120);
        c.runOnClient(client -> client.setScreen(null));
        waitFor(c, "the tutorial's music to fade out when it closes", client -> MusicDirector.scene() != Scene.INTRO
                && MusicDirector.voices().isEmpty(), 100);
    }

    /** The lobby loop hands over to the entrance on its next bar line: the entrance's first beat lands on it. */
    private static void barLineHandover(ClientGameTestContext c) {
        c.runOnClient(client -> MusicDirector.cue(Scene.HUNTER_WAIT));
        waitFor(c, "the lobby loop to start", client -> mainStarted(Track.LOBBY_LOOP), 100);
        c.waitTicks(30);
        long loopStart = c.computeOnClient(client -> startedAt(Track.LOBBY_LOOP));
        c.runOnClient(client -> MusicDirector.cue(Scene.LOBBY_COUNTDOWN));
        waitFor(c, "the entrance to take over", client -> startedAt(Track.LOBBY_IN) != 0L, 100);
        long entranceStart = c.computeOnClient(client -> startedAt(Track.LOBBY_IN));
        BeatMap loop = c.computeOnClient(client -> MusicDirector.beatMap(Track.LOBBY_LOOP));
        BeatMap entrance = c.computeOnClient(client -> MusicDirector.beatMap(Track.LOBBY_IN));
        double bar = 4.0 * loop.beatSeconds();
        double gap = (entranceStart - loopStart) / 1e9 + entrance.offset() - loop.offset();
        double offMs = (gap / bar - Math.round(gap / bar)) * bar * 1000.0;
        HunterWildcardMod.LOGGER.info("Music test: the entrance's first beat landed {} ms from bar {} of the loop",
                String.format("%.2f", offMs), Math.round(gap / bar));
        if (Math.abs(offMs) > HANDOVER_TOLERANCE_MS || Math.round(gap / bar) < 1) {
            throw new AssertionError("Music: the handover landed " + offMs + " ms from a bar line (gap " + gap + " s)");
        }
        waitFor(c, "the lobby loop to fade out after the handover",
                client -> MusicDirector.voices().stream().noneMatch(v -> v.track() == Track.LOBBY_LOOP), 60);
    }

    /**
     * A handover called off before its bar line (a countdown stopped just after it started): the next track, held until
     * then, is let go at once rather than left behind as a voice that never plays and keeps the music from ending.
     */
    private static void cancelledHandover(ClientGameTestContext c) {
        c.runOnClient(client -> MusicDirector.cue(Scene.HUNTER_WAIT));
        waitFor(c, "the lobby loop to start again", client -> mainStarted(Track.LOBBY_LOOP), 100);
        c.runOnClient(client -> MusicDirector.cue(Scene.LOBBY_COUNTDOWN));
        // Called off in the same client task that sees the entrance held, so the bar line cannot pass in between.
        waitFor(c, "the entrance to be held for the bar line and then called off", client -> {
            boolean held = MusicDirector.voices().stream().anyMatch(v -> v.track() == Track.LOBBY_IN && v.startedAt() == 0L);
            if (held) {
                MusicDirector.cue(Scene.HUNTER_WAIT);
            }
            return held;
        }, 40);
        waitFor(c, "the called-off entrance to be let go", client -> MusicDirector.voices().stream()
                .noneMatch(v -> v.track() == Track.LOBBY_IN && v.startedAt() == 0L), 40);
        require(c, "the lobby loop plays on", client -> mainStarted(Track.LOBBY_LOOP));
    }

    /** Winning plays the victory track until the result ends; losing fades over the last bar and stays silent. */
    private static void result(ClientGameTestContext c) {
        c.runOnClient(client -> MusicDirector.cue(Scene.RESULT_WIN));
        waitFor(c, "the victory track to start", client -> mainStarted(Track.VICTORY), 100);
        c.runOnClient(client -> MusicDirector.end(Scene.RESULT_WIN));
        waitFor(c, "the victory track to fade out when the result ends", client -> MusicDirector.voices().isEmpty(), 60);

        c.runOnClient(client -> MusicDirector.cue(Scene.RESULT_LOSE));
        waitFor(c, "the defeat track to start", client -> mainStarted(Track.DEFEAT), 100);
        BeatMap defeat = c.computeOnClient(client -> MusicDirector.beatMap(Track.DEFEAT));
        double fadeFrom = defeat.duration() - 4.0 * defeat.beatSeconds();
        waitFor(c, "the defeat track to reach its last bar",
                client -> MusicDirector.playing().map(p -> p.seconds() > fadeFrom + 0.8).orElse(false), 300);
        require(c, "the defeat track fades over its last bar", client -> MusicDirector.voices().stream()
                .anyMatch(v -> v.track() == Track.DEFEAT && v.gain() < 0.6F));
        waitFor(c, "the defeat track to end", client -> MusicDirector.voices().isEmpty(), 60);
        c.waitTicks(60);
        require(c, "a track that ended by itself does not start again",
                client -> MusicDirector.voices().isEmpty() && !MusicDirector.holdsMusic());
        c.runOnClient(client -> MusicDirector.end(Scene.RESULT_LOSE));
    }

    /** Turning the music off fades out what plays; on again, the scene's music comes back. */
    private static void switchedOff(ClientGameTestContext c) {
        c.runOnClient(client -> MusicDirector.cue(Scene.HUNTER_WAIT));
        waitFor(c, "the waiting music to start", client -> mainStarted(Track.LOBBY_LOOP), 100);
        // Only in memory: the saved preferences of the test instance stay as they are.
        c.runOnClient(client -> DisplayPreferences.get.modMusic = false);
        waitFor(c, "the music to stop when switched off", client -> MusicDirector.voices().isEmpty(), 60);
        c.runOnClient(client -> DisplayPreferences.get.modMusic = true);
        waitFor(c, "the music to come back when switched on", client -> mainStarted(Track.LOBBY_LOOP), 100);
    }

    private static boolean mainStarted(Track track) {
        return MusicDirector.voices().stream().anyMatch(v -> v.main() && v.track() == track && v.startedAt() != 0L);
    }

    private static long startedAt(Track track) {
        return MusicDirector.voices().stream().filter(v -> v.track() == track && v.startedAt() != 0L)
                .mapToLong(VoiceState::startedAt).findFirst().orElse(0L);
    }

    private static void waitFor(ClientGameTestContext c, String what, Predicate<Minecraft> condition, int maxTicks) {
        for (int i = 0; i <= maxTicks; i++) {
            if (c.computeOnClient(condition::test)) {
                return;
            }
            c.waitTick();
        }
        throw new AssertionError("Music: timed out after " + maxTicks + " ticks waiting for " + what);
    }

    private static void require(ClientGameTestContext c, String what, Predicate<Minecraft> check) {
        if (!c.computeOnClient(check::test)) {
            throw new AssertionError("Music: " + what);
        }
    }
}
