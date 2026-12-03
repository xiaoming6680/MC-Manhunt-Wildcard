package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.ConsoleScreen.fmt;
import static com.xiaoming.hunterwildcard.client.console.ConsoleScreen.tr;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen.NumSpec;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Keyboard editing in the console: which number or text box has the keyboard and what has been typed into it, the
 * direction each number box was last nudged by a stepper, drawing of both box kinds, parsing and committing typed
 * numbers, and the keys and characters typed while a box has the keyboard.
 *
 * <p>{@link ConsoleScreen} delegates its {@code numBox}, {@code textBox}, {@code beginEdit}, {@code editBuffer},
 * {@code editFresh}, {@code editError}, {@code kick}, {@code typing}, {@code focused} and {@code commitFocus} methods
 * here and offers every key and typed character here first. Taking the keyboard closes the open dropdown.</p>
 */
final class ConsoleEdit {
    /** The box that has the keyboard. */
    private static final class Focus {
        String key;
        NumSpec spec;
        IntConsumer set;
        /** Set for free-text boxes (search); {@link #spec} is null then. */
        Consumer<String> setText;
        int maxLength;
        String buffer;
        boolean fresh;
        String error;
    }

    private final ConsoleScreen c;
    private final Map<String, Integer> kickDirs = new HashMap<>();
    private Focus focus;

    ConsoleEdit(ConsoleScreen c) {
        this.c = c;
    }

    void numBox(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, NumSpec spec, int value, boolean off,
                boolean showUnit, IntConsumer set) {
        Font font = c.font();
        boolean focused = focus != null && key.equals(focus.key);
        boolean hover = !off && c.mouseIn(x, y, x + w, y + h);
        long kd = c.since(c.markT("kick:" + key));
        int dir = kickDirs.getOrDefault(key, 1);
        int koff = kd < 3 * Ui.FRAME_MS && !Ui.reduce() ? Math.round(Ui.steps(kd, 1, 3, 1, 0)) * dir : 0;
        boolean kinv = Ui.first(kd);
        Ui.plate(g, x, y, w, h, kinv ? Ui.LIME : focused ? Ui.INK : hover ? Ui.HOVER : Ui.PANEL2, 2);
        if (focused) {
            Ui.frame(g, x, y, w, h, focus.error != null ? Ui.MAG : c.acc(Ui.LIME));
        }
        String unit = showUnit && !spec.time() && spec.unit() != null ? spec.unit() : "";
        int uw = unit.isEmpty() ? 0 : font.width(unit) + 4;
        int ty = y + (h - 8) / 2;
        if (!unit.isEmpty()) {
            Ui.text(g, font, unit, x + w - 3 - font.width(unit), ty, Ui.DIM, false);
        }
        if (focused) {
            String s = focus.buffer;
            int sx = x + w - 4 - uw - font.width(s);
            if (focus.fresh && !s.isEmpty()) {
                Ui.fill(g, sx - 1, y + 1, sx + font.width(s) + 1, y + h - 1, Ui.alpha(Ui.LIME, 0.35F));
            }
            Ui.text(g, font, s, sx, ty, Ui.PAPER, false);
            if ((Ui.now() / 500) % 2 == 0) {
                Ui.fill(g, x + w - 3 - uw, y + 2, x + w - 2 - uw, y + h - 2, Ui.LIME);
            }
        } else {
            String s = Ui.fit(font, fmt(spec, value), w - 8 - uw);
            Ui.text(g, font, s, x + w - 4 - uw - font.width(s), ty + koff, kinv ? Ui.INK : Ui.PAPER, false);
        }
        if (!off) {
            c.hit("num:" + key, x, y, x + w, y + h, () -> {
                if (!focused) {
                    startNumber(key, spec, value, set);
                }
            });
        }
    }

    void textBox(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String value, String placeholder,
                 int maxLength, Consumer<String> set) {
        Font font = c.font();
        boolean focused = focus != null && key.equals(focus.key);
        boolean hover = c.mouseIn(x, y, x + w, y + h);
        Ui.plate(g, x, y, w, h, focused ? Ui.INK : hover ? Ui.HOVER : Ui.PANEL2, 2);
        if (focused) {
            Ui.frame(g, x, y, w, h, c.acc(Ui.LIME));
        }
        int ty = y + (h - 8) / 2;
        if (value.isEmpty() && !focused) {
            Ui.text(g, font, Ui.fit(font, placeholder, w - 8), x + 4, ty, Ui.DIM, false);
        } else {
            String shown = value;
            while (font.width(shown) > w - 10 && !shown.isEmpty()) {
                shown = shown.substring(1);
            }
            Ui.text(g, font, shown, x + 4, ty, Ui.PAPER, false);
            if (focused && (Ui.now() / 500) % 2 == 0) {
                int cx = x + 4 + font.width(shown) + 1;
                Ui.fill(g, cx, y + 2, cx + 1, y + h - 2, Ui.LIME);
            }
        }
        c.hit("text:" + key, x, y, x + w, y + h, () -> {
            if (!focused) {
                commitFocus(false);
                Focus f = new Focus();
                f.key = key;
                f.setText = set;
                f.buffer = value;
                f.maxLength = maxLength;
                take(f);
            }
        });
    }

