package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.block.RiftGate;
import com.xiaoming.hunterwildcard.client.WorldTiltClient;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.rules.PortalRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Screenshots and checks for the new visuals: the rift gate of the Portals wildcard, the glowing supply chest with
 * its HUD card, the World Tilt camera at the pitch limit, and the mod's own world effects ({@link WorldFxShots}).
 * Card cues must reach only their player ({@link CueSoundAssertions}).
 */
public final class VisualEffectsClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_SHOP_TEST_ONLY", "HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY", "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_CONSOLE_TEST_ONLY", "HW_DUEL_TEST_ONLY", "HW_RULES_TEST_ONLY", "HW_CARDS_TEST_ONLY")) {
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
            riftGate(c, world);
            supplyDrop(c, world);
            tiltPitchLimit(c, world);
        }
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
