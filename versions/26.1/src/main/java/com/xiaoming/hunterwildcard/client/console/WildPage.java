package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Lean;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 03 Wildcards: the deck. On top a lean bar (red favours hunters, grey is neutral, blue favours runners; each
 * segment as long as its card count, with a pointer above it for the overall tilt and the middle mark for balance),
 * the deck count and a verdict beside it; below, category tabs with enabled/total counts and a grid of upright cards
 * with a lean ribbon. Big events have a lime frame and a diamond; cards outside the deck lie face down. Hovering a
 * card lifts it and shows the enlarged card (the in-game reveal style) right beside it, joined by a short bar; clicking
 * a card puts it into or takes it out of the draft deck (operators only). Clicking a bar segment shows only that lean.
 *
 * <p>Motion, ported from the prototype ({@code ui-prototype/index.html}, {@code pageWild}): entering the page deals
 * the cards face down one per frame from under the lean bar, fast then slow into place; a card in the deck turns face
 * up once it lands. Adding or removing a card flips it (three frames closing, three opening) and taps it with an
 * inverted face for one frame, while a lean-coloured token jumps between the card and its bar segment. The segment
 * counts change only when the token lands: the segment inverts for one frame, its length slides fast then slow and
 * the pointer swings over with one overshoot. Filtering by lean or category slides the remaining cards to their new
 * places and squashes the leaving ones flat in three frames.</p>
 */
final class WildPage {
    private static final int CARD_W = 48;
    private static final int CARD_H = 54;
    private static final int GAP = 5;
    private static final int PREVIEW_W = 124;
    private static final String[] TABS = {"all", "combat", "mobility", "vision", "world"};
    /** Lean order of the bar, the counts and the colours: hunter, neutral, runner. */
    private static final String[] LEAN_IDS = {"hunter", "neutral", "runner"};
    private static final int[] LEAN_COLORS = {Ui.HUNT, Ui.MUTED, Ui.RUN};
    private static final float[] FLIP = {0.75F, 0.42F, 0.12F, 0.12F, 0.42F, 0.75F, 1.0F};
    private static final float[] TAP = {1.16F, 1.08F, 1.03F, 1.0F};
    private static final float[] SQUASH = {0.66F, 0.33F, 0.08F};
    private static final float[] PREVIEW_POP = {1.12F, 1.05F, 1.0F};
    private static final long FLIP_HALF = (long) (3 * Ui.FRAME_MS);

    private record Leaving(long at, float x, float y) {
    }

    private record Hover(Card card, int x, int y, int w) {
    }

    /** A token waiting for its start time ({@link ConsoleScreen#fxToken} starts at once). */
    private record PendingToken(long at, int x0, int y0, int x1, int y1, int arc, int color, Runnable onLand) {
    }

    /** The pointer's damped swing: position and velocity in units of half the bar. */
    private static final class Spring {
        float x;
        float v;

        Spring(float x) {
            this.x = x;
        }
    }

    private final ConsoleScreen c;

    // Kept while the console is open.
    private String category = "all";
    private String leanFilter = "all";
    private float[] tabLine;

    // Reset every time the page is entered (the cards are dealt again).
    private long wildBase = Long.MIN_VALUE;
    private long dealAt;
    private final Map<String, float[]> cardPos = new HashMap<>();
    private final Set<String> landed = new HashSet<>();
    private final Map<String, Long> flips = new HashMap<>();
    private final Map<String, Leaving> leaving = new HashMap<>();
    private final List<PendingToken> pending = new ArrayList<>();
    private List<String> prevList;
    private int[] balCounts;
    private float[] seg;
    private Spring tilt;
    /** The bar keeps its old counts until the last token in flight has landed. */
    private long frozenUntil;

    // Rebuilt every frame; read by clicks between frames.
    private final Map<String, int[]> cardCenter = new HashMap<>();
    private final Map<String, int[]> panPos = new HashMap<>();
    private Hover hover;
    private long lastFrame;
    private float frameDt = Ui.FRAME_MS;

    private String previewId;
    private long previewIn;
    private long previewSwap;

    WildPage(ConsoleScreen c) {
        this.c = c;
    }

