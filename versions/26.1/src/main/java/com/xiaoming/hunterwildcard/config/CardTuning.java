package com.xiaoming.hunterwildcard.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/**
 * The numeric settings of the newer wildcards, the encounter cards, the draw weighting, the stalemate duel, the duel's
 * length, the late game, the partial death drop and the reconnect grace time, kept in one table.
 *
 * <p>The values themselves are plain {@link ModConfig} fields (so they sit in the JSON file like every other
 * setting). This table is the single place that knows their ranges: {@link ModConfig#validate()} clamps through it,
 * {@code copyFrom}/{@code copyLiveFrom} copy through it, and the config packet carries it as a name-to-value map,
 * so a client saving the rules screen can never reset one of them to its default by leaving it out.</p>
 */
public final class CardTuning {
    public record Setting(String name, ToIntFunction<ModConfig> get, ObjIntConsumer<ModConfig> set, int min, int max) {
        int clamp(int value) {
            return Math.max(min, Math.min(max, value));
        }
    }

    public static final List<Setting> SETTINGS = List.of(
            s("rubberBandNearBlocks", c -> c.rubberBandNearBlocks, (c, v) -> c.rubberBandNearBlocks = v, 1, 10_000),
            s("rubberBandNearSpeedLevel", c -> c.rubberBandNearSpeedLevel, (c, v) -> c.rubberBandNearSpeedLevel = v, 1, 50),
            s("rubberBandMidBlocks", c -> c.rubberBandMidBlocks, (c, v) -> c.rubberBandMidBlocks = v, 1, 10_000),
            s("rubberBandMidSpeedLevel", c -> c.rubberBandMidSpeedLevel, (c, v) -> c.rubberBandMidSpeedLevel = v, 1, 50),
            s("rubberBandFarBlocks", c -> c.rubberBandFarBlocks, (c, v) -> c.rubberBandFarBlocks = v, 1, 30_000),
            s("rubberBandFarSpeedLevel", c -> c.rubberBandFarSpeedLevel, (c, v) -> c.rubberBandFarSpeedLevel = v, 1, 50),
            s("rubberBandRunnerDangerBlocks", c -> c.rubberBandRunnerDangerBlocks, (c, v) -> c.rubberBandRunnerDangerBlocks = v, 1, 500),
            s("rubberBandRunnerSpeedLevel", c -> c.rubberBandRunnerSpeedLevel, (c, v) -> c.rubberBandRunnerSpeedLevel = v, 1, 50),
            s("airdropTriggerBlocks", c -> c.airdropTriggerBlocks, (c, v) -> c.airdropTriggerBlocks = v, 1, 30_000),
            s("airdropIntervalSeconds", c -> c.airdropIntervalSeconds, (c, v) -> c.airdropIntervalSeconds = v, 1, 3600),
            s("airdropMinBlocks", c -> c.airdropMinBlocks, (c, v) -> c.airdropMinBlocks = v, 4, 1000),
            s("airdropMaxBlocks", c -> c.airdropMaxBlocks, (c, v) -> c.airdropMaxBlocks = v, 4, 1000),
            s("airdropDelaySeconds", c -> c.airdropDelaySeconds, (c, v) -> c.airdropDelaySeconds = v, 0, 60),
            s("signpostRunnerRadius", c -> c.signpostRunnerRadius, (c, v) -> c.signpostRunnerRadius = v, 8, 500),
            s("signpostHunterMinBlocks", c -> c.signpostHunterMinBlocks, (c, v) -> c.signpostHunterMinBlocks = v, 8, 2000),
            s("signpostHunterMaxBlocks", c -> c.signpostHunterMaxBlocks, (c, v) -> c.signpostHunterMaxBlocks = v, 8, 2000),
            s("progressBlazeRods", c -> c.progressBlazeRods, (c, v) -> c.progressBlazeRods = v, 1, 64),
            s("progressEnderPearls", c -> c.progressEnderPearls, (c, v) -> c.progressEnderPearls = v, 1, 64),
            s("loanerGearSharpness", c -> c.loanerGearSharpness, (c, v) -> c.loanerGearSharpness = v, 0, 10),
            s("underdogEffectLevel", c -> c.underdogEffectLevel, (c, v) -> c.underdogEffectLevel = v, 1, 10),
            s("bloodRageDamagePercent", c -> c.bloodRageDamagePercent, (c, v) -> c.bloodRageDamagePercent = v, 100, 1000),
            s("deadlineDurationSeconds", c -> c.deadlineDurationSeconds, (c, v) -> c.deadlineDurationSeconds = v, 10, 3600),
            s("deadlineBlazeRods", c -> c.deadlineBlazeRods, (c, v) -> c.deadlineBlazeRods = v, 1, 64),
            s("deadlineEnderPearls", c -> c.deadlineEnderPearls, (c, v) -> c.deadlineEnderPearls = v, 1, 64),
            s("deadlineDragonDamage", c -> c.deadlineDragonDamage, (c, v) -> c.deadlineDragonDamage = v, 1, 200),
            s("deadlineRewardLives", c -> c.deadlineRewardLives, (c, v) -> c.deadlineRewardLives = v, 0, 10),
            s("deadlineRewardSpeedSeconds", c -> c.deadlineRewardSpeedSeconds, (c, v) -> c.deadlineRewardSpeedSeconds = v, 0, 600),
            s("deadlineRewardSpeedLevel", c -> c.deadlineRewardSpeedLevel, (c, v) -> c.deadlineRewardSpeedLevel = v, 1, 50),
            s("deadlineGlowSeconds", c -> c.deadlineGlowSeconds, (c, v) -> c.deadlineGlowSeconds = v, 0, 600),
            s("harvestBlazeRodMin", c -> c.harvestBlazeRodMin, (c, v) -> c.harvestBlazeRodMin = v, 1, 64),
            s("harvestBlazeRodMax", c -> c.harvestBlazeRodMax, (c, v) -> c.harvestBlazeRodMax = v, 1, 64),
            s("harvestEnderPearls", c -> c.harvestEnderPearls, (c, v) -> c.harvestEnderPearls = v, 1, 16),
            s("harvestBarterPearlChancePercent", c -> c.harvestBarterPearlChancePercent, (c, v) -> c.harvestBarterPearlChancePercent = v, 0, 100),
            s("harvestBarterPearlMin", c -> c.harvestBarterPearlMin, (c, v) -> c.harvestBarterPearlMin = v, 1, 16),
            s("harvestBarterPearlMax", c -> c.harvestBarterPearlMax, (c, v) -> c.harvestBarterPearlMax = v, 1, 16),
            s("exposureScanSeconds", c -> c.exposureScanSeconds, (c, v) -> c.exposureScanSeconds = v, 5, 600),
            s("regroupDelaySeconds", c -> c.regroupDelaySeconds, (c, v) -> c.regroupDelaySeconds = v, 0, 60),
            s("bountySeconds", c -> c.bountySeconds, (c, v) -> c.bountySeconds = v, 10, 3600),
            s("bountyRewardLives", c -> c.bountyRewardLives, (c, v) -> c.bountyRewardLives = v, 0, 10),
            s("encounterTriggerBlocks", c -> c.encounterTriggerBlocks, (c, v) -> c.encounterTriggerBlocks = v, 4, 500),
            s("encounterCalmSeconds", c -> c.encounterCalmSeconds, (c, v) -> c.encounterCalmSeconds = v, 5, 600),
            s("encounterSeparationBlocks", c -> c.encounterSeparationBlocks, (c, v) -> c.encounterSeparationBlocks = v, 8, 1000),
            s("encounterJoinRadiusBlocks", c -> c.encounterJoinRadiusBlocks, (c, v) -> c.encounterJoinRadiusBlocks = v, 4, 500),
            s("encounterCooldownSeconds", c -> c.encounterCooldownSeconds, (c, v) -> c.encounterCooldownSeconds = v, 0, 3600),
            s("encounterMaxSeconds", c -> c.encounterMaxSeconds, (c, v) -> c.encounterMaxSeconds = v, 10, 3600),
            s("drawRunnerRecentDeathSeconds", c -> c.drawRunnerRecentDeathSeconds, (c, v) -> c.drawRunnerRecentDeathSeconds = v, 0, 3600),
            s("drawHunterQuietSeconds", c -> c.drawHunterQuietSeconds, (c, v) -> c.drawHunterQuietSeconds = v, 0, 7200),
            s("drawHunterFarBlocks", c -> c.drawHunterFarBlocks, (c, v) -> c.drawHunterFarBlocks = v, 1, 30_000),
            s("drawBehindWeightPercent", c -> c.drawBehindWeightPercent, (c, v) -> c.drawBehindWeightPercent = v, 100, 2000),
            s("drawAheadWeightPercent", c -> c.drawAheadWeightPercent, (c, v) -> c.drawAheadWeightPercent = v, 1, 100),
            s("stalemateDuelSeconds", c -> c.stalemateDuelSeconds, (c, v) -> c.stalemateDuelSeconds = v, 0, 3600),
            s("stalemateDuelBlocks", c -> c.stalemateDuelBlocks, (c, v) -> c.stalemateDuelBlocks = v, 8, 1000),
            s("duelFightSeconds", c -> c.duelFightSeconds, (c, v) -> c.duelFightSeconds = v, 30, 600),
            s("lateGameMinutes", c -> c.lateGameMinutes, (c, v) -> c.lateGameMinutes = v, 0, 600),
            s("deathDropPartialPercent", c -> c.deathDropPartialPercent, (c, v) -> c.deathDropPartialPercent = v, 0, 100),
            s("reconnectGraceSeconds", c -> c.reconnectGraceSeconds, (c, v) -> c.reconnectGraceSeconds = v, 0, 3600)
    );

