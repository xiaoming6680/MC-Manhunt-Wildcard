package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Lean;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;

/**
 * The face of a wildcard as the console's card page and the lobby show it: icon, name and a lean-coloured band, an
 * event card framed in lime. Drawn with its top-left corner at the current origin, {@link #w} by {@link #h}. Every face
 * is as wide as the longest name of the current language needs, a name broken at a space into at most two lines, and
 * never narrower than {@value #MIN_W}; when a name takes two lines, every face is a line taller.
 */
public final class CardFace {
    /** The narrowest a face gets. */
    private static final int MIN_W = 48;
    /** The height of a face while every name holds on one line. */
    private static final int MIN_H = 54;
    /** Room a name leaves on each side. */
    private static final int PAD = 2;
    private static final int LINE = 10;
    /** The top of the name: under the icon's box. */
    private static final int NAME_Y = 31;
    /** Lean order of the bars, the counts and the colours: hunter, neutral, runner. */
    static final String[] LEAN_IDS = {"hunter", "neutral", "runner"};
    static final int[] LEAN_COLORS = {Ui.HUNT, Ui.MUTED, Ui.RUN};

    /** The language the size below was worked out for: the names, and so the size, change with it. */
    private static Language sizedFor;
    private static int width = MIN_W;
    private static int height = MIN_H;

    private CardFace() {
    }

    /** The width of every face in the current language. */
    public static int w() {
        size();
        return width;
    }

    /** The height of every face in the current language. */
    public static int h() {
        size();
        return height;
    }

    private static void size() {
        Language language = Language.getInstance();
        if (language == sizedFor) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        int need = 0;
        for (Card card : WildcardCatalog.CARDS) {
            need = Math.max(need, narrowest(font, name(card.id())));
        }
        width = Math.max(MIN_W, need + 2 * PAD);
        boolean two = false;
        for (Card card : WildcardCatalog.CARDS) {
            two |= nameLines(font, name(card.id()), width).size() > 1;
        }
        height = MIN_H + (two ? LINE : 0);
        sizedFor = language;
    }

    /** The narrowest a name gets in at most two lines broken at a space: its own width, or the longer line of its best break. */
    private static int narrowest(Font font, String name) {
        int best = font.width(name);
        for (int i = name.indexOf(' '); i >= 0; i = name.indexOf(' ', i + 1)) {
            best = Math.min(best, Math.max(font.width(name.substring(0, i)), font.width(name.substring(i + 1))));
        }
        return best;
    }

    /**
     * A name's lines on a face {@code w} wide: the name itself when it holds on one line, otherwise its two halves at
     * the space that leaves the longer line shortest (a name without a space stays one line).
     */
    public static List<String> nameLines(Font font, String name, int w) {
        if (font.width(name) <= w - 2 * PAD) {
            return List.of(name);
        }
        List<String> lines = List.of(name);
        int best = Integer.MAX_VALUE;
        for (int i = name.indexOf(' '); i >= 0; i = name.indexOf(' ', i + 1)) {
            String a = name.substring(0, i);
            String b = name.substring(i + 1);
            int longer = Math.max(font.width(a), font.width(b));
            if (longer < best) {
                best = longer;
                lines = List.of(a, b);
            }
        }
        return lines;
    }

    /** The face; {@code inv} draws it inverted (paper ground, ink name) for a one-frame tap. */
    public static void draw(GuiGraphicsExtractor g, Font font, Card card, boolean inv) {
        int w = w();
        int h = h();
        int lean = leanIndex(card.lean());
        Ui.plate(g, 0, 0, w, h, inv ? Ui.PAPER : Ui.PANEL2, 4);
        if (card.event()) {
            Ui.frame(g, 0, 0, w, h, Ui.LIME);
            Ui.diamond(g, w - 6, 6, 2, Ui.LIME);
        }
        Ui.fill(g, w / 2 - 12, 5, w / 2 + 12, 27, 0xFF1A1A22);
        Icons.draw(g, Icons.forWildcard(card.id()), w / 2 - 8, 8, 2);
        // On a face with room for two lines, a one-line name sits in the middle of that room.
        List<String> lines = nameLines(font, name(card.id()), w);
        int y = NAME_Y + ((h - MIN_H) / LINE + 1 - lines.size()) * LINE / 2;
        for (int i = 0; i < lines.size(); i++) {
            Ui.textCentered(g, font, Ui.fit(font, lines.get(i), w - 2 * PAD), w / 2, y + i * LINE, inv ? Ui.INK : Ui.PAPER, false);
        }
        Ui.fill(g, 3, h - 12, w - 3, h - 3, LEAN_COLORS[lean]);
        Ui.textCentered(g, font, Ui.fit(font, leanLabel(lean), w - 8), w / 2, h - 12, Ui.INK, false);
    }

    /**
     * The back of a card, as the HUD reveal shows it before the flip: ink plate, lime frame, lime hatching and a
     * "?". Shared by the tutorial and the title screen.
     */
    public static void back(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, int phase) {
        Ui.plate(g, x, y, w, h, Ui.INK, 5);
        Ui.frame(g, x + 2, y + 2, w - 4, h - 4, Ui.LIME);
        Ui.stripes(g, x + 4, y + 4, w - 8, h - 8, Ui.alpha(Ui.LIME, 0.18F), phase);
        int k = h >= 30 ? 2 : 1;
        Ui.big(g, font, "?", x + w / 2.0F - 2.5F * k, y + h / 2.0F - 4 * k, k, Ui.LIME, false);
    }

    public static int leanIndex(Lean lean) {
        return switch (lean) {
            case HUNTER -> 0;
            case NEUTRAL -> 1;
            case RUNNER -> 2;
        };
    }

    public static String leanLabel(int index) {
        return ConsoleScreen.tr("console.wild.lean." + LEAN_IDS[index]);
    }

    public static int leanColor(int index) {
        return LEAN_COLORS[index];
    }

    public static String name(String id) {
        return HunterWildcardText.wildcardName(id).getString();
    }
}
