package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.game.GameManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Both the Q key and dragging an item out of the inventory screen end up in this method, so the running wildcard
 * hears about every item a player throws from here.
 */
@Mixin(ServerPlayer.class)
public class PlayerDropItemMixin {
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
    private void hunterwildcard$afterDrop(ItemStack stack, boolean throwRandomly, boolean retainOwnership, CallbackInfoReturnable<ItemEntity> cir) {
        ItemEntity item = cir.getReturnValue();
        ServerPlayer player = (ServerPlayer) (Object) this;
        // Only deliberate throws count, and those keep ownership: the Q key and dropping from an inventory screen.
        // Overflow (a crafting grid or anvil closed with a full inventory, /give, shop purchases) does not, and
        // death drops come from a dead player.
        if (item != null && player.isAlive() && retainOwnership) {
            GameManager.getInstance().handleItemDropped(player, item);
        }
    }
}
