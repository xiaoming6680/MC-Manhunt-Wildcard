package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.music.Rhythm;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The lobby's elements that keep moving while nobody acts, each carrying one layer of the music (see the design notes
 * in findings.md): the marquee steps at a fixed 12 steps a second and its stride follows the high band; the hazard belt
 * under the step rail drifts with the high band and a chase of one runner and two hunter chevrons runs along it; the
 * two edge spectra follow the three bands and kick out on every kick drum hit; the stage brackets jump out on every beat
 * (further on the bar line); the beat ticker lights one cell per beat. With reduced motion everything stands at phase 0.
 *
 * <p>One instance per screen: it keeps the running offsets, so a change of speed never makes anything jump.</p>
 */
final class LobbyBackdrop {
    private static final double MARQUEE_STEPS_PER_SECOND = 12.0;
    private static final int MARQUEE_GAP = 14;
    private static final int SPECTRUM_ROW = 5;
    private static final int SPECTRUM_MAX = 26;
    /** One beat's kick pop of the spectra decays by this factor every frame. */
    private static final double KICK_DECAY = 0.72;

    private long lastMs = -1L;
    private double marqueeSteps;
    private double marqueeX;
    private double beltX;
    private double chaseX;

    /** Advances the running offsets to now; call once per frame before drawing. */
    void advance(Rhythm.Beat b) {
        long now = Ui.now();
        double dt = lastMs < 0 ? 0.0 : Math.min(0.1, (now - lastMs) / 1000.0);
        lastMs = now;
        if (Ui.reduce()) {
            return;
        }
        double before = Math.floor(marqueeSteps);
        marqueeSteps += dt * MARQUEE_STEPS_PER_SECOND;
        int stepsTaken = (int) (Math.floor(marqueeSteps) - before);
        marqueeX += stepsTaken * (1 + Math.round(b.high() * 2.0F));
        beltX += dt * (10.0 + 50.0 * b.high());
        chaseX += dt * (34.0 + 40.0 * b.mid());
    }

    /** A strip of small spaced words running left, the tokens separated by small diamonds. */
    void marquee(GuiGraphicsExtractor g, Font font, int x, int y, int w, List<String> tokens, Rhythm.Beat b) {
        Ui.fill(g, x, y, x + w, y + 11, Ui.PANEL);
        int period = 0;
        for (String token : tokens) {
            period += Ui.spacedWidth(font, token, 1) + MARQUEE_GAP;
        }
        if (period <= 0) {
            return;
        }
        int color = Ui.alpha(Ui.PAPER, 0.18F + 0.22F * b.high());
        g.enableScissor(x, y, x + w, y + 11);
        int start = x - (int) Math.floorMod(Math.round(marqueeX), period);
        for (int cx = start; cx < x + w; ) {
            for (String token : tokens) {
                int tw = Ui.spacedWidth(font, token, 1);
                if (cx + tw >= x) {
                    Ui.spaced(g, font, token, cx, y + 2, color, 1);
                }
                Ui.diamond(g, cx + tw + MARQUEE_GAP / 2, y + 5, 1, color);
                cx += tw + MARQUEE_GAP;
            }
        }
        g.disableScissor();
    }

    /** The hazard belt with the chase running along it: one runner chevron ahead of two hunters. */
    void belt(GuiGraphicsExtractor g, int x, int y, int w, Rhythm.Beat b) {
        Ui.stripes(g, x, y, w, 4, Ui.alpha(Ui.PAPER, 0.07F), (int) Math.round(beltX));
        int loop = w + 60;
        int lead = x - 30 + (int) Math.floorMod(Math.round(chaseX), loop);
        // The hunters keep a gap that breathes with the low band: the chase never quite closes.
        int gap = 9 + Math.round(5 * (1 - b.low()));
        chase(g, lead, y, Ui.RUN, x, w);
        chase(g, lead - gap - 6, y, Ui.HUNT, x, w);
        chase(g, lead - gap - 16, y, Ui.HUNT, x, w);
    }

    private static void chase(GuiGraphicsExtractor g, int cx, int y, int color, int x, int w) {
        if (cx >= x && cx + 4 <= x + w) {
            Ui.chevron(g, cx, y - 1, 1, color, 6);
        }
    }

