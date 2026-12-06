package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.CardFace;
import com.xiaoming.hunterwildcard.client.console.CardPreview;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.LeanBar;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.lobby.LobbyManager;
import com.xiaoming.hunterwildcard.lobby.LobbyParam;
import com.xiaoming.hunterwildcard.lobby.LobbyStep;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload.Kind;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload.Member;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What the lobby's stage shows for each step: the three side columns, the format cards (on a narrow stage a row for
 * each format, the description of the one in focus under the rows), the card grid with its ban votes, the parameter
 * tiers and the summary with the ready list. Members' clicks are votes, the host's clicks are
 * decisions; both go to the server, and everyone sees the result in the next state. A vote shows as the voter's face
 * dropping into the option (6, 2, then 0 pixels), the clicked option inverts for one frame, the host's decision is
 * framed in lime. A member's vote ticks, the host's decision chimes and a withdrawn vote clicks low. The card under the
 * mouse shows its whole description beside it, as on the console's card page. Above the cards, the console's lean bar
 * shows how the cards left after the bans lean: a ban eases the segments to their new lengths and swings the pointer,
 * and a segment whose count changed inverts for one frame.
 */
final class LobbyStage {
    private static final String[] SIDES = {"hunter", "runner", "none"};
    private static final int GAP = 6;
    private static final int FORMAT_CARD_MIN = 86;
    private static final int LEAN_MIN_W = 64;
    private static final int LEAN_MAX_W = 120;

    private final LobbyScreen c;
    private int scroll;
    private int maxScroll;
    private int listY0;
    private int listY1;
    private static SyncConfigPayload cardsFor;
    private static List<Card> cards = List.of();
    private final CardPreview preview = new CardPreview();
    private final LeanBar lean = new LeanBar();
    /** The lean counts drawn last, to mark the segments whose count changed. */
    private int[] leanCounts;
    /** The card under the mouse in this frame, its box and the line saying what it is in this lobby; or null. */
    private Card hovered;
    private int hoverX;
    private int hoverY;
    private String hoverState;
    private boolean hoverBanned;

    LobbyStage(LobbyScreen c) {
        this.c = c;
    }

    // ---------------------------------------------------------------- queries

    /** Whether a member has done what the step asks: picked a side, voted, or is ready. */
    static boolean acted(Member m, int step) {
        return switch (LobbyStep.of(step)) {
            case SIDES -> !"none".equals(m.role());
            case FORMAT -> m.format() >= 0;
            case CARDS -> !m.bans().isEmpty();
            case PARAMS -> m.params().stream().anyMatch(p -> p >= 0);
            case READY -> m.ready();
        };
    }

    /**
     * Whether the step waits for this member: everyone picks a side, but the host decides instead of voting and starts the
     * round instead of getting ready, and only members on a side get ready.
     */
    static boolean asked(LobbyStatePayload s, Member m, int step) {
        return switch (LobbyStep.of(step)) {
            case SIDES -> true;
            case FORMAT, CARDS, PARAMS -> !m.id().equals(s.host());
            case READY -> !m.id().equals(s.host()) && !"none".equals(m.role());
        };
    }

    /** Members the start waits for who are not ready yet: those on a side, apart from the host. */
    static int notReady(LobbyStatePayload s) {
        int n = 0;
        for (Member m : s.members()) {
            if (asked(s, m, LobbyStep.READY.ordinal()) && !m.ready()) {
                n++;
            }
        }
        return n;
    }

    /** The bottom bar's line when there is no message: what this player can do now. */
    static String hint(LobbyScreen c, LobbyStatePayload s, Member me) {
        LobbyStep step = LobbyStep.of(s.step());
        String id = step.name().toLowerCase(Locale.ROOT);
        if (s.countdown() >= 0) {
            return tr("lobby.hint.countdown");
        }
        if (c.host(s)) {
            return tr("lobby.hint.host." + id);
        }
        if (me == null) {
            return "";
        }
        if (step == LobbyStep.SIDES) {
            return "none".equals(me.role()) ? tr("lobby.hint.member.sides") : tr("lobby.hint.side_chosen", tr("lobby.side." + me.role()));
        }
        if (step == LobbyStep.READY) {
            return "none".equals(me.role()) ? tr("lobby.hint.spectator") : me.ready() ? tr("lobby.hint.ready_done") : tr("lobby.hint.member.ready");
        }
        if (acted(me, s.step())) {
            return tr("lobby.hint.voted");
        }
        // The card step's hint states how many cards a member may vote to ban, the limit the server holds the votes to.
        return step == LobbyStep.CARDS ? tr("lobby.hint.member.cards", LobbyManager.MAX_BAN_VOTES) : tr("lobby.hint.member." + id);
    }

    void resetScroll() {
        scroll = 0;
    }

