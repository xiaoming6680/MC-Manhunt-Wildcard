package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.music.RoundMusic;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The turning points of a running round ({@link RoundMoments}), each a band across the upper third of the screen where
 * the round-start band runs, in its language: the dark band lands with one paper frame and a hairline of the moment's
 * colour along both edges; the moment's English label rises above it, lime for one frame; a slab in the moment's colour
 * opens from the centre fast-then-slow (paper for its first two frames) with the title on it, which lands at its
 * largest and drops back in two-frame steps; the line under the band follows. After {@value #HOLD_MS} ms the band folds
 * shut onto its centre line in four one-frame steps.
 *
 * <p>The heavy moments (late game, a runner out, the last runner, the End) also punch the world in, darken its edges
 * and shake it for a moment ({@link ScreenFx}), without a white flash: the players are in the middle of the chase.
 * Moments wait in turn, and while another band holds that part of the screen (the round start, a duel's countdown and
 * its bar sliding up, the death band, a wildcard's countdown and reveal, an encounter card's reveal, a drop alert, the
 * result); one that has waited {@value #STALE_MS} ms for those is dropped. Such a band coming in over a moment takes the
 * screen from it: the moment folds at once (for a wildcard's reveal it goes at once, without folding, from the reveal's
 * first frame) and, when it had shown for less than {@value #REQUEUE_MS} ms, shows again once the screen is free (only
 * once). The band keeps below what holds the top of the screen for longer: the rail and
 * its chips, the encounter strip, a duel's bar, the out plate. Where a panel of the left column reaches into its height,
 * as in a small window, the band starts right of it. With reduced motion the band shows still and nothing moves the
 * world.</p>
 */
public final class MomentBanner {
    static final long HOLD_MS = 2600L;
    static final long STALE_MS = 15_000L;
    /** A moment that gives way to another band sooner than this is shown again later. */
    static final long REQUEUE_MS = HOLD_MS / 2;
    private static final long FOLD_MS = Math.round(4 * Ui.FRAME_MS);
    private static final long FX_MS = 450L;
    private static final int QUEUE_MAX = 8;
    private static final int HISTORY_MAX = 16;
    /** How far the band reaches above and below its centre line: the label over it, the line plate under it. */
    private static final int ABOVE = 29;
    private static final int BELOW = 31;
    /** The panels of the left column, as the frame's boxes name them: the current card, its meters, the status card. */
    private static final List<String> LEFT_COLUMN = List.of("card", "meters", "status");
    /** The narrowest the band gets beside the left column; with less room it runs across the whole width. */
    private static final int MIN_W = 160;

    private record Entry(String kind, String line) {
    }

    private static final Deque<Entry> QUEUE = new ArrayDeque<>();
    private static final List<String> SHOWN = new ArrayList<>();
    private static Entry current;
    /** The moment last put back after giving way; it is not put back a second time. */
    private static Entry requeued;
    private static long shownAt = -100_000L;
    /** When the first entry of the queue began to wait for another band; -1 while it does not. */
    private static long blockedSince = -1L;

    private MomentBanner() {
    }

    /** A moment from the server: {@code kind} from {@link RoundMoments}, {@code line} a spec (may be blank). */
    public static void push(String kind, String line) {
        if (!RoundMoments.KINDS.contains(kind)) {
            return;
        }
        if (QUEUE.size() >= QUEUE_MAX) {
            QUEUE.pollFirst();
        }
        QUEUE.addLast(new Entry(kind, line == null ? "" : line));
        RoundMusic.moment(kind);
    }

    /** Clears the band and everything waiting (leaving the round or the server). */
    static void clear() {
        QUEUE.clear();
        current = null;
        requeued = null;
        blockedSince = -1L;
    }

    /** Shows the current band as it is {@code elapsedMs} after it came in: for screenshots. */
    public static void seek(long elapsedMs) {
        shownAt = Ui.now() - elapsedMs;
    }

    /** The kind on screen now, or "" when none; for the tests. */
    public static String showing() {
        return current == null ? "" : current.kind();
    }

    /** The kinds shown so far (the latest {@value #HISTORY_MAX}), oldest first; for the tests. */
    public static List<String> shown() {
        return List.copyOf(SHOWN);
    }

    /** Moments still waiting; for the tests. */
    public static int waiting() {
        return QUEUE.size();
    }

    static void reset() {
        clear();
        SHOWN.clear();
        shownAt = -100_000L;
    }

    // ---------------------------------------------------------------- kinds

    private static boolean heavy(String kind) {
        return switch (kind) {
            case RoundMoments.LATE_GAME, RoundMoments.RUNNER_OUT, RoundMoments.LAST_RUNNER, RoundMoments.END -> true;
            default -> false;
        };
    }

    private static int color(String kind) {
        return switch (kind) {
            case RoundMoments.LATE_GAME -> Ui.MAG;
            case RoundMoments.RUNNER_OUT -> Ui.HUNT;
            case RoundMoments.LAST_RUNNER -> Ui.RUN;
            case RoundMoments.NETHER -> TopRail.NETHER_PORTAL;
            case RoundMoments.END_PORTAL -> TopRail.END_PORTAL;
            default -> Ui.LIME;
        };
    }

    // ---------------------------------------------------------------- every frame

    /** Takes the next moment when the band is free; called every frame, also while the HUD is hidden. */
    static void tick(HudFrame f) {
        if (current != null && f.now - shownAt > HOLD_MS + FOLD_MS) {
            current = null;
        }
        if (current != null && f.now - shownAt < HOLD_MS && blocked(f)) {
            giveWay(f.now);
        }
        if (current != null && WildcardDrawOverlay.revealing(f.now)) {
            current = null;
        }
        if (current != null || QUEUE.isEmpty()) {
            blockedSince = -1L;
            return;
        }
        if (blocked(f)) {
            if (blockedSince < 0) {
                blockedSince = f.now;
            } else if (f.now - blockedSince > STALE_MS) {
                QUEUE.pollFirst();
                blockedSince = f.now;
            }
            return;
        }
        blockedSince = -1L;
        current = QUEUE.pollFirst();
        shownAt = f.now;
        SHOWN.add(current.kind());
        if (SHOWN.size() > HISTORY_MAX) {
            SHOWN.removeFirst();
        }
        boolean heavy = heavy(current.kind());
        Sfx.play(Sfx.IMPACT, heavy ? 1.0F : 1.25F, heavy ? 0.8F : 0.5F);
    }

    /** Another band came in over the moment on screen: it folds now, and one that had only just come in waits again. */
    private static void giveWay(long now) {
        if (now - shownAt < REQUEUE_MS && current != requeued) {
            requeued = current;
            QUEUE.addFirst(current);
        }
        shownAt = now - HOLD_MS;
    }

    /** Another band holds the upper third of the screen. */
    private static boolean blocked(HudFrame f) {
        return Banners.busy(f.now) || DuelHud.bandShown(f.now) || DeathWaitOverlay.bandShown(f)
                || WildcardDrawOverlay.countingDown(f) || WildcardDrawOverlay.revealing(f.now)
                || EncounterHud.revealing(f.now) || TopRail.alertShown(f.now);
    }

    /** Adds the world's punch for a heavy moment for {@link ScreenFx}. */
    static void fx(long now, float[] values) {
        long rt = now - shownAt;
        if (current == null || !heavy(current.kind()) || rt < 0 || rt >= FX_MS || Ui.reduce()) {
            return;
        }
        values[ScreenFx.PUNCH] = Math.max(values[ScreenFx.PUNCH], 0.7F * ScreenFx.pulse(rt, 70));
        values[ScreenFx.EDGES] = Math.max(values[ScreenFx.EDGES], 0.55F * ScreenFx.pulse(rt, 200));
        float shake = 0.45F * ScreenFx.pulse(rt, 70);
        values[ScreenFx.SHAKE_X] += shake * ScreenFx.shake(rt, 4);
        values[ScreenFx.SHAKE_Y] += shake * ScreenFx.shake(rt, 5);
    }

    // ---------------------------------------------------------------- drawing

    static void render(HudFrame f) {
        if (current == null) {
            return;
        }
        long dt = f.now - shownAt;
        if (dt < 0) {
            return;
        }
        float sy = dt <= HOLD_MS ? 1.0F : Ui.steps(dt - HOLD_MS, 1, 0.6F, 0.3F, 0.1F, 0.0F);
        if (sy <= 0) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        int bandY = bandY(f);
        g.pose().pushMatrix();
        g.pose().translate(0.0F, bandY);
        g.pose().scale(1.0F, sy);
        g.pose().translate(0.0F, -bandY);
        band(f, bandY, dt);
        g.pose().popMatrix();
    }

    /**
     * Where the round-start band runs, unless what holds the top of the screen for longer (the rail and its chips, the
     * encounter strip, a duel's bar, the out plate) reaches that far: then just below it, the label above the band
     * included.
     */
    private static int bandY(HudFrame f) {
        int clear = Math.max(f.slotY, f.topBottom > 0 ? f.topBottom + 4 : 0);
        return Math.max(Math.round(f.gh * 0.28F), clear + ABOVE);
    }

    /**
     * Left edge of the band: the screen's edge, unless a panel of the left column (drawn before the band) reaches into
     * the band's height: then just right of the widest such panel, while at least {@value #MIN_W} is left.
     */
    private static int bandLeft(HudFrame f, int bandY) {
        int left = 0;
        for (String key : LEFT_COLUMN) {
            int[] b = f.boxes.get(key);
            if (b != null && b[1] < bandY + BELOW && b[1] + b[3] > bandY - ABOVE) {
                left = Math.max(left, b[0] + b[2] + 4);
            }
        }
        return f.gw - left >= MIN_W ? left : 0;
    }

    private static void band(HudFrame f, int bandY, long dt) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String kind = current.kind();
        int color = color(kind);
        int x0 = bandLeft(f, bandY);
        int aw = f.gw - x0;
        float mid = x0 + aw / 2.0F;
        Ui.fill(g, x0, bandY - 16, f.gw, bandY + 16, Ui.first(dt) ? Ui.PAPER : Ui.alpha(Ui.INK, 0.6F));
        Ui.fill(g, x0, bandY - 16, f.gw, bandY - 15, color);
        Ui.fill(g, x0, bandY + 15, f.gw, bandY + 16, color);
        f.box("moment", x0, bandY - ABOVE, aw, ABOVE + BELOW);
        if (dt >= 80) {
            String micro = HudLayout.tr("hud.moment." + kind + ".micro");
            int mw = Ui.spacedWidth(font, micro, 1) + 8;
            int mx = Math.round(mid - mw / 2.0F);
            Ui.plate(g, mx, bandY - ABOVE, mw, 11, Ui.alpha(Ui.INK, 0.85F), 2);
            Ui.spaced(g, font, micro, mx + 4, bandY - 27, Ui.first(dt - 80) ? Ui.LIME : color, 1);
        }
        String title = HudLayout.tr("hud.moment." + kind + ".title");
        int k = Ui.scaleToFit(font, title, 3, aw - 60);
        int fullW = Math.min(aw - 20, font.width(title) * k + 80);
        int bw = Math.round(fullW * Ui.remain(dt, 0.7));
        int sx = Math.round(mid - fullW / 2.0F);
        Ui.slab(g, Math.round(mid - bw / 2.0F), bandY - 14, bw, 28, Ui.first(dt, 2) ? Ui.PAPER : color);
        long tt = dt - 120;
        if (tt >= 0) {
            // The title lands at its largest and drops back to its size in two-frame steps, centred on the slab.
            float kk = Ui.steps(tt, 2, k * 4 / 3.0F, k * 1.13F, k);
            int ty = bandY - Math.round(4 * k) + 1;
            float cx = Ui.slabCenterX(font, title, sx, bandY - 14, fullW, 28, ty, k) + (font.width(title) - 1) * k / 2.0F;
            Ui.big(g, font, title, cx - (font.width(title) - 1) * kk / 2.0F, bandY - 4 * kk + 1, kk, Ui.INK, false);
        }
        String line = HudLayout.spec(current.line());
        if (dt >= 380 && !line.isBlank()) {
            String shown = Ui.fit(font, line, aw - 30);
            int hw = font.width(shown) + 10;
            Ui.plate(g, Math.round(mid - hw / 2.0F), bandY + 19, hw, 11, Ui.alpha(Ui.INK, 0.8F), 2);
            Ui.textCentered(g, font, shown, Math.round(mid), bandY + 21, Ui.first(dt - 380) ? color : Ui.PAPER, false);
        }
    }
}
