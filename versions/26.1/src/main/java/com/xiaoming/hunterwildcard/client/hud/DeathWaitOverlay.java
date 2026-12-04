package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Death and elimination, on a dark band across the upper third of the screen. Each of the three moments has its own
 * entrance; the timings start on the first frame actually drawn, so nothing plays behind the vanilla death screen.
 *
 * <ul>
 * <li>Down (waiting to respawn): one frame of a magenta line across the band's centre, then the band opens from that
 * line in three one-frame height steps and the contents land with a short shake. How the player died (or
 * "复活倒计时"), a large respawn digit with a lime offset shadow that lands at its largest and drops back in two-frame
 * steps, ticking once per second, the teammate being watched and the keys to switch teammates with the lives left. A
 * fuse along the band's bottom edge burns from both ends toward the centre over the whole wait, magenta in the last
 * second.</li>
 * <li>Back (the server clears the wait): the band is paper for one frame, a lime slab opens from the centre
 * fast-then-slow with "已复活" on it, rows of lime chevrons rise on both sides in two-frame steps, then the band folds
 * shut onto its centre line in three one-frame steps and the remaining lime line shrinks away in three more.</li>
 * <li>Out of lives: one frame of the band in magenta, the band opens in two steps while magenta hazard stripes slide in
 * at both ends; "已出局" stamps down from a larger size in two-frame steps with a paper ghost for its first frames and
 * a shake on landing; the note that the whole map may be observed and the keys follow. After four seconds the band
 * moves out of the way: it folds onto its centre line in three one-frame steps, a magenta bar carries it fast-then-slow
 * to the top of the centre column (under the compass rail) while narrowing to the rail's width (wider when its text
 * needs it), and there it opens in two one-frame steps as a plate that stays while the round runs: "已出局" over the
 * keys (or the note when there is nobody to switch to). What shows at the top of the centre column goes below the
 * plate, and the kill feed keeps clear of it.</li>
 * </ul>
 */
public final class DeathWaitOverlay {
    private static final long FRAME = Math.round(Ui.FRAME_MS);
    /** The revive: slab and chevrons until this moment, then six frames of folding. */
    private static final long REVIVE_FOLD_MS = 520L;
    private static final long REVIVED_MS = REVIVE_FOLD_MS + 6 * FRAME;
    private static final int BAND_TOP = -20;
    private static final int BAND_BOTTOM = 52;
    /** The out band stays this long in the middle of the screen before it moves to the top. */
    private static final long OUT_HOLD_MS = 4000L;
    private static final long DOCK_FOLD_MS = 3 * FRAME;
    private static final long DOCK_TRAVEL_MS = 12 * FRAME;
    private static final int DOCK_H = 34;
    private static final int DOCK_GAP = 4;
    private static final int DOCK_STRIPES = 10;
    private static final Deadline RESPAWN = new Deadline();
    private static boolean visible;
    private static boolean spectating;
    private static boolean out;
    private static String targetName = "";
    private static int targetCount;
    private static String line1 = "";
    private static String line2 = "";
    private static long deathAt = -100_000L;
    /** First frame the down band, the revive and the out band were drawn; -1 until then. */
    private static long downDrawnAt = -1L;
    private static long revivedAt = -100_000L;
    private static long reviveDrawnAt = -1L;
    private static long outDrawnAt = -1L;
    private static long waitTotalMs = 1L;
    private static int lastDigit = -1;
    /** Top of the plate the out band moves to, taken from the centre column each frame. */
    private static int dockY = HudLayout.SLOT_MIN;

    private DeathWaitOverlay() {
    }

    /** Death-wait packet: remaining seconds and two info lines (how the player died, lives left); hidden when false. */
    public static void update(boolean show, int seconds, String first, String second) {
        long now = Ui.now();
        if (show && !visible) {
            RESPAWN.clear();
            deathAt = now;
            downDrawnAt = -1L;
            waitTotalMs = 1L;
            lastDigit = -1;
            Sfx.play(Sfx.DENY, 0.6F);
        }
        if (!show && visible && roundRunning() && !out) {
            revivedAt = now;
            reviveDrawnAt = -1L;
            Sfx.play(Sfx.UNLOCK, 0.7F);
        }
        visible = show;
        if (show) {
            RESPAWN.report(Math.max(0, seconds), now);
            waitTotalMs = Math.max(waitTotalMs, Math.max(0, seconds) * 1000L);
        } else {
            RESPAWN.clear();
        }
        line1 = first == null ? "" : first;
        line2 = second == null ? "" : second;
    }

