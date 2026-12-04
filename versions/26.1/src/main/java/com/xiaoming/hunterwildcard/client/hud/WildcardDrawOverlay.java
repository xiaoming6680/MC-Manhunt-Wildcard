package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

/**
 * The wildcard on the HUD, from countdown to expiry.
 *
 * <ul>
 * <li>Countdown digits (centre slot, last five seconds before a draw): one large digit per second with a lime offset
 * shadow; each digit lands at its largest and drops back in two-frame steps, and for three frames the previous digit
 * stays behind it in magenta. A tick plays per digit, a different one on the last.</li>
 * <li>Reveal (centre slot, on the draw packet): the card drops in fast-then-slow with one lime band frame and a
 * four-frame magenta outline, flips in one-frame width steps from its striped back ("?") to the lime face (name,
 * lean, big-event mark) and shows the whole description below. The face holds until the server activates the card
 * (the intro packet), at least 1.75 s, then the card collapses upward in four one-frame steps.</li>
 * <li>Current card (top left, from the intro packet until the card ends), the reveal's face docked as a card: a lime
 * head with the card's pixel icon, its name and the time left (the head turns magenta with one paper frame for the
 * last ten seconds), and under it a dark body with the whole description, the lean ribbon down the right edge
 * and a fuse of the time left along the bottom. The head slides in from the left fast-then-slow as the reveal leaves,
 * paper for its first frame, and the body unrolls under it in three one-frame steps; at the end the body rolls up
 * and the head leaves to the left in steps. It sits left of the rail and chips when there is room, otherwise below
 * them.</li>
 * </ul>
 */
public final class WildcardDrawOverlay {
    private static final long REVEAL_MS = 1750L;
    /** Longest hold of the revealed face while waiting for the server to activate the card. */
    private static final long REVEAL_HOLD_MAX_MS = 5200L;
    private static final long REVEAL_OUT_MS = 120L;
    private static final long CARD_OUT_MS = 300L;
    private static final int CARD_H = 40;
    /** Height of the current card's head. */
    private static final int HEAD_H = 14;
    /** Narrowest the current card gets: it sits beside the rail only with at least this much room. */
    public static final int MIN_CARD_WIDTH = 108;
    /**
     * A description runs to as many lines as it needs: cut at two lines in the reveal and three on the card, the
     * longer ones lost their ending. Past this many lines it is cut after all; none is (CardTextAssertions).
     */
    private static final int MAX_LINES = 12;

    private static String revealId = "";
    private static long revealAt = -100_000L;
    private static long introArrivedAt = -1L;
    private static boolean introVisible;
    private static boolean introHiding;
    private static String introId = "";
    private static String introDescription = "";
    private static long cardFrom = -100_000L;
    private static long cardHideAt = -100_000L;
    private static int cardTotalSeconds;
    /** When the current card entered its last ten seconds. */
    private static long urgentAt = -100_000L;
    private static int lastDigit = -1;

    private WildcardDrawOverlay() {
    }

    /** Draw packet: the reveal of {@code wildcardId} starts now. */
    public static void start(String wildcardId) {
        revealId = wildcardId == null ? "" : wildcardId;
        revealAt = Ui.now();
        introArrivedAt = -1L;
        lastDigit = -1;
        Sfx.play(Sfx.REVEAL, 0.7F);
    }

    /** Intro packet: the card is active (with its description spec), or it ended when {@code visible} is false. */
    public static void setIntro(boolean visible, String wildcardId, String description) {
        long now = Ui.now();
        if (!visible) {
            if (introVisible && !introHiding) {
                introHiding = true;
                cardHideAt = now;
            }
            return;
        }
        String id = wildcardId == null ? "" : wildcardId;
        String desc = description == null ? "" : description;
        boolean sameCard = introVisible && !introHiding && id.equals(introId);
        introVisible = true;
        introHiding = false;
        introDescription = desc;
        if (sameCard) {
            return;
        }
        introId = id;
        cardTotalSeconds = 0;
        if (id.equals(revealId) && revealing(now)) {
            introArrivedAt = now;
            cardFrom = revealAt + revealDuration();
        } else {
            cardFrom = now;
        }
    }

