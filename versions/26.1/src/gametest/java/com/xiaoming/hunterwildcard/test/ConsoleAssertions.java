package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.RulesDraft;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.screen.CompassTargetScreen;
import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/**
 * The 2.0 console's rule editing against a real server: typed time input, drafts that survive closing the screen,
 * applying, merging another operator's change into a pending draft, refused stale applies, presets, the operator-only
 * view, a crowded compass radar on a small window, and the kill feed and wildcard card of the HUD.
 */
final class ConsoleAssertions {
    private static final ConsoleScreen.NumSpec PREPARING = new ConsoleScreen.NumSpec("preparing", true, null, 10, 600);

    private ConsoleAssertions() {
    }

    private static void check(boolean value, String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }

    /** Types {@code text} into the preparing-time field through real key events and presses Enter. */
    private static void typePreparing(ClientGameTestContext c, String text) {
        c.runOnClient(client -> ((ConsoleScreen) client.screen).beginEdit("test:preparing", PREPARING, RulesDraft.d().preparingSeconds,
                v -> RulesDraft.d().preparingSeconds = v));
        c.getInput().typeChars(text);
        c.waitTicks(2);
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitTicks(2);
    }

    private static void apply(ClientGameTestContext c) {
        c.runOnClient(client -> RulesDraft.apply((ConsoleScreen) client.screen));
        c.waitTicks(12);
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) {
        c.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.setScreen(ConsoleScreen.open());
        });
        c.waitTicks(12);
        c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab("rules"));
        c.waitTicks(10);

        // A typed draft survives closing and reopening the console, then applies.
        typePreparing(c, "2:03");
        c.runOnClient(client -> {
            check(RulesDraft.d().preparingSeconds == 123 && RulesDraft.changed("preparing"), "Typed m:ss becomes a draft change");
            client.setScreen(null);
            client.setScreen(ConsoleScreen.open());
        });
        c.waitTicks(10);
        c.runOnClient(client -> check(RulesDraft.d().preparingSeconds == 123, "Draft survives closing and reopening the console"));
        apply(c);
        world.getServer().runOnServer(server -> check(GameManager.getInstance().getConfig().preparingSeconds == 123, "Applied time reaches the server"));
        c.runOnClient(client -> check(ConfigDraft.pendingId == 0 && !ConfigDraft.failed && RulesDraft.changes() == 0,
                "Apply is acknowledged and leaves no pending changes"));

        // Another operator's change arrives while this draft is open: both survive.
        typePreparing(c, "3:00");
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().getConfig().surviveTimeSeconds = 1200;
            HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(6);
        c.runOnClient(client -> check(RulesDraft.d().preparingSeconds == 180 && RulesDraft.d().surviveTimeSeconds == 1200
                && RulesDraft.changes() == 1, "Sync merges the server change under the local edit"));
        apply(c);
        world.getServer().runOnServer(server -> {
            var config = GameManager.getInstance().getConfig();
            check(config.preparingSeconds == 180 && config.surviveTimeSeconds == 1200, "Merged apply keeps both changes");
        });

        // An apply based on an outdated snapshot is refused; after the next sync it goes through.
        typePreparing(c, "1:30");
        world.getServer().runOnServer(server -> GameManager.getInstance().getConfig().surviveTimeSeconds = 900);
        apply(c);
        c.runOnClient(client -> check(ConfigDraft.failed && RulesDraft.d().preparingSeconds == 90, "Stale apply is refused and the draft kept"));
        c.takeScreenshot("console-save-conflict");
        world.getServer().runOnServer(HunterWildcardPackets::syncAll);
        c.waitTicks(6);
        apply(c);
        world.getServer().runOnServer(server -> {
            var config = GameManager.getInstance().getConfig();
            check(config.preparingSeconds == 90 && config.surviveTimeSeconds == 900, "Apply after the sync succeeds without undoing the server change");
        });

        // Out-of-range input keeps the field open with an error; Escape leaves it.
        c.runOnClient(client -> ((ConsoleScreen) client.screen).beginEdit("test:preparing", PREPARING, 90, v -> RulesDraft.d().preparingSeconds = v));
        c.getInput().typeChars("20:00");
        c.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        c.waitTicks(2);
        c.runOnClient(client -> {
            var screen = (ConsoleScreen) client.screen;
            check(screen.editBuffer("test:preparing") != null && screen.editError("test:preparing") != null, "Out-of-range time is refused in place");
        });
        c.takeScreenshot("console-input-error");
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitTicks(2);
        c.runOnClient(client -> check(((ConsoleScreen) client.screen).editBuffer("test:preparing") == null && RulesDraft.d().preparingSeconds == 90,
                "Escape cancels without changing the draft"));

        // Presets change only the simplified rules.
        c.runOnClient(client -> {
            RulesDraft.applyPreset(0);
            var d = RulesDraft.d();
            check("OFF".equals(d.wildcardPace) && RulesDraft.runnerLives(d) == 1 && !d.shopEnabled && "DRAGON".equals(RulesDraft.runnerWin(d))
                    && "INF".equals(RulesDraft.hunterResp(d)) && !RulesDraft.speedrunBoost(d), "Classic preset: one life, dragon, no wildcards or shop");
            check(RulesDraft.presetActive(0) && !RulesDraft.presetActive(2), "Only the applied preset reads as active");
            RulesDraft.applyPreset(2);
            check("SURVIVE".equals(RulesDraft.runnerWin(RulesDraft.d())) && RulesDraft.d().surviveTimeSeconds == 900, "Timed-survival preset");
            RulesDraft.revert();
            check(RulesDraft.changes() == 0, "Revert drops every unapplied change");
        });

        // Save responses: stale ids are ignored, a disk failure keeps the submitted draft.
        c.runOnClient(client -> {
            var snapshot = ConfigDraft.latest;
            long id = ConfigDraft.submit(snapshot);
            check(!ConfigDraft.result(new HunterWildcardPackets.OperationResultPayload(true, "old", id - 1)), "Stale save response ignored");
            check(ConfigDraft.pendingId == id, "Unrelated result cannot finish the pending request");
            check(ConfigDraft.result(new HunterWildcardPackets.OperationResultPayload(false, "hunterwildcard.ui.save.disk_failed", id)), "Disk failure matched");
            check(ConfigDraft.failed && ConfigDraft.value.equals(snapshot), "Disk failure keeps the submitted draft");
            ConfigDraft.discard();
        });

        // Players without operator rights see the rules without being able to edit them.
        c.getInput().resizeWindow(1280, 720);
        c.runOnClient(client -> {
            var old = ClientGameStatus.latest();
            ClientGameStatus.update(new HunterWildcardPackets.SyncConfigPayload(old.gameState(), old.hunterCount(), old.runnerCount(),
                    old.activeWildcard(), old.playerRole(), old.playerInTeam(), old.activeWildcardRunning(), old.phaseRemainingSeconds(),
                    old.activeWildcardRemainingSeconds(), old.nextWildcardSeconds(), false, false, old.config(), old.roundSeconds()));
            check(!ConsoleScreen.op(), "Viewer sync has no operator rights");
        });
        c.waitTicks(4);
        c.takeScreenshot("console-viewer-1280");
        world.getServer().runOnServer(HunterWildcardPackets::syncAll);
        c.waitTicks(4);

        // A crowded radar on a small window.
        c.getInput().resizeWindow(854, 480);
        c.runOnClient(client -> {
            List<HunterWildcardPackets.CompassTargetEntry> entries = new ArrayList<>();
            int rank = 0;
            for (int i = 0; i < 20; i++) {
                boolean here = i % 3 != 0;
                double angle = i * 0.9;
                entries.add(new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Runner_Long_Name_" + i, here ? ++rank : -1, here,
                        false, here ? (int) Math.round(Math.cos(angle) * 100) : 0, here ? (int) Math.round(Math.sin(angle) * 100) : 0,
                        here ? "minecraft:overworld" : "minecraft:the_nether"));
            }
            CompassTargetScreen.open(new HunterWildcardPackets.CompassMenuPayload(entries, true));
        });
        c.waitTicks(30);
        c.takeScreenshot("console-compass-small");
        c.runOnClient(client -> client.setScreen(null));
        c.getInput().resizeWindow(1920, 1080);

        // HUD: kill feed and the current wildcard card.
        c.runOnClient(client -> {
            GameHud.reset();
            CombatFeed.kill("HunterLongName123", "RunnerLongName456", 4, 10, false);
            CombatFeed.notice("Respawn", "Runner returned", "3 lives", "respawn");
            CombatFeed.kill("Environment", "RunnerTwo", 5, 10, true);
        });
        c.waitTicks(8);
        c.takeScreenshot("hud-kill-feed");
        c.runOnClient(client -> {
            CombatFeed.clear();
            CombatFeed.notice("hunterwildcard.hud.feedback.kill.title", "hunterwildcard.hud.feedback.versus\u001FHunterOne\u001FRunnerOne",
                    "hunterwildcard.hud.feedback.runner_out", "kill");
            check(CombatFeed.queuedCount() == 1, "Life-mode kill stays a structured high-priority card");
            WildcardDrawOverlay.setIntro(true, "world_tilt", "hunterwildcard.wildcard.world_tilt.description");
            GameStatusHud.setObjective(true, "Survive 04:35", "runner", "Hunter kills 4 / 10");
            check(WildcardDrawOverlay.isIntroExpanded(), "A new wildcard card starts expanded");
        });
        c.waitTicks(30);
        c.takeScreenshot("hud-wildcard-card");
        DrawOverlayAssertions.layoutSweep(c);
        DrawOverlayAssertions.motionShots(c, world);
        c.runOnClient(client -> {
            WildcardDrawOverlay.setIntro(true, "world_tilt", "hunterwildcard.wildcard.world_tilt.description");
            check(WildcardDrawOverlay.isIntroExpanded(), "The card stays after duplicate intro packets");
            GameHud.reset();
            ConfigDraft.discard();
            RulesDraft.revert();
            client.options.guiScale().set(0);
        });
        world.getServer().runOnServer(server -> {
            var config = GameManager.getInstance().getConfig();
            config.preparingSeconds = 60;
            config.surviveTimeSeconds = 900;
            HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(5);
    }
}
