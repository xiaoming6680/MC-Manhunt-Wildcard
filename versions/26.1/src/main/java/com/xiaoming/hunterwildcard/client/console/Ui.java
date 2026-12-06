package com.xiaoming.hunterwildcard.client.console;

import com.mojang.blaze3d.platform.NativeImage;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * Shared look of the 2.0 console and HUD: the colour budget, the three motion shapes and the drawing primitives
 * (cut-corner plates, slanted slabs, hazard stripes, chevrons, pixel bitmaps). Everything is drawn with plain fills
 * and the vanilla font, so it stays pixel-crisp at every GUI scale.
 *
 * <p>Ported from the PlayerSwap mod's console toolkit (MIT licence, same author group) and extended with the team
 * colours and helpers of the Manhunt Wildcard prototype ({@code ui-prototype/index.html}).</p>
 *
 * <p>Colour jobs: {@link #LIME} is "you / now / you can act", {@link #MAG} is "threat / outside event", {@link #HUNT}
 * and {@link #RUN} are the two teams. Motion shapes (time based, one "frame" = 1/60 s): one-frame snap, 2–3 step
 * jumps, and fast-then-slow slides where the remaining distance shrinks by a constant factor every frame. One-frame
 * flashes are local, never full screen, and follow the flash preference and the vanilla "Hide Lightning Flashes"
 * option; the reduced-motion preference puts everything at its end state.</p>
 *
 * <p>{@link #fade} multiplies the alpha of everything drawn through these helpers (disabled rows, ghosted
 * members); callers set it and restore it to 1 themselves.</p>
 */
public final class Ui {
    public static final int INK = 0xFF0A0A10;
    public static final int PANEL = 0xFF15151C;
    public static final int PANEL2 = 0xFF1D1D26;
    public static final int HOVER = 0xFF262631;
    public static final int PAPER = 0xFFEDEBE4;
    public static final int MUTED = 0xFF8C8A94;
    public static final int DIM = 0xFF4E4C57;
    public static final int LIME = 0xFFD4FF2A;
    public static final int MAG = 0xFFFF2E7A;
    public static final int HUNT = 0xFFFF4057;
    public static final int RUN = 0xFF3BB8FF;
    public static final int HEART = 0xFFE0242A;

    public static final float FRAME_MS = 1000.0F / 60.0F;
    /** Longest frame the one-frame markers stretch to; below 10 fps they may be missed again. */
    private static final double MAX_FRAME_MS = 100.0;
    public static final float[] POP = {1.4F, 1.18F, 1.06F, 1.0F};
    public static final float[] POP_BIG = {1.9F, 1.45F, 1.18F, 1.06F, 1.0F};
    public static final float[] SHAKE = {3, -3, 2, -2, 1, 0};

    public static float fade = 1.0F;
    /** Punctuation that may not begin a wrapped line. */
    private static final String NO_LINE_START = "。，、；：！？）」』》〉】”’…,.;:!?)";
    /** Brackets and quotes that open: they stay with the text they open, so they may not end a wrapped line. */
    private static final String NO_LINE_END = "（「『《〈【“‘(";

    private Ui() {
    }

    public static long now() {
        return Util.getMillis();
    }

    /** Reduced-motion preference: every animation shows its end state. */
    public static boolean reduce() {
        return DisplayPreferences.get.reducedMotion;
    }

    /** One-frame flashes allowed: the flash preference and the vanilla accessibility option. */
    public static boolean flashes() {
        if (reduce() || !DisplayPreferences.get.killFlash) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.options == null || !minecraft.options.hideLightningFlash().get();
    }

    public static int alpha(int color, float a) {
        int base = (color >>> 24) & 0xFF;
        int value = Math.round(Math.max(0.0F, Math.min(1.0F, a)) * base);
        return (value << 24) | (color & 0xFFFFFF);
    }

    private static int faded(int color) {
        return fade >= 1.0F ? color : alpha(color, fade);
    }

    // ---------------------------------------------------------------- motion

    /** Fast-then-slow: fraction of the way travelled after {@code dt} ms, remaining distance times {@code k} per frame. */
    public static float remain(long dt, double k) {
        if (dt < 0) {
            return 0.0F;
        }
        if (reduce()) {
            return 1.0F;
        }
        return (float) (1.0 - Math.pow(k, dt / FRAME_MS));
    }

    public static float remain(long dt) {
        return remain(dt, 0.62);
    }

    /** Stepped motion: the value for the current step, {@code each} frames per step, no in-between values. */
    public static float steps(long dt, int each, float... values) {
        if (dt < 0) {
            return values[0];
        }
        if (reduce()) {
            return values[values.length - 1];
        }
        int index = (int) (dt / (each * FRAME_MS));
        return values[Math.min(values.length - 1, index)];
    }

    /**
     * Length of one frame for the one-frame effects: 1/60 s, or the time the last frame really took when the game runs
     * slower. With a fixed 16.7 ms window, at 30 fps about half of the inverted frames, afterimages, flash bands, pops
     * and shakes were never drawn at all; now each is drawn on at least one real frame.
     */
    static double frameMs() {
        Minecraft minecraft = Minecraft.getInstance();
        double real = minecraft == null ? 0.0 : minecraft.getDeltaTracker().getRealtimeDeltaTicks() * 50.0;
        return Math.clamp(real, FRAME_MS, MAX_FRAME_MS);
    }

    /** One value per real frame (at least 1/60 s each): the frame sequences that must show every value. */
    private static float perFrame(long dt, float[] values) {
        int index = (int) (dt / frameMs());
        return values[Math.min(values.length - 1, Math.max(0, index))];
    }

    /** Pop scale of an element hit {@code dt} ms ago: appears at its largest and drops back in steps. */
    public static float pop(long dt, float[] sequence) {
        return dt < 0 || reduce() ? 1.0F : perFrame(dt, sequence);
    }

    /** Horizontal shake offset {@code dt} ms after a shake started; 0 outside it. */
    public static int shake(long dt) {
        if (dt < 0 || reduce() || dt > SHAKE.length * frameMs()) {
            return 0;
        }
        return Math.round(perFrame(dt, SHAKE));
    }

    /** True during the first {@code frames} frames after an event (a one-frame marker). */
    public static boolean first(long dt, int frames) {
        return flashes() && dt >= 0 && dt < frames * frameMs();
    }

    public static boolean first(long dt) {
        return first(dt, 1);
    }

    public static String mmss(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    // ---------------------------------------------------------------- shapes

    /** Fills the rectangle between the two corners, in either order (as the prototype's fill does). */
    public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        int left = Math.min(x1, x2);
        int right = Math.max(x1, x2);
        int top = Math.min(y1, y2);
        int bottom = Math.max(y1, y2);
        if (right > left && bottom > top) {
            g.fill(left, top, right, bottom, faded(color));
        }
    }

    /** Plate with a stepped 45° cut at the top-right and bottom-left corners. */
    public static void plate(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int cut) {
        if (w <= 0 || h <= 0) {
            return;
        }
        cut = Math.max(0, Math.min(cut, h / 2));
        for (int i = 0; i < cut; i++) {
            fill(g, x, y + i, x + w - (cut - i), y + i + 1, color);
            fill(g, x + (cut - i), y + h - 1 - i, x + w, y + h - i, color);
        }
        fill(g, x, y + cut, x + w, y + h - cut, color);
    }

    /** Plate cut at the top-left and bottom-right corners instead (for cards that hang from the right edge). */
    public static void plateMirrored(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int cut) {
        if (w <= 0 || h <= 0) {
            return;
        }
        cut = Math.max(0, Math.min(cut, h / 2));
        for (int i = 0; i < cut; i++) {
            fill(g, x + (cut - i), y + i, x + w, y + i + 1, color);
            fill(g, x, y + h - 1 - i, x + w - (cut - i), y + h - i, color);
        }
        fill(g, x, y + cut, x + w, y + h - cut, color);
    }

    public static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        fill(g, x, y, x + w, y + 1, color);
        fill(g, x, y + h - 1, x + w, y + h, color);
        fill(g, x, y + 1, x + 1, y + h - 1, color);
        fill(g, x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Parallelogram leaning right: one pixel of slant every two rows. */
    public static void slab(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        for (int r = 0; r < h; r++) {
            int o = (h - 1 - r) / 2;
            fill(g, x + o, y + r, x + w + o, y + r + 1, color);
        }
    }

    // Text in a slab is placed against its slanted edges where the text sits, not against x: the top rows of a slab
    // stand up to h/2 pixels right of x, so text laid out from x alone looks pushed to the left. Widths count the
    // visible glyphs only (an advance width ends with one spacing pixel, k pixels when drawn k times larger).

    /** How far right of x the slab of height {@code h} stands at the middle of text {@code k} times larger with its top at {@code ty}. */
    private static float slabSlant(int y, int h, int ty, int k) {
        float row = ty - y + 4 * k - 0.5F;
        return Math.max(0.0F, Math.min(h - 1, h - 1 - row)) / 2.0F;
    }

    private static int visibleWidth(Font font, String text, int k) {
        return Math.max(0, font.width(text) - 1) * k;
    }

    /** Left x of {@code text} centred in the slab (x, y, w, h), drawn {@code k} times larger with its top at {@code ty}. */
    public static int slabCenterX(Font font, String text, int x, int y, int w, int h, int ty, int k) {
        return Math.round(x + slabSlant(y, h, ty, k) + w / 2.0F - visibleWidth(font, text, k) / 2.0F);
    }

    /** Left x of text starting {@code pad} pixels inside the slab's slanted left edge. */
    public static int slabLeftX(int x, int y, int h, int ty, int k, int pad) {
        return Math.round(x + slabSlant(y, h, ty, k) + pad);
    }

    /** Left x of {@code text} ending {@code pad} pixels inside the slab's slanted right edge. */
    public static int slabRightX(Font font, String text, int x, int y, int w, int h, int ty, int k, int pad) {
        return Math.round(x + w + slabSlant(y, h, ty, k) - pad - visibleWidth(font, text, k));
    }

    public static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            fill(g, cx - half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }

    /** Two-pixel-thick chevron, {@code dir} &gt; 0 points right. */
    public static void chevron(GuiGraphicsExtractor g, int x, int y, int dir, int color, int h) {
        int mid = h / 2;
        for (int i = 0; i < h; i++) {
            int d = Math.min(i, h - 1 - i);
            int o = dir > 0 ? d : mid - d;
            fill(g, x + o, y + i, x + o + 2, y + i + 1, color);
        }
    }

    /** Small downward triangle (dropdown arrow), 5 pixels wide. */
    public static void caret(GuiGraphicsExtractor g, int x, int y, int color) {
        fill(g, x, y, x + 5, y + 1, color);
        fill(g, x + 1, y + 1, x + 4, y + 2, color);
        fill(g, x + 2, y + 2, x + 3, y + 3, color);
    }

    /**
     * Pixel bitmap: one string per row, one character per pixel, '.' transparent; {@code palette} maps the other
     * characters to colours ({@link Icons#PALETTE} for item icons).
     */
    public static void bitmap(GuiGraphicsExtractor g, String[] rows, int x, int y, int[] palette, int u) {
        for (int ry = 0; ry < rows.length; ry++) {
            String row = rows[ry];
            int run = -1;
            int runColor = 0;
            for (int i = 0; i <= row.length(); i++) {
                int color = 0;
                if (i < row.length()) {
                    char c = row.charAt(i);
                    color = c < palette.length ? palette[c] : 0;
                }
                if (color != runColor || i == row.length()) {
                    if (run >= 0 && runColor != 0) {
                        fill(g, x + run * u, y + ry * u, x + i * u, y + (ry + 1) * u, runColor);
                    }
                    run = color != 0 ? i : -1;
                    runColor = color;
                }
            }
        }
    }

    /** Diagonal hazard stripes, 4 on / 4 off; {@code phase} moves them. One tiled texture quad. */
    public static void stripes(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int phase) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, Patterns.stripes(), x, y, -Math.floorMod(phase, 8), 0.0F, w, h,
                Patterns.STRIPE_PERIOD, Patterns.STRIPE_PERIOD, faded(color));
    }

    /** One-pixel lines every third row over the area, as one tiled texture quad. */
    public static void scanlines(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, Patterns.scanlines(), x, y, 0.0F, 0.0F, w, h,
                Patterns.SCAN_W, Patterns.SCAN_H, faded(color));
    }

    /** A whole texture drawn at w x h units, its colours multiplied by {@code color}, faded with the console. */
    public static void image(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, w, h, w, h, faded(color));
    }

    // ---------------------------------------------------------------- text

    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, boolean shadow) {
        g.text(font, s, x, y, faded(color), shadow);
    }

    public static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color, boolean shadow) {
        text(g, font, s, cx - font.width(s) / 2, y, color, shadow);
    }

    public static void textRight(GuiGraphicsExtractor g, Font font, String s, int right, int y, int color, boolean shadow) {
        text(g, font, s, right - font.width(s), y, color, shadow);
    }

    /** Text scaled by {@code k} with its top-left corner at (x, y). */
    public static void big(GuiGraphicsExtractor g, Font font, String s, float x, float y, float k, int color, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        text(g, font, s, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    /** Letter-spaced text (a word turned into a line); returns the x after the last glyph. */
    public static int spaced(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, int gap) {
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            text(g, font, ch, cx, y, color, false);
            cx += font.width(ch) + gap;
        }
        return cx;
    }

    public static int spacedWidth(Font font, String s, int gap) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += font.width(String.valueOf(s.charAt(i))) + gap;
        }
        return Math.max(0, w - gap);
    }

    private static final String ELLIPSIS = "…";
    /** The texts {@link #fit} has cut since a test began recording them, or null while nothing records (in play). */
    private static Set<String> cuts;

    /** Begins recording every text {@link #fit} cuts, for a test that checks a screen shows its labels whole. */
    public static void recordCuts() {
        cuts = new LinkedHashSet<>();
    }

    /** Ends the recording begun by {@link #recordCuts} and returns the texts cut since, in the order first cut. */
    public static Set<String> recordedCuts() {
        Set<String> recorded = cuts == null ? Set.of() : cuts;
        cuts = null;
        return recorded;
    }

    /** {@code s} cut to at most {@code max} pixels, ending in an ellipsis when cut. */
    public static String fit(Font font, String s, int max) {
        if (font.width(s) <= max) {
            return s;
        }
        if (cuts != null) {
            cuts.add(s);
        }
        int room = max - font.width(ELLIPSIS);
        return room <= 0 ? "" : font.plainSubstrByWidth(s, room) + ELLIPSIS;
    }

    /** The first of {@code options} that fits {@code max} pixels whole; the last one cut to fit otherwise. */
    public static String firstFit(Font font, int max, String... options) {
        for (String option : options) {
            if (font.width(option) <= max) {
                return option;
            }
        }
        return fit(font, options[options.length - 1], max);
    }

    /** Largest whole scale from {@code preferred} down to 1 at which {@code s} is at most {@code max} pixels wide. */
    public static int scaleToFit(Font font, String s, int preferred, int max) {
        int k = preferred;
        while (k > 1 && font.width(s) * k > max) {
            k--;
        }
        return k;
    }

    /**
     * Greedy line wrap. A line breaks at a space or next to a Chinese character or mark, never inside a run of letters
     * or digits and never before a closing mark: English breaks at the last space that fits, and Chinese fills its
     * line even when a space stands before a number, as in 「10 秒」. The last of {@code maxLines} lines ends in an
     * ellipsis when cut.
     */
    public static List<String> wrap(Font font, String s, int max, int maxLines) {
        List<String> lines = new ArrayList<>();
        String rest = s;
        while (!rest.isEmpty() && lines.size() < maxLines) {
            String line = font.plainSubstrByWidth(rest, max);
            if (line.isEmpty()) {
                break;
            }
            if (line.length() < rest.length()) {
                int at = line.length();
                while (at > 0 && !breakable(rest, at)) {
                    at--;
                }
                // With no place to break (one long word), the line is cut where it is full.
                if (at > 0) {
                    line = line.substring(0, at);
                }
            }
            String after = rest.substring(line.length());
            rest = after.stripLeading();
            if (!rest.isEmpty() && lines.size() == maxLines - 1) {
                // Keep the space the break was at, or the last two words run together before the ellipsis.
                line = fit(font, line + after, max);
                rest = "";
            }
            lines.add(line.stripTrailing());
        }
        return lines;
    }

    /**
     * Whether a line may break before {@code s.charAt(i)}: at a space or next to a Chinese character, not before a
     * closing mark and not after an opening one.
     */
    private static boolean breakable(String s, int i) {
        char next = s.charAt(i);
        char last = s.charAt(i - 1);
        return NO_LINE_START.indexOf(next) < 0 && NO_LINE_END.indexOf(last) < 0 && (next == ' ' || wide(next) || wide(last));
    }

    /** Chinese and Japanese characters, their marks and full-width forms, between any two of which a line may break. */
    private static boolean wide(char ch) {
        return Character.isIdeographic(ch) || ch >= 0x3000 && ch <= 0x30FF || ch >= 0xFF00 && ch <= 0xFFEF;
    }

    public static void textFit(GuiGraphicsExtractor g, Font font, String s, int x, int y, int max, int color, boolean shadow) {
        text(g, font, fit(font, s, max), x, y, color, shadow);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- faces

    private static final String[] FACE = {"hhhhhhhh", "hhhhhhhh", "hyyyyyyh", "ywkyykwy", "yyyyyyyy", "yyymmyyy", "yymyymyy", "yyyyyyyy"};
    private static final int[] SKIN = {0xFFE0AE66, 0xFFC58A5A, 0xFFF0C890, 0xFF8D5A3A};
    private static final int[] HAIR = {0xFF4A3424, 0xFF1E1A18, 0xFFC99A3A, 0xFF7A3A22, 0xFF3A3A44};

    /**
     * A player's face, eight units of {@code u} pixels square: the face and hat of the player's skin when the name is
     * on this server's player list. Otherwise (no connection, a name no player has, such as the anonymous placeholder
     * while "Who are you?" hides identities) an 8×8 pixel face whose hair and skin colours come from the name, so the
     * same name keeps the same face.
     */
    public static void face(GuiGraphicsExtractor g, String name, int x, int y, int u) {
        PlayerInfo info = playerInfo(name);
        if (info != null) {
            PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, 8 * u);
            return;
        }
        int h = 7;
        for (int i = 0; i < name.length(); i++) {
            h = h * 31 + name.charAt(i);
        }
        int[] palette = new int[128];
        palette['h'] = HAIR[Integer.remainderUnsigned(h, 5)];
        palette['y'] = SKIN[Integer.remainderUnsigned(h >>> 3, 4)];
        palette['w'] = 0xFFEDEDED;
        palette['k'] = 0xFF3A5FD0;
        palette['m'] = 0xFF6A3A2A;
        bitmap(g, FACE, x, y, palette, u);
    }

    /** Whether {@link #face} draws this name's skin rather than the face made from the name; for the tests. */
    public static boolean skinFace(String name) {
        return playerInfo(name) != null;
    }

    /** The player-list entry of the player with this exact name, or null. */
    private static PlayerInfo playerInfo(String name) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null || name == null || name.isEmpty() ? null : connection.getPlayerInfo(name);
    }

    // ---------------------------------------------------------------- tiled patterns

    /**
     * Small repeating textures for patterns that would otherwise take hundreds of one-pixel fills (the GUI renderer's
     * cost grows with the square of the element count). White where the pattern is on, tinted by the blit colour;
     * {@link DynamicTexture} samples with REPEAT and NEAREST, so every texel stays one crisp GUI pixel.
     */
    static final class Patterns {
        static final int STRIPE_PERIOD = 8;
        static final int SCAN_W = 8;
        static final int SCAN_H = 3;
        private static final Identifier STRIPES = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "dynamic/stripes");
        private static final Identifier SCANLINES = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "dynamic/scanlines");
        private static boolean registered;

        private Patterns() {
        }

        static Identifier stripes() {
            register();
            return STRIPES;
        }

        static Identifier scanlines() {
            register();
            return SCANLINES;
        }

        private static void register() {
            if (registered) {
                return;
            }
            var textures = Minecraft.getInstance().getTextureManager();
            NativeImage stripes = new NativeImage(STRIPE_PERIOD, STRIPE_PERIOD, true);
            for (int r = 0; r < STRIPE_PERIOD; r++) {
                for (int c = 0; c < STRIPE_PERIOD; c++) {
                    if (Math.floorMod(c - r, STRIPE_PERIOD) < STRIPE_PERIOD / 2) {
                        stripes.setPixel(c, r, 0xFFFFFFFF);
                    }
                }
            }
            textures.register(STRIPES, new DynamicTexture(() -> "hunterwildcard stripes", stripes));
            NativeImage scan = new NativeImage(SCAN_W, SCAN_H, true);
            for (int c = 0; c < SCAN_W; c++) {
                scan.setPixel(c, 0, 0xFFFFFFFF);
            }
            textures.register(SCANLINES, new DynamicTexture(() -> "hunterwildcard scanlines", scan));
            registered = true;
        }
    }
}
