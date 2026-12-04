package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Step 2, tracking, played on a small dark map with the mouse.
 *
 * <p>As a hunter (also when no side was picked) the player's dot follows the mouse and the map is dark except for a
 * circle around it; the runner hides in the dark and flees when the player comes close. A compass at the player's dot
 * and a larger one in the corner point at the runner, so the needle is the way to find it. Reaching the runner is a
 * kill: the map flashes paper twice, a lime stamp lands and a token flies to the points counter (+5, as in a round).
 * After fifteen seconds without a catch the runner slows down and shows itself.</p>
 *
 * <p>As a runner the player's dot is chased by a hunter whose compass always points at the player; the player has to
 * reach the target mark. Being caught costs a heart (the hearts refill; it is a tutorial), reaching the target gives
 * a point (+1 for progress). Either way the map keeps going for another round after a short pause.</p>
 */
final class ChaseAct implements Act {
    private static final float CATCH = 8.0F;
    private static final int LIGHT = 30;
    private static final float FLEE_RANGE = 72.0F;
    private static final long HOLD_MS = 2400L;
    private static final long REVEAL_AFTER_MS = 15_000L;
    private static final long NEVER = -100_000L;

    private final Random random = new Random();
    private boolean hunterMode = true;
    private boolean placed;
    private int aw;
    private int ah;
    private int ax;
    private int ay;
    private float px;
    private float py;
    private float ox;
    private float oy;
    private float gx;
    private float gy;
    private float wx;
    private float wy;
    private final float[] trail = new float[8];
    private long trailAt;
    private long last;
    private long roundAt;
    private long wanderAt;
    private long successAt = NEVER;
    private long hitAt = NEVER;
    private long pointsAt = NEVER;
    private int successes;
    private int points;
    private int pointsBefore;
    private int lives = 3;

    @Override
    public String chip() {
        return IntroScreen.tr("intro.step.chase");
    }

    @Override
    public String title(IntroScreen s) {
        return IntroScreen.tr(hunterMode ? "intro.chase.title_hunter" : "intro.chase.title_runner");
    }

    @Override
    public String sub(IntroScreen s) {
        return IntroScreen.tr(hunterMode ? "intro.chase.sub_hunter" : "intro.chase.sub_runner");
    }

    @Override
    public boolean done() {
        return successes > 0;
    }

    @Override
    public void enter(IntroScreen s) {
        boolean hunter = !"runner".equals(s.side());
        if (hunter != hunterMode) {
            successes = 0;
            points = 0;
            pointsBefore = 0;
        }
        hunterMode = hunter;
        placed = false;
        successAt = NEVER;
        hitAt = NEVER;
        lives = 3;
        last = Ui.now();
    }

    /** GUI position of the other dot, for the client tests. */
    float[] target() {
        return new float[]{ax + ox, ay + oy};
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        ax = st.x() + 6;
        ay = st.y() + 6;
        aw = st.w() - 12;
        ah = st.h() - 12;
        long now = Ui.now();
        px = Math.clamp(s.mouseX() - ax, 4.0F, aw - 4.0F);
        py = Math.clamp(s.mouseY() - ay, 4.0F, ah - 4.0F);
        if (!placed) {
            place(now);
        }
        float frames = Math.min(4.0F, (now - last) / Ui.FRAME_MS);
        last = now;
        if (hunterMode) {
            updateHunter(s, now, frames);
        } else {
            updateRunner(s, now, frames);
        }
        if (now - trailAt > 3 * Ui.FRAME_MS) {
            trailAt = now;
            System.arraycopy(trail, 0, trail, 2, trail.length - 2);
            trail[0] = ox;
            trail[1] = oy;
        }
        int shake = Ui.shake(now - hitAt) + Ui.shake(now - successAt);
        g.pose().pushMatrix();
        g.pose().translate(shake, 0);
        map(g);
        if (hunterMode) {
            drawHunterMode(s, g, now);
        } else {
            drawRunnerMode(s, g, now);
        }
        g.pose().popMatrix();
        pointsCounter(s, g, now);
        footer(s, g, now);
    }

