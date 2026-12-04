package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.HunterVictoryType;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.ConfigSnapshot;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.MemberEntry;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.respawn.RespawnMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

/**
 * The status card at the left middle of the HUD, drawn as a reference sheet: a folder tab with the title and micro
 * label on top, a rule in the player's team colour under it, team names on slabs of their colours, faint stripes on
 * every other row and team-coloured corner brackets at the bottom.
 *
 * <ul>
 * <li>Lobby ("大厅 LOBBY"): state, team sizes, own team, cards in the deck. Shown automatically while a round is being
 * set up, hidden while an operator tests a wildcard in the lobby.</li>
 * <li>Running ("本局目标 OBJECTIVE"): the runners' goal and progress (survival time, items, distance to the target
 * point, or the dragon), the hunters' progress as reported by the server, and the player's own lives (hearts) or
 * kills. A thin blue bar under the runners' row fills toward the survival time. A teammate who lost the connection
 * adds a row with the time left on their held seat. Toggled with the status-card preference and its key.</li>
 * </ul>
 *
 * <p>Motion: the tab appears first, paper for one frame, and the sheet unrolls under it in three one-frame steps;
 * hiding rolls it back up into the tab. A value that changes (team sizes, kills) is inverted for one frame and lime
 * for a few more; a heart just lost is paper for one frame, then magenta before it empties.</p>
 */
public final class GameStatusHud {
    private static final int MIN_W = 108;
    private static final int MAX_W = 172;
    private static final int ROW = 11;
    private static final int TAB_H = 11;
    private static final long FRAME = Math.round(Ui.FRAME_MS);
    private static boolean objectiveVisible;
    private static boolean shown;
    private static long shownAt = -100_000L;
    private static long hiddenAt = -100_000L;
    private static List<Row> lastRows;
    private static boolean lastLobby;
    private static final Map<String, String> lastValues = new HashMap<>();
    private static final Map<String, Long> changedAt = new HashMap<>();
    private static int heartsBefore = -1;
    private static String objectiveText = "";
    private static String hunterText = "";

    /**
     * One row; {@code hearts} is -1 for a text row, otherwise the hearts filled out of {@code maxHearts}. A
     * {@code ticking} row is a clock: its value changes every second and is not marked as a change.
     */
    private record Row(String label, String value, int color, int hearts, int maxHearts, boolean ticking) {
        Row(String label, String value, int color) {
            this(label, value, color, -1, 0, false);
        }

        Row(String label, String value, int color, int hearts, int maxHearts) {
            this(label, value, color, hearts, maxHearts, false);
        }
    }

    private GameStatusHud() {
    }

