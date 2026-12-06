package com.xiaoming.hunterwildcard.client.title;

import com.xiaoming.hunterwildcard.client.console.Backdrop;
import com.xiaoming.hunterwildcard.client.console.CardFace;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.intro.IntroLogo;
import com.xiaoming.hunterwildcard.client.music.Rhythm;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The title screen's world, everything but the buttons and the footer. Each element enters on its hit of the entrance
 * ({@link TitleClock}); the entrance builds up to the drop and then everything keeps moving with one layer of the music
 * ({@link Rhythm}).
 *
 * <p>The entrance's hits: the letters land on an impact frame (paper, the letters in ink) with a shock outline running
 * out from them; the card falls onto its place, lands with a shake and turns face up. From the beat after the card the
 * world punches in on every beat, the horizon pulses on the riser's beats, closer and closer together, and on the breath
 * before the drop the world pulls back and dims. The drop is a second impact frame, the card staying lime on it, then
 * the letters' pop and a burst of speed lines out of the vanishing point. At most two impact frames in the entrance,
 * seconds apart, and none when one-frame flashes are off.</p>
 *
 * <p>Then, with the music:</p>
 *
 * <ul>
 * <li>the floor grid under the horizon comes one row closer every beat, the step taken in the first third of the beat
 * (fast, then slowing), brighter with the low band;</li>
 * <li>the chase runs along the horizon: one runner ahead of two hunters, as in the lobby;</li>
 * <li>wildcards float up on both sides at three depths, turning slowly; one turns face up for eight bars at a time and
 * comes forward, large enough to read;</li>
 * <li>the edge spectra follow the three bands and kick out on every kick drum hit;</li>
 * <li>the logo's letters swell on each kick and settle back, its card sways with the beat and catches a glint every two
 * bars, and every four bars the letters leave a lime afterimage for three frames.</li>
 * </ul>
 *
 * <p>Without the music the steady clock drives the loops with no kicks; with reduced motion everything stands still.
 * One instance per title screen, for the running offsets.</p>
 */
final class TitleScene {
    private static final float[] LAND = {1.42F, 1.16F, 1.05F, 1.0F};
    /** The letters' pop on the drop. */
    private static final float[] DROP_POP = {1.1F, 1.05F, 1.02F, 1.0F};
    /** How much the world zooms in per beat punch of the build-up, and on the breath. */
    private static final float PUNCH = 0.012F;
    private static final float[] PUNCH_HIT = {1.006F, 1.0F};
    private static final float BREATH_ZOOM = 0.985F;
    /** The shock outline after the landing: how far out of the letters, and how bright, frame by frame. */
    private static final float[] SHOCK_GROW = {3.0F, 8.0F, 15.0F, 24.0F, 35.0F};
    private static final float[] SHOCK_ALPHA = {0.9F, 0.7F, 0.5F, 0.3F, 0.15F};
    /** The card's fall onto its place, in frames, before it lands and shakes the screen. */
    private static final int FALL_FRAMES = 6;
    /** The drop's speed lines: where each starts and ends (as fractions of the farthest corner) and how bright, per frame. */
    private static final int BURST_RAYS = 28;
    private static final float[] BURST_IN = {0.04F, 0.1F, 0.2F, 0.32F, 0.46F, 0.62F};
    private static final float[] BURST_OUT = {0.3F, 0.42F, 0.52F, 0.6F, 0.68F, 0.76F};
    private static final float[] BURST_ALPHA = {0.9F, 0.75F, 0.6F, 0.45F, 0.3F, 0.15F};
    private static final float[] FLIP_SCALE = {0.75F, 0.42F, 0.12F, 0.12F, 0.42F, 0.75F, 1.0F};
    /** How much the letters swell on a kick, decaying by {@link #KICK_DECAY} every frame. */
    private static final float KICK_SWELL = 0.03F;
    private static final double KICK_DECAY = 0.72;
    private static final float SWAY = (float) Math.toRadians(2.0);
    private static final int FLOOR_ROWS = 11;
    private static final int FLOOR_RAYS = 8;
    /** Floating cards: depth (scale and brightness) and where in its side each starts, as fractions. */
    private static final float[][] CARDS = {
            {0.55F, 0.1F, 0.1F}, {0.75F, 0.75F, 0.45F}, {1.0F, 0.4F, 0.8F},
            {0.6F, 0.85F, 0.3F}, {0.85F, 0.2F, 0.65F}, {1.0F, 0.55F, 0.0F}};
    /**
     * The face-up card is drawn at three screen pixels per GUI pixel or more, at most its full size: its name reads in
     * any window, and it stands out from the cards around it.
     */
    private static final double FACE_PIXELS = 3.0;
    /** How far the face-up card has come forward, one step a frame while it turns. */
    private static final float[] FACE_GROW = {0.33F, 0.67F, 1.0F};

