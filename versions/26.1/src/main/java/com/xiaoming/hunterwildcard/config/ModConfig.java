package com.xiaoming.hunterwildcard.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.game.HunterVictoryType;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.respawn.RespawnMode;
import com.xiaoming.hunterwildcard.respawn.RunnerTeamLossMode;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "hunterwildcard.json";
    /**
     * Bumped whenever a default changes in a way saved files should follow; see {@link #followNewDefaults}. Files
     * written before this field existed count as revision 1.
     */
    public static final int CONFIG_REVISION = 4;

    public int preparingSeconds = 60;
    public int endingSeconds = 10;
    public int compassUpdateSeconds = 3;
    public int hunterRespawnSeconds = 10;
    /** Downtime after an event ends, not the time between event starts. */
    public int wildcardIntervalSeconds = 180;
    public int wildcardDurationSeconds = 120;
    /** FIXED uses the single value above; RANDOM rolls between min and max every time. */
    public String wildcardIntervalMode = "FIXED";
    public int wildcardIntervalMinSeconds = 120;
    public int wildcardIntervalMaxSeconds = 240;
    public String wildcardDurationMode = "FIXED";
    public int wildcardDurationMinSeconds = 90;
    public int wildcardDurationMaxSeconds = 150;
    /**
     * RELAXED, STANDARD and INTENSE write fixed timings into the fields above; OFF draws no wildcards;
     * CUSTOM keeps the timing fields as they are (older configs with hand-written timings load as CUSTOM).
     */
    public String wildcardPace = "STANDARD";
    public int actionBarIntervalSeconds = 1;
    public int hunterRadarWarningDistance = 64;
    public int supplyDropIntervalSeconds = 60;
    public int spaceShiftIntervalSeconds = 60;
    public int blockDecaySeconds = 5;
    public int pearlFrenzyMaxPearls = 8;
    public int pearlFrenzyIntervalSeconds = 20;
    public int windChargeBrawlIntervalSeconds = 5;
    public int windChargeExplosionMultiplierPercent = 150;
    public int backroomsDurationSeconds = 180;
    public boolean hunterPrepareBoundaryEnabled = true;
    public int hunterPrepareBoundaryRadius = 20;
    public int hunterPrepareBoundaryWarnDistance = 3;
    /** DROP, PARTIAL or KEEP ({@link DeathDropMode}); files from before PARTIAL stored a keep switch, see {@link #migrateDeathDrops}. */
    public String runnerDeathDrops = DeathDropMode.DROP.name();
    public String hunterDeathDrops = DeathDropMode.DROP.name();
    /** Share of the slots that hold an item that a PARTIAL death drops, in percent. */
    public int deathDropPartialPercent = 50;
    /**
     * Item ids a PARTIAL death never draws: they stay with the player (a hunter's tracking compass never takes part
     * either). Set in the config file only: the console does not edit or send them.
     */
    public List<String> runnerDeathKeepItems = new ArrayList<>(List.of("minecraft:blaze_rod", "minecraft:blaze_powder",
            "minecraft:ender_pearl", "minecraft:ender_eye"));
    public List<String> hunterDeathKeepItems = new ArrayList<>();
    /**
     * A player who loses the connection during a round keeps side, lives and items this long; a side counts as gone
     * only once every member left and no seat is held any more. 0 gives the seat up at once.
     */
    public int reconnectGraceSeconds = 300;
    public boolean piglinPearlBoostEnabled = true;
    public int piglinPearlChancePercent = 20;
    public boolean blazeRodChanceEnabled = false;
    public int blazeRodChancePercent = 50;
    public int hunterDamageMultiplierPercent = 100;
    public int hunterSpeedPercent = 100;
    public int runnerSpeedPercent = 100;
    /** Seconds after a hunter last hit a runner during which any death of that runner still credits the hunter. */
    public int hunterHitCreditSeconds = 15;
    /** Pure environment deaths (no hunter involved) needed to count as one hunter kill in kill-count mode. */
    public int environmentDeathsPerKill = 1;
    /** Off: falls, mobs and other pure environment deaths never count towards the hunters' kill target. */
    public boolean environmentKillsEnabled = true;
    /** Respawn at a random surface spot away from the death point (and, for runners, away from hunters). */
    public boolean randomRespawnEnabled = true;
    /** Minimum distance from the death point; the maximum is twice this. */
    public int runnerRespawnDistance = 150;
    public int hunterRespawnDistance = 64;
    /** A respawning hunter is placed at least this far from every runner (best effort). */
    public int hunterRespawnRunnerClearance = 96;
    /** Extra respawn seconds per previous hunter death this round (capped at 60 extra). */
    public int hunterRespawnPenaltySeconds = 3;
    /** Vanilla locator bar stays on during a round but only shows players of your own side. */
    public boolean locatorBarTeamOnly = true;
    /** Survive-time rounds put a square world border of this radius (blocks from spawn) around the arena. */
    public boolean surviveBorderEnabled = true;
    public int surviveBorderRadius = 500;

    public String runnerVictoryType = "DRAGON";
    public String runnerWinMode = "ANY_ENABLED";
    public boolean enableDragonWin = true;
    public boolean enableSurviveTimeWin = false;
    public int surviveTimeSeconds = 900;
    public boolean enableReachLocationWin = false;
    public String targetDimension = "minecraft:overworld";
    public int targetX = 0;
    public int targetY = 80;
    public int targetZ = 0;
    public int targetRadius = 10;
    /**
     * RANDOM: a surface spot {@link #reachDistance} blocks from spawn is picked when a round starts and written into
     * the target fields; HERE: the target fields hold the position an admin recorded in the rules screen.
     */
    public String reachMode = "RANDOM";
    public int reachDistance = 1000;
    public boolean enableCollectItemWin = false;
    public String targetItemId = "minecraft:diamond";
    public int targetItemCount = 16;

    public String hunterRespawnMode = "INFINITE";
    public int hunterLives = 0;
    public String runnerRespawnMode = "LIMITED_LIVES";
    /** Three total lives leave room for wildcard accidents while deaths still cost inventory. */
    public int runnerLives = 3;
    public int runnerRespawnSeconds = 10;
    public String runnerTeamLossMode = "ALL_RUNNERS_OUT";
    public String hunterVictoryType = "RUNNERS_OUT";
    public boolean hunterWinByRunnerKillsEnabled = false;
    public int hunterRunnerKillTarget = 10;
    /** Points shop (B key); points are earned during a round and reset with it. */
    public boolean shopEnabled = true;
    /** Weights the wildcard draw by distance and by which side is behind; off draws from the plain pool. */
    public boolean adaptiveWildcardDraw = true;

    // Newer wildcards and the draw weighting. Ranges and transport live in CardTuning.
    /** Rubber band: hunter speed by distance to the nearest runner (Nether blocks count 8 times). */
    public int rubberBandNearBlocks = 100;
    public int rubberBandNearSpeedLevel = 3;
    public int rubberBandMidBlocks = 300;
    public int rubberBandMidSpeedLevel = 6;
    /** Beyond this, or in another dimension. */
    public int rubberBandFarBlocks = 800;
    public int rubberBandFarSpeedLevel = 10;
    /** A runner with a hunter this close gets the runner speed below. */
    public int rubberBandRunnerDangerBlocks = 32;
    public int rubberBandRunnerSpeedLevel = 5;
    /** Airdrop: hunters farther than this from every runner receive a beacon each interval. */
    public int airdropTriggerBlocks = 200;
    public int airdropIntervalSeconds = 45;
    public int airdropMinBlocks = 40;
    public int airdropMaxBlocks = 70;
    public int airdropDelaySeconds = 3;
    /** Signpost: a runner lands within this many blocks of the next structure on the route. */
    public int signpostRunnerRadius = 64;
    public int signpostHunterMinBlocks = 100;
    public int signpostHunterMaxBlocks = 150;
    /** Route progress (signpost and deadline): blaze rods and ender pearls a runner needs before the stronghold. */
    public int progressBlazeRods = 6;
    public int progressEnderPearls = 12;
    public int loanerGearSharpness = 3;
    /** Safety net: a saved player is put back where they stood this many seconds earlier. */
    public int safetyNetRewindSeconds = 5;
    public int safetyNetResistanceSeconds = 5;
    public int safetyNetResistanceLevel = 5;
    public int underdogHealthPercent = 200;
    public int underdogEffectLevel = 2;
    public int deadlineDurationSeconds = 180;
    public int deadlineBlazeRods = 2;
    public int deadlineEnderPearls = 4;
    public int deadlineDragonDamage = 50;
    public int deadlineRewardLives = 1;
    public int deadlineRewardSpeedSeconds = 30;
    public int deadlineRewardSpeedLevel = 5;
    public int deadlineGlowSeconds = 60;
    public int harvestBlazeRodMin = 2;
    public int harvestBlazeRodMax = 4;
    public int harvestEnderPearls = 2;
    public int harvestBarterPearlChancePercent = 50;
    public int harvestBarterPearlMin = 4;
    public int harvestBarterPearlMax = 8;
    public int harvestOreMultiplier = 3;
    /** Draw weighting: melee cards leave the pool while the nearest hunter and runner are farther apart than this. */
    public int drawMeleeMaxBlocks = 64;
    /** Runners count as behind for this long after one of them died. */
    public int drawRunnerRecentDeathSeconds = 180;
    /** Hunters count as behind when no runner died for this long and every runner is farther than the distance below. */
    public int drawHunterQuietSeconds = 300;
    public int drawHunterFarBlocks = 500;
    /** Weight of a card leaning towards the side that is behind, and towards the side that is ahead, in percent. */
    public int drawBehindWeightPercent = 300;
    public int drawAheadWeightPercent = 25;
    /**
     * Stalemate duel: once the nearest hunter and runner have stayed within {@link #stalemateDuelBlocks} of each other
     * this many seconds without either hurting the other, the two go to a duel; 0 turns it off.
     */
    public int stalemateDuelSeconds = 180;
    public int stalemateDuelBlocks = 200;
    /**
     * Late game: this many minutes into the running round, blazes and endermen killed by runners always drop their rod
     * or pearl, the tracking compasses update every second and wildcards come twice as often; 0 turns it off.
     */
    public int lateGameMinutes = 45;
    /**
     * Shop price per offer id (for example {@code "bread": 3}); offers not listed keep their default price. Set in
     * the config file only: the console does not edit or send it.
     */
    public Map<String, Integer> shopPrices = new LinkedHashMap<>();
    /** Shop category -> on sale (gadget, life, potion, supply, wildcard); missing ones are on. */
    public Map<String, Boolean> shopCategories = new LinkedHashMap<>();

    /** Wildcard id (snake_case) -> enabled. Missing ids count as enabled. */
    public Map<String, Boolean> enabledWildcards = new LinkedHashMap<>();
    public int configRevision = CONFIG_REVISION;

    public static ModConfig load() {
        Path path = getConfigPath();
        if (!Files.exists(path)) {
            ModConfig config = new ModConfig();
            config.fillShopDefaults();
            config.save();
            return config;
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            ModConfig config = json == null ? new ModConfig() : GSON.fromJson(json, ModConfig.class);
            if (config == null) {
                config = new ModConfig();
            }
            if (json == null || !json.has("runnerVictoryType")) {
                config.runnerVictoryType = inferRunnerVictoryType(config).name();
            }
            if (json == null || !json.has("hunterVictoryType")) {
                config.hunterVictoryType = inferHunterVictoryType(config).name();
            }
            if (json != null && !json.has("wildcardPace")) {
                config.wildcardPace = inferWildcardPace(config);
            }
            ModConfig defaults = new ModConfig();
            if (json == null || !json.has("blockDecaySeconds")) {
                config.blockDecaySeconds = defaults.blockDecaySeconds;
            }
            if (json == null || !json.has("pearlFrenzyMaxPearls")) {
                config.pearlFrenzyMaxPearls = defaults.pearlFrenzyMaxPearls;
            }
            if (json == null || !json.has("pearlFrenzyIntervalSeconds")) {
                config.pearlFrenzyIntervalSeconds = defaults.pearlFrenzyIntervalSeconds;
            }
            if (json == null || !json.has("windChargeBrawlIntervalSeconds")) {
                config.windChargeBrawlIntervalSeconds = defaults.windChargeBrawlIntervalSeconds;
            }
            if (json == null || !json.has("windChargeExplosionMultiplierPercent")) {
                config.windChargeExplosionMultiplierPercent = defaults.windChargeExplosionMultiplierPercent;
            }
            if (json != null) {
                migrateLegacyWildcardToggles(json, config);
                migrateDeathDrops(json, config);
                followNewDefaults(json, config);
            }
            // Lists every price and category of the current shop, keeping the values the file already has.
            config.fillShopDefaults();
            config.configRevision = CONFIG_REVISION;
            config.validate();
            config.save();
            return config;
        } catch (IOException | RuntimeException exception) {
            HunterWildcardMod.LOGGER.warn("Failed to load hunterwildcard config, using defaults.", exception);
            ModConfig config = new ModConfig();
            config.save();
            return config;
        }
    }

    /**
     * A file from an older revision keeps every value its owner changed, but a value still at the old default moves to
     * the new default (a saved file otherwise pins the old balance forever).
     */
    public static void followNewDefaults(JsonObject json, ModConfig config) {
        int revision = 1;
        if (json.has("configRevision")) {
            try {
                revision = json.get("configRevision").getAsInt();
            } catch (RuntimeException malformed) {
                HunterWildcardMod.LOGGER.warn("Ignoring malformed configRevision in hunterwildcard config.", malformed);
            }
        }
        if (revision < 2) {
            // Revision 2: wildcard balance pass (radar warning range, block decay, pearl frenzy).
            if (config.hunterRadarWarningDistance == 40) {
                config.hunterRadarWarningDistance = 64;
            }
            if (config.blockDecaySeconds == 10) {
                config.blockDecaySeconds = 5;
            }
            if (config.pearlFrenzyMaxPearls == 4) {
                config.pearlFrenzyMaxPearls = 8;
            }
            if (config.pearlFrenzyIntervalSeconds == 45) {
                config.pearlFrenzyIntervalSeconds = 20;
            }
        }
        if (revision < 3) {
            // Revision 3: melee cards only within fighting range (playtest: at 300 blocks they came during boat chases).
            if (config.drawMeleeMaxBlocks == 300) {
                config.drawMeleeMaxBlocks = 64;
            }
        }
        if (revision < 4) {
            // Revision 4: the shop was rebuilt. Offers and categories that are gone leave the file, and a price still
            // at its old default follows the new one (fillShopDefaults puts it back).
            if (config.shopPrices != null) {
                config.shopPrices.keySet().removeIf(id -> com.xiaoming.hunterwildcard.shop.ShopCatalog.get(id) == null);
                OLD_SHOP_PRICES.forEach((id, old) -> config.shopPrices.remove(id, old));
            }
            if (config.shopCategories != null) {
                config.shopCategories.keySet().retainAll(com.xiaoming.hunterwildcard.shop.ShopCatalog.CATEGORIES);
            }
        }
    }

    /**
     * Files from before the PARTIAL mode stored a keep switch per side ({@code hunterDeathNoDrops}, {@code runnerDeathNoDrops}):
     * on reads as KEEP, off as DROP. A file that already has the new field keeps it.
     */
    public static void migrateDeathDrops(JsonObject json, ModConfig config) {
        config.hunterDeathDrops = legacyDeathDrops(json, "hunterDeathDrops", "hunterDeathNoDrops", config.hunterDeathDrops);
        config.runnerDeathDrops = legacyDeathDrops(json, "runnerDeathDrops", "runnerDeathNoDrops", config.runnerDeathDrops);
    }

    private static String legacyDeathDrops(JsonObject json, String field, String legacyField, String current) {
        if (json.has(field) || !json.has(legacyField)) {
            return current;
        }
        try {
            return (json.get(legacyField).getAsBoolean() ? DeathDropMode.KEEP : DeathDropMode.DROP).name();
        } catch (RuntimeException malformed) {
            HunterWildcardMod.LOGGER.warn("Ignoring malformed {} in hunterwildcard config.", legacyField, malformed);
            return current;
        }
    }

    /** Default prices before revision 4 of the offers the rebuilt shop kept. */
    private static final Map<String, Integer> OLD_SHOP_PRICES = Map.of("golden_apple", 8, "ender_pearl", 6, "chase_swiftness", 10,
            "supply_flare", 20, "rift_tracker", 15);

    /** Older files stored one {@code enableXxx} boolean per wildcard; carry those over for the wildcards that still exist. */
    private static void migrateLegacyWildcardToggles(JsonObject json, ModConfig config) {
        if (config.enabledWildcards == null) {
            config.enabledWildcards = new LinkedHashMap<>();
        }
        for (Map.Entry<String, String> legacy : LEGACY_TOGGLE_FIELDS.entrySet()) {
            if (json.has(legacy.getKey()) && !config.enabledWildcards.containsKey(legacy.getValue())) {
                try {
                    config.enabledWildcards.put(legacy.getValue(), json.get(legacy.getKey()).getAsBoolean());
                } catch (RuntimeException ignored) {
                    // Malformed legacy value: keep the default (enabled).
                }
            }
        }
    }

    private static final Map<String, String> LEGACY_TOGGLE_FIELDS = Map.ofEntries(
            Map.entry("enableSupplyDrop", "supply_drop"),
            Map.entry("enableHunterRadar", "hunter_radar"),
            Map.entry("enableHungerChase", "hunger_chase"),
            Map.entry("enableWeaponOverheat", "weapon_overheat"),
            Map.entry("enableBlockDecay", "block_decay"),
            Map.entry("enablePearlFrenzy", "pearl_frenzy"),
            Map.entry("enableWindChargeBrawl", "wind_charge_brawl"),
            Map.entry("enableBloodRage", "blood_rage"),
            Map.entry("enableTinyPlayers", "tiny_players"),
            Map.entry("enableWhoAreYou", "who_are_you"),
            Map.entry("enableStayAway", "stay_away"),
            Map.entry("enableBackrooms", "backrooms")
    );

    public boolean save() {
        validate();
        Path path = getConfigPath();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(this, writer);
            }
            return true;
        } catch (IOException exception) {
            HunterWildcardMod.LOGGER.warn("Failed to save hunterwildcard config.", exception);
            return false;
        }
    }

    public void validate() {
        if (shopPrices == null) {
            shopPrices = new LinkedHashMap<>();
        }
        shopPrices.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getValue() < 0 || e.getValue() > 999);
        if (shopCategories == null) {
            shopCategories = new LinkedHashMap<>();
        }
        shopCategories.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        runnerDeathKeepItems = sanitizeItemIds(runnerDeathKeepItems);
        hunterDeathKeepItems = sanitizeItemIds(hunterDeathKeepItems);
        runnerDeathDrops = getRunnerDeathDrops().name();
        hunterDeathDrops = getHunterDeathDrops().name();
        preparingSeconds = clampSeconds(preparingSeconds);
        endingSeconds = clampSeconds(endingSeconds);
        compassUpdateSeconds = clampSeconds(compassUpdateSeconds);
        hunterRespawnSeconds = clampSeconds(hunterRespawnSeconds);
        wildcardIntervalSeconds = clampSeconds(wildcardIntervalSeconds);
        wildcardDurationSeconds = clampSeconds(wildcardDurationSeconds);
        wildcardIntervalMode = sanitizeTimingMode(wildcardIntervalMode);
        wildcardDurationMode = sanitizeTimingMode(wildcardDurationMode);
        applyWildcardPace();
        wildcardIntervalMinSeconds = clampSeconds(wildcardIntervalMinSeconds);
        wildcardIntervalMaxSeconds = Math.max(wildcardIntervalMinSeconds, clampSeconds(wildcardIntervalMaxSeconds));
        wildcardDurationMinSeconds = clampSeconds(wildcardDurationMinSeconds);
        wildcardDurationMaxSeconds = Math.max(wildcardDurationMinSeconds, clampSeconds(wildcardDurationMaxSeconds));
        actionBarIntervalSeconds = clampSeconds(actionBarIntervalSeconds);
        hunterRadarWarningDistance = clampPositive(hunterRadarWarningDistance);
        supplyDropIntervalSeconds = clampSeconds(supplyDropIntervalSeconds);
        spaceShiftIntervalSeconds = clampSeconds(spaceShiftIntervalSeconds);
        normalizeWildcardToggles();
        blockDecaySeconds = clampSeconds(blockDecaySeconds);
        pearlFrenzyMaxPearls = clampPositive(pearlFrenzyMaxPearls);
        pearlFrenzyIntervalSeconds = clampSeconds(pearlFrenzyIntervalSeconds);
        windChargeBrawlIntervalSeconds = clampSeconds(windChargeBrawlIntervalSeconds);
        windChargeExplosionMultiplierPercent = clampPositive(windChargeExplosionMultiplierPercent);
        backroomsDurationSeconds = clampSeconds(backroomsDurationSeconds);
        hunterPrepareBoundaryRadius = clampPositive(hunterPrepareBoundaryRadius);
        hunterPrepareBoundaryWarnDistance = Math.max(0, hunterPrepareBoundaryWarnDistance);
        piglinPearlChancePercent = Math.max(0, Math.min(100, piglinPearlChancePercent));
        blazeRodChancePercent = Math.max(0, Math.min(100, blazeRodChancePercent));
        hunterDamageMultiplierPercent = Math.max(1, Math.min(1000, hunterDamageMultiplierPercent));
        hunterSpeedPercent = Math.max(10, Math.min(500, hunterSpeedPercent));
        runnerSpeedPercent = Math.max(10, Math.min(500, runnerSpeedPercent));
        hunterHitCreditSeconds = Math.max(0, Math.min(120, hunterHitCreditSeconds));
        environmentDeathsPerKill = clampPositive(environmentDeathsPerKill);
        runnerRespawnDistance = Math.max(16, Math.min(2000, runnerRespawnDistance));
        hunterRespawnDistance = Math.max(16, Math.min(2000, hunterRespawnDistance));
        hunterRespawnRunnerClearance = Math.max(0, Math.min(5000, hunterRespawnRunnerClearance));
        hunterRespawnPenaltySeconds = Math.max(0, Math.min(60, hunterRespawnPenaltySeconds));
        surviveBorderRadius = Math.max(16, Math.min(30_000, surviveBorderRadius));
        runnerVictoryType = getRunnerVictoryType().name();
        syncLegacyRunnerWinFields();
        runnerWinMode = sanitizeRunnerWinMode(runnerWinMode);
        surviveTimeSeconds = clampSeconds(surviveTimeSeconds);
        targetDimension = sanitizeIdentifier(targetDimension, "minecraft:overworld");
        targetRadius = clampPositive(targetRadius);
        reachMode = "HERE".equals(reachMode) ? "HERE" : "RANDOM";
        reachDistance = Math.max(200, Math.min(5000, reachDistance));
        targetItemId = sanitizeIdentifier(targetItemId, "minecraft:diamond");
        targetItemCount = clampPositive(targetItemCount);
        hunterRespawnMode = getHunterRespawnMode().name();
        hunterLives = Math.max(0, hunterLives);
        runnerRespawnMode = getRunnerRespawnMode().name();
        runnerLives = Math.max(0, runnerLives);
        runnerRespawnSeconds = clampSeconds(runnerRespawnSeconds);
        runnerTeamLossMode = getRunnerTeamLossMode().name();
        hunterVictoryType = getHunterVictoryType().name();
        syncLegacyHunterWinFields();
        if (getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT) {
            runnerRespawnMode = RespawnMode.INFINITE.name();
        }
        hunterRunnerKillTarget = clampPositive(hunterRunnerKillTarget);
        CardTuning.clamp(this);
    }

    public void copyFrom(ModConfig other) {
        preparingSeconds = other.preparingSeconds;
        endingSeconds = other.endingSeconds;
        compassUpdateSeconds = other.compassUpdateSeconds;
        hunterRespawnSeconds = other.hunterRespawnSeconds;
        wildcardIntervalSeconds = other.wildcardIntervalSeconds;
        wildcardDurationSeconds = other.wildcardDurationSeconds;
        wildcardIntervalMode = other.wildcardIntervalMode;
        wildcardIntervalMinSeconds = other.wildcardIntervalMinSeconds;
        wildcardIntervalMaxSeconds = other.wildcardIntervalMaxSeconds;
        wildcardDurationMode = other.wildcardDurationMode;
        wildcardDurationMinSeconds = other.wildcardDurationMinSeconds;
        wildcardDurationMaxSeconds = other.wildcardDurationMaxSeconds;
        actionBarIntervalSeconds = other.actionBarIntervalSeconds;
        hunterRadarWarningDistance = other.hunterRadarWarningDistance;
        supplyDropIntervalSeconds = other.supplyDropIntervalSeconds;
        spaceShiftIntervalSeconds = other.spaceShiftIntervalSeconds;
        blockDecaySeconds = other.blockDecaySeconds;
        pearlFrenzyMaxPearls = other.pearlFrenzyMaxPearls;
        pearlFrenzyIntervalSeconds = other.pearlFrenzyIntervalSeconds;
        windChargeBrawlIntervalSeconds = other.windChargeBrawlIntervalSeconds;
        windChargeExplosionMultiplierPercent = other.windChargeExplosionMultiplierPercent;
        backroomsDurationSeconds = other.backroomsDurationSeconds;
        hunterPrepareBoundaryEnabled = other.hunterPrepareBoundaryEnabled;
        hunterPrepareBoundaryRadius = other.hunterPrepareBoundaryRadius;
        hunterPrepareBoundaryWarnDistance = other.hunterPrepareBoundaryWarnDistance;
        runnerDeathDrops = other.runnerDeathDrops;
        hunterDeathDrops = other.hunterDeathDrops;
        piglinPearlBoostEnabled = other.piglinPearlBoostEnabled;
        piglinPearlChancePercent = other.piglinPearlChancePercent;
        blazeRodChanceEnabled = other.blazeRodChanceEnabled;
        blazeRodChancePercent = other.blazeRodChancePercent;
        hunterDamageMultiplierPercent = other.hunterDamageMultiplierPercent;
        hunterSpeedPercent = other.hunterSpeedPercent;
        runnerSpeedPercent = other.runnerSpeedPercent;
        hunterHitCreditSeconds = other.hunterHitCreditSeconds;
        environmentDeathsPerKill = other.environmentDeathsPerKill;
        environmentKillsEnabled = other.environmentKillsEnabled;
        randomRespawnEnabled = other.randomRespawnEnabled;
        runnerRespawnDistance = other.runnerRespawnDistance;
        hunterRespawnDistance = other.hunterRespawnDistance;
        hunterRespawnRunnerClearance = other.hunterRespawnRunnerClearance;
        hunterRespawnPenaltySeconds = other.hunterRespawnPenaltySeconds;
        locatorBarTeamOnly = other.locatorBarTeamOnly;
        surviveBorderEnabled = other.surviveBorderEnabled;
        surviveBorderRadius = other.surviveBorderRadius;
        runnerVictoryType = other.runnerVictoryType;
        runnerWinMode = other.runnerWinMode;
        enableDragonWin = other.enableDragonWin;
        enableSurviveTimeWin = other.enableSurviveTimeWin;
        surviveTimeSeconds = other.surviveTimeSeconds;
        enableReachLocationWin = other.enableReachLocationWin;
        targetDimension = other.targetDimension;
        targetX = other.targetX;
        targetY = other.targetY;
        targetZ = other.targetZ;
        targetRadius = other.targetRadius;
        enableCollectItemWin = other.enableCollectItemWin;
        targetItemId = other.targetItemId;
        targetItemCount = other.targetItemCount;
        hunterRespawnMode = other.hunterRespawnMode;
        hunterLives = other.hunterLives;
        runnerRespawnMode = other.runnerRespawnMode;
        runnerLives = other.runnerLives;
        runnerRespawnSeconds = other.runnerRespawnSeconds;
        runnerTeamLossMode = other.runnerTeamLossMode;
        hunterVictoryType = other.hunterVictoryType;
        hunterWinByRunnerKillsEnabled = other.hunterWinByRunnerKillsEnabled;
        hunterRunnerKillTarget = other.hunterRunnerKillTarget;
        enabledWildcards = new LinkedHashMap<>(other.enabledWildcards);
        wildcardPace = other.wildcardPace;
        reachMode = other.reachMode;
        reachDistance = other.reachDistance;
        shopEnabled = other.shopEnabled;
        adaptiveWildcardDraw = other.adaptiveWildcardDraw;
        CardTuning.copy(other, this);
        validate();
    }

    /**
     * Writes every shop price and category into the maps (keeping values already there), so the config file lists
     * what a server owner can change.
     */
    private void fillShopDefaults() {
        if (shopPrices == null) {
            shopPrices = new LinkedHashMap<>();
        }
        if (shopCategories == null) {
            shopCategories = new LinkedHashMap<>();
        }
        for (com.xiaoming.hunterwildcard.shop.ShopCatalog.Offer offer : com.xiaoming.hunterwildcard.shop.ShopCatalog.OFFERS) {
            shopPrices.putIfAbsent(offer.id(), offer.cost());
        }
        for (String category : com.xiaoming.hunterwildcard.shop.ShopCatalog.CATEGORIES) {
            shopCategories.putIfAbsent(category, true);
        }
    }

    /**
     * The settings only the config file sets (reloading it applies them): the shop's prices and categories and the
     * items a partial death keeps.
     */
    public void copyFileOnlyFrom(ModConfig other) {
        shopPrices = new LinkedHashMap<>(other.shopPrices == null ? Map.of() : other.shopPrices);
        shopCategories = new LinkedHashMap<>(other.shopCategories == null ? Map.of() : other.shopCategories);
        runnerDeathKeepItems = sanitizeItemIds(other.runnerDeathKeepItems);
        hunterDeathKeepItems = sanitizeItemIds(other.hunterDeathKeepItems);
    }

    /** Copies only the settings that are safe to change while a round is running. */
    public void copyLiveFrom(ModConfig other) {
        wildcardPace = other.wildcardPace;
        shopEnabled = other.shopEnabled;
        hunterRespawnSeconds = other.hunterRespawnSeconds;
        runnerRespawnSeconds = other.runnerRespawnSeconds;
        wildcardIntervalSeconds = other.wildcardIntervalSeconds;
        wildcardDurationSeconds = other.wildcardDurationSeconds;
        wildcardIntervalMode = other.wildcardIntervalMode;
        wildcardIntervalMinSeconds = other.wildcardIntervalMinSeconds;
        wildcardIntervalMaxSeconds = other.wildcardIntervalMaxSeconds;
        wildcardDurationMode = other.wildcardDurationMode;
        wildcardDurationMinSeconds = other.wildcardDurationMinSeconds;
        wildcardDurationMaxSeconds = other.wildcardDurationMaxSeconds;
        hunterRadarWarningDistance = other.hunterRadarWarningDistance;
        supplyDropIntervalSeconds = other.supplyDropIntervalSeconds;
        spaceShiftIntervalSeconds = other.spaceShiftIntervalSeconds;
        blockDecaySeconds = other.blockDecaySeconds;
        pearlFrenzyMaxPearls = other.pearlFrenzyMaxPearls;
        pearlFrenzyIntervalSeconds = other.pearlFrenzyIntervalSeconds;
        windChargeBrawlIntervalSeconds = other.windChargeBrawlIntervalSeconds;
        windChargeExplosionMultiplierPercent = other.windChargeExplosionMultiplierPercent;
        backroomsDurationSeconds = other.backroomsDurationSeconds;
        runnerDeathDrops = other.runnerDeathDrops;
        hunterDeathDrops = other.hunterDeathDrops;
        piglinPearlBoostEnabled = other.piglinPearlBoostEnabled;
        piglinPearlChancePercent = other.piglinPearlChancePercent;
        blazeRodChanceEnabled = other.blazeRodChanceEnabled;
        blazeRodChancePercent = other.blazeRodChancePercent;
        hunterDamageMultiplierPercent = other.hunterDamageMultiplierPercent;
        hunterSpeedPercent = other.hunterSpeedPercent;
        runnerSpeedPercent = other.runnerSpeedPercent;
        hunterHitCreditSeconds = other.hunterHitCreditSeconds;
        environmentDeathsPerKill = other.environmentDeathsPerKill;
        environmentKillsEnabled = other.environmentKillsEnabled;
        randomRespawnEnabled = other.randomRespawnEnabled;
        runnerRespawnDistance = other.runnerRespawnDistance;
        hunterRespawnDistance = other.hunterRespawnDistance;
        hunterRespawnRunnerClearance = other.hunterRespawnRunnerClearance;
        hunterRespawnPenaltySeconds = other.hunterRespawnPenaltySeconds;
        locatorBarTeamOnly = other.locatorBarTeamOnly;
        surviveTimeSeconds = other.surviveTimeSeconds;
        targetDimension = other.targetDimension;
        targetX = other.targetX;
        targetY = other.targetY;
        targetZ = other.targetZ;
        targetRadius = other.targetRadius;
        targetItemId = other.targetItemId;
        targetItemCount = other.targetItemCount;
        runnerTeamLossMode = other.runnerTeamLossMode;
        hunterRunnerKillTarget = other.hunterRunnerKillTarget;
        enabledWildcards = new LinkedHashMap<>(other.enabledWildcards);
        adaptiveWildcardDraw = other.adaptiveWildcardDraw;
        CardTuning.copy(other, this);
        validate();
    }

    public int getPreparingTicks() {
        return secondsToTicks(preparingSeconds);
    }

    public int getEndingTicks() {
        return secondsToTicks(endingSeconds);
    }

    public int getCompassUpdateTicks() {
        return secondsToTicks(compassUpdateSeconds);
    }

    public int getHunterRespawnTicks() {
        return secondsToTicks(hunterRespawnSeconds);
    }

    public int getWildcardIntervalTicks() {
        return secondsToTicks(wildcardIntervalSeconds);
    }

    public int getWildcardDurationTicks() {
        return secondsToTicks(wildcardDurationSeconds);
    }

    public boolean isWildcardIntervalRandom() {
        return "RANDOM".equals(wildcardIntervalMode);
    }

    public boolean isWildcardDurationRandom() {
        return "RANDOM".equals(wildcardDurationMode);
    }

    /** Next gap before a wildcard is drawn: the fixed value, or a fresh roll inside [min, max]. */
    public int rollWildcardIntervalTicks(java.util.Random random) {
        if (!isWildcardIntervalRandom()) {
            return getWildcardIntervalTicks();
        }
        return secondsToTicks(rollBetween(random, wildcardIntervalMinSeconds, wildcardIntervalMaxSeconds));
    }

    /** How long the next wildcard lasts: the fixed value, or a fresh roll inside [min, max]. */
    public int rollWildcardDurationTicks(java.util.Random random) {
        if (!isWildcardDurationRandom()) {
            return getWildcardDurationTicks();
        }
        return secondsToTicks(rollBetween(random, wildcardDurationMinSeconds, wildcardDurationMaxSeconds));
    }

    /** Upper bound of the interval, used to cap a pending countdown when the config shrinks mid-round. */
    public int getMaxWildcardIntervalTicks() {
        return secondsToTicks(isWildcardIntervalRandom() ? wildcardIntervalMaxSeconds : wildcardIntervalSeconds);
    }

    private static int rollBetween(java.util.Random random, int min, int max) {
        int low = Math.max(1, Math.min(min, max));
        int high = Math.max(low, Math.max(min, max));
        return low + random.nextInt(high - low + 1);
    }

    /** Interval and duration seconds of each named pace; OFF keeps the timings and only stops the draws. */
    public static final Map<String, int[]> WILDCARD_PACES = Map.of(
            "RELAXED", new int[]{240, 90},
            "STANDARD", new int[]{180, 120},
            "INTENSE", new int[]{90, 90});

    public boolean wildcardsOff() {
        return "OFF".equals(wildcardPace);
    }

    private void applyWildcardPace() {
        if (!"OFF".equals(wildcardPace) && !"CUSTOM".equals(wildcardPace) && !WILDCARD_PACES.containsKey(wildcardPace)) {
            wildcardPace = "STANDARD";
        }
        int[] timing = WILDCARD_PACES.get(wildcardPace);
        if (timing != null) {
            wildcardIntervalMode = "FIXED";
            wildcardDurationMode = "FIXED";
            wildcardIntervalSeconds = timing[0];
            wildcardDurationSeconds = timing[1];
        }
    }

    private static String inferWildcardPace(ModConfig config) {
        if ("FIXED".equals(config.wildcardIntervalMode) && "FIXED".equals(config.wildcardDurationMode)) {
            for (Map.Entry<String, int[]> pace : WILDCARD_PACES.entrySet()) {
                if (pace.getValue()[0] == config.wildcardIntervalSeconds && pace.getValue()[1] == config.wildcardDurationSeconds) {
                    return pace.getKey();
                }
            }
        }
        return "CUSTOM";
    }

    private static String sanitizeTimingMode(String value) {
        return value != null && "RANDOM".equalsIgnoreCase(value.trim()) ? "RANDOM" : "FIXED";
    }

    public int getActionBarIntervalTicks() {
        return secondsToTicks(actionBarIntervalSeconds);
    }

    public int getSpaceShiftIntervalTicks() {
        return secondsToTicks(spaceShiftIntervalSeconds);
    }

    public int getSupplyDropIntervalTicks() {
        return secondsToTicks(supplyDropIntervalSeconds);
    }

    public int getBlockDecayTicks() {
        return secondsToTicks(blockDecaySeconds);
    }

    public int getPearlFrenzyIntervalTicks() {
        return secondsToTicks(pearlFrenzyIntervalSeconds);
    }

    public int getWindChargeBrawlIntervalTicks() {
        return secondsToTicks(windChargeBrawlIntervalSeconds);
    }

    public int getHunterHitCreditTicks() {
        return Math.max(0, hunterHitCreditSeconds) * 20;
    }

    public float getHunterDamageMultiplier() {
        return Math.max(1, hunterDamageMultiplierPercent) / 100.0F;
    }

    public float getPiglinPearlChance() {
        return piglinPearlBoostEnabled ? Math.max(0, Math.min(100, piglinPearlChancePercent)) / 100.0F : -1.0F;
    }

    public int getBackroomsDurationTicks() {
        return secondsToTicks(backroomsDurationSeconds);
    }

    public float getWindChargeExplosionMultiplier() {
        return Math.max(1, windChargeExplosionMultiplierPercent) / 100.0F;
    }

    public int getSurviveTimeTicks() {
        return secondsToTicks(surviveTimeSeconds);
    }

    public int getRunnerRespawnTicks() {
        return secondsToTicks(runnerRespawnSeconds);
    }

    public RunnerVictoryType getRunnerVictoryType() {
        return RunnerVictoryType.fromConfig(runnerVictoryType, RunnerVictoryType.DRAGON);
    }

    public DeathDropMode getHunterDeathDrops() {
        return DeathDropMode.fromConfig(hunterDeathDrops);
    }

    public DeathDropMode getRunnerDeathDrops() {
        return DeathDropMode.fromConfig(runnerDeathDrops);
    }

    public RespawnMode getHunterRespawnMode() {
        return RespawnMode.fromConfig(hunterRespawnMode, RespawnMode.INFINITE);
    }

    public RespawnMode getRunnerRespawnMode() {
        return RespawnMode.fromConfig(runnerRespawnMode, RespawnMode.LIMITED_LIVES);
    }

    public RunnerTeamLossMode getRunnerTeamLossMode() {
        return RunnerTeamLossMode.fromConfig(runnerTeamLossMode, RunnerTeamLossMode.ALL_RUNNERS_OUT);
    }

    public HunterVictoryType getHunterVictoryType() {
        return HunterVictoryType.fromConfig(hunterVictoryType, HunterVictoryType.RUNNERS_OUT);
    }

    public boolean isWildcardEnabled(String ruleName) {
        String id = normalizeWildcardId(ruleName);
        if (id == null || !WildcardIds.ALL.contains(id)) {
            return false;
        }
        return enabledWildcards.getOrDefault(id, Boolean.TRUE);
    }

    public void setWildcardEnabled(String ruleName, boolean enabled) {
        String id = normalizeWildcardId(ruleName);
        if (id != null) {
            enabledWildcards.put(id, enabled);
        }
    }

    /** Every registered wildcard gets an explicit entry so the JSON file lists them all; unknown ids are dropped. */
    private void normalizeWildcardToggles() {
        Map<String, Boolean> normalized = new LinkedHashMap<>();
        Map<String, Boolean> current = enabledWildcards == null ? Map.of() : enabledWildcards;
        for (String id : WildcardIds.ALL) {
            Boolean value = current.get(id);
            normalized.put(id, value == null || value);
        }
        enabledWildcards = normalized;
    }

    private static String normalizeWildcardId(String ruleName) {
        if (ruleName == null || ruleName.isBlank()) {
            return null;
        }
        boolean hasUpper = false;
        for (int i = 0; i < ruleName.length(); i++) {
            if (Character.isUpperCase(ruleName.charAt(i))) {
                hasUpper = true;
                break;
            }
        }
        return hasUpper ? HunterWildcardText.wildcardId(ruleName) : ruleName;
    }

    public static Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static int clampSeconds(int value) {
        return Math.max(1, value);
    }

    private static int clampPositive(int value) {
        return Math.max(1, value);
    }

    private static String sanitizeRunnerWinMode(String value) {
        if (value == null || value.isBlank()) {
            return "ANY_ENABLED";
        }

        return "ANY_ENABLED".equalsIgnoreCase(value.trim()) ? "ANY_ENABLED" : "ANY_ENABLED";
    }

    private static RunnerVictoryType inferRunnerVictoryType(ModConfig config) {
        if (config.enableDragonWin) {
            return RunnerVictoryType.DRAGON;
        }
        if (config.enableSurviveTimeWin) {
            return RunnerVictoryType.SURVIVE_TIME;
        }
        if (config.enableReachLocationWin) {
            return RunnerVictoryType.REACH_LOCATION;
        }
        if (config.enableCollectItemWin) {
            return RunnerVictoryType.COLLECT_ITEM;
        }
        return RunnerVictoryType.DRAGON;
    }

    private static HunterVictoryType inferHunterVictoryType(ModConfig config) {
        return config.hunterWinByRunnerKillsEnabled ? HunterVictoryType.RUNNER_KILL_COUNT : HunterVictoryType.RUNNERS_OUT;
    }

    private void syncLegacyRunnerWinFields() {
        RunnerVictoryType victoryType = getRunnerVictoryType();
        enableDragonWin = victoryType == RunnerVictoryType.DRAGON;
        enableSurviveTimeWin = victoryType == RunnerVictoryType.SURVIVE_TIME;
        enableReachLocationWin = victoryType == RunnerVictoryType.REACH_LOCATION;
        enableCollectItemWin = victoryType == RunnerVictoryType.COLLECT_ITEM;
    }

    private void syncLegacyHunterWinFields() {
        hunterWinByRunnerKillsEnabled = getHunterVictoryType() == HunterVictoryType.RUNNER_KILL_COUNT;
    }

    /** Item ids as written, without blanks, malformed ids and repeats. */
    private static List<String> sanitizeItemIds(List<String> ids) {
        List<String> clean = new ArrayList<>();
        if (ids == null) {
            return clean;
        }
        for (String id : ids) {
            if (id != null && !id.isBlank() && Identifier.tryParse(id.trim()) != null && !clean.contains(id.trim())) {
                clean.add(id.trim());
            }
        }
        return clean;
    }

    private static String sanitizeIdentifier(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }

        String trimmed = value.trim();
        return Identifier.tryParse(trimmed) == null ? fallback : trimmed;
    }

    /** Seconds to ticks for the newer cards' settings, which allow zero. */
    public static int ticksOf(int seconds) {
        return Math.max(0, seconds) * 20;
    }

    private static int secondsToTicks(int seconds) {
        long ticks = Math.max(1L, seconds) * 20L;
        return ticks > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) ticks;
    }
}
