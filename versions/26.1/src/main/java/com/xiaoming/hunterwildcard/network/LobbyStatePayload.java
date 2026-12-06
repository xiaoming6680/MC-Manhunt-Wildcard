package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.lobby.LobbyParam;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Everything the lobby shows, the same for every member: who is in it and on which side, every member's votes and
 * readiness, the host's decisions, the step and the countdown. The server sends it again whenever any of it changes;
 * a closed lobby is one packet with {@code open} false and the reason as a translation spec.
 *
 * @param step      a {@link com.xiaoming.hunterwildcard.lobby.LobbyStep} ordinal
 * @param countdown whole seconds until the round starts, or -1 before the host starts it
 * @param format    the format the host picked, {@link RulePresets#KEEP} to keep the rules
 * @param params    the tier the host picked for each {@link com.xiaoming.hunterwildcard.lobby.LobbyParam}, -1 to leave it
 * @param notice    a translation spec shown to everyone (a new host, a start sent back for missing sides), or empty
 */
public record LobbyStatePayload(boolean open, String reason, UUID host, int step, int countdown, List<Member> members,
                                int format, List<String> bans, List<Integer> params, String notice)
        implements CustomPacketPayload {
    private static final int MAX_MEMBERS = 256;
    private static final int MAX_CARDS = 64;
    public static final UUID NOBODY = new UUID(0L, 0L);
    /** No tier for any parameter; its size is the number of parameters the packet carries. */
    public static final List<Integer> NO_PARAMS = java.util.Collections.nCopies(LobbyParam.values().length, -1);

    public static final Type<LobbyStatePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID,
            "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/lobby_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LobbyStatePayload> CODEC =
            StreamCodec.ofMember(LobbyStatePayload::write, LobbyStatePayload::read);

    /**
     * One member: everyone online while the lobby is open.
     *
     * @param role   {@code hunter}, {@code runner} or {@code none}
     * @param op     whether the member may manage the game (and so could take over as host)
     * @param format the format voted for, or -1
     * @param params the tier voted for each parameter, -1 where none
     */
    public record Member(UUID id, String name, String role, boolean op, boolean ready, int format, List<String> bans,
                         List<Integer> params) {
    }

    public static LobbyStatePayload closed(String reason) {
        return new LobbyStatePayload(false, reason, NOBODY, 0, -1, List.of(), RulePresets.KEEP, List.of(), NO_PARAMS, "");
    }

    public static void registerType() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(open);
        buf.writeUtf(reason, 1024);
        buf.writeUUID(host);
        buf.writeVarInt(step);
        buf.writeVarInt(countdown);
        buf.writeVarInt(Math.min(MAX_MEMBERS, members.size()));
        for (Member m : members.subList(0, Math.min(MAX_MEMBERS, members.size()))) {
            buf.writeUUID(m.id());
            buf.writeUtf(m.name(), 64);
            buf.writeUtf(m.role(), 16);
            buf.writeBoolean(m.op());
            buf.writeBoolean(m.ready());
            buf.writeVarInt(m.format());
            writeCards(buf, m.bans());
            writeParams(buf, m.params());
        }
        buf.writeVarInt(format);
        writeCards(buf, bans);
        writeParams(buf, params);
        buf.writeUtf(notice, 1024);
    }

    private static LobbyStatePayload read(RegistryFriendlyByteBuf buf) {
        boolean open = buf.readBoolean();
        String reason = buf.readUtf(1024);
        UUID host = buf.readUUID();
        int step = buf.readVarInt();
        int countdown = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_MEMBERS) {
            throw new IllegalArgumentException("Invalid lobby member count: " + count);
        }
        List<Member> members = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            members.add(new Member(buf.readUUID(), buf.readUtf(64), buf.readUtf(16), buf.readBoolean(), buf.readBoolean(),
                    buf.readVarInt(), readCards(buf), readParams(buf)));
        }
        int format = buf.readVarInt();
        List<String> bans = readCards(buf);
        List<Integer> params = readParams(buf);
        return new LobbyStatePayload(open, reason, host, step, countdown, List.copyOf(members), format, bans, params,
                buf.readUtf(1024));
    }

    private static void writeCards(RegistryFriendlyByteBuf buf, List<String> cards) {
        int count = Math.min(MAX_CARDS, cards.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            buf.writeUtf(cards.get(i), 64);
        }
    }

    private static List<String> readCards(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_CARDS) {
            throw new IllegalArgumentException("Invalid lobby card count: " + count);
        }
        List<String> cards = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cards.add(buf.readUtf(64));
        }
        return List.copyOf(cards);
    }

    private static void writeParams(RegistryFriendlyByteBuf buf, List<Integer> params) {
        for (int i = 0; i < NO_PARAMS.size(); i++) {
            buf.writeVarInt(i < params.size() ? params.get(i) : -1);
        }
    }

    private static List<Integer> readParams(RegistryFriendlyByteBuf buf) {
        Integer[] params = new Integer[NO_PARAMS.size()];
        for (int i = 0; i < params.length; i++) {
            params[i] = buf.readVarInt();
        }
        return List.of(params);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
