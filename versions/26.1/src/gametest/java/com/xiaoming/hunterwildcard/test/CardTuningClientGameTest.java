package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.duel.DuelKit;
import com.xiaoming.hunterwildcard.duel.DuelRule;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.DrawWeighting;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.BloodRageRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ChainMiningRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HungerChaseRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HunterRadarRule;
import com.xiaoming.hunterwildcard.wildcard.rules.PortalRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ShadowStepRule;
import com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule;
import com.xiaoming.hunterwildcard.wildcard.rules.StillGlowRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyLoot;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyParachute;
import com.xiaoming.hunterwildcard.wildcard.rules.WeaponOverheatRule;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The balance pass on existing cards: weapon overheat, drop bomb, the melee list, supply drop (parachute and loot),
 * hunter radar, portals, duel, pearl frenzy, hunger chase, chain mining and block decay, and the config migration that
 * moves saved files still holding the old defaults. The second pass: Last Stand from four hearts, Stay Away! with five
 * strikes and plain damage on mobs, Shadow Step blinking 6 to 16 blocks, and Still Glow banking Speed V for the hunters.
 * Runs with the new-card tests ({@code HW_CARDS_TEST_ONLY=1}).
 */
public final class CardTuningClientGameTest implements FabricClientGameTest {
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;
    private static final Set<Item> DIAMOND_GEAR = Set.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE,
            Items.DIAMOND_SPEAR, Items.MACE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS,
            Items.DIAMOND_BOOTS);

    @Override
    public void runTest(ClientGameTestContext c) {
        for (String only : List.of("HW_WATER_INPUT_TEST_ONLY", "HW_NETWORK_TEST_ONLY", "HW_INVENTORY_TEST_ONLY",
                "HW_SPECTATE_TEST_ONLY", "HW_UI_TEST_ONLY", "HW_VISUAL_TEST_ONLY", "HW_CONSOLE_TEST_ONLY", "HW_DUEL_TEST_ONLY",
                "HW_RULES_TEST_ONLY", "HW_SHOP_TEST_ONLY", "HW_DEBUG_TEST_ONLY", "HW_INTRO_TEST_ONLY", "HW_TRACK_TEST_ONLY")) {
            if ("1".equals(System.getenv(only))) {
                return;
            }
        }
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runOnServer(server -> {
                clientId = server.getPlayerList().getPlayers().getFirst().getUUID();
                defaults();
                migration();
                meleeList();
                portalPairs();
                overheat(server);
                hungerChase(server);
                radar(server);
                chainMining(server);
                supplyLoot(server);
                secondPassValues();
                bloodRage(server);
                stayAwayStrikes(server);
                shadowStep(server);
                stillGlow(server);
            });
            stayAwayOnMobs(c, world);
            parachute(c, world);
            duel(c, world);
        }
    }

    // ---------------------------------------------------------------- values

    private static void defaults() {
        ModConfig config = new ModConfig();
        check(config.hunterRadarWarningDistance == 64, "Hunter radar warns from 64 blocks: " + config.hunterRadarWarningDistance);
        check(config.blockDecaySeconds == 5 && config.getBlockDecayTicks() == 100, "Placed blocks decay after 5 s: " + config.blockDecaySeconds);
        check(config.pearlFrenzyMaxPearls == 8 && config.pearlFrenzyIntervalSeconds == 20,
                "Pearl frenzy hands a pearl every 20 s up to 8: " + config.pearlFrenzyIntervalSeconds + " / " + config.pearlFrenzyMaxPearls);
        check(DropBombRule.EXPLOSION_POWER == 3.0F, "Drop bombs blast like a creeper: " + DropBombRule.EXPLOSION_POWER);
        check(PortalRule.RESPAWN_INTERVAL_TICKS == 30 * 20, "Portals respawn every 30 s: " + PortalRule.RESPAWN_INTERVAL_TICKS);
        check(WildcardCatalog.get(WildcardIds.PORTAL).lean() == WildcardCatalog.Lean.HUNTER, "Portals lean to the hunters");
        check(CompassTracker.RADAR_UPDATE_TICKS == 20 && CompassTracker.interval(config, new HunterRadarRule()) == 20,
                "Compasses update every second while the radar runs");
        check(CompassTracker.interval(config, null) == config.getCompassUpdateTicks() && config.getCompassUpdateTicks() > 20,
                "Compasses keep their normal interval otherwise: " + config.getCompassUpdateTicks());
        check(DuelKit.ARROWS == 16 && DuelKit.STEAK == 8 && DuelRule.RUNNER_WIN_LIVES == 1, "Duel kit and reward");
    }

    private static void migration() {
        ModConfig old = new ModConfig();
        old.hunterRadarWarningDistance = 40;
        old.blockDecaySeconds = 10;
        old.pearlFrenzyMaxPearls = 4;
        old.pearlFrenzyIntervalSeconds = 45;
        ModConfig.followNewDefaults(new JsonObject(), old);
        check(old.hunterRadarWarningDistance == 64 && old.blockDecaySeconds == 5 && old.pearlFrenzyMaxPearls == 8
                && old.pearlFrenzyIntervalSeconds == 20, "A file without a revision still at the old defaults takes the new ones");

        ModConfig custom = new ModConfig();
        custom.hunterRadarWarningDistance = 50;
        custom.blockDecaySeconds = 12;
        custom.pearlFrenzyMaxPearls = 6;
        ModConfig.followNewDefaults(new JsonObject(), custom);
        check(custom.hunterRadarWarningDistance == 50 && custom.blockDecaySeconds == 12 && custom.pearlFrenzyMaxPearls == 6,
                "Values the owner changed are kept");

        ModConfig current = new ModConfig();
        current.hunterRadarWarningDistance = 40;
        JsonObject revised = new JsonObject();
        revised.addProperty("configRevision", ModConfig.CONFIG_REVISION);
        ModConfig.followNewDefaults(revised, current);
        check(current.hunterRadarWarningDistance == 40, "A file already at the current revision is left as it is");
    }

    private static void meleeList() {
        check(WildcardCatalog.MELEE.size() == 7, "Seven melee cards: " + WildcardCatalog.MELEE);
        check(WildcardCatalog.isMelee(WildcardIds.DROP_BOMB) && WildcardCatalog.isMelee(WildcardIds.WHO_ARE_YOU),
                "Drop Bomb and Who Are You? count as melee");
        ModConfig config = new ModConfig();
        var far = new DrawWeighting.Situation(config.drawMeleeMaxBlocks + 100, false, false);
        List<String> pool = List.of(WildcardIds.DROP_BOMB, WildcardIds.WHO_ARE_YOU, WildcardIds.HARVEST);
        check(DrawWeighting.withoutMelee(pool, id -> id, far, config).equals(List.of(WildcardIds.HARVEST)),
                "Both leave the pool when the sides are far apart");
    }

    private static void portalPairs() {
        Random random = new Random(3);
        List<List<String>> pairs = PortalRule.pairAcross(List.of("h1", "h2"), List.of("r1", "r2", "r3"), random);
        check(pairs.size() == 2 && pairs.stream().mapToInt(List::size).sum() == 5, "Five players make two groups: " + pairs);
        for (List<String> group : pairs) {
            check(group.stream().anyMatch(p -> p.startsWith("h")) && group.stream().anyMatch(p -> p.startsWith("r")),
                    "Every group mixes a hunter and a runner: " + pairs);
        }
        List<List<String>> uneven = PortalRule.pairAcross(List.of("h1", "h2", "h3"), List.of("r1"), random);
        check(uneven.size() == 2 && uneven.stream().filter(g -> g.contains("r1")).allMatch(g -> g.size() == 2),
                "The runner is paired with a hunter, the other hunters with each other: " + uneven);
        check(PortalRule.pairAcross(List.of("h1"), List.of(), random).isEmpty(), "A single player gets no portal");
    }

    // ---------------------------------------------------------------- driven rules

    private static void overheat(MinecraftServer server) {
        ServerPlayer attacker = TestBots.add(server, "OhHunter", PlayerRole.HUNTER, home(server));
        ServerPlayer target = TestBots.add(server, "OhRunner", PlayerRole.RUNNER, home(server).add(2, 0, 0));
        GameContext context = context(server, new ModConfig(), teams(attacker, target));
        WeaponOverheatRule rule = new WeaponOverheatRule();
        try {
            rule.onStart(context);
            Entity pig = mob(attacker.level(), "pig");
            for (int i = 0; i < 4; i++) {
                rule.onPlayerAttack(context, attacker, pig);
            }
            check(amplifier(attacker, MobEffects.WEAKNESS) < 0, "Hitting mobs builds no heat");
            rule.onPlayerAttack(context, attacker, target);
            rule.onPlayerAttack(context, attacker, target);
            check(amplifier(attacker, MobEffects.WEAKNESS) >= 0, "Two hits on a player in a row bring weakness");
            rule.onStop(context);
        } finally {
            drop(server, attacker, target);
        }
    }

    private static void hungerChase(MinecraftServer server) {
        ServerPlayer bot = TestBots.add(server, "HcRunner", PlayerRole.RUNNER, home(server));
        GameContext context = context(server, new ModConfig(), teams(bot));
        HungerChaseRule rule = new HungerChaseRule();
        try {
            rule.onStart(context);
            rule.onPlayerAteFood(context, bot, new ItemStack(Items.BREAD));
            MobEffectInstance speed = bot.getEffect(MobEffects.SPEED);
            check(speed != null && speed.getAmplifier() == 9 && speed.getDuration() > 280 && speed.getDuration() <= 300,
                    "Eating gives Speed X for 15 s: " + speed);
            rule.onStop(context);
        } finally {
            drop(server, bot);
        }
    }

    private static void radar(MinecraftServer server) {
        ServerPlayer runner = TestBots.add(server, "RdRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "RdHunter", PlayerRole.HUNTER, home(server).add(50, 0, 0));
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams(runner, hunter));
        HunterRadarRule rule = new HunterRadarRule();
        try {
            rule.onStart(context);
            rule.onTick(context, 20);
            check(amplifier(runner, MobEffects.SPEED) == HunterRadarRule.WARNING_SPEED_AMPLIFIER && HunterRadarRule.WARNING_SPEED_AMPLIFIER == 1,
                    "A hunter 50 blocks away warns the runner, who gets Speed II: " + amplifier(runner, MobEffects.SPEED));
            runner.removeEffect(MobEffects.SPEED);
            hunter.setPos(runner.getX() + 100, runner.getY(), runner.getZ());
            rule.onTick(context, 20);
            check(amplifier(runner, MobEffects.SPEED) < 0, "A hunter 100 blocks away does not");

            CompassTracker tracker = new CompassTracker();
            tracker.giveCompass(hunter);
            BlockPos left = runner.blockPosition();
            tracker.tick(context, rule);
            ServerLevel nether = server.getLevel(Level.NETHER);
            runner.teleportTo(nether, 8.5, 70.0, 8.5, Set.of(), 0.0F, 0.0F, false);
            for (int i = 0; i <= CompassTracker.RADAR_UPDATE_TICKS; i++) {
                tracker.tick(context, rule);
            }
            check(left.equals(tracker.exitOf(runner.getUUID(), Level.OVERWORLD)),
                    "The runner's way out of the overworld is noted: " + tracker.exitOf(runner.getUUID(), Level.OVERWORLD));
            GlobalPos target = compassTarget(tracker, hunter);
            check(target != null && target.dimension() == Level.OVERWORLD && target.pos().equals(left),
                    "With the radar the compass points to where the runner left: " + target);
            for (int i = 0; i <= config.getCompassUpdateTicks(); i++) {
                tracker.tick(context, null);
            }
            target = compassTarget(tracker, hunter);
            check(target != null && target.dimension() == Level.NETHER, "Without the radar it points into the other dimension: " + target);
            rule.onStop(context);
        } finally {
            drop(server, runner, hunter);
        }
    }

    private static GlobalPos compassTarget(CompassTracker tracker, ServerPlayer hunter) {
        var inventory = hunter.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (tracker.isHunterCompass(stack)) {
                LodestoneTracker lodestone = stack.get(DataComponents.LODESTONE_TRACKER);
                return lodestone == null ? null : lodestone.target().orElse(null);
            }
        }
        return null;
    }

    private static void chainMining(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = player.level();
        BlockPos base = BlockPos.containing(home(server)).offset(12, 6, 0);
        fill(level, base.offset(-2, -2, -4), base.offset(9, 16, 4), Blocks.AIR);
        GameContext context = context(server, new ModConfig(), runnerTeam(player));
        ChainMiningRule rule = new ChainMiningRule();
        try {
            List<BlockPos> vein = List.of(base, base.offset(1, 0, 0), base.offset(1, 1, 0), base.offset(2, 1, 0),
                    base.offset(3, 2, 1), base.offset(1, 0, 1));
            for (BlockPos pos : vein) {
                level.setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
            }
            // Deepslate iron is the same ore; the diagonal block above counts as connected.
            level.setBlockAndUpdate(base.offset(1, 0, 1), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
            BlockPos apart = base.offset(6, 0, 0);
            BlockPos coal = base.offset(0, 1, 0);
            level.setBlockAndUpdate(apart, Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(coal, Blocks.COAL_ORE.defaultBlockState());
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            rule.onStart(context);
            mine(rule, context, player, level, base);
            for (BlockPos pos : vein) {
                check(level.getBlockState(pos).isAir(), "The whole vein is mined: " + pos);
            }
            check(level.getBlockState(apart).is(Blocks.IRON_ORE), "Ore that does not touch the vein stays");
            check(level.getBlockState(coal).is(Blocks.COAL_ORE), "Another kind of ore stays");
            AABB around = new AABB(base).inflate(8);
            check(dropped(level, around, Items.IRON_INGOT) == vein.size() && dropped(level, around, Items.RAW_IRON) == 0,
                    "Iron ore drops ingots: " + dropped(level, around, Items.IRON_INGOT) + " ingots, "
                            + dropped(level, around, Items.RAW_IRON) + " raw");

            BlockPos cube = base.offset(0, 8, -2);
            fill(level, cube, cube.offset(4, 4, 4), Blocks.COAL_ORE);
            mine(rule, context, player, level, cube);
            int left = count(level, cube, cube.offset(4, 4, 4), Blocks.COAL_ORE);
            check(left == 125 - ChainMiningRule.VEIN_LIMIT, "One break takes at most 64 blocks of a vein: " + (125 - left));
            rule.onStop(context);
        } finally {
            fill(level, base.offset(-2, -2, -4), base.offset(9, 16, 4), Blocks.AIR);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(20)).forEach(Entity::discard);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /** Breaks {@code pos} the vanilla way, then lets the rule take the rest (the round's break hook does this). */
    private static void mine(ChainMiningRule rule, GameContext context, ServerPlayer player, ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        check(player.gameMode.destroyBlock(pos), "The first block breaks: " + pos);
        rule.onBlockBroken(context, player, level, pos, state);
    }

    private static void supplyLoot(MinecraftServer server) {
        Random random = new Random(11);
        int withGear = 0;
        for (int i = 0; i < 200; i++) {
            List<ItemStack> loot = SupplyLoot.roll(random);
            long progression = loot.stream().filter(s -> SupplyLoot.PROGRESSION_ITEMS.contains(s.getItem())).count();
            check(progression >= SupplyLoot.MIN_PROGRESSION_STACKS && progression <= 3,
                    "Every chest holds two or three stacks for the route to the End: " + loot);
            if (loot.stream().anyMatch(s -> DIAMOND_GEAR.contains(s.getItem()))) {
                withGear++;
            }
        }
        check(withGear >= 140, "Most chests hold diamond gear: " + withGear + " of 200");

        ServerLevel level = server.overworld();
        BlockPos landing = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(home(server)).offset(20, 0, 0));
        check(SupplyParachute.startAbove(level, landing).equals(landing.above(SupplyParachute.HEIGHT)),
                "Under open sky the parachute starts 30 blocks above the landing spot");
        level.setBlockAndUpdate(landing.above(10), Blocks.STONE.defaultBlockState());
        try {
            check(SupplyParachute.startAbove(level, landing).equals(landing.above(8)),
                    "Under an overhang it starts below it: " + SupplyParachute.startAbove(level, landing));
        } finally {
            level.setBlockAndUpdate(landing.above(10), Blocks.AIR.defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- second pass

    private static void secondPassValues() {
        check(BloodRageRule.RAGE_HEALTH == 8.0F, "Last Stand starts at four hearts: " + BloodRageRule.RAGE_HEALTH);
        check(StayAwayRule.STRIKES == 5, "Stay Away! kills five times: " + StayAwayRule.STRIKES);
        check(ShadowStepRule.MIN_DISTANCE == 6.0 && ShadowStepRule.MAX_DISTANCE == 16.0, "Shadow Step blinks 6 to 16 blocks");
        check(StillGlowRule.SPEED_AMPLIFIER == 4 && StillGlowRule.SPEED_PER_STILL_SECOND_TICKS == 40
                && StillGlowRule.MAX_SPEED_TICKS == 600, "Still Glow banks 2 s of Speed V per still second, up to 30 s");
    }

    private static void bloodRage(MinecraftServer server) {
        ServerPlayer attacker = TestBots.add(server, "BrHunter", PlayerRole.HUNTER, home(server));
        ServerPlayer target = TestBots.add(server, "BrRunner", PlayerRole.RUNNER, home(server).add(2, 0, 0));
        GameContext context = context(server, new ModConfig(), teams(attacker, target));
        BloodRageRule rule = new BloodRageRule();
        try {
            rule.onStart(context);
            DamageSource hit = attacker.damageSources().playerAttack(attacker);
            attacker.setHealth(8.5F);
            check(rule.modifyDamage(context, target, hit, 1.0F) == 1.0F, "Above four hearts a hit keeps its damage");
            attacker.setHealth(8.0F);
            check(rule.modifyDamage(context, target, hit, 1.0F) >= 10_000.0F, "At four hearts a hit on an opponent is lethal");
            ServerLevel level = (ServerLevel) attacker.level();
            check(rule.modifyDamage(context, mob(level, "zombie"), hit, 1.0F) >= 10_000.0F, "At four hearts a hit on a mob is lethal");
            check(rule.modifyDamage(context, mob(level, "ender_dragon"), hit, 1.0F) == 1.0F,
                    "At four hearts a hit on the ender dragon keeps its damage");
            rule.onTick(context, 0);
            check(amplifier(attacker, MobEffects.GLOWING) >= 0, "A lethal player glows");
            rule.onStop(context);
        } finally {
            drop(server, attacker, target);
        }
    }

    private static void stayAwayStrikes(MinecraftServer server) {
        ServerPlayer runner = TestBots.add(server, "SaRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "SaHunter", PlayerRole.HUNTER, home(server).add(2, 0, 0));
        GameContext context = context(server, new ModConfig(), teams(runner, hunter));
        StayAwayRule rule = new StayAwayRule();
        var sharpness = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
        try {
            rule.onStart(context);
            check(StayAwayRule.isStayAwaySword(runner.getMainHandItem()), "The runner holds the sword");
            DamageSource strike = runner.damageSources().playerAttack(runner);
            for (int i = 1; i < StayAwayRule.STRIKES; i++) {
                rule.modifyDamage(context, hunter, strike, 1.0F);
                check(EnchantmentHelper.getItemEnchantmentLevel(sharpness, runner.getMainHandItem()) == 255,
                        "The sword is still sharp after " + i + " strikes");
            }
            rule.modifyDamage(context, hunter, strike, 1.0F);
            ItemStack spent = runner.getMainHandItem();
            check(StayAwayRule.isStayAwaySword(spent) && EnchantmentHelper.getItemEnchantmentLevel(sharpness, spent) == 0,
                    "After five strikes the sword is plain");
            rule.onStop(context);
        } finally {
            drop(server, runner, hunter);
        }
    }

    /**
     * Real swings by the test client: the Sharpness counts on an iron golem (about 130 damage, it dies) and on a
     * player, but the ender dragon takes a plain golden sword's damage. No card runs, so the periodic sweep deletes the
     * sword as an expired card item; each swing is armed and made within one server tick.
     */
    private static void stayAwayOnMobs(ClientGameTestContext c, TestSingleplayerContext world) {
        StayAwayRule rule = new StayAwayRule();
        AtomicReference<GameContext> context = new AtomicReference<>();
        AtomicReference<LivingEntity> golem = new AtomicReference<>();
        AtomicReference<EnderDragon> dragon = new AtomicReference<>();
        AtomicReference<ServerPlayer> target = new AtomicReference<>();
        try {
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                context.set(context(server, new ModConfig(), runnerTeam(player)));
                ServerLevel level = (ServerLevel) player.level();
                LivingEntity mob = mob(level, "iron_golem");
                mob.setPos(player.getX() + 2.0, player.getY(), player.getZ());
                level.addFreshEntity(mob);
                golem.set(mob);
                EnderDragon boss = (EnderDragon) mob(level, "ender_dragon");
                boss.setPos(player.getX(), player.getY() + 12.0, player.getZ() + 6.0);
                boss.setNoAi(true);
                level.addFreshEntity(boss);
                dragon.set(boss);
                ServerPlayer bot = TestBots.add(server, "SaTarget", PlayerRole.HUNTER, player.position().add(-2.0, 0.0, 0.0));
                TestBots.loaded(bot);
                bot.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
                bot.setHealth(1000.0F);
                target.set(bot);
            });
            c.waitTicks(20); // a fully charged swing
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                armSword(rule, context.get(), player);
                LivingEntity mob = golem.get();
                float before = mob.getHealth();
                player.attack(mob);
                float lost = before - mob.getHealth();
                check(!mob.isAlive() || lost > 100.0F, "On a mob the Sharpness counts: " + lost);
            });
            c.waitTicks(20);
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                armSword(rule, context.get(), player);
                EnderDragon boss = dragon.get();
                float before = boss.getHealth();
                // Players hit the dragon's parts; the head passes the full damage on to the dragon.
                player.attack(boss.getSubEntities()[0]);
                float lost = before - boss.getHealth();
                check(boss.isAlive() && lost > 0.0F && lost <= 7.0F, "On the ender dragon the sword hits like a plain golden sword: " + lost);
            });
            c.waitTicks(20);
            world.getServer().runOnServer(server -> {
                ServerPlayer bot = target.get();
                ServerPlayer player = player(server);
                armSword(rule, context.get(), player);
                float before = bot.getHealth();
                player.attack(bot);
                float lost = before - bot.getHealth();
                check(lost > 100.0F, "On a player the Sharpness still counts: " + lost);
            });
        } finally {
            world.getServer().runOnServer(server -> {
                if (context.get() != null) {
                    rule.onStop(context.get());
                }
                if (golem.get() != null) {
                    golem.get().discard();
                }
                if (dragon.get() != null) {
                    dragon.get().discard();
                }
                if (target.get() != null) {
                    drop(server, target.get());
                }
            });
        }
    }

    /** Hands the client a sharp sword (a new one when the sweep took the last) and puts it in the main hand. */
    private static void armSword(StayAwayRule rule, GameContext context, ServerPlayer player) {
        rule.onStart(context);
        for (int i = 0; i < 9; i++) {
            if (StayAwayRule.isStayAwaySword(player.getInventory().getItem(i))) {
                player.getInventory().setSelectedSlot(i);
            }
        }
        check(StayAwayRule.isStayAwaySword(player.getWeaponItem()), "The client swings the sword");
    }

    private static void shadowStep(MinecraftServer server) {
        ServerPlayer target = TestBots.add(server, "SsRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer attacker = TestBots.add(server, "SsHunter", PlayerRole.HUNTER, home(server).add(2, 0, 0));
        GameContext context = context(server, new ModConfig(), teams(target, attacker));
        ShadowStepRule rule = new ShadowStepRule();
        DamageSource hit = attacker.damageSources().playerAttack(attacker);
        int blinks = 0;
        try {
            rule.onStart(context);
            // A blink needs a safe spot in a random direction; a hit that finds none lands and the next one tries again.
            for (int attempt = 0; attempt < 12 && blinks < 3; attempt++) {
                Vec3 before = target.position();
                if (rule.modifyDamage(context, target, hit, 1.0F) == 0.0F) {
                    blinks++;
                    double moved = Math.hypot(target.getX() - before.x, target.getZ() - before.z);
                    // The blink lands in the block column at that distance, so the feet are within 0.75 of the range.
                    check(moved >= ShadowStepRule.MIN_DISTANCE - 0.75 && moved <= ShadowStepRule.MAX_DISTANCE + 0.75,
                            "A blink lands 6 to 16 blocks away: " + moved);
                }
                for (int t = 0; t < 10; t++) { // past the half-second between two blinks
                    rule.onTick(context, 1000);
                }
            }
            check(blinks >= 2, "Shadow Step blinked at least twice: " + blinks);
            rule.onStop(context);
        } finally {
            drop(server, target, attacker);
        }
    }

    /**
     * Bots do not tick their effects, so the speed is read right after it was added: one still second gives at most
     * 2 s, a long wait reaches the 30 s cap either way. The hunter standing still as well adds nothing.
     */
    private static void stillGlow(MinecraftServer server) {
        ServerPlayer runner = TestBots.add(server, "SgRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "SgHunter", PlayerRole.HUNTER, home(server).add(4, 0, 0));
        GameContext context = context(server, new ModConfig(), teams(runner, hunter));
        StillGlowRule rule = new StillGlowRule();
        try {
            rule.onStart(context);
            for (int t = 0; t <= 20; t++) { // the first tick only records where everyone stands
                rule.onTick(context, 1000);
            }
            MobEffectInstance speed = hunter.getEffect(MobEffects.SPEED);
            check(speed != null && speed.getAmplifier() == StillGlowRule.SPEED_AMPLIFIER && speed.getDuration() > 0
                    && speed.getDuration() <= StillGlowRule.SPEED_PER_STILL_SECOND_TICKS, "One still second gives 2 s of Speed V: " + speed);
            check(runner.getEffect(MobEffects.SPEED) == null, "The runner gets no speed");
            check(amplifier(runner, MobEffects.GLOWING) >= 0, "The still runner glows");
            for (int t = 0; t < 40 * 20; t++) {
                rule.onTick(context, 1000);
            }
            speed = hunter.getEffect(MobEffects.SPEED);
            check(speed != null && speed.getDuration() > StillGlowRule.MAX_SPEED_TICKS - 20
                    && speed.getDuration() <= StillGlowRule.MAX_SPEED_TICKS, "The speed stops at 30 s: " + speed);
            hunter.removeEffect(MobEffects.SPEED);
            for (int t = 0; t < 60; t++) {
                runner.setPos(runner.position().add(t % 2 == 0 ? 0.5 : -0.5, 0.0, 0.0));
                rule.onTick(context, 1000);
            }
            check(hunter.getEffect(MobEffects.SPEED) == null, "A runner on the move gives the hunters nothing");
            rule.onStop(context);
        } finally {
            drop(server, runner, hunter);
        }
    }

    // ---------------------------------------------------------------- supply drop parachute (real client)

    private static void parachute(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
        AtomicReference<GameContext> context = new AtomicReference<>();
        SupplyDropRule rule = new SupplyDropRule();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            hunter.set(TestBots.add(server, "PcHunter", PlayerRole.HUNTER, player.position().add(3, 0, 0)));
            TeamManager teams = runnerTeam(player);
            teams.join(hunter.get(), PlayerRole.HUNTER);
            context.set(context(server, new ModConfig(), teams));
            CardItems.beginSession();
            rule.onStart(context.get());
            check(parachutes(player) == 1 && parachutes(hunter.get()) == 1, "Everyone in the drop's dimension gets one parachute");
            ItemStack chute = parachuteStack(player);
            int startY = player.blockPosition().getY();
            rule.onItemUse(context.get(), player, InteractionHand.MAIN_HAND, chute);
            check(player.getY() >= startY + SupplyParachute.HEIGHT - 2, "The parachute lifts the player above the drop: " + player.getY());
            check(player.hasEffect(MobEffects.SLOW_FALLING) && SupplyParachute.isGliding(player.getUUID()), "The player glides down");
            check(parachutes(player) == 0, "The parachute is used up");
        });
        TestWait.untilServer(c, world, server -> !SupplyParachute.isGliding(clientId), 400, "the parachute to land");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            check(player.onGround() && !player.hasEffect(MobEffects.SLOW_FALLING), "Slow Falling ends on landing");
            check(parachutes(hunter.get()) == 1, "An unused parachute stays while the drop is pending");
            rule.onStop(context.get());
            check(parachutes(hunter.get()) == 0, "Unused parachutes are taken back when the card ends");
            CardItems.endSession();
            drop(server, hunter.get());
        });
    }

    private static int parachutes(ServerPlayer player) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (SupplyParachute.dropOf(inventory.getItem(slot)) >= 0) {
                count += inventory.getItem(slot).getCount();
            }
        }
        return count;
    }

    private static ItemStack parachuteStack(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (SupplyParachute.dropOf(inventory.getItem(slot)) >= 0) {
                return inventory.getItem(slot);
            }
        }
        throw new AssertionError("No parachute in the inventory");
    }

    // ---------------------------------------------------------------- duel kit, stash and runner reward (real round)

    private static void duel(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> runner = new AtomicReference<>();
        AtomicInteger livesBefore = new AtomicInteger();
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            ModConfig config = new ModConfig();
            config.preparingSeconds = 1;
            config.hunterRespawnSeconds = 1;
            config.randomRespawnEnabled = false;
            config.hunterPrepareBoundaryEnabled = false;
            WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, WildcardIds.DUEL.equals(id)));
            manager.applyConfig(config);
            ServerPlayer hunter = player(server);
            hunter.setGameMode(GameType.SURVIVAL);
            manager.join(hunter, PlayerRole.HUNTER);
            runner.set(TestBots.add(server, "DkRunner", PlayerRole.RUNNER, hunter.position().add(30, 0, 0)));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 100, "the round to run");
        world.getServer().runOnServer(server -> {
            player(server).getInventory().add(new ItemStack(Items.EMERALD, 5));
            runner.get().getInventory().add(new ItemStack(Items.GOLD_INGOT, 4));
            GameManager.getInstance().rollWildcard(server.createCommandSourceStack());
            GameManager.getInstance().getWildcardManager().skipDrawDelay();
        });
        c.waitTicks(5);
        world.getServer().runOnServer(server -> {
            check(WildcardIds.DUEL.equals(GameManager.getInstance().getWildcardManager().getActiveRuleName()), "The duel card is running");
            for (ServerPlayer fighter : List.of(player(server), runner.get())) {
                check(Arena.isArenaLevel(fighter.level()), "Both fighters are in the arena");
                checkKit(fighter);
            }
            check(player(server).getInventory().countItem(Items.EMERALD) == 0 && runner.get().getInventory().countItem(Items.GOLD_INGOT) == 0,
                    "What the fighters carried is kept aside");
            livesBefore.set(GameManager.getInstance().getRespawnManager().livesFor(runner.get()));
        });
        c.takeScreenshot("duel-kit");
        // Past the five-second countdown, in which fighters take no damage.
        c.waitTicks(DuelRule.COUNTDOWN_TICKS + 10);
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = player(server);
            check(!suitedUp(server, hunter), "The iron kit of a card completes no Suit Up and pays no advancement points");
            hunter.hurtServer((ServerLevel) hunter.level(), hunter.damageSources().playerAttack(runner.get()), 1000.0F);
        });
        c.waitTicks(10);
        world.getServer().runOnServer(server -> {
            int lives = GameManager.getInstance().getRespawnManager().livesFor(runner.get());
            check(lives == livesBefore.get() + DuelRule.RUNNER_WIN_LIVES && lives > new ModConfig().runnerLives,
                    "The winning runner gains a life beyond the starting lives: " + livesBefore.get() + " -> " + lives);
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getWildcardManager().getActiveRuleName() == null
                && !Arena.isArenaLevel(runner.get().level()), 200, "the duel to end");
        world.getServer().runOnServer(server -> {
            ServerPlayer winner = runner.get();
            check(winner.getInventory().countItem(Items.GOLD_INGOT) == 4, "The winner gets their inventory back");
            check(duelItems(winner) == 0, "The winner keeps nothing of the kit");
        });
        TestWait.untilServer(c, world, server -> {
            ServerPlayer hunter = player(server);
            return hunter != null && hunter.isAlive() && hunter.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                    && !Arena.isArenaLevel(hunter.level());
        }, 400, "the loser to respawn");
        world.getServer().runOnServer(server -> {
            ServerPlayer loser = player(server);
            check(loser.getInventory().countItem(Items.EMERALD) == 5, "The loser gets their own inventory back after dying");
            check(duelItems(loser) == 0, "The loser keeps nothing of the kit");
            check(!suitedUp(server, loser), "Getting the own inventory back completes no Suit Up either");
            loser.getInventory().add(new ItemStack(Items.IRON_HELMET));
        });
        c.waitTicks(5);
        world.getServer().runOnServer(server -> {
            ServerPlayer loser = player(server);
            check(suitedUp(server, loser), "An iron helmet the player gets on their own still completes Suit Up");
            GameManager.getInstance().stop(server.createCommandSourceStack());
            GameManager.getInstance().leave(loser);
            TestBots.remove(server, runner.get());
        });
        c.waitTicks(10);
    }

    private static void checkKit(ServerPlayer fighter) {
        String name = fighter.getName().getString();
        check(isKit(fighter.getItemBySlot(EquipmentSlot.HEAD), Items.IRON_HELMET)
                && isKit(fighter.getItemBySlot(EquipmentSlot.CHEST), Items.IRON_CHESTPLATE)
                && isKit(fighter.getItemBySlot(EquipmentSlot.LEGS), Items.IRON_LEGGINGS)
                && isKit(fighter.getItemBySlot(EquipmentSlot.FEET), Items.IRON_BOOTS), name + " wears the iron kit");
        check(isKit(fighter.getItemBySlot(EquipmentSlot.OFFHAND), Items.SHIELD), name + " holds a shield");
        check(isKit(fighter.getMainHandItem(), Items.IRON_SWORD), name + " holds the iron sword");
        var inventory = fighter.getInventory();
        check(inventory.countItem(Items.BOW) == 1 && inventory.countItem(Items.ARROW) == DuelKit.ARROWS
                && inventory.countItem(Items.COOKED_BEEF) == DuelKit.STEAK, name + " has the bow, arrows and steak");
    }

    /** Whether the player has completed the vanilla "Suit Up" advancement (any piece of iron armour obtained). */
    private static boolean suitedUp(MinecraftServer server, ServerPlayer player) {
        var advancement = server.getAdvancements().get(Identifier.withDefaultNamespace("story/obtain_armor"));
        check(advancement != null, "Suit Up exists");
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static boolean isKit(ItemStack stack, Item item) {
        return stack.is(item) && CardItems.isCardItem(stack, WildcardIds.DUEL);
    }

    private static int duelItems(ServerPlayer player) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (CardItems.isCardItem(inventory.getItem(slot), WildcardIds.DUEL)) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------- helpers

    private static Vec3 home(MinecraftServer server) {
        return player(server).position();
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static TeamManager teams(ServerPlayer... players) {
        TeamManager teams = new TeamManager();
        var global = GameManager.getInstance().getTeamManager();
        for (ServerPlayer p : players) {
            teams.join(p, global.getRole(p));
        }
        return teams;
    }

    /** The test client is in no team of the round; these tests make it a runner of their own. */
    private static TeamManager runnerTeam(ServerPlayer player) {
        TeamManager teams = new TeamManager();
        teams.join(player, PlayerRole.RUNNER);
        return teams;
    }

    private static GameContext context(MinecraftServer server, ModConfig config, TeamManager teams) {
        return new GameContext(server, config, teams, new Random(7));
    }

    private static void drop(MinecraftServer server, ServerPlayer... bots) {
        for (ServerPlayer bot : bots) {
            TestBots.remove(server, bot);
            GameManager.getInstance().getTeamManager().remove(bot.getUUID());
        }
    }

    private static LivingEntity mob(ServerLevel level, String id) {
        return (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id))
                .create(level, EntitySpawnReason.COMMAND);
    }

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }

    private static int count(ServerLevel level, BlockPos from, BlockPos to, Block block) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (level.getBlockState(pos).is(block)) {
                n++;
            }
        }
        return n;
    }

    private static int dropped(ServerLevel level, AABB box, Item item) {
        int n = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (entity.getItem().is(item)) {
                n += entity.getItem().getCount();
            }
        }
        return n;
    }

    private static int amplifier(LivingEntity entity, Holder<MobEffect> effect) {
        MobEffectInstance instance = entity.getEffect(effect);
        return instance == null ? -1 : instance.getAmplifier();
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
