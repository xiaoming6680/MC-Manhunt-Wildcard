package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.MemberEntry;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundEvent;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 00 Result: the round report. The winner banner, the reason, a time line of the round (wildcards as lime diamonds,
 * kills as red crosses, players out as magenta squares), the best player and every player's kills, deaths and
 * (while the shop is on) points.
 *
 * <p>Entrance: the banner opens from the middle towards both sides, fast then slow, and lands with one inverted frame;
 * the title appears at its largest and drops back. A bright edge then sweeps the time line from the left and every
 * event it passes pops in with one inverted frame. The best player's card is stamped inverted for one frame while the
 * face pops; the rows follow one every two frames, each kill bar growing fast then slow.</p>
 */
final class ResultPage {
    private static final int MVP_W = 74;
    private static final int LEGEND_GAP = 9;
    private static final Set<String> MARKERS = Set.of("wildcard", "kill", "out");

    private record Player(String name, String team, boolean out, boolean you, int kills, int deaths, int points,
                          Map<String, Integer> bought) {
    }

    private final ConsoleScreen c;

    ResultPage(ConsoleScreen c) {
        this.c = c;
    }

    /** "Runners win" / "Hunters win" for the winner key of the round details. */
    static String winnerTitle(String winnerKey) {
        if (winnerKey.endsWith("team.hunters")) {
            return ConsoleScreen.tr("console.result.hunters_win");
        }
        if (winnerKey.endsWith("team.runners")) {
            return ConsoleScreen.tr("console.result.runners_win");
        }
        return ConsoleScreen.tr("console.result.draw");
    }

    private static int winnerColor(String winnerKey) {
        return ConsoleScreen.teamColor(winnerKey.endsWith("team.hunters") ? "hunter" : winnerKey.endsWith("team.runners") ? "runner" : "");
    }

    private static long frames(float n) {
        return (long) (n * Ui.FRAME_MS);
    }

    void render(GuiGraphicsExtractor g) {
        Font font = c.font();
        c.pageHeader(g, "00", ConsoleScreen.tr("console.result.title"), "RESULT", null, 0);
        int x0 = c.cx0();
        int cw = c.cw();
        RoundDetailsPayload details = ClientGameStatus.details;
        if (details == null) {
            ConsoleScreen.Enter e = c.enter(1);
            if (e.vis()) {
                Ui.text(g, font, ConsoleScreen.tr("console.result.none"), x0 + e.dx(), 31, Ui.MUTED, false);
            }
            return;
        }
        long base = c.pageBase();
        List<RoundEvent> all = details.events() == null ? List.of() : details.events();
        List<RoundEvent> markers = all.stream().filter(e -> MARKERS.contains(e.kind())).toList();
        int length = matchLength(all);
        int y = 31;
        banner(g, details.winner(), length, x0, y, cw, base);
        y += 28;
        if (c.t() > base + frames(9) || Ui.reduce()) {
            Ui.textFit(g, font, HunterWildcardText.fromSpec(details.reason()).getString(), x0, y, cw, Ui.PAPER, false);
        }
        y += 16;
        int ty = y + 8;
        timeline(g, markers, length, x0 + 2, cw - 4, ty, base);
        players(g, details, x0, ty + 24, cw, base);
    }

    /**
     * Round length in seconds: the end event, else the last event, else the server's round clock while the round is
     * ending; 0 when unknown.
     */
    private static int matchLength(List<RoundEvent> events) {
        int last = 0;
        for (RoundEvent e : events) {
            if ("end".equals(e.kind())) {
                return Math.max(0, e.second());
            }
            last = Math.max(last, e.second());
        }
        SyncConfigPayload sync = ConsoleScreen.sync();
        if (last == 0 && sync != null && ConsoleScreen.phase() == GameState.ENDING) {
            return Math.max(0, sync.roundSeconds());
        }
        return last;
    }

