package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

/**
 * Everyone in the field gets Speed X. The effect is short and refreshed, so it never outlives the card by more
 * than a second; ending it removes only the Speed X instance and gives back any Speed potion it was hiding.
 */
public class FlashRule implements WildcardRule {
    private static final int SPEED_AMPLIFIER = 9;
    private static final int REFRESH_TICKS = 10;
    private static final int EFFECT_TICKS = 30;

    @Override
    public void onStart(GameContext context) {
        apply(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % REFRESH_TICKS == 0) {
            apply(context);
        }
    }

    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        RuleEffects.refresh(player, MobEffects.SPEED, SPEED_AMPLIFIER, EFFECT_TICKS, true);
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

    private void apply(GameContext context) {
        for (ServerPlayer player : context.getActiveParticipants()) {
            RuleEffects.refresh(player, MobEffects.SPEED, SPEED_AMPLIFIER, EFFECT_TICKS, true);
        }
    }
}
