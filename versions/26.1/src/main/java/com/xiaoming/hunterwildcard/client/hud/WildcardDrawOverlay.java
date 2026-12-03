package com.xiaoming.hunterwildcard.client.hud;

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
 * lean, big-event mark) and shows the description below. The face holds until the server activates the card (the
 * intro packet), at least 1.75 s, then the card collapses upward in four one-frame steps.</li>
 * <li>Current card (top left, from the intro packet until the card ends): name, remaining time (magenta in the last
 * ten seconds), up to three description lines and a lime bar of the time left. It slides in from the left
 * fast-then-slow as the reveal leaves, the name lime for two frames, and leaves to the left in four one-frame steps.
 * It sits left of the rail and chips when there is room, otherwise below them.</li>
 * </ul>
 */
public final class WildcardDrawOverlay {
    private static final long REVEAL_MS = 1750L;
    /** Longest hold of the revealed face while waiting for the server to activate the card. */
    private static final long REVEAL_HOLD_MAX_MS = 5200L;
    private static final long REVEAL_OUT_MS = 120L;
    private static final long CARD_OUT_MS = 300L;
    private static final int CARD_H = 40;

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
        // The chips can be much wider than the rail; measuring against the rail alone let them run under the card.
        int room = f.topLeft - inset - 6;
        boolean beside = room >= 108;
        int cw = Math.min(beside ? Math.min(150, room) : 140, f.gw - 2 * inset);
        int y = beside ? inset : Math.max(inset, f.topBottom + 4);
        List<String> lines = Ui.wrap(font, HudLayout.spec(introDescription), cw - 12, 3);
        int h = 26 + lines.size() * 10 + 5;
        int x = inset - Math.round((cw + 10) * (1 - Ui.remain(dt, 0.7)));
        if (introHiding) {
            x = inset - Math.round(Ui.steps(hideDt, 1, 0.0F, 20.0F, 60.0F, 200.0F));
        }
        f.leftBottom = y + h;
        f.box("card", Math.max(x, inset), y, cw, h);
        Ui.plate(g, x, y, cw, h, HudLayout.panel(0.0F), 3);
        Ui.fill(g, x, y + 3, x + 2, y + h - 3, Ui.LIME);
        Ui.spaced(g, font, HudLayout.tr("hud2.micro.wildcard"), x + 7, y + 4, Ui.DIM, 1);
        long rem = GameHud.CARD_END.left(f.now);
        if (rem >= 0) {
            String r = HudLayout.clock(rem);
            Ui.text(g, font, r, x + cw - 6 - font.width(r), y + 4, rem < 10_000 ? Ui.MAG : Ui.LIME, false);
        }
        Ui.text(g, font, Ui.fit(font, name(introId), cw - 14), x + 7, y + 13, Ui.first(dt, 2) ? Ui.LIME : Ui.PAPER, true);
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), x + 7, y + 24 + i * 10, Ui.MUTED, false);
        }
        Ui.fill(g, x + 7, y + h - 3, x + cw - 6, y + h - 2, Ui.alpha(Ui.PAPER, 0.12F));
        if (rem >= 0 && cardTotalSeconds > 0) {
            float left = Math.clamp(rem / (cardTotalSeconds * 1000.0F), 0.0F, 1.0F);
            Ui.fill(g, x + 7, y + h - 3, x + 7 + Math.round((cw - 13) * left), y + h - 2, Ui.LIME);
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
            description(f, I18n.get(HunterWildcardText.wildcardDescriptionKey(revealId)), y + CARD_H + 3);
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

    private static void description(HudFrame f, String text, int top) {
        List<String> lines = Ui.wrap(f.font, text, Math.min(f.gw - 40, 220), 2);
        if (lines.isEmpty()) {
            return;
        }
        int dw = 0;
        for (String line : lines) {
            dw = Math.max(dw, f.font.width(line));
        }
        dw += 10;
        Ui.plate(f.g, Math.round(f.gw / 2.0F - dw / 2.0F), top, dw, 2 + lines.size() * 10, Ui.alpha(Ui.INK, 0.82F), 2);
        for (int i = 0; i < lines.size(); i++) {
            Ui.textCentered(f.g, f.font, lines.get(i), f.gw / 2, top + 2 + i * 10, Ui.PAPER, true);
        }
    }
}
