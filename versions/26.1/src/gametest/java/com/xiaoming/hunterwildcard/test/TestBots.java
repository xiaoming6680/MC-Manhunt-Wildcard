package com.xiaoming.hunterwildcard.test;

import com.mojang.authlib.GameProfile;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side stand-in players for client tests: they join a team and count as online players, without a client.
 * Every player already online (the real test client among them) is told about them so it can see their names.
 */
final class TestBots {
    private TestBots() {
    }

    static ServerPlayer add(MinecraftServer server, String name, PlayerRole role, Vec3 pos) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var bot = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        bot.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), bot, CommonListenerCookie.createInitial(profile, false));
        bot.setGameMode(GameType.SURVIVAL);
        bot.setPos(pos);
        bot.setNoGravity(true);
        server.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(bot)));
        server.getPlayerList().getPlayers().add(bot);
        playerMap(server).put(bot.getUUID(), bot);
        server.overworld().addNewPlayer(bot);
        GameManager.getInstance().getTeamManager().join(bot, role);
        return bot;
    }

    /**
     * Tells the server the bot has loaded the world and arrived in its dimension, as a real client does after joining,
     * respawning or a teleport to another dimension. Until then the game keeps a player invulnerable, and a bot never
     * answers, so it would stay that way.
     */
    static void loaded(ServerPlayer bot) {
        bot.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        bot.hasChangedDimension();
    }

    static void remove(MinecraftServer server, ServerPlayer bot) {
        server.getPlayerList().getPlayers().remove(bot);
        playerMap(server).remove(bot.getUUID());
        bot.level().removePlayerImmediately(bot, Entity.RemovalReason.DISCARDED);
        // Everyone left, not the first in the list: a respawn moves the test client to the end of it.
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(bot.getUUID())));
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> playerMap(MinecraftServer server) {
        try {
            var field = PlayerList.class.getDeclaredField("playersByUUID");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayer>) field.get(server.getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
