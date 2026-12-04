package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.team.PlayerRole;
import io.netty.channel.ChannelFutureListener;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A stand-in player's connection that keeps every packet the server sends it, so a check can see what one player was
 * sent without a sound device or a second client. Like any stand-in it has no mod channels: it is a client without
 * the mod.
 */
final class PacketRecorder extends ServerGamePacketListenerImpl {
    private final Set<Packet<?>> sent = Collections.newSetFromMap(new IdentityHashMap<>());

    private PacketRecorder(MinecraftServer server, ServerPlayer bot) {
        super(server, new Connection(PacketFlow.SERVERBOUND), bot, CommonListenerCookie.createInitial(bot.getGameProfile(), false));
    }

    /** A stand-in (see {@link TestBots}) whose packets are recorded. */
    static ServerPlayer bot(MinecraftServer server, String name, PlayerRole role, Vec3 pos) {
        ServerPlayer bot = TestBots.add(server, name, role, pos);
        bot.connection = new PacketRecorder(server, bot);
        TestBots.loaded(bot);
        return bot;
    }

    /** What the server sent {@code bot} since the last {@link #clear}. */
    static Set<Packet<?>> sent(ServerPlayer bot) {
        return ((PacketRecorder) bot.connection).sent;
    }

    static void clear(ServerPlayer... bots) {
        for (ServerPlayer bot : bots) {
            sent(bot).clear();
        }
    }

    // Both send methods record, each packet once.
    @Override
    public void send(Packet<?> packet) {
        sent.add(packet);
        super.send(packet);
    }

    @Override
    public void send(Packet<?> packet, @Nullable ChannelFutureListener listener) {
        sent.add(packet);
        super.send(packet, listener);
    }
}
