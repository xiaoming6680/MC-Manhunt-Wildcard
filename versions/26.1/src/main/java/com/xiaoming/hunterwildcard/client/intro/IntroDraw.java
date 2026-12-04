package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Drawing pieces the tutorial shares between its steps: pixel lines and dot rings, the game's compass, the wildcard
 * card's back and face (the same look as the HUD reveal, so the real card is recognised later), keycaps and buttons. Shapes are
 * built from a few fills each (rows in two-pixel steps, dots instead of full outlines), since every fill is one more
 * element for the GUI renderer.
 */
final class IntroDraw {
    static final int CARD_H = 40;
    /** The game's compass item, frame by frame: frame 16 points up the screen and the frames turn clockwise. */
    private static final Identifier[] COMPASS = new Identifier[32];

    static {
        for (int i = 0; i < COMPASS.length; i++) {
            COMPASS[i] = Identifier.withDefaultNamespace("textures/item/compass_" + (i < 10 ? "0" : "") + i + ".png");
        }
    }

    private IntroDraw() {
    }

    /** Squares of {@code size} pixels every {@code size} pixels from (x0, y0) to (x1, y1). */
    static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int size, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        int n = Math.max(1, Math.round(Math.max(Math.abs(dx), Math.abs(dy)) / size));
        for (int i = 0; i <= n; i++) {
            int x = Math.round(x0 + dx * i / n - size / 2.0F);
            int y = Math.round(y0 + dy * i / n - size / 2.0F);
            Ui.fill(g, x, y, x + size, y + size, color);
        }
    }

    /** {@code dots} one-pixel dots spaced evenly on a circle (a compass bezel or a radar ring). */
    static void dots(GuiGraphicsExtractor g, int cx, int cy, float r, int dots, int color) {
        for (int i = 0; i < dots; i++) {
            double a = Math.PI * 2 * i / dots;
            int x = Math.round(cx + (float) Math.cos(a) * r);
            int y = Math.round(cy + (float) Math.sin(a) * r);
            Ui.fill(g, x, y, x + 1, y + 1, color);
        }
    }

    /** Compass needle from (cx, cy) towards {@code angle}: a dim tail, a paper shaft and a coloured tip. */
    static void needle(GuiGraphicsExtractor g, int cx, int cy, double angle, int len, int tip) {
        float ux = (float) Math.cos(angle);
        float uy = (float) Math.sin(angle);
        line(g, cx - ux * len * 0.45F, cy - uy * len * 0.45F, cx, cy, 2, Ui.DIM);
        line(g, cx, cy, cx + ux * len * 0.7F, cy + uy * len * 0.7F, 2, Ui.PAPER);
        line(g, cx + ux * len * 0.7F, cy + uy * len * 0.7F, cx + ux * len, cy + uy * len, 2, tip);
        Ui.fill(g, cx - 1, cy - 1, cx + 1, cy + 1, Ui.INK);
    }

    /** The compass item's frame whose needle points at {@code angle} (radians on screen: 0 right, growing clockwise). */
    static int compassFrame(double angle) {
        return Math.floorMod(16 + (int) Math.round((angle + Math.PI / 2) / (Math.PI * 2) * COMPASS.length), COMPASS.length);
    }

    /**
     * The game's compass item, {@code k} pixels per texel and centred on (cx, cy), with its needle pointing at
     * {@code angle}: players know it at a glance, and like the item it turns in 32 steps. {@code color} multiplies it
     * (white for as is).
     */
    static void compass(GuiGraphicsExtractor g, int cx, int cy, int k, double angle, int color) {
        Ui.image(g, COMPASS[compassFrame(angle)], cx - 8 * k, cy - 8 * k, 16 * k, 16 * k, color);
    }

    /** Card back: ink plate, lime frame, lime hatching and a "?" (as the HUD reveal's back). */
    static void cardBack(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, int phase) {
        Ui.plate(g, x, y, w, h, Ui.INK, 5);
        Ui.frame(g, x + 2, y + 2, w - 4, h - 4, Ui.LIME);
        Ui.stripes(g, x + 4, y + 4, w - 8, h - 8, Ui.alpha(Ui.LIME, 0.18F), phase);
        int k = h >= 30 ? 2 : 1;
        Ui.big(g, font, "?", x + w / 2.0F - 2.5F * k, y + h / 2.0F - 4 * k, k, Ui.LIME, false);
    }

    /**
     * Card face: a lime plate with a micro label top left, an optional note top right and the name twice as large
     * (as the HUD reveal's face). {@code color} is the plate (lime; paper for an inverted frame).
     */
    static void cardFace(GuiGraphicsExtractor g, Font font, int x, int y, int w, String micro, String note, String name, int color) {
        int ink = Ui.alpha(Ui.INK, 0.7F);
        Ui.plate(g, x, y, w, CARD_H, color, 5);
        Ui.spaced(g, font, micro, x + 6, y + 5, ink, 1);
        if (!note.isEmpty()) {
            String shown = Ui.fit(font, note, w - 18 - Ui.spacedWidth(font, micro, 1));
            Ui.text(g, font, shown, x + w - 6 - font.width(shown), y + 5, ink, false);
        }
        int k = Ui.scaleToFit(font, name, 2, w - 12);
        Ui.big(g, font, name, Math.round(x + w / 2.0F - font.width(name) * k / 2.0F), y + (k == 2 ? 17 : 21), k, Ui.INK, false);
    }

    /** Width of a card face that holds {@code name} twice as large and the micro label beside the note. */
    static int faceWidth(Font font, String name, String micro, String note) {
        return Math.max(Math.max(132, font.width(name) * 2 + 40), Ui.spacedWidth(font, micro, 1) + font.width(note) + 18);
    }

    /** A large digit in paper over a lime copy half a pixel down and right (as the HUD countdown). */
    static void digit(GuiGraphicsExtractor g, Font font, String s, float x, float y, float k) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        g.pose().pushMatrix();
        g.pose().translate(0.5F, 0.5F);
        Ui.text(g, font, s, 0, 0, Ui.LIME, false);
        g.pose().popMatrix();
        Ui.text(g, font, s, 0, 0, Ui.PAPER, false);
        g.pose().popMatrix();
    }

    /**
     * A keycap: a raised face over a darker base. Pressed, the face sits two pixels lower on the base; lit, it is
     * lime with ink text.
     */
    static void keycap(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label, boolean down, boolean lit) {
        Ui.plate(g, x, y + 2, w, h - 2, lit ? 0xFF6E8A12 : 0xFF0E0E14, 2);
        int fy = down ? y + 2 : y;
        Ui.plate(g, x, fy, w, h - 3, lit ? Ui.LIME : Ui.PANEL2, 2);
        Ui.fill(g, x + 2, fy + 1, x + w - 3, fy + 2, Ui.alpha(Ui.PAPER, lit ? 0.5F : 0.12F));
        int k = Ui.scaleToFit(font, label, 2, w - 6);
        float tx = x + w / 2.0F - (font.width(label) - 1) * k / 2.0F;
        float ty = fy + (h - 3) / 2.0F - 4 * k + (k == 2 ? 1 : 0);
        Ui.big(g, font, label, tx, ty, k, lit ? Ui.INK : Ui.PAPER, false);
    }

    /**
     * A button: lime when primary, dark otherwise, with a lime outline under the mouse; registers its hit box.
     * Returns its width.
     */
    static int button(IntroScreen s, GuiGraphicsExtractor g, String id, int x, int y, int h, String label, boolean primary,
            Runnable action) {
        Font font = s.font();
        int w = font.width(label) + (primary ? 26 : 16);
        boolean hover = s.mouseIn(x, y, x + w, y + h);
        boolean inv = Ui.first(Ui.now() - s.pressedAt(id));
        int base = inv ? Ui.PAPER : primary ? Ui.LIME : hover ? Ui.HOVER : Ui.PANEL2;
        Ui.plate(g, x, y, w, h, base, 3);
        int ink = primary || inv ? Ui.INK : Ui.PAPER;
        int ty = y + (h - 8) / 2;
        Ui.text(g, font, label, x + 8, ty, ink, false);
        if (primary) {
            int cx = x + w - 13;
            int step = Ui.reduce() ? 0 : (int) (Ui.now() / 160L % 3);
            Ui.chevron(g, cx + step, ty, 1, ink, 8);
        }
        if (hover && !inv) {
            Ui.frame(g, x - 1, y - 1, w + 2, h + 2, primary ? Ui.PAPER : Ui.LIME);
        }
        s.hit(id, x, y, x + w, y + h, action);
        return w;
    }

    /** Width {@link #button} will take for {@code label}. */
    static int buttonWidth(Font font, String label, boolean primary) {
        return font.width(label) + (primary ? 26 : 16);
    }
}
