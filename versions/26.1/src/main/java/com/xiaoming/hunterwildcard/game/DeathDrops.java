package com.xiaoming.hunterwildcard.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The PARTIAL death drop: a fixed share of the slots that hold an item drops, whole slots picked at random, and the rest
 * comes back with the respawn. A fixed share and not a chance per slot, so a death never drops everything or nothing by
 * luck; when the share is not a whole number of slots, one more slot drops with the chance of the fraction, so on
 * average exactly the share drops.
 */
public final class DeathDrops {
    private DeathDrops() {
    }

    /**
     * Slots of {@code inventory} (armour and offhand included) that take part in the draw: those holding an item that is
     * not on {@code keepIds} and is not {@code excluded}.
     */
    public static List<Integer> candidates(Inventory inventory, Collection<String> keepIds, Predicate<ItemStack> excluded) {
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && !excluded.test(stack)
                    && !keepIds.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) {
                slots.add(slot);
            }
        }
        return slots;
    }

    /** How many of {@code candidates} slots drop at {@code percent}: the whole part, plus one with the fraction's chance. */
    public static int count(int candidates, int percent, RandomSource random) {
        if (candidates <= 0 || percent <= 0) {
            return 0;
        }
        int share = candidates * Math.min(100, percent);
        int whole = share / 100;
        return whole + (random.nextInt(100) < share % 100 ? 1 : 0);
    }

    /** The slots that drop: {@link #count} of the candidates, picked at random. */
    public static Set<Integer> pick(List<Integer> candidates, int percent, RandomSource random) {
        List<Integer> pool = new ArrayList<>(candidates);
        int drop = count(pool.size(), percent, random);
        Set<Integer> picked = new HashSet<>();
        for (int i = 0; i < drop; i++) {
            picked.add(pool.remove(random.nextInt(pool.size())));
        }
        return picked;
    }
}
