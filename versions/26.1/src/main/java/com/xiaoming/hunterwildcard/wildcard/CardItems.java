package com.xiaoming.hunterwildcard.wildcard;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Items a wildcard hands out (the Stay Away sword, Pearl Frenzy pearls, Wind Charge Brawl charges) carry the id of
 * the card and of the card session that gave them.
 *
 * <ul>
 *   <li>They cannot be put into containers, bundles or crafting grids (see the CardItem mixins), so a card cannot
 *       be farmed for copies by stashing what it gave.</li>
 *   <li>Once the session is over the item is deleted wherever it is next seen: a player's inventory, cursor and
 *       ender chest every second and on joining, a container when someone opens it. That also covers players
 *       who left during the card and items kept through death with keep-inventory.</li>
 * </ul>
 *
 * <p>The session counter starts from a random value at every server start, so tags written before a restart
 * never match a new session.</p>
 */
public final class CardItems {
    private static final String CARD_KEY = "hunterwildcard_card";
    private static final String SESSION_KEY = "hunterwildcard_card_session";
    /** Written by 1.4.x and earlier; such swords never belong to a running session. */
    private static final String LEGACY_SWORD_KEY = "hunterwildcard_stay_away_sword";

    private static long nextSession = (new java.util.Random().nextLong() & 0x3FFF_FFFF_FFFFL) << 16;
    private static long currentSession;

    private CardItems() {
    }

    public static void beginSession() {
        currentSession = ++nextSession;
    }

    public static void endSession() {
        currentSession = 0L;
    }

    public static ItemStack tag(ItemStack stack, String cardId) {
        long session = currentSession;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> {
            nbt.putString(CARD_KEY, cardId);
            nbt.putLong(SESSION_KEY, session);
        });
        return stack;
    }

    /** The id of the card that gave this item, or null for an ordinary item. */
    public static String cardOf(ItemStack stack) {
        CompoundTag tag = tagOf(stack);
        if (tag == null) {
            return null;
        }
        if (tag.contains(CARD_KEY)) {
            return tag.getStringOr(CARD_KEY, "");
        }
        return tag.contains(LEGACY_SWORD_KEY) ? "stay_away" : null;
    }

    public static boolean isCardItem(ItemStack stack) {
        return cardOf(stack) != null;
    }

    public static boolean isCardItem(ItemStack stack, String cardId) {
        return cardId.equals(cardOf(stack));
    }

    public static boolean isExpired(ItemStack stack) {
        CompoundTag tag = tagOf(stack);
        if (tag == null) {
            return false;
        }
        if (tag.contains(CARD_KEY)) {
            return currentSession == 0L || tag.getLongOr(SESSION_KEY, 0L) != currentSession;
        }
        return tag.contains(LEGACY_SWORD_KEY);
    }

    /** Deletes expired card items from the player's inventory, cursor and ender chest. */
    public static void sweep(ServerPlayer player) {
        sweep(player.getInventory());
        sweep(player.getEnderChestInventory());
        if (isExpired(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    public static void sweep(Container container) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (isExpired(container.getItem(slot))) {
                container.setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    /** Removes every item of one card from the player, whatever its session; used when the card ends. */
    public static void removeAll(ServerPlayer player, String cardId) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isCardItem(inventory.getItem(slot), cardId)) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        var ender = player.getEnderChestInventory();
        for (int slot = 0; slot < ender.getContainerSize(); slot++) {
            if (isCardItem(ender.getItem(slot), cardId)) {
                ender.setItem(slot, ItemStack.EMPTY);
            }
        }
        if (isCardItem(player.containerMenu.getCarried(), cardId)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    private static CompoundTag tagOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(CARD_KEY) || tag.contains(LEGACY_SWORD_KEY) ? tag : null;
    }
}
