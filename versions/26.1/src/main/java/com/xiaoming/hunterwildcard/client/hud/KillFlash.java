package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;

/**
 * The kill flash, seen only by the player who landed the killing blow on an opponent, drawn as a post effect over the
 * world ({@link ScreenFx}), so the HUD stays as it is. It strikes like lightning: the view burns out to white on the
 * first frame, falls back through a lime afterglow (dark parts ink, bright parts lime) that dips a little darker for a
 * moment, and flashes once more, weaker, some 120 ms in; meanwhile it jumps toward the centre with colour fringes,
 * shakes, and the edges darken. All over in about 400 ms. A kill flash starts at most once a second, so with the second flash there are never more than three
 * flashes a second. Without flashes (the flash setting or "Hide Lightning Flashes") the white and the lime are left
 * out; with reduced motion nothing is shown.
 */
public final class KillFlash {
    private static final long FX_MS = 400L;
    private static final long MIN_GAP_MS = 1000L;

    private static long startedAt = -100_000L;

    private KillFlash() {
    }

    /** This player just killed an opponent. */
    public static void start() {
        long now = Ui.now();
        if (now - startedAt >= MIN_GAP_MS) {
            startedAt = now;
        }
    }

    /** Shows the flash as it is {@code elapsedMs} after it started: for screenshots. */
    public static void seek(long elapsedMs) {
        startedAt = Ui.now() - elapsedMs;
    }

    static void reset() {
        startedAt = -100_000L;
    }

    /** When the last flash started ({@link Ui#now()} time), for the tests. */
    public static long startedAt() {
        return startedAt;
    }

    /** Adds this flash's strengths for {@link ScreenFx}. */
    static void fx(long now, float[] values) {
        long rt = now - startedAt;
        if (rt < 0 || rt >= FX_MS || Ui.reduce()) {
            return;
        }
        values[ScreenFx.PUNCH] = ScreenFx.pulse(rt, 60);
        values[ScreenFx.EDGES] = 0.6F * ScreenFx.pulse(rt, 150);
        float shake = ScreenFx.pulse(rt, 80);
        values[ScreenFx.SHAKE_X] += shake * ScreenFx.shake(rt, 2);
        values[ScreenFx.SHAKE_Y] += shake * ScreenFx.shake(rt, 3);
        if (Ui.flashes()) {
            // The lime outlasts the white, so it shows as the white falls off.
            values[ScreenFx.TINT] = 0.8F * ScreenFx.pulse(rt, 90);
            values[ScreenFx.WHITE] = Math.max(values[ScreenFx.WHITE], ScreenFx.strike(rt, 120, 0.7));
            values[ScreenFx.DARK] = Math.max(values[ScreenFx.DARK], ScreenFx.afterDark(rt));
        }
    }
}
