package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.ConsoleScreen.op;
import static com.xiaoming.hunterwildcard.client.console.ConsoleScreen.tr;

import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The console's shared widgets that every page draws the same way: page header, panel, buttons (including the
 * press-and-hold danger button), text links, on/off switches, sliders, scroll bars and the draft bar of the rules and
 * wildcard pages. Also holds the state these widgets keep between frames: the button being held, the slider being
 * dragged and where each switch knob started sliding.
 *
 * <p>{@link ConsoleScreen} delegates its widget methods here, runs a held button's action once it has been held long
 * enough ({@link #fireHeld}) and passes mouse drags and releases on ({@link #dragTo}, {@link #release}).</p>
 */
final class ConsoleWidgets {
    private static final long HOLD_MS = 900L;
    private static final int TOGGLE_HOVER = 0xFF2C2C38;
    private static final int TOGGLE_W = 20;

    /** The danger button being held: its hit id and the action to run once held long enough. */
    private record Hold(String id, Runnable action) {
    }

    private final ConsoleScreen c;
    private final Map<String, long[]> knobs = new HashMap<>();
    private Hold holding;
    private long holdAt;
    private String drag;
    private int dragX1;
    private int dragX2;
    private IntConsumer dragSet;
    private int dragMin;
    private int dragMax;

    ConsoleWidgets(ConsoleScreen c) {
        this.c = c;
    }

    void pageHeader(GuiGraphicsExtractor g, String num, String title, String micro, String right, int rightColor) {
        pageHeader(g, num, title, micro, right, rightColor, 0);
    }

    /**
     * {@code reserve}: pixels kept free at the right end for a control of the page's own; the note on the right ends
     * left of them, and is left out when it would run into the title.
     */
    void pageHeader(GuiGraphicsExtractor g, String num, String title, String micro, String right, int rightColor, int reserve) {
        ConsoleScreen.Enter e = c.enter(0);
        if (!e.vis()) {
            return;
        }
        Font font = c.font();
        int x = c.cx0() + e.dx();
        int y = 14;
        Ui.text(g, font, num, x, y, c.acc("00".equals(num) ? Ui.MAG : Ui.LIME), false);
        Ui.text(g, font, title, x + 14, y, Ui.PAPER, true);
        int microX = x + 14 + font.width(title) + 8;
        int rightEnd = c.cx0() + c.cw() - reserve;
        boolean showRight = right != null && rightEnd - font.width(right) >= microX;
        int limit = showRight ? rightEnd - font.width(right) - 8 : rightEnd;
        if (microX + Ui.spacedWidth(font, micro, 1) <= limit) {
            Ui.spaced(g, font, micro, microX, y, Ui.DIM, 1);
        }
        if (showRight) {
            Ui.textRight(g, font, right, rightEnd, y, rightColor, false);
        }
        Ui.fill(g, x, y + 11, x + c.cw(), y + 12, Ui.alpha(Ui.PAPER, 0.12F));
    }

    void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
        Ui.plate(g, x, y, w, h, Ui.PANEL, 4);
        Ui.fill(g, x, y, x + w - 4, y + 1, Ui.alpha(Ui.PAPER, 0.07F));
        if (accent != 0) {
            Ui.fill(g, x + 4, y + 3, x + 12, y + 5, accent);
        }
    }

    void btn(GuiGraphicsExtractor g, String id, int x, int y, int w, int h, String label,
             boolean primary, boolean disabled, boolean danger, int color, Runnable action) {
        Font font = c.font();
        boolean hover = !disabled && c.mouseIn(x, y, x + w, y + h);
        boolean held = holding != null && id.equals(holding.id());
        float hp = held ? Math.min(1, c.since(holdAt) / (float) HOLD_MS) : 0;
        int base = primary && !disabled ? c.acc(Ui.LIME) : Ui.PANEL2;
        if (hover && !danger) {
            base = color != 0 ? color : c.acc(Ui.LIME);
        }
        Ui.plate(g, x, y, w, h, base, 2);
        if (color != 0 && !hover) {
            Ui.fill(g, x, y + 2, x + 2, y + h - 2, color);
        }
        if (danger) {
            Ui.fill(g, x, y + 2, x + 2, y + h - 2, Ui.MAG);
            if (hp > 0) {
                Ui.fill(g, x + 2, y + h - 2, x + 2 + Math.round((w - 4) * hp), y + h, Ui.MAG);
            }
        }
        int tc = disabled ? Ui.DIM : (hover && !danger) || (primary && !disabled) ? Ui.INK : Ui.PAPER;
        String shown = held ? Math.round(hp * 100) + "%" : danger && hover ? tr("console.hold_to_confirm") : label;
        Ui.textCentered(g, font, Ui.fit(font, shown, w - 8), x + w / 2, y + (h - 8) / 2, danger && hover ? Ui.MAG : tc, false);
        if (disabled) {
            return;
        }
        if (danger) {
            c.addHit(x, y, x + w, y + h, action, () -> {
                holding = new Hold(id, action);
                holdAt = Ui.now();
            }, id);
        } else {
            c.addHit(x, y, x + w, y + h, () -> {
                Sfx.play(Sfx.CLICK, 0.5F);
                action.run();
            }, null, id);
        }
    }

    /** Runs the held danger button's action once it has been held for {@link #HOLD_MS}. */
    void fireHeld() {
        if (holding != null && c.since(holdAt) >= HOLD_MS) {
            Runnable action = holding.action();
            holding = null;
            if (action != null) {
                action.run();
            }
        }
    }

    /** Mouse button released: lets go of a held button (its action does not run) and of a dragged slider. */
    void release() {
        holding = null;
        drag = null;
    }

    /** Moves the dragged slider to mouse {@code x}; false when no slider is being dragged. */
    boolean dragTo(double x) {
        if (drag == null) {
            return false;
        }
        applyDrag(x);
        return true;
    }

    int linkBtn(GuiGraphicsExtractor g, int x, int y, String label, int color, Runnable action) {
        Font font = c.font();
        int w = font.width(label);
        boolean hover = c.mouseIn(x - 2, y - 2, x + w + 2, y + 10);
        Ui.text(g, font, label, x, y, hover ? Ui.PAPER : color, false);
        Ui.fill(g, x, y + 9, x + w, y + 10, hover ? c.acc(Ui.LIME) : Ui.alpha(Ui.PAPER, 0.18F));
        c.hit(x - 2, y - 2, x + w + 2, y + 11, () -> {
            Sfx.play(Sfx.CLICK, 0.5F);
            action.run();
        });
        return w;
    }

    /** The width a switch needs: the wider of its two words, the gap before the switch and the switch itself. */
    int toggleWidth() {
        Font font = c.font();
        return Math.max(font.width(tr("console.on")), font.width(tr("console.off"))) + 5 + TOGGLE_W;
    }

    void toggle(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, boolean on, boolean off, Consumer<Boolean> set) {
        Font font = c.font();
        int tw = TOGGLE_W;
        int tx = x + w - tw;
        boolean hover = !off && c.mouseIn(x, y, x + w, y + h);
        String word = tr(on ? "console.on" : "console.off");
        Ui.text(g, font, word, tx - 5 - font.width(word), y + 2, on ? Ui.PAPER : Ui.MUTED, false);
        Ui.plate(g, tx, y + 1, tw, 10, on ? c.acc(Ui.LIME) : hover ? TOGGLE_HOVER : Ui.PANEL2, 2);
        long[] knob = knobs.get(key);
        float from = knob != null ? knob[1] : (on ? 1 : 0);
        float p = knob != null ? Ui.remain(Ui.now() - knob[0], 0.55) : 1;
        float pos = from + ((on ? 1 : 0) - from) * p;
        int kx = Math.round(tx + 2 + pos * (tw - 10));
        Ui.fill(g, kx, y + 3, kx + 6, y + 9, on ? Ui.INK : Ui.MUTED);
        if (!off) {
            c.hit(x, y, x + w, y + h, () -> {
                knobs.put(key, new long[]{Ui.now(), on ? 1 : 0});
                Sfx.play(Sfx.CLICK, 0.5F);
                set.accept(!on);
            });
        }
    }

    void slider(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, int value, int min, int max, String unit, IntConsumer set) {
        Font font = c.font();
        String vs = value + unit;
        int tw = w - font.width(vs) - 8;
        float p = (value - min) / (float) (max - min);
        Ui.fill(g, x, y + 5, x + tw, y + 7, Ui.PANEL2);
        Ui.fill(g, x, y + 5, x + Math.round(tw * p), y + 7, c.acc(Ui.LIME));
        int kx = x + Math.round(tw * p);
        Ui.fill(g, kx - 1, y + 1, kx + 2, y + 11, key.equals(drag) ? Ui.LIME : Ui.PAPER);
        Ui.text(g, font, vs, x + w - font.width(vs), y + 2, Ui.PAPER, false);
        c.hitDown(x - 2, y, x + tw + 2, y + h, () -> {
            drag = key;
            dragX1 = x;
            dragX2 = x + tw;
            dragSet = set;
            dragMin = min;
            dragMax = max;
            // Hit boxes are not given the press position; the mouse position of the last drawn frame stands in for it.
            applyDrag(c.mx());
        });
    }

    private void applyDrag(double mx) {
        if (drag == null) {
            return;
        }
        float p = (float) Math.max(0, Math.min(1, (mx - dragX1) / Math.max(1, dragX2 - dragX1)));
        dragSet.accept(Math.round(dragMin + p * (dragMax - dragMin)));
    }

    void scrollbar(GuiGraphicsExtractor g, int x, int y0, int y1, int total, int offset, int max) {
        if (max <= 0) {
            return;
        }
        int th = Math.max(10, Math.round((y1 - y0) * (float) (y1 - y0) / total));
        int ty = y0 + Math.round((y1 - y0 - th) * offset / (float) max);
        Ui.fill(g, x, y0, x + 1, y1, Ui.alpha(Ui.PAPER, 0.08F));
        Ui.fill(g, x - 1, ty, x + 2, ty + th, c.acc(Ui.LIME));
    }

    void draftBar(GuiGraphicsExtractor g) {
        Font font = c.font();
        int x0 = c.cx0();
        int y = c.gh() - 28;
        int n = RulesDraft.changes();
        boolean pending = ConfigDraft.pendingId != 0;
        if (!c.statusShown()) {
            String line = !op() ? tr("console.draft.view_only") : pending ? tr("console.draft.pending")
                    : n > 0 ? tr("console.draft.changed", n) : tr("console.draft.none");
            // Beside the buttons of a narrow page the line takes its short form.
            if (font.width(line) > c.cw() - 120) {
                line = !op() ? tr("console.draft.view_only_short") : n > 0 && !pending ? tr("console.draft.changed_short", n) : line;
            }
            Ui.text(g, font, Ui.fit(font, line, c.cw() - 120), x0, y + 3, n > 0 && op() ? c.acc(Ui.LIME) : Ui.MUTED, false);
        }
        if (!op()) {
            return;
        }
        String apply = tr("console.draft.apply");
        String revert = tr("console.draft.revert");
        int aw = font.width(apply) + 16;
        int rw = font.width(revert) + 16;
        btn(g, "apply", x0 + c.cw() - aw, y, aw, 13, apply, n > 0, n == 0 || pending, false, 0, () -> {
            c.commitFocus(false);
            RulesDraft.apply(c);
        });
        btn(g, "revert", x0 + c.cw() - aw - 4 - rw, y, rw, 13, revert, false, n == 0 || pending, false, 0, () -> {
            c.cancelEdit();
            RulesDraft.revert();
            c.status(tr("console.status.reverted"), Ui.LIME);
        });
    }
}
