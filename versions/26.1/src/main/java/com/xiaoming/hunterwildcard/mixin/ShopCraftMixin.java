package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.shop.ShopItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stacks bought in the shop are no crafting ingredient: the shop's ender pearls are for throwing and make no Eye of
 * Ender (its recipe is shapeless), so buying pearls does not replace collecting them.
 */
@Mixin(ShapelessRecipe.class)
public abstract class ShopCraftMixin {
    @Inject(method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",
            at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$noBoughtIngredients(CraftingInput input, Level level, CallbackInfoReturnable<Boolean> cir) {
        for (ItemStack stack : input.items()) {
            if (ShopItems.isBought(stack)) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
