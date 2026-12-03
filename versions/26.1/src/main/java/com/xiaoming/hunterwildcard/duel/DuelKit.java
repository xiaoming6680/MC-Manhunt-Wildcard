package com.xiaoming.hunterwildcard.duel;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The kit both fighters get in the arena, so the duel is decided by the fight and not by what was gathered before:
 * full iron armour, an iron sword, a shield, a bow with {@link #ARROWS} arrows and {@link #STEAK} steak.
 *
 * <p>Kit items are card items ({@link CardItems}): they cannot be put into containers and disappear once the card is
 * over. The inventory a fighter had before is kept on the server and handed back when the fighter leaves the arena,
 * also after losing (see {@code GameManager#handleDeathInventoryDrop}).</p>
 */
public final class DuelKit {
    public static final int ARROWS = 16;
    public static final int STEAK = 8;

    private DuelKit() {
    }

    /** Takes everything the player carries (armour and off hand included), equips the kit and returns what was taken. */
    public static List<ItemStack> stashAndEquip(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        List<ItemStack> stash = new ArrayList<>(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            stash.add(inventory.getItem(slot).copy());
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.HEAD, kit(Items.IRON_HELMET, 1));
        player.setItemSlot(EquipmentSlot.CHEST, kit(Items.IRON_CHESTPLATE, 1));
        player.setItemSlot(EquipmentSlot.LEGS, kit(Items.IRON_LEGGINGS, 1));
        player.setItemSlot(EquipmentSlot.FEET, kit(Items.IRON_BOOTS, 1));
        player.setItemSlot(EquipmentSlot.OFFHAND, kit(Items.SHIELD, 1));
        inventory.setItem(inventory.getSelectedSlot(), kit(Items.IRON_SWORD, 1));
        inventory.add(kit(Items.BOW, 1));
        inventory.add(kit(Items.ARROW, ARROWS));
        inventory.add(kit(Items.COOKED_BEEF, STEAK));
        inventory.setChanged();
        return stash;
    }

    /** Clears the kit and puts back what {@link #stashAndEquip} took. */
    public static void restore(ServerPlayer player, List<ItemStack> stash) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            inventory.setItem(slot, slot < stash.size() ? stash.get(slot).copy() : ItemStack.EMPTY);
        }
        if (CardItems.isCardItem(player.containerMenu.getCarried(), WildcardIds.DUEL)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        inventory.setChanged();
    }

    private static ItemStack kit(Item item, int count) {
        return CardItems.tag(new ItemStack(item, count), WildcardIds.DUEL);
    }
}
