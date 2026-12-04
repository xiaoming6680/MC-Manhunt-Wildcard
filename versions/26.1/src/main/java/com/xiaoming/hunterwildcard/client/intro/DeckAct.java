package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/**
 * Step 3, wildcards: a deck the player draws from, with the same countdown, drop, flip and description the HUD shows
 * in a round, so the real draw is familiar. A drawn card flies from the deck along an arc, flips to its face, sheds
 * shards and shakes the stage ("rules changed"); a big event lays magenta hazard stripes behind it. A few cards act
 * out their effect for a moment: World Tilt tips the card, Tiny Players shrinks it, Flash sends speed lines across,
 * Backrooms! washes the stage yellow. After a short hold the card docks in the corner as the HUD's current card, with a
 * note that the active card stays at the top left of the screen. The deck can be drawn again; each draw is a card not
 * drawn yet.
 */
final class DeckAct implements Act {
    private static final long DIGIT_MS = 320L;
    private static final long FLIGHT = 3 * DIGIT_MS;
    private static final long FLIP = Math.round(10 * Ui.FRAME_MS);
    private static final long FACE_DONE = FLIP + Math.round(7 * Ui.FRAME_MS);
    private static final long HOLD_MS = 2600L;
    private static final int DECK_W = 76;
    private static final int DECK_H = 26;
    private static final int HEAD_H = 14;
    private static final long NEVER = -100_000L;

    private final Random random = new Random();
    private final List<String> drawn = new ArrayList<>();
    private String card;
    private long drawAt = NEVER;
    private int cued;
    private String docked;
    private long dockedAt = NEVER;

    @Override
    public String chip() {
        return IntroScreen.tr("intro.step.deck");
    }

    @Override
    public String title(IntroScreen s) {
        return IntroScreen.tr("intro.deck.title");
    }

    @Override
    public String sub(IntroScreen s) {
        return IntroScreen.tr("intro.deck.sub");
    }

    @Override
    public boolean done() {
        return docked != null || card != null && Ui.now() - drawAt >= FLIGHT + FACE_DONE;
    }

    @Override
    public boolean keyPressed(IntroScreen s, KeyEvent input) {
        if (input.key() == GLFW.GLFW_KEY_SPACE) {
            draw();
            return true;
        }
        return false;
    }

    private boolean busy(long now) {
        return card != null && now - drawAt < FLIGHT + FACE_DONE;
    }

    private void draw() {
        long now = Ui.now();
        if (busy(now)) {
            return;
        }
        if (card != null) {
            dock(now);
        }
        if (drawn.size() >= WildcardCatalog.CARDS.size()) {
            drawn.clear();
        }
        List<String> left = new ArrayList<>();
        for (WildcardCatalog.Card c : WildcardCatalog.CARDS) {
            if (!drawn.contains(c.id())) {
                left.add(c.id());
            }
        }
        card = left.get(random.nextInt(left.size()));
        drawn.add(card);
        drawAt = now;
        cued = 0;
    }

    private void dock(long now) {
        docked = card;
        dockedAt = now;
        card = null;
    }

    private void cue(long e, long at, int bit, Runnable action) {
        if (e >= at && (cued & 1 << bit) == 0) {
            cued |= 1 << bit;
            if (e - at < 250) {
                action.run();
            }
        }
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        long now = Ui.now();
        if (card != null && now - drawAt > FLIGHT + FACE_DONE + HOLD_MS) {
            dock(now);
        }
        int deckX = st.x() + 18;
        int deckY = st.cy() - DECK_H / 2 + 6;
        int areaX = deckX + DECK_W + 14;
        int areaW = st.right() - 10 - areaX;
        int rcx = areaX + areaW / 2;
        int ry = st.y() + 32;
        long e = card == null ? -1 : now - drawAt;
        long rt = e - FLIGHT;
        if (card != null && rt >= FACE_DONE) {
            effects(g, st, areaX, areaW, ry, rt - FACE_DONE, now);
        }
        docked(s, g, st, now);
        deck(s, g, st, deckX, deckY, now);
        if (card == null) {
            emptySlot(s, g, rcx, ry);
        } else if (e < FLIGHT) {
            countdown(s, g, rcx, ry, e);
        } else {
            reveal(s, g, st, deckX, deckY, areaX, areaW, rcx, ry, rt);
        }
    }

    // ---------------------------------------------------------------- deck and docked card

