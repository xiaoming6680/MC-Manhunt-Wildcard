package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Everything a card currently marks in one dimension, drawn by the client on the marked entities (see
 * {@code WorldFxClient}). Each packet replaces the previous one; an empty list clears them. The server sends it when a
 * mark appears or ends and once a second, so a player who changes dimension or reconnects gets the current set.
 *
 * @param dimension the dimension the marks belong to; the client ignores them anywhere else
 */
public record FxMarksPayload(String dimension, List<Mark> marks) implements CustomPacketPayload {
    /** A thrown item about to explode (Drop Bomb). {@code ticksLeft} and {@code totalTicks} are its fuse. */
    public static final int BOMB = 0;
    /** A player in Last Stand, whose melee hits deal more damage. */
    public static final int RAGE = 1;
    /** A glowing player, labelled with why they glow; {@code label} is a translation key. */
    public static final int TAG = 2;
    private static final int MAX_MARKS = 96;

    public static final Type<FxMarksPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/fx_marks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FxMarksPayload> CODEC =
            StreamCodec.ofMember(FxMarksPayload::write, FxMarksPayload::read);

    /** One marked entity, by its network id. */
    public record Mark(int entityId, int kind, int ticksLeft, int totalTicks, int color, String label) {
    }

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(dimension, 256);
        int count = Math.min(MAX_MARKS, marks.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Mark mark = marks.get(i);
            buf.writeVarInt(mark.entityId());
            buf.writeVarInt(mark.kind());
            buf.writeVarInt(mark.ticksLeft());
            buf.writeVarInt(mark.totalTicks());
            buf.writeInt(mark.color());
            buf.writeUtf(mark.label(), 128);
        }
    }

    private static FxMarksPayload read(RegistryFriendlyByteBuf buf) {
        String dimension = buf.readUtf(256);
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_MARKS) {
            throw new IllegalArgumentException("Too many effect marks: " + count);
        }
        List<Mark> marks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            marks.add(new Mark(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readInt(),
                    buf.readUtf(128)));
        }
        return new FxMarksPayload(dimension, List.copyOf(marks));
    }
}
