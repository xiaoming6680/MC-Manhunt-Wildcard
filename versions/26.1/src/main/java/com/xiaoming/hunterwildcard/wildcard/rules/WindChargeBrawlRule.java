package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Hands out wind charges at an interval, up to {@link #MAX_CHARGES} held. The charges are card items: they count
 * against the limit, cannot be stashed in containers, and are taken back when the card ends. Bought or crafted
 * wind charges are not touched.
 */
public class WindChargeBrawlRule implements WildcardRule {
    private static final String CARD_ID = "wind_charge_brawl";
    private static final int MAX_CHARGES = 16;
    private int ticks;

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        for (ServerPlayer player : context.getActiveParticipants()) {
            giveUpTo(player, 1, MAX_CHARGES);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (remainingTicks <= 0 || ticks % context.getConfig().getWindChargeBrawlIntervalTicks() != 0) {
            return;
        }

        for (ServerPlayer player : context.getActiveParticipants()) {
            giveUpTo(player, 1, MAX_CHARGES);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardItems.removeAll(player, CARD_ID);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardItems.removeAll(player, CARD_ID);
        }
    }

    public float getExplosionPowerMultiplier(ModConfig config) {
        return config.getWindChargeExplosionMultiplier();
    }

    private void giveUpTo(ServerPlayer player, int amount, int maxHeld) {
        int toGive = Math.min(amount, Math.max(0, maxHeld - countCardCharges(player)));
        if (toGive > 0) {
            player.getInventory().placeItemBackInInventory(CardItems.tag(new ItemStack(Items.WIND_CHARGE, toGive), CARD_ID));
        }
    }

    private static int countCardCharges(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.WIND_CHARGE) && CardItems.isCardItem(stack, CARD_ID)) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
