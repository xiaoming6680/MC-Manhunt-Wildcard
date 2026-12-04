package com.xiaoming.hunterwildcard.util;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Sounds meant for one player: a card's warning, countdown or confirmation.
 *
 * <p>{@code ServerPlayer.playSound} does not do this. It sends the sound to everyone nearby except that player,
 * because vanilla expects the player's own client to have played it already. A card's cue therefore reached the
 * players around the target and not the target: the hunter beside a runner heard the runner's radar warning.</p>
 */
public final class PlayerSounds {
    private PlayerSounds() {
    }

    /** Plays {@code sound} at the player's position for that player only. */
    public static void cue(ServerPlayer player, Holder<SoundEvent> sound, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, player.getX(), player.getY(),
                player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }

    public static void cue(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        cue(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch);
    }
}
