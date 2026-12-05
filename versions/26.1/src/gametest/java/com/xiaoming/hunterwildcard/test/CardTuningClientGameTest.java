package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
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
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardItems;
import com.xiaoming.hunterwildcard.wildcard.rules.AirdropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BloodRageRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ShadowStepRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SneakFreezeRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyLoot;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyParachute;
import com.xiaoming.hunterwildcard.wildcard.rules.WeaponOverheatRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The balance pass on existing cards: weapon overheat, drop bomb, the melee list, supply drop (parachute and loot),
 * the compass under Exposure, duel, the two decks and Harvest's vein mining, and the config migration that moves saved
 * files still holding the old defaults. The second pass: Last Stand from four hearts and Shadow Step blinking 6 to 16
 * blocks. Sneak Vanish with the real client: the vanished player still walks while sneaking. The wildcards' own
 * items (airdrop beacon, guiding eye, parachute) held, in the inventory and in their Chinese and English tooltips.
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
        if (TestOnly.skip("HW_CARDS_TEST_ONLY")) {
            return;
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
                decks();
                overheat(server);
                silenceCompass(server);
                harvestVein(server);
                supplyLoot(server);
                secondPassValues();
                bloodRage(server);
                shadowStep(server);
            });
            parachute(c, world);
            sneakVanish(c, world);
            cardItems(c, world);
            duel(c, world);
        }
    }

    // ---------------------------------------------------------------- values

    private static void defaults() {
        ModConfig config = new ModConfig();
        check(DropBombRule.EXPLOSION_POWER == 3.0F, "Drop bombs blast like a creeper: " + DropBombRule.EXPLOSION_POWER);
        check(DuelKit.ARROWS == 16 && DuelKit.STEAK == 8 && DuelRule.RUNNER_WIN_LIVES == 1, "Duel kit and reward");
    }

    private static void decks() {
        List<WildcardCatalog.Card> situation = WildcardCatalog.deck(WildcardCatalog.Deck.SITUATION);
        List<WildcardCatalog.Card> encounter = WildcardCatalog.deck(WildcardCatalog.Deck.ENCOUNTER);
        check(situation.size() == 12, "Twelve situation cards: " + situation);
        check(encounter.size() == 10, "Ten encounter cards: " + encounter);
        check(situation.size() + encounter.size() == WildcardCatalog.CARDS.size(), "Every card is in exactly one deck");
        check(WildcardCatalog.isEncounter(WildcardIds.DROP_BOMB) && WildcardCatalog.isEncounter(WildcardIds.WHO_ARE_YOU)
                && !WildcardCatalog.isEncounter(WildcardIds.HARVEST), "Drop Bomb and Who Are You? are encounter cards, Harvest is not");
        check(encounter.stream().noneMatch(WildcardCatalog.Card::event), "No encounter card is a big event");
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

    /**
     * 「静默」 spins the hunter's compass and names the silence on the next tick, and the compass points at the runner
     * again as soon as it ends. Without a Rift Tracker a runner who left the dimension is pointed at in theirs, while the
     * way they left is still noted.
     */
    private static void silenceCompass(MinecraftServer server) {
        ServerPlayer runner = TestBots.add(server, "SlRunner", PlayerRole.RUNNER, home(server));
        ServerPlayer hunter = TestBots.add(server, "SlHunter", PlayerRole.HUNTER, home(server).add(100, 0, 0));
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams(runner, hunter));
        CompassTracker tracker = new CompassTracker();
        try {
            tracker.giveCompass(hunter);
            BlockPos left = runner.blockPosition();
            tickCompass(tracker, context, config.getCompassUpdateTicks() + 1);
            GlobalPos target = compassTarget(tracker, hunter);
            check(target != null && target.pos().equals(left), "The compass points at the runner: " + target);

            tracker.silence(server, 200);
            check(tracker.blackout(server) && tracker.blackoutSeconds(server) == 10,
                    "Silence blacks the compass out for 10 s: " + tracker.blackoutSeconds(server));
            tickCompass(tracker, context, 1);
            check(compassTarget(tracker, hunter) == null && compassNameKey(tracker, hunter).endsWith("tracking_compass.silenced"),
                    "A silenced compass spins and names the silence: " + compassNameKey(tracker, hunter));

            tracker.endSilence();
            tickCompass(tracker, context, 1);
            target = compassTarget(tracker, hunter);
            check(!tracker.blackout(server) && target != null && target.pos().equals(left),
                    "The compass points at the runner again once the silence ends: " + target);

            runner.teleportTo(server.getLevel(Level.NETHER), 8.5, 70.0, 8.5, Set.of(), 0.0F, 0.0F, false);
            tickCompass(tracker, context, config.getCompassUpdateTicks() + 1);
            check(left.equals(tracker.exitOf(runner.getUUID(), Level.OVERWORLD)),
                    "The runner's way out of the overworld is noted: " + tracker.exitOf(runner.getUUID(), Level.OVERWORLD));
            target = compassTarget(tracker, hunter);
            check(target != null && target.dimension() == Level.NETHER,
                    "Without a Rift Tracker the compass points into the other dimension: " + target);
        } finally {
            drop(server, runner, hunter);
        }
    }

    private static void tickCompass(CompassTracker tracker, GameContext context, int ticks) {
        for (int i = 0; i < ticks; i++) {
            tracker.tick(context);
        }
    }

    /** The translation key of the target line in the hunter's compass name (after the title), or empty. */
    private static String compassNameKey(CompassTracker tracker, ServerPlayer hunter) {
        var inventory = hunter.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            var name = tracker.isHunterCompass(stack) ? stack.get(DataComponents.ITEM_NAME) : null;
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

    private static void harvestVein(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = player.level();
        BlockPos base = BlockPos.containing(home(server)).offset(12, 6, 0);
        fill(level, base.offset(-2, -2, -4), base.offset(9, 16, 4), Blocks.AIR);
        GameContext context = context(server, new ModConfig(), runnerTeam(player));
        HarvestRule rule = new HarvestRule();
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
            check(left == 125 - HarvestRule.VEIN_LIMIT, "One break takes at most 64 blocks of a vein: " + (125 - left));
            rule.onStop(context);
        } finally {
            fill(level, base.offset(-2, -2, -4), base.offset(9, 16, 4), Blocks.AIR);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(20)).forEach(Entity::discard);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /** Breaks {@code pos} the vanilla way, then lets the rule take the rest (the round's break hook does this). */
    private static void mine(HarvestRule rule, GameContext context, ServerPlayer player, ServerLevel level, BlockPos pos) {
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
        check(ShadowStepRule.MIN_DISTANCE == 6.0 && ShadowStepRule.MAX_DISTANCE == 16.0, "Shadow Step blinks 6 to 16 blocks");
    }

    private static void bloodRage(MinecraftServer server) {
        ServerPlayer attacker = TestBots.add(server, "BrHunter", PlayerRole.HUNTER, home(server));
        ServerPlayer target = TestBots.add(server, "BrRunner", PlayerRole.RUNNER, home(server).add(2, 0, 0));
        ModConfig config = new ModConfig();
        GameContext context = context(server, config, teams(attacker, target));
        BloodRageRule rule = new BloodRageRule();
        try {
            check(config.bloodRageDamagePercent == 200, "Last Stand doubles the damage by default: " + config.bloodRageDamagePercent);
            rule.onStart(context);
            DamageSource hit = attacker.damageSources().playerAttack(attacker);
            attacker.setHealth(8.5F);
            check(rule.modifyDamage(context, target, hit, 4.0F) == 4.0F, "Above four hearts a hit keeps its damage");
            attacker.setHealth(8.0F);
            float onOpponent = rule.modifyDamage(context, target, hit, 4.0F);
            check(onOpponent == 8.0F, "At four hearts a hit on an opponent does double damage, not a lethal one: " + onOpponent);
            // Peaceful test world: a zombie is not created there, an iron golem is.
            ServerLevel level = (ServerLevel) attacker.level();
            LivingEntity golem = mob(level, "iron_golem");
            check(golem != null, "An iron golem can be created in the test world");
            float onMob = rule.modifyDamage(context, golem, hit, 4.0F);
            check(onMob == 8.0F, "At four hearts a hit on a mob does double damage: " + onMob);
            check(rule.modifyDamage(context, mob(level, "ender_dragon"), hit, 4.0F) == 4.0F,
                    "At four hearts a hit on the ender dragon keeps its damage");
            config.bloodRageDamagePercent = 300;
            check(rule.modifyDamage(context, target, hit, 4.0F) == 12.0F, "The multiplier follows the config (300 percent triples it)");
            rule.onTick(context, 0);
            check(amplifier(attacker, MobEffects.GLOWING) >= 0, "A raging player glows");
            rule.onStop(context);
        } finally {
            drop(server, attacker, target);
        }
    }

    /** Hands the client a sharp sword (a new one when the sweep took the last) and puts it in the main hand. */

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
            CardItems.beginSession(WildcardIds.SUPPLY_DROP);
            rule.onStart(context.get());
            check(parachutes(player) == 1 && parachutes(hunter.get()) == 1, "Everyone in the drop's dimension gets one parachute");
            ItemStack chute = parachuteStack(player);
            String id = BuiltInRegistries.ITEM.getKey(chute.getItem()).toString();
            check(id.equals("hunterwildcard:supply_parachute"), "The parachute is the mod's own item: " + id);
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
            CardItems.endSession(WildcardIds.SUPPLY_DROP);
            drop(server, hunter.get());
        });
    }

    // ---------------------------------------------------------------- the wildcards' own items (real client)

    /**
     * The airdrop beacon, the guiding eye and the parachute are the mod's own items with their model and texture, held
     * in the hand one after another and hovered in the inventory, in Chinese and English, with every tooltip line fitting
     * the screen (screenshots). The parachute comes from a drop announced for the purpose, since parachutes of no
     * announced drop are taken back.
     */
    private static void cardItems(ClientGameTestContext c, TestSingleplayerContext world) {
        List<Item> items = List.of(WildcardItems.AIRDROP_BEACON, WildcardItems.SIGNPOST_EYE, WildcardItems.SUPPLY_PARACHUTE);
        c.runOnClient(client -> {
            for (Item item : items) {
                Identifier id = BuiltInRegistries.ITEM.getKey(item);
                check(id.getNamespace().equals(HunterWildcardMod.MOD_ID), "A wildcard item has the mod's own id: " + id);
                for (String file : List.of("items/" + id.getPath() + ".json", "models/item/" + id.getPath() + ".json",
                        "textures/item/" + id.getPath() + ".png")) {
                    check(client.getResourceManager().getResource(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, file))
                            .isPresent(), "The item has its " + file);
                }
            }
        });
        List<String> cards = List.of(AirdropRule.CARD_ID, SignpostRule.CARD_ID, WildcardIds.SUPPLY_DROP);
        AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
        AtomicReference<GameContext> context = new AtomicReference<>();
        SupplyDropRule drop = new SupplyDropRule();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            ModConfig config = new ModConfig();
            hunter.set(TestBots.add(server, "CiHunter", PlayerRole.HUNTER, player.position().add(3, 0, 0)));
            TeamManager teams = runnerTeam(player);
            teams.join(hunter.get(), PlayerRole.HUNTER);
            context.set(context(server, config, teams));
            cards.forEach(CardItems::beginSession);
            player.getInventory().clearContent();
            drop.onStart(context.get());
            ItemStack chute = parachuteStack(player).copy();
            player.getInventory().clearContent();
            player.getInventory().setItem(0, AirdropRule.beacon(config));
            player.getInventory().setItem(1, SignpostRule.eye(true, config));
            player.getInventory().setItem(2, chute);
        });
        List<String> names = List.of("beacon", "eye", "parachute");
        try {
            ShopTestKit.setLanguage(c, "zh_cn");
            for (int slot = 0; slot < items.size(); slot++) {
                int selected = slot;
                c.runOnClient(client -> client.player.getInventory().setSelectedSlot(selected));
                c.waitTicks(10);
                // Cleared only now: the drop's chat lines arrive after the setup and would cover the held item's name.
                c.runOnClient(client -> client.gui.getChat().clearMessages(false));
                c.waitTick();
                c.runOnClient(client -> check(client.player.getMainHandItem().is(items.get(selected)),
                        "The client holds " + items.get(selected)));
                c.takeScreenshot("card-item-" + names.get(slot) + "-hand");
            }
            c.runOnClient(client -> client.setScreen(new InventoryScreen(client.player)));
            c.waitTicks(5);
            c.getInput().setCursorPos(2, 2);
            c.waitTicks(2);
            c.takeScreenshot("card-items-inventory");
            hoverCardItems(c, names, "zh");
            ShopTestKit.setLanguage(c, "en_us");
            c.runOnClient(client -> client.setScreen(new InventoryScreen(client.player)));
            c.waitTicks(5);
            hoverCardItems(c, names, "en");
        } finally {
            ShopTestKit.setLanguage(c, "en_us");
            c.runOnClient(client -> client.setScreen(null));
        }
        world.getServer().runOnServer(server -> {
            drop.onStop(context.get());
            player(server).getInventory().clearContent();
            cards.forEach(CardItems::endSession);
            drop(server, hunter.get());
        });
    }

    /**
     * Hovers the first hotbar slots of the open inventory screen one after another (8 px in and 142 px down from the
     * panel's corner, 18 px apart) and checks that every tooltip line fits the screen.
     */
    private static void hoverCardItems(ClientGameTestContext c, List<String> names, String language) {
        for (int slot = 0; slot < names.size(); slot++) {
            int hovered = slot;
            double[] at = c.computeOnClient(client -> {
                double k = client.getWindow().getGuiScale();
                int left = (client.getWindow().getGuiScaledWidth() - 176) / 2;
                int top = (client.getWindow().getGuiScaledHeight() - 166) / 2;
                return new double[] {(left + 16 + 18 * hovered) * k, (top + 150) * k};
            });
            c.getInput().setCursorPos(at[0], at[1]);
            c.waitTicks(3);
            c.runOnClient(client -> {
                ItemStack stack = client.player.getInventory().getItem(hovered);
                List<Component> lines = new ArrayList<>();
                lines.add(stack.getHoverName());
                lines.addAll(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
                check(lines.size() == 3, "A wildcard item's tooltip has its name and two lines: " + lines);
                int room = client.getWindow().getGuiScaledWidth() - 8;
                for (Component line : lines) {
                    check(client.font.width(line) <= room, "The tooltip line fits the screen (" + language + "): "
                            + line.getString() + " is " + client.font.width(line) + " px of " + room);
                }
            });
            c.takeScreenshot("card-item-" + names.get(slot) + "-tooltip-" + language);
        }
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

    // ---------------------------------------------------------------- Sneak Vanish (real client)

    /**
     * Holding sneak vanishes the client player: invisible, no damage taken from other players and mobs and none dealt,
     * and still walking at sneaking speed (the card used to hold the player in place). Standing up ends it.
     */
    private static void sneakVanish(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
        AtomicReference<GameContext> context = new AtomicReference<>();
        AtomicReference<Vec3> home = new AtomicReference<>();
        AtomicReference<Vec3> start = new AtomicReference<>();
        AtomicReference<BlockPos> floor = new AtomicReference<>();
        SneakFreezeRule rule = new SneakFreezeRule();
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            ServerLevel level = (ServerLevel) player.level();
            player.setGameMode(GameType.SURVIVAL);
            home.set(player.position());
            // A stone strip in the open sky, facing south along it, so no terrain stops the walk.
            BlockPos base = BlockPos.containing(player.position()).above(40);
            floor.set(base);
            fill(level, base.offset(-2, 0, -2), base.offset(2, 0, 8), Blocks.STONE);
            player.teleportTo(level, base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
            hunter.set(TestBots.add(server, "SvHunter", PlayerRole.HUNTER, player.position().add(3, 0, 0)));
            TeamManager teams = runnerTeam(player);
            teams.join(hunter.get(), PlayerRole.HUNTER);
            context.set(context(server, new ModConfig(), teams));
            rule.onStart(context.get());
        });
        c.waitTicks(5);
        c.getInput().holdKey(options -> options.keyShift);
        tickRule(c, world, rule, context.get(), 5);
        world.getServer().runOnServer(server -> {
            check(SneakFreezeRule.isVanished(player(server)), "Holding sneak vanishes the player");
            start.set(player(server).position());
        });
        c.getInput().holdKey(options -> options.keyUp);
        tickRule(c, world, rule, context.get(), 20);
        c.getInput().releaseKey(options -> options.keyUp);
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            Vec3 now = player.position();
            double walked = Math.hypot(now.x - start.get().x, now.z - start.get().z);
            check(SneakFreezeRule.isVanished(player), "The player is still vanished while walking");
            check(walked >= 0.5, "A vanished player walks at sneaking speed: " + walked + " blocks in a second");
            check(player.hasEffect(MobEffects.INVISIBILITY), "A vanished player is invisible");
            // The world is peaceful, where a zombie cannot be created; an iron golem can.
            LivingEntity golem = mob((ServerLevel) player.level(), "iron_golem");
            check(golem != null, "An iron golem can be created");
            check(rule.modifyDamage(context.get(), player, player.damageSources().mobAttack(golem), 4.0F) == 0.0F,
                    "A vanished player takes no damage from mobs");
            check(rule.modifyDamage(context.get(), player, player.damageSources().playerAttack(hunter.get()), 4.0F) == 0.0F,
                    "A vanished player takes no damage from other players");
            check(rule.modifyDamage(context.get(), hunter.get(), player.damageSources().playerAttack(player), 4.0F) == 0.0F,
                    "A vanished player deals no damage");
        });
        c.getInput().releaseKey(options -> options.keyShift);
        tickRule(c, world, rule, context.get(), 5);
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            check(!SneakFreezeRule.isVanished(player), "Standing up ends the vanish");
            rule.onStop(context.get());
            ServerLevel level = (ServerLevel) player.level();
            player.teleportTo(level, home.get().x, home.get().y, home.get().z, Set.of(), 0.0F, 0.0F, true);
            fill(level, floor.get().offset(-2, 0, -2), floor.get().offset(2, 0, 8), Blocks.AIR);
            drop(server, hunter.get());
        });
    }

    /** The rule is not part of a round here, so the test ticks it once per game tick. */
    private static void tickRule(ClientGameTestContext c, TestSingleplayerContext world, SneakFreezeRule rule, GameContext context,
            int ticks) {
        for (int i = 0; i < ticks; i++) {
            c.waitTick();
            world.getServer().runOnServer(server -> rule.onTick(context, 1000));
        }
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
            // No deck holds the duel any more; it starts the way the stalemate duel and the debug page start it.
            var manager = GameManager.getInstance();
            check(manager.getWildcardManager().startRuleByName(
                    new GameContext(server, manager.getConfig(), manager.getTeamManager(), new Random(1)), WildcardIds.DUEL), "The duel starts");
            manager.getWildcardManager().skipDrawDelay();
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
