package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.HunterVictoryType;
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
        FIELDS.put("wildPace", RulesDraft::wildPace);
        FIELDS.put("hunterDrop", c -> c.getHunterDeathDrops().name());
        FIELDS.put("runnerDrop", c -> c.getRunnerDeathDrops().name());
        FIELDS.put("speedrunBoost", RulesDraft::speedrunBoost);
        FIELDS.put("shopOn", c -> c.shopEnabled);
        FIELDS.put("adaptiveDraw", c -> c.adaptiveWildcardDraw);
        FIELDS.put("encounterCards", c -> c.encounterCards);
        FIELDS.put("encounterTrigger", c -> c.encounterTriggerBlocks);
        // The "more settings" list; its wildcard timing rows are part of the pace's rule.
        for (MoreRules.Row row : MoreRules.rules()) {
            if (!MoreRules.isTiming(row.key())) {
                FIELDS.put(row.key(), c -> row.get().applyAsInt(c));
            }
        }
    }

    /** Rules that only change between rounds (the server ignores them while a round runs). */
    public static final java.util.Set<String> ROUND_ONLY = java.util.Set.of(
            "runnerWin", "reachMode", "reachDist", "reachSpot", "hunterWin", "runnerLives", "hunterResp", "hunterLives", "preparing",
            "surviveBorder", "surviveRadius", "prepFence", "prepRadius", "prepWarn");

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
            case "wildPace" -> {
                to.wildcardPace = from.wildcardPace;
                to.wildcardIntervalMode = from.wildcardIntervalMode;
                to.wildcardIntervalSeconds = from.wildcardIntervalSeconds;
                to.wildcardIntervalMinSeconds = from.wildcardIntervalMinSeconds;
                to.wildcardIntervalMaxSeconds = from.wildcardIntervalMaxSeconds;
                to.wildcardDurationMode = from.wildcardDurationMode;
                to.wildcardDurationSeconds = from.wildcardDurationSeconds;
                to.wildcardDurationMinSeconds = from.wildcardDurationMinSeconds;
                to.wildcardDurationMaxSeconds = from.wildcardDurationMaxSeconds;
            }
            case "hunterDrop" -> to.hunterDeathDrops = from.hunterDeathDrops;
            case "runnerDrop" -> to.runnerDeathDrops = from.runnerDeathDrops;
            case "speedrunBoost" -> {
                to.piglinPearlBoostEnabled = from.piglinPearlBoostEnabled;
                to.blazeRodChanceEnabled = from.blazeRodChanceEnabled;
            }
            case "shopOn" -> to.shopEnabled = from.shopEnabled;
            case "adaptiveDraw" -> to.adaptiveWildcardDraw = from.adaptiveWildcardDraw;
            case "encounterCards" -> to.encounterCards = from.encounterCards;
            case "encounterTrigger" -> to.encounterTriggerBlocks = from.encounterTriggerBlocks;
            default -> {
                MoreRules.Row row = MoreRules.rules().stream().filter(r -> r.key().equals(key)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Unknown rule " + key));
                row.set().accept(to, row.get().applyAsInt(from));
            }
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

    /** The pace, with its own timings when they are hand-written (Custom). */
    public static String wildPace(ModConfig c) {
        if (!"CUSTOM".equals(c.wildcardPace)) {
            return c.wildcardPace;
        }
        return "CUSTOM:" + c.wildcardIntervalMode + c.wildcardIntervalSeconds + "," + c.wildcardIntervalMinSeconds + "-"
                + c.wildcardIntervalMaxSeconds + ":" + c.wildcardDurationMode + c.wildcardDurationSeconds + ","
                + c.wildcardDurationMinSeconds + "-" + c.wildcardDurationMaxSeconds;
    }

    public static String runnerWin(ModConfig c) {
        return switch (c.getRunnerVictoryType()) {
            case DRAGON -> "DRAGON";
            case SURVIVE_TIME -> "SURVIVE";
            case COLLECT_ITEM -> "COLLECT";
            case REACH_LOCATION -> "REACH";
        };
    }

    public static void setRunnerWin(String v) {
        RulePresets.setRunnerWin(draft, v);
    }

    public static String hunterWin(ModConfig c) {
        if (c.getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT) {
            return "KILLS";
        }
        return c.getRunnerTeamLossMode() == RunnerTeamLossMode.ANY_RUNNER_OUT ? "ANY" : "ALL";
    }

    public static void setHunterWin(String v) {
        RulePresets.setHunterWin(draft, v);
    }

    /** Runner lives 1–99; kill-count rounds have unlimited runner lives (shown as 0 here). */
    public static int runnerLives(ModConfig c) {
        if (c.getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT) {
            return 0;
        }
        return c.getRunnerRespawnMode() == RespawnMode.NO_RESPAWN ? 1 : Math.max(1, c.runnerLives);
    }

    public static void setRunnerLives(int n) {
        RulePresets.setRunnerLives(draft, n);
    }

    public static String hunterResp(ModConfig c) {
        return c.getHunterRespawnMode() == RespawnMode.INFINITE ? "INF" : "LIM";
    }

    public static void setHunterResp(String v) {
        RulePresets.setHunterResp(draft, v);
    }

    public static int hunterLives(ModConfig c) {
        return c.getHunterRespawnMode() == RespawnMode.NO_RESPAWN ? 1 : Math.max(1, c.hunterLives);
    }

    public static void setHunterLives(int n) {
        RulePresets.setHunterLives(draft, n);
    }

    public static boolean speedrunBoost(ModConfig c) {
        return c.piglinPearlBoostEnabled && c.blazeRodChanceEnabled;
    }

    public static void setSpeedrunBoost(boolean on) {
        RulePresets.setSpeedrunBoost(draft, on);
    }

    public static void setDrop(String team, String v) {
        RulePresets.setDrop(draft, team, v);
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
        RulePresets.apply(draft, index);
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
