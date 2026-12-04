package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.network.TeamMarksPayload;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * The latest {@link TeamMarksPayload} on the client: the compass rail draws the teammates and portals, and the
 * teammates glow in their side's colour while {@link DisplayPreferences#teammateGlow} is on. The list comes from the
 * server, so it is empty outside a round and during "Who are you?".
 */
public final class TeamMarks {
    private static List<TeamMarksPayload.Mate> mates = List.of();
    private static List<TeamMarksPayload.Portal> portals = List.of();
    private static Set<String> mateNames = Set.of();

    private TeamMarks() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(TeamMarksPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> accept(TeamMarksPayload.EMPTY));
    }

    /** Takes a packet as if it had arrived; public for the tests. */
    public static void accept(TeamMarksPayload payload) {
        mates = payload.mates();
        portals = payload.portals();
        Set<String> names = new HashSet<>();
        for (TeamMarksPayload.Mate mate : mates) {
            names.add(mate.name());
        }
        mateNames = Set.copyOf(names);
    }

    public static List<TeamMarksPayload.Mate> mates() {
        return mates;
    }

    public static List<TeamMarksPayload.Portal> portals() {
        return portals;
    }

    /** True when {@code entity} is a teammate that should glow for this client. */
    public static boolean glows(Entity entity) {
        return DisplayPreferences.get.teammateGlow && entity instanceof Player other && other != Minecraft.getInstance().player
                && mateNames.contains(other.getScoreboardName());
    }
}