    /** The winner banner: opens from the middle, lands inverted for one frame, then the title pops. */
    private void banner(GuiGraphicsExtractor g, String winner, int length, int x0, int y, int cw, long base) {
        long d1 = c.t() - base - frames(4);
        if (d1 < 0 && !Ui.reduce()) {
            return;
        }
        Font font = c.font();
        int full = cw - 12;
        int bw = Math.round(full * (Ui.reduce() ? 1 : Ui.remain(d1, 0.6)));
        int bx = Math.round(x0 + full / 2.0F - bw / 2.0F);
        Ui.slab(g, bx, y, bw, 24, Ui.first(d1 - frames(6)) ? Ui.PAPER : c.acc(winnerColor(winner)));
        if (d1 < frames(6) && !Ui.reduce()) {
            return;
        }
        String duration = length > 0 ? ConsoleScreen.tr("console.result.duration", Ui.mmss(length)) : "";
        String title = winnerTitle(winner);
        int k = Ui.scaleToFit(font, title, 2, full - 26 - font.width(duration) - 18);
        float pk = Ui.pop(c.t() - base - frames(10), Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(Ui.slabLeftX(x0, y, 24, y + 12 - 4 * k, k, 10), y + 12);
        g.pose().scale(pk, pk);
        Ui.big(g, font, title, 0, -4 * k, k, Ui.INK, false);
        g.pose().popMatrix();
        if (!duration.isEmpty()) {
            Ui.text(g, font, duration, Ui.slabRightX(font, duration, x0, y, full, 24, y + 8, 1, 10), y + 8, Ui.alpha(Ui.INK, 0.75F), false);
        }
    }

    /** The time line: a bright edge sweeps from the left; each event pops in when the edge reaches it. */
    private void timeline(GuiGraphicsExtractor g, List<RoundEvent> events, int length, int tx0, int tw, int ty, long base) {
        Font font = c.font();
        long sweepT0 = base + frames(12);
        float sw = Ui.reduce() ? 1 : Ui.remain(c.t() - sweepT0, 0.9);
        int edge = Math.round(tw * sw);
        Ui.fill(g, tx0, ty, tx0 + tw, ty + 1, Ui.alpha(Ui.PAPER, 0.14F));
        Ui.fill(g, tx0, ty, tx0 + edge, ty + 1, Ui.alpha(Ui.PAPER, 0.5F));
        if (sw > 0 && sw < 0.995F && !Ui.reduce()) {
            Ui.fill(g, tx0 + edge, ty - 6, tx0 + edge + 1, ty + 7, Ui.PAPER);
        }
        float span = Math.max(1, length);
        for (RoundEvent e : events) {
            int ex = tx0 + Math.round(tw * Math.min(Math.max(0, e.second()), span) / span);
            if (ex > tx0 + edge && !Ui.reduce()) {
                continue;
            }
            long at = sweepT0 + reachedAfter(ex - tx0, tw);
            boolean inv = Ui.first(c.t() - at);
            float k = Ui.pop(c.t() - at, Ui.POP_BIG);
            g.pose().pushMatrix();
            g.pose().translate(ex, ty);
            g.pose().scale(k, k);
            switch (e.kind()) {
                case "wildcard" -> Ui.diamond(g, 0, -5, 2, inv ? Ui.PAPER : Ui.LIME);
                case "kill" -> cross(g, 0, 5, 2, inv ? Ui.PAPER : Ui.HUNT);
                default -> Ui.fill(g, -2, 3, 3, 8, inv ? Ui.PAPER : Ui.MAG);
            }
            g.pose().popMatrix();
            if (c.mouseIn(ex - 4, ty - 9, ex + 5, ty + 10)) {
                c.tipAtMouse(ConsoleScreen.tr("console.result.event_tip", Ui.mmss(e.second()),
                        HunterWildcardText.fromSpec(e.spec()).getString()));
            }
        }
        Ui.text(g, font, "0:00", tx0, ty + 10, Ui.DIM, false);
        if (length > 0) {
            Ui.textRight(g, font, Ui.mmss(length), tx0 + tw, ty + 10, Ui.DIM, false);
        }
        if (events.isEmpty()) {
            Ui.textCentered(g, font, ConsoleScreen.tr("console.result.no_events"), tx0 + tw / 2, ty + 10, Ui.DIM, false);
        } else {
            legend(g, tx0 + tw / 2, ty);
        }
    }

    /** Milliseconds after the sweep starts at which its edge reaches {@code px} (inverse of the 0.9 slide). */
    private static long reachedAfter(int px, int tw) {
        if (px <= 0) {
            return 0;
        }
        return (long) (Ui.FRAME_MS * Math.log(1 - Math.min(0.999, px / (double) tw)) / Math.log(0.9));
    }

    /** Diagonal cross of radius {@code r} centred on the pixel (cx, cy). */
    private static void cross(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            Ui.fill(g, cx + i, cy + i, cx + i + 1, cy + i + 1, color);
            Ui.fill(g, cx + i, cy - i, cx + i + 1, cy - i + 1, color);
        }
    }