    private final Backdrop backdrop = new Backdrop();
    private final List<String> tokens;

    TitleScene() {
        tokens = List.of("MANHUNT WILDCARD", "HUNTERS", "RUNNERS", "WILDCARDS", "BPM 175",
                "MINECRAFT " + SharedConstants.getCurrentVersion().name());
    }

    /**
     * How much the world is zoomed about the vanishing point: one punch per beat from the beat after the card has turned,
     * pulled back for the breath, back to normal on the drop.
     */
    static float zoom(TitleClock clock) {
        double beat = clock.beat();
        if (Ui.reduce() || beat >= TitleClock.MAIN) {
            return 1.0F;
        }
        if (beat >= clock.hit(TitleClock.BREATH)) {
            return BREATH_ZOOM;
        }
        double first = Math.ceil(clock.hit(TitleClock.FLIP)) + 1.0;
        if (beat < first) {
            return 1.0F;
        }
        int punches = (int) (Math.floor(beat) - first) + 1;
        return (1.0F + PUNCH * punches) * Ui.pop(clock.sinceBeat(Math.floor(beat)), PUNCH_HIT);
    }

    /** The screen shake of the landing letters, the landing card and the drop. */
    static int shake(TitleClock clock) {
        return Ui.shake(clock.since(TitleClock.LAND))
                + Ui.shake(clock.since(TitleClock.FLIP) - Math.round(FALL_FRAMES * Ui.FRAME_MS))
                + Ui.shake(clock.sinceBeat(TitleClock.MAIN));
    }

    /** The impact frames: the first frame of the landing and of the drop, when one-frame flashes are on. */
    static boolean impact(TitleClock clock) {
        return Ui.first(clock.since(TitleClock.LAND)) || Ui.first(clock.sinceBeat(TitleClock.MAIN));
    }

    /** How bright the world is: dimmed for the breath before the drop, full from the drop on. */
    static float light(TitleClock clock) {
        double beat = clock.beat();
        if (beat >= TitleClock.MAIN || beat < clock.hit(TitleClock.BREATH)) {
            return 1.0F;
        }
        return Ui.steps(clock.since(TitleClock.BREATH), 1, 0.7F, 0.45F, 0.35F);
    }

    /** Everything behind the logo: floor, horizon, chase, cards, spectra, scanlines and the marquee. */
    void back(GuiGraphicsExtractor g, Font font, TitleClock clock, TitleLayout layout, Rhythm.Beat b) {
        backdrop.advance(b);
        float light = light(clock);
        int w = layout.w();
        int h = layout.h();
        double beat = clock.beat();
        if (beat >= clock.hit(TitleClock.FLOOR)) {
            floor(g, layout, b, light, Ui.steps(clock.since(TitleClock.FLOOR), 4, 0.25F, 0.5F, 0.75F, 1.0F));
        }
        if (beat >= clock.hit(TitleClock.GATHER)) {
            float grow = Ui.steps(clock.since(TitleClock.GATHER), 1, 0.06F, 0.25F, 0.6F, 1.0F);
            int half = Math.round(w / 2.0F * grow);
            float a = beat >= TitleClock.MAIN ? 0.55F : 1.0F;
            Ui.fill(g, w / 2 - half, layout.horizon(), w / 2 + half, layout.horizon() + 1, Ui.alpha(Ui.LIME, a * light));
            // On a beat of the riser the horizon swells to three pixels and thins back over three frames.
            long pulse = clock.sinceRiser();
            if (pulse >= 0 && pulse < 3 * Ui.FRAME_MS && !Ui.reduce()) {
                int t = 3 - (int) (pulse / Ui.FRAME_MS);
                Ui.fill(g, w / 2 - half, layout.horizon() - t / 2, w / 2 + half, layout.horizon() + 1 + t / 2, Ui.LIME);
            }
        }
        if (beat >= clock.hit(TitleClock.CHASE)) {
            float prev = Ui.fade;
            Ui.fade = light;
            backdrop.belt(g, 0, layout.horizon() - 6, w, b);
            Ui.fade = prev;
        }
        if (beat >= TitleClock.MAIN) {
            long dt = clock.sinceBeat(TitleClock.MAIN);
            cards(g, font, layout, b, Ui.steps(dt, 2, 0.3F, 0.65F, 1.0F));
            int top = layout.horizon() + 4;
            int height = layout.footerY() - 6 - top;
            backdrop.spectrum(g, 0, top, height, true, Ui.HUNT, b);
            backdrop.spectrum(g, w, top, height, false, Ui.RUN, b);
            int drop = Math.round(Ui.steps(dt, 1, -TitleLayout.MARQUEE_H, -4, 0));
            backdrop.marquee(g, font, 0, drop, w, tokens, b);
            burst(g, layout, dt);
        }
        if (beat >= clock.hit(TitleClock.RECEDE)) {
            Ui.scanlines(g, 0, 0, w, h, Ui.alpha(Ui.INK, 0.22F));
        }
    }

