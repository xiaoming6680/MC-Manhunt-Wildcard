package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.HudLayout;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.shop.ShopEffects;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The hunter's tracking target on the compass rail, with the tracking compass kept in the backpack instead of the
 * hotbar: the runner's face in the runner's direction, without name or distance; a target behind the hunter at the rail's end; the chosen runner
 * and the fallback to the nearest one when the chosen runner leaves; nothing but a chip when there is no runner to
 * track and when the runner is in another dimension; the exit marker of the Rift Tracker; a Decoy marked as the runner;
 * the anonymous name during "Who are you?"; no target but static and a chip with the time left during 「静默」;
 * nothing while the hunter is a spectator. On the server: a full backpack gets
 * one compass at the hunter's feet, not one per update; with no runner to track the compass forgets the last target.
 * Screenshots in Chinese, named
 * {@code track-*}.
 */
public final class TrackRailClientGameTest implements FabricClientGameTest {
    private static final String COMPASS_TAG = "hunterwildcard_compass";
    private static final String KEY = "hunterwildcard.item.tracking_compass.";
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_TRACK_TEST_ONLY")) {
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
            setLanguage(c, "zh_cn");
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            AtomicReference<ServerPlayer> runnerA = new AtomicReference<>();
            AtomicReference<ServerPlayer> runnerB = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                manager.applyConfig(testConfig());
                ServerPlayer hunter = server.getPlayerList().getPlayers().getFirst();
                clientId = hunter.getUUID();
                hunter.setGameMode(GameType.SURVIVAL);
                manager.join(hunter, PlayerRole.HUNTER);
                runnerA.set(TestBots.add(server, "Runner_A", PlayerRole.RUNNER, hunter.position().add(20, 0, 40)));
                runnerB.set(TestBots.add(server, "Runner_B", PlayerRole.RUNNER, hunter.position().add(-60, 0, 0)));
                manager.start(server.createCommandSourceStack());
            });
            TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "the round to run");
            AtomicReference<BlockPos> base = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                ServerPlayer hunter = player(server);
                BlockPos at = hunter.blockPosition();
                base.set(at);
                // Facing south; runner A ahead on the left (east), runner B to the right (west), off the rail.
                hunter.teleportTo(server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
                place(server.overworld(), runnerA.get(), at.offset(20, 0, 40));
                place(server.overworld(), runnerB.get(), at.offset(-60, 0, 0));
                backpackCompass(hunter);
            });
            c.runOnClient(client -> client.player.getInventory().setSelectedSlot(8));
            c.waitTicks(2);
            c.runOnClient(client -> {
                Inventory inventory = client.player.getInventory();
                int slot = compassSlot(inventory);
                check(slot >= 9 && slot < 36, "The tracking compass is in the backpack, not the hotbar: slot " + slot);
                check(!isTrackingCompass(client.player.getMainHandItem()), "The hunter does not hold the compass");
            });

            ahead(c, base.get());
            reachGoal(c, world, base.get());
            fullBackpack(c, world);
            noTarget(c, world, runnerA.get(), runnerB.get());
            named(c, world, runnerA.get(), runnerB.get());
            elsewhere(c, world, runnerA.get());
            exit(c, world, base.get());
            decoy(c, world, runnerA.get(), base.get());
            anonymous(c, world);
            silenced(c, world);
            hunterSpectating(c, world);

            world.getServer().runOnServer(server -> {
                GameManager manager = GameManager.getInstance();
                manager.stop(server.createCommandSourceStack());
                TestBots.remove(server, runnerA.get());
                manager.leave(player(server));
                manager.getShopEffects().reset();
            });
            c.waitTicks(5);
        }
        setLanguage(c, "en_us");
    }

    /** The compass target ahead: an icon on the rail where the runner is. */
    private static void ahead(ClientGameTestContext c, BlockPos base) {
        c.waitFor(client -> GameHud.trackMark() != null, 60);
        c.waitTicks(10);
        c.runOnClient(client -> {
            GameHud.TrackMark mark = GameHud.trackMark();
            check("target".equals(mark.mode()) && !mark.edge(), "The runner ahead is on the rail: " + mark);
            int expected = expectedX(client, base.offset(20, 0, 40));
            check(Math.abs(mark.x() - expected) <= 3, "The icon is at the runner's bearing: " + mark.x() + " vs " + expected);
        });
    }

    /**
     * A reach-location goal: the hunter's objective panel shows the nearest runner's distance to the target point as the
     * server counts it, not the hunter's own (runner A is 50 blocks from the target, the hunter about 92).
     */
    private static void reachGoal(ClientGameTestContext c, TestSingleplayerContext world, BlockPos base) {
        AtomicReference<ModConfig> saved = new AtomicReference<>();
        AtomicReference<Integer> nearest = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ModConfig config = GameManager.getInstance().getConfig();
            ModConfig copy = new ModConfig();
            copy.copyFrom(config);
            saved.set(copy);
            config.runnerVictoryType = "REACH_LOCATION";
            config.targetDimension = Level.OVERWORLD.identifier().toString();
            config.targetX = base.getX() + 20;
            config.targetY = base.getY();
            config.targetZ = base.getZ() + 90;
            config.targetRadius = 3;
            double best = Double.MAX_VALUE;
            for (ServerPlayer runner : context(server).getRunners()) {
                best = Math.min(best, runner.distanceToSqr(config.targetX, config.targetY, config.targetZ));
            }
            nearest.set((int) Math.ceil(Math.sqrt(best)));
            com.xiaoming.hunterwildcard.network.HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(20);
        String expected = I18n.get("hunterwildcard.hud.objective.reach_closest", nearest.get());
        c.runOnClient(client -> {
            String shown = com.xiaoming.hunterwildcard.client.hud.GameStatusHud.runnerRow();
            check(expected.equals(shown), "The hunter's panel shows the nearest runner's distance to the target: "
                    + shown + " vs " + expected);
        });
        shot(c, "track-reach-goal");
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().getConfig().copyFrom(saved.get());
            com.xiaoming.hunterwildcard.network.HunterWildcardPackets.syncAll(server);
            com.xiaoming.hunterwildcard.network.HunterWildcardPackets.sendObjectiveStatus(server, false, "", "");
        });
        c.waitTicks(5);
    }

    /**
     * A full backpack: the server gives the compass back at the hunter's feet once, not once per update, so compasses
     * do not pile up; once there is room the compass is back in the backpack and none is left on the ground.
     */
    private static void fullBackpack(ClientGameTestContext c, TestSingleplayerContext world) {
        ItemStack[] saved = new ItemStack[36];
        world.getServer().runOnServer(server -> {
            Inventory inventory = player(server).getInventory();
            for (int slot = 0; slot < saved.length; slot++) {
                saved[slot] = inventory.getItem(slot).copy();
                inventory.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
            }
        });
        // compassUpdateSeconds is 1: five updates.
        c.waitTicks(110);
        world.getServer().runOnServer(server -> {
            List<ItemEntity> dropped = droppedCompasses(player(server));
            check(dropped.size() == 1, "A full backpack gets one compass at the hunter's feet, not one per update: " + dropped.size());
            player(server).getInventory().setItem(27, ItemStack.EMPTY);
        });
        TestWait.untilServer(c, world, server -> compassSlot(player(server).getInventory()) == 27, 60, "the compass back in the backpack");
        c.waitTicks(5);
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = player(server);
            List<ItemEntity> dropped = droppedCompasses(hunter);
            check(dropped.isEmpty(), "With the compass back in the backpack none is left on the ground: " + dropped.size());
            for (int slot = 0; slot < saved.length; slot++) {
                if (slot != 27) {
                    hunter.getInventory().setItem(slot, saved[slot]);
                }
            }
        });
        waitTarget(c, "Runner_A");
    }

    private static List<ItemEntity> droppedCompasses(ServerPlayer hunter) {
        return hunter.level().getEntitiesOfClass(ItemEntity.class, hunter.getBoundingBox().inflate(16), e -> isTrackingCompass(e.getItem()));
    }

    /** Every runner waiting to respawn: the compass has no target, so the rail shows none either. */
    private static void noTarget(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerA, ServerPlayer runnerB) {
        world.getServer().runOnServer(server -> {
            runnerA.setGameMode(GameType.SPECTATOR);
            runnerB.setGameMode(GameType.SPECTATOR);
        });
        TestWait.untilServer(c, world, server -> compassKey(player(server)).equals(KEY + "no_target"), 60, "the compass to have no target");
        world.getServer().runOnServer(server -> {
            Inventory inventory = player(server).getInventory();
            LodestoneTracker tracker = inventory.getItem(compassSlot(inventory)).get(DataComponents.LODESTONE_TRACKER);
            check(tracker != null && tracker.target().isEmpty(),
                    "With no runner to track the compass forgets the last target and spins: " + tracker);
        });
        c.waitTicks(5);
        c.runOnClient(client -> check(GameHud.trackMark() == null, "No target, no icon on the rail: " + GameHud.trackMark()));
        c.runOnClient(client -> check(GameHud.chips().contains("track_none"), "A chip says there is no runner to track: " + GameHud.chips()));
        shot(c, "track-none");
        world.getServer().runOnServer(server -> {
            runnerA.setGameMode(GameType.SURVIVAL);
            runnerB.setGameMode(GameType.SURVIVAL);
        });
    }

    /**
     * The icon is the runner's face, with no name or distance beside it; no chip names the target either. Choosing
     * runner B puts B at the rail's right end; when B leaves the server the compass goes back to the nearest runner, A.
     */
    private static void named(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerA,
                              ServerPlayer runnerB) {
        waitTarget(c, "Runner_A");
        c.waitTicks(10);
        c.runOnClient(client -> {
            check(!GameHud.chips().contains("track"), "No chip repeats the target: " + GameHud.chips());
        });
        shot(c, "track-ahead");
        world.getServer().runOnServer(server -> GameManager.getInstance().selectCompassTarget(player(server), runnerB.getUUID()));
        waitTarget(c, "Runner_B");
        c.waitTicks(10);
        c.runOnClient(client -> {
            GameHud.TrackMark mark = GameHud.trackMark();
            check(mark.edge() && mark.x() > gw(client) / 2, "Runner B, west of a hunter facing south, sits at the right end: " + mark);
        });
        shot(c, "track-edge");
        world.getServer().runOnServer(server -> TestBots.remove(server, runnerB));
        waitTarget(c, "Runner_A");
    }

    /** The chosen runner in the Nether: no icon (the compass only spins), a chip says where the runner is. */
    private static void elsewhere(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerA) {
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().selectCompassTarget(player(server), runnerA.getUUID());
            runnerA.teleportTo(server.getLevel(Level.NETHER), 0.5, 100, 0.5, Set.of(), 0.0F, 0.0F, false);
        });
        TestWait.untilServer(c, world, server -> compassKey(player(server)).equals(KEY + "targeting_other_dimension"), 60,
                "the compass to name the other dimension");
        c.waitTicks(5);
        c.runOnClient(client -> {
            check(GameHud.trackMark() == null, "A runner in another dimension has no icon: " + GameHud.trackMark());
            check(GameHud.chips().contains("track_elsewhere"), "A chip says the runner is in another dimension: " + GameHud.chips());
        });
        shot(c, "track-elsewhere");
    }

    /** With a Rift Tracker the rail marks where the runner left this dimension, not the runner. */
    private static void exit(ClientGameTestContext c, TestSingleplayerContext world, BlockPos base) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.getPointsManager().setPoints(player(server), 100);
            var purchase = manager.buy(player(server), "rift_tracker");
            check(purchase.success() && manager.getShopEffects().riftTrackerActive(), "The Rift Tracker works: " + purchase.message());
        });
        TestWait.untilServer(c, world, server -> compassKey(player(server)).equals(KEY + "targeting_portal"), 60,
                "the compass to point at where the runner left");
        c.waitFor(client -> GameHud.trackMark() != null, 20);
        c.waitTicks(10);
        c.runOnClient(client -> {
            GameHud.TrackMark mark = GameHud.trackMark();
            check("exit".equals(mark.mode()) && !mark.edge(), "The exit is marked as an exit: " + mark);
            check(Math.abs(mark.x() - expectedX(client, base.offset(20, 0, 40))) <= 3, "The exit icon is where the runner left: " + mark);
            check(GameHud.chips().contains("track_exit"), "A chip says the icon is where the runner left: " + GameHud.chips());
        });
        shot(c, "track-exit");
    }

    /**
     * A runner's Decoy: the rail marks the runner where the Decoy stands, as the compass does, with nothing that gives
     * the Decoy away; the runner itself has moved to the other side of the rail.
     */
    private static void decoy(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer runnerA, BlockPos base) {
        BlockPos decoy = base.offset(20, 0, 40);
        BlockPos moved = base.offset(-20, 0, 40);
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            place(server.overworld(), runnerA, decoy);
            manager.getPointsManager().setPoints(runnerA, 100);
            var purchase = manager.buy(runnerA, "decoy");
            check(purchase.success(), "Runner_A buys a Decoy: " + purchase.message());
            ItemStack stack = ItemStack.EMPTY;
            for (int slot = 0; slot < runnerA.getInventory().getContainerSize(); slot++) {
                if (runnerA.getInventory().getItem(slot).is(ShopItems.DECOY)) {
                    stack = runnerA.getInventory().getItem(slot);
                }
            }
            check(manager.useShopItem(runnerA, stack) == ShopEffects.Outcome.DONE, "The Decoy works");
            place(server.overworld(), runnerA, moved);
        });
        c.waitFor(client -> GameHud.trackMark() != null && Math.abs(GameHud.trackMark().x() - expectedX(client, decoy)) <= 3, 60);
        c.waitTicks(10);
        c.runOnClient(client -> {
            GameHud.TrackMark mark = GameHud.trackMark();
            check("target".equals(mark.mode()) && "Runner_A".equals(mark.name()), "The Decoy is marked as the runner: " + mark);
            check(Math.abs(mark.x() - expectedX(client, moved)) > 20, "The rail does not give the runner's real bearing away: " + mark);
        });
        shot(c, "track-decoy");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.getShopEffects().reset();
            place(server.overworld(), runnerA, decoy);
            manager.getCompassTracker().refreshSoon();
        });
        waitTarget(c, "Runner_A");
    }

    /** "Who are you?": the rail names the target as the compass does, anonymously. */
    private static void anonymous(ClientGameTestContext c, TestSingleplayerContext world) {
        WildcardHudClientGameTest.testWildcard(world, WildcardIds.WHO_ARE_YOU);
        AtomicReference<String> anonymous = new AtomicReference<>();
        c.runOnClient(client -> anonymous.set(I18n.get("hunterwildcard.common.anonymous_player")));
        waitTarget(c, anonymous.get());
        c.waitTicks(10);
        shot(c, "track-anonymous");
        WildcardHudClientGameTest.stopWildcard(world);
        waitTarget(c, "Runner_A");
    }

    /** During 「静默」 the rail shows no target, static runs over it and a chip gives the time left; the target returns after. */
    private static void silenced(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> GameManager.getInstance().getCompassTracker().silence(server, 20 * 20));
        c.waitFor(client -> GameHud.chips().contains("silence") && GameHud.trackMark() == null, 100);
        c.waitTicks(10);
        shot(c, "track-silenced");
        world.getServer().runOnServer(server -> GameManager.getInstance().getCompassTracker().endSilence());
        waitTarget(c, "Runner_A");
        c.runOnClient(client -> check(!GameHud.chips().contains("silence"),
                "The silence chip goes once the silence ends: " + GameHud.chips()));
    }

    /** A hunter waiting to respawn watches as a spectator; the compass is not updated then, so the rail shows nothing. */
    private static void hunterSpectating(ClientGameTestContext c, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).setGameMode(GameType.SPECTATOR));
        c.waitFor(client -> client.player.isSpectator(), 40);
        c.waitTicks(5);
        c.runOnClient(client -> {
            check(GameHud.trackMark() == null, "A spectating hunter sees no target: " + GameHud.trackMark());
            check(GameHud.chips().stream().noneMatch(k -> k.startsWith("track") || k.equals("silence")),
                    "A spectating hunter sees no tracking chip: " + GameHud.chips());
        });
        world.getServer().runOnServer(server -> player(server).setGameMode(GameType.SURVIVAL));
        c.waitFor(client -> !client.player.isSpectator(), 40);
    }

    // ---------------------------------------------------------------- helpers

    private static ModConfig testConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        config.compassUpdateSeconds = 1;
        // No card comes by itself; "Who are you?" is started by hand.
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 3000;
        config.wildcardDurationMode = "FIXED";
        config.wildcardDurationSeconds = 600;
        WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, id.equals(WildcardIds.WHO_ARE_YOU)));
        return config;
    }

    private static GameContext context(MinecraftServer server) {
        GameManager manager = GameManager.getInstance();
        return new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(5));
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static void place(net.minecraft.server.level.ServerLevel level, ServerPlayer bot, BlockPos pos) {
        bot.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
    }

    /** Moves the tracking compass from the hotbar into the backpack. */
    private static void backpackCompass(ServerPlayer hunter) {
        Inventory inventory = hunter.getInventory();
        int slot = compassSlot(inventory);
        check(slot >= 0, "The hunter has a tracking compass");
        if (slot < 9) {
            ItemStack compass = inventory.getItem(slot);
            inventory.setItem(slot, inventory.getItem(27));
            inventory.setItem(27, compass);
        }
    }

    private static int compassSlot(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isTrackingCompass(inventory.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean isTrackingCompass(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return stack.is(Items.COMPASS) && data != null && data.copyTag().getBooleanOr(COMPASS_TAG, false);
    }

    /** The key of the compass name's target line ("tracking compass" followed by it). */
    private static String compassKey(ServerPlayer hunter) {
        int slot = compassSlot(hunter.getInventory());
        if (slot < 0) {
            return "";
        }
        Component name = hunter.getInventory().getItem(slot).get(DataComponents.ITEM_NAME);
        Component line = name == null || name.getSiblings().isEmpty() ? name : name.getSiblings().getLast();
        return line != null && line.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    /** Waits until the rail's tracking mark stands for {@code name}. */
    private static void waitTarget(ClientGameTestContext c, String name) {
        c.waitFor(client -> GameHud.trackMark() != null && name.equals(GameHud.trackMark().name()), 100);
    }

    private static int gw(Minecraft client) {
        return (int) (client.getWindow().getGuiScaledWidth() / HudLayout.scale());
    }

    /** Where the rail puts a block's bearing, in HUD pixels: the rail spans 160° over its width. */
    private static int expectedX(Minecraft client, BlockPos pos) {
        Vec3 eye = client.player.position();
        double bearing = Math.toDegrees(Math.atan2(-(pos.getX() + 0.5 - eye.x), pos.getZ() + 0.5 - eye.z));
        double rel = ((bearing - client.player.getYRot()) % 360.0 + 540.0) % 360.0 - 180.0;
        int gw = gw(client);
        float rail = Math.round(Math.clamp(gw * 0.42F, 140.0F, 220.0F));
        return Math.round((float) (gw / 2 + rel * rail / 160.0F));
    }

    /** Vanilla toasts (new recipes) sit over the rail's right end; clear them before each screenshot. */
    private static void shot(ClientGameTestContext c, String name) {
        c.runOnClient(client -> client.getToastManager().clear());
        c.waitTicks(2);
        c.takeScreenshot(name);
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
