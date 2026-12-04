package com.xiaoming.hunterwildcard.mixin.client;

import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A runner under the shop's Cloak is not drawn at all for the players the server names (everyone but the runners):
 * the vanilla Invisibility the server also gives still shows armour, the held item and, to spectators, a ghost.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class ShopCloakRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void hunterwildcard$hideCloaked(E entity, Frustum frustum, double camX, double camY, double camZ,
                                                             CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player player && ClientShop.hidden(player.getUUID())) {
            cir.setReturnValue(false);
        }
    }
}
