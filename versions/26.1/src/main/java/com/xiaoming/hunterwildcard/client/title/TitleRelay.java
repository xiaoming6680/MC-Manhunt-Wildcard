package com.xiaoming.hunterwildcard.client.title;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.intro.IntroLogo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.ARGB;

/**
 * The hand-over from the loading screen to the title, over the entrance track's two lead-in sections.
 *
 * <p>While the loading screen fades out, the game draws the title screen under it: so the first frame here is the
 * loading screen itself, the brand colour and the Mojang Studios logo drawn exactly as {@link LoadingOverlay} draws them
 * (same centre, size, texture halves and pipeline), and only its progress bar fades away. Then, on the track's hits:</p>
 *
 * <ol>
 * <li>{@link TitleClock#CRACK}: the logo cracks into blocks, each nudged off its place by a pixel, and the screen shakes.</li>
 * <li>{@link TitleClock#RECEDE}: the brand colour recedes behind a slanted lime seam to the ink of the title; the blocks
 * turn into plain paper squares (lime for a frame) and drift apart, slowing down.</li>
 * <li>{@link TitleClock#GATHER}: the squares gather, faster and faster, into the place of the MANHUNT letters, which
 * land on {@link TitleClock#LAND} and take their place.</li>
 * </ol>
 */
final class TitleRelay {
    /** Blocks per half of the logo: the texture's halves are 120 by 60 texels, cut into 20-texel squares. */
    private static final int COLS = 6, ROWS = 3, TEXELS = 20;
    private static final int BLOCKS = COLS * ROWS * 2;
    /** Where the blocks land: a grid over the letters' part of the logo canvas, in logo units. */
    private static final int TARGET_COLS = 12, TARGET_ROWS = 3;
    private static final float TARGET_TOP = 2.0F, TARGET_BOTTOM = 30.0F;
    private static final int LOGO_BACKGROUND = 0xFFEF323D;
    private static final int LOGO_BACKGROUND_DARK = 0xFF000000;
    private static final float SEAM_TILT = 0.2F;

    private TitleRelay() {
    }

