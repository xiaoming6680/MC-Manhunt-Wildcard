package com.xiaoming.hunterwildcard.wildcard;

import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Landing a player at some distance from a point: the airdrop beacon, the deadline penalty and the signpost all
 * use this, so every card that drops someone near a target picks ground the same way and moves them the same way.
 */
public final class Landings {
    private static final int ATTEMPTS = 32;

    private Landings() {
    }

    /**
     * A safe spot whose horizontal distance from {@code center} lies between {@code min} and {@code max} blocks, or
     * null when none of the sampled columns has one. With a ceiling (the Nether) the search stays near
     * {@code center}'s height; elsewhere it uses open ground under the sky and never a tree canopy. When every sampled
     * column lies in open water (a stronghold under the sea), the first calm water surface sampled is used instead.
     */
    public static BlockPos ring(ServerLevel world, Vec3 center, int min, int max, Random random) {
        int lo = Math.max(0, Math.min(min, max));
        int hi = Math.max(lo, max);
        BlockPos afloat = null;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = lo + random.nextDouble() * (hi - lo);
            BlockPos column = BlockPos.containing(center.x + Math.cos(angle) * radius, center.y,
                    center.z + Math.sin(angle) * radius);
            BlockPos feet = groundIn(world, column);
            if (feet != null) {
                return feet;
            }
            if (afloat == null) {
                afloat = waterSurfaceIn(world, column);
            }
        }
        return afloat;
    }

    /**
     * The top block of still water in one column under the open sky, with air above it, or null. A player put there
     * floats with the head above the surface. Only for dimensions without a ceiling; bubble columns and lava never
     * count. Expects the chunk to be loaded already (as {@link #groundIn} leaves it).
     */
    public static BlockPos waterSurfaceIn(ServerLevel world, BlockPos column) {
        if (world.dimensionType().hasCeiling() || !world.getWorldBorder().isWithinBounds(column)) {
            return null;
        }
        BlockPos above = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        BlockPos feet = above.below();
        if (feet.getY() <= world.getMinY() + 1 || !world.getBlockState(feet).is(Blocks.WATER)
                || !world.getFluidState(feet).isSource()) {
            return null;
        }
        for (BlockPos pos : new BlockPos[] {above, above.above()}) {
            if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty() || !world.getFluidState(pos).isEmpty()) {
                return null;
            }
        }
        return feet;
    }

    /** Ground in one column, or null. Loads (and if needed generates) the chunk. */
    public static BlockPos groundIn(ServerLevel world, BlockPos column) {
        if (!world.getWorldBorder().isWithinBounds(column)) {
            return null;
        }
        world.getChunk(column.getX() >> 4, column.getZ() >> 4);
        if (world.dimensionType().hasCeiling()) {
            int y = Math.max(world.getMinY() + 2, Math.min(column.getY(),
                    world.getMinY() + world.dimensionType().logicalHeight() - 10));
            return SafeSpots.nearestInColumn(world, new BlockPos(column.getX(), y, column.getZ()), 40);
        }
        BlockPos withLeaves = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        BlockPos ground = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        if (withLeaves.getY() != ground.getY() || ground.getY() <= world.getMinY() + 1) {
            return null;
        }
        return SafeSpots.isSafeStanding(world, ground) ? ground : null;
    }

    /** Moves a player onto {@code feet} in {@code world} the way every teleporting card does. */
    public static void teleport(ServerPlayer player, ServerLevel world, BlockPos feet) {
        Vec3 origin = player.position();
        ServerLevel from = player.level();
        player.stopRiding();
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(world, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, Set.of(), player.getYRot(),
                player.getXRot(), false);
        player.fallDistance = 0.0F;
        from.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.7F);
        from.sendParticles(ParticleTypes.PORTAL, origin.x, origin.y + 1.0, origin.z, 50, 0.4, 0.8, 0.4, 0.6);
        world.playSound(null, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        world.sendParticles(ParticleTypes.PORTAL, feet.getX() + 0.5, feet.getY() + 1.0, feet.getZ() + 0.5, 50,
                0.4, 0.8, 0.4, 0.6);
    }
}