    public static boolean isIntroExpanded() {
        return introVisible && !introHiding;
    }

    public static void reset() {
        revealId = "";
        revealAt = -100_000L;
        introArrivedAt = -1L;
        introVisible = false;
        introHiding = false;
        introId = "";
        introDescription = "";
        cardTotalSeconds = 0;
        lastDigit = -1;
    }

    /** True while the reveal is on screen (the "next wildcard" chip waits for it). */
    static boolean revealing(long now) {
        long rt = now - revealAt;
        return !revealId.isEmpty() && rt >= 0 && rt <= revealDuration() + REVEAL_OUT_MS;
    }

    private static long revealDuration() {
        return introArrivedAt >= 0 ? Math.max(REVEAL_MS, introArrivedAt - revealAt) : REVEAL_HOLD_MAX_MS;
    }

    /** The card's full duration is the largest remaining time reported for it. */
    static void tick(HudFrame f) {
        SyncConfigPayload s = f.sync;
        if (s != null && introVisible && !introHiding && s.activeWildcardRunning() && introId.equals(s.activeWildcard())) {
            cardTotalSeconds = Math.max(cardTotalSeconds, s.activeWildcardRemainingSeconds());
        }
    }

    private static String name(String id) {
        return id.isBlank() ? HudLayout.tr("hud.wildcard.unknown") : HunterWildcardText.wildcardName(id).getString();
    }

    /** "Big event" mark and the side the card tends to help, from the deck catalogue (empty for cards outside it). */
    private static String leanLabel(String id) {
        WildcardCatalog.Card card = WildcardCatalog.get(id);
        if (card == null) {
            return "";
        }
        String lean = HudLayout.tr("console.wild.lean." + card.lean().name().toLowerCase(Locale.ROOT));
        return card.event() ? HudLayout.join(HudLayout.tr("console.wild.event"), lean) : lean;
    }

    // ---------------------------------------------------------------- current card

    static void renderCard(HudFrame f) {
        if (!introVisible || introId.isBlank()) {
            return;
        }
        long dt = f.now - cardFrom;
        long hideDt = f.now - cardHideAt;
        if (introHiding && hideDt > CARD_OUT_MS) {
            introVisible = false;
            introHiding = false;
            return;
        }
        if (dt < 0) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int inset = HudLayout.inset();
        int cw = cardWidth(f);
        int y = cardTop(f);
        List<String> lines = cardLines(font, cw, HudLayout.spec(introDescription));
        int bodyH = 4 + lines.size() * 10 + 7;
        int h = HEAD_H + bodyH;
        int x = inset - Math.round((cw + 10) * (1 - Ui.remain(dt, 0.7)));
        // In: the head slides in, then the body unrolls under it. Out: the body rolls up, then the head leaves.
        float open = Ui.steps(dt - 4 * Math.round(Ui.FRAME_MS), 1, 0.0F, 0.35F, 0.7F, 1.0F);
        if (introHiding) {
            open = Math.min(open, Ui.steps(hideDt, 1, 0.6F, 0.25F, 0.0F));
            long headOut = hideDt - 3 * Math.round(Ui.FRAME_MS);
            x = inset - Math.round(headOut < 0 ? 0.0F : Ui.steps(headOut, 1, 20.0F, 60.0F, 200.0F));
        }
        f.leftBottom = y + h;
        f.cardX = x;
        f.cardW = cw;
        f.box("card", Math.max(x, inset), y, cw, h);
        long rem = GameHud.CARD_END.left(f.now);
        boolean urgent = rem >= 0 && rem < 10_000;
        if (urgent && urgentAt < cardFrom) {
            urgentAt = f.now;
        }
        int shownBody = Math.round(bodyH * open);
        if (shownBody > 0) {
            body(g, font, x, y + HEAD_H, cw, shownBody, bodyH, lines, rem, urgent);
        }
        int headColor = Ui.first(dt) || urgent && Ui.first(f.now - urgentAt) ? Ui.PAPER : urgent ? Ui.MAG : Ui.LIME;
        head(g, font, x, y, cw, headColor, rem);
    }

