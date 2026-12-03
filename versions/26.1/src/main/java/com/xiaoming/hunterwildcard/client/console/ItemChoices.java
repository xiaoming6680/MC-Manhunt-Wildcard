package com.xiaoming.hunterwildcard.client.console;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Target items offered by the collect goal on the rules page, with their console icons. */
final class ItemChoices {
    static final List<String[]> ITEMS = List.of(
            new String[]{"minecraft:diamond", "gem"},
            new String[]{"minecraft:ender_pearl", "pearl"},
            new String[]{"minecraft:golden_apple", "apple"},
            new String[]{"minecraft:bread", "bread"});

    private ItemChoices() {
    }

    static List<ConsoleScreen.Option> options() {
        return ITEMS.stream().map(i -> new ConsoleScreen.Option(i[0], label(i[0]), i[1])).toList();
    }

    static String icon(String id) {
        for (String[] item : ITEMS) {
            if (item[0].equals(id)) {
                return item[1];
            }
        }
        return "gem";
    }

    /** The item's in-game name; the id itself when the item is unknown. */
    static String label(String id) {
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null) {
            return id;
        }
        return BuiltInRegistries.ITEM.getOptional(identifier).map(item -> item.getDefaultInstance().getHoverName().getString()).orElse(id);
    }
}