    void beginEdit(String key, NumSpec spec, int value, IntConsumer set) {
        if (focused(key)) {
            return;
        }
        startNumber(key, spec, value, set);
    }

    /** Commits whatever box has the keyboard, then gives the keyboard to number {@code key} with its value selected. */
    private void startNumber(String key, NumSpec spec, int value, IntConsumer set) {
        commitFocus(false);
        Focus f = new Focus();
        f.key = key;
        f.spec = spec;
        f.set = set;
        f.buffer = fmt(spec, value);
        f.fresh = true;
        take(f);
    }

    private void take(Focus f) {
        focus = f;
        c.closeDropdown();
        Sfx.play(Sfx.CLICK, 0.4F);
    }

    String editBuffer(String key) {
        return focus != null && key.equals(focus.key) && focus.spec != null ? focus.buffer : null;
    }

    boolean editFresh(String key) {
        return focus != null && key.equals(focus.key) && focus.fresh;
    }

    String editError(String key) {
        return focus != null && key.equals(focus.key) ? focus.error : null;
    }

    void kick(String key, int dir) {
        c.mark("kick:" + key);
        kickDirs.put(key, dir > 0 ? 1 : -1);
    }

    boolean typing() {
        return focus != null;
    }

    boolean focused(String key) {
        return focus != null && key.equals(focus.key);
    }

    /** True when hit box {@code hitId} belongs to the box that has the keyboard (a click on it keeps the focus). */
    boolean ownsHit(String hitId) {
        return focus != null && (hitId.equals("num:" + focus.key) || hitId.equals("text:" + focus.key));
    }

    /** Leaves the focused box without committing it. */
    void cancel() {
        focus = null;
    }

    /**
     * Reads typed numbers the way players write them: full-width digits and colon are normalised (NFKC), and a time
     * may end in 秒. Times take seconds or m:ss.
     */
    private static int parse(NumSpec spec, String raw) {
        String s = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC).trim();
        if (spec.time() && s.endsWith("秒")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        if (spec.time() && s.contains(":")) {
            String[] parts = s.split(":", -1);
            if (parts.length != 2 || !parts[0].matches("\\d{1,5}") || !parts[1].matches("\\d{1,2}") || Integer.parseInt(parts[1]) > 59) {
                return Integer.MIN_VALUE;
            }
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        }
        return s.matches("\\d{1,7}") ? Integer.parseInt(s) : Integer.MIN_VALUE;
    }

    void commitFocus(boolean strict) {
        Focus f = focus;
        if (f == null) {
            return;
        }
        if (f.setText != null) {
            focus = null;
            return;
        }
        int v = parse(f.spec, f.buffer);
        if (v != Integer.MIN_VALUE && v >= f.spec.min() && v <= f.spec.max()) {
            focus = null;
            f.set.accept(v);
            return;
        }
        String message = v == Integer.MIN_VALUE
                ? tr(f.spec.time() ? "console.error.time_format" : "console.error.number_format", f.spec.label())
                : tr("console.error.range", f.spec.label(), fmt(f.spec, f.spec.min()), fmt(f.spec, f.spec.max()));
        if (strict) {
            f.error = message;
            c.status(message, Ui.MAG);
        } else {
            focus = null;
            c.status(tr("console.error.restored", message), Ui.MAG);
        }
    }

    /**
     * Enter commits (strict), Escape leaves without committing, Backspace deletes one character (the whole value right
     * after the box took the keyboard). Returns false when no box has the keyboard or the key is none of these.
     */
    boolean keyPressed(int key) {
        if (focus == null) {
            return false;
        }
        switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> commitFocus(true);
            case GLFW.GLFW_KEY_ESCAPE -> focus = null;
            case GLFW.GLFW_KEY_BACKSPACE -> {
                focus.buffer = focus.fresh || focus.buffer.isEmpty() ? "" : focus.buffer.substring(0, focus.buffer.length() - 1);
                focus.fresh = false;
                focus.error = null;
                if (focus.setText != null) {
                    focus.setText.accept(focus.buffer);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * A typed character: text boxes take any chat character up to their length and report the text at once; number
     * boxes take digits and colons, at most eight. Returns false when no box has the keyboard.
     */
    boolean charTyped(CharacterEvent event) {
        if (focus == null) {
            return false;
        }
        String ch = event.codepointAsString();
        if (focus.setText != null) {
            if (event.isAllowedChatCharacter() && focus.buffer.length() < focus.maxLength) {
                focus.buffer += ch;
                focus.setText.accept(focus.buffer);
            }
            return true;
        }
        String plain = java.text.Normalizer.normalize(ch, java.text.Normalizer.Form.NFKC);
        boolean allowed = plain.matches("[0-9]") || (focus.spec.time() && (plain.equals(":") || ch.equals("秒")));
        if (allowed && focus.buffer.length() < 8) {
            focus.buffer = (focus.fresh ? "" : focus.buffer) + ch;
            focus.fresh = false;
            focus.error = null;
        }
        return true;
    }
}
