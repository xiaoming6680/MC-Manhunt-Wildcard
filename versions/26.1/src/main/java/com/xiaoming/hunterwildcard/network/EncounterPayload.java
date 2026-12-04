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
 * The fight an encounter card is played for, as one player's HUD shows it. Sent to every participant when a fight
 * starts, changes its members or ends, and twice a second to the fight's members while it runs.
 *
 * @param serial      counts fights within the server's life, so the HUD can tell a new fight from the same one
 * @param card        the encounter card's id, or empty once the fight is over
 * @param member      whether the receiver is in the fight (only members are affected by the card)
 * @param calmTicks   ticks left before the fight ends for lack of hits between the two sides
 * @param calmMax     the full calm span, for the fuse
 * @param hunters     names of the hunters in the fight
 * @param runners     names of the runners in the fight
 * @param ended       why the fight ended ({@link #CALM} ... {@link #STOPPED}); {@link #RUNNING} while it runs
 */
public record EncounterPayload(int serial, String card, boolean member, int calmTicks, int calmMax, List<String> hunters,
                               List<String> runners, int ended) implements CustomPacketPayload {
    public static final int RUNNING = 0;
    /** Neither side hit the other for the calm span. */
    public static final int CALM = 1;
    /** The two sides got too far apart. */
    public static final int APART = 2;
    /** One side has nobody left in the field. */
    public static final int DOWN = 3;
    /** The fight reached its longest span. */
    public static final int TIME = 4;
    /** The round ended or the card was stopped. */
    public static final int STOPPED = 5;
    private static final int MAX_NAMES = 8;

    public static final Type<EncounterPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/encounter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EncounterPayload> CODEC =
            StreamCodec.ofMember(EncounterPayload::write, EncounterPayload::read);

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    public static void send(ServerPlayer player, EncounterPayload payload) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public boolean running() {
        return !card.isEmpty();
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(serial);
        buf.writeUtf(card, 64);
        buf.writeBoolean(member);
        buf.writeVarInt(Math.max(0, calmTicks));
        buf.writeVarInt(Math.max(0, calmMax));
        writeNames(buf, hunters);
        writeNames(buf, runners);
        buf.writeVarInt(ended);
    }

    private static EncounterPayload read(RegistryFriendlyByteBuf buf) {
        return new EncounterPayload(buf.readVarInt(), buf.readUtf(64), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                readNames(buf), readNames(buf), buf.readVarInt());
    }

    private static void writeNames(RegistryFriendlyByteBuf buf, List<String> names) {
        int count = Math.min(MAX_NAMES, names.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            buf.writeUtf(names.get(i), 64);
        }
    }

    private static List<String> readNames(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_NAMES) {
            throw new IllegalArgumentException("Too many encounter names: " + count);
        }
        List<String> names = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            names.add(buf.readUtf(64));
        }
        return List.copyOf(names);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
