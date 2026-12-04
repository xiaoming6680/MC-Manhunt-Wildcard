package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * 「静默」: while the card runs the hunters lose their tracking. Every tracking compass spins with no target and the
 * compass rail shows no runner ({@link com.xiaoming.hunterwildcard.compass.CompassTracker#blackout}), so the runners
 * can use the quiet to shake off the chase. The hunters read the time left on the compass chip under the rail, the
 * runners on their task line.
 */
public class SilenceRule implements WildcardRule {
    private static final int HINT_TICKS = 20;

    @Override
    public void onStart(GameContext context) {
        // Renewed every tick with the exact time left; this covers the moment until the first tick.
        GameManager.getInstance().getCompassTracker().silence(context.getServer(), HINT_TICKS);
        for (ServerPlayer hunter : context.getActiveHunters()) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.silence.hunter").withStyle(ChatFormatting.LIGHT_PURPLE), false);
            PlayerSounds.cue(hunter, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.6F);
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.silence.runner").withStyle(ChatFormatting.AQUA), false);
            PlayerSounds.cue(runner, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.8F);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        GameManager.getInstance().getCompassTracker().silence(context.getServer(), remainingTicks + 1);
        if (remainingTicks % HINT_TICKS == 0) {
            sendHints(context, (remainingTicks + 19) / 20);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardHintsPayload.clear(player);
        }
        for (ServerPlayer hunter : context.getActiveHunters()) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.silence.ended").withStyle(ChatFormatting.GOLD), true);
        }
        // Compasses and rails show the runners again at once, not at the next regular update.
        GameManager.getInstance().getCompassTracker().endSilence();
    }

    /** The runners' task line; the hunters' compass chip already counts the silence down. */
    private static void sendHints(GameContext context, int seconds) {
        String runners = HunterWildcardText.spec("hud.card_task.silence.runner", seconds);
        for (ServerPlayer runner : context.getActiveRunners()) {
            CardHintsPayload.send(runner, List.of(), runners);
        }
    }
}
