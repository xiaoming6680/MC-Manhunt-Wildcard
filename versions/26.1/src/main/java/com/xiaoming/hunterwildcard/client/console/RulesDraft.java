package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.HunterVictoryType;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.ConfigSnapshot;
import com.xiaoming.hunterwildcard.respawn.RespawnMode;
import com.xiaoming.hunterwildcard.respawn.RunnerTeamLossMode;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.Minecraft;

/**
 * Client draft of the 2.0 rules page and card deck. The page shows a handful of simplified rules; each maps onto
 * one or more fields of {@link ModConfig}, which is what is sent to the server (the server keeps validating and
 * accepts only live fields during a round).
 *
 * <p>When a new server snapshot arrives, the draft becomes that snapshot plus the rules and cards edited here
 * (a three-way merge), so changes another operator made meanwhile are kept and only the local edits are sent. The
 * snapshot the merge was based on goes with an apply, and the server refuses it if its config moved on since.</p>
 */
public final class RulesDraft {
    /** Simplified rule keys shown on the rules page, in the order the change counter walks them. */
    public static final Map<String, Function<ModConfig, Object>> FIELDS = new LinkedHashMap<>();

    static {
        FIELDS.put("runnerWin", RulesDraft::runnerWin);
        FIELDS.put("surviveTime", c -> c.surviveTimeSeconds);
        FIELDS.put("item", c -> c.targetItemId);
        FIELDS.put("itemN", c -> c.targetItemCount);
        FIELDS.put("reachMode", c -> c.reachMode);
        FIELDS.put("reachDist", c -> c.reachDistance);
        FIELDS.put("reachSpot", c -> "HERE".equals(c.reachMode) ? c.targetDimension + c.targetX + "," + c.targetY + "," + c.targetZ : "");
        FIELDS.put("hunterWin", RulesDraft::hunterWin);
        FIELDS.put("killTarget", c -> c.hunterRunnerKillTarget);
        FIELDS.put("runnerLives", RulesDraft::runnerLives);
        FIELDS.put("hunterResp", RulesDraft::hunterResp);
        FIELDS.put("hunterLives", RulesDraft::hunterLives);
        FIELDS.put("preparing", c -> c.preparingSeconds);
        FIELDS.put("wildPace", c -> c.wildcardPace);
        FIELDS.put("hunterDrop", c -> c.hunterDeathNoDrops ? "KEEP" : "DROP");
        FIELDS.put("runnerDrop", c -> c.runnerDeathNoDrops ? "KEEP" : "DROP");
        FIELDS.put("speedrunBoost", RulesDraft::speedrunBoost);
        FIELDS.put("shopOn", c -> c.shopEnabled);
        FIELDS.put("adaptiveDraw", c -> c.adaptiveWildcardDraw);
    }

    /** Rules that only change between rounds (the server ignores them while a round runs). */
    public static final java.util.Set<String> ROUND_ONLY = java.util.Set.of(
            "runnerWin", "reachMode", "reachDist", "reachSpot", "hunterWin", "runnerLives", "hunterResp", "hunterLives", "preparing");

    private static ModConfig base;
    private static ModConfig draft;
    private static ConfigSnapshot seen;

    private RulesDraft() {
    }