    /** Beside the rail when the chips leave room on the left, otherwise below them. */
    private static boolean beside(HudFrame f) {
        // The chips can be much wider than the rail; measuring against the rail alone let them run under the card.
        return f.topLeft - HudLayout.inset() - 6 >= MIN_CARD_WIDTH;
    }

    /** Width of the current card; the card meters use it too while no card is shown. */
    static int cardWidth(HudFrame f) {
        int inset = HudLayout.inset();
        return Math.min(beside(f) ? Math.min(150, f.topLeft - inset - 6) : 140, f.gw - 2 * inset);
    }

    /** Top of the current card; the card meters start here while no card is shown. */
    static int cardTop(HudFrame f) {
        int inset = HudLayout.inset();
        return beside(f) ? inset : Math.max(inset, f.topBottom + 4);
    }

    /**
     * The head of the current card: the card's own colour (lime, magenta in the last ten seconds), its pixel icon in an
     * ink socket, the name and the time left, as the reveal's face shrunk to one line.
     */
    private static void head(GuiGraphicsExtractor g, Font font, int x, int y, int cw, int color, long rem) {
        Ui.plate(g, x, y, cw, HEAD_H, color, 3);
        Ui.fill(g, x + 2, y + 1, x + 14, y + HEAD_H - 1, Ui.INK);
        Icons.draw(g, Icons.forWildcard(introId), x + 4, y + 3, 1);
        String r = rem >= 0 ? HudLayout.clock(rem) : "";
        int right = x + cw - 5;
        if (!r.isEmpty()) {
            Ui.text(g, font, r, right - font.width(r), y + 3, Ui.INK, false);
            right -= font.width(r) + 6;
        }
        Ui.text(g, font, Ui.fit(font, name(introId), right - x - 18), x + 18, y + 3, Ui.INK, false);
    }

