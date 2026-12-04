package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Lean;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The face of a wildcard as the console's card page and the lobby show it: icon, name and a lean-coloured band, an
 * event card framed in lime. Drawn with its top-left corner at the current origin, {@link #W} by {@link #H}.
 */
public final class CardFace {
    public static final int W = 48;
    public static final int H = 54;
    /** Lean order of the bars, the counts and the colours: hunter, neutral, runner. */
    static final String[] LEAN_IDS = {"hunter", "neutral", "runner"};
    static final int[] LEAN_COLORS = {Ui.HUNT, Ui.MUTED, Ui.RUN};

    private CardFace() {
    }

    /** The face; {@code inv} draws it inverted (paper ground, ink name) for a one-frame tap. */
    public static void draw(GuiGraphicsExtractor g, Font font, Card card, boolean inv) {
        int lean = leanIndex(card.lean());
        Ui.plate(g, 0, 0, W, H, inv ? Ui.PAPER : Ui.PANEL2, 4);
        if (card.event()) {
            Ui.frame(g, 0, 0, W, H, Ui.LIME);
            Ui.diamond(g, W - 6, 6, 2, Ui.LIME);
        }
        Ui.fill(g, W / 2 - 12, 5, W / 2 + 12, 27, 0xFF1A1A22);
        Icons.draw(g, Icons.forWildcard(card.id()), W / 2 - 8, 8, 2);
        Ui.textCentered(g, font, Ui.fit(font, name(card.id()), W - 4), W / 2, 31, inv ? Ui.INK : Ui.PAPER, false);
        Ui.fill(g, 3, H - 12, W - 3, H - 3, LEAN_COLORS[lean]);
        Ui.textCentered(g, font, Ui.fit(font, leanLabel(lean), W - 8), W / 2, H - 12, Ui.INK, false);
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
