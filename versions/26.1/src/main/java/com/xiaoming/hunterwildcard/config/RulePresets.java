package com.xiaoming.hunterwildcard.config;

import com.xiaoming.hunterwildcard.game.HunterVictoryType;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.respawn.RespawnMode;
import com.xiaoming.hunterwildcard.respawn.RunnerTeamLossMode;

/**
 * The formats (rule presets) of the console's rules page and of the lobby, and the simplified rules they are made of,
 * as changes to a {@link ModConfig}. A format changes only the simplified rules, never the deck. The console applies
 * them to its draft, the server to the config when a round starts from the lobby.
 */
public final class RulePresets {
    /** Number of formats, in the order both lists show them. */
    public static final int COUNT = 4;
    /** The lobby's choice to leave the rules as they are. */
    public static final int KEEP = COUNT;

    private RulePresets() {
    }

    public static void apply(ModConfig c, int index) {
        setRunnerWin(c, runnerWin(index));
        switch (index) {
            case 0 -> {
                setHunterWin(c, "ALL");
                setRunnerLives(c, 1);
                setHunterResp(c, "INF");
                c.wildcardPace = "OFF";
                setDrop(c, "hunter", "DROP");
                setDrop(c, "runner", "DROP");
                setSpeedrunBoost(c, false);
                c.shopEnabled = false;
            }
            case 1 -> {
                common(c);
                setSpeedrunBoost(c, true);
            }
            case 2 -> {
                c.surviveTimeSeconds = 900;
                common(c);
            }
            default -> {
                c.targetItemId = "minecraft:diamond";
                c.targetItemCount = 16;
                common(c);
            }
        }
        c.validate();
    }

    /** The runners' goal preset {@code index} sets ({@link #setRunnerWin}). */
    public static String runnerWin(int index) {
        return switch (index) {
            case 0, 1 -> "DRAGON";
            case 2 -> "SURVIVE";
            default -> "COLLECT";
        };
    }

    private static void common(ModConfig c) {
        setHunterWin(c, "ALL");
        setRunnerLives(c, 3);
        setHunterResp(c, "INF");
        c.wildcardPace = "STANDARD";
        c.shopEnabled = true;
    }

    public static void setRunnerWin(ModConfig c, String v) {
        c.runnerVictoryType = switch (v) {
            case "SURVIVE" -> RunnerVictoryType.SURVIVE_TIME.name();
            case "COLLECT" -> RunnerVictoryType.COLLECT_ITEM.name();
            case "REACH" -> RunnerVictoryType.REACH_LOCATION.name();
            default -> RunnerVictoryType.DRAGON.name();
        };
        c.validate();
    }

    public static void setHunterWin(ModConfig c, String v) {
        if ("KILLS".equals(v)) {
            c.hunterVictoryType = HunterVictoryType.RUNNER_KILL_COUNT.name();
        } else {
            c.hunterVictoryType = HunterVictoryType.RUNNERS_OUT.name();
            c.runnerTeamLossMode = ("ANY".equals(v) ? RunnerTeamLossMode.ANY_RUNNER_OUT : RunnerTeamLossMode.ALL_RUNNERS_OUT).name();
            // Kill-count rounds force runners to infinite respawns; coming back gives them their lives again.
            if (c.getRunnerRespawnMode() == RespawnMode.INFINITE) {
                c.runnerRespawnMode = RespawnMode.LIMITED_LIVES.name();
            }
        }
        c.validate();
    }

    /** Runner lives 1–99 (kill-count rounds keep unlimited runner lives whatever is set here). */
    public static void setRunnerLives(ModConfig c, int n) {
        c.runnerRespawnMode = RespawnMode.LIMITED_LIVES.name();
        c.runnerLives = Math.max(1, Math.min(99, n));
        c.validate();
    }

    public static void setHunterResp(ModConfig c, String v) {
        c.hunterRespawnMode = ("INF".equals(v) ? RespawnMode.INFINITE : RespawnMode.LIMITED_LIVES).name();
        if (!"INF".equals(v) && c.hunterLives < 1) {
            c.hunterLives = 5;
        }
        c.validate();
    }

    public static void setHunterLives(ModConfig c, int n) {
        c.hunterRespawnMode = RespawnMode.LIMITED_LIVES.name();
        c.hunterLives = Math.max(1, Math.min(99, n));
        c.validate();
    }

    /**
     * One wildcard timing set by hand ({@code interval}: the time between wildcards, otherwise how long one lasts): the
     * pace turns Custom and the other timing keeps what the pace had. Wildcards that are off stay off.
     */
    public static void setWildcardTiming(ModConfig c, boolean interval, int seconds) {
        if (c.wildcardsOff()) {
            return;
        }
        int[] named = ModConfig.WILDCARD_PACES.get(c.wildcardPace);
        if (named != null) {
            c.wildcardIntervalSeconds = named[0];
            c.wildcardDurationSeconds = named[1];
        }
        c.wildcardPace = "CUSTOM";
        if (interval) {
            c.wildcardIntervalMode = "FIXED";
            c.wildcardIntervalSeconds = seconds;
        } else {
            c.wildcardDurationMode = "FIXED";
            c.wildcardDurationSeconds = seconds;
        }
        c.validate();
    }

    /** A wildcard timing as the pace has it now, in seconds; a random one (written in the file) gives its lower end. */
    public static int wildcardTiming(ModConfig c, boolean interval) {
        int[] named = ModConfig.WILDCARD_PACES.get(c.wildcardPace);
        if (named != null) {
            return named[interval ? 0 : 1];
        }
        if (interval) {
            return c.isWildcardIntervalRandom() ? c.wildcardIntervalMinSeconds : c.wildcardIntervalSeconds;
        }
        return c.isWildcardDurationRandom() ? c.wildcardDurationMinSeconds : c.wildcardDurationSeconds;
    }

    public static void setSpeedrunBoost(ModConfig c, boolean on) {
        c.piglinPearlBoostEnabled = on;
        c.blazeRodChanceEnabled = on;
    }

    /** What a side's items do on death: {@code "DROP"}, {@code "PARTIAL"} or {@code "KEEP"} ({@link DeathDropMode}). */
    public static void setDrop(ModConfig c, String team, String v) {
        String mode = DeathDropMode.fromConfig(v).name();
        if ("hunter".equals(team)) {
            c.hunterDeathDrops = mode;
        } else {
            c.runnerDeathDrops = mode;
        }
    }
}
