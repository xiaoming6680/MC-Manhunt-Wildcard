package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The recipe book fills a crafting grid straight from the inventory without asking the grid's slots, so the
 * {@link CardItemSlotMixin} check never sees it. Both the recipe book's count of what the player can craft and its
 * search for the stack to move ask this method, on the server and the client alike; card items are not usable for
 * crafting, so a card's pearls cannot become eyes of ender that outlive the card.
 */
@Mixin(Inventory.class)
public abstract class CardItemRecipeMixin {
    @Inject(method = "isUsableForCrafting", at = @At("HEAD"), cancellable = true)
    private static void hunterwildcard$notCardItems(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (CardItems.isCardItem(stack)) {
            cir.setReturnValue(false);
        }
    }
}
