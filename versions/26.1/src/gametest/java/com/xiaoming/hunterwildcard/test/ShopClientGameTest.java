package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.shop.PointsManager;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The points shop end to end, over two rounds with stand-in players.
 *
 * <p>Round 1, the test client is a runner against two hunters: the smaller side earns 1.5 times the points and a
 * hunter's runner kills pay 5, 4, 3, 3; potions and side limits; the supply flare by a real right-click; the signal
 * jammer (hunter compasses lose their target, a second jammer adds time); foresight, hasten and reroll, a card being
 * rerolled at most once; items whose moment is wrong fail and are kept; an item of another round is deleted.</p>
 *
 * <p>Between the rounds the config file changes a price and switches a category off; a reload applies both.</p>
 *
 * <p>Round 2, the test client is a hunter against one runner: items of round 1 are gone, the Rift Tracker points the
 * compass at the spot where the runner left for the Nether, a jammer bought by the runner shows on the client's HUD,
 * and the result page lists the purchases.</p>
 */
public final class ShopClientGameTest implements FabricClientGameTest {
    private static final String COMPASS_TAG = "hunterwildcard_compass";
    /** Cards that change nothing about where players are, so the wildcard items can be tested in peace. */
    private static final List<String> CARDS = List.of(WildcardIds.STILL_GLOW, WildcardIds.HUNGER_CHASE, WildcardIds.FLASH,
            WildcardIds.HUNTER_RADAR);
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY",
                "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_VISUAL_TEST_ONLY", "HW_CONSOLE_TEST_ONLY", "HW_DUEL_TEST_ONLY",
                "HW_RULES_TEST_ONLY", "HW_CARDS_TEST_ONLY", "HW_DEBUG_TEST_ONLY", "HW_INTRO_TEST_ONLY", "HW_TRACK_TEST_ONLY")) {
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
            // The shop is written for Chinese first; screenshot it in Chinese, then switch back for the other suites.
            setLanguage(c, "zh_cn");
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            AtomicReference<ServerPlayer> hunterA = new AtomicReference<>();
            AtomicReference<ServerPlayer> hunterB = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                manager.applyConfig(testConfig());
                clientId = server.getPlayerList().getPlayers().getFirst().getUUID();
                ServerPlayer runner = player(server);
                runner.setGameMode(GameType.SURVIVAL);
                manager.join(runner, PlayerRole.RUNNER);
                hunterA.set(TestBots.add(server, "Hunter_A", PlayerRole.HUNTER, runner.position().add(40, 0, 0)));
                hunterB.set(TestBots.add(server, "Hunter_B", PlayerRole.HUNTER, runner.position().add(-40, 0, 0)));
                manager.start(server.createCommandSourceStack());
            });
            TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "round 1 to run");
            pointsAndCatchUp(c, world, hunterA.get(), hunterB.get());
            potionsAndSides(world, hunterA.get());
            shopScreen(c);
            supplyFlare(c, world);
            jammer(c, world, hunterA.get());
            wildcardItems(c, world, hunterA.get());
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().stop(server.createCommandSourceStack());
                TestBots.remove(server, hunterA.get());
                TestBots.remove(server, hunterB.get());
            });
            c.waitTicks(5);
            configReload(c, world);
            AtomicReference<ServerPlayer> runnerBot = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                ServerPlayer hunter = player(server);
                manager.leave(hunter);
                manager.join(hunter, PlayerRole.HUNTER);
                runnerBot.set(TestBots.add(server, "Runner_A", PlayerRole.RUNNER, hunter.position().add(30, 0, 30)));
                manager.start(server.createCommandSourceStack());
            });
            TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "round 2 to run");
            roundTwo(c, world, runnerBot.get());
            resultPage(c, world);
            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                manager.stop(server.createCommandSourceStack());
                manager.leave(player(server));
                TestBots.remove(server, runnerBot.get());
                // Back to the file's defaults for the suites that follow.
                ModConfig file = ModConfig.load();
                file.shopPrices.clear();
                file.shopCategories.clear();
                ShopCatalog.OFFERS.forEach(offer -> file.shopPrices.put(offer.id(), offer.cost()));
                ShopCatalog.CATEGORIES.forEach(category -> file.shopCategories.put(category, true));
                file.save();
                check(manager.reloadConfig(server), "Config reload after the test");
            });
            c.waitTicks(5);
            setLanguage(c, "en_us");
        }
    }

    private static ModConfig testConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        config.compassUpdateSeconds = 1;
        // No card comes by itself during the test; the shop's items bring them.
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 3000;
        config.wildcardDurationMode = "FIXED";
        config.wildcardDurationSeconds = 600;
        WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, CARDS.contains(id)));
        return config;
    }

    /** Catch-up for the smaller side, and a hunter's runner kills paying less each time. */
    private static void pointsAndCatchUp(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer hunterA, ServerPlayer hunterB) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            PointsManager points = manager.getPointsManager();
            ServerPlayer runner = player(server);
            int before = points.points(runner.getUUID());
            points.award(manager.getTeamManager(), runner, ShopCatalog.ADVANCEMENT);
            check(points.points(runner.getUUID()) - before == 2, "One runner against two hunters earns 1.5 times (1 -> 2): "
                    + (points.points(runner.getUUID()) - before));
            int a = points.points(hunterA.getUUID());
            for (int i = 0; i < 4; i++) {
                points.award(manager.getTeamManager(), hunterA, ShopCatalog.KILL_RUNNER);
            }
            check(points.points(hunterA.getUUID()) - a == 5 + 4 + 3 + 3, "Runner kills pay 5, 4, 3, 3: " + (points.points(hunterA.getUUID()) - a));
            int b = points.points(hunterB.getUUID());
            points.award(manager.getTeamManager(), hunterB, ShopCatalog.KILL_RUNNER);
            check(points.points(hunterB.getUUID()) - b == 5, "Another hunter's first kill pays 5");
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(ClientPoints.reason().startsWith("hunterwildcard.points.reason.catch_up"),
                "The client is told about the catch-up bonus: " + ClientPoints.reason()));
        world.getServer().runOnServer(server -> {
            PointsManager points = GameManager.getInstance().getPointsManager();
            points.setPoints(player(server), 300);
            points.setPoints(hunterA, 300);
        });
    }

    /** Runner and hunter potions with their own names and effects; each side's offers are closed to the other side. */
    private static void potionsAndSides(TestSingleplayerContext world, ServerPlayer hunterA) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            int before = manager.getPointsManager().points(runner.getUUID());
            bought(manager.buy(runner, "escape_swiftness"), "escape_swiftness");
            check(manager.getPointsManager().points(runner.getUUID()) == before - 8, "Escape swiftness costs 8");
            checkPotion(runner, "escape_swiftness", MobEffects.SPEED, 0, 3 * 60 * 20);
            bought(manager.buy(runner, "escape_invisibility"), "escape_invisibility");
            checkPotion(runner, "escape_invisibility", MobEffects.INVISIBILITY, 0, 60 * 20);
            refused(manager.buy(runner, "chase_swiftness"), "shop.error.side", "chase swiftness for a runner");
            bought(manager.buy(hunterA, "chase_swiftness"), "chase_swiftness");
            checkPotion(hunterA, "chase_swiftness", MobEffects.SPEED, 1, 90 * 20);
            bought(manager.buy(hunterA, "chase_fire_resistance"), "chase_fire_resistance");
            checkPotion(hunterA, "chase_fire_resistance", MobEffects.FIRE_RESISTANCE, 0, 3 * 60 * 20);
            refused(manager.buy(hunterA, "escape_swiftness"), "shop.error.side", "escape swiftness for a hunter");
            refused(manager.buy(hunterA, "totem"), "shop.error.side", "the totem for a hunter");
            refused(manager.buy(hunterA, "signal_jammer"), "shop.error.side", "the jammer for a hunter");
            refused(manager.buy(runner, "rift_tracker"), "shop.error.side", "the rift tracker for a runner");
        });
    }

    /** The shop screen in a running round: the new categories, then scrolled to the shop's own items. */
    private static void shopScreen(ClientGameTestContext c) {
        c.runOnClient(client -> {
            check(ShopScreen.offers().size() == ShopCatalog.OFFERS.size(), "Every offer is on sale by default: " + ShopScreen.offers().size());
            client.setScreen(new ShopScreen());
        });
        c.waitTicks(40);
        c.takeScreenshot("shop-round");
        c.getInput().setCursorPos(960, 700);
        c.getInput().scroll(-20);
        c.waitTicks(10);
        c.takeScreenshot("shop-round-items");
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(5);
    }

    /** A real right-click with the Supply Flare calls a drop nearby, announced to everyone; it lands 20 s later. */
    private static void supplyFlare(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            bought(manager.buy(runner, "supply_flare"), "supply_flare");
            refused(manager.buy(runner, "supply_flare"), "shop.error.limit", "a second flare");
            hold(runner, ShopItems.SUPPLY_FLARE);
            check(ShopItems.roundOf(runner.getMainHandItem()) == manager.getPointsManager().round(), "A bought item carries its round");
        });
        c.waitTicks(3);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        TestWait.untilServer(c, world, server -> SupplyDropRule.calledDropCount() == 1, 20, "the flare to call a drop");
        world.getServer().runOnServer(server -> check(count(player(server), ShopItems.SUPPLY_FLARE) == 0, "The flare was used up"));
        c.waitTicks(15);
        c.takeScreenshot("shop-flare");
        TestWait.untilServer(c, world, server -> SupplyDropRule.calledDropCount() == 0, 20 * 20 + 40, "the called drop to land");
    }

    /** Hunter compasses spin while jammed; a second jammer adds the same time again. */
    private static void jammer(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer hunterA) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            check(trackerTarget(hunterA) != null, "The hunter's compass has a target before the jam");
            bought(manager.buy(runner, "signal_jammer"), "signal_jammer");
            bought(manager.buy(runner, "signal_jammer"), "signal_jammer");
            check(works(use(runner, ShopItems.SIGNAL_JAMMER)), "The jammer works");
            check(manager.getShopEffects().jammed(server), "Compasses are jammed");
            int first = manager.getShopEffects().jamSecondsLeft(server);
            check(first == 30, "One jammer lasts 30 s: " + first);
            check(works(use(runner, ShopItems.SIGNAL_JAMMER)), "The second jammer works");
            int second = manager.getShopEffects().jamSecondsLeft(server);
            check(second == 60, "A second jammer adds 30 s: " + second);
        });
        TestWait.untilServer(c, world, server -> trackerTarget(hunterA) == null, 30, "the hunter's compass to lose its target");
        world.getServer().runOnServer(server -> {
            Component name = compass(hunterA).get(DataComponents.ITEM_NAME);
            check(targetKey(name).equals("hunterwildcard.item.tracking_compass.jammed"), "The compass says it is jammed: " + targetKey(name));
            // The rest of round 1 is about wildcards; end the jam so it does not run into round 2's checks.
            GameManager.getInstance().getShopEffects().reset();
        });
    }

    /** The notices of the wildcard items come during a reveal; the kill feed must keep clear of the revealed card. */
    private static void feedClearOfReveal(ClientGameTestContext c, String when) {
        c.runOnClient(client -> {
            var boxes = GameHud.layoutBoxes();
            int[] reveal = boxes.get("reveal");
            int[] feed = boxes.get("feed");
            check(reveal != null && feed != null, when + ": the reveal and the kill feed are drawn");
            boolean overlap = reveal[0] < feed[0] + feed[2] && feed[0] < reveal[0] + reveal[2]
                    && reveal[1] < feed[1] + feed[3] && feed[1] < reveal[1] + reveal[3];
            check(!overlap, when + ": the kill feed " + java.util.Arrays.toString(feed) + " overlaps the reveal "
                    + java.util.Arrays.toString(reveal));
        });
    }

    /** Foresight, hasten and reroll, and what happens when they are used at the wrong moment. */
    private static void wildcardItems(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer hunterA) {
        AtomicReference<String> foreseen = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            WildcardManager wildcards = manager.getWildcardManager();
            ServerPlayer runner = player(server);
            check(!wildcards.hasRuleInProgress(), "No card is in play yet");
            bought(manager.buy(runner, "wildcard_foresight"), "wildcard_foresight");
            bought(manager.buy(runner, "wildcard_foresight"), "wildcard_foresight");
            check(works(use(runner, ShopItems.WILDCARD_FORESIGHT)), "Foresight works");
            foreseen.set(wildcards.getForeseenRuleName());
            check(CARDS.contains(foreseen.get()), "Foresight picked an enabled card: " + foreseen.get());
            bought(manager.buy(runner, "wildcard_hasten"), "wildcard_hasten");
            check(works(use(runner, ShopItems.WILDCARD_HASTEN)), "Hasten works while no card is in play");
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getWildcardManager().hasRuleInProgress(), 10, "the hastened card");
        world.getServer().runOnServer(server -> {
            WildcardManager wildcards = GameManager.getInstance().getWildcardManager();
            check(foreseen.get().equals(wildcards.getActiveRuleName()), "The foreseen card is drawn: " + wildcards.getActiveRuleName());
            check(wildcards.getActiveRemainingTicks() < 0, "The card is still being revealed");
        });
        c.waitTicks(25);
        c.takeScreenshot("shop-foresight-hasten");
        feedClearOfReveal(c, "Foresight and hasten");
        AtomicReference<String> rerolled = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            WildcardManager wildcards = manager.getWildcardManager();
            bought(manager.buy(hunterA, "wildcard_reroll"), "wildcard_reroll");
            check(works(use(hunterA, ShopItems.WILDCARD_REROLL)), "Reroll works during the reveal");
            rerolled.set(wildcards.getActiveRuleName());
            check(rerolled.get() != null && !rerolled.get().equals(foreseen.get()), "Reroll replaced the card: " + rerolled.get());
            check(wildcards.wasRerolled(foreseen.get()), "The replaced card is marked as rerolled");
            check(wildcards.getActiveRemainingTicks() < 0, "The new card is revealed again");
        });
        c.waitTicks(30);
        c.takeScreenshot("shop-reroll");
        feedClearOfReveal(c, "Reroll");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            WildcardManager wildcards = manager.getWildcardManager();
            ServerPlayer runner = player(server);
            // The rerolled card comes up again: it cannot be rerolled a second time, and the item is kept.
            GameContext context = new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random());
            check(wildcards.startRuleByName(context, foreseen.get()), "The first card is drawn again");
            bought(manager.buy(runner, "wildcard_reroll"), "wildcard_reroll");
            check(use(runner, ShopItems.WILDCARD_REROLL) == InteractionResult.FAIL, "A card is rerolled at most once per round");
            check(count(runner, ShopItems.WILDCARD_REROLL) == 1, "A refused reroll is kept");
            check(foreseen.get().equals(wildcards.getActiveRuleName()), "The card stays");
            bought(manager.buy(hunterA, "wildcard_hasten"), "wildcard_hasten");
            check(use(hunterA, ShopItems.WILDCARD_HASTEN) == InteractionResult.FAIL, "Hasten is refused while a card is revealed");
            check(count(hunterA, ShopItems.WILDCARD_HASTEN) == 1, "A refused hasten is kept");
            wildcards.skipDrawDelay();
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getWildcardManager().getActiveRemainingTicks() >= 0, 10, "the card to start");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            check(use(runner, ShopItems.WILDCARD_REROLL) == InteractionResult.FAIL, "Reroll is refused once the card runs");
            check(count(runner, ShopItems.WILDCARD_REROLL) == 1, "The reroll is still kept");
            // An item of another round: deleted on use, nothing happens.
            ItemStack old = ShopItems.create(ShopItems.WILDCARD_FORESIGHT);
            ShopItems.bind(old, manager.getPointsManager().round() + 1);
            runner.setItemInHand(InteractionHand.MAIN_HAND, old);
            check(old.use(runner.level(), runner, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && old.isEmpty(),
                    "An item of another round is deleted");
            check(count(runner, ShopItems.WILDCARD_FORESIGHT) == 1, "The second foresight is still there for the sweep check");
        });
        c.waitTicks(5);
    }

    /** A price and a category changed in the file reach the server and the client with a reload in the lobby. */
    private static void configReload(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            check(manager.getState() == GameState.WAITING, "Back in the lobby");
            ModConfig file = ModConfig.load();
            check(ShopCatalog.OFFERS.stream().allMatch(offer -> file.shopPrices.containsKey(offer.id()))
                            && file.shopCategories.keySet().containsAll(ShopCatalog.CATEGORIES),
                    "The file lists every price and category: " + file.shopPrices + " " + file.shopCategories);
            file.shopPrices.put("bread", 1);
            file.shopCategories.put("rare", false);
            check(file.save(), "Config saved");
            check(manager.reloadConfig(server), "Config reloaded in the lobby");
            // The reload took every setting from the file; the test's own settings go back on top (prices stay).
            manager.applyConfig(testConfig());
            var prices = manager.getPointsManager().prices();
            check(prices.get("bread") == 1, "The new bread price is used: " + prices.get("bread"));
            check(!prices.containsKey("totem"), "The rare category is off");
        });
        c.waitTicks(5);
        c.runOnClient(client -> {
            check(ShopScreen.price(ShopCatalog.get("bread")) == 1, "The client shows the new price");
            check(ShopScreen.offers().stream().noneMatch(offer -> offer.id().equals("totem")), "The client hides the totem");
        });
    }

    /** Round 2 with the client as a hunter: sweep, Rift Tracker, a jammer on the client's HUD, the reloaded prices. */
    private static void roundTwo(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerBot) {
        AtomicReference<BlockPos> exit = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunter = player(server);
            check(countShopItems(hunter) == 0, "Items of round 1 are gone");
            manager.getPointsManager().setPoints(hunter, 100);
            manager.getPointsManager().setPoints(runnerBot, 100);
            int before = manager.getPointsManager().points(hunter.getUUID());
            bought(manager.buy(hunter, "bread"), "bread");
            check(manager.getPointsManager().points(hunter.getUUID()) == before - 1, "Bread costs the price from the file");
            refused(manager.buy(runnerBot, "totem"), "shop.error.off_sale", "the totem while its category is off");
            bought(manager.buy(hunter, "chase_swiftness"), "chase_swiftness");
            bought(manager.buy(hunter, "rift_tracker"), "rift_tracker");
            check(works(use(hunter, ShopItems.RIFT_TRACKER)), "The Rift Tracker works");
            check(manager.getShopEffects().hasRiftTracker(hunter.getUUID()), "The hunter has the Rift Tracker");
            exit.set(runnerBot.blockPosition());
        });
        c.waitTicks(3);
        world.getServer().runOnServer(server -> {
            var nether = server.getLevel(Level.NETHER);
            runnerBot.teleportTo(nether, 0.5, 100, 0.5, Set.of(), 0.0F, 0.0F, false);
        });
        // Before the runner's move is seen, the plain tracking points at the same block; wait for the exit's name too.
        TestWait.untilServer(c, world, server -> {
            ServerPlayer hunter = player(server);
            GlobalPos target = trackerTarget(hunter);
            return target != null && target.dimension() == Level.OVERWORLD && target.pos().equals(exit.get())
                    && targetKey(compass(hunter).get(DataComponents.ITEM_NAME)).equals("hunterwildcard.item.tracking_compass.targeting_portal");
        }, 60, "the compass to point at where the runner left, named as the exit");
        c.waitTicks(10);
        c.takeScreenshot("shop-rift-tracker");
        world.getServer().runOnServer(server -> {
            runnerBot.teleportTo(server.overworld(), exit.get().getX() + 0.5, exit.get().getY(), exit.get().getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
            GameManager manager = GameManager.getInstance();
            bought(manager.buy(runnerBot, "signal_jammer"), "signal_jammer");
            check(works(use(runnerBot, ShopItems.SIGNAL_JAMMER)), "The runner's jammer works");
        });
        // The client's own compass spins: its tracker has no target and its name counts down.
        c.waitFor(client -> {
            ItemStack stack = clientCompass(client.player.getInventory());
            LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
            return tracker != null && tracker.target().isEmpty();
        }, 40);
        c.runOnClient(client -> {
            ItemStack stack = clientCompass(client.player.getInventory());
            client.player.getInventory().setSelectedSlot(slotOf(client.player.getInventory(), stack));
        });
        c.waitTicks(20);
        c.takeScreenshot("shop-jammed-hud");
    }

    /** The result page lists each player's purchases. */
    private static void resultPage(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> GameManager.getInstance().endGameWithReason("hunterwildcard.msg.win.runner.survive_time\u001F900"));
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.ENDING, 20, "the round to end");
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitFor(client -> ClientGameStatus.details != null && !ClientGameStatus.details.resultMembers().isEmpty(), 100);
        c.runOnClient(client -> {
            HunterWildcardPackets.MemberEntry self = ClientGameStatus.details.resultMembers().stream()
                    .filter(e -> e.name().equals(client.player.getName().getString())).findFirst().orElseThrow();
            check(self.bought().containsKey("rift_tracker") && self.bought().containsKey("bread"), "The result lists the purchases: " + self.bought());
            if (client.screen instanceof ConsoleScreen console) {
                console.showTab("result");
            }
        });
        c.waitTicks(60);
        c.takeScreenshot("shop-result");
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- helpers

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static void bought(PointsManager.Purchase purchase, String id) {
        check(purchase.success(), "Buying " + id + " failed: " + purchase.message());
    }

    private static void refused(PointsManager.Purchase purchase, String error, String what) {
        check(!purchase.success() && purchase.message().startsWith("hunterwildcard." + error),
                "Expected " + error + " for " + what + ", got " + purchase.success() + " " + purchase.message());
    }

    /** Moves the first stack of {@code item} into the main hand, as a player holding it would. */
    private static ItemStack hold(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                int selected = inventory.getSelectedSlot();
                inventory.setItem(slot, inventory.getItem(selected));
                inventory.setItem(selected, stack);
                return stack;
            }
        }
        throw new AssertionError(player.getName().getString() + " has no " + item);
    }

    /** Right-click with {@code item} on the server, through the item's own use. */
    private static InteractionResult use(ServerPlayer player, Item item) {
        ItemStack stack = hold(player, item);
        return stack.use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    /** {@code ItemStack.use} wraps a success with the stack left in the hand, so compare the kind, not the constant. */
    private static boolean works(InteractionResult result) {
        return result instanceof InteractionResult.Success;
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static int countShopItems(ServerPlayer player) {
        int n = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (ShopItems.isShopItem(player.getInventory().getItem(slot))) {
                n++;
            }
        }
        return n;
    }

    private static void checkPotion(ServerPlayer player, String id, Holder<MobEffect> effect, int amplifier, int ticks) {
        String nameKey = "hunterwildcard.item.shop." + id;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.POTION) && key(stack.get(DataComponents.ITEM_NAME)).equals(nameKey)) {
                PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
                MobEffectInstance instance = contents.customEffects().getFirst();
                check(instance.getEffect().equals(effect) && instance.getAmplifier() == amplifier && instance.getDuration() == ticks,
                        id + " has the wrong effect: " + instance);
                return;
            }
        }
        throw new AssertionError(player.getName().getString() + " has no " + id);
    }

    private static String key(Component name) {
        return name != null && name.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(name);
    }

    /** The compass name is "Tracking Compass" followed by the target line; returns the target line's key. */
    private static String targetKey(Component name) {
        return name == null || name.getSiblings().isEmpty() ? key(name) : key(name.getSiblings().getLast());
    }

    private static boolean isTrackingCompass(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return stack.is(Items.COMPASS) && data != null && data.copyTag().getBooleanOr(COMPASS_TAG, false);
    }

    private static ItemStack compass(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isTrackingCompass(stack)) {
                return stack;
            }
        }
        throw new AssertionError(player.getName().getString() + " has no tracking compass");
    }

    private static ItemStack clientCompass(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isTrackingCompass(inventory.getItem(slot))) {
                return inventory.getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    private static int slotOf(Inventory inventory, ItemStack stack) {
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot) == stack) {
                return slot;
            }
        }
        return inventory.getSelectedSlot();
    }

    /** Where the tracking compass points; null when it has no target. */
    private static GlobalPos trackerTarget(ServerPlayer player) {
        LodestoneTracker tracker = compass(player).get(DataComponents.LODESTONE_TRACKER);
        return tracker == null ? null : tracker.target().orElse(null);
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

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
