package com.xiaoming.hunterwildcard.client.console;

/**
 * The local player's points this round, as last reported by the server, and when they last changed (for the
 * one-frame marker and the roll of the counter). Reset when leaving a server.
 */
public final class ClientPoints {
    private static int points;
    private static int before;
    private static long changedAt = -100_000L;
    /** Why the points last changed, as a translation spec from the server (empty when unknown). */
    private static String reason = "";

    private ClientPoints() {
    }

    public static int points() {
        return points;
    }

    public static int before() {
        return before;
    }

    public static long changedAt() {
        return changedAt;
    }

    public static String reason() {
        return reason;
    }

    public static void set(int value, String why) {
        if (value != points) {
            before = points;
            points = value;
            reason = why == null ? "" : why;
            changedAt = Ui.now();
        }
    }

    public static void reset() {
        points = 0;
        before = 0;
        changedAt = -100_000L;
        reason = "";
    }
}
