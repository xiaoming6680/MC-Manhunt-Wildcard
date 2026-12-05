package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.KillFlash;
import com.xiaoming.hunterwildcard.client.hud.MomentBanner;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.RoundMusic;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The duel end to end: the test client is a runner, a stand-in player is the hunter. No deck holds the duel, so it is
 * started in a running round the way the stalemate starts it; both fighters go to the arena, the countdown and the fight are screenshotted, the runner loses, and
 * then: the hunter is back where they were, the runner kept their items, lost one life, respawned where they stood
 * before the duel, and got the duel-loss points. The round's music asks for the duel's track during the countdown and
 * the fight, and no longer after the duel. The kill flash goes only to the killer: the runner sees none when
 * the hunter wins, and sees it after killing the hunter back in the overworld.
 */
public final class DuelClientGameTest implements FabricClientGameTest {
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_DUEL_TEST_ONLY")) {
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
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
            AtomicReference<Vec3> runnerOrigin = new AtomicReference<>();
            AtomicReference<Vec3> hunterOrigin = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                var manager = GameManager.getInstance();
                ModConfig config = new ModConfig();
                config.preparingSeconds = 1;
                config.runnerRespawnSeconds = 3;
                config.randomRespawnEnabled = false;
                config.hunterPrepareBoundaryEnabled = false;
                // A fresh config has no explicit toggles (missing ones count as on), so switch every card off by id.
                WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, WildcardIds.DUEL.equals(id)));
                manager.applyConfig(config);
                clientId = server.getPlayerList().getPlayers().getFirst().getUUID();
                ServerPlayer runner = player(server);
                runner.setGameMode(GameType.SURVIVAL);
                manager.join(runner, PlayerRole.RUNNER);
                hunter.set(TestBots.add(server, "Rival", PlayerRole.HUNTER, runner.position().add(40, 0, 0)));
                manager.start(server.createCommandSourceStack());
            });
            TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "the round to run");
            world.getServer().runOnServer(server -> {
                check(GameManager.getInstance().getState() == GameState.RUNNING, "Round is running");
                ServerPlayer runner = player(server);
                runner.getInventory().add(new ItemStack(Items.DIAMOND, 3));
                runnerOrigin.set(runner.position());
                hunterOrigin.set(hunter.get().position());
                // No deck holds the duel any more; it starts the way the stalemate duel and the debug page start it.
                var manager = GameManager.getInstance();
                check(manager.getWildcardManager().startRuleByName(new com.xiaoming.hunterwildcard.game.GameContext(server,
                        manager.getConfig(), manager.getTeamManager(), new java.util.Random(1)), WildcardIds.DUEL), "The duel starts");
                // Activate on the next tick instead of waiting out the 5 s reveal delay.
                manager.getWildcardManager().skipDrawDelay();
            });
            c.waitTicks(5);
            world.getServer().runOnServer(server -> {
                check(WildcardIds.DUEL.equals(GameManager.getInstance().getWildcardManager().getActiveRuleName()), "The duel card is running");
                check(Arena.isArenaLevel(player(server).level()) && Arena.isArenaLevel(hunter.get().level()), "Both fighters are in the arena");
                // Hunter on the west pad, runner on the east pad (both used to be given side 0 and 1, and 0 is the centre).
                var center = Arena.center(server);
                check(flatDistance(hunter.get().position(), Arena.spawnSpot(center, -1)) < 1.0,
                        "The hunter stands on the west pad: " + hunter.get().position() + " centre " + center);
                check(flatDistance(player(server).position(), Arena.spawnSpot(center, 1)) < 1.0,
                        "The runner stands on the east pad: " + player(server).position() + " centre " + center);
            });
            // The reveal of the card (1.75 s) is over by then; the countdown runs 5 s.
            c.waitTicks(40);
            // The README shows the next two screenshots: the setup's messages and toasts would only cover the arena, and
            // the points toast for the diamonds' advancement (below) would be caught sliding out past the right edge.
            c.runOnClient(client -> {
                client.gui.getChat().clearMessages(false);
                client.getToastManager().clear();
                CombatFeed.clear();
            });
            c.waitTicks(2);
            // The countdown band runs across the upper third: the card's description rolls up under it.
            int[] foldedCard = c.computeOnClient(client -> {
                int[] card = GameHud.layoutBoxes().get("card");
                int[] band = GameHud.layoutBoxes().get("duel_band");
                check(card != null && band != null && card[1] + card[3] <= band[1], "Under the duel's band the card keeps above it: "
                        + (card == null ? "none" : java.util.Arrays.toString(card)) + " " + (band == null ? "none" : java.util.Arrays.toString(band)));
                return card.clone();
            });
            c.takeScreenshot("duel-countdown");
            c.runOnClient(client -> check(RoundMusic.wanted() == MusicDirector.Scene.DUEL, "A fighter hears the duel's music in the countdown"));
            c.waitTicks(90);
            c.runOnClient(client -> {
                int[] card = GameHud.layoutBoxes().get("card");
                check(card != null && card[3] > foldedCard[3], "The card's description unrolls once the band is gone: "
                        + (card == null ? "none" : java.util.Arrays.toString(card)) + " after " + java.util.Arrays.toString(foldedCard));
            });
            c.takeScreenshot("duel-fight");
            c.runOnClient(client -> check(RoundMusic.wanted() == MusicDirector.Scene.DUEL, "A fighter hears the duel's music in the fight"));
            // A turning point during the fight shows below the duel's bar at the top.
            c.runOnClient(client -> MomentBanner.push(RoundMoments.NETHER, ""));
            for (int i = 0; i < 40 && !c.computeOnClient(client -> RoundMoments.NETHER.equals(MomentBanner.showing())); i++) {
                c.waitTick();
            }
            c.runOnClient(client -> {
                int[] bar = GameHud.layoutBoxes().get("duel");
                int[] moment = GameHud.layoutBoxes().get("moment");
                check(bar != null && moment != null && moment[1] >= bar[1] + bar[3], "A turning point shows below the duel's bar: "
                        + (bar == null ? "none" : java.util.Arrays.toString(bar)) + " " + (moment == null ? "none" : java.util.Arrays.toString(moment)));
                MomentBanner.seek(100_000);
            });
            // The diamonds above also complete an advancement (one point), so compare against the points before the loss.
            var pointsBefore = new java.util.concurrent.atomic.AtomicInteger();
            AtomicLong beforeLoss = new AtomicLong();
            c.runOnClient(client -> {
                pointsBefore.set(ClientPoints.points());
                beforeLoss.set(Ui.now());
            });
            world.getServer().runOnServer(server -> {
                ServerPlayer runner = player(server);
                runner.hurtServer((ServerLevel) runner.level(), runner.damageSources().playerAttack(hunter.get()), 1000.0F);
            });
            c.waitTicks(10);
            c.runOnClient(client -> check(KillFlash.startedAt() < beforeLoss.get(), "The player who was killed sees no kill flash"));
            c.takeScreenshot("duel-decided");
            c.waitTicks(50);
            world.getServer().runOnServer(server -> {
                ServerPlayer h = hunter.get();
                check(h.level().dimension() == Level.OVERWORLD && h.position().distanceTo(hunterOrigin.get()) < 1.0,
                        "The winner is back where they were: " + h.level().dimension() + " " + h.position());
                check(Arena.level(server).players().isEmpty(), "Nobody is left in the arena");
            });
            c.waitTicks(80);
            world.getServer().runOnServer(server -> {
                ServerPlayer runner = player(server);
                check(runner.isAlive() && runner.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "The loser respawned");
                check(runner.level().dimension() == Level.OVERWORLD && runner.position().distanceTo(runnerOrigin.get()) < 3.0,
                        "The loser respawned where they stood before the duel: " + runner.position() + " vs " + runnerOrigin.get());
                check(runner.getInventory().countItem(Items.DIAMOND) == 3, "The loser kept their items");
            });
            c.waitTicks(5);
            c.runOnClient(client -> {
                var details = ClientGameStatus.details;
                check(details != null && details.ownLives() == 2, "The loser lost one life: " + (details == null ? "none" : details.ownLives()));
                check(ClientPoints.points() == pointsBefore.get() + 2, "Duel-loss points: " + pointsBefore.get() + " -> " + ClientPoints.points());
            });
            c.takeScreenshot("duel-after");
            c.runOnClient(client -> check(RoundMusic.wanted() != MusicDirector.Scene.DUEL, "The duel's music ends with the duel"));
            AtomicLong beforeKill = new AtomicLong();
            c.runOnClient(client -> beforeKill.set(Ui.now()));
            world.getServer().runOnServer(server -> {
                ServerPlayer h = hunter.get();
                // Otherwise the bot, just back from the arena, cannot be hurt at all, and the killing blow never lands.
                TestBots.loaded(h);
                h.hurtServer((ServerLevel) h.level(), h.damageSources().playerAttack(player(server)), 1000.0F);
                check(!h.isAlive(), "The hunter is killed: changing dimension " + h.isChangingDimension()
                        + ", loaded " + h.connection.hasClientLoaded() + ", health " + h.getHealth());
            });
            c.waitTicks(2);
            c.runOnClient(client -> check(KillFlash.startedAt() >= beforeKill.get(), "The runner who killed the hunter sees the kill flash"));
            c.takeScreenshot("kill-flash");
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().stop(server.createCommandSourceStack());
                GameManager.getInstance().leave(player(server));
                TestBots.remove(server, hunter.get());
            });
            c.waitTicks(10);
        }
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static double flatDistance(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
