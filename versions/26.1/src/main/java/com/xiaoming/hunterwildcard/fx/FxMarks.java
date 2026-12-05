package com.xiaoming.hunterwildcard.fx;

import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

/**
 * Entities a card currently marks, for clients to draw on them: a fused item, a player in Last Stand, a glowing player
 * with the reason they glow.
 *
 * <p>Marks are short and refreshed by the card while it applies them, like the cards' status effects: whatever a
 * missed cleanup leaves behind runs out by itself. Clients get the whole set of their dimension when a mark appears or
 * ends and once a second.</p>
 */
public final class FxMarks {
    private static final int SYNC_TICKS = 20;
    private static final int BOMB_COLOR = 0xE0242A;
    private static final int RAGE_COLOR = 0xE0242A;
    private static final Map<Key, Entry> MARKS = new LinkedHashMap<>();
    private static long now;
    private static boolean dirty;
    /** The last set sent was empty: nothing to send again until a mark appears. */
    private static boolean sentEmpty = true;

    private FxMarks() {
    }

    /** One mark; {@code label} tells apart the reasons one player glows for (empty for the other kinds). */
    private record Key(ResourceKey<Level> dimension, int entityId, int kind, String label) {
    }

    private static final class Entry {
        long until;
        int total;
        int color;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(FxMarks::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear());
    }

    /** A thrown item that explodes in {@code fuseLeft} ticks out of {@code fuseTotal}. */
    public static void bomb(ItemEntity item, int fuseLeft, int fuseTotal) {
        put(item, FxMarksPayload.BOMB, fuseLeft, fuseTotal, BOMB_COLOR, "");
    }

    /** A player in Last Stand (hitting harder), for the next {@code ticks}. */
    public static void rage(ServerPlayer player, int ticks) {
        put(player, FxMarksPayload.RAGE, ticks, 0, RAGE_COLOR, "");
    }

    /** A glowing player, labelled with the translation key of the reason, for the next {@code ticks}. */
    public static void tag(ServerPlayer player, String reasonKey, int ticks) {
        put(player, FxMarksPayload.TAG, ticks, 0, WorldFx.sideColor(player), reasonKey);
    }

    /** Removes every mark of {@code kind} on {@code entity} (for a glowing player, all the reasons). */
    public static void remove(Entity entity, int kind) {
        ResourceKey<Level> dimension = entity.level().dimension();
        int id = entity.getId();
        if (MARKS.keySet().removeIf(key -> key.kind() == kind && key.entityId() == id && key.dimension() == dimension)) {
            dirty = true;
        }
    }

    static void clear() {
        MARKS.clear();
        now = 0;
        dirty = false;
        sentEmpty = true;
    }

    private static void put(Entity entity, int kind, int ticks, int total, int color, String label) {
        Key key = new Key(entity.level().dimension(), entity.getId(), kind, label);
        Entry entry = MARKS.get(key);
        if (entry == null) {
            entry = new Entry();
            MARKS.put(key, entry);
            dirty = true;
        } else if (entry.color != color || entry.total != total) {
            dirty = true;
        }
        entry.until = now + Math.max(1, ticks);
        entry.total = total;
        entry.color = color;
    }

    private static void tick(MinecraftServer server) {
        now++;
        for (Iterator<Entry> it = MARKS.values().iterator(); it.hasNext(); ) {
            if (it.next().until <= now) {
                it.remove();
                dirty = true;
            }
        }
        if (MARKS.isEmpty() && sentEmpty) {
            dirty = false;
            return;
        }
        if (dirty || now % SYNC_TICKS == 0) {
            send(server);
            dirty = false;
            sentEmpty = MARKS.isEmpty();
        }
    }

    private static void send(MinecraftServer server) {
        Map<ResourceKey<Level>, List<FxMarksPayload.Mark>> byDimension = new HashMap<>();
        for (Map.Entry<Key, Entry> mark : MARKS.entrySet()) {
            Key key = mark.getKey();
            Entry entry = mark.getValue();
            byDimension.computeIfAbsent(key.dimension(), ignored -> new ArrayList<>()).add(new FxMarksPayload.Mark(
                    key.entityId(), key.kind(), (int) (entry.until - now), entry.total, entry.color, key.label()));
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(player, FxMarksPayload.TYPE)) {
                continue;
            }
            ResourceKey<Level> dimension = player.level().dimension();
            ServerPlayNetworking.send(player, new FxMarksPayload(dimension.identifier().toString(),
                    List.copyOf(byDimension.getOrDefault(dimension, List.of()))));
        }
    }
}
