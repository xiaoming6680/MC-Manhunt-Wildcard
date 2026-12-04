package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.CardHints;
import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.DrawWeighting;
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
import com.xiaoming.hunterwildcard.wildcard.rules.RubberBandRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SafetyNetRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule;
import com.xiaoming.hunterwildcard.wildcard.rules.UnderdogRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The eight wildcards added together (rubber band, airdrop, signpost, loaner gear, safety net, underdog, deadline,
 * harvest) and the weighted draw. Most cards are driven directly with stand-in players; the airdrop and the deadline
 * also run in a real round so the compass rail mark and the task chip reach the client.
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
                harvest(server);
                safetyNet(server);
                deadline(server);
            });
            world.getServer().runOnServer(NewWildcardsClientGameTest::signpost);
            c.waitTicks(5);
            round(c, world);
            rulesPage(c);
        }
    }

    // ---------------------------------------------------------------- weighted draw

    private static void drawWeighting(MinecraftServer server) {
        ModConfig config = new ModConfig();
        check(config.drawMeleeMaxBlocks == 64, "Melee cards need the sides within 64 blocks by default: " + config.drawMeleeMaxBlocks);
        var far = new DrawWeighting.Situation(config.drawMeleeMaxBlocks + 100, false, false);
        var near = new DrawWeighting.Situation(config.drawMeleeMaxBlocks / 2.0, false, false);
        var otherDimension = new DrawWeighting.Situation(Reach.FAR, false, false);
        List<String> pool = List.of(WildcardIds.BLOOD_RAGE, WildcardIds.SNEAK_FREEZE, WildcardIds.WIND_CHARGE_BRAWL, WildcardIds.DUEL,
                WildcardIds.HARVEST);
        check(DrawWeighting.withoutMelee(pool, id -> id, far, config).equals(List.of(WildcardIds.DUEL, WildcardIds.HARVEST)),
                "Melee cards (Wind Charge Brawl among them) leave the pool when the sides are far apart; Duel stays");
        check(DrawWeighting.withoutMelee(pool, id -> id, otherDimension, config).size() == 2, "Another dimension counts as far");
        check(DrawWeighting.withoutMelee(pool, id -> id, near, config).equals(pool), "Melee cards stay when the sides are close");
        List<String> melee = List.of(WildcardIds.BLOOD_RAGE, WildcardIds.STAY_AWAY);
        check(DrawWeighting.withoutMelee(melee, id -> id, far, config).isEmpty(), "An all-melee pool is empty when far apart");

        com.google.gson.JsonObject oldFile = new com.google.gson.JsonObject();
        oldFile.addProperty("configRevision", 2);
        ModConfig migrated = new ModConfig();
        migrated.drawMeleeMaxBlocks = 300;
        ModConfig.followNewDefaults(oldFile, migrated);
        check(migrated.drawMeleeMaxBlocks == 64, "A revision 2 file at the old 300 blocks moves to 64");
        ModConfig kept = new ModConfig();
        kept.drawMeleeMaxBlocks = 150;
        ModConfig.followNewDefaults(oldFile, kept);
        check(kept.drawMeleeMaxBlocks == 150, "A changed melee range is kept");

        WildcardManager manager = GameManager.getInstance().getWildcardManager();
        manager.reset();
        var runnersBehind = new DrawWeighting.Situation(0, true, false);
        var huntersBehind = new DrawWeighting.Situation(0, false, true);
        var bothBehind = new DrawWeighting.Situation(0, true, true);
        checkRatio(manager, WildcardIds.SAFETY_NET, runnersBehind, 3.0, config);
        checkRatio(manager, WildcardIds.AIRDROP, runnersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.RUBBER_BAND, runnersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.SPACE_SHIFT, huntersBehind, 3.0, config);
        checkRatio(manager, WildcardIds.AIRDROP, huntersBehind, 3.0, config);
        checkRatio(manager, WildcardIds.HARVEST, huntersBehind, 0.25, config);
        checkRatio(manager, WildcardIds.HARVEST, bothBehind, 1.0, config);
        checkRatio(manager, WildcardIds.FLASH, runnersBehind, 3.0, config);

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
     * Draws from a deck of five cards: no card comes twice before all five came, and the card drawn last never opens
     * the next cycle. With the sides far apart, a melee card left in the cycle waits while the others come again.
     */
    private static void drawCycle(MinecraftServer server, WildcardManager manager) {
        List<String> deck = List.of(WildcardIds.FLASH, WildcardIds.HUNGER_CHASE, WildcardIds.CHAIN_MINING, WildcardIds.HARVEST,
                WildcardIds.TINY_PLAYERS);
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

            // Weighted draw, sides far apart: the melee card in the deck is skipped, not forced.
            config.adaptiveWildcardDraw = true;
            config.enabledWildcards.put(WildcardIds.WIND_CHARGE_BRAWL, true);
            manager.reset();
            for (int i = 0; i < 12; i++) {
                check(manager.rollNow(context), "Weighted draw " + i + " picks a card");
                check(!WildcardIds.WIND_CHARGE_BRAWL.equals(manager.getActiveRuleName()),
                        "Wind Charge Brawl is drawn with nobody in fighting range");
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
            CardItems.beginSession();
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
            CardItems.endSession();
            check(bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "The iron chestplate comes back");
            check(bot.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && bot.getItemBySlot(EquipmentSlot.FEET).isEmpty(),
                    "Loaned pieces leave the empty slots empty again");
            check(bot.getItemBySlot(EquipmentSlot.LEGS).is(Items.NETHERITE_LEGGINGS), "Kept armor is untouched");
            check(find(bot, LoanerGearRule.CARD_ID, Items.DIAMOND_SWORD).isEmpty(), "The lent sword is taken back");
        } finally {
            CardItems.endSession();
            drop(server, bot);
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
            check(UnderdogRule.pick(List.of(h1, h2), p -> p == h2 ? 3 : 1) == h2, "The player with the most deaths is picked");
            check(UnderdogRule.pick(List.of(), p -> 0) == null, "An empty side picks nobody");
            rule.onStart(context);
            check(rule.isChosen(h1) != rule.isChosen(h2), "Exactly one hunter is chosen");
            check(rule.isChosen(runner), "The only runner is chosen");
            ServerPlayer chosen = rule.isChosen(h1) ? h1 : h2;
            ServerPlayer other = chosen == h1 ? h2 : h1;
            check(chosen.getMaxHealth() == 40.0F && chosen.getHealth() == 40.0F, "Max health doubles and is filled: " + chosen.getMaxHealth());
            check(other.getMaxHealth() == 20.0F, "The other hunter is unchanged");
            for (Holder<MobEffect> effect : List.of(MobEffects.RESISTANCE, MobEffects.STRENGTH, MobEffects.SPEED)) {
                check(amplifier(chosen, effect) == 1, "Level II effect on the chosen player: " + effect.getRegisteredName());
            }
            rule.onStop(context);
            check(chosen.getMaxHealth() == 20.0F && chosen.getHealth() <= 20.0F, "Max health returns to normal");
            check(amplifier(chosen, MobEffects.RESISTANCE) < 0, "The card's effects end with it");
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
            check(dropped(level, ore, Items.RAW_IRON) == 3, "Iron ore drops three times: " + dropped(level, ore, Items.RAW_IRON));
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

    // ---------------------------------------------------------------- safety net

    private static void safetyNet(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerPlayer rival = TestBots.add(server, "NetRival", PlayerRole.RUNNER, home(server).add(3, 0, 0));
        TeamManager teams = new TeamManager();
        teams.join(player, PlayerRole.HUNTER);
        teams.join(rival, PlayerRole.RUNNER);
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams);
        SafetyNetRule rule = new SafetyNetRule();
        LivingEntity zombie = mob(player.level(), "zombie");
        Vec3 stood = player.position();
        try {
            rule.onStart(context);
            player.invulnerableTime = 0;
            check(player.hurtServer(player.level(), player.damageSources().fall(), 1000.0F), "The fall hurts");
            check(player.isAlive() && player.getHealth() == player.getMaxHealth(), "A lethal fall is caught and the player healed");
            check(amplifier(player, MobEffects.RESISTANCE) == config.safetyNetResistanceLevel - 1, "Resistance V after the catch");
            rule.onTick(context, 1000);
            check(player.isAlive() && player.position().distanceTo(stood) < 4, "The player is put back where they stood: " + player.position());
            check(!ServerLivingEntityEvents.ALLOW_DEATH.invoker().allowDeath(player, player.damageSources().mobAttack(zombie), 1000.0F),
                    "A mob kill is caught");
            check(ServerLivingEntityEvents.ALLOW_DEATH.invoker().allowDeath(player, player.damageSources().playerAttack(rival), 1000.0F),
                    "A kill by an opponent resolves");
            check(ServerLivingEntityEvents.ALLOW_DEATH.invoker().allowDeath(player, player.damageSources().genericKill(), 1000.0F),
                    "/kill resolves");
            rule.onTick(context, 1000);
            rule.onStop(context);
            check(ServerLivingEntityEvents.ALLOW_DEATH.invoker().allowDeath(player, player.damageSources().fall(), 1000.0F),
                    "Nothing is caught after the card ends");
        } finally {
            rule.onStop(context);
            player.removeAllEffects();
            player.setHealth(player.getMaxHealth());
            zombie.discard();
            drop(server, rival);
        }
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

            CardItems.beginSession();
            rule.onStart(context);
            for (ServerPlayer p : List.of(ready, fresh, hunter)) {
                check(!find(p, SignpostRule.CARD_ID, Items.ENDER_EYE).isEmpty(), "Everyone receives a guiding eye: " + p.getScoreboardName());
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

            hunter.setItemInHand(InteractionHand.MAIN_HAND, SignpostRule.eye());
            check(UseItemCallback.EVENT.invoker().interact(hunter, hunter.level(), InteractionHand.MAIN_HAND) == InteractionResult.FAIL,
                    "The eye is never thrown like a vanilla eye");
            rule.onStop(context);
            check(find(hunter, SignpostRule.CARD_ID, Items.ENDER_EYE).isEmpty(), "Ending the card takes the eyes back");
        } finally {
            CardItems.endSession();
            for (ServerPlayer p : List.of(ready, fresh, hunter)) {
                if (p.level() != server.overworld()) {
                    Landings.teleport(p, server.overworld(), homeFeet);
                }
            }
            drop(server, ready, fresh, hunter);
        }
    }

    private static void use(SignpostRule rule, GameContext context, ServerPlayer player) {
        ItemStack eye = find(player, SignpostRule.CARD_ID, Items.ENDER_EYE);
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
                && !find(dropper.get(), AirdropRule.CARD_ID, Items.FIREWORK_STAR).isEmpty(), 60, "the hunter to receive a beacon");
        world.getServer().runOnServer(server -> {
            ServerPlayer bot = dropper.get();
            ItemStack beacon = find(bot, AirdropRule.CARD_ID, Items.FIREWORK_STAR).copy();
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

    /** The new switch on the rules page, at a small and a large GUI. */
    private static void rulesPage(ClientGameTestContext c) {
        int scale = c.computeOnClient(client -> client.options.guiScale().get());
        // Width, height, GUI scale, and where the adaptive draw chip sits on that screen (so its tooltip is captured).
        for (int[] size : new int[][]{{854, 480, 0, 790, 395}, {1920, 1080, 3, 1780, 592}}) {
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
            c.runOnClient(client -> client.setScreen(null));
        }
        c.runOnClient(client -> client.options.guiScale().set(scale));
        c.waitTicks(5);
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

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
