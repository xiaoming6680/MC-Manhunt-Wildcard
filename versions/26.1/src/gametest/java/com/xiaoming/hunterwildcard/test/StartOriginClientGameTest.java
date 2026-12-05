package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.lobby.LobbyClient;
import com.xiaoming.hunterwildcard.client.render.BoundaryFenceClient;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.lobby.LobbyManager;
import com.xiaoming.hunterwildcard.lobby.LobbyStep;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload.Kind;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The start of a round ({@code HW_START_TEST_ONLY=1} runs only this): every participant is moved to the start point and
 * loses their items, starts with a new player's hunger bar, and the hunters share one preparation fence around the start
 * point.
 *
 * <p>The test client and stand-in players ({@link TestBots}) take part, each holding items in the backpack, the armour
 * slots and the offhand, the client also in the crafting grid and on the cursor, and each one item in the ender chest;
 * each also has less food and more saturation than a new player.
 * Checked:</p>
 * <ul>
 * <li>{@code /hw start} by a player standing on the ground: everyone stands on that exact spot facing the initiator's
 * way, with nothing left but the ender chest and with food 20 and saturation 5; both hunters' boundaries lie around that spot and the client draws one
 * fence; a hunter who joins during the countdown far away is pulled into the same fence; the hunters' tracking compass
 * arrives when the countdown ends, after the clearing;</li>
 * <li>{@code /hw start} by a player flying above a platform: the start point is the platform below them;</li>
 * <li>{@code /hw start} from the server console: the start point is the ground at the world spawn; a runner sees one
 * standing fence, also after the hunter whose fence arrived first leaves;</li>
 * <li>the lobby: when the countdown runs out the round starts where the host stands.</li>
 * </ul>
 */
