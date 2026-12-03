package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * What the points shop sells and what earns points. Shared by the server (prices, limits, awards) and the client
 * (the shop screen lists the same offers and earn table). Points and purchases reset with every round.
 *
 * <p>The shop adds decisions to the chase rather than shortcuts: combat gear stops at iron (diamonds are left for
 * players to mine), the runners' offers help them get away and the hunters' offers help them catch up. Prices and
 * whole categories can be changed in the config file ({@code shopPrices}, {@code shopCategories}).</p>
 */
public final class ShopCatalog {
    /**
     * One shop entry: {@code limit} purchases per player and round; {@code only} restricts it to one side (null: both);
     * {@code nameKey} is the full translation key of its name; {@code category} and {@code icon} are display keys of
     * the shop screen.
     */
    public record Offer(String id, Supplier<ItemStack> factory, String nameKey, int cost, int limit, String category, String icon,
                        PlayerRole only) {
        public ItemStack stack() {
            return factory.get();
        }

        public int count() {
            return stack().getCount();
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

    /** A hunter's later runner kills in the same round pay one point less each, down to this. */
    public static final int KILL_RUNNER_MIN = 3;
    /** The side with fewer players earns this many times the points (rounded half up). */
    public static final double CATCH_UP_MULTIPLIER = 1.5;

    /** Categories in shop order; each can be switched off in the config file. */
    public static final List<String> CATEGORIES = List.of("food", "weapon", "armor", "consumable", "potion", "gadget", "wildcard", "rare");

    public static final List<Offer> OFFERS = List.of(
            vanilla("bread", Items.BREAD, 16, 2, 4, "food", "bread", null),
            vanilla("cooked_beef", Items.COOKED_BEEF, 16, 4, 4, "food", "beef", null),
            vanilla("golden_apple", Items.GOLDEN_APPLE, 1, 8, 3, "food", "apple", null),
            vanilla("ender_pearl", Items.ENDER_PEARL, 2, 6, 3, "consumable", "pearl", null),
            vanilla("arrows", Items.ARROW, 16, 4, 3, "weapon", "arrow", null),
            vanilla("bow", Items.BOW, 1, 10, 1, "weapon", "bow", null),
            vanilla("iron_sword", Items.IRON_SWORD, 1, 6, 1, "weapon", "isword", null),
            vanilla("iron_helmet", Items.IRON_HELMET, 1, 6, 1, "armor", "helmet", null),
            vanilla("iron_chestplate", Items.IRON_CHESTPLATE, 1, 10, 1, "armor", "chest", null),
            vanilla("iron_leggings", Items.IRON_LEGGINGS, 1, 9, 1, "armor", "legs", null),
            vanilla("iron_boots", Items.IRON_BOOTS, 1, 7, 1, "armor", "boots", null),
            potion("escape_swiftness", MobEffects.SPEED, 3 * 60 * 20, 0, 0x33EBFF, 8, 2, "potion_speed", PlayerRole.RUNNER),
            potion("escape_invisibility", MobEffects.INVISIBILITY, 60 * 20, 0, 0xF6F6F6, 12, 1, "potion_invis", PlayerRole.RUNNER),
            potion("chase_swiftness", MobEffects.SPEED, 90 * 20, 1, 0x1F8FD6, 10, 2, "potion_chase", PlayerRole.HUNTER),
            potion("chase_fire_resistance", MobEffects.FIRE_RESISTANCE, 3 * 60 * 20, 0, 0xFF9900, 8, 2, "potion_fire", PlayerRole.HUNTER),
            modItem("supply_flare", () -> ShopItems.SUPPLY_FLARE, 20, 1, "gadget", "flare", null),
            modItem("signal_jammer", () -> ShopItems.SIGNAL_JAMMER, 15, 2, "gadget", "jammer", PlayerRole.RUNNER),
            modItem("wildcard_foresight", () -> ShopItems.WILDCARD_FORESIGHT, 10, 2, "wildcard", "foresight", PlayerRole.RUNNER),
            modItem("rift_tracker", () -> ShopItems.RIFT_TRACKER, 15, 1, "gadget", "tracker", PlayerRole.HUNTER),
            modItem("wildcard_reroll", () -> ShopItems.WILDCARD_REROLL, 30, 1, "wildcard", "reroll", null),
            modItem("wildcard_hasten", () -> ShopItems.WILDCARD_HASTEN, 20, 1, "wildcard", "hasten", null),
            vanilla("totem", Items.TOTEM_OF_UNDYING, 1, 40, 1, "rare", "totem", PlayerRole.RUNNER)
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

    /**
     * Price of an offer under the given overrides (offer id -> points), or -1 when the offer is not on sale: its
     * category is switched off. Overrides outside 0..999 are ignored.
     */
    public static int price(Offer offer, Map<String, Integer> prices, Map<String, Boolean> categories) {
        if (categories != null && Boolean.FALSE.equals(categories.get(offer.category()))) {
            return -1;
        }
        Integer custom = prices == null ? null : prices.get(offer.id());
        return custom != null && custom >= 0 && custom <= 999 ? custom : offer.cost();
    }

    private static Offer vanilla(String id, Item item, int count, int cost, int limit, String category, String icon, PlayerRole only) {
        return new Offer(id, () -> new ItemStack(item, count), item.getDescriptionId(), cost, limit, category, icon, only);
    }

    /** A potion with one effect and its own name; the tooltip shows the effect and its length as usual. */
    private static Offer potion(String id, Holder<MobEffect> effect, int ticks, int amplifier, int color, int cost, int limit,
                                String icon, PlayerRole only) {
        String nameKey = HunterWildcardText.key("item.shop." + id);
        Supplier<ItemStack> factory = () -> {
            ItemStack stack = new ItemStack(Items.POTION);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(color),
                    List.of(new MobEffectInstance(effect, ticks, amplifier)), Optional.empty()));
            stack.set(DataComponents.ITEM_NAME, Component.translatable(nameKey));
            return stack;
        };
        return new Offer(id, factory, nameKey, cost, limit, "potion", icon, only);
    }

    private static Offer modItem(String id, Supplier<Item> item, int cost, int limit, String category, String icon, PlayerRole only) {
        return new Offer(id, () -> ShopItems.create(item.get()), "item.hunterwildcard." + id, cost, limit, category, icon, only);
    }
}
