package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.config.ModConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The weighted draw: which cards make sense right now, and which side a card should rather help.
 *
 * <ul>
 * <li>Melee cards ({@link WildcardCatalog#MELEE}) leave the pool while the nearest hunter and runner are farther apart
 * than {@link ModConfig#drawMeleeMaxBlocks} (another dimension counts as infinitely far). If that empties the pool,
 * the pool stays as it was.</li>
 * <li>When exactly one side is behind, cards leaning towards it weigh {@link ModConfig#drawBehindWeightPercent} and
 * cards leaning towards the other side {@link ModConfig#drawAheadWeightPercent}; neutral cards keep their weight. When
 * both or neither side is behind, the lean changes nothing.</li>
 * </ul>
 */
public final class DrawWeighting {
    /**
     * The match situation at draw time.
     *
     * @param closestPair distance between the nearest hunter and runner ({@link Reach}), infinite across dimensions
     */
    public record Situation(double closestPair, boolean runnersBehind, boolean huntersBehind) {
        public static final Situation EVEN = new Situation(0.0, false, false);
    }

    private DrawWeighting() {
    }

    /** The pool without melee cards when the sides are far apart; the pool itself when that would leave nothing. */
    public static <T> List<T> withoutMelee(List<T> pool, Function<T, String> idOf, Situation situation, ModConfig config) {
        if (situation.closestPair() <= config.drawMeleeMaxBlocks) {
            return pool;
        }
        List<T> kept = new ArrayList<>();
        for (T entry : pool) {
            if (!WildcardCatalog.isMelee(idOf.apply(entry))) {
                kept.add(entry);
            }
        }
        return kept.isEmpty() ? pool : kept;
    }

    /** Multiplier for a card's base weight from its lean. */
    public static double leanFactor(WildcardCatalog.Lean lean, Situation situation, ModConfig config) {
        if (lean == null || lean == WildcardCatalog.Lean.NEUTRAL || situation.runnersBehind() == situation.huntersBehind()) {
            return 1.0;
        }
        WildcardCatalog.Lean behind = situation.runnersBehind() ? WildcardCatalog.Lean.RUNNER : WildcardCatalog.Lean.HUNTER;
        return (lean == behind ? config.drawBehindWeightPercent : config.drawAheadWeightPercent) / 100.0;
    }
}
