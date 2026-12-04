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
 * <li>{@link TitleClock#CRACK}: the logo cracks into blocks, each nudged off its place by a pixel, and the screen shakes;
 * on each of the next two beats the cracks open wider, the blocks tilt and the screen shakes again.</li>
 * <li>{@link TitleClock#RECEDE}: the brand colour recedes behind a slanted lime seam to the ink of the title; the blocks
 * turn into stone blocks of the letters (lime for a frame), paper on top with the blue or red side of the letter they
 * will become, burst apart, slowing down, and hang there.</li>
 * <li>{@link TitleClock#GATHER}: the blocks are pulled, faster and faster and trailing speed lines, into the place of
 * the MANHUNT letters, which land on {@link TitleClock#LAND} and take their place.</li>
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
    /** The sides of the letters' stone: blue under MAN, red under HUNT (as in the title texture). */
    private static final int SIDE_BLUE = 0xFF1C5A80;
    private static final int SIDE_RED = 0xFF8E2232;
    /** Target columns under MAN; the rest are under HUNT. */
    private static final int BLUE_COLS = 5;
    /** How much of the gather a speed line trails behind its block. */
    private static final double TRAIL = 0.14;

    private TitleRelay() {
    }

    /** The loading screen's background colour, dark when the accessibility option asks for it. */
    static int brand() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options != null && mc.options.darkMojangStudiosBackground().get() ? LOGO_BACKGROUND_DARK : LOGO_BACKGROUND;
    }

    /** The screen shake of the crack and of its two widenings. */
    static int shake(TitleClock clock) {
        double crack = clock.hit(TitleClock.CRACK);
        int shake = Ui.shake(clock.since(TitleClock.CRACK));
        for (int stage = 1; stage <= 2; stage++) {
            if (crack + stage < clock.hit(TitleClock.RECEDE)) {
                shake += Ui.shake(clock.sinceBeat(crack + stage));
            }
        }
        return shake;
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

    /**
     * The logo cut into its blocks, a pixel smaller each: the cracks. They open a stage wider on each of the two beats
     * after the crack, the blocks a pixel further off their place per stage and tilted from the second stage on.
     */
    private static void cracked(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        int[] b = box(layout.w(), layout.h());
        int white = ARGB.white(1.0F);
        int stage = 1 + (int) Math.clamp(Math.floor(clock.beat() - clock.hit(TitleClock.CRACK)), 0.0, 2.0);
        for (int i = 0; i < BLOCKS; i++) {
            int[] o = origin(b, i);
            int half = i / (COLS * ROWS);
            int c = i % COLS;
            int r = i / COLS % ROWS;
            int dx = (Math.floorMod(i * 7, 3) - 1) * stage;
            int dy = (Math.floorMod(i * 5 + 1, 3) - 1) * stage;
            float turn = (float) Math.toRadians((Math.floorMod(i * 13, 9) - 4) * 1.5 * (stage - 1));
            float u = (half == 0 ? -0.0625F : 0.0625F) + c * TEXELS;
            float v = (half == 0 ? 0.0F : 60.0F) + r * TEXELS;
            int bw = Math.max(1, o[2] - 1);
            int bh = Math.max(1, o[3] - 1);
            g.pose().pushMatrix();
            g.pose().translate(o[0] + dx + bw / 2.0F, o[1] + dy + bh / 2.0F);
            g.pose().rotate(turn);
            g.blit(RenderPipelines.MOJANG_LOGO, LoadingOverlay.MOJANG_STUDIOS_LOGO_LOCATION, -bw / 2, -bh / 2, u, v,
                    bw, bh, TEXELS, TEXELS, 120, 120, white);
            g.pose().popMatrix();
        }
    }

    /**
     * The blocks as stone blocks of the letters: bursting apart after the recede (fast, then slowing) and hanging there,
     * then pulled into the letters, each starting a little later than the last, faster and faster, trailing a speed line,
     * all arriving together on the landing hit.
     */
    private static void squares(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout) {
        double beat = clock.beat();
        double recede = clock.hit(TitleClock.RECEDE);
        double gather = clock.hit(TitleClock.GATHER);
        double land = clock.hit(TitleClock.LAND);
        int[] b = box(layout.w(), layout.h());
        boolean limeFrame = Ui.first(clock.since(TitleClock.RECEDE));
        float drift = Ui.reduce() ? 1.0F : (float) Math.min(1.0, (beat - recede) / Math.max(0.5, gather - recede));
        drift = 1.0F - (1.0F - drift) * (1.0F - drift) * (1.0F - drift);
        // While they hang, the blocks bob a little, so the scene is not frozen.
        double bob = Ui.reduce() ? 0.0 : Ui.now() / 260.0;
        for (int i = 0; i < BLOCKS; i++) {
            int[] o = origin(b, i);
            float inset = Math.max(1.0F, o[2] * 0.18F);
            float size = o[2] - inset * 2;
            // Each block bursts its own way: up to two thirds of the logo's height, turning up to 30 degrees.
            double angle = i * 2.399;
            float reach = b[4] * (0.3F + 0.4F * Math.floorMod(i * 11, 7) / 6.0F);
            float sx = o[0] + inset + (float) Math.cos(angle) * reach * drift;
            float sy = o[1] + inset + (float) Math.sin(angle) * reach * drift + (float) Math.sin(bob + i) * 1.5F * drift;
            float turn = (float) Math.toRadians((Math.floorMod(i * 13, 9) - 4) * 7.5) * drift;
            float[] target = target(layout, i);
            float x = sx;
            float y = sy;
            float bw = size;
            float bh = size;
            float px = x;
            float py = y;
            if (beat >= gather) {
                double stagger = Math.floorMod(i * 7, 12) / 12.0 * Math.min(1.2, (land - gather) * 0.45);
                double start = gather + stagger;
                double span = Math.max(0.25, land - start);
                float t = (float) Math.clamp((beat - start) / span, 0.0, 1.0);
                float tp = (float) Math.clamp((beat - start) / span - TRAIL, 0.0, 1.0);
                float e = t * t * t;
                float ep = tp * tp * tp;
                x = lerp(sx, target[0], e);
                y = lerp(sy, target[1], e);
                bw = lerp(size, target[2], e);
                bh = lerp(size, target[3], e);
                px = lerp(sx, target[0], ep);
                py = lerp(sy, target[1], ep);
                turn *= 1.0F - e;
            }
            float cx = x + bw / 2;
            float cy = y + bh / 2;
            float len = (float) Math.hypot(cx - (px + bw / 2), cy - (py + bh / 2));
            if (len > 3.0F) {
                // The speed line: from the block back to where it was a moment ago, one pixel thick, fading out.
                int l = Math.round(len);
                g.pose().pushMatrix();
                g.pose().translate(cx, cy);
                g.pose().rotate((float) Math.atan2(py + bh / 2 - cy, px + bw / 2 - cx));
                Ui.fill(g, 0, 0, l / 3, 1, Ui.alpha(Ui.PAPER, 0.55F));
                Ui.fill(g, l / 3, 0, l * 2 / 3, 1, Ui.alpha(Ui.PAPER, 0.3F));
                Ui.fill(g, l * 2 / 3, 0, l, 1, Ui.alpha(Ui.PAPER, 0.12F));
                g.pose().popMatrix();
            }
            int side = Math.max(1, Math.round(bh * 0.22F));
            int sideColor = targetColumn(i) < BLUE_COLS ? SIDE_BLUE : SIDE_RED;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate(turn);
            int l = Math.round(-bw / 2);
            int t = Math.round(-bh / 2);
            int r = Math.round(bw / 2);
            int btm = Math.round(bh / 2);
            if (limeFrame) {
                Ui.fill(g, l, t, r, btm + side, Ui.LIME);
            } else {
                Ui.fill(g, l, btm - side, r, btm + side, sideColor);
                Ui.fill(g, l, t, r, btm - side, Ui.PAPER);
            }
            g.pose().popMatrix();
        }
    }

    /** The column of the letters' grid that block {@code i} lands in. */
    private static int targetColumn(int i) {
        return Math.floorMod(i * 7, TARGET_COLS * TARGET_ROWS) % TARGET_COLS;
    }

    /** Where block {@code i} lands among the letters: {x, y, w, h}; the blocks take the cells in a shuffled order. */
    private static float[] target(TitleLayout layout, int i) {
        int cell = Math.floorMod(i * 7, TARGET_COLS * TARGET_ROWS);
        int c = targetColumn(i);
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
