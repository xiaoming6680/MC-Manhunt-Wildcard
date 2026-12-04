package com.xiaoming.hunterwildcard.network;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.game.GameManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * The shop's own packets beside the points packet: the state its HUD shows ({@link State}), a hint that an offer
 * helps right now ({@link Hint}), a list to choose a target from ({@link Pick}) and the choice made ({@link Choice}).
 */
public final class ShopPayloads {
    private static final int MAX_ENTRIES = 32;

    private ShopPayloads() {
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "v" + HunterWildcardPackets.PROTOCOL_VERSION + "/" + name);
    }

    public static void registerTypes() {
        PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Hint.TYPE, Hint.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Pick.TYPE, Pick.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Choice.TYPE, Choice.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(Choice.TYPE, (payload, context) ->
                GameManager.getInstance().chooseShopTarget(context.player(), payload.itemId(), payload.choice()));
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static int checkedCount(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid shop entry count: " + n);
        }
        return n;
    }

    /**
     * One row of the shop's HUD. {@code offer} names the offer it belongs to; {@code kind} is one of the constants of
     * {@link State}; {@code remaining} and {@code total} are ticks; {@code label} is a translation spec (may be empty).
     */
    public record Bar(String offer, int kind, int remaining, int total, String label) {
    }

    /**
     * What the shop's HUD shows one player: running effects, cooldowns, channels and warnings; the runners hidden from
     * this player; the offers that fit the player's situation now, most urgent first; and the side's purchases of the
     * offers sold once per side.
     */
    public record State(List<Bar> bars, List<UUID> hidden, List<String> fits, Map<String, Integer> teamBought)
            implements CustomPacketPayload {
        /** An effect that runs out. */
        public static final int TIMER = 0;
        /** Time until an offer can be used again. */
        public static final int COOLDOWN = 1;
        /** A use that completes when the bar is full; damage breaks it. */
        public static final int CHANNEL = 2;
        /** Something about to happen to this player. */
        public static final int WARNING = 3;

        public static final State EMPTY = new State(List.of(), List.of(), List.of(), Map.of());
        public static final Type<State> TYPE = new Type<>(id("shop_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.ofMember(State::write, State::read);

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(Math.min(MAX_ENTRIES, bars.size()));
            for (Bar bar : bars.subList(0, Math.min(MAX_ENTRIES, bars.size()))) {
                buf.writeUtf(bar.offer(), 64);
                buf.writeVarInt(bar.kind());
                buf.writeVarInt(Math.max(0, bar.remaining()));
                buf.writeVarInt(Math.max(1, bar.total()));
                buf.writeUtf(bar.label(), 512);
            }
            buf.writeVarInt(Math.min(MAX_ENTRIES, hidden.size()));
            hidden.stream().limit(MAX_ENTRIES).forEach(buf::writeUUID);
            buf.writeVarInt(Math.min(MAX_ENTRIES, fits.size()));
            fits.stream().limit(MAX_ENTRIES).forEach(id -> buf.writeUtf(id, 64));
            buf.writeVarInt(Math.min(MAX_ENTRIES, teamBought.size()));
            teamBought.entrySet().stream().limit(MAX_ENTRIES).forEach(e -> {
                buf.writeUtf(e.getKey(), 64);
                buf.writeVarInt(e.getValue());
            });
        }

        private static State read(RegistryFriendlyByteBuf buf) {
            int n = checkedCount(buf);
            List<Bar> bars = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                bars.add(new Bar(buf.readUtf(64), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(512)));
            }
            n = checkedCount(buf);
            List<UUID> hidden = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                hidden.add(buf.readUUID());
            }
            n = checkedCount(buf);
            List<String> fits = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                fits.add(buf.readUtf(64));
            }
            n = checkedCount(buf);
            Map<String, Integer> teamBought = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                teamBought.put(buf.readUtf(64), buf.readVarInt());
            }
            return new State(List.copyOf(bars), List.copyOf(hidden), List.copyOf(fits), java.util.Collections.unmodifiableMap(teamBought));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** An offer that helps the player right now, at {@code price}; the client shows it as a quick-buy line. */
    public record Hint(String offer, int price) implements CustomPacketPayload {
        public static final Type<Hint> TYPE = new Type<>(id("shop_hint"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hint> CODEC = StreamCodec.ofMember(Hint::write, Hint::read);

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(offer, 64);
            buf.writeVarInt(price);
        }

        private static Hint read(RegistryFriendlyByteBuf buf) {
            return new Hint(buf.readUtf(64), buf.readVarInt());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** One choice of a {@link Pick}: {@code id} is sent back; {@code label} and {@code detail} are translation specs. */
    public record Option(String id, String label, String detail) {
    }

    /** The item {@code itemId} needs a choice: the client opens a list with {@code title} (a spec) and the options. */
    public record Pick(String itemId, String title, List<Option> options) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(id("shop_pick"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.ofMember(Pick::write, Pick::read);

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(itemId, 64);
            buf.writeUtf(title, 512);
            buf.writeVarInt(Math.min(MAX_ENTRIES, options.size()));
            for (Option option : options.subList(0, Math.min(MAX_ENTRIES, options.size()))) {
                buf.writeUtf(option.id(), 64);
                buf.writeUtf(option.label(), 512);
                buf.writeUtf(option.detail(), 1024);
            }
        }

        private static Pick read(RegistryFriendlyByteBuf buf) {
            String itemId = buf.readUtf(64);
            String title = buf.readUtf(512);
            int n = checkedCount(buf);
            List<Option> options = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                options.add(new Option(buf.readUtf(64), buf.readUtf(512), buf.readUtf(1024)));
            }
            return new Pick(itemId, title, List.copyOf(options));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The choice for an open {@link Pick}; an empty {@code choice} closes it without using the item. */
    public record Choice(String itemId, String choice) implements CustomPacketPayload {
        public static final Type<Choice> TYPE = new Type<>(id("shop_choice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.ofMember(Choice::write, Choice::read);

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(itemId, 64);
            buf.writeUtf(choice, 64);
        }

        private static Choice read(RegistryFriendlyByteBuf buf) {
            return new Choice(buf.readUtf(64), buf.readUtf(64));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
