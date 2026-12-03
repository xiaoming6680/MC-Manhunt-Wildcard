package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Hands out ender pearls at an interval; throwing any pearl during the card may come with a side effect.
 *
 * <p>Granted pearls are card items ({@link CardItems}): they cannot be stashed or crafted into eyes of ender, and
 * once the card ends every copy is taken back, including pearls already in flight or parked in a stasis chamber.
 * Ordinary pearls the player brought along are never touched.</p>
 */
public class PearlFrenzyRule implements WildcardRule {
    private static final String CARD_ID = "pearl_frenzy";
    private static final int SIDE_EFFECT_TICKS = 600;
    private int ticks;

    public static void registerEvents() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemEntity item && isExpiredPearl(item.getItem())) item.discard();
        });
        // An expired pearl retrieved from storage must not be thrown in the second before the sweep removes it.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClientSide() && isExpiredPearl(player.getItemInHand(hand))) {
                player.setItemInHand(hand, ItemStack.EMPTY);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    public static boolean isFrenzyPearl(ItemStack stack) {
        return stack.is(Items.ENDER_PEARL) && CardItems.isCardItem(stack, CARD_ID);
    }

    public static boolean isExpiredPearl(ItemStack stack) {
        return isFrenzyPearl(stack) && CardItems.isExpired(stack);
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        for (ServerPlayer player : context.getActiveParticipants()) {
            giveUpTo(player, 2, context.getConfig().pearlFrenzyMaxPearls);
        }
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, CARD_ID);
        }
        for (ServerLevel world : context.getServer().getAllLevels()) {
            List<Entity> granted = new ArrayList<>();
            for (Entity entity : world.getAllEntities()) {
                if (entity instanceof ItemEntity item && isFrenzyPearl(item.getItem())
                        || entity instanceof ThrownEnderpearl pearl && isFrenzyPearl(pearl.getItem())) {
                    granted.add(entity);
                }
            }
            granted.forEach(Entity::discard);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, CARD_ID);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (remainingTicks <= 0 || ticks % context.getConfig().getPearlFrenzyIntervalTicks() != 0) {
            return;
        }

        for (ServerPlayer player : context.getActiveParticipants()) {
            giveUpTo(player, 1, context.getConfig().pearlFrenzyMaxPearls);
        }
    }

    @Override
    public void onItemUse(GameContext context, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        // This hook runs before vanilla's cooldown check: holding use on a cooling pearl throws nothing and
        // must not keep rolling side effects.
        if (!stack.is(Items.ENDER_PEARL) || player.getCooldowns().isOnCooldown(stack)) {
            return;
        }

        int roll = context.getRandom().nextInt(100);
        if (roll < 40) {
            return;
        }

        if (roll < 65) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SIDE_EFFECT_TICKS, 0, false, false, true));
        } else if (roll < 85) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SIDE_EFFECT_TICKS, 0, false, false, true));
        } else if (roll < 95) {
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, SIDE_EFFECT_TICKS, 0, false, false, true));
        } else if (player.level() instanceof ServerLevel world) {
            player.hurtServer(world, player.damageSources().magic(), 2.0F);
        }
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.pearl_frenzy.side_effect"), false);
    }

    private void giveUpTo(ServerPlayer player, int amount, int maxHeld) {
        int toGive = Math.min(amount, Math.max(0, maxHeld - countGranted(player)));
        if (toGive > 0) {
            player.getInventory().placeItemBackInInventory(CardItems.tag(new ItemStack(Items.ENDER_PEARL, toGive), CARD_ID));
        }
    }

    private static int countGranted(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isFrenzyPearl(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
