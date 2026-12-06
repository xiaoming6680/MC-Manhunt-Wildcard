package com.xiaoming.hunterwildcard.lobby;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;

/**
 * The key settings of the lobby's parameter step, each with four tiers. Members vote for a tier, the host picks one
 * or leaves the setting as the format has it (tier -1). They are applied in this order, after the format, so the
 * wildcard duration takes the interval of the pace picked before it.
 */
public enum LobbyParam {
    /** Seconds the runners have before the hunters are let go. */
    PREPARING(30, 60, 90, 120),
    /** Lives of each runner. */
    RUNNER_LIVES(1, 2, 3, 5),
    /** How often wildcards are drawn: off, relaxed, standard, intense. */
    PACE(0, 1, 2, 3),
    /** Seconds a situation card lasts; the pace turns Custom and keeps its interval. No effect while wildcards are off. */
    WILD_DURATION(60, 90, 120, 180),
    /** Radius of the timed-survival world border; only timed-survival rounds offer and apply it. */
    SURVIVE_BORDER(250, 500, 1000, 2000);

    public static final int TIERS = 4;
    public static final String[] PACES = {"OFF", "RELAXED", "STANDARD", "INTENSE"};

    private final int[] values;

    LobbyParam(int... values) {
        this.values = values;
    }

    public static LobbyParam byName(String name) {
        for (LobbyParam param : values()) {
            if (param.name().equals(name)) {
                return param;
            }
        }
        return null;
    }

    public int value(int tier) {
        return values[tier];
    }

    public void apply(ModConfig c, int tier) {
        switch (this) {
            case PREPARING -> c.preparingSeconds = values[tier];
            case RUNNER_LIVES -> RulePresets.setRunnerLives(c, values[tier]);
            case PACE -> c.wildcardPace = PACES[tier];
            case WILD_DURATION -> RulePresets.setWildcardTiming(c, false, values[tier]);
            case SURVIVE_BORDER -> {
                c.surviveBorderEnabled = true;
                c.surviveBorderRadius = values[tier];
            }
        }
    }

    /** False for a setting the round of {@code c} does not use (the border outside timed-survival rounds). */
    public boolean appliesTo(ModConfig c) {
        return this != SURVIVE_BORDER || c.getRunnerVictoryType() == RunnerVictoryType.SURVIVE_TIME;
    }

    /** The tier the config is at, or -1 when it lies between the tiers. */
    public int tierOf(ModConfig c) {
        int current = switch (this) {
            case PREPARING -> c.preparingSeconds;
            case RUNNER_LIVES -> c.runnerLives;
            case PACE -> java.util.Arrays.asList(PACES).indexOf(c.wildcardPace);
            case WILD_DURATION -> c.wildcardsOff() || "CUSTOM".equals(c.wildcardPace) && c.isWildcardDurationRandom()
                    ? -1 : RulePresets.wildcardTiming(c, false);
            case SURVIVE_BORDER -> c.surviveBorderEnabled ? c.surviveBorderRadius : -1;
        };
        for (int tier = 0; tier < TIERS; tier++) {
            if (values[tier] == current) {
                return tier;
            }
        }
        return -1;
    }
}
