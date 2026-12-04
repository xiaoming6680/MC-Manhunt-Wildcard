package com.xiaoming.hunterwildcard.client.intro;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/**
 * One step of the tutorial: a headline, one short line and a small toy on the stage. A step counts as done once the
 * player has played its toy; the frame lets the player move on either way ("skip step"), so nothing blocks.
 */
interface Act {
    /** The stage box the act draws into, in GUI pixels. */
    record Stage(int x, int y, int w, int h) {
        int cx() {
            return x + w / 2;
        }

        int cy() {
            return y + h / 2;
        }

        int right() {
            return x + w;
        }

        int bottom() {
            return y + h;
        }
    }

    /** Short name on the step chip. */
    String chip();

    String title(IntroScreen s);

    String sub(IntroScreen s);

    /** Called whenever the act becomes the current one (also when coming back to it). */
    default void enter(IntroScreen s) {
    }

    /** Draws the stage; {@code t} is the time since the act became current. */
    void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t);

    boolean done();

    /** A key the act uses itself; true when consumed. */
    default boolean keyPressed(IntroScreen s, KeyEvent input) {
        return false;
    }
}
