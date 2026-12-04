package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.render.WorldFxClient;
import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.fx.WorldFx;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.FxBurstPayload;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The mod's own world effects on a stage in front of the camera: the three teleport styles leaving and arriving, a
 * thrown bomb's fuse ring, Last Stand's heartbeat and the reasons glowing players glow (one behind a wall). A stand-in
 * without the mod must get the old portal particles and sound instead of the effect.
 */
final class WorldFxShots {
    private WorldFxShots() {
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Vec3> home = new AtomicReference<>();
        world.getServer().runOnServer(server -> home.set(stage(player(server))));
        fallback(world, home.get());
        // The client with the mod drew that blink too; let it end before the shots.
        c.waitTicks(20);
        blinks(c, world, home.get());
        bomb(c, world, home.get());
        marks(c, world, home.get());
    }

    /** A dark floor south of the player with room above it; the player looks south over it. */
    private static Vec3 stage(ServerPlayer player) {
        ServerLevel level = player.level();
        BlockPos feet = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-9, -1, -3), feet.offset(9, 6, 16))) {
            level.setBlockAndUpdate(pos, pos.getY() < feet.getY() ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                    : Blocks.AIR.defaultBlockState());
        }
        Vec3 home = Vec3.atBottomCenterOf(feet);
        face(player, home, 0, 12);
        return home;
    }

    /** A stand-in without the mod beside a blink sees the old portal motes and hears the old sound, not the effect. */
    private static void fallback(TestSingleplayerContext world, Vec3 home) {
        world.getServer().runOnServer(server -> {
            ServerPlayer viewer = PacketRecorder.bot(server, "FxViewer", PlayerRole.RUNNER, home.add(-6.0, 0.0, 2.0));
            ServerPlayer mover = TestBots.add(server, "FxMover", PlayerRole.HUNTER, home.add(-6.0, 0.0, 6.0));
            try {
                PacketRecorder.clear(viewer);
                ServerLevel level = mover.level();
                WorldFx.blink(mover, level, home.add(-6.0, 0.0, 6.0), level, home.add(-4.0, 0.0, 8.0), FxBurstPayload.STEP);
                Set<Packet<?>> sent = PacketRecorder.sent(viewer);
                long particles = sent.stream().filter(p -> p instanceof ClientboundLevelParticlesPacket).count();
                long sounds = sent.stream().filter(p -> p instanceof ClientboundSoundPacket s
                        && s.getSound().value() == SoundEvents.ENDERMAN_TELEPORT).count();
                long effects = sent.stream().filter(p -> p instanceof ClientboundCustomPayloadPacket custom
                        && custom.payload() instanceof FxBurstPayload).count();
                check(particles == 2, "A viewer without the mod sees portal motes at both ends of a blink: " + particles);
                check(sounds == 1, "A viewer without the mod hears the teleport once, where the blink left: " + sounds);
                check(effects == 0, "A viewer without the mod is not sent the effect: " + effects);
            } finally {
                for (ServerPlayer bot : new ServerPlayer[] {viewer, mover}) {
                    TestBots.remove(server, bot);
                    GameManager.getInstance().getTeamManager().remove(bot.getUUID());
                }
            }
        });
    }

    /**
     * Left: a hunter dropped in from far away (no streak). Middle: a runner's short blink. Right: a runner and a
     * hunter trading places, their streaks crossing. Shot early (departures collapsing, streak heads flying) and
     * after the arrivals have started.
     */
    private static void blinks(ClientGameTestContext c, TestSingleplayerContext world, Vec3 home) {
        List<ServerPlayer> bots = new ArrayList<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer dropped = TestBots.add(server, "FxDropped", PlayerRole.HUNTER, home.add(-5.0, 0.0, 9.0));
            ServerPlayer stepper = TestBots.add(server, "FxStepper", PlayerRole.RUNNER, home.add(0.5, 0.0, 9.5));
            ServerPlayer runner = TestBots.add(server, "FxShiftA", PlayerRole.RUNNER, home.add(6.0, 0.0, 10.0));
            ServerPlayer hunter = TestBots.add(server, "FxShiftB", PlayerRole.HUNTER, home.add(3.5, 0.0, 7.0));
            bots.addAll(List.of(dropped, stepper, runner, hunter));
            ServerLevel level = dropped.level();
            WorldFx.blink(dropped, level, home.add(-40.0, 0.0, 50.0), level, home.add(-5.0, 0.0, 9.0), FxBurstPayload.DROP);
            WorldFx.blink(stepper, level, home.add(-1.5, 0.0, 7.0), level, home.add(0.5, 0.0, 9.5), FxBurstPayload.STEP);
            WorldFx.blink(runner, level, home.add(3.5, 0.0, 7.0), level, home.add(6.0, 0.0, 10.0), FxBurstPayload.SHIFT);
            WorldFx.blink(hunter, level, home.add(6.0, 0.0, 10.0), level, home.add(3.5, 0.0, 7.0), FxBurstPayload.SHIFT);
        });
        c.waitTicks(2);
        check(c.computeOnClient(client -> WorldFxClient.burstCount()) >= 7,
                "The client with the mod draws both ends of every blink in view");
        c.takeScreenshot("fx-blink-early");
        c.waitTicks(4);
        c.takeScreenshot("fx-blink-arrive");
        c.waitTicks(30);
        check(c.computeOnClient(client -> WorldFxClient.burstCount()) == 0, "Teleport effects end by themselves");
        world.getServer().runOnServer(server -> removeAll(server, bots));
    }

    /** A thrown item with its fuse partly burnt: the ring's arc runs down, the blast ring shows how far it reaches. */
    private static void bomb(ClientGameTestContext c, TestSingleplayerContext world, Vec3 home) {
        AtomicReference<ItemEntity> item = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerLevel level = player(server).level();
            ItemEntity bomb = new ItemEntity(level, home.x, home.y, home.z + 6.0, new ItemStack(Items.COBBLESTONE));
            bomb.setDeltaMovement(Vec3.ZERO);
            bomb.setNeverPickUp();
            bomb.setUnlimitedLifetime();
            level.addFreshEntity(bomb);
            item.set(bomb);
            FxMarks.bomb(bomb, 40, 40);
        });
        c.waitTicks(15);
        check(c.computeOnClient(client -> WorldFxClient.markCount(FxMarksPayload.BOMB)) == 1,
                "The client with the mod knows the thrown item is a bomb");
        c.takeScreenshot("fx-bomb-fuse");
        world.getServer().runOnServer(server -> {
            FxMarks.remove(item.get(), FxMarksPayload.BOMB);
            item.get().discard();
        });
        c.waitTicks(3);
        check(c.computeOnClient(client -> WorldFxClient.markCount(FxMarksPayload.BOMB)) == 0,
                "A removed bomb mark leaves the client at once");
    }

    /**
     * Last Stand on a runner in front, glow reasons over two players, one of them behind a wall; then Last Stand on
     * the player themself, seen in first person looking down (only the floor ring, nothing in the way).
     */
    private static void marks(ClientGameTestContext c, TestSingleplayerContext world, Vec3 home) {
        List<ServerPlayer> bots = new ArrayList<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer raging = TestBots.add(server, "FxLastStand", PlayerRole.RUNNER, home.add(-2.0, 0.0, 6.0));
            ServerPlayer seen = TestBots.add(server, "FxRadar", PlayerRole.RUNNER, home.add(2.5, 0.0, 7.0));
            ServerPlayer hidden = TestBots.add(server, "FxHidden", PlayerRole.HUNTER, home.add(0.5, 0.0, 14.0));
            bots.addAll(List.of(raging, seen, hidden));
            ServerLevel level = raging.level();
            BlockPos wall = BlockPos.containing(home.add(0.0, 0.0, 12.0));
            for (int x = -2; x <= 3; x++) {
                for (int y = 0; y <= 3; y++) {
                    level.setBlockAndUpdate(wall.offset(x, y, 0), Blocks.STONE.defaultBlockState());
                }
            }
            for (ServerPlayer bot : bots) {
                bot.setGlowingTag(true);
            }
            FxMarks.rage(raging, 400);
            FxMarks.tag(raging, HunterWildcardText.wildcardNameKey(WildcardIds.BLOOD_RAGE), 400);
            FxMarks.tag(seen, HunterWildcardText.wildcardNameKey(WildcardIds.HUNTER_RADAR), 400);
            FxMarks.tag(seen, HunterWildcardText.key("hud.glow.killer"), 400);
            FxMarks.tag(hidden, HunterWildcardText.wildcardNameKey(WildcardIds.STILL_GLOW), 400);
        });
        c.waitTicks(6);
        check(c.computeOnClient(client -> WorldFxClient.markCount(FxMarksPayload.TAG)) == 4,
                "The client with the mod gets every glow reason in its dimension");
        c.takeScreenshot("fx-rage-and-tags");
        c.waitTicks(5);
        c.takeScreenshot("fx-rage-beat");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            for (ServerPlayer bot : bots) {
                FxMarks.remove(bot, FxMarksPayload.RAGE);
                FxMarks.remove(bot, FxMarksPayload.TAG);
            }
            removeAll(server, bots);
            FxMarks.rage(player, 400);
            face(player, home, 0, 70);
        });
        c.waitTicks(10);
        c.takeScreenshot("fx-rage-self");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            FxMarks.remove(player, FxMarksPayload.RAGE);
            face(player, home, 0, 12);
        });
        c.waitTicks(3);
        check(c.computeOnClient(client -> WorldFxClient.markCount(FxMarksPayload.RAGE)) == 0,
                "Removed marks leave the client at once");
    }

    private static void removeAll(MinecraftServer server, List<ServerPlayer> bots) {
        for (ServerPlayer bot : bots) {
            TestBots.remove(server, bot);
            GameManager.getInstance().getTeamManager().remove(bot.getUUID());
        }
        bots.clear();
    }

    private static void face(ServerPlayer player, Vec3 at, float yaw, float pitch) {
        player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), yaw, pitch, false);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
