package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * The shop's own items (26.x): each has its own id, name, texture, tooltip and effect, used with right-click.
 *
 * <ul>
 *   <li>Every bought stack, the shop's own items and plain items such as ender pearls alike, carries the id of the
 *       round it was bought in. The shop's own items only work in that round, and every bought stack is deleted from
 *       inventories once a new round starts. Bought stacks are no crafting ingredient (shop pearls make no Eyes of
 *       Ender).</li>
 *   <li>The effect runs on the server ({@link ShopEffects}); the item is used up only when the effect took place,
 *       otherwise the player is told why and keeps it. An effect that needs a choice or a few seconds of channelling
 *       takes the item when it completes.</li>
 * </ul>
 */
public final class ShopItems {
    private static final String ROUND_KEY = "hunterwildcard_shop_round";

    public static final Item DECOY = register("decoy", Rarity.UNCOMMON);
    public static final Item FLASHBANG = register("flashbang", Rarity.UNCOMMON);
    public static final Item CLOAK = register("cloak", Rarity.RARE);
    public static final Item EVAC = register("evac", Rarity.RARE);
    public static final Item RECALL = register("recall", Rarity.RARE);
    public static final Item PULSE = register("pulse", Rarity.UNCOMMON);
    public static final Item SLOW_SPLASH = register("slow_splash", Rarity.COMMON);
    public static final Item RAID = register("raid", Rarity.RARE);
    public static final Item PICK_WILDCARD = register("pick_wildcard", Rarity.EPIC);
    public static final Item SUPPLY_FLARE = register("supply_flare", Rarity.UNCOMMON);

    private ShopItems() {
    }

    /** Touching the class registers the items; call once from mod init. */
    public static void register() {
        HunterWildcardMod.LOGGER.info("Shop items registered.");
    }

    /** A fresh stack of {@code count} with its two tooltip lines (what it does, how to use it). */
    public static ItemStack create(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                HunterWildcardText.translatable("item.shop." + path + ".lore").withStyle(ChatFormatting.GRAY),
                HunterWildcardText.translatable(isThrown(item) ? "item.shop.throw_hint" : "item.shop.use_hint")
                        .withStyle(ChatFormatting.DARK_GRAY))));
        return stack;
    }

    public static ItemStack create(Item item) {
        return create(item, 1);
    }

    /** True for the items that are thrown rather than used in place. */
    public static boolean isThrown(Item item) {
        return item == FLASHBANG || item == SLOW_SPLASH;
    }

    public static boolean isShopItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ShopItem;
    }

    /** True for any stack that came from the shop. */
    public static boolean isBought(ItemStack stack) {
        return !stack.isEmpty() && roundOf(stack) != 0L;
    }

    /** Marks a bought stack as belonging to {@code round}. */
    public static void bind(ItemStack stack, long round) {
        if (!stack.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> nbt.putLong(ROUND_KEY, round));
        }
    }

    public static long roundOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0L : data.copyTag().getLongOr(ROUND_KEY, 0L);
    }

    /** True for a stack that must go: a bought stack of another round, or one of the shop's items without a round. */
    private static boolean stale(ItemStack stack, long round) {
        return (isShopItem(stack) || isBought(stack)) && roundOf(stack) != round;
    }

    /** Deletes bought stacks of other rounds from the player's inventory, ender chest and cursor. */
    public static void sweep(ServerPlayer player, long round) {
        for (var container : List.of(player.getInventory(), player.getEnderChestInventory())) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (stale(container.getItem(slot), round)) {
                    container.setItem(slot, ItemStack.EMPTY);
                }
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (stale(carried, round)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    /**
     * Uses up one {@code item} of {@code round}, preferring the stack in the main hand; false when the player no longer
     * has one (for effects that complete later than the right-click).
     */
    public static boolean takeOne(ServerPlayer player, Item item, long round) {
        ItemStack held = player.getMainHandItem();
        if (held.is(item) && roundOf(held) == round) {
            held.shrink(1);
            return true;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item) && roundOf(stack) == round) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** True when the player holds at least one {@code item} of {@code round} anywhere in the inventory. */
    public static boolean has(ServerPlayer player, Item item, long round) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item) && roundOf(stack) == round) {
                return true;
            }
        }
        return false;
    }

    /** Gives back one {@code item} of {@code round} (an effect that was cancelled after it took the item). */
    public static void giveBack(ServerPlayer player, Item item, long round) {
        ItemStack stack = create(item);
        bind(stack, round);
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    private static Item register(String path, Rarity rarity) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, path));
        Item item = new ShopItem(new Item.Properties().setId(key).stacksTo(16).rarity(rarity));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    /** Right-click hands the stack to {@link GameManager#useShopItem}; the client only swings the arm. */
    public static final class ShopItem extends Item {
        public ShopItem(Item.Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.SUCCESS;
            }
            ItemStack stack = player.getItemInHand(hand);
            return switch (GameManager.getInstance().useShopItem(serverPlayer, stack)) {
                case DONE -> {
                    stack.shrink(1);
                    yield InteractionResult.SUCCESS_SERVER;
                }
                case STARTED -> InteractionResult.SUCCESS_SERVER;
                case FAILED -> InteractionResult.FAIL;
            };
        }
    }
}
