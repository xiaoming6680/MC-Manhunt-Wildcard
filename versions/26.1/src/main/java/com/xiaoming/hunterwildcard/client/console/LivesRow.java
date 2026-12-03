package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FR;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.NEVER;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.tr;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Runner lives on the rules page (prototype {@code livesRow}, {@code heartSlots}, {@code livesStep}): five heart slots
 * for 1–5 lives, where clicking the n-th heart sets n lives, and ▲▼ for one more or less. More lives light one heart
 * after another and pop; fewer lives break from the right, one heart every two frames, and shake the row. Past five
 * the hearts gather into one heart with a count in three steps, and spread back out when the count drops to five.
 *
 * <p>With the kill-count hunter goal runners respawn without limit: the row then shows one heart and "unlimited"
 * and refuses edits.</p>
 */
final class LivesRow {
    private static final String KEY = "runnerLives";

    /** The five hearts gathering into one (dir 1) or spreading back out (dir -1). */
    private record Merge(long at, int dir, int from) {
    }

    private final ConsoleScreen c;
    private final RuleWidgets widgets;
    private final Map<String, Long> heartAt = new HashMap<>();
    private final int[] heartPalette = new int[128];
    private Merge merge;
    private int[] heartXY;

    LivesRow(RuleWidgets widgets) {
        this.widgets = widgets;
        this.c = widgets.c;
    }

    private void heart2(GuiGraphicsExtractor g, int x, int y, int color) {
        heartPalette['#'] = color;
        Ui.bitmap(g, Icons.HEART, x, y, heartPalette, 2);
    }

    /** The row: label at {@code x + 6}, hearts at {@code x + 6 + labelCol}, {@code w} the column width. */
    void render(GuiGraphicsExtractor g, int x, int y, int w, int labelCol) {
        Font font = c.font();
        int v = RulesDraft.runnerLives(RulesDraft.d());
        int hx = x + 6 + labelCol;
        Ui.text(g, font, tr("console.rules.label.lives"), x + 6, y + 2, Ui.MUTED, false);
        widgets.changeDot(g, KEY, x + 2, y + 5);
        if (v == 0) {
            unlimited(g, hx, y);
            return;
        }
        IntConsumer set = nv -> step(nv, RulesDraft.runnerLives(RulesDraft.d()));
        Merge lm = merge;
        long md = lm == null ? Long.MAX_VALUE / 2 : c.t() - lm.at();
        if (lm != null && md < 3 * FR && !Ui.reduce()) {
            mergeFrame(g, hx, y, lm, md);
            return;
        }
        if (v > 5) {
            gathered(g, x, y, w, hx + c.shakeX("mini:" + KEY), v, lm, set);
            return;
        }
        heartSlots(g, hx, y, 5, v);
        int ax = hx + 81;
        widgets.miniArrows(g, KEY, ax, y + 1, 1, set);
        String cap = v == 1 ? tr("console.rules.no_respawn") : tr("console.rules.lives_count", v);
        if (ax + 10 + font.width(cap) <= x + w - 4) {
            Ui.text(g, font, cap, ax + 10, y + 2, v == 1 ? Ui.MAG : Ui.PAPER, false);
        }
    }

    /** One frame of gathering or spreading; before it starts (a preset's delay) the old state stays. */
    private void mergeFrame(GuiGraphicsExtractor g, int hx, int y, Merge lm, long md) {
        if (md < 0) {
            if (lm.dir() < 0) {
                heart2(g, hx, y, Ui.HEART);
                Ui.text(g, c.font(), "×" + lm.from(), hx + 17, y + 2, Ui.PAPER, true);
            } else {
                for (int i = 0; i < 5; i++) {
                    heart2(g, hx + i * 16, y, i < lm.from() ? Ui.HEART : Ui.alpha(Ui.PAPER, 0.14F));
                }
            }
            return;
        }
        // Share of the way each heart has travelled from its slot towards the first one, in three steps.
        float f = lm.dir() > 0 ? Ui.steps(md, 1, 0.45F, 0.85F, 1.0F) : Ui.steps(md, 1, 0.55F, 0.15F, 0.0F);
        for (int i = 4; i >= 0; i--) {
            heart2(g, Math.round(hx + i * 16 * (1 - f)), y, Ui.HEART);
        }
    }