    /**
     * The body under the head, {@code shown} of its {@code full} height: the description, the lean ribbon down the
     * right edge (red for hunters, grey for neutral, blue for runners, as on the console's deck) and the fuse of time
     * left along the bottom.
     */
    private static void body(GuiGraphicsExtractor g, Font font, int x, int y, int cw, int shown, int full,
            List<String> lines, long rem, boolean urgent) {
        Ui.fill(g, x, y, x + cw, y + shown, HudLayout.panel(0.0F));
        WildcardCatalog.Card card = WildcardCatalog.get(introId);
        int lean = card == null ? Ui.MUTED : switch (card.lean()) {
            case HUNTER -> Ui.HUNT;
            case RUNNER -> Ui.RUN;
            default -> Ui.MUTED;
        };
        Ui.fill(g, x + cw - 3, y, x + cw, y + shown, lean);
        if (shown < full) {
            Ui.fill(g, x, y + shown - 1, x + cw, y + shown, Ui.alpha(Ui.PAPER, 0.5F));
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), x + 6, y + 4 + i * 10, Ui.MUTED, false);
        }
        int fy = y + full - 4;
        Ui.fill(g, x + 6, fy, x + cw - 8, fy + 2, Ui.alpha(Ui.PAPER, 0.12F));
        if (rem >= 0 && cardTotalSeconds > 0) {
            float left = Math.clamp(rem / (cardTotalSeconds * 1000.0F), 0.0F, 1.0F);
            int end = x + 6 + Math.round((cw - 14) * left);
            Ui.fill(g, x + 6, fy, end, fy + 2, urgent ? Ui.MAG : Ui.LIME);
            if (end > x + 6) {
                Ui.fill(g, end - 1, fy - 1, end, fy + 3, Ui.PAPER);
            }
        }
    }

    // ---------------------------------------------------------------- countdown

    static void renderCountdown(HudFrame f) {
        long rem = GameHud.NEXT_CARD.left(f.now);
        if (f.state != GameState.RUNNING || rem > 5000 || rem <= 0 || !TopRail.paceOn(f.sync.config())) {
            lastDigit = -1;
            return;
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int n = (int) Math.ceil(rem / 1000.0);
        long dt = f.now - (GameHud.NEXT_CARD.at() - n * 1000L);
        if (n != lastDigit) {
            lastDigit = n;
            Sfx.play(n == 1 ? Sfx.TICK_LAST : Sfx.TICK);
        }
        float k = Ui.steps(dt, 2, 5.2F, 4.6F, 4.0F);
        float cx = f.gw / 2.0F;
        int y = f.slotY;
        String s = Integer.toString(n);
        if (Ui.first(dt, 3) && n < 5) {
            String previous = Integer.toString(n + 1);
            Ui.big(g, font, previous, cx - font.width(previous) * 4 / 2.0F, y - 3, 4, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        shadowedDigit(g, font, s, cx - font.width(s) * k / 2, y + (4 - k) * 3.5F, k);
        Ui.textCentered(g, font, HudLayout.tr("hud2.countdown.label"), Math.round(cx), y + 33, Ui.MUTED, true);
    }

    /** A large digit in paper over a lime copy half a pixel down and right (shared with the respawn countdown). */
    static void shadowedDigit(GuiGraphicsExtractor g, Font font, String s, float x, float y, float k) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        g.pose().pushMatrix();
        g.pose().translate(0.5F, 0.5F);
        Ui.text(g, font, s, 0, 0, Ui.LIME, false);
        g.pose().popMatrix();
        Ui.text(g, font, s, 0, 0, Ui.PAPER, false);
        g.pose().popMatrix();
    }

    // ---------------------------------------------------------------- reveal

    static void renderReveal(HudFrame f) {
        long rt = f.now - revealAt;
        long duration = revealDuration();
        if (revealId.isEmpty() || rt < 0 || rt > duration + REVEAL_OUT_MS) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String name = name(revealId);
        String lean = leanLabel(revealId);
        // Wide enough for the large name and for the micro label and the lean on the top line side by side.
        int cw = Math.max(Math.max(132, font.width(name) * 2 + 40),
                Ui.spacedWidth(font, HudLayout.tr("hud2.micro.wildcard"), 1) + font.width(lean) + 18);
        int baseY = f.slotY;
        if (Ui.first(rt)) {
            Ui.fill(g, 0, baseY - 6, f.gw, baseY + CARD_H + 6, Ui.alpha(Ui.LIME, 0.22F));
        }
        int y = Math.round(baseY - 26 * (1 - Ui.remain(rt)));
        float sy = 1.0F;
        if (rt > duration) {
            sy = Ui.steps(rt - duration, 1, 0.6F, 0.3F, 0.1F, 0.0F);
            if (sy <= 0) {
                return;
            }
            y = Math.round(baseY - (1 - sy) * 30);
        }
        // The settled card and its description, so the right-hand column can keep clear of them.
        List<String> lines = descriptionLines(f, I18n.get(HunterWildcardText.wildcardDescriptionKey(revealId)));
        int half = Math.max(cw, descriptionWidth(font, lines)) / 2 + 3;
        int bottom = baseY + CARD_H + (lines.isEmpty() ? 0 : 3 + descriptionHeight(lines));
        int center = Math.round(f.gw / 2.0F);
        f.revealRight = Math.max(f.revealRight, center + half);
        f.revealBottom = Math.max(f.revealBottom, bottom);
        f.box("reveal", center - half, baseY, 2 * half, bottom - baseY);
        if (Ui.first(rt, 4)) {
            Ui.frame(g, Math.round(f.gw / 2.0F - cw / 2.0F) - 3, y - 4, cw, CARD_H, Ui.MAG);
        }
        long flip = rt - Math.round(6 * Ui.FRAME_MS);
        float sx = flip < 0 ? 1.0F : Ui.steps(flip, 1, 0.75F, 0.42F, 0.12F, 0.12F, 0.42F, 0.75F, 1.0F);
        boolean face = flip >= 3 * Ui.FRAME_MS || Ui.reduce();
        g.pose().pushMatrix();
        g.pose().translate(f.gw / 2.0F, y);
        g.pose().scale(sx, sy);
        g.pose().translate(-cw / 2.0F, 0.0F);
        if (face) {
            cardFace(g, font, name, lean, cw);
        } else {
            cardBack(g, font, cw);
        }
        g.pose().popMatrix();
        if (face && rt <= duration) {
            description(f, lines, y + CARD_H + 3);
        }
    }

    private static void cardBack(GuiGraphicsExtractor g, Font font, int cw) {
        Ui.plate(g, 0, 0, cw, CARD_H, Ui.INK, 5);
        Ui.frame(g, 2, 2, cw - 4, CARD_H - 4, Ui.LIME);
        Ui.stripes(g, 4, 4, cw - 8, CARD_H - 8, Ui.alpha(Ui.LIME, 0.18F), 0);
        Ui.big(g, font, "?", cw / 2.0F - 5, CARD_H / 2.0F - 8, 2, Ui.LIME, false);
    }

    private static void cardFace(GuiGraphicsExtractor g, Font font, String name, String lean, int cw) {
        int ink = Ui.alpha(Ui.INK, 0.7F);
        Ui.plate(g, 0, 0, cw, CARD_H, Ui.LIME, 5);
        String micro = HudLayout.tr("hud2.micro.wildcard");
        Ui.spaced(g, font, micro, 6, 5, ink, 1);
        if (!lean.isEmpty()) {
            String shown = Ui.fit(font, lean, cw - 18 - Ui.spacedWidth(font, micro, 1));
            Ui.text(g, font, shown, cw - 6 - font.width(shown), 5, ink, false);
        }
        Ui.big(g, font, name, Math.round(cw / 2.0F - font.width(name)), 17, 2, Ui.INK, false);
    }

    /** The whole description under the reveal. */
    private static List<String> descriptionLines(HudFrame f, String text) {
        return revealLines(f.font, f.gw, text);
    }

    /** The reveal's description lines at a GUI width of {@code gw}. */
    public static List<String> revealLines(Font font, int gw, String text) {
        return Ui.wrap(font, text, Math.min(gw - 40, 240), MAX_LINES);
    }

    /** The current card's description lines on a card {@code cw} wide. */
    public static List<String> cardLines(Font font, int cw, String text) {
        return Ui.wrap(font, text, cw - 14, MAX_LINES);
    }

    /** Width of the description's plate (0 without a description). */
    private static int descriptionWidth(Font font, List<String> lines) {
        int dw = 0;
        for (String line : lines) {
            dw = Math.max(dw, font.width(line));
        }
        return lines.isEmpty() ? 0 : dw + 10;
    }

    private static int descriptionHeight(List<String> lines) {
        return 2 + lines.size() * 10;
    }

    private static void description(HudFrame f, List<String> lines, int top) {
        if (lines.isEmpty()) {
            return;
        }
        int dw = descriptionWidth(f.font, lines);
        Ui.plate(f.g, Math.round(f.gw / 2.0F - dw / 2.0F), top, dw, descriptionHeight(lines), Ui.alpha(Ui.INK, 0.82F), 2);
        for (int i = 0; i < lines.size(); i++) {
            Ui.textCentered(f.g, f.font, lines.get(i), f.gw / 2, top + 2 + i * 10, Ui.PAPER, true);
        }
    }
}
