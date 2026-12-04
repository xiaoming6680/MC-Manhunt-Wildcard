package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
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
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * 「丰收」: the speedrun's resources come faster while the card runs.
 *
 * <ul>
 *   <li>Every blaze drops several rods, every enderman drops ender pearls and piglins often barter a stack of pearls
 *       ({@code BlazeRodLootMixin} and {@code PiglinBarterMixin} ask {@link #settings()}; while the card runs it takes
 *       precedence over the blaze rod chance setting).</li>
 *   <li>Breaking an ore also breaks the whole connected vein of the same ore (diagonals count, deepslate variants count
 *       as the same ore), up to {@link #VEIN_LIMIT} blocks, and iron, gold and copper ores drop ingots instead of raw
 *       metal.</li>
 * </ul>
 *
 * <p>Only blocks the held tool can actually harvest are taken. Each extra block is broken the way the player would
 * break it by hand: the tool loses durability per block (Unbreaking applies), Fortune and Silk Touch shape the drops,
 * other mods' break checks run, and blocks under spawn protection or outside the world border are skipped. The vein
 * stops when the tool breaks.</p>
 *
 * <p>Ingots replace raw metal one for one, so Fortune multiplies ingots exactly as vanilla multiplies raw metal; Silk
 * Touch still drops the ore block. The swap happens in the loot table drop event, which also covers the block the
 * player broke by hand.</p>
 */
public class HarvestRule implements WildcardRule {
    /** Most blocks one vein break takes, the block the player broke included. */
    public static final int VEIN_LIMIT = 64;
    private static final Identifier BLAZE_TABLE = Identifier.withDefaultNamespace("entities/blaze");
    private static final Identifier ENDERMAN_TABLE = Identifier.withDefaultNamespace("entities/enderman");
    /** By id rather than {@code BlockTags} fields: 26.2 no longer has the coal and diamond ore fields. */
    private static final List<TagKey<Block>> ORE_KINDS = List.of(oreTag("coal_ores"), oreTag("iron_ores"), oreTag("copper_ores"),
            oreTag("gold_ores"), oreTag("redstone_ores"), oreTag("lapis_ores"), oreTag("diamond_ores"), oreTag("emerald_ores"));
    private static final Map<Item, Item> SMELTED = Map.of(Items.RAW_IRON, Items.IRON_INGOT, Items.RAW_GOLD, Items.GOLD_INGOT,
            Items.RAW_COPPER, Items.COPPER_INGOT);

    /** The running card's context, or null while the card is not running; read by the mixins and the loot event. */
    private static volatile GameContext running;

    /** True while this rule breaks the extra blocks of a vein, whose own break events must not start another vein. */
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

    /** The running card's settings, or null while the card is not running. */
    public static ModConfig settings() {
        GameContext context = running;
        return context == null ? null : context.getConfig();
    }

    @Override
    public void onStart(GameContext context) {
        running = context;
    }

    @Override
    public void onStop(GameContext context) {
        running = null;
    }

    @Override
    public void onBlockBroken(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        if (chaining || !isOre(state) || player.isCreative() || !player.hasCorrectToolForDrops(state)) {
            return;
        }
        chaining = true;
        try {
            boolean hadTool = !player.getMainHandItem().isEmpty();
            for (BlockPos target : vein(world, pos, state)) {
                if (hadTool && player.getMainHandItem().isEmpty()) {
                    return;
                }
                breakIfLegal(player, world, target);
            }
        } finally {
            chaining = false;
        }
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

    /**
     * Rewrites one mob's loot while the card runs: a blaze's rods become a fixed roll between the minimum and maximum,
     * an enderman's pearls become the set amount. Other loot is kept. Returns false (and leaves the list alone) for
     * any other mob or loot table.
     */
    public static boolean rewriteMobLoot(LivingEntity entity, ResourceKey<LootTable> key, List<ItemStack> drops) {
        ModConfig config = settings();
        if (config == null) {
            return false;
        }
        RandomSource random = entity.getRandom();
        if (entity instanceof Blaze && key.identifier().equals(BLAZE_TABLE)) {
            drops.removeIf(stack -> stack.is(Items.BLAZE_ROD));
            int span = config.harvestBlazeRodMax - config.harvestBlazeRodMin;
            drops.add(new ItemStack(Items.BLAZE_ROD, config.harvestBlazeRodMin + (span > 0 ? random.nextInt(span + 1) : 0)));
            return true;
        }
        if (entity instanceof EnderMan && key.identifier().equals(ENDERMAN_TABLE)) {
            drops.removeIf(stack -> stack.is(Items.ENDER_PEARL));
            drops.add(new ItemStack(Items.ENDER_PEARL, config.harvestEnderPearls));
            return true;
        }
        return false;
    }

    /** A barter result while the card runs: a stack of pearls by chance, or null to leave the barter alone. */
    public static List<ItemStack> barter(RandomSource random) {
        ModConfig config = settings();
        if (config == null || random.nextInt(100) >= config.harvestBarterPearlChancePercent) {
            return null;
        }
        int span = config.harvestBarterPearlMax - config.harvestBarterPearlMin;
        return List.of(new ItemStack(Items.ENDER_PEARL, config.harvestBarterPearlMin + (span > 0 ? random.nextInt(span + 1) : 0)));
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

    private static void breakIfLegal(ServerPlayer player, ServerLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(world, pos) < 0.0F || state.hasBlockEntity()) {
            return;
        }
        if (!player.hasCorrectToolForDrops(state) || world.isOutsideBuildHeight(pos) || !world.mayInteract(player, pos)) {
            return;
        }
        // The vanilla break path: tool durability, enchanted drops, experience, statistics and break events.
        player.gameMode.destroyBlock(pos);
    }

    private static TagKey<Block> oreTag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(path));
    }
}
