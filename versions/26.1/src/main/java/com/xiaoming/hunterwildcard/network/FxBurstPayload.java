package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * One end of a card's teleport, drawn by the client (see {@code WorldFxClient}): where someone vanished or appeared.
 *
 * @param style  {@link #DROP}, {@link #STEP} or {@link #SHIFT}
 * @param arrive true where the player appeared, false where they left
 * @param color  RGB of the player's side
 * @param at     the player's feet at this end
 * @param link   the feet at the other end when it is in the same dimension, else null
 */
public record FxBurstPayload(int style, boolean arrive, int color, Vec3 at, Vec3 link) implements CustomPacketPayload {
    /** A card sets someone down near a target: airdrop, deadline penalty, signpost, safety net, supply parachute. */
    public static final int DROP = 0;
    /** Shadow Step: a short blink away from a hit. */
    public static final int STEP = 1;
    /** Space Shift: everyone trades places. */
    public static final int SHIFT = 2;

    public static final Type<FxBurstPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/fx_burst"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FxBurstPayload> CODEC =
            StreamCodec.ofMember(FxBurstPayload::write, FxBurstPayload::read);

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(style);
        buf.writeBoolean(arrive);
        buf.writeInt(color);
        writeVec(buf, at);
        buf.writeBoolean(link != null);
        if (link != null) {
            writeVec(buf, link);
        }
    }

    private static FxBurstPayload read(RegistryFriendlyByteBuf buf) {
        int style = buf.readVarInt();
        if (style < DROP || style > SHIFT) {
            throw new IllegalArgumentException("Unknown teleport effect style: " + style);
        }
        boolean arrive = buf.readBoolean();
        int color = buf.readInt();
        Vec3 at = readVec(buf);
        Vec3 link = buf.readBoolean() ? readVec(buf) : null;
        return new FxBurstPayload(style, arrive, color, at, link);
    }

    private static void writeVec(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Teleport effect position is not finite");
        }
        return new Vec3(x, y, z);
    }
}