    /**
     * One edge spectrum: rows of bars growing inward from the screen edge, the bottom rows on the low band and the top
     * rows on the high band, kicked out to full length by each kick drum hit.
     */
    void spectrum(GuiGraphicsExtractor g, int edgeX, int y, int h, boolean left, int color, Rhythm.Beat b) {
        int rows = Math.max(1, h / SPECTRUM_ROW);
        float kick = Ui.reduce() || Double.isInfinite(b.sinceKick()) ? 0.0F
                : (float) Math.pow(KICK_DECAY, b.sinceKick() * 1000.0 / Ui.FRAME_MS);
        double phase = Ui.reduce() ? 0.0 : b.beat();
        for (int r = 0; r < rows; r++) {
            float t = rows == 1 ? 0.0F : r / (float) (rows - 1);
            float band = t < 0.5F ? lerp(b.low(), b.mid(), t * 2) : lerp(b.mid(), b.high(), t * 2 - 1);
            double wobble = 0.5 + 0.5 * Math.sin(phase * Math.PI * 0.5 + r * 1.7);
            float level = Math.min(1.0F, band * (0.6F + 0.4F * (float) wobble) + kick * (1 - t) * 0.6F);
            int len = 2 + Math.round(level * SPECTRUM_MAX);
            int ry = y + h - (r + 1) * SPECTRUM_ROW;
            int c = Ui.alpha(color, 0.22F + 0.3F * level);
            if (left) {
                Ui.fill(g, edgeX, ry, edgeX + len, ry + 2, c);
            } else {
                Ui.fill(g, edgeX - len, ry, edgeX, ry + 2, c);
            }
        }
    }

    /** Corner brackets of a box that jump out one pixel on each beat and two on the bar line. */
    static void brackets(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, Rhythm.Beat b) {
        int out = 0;
        if (b.live() && !Ui.reduce()) {
            boolean bar = b.inBar() == 0;
            out = Math.round(Ui.steps(b.sinceBeatMs(), 2, bar ? 2.0F : 1.0F, bar ? 1.0F : 0.0F, 0.0F));
        }
        int l = 8;
        int x1 = x - out;
        int y1 = y - out;
        int x2 = x + w + out;
        int y2 = y + h + out;
        Ui.fill(g, x1, y1, x1 + l, y1 + 1, color);
        Ui.fill(g, x1, y1, x1 + 1, y1 + l, color);
        Ui.fill(g, x2 - l, y1, x2, y1 + 1, color);
        Ui.fill(g, x2 - 1, y1, x2, y1 + l, color);
        Ui.fill(g, x1, y2 - 1, x1 + l, y2, color);
        Ui.fill(g, x1, y2 - l, x1 + 1, y2, color);
        Ui.fill(g, x2 - l, y2 - 1, x2, y2, color);
        Ui.fill(g, x2 - 1, y2 - l, x2, y2, color);
    }

    /** Four cells, one lit per beat, and the bar number of the 16-bar phrase; returns the width drawn. */
    static int ticker(GuiGraphicsExtractor g, Font font, int x, int y, Rhythm.Beat b) {
        int beat = Ui.reduce() ? 0 : b.inBar();
        for (int i = 0; i < Rhythm.BEATS_PER_BAR; i++) {
            int color = i == beat ? (i == 0 ? Ui.PAPER : Ui.LIME) : Ui.alpha(Ui.PAPER, i < beat ? 0.3F : 0.12F);
            Ui.fill(g, x + i * 7, y, x + i * 7 + 5, y + 5, color);
        }
        int bar = Ui.reduce() ? 1 : Math.floorMod(b.bar(), 16) + 1;
        String label = (bar < 10 ? "0" : "") + bar;
        Ui.text(g, font, label, x + 30, y - 1, Ui.DIM, false);
        return 30 + font.width(label);
    }

    /** The huge step number behind the stage, drifting one pixel left per bar over an eight-bar cycle. */
    static void numeral(GuiGraphicsExtractor g, Font font, String text, int right, int bottom, int k, float pop, Rhythm.Beat b) {
        int drift = Ui.reduce() ? 0 : Math.floorMod(b.bar(), 8);
        float scale = k * pop;
        int w = font.width(text) - 1;
        float x = right - w * scale - drift;
        float y = bottom - 8 * scale;
        Ui.big(g, font, text, x, y, scale, Ui.alpha(Ui.PAPER, 0.05F), false);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
