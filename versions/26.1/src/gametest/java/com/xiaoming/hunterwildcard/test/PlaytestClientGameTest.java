package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.TeamMarks;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.DuelRule;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.LateGame;
import com.xiaoming.hunterwildcard.game.StalemateWatch;
import com.xiaoming.hunterwildcard.network.TeamMarksPayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamMarkTracker;
import com.xiaoming.hunterwildcard.wildcard.CardItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.TinyPlayersRule;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Fixes from the 3 vs 3 playtest of 2.0.0. On the server: a player shrunk by Tiny Players is struck by a perched dragon's
 * head where a full-size player would be (before, the shrunk player slipped under the head and only the flat wing push
 * was left, flinging the player off the island); the recipe book does not count or move card items (pearls from
 * Pearl Frenzy could become eyes of ender that outlive the card). In a round: the own side on the compass rail and
 * glowing, and the side's portals ({@link #ownSide}); the late game ({@link #lateGame}); the stalemate duel
 * ({@link #stalemate}).
 */
public final class PlaytestClientGameTest implements FabricClientGameTest {
    /** The test client's player; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_PLAYTEST_TEST_ONLY")) {
            return;
        }
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("difficulty normal");
            List<String> failures = new ArrayList<>();
            world.getServer().runOnServer(server -> collect(failures, () -> dragonStrikesShrunkPlayers(server)));
            world.getServer().runOnServer(server -> collect(failures, () -> recipeBookSkipsCardItems(server)));
            world.getServer().runCommand("difficulty peaceful");
            c.waitTicks(5);
            check(failures.isEmpty(), "Playtest checks failed: " + String.join(" | ", failures));
            setLanguage(c, "zh_cn");
            ownSide(c, world);
        }
        setLanguage(c, "en_us");
    }

    /**
     * A round with the test player as a runner, a runner stand-in as teammate and a hunter stand-in: the teammate glows
     * and is on the rail with the distance, the hunter does not glow, and the outline goes with the display switch; the
     * teammate's way through a nether portal marks both ends for the runners only, and the overworld end is on the
     * rail; the eye of ender that completes an end portal frame marks the portal for the runners. Screenshots
     * {@code playtest-team}, {@code playtest-portals}.
     */
    private static void ownSide(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<ServerPlayer> mate = new AtomicReference<>();
        AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
        AtomicReference<BlockPos> base = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.applyConfig(roundConfig());
            ServerPlayer runner = server.getPlayerList().getPlayers().getFirst();
            clientId = runner.getUUID();
            runner.setGameMode(GameType.SURVIVAL);
            manager.join(runner, PlayerRole.RUNNER);
            mate.set(TestBots.add(server, "Mate_A", PlayerRole.RUNNER, runner.position()));
            hunter.set(TestBots.add(server, "Hunter_B", PlayerRole.HUNTER, runner.position()));
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 200, "the round to run");
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            BlockPos at = runner.blockPosition();
            base.set(at);
            // Facing south: the teammate straight ahead, the hunter off to the side.
            runner.teleportTo(server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
            place(server.overworld(), mate.get(), at.offset(0, 0, 30));
            place(server.overworld(), hunter.get(), at.offset(8, 0, 8));
        });
        c.waitFor(client -> TeamMarks.mates().stream().anyMatch(m -> m.name().equals("Mate_A") && m.z() == base.get().getZ() + 30), 100);
        c.waitTicks(10);
        c.runOnClient(client -> {
            check(TeamMarks.mates().size() == 1, "Only the teammate is sent, not the hunter: " + TeamMarks.mates());
            GameHud.TeamMark mark = teamMark("mate");
            check(mark != null && "Mate_A".equals(mark.name()) && !mark.edge() && "30".equals(mark.label()),
                    "The teammate ahead is on the rail with the distance: " + GameHud.teamMarks());
            check(client.shouldEntityAppearGlowing(clientPlayer(client, "Mate_A")), "The teammate glows");
            check(!client.shouldEntityAppearGlowing(clientPlayer(client, "Hunter_B")), "The hunter does not glow");
            DisplayPreferences.get.teammateGlow = false;
            check(!client.shouldEntityAppearGlowing(clientPlayer(client, "Mate_A")), "No outline with the display switch off");
            DisplayPreferences.get.teammateGlow = true;
        });
        c.takeScreenshot("playtest-team");

        // The teammate goes through a nether portal: standing in one here, then arriving in one in the nether.
        BlockPos left = base.get().offset(-12, 0, 20);
        BlockPos arrived = new BlockPos(left.getX() / 8, 70, left.getZ() / 8);
        world.getServer().runOnServer(server -> {
            server.overworld().setBlock(left, Blocks.NETHER_PORTAL.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            place(server.overworld(), mate.get(), left);
        });
        c.waitTicks(3);
        world.getServer().runOnServer(server -> {
            ServerLevel nether = server.getLevel(Level.NETHER);
            nether.setBlock(arrived, Blocks.NETHER_PORTAL.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            place(nether, mate.get(), arrived);
        });
        TestWait.untilServer(c, world, server -> tracker().portals(PlayerRole.RUNNER).size() == 2, 60, "both ends of the nether portal");
        world.getServer().runOnServer(server -> {
            List<TeamMarksPayload.Portal> portals = tracker().portals(PlayerRole.RUNNER);
            check(portals.get(0).dimension().equals("minecraft:overworld") && portals.get(0).x() == left.getX()
                    && portals.get(0).z() == left.getZ(), "The overworld end is where the teammate stood: " + portals);
            check(portals.get(1).dimension().equals("minecraft:the_nether") && portals.get(1).x() == arrived.getX()
                    && portals.get(1).z() == arrived.getZ(), "The nether end is where the teammate arrived: " + portals);
            check(tracker().portals(PlayerRole.HUNTER).isEmpty(), "The hunters do not get the runners' portals");
        });

        // An end portal: the test player puts the last eye of ender into a frame.
        // To the left of the view, away from the nether portal on the right, so both labels can be read.
        BlockPos center = base.get().offset(14, 0, 12);
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = player(server);
            ServerLevel level = server.overworld();
            BlockPos last = center.offset(0, 0, -2);
            for (int i = -1; i <= 1; i++) {
                frame(level, center.offset(i, 0, -2), Direction.SOUTH, !center.offset(i, 0, -2).equals(last));
                frame(level, center.offset(i, 0, 2), Direction.NORTH, true);
                frame(level, center.offset(-2, 0, i), Direction.EAST, true);
                frame(level, center.offset(2, 0, i), Direction.WEST, true);
            }
            runner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_EYE));
            runner.getMainHandItem().useOn(new UseOnContext(runner, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(last), Direction.UP, last, false)));
            check(level.getBlockState(center).is(Blocks.END_PORTAL), "The last eye opens the end portal");
            List<TeamMarksPayload.Portal> portals = tracker().portals(PlayerRole.RUNNER);
            TeamMarksPayload.Portal end = portals.get(portals.size() - 1);
            check(end.kind() == TeamMarksPayload.END && Math.abs(end.x() - center.getX()) <= 1 && Math.abs(end.z() - center.getZ()) <= 1,
                    "The opened end portal is marked for the runners: " + portals);
            check(tracker().portals(PlayerRole.HUNTER).isEmpty(), "The hunters do not get the runners' end portal");
        });
        c.waitFor(client -> teamMark("end") != null && teamMark("nether") != null, 60);
        c.runOnClient(client -> {
            GameHud.TeamMark nether = teamMark("nether");
            int netherDistance = (int) Math.round(client.player.getEyePosition().distanceTo(Vec3.atCenterOf(left)));
            check(!nether.edge() && Integer.toString(netherDistance).equals(nether.label()),
                    "The overworld end of the nether portal is on the rail with its distance: " + nether + " vs " + netherDistance);
            check(teamMark("mate") == null, "The teammate in the nether is not on the overworld rail");
            check(!teamMark("end").edge(), "The end portal is on the rail: " + teamMark("end"));
        });
        c.takeScreenshot("playtest-portals");

        lateGame(c, world, hunter.get());
        stalemate(c, world, hunter.get(), mate.get());

        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            check(player(server).level().dimension() == Level.OVERWORLD, "The end of the round takes the duellist back from the arena");
            TestBots.remove(server, mate.get());
            TestBots.remove(server, hunter.get());
            manager.leave(player(server));
            manager.getShopEffects().reset();
        });
        c.waitFor(client -> TeamMarks.mates().isEmpty() && TeamMarks.portals().isEmpty(), 40);
        c.waitTicks(5);
    }

    /**
     * The late game, with the round skipped forward to {@link ModConfig#lateGameMinutes}: everyone is told, the wait for
     * the next wildcard halves, the hunters' compasses update every second, and a blaze or an enderman a runner kills
     * drops a rod or a pearl for certain (one a hunter kills drops as before). Screenshot {@code playtest-late}.
     */
    private static void lateGame(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer hunter) {
        AtomicInteger waitBefore = new AtomicInteger();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            check(!manager.isLateGame() && !manager.getCompassTracker().updatesEverySecond(), "No late game before its time");
            waitBefore.set(manager.getWildcardManager().getTicksUntilNextWildcard());
            manager.skipRunningTicks(manager.getConfig().lateGameMinutes * 60 * 20 - 1 - manager.getRoundElapsedTicks());
            check(!manager.isLateGame(), "No late game a tick before its time");
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().isLateGame(), 20, "the late game");
        // Hostile mobs are not created on peaceful.
        world.getServer().runCommand("difficulty normal");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            int wait = manager.getWildcardManager().getTicksUntilNextWildcard();
            check(wait > 0 && wait <= waitBefore.get() / 2, "The wait for the next wildcard halves: " + waitBefore.get() + " -> " + wait);
            check(manager.getCompassTracker().updatesEverySecond(), "The hunters' compasses update every second");

            ServerLevel level = server.overworld();
            ServerPlayer runner = player(server);
            Vec3 at = runner.position().add(-6, 0, 6);
            LivingEntity blaze = create(level, "blaze", at);
            level.addFreshEntity(blaze);
            blaze.hurtServer(level, runner.damageSources().playerAttack(runner), 1000.0F);
            List<ItemEntity> rods = level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(4.0),
                    item -> item.getItem().is(Items.BLAZE_ROD));
            check(!blaze.isAlive() && !rods.isEmpty(), "A blaze a runner kills drops a rod");
            rods.forEach(ItemEntity::discard);

            LivingEntity enderman = create(level, "enderman", at);
            List<ItemStack> drops = new ArrayList<>();
            LateGame.guaranteeDrops(enderman, runner.damageSources().playerAttack(runner), drops);
            check(drops.size() == 1 && drops.getFirst().is(Items.ENDER_PEARL), "An enderman a runner kills drops a pearl: " + drops);
            drops.clear();
            LateGame.guaranteeDrops(enderman, runner.damageSources().playerAttack(hunter), drops);
            LateGame.guaranteeDrops(blaze, runner.damageSources().playerAttack(hunter), drops);
            check(drops.isEmpty(), "Nothing is added for a hunter's kill: " + drops);
            enderman.discard();
        });
        world.getServer().runCommand("difficulty peaceful");
        c.waitTicks(5);
        c.takeScreenshot("playtest-late");
    }

    /**
     * Stalemate duel. The nearest hunter and runner are the hunter stand-in and the test player (the teammate is in the
     * nether). The count does not run while the two are farther apart than the limit and starts again after a hit
     * between them; at the end it waits while a card is drawn or runs; then the round sends exactly this pair (not the
     * other runner) to a duel. The watch is stepped on the server thread to just before the end; the last tick is the
     * round's own. Screenshot {@code playtest-stalemate}.
     */
    private static void stalemate(ClientGameTestContext c, TestSingleplayerContext world, ServerPlayer hunter, ServerPlayer mate) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ModConfig config = manager.getConfig();
            config.stalemateDuelSeconds = 40;
            int limit = config.stalemateDuelSeconds * 20;
            StalemateWatch watch = manager.getStalemateWatch();
            GameContext context = new GameContext(server, config, manager.getTeamManager(), new Random(1));
            ServerPlayer runner = player(server);

            config.stalemateDuelBlocks = (int) hunter.distanceTo(runner) - 1;
            check(watch.tick(context, false) == null && watch.ticks() == 0, "No count while the two are farther apart than the limit");
            config.stalemateDuelBlocks = 200;
            for (int i = 0; i < 50; i++) {
                watch.tick(context, false);
            }
            check(watch.ticks() == 50, "The count runs while the two are near: " + watch.ticks());
            TestBots.loaded(hunter);
            hunter.hurtServer(server.overworld(), runner.damageSources().playerAttack(runner), 1.0F);
            check(watch.ticks() == 0, "A hit between them starts the count again: " + watch.ticks());
            while (watch.ticks() < limit - 1) {
                check(watch.tick(context, false) == null, "No duel before the end: " + watch.ticks());
            }
            check(watch.tick(context, true) == null && watch.tick(context, true) == null && watch.ticks() == limit,
                    "At the end the count waits while a card is drawn or runs: " + watch.ticks());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getWildcardManager().hasRuleInProgress(), 20, "the stalemate duel");
        c.waitTicks(30);
        c.takeScreenshot("playtest-stalemate");
        world.getServer().runOnServer(server -> GameManager.getInstance().getWildcardManager().skipDrawDelay());
        TestWait.untilServer(c, world, server -> DuelRule.isFighter(player(server)), 20, "the duel to start");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            check(WildcardIds.DUEL.equals(manager.getWildcardManager().getActiveRuleName()), "The duel runs");
            check(DuelRule.isFighter(hunter) && !DuelRule.isFighter(mate), "The stalemate pair fights, not the other runner");
            check(manager.getStalemateWatch().ticks() == 0, "The count starts again after the duel was called");
        });
    }

    private static LivingEntity create(ServerLevel level, String id, Vec3 at) {
        // Looked up by id: some entity type fields differ between 26.1 and 26.2.
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id)).create(level, EntitySpawnReason.COMMAND);
        check(entity instanceof LivingEntity, "A " + id + " is created");
        entity.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        return (LivingEntity) entity;
    }

    private static ModConfig roundConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        // No card comes by itself.
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 3000;
        // No stalemate duel until {@link #stalemate} switches it on.
        config.stalemateDuelSeconds = 0;
        return config;
    }

    private static TeamMarkTracker tracker() {
        return GameManager.getInstance().getTeamMarkTracker();
    }

    private static GameHud.TeamMark teamMark(String kind) {
        for (GameHud.TeamMark mark : GameHud.teamMarks()) {
            if (mark.kind().equals(kind)) {
                return mark;
            }
        }
        return null;
    }

    private static Player clientPlayer(Minecraft client, String name) {
        for (Player player : client.level.players()) {
            if (player.getScoreboardName().equals(name)) {
                return player;
            }
        }
        throw new AssertionError("The client does not see " + name);
    }

    private static void frame(ServerLevel level, BlockPos pos, Direction facing, boolean eye) {
        level.setBlock(pos, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING, facing)
                .setValue(EndPortalFrameBlock.HAS_EYE, eye), Block.UPDATE_CLIENTS);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
    }

    private static void place(ServerLevel level, ServerPlayer bot, BlockPos pos) {
        bot.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
    }

    private static void setLanguage(ClientGameTestContext c, String code) {
        c.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        c.waitFor(client -> client.getOverlay() == null, 1200);
        c.waitTicks(5);
    }

    /** Runs one independent check and keeps its failure, so one run shows every broken check. */
    private static void collect(List<String> failures, Runnable check) {
        try {
            check.run();
        } catch (AssertionError e) {
            failures.add(e.getMessage());
        }
    }

    /**
     * A perched dragon 40 blocks above the test player; a full-size and a shrunk stand-in hang where the full-size
     * one's head reaches into the dragon head's strike box and the shrunk one's does not. One dragon step must strike
     * both. The scanning dragon turns towards the stand-ins, so the step is repeated until the head held still enough
     * that the boxes were as described when it struck.
     */
    private static void dragonStrikesShrunkPlayers(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer client = server.getPlayerList().getPlayers().getFirst();
        Vec3 spot = client.position().add(0, 40, 80);
        // The field name of the dragon's entity type differs between 26.1 and 26.2; the registry id does not.
        EnderDragon dragon = (EnderDragon) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("ender_dragon"))
                .create(level, EntitySpawnReason.COMMAND);
        check(dragon != null, "A dragon is created");
        dragon.snapTo(spot.x, spot.y, spot.z, 0.0F, 0.0F);
        level.addFreshEntity(dragon);
        dragon.getPhaseManager().setPhase(EnderDragonPhase.SITTING_SCANNING);
        ServerPlayer full = TestBots.add(server, "Dragon_Full", PlayerRole.RUNNER, spot.add(0, -60, 0));
        ServerPlayer tiny = TestBots.add(server, "Dragon_Tiny", PlayerRole.RUNNER, spot.add(0, -60, 0));
        try {
            TestBots.loaded(full);
            TestBots.loaded(tiny);
            TinyPlayersRule.applyScale(tiny);
            check(TinyPlayersRule.isShrunk(tiny) && tiny.getBbHeight() < 1.0F, "The stand-in is shrunk: " + tiny.getBbHeight());
            for (int i = 0; i < 5; i++) {
                dragon.aiStep();
            }
            boolean tried = false;
            for (int attempt = 0; attempt < 20 && !tried; attempt++) {
                AABB head = part(dragon, "head").getBoundingBox();
                Vec3 feet = new Vec3(head.getCenter().x, head.minY - 1.0 - 1.5, head.getCenter().z);
                for (ServerPlayer bot : new ServerPlayer[] {full, tiny}) {
                    bot.setPos(feet);
                    bot.setDeltaMovement(Vec3.ZERO);
                    bot.setHealth(bot.getMaxHealth());
                    bot.invulnerableTime = 0;
                    bot.hurtTime = 0;
                    // As on the end portal's bedrock, where the playtest player stood: a struck player on the ground
                    // is thrown upward.
                    bot.setOnGround(true);
                }
                dragon.hurtTime = 0;
                dragon.aiStep();
                AABB reach = part(dragon, "head").getBoundingBox().inflate(1.0);
                AABB neck = part(dragon, "neck").getBoundingBox().inflate(1.0);
                tried = full.getBoundingBox().intersects(reach) && !tiny.getBoundingBox().intersects(reach)
                        && !tiny.getBoundingBox().intersects(neck);
            }
            check(tried, "The dragon's head held still long enough to place the stand-ins");
            check(full.getHealth() < full.getMaxHealth(), "The head strikes the full-size stand-in: " + full.getHealth());
            check(tiny.getHealth() < tiny.getMaxHealth(),
                    "The head strikes the shrunk stand-in where it strikes a full-size one: " + tiny.getHealth());
            check(tiny.getDeltaMovement().y > 0.3, "The strike throws the shrunk stand-in upward, not flat: " + tiny.getDeltaMovement());
        } finally {
            dragon.discard();
            TinyPlayersRule.removeScale(tiny);
            TestBots.remove(server, full);
            TestBots.remove(server, tiny);
            GameManager.getInstance().getTeamManager().clear();
        }
    }

    private static EnderDragonPart part(EnderDragon dragon, String name) {
        for (EnderDragonPart part : dragon.getSubEntities()) {
            if (part.name.equals(name)) {
                return part;
            }
        }
        throw new AssertionError("The dragon has no part " + name);
    }

    /**
     * Eyes of ender from a card's pearls: the recipe book neither counts them as craftable nor moves the pearls into the
     * grid; an ordinary pearl still works.
     */
    private static void recipeBookSkipsCardItems(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer bot = TestBots.add(server, "Crafter", PlayerRole.RUNNER, server.getPlayerList().getPlayers().getFirst().position());
        try {
            bot.setGameMode(GameType.SURVIVAL);
            ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("ender_eye"));
            RecipeHolder<?> recipe = server.getRecipeManager().byKey(key).orElseThrow(() -> new AssertionError("No ender eye recipe"));
            var inventory = bot.getInventory();
            inventory.clearContent();
            inventory.add(CardItems.tag(new ItemStack(Items.ENDER_PEARL, 4), WildcardIds.PEARL_FRENZY));
            inventory.add(new ItemStack(Items.BLAZE_POWDER, 4));

            StackedItemContents contents = new StackedItemContents();
            inventory.fillStackedContents(contents);
            check(!contents.canCraft(recipe.value(), null), "The recipe book does not count card pearls");
            bot.inventoryMenu.handlePlacement(false, false, recipe, level, inventory);
            for (int slot = 1; slot <= 4; slot++) {
                check(bot.inventoryMenu.getSlot(slot).getItem().isEmpty(), "The recipe book leaves the card pearls: grid slot " + slot);
            }
            check(inventory.countItem(Items.ENDER_PEARL) == 4, "The card pearls stay in the inventory");

            clearGrid(bot);
            inventory.add(new ItemStack(Items.ENDER_PEARL));
            contents = new StackedItemContents();
            inventory.fillStackedContents(contents);
            check(contents.canCraft(recipe.value(), null), "An ordinary pearl still counts");
            bot.inventoryMenu.handlePlacement(false, false, recipe, level, inventory);
            boolean placed = false;
            for (int slot = 1; slot <= 4; slot++) {
                ItemStack stack = bot.inventoryMenu.getSlot(slot).getItem();
                check(!CardItems.isCardItem(stack), "No card item in the grid: slot " + slot);
                placed |= stack.is(Items.ENDER_PEARL);
            }
            check(placed, "The recipe book moves the ordinary pearl");
        } finally {
            clearGrid(bot);
            TestBots.remove(server, bot);
            GameManager.getInstance().getTeamManager().clear();
        }
    }

    private static void clearGrid(ServerPlayer bot) {
        for (int slot = 1; slot <= 4; slot++) {
            bot.inventoryMenu.getSlot(slot).set(ItemStack.EMPTY);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
