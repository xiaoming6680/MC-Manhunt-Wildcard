package com.xiaoming.hunterwildcard.test;

import com.google.gson.Gson;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.RulesDraft;
import com.xiaoming.hunterwildcard.config.CardTuning;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.lobby.LobbyParam;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

/**
 * The rules page's "more settings" ({@code HW_TUNING_TEST_ONLY=1} runs only this): wildcard timing, borders and
 * ranges, respawn and round pace, set without touching the config file.
 *
 * <ul>
 * <li>A fresh config and a config file from before these settings keep the former fixed values (the duel lasts 90
 * seconds); out-of-range values are clamped where the server reads them.</li>
 * <li>The lobby's parameter step offers the wildcard duration and the timed-survival border.</li>
 * <li>On the rules page, "more settings" opens a scrolled list; typing a wildcard duration turns the pace to Custom and
 * keeps the interval; the switch and number rows are applied to the server; the timing rows lock while wildcards are
 * off.</li>
 * <li>No text of the rules page (with each goal of each side) or of the list is cut in either language, in a 1920×1080
 * and an 854×480 window.</li>
 * <li>In the round the values hold: the timed-survival border has the radius set, a situation card lasts the duration
 * set, the duel the length set. During the round the border rows are locked and a respawn wait can still be applied.</li>
 * </ul>
 */
