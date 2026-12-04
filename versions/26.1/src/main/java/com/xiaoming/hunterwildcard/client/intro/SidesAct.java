package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Step 1, the two sides: the stage split on a slanted seam, hunters red on the left and runners blue on the right.
 * The seam turns about the middle of the contents, so the halves are equally wide where the contents stand, and each
 * side's emblem, name and goal are centred in its half on the same rows, mirrored about the middle. The side under
 * the mouse lights up and the other dims; a click picks it (one paper frame, a stamp, the confirm chime) and the pick
 * colours the later steps. The hunters' emblem is the game's compass pointing at the runners (at the mouse while it
 * is over them): the next step's toy in miniature. The runners' emblem is three hearts as the game draws them, their
 * lives.
 */
final class SidesAct implements Act {
    private static final float TILT = 0.12F;
    /** Room kept clear between a column and the stage edge, and between a column and the seam. */
    private static final int MARGIN = 10;
    private static final int DIMMED = Ui.alpha(0xFFFFFFFF, 0.45F);
    private static final Identifier HEART = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");
    private static final Identifier HEART_BACK = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/container.png");
    private String hover;
    private String chosen;
    private long chosenAt = -100_000L;
    private final float[] layout = new float[6];

    /**
     * The rows both sides share this frame: the emblem ({@code k} pixels per texel) from {@code top}, then the micro
     * label (left out where it would only repeat the name, as in English), the name, the goal lines and the stamp,
     * down to {@code bottom}; {@code colW} is each column's width.
     */
    private record Rows(int k, int top, boolean labels, int labelY, int nameY, int goalY, int stampY, int bottom,
            int colW, List<String> hunterGoal, List<String> runnerGoal) {
    }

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

    /**
     * Step 1's layout drawn last frame (for the client tests): stage left, stage right, the seam's x halfway down the
     * contents, the hunters' and the runners' name centre x, and the compass frame shown.
     */
    float[] layout() {
        return layout.clone();
    }

    /** The seam's x at height {@code y}: through the stage's middle at its middle height, leaning right going up. */
    private static float seamX(Stage st, float y) {
        return st.x() + st.w() / 2.0F + (st.cy() - y) * (float) Math.tan(TILT);
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        String h = null;
        if (s.mouseIn(st.x(), st.y(), st.right(), st.bottom())) {
            h = s.mouseX() < seamX(st, s.mouseY()) ? "hunter" : "runner";
        }
        if (h != null && !h.equals(hover)) {
            Sfx.hover();
        }
        hover = h;
        halves(g, st);
        Rows r = rows(s.font(), st);
        int hunterCx = st.x() + st.w() / 4;
        int runnerCx = st.right() - st.w() / 4;
        side(s, g, r, "hunter", hunterCx, runnerCx, t);
        side(s, g, r, "runner", runnerCx, hunterCx, t);
        layout[0] = st.x();
        layout[1] = st.right();
        layout[2] = seamX(st, (r.top() + r.bottom()) / 2.0F);
        s.hit("sides", st.x(), st.y(), st.right(), st.bottom(), () -> {
            if (hover != null) {
                choose(s, hover, st);
            }
        });
    }

    /**
     * Rows for this stage, centred on its middle height (where the seam turns). The emblems are three pixels per texel
     * when the longer goal still fits below them, two otherwise; the goal lines are as many as the longer goal needs,
     * as far as the stage allows.
     */
    private static Rows rows(Font font, Stage st) {
        int slant = Math.round(st.h() / 2.0F * (float) Math.tan(TILT));
        int colW = st.w() / 2 - 2 * (MARGIN + slant);
        boolean labels = !IntroScreen.tr("console.team.hunter").equalsIgnoreCase("HUNTERS")
                || !IntroScreen.tr("console.team.runner").equalsIgnoreCase("RUNNERS");
        String hunter = IntroScreen.tr("intro.sides.hunter_goal");
        String runner = IntroScreen.tr("intro.sides.runner_goal");
        int need = Math.max(Ui.wrap(font, hunter, colW, 20).size(), Ui.wrap(font, runner, colW, 20).size());
        int k = need * 10 <= st.h() - 8 - fixedHeight(3, labels) ? 3 : 2;
        int lines = Math.max(1, Math.min(need, (st.h() - 8 - fixedHeight(k, labels)) / 10));
        int h = fixedHeight(k, labels) + lines * 10;
        int top = st.cy() - h / 2;
        int labelY = top + 16 * k + 6;
        int nameY = labels ? labelY + 11 : labelY;
        int goalY = nameY + 22;
        int stampY = goalY + lines * 10 + 4;
        return new Rows(k, top, labels, labelY, nameY, goalY, stampY, top + h, colW, balanced(font, hunter, colW, lines),
                balanced(font, runner, colW, lines));
    }

    /** Height of a column without its goal lines: emblem, gap, label and gap (if shown), name, gap, gap, stamp. */
    private static int fixedHeight(int k, boolean labels) {
        return 16 * k + 6 + (labels ? 8 + 3 : 0) + 16 + 6 + 4 + 12;
    }

    /**
     * {@code text} in as few lines of at most {@code max} pixels as it takes, wrapped at the narrowest width that still
     * keeps that many lines: the lines come out about as long as each other, with no word or character left alone on
     * the last one. For two lines or more the text is wider than {@code max}, so that width is at least half of it.
     */
    private static List<String> balanced(Font font, String text, int max, int maxLines) {
        int n = Ui.wrap(font, text, max, maxLines).size();
        if (n <= 1) {
            return Ui.wrap(font, text, max, maxLines);
        }
        int lo = max / 2;
        int hi = max;
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            if (Ui.wrap(font, text, mid, 20).size() <= n) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return Ui.wrap(font, text, hi, maxLines);
    }

