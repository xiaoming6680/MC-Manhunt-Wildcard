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
 * What the running card wants one player's compass rail to show: positions to mark (an airdrop about to land, the
 * structure a runner is heading for) and one task line under the rail. Each packet replaces the previous one; an
 * empty packet clears it. The card resends it while it runs, so a player who reconnects gets it back.
 *
 * @param task a {@link com.xiaoming.hunterwildcard.util.HunterWildcardText#spec} string, or empty for no task line
 */
public record CardHintsPayload(List<Mark> marks, String task) implements CustomPacketPayload {
    /** A hunter is about to land here (shown to runners). */
    public static final int AIRDROP = 0;
    /** The structure a runner is heading for (shown to hunters; the label names the runner). */
    public static final int ROUTE = 1;
    /** The structure this runner is heading for (shown to that runner). */
    public static final int OWN_ROUTE = 2;
    /** Where a runner stood at the last exposure scan (shown to hunters; the label names the runner). */
    public static final int EXPOSED = 3;
    /** Where this runner stood at the last exposure scan, as the hunters saw it (shown to that runner). */
    public static final int EXPOSED_SELF = 4;
    /** The bounty runner, live (shown to hunters and the other runners; the label names the runner). */
    public static final int BOUNTY = 5;
    /** This player is the bounty; the position is their own (shown to that runner). */
    public static final int BOUNTY_SELF = 6;
    /** Where this player's side gathers (the label names the player they gather at). */
    public static final int RALLY = 7;
    private static final int MAX_MARKS = 16;

    public static final Type<CardHintsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/card_hints"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardHintsPayload> CODEC =
            StreamCodec.ofMember(CardHintsPayload::write, CardHintsPayload::read);
    public static final CardHintsPayload EMPTY = new CardHintsPayload(List.of(), "");

    /** One position on the rail, in one dimension. */
    public record Mark(int kind, String dimension, int x, int z, String label) {
    }

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    public static void send(ServerPlayer player, List<Mark> marks, String task) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new CardHintsPayload(List.copyOf(marks), task == null ? "" : task));
        }
    }

    public static void clear(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, EMPTY);
        }
    }

    private void write(RegistryFriendlyByteBuf buf) {
        int count = Math.min(MAX_MARKS, marks.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Mark mark = marks.get(i);
            buf.writeVarInt(mark.kind());
            buf.writeUtf(mark.dimension(), 256);
            buf.writeInt(mark.x());
            buf.writeInt(mark.z());
            buf.writeUtf(mark.label(), 64);
        }
        buf.writeUtf(task, 1024);
    }

    private static CardHintsPayload read(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_MARKS) {
            throw new IllegalArgumentException("Too many card hint marks: " + count);
        }
        List<Mark> marks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            marks.add(new Mark(buf.readVarInt(), buf.readUtf(256), buf.readInt(), buf.readInt(), buf.readUtf(64)));
        }
        return new CardHintsPayload(List.copyOf(marks), buf.readUtf(1024));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
