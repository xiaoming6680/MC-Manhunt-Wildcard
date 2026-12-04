package com.xiaoming.hunterwildcard.wildcard.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a supply drop chest holds, rolled when the drop is announced: some diamond gear, two or three items on the route
 * to the End (blaze rods, ender pearls, obsidian, flint and steel), useful supplies and a little junk.
 */
public final class SupplyLoot {
    public static final int MIN_PROGRESSION_STACKS = 2;
    private static final int EXTRA_PROGRESSION_STACKS = 1;
    private static final int MIN_USEFUL_STACKS = 3;
    private static final int EXTRA_USEFUL_STACKS = 3;
    private static final int MIN_JUNK_STACKS = 0;
    private static final int EXTRA_JUNK_STACKS = 2;
    private static final int MAX_HIGHLIGHTS = 4;
    private static final List<LootEntry> RARE_GEAR_POOL = List.of(
            new LootEntry(Items.DIAMOND_SWORD, 1, 1),
            new LootEntry(Items.DIAMOND_AXE, 1, 1),
            new LootEntry(Items.DIAMOND_PICKAXE, 1, 1),
            new LootEntry(Items.DIAMOND_SPEAR, 1, 1),
            new LootEntry(Items.MACE, 1, 1),
            new LootEntry(Items.DIAMOND_HELMET, 1, 1),
            new LootEntry(Items.DIAMOND_CHESTPLATE, 1, 1),
            new LootEntry(Items.DIAMOND_LEGGINGS, 1, 1),
            new LootEntry(Items.DIAMOND_BOOTS, 1, 1)
    );
    private static final List<LootEntry> USEFUL_LOOT_POOL = List.of(
            new LootEntry(Items.COOKED_BEEF, 5, 10),
            new LootEntry(Items.COOKED_PORKCHOP, 5, 10),
            new LootEntry(Items.COOKED_CHICKEN, 5, 10),
            new LootEntry(Items.GOLDEN_CARROT, 3, 6),
            new LootEntry(Items.GOLDEN_APPLE, 1, 2),
            new LootEntry(Items.ENCHANTED_GOLDEN_APPLE, 1, 1),
            new LootEntry(Items.ARROW, 16, 40),
            new LootEntry(Items.SPECTRAL_ARROW, 6, 14),
            new LootEntry(Items.IRON_INGOT, 4, 10),
            new LootEntry(Items.DIAMOND, 1, 2),
            new LootEntry(Items.IRON_SWORD, 1, 1),
            new LootEntry(Items.IRON_AXE, 1, 1),
            new LootEntry(Items.IRON_CHESTPLATE, 1, 1),
            new LootEntry(Items.SHIELD, 1, 1),
            new LootEntry(Items.BOW, 1, 1),
            new LootEntry(Items.CROSSBOW, 1, 1),
            new LootEntry(Items.WATER_BUCKET, 1, 1),
            new LootEntry(Items.LAVA_BUCKET, 1, 1),
            new LootEntry(Items.MILK_BUCKET, 1, 1),
            new LootEntry(Items.HONEY_BOTTLE, 2, 5),
            new LootEntry(Items.TORCH, 12, 32),
            new LootEntry(Items.OAK_PLANKS, 12, 32),
            new LootEntry(Items.COBBLESTONE, 12, 32),
            new LootEntry(Items.WIND_CHARGE, 2, 5),
            new LootEntry(Items.EXPERIENCE_BOTTLE, 4, 10),
            new LootEntry(Items.FIREWORK_ROCKET, 4, 10)
    );
    /** The route to the End; every chest holds two or three of these. */
    public static final List<Item> PROGRESSION_ITEMS = List.of(Items.BLAZE_ROD, Items.ENDER_PEARL, Items.OBSIDIAN,
            Items.FLINT_AND_STEEL);
    private static final List<LootEntry> PROGRESSION_LOOT_POOL = List.of(
            new LootEntry(Items.BLAZE_ROD, 2, 5),
            new LootEntry(Items.ENDER_PEARL, 2, 5),
            new LootEntry(Items.OBSIDIAN, 4, 10),
            new LootEntry(Items.FLINT_AND_STEEL, 1, 1)
    );
    private static final List<LootEntry> JUNK_LOOT_POOL = List.of(
            new LootEntry(Items.ROTTEN_FLESH, 3, 8),
            new LootEntry(Items.POISONOUS_POTATO, 2, 6),
            new LootEntry(Items.SPIDER_EYE, 2, 5),
            new LootEntry(Items.STICK, 8, 20),
            new LootEntry(Items.BOWL, 2, 6),
            new LootEntry(Items.GRAVEL, 12, 32),
            new LootEntry(Items.DIRT, 12, 32),
            new LootEntry(Items.STRING, 4, 10),
            new LootEntry(Items.BONE, 4, 10),
            new LootEntry(Items.COBWEB, 2, 5)
    );

