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
import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * The wildcard on the HUD, from countdown to expiry.
 *
 * <ul>
 * <li>Countdown digits (centre slot, last five seconds before a draw): one large digit per second with a lime offset
 * shadow; each digit lands at its largest and drops back in two-frame steps, and for three frames the previous digit
 * stays behind it in magenta. A tick plays per digit, a different one on the last, over a five-second riser that
 * starts with the first digit and stops if the countdown goes away without a draw.</li>
 * <li>Reveal (centre slot, on the draw packet): the card drops in fast-then-slow with one lime band frame and a
 * four-frame magenta outline, flips in one-frame width steps from its striped back ("?") to the lime face (name,
 * lean, big-event mark) and shows the whole description below; in a small window, where it would cover a panel of
 * the left column, the description wraps narrower and stays centred under the card, so the right-hand column keeps
 * its room, and only where that leaves too little does it move just right of that panel. The face is the hit: the
 * impact sounds, the world punches in and shakes ({@link ScreenFx}), burns out to white on one frame and turns red
 * for blue for two (the rules just changed; both only with one-frame flashes allowed), and shards in the HUD's and
 * the sides' colours fly off the card, slowing and falling, for about half a second. The face holds until the server
 * activates the card (the intro packet), at least 1.75 s, then the card collapses upward in four one-frame steps.</li>
 * <li>Current card (top left, from the intro packet until the card ends), the reveal's face docked as a card: a lime
 * head with the card's pixel icon, its name and the time left (the head turns magenta with one paper frame for the
 * last ten seconds), and under it a dark body with the whole description, the lean ribbon down the right edge
 * and a fuse of the time left along the bottom. The head slides in from the left fast-then-slow as the reveal leaves,
 * paper for its first frame, and the body unrolls under it in three one-frame steps; at the end the body rolls up
 * and the head leaves to the left in steps. It sits left of the rail and chips when there is room, otherwise below
 * them. While a duel's band runs across the upper third of the screen (the countdown, the slam of the fight and the
 * bar sliding up), the body rolls up into the head the same way and unrolls once the band is gone; the panels below
 * keep their place, so none of them moves up under the band.</li>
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
    /**
     * The narrowest the reveal's description is wrapped to in a small window to keep clear of the left column: centred
     * under the card while that leaves this much, otherwise just right of the panel; with less room there as well it
     * stays as it is.
     */
    private static final int MIN_SIDE_TEXT = 120;
    /** From the draw packet to the frame the card shows its face: six frames of drop, three of flip. */
    static final long FACE_MS = Math.round(9 * Ui.FRAME_MS);
    /** How long the world moves after the face. */
    private static final long HIT_MS = 420L;
    private static final long SHARDS_MS = 520L;
    private static final int SHARDS = 16;
    private static final int[] SHARD_COLORS = {Ui.LIME, Ui.PAPER, Ui.MAG, Ui.HUNT, Ui.RUN, Ui.LIME};
    /** The riser starts with the first digit only when that much of the countdown is left (not when joining late). */
    private static final long RISER_FROM_MS = 4600L;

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
    /** Whether a duel's band holds the upper third of the screen, and since when: the card's body rolls up under it. */
    private static boolean folded;
    private static long foldedAt = -100_000L;
    private static int lastDigit = -1;
    /** The riser under the countdown, and the draw (its deadline) it rises to. */
    private static SoundInstance riser;
    private static long riserFor = -1L;
    private static boolean hitPlayed = true;

    private WildcardDrawOverlay() {
    }

    /** Draw packet: the reveal of {@code wildcardId} starts now. */
    public static void start(String wildcardId) {
        revealId = wildcardId == null ? "" : wildcardId;
        revealAt = Ui.now();
        introArrivedAt = -1L;
        lastDigit = -1;
        hitPlayed = false;
        // The riser has reached its top: it ends by itself now.
        riser = null;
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
        folded = false;
        foldedAt = -100_000L;
        Sfx.stop(riser);
        riser = null;
        riserFor = -1L;
        hitPlayed = true;
    }

    /**
     * The round stopped or ended: a reveal still on screen goes at once, with its impact and the riser, and the current
     * card folds away. The server cancels a drawn card that has not started yet.
     */
    static void roundLeft(long now) {
        revealId = "";
        revealAt = -100_000L;
        introArrivedAt = -1L;
        lastDigit = -1;
        hitPlayed = true;
        Sfx.stop(riser);
        riser = null;
        if (introVisible && !introHiding) {
            introHiding = true;
            cardHideAt = now;
        }
    }

    /** True while the riser under the countdown plays; for the tests. */
    public static boolean riserPlaying() {
        return Sfx.playing(riser);
    }

    /** True while the reveal is on screen (the "next wildcard" chip waits for it). */
    static boolean revealing(long now) {
        long rt = now - revealAt;
        return !revealId.isEmpty() && rt >= 0 && rt <= revealDuration() + REVEAL_OUT_MS;
    }

    private static long revealDuration() {
        return introArrivedAt >= 0 ? Math.max(REVEAL_MS, introArrivedAt - revealAt) : REVEAL_HOLD_MAX_MS;
    }

    /** True while the countdown to the next wildcard shows (its last five seconds). */
    static boolean countingDown(HudFrame f) {
        long rem = GameHud.NEXT_CARD.left(f.now);
        return f.state == GameState.RUNNING && rem > 0 && rem <= 5000 && f.sync != null && TopRail.paceOn(f.sync.config());
    }

    /**
     * Every frame, also while the HUD is hidden: the riser starts with the countdown and stops when the countdown goes
     * away without a draw; the impact plays on the frame the card shows its face. The card's full duration is the
     * largest remaining time reported for it.
     */
    static void tick(HudFrame f) {
        boolean counting = countingDown(f);
        long deadline = GameHud.NEXT_CARD.at();
        if (counting && riser == null && riserFor != deadline && GameHud.NEXT_CARD.left(f.now) > RISER_FROM_MS) {
            riserFor = deadline;
            riser = Sfx.start(Sfx.RISER, 1.0F, 0.55F);
        } else if (!counting && riser != null && !revealing(f.now)) {
            Sfx.stop(riser);
            riser = null;
        }
        if (!hitPlayed && f.now - revealAt >= FACE_MS) {
            hitPlayed = true;
            if (revealing(f.now)) {
                Sfx.play(Sfx.IMPACT, 1.0F, 0.75F);
            }
        }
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
        // A duel's band runs across the upper third and would cover the description: the body rolls up under it and
        // unrolls after. A player waiting to respawn sees the death band instead, so their card stays open.
        boolean band = DuelHud.bandShown(f.now) && !DeathWaitOverlay.bandShown(f);
        if (band != folded) {
            folded = band;
            foldedAt = f.now;
        }
        long foldDt = f.now - foldedAt;
        float fold = folded ? Ui.steps(foldDt, 1, 0.6F, 0.25F, 0.0F) : Ui.steps(foldDt, 1, 0.0F, 0.35F, 0.7F, 1.0F);
        open = Math.min(open, fold);
        // The panels below keep the open card's height, so they do not move up under the band.
        f.leftBottom = y + h;
        f.cardX = x;
        f.cardW = cw;
        // What the band leaves of the card, for the layout checks; the whole card when no band runs.
        f.box("card", Math.max(x, inset), y, cw, HEAD_H + Math.round(bodyH * fold));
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
        String label = HudLayout.tr("hud2.countdown.label");
        Ui.textCentered(g, font, label, Math.round(cx), y + 33, Ui.MUTED, true);
        // A drop alert, the kill feed and the points toasts keep clear of it, as of a card's reveal.
        int half = Math.max(font.width(label), font.width(s) * 4) / 2 + 3;
        f.revealRight = Math.max(f.revealRight, Math.round(cx) + half);
        f.revealBottom = Math.max(f.revealBottom, y + COUNTDOWN_H);
        f.box("countdown", Math.round(cx) - half, y, 2 * half, COUNTDOWN_H);
    }

    /** From the top of the countdown's digit to below its label. */
    private static final int COUNTDOWN_H = 44;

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

    /** Adds the world's hit at the card's face for {@link ScreenFx}. */
    static void fx(long now, float[] values) {
        long rt = now - revealAt - FACE_MS;
        if (revealId.isEmpty() || rt < 0 || rt >= HIT_MS || Ui.reduce()) {
            return;
        }
        values[ScreenFx.PUNCH] = Math.max(values[ScreenFx.PUNCH], 0.9F * ScreenFx.pulse(rt, 60));
        values[ScreenFx.EDGES] = Math.max(values[ScreenFx.EDGES], 0.5F * ScreenFx.pulse(rt, 160));
        float shake = 0.7F * ScreenFx.pulse(rt, 80);
        values[ScreenFx.SHAKE_X] += shake * ScreenFx.shake(rt, 6);
        values[ScreenFx.SHAKE_Y] += shake * ScreenFx.shake(rt, 7);
        if (Ui.flashes()) {
            values[ScreenFx.WHITE] = Math.max(values[ScreenFx.WHITE], 0.6F * ScreenFx.strike(rt, Long.MAX_VALUE, 0.0));
            values[ScreenFx.DARK] = Math.max(values[ScreenFx.DARK], 0.7F * ScreenFx.afterDark(rt));
            if (rt < 2 * Ui.FRAME_MS) {
                values[ScreenFx.SWAP_RB] = 1.0F;
            }
        }
    }

    /** Shows the reveal as it is {@code elapsedMs} after the draw packet, without its sounds: for screenshots. */
    public static void seekReveal(long elapsedMs) {
        revealAt = Ui.now() - elapsedMs;
        hitPlayed = true;
    }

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
        // The settled card and its description, so the right-hand column can keep clear of them. In a small window,
        // where the description would cover a panel of the left column, it wraps narrower and stays centred, so it
        // reaches no further right than before and the kill feed keeps its room beside it; only where that leaves too
        // little does it move just right of the panel.
        String text = I18n.get(HunterWildcardText.wildcardDescriptionKey(revealId));
        List<String> lines = descriptionLines(f, text);
        int top = baseY + CARD_H + 3;
        float textMid = f.gw / 2.0F;
        int left = lines.isEmpty() ? 0 : f.leftColumnRight(top, top + descriptionHeight(lines));
        if (textMid - descriptionWidth(font, lines) / 2.0F < left) {
            // Narrower lines run longer, so the panels are looked up again down to the tallest the description gets.
            left = Math.max(left, f.leftColumnRight(top, top + descriptionHeight(Ui.wrap(font, text, MIN_SIDE_TEXT, MAX_LINES))));
            int room = (int) (2 * (textMid - left)) - 10;
            if (room >= MIN_SIDE_TEXT) {
                lines = Ui.wrap(font, text, room, MAX_LINES);
            } else if (f.gw - left - 14 >= MIN_SIDE_TEXT) {
                lines = Ui.wrap(font, text, Math.min(f.gw - left - 14, 240), MAX_LINES);
                textMid = Math.max(textMid, left + descriptionWidth(font, lines) / 2.0F);
            }
        }
        int center = Math.round(f.gw / 2.0F);
        int boxLeft = center - cw / 2 - 3;
        int boxRight = center + cw / 2 + 3;
        int bottom = baseY + CARD_H;
        if (!lines.isEmpty()) {
            int dw = descriptionWidth(font, lines);
            int dx = Math.round(textMid - dw / 2.0F);
            bottom = top + descriptionHeight(lines);
            boxLeft = Math.min(boxLeft, dx - 3);
            boxRight = Math.max(boxRight, dx + dw + 3);
            f.box("reveal_text", dx, top, dw, bottom - top);
        }
        f.revealRight = Math.max(f.revealRight, boxRight);
        f.revealBottom = Math.max(f.revealBottom, bottom);
        f.box("reveal", boxLeft, baseY, boxRight - boxLeft, bottom - baseY);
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
            description(f, lines, y + CARD_H + 3, textMid);
        }
        shards(f, rt - FACE_MS, Math.round(f.gw / 2.0F), y + CARD_H / 2, cw);
    }

    /**
     * Shards off the card from the frame of its face: each leaves the card's edge outward, slows fast-then-slow and
     * falls, moving once a frame, and thins out over its last third. Fixed for one reveal, different for the next.
     */
    private static void shards(HudFrame f, long st, int cx, int cy, int cw) {
        if (st < 0 || st >= SHARDS_MS || Ui.reduce()) {
            return;
        }
        int frames = (int) (st / Ui.FRAME_MS);
        float life = st / (float) SHARDS_MS;
        long seed = revealAt * 31 + revealId.hashCode();
        for (int i = 0; i < SHARDS; i++) {
            double u = hash(seed, i, 0);
            double v = hash(seed, i, 1);
            // A point on the card's outline, and the way out from the card's middle through it.
            double sx = (u - 0.5) * cw;
            double sy = (v < 0.5 ? -1 : 1) * CARD_H / 2.0 * (0.6 + 0.4 * hash(seed, i, 2));
            double len = Math.hypot(sx / (cw / 2.0), sy / (CARD_H / 2.0));
            double dx = sx / Math.max(0.001, len) / (cw / 2.0);
            double dy = sy / Math.max(0.001, len) / (CARD_H / 2.0);
            double speed = 3.0 + 5.0 * hash(seed, i, 3);
            double travel = speed * (1.0 - Math.pow(0.82, frames)) / 0.18;
            double x = cx + sx + dx * travel * 1.6;
            double y = cy + sy + dy * travel + 0.05 * frames * frames;
            int size = 2 + (int) (hash(seed, i, 4) * 3);
            int color = SHARD_COLORS[i % SHARD_COLORS.length];
            float alpha = life < 0.66F ? 1.0F : (1.0F - life) / 0.34F;
            Ui.fill(f.g, (int) Math.round(x), (int) Math.round(y), (int) Math.round(x) + size, (int) Math.round(y) + Math.max(1, size - 1),
                    Ui.alpha(color, alpha));
        }
    }

    /** A number in 0..1 fixed for the seed, shard and use. */
    private static double hash(long seed, int i, int use) {
        double h = Math.sin(seed * 0.000_131 + i * 12.9898 + use * 78.233) * 43758.5453;
        return h - Math.floor(h);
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

    /** The description's plate and lines, centred on {@code mid}. */
    private static void description(HudFrame f, List<String> lines, int top, float mid) {
        if (lines.isEmpty()) {
            return;
        }
        int dw = descriptionWidth(f.font, lines);
        Ui.plate(f.g, Math.round(mid - dw / 2.0F), top, dw, descriptionHeight(lines), Ui.alpha(Ui.INK, 0.82F), 2);
        for (int i = 0; i < lines.size(); i++) {
            Ui.textCentered(f.g, f.font, lines.get(i), Math.round(mid), top + 2 + i * 10, Ui.PAPER, true);
        }
    }
}
