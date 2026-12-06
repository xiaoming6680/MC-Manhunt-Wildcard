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
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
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
        if (TestOnly.skip("HW_CONSOLE_TEST_ONLY")) {
            return;
        }
        CardTextAssertions.run(c);
        TextWrapAssertions.run(c);
        TextFitAssertions.run(c);
        consoleLogo(c);
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            TextFitAssertions.translated(c);
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runOnServer(server -> GameManager.getInstance().join(server.getPlayerList().getPlayers().getFirst(), PlayerRole.HUNTER));
            TextFitAssertions.console(c);
            // The console is written for Chinese first and screenshotted in Chinese. HW_README_SHOTS=1 also takes the
            // README pictures: every screen in Chinese and English, plus the HUD in a made-up running round.
            boolean readme = "1".equals(System.getenv("HW_README_SHOTS"));
            for (String lang : readme ? List.of("zh_cn", "en_us") : List.of("zh_cn")) {
                String p = readme ? "readme-" + lang.substring(0, 2) + "-" : "";
                setLanguage(c, lang);
                c.waitTicks(20);
                // The setup's command feedback and join message would show through behind the screens (and the README's pictures).
                WildcardHudClientGameTest.clearChat(c);
                c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
                c.waitTicks(3);
                c.takeScreenshot(p + "console-match-entering");
                c.waitTicks(40);
                c.takeScreenshot(p + "console-match");
                double[] middle = c.computeOnClient(client -> new double[]{client.getWindow().getWidth() / 2.0, client.getWindow().getHeight() / 2.0});
                for (String page : List.of("rules", "wild", "display")) {
                    c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
                    if (page.equals("rules")) {
                        // In the window's middle, where opening the console put it, the mouse rests on the hunters'
                        // item drop row, whose tooltip would cover the pace row and the feature switches.
                        c.getInput().setCursorPos(0, 0);
                    }
                    c.waitTicks(40);
                    c.takeScreenshot(p + "console-" + page);
                    if (page.equals("rules")) {
                        // Back to the middle: there it rests on a card of the wildcard page, whose enlarged copy the picture shows.
                        c.getInput().setCursorPos(middle[0], middle[1]);
                    }
                    if (page.equals("wild")) {
                        hoverCard(c, false, p + "console-wild-hover");
                        hoverCard(c, true, p + "console-wild-hover-right");
                        encounterTab(c, p + "console-wild-encounter");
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

    /**
     * The encounter tab lists only the encounter deck, Sneak Vanish and Shadow Step among it, to check their icons; the
     * tab with every card is chosen again afterwards.
     */
    private static void encounterTab(ClientGameTestContext c, String shot) {
        clickConsole(c, "wcat:encounter");
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(40);
        String missing = c.computeOnClient(client -> {
            ConsoleScreen screen = (ConsoleScreen) client.screen;
            for (String id : List.of(WildcardIds.SNEAK_FREEZE, WildcardIds.SHADOW_STEP)) {
                if (screen.hitRect("card:" + id) == null) {
                    return id;
                }
            }
            return screen.hitRect("card:" + WildcardIds.SUPPLY_DROP) != null ? WildcardIds.SUPPLY_DROP + " (a situation card)" : null;
        });
        if (missing != null) {
            throw new AssertionError("The encounter tab shows the wrong cards: " + missing);
        }
        c.takeScreenshot(shot);
        clickConsole(c, "wcat:all");
        c.waitTicks(10);
    }

    /** Moves the mouse onto the hit box {@code id} of the open console and clicks it. */
    private static void clickConsole(ClientGameTestContext c, String id) {
        double[] at = c.computeOnClient(client -> {
            int[] r = client.screen instanceof ConsoleScreen screen ? screen.hitRect(id) : null;
            if (r == null) {
                throw new AssertionError("The console shows " + id);
            }
            double k = client.getWindow().getGuiScale();
            return new double[]{(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(2);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(1);
    }

    /**
     * The shop sells no gear; every offer has a limit and a line saying when it helps; the offers that help the whole
     * side are sold once per side.
     */
    private static void shopCatalog() {
        for (com.xiaoming.hunterwildcard.shop.ShopCatalog.Offer offer : com.xiaoming.hunterwildcard.shop.ShopCatalog.OFFERS) {
            if (offer.id().contains("iron") || offer.id().contains("diamond") || offer.limit() < 1) {
                throw new AssertionError("Shop offer " + offer.id() + " is gear or has no limit");
            }
            if (!net.minecraft.locale.Language.getInstance().has(offer.whenKey())) {
                throw new AssertionError("Shop offer " + offer.id() + " has no line saying when it helps");
            }
        }
        for (String id : List.of("team_life", "rift_tracker")) {
            if (!com.xiaoming.hunterwildcard.shop.ShopCatalog.get(id).teamLimit()) {
                throw new AssertionError(id + " helps the whole side and must be sold once per side");
            }
        }
    }

    /**
     * Shop (the mouse on Chase Swiftness, so its description shows under the grid), tracking radar and the result page
     * (with a made-up finished round).
     */
    private static void otherScreens(ClientGameTestContext c, String p) {
        shopCatalog();
        c.runOnClient(client -> client.setScreen(new ShopScreen()));
        c.waitTicks(40);
        double[] at = c.computeOnClient(client -> {
            int[] r = client.screen instanceof ShopScreen shop ? shop.hitRect("chase_swiftness") : null;
            if (r == null) {
                throw new AssertionError("The shop shows Chase Swiftness");
            }
            double k = client.getWindow().getGuiScale();
            return new double[]{(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(5);
        c.takeScreenshot(p + "shop");
        // Back to the middle of the window, where opening the shop put it, for the screens after it.
        double[] middle = c.computeOnClient(client -> new double[]{client.getWindow().getWidth() / 2.0, client.getWindow().getHeight() / 2.0});
        c.getInput().setCursorPos(middle[0], middle[1]);
        c.runOnClient(client -> {
            // Rank instead of distance, direction scaled to a fixed length: the menu gives no distance away.
            List<HunterWildcardPackets.CompassTargetEntry> entries = List.of(
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Alex", 2, true, true, 59, -81, "minecraft:overworld"),
                    new HunterWildcardPackets.CompassTargetEntry(UUID.randomUUID(), "Jeb_", 1, true, false, -86, 51, "minecraft:overworld"),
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
            ClientGameStatus.details = madeUpRound();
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

    /** A made-up finished round for the result page: four players, one of them out, the runners winning on time. */
    static HunterWildcardPackets.RoundDetailsPayload madeUpRound() {
        String hunter = "hunterwildcard.role.hunter";
        String runner = "hunterwildcard.role.runner";
        String out = "hunterwildcard.ui.member.out";
        String alive = "hunterwildcard.ui.member.alive";
        List<HunterWildcardPackets.MemberEntry> members = List.of(
                new HunterWildcardPackets.MemberEntry("Player0", hunter, alive, -1, 0, 3, 2, 41,
                        java.util.Map.of("chase_swiftness", 2, "pulse", 1, "rift_tracker", 1)),
                new HunterWildcardPackets.MemberEntry("Herobrine_x", hunter, alive, -1, 0, 1, 4, 18, java.util.Map.of()),
                // More purchases than the column holds: the rest are counted after the icons.
                new HunterWildcardPackets.MemberEntry("Alex", runner, alive, 2, 0, 1, 1, 33, ordered("golden_apple", 2, "ender_pearl", 3,
                        "decoy", 1, "flashbang", 2, "cloak", 1, "evac", 1, "extra_life", 1, "team_life", 1, "recall", 1)),
                new HunterWildcardPackets.MemberEntry("Notch", runner, out, 0, 0, 0, 3, 12, java.util.Map.of("supply_flare", 1)));
        List<HunterWildcardPackets.RoundEvent> events = List.of(
                new HunterWildcardPackets.RoundEvent(180, "wildcard", "", "hunterwildcard.console.event.wildcard\u001Fhunterwildcard.wildcard.flash.name"),
                new HunterWildcardPackets.RoundEvent(305, "kill", "hunter", "hunterwildcard.console.event.kill\u001FPlayer0\u001FNotch"),
                new HunterWildcardPackets.RoundEvent(420, "wildcard", "", "hunterwildcard.console.event.wildcard\u001Fhunterwildcard.wildcard.supply_drop.name"),
                new HunterWildcardPackets.RoundEvent(610, "kill", "runner", "hunterwildcard.console.event.kill\u001FAlex\u001FHerobrine_x"),
                new HunterWildcardPackets.RoundEvent(720, "out", "runner", "hunterwildcard.console.event.out\u001FNotch"),
                new HunterWildcardPackets.RoundEvent(900, "end", "runner", "hunterwildcard.msg.win.runner.survive_time\u001F900"));
        return new HunterWildcardPackets.RoundDetailsPayload(members, "hunterwildcard.team.runners",
                "hunterwildcard.msg.win.runner.survive_time\u001F900", members, "", "", alive, -1, events);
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
