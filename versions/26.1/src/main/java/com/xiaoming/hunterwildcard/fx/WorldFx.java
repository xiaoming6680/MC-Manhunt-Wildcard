package com.xiaoming.hunterwildcard.fx;

import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.FxBurstPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * The mod's own world effects, sent to the clients that can draw them. A client without the mod gets the vanilla
 * particles and sounds these effects replaced, so it still sees and hears that something happened.
 */
public final class WorldFx {
    /** How far away a teleport is drawn. */
    private static final double BURST_RANGE = 96.0;
    /** Vanilla particles reach only this far for a client anyway. */
    private static final double PARTICLE_RANGE = 32.0;
    public static final int HUNTER_COLOR = 0xFF4057;
    public static final int RUNNER_COLOR = 0x3BB8FF;
    private static final int NEUTRAL_COLOR = 0xEDEBE4;

    private WorldFx() {
    }

    /**
     * Both ends of a card moving {@code player} from {@code origin} in {@code from} to {@code dest} in {@code to}.
     * Call it after the teleport; the effect is drawn in the colour of the player's side.
     */
    public static void blink(ServerPlayer player, ServerLevel from, Vec3 origin, ServerLevel to, Vec3 dest, int style) {
        int color = sideColor(player);
        boolean same = from == to;
        burst(from, new FxBurstPayload(style, false, color, origin, same ? dest : null));
        burst(to, new FxBurstPayload(style, true, color, dest, same ? origin : null));
    }

    /** The hunter red, the runner blue, or a neutral white for anyone outside the round. */
    public static int sideColor(ServerPlayer player) {
        var teams = GameManager.getInstance().getTeamManager();
        if (teams.isHunter(player)) {
            return HUNTER_COLOR;
        }
        return teams.isRunner(player) ? RUNNER_COLOR : NEUTRAL_COLOR;
    }

    /**
     * Vanilla particles at {@code at} for the nearby clients that cannot receive {@code payload}: the fallback for a
     * marked entity (a fused item, a lethal player) that clients with the mod draw themselves.
     */
    public static void vanillaParticles(ServerLevel world, CustomPacketPayload.Type<?> payload, ParticleOptions particle,
            Vec3 at, int count, double spread, double spreadY, double speed) {
        for (ServerPlayer viewer : world.players()) {
            if (viewer.distanceToSqr(at) <= PARTICLE_RANGE * PARTICLE_RANGE && !ServerPlayNetworking.canSend(viewer, payload)) {
                world.sendParticles(viewer, particle, false, false, at.x, at.y, at.z, count, spread, spreadY, spread, speed);
            }
        }
    }

    private static void burst(ServerLevel world, FxBurstPayload payload) {
        Vec3 at = payload.at();
        for (ServerPlayer viewer : world.players()) {
            if (viewer.distanceToSqr(at) > BURST_RANGE * BURST_RANGE) {
                continue;
            }
            if (ServerPlayNetworking.canSend(viewer, FxBurstPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, payload);
            } else {
                vanillaBurst(world, viewer, payload);
            }
        }
    }

    /** The portal motes and enderman sound every teleport used before, for one client without the mod. */
    private static void vanillaBurst(ServerLevel world, ServerPlayer viewer, FxBurstPayload burst) {
        Vec3 at = burst.at();
        switch (burst.style()) {
            case FxBurstPayload.STEP -> {
                world.sendParticles(viewer, burst.arrive() ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, false, false,
                        at.x, at.y + 1.0, at.z, 24, 0.3, 0.6, 0.3, 0.2);
                if (!burst.arrive()) {
                    sound(viewer, SoundEvents.ENDERMAN_TELEPORT, at, 0.8F, 1.6F);
                }
            }
            case FxBurstPayload.SHIFT -> {
                if (!burst.arrive()) {
                    world.sendParticles(viewer, ParticleTypes.PORTAL, false, false, at.x, at.y + 1.0, at.z, 50, 0.4, 0.8, 0.4, 0.6);
                    sound(viewer, SoundEvents.ENDERMAN_TELEPORT, at, 1.0F, 0.7F);
                }
            }
            default -> {
                world.sendParticles(viewer, ParticleTypes.PORTAL, false, false, at.x, at.y + 1.0, at.z, 50, 0.4, 0.8, 0.4, 0.6);
                sound(viewer, SoundEvents.ENDERMAN_TELEPORT, at, 1.0F, burst.arrive() ? 1.0F : 0.7F);
            }
        }
    }

    private static void sound(ServerPlayer viewer, SoundEvent sound, Vec3 at, float volume, float pitch) {
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        viewer.connection.send(new ClientboundSoundPacket(holder, SoundSource.PLAYERS, at.x, at.y, at.z, volume, pitch,
                viewer.getRandom().nextLong()));
    }
}
