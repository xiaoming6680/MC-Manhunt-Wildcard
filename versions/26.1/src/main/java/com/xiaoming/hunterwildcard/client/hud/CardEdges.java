package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;

/**
 * Screen-edge cues of the running card for the player it concerns, drawn under the rest of the HUD.
 *
 * <ul>
 * <li>「悬赏」, for the runner carrying the bounty: a two-pixel magenta frame around the screen, which brightens for
 * three frames every second and a half; reduced motion keeps it at its dim level.</li>
 * <li>「暴露」, for a runner just scanned: magenta corner brackets for 0.6 s after the scan, the first frame in paper.</li>
 * </ul>
 */
public final class CardEdges {
    private static final long PULSE_MS = 1500L;
    private static final long SCAN_MS = 600L;
    private static final int BRACKET = 14;

    private CardEdges() {
    }

    static void render(HudFrame f) {
        if (CardHints.first(CardHintsPayload.BOUNTY_SELF) != null) {
            boolean bright = !Ui.reduce() && f.now % PULSE_MS < 3 * Ui.FRAME_MS;
            int color = Ui.alpha(Ui.MAG, bright ? 0.9F : 0.4F);
            Ui.frame(f.g, 0, 0, f.gw, f.gh, color);
            Ui.frame(f.g, 1, 1, f.gw - 2, f.gh - 2, color);
        }
        long sinceScan = f.now - CardHints.changedAt();
        if (CardHints.first(CardHintsPayload.EXPOSED_SELF) != null && sinceScan >= 0 && sinceScan < SCAN_MS) {
            brackets(f, Ui.first(sinceScan) ? Ui.PAPER : Ui.MAG);
        }
    }

    /** Two-pixel brackets in the four corners, {@link #BRACKET} pixels long, three pixels in from the edges. */
    private static void brackets(HudFrame f, int color) {
        int l = 3;
        int t = 3;
        int r = f.gw - 3;
        int b = f.gh - 3;
        int n = BRACKET;
        Ui.fill(f.g, l, t, l + n, t + 2, color);
        Ui.fill(f.g, l, t, l + 2, t + n, color);
        Ui.fill(f.g, r - n, t, r, t + 2, color);
        Ui.fill(f.g, r - 2, t, r, t + n, color);
        Ui.fill(f.g, l, b - 2, l + n, b, color);
        Ui.fill(f.g, l, b - n, l + 2, b, color);
        Ui.fill(f.g, r - n, b - 2, r, b, color);
        Ui.fill(f.g, r - 2, b - n, r, b, color);
    }
}
