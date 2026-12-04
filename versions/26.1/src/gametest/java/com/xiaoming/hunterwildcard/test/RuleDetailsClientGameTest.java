package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WorldTiltPhysics;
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
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Wildcard details that used to be wrong:
 * <ul>
 * <li>Harvest's vein mining wears the tool once per extra block, skips blocks outside the world border and stops
 * when the tool breaks (it used to mine on by hand).</li>
 * <li>Under World Tilt, knockback pushes along the body's own ground and lifts along its own up, away from the mob
 * that hit it; cobweb slowdown follows the body's axes.</li>
 * <li>The drop bomb arms deliberate throws only (not items pushed out of a full inventory), and its blast leaves item
 * frames and armor stands alone while still hurting mobs.</li>
 * </ul>
 */
public final class RuleDetailsClientGameTest implements FabricClientGameTest {
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_RULES_TEST_ONLY")) {
            return;
        }
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                clientId = player.getUUID();
                Vec3 home = player.position();
                harvestVein(server);
                tiltForces(server);
                bombBlast(server);
                // Back on the ground before any tick runs: the checks above leave the player high in the air.
                player.teleportTo((ServerLevel) player.level(), home.x, home.y, home.z, Set.of(), 0.0F, 0.0F, false);
                player.resetFallDistance();
            });
            dropBombRound(c, world);
        }
    }

    // ---------------------------------------------------------------- harvest veins

    private static void harvestVein(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = (ServerLevel) player.level();
        player.setGameMode(GameType.SURVIVAL);
        BlockPos first = new BlockPos(20, 150, 0);
        player.teleportTo(level, 17.5, 149.0, 0.5, Set.of(), -90.0F, 0.0F, false);
        HarvestRule rule = new HarvestRule();

        cube(level, first, Blocks.IRON_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
        mine(rule, player, level, first);
        check(count(level, first, Blocks.IRON_ORE) == 0, "The whole vein of 27 ores is mined");
        check(player.getMainHandItem().getDamageValue() == 27,
                "Every mined block wears the pickaxe: " + player.getMainHandItem().getDamageValue());

        cube(level, first, Blocks.IRON_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
        // Decimal coordinates: whole numbers would be moved to the block centre (0.5).
        command(server, "worldborder center 0.0 0.0");
        // Border from -21 to 21: the first layer (x = 20) is inside, the two behind it are not.
        command(server, "worldborder set 42");
        mine(rule, player, level, first);
        command(server, "worldborder set 59999968");
        check(count(level, first, Blocks.IRON_ORE) == 18, "Blocks outside the world border stay: " + count(level, first, Blocks.IRON_ORE));

        cube(level, first, Blocks.IRON_ORE);
        ItemStack pickaxe = new ItemStack(Items.STONE_PICKAXE);
        pickaxe.setDamageValue(pickaxe.getMaxDamage() - 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        mine(rule, player, level, first);
        check(player.getMainHandItem().isEmpty(), "The pickaxe wore out");
        check(count(level, first, Blocks.IRON_ORE) == 24, "Mining stops when the tool breaks: " + count(level, first, Blocks.IRON_ORE) + " ores left");

        cube(level, first, Blocks.AIR);
        clearItems(level, first);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** Breaks {@code first} the vanilla way, then lets the rule take the rest (the round's break hook does this). */
    private static void mine(HarvestRule rule, ServerPlayer player, ServerLevel level, BlockPos first) {
        BlockState state = level.getBlockState(first);
        check(player.gameMode.destroyBlock(first), "The first block breaks");
        rule.onBlockBroken(null, player, level, first, state);
    }

    /** A 3x3x3 vein east of the player, {@code first} on its near face. */
    private static void cube(ServerLevel level, BlockPos first, Block block) {
        fill(level, first.offset(0, -1, -1), first.offset(2, 1, 1), block);
    }

    private static int count(ServerLevel level, BlockPos first, Block block) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(first.offset(0, -1, -1), first.offset(2, 1, 1))) {
            if (level.getBlockState(pos).is(block)) {
                n++;
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- World Tilt

    private static void tiltForces(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = (ServerLevel) player.level();
        // A wall on the +X side: gravity points at it once tilted towards +X.
        fill(level, new BlockPos(40, 228, 36), new BlockPos(46, 234, 44), Blocks.AIR);
        fill(level, new BlockPos(46, 228, 36), new BlockPos(46, 234, 44), Blocks.STONE);
        player.setPos(43.5, 230.0, 40.5);
        check(WorldTiltPhysics.set(player, true, 1, 1, 0), "The body tilts towards +X");
        player.setDeltaMovement(Vec3.ZERO);
        player.move(MoverType.SELF, new Vec3(3, 0, 0));
        check(player.onGround(), "The body stands on the wall");

        player.setDeltaMovement(Vec3.ZERO);
        knock(player, 0.5, 0, 1);
        Vec3 v = player.getDeltaMovement();
        check(Math.abs(v.y) < 1.0E-6 && v.z < -0.45 && v.x < -0.3,
                "Knockback pushes along the wall and lifts off it, never along world Y: " + v);

        Blaze attacker = new Blaze(EntityType.BLAZE, level);
        attacker.setPos(player.getX(), player.getY() + 3, player.getZ());
        player.setLastHurtByMob(attacker);
        player.setDeltaMovement(Vec3.ZERO);
        knock(player, 0.5, 1, 0);
        v = player.getDeltaMovement();
        check(v.y < -0.45, "Knockback points away from the mob that hit this tick: " + v);

        player.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new Vec3(0.25, 0.05, 0.25));
        Vec3 stuck = stuckMultiplier(player);
        check(near(stuck, 0.05, 0.25, 0.25), "Cobweb slows the sideways fall most: " + stuck);

        WorldTiltPhysics.clear();
        player.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new Vec3(0.25, 0.05, 0.25));
        stuck = stuckMultiplier(player);
        check(near(stuck, 0.25, 0.05, 0.25), "Upright cobweb slowdown is unchanged: " + stuck);
        player.makeStuckInBlock(Blocks.AIR.defaultBlockState(), Vec3.ZERO);
        player.setDeltaMovement(Vec3.ZERO);
        fill(level, new BlockPos(46, 228, 36), new BlockPos(46, 234, 44), Blocks.AIR);
    }

    /** 26.2 adds a damage source and damage to knockback; its build rewrites the call below. */
    private static void knock(LivingEntity e, double power, double x, double z) {
        e.knockback(power, x, z);
    }

    private static Vec3 stuckMultiplier(Entity entity) {
        try {
            var field = Entity.class.getDeclaredField("stuckSpeedMultiplier");
            field.setAccessible(true);
            return (Vec3) field.get(entity);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean near(Vec3 v, double x, double y, double z) {
        return Math.abs(v.x - x) < 1.0E-6 && Math.abs(v.y - y) < 1.0E-6 && Math.abs(v.z - z) < 1.0E-6;
    }

    // ---------------------------------------------------------------- drop bomb

    private static void bombBlast(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = (ServerLevel) player.level();
        BlockPos floor = new BlockPos(-30, 160, -30);
        fill(level, floor.offset(-3, 0, -3), floor.offset(3, 0, 3), Blocks.STONE);
        fill(level, floor.offset(-3, 1, -3), floor.offset(3, 4, 3), Blocks.AIR);
        level.setBlockAndUpdate(floor.offset(2, 1, 0), Blocks.STONE.defaultBlockState());
        ItemFrame frame = new ItemFrame(level, floor.offset(1, 1, 0), Direction.WEST);
        check(frame.survives(), "The frame hangs on the wall");
        level.addFreshEntity(frame);
        ArmorStand stand = new ArmorStand(level, floor.getX() - 0.5, floor.getY() + 1, floor.getZ() + 0.5);
        level.addFreshEntity(stand);
        LivingEntity pig = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("pig"))
                .create(level, EntitySpawnReason.COMMAND);
        pig.setPos(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 1.5);
        level.addFreshEntity(pig);
        ItemEntity item = new ItemEntity(level, floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5, new ItemStack(Items.DIRT));
        level.addFreshEntity(item);

        DropBombRule rule = new DropBombRule();
        GameContext context = new GameContext(server, new ModConfig(), new TeamManager(), new Random(0), List.of(player));
        rule.onStart(context);
        rule.onItemDropped(context, player, item);
        check(DropBombRule.isArmed(item), "The thrown item is armed");
        for (int i = 0; i <= 40; i++) {
            rule.onTick(context, 1000);
        }
        check(!DropBombRule.isArmed(item), "The fuse ran out");
        check(!frame.isRemoved() && !stand.isRemoved(), "The blast leaves the item frame and the armor stand alone");
        check(pig.getHealth() < pig.getMaxHealth(), "The blast still hurts mobs: " + pig.getHealth());
        rule.onStop(context);
        for (Entity e : List.of(frame, stand, pig, item)) {
            e.discard();
        }
        fill(level, floor.offset(-3, 0, -3), floor.offset(3, 4, 3), Blocks.AIR);
    }

    /**
     * In a running round: a hit between the two sides starts a fight that plays the drop bomb (the only encounter card
     * switched on); then a Q-key throw is armed, an item pushed out of a full inventory is not.
     */
    private static void dropBombRound(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> rival = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            ModConfig config = new ModConfig();
            config.preparingSeconds = 1;
            config.randomRespawnEnabled = false;
            config.hunterPrepareBoundaryEnabled = false;
            WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, WildcardIds.DROP_BOMB.equals(id)));
            manager.applyConfig(config);
            ServerPlayer player = player(server);
            player.setGameMode(GameType.SURVIVAL);
            manager.join(player, PlayerRole.HUNTER);
            rival.set(TestBots.add(server, "Rival", PlayerRole.RUNNER, player.position().add(40, 0, 0)));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "the round to run");
        world.getServer().runOnServer(server -> {
            check(GameManager.getInstance().getState() == GameState.RUNNING, "Round is running");
            ServerPlayer player = player(server);
            player.hurtServer((ServerLevel) player.level(), player.damageSources().playerAttack(rival.get()), 1.0F);
        });
        c.waitTicks(5);
        world.getServer().runOnServer(server -> {
            var encounters = GameManager.getInstance().getEncounterManager();
            ServerPlayer player = player(server);
            check(WildcardIds.DROP_BOMB.equals(encounters.activeCardId()) && encounters.isMember(player),
                    "The hit starts a fight that plays the drop bomb: " + encounters.activeCardId());
            ItemEntity thrown = player.drop(new ItemStack(Items.DIRT), false, true);
            ItemEntity overflow = player.drop(new ItemStack(Items.COBBLESTONE), false);
            check(thrown != null && DropBombRule.isArmed(thrown), "A Q-key throw is armed");
            check(overflow != null && !DropBombRule.isArmed(overflow), "An item pushed out of a full inventory is not armed");
            thrown.discard();
            overflow.discard();
            GameManager.getInstance().stop(server.createCommandSourceStack());
            GameManager.getInstance().leave(player);
            TestBots.remove(server, rival.get());
        });
        c.waitTicks(10);
    }

    // ---------------------------------------------------------------- helpers

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }

    private static void clearItems(ServerLevel level, BlockPos around) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(8)).forEach(Entity::discard);
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