    // ---------------------------------------------------------------- simulation

    /** Puts the other dot (and the target) on the far side of the map from the player. */
    private void place(long now) {
        placed = true;
        roundAt = now;
        boolean right = px < aw / 2.0F;
        ox = right ? aw - 16 : 16;
        oy = 12 + random.nextFloat() * (ah - 24);
        if (!hunterMode) {
            gx = right ? aw - 14 : 14;
            gy = 12 + random.nextFloat() * (ah - 24);
            ox = right ? 16 : aw - 16;
        }
        wx = ox;
        wy = oy;
        for (int i = 0; i < trail.length; i += 2) {
            trail[i] = ox;
            trail[i + 1] = oy;
        }
    }

    private boolean holding(long now) {
        return now - successAt < HOLD_MS;
    }

    private void updateHunter(IntroScreen s, long now, float f) {
        if (holding(now)) {
            return;
        }
        if (successAt != NEVER && now - successAt >= HOLD_MS && roundAt < successAt) {
            place(now);
        }
        boolean slow = now - roundAt > REVEAL_AFTER_MS;
        float dx = ox - px;
        float dy = oy - py;
        float d = Math.max(0.01F, (float) Math.hypot(dx, dy));
        float vx;
        float vy;
        if (d < FLEE_RANGE) {
            float sp = (slow ? 0.75F : 1.45F) * (0.55F + 0.45F * (1 - d / FLEE_RANGE));
            vx = dx / d * sp;
            vy = dy / d * sp;
            // Against a wall: slide along it, away from the player, instead of pushing into it.
            if (ox < 12 && vx < 0 || ox > aw - 12 && vx > 0) {
                vx = 0;
                vy = (Math.abs(vy) < 0.05F ? (oy < ah / 2.0F ? 1 : -1) : Math.signum(vy)) * sp;
            }
            if (oy < 12 && vy < 0 || oy > ah - 12 && vy > 0) {
                vy = 0;
                vx = (Math.abs(vx) < 0.05F ? (ox < aw / 2.0F ? 1 : -1) : Math.signum(vx)) * sp;
            }
        } else {
            if (now - wanderAt > 2500 || Math.hypot(wx - ox, wy - oy) < 4) {
                wanderAt = now;
                wx = 10 + random.nextFloat() * (aw - 20);
                wy = 10 + random.nextFloat() * (ah - 20);
            }
            float wd = Math.max(0.01F, (float) Math.hypot(wx - ox, wy - oy));
            vx = (wx - ox) / wd * 0.45F;
            vy = (wy - oy) / wd * 0.45F;
        }
        ox = Math.clamp(ox + vx * f, 4.0F, aw - 4.0F);
        oy = Math.clamp(oy + vy * f, 4.0F, ah - 4.0F);
        if (Math.hypot(ox - px, oy - py) < CATCH) {
            success(s, now, 5, Sfx.FIGHT);
        }
    }

    private void updateRunner(IntroScreen s, long now, float f) {
        if (successAt != NEVER && now - successAt >= HOLD_MS && roundAt < successAt) {
            roundAt = now;
            boolean right = px < aw / 2.0F;
            gx = right ? aw - 14 : 14;
            gy = 12 + random.nextFloat() * (ah - 24);
        }
        boolean safe = now - hitAt < 1400 || holding(now);
        float dx = px - ox;
        float dy = py - oy;
        float d = Math.max(0.01F, (float) Math.hypot(dx, dy));
        if (!safe) {
            ox = Math.clamp(ox + dx / d * 0.9F * f, 4.0F, aw - 4.0F);
            oy = Math.clamp(oy + dy / d * 0.9F * f, 4.0F, ah - 4.0F);
            if (d < CATCH) {
                caught(s, now);
            }
        }
        if (!holding(now) && Math.hypot(px - gx, py - gy) < 9) {
            success(s, now, 1, Sfx.UNLOCK);
        }
    }

