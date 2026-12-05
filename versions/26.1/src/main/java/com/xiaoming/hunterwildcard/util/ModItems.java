package com.xiaoming.hunterwildcard.util;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

/**
 * Registration and tooltip of the mod's own items (26.x), shared by the shop's items and the wildcards' items. Each
 * item has its id under the mod's namespace, its name from {@code item.hunterwildcard.<id>}, its model and texture
 * under {@code assets/hunterwildcard} and the colour of its rarity.
 */
public final class ModItems {
    private ModItems() {
    }

    /** Registers the item made by {@code factory} under {@code hunterwildcard:<path>}, stacking to 16. */
    public static <T extends Item> T register(String path, Rarity rarity, Function<Item.Properties, T> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, path));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key).stacksTo(16).rarity(rarity)));
    }

    /** Gives the stack its two tooltip lines: what it does in grey, then how it is used in dark grey. */
    public static ItemStack describe(ItemStack stack, Component what, Component how) {
        stack.set(DataComponents.LORE, new ItemLore(List.of(what.copy().withStyle(ChatFormatting.GRAY),
                how.copy().withStyle(ChatFormatting.DARK_GRAY))));
        return stack;
    }
}
