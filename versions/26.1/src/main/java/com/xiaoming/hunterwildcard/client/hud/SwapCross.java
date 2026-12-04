package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;

/**
 * The moment "Space Shift" swaps everyone's spot, drawn as a post effect over the world ({@link ScreenFx}). The notice
 * arrives with the teleport, so the cut is hidden under a white flash like a lightning strike: fully white on the
 * first frame, then the new spot shows through as it fades, dipping a little darker for a moment, with a weaker second
 * flash some 110 ms in. Meanwhile the view, pushed toward the centre and smeared and split into colour fringes, settles
 * while it shakes, and two rings bend it like a lens as they sweep out from the centre to the corners, the first with a
 * thin lime line at its front; all over in 480 ms. Without flashes there is no white; with reduced motion nothing is shown. Played with the swap
 * sound.
 */
public final class SwapCross {
    private static final long CROSS_MS = 480L;

    private static long startedAt = -100_000L;

    private SwapCross() {
    }

    /** The swap happened now. */
    public static void start() {
        startedAt = Ui.now();
        Sfx.play(Sfx.SWAP, 0.8F);
    }

    /** Shows the swap as it is {@code elapsedMs} after it started, without the sound: for screenshots. */
    public static void seek(long elapsedMs) {
        startedAt = Ui.now() - elapsedMs;
    }

    /** When the last swap started ({@link Ui#now()} time), for the tests. */
    public static long startedAt() {
        return startedAt;
    }

    static void reset() {
        startedAt = -100_000L;
    }

    /** Adds this swap's strengths for {@link ScreenFx}. */
    static void fx(long now, float[] values) {
        long rt = now - startedAt;
        if (rt < 0 || rt >= CROSS_MS || Ui.reduce()) {
            return;
        }
        double frames = rt / Ui.FRAME_MS;
        values[ScreenFx.WARP] = ScreenFx.pulse(rt, 60);
        // The rings are fast at first and slow down; 1.4 screen heights from the centre is past the corners.
        values[ScreenFx.RING] = (float) (1.4 * (1.0 - Math.pow(0.9, frames)) / 1.5);
        values[ScreenFx.RING_AMOUNT] = 1.0F - rt / (float) CROSS_MS;
        float shake = 0.9F * ScreenFx.pulse(rt, 100);
        values[ScreenFx.SHAKE_X] += shake * ScreenFx.shake(rt, 0);
        values[ScreenFx.SHAKE_Y] += shake * ScreenFx.shake(rt, 1);
        if (Ui.flashes()) {
            values[ScreenFx.WHITE] = Math.max(values[ScreenFx.WHITE], ScreenFx.strike(rt, 110, 0.6));
            values[ScreenFx.DARK] = Math.max(values[ScreenFx.DARK], ScreenFx.afterDark(rt));
        }
    }
}
