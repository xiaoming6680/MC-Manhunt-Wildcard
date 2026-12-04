package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * 「临时装备」 (encounter deck): every armour slot worse than diamond (or empty) holds loaned diamond armour while the fight lasts, and
 * every player of the fight gets a loaned diamond sword with Sharpness.
 *
 * <p>The replaced pieces stay with the server, not the player: they come back when the fight ends or the player
 * leaves, so they can be neither lost on death nor picked up by a killer. Loaned pieces are card items (no chests),
 * unbreakable and cursed with vanishing, so a death never drops them; a player who comes back during the card gets a
 * fresh set. Netherite, elytra and non-armour items such as a carved pumpkin are left where they are.</p>
 */
public class LoanerGearRule implements WildcardRule {
    public static final String CARD_ID = "loaner_gear";
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final Map<EquipmentSlot, Item> DIAMOND = Map.of(EquipmentSlot.HEAD, Items.DIAMOND_HELMET,
            EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS,
            EquipmentSlot.FEET, Items.DIAMOND_BOOTS);
    /** What each player wore in the slots the card took over; an empty stack means the slot was empty. */
    private final Map<UUID, Map<EquipmentSlot, ItemStack>> stash = new HashMap<>();

    @Override
    public void onStart(GameContext context) {
        stash.clear();
        for (ServerPlayer player : context.getActiveParticipants()) {
            equip(context, player);
        }
    }

    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        // A kept inventory comes back with the old loaned pieces; replace them with a fresh set.
        CardItems.removeAll(player, CARD_ID);
        equip(context, player);
    }

    @Override
    public void onItemDropped(GameContext context, ServerPlayer player, ItemEntity item) {
        if (CardItems.isCardItem(item.getItem(), CARD_ID)) {
            item.discard();
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        restore(player);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            restore(player);
        }
        stash.clear();
    }

    /** Armour points a stack gives in this slot (0 for anything that is not armour for it). */
    public static double armorOf(ItemStack stack, EquipmentSlot slot) {
        double[] sum = {0.0};
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (attribute.is(Attributes.ARMOR)) {
                sum[0] += modifier.amount();
            }
        });
        return sum[0];
    }

    /** True when the card replaces what is in this slot: nothing, or armour worse than diamond. */
    public static boolean replaces(ItemStack current, EquipmentSlot slot) {
        if (current.isEmpty()) {
            return true;
        }
        double armor = armorOf(current, slot);
        return armor > 0.0 && armor < armorOf(new ItemStack(DIAMOND.get(slot)), slot);
    }

    private void equip(GameContext context, ServerPlayer player) {
        Map<EquipmentSlot, ItemStack> kept = stash.computeIfAbsent(player.getUUID(), id -> new EnumMap<>(EquipmentSlot.class));
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack current = player.getItemBySlot(slot);
            if (CardItems.isCardItem(current, CARD_ID)) {
                continue;
            }
            if (kept.containsKey(slot)) {
                // Already holding this slot's original; only refill it if the slot was emptied (death, respawn).
                if (current.isEmpty()) {
                    player.setItemSlot(slot, loaned(context, DIAMOND.get(slot)));
                }
                continue;
            }
            if (replaces(current, slot)) {
                kept.put(slot, current.copy());
                player.setItemSlot(slot, loaned(context, DIAMOND.get(slot)));
            }
        }
        if (!hasSword(player)) {
            ItemStack sword = loaned(context, Items.DIAMOND_SWORD);
            int sharpness = context.getConfig().loanerGearSharpness;
            if (sharpness > 0) {
                sword.enchant(enchantments(context).getOrThrow(Enchantments.SHARPNESS), sharpness);
            }
            player.getInventory().placeItemBackInInventory(sword);
        }
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.loaner_gear.equipped"), true);
    }

    private void restore(ServerPlayer player) {
        Map<EquipmentSlot, ItemStack> kept = stash.remove(player.getUUID());
        if (kept != null) {
            for (Map.Entry<EquipmentSlot, ItemStack> entry : kept.entrySet()) {
                ItemStack current = player.getItemBySlot(entry.getKey());
                if (current.isEmpty() || CardItems.isCardItem(current, CARD_ID)) {
                    player.setItemSlot(entry.getKey(), entry.getValue().copy());
                } else if (!entry.getValue().isEmpty()) {
                    player.getInventory().placeItemBackInInventory(entry.getValue().copy());
                }
            }
        }
        CardItems.removeAll(player, CARD_ID);
    }

    private static boolean hasSword(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.DIAMOND_SWORD) && CardItems.isCardItem(stack, CARD_ID)) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack loaned(GameContext context, Item item) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(enchantments(context).getOrThrow(Enchantments.VANISHING_CURSE), 1);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                HunterWildcardText.translatable("item.loaner_gear.lore").withStyle(ChatFormatting.GOLD))));
        return CardItems.tag(stack, CARD_ID);
    }

    private static Registry<Enchantment> enchantments(GameContext context) {
        return context.getServer().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
    }
}
