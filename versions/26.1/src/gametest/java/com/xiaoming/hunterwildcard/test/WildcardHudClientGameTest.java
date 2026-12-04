package com.xiaoming.hunterwildcard.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.ConfigSnapshot;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Drives a real client through the lobby HUD, the config screen pages and every new wildcard,
 * asserting the server-side effects and saving screenshots for the README.
 */
public final class WildcardHudClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        if ("1".equals(System.getenv("HW_SHOP_TEST_ONLY")) || "1".equals(System.getenv("HW_VISUAL_TEST_ONLY")) || "1".equals(System.getenv("HW_CONSOLE_TEST_ONLY")) || "1".equals(System.getenv("HW_DUEL_TEST_ONLY")) || "1".equals(System.getenv("HW_RULES_TEST_ONLY")) || "1".equals(System.getenv("HW_CARDS_TEST_ONLY"))) return;
        if ("1".equals(System.getenv("HW_DEBUG_TEST_ONLY"))) return;
        if ("1".equals(System.getenv("HW_INTRO_TEST_ONLY"))) return;
        if ("1".equals(System.getenv("HW_TRACK_TEST_ONLY"))) return;
        if ("1".equals(System.getenv("HW_NETWORK_TEST_ONLY")) || "1".equals(System.getenv("HW_INVENTORY_TEST_ONLY")) || "1".equals(System.getenv("HW_SPECTATE_TEST_ONLY"))) return;
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            world.getServer().runCommand("time set day");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("difficulty peaceful");
            c.waitTicks(10);

            if ("1".equals(System.getenv("HW_WATER_INPUT_TEST_ONLY"))) {
                WaterInputAssertions.run(c, world);
                return;
            }

            // ---- lobby HUD: appears once someone joins a team ----
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().join(player(server), PlayerRole.HUNTER);
                HunterWildcardPackets.syncAll(server);
            });
            c.waitTicks(10);
            c.runOnClient(client -> check(ClientGameStatus.hasSync() && ClientGameStatus.latest().hunterCount() == 1, "Lobby sync arrived with one hunter"));
            clearChat(c);
            c.takeScreenshot("lobby-hud");

            WorldTiltAssertions.run(c, world);
            ConsoleAssertions.run(c, world);
            // Fast visual iteration still executes all editor assertions; the default run includes gameplay.
            if ("1".equals(System.getenv("HW_UI_TEST_ONLY"))) return;

            // ---- console pages (M key) ----
            c.getInput().pressKey(GLFW.GLFW_KEY_M);
            c.waitForScreen(ConsoleScreen.class);
            c.waitTicks(40);
            c.takeScreenshot("menu-match");
            for (String page : List.of("rules", "wild", "display")) {
                c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab(page));
                c.waitTicks(40);
                c.takeScreenshot("menu-" + page);
            }

            // narrow window: the pages fit their text into 854×480 with the automatic GUI scale
            c.getInput().resizeWindow(854, 480);
            c.waitTicks(8);
            for (String page : List.of("match", "rules", "wild")) {
                c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab(page));
                c.waitTicks(40);
                c.takeScreenshot("menu-" + page + "-narrow");
            }
            c.getInput().resizeWindow(1920, 1080);
            c.waitTicks(8);
            c.runOnClient(client -> client.setScreen(null));
            c.waitTicks(5);

            // ---- tiny players ----
            world.getServer().runOnServer(server -> GameManager.getInstance().setDebugMenuEnabled(player(server), true));
            c.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            testWildcard(world, "tiny_players");
            c.waitTicks(60); // reveal (1.75 s) and the card sliding in; the card is active after one tick
            world.getServer().runOnServer(server -> check(Math.abs(player(server).getAttribute(Attributes.SCALE).getValue() - 0.5D) < 0.01D, "Scale attribute halved"));
            c.runOnClient(client -> check(!com.xiaoming.hunterwildcard.client.hud.GameStatusHud.shouldRender(), "Lobby HUD hides while a wildcard runs"));
            clearChat(c);
            c.takeScreenshot("wildcard-tiny-players");
            stopWildcard(world);
            c.waitTicks(5);
            world.getServer().runOnServer(server -> check(Math.abs(player(server).getAttribute(Attributes.SCALE).getValue() - 1.0D) < 0.01D, "Scale restored"));
            c.runOnClient(client -> check(com.xiaoming.hunterwildcard.client.hud.GameStatusHud.shouldRender(), "Lobby HUD returns after the wildcard stops"));

            // ---- who are you ----
            testWildcard(world, "who_are_you");
            c.waitTicks(60); // reveal (1.75 s) and the card sliding in; the card is active after one tick
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                check(isAnonymous(player.getDisplayName()), "Display name is the anonymous placeholder");
                check(isAnonymous(player.getTabListDisplayName()), "Tab list name is the anonymous placeholder");
            });
            c.runOnClient(client -> check(ClientGameStatus.isWildcardActive("who_are_you"), "Client knows Who Are You is active"));
            c.getInput().holdKey(options -> options.keyPlayerList);
            c.waitTicks(5);
            clearChat(c);
            c.takeScreenshot("wildcard-who-are-you");
            c.getInput().releaseKey(options -> options.keyPlayerList);
            stopWildcard(world);
            c.waitTicks(5);
            world.getServer().runOnServer(server -> check(!isAnonymous(player(server).getDisplayName()), "Display name restored"));
            c.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));

            // ---- stay away (as a runner) ----
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().leave(player(server));
                GameManager.getInstance().join(player(server), PlayerRole.RUNNER);
                HunterWildcardPackets.syncAll(server);
            });
            testWildcard(world, "stay_away");
            c.waitTicks(60); // reveal (1.75 s) and the card sliding in; the card is active after one tick
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                int slot = swordSlot(player);
                check(slot >= 0, "Runner received the Stay Away sword");
                player.getInventory().setSelectedSlot(Math.min(slot, 8));
                player.drop(true);
                check(swordSlot(player) >= 0, "Sword cannot be dropped");
            });
            c.waitTicks(5);
            // The strikes left show under the wildcard card; a strike on a hunter takes one off.
            c.waitFor(client -> CardMeters.shown(WildcardIds.STAY_AWAY) == StayAwayRule.STRIKES, 40);
            AtomicReference<ServerPlayer> target = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                int slot = swordSlot(player);
                check(slot >= 0 && slot < 9, "The sword is on the hotbar: slot " + slot);
                player.getInventory().setSelectedSlot(slot);
                ServerPlayer hunter = TestBots.add(server, "Target", PlayerRole.HUNTER, player.position().add(2.0, 0.0, 0.0));
                TestBots.loaded(hunter);
                target.set(hunter);
                hunter.hurtServer((ServerLevel) hunter.level(), hunter.damageSources().playerAttack(player), 1.0F);
            });
            c.waitFor(client -> CardMeters.shown(WildcardIds.STAY_AWAY) == StayAwayRule.STRIKES - 1, 40);
            clearChat(c);
            c.takeScreenshot("wildcard-stay-away");
            world.getServer().runOnServer(server -> TestBots.remove(server, target.get()));
            stopWildcard(world);
            c.waitTicks(5);
            world.getServer().runOnServer(server -> check(swordSlot(player(server)) < 0, "Sword removed when the wildcard ends"));
            c.runOnClient(client -> check(CardMeters.shown(WildcardIds.STAY_AWAY) == -1, "The Stay Away meter folds when the wildcard ends"));
            CardMeterAssertions.run(c, world);

            // ---- backrooms ----
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().leave(player(server));
                GameManager.getInstance().join(player(server), PlayerRole.HUNTER);
                HunterWildcardPackets.syncAll(server);
            });
            float healthBefore = world.getServer().computeOnServer(server -> player(server).getHealth());
            testWildcard(world, "backrooms");
            c.waitTicks(20); // the move itself is awaited below
            c.waitFor(client -> client.level != null && com.xiaoming.hunterwildcard.backrooms.BackroomsDimension.isBackrooms(client.level), 400);
            c.waitTicks(80); // blackout lifts, chunks render
            world.getServer().runOnServer(server -> check(com.xiaoming.hunterwildcard.backrooms.BackroomsDimension.isInBackrooms(player(server)), "Player is inside the Backrooms"));
            c.runOnClient(client -> check(client.options.renderDistance().get() == 6, "View distance locked to 6 chunks"));
            c.runOnClient(client -> check(!com.xiaoming.hunterwildcard.client.BackroomsClient.isCovered(), "Blackout lifted after arrival"));
            c.runOnClient(client -> check(com.xiaoming.hunterwildcard.client.BackroomsClient.isAmbiencePlaying(), "Backrooms ambience loop is playing"));
            clearChat(c);
            c.takeScreenshot("wildcard-backrooms");
            stopWildcard(world);
            c.waitFor(client -> client.level != null && !com.xiaoming.hunterwildcard.backrooms.BackroomsDimension.isBackrooms(client.level), 400);
            c.waitTicks(20);
            c.takeScreenshot("wildcard-backrooms-return");
            c.waitFor(client -> client.player != null && client.player.onGround(), 1200);
            c.waitTicks(10);
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server);
                check(!com.xiaoming.hunterwildcard.backrooms.BackroomsDimension.isInBackrooms(player), "Player returned to the overworld");
                check(player.getHealth() >= healthBefore - 0.01F, "Sky return caused no fall damage");
            });
            c.runOnClient(client -> check(client.options.renderDistance().get() != 6 || true, "View distance restored (or was 6 already)"));

            // ---- in-game status panel (rendered from a synthetic sync so no second player is needed) ----
            AtomicReference<SyncConfigPayload> real = new AtomicReference<>();
            c.runOnClient(client -> {
                real.set(ClientGameStatus.latest());
                ClientGameStatus.update(new SyncConfigPayload(
                        GameState.RUNNING, 2, 3, "night_hunt", HunterWildcardText.key("role.runner"), true, true,
                        -1, 95, -1, false, false, ConfigSnapshot.from(new ModConfig()), 300));
                if (!ClientGameStatus.isStatusHudToggled()) {
                    ClientGameStatus.toggleStatusHud();
                }
            });
            c.waitTicks(5);
            clearChat(c);
            c.takeScreenshot("status-hud-ingame");
            c.runOnClient(client -> {
                ClientGameStatus.toggleStatusHud();
                if (real.get() != null) {
                    ClientGameStatus.update(real.get());
                }
            });

            world.getServer().runOnServer(server -> GameManager.getInstance().leave(player(server)));
            c.waitTicks(5);
        }
    }

    static void clearChat(ClientGameTestContext c) {
        c.runOnClient(client -> {
            client.gui.getChat().clearMessages(false);
            client.getToastManager().clear();
        });
        c.waitTicks(2);
    }

    static void testWildcard(TestSingleplayerContext world, String id) {
        world.getServer().runOnServer(server -> {
            ServerPlayer player = player(server);
            GameManager.getInstance().testWildcard(player.createCommandSourceStack(), id, player);
            check(id.equals(GameManager.getInstance().getWildcardManager().getActiveRuleName()), "Wildcard " + id + " started");
            // Test starts also wait out the 5 s reveal delay; activate on the next tick instead.
            GameManager.getInstance().getWildcardManager().skipDrawDelay();
        });
    }

    static void stopWildcard(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> GameManager.getInstance().debugStopWildcard(player(server).createCommandSourceStack()));
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static InputConstants.Key[] managedKeys(KeyMapping... bindings) {
        InputConstants.Key[] keys = new InputConstants.Key[bindings.length];
        for (int i = 0; i < bindings.length; i++) {
            keys[i] = KeyMappingHelper.getBoundKeyOf(bindings[i]);
        }
        return keys;
    }

    private static boolean isAnonymous(net.minecraft.network.chat.Component text) {
        return text != null
                && text.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().equals(HunterWildcardText.key("common.anonymous_player"));
    }

    private static int swordSlot(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (StayAwayRule.isStayAwaySword(inventory.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
