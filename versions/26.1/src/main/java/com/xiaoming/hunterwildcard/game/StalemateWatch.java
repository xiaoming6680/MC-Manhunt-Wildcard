package com.xiaoming.hunterwildcard.game;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Stalemate duel: a chase that never comes to blows (a runner leading the hunters around by boat, for example) ends in
 * a duel. The count runs while the nearest hunter and runner in the field stay within
 * {@link ModConfig#stalemateDuelBlocks} of each other in the overworld or the nether, and starts again whenever a hunter
 * and a runner hurt each other, the two are farther apart, or anyone is in the End (the dragon fight is not a
 * stalemate). Thirty seconds before the end the two are warned; at the end, once no wildcard is being drawn or runs,
 * they go to a duel under the rules of 「决斗！」.
 */
public final class StalemateWatch {
    static final int WARNING_SECONDS = 30;

    /** The nearest hunter and runner and how far apart they are. */
    public record Pair(ServerPlayer hunter, ServerPlayer runner, double distance) {
    }

    private int ticks;
    private boolean warned;

    public void reset() {
        ticks = 0;
        warned = false;
    }

    /** A hunter and a runner hurt each other: the count starts again. */
    public void fought() {
        reset();
    }

    /** Ticks counted so far; for tests. */
    public int ticks() {
        return ticks;
    }

    /** One running tick; the pair to send to a duel, or null. */
    public Pair tick(GameContext context, boolean cardInProgress) {
        ModConfig config = context.getConfig();
        int limit = config.stalemateDuelSeconds * 20;
        Pair pair = limit > 0 ? nearest(context) : null;
        if (pair == null || pair.distance() > config.stalemateDuelBlocks) {
            reset();
            return null;
        }
        if (ticks < limit) {
            ticks++;
        }
        int warnAt = limit - WARNING_SECONDS * 20;
        if (!warned && warnAt > 0 && ticks >= warnAt) {
            warned = true;
            warn(pair.hunter(), pair.runner());
            warn(pair.runner(), pair.hunter());
        }
        if (ticks >= limit && !cardInProgress) {
            reset();
            return pair;
        }
        return null;
    }

    private static void warn(ServerPlayer player, ServerPlayer other) {
        player.sendSystemMessage(HunterWildcardText.translatable("msg.stalemate.warning", other.getDisplayName(), WARNING_SECONDS)
                .withStyle(ChatFormatting.GOLD));
        RoundMoments.stalemate(player, other, WARNING_SECONDS);
    }

    /** The nearest hunter and runner in the same dimension, overworld or nether only; null when anyone is in the End. */
    private static Pair nearest(GameContext context) {
        List<ServerPlayer> hunters = context.getActiveHunters();
        List<ServerPlayer> runners = context.getActiveRunners();
        for (ServerPlayer player : context.getParticipants()) {
            if (player.level().dimension().equals(Level.END)) {
                return null;
            }
        }
        Pair best = null;
        for (ServerPlayer hunter : hunters) {
            if (!counts(hunter)) {
                continue;
            }
            for (ServerPlayer runner : runners) {
                if (!counts(runner) || !runner.level().dimension().equals(hunter.level().dimension())) {
                    continue;
                }
                double distance = hunter.distanceTo(runner);
                if (best == null || distance < best.distance()) {
                    best = new Pair(hunter, runner, distance);
                }
            }
        }
        return best;
    }

    /** In the field, in the overworld or the nether (not in the duel arena, the backrooms or another mod's dimension). */
    private static boolean counts(ServerPlayer player) {
        var dimension = player.level().dimension();
        return !player.isSpectator() && (dimension.equals(Level.OVERWORLD) || dimension.equals(Level.NETHER));
    }
}
