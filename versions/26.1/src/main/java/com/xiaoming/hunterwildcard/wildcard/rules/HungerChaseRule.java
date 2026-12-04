package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/**
 * Eating anything grants Speed X for fifteen seconds. A stronger Speed the player already has stays on top; a weaker
 * one is kept underneath by vanilla and comes back when the boost ends.
 */
public class HungerChaseRule implements WildcardRule {
    private static final int SPEED_TICKS = 300;
    private static final int SPEED_AMPLIFIER = 9;

    @Override
    public void onPlayerAteFood(GameContext context, ServerPlayer player, ItemStack eatenStack) {
        if (eatenStack.isEmpty() || !eatenStack.has(DataComponents.FOOD) || !GameContext.isInField(player)) {
            return;
        }

        RuleEffects.refresh(player, MobEffects.SPEED, SPEED_AMPLIFIER, SPEED_TICKS, true);
        // A body sound: the eater hears it too (playSound on a server player skips them), and so does anyone nearby.
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.8F, 1.4F);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.hunger_chase.boost").withStyle(ChatFormatting.GOLD), true);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        RuleEffects.removeOwn(player, MobEffects.SPEED, SPEED_AMPLIFIER);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            RuleEffects.removeOwn(player, MobEffects.SPEED, SPEED_AMPLIFIER);
        }
    }
}
