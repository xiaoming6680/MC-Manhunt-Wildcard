package com.xiaoming.hunterwildcard.client.ui;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.Ui;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Wraps the descriptions in the tooltips of the mod's own items (the shop's and the wildcards'). The game draws each
 * lore line on one line however long it is, so a long description, above all in English, ran off a narrow screen.
 * Each lore line wider than {@link #MAX_WIDTH} is replaced by its wrapped parts in the same style.
 */
public final class LoreWrap {
    /** The widest a description line gets, in GUI pixels. */
    public static final int MAX_WIDTH = 200;

    private LoreWrap() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> wrap(Minecraft.getInstance().font, stack, lines));
    }

    /** Replaces the too-wide lore lines of {@code stack} in its tooltip {@code lines}; the first line, the name, stays. */
    static void wrap(Font font, ItemStack stack, List<Component> lines) {
        if (!HunterWildcardMod.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace())) {
            return;
        }
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) {
            return;
        }
        // The tooltip holds copies of the lore lines with the lore style merged in, so they are found by their text.
        Set<String> texts = lore.lines().stream().map(Component::getString).collect(Collectors.toSet());
        for (int i = lines.size() - 1; i >= 1; i--) {
            Component line = lines.get(i);
            String text = line.getString();
            if (!texts.contains(text) || font.width(line) <= MAX_WIDTH) {
                continue;
            }
            List<String> parts = Ui.wrap(font, text, MAX_WIDTH, Integer.MAX_VALUE);
            lines.remove(i);
            for (int j = parts.size() - 1; j >= 0; j--) {
                lines.add(i, Component.literal(parts.get(j)).setStyle(line.getStyle()));
            }
        }
    }
}
