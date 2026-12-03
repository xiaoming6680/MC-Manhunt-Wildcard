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
 *   <li>A bought item carries the id of the round it was bought in and only works in that round; it is deleted
 *       from inventories once a new round starts.</li>
 *   <li>The effect runs on the server ({@link ShopEffects}); the item is used up only when the effect took place,
 *       otherwise the player is told why and keeps it.</li>
 * </ul>
 */
public final class ShopItems {
    private static final String ROUND_KEY = "hunterwildcard_shop_round";

    public static final Item SUPPLY_FLARE = register("supply_flare", Rarity.UNCOMMON);
    public static final Item SIGNAL_JAMMER = register("signal_jammer", Rarity.UNCOMMON);
    public static final Item WILDCARD_FORESIGHT = register("wildcard_foresight", Rarity.RARE);
    public static final Item RIFT_TRACKER = register("rift_tracker", Rarity.UNCOMMON);
    public static final Item WILDCARD_REROLL = register("wildcard_reroll", Rarity.EPIC);
    public static final Item WILDCARD_HASTEN = register("wildcard_hasten", Rarity.RARE);

    private ShopItems() {
    }

    /** Touching the class registers the items; call once from mod init. */
    public static void register() {
        HunterWildcardMod.LOGGER.info("Shop items registered.");
    }

    /** A fresh stack with its two tooltip lines (what it does, how to use it). */
    public static ItemStack create(Item item) {
        ItemStack stack = new ItemStack(item);
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                HunterWildcardText.translatable("item.shop." + path + ".lore").withStyle(ChatFormatting.GRAY),
                HunterWildcardText.translatable("item.shop.use_hint").withStyle(ChatFormatting.DARK_GRAY))));
        return stack;
    }

    public static boolean isShopItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ShopItem;
    }

    /** Marks a bought stack as belonging to {@code round}. */
    public static void bind(ItemStack stack, long round) {
        if (isShopItem(stack)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> nbt.putLong(ROUND_KEY, round));
        }
    }

    public static long roundOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0L : data.copyTag().getLongOr(ROUND_KEY, 0L);
    }

    /** Deletes shop items of other rounds from the player's inventory, ender chest and cursor. */
    public static void sweep(ServerPlayer player, long round) {
        for (var container : List.of(player.getInventory(), player.getEnderChestInventory())) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (isShopItem(stack) && roundOf(stack) != round) {
                    container.setItem(slot, ItemStack.EMPTY);
                }
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (isShopItem(carried) && roundOf(carried) != round) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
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
            if (GameManager.getInstance().useShopItem(serverPlayer, stack)) {
                stack.shrink(1);
                return InteractionResult.SUCCESS_SERVER;
            }
            return InteractionResult.FAIL;
        }
    }
}
