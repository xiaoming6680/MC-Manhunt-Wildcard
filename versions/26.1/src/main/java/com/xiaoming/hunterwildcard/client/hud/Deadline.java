package com.xiaoming.hunterwildcard.client.hud;

/**
 * A moment in the future estimated from whole seconds reported by the server, so HUD countdowns run smoothly between
 * syncs. The server rounds remaining time up, so every report of one countdown lands at or after the true moment: the
 * earliest report is kept, and a report more than about a second away from it starts a new countdown.
 */
final class Deadline {
    private static final long SAME_COUNTDOWN_MS = 1100L;
    private long at = -1L;

    /** {@code seconds} left as reported at client time {@code reportedAt}; a negative value clears the deadline. */
    void report(int seconds, long reportedAt) {
        if (seconds < 0) {
            at = -1L;
            return;
        }
        long candidate = reportedAt + seconds * 1000L;
        at = at < 0 || Math.abs(candidate - at) > SAME_COUNTDOWN_MS ? candidate : Math.min(at, candidate);
    }

    void clear() {
        at = -1L;
    }

    boolean known() {
        return at >= 0;
    }

    /** Client time of the deadline; only meaningful while {@link #known()}. */
    long at() {
        return at;
    }

    /** Milliseconds left at {@code now}: -1 when unknown, 0 once the moment has passed. */
    long left(long now) {
        return at < 0 ? -1L : Math.max(0L, at - now);
    }
}