    /** The hunter caught the player: a heart breaks and the hunter is thrown back to the far corner. */
    private void caught(IntroScreen s, long now) {
        hitAt = now;
        lives--;
        s.fx().heartBurst(ax + 6 + lives * 10 + 3, ay + 7, 0);
        Sfx.play(Sfx.DENY, 0.8F, 0.5F);
        ox = px < aw / 2.0F ? aw - 10 : 10;
        oy = py < ah / 2.0F ? ah - 10 : 10;
        if (lives <= 0) {
            lives = 3;
        }
    }

    private void success(IntroScreen s, long now, int gain, String sound) {
        successAt = now;
        successes++;
        Sfx.play(sound, 0.6F);
        int sx = Math.round(ax + (hunterMode ? ox : px));
        int sy = Math.round(ay + (hunterMode ? oy : py));
        s.fx().ring(sx - 4, sy - 4, 8, 8, Ui.LIME, 0);
        s.fx().token(sx, sy, ax + aw - 14, ay + 12, 28, Ui.LIME, () -> {
            pointsBefore = points;
            points += gain;
            pointsAt = Ui.now();
            Sfx.play(Sfx.POINTS, 0.6F);
        });
    }

    // ---------------------------------------------------------------- drawing

    /** The map: a grid and a few blocks of terrain, fixed per session so the map reads as a place. */
    private void map(GuiGraphicsExtractor g) {
        int grid = Ui.alpha(Ui.PAPER, 0.05F);
        for (int x = 16; x < aw; x += 16) {
            Ui.fill(g, ax + x, ay, ax + x + 1, ay + ah, grid);
        }
        for (int y = 16; y < ah; y += 16) {
            Ui.fill(g, ax, ay + y, ax + aw, ay + y + 1, grid);
        }
        Random r = new Random(7L);
        for (int i = 0; i < 9; i++) {
            int bx = 10 + r.nextInt(Math.max(1, aw - 30));
            int by = 10 + r.nextInt(Math.max(1, ah - 26));
            int bw = 4 + r.nextInt(3) * 4;
            Ui.fill(g, ax + bx, ay + by, ax + bx + bw, ay + by + 4, Ui.alpha(i % 3 == 0 ? 0xFF3D8A2A : Ui.DIM, 0.55F));
        }
    }

    private void drawHunterMode(IntroScreen s, GuiGraphicsExtractor g, long now) {
        boolean hold = holding(now);
        boolean revealed = now - roundAt > REVEAL_AFTER_MS;
        float d = (float) Math.hypot(ox - px, oy - py);
        boolean seen = hold || revealed || d < LIGHT;
        if (seen) {
            trailDots(g, Ui.RUN);
            Ui.diamond(g, Math.round(ax + ox), Math.round(ay + oy), 3, hold ? Ui.alpha(Ui.RUN, 0.5F) : Ui.RUN);
        }
        if (!hold) {
            fog(g, Math.round(ax + px), Math.round(ay + py));
        } else {
            long dt = now - successAt;
            // The kill: two paper frames (with flashes on), a short lime afterglow.
            if (Ui.first(dt) || Ui.first(dt - Math.round(3 * Ui.FRAME_MS))) {
                Ui.fill(g, ax, ay, ax + aw, ay + ah, Ui.alpha(Ui.PAPER, 0.8F));
            } else if (dt < 14 * Ui.FRAME_MS) {
                Ui.fill(g, ax, ay, ax + aw, ay + ah, Ui.alpha(Ui.LIME, 0.12F));
            }
        }
        if (revealed && !hold) {
            Ui.text(g, s.font(), IntroScreen.tr("intro.chase.revealed"), ax + 6, ay + 4, Ui.MAG, false);
        }
        int mx = Math.round(ax + px);
        int my = Math.round(ay + py);
        double angle = Math.atan2(oy - py, ox - px);
        IntroDraw.dots(g, mx, my, 10, 12, Ui.alpha(Ui.PAPER, 0.4F));
        IntroDraw.needle(g, mx, my, angle, 9, Ui.LIME);
        Ui.diamond(g, mx, my, 3, Ui.HUNT);
        int cx = ax + 20;
        int cy = ay + ah - 20;
        IntroDraw.compass(g, cx, cy, 2, angle, 0xFFFFFFFF);
        String dist = IntroScreen.tr("intro.chase.distance", Math.round(d / 3));
        if (!hold) {
            Ui.text(g, s.font(), dist, cx + 20, cy - 4, Ui.MUTED, false);
        }
        if (hold) {
            stamp(s, g, now, IntroScreen.tr("intro.chase.killed"));
        }
    }