    /**
     * The floor: rows that come one closer every beat and rays to the vanishing point on the horizon; {@code reveal}
     * unfolds it from the horizon down.
     */
    private static void floor(GuiGraphicsExtractor g, TitleLayout layout, Rhythm.Beat b, float light, float reveal) {
        int w = layout.w();
        int hy = layout.horizon();
        float depth = layout.h() - hy;
        double phase;
        if (Ui.reduce()) {
            phase = 0.0;
        } else if (b.live()) {
            double step = Math.min(1.0, b.frac() * 3.0);
            phase = b.whole() + 1.0 - (1.0 - step) * (1.0 - step);
        } else {
            phase = b.beat() * 0.5;
        }
        double f = phase - Math.floor(phase);
        float base = (0.07F + 0.13F * b.low()) * light;
        for (int k = 1; k <= FLOOR_ROWS; k++) {
            double z = k - f;
            if (z <= 0.0) {
                continue;
            }
            float y = (float) (hy + depth / z);
            if (y > layout.h() || y - hy > depth * reveal) {
                continue;
            }
            float near = (y - hy) / depth;
            int iy = Math.round(y);
            Ui.fill(g, 0, iy, w, iy + 1, Ui.alpha(Ui.PAPER, base * (0.35F + 0.65F * near)));
        }
        float cx = w / 2.0F;
        float spread = w / (float) FLOOR_RAYS * 1.7F;
        int ray = Ui.alpha(Ui.PAPER, base * 0.8F);
        for (int i = -FLOOR_RAYS; i <= FLOOR_RAYS; i++) {
            float dx = i * spread;
            float len = (float) Math.hypot(dx, depth) * reveal;
            g.pose().pushMatrix();
            g.pose().translate(cx, hy);
            g.pose().rotate((float) Math.atan2(depth, dx));
            Ui.fill(g, 0, 0, Math.round(len), 1, ray);
            g.pose().popMatrix();
        }
    }

    /** The drop's speed lines, out of the vanishing point and past the screen's edges over six frames. */
    private static void burst(GuiGraphicsExtractor g, TitleLayout layout, long dt) {
        if (Ui.reduce() || dt < 0 || dt >= BURST_IN.length * Ui.FRAME_MS) {
            return;
        }
        int frame = (int) (dt / Ui.FRAME_MS);
        float cx = layout.w() / 2.0F;
        float reach = (float) Math.hypot(layout.w() / 2.0, Math.max(layout.horizon(), layout.h() - layout.horizon()));
        int r0 = Math.round(reach * BURST_IN[frame]);
        int r1 = Math.round(reach * BURST_OUT[frame]);
        for (int i = 0; i < BURST_RAYS; i++) {
            double angle = Math.PI * 2.0 * i / BURST_RAYS + 0.07 * Math.floorMod(i * 5, 3);
            int color = Ui.alpha(i % 3 == 0 ? Ui.LIME : Ui.PAPER, BURST_ALPHA[frame]);
            g.pose().pushMatrix();
            g.pose().translate(cx, layout.horizon());
            g.pose().rotate((float) angle);
            Ui.fill(g, r0, 0, r1, i % 2 == 0 ? 2 : 1, color);
            g.pose().popMatrix();
        }
    }

