package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;

/**
 * The moment "Space Shift" swaps everyone's spot: two trains of chevrons cross the screen in opposite directions in
 * 220 ms (lime to the right above the centre line, magenta to the left below it), and halfway through one frame of a
 * full-width white line marks the swap itself. Played on the server's swap notice, with the swap sound.
 */
public final class SwapCross {
    private static final long CROSS_MS = 220L;
    private static final long LINE_AT_MS = 100L;
    private static final int TRAIN = 12;
    private static final int TRAIN_LEN = 120;

    private static long startedAt = -100_000L;

    private SwapCross() {
    }

    /** The swap happened now. */
    public static void start() {
        startedAt = Ui.now();
        Sfx.play(Sfx.SWAP, 0.8F);
    }

    static void reset() {
        startedAt = -100_000L;
    }

    static void render(HudFrame f) {
        long rt = f.now - startedAt;
        if (rt < 0 || rt >= CROSS_MS || Ui.reduce()) {
            return;
        }
        float p = rt / (float) CROSS_MS;
        int my = Math.round(f.gh * 0.55F);
        int travel = f.gw + TRAIN_LEN;
        for (int i = 0; i < TRAIN; i++) {
            int xa = Math.round(-TRAIN_LEN + p * travel + i * 10);
            int xb = Math.round(f.gw + TRAIN_LEN - p * travel - i * 10);
            Ui.chevron(f.g, xa, my - 8, 1, Ui.LIME, 7);
            Ui.chevron(f.g, xb, my + 2, -1, Ui.MAG, 7);
        }
        if (rt >= LINE_AT_MS && Ui.first(rt - LINE_AT_MS)) {
            Ui.fill(f.g, 0, my - 1, f.gw, my + 1, Ui.PAPER);
        }
    }
}
