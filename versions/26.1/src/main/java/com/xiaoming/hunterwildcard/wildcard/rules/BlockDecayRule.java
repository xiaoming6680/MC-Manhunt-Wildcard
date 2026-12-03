package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks placed during the card crumble after a delay.
 *
 * <ul>
 *   <li>A block counts as still there while the same block type stands at the spot: fences, walls, panes,
 *       stairs, redstone and leaves change state when their neighbours change and used to be kept forever.</li>
 *   <li>A placement that merged into an existing block (slab onto slab, candles, snow layers) reverts to what
 *       stood there before instead of deleting the whole block.</li>
 *   <li>Timers keep running after the card ends ({@link #tickPending}); blocks placed in the last seconds of the
 *       card used to stay for good.</li>
 * </ul>
 */
public class BlockDecayRule implements WildcardRule {
    private static final List<DecayEntry> PENDING = new ArrayList<>();

    @Override
    public void onBlockPlaced(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, BlockState before) {
        if (isExcluded(state)) {
            return;
        }
        BlockState revertTo = before.is(state.getBlock()) ? before : Blocks.AIR.defaultBlockState();
        long due = context.getServer().getTickCount() + (long) context.getConfig().getBlockDecayTicks();
        PENDING.add(new DecayEntry(world.dimension(), pos.immutable(), state.getBlock(), revertTo, due));
    }

    /** Runs every server tick, card or not, until every placed block has crumbled. */
    public static void tickPending(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        Iterator<DecayEntry> iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            DecayEntry entry = iterator.next();
            if (now < entry.dueTick()) {
                continue;
            }
            iterator.remove();
            ServerLevel world = server.getLevel(entry.worldKey());
            if (world == null || !world.isLoaded(entry.pos()) || !world.getBlockState(entry.pos()).is(entry.block())) {
                continue;
            }
            if (entry.revertTo().isAir()) {
                world.removeBlock(entry.pos(), false);
            } else {
                world.setBlock(entry.pos(), entry.revertTo(), Block.UPDATE_ALL);
            }
        }
    }

    public static void clearPending() {
        PENDING.clear();
    }

    private boolean isExcluded(BlockState state) {
        Block block = state.getBlock();
        return state.hasBlockEntity()
                || state.is(Blocks.BEDROCK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.CRAFTING_TABLE)
                || state.is(Blocks.FURNACE)
                || state.is(Blocks.BLAST_FURNACE)
                || block instanceof ChestBlock
                || block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof BedBlock
                || block instanceof AbstractFurnaceBlock
                || block instanceof CraftingTableBlock;
    }

    private record DecayEntry(ResourceKey<Level> worldKey, BlockPos pos, Block block, BlockState revertTo, long dueTick) {
    }
}