    private static final Map<String, Setting> BY_NAME = byName();

    private CardTuning() {
    }

    /** Clamps every value into its range, then keeps each lower bound at or below its upper bound. */
    public static void clamp(ModConfig config) {
        for (Setting setting : SETTINGS) {
            setting.set().accept(config, setting.clamp(setting.get().applyAsInt(config)));
        }
        config.rubberBandMidBlocks = Math.max(config.rubberBandNearBlocks, config.rubberBandMidBlocks);
        config.rubberBandFarBlocks = Math.max(config.rubberBandMidBlocks, config.rubberBandFarBlocks);
        config.airdropMaxBlocks = Math.max(config.airdropMinBlocks, config.airdropMaxBlocks);
        config.signpostHunterMaxBlocks = Math.max(config.signpostHunterMinBlocks, config.signpostHunterMaxBlocks);
        config.harvestBlazeRodMax = Math.max(config.harvestBlazeRodMin, config.harvestBlazeRodMax);
        config.harvestBarterPearlMax = Math.max(config.harvestBarterPearlMin, config.harvestBarterPearlMax);
        config.encounterSeparationBlocks = Math.max(config.encounterJoinRadiusBlocks, config.encounterSeparationBlocks);
        config.encounterTriggerBlocks = Math.min(config.encounterTriggerBlocks, config.encounterJoinRadiusBlocks);
    }

