package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.MemberEntry;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 01 Match: the line-up. Hunters on the left (red), runners on the right (blue), a VS on the spine between them;
 * the top band states the phase and its clock in large type. Each side's goal stands under its slab, in two lines
 * when one does not hold it; both rosters then start one line lower.
 *
 * <p>Entrance: both rosters slide in fast-then-slow and meet at the spine; on contact the VS appears at its largest
 * with one inverted frame and drops back, and the members are stamped in one row per frame. Joining a side sends a
 * team-coloured token from the old row (or the bench under the spine) to the new one; leaving shatters the own row
 * and shakes the roster.</p>
 */
final class MatchPage {
    private record Member(String name, String team, String state, int lives, int respawnSeconds, boolean you) {
        boolean out() {
            return state.endsWith("ui.member.out");
        }

        boolean respawning() {
            return state.endsWith("ui.member.respawning");
        }

        boolean hidden() {
            return state.endsWith("ui.member.hidden");
        }

        /** Lost the connection; the seat is held for {@code respawnSeconds} more seconds. */
        boolean held() {
            return state.endsWith("ui.member.seat_held");
        }
    }

    private final ConsoleScreen c;
    private long fxBase = -1;
    // The clock second last drawn and when it turned, for the one-frame mark under the last digit.
    private long rulerSecond = -1;
    private long rulerSecondAt = -100_000L;
    private final int[][] youRow = new int[2][];
    private int[] bench;
    /** Goal lines of the side with more in the last frame: the rosters start one line lower for each past the first. */
    private int goalRows = 1;

    MatchPage(ConsoleScreen c) {
        this.c = c;
    }

    private static List<Member> members() {
        List<Member> list = new ArrayList<>();
        var details = ClientGameStatus.details;
        if (details == null) {
            return list;
        }
        var player = Minecraft.getInstance().player;
        String self = player == null ? "" : player.getName().getString();
        for (MemberEntry e : details.members()) {
            String team = e.role().endsWith("role.hunter") ? "hunter" : e.role().endsWith("role.runner") ? "runner" : "none";
            String name = ConsoleScreen.text(e.name());
            list.add(new Member(name, team, e.state(), e.lives(), e.respawnSeconds(), e.name().equals(self)));
        }
        return list;
    }

    static String runnerGoal(ModConfig cfg) {
        return switch (RulesDraft.runnerWin(cfg)) {
            case "SURVIVE" -> ConsoleScreen.tr("console.goal.runner.survive", Ui.mmss(cfg.surviveTimeSeconds));
            case "COLLECT" -> ConsoleScreen.tr("console.goal.runner.collect", cfg.targetItemCount, ItemChoices.label(cfg.targetItemId));
            case "REACH" -> ConsoleScreen.tr("console.goal.runner.reach");
            default -> ConsoleScreen.tr("console.goal.runner.dragon");
        };
    }

    static String hunterGoal(ModConfig cfg) {
        return switch (RulesDraft.hunterWin(cfg)) {
            case "ANY" -> ConsoleScreen.tr("console.goal.hunter.any");
            case "KILLS" -> ConsoleScreen.tr("console.goal.hunter.kills", cfg.hunterRunnerKillTarget);
            default -> ConsoleScreen.tr("console.goal.hunter.all");
        };
    }

    /** A side's goal under its slab {@code w} wide: at most two lines, the second one only when the first cannot hold it. */
    private static List<String> goalLines(Font font, String team, ModConfig cfg, int w) {
        return Ui.wrap(font, "runner".equals(team) ? runnerGoal(cfg) : hunterGoal(cfg), w - 2, 2);
    }

