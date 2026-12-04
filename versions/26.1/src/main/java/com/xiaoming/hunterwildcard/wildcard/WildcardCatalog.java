package com.xiaoming.hunterwildcard.wildcard;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The 2.0 card deck as players see it: category, lean (which side a card tends to help) and whether it is a big
 * event (drawn less often, at most once per round). Display order follows this list.
 */
public final class WildcardCatalog {
    public enum Category { COMBAT, MOBILITY, VISION, WORLD }

    public enum Lean { HUNTER, RUNNER, NEUTRAL }

    public record Card(String id, Category category, Lean lean, boolean event) {
    }

    public static final List<Card> CARDS = List.of(
            new Card(WildcardIds.BLOOD_RAGE, Category.COMBAT, Lean.NEUTRAL, false),
            new Card(WildcardIds.WEAPON_OVERHEAT, Category.COMBAT, Lean.NEUTRAL, false),
            new Card(WildcardIds.STAY_AWAY, Category.COMBAT, Lean.RUNNER, false),
            new Card(WildcardIds.DUEL, Category.COMBAT, Lean.NEUTRAL, true),
            new Card(WildcardIds.FLASH, Category.MOBILITY, Lean.RUNNER, false),
            new Card(WildcardIds.SHADOW_STEP, Category.MOBILITY, Lean.RUNNER, false),
            new Card(WildcardIds.SPACE_SHIFT, Category.MOBILITY, Lean.HUNTER, false),
            new Card(WildcardIds.PORTAL, Category.MOBILITY, Lean.HUNTER, false),
            new Card(WildcardIds.PEARL_FRENZY, Category.MOBILITY, Lean.RUNNER, false),
            new Card(WildcardIds.WIND_CHARGE_BRAWL, Category.MOBILITY, Lean.NEUTRAL, false),
            new Card(WildcardIds.HUNGER_CHASE, Category.MOBILITY, Lean.RUNNER, false),
            new Card(WildcardIds.STILL_GLOW, Category.VISION, Lean.HUNTER, false),
            new Card(WildcardIds.SNEAK_FREEZE, Category.VISION, Lean.RUNNER, false),
            new Card(WildcardIds.HUNTER_RADAR, Category.VISION, Lean.HUNTER, false),
            new Card(WildcardIds.WHO_ARE_YOU, Category.VISION, Lean.RUNNER, false),
            new Card(WildcardIds.TINY_PLAYERS, Category.VISION, Lean.NEUTRAL, false),
            new Card(WildcardIds.WORLD_TILT, Category.VISION, Lean.NEUTRAL, true),
            new Card(WildcardIds.SUPPLY_DROP, Category.WORLD, Lean.NEUTRAL, false),
            new Card(WildcardIds.DROP_BOMB, Category.WORLD, Lean.NEUTRAL, false),
            new Card(WildcardIds.CHAIN_MINING, Category.WORLD, Lean.RUNNER, false),
            new Card(WildcardIds.BLOCK_DECAY, Category.WORLD, Lean.HUNTER, false),
            new Card(WildcardIds.BACKROOMS, Category.WORLD, Lean.NEUTRAL, true),
            new Card(WildcardIds.RUBBER_BAND, Category.MOBILITY, Lean.HUNTER, false),
            new Card(WildcardIds.AIRDROP, Category.MOBILITY, Lean.HUNTER, false),
            new Card(WildcardIds.SIGNPOST, Category.WORLD, Lean.NEUTRAL, false),
            new Card(WildcardIds.LOANER_GEAR, Category.COMBAT, Lean.NEUTRAL, false),
            new Card(WildcardIds.SAFETY_NET, Category.WORLD, Lean.RUNNER, false),
            new Card(WildcardIds.UNDERDOG, Category.COMBAT, Lean.NEUTRAL, false),
            new Card(WildcardIds.DEADLINE, Category.WORLD, Lean.NEUTRAL, false),
            new Card(WildcardIds.HARVEST, Category.WORLD, Lean.RUNNER, false)
    );

    /**
     * Cards that only matter when the two sides fight; the weighted draw leaves them out unless the nearest hunter and
     * runner are within fighting range. The duel is not one of them: it brings the fighters together.
     */
    public static final Set<String> MELEE = Set.of(
            WildcardIds.BLOOD_RAGE, WildcardIds.WEAPON_OVERHEAT, WildcardIds.STAY_AWAY, WildcardIds.SHADOW_STEP,
            WildcardIds.SNEAK_FREEZE, WildcardIds.DROP_BOMB, WildcardIds.WHO_ARE_YOU, WildcardIds.WIND_CHARGE_BRAWL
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

    public static boolean isMelee(String id) {
        return MELEE.contains(id);
    }
}
