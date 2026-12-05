package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The full-width bands across the upper third of the screen.
 *
 * <ul>
 * <li>Round start: when the round enters preparation a dark band appears with "MANHUNT" above it; a red hunter slab
 * and a blue runner slab cross from opposite edges fast-then-slow and stop either side of the centre, team sizes
 * printed on them, and "VS" lands with one inverted frame. Under it the preparation note. The band holds for three
 * seconds and closes in three one-frame height steps. In the last five seconds of preparation it returns with a
 * countdown box: each digit lands large and drops back in two-frame steps with one inverted frame, the last one in
 * magenta, ticking. When the round starts running "追猎开始" slams onto the band, large then smaller in two-frame
 * steps, with one inverted frame of the band; in its last four frames the band folds shut onto its centre line. A
 * situation card's reveal coming in takes the screen from the slam: it goes at once, without folding.</li>
 * <li>Result: when the round ends with a winner, a slab in the winning team's colour opens from the centre
 * fast-then-slow (two inverted frames), the title appears on it, then the reason, and after 2.4 s the key to open
 * the round report, lime for one frame. It stays until the round leaves the ending phase, then folds shut onto its
 * centre line in four one-frame steps.</li>
 * </ul>
 */
final class Banners {
    private static final long INTRO_HOLD_MS = 3000L;
    private static final long COUNT_MS = 5000L;
    private static final long SLAM_MS = 380L;

    private enum Mode { NONE, INTRO, COUNT }

    private static Mode mode = Mode.NONE;
    private static long bandAt = -100_000L;
    private static long slamAt = -100_000L;
    private static String hunters = "";
    private static String runners = "";
    private static int lastDigit = -1;
    private static boolean result;
    private static long resultAt;
    private static long resultOutAt = -100_000L;
    private static boolean runnersWon;
    private static String reason = "";

    private Banners() {
    }

    static void reset() {
        mode = Mode.NONE;
        slamAt = -100_000L;
        lastDigit = -1;
        result = false;
        MusicDirector.end(MusicDirector.Scene.RESULT_WIN, MusicDirector.Scene.RESULT_LOSE);
    }

    static boolean versusShown() {
        return mode != Mode.NONE;
    }

    /** True while a band of this class holds the upper third: the round start, its slam, or the result. */
    static boolean busy(long now) {
        long ot = now - resultOutAt;
        return mode != Mode.NONE || result || now - slamAt >= 0 && now - slamAt < SLAM_MS || ot >= 0 && ot < 100;
    }

    /** The round entered preparation (or the debug page previews it): the band comes in. */
    static void intro(SyncConfigPayload sync, long now) {
        teams(sync);
        mode = Mode.INTRO;
        bandAt = now;
        lastDigit = -1;
        Sfx.play(Sfx.VS, 0.8F);
    }

    /** The round started running (or the debug page previews it): the slam. */
    static void slam(long now) {
        mode = Mode.NONE;
        slamAt = now;
        lastDigit = -1;
        Sfx.play(Sfx.FIGHT, 0.7F);
    }

    static void clearVersus() {
        mode = Mode.NONE;
    }

    static void clearResult() {
        if (result) {
            resultOutAt = Ui.now();
        }
        result = false;
        MusicDirector.end(MusicDirector.Scene.RESULT_WIN, MusicDirector.Scene.RESULT_LOSE);
    }

    /** Victory notice from the server: winning side and the short reason (a spec). */
    static void victory(boolean runnersWin, String reasonSpec) {
        String text = HudLayout.spec(reasonSpec);
        if (!result || runnersWon != runnersWin) {
            startResult(runnersWin, text);
        } else if (!text.isBlank()) {
            reason = text;
        }
    }