    private void legend(GuiGraphicsExtractor g, int cx, int ty) {
        Font font = c.font();
        String wild = ConsoleScreen.tr("console.result.legend.wildcard");
        String kill = ConsoleScreen.tr("console.result.legend.kill");
        String out = ConsoleScreen.tr("console.result.legend.out");
        int total = font.width(wild) + LEGEND_GAP + font.width(kill) + LEGEND_GAP + font.width(out);
        int wx = Math.round(cx - total / 2.0F);
        int kx = wx + font.width(wild) + LEGEND_GAP;
        int ox = kx + font.width(kill) + LEGEND_GAP;
        Ui.diamond(g, wx - 5, ty + 14, 1, Ui.LIME);
        Ui.text(g, font, wild, wx, ty + 10, Ui.DIM, false);
        cross(g, kx - 4, ty + 14, 1, Ui.HUNT);
        Ui.text(g, font, kill, kx, ty + 10, Ui.DIM, false);
        Ui.fill(g, ox - 5, ty + 13, ox - 2, ty + 16, Ui.MAG);
        Ui.text(g, font, out, ox, ty + 10, Ui.DIM, false);
    }

    private static boolean showPoints() {
        SyncConfigPayload sync = ConsoleScreen.sync();
        return sync != null && sync.config().shopEnabled();
    }

    /** Result members, best first: by points while the shop is on, otherwise by kills; fewer deaths break ties. */
    private static List<Player> ranked(RoundDetailsPayload details, boolean points) {
        var player = Minecraft.getInstance().player;
        String self = player == null ? "" : player.getName().getString();
        List<Player> list = new ArrayList<>();
        for (MemberEntry e : details.resultMembers()) {
            String team = e.role().endsWith("role.hunter") ? "hunter" : e.role().endsWith("role.runner") ? "runner" : "none";
            list.add(new Player(ConsoleScreen.text(e.name()), team, e.state().endsWith("ui.member.out"), e.name().equals(self),
                    e.kills(), e.deaths(), e.points(), e.bought()));
        }
        Comparator<Player> byKills = Comparator.comparingInt(Player::kills).reversed();
        Comparator<Player> order = points ? Comparator.comparingInt(Player::points).reversed().thenComparing(byKills) : byKills;
        list.sort(order.thenComparingInt(Player::deaths));
        return list;
    }

    /**
     * Operators end the result phase early and go back to the lobby (the match page); after the phase has ended on
     * its own the button only switches page.
     */
    private void lobbyButton(GuiGraphicsExtractor g, int x0, int cw) {
        String label = ConsoleScreen.tr("console.result.lobby");
        int w = Math.max(64, c.font().width(label) + 16);
        c.btn(g, "result:lobby", x0 + cw - w, c.gh() - 32 - 14, w, 14, label, true, () -> {
            if (ConsoleScreen.phase() == com.xiaoming.hunterwildcard.game.GameState.ENDING) {
                c.send(new com.xiaoming.hunterwildcard.network.HunterWildcardPackets.GameActionPayload(
                        com.xiaoming.hunterwildcard.network.HunterWildcardPackets.GameAction.STOP_GAME));
            }
            c.showTab("match");
            c.status(ConsoleScreen.tr("console.result.lobby_done"), Ui.LIME);
        });
    }

    /** Best player card on the left (only when someone scored), the table on the right. */
    private void players(GuiGraphicsExtractor g, RoundDetailsPayload details, int x0, int y, int cw, long base) {
        boolean points = showPoints();
        List<Player> sorted = ranked(details, points);
        int y1 = c.gh() - 32 - (ConsoleScreen.op() ? 18 : 0);
        if (ConsoleScreen.op()) {
            lobbyButton(g, x0, cw);
        }
        if (sorted.isEmpty()) {
            if (c.t() >= base + frames(16) || Ui.reduce()) {
                Ui.text(g, c.font(), ConsoleScreen.tr("console.result.no_members"), x0, y, Ui.DIM, false);
            }
            return;
        }
        Player best = sorted.get(0);
        boolean hasBest = best.kills() > 0 || (points && best.points() > 0);
        // In a narrow window the table needs the card's room: beside it a name or the purchases heading would be cut.
        if (hasBest && !tableFits(sorted, points, cw - MVP_W - 8)) {
            hasBest = false;
        }
        if (hasBest) {
            bestCard(g, best, points, x0, y, y1, base);
        }
        int indent = hasBest ? MVP_W + 8 : 0;
        table(g, sorted, points, x0 + indent, y, cw - indent, y1, base);
    }

