package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonParser;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.HudLayout;
import com.xiaoming.hunterwildcard.client.hud.ShopHud;
import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.client.shop.ShopPickScreen;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.respawn.RespawnManager;
import com.xiaoming.hunterwildcard.shop.PointsManager;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopEffects;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.BountyRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import static com.xiaoming.hunterwildcard.test.ShopTestKit.*;

/**
 * The points shop end to end, over two rounds with stand-in players.
 *
 * <p>Round 1, the test client is a runner with one life, with a runner teammate, against three hunters: the smaller
 * side earns 1.5 times the points, a hunter's runner kills pay 5, 4, 3, 3 and a runner's death pays every hunter;
 * side, player and side limits; the Pulse and its shared cooldown; the quick-buy hint with the points held, bought by
 * holding the shop key; the shop screen with the fitting offers first; Cloak (neither offered nor usable during
 * Exposure or for the runner who carries a bounty, and ended as either card takes effect), Decoy (neither offered nor
 * usable during Silence), a really thrown Flashbang, Slow Splash, the Raid with its choice of runner, Evac; the Supply Flare by a
 * real right-click; a Recall broken by damage and then completed; Extra Life and Team Life; Pick a Wildcard through
 * its list on screen, never with an encounter card, and a flare's alert below the card it plays, whose description
 * keeps clear of the status card centred under it; bought pearls make no Eye of Ender; an item of another round is
 * deleted.</p>
 *
 * <p>Between the rounds the config file changes a price and switches a category off; a reload applies both.</p>
 *
 * <p>Round 2, the test client is a hunter against one runner: items of round 1 are gone; Chase Swiftness shows its
 * running time; the Rift Tracker points the compass at the spot where the runner left for the Nether; the Pulse; a
 * Flashbang whites out the client's screen; a cloaked runner is not drawn for the client until they attack, nor are a
 * card's marks on them; Instant
 * Respawn is offered under the respawn band and bought by holding the shop key; the result page lists the
 * purchases.</p>
 */
public final class ShopClientGameTest implements FabricClientGameTest {
    /** Where the quick-buy hint sat in the field (round 1), to compare with its place under the respawn band. */
    private static int[] fieldHint;

    /** The stand-in players of round 1. */
    private record Bots(ServerPlayer runnerB, ServerPlayer hunterA, ServerPlayer hunterB, ServerPlayer hunterC) {
        List<ServerPlayer> all() {
            return List.of(runnerB, hunterA, hunterB, hunterC);
        }