    /** The loading screen's background colour, dark when the accessibility option asks for it. */
    static int brand() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options != null && mc.options.darkMojangStudiosBackground().get() ? LOGO_BACKGROUND_DARK : LOGO_BACKGROUND;
    }

    static void render(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        double beat = clock.beat();
        if (beat >= clock.hit(TitleClock.LAND)) {
            return;
        }
        background(g, clock, layout);
        if (beat < clock.hit(TitleClock.CRACK)) {
            whole(g, layout.w(), layout.h());
        } else if (beat < clock.hit(TitleClock.RECEDE)) {
            cracked(g, clock, layout);
        } else {
            squares(g, clock, layout);
        }
    }

    /** Full brand colour until the hit that recedes it; then only right of the seam sweeping across. */
    private static void background(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        int w = layout.w();
        int h = layout.h();
        long dt = clock.since(TitleClock.RECEDE);
        if (dt < 0) {
            // Wider than the screen: the shakes move everything a few pixels sideways.
            Ui.fill(g, -16, 0, w + 16, h, brand());
            return;
        }
        float p = Ui.remain(dt, 0.8);
        if (p >= 0.999F) {
            return;
        }
        float seam = -h * 0.4F + (w + h * 0.8F) * p;
        g.pose().pushMatrix();
        g.pose().translate(seam, h / 2.0F);
        g.pose().rotate(SEAM_TILT);
        Ui.fill(g, 0, -h * 2, w * 3, h * 2, brand());
        Ui.fill(g, -2, -h * 2, 0, h * 2, Ui.LIME);
        g.pose().popMatrix();
    }

    /** The loading screen's logo box: {centre x, centre y, half width, half height, height}. */
    private static int[] box(int w, int h) {
        int cx = (int) (w * 0.5);
        int cy = (int) (h * 0.5);
        double d = Math.min(w * 0.75, h) * 0.25;
        int halfH = (int) (d * 0.5);
        int halfW = (int) (d * 4.0 * 0.5);
        return new int[]{cx, cy, halfW, halfH, (int) d};
    }

    /** The logo as the loading screen draws it: the texture's two halves side by side. */
    private static void whole(GuiGraphicsExtractor g, int w, int h) {
        int[] b = box(w, h);
        int white = ARGB.white(1.0F);
        g.blit(RenderPipelines.MOJANG_LOGO, LoadingOverlay.MOJANG_STUDIOS_LOGO_LOCATION, b[0] - b[2], b[1] - b[3],
                -0.0625F, 0.0F, b[2], b[4], 120, 60, 120, 120, white);
        g.blit(RenderPipelines.MOJANG_LOGO, LoadingOverlay.MOJANG_STUDIOS_LOGO_LOCATION, b[0], b[1] - b[3],
                0.0625F, 60.0F, b[2], b[4], 120, 60, 120, 120, white);
    }

    /** Block {@code i} of the logo where the loading screen has it: {x, y, w, h}. */
    private static int[] origin(int[] b, int i) {
        int half = i / (COLS * ROWS);
        int c = i % COLS;
        int r = i / COLS % ROWS;
        int left = half == 0 ? b[0] - b[2] : b[0];
        int x0 = left + Math.round(c * b[2] / (float) COLS);
        int x1 = left + Math.round((c + 1) * b[2] / (float) COLS);
        int y0 = b[1] - b[3] + Math.round(r * b[4] / (float) ROWS);
        int y1 = b[1] - b[3] + Math.round((r + 1) * b[4] / (float) ROWS);
        return new int[]{x0, y0, x1 - x0, y1 - y0};
    }

    /** The logo cut into its blocks, each a pixel off its place, a pixel smaller: the cracks. */
    private static void cracked(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        int[] b = box(layout.w(), layout.h());
        int white = ARGB.white(1.0F);
        for (int i = 0; i < BLOCKS; i++) {
            int[] o = origin(b, i);
            int half = i / (COLS * ROWS);
            int c = i % COLS;
            int r = i / COLS % ROWS;
            int dx = Math.floorMod(i * 7, 3) - 1;
            int dy = Math.floorMod(i * 5 + 1, 3) - 1;
            float u = (half == 0 ? -0.0625F : 0.0625F) + c * TEXELS;
            float v = (half == 0 ? 0.0F : 60.0F) + r * TEXELS;
            g.blit(RenderPipelines.MOJANG_LOGO, LoadingOverlay.MOJANG_STUDIOS_LOGO_LOCATION, o[0] + dx, o[1] + dy, u, v,
                    Math.max(1, o[2] - 1), Math.max(1, o[3] - 1), TEXELS, TEXELS, 120, 120, white);
        }
    }

    /**
     * The blocks as paper squares: drifting apart after the recede (fast, then slowing), then gathered into the
     * letters, each starting a little later than the last and all arriving together on the landing hit.
     */
    private static void squares(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        double beat = clock.beat();
        double recede = clock.hit(TitleClock.RECEDE);
        double gather = clock.hit(TitleClock.GATHER);
        double land = clock.hit(TitleClock.LAND);
        int[] b = box(layout.w(), layout.h());
        boolean limeFrame = Ui.first(clock.since(TitleClock.RECEDE));
        float drift = Ui.reduce() ? 1.0F : (float) Math.min(1.0, (beat - recede) / Math.max(0.5, gather - recede));
        drift = 1.0F - (1.0F - drift) * (1.0F - drift);
        for (int i = 0; i < BLOCKS; i++) {
            int[] o = origin(b, i);
            float inset = Math.max(1.0F, o[2] * 0.18F);
            float size = o[2] - inset * 2;
            // Each block drifts its own way: up to a third of the logo's height, turning up to 20 degrees.
            double angle = i * 2.399;
            float reach = b[4] * (0.15F + 0.2F * Math.floorMod(i * 11, 7) / 6.0F);
            float sx = o[0] + inset + (float) Math.cos(angle) * reach * drift;
            float sy = o[1] + inset + (float) Math.sin(angle) * reach * drift;
            float turn = (float) Math.toRadians((Math.floorMod(i * 13, 9) - 4) * 5) * drift;
            float x = sx;
            float y = sy;
            float bw = size;
            float bh = size;
            if (beat >= gather) {
                double stagger = Math.floorMod(i * 7, 12) / 12.0 * Math.min(1.2, (land - gather) * 0.45);
                double start = gather + stagger;
                float t = (float) Math.clamp((beat - start) / Math.max(0.25, land - start), 0.0, 1.0);
                float e = t * t * t;
                float[] target = target(layout, i);
                x = lerp(sx, target[0], e);
                y = lerp(sy, target[1], e);
                bw = lerp(size, target[2], e);
                bh = lerp(size, target[3], e);
                turn *= 1.0F - e;
            }
            g.pose().pushMatrix();
            g.pose().translate(x + bw / 2, y + bh / 2);
            g.pose().rotate(turn);
            Ui.fill(g, Math.round(-bw / 2), Math.round(-bh / 2), Math.round(bw / 2), Math.round(bh / 2),
                    limeFrame ? Ui.LIME : Ui.PAPER);
            g.pose().popMatrix();
        }
    }

    /** Where block {@code i} lands among the letters: {x, y, w, h}; the blocks take the cells in a shuffled order. */
    private static float[] target(TitleLayout layout, int i) {
        int cell = Math.floorMod(i * 7, TARGET_COLS * TARGET_ROWS);
        int c = cell % TARGET_COLS;
        int r = cell / TARGET_COLS;
        float cw = IntroLogo.W / (float) TARGET_COLS * layout.k();
        float ch = (TARGET_BOTTOM - TARGET_TOP) / TARGET_ROWS * layout.k();
        float x = layout.logoX() + c * cw;
        float y = layout.logoY() + TARGET_TOP * layout.k() + r * ch;
        return new float[]{x + 1, y + 1, cw - 2, ch - 2};
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
