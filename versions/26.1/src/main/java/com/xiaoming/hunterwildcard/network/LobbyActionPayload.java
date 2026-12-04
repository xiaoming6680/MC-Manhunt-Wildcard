package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * One thing a member does in the lobby. What {@code value}, {@code text} and {@code target} mean depends on the kind;
 * the server checks every field and who sent it.
 */
public record LobbyActionPayload(Kind kind, int value, String text, UUID target) implements CustomPacketPayload {
    public enum Kind {
        /** Join a side: text {@code hunter}, {@code runner} or {@code none}. */
        SIDE,
        /** Host: put the target member on the side in text. */
        ASSIGN,
        /** Host: even out the sides. */
        BALANCE,
        /** Vote for a format (value), -1 to take the vote back. */
        VOTE_FORMAT,
        /** Vote to ban the card in text (value 1) or take the vote back (value 0). */
        VOTE_BAN,
        /** Vote for a tier (value, -1 to take it back) of the parameter named in text. */
        VOTE_PARAM,
        /** Ready (value 1) or not (value 0). */
        READY,
        /** Host: pick the format (value). */
        DECIDE_FORMAT,
        /** Host: ban the card in text for the round (value 1) or not (value 0). */
        DECIDE_BAN,
        /** Host: pick a tier (value, -1 to leave it) of the parameter named in text. */
        DECIDE_PARAM,
        /** Host: take what most members voted for on this step. */
        MAJORITY,
        /** Host: next step (value 1) or back (value -1); back during the countdown stops it. */
        STEP,
        /** Host: start the countdown (on the last step). */
        START,
        /** Host or any operator: close the lobby. */
        CANCEL
    }

    public static final Type<LobbyActionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/lobby_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LobbyActionPayload> CODEC =
            StreamCodec.ofMember(LobbyActionPayload::write, LobbyActionPayload::read);

    public LobbyActionPayload(Kind kind) {
        this(kind, 0, "", LobbyStatePayload.NOBODY);
    }

    public LobbyActionPayload(Kind kind, int value) {
        this(kind, value, "", LobbyStatePayload.NOBODY);
    }

    public LobbyActionPayload(Kind kind, String text, int value) {
        this(kind, value, text, LobbyStatePayload.NOBODY);
    }

    public static void registerType() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeVarInt(value);
        buf.writeUtf(text, 64);
        buf.writeUUID(target);
    }

    private static LobbyActionPayload read(RegistryFriendlyByteBuf buf) {
        return new LobbyActionPayload(buf.readEnum(Kind.class), buf.readVarInt(), buf.readUtf(64), buf.readUUID());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
