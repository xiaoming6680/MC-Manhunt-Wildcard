package com.xiaoming.hunterwildcard.client.console;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-key animation clocks the pages use to time their own small motions: marks (when something happened, or is
 * due to), shakes (a refused step) and odometer numbers that walk one step per frame towards their target. The keys
 * are chosen by the pages. {@link ConsoleScreen} delegates its {@code mark}, {@code markT}, {@code shake},
 * {@code shakeX} and {@code roll} methods here.
 */
final class ConsoleMotion {
    private static final long NEVER = -100_000L;

    /** An odometer number: the value shown, when it last stepped (or settled) and when it last changed. */
    private static final class Roll {
        int value;
        long at;
        long changedAt = NEVER;
    }

    private final Map<String, Long> marks = new HashMap<>();
    private final Map<String, Long> shakes = new HashMap<>();
    private final Map<String, Roll> rolls = new HashMap<>();

    void mark(String key) {
        marks.put(key, Ui.now());
    }

    void mark(String key, long delayMs) {
        marks.put(key, Ui.now() + delayMs);
    }

    long markT(String key) {
        return marks.getOrDefault(key, NEVER);
    }

    void shake(String key) {
        shakes.put(key, Ui.now());
    }

    int shakeX(String key) {
        Long at = shakes.get(key);
        return at == null ? 0 : Ui.shake(Ui.now() - at);
    }

    int[] roll(String key, int target) {
        Roll r = rolls.computeIfAbsent(key, k -> {
            Roll n = new Roll();
            n.value = target;
            n.at = Ui.now();
            return n;
        });
        long now = Ui.now();
        if (Ui.reduce()) {
            r.value = target;
        }
        while (r.value != target && now - r.at >= Ui.FRAME_MS) {
            r.value += Integer.signum(target - r.value);
            r.at += (long) Ui.FRAME_MS;
            r.changedAt = now;
        }
        if (r.value == target) {
            r.at = now;
        }
        return new int[]{r.value, (int) Math.min(Integer.MAX_VALUE, now - r.changedAt)};
    }
}
