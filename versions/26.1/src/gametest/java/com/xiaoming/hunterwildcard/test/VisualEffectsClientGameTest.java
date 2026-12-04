package com.xiaoming.hunterwildcard.test;

import com.mojang.authlib.GameProfile;
import com.xiaoming.hunterwildcard.block.RiftGate;
import com.xiaoming.hunterwildcard.client.WorldTiltClient;
import com.xiaoming.hunterwildcard.client.render.BoundaryFenceClient;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.rules.PortalRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Screenshots and checks for the new visuals: the hunters' preparation fence, the rift gate of the Portals wildcard,
 * the glowing supply chest with its HUD card, the World Tilt camera at the pitch limit, and the mod's own world
 * effects ({@link WorldFxShots}). Card cues must reach only their player ({@link CueSoundAssertions}).
 */
public final class VisualEffectsClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_SHOP_TEST_ONLY", "HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY", "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_CONSOLE_TEST_ONLY", "HW_DUEL_TEST_ONLY", "HW_RULES_TEST_ONLY", "HW_CARDS_TEST_ONLY", "HW_DEBUG_TEST_ONLY", "HW_INTRO_TEST_ONLY", "HW_TRACK_TEST_ONLY")) {
            if ("1".equals(System.getenv(only))) return;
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
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("gamerule advance_time false");
            c.waitTicks(10);

            world.getServer().runOnServer(CueSoundAssertions::run);
            WorldFxShots.run(c, world);
            boundaryFence(c, world);
            riftGate(c, world);
            supplyDrop(c, world);
            tiltPitchLimit(c, world);
        }
    }

    /**
     * The preparation boundary of a hunter drawn as a fence: it rises when the countdown starts, stands on the ground,
     * reacts when the hunter comes close, sends a pulse round the ring when they touch the edge (the server still pulls
     * them back) and sinks when the countdown ends. A second roster entry meets the normal start requirement.
     */
    private static void boundaryFence(ClientGameTestContext c, TestSingleplayerContext world) {
        int radius = 20;
        AtomicReference<double[]> center = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ModConfig config = new ModConfig();
            config.preparingSeconds = 300;
            config.hunterPrepareBoundaryEnabled = true;
            config.hunterPrepareBoundaryRadius = radius;
            manager.applyConfig(config);
            ServerPlayer player = player(server);
            manager.join(player, PlayerRole.HUNTER);
            ServerPlayer opponent = new ServerPlayer(server, server.overworld(),
                    new GameProfile(UUID.randomUUID(), "FenceTest"), ClientInformation.createDefault());
            manager.getTeamManager().join(opponent, PlayerRole.RUNNER);
            // Uneven ground on the ring ahead: a mound three blocks high on the left and a pool on the right, so the
            // posts must follow it; the line straight ahead stays clear for the near-edge and touch screenshots.
            BlockPos feet = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(radius - 2, 0, -11), feet.offset(radius + 2, 2, -6))) {
                player.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(radius - 3, -1, 4), feet.offset(radius + 3, -1, 9))) {
                player.level().setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
            face(player, player.getX(), player.getY(), player.getZ(), -90, 8);
            manager.start(server.createCommandSourceStack());
            check(manager.getState() == GameState.PREPARING, "The round waits in preparation");
            center.set(new double[]{player.getX(), player.getY(), player.getZ()});
        });
        c.waitTicks(2);
        c.takeScreenshot("fence-rising");
        c.waitTicks(20);
        c.runOnClient(client -> {
            List<HunterWildcardPackets.PrepareBoundary> fences = BoundaryFenceClient.standing();
            check(fences.size() == 1, "The client draws one fence: " + fences.size());
            HunterWildcardPackets.PrepareBoundary fence = fences.getFirst();
            check(fence.owner().equals(client.player.getUUID()), "The fence belongs to the hunter");
            check(fence.radius() == radius, "The fence has the boundary radius: " + fence.radius());
            check(Math.abs(fence.x() - center.get()[0]) < 0.01 && Math.abs(fence.z() - center.get()[2]) < 0.01,
                    "The fence is centred where the hunter began");
        });
        c.takeScreenshot("fence-center");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            // Hover over the centre (still inside the boundary) instead of falling during the shot.
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            double[] at = center.get();
            face(player, at[0], at[1] + 18, at[2], -90, 50);
        });
        c.waitTicks(20);
        c.takeScreenshot("fence-overview");
        AtomicReference<double[]> edge = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            double[] at = center.get();
            double x = at[0] + radius - 3;
            int y = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(at[2]));
            edge.set(new double[]{x, y, at[2]});
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
            face(player, x, y, at[2], -90, 8);
        });
        c.waitTicks(20);
        c.takeScreenshot("fence-near-edge");
        long[] before = new long[1];
        c.runOnClient(client -> before[0] = BoundaryFenceClient.lastTouch());
        // Step over the line on the client, as walking does; the server then pulls the hunter back.
        c.runOnClient(client -> client.player.setPos(center.get()[0] + radius + 0.8, edge.get()[1], edge.get()[2]));
        c.waitTicks(3);
        c.takeScreenshot("fence-touch");
        c.runOnClient(client -> check(BoundaryFenceClient.lastTouch() != before[0], "Touching the edge starts the pulse"));
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            double dx = player.getX() - center.get()[0];
            double dz = player.getZ() - center.get()[2];
            check(dx * dx + dz * dz <= radius * radius, "The server still pulls the hunter back inside");
        });
        world.getServer().runCommand("time set 18000");
        c.waitTicks(20);
        c.takeScreenshot("fence-night");
        world.getServer().runCommand("time set 6000");
        world.getServer().runOnServer(server -> GameManager.getInstance().stop(server.createCommandSourceStack()));
        c.waitTicks(3);
        c.takeScreenshot("fence-sinking");
        c.runOnClient(client -> check(BoundaryFenceClient.standing().isEmpty(), "The fence comes down when the round stops"));
        c.waitTicks(30);
        world.getServer().runOnServer(server -> {
            double[] at = center.get();
            face(player(server), at[0], at[1], at[2], 0, 0);
        });
        c.waitTicks(5);
    }

    /** A claimed gate in front of the player, seen head on and from the side (it always turns to the viewer). */
    private static void riftGate(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<BlockPos> gate = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            BlockPos feet = player.blockPosition();
            BlockPos at = feet.offset(0, 0, 4);
            for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 3, 2))) {
                player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            PortalRule.claimRift(player.level(), at);
            player.level().setBlockAndUpdate(at, RiftGate.BLOCK.defaultBlockState().setValue(RiftGate.COLOR, 1));
            face(player, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, -8);
            gate.set(at);
        });
        c.waitTicks(30);
        world.getServer().runOnServer(server -> check(player(server).level().getBlockState(gate.get()).is(RiftGate.BLOCK), "A claimed rift gate stays in place"));
        c.takeScreenshot("rift-gate-front");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            BlockPos at = gate.get();
            face(player, at.getX() + 4.5, at.getY(), at.getZ() + 0.5, 90, -8);
        });
        c.waitTicks(20);
        c.takeScreenshot("rift-gate-side");
        world.getServer().runOnServer(server -> PortalRule.releaseRift(player(server).level(), gate.get()));
        c.waitTicks(30);
        world.getServer().runOnServer(server -> check(!player(server).level().getBlockState(gate.get()).is(RiftGate.BLOCK), "An unclaimed rift gate removes itself"));
    }

    /** Announce: HUD card and beam. Land: the chest glows through a wall and the card says it has landed. */
    private static void supplyDrop(ClientGameTestContext c, TestSingleplayerContext world) {
        SupplyDropRule rule = new SupplyDropRule();
        AtomicReference<GameContext> context = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            GameManager.getInstance().join(player, PlayerRole.RUNNER);
            BlockPos feet = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-8, 0, -8), feet.offset(8, 50, 8))) {
                if (!player.level().getBlockState(pos).isAir()) player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            face(player, player.getX(), player.getY(), player.getZ(), 0, 10);
            ModConfig config = new ModConfig();
            context.set(new GameContext(server, config, GameManager.getInstance().getTeamManager(), new Random(7), List.of(player)));
            rule.onStart(context.get());
        });
        c.waitTicks(20);
        c.takeScreenshot("supply-announced");
        world.getServer().runOnServer(server -> {
            for (int i = 0; i < 20 * 20 + 1; i++) rule.onTick(context.get(), 100_000);
        });
        c.waitTicks(140);
        AtomicReference<BlockPos> chest = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            var displays = player.level().getEntitiesOfClass(Display.BlockDisplay.class, new AABB(player.blockPosition()).inflate(16), d -> d.isCurrentlyGlowing());
            check(!displays.isEmpty(), "A landed supply chest has its glowing copy");
            BlockPos at = displays.getFirst().blockPosition();
            check(player.level().getBlockState(at).is(Blocks.CHEST), "The glowing copy sits inside the chest");
            chest.set(at);
            face(player, at.getX() + 0.5, at.getY(), at.getZ() - 6.5, 0, 12);
        });
        c.waitTicks(20);
        c.takeScreenshot("supply-landed");
        world.getServer().runOnServer(server -> {
            BlockPos at = chest.get();
            for (int x = -2; x <= 2; x++) for (int y = 0; y <= 2; y++) {
                player(server).level().setBlockAndUpdate(at.offset(x, y, -3), Blocks.STONE.defaultBlockState());
            }
        });
        c.waitTicks(20);
        c.takeScreenshot("supply-glow-through-wall");
        world.getServer().runOnServer(server -> {
            rule.onStop(context.get());
            GameManager.getInstance().leave(player(server));
        });
        c.waitTicks(5);
    }

    /**
     * At the pitch limit, turning the mouse sideways must keep changing the local yaw. Before the fix the yaw was read
     * back from a look direction without any horizontal part and collapsed to 0, spinning the view and the controls.
     */
    private static void tiltPitchLimit(ClientGameTestContext c, TestSingleplayerContext world) {
        c.runOnClient(client -> {
            WorldTiltClient.reset();
            client.player.setYRot(30);
            client.player.setXRot(10);
            WorldTiltClient.set(true, 1, 1, 0);
        });
        c.waitTicks(15);
        c.runOnClient(client -> {
            WorldTiltClient.handleMouse(client.player, 0, 2000);
            check(Math.abs(WorldTiltClient.localPitch() - WorldTiltClient.PITCH_LIMIT) < 0.01F, "Local pitch stops at the limit: " + WorldTiltClient.localPitch());
            float before = WorldTiltClient.localYaw();
            WorldTiltClient.handleMouse(client.player, 100, 0);
            float after = WorldTiltClient.localYaw();
            float turned = net.minecraft.util.Mth.wrapDegrees(after - before);
            check(Math.abs(turned - 15.0F) < 0.05F, "Turning at the pitch limit keeps the local yaw: turned " + turned + " from " + before);
        });
        c.takeScreenshot("tilt-pitch-limit");
        c.runOnClient(client -> WorldTiltClient.set(false, 1, 0, 0));
        c.waitTicks(15);
        c.runOnClient(client -> WorldTiltClient.reset());
    }

    /** Teleports with an explicit view: setting the rotation on the server alone never reaches the client. */
    private static void face(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(player.level(), x, y, z, java.util.Set.of(), yaw, pitch, false);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
