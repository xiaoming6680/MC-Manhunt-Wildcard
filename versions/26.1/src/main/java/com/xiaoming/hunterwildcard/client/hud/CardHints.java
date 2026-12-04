package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * The latest {@link CardHintsPayload} on the client; the compass rail draws it and {@link CardEdges} reads the marks
 * about this player. The card resends its hints regularly, so only a change of the marks counts as new: an exposure
 * scan, a rally point that moved.
 */
public final class CardHints {
    private static List<CardHintsPayload.Mark> marks = List.of();
    private static String task = "";
    /** HUD clock time the marks last changed. */
    private static long changedAt = -100_000L;

    private CardHints() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CardHintsPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            marks = List.of();
            task = "";
            changedAt = -100_000L;
        });
    }

    static void accept(CardHintsPayload payload) {
        if (!payload.marks().equals(marks)) {
            changedAt = Ui.now();
        }
        marks = payload.marks();
        task = payload.task();
    }

    public static List<CardHintsPayload.Mark> marks() {
        return marks;
    }

    public static String task() {
        return task;
    }

    /** HUD clock time the marks last changed. */
    public static long changedAt() {
        return changedAt;
    }

    /** The first mark of this kind, or null. */
    public static CardHintsPayload.Mark first(int kind) {
        for (CardHintsPayload.Mark mark : marks) {
            if (mark.kind() == kind) {
                return mark;
            }
        }
        return null;
    }
}
