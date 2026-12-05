package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.CardHints;
import com.xiaoming.hunterwildcard.client.hud.EncounterClient;
import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.ui.MessageManager;
import com.xiaoming.hunterwildcard.wildcard.DrawWeighting;
import com.xiaoming.hunterwildcard.wildcard.EncounterManager;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.Reach;
import com.xiaoming.hunterwildcard.wildcard.RunProgress;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import com.xiaoming.hunterwildcard.wildcard.rules.AirdropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DeadlineRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import com.xiaoming.hunterwildcard.wildcard.rules.LoanerGearRule;
import com.xiaoming.hunterwildcard.wildcard.rules.RegroupRule;
import com.xiaoming.hunterwildcard.wildcard.rules.RubberBandRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule;
import com.xiaoming.hunterwildcard.wildcard.rules.UnderdogRule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The wildcards added together (rubber band, airdrop, signpost, loaner gear, underdog, regroup, deadline, harvest), the
 * weighted draw and the encounter deck (a fight starting by sight or by a hit, a wall or invisibility keeping one from
 * starting, who joins a fight, the cooldown, a stalemate duel holding fights off, the ways a fight ends, a card
 * applying to the fight's members only). Most cards are driven directly with stand-in players; the airdrop and the deadline
 * also run in a real round so the compass rail mark and the task chip reach the client, and so do the new cards'
 * own HUD (exposure, bounty, silence, regroup's rally point and move, an encounter's reveal and panel).
 */
public final class NewWildcardsClientGameTest implements FabricClientGameTest {
    private static final int PLATFORM_Y = 180;
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_CARDS_TEST_ONLY")) {
            return;
        }
        // The signpost needs real strongholds and fortresses: the consistent test world is flat and has no structures.
        try (TestSingleplayerContext world = c.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(creator -> {
                    creator.setSeed("1");
                    creator.setGenerateStructures(true);
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            // A stone platform high above spawn: the same footing whatever the terrain there looks like.
            world.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                clientId = player.getUUID();
                ServerLevel level = player.level();
                BlockPos base = BlockPos.containing(player.getX(), PLATFORM_Y, player.getZ());
                for (BlockPos pos : BlockPos.betweenClosed(base.offset(-4, 0, -4), base.offset(4, 8, 4))) {
                    level.setBlockAndUpdate(pos, (pos.getY() == base.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
                }
                player.teleportTo(level, base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, java.util.Set.of(), 0.0F, 0.0F, false);
            });
            c.waitFor(client -> client.player != null && client.player.onGround() && client.player.getY() > PLATFORM_Y, 1200);
            world.getServer().runOnServer(server -> {
                drawWeighting(server);
                rubberBand(server);
                loanerGear(server);
                underdog(server);
                regroup(server);
                encounters(server);
                harvest(server);
                deadline(server);
            });
            world.getServer().runOnServer(NewWildcardsClientGameTest::signpost);
            c.waitTicks(5);
            round(c, world);
            newCardHud(c, world);
            rulesPage(c, world);
        }
    }

    // ---------------------------------------------------------------- weighted draw

    private static void drawWeighting(MinecraftServer server) {
        ModConfig config = new ModConfig();
        WildcardManager manager = GameManager.getInstance().getWildcardManager();
        manager.reset();
        var runnersBehind = new DrawWeighting.Situation(0, true, false);
        var huntersBehind = new DrawWeighting.Situation(0, false, true);
        var bothBehind = new DrawWeighting.Situation(0, true, true);
        checkRatio(manager, WildcardIds.AIRDROP, runnersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.RUBBER_BAND, runnersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.AIRDROP, huntersBehind, 3.0, config);
        checkRatio(manager, WildcardIds.HARVEST, huntersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.HARVEST, bothBehind, 1.0, config);
        checkRatio(manager, WildcardIds.SILENCE, runnersBehind, 3.0, config);

        // The round keeps itself even: two more hunter cards than runner cards hold hunter cards back until level.
        DrawWeighting.Tally tally = new DrawWeighting.Tally();
        tally.count(WildcardCatalog.Lean.HUNTER, 1);
        check(tally.tilted() == null, "One hunter card does not tilt the round");
        tally.count(WildcardCatalog.Lean.NEUTRAL, 1);
        tally.count(WildcardCatalog.Lean.HUNTER, 1);
        check(tally.tilted() == WildcardCatalog.Lean.HUNTER, "Two more hunter cards tilt the round");
        check(Math.abs(DrawWeighting.leanFactor(WildcardCatalog.Lean.HUNTER, huntersBehind, tally.tilted(), config) - 0.25) < 1e-9,
                "Hunter cards weigh x0.25 while the round leans to hunters, even with hunters behind");
        check(Math.abs(DrawWeighting.leanFactor(WildcardCatalog.Lean.RUNNER, huntersBehind, tally.tilted(), config) - 0.25) < 1e-9,
                "Runner cards still follow the situation");
        tally.count(WildcardCatalog.Lean.RUNNER, 1);
        check(tally.tilted() == WildcardCatalog.Lean.HUNTER, "Hunter cards stay held back until the count is level");
        tally.count(WildcardCatalog.Lean.RUNNER, 1);
        check(tally.tilted() == null, "A level count ends the hold");
        tally.count(WildcardCatalog.Lean.RUNNER, 1);
        tally.count(WildcardCatalog.Lean.RUNNER, 1);
        check(tally.tilted() == WildcardCatalog.Lean.RUNNER, "Two more runner cards hold runner cards back");

        drawCycle(server, manager);

        ServerPlayer runner = TestBots.add(server, "WRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "WHunter", PlayerRole.HUNTER, home(server).add(600, 0, 0));
        TeamManager teams = teams(runner, hunter);
        try {
            var situation = GameManager.getInstance().drawSituation(context(server, config, teams));
            check(Math.abs(situation.closestPair() - 600) < 1, "Situation measures the nearest pair: " + situation.closestPair());
        } finally {
            drop(server, runner, hunter);
        }
    }

    /**
     * Draws from a deck of five situation cards: no card comes twice before all five came, and the card drawn last never
     * opens the next cycle. An encounter card left on in the switches never comes on the clock.
     */
    private static void drawCycle(MinecraftServer server, WildcardManager manager) {
        List<String> deck = List.of(WildcardIds.HARVEST, WildcardIds.SILENCE, WildcardIds.EXPOSURE, WildcardIds.SIGNPOST,
                WildcardIds.RUBBER_BAND);
        ModConfig config = new ModConfig();
        config.adaptiveWildcardDraw = false;
        for (String id : WildcardIds.ALL) {
            config.enabledWildcards.put(id, deck.contains(id));
        }
        GameContext context = context(server, config, new TeamManager());
        manager.reset();
        try {
            List<String> drawn = new ArrayList<>();
            for (int i = 0; i < deck.size() * 3; i++) {
                check(manager.rollNow(context), "Draw " + i + " picks a card");
                drawn.add(manager.getActiveRuleName());
                manager.stopActiveRule(context);
            }
            for (int cycle = 0; cycle < 3; cycle++) {
                var slice = drawn.subList(cycle * deck.size(), (cycle + 1) * deck.size());
                check(new java.util.HashSet<>(slice).size() == deck.size(), "Cycle " + cycle + " repeats a card: " + drawn);
            }
            for (int i = 1; i < drawn.size(); i++) {
                check(!drawn.get(i).equals(drawn.get(i - 1)), "The same card twice in a row: " + drawn);
            }

            // Weighted draw with an encounter card switched on: the clock only draws the situation deck.
            config.adaptiveWildcardDraw = true;
            config.enabledWildcards.put(WildcardIds.WIND_CHARGE_BRAWL, true);
            manager.reset();
            for (int i = 0; i < 12; i++) {
                check(manager.rollNow(context), "Weighted draw " + i + " picks a card");
                check(!WildcardIds.WIND_CHARGE_BRAWL.equals(manager.getActiveRuleName()),
                        "Wind Charge Brawl is drawn on the clock");
                manager.stopActiveRule(context);
            }
        } finally {
            manager.reset();
        }
    }

    private static void checkRatio(WildcardManager manager, String id, DrawWeighting.Situation situation, double expected, ModConfig config) {
        var rule = manager.registeredRule(id);
        check(rule != null, "Card is registered: " + id);
        double ratio = manager.drawWeight(rule, situation, config) / manager.drawWeight(rule, DrawWeighting.Situation.EVEN, config);
        check(Math.abs(ratio - expected) < 1e-6, id + " weighs x" + ratio + " instead of x" + expected);
    }

    // ---------------------------------------------------------------- rubber band and airdrop eligibility

    private static void rubberBand(MinecraftServer server) {
        ModConfig config = new ModConfig();
        check(RubberBandRule.hunterLevel(50, config) == 0, "No speed within 100 blocks");
        check(RubberBandRule.hunterLevel(150, config) == 3, "Speed III beyond 100 blocks");
        check(RubberBandRule.hunterLevel(400, config) == 6, "Speed VI beyond 300 blocks");
        check(RubberBandRule.hunterLevel(900, config) == 10, "Speed X beyond 800 blocks");
        check(RubberBandRule.hunterLevel(Reach.FAR, config) == 10, "Speed X in another dimension");

        ServerPlayer runner = TestBots.add(server, "RbRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "RbHunter", PlayerRole.HUNTER, home(server).add(500, 0, 0));
        TeamManager teams = teams(runner, hunter);
        GameContext context = context(server, config, teams);
        RubberBandRule rule = new RubberBandRule();
        try {
            check(AirdropRule.eligible(hunter, List.of(runner), config), "A hunter 500 blocks away receives airdrop beacons");
            rule.onStart(context);
            check(amplifier(hunter, MobEffects.SPEED) == 5, "Hunter 500 blocks behind runs at Speed VI: " + amplifier(hunter, MobEffects.SPEED));
            check(amplifier(runner, MobEffects.SPEED) < 0, "A runner who is ahead gets no speed");
            hunter.setPos(runner.getX() + 10, runner.getY(), runner.getZ());
            check(!AirdropRule.eligible(hunter, List.of(runner), config), "A hunter 10 blocks away receives no beacon");
            rule.onTick(context, 100);
            check(amplifier(hunter, MobEffects.SPEED) < 0, "A close hunter loses the card's speed");
            check(amplifier(runner, MobEffects.SPEED) == 4, "A chased runner runs at Speed V: " + amplifier(runner, MobEffects.SPEED));
            rule.onStop(context);
            check(amplifier(hunter, MobEffects.SPEED) < 0 && amplifier(runner, MobEffects.SPEED) < 0, "Ending the card removes its speed");
        } finally {
            drop(server, runner, hunter);
        }
    }

    // ---------------------------------------------------------------- loaner gear

    private static void loanerGear(MinecraftServer server) {
        ServerPlayer bot = TestBots.add(server, "Loaner", PlayerRole.HUNTER, home(server));
        TeamManager teams = teams(bot);
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams);
        LoanerGearRule rule = new LoanerGearRule();
        try {
            bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
            CardItems.beginSession(LoanerGearRule.CARD_ID);
            rule.onStart(context);
            check(bot.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET), "An empty head slot gets a diamond helmet");
            check(bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)
                    && CardItems.isCardItem(bot.getItemBySlot(EquipmentSlot.CHEST), LoanerGearRule.CARD_ID), "Iron is swapped for loaned diamond");
            check(bot.getItemBySlot(EquipmentSlot.LEGS).is(Items.NETHERITE_LEGGINGS), "Armor as good as diamond is kept");
            check(bot.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS), "Empty feet get diamond boots");
            ItemStack sword = find(bot, LoanerGearRule.CARD_ID, Items.DIAMOND_SWORD);
            Holder<net.minecraft.world.item.enchantment.Enchantment> sharpness = bot.level().registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
            check(!sword.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(sharpness, sword) == config.loanerGearSharpness,
                    "A Sharpness III diamond sword is lent");
            rule.onStop(context);
            CardItems.endSession(LoanerGearRule.CARD_ID);
            check(bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "The iron chestplate comes back");
            check(bot.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && bot.getItemBySlot(EquipmentSlot.FEET).isEmpty(),
                    "Loaned pieces leave the empty slots empty again");
            check(bot.getItemBySlot(EquipmentSlot.LEGS).is(Items.NETHERITE_LEGGINGS), "Kept armor is untouched");
            check(find(bot, LoanerGearRule.CARD_ID, Items.DIAMOND_SWORD).isEmpty(), "The lent sword is taken back");
        } finally {
            CardItems.endSession(LoanerGearRule.CARD_ID);
            drop(server, bot);
        }
    }

    // ---------------------------------------------------------------- regroup

    /**
     * 「会师」 with stand-in players: the runner farther from the hunters and the hunter nearest to a runner are the
     * anchors. Nobody moves before the delay runs out; then the others of each side land within a few blocks of their
     * anchor, and a runner already close stays where they are. With one player on each side the card does not start.
     */
    private static void regroup(MinecraftServer server) {
        Vec3 home = home(server);
        ServerLevel level = player(server).level();
        // The hunters' anchor stands on a floor of its own 30 blocks south; the runners' anchor on the test platform.
        BlockPos floor = BlockPos.containing(home.x, PLATFORM_Y, home.z + 30);
        pad(level, floor, true);
        ServerPlayer anchorRunner = TestBots.add(server, "RgRunner", PlayerRole.RUNNER, home);
        ServerPlayer closeRunner = TestBots.add(server, "RgClose", PlayerRole.RUNNER, home.add(2, 0, 2));
        ServerPlayer farRunner = TestBots.add(server, "RgFar", PlayerRole.RUNNER, home.add(0, 0, 40));
        ServerPlayer anchorHunter = TestBots.add(server, "RgHunter", PlayerRole.HUNTER, home.add(0, 0, 30));
        ServerPlayer farHunter = TestBots.add(server, "RgTrail", PlayerRole.HUNTER, home.add(0, 0, 60));
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams(anchorRunner, closeRunner, farRunner, anchorHunter, farHunter));
        RegroupRule rule = new RegroupRule();
        try {
            check(!rule.canStart(context(server, config, teams(anchorRunner, anchorHunter))),
                    "With one player on each side, 「会师」 does not start");
            check(rule.canStart(context), "With two players on a side, 「会师」 starts");
            Vec3 closeAt = closeRunner.position();
            rule.onStart(context);
            check(rule.runnerAnchor() == anchorRunner, "The runner farthest from the hunters is the runners' anchor: " + rule.runnerAnchor());
            check(rule.hunterAnchor() == anchorHunter, "The hunter nearest to a runner is the hunters' anchor: " + rule.hunterAnchor());
            int delay = ModConfig.ticksOf(config.regroupDelaySeconds);
            for (int tick = 1; tick < delay; tick++) {
                rule.onTick(context, 100);
            }
            check(Reach.flat(farRunner, anchorRunner) > 30 && Reach.flat(farHunter, anchorHunter) > 20,
                    "Nobody moves before the delay runs out");
            rule.onTick(context, 100);
            check(Reach.flat(farRunner, anchorRunner) <= 4.5, "The far runner lands beside the anchor: " + Reach.flat(farRunner, anchorRunner));
            check(Reach.flat(farHunter, anchorHunter) <= 4.5, "The far hunter lands beside the anchor: " + Reach.flat(farHunter, anchorHunter));
            check(closeRunner.position().equals(closeAt), "A runner already beside the anchor stays where they are");
            check(anchorRunner.position().equals(home), "The anchor stays where they are");
            rule.onStop(context);
        } finally {
            drop(server, anchorRunner, closeRunner, farRunner, anchorHunter, farHunter);
            pad(level, floor, false);
        }
    }

    /** A 7 by 7 stone floor at {@code floor} with air above it, or with {@code stone} false, only air again. */
    private static void pad(ServerLevel level, BlockPos floor, boolean stone) {
        for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-3, 0, -3), floor.offset(3, 3, 3))) {
            level.setBlockAndUpdate(pos, (stone && pos.getY() == floor.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- underdog

    private static void underdog(MinecraftServer server) {
        ServerPlayer h1 = TestBots.add(server, "UdHunterA", PlayerRole.HUNTER, home(server));
        ServerPlayer h2 = TestBots.add(server, "UdHunterB", PlayerRole.HUNTER, home(server).add(2, 0, 0));
        ServerPlayer runner = TestBots.add(server, "UdRunner", PlayerRole.RUNNER, home(server).add(4, 0, 0));
        TeamManager teams = teams(h1, h2, runner);
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams);
        UnderdogRule rule = new UnderdogRule();
        try {
            rule.onStart(context);
            check(rule.behind() == PlayerRole.RUNNER, "One runner against two hunters at full health is behind");
            for (Holder<MobEffect> effect : List.of(MobEffects.RESISTANCE, MobEffects.STRENGTH)) {
                check(amplifier(runner, effect) == 1, "Level II effect on the side behind: " + effect.getRegisteredName());
                check(amplifier(h1, effect) < 0 && amplifier(h2, effect) < 0, "No effect on the side ahead: " + effect.getRegisteredName());
            }
            h1.setHealth(5.0F);
            h2.setHealth(5.0F);
            rule.onTick(context, 100);
            check(rule.behind() == PlayerRole.HUNTER, "Hunters at ten health in total against twenty are behind");
            check(amplifier(runner, MobEffects.STRENGTH) < 0, "The runner loses the bonus once ahead");
            check(amplifier(h1, MobEffects.RESISTANCE) == 1 && amplifier(h2, MobEffects.STRENGTH) == 1, "Both hunters get the bonus");
            h1.setHealth(8.0F);
            h2.setHealth(8.0F);
            rule.onTick(context, 90);
            check(rule.behind() == PlayerRole.HUNTER, "Sixteen against twenty: still behind until the hunters catch up");
            h1.setHealth(14.0F);
            rule.onTick(context, 80);
            check(rule.behind() == null, "Twenty-two against twenty: the hunters caught up and the runner trails by less than the margin");
            check(amplifier(h1, MobEffects.RESISTANCE) < 0, "The bonus ends with the lead");
            rule.onStop(context);
            check(amplifier(runner, MobEffects.RESISTANCE) < 0 && amplifier(h2, MobEffects.STRENGTH) < 0, "The card's effects end with it");
        } finally {
            drop(server, h1, h2, runner);
        }
    }

    // ---------------------------------------------------------------- harvest

    private static void harvest(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = player.level();
        ModConfig config = new ModConfig();
        TeamManager teams = new TeamManager();
        teams.join(player, PlayerRole.RUNNER);
        GameContext context = context(server, config, teams);
        HarvestRule rule = new HarvestRule();
        var global = GameManager.getInstance().getConfig();
        boolean chanceWas = global.blazeRodChanceEnabled;
        int percentWas = global.blazeRodChancePercent;
        LivingEntity blaze = mob(level, "blaze");
        LivingEntity enderman = mob(level, "enderman");
        try {
            // The card wins over the rod chance setting, even one that never drops rods.
            global.blazeRodChanceEnabled = true;
            global.blazeRodChancePercent = 0;
            rule.onStart(context);
            for (int i = 0; i < 40; i++) {
                int rods = loot(blaze, player, i % 2 == 0, Items.BLAZE_ROD);
                check(rods >= config.harvestBlazeRodMin && rods <= config.harvestBlazeRodMax, "Blaze drops 2 to 4 rods: " + rods);
                check(loot(enderman, player, true, Items.ENDER_PEARL) == config.harvestEnderPearls, "Enderman drops 2 pearls");
            }
            Random random = new Random(11);
            int pearls = 0;
            for (int i = 0; i < 400; i++) {
                List<ItemStack> barter = HarvestRule.barter(net.minecraft.util.RandomSource.create(random.nextLong()));
                if (barter != null) {
                    pearls++;
                    int count = barter.getFirst().getCount();
                    check(barter.getFirst().is(Items.ENDER_PEARL) && count >= config.harvestBarterPearlMin
                            && count <= config.harvestBarterPearlMax, "A harvest barter gives 4 to 8 pearls: " + count);
                }
            }
            check(pearls > 160 && pearls < 240, "About half of the barters give pearls: " + pearls + " / 400");

            BlockPos ore = player.blockPosition().offset(3, 6, 0);
            BlockPos stone = ore.offset(-6, 0, 0);
            level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            mine(rule, context, player, level, ore);
            mine(rule, context, player, level, stone);
            check(dropped(level, ore, Items.IRON_INGOT) == 1 && dropped(level, ore, Items.RAW_IRON) == 0,
                    "Iron ore drops one ingot instead of raw iron: " + dropped(level, ore, Items.IRON_INGOT));
            check(dropped(level, stone, Items.COBBLESTONE) == 1, "Stone drops once");
            rule.onStop(context);
            check(HarvestRule.settings() == null, "The card no longer runs");
            check(HarvestRule.barter(net.minecraft.util.RandomSource.create(1)) == null, "Barters are left alone afterwards");
            check(loot(enderman, player, true, Items.ENDER_PEARL) <= 1, "Enderman loot is vanilla again");
        } finally {
            rule.onStop(context);
            global.blazeRodChanceEnabled = chanceWas;
            global.blazeRodChancePercent = percentWas;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(12)).forEach(Entity::discard);
            blaze.discard();
            enderman.discard();
        }
    }

    private static void mine(HarvestRule rule, GameContext context, ServerPlayer player, ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        check(player.gameMode.destroyBlock(pos), "The block breaks: " + state);
        rule.onBlockBroken(context, player, level, pos, state);
    }

    private static int dropped(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item item) {
        int n = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            if (entity.getItem().is(item)) {
                n += entity.getItem().getCount();
            }
        }
        return n;
    }

    private static int loot(LivingEntity mob, ServerPlayer player, boolean playerKill, net.minecraft.world.item.Item item) {
        var drops = new ArrayList<ItemStack>();
        mob.dropFromLootTable(player.level(), player.damageSources().playerAttack(player), playerKill,
                mob.getLootTable().orElseThrow(), drops::add);
        return drops.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    // ---------------------------------------------------------------- deadline

    private static void deadline(MinecraftServer server) {
        ServerPlayer quick = TestBots.add(server, "DlQuick", PlayerRole.RUNNER, home(server));
        ServerPlayer slow = TestBots.add(server, "DlSlow", PlayerRole.RUNNER, home(server).add(3, 0, 0));
        ServerPlayer hunter = TestBots.add(server, "DlHunter", PlayerRole.HUNTER, home(server).add(-3, 0, 0));
        TeamManager teams = teams(quick, slow, hunter);
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams);
        DeadlineRule rule = new DeadlineRule();
        try {
            config.runnerVictoryType = com.xiaoming.hunterwildcard.game.RunnerVictoryType.SURVIVE_TIME.name();
            check(!rule.canStart(context), "Only drawn in dragon rounds");
            config.runnerVictoryType = com.xiaoming.hunterwildcard.game.RunnerVictoryType.DRAGON.name();
            check(rule.canStart(context), "Drawn in dragon rounds");
            quick.getInventory().add(new ItemStack(Items.BLAZE_ROD, config.progressBlazeRods));
            rule.onStart(context);
            check(rule.taskOf(quick).stage == RunProgress.Stage.ENDER_PEARLS, "Enough rods: the task is pearls");
            check(rule.taskOf(slow).stage == RunProgress.Stage.ENTER_NETHER, "Nothing yet: the task is the Nether");
            quick.getInventory().add(new ItemStack(Items.ENDER_PEARL, config.deadlineEnderPearls));
            rule.onTick(context, 100);
            check(rule.taskOf(quick).done, "Pearls collected: the task is done");
            check(amplifier(quick, MobEffects.SPEED) == config.deadlineRewardSpeedLevel - 1, "Speed V as a reward");
            rule.onTick(context, 0);
            check(amplifier(slow, MobEffects.GLOWING) == 0, "The runner who failed glows");
            check(amplifier(quick, MobEffects.GLOWING) < 0, "The runner who finished does not glow");
            double gap = Reach.flat(hunter, slow);
            check(gap >= config.airdropMinBlocks - 1 && gap <= config.airdropMaxBlocks + 1, "The hunter is dropped 40 to 70 blocks away: " + gap);
            rule.onStop(context);
        } finally {
            drop(server, quick, slow, hunter);
        }
    }

    // ---------------------------------------------------------------- signpost

    private static void signpost(MinecraftServer server) {
        ServerPlayer ready = TestBots.add(server, "SpReady", PlayerRole.RUNNER, home(server));
        ServerPlayer fresh = TestBots.add(server, "SpFresh", PlayerRole.RUNNER, home(server).add(3, 0, 0));
        ServerPlayer hunter = TestBots.add(server, "SpHunter", PlayerRole.HUNTER, home(server).add(-3, 0, 0));
        TeamManager teams = teams(ready, fresh, hunter);
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams);
        SignpostRule rule = new SignpostRule();
        BlockPos homeFeet = BlockPos.containing(home(server));
        try {
            ready.getInventory().add(new ItemStack(Items.BLAZE_ROD, config.progressBlazeRods));
            ready.getInventory().add(new ItemStack(Items.ENDER_PEARL, config.progressEnderPearls));
            check(RunProgress.stage(ready, config) == RunProgress.Stage.STRONGHOLD, "Rods and pearls: next is the stronghold");
            check(RunProgress.stage(fresh, config) == RunProgress.Stage.ENTER_NETHER, "Nothing yet: next is the Nether");
            RunProgress.Located stronghold = RunProgress.locate(server, RunProgress.Target.STRONGHOLD, ready);
            RunProgress.Located fortress = RunProgress.locate(server, RunProgress.Target.FORTRESS, fresh);
            check(stronghold != null && stronghold.dimension() == Level.OVERWORLD, "A stronghold is found");
            check(fortress != null && fortress.dimension() == Level.NETHER, "A fortress is found in the Nether");

            CardItems.beginSession(SignpostRule.CARD_ID);
            rule.onStart(context);
            for (ServerPlayer p : List.of(ready, fresh, hunter)) {
                ItemStack eye = find(p, SignpostRule.CARD_ID);
                check(!eye.isEmpty(), "Everyone receives a guiding eye: " + p.getScoreboardName());
                String id = BuiltInRegistries.ITEM.getKey(eye.getItem()).toString();
                check(id.equals("hunterwildcard:signpost_eye") && !(eye.getItem() instanceof EnderEyeItem),
                        "The guiding eye is the mod's own item, not a vanilla eye of ender: " + id);
            }
            use(rule, context, ready);
            check(ready.level().dimension() == Level.OVERWORLD && flat(ready, stronghold) <= config.signpostRunnerRadius + 1,
                    "The ready runner lands near the stronghold: " + flat(ready, stronghold));
            // Seed 1 puts this stronghold under a warm ocean: with no dry ground in reach the runner floats above it.
            check(standsOrFloats(ready), "The ready runner stands on ground or floats on calm water: " + ready.blockPosition());
            use(rule, context, fresh);
            check(fresh.level().dimension() == Level.NETHER && flat(fresh, fortress) <= config.signpostRunnerRadius + 1,
                    "The fresh runner lands in the Nether near the fortress: " + flat(fresh, fortress));
            use(rule, context, hunter);
            RunProgress.Located aim = hunter.level().dimension() == Level.NETHER ? fortress : stronghold;
            double gap = flat(hunter, aim);
            check(gap >= config.signpostHunterMinBlocks - 1 && gap <= config.signpostHunterMaxBlocks + 1,
                    "The hunter lands 100 to 150 blocks from a runner's target: " + gap);

            // Outside a card's use the eye does nothing of its own: it flies to no stronghold and stays in the hand.
            hunter.setItemInHand(InteractionHand.MAIN_HAND, SignpostRule.eye(false, config));
            hunter.getMainHandItem().use(hunter.level(), hunter, InteractionHand.MAIN_HAND);
            check(hunter.getMainHandItem().getCount() == 1 && hunter.level().getEntitiesOfClass(EyeOfEnder.class,
                    hunter.getBoundingBox().inflate(16)).isEmpty(), "The eye is never thrown like a vanilla eye");
            rule.onStop(context);
            check(find(hunter, SignpostRule.CARD_ID).isEmpty(), "Ending the card takes the eyes back");
        } finally {
            CardItems.endSession(SignpostRule.CARD_ID);
            for (ServerPlayer p : List.of(ready, fresh, hunter)) {
                if (p.level() != server.overworld()) {
                    Landings.teleport(p, server.overworld(), homeFeet);
                }
            }
            drop(server, ready, fresh, hunter);
        }
    }

    private static void use(SignpostRule rule, GameContext context, ServerPlayer player) {
        ItemStack eye = find(player, SignpostRule.CARD_ID);
        check(!eye.isEmpty(), "Holds an eye: " + player.getScoreboardName());
        rule.onItemUse(context, player, InteractionHand.MAIN_HAND, eye);
        check(eye.isEmpty(), "The eye is used up: " + player.getScoreboardName());
    }

    private static boolean standsOrFloats(ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        return SafeSpots.isSafeStanding(player.level(), feet) || feet.equals(Landings.waterSurfaceIn(player.level(), feet));
    }

    private static double flat(ServerPlayer player, RunProgress.Located target) {
        double dx = player.getX() - (target.center().getX() + 0.5);
        double dz = player.getZ() - (target.center().getZ() + 0.5);
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---------------------------------------------------------------- a real round: airdrop and deadline on the HUD

    private static void round(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> dropper = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            ModConfig config = new ModConfig();
            config.preparingSeconds = 1;
            config.randomRespawnEnabled = false;
            config.hunterPrepareBoundaryEnabled = false;
            // Short distances keep the whole drop inside the chunks already loaded around the client.
            config.airdropTriggerBlocks = 20;
            config.airdropMinBlocks = 8;
            config.airdropMaxBlocks = 14;
            config.airdropDelaySeconds = 1;
            WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, WildcardIds.AIRDROP.equals(id) || WildcardIds.DEADLINE.equals(id)));
            manager.applyConfig(config);
            ServerPlayer player = player(server);
            manager.join(player, PlayerRole.RUNNER);
            dropper.set(TestBots.add(server, "Dropper", PlayerRole.HUNTER, player.position().add(40, 0, 0)));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 200, "the round to run");
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            dropper.get().setPos(player.getX() + 40, player.getY(), player.getZ());
            start(server, WildcardIds.AIRDROP);
        });
        TestWait.untilServer(c, world, server -> WildcardIds.AIRDROP.equals(active())
                && !find(dropper.get(), AirdropRule.CARD_ID).isEmpty(), 60, "the hunter to receive a beacon");
        world.getServer().runOnServer(server -> {
            ServerPlayer bot = dropper.get();
            ItemStack beacon = find(bot, AirdropRule.CARD_ID).copy();
            String id = BuiltInRegistries.ITEM.getKey(beacon.getItem()).toString();
            check(id.equals("hunterwildcard:airdrop_beacon"), "The airdrop beacon is the mod's own item: " + id);
            CardItems.removeAll(bot, AirdropRule.CARD_ID);
            bot.setItemInHand(InteractionHand.MAIN_HAND, beacon);
            UseItemCallback.EVENT.invoker().interact(bot, bot.level(), InteractionHand.MAIN_HAND);
            check(bot.getMainHandItem().isEmpty(), "The beacon is used up");
        });
        // The warned runner counts down to the landing under the card; the countdown folds once the hunter lands.
        c.waitFor(client -> CardMeters.shown(WildcardIds.AIRDROP) == HunterWildcardPackets.COUNTDOWN_INCOMING, 20);
        c.waitFor(client -> CardHints.marks().stream().anyMatch(m -> m.kind() == CardHintsPayload.AIRDROP), 40);
        c.takeScreenshot("airdrop-landing-mark");
        TestWait.untilServer(c, world, server -> Reach.flat(dropper.get(), player(server)) <= 15, 80, "the hunter to land near the runner");
        c.waitFor(client -> CardMeters.shown(WildcardIds.AIRDROP) == -1, 40);
        world.getServer().runOnServer(server -> {
            double gap = Reach.flat(dropper.get(), player(server));
            check(gap >= 7, "The hunter lands in the ring, not on the runner: " + gap);
            start(server, WildcardIds.DEADLINE);
        });
        TestWait.untilServer(c, world, server -> WildcardIds.DEADLINE.equals(active()), 60, "the deadline card to run");
        c.waitFor(client -> !CardHints.task().isEmpty(), 60);
        c.waitTicks(10);
        c.takeScreenshot("deadline-task-chip");
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            manager.leave(player(server));
            drop(server, dropper.get());
        });
        c.waitFor(client -> CardHints.task().isEmpty() && CardHints.marks().isEmpty(), 60);
    }

    // ---------------------------------------------------------------- the new cards' own HUD

    /**
     * The new cards' own HUD in real rounds, saved as screenshots. As the runner: the exposure scan's corner brackets
     * and own mark, the bounty's screen edge, and an encounter's reveal, panel and end stamp; the bounty's description
     * and the encounter's slab keep clear of the left column in this small window. As the hunter: the exposed
     * runner on the rail, the bounty runner's face, the silenced compass's static and chip, and regroup's rally point at
     * the hunter nearer to the runner, with the move there once the delay runs out.
     */
    private static void newCardHud(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> other = new AtomicReference<>();
        startRound(c, world, other, PlayerRole.RUNNER, "Chaser", 6);
        world.getServer().runOnServer(server -> start(server, WildcardIds.EXPOSURE));
        c.waitFor(client -> CardHints.first(CardHintsPayload.EXPOSED_SELF) != null, 60);
        quiet(c);
        c.takeScreenshot("exposure-runner-scan");
        world.getServer().runOnServer(server -> start(server, WildcardIds.BOUNTY));
        c.waitFor(client -> GameHud.layoutBoxes().containsKey("reveal_text"), 60);
        c.runOnClient(client -> clearOfLeftColumn("reveal_text"));
        c.waitFor(client -> CardHints.first(CardHintsPayload.BOUNTY_SELF) != null, 60);
        c.waitTicks(10);
        quiet(c);
        c.takeScreenshot("bounty-runner-edge");
        world.getServer().runOnServer(server -> check(GameManager.getInstance().getEncounterManager()
                .forceStart(roundContext(server), WildcardIds.BLOOD_RAGE, List.of(player(server), other.get())), "The fight starts"));
        c.waitFor(client -> !EncounterClient.memberCard().isEmpty(), 40);
        c.waitTicks(8);
        c.runOnClient(client -> clearOfLeftColumn("encounter_reveal"));
        quiet(c);
        c.takeScreenshot("encounter-reveal");
        c.waitTicks(40);
        check(EncounterClient.calmTicks() > 0, "The calm fuse runs: " + EncounterClient.calmTicks());
        quiet(c);
        c.takeScreenshot("encounter-panel");
        world.getServer().runOnServer(server -> GameManager.getInstance().getEncounterManager().clear(roundContext(server)));
        c.waitFor(client -> EncounterClient.memberCard().isEmpty(), 40);
        c.waitTicks(4);
        quiet(c);
        c.takeScreenshot("encounter-end");
        endRound(c, world, other);

        startRound(c, world, other, PlayerRole.HUNTER, "Quarry", 40);
        c.waitFor(client -> !compassNameKey(client).isEmpty(), 200);
        world.getServer().runOnServer(server -> start(server, WildcardIds.EXPOSURE));
        c.waitFor(client -> CardHints.first(CardHintsPayload.EXPOSED) != null, 60);
        c.waitTicks(40);
        quiet(c);
        c.takeScreenshot("exposure-hunter-rail");
        world.getServer().runOnServer(server -> start(server, WildcardIds.BOUNTY));
        c.waitFor(client -> CardHints.first(CardHintsPayload.BOUNTY) != null, 60);
        c.waitTicks(40);
        quiet(c);
        c.takeScreenshot("bounty-hunter-rail");
        world.getServer().runOnServer(server -> start(server, WildcardIds.SILENCE));
        c.waitFor(client -> compassNameKey(client).endsWith("tracking_compass.silenced"), 60);
        c.waitTicks(40);
        quiet(c);
        c.takeScreenshot("silence-hunter-rail");
        regroupRally(c, world);
        endRound(c, world, other);
    }

    /**
     * A second hunter 20 blocks ahead, nearer to the runner 40 blocks ahead, is the hunters' anchor: the client sees the
     * rally point with the anchor's name on the rail, without the anchor's own teammate face on top of it, and the task
     * chip; then lands beside the anchor and the hints go.
     */
    private static void regroupRally(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> anchor = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            BlockPos floor = BlockPos.containing(player.getX(), player.getY() - 1, player.getZ() + 20);
            pad(player.level(), floor, true);
            anchor.set(TestBots.add(server, "Pack", PlayerRole.HUNTER, Vec3.atBottomCenterOf(floor.above())));
            start(server, WildcardIds.REGROUP);
        });
        c.waitFor(client -> CardHints.first(CardHintsPayload.RALLY) != null, 60);
        c.runOnClient(client -> {
            var rally = CardHints.first(CardHintsPayload.RALLY);
            check("Pack".equals(rally.label()), "The rally point is the anchor's: " + rally.label());
            check(!CardHints.task().isEmpty(), "The task chip tells the hunter where they gather");
        });
        // The card's reveal folds away first.
        c.waitTicks(40);
        c.runOnClient(client -> check(GameHud.teamMarks().stream().noneMatch(m -> "mate".equals(m.kind()) && "Pack".equals(m.name())),
                "The rally point stands for the anchor on the rail, with no teammate face over it: " + GameHud.teamMarks()));
        quiet(c);
        c.takeScreenshot("regroup-hunter-rail");
        TestWait.untilServer(c, world, server -> Reach.flat(player(server), anchor.get()) <= 4.5, 200,
                "the hunter to land beside the anchor");
        c.waitFor(client -> CardHints.first(CardHintsPayload.RALLY) == null, 40);
        c.waitTicks(10);
        quiet(c);
        c.takeScreenshot("regroup-hunter-arrived");
        world.getServer().runOnServer(server -> drop(server, anchor.get()));
    }

    /** A round with the client in {@code role} and one bot on the other side {@code ahead} blocks in front (south). */
    private static void startRound(ClientGameTestContext c, TestSingleplayerContext world, AtomicReference<ServerPlayer> other,
                                   PlayerRole role, String botName, int ahead) {
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            ModConfig config = new ModConfig();
            config.preparingSeconds = 1;
            config.randomRespawnEnabled = false;
            config.hunterPrepareBoundaryEnabled = false;
            var shown = java.util.Set.of(WildcardIds.EXPOSURE, WildcardIds.BOUNTY, WildcardIds.SILENCE, WildcardIds.REGROUP,
                    WildcardIds.BLOOD_RAGE);
            WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, shown.contains(id)));
            // The bot stands a few blocks off: no fight may start by sight before the test starts one itself.
            config.encounterTriggerBlocks = 4;
            manager.applyConfig(config);
            ServerPlayer player = player(server);
            manager.join(player, role);
            PlayerRole botRole = role == PlayerRole.RUNNER ? PlayerRole.HUNTER : PlayerRole.RUNNER;
            other.set(TestBots.add(server, botName, botRole, player.position().add(0, 0, ahead)));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 200, "the round to run");
        // Facing south, with the bot straight ahead, so its marks sit in the middle of the rail.
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), 0.0F, 0.0F, false);
            other.get().setPos(player.getX(), player.getY(), player.getZ() + ahead);
        });
        c.waitTicks(5);
    }

    private static void endRound(ClientGameTestContext c, TestSingleplayerContext world, AtomicReference<ServerPlayer> other) {
        world.getServer().runOnServer(server -> {
            var manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            manager.leave(player(server));
            drop(server, other.get());
        });
        c.waitFor(client -> CardHints.task().isEmpty() && CardHints.marks().isEmpty() && EncounterClient.memberCard().isEmpty(), 60);
    }

    /** Clears the chat and the toasts, so the HUD in the next screenshot can be seen. */
    private static void quiet(ClientGameTestContext c) {
        c.runOnClient(client -> {
            client.gui.getChat().clearMessages(false);
            client.getToastManager().clear();
        });
    }

    private static GameContext roundContext(MinecraftServer server) {
        var manager = GameManager.getInstance();
        return new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(5));
    }

    /**
     * The translation key of the target line in the name of the client player's tracking compass (the title is followed
     * by the target line), or empty.
     */
    private static String compassNameKey(net.minecraft.client.Minecraft client) {
        if (client.player == null) {
            return "";
        }
        var inventory = client.player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var name = inventory.getItem(slot).get(net.minecraft.core.component.DataComponents.ITEM_NAME);
            if (name == null) {
                continue;
            }
            for (var part : name.getSiblings()) {
                if (part.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().contains("tracking_compass.")) {
                    return t.getKey();
                }
            }
        }
        return "";
    }

    private static void start(MinecraftServer server, String id) {
        var manager = GameManager.getInstance();
        var context = new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(5));
        check(manager.getWildcardManager().startRuleByName(context, id), "The card starts: " + id);
        manager.getWildcardManager().skipDrawDelay();
    }

    private static String active() {
        var manager = GameManager.getInstance().getWildcardManager();
        return manager.getActiveRule() == null ? null : manager.getActiveRuleName();
    }

    // ---------------------------------------------------------------- rules page

    /** The adaptive draw and encounter card switches on the rules page, at a small and a large GUI. */
    private static void rulesPage(ClientGameTestContext c, TestSingleplayerContext world) {
        // The HUD rounds shortened the trigger distance; the page shows the default one.
        world.getServer().runOnServer(server -> {
            ModConfig config = new ModConfig();
            config.copyFrom(GameManager.getInstance().getConfig());
            config.encounterTriggerBlocks = new ModConfig().encounterTriggerBlocks;
            GameManager.getInstance().applyConfig(config);
        });
        int scale = c.computeOnClient(client -> client.options.guiScale().get());
        // Width, height, GUI scale, then where the adaptive draw chip and the encounter card chip sit on that screen
        // (so their tooltips are captured).
        for (int[] size : new int[][]{{854, 480, 0, 690, 395, 790, 395}, {1920, 1080, 3, 1360, 592, 1780, 592}}) {
            c.getInput().resizeWindow(size[0], size[1]);
            c.runOnClient(client -> {
                client.options.guiScale().set(size[2]);
                client.setScreen(com.xiaoming.hunterwildcard.client.console.ConsoleScreen.open());
            });
            c.waitTicks(10);
            c.runOnClient(client -> ((com.xiaoming.hunterwildcard.client.console.ConsoleScreen) client.screen).showTab("rules"));
            c.getInput().setCursorPos(size[3], size[4]);
            c.waitTicks(40);
            c.takeScreenshot("rules-adaptive-draw-" + size[0]);
            c.getInput().setCursorPos(size[5], size[6]);
            c.waitTicks(40);
            c.takeScreenshot("rules-encounter-cards-" + size[0]);
            c.runOnClient(client -> client.setScreen(null));
        }
        c.runOnClient(client -> client.options.guiScale().set(scale));
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- encounter deck

    private static void encounters(MinecraftServer server) {
        Vec3 at = home(server);
        ServerLevel level = player(server).level();
        // Open air on the platform's level to the north and east, whatever terrain stands there.
        BlockPos base = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -12), base.offset(8, 3, 4))) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        // The hunter and the runner 2 blocks apart; a second runner 28 blocks from the runner, inside the join radius
        // (32) but beyond the trigger distance (24) of the hunter; a hunter 100 blocks away.
        ServerPlayer hunter = TestBots.add(server, "EnHunter", PlayerRole.HUNTER, at.add(2, 0, 0));
        ServerPlayer runner = TestBots.add(server, "EnRunner", PlayerRole.RUNNER, at.add(4, 0, 0));
        ServerPlayer near = TestBots.add(server, "EnNear", PlayerRole.RUNNER, at.add(4, 0, 28));
        ServerPlayer far = TestBots.add(server, "EnFar", PlayerRole.HUNTER, at.add(2, 0, 100));
        TeamManager teams = teams(hunter, runner, near, far);
        ModConfig config = new ModConfig();
        for (WildcardCatalog.Card card : WildcardCatalog.deck(WildcardCatalog.Deck.ENCOUNTER)) {
            config.enabledWildcards.put(card.id(), card.id().equals(WildcardIds.UNDERDOG) || card.id().equals(WildcardIds.BREAKAWAY));
        }
        GameContext round = context(server, config, teams);
        EncounterManager encounters = new EncounterManager(new MessageManager());
        // A stone wall between the hunter and the runner, from their feet to above their eyes.
        List<BlockPos> wall = new ArrayList<>();
        for (int dy = 0; dy <= 3; dy++) {
            for (int dz = -2; dz <= 2; dz++) {
                wall.add(base.offset(3, dy, dz));
            }
        }
        try {
            config.encounterCards = false;
            encounters.onCrossTeamHit(round, hunter, runner);
            run(encounters, round, 40);
            check(!encounters.isRunning(), "No fight starts while encounter cards are off, by a hit or by sight");
            config.encounterCards = true;
            encounters.onCrossTeamHit(round, runner, near);
            check(!encounters.isRunning(), "A hit within one side starts no fight");

            fill(level, wall, Blocks.STONE);
            run(encounters, round, 40);
            check(!encounters.isRunning(), "A hunter and a runner 2 blocks apart with a wall between them start no fight");
            fill(level, wall, Blocks.AIR);
            runner.setInvisible(true);
            run(encounters, round, 40);
            check(!encounters.isRunning(), "An invisible runner is not seen and starts no fight");
            runner.setInvisible(false);

            encounters.situationCardSource(() -> WildcardIds.UNDERDOG);
            runUntil(encounters, round, 20, encounters::isRunning);
            check(WildcardIds.BREAKAWAY.equals(encounters.activeCardId()), "A hunter and a runner who see each other start a fight within"
                    + " a second, and the card the situation side runs is not drawn for it: " + encounters.activeCardId());
            check(encounters.isMember(hunter) && encounters.isMember(runner) && encounters.isMember(near),
                    "Both fighters and a player 28 blocks from one of them are in the fight");
            check(!encounters.isMember(far), "A player 100 blocks away is not");
            run(encounters, round, (config.encounterCalmSeconds + 5) * 20);
            check(encounters.isRunning(), "While the two see each other the fight goes on past " + config.encounterCalmSeconds
                    + " seconds without a hit");

            // 40 blocks apart: out of the trigger distance, still within the separation.
            moveTo(runner, at.add(4, 0, -40));
            int calm = runUntil(encounters, round, (config.encounterCalmSeconds + 2) * 20, () -> !encounters.isRunning());
            check(!encounters.isRunning() && calm >= (config.encounterCalmSeconds - 1) * 20,
                    "Out of sight, the fight ends " + config.encounterCalmSeconds + " seconds after the two last saw each other: " + calm + " ticks");
            check(encounters.cooldownTicks() == config.encounterCooldownSeconds * 20, "The cooldown starts: " + encounters.cooldownTicks());
            moveTo(runner, at.add(4, 0, 0));
            run(encounters, round, 40);
            encounters.onCrossTeamHit(round, hunter, runner);
            check(!encounters.isRunning(), "No fight starts during the cooldown, by sight or by a hit");
            fill(level, wall, Blocks.STONE);
            run(encounters, round, config.encounterCooldownSeconds * 20);
            check(!encounters.isRunning() && encounters.cooldownTicks() == 0, "After the cooldown the wall still keeps the two from a fight");

            encounters.situationCardSource(() -> null);
            encounters.onCrossTeamHit(round, hunter, runner);
            check(WildcardIds.UNDERDOG.equals(encounters.activeCardId()), "A hit starts a fight through the wall, and the card drawn"
                    + " last is left out while another can be drawn: " + encounters.activeCardId());
            check(amplifier(hunter, MobEffects.RESISTANCE) == 1 && amplifier(far, MobEffects.RESISTANCE) < 0,
                    "The card applies to the members only: the lone hunter of the fight is behind, the hunter far away gets nothing");
            encounters.onCrossTeamHit(round, far, runner);
            check(encounters.isMember(far), "A player who trades a hit with a member joins the fight");
            check(amplifier(hunter, MobEffects.RESISTANCE) < 0, "With the second hunter the sides are even and the bonus ends");
            run(encounters, round, 20);
            check(encounters.isRunning() && !encounters.isMember(far), "A member farther than the separation from every foe leaves the fight");
            moveTo(far, at.add(6, 0, -10));
            run(encounters, round, 20);
            check(encounters.isMember(far), "A hunter who comes into sight of a member of the other side joins the fight");
            for (ServerPlayer moved : List.of(runner, near)) {
                moveTo(moved, at.add(4, 0, -120));
            }
            runUntil(encounters, round, 20, () -> !encounters.isRunning());
            check(!encounters.isRunning(), "The fight ends once the sides are apart");
            check(amplifier(hunter, MobEffects.RESISTANCE) < 0 && amplifier(runner, MobEffects.STRENGTH) < 0, "The card's effects end with the fight");

            encounters.clear(round);
            fill(level, wall, Blocks.AIR);
            moveTo(runner, at.add(4, 0, 0));
            moveTo(near, at.add(4, 0, 28));
            encounters.situationCardSource(() -> WildcardIds.DUEL);
            run(encounters, round, 40);
            encounters.onCrossTeamHit(round, hunter, runner);
            check(!encounters.isRunning(), "No fight starts while a stalemate duel is revealed or fought");
            check(encounters.forceStart(round, WildcardIds.UNDERDOG, List.of(hunter, runner)), "A fight can be started directly");
            encounters.tick(round);
            check(!encounters.isRunning(), "A stalemate duel ends the running fight");
            encounters.situationCardSource(() -> null);

            check(encounters.forceStart(round, WildcardIds.UNDERDOG, List.of(hunter, runner)), "A fight can be started directly");
            encounters.clear(round);
            check(!encounters.isRunning() && encounters.cooldownTicks() == 0, "Clearing a fight leaves no cooldown");
        } finally {
            encounters.clear(round);
            fill(level, wall, Blocks.AIR);
            drop(server, hunter, runner, near, far);
        }
    }

    private static void run(EncounterManager encounters, GameContext round, int ticks) {
        runUntil(encounters, round, ticks, () -> false);
    }

    /** Ticks the fights up to {@code ticks} times, stopping as soon as {@code done} holds; returns the ticks run. */
    private static int runUntil(EncounterManager encounters, GameContext round, int ticks, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < ticks; i++) {
            if (done.getAsBoolean()) {
                return i;
            }
            encounters.tick(round);
        }
        return ticks;
    }

    private static void fill(ServerLevel level, List<BlockPos> positions, net.minecraft.world.level.block.Block block) {
        positions.forEach(pos -> level.setBlockAndUpdate(pos, block.defaultBlockState()));
    }

    private static void moveTo(ServerPlayer bot, Vec3 pos) {
        bot.teleportTo(bot.level(), pos.x, pos.y, pos.z, java.util.Set.of(), 0.0F, 0.0F, false);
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

    /** The first card item of {@code cardId} the player holds anywhere, or an empty stack. */
    /** The first item in the player's inventory that {@code cardId} handed out, whatever item it is. */
    private static ItemStack find(ServerPlayer player, String cardId) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (CardItems.isCardItem(stack, cardId)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack find(ServerPlayer player, String cardId, net.minecraft.world.item.Item item) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item) && CardItems.isCardItem(stack, cardId)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Amplifier of the effect, or -1 without it. */
    private static int amplifier(LivingEntity entity, Holder<MobEffect> effect) {
        MobEffectInstance instance = entity.getEffect(effect);
        return instance == null ? -1 : instance.getAmplifier();
    }

    /** The part {@code key} of the last drawn frame is on screen beside the status card and covers no panel of the left column. */
    private static void clearOfLeftColumn(String key) {
        Map<String, int[]> boxes = GameHud.layoutBoxes();
        int[] box = boxes.get(key);
        check(box != null && boxes.containsKey("status"), "The " + key + " and the status card are on screen: " + boxes.keySet());
        for (String panel : List.of("card", "meters", "status")) {
            int[] b = boxes.get(panel);
            check(b == null || !ShopTestKit.overlap(box, b),
                    "The " + key + " " + Arrays.toString(box) + " keeps clear of the " + panel + " " + Arrays.toString(b));
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
