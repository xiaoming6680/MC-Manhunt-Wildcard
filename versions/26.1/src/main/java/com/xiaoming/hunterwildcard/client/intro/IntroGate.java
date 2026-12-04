package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * Opens the tutorial the first time this device enters a world whose server runs the mod.
 *
 * <p>After joining it waits until the world has been drawn (every chunk section built, at most ten seconds) and has
 * stayed on screen with no other screen open for half a second, and until the server's first status has arrived (at
 * most five seconds). The tutorial pauses a singleplayer world, chunk loading included, so opening it any earlier
 * would leave the world half loaded behind it. A player who is already in a running round, or in its
 * preparation, is not interrupted: the tutorial waits until the round is over. On a server without the mod nothing
 * happens, and the tutorial stays due for the next world. The flag lives in {@link DisplayPreferences#introSeen} and
 * is set when the tutorial closes in any way.</p>
 */
public final class IntroGate {
    /** Ticks with the world on screen and no screen open before the tutorial opens. */
    private static final int SETTLE_TICKS = 10;
    /** Longest wait for the server's first status (or its channel list) after joining. */
    private static final int WAIT_TICKS = 100;
    /** Longest wait for the world to be drawn; a client that keeps building sections opens the tutorial anyway. */
    private static final int WORLD_TICKS = 200;

    private static boolean pending;
    private static int settled;
    private static int waited;

    private IntroGate() {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            pending = !DisplayPreferences.get.introSeen;
            settled = 0;
            waited = 0;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> pending = false);
        ClientTickEvents.END_CLIENT_TICK.register(IntroGate::tick);
    }

    private static void tick(Minecraft client) {
        if (!pending || client.player == null || client.level == null) {
            return;
        }
        if (client.screen != null) {
            settled = 0;
            return;
        }
        waited++;
        if (!ClientPlayNetworking.canSend(HunterWildcardPackets.C2S_REQUEST_CONFIG)) {
            // The server's channel list arrives right after joining; without the mod's channels by then, give up.
            if (waited > WAIT_TICKS) {
                pending = false;
            }
            return;
        }
        if (!client.levelRenderer.hasRenderedAllSections() && waited < WORLD_TICKS) {
            settled = 0;
            return;
        }
        if (++settled < SETTLE_TICKS) {
            return;
        }
        SyncConfigPayload sync = ClientGameStatus.latest();
        if (sync == null && waited < WAIT_TICKS) {
            return;
        }
        if (sync != null && sync.playerInTeam()
                && (sync.gameState() == GameState.RUNNING || sync.gameState() == GameState.PREPARING)) {
            return;
        }
        pending = false;
        client.setScreen(new IntroScreen());
    }

    /** The console's Display page: watch the tutorial again. */
    public static void replay() {
        Minecraft.getInstance().setScreen(new IntroScreen());
    }
}