    private static String phaseName(GameState phase) {
        return ConsoleScreen.tr("console.phase." + phase.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static int phaseColor(GameState phase) {
        return phase == GameState.ENDING ? Ui.MAG : phase == GameState.WAITING ? Ui.MUTED : Ui.LIME;
    }

    void render(GuiGraphicsExtractor g) {
        Font font = c.font();
        if (fxBase != c.pageBase()) {
            fxBase = c.pageBase();
            c.clearFx();
        }
        GameState phase = ConsoleScreen.phase();
        SyncConfigPayload sync = ConsoleScreen.sync();
        ModConfig cfg = RulesDraft.base();
        c.pageHeader(g, "01", ConsoleScreen.tr("console.tab.match"), "MATCH", phaseName(phase), phaseColor(phase));
        int x0 = c.cx0();
        int cw = c.cw();
        int y = 30;
        List<Member> all = members();
        long hunters = all.stream().filter(m -> m.team().equals("hunter")).count();
        long runners = all.stream().filter(m -> m.team().equals("runner")).count();
        ConsoleScreen.Enter e1 = c.enter(1);
        if (e1.vis() && sync != null) {
            int x = x0 + e1.dx();
            String label;
            List<String[]> segs = new ArrayList<>();
            String note = null;
            int noteColor = Ui.MUTED;
            long secs = sync.phaseRemainingSeconds() - (c.since(ClientGameStatus.receivedAt) / 1000);
            switch (phase) {
                case WAITING -> {
                    label = ConsoleScreen.tr("console.match.waiting");
                    segs.add(new String[]{String.valueOf(hunters), "H"});
                    segs.add(new String[]{" : ", "P"});
                    segs.add(new String[]{String.valueOf(runners), "R"});
                    boolean ready = hunters > 0 && runners > 0;
                    note = ConsoleScreen.tr(ready ? "console.match.ready" : "console.match.need_teams");
                    noteColor = ready ? Ui.LIME : Ui.MAG;
                }
                case PREPARING -> {
                    label = ConsoleScreen.tr("console.match.preparing_left");
                    segs.add(new String[]{Ui.mmss(Math.max(0, secs)), "L"});
                    note = ConsoleScreen.tr("console.match.preparing_note", cfg == null ? 20 : cfg.hunterPrepareBoundaryRadius);
                }
                case RUNNING -> {
                    label = ConsoleScreen.tr("console.match.elapsed");
                    segs.add(new String[]{Ui.mmss(sync.roundSeconds() + c.since(ClientGameStatus.receivedAt) / 1000), "P"});
                }
                default -> {
                    label = ConsoleScreen.tr("console.match.ended");
                    var details = ClientGameStatus.details;
                    String winner = details == null ? "" : details.winner();
                    segs.add(new String[]{ResultPage.winnerTitle(winner), winner.contains("hunter") ? "H" : "R"});
                    note = ConsoleScreen.tr("console.match.see_result");
                }
            }
            Ui.text(g, font, label, x, y, Ui.MUTED, false);
            int bx = x;
            for (String[] seg : segs) {
                int color = switch (seg[1]) {
                    case "H" -> Ui.HUNT;
                    case "R" -> Ui.RUN;
                    case "L" -> Ui.LIME;
                    default -> Ui.PAPER;
                };
                Ui.big(g, font, seg[0], bx, y + 9, 2, color, true);
                bx += font.width(seg[0]) * 2;
            }
            if (phase == GameState.PREPARING || phase == GameState.RUNNING) {
                long clock = phase == GameState.PREPARING ? Math.max(0, secs)
                        : sync.roundSeconds() + c.since(ClientGameStatus.receivedAt) / 1000;
                float frac = phase == GameState.PREPARING
                        ? 1.0F - clock / (float) Math.max(1, cfg == null ? 1 : cfg.preparingSeconds)
                        : (clock % 60) / 60.0F;
                ruler(g, font, x, y, bx, x0 + Math.round(cw * 0.42F) + e1.dx(), clock, frac);
            }
            int rx = Math.max(bx + 14, x0 + Math.round(cw * 0.42F) + e1.dx());
            int room = x0 + cw + e1.dx() - rx;
            if (phase == GameState.RUNNING) {
                Ui.text(g, font, ConsoleScreen.tr("console.match.current_card"), rx, y, Ui.MUTED, false);
                String active = sync.activeWildcard();
                if (sync.activeWildcardRunning() && !active.isEmpty()) {
                    String name = HunterWildcardText.wildcardName(active).getString();
                    Ui.text(g, font, Ui.fit(font, name, room), rx, y + 10, c.acc(Ui.LIME), true);
                    if (sync.activeWildcardRemainingSeconds() >= 0) {
                        long left = sync.activeWildcardRemainingSeconds() - c.since(ClientGameStatus.receivedAt) / 1000;
                        String rest = ConsoleScreen.tr("console.match.card_left", Ui.mmss(Math.max(0, left)));
                        if (font.width(name) + 6 + font.width(rest) <= room) {
                            Ui.text(g, font, rest, rx + font.width(name) + 6, y + 10, Ui.PAPER, false);
                        }
                    }
                } else {
                    Ui.text(g, font, ConsoleScreen.tr("console.match.no_card"), rx, y + 10, Ui.MUTED, false);
                }
                String next;
                if (cfg != null && cfg.wildcardsOff()) {
                    next = ConsoleScreen.tr("console.match.next_off");
                } else if (sync.nextWildcardSeconds() >= 0) {
                    long left = sync.nextWildcardSeconds() - c.since(ClientGameStatus.receivedAt) / 1000;
                    next = ConsoleScreen.tr("console.match.next_in", Ui.mmss(Math.max(0, left)));
                } else {
                    next = ConsoleScreen.tr("console.match.next_pending");
                }
                Ui.textFit(g, font, next, rx, y + 21, room, Ui.MUTED, false);
            } else if (note != null && room > 20) {
                List<String> lines = Ui.wrap(font, note, room, 2);
                for (int i = 0; i < lines.size(); i++) {
                    Ui.text(g, font, lines.get(i), rx, y + 6 + i * 10, noteColor, false);
                }
            }
        }
        y += 33;
        int adminH = ConsoleScreen.op() ? 20 : 0;
        int areaH = c.gh() - 32 - adminH - y;
        int colW = (cw - 30) / 2;
        int spineX = x0 + colW + 15;
        ConsoleScreen.Enter left = c.enterFrom(2, -50);
        ConsoleScreen.Enter right = c.enterFrom(2, 50);
        long rowsBase = c.pageBase() + (long) (11 * Ui.FRAME_MS);
        youRow[0] = null;
        youRow[1] = null;
        goalRows = cfg == null ? 1 : Math.max(goalLines(font, "hunter", cfg, colW).size(), goalLines(font, "runner", cfg, colW).size());
        c.clip(ConsoleScreen.LW + 2, y - 2, c.gw(), y + areaH + 2);
        if (left.vis()) {
            roster(g, "hunter", x0 + left.dx(), y, colW, areaH, left, rowsBase, all, cfg, goalRows);
        }
        if (right.vis()) {
            roster(g, "runner", x0 + colW + 30 + right.dx(), y, colW, areaH, right, rowsBase, all, cfg, goalRows);
        }
        c.unclip();
        // Spine and VS: the frame both sides meet, the VS appears at its largest, inverted for one frame, then drops back.
        long vd = left.d() - (long) (7 * Ui.FRAME_MS);
        Ui.fill(g, spineX, y + 2, spineX + 1, y + areaH - 18, Ui.alpha(Ui.PAPER, 0.1F));
        if (vd >= 0 || Ui.reduce()) {
            int my = y + (areaH - 18) / 2;
            float k = Ui.pop(vd, Ui.POP_BIG);
            boolean inv = Ui.first(vd);
            g.pose().pushMatrix();
            g.pose().translate(spineX, my);
            g.pose().scale(k, k);
            if (inv) {
                Ui.plate(g, -13, -10, 27, 20, Ui.PAPER, 3);
            }
            Ui.big(g, font, "V", -12, -9, 2, inv ? Ui.INK : Ui.PAPER, !inv);
            Ui.big(g, font, "S", 1, -5, 2, inv ? Ui.INK : Ui.PAPER, !inv);
            g.pose().popMatrix();
        }
        bench = new int[]{spineX, y + areaH - 24};
        if ("none".equals(ConsoleScreen.role()) && (left.d() >= 7 * Ui.FRAME_MS || Ui.reduce())) {
            Ui.textCentered(g, font, ConsoleScreen.tr("console.match.bench"), spineX, y + areaH - 28, Ui.MUTED, false);
        }
        ConsoleScreen.Enter e4 = c.enter(4);
        if (ConsoleScreen.op() && e4.vis()) {
            int by = c.gh() - 32 - 14;
            int bw = (cw - 8) / 3;
            int bx = x0 + e4.dx();
            boolean waiting = phase == GameState.WAITING;
            // A round starts from the lobby: the button opens it for everyone, or goes back to the one already open.
            boolean lobby = com.xiaoming.hunterwildcard.client.lobby.LobbyClient.isOpen();
            c.btn(g, "start", bx, by, bw, 14, ConsoleScreen.tr(lobby ? "console.match.back_to_lobby" : "console.match.open_lobby"),
                    waiting, !waiting, false, 0, () -> {
                        if (lobby) {
                            com.xiaoming.hunterwildcard.client.lobby.LobbyClient.reopen(net.minecraft.client.Minecraft.getInstance());
                        } else {
                            c.send(new HunterWildcardPackets.GameActionPayload(HunterWildcardPackets.GameAction.OPEN_LOBBY));
                            c.status(ConsoleScreen.tr("console.status.lobby_sent"), Ui.LIME);
                        }
                    });
            c.btn(g, "roll", bx + bw + 4, by, bw, 14, ConsoleScreen.tr("console.match.roll"), false,
                    phase != GameState.RUNNING || (cfg != null && cfg.wildcardsOff()), false, 0, () -> {
                        c.send(new HunterWildcardPackets.GameActionPayload(HunterWildcardPackets.GameAction.ROLL_WILDCARD));
                        c.status(ConsoleScreen.tr("console.status.roll_sent"), Ui.LIME);
                    });
            boolean live = ConsoleScreen.inGame();
            c.btn(g, "stop", bx + (bw + 4) * 2, by, bw, 14, ConsoleScreen.tr("console.match.stop"), false, !live, live, 0, () -> {
                c.send(new HunterWildcardPackets.GameActionPayload(HunterWildcardPackets.GameAction.STOP_GAME));
                c.status(ConsoleScreen.tr("console.status.stop_sent"), Ui.MAG);
            });
        }
        c.drawFx(g);
    }

    /** One side's slab, goal and members; {@code goalRows} is the number of goal lines of the side that has more. */
    private void roster(GuiGraphicsExtractor g, String team, int x, int y, int w, int h, ConsoleScreen.Enter ent, long rowsBase,
                        List<Member> all, ModConfig cfg, int goalRows) {
        Font font = c.font();
        int color = ConsoleScreen.teamColor(team);
        List<Member> list = all.stream().filter(m -> m.team().equals(team)).toList();
        x += c.shakeX("roster:" + team);
        boolean contact = !Ui.reduce() && ent.d() >= 7 * Ui.FRAME_MS && ent.d() < 8 * Ui.FRAME_MS;
        Ui.slab(g, x, y, w, 14, contact ? Ui.PAPER : color);
        String name = ConsoleScreen.tr("console.team." + team);
        Ui.text(g, font, name, Ui.slabLeftX(x, y, 14, y + 3, 1, 6), y + 3, Ui.INK, false);
        String micro = "hunter".equals(team) ? "HUNTERS" : "RUNNERS";
        if (x + 16 + font.width(name) + Ui.spacedWidth(font, micro, 1) < x + w - 30) {
            Ui.spaced(g, font, micro, x + 15 + font.width(name), y + 3, Ui.alpha(Ui.INK, 0.55F), 1);
        }
        String count = ConsoleScreen.tr("console.match.count", list.size());
        Ui.text(g, font, count, Ui.slabRightX(font, count, x, y, w, 14, y + 3, 1, 6), y + 3, Ui.alpha(Ui.INK, 0.75F), false);
        if (cfg != null) {
            List<String> goal = goalLines(font, team, cfg, w);
            for (int i = 0; i < goal.size(); i++) {
                Ui.text(g, font, goal.get(i), x + 2, y + 18 + i * 10, Ui.MUTED, false);
            }
        }
        // Two text lines (y 3 and 12, 9 px each with descenders) plus a pixel above the bottom border.
        int rowH = 22;
        int top = 30 + (goalRows - 1) * 10;
        int ry0 = y + top;
        int maxRows = Math.max(0, (h - top - 17) / (rowH + 2));
        int slot = "hunter".equals(team) ? 0 : 1;
        long joinAt = c.markT("row:" + team);
        boolean mine = team.equals(ConsoleScreen.role());
        int runnerLives = cfg == null ? 3 : RulesDraft.runnerLives(cfg);
        for (int i = 0; i < list.size(); i++) {
            Member m = list.get(i);
            int ry = ry0 + i * (rowH + 2);
            if (m.you()) {
                youRow[slot] = new int[]{x + w / 2, ry + rowH / 2, w};
            }
            if (i >= maxRows) {
                continue;
            }
            long at = rowsBase + (long) (i * Ui.FRAME_MS);
            if (c.t() < at && !Ui.reduce()) {
                continue;
            }
            boolean you = mine && m.you() && c.t() >= joinAt;
            boolean inv = Ui.first(c.t() - at) || (you && Ui.first(c.t() - joinAt));
            float k = you ? Ui.pop(c.t() - joinAt, new float[]{1.12F, 1.05F, 1.02F, 1.0F}) : 1.0F;
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2.0F, ry + rowH / 2.0F);
            g.pose().scale(k, k);
            g.pose().translate(-w / 2.0F, -rowH / 2.0F);
            Ui.plate(g, 0, 0, w, rowH, inv ? Ui.PAPER : you ? Ui.alpha(color, 0.22F) : Ui.PANEL, 3);
            if (you && !inv) {
                Ui.frame(g, 0, 0, w, rowH, color);
            }
            boolean away = m.out() || m.held();
            Ui.fade = away ? 0.45F : 1.0F;
            Ui.face(g, m.name(), 3, (rowH - 16) / 2, 2);
            Ui.fade = 1.0F;
            String shown = Ui.fit(font, m.name(), w - 23 - (you ? 22 : 6));
            Ui.text(g, font, shown, 23, 3, inv ? Ui.INK : m.out() ? Ui.DIM : m.held() ? Ui.MUTED : Ui.PAPER, !inv && !away);
            if (m.out()) {
                Ui.fill(g, 23, 7, 23 + font.width(shown), 8, Ui.MAG);
            }
            if (you) {
                String tag = ConsoleScreen.tr("console.match.you");
                Ui.plate(g, w - 6 - font.width(tag) - 4, 2, font.width(tag) + 4, 9, color, 1);
                Ui.text(g, font, tag, w - 4 - font.width(tag) - 4, 3, Ui.INK, false);
            }
            if (m.out()) {
                Ui.text(g, font, ConsoleScreen.tr("console.member.out"), 23, 12, Ui.MAG, false);
            } else if (m.held()) {
                heldSeat(g, font, m, w, cfg);
            } else if (m.respawning()) {
                long leftMs = m.respawnSeconds() * 1000L - c.since(ClientGameStatus.receivedAt);
                String s = ConsoleScreen.tr("console.member.respawning", Ui.mmss(Math.max(0, leftMs / 1000)));
                Ui.text(g, font, s, 23, 12, Ui.LIME, false);
                // A lime line that shrinks with the time left to the respawn.
                int total = cfg == null ? 0 : "runner".equals(team) ? cfg.runnerRespawnSeconds : cfg.hunterRespawnSeconds;
                int bx0 = 23 + font.width(s) + 5;
                int bx1 = w - 6;
                if (total > 0 && bx1 - bx0 >= 12) {
                    Ui.fill(g, bx0, 15, bx1, 16, Ui.alpha(Ui.LIME, 0.2F));
                    float left = Math.clamp(leftMs / (total * 1000.0F), 0.0F, 1.0F);
                    Ui.fill(g, bx0, 15, bx0 + Math.round((bx1 - bx0) * left), 16, Ui.LIME);
                }
            } else if (m.hidden()) {
                Ui.text(g, font, ConsoleScreen.tr("console.member.hidden"), 23, 12, Ui.DIM, false);
            } else if ("runner".equals(team) && m.lives() >= 0 && runnerLives > 0) {
                lives(g, 23, 12, m.lives(), runnerLives);
            } else {
                Ui.text(g, font, ConsoleScreen.tr(ConsoleScreen.phase() == GameState.RUNNING ? "console.member.chasing" : "console.member.standby"),
                        23, 12, Ui.MUTED, false);
            }
            g.pose().popMatrix();
        }
        if (list.size() > maxRows) {
            Ui.text(g, font, ConsoleScreen.tr("console.match.more", list.size() - maxRows), x + 2, ry0 + maxRows * (rowH + 2), Ui.DIM, false);
        }
        String label = mine ? ConsoleScreen.tr("console.match.leave") : ConsoleScreen.tr("console.match.join_" + team);
        boolean locked = ConsoleScreen.phase() != GameState.WAITING;
        c.btn(g, "join:" + team, x, y + h - 14, w, 14, label, false, locked, false, mine ? 0 : color, () -> join(team));
    }

    /**
     * Under the clock: a ruler of 60 ticks, every fifth taller, lit up to {@code frac} (the preparation used up, or
     * the seconds of the running minute); and one lime frame under the last digit as each second turns.
     */
    private void ruler(GuiGraphicsExtractor g, Font font, int x, int y, int clockRight, int limit, long clock, float frac) {
        if (clock != rulerSecond) {
            rulerSecond = clock;
            rulerSecondAt = Ui.now();
        }
        String last = String.valueOf(Math.floorMod(clock, 10));
        if (Ui.first(Ui.now() - rulerSecondAt)) {
            Ui.fill(g, clockRight - font.width(last) * 2, y + 26, clockRight - 2, y + 27, c.acc(Ui.LIME));
        }
        int per = limit - x - 6 >= 120 ? 2 : 1;
        int lit = Math.round(Math.clamp(frac, 0.0F, 1.0F) * 60);
        for (int i = 0; i < 60; i++) {
            int tx = x + i * per;
            Ui.fill(g, tx, y + 28, tx + 1, y + 28 + (i % 5 == 0 ? 4 : 2), i < lit ? c.acc(Ui.LIME) : Ui.alpha(Ui.PAPER, 0.16F));
        }
    }

    /**
     * A held seat: "seat held" and the time left to reconnect, and a paper line that shrinks with it over the grace
     * time. The row stays still; only the clock and the line move.
     */
    private void heldSeat(GuiGraphicsExtractor g, Font font, Member m, int w, ModConfig cfg) {
        long leftMs = m.respawnSeconds() * 1000L - c.since(ClientGameStatus.receivedAt);
        String s = ConsoleScreen.tr("console.member.seat_held", Ui.mmss(Math.max(0, leftMs / 1000)));
        Ui.text(g, font, s, 23, 12, Ui.PAPER, false);
        int total = cfg == null ? 0 : cfg.reconnectGraceSeconds;
        int bx0 = 23 + font.width(s) + 5;
        int bx1 = w - 6;
        if (total > 0 && bx1 - bx0 >= 12) {
            Ui.fill(g, bx0, 15, bx1, 16, Ui.alpha(Ui.PAPER, 0.16F));
            float left = Math.clamp(leftMs / (total * 1000.0F), 0.0F, 1.0F);
            Ui.fill(g, bx0, 15, bx0 + Math.round((bx1 - bx0) * left), 16, Ui.PAPER);
        }
    }

    /** Hearts for up to five lives; one heart and "n / max" above that. */
    private void lives(GuiGraphicsExtractor g, int x, int y, int lives, int max) {
        if (max > 5) {
            Icons.heart(g, x, y, Ui.HEART);
            Ui.text(g, c.font(), lives + " / " + max, x + 9, y, Ui.PAPER, false);
            return;
        }
        for (int l = 0; l < max; l++) {
            Icons.heart(g, x + l * 8, y, l < lives ? Ui.HEART : Ui.alpha(Ui.PAPER, 0.18F));
        }
    }

    private void join(String team) {
        String prev = ConsoleScreen.role();
        if (prev.equals(team)) {
            int[] p = youRow["hunter".equals(team) ? 0 : 1];
            c.send(new HunterWildcardPackets.TeamActionPayload(HunterWildcardPackets.TeamAction.LEAVE));
            c.status(ConsoleScreen.tr("console.status.left_team"), Ui.LIME, false);
            Sfx.team(false);
            c.shake("roster:" + team);
            if (p != null) {
                for (int i = 0; i < 10; i++) {
                    c.fxShard(p[0] - 36 + i * 8, p[1] - 2 + (i % 2) * 4, (i - 4.5F) * 0.35F, -1.6F - (i % 3) * 0.5F,
                            i % 3 == 0 ? 3 : 2, ConsoleScreen.teamColor(team), 0);
                }
            }
            return;
        }
        int[] from = !"none".equals(prev) ? youRow["hunter".equals(prev) ? 0 : 1] : bench;
        c.send(new HunterWildcardPackets.TeamActionPayload("hunter".equals(team)
                ? HunterWildcardPackets.TeamAction.JOIN_HUNTER : HunterWildcardPackets.TeamAction.JOIN_RUNNER));
        // One chime, when the token lands (at once without it); the status line stays silent.
        c.status(ConsoleScreen.tr("console.status.joined_" + team), Ui.LIME, false);
        // The own row of the new side is only known once the server's roster arrives; aim at the first row slot.
        int colW = (c.cw() - 30) / 2;
        int tx = "hunter".equals(team) ? c.cx0() + colW / 2 : c.cx0() + colW + 30 + colW / 2;
        int ty = 63 + 30 + (goalRows - 1) * 10 + 10;
        if (from != null && !Ui.reduce()) {
            int color = ConsoleScreen.teamColor(team);
            c.fxToken(from[0], from[1], tx, ty, 18, color, () -> {
                c.fxRing(tx - colW / 2, ty - 10, colW, 20, color, 0);
                Sfx.team(true);
            });
            c.mark("row:" + team, (long) (10 * Ui.FRAME_MS));
        } else {
            Sfx.team(true);
            c.mark("row:" + team);
        }
    }
}
