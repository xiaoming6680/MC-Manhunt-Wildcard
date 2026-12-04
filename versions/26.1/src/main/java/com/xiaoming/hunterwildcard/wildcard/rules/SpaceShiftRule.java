package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import net.minecraft.core.BlockPos;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Every N seconds (configurable) all participants in the same dimension are dealt new positions at random
 * (possibly their own). The whole interval counts down under the wildcard card (a countdown meter), refreshed every
 * second; a client without it counts down in the action bar. The last three seconds also beep.
 */
public class SpaceShiftRule implements WildcardRule {
    private static final int COUNTDOWN_SECONDS = 3;

    private int ticks;

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        int interval = interval(context);
        for (ServerPlayer player : context.getParticipants()) {
            meter(player, interval, interval);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        int interval = interval(context);
        int untilShift = interval - (ticks % interval);
        if (untilShift % 20 == 0 && untilShift / 20 >= 1) {
            countdown(context, untilShift, interval);
        }
        if (ticks % interval == 0) {
            shift(context);
        }
    }

    @Override
    public void onStop(GameContext context) {
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.SPACE_SHIFT);
    }

    private static int interval(GameContext context) {
        return Math.max(COUNTDOWN_SECONDS * 20 + 20, context.getConfig().getSpaceShiftIntervalTicks());
    }

    /** The time left to the next shift under the card; false when the player's client cannot show it. */
    private static boolean meter(ServerPlayer player, int untilShift, int interval) {
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SPACE_SHIFT, HunterWildcardPackets.COUNTDOWN_NEXT, 1,
                untilShift, interval, true);
    }

    private void countdown(GameContext context, int untilShift, int interval) {
        int seconds = untilShift / 20;
        for (ServerPlayer player : context.getParticipants()) {
            if (!meter(player, untilShift, interval)) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.space_shift.countdown", seconds)
                        .withStyle(seconds <= COUNTDOWN_SECONDS ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE), true);
            }
            if (seconds <= COUNTDOWN_SECONDS) {
                PlayerSounds.cue(player, SoundEvents.NOTE_BLOCK_PLING, 1.0F, seconds == 1 ? 1.6F : 1.0F);
            }
        }
    }

    private void shift(GameContext context) {
        // Only players in the field: a spectator waiting to respawn may hover over lava or the void, and an out
        // player can fly anywhere; their spots must never be dealt to someone alive.
        Map<ServerLevel, List<ServerPlayer>> byWorld = new LinkedHashMap<>();
        for (ServerPlayer player : context.getActiveParticipants()) {
            if (player.level() instanceof ServerLevel world) {
                byWorld.computeIfAbsent(world, ignored -> new ArrayList<>()).add(player);
            }
        }

        boolean shifted = false;
        for (Map.Entry<ServerLevel, List<ServerPlayer>> entry : byWorld.entrySet()) {
            List<ServerPlayer> players = entry.getValue();
            if (players.size() < 2) {
                continue;
            }
            shifted = true;
            ServerLevel world = entry.getKey();
            List<Vec3> positions = new ArrayList<>(players.size());
            for (ServerPlayer player : players) {
                positions.add(player.position());
            }
            // A plain shuffle: you may well draw your own spot and stay put, which is part of the gamble.
            Collections.shuffle(positions, context.getRandom());
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer player = players.get(i);
                Vec3 origin = player.position();
                // The spot may belong to someone gliding, jumping or riding: land on the ground below it instead.
                BlockPos landing = SafeSpots.landing(world, positions.get(i));
                if (landing == null) {
                    continue;
                }
                player.stopRiding();
                if (player.isFallFlying()) {
                    player.stopFallFlying();
                }
                player.setDeltaMovement(Vec3.ZERO);
                player.teleportTo(world, landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
                player.fallDistance = 0.0F;
                world.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.7F);
                world.sendParticles(ParticleTypes.PORTAL, origin.x, origin.y + 1.0, origin.z, 50, 0.4, 0.8, 0.4, 0.6);
            }
        }

        if (shifted) {
            HunterWildcardPackets.sendHudFeedback(context, "", "", "", HunterWildcardPackets.SWAP_STYLE);
        }
        String key = shifted ? "msg.wildcard.space_shift.shifted" : "msg.wildcard.space_shift.nobody";
        for (ServerPlayer player : context.getParticipants()) {
            player.sendSystemMessage(HunterWildcardText.translatable(key).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }
}