    private static void startResult(boolean runnersWin, String text) {
        result = true;
        resultAt = Ui.now();
        runnersWon = runnersWin;
        reason = text;
        Sfx.play(Sfx.END, 0.7F);
        // The result music is the player's own side's: winning or losing. Spectators hear none.
        String role = ConsoleScreen.role();
        if (!"none".equals(role)) {
            MusicDirector.cue("runner".equals(role) == runnersWin
                    ? MusicDirector.Scene.RESULT_WIN : MusicDirector.Scene.RESULT_LOSE);
        }
    }

    private static void teams(SyncConfigPayload sync) {
        hunters = HudLayout.tr("hud2.vs.hunters", sync == null ? 0 : sync.hunterCount());
        runners = HudLayout.tr("hud2.vs.runners", sync == null ? 0 : sync.runnerCount());
    }

    /** Countdown in the last seconds of preparation; the result once the round details name a winner. */
    static void tick(HudFrame f) {
        long ft = f.now - slamAt;
        if (ft >= 0 && ft < SLAM_MS && WildcardDrawOverlay.revealing(f.now)) {
            slamAt = -100_000L;
        }
        if (f.state == GameState.PREPARING && mode != Mode.COUNT) {
            long left = GameHud.PHASE.left(f.now);
            if (left >= 0 && left <= COUNT_MS) {
                if (mode == Mode.NONE || f.now - bandAt > INTRO_HOLD_MS) {
                    teams(f.sync);
                    bandAt = f.now;
                }
                mode = Mode.COUNT;
            }
        }
        RoundDetailsPayload details = ClientGameStatus.details;
        if (f.state == GameState.ENDING && !result && details != null) {
            if (details.winner().endsWith("team.runners")) {
                startResult(true, HudLayout.spec(details.reason()));
            } else if (details.winner().endsWith("team.hunters")) {
                startResult(false, HudLayout.spec(details.reason()));
            }
        }
    }

    // ---------------------------------------------------------------- round start

    static void renderVersus(HudFrame f) {
        if (mode != Mode.NONE) {
            band(f);
        }
        long ft = f.now - slamAt;
        if (ft >= 0 && ft < SLAM_MS) {
            slamText(f, ft);
        }
    }

    private static void band(HudFrame f) {
        long dt = f.now - bandAt;
        float sy = 1.0F;
        if (mode == Mode.INTRO && dt > INTRO_HOLD_MS) {
            sy = Ui.steps(dt - INTRO_HOLD_MS, 1, 0.6F, 0.25F, 0.0F);
            if (sy <= 0) {
                mode = Mode.NONE;
                return;
            }
        }
        GuiGraphicsExtractor g = f.g;
        int bandY = Math.round(f.gh * 0.28F);
        g.pose().pushMatrix();
        g.pose().translate(0.0F, bandY);
        g.pose().scale(1.0F, sy);
        g.pose().translate(0.0F, -bandY);
        Ui.fill(g, 0, bandY - 16, f.gw, bandY + 16, Ui.alpha(Ui.INK, 0.6F));
        if (dt >= 120) {
            String micro = HudLayout.tr("hud2.micro.manhunt");
            int mw = Ui.spacedWidth(f.font, micro, 1) + 8;
            int mx = Math.round(f.gw / 2.0F - mw / 2.0F);
            Ui.plate(g, mx, bandY - 29, mw, 11, Ui.alpha(Ui.INK, 0.85F), 2);
            Ui.spaced(g, f.font, micro, mx + 4, bandY - 27, Ui.first(dt - 120) ? Ui.LIME : Ui.PAPER, 1);
        }
        slabs(f, bandY, dt);
        long vt = dt - 260;
        if (vt >= 0) {
            versusMark(f, bandY, vt);
            if (mode == Mode.COUNT) {
                countBox(f, bandY, vt);
            } else {
                hint(f, bandY + 19);
            }
        }
        g.pose().popMatrix();
    }

