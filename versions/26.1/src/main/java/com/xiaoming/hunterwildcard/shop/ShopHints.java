package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.respawn.RespawnManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

/**
 * Which offers help a player right now, and the quick-buy hint for the most urgent one the player can buy.
 *
 * <p>Only what the player already knows counts: being hit, glowing, their own lives, a teammate who is out, their own
 * compass. Nearby enemies the player has not noticed never do, so a hint gives nothing away. A hint shows for
 * {@link #HINT_SHOW_TICKS}, one at a time, and the same offer is hinted at most once in {@link #HINT_REPEAT_TICKS}; an
 * offer the player cannot buy (points, limit, not on sale) is never hinted.</p>
 *
 * <table>
 *   <caption>Situations, most urgent first</caption>
 *   <tr><th>Side</th><th>Situation</th><th>Offer</th></tr>
 *   <tr><td>Runner</td><td>hit by a hunter in the last {@link #HIT_WINDOW_TICKS}</td><td>Evac below half health, otherwise Flashbang</td></tr>
 *   <tr><td>Runner</td><td>glowing</td><td>Cloak (not while Exposure, or a bounty on the runner, is in effect), then
 *       Decoy (not during Silence); neither is hinted while it cannot be used</td></tr>
 *   <tr><td>Runner</td><td>on their last life</td><td>Extra Life</td></tr>
 *   <tr><td>Runner</td><td>a teammate is out and was not recalled</td><td>Recall</td></tr>
 *   <tr><td>Runner</td><td>the runners hold fewer than half their starting lives</td><td>Team Life</td></tr>
 *   <tr><td>Hunter</td><td>they or a teammate wait to respawn</td><td>Instant Respawn</td></tr>
 *   <tr><td>Hunter</td><td>their compass target is in another dimension</td><td>Rift Tracker</td></tr>
 *   <tr><td>Hunter</td><td>their compass finds no one, or no fight with a runner for {@link #QUIET_TICKS}</td><td>Pulse</td></tr>
 *   <tr><td>Hunter</td><td>hit a runner in the last {@link #HIT_WINDOW_TICKS}</td><td>Slow Splash</td></tr>
 * </table>
 */
final class ShopHints {
    static final int HIT_WINDOW_TICKS = 10 * 20;
    static final int QUIET_TICKS = 5 * 60 * 20;
    static final int HINT_SHOW_TICKS = 8 * 20;
    static final int HINT_REPEAT_TICKS = 5 * 60 * 20;

    /** Runner -> tick a hunter last hit them. */
    private final Map<UUID, Integer> hitByHunter = new HashMap<>();
    /** Hunter -> tick they last hit a runner. */
    private final Map<UUID, Integer> hitRunner = new HashMap<>();
    /** Hunter -> tick of their last hit given to or taken from a runner. */
    private final Map<UUID, Integer> lastFight = new HashMap<>();
    /** Player -> tick their current hint ends. */
    private final Map<UUID, Integer> hintEnd = new HashMap<>();
    /** Player -> offer -> tick it was last hinted. */
    private final Map<UUID, Map<String, Integer>> hinted = new HashMap<>();
    private int roundStart = -1;

    void reset() {
        hitByHunter.clear();
        hitRunner.clear();
        lastFight.clear();
        hintEnd.clear();
        hinted.clear();
        roundStart = -1;
    }

    /** A hunter and a runner hit each other: {@code runnerHit} is true when the runner took the hit. */
    void fight(ServerPlayer runner, ServerPlayer hunter, boolean runnerHit, int now) {
        if (runnerHit) {
            hitByHunter.put(runner.getUUID(), now);
            hitRunner.put(hunter.getUUID(), now);
        }
        lastFight.put(hunter.getUUID(), now);
    }

    private static boolean within(Map<UUID, Integer> ticks, UUID player, int now, int window) {
        Integer at = ticks.get(player);
        return at != null && now - at <= window;
    }

    /** Offers that fit the player's situation now, most urgent first (whether or not the player can buy them). */
    List<String> fits(GameContext context, ServerPlayer player, RespawnManager respawns, CompassTracker compass, ShopEffects effects, int now) {
        if (roundStart < 0) {
            roundStart = now;
        }
        List<String> fits = new ArrayList<>();
        if (respawns.isOut(player)) {
            return fits;
        }
        UUID id = player.getUUID();
        if (context.getTeamManager().isRunner(player)) {
            boolean inField = GameContext.isInField(player);
            if (inField && within(hitByHunter, id, now, HIT_WINDOW_TICKS)) {
                fits.add(player.getHealth() * 2.0F < player.getMaxHealth() ? "evac" : "flashbang");
            }
            if (inField && player.hasEffect(MobEffects.GLOWING) && !effects.cloaked(id)) {
                if (effects.cardAgainstCloak(player) == null) {
                    fits.add("cloak");
                }
                if (!compass.silenced(context.getServer())) {
                    fits.add("decoy");
                }
            }
            if (respawns.livesFor(player) == 1) {
                fits.add("extra_life");
            }
            for (ServerPlayer teammate : context.getRunners()) {
                if (teammate != player && respawns.isOut(teammate) && teammate.isAlive() && !effects.wasRecalled(teammate.getUUID())) {
                    fits.add("recall");
                    break;
                }
            }
            if (respawns.runnerLivesBelowHalf(context)) {
                fits.add("team_life");
            }
        } else if (context.getTeamManager().isHunter(player)) {
            for (ServerPlayer hunter : context.getHunters()) {
                if (respawns.isWaitingForRespawn(hunter)) {
                    fits.add("instant_respawn");
                    break;
                }
            }
            if (!effects.riftTrackerActive() && compass.tracksElsewhere(player)) {
                fits.add("rift_tracker");
            }
            int fought = lastFight.getOrDefault(id, roundStart);
            if (effects.pulseReady(now) && (compass.tracksNothing(player) || now - fought >= QUIET_TICKS)) {
                fits.add("pulse");
            }
            if (within(hitRunner, id, now, HIT_WINDOW_TICKS)) {
                fits.add("slow_splash");
            }
        }
        return fits;
    }

    /**
     * The hint to send now: the first offer of {@code fits} the player can buy and was not hinted lately, or null while
     * a hint still shows or nothing qualifies.
     */
    ShopPayloads.Hint next(GameContext context, ServerPlayer player, List<String> fits, PointsManager points, int now) {
        UUID id = player.getUUID();
        if (hintEnd.getOrDefault(id, Integer.MIN_VALUE) > now) {
            return null;
        }
        Map<String, Integer> mine = hinted.computeIfAbsent(id, k -> new HashMap<>());
        for (String offerId : fits) {
            ShopCatalog.Offer offer = ShopCatalog.get(offerId);
            Integer last = mine.get(offerId);
            if (offer == null || (last != null && now - last < HINT_REPEAT_TICKS) || !points.canBuy(context, player, offer)) {
                continue;
            }
            mine.put(offerId, now);
            hintEnd.put(id, now + HINT_SHOW_TICKS);
            return new ShopPayloads.Hint(offerId, points.price(offer));
        }
        return null;
    }
}
