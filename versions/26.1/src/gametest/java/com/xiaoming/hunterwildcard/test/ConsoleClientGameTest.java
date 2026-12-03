package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.screen.CompassTargetScreen;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.lwjgl.glfw.GLFW;

/**
 * Screenshots of the 2.0 console: every page after its entrance has settled, plus one frame mid-entrance, so the
 * pages can be compared with the approved prototype.
 */
public final class ConsoleClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY",
                "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_VISUAL_TEST_ONLY", "HW_DUEL_TEST_ONLY", "HW_RULES_TEST_ONLY", "HW_CARDS_TEST_ONLY")) {
            if ("1".equals(System.getenv(only))) {
                return;
            }
        }
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            // The console is written for Chinese first; screenshot it in Chinese, then switch back for the other suites.
            setLanguage(c, "zh_cn");
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runOnServer(server -> GameManager.getInstance().join(server.getPlayerList().getPlayers().getFirst(), PlayerRole.HUNTER));
            c.waitTicks(20);
            c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
            c.waitTicks(3);
            c.takeScreenshot("console-match-entering");
            c.waitTicks(40);
            c.takeScreenshot("console-match");
            for (String page : List.of("rules", "wild", "display")) {
                c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
                c.waitTicks(40);
                c.takeScreenshot("console-" + page);
            }
            c.runOnClient(client -> client.setScreen(null));
            c.waitTicks(5);
            otherScreens(c);
            world.getServer().runOnServer(server -> GameManager.getInstance().leave(server.getPlayerList().getPlayers().getFirst()));
            c.waitTicks(5);
            setLanguage(c, "en_us");
        }
    }

    /** Shop, tracking radar and the result page (with a made-up finished round). */
    private static void otherScreens(ClientGameTestContext c) {
        c.runOnClient(client -> client.setScreen(new ShopScreen()));
        c.waitTicks(40);
        c.takeScreenshot("shop");
        c.runOnClient(client -> {
            List<HunterWildcardPackets.CompassTargetEntry> entries = List.of(
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Alex", 412, true, true, 240, -330, "minecraft:overworld"),
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Jeb_", 180, true, false, -150, 90, "minecraft:overworld"),
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Notch", -1, false, false, 0, 0, "minecraft:the_nether"));
            CompassTargetScreen.open(new HunterWildcardPackets.CompassMenuPayload(entries, false));
        });
        c.waitTicks(40);
        c.takeScreenshot("target");
        c.runOnClient(client -> client.setScreen(null));
        var saved = new java.util.concurrent.atomic.AtomicReference<HunterWildcardPackets.RoundDetailsPayload>();
        // Opening the console asks the server for a fresh sync; let it arrive before putting the made-up round in.
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(10);
        c.runOnClient(client -> {
            saved.set(ClientGameStatus.details);
            String hunter = "hunterwildcard.role.hunter";
            String runner = "hunterwildcard.role.runner";
            String out = "hunterwildcard.ui.member.out";
            String alive = "hunterwildcard.ui.member.alive";
            List<HunterWildcardPackets.MemberEntry> members = List.of(
                    new HunterWildcardPackets.MemberEntry("Player0", hunter, alive, -1, 0, 3, 2, 41),
                    new HunterWildcardPackets.MemberEntry("Herobrine_x", hunter, alive, -1, 0, 1, 4, 18),
                    new HunterWildcardPackets.MemberEntry("Alex", runner, alive, 2, 0, 1, 1, 33),
                    new HunterWildcardPackets.MemberEntry("Notch", runner, out, 0, 0, 0, 3, 12));
            List<HunterWildcardPackets.RoundEvent> events = List.of(
                    new HunterWildcardPackets.RoundEvent(180, "wildcard", "", "hunterwildcard.console.event.wildcard\u001Fhunterwildcard.wildcard.flash.name"),
                    new HunterWildcardPackets.RoundEvent(305, "kill", "hunter", "hunterwildcard.console.event.kill\u001FPlayer0\u001FNotch"),
                    new HunterWildcardPackets.RoundEvent(420, "wildcard", "", "hunterwildcard.console.event.wildcard\u001Fhunterwildcard.wildcard.supply_drop.name"),
                    new HunterWildcardPackets.RoundEvent(610, "kill", "runner", "hunterwildcard.console.event.kill\u001FAlex\u001FHerobrine_x"),
                    new HunterWildcardPackets.RoundEvent(720, "out", "runner", "hunterwildcard.console.event.out\u001FNotch"),
                    new HunterWildcardPackets.RoundEvent(900, "end", "runner", "hunterwildcard.msg.win.runner.survive_time\u001F900"));
            ClientGameStatus.details = new HunterWildcardPackets.RoundDetailsPayload(members, "hunterwildcard.team.runners",
                    "hunterwildcard.msg.win.runner.survive_time\u001F900", members, "", "", alive, -1, events);
            if (client.screen instanceof ConsoleScreen console) {
                console.showTab("result");
            }
        });
        c.waitTicks(60);
        c.takeScreenshot("console-result");
        c.runOnClient(client -> {
            client.setScreen(null);
            ClientGameStatus.details = saved.get();
        });
        c.waitTicks(5);
    }

    private static void setLanguage(ClientGameTestContext c, String code) {
        c.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        c.waitFor(client -> client.getOverlay() == null, 1200);
        c.waitTicks(5);
    }
}
