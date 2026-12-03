package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The latest {@link CardHintsPayload} on the client; the compass rail draws it. */
public final class CardHints {
    private static List<CardHintsPayload.Mark> marks = List.of();
    private static String task = "";

    private CardHints() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CardHintsPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    marks = payload.marks();
                    task = payload.task();
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            marks = List.of();
            task = "";
        });
    }

    public static List<CardHintsPayload.Mark> marks() {
        return marks;
    }

    public static String task() {
        return task;
    }
}
