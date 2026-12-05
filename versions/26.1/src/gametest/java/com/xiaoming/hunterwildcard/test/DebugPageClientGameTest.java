package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.BackroomsClient;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.DebugPreviews;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.KillFlash;
import com.xiaoming.hunterwildcard.client.hud.MomentBanner;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.render.BoundaryFenceClient;
import com.xiaoming.hunterwildcard.client.render.WorldFxClient;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import org.lwjgl.glfw.GLFW;

/**
 * The debug page ({@code HW_DEBUG_TEST_ONLY=1} runs only this): every category is screenshotted, the category bar and
 * the preview buttons are clicked like a player would, and each preview is checked to start on this client and to be
 * taken down again: the screen effects, the HUD parts, the world effects with the third-person view they borrow, and
 * the sounds, whose list must match {@code sounds.json}. The wildcard list carries the duel, which belongs to neither
 * deck, and its button reaches the server. A console closed on the debug page opens there again.
 */
public final class DebugPageClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_DEBUG_TEST_ONLY")) {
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
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().join(player(server), PlayerRole.RUNNER);
                GameManager.getInstance().setDebugMenuEnabled(player(server), true);
                HunterWildcardPackets.sendSync(player(server));
            });
            setLanguage(c, "zh_cn");
            c.waitFor(client -> ClientGameStatus.latest() != null && ClientGameStatus.latest().debugPageEnabled(), 200);

            wrapFillsChineseLines(c);
            pages(c);
            duel(c);
            sounds(c);
            screenEffects(c);
            hud(c);
            worldEffects(c);

            // Leave the console on another page, so later tests open it as usual.
            c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
            c.waitTicks(5);
            c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab("match"));
            c.waitTicks(5);
            c.runOnClient(client -> client.setScreen(null));
            world.getServer().runOnServer(server -> {
                GameManager.getInstance().setDebugMenuEnabled(player(server), false);
                GameManager.getInstance().leave(player(server));
            });
            c.waitTicks(5);
            setLanguage(c, "en_us");
        }
    }

    /** Every category as the bar switches to it, with the hint of each and the wildcards grouped by side. */
    private static void pages(ClientGameTestContext c) {
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(3);
        c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab("debug"));
        c.waitTicks(40);
        c.takeScreenshot("debug-wild");
        aboveFooter(c, "the wildcard buttons", WildcardIds.ALL.stream().map(id -> "debug:test:" + id).toList());
        for (String category : List.of("screen", "hud", "world", "sound")) {
            click(c, "debug:cat:" + category);
            c.waitTicks(3);
            c.takeScreenshot("debug-" + category + "-entering");
            c.waitTicks(30);
            c.takeScreenshot("debug-" + category);
        }
        aboveFooter(c, "the sound buttons", DebugPreviews.sounds().stream().map(id -> "debug:sound:" + id).toList());
        // The HUD list is the longest: scrolled to its end, the last preview is shown and can be clicked.
        click(c, "debug:cat:hud");
        c.waitTicks(20);
        scrollList(c);
        c.takeScreenshot("debug-hud-scrolled");
        require(c, "the last HUD preview is shown after scrolling", client -> hitRect(client, "debug:fx:death") != null);
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(3);
    }

    /**
     * The duel is on the wildcard list, in the neutral group, and its button starts it on the server. With the tester the
     * only player and a runner, there is no pair to send to the arena: the duel says so and ends without one.
     */
    private static void duel(ClientGameTestContext c) {
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(3);
        c.runOnClient(client -> ((ConsoleScreen) client.screen).showTab("debug"));
        c.waitTicks(5);
        // The page opens on the category it was left on.
        click(c, "debug:cat:wild");
        c.waitTicks(20);
        // The duel closes the neutral group, below the first screen of the list.
        scrollList(c);
        c.takeScreenshot("debug-wild-scrolled");
        click(c, "debug:test:" + WildcardIds.DUEL);
        c.waitFor(client -> {
            HunterWildcardPackets.SyncConfigPayload s = ClientGameStatus.latest();
            return s != null && s.activeWildcardRunning() && WildcardIds.DUEL.equals(s.activeWildcard());
        }, 40);
        c.takeScreenshot("debug-wild-duel");
        c.waitFor(client -> !ClientGameStatus.latest().activeWildcardRunning(), 200);
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(3);
    }

    /**
     * Chinese lines are filled before they break: a space before a number (as in 「10 秒」) is no reason to end a line
     * early, which left a line of the HUD list two thirds full. Each preview description and category hint, wrapped
     * at a range of widths, has every line but its last short of the width by less than two characters and a digit.
     */
    private static void wrapFillsChineseLines(ClientGameTestContext c) {
        c.runOnClient(client -> {
            Font font = client.font;
            int slack = font.width("格格0");
            List<String> cut = new ArrayList<>();
            for (Resource resource : client.getResourceManager().getResourceStack(
                    Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "lang/zh_cn.json"))) {
                JsonObject json;
                try (Reader reader = resource.openAsReader()) {
                    json = JsonParser.parseReader(reader).getAsJsonObject();
                } catch (IOException e) {
                    throw new AssertionError("zh_cn.json is readable", e);
                }
                for (String key : json.keySet()) {
                    if (!key.matches("hunterwildcard\\.console\\.debug\\.(fx\\.\\w+\\.desc|hint\\.\\w+)")) {
                        continue;
                    }
                    String text = json.get(key).getAsString();
                    for (int max = 120; max <= 320; max += 10) {
                        List<String> lines = Ui.wrap(font, text, max, 20);
                        for (int i = 0; i < lines.size() - 1; i++) {
                            if (font.width(lines.get(i)) <= max - slack) {
                                cut.add(key + " at " + max + ": " + lines.get(i) + " / " + lines.get(i + 1));
                            }
                        }
                    }
                }
            }
            if (!cut.isEmpty()) {
                throw new AssertionError(cut.size() + " Chinese lines end early, e.g. " + cut.subList(0, Math.min(5, cut.size())));
            }
        });
    }

    /** Every button of the list that is shown ends above the footer with the ESC and TAB hints, as on the other pages. */
    private static void aboveFooter(ClientGameTestContext c, String what, List<String> ids) {
        require(c, what + " end above the footer", client -> {
            int bottom = client.getWindow().getGuiScaledHeight() - 32;
            boolean shown = false;
            for (String id : ids) {
                int[] r = hitRect(client, id);
                if (r != null) {
                    shown = true;
                    if (r[3] > bottom) {
                        return false;
                    }
                }
            }
            return shown;
        });
    }

    /** The page lists every sound of sounds.json, each is registered, and a sound plays with the console open. */
    private static void sounds(ClientGameTestContext c) {
        c.runOnClient(client -> {
            Set<String> listed = new HashSet<>(DebugPreviews.sounds());
            Set<String> declared = new HashSet<>();
            for (Resource resource : client.getResourceManager().getResourceStack(
                    Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "sounds.json"))) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    declared.addAll(json.keySet());
                } catch (IOException e) {
                    throw new AssertionError("sounds.json is readable", e);
                }
            }
            if (!listed.equals(declared) || listed.size() != DebugPreviews.sounds().size()) {
                throw new AssertionError("Debug page sounds " + DebugPreviews.sounds() + " match sounds.json " + declared);
            }
            for (String id : listed) {
                if (client.getSoundManager().getSoundEvent(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, id)) == null) {
                    throw new AssertionError("Sound " + id + " is registered");
                }
            }
        });
        openDebug(c, "sound");
        click(c, "debug:sound:ui.confirm");
        c.waitTicks(5);
        require(c, "a sound plays with the console open", client -> client.screen instanceof ConsoleScreen);
        click(c, "debug:stopSounds");
        c.waitTicks(2);
        c.runOnClient(client -> client.setScreen(null));
        c.waitTicks(3);
    }

    private static void screenEffects(ClientGameTestContext c) {
        long killBefore = c.computeOnClient(client -> Ui.now());
        preview(c, "screen", "kill");
        c.waitTicks(3);
        c.takeScreenshot("debug-fx-kill");
        require(c, "the kill flash preview started", client -> KillFlash.startedAt() >= killBefore);
        c.waitTicks(30);

        preview(c, "screen", "backrooms");
        c.waitTicks(6);
        c.takeScreenshot("debug-fx-backrooms-sink");
        c.waitFor(client -> BackroomsClient.isCovered(), 40);
        c.waitTicks(66);
        c.takeScreenshot("debug-fx-backrooms-cover");
        c.waitFor(client -> !BackroomsClient.isCovered(), 100);
        c.waitTicks(2);
        c.takeScreenshot("debug-fx-backrooms-arrive");
        c.waitTicks(20);
    }

    private static void hud(ClientGameTestContext c) {
        preview(c, "hud", "reveal");
        c.waitTicks(40);
        c.takeScreenshot("debug-fx-reveal");
        c.waitTicks(120);

        preview(c, "hud", "card");
        c.waitTicks(30);
        c.takeScreenshot("debug-fx-card");
        require(c, "the card preview shows the card and its meters", client -> WildcardDrawOverlay.isIntroExpanded()
                && CardMeters.shown(WildcardIds.WORLD_TILT) == HunterWildcardPackets.COUNTDOWN_NEXT
                && CardMeters.shown(WildcardIds.SHADOW_STEP) == 2);
        c.waitTicks(180);
        require(c, "the card preview folds again", client -> !WildcardDrawOverlay.isIntroExpanded()
                && CardMeters.shown(WildcardIds.WORLD_TILT) == -1 && CardMeters.shown(WildcardIds.BLOOD_RAGE) == -1);

        preview(c, "hud", "versus");
        c.waitTicks(20);
        c.takeScreenshot("debug-fx-versus");
        c.waitTicks(61);
        c.takeScreenshot("debug-fx-slam");
        c.waitTicks(20);

        preview(c, "hud", "runners_win");
        c.waitTicks(30);
        c.takeScreenshot("debug-fx-runners-win");
        preview(c, "hud", "hunters_win");
        c.waitTicks(30);
        c.takeScreenshot("debug-fx-hunters-win");
        c.waitTicks(100);

        // The turning points of a round queue up one after another: the first is screenshotted, the rest are cleared.
        preview(c, "hud", "moments");
        c.waitFor(client -> RoundMoments.LATE_GAME.equals(MomentBanner.showing()), 200);
        c.waitTicks(20);
        c.takeScreenshot("debug-fx-moments");
        require(c, "the other turning points wait their turn", client -> MomentBanner.waiting() == RoundMoments.KINDS.size() - 1);
        c.runOnClient(client -> GameHud.reset());

        int feed = c.computeOnClient(client -> CombatFeed.queuedCount());
        preview(c, "hud", "kill_feed");
        preview(c, "hud", "notice");
        require(c, "the kill card and the notice joined the feed", client -> CombatFeed.queuedCount() >= feed + 2);
        c.waitTicks(15);
        c.takeScreenshot("debug-fx-feed");

        preview(c, "hud", "death");
        require(c, "the respawn band is up", client -> DeathWaitOverlay.isVisible());
        c.waitTicks(20);
        c.takeScreenshot("debug-fx-death");
        c.waitTicks(90);
        require(c, "the respawn band ends", client -> !DeathWaitOverlay.isVisible());
        c.waitTicks(20);
    }

    private static void worldEffects(ClientGameTestContext c) {
        for (String id : List.of("blink_drop", "blink_step")) {
            preview(c, "world", id);
            require(c, "both ends of the " + id + " teleport are drawn", client -> WorldFxClient.burstCount() >= 2);
            c.waitTicks(5);
            c.takeScreenshot("debug-fx-" + id.replace('_', '-'));
            c.waitTicks(30);
        }

        preview(c, "world", "bomb");
        require(c, "the bomb is on the player, seen from behind", client -> WorldFxClient.markCount(FxMarksPayload.BOMB) == 1
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
        c.waitTicks(40);
        c.takeScreenshot("debug-fx-bomb");
        c.waitTicks(80);
        require(c, "the bomb mark ends and the camera returns", client -> WorldFxClient.markCount(FxMarksPayload.BOMB) == 0
                && client.options.getCameraType() == CameraType.FIRST_PERSON);

        preview(c, "world", "rage");
        require(c, "the aura is on the player", client -> WorldFxClient.markCount(FxMarksPayload.RAGE) == 1);
        c.waitTicks(20);
        c.takeScreenshot("debug-fx-rage");
        preview(c, "world", "tag");
        require(c, "two glow reasons replace the aura", client -> WorldFxClient.markCount(FxMarksPayload.TAG) == 2
                && WorldFxClient.markCount(FxMarksPayload.RAGE) == 0);
        c.waitTicks(20);
        c.takeScreenshot("debug-fx-tag");
        c.waitTicks(160);
        require(c, "the glow reasons end and the camera returns", client -> WorldFxClient.markCount(FxMarksPayload.TAG) == 0
                && client.options.getCameraType() == CameraType.FIRST_PERSON);

        preview(c, "world", "fence");
        require(c, "the player's fence stands", client -> BoundaryFenceClient.standing().size() == 1
                && BoundaryFenceClient.standing().getFirst().owner().equals(client.player.getUUID()));
        c.waitTicks(30);
        c.takeScreenshot("debug-fx-fence");
        c.waitTicks(185);
        require(c, "the fence sinks again", client -> BoundaryFenceClient.standing().isEmpty());
        require(c, "no preview step is left waiting", client -> DebugPreviews.pending() == 0);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Opens the console, which must come up on the debug page (the last one was closed there), on {@code category}, and
     * presses the preview's button, scrolling down to it when the list is longer than the page; the console closes.
     */
    private static void preview(ClientGameTestContext c, String category, String id) {
        openDebug(c, category);
        String button = "debug:fx:" + id;
        if (c.computeOnClient(client -> hitRect(client, button)) == null) {
            scrollList(c);
        }
        click(c, button);
        c.waitTicks(1);
        require(c, "the " + id + " preview closes the console", client -> client.screen == null);
    }

    private static void openDebug(ClientGameTestContext c, String category) {
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(12);
        require(c, "the console opens on the debug page again", client -> hitRect(client, "debug:cat:wild") != null);
        click(c, "debug:cat:" + category);
        c.waitTicks(20);
    }

    /** Scrolls the list of the debug page to its end. */
    private static void scrollList(ClientGameTestContext c) {
        double[] at = c.computeOnClient(client -> {
            double k = client.getWindow().getGuiScale();
            return new double[] {client.getWindow().getGuiScaledWidth() * 0.6 * k, client.getWindow().getGuiScaledHeight() * 0.7 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(1);
        c.getInput().scroll(-20);
        c.waitTicks(15);
    }

    /** Moves the mouse onto the hit box {@code id} of the open console and clicks it. */
    private static void click(ClientGameTestContext c, String id) {
        double[] at = c.computeOnClient(client -> {
            int[] r = hitRect(client, id);
            if (r == null) {
                throw new AssertionError("The debug page shows " + id);
            }
            double k = client.getWindow().getGuiScale();
            return new double[] {(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(2);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(1);
    }

    private static int[] hitRect(Minecraft client, String id) {
        return client.screen instanceof ConsoleScreen screen ? screen.hitRect(id) : null;
    }

    private static void require(ClientGameTestContext c, String what, Predicate<Minecraft> check) {
        if (!c.computeOnClient(check::test)) {
            throw new AssertionError("Debug page: " + what);
        }
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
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
}
