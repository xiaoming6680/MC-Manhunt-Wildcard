package com.xiaoming.hunterwildcard.client.console;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The lean bar shared by the console's card page and the lobby's ban step: three segments (hunter, neutral, runner)
 * as long as their card counts, which ease fast then slow to new counts; marks at the middle for balance; a pointer
 * above that swings to the overall tilt with one visible overshoot; and the hunter, even and runner labels below. Only
 * axis-aligned rectangles, so nothing is jagged on the pixel grid. Each segment is drawn by the caller, which adds
 * what its screen needs on top of the lean colour.
 */
public final class LeanBar {
    /** From the bar's top to the pointer's top. */
    public static final int POINTER = 7;
    /** From the bar's bottom to the labels' top. */
    public static final int LABEL_GAP = 3;

    /** Draws one segment {@code w} wide at {@code x}; {@code barX} is where the whole bar starts. */
    @FunctionalInterface
    public interface Segment {
        void draw(GuiGraphicsExtractor g, int lean, int x, int w, int barX, int barY, int barH, int count);
    }

    private float[] seg;
    /** The pointer's position and velocity in units of half the bar; NaN until the first frame. */
    private float tilt = Float.NaN;
    private float tiltV;
    private long lastFrame;

    /** Starts over at the next frame: the segments and the pointer jump to the counts they are given. */
    public void reset() {
        seg = null;
        tilt = Float.NaN;
        tiltV = 0;
        lastFrame = 0;
    }

    /** Pushes the pointer: positive towards the runners' side, in half-bar units per 1/60 s. */
    public void kick(float velocity) {
        if (!Float.isNaN(tilt)) {
            tiltV += velocity;
        }
    }

    /**
     * Draws the bar with its top at {@code barY}; the pointer sits {@link #POINTER} above it and the labels
     * {@link #LABEL_GAP} below it. {@code counts} holds the hunter, neutral and runner card counts. Returns
     * runner-leaning minus hunter-leaning cards.
     */
    public int draw(GuiGraphicsExtractor g, Font font, int x, int barY, int w, int barH, int[] counts, long now,
            Segment segment) {
        long sinceLast = now - lastFrame;
        float dt = lastFrame == 0 || sinceLast > 250 ? Ui.FRAME_MS : sinceLast;
        lastFrame = now;
        if (seg == null) {
            seg = new float[]{counts[0], counts[1], counts[2]};
        }
        for (int i = 0; i < 3; i++) {
            seg[i] = Ui.reduce() ? counts[i] : seg[i] + (counts[i] - seg[i]) * (float) (1 - Math.pow(0.6, dt / Ui.FRAME_MS));
        }
        float sum = Math.max(1, seg[0] + seg[1] + seg[2]);
        int wH = Math.round(w * seg[0] / sum);
        int wR = Math.round(w * seg[2] / sum);
        int wN = w - wH - wR;
        int[] starts = {x, x + wH, x + wH + wN};
        int[] widths = {wH, wN, wR};
        Ui.fill(g, x - 1, barY - 1, x + w + 1, barY + barH + 1, Ui.INK);
        for (int i = 0; i < 3; i++) {
            segment.draw(g, i, starts[i], widths[i], x, barY, barH, counts[i]);
        }
        int cx = Math.round(x + w / 2.0F);
        Ui.fill(g, cx, barY - 3, cx + 1, barY, Ui.alpha(Ui.PAPER, 0.45F));
        Ui.fill(g, cx, barY + barH, cx + 1, barY + barH + 3, Ui.alpha(Ui.PAPER, 0.45F));
        float target = Math.max(-1, Math.min(1, (counts[2] - counts[0]) / (float) Math.max(1, counts[0] + counts[2])));
        swing(target, dt);
        int nx = Math.round(cx + Math.max(-1.15F, Math.min(1.15F, tilt)) * (w / 2.0F - 4));
        for (int r = 0; r < 4; r++) {
            Ui.fill(g, nx - 3 + r, barY - POINTER + r, nx + 4 - r, barY - POINTER + 1 + r, Ui.PAPER);
        }
        int ly = barY + barH + LABEL_GAP;
        String left = CardFace.leanLabel(0);
        String mid = ConsoleScreen.tr("console.wild.even");
        String right = CardFace.leanLabel(2);
        int mx = cx - font.width(mid) / 2;
        Ui.text(g, font, left, x, ly, Ui.HUNT, false);
        if (mx > x + font.width(left) + 2 && mx + font.width(mid) < x + w - font.width(right) - 2) {
            Ui.text(g, font, mid, mx, ly, Ui.DIM, false);
        }
        Ui.text(g, font, right, x + w - font.width(right), ly, Ui.RUN, false);
        return counts[2] - counts[0];
    }

    /** Damped swing towards {@code target} with one visible overshoot, stepped per 1/60 s of elapsed time. */
    private void swing(float target, float dt) {
        if (Float.isNaN(tilt) || Ui.reduce()) {
            tilt = target;
            tiltV = 0;
            return;
        }
        float steps = dt / Ui.FRAME_MS;
        while (steps > 0) {
            float h = Math.min(1, steps);
            tiltV += ((target - tilt) * 0.16F - tiltV * 0.3F) * h;
            tilt += tiltV * h;
            steps -= h;
        }
    }
}