    /** Where the table's columns sit in a table {@code rw} wide. */
    private record Columns(int deathsX, int kx0, int nameW, int buyX0, int buyW) {
    }

    private Columns columns(boolean points, int rw) {
        Font font = c.font();
        int deathsX = Math.round(rw * (points ? 0.84F : 1.0F));
        // Further left when the headings are wide (English), so the kills and deaths headings keep a gap.
        int kx0 = Math.min(Math.round(rw * 0.62F), deathsX - font.width(ConsoleScreen.tr("console.result.col.deaths"))
                - font.width(ConsoleScreen.tr("console.result.col.kills")) - 8);
        int nameW = Math.round(rw * (points ? 0.34F : 0.6F)) - 8;
        int buyX0 = Math.round(rw * 0.36F);
        return new Columns(deathsX, kx0, nameW, buyX0, kx0 - buyX0 - 6);
    }

    /** True when every player's name and (while the shop is on) the purchases heading show whole in a table {@code rw} wide. */
    private boolean tableFits(List<Player> sorted, boolean points, int rw) {
        Font font = c.font();
        Columns col = columns(points, rw);
        for (Player p : sorted) {
            if (font.width(p.name()) > col.nameW()) {
                return false;
            }
        }
        return !points || font.width(ConsoleScreen.tr("console.result.col.bought")) <= col.buyW();
    }

    private void bestCard(GuiGraphicsExtractor g, Player best, boolean points, int x0, int y, int y1, long base) {
        long md = c.t() - base - frames(16);
        if (md < 0 && !Ui.reduce()) {
            return;
        }
        Font font = c.font();
        boolean inv = Ui.first(md);
        float k = Ui.pop(md, Ui.POP_BIG);
        Ui.plate(g, x0, y, MVP_W, y1 - y, inv ? Ui.PAPER : Ui.PANEL, 4);
        Ui.fill(g, x0, y + 4, x0 + 2, y1 - 4, ConsoleScreen.teamColor(best.team()));
        int mx = x0 + MVP_W / 2;
        g.pose().pushMatrix();
        g.pose().translate(mx, y + 20);
        g.pose().scale(k, k);
        Ui.fill(g, -14, -14, 14, 14, 0xFF16161C);
        Ui.face(g, best.name(), -12, -12, 3);
        g.pose().popMatrix();
        Ui.plate(g, mx - 13, y + 36, 26, 10, Ui.LIME, 1);
        Ui.textCentered(g, font, Ui.fit(font, ConsoleScreen.tr("console.result.mvp"), 24), mx, y + 37, Ui.INK, false);
        Ui.textCentered(g, font, Ui.fit(font, best.name(), MVP_W - 6), mx, y + 50, inv ? Ui.INK : Ui.PAPER, !inv);
        // One stat per line, label left and value right: on one line the points were cut off with an ellipsis.
        stat(g, font, ConsoleScreen.tr("console.result.col.kills"), String.valueOf(best.kills()), x0, y + 62, Ui.PAPER);
        if (points) {
            stat(g, font, ConsoleScreen.tr("console.result.col.points"), String.valueOf(best.points()), x0, y + 73, Ui.LIME);
        }
    }

    private static void stat(GuiGraphicsExtractor g, Font font, String label, String value, int x0, int y, int color) {
        int left = x0 + 8;
        int right = x0 + MVP_W - 6;
        Ui.text(g, font, Ui.fit(font, label, right - left - font.width(value) - 4), left, y, Ui.MUTED, false);
        Ui.textRight(g, font, value, right, y, color, false);
    }

