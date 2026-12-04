package com.xiaoming.hunterwildcard.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.LateGame;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import org.spongepowered.asm.mixin.Mixin;

import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Override rod success chance while retaining player-kill eligibility and other loot. While the harvest card runs,
 * its fixed blaze rod and ender pearl drops take precedence (see {@link HarvestRule#rewriteMobLoot}). In the late game
 * a blaze or an enderman killed by a runner drops at least one rod or pearl ({@link LateGame#guaranteeDrops}).
 */
@Mixin(LivingEntity.class)
public class BlazeRodLootMixin {
    @WrapMethod(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;ZLnet/minecraft/resources/ResourceKey;Ljava/util/function/Consumer;)V")
    private void hunterwildcard$blazeRodChance(ServerLevel world, DamageSource source, boolean causedByPlayer,
                                             ResourceKey<LootTable> key, Consumer<ItemStack> consumer, Operation<Void> original) {
        if (HarvestRule.settings() != null) {
            var harvested = new ArrayList<ItemStack>();
            original.call(world, source, causedByPlayer, key, (Consumer<ItemStack>) harvested::add);
            HarvestRule.rewriteMobLoot((LivingEntity) (Object) this, key, harvested);
            harvested.forEach(consumer);
            return;
        }
        var config = GameManager.getInstance().getConfig();
        boolean rodChance = (Object) this instanceof Blaze && causedByPlayer && config.blazeRodChanceEnabled
                && key.identifier().equals(Identifier.withDefaultNamespace("entities/blaze"));
        boolean late = GameManager.getInstance().isLateGame() && ((Object) this instanceof Blaze || (Object) this instanceof EnderMan);
        if (!rodChance && !late) {
            original.call(world, source, causedByPlayer, key, consumer);
            return;
        }
        var drops = new ArrayList<ItemStack>();
        original.call(world, source, causedByPlayer, key, (Consumer<ItemStack>) drops::add);
        if (rodChance) {
            boolean success = ((LivingEntity) (Object) this).getRandom().nextInt(100) < Math.clamp(config.blazeRodChancePercent, 0, 100);
            if (!success) drops.removeIf(stack -> stack.is(Items.BLAZE_ROD));
            else if (drops.stream().noneMatch(stack -> stack.is(Items.BLAZE_ROD) && !stack.isEmpty())) drops.add(new ItemStack(Items.BLAZE_ROD));
        }
        if (late) {
            LateGame.guaranteeDrops((LivingEntity) (Object) this, source, drops);
        }
        drops.forEach(consumer);
    }
}
