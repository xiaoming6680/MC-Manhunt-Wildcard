package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.DuelHud;
import com.xiaoming.hunterwildcard.client.hud.EncounterClient;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.MomentBanner;
import com.xiaoming.hunterwildcard.client.hud.ScreenFx;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.RoundMusic;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import com.xiaoming.hunterwildcard.network.EncounterPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The climax of a running round ({@code HW_MOMENTS_TEST_ONLY=1} runs only this). The test client is a runner with two
 * runner teammates and a hunter, all stand-ins; every runner has one life.
 *
 * <ul>
 * <li>The wildcard reveal: the riser plays under the five-second countdown, the card's face hits the world (red and
 * blue swapped for at most two frames, with the punch and the white strike) and throws shards; screenshots across the
 * reveal.</li>
 * <li>A moment that arrives during the reveal waits for it and shows once it is over.</li>
 * <li>A reveal that starts while a moment is on screen, at any stage (the card's back as it drops, the flip, the
 * face), takes the screen from it at once, without the band folding; the moment shows again after the reveal. The
 * slam that starts the round goes at once too.</li>
 * <li>Every turning point from the real server path, in the order a round meets them: the late game, the stalemate
 * warning, the first runner in the Nether, the end portal (the opener's side learns where it is), the End, a runner
 * out and the last runner left. Each band is screenshotted once its title has landed; the heavy ones punch the world
 * without a white flash, the light ones leave it alone.</li>
 * <li>A band that takes the same part of the screen takes it from a moment on screen (here the respawn band): a moment
 * that had just come in folds away and shows again once the screen is free, one mostly seen folds away for good.</li>
 * <li>A duel's countdown elsewhere while the player waits to respawn stays out of the death band, and shows after the
 * revive.</li>
 * <li>During a fight (the client side of an encounter): a moment shows below the encounter strip; an encounter card's
 * reveal coming in over a moment takes the screen from it, and the moment shows again after the reveal; a reveal that
 * comes while the player waits to respawn is left out, and not shown after the revive.</li>
 * <li>In a small window (a GUI 427 and 320 wide) the band keeps clear of the left column: the current card, its
 * meters and the status card.</li>
 * <li>The round stops while a card's reveal and an encounter card's reveal are on screen: both go with the round at
 * once, the fight's closing plate included, and the card folds away.</li>
 * <li>The round's music asks for the quieter lobby loop after the late game and for the finale once a runner is in the
 * End, and for nothing once the round is over.</li>
 * </ul>
 *
 * <p>The riser checks need a sound device; without one they are left out and the log says so.</p>
 */
public final class MomentsClientGameTest implements FabricClientGameTest {
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_MOMENTS_TEST_ONLY")) {
            return;
        }
        String language = c.computeOnClient(client -> client.getLanguageManager().getSelected());
        setLanguage(c, "zh_cn");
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
            c.runOnClient(client -> client.options.guiScale().set(3));
            world.getServer().runOnServer(server -> {
                var manager = GameManager.getInstance();
                manager.applyConfig(roundConfig());
                clientId = server.getPlayerList().getPlayers().getFirst().getUUID();
                ServerPlayer runner = player(server);
                runner.setGameMode(GameType.SURVIVAL);
                manager.join(runner, PlayerRole.RUNNER);
                TestBots.add(server, "Rival", PlayerRole.HUNTER, runner.position());
                TestBots.add(server, "Pal", PlayerRole.RUNNER, runner.position());
                TestBots.add(server, "Ace", PlayerRole.RUNNER, runner.position());
                manager.start(server.createCommandSourceStack());
            });
            TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "the round to run");
            world.getServer().runOnServer(server -> {
                // The round start brought everyone to one spot. The hunter goes nearest to the test client, so the
                // stalemate warning goes to the two of them; the teammates go further off.
                Vec3 here = player(server).position();
                place(server, "Rival", here.add(40, 0, 0));
                place(server, "Pal", here.add(-90, 0, 0));
                place(server, "Ace", here.add(0, 0, -90));
            });
            reveal(c, world);
            waitsForReveal(c);
            moments(c, world);
            yields(c);
            revealTakesOver(c);
            encounterYields(c);
            narrow(c);
            stopClears(c, world);
            world.getServer().runOnServer(server -> {
                for (String name : List.of("Rival", "Pal", "Ace")) {
                    ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
                    if (bot != null) {
                        TestBots.remove(server, bot);
                    }
                }
                GameManager.getInstance().leave(player(server));
            });
            waitFor(c, "the round's music to stop asking once the round is over",
                    client -> RoundMusic.wanted() == MusicDirector.Scene.NONE && MomentBanner.showing().isEmpty(), 100);
        }
        setLanguage(c, language);
    }

    private static ModConfig roundConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        config.runnerLives = 1;
        config.lateGameMinutes = 1;
        // The first card comes 8 s into the round, so its countdown and riser come soon; later ones never.
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 8;
        WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, WildcardIds.HARVEST.equals(id)));
        // No stalemate until the stalemate step switches it on.
        config.stalemateDuelSeconds = 0;
        return config;
    }

    // ---------------------------------------------------------------- A: the reveal

    private static void reveal(ClientGameTestContext c, TestSingleplayerContext world) {
        boolean sound = c.computeOnClient(client -> Sfx.playing(Sfx.start(Sfx.TICK, 1.0F, 0.05F)));
        TestWait.untilServer(c, world, server -> {
            int left = GameManager.getInstance().getTicksUntilNextWildcard();
            return left > 0 && left <= 80;
        }, 300, "the last four seconds before the first card");
        if (sound) {
            waitFor(c, "the riser to play under the countdown", client -> WildcardDrawOverlay.riserPlaying(), 20);
        } else {
            HunterWildcardMod.LOGGER.info("Moments test: no sound device, so the riser checks are left out");
        }
        c.takeScreenshot("moments-riser-countdown");
        // Later cards never come.
        world.getServer().runOnServer(server -> GameManager.getInstance().getConfig().wildcardIntervalSeconds = 3000);
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getTicksUntilNextWildcard() < 0, 120, "the first card to be drawn");
        // The card activates now instead of after the 5 s delay, so its intro is in and the reveal runs its usual length.
        world.getServer().runOnServer(server -> GameManager.getInstance().getWildcardManager().skipDrawDelay());
        TestWait.untilServer(c, world, server -> WildcardIds.HARVEST.equals(GameManager.getInstance().getWildcardManager().getActiveRuleName()),
                20, "the drawn card to run");
        c.waitTicks(2);
        for (int ms : new int[] {100, 160, 200, 260, 360, 520}) {
            c.runOnClient(client -> WildcardDrawOverlay.seekReveal(ms));
            c.takeScreenshot("moments-reveal-" + ms + "ms");
        }
        c.runOnClient(client -> {
            long t0 = Ui.now();
            WildcardDrawOverlay.seekReveal(0);
            int first = -1;
            int last = -1;
            for (int ms = 0; ms <= 700; ms++) {
                if (ScreenFx.at(t0 + ms)[ScreenFx.SWAP_RB] > 0.5F) {
                    first = first < 0 ? ms : first;
                    last = ms;
                }
            }
            check(first >= 130 && first <= 165, "Red and blue swap on the card's face (about 150 ms): " + first);
            check(last - first <= 35, "Red and blue stay swapped for at most two frames: " + first + ".." + last + " ms");
            float[] hit = ScreenFx.at(t0 + first + 5);
            check(hit[ScreenFx.PUNCH] > 0.5F && hit[ScreenFx.WHITE] > 0.2F,
                    "The face punches the world in with a white strike: punch " + hit[ScreenFx.PUNCH] + ", white " + hit[ScreenFx.WHITE]);
            check(quiet(ScreenFx.at(t0 + 700)), "The hit is over within 0.7 s of the draw");
            check(quiet(ScreenFx.at(t0 + first - 20)), "Nothing hits the world before the face");
        });
    }

    /** A moment arriving during the reveal waits for it, then shows. */
    private static void waitsForReveal(ClientGameTestContext c) {
        c.runOnClient(client -> {
            WildcardDrawOverlay.seekReveal(300);
            MomentBanner.push(RoundMoments.END_PORTAL, "");
        });
        c.waitTicks(5);
        c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 1,
                "A moment waits while the reveal is on screen: showing '" + MomentBanner.showing() + "', waiting " + MomentBanner.waiting()));
        c.runOnClient(client -> WildcardDrawOverlay.seekReveal(100_000));
        waitFor(c, "the waiting moment to show once the reveal is over",
                client -> RoundMoments.END_PORTAL.equals(MomentBanner.showing()), 20);
        c.runOnClient(client -> MomentBanner.seek(100_000));
        waitFor(c, "the band to be gone", client -> MomentBanner.showing().isEmpty(), 10);
    }

    /**
     * A reveal coming in over a moment (from its first frame, the card's back, or joined later) and over the slam that
     * starts the round: both go at once, without folding.
     */
    private static void revealTakesOver(ClientGameTestContext c) {
        for (long at : new long[] {0, 120, 600}) {
            c.runOnClient(client -> MomentBanner.push(RoundMoments.NETHER, ""));
            waitFor(c, "the nether band", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 20);
            c.runOnClient(client -> {
                MomentBanner.seek(300);
                WildcardDrawOverlay.seekReveal(at);
            });
            c.waitTick();
            c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 1
                            && GameHud.layoutBoxes().containsKey("reveal") && !GameHud.layoutBoxes().containsKey("moment"),
                    "A moment gives way to a reveal that starts " + at + " ms in and waits: showing '" + MomentBanner.showing()
                            + "', waiting " + MomentBanner.waiting() + ", " + GameHud.layoutBoxes().keySet()));
            if (at == 0) {
                c.runOnClient(client -> WildcardDrawOverlay.seekReveal(60));
                c.takeScreenshot("moments-reveal-over-moment");
            }
            c.runOnClient(client -> WildcardDrawOverlay.seekReveal(100_000));
            waitFor(c, "the moment to show again after the reveal", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 40);
            c.runOnClient(client -> MomentBanner.seek(100_000));
            waitFor(c, "the band to be gone", client -> MomentBanner.showing().isEmpty(), 10);
        }
        c.runOnClient(client -> GameHud.previewSlam());
        c.waitTicks(1);
        c.runOnClient(client -> {
            check(GameHud.layoutBoxes().containsKey("slam"), "The slam shows: " + GameHud.layoutBoxes().keySet());
            WildcardDrawOverlay.seekReveal(0);
        });
        c.waitTick();
        c.runOnClient(client -> {
            check(GameHud.layoutBoxes().containsKey("reveal") && !GameHud.layoutBoxes().containsKey("slam"),
                    "The slam goes at once for a reveal: " + GameHud.layoutBoxes().keySet());
            WildcardDrawOverlay.seekReveal(60);
        });
        c.takeScreenshot("moments-reveal-over-slam");
        c.runOnClient(client -> WildcardDrawOverlay.seekReveal(100_000));
        c.waitTicks(10);
    }

    // ---------------------------------------------------------------- B: the turning points

    private static void moments(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> GameManager.getInstance().skipRunningTicks(60 * 20));
        band(c, RoundMoments.LATE_GAME, true);
        require(c, "the late game asks for the quieter lobby loop", client -> RoundMusic.wanted() == MusicDirector.Scene.TENSION);

        world.getServer().runOnServer(server -> GameManager.getInstance().getConfig().stalemateDuelSeconds = 31);
        band(c, RoundMoments.STALEMATE, false);
        world.getServer().runOnServer(server -> GameManager.getInstance().getConfig().stalemateDuelSeconds = 0);

        teleport(world, "Ace", Level.NETHER);
        band(c, RoundMoments.NETHER, false);

        world.getServer().runOnServer(server ->
                GameManager.getInstance().onEndPortalOpened(player(server), player(server).blockPosition().offset(6, 0, 0)));
        band(c, RoundMoments.END_PORTAL, false);

        teleport(world, "Ace", Level.END);
        band(c, RoundMoments.END, true);
        require(c, "a runner in the End asks for the finale", client -> RoundMusic.wanted() == MusicDirector.Scene.FINALE);

        kill(world, "Ace");
        band(c, RoundMoments.RUNNER_OUT, true);
        kill(world, "Pal");
        band(c, RoundMoments.LAST_RUNNER, true);
        require(c, "the finale outlasts the last runner's quieter stretch", client -> RoundMusic.wanted() == MusicDirector.Scene.FINALE);

        List<String> expected = List.of(RoundMoments.END_PORTAL, RoundMoments.LATE_GAME, RoundMoments.STALEMATE, RoundMoments.NETHER,
                RoundMoments.END_PORTAL, RoundMoments.END, RoundMoments.RUNNER_OUT, RoundMoments.LAST_RUNNER);
        require(c, "every moment showed once, in order: " + expected, client -> MomentBanner.shown().equals(expected));
        world.getServer().runOnServer(server -> check(GameManager.getInstance().getState() == GameState.RUNNING,
                "The round goes on with the last runner"));
    }

    /** The respawn band comes in over a moment on screen (the client side of a death, as the debug page plays it). */
    private static void yields(ClientGameTestContext c) {
        c.runOnClient(client -> MomentBanner.push(RoundMoments.NETHER, ""));
        waitFor(c, "the nether band", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 20);
        c.runOnClient(client -> {
            MomentBanner.seek(300);
            DeathWaitOverlay.update(true, 20, "", "");
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 1,
                "A moment that had just come in gives way to the respawn band and waits: showing '" + MomentBanner.showing()
                        + "', waiting " + MomentBanner.waiting()));
        c.waitTicks(10);
        c.takeScreenshot("moments-yield-respawn");
        c.runOnClient(client -> DeathWaitOverlay.update(false, 0, "", ""));
        waitFor(c, "the moment to show again after the revive", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 60);
        c.runOnClient(client -> MomentBanner.seek(100_000));
        waitFor(c, "the band to be gone", client -> MomentBanner.showing().isEmpty(), 10);

        c.runOnClient(client -> MomentBanner.push(RoundMoments.END_PORTAL, ""));
        waitFor(c, "the end portal band", client -> RoundMoments.END_PORTAL.equals(MomentBanner.showing()), 20);
        c.runOnClient(client -> {
            MomentBanner.seek(2000);
            DeathWaitOverlay.update(true, 20, "", "");
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 0,
                "A moment mostly seen gives way to the respawn band for good: showing '" + MomentBanner.showing()
                        + "', waiting " + MomentBanner.waiting()));
        c.runOnClient(client -> DeathWaitOverlay.update(false, 0, "", ""));
        c.waitTicks(30);
        c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 0,
                "Nothing comes back after the revive: showing '" + MomentBanner.showing() + "'"));

        c.runOnClient(client -> {
            DeathWaitOverlay.update(true, 20, "", "");
            DuelHud.receive(new HunterWildcardPackets.DuelPayload(1, "Hunter", "Runner", 100, 1200, "",
                    UUID.randomUUID(), UUID.randomUUID()));
        });
        c.waitTicks(10);
        c.runOnClient(client -> check(!GameHud.layoutBoxes().containsKey("duel_band"),
                "A duel's countdown stays out of the death band: " + GameHud.layoutBoxes().keySet()));
        c.takeScreenshot("moments-duel-respawn");
        c.runOnClient(client -> DeathWaitOverlay.update(false, 0, "", ""));
        waitFor(c, "the duel's countdown after the revive", client -> GameHud.layoutBoxes().containsKey("duel_band"), 40);
        c.runOnClient(client -> DuelHud.reset());
    }

    /**
     * Waits for the band of {@code kind}, screenshots it once its title and line are in, checks its punch of the world,
     * and closes it.
     */
    private static void band(ClientGameTestContext c, String kind, boolean heavy) {
        waitFor(c, "the " + kind + " band", client -> kind.equals(MomentBanner.showing()), 200);
        c.runOnClient(client -> MomentBanner.seek(900));
        c.waitTicks(2);
        c.takeScreenshot("moments-" + kind);
        c.runOnClient(client -> {
            long t0 = Ui.now();
            MomentBanner.seek(0);
            float[] hit = ScreenFx.at(t0 + 5);
            if (heavy) {
                check(hit[ScreenFx.PUNCH] > 0.5F, kind + " punches the world in: " + hit[ScreenFx.PUNCH]);
                check(hit[ScreenFx.WHITE] == 0.0F && hit[ScreenFx.SWAP_RB] == 0.0F, kind + " has no white flash and no colour swap");
            } else {
                check(quiet(hit), kind + " leaves the world alone");
            }
            check(quiet(ScreenFx.at(t0 + 600)), kind + ": the punch is over within 0.6 s");
            MomentBanner.seek(100_000);
        });
        waitFor(c, "the " + kind + " band to close", client -> !kind.equals(MomentBanner.showing()), 10);
    }

    private static void teleport(TestSingleplayerContext world, String name, ResourceKey<Level> dimension) {
        world.getServer().runOnServer(server -> {
            ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
            ServerLevel level = server.getLevel(dimension);
            bot.teleportTo(level, 0.5, 120.0, 0.5, Set.of(), 0.0F, 0.0F, false);
            TestBots.loaded(bot);
        });
    }

    private static void place(MinecraftServer server, String name, Vec3 pos) {
        ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
        bot.teleportTo(server.overworld(), pos.x, pos.y, pos.z, Set.of(), 0.0F, 0.0F, false);
    }

    private static void kill(TestSingleplayerContext world, String name) {
        world.getServer().runOnServer(server -> {
            ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
            TestBots.loaded(bot);
            bot.kill((ServerLevel) bot.level());
            check(!bot.isAlive(), name + " is killed");
        });
    }

    // ---------------------------------------------------------------- helpers

    /** Nothing of the post effect is on. */
    private static boolean quiet(float[] values) {
        for (float value : values) {
            if (Math.abs(value) > 0.002F) {
                return false;
            }
        }
        return true;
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

    /**
     * The client side of a fight, played through the reports the server would send: the deck of this round has no
     * encounter card, so the server starts none of its own.
     */
    private static void encounterYields(ClientGameTestContext c) {
        String card = WildcardIds.WEAPON_OVERHEAT;
        c.runOnClient(client -> {
            String self = client.player.getGameProfile().name();
            EncounterClient.accept(fight(1, card, List.of("Rival"), List.of(self, "Pal")));
            MomentBanner.push(RoundMoments.NETHER, "");
        });
        c.waitTicks(3);
        c.runOnClient(client -> {
            int[] strip = GameHud.layoutBoxes().get("encounter");
            int[] reveal = GameHud.layoutBoxes().get("encounter_reveal");
            check(strip != null && reveal != null && reveal[1] >= strip[1] + strip[3],
                    "The encounter card's reveal runs below the strip: " + box(strip) + " " + box(reveal));
            check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 1,
                    "A moment waits for the encounter card's reveal: showing '" + MomentBanner.showing() + "', waiting "
                            + MomentBanner.waiting());
        });
        waitFor(c, "the moment after the encounter card's reveal", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 60);
        c.waitTicks(12);
        c.runOnClient(client -> {
            int[] strip = GameHud.layoutBoxes().get("encounter");
            int[] moment = GameHud.layoutBoxes().get("moment");
            check(strip != null && moment != null && moment[1] >= strip[1] + strip[3],
                    "A moment during a fight shows below the encounter strip: " + box(strip) + " " + box(moment));
        });
        c.takeScreenshot("moments-encounter-strip");

        // A new fight's reveal comes in over a moment that had just come in: the moment folds and shows again later.
        c.runOnClient(client -> MomentBanner.seek(300));
        c.runOnClient(client -> {
            String self = client.player.getGameProfile().name();
            EncounterClient.accept(fight(2, card, List.of("Rival"), List.of(self)));
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(MomentBanner.showing().isEmpty() && MomentBanner.waiting() == 1
                        && GameHud.layoutBoxes().containsKey("encounter_reveal"),
                "A moment gives way to an encounter card's reveal and waits: showing '" + MomentBanner.showing()
                        + "', waiting " + MomentBanner.waiting()));
        c.waitTicks(10);
        c.takeScreenshot("moments-encounter-reveal");
        waitFor(c, "the moment to show again after the reveal", client -> RoundMoments.NETHER.equals(MomentBanner.showing()), 60);
        c.runOnClient(client -> MomentBanner.seek(100_000));
        waitFor(c, "the band to be gone", client -> MomentBanner.showing().isEmpty(), 10);

        // A fight that reaches the player while the respawn band shows: the reveal is left out, now and after the revive.
        c.runOnClient(client -> {
            DeathWaitOverlay.update(true, 20, "", "");
            String self = client.player.getGameProfile().name();
            EncounterClient.accept(fight(3, card, List.of("Rival"), List.of(self)));
        });
        c.waitTicks(10);
        c.runOnClient(client -> check(!GameHud.layoutBoxes().containsKey("encounter_reveal"),
                "An encounter card's reveal stays out of the death band: " + GameHud.layoutBoxes().keySet()));
        c.takeScreenshot("moments-encounter-respawn");
        c.runOnClient(client -> DeathWaitOverlay.update(false, 0, "", ""));
        c.waitTicks(10);
        c.runOnClient(client -> check(!GameHud.layoutBoxes().containsKey("encounter_reveal")
                        && GameHud.layoutBoxes().containsKey("encounter"),
                "The left-out reveal is not shown after the revive, the strip is: " + GameHud.layoutBoxes().keySet()));
        c.runOnClient(client -> {
            EncounterClient.accept(new EncounterPayload(3, "", false, 0, 0, List.of(), List.of(), EncounterPayload.STOPPED));
            EncounterClient.reset();
        });
    }

    /** A band in a small window, where the left column reaches into the band's height. */
    private static void narrow(ClientGameTestContext c) {
        for (int width : new int[]{1280, 960}) {
            c.getInput().resizeWindow(width, 720);
            c.waitTicks(5);
            c.runOnClient(client -> MomentBanner.push(RoundMoments.LATE_GAME, HunterWildcardText.spec("hud.moment.late_game.line")));
            waitFor(c, "the band in a " + width + " pixel wide window", client -> RoundMoments.LATE_GAME.equals(MomentBanner.showing()), 40);
            c.runOnClient(client -> MomentBanner.seek(900));
            c.waitTicks(2);
            c.runOnClient(client -> {
                int[] moment = GameHud.layoutBoxes().get("moment");
                check(moment != null && GameHud.layoutBoxes().containsKey("status"),
                        "The band and the status card show in a " + width + " pixel wide window: " + GameHud.layoutBoxes().keySet());
                for (String key : List.of("card", "meters", "status")) {
                    int[] panel = GameHud.layoutBoxes().get(key);
                    check(panel == null || !overlap(panel, moment), "In a " + width + " pixel wide window the band keeps clear of the "
                            + key + ": " + box(panel) + " " + box(moment));
                }
            });
            c.takeScreenshot("moments-narrow-" + width);
            c.runOnClient(client -> MomentBanner.seek(100_000));
            waitFor(c, "the band to be gone", client -> MomentBanner.showing().isEmpty(), 10);
        }
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(5);
    }

    private static boolean overlap(int[] a, int[] b) {
        return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
    }

    /**
     * The round stops while a card's reveal and an encounter card's reveal are on screen, the draw and the fight as the
     * server reports them. The server ends a running fight before the round's status goes out, so its report comes first.
     */
    private static void stopClears(ClientGameTestContext c, TestSingleplayerContext world) {
        // The revive of the checks before folds away first: a reveal that comes while it shows is left out.
        c.waitTicks(30);
        c.runOnClient(client -> {
            WildcardDrawOverlay.start(WildcardIds.HARVEST);
            String self = client.player.getGameProfile().name();
            EncounterClient.accept(fight(4, WildcardIds.WEAPON_OVERHEAT, List.of("Rival"), List.of(self)));
        });
        c.waitTicks(3);
        c.runOnClient(client -> check(GameHud.layoutBoxes().containsKey("reveal") && GameHud.layoutBoxes().containsKey("encounter_reveal"),
                "Both reveals are on screen before the stop: " + GameHud.layoutBoxes().keySet()));
        c.runOnClient(client -> EncounterClient.accept(new EncounterPayload(4, "", false, 0, 0, List.of(), List.of(),
                EncounterPayload.STOPPED)));
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().stop(server.createCommandSourceStack());
            // As /hw stop does: a waiting server sends no status on its own.
            HunterWildcardPackets.syncAll(server);
        });
        waitFor(c, "the round to stop on the client", client -> ClientGameStatus.latest() != null
                && ClientGameStatus.latest().gameState() != GameState.RUNNING, 40);
        c.waitTicks(3);
        c.runOnClient(client -> {
            Set<String> boxes = GameHud.layoutBoxes().keySet();
            check(!boxes.contains("reveal") && !boxes.contains("encounter_reveal") && !boxes.contains("encounter"),
                    "No reveal and no fight's plate stay on screen once the round stops: " + boxes);
        });
        c.takeScreenshot("moments-stop-clears");
        waitFor(c, "the card to fold away with the round", client -> !GameHud.layoutBoxes().containsKey("card"), 40);
    }

    private static EncounterPayload fight(int serial, String card, List<String> hunters, List<String> runners) {
        return new EncounterPayload(serial, card, true, 400, 400, hunters, runners, EncounterPayload.RUNNING);
    }

    private static String box(int[] box) {
        return box == null ? "none" : java.util.Arrays.toString(box);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static void waitFor(ClientGameTestContext c, String what, Predicate<Minecraft> condition, int maxTicks) {
        for (int i = 0; i <= maxTicks; i++) {
            if (c.computeOnClient(condition::test)) {
                return;
            }
            c.waitTick();
        }
        throw new AssertionError("Moments: timed out after " + maxTicks + " ticks waiting for " + what);
    }

    private static void require(ClientGameTestContext c, String what, Predicate<Minecraft> check) {
        if (!c.computeOnClient(check::test)) {
            throw new AssertionError("Moments: " + what);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
