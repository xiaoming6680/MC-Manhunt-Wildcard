package com.xiaoming.hunterwildcard.wildcard;

import java.util.List;

/**
 * Snake-case ids of every wildcard rule, in display order. Config, network sync and the client screen key
 * off this list, so adding a wildcard means: a rule class, an entry here and in {@link WildcardCatalog}, an icon and
 * lang keys.
 */
public final class WildcardIds {
    // Situation deck: drawn on the clock, for everyone.
    public static final String SUPPLY_DROP = "supply_drop";
    public static final String AIRDROP = "airdrop";
    public static final String SIGNPOST = "signpost";
    public static final String DEADLINE = "deadline";
    public static final String HARVEST = "harvest";
    public static final String RUBBER_BAND = "rubber_band";
    public static final String EXPOSURE = "exposure";
    public static final String REGROUP = "regroup";
    public static final String BOUNTY = "bounty";
    public static final String SILENCE = "silence";
    public static final String BACKROOMS = "backrooms";
    public static final String WORLD_TILT = "world_tilt";
    // Encounter deck: drawn when a hunter and a runner see each other within the trigger distance or hurt each other,
    // for the players at that fight.
    public static final String WIND_CHARGE_BRAWL = "wind_charge_brawl";
    public static final String WHO_ARE_YOU = "who_are_you";
    public static final String SNEAK_FREEZE = "sneak_freeze";
    public static final String DROP_BOMB = "drop_bomb";
    public static final String LOANER_GEAR = "loaner_gear";
    public static final String BLOOD_RAGE = "blood_rage";
    public static final String SHADOW_STEP = "shadow_step";
    public static final String WEAPON_OVERHEAT = "weapon_overheat";
    public static final String UNDERDOG = "underdog";
    public static final String BREAKAWAY = "breakaway";
    /**
     * Not a card of either deck: the duel runs as a wildcard rule, but only the stalemate duel and the debug page start
     * it.
     */
    public static final String DUEL = "duel";

    public static final List<String> ALL = List.of(
            SUPPLY_DROP, AIRDROP, SIGNPOST, DEADLINE, HARVEST, RUBBER_BAND, EXPOSURE, REGROUP, BOUNTY, SILENCE, BACKROOMS, WORLD_TILT,
            WIND_CHARGE_BRAWL, WHO_ARE_YOU, SNEAK_FREEZE, DROP_BOMB, LOANER_GEAR, BLOOD_RAGE, SHADOW_STEP, WEAPON_OVERHEAT, UNDERDOG,
            BREAKAWAY,
            DUEL
    );

    private WildcardIds() {
    }
}
