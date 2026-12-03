package com.xiaoming.hunterwildcard.mixin;

import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pays the points for completing an advancement: only advancements shown to players (recipe unlocks have no
 * display), and only the award call that completes it (an "any of" advancement can receive more criteria later).
 */
@Mixin(PlayerAdvancements.class)
public abstract class AdvancementPointsMixin {
    @Shadow
    private ServerPlayer player;

    @Unique
    private boolean hunterwildcard$wasDone;

    @Shadow
    public abstract net.minecraft.advancements.AdvancementProgress getOrStartProgress(AdvancementHolder holder);

    @Inject(method = "award", at = @At("HEAD"))
    private void hunterwildcard$rememberDone(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
        hunterwildcard$wasDone = getOrStartProgress(holder).isDone();
    }

    @Inject(method = "award", at = @At("RETURN"))
    private void hunterwildcard$payPoints(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !hunterwildcard$wasDone && holder.value().display().isPresent()
                && getOrStartProgress(holder).isDone()) {
            GameManager.getInstance().awardPoints(player, ShopCatalog.ADVANCEMENT);
        }
    }
}
