package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * Chain mining. Breaking an ore also breaks the whole connected vein of the same ore (diagonals count, deepslate
 * variants count as the same ore), up to {@link #VEIN_LIMIT} blocks; iron, gold and copper ores broken by a
 * participant while the card runs drop ingots instead of raw metal. Breaking any other block clears the 3x3x3 volume
 * in front of it along the player's look direction (the broken block's layer plus two more).
 *
 * <p>Only blocks the held tool can actually harvest are taken, and anything unbreakable or with a block entity
 * (chests, spawners...) is left alone. Each extra block is broken the way the player would break it by hand: the tool
 * loses durability per block (Unbreaking applies), enchantments such as Fortune and Silk Touch shape the drops, other
 * mods' break checks run, and blocks under spawn protection or outside the world border are skipped. The chain stops
 * when the tool breaks.</p>
 *
 * <p>Ingots replace raw metal one for one, so Fortune multiplies ingots exactly as vanilla multiplies raw metal; Silk
 * Touch still drops the ore block. The swap happens in the loot table drop event, which also covers the block the
 * player broke by hand.</p>
 */
public class ChainMiningRule implements WildcardRule {
    private static final int DEPTH = 3;
    /** Most blocks one vein break takes, the block the player broke included. */
    public static final int VEIN_LIMIT = 64;
    private static final List<TagKey<Block>> ORE_KINDS = List.of(tag("coal_ores"), tag("iron_ores"), tag("copper_ores"),
            tag("gold_ores"), tag("redstone_ores"), tag("lapis_ores"), tag("diamond_ores"), tag("emerald_ores"));
    private static final Map<Item, Item> SMELTED = Map.of(Items.RAW_IRON, Items.IRON_INGOT, Items.RAW_GOLD, Items.GOLD_INGOT,
            Items.RAW_COPPER, Items.COPPER_INGOT);

    /** The running card's context, or null; read by the loot event. */
    private static volatile GameContext running;

    /** True while this rule breaks the extra blocks, whose own break events must not start another chain. */
    private boolean chaining;

    public static void registerEvents() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> running = null);
        LootTableEvents.MODIFY_DROPS.register((table, lootContext, drops) -> {
            GameContext context = running;
            if (context == null || !(lootContext.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof ServerPlayer player)
                    || !context.getParticipants().contains(player)) {
                return;
            }
            BlockState state = lootContext.getOptionalParameter(LootContextParams.BLOCK_STATE);
            if (state != null && isOre(state)) {
                smelt(drops);
            }
        });
    }

    @Override
    public void onStart(GameContext context) {
        running = context;
    }

    @Override
    public void onStop(GameContext context) {
        running = null;
    }

    /** Swaps raw iron, gold and copper for ingots, count for count. */
    public static void smelt(List<ItemStack> drops) {
        drops.replaceAll(stack -> {
            Item ingot = SMELTED.get(stack.getItem());
            return ingot == null ? stack : new ItemStack(ingot, stack.getCount());
        });
    }

    /** True for the ores a vein break follows. */
    public static boolean isOre(BlockState state) {
        return kindOf(state) != null || state.is(Blocks.NETHER_QUARTZ_ORE);
    }

    private static TagKey<Block> kindOf(BlockState state) {
        for (TagKey<Block> kind : ORE_KINDS) {
            if (state.is(kind)) {
                return kind;
            }
        }
        return null;
    }

    private static boolean sameOre(BlockState first, BlockState other) {
        TagKey<Block> kind = kindOf(first);
        return kind != null ? other.is(kind) : other.is(first.getBlock());
    }

    @Override
    public void onBlockBroken(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        if (chaining) {
            return;
        }
        chaining = true;
        try {
            if (isOre(state)) {
                breakAll(player, world, vein(world, pos, state));
            } else {
                breakAll(player, world, volumeAhead(player, pos));
            }
        } finally {
            chaining = false;
        }
    }

    /**
     * The connected blocks of the same ore around {@code start} (which is already broken), nearest first, at most
     * {@link #VEIN_LIMIT} - 1 of them.
     */
    public static List<BlockPos> vein(ServerLevel world, BlockPos start, BlockState ore) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty() && found.size() < VEIN_LIMIT - 1) {
            BlockPos at = queue.poll();
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (found.size() >= VEIN_LIMIT - 1) {
                    break;
                }
                BlockPos candidate = next.immutable();
                if (seen.add(candidate) && world.isLoaded(candidate) && sameOre(ore, world.getBlockState(candidate))) {
                    found.add(candidate);
                    queue.add(candidate);
                }
            }
        }
        return found;
    }

    private static List<BlockPos> volumeAhead(ServerPlayer player, BlockPos pos) {
        Direction facing = Direction.getApproximateNearest(player.getViewVector(1.0F));
        BlockPos center = pos.relative(facing);
        List<BlockPos> volume = new ArrayList<>();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                for (int depth = -1; depth < DEPTH - 1; depth++) {
                    BlockPos target = offset(center, facing, a, b, depth);
                    if (!target.equals(pos)) {
                        volume.add(target);
                    }
                }
            }
        }
        return volume;
    }

    private static void breakAll(ServerPlayer player, ServerLevel world, List<BlockPos> targets) {
        boolean hadTool = !player.getMainHandItem().isEmpty();
        for (BlockPos target : targets) {
            if (hadTool && player.getMainHandItem().isEmpty()) {
                return;
            }
            breakIfLegal(player, world, target);
        }
    }

    private static BlockPos offset(BlockPos center, Direction facing, int a, int b, int depth) {
        BlockPos forward = center.relative(facing, depth);
        return switch (facing.getAxis()) {
            case X -> forward.offset(0, a, b);
            case Y -> forward.offset(a, 0, b);
            case Z -> forward.offset(a, b, 0);
        };
    }

    private static void breakIfLegal(ServerPlayer player, ServerLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() && state.getCollisionShape(world, pos).isEmpty()) {
            return;
        }
        if (state.getDestroySpeed(world, pos) < 0.0F || state.hasBlockEntity()) {
            return;
        }
        if (!player.hasCorrectToolForDrops(state) || world.isOutsideBuildHeight(pos) || !world.mayInteract(player, pos)) {
            return;
        }
        // The vanilla break path: tool durability, enchanted drops, experience, statistics and break events.
        player.gameMode.destroyBlock(pos);
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(path));
    }
}