    /** The two team slabs crossing from opposite edges, with the team sizes printed on them. */
    private static void slabs(HudFrame f, int bandY, long dt) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int sw = Math.round(Math.min(f.gw * 0.36F, 160.0F));
        int sh = 22;
        int ax0 = f.gw + 8;
        int ax1 = Math.round(f.gw / 2.0F - sw - 30);
        int bx0 = -sw - 20;
        int bx1 = Math.round(f.gw / 2.0F + 20);
        float p = Ui.remain(dt, 0.75);
        int ax = Math.round(ax0 + (ax1 - ax0) * p);
        int bx = Math.round(bx0 + (bx1 - bx0) * p);
        Ui.slab(g, ax, bandY - sh / 2, sw, sh, Ui.HUNT);
        Ui.slab(g, bx, bandY - sh / 2, sw, sh, Ui.RUN);
        if (dt >= 200) {
            String fa = Ui.fit(font, hunters, sw - 20);
            String fb = Ui.fit(font, runners, sw - 20);
            int k = Math.min(Ui.scaleToFit(font, fa, 2, sw - 20), Ui.scaleToFit(font, fb, 2, sw - 20));
            int ty = bandY - 4 * k + 1;
            Ui.big(g, font, fa, Ui.slabRightX(font, fa, ax, bandY - sh / 2, sw, sh, ty, k, 10), ty, k, Ui.INK, false);
            Ui.big(g, font, fb, Ui.slabLeftX(bx, bandY - sh / 2, sh, ty, k, 10), ty, k, Ui.INK, false);
        }
    }

    private static void versusMark(HudFrame f, int bandY, long vt) {
        GuiGraphicsExtractor g = f.g;
        boolean mark = Ui.first(vt);
        float cx = f.gw / 2.0F;
        if (mark) {
            Ui.plate(g, Math.round(cx - 17), bandY - 13, 34, 26, Ui.PAPER, 3);
        }
        int color = mark ? Ui.INK : Ui.PAPER;
        Ui.big(g, f.font, "V", cx - 16, bandY - 13, 3, color, !mark);
        Ui.big(g, f.font, "S", cx + 1, bandY - 8, 3, color, !mark);
    }

    private static void countBox(HudFrame f, int bandY, long vt) {
        long left = GameHud.PHASE.left(f.now);
        int n = (int) Math.ceil(left / 1000.0);
        if (left < 0 || n < 1) {
            return;
        }
        if (n != lastDigit) {
            if (lastDigit > 0) {
                Sfx.play(n == 1 ? Sfx.TICK_LAST : Sfx.TICK);
            }
            lastDigit = n;
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        long ldt = Math.min(f.now - (GameHud.PHASE.at() - n * 1000L), vt);
        boolean mark = Ui.first(ldt);
        float k = Ui.steps(ldt, 2, 4.0F, 3.4F, 3.0F);
        String s = Integer.toString(n);
        int tw = 30;
        int th = 26;
        int tx = Math.round(f.gw / 2.0F - tw / 2.0F);
        int ty = bandY + 16;
        Ui.plate(g, tx, ty, tw, th, mark ? Ui.PAPER : Ui.alpha(Ui.INK, 0.85F), 3);
        Ui.fill(g, tx, ty + 3, tx + 2, ty + th - 3, n == 1 ? Ui.MAG : Ui.LIME);
        Ui.big(g, font, s, f.gw / 2.0F + 1 - (font.width(s) - 1) * k / 2, ty + th / 2.0F - 3.5F * k, k,
                mark ? Ui.INK : n == 1 ? Ui.MAG : Ui.PAPER, !mark);
        hint(f, ty + th + 3);
    }

    private static void hint(HudFrame f, int top) {
        String hint = HudLayout.tr("hud2.vs.hint");
        int w = f.font.width(hint);
        if (w >= f.gw - 20) {
            return;
        }
        int hw = w + 10;
        Ui.plate(f.g, Math.round(f.gw / 2.0F - hw / 2.0F), top, hw, 11, Ui.alpha(Ui.INK, 0.8F), 2);
        Ui.textCentered(f.g, f.font, hint, f.gw / 2, top + 2, Ui.PAPER, false);
    }

    private static void slamText(HudFrame f, long ft) {
        GuiGraphicsExtractor g = f.g;
        int bandY = Math.round(f.gh * 0.28F);
        long fold = ft - (SLAM_MS - (long) (4 * Ui.FRAME_MS));
        float sy = fold < 0 ? 1.0F : Ui.steps(fold, 1, 0.6F, 0.3F, 0.1F, 0.0F);
        if (sy <= 0) {
            return;
        }
        f.box("slam", 0, Math.round(bandY - 16 * sy), f.gw, Math.max(1, Math.round(32 * sy)));
        g.pose().pushMatrix();
        g.pose().translate(0.0F, bandY);
        g.pose().scale(1.0F, sy);
        g.pose().translate(0.0F, -bandY);
        boolean mark = Ui.first(ft);
        Ui.fill(g, 0, bandY - 16, f.gw, bandY + 16, mark ? Ui.PAPER : Ui.alpha(Ui.INK, 0.6F));
        float k = Ui.steps(ft, 2, 4.0F, 3.4F, 3.0F);
        String s = HudLayout.tr("hud2.vs.slam");
        Ui.big(g, f.font, s, f.gw / 2.0F - f.font.width(s) * k / 2, bandY - 4 * k, k, mark ? Ui.INK : Ui.LIME, !mark);
        g.pose().popMatrix();
    }

    // ---------------------------------------------------------------- result

    static void renderResult(HudFrame f) {
        float sy = 1.0F;
        if (!result) {
            long ot = f.now - resultOutAt;
            sy = Ui.reduce() || ot < 0 ? 0.0F : Ui.steps(ot, 1, 0.6F, 0.3F, 0.1F, 0.0F);
            if (sy <= 0) {
                return;
            }
        }
        GuiGraphicsExtractor g = f.g;
        int y = Math.round(f.gh * 0.3F);
        int mid = y + 10;
        g.pose().pushMatrix();
        g.pose().translate(0.0F, mid);
        g.pose().scale(1.0F, sy);
        g.pose().translate(0.0F, -mid);
        resultBand(f, y);
        g.pose().popMatrix();
    }

    private static void resultBand(HudFrame f, int y) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        long dt = f.now - resultAt;
        int k = 3;
        String title = HudLayout.tr(runnersWon ? "console.result.runners_win" : "console.result.hunters_win");
        Ui.fill(g, 0, y - 22, f.gw, y + 42, Ui.alpha(Ui.INK, 0.6F));
        int fullW = Math.min(f.gw - 20, font.width(title) * k + 80);
        int bw = Math.round(fullW * Ui.remain(dt, 0.7));
        Ui.slab(g, Math.round(f.gw / 2.0F - bw / 2.0F), y - 14, bw, 28, Ui.first(dt, 2) ? Ui.PAPER : runnersWon ? Ui.RUN : Ui.HUNT);
        if (dt > 150) {
            int sx = Math.round(f.gw / 2.0F - fullW / 2.0F);
            Ui.big(g, font, title, Ui.slabCenterX(font, title, sx, y - 14, fullW, 28, y - 12, k), y - 12, k, Ui.INK, false);
        }
        if (dt > 420 && !reason.isBlank()) {
            Ui.textCentered(g, font, Ui.fit(font, reason, f.gw - 20), f.gw / 2, y + 20, Ui.PAPER, true);
        }
        if (dt > 2400) {
            String hint = HudLayout.tr("hud2.result.hint", HunterWildcardKeyBindings.openPanelKeyName());
            Ui.textCentered(g, font, hint, f.gw / 2, y + 31, Ui.first(dt - 2400) ? Ui.LIME : Ui.MUTED, false);
        }
    }
}