    void render(GuiGraphicsExtractor g) {
        long now = c.t();
        long sinceLast = now - lastFrame;
        frameDt = lastFrame == 0 || sinceLast > 250 ? Ui.FRAME_MS : sinceLast;
        lastFrame = now;
        if (wildBase != c.pageBase()) {
            reset();
        }
        hover = null;
        cardCenter.clear();
        boolean ready = RulesDraft.ready();
        ModConfig cfg = RulesDraft.d();
        String right = ready ? tr("console.wild.pace", paceName(cfg.wildcardPace)) : null;
        c.pageHeader(g, "03", tr("console.tab.wild"), "WILDCARDS", right, ready && cfg.wildcardsOff() ? Ui.MAG : Ui.MUTED);
        int x0 = c.cx0();
        int cw = c.cw();
        if (!ready) {
            Ui.textCentered(g, c.font(), Ui.fit(c.font(), tr("console.wild.no_config"), cw), x0 + cw / 2, 100, Ui.MUTED, false);
            c.draftBar(g);
            return;
        }
        paceTip(right, cfg);
        int y = 31;
        int[] deck = {x0 + 60, y + 20};
        ConsoleScreen.Enter e1 = c.enter(1);
        if (e1.vis()) {
            int x = x0 + e1.dx();
            int bw = Math.min(130, Math.round(cw * 0.44F));
            int tiltN = balance(g, x, y, bw);
            deck = new int[]{x + bw / 2, y + 20};
            deckCount(g, x + bw + 10, y, x0 + cw, tiltN);
        }
        y += 34;
        ConsoleScreen.Enter e2 = c.enter(2);
        if (e2.vis()) {
            tabs(g, x0 + e2.dx(), y, x0 + cw + e2.dx());
        }
        y += 15;
        grid(g, x0, y, cw, deck);
        launchTokens(now);
        c.drawFx(g);
        preview(g);
        c.draftBar(g);
    }

    private void reset() {
        wildBase = c.pageBase();
        dealAt = wildBase + (long) (8 * Ui.FRAME_MS);
        cardPos.clear();
        landed.clear();
        flips.clear();
        leaving.clear();
        pending.clear();
        panPos.clear();
        prevList = null;
        balCounts = counts();
        seg = null;
        tilt = null;
        frozenUntil = 0;
        c.clearFx();
    }

    // ---------------------------------------------------------------- header: pace, lean bar, deck count

    /** The pace in the header explains its timings on hover. */
    private void paceTip(String right, ModConfig cfg) {
        int rx = c.cx0() + c.cw();
        if (c.enter(0).vis() && c.mouseIn(rx - c.font().width(right), 12, rx, 24)) {
            c.tipAtMouse(paceText(cfg));
        }
    }

    /**
     * Lean bar: three segments sized by card count, the count written inside; a pointer above marks the overall
     * tilt against the middle mark. Only axis-aligned rectangles, so nothing is jagged on the pixel grid. Returns
     * runner-leaning minus hunter-leaning cards.
     */
    private int balance(GuiGraphicsExtractor g, int x, int y, int w) {
        Font font = c.font();
        if (balCounts == null || Ui.reduce() || c.t() > frozenUntil) {
            balCounts = counts();
        }
        int[] cnt = balCounts;
        if (seg == null) {
            seg = new float[]{cnt[0], cnt[1], cnt[2]};
        }
        for (int i = 0; i < 3; i++) {
            seg[i] = ease(seg[i], cnt[i], 0.6);
        }
        float sum = Math.max(1, seg[0] + seg[1] + seg[2]);
        int barY = y + 8;
        int bh = 10;
        int wH = Math.round(w * seg[0] / sum);
        int wR = Math.round(w * seg[2] / sum);
        int wN = w - wH - wR;
        int[] starts = {x, x + wH, x + wH + wN};
        int[] widths = {wH, wN, wR};
        panPos.clear();
        Ui.fill(g, x - 1, barY - 1, x + w + 1, barY + bh + 1, Ui.INK);
        for (int i = 0; i < 3; i++) {
            segment(g, i, starts[i], widths[i], x, barY, bh, cnt[i]);
        }
        int cx = Math.round(x + w / 2.0F);
        Ui.fill(g, cx, barY - 3, cx + 1, barY, Ui.alpha(Ui.PAPER, 0.45F));
        Ui.fill(g, cx, barY + bh, cx + 1, barY + bh + 3, Ui.alpha(Ui.PAPER, 0.45F));
        float target = Math.max(-1, Math.min(1, (cnt[2] - cnt[0]) / (float) Math.max(1, cnt[0] + cnt[2])));
        if (tilt == null) {
            tilt = new Spring(target);
        }
        springStep(tilt, target);
        int nx = Math.round(cx + Math.max(-1.15F, Math.min(1.15F, tilt.x)) * (w / 2.0F - 4));
        for (int r = 0; r < 4; r++) {
            Ui.fill(g, nx - 3 + r, barY - 7 + r, nx + 4 - r, barY - 6 + r, Ui.PAPER);
        }
        int ly = barY + bh + 3;
        String left = leanLabel(0);
        String mid = tr("console.wild.even");
        String rightLabel = leanLabel(2);
        int mx = cx - font.width(mid) / 2;
        Ui.text(g, font, left, x, ly, Ui.HUNT, false);
        if (mx > x + font.width(left) + 2 && mx + font.width(mid) < x + w - font.width(rightLabel) - 2) {
            Ui.text(g, font, mid, mx, ly, Ui.DIM, false);
        }
        Ui.text(g, font, rightLabel, x + w - font.width(rightLabel), ly, Ui.RUN, false);
        return cnt[2] - cnt[0];
    }

