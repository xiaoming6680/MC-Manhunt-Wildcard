package com.xiaoming.hunterwildcard.wildcard;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The deck as players see it: which of the two decks a card belongs to, its lean (which side it tends to help) and
 * whether it is a big event (drawn less often, at most once per round). Display order follows this list.
 *
 * <ul>
 * <li>{@link Deck#SITUATION}: drawn on the clock and played for everyone, wherever they are. These cards are about
 * where the others are, closing or opening the distance, something to go for, and the speedrun's resources.</li>
 * <li>{@link Deck#ENCOUNTER}: drawn the moment a hunter and a runner see each other within the trigger distance or hurt
 * each other, and played only for the players at that fight until it is over ({@link EncounterManager}).</li>
 * </ul>
 *
 * The duel is not in the catalogue: it runs as a rule, but only the stalemate duel and the debug page start it.
 */
public final class WildcardCatalog {
    public enum Deck { SITUATION, ENCOUNTER }

    public enum Lean { HUNTER, RUNNER, NEUTRAL }

    public record Card(String id, Deck deck, Lean lean, boolean event) {
        public boolean encounter() {
            return deck == Deck.ENCOUNTER;
        }
    }

    public static final List<Card> CARDS = List.of(
            new Card(WildcardIds.SUPPLY_DROP, Deck.SITUATION, Lean.NEUTRAL, false),
            new Card(WildcardIds.AIRDROP, Deck.SITUATION, Lean.HUNTER, false),
            new Card(WildcardIds.SIGNPOST, Deck.SITUATION, Lean.NEUTRAL, false),
            new Card(WildcardIds.DEADLINE, Deck.SITUATION, Lean.RUNNER, false),
            new Card(WildcardIds.HARVEST, Deck.SITUATION, Lean.RUNNER, false),
            new Card(WildcardIds.RUBBER_BAND, Deck.SITUATION, Lean.HUNTER, false),
            new Card(WildcardIds.EXPOSURE, Deck.SITUATION, Lean.HUNTER, false),
            new Card(WildcardIds.REGROUP, Deck.SITUATION, Lean.NEUTRAL, false),
            new Card(WildcardIds.BOUNTY, Deck.SITUATION, Lean.NEUTRAL, false),
            new Card(WildcardIds.SILENCE, Deck.SITUATION, Lean.RUNNER, false),
            new Card(WildcardIds.BACKROOMS, Deck.SITUATION, Lean.NEUTRAL, true),
            new Card(WildcardIds.WORLD_TILT, Deck.SITUATION, Lean.NEUTRAL, true),
            new Card(WildcardIds.WIND_CHARGE_BRAWL, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.WHO_ARE_YOU, Deck.ENCOUNTER, Lean.RUNNER, false),
            new Card(WildcardIds.SNEAK_FREEZE, Deck.ENCOUNTER, Lean.RUNNER, false),
            new Card(WildcardIds.DROP_BOMB, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.LOANER_GEAR, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.BLOOD_RAGE, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.SHADOW_STEP, Deck.ENCOUNTER, Lean.RUNNER, false),
            new Card(WildcardIds.WEAPON_OVERHEAT, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.UNDERDOG, Deck.ENCOUNTER, Lean.NEUTRAL, false),
            new Card(WildcardIds.BREAKAWAY, Deck.ENCOUNTER, Lean.RUNNER, false)
    );

    private static final Map<String, Card> BY_ID = new LinkedHashMap<>();

    static {
        for (Card card : CARDS) {
            BY_ID.put(card.id(), card);
        }
    }

    private WildcardCatalog() {
    }

    public static Card get(String id) {
        return BY_ID.get(id);
    }

    /** True for a card of the encounter deck. */
    public static boolean isEncounter(String id) {
        Card card = BY_ID.get(id);
        return card != null && card.encounter();
    }

    /** The cards of one deck, in display order. */
    public static List<Card> deck(Deck deck) {
        return CARDS.stream().filter(card -> card.deck() == deck).toList();
    }
}