public final class StartOriginClientGameTest implements FabricClientGameTest {
    private static final int RADIUS = 12;
    private static final String[] BOTS = {"HunterTwo", "LateHunter", "RunnerOne", "RunnerTwo", "HunterOne", "LobbyRunner"};

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_START_TEST_ONLY")) {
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
            TestServerContext server = world.getServer();
            server.runCommand("time set 6000");
            server.runCommand("weather clear");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamerule advance_time false");
            ModConfig saved = server.computeOnServer(s -> {
                ModConfig copy = new ModConfig();
                copy.copyFrom(GameManager.getInstance().getConfig());
                return copy;
            });
            try {
                playerStart(c, world);
                airborneStart(c, world);
                consoleStart(c, world);
                lobbyStart(c, world);
            } finally {
                server.runOnServer(s -> {
                    LobbyManager.getInstance().cancel(s);
                    endRound(s);
                    GameManager.getInstance().applyConfig(saved);
                    GameManager.getInstance().saveConfig();
                });
                c.runOnClient(client -> client.setScreen(null));
                c.waitTicks(5);
            }
        }
    }

    // ---------------------------------------------------------------- /hw start by a player on the ground

    private static void playerStart(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Vec3> origin = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            useConfig(10);
            ServerPlayer player = player(server);
            BlockPos feet = pad(server.overworld(), player.blockPosition());
            // Off the block centre, so the check sees the exact spot rather than a block snapped to.
            face(player, feet.getX() + 0.3, feet.getY(), feet.getZ() + 0.7, 37.0F, 12.0F);
            GameManager.getInstance().join(player, PlayerRole.HUNTER);
            TestBots.add(server, "HunterTwo", PlayerRole.HUNTER, player.position().add(40, 0, 0));
            TestBots.add(server, "RunnerOne", PlayerRole.RUNNER, player.position().add(0, 0, -30));
            TestBots.add(server, "RunnerTwo", PlayerRole.RUNNER, player.position().add(25, 8, 25));
        });
        c.waitTicks(10);
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            check(player.onGround(), "The initiator stands on the ground before the start");
            for (ServerPlayer participant : participants(server)) {
                stock(participant);
            }
            origin.set(player.position());
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "hw start");
            check(GameManager.getInstance().getState() == GameState.PREPARING, "The round waits in preparation");
            for (ServerPlayer participant : participants(server)) {
                checkAt(participant, server.overworld(), origin.get(), 37.0F);
                checkCleared(participant);
            }
        });
        c.waitTicks(20);
        c.runOnClient(client -> {
            List<HunterWildcardPackets.PrepareBoundary> fences = BoundaryFenceClient.standing();
            check(fences.size() == 2, "Both hunters have a boundary: " + fences.size());
            for (HunterWildcardPackets.PrepareBoundary fence : fences) {
                checkCentre(fence, origin.get());
            }
            List<HunterWildcardPackets.PrepareBoundary> drawn = BoundaryFenceClient.drawn();
            check(drawn.size() == 1, "The client draws one fence: " + drawn.size());
            check(drawn.getFirst().owner().equals(client.player.getUUID()), "A hunter's own boundary is the one drawn");
        });
        world.getServer().runOnServer(server -> face(player(server), origin.get().x, origin.get().y + 14,
                origin.get().z, 37.0F, 50.0F));
        c.waitTicks(10);
        c.takeScreenshot("start-player-fence");
        world.getServer().runOnServer(server -> face(player(server), origin.get().x, origin.get().y, origin.get().z, 37.0F, 12.0F));

        // A hunter who joins during the countdown, far from the start point, is held by the same fence.
        world.getServer().runOnServer(server ->
                TestBots.add(server, "LateHunter", PlayerRole.HUNTER, origin.get().add(60, 0, 0)));
        c.waitTicks(25);
        world.getServer().runOnServer(server -> {
            ServerPlayer late = bot(server, "LateHunter");
            check(horizontal(late.position(), origin.get()) <= RADIUS, "The late hunter is pulled into the shared fence: "
                    + late.position());
        });
        c.runOnClient(client -> {
            List<HunterWildcardPackets.PrepareBoundary> fences = BoundaryFenceClient.standing();
            check(fences.size() == 3, "The late hunter has a boundary too: " + fences.size());
            for (HunterWildcardPackets.PrepareBoundary fence : fences) {
                checkCentre(fence, origin.get());
            }
            check(BoundaryFenceClient.drawn().size() == 1, "Still one fence after a hunter joined");
        });

        // The tracking compass comes when the countdown ends, after the clearing, and stays.
        TestWait.untilServer(c, world, s -> GameManager.getInstance().getState() == GameState.RUNNING, 260, "the round to run");
        world.getServer().runOnServer(server -> {
            GameManager game = GameManager.getInstance();
            for (ServerPlayer participant : participants(server)) {
                boolean compass = hasHunterCompass(participant);
                boolean hunter = game.getTeamManager().getRole(participant) == PlayerRole.HUNTER;
                check(compass == hunter, participant.getScoreboardName() + " has a tracking compass: " + compass);
            }
            endRound(server);
        });
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- /hw start by a player in the air

    private static void airborneStart(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<BlockPos> landing = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            useConfig(300);
            ServerLevel level = server.overworld();
            ServerPlayer player = player(server);
            // A stone platform with open air above it; the initiator flies 12 blocks over it.
            BlockPos column = player.blockPosition().offset(8, 0, 8);
            int top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).getY() + 6;
            for (BlockPos pos : BlockPos.betweenClosed(column.offset(-1, 0, -1).atY(top), column.offset(1, 0, 1).atY(top + 20))) {
                level.setBlockAndUpdate(pos, pos.getY() == top ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            landing.set(column.atY(top + 1));
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            face(player, column.getX() + 0.2, top + 13.3, column.getZ() + 0.8, -120.0F, 5.0F);
            GameManager.getInstance().join(player, PlayerRole.HUNTER);
            TestBots.add(server, "RunnerOne", PlayerRole.RUNNER, player.position().add(0, -10, 30));
        });
        c.waitTicks(10);
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            check(!player.onGround(), "The initiator is in the air before the start");
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "hw start");
            check(GameManager.getInstance().getState() == GameState.PREPARING, "The round waits in preparation");
            Vec3 expected = Vec3.atBottomCenterOf(landing.get());
            for (ServerPlayer participant : participants(server)) {
                checkAt(participant, server.overworld(), expected, -120.0F);
            }
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
            endRound(server);
        });
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- /hw start from the console

    private static void consoleStart(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Vec3> origin = new AtomicReference<>();
        AtomicReference<java.util.UUID> second = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            useConfig(300);
            ServerPlayer player = player(server);
            BlockPos feet = pad(server.overworld(), player.blockPosition().offset(30, 0, -20));
            face(player, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 90.0F, 0.0F);
            GameManager.getInstance().join(player, PlayerRole.RUNNER);
            TestBots.add(server, "HunterOne", PlayerRole.HUNTER, player.position().add(50, 0, 0));
        });
        c.waitTicks(10);
        world.getServer().runOnServer(server -> {
            for (ServerPlayer participant : participants(server)) {
                stock(participant);
            }
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "hw start");
            check(GameManager.getInstance().getState() == GameState.PREPARING, "The round waits in preparation");
            ServerLevel overworld = server.overworld();
            BlockPos spawn = overworld.getRespawnData().pos();
            Vec3 at = player(server).position();
            check(Mth.floor(at.x) == spawn.getX() && Mth.floor(at.z) == spawn.getZ(),
                    "A console start uses the world spawn's column: " + at + " for spawn " + spawn);
            check(SafeSpots.isSafeStanding(overworld, BlockPos.containing(at)), "The spawn start point is safe ground: " + at);
            for (ServerPlayer participant : participants(server)) {
                checkAt(participant, overworld, at, overworld.getRespawnData().yaw());
                checkCleared(participant);
            }
            origin.set(at);
        });
        c.waitTicks(20);
        c.runOnClient(client -> {
            List<HunterWildcardPackets.PrepareBoundary> drawn = BoundaryFenceClient.drawn();
            check(drawn.size() == 1, "A runner sees one fence: " + drawn.size());
            checkCentre(drawn.getFirst(), origin.get());
        });
        // Everyone shares one spot, so the camera is lifted out of the hunter beside it to see the fence.
        world.getServer().runOnServer(server -> face(player(server), origin.get().x, origin.get().y + 14,
                origin.get().z, 0.0F, 50.0F));
        c.waitTicks(10);
        c.takeScreenshot("start-console-spawn");
        world.getServer().runOnServer(server -> face(player(server), origin.get().x, origin.get().y, origin.get().z, 0.0F, 0.0F));

        // A second hunter joins (their boundary arrives after the first one's), then the first hunter leaves: the runner
        // must still see the fence standing, not the leaving hunter's copy sinking in front of it.
        world.getServer().runOnServer(server ->
                second.set(TestBots.add(server, "HunterTwo", PlayerRole.HUNTER, origin.get().add(40, 0, 0)).getUUID()));
        c.waitTicks(25);
        c.runOnClient(client -> check(BoundaryFenceClient.standing().size() == 2, "Both hunters have a boundary"));
        world.getServer().runOnServer(server -> {
            ServerPlayer first = bot(server, "HunterOne");
            TestBots.remove(server, first);
            GameManager.getInstance().getTeamManager().remove(first.getUUID());
        });
        String verdict = null;
        for (int i = 0; i < 60 && verdict == null; i++) {
            c.waitTick();
            verdict = c.computeOnClient(client -> {
                if (BoundaryFenceClient.standing().size() != 1) {
                    return null;
                }
                List<HunterWildcardPackets.PrepareBoundary> drawn = BoundaryFenceClient.drawn();
                if (drawn.size() != 1) {
                    return "fences drawn after a hunter left: " + drawn.size();
                }
                return drawn.getFirst().owner().equals(second.get()) ? "" : "the leaving hunter's fence is drawn instead of the standing one";
            });
        }
        check(verdict != null, "The first hunter's boundary was never taken down");
        check(verdict.isEmpty(), verdict);
        world.getServer().runOnServer(StartOriginClientGameTest::endRound);
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- the lobby

    private static void lobbyStart(ClientGameTestContext c, TestSingleplayerContext world) {
        AtomicReference<Vec3> origin = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            useConfig(300);
            ServerPlayer player = player(server);
            BlockPos feet = pad(server.overworld(), player.blockPosition().offset(-24, 0, 18));
            face(player, feet.getX() + 0.6, feet.getY(), feet.getZ() + 0.25, 75.0F, 10.0F);
            GameManager game = GameManager.getInstance();
            game.setSide(player, PlayerRole.HUNTER);
            TestBots.add(server, "LobbyRunner", PlayerRole.RUNNER, player.position().add(0, 0, 45));
        });
        c.waitTicks(10);
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            check(player.onGround(), "The host stands on the ground before the start");
            LobbyManager lobby = LobbyManager.getInstance();
            check(lobby.open(player) == null, "The lobby opens");
            for (int i = 0; i < LobbyStep.READY.ordinal(); i++) {
                lobby.act(player, new LobbyActionPayload(Kind.STEP, 1));
            }
            for (ServerPlayer participant : participants(server)) {
                stock(participant);
            }
            origin.set(player.position());
            lobby.act(player, new LobbyActionPayload(Kind.START));
        });
        TestWait.untilServer(c, world, s -> GameManager.getInstance().getState() == GameState.PREPARING, 120,
                "the lobby countdown to start the round");
        world.getServer().runOnServer(server -> {
            for (ServerPlayer participant : participants(server)) {
                checkAt(participant, server.overworld(), origin.get(), 75.0F);
                checkCleared(participant);
            }
        });
        c.waitTicks(10);
        c.runOnClient(client -> check(!LobbyClient.isOpen(), "The lobby closes when the round starts"));
        world.getServer().runOnServer(StartOriginClientGameTest::endRound);
        c.waitTicks(5);
    }

    // ---------------------------------------------------------------- helpers

    private static void useConfig(int preparingSeconds) {
        ModConfig config = new ModConfig();
        config.preparingSeconds = preparingSeconds;
        config.hunterPrepareBoundaryEnabled = true;
        config.hunterPrepareBoundaryRadius = RADIUS;
        config.randomRespawnEnabled = false;
        WildcardIds.ALL.forEach(id -> config.setWildcardEnabled(id, false));
        GameManager.getInstance().applyConfig(config);
    }

    /** Stops the round, sends the stand-ins away and takes the test client off its side. */
    private static void endRound(MinecraftServer server) {
        GameManager game = GameManager.getInstance();
        if (game.getState() != GameState.WAITING) {
            game.stop(server.createCommandSourceStack());
            HunterWildcardPackets.syncAll(server);
        }
        for (ServerPlayer bot : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (List.of(BOTS).contains(bot.getScoreboardName())) {
                TestBots.remove(server, bot);
                game.getTeamManager().remove(bot.getUUID());
            }
        }
        game.getTeamManager().remove(player(server).getUUID());
        player(server).setGameMode(GameType.SURVIVAL);
    }

    /**
     * Ground for a test spot: a 3 by 3 stone pad replacing the surface of {@code column}, with three blocks of air above.
     * Returns the block the feet go in.
     */
    private static BlockPos pad(ServerLevel level, BlockPos column) {
        level.getChunk(column.getX() >> 4, column.getZ() >> 4);
        BlockPos feet = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
            level.setBlockAndUpdate(pos, pos.getY() < feet.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        return feet;
    }

    /**
     * Items everywhere the clearing must reach, and one in the ender chest that it leaves alone; and a hunger bar that
     * is not a new player's: less food and more saturation.
     */
    private static void stock(ServerPlayer player) {
        player.getFoodData().setFoodLevel(9);
        player.getFoodData().setSaturation(9.0F);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
        player.getInventory().setItem(20, new ItemStack(Items.DIRT, 32));
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.OAK_LOG, 2));
        player.containerMenu.setCarried(new ItemStack(Items.EMERALD, 3));
        player.getEnderChestInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
    }

    private static void checkCleared(ServerPlayer player) {
        String who = player.getScoreboardName();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            check(player.getInventory().getItem(slot).isEmpty(), who + ": inventory slot " + slot + " is cleared");
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            check(player.getItemBySlot(slot).isEmpty(), who + ": " + slot + " is cleared");
        }
        check(player.inventoryMenu.getCraftSlots().isEmpty(), who + ": the crafting grid is cleared");
        check(player.containerMenu.getCarried().isEmpty(), who + ": the item on the cursor is cleared");
        ItemStack ender = player.getEnderChestInventory().getItem(0);
        check(ender.is(Items.GOLD_INGOT) && ender.getCount() == 5, who + ": the ender chest is left alone");
        FoodData food = player.getFoodData();
        check(food.getFoodLevel() == 20 && food.getSaturationLevel() == 5.0F, who + ": the hunger bar is a new player's: food "
                + food.getFoodLevel() + ", saturation " + food.getSaturationLevel());
    }

    private static void checkAt(ServerPlayer player, ServerLevel level, Vec3 at, float yaw) {
        String who = player.getScoreboardName();
        check(player.level() == level, who + " is in " + level.dimension().identifier());
        check(player.position().distanceTo(at) < 0.01, who + " stands on the start point " + at + ": " + player.position());
        check(Math.abs(Mth.wrapDegrees(player.getYRot() - yaw)) < 0.5F, who + " faces the initiator's way: " + player.getYRot());
    }

    private static void checkCentre(HunterWildcardPackets.PrepareBoundary fence, Vec3 at) {
        check(fence.radius() == RADIUS, "The fence has the boundary radius: " + fence.radius());
        check(Math.abs(fence.x() - at.x) < 0.01 && Math.abs(fence.y() - at.y) < 0.01 && Math.abs(fence.z() - at.z) < 0.01,
                "The fence of " + fence.owner() + " is centred on the start point " + at + ": " + fence.x() + ", "
                        + fence.y() + ", " + fence.z());
    }

    private static boolean hasHunterCompass(ServerPlayer player) {
        var tracker = GameManager.getInstance().getCompassTracker();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (tracker.isHunterCompass(player.getInventory().getItem(slot))) {
                return true;
            }
        }
        return false;
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
    }

    /** Teleports with an explicit view: setting the rotation on the server alone never reaches the client. */
    private static void face(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(player.level(), x, y, z, Set.of(), yaw, pitch, false);
    }

    private static List<ServerPlayer> participants(MinecraftServer server) {
        return GameManager.getInstance().getTeamManager().getParticipants(server);
    }

    private static ServerPlayer bot(MinecraftServer server, String name) {
        return server.getPlayerList().getPlayers().stream().filter(p -> p.getScoreboardName().equals(name)).findFirst()
                .orElseThrow();
    }

    /** The test client: every online player who is not a stand-in. */
    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !List.of(BOTS).contains(p.getScoreboardName()))
                .findFirst().orElseThrow();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