    boolean scroll(double mx, double my, double vertical) {
        if (maxScroll > 0 && my >= listY0 && my < listY1) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(vertical * 16)));
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- drawing

    void draw(GuiGraphicsExtractor g, LobbyStatePayload s, int step, int x, int y, int w, int h, boolean inv) {
        maxScroll = 0;
        hovered = null;
        int top = head(g, s, step, x, y, w, inv);
        int ch = y + h - top;
        switch (LobbyStep.of(step)) {
            case SIDES -> sides(g, s, x, top, w, ch);
            case FORMAT -> formats(g, s, x, top, w, ch);
            case CARDS -> cards(g, s, x, top, w, ch);
            case PARAMS -> params(g, s, x, top, w, ch);
            case READY -> ready(g, s, x, top, w, ch);
        }
    }

    /** Step number, title (inverted for one frame when the step is uncovered), the step's count and its line. */
    private int head(GuiGraphicsExtractor g, LobbyStatePayload s, int step, int x, int y, int w, boolean inv) {
        Font font = c.font();
        String id = LobbyStep.of(step).name().toLowerCase(Locale.ROOT);
        Ui.spaced(g, font, "STEP 0" + (step + 1) + " / 0" + LobbyStep.values().length, x, y, Ui.DIM, 1);
        String title = tr("lobby.step." + id + ".title");
        if (inv) {
            Ui.plate(g, x - 3, y + 8, font.width(title) * 2 + 6, 20, Ui.PAPER, 3);
        }
        Ui.big(g, font, title, x, y + 10, 2, inv ? Ui.INK : Ui.PAPER, !inv);
        int done = 0;
        int total = 0;
        for (Member m : s.members()) {
            if (!asked(s, m, step)) {
                continue;
            }
            total++;
            if (acted(m, step)) {
                done++;
            }
        }
        String count = tr(step == LobbyStep.SIDES.ordinal() ? "lobby.count.sides" : step == LobbyStep.READY.ordinal()
                ? "lobby.count.ready" : "lobby.count.voted", done, total);
        Ui.textRight(g, font, count, x + w, y + 16, Ui.MUTED, false);
        Ui.textFit(g, font, tr("lobby.step." + id + ".desc"), x, y + 30, w, Ui.MUTED, false);
        return y + 44;
    }

    // ---------------------------------------------------------------- sides

    private void sides(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        Font font = c.font();
        int cw = (w - 2 * GAP) / 3;
        boolean isHost = c.host(s);
        int phase = Ui.reduce() ? 0 : (int) Math.floor(c.beat.beat() * 2);
        for (int i = 0; i < SIDES.length; i++) {
            String side = SIDES[i];
            int cx = x + i * (cw + GAP);
            int color = "none".equals(side) ? Ui.MUTED : ConsoleScreen.teamColor(side);
            List<Member> in = new ArrayList<>();
            for (Member m : s.members()) {
                if (m.role().equals(side)) {
                    in.add(m);
                }
            }
            boolean hov = c.hover(cx, y, cw, h);
            boolean mine = in.stream().anyMatch(m -> m.id().equals(c.self()));
            boolean inv = Ui.first(c.since("side:" + side));
            Ui.plate(g, cx, y, cw, 15, inv ? Ui.PAPER : color, 3);
            // Hatching in the side's header steps along every eighth note: the side columns breathe with the music.
            Ui.stripes(g, cx + cw - 34, y + 2, 30, 11, Ui.alpha(Ui.INK, 0.3F), phase);
            Ui.text(g, font, tr("lobby.side." + side), cx + 6, y + 4, Ui.INK, false);
            Ui.text(g, font, String.valueOf(in.size()), cx + 10 + font.width(tr("lobby.side." + side)), y + 4,
                    Ui.alpha(Ui.INK, 0.6F), false);
            Ui.plate(g, cx, y + 17, cw, h - 17, hov ? Ui.PANEL2 : Ui.PANEL, 4);
            // The column first: the member rows on it are registered later and so are what a click on them reaches.
            c.hit("side:" + side, cx, y, cx + cw, y + h, () -> chooseSide(s, side));
            int rows = Math.max(1, (h - 24) / 12);
            for (int j = 0; j < Math.min(in.size(), rows); j++) {
                Member m = in.get(j);
                int drop = Math.round(Ui.steps(c.since("member:" + m.id()), 1, 6.0F, 2.0F, 0.0F));
                int ry = y + 21 + j * 12 - drop;
                if (m.id().equals(c.self())) {
                    Ui.fill(g, cx + 3, ry, cx + 5, ry + 9, c.acc(Ui.LIME));
                }
                Ui.face(g, m.name(), cx + 8, ry + 1, 1);
                Ui.textFit(g, font, m.name(), cx + 19, ry + 1, cw - 24, Ui.PAPER, false);
                if (m.id().equals(c.selected)) {
                    Ui.frame(g, cx + 2, ry - 1, cw - 4, 11, Ui.LIME);
                }
                // With a member picked, a click on another row is a click on the column: it moves the picked member here.
                if (isHost && (c.selected == null || m.id().equals(c.selected))) {
                    c.hit("col:" + m.id(), cx + 2, ry - 1, cx + cw - 2, ry + 10, () -> c.pick(m.id()));
                }
            }
            if (in.size() > rows) {
                Ui.text(g, font, "+" + (in.size() - rows), cx + 8, y + h - 11, Ui.DIM, false);
            }
            if (mine) {
                Ui.textRight(g, font, tr("lobby.side.mine"), cx + cw - 6, y + h - 11, c.acc(Ui.LIME), false);
            }
            if (hov) {
                Ui.frame(g, cx, y + 17, cw, h - 17, Ui.alpha(Ui.LIME, 0.7F));
            }
        }
    }

    private void chooseSide(LobbyStatePayload s, String side) {
        c.mark("side:" + side);
        if (c.host(s) && c.selected != null) {
            LobbyScreen.send(new LobbyActionPayload(Kind.ASSIGN, 0, side, c.selected));
            c.selected = null;
        } else {
            LobbyScreen.send(new LobbyActionPayload(Kind.SIDE, side, 0));
        }
        Sfx.team(!"none".equals(side));
    }

    // ---------------------------------------------------------------- format

    private void formats(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        int n = RulePresets.KEEP + 1;
        int[] counts = new int[n];
        for (Member m : s.members()) {
            if (m.format() >= 0 && m.format() < n) {
                counts[m.format()]++;
            }
        }
        int max = 0;
        for (int v : counts) {
            max = Math.max(max, v);
        }
        if (w >= n * FORMAT_CARD_MIN + (n - 1) * GAP) {
            int cw = (w - (n - 1) * GAP) / n;
            for (int i = 0; i < n; i++) {
                formatOption(g, s, i, x + i * (cw + GAP), y, cw, Math.min(h, 86), counts[i], max > 0 && counts[i] == max, true);
            }
            return;
        }
        // A list: a row for each format with its votes, and under the rows the description of the format in focus (the
        // one under the mouse, else the host's pick, else the one with the most votes) in as many lines as the longest
        // description takes.
        Font font = c.font();
        int descW = w - 14;
        int lines = 1;
        for (int i = 0; i < n; i++) {
            lines = Math.max(lines, Ui.wrap(font, formatDesc(i), descW, Integer.MAX_VALUE).size());
        }
        int rowH = Math.max(13, Math.min(24, (h - lines * 10 - 18) / n));
        lines = Math.max(1, Math.min(lines, (h - n * rowH - 18) / 10));
        int focus = s.format() >= 0 && s.format() < n ? s.format() : mostVoted(counts);
        for (int i = 0; i < n; i++) {
            int oy = y + i * (rowH + 2);
            formatOption(g, s, i, x, oy, w, rowH, counts[i], max > 0 && counts[i] == max, false);
            if (c.hover(x, oy, w, rowH)) {
                focus = i;
            }
        }
        int dy = y + n * (rowH + 2);
        int dh = lines * 10 + 8;
        Ui.plate(g, x, dy, w, dh, Ui.PANEL, 4);
        Ui.fill(g, x, dy + 3, x + 2, dy + dh - 3, Ui.DIM);
        List<String> desc = Ui.wrap(font, formatDesc(focus), descW, lines);
        for (int l = 0; l < desc.size(); l++) {
            Ui.text(g, font, desc.get(l), x + 7, dy + 4 + l * 10, Ui.MUTED, false);
        }
    }

    /** The first format with the most votes, the first one when nobody voted. */
    private static int mostVoted(int[] counts) {
        int best = 0;
        for (int i = 1; i < counts.length; i++) {
            if (counts[i] > counts[best]) {
                best = i;
            }
        }
        return best;
    }

    private void formatOption(GuiGraphicsExtractor g, LobbyStatePayload s, int i, int x, int y, int w, int h, int votes,
                              boolean most, boolean card) {
        Font font = c.font();
        boolean decided = s.format() == i;
        Member me = LobbyScreen.find(s, c.self());
        boolean mine = me != null && me.format() == i;
        boolean hov = c.hover(x, y, w, h);
        boolean inv = Ui.first(c.since("format:" + i));
        Ui.plate(g, x, y, w, h, inv ? Ui.PAPER : hov ? Ui.PANEL2 : Ui.PANEL, 4);
        if (mine) {
            Ui.fill(g, x, y + 3, x + 2, y + h - 3, c.acc(Ui.LIME));
        }
        String name = i == RulePresets.KEEP ? tr("lobby.format.keep") : tr("console.rules.preset." + i);
        int ink = inv ? Ui.INK : Ui.PAPER;
        List<Member> voters = new ArrayList<>();
        for (Member m : s.members()) {
            if (m.format() == i) {
                voters.add(m);
            }
        }
        String tally = tr("lobby.votes", votes);
        if (card) {
            Ui.textFit(g, font, name, x + 7, y + 6, w - 12, ink, false);
            List<String> lines = Ui.wrap(font, formatDesc(i), w - 12, Math.max(1, (h - 44) / 10));
            for (int l = 0; l < lines.size(); l++) {
                Ui.text(g, font, lines.get(l), x + 7, y + 18 + l * 10, inv ? Ui.INK : Ui.MUTED, false);
            }
            Ui.text(g, font, tally, x + 7, y + h - 22, most ? Ui.PAPER : Ui.DIM, false);
            faces(g, voters, x + 7, y + h - 12, w - 12);
        } else {
            // A row of the list holds the name and the votes; the description stands under the rows.
            int tw = font.width(tally);
            int tagW = decided ? decidedTagWidth(font) + 4 : 0;
            int right = x + w - 7 - tagW;
            int facesW = Math.min(voters.size() * 9, w / 4);
            Ui.textFit(g, font, name, x + 7, y + (h - 8) / 2, right - tw - facesW - 12 - (x + 7), ink, false);
            Ui.text(g, font, tally, right - tw, y + (h - 8) / 2, most ? Ui.PAPER : Ui.DIM, false);
            faces(g, voters, right - 5 - tw - facesW, y + (h - 8) / 2, facesW);
        }
        if (decided) {
            Ui.frame(g, x, y, w, h, Ui.LIME);
            Ui.frame(g, x + 1, y + 1, w - 2, h - 2, Ui.LIME);
            decidedTag(g, x + w - 4, card ? y - 4 : y + (h - 11) / 2);
        } else if (hov) {
            Ui.frame(g, x, y, w, h, Ui.alpha(Ui.LIME, 0.7F));
        }
        c.hit("format:" + i, x, y, x + w, y + h, () -> {
            c.mark("format:" + i);
            if (c.host(s)) {
                LobbyScreen.send(new LobbyActionPayload(Kind.DECIDE_FORMAT, i));
                sent(true, false);
            } else {
                LobbyScreen.send(new LobbyActionPayload(Kind.VOTE_FORMAT, mine ? -1 : i));
                sent(false, mine);
            }
        });
    }

    private static String formatDesc(int i) {
        if (i == RulePresets.KEEP) {
            return tr("lobby.format.keep.desc");
        }
        if (i == 2) {
            SyncConfigPayload sync = ClientGameStatus.latest();
            return tr("console.rules.preset.2.desc", sync == null ? 0 : sync.config().surviveBorderRadius());
        }
        return tr("console.rules.preset." + i + ".desc");
    }

    private static int decidedTagWidth(Font font) {
        return font.width(tr("lobby.tag.decided")) + 10;
    }

    /**
     * The "host decided" tag, its right edge at {@code right}: over a card's top-right corner, at the right end of a
     * row in the narrow list.
     */
    private void decidedTag(GuiGraphicsExtractor g, int right, int y) {
        Font font = c.font();
        String tag = tr("lobby.tag.decided");
        int tw = decidedTagWidth(font);
        Ui.slab(g, right - tw, y, tw, 11, Ui.LIME);
        Ui.text(g, font, tag, Ui.slabCenterX(font, tag, right - tw, y, tw, 11, y + 2, 1), y + 2, Ui.INK, false);
    }

    /** Voters' faces in a row, each dropping in when its vote arrives; "+n" when they do not fit. */
    private void faces(GuiGraphicsExtractor g, List<Member> voters, int x, int y, int maxW) {
        int fit = Math.max(0, maxW / 9);
        boolean more = voters.size() > fit;
        int shown = more ? Math.max(0, fit - 2) : voters.size();
        for (int i = 0; i < shown; i++) {
            Member m = voters.get(i);
            int drop = Math.round(Ui.steps(c.since("member:" + m.id()), 1, 6.0F, 2.0F, 0.0F));
            Ui.face(g, m.name(), x + i * 9, y - drop, 1);
        }
        if (more) {
            Ui.text(g, c.font(), "+" + (voters.size() - shown), x + shown * 9 + 1, y, Ui.DIM, false);
        }
    }

    // ---------------------------------------------------------------- cards

    /** The cards enabled in the config the server last sent, in catalog order; recomputed when a new sync arrives. */
    private static List<Card> enabledCards() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        if (sync != cardsFor) {
            cardsFor = sync;
            ModConfig config = sync == null ? null : sync.config().toConfig();
            cards = WildcardCatalog.CARDS.stream().filter(card -> config == null || config.isWildcardEnabled(card.id())).toList();
        }
        return cards;
    }

    /** The lean bar for the enabled cards that are not banned, its bar {@code barY} down. */
    private void leanBar(GuiGraphicsExtractor g, LobbyStatePayload s, List<Card> list, int x, int barY, int w) {
        int[] n = new int[3];
        for (Card card : list) {
            if (!s.bans().contains(card.id())) {
                n[CardFace.leanIndex(card.lean())]++;
            }
        }
        for (int i = 0; leanCounts != null && i < n.length; i++) {
            if (n[i] != leanCounts[i]) {
                c.mark("lean:" + i);
            }
        }
        leanCounts = n;
        lean.draw(g, c.font(), x, barY, w, 8, n, Ui.now(), this::leanSegment);
    }

    /** One lean segment with its count; inverted for a frame and the count popping when the count changed. */
    private void leanSegment(GuiGraphicsExtractor g, int i, int sx, int sw, int barX, int barY, int bh, int n) {
        if (sw <= 0) {
            return;
        }
        Font font = c.font();
        long since = c.since("lean:" + i);
        int x1 = sx + (sx > barX ? 1 : 0);
        Ui.fill(g, x1, barY, sx + sw, barY + bh, Ui.first(since) ? Ui.PAPER : CardFace.leanColor(i));
        String t = String.valueOf(n);
        if (sw >= font.width(t) + 4) {
            float k = Ui.pop(since, Ui.POP);
            g.pose().pushMatrix();
            g.pose().translate(sx + sw / 2.0F, barY + bh / 2.0F);
            g.pose().scale(k, k);
            Ui.text(g, font, t, -(font.width(t) / 2), -4, Ui.INK, false);
            g.pose().popMatrix();
        }
    }

    private void cards(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        Font font = c.font();
        Member me = LobbyScreen.find(s, c.self());
        List<String> mine = me == null ? List.of() : me.bans();
        // The host decides and casts no votes: only the bans are counted for them.
        String count = c.host(s) ? tr("lobby.cards.count.host", s.bans().size())
                : tr("lobby.cards.count", mine.size(), LobbyManager.MAX_BAN_VOTES, s.bans().size());
        List<Card> list = enabledCards();
        int barW = Math.clamp(w - font.width(count) - 14, LEAN_MIN_W, LEAN_MAX_W);
        if (!list.isEmpty()) {
            leanBar(g, s, list, x + w - barW, y + 4, barW);
        }
        List<String> lines = Ui.wrap(font, count, w - barW - 12, 2);
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), x, y + 4 - (lines.size() - 1) * 5 + i * 10, Ui.DIM, false);
        }
        int top = y + 24;
        int areaH = h - 24;
        int gap = 5;
        int cardW = CardFace.w();
        int cardH = CardFace.h();
        int cols = Math.max(1, (w + gap) / (cardW + gap));
        int gx = x + Math.floorDiv(w - (cols * (cardW + gap) - gap), 2);
        int rows = (list.size() + cols - 1) / cols;
        int contentH = rows * (cardH + gap) - gap + 6;
        maxScroll = Math.max(0, contentH - areaH);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        listY0 = top;
        listY1 = top + areaH;
        if (list.isEmpty()) {
            Ui.text(g, font, tr("lobby.cards.empty"), x, top + 4, Ui.DIM, false);
            return;
        }
        boolean isHost = c.host(s);
        g.enableScissor(x - 2, top, x + w + 2, top + areaH);
        for (int i = 0; i < list.size(); i++) {
            Card card = list.get(i);
            int cx = gx + (i % cols) * (cardW + gap);
            int cy = top + 4 + (i / cols) * (cardH + gap) - scroll;
            if (cy + cardH < top || cy > top + areaH) {
                continue;
            }
            int votes = 0;
            for (Member m : s.members()) {
                if (m.bans().contains(card.id())) {
                    votes++;
                }
            }
            boolean banned = s.bans().contains(card.id());
            boolean voted = mine.contains(card.id());
            boolean hov = c.hover(cx, Math.max(cy, top), cardW, Math.min(cy + cardH, top + areaH) - Math.max(cy, top));
            boolean inv = Ui.first(c.since("card:" + card.id()));
            g.pose().pushMatrix();
            g.pose().translate(cx, cy - (hov ? 2 : 0));
            float fade = Ui.fade;
            if (banned) {
                Ui.fade = fade * 0.55F;
            }
            CardFace.draw(g, font, card, inv);
            Ui.fade = fade;
            if (banned) {
                Ui.stripes(g, 1, 1, cardW - 2, cardH - 14, Ui.alpha(Ui.MAG, 0.35F), 0);
                Ui.fill(g, 0, cardH - 13, cardW, cardH, Ui.MAG);
                Ui.textCentered(g, font, Ui.fit(font, tr("lobby.cards.banned"), cardW - 4), cardW / 2, cardH - 11, Ui.INK, false);
            }
            if (votes > 0) {
                String v = "×" + votes;
                Ui.plate(g, -2, -2, font.width(v) + 6, 11, Ui.MAG, 2);
                Ui.text(g, font, v, 1, 0, Ui.INK, false);
            }
            if (voted) {
                Ui.frame(g, -1, -1, cardW + 2, cardH + 2, c.acc(Ui.LIME));
                Ui.diamond(g, cardW - 5, 5, 3, c.acc(Ui.LIME));
            } else if (hov) {
                Ui.frame(g, -1, -1, cardW + 2, cardH + 2, Ui.alpha(Ui.LIME, 0.7F));
            }
            g.pose().popMatrix();
            if (hov) {
                hovered = card;
                hoverX = cx;
                hoverY = cy - 2;
                hoverBanned = banned;
                hoverState = cardState(isHost, banned, voted);
            }
            int hy0 = Math.max(cy, top);
            int hy1 = Math.min(cy + cardH, top + areaH);
            if (hy1 > hy0) {
                c.hit("card:" + card.id(), cx, hy0, cx + cardW, hy1, () -> {
                    c.mark("card:" + card.id());
                    if (isHost) {
                        LobbyScreen.send(new LobbyActionPayload(Kind.DECIDE_BAN, card.id(), banned ? 0 : 1));
                        sent(true, banned);
                    } else {
                        LobbyScreen.send(new LobbyActionPayload(Kind.VOTE_BAN, card.id(), voted ? 0 : 1));
                        sent(false, voted);
                    }
                });
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int th = Math.max(10, Math.round(areaH * (float) areaH / contentH));
            int ty = top + Math.round((areaH - th) * scroll / (float) maxScroll);
            Ui.fill(g, x + w + 1, top, x + w + 2, top + areaH, Ui.alpha(Ui.PAPER, 0.08F));
            Ui.fill(g, x + w, ty, x + w + 3, ty + th, c.acc(Ui.LIME));
        }
    }

    // ---------------------------------------------------------------- parameters

    private void params(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        Font font = c.font();
        Member me = LobbyScreen.find(s, c.self());
        SyncConfigPayload sync = ClientGameStatus.latest();
        List<LobbyParam> all = shownParams(s, sync);
        int n = all.size();
        // Rows of two lines (label and setting now; a tier with its votes and voters' faces), 24 to 34 high; closer and
        // down to 20 high when space is short; on a still lower stage one line each, the label column only as wide as
        // the longest label, the chips closer and the votes as ticks along the chip's bottom edge.
        int gapY = 4;
        int rowH = Math.min(34, (h - (n - 1) * gapY) / n);
        if (rowH < 24) {
            gapY = 3;
            rowH = Math.min(24, (h - (n - 1) * gapY) / n);
        }
        boolean compact = rowH < 20;
        if (compact) {
            gapY = 2;
            rowH = Math.max(12, (h - (n - 1) * gapY) / n);
        }
        int textY = compact ? (rowH - 8) / 2 : rowH >= 24 ? 3 : 2;
        int lowY = rowH >= 24 ? rowH - 11 : rowH - 10;
        int labelW = Math.min(86, w / 4);
        if (compact) {
            int longest = 0;
            for (LobbyParam p : all) {
                longest = Math.max(longest, font.width(tr("lobby.param." + p.name().toLowerCase(Locale.ROOT))));
            }
            labelW = Math.min(labelW, longest + 6);
        }
        int chipGap = compact ? 2 : 4;
        int pad = compact ? 3 : 5;
        int chips = LobbyParam.TIERS + 1;
        for (int r = 0; r < n; r++) {
            LobbyParam p = all.get(r);
            int ry = y + r * (rowH + gapY);
            String id = p.name().toLowerCase(Locale.ROOT);
            Ui.textFit(g, font, tr("lobby.param." + id), x, ry + textY, labelW - 6, Ui.PAPER, false);
            if (!compact) {
                Ui.textFit(g, font, tr("lobby.param.current", currentLabel(p, sync)), x, ry + Math.min(14, rowH - 9), labelW - 6, Ui.DIM, false);
            }
            int decided = s.params().get(p.ordinal());
            int mine = me == null ? -1 : me.params().get(p.ordinal());
            List<String> labels = new ArrayList<>();
            labels.add(tr("lobby.param.keep"));
            for (int t = 0; t < LobbyParam.TIERS; t++) {
                labels.add(tierLabel(p, t));
            }
            int[] widths = chipWidths(font, labels, w - labelW - (chips - 1) * chipGap, pad * 2 - 2);
            int cx = x + labelW;
            for (int t = -1; t < LobbyParam.TIERS; t++) {
                int tier = t;
                int chipW = widths[t + 1];
                List<Member> voters = new ArrayList<>();
                if (tier >= 0) {
                    for (Member m : s.members()) {
                        if (m.params().get(p.ordinal()) == tier) {
                            voters.add(m);
                        }
                    }
                }
                boolean isDecided = decided == tier;
                boolean isMine = tier >= 0 && mine == tier;
                boolean hov = c.hover(cx, ry, chipW, rowH);
                boolean inv = Ui.first(c.since("param:" + id + ":" + tier));
                int fill = inv ? Ui.PAPER : isDecided ? c.acc(Ui.LIME) : hov ? Ui.PANEL2 : Ui.PANEL;
                Ui.plate(g, cx, ry, chipW, rowH, fill, 3);
                int ink = inv || isDecided ? Ui.INK : Ui.PAPER;
                Ui.textFit(g, font, labels.get(t + 1), cx + pad, ry + textY, chipW - pad * 2 + 2, ink, false);
                if (compact) {
                    for (int v = 0; v < voters.size() && pad + v * 3 + 2 <= chipW - pad; v++) {
                        Ui.fill(g, cx + pad + v * 3, ry + rowH - 2, cx + pad + v * 3 + 2, ry + rowH - 1, isDecided ? Ui.INK : c.acc(Ui.LIME));
                    }
                } else if (tier >= 0) {
                    Ui.text(g, font, String.valueOf(voters.size()), cx + 5, ry + lowY, isDecided ? Ui.INK : Ui.DIM, false);
                    faces(g, voters, cx + 13, ry + lowY, chipW - 16);
                }
                if (isMine) {
                    Ui.frame(g, cx, ry, chipW, rowH, isDecided ? Ui.INK : c.acc(Ui.LIME));
                } else if (hov && !isDecided) {
                    Ui.frame(g, cx, ry, chipW, rowH, Ui.alpha(Ui.LIME, 0.7F));
                }
                c.hit("param:" + id + ":" + tier, cx, ry, cx + chipW, ry + rowH, () -> {
                    c.mark("param:" + id + ":" + tier);
                    if (c.host(s)) {
                        LobbyScreen.send(new LobbyActionPayload(Kind.DECIDE_PARAM, p.name(), tier));
                        sent(true, false);
                    } else {
                        LobbyScreen.send(new LobbyActionPayload(Kind.VOTE_PARAM, p.name(), isMine ? -1 : tier));
                        sent(false, isMine);
                    }
                });
                cx += chipW + chipGap;
            }
        }
    }

    /**
     * The widths of a row's chips, {@code labels} on them, sharing {@code room}: equal shares, or, when an equal share
     * would cut a label and the labels fit together, each label's width plus an equal part of the room left.
     */
    private static int[] chipWidths(Font font, List<String> labels, int room, int padding) {
        int n = labels.size();
        int[] need = new int[n];
        int sum = 0;
        boolean cut = false;
        for (int i = 0; i < n; i++) {
            need[i] = font.width(labels.get(i)) + padding;
            sum += need[i];
            cut |= need[i] > room / n;
        }
        boolean shared = cut && sum <= room;
        int[] widths = new int[n];
        for (int i = 0; i < n; i++) {
            widths[i] = shared ? need[i] + (room - sum) / n : room / n;
        }
        return widths;
    }

    static String tierLabel(LobbyParam p, int tier) {
        return switch (p) {
            case PREPARING, WILD_DURATION -> tr("lobby.param.seconds", p.value(tier));
            case RUNNER_LIVES -> tr("lobby.param.lives", p.value(tier));
            case PACE -> tr("console.rules.pace." + LobbyParam.PACES[tier]);
            // The unit is on the setting's current value beside it; the tiers are the numbers alone.
            case SURVIVE_BORDER -> String.valueOf(p.value(tier));
        };
    }

    /**
     * The parameters the lobby offers, in the order they are applied: the timed-survival border only when the format
     * picked (or, kept, the current rules) leads to a timed-survival round.
     */
    static List<LobbyParam> shownParams(LobbyStatePayload s, SyncConfigPayload sync) {
        int format = s.format();
        boolean survive = format >= 0 && format < RulePresets.KEEP ? "SURVIVE".equals(RulePresets.runnerWin(format))
                : sync != null && RunnerVictoryType.fromConfig(sync.config().runnerVictoryType(), RunnerVictoryType.DRAGON)
                == RunnerVictoryType.SURVIVE_TIME;
        List<LobbyParam> shown = new ArrayList<>();
        for (LobbyParam p : LobbyParam.values()) {
            if (p != LobbyParam.SURVIVE_BORDER || survive) {
                shown.add(p);
            }
        }
        return shown;
    }

    /** The format the host picked, as the summary and the countdown show it. */
    static String formatLabel(LobbyStatePayload s) {
        return s.format() >= RulePresets.KEEP ? tr("lobby.format.keep") : tr("console.rules.preset." + s.format());
    }

    /** The tier the host picked for a parameter, or the setting as it stays when none was picked. */
    static String paramLabel(LobbyParam p, LobbyStatePayload s, SyncConfigPayload sync) {
        int tier = s.params().get(p.ordinal());
        if (tier < 0) {
            return tr("lobby.summary.unchanged", currentLabel(p, sync));
        }
        // Away from its row of tiers the border's number takes its unit.
        return p == LobbyParam.SURVIVE_BORDER ? tr("lobby.param.blocks", p.value(tier)) : tierLabel(p, tier);
    }

    /** The setting as the config the server last sent has it. */
    static String currentLabel(LobbyParam p, SyncConfigPayload sync) {
        if (sync == null) {
            return "-";
        }
        return switch (p) {
            case PREPARING -> tr("lobby.param.seconds", sync.config().preparingSeconds());
            case RUNNER_LIVES -> tr("lobby.param.lives", sync.config().runnerLives());
            case PACE -> tr("console.rules.pace." + sync.config().wildcardPace());
            case WILD_DURATION -> "OFF".equals(sync.config().wildcardPace()) ? tr("console.rules.pace.OFF")
                    : tr("lobby.param.seconds", RulePresets.wildcardTiming(sync.config().toConfig(), false));
            case SURVIVE_BORDER -> sync.config().surviveBorderEnabled() ? tr("lobby.param.blocks", sync.config().surviveBorderRadius())
                    : tr("lobby.param.border_off");
        };
    }

    // ---------------------------------------------------------------- ready

    private void ready(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        Font font = c.font();
        int lw = w * 11 / 20;
        Ui.plate(g, x, y, lw - 4, h, Ui.PANEL, 4);
        SyncConfigPayload sync = ClientGameStatus.latest();
        List<String> bans = new ArrayList<>();
        for (String id : s.bans()) {
            bans.add(CardFace.name(id));
        }
        int bansRow = BANS_ROW;
        Summary summary = summary(font, s, sync, bans, false, lw, h);
        if (!summary.layout().fits()) {
            summary = summary(font, s, sync, bans, true, lw, h);
        }
        List<String[]> rows = summary.rows();
        int keyW = summary.keyW();
        int max = summary.max();
        SummaryLayout layout = summary.layout();
        int[] lines = layout.lines();
        int ly = y + 6;
        for (int i = 0; i < rows.size() && ly + 9 <= y + h; i++) {
            // The summary lines arrive one frame apart after the step is uncovered, each 6, 2, then 0 pixels right.
            int e = Math.round(Ui.steps(c.sinceReveal() - (long) (i * Ui.FRAME_MS), 1, 6.0F, 2.0F, 0.0F));
            Ui.textFit(g, font, rows.get(i)[0], x + 8, ly, keyW, Ui.DIM, false);
            String text = i == bansRow && !bans.isEmpty() ? banList(font, bans, max, lines[i]) : rows.get(i)[1];
            List<String> value = wrapList(font, text, max, lines[i]);
            for (int l = 0; l < value.size(); l++) {
                Ui.text(g, font, value.get(l), x + 14 + keyW + e, ly + l * 10, Ui.PAPER, false);
            }
            ly += layout.gap() + (value.size() - 1) * 10;
        }
        int rx = x + lw + 2;
        int rw = w - lw - 2;
        Ui.plate(g, rx, y, rw, h, Ui.PANEL, 4);
        int ready = 0;
        int total = 0;
        for (Member m : s.members()) {
            if (asked(s, m, LobbyStep.READY.ordinal())) {
                total++;
                if (m.ready()) {
                    ready++;
                }
            }
        }
        Ui.text(g, font, tr("lobby.ready.count", ready, total), rx + 8, y + 6, ready == total && total > 0 ? c.acc(Ui.LIME) : Ui.PAPER, false);
        int my = y + 19;
        for (Member m : s.members()) {
            if (my + 10 > y + h) {
                break;
            }
            boolean spectator = "none".equals(m.role());
            int drop = Math.round(Ui.steps(c.since("member:" + m.id()), 1, 6.0F, 2.0F, 0.0F));
            Ui.fill(g, rx + 4, my - drop, rx + 6, my + 9 - drop, spectator ? Ui.DIM : ConsoleScreen.teamColor(m.role()));
            Ui.face(g, m.name(), rx + 9, my + 1 - drop, 1);
            // The host starts the round rather than getting ready.
            boolean host = m.id().equals(s.host());
            String tag = spectator ? tr("lobby.side.none") : host ? tr("lobby.tag.host")
                    : tr(m.ready() ? "lobby.tag.ready" : "lobby.tag.waiting");
            int tw = font.width(tag);
            Ui.textFit(g, font, m.name(), rx + 20, my + 1, rw - 30 - tw, spectator ? Ui.MUTED : Ui.PAPER, false);
            Ui.text(g, font, tag, rx + rw - 6 - tw, my + 1, !spectator && (host || m.ready()) ? c.acc(Ui.LIME) : Ui.DIM, false);
            my += 12;
        }
    }

    /**
     * Lines of a list such as 「猎人 3 人，逃亡者 3 人，观战 0 人」, broken only after a list mark so that no item is split
     * between its number and its unit. When the items need more than {@code maxLines} lines, the last line holds the rest
     * cut with an ellipsis; an item wider than a line falls back to {@link Ui#wrap}.
     */
    private static List<String> wrapList(Font font, String s, int max, int maxLines) {
        List<String> lines = listLines(font, s, max);
        if (lines == null) {
            return Ui.wrap(font, s, max, maxLines);
        }
        if (lines.size() <= maxLines) {
            return lines;
        }
        List<String> kept = new ArrayList<>(lines.subList(0, maxLines - 1));
        StringBuilder rest = new StringBuilder();
        for (String l : lines.subList(maxLines - 1, lines.size())) {
            // English items end in ", ", whose space went with the break; Chinese marks need none.
            if (!rest.isEmpty() && rest.charAt(rest.length() - 1) == ',') {
                rest.append(' ');
            }
            rest.append(l);
        }
        kept.add(Ui.fit(font, rest.toString(), max));
        return kept;
    }

    /** The summary's row of the banned cards, right under the format. */
    private static final int BANS_ROW = 1;

    /** The summary's rows (label and value), the width of the labels and of the values, and how they sit. */
    private record Summary(List<String[]> rows, int keyW, int max, SummaryLayout layout) {
    }

    /**
     * The summary in a panel {@code lw} wide and {@code h} high: the format, the bans, one row per parameter and the
     * sides. {@code folded}: the parameters share one row that says how many were changed, for a panel too low for a
     * row each (they are listed in full on the parameter step).
     */
    private static Summary summary(Font font, LobbyStatePayload s, SyncConfigPayload sync, List<String> bans, boolean folded, int lw, int h) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{tr("lobby.summary.format"), formatLabel(s)});
        rows.add(new String[]{tr("lobby.summary.bans"), bans.isEmpty() ? tr("lobby.summary.none") : String.join(tr("common.list_separator"), bans)});
        List<LobbyParam> params = shownParams(s, sync);
        if (folded) {
            long changed = params.stream().filter(p -> s.params().get(p.ordinal()) >= 0).count();
            rows.add(new String[]{tr("lobby.summary.params"),
                    changed == 0 ? tr("lobby.summary.params.none") : tr("lobby.summary.params.changed", changed)});
        } else {
            for (LobbyParam p : params) {
                rows.add(new String[]{tr("lobby.param." + p.name().toLowerCase(Locale.ROOT)), paramLabel(p, s, sync)});
            }
        }
        int[] sides = new int[3];
        for (Member m : s.members()) {
            sides["hunter".equals(m.role()) ? 0 : "runner".equals(m.role()) ? 1 : 2]++;
        }
        rows.add(new String[]{tr("lobby.summary.sides"), tr("lobby.summary.sides.value", sides[0], sides[1], sides[2])});
        int keyW = 0;
        for (String[] row : rows) {
            keyW = Math.max(keyW, font.width(row[0]));
        }
        keyW = Math.min(keyW, (lw - 20) / 2);
        int max = lw - keyW - 30;
        return new Summary(rows, keyW, max, summaryLayout(font, rows, bans.isEmpty() ? -1 : BANS_ROW, max, h));
    }

    /**
     * How the summary's rows sit in its panel: the step from one row to the next, and the lines each value takes.
     * {@code fits}: every row is in the panel and every value but the ban list has the lines it needs.
     */
    private record SummaryLayout(int gap, int[] lines, boolean fits) {
    }

    /**
     * The summary of {@code rows} in a panel {@code h} high, values {@code max} wide. Every value but the ban list gets
     * the lines it needs, up to three, top to bottom while there is room; the ban list at {@code bansRow} (-1 when
     * nothing is banned), which can say how many more cards there are, or only how many, takes the room left, up to
     * three lines. The rows stand 12 pixels apart, closer (down to 10) when that gives the other values their lines.
     */
    private static SummaryLayout summaryLayout(Font font, List<String[]> rows, int bansRow, int max, int h) {
        int n = rows.size();
        int[] need = new int[n];
        int needed = 0;
        for (int i = 0; i < n; i++) {
            need[i] = 1;
            if (i != bansRow) {
                List<String> natural = listLines(font, rows.get(i)[1], max);
                need[i] = Math.min(3, (natural == null ? Ui.wrap(font, rows.get(i)[1], max, Integer.MAX_VALUE) : natural).size());
            }
            needed += need[i] - 1;
        }
        // Each row takes the gap and each line past its first 10 pixels more, under a 6-pixel top and above a 9-pixel line.
        int gap = 12;
        while (gap > 10 && 15 + gap * (n - 1) + 10 * needed > h) {
            gap--;
        }
        int extra = Math.max(0, (h - 15 - gap * (n - 1)) / 10);
        boolean fits = 15 + gap * (n - 1) <= h;
        int[] lines = new int[n];
        for (int i = 0; i < n; i++) {
            lines[i] = 1;
            if (i != bansRow) {
                int more = Math.min(need[i] - 1, extra);
                lines[i] += more;
                extra -= more;
                fits &= lines[i] == need[i];
            }
        }
        if (bansRow >= 0) {
            lines[bansRow] += Math.min(2, extra);
        }
        return new SummaryLayout(gap, lines, fits);
    }

    /**
     * The banned cards' {@code names} as a list in {@code maxLines} lines {@code max} wide: all of them, or as many as
     * fit followed by how many more there are (「空降、路标等 6 张」, "Airdrop, Signpost and 4 more"), or only how many
     * when not even one name fits with that.
     */
    private static String banList(Font font, List<String> names, int max, int maxLines) {
        for (int k = names.size(); k >= 1; k--) {
            String shown = String.join(tr("common.list_separator"), names.subList(0, k));
            String text = k == names.size() ? shown : tr("lobby.summary.more", shown, names.size() - k, names.size());
            List<String> lines = listLines(font, text, max);
            if ((lines == null ? Ui.wrap(font, text, max, Integer.MAX_VALUE) : lines).size() <= maxLines) {
                return text;
            }
        }
        return tr("lobby.summary.bans_count", names.size());
    }

    /**
     * Every line of the list {@code s} {@code max} wide, broken only after a list mark, or null when an item is wider
     * than a line.
     */
    private static List<String> listLines(Font font, String s, int max) {
        List<String> items = new ArrayList<>();
        int from = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '，' || ch == '、' || ch == '；' || ch == ',' && i + 1 < s.length() && s.charAt(i + 1) == ' ') {
                items.add(s.substring(from, i + 1));
                from = i + 1;
            }
        }
        items.add(s.substring(from));
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String item : items) {
            String joined = line + item;
            if (!line.isEmpty() && font.width(joined.stripTrailing()) > max) {
                lines.add(line.stripTrailing());
                line = item.stripLeading();
            } else {
                line = joined;
            }
        }
        lines.add(line.stripTrailing());
        for (String l : lines) {
            if (font.width(l) > max) {
                return null;
            }
        }
        return lines;
    }

    /** The description's last line: what the card is in this lobby and what a click on it does. */
    private String cardState(boolean host, boolean banned, boolean voted) {
        String key = host ? banned ? "lift" : "ban" : voted ? "unvote" : banned ? "banned" : "vote";
        String full = tr("lobby.cards.state." + key);
        return "banned".equals(key) ? full : Ui.firstFit(c.font(), CardPreview.W - 12, full, tr("lobby.cards.state." + key + "_short"));
    }

    /** A vote or a decision went to the server: a member's vote ticks, the host's decision chimes, a withdrawal clicks low. */
    private static void sent(boolean host, boolean withdraw) {
        if (withdraw) {
            Sfx.play(Sfx.CLICK, 0.8F, 0.45F);
        } else if (host) {
            Sfx.play(Sfx.CONFIRM, 0.45F);
        } else {
            Sfx.play(Sfx.VOTE, 0.5F);
        }
    }

    // ---------------------------------------------------------------- card description

    /** Draws the hovered card's description beside it, above {@code bottom}; clears it when no card is hovered. */
    void preview(GuiGraphicsExtractor g, int screenW, int bottom, long now) {
        Card card = hovered;
        if (card == null) {
            preview.clear();
            return;
        }
        preview.draw(g, c.font(), card, hoverX, hoverY, CardFace.w(), screenW, bottom, now,
                hoverBanned ? Ui.MAG : Ui.LIME, c.acc(Ui.LIME), hoverState);
    }

    /** A covered or dimmed stage shows no description. */
    void dropHover() {
        hovered = null;
    }

    /** The card whose description was drawn in the last frame, or null. */
    String previewShown() {
        return preview.shown();
    }

    private static String tr(String key, Object... args) {
        return LobbyScreen.tr(key, args);
    }
}
