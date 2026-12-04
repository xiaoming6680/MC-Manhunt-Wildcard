package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.network.EncounterPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import java.util.List;
import net.minecraft.util.Util;

/**
 * The fight an encounter card is played for, as the server last reported it ({@link EncounterPayload}). The calm fuse
 * counts down locally between the reports, which come twice a second for members.
 */
public final class EncounterClient {
    private static EncounterPayload state = new EncounterPayload(0, "", false, 0, 0, List.of(), List.of(),
            EncounterPayload.STOPPED);
    /** Client time of the last report, to count the fuse down between reports. */
    private static long reportedAt;
    /** The fight the receiver last became a member of, and when, for the reveal. */
    private static int joinedSerial = -1;
    private static long joinedAt = -100_000L;
    /** The last fight that ended for this player as a member, why, and when; for the closing stamp. */
    private static String endedCard = "";
    private static int endedWhy;
    private static long endedAt = -100_000L;

    private EncounterClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(EncounterPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /** Takes a report of the fight from the server; the tests play a fight on the HUD through it too. */
    public static void accept(EncounterPayload payload) {
        long now = Util.getMillis();
        EncounterPayload before = state;
        if (payload.running() && payload.member() && (payload.serial() != joinedSerial || !before.member())) {
            joinedSerial = payload.serial();
            joinedAt = now;
        }
        if (before.running() && before.member() && (!payload.running() || !payload.member())) {
            endedCard = before.card();
            endedWhy = payload.running() ? EncounterPayload.APART : payload.ended();
            endedAt = now;
        }
        state = payload;
        reportedAt = now;
    }

    public static void reset() {
        state = new EncounterPayload(0, "", false, 0, 0, List.of(), List.of(), EncounterPayload.STOPPED);
        joinedSerial = -1;
        joinedAt = -100_000L;
        endedCard = "";
        endedAt = -100_000L;
    }

    public static EncounterPayload state() {
        return state;
    }

    /** The card of the fight this player is in, or empty. */
    public static String memberCard() {
        return state.running() && state.member() ? state.card() : "";
    }

    /** Calm ticks left, counted down since the last report. */
    public static float calmTicks() {
        return Math.max(0.0F, state.calmTicks() - (Util.getMillis() - reportedAt) / 50.0F);
    }

    /** True for a player whose profile name is among the fight's members. */
    public static boolean isMember(String profileName) {
        return state.running() && (state.hunters().contains(profileName) || state.runners().contains(profileName));
    }

    public static long joinedAt() {
        return joinedAt;
    }

    public static String endedCard() {
        return endedCard;
    }

    public static int endedWhy() {
        return endedWhy;
    }

    public static long endedAt() {
        return endedAt;
    }
}
