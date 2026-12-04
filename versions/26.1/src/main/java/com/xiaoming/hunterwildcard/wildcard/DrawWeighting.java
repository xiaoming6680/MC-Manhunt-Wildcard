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
 * than {@link ModConfig#drawMeleeMaxBlocks} (another dimension counts as infinitely far).</li>
 * <li>When exactly one side is behind, cards leaning towards it weigh {@link ModConfig#drawBehindWeightPercent} and
 * cards leaning towards the other side {@link ModConfig#drawAheadWeightPercent}; neutral cards keep their weight. When
 * both or neither side is behind, the situation changes nothing.</li>
 * <li>The round keeps itself even: once the cards drawn so far lean towards one side {@link #TILT_AT} cards more than
 * towards the other, that side's cards weigh {@link ModConfig#drawAheadWeightPercent} whatever the situation, until the
 * count is level again ({@link Tally}).</li>
 * </ul>
 */
public final class DrawWeighting {
    /** How many more cards one side's cards must lead by before they are held back. */
    public static final int TILT_AT = 2;

    /**
     * The match situation at draw time.
     *
     * @param closestPair distance between the nearest hunter and runner ({@link Reach}), infinite across dimensions
     */
    public record Situation(double closestPair, boolean runnersBehind, boolean huntersBehind) {
        public static final Situation EVEN = new Situation(0.0, false, false);
    }

    /**
     * Leaning cards drawn this round and the side being held back. Holding back starts when one side leads by
     * {@link #TILT_AT} and ends when the count is level (or the other side leads).
     */
    public static final class Tally {
        private int hunter;
        private int runner;
        private WildcardCatalog.Lean tilted;

        public void reset() {
            hunter = 0;
            runner = 0;
            tilted = null;
        }

        /** A card was drawn ({@code +1}) or a drawn card was replaced unplayed ({@code -1}). */
        public void count(WildcardCatalog.Lean lean, int delta) {
            if (lean == WildcardCatalog.Lean.HUNTER) {
                hunter = Math.max(0, hunter + delta);
            } else if (lean == WildcardCatalog.Lean.RUNNER) {
                runner = Math.max(0, runner + delta);
            }
            int lead = hunter - runner;
            if (lead >= TILT_AT) {
                tilted = WildcardCatalog.Lean.HUNTER;
            } else if (-lead >= TILT_AT) {
                tilted = WildcardCatalog.Lean.RUNNER;
            } else if (tilted == WildcardCatalog.Lean.HUNTER && lead <= 0 || tilted == WildcardCatalog.Lean.RUNNER && lead >= 0) {
                tilted = null;
            }
        }

        /** The side whose cards are held back, or null. */
        public WildcardCatalog.Lean tilted() {
            return tilted;
        }

        public int hunterCards() {
            return hunter;
        }

        public int runnerCards() {
            return runner;
        }
    }

    private DrawWeighting() {
    }

    /** The pool without melee cards when the sides are far apart; may be empty. */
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
        return kept;
    }

    /** Multiplier for a card's base weight from its lean, the situation and the side held back ({@code tilted}, or null). */
    public static double leanFactor(WildcardCatalog.Lean lean, Situation situation, WildcardCatalog.Lean tilted, ModConfig config) {
        if (lean == null || lean == WildcardCatalog.Lean.NEUTRAL) {
            return 1.0;
        }
        if (lean == tilted) {
            return config.drawAheadWeightPercent / 100.0;
        }
        if (situation.runnersBehind() == situation.huntersBehind()) {
            return 1.0;
        }
        WildcardCatalog.Lean behind = situation.runnersBehind() ? WildcardCatalog.Lean.RUNNER : WildcardCatalog.Lean.HUNTER;
        return (lean == behind ? config.drawBehindWeightPercent : config.drawAheadWeightPercent) / 100.0;
    }
}
