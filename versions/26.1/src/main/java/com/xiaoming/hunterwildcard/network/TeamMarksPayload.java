package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * What one player's compass rail shows of the player's own side: where each teammate is, and the portals the side has
 * used or opened. Each packet replaces the previous one; an empty packet clears both.
 */
public record TeamMarksPayload(List<Mate> mates, List<Portal> portals) implements CustomPacketPayload {
    /** A nether portal a member of the side went through (both ends are listed). */
    public static final int NETHER = 0;
    /** An end portal a member of the side opened or went through. */
    public static final int END = 1;
    private static final int MAX_MATES = 32;
    private static final int MAX_PORTALS = 32;

    public static final Type<TeamMarksPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/team_marks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeamMarksPayload> CODEC =
            StreamCodec.ofMember(TeamMarksPayload::write, TeamMarksPayload::read);
    public static final TeamMarksPayload EMPTY = new TeamMarksPayload(List.of(), List.of());

    /** A teammate: the player name (for the face) and the block the teammate stands on. */
    public record Mate(String name, String dimension, int x, int y, int z) {
    }

    /** A portal block of the side, in one dimension. */
    public record Portal(int kind, String dimension, int x, int y, int z) {
    }

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    public static void send(ServerPlayer player, List<Mate> mates, List<Portal> portals) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new TeamMarksPayload(List.copyOf(mates), List.copyOf(portals)));
        }
    }

    public static void clear(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, EMPTY);
        }
    }

    private void write(RegistryFriendlyByteBuf buf) {
        int mateCount = Math.min(MAX_MATES, mates.size());
        buf.writeVarInt(mateCount);
        for (int i = 0; i < mateCount; i++) {
            Mate mate = mates.get(i);
            buf.writeUtf(mate.name(), 64);
            buf.writeUtf(mate.dimension(), 256);
            buf.writeInt(mate.x());
            buf.writeInt(mate.y());
            buf.writeInt(mate.z());
        }
        // The newest portals are the ones that matter; older ones go first when there are too many.
        int skip = Math.max(0, portals.size() - MAX_PORTALS);
        buf.writeVarInt(portals.size() - skip);
        for (int i = skip; i < portals.size(); i++) {
            Portal portal = portals.get(i);
            buf.writeVarInt(portal.kind());
            buf.writeUtf(portal.dimension(), 256);
            buf.writeInt(portal.x());
            buf.writeInt(portal.y());
            buf.writeInt(portal.z());
        }
    }

    private static TeamMarksPayload read(RegistryFriendlyByteBuf buf) {
        int mateCount = buf.readVarInt();
        if (mateCount < 0 || mateCount > MAX_MATES) {
            throw new IllegalArgumentException("Too many teammates: " + mateCount);
        }
        List<Mate> mates = new ArrayList<>(mateCount);
        for (int i = 0; i < mateCount; i++) {
            mates.add(new Mate(buf.readUtf(64), buf.readUtf(256), buf.readInt(), buf.readInt(), buf.readInt()));
        }
        int portalCount = buf.readVarInt();
        if (portalCount < 0 || portalCount > MAX_PORTALS) {
            throw new IllegalArgumentException("Too many portals: " + portalCount);
        }
        List<Portal> portals = new ArrayList<>(portalCount);
        for (int i = 0; i < portalCount; i++) {
            portals.add(new Portal(buf.readVarInt(), buf.readUtf(256), buf.readInt(), buf.readInt(), buf.readInt()));
        }
        return new TeamMarksPayload(List.copyOf(mates), List.copyOf(portals));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
