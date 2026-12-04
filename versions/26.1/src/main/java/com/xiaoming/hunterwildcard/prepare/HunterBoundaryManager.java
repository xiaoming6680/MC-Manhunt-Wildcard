package com.xiaoming.hunterwildcard.prepare;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.StartOrigin;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps every hunter inside one circle around the round's start point ({@link StartOrigin}), where every participant
 * stands when the preparation begins. A hunter who joins during the countdown is held by the same circle.
 *
 * <p>Clients with this mod draw the circle as a fence ({@code BoundaryFenceClient}). Every player gets one boundary per
 * hunter, all around the same centre, so a hunter's client knows which fence is their own; clients draw one fence for
 * boundaries with the same centre. They are sent at the start, again every second (players who join mid-countdown, a
 * changed radius) and as an empty list when they end. Players whose client cannot receive them still see the old ring
 * of particles.</p>
 */
public class HunterBoundaryManager {
    private static final int PARTICLE_INTERVAL_TICKS = 10;
    private static final int SYNC_INTERVAL_TICKS = 20;
    private static final int BOUNDARY_PARTICLE_POINTS = 32;

    /** The start point, while a preparation runs; kept while the boundary is off so switching it on uses it too. */
    private BoundaryPosition center;
    private final Map<UUID, BoundaryPosition> lastLegalPositions = new HashMap<>();
    private int visualTicks;
    private int syncTicks;
    /** The server the fences were sent on, while clients may still show them. */
    private MinecraftServer syncedServer;

    public void start(GameContext context, StartOrigin origin) {
        clear();
        Vec3 at = origin.position();
        center = new BoundaryPosition(origin.level().dimension(), at.x, at.y, at.z, origin.yaw(), origin.pitch());
        if (!context.getConfig().hunterPrepareBoundaryEnabled) {
            return;
        }

        for (ServerPlayer hunter : context.getHunters()) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.prepare.boundary_created"), false);
        }
        sync(context);
    }

    public void tick(GameContext context) {
        if (!context.getConfig().hunterPrepareBoundaryEnabled) {
            // Switched off during the countdown: take the fences down once.
            removeFences();
            return;
        }
        if (center == null) {
            return;
        }

        double radius = Math.max(1, context.getConfig().hunterPrepareBoundaryRadius);
        double radiusSquared = radius * radius;
        double warnDistance = Math.max(0, context.getConfig().hunterPrepareBoundaryWarnDistance);
        visualTicks--;
        boolean showBoundary = visualTicks <= 0;

        for (ServerPlayer hunter : context.getHunters()) {
            UUID uuid = hunter.getUUID();
            if (showBoundary) {
                spawnBoundaryParticles(hunter, center, radius);
            }

            if (isInside(hunter, center, radiusSquared)) {
                lastLegalPositions.put(uuid, createPosition(hunter));
                maybeWarnNearEdge(hunter, center, radius, warnDistance);
                continue;
            }

            BoundaryPosition target = lastLegalPositions.getOrDefault(uuid, center);
            teleport(hunter, context, target);
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.prepare.boundary_blocked"), true);
        }

        if (showBoundary) {
            visualTicks = PARTICLE_INTERVAL_TICKS;
        }
        if (--syncTicks <= 0) {
            sync(context);
        }
    }

    public void remove(ServerPlayer player) {
        lastLegalPositions.remove(player.getUUID());
        // The next tick sends the list without this hunter.
        syncTicks = 0;
    }

    public void clear() {
        removeFences();
        center = null;
        lastLegalPositions.clear();
        visualTicks = 0;
        syncTicks = 0;
    }

    /** Sends every hunter's boundary to every player, so runners and spectators see where the hunters are held. */
    private void sync(GameContext context) {
        syncTicks = SYNC_INTERVAL_TICKS;
        int radius = Math.max(1, context.getConfig().hunterPrepareBoundaryRadius);
        List<ServerPlayer> hunters = context.getHunters();
        List<HunterWildcardPackets.PrepareBoundary> boundaries = new ArrayList<>(hunters.size());
        for (ServerPlayer hunter : hunters) {
            boundaries.add(new HunterWildcardPackets.PrepareBoundary(hunter.getUUID(),
                    center.worldKey.identifier().toString(), center.x, center.y, center.z, radius));
        }
        MinecraftServer server = context.getServer();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            HunterWildcardPackets.sendPrepareBoundaries(player, boundaries);
        }
        syncedServer = server;
    }

    private void removeFences() {
        if (syncedServer == null) {
            return;
        }
        for (ServerPlayer player : syncedServer.getPlayerList().getPlayers()) {
            HunterWildcardPackets.sendPrepareBoundaries(player, List.of());
        }
        syncedServer = null;
    }

    private boolean isInside(ServerPlayer hunter, BoundaryPosition center, double radiusSquared) {
        if (!hunter.level().dimension().equals(center.worldKey)) {
            return false;
        }

        double dx = hunter.getX() - center.x;
        double dz = hunter.getZ() - center.z;
        return dx * dx + dz * dz <= radiusSquared;
    }

    private void maybeWarnNearEdge(ServerPlayer hunter, BoundaryPosition center, double radius, double warnDistance) {
        if (warnDistance <= 0) {
            return;
        }

        double dx = hunter.getX() - center.x;
        double dz = hunter.getZ() - center.z;
        double remaining = radius - Math.sqrt(dx * dx + dz * dz);
        if (remaining <= warnDistance) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.prepare.boundary_remaining", Math.max(0, (int) Math.floor(remaining))), true);
        }
    }

    /** The old ring of particles at the hunter's height, only for players whose client does not draw the fence. */
    private void spawnBoundaryParticles(ServerPlayer hunter, BoundaryPosition center, double radius) {
        if (!hunter.level().dimension().equals(center.worldKey)) {
            return;
        }

        ServerLevel world = hunter.level();
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer viewer : world.players()) {
            if (!HunterWildcardPackets.canReceivePrepareBoundaries(viewer)) {
                viewers.add(viewer);
            }
        }
        if (viewers.isEmpty()) {
            return;
        }
        double y = hunter.getY() + 0.15;
        int points = radius <= 12.0 ? 20 : BOUNDARY_PARTICLE_POINTS;
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            for (ServerPlayer viewer : viewers) {
                world.sendParticles(viewer, ParticleTypes.END_ROD, false, false, x, y, z, 1, 0.0, 0.02, 0.0, 0.0);
            }
        }
    }

    private void teleport(ServerPlayer hunter, GameContext context, BoundaryPosition target) {
        ServerLevel world = context.getServer().getLevel(target.worldKey);
        if (world == null) {
            world = hunter.level();
        }

        hunter.teleportTo(world, target.x, target.y, target.z, Set.<Relative>of(), target.yaw, target.pitch, true);
        lastLegalPositions.put(hunter.getUUID(), new BoundaryPosition(world.dimension(), target.x, target.y, target.z, target.yaw, target.pitch));
    }

    private BoundaryPosition createPosition(ServerPlayer player) {
        return new BoundaryPosition(
                player.level().dimension(),
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                player.getXRot()
        );
    }

    private record BoundaryPosition(ResourceKey<Level> worldKey, double x, double y, double z, float yaw, float pitch) {
    }
}
