package com.xiaoming.hunterwildcard.test;

import com.mojang.blaze3d.platform.NativeImage;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.screen.CompassTargetScreen;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.packs.resources.Resource;
import org.lwjgl.glfw.GLFW;

/**
 * Screenshots of the 2.0 console: every page after its entrance has settled, plus one frame mid-entrance, so the
 * pages can be compared with the approved prototype.
 */
public final class ConsoleClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_SHOP_TEST_ONLY", "HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY",
                "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_VISUAL_TEST_ONLY", "HW_DUEL_TEST_ONLY", "HW_RULES_TEST_ONLY", "HW_CARDS_TEST_ONLY", "HW_DEBUG_TEST_ONLY", "HW_INTRO_TEST_ONLY", "HW_TRACK_TEST_ONLY")) {
            if ("1".equals(System.getenv(only))) {
                return;
            }
        }
        CardTextAssertions.run(c);
        TextWrapAssertions.run(c);
        consoleLogo(c);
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
            world.getServer().runOnServer(server -> GameManager.getInstance().join(server.getPlayerList().getPlayers().getFirst(), PlayerRole.HUNTER));
            // The console is written for Chinese first and screenshotted in Chinese. HW_README_SHOTS=1 also takes the
            // README pictures: every screen in Chinese and English, plus the HUD in a made-up running round.
            boolean readme = "1".equals(System.getenv("HW_README_SHOTS"));
            for (String lang : readme ? List.of("zh_cn", "en_us") : List.of("zh_cn")) {
                String p = readme ? "readme-" + lang.substring(0, 2) + "-" : "";
                setLanguage(c, lang);
                c.waitTicks(20);
                c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
                c.waitTicks(3);
                c.takeScreenshot(p + "console-match-entering");
                c.waitTicks(40);
                c.takeScreenshot(p + "console-match");
                for (String page : List.of("rules", "wild", "display")) {
                    c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
                    c.waitTicks(40);
                    c.takeScreenshot(p + "console-" + page);
                    if (page.equals("wild")) {
                        hoverCard(c, false, p + "console-wild-hover");
                        hoverCard(c, true, p + "console-wild-hover-right");
                        c.getInput().setCursorPos(0, 0);
                        c.waitTicks(2);
                    }
                }
                c.runOnClient(client -> client.setScreen(null));
                c.waitTicks(5);
                otherScreens(c, p);
                if (readme) {
                    ReadmeShots.hud(c, world, p);
                }
            }
            world.getServer().runOnServer(server -> GameManager.getInstance().leave(server.getPlayerList().getPlayers().getFirst()));
            c.waitTicks(5);
            setLanguage(c, "en_us");
        }
    }

    /**
     * The logo in the console's top left corner is in the resources at 4 texels per unit of the size it is drawn at,
     * so a regenerated picture of another size fails here rather than showing stretched.
     */
    private static void consoleLogo(ClientGameTestContext c) {
        c.runOnClient(client -> {
            Resource logo = client.getResourceManager().getResource(ConsoleScreen.LOGO)
                    .orElseThrow(() -> new AssertionError("Missing " + ConsoleScreen.LOGO));
            try (InputStream in = logo.open(); NativeImage image = NativeImage.read(in)) {
                if (image.getWidth() != ConsoleScreen.LOGO_W * 4 || image.getHeight() != ConsoleScreen.LOGO_H * 4) {
                    throw new AssertionError("Console logo is " + image.getWidth() + "x" + image.getHeight()
                            + ", drawn at " + ConsoleScreen.LOGO_W + "x" + ConsoleScreen.LOGO_H + " units");
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /**
     * Puts the mouse on a card of the wildcard page (the top row's first one, or the rightmost one, whose enlarged card
     * has to go on its left) and takes a screenshot of the enlarged card beside it.
     */
    private static void hoverCard(ClientGameTestContext c, boolean rightmost, String shot) {
        double[] at = c.computeOnClient(client -> {
            if (!(client.screen instanceof ConsoleScreen screen)) {
                throw new AssertionError("Console is open on the wildcard page");
            }
            int[] best = null;
            for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
                int[] r = screen.hitRect("card:" + card.id());
                if (r != null && (best == null || (rightmost ? r[0] > best[0] || r[0] == best[0] && r[1] < best[1]
                        : r[1] < best[1] || r[1] == best[1] && r[0] < best[0]))) {
                    best = r;
                }
            }
            if (best == null) {
                throw new AssertionError("Wildcard page shows cards");
            }
            double k = client.getWindow().getGuiScale();
            return new double[]{(best[0] + best[2]) / 2.0 * k, (best[1] + best[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(12);
        c.takeScreenshot(shot);
    }

    /** Gear stops at iron, the iron set costs 32 in all, and the totem is the only runner-only offer at 40. */
    private static void shopCatalog() {
        for (com.xiaoming.hunterwildcard.shop.ShopCatalog.Offer offer : com.xiaoming.hunterwildcard.shop.ShopCatalog.OFFERS) {
            if (offer.id().contains("diamond")) {
                throw new AssertionError("Shop still sells " + offer.id());
            }
        }
        int ironSet = 0;
        for (String id : List.of("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots")) {
            ironSet += com.xiaoming.hunterwildcard.shop.ShopCatalog.get(id).cost();
        }
        com.xiaoming.hunterwildcard.shop.ShopCatalog.Offer totem = com.xiaoming.hunterwildcard.shop.ShopCatalog.get("totem");
        if (ironSet != 32 || totem.cost() != 40 || totem.only() != com.xiaoming.hunterwildcard.team.PlayerRole.RUNNER) {
            throw new AssertionError("Shop prices: iron set " + ironSet + ", totem " + totem.cost());
        }
    }

    /** Shop, tracking radar and the result page (with a made-up finished round). */
    private static void otherScreens(ClientGameTestContext c, String p) {
        shopCatalog();
        c.runOnClient(client -> client.setScreen(new ShopScreen()));
        c.waitTicks(40);
        c.takeScreenshot(p + "shop");
        c.runOnClient(client -> {
            List<HunterWildcardPackets.CompassTargetEntry> entries = List.of(
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Alex", 412, true, true, 240, -330, "minecraft:overworld"),
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Jeb_", 180, true, false, -150, 90, "minecraft:overworld"),
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Notch", -1, false, false, 0, 0, "minecraft:the_nether"));
            CompassTargetScreen.open(new HunterWildcardPackets.CompassMenuPayload(entries, false));
        });
        c.waitTicks(40);
        c.takeScreenshot(p + "target");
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
                    new HunterWildcardPackets.MemberEntry("Player0", hunter, alive, -1, 0, 3, 2, 41,
                            java.util.Map.of("chase_swiftness", 2, "iron_sword", 1, "rift_tracker", 1)),
                    new HunterWildcardPackets.MemberEntry("Herobrine_x", hunter, alive, -1, 0, 1, 4, 18, java.util.Map.of()),
                    // More purchases than the column holds: the rest are counted after the icons.
                    new HunterWildcardPackets.MemberEntry("Alex", runner, alive, 2, 0, 1, 1, 33, ordered("bread", 2, "ender_pearl", 3,
                            "iron_chestplate", 1, "escape_swiftness", 2, "escape_invisibility", 1, "signal_jammer", 2,
                            "wildcard_foresight", 1, "wildcard_reroll", 1, "totem", 1)),
                    new HunterWildcardPackets.MemberEntry("Notch", runner, out, 0, 0, 0, 3, 12, java.util.Map.of("supply_flare", 1)));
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
        c.takeScreenshot(p + "console-result");
        c.runOnClient(client -> {
            client.setScreen(null);
            ClientGameStatus.details = saved.get();
        });
        c.waitTicks(5);
    }

    /** Offer id -> count in the given order, as the server sends purchases (catalog order). */
    private static java.util.Map<String, Integer> ordered(Object... pairs) {
        java.util.Map<String, Integer> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return map;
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