    /** One bar segment: inverted for a frame when a token lands, framed while it is the active filter. */
    private void segment(GuiGraphicsExtractor g, int i, int sx, int sw, int x, int barY, int bh, int n) {
        Font font = c.font();
        String id = LEAN_IDS[i];
        panPos.put(id, new int[]{Math.round(sx + sw / 2.0F), barY + 2});
        if (sw <= 0) {
            return;
        }
        boolean act = id.equals(leanFilter);
        boolean hov = c.mouseIn(sx, barY - 3, sx + sw, barY + bh + 3);
        boolean inv = Ui.first(c.t() - c.markT("pan:" + id));
        int x1 = sx + (sx > x ? 1 : 0);
        Ui.fill(g, x1, barY, sx + sw, barY + bh, inv ? Ui.PAPER : LEAN_COLORS[i]);
        if (hov && !inv) {
            Ui.fill(g, x1, barY, sx + sw, barY + 2, Ui.alpha(Ui.PAPER, 0.5F));
        }
        if (act) {
            Ui.frame(g, x1 - 1, barY - 2, sx + sw - x1 + 2, bh + 4, Ui.LIME);
        }
        int[] r = c.roll("pan:" + id, n);
        String s = String.valueOf(r[0]);
        if (sw >= font.width(s) + 4) {
            float k = Ui.pop(r[1], Ui.POP);
            g.pose().pushMatrix();
            g.pose().translate(sx + sw / 2.0F, barY + bh / 2.0F);
            g.pose().scale(k, k);
            Ui.text(g, font, s, -(font.width(s) / 2), -4, Ui.INK, false);
            g.pose().popMatrix();
        }
        if (hov) {
            c.tip(List.of(tr("console.wild.lean_count", leanLabel(i), n),
                    tr(act ? "console.wild.filter_clear" : "console.wild.filter_only")), c.mx() + 8, c.my() + 10);
        }
        c.hit("lean:" + id, sx, barY - 3, sx + sw, barY + bh + 3, () -> {
            leanFilter = act ? "all" : id;
            c.mark("pan:" + id);
            Sfx.play(Sfx.TAB, 0.45F);
        });
    }

    /** Deck count in large type (rolls one step per frame), the verdict and the number of big events. */
    private void deckCount(GuiGraphicsExtractor g, int sx, int y, int right, int tiltN) {
        Font font = c.font();
        int enabledN = 0;
        int eventN = 0;
        for (Card card : WildcardCatalog.CARDS) {
            if (enabled(card.id())) {
                enabledN++;
                eventN += card.event() ? 1 : 0;
            }
        }
        int[] r = c.roll("deck", enabledN);
        String cnt = String.valueOf(r[0]);
        float k = Ui.pop(r[1], Ui.POP);
        g.pose().pushMatrix();
        g.pose().translate(sx, y + 9);
        g.pose().scale(k, k);
        Ui.big(g, font, cnt, 0, -8, 2, Ui.first(r[1]) ? Ui.PAPER : c.acc(Ui.LIME), true);
        g.pose().popMatrix();
        int tx = sx + font.width(cnt) * 2 + 4;
        Ui.textFit(g, font, tr("console.wild.in_deck", WildcardCatalog.CARDS.size()), tx, y + 7, right - tx, Ui.PAPER, false);
        String verdict = tiltN >= 2 ? tr("console.wild.verdict.runner") : tiltN <= -2 ? tr("console.wild.verdict.hunter")
                : tr("console.wild.verdict.even");
        int verdictColor = tiltN >= 2 ? Ui.RUN : tiltN <= -2 ? Ui.HUNT : Ui.PAPER;
        Ui.textFit(g, font, verdict, sx, y + 19, right - sx, verdictColor, false);
        String events = tr("console.wild.events", eventN);
        int ex = sx + font.width(verdict) + 9;
        if (ex + font.width(events) < right) {
            Ui.text(g, font, events, ex, y + 19, Ui.DIM, false);
        }
    }

    // ---------------------------------------------------------------- category tabs

