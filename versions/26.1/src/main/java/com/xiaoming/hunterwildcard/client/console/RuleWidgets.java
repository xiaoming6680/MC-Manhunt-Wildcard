package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.config.ModConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Controls and helpers shared by the parts of the rules page ({@link RulesPage}, {@link LivesRow}, {@link ReachBlock},
 * {@link PaceSection}), ported from the prototype's {@code bigNum}, {@code miniNum}, {@code miniArrows},
 * {@code stepper} and {@code segmented}.
 *
 * <p>Number rules are drawn by the page itself in large (2×) or small type and typed in place through the console's
 * editing API ({@link ConsoleScreen#beginEdit}); ▲▼ and [−]/[+] step them. A change kicks the new value in from the
 * direction of change with one inverted frame; a step past a limit shakes the block instead. The segmented switch
 * slides its selected plate fast-then-slow, inverted the frame it starts.</p>
 *
 * <p>Also here: who may edit what ({@link #locked}, {@link #guard}), change dots, tooltips and eased positions.</p>
 */
final class RuleWidgets {
    static final float FR = Ui.FRAME_MS;
    static final long NEVER = -100_000L;
    static final int HOVER_PLATE = 0xFF2C2C38;

    /** A number rule: limits, how it is shown and typed, and where it lives in the draft. */
    record Field(String key, boolean time, int min, ToIntFunction<ModConfig> maxOf, ToIntFunction<ModConfig> get, IntConsumer set) {
        Field(String key, boolean time, int min, int max, ToIntFunction<ModConfig> get, IntConsumer set) {
            this(key, time, min, c -> max, get, set);
        }

        /** The upper limit, which for some rules depends on another setting of the draft. */
        int max() {
            return maxOf.applyAsInt(RulesDraft.d());
        }

        int value() {
            return get.applyAsInt(RulesDraft.d());
        }

        String format(int v) {
            return time ? Ui.mmss(v) : String.valueOf(v);
        }

        ConsoleScreen.NumSpec spec() {
            return new ConsoleScreen.NumSpec(tr("console.rules.field." + key), time, null, min, max());
        }
    }

    static final Map<String, Field> FIELDS = Map.of(
            "surviveTime", new Field("surviveTime", true, 60, 7200, c -> c.surviveTimeSeconds, v -> RulesDraft.d().surviveTimeSeconds = v),
            "itemN", new Field("itemN", false, 1, 2304, c -> c.targetItemCount, v -> RulesDraft.d().targetItemCount = v),
            "reachDist", new Field("reachDist", false, 200, 5000, c -> c.reachDistance, v -> RulesDraft.d().reachDistance = v),
            "killTarget", new Field("killTarget", false, 1, 999, c -> c.hunterRunnerKillTarget, v -> RulesDraft.d().hunterRunnerKillTarget = v),
            "runnerLives", new Field("runnerLives", false, 1, 99, RulesDraft::runnerLives, RulesDraft::setRunnerLives),
            "hunterLives", new Field("hunterLives", false, 1, 99, RulesDraft::hunterLives, RulesDraft::setHunterLives),
            "preparing", new Field("preparing", true, 10, 600, c -> c.preparingSeconds, v -> RulesDraft.d().preparingSeconds = v),
            // No farther than the join radius: whoever starts a fight must be in it.
            "encounterTrigger", new Field("encounterTrigger", false, 4, c -> c.encounterJoinRadiusBlocks, c -> c.encounterTriggerBlocks,
                    v -> RulesDraft.d().encounterTriggerBlocks = v));

    /** A position that settles fast-then-slow towards its target (selection plates and bars). */
    private static final class Ease {
        float pos;
        long at;
    }

    final ConsoleScreen c;
    private final Map<String, Ease> eases = new HashMap<>();
    private final Map<String, Integer> kickDir = new HashMap<>();

    RuleWidgets(ConsoleScreen c) {
        this.c = c;
    }

    static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }

    // ---------------------------------------------------------------- locking, dots, tooltips, eases

    static boolean locked(String key) {
        return !ConsoleScreen.op() || (ConsoleScreen.inGame() && RulesDraft.ROUND_ONLY.contains(key));
    }

    /** True when {@code key} may be edited now; otherwise states why and shakes {@code shakeKey}. */
    boolean guard(String key, String shakeKey) {
        String message = !ConsoleScreen.op() ? tr("console.rules.op_only")
                : ConsoleScreen.inGame() && RulesDraft.ROUND_ONLY.contains(key) ? tr("console.rules.round_locked") : null;
        if (message == null) {
            return true;
        }
        c.status(message, Ui.MAG);
        c.shake(shakeKey);
        return false;
    }

    void changeDot(GuiGraphicsExtractor g, String key, int x, int y) {
        changeDot(g, RulesDraft.changed(key), x, y);
    }

    void changeDot(GuiGraphicsExtractor g, boolean changed, int x, int y) {
        if (changed) {
            Ui.fill(g, x, y, x + 3, y + 3, c.acc(Ui.LIME));
        }
    }

    float ease(String key, float target, double k) {
        long now = c.t();
        Ease e = eases.get(key);
        if (e == null || Ui.reduce()) {
            e = new Ease();
            e.pos = target;
            e.at = now;
            eases.put(key, e);
            return target;
        }
        e.pos += (float) ((target - e.pos) * (1 - Math.pow(k, (now - e.at) / FR)));
        e.at = now;
        return e.pos;
    }

    /** Entering the page puts every selection plate and bar straight at its place. */
    void resetEases() {
        eases.clear();
    }

    int maxWidth(String... texts) {
        int w = 0;
        for (String s : texts) {
            w = Math.max(w, c.font().width(s));
        }
        return w;
    }

    /** Tooltip at the mouse; each line wrapped to {@code width} pixels (by character for Chinese, by word otherwise). */
    void tip(int width, String... lines) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            out.addAll(wrap(line, width, 4));
        }
        c.tip(out, c.mx() + 8, c.my() + 10);
    }

    private List<String> wrap(String s, int max, int maxLines) {
        Font font = c.font();
        if (s.chars().anyMatch(ch -> ch >= 0x2E80)) {
            return Ui.wrap(font, s, max, maxLines);
        }
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || font.width(next) <= max) {
                line = next;
            } else {
                lines.add(line);
                line = word;
            }
        }
        if (!line.isEmpty()) {
            lines.add(line);
        }
        if (lines.size() > maxLines) {
            String rest = String.join(" ", lines.subList(maxLines - 1, lines.size()));
            lines = new ArrayList<>(lines.subList(0, maxLines - 1));
            lines.add(rest);
        }
        lines.replaceAll(l -> Ui.fit(font, l, max));
        return lines;
    }

    // ---------------------------------------------------------------- number rules

    /** The text a number shows: what is being typed while it is edited, its formatted value otherwise. */
    private static String shown(Field f, String buffer) {
        return buffer != null ? buffer : f.format(f.value());
    }

    /** Width of a large number as drawn now (it follows what is typed). */
    int numWidth(String key) {
        return Math.max(c.font().width(shown(FIELDS.get(key), c.editBuffer(key))) * 2, 12);
    }

    private void kick(String key, int dir) {
        c.kick(key, dir);
        kickDir.put(key, dir > 0 ? 1 : -1);
    }

    /** Click area of a number drawn in place: starts typing; a locked number refuses with a status message instead. */
    private void editTarget(String key, int x1, int y1, int x2, int y2, String shakeKey, IntConsumer set) {
        Field f = FIELDS.get(key);
        int v = f.value();
        c.hit("num:" + key, x1, y1, x2, y2, () -> {
            if (guard(key, shakeKey)) {
                c.beginEdit(key, f.spec(), v, set);
            }
        });
    }

    /** Large number (2× type) with ▲▼ on its right; click the digits to type a value in place. */
    int bigNum(GuiGraphicsExtractor g, String key, int x, int y, int col, int step) {
        Font font = c.font();
        Field f = FIELDS.get(key);
        boolean off = locked(key);
        String buffer = c.editBuffer(key);
        boolean editing = buffer != null;
        String s = shown(f, buffer);
        int w = Math.max(font.width(s) * 2, 12);
        long kd = c.t() - c.markT("kick:" + key);
        int koff = kd < 3 * FR && !Ui.reduce() ? Math.round(Ui.steps(kd, 1, 4, 2, 0)) * kickDir.getOrDefault(key, 1) : 0;
        boolean kinv = Ui.first(kd);
        if (editing) {
            Ui.plate(g, x - 2, y - 2, w + 4, 20, Ui.INK, 2);
            Ui.frame(g, x - 2, y - 2, w + 4, 20, c.editError(key) != null ? Ui.MAG : c.acc(Ui.LIME));
            if (c.editFresh(key) && !s.isEmpty()) {
                Ui.fill(g, x - 1, y - 1, x + w + 1, y + 17, Ui.alpha(Ui.LIME, 0.35F));
            }
        } else if (kinv) {
            Ui.plate(g, x - 2, y - 2, w + 4, 20, col, 2);
        } else if (!off && c.mouseIn(x - 2, y - 2, x + w + 2, y + 18)) {
            Ui.fill(g, x, y + 17, x + w, y + 18, Ui.alpha(col, 0.6F));
        }
        g.enableScissor(x - 2, y - 2, x + w + 2, y + 18);
        Ui.big(g, font, s, x, y + koff, 2, editing ? Ui.PAPER : kinv ? Ui.INK : col, !editing && !kinv);
        g.disableScissor();
        if (editing && (c.t() / 500) % 2 == 0) {
            Ui.fill(g, x + w + 1, y, x + w + 2, y + 16, Ui.LIME);
        }
        editTarget(key, x - 2, y - 2, x + w + 2, y + 18, "big:" + key, f.set());
        int ax = x + w + 4;
        for (int sign : new int[]{-1, 1}) {
            int ay = sign < 0 ? y + 9 : y + 1;
            boolean hov = !off && c.mouseIn(ax - 1, ay - 1, ax + 8, ay + 7);
            boolean pressed = c.t() - c.markT("btn:" + key + sign) < 2 * FR;
            int color = pressed ? Ui.PAPER : hov ? c.acc(Ui.LIME) : off ? Ui.DIM : Ui.MUTED;
            for (int r = 0; r < 3; r++) {
                int yy = sign > 0 ? ay + 1 + r : ay + 3 - r;
                Ui.fill(g, ax + 3 - r, yy, ax + 4 + r, yy + 1, color);
            }
            c.hit(ax - 1, ay - 1, ax + 8, ay + 7,
                    () -> step(key, sign, step, "big:" + key, () -> c.fxRing(x - 2, y - 2, w + 4, 20, Ui.MAG, 0), f.set()));
        }
        return w + 13;
    }

    /** Small number (1× type) for the target distance and many lives; click to type a value in place. */
    int miniNum(GuiGraphicsExtractor g, String key, int x, int y, int col, IntConsumer set) {
        Font font = c.font();
        Field f = FIELDS.get(key);
        boolean off = locked(key);
        String buffer = c.editBuffer(key);
        boolean editing = buffer != null;
        String s = shown(f, buffer);
        int w = Math.max(font.width(s), 6);
        long kd = c.t() - c.markT("kick:" + key);
        int koff = kd < 3 * FR && !Ui.reduce() ? Math.round(Ui.steps(kd, 1, 2, 1, 0)) * kickDir.getOrDefault(key, 1) : 0;
        boolean kinv = Ui.first(kd);
        if (editing) {
            Ui.plate(g, x - 2, y - 2, w + 4, 11, Ui.INK, 1);
            Ui.frame(g, x - 2, y - 2, w + 4, 11, c.editError(key) != null ? Ui.MAG : c.acc(Ui.LIME));
            if (c.editFresh(key) && !s.isEmpty()) {
                Ui.fill(g, x - 1, y - 1, x + w + 1, y + 8, Ui.alpha(Ui.LIME, 0.35F));
            }
        } else if (kinv) {
            Ui.plate(g, x - 1, y - 1, w + 2, 10, col, 1);
        } else if (!off && c.mouseIn(x - 1, y - 1, x + w + 1, y + 9)) {
            Ui.fill(g, x, y + 8, x + w, y + 9, Ui.alpha(col, 0.6F));
        }
        g.enableScissor(x - 1, y - 1, x + w + 1, y + 9);
        Ui.text(g, font, s, x, y + koff, editing ? Ui.PAPER : kinv ? Ui.INK : col, !editing && !kinv);
        g.disableScissor();
        if (editing && (c.t() / 500) % 2 == 0) {
            Ui.fill(g, x + w + 1, y, x + w + 2, y + 8, Ui.LIME);
        }
        editTarget(key, x - 1, y - 1, x + w + 1, y + 9, "mini:" + key, set);
        return w;
    }

    /** Small ▲▼ stacked into 9 pixels. */
    void miniArrows(GuiGraphicsExtractor g, String key, int ax, int y, int step, IntConsumer set) {
        boolean off = locked(key);
        for (int sign : new int[]{1, -1}) {
            int ay = sign > 0 ? y : y + 5;
            int h1 = sign > 0 ? y - 1 : y + 4;
            int h2 = sign > 0 ? y + 4 : y + 10;
            boolean hov = !off && c.mouseIn(ax - 1, h1, ax + 6, h2);
            boolean pressed = c.t() - c.markT("btn:" + key + sign) < 2 * FR;
            int color = pressed ? Ui.PAPER : hov ? c.acc(Ui.LIME) : off ? Ui.DIM : Ui.MUTED;
            for (int r = 0; r < 3; r++) {
                int yy = sign > 0 ? ay + r : ay + 2 - r;
                Ui.fill(g, ax + 2 - r, yy, ax + 3 + r, yy + 1, color);
            }
            c.hit(ax - 1, h1, ax + 6, h2, () -> step(key, sign, step, "mini:" + key, null, set));
        }
    }

    /** One step of a number rule; at a limit the block shakes (and {@code denyFx} runs) instead. */
    private void step(String key, int sign, int amount, String shakeKey, Runnable denyFx, IntConsumer set) {
        if (!guard(key, shakeKey)) {
            return;
        }
        Field f = FIELDS.get(key);
        int v = f.value();
        int nv = Math.max(f.min(), Math.min(f.max(), v + sign * amount));
        c.mark("btn:" + key + sign);
        if (nv == v) {
            c.shake(shakeKey);
            if (denyFx != null) {
                denyFx.run();
            }
            Sfx.play(Sfx.DENY, 0.4F);
            return;
        }
        set.accept(nv);
        kick(key, sign);
        Sfx.play(Sfx.CLICK, 0.45F);
    }

    /** [−] number box (click to type) [+]; the box is the console's own and nudges in the direction of change. */
    int stepper(GuiGraphicsExtractor g, String key, int x0, int y, int vw, int amount) {
        Field f = FIELDS.get(key);
        boolean off = locked(key);
        int x = x0 + c.shakeX("num:" + key);
        stepButton(g, key, x, y, -1, off, amount, x, vw);
        c.numBox(g, key, x + 12, y, vw, 12, f.spec(), f.value(), off, false, f.set());
        stepButton(g, key, x + 13 + vw, y, 1, off, amount, x, vw);
        if (off) {
            c.hit(x + 12, y, x + 12 + vw, y + 12, () -> guard(key, "num:" + key));
        }
        return 24 + vw + 1;
    }

    private void stepButton(GuiGraphicsExtractor g, String key, int bx, int y, int sign, boolean off, int amount, int sx, int vw) {
        boolean hov = !off && c.mouseIn(bx, y, bx + 11, y + 12);
        boolean pressed = c.t() - c.markT("btn:" + key + sign) < 2 * FR;
        int color = pressed || hov ? Ui.INK : off ? Ui.DIM : Ui.PAPER;
        int by = y + (pressed ? 1 : 0);
        Ui.plate(g, bx, by, 11, 12, pressed ? Ui.PAPER : hov ? c.acc(Ui.LIME) : Ui.PANEL2, 1);
        Ui.fill(g, bx + 3, by + 6, bx + 8, by + 7, color);
        if (sign > 0) {
            Ui.fill(g, bx + 5, by + 4, bx + 6, by + 9, color);
        }
        c.hit(bx, y, bx + 11, y + 12,
                () -> step(key, sign, amount, "num:" + key, () -> c.fxRing(sx + 12, y, vw, 12, Ui.MAG, 0), FIELDS.get(key).set()));
    }

    // ---------------------------------------------------------------- segmented switch

    /** True when the labels of {@code opts} fit side by side in {@code w}, each with its padding. */
    boolean labelsFit(String[][] opts, int w) {
        int sum = 0;
        for (String[] o : opts) {
            sum += c.font().width(o[1]) + 6;
        }
        return sum <= w;
    }

    /**
     * The options as a switch {@code w} wide shows them: an option may carry a shorter label third ({@code {value,
     * label, short}}), used by every option when the full labels do not fit side by side.
     */
    private String[][] shownLabels(String[][] opts, int w) {
        boolean shorter = false;
        for (String[] o : opts) {
            shorter |= o.length > 2;
        }
        if (!shorter || labelsFit(opts, w)) {
            return opts;
        }
        String[][] out = new String[opts.length][];
        for (int i = 0; i < opts.length; i++) {
            out[i] = new String[]{opts[i][0], opts[i].length > 2 ? opts[i][2] : opts[i][1]};
        }
        return out;
    }

    /** Width of a segmented switch: the prototype's {@code base}, wider (up to {@code room}) only when labels need it. */
    int segWidth(String[][] opts, int base, int room) {
        int need = 0;
        for (String[] o : opts) {
            need = Math.max(need, c.font().width(o[1]) + 6);
        }
        return Math.max(base, Math.min(need * opts.length, room));
    }

    /**
     * Segmented switch: the selected plate slides fast-then-slow to its new place, inverted the frame it starts. The
     * segments share the width equally, or in proportion to their labels when an equal share would cut one; options
     * with a short label show it when the full labels do not fit.
     */
    void segmented(GuiGraphicsExtractor g, String key, int x0, int y, int w, int h, String[][] full, Consumer<String> set) {
        Font font = c.font();
        String[][] opts = shownLabels(full, w);
        boolean off = locked(key);
        int n = opts.length;
        int[] sx = segEdges(font, opts, w);
        int x = x0 + c.shakeX("seg:" + key);
        String value = String.valueOf(RulesDraft.value(key));
        int ti = -1;
        for (int i = 0; i < n; i++) {
            if (opts[i][0].equals(value)) {
                ti = i;
            }
        }
        // A hand-written pace (CUSTOM) matches no segment: nothing is selected.
        float pos = ti >= 0 ? ease("seg:" + key, ti, 0.55) : -10;
        for (int i = 0; i < n; i++) {
            int bx = x + sx[i];
            int sw = sx[i + 1] - sx[i];
            boolean hov = !off && i != ti && c.mouseIn(bx, y, bx + sw - 1, y + h);
            Ui.plate(g, bx, y, sw - 1, h, hov ? HOVER_PLATE : Ui.PANEL2, i == 0 ? 2 : 0);
        }
        if (ti >= 0) {
            // Between two segments the plate's place and width move from the one to the other.
            int from = Math.clamp((int) Math.floor(pos), 0, n - 1);
            int to = Math.min(n - 1, from + 1);
            float f = Math.clamp(pos - from, 0.0F, 1.0F);
            int bx = Math.round(x + sx[from] + f * (sx[to] - sx[from]));
            int bw = Math.round(sx[from + 1] - sx[from] + f * ((sx[to + 1] - sx[to]) - (sx[from + 1] - sx[from])));
            boolean inv = Ui.first(c.t() - c.markT("seg:" + key));
            Ui.plate(g, bx, y, bw - 1, h, inv ? Ui.PAPER : off ? Ui.MUTED : c.acc(Ui.LIME), 2);
        }
        int selected = ti;
        for (int i = 0; i < n; i++) {
            int cx = x + sx[i];
            int sw = sx[i + 1] - sx[i];
            boolean under = ti >= 0 && Math.abs(pos - i) < 0.5F;
            Ui.textCentered(g, font, Ui.fit(font, opts[i][1], sw - 4), cx + (sw - 1) / 2, y + (h - 8) / 2,
                    under ? Ui.INK : off ? Ui.DIM : Ui.PAPER, false);
            int index = i;
            String v = opts[i][0];
            c.hit(cx, y, cx + sw - 1, y + h, () -> {
                if (!guard(key, "seg:" + key) || index == selected) {
                    return;
                }
                set.accept(v);
                c.mark("seg:" + key);
                Sfx.play(Sfx.CLICK, 0.5F);
            });
        }
    }

    /**
     * The left edge of each segment of a switch {@code w} wide, and its right edge last: equal shares, or, when an equal
     * share would cut a label and the labels fit together, each label's width plus an equal part of the room left.
     */
    private static int[] segEdges(Font font, String[][] opts, int w) {
        int n = opts.length;
        int[] need = new int[n];
        int sum = 0;
        boolean cut = false;
        for (int i = 0; i < n; i++) {
            need[i] = font.width(opts[i][1]) + 6;
            sum += need[i];
            cut |= need[i] - 2 > w / n;
        }
        boolean shared = cut && sum <= w;
        int[] edges = new int[n + 1];
        for (int i = 0; i < n; i++) {
            edges[i + 1] = edges[i] + (shared ? need[i] + (w - sum) / n : w / n);
        }
        return edges;
    }
}