    private int tint(String side) {
        int base = "hunter".equals(side) ? Ui.HUNT : Ui.RUN;
        float a = side.equals(chosen) ? 0.34F : chosen != null ? 0.07F : side.equals(hover) ? 0.26F : 0.14F;
        return Ui.alpha(base, a);
    }

    /** The two coloured fields: runners first, then the hunters' field rotated over it so the seam slants. */
    private void halves(GuiGraphicsExtractor g, Stage st) {
        g.enableScissor(st.x() + 1, st.y() + 1, st.right() - 1, st.bottom() - 1);
        int phase = Ui.reduce() ? 0 : (int) (Ui.now() / 110L);
        Ui.fill(g, st.x(), st.y(), st.right(), st.bottom(), tint("runner"));
        Ui.stripes(g, st.x(), st.y(), st.w(), st.h(), Ui.alpha(Ui.RUN, "runner".equals(hover) ? 0.08F : 0.04F),
                "runner".equals(hover) ? -phase : 0);
        g.pose().pushMatrix();
        g.pose().translate(st.x() + st.w() / 2.0F, st.cy());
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

    /**
     * One side's column centred on {@code cx}: emblem, micro label, name, goal and, once picked, the stamp. The two
     * columns slide in towards the seam, the hunters' from the left and the runners' from the right.
     */
    private void side(IntroScreen s, GuiGraphicsExtractor g, Rows r, String side, int cx, int otherCx, long t) {
        boolean hunter = "hunter".equals(side);
        int e = IntroScreen.enter(t, hunter ? 3 : 4, hunter ? -16 : 16);
        if (e == Integer.MIN_VALUE) {
            return;
        }
        cx += e;
        Font font = s.font();
        boolean lit = side.equals(hover) || side.equals(chosen);
        boolean other = !lit && (hover != null || chosen != null);
        int emblemCy = r.top() + 8 * r.k();
        if (hunter) {
            compass(s, g, cx, emblemCy, otherCx, r.k(), other);
        } else {
            hearts(g, cx, emblemCy, r.k(), other, "runner".equals(hover));
        }
        if (r.labels()) {
            String micro = hunter ? "HUNTERS" : "RUNNERS";
            Ui.spaced(g, font, micro, cx - Ui.spacedWidth(font, micro, 1) / 2, r.labelY(), other ? Ui.DIM : hunter ? Ui.HUNT : Ui.RUN, 1);
        }
        String name = IntroScreen.tr(hunter ? "console.team.hunter" : "console.team.runner");
        int k = Ui.scaleToFit(font, name, 2, r.colW());
        float nx = cx - font.width(name) * k / 2.0F;
        Ui.big(g, font, name, nx, r.nameY() + (2 - k) * 4, k, other ? Ui.MUTED : Ui.PAPER, lit);
        layout[hunter ? 3 : 4] = nx + font.width(name) * k / 2.0F;
        List<String> goal = hunter ? r.hunterGoal() : r.runnerGoal();
        int color = lit ? Ui.PAPER : other ? Ui.DIM : Ui.MUTED;
        for (int i = 0; i < goal.size(); i++) {
            Ui.textCentered(g, font, goal.get(i), cx, r.goalY() + i * 10, color, false);
        }
        if (side.equals(chosen)) {
            stamp(s, g, cx, r.stampY());
        }
    }

    /** The hunters' compass: at the runners' hearts, or at the mouse while it is over the runners. */
    private void compass(IntroScreen s, GuiGraphicsExtractor g, int cx, int cy, int runnerCx, int k, boolean dim) {
        double angle = "runner".equals(hover) ? Math.atan2(s.mouseY() - cy, s.mouseX() - cx) : Math.atan2(0, runnerCx - cx);
        layout[5] = IntroDraw.compassFrame(angle);
        IntroDraw.compass(g, cx, cy, k, angle, dim ? DIMMED : 0xFFFFFFFF);
    }

    /**
     * The runners' three lives, drawn as the game draws hearts (eight texels apart, outlines shared). Under the mouse
     * they hop one after another.
     */
    private static void hearts(GuiGraphicsExtractor g, int cx, int cy, int k, boolean dim, boolean hop) {
        int size = 9 * k;
        int x0 = cx - (16 * k + size) / 2;
        int lifted = hop && !Ui.reduce() ? (int) (Ui.now() / 90L % 8) : -1;
        int color = dim ? DIMMED : 0xFFFFFFFF;
        for (int i = 0; i < 3; i++) {
            int x = x0 + i * 8 * k;
            int y = cy - size / 2 - (i == lifted ? k : 0);
            Ui.image(g, HEART_BACK, x, y, size, size, color);
            Ui.image(g, HEART, x, y, size, size, color);
        }
    }

    /** "Chosen" under the picked side's goal: a lime slab landing at its largest and dropping back in steps. */
    private void stamp(IntroScreen s, GuiGraphicsExtractor g, int cx, int y) {
        Font font = s.font();
        String label = IntroScreen.tr("intro.sides.chosen");
        int sw = font.width(label) + 14;
        int sx = cx - sw / 2;
        float pop = Ui.pop(Ui.now() - chosenAt, Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(cx, y + 6);
        g.pose().scale(pop, pop);
        g.pose().translate(-cx, -(y + 6));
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
