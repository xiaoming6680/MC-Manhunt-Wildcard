package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.DuelPayload;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The duel card on the HUD, after the prototype's duel versus band.
 *
 * <ul>
 * <li>Countdown: a dark band across the upper third with "DUEL" above it; the hunter's red slab and the runner's blue
 * slab cross from opposite edges fast-then-slow with the fighters' names on them, "VS" lands with one inverted frame,
 * and a countdown box ticks the five seconds (each digit lands large and drops back in two-frame steps, the last in
 * magenta) with "the loser loses one life" under it.</li>
 * <li>Fight: "决斗" slams onto the band, then a bar slides up to the top: the two names on their team slabs, the time
 * left between them, and a line that shrinks with it. Players not fighting see a hint to press the duel key to
 * watch.</li>
 * <li>Decided: the bar holds the winner's name for the two seconds before everyone returns.</li>
 * </ul>
 *
 * <p>From the fight to the end of the duel the bar keeps its place at the top, with room for the winner's line: what
 * shows at the top of the centre column (the out plate, a card's reveal, the countdown to the next card, a drop alert,
 * a turning point) goes below it. A player waiting to respawn keeps the death band: the countdown and the slam are left
 * out for them, and the bar shows at the top at once.</p>
 */
public final class DuelHud {
    private static final long SLAM_MS = 380L;
    /** The bar's slide from the band to the top: about nine frames, twelve to be done. */
    private static final long BAR_SLIDE_MS = Math.round(12 * Ui.FRAME_MS);
    private static final int BAR_H = 14;
    /** The bar with the winner's line under it. */
    private static final int WON_H = 26;

    private static int phase;
    private static String hunter = "";
    private static String runner = "";
    private static String winner = "";
    private static int fightTicks = 1;
    private static long phaseAt = -100_000L;
    private static long phaseEndsAt;
    private static long fightAt = -100_000L;
    private static UUID hunterId = new UUID(0, 0);
    private static UUID runnerId = new UUID(0, 0);
    private static int lastDigit = -1;

    private DuelHud() {
    }

    public static void receive(DuelPayload payload) {
        long now = Ui.now();
        if (payload.phase() != phase) {
            phaseAt = now;
            if (payload.phase() == 1) {
                Sfx.play(Sfx.VS, 0.8F);
                lastDigit = -1;
            } else if (payload.phase() == 2) {
                fightAt = now;
                Sfx.play(Sfx.FIGHT, 0.7F);
            } else if (payload.phase() == 3) {
                Sfx.play(Sfx.END, 0.6F);
            }
        }
        phase = payload.phase();
        hunter = HudLayout.spec(payload.hunter());
        runner = HudLayout.spec(payload.runner());
        winner = HudLayout.spec(payload.winner());
        fightTicks = Math.max(1, payload.fightTicks());
        phaseEndsAt = now + payload.remainingTicks() * 50L;
        hunterId = payload.hunterId();
        runnerId = payload.runnerId();
    }

    public static void reset() {
        phase = 0;
        lastDigit = -1;
    }

    static boolean active() {
        return phase == 1 || phase == 2;
    }

    /** True while the countdown band, the slam of the fight or the bar sliding up from it holds the upper third of the screen. */
    static boolean bandShown(long now) {
        return phase == 1 || phase == 2 && now - fightAt >= 0 && now - fightAt < SLAM_MS + BAR_SLIDE_MS;
    }

    /** Keeps the bar's place at the top of the centre column; called after the rail has set the column's top. */
    static void reserve(HudFrame f) {
        if (phase == 2 || phase == 3) {
            f.slotY = Math.max(f.slotY, barTop(f) + WON_H + 4);
        }
    }

    private static int barTop(HudFrame f) {
        return Math.max(HudLayout.RAIL_Y, f.topBottom > 0 ? f.topBottom + 2 : HudLayout.RAIL_Y);
    }

    /** The duel's phase: 0 none, 1 countdown, 2 fight, 3 decided; for the round music. */
    public static int phase() {
        return phase;
    }