public final class RuleTuningClientGameTest implements FabricClientGameTest {
    /** Rows of the list, in the order they are drawn: the first and the last. */
    private static final String FIRST_ROW = "more:wildInterval";
    private static final String LAST_ROW = "more:compassRefresh";

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_TUNING_TEST_ONLY")) {
            return;
        }
        c.runOnClient(client -> {
            defaults();
            clamps();
            lobbyParams();
        });
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runOnServer(server -> {
                ModConfig config = new ModConfig();
                config.preparingSeconds = 1;
                config.randomRespawnEnabled = false;
                RulePresets.setRunnerWin(config, "SURVIVE");
                GameManager.getInstance().applyConfig(config);
                HunterWildcardPackets.syncAll(server);
            });
            c.waitTicks(10);
            editInConsole(c, world);
            textFit(c);
            round(c, world);
            ShopTestKit.setLanguage(c, "en_us");
        }
    }

    // ---------------------------------------------------------------- config

    private static void defaults() {
        ModConfig d = new ModConfig();
        d.validate();
        Map<String, Integer> tuning = CardTuning.values(d);
        check(Integer.valueOf(90).equals(tuning.get("duelFightSeconds")), "A fresh config lets a duel last 90 seconds: " + tuning.get("duelFightSeconds"));
        check(d.wildcardDurationSeconds == 120 && d.wildcardIntervalSeconds == 180 && "STANDARD".equals(d.wildcardPace),
                "The standard pace stays 3:00 between wildcards of 2:00");
        check(d.bountySeconds == 120 && d.deadlineDurationSeconds == 180 && d.backroomsDurationSeconds == 180,
                "Bounty, Deadline and Backrooms keep their own times");
        check(d.encounterMaxSeconds == 90 && d.encounterCalmSeconds == 20 && d.encounterCooldownSeconds == 90, "Encounter times stay");
        check(d.surviveBorderEnabled && d.surviveBorderRadius == 500, "The timed-survival border stays on at 500 blocks");
        check(d.hunterPrepareBoundaryEnabled && d.hunterPrepareBoundaryRadius == 20 && d.hunterPrepareBoundaryWarnDistance == 3,
                "The hunters' preparation fence stays at 20 blocks");
        check(d.targetRadius == 10 && d.randomRespawnEnabled && d.runnerRespawnDistance == 150 && d.hunterRespawnDistance == 64
                && d.hunterRespawnRunnerClearance == 96, "Ranges stay");
        check(d.hunterRespawnSeconds == 10 && d.hunterRespawnPenaltySeconds == 3 && d.runnerRespawnSeconds == 10
                && d.reconnectGraceSeconds == 300 && d.deathDropPartialPercent == 50, "Respawn times stay");
        check(d.stalemateDuelSeconds == 180 && d.stalemateDuelBlocks == 200 && d.lateGameMinutes == 45 && d.compassUpdateSeconds == 3,
                "Round pace stays");
        // A file written before the duel length could be set: the duel keeps its 90 seconds.
        ModConfig old = new Gson().fromJson("{\"configRevision\": 4, \"stalemateDuelSeconds\": 120}", ModConfig.class);
        old.validate();
        check(Integer.valueOf(90).equals(CardTuning.values(old).get("duelFightSeconds")) && old.stalemateDuelSeconds == 120,
                "An older file gets the former duel length and keeps its own values");
    }

    private static void clamps() {
        ModConfig c = new ModConfig();
        c.wildcardPace = "CUSTOM";
        c.wildcardIntervalSeconds = 100_000;
        c.wildcardDurationSeconds = 1;
        c.backroomsDurationSeconds = 1;
        c.targetRadius = 100_000;
        c.hunterPrepareBoundaryRadius = 100_000;
        c.hunterPrepareBoundaryWarnDistance = 1000;
        c.hunterRespawnSeconds = 100_000;
        c.runnerRespawnSeconds = 100_000;
        c.compassUpdateSeconds = 1000;
        CardTuning.apply(c, Map.of("duelFightSeconds", 1));
        c.validate();
        check(c.wildcardIntervalSeconds == 3600 && c.wildcardDurationSeconds == 5, "Wildcard timing is clamped to 0:05–60:00: "
                + c.wildcardIntervalSeconds + " / " + c.wildcardDurationSeconds);
        check(c.backroomsDurationSeconds == 30, "Backrooms lasts at least 0:30: " + c.backroomsDurationSeconds);
        check(c.targetRadius == 500, "The reach radius is at most 500 blocks: " + c.targetRadius);
        check(c.hunterPrepareBoundaryRadius == 500 && c.hunterPrepareBoundaryWarnDistance == 64,
                "The preparation fence is at most 500 blocks, its warning at most 64: " + c.hunterPrepareBoundaryRadius + " / "
                        + c.hunterPrepareBoundaryWarnDistance);
        check(c.hunterRespawnSeconds == 600 && c.runnerRespawnSeconds == 600, "Respawn waits are at most 10:00");
        check(c.compassUpdateSeconds == 60, "The compass refreshes at least once a minute: " + c.compassUpdateSeconds);
        check(Integer.valueOf(30).equals(CardTuning.values(c).get("duelFightSeconds")), "A duel lasts at least 0:30");

        // The compass refresh may change during a round; the borders may not.
        ModConfig live = new ModConfig();
        ModConfig sent = new ModConfig();
        sent.compassUpdateSeconds = 7;
        sent.surviveBorderRadius = 300;
        sent.hunterPrepareBoundaryRadius = 40;
        live.copyLiveFrom(sent);
        check(live.compassUpdateSeconds == 7, "The compass refresh is applied during a round");
        check(live.surviveBorderRadius == 500 && live.hunterPrepareBoundaryRadius == 20, "Borders wait for the next round");
    }

    private static void lobbyParams() {
        LobbyParam duration = LobbyParam.byName("WILD_DURATION");
        LobbyParam border = LobbyParam.byName("SURVIVE_BORDER");
        check(duration != null && border != null, "The lobby offers the wildcard duration and the timed-survival border");
        ModConfig c = new ModConfig();
        check(duration.tierOf(c) == 2 && border.tierOf(c) == 1, "A fresh config sits at 2:00 and 500 blocks");
        duration.apply(c, 0);
        c.validate();
        check("CUSTOM".equals(c.wildcardPace) && c.wildcardIntervalSeconds == 180 && c.wildcardDurationSeconds == 60
                && duration.tierOf(c) == 0, "The lobby's 1:00 keeps the pace's interval");
        ModConfig off = new ModConfig();
        off.wildcardPace = "OFF";
        duration.apply(off, 3);
        off.validate();
        check("OFF".equals(off.wildcardPace), "A wildcard duration does not switch wildcards back on");
        border.apply(c, 3);
        check(c.surviveBorderEnabled && c.surviveBorderRadius == 2000, "The lobby's border tier sets the radius");
    }

    // ---------------------------------------------------------------- console

    private static void editInConsole(ClientGameTestContext c, TestSingleplayerContext world) {
        openMore(c);
        c.takeScreenshot("tuning-more");
        check(c.computeOnClient(client -> screen(client).hitRect(FIRST_ROW) != null), "More settings lists the wildcard interval first");

        type(c, "wildDuration", "0:45");
        c.runOnClient(client -> {
            ModConfig d = RulesDraft.d();
            check("CUSTOM".equals(d.wildcardPace) && d.wildcardIntervalSeconds == 180 && d.wildcardDurationSeconds == 45
                    && RulesDraft.changed("wildPace"), "Typing a duration turns the pace to Custom and keeps 3:00 between wildcards");
        });
        type(c, "duelTime", "1:00");
        toggle(c, "prepFence");
        type(c, "surviveRadius", "300");
        type(c, "hunterWait", "20");
        type(c, "compassRefresh", "5");
        c.takeScreenshot("tuning-more-edited");
        click(c, "apply");
        TestWait.untilServer(c, world, server -> {
            ModConfig s = GameManager.getInstance().getConfig();
            return "CUSTOM".equals(s.wildcardPace) && s.wildcardDurationSeconds == 45 && s.wildcardIntervalSeconds == 180
                    && Integer.valueOf(60).equals(CardTuning.values(s).get("duelFightSeconds"))
                    && !s.hunterPrepareBoundaryEnabled && s.surviveBorderRadius == 300 && s.hunterRespawnSeconds == 20
                    && s.compassUpdateSeconds == 5;
        }, 60, "the settings typed on the console to reach the server");
        c.waitTicks(10);

        // While wildcards are off the timing rows take no input.
        c.runOnClient(client -> RulesDraft.d().wildcardPace = "OFF");
        reveal(c, "more:wildDuration");
        c.runOnClient(client -> check(screen(client).hitRect("num:more:wildDuration") == null, "Wildcard timing is locked while wildcards are off"));
        c.runOnClient(client -> RulesDraft.revert());
        closeConsole(c);
    }

    /** Every language at both window sizes: the whole list scrolled through, nothing cut. */
    private static void textFit(ClientGameTestContext c) {
        List<String> cut = new ArrayList<>();
        for (String language : List.of("zh_cn", "en_us")) {
            ShopTestKit.setLanguage(c, language);
            for (int[] size : new int[][]{{1920, 1080}, {854, 480}}) {
                c.getInput().resizeWindow(size[0], size[1]);
                c.waitTicks(5);
                String where = language + " " + size[0] + "x" + size[1];
                c.runOnClient(client -> {
                    client.setScreen(ConsoleScreen.open());
                    screen(client).showTab("rules");
                });
                c.getInput().setCursorPos(0, 0);
                c.waitTicks(40);
                TextFitAssertions.rulesPage(c, cut, where + " rules");
                c.takeScreenshot("tuning-rules-" + language + "-" + size[0]);
                // Limited hunter respawns put the lives beside the switch: in a narrow column they must stay inside it.
                c.runOnClient(client -> {
                    RulesDraft.setHunterWin("ANY");
                    RulesDraft.setHunterResp("LIM");
                });
                c.waitTicks(10);
                c.takeScreenshot("tuning-rules-limited-" + language + "-" + size[0]);
                c.runOnClient(client -> RulesDraft.revert());
                click(c, "rules:more");
                pointAtList(c);
                c.waitTicks(30);
                c.takeScreenshot("tuning-more-" + language + "-" + size[0]);
                for (int i = 0; i < 40; i++) {
                    cut.addAll(TextFitAssertions.cuts(c, where + " more"));
                    if (c.computeOnClient(client -> fullyShown(screen(client).hitRect(LAST_ROW)))) {
                        break;
                    }
                    c.getInput().scroll(-3);
                }
                check(c.computeOnClient(client -> screen(client).hitRect(LAST_ROW) != null), "Scrolled through, the list ends with the compass refresh: " + where);
                c.takeScreenshot("tuning-more-end-" + language + "-" + size[0]);
                closeConsole(c);
            }
        }
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(5);
        TextFitAssertions.report(cut);
    }

    // ---------------------------------------------------------------- round

    private static void round(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = server.getPlayerList().getPlayers().getFirst();
            runner.setGameMode(GameType.SURVIVAL);
            GameManager manager = GameManager.getInstance();
            manager.join(runner, PlayerRole.RUNNER);
            TestBots.add(server, "Rival", PlayerRole.HUNTER, runner.position().add(40, 0, 0));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 200, "the round to run");
        world.getServer().runOnServer(server -> {
            double size = server.overworld().getWorldBorder().getSize();
            check(Math.abs(size - 600.0) < 0.01, "The timed-survival border has the radius set on the console: size " + size);
            GameManager manager = GameManager.getInstance();
            int duel = manager.getWildcardManager().registeredRule(WildcardIds.DUEL).getDurationTicks(manager.getConfig(), new Random(1));
            check(duel == 100 + 60 * 20 + 40 + 20, "The duel lasts the length set: " + duel + " ticks");
            check(manager.getWildcardManager().startRuleByName(context(server), WildcardIds.EXPOSURE), "Exposure starts");
            manager.getWildcardManager().skipDrawDelay();
        });
        c.waitTicks(5);
        world.getServer().runOnServer(server -> {
            int left = GameManager.getInstance().getWildcardManager().getActiveRemainingTicks();
            check(left <= 45 * 20 && left > 45 * 20 - 100, "A situation card lasts the duration set: " + left + " ticks left");
        });

        // During the round: the border rows are locked, a respawn wait is still applied.
        openMore(c);
        reveal(c, "more:surviveRadius");
        c.runOnClient(client -> check(screen(client).hitRect("num:more:surviveRadius") == null, "The border radius is locked during the round"));
        type(c, "hunterWait", "30");
        click(c, "apply");
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getConfig().hunterRespawnSeconds == 30, 60,
                "a respawn wait applied during the round");
        c.takeScreenshot("tuning-more-in-round");
        closeConsole(c);
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().stop(server.createCommandSourceStack());
            HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(10);
    }

    private static GameContext context(MinecraftServer server) {
        GameManager manager = GameManager.getInstance();
        return new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(1));
    }

    // ---------------------------------------------------------------- input helpers

    private static void openMore(ClientGameTestContext c) {
        c.runOnClient(client -> {
            client.setScreen(ConsoleScreen.open());
            screen(client).showTab("rules");
        });
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(40);
        click(c, "rules:more");
        pointAtList(c);
        c.waitTicks(20);
    }

    private static void closeConsole(ClientGameTestContext c) {
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(5);
    }

    /** Rests the mouse in the middle of the window, over the list, so the wheel scrolls it. */
    private static void pointAtList(ClientGameTestContext c) {
        double[] middle = c.computeOnClient(client -> new double[]{client.getWindow().getWidth() / 2.0, client.getWindow().getHeight() / 2.0});
        c.getInput().setCursorPos(middle[0], middle[1]);
    }

    /** Scrolls the list from the top until the row {@code id} is fully in view. */
    private static void reveal(ClientGameTestContext c, String id) {
        pointAtList(c);
        c.getInput().scroll(60);
        c.waitTicks(2);
        for (int i = 0; i < 60; i++) {
            if (c.computeOnClient(client -> fullyShown(screen(client).hitRect(id)))) {
                return;
            }
            c.getInput().scroll(-1);
            c.waitTicks(1);
        }
        throw new AssertionError("Scrolling the list shows " + id);
    }

    private static boolean fullyShown(int[] rect) {
        return rect != null && rect[3] - rect[1] >= 12;
    }

    /** Types {@code text} into the number of row {@code key} and presses Enter. */
    private static void type(ClientGameTestContext c, String key, String text) {
        reveal(c, "more:" + key);
        click(c, "num:more:" + key);
        c.getInput().typeChars(text);
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitTicks(2);
    }

    private static void toggle(ClientGameTestContext c, String key) {
        reveal(c, "more:" + key);
        click(c, "switch:more:" + key);
    }

    /** Moves the mouse onto the hit box {@code id} of the open console and clicks it. */
    private static void click(ClientGameTestContext c, String id) {
        double[] at = c.computeOnClient(client -> {
            int[] r = screen(client).hitRect(id);
            if (r == null) {
                throw new AssertionError("The console shows " + id);
            }
            double k = client.getWindow().getGuiScale();
            return new double[]{(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(2);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
    }

    private static ConsoleScreen screen(net.minecraft.client.Minecraft client) {
        if (!(client.screen instanceof ConsoleScreen screen)) {
            throw new AssertionError("The console is open");
        }
        return screen;
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