    /** Four backs stacked two pixels apart; the top one lifts under the mouse. */
    private void deck(IntroScreen s, GuiGraphicsExtractor g, Stage st, int x, int y, long now) {
        Font font = s.font();
        boolean hover = s.mouseIn(x - 6, y - 8, x + DECK_W + 2, y + DECK_H + 2) && !busy(now);
        for (int i = 3; i >= 0; i--) {
            int lift = i == 0 && hover ? 2 : 0;
            IntroDraw.cardBack(g, font, x - i * 2, y - i * 2 - lift, DECK_W, DECK_H, i == 0 && hover ? (int) (now / 120L) : 0);
        }
        if (hover) {
            Ui.frame(g, x - 1, y - 3, DECK_W + 2, DECK_H + 2, Ui.PAPER);
        }
        String count = IntroScreen.tr("intro.deck.count", WildcardCatalog.CARDS.size());
        Ui.textCentered(g, font, count, x + DECK_W / 2, y + DECK_H + 5, Ui.MUTED, false);
        if (card == null) {
            boolean on = Ui.reduce() || now / 500L % 2 == 0;
            String hint = IntroScreen.tr(docked == null ? "intro.deck.click" : "intro.deck.again");
            List<String> lines = Ui.wrap(font, hint, DECK_W + 30, 2);
            for (int i = 0; i < lines.size(); i++) {
                Ui.textCentered(g, font, lines.get(i), x + DECK_W / 2, y + DECK_H + 16 + i * 10, on ? Ui.LIME : Ui.alpha(Ui.LIME, 0.5F), false);
            }
        }
        s.hit("deck", x - 6, y - 8, x + DECK_W + 2, y + DECK_H + 2, this::draw);
    }

    /** The HUD's current card in miniature: lime head with icon, name and time left, sliding in from the left. */
    private void docked(IntroScreen s, GuiGraphicsExtractor g, Stage st, long now) {
        if (docked == null) {
            return;
        }
        Font font = s.font();
        long dt = now - dockedAt;
        int w = 128;
        int x = st.x() + 8 - Math.round((w + 10) * (1 - Ui.remain(dt, 0.7)));
        int y = st.y() + 8;
        Ui.plate(g, x, y, w, HEAD_H, Ui.first(dt) ? Ui.PAPER : Ui.LIME, 3);
        Ui.fill(g, x + 2, y + 1, x + 14, y + HEAD_H - 1, Ui.INK);
        Icons.draw(g, Icons.forWildcard(docked), x + 4, y + 3, 1);
        long left = Math.max(0, 180 - dt / 1000L);
        String time = Ui.mmss(left);
        Ui.text(g, font, time, x + w - 5 - font.width(time), y + 3, Ui.INK, false);
        String name = HunterWildcardText.wildcardName(docked).getString();
        Ui.text(g, font, Ui.fit(font, name, w - 30 - font.width(time)), x + 18, y + 3, Ui.INK, false);
        Ui.fill(g, x, y + HEAD_H + 1, x + w, y + HEAD_H + 3, Ui.alpha(Ui.PAPER, 0.12F));
        Ui.fill(g, x, y + HEAD_H + 1, x + Math.round(w * left / 180.0F), y + HEAD_H + 3, Ui.LIME);
        if (dt > 6 * Ui.FRAME_MS || Ui.reduce()) {
            int px = st.x() + 8 + w + 8;
            int step = Ui.reduce() ? 0 : (int) (now / 160L % 3);
            Ui.chevron(g, px - step, y + 3, -1, Ui.LIME, 8);
            String note = IntroScreen.tr("intro.deck.docked");
            Ui.textFit(g, font, note, px + 10, y + 3, st.right() - px - 10 - 90, Ui.MUTED, false);
        }
    }

    /** An empty card slot where the drawn card will land. */
    private static void emptySlot(IntroScreen s, GuiGraphicsExtractor g, int cx, int y) {
        int w = 132;
        int x = cx - w / 2;
        Ui.frame(g, x, y, w, IntroDraw.CARD_H, Ui.alpha(Ui.PAPER, 0.12F));
        Ui.stripes(g, x + 2, y + 2, w - 4, IntroDraw.CARD_H - 4, Ui.alpha(Ui.PAPER, 0.03F), 0);
        Ui.textCentered(g, s.font(), "?", cx, y + IntroDraw.CARD_H / 2 - 4, Ui.DIM, false);
    }