    /** True for the local player when they fight in the duel or watch it from the stands; for the round music. */
    public static boolean involved() {
        var mc = Minecraft.getInstance();
        return fighting() || mc.level != null && com.xiaoming.hunterwildcard.duel.Arena.isArenaLevel(mc.level);
    }

    /** True for the local player when they are one of the two fighters. */
    static boolean fighting() {
        var player = Minecraft.getInstance().player;
        return player != null && (player.getUUID().equals(hunterId) || player.getUUID().equals(runnerId));
    }

    /** The watch hint under the rail while a duel runs and the local player is not in it. */
    static boolean watchHint() {
        return phase == 2 && !fighting();
    }

    static void render(HudFrame f) {
        boolean death = DeathWaitOverlay.bandShown(f);
        if (phase == 1 && !death) {
            band(f, f.now - phaseAt);
        }
        if (phase == 2 || phase == 3) {
            long ft = f.now - fightAt;
            if (phase == 2 && !death && ft >= 0 && ft < SLAM_MS) {
                slam(f, ft);
            }
            bar(f, ft, death);
        }
    }

    // ---------------------------------------------------------------- countdown band

    private static void band(HudFrame f, long dt) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int bandY = Math.round(f.gh * 0.28F);
        // Down to the stake line under the countdown box.
        f.box("duel_band", 0, bandY - 29, f.gw, 85);
        Ui.fill(g, 0, bandY - 16, f.gw, bandY + 16, Ui.alpha(Ui.INK, 0.6F));
        if (dt >= 120) {
            String micro = "DUEL";
            int mw = Ui.spacedWidth(font, micro, 1) + 8;
            int mx = Math.round(f.gw / 2.0F - mw / 2.0F);
            Ui.plate(g, mx, bandY - 29, mw, 11, Ui.alpha(Ui.INK, 0.85F), 2);
            Ui.spaced(g, font, micro, mx + 4, bandY - 27, Ui.first(dt - 120) ? Ui.LIME : Ui.PAPER, 1);
        }
        int sw = Math.round(Math.min(f.gw * 0.36F, 160.0F));
        int sh = 22;
        float p = Ui.remain(dt, 0.75);
        int ax = Math.round(f.gw + 8 + (Math.round(f.gw / 2.0F - sw - 30) - (f.gw + 8)) * p);
        int bx = Math.round(-sw - 20 + (Math.round(f.gw / 2.0F + 20) - (-sw - 20)) * p);
        Ui.slab(g, ax, bandY - sh / 2, sw, sh, Ui.HUNT);
        Ui.slab(g, bx, bandY - sh / 2, sw, sh, Ui.RUN);
        if (dt >= 200) {
            String fa = Ui.fit(font, hunter, sw - 20);
            String fb = Ui.fit(font, runner, sw - 20);
            int k = Math.min(Ui.scaleToFit(font, fa, 2, sw - 20), Ui.scaleToFit(font, fb, 2, sw - 20));
            int ty = bandY - 4 * k + 1;
            Ui.big(g, font, fa, Ui.slabRightX(font, fa, ax, bandY - sh / 2, sw, sh, ty, k, 10), ty, k, Ui.INK, false);
            Ui.big(g, font, fb, Ui.slabLeftX(bx, bandY - sh / 2, sh, ty, k, 10), ty, k, Ui.INK, false);
        }
        long vt = dt - 260;
        if (vt < 0) {
            return;
        }
        boolean mark = Ui.first(vt);
        float cx = f.gw / 2.0F;
        if (mark) {
            Ui.plate(g, Math.round(cx - 17), bandY - 13, 34, 26, Ui.PAPER, 3);
        }
        Ui.big(g, font, "V", cx - 16, bandY - 13, 3, mark ? Ui.INK : Ui.PAPER, !mark);
        Ui.big(g, font, "S", cx + 1, bandY - 8, 3, mark ? Ui.INK : Ui.PAPER, !mark);
        countBox(f, bandY, vt);
    }

    private static void countBox(HudFrame f, int bandY, long vt) {
        long left = phaseEndsAt - f.now;
        int n = (int) Math.ceil(left / 1000.0);
        if (n < 1) {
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
        long ldt = Math.min(f.now - (phaseEndsAt - n * 1000L), vt);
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
        String hint = HudLayout.tr("hud2.duel.stake");
        int w = font.width(hint);
        if (w < f.gw - 20) {
            int top = ty + th + 3;
            Ui.plate(g, Math.round(f.gw / 2.0F - (w + 10) / 2.0F), top, w + 10, 11, Ui.alpha(Ui.INK, 0.8F), 2);
            Ui.textCentered(g, font, hint, f.gw / 2, top + 2, Ui.PAPER, false);
        }
    }

    private static void slam(HudFrame f, long ft) {
        GuiGraphicsExtractor g = f.g;
        int bandY = Math.round(f.gh * 0.28F);
        boolean mark = Ui.first(ft);
        Ui.fill(g, 0, bandY - 16, f.gw, bandY + 16, mark ? Ui.PAPER : Ui.alpha(Ui.INK, 0.6F));
        float k = Ui.steps(ft, 2, 4.0F, 3.4F, 3.0F);
        String s = HudLayout.tr("hud2.duel.slam");
        Ui.big(g, f.font, s, f.gw / 2.0F - f.font.width(s) * k / 2, bandY - 4 * k, k, mark ? Ui.INK : Ui.LIME, !mark);
    }

    // ---------------------------------------------------------------- top bar

    /**
     * Names on team slabs, time left in the middle, a shrinking line; slides up from the band after the slam (or, while
     * the death band shows, stands at the top from the start).
     */
    private static void bar(HudFrame f, long ft, boolean death) {
        long it = ft - SLAM_MS;
        if (it < 0 && phase == 2 && !death) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int rw = HudLayout.railW(f.gw);
        int rx = Math.round((f.gw - rw) / 2.0F);
        int bandY = Math.round(f.gh * 0.28F);
        int target = barTop(f);
        float slide = death ? 1.0F : Ui.remain(Math.max(0, it), 0.6);
        int y = Math.round(target + (bandY - target) * (1 - slide));
        int half = Math.round((rw - 36) / 2.0F);
        Ui.slab(g, rx, y, half, 12, Ui.HUNT);
        Ui.slab(g, rx + rw - half, y, half, 12, Ui.RUN);
        Ui.plate(g, rx + half + 2, y, 32, 12, Ui.INK, 2);
        long left = Math.max(0, phaseEndsAt - f.now);
        String mid = phase == 3 ? HudLayout.tr("hud2.duel.over") : HudLayout.clock(left);
        Ui.textCentered(g, font, Ui.fit(font, mid, 30), rx + half + 18, y + 2, phase == 3 ? Ui.LIME : Ui.PAPER, false);
        Ui.text(g, font, Ui.fit(font, hunter, half - 12), Ui.slabLeftX(rx, y, 12, y + 2, 1, 6), y + 2, Ui.INK, false);
        String nb = Ui.fit(font, runner, half - 12);
        Ui.text(g, font, nb, Ui.slabRightX(font, nb, rx + rw - half, y, half, 12, y + 2, 1, 6), y + 2, Ui.INK, false);
        if (phase == 2) {
            Ui.fill(g, rx, y + 13, rx + Math.round(rw * Math.min(1.0F, left / (fightTicks * 50.0F))), y + 14, Ui.alpha(Ui.PAPER, 0.5F));
        } else {
            String line = winner.isEmpty() ? HudLayout.tr("hud2.duel.draw") : HudLayout.tr("hud2.duel.won", winner);
            int w = font.width(line) + 10;
            Ui.plate(g, Math.round(f.gw / 2.0F - w / 2.0F), y + 15, w, 11, Ui.alpha(Ui.INK, 0.8F), 2);
            Ui.textCentered(g, font, line, f.gw / 2, y + 17, Ui.LIME, false);
        }
        f.box("duel", rx, y, rw, phase == 3 ? WON_H : BAR_H);
        f.topBottom = Math.max(f.topBottom, y + 16);
    }
}
