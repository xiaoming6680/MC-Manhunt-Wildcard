package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload.Member;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The entrance played when a lobby opens, before the lobby itself is built.
 *
 * <p>On a dark screen a lime line grows out from the centre, fast then slow, and opens into a band in four one-frame
 * steps. The hunter slab comes in from the left and the runner slab from the right, fast then slow, and stop either
 * side of the centre, where the lobby's title lands large and drops back in one-frame steps: the band is inverted for
 * the title's first frame, a lime afterimage stays for three, and the slabs are knocked three pixels out and back. Under
 * the band the host and the number of members come up one after the other; streaks in the sides' colours run in from
 * both edges. Then the screen parts along the centre line, the upper half leaving upwards and the lower half downwards,
 * faster and faster, and the lobby is built behind them. A click goes straight to the parting. One flash per
 * entrance, which follows the flash preference; with reduced motion, or when the lobby pops up during its countdown,
 * the lobby opens without the entrance.</p>
 */
public final class LobbyEntrance {
    /** The line has grown and the band opens. */
    private static final long OPEN_AT = 133L;
    /** The title lands. */
    private static final long SLAM_AT = 217L;
    /** The screen parts, and the lobby starts building behind it. */
    public static final long PART_AT = 1_050L;
    private static final long PART_MS = 200L;
    public static final long TOTAL_MS = PART_AT + PART_MS;
    /** How much of the band's height is open in each frame after {@link #OPEN_AT}. */
    private static final float[] OPEN = {0.18F, 0.5F, 0.82F, 1.0F};
    private static final int STREAKS = 16;
    private static final String BRAND = "HUNTER WILDCARD";

    private final LobbyScreen c;
    private boolean slammed;
    private boolean parted;

    LobbyEntrance(LobbyScreen c) {
        this.c = c;
    }

    /** A click skipped to the parting: the landing's sound, which the skip passed over, is not played after it. */
    void skip() {
        slammed = true;
    }

    /** Draws the entrance over a screen {@code w} by {@code h}, {@code t} ms after it began. */
    void draw(GuiGraphicsExtractor g, LobbyStatePayload s, int w, int h, long t) {
        if (t >= SLAM_AT && !slammed) {
            slammed = true;
            Sfx.play(Sfx.VS, 0.6F);
        }
        if (t < PART_AT) {
            layer(g, s, w, h, t);
            return;
        }
        if (!parted) {
            parted = true;
            Sfx.play(Sfx.TAB, 0.5F);
        }
        // Each half leaves from the centre line, faster and faster; the lobby shows through the opening.
        float u = Math.min(1.0F, (t - PART_AT) / (float) PART_MS);
        int cy = h / 2;
        int off = Math.round((cy + 2) * u * u);
        if (cy - off > 0) {
            g.enableScissor(0, 0, w, cy - off);
            g.pose().pushMatrix();
            g.pose().translate(0, -off);
            layer(g, s, w, h, t);
            g.pose().popMatrix();
            g.disableScissor();
            Ui.fill(g, 0, cy - off - 1, w, cy - off, Ui.LIME);
        }
        if (cy + off < h) {
            g.enableScissor(0, cy + off, w, h);
            g.pose().pushMatrix();
            g.pose().translate(0, off);
            layer(g, s, w, h, t);
            g.pose().popMatrix();
            g.disableScissor();
            Ui.fill(g, 0, cy + off, w, cy + off + 1, Ui.LIME);
        }
    }

    /** The whole entrance as it stands {@code t} ms in, before it parts. */
    private void layer(GuiGraphicsExtractor g, LobbyStatePayload s, int w, int h, long t) {
        Font font = c.font();
        int cx = w / 2;
        int cy = h / 2;
        Ui.fill(g, 0, 0, w, h, Ui.INK);
        Ui.scanlines(g, 0, 0, w, h, 0x07FFFFFF);
        if (t < OPEN_AT) {
            int half = Math.round((cx + 1) * Ui.remain(t, 0.55));
            Ui.fill(g, cx - half, cy, cx + half, cy + 1, Ui.LIME);
            return;
        }
        int bandH = Math.clamp(Math.round(h * 0.34F), 48, 92);
        int bandTop = cy - bandH / 2;
        long in = t - OPEN_AT;
        int bh = Math.max(2, Math.round(bandH * Ui.steps(in, 1, OPEN)));
        streaks(g, w, cx, bandTop, bandH, in);
        band(g, font, w, cx, cy - bh / 2, bh, bandH, t);
        if (t >= SLAM_AT) {
            int by = bandTop - 18;
            if (by >= 4) {
                Ui.spaced(g, font, BRAND, cx - Ui.spacedWidth(font, BRAND, 2) / 2, by, Ui.DIM, 2);
            }
            chips(g, font, s, cx, bandTop + bandH + 12, t - SLAM_AT - 150L);
        }
    }

