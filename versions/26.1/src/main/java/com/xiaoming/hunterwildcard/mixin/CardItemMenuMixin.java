package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Opening any container deletes card items from finished sessions that still sit in it. */
@Mixin(ServerPlayer.class)
public abstract class CardItemMenuMixin {
    @Inject(method = "openMenu", at = @At("RETURN"))
    private void hunterwildcard$sweepOpenedContainer(MenuProvider provider, CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.containerMenu == player.inventoryMenu) {
            return;
        }
        for (Slot slot : player.containerMenu.slots) {
            if (!(slot.container instanceof Inventory) && CardItems.isExpired(slot.getItem())) {
                slot.set(ItemStack.EMPTY);
            }
        }
    }
}
