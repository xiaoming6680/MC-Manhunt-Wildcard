package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen.Option;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The console's dropdowns: the closed box a page draws in place ({@link #box}) and the one open option list, which
 * {@link ConsoleScreen} draws over the page and the status bar ({@link #draw}). At most one list is open; it closes
 * on a pick, a click outside it, Escape, the mouse wheel, a page switch, or when a number or text box takes the
 * keyboard.
 */
final class ConsoleDropdown {
    /** The open list: which box it belongs to, its options, and where and when that box was opened. */
    private static final class Menu {
        String key;
        List<Option> options;
        String value;
        Consumer<String> pick;
        int x;
        int y;
        int w;
        int h;
        long at;
    }

    private final ConsoleScreen c;
    private Menu open;

    ConsoleDropdown(ConsoleScreen c) {
        this.c = c;
    }

    boolean isOpen() {
        return open != null;
    }

    boolean isOpen(String key) {
        return open != null && key.equals(open.key);
    }

    void close() {
        open = null;
    }

    void box(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, List<Option> options, String value,
             boolean off, Consumer<String> pick) {
        Font font = c.font();
        boolean isOpen = isOpen(key);
        boolean hover = !off && c.mouseIn(x, y, x + w, y + h);
        Ui.plate(g, x, y, w, h, isOpen ? Ui.INK : hover ? Ui.HOVER : Ui.PANEL2, 2);
        if (isOpen) {
            Ui.frame(g, x, y, w, h, c.acc(Ui.LIME));
        }
        Option current = null;
        for (Option o : options) {
            if (o.value().equals(value)) {
                current = o;
            }
        }
        int tx = x + 4;
        if (current != null && current.icon() != null) {
            Icons.draw(g, current.icon(), x + 2, y + (h - 8) / 2, 1);
            tx += 9;
        }
        String label = current == null ? value : current.label();
        Ui.text(g, font, Ui.fit(font, label, w - (tx - x) - 12), tx, y + (h - 8) / 2, Ui.PAPER, false);
        Ui.caret(g, x + w - 9, y + h / 2 - 1, isOpen ? Ui.LIME : Ui.MUTED);
        if (!off) {
            c.hit("dd:" + key, x, y, x + w, y + h, () -> {
                c.commitFocus(false);
                if (isOpen) {
                    open = null;
                } else {
                    Menu m = new Menu();
                    m.key = key;
                    m.options = options;
                    m.value = value;
                    m.pick = pick;
                    m.x = x;
                    m.y = y;
                    m.w = w;
                    m.h = h;
                    m.at = Ui.now();
                    open = m;
                }
                Sfx.play(Sfx.CLICK, 0.4F);
            });
        }
    }

    /**
     * Draws the open list below its box (above it when there is no room), unfolding in two steps. While open, a click
     * anywhere outside the list closes it.
     */
    void draw(GuiGraphicsExtractor g) {
        Menu d = open;
        if (d == null) {
            return;
        }
        Font font = c.font();
        int ih = 12;
        int lh = d.options.size() * ih + 4;
        boolean below = d.y + d.h + 1 + lh <= c.gh() - 4;
        int ly = below ? d.y + d.h + 1 : d.y - 1 - lh;
        c.hit(0, 0, c.gw(), c.gh(), () -> open = null);
        float shown = Ui.steps(Ui.now() - d.at, 1, 0.4F, 1.0F);
        int vh = Math.round(lh * shown);
        int top = below ? ly : ly + lh - vh;
        Ui.plate(g, d.x, top, d.w, vh, Ui.INK, 2);
        Ui.frame(g, d.x, top, d.w, vh, Ui.alpha(Ui.LIME, 0.6F));
        if (shown < 1) {
            return;
        }
        for (int i = 0; i < d.options.size(); i++) {
            Option o = d.options.get(i);
            int oy = ly + 2 + i * ih;
            boolean sel = o.value().equals(d.value);
            boolean hover = c.mouseIn(d.x, oy, d.x + d.w, oy + ih);
            if (hover) {
                Ui.fill(g, d.x + 1, oy, d.x + d.w - 1, oy + ih, Ui.PANEL2);
            }
            if (sel) {
                Ui.fill(g, d.x + 3, oy + 4, d.x + 6, oy + 7, Ui.LIME);
            }
            int tx = d.x + 9;
            if (o.icon() != null) {
                Icons.draw(g, o.icon(), tx, oy + 2, 1);
                tx += 10;
            }
            Ui.text(g, font, Ui.fit(font, o.label(), d.w - (tx - d.x) - 4), tx, oy + 2, sel ? Ui.LIME : hover ? Ui.PAPER : Ui.MUTED, false);
            c.hit(d.x, oy, d.x + d.w, oy + ih, () -> {
                Consumer<String> pick = d.pick;
                open = null;
                Sfx.play(Sfx.CLICK, 0.5F);
                pick.accept(o.value());
            });
        }
    }
}
