package com.xiaoming.hunterwildcard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xiaoming.hunterwildcard.game.GameManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The eye of ender that completes an end portal frame plays the portal's opening sound for the whole world; that call
 * is the moment the portal opens, with the portal's middle as its position. The opener's side gets the portal on its
 * compass rails.
 */
@Mixin(EnderEyeItem.class)
public abstract class EndPortalOpenedMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;globalLevelEvent(ILnet/minecraft/core/BlockPos;I)V"))
    private void hunterwildcard$portalOpened(Level level, int event, BlockPos pos, int data, Operation<Void> original,
                                            UseOnContext context) {
        original.call(level, event, pos, data);
        if (!level.isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
            GameManager.getInstance().onEndPortalOpened(player, pos.immutable());
        }
    }
}