    /** Lobby: while a round is being set up and no wildcard test runs. In a running round: the status-card preference. */
    public static boolean shouldRender() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        if (sync == null) {
            return false;
        }
        if (sync.gameState() == GameState.WAITING) {
            return (sync.playerInTeam() || sync.hunterCount() + sync.runnerCount() > 0) && !sync.activeWildcardRunning();
        }
        return sync.gameState() == GameState.RUNNING && ClientGameStatus.isStatusHudToggled();
    }

    /** Objective packet: the runners' objective text and the hunters' progress, both translation specs. */
    public static void setObjective(boolean visible, String text, String style, String hunterProgress) {
        objectiveVisible = visible;
        objectiveText = text == null ? "" : text;
        hunterText = hunterProgress == null ? "" : hunterProgress;
    }

    /** The runners' row of the panel as last drawn, for the tests; null when there is none. */
    public static String runnerRow() {
        return row(HudLayout.teamName("runner"));
    }

    /** The value of the row with this label as last drawn, for the tests; null when there is none. */
    public static String row(String label) {
        if (lastRows == null) {
            return null;
        }
        for (Row r : lastRows) {
            if (r.label().equals(label)) {
                return r.value();
            }
        }
        return null;
    }

    static void reset() {
        setObjective(false, "", "", "");
        shown = false;
        lastRows = null;
        lastValues.clear();
        changedAt.clear();
        heartsBefore = -1;
    }

    static void render(HudFrame f) {
        boolean show = shouldRender();
        if (show != shown) {
            shown = show;
            if (show) {
                shownAt = f.now;
            } else {
                hiddenAt = f.now;
            }
        }
        float open;
        List<Row> rows;
        boolean lobby;
        if (show) {
            lobby = f.state == GameState.WAITING;
            rows = lobby ? lobbyRows(f) : objectiveRows(f);
            open = Ui.steps(f.now - shownAt - 2 * FRAME, 1, 0.0F, 0.3F, 0.6F, 1.0F);
            lastRows = rows;
            lastLobby = lobby;
        } else {
            // Leaving: the last rows roll up into the tab, then the tab goes.
            long ht = f.now - hiddenAt;
            if (lastRows == null || Ui.reduce() || ht >= 4 * FRAME) {
                lastRows = null;
                return;
            }
            rows = lastRows;
            lobby = lastLobby;
            open = Ui.steps(ht, 1, 0.6F, 0.25F, 0.0F);
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int w = width(font, rows);
        int bodyH = 4 + rows.size() * ROW + 2;
        int h = TAB_H + bodyH;
        int x = HudLayout.inset();
        int y = Math.round(f.gh / 2.0F - h / 2.0F) - 8;
        // Below the wildcard card, and below the rail and chips when they reach this far left (short screens).
        y = Math.max(y, f.leftBottom > 0 ? f.leftBottom + 4 : 0);
        if (f.topBottom > 0 && x + w > f.topLeft) {
            y = Math.max(y, f.topBottom + 4);
        }
        f.box("status", x, y, w, h);
        int team = HudLayout.teamColor(f.team);
        tab(g, font, x, y, w, lobby, show && Ui.first(f.now - shownAt));
        int shownBody = Math.round(bodyH * open);
        if (shownBody <= 0) {
            return;
        }
        int by = y + TAB_H;
        Ui.fill(g, x, by, x + w, by + shownBody, HudLayout.panel(0.0F));
        Ui.fill(g, x, by, x + w, by + 1, team);
        if (shownBody < bodyH) {
            Ui.fill(g, x, by + shownBody - 1, x + w, by + shownBody, Ui.alpha(Ui.PAPER, 0.5F));
            return;
        }
        // Corner brackets at the bottom, in the team colour.
        int bottom = by + bodyH;
        Ui.fill(g, x, bottom - 4, x + 1, bottom, team);
        Ui.fill(g, x, bottom - 1, x + 4, bottom, team);
        Ui.fill(g, x + w - 1, bottom - 4, x + w, bottom, team);
        Ui.fill(g, x + w - 4, bottom - 1, x + w, bottom, team);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = by + 4 + i * ROW;
            if (i % 2 == 1) {
                Ui.fill(g, x + 1, ry - 2, x + w - 1, ry - 2 + ROW, Ui.alpha(Ui.PAPER, 0.04F));
            }
            int valueX = label(g, font, r, x, ry);
            long changed = show && !r.ticking() ? changed(r, f.now) : -100_000L;
            if (r.hearts() >= 0) {
                hearts(g, font, r, x, w, ry, changed);
            } else {
                String v = Ui.fit(font, r.value(), x + w - 6 - valueX - 6);
                int vx = x + w - 6 - font.width(v);
                boolean inv = Ui.first(changed);
                if (inv) {
                    Ui.fill(g, vx - 2, ry - 1, x + w - 4, ry + 9, Ui.PAPER);
                }
                Ui.text(g, font, v, vx, ry, inv ? Ui.INK : changed >= 0 && changed < 8 * FRAME ? Ui.LIME : Ui.PAPER, false);
            }
        }
        if (!lobby && surviveGoal(f.sync.config())) {
            long total = f.sync.config().surviveTimeSeconds() * 1000L;
            long left = GameHud.SURVIVE_END.left(f.now);
            float done = total <= 0 || left < 0 ? 0.0F : Math.clamp(1.0F - left / (float) total, 0.0F, 1.0F);
            int sy = by + 4 + 9;
            Ui.fill(g, x + 6, sy, x + w - 6, sy + 1, Ui.alpha(Ui.PAPER, 0.12F));
            Ui.fill(g, x + 6, sy, x + 6 + Math.round((w - 12) * done), sy + 1, Ui.RUN);
        }
    }

    /** The folder tab on top: the title and, where it fits, the micro label. Paper for its first frame. */
    private static void tab(GuiGraphicsExtractor g, Font font, int x, int y, int w, boolean lobby, boolean inv) {
        String title = HudLayout.tr(lobby ? "hud2.lobby.title" : "hud2.objective.title");
        String micro = HudLayout.tr(lobby ? "hud2.micro.lobby" : "hud2.micro.objective");
        int tw = 5 + font.width(title) + 6;
        boolean withMicro = tw + Ui.spacedWidth(font, micro, 1) + 6 <= w;
        if (withMicro) {
            tw += Ui.spacedWidth(font, micro, 1) + 6;
        }
        tw = Math.min(tw, w);
        Ui.plate(g, x, y, tw, TAB_H, inv ? Ui.PAPER : HudLayout.panel(0.15F), 3);
        Ui.text(g, font, Ui.fit(font, title, tw - 8), x + 5, y + 2, inv ? Ui.INK : Ui.PAPER, false);
        if (withMicro) {
            Ui.spaced(g, font, micro, x + 5 + font.width(title) + 6, y + 2, inv ? Ui.INK : Ui.DIM, 1);
        }
    }

    /** The row's label: a team on a slab of its colour, anything else in muted text. Returns where the label ends. */
    private static int label(GuiGraphicsExtractor g, Font font, Row r, int x, int ry) {
        int lw = font.width(r.label());
        if (r.color() == Ui.HUNT || r.color() == Ui.RUN) {
            Ui.slab(g, x + 4, ry - 1, lw + 6, 10, r.color());
            Ui.text(g, font, r.label(), Ui.slabCenterX(font, r.label(), x + 4, ry - 1, lw + 6, 10, ry, 1), ry, Ui.INK, false);
            return x + 4 + lw + 6 + 4;
        }
        Ui.text(g, font, r.label(), x + 6, ry, r.color() == Ui.PAPER ? Ui.MUTED : r.color(), false);
        return x + 6 + lw;
    }

    /** Milliseconds since the row's value last changed (lives, kills, team sizes), or a large negative number. */
    private static long changed(Row r, long now) {
        String value = r.hearts() >= 0 ? Integer.toString(r.hearts()) : r.value();
        String before = lastValues.put(r.label(), value);
        if (before != null && !before.equals(value)) {
            changedAt.put(r.label(), now);
            if (r.hearts() >= 0) {
                heartsBefore = parse(before);
            }
        }
        Long at = changedAt.get(r.label());
        return at == null ? -100_000L : now - at;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            // Only numbers are stored for heart rows; anything else means no lost heart to mark.
            return -1;
        }
    }

    /** As wide as the widest row needs, within the prototype's width and a little more for long server texts. */
    private static int width(Font font, List<Row> rows) {
        int need = MIN_W;
        for (Row r : rows) {
            int value = r.hearts() >= 0 ? (r.maxHearts() > 5 ? font.width(r.hearts() + " / " + r.maxHearts()) + 9 : r.maxHearts() * 8)
                    : font.width(r.value());
            int chip = r.color() == Ui.HUNT || r.color() == Ui.RUN ? 8 : 0;
            need = Math.max(need, 6 + font.width(r.label()) + chip + 6 + value + 6);
        }
        return Math.min(MAX_W, need);
    }

    /** Hearts for the lives; a heart just lost is paper for one frame, then magenta for a few more. */
    private static void hearts(GuiGraphicsExtractor g, Font font, Row r, int x, int w, int ry, long changed) {
        int max = r.maxHearts();
        int cur = r.hearts();
        if (max > 5) {
            String s = cur + " / " + max;
            int sx = x + w - 6 - font.width(s);
            Ui.text(g, font, s, sx, ry, changed >= 0 && changed < 8 * FRAME ? Ui.LIME : Ui.PAPER, false);
            Icons.heart(g, sx - 9, ry + 1, Ui.HEART);
            return;
        }
        boolean lost = changed >= 0 && changed < 10 * FRAME && heartsBefore > cur;
        for (int l = 0; l < max; l++) {
            int color = l < cur ? Ui.HEART : Ui.alpha(Ui.PAPER, 0.2F);
            if (lost && l >= cur && l < heartsBefore) {
                color = Ui.first(changed) ? Ui.PAPER : Ui.MAG;
            }
            Icons.heart(g, x + w - 7 - (max - l) * 8, ry + 1, color);
        }
    }

    private static List<Row> lobbyRows(HudFrame f) {
        SyncConfigPayload s = f.sync;
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(HudLayout.tr("hud2.lobby.state"), HudLayout.tr("console.phase.waiting"), Ui.PAPER));
        rows.add(new Row(HudLayout.tr("hud2.lobby.teams"), HudLayout.tr("hud2.lobby.teams_value", s.hunterCount(), s.runnerCount()), Ui.PAPER));
        rows.add(new Row(HudLayout.tr("hud2.lobby.my_team"), HudLayout.teamName(f.team), HudLayout.teamColor(f.team)));
        rows.add(new Row(HudLayout.tr("hud2.lobby.wildcards"),
                HudLayout.tr("hud2.lobby.wildcards_value", ClientGameStatus.enabledWildcardCount(s.config())), Ui.PAPER));
        return rows;
    }

    private static List<Row> objectiveRows(HudFrame f) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(HudLayout.teamName("runner"), runnerGoal(f), Ui.RUN));
        rows.add(new Row(HudLayout.teamName("hunter"), hunterGoal(f.sync.config()), Ui.HUNT));
        if ("runner".equals(f.team)) {
            rows.add(livesRow(f.sync.config()));
        } else if ("hunter".equals(f.team)) {
            rows.add(new Row(HudLayout.tr("hud2.objective.my_kills"), Integer.toString(ownKills()), Ui.PAPER));
        }
        heldSeatRows(f, rows);
        return rows;
    }

    /** One row per teammate whose seat is held: the name and the time left to reconnect, counting down between syncs. */
    private static void heldSeatRows(HudFrame f, List<Row> rows) {
        RoundDetailsPayload d = ClientGameStatus.details;
        if (d == null || "none".equals(f.team)) {
            return;
        }
        long since = net.minecraft.util.Util.getMillis() - ClientGameStatus.receivedAt;
        for (MemberEntry e : d.members()) {
            if (e.state().endsWith("ui.member.seat_held") && f.team.equals(HudLayout.team(e.role()))) {
                long left = Math.max(0, e.respawnSeconds() * 1000L - since) / 1000;
                rows.add(new Row(HudLayout.tr("hud2.objective.seat_held"), HudLayout.tr("hud2.objective.seat_held_value",
                        HudLayout.spec(e.name()), Ui.mmss(left)), Ui.MUTED, -1, 0, true));
            }
        }
    }

    private static boolean surviveGoal(ConfigSnapshot config) {
        return RunnerVictoryType.fromConfig(config.runnerVictoryType(), RunnerVictoryType.DRAGON) == RunnerVictoryType.SURVIVE_TIME;
    }

    /**
     * Survival time is counted here, and so is a runner's own distance to the target point; everyone else sees the
     * nearest runner's distance as the server counts it. Other goals use the server's text.
     */
    private static String runnerGoal(HudFrame f) {
        ConfigSnapshot c = f.sync.config();
        RunnerVictoryType type = RunnerVictoryType.fromConfig(c.runnerVictoryType(), RunnerVictoryType.DRAGON);
        if (type == RunnerVictoryType.SURVIVE_TIME && GameHud.SURVIVE_END.known()) {
            return HudLayout.tr("hud2.objective.survive", HudLayout.clock(GameHud.SURVIVE_END.left(f.now)));
        }
        if (type == RunnerVictoryType.REACH_LOCATION && "runner".equals(f.team)
                && f.dimension.identifier().toString().equals(c.targetDimension())) {
            double dx = c.targetX() + 0.5 - f.eye.x;
            double dz = c.targetZ() + 0.5 - f.eye.z;
            return HudLayout.tr("hud2.objective.reach", Math.round(Math.sqrt(dx * dx + dz * dz)));
        }
        if (objectiveVisible && !objectiveText.isBlank()) {
            return HudLayout.spec(objectiveText);
        }
        return I18n.get(type.getTranslationKey());
    }

    private static String hunterGoal(ConfigSnapshot c) {
        if (!hunterText.isBlank()) {
            return HudLayout.spec(hunterText);
        }
        RoundDetailsPayload details = ClientGameStatus.details;
        if (details != null && !details.hunterObjective().isBlank()) {
            return HudLayout.spec(details.hunterObjective());
        }
        return I18n.get(HunterVictoryType.fromConfig(c.hunterVictoryType(), HunterVictoryType.RUNNERS_OUT).getTranslationKey());
    }

    /** Own lives as hearts (as a count above five), or "unlimited". */
    private static Row livesRow(ConfigSnapshot c) {
        String label = HudLayout.tr("hud2.objective.my_lives");
        RoundDetailsPayload d = ClientGameStatus.details;
        boolean out = d != null && d.ownState().endsWith("ui.member.out");
        return switch (RespawnMode.fromConfig(c.runnerRespawnMode(), RespawnMode.LIMITED_LIVES)) {
            case INFINITE -> new Row(label, HudLayout.tr("common.infinite"), Ui.PAPER);
            case NO_RESPAWN -> new Row(label, "", Ui.PAPER, out ? 0 : 1, 1);
            case LIMITED_LIVES -> {
                int max = Math.max(1, c.runnerLives());
                int cur = d == null || d.ownLives() < 0 ? max : Math.min(max, d.ownLives());
                yield new Row(label, "", Ui.PAPER, out ? 0 : cur, max);
            }
        };
    }

    private static int ownKills() {
        RoundDetailsPayload d = ClientGameStatus.details;
        var player = Minecraft.getInstance().player;
        if (d == null || player == null) {
            return 0;
        }
        String self = player.getName().getString();
        for (MemberEntry e : d.members()) {
            if (HudLayout.spec(e.name()).equals(self)) {
                return e.kills();
            }
        }
        return 0;
    }
}
