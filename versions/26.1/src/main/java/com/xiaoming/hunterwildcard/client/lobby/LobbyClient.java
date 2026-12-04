package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.MusicDirector.Scene;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The client's side of the lobby: the state the server last sent, when the lobby screen pops up, and the music from
 * the lobby to the hunters' release.
 *
 * <p>The screen pops up when a lobby opens and again when its countdown starts, over the console, the shop or the
 * pause menu; over anything else (chat, an inventory) it waits until that screen closes, and a line on the HUD says
 * how to get back to the lobby. The first lobby screen after the lobby opened plays the entrance ({@link LobbyEntrance}).
 * A member who closes the lobby screen keeps it closed until the countdown starts. When the round starts, an open
 * lobby screen shows the start and closes itself.</p>
 *
 * <p>Music: the lobby cues {@link Scene#LOBBY}, the countdown {@link Scene#LOBBY_COUNTDOWN}. When the round starts the
 * countdown music runs on for {@value #COUNTDOWN_TAIL_MS} ms; then it fades, or for a hunter waiting out the
 * preparation it turns into {@link Scene#HUNTER_WAIT}, which ends about a bar before the hunters are let go.</p>
 */
public final class LobbyClient {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "lobby_hint");
    static final String STARTED = HunterWildcardText.spec("msg.lobby.closed.started");
    private static final long COUNTDOWN_TAIL_MS = 2_000L;
    /** The hunters' music ends this long before their release, so its four-beat fade finishes about then. */
    private static final double HUNTER_WAIT_LEAD_SECONDS = 1.4;

    private static LobbyStatePayload state;
    private static boolean wantsScreen;
    /** The lobby opened and its screen has not shown yet: the first lobby screen plays the entrance. */
    private static boolean entrancePending;
    private static long tailUntil = -1L;
    private static boolean hunterWait;
    /** The hunters' music already ran in this preparation; it does not start again after it ended. */
    private static boolean hunterWaitDone;

    private LobbyClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LobbyStatePayload.TYPE, (payload, context) ->
                context.client().execute(() -> receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(LobbyClient::tick);
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, HUD_ID, LobbyClient::hud);
    }

    /** Whether a lobby is open on the server. */
    public static boolean isOpen() {
        return state != null;
    }

    /** The open lobby, or null. */
    public static LobbyStatePayload state() {
        return state;
    }

    /** Leaving a server: no lobby, no lobby music. */
    public static void reset() {
        state = null;
        wantsScreen = false;
        entrancePending = false;
        tailUntil = -1L;
        hunterWait = false;
        hunterWaitDone = false;
        MusicDirector.end(Scene.LOBBY, Scene.LOBBY_COUNTDOWN, Scene.HUNTER_WAIT);
    }

    /** The member closed the lobby screen themselves: it stays closed until the countdown starts. */
    static void dismiss() {
        wantsScreen = false;
    }

    /** Whether this lobby screen is the first since the lobby opened, so it plays the entrance; asks only once. */
    static boolean takeEntrance() {
        boolean pending = entrancePending;
        entrancePending = false;
        return pending;
    }

    /** Opens the lobby screen (the panel key while a lobby is open). */
    public static void reopen(Minecraft client) {
        if (state != null && client.player != null) {
            client.setScreen(new LobbyScreen());
        }
    }

    static void receive(LobbyStatePayload next) {
        Minecraft client = Minecraft.getInstance();
        LobbyStatePayload prev = state;
        if (!next.open()) {
            state = null;
            wantsScreen = false;
            entrancePending = false;
            boolean started = STARTED.equals(next.reason());
            if (client.screen instanceof LobbyScreen screen) {
                if (started) {
                    screen.go();
                } else {
                    client.setScreen(null);
                }
            }
            if (started) {
                tailUntil = Util.getMillis() + COUNTDOWN_TAIL_MS;
            } else {
                MusicDirector.end(Scene.LOBBY, Scene.LOBBY_COUNTDOWN);
            }
            return;
        }
        state = next;
        tailUntil = -1L;
        boolean counting = next.countdown() >= 0;
        boolean wasCounting = prev != null && prev.countdown() >= 0;
        if (prev == null || counting && !wasCounting) {
            wantsScreen = true;
        }
        if (prev == null) {
            entrancePending = true;
        }
        MusicDirector.cue(counting ? Scene.LOBBY_COUNTDOWN : Scene.LOBBY);
        if (client.screen instanceof LobbyScreen screen) {
            screen.update(prev, next);
        } else if (wantsScreen) {
            show(client);
        }
    }

    /** Pops the lobby up unless the player is in the middle of something else. */
    private static void show(Minecraft client) {
        if (client.player == null || client.level == null) {
            return;
        }
        Screen open = client.screen;
        if (open == null || open instanceof ConsoleScreen || open instanceof ShopScreen || open instanceof PauseScreen) {
            client.setScreen(new LobbyScreen());
            wantsScreen = false;
        }
    }

    private static void tick(Minecraft client) {
        if (state != null && wantsScreen && client.screen == null) {
            show(client);
        }
        if (tailUntil >= 0 && Util.getMillis() >= tailUntil) {
            tailUntil = -1L;
            MusicDirector.end(Scene.LOBBY_COUNTDOWN);
        }
        hunterMusic();
    }

    /** The quiet loop while a hunter waits out the preparation; not while the countdown music still runs on. */
    private static void hunterMusic() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        boolean preparing = sync != null && sync.gameState() == GameState.PREPARING;
        if (!preparing) {
            hunterWaitDone = false;
        }
        boolean waiting = preparing && "hunter".equals(ConsoleScreen.role())
                && sync.phaseRemainingSeconds() - (Util.getMillis() - ClientGameStatus.receivedAt) / 1000.0 > HUNTER_WAIT_LEAD_SECONDS;
        if (hunterWait && !waiting) {
            hunterWait = false;
            hunterWaitDone = true;
            MusicDirector.end(Scene.HUNTER_WAIT);
        } else if (!hunterWait && waiting && !hunterWaitDone && state == null && tailUntil < 0) {
            hunterWait = true;
            MusicDirector.cue(Scene.HUNTER_WAIT);
        }
    }

    /** One line at the top of the HUD while a lobby is open and its screen is not. */
    private static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (state == null || client.screen instanceof LobbyScreen || client.options.hideGui) {
            return;
        }
        Font font = client.font;
        String key = state.countdown() >= 0 ? "lobby.hud.countdown" : "lobby.hud";
        String line = Ui.fit(font, ConsoleScreen.tr(key, HunterWildcardKeyBindings.panelKeyName()), g.guiWidth() - 24);
        int w = font.width(line) + 14;
        int x = (g.guiWidth() - w) / 2;
        Ui.plate(g, x, 4, w, 13, Ui.alpha(Ui.INK, 0.9F), 3);
        Ui.fill(g, x, 6, x + 2, 15, state.countdown() >= 0 ? Ui.MAG : Ui.LIME);
        Ui.text(g, font, line, x + 8, 7, Ui.PAPER, false);
    }
}