    /** The band: the two slabs either side of the centre and the title between them. */
    private void band(GuiGraphicsExtractor g, Font font, int w, int cx, int top, int bh, int bandH, long t) {
        String title = LobbyScreen.tr("lobby.title");
        int tw = Math.max(1, font.width(title) - 1);
        // As large as the band allows, and small enough that the first, largest frame of the landing stays on screen.
        int k = Math.max(2, Math.min(Math.clamp(bandH / 18, 2, 5), Math.round(w * 0.9F / Ui.POP_BIG[0] / tw)));
        int gap = tw * k + 36;
        int slant = (bh - 1) / 2;
        long slam = t - SLAM_AT;
        boolean inv = slam >= 0 && Ui.first(slam);

        int phase = Ui.reduce() ? 0 : (int) Math.floor(c.beat.beat() * 4);
        Ui.fill(g, 0, top, w, top + bh, Ui.alpha(Ui.PANEL, 0.9F));
        Ui.stripes(g, 0, top - 5, w, 3, Ui.alpha(Ui.LIME, 0.8F), phase);
        Ui.stripes(g, 0, top + bh + 2, w, 3, Ui.alpha(Ui.LIME, 0.8F), -phase);

        float arrive = Ui.remain(t - OPEN_AT, 0.62);
        int knock = slam < 0 ? 0 : Math.round(Ui.steps(slam, 2, 3.0F, 1.0F, 0.0F));
        int reach = cx + slant + 8;
        int off = Math.round(reach * (1 - arrive)) + knock;
        int hx = -slant - 8 - off;
        int hw = cx - gap / 2 + slant / 2 + 8;
        Ui.slab(g, hx, top, hw, bh, Ui.HUNT);
        int rx = cx + gap / 2 - slant / 2 + off;
        int rw = w + slant + 8 - (cx + gap / 2 - slant / 2);
        Ui.slab(g, rx, top, rw, bh, Ui.RUN);
        if (bh == bandH) {
            sideName(g, font, "hunter", hx, top, hw, bh, w, true);
            sideName(g, font, "runner", rx, top, rw, bh, w, false);
        }
        if (inv) {
            Ui.fill(g, 0, top, w, top + bh, Ui.PAPER);
        }
        if (slam < 0) {
            return;
        }
        float pk = k * Ui.pop(slam, Ui.POP_BIG);
        float x = cx - tw * pk / 2.0F;
        float y = top + bh / 2.0F - 4 * pk;
        if (Ui.first(slam, 3)) {
            Ui.big(g, font, title, x - 3, y, pk, Ui.alpha(Ui.LIME, 0.9F), false);
        }
        Ui.big(g, font, title, x, y, pk, inv ? Ui.INK : Ui.PAPER, !inv);
    }

    /** A side's name against the slab's inner edge, in the middle of the band; left out where it would leave the screen. */
    private static void sideName(GuiGraphicsExtractor g, Font font, String side, int x, int y, int sw, int bh, int w,
            boolean left) {
        String name = LobbyScreen.tr("lobby.side." + side);
        int ty = y + bh / 2 - 8;
        int nx = left ? Ui.slabRightX(font, name, x, y, sw, bh, ty, 2, 12) : Ui.slabLeftX(x, y, bh, ty, 2, 12);
        if (nx < 4 || nx + font.width(name) * 2 > w - 4) {
            return;
        }
        Ui.big(g, font, name, nx, ty, 2, Ui.alpha(Ui.INK, 0.85F), false);
    }

    /** The host and the number of members as two chips under the band, one frame after the other. */
    private void chips(GuiGraphicsExtractor g, Font font, LobbyStatePayload s, int cx, int y, long at) {
        Member host = LobbyScreen.find(s, s.host());
        String[][] items = {
                {LobbyScreen.tr("lobby.host"), host == null ? "-" : host.name()},
                {LobbyScreen.tr("lobby.members"), String.valueOf(s.members().size())},
        };
        int gap = 4;
        int[] widths = new int[items.length];
        int total = -gap;
        for (int i = 0; i < items.length; i++) {
            widths[i] = font.width(items[i][0]) + 6 + font.width(items[i][1]) + 12;
            total += widths[i] + gap;
        }
        int x = cx - total / 2;
        for (int i = 0; i < items.length; i++) {
            long d = at - (long) (i * 2 * Ui.FRAME_MS);
            if (d < 0 && !Ui.reduce()) {
                break;
            }
            int e = Math.round(Ui.steps(d, 1, 6.0F, 2.0F, 0.0F));
            Ui.plate(g, x, y + e, widths[i], 13, Ui.PANEL2, 2);
            Ui.text(g, font, items[i][0], x + 6, y + 3 + e, Ui.DIM, false);
            Ui.text(g, font, items[i][1], x + 12 + font.width(items[i][0]), y + 3 + e, Ui.PAPER, false);
            x += widths[i] + gap;
        }
    }

    /** Thin streaks in the sides' colours running in from both edges toward the centre, a few pixels a frame. */
    private static void streaks(GuiGraphicsExtractor g, int w, int cx, int bandTop, int bh, long in) {
        long frames = Ui.reduce() || in < 0 ? 0 : (long) (in / Ui.FRAME_MS);
        for (int i = 0; i < STREAKS; i++) {
            boolean left = i % 2 == 0;
            int len = 16 + (i * 29) % 44;
            int y = bandTop - 26 + (i * 37) % (bh + 52);
            int speed = 4 + (i * 7) % 5;
            int p = (int) Math.floorMod(i * 89L + frames * speed, (long) cx + len);
            int x = left ? p - len : w - p;
            Ui.fill(g, x, y, x + len, y + 1, Ui.alpha(left ? Ui.HUNT : Ui.RUN, 0.22F));
        }
    }
}