    public static void copy(ModConfig from, ModConfig to) {
        for (Setting setting : SETTINGS) {
            setting.set().accept(to, setting.get().applyAsInt(from));
        }
    }

    /** The setting called {@code name}, or null when this build has none of that name. */
    public static Setting get(String name) {
        return BY_NAME.get(name);
    }

    public static Map<String, Integer> values(ModConfig config) {
        Map<String, Integer> values = new LinkedHashMap<>();
        for (Setting setting : SETTINGS) {
            values.put(setting.name(), setting.get().applyAsInt(config));
        }
        return values;
    }

    /** Applies known names only; a value from an older or newer peer that this build does not know is ignored. */
    public static void apply(ModConfig config, Map<String, Integer> values) {
        values.forEach((name, value) -> {
            Setting setting = BY_NAME.get(name);
            if (setting != null && value != null) {
                setting.set().accept(config, setting.clamp(value));
            }
        });
    }

    private static Setting s(String name, ToIntFunction<ModConfig> get, ObjIntConsumer<ModConfig> set, int min, int max) {
        return new Setting(name, get, set, min, max);
    }

    private static Map<String, Setting> byName() {
        Map<String, Setting> map = new LinkedHashMap<>();
        for (Setting setting : SETTINGS) {
            map.put(setting.name(), setting);
        }
        return Map.copyOf(map);
    }
}
