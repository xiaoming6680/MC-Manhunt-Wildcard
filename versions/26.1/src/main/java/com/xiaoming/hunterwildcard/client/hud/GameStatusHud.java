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
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

/**
 * The status card at the left middle of the HUD, with a strip in the player's team colour.
 *
 * <ul>
 * <li>Lobby ("大厅 LOBBY"): state, team sizes, own team, cards in the deck. Shown automatically while a round is being
 * set up, hidden while an operator tests a wildcard in the lobby.</li>
 * <li>Running ("本局目标 OBJECTIVE"): the runners' goal and progress (survival time, items, distance to the target
 * point, or the dragon), the hunters' progress as reported by the server, and the player's own lives (hearts) or
 * kills. A thin blue bar under the runners' row fills toward the survival time. Toggled with the status-card
 * preference and its key.</li>
 * </ul>
 *
 * <p>Motion: none; the card appears and disappears in one frame, as in the prototype.</p>
 */
public final class GameStatusHud {
    private static final int MIN_W = 108;
    private static final int MAX_W = 150;
    private static final int ROW = 11;
    private static boolean objectiveVisible;
    private static String objectiveText = "";
    private static String hunterText = "";

    /** One row; {@code hearts} is -1 for a text row, otherwise the hearts filled out of {@code maxHearts}. */
    private record Row(String label, String value, int color, int hearts, int maxHearts) {
        Row(String label, String value, int color) {
            this(label, value, color, -1, 0);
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

    static void reset() {
        setObjective(false, "", "", "");
    }

    static void render(HudFrame f) {
        if (!shouldRender()) {
            return;
        }
        boolean lobby = f.state == GameState.WAITING;
        List<Row> rows = lobby ? lobbyRows(f) : objectiveRows(f);
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int w = width(font, rows);
        int h = 15 + rows.size() * ROW + 3;
        int x = HudLayout.inset();
        int y = Math.round(f.gh / 2.0F - h / 2.0F) - 8;
        // Below the wildcard card, and below the rail and chips when they reach this far left (short screens).
        y = Math.max(y, f.leftBottom > 0 ? f.leftBottom + 4 : 0);
        if (f.topBottom > 0 && x + w > f.topLeft) {
            y = Math.max(y, f.topBottom + 4);
        }
        f.box("status", x, y, w, h);
        Ui.plate(g, x, y, w, h, HudLayout.panel(0.0F), 3);
        Ui.fill(g, x, y + 3, x + 2, y + h - 3, HudLayout.teamColor(f.team));
        String title = HudLayout.tr(lobby ? "hud2.lobby.title" : "hud2.objective.title");
        String micro = HudLayout.tr(lobby ? "hud2.micro.lobby" : "hud2.micro.objective");
        Ui.text(g, font, title, x + 7, y + 4, Ui.MUTED, false);
        int microX = x + w - 6 - Ui.spacedWidth(font, micro, 1);
        if (microX >= x + 7 + font.width(title) + 6) {
            Ui.spaced(g, font, micro, microX, y + 4, Ui.DIM, 1);
        }
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = y + 15 + i * ROW;
            Ui.text(g, font, r.label(), x + 7, ry, r.color() == Ui.PAPER ? Ui.MUTED : r.color(), false);
            if (r.hearts() >= 0) {
                hearts(g, font, r, x, w, ry);
            } else {
                String v = Ui.fit(font, r.value(), w - 14 - font.width(r.label()) - 6);
                Ui.text(g, font, v, x + w - 6 - font.width(v), ry, Ui.PAPER, false);
            }
        }
        if (!lobby && surviveGoal(f.sync.config())) {
            long total = f.sync.config().surviveTimeSeconds() * 1000L;
            long left = GameHud.SURVIVE_END.left(f.now);
            float done = total <= 0 || left < 0 ? 0.0F : Math.clamp(1.0F - left / (float) total, 0.0F, 1.0F);
            Ui.fill(g, x + 7, y + 24, x + w - 6, y + 25, Ui.alpha(Ui.PAPER, 0.12F));
            Ui.fill(g, x + 7, y + 24, x + 7 + Math.round((w - 13) * done), y + 25, Ui.RUN);
        }
    }

    /** As wide as the widest row needs, within the prototype's width and a little more for long server texts. */
    private static int width(Font font, List<Row> rows) {
        int need = MIN_W;
        for (Row r : rows) {
            int value = r.hearts() >= 0 ? (r.maxHearts() > 5 ? font.width(r.hearts() + " / " + r.maxHearts()) + 9 : r.maxHearts() * 8)
                    : font.width(r.value());
            need = Math.max(need, 7 + font.width(r.label()) + 6 + value + 6);
        }
        return Math.min(MAX_W, need);
    }

    private static void hearts(GuiGraphicsExtractor g, Font font, Row r, int x, int w, int ry) {
        int max = r.maxHearts();
        int cur = r.hearts();
        if (max > 5) {
            String s = cur + " / " + max;
            int sx = x + w - 6 - font.width(s);
            Ui.text(g, font, s, sx, ry, Ui.PAPER, false);
            Icons.heart(g, sx - 9, ry + 1, Ui.HEART);
            return;
        }
        for (int l = 0; l < max; l++) {
            Icons.heart(g, x + w - 7 - (max - l) * 8, ry + 1, l < cur ? Ui.HEART : Ui.alpha(Ui.PAPER, 0.2F));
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
        return rows;
    }

    private static boolean surviveGoal(ConfigSnapshot config) {
        return RunnerVictoryType.fromConfig(config.runnerVictoryType(), RunnerVictoryType.DRAGON) == RunnerVictoryType.SURVIVE_TIME;
    }

    /** Survival time and the distance to the target point are counted here; other goals use the server's text. */
    private static String runnerGoal(HudFrame f) {
        ConfigSnapshot c = f.sync.config();
        RunnerVictoryType type = RunnerVictoryType.fromConfig(c.runnerVictoryType(), RunnerVictoryType.DRAGON);
        if (type == RunnerVictoryType.SURVIVE_TIME && GameHud.SURVIVE_END.known()) {
            return HudLayout.tr("hud2.objective.survive", HudLayout.clock(GameHud.SURVIVE_END.left(f.now)));
        }
        if (type == RunnerVictoryType.REACH_LOCATION && f.dimension.identifier().toString().equals(c.targetDimension())) {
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
