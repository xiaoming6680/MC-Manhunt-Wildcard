package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

/**
 * The wildcards' own items (26.x): the airdrop beacon, the guiding eye and the supply drop's parachute, each with its
 * own id, name, texture and tooltip.
 *
 * <p>An item has no use of its own: the right-click reaches the card that handed it out (see
 * {@code GameManager#handleItemUse}), which decides whether it works and uses it up. Everything else stays with the
 * card and {@link CardItems}: the item cannot be stored, is taken back when the card ends and is deleted once its card
 * session is over.</p>
 */
public final class WildcardItems {
    public static final Item AIRDROP_BEACON = ModItems.register("airdrop_beacon", Rarity.EPIC, CardItem::new);
    public static final Item SIGNPOST_EYE = ModItems.register("signpost_eye", Rarity.RARE, CardItem::new);
    public static final Item SUPPLY_PARACHUTE = ModItems.register("supply_parachute", Rarity.UNCOMMON, CardItem::new);

    private WildcardItems() {
    }

    /** Touching the class registers the items; call once from mod init. */
    public static void register() {
        HunterWildcardMod.LOGGER.info("Wildcard items registered.");
    }

    /** A fresh stack with its tooltip: {@code what} it does, then that it is used with right-click and taken back. */
    public static ItemStack create(Item item, Component what) {
        return ModItems.describe(new ItemStack(item), what, HunterWildcardText.translatable("item.card.use_hint"));
    }

    /** Right-click only swings the arm; the card acts on the use. */
    public static final class CardItem extends Item {
        public CardItem(Item.Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            return InteractionResult.SUCCESS;
        }
    }
}
