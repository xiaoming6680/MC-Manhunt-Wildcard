package com.xiaoming.hunterwildcard.test;

import com.mojang.authlib.GameProfile;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import java.util.UUID;

final class AdvancementResetAssertions {
    static void run(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            var player = server.getPlayerList().getPlayers().getFirst();
            var tracker = player.getAdvancements();
            AdvancementHolder completed = server.getAdvancements().get(Identifier.withDefaultNamespace("story/mine_stone"));
            AdvancementHolder partial = server.getAdvancements().get(Identifier.withDefaultNamespace("adventure/adventuring_time"));
            check(completed != null && partial != null, "Vanilla test advancements are loaded");
            grantProgress(tracker, completed, partial);

            // Rejected start: no teams yet, so existing player progress must be untouched.
            manager.start(server.createCommandSourceStack());
            check(manager.getState() == GameState.WAITING && tracker.getOrStartProgress(completed).isDone(),
                    "A rejected start must not erase advancements");

            for (int round = 0; round < 2; round++) {
                // Leave the connected player unassigned: all online players includes spectators.
                for (PlayerRole role : PlayerRole.values()) {
                    var member = new ServerPlayer(server, server.overworld(),
                            new GameProfile(UUID.randomUUID(), "Test" + role.name()), ClientInformation.createDefault());
                    manager.getTeamManager().join(member, role);
                }
                manager.start(server.createCommandSourceStack());
                check(manager.getState() == GameState.PREPARING, "Successful start enters preparation");
                check(manager.getTeamManager().getRole(player) == null, "Test player is an unassigned spectator");
                for (AdvancementHolder advancement : server.getAdvancements().getAllAdvancements()) {
                    check(!tracker.getOrStartProgress(advancement).hasProgress(), "Progress survived round start: " + advancement.id());
                }

                // New progress can be earned again; another start command in this round must not clear it.
                grantProgress(tracker, completed, partial);
                manager.start(server.createCommandSourceStack());
                check(tracker.getOrStartProgress(completed).isDone() && tracker.getOrStartProgress(partial).hasProgress(),
                        "Duplicate start during preparation must not reset new progress");
                manager.stop(server.createCommandSourceStack());
            }
        });
    }

    /**
     * Advancements pay points only once the round is on, so the round's start clears them again: Stone Age completed
     * during the preparation pays nothing, is cleared when the countdown ends, and pays when completed again.
     */
    static void runningStart(ClientGameTestContext context, TestSingleplayerContext world) {
        int[] paid = new int[1];
        ServerPlayer[] hunter = new ServerPlayer[1];
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            manager.stop(server.createCommandSourceStack());
            ModConfig config = new ModConfig();
            config.preparingSeconds = 1;
            config.hunterPrepareBoundaryEnabled = false;
            // The stand-in hunter stands right beside the runner: no fight may start by sight and hand out a card's items.
            config.encounterCards = false;
            manager.applyConfig(config);
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            manager.join(player, PlayerRole.RUNNER);
            // An online hunter, or the round ends at once for want of hunters.
            hunter[0] = TestBots.add(server, "TestHUNTER", PlayerRole.HUNTER, player.position());
            manager.start(server.createCommandSourceStack());
            check(manager.getState() == GameState.PREPARING, "The round enters preparation");
            paid[0] = manager.getPointsManager().points(player.getUUID());
            AdvancementHolder stone = stone(server);
            complete(player.getAdvancements(), stone);
            check(manager.getPointsManager().points(player.getUUID()) == paid[0],
                    "An advancement completed during the preparation pays no points");
        });
        context.waitTicks(40);
        world.getServer().runOnServer(server -> {
            GameManager manager = GameManager.getInstance();
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            check(manager.getState() == GameState.RUNNING, "The round is on: " + manager.getState());
            AdvancementHolder stone = stone(server);
            check(!player.getAdvancements().getOrStartProgress(stone).hasProgress(),
                    "Advancements from the preparation are cleared when the round begins");
            complete(player.getAdvancements(), stone);
            check(manager.getPointsManager().points(player.getUUID()) > paid[0],
                    "Stone Age completed again during the round pays points");
            manager.stop(server.createCommandSourceStack());
            TestBots.remove(server, hunter[0]);
        });
    }

    private static AdvancementHolder stone(net.minecraft.server.MinecraftServer server) {
        AdvancementHolder stone = server.getAdvancements().get(Identifier.withDefaultNamespace("story/mine_stone"));
        check(stone != null, "Stone Age is loaded");
        return stone;
    }

    private static void complete(PlayerAdvancements tracker, AdvancementHolder advancement) {
        for (String criterion : advancement.value().criteria().keySet()) tracker.award(advancement, criterion);
        check(tracker.getOrStartProgress(advancement).isDone(), "Advancement was completed: " + advancement.id());
    }

    private static void grantProgress(PlayerAdvancements tracker, AdvancementHolder completed, AdvancementHolder partial) {
        for (String criterion : completed.value().criteria().keySet()) tracker.award(completed, criterion);
        // Use a biome other than the one where this test world spawns, and leave the other criteria unfinished.
        tracker.award(partial, "minecraft:badlands");
        check(tracker.getOrStartProgress(completed).isDone(), "Complete advancement was granted");
        check(tracker.getOrStartProgress(partial).hasProgress() && !tracker.getOrStartProgress(partial).isDone(), "Partial progress was granted");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