    /** Moves the draft onto the latest snapshot, keeping the rules and cards edited here. */
    public static void rebase() {
        ConfigSnapshot latest = ConfigDraft.latest;
        if (latest == null || latest.equals(seen)) {
            return;
        }
        ModConfig merged = latest.toConfig();
        if (draft != null && base != null) {
            for (String key : FIELDS.keySet()) {
                if (changed(key)) {
                    copyRule(key, draft, merged);
                }
            }
            for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
                if (cardChanged(card.id())) {
                    merged.enabledWildcards.put(card.id(), draft.isWildcardEnabled(card.id()));
                }
            }
            merged.validate();
        }
        seen = latest;
        base = latest.toConfig();
        draft = merged;
    }

    /** Copies the config fields behind one simplified rule. */
    private static void copyRule(String key, ModConfig from, ModConfig to) {
        switch (key) {
            case "runnerWin" -> to.runnerVictoryType = from.runnerVictoryType;
            case "surviveTime" -> to.surviveTimeSeconds = from.surviveTimeSeconds;
            case "item" -> to.targetItemId = from.targetItemId;
            case "itemN" -> to.targetItemCount = from.targetItemCount;
            case "reachMode" -> to.reachMode = from.reachMode;
            case "reachDist" -> to.reachDistance = from.reachDistance;
            case "reachSpot" -> {
                to.targetDimension = from.targetDimension;
                to.targetX = from.targetX;
                to.targetY = from.targetY;
                to.targetZ = from.targetZ;
            }
            case "hunterWin" -> {
                to.hunterVictoryType = from.hunterVictoryType;
                to.runnerTeamLossMode = from.runnerTeamLossMode;
                to.runnerRespawnMode = from.runnerRespawnMode;
            }
            case "killTarget" -> to.hunterRunnerKillTarget = from.hunterRunnerKillTarget;
            case "runnerLives" -> {
                to.runnerRespawnMode = from.runnerRespawnMode;
                to.runnerLives = from.runnerLives;
            }
            case "hunterResp", "hunterLives" -> {
                to.hunterRespawnMode = from.hunterRespawnMode;
                to.hunterLives = from.hunterLives;
            }
            case "preparing" -> to.preparingSeconds = from.preparingSeconds;
            case "wildPace" -> to.wildcardPace = from.wildcardPace;
            case "hunterDrop" -> to.hunterDeathNoDrops = from.hunterDeathNoDrops;
            case "runnerDrop" -> to.runnerDeathNoDrops = from.runnerDeathNoDrops;
            case "speedrunBoost" -> {
                to.piglinPearlBoostEnabled = from.piglinPearlBoostEnabled;
                to.blazeRodChanceEnabled = from.blazeRodChanceEnabled;
            }
            case "shopOn" -> to.shopEnabled = from.shopEnabled;
            case "adaptiveDraw" -> to.adaptiveWildcardDraw = from.adaptiveWildcardDraw;
            default -> throw new IllegalArgumentException("Unknown rule " + key);
        }
    }

    public static boolean ready() {
        return draft != null;
    }

    public static ModConfig d() {
        return draft;
    }

    public static ModConfig base() {
        return base;
    }

    public static Object value(String key) {
        return draft == null ? null : FIELDS.get(key).apply(draft);
    }

    public static boolean changed(String key) {
        return draft != null && !Objects.equals(FIELDS.get(key).apply(draft), FIELDS.get(key).apply(base));
    }

    public static boolean cardChanged(String id) {
        return draft != null && draft.isWildcardEnabled(id) != base.isWildcardEnabled(id);
    }

    public static int changes() {
        if (draft == null || base == null) {
            return 0;
        }
        int n = 0;
        for (String key : FIELDS.keySet()) {
            if (changed(key)) {
                n++;
            }
        }
        for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
            if (cardChanged(card.id())) {
                n++;
            }
        }
        return n;
    }

    public static void revert() {
        if (ConfigDraft.latest != null) {
            seen = ConfigDraft.latest;
            base = seen.toConfig();
            draft = seen.toConfig();
        }
    }

    public static void apply(ConsoleScreen screen) {
        if (draft == null || seen == null) {
            return;
        }
        draft.validate();
        ConfigSnapshot snapshot = ConfigSnapshot.from(draft);
        long id = ConfigDraft.submit(snapshot);
        screen.send(new HunterWildcardPackets.UpdateConfigPayload(snapshot, seen, id));
        screen.fxScan(screen.cx0(), screen.cx0() + screen.cw(), 30, screen.gh() - 32);
    }

    // ---------------------------------------------------------------- simplified rules over ModConfig

    public static String runnerWin(ModConfig c) {
        return switch (c.getRunnerVictoryType()) {
            case DRAGON -> "DRAGON";
            case SURVIVE_TIME -> "SURVIVE";
            case COLLECT_ITEM -> "COLLECT";
            case REACH_LOCATION -> "REACH";
        };
    }

    public static void setRunnerWin(String v) {
        draft.runnerVictoryType = switch (v) {
            case "SURVIVE" -> RunnerVictoryType.SURVIVE_TIME.name();
            case "COLLECT" -> RunnerVictoryType.COLLECT_ITEM.name();
            case "REACH" -> RunnerVictoryType.REACH_LOCATION.name();
            default -> RunnerVictoryType.DRAGON.name();
        };
        draft.validate();
    }

    public static String hunterWin(ModConfig c) {
        if (c.getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT) {
            return "KILLS";
        }
        return c.getRunnerTeamLossMode() == RunnerTeamLossMode.ANY_RUNNER_OUT ? "ANY" : "ALL";
    }

    public static void setHunterWin(String v) {
        if ("KILLS".equals(v)) {
            draft.hunterVictoryType = HunterVictoryType.RUNNER_KILL_COUNT.name();
        } else {
            draft.hunterVictoryType = HunterVictoryType.RUNNERS_OUT.name();
            draft.runnerTeamLossMode = ("ANY".equals(v) ? RunnerTeamLossMode.ANY_RUNNER_OUT : RunnerTeamLossMode.ALL_RUNNERS_OUT).name();
            // Kill-count rounds force runners to infinite respawns; coming back gives them their lives again.
            if (draft.getRunnerRespawnMode() == RespawnMode.INFINITE) {
                draft.runnerRespawnMode = RespawnMode.LIMITED_LIVES.name();
            }
        }
        draft.validate();
    }

    /** Runner lives 1–99; kill-count rounds have unlimited runner lives (shown as 0 here). */
    public static int runnerLives(ModConfig c) {
        if (c.getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT) {
            return 0;
        }
        return c.getRunnerRespawnMode() == RespawnMode.NO_RESPAWN ? 1 : Math.max(1, c.runnerLives);
    }

    public static void setRunnerLives(int n) {
        draft.runnerRespawnMode = RespawnMode.LIMITED_LIVES.name();
        draft.runnerLives = Math.max(1, Math.min(99, n));
        draft.validate();
    }

    public static String hunterResp(ModConfig c) {
        return c.getHunterRespawnMode() == RespawnMode.INFINITE ? "INF" : "LIM";
    }

    public static void setHunterResp(String v) {
        draft.hunterRespawnMode = ("INF".equals(v) ? RespawnMode.INFINITE : RespawnMode.LIMITED_LIVES).name();
        if (!"INF".equals(v) && draft.hunterLives < 1) {
            draft.hunterLives = 5;
        }
        draft.validate();
    }

    public static int hunterLives(ModConfig c) {
        return c.getHunterRespawnMode() == RespawnMode.NO_RESPAWN ? 1 : Math.max(1, c.hunterLives);
    }

    public static void setHunterLives(int n) {
        draft.hunterRespawnMode = RespawnMode.LIMITED_LIVES.name();
        draft.hunterLives = Math.max(1, Math.min(99, n));
        draft.validate();
    }

    public static boolean speedrunBoost(ModConfig c) {
        return c.piglinPearlBoostEnabled && c.blazeRodChanceEnabled;
    }

    public static void setSpeedrunBoost(boolean on) {
        draft.piglinPearlBoostEnabled = on;
        draft.blazeRodChanceEnabled = on;
    }

    public static void setDrop(String team, String v) {
        boolean keep = "KEEP".equals(v);
        if ("hunter".equals(team)) {
            draft.hunterDeathNoDrops = keep;
        } else {
            draft.runnerDeathNoDrops = keep;
        }
    }

    public static void setCard(String id, boolean on) {
        draft.enabledWildcards.put(id, on);
    }

    /** "My position" target: the local player's block position and dimension. */
    public static void recordHere() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        draft.reachMode = "HERE";
        draft.targetDimension = player.level().dimension().identifier().toString();
        draft.targetX = player.getBlockX();
        draft.targetY = player.getBlockY();
        draft.targetZ = player.getBlockZ();
    }

    /** Presets of the rules page: they change only the simplified rules, never the deck. */
    public static void applyPreset(int index) {
        switch (index) {
            case 0 -> {
                setRunnerWin("DRAGON");
                setHunterWin("ALL");
                setRunnerLives(1);
                setHunterResp("INF");
                draft.wildcardPace = "OFF";
                setDrop("hunter", "DROP");
                setDrop("runner", "DROP");
                setSpeedrunBoost(false);
                draft.shopEnabled = false;
            }
            case 1 -> {
                setRunnerWin("DRAGON");
                common();
                setSpeedrunBoost(true);
            }
            case 2 -> {
                setRunnerWin("SURVIVE");
                draft.surviveTimeSeconds = 900;
                common();
            }
            default -> {
                setRunnerWin("COLLECT");
                draft.targetItemId = "minecraft:diamond";
                draft.targetItemCount = 16;
                common();
            }
        }
        draft.validate();
    }

    private static void common() {
        setHunterWin("ALL");
        setRunnerLives(3);
        setHunterResp("INF");
        draft.wildcardPace = "STANDARD";
        draft.shopEnabled = true;
    }

    /** True when applying preset {@code index} to the draft would change none of the simplified rules. */
    public static boolean presetActive(int index) {
        if (draft == null) {
            return false;
        }
        ModConfig saved = draft;
        ModConfig copy = ConfigSnapshot.from(draft).toConfig();
        draft = copy;
        applyPreset(index);
        draft = saved;
        for (Function<ModConfig, Object> f : FIELDS.values()) {
            if (!Objects.equals(f.apply(copy), f.apply(saved))) {
                return false;
            }
        }
        return true;
    }
}
