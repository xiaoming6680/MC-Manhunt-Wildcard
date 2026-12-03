package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Harvest: while the card runs, every blaze drops several rods, every enderman drops ender pearls, piglins often
 * barter a stack of pearls, and iron, gold, copper, coal and diamond ores drop several times their usual loot.
 *
 * <p>Mob drops and bartering are changed in {@code BlazeRodLootMixin} and {@code PiglinBarterMixin}, which ask
 * {@link #settings()}; while the card runs it takes precedence over the blaze rod chance setting. Ore drops are added
 * on top of the vanilla drop when a participant breaks the block with a suitable tool.</p>
 */
public class HarvestRule implements WildcardRule {
    private static final Identifier BLAZE_TABLE = Identifier.withDefaultNamespace("entities/blaze");
    private static final Identifier ENDERMAN_TABLE = Identifier.withDefaultNamespace("entities/enderman");
    /** By id rather than {@code BlockTags} fields: 26.2 no longer has the coal and diamond ore fields. */
    private static final List<TagKey<Block>> ORES = List.of(oreTag("iron_ores"), oreTag("gold_ores"), oreTag("copper_ores"),
            oreTag("coal_ores"), oreTag("diamond_ores"));
    /** The running card's settings, or null while the card is not running. */
    private static volatile ModConfig running;

    public static void registerEvents() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> running = null);
    }

    public static ModConfig settings() {
        return running;
    }

    @Override
    public void onStart(GameContext context) {
        running = context.getConfig();
    }

    @Override
    public void onStop(GameContext context) {
        running = null;
    }

    /** True for the ores the card multiplies. */
    public static boolean isHarvestOre(BlockState state) {
        for (TagKey<Block> ores : ORES) {
            if (state.is(ores)) {
                return true;
            }
        }
        return false;
    }

    private static TagKey<Block> oreTag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(path));
    }

    @Override
    public void onBlockBroken(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        if (!isHarvestOre(state) || player.isCreative() || !player.hasCorrectToolForDrops(state)) {
            return;
        }
        int extra = context.getConfig().harvestOreMultiplier - 1;
        if (extra <= 0) {
            return;
        }
        List<ItemStack> drops = Block.getDrops(state, world, pos, null, player, player.getMainHandItem());
        for (int i = 0; i < extra; i++) {
            for (ItemStack drop : drops) {
                Block.popResource(world, pos, drop.copy());
            }
        }
    }

    /**
     * Rewrites one mob's loot while the card runs: a blaze's rods become a fixed roll between the minimum and maximum,
     * an enderman's pearls become the set amount. Other loot is kept. Returns false (and leaves the list alone) for
     * any other mob or loot table.
     */
    public static boolean rewriteMobLoot(LivingEntity entity, ResourceKey<LootTable> key, List<ItemStack> drops) {
        ModConfig config = running;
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
        ModConfig config = running;
        if (config == null || random.nextInt(100) >= config.harvestBarterPearlChancePercent) {
            return null;
        }
        int span = config.harvestBarterPearlMax - config.harvestBarterPearlMin;
        return List.of(new ItemStack(Items.ENDER_PEARL, config.harvestBarterPearlMin + (span > 0 ? random.nextInt(span + 1) : 0)));
    }
}
