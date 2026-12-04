package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The shop's thrown items fly as snowballs that carry the item (so they look like it); where one lands, its effect
 * takes place ({@link com.xiaoming.hunterwildcard.shop.ShopEffects#thrownLanded}).
 */
@Mixin(Snowball.class)
public abstract class ShopThrowMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void hunterwildcard$shopThrownLanded(HitResult hit, CallbackInfo ci) {
        Snowball self = (Snowball) (Object) this;
        ItemStack item = self.getItem();
        if (self.level() instanceof ServerLevel level && ShopItems.isThrown(item.getItem())) {
            ServerPlayer thrower = self.getOwner() instanceof ServerPlayer player ? player : null;
            GameManager.getInstance().shopThrownLanded(item, thrower, level, hit.getLocation());
        }
    }
}
