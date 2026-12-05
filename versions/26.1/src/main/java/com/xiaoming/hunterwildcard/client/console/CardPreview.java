package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The hovered card enlarged in the in-game reveal style, right beside it, with its whole description: the console's
 * card page and the lobby's card step both show it. It is {@value #W} pixels wide, wider for a description or a
 * big-event or encounter note that would not fit whole otherwise. It sits on the card's right where the screen has
 * room, otherwise on its left, top edge level with the card and kept on screen above the bottom it is given; a short
 * bar joins it to the card's middle. It slides out from the card and pops once when it appears, growing from the
 * joined edge; moving to another card puts it beside the new one with one inverted frame.
 */
public final class CardPreview {
    public static final int W = 124;
    /** The widths it may take, narrowest first. */
    private static final int[] WIDTHS = {W, 152, 180, 208};
    /** The big-event note takes at most this many lines. */
    public static final int NOTE_LINES = 3;
    private static final float[] POP = {1.12F, 1.05F, 1.0F};

    private String id;
    private long in;
    private long swap;

    /** Nothing is hovered: the next card pops in afresh. */
    public void clear() {
        id = null;
    }

    /** The card shown in the last frame, or null. */
    public String shown() {
        return id;
    }

    /**
     * Draws it beside the card whose box starts at ({@code x}, {@code y}) and is {@code w} wide, within a screen
     * {@code screenW} wide and above {@code bottom}: the screen's height, or the top of a bar it must not cover.
     *
     * @param head  the title plate's colour (paper for the first frame of a new card)
     * @param note  the colour of the big-event note
     * @param state the bottom line: what this card's state is and what a click does
     */
    public void draw(GuiGraphicsExtractor g, Font font, Card card, int x, int y, int w, int screenW, int bottom, long now,
                     int head, int note, String state) {
        if (!card.id().equals(id)) {
            if (id == null) {
                in = now;
            }
            id = card.id();
            swap = now;
        }
        String desc = ConsoleScreen.tr("console.card." + id + ".desc");
        String noteText = card.event() ? ConsoleScreen.tr("console.wild.event_note")
                : card.encounter() ? ConsoleScreen.tr("console.wild.encounter_note") : "";
        int pw = width(font, desc, noteText, bottom);
        List<String> noteLines = noteText.isEmpty() ? List.of() : Ui.wrap(font, noteText, pw - 16, NOTE_LINES);
        List<String> lines = Ui.wrap(font, desc, pw - 16, room(noteLines.size(), bottom));
        int ph = 42 + 8 + lines.size() * 10 + noteHeight(noteLines.size()) + 14;
        int gap = 6;
        int roomRight = screenW - 4 - (x + w + gap);
        int roomLeft = x - gap - 4;
        boolean right = roomRight >= pw || roomRight >= roomLeft;
        int px = right ? x + w + gap : x - gap - pw;
        px = Math.max(4, Math.min(screenW - 4 - pw, px));
        int py = Math.max(4, Math.min(bottom - ph - 4, y - 2));
        // Starts 8 pixels in toward the card and settles at its place (remain is the part already done).
        int slide = Math.round(8 * (1 - Ui.remain(now - in, 0.6)));
        int dx = right ? -slide : slide;
        float k = Ui.pop(now - in, POP);
        int headColor = Ui.first(now - swap) ? Ui.PAPER : head;
        // The joining bar, from the card's edge to the enlarged card, level with the card's icon.
        int jy = Math.max(py + 6, Math.min(py + ph - 8, y + 16));
        int jx0 = right ? x + w : px + pw + dx;
        int jx1 = right ? px + dx : x;
        if (jx1 > jx0) {
            Ui.fill(g, jx0, jy, jx1, jy + 2, headColor);
        }
        float ax = right ? px + dx : px + dx + pw;
        g.pose().pushMatrix();
        g.pose().translate(ax, jy);
        g.pose().scale(k, k);
        g.pose().translate(right ? 0 : -pw, py - jy);
        // Solid and reaching under the head's cut corner: it lies over the neighbouring cards.
        Ui.plate(g, 0, 34, pw, ph - 34, Ui.INK, 3);
        head(g, font, card, pw, headColor);
        Ui.fill(g, 0, 45, 2, ph - 3, CardFace.LEAN_COLORS[CardFace.leanIndex(card.lean())]);
        int ly = 48;
        for (String line : lines) {
            Ui.text(g, font, line, 8, ly, Ui.PAPER, false);
            ly += 10;
        }
        if (!noteLines.isEmpty()) {
            ly += 4;
            for (String line : noteLines) {
                Ui.text(g, font, line, 8, ly, note, false);
                ly += 10;
            }
        }
        Ui.text(g, font, Ui.fit(font, state, pw - 12), 8, ph - 12, Ui.DIM, false);
        g.pose().popMatrix();
    }