    /** The floating wildcards on both sides of the button column. */
    private void cards(GuiGraphicsExtractor g, Font font, TitleLayout layout, Rhythm.Beat b, float appear) {
        int sideW = layout.colX() - 12;
        if (sideW < 40) {
            return;
        }
        int top = Math.round(layout.logoY());
        int range = layout.footerY() - 8 - top;
        double t = Ui.reduce() ? 0.0 : Ui.now() / 1000.0;
        int bar = Ui.reduce() ? 0 : b.bar();
        int window = Math.floorDiv(bar, 8);
        float prev = Ui.fade;
        int faceCard = Math.floorMod(window, CARDS.length);
        float legible = (float) Math.min(1.0, FACE_PIXELS / Minecraft.getInstance().getWindow().getGuiScale());
        for (int n = 0; n < CARDS.length; n++) {
            // The face-up card comes forward: drawn last, over the others.
            int i = n < faceCard ? n : n < CARDS.length - 1 ? n + 1 : faceCard;
            float[] spec = CARDS[i];
            boolean left = i < 3;
            boolean faceWindow = i == faceCard;
            // One card shows its face for eight bars at a time; it turns over on the bar lines.
            long sinceTurn = Math.round((b.beat() - window * 8.0 * Rhythm.BEATS_PER_BAR) * b.seconds() * 1000.0);
            float scale = spec[0] * 0.8F;
            if (faceWindow && legible > scale) {
                // A far card would shrink its name to a smudge in a small window; it grows while it turns.
                scale += (legible - scale) * Ui.steps(sinceTurn, 1, FACE_GROW);
            }
            float cw = CardFace.w() * scale;
            int x0 = left ? 6 : layout.colX() + layout.colW() + 6;
            float x = x0 + (sideW - cw) * spec[1];
            float travel = (float) ((spec[2] * range + t * 6.0 * spec[0]) % range);
            float y = top + range - travel;
            // Fade in from the bottom and out at the top instead of popping across the wrap.
            float edge = Math.min(1.0F, Math.min(travel / 24.0F, (range - travel) / 24.0F));
            Ui.fade = prev * appear * edge * (faceWindow ? 0.85F : 0.25F + 0.35F * spec[0]);
            float turn = (float) Math.toRadians(6.0 * Math.sin(t * 0.4 + i * 1.3));
            float sx = Ui.reduce() ? 1.0F : Ui.steps(sinceTurn, 1, FLIP_SCALE);
            boolean face = faceWindow && (sinceTurn >= 3 * Ui.FRAME_MS || Ui.reduce());
            g.pose().pushMatrix();
            g.pose().translate(x + cw / 2, y);
            g.pose().rotate(turn);
            g.pose().scale(scale * (faceWindow ? sx : 1.0F), scale);
            g.pose().translate(-CardFace.w() / 2.0F, -CardFace.h() / 2.0F);
            if (face) {
                List<WildcardCatalog.Card> deck = WildcardCatalog.CARDS;
                CardFace.draw(g, font, deck.get(Math.floorMod(window * 5 + i * 7, deck.size())), false);
            } else {
                CardFace.back(g, font, 0, 0, CardFace.w(), CardFace.h(), 0);
            }
            g.pose().popMatrix();
        }
        Ui.fade = prev;
    }

    /** The logo: letters from their landing hit, the card from its flip hit, both moving with the music afterwards. */
    void logo(GuiGraphicsExtractor g, Font font, TitleClock clock, TitleLayout layout, Rhythm.Beat b) {
        double beat = clock.beat();
        if (beat >= clock.hit(TitleClock.LAND)) {
            letters(g, clock, layout, b);
        }
        if (beat >= clock.hit(TitleClock.FLIP)) {
            card(g, font, clock, layout, b);
        }
    }

    private static void letters(GuiGraphicsExtractor g, TitleClock clock, TitleLayout layout, Rhythm.Beat b) {
        long dt = clock.since(TitleClock.LAND);
        float scale = Ui.pop(dt, LAND) * Ui.pop(clock.sinceBeat(TitleClock.MAIN), DROP_POP);
        boolean main = clock.beat() >= TitleClock.MAIN;
        if (main && !Ui.reduce() && !Double.isInfinite(b.sinceKick())) {
            scale *= 1.0F + KICK_SWELL * (float) Math.pow(KICK_DECAY, b.sinceKick() * 1000.0 / Ui.FRAME_MS);
        }
        float k = layout.k();
        float cx = layout.w() / 2.0F;
        float cy = layout.logoY() + IntroLogo.H * k / 2;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.pose().translate(-cx, -cy);
        if (impact(clock)) {
            // Wider than the screen: the shakes move everything a few pixels sideways.
            g.pose().popMatrix();
            Ui.fill(g, -16, -16, layout.w() + 16, layout.h() + 16, Ui.PAPER);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(scale, scale);
            g.pose().translate(-cx, -cy);
            IntroLogo.letters(g, layout.logoX(), layout.logoY(), k, Ui.INK);
            g.pose().popMatrix();
            return;
        }
        boolean ghost = Ui.first(dt, 3)
                || main && b.live() && b.whole() % 16 == 0 && Ui.first(b.sinceBeatMs(), 3);
        if (ghost) {
            IntroLogo.letters(g, layout.logoX() - 4, layout.logoY(), k, Ui.LIME);
        }
        IntroLogo.letters(g, layout.logoX(), layout.logoY(), k, 0xFFFFFFFF);
        g.pose().popMatrix();
        shock(g, layout, dt);
    }

