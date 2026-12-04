package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;

/**
 * Every runner glows (blue, through the scoreboard team) for the whole wildcard; in return each runner gets a
 * proximity warning and Speed II whenever a hunter comes within the configured distance. While the card runs the
 * hunters' compasses refresh every second and point across dimensions to where a runner left (see
 * {@code CompassTracker}).
 */
public class HunterRadarRule implements WildcardRule {
    // Short and refreshed: the glow fades within two seconds of the card ending (or of a runner leaving)
    // without removeEffect, which also took away glowing from other sources.
    private static final int GLOW_REFRESH_TICKS = 20;
    private static final int GLOW_TICKS = 40;
    private static final int WARNING_INTERVAL_TICKS = 20;
    /** Speed II while warned; outlasts the warning interval so it holds without gaps and fades soon after. */
    public static final int WARNING_SPEED_AMPLIFIER = 1;
    private static final int WARNING_SPEED_TICKS = 30;

    @Override
    public void onStart(GameContext context) {
        applyGlow(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % GLOW_REFRESH_TICKS == 0) {
            applyGlow(context);
        }
        if (remainingTicks <= 0 || remainingTicks % WARNING_INTERVAL_TICKS != 0) {
            return;
        }

        int warningDistance = context.getConfig().hunterRadarWarningDistance;
        double warningDistanceSquared = (double) warningDistance * warningDistance;
        // Death-wait and out hunters are spectators flying around; they must not trigger warnings.
        for (ServerPlayer runner : context.getActiveRunners()) {
            ServerPlayer nearest = null;
            double nearestSquared = Double.MAX_VALUE;
            for (ServerPlayer hunter : context.getActiveHunters()) {
                if (hunter.level() != runner.level()) {
                    continue;
                }
                double squared = PlayerUtil.distanceSquared(hunter, runner);
                if (squared < nearestSquared) {
                    nearestSquared = squared;
                    nearest = hunter;
                }
            }
            if (nearest == null || nearestSquared > warningDistanceSquared) {
                continue;
            }

            int distance = PlayerUtil.roundDistance(Math.sqrt(nearestSquared));
            RuleEffects.refresh(runner, MobEffects.SPEED, WARNING_SPEED_AMPLIFIER, WARNING_SPEED_TICKS, true);
            runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.hunter_radar.warning", distance).withStyle(ChatFormatting.RED), true);
            PlayerSounds.cue(runner, SoundEvents.NOTE_BLOCK_BIT, 0.8F, distance <= warningDistance / 2 ? 1.8F : 1.2F);
        }
    }

    private static void applyGlow(GameContext context) {
        for (ServerPlayer runner : context.getActiveRunners()) {
            RuleEffects.refresh(runner, MobEffects.GLOWING, 0, GLOW_TICKS, false);
            FxMarks.tag(runner, HunterWildcardText.wildcardNameKey(WildcardIds.HUNTER_RADAR), GLOW_TICKS);
        }
    }
}