        List<ServerPlayer> hunters() {
            return List.of(hunterA, hunterB, hunterC);
        }
    }

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_SHOP_TEST_ONLY")) {
            return;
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
            quickPlateFits(c);
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            Bots bots = roundOne(c, world);
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().stop(server.createCommandSourceStack());
                bots.all().forEach(bot -> TestBots.remove(server, bot));
            });
            c.waitTicks(5);
            ShopRoundTwo.configReload(c, world);
            ServerPlayer runnerBot = ShopRoundTwo.run(c, world, fieldHint);
            ShopRoundTwo.resultPage(c, world);
            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                manager.stop(server.createCommandSourceStack());
                manager.leave(player(server));
                TestBots.remove(server, runnerBot);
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

    // ---------------------------------------------------------------- round 1: the client is a runner

    private static Bots roundOne(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Bots> bots = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.applyConfig(testConfig());
            ShopTestKit.clientId = server.getPlayerList().getPlayers().getFirst().getUUID();
            ServerPlayer runner = player(server);
            runner.setGameMode(GameType.SURVIVAL);
            manager.join(runner, PlayerRole.RUNNER);
            Vec3 at = runner.position();
            bots.set(new Bots(TestBots.add(server, "Runner_B", PlayerRole.RUNNER, at),
                    TestBots.add(server, "Hunter_A", PlayerRole.HUNTER, at),
                    TestBots.add(server, "Hunter_B", PlayerRole.HUNTER, at),
                    TestBots.add(server, "Hunter_C", PlayerRole.HUNTER, at)));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "round 1 to run");
        AtomicReference<Vec3> home = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            Vec3 at = player(server).position();
            home.set(at);
            // Hunter_A is the nearest hunter, Runner_B far enough that Hunter_A's compass prefers the client.
            place(bots.get().runnerB(), at.add(0, 0, 100));
            place(bots.get().hunterA(), at.add(40, 0, 0));
            place(bots.get().hunterB(), at.add(-40, 0, 0));
            place(bots.get().hunterC(), at.add(-60, 0, 60));
        });
        Bots b = bots.get();
        pointsAndCatchUp(c, world, b);
        sidesAndLimits(world, b);
        pulseAndQuickBuy(c, world, b);
        cloak(c, world, b);
        cloakAgainstCards(c, world, b);
        decoy(c, world, b);
        flashbang(c, world, b, home.get());
        slowSplash(c, world, b);
        raid(c, world, b);
        evac(c, world);
        supplyFlare(c, world);
        recallAndLives(c, world, b);
        pickWildcard(c, world, b);
        craftingAndStale(world);
        return b;
    }

    /** Catch-up for the smaller side, and a hunter's runner kills paying less each time. */
    private static void pointsAndCatchUp(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            PointsManager points = manager.getPointsManager();
            ServerPlayer runner = player(server);
            int before = points(runner);
            points.award(manager.getTeamManager(), runner, ShopCatalog.ADVANCEMENT);
            check(points(runner) - before == 2, "Two runners against three hunters earn 1.5 times (1 -> 2): " + (points(runner) - before));
            int a = points(bots.hunterA());
            for (int i = 0; i < 4; i++) {
                points.award(manager.getTeamManager(), bots.hunterA(), ShopCatalog.KILL_RUNNER);
            }
            check(points(bots.hunterA()) - a == 5 + 4 + 3 + 3, "Runner kills pay 5, 4, 3, 3: " + (points(bots.hunterA()) - a));
            int b = points(bots.hunterB());
            points.award(manager.getTeamManager(), bots.hunterB(), ShopCatalog.KILL_RUNNER);
            check(points(bots.hunterB()) - b == 5, "Another hunter's first kill pays 5");
            // The client keeps its few points until the Pulse has made it glow (see pulseAndQuickBuy).
            bots.all().forEach(bot -> points.setPoints(bot, 300));
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(ClientPoints.reason().startsWith("hunterwildcard.points.reason.catch_up"),
                "The client is told about the catch-up bonus: " + ClientPoints.reason()));
    }

    /** Each side's offers are closed to the other side; player limits and the limit of an offer sold once per side. */
    private static void sidesAndLimits(TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            ServerPlayer hunterA = bots.hunterA();
            refused(manager.buy(runner, "chase_swiftness"), "shop.error.side", "Chase Swiftness for a runner");
            refused(manager.buy(hunterA, "decoy"), "shop.error.side", "the Decoy for a hunter");
            refused(manager.buy(runner, "rift_tracker"), "shop.error.side", "the Rift Tracker for a runner");
            int before = points(hunterA);
            bought(manager.buy(hunterA, "chase_swiftness"), "chase_swiftness");
            check(points(hunterA) == before - 8, "Chase Swiftness costs 8");
            checkChasePotion(hunterA);
            bought(manager.buy(hunterA, "chase_swiftness"), "chase_swiftness");
            refused(manager.buy(hunterA, "chase_swiftness"), "shop.error.limit", "a third Chase Swiftness");
            bought(manager.buy(hunterA, "rift_tracker"), "rift_tracker");
            check(manager.getShopEffects().riftTrackerActive(), "One Rift Tracker works for the whole side");
            refused(manager.buy(bots.hunterB(), "rift_tracker"), "shop.error.team_limit", "a second Rift Tracker for the side");
        });
    }

    /**
     * The Pulse makes every runner glow and starts the side's cooldown; the glow is the client's cue for the Cloak,
     * hinted as soon as the client can afford it and bought by holding the shop key. A press opens the shop with the
     * fitting offers first.
     */
    private static void pulseAndQuickBuy(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            bought(manager.buy(bots.hunterA(), "pulse"), "pulse");
            check(works(use(bots.hunterA(), ShopItems.PULSE)), "The Pulse works");
            check(count(bots.hunterA(), ShopItems.PULSE) == 0, "The Pulse is used up");
            check(runner.hasEffect(MobEffects.GLOWING) && bots.runnerB().hasEffect(MobEffects.GLOWING), "Every runner glows after a Pulse");
            bought(manager.buy(bots.hunterB(), "pulse"), "pulse");
            check(use(bots.hunterB(), ShopItems.PULSE) == InteractionResult.FAIL, "A second Pulse waits for the side's cooldown");
            check(count(bots.hunterB(), ShopItems.PULSE) == 1, "A refused Pulse is kept");
            manager.getPointsManager().setPoints(runner, 300);
        });
        c.waitFor(client -> "cloak".equals(ClientShop.quickOffer()) && ClientPoints.points() == 300, 100);
        c.waitTicks(10);
        c.takeScreenshot("shop-hint");
        c.runOnClient(client -> {
            int[] hint = GameHud.layoutBoxes().get("shop_hint");
            check(hint != null, "The hint is drawn");
            check(ShopHud.shownBalance() == 300, "The hint shows the points held: " + ShopHud.shownBalance());
            fieldHint = hint.clone();
        });
        // On the narrowest common window the hint stays inside the HUD and clear of every other box on it.
        c.getInput().resizeWindow(854, 480);
        c.waitTicks(5);
        c.takeScreenshot("shop-hint-narrow");
        c.runOnClient(client -> {
            Map<String, int[]> boxes = GameHud.layoutBoxes();
            int[] hint = boxes.get("shop_hint");
            int gw = Math.round(client.getWindow().getGuiScaledWidth() / HudLayout.scale());
            check(hint != null && hint[0] >= 0 && hint[0] + hint[2] <= gw, "The narrow hint is inside the HUD: "
                    + java.util.Arrays.toString(hint) + " in " + gw);
            check(ShopHud.shownBalance() == 300, "The narrow hint shows the points held: " + ShopHud.shownBalance());
            boxes.forEach((key, box) -> check(key.equals("shop_hint") || !overlap(hint, box), "The narrow hint "
                    + java.util.Arrays.toString(hint) + " overlaps " + key + " " + java.util.Arrays.toString(box)));
        });
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(5);
        // The hold is timed in real milliseconds; wait for the answer rather than for a number of ticks.
        c.getInput().holdKey(GLFW.GLFW_KEY_B);
        c.waitFor(client -> ClientShop.result() != null, 1200);
        c.getInput().releaseKey(GLFW.GLFW_KEY_B);
        c.runOnClient(client -> {
            check(ClientShop.result().success(), "The quick purchase succeeded: " + ClientShop.result().text());
            check(client.screen == null, "Holding the shop key buys without opening the shop");
        });
        world.getServer().runOnServer(server -> check(count(player(server), ShopItems.CLOAK) == 1, "Holding the shop key bought the Cloak"));
        c.waitTicks(5);
        c.takeScreenshot("shop-quick-buy");
        c.getInput().pressKey(GLFW.GLFW_KEY_B);
        c.waitFor(client -> client.screen instanceof ShopScreen, 40);
        c.waitTicks(40);
        c.takeScreenshot("shop-round");
        c.runOnClient(client -> {
            List<ShopCatalog.Offer> shown = ShopScreen.shown("runner");
            check(shown.get(0).id().equals("cloak") && shown.get(1).id().equals("decoy"), "The offers that fit come first: " + ids(shown));
            check(shown.stream().noneMatch(offer -> offer.only() == PlayerRole.HUNTER), "A runner sees no hunter offers: " + ids(shown));
            client.setScreen(null);
        });
        c.waitTicks(5);
    }

    /** The Cloak takes the client off the hunters' compasses until it attacks someone. */
    private static void cloak(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            check(near(trackerTarget(bots.hunterA()), runner.blockPosition()), "Hunter_A's compass finds the client first: "
                    + trackerTarget(bots.hunterA()));
            check(works(use(runner, ShopItems.CLOAK)), "The Cloak works");
            check(GameManager.getInstance().getShopEffects().cloaked(runner.getUUID()), "The client is cloaked");
            check(runner.hasEffect(MobEffects.INVISIBILITY) && !runner.hasEffect(MobEffects.GLOWING),
                    "The Cloak makes the runner invisible and ends the Pulse's glow on them");
        });
        TestWait.untilServer(c, world, server -> near(trackerTarget(bots.hunterA()), bots.runnerB().blockPosition()), 40,
                "Hunter_A's compass to move on to Runner_B");
        c.waitFor(client -> hasBar("cloak", ShopPayloads.State.TIMER), 20);
        c.waitTicks(10);
        c.takeScreenshot("shop-cloak");
        world.getServer().runOnServer(server -> {
            ServerPlayer hunterA = bots.hunterA();
            TestBots.loaded(hunterA);
            hunterA.hurtServer(hunterA.level(), hunterA.damageSources().playerAttack(player(server)), 1.0F);
            check(!GameManager.getInstance().getShopEffects().cloaked(clientId), "Attacking ends the Cloak");
            check(!player(server).hasEffect(MobEffects.INVISIBILITY), "The runner is visible again");
        });
        c.waitFor(client -> !hasBar("cloak", ShopPayloads.State.TIMER), 20);
    }

    /**
     * Exposure shows every runner and a bounty shows the runner who carries it, so the Cloak cannot be used while
     * either card is in effect against the runner: a Cloak running when such a card takes effect ends, and using one
     * then is refused with the item kept (nor is it offered). During a bounty the other runner keeps their Cloak.
     */
    private static void cloakAgainstCards(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            giveCloak(runner);
            check(works(use(runner, ShopItems.CLOAK)), "The client's Cloak works");
            startCard(server, WildcardIds.EXPOSURE);
        });
        TestWait.untilServer(c, world, server -> cardInEffect(WildcardIds.EXPOSURE), 40, "Exposure to take effect");
        world.getServer().runOnServer(server -> {
            ShopEffects effects = GameManager.getInstance().getShopEffects();
            ServerPlayer runner = player(server);
            check(!effects.cloaked(runner.getUUID()) && !runner.hasEffect(MobEffects.INVISIBILITY),
                    "A Cloak running when Exposure takes effect ends");
            giveCloak(runner);
            check(use(runner, ShopItems.CLOAK) == InteractionResult.FAIL, "The Cloak cannot be used during Exposure");
            check(count(runner, ShopItems.CLOAK) == 1 && !effects.cloaked(runner.getUUID()), "A Cloak refused during Exposure is kept");
            runner.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
        });
        c.waitFor(client -> !hasBar("cloak", ShopPayloads.State.TIMER), 20);
        // Glowing makes the Cloak and the Decoy fit; during Exposure only the Decoy is offered.
        c.waitFor(client -> ClientShop.fits().contains("decoy"), 40);
        c.runOnClient(client -> check(!ClientShop.fits().contains("cloak"), "The Cloak is not offered during Exposure: "
                + ClientShop.fits()));
        c.takeScreenshot("shop-cloak-exposure");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            runner.removeEffect(MobEffects.GLOWING);
            check(manager.getWildcardManager().stopActiveRule(context(server)), "Exposure stops");
            check(works(use(runner, ShopItems.CLOAK)), "The Cloak works again once Exposure ends");
            giveCloak(bots.runnerB());
            check(works(use(bots.runnerB(), ShopItems.CLOAK)), "Runner_B's Cloak works");
            manager.getConfig().setWildcardEnabled(WildcardIds.BOUNTY, true);
            startCard(server, WildcardIds.BOUNTY);
        });
        TestWait.untilServer(c, world, server -> cardInEffect(WildcardIds.BOUNTY), 40, "the bounty to take effect");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ShopEffects effects = manager.getShopEffects();
            UUID carrier = ((BountyRule) manager.getWildcardManager().getActiveRule()).target();
            ServerPlayer bounty = server.getPlayerList().getPlayer(carrier);
            ServerPlayer other = bounty == player(server) ? bots.runnerB() : player(server);
            check(!effects.cloaked(carrier) && !bounty.hasEffect(MobEffects.INVISIBILITY),
                    "The Cloak of the runner who carries the bounty ends");
            check(effects.cloaked(other.getUUID()), "The other runner keeps their Cloak during the bounty");
            giveCloak(bounty);
            check(use(bounty, ShopItems.CLOAK) == InteractionResult.FAIL, "The runner who carries the bounty cannot use the Cloak");
            check(count(bounty, ShopItems.CLOAK) == 1 && !effects.cloaked(carrier), "A Cloak refused during the bounty is kept");
            check(manager.getWildcardManager().stopActiveRule(context(server)), "The bounty stops");
            manager.getConfig().setWildcardEnabled(WildcardIds.BOUNTY, false);
            effects.onDamageDealt(other);
            for (ServerPlayer runner : List.of(player(server), bots.runnerB())) {
                runner.getInventory().clearOrCountMatchingItems(stack -> stack.is(ShopItems.CLOAK), -1, runner.inventoryMenu.getCraftSlots());
            }
        });
        // The next steps are photographed without the cards of this one: wait until the bounty's reveal has gone too.
        c.waitFor(client -> !hasBar("cloak", ShopPayloads.State.TIMER) && !GameHud.layoutBoxes().containsKey("reveal"), 400);
    }

    /** A Cloak of this round, given without buying it (the purchase limit is tested elsewhere). */
    private static void giveCloak(ServerPlayer player) {
        ItemStack cloak = ShopItems.create(ShopItems.CLOAK);
        ShopItems.bind(cloak, GameManager.getInstance().getPointsManager().round());
        player.getInventory().add(cloak);
    }

    private static GameContext context(MinecraftServer server) {
        GameManager manager = GameManager.getInstance();
        return new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(5));
    }

    /** Draws {@code id} and skips its reveal, so it takes effect on the next tick. */
    private static void startCard(MinecraftServer server, String id) {
        var cards = GameManager.getInstance().getWildcardManager();
        check(cards.startRuleByName(context(server), id), "The card starts: " + id);
        cards.skipDrawDelay();
    }

    private static boolean cardInEffect(String id) {
        var cards = GameManager.getInstance().getWildcardManager();
        return cards.getActiveRule() != null && id.equals(cards.getActiveRuleName());
    }

    /**
     * The hunters' compasses place the client at its Decoy until a hunter comes close to it. During Silence the
     * compasses track nobody: the Decoy is not offered then, and using it is refused with the item kept.
     */
    private static void decoy(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        AtomicReference<BlockPos> spot = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            bought(manager.buy(runner, "decoy"), "decoy");
            runner.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
            manager.getCompassTracker().silence(server, 100);
            check(use(runner, ShopItems.DECOY) == InteractionResult.FAIL, "The Decoy cannot be used during Silence");
            check(count(runner, ShopItems.DECOY) == 1 && manager.getShopEffects().decoyOf(runner.getUUID()) == null,
                    "A Decoy refused during Silence is kept and places nothing");
        });
        // Glowing makes the Cloak and the Decoy fit; during Silence only the Cloak is offered.
        c.waitFor(client -> ClientShop.fits().contains("cloak"), 40);
        c.runOnClient(client -> check(!ClientShop.fits().contains("decoy"), "The Decoy is not offered during Silence: "
                + ClientShop.fits()));
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            runner.removeEffect(MobEffects.GLOWING);
            manager.getCompassTracker().endSilence();
            check(works(use(runner, ShopItems.DECOY)), "The Decoy works");
            GlobalPos decoy = manager.getShopEffects().decoyOf(runner.getUUID());
            check(decoy != null && decoy.pos().equals(runner.blockPosition()), "The Decoy stands where it was placed: " + decoy);
            spot.set(decoy.pos());
            place(runner, runner.position().add(0, 0, -60));
        });
        // Long enough for a compass update after the move: without the Decoy it would point at the client's new spot.
        c.waitTicks(30);
        world.getServer().runOnServer(server -> {
            GlobalPos target = trackerTarget(bots.hunterA());
            check(near(target, spot.get()) && !near(target, player(server).blockPosition()),
                    "Hunter_A's compass points at the Decoy, not at the runner: " + target);
        });
        c.waitFor(client -> hasBar("decoy", ShopPayloads.State.TIMER), 20);
        c.takeScreenshot("shop-decoy");
        world.getServer().runOnServer(server -> place(bots.hunterA(), Vec3.atBottomCenterOf(spot.get()).add(5, 0, 0)));
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getShopEffects().decoyOf(clientId) == null, 20,
                "a hunter close to the Decoy to end it");
    }

    /** A Flashbang thrown for real lands at the client's feet: it blinds the hunter next to it and nobody else. */
    private static void flashbang(ClientGameTestContext c, TestSingleplayerContext world, Bots bots, Vec3 home) {
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            place(runner, home);
            place(bots.hunterA(), home.add(3, 0, 0));
            bought(GameManager.getInstance().buy(runner, "flashbang"), "flashbang");
            // Thrown straight down, it lands at once, 3 blocks from Hunter_A.
            runner.setXRot(90.0F);
            check(works(use(runner, ShopItems.FLASHBANG)), "The Flashbang is thrown");
            check(count(runner, ShopItems.FLASHBANG) == 0, "The thrown Flashbang is used up");
        });
        TestWait.untilServer(c, world, server -> bots.hunterA().hasEffect(MobEffects.BLINDNESS), 20, "the Flashbang to blind Hunter_A");
        world.getServer().runOnServer(server -> {
            check(bots.hunterA().hasEffect(MobEffects.DARKNESS), "The Flashbang darkens the hunter's view as well");
            check(!bots.hunterB().hasEffect(MobEffects.BLINDNESS), "A hunter far from the Flashbang is not blinded");
            check(!player(server).hasEffect(MobEffects.BLINDNESS), "The Flashbang spares the runners");
        });
    }

    /** A hunter's Slow Splash slows the runners it lands next to; the client's HUD shows who threw it and for how long. */
    private static void slowSplash(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunterA = bots.hunterA();
            bought(manager.buy(hunterA, "slow_splash"), "slow_splash");
            check(count(hunterA, ShopItems.SLOW_SPLASH) == 2, "One purchase gives two Slow Splashes");
            // A bot does not aim; where its throw lands is given directly.
            ItemStack thrown = hold(hunterA, ShopItems.SLOW_SPLASH).split(1);
            manager.shopThrownLanded(thrown, hunterA, hunterA.level(), player(server).position());
            MobEffectInstance slow = player(server).getEffect(MobEffects.SLOWNESS);
            check(slow != null && slow.getAmplifier() == 1, "The Slow Splash slows the runner: " + slow);
            check(!bots.runnerB().hasEffect(MobEffects.SLOWNESS), "A runner far away is not slowed");
        });
        c.waitFor(client -> hasBar("slow_splash", ShopPayloads.State.TIMER), 20);
        c.waitTicks(5);
        c.takeScreenshot("shop-slow-splash");
    }

    /** The Raid asks which runner, warns that runner on screen, and lands the hunter about 60 blocks from them. */
    private static void raid(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        AtomicReference<Vec3> from = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunterB = bots.hunterB();
            bought(manager.buy(hunterB, "raid"), "raid");
            check(works(use(hunterB, ShopItems.RAID)), "The Raid opens its list of runners");
            check(count(hunterB, ShopItems.RAID) == 1, "The Raid is kept until a runner is chosen");
            from.set(hunterB.position());
            manager.chooseShopTarget(hunterB, "raid", clientId.toString());
            check(count(hunterB, ShopItems.RAID) == 0, "Choosing a runner starts the Raid and uses it up");
        });
        c.waitFor(client -> hasBar("raid", ShopPayloads.State.WARNING), 20);
        c.waitTicks(10);
        c.takeScreenshot("shop-raid-warning");
        c.runOnClient(client -> {
            int[] warning = GameHud.layoutBoxes().get("shop_warning");
            int[] feed = GameHud.layoutBoxes().get("feed");
            check(warning != null, "The Raid warning is drawn");
            check(feed == null || !overlap(warning, feed), "The notices keep clear of the Raid warning: "
                    + java.util.Arrays.toString(feed) + " vs " + java.util.Arrays.toString(warning));
        });
        TestWait.untilServer(c, world, server -> bots.hunterB().position().distanceTo(from.get()) > 5, 140, "Hunter_B to land");
        world.getServer().runOnServer(server -> {
            double d = horizontal(bots.hunterB().position(), player(server).position());
            check(d >= 50 && d <= 72, "The Raid lands about 60 blocks from the runner: " + d);
        });
    }

    /** Evac channels on screen for two seconds, then lands the client 300 to 500 blocks away. */
    private static void evac(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Vec3> from = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            bought(GameManager.getInstance().buy(runner, "evac"), "evac");
            from.set(runner.position());
            check(works(use(runner, ShopItems.EVAC)), "Evac starts its channel");
            check(count(runner, ShopItems.EVAC) == 1, "Evac is kept until the channel completes");
        });
        c.waitFor(client -> hasBar("evac", ShopPayloads.State.CHANNEL), 20);
        c.waitTicks(10);
        c.takeScreenshot("shop-evac");
        c.runOnClient(client -> {
            check(GameHud.layoutBoxes().containsKey("shop_channel"), "The channel bar is drawn");
            check(ClientShop.quickOffer() == null, "No quick-buy offer covers the channel bar: " + ClientShop.quickOffer());
        });
        TestWait.untilServer(c, world, server -> player(server).position().distanceTo(from.get()) > 100, 120, "Evac to move the client");
        world.getServer().runOnServer(server -> {
            double d = horizontal(player(server).position(), from.get());
            check(d >= 295 && d <= 505, "Evac lands 300 to 500 blocks away: " + d);
            check(count(player(server), ShopItems.EVAC) == 0, "Evac is used up when it lands");
        });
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

    /**
     * The client dies on its last life and is out; every hunter earns from it, and a player who is out buys nothing.
     * Runner_B's Recall breaks when Runner_B is hit and the item is kept; the second one brings the client back with
     * one life. Extra Life and Team Life then add lives, Team Life once per side.
     */
    private static void recallAndLives(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        Map<UUID, Integer> before = new HashMap<>();
        world.getServer().runOnServer(server -> {
            bots.hunters().forEach(hunter -> before.put(hunter.getUUID(), points(hunter)));
            player(server).kill(player(server).level());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getRespawnManager().isOut(player(server))
                && player(server).isSpectator(), 40, "the client to be out");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            for (ServerPlayer hunter : bots.hunters()) {
                int gained = points(hunter) - before.get(hunter.getUUID());
                check(gained == ShopCatalog.TEAM_KILL.amount(), hunter.getName().getString() + " earns from a runner's death: " + gained);
            }
            refused(manager.buy(player(server), "extra_life"), "shop.error.out", "a purchase by a player who is out");
            ServerPlayer runnerB = bots.runnerB();
            TestBots.loaded(runnerB);
            bought(manager.buy(runnerB, "recall"), "recall");
            check(works(use(runnerB, ShopItems.RECALL)), "Recall starts its channel");
        });
        c.waitTicks(20);
        world.getServer().runOnServer(server -> {
            ServerPlayer runnerB = bots.runnerB();
            runnerB.hurtServer(runnerB.level(), runnerB.damageSources().playerAttack(bots.hunterA()), 1.0F);
            check(count(runnerB, ShopItems.RECALL) == 1, "Damage breaks the Recall channel and the item is kept");
        });
        // Longer than the channel: a broken Recall must not complete later.
        c.waitTicks(80);
        world.getServer().runOnServer(server -> {
            check(GameManager.getInstance().getRespawnManager().isOut(player(server)), "The broken Recall brought no one back");
            check(works(use(bots.runnerB(), ShopItems.RECALL)), "Recall starts again");
        });
        TestWait.untilServer(c, world, server -> !player(server).isSpectator(), 100, "the Recall to bring the client back");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            RespawnManager respawns = manager.getRespawnManager();
            ServerPlayer runner = player(server);
            ServerPlayer runnerB = bots.runnerB();
            check(!respawns.isOut(runner) && respawns.livesFor(runner) == 1, "The recalled runner is back with one life: " + respawns.livesFor(runner));
            double apart = runner.position().distanceTo(runnerB.position());
            check(apart >= 0.5 && apart < 3, "The recalled runner stands beside Runner_B, not inside them: " + apart);
            check(count(runnerB, ShopItems.RECALL) == 0, "A completed Recall is used up");
            bought(manager.buy(runner, "extra_life"), "extra_life");
            check(respawns.livesFor(runner) == 2, "Extra Life adds a life: " + respawns.livesFor(runner));
            bought(manager.buy(runner, "team_life"), "team_life");
            check(respawns.livesFor(runner) == 3 && respawns.livesFor(runnerB) == 2,
                    "Team Life adds a life to every runner in the field: " + respawns.livesFor(runner) + ", " + respawns.livesFor(runnerB));
            refused(manager.buy(runnerB, "team_life"), "shop.error.team_limit", "a second Team Life for the side");
        });
        c.waitTicks(20);
        c.takeScreenshot("shop-recall");
    }

    /**
     * Pick a Wildcard by a real right-click: the list opens on screen, key 1 plays the first card. A Supply Flare called
     * during the card's reveal raises its alert below the card. The card's description keeps clear of the status card by
     * wrapping narrower under the card, not by moving right into the kill feed's room.
     */
    private static void pickWildcard(ClientGameTestContext c, TestSingleplayerContext world, Bots bots) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            check(!manager.getWildcardManager().hasRuleInProgress(), "No card is in play yet");
            // Encounter cards are drawn by the fights themselves: the list offers the enabled situation cards only.
            GameContext context = new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(1));
            List<String> offered = manager.getWildcardManager().drawableCards(context);
            check(offered.containsAll(SITUATION_CARDS) && offered.size() == SITUATION_CARDS.size(),
                    "Pick a Wildcard offers the enabled situation cards only: " + offered);
            // Nor can a choice sent by hand play one.
            check(!manager.getWildcardManager().playNow(context, ENCOUNTER_CARD) && !manager.getWildcardManager().hasRuleInProgress(),
                    "An encounter card cannot be played through Pick a Wildcard");
            place(bots.runnerB(), runner.position().add(8, 0, 0));
            bought(manager.buy(bots.runnerB(), "supply_flare"), "supply_flare");
            bought(manager.buy(runner, "pick_wildcard"), "pick_wildcard");
            hold(runner, ShopItems.PICK_WILDCARD);
        });
        c.waitTicks(3);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        c.waitFor(client -> client.screen instanceof ShopPickScreen, 40);
        c.waitTicks(20);
        c.takeScreenshot("shop-pick");
        c.getInput().pressKey(GLFW.GLFW_KEY_1);
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getWildcardManager().hasRuleInProgress(), 20,
                "the chosen card to be played");
        world.getServer().runOnServer(server -> check(works(use(bots.runnerB(), ShopItems.SUPPLY_FLARE)), "Runner_B's flare works"));
        // The chosen row flashes for 80 real milliseconds before the list closes.
        c.waitFor(client -> !(client.screen instanceof ShopPickScreen), 200);
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            check(SITUATION_CARDS.contains(manager.getWildcardManager().getActiveRuleName()), "An enabled situation card was played: "
                    + manager.getWildcardManager().getActiveRuleName());
            check(count(player(server), ShopItems.PICK_WILDCARD) == 0, "Playing the card used the item up");
            bought(manager.buy(bots.hunterA(), "pick_wildcard"), "pick_wildcard");
            check(use(bots.hunterA(), ShopItems.PICK_WILDCARD) == InteractionResult.FAIL, "No card can be picked while one is in play");
            check(count(bots.hunterA(), ShopItems.PICK_WILDCARD) == 1, "A refused pick is kept");
        });
        // The alert's box is where it settles, so it is compared from its first frame on.
        c.waitFor(client -> GameHud.layoutBoxes().containsKey("reveal") && GameHud.layoutBoxes().containsKey("drop_alert"), 40);
        apart(c, "Supply Flare during a reveal", "drop_alert", "reveal");
        apart(c, "Pick a Wildcard", "feed", "reveal");
        apart(c, "Pick a Wildcard", "status", "reveal_text");
        c.runOnClient(client -> {
            int[] text = GameHud.layoutBoxes().get("reveal_text");
            int[] reveal = GameHud.layoutBoxes().get("reveal");
            // The middle of the description is the middle of the card and description together.
            check(Math.abs(2 * text[0] + text[2] - 2 * reveal[0] - reveal[2]) <= 2, "The card's description stays centred under it: "
                    + java.util.Arrays.toString(text) + " in " + java.util.Arrays.toString(reveal));
        });
        c.takeScreenshot("shop-flare-reveal");
    }

    /** Bought pearls make no Eye of Ender; an item of another round is deleted when used. */
    private static void craftingAndStale(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = player(server);
            ServerLevel level = runner.level();
            bought(manager.buy(runner, "ender_pearl"), "ender_pearl");
            ItemStack boughtPearl = find(runner, stack -> stack.is(Items.ENDER_PEARL) && ShopItems.isBought(stack)).copyWithCount(1);
            ItemStack blaze = new ItemStack(Items.BLAZE_POWDER);
            check(makesEye(server, level, new ItemStack(Items.ENDER_PEARL), blaze), "A found pearl makes an Eye of Ender");
            check(!makesEye(server, level, boughtPearl, blaze), "A bought pearl makes no Eye of Ender");
            ItemStack old = ShopItems.create(ShopItems.DECOY);
            ShopItems.bind(old, manager.getPointsManager().round() + 1);
            runner.setItemInHand(InteractionHand.MAIN_HAND, old);
            check(old.use(level, runner, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && old.isEmpty(),
                    "An item of another round is deleted");
            check(manager.getShopEffects().decoyOf(runner.getUUID()) == null, "An item of another round does nothing");
        });
    }

    private static boolean makesEye(MinecraftServer server, ServerLevel level, ItemStack pearl, ItemStack blaze) {
        return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1, List.of(pearl, blaze)), level).isPresent();
    }

    /**
     * Every offer has a line saying what it does on the quick-buy plate, in Chinese and in English, with no stop at its
     * end. No line of the plate is cut, for any offer, in either language, with just its price or with four-digit
     * points, on the narrowest common window (854×480 at GUI scale 2: a HUD 427 px wide) or on the 1920×1080 one these
     * tests use (scale 4: 480 px wide).
     */
    private static void quickPlateFits(ClientGameTestContext c) {
        c.runOnClient(client -> {
            Font font = client.font;
            List<String> cut = new ArrayList<>();
            for (String code : List.of("zh_cn", "en_us")) {
                Map<String, String> lang = lang(client, code);
                java.util.function.UnaryOperator<String> tr = key -> lang.getOrDefault(key, I18n.get(key));
                String keys = String.format(tr.apply("hunterwildcard.hud2.shop.hint.keys"), "B");
                for (ShopCatalog.Offer offer : ShopCatalog.OFFERS) {
                    String name = tr.apply(offer.nameKey()) + (offer.count() > 1 ? " ×" + offer.count() : "");
                    String price = String.format(tr.apply("hunterwildcard.hud2.shop.hint.price"), offer.cost());
                    String effect = lang.get(offer.effectKey());
                    check(effect != null, code + " says what " + offer.id() + " does on the quick-buy plate");
                    check(!effect.matches(".*[。.！!]$"), code + " " + offer.id() + "'s effect line ends without a stop: " + effect);
                    // The fewest points a hint shows (just the price) leave the keys the widest line; the most, not.
                    for (int points : new int[] {offer.cost(), 9999}) {
                        String balance = String.format(tr.apply("hunterwildcard.hud2.shop.hint.balance"), points);
                        for (int gw : new int[] {427, 480}) {
                            ShopHud.QuickPlate plate = ShopHud.quickPlate(font, gw, name, price, effect, balance, "B", keys);
                            if (!plate.name().equals(name) || !plate.effect().equals(effect) || !plate.keys().equals(keys)) {
                                cut.add(code + " " + offer.id() + " with " + points + " at " + gw + ": " + plate);
                            }
                        }
                    }
                }
            }
            check(cut.isEmpty(), "The quick-buy plate cuts no line: " + cut);
        });
    }

    /** The mod's and the game's translations in language {@code code}, read from the loaded resources. */
    private static Map<String, String> lang(Minecraft client, String code) {
        Map<String, String> lang = new HashMap<>();
        for (String namespace : List.of("minecraft", HunterWildcardMod.MOD_ID)) {
            for (Resource resource : client.getResourceManager().getResourceStack(
                    Identifier.fromNamespaceAndPath(namespace, "lang/" + code + ".json"))) {
                try (Reader reader = resource.openAsReader()) {
                    JsonParser.parseReader(reader).getAsJsonObject().entrySet()
                            .forEach(entry -> lang.put(entry.getKey(), entry.getValue().getAsString()));
                } catch (IOException e) {
                    throw new AssertionError(namespace + ":lang/" + code + ".json is readable", e);
                }
            }
        }
        return lang;
    }

    /** The HUD boxes {@code a} and {@code b} of the last frame are both drawn and do not overlap. */
    private static void apart(ClientGameTestContext c, String when, String a, String b) {
        c.runOnClient(client -> {
            var boxes = GameHud.layoutBoxes();
            int[] p = boxes.get(a);
            int[] q = boxes.get(b);
            check(p != null && q != null, when + ": " + a + " and " + b + " are drawn: " + boxes.keySet());
            boolean overlap = p[0] < q[0] + q[2] && q[0] < p[0] + p[2] && p[1] < q[1] + q[3] && q[1] < p[1] + p[3];
            check(!overlap, when + ": " + a + " " + java.util.Arrays.toString(p) + " overlaps " + b + " "
                    + java.util.Arrays.toString(q));
        });
    }
}