    /**
     * The description's lines with room down to {@code bottom} under the big-event or encounter {@code note} (empty for
     * none), at the width the card takes for them: as many lines as fit, the last one cut with an ellipsis.
     */
    public static List<String> descLines(Font font, String desc, String note, int bottom) {
        int w = width(font, desc, note, bottom);
        int noteLines = note.isEmpty() ? 0 : Ui.wrap(font, note, w - 16, NOTE_LINES).size();
        return Ui.wrap(font, desc, w - 16, room(noteLines, bottom));
    }

    /** The big-event or encounter note's lines in the enlarged card of {@code desc}, at the width the card takes. */
    public static List<String> noteLines(Font font, String desc, String note, int bottom) {
        return Ui.wrap(font, note, width(font, desc, note, bottom) - 16, NOTE_LINES);
    }

    /**
     * The narrowest width at which the note (empty for none) fits whole in {@link #NOTE_LINES} lines and the whole
     * description fits under it above {@code bottom}, else the widest.
     */
    private static int width(Font font, String desc, String note, int bottom) {
        for (int w : WIDTHS) {
            int noteLines = note.isEmpty() ? 0 : Ui.wrap(font, note, w - 16, Integer.MAX_VALUE).size();
            if (noteLines <= NOTE_LINES && Ui.wrap(font, desc, w - 16, Integer.MAX_VALUE).size() <= room(noteLines, bottom)) {
                return w;
            }
        }
        return WIDTHS[WIDTHS.length - 1];
    }

    /** Lines of description there is room for above {@code bottom} under a note of {@code noteLines} lines. */
    private static int room(int noteLines, int bottom) {
        return Math.max(4, (bottom - 8 - 64 - noteHeight(noteLines)) / 10);
    }

    private static int noteHeight(int noteLines) {
        return noteLines == 0 ? 0 : 4 + noteLines * 10;
    }

    /** Title plate: WILDCARD, big-event or encounter tag and lean on top, the name in large type. */
    private static void head(GuiGraphicsExtractor g, Font font, Card card, int pw, int plateColor) {
        Ui.plate(g, 0, 0, pw, 40, plateColor, 5);
        int tagColor = Ui.alpha(Ui.INK, 0.75F);
        String lean = CardFace.leanLabel(CardFace.leanIndex(card.lean()));
        int tagX = pw - 6 - font.width(lean);
        Ui.text(g, font, lean, tagX, 5, tagColor, false);
        if (card.event() || card.encounter()) {
            String tag = ConsoleScreen.tr(card.event() ? "console.wild.event" : "console.wild.encounter");
            tagX -= font.width(tag) + 9;
            Ui.text(g, font, tag, tagX, 5, tagColor, false);
        }
        if (6 + Ui.spacedWidth(font, "WILDCARD", 1) + 4 <= tagX) {
            Ui.spaced(g, font, "WILDCARD", 6, 5, Ui.alpha(Ui.INK, 0.7F), 1);
        }
        String name = CardFace.name(card.id());
        int k = font.width(name) * 2 <= pw - 12 ? 2 : 1;
        String shown = k == 2 ? name : Ui.fit(font, name, pw - 12);
        Ui.big(g, font, shown, Math.round(pw / 2.0F - font.width(shown) * k / 2.0F), k == 2 ? 18 : 22, k, Ui.INK, false);
    }
}