    /** Category tabs with enabled/total counts; the underline slides fast then slow to the active tab. */
    private void tabs(GuiGraphicsExtractor g, int x, int y, int right) {
        Font font = c.font();
        int tx = x;
        int ux = x;
        int uw = 0;
        for (String id : TABS) {
            int all = 0;
            int on = 0;
            for (Card card : WildcardCatalog.CARDS) {
                if ("all".equals(id) || categoryId(card).equals(id)) {
                    all++;
                    on += enabled(card.id()) ? 1 : 0;
                }
            }
            boolean act = category.equals(id);
            String label = tr("console.wild.cat." + id) + " " + on + "/" + all;
            int w = font.width(label);
            boolean hov = c.mouseIn(tx - 2, y - 1, tx + w + 2, y + 11);
            Ui.text(g, font, label, tx, y, act || hov ? Ui.PAPER : Ui.MUTED, act);
            if (act) {
                ux = tx;
                uw = w;
            }
            c.hit("wcat:" + id, tx - 2, y - 1, tx + w + 2, y + 11, () -> {
                if (!category.equals(id)) {
                    category = id;
                    c.setScroll("wild", 0);
                    Sfx.play(Sfx.TAB, 0.45F);
                }
            });
            tx += w + 9;
        }
        if (tabLine == null) {
            tabLine = new float[]{ux, uw};
        }
        tabLine[0] = ease(tabLine[0], ux, 0.55);
        tabLine[1] = ease(tabLine[1], uw, 0.55);
        Ui.fill(g, Math.round(tabLine[0]), y + 9, Math.round(tabLine[0] + tabLine[1]), y + 10, c.acc(Ui.LIME));
        if (ConsoleScreen.op()) {
            List<Card> visible = visibleCards();
            String add = tr("console.wild.add_all");
            String remove = tr("console.wild.remove_all");
            int lx2 = right - font.width(remove);
            int lx1 = lx2 - 8 - font.width(add);
            if (lx1 > tx) {
                c.linkBtn(g, lx1, y, add, Ui.MUTED, () -> setWild(visible, true));
                c.linkBtn(g, lx2, y, remove, Ui.MUTED, () -> setWild(visible, false));
            }
        }
    }

    // ---------------------------------------------------------------- card grid

    private void grid(GuiGraphicsExtractor g, int x0, int y, int cw, int[] deck) {
        List<Card> list = visibleCards();
        int y1 = c.gh() - 32;
        int cols = Math.max(1, (cw + GAP) / (CARD_W + GAP));
        int gx = x0 + Math.floorDiv(cw - (cols * (CARD_W + GAP) - GAP), 2);
        int rows = (list.size() + cols - 1) / cols;
        int total = rows * (CARD_H + GAP) + 2;
        int max = Math.max(0, total - (y1 - y));
        int sc = c.scroll("wild", x0, y, x0 + cw + 6, y1, max);
        Set<String> ids = trackLeaving(list);
        long now = c.t();
        c.clip(x0 - 3, y, x0 + cw + 3, y1);
        drawLeaving(g, ids, sc);
        if (list.isEmpty()) {
            Ui.textCentered(g, c.font(), tr("console.wild.empty"), x0 + cw / 2, y + 20, Ui.MUTED, false);
        }
        for (int i = 0; i < list.size(); i++) {
            Card card = list.get(i);
            String id = card.id();
            int tx = gx + (i % cols) * (CARD_W + GAP);
            int ty = y + 3 + (i / cols) * (CARD_H + GAP);
            if (now < dealAt + (long) (i * Ui.FRAME_MS) && !Ui.reduce()) {
                continue;
            }
            float[] p = cardPos.get(id);
            if (p == null) {
                // Dealt from under the lean bar.
                p = new float[]{deck[0] - CARD_W / 2.0F, deck[1] + sc - 20};
                cardPos.put(id, p);
            }
            p[0] = ease(p[0], tx, 0.62);
            p[1] = ease(p[1], ty, 0.62);
            if (Math.abs(p[0] - tx) < 0.6F && Math.abs(p[1] - ty) < 0.6F) {
                p[0] = tx;
                p[1] = ty;
            }
            if (p[0] == tx && p[1] == ty && landed.add(id)) {
                if (enabled(id)) {
                    flips.put(id, now);
                }
                if (i % 4 == 0) {
                    Sfx.play(Sfx.BLIP, 0.25F);
                }
            }
            float dy = p[1] - sc;
            if (dy + CARD_H < y - 30 || dy > y1) {
                continue;
            }
            drawCard(g, card, Math.round(p[0]), Math.round(dy), landed.contains(id));
        }
        c.unclip();
        c.scrollbar(g, x0 + cw + 5, y, y1, total, sc, max);
    }