    /** Items worth showing on the HUD. */
    private static final Set<Item> HIGHLIGHT_ITEMS = Set.of(
            Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE, Items.DIAMOND_SPEAR, Items.MACE,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE, Items.DIAMOND, Items.ENDER_PEARL, Items.BLAZE_ROD);

    private SupplyLoot() {
    }

    static List<ItemStack> highlights(List<ItemStack> loot) {
        List<ItemStack> shown = new ArrayList<>();
        for (ItemStack stack : loot) {
            if (HIGHLIGHT_ITEMS.contains(stack.getItem())) {
                shown.add(stack);
            }
        }
        shown.sort((p, q) -> Integer.compare(rank(p.getItem()), rank(q.getItem())));
        return shown.size() > MAX_HIGHLIGHTS ? List.copyOf(shown.subList(0, MAX_HIGHLIGHTS)) : shown;
    }

    private static int rank(Item item) {
        if (item == Items.ENCHANTED_GOLDEN_APPLE || item == Items.MACE) {
            return 0;
        }
        if (item == Items.GOLDEN_APPLE || item == Items.DIAMOND || item == Items.ENDER_PEARL || item == Items.BLAZE_ROD) {
            return 2;
        }
        return 1;
    }

    public static List<ItemStack> roll(Random random) {
        List<ItemStack> loot = new ArrayList<>();
        List<LootEntry> gear = new ArrayList<>(RARE_GEAR_POOL);
        Collections.shuffle(gear, random);
        int gearCount = Math.min(gear.size(), randomRareGearCount(random));
        for (int i = 0; i < gearCount; i++) {
            loot.add(gear.get(i).createStack(random));
        }
        List<LootEntry> progression = new ArrayList<>(PROGRESSION_LOOT_POOL);
        Collections.shuffle(progression, random);
        int progressionCount = Math.min(progression.size(), MIN_PROGRESSION_STACKS + random.nextInt(EXTRA_PROGRESSION_STACKS + 1));
        for (int i = 0; i < progressionCount; i++) {
            loot.add(progression.get(i).createStack(random));
        }
        List<LootEntry> useful = new ArrayList<>(USEFUL_LOOT_POOL);
        Collections.shuffle(useful, random);
        int usefulCount = Math.min(useful.size(), MIN_USEFUL_STACKS + random.nextInt(EXTRA_USEFUL_STACKS + 1));
        for (int i = 0; i < usefulCount; i++) {
            loot.add(useful.get(i).createStack(random));
        }
        List<LootEntry> junk = new ArrayList<>(JUNK_LOOT_POOL);
        Collections.shuffle(junk, random);
        int junkCount = Math.min(junk.size(), MIN_JUNK_STACKS + random.nextInt(EXTRA_JUNK_STACKS + 1));
        for (int i = 0; i < junkCount; i++) {
            loot.add(junk.get(i).createStack(random));
        }
        return loot;
    }

    /** Diamond gear pieces in one chest: none 20%, one 50%, two 30%. */
    private static int randomRareGearCount(Random random) {
        int roll = random.nextInt(100);
        if (roll < 20) {
            return 0;
        }
        if (roll < 70) {
            return 1;
        }
        return 2;
    }

    /** The route to the End that a chest called with the shop's Supply Flare leaves out, so buying a flare skips none of it. */
    private static final Set<Item> FLARE_EXCLUDED = Set.of(Items.BLAZE_ROD, Items.ENDER_PEARL, Items.OBSIDIAN);

    /** A chest called with the shop's Supply Flare: like any chest, without blaze rods, ender pearls and obsidian. */
    public static List<ItemStack> rollFlare(Random random) {
        List<ItemStack> loot = roll(random);
        loot.removeIf(stack -> FLARE_EXCLUDED.contains(stack.getItem()));
        return loot;
    }

    private record LootEntry(Item item, int minCount, int maxCount) {
        private ItemStack createStack(Random random) {
            int count = minCount == maxCount ? minCount : minCount + random.nextInt(maxCount - minCount + 1);
            return new ItemStack(item, count);
        }
    }
}