    /**
     * One row per player, one every two frames; kill bars grow fast then slow. While the shop is on, a column shows
     * the icons of each player's purchases of the round; hovering it lists them by name.
     */
    private void table(GuiGraphicsExtractor g, List<Player> sorted, boolean points, int rx, int y, int rw, int y1, long base) {
        Font font = c.font();
        int n = sorted.size();
        int maxK = Math.max(1, sorted.stream().mapToInt(Player::kills).max().orElse(0));
        int rowH = Math.clamp((y1 - y - 12) / n, 10, 13);
        String killsLabel = ConsoleScreen.tr("console.result.col.kills");
        String deathsLabel = ConsoleScreen.tr("console.result.col.deaths");
        Columns col = columns(points, rw);
        int deathsX = col.deathsX();
        int kx0 = col.kx0();
        int bwMax = Math.clamp(deathsX - kx0 - font.width("00") - font.width(String.valueOf(maxK)) - 6, 6,
                Math.max(6, Math.round(rw * 0.16F)));
        int cap = Math.floorDiv(y1 - y - 22, rowH) + 1;
        int shown = cap >= n ? n : Math.max(0, cap - 1);
        int nameW = col.nameW();
        int buyX0 = col.buyX0();
        int buyW = col.buyW();
        Ui.text(g, font, ConsoleScreen.tr("console.result.col.player"), rx, y, Ui.DIM, false);
        if (points) {
            Ui.text(g, font, Ui.fit(font, ConsoleScreen.tr("console.result.col.bought"), buyW), rx + buyX0, y, Ui.DIM, false);
        }
        Ui.text(g, font, killsLabel, rx + kx0, y, Ui.DIM, false);
        Ui.textRight(g, font, deathsLabel, rx + deathsX, y, Ui.DIM, false);
        if (points) {
            Ui.textRight(g, font, ConsoleScreen.tr("console.result.col.points"), rx + rw, y, Ui.DIM, false);
        }
        for (int i = 0; i < shown; i++) {
            int ry = y + 12 + i * rowH;
            long at = base + frames(18 + i * 2);
            if (c.t() < at && !Ui.reduce()) {
                continue;
            }
            Player m = sorted.get(i);
            int color = ConsoleScreen.teamColor(m.team());
            if (m.you()) {
                Ui.fill(g, rx - 2, ry - 1, rx + rw, ry + 10, Ui.alpha(Ui.PAPER, 0.05F));
            }
            Ui.fill(g, rx, ry + 1, rx + 2, ry + 8, color);
            Ui.text(g, font, Ui.fit(font, m.name(), nameW), rx + 5, ry, m.out() ? Ui.MUTED : Ui.PAPER, false);
            if (points) {
                purchases(g, font, m, rx + buyX0, ry, buyW);
            }
            int bx = rx + kx0;
            float grow = Ui.reduce() ? 1 : Ui.remain(c.t() - at, 0.7);
            int bw = Math.max(1, Math.round(bwMax * m.kills() / (float) maxK * grow));
            Ui.fill(g, bx, ry + 2, bx + bw, ry + 7, color);
            Ui.text(g, font, String.valueOf(m.kills()), bx + bw + 2, ry, Ui.PAPER, false);
            Ui.textRight(g, font, String.valueOf(m.deaths()), rx + deathsX, ry, Ui.MUTED, false);
            if (points) {
                Ui.textRight(g, font, String.valueOf(m.points()), rx + rw, ry, c.acc(Ui.LIME), false);
            }
        }
        if (shown < n) {
            Ui.text(g, font, ConsoleScreen.tr("console.match.more", n - shown), rx + 5, y + 12 + shown * rowH, Ui.DIM, false);
        }
    }

    /** Purchase icons in catalog order, as many as fit, then "+n"; a dash when the player bought nothing. */
    private void purchases(GuiGraphicsExtractor g, Font font, Player m, int x, int y, int w) {
        if (m.bought().isEmpty()) {
            Ui.text(g, font, "-", x, y, Ui.DIM, false);
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add(ConsoleScreen.tr("console.result.bought_tip", m.name()));
        int ix = x;
        int hidden = 0;
        for (Map.Entry<String, Integer> e : m.bought().entrySet()) {
            ShopCatalog.Offer offer = ShopCatalog.get(e.getKey());
            if (offer == null) {
                continue;
            }
            lines.add(ConsoleScreen.tr("console.result.bought_line", ShopScreen.name(offer), e.getValue()));
            if (ix + 8 <= x + w - font.width("+00")) {
                Icons.draw(g, offer.icon(), ix, y, 1);
                ix += 9;
            } else {
                hidden++;
            }
        }
        if (hidden > 0) {
            Ui.text(g, font, "+" + hidden, ix + 1, y, Ui.MUTED, false);
        }
        if (c.mouseIn(x, y - 1, x + w, y + 9)) {
            c.tipAtMouse(lines.toArray(String[]::new));
        }
    }
}
