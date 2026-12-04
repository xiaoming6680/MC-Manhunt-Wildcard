package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Step 1, the two sides: the stage split on a slanted seam, hunters red on the left and runners blue on the right.
 * The side under the mouse widens fast then slow and its goal turns paper; a click picks it (one paper frame, a
 * stamp, the confirm chime) and the pick colours the later steps. The hunters' compass needle follows the mouse when
 * it is over the runners: the next step's toy in miniature.
 */
final class SidesAct implements Act {
    private static final float TILT = 0.12F;
    private float split = 0.5F;
    private long lastFrame;
    private String hover;
    private String chosen;
    private long chosenAt = -100_000L;

    @Override
    public String chip() {
        return IntroScreen.tr("intro.step.sides");
    }

    @Override
    public String title(IntroScreen s) {
        return IntroScreen.tr("intro.sides.title");
    }

    @Override
    public String sub(IntroScreen s) {
        return IntroScreen.tr(chosen == null ? "intro.sides.sub" : "intro.sides.sub_chosen");
    }

    @Override
    public boolean done() {
        return chosen != null;
    }

    @Override
    public void enter(IntroScreen s) {
        lastFrame = Ui.now();
    }

    private static float seamX(Stage st, float split, float y) {
        return st.x() + st.w() * split + (st.cy() - y) * (float) Math.tan(TILT);
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        long now = Ui.now();
        String h = null;
        if (s.mouseIn(st.x(), st.y(), st.right(), st.bottom())) {
            h = s.mouseX() < seamX(st, split, s.mouseY()) ? "hunter" : "runner";
        }
        if (h != null && !h.equals(hover)) {
            Sfx.hover();
        }
        hover = h;
        float target = chosen != null ? ("hunter".equals(chosen) ? 0.64F : 0.36F)
                : hover == null ? 0.5F : "hunter".equals(hover) ? 0.6F : 0.4F;
        float frames = Math.min(6.0F, (now - lastFrame) / Ui.FRAME_MS);
        lastFrame = now;
        split = Ui.reduce() ? target : target + (split - target) * (float) Math.pow(0.7, frames);
        halves(g, st, t);
        int sx = Math.round(st.x() + st.w() * split);
        int slant = Math.round(st.h() / 2.0F * (float) Math.tan(TILT));
        panel(s, g, st, "hunter", st.x() + 12, sx - slant - 14 - (st.x() + 12), t);
        panel(s, g, st, "runner", sx + slant + 14, st.right() - 12 - (sx + slant + 14), t);
        s.hit("sides", st.x(), st.y(), st.right(), st.bottom(), () -> {
            if (hover != null) {
                choose(s, hover, st);
            }
        });
    }

    private int tint(String side) {
        int base = "hunter".equals(side) ? Ui.HUNT : Ui.RUN;
        float a = side.equals(chosen) ? 0.34F : chosen != null ? 0.07F : side.equals(hover) ? 0.26F : 0.14F;
        return Ui.alpha(base, a);
    }

    /** The two coloured fields: runners first, then the hunters' field rotated over it so the seam slants. */
    private void halves(GuiGraphicsExtractor g, Stage st, long t) {
        g.enableScissor(st.x() + 1, st.y() + 1, st.right() - 1, st.bottom() - 1);
        int phase = Ui.reduce() ? 0 : (int) (Ui.now() / 110L);
        Ui.fill(g, st.x(), st.y(), st.right(), st.bottom(), tint("runner"));
        Ui.stripes(g, st.x(), st.y(), st.w(), st.h(), Ui.alpha(Ui.RUN, "runner".equals(hover) ? 0.08F : 0.04F),
                "runner".equals(hover) ? -phase : 0);
        int sx = Math.round(st.x() + st.w() * split);
        g.pose().pushMatrix();
        g.pose().translate(sx, st.cy());
        g.pose().rotate(TILT);
        // Ink first so the runners' field does not show through the hunters' translucent one.
        Ui.fill(g, -st.w() * 2, -st.h() * 2, 0, st.h() * 2, Ui.PANEL);
        Ui.fill(g, -st.w() * 2, -st.h() * 2, 0, st.h() * 2, tint("hunter"));
        Ui.stripes(g, -st.w() * 2, -st.h() * 2, st.w() * 2, st.h() * 4,
                Ui.alpha(Ui.HUNT, "hunter".equals(hover) ? 0.08F : 0.04F), "hunter".equals(hover) ? phase : 0);
        boolean flash = Ui.first(Ui.now() - chosenAt);
        Ui.fill(g, flash ? -2 : -1, -st.h() * 2, flash ? 2 : 1, st.h() * 2, flash ? Ui.PAPER : Ui.alpha(Ui.PAPER, 0.5F));
        g.pose().popMatrix();
        g.disableScissor();
    }