    /** More than five lives: one heart (popped and inverted when it has just gathered), "×", the count and ▲▼. */
    private void gathered(GuiGraphicsExtractor g, int x, int y, int w, int hx, int v, Merge lm, IntConsumer set) {
        Font font = c.font();
        long at = lm != null && lm.dir() > 0 ? lm.at() + (long) (3 * FR) : NEVER;
        float kk = Ui.pop(c.t() - at, Ui.POP_BIG);
        boolean inv = Ui.first(c.t() - at);
        g.pose().pushMatrix();
        g.pose().translate(hx + 7, y + 6);
        g.pose().scale(kk, kk);
        g.pose().translate(-7, -6);
        heart2(g, 0, 0, inv ? Ui.PAPER : Ui.HEART);
        g.pose().popMatrix();
        Ui.text(g, font, "×", hx + 17, y + 2, Ui.MUTED, false);
        int nx = hx + 17 + font.width("×") + 2;
        int nw = widgets.miniNum(g, KEY, nx, y + 2, Ui.PAPER, set);
        int ax = nx + nw + 3;
        widgets.miniArrows(g, KEY, ax, y + 1, 1, set);
        String unit = tr("console.rules.lives_unit");
        if (ax + 10 + font.width(unit) <= x + w - 4) {
            Ui.text(g, font, unit, ax + 10, y + 2, Ui.MUTED, false);
        }
        if (c.mouseIn(hx, y - 1, ax + 7, y + 13)) {
            widgets.tip(240, tr("console.rules.lives_n", v), tr("console.rules.lives_rule", RulesDraft.d().runnerRespawnSeconds));
        }
    }

    /** Kill-count hunter goal: runners respawn without limit, so their lives cannot be set. */
    private void unlimited(GuiGraphicsExtractor g, int x0, int y) {
        Font font = c.font();
        int x = x0 + c.shakeX("hearts:" + KEY);
        heart2(g, x, y, RuleWidgets.locked(KEY) ? Ui.alpha(Ui.HEART, 0.45F) : Ui.HEART);
        String label = tr("console.rules.lives_unlimited");
        Ui.text(g, font, label, x + 17, y + 2, Ui.PAPER, false);
        int x2 = x0 + 17 + font.width(label);
        if (c.mouseIn(x0, y - 1, x2, y + 13)) {
            widgets.tip(240, tr("console.rules.lives_unlimited_tip"));
        }
        c.hit(x0, y - 1, x2, y + 13, () -> {
            if (widgets.guard(KEY, "hearts:" + KEY)) {
                c.status(tr("console.rules.lives_unlimited_locked"), Ui.MAG);
                c.shake("hearts:" + KEY);
            }
        });
    }

