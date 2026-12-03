package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.team.PlayerRole;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What the points shop sells and what earns points. Shared by the server (prices, limits, awards) and the client
 * (the shop screen lists the same offers and earn table). Points and purchases reset with every round.
 */
public final class ShopCatalog {
    /**
     * One shop entry: {@code limit} purchases per player and round; {@code only} restricts it to one side (null: both);
     * {@code category} and {@code icon} are display keys of the shop screen.
     */
    public record Offer(String id, Item item, int count, int cost, int limit, String category, String icon, PlayerRole only) {
        public ItemStack stack() {
            return new ItemStack(item, count);
        }
    }

    /** A way to earn points and its amount; {@code id} is the display key. */
    public record Earn(String id, int amount) {
    }

    public static final Earn KILL_RUNNER = new Earn("kill_runner", 5);
    public static final Earn KILL_HUNTER = new Earn("kill_hunter", 3);
    public static final Earn ADVANCEMENT = new Earn("advancement", 1);
    public static final Earn SUPPLY_DROP = new Earn("supply_drop", 5);
    /** The duel card replaces the kill points of its fight with these. */
    public static final Earn DUEL_WIN = new Earn("duel_win", 5);
    public static final Earn DUEL_LOSS = new Earn("duel_loss", 2);
    /** Paid to every runner still in the field each {@link #SURVIVE_INTERVAL_TICKS}. */
    public static final Earn SURVIVE = new Earn("survive", 2);
    public static final int SURVIVE_INTERVAL_TICKS = 5 * 60 * 20;

    public static final List<Earn> EARN = List.of(KILL_RUNNER, KILL_HUNTER, ADVANCEMENT, SUPPLY_DROP, DUEL_WIN, DUEL_LOSS, SURVIVE);

    public static final List<Offer> OFFERS = List.of(
            new Offer("diamond_sword", Items.DIAMOND_SWORD, 1, 25, 1, "weapon", "sword", null),
            new Offer("bow", Items.BOW, 1, 18, 1, "weapon", "bow", null),
            new Offer("arrows", Items.ARROW, 16, 6, 2, "weapon", "arrow", null),
            new Offer("ender_pearl", Items.ENDER_PEARL, 1, 8, 3, "consumable", "pearl", null),
            new Offer("golden_apple", Items.GOLDEN_APPLE, 2, 10, 8, "food", "apple", null),
            new Offer("cooked_beef", Items.COOKED_BEEF, 16, 5, 4, "food", "beef", null),
            new Offer("bread", Items.BREAD, 16, 3, 4, "food", "bread", null),
            new Offer("diamond_helmet", Items.DIAMOND_HELMET, 1, 28, 1, "armor", "helmet", null),
            new Offer("diamond_chestplate", Items.DIAMOND_CHESTPLATE, 1, 42, 1, "armor", "chest", null),
            new Offer("diamond_leggings", Items.DIAMOND_LEGGINGS, 1, 38, 1, "armor", "legs", null),
            new Offer("diamond_boots", Items.DIAMOND_BOOTS, 1, 26, 1, "armor", "boots", null),
            new Offer("diamond", Items.DIAMOND, 4, 20, 4, "rare", "gem", null),
            new Offer("totem", Items.TOTEM_OF_UNDYING, 1, 50, 1, "rare", "totem", PlayerRole.RUNNER)
    );

    private ShopCatalog() {
    }

    public static Offer get(String id) {
        for (Offer offer : OFFERS) {
            if (offer.id().equals(id)) {
                return offer;
            }
        }
        return null;
    }
}