    /** One side's column: icon, micro label, name, goal, and the side's emblem along the bottom. */
    private void panel(IntroScreen s, GuiGraphicsExtractor g, Stage st, String side, int x, int w, long t) {
        if (w < 40) {
            return;
        }
        Font font = s.font();
        boolean hunter = "hunter".equals(side);
        int team = hunter ? Ui.HUNT : Ui.RUN;
        boolean lit = side.equals(hover) || side.equals(chosen);
        boolean other = !lit && (hover != null || chosen != null);
        int e = IntroScreen.enter(t, hunter ? 3 : 4, 16);
        if (e == Integer.MIN_VALUE) {
            return;
        }
        x += e;
        int y = st.y() + 10;
        Ui.fill(g, x, y, x + 22, y + 22, Ui.alpha(Ui.INK, 0.8F));
        Icons.draw(g, hunter ? "tracker" : "pearl", x + 3, y + 3, 2);
        Ui.spaced(g, font, hunter ? "HUNTERS" : "RUNNERS", x + 28, y, other ? Ui.DIM : team, 1);
        String name = IntroScreen.tr(hunter ? "console.team.hunter" : "console.team.runner");
        int k = Ui.scaleToFit(font, name, 2, w - 30);
        Ui.big(g, font, name, x + 28, y + 10, k, other ? Ui.MUTED : Ui.PAPER, lit);
        int gy = y + 32;
        // As many lines as fit above the stamp: the English goals need five in a narrow column.
        int lines = Math.max(2, (st.bottom() - 22 - gy) / 10);
        List<String> goal = Ui.wrap(font, IntroScreen.tr(hunter ? "intro.sides.hunter_goal" : "intro.sides.runner_goal"), w, lines);
        int color = lit ? Ui.PAPER : other ? Ui.DIM : Ui.MUTED;
        for (int i = 0; i < goal.size(); i++) {
            Ui.text(g, font, goal.get(i), x, gy + i * 10, color, false);
        }
        int by = st.bottom() - 22;
        if (by > gy + goal.size() * 10 + 4) {
            if (hunter) {
                emblemCompass(s, g, st, x + 12, by + 8);
            } else {
                emblemHearts(g, x, by + 4, lit);
            }
        }
        if (side.equals(chosen)) {
            stamp(s, g, x, w, st.bottom() - 18);
        }
    }

    /** The hunters' compass: points at the mouse while it is over the runners, at their field otherwise. */
    private void emblemCompass(IntroScreen s, GuiGraphicsExtractor g, Stage st, int cx, int cy) {
        float tx;
        float ty;
        if ("runner".equals(hover)) {
            tx = s.mouseX();
            ty = s.mouseY();
        } else {
            tx = st.x() + st.w() * 0.8F;
            ty = st.cy();
        }
        double angle = Math.atan2(ty - cy, tx - cx);
        IntroDraw.compass(g, cx, cy, 11, angle, Ui.HUNT);
    }

    private static void emblemHearts(GuiGraphicsExtractor g, int x, int y, boolean lit) {
        for (int i = 0; i < 3; i++) {
            Icons.heart(g, x + i * 10, y, lit ? Ui.HEART : Ui.alpha(Ui.HEART, 0.45F));
        }
    }

    /** "Chosen": a lime slab landing at its largest and dropping back in steps. */
    private void stamp(IntroScreen s, GuiGraphicsExtractor g, int x, int w, int y) {
        Font font = s.font();
        String label = IntroScreen.tr("intro.sides.chosen");
        int sw = font.width(label) + 14;
        int sx = x + w - sw;
        float pop = Ui.pop(Ui.now() - chosenAt, Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(sx + sw / 2.0F, y + 6);
        g.pose().scale(pop, pop);
        g.pose().translate(-(sx + sw / 2.0F), -(y + 6));
        Ui.slab(g, sx, y, sw, 12, Ui.LIME);
        Ui.text(g, font, label, Ui.slabCenterX(font, label, sx, y, sw, 12, y + 2, 1), y + 2, Ui.INK, false);
        g.pose().popMatrix();
    }

    private void choose(IntroScreen s, String side, Stage st) {
        if (side.equals(chosen)) {
            return;
        }
        chosen = side;
        chosenAt = Ui.now();
        s.side(side);
        Sfx.team(true);
        int half = st.w() / 2;
        s.fx().ring("hunter".equals(side) ? st.x() : st.x() + half, st.y(), half, st.h(), "hunter".equals(side) ? Ui.HUNT : Ui.RUN, 0);
    }
}