    /** Heart slots: more lives light one by one and pop; fewer lives break from the right, one heart every two frames. */
    private void heartSlots(GuiGraphicsExtractor g, int x0, int y, int max, int v) {
        boolean off = RuleWidgets.locked(KEY);
        int x = x0 + c.shakeX("hearts:" + KEY);
        int hovI = -1;
        for (int i = 0; i < max; i++) {
            if (!off && c.mouseIn(x + i * 16 - 1, y - 1, x + i * 16 + 15, y + 13)) {
                hovI = i;
            }
        }
        heartXY = new int[]{x, y};
        long now = c.t();
        for (int i = 0; i < max; i++) {
            int hx = x + i * 16;
            Long at = heartAt.get(KEY + i);
            boolean lit = i < v;
            long d = at == null ? Long.MAX_VALUE / 2 : now - at;
            boolean pending = d < 0;
            boolean on = pending != lit;
            boolean pre = hovI >= 0 && i <= hovI && !on;
            int color = on ? (off ? Ui.alpha(Ui.HEART, 0.45F) : Ui.first(d) ? Ui.PAPER : Ui.HEART)
                    : pre ? Ui.alpha(Ui.HEART, 0.45F) : Ui.alpha(Ui.PAPER, 0.14F);
            float kk = lit && !pending ? Ui.pop(d, i == v - 1 ? Ui.POP_BIG : Ui.POP) : 1.0F;
            g.pose().pushMatrix();
            g.pose().translate(hx + 7, y + 6);
            g.pose().scale(kk, kk);
            g.pose().translate(-7, -6);
            heart2(g, 0, 0, color);
            g.pose().popMatrix();
            int lives = i + 1;
            c.hit(hx - 1, y - 1, hx + 15, y + 13, () -> pickHearts(lives, x, y));
        }
        if (hovI >= 0 || c.mouseIn(x, y, x + max * 16, y + 12)) {
            String first = hovI >= 0 ? tr("console.rules.lives_set", hovI + 1) : tr("console.rules.lives_n", v);
            String second = hovI == 0 || (hovI < 0 && v == 1) ? tr("console.rules.one_life")
                    : tr("console.rules.lives_rule", RulesDraft.d().runnerRespawnSeconds);
            widgets.tip(240, first, second);
        }
    }

    private void pickHearts(int nv, int x, int y) {
        if (!widgets.guard(KEY, "hearts:" + KEY)) {
            return;
        }
        int v = RulesDraft.runnerLives(RulesDraft.d());
        if (v == nv) {
            return;
        }
        RulesDraft.setRunnerLives(nv);
        long now = c.t();
        if (nv > v) {
            for (int j = v; j < nv; j++) {
                heartAt.put(KEY + j, now + (long) ((j - v) * 2 * FR));
            }
            Sfx.play(Sfx.BLIP, 0.5F);
        } else {
            for (int j = v - 1; j >= nv; j--) {
                long delay = (long) ((v - 1 - j) * 2 * FR);
                heartAt.put(KEY + j, now + delay);
                c.heartBurst(x + j * 16 + 7, y + 6, delay);
            }
            c.shake("hearts:" + KEY);
            Sfx.play(Sfx.DENY, 0.45F);
        }
    }

    /** One life up or down with ▲▼ (or typed): crossing five gathers the hearts into one, or spreads them back out. */
    private void step(int nv, int v) {
        RulesDraft.setRunnerLives(nv);
        long now = c.t();
        if (v <= 5 && nv > 5) {
            merge = new Merge(now, 1, v);
        } else if (v > 5 && nv <= 5) {
            merge = new Merge(now, -1, v);
            for (int j = 0; j < 5; j++) {
                heartAt.put(KEY + j, now + (long) (3 * FR));
            }
        } else if (nv <= 5) {
            if (nv > v) {
                heartAt.put(KEY + v, now);
            } else {
                heartAt.put(KEY + nv, now);
                if (heartXY != null) {
                    c.heartBurst(heartXY[0] + nv * 16 + 7, heartXY[1] + 6, 0);
                }
                c.shake("hearts:" + KEY);
            }
        }
    }

    /** A preset changed the lives from {@code a} to {@code b}: relight, break or gather the hearts after {@code delay}. */
    void presetChange(int a, int b, long now, long delay) {
        if (a == 0 || b == 0) {
            return;
        }
        if ((a > 5) != (b > 5)) {
            merge = new Merge(now + delay, b > 5 ? 1 : -1, a);
            for (int j = 0; j < Math.min(5, b); j++) {
                heartAt.put(KEY + j, now + delay + (long) (3 * FR));
            }
        } else if (b <= 5) {
            for (int j = 0; j < b; j++) {
                heartAt.put(KEY + j, now + delay + (long) (j * FR));
            }
            for (int j = a - 1, n = 0; j >= b; j--, n++) {
                long d = delay + (long) (n * 2 * FR);
                heartAt.put(KEY + j, now + d);
                if (heartXY != null) {
                    c.heartBurst(heartXY[0] + j * 16 + 7, heartXY[1] + 6, d);
                }
            }
        }
    }
}