    /** Cards that just dropped out of the filter keep their last place to be squashed there. */
    private Set<String> trackLeaving(List<Card> list) {
        Set<String> ids = new HashSet<>();
        List<String> order = new ArrayList<>();
        for (Card card : list) {
            ids.add(card.id());
            order.add(card.id());
        }
        if (prevList != null) {
            for (String id : prevList) {
                float[] p = cardPos.get(id);
                if (!ids.contains(id) && p != null) {
                    leaving.put(id, new Leaving(c.t(), p[0], p[1]));
                    landed.remove(id);
                }
            }
        }
        prevList = order;
        return ids;
    }

    /** Leaving cards: a blank back squashed towards its bottom edge in three frames, then removed. */
    private void drawLeaving(GuiGraphicsExtractor g, Set<String> ids, int sc) {
        Iterator<Map.Entry<String, Leaving>> it = leaving.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Leaving> e = it.next();
            Leaving l = e.getValue();
            long d = c.t() - l.at();
            if (d > 3 * Ui.FRAME_MS || ids.contains(e.getKey()) || Ui.reduce()) {
                it.remove();
                cardPos.remove(e.getKey());
                continue;
            }
            float k = Ui.steps(d, 1, SQUASH);
            g.pose().pushMatrix();
            g.pose().translate(l.x() + CARD_W / 2.0F, l.y() - sc + CARD_H);
            g.pose().scale(1, k);
            g.pose().translate(-CARD_W / 2.0F, -CARD_H);
            Ui.plate(g, 0, 0, CARD_W, CARD_H, Ui.INK, 4);
            Ui.frame(g, 2, 2, CARD_W - 4, CARD_H - 4, Ui.alpha(Ui.PAPER, 0.2F));
            g.pose().popMatrix();
        }
    }

    /**
     * One card. A flip squeezes it to a sliver and opens it again over seven frames, the side changing halfway; a card
     * turning face up is then tapped (drawn larger, dropping back in steps) with one inverted frame.
     */
    private void drawCard(GuiGraphicsExtractor g, Card card, int x, int y, boolean isLanded) {
        String id = card.id();
        boolean on = enabled(id);
        x += c.shakeX("card:" + id);
        boolean hov = isLanded && c.mouseIn(x, y, x + CARD_W, y + CARD_H);
        Long flipAt = flips.get(id);
        long fl = flipAt == null ? Long.MAX_VALUE / 2 : c.t() - flipAt;
        boolean flipping = fl >= 0 && fl < 7 * Ui.FRAME_MS && !Ui.reduce();
        // A flip queued by "add all" / "remove all" shows the old side until its turn comes.
        boolean oldSide = (fl < 0 && !Ui.reduce()) || (flipping && fl < FLIP_HALF);
        boolean faceNow = isLanded && on;
        boolean face = oldSide ? isLanded && !on : faceNow;
        float sx = flipping ? Ui.steps(fl, 1, FLIP) : 1;
        boolean tapping = faceNow && !Ui.reduce() && fl >= FLIP_HALF && fl < 7 * Ui.FRAME_MS;
        float tap = tapping ? Ui.steps(fl - FLIP_HALF, 1, TAP) : 1;
        boolean inv = faceNow && Ui.first(fl - FLIP_HALF);
        int lift = hov ? 2 : 0;
        g.pose().pushMatrix();
        g.pose().translate(x + CARD_W / 2.0F, y - lift + CARD_H / 2.0F);
        g.pose().scale(sx * tap, tap);
        g.pose().translate(-CARD_W / 2.0F, -CARD_H / 2.0F);
        if (face) {
            cardFace(g, card, inv);
        } else {
            cardBack(g, card, isLanded);
        }
        g.pose().popMatrix();
        if (!isLanded) {
            return;
        }
        if (hov && ConsoleScreen.op()) {
            Ui.frame(g, x - 1, y - 1 - lift, CARD_W + 2, CARD_H + 2, Ui.LIME);
        }
        if (RulesDraft.cardChanged(id)) {
            Ui.fill(g, x + 3, y + 3 - lift, x + 6, y + 6 - lift, c.acc(Ui.LIME));
        }
        cardCenter.put(id, new int[]{x + CARD_W / 2, y + 18});
        if (hov) {
            hover = new Hover(card, x, y - lift, CARD_W);
        }
        c.hit("card:" + id, x, y, x + CARD_W, y + CARD_H, () -> clickCard(card));
    }

    private void cardFace(GuiGraphicsExtractor g, Card card, boolean inv) {
        Font font = c.font();
        int lean = leanIndex(card.lean());
        Ui.plate(g, 0, 0, CARD_W, CARD_H, inv ? Ui.PAPER : Ui.PANEL2, 4);
        if (card.event()) {
            Ui.frame(g, 0, 0, CARD_W, CARD_H, Ui.LIME);
            Ui.diamond(g, CARD_W - 6, 6, 2, Ui.LIME);
        }
        Ui.fill(g, CARD_W / 2 - 12, 5, CARD_W / 2 + 12, 27, 0xFF1A1A22);
        Icons.draw(g, Icons.forWildcard(card.id()), CARD_W / 2 - 8, 8, 2);
        Ui.textCentered(g, font, Ui.fit(font, name(card.id()), CARD_W - 4), CARD_W / 2, 31, inv ? Ui.INK : Ui.PAPER, false);
        Ui.fill(g, 3, CARD_H - 12, CARD_W - 3, CARD_H - 3, LEAN_COLORS[lean]);
        Ui.textCentered(g, font, Ui.fit(font, leanLabel(lean), CARD_W - 8), CARD_W / 2, CARD_H - 12, Ui.INK, false);
    }

    private void cardBack(GuiGraphicsExtractor g, Card card, boolean isLanded) {
        Ui.plate(g, 0, 0, CARD_W, CARD_H, Ui.INK, 4);
        Ui.frame(g, 2, 2, CARD_W - 4, CARD_H - 4, Ui.alpha(Ui.PAPER, 0.1F));
        Ui.stripes(g, 4, 4, CARD_W - 8, CARD_H - 18, Ui.alpha(Ui.PAPER, 0.05F), 0);
        Ui.diamond(g, CARD_W / 2, 18, 5, Ui.alpha(Ui.PAPER, 0.16F));
        Ui.diamond(g, CARD_W / 2, 18, 2, Ui.INK);
        if (isLanded) {
            Ui.textCentered(g, c.font(), Ui.fit(c.font(), name(card.id()), CARD_W - 4), CARD_W / 2, CARD_H - 13, Ui.DIM, false);
        }
    }

    // ---------------------------------------------------------------- toggling

    private void clickCard(Card card) {
        if (!ConsoleScreen.op()) {
            c.status(tr("console.wild.op_only"), Ui.MAG);
            c.shake("card:" + card.id());
            return;
        }
        boolean wasOn = enabled(card.id());
        toggleCard(card, 0);
        Sfx.play(wasOn ? Sfx.DENY : Sfx.CONFIRM, 0.45F);
    }

    /**
     * Flips the card in the draft. Adding sends a token from the card to its bar segment (the counts change on
     * landing); removing changes the counts at once and sends the token back from the segment to the card.
     */
    private void toggleCard(Card card, long delayMs) {
        String id = card.id();
        boolean on = !enabled(id);
        RulesDraft.setCard(id, on);
        long now = c.t();
        flips.put(id, now + delayMs);
        String lean = LEAN_IDS[leanIndex(card.lean())];
        int[] from = cardCenter.get(id);
        int[] pan = panPos.get(lean);
        if (from == null || pan == null || Ui.reduce()) {
            balCounts = counts();
            return;
        }
        int color = LEAN_COLORS[leanIndex(card.lean())];
        float kick = card.lean() == Lean.RUNNER ? 1 : card.lean() == Lean.HUNTER ? -1 : 0;
        if (on) {
            queueToken(new PendingToken(now + delayMs + FLIP_HALF, from[0], from[1], pan[0], pan[1], 14, color, () -> {
                balCounts = counts();
                if (tilt != null) {
                    tilt.v += 0.12F * kick;
                }
                c.mark("pan:" + lean);
                Sfx.play(Sfx.CLICK, 0.35F);
            }));
        } else {
            balCounts = counts();
            if (tilt != null) {
                tilt.v -= 0.08F * kick;
            }
            c.mark("pan:" + lean, delayMs);
            queueToken(new PendingToken(now + delayMs, pan[0], pan[1], from[0], from[1], 10, color, null));
        }
    }

    /** "Add all" / "remove all" for the cards in view: one card per frame. */
    private void setWild(List<Card> list, boolean on) {
        List<Card> changed = list.stream().filter(card -> enabled(card.id()) != on).toList();
        for (int i = 0; i < changed.size(); i++) {
            toggleCard(changed.get(i), (long) (i * Ui.FRAME_MS));
        }
        if (!changed.isEmpty()) {
            Sfx.play(on ? Sfx.CONFIRM : Sfx.DENY, 0.5F);
        }
        c.status(tr(on ? "console.wild.added" : "console.wild.removed", changed.size()), Ui.LIME);
    }

    private void queueToken(PendingToken token) {
        pending.add(token);
        // A token flies ten frames; keep the old counts one frame longer so they change as it lands.
        frozenUntil = Math.max(frozenUntil, token.at() + (long) (11 * Ui.FRAME_MS));
    }

    private void launchTokens(long now) {
        Iterator<PendingToken> it = pending.iterator();
        while (it.hasNext()) {
            PendingToken t = it.next();
            if (t.at() <= now) {
                it.remove();
                c.fxToken(t.x0(), t.y0(), t.x1(), t.y1(), t.arc(), t.color(), t.onLand());
            }
        }
    }

    // ---------------------------------------------------------------- enlarged card

    /**
     * The hovered card enlarged in the in-game reveal style, right beside it: on its right where the screen has room,
     * otherwise on its left, top edge level with the card and kept on screen. A short bar joins it to the card's
     * middle. It slides out from the card and pops once when it appears, growing from the joined edge; moving to
     * another card puts it beside the new one with one inverted frame.
     */
    private void preview(GuiGraphicsExtractor g) {
        Hover h = hover;
        if (h == null) {
            previewId = null;
            return;
        }
        Font font = c.font();
        Card card = h.card();
        String id = card.id();
        boolean on = enabled(id);
        long now = c.t();
        if (!id.equals(previewId)) {
            if (previewId == null) {
                previewIn = now;
            }
            previewId = id;
            previewSwap = now;
        }
        int pw = PREVIEW_W;
        // The whole description: the longest one (the duel, in English) takes ten lines.
        List<String> lines = Ui.wrap(font, tr("console.card." + id + ".desc"), pw - 16, 11);
        List<String> note = card.event() ? Ui.wrap(font, tr("console.wild.event_note"), pw - 16, 3) : List.of();
        int ph = 42 + 8 + lines.size() * 10 + (note.isEmpty() ? 0 : 4 + note.size() * 10) + 14;
        int gap = 6;
        int roomRight = c.gw() - 4 - (h.x() + h.w() + gap);
        int roomLeft = h.x() - gap - 4;
        boolean right = roomRight >= pw || roomRight >= roomLeft;
        int px = right ? h.x() + h.w() + gap : h.x() - gap - pw;
        px = Math.max(4, Math.min(c.gw() - 4 - pw, px));
        int py = Math.max(4, Math.min(c.gh() - ph - 4, h.y() - 2));
        // Starts 8 pixels in toward the card and settles at its place (remain is the part already done).
        int slide = Math.round(8 * (1 - Ui.remain(now - previewIn, 0.6)));
        int dx = right ? -slide : slide;
        float k = Ui.pop(now - previewIn, PREVIEW_POP);
        boolean inv = Ui.first(now - previewSwap);
        int headColor = inv ? Ui.PAPER : on ? Ui.LIME : Ui.MUTED;
        // The joining bar, from the card's edge to the enlarged card, level with the card's icon.
        int jy = Math.max(py + 6, Math.min(py + ph - 8, h.y() + 16));
        int jx0 = right ? h.x() + h.w() : px + pw + dx;
        int jx1 = right ? px + dx : h.x();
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
        previewHead(g, card, pw, headColor);
        Ui.fill(g, 0, 45, 2, ph - 3, LEAN_COLORS[leanIndex(card.lean())]);
        int ly = 48;
        for (String line : lines) {
            Ui.text(g, font, line, 8, ly, Ui.PAPER, false);
            ly += 10;
        }
        if (!note.isEmpty()) {
            ly += 4;
            for (String line : note) {
                Ui.text(g, font, line, 8, ly, c.acc(Ui.LIME), false);
                ly += 10;
            }
        }
        Ui.text(g, font, stateLine(on, pw - 12), 8, ph - 12, Ui.DIM, false);
        g.pose().popMatrix();
    }

    /** Title plate of the enlarged card: WILDCARD, big-event tag and lean on top, the name in large type. */
    private void previewHead(GuiGraphicsExtractor g, Card card, int pw, int plateColor) {
        Font font = c.font();
        Ui.plate(g, 0, 0, pw, 40, plateColor, 5);
        int tagColor = Ui.alpha(Ui.INK, 0.75F);
        String lean = leanLabel(leanIndex(card.lean()));
        int tagX = pw - 6 - font.width(lean);
        Ui.text(g, font, lean, tagX, 5, tagColor, false);
        if (card.event()) {
            String event = tr("console.wild.event");
            tagX -= font.width(event) + 9;
            Ui.text(g, font, event, tagX, 5, tagColor, false);
        }
        if (6 + Ui.spacedWidth(font, "WILDCARD", 1) + 4 <= tagX) {
            Ui.spaced(g, font, "WILDCARD", 6, 5, Ui.alpha(Ui.INK, 0.7F), 1);
        }
        String name = name(card.id());
        int k = font.width(name) * 2 <= pw - 12 ? 2 : 1;
        String shown = k == 2 ? name : Ui.fit(font, name, pw - 12);
        Ui.big(g, font, shown, Math.round(pw / 2.0F - font.width(shown) * k / 2.0F), k == 2 ? 18 : 22, k, Ui.INK, false);
    }

    private String stateLine(boolean on, int max) {
        Font font = c.font();
        if (!ConsoleScreen.op()) {
            return Ui.fit(font, tr(on ? "console.wild.state.on" : "console.wild.state.off"), max);
        }
        String key = on ? "console.wild.state.on_op" : "console.wild.state.off_op";
        return Ui.firstFit(font, max, tr(key), tr(key + "_short"));
    }

    // ---------------------------------------------------------------- motion helpers

    /** Fast-then-slow approach over the time since the last frame: the remaining distance times {@code k} per frame. */
    private float ease(float cur, float target, double k) {
        return Ui.reduce() ? target : cur + (target - cur) * (float) (1 - Math.pow(k, frameDt / Ui.FRAME_MS));
    }

    /** Damped swing towards {@code target} with one visible overshoot, stepped per 1/60 s of elapsed time. */
    private void springStep(Spring s, float target) {
        if (Ui.reduce()) {
            s.x = target;
            s.v = 0;
            return;
        }
        float steps = frameDt / Ui.FRAME_MS;
        while (steps > 0) {
            float h = Math.min(1, steps);
            s.v += ((target - s.x) * 0.16F - s.v * 0.3F) * h;
            s.x += s.v * h;
            steps -= h;
        }
    }

    // ---------------------------------------------------------------- data

    private List<Card> visibleCards() {
        List<Card> list = new ArrayList<>();
        for (Card card : WildcardCatalog.CARDS) {
            boolean inCategory = "all".equals(category) || categoryId(card).equals(category);
            boolean inLean = "all".equals(leanFilter) || LEAN_IDS[leanIndex(card.lean())].equals(leanFilter);
            if (inCategory && inLean) {
                list.add(card);
            }
        }
        return list;
    }

    /** Enabled cards per lean: hunter, neutral, runner. */
    private static int[] counts() {
        int[] n = new int[3];
        for (Card card : WildcardCatalog.CARDS) {
            if (enabled(card.id())) {
                n[leanIndex(card.lean())]++;
            }
        }
        return n;
    }

    private static boolean enabled(String id) {
        return RulesDraft.ready() && RulesDraft.d().isWildcardEnabled(id);
    }

    private static int leanIndex(Lean lean) {
        return switch (lean) {
            case HUNTER -> 0;
            case NEUTRAL -> 1;
            case RUNNER -> 2;
        };
    }

    private static String leanLabel(int index) {
        return tr("console.wild.lean." + LEAN_IDS[index]);
    }

    private static String categoryId(Card card) {
        return card.category().name().toLowerCase(Locale.ROOT);
    }

    private static String name(String id) {
        return HunterWildcardText.wildcardName(id).getString();
    }

    private static String paceName(String pace) {
        return tr("console.wild.pace." + pace.toLowerCase(Locale.ROOT));
    }

    /** "Standard, every 3:00, each lasting 2:00"; a custom pace shows its own timings (ranges when random). */
    private static String paceText(ModConfig cfg) {
        if (cfg.wildcardsOff()) {
            return tr("console.wild.pace.off_detail");
        }
        int[] preset = ModConfig.WILDCARD_PACES.get(cfg.wildcardPace);
        String interval = preset != null ? Ui.mmss(preset[0]) : timingText(cfg.wildcardIntervalMode,
                cfg.wildcardIntervalSeconds, cfg.wildcardIntervalMinSeconds, cfg.wildcardIntervalMaxSeconds);
        String duration = preset != null ? Ui.mmss(preset[1]) : timingText(cfg.wildcardDurationMode,
                cfg.wildcardDurationSeconds, cfg.wildcardDurationMinSeconds, cfg.wildcardDurationMaxSeconds);
        return tr("console.wild.pace.detail", paceName(cfg.wildcardPace), interval, duration);
    }

    private static String timingText(String mode, int fixed, int min, int max) {
        return "RANDOM".equals(mode) ? tr("console.wild.range", Ui.mmss(min), Ui.mmss(max)) : Ui.mmss(fixed);
    }

    private static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }
}
