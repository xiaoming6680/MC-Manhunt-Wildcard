package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.ShopHud;
import com.xiaoming.hunterwildcard.client.render.WorldFxClient;
import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

import static com.xiaoming.hunterwildcard.test.ShopTestKit.*;

/**
 * The second half of {@link ShopClientGameTest}: the config reload between the rounds, round 2 with the test client
 * as a hunter against one runner, and the result page.
 */
final class ShopRoundTwo {
    private ShopRoundTwo() {
    }

    // ---------------------------------------------------------------- between the rounds

    /** A price and a category changed in the file reach the server and the client with a reload in the lobby. */
    static void configReload(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            check(manager.getState() == GameState.WAITING, "Back in the lobby");
            ModConfig file = ModConfig.load();
            check(ShopCatalog.OFFERS.stream().allMatch(offer -> file.shopPrices.containsKey(offer.id()))
                            && file.shopCategories.keySet().containsAll(ShopCatalog.CATEGORIES),
                    "The file lists every price and category: " + file.shopPrices + " " + file.shopCategories);
            file.shopPrices.put("golden_apple", 1);
            file.shopCategories.put("wildcard", false);
            check(file.save(), "Config saved");
            check(manager.reloadConfig(server), "Config reloaded in the lobby");
            // The reload took every setting from the file; the test's own settings go back on top (prices stay).
            manager.applyConfig(testConfig());
            var prices = manager.getPointsManager().prices();
            check(prices.get("golden_apple") == 1, "The new golden apple price is used: " + prices.get("golden_apple"));
            check(!prices.containsKey("pick_wildcard"), "The wildcard category is off");
        });
        c.waitTicks(5);
        c.runOnClient(client -> {
            check(ShopScreen.price(ShopCatalog.get("golden_apple")) == 1, "The client shows the new price");
            check(ShopScreen.offers().stream().noneMatch(offer -> offer.id().equals("pick_wildcard")), "The client hides Pick a Wildcard");
        });
    }

    // ---------------------------------------------------------------- round 2: the client is a hunter

    static ServerPlayer run(ClientGameTestContext c, TestSingleplayerContext world, int[] fieldHint) {
        AtomicReference<ServerPlayer> runnerBot = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunter = player(server);
            manager.leave(hunter);
            manager.join(hunter, PlayerRole.HUNTER);
            runnerBot.set(TestBots.add(server, "Runner_A", PlayerRole.RUNNER, hunter.position()));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "round 2 to run");
        ServerPlayer runner = runnerBot.get();
        world.getServer().runOnServer(server -> place(runner, player(server).position().add(30, 0, 30)));
        pricesAndChase(c, world, runner);
        riftTracker(c, world, runner);
        pulseAndFlash(c, world, runner);
        cloakedRunner(c, world, runner);
        instantRespawn(c, world, fieldHint);
        return runner;
    }

    /** Round 1's items are gone, the reloaded prices hold, and Chase Swiftness shows its running time when drunk. */
    private static void pricesAndChase(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerBot) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunter = player(server);
            check(countBought(hunter) == 0, "Items of round 1 are gone");
            manager.getPointsManager().setPoints(hunter, 200);
            manager.getPointsManager().setPoints(runnerBot, 200);
            int before = points(hunter);
            bought(manager.buy(hunter, "golden_apple"), "golden_apple");
            check(points(hunter) == before - 1, "Golden apples cost the price from the file");
            refused(manager.buy(runnerBot, "pick_wildcard"), "shop.error.off_sale", "Pick a Wildcard while its category is off");
            bought(manager.buy(hunter, "chase_swiftness"), "chase_swiftness");
            ItemStack potion = find(hunter, stack -> stack.is(Items.POTION) && ShopItems.isBought(stack));
            potion.finishUsingItem(hunter.level(), hunter);
            MobEffectInstance speed = hunter.getEffect(MobEffects.SPEED);
            MobEffectInstance jump = hunter.getEffect(MobEffects.JUMP_BOOST);
            check(speed != null && speed.getAmplifier() == 2 && jump != null && jump.getAmplifier() == 1,
                    "Chase Swiftness gives Speed III and Jump Boost II: " + speed + ", " + jump);
        });
        c.waitFor(client -> hasBar("chase_swiftness", ShopPayloads.State.TIMER), 20);
    }

    /** The Rift Tracker, bought for the side, points the compass at the spot where the runner left for the Nether. */
    private static void riftTracker(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerBot) {
        AtomicReference<BlockPos> exit = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            bought(manager.buy(player(server), "rift_tracker"), "rift_tracker");
            check(manager.getShopEffects().riftTrackerActive(), "The Rift Tracker works once bought");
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
        world.getServer().runOnServer(server -> runnerBot.teleportTo(server.overworld(), exit.get().getX() + 0.5, exit.get().getY(),
                exit.get().getZ() + 0.5, Set.of(), 0.0F, 0.0F, false));
    }

    /** The client's Pulse finds the runner; the runner's Flashbang whites out the client's screen. */
    private static void pulseAndFlash(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerBot) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunter = player(server);
            bought(manager.buy(hunter, "pulse"), "pulse");
            check(works(use(hunter, ShopItems.PULSE)), "The client's Pulse works");
            check(runnerBot.hasEffect(MobEffects.GLOWING), "The Pulse makes the runner glow");
        });
        c.waitFor(client -> hasBar("pulse", ShopPayloads.State.TIMER), 20);
        c.waitTicks(10);
        c.takeScreenshot("shop-pulse");
        long flashBefore = c.computeOnClient(client -> ClientShop.flashAt());
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer hunter = player(server);
            bought(manager.buy(runnerBot, "flashbang"), "flashbang");
            ItemStack thrown = hold(runnerBot, ShopItems.FLASHBANG).split(1);
            manager.shopThrownLanded(thrown, runnerBot, hunter.level(), hunter.position());
            check(hunter.hasEffect(MobEffects.BLINDNESS), "The runner's Flashbang blinds the hunter");
        });
        c.waitFor(client -> ClientShop.flashAt() != flashBefore, 20);
        c.waitTicks(4);
        c.takeScreenshot("shop-flashbang");
    }

    /**
     * A cloaked runner is not drawn for the client (a hunter) until the runner attacks, nor are the marks a card puts on
     * them (Last Stand's red pulse and the reason they glow), which would show where the runner stands.
     */
    private static void cloakedRunner(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerBot) {
        UUID runnerId = runnerBot.getUUID();
        world.getServer().runOnServer(server -> {
            place(runnerBot, player(server).position().add(6, 0, 6));
            bought(GameManager.getInstance().buy(runnerBot, "cloak"), "cloak");
            check(works(use(runnerBot, ShopItems.CLOAK)), "The runner's Cloak works");
            FxMarks.rage(runnerBot, MARK_TICKS);
            FxMarks.tag(runnerBot, HunterWildcardText.wildcardNameKey(WildcardIds.BLOOD_RAGE), MARK_TICKS);
        });
        // The Pulse earlier left its own reason on the runner as well, so there may be two tags.
        c.waitFor(client -> ClientShop.hidden(runnerId) && WorldFxClient.markCount(FxMarksPayload.RAGE) == 1
                && WorldFxClient.markCount(FxMarksPayload.TAG) >= 1, 40);
        c.waitTicks(2);
        c.runOnClient(client -> check(WorldFxClient.drawnMarkCount() == 0,
                "No mark is drawn on a cloaked runner: " + WorldFxClient.drawnMarkCount()));
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = player(server);
            hunter.hurtServer(hunter.level(), hunter.damageSources().playerAttack(runnerBot), 1.0F);
            check(!GameManager.getInstance().getShopEffects().cloaked(runnerId), "The runner's attack ends the Cloak");
        });
        c.waitFor(client -> !ClientShop.hidden(runnerId), 20);
        // Seen again, the runner shows the card's marks.
        c.waitFor(client -> WorldFxClient.drawnMarkCount() >= 2, 20);
        world.getServer().runOnServer(server -> {
            FxMarks.remove(runnerBot, FxMarksPayload.RAGE);
            FxMarks.remove(runnerBot, FxMarksPayload.TAG);
        });
        c.waitFor(client -> WorldFxClient.markCount(FxMarksPayload.RAGE) == 0 && WorldFxClient.markCount(FxMarksPayload.TAG) == 0, 40);
    }

    /** Long enough for the cloaked part of {@link #cloakedRunner}; the marks are removed by hand afterwards. */
    private static final int MARK_TICKS = 20 * 20;

    /**
     * The client dies: while it waits to respawn, Instant Respawn is offered under the respawn band with the points
     * held, and holding the shop key brings it back at once with the boost.
     */
    private static void instantRespawn(ClientGameTestContext c, TestSingleplayerContext world, int[] fieldHint) {
        world.getServer().runOnServer(server -> player(server).kill(player(server).level()));
        c.waitFor(client -> DeathWaitOverlay.isVisible() && "instant_respawn".equals(ClientShop.quickOffer()), 100);
        c.waitTicks(20);
        c.takeScreenshot("shop-instant-respawn");
        c.runOnClient(client -> {
            int[] hint = GameHud.layoutBoxes().get("shop_hint");
            check(hint != null && hint[1] < fieldHint[1], "Instant Respawn is offered under the respawn band, above the hint's place"
                    + " in the field: " + java.util.Arrays.toString(hint) + " vs " + java.util.Arrays.toString(fieldHint));
            check(ShopHud.shownBalance() == ClientPoints.points(), "Instant Respawn shows the points held: "
                    + ShopHud.shownBalance() + " vs " + ClientPoints.points());
        });
        // The hold is timed in real milliseconds; the respawn countdown is long enough not to come first.
        c.getInput().holdKey(GLFW.GLFW_KEY_B);
        TestWait.untilServer(c, world, server -> !player(server).isSpectator(), 400, "Instant Respawn to bring the client back");
        c.getInput().releaseKey(GLFW.GLFW_KEY_B);
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = player(server);
            MobEffectInstance speed = hunter.getEffect(MobEffects.SPEED);
            MobEffectInstance strength = hunter.getEffect(MobEffects.STRENGTH);
            check(speed != null && speed.getAmplifier() == 1 && strength != null && strength.getAmplifier() == 0,
                    "Instant Respawn brings the hunter back with Speed II and Strength: " + speed + ", " + strength);
        });
        c.waitFor(client -> hasBar("instant_respawn", ShopPayloads.State.TIMER), 20);
        c.waitTicks(10);
        c.takeScreenshot("shop-respawn-boost");
    }

    /** The result page lists each player's purchases. */
    static void resultPage(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> GameManager.getInstance().endGameWithReason("hunterwildcard.msg.win.runner.survive_time\u001F900"));
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.ENDING, 20, "the round to end");
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitFor(client -> ClientGameStatus.details != null && !ClientGameStatus.details.resultMembers().isEmpty(), 100);
        c.runOnClient(client -> {
            HunterWildcardPackets.MemberEntry self = ClientGameStatus.details.resultMembers().stream()
                    .filter(e -> e.name().equals(client.player.getName().getString())).findFirst().orElseThrow();
            check(self.bought().containsKey("rift_tracker") && self.bought().containsKey("golden_apple"),
                    "The result lists the purchases: " + self.bought());
            if (client.screen instanceof ConsoleScreen console) {
                console.showTab("result");
            }
        });
        c.waitTicks(60);
        c.takeScreenshot("shop-result");
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(5);
    }
}
