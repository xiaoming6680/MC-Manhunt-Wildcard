package com.xiaoming.hunterwildcard.wildcard;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where a card may put a player. One rule for every teleporting card, so none of them can drop someone into lava,
 * a wall, the void or onto the Nether roof.
 *
 * <p>A safe spot has solid, harmless ground; feet and head free of blocks, liquids, fire, powder snow, berry bushes,
 * wither roses and portals; lies inside the world border and build height; and in a dimension with a ceiling lies
 * well below the roof. There is no fallback to the heightmap: in the Nether it points at the bedrock roof, and in
 * the Overworld it lifts a cave player to the surface. When nothing safe is found the card leaves the player where
 * they are.</p>
 */
public final class SafeSpots {
    private SafeSpots() {
    }

    public static boolean isSafeStanding(ServerLevel world, BlockPos feet) {
        if (!world.getWorldBorder().isWithinBounds(feet) || feet.getY() <= world.getMinY()
                || feet.getY() + 1 >= world.getMinY() + world.getHeight()) {
            return false;
        }
        if (world.dimensionType().hasCeiling()
                && feet.getY() > world.getMinY() + world.dimensionType().logicalHeight() - 8) {
            return false;
        }
        BlockPos below = feet.below();
        BlockState ground = world.getBlockState(below);
        if (!ground.isRedstoneConductor(world, below) || !world.getFluidState(below).isEmpty()
                || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CACTUS) || ground.is(Blocks.CAMPFIRE)
                || ground.is(Blocks.SOUL_CAMPFIRE)) {
            return false;
        }
        for (BlockPos pos : List.of(feet, feet.above())) {
            BlockState state = world.getBlockState(pos);
            if (!state.getCollisionShape(world, pos).isEmpty() || !world.getFluidState(pos).isEmpty()
                    || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.POWDER_SNOW)
                    || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.COBWEB)
                    || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)) {
                return false;
            }
        }
        return true;
    }

    /** The safe spot nearest to {@code start} in its own column, at most {@code range} blocks up or down. */
    public static BlockPos nearestInColumn(ServerLevel world, BlockPos start, int range) {
        for (int offset = 0; offset <= range; offset++) {
            if (isSafeStanding(world, start.below(offset))) {
                return start.below(offset);
            }
            if (offset > 0 && isSafeStanding(world, start.above(offset))) {
                return start.above(offset);
            }
        }
        return null;
    }

    /**
     * Ground for a position that may be in the air (someone gliding, jumping or riding): the nearest safe spot close
     * by, else the first one up to 32 blocks straight down. Null when the column has none.
     */
    public static BlockPos landing(ServerLevel world, Vec3 pos) {
        BlockPos start = BlockPos.containing(pos);
        BlockPos near = nearestInColumn(world, start, 3);
        if (near != null) {
            return near;
        }
        for (int depth = 4; depth <= 32; depth++) {
            BlockPos feet = start.below(depth);
            if (feet.getY() <= world.getMinY()) {
                break;
            }
            if (isSafeStanding(world, feet)) {
                return feet;
            }
        }
        return nearestInColumn(world, start, 8);
    }
}