    /** The outline that runs out of the letters after they land, fading over five frames. */
    private static void shock(GuiGraphicsExtractor g, TitleLayout layout, long dt) {
        if (Ui.reduce() || dt < 0 || dt >= SHOCK_GROW.length * Ui.FRAME_MS) {
            return;
        }
        int frame = (int) (dt / Ui.FRAME_MS);
        float k = layout.k();
        int grow = Math.round(SHOCK_GROW[frame] * k);
        int x = Math.round(layout.logoX()) - grow;
        int y = Math.round(layout.logoY()) - grow;
        int w = Math.round(IntroLogo.W * k) + grow * 2;
        int h = Math.round(IntroLogo.CARD_Y * k) + grow * 2;
        int color = Ui.alpha(Ui.PAPER, SHOCK_ALPHA[frame]);
        Ui.frame(g, x, y, w, h, color);
        if (frame < 2) {
            Ui.frame(g, x + 1, y + 1, w - 2, h - 2, color);
        }
    }

    /**
     * The card falls onto its place face down, faster and faster, lands with a shake, turns face up, and from the drop on
     * sways and catches glints.
     */
    private static void card(GuiGraphicsExtractor g, Font font, TitleClock clock, TitleLayout layout, Rhythm.Beat b) {
        int[] c = layout.card();
        long dt = clock.since(TitleClock.FLIP);
        float fall = Ui.reduce() ? 1.0F : (float) Math.clamp(dt / (FALL_FRAMES * Ui.FRAME_MS), 0.0, 1.0);
        int drop = Math.round(-60 * (1 - fall * fall));
        long flip = dt - Math.round(8 * Ui.FRAME_MS);
        float sx = flip < 0 ? 1.0F : Ui.steps(flip, 1, FLIP_SCALE);
        boolean face = flip >= 3 * Ui.FRAME_MS || Ui.reduce();
        boolean main = clock.beat() >= TitleClock.MAIN;
        float cx = c[0] + c[2] / 2.0F;
        float cy = c[1] + c[3] / 2.0F;
        float sway = main && !Ui.reduce() ? SWAY * (float) Math.sin(b.beat() * Math.PI) : 0.0F;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy + drop);
        g.pose().rotate(sway);
        g.pose().scale(sx, 1.0F);
        g.pose().translate(-cx, -cy);
        if (face) {
            IntroLogo.card(g, layout.logoX(), layout.logoY(), layout.k(), 0xFFFFFFFF);
            if (Ui.first(dt - Math.round(10 * Ui.FRAME_MS)) || Ui.first(clock.sinceBeat(TitleClock.MAIN))) {
                Ui.frame(g, c[0] - 2, c[1] - 2, c[2] + 4, c[3] + 4, Ui.PAPER);
            }
        } else {
            CardFace.back(g, font, c[0], c[1], c[2], c[3], 0);
        }
        if (main && b.live() && Ui.flashes() && Math.floorMod(b.whole(), 8) == 0) {
            glint(g, c, b.sinceBeatMs());
        }
        g.pose().popMatrix();
    }

    /** A paper band sweeping across the card in four one-frame steps. */
    private static void glint(GuiGraphicsExtractor g, int[] c, long dt) {
        int step = (int) (dt / Ui.FRAME_MS);
        if (step > 3) {
            return;
        }
        int bx = c[0] + Math.round(c[2] * (step + 0.5F) / 4.0F);
        g.enableScissor(c[0], c[1], c[0] + c[2], c[1] + c[3]);
        Ui.fill(g, bx - 3, c[1], bx + 3, c[1] + c[3], Ui.alpha(Ui.PAPER, 0.55F));
        g.disableScissor();
    }
}
