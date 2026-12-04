package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.intro.IntroScreen;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.lwjgl.glfw.GLFW;

/**
 * The new-player tutorial ({@code HW_INTRO_TEST_ONLY=1}). The tutorial opens by itself the first time a world with
 * the mod is entered, the cold open is screenshotted at fixed moments, every step is played through with real clicks
 * and key presses (picking a side, catching the runner, drawing a card, pressing the three keys), leaving marks it as
 * seen, and the console's Display page opens it again. Then, in English, at GUI scale 2 and in a small window, the
 * cold open midway (its skip line has to stay readable on the halves) and settled and every step, and the
 * reduced-motion end state. How the tutorial's Chinese strings wrap is checked with the rest of the mod's by
 * {@link TextWrapAssertions} in the console suite.
 */
public final class IntroClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_INTRO_TEST_ONLY")) {
            return;
        }
        c.getInput().resizeWindow(1920, 1080);
        setLanguage(c, "zh_cn");
        c.runOnClient(client -> DisplayPreferences.get.introSeen = false);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            // The gate waits for the world to be drawn; the tutorial then pauses the world, so the test does not wait
            // for the chunks itself (they would never finish loading behind the paused screen).
            c.waitFor(client -> client.screen instanceof IntroScreen, 400);
            // The music director has its tick before the tutorial's gate, so it takes up the cue on the next tick.
            c.waitTicks(2);
            check(c.computeOnClient(client -> MusicDirector.scene() == MusicDirector.Scene.INTRO
                    || !DisplayPreferences.get.modMusic), "The tutorial cues its music while it is open");
            check(c.computeOnClient(client -> client.levelRenderer.hasRenderedAllSections()),
                    "The tutorial opens once the world has been drawn");
            coldOpen(c, "");
            sides(c);
            chase(c);
            deck(c);
            keys(c);
            start(c);
            replay(c);
            settledSteps(c, "en-", () -> setLanguage(c, "en_us"));
            setLanguage(c, "zh_cn");
            int scale = c.computeOnClient(client -> client.options.guiScale().get());
            settledSteps(c, "gui2-", () -> c.runOnClient(client -> client.options.guiScale().set(2)));
            c.runOnClient(client -> client.options.guiScale().set(scale));
            c.getInput().resizeWindow(854, 480);
            c.waitTicks(5);
            settledSteps(c, "small-", () -> { });
            c.getInput().resizeWindow(1920, 1080);
            c.waitTicks(5);
            reducedMotion(c);
            setLanguage(c, "en_us");
        }
    }

    /** The cold open at fixed moments of its timeline, then settled with its two buttons. */
    private static void coldOpen(ClientGameTestContext c, String p) {
        check(c.computeOnClient(client -> ((IntroScreen) client.screen).act() == -1), "Tutorial starts with the cold open");
        for (int ms : new int[]{300, 640, 1150, 1750, 2340, 2440, 2960, 3400}) {
            c.runOnClient(client -> ((IntroScreen) client.screen).seekOpening(ms));
            c.takeScreenshot(p + "intro-open-" + ms);
        }
        c.runOnClient(client -> ((IntroScreen) client.screen).seekOpening(6000));
        c.waitTicks(2);
        c.takeScreenshot(p + "intro-open-settled");
    }

    /** Step 1: hovering each half, then picking the hunters with a click. */
    private static void sides(ClientGameTestContext c) {
        click(c, "start");
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 0, 40);
        c.waitTicks(2);
        c.takeScreenshot("intro-sides-entering");
        waitMillis(c, 700);
        c.takeScreenshot("intro-sides");
        symmetric(c, "at rest");
        int[] r = rect(c, "sides");
        cursor(c, r[0] + (r[2] - r[0]) * 0.2, (r[1] + r[3]) / 2.0);
        waitMillis(c, 500);
        c.takeScreenshot("intro-sides-hover-hunter");
        symmetric(c, "with the hunters under the mouse");
        cursor(c, r[0] + (r[2] - r[0]) * 0.8, (r[1] + r[3]) / 2.0);
        waitMillis(c, 500);
        c.takeScreenshot("intro-sides-hover-runner");
        symmetric(c, "with the runners under the mouse");
        cursor(c, r[0] + (r[2] - r[0]) * 0.2, (r[1] + r[3]) / 2.0);
        waitMillis(c, 300);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
        c.takeScreenshot("intro-sides-chosen-flash");
        waitMillis(c, 600);
        c.takeScreenshot("intro-sides-chosen");
        check(c.computeOnClient(client -> "hunter".equals(((IntroScreen) client.screen).side())
                && ((IntroScreen) client.screen).actDone()), "Clicking the hunter half picks the hunters");
    }

    /**
     * The two halves are as wide as each other halfway down the sides' contents, whichever side is under the mouse,
     * and the names sit mirrored about the middle: the seam used to turn below the contents and the side under the
     * mouse used to widen, so beside the text the hunters' half was far wider. The compass points into the runners'
     * half (its frames 20 to 28 point up-right to down-right).
     */
    private static void symmetric(ClientGameTestContext c, String when) {
        float[] l = c.computeOnClient(client -> ((IntroScreen) client.screen).sidesLayout());
        check(l != null, "Step 1 reports its layout");
        float left = l[2] - l[0];
        float right = l[1] - l[2];
        check(Math.abs(left - right) <= 2, "Halves equal beside the contents " + when + ": " + left + " / " + right);
        float hunter = l[3] - l[0];
        float runner = l[1] - l[4];
        check(Math.abs(hunter - runner) <= 2, "Names mirrored " + when + ": " + hunter + " / " + runner);
        check(l[5] >= 20 && l[5] <= 28, "Compass points at the runners " + when + ": frame " + l[5]);
    }

    /** Step 2 as a hunter: the fog and the compass, then catching the runner by moving the mouse onto it. */
    private static void chase(ClientGameTestContext c) {
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 1, 40);
        int[] r = rect(c, "next");
        check(r != null, "Next button is drawn");
        waitMillis(c, 800);
        c.takeScreenshot("intro-chase-hunter");
        boolean caught = false;
        for (int i = 0; i < 600 && !caught; i++) {
            float[] target = c.computeOnClient(client -> ((IntroScreen) client.screen).chaseTarget());
            check(target != null, "Chase step reports the runner's position");
            cursor(c, target[0], target[1]);
            c.waitTick();
            caught = c.computeOnClient(client -> ((IntroScreen) client.screen).actDone());
        }
        check(caught, "Moving onto the runner catches it");
        c.takeScreenshot("intro-chase-caught");
        waitMillis(c, 1200);
        c.takeScreenshot("intro-chase-points");
        // The runner's side of the same step: back to step 1, pick the runners, and let the hunter catch the dot.
        c.getInput().pressKey(GLFW.GLFW_KEY_LEFT);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 0, 40);
        waitMillis(c, 400);
        int[] s = rect(c, "sides");
        cursor(c, s[0] + (s[2] - s[0]) * 0.8, (s[1] + s[3]) / 2.0);
        waitMillis(c, 300);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
        check(c.computeOnClient(client -> "runner".equals(((IntroScreen) client.screen).side())), "Picking the runners");
        c.getInput().pressKey(GLFW.GLFW_KEY_RIGHT);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 1, 40);
        waitMillis(c, 800);
        c.takeScreenshot("intro-chase-runner");
        float[] hunter = c.computeOnClient(client -> ((IntroScreen) client.screen).chaseTarget());
        cursor(c, hunter[0], hunter[1]);
        c.waitTicks(3);
        waitMillis(c, 250);
        c.takeScreenshot("intro-chase-runner-hit");
    }

    /** Step 3: a draw with Space (countdown, flight, reveal), a second with a click, and the docked HUD card. */
    private static void deck(ClientGameTestContext c) {
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 2, 40);
        waitMillis(c, 700);
        c.takeScreenshot("intro-deck");
        c.getInput().pressKey(GLFW.GLFW_KEY_SPACE);
        waitMillis(c, 450);
        c.takeScreenshot("intro-deck-countdown");
        waitMillis(c, 600);
        c.takeScreenshot("intro-deck-flip");
        waitMillis(c, 700);
        c.takeScreenshot("intro-deck-face");
        check(c.computeOnClient(client -> ((IntroScreen) client.screen).actDone()), "Drawing a card finishes the step");
        waitMillis(c, 3000);
        c.takeScreenshot("intro-deck-docked");
        click(c, "deck");
        waitMillis(c, 1900);
        c.takeScreenshot("intro-deck-second");
    }

    /** Step 4: the console, shop and status keys pressed with their real bindings (M, B, H by default). */
    private static void keys(ClientGameTestContext c) {
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 3, 40);
        waitMillis(c, 700);
        c.takeScreenshot("intro-keys");
        c.getInput().pressKey(GLFW.GLFW_KEY_M);
        c.waitTicks(2);
        check(c.computeOnClient(client -> client.screen instanceof IntroScreen), "The console key stays in the tutorial");
        waitMillis(c, 600);
        c.takeScreenshot("intro-keys-console");
        c.getInput().pressKey(GLFW.GLFW_KEY_B);
        waitMillis(c, 300);
        c.getInput().pressKey(GLFW.GLFW_KEY_H);
        waitMillis(c, 900);
        c.takeScreenshot("intro-keys-all");
        check(c.computeOnClient(client -> ((IntroScreen) client.screen).actDone()), "Pressing the three keys finishes the step");
    }

    /** Step 5, then "enter the world": the tutorial closes and counts as seen. */
    private static void start(ClientGameTestContext c) {
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitFor(client -> ((IntroScreen) client.screen).act() == 4, 40);
        waitMillis(c, 900);
        c.takeScreenshot("intro-start");
        click(c, "play");
        c.waitTicks(3);
        check(c.computeOnClient(client -> client.screen == null && DisplayPreferences.get.introSeen),
                "Entering the world closes the tutorial and marks it as seen");
    }

    /** The Display page's replay button opens the tutorial again; Esc leaves it at once. */
    private static void replay(ClientGameTestContext c) {
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(5);
        int[] r = null;
        for (int i = 0; i < 6 && r == null; i++) {
            c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
            c.waitTicks(20);
            r = c.computeOnClient(client -> ((ConsoleScreen) client.screen).hitRect("display:replayIntro"));
        }
        check(r != null, "Display page has the replay button");
        c.takeScreenshot("intro-display-replay");
        cursor(c, (r[0] + r[2]) / 2.0, (r[1] + r[3]) / 2.0);
        c.waitTicks(2);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(3);
        check(c.computeOnClient(client -> client.screen instanceof IntroScreen screen && screen.act() == -1),
                "Replay opens the tutorial at its cold open");
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitTicks(3);
        check(c.computeOnClient(client -> client.screen == null), "Esc leaves the cold open");
    }

    /**
     * After {@code setup}: the cold open midway (with its skip line) and settled, and every step settled, opened again
     * from the replay entry.
     */
    private static void settledSteps(ClientGameTestContext c, String p, Runnable setup) {
        setup.run();
        c.runOnClient(client -> com.xiaoming.hunterwildcard.client.intro.IntroGate.replay());
        c.waitTicks(2);
        c.runOnClient(client -> ((IntroScreen) client.screen).seekOpening(1750));
        c.takeScreenshot(p + "intro-open-1750");
        c.runOnClient(client -> ((IntroScreen) client.screen).seekOpening(6000));
        c.waitTicks(2);
        c.takeScreenshot(p + "intro-open-settled");
        for (int i = 0; i < 5; i++) {
            int index = i;
            c.runOnClient(client -> ((IntroScreen) client.screen).goTo(index));
            waitMillis(c, 900);
            c.takeScreenshot(p + "intro-step" + (i + 1));
        }
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(3);
    }

    /**
     * With reduced motion every animation shows its end state: the first frame is already the settled cold open, and
     * step 1's columns stand in place at once.
     */
    private static void reducedMotion(ClientGameTestContext c) {
        c.runOnClient(client -> {
            DisplayPreferences.get.reducedMotion = true;
            com.xiaoming.hunterwildcard.client.intro.IntroGate.replay();
        });
        // Before its turn an element used to wait at its start offset and then jump into place, so step 1's stage
        // and columns stood off to one side for their first frames.
        check(c.computeOnClient(client -> IntroScreen.enter(0L, 4, 16)) == 0,
                "With reduced motion an element stands in place before its turn to slide in");
        c.waitTicks(1);
        c.takeScreenshot("reduced-intro-open");
        c.runOnClient(client -> ((IntroScreen) client.screen).goTo(0));
        c.waitTicks(1);
        c.takeScreenshot("reduced-intro-sides");
        c.runOnClient(client -> ((IntroScreen) client.screen).goTo(2));
        c.waitTicks(1);
        c.takeScreenshot("reduced-intro-deck");
        c.runOnClient(client -> {
            DisplayPreferences.get.reducedMotion = false;
            client.setScreen(null);
        });
        c.waitTicks(3);
    }

    // ---------------------------------------------------------------- helpers

    private static int[] rect(ClientGameTestContext c, String id) {
        return c.computeOnClient(client -> ((IntroScreen) client.screen).hitRect(id));
    }

    /** Clicks the middle of the tutorial's click box {@code id}. */
    private static void click(ClientGameTestContext c, String id) {
        int[] r = rect(c, id);
        check(r != null, "Tutorial draws the click box " + id);
        cursor(c, (r[0] + r[2]) / 2.0, (r[1] + r[3]) / 2.0);
        c.waitTicks(2);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
    }

    /** Puts the mouse at GUI coordinates. */
    private static void cursor(ClientGameTestContext c, double x, double y) {
        double k = c.computeOnClient(client -> client.getWindow().getGuiScale());
        c.getInput().setCursorPos(x * k, y * k);
    }

    private static void setLanguage(ClientGameTestContext c, String code) {
        c.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        c.waitFor(client -> client.getOverlay() == null, 1200);
        c.waitTicks(5);
    }

    private static void waitMillis(ClientGameTestContext c, long millis) {
        long until = System.currentTimeMillis() + millis;
        c.waitFor(client -> System.currentTimeMillis() >= until, 400);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
