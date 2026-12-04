package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.block.RiftGate;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Players are paired up, a hunter with a runner where possible ({@link #pairAcross}), and each gets a one-shot portal
 * a few blocks away. Stepping into yours drops you next to your partner's portal, whoever that turns out to be; the
 * whole pair vanishes once used. Players left over once the sides run out are paired at random, and an odd player out
 * joins a random pair, making a three-way portal where the exit is picked at random. New portals appear every
 * {@link #RESPAWN_INTERVAL_TICKS} ticks (30 seconds) for as long as the wildcard lasts.
 */
public class PortalRule implements WildcardRule {
    public static final int RESPAWN_INTERVAL_TICKS = 20 * 30;
    private static final int MIN_OFFSET = 4;
    private static final int MAX_OFFSET = 8;
    private static final double ENTER_RADIUS_SQUARED = 0.7 * 0.7;
    private static final int AMBIENT_SOUND_TICKS = 50;

    /** Rift gates this rule placed; any other rift gate removes itself (see RiftGate.GateEntity). */
    private static final Set<GlobalPos> MANAGED_RIFTS = new HashSet<>();

    private final List<PortalGroup> groups = new ArrayList<>();
    private int ticks;
    private int nextColor;

    public static boolean isManagedRift(Level world, BlockPos pos) {
        return !MANAGED_RIFTS.isEmpty() && MANAGED_RIFTS.contains(GlobalPos.of(world.dimension(), pos));
    }

    /** Claims a rift gate placed by other code (tests); unclaimed gates remove themselves within a second. */
    public static void claimRift(Level world, BlockPos pos) {
        MANAGED_RIFTS.add(GlobalPos.of(world.dimension(), pos.immutable()));
    }

    public static void releaseRift(Level world, BlockPos pos) {
        MANAGED_RIFTS.remove(GlobalPos.of(world.dimension(), pos));
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        groups.clear();
        spawnPortals(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (ticks % RESPAWN_INTERVAL_TICKS == 0) {
            clearAllGateways(context);
            spawnPortals(context);
        }

        if (ticks % AMBIENT_SOUND_TICKS == 0) {
            for (PortalGroup group : groups) {
                hum(context, group);
            }
        }

        for (ServerPlayer player : context.getParticipants()) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            PortalGroup used = null;
            Portal entered = null;
            for (PortalGroup group : groups) {
                for (Portal portal : group.portals()) {
                    if (portal.worldKey() != player.level().dimension()) {
                        continue;
                    }
                    double dx = player.getX() - portal.center().x;
                    double dz = player.getZ() - portal.center().z;
                    double dy = player.getY() - portal.center().y;
                    if (dx * dx + dz * dz <= ENTER_RADIUS_SQUARED && dy > -1.0 && dy < 2.0) {
                        used = group;
                        entered = portal;
                        break;
                    }
                }
                if (used != null) {
                    break;
                }
            }
            if (used != null) {
                travel(context, player, used, entered);
                groups.remove(used);
                removeRifts(context, used);
                break; // one traversal per tick keeps the iteration simple
            }
        }
    }

    @Override
    public void onStop(GameContext context) {
        for (PortalGroup group : groups) {
            for (Portal portal : group.portals()) {
                ServerLevel world = context.getServer().getLevel(portal.worldKey());
                if (world != null) {
                    world.playSound(null, portal.center().x, portal.center().y, portal.center().z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6F, 1.5F);
                }
            }
        }
        clearAllGateways(context);
    }

    private void clearAllGateways(GameContext context) {
        for (PortalGroup group : new ArrayList<>(groups)) {
            removeRifts(context, group);
        }
        groups.clear();
        MANAGED_RIFTS.clear();
    }

    /**
     * One rift gate block at the feet position, drawn two blocks tall. Only ever placed into air (the spot search
     * already requires feet and head to be air), so removing it never deletes anything the world had.
     */
    private static boolean placeRift(ServerLevel world, Portal portal, int color) {
        BlockPos feet = BlockPos.containing(portal.center());
        if (!world.getBlockState(feet).isAir() || !world.getBlockState(feet.above()).isAir()) {
            return false;
        }
        world.setBlock(feet, RiftGate.BLOCK.defaultBlockState().setValue(RiftGate.COLOR, color), Block.UPDATE_ALL);
        MANAGED_RIFTS.add(GlobalPos.of(world.dimension(), feet));
        Vec3 c = portal.center();
        world.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.6F);
        world.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.0, c.z, 24, 0.2, 0.6, 0.2, 0.08);
        return true;
    }

    private static void removeRifts(GameContext context, PortalGroup group) {
        for (Portal portal : group.portals()) {
            ServerLevel world = context.getServer().getLevel(portal.worldKey());
            BlockPos feet = BlockPos.containing(portal.center());
            if (MANAGED_RIFTS.remove(GlobalPos.of(portal.worldKey(), feet)) && world != null && world.getBlockState(feet).is(RiftGate.BLOCK)) {
                world.removeBlock(feet, false);
            }
        }
    }

    private void spawnPortals(GameContext context) {
        Random random = context.getRandom();
        Map<ResourceKey<Level>, List<ServerPlayer>> byWorld = new LinkedHashMap<>();
        for (ServerPlayer player : context.getActiveParticipants()) {
            byWorld.computeIfAbsent(player.level().dimension(), ignored -> new ArrayList<>()).add(player);
        }

        for (List<ServerPlayer> players : byWorld.values()) {
            if (players.size() < 2) {
                continue;
            }
            List<ServerPlayer> hunters = new ArrayList<>();
            List<ServerPlayer> others = new ArrayList<>();
            for (ServerPlayer player : players) {
                (context.getTeamManager().isHunter(player) ? hunters : others).add(player);
            }
            List<List<ServerPlayer>> buckets = pairAcross(hunters, others, random);

            for (List<ServerPlayer> bucket : buckets) {
                List<Portal> portals = new ArrayList<>();
                for (ServerPlayer player : bucket) {
                    Portal portal = placePortalNear(player, random);
                    if (portal != null) {
                        portals.add(portal);
                    }
                }
                if (portals.size() < 2) {
                    continue;
                }
                int color = nextColor++ % RiftGate.COLORS.length;
                List<Portal> placed = new ArrayList<>();
                for (Portal portal : portals) {
                    ServerLevel portalWorld = context.getServer().getLevel(portal.worldKey());
                    if (portalWorld != null && placeRift(portalWorld, portal, color)) {
                        placed.add(portal);
                    }
                }
                if (placed.size() < 2) {
                    removeRifts(context, new PortalGroup(placed));
                    continue;
                }
                groups.add(new PortalGroup(placed));
                for (ServerPlayer player : bucket) {
                    player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.portal.spawned").withStyle(ChatFormatting.DARK_PURPLE), false);
                    PlayerSounds.cue(player, SoundEvents.END_PORTAL_SPAWN, 0.5F, 1.5F);
                }
            }
        }
    }

    /**
     * Groups for one dimension: each of side {@code a} with one of side {@code b} while both have players left, then
     * the rest of the larger side among themselves; an odd one out joins a random group. Needs at least two players.
     */
    public static <T> List<List<T>> pairAcross(List<T> a, List<T> b, Random random) {
        List<T> first = new ArrayList<>(a);
        List<T> second = new ArrayList<>(b);
        Collections.shuffle(first, random);
        Collections.shuffle(second, random);
        List<List<T>> buckets = new ArrayList<>();
        int crossed = Math.min(first.size(), second.size());
        for (int i = 0; i < crossed; i++) {
            buckets.add(new ArrayList<>(List.of(first.get(i), second.get(i))));
        }
        List<T> rest = new ArrayList<>(first.subList(crossed, first.size()));
        rest.addAll(second.subList(crossed, second.size()));
        for (int i = 0; i + 1 < rest.size(); i += 2) {
            buckets.add(new ArrayList<>(List.of(rest.get(i), rest.get(i + 1))));
        }
        if (rest.size() % 2 == 1 && !buckets.isEmpty()) {
            buckets.get(random.nextInt(buckets.size())).add(rest.get(rest.size() - 1));
        }
        return buckets;
    }

    private static Portal placePortalNear(ServerPlayer player, Random random) {
        if (!(player.level() instanceof ServerLevel world)) {
            return null;
        }
        for (int attempt = 0; attempt < 16; attempt++) {
            double distance = MIN_OFFSET + random.nextDouble() * (MAX_OFFSET - MIN_OFFSET);
            double angle = random.nextDouble() * Math.PI * 2.0;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            BlockPos feet = findStanding(world, column);
            if (feet != null && world.getBlockState(feet).isAir() && world.getBlockState(feet.above()).isAir()) {
                return new Portal(world.dimension(), new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5));
            }
        }
        return null;
    }

    /** Two free blocks with solid footing, searched a few blocks up and down from the player's height. */
    private static BlockPos findStanding(ServerLevel world, BlockPos start) {
        for (int offset = 0; offset <= 6; offset++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                if (offset == 0 && sign == 1) {
                    continue;
                }
                BlockPos feet = start.above(sign * offset);
                if (isSafeStanding(world, feet)) {
                    return feet;
                }
            }
        }
        // A ceiling world's heightmap points above its bedrock roof, not to a walkable cave.
        if (world.dimensionType().hasCeiling()) return null;
        BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, start);
        return isSafeStanding(world, top) ? top : null;
    }

    private static boolean isSafeStanding(ServerLevel world, BlockPos feet) {
        if (!world.getWorldBorder().isWithinBounds(feet) || feet.getY() <= world.getMinY()
                || feet.getY() + 1 >= world.getMinY() + world.getHeight()) return false;
        if (world.dimensionType().hasCeiling()
                && feet.getY() > world.getMinY() + world.dimensionType().logicalHeight() - 8) return false;
        var ground = world.getBlockState(feet.below());
        if (!ground.isRedstoneConductor(world, feet.below()) || !world.getFluidState(feet.below()).isEmpty()
                || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CACTUS)) return false;
        for (BlockPos pos : List.of(feet, feet.above())) {
            var state = world.getBlockState(pos);
            if (!state.getCollisionShape(world, pos).isEmpty() || !world.getFluidState(pos).isEmpty()
                    || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.POWDER_SNOW)
                    || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.SWEET_BERRY_BUSH)
                    || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)) return false;
        }
        return true;
    }

    private void travel(GameContext context, ServerPlayer player, PortalGroup group, Portal entered) {
        List<Portal> exits = new ArrayList<>(group.portals());
        exits.remove(entered);
        if (exits.isEmpty()) {
            return;
        }
        Portal exit = exits.get(context.getRandom().nextInt(exits.size()));
        ServerLevel world = context.getServer().getLevel(exit.worldKey());
        if (world == null) {
            return;
        }

        // Terrain can change after the portals were created. Never send someone to a now-unsafe exit.
        if (!isSafeStanding(world, BlockPos.containing(exit.center()))) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.portal.unsafe").withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        Vec3 from = player.position();
        ServerLevel fromWorld = player.level() instanceof ServerLevel current ? current : world;
        fromWorld.playSound(null, from.x, from.y, from.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.4F, 1.4F);
        fromWorld.playSound(null, from.x, from.y, from.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.2F);
        burst(fromWorld, from, ParticleTypes.REVERSE_PORTAL);

        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(world, exit.center().x, exit.center().y, exit.center().z, Set.of(), player.getYRot(), player.getXRot(), false);
        player.fallDistance = 0.0F;
        burst(world, exit.center(), ParticleTypes.PORTAL);
        world.playSound(null, exit.center().x, exit.center().y, exit.center().z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.3F);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.portal.used").withStyle(ChatFormatting.DARK_PURPLE), true);

        for (Portal portal : group.portals()) {
            ServerLevel portalWorld = context.getServer().getLevel(portal.worldKey());
            if (portalWorld != null) {
                portalWorld.playSound(null, portal.center().x, portal.center().y, portal.center().z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.7F, 1.6F);
                portalWorld.sendParticles(ParticleTypes.CLOUD, portal.center().x, portal.center().y + 1.0, portal.center().z, 20, 0.3, 0.5, 0.3, 0.02);
            }
        }
    }

    /** The gates draw their own light and particles on the client; the server only adds a low hum. */
    private static void hum(GameContext context, PortalGroup group) {
        for (Portal portal : group.portals()) {
            ServerLevel world = context.getServer().getLevel(portal.worldKey());
            if (world != null) {
                Vec3 c = portal.center();
                world.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT, SoundSource.AMBIENT, 0.4F, 1.3F);
            }
        }
    }

    /** One-frame-strong burst where someone goes through: a flash of sparks and portal motes. */
    private static void burst(ServerLevel world, Vec3 at, net.minecraft.core.particles.SimpleParticleType motes) {
        world.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1.0, at.z, 40, 0.15, 0.5, 0.15, 0.25);
        world.sendParticles(motes, at.x, at.y + 1.0, at.z, 80, 0.4, 0.8, 0.4, 0.6);
        world.sendParticles(ParticleTypes.FIREWORK, at.x, at.y + 1.0, at.z, 16, 0.1, 0.3, 0.1, 0.18);
    }

    private record Portal(ResourceKey<Level> worldKey, Vec3 center) {
    }

    private record PortalGroup(List<Portal> portals) {
    }
}