    public static void reset() {
        visible = false;
        out = false;
        RESPAWN.clear();
        revivedAt = -100_000L;
        downDrawnAt = -1L;
        reviveDrawnAt = -1L;
        outDrawnAt = -1L;
        line1 = "";
        line2 = "";
        updateSpectating(false, "", 0);
    }

    public static boolean isVisible() {
        return visible;
    }

    public static void updateSpectating(boolean active, String name, int count) {
        spectating = active;
        targetName = name == null ? "" : name;
        targetCount = Math.max(0, count);
    }

    public static boolean isSpectating() {
        return spectating;
    }

    private static boolean roundRunning() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        return sync != null && sync.gameState() == GameState.RUNNING;
    }

    /** Out of lives in the running round, from the round details. */
    static void tick(HudFrame f) {
        RoundDetailsPayload details = ClientGameStatus.details;
        boolean nowOut = f.running() && details != null && details.ownState().endsWith("ui.member.out");
        if (nowOut && !out) {
            outDrawnAt = -1L;
            Sfx.play(Sfx.END, 0.5F);
        }
        out = nowOut;
    }

    private static boolean reviving(long now) {
        long rt = now - (reviveDrawnAt >= 0 ? reviveDrawnAt : revivedAt);
        return rt >= 0 && rt <= REVIVED_MS;
    }

    /** True while the death band stands in the upper third (an out band that moved to the top does not count). */
    static boolean bandShown(HudFrame f) {
        return visible || reviving(f.now) || out && !isDocked();
    }

    /** True while the death band is on screen; the round-start band gives way to it. */
    static boolean showing(HudFrame f) {
        return out || visible || reviving(f.now);
    }

    /**
     * From the moment the out band moves to the top, its plate takes the top of the centre column and whatever shows
     * there (a card's reveal, the countdown to the next card, a drop alert) goes below it. Called after the rail and a
     * duel's bar have set the column's top and before those are drawn.
     */
    static void reserve(HudFrame f) {
        dockY = f.slotY;
        if (out && outDrawnAt >= 0 && f.now - outDrawnAt >= OUT_HOLD_MS) {
            f.slotY += DOCK_H + DOCK_GAP;
            // The kill feed and the points toasts keep clear of the plate as of a card's reveal.
            f.revealRight = Math.max(f.revealRight, f.gw / 2 + dockWidth(f) / 2);
            f.revealBottom = Math.max(f.revealBottom, dockY + DOCK_H);
        }
    }

    /** True once the out band has moved to the top; for tests. */
    public static boolean isDocked() {
        return out && outDrawnAt >= 0 && Ui.now() - outDrawnAt >= OUT_HOLD_MS + (Ui.reduce() ? 0 : DOCK_FOLD_MS + DOCK_TRAVEL_MS);
    }

    static void render(HudFrame f) {
        if (Minecraft.getInstance().player.isDeadOrDying()) {
            return;
        }
        int y = Math.round(f.gh * 0.3F);
        if (out) {
            if (outDrawnAt < 0) {
                outDrawnAt = f.now;
            }
            long ot = f.now - outDrawnAt;
            if (ot < OUT_HOLD_MS) {
                drawOut(f, y, ot);
            } else {
                dock(f, y, ot - OUT_HOLD_MS);
            }
        } else if (visible) {
            if (downDrawnAt < 0) {
                downDrawnAt = f.now;
            }
            drawDown(f, y, f.now - downDrawnAt);
        } else if (reviving(f.now)) {
            if (reviveDrawnAt < 0) {
                reviveDrawnAt = f.now;
            }
            drawRevive(f, y, f.now - reviveDrawnAt);
        }
    }

    // ---------------------------------------------------------------- band

    /** Bottom edge of the band; the shop's Instant Respawn offer sits under it while this player waits. */
    static int bandBottom(HudFrame f) {
        return Math.round(f.gh * 0.3F) + BAND_BOTTOM;
    }

    private static int bandMid(int y) {
        return y + (BAND_TOP + BAND_BOTTOM) / 2;
    }

    /** The band at {@code open} of its full height, folded about its centre line. */
    private static void band(HudFrame f, int y, float open, int color) {
        int mid = bandMid(y);
        int half = Math.max(1, Math.round((BAND_BOTTOM - BAND_TOP) / 2.0F * open));
        Ui.fill(f.g, 0, mid - half, f.gw, mid + half, color);
    }

    // ---------------------------------------------------------------- down

    private static void drawDown(HudFrame f, int y, long dt) {
        if (Ui.first(dt)) {
            Ui.fill(f.g, 0, bandMid(y) - 1, f.gw, bandMid(y) + 1, Ui.MAG);
            return;
        }
        float open = Ui.steps(dt - FRAME, 1, 0.3F, 0.65F, 1.0F);
        band(f, y, open, Ui.alpha(Ui.INK, 0.62F));
        long ct = dt - 3 * FRAME;
        if (ct < 0 && !Ui.reduce()) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        g.pose().pushMatrix();
        g.pose().translate(Ui.shake(ct), 0.0F);
        drawCountdown(f, y);
        g.pose().popMatrix();
        fuse(f, y);
    }

    private static void drawCountdown(HudFrame f, int y) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int cx = f.gw / 2;
        String header = line1.isBlank() ? HudLayout.tr("hud2.death.header") : HudLayout.spec(line1);
        Ui.textCentered(g, font, Ui.fit(font, header, f.gw - 20), cx, y - 15, Ui.MUTED, false);
        long left = RESPAWN.left(f.now);
        int n = Math.max(1, (int) Math.ceil(Math.max(0L, left) / 1000.0));
        if (n != lastDigit) {
            lastDigit = n;
            if (f.now - deathAt > 50) {
                Sfx.play(n == 1 ? Sfx.TICK_LAST : Sfx.TICK, 0.5F);
            }
        }
        long ndt = RESPAWN.known() ? f.now - (RESPAWN.at() - n * 1000L) : f.now - deathAt;
        float k = Ui.steps(ndt, 2, 4.6F, 4.2F, 4.0F);
        String s = Integer.toString(n);
        WildcardDrawOverlay.shadowedDigit(g, font, s, cx - font.width(s) * k / 2, y - 4, k);
        String watch = spectating && !targetName.isBlank()
                ? HudLayout.tr("hud2.death.watch", HudLayout.spec(targetName))
                : HudLayout.tr("hud2.death.free");
        Ui.textCentered(g, font, Ui.fit(font, watch, f.gw - 20), cx, y + 30, Ui.PAPER, true);
        String keys = spectating && targetCount > 1
                ? HudLayout.tr("hud2.death.switch", HunterWildcardKeyBindings.previousTeammateKeyName(), HunterWildcardKeyBindings.nextTeammateKeyName())
                : "";
        Ui.textCentered(g, font, Ui.fit(font, HudLayout.join(keys, HudLayout.spec(line2)), f.gw - 20), cx, y + 42, Ui.MUTED, true);
    }

    /** The wait left, as a line along the band's bottom edge burning from both ends toward the centre. */
    private static void fuse(HudFrame f, int y) {
        long left = RESPAWN.left(f.now);
        if (left < 0) {
            return;
        }
        float k = Math.clamp(left / (float) waitTotalMs, 0.0F, 1.0F);
        int half = Math.round(f.gw / 2.0F * k);
        int cx = f.gw / 2;
        int by = y + BAND_BOTTOM;
        Ui.fill(f.g, 0, by - 2, f.gw, by, Ui.alpha(Ui.PAPER, 0.08F));
        int color = left <= 1000 ? Ui.MAG : Ui.LIME;
        Ui.fill(f.g, cx - half, by - 2, cx + half, by, color);
        // The burning ends: one pixel brighter at each end.
        if (half > 1) {
            Ui.fill(f.g, cx - half, by - 3, cx - half + 1, by, Ui.PAPER);
            Ui.fill(f.g, cx + half - 1, by - 3, cx + half, by, Ui.PAPER);
        }
    }

    // ---------------------------------------------------------------- revive

    private static void drawRevive(HudFrame f, int y, long rt) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String title = HudLayout.tr("hud2.death.revived");
        int k = 2;
        int slabH = 24;
        int slabW = Math.min(f.gw - 20, font.width(title) * k + 64);
        int cy = y + 10;
        int cx = f.gw / 2;
        if (rt >= REVIVE_FOLD_MS && !Ui.reduce()) {
            long ft = rt - REVIVE_FOLD_MS;
            float sy = Ui.steps(ft, 1, 0.6F, 0.25F, 0.08F, 0.0F);
            if (sy > 0) {
                int mid = bandMid(y);
                g.pose().pushMatrix();
                g.pose().translate(0.0F, mid);
                g.pose().scale(1.0F, sy);
                g.pose().translate(0.0F, -mid);
                band(f, y, 1.0F, Ui.alpha(Ui.INK, 0.62F));
                Ui.slab(g, cx - slabW / 2, cy - slabH / 2, slabW, slabH, Ui.LIME);
                g.pose().popMatrix();
                return;
            }
            float w = Ui.steps(ft - 3 * FRAME, 1, 0.6F, 0.3F, 0.1F, 0.0F);
            int hw = Math.round(f.gw / 2.0F * w);
            if (hw > 0) {
                Ui.fill(g, cx - hw, bandMid(y), cx + hw, bandMid(y) + 1, Ui.LIME);
            }
            return;
        }
        band(f, y, 1.0F, Ui.first(rt) ? Ui.alpha(Ui.PAPER, 0.85F) : Ui.alpha(Ui.INK, 0.62F));
        int w = Math.max(2, Math.round(slabW * Ui.remain(rt, 0.6)));
        Ui.slab(g, cx - w / 2, cy - slabH / 2, w, slabH, Ui.LIME);
        if (rt >= 2 * FRAME || Ui.reduce()) {
            int ty = cy - 4 * k + 1;
            Ui.big(g, font, title, Ui.slabCenterX(font, title, cx - slabW / 2, cy - slabH / 2, slabW, slabH, ty, k), ty, k, Ui.INK, false);
        }
        risingChevrons(f, cx, slabW, y, rt);
    }

    /** Three columns of lime chevrons pointing up on each side of the slab, rising in two-frame steps and thinning. */
    private static void risingChevrons(HudFrame f, int cx, int slabW, int y, long rt) {
        if (Ui.reduce()) {
            return;
        }
        int step = (int) (rt / (2 * Ui.FRAME_MS));
        if (step >= 8) {
            return;
        }
        int color = Ui.alpha(Ui.LIME, 1.0F - step / 8.0F);
        int base = y + BAND_BOTTOM - 14 - step * 5;
        for (int i = 0; i < 3; i++) {
            int off = slabW / 2 + 14 + i * 16;
            int lift = (i % 2) * 6;
            upChevron(f.g, cx - off - 7, base - lift, color);
            upChevron(f.g, cx + off, base - lift, color);
        }
    }

    /** A two-pixel-thick chevron pointing up, seven pixels wide. */
    private static void upChevron(GuiGraphicsExtractor g, int x, int y, int color) {
        for (int i = 0; i < 4; i++) {
            Ui.fill(g, x + 3 - i, y + i, x + 3 - i + 2, y + i + 1, color);
            Ui.fill(g, x + 3 + i, y + i, x + 3 + i + 2, y + i + 1, color);
        }
    }

    // ---------------------------------------------------------------- out

    private static void drawOut(HudFrame f, int y, long ot) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int cx = f.gw / 2;
        if (Ui.first(ot)) {
            band(f, y, 1.0F, Ui.alpha(Ui.MAG, 0.55F));
            return;
        }
        float open = Ui.steps(ot - FRAME, 1, 0.5F, 1.0F);
        band(f, y, open, Ui.alpha(Ui.INK, 0.62F));
        if (open < 1.0F) {
            return;
        }
        int top = y + BAND_TOP;
        int bottom = y + BAND_BOTTOM;
        Ui.fill(g, 0, top, f.gw, top + 1, Ui.alpha(Ui.MAG, 0.7F));
        Ui.fill(g, 0, bottom - 1, f.gw, bottom, Ui.alpha(Ui.MAG, 0.7F));
        int slide = Math.round(Ui.steps(ot - 3 * FRAME, 1, 36.0F, 18.0F, 6.0F, 0.0F));
        int sw = Math.min(36, f.gw / 8);
        Ui.stripes(g, -slide, top + 3, sw, bottom - top - 6, Ui.alpha(Ui.MAG, 0.35F), 0);
        Ui.stripes(g, f.gw - sw + slide, top + 3, sw, bottom - top - 6, Ui.alpha(Ui.MAG, 0.35F), 0);
        String title = HudLayout.tr("ui.death.out");
        long st = ot - 3 * FRAME;
        float k = Ui.steps(st, 2, 4.4F, 3.6F, 3.0F);
        float tx = cx - font.width(title) * k / 2.0F + Ui.shake(st - 6 * FRAME);
        float ty = y - 12 - (k - 3.0F) * 3.5F;
        if (Ui.first(st, 6)) {
            Ui.big(g, font, title, tx - 3, ty, k, Ui.alpha(Ui.PAPER, 0.8F), false);
        }
        Ui.big(g, font, title, tx, ty, k, Ui.MAG, true);
        if (st < 6 * FRAME && !Ui.reduce()) {
            return;
        }
        Ui.textCentered(g, font, Ui.fit(font, HudLayout.tr("hud2.out.line"), f.gw - 20), cx, y + 18, Ui.PAPER, true);
        String keys = outKeys();
        if (!keys.isEmpty()) {
            Ui.textCentered(g, font, keys, cx, y + 31, Ui.MUTED, true);
        }
    }

    /** The keys to switch the player observed; empty when there is nobody to switch to. */
    private static String outKeys() {
        return spectating && targetCount > 0
                ? HudLayout.tr("hud2.out.switch", HunterWildcardKeyBindings.previousTeammateKeyName(), HunterWildcardKeyBindings.nextTeammateKeyName())
                : "";
    }

    /** The plate at the top: as wide as the compass rail, wider when its text needs it. */
    private static int dockWidth(HudFrame f) {
        int text = Math.max(f.font.width(HudLayout.tr("ui.death.out")) * 2, f.font.width(dockLine()));
        return Math.min(Math.max(HudLayout.railW(f.gw), text + 2 * (DOCK_STRIPES + 8)), f.gw - 2 * HudLayout.inset());
    }

    /** Under "已出局" on the plate: the keys, or the note when there is nobody to switch to. */
    private static String dockLine() {
        String keys = outKeys();
        return keys.isEmpty() ? HudLayout.tr("hud2.out.line") : keys;
    }

    /** The out band moving to the top of the centre column, {@code dt} ms after it began to; then the plate there. */
    private static void dock(HudFrame f, int y, long dt) {
        GuiGraphicsExtractor g = f.g;
        int cx = f.gw / 2;
        int w = dockWidth(f);
        int mid = dockY + DOCK_H / 2;
        long pt = Ui.reduce() ? Long.MAX_VALUE / 2 : dt - DOCK_FOLD_MS - DOCK_TRAVEL_MS;
        if (dt < DOCK_FOLD_MS && !Ui.reduce()) {
            int from = bandMid(y);
            g.pose().pushMatrix();
            g.pose().translate(0.0F, from);
            g.pose().scale(1.0F, Ui.steps(dt, 1, 0.6F, 0.25F, 0.08F));
            g.pose().translate(0.0F, -from);
            band(f, y, 1.0F, Ui.alpha(Ui.INK, 0.62F));
            Ui.fill(g, 0, y + BAND_TOP, f.gw, y + BAND_TOP + 1, Ui.alpha(Ui.MAG, 0.7F));
            Ui.fill(g, 0, y + BAND_BOTTOM - 1, f.gw, y + BAND_BOTTOM, Ui.alpha(Ui.MAG, 0.7F));
            g.pose().popMatrix();
            return;
        }
        if (pt < 0) {
            float p = Ui.remain(dt - DOCK_FOLD_MS, 0.6);
            int barY = Math.round(bandMid(y) + (mid - bandMid(y)) * p);
            int half = Math.round(f.gw / 2.0F + (w - f.gw) / 2.0F * p);
            Ui.fill(g, cx - half, barY - 1, cx + half, barY + 1, Ui.MAG);
            return;
        }
        float open = Ui.steps(pt, 1, 0.5F, 1.0F);
        int half = Math.max(1, Math.round(DOCK_H / 2.0F * open));
        int x = cx - w / 2;
        Ui.plate(g, x, mid - half, w, 2 * half, Ui.alpha(Ui.INK, 0.82F), 3);
        f.box("out", x, dockY, w, DOCK_H);
        if (open < 1.0F) {
            return;
        }
        Ui.stripes(g, x + 4, dockY + 4, DOCK_STRIPES, DOCK_H - 8, Ui.alpha(Ui.MAG, 0.35F), 0);
        Ui.stripes(g, x + w - 4 - DOCK_STRIPES, dockY + 4, DOCK_STRIPES, DOCK_H - 8, Ui.alpha(Ui.MAG, 0.35F), 0);
        Font font = f.font;
        String title = HudLayout.tr("ui.death.out");
        g.pose().pushMatrix();
        g.pose().translate(Ui.shake(pt - FRAME), 0.0F);
        Ui.big(g, font, title, cx - font.width(title), dockY + 4, 2, Ui.MAG, true);
        Ui.textCentered(g, font, Ui.fit(font, dockLine(), w - 2 * (DOCK_STRIPES + 8)), cx, dockY + 23, Ui.MUTED, true);
        g.pose().popMatrix();
    }
}
