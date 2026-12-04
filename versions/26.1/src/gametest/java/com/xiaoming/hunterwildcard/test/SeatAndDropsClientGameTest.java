package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.config.DeathDropMode;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.DeathDrops;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.MemberEntry;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Two requests after the 3 vs 3 playtest: the death drop mode "Partial" between Drop and Keep, and a held seat for a
 * player who loses the connection during a round.
 *
 * <p>Without a round: old files with the two keep switches read as the new modes, Partial drops half the slots that
 * hold an item (a fractional half drops one more slot by chance, so the expected share is exact), only the runners'
 * key items stay out of the draw, the hunters' compass never takes part, and the presets set all three modes. In a
 * round with stand-ins ({@link #round}): Partial deaths of a runner and a hunter; a runner who leaves right after a
 * hunter's hit dies once, credited to that hunter, and comes back dead to respawn with the kept items; a player who
 * leaves keeps side and lives and comes back to them; the held seat of a teammate shows in the console's line-up, on the
 * status card and as top-right cards; a side whose last players left loses only once the grace time is over.
 * Screenshots {@code seat-}.</p>
 */
public final class SeatAndDropsClientGameTest implements FabricClientGameTest {
    private static final List<Item> RUNNER_KEYS = List.of(Items.BLAZE_ROD, Items.BLAZE_POWDER, Items.ENDER_PEARL, Items.ENDER_EYE);
    private static final List<Item> FILLER = List.of(Items.DIRT, Items.COBBLESTONE, Items.OAK_LOG, Items.BREAD,
            Items.IRON_INGOT, Items.COAL, Items.ARROW, Items.BOW);
    private static final List<Item> HUNTER_ITEMS = List.of(Items.ENDER_PEARL, Items.DIRT, Items.BREAD, Items.COBBLESTONE);
    /** The test client's player, a hunter; looked up by id because a respawn moves the player to the end of the list. */
    private static UUID clientId;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_SEAT_TEST_ONLY")) {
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
            List<String> failures = new ArrayList<>();
            world.getServer().runOnServer(server -> {
                collect(failures, SeatAndDropsClientGameTest::migration);
                collect(failures, SeatAndDropsClientGameTest::partialCount);
                collect(failures, () -> candidates(server));
                collect(failures, SeatAndDropsClientGameTest::presets);
            });
            check(failures.isEmpty(), "Death drop checks failed: " + String.join(" | ", failures));
            setLanguage(c, "zh_cn");
            round(c, world);
        }
        setLanguage(c, "en_us");
    }

    /** Old files: the keep switch on reads as Keep and off as Drop; a file with the new field keeps it. */
    private static void migration() {
        ModConfig fresh = new ModConfig();
        check(fresh.getHunterDeathDrops() == DeathDropMode.DROP && fresh.getRunnerDeathDrops() == DeathDropMode.DROP,
                "Both sides drop their items by default");
        check(fresh.runnerDeathKeepItems.equals(List.of("minecraft:blaze_rod", "minecraft:blaze_powder",
                        "minecraft:ender_pearl", "minecraft:ender_eye")) && fresh.hunterDeathKeepItems.isEmpty(),
                "The runners keep the four key items, the hunters none: " + fresh.runnerDeathKeepItems + " / " + fresh.hunterDeathKeepItems);
        check(fresh.deathDropPartialPercent == 50 && fresh.reconnectGraceSeconds == 300,
                "Partial drops half, a seat is held five minutes");

        JsonObject old = JsonParser.parseString("{\"hunterDeathNoDrops\": true, \"runnerDeathNoDrops\": false}").getAsJsonObject();
        ModConfig migrated = new ModConfig();
        ModConfig.migrateDeathDrops(old, migrated);
        check(migrated.getHunterDeathDrops() == DeathDropMode.KEEP && migrated.getRunnerDeathDrops() == DeathDropMode.DROP,
                "The old keep switches read as Keep and Drop: " + migrated.hunterDeathDrops + " / " + migrated.runnerDeathDrops);

        JsonObject both = JsonParser.parseString("{\"hunterDeathNoDrops\": true, \"hunterDeathDrops\": \"PARTIAL\"}").getAsJsonObject();
        ModConfig current = new ModConfig();
        current.hunterDeathDrops = "PARTIAL";
        ModConfig.migrateDeathDrops(both, current);
        check(current.getHunterDeathDrops() == DeathDropMode.PARTIAL, "A file with the new field keeps it: " + current.hunterDeathDrops);

        ModConfig odd = new ModConfig();
        odd.runnerDeathDrops = "SOMETIMES";
        odd.validate();
        check("DROP".equals(odd.runnerDeathDrops), "An unknown mode reads as Drop: " + odd.runnerDeathDrops);
    }

    /** A whole half drops exactly; a fractional half drops one more slot by chance, so on average exactly half drops. */
    private static void partialCount() {
        RandomSource random = RandomSource.create(7);
        for (int i = 0; i < 50; i++) {
            check(DeathDrops.count(10, 50, random) == 5, "Half of 10 slots is always 5");
        }
        int trials = 4000;
        int total = 0;
        for (int i = 0; i < trials; i++) {
            int n = DeathDrops.count(9, 50, random);
            check(n == 4 || n == 5, "Half of 9 slots is 4 or 5: " + n);
            total += n;
        }
        double mean = total / (double) trials;
        check(Math.abs(mean - 4.5) < 0.06, "On average half of 9 slots drop: " + mean);
        check(DeathDrops.count(7, 100, random) == 7 && DeathDrops.count(7, 0, random) == 0 && DeathDrops.count(0, 50, random) == 0,
                "100 % drops every slot, 0 % none");
        List<Integer> slots = List.of(3, 5, 8, 13);
        Set<Integer> picked = DeathDrops.pick(slots, 50, random);
        check(picked.size() == 2 && slots.containsAll(picked), "Two of four slots are picked: " + picked);
    }

    /**
     * Which slots take part: every slot with an item, armour and offhand included, except a hunter's tracking compass;
     * for the runners also not the key items, for the hunters the ender pearl too.
     */
    private static void candidates(MinecraftServer server) {
        ServerPlayer holder = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), "DropHolder"),
                ClientInformation.createDefault());
        CompassTracker compasses = GameManager.getInstance().getCompassTracker();
        compasses.giveCompass(holder);
        Inventory inventory = holder.getInventory();
        inventory.add(new ItemStack(Items.ENDER_PEARL, 8));
        inventory.add(new ItemStack(Items.BLAZE_ROD, 2));
        inventory.add(new ItemStack(Items.DIRT, 5));
        holder.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        holder.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        ModConfig config = new ModConfig();
        Set<Item> runner = items(inventory, DeathDrops.candidates(inventory, config.runnerDeathKeepItems, compasses::isHunterCompass));
        Set<Item> hunter = items(inventory, DeathDrops.candidates(inventory, config.hunterDeathKeepItems, compasses::isHunterCompass));
        check(runner.equals(Set.of(Items.DIRT, Items.DIAMOND_HELMET, Items.SHIELD)),
                "A runner draws from everything but the key items and the compass: " + runner);
        check(hunter.equals(Set.of(Items.ENDER_PEARL, Items.BLAZE_ROD, Items.DIRT, Items.DIAMOND_HELMET, Items.SHIELD)),
                "A hunter's ender pearl is drawn too, the compass is not: " + hunter);
    }

    private static void presets() {
        ModConfig config = new ModConfig();
        RulePresets.setDrop(config, "runner", "PARTIAL");
        RulePresets.setDrop(config, "hunter", "KEEP");
        check(config.getRunnerDeathDrops() == DeathDropMode.PARTIAL && config.getHunterDeathDrops() == DeathDropMode.KEEP,
                "The rules page sets Partial and Keep: " + config.runnerDeathDrops + " / " + config.hunterDeathDrops);
        RulePresets.setDrop(config, "hunter", "DROP");
        check(config.getHunterDeathDrops() == DeathDropMode.DROP, "The rules page sets Drop: " + config.hunterDeathDrops);
    }

    /**
     * The test player hunts with a hunter stand-in; two runner stand-ins. Both sides use Partial with a short respawn
     * wait.
     */
    private static void round(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<UUID> runnerA = new AtomicReference<>();
        AtomicReference<UUID> runnerB = new AtomicReference<>();
        AtomicReference<UUID> hunterC = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.applyConfig(roundConfig());
            ServerPlayer me = server.getPlayerList().getPlayers().getFirst();
            clientId = me.getUUID();
            me.setGameMode(GameType.SURVIVAL);
            manager.join(me, PlayerRole.HUNTER);
            Vec3 at = me.position();
            runnerA.set(TestBots.add(server, "Runner_A", PlayerRole.RUNNER, at.add(8, 0, 0)).getUUID());
            runnerB.set(TestBots.add(server, "Runner_B", PlayerRole.RUNNER, at.add(-8, 0, 0)).getUUID());
            hunterC.set(TestBots.add(server, "Hunter_C", PlayerRole.HUNTER, at.add(0, 0, 8)).getUUID());
            manager.start(server.createCommandSourceStack());
        });
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.RUNNING, 200, "the round to run");

        runnerPartialDeath(c, world, runnerA.get());
        hunterPartialDeath(c, world, hunterC.get());
        leaveAfterHit(c, world, runnerB.get(), hunterC.get());
        leaveAndReturn(world, runnerA.get());
        heldSeatShown(c, world, hunterC.get());
        lastRunnersLeave(c, world, runnerA.get(), runnerB.get());

        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            ServerPlayer hunter = server.getPlayerList().getPlayer(hunterC.get());
            if (hunter != null) {
                TestBots.remove(server, hunter);
            }
            manager.leave(player(server));
        });
        c.waitTicks(5);
    }

    /** Ten slots that may be drawn and the four key items: five slots drop, the key items stay and come back. */
    private static void runnerPartialDeath(ClientGameTestContext c, TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = server.getPlayerList().getPlayer(id);
            Inventory inventory = runner.getInventory();
            inventory.clearContent();
            for (int i = 0; i < FILLER.size(); i++) {
                inventory.setItem(i, new ItemStack(FILLER.get(i)));
            }
            for (int i = 0; i < RUNNER_KEYS.size(); i++) {
                inventory.setItem(FILLER.size() + i, new ItemStack(RUNNER_KEYS.get(i), 3));
            }
            runner.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            runner.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            TestBots.loaded(runner);
            runner.kill(runner.level());
            check(runner.isDeadOrDying(), "Runner_A dies");
            List<ItemEntity> drops = drops(runner);
            check(drops.size() == 5, "Half of the ten drawable slots drop: " + names(drops));
            check(drops.stream().noneMatch(e -> RUNNER_KEYS.contains(e.getItem().getItem())), "No key item drops: " + names(drops));
            drops.forEach(ItemEntity::discard);
        });
        awaitRespawn(c, world, id, "Runner_A");
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = server.getPlayerList().getPlayer(id);
            for (Item key : RUNNER_KEYS) {
                check(runner.getInventory().countItem(key) == 3, "The key item " + key + " is back after the respawn");
            }
            int kept = 0;
            for (Item item : FILLER) {
                kept += runner.getInventory().countItem(item);
            }
            kept += runner.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0 : 1;
            kept += runner.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty() ? 0 : 1;
            check(kept == 5, "The five slots that did not drop are back: " + kept);
            check(GameManager.getInstance().getRespawnManager().livesFor(id) == 2, "The death cost a life");
            runner.getInventory().clearContent();
        });
    }

    /** The compass and four slots: two of the four drop, the ender pearl among those that may; the compass is given again. */
    private static void hunterPartialDeath(ClientGameTestContext c, TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = server.getPlayerList().getPlayer(id);
            CompassTracker compasses = GameManager.getInstance().getCompassTracker();
            Inventory inventory = hunter.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (!compasses.isHunterCompass(inventory.getItem(slot))) {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
            }
            check(compassCount(hunter) == 1, "The hunter has the tracking compass");
            for (Item item : HUNTER_ITEMS) {
                inventory.add(new ItemStack(item, 4));
            }
            TestBots.loaded(hunter);
            hunter.kill(hunter.level());
            List<ItemEntity> drops = drops(hunter);
            check(drops.size() == 2, "Two of the four slots drop: " + names(drops));
            check(drops.stream().noneMatch(e -> e.getItem().is(Items.COMPASS)), "The tracking compass does not drop: " + names(drops));
            drops.forEach(ItemEntity::discard);
        });
        awaitRespawn(c, world, id, "Hunter_C");
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = server.getPlayerList().getPlayer(id);
            check(compassCount(hunter) == 1, "The respawned hunter has one tracking compass: " + compassCount(hunter));
            long kept = HUNTER_ITEMS.stream().filter(item -> hunter.getInventory().countItem(item) == 4).count();
            check(kept == 2, "The two slots that did not drop are back: " + kept);
        });
    }

    /**
     * Runner_B is hit by Hunter_C and leaves at once: the death counts, for Hunter_C, and the side and the kept item stay.
     * Coming back dead, Runner_B respawns after the wait with the kept item.
     */
    private static void leaveAfterHit(ClientGameTestContext c, TestSingleplayerContext world, UUID id, UUID hunterId) {
        AtomicReference<GameProfile> profile = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = server.getPlayerList().getPlayer(id);
            ServerPlayer hunter = server.getPlayerList().getPlayer(hunterId);
            runner.getInventory().clearContent();
            runner.getInventory().setItem(0, new ItemStack(Items.DIRT, 3));
            runner.getInventory().setItem(1, new ItemStack(Items.BREAD, 2));
            TestBots.loaded(runner);
            runner.hurtServer(runner.level(), hunter.damageSources().playerAttack(hunter), 1.0F);
            check(manager.getRespawnManager().hitByHunterRecently(runner, manager.getConfig()), "The hit is recorded for Hunter_C");
            profile.set(runner.getGameProfile());
            Vec3 at = runner.position();
            TestBots.disconnect(runner);
            check(server.getPlayerList().getPlayer(id) == null, "Runner_B left");
            check(manager.getTeamManager().roleOf(id) == PlayerRole.RUNNER && manager.isSeatHeld(id), "Runner_B keeps the seat");
            check(manager.getRespawnManager().livesFor(id) == 2, "Leaving right after the hit cost a life: " + manager.getRespawnManager().livesFor(id));
            check(hunterId.equals(manager.getRespawnManager().lastKillerOf(id)), "The death is credited to Hunter_C");
            check(manager.getState() == GameState.RUNNING, "The round goes on");
            List<ItemEntity> drops = server.overworld().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(8));
            check(drops.size() == 1, "One of the two slots dropped where Runner_B left: " + names(drops));
            drops.forEach(ItemEntity::discard);
        });
        c.waitTicks(10);
        c.takeScreenshot("seat-left-after-hit");
        world.getServer().runOnServer(server -> {
            ServerPlayer back = TestBots.reconnect(server, profile.get());
            check(back.isDeadOrDying(), "Runner_B comes back dead, as they left");
            check(GameManager.getInstance().getTeamManager().roleOf(id) == PlayerRole.RUNNER && !GameManager.getInstance().isSeatHeld(id),
                    "Runner_B is back on the runners' side");
        });
        awaitRespawn(c, world, id, "Runner_B");
        world.getServer().runOnServer(server -> {
            ServerPlayer runner = server.getPlayerList().getPlayer(id);
            int kept = (runner.getInventory().countItem(Items.DIRT) == 3 ? 1 : 0) + (runner.getInventory().countItem(Items.BREAD) == 2 ? 1 : 0);
            check(kept == 1, "The slot kept from the death is back after the respawn: " + kept);
            check(GameManager.getInstance().getRespawnManager().livesFor(id) == 2, "No further life lost");
        });
    }

    /** Runner_A leaves alive and comes back: side and lives are as before and Runner_A counts as online again. */
    private static void leaveAndReturn(TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer runner = server.getPlayerList().getPlayer(id);
            GameProfile profile = runner.getGameProfile();
            TestBots.disconnect(runner);
            check(manager.getTeamManager().roleOf(id) == PlayerRole.RUNNER && manager.isSeatHeld(id), "Runner_A keeps the seat");
            check(manager.getTeamManager().getRunners(server).stream().noneMatch(p -> p.getUUID().equals(id)), "Runner_A is not online");
            check(manager.getRespawnManager().livesFor(id) == 2, "Leaving without a hit costs no life");
            ServerPlayer back = TestBots.reconnect(server, profile);
            check(back.isAlive() && !back.isSpectator(), "Runner_A comes back alive");
            check(manager.getTeamManager().isRunner(back) && !manager.isSeatHeld(id), "Runner_A is a runner again");
            check(manager.getRespawnManager().livesFor(id) == 2, "Runner_A has the same lives");
            check(manager.getTeamManager().getRunners(server).contains(back), "Runner_A counts as online");
        });
    }

    /**
     * Hunter_C, the test player's teammate, leaves: the line-up lists Hunter_C as held with the time left, the status
     * card adds a row for the seat, and a card tells everyone. Coming back takes the seat and lists Hunter_C as before.
     */
    private static void heldSeatShown(ClientGameTestContext c, TestSingleplayerContext world, UUID id) {
        AtomicReference<GameProfile> profile = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer hunter = server.getPlayerList().getPlayer(id);
            profile.set(hunter.getGameProfile());
            TestBots.disconnect(hunter);
            check(GameManager.getInstance().isSeatHeld(id), "Hunter_C keeps the seat");
        });
        c.waitTicks(30);
        c.runOnClient(client -> {
            MemberEntry entry = member("Hunter_C");
            check(entry != null && entry.state().endsWith("ui.member.seat_held"), "The line-up lists Hunter_C as held: " + entry);
            check(entry.respawnSeconds() > 290 && entry.respawnSeconds() <= 300, "The time left on the seat is sent: " + entry.respawnSeconds());
            check(entry.lives() != -2 && entry.role().endsWith("role.hunter"), "A teammate's held seat shows side and lives: " + entry);
            check(CombatFeed.titles().contains(I18n.get("hunterwildcard.hud.feedback.seat.held.title", "Hunter_C")),
                    "A card tells that Hunter_C lost the connection: " + CombatFeed.titles());
            String row = GameStatusHud.row(I18n.get("hunterwildcard.hud2.objective.seat_held"));
            check(row != null && row.startsWith("Hunter_C ") && row.matches(".* [0-9]+:[0-9]{2}"), "The status card counts the seat down: " + row);
            // The chat lines of the leaves and returns would cover the status card in the screenshot.
            client.gui.getChat().clearMessages(false);
        });
        c.waitTicks(2);
        c.takeScreenshot("seat-held-hud");
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(5);
        c.runOnClient(client -> {
            if (client.screen instanceof ConsoleScreen console) {
                console.showTab("match");
            }
        });
        c.waitTicks(40);
        c.takeScreenshot("seat-held-console");
        c.runOnClient(client -> client.setScreen(null));
        world.getServer().runOnServer(server -> {
            ServerPlayer back = TestBots.reconnect(server, profile.get());
            check(back.isAlive() && GameManager.getInstance().getTeamManager().isHunter(back) && !GameManager.getInstance().isSeatHeld(id),
                    "Hunter_C takes the seat back");
        });
        c.waitTicks(30);
        c.runOnClient(client -> {
            MemberEntry entry = member("Hunter_C");
            check(entry != null && entry.state().endsWith("ui.member.alive"), "Hunter_C is listed as alive again: " + entry);
            check(GameStatusHud.row(I18n.get("hunterwildcard.hud2.objective.seat_held")) == null, "The status card drops the seat row");
            check(CombatFeed.titles().contains(I18n.get("hunterwildcard.hud.feedback.seat.returned.title", "Hunter_C")),
                    "A card tells that Hunter_C is back: " + CombatFeed.titles());
        });
        c.takeScreenshot("seat-returned");
    }

    private static MemberEntry member(String name) {
        RoundDetailsPayload details = ClientGameStatus.details;
        if (details == null) {
            return null;
        }
        return details.members().stream().filter(e -> e.name().equals(name)).findFirst().orElse(null);
    }

    /** Both runners leave: the round goes on through the grace time and ends for the hunters only after it. */
    private static void lastRunnersLeave(ClientGameTestContext c, TestSingleplayerContext world, UUID a, UUID b) {
        AtomicInteger leftAt = new AtomicInteger();
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.getConfig().reconnectGraceSeconds = 3;
            TestBots.disconnect(server.getPlayerList().getPlayer(a));
            TestBots.disconnect(server.getPlayerList().getPlayer(b));
            leftAt.set(server.getTickCount());
            check(manager.getTeamManager().getRunners(server).isEmpty(), "No runner is online");
            check(manager.getState() == GameState.RUNNING, "The held seats keep the round going");
        });
        c.waitTicks(20);
        world.getServer().runOnServer(server -> check(GameManager.getInstance().getState() == GameState.RUNNING,
                "Within the grace time the round goes on"));
        c.takeScreenshot("seat-held");
        TestWait.untilServer(c, world, server -> GameManager.getInstance().getState() == GameState.ENDING, 200, "the hunters to win");
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            int waited = server.getTickCount() - leftAt.get();
            check(waited >= 3 * 20, "The round ended only after the grace time: " + waited + " ticks");
            check(manager.getTeamManager().roleOf(a) == null && manager.getTeamManager().roleOf(b) == null && !manager.isSeatHeld(a),
                    "The seats were given up");
        });
        c.waitTicks(10);
        c.takeScreenshot("seat-released");
    }

    private static ModConfig roundConfig() {
        ModConfig config = new ModConfig();
        config.preparingSeconds = 1;
        config.endingSeconds = 60;
        config.randomRespawnEnabled = false;
        config.hunterPrepareBoundaryEnabled = false;
        // No card comes by itself (nor a fight between the stand-ins, who see each other), and no stalemate duel or late game.
        config.encounterCards = false;
        config.wildcardPace = "CUSTOM";
        config.wildcardIntervalMode = "FIXED";
        config.wildcardIntervalSeconds = 3000;
        config.stalemateDuelSeconds = 0;
        config.lateGameMinutes = 0;
        config.runnerRespawnSeconds = 2;
        config.hunterRespawnSeconds = 2;
        config.hunterRespawnPenaltySeconds = 0;
        config.runnerDeathDrops = "PARTIAL";
        config.hunterDeathDrops = "PARTIAL";
        return config;
    }

    /** Waits until the player is back in the field after a death (the auto respawn, then the respawn wait). */
    private static void awaitRespawn(ClientGameTestContext c, TestSingleplayerContext world, UUID id, String name) {
        TestWait.untilServer(c, world, server -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            return player != null && player.isAlive() && !player.isSpectator()
                    && !GameManager.getInstance().getRespawnManager().isWaitingForRespawn(player);
        }, 200, name + " to respawn");
    }

    private static List<ItemEntity> drops(ServerPlayer player) {
        return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8));
    }

    private static List<String> names(List<ItemEntity> drops) {
        return drops.stream().map(e -> e.getItem().getItem().toString()).toList();
    }

    private static Set<Item> items(Inventory inventory, List<Integer> slots) {
        Set<Item> items = new HashSet<>();
        for (int slot : slots) {
            items.add(inventory.getItem(slot).getItem());
        }
        return items;
    }

    private static int compassCount(ServerPlayer player) {
        CompassTracker compasses = GameManager.getInstance().getCompassTracker();
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (compasses.isHunterCompass(player.getInventory().getItem(slot))) {
                count++;
            }
        }
        return count;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayer(clientId);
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

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
