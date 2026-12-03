package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.wildcard.Reach;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

/**
 * Rubber band: the farther a hunter is from the nearest runner, the faster the hunter runs; a runner gets speed only
 * while a hunter is right on them, never for being ahead.
 *
 * <p>Distances are {@link Reach} distances (horizontal, Nether blocks counted eight times, another dimension counts as
 * the farthest band). Speed is short and refreshed like every card effect, and a player whose band changes loses the
 * old instance before getting the new one, so a slower band takes over at once.</p>
 */
public class RubberBandRule implements WildcardRule {
    private static final int REFRESH_TICKS = 10;
    private static final int EFFECT_TICKS = 30;
    /** Amplifier this card last gave each player, so only that instance is ever removed. */
    private final Map<UUID, Integer> applied = new HashMap<>();

    @Override
    public void onStart(GameContext context) {
        applied.clear();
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
        applied.remove(player.getUUID());
        apply(context);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            clear(player);
        }
        applied.clear();
    }

    /** Speed level (1 = Speed I, 0 = none) for a hunter this far from the nearest runner. */
    public static int hunterLevel(double distance, ModConfig config) {
        if (distance > config.rubberBandFarBlocks) {
            return config.rubberBandFarSpeedLevel;
        }
        if (distance > config.rubberBandMidBlocks) {
            return config.rubberBandMidSpeedLevel;
        }
        return distance > config.rubberBandNearBlocks ? config.rubberBandNearSpeedLevel : 0;
    }

    private void apply(GameContext context) {
        ModConfig config = context.getConfig();
        List<ServerPlayer> hunters = context.getActiveHunters();
        List<ServerPlayer> runners = context.getActiveRunners();
        for (ServerPlayer hunter : hunters) {
            set(hunter, runners.isEmpty() ? 0 : hunterLevel(Reach.nearest(hunter, runners), config));
        }
        double danger = config.rubberBandRunnerDangerBlocks;
        for (ServerPlayer runner : runners) {
            boolean chased = false;
            for (ServerPlayer hunter : hunters) {
                if (hunter.level() == runner.level() && hunter.distanceToSqr(runner) <= danger * danger) {
                    chased = true;
                    break;
                }
            }
            set(runner, chased ? config.rubberBandRunnerSpeedLevel : 0);
        }
    }

    private void set(ServerPlayer player, int level) {
        Integer previous = applied.get(player.getUUID());
        int amplifier = level - 1;
        if (previous != null && previous != amplifier) {
            RuleEffects.removeOwn(player, MobEffects.SPEED, previous);
            applied.remove(player.getUUID());
        }
        if (level <= 0) {
            return;
        }
        RuleEffects.refresh(player, MobEffects.SPEED, amplifier, EFFECT_TICKS, true);
        applied.put(player.getUUID(), amplifier);
    }

    private void clear(ServerPlayer player) {
        Integer previous = applied.remove(player.getUUID());
        if (previous != null) {
            RuleEffects.removeOwn(player, MobEffects.SPEED, previous);
        }
    }
}
