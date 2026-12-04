package com.xiaoming.hunterwildcard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xiaoming.hunterwildcard.wildcard.rules.TinyPlayersRule;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The ender dragon pushes whatever its wings touch and hurts whatever its head and neck touch; these are the four
 * entity lookups of its {@code aiStep}. A player shrunk by Tiny Players is about one block tall and slips under the
 * head and neck: only the wings' push is left, which for a perched dragon adds 0.2 upward and up to several blocks a
 * tick sideways, so the player flies off almost flat instead of in the upward arc the head's hit gives a full-size
 * player. Here a shrunk player touches the dragon wherever a full-size player standing on the same spot would.
 */
@Mixin(EnderDragon.class)
public abstract class DragonShrunkPlayerMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Entity> hunterwildcard$fullHeightContact(ServerLevel level, Entity dragon, AABB box, Predicate<? super Entity> filter,
                                                         Operation<List<Entity>> original) {
        List<Entity> touched = original.call(level, dragon, box, filter);
        List<Entity> result = touched;
        for (ServerPlayer player : level.players()) {
            if (!TinyPlayersRule.isShrunk(player) || touched.contains(player) || !filter.test(player)
                    || !TinyPlayersRule.fullSizeBox(player).intersects(box)) {
                continue;
            }
            if (result == touched) {
                result = new ArrayList<>(touched);
            }
            result.add(player);
        }
        return result;
    }
}
