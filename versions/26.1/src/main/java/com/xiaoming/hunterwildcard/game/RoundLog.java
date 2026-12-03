package com.xiaoming.hunterwildcard.game;

import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What happened in the current round, for the result page: a time line of events (wildcards, kills, players out,
 * the end) and each player's kills and deaths. Cleared when a new round starts; kept through the ending phase.
 */
public final class RoundLog {
    /** Older events are dropped past this many; the network packet carries at most the same number. */
    private static final int MAX_EVENTS = 256;

    private final List<RoundEvent> events = new ArrayList<>();
    private final Map<UUID, int[]> stats = new HashMap<>();

    public void clear() {
        events.clear();
        stats.clear();
    }

    public void event(int second, String kind, String team, String spec) {
        if (events.size() >= MAX_EVENTS) {
            events.removeFirst();
        }
        events.add(new RoundEvent(second, kind, team, spec));
    }

    public void kill(UUID player) {
        stats.computeIfAbsent(player, id -> new int[2])[0]++;
    }

    public void death(UUID player) {
        stats.computeIfAbsent(player, id -> new int[2])[1]++;
    }

    public int kills(UUID player) {
        int[] s = stats.get(player);
        return s == null ? 0 : s[0];
    }

    public int deaths(UUID player) {
        int[] s = stats.get(player);
        return s == null ? 0 : s[1];
    }

    public List<RoundEvent> events() {
        return List.copyOf(events);
    }
}
