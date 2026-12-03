package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bundles would carry a card item past the inventory checks; they refuse card items. */
@Mixin(BundleContents.class)
public abstract class CardItemBundleMixin {
    @Inject(method = "canItemBeInBundle", at = @At("HEAD"), cancellable = true)
    private static void hunterwildcard$noCardItems(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (CardItems.isCardItem(stack)) {
            cir.setReturnValue(false);
        }
    }
}
