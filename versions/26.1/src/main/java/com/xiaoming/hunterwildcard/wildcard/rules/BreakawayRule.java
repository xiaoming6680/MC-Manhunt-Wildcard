package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 「脱身」 (encounter deck): every runner in the fight gets {@link #PEARLS} ender pearls to get away with.
 *
 * <p>The pearls are card items ({@link CardItems}): they cannot be stashed or crafted into eyes of ender, and once the
 * fight is over every copy is taken back, including pearls already in flight. Pearls the runner brought along are
 * never touched. A runner who joins the fight late, or comes back into it after a respawn, gets them then.</p>
 */
public class BreakawayRule implements WildcardRule {
    public static final int PEARLS = 2;
    private final java.util.Set<java.util.UUID> given = new java.util.HashSet<>();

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

    public static boolean isCardPearl(ItemStack stack) {
        return stack.is(Items.ENDER_PEARL) && CardItems.isCardItem(stack, WildcardIds.BREAKAWAY);
    }

    public static boolean isExpiredPearl(ItemStack stack) {
        return isCardPearl(stack) && CardItems.isExpired(stack);
    }

    @Override
    public void onStart(GameContext context) {
        given.clear();
        for (ServerPlayer runner : context.getActiveRunners()) {
            give(runner);
        }
    }

    /** A runner who came into the fight after it began, or back into it from a respawn. */
    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        if (context.getTeamManager().isRunner(player)) {
            give(player);
        }
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, WildcardIds.BREAKAWAY);
        }
        for (ServerLevel world : context.getServer().getAllLevels()) {
            List<Entity> granted = new ArrayList<>();
            for (Entity entity : world.getAllEntities()) {
                if (entity instanceof ItemEntity item && isCardPearl(item.getItem())
                        || entity instanceof ThrownEnderpearl pearl && isCardPearl(pearl.getItem())) {
                    granted.add(entity);
                }
            }
            granted.forEach(Entity::discard);
        }
        given.clear();
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, WildcardIds.BREAKAWAY);
    }

    /** Once per runner and fight: a runner who threw the pearls and comes back gets none. */
    private void give(ServerPlayer runner) {
        if (!given.add(runner.getUUID())) {
            return;
        }
        runner.getInventory().placeItemBackInInventory(CardItems.tag(new ItemStack(Items.ENDER_PEARL, PEARLS), WildcardIds.BREAKAWAY));
        runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.breakaway.given", PEARLS), true);
        PlayerSounds.cue(runner, SoundEvents.ENDER_EYE_DEATH, 0.8F, 1.4F);
    }
}
