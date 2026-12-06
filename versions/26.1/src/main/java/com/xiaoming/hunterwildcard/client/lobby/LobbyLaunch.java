package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.lobby.LobbyParam;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload.Member;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The lobby's countdown as a screen of its own: the round is about to start.
 *
 * <p>A slanted wipe with a lime leading edge covers the lobby between the marquee and the bottom bar, then leaves to
 * the right and uncovers the takeover. A band crosses the middle: the red hunter slab comes in from the left, the blue
 * runner slab from the right, fast then slow, each with its side's name, its count and its members, and they stop either
 * side of the centre, where the countdown digit stands. Each digit lands large and drops back in one-frame steps with a
 * lime afterimage for three frames, and knocks both slabs three pixels in, back over four frames; the last digit is
 * magenta. Hazard stripes edge the band and step with the music; streaks in the sides' colours run in from both edges.
 * Above the band the title, inverted for its first frame; under it the round's decisions in chips that come up one
 * after another.</p>
 *
 * <p>When the round starts the start word slams into the centre with one inverted frame of the band, the slabs fly out
 * to their edges faster and faster, and after {@value #GO_HOLD_MS} ms the lobby screen folds shut onto its centre line in
 * four one-frame steps ({@link #fold}). The one-frame flashes follow the flash preference; with reduced motion
 * everything shows its end state.</p>
 */
final class LobbyLaunch {
    /** The wipe covers the lobby in this long, then uncovers the takeover in {@value #WIPE_OUT_MS} ms. */
    static final long WIPE_IN_MS = 100L;
    private static final long WIPE_OUT_MS = 117L;
    /** After the round started: the start word holds this long, then the screen folds shut. */
    static final long GO_HOLD_MS = 320L;
    /** How much of the screen's height stays open in each frame of the fold. */
    private static final float[] FOLD = {0.62F, 0.3F, 0.1F, 0.0F};
    /** From the start of the round until the screen closes: the hold and one frame per fold step, plus one. */
    static final long GO_MS = GO_HOLD_MS + Math.round((FOLD.length + 1) * Ui.FRAME_MS);
    private static final int STREAKS = 18;
    private static final String BRAND = "HUNTER WILDCARD";

    private final LobbyScreen c;

    LobbyLaunch(LobbyScreen c) {
        this.c = c;
    }

    /** How much of the screen's height is left open {@code go} ms after the round started: 1 until the hold ends. */
    static float fold(long go) {
        return go < GO_HOLD_MS ? 1.0F : Ui.steps(go - GO_HOLD_MS, 1, FOLD);
    }

    /** The wipe coming in over the lobby between {@code y0} and {@code y1}, {@code t} ms after the countdown began. */
    void cover(GuiGraphicsExtractor g, int w, int y0, int y1, long t) {
        int h = y1 - y0;
        int start = -(h - 1) / 2 - 6;
        int front = start + Math.round((w - start) * Ui.remain(t, 0.5));
        Ui.slab(g, start, y0, front - start, h, Ui.PANEL2);
        Ui.slab(g, front, y0, 5, h, Ui.LIME);
    }

    /**
     * Draws the takeover between {@code y0} and {@code y1} of a screen {@code w} wide.
     *
     * @param t  ms since the countdown began
     * @param dt ms since the digit last changed
     * @param go ms since the round started, or -1 while the countdown runs
     */
    void draw(GuiGraphicsExtractor g, LobbyStatePayload s, int w, int y0, int y1, long t, long dt, long go) {
        Font font = c.font();
        int h = y1 - y0;
        long in = t - WIPE_IN_MS;
        boolean going = go >= 0;
        int bandH = Math.clamp(Math.round(h * 0.42F), 44, 104);
        int bandTop = y0 + Math.round(h * 0.47F) - bandH / 2;
        int cx = w / 2;
        Ui.fill(g, 0, y0, w, y1, Ui.alpha(Ui.INK, 0.97F));
        Ui.scanlines(g, 0, y0, w, h, 0x07FFFFFF);
        streaks(g, w, cx, bandTop, bandH, in);
        if (!going) {
            title(g, font, w, cx, y0, bandTop, in);
            chips(g, font, s, w, cx, bandTop + bandH, y1, in);
        }
        band(g, font, s, w, cx, bandTop, bandH, in, dt, go);
        if (!going && in < WIPE_OUT_MS && !Ui.reduce()) {
            // The wipe leaves to the right, uncovering the takeover behind it.
            int start = -(h - 1) / 2 - 6;
            int back = start + Math.round((w + 6 - start) * Ui.remain(in, 0.5));
            Ui.slab(g, back, y0, 5, h, Ui.LIME);
            Ui.slab(g, back + 5, y0, w + h - back, h, Ui.PANEL2);
        }
    }

    // ---------------------------------------------------------------- band

    private void band(GuiGraphicsExtractor g, Font font, LobbyStatePayload s, int w, int cx, int top, int bh, long in,
                      long dt, long go) {
        boolean going = go >= 0;
        int k = Math.clamp(bh / 11, 4, 9);
        int gap = Math.max(8 * k + 28, 64);
        int slant = (bh - 1) / 2;
        // In from the edges fast then slow; each new digit knocks the slabs in; at the start they fly out, faster and
        // faster, gone by the end of the hold.
        float arrive = Ui.remain(in, 0.62);
        int knock = going ? 0 : Math.round(Ui.steps(dt, 2, 3.0F, 1.0F, 0.0F));
        float away = !going ? 0.0F : Ui.reduce() ? 1.0F : (float) Math.min(1.0, Math.pow(go / (double) GO_HOLD_MS, 2.0));
        int reach = cx + slant + 8;
        int off = Math.round(reach * (1 - arrive)) + Math.round(reach * away) - knock;

        int phase = Ui.reduce() ? 0 : (int) Math.floor(c.beat.beat() * 4);
        int edge = going ? Ui.LIME : Ui.alpha(Ui.MAG, 0.8F);
        Ui.fill(g, 0, top, w, top + bh, Ui.alpha(Ui.INK, 0.6F));
        Ui.stripes(g, 0, top - 5, w, 3, edge, phase);
        Ui.stripes(g, 0, top + bh + 2, w, 3, edge, -phase);

        // The hunter slab runs from beyond the left edge to just left of the centre gap, the runner slab from just
        // right of it to beyond the right edge; their inner edges lean like every slab, centred on the gap's sides.
        int hx = -slant - 8 - off;
        int hw = cx - gap / 2 + slant / 2 + 8;
        Ui.slab(g, hx, top, hw, bh, Ui.HUNT);
        side(g, font, s, "hunter", hx, top, hw, bh, true, in);
        int rx = cx + gap / 2 - slant / 2 + off;
        int rw = w + slant + 8 - (cx + gap / 2 - slant / 2);
        Ui.slab(g, rx, top, rw, bh, Ui.RUN);
        side(g, font, s, "runner", rx, top, rw, bh, false, in);

        if (going && Ui.first(go)) {
            Ui.fill(g, 0, top, w, top + bh, Ui.PAPER);
        }
        centre(g, font, s, w, cx, top, bh, k, in, dt, go);
    }

    /** A side's name and count against the slab's inner edge, its members under them, one row each. */
    private void side(GuiGraphicsExtractor g, Font font, LobbyStatePayload s, String side, int x, int y, int sw, int bh,
                      boolean left, long in) {
        List<Member> members = new ArrayList<>();
        for (Member m : s.members()) {
            if (side.equals(m.role())) {
                members.add(m);
            }
        }
        String name = LobbyScreen.tr("lobby.side." + side);
        String count = String.valueOf(members.size());
        int pad = 10;
        int ty = y + 6;
        int ink = Ui.INK;
        int countColor = Ui.alpha(ink, 0.6F);
        if (left) {
            int nx = Ui.slabRightX(font, name, x, y, sw, bh, ty, 2, pad);
            Ui.big(g, font, name, nx, ty, 2, ink, false);
            Ui.text(g, font, count, nx - font.width(count) - 5, ty + 7, countColor, false);
        } else {
            int nx = Ui.slabLeftX(x, y, bh, ty, 2, pad);
            Ui.big(g, font, name, nx, ty, 2, ink, false);
            Ui.text(g, font, count, nx + font.width(name) * 2 + 5, ty + 7, countColor, false);
        }
        int rowY = y + 27;
        int rows = Math.max(0, (y + bh - 3 - rowY) / 10);
        int shown = members.size() > rows ? Math.max(0, rows - 1) : members.size();
        int labelMax = Math.max(24, sw / 2 - 24);
        for (int i = 0; i < shown; i++) {
            Member m = members.get(i);
            // The rows arrive one frame apart once the slabs are nearly in, each 6, 2, then 0 pixels out from the centre.
            long at = in - 150L - (long) (i * Ui.FRAME_MS);
            if (at < 0 && !Ui.reduce()) {
                break;
            }
            int e = Math.round(Ui.steps(at, 1, 6.0F, 2.0F, 0.0F));
            int ry = rowY + i * 10;
            String label = Ui.fit(font, m.name(), labelMax);
            if (left) {
                int lx = Ui.slabRightX(font, label, x, y, sw, bh, ry, 1, pad + 11) - e;
                Ui.text(g, font, label, lx, ry, ink, false);
                Ui.face(g, m.name(), lx + font.width(label) + 2, ry, 1);
            } else {
                int lx = Ui.slabLeftX(x, y, bh, ry, 1, pad) + e;
                Ui.face(g, m.name(), lx, ry, 1);
                Ui.text(g, font, label, lx + 11, ry, ink, false);
            }
        }
        if (shown < members.size() && (in >= 150L || Ui.reduce())) {
            String more = LobbyScreen.tr("lobby.members.more", members.size() - shown);
            int ry = rowY + shown * 10;
            int mx = left ? Ui.slabRightX(font, more, x, y, sw, bh, ry, 1, pad) : Ui.slabLeftX(x, y, bh, ry, 1, pad);
            Ui.text(g, font, more, mx, ry, countColor, false);
        }
    }

    /** The countdown digit in the gap between the slabs, or the start word once the round started. */
    private void centre(GuiGraphicsExtractor g, Font font, LobbyStatePayload s, int w, int cx, int top, int bh, int k,
                        long in, long dt, long go) {
        boolean going = go >= 0;
        if (!going) {
            Ui.spaced(g, font, "VS", cx - Ui.spacedWidth(font, "VS", 2) / 2, top + 4, Ui.alpha(Ui.PAPER, 0.5F), 2);
        }
        String word = going ? LobbyScreen.tr("lobby.launch.go") : String.valueOf(Math.max(1, s.countdown()));
        float base = going ? Math.max(2, Math.min(k, (w * 0.6F) / Math.max(1, font.width(word) - 1) / Ui.POP_BIG[0])) : k;
        // The first digit lands as the wipe uncovers the band.
        long since = going ? go : Math.min(dt, in);
        float pk = base * Ui.pop(since, Ui.POP_BIG);
        float x = cx - (font.width(word) - 1) * pk / 2.0F;
        float y = top + bh / 2.0F - 4 * pk + (going ? 0 : 3);
        int color = going ? Ui.LIME : s.countdown() <= 1 ? Ui.MAG : Ui.PAPER;
        if (Ui.first(since, 3)) {
            Ui.big(g, font, word, x - 3, y, pk, Ui.alpha(going ? Ui.PAPER : Ui.LIME, 0.9F), false);
        }
        Ui.big(g, font, word, x, y, pk, color, true);
    }

    // ---------------------------------------------------------------- above and under the band

    private static void title(GuiGraphicsExtractor g, Font font, int w, int cx, int y0, int bandTop, long in) {
        if (in < 0 && !Ui.reduce()) {
            return;
        }
        String title = LobbyScreen.tr("lobby.countdown");
        int k = font.width(title) * 2 <= w - 40 ? 2 : 1;
        int tw = font.width(title) * k;
        int ty = bandTop - 12 - 8 * k;
        if (ty < y0 + 2) {
            return;
        }
        boolean inv = Ui.first(in);
        if (inv) {
            Ui.plate(g, cx - tw / 2 - 4, ty - 3, tw + 8, 8 * k + 5, Ui.PAPER, 3);
        }
        Ui.big(g, font, title, cx - tw / 2.0F, ty, k, inv ? Ui.INK : Ui.PAPER, !inv);
        int by = ty - 13;
        if (by >= y0 + 3) {
            Ui.spaced(g, font, BRAND, cx - Ui.spacedWidth(font, BRAND, 2) / 2, by, Ui.DIM, 2);
        }
    }

    /** The round's decisions as chips centred under the band; the host also reads how to stop the countdown. */
    private void chips(GuiGraphicsExtractor g, Font font, LobbyStatePayload s, int w, int cx, int bandBot, int y1, long in) {
        boolean host = c.host(s);
        int y = bandBot + 12;
        int hintY = y1 - 12;
        if (host && hintY > y + 16 && (in >= 0 || Ui.reduce())) {
            Ui.textCentered(g, font, Ui.fit(font, LobbyScreen.tr("lobby.countdown.stop"), w - 40), cx, hintY, Ui.DIM, false);
        }
        if (y + 13 > (host ? hintY - 3 : y1)) {
            return;
        }
        List<String[]> items = decisions(s);
        int gap = 4;
        int[] widths = new int[items.size()];
        int n = items.size();
        int total = -gap;
        for (int i = 0; i < n; i++) {
            widths[i] = font.width(items.get(i)[0]) + 6 + font.width(items.get(i)[1]) + 12;
            total += widths[i] + gap;
        }
        // Chips that do not fit are left out from the end: the parameters first, the format last.
        while (n > 1 && total > w - 28) {
            n--;
            total -= widths[n] + gap;
        }
        int x = cx - total / 2;
        for (int i = 0; i < n; i++) {
            long at = in - 220L - (long) (i * 2 * Ui.FRAME_MS);
            if (at < 0 && !Ui.reduce()) {
                break;
            }
            int e = Math.round(Ui.steps(at, 1, 6.0F, 2.0F, 0.0F));
            String[] item = items.get(i);
            Ui.plate(g, x, y + e, widths[i], 13, Ui.PANEL2, 2);
            Ui.text(g, font, item[0], x + 6, y + 3 + e, Ui.DIM, false);
            Ui.text(g, font, item[1], x + 12 + font.width(item[0]), y + 3 + e, Ui.PAPER, false);
            x += widths[i] + gap;
        }
    }

    /** The format, the number of banned cards and the parameters, as label and value. */
    private static List<String[]> decisions(LobbyStatePayload s) {
        SyncConfigPayload sync = ClientGameStatus.latest();
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{LobbyScreen.tr("lobby.summary.format"), LobbyStage.formatLabel(s)});
        items.add(new String[]{LobbyScreen.tr("lobby.summary.bans"), LobbyScreen.tr("lobby.launch.cards", s.bans().size())});
        for (LobbyParam p : LobbyStage.shownParams(s, sync)) {
            items.add(new String[]{LobbyScreen.tr("lobby.param." + p.name().toLowerCase(Locale.ROOT)), LobbyStage.paramLabel(p, s, sync)});
        }
        return items;
    }

    /** Thin streaks in the sides' colours running in from both edges toward the centre, a few pixels a frame. */
    private static void streaks(GuiGraphicsExtractor g, int w, int cx, int bandTop, int bh, long in) {
        long frames = Ui.reduce() || in < 0 ? 0 : (long) (in / Ui.FRAME_MS);
        for (int i = 0; i < STREAKS; i++) {
            boolean left = i % 2 == 0;
            int len = 16 + (i * 29) % 44;
            int y = bandTop - 22 + (i * 41) % (bh + 44);
            int speed = 4 + (i * 7) % 5;
            int p = (int) Math.floorMod(i * 97L + frames * speed, (long) cx + len);
            int x = left ? p - len : w - p;
            Ui.fill(g, x, y, x + len, y + 1, Ui.alpha(left ? Ui.HUNT : Ui.RUN, 0.22F));
        }
    }
}