    /** 3, 2, 1 where the card will land, as the HUD counts down a draw, with a tick for each digit. */
    private void countdown(IntroScreen s, GuiGraphicsExtractor g, int cx, int y, long e) {
        Font font = s.font();
        int index = (int) Math.min(2, e / DIGIT_MS);
        for (int i = 0; i <= index; i++) {
            int bit = i;
            cue(e, i * DIGIT_MS, bit, () -> Sfx.play(bit == 2 ? Sfx.TICK_LAST : Sfx.TICK, 1.0F, 0.55F));
        }
        int n = 3 - index;
        long dd = e - index * DIGIT_MS;
        float k = Ui.steps(dd, 2, 5.2F, 4.6F, 4.0F);
        if (Ui.first(dd, 3) && n < 3) {
            String previous = Integer.toString(n + 1);
            Ui.big(g, font, previous, cx - font.width(previous) * 2.0F, y - 3, 4, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        String digit = Integer.toString(n);
        IntroDraw.digit(g, font, digit, cx - font.width(digit) * k / 2, y + (4 - k) * 3.5F, k);
        Ui.textCentered(g, font, IntroScreen.tr("hud2.countdown.label"), cx, y + 36, Ui.MUTED, true);
    }

    // ---------------------------------------------------------------- reveal

    private static String lean(String id) {
        WildcardCatalog.Card c = WildcardCatalog.get(id);
        if (c == null) {
            return "";
        }
        String lean = IntroScreen.tr("console.wild.lean." + c.lean().name().toLowerCase(Locale.ROOT));
        return c.event() ? IntroScreen.tr("console.wild.event") + "  " + lean : lean;
    }

    private static int leanColor(String id) {
        WildcardCatalog.Card c = WildcardCatalog.get(id);
        if (c == null) {
            return Ui.MUTED;
        }
        return switch (c.lean()) {
            case HUNTER -> Ui.HUNT;
            case RUNNER -> Ui.RUN;
            default -> Ui.MUTED;
        };
    }

    private static boolean event(String id) {
        WildcardCatalog.Card c = WildcardCatalog.get(id);
        return c != null && c.event();
    }

    /** The card flying from the deck along an arc, growing, flipping, then its description and "rules changed". */
    private void reveal(IntroScreen s, GuiGraphicsExtractor g, Stage st, int deckX, int deckY, int areaX, int areaW, int rcx,
            int ry, long rt) {
        Font font = s.font();
        cue(rt + FLIGHT, FLIGHT, 3, () -> Sfx.play(Sfx.REVEAL, 0.7F));
        cue(rt + FLIGHT, FLIGHT + FACE_DONE, 4, () -> landed(s, rcx, ry + IntroDraw.CARD_H / 2));
        String name = HunterWildcardText.wildcardName(card).getString();
        String lean = lean(card);
        int cw = Math.min(areaW - 8, IntroDraw.faceWidth(font, name, "WILDCARD", lean));
        float f = Ui.remain(rt, 0.66);
        float fromX = deckX + DECK_W / 2.0F;
        float fromY = deckY + DECK_H / 2.0F;
        float toY = ry + IntroDraw.CARD_H / 2.0F;
        float cx = fromX + (rcx - fromX) * f;
        float cy = fromY + (toY - fromY) * f - (float) Math.sin(f * Math.PI) * 18;
        float start = DECK_W / (float) cw;
        float scale = start + (1 - start) * f;
        long flip = rt - FLIP;
        float sx = flip < 0 ? 1.0F : Ui.steps(flip, 1, 0.75F, 0.42F, 0.12F, 0.12F, 0.42F, 0.75F, 1.0F);
        boolean face = flip >= 3 * Ui.FRAME_MS || Ui.reduce();
        long after = rt - FACE_DONE;
        float tilt = after >= 0 && WildcardIds.WORLD_TILT.equals(card) ? Ui.steps(after, 5, 0.12F, -0.09F, 0.06F, -0.03F, 0.0F) : 0.0F;
        float tiny = after >= 0 && WildcardIds.TINY_PLAYERS.equals(card) ? Ui.steps(after, 5, 0.75F, 0.55F, 0.55F, 0.55F, 0.55F, 0.75F, 1.0F) : 1.0F;
        if (event(card) && face) {
            int phase = Ui.reduce() ? 0 : (int) (Ui.now() / 90L);
            Ui.stripes(g, areaX, ry - 4, areaW, IntroDraw.CARD_H + 8, Ui.alpha(Ui.MAG, 0.4F), phase);
        }
        if (Ui.first(flip)) {
            Ui.fill(g, st.x() + 1, ry - 6, st.right() - 1, ry + IntroDraw.CARD_H + 6, Ui.alpha(Ui.LIME, 0.22F));
        }
        if (Ui.first(flip, 4)) {
            Ui.frame(g, rcx - cw / 2 - 3, ry - 4, cw, IntroDraw.CARD_H, Ui.MAG);
        }
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate(tilt);
        g.pose().scale(scale * sx * tiny, scale * tiny);
        g.pose().translate(-cw / 2.0F, -IntroDraw.CARD_H / 2.0F);
        if (face) {
            IntroDraw.cardFace(g, font, 0, 0, cw, "WILDCARD", lean, name, Ui.first(after) ? Ui.PAPER : Ui.LIME);
            int ribbon = leanColor(card);
            Ui.fill(g, cw - 4, 8, cw - 1, IntroDraw.CARD_H - 8, ribbon);
        } else {
            IntroDraw.cardBack(g, font, 0, 0, cw, IntroDraw.CARD_H, 0);
        }
        g.pose().popMatrix();
        if (after >= 0) {
            description(s, g, rcx, ry + IntroDraw.CARD_H + 5, Math.min(240, areaW - 12));
            changed(s, g, st, after);
        }
    }

    private void landed(IntroScreen s, int cx, int cy) {
        Sfx.play(event(card) ? Sfx.ALERT : Sfx.SWAP, event(card) ? 0.55F : 0.45F);
        float[][] v = {{-2.4F, -1.6F}, {2.2F, -1.9F}, {-1.2F, -2.6F}, {1.3F, -2.4F}, {-2.8F, -0.3F}, {2.9F, -0.5F}, {-0.4F, -3.0F}, {0.5F, -2.8F}};
        for (int i = 0; i < v.length; i++) {
            int color = i % 3 == 0 ? Ui.PAPER : i % 3 == 1 ? Ui.LIME : Ui.MAG;
            s.fx().shard(cx + Math.round(v[i][0] * 10), cy + Math.round(v[i][1] * 3), v[i][0], v[i][1], i < 3 ? 3 : 2, color, 0);
        }
    }

    /** The card's whole description on an ink plate under it (as under the HUD reveal). */
    private void description(IntroScreen s, GuiGraphicsExtractor g, int cx, int top, int width) {
        Font font = s.font();
        List<String> lines = Ui.wrap(font, I18n.get(HunterWildcardText.wildcardDescriptionKey(card)), width, 6);
        if (lines.isEmpty()) {
            return;
        }
        int dw = 0;
        for (String line : lines) {
            dw = Math.max(dw, font.width(line));
        }
        dw += 10;
        Ui.plate(g, cx - dw / 2, top, dw, 2 + lines.size() * 10, Ui.alpha(Ui.INK, 0.85F), 2);
        for (int i = 0; i < lines.size(); i++) {
            Ui.textCentered(g, font, lines.get(i), cx, top + 2 + i * 10, Ui.PAPER, true);
        }
    }

    /** "Rules changed": a magenta slab in the stage's top right corner, landing large and dropping back. */
    private static void changed(IntroScreen s, GuiGraphicsExtractor g, Stage st, long after) {
        Font font = s.font();
        String label = IntroScreen.tr("intro.deck.changed");
        int w = font.width(label) + 14;
        int x = st.right() - 8 - w;
        int y = st.y() + 8;
        float pop = Ui.pop(after, Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(x + w / 2.0F, y + 6);
        g.pose().scale(pop, pop);
        g.pose().translate(-(x + w / 2.0F), -(y + 6));
        boolean inv = Ui.first(after);
        Ui.slab(g, x, y, w, 12, inv ? Ui.PAPER : Ui.MAG);
        Ui.text(g, font, label, Ui.slabCenterX(font, label, x, y, w, 12, y + 2, 1), y + 2, inv ? Ui.INK : Ui.PAPER, false);
        g.pose().popMatrix();
    }

    /** The few cards that act out their effect for a moment behind the card. */
    private void effects(GuiGraphicsExtractor g, Stage st, int areaX, int areaW, int ry, long after, long now) {
        if (Ui.reduce()) {
            return;
        }
        if (WildcardIds.BACKROOMS.equals(card) && after < 50 * Ui.FRAME_MS) {
            Ui.fill(g, st.x() + 1, st.y() + 1, st.right() - 1, st.bottom() - 1, Ui.alpha(0xFFE3C75A, 0.2F));
            Ui.stripes(g, st.x() + 1, st.y() + 1, st.w() - 2, st.h() - 2, Ui.alpha(0xFFE3C75A, 0.06F), 0);
        }
        if (WildcardIds.FLASH.equals(card) && after < 40 * Ui.FRAME_MS) {
            for (int i = 0; i < 6; i++) {
                int y = st.y() + 12 + i * (st.h() - 24) / 6;
                int x = st.x() + (int) ((after * 0.9F + i * 53) % st.w());
                int len = 24 + i % 3 * 10;
                Ui.fill(g, Math.max(st.x() + 1, x - len), y, Math.min(st.right() - 1, x), y + 1, Ui.alpha(Ui.LIME, 0.6F));
            }
        }
    }
}