    private void drawRunnerMode(IntroScreen s, GuiGraphicsExtractor g, long now) {
        boolean hold = holding(now);
        int gxi = Math.round(ax + gx);
        int gyi = Math.round(ay + gy);
        int pulse = Ui.reduce() ? 0 : (int) (now / 200L % 3);
        Ui.frame(g, gxi - 6 - pulse, gyi - 6 - pulse, 13 + 2 * pulse, 13 + 2 * pulse, Ui.alpha(Ui.LIME, 0.8F - pulse * 0.2F));
        Ui.diamond(g, gxi, gyi, 3, Ui.LIME);
        Ui.textCentered(g, s.font(), IntroScreen.tr("intro.chase.target"), gxi, gyi - 17, Ui.LIME, false);
        int hx = Math.round(ax + ox);
        int hy = Math.round(ay + oy);
        int mx = Math.round(ax + px);
        int my = Math.round(ay + py);
        // The hunter's tracking: a dotted line from its compass to the player.
        int n = Math.max(1, (int) (Math.hypot(mx - hx, my - hy) / 6));
        for (int i = 1; i < n; i++) {
            int x = hx + (mx - hx) * i / n;
            int y = hy + (my - hy) * i / n;
            Ui.fill(g, x, y, x + 1, y + 1, Ui.alpha(Ui.HUNT, 0.35F));
        }
        trailDots(g, Ui.HUNT);
        double angle = Math.atan2(my - hy, mx - hx);
        IntroDraw.dots(g, hx, hy, 10, 12, Ui.alpha(Ui.PAPER, 0.4F));
        IntroDraw.needle(g, hx, hy, angle, 9, Ui.MAG);
        Ui.diamond(g, hx, hy, 3, Ui.HUNT);
        boolean blink = now - hitAt < 1400 && (now / 100L) % 2 == 0;
        if (!blink) {
            Ui.diamond(g, mx, my, 3, Ui.RUN);
        }
        Ui.textCentered(g, s.font(), IntroScreen.tr("intro.chase.you"), mx, my - 14, Ui.alpha(Ui.PAPER, 0.7F), false);
        for (int i = 0; i < 3; i++) {
            Icons.heart(g, ax + 6 + i * 10, ay + 4, i < lives ? Ui.HEART : Ui.alpha(Ui.PAPER, 0.15F));
        }
        long dh = now - hitAt;
        if (Ui.first(dh)) {
            Ui.fill(g, ax, ay, ax + aw, ay + ah, Ui.alpha(Ui.MAG, 0.35F));
        }
        if (dh < 1600) {
            Ui.text(g, s.font(), IntroScreen.tr("intro.chase.life_lost"), ax + 40, ay + 4, Ui.MAG, false);
        }
        if (hold) {
            stamp(s, g, now, IntroScreen.tr("intro.chase.reached"));
        }
    }

    /** Fading copies of the other dot's last positions. */
    private void trailDots(GuiGraphicsExtractor g, int color) {
        for (int i = trail.length - 2; i >= 2; i -= 2) {
            Ui.diamond(g, Math.round(ax + trail[i]), Math.round(ay + trail[i + 1]), 2, Ui.alpha(color, 0.12F * (8 - i) / 2.0F));
        }
    }

