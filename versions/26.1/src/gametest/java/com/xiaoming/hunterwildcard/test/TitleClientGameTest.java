package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.title.TitleSkin;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/**
 * The title screen ({@code HW_TITLE_TEST_ONLY=1} runs only this). The game's title screen carries the mod's look: the
 * entrance is screenshotted at fixed beats, from the copy of the loading screen through the cracked logo, the gathering
 * blocks, the landing letters and the card flip to the drop and the buttons arriving; then settled at three window
 * sizes and in English. The Singleplayer button still opens the world list and the title comes back with its look; with
 * the look switched off the game's own title screen shows, and with reduced motion the look shows settled at once.
 */
public final class TitleClientGameTest implements FabricClientGameTest {
    /**
     * Beats of the entrance to screenshot: hold, crack and its widening, recede, burst, gather with speed lines, land,
     * the card falling and turned, a beat punch, the first button outline, a riser pulse, all outlines, breath, the drop's
     * impact frame, its speed lines, the rows slamming in, settling.
     */
    private static final double[] KEYFRAMES = {-1.0, 0.45, 1.6, 2.75, 4.2, 6.6, 7.9, 8.25, 9.0, 9.4, 11.1, 13.1, 14.0,
            15.2, 15.8, 16.0, 16.06, 16.6, 17.2, 19.4};

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_TITLE_TEST_ONLY")) {
            return;
        }
        c.getInput().resizeWindow(1920, 1080);
        setLanguage(c, "zh_cn");
        c.waitFor(client -> client.screen instanceof TitleScreen, 200);
        check(c.computeOnClient(client -> TitleSkin.of(client.screen) != null), "The title screen carries the mod's look");

        for (double beat : KEYFRAMES) {
            c.runOnClient(client -> TitleSkin.freezeAt(beat));
            c.waitTicks(2);
            c.takeScreenshot("title-beat-" + label(beat));
        }
        c.runOnClient(client -> {
            TitleSkin.freezeAt(null);
            TitleSkin.of(client.screen).settle();
        });
        c.waitTicks(4);
        c.takeScreenshot("title-settled");
        c.getInput().resizeWindow(1280, 720);
        c.waitTicks(4);
        c.takeScreenshot("title-settled-1280");
        c.getInput().resizeWindow(854, 480);
        c.waitTicks(4);
        c.takeScreenshot("title-settled-small");
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(4);
        setLanguage(c, "en_us");
        c.takeScreenshot("title-settled-en");
        setLanguage(c, "zh_cn");

        singleplayer(c);
        vanilla(c);
        reducedMotion(c);
        setLanguage(c, "en_us");
    }

    /**
     * One button is lit at a time: Singleplayer while the mouse is on no button, the hovered one otherwise. Then a click
     * on Singleplayer opens the world list (the world creation screen when there are no worlds yet); back again, the
     * title has its look and settles.
     */
    private static void singleplayer(ClientGameTestContext c) {
        String label = c.computeOnClient(client -> I18n.get("menu.singleplayer"));
        String multi = c.computeOnClient(client -> I18n.get("menu.multiplayer"));
        check(label.equals(c.computeOnClient(client -> TitleSkin.of(client.screen).litLabel())),
                "With the mouse on no button, Singleplayer is lit");
        int[] m = c.computeOnClient(client -> TitleSkin.of(client.screen).buttonRect(multi));
        check(m != null, "The Multiplayer button is in the column");
        cursor(c, m[0] + m[2] / 2.0, m[1] + m[3] / 2.0);
        c.waitTicks(3);
        check(multi.equals(c.computeOnClient(client -> TitleSkin.of(client.screen).litLabel())),
                "The hovered button is lit, and only that one");
        c.takeScreenshot("title-hover");
        int[] r = c.computeOnClient(client -> TitleSkin.of(client.screen).buttonRect(label));
        check(r != null, "The Singleplayer button is in the column");
        cursor(c, r[0] + r[2] / 2.0, r[1] + r[3] / 2.0);
        c.waitTicks(3);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitFor(client -> client.screen instanceof SelectWorldScreen || client.screen instanceof CreateWorldScreen, 100);
        c.takeScreenshot("title-singleplayer");
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitFor(client -> client.screen instanceof TitleScreen, 100);
        check(c.computeOnClient(client -> TitleSkin.of(client.screen) != null), "Back from the world list, the title has its look");
        c.waitFor(client -> TitleSkin.of(client.screen).settled(), 100);
        cursor(c, 0, 0);
    }

    /** With the look switched off a new title screen is the game's own; switched on again, ours comes back short. */
    private static void vanilla(ClientGameTestContext c) {
        c.runOnClient(client -> {
            DisplayPreferences.get.customTitle = false;
            client.setScreen(new TitleScreen());
        });
        c.waitTicks(10);
        check(c.computeOnClient(client -> client.screen instanceof TitleScreen && TitleSkin.of(client.screen) == null),
                "With the look switched off the title screen is the game's own");
        c.takeScreenshot("title-vanilla");
        c.runOnClient(client -> {
            DisplayPreferences.get.customTitle = true;
            client.setScreen(new TitleScreen());
        });
        c.waitTicks(2);
        check(c.computeOnClient(client -> TitleSkin.of(client.screen) != null && !TitleSkin.of(client.screen).relay()),
                "A later title screen plays the short entrance, not the hand-over from the loading screen");
        c.waitFor(client -> TitleSkin.of(client.screen).settled(), 100);
    }

    /** With reduced motion the title shows settled from its first frame. */
    private static void reducedMotion(ClientGameTestContext c) {
        c.runOnClient(client -> {
            DisplayPreferences.get.reducedMotion = true;
            client.setScreen(new TitleScreen());
        });
        c.waitTicks(2);
        check(c.computeOnClient(client -> TitleSkin.of(client.screen).settled()), "Reduced motion shows the title settled at once");
        c.takeScreenshot("title-reduced");
        c.runOnClient(client -> DisplayPreferences.get.reducedMotion = false);
    }

    private static String label(double beat) {
        return beat < 0 ? "hold" : String.format(java.util.Locale.ROOT, "%05.2f", beat).replace('.', '_');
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

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
