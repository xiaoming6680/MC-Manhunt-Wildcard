package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Items a card hands out (the duel kit, loaned gear) are not what the player gathered, so receiving them completes no
 * "obtain an item" advancement and pays no advancement points (see {@link AdvancementPointsMixin}).
 */
@Mixin(InventoryChangeTrigger.class)
public abstract class CardItemAdvancementMixin {
    @Inject(method = "trigger", at = @At("HEAD"), cancellable = true)
    private void hunterwildcard$skipCardItems(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo ci) {
        if (CardItems.isCardItem(stack)) {
            ci.cancel();
        }
    }
}