    /** Darkness over the map except for a stepped circle around (cx, cy). */
    private void fog(GuiGraphicsExtractor g, int cx, int cy) {
        int dark = Ui.alpha(Ui.INK, 0.9F);
        int x1 = ax + aw;
        int y1 = ay + ah;
        Ui.fill(g, ax, ay, x1, Math.max(ay, cy - LIGHT), dark);
        Ui.fill(g, ax, Math.min(y1, cy + LIGHT), x1, y1, dark);
        for (int y = -LIGHT; y < LIGHT; y += 2) {
            int top = cy + y;
            if (top + 2 <= ay || top >= y1) {
                continue;
            }
            float mid = y + 1.0F;
            int half = Math.round((float) Math.sqrt(Math.max(0.0F, LIGHT * LIGHT - mid * mid)));
            int a = Math.max(ay, top);
            int b = Math.min(y1, top + 2);
            Ui.fill(g, ax, a, Math.max(ax, cx - half), b, dark);
            Ui.fill(g, Math.min(x1, cx + half), a, x1, b, dark);
        }
        IntroDraw.dots(g, cx, cy, LIGHT, 28, Ui.alpha(Ui.LIME, 0.25F));
    }

    /** A lime slab in the middle of the map, landing at its largest and dropping back in steps. */
    private void stamp(IntroScreen s, GuiGraphicsExtractor g, long now, String label) {
        Font font = s.font();
        int k = 2;
        int sw = font.width(label) * k + 24;
        int sh = 22;
        int x = ax + aw / 2 - sw / 2;
        int y = ay + ah / 2 - sh / 2;
        float pop = Ui.pop(now - successAt, Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(x + sw / 2.0F, y + sh / 2.0F);
        g.pose().scale(pop, pop);
        g.pose().translate(-(x + sw / 2.0F), -(y + sh / 2.0F));
        Ui.slab(g, x, y, sw, sh, Ui.LIME);
        Ui.big(g, font, label, Ui.slabCenterX(font, label, x, y, sw, sh, y + 4, k), y + 4, k, Ui.INK, false);
        g.pose().popMatrix();
    }

    /** "Points" and the number, top right; a new value shows the old one in magenta for three frames. */
    private void pointsCounter(IntroScreen s, GuiGraphicsExtractor g, long now) {
        Font font = s.font();
        String value = String.valueOf(points);
        int k = 2;
        int right = ax + aw - 4;
        int x = right - font.width(value) * k;
        long dt = now - pointsAt;
        if (Ui.first(dt, 3)) {
            Ui.big(g, font, String.valueOf(pointsBefore), x - 3, ay + 4, k, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        Ui.big(g, font, value, x, ay + 4, k, Ui.first(dt) ? Ui.PAPER : Ui.LIME, true);
        String label = IntroScreen.tr("console.points");
        Ui.text(g, font, label, x - 5 - font.width(label), ay + 10, Ui.MUTED, false);
    }

    /** After the first success: where the points go, on an ink strip along the bottom. */
    private void footer(IntroScreen s, GuiGraphicsExtractor g, long now) {
        if (successes == 0) {
            return;
        }
        Font font = s.font();
        String key = HunterWildcardKeyBindings.shopKeyName();
        String text = IntroScreen.tr(hunterMode ? "intro.chase.points_hunter" : "intro.chase.points_runner", key);
        int left = hunterMode ? ax + 40 : ax + 6;
        List<String> lines = Ui.wrap(font, text, ax + aw - 6 - left, 2);
        int h = lines.size() * 10 + 4;
        int y = ay + ah - h - 2;
        long dt = now - successAt;
        int slide = successes == 1 ? Math.round(Ui.steps(dt - 300, 1, 10.0F, 4.0F, 0.0F)) : 0;
        if (successes == 1 && dt < 300 && !Ui.reduce()) {
            return;
        }
        int w = 0;
        for (String line : lines) {
            w = Math.max(w, font.width(line));
        }
        Ui.plate(g, left - 4, y + slide, w + 10, h, Ui.alpha(Ui.INK, 0.92F), 2);
        Ui.fill(g, left - 4, y + slide + 2, left - 2, y + slide + h - 2, Ui.LIME);
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), left + 2, y + slide + 2 + i * 10, Ui.PAPER, false);
        }
    }
}
