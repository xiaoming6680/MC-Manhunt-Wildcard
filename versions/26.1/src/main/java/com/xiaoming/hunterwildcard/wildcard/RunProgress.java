package com.xiaoming.hunterwildcard.wildcard;

import com.mojang.datafixers.util.Pair;
import com.xiaoming.hunterwildcard.config.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Where a runner stands on the usual route to the dragon: Nether, blaze rods, ender pearls, stronghold, End.
 *
 * <p>Shared by the signpost (which structure comes next) and the deadline (which task to set). Counts leave out
 * card items, and crafted items count towards what they were made from: two blaze powder are one rod, and an eye
 * of ender is a pearl plus half a rod. Holding any eye of ender also counts as ready for the stronghold.</p>
 */
public final class RunProgress {
    /** Chunk radius of a structure search; the same as the locate command. */
    private static final int SEARCH_CHUNKS = 100;

    public enum Stage { ENTER_NETHER, BLAZE_RODS, ENDER_PEARLS, STRONGHOLD, ENTER_END, DRAGON }

    /** The structure a stage leads to, and the dimension it lies in. */
    public enum Target {
        FORTRESS(Level.NETHER, BuiltinStructures.FORTRESS),
        BASTION(Level.NETHER, BuiltinStructures.BASTION_REMNANT),
        STRONGHOLD(Level.OVERWORLD, BuiltinStructures.STRONGHOLD);

        public final ResourceKey<Level> dimension;
        public final ResourceKey<Structure> structure;

        Target(ResourceKey<Level> dimension, ResourceKey<Structure> structure) {
            this.dimension = dimension;
            this.structure = structure;
        }
    }

    /** A located structure: its dimension and the centre of its bounding box. */
    public record Located(Target target, ResourceKey<Level> dimension, BlockPos center) {
    }

    /** Rods and pearls with crafted items counted back, and whether any eye of ender is held. */
    public record Counts(int rods, int pearls, boolean eye) {
    }

    private RunProgress() {
    }

    public static Counts count(ServerPlayer player) {
        int rods = 0;
        int powder = 0;
        int pearls = 0;
        int eyes = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || CardItems.isCardItem(stack)) {
                continue;
            }
            if (stack.is(Items.BLAZE_ROD)) {
                rods += stack.getCount();
            } else if (stack.is(Items.BLAZE_POWDER)) {
                powder += stack.getCount();
            } else if (stack.is(Items.ENDER_PEARL)) {
                pearls += stack.getCount();
            } else if (stack.is(Items.ENDER_EYE)) {
                eyes += stack.getCount();
            }
        }
        return new Counts(rods + (powder + eyes) / 2, pearls + eyes, eyes > 0);
    }

    public static boolean inStronghold(ServerPlayer player) {
        ServerLevel world = player.level();
        if (world.dimension() != Level.OVERWORLD) {
            return false;
        }
        StructureStart start = world.structureManager().getStructureWithPieceAt(player.blockPosition(),
                holder -> holder.is(BuiltinStructures.STRONGHOLD));
        return start.isValid();
    }

    public static Stage stage(ServerPlayer player, ModConfig config) {
        ResourceKey<Level> dimension = player.level().dimension();
        if (dimension == Level.END) {
            return Stage.DRAGON;
        }
        if (inStronghold(player)) {
            return Stage.ENTER_END;
        }
        Counts counts = count(player);
        boolean rodsDone = counts.rods() >= config.progressBlazeRods;
        if (counts.eye() || rodsDone && counts.pearls() >= config.progressEnderPearls) {
            return Stage.STRONGHOLD;
        }
        if (!rodsDone) {
            return dimension == Level.NETHER ? Stage.BLAZE_RODS : Stage.ENTER_NETHER;
        }
        return Stage.ENDER_PEARLS;
    }

    /** The structure a stage sends a runner to, or null once the runner is at the stronghold or beyond. */
    public static Target targetFor(Stage stage) {
        return switch (stage) {
            case ENTER_NETHER, BLAZE_RODS -> Target.FORTRESS;
            case ENDER_PEARLS -> Target.BASTION;
            case STRONGHOLD -> Target.STRONGHOLD;
            case ENTER_END, DRAGON -> null;
        };
    }

    /**
     * The nearest {@code target} to {@code near}, searched in the target's own dimension from the portal-scaled
     * position (Overworld blocks divided by 8 in the Nether, and the reverse). Null when the dimension or the
     * structure does not exist within the search radius. This can generate chunks, so callers cache the result.
     */
    public static Located locate(MinecraftServer server, Target target, ServerPlayer near) {
        ServerLevel world = server.getLevel(target.dimension);
        if (world == null) {
            return null;
        }
        ResourceKey<Level> from = near.level().dimension();
        double scale = from == target.dimension ? 1.0
                : from == Level.OVERWORLD && target.dimension == Level.NETHER ? 0.125
                : from == Level.NETHER && target.dimension == Level.OVERWORLD ? 8.0 : 0.0;
        BlockPos origin = BlockPos.containing(near.getX() * scale, 64, near.getZ() * scale);
        Registry<Structure> structures = world.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Holder<Structure> holder = structures.getOrThrow(target.structure);
        Pair<BlockPos, Holder<Structure>> found = world.getChunkSource().getGenerator()
                .findNearestMapStructure(world, HolderSet.direct(holder), origin, SEARCH_CHUNKS, false);
        if (found == null) {
            return null;
        }
        BlockPos pos = found.getFirst();
        StructureStart start = world.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(holder.value());
        BlockPos center = start != null && start.isValid() ? start.getBoundingBox().getCenter()
                : new BlockPos(pos.getX(), target.dimension == Level.NETHER ? 64 : pos.getY(), pos.getZ());
        return new Located(target, target.dimension, center);
    }
}
