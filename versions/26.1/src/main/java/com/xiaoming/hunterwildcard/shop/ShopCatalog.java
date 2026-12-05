package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
 * <p>Every offer is complete on its own: one purchase is enough to use it, nothing has to be combined. Offers whose
 * effect helps the whole side are sold once per side ({@link Offer#teamLimit()}) and priced for the side. The
 * runners' offers help them get away or stay in the round, the hunters' offers help them find and reach the runners.
 * Prices and whole categories can be changed in the config file ({@code shopPrices}, {@code shopCategories}).</p>
 */
public final class ShopCatalog {
    /**
     * One shop entry. {@code factory} makes the bought stack, or is null for an offer that takes effect when it is
     * bought; {@code limit} counts purchases per player and round, or per side when {@code teamLimit} is set;
     * {@code only} restricts it to one side (null: both); {@code nameKey} is the full translation key of its name;
     * {@code category} and {@code icon} are display keys of the shop screen.
     */
    public record Offer(String id, Supplier<ItemStack> factory, String nameKey, int cost, int limit, boolean teamLimit,
                        PlayerRole only, String category, String icon) {
        /** True when buying the offer applies its effect at once instead of handing over an item. */
        public boolean instant() {
            return factory == null;
        }

        public ItemStack stack() {
            return factory == null ? ItemStack.EMPTY : factory.get();
        }

        public int count() {
            return factory == null ? 1 : stack().getCount();
        }

        /** Full translation key of the line that says in which situation the offer helps. */
        public String whenKey() {
            return HunterWildcardText.key("shop.when." + id);
        }

        /** Full translation key of the short line on the quick-buy plate that says what the offer does. */
        public String effectKey() {
            return HunterWildcardText.key("shop.effect." + id);
        }

        /** Full translation key of what the offer does. */
        public String loreKey() {
            return HunterWildcardText.key("item.shop." + id + ".lore");
        }
    }

    /** A way to earn points and its amount; {@code id} is the display key. */
    public record Earn(String id, int amount) {
    }

    public static final Earn KILL_RUNNER = new Earn("kill_runner", 5);
    public static final Earn KILL_HUNTER = new Earn("kill_hunter", 3);
    /** Paid to every other hunter of the round when a runner dies. */
    public static final Earn TEAM_KILL = new Earn("team_kill", 2);
    public static final Earn ADVANCEMENT = new Earn("advancement", 1);
    public static final Earn SUPPLY_DROP = new Earn("supply_drop", 5);
    /** The duel card replaces the kill points of its fight with these. */
    public static final Earn DUEL_WIN = new Earn("duel_win", 5);
    public static final Earn DUEL_LOSS = new Earn("duel_loss", 2);
    /** Paid to every runner still in the field each {@link #INCOME_INTERVAL_TICKS}. */
    public static final Earn SURVIVE = new Earn("survive", 2);
    /** Paid to every hunter of the round each {@link #INCOME_INTERVAL_TICKS}. */
    public static final Earn HUNT = new Earn("hunt", 2);
    public static final int INCOME_INTERVAL_TICKS = 5 * 60 * 20;

    public static final List<Earn> EARN = List.of(KILL_RUNNER, KILL_HUNTER, TEAM_KILL, ADVANCEMENT, SUPPLY_DROP, DUEL_WIN,
            DUEL_LOSS, SURVIVE, HUNT);

    /** A hunter's later runner kills in the same round pay one point less each, down to this. */
    public static final int KILL_RUNNER_MIN = 3;
    /** The side with fewer players earns this many times the points (rounded half up). */
    public static final double CATCH_UP_MULTIPLIER = 1.5;

    /** Categories in shop order; each can be switched off in the config file. */
    public static final List<String> CATEGORIES = List.of("gadget", "life", "potion", "supply", "wildcard");

    private static final PlayerRole RUNNER = PlayerRole.RUNNER;
    private static final PlayerRole HUNTER = PlayerRole.HUNTER;

    public static final List<Offer> OFFERS = List.of(
            // Runners
            item("decoy", () -> ShopItems.DECOY, 1, 10, 3, RUNNER, "gadget", "decoy"),
            item("flashbang", () -> ShopItems.FLASHBANG, 1, 8, 3, RUNNER, "gadget", "flash"),
            item("cloak", () -> ShopItems.CLOAK, 1, 15, 2, RUNNER, "gadget", "cloak"),
            item("evac", () -> ShopItems.EVAC, 1, 25, 1, RUNNER, "gadget", "evac"),
            instant("extra_life", 15, 1, false, RUNNER, "life", "life"),
            instant("team_life", 28, 1, true, RUNNER, "life", "team_life"),
            item("recall", () -> ShopItems.RECALL, 1, 25, 2, RUNNER, "life", "recall"),
            // Hunters
            item("pulse", () -> ShopItems.PULSE, 1, 10, 3, HUNTER, "gadget", "pulse"),
            item("slow_splash", () -> ShopItems.SLOW_SPLASH, 2, 6, 3, HUNTER, "potion", "slow"),
            chaseSwiftness(),
            item("raid", () -> ShopItems.RAID, 1, 25, 1, HUNTER, "gadget", "raid"),
            instant("instant_respawn", 4, 5, false, HUNTER, "life", "respawn"),
            instant("rift_tracker", 15, 1, true, HUNTER, "gadget", "tracker"),
            // Both sides
            item("pick_wildcard", () -> ShopItems.PICK_WILDCARD, 1, 20, 1, null, "wildcard", "pick_card"),
            vanilla("ender_pearl", Items.ENDER_PEARL, 4, 6, 2, "supply", "pearl"),
            vanilla("golden_apple", Items.GOLDEN_APPLE, 2, 8, 3, "supply", "apple"),
            item("supply_flare", () -> ShopItems.SUPPLY_FLARE, 1, 15, 1, null, "supply", "flare")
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

    private static Offer vanilla(String id, Item item, int count, int cost, int limit, String category, String icon) {
        return new Offer(id, () -> new ItemStack(item, count), item.getDescriptionId(), cost, limit, false, null, category, icon);
    }

    /** One of the shop's own items; {@code count} of them per purchase. */
    private static Offer item(String id, Supplier<Item> item, int count, int cost, int limit, PlayerRole only, String category,
                              String icon) {
        return new Offer(id, () -> ShopItems.create(item.get(), count), "item.hunterwildcard." + id, cost, limit, false, only,
                category, icon);
    }

    private static Offer instant(String id, int cost, int limit, boolean teamLimit, PlayerRole only, String category, String icon) {
        return new Offer(id, null, HunterWildcardText.key("item.shop." + id), cost, limit, teamLimit, only, category, icon);
    }

    /** Speed III and Jump Boost II for two minutes, in one potion with its own name. */
    private static Offer chaseSwiftness() {
        String nameKey = HunterWildcardText.key("item.shop.chase_swiftness");
        Supplier<ItemStack> factory = () -> {
            ItemStack stack = new ItemStack(Items.POTION);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0x1F8FD6), List.of(
                    new MobEffectInstance(MobEffects.SPEED, 2 * 60 * 20, 2),
                    new MobEffectInstance(MobEffects.JUMP_BOOST, 2 * 60 * 20, 1)), Optional.empty()));
            stack.set(DataComponents.ITEM_NAME, Component.translatable(nameKey));
            return stack;
        };
        return new Offer("chase_swiftness", factory, nameKey, 8, 2, false, HUNTER, "potion", "potion_chase");
    }
}
