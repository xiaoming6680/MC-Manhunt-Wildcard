package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The cold open, about four seconds on an ink screen, in the order the game itself unfolds:
 *
 * <ol>
 * <li>A lime line grows from the centre in four one-frame steps (the skeleton).</li>
 * <li>The two sides slam in from the edges, red from the left and blue from the right, meeting on a slanted seam; the
 * seam flashes paper for one frame and everything shakes. "Hunters" stands cut out in the upper left, "Runners" in
 * the lower right, following the seam's diagonal, until the logo lands.</li>
 * <li>A red dot chases a blue dot along a track near the bottom: the chase, kept under everything that follows as the
 * thread that ties the open together.</li>
 * <li>The sides dim in steps while the wildcard countdown counts 3, 2, 1, drawn as the HUD draws it.</li>
 * <li>A card drops into the centre, its magenta outline and a lime band on the first frames, and flips from its striped
 * back (the HUD reveal's) to the mod's title card, the lime WILDCARD card of the logo ({@link IntroLogo}). On the flip
 * the two sides swap colours for two frames and shards fly off the card: the rules just changed.</li>
 * <li>The MANHUNT letters of the logo land behind the card at their largest and drop back in one-frame steps, a
 * lime copy beside them for three frames, and the screen shakes: the open ends on the finished logo, the team names
 * cut on the same frame. The line under it rises in steps and the buttons come last.</li>
 * </ol>
 *
 * <p>A click, Enter or Space ends the animation at once; the next one starts the tutorial. With reduced motion the
 * end state shows from the start and nothing is played. One-frame flashes follow the flash preference (local only,
 * never the whole screen for longer than a frame).</p>
 */
final class ColdOpen {
    private static final long LINE = 120;
    private static final long SLAM = 520;
    private static final long CHASE = 900;
    private static final long COUNT = 1500;
    private static final long DIGIT_MS = 260;
    private static final long CARD = 2300;
    private static final long FLIP = CARD + Math.round(8 * Ui.FRAME_MS);
    private static final long FLIP_DONE = FLIP + Math.round(7 * Ui.FRAME_MS);
    private static final long TITLE = 2950;
    private static final long BUTTONS = 3500;
    private static final long END = 3800;
    private static final float TILT = 0.2F;
    /** The letters' scale on landing, one value a frame (largest first, no overshoot). */
    private static final float[] LAND = {1.42F, 1.16F, 1.05F, 1.0F};

    private boolean skipped;
    private long skippedAt;
    /** Cues already played, one bit each. */
    private int cued;

    void skip() {
        if (!skipped) {
            skipped = true;
            skippedAt = Ui.now();
        }
    }

    boolean settled(IntroScreen s) {
        return time(s) >= END;
    }

    /** First input ends the animation; once it has ended, input starts the tutorial. */
    void skipOrStart(IntroScreen s) {
        if (settled(s)) {
            s.goTo(0);
        } else {
            skip();
        }
    }

    private long time(IntroScreen s) {
        long real = Ui.now() - s.openedAt();
        if (Ui.reduce()) {
            return END + real;
        }
        return skipped ? END + (Ui.now() - skippedAt) : real;
    }

    /** Plays a cue once when the animation passes {@code at}; never after a skip. */
    private void cue(long t, long at, int bit, String sound, float pitch, float volume) {
        if (t >= at && (cued & 1 << bit) == 0) {
            cued |= 1 << bit;
            if (!skipped && !Ui.reduce() && t - at < 200) {
                Sfx.play(sound, pitch, volume);
            }
        }
    }

    void render(IntroScreen s, GuiGraphicsExtractor g, int w, int h) {
        long t = time(s);
        cue(t, LINE, 0, Sfx.BLIP, 1.0F, 0.4F);
        cue(t, SLAM, 1, Sfx.VS, 1.0F, 0.6F);
        for (int i = 0; i < 3; i++) {
            cue(t, COUNT + i * DIGIT_MS, 2 + i, i == 2 ? Sfx.TICK_LAST : Sfx.TICK, 1.0F, 0.55F);
        }
        cue(t, CARD, 5, Sfx.REVEAL, 1.0F, 0.7F);
        cue(t, FLIP_DONE, 6, Sfx.SWAP, 1.0F, 0.45F);
        cue(t, TITLE, 7, Sfx.CONFIRM, 0.75F, 0.4F);
        if (t >= FLIP_DONE && (cued & 1 << 8) == 0) {
            cued |= 1 << 8;
            if (!skipped && !Ui.reduce() && t - FLIP_DONE < 200) {
                burst(s, w, h);
            }
        }
        int shake = Ui.shake(t - SLAM - Math.round(6 * Ui.FRAME_MS)) + Ui.shake(t - FLIP_DONE) + Ui.shake(t - TITLE);
        g.pose().pushMatrix();
        g.pose().translate(shake, 0);
        if (t < SLAM) {
            line(g, w, h, t);
        } else {
            sides(s, g, w, h, t);
        }
        if (t >= CHASE) {
            chase(g, w, h, t);
        }
        if (t >= COUNT && t < CARD) {
            countdown(s, g, w, h, t);
        }
        if (t >= TITLE) {
            letters(g, w, h, t);
        }
        if (t >= CARD) {
            card(s, g, w, h, t);
        }
        if (t >= TITLE) {
            tagline(s, g, w, h, t);
        }
        g.pose().popMatrix();
        if (t >= BUTTONS) {
            buttons(s, g, w, h, t);
        } else {
            skipHint(s, g, w, h);
        }
    }

    /**
     * The skip line, light grey on a small ink plate: under it the halves are bright, then dimmed, red and blue, on
     * which bare grey text could not be read. The plate is no wider than the line, so it does not compete with the
     * logo.
     */
    private static void skipHint(IntroScreen s, GuiGraphicsExtractor g, int w, int h) {
        Font font = s.font();
        String hint = Ui.fit(font, IntroScreen.tr("intro.open.skip_anim"), w - 32);
        int tw = font.width(hint);
        int x = (w - tw) / 2;
        Ui.plate(g, x - 6, h - 17, tw + 12, 13, Ui.alpha(Ui.INK, 0.85F), 2);
        Ui.text(g, font, hint, x, h - 14, Ui.MUTED, false);
    }

    // ---------------------------------------------------------------- where the logo lands

    /** GUI pixels per logo unit: the logo takes most of the width, in quarter steps so its unit grid stays even. */
    private static float logoK(int w) {
        return Math.clamp(Math.round((w - 48) / (float) IntroLogo.W * 4) / 4.0F, 0.75F, 1.5F);
    }

    private static float logoX(int w) {
        return Math.round(w / 2.0F - IntroLogo.W * logoK(w) / 2);
    }

    private static float logoY(int w, int h) {
        return Math.round(h * 0.40F - IntroLogo.H * logoK(w) / 2);
    }

    /** The lime face of the logo's card in GUI pixels: {x, y, width, height}. */
    private static int[] cardRect(int w, int h) {
        float k = logoK(w);
        return new int[]{Math.round(logoX(w) + IntroLogo.CARD_X * k), Math.round(logoY(w, h) + IntroLogo.CARD_Y * k),
                Math.round(IntroLogo.CARD_W * k), Math.round(IntroLogo.CARD_FACE_H * k)};
    }

    /** The first beat: one lime line growing from the centre. */
    private static void line(GuiGraphicsExtractor g, int w, int h, long t) {
        if (t < LINE) {
            return;
        }
        float frac = Ui.steps(t - LINE, 1, 0.06F, 0.25F, 0.6F, 1.0F);
        int half = Math.round(w / 2.0F * frac);
        Ui.fill(g, w / 2 - half, h / 2, w / 2 + half, h / 2 + 1, Ui.LIME);
        Ui.fill(g, w / 2 - 1, h / 2 - 3, w / 2 + 1, h / 2 + 4, Ui.PAPER);
    }

    /** How bright the sides are: full after the slam, dimmed in steps for the countdown and again for the title. */
    private static float sideLight(long t) {
        if (t < COUNT) {
            return 1.0F;
        }
        if (t < TITLE) {
            return Ui.steps(t - COUNT, 3, 0.8F, 0.62F, 0.5F);
        }
        return Ui.steps(t - TITLE, 3, 0.42F, 0.34F);
    }

    /**
     * Red and blue halves sliding in from the edges and meeting on a slanted seam, the team names cut out of them
     * until the logo lands. The red half covers part of the blue one, so it sits on ink: dimmed, it must not let the
     * blue show through.
     */
    private static void sides(IntroScreen s, GuiGraphicsExtractor g, int w, int h, long t) {
        Font font = s.font();
        long dt = t - SLAM;
        float p = Ui.remain(dt, 0.6);
        float light = sideLight(t);
        boolean swap = Ui.first(t - FLIP_DONE, 2);
        int red = Ui.alpha(swap ? Ui.RUN : Ui.HUNT, light);
        int blue = Ui.alpha(swap ? Ui.HUNT : Ui.RUN, light);
        int cx = w / 2;
        int cy = h / 2;
        int redOff = -Math.round(w * (1 - p));
        int blueOff = Math.round(w * (1 - p));
        int phase = Ui.reduce() ? 0 : (int) (Ui.now() / 90L);
        Ui.fill(g, cx - h / 2 + blueOff, 0, w + blueOff, h, blue);
        Ui.stripes(g, cx - h / 2 + blueOff, 0, w - cx + h / 2, h, Ui.alpha(Ui.INK, 0.12F), -phase);
        g.pose().pushMatrix();
        g.pose().translate(cx + redOff, cy);
        g.pose().rotate(TILT);
        Ui.fill(g, -w * 2, -h * 2, 0, h * 2, Ui.INK);
        Ui.fill(g, -w * 2, -h * 2, 0, h * 2, red);
        Ui.stripes(g, -w * 2, -h * 2, w * 2, h * 4, Ui.alpha(Ui.INK, 0.12F), phase);
        boolean impact = Ui.first(dt - Math.round(5 * Ui.FRAME_MS), 1);
        Ui.fill(g, impact ? -2 : -1, -h * 2, impact ? 2 : 1, h * 2, impact ? Ui.PAPER : Ui.alpha(Ui.LIME, Math.max(0.5F, light)));
        g.pose().popMatrix();
        long words = dt - Math.round(4 * Ui.FRAME_MS);
        if (words < 0 || t >= TITLE) {
            return;
        }
        int slide = Math.round(Ui.steps(words, 1, 14.0F, 5.0F, 0.0F));
        int ink = Ui.alpha(Ui.INK, 0.85F * light + 0.15F);
        String hunter = IntroScreen.tr("console.team.hunter");
        String runner = IntroScreen.tr("console.team.runner");
        int room = w / 2 - 36;
        int kh = Math.min(Ui.scaleToFit(font, hunter, 6, room), Math.max(2, h / 40));
        int kr = Math.min(Ui.scaleToFit(font, runner, 6, room), Math.max(2, h / 40));
        int hx = 22 + redOff - slide;
        int hy = Math.round(h * 0.12F);
        Ui.spaced(g, font, "HUNTERS", hx, hy, ink, 2);
        Ui.big(g, font, hunter, hx, hy + 12, kh, ink, false);
        int rw = font.width(runner) * kr;
        int rx = w - 22 - rw + blueOff + slide;
        int ry = Math.round(h * 0.86F) - 8 * kr - 22;
        Ui.big(g, font, runner, rx, ry, kr, ink, false);
        int mw = Ui.spacedWidth(font, "RUNNERS", 2);
        Ui.spaced(g, font, "RUNNERS", w - 22 - mw + blueOff + slide, ry + 8 * kr + 4, ink, 2);
    }

    /** The chase: a red dot after a blue one along a track near the bottom, both with fading trails. */
    private static void chase(GuiGraphicsExtractor g, int w, int h, long t) {
        int y = Math.round(h * 0.86F) + 10;
        float grow = Ui.steps(t - CHASE, 1, 0.3F, 0.7F, 1.0F);
        Ui.fill(g, 0, y, Math.round(w * grow), y + 1, Ui.alpha(Ui.PAPER, 0.16F));
        if (t - CHASE < 3 * Ui.FRAME_MS && !Ui.reduce()) {
            return;
        }
        double s = Ui.now() / 1000.0;
        float span = w + 60;
        float runner = (float) ((s * 70.0) % span) - 30;
        // The gap breathes: the hunter nearly catches up, then falls back.
        float gap = 26 + 14 * (float) Math.sin(s * 1.7);
        float hunter = runner - gap;
        for (int k = 3; k >= 1; k--) {
            float a = 0.4F - k * 0.1F;
            Ui.diamond(g, Math.round(runner - k * 5), y, 2, Ui.alpha(Ui.RUN, a));
            Ui.diamond(g, Math.round(hunter - k * 5), y, 2, Ui.alpha(Ui.HUNT, a));
        }
        Ui.diamond(g, Math.round(runner), y, 3, Ui.RUN);
        Ui.diamond(g, Math.round(hunter), y, 3, Ui.HUNT);
        // Chevrons between them, moving in fixed steps (eight a second).
        int step = Ui.reduce() ? 0 : (int) (Ui.now() / 125L % 4);
        for (int i = 0; i < 2; i++) {
            int cxv = Math.round(hunter + 8 + i * 6 + step);
            if (cxv < runner - 6) {
                Ui.chevron(g, cxv, y - 3, 1, Ui.alpha(Ui.PAPER, 0.5F), 7);
            }
        }
    }

    /** 3, 2, 1 in the centre, each digit landing large and dropping back, the previous one left behind in magenta. */
    private static void countdown(IntroScreen s, GuiGraphicsExtractor g, int w, int h, long t) {
        Font font = s.font();
        long dt = t - COUNT;
        int index = (int) (dt / DIGIT_MS);
        if (index > 2) {
            return;
        }
        int n = 3 - index;
        long dd = dt - index * DIGIT_MS;
        float k = Ui.steps(dd, 2, 5.2F, 4.6F, 4.0F);
        int[] c = cardRect(w, h);
        float cx = c[0] + c[2] / 2.0F;
        float y = c[1] + c[3] / 2.0F - 16;
        if (Ui.first(dd, 3) && n < 3) {
            String previous = Integer.toString(n + 1);
            Ui.big(g, font, previous, cx - font.width(previous) * 2.0F, y - 3, 4, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        String digit = Integer.toString(n);
        IntroDraw.digit(g, font, digit, cx - font.width(digit) * k / 2, y + (4 - k) * 3.5F, k);
        Ui.textCentered(g, font, IntroScreen.tr("hud2.countdown.label"), Math.round(cx), Math.round(y) + 34, Ui.MUTED, true);
    }

    /**
     * The card: its back drops onto the place of the logo's card and flips to the logo's card, which then stays and
     * catches a glint every few seconds.
     */
    private static void card(IntroScreen s, GuiGraphicsExtractor g, int w, int h, long t) {
        int[] c = cardRect(w, h);
        long dt = t - CARD;
        int drop = Math.round(-60 * (1 - Ui.remain(dt)));
        if (Ui.first(dt)) {
            Ui.fill(g, 0, c[1] - 6, w, c[1] + c[3] + 6, Ui.alpha(Ui.LIME, 0.22F));
        }
        if (Ui.first(dt, 4)) {
            Ui.frame(g, c[0] - 3, c[1] - 4 + drop, c[2], c[3], Ui.MAG);
        }
        long flip = t - FLIP;
        float sx = flip < 0 ? 1.0F : Ui.steps(flip, 1, 0.75F, 0.42F, 0.12F, 0.12F, 0.42F, 0.75F, 1.0F);
        boolean face = flip >= 3 * Ui.FRAME_MS || Ui.reduce();
        float cx = c[0] + c[2] / 2.0F;
        g.pose().pushMatrix();
        g.pose().translate(cx, drop);
        g.pose().scale(sx, 1.0F);
        g.pose().translate(-cx, 0.0F);
        if (face) {
            IntroLogo.card(g, logoX(w), logoY(w, h), logoK(w), 0xFFFFFFFF);
            if (Ui.first(t - FLIP_DONE)) {
                Ui.fill(g, c[0], c[1], c[0] + c[2], c[1] + c[3], Ui.PAPER);
            }
        } else {
            IntroDraw.cardBack(g, s.font(), c[0], c[1], c[2], c[3], 0);
        }
        g.pose().popMatrix();
        glint(g, c, t);
    }

    /** Every 2.6 s after the open settles, a paper band sweeps across the card in four one-frame steps. */
    private static void glint(GuiGraphicsExtractor g, int[] c, long t) {
        if (t < END || !Ui.flashes()) {
            return;
        }
        long gt = (t - END) % 2600L;
        int step = (int) (gt / Ui.FRAME_MS);
        if (step > 3) {
            return;
        }
        int bx = c[0] + Math.round(c[2] * (step + 0.5F) / 4.0F);
        g.enableScissor(c[0], c[1], c[0] + c[2], c[1] + c[3]);
        g.pose().pushMatrix();
        g.pose().translate(bx, c[1] + c[3] / 2.0F);
        g.pose().rotate(TILT);
        Ui.fill(g, -3, -c[3], 3, c[3], Ui.alpha(Ui.PAPER, 0.55F));
        g.pose().popMatrix();
        g.disableScissor();
    }

    /** Shards off the card's edges as it lands face up, and a ring around it. */
    private static void burst(IntroScreen s, int w, int h) {
        int[] c = cardRect(w, h);
        int cx = c[0] + c[2] / 2;
        int cy = c[1] + c[3] / 2;
        float[][] v = {{-2.6F, -1.8F}, {2.4F, -2.0F}, {-1.4F, -2.8F}, {1.2F, -2.6F}, {-3.0F, -0.4F}, {3.1F, -0.6F},
                {-2.0F, 0.6F}, {2.2F, 0.4F}, {-0.5F, -3.2F}, {0.6F, -3.0F}};
        for (int i = 0; i < v.length; i++) {
            int color = i % 3 == 0 ? Ui.PAPER : i % 3 == 1 ? Ui.LIME : Ui.MAG;
            s.fx().shard(cx + Math.round(v[i][0] * 12), cy + Math.round(v[i][1] * 4), v[i][0], v[i][1], i < 4 ? 3 : 2, color, 0);
        }
        s.fx().ring(c[0] - 4, c[1] - 4, c[2] + 8, c[3] + 8, Ui.LIME, 0);
    }

    /** The logo's MANHUNT letters landing behind the card: largest first, then one smaller step a frame. */
    private static void letters(GuiGraphicsExtractor g, int w, int h, long t) {
        long dt = t - TITLE;
        float k = logoK(w);
        float x = logoX(w);
        float y = logoY(w, h);
        float scale = Ui.pop(dt, LAND);
        float cx = w / 2.0F;
        float cy = y + IntroLogo.H * k / 2;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.pose().translate(-cx, -cy);
        if (Ui.first(dt, 3)) {
            IntroLogo.letters(g, x - 4, y, k, Ui.LIME);
        }
        IntroLogo.letters(g, x, y, k, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    /** The line under the logo rising in steps. */
    private static void tagline(IntroScreen s, GuiGraphicsExtractor g, int w, int h, long t) {
        long lt = t - TITLE - 350;
        if (lt < 0) {
            return;
        }
        Font font = s.font();
        int rise = Math.round(Ui.steps(lt, 2, 6.0F, 2.0F, 0.0F));
        String tagline = IntroScreen.tr("intro.open.tagline");
        int y = Math.round(logoY(w, h) + IntroLogo.H * logoK(w)) + 8;
        Ui.textCentered(g, font, Ui.fit(font, tagline, w - 24), w / 2, y + rise, Ui.MUTED, false);
    }

    /** "Start tutorial" and "Skip", rising in three one-frame steps. */
    private static void buttons(IntroScreen s, GuiGraphicsExtractor g, int w, int h, long t) {
        Font font = s.font();
        int rise = Math.round(Ui.steps(t - BUTTONS, 1, 8.0F, 3.0F, 0.0F));
        String start = IntroScreen.tr("intro.open.start");
        String skip = IntroScreen.tr("intro.skip");
        int sw = IntroDraw.buttonWidth(font, start, true);
        int kw = IntroDraw.buttonWidth(font, skip, false);
        int total = sw + 8 + kw;
        int x = w / 2 - total / 2;
        int y = Math.min(h - 32, Math.round(logoY(w, h) + IntroLogo.H * logoK(w)) + 28) + rise;
        IntroDraw.button(s, g, "start", x, y, 16, start, true, () -> s.goTo(0));
        IntroDraw.button(s, g, "skip", x + sw + 8, y, 16, skip, false, s::onClose);
    }
}
