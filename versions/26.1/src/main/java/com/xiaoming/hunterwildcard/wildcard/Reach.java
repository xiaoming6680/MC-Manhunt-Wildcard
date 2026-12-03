package com.xiaoming.hunterwildcard.wildcard;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * How far apart two players are in terms of travel, shared by the rubber band, the airdrop and the draw weighting.
 *
 * <p>Distance is horizontal (height says little about how long a chase takes). Players in different dimensions
 * are infinitely far apart. Two players both in the Nether count every block eight times, the same 1:8 scale the
 * portals use, so a gap there weighs as much as the Overworld gap it stands for.</p>
 */
public final class Reach {
    public static final double FAR = Double.POSITIVE_INFINITY;

    private Reach() {
    }

    public static double between(ServerPlayer a, ServerPlayer b) {
        if (a.level() != b.level()) {
            return FAR;
        }
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        return a.level().dimension() == Level.NETHER ? flat * 8.0 : flat;
    }

    /** Distance to the nearest of {@code others}, or {@link #FAR} when there is none in reach. */
    public static double nearest(ServerPlayer player, List<ServerPlayer> others) {
        double best = FAR;
        for (ServerPlayer other : others) {
            if (other != player) {
                best = Math.min(best, between(player, other));
            }
        }
        return best;
    }

    /** Smallest distance between any player of one side and any player of the other. */
    public static double closestPair(List<ServerPlayer> sideA, List<ServerPlayer> sideB) {
        double best = FAR;
        for (ServerPlayer a : sideA) {
            best = Math.min(best, nearest(a, sideB));
        }
        return best;
    }

    /** Plain horizontal distance in the same dimension, or {@link #FAR}; used where the real walk matters. */
    public static double flat(ServerPlayer a, ServerPlayer b) {
        if (a.level() != b.level()) {
            return FAR;
        }
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
}
