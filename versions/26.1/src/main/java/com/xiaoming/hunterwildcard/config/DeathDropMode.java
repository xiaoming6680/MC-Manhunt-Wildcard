package com.xiaoming.hunterwildcard.config;

import java.util.Locale;

/**
 * What a side's inventory does on death: everything drops, a share of the slots drops ({@link ModConfig#deathDropPartialPercent},
 * see {@code game.DeathDrops}), or everything comes back with the respawn.
 */
public enum DeathDropMode {
    DROP,
    PARTIAL,
    KEEP;

    public static DeathDropMode fromConfig(String value) {
        if (value == null || value.isBlank()) {
            return DROP;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return DROP;
        }
    }
}
