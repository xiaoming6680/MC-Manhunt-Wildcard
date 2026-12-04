package com.xiaoming.hunterwildcard.lobby;

import com.xiaoming.hunterwildcard.config.RulePresets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The state of one open lobby: the host, the step, every member's votes and readiness, the host's decisions. */
final class LobbySession {
    UUID host;
    LobbyStep step = LobbyStep.SIDES;
    final Map<UUID, Integer> formatVotes = new HashMap<>();
    final Map<UUID, Set<String>> banVotes = new HashMap<>();
    final Map<UUID, int[]> paramVotes = new HashMap<>();
    final Set<UUID> ready = new HashSet<>();
    int format = RulePresets.KEEP;
    final Set<String> bans = new LinkedHashSet<>();
    final int[] params = newParams();
    /** Ticks until the round starts; -1 before the host starts the countdown. */
    int countdownTicks = -1;
    /** A translation spec everyone sees, or empty. */
    String notice = "";

    LobbySession(UUID host) {
        this.host = host;
    }

    static int[] newParams() {
        int[] params = new int[LobbyParam.values().length];
        Arrays.fill(params, -1);
        return params;
    }

    boolean counting() {
        return countdownTicks >= 0;
    }

    /** Forgets the votes and readiness of members who left. */
    void retain(Set<UUID> online) {
        formatVotes.keySet().retainAll(online);
        banVotes.keySet().retainAll(online);
        paramVotes.keySet().retainAll(online);
        ready.retainAll(online);
    }

    /** The format most members voted for, or -1 without votes. */
    int topFormat() {
        int[] counts = new int[RulePresets.KEEP + 1];
        formatVotes.values().forEach(v -> counts[v]++);
        return top(counts, format);
    }

    /** The tier of {@code param} most members voted for, or -1 without votes. */
    int topParam(LobbyParam param) {
        int[] counts = new int[LobbyParam.TIERS];
        for (int[] votes : paramVotes.values()) {
            int tier = votes[param.ordinal()];
            if (tier >= 0) {
                counts[tier]++;
            }
        }
        return top(counts, params[param.ordinal()]);
    }

    /** The cards with the most ban votes, at most {@code max}; a tie goes to the one earlier in {@code order}. */
    List<String> topBans(List<String> order, int max) {
        Map<String, Integer> counts = new HashMap<>();
        banVotes.values().forEach(cards -> cards.forEach(id -> counts.merge(id, 1, Integer::sum)));
        return order.stream()
                .filter(counts::containsKey)
                .sorted(Comparator.comparingInt((String id) -> -counts.get(id)))
                .limit(max)
                .toList();
    }

    /** The index with the most votes; on a tie the current choice if it is among the leaders, else the first. */
    private static int top(int[] counts, int current) {
        int best = -1;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0 && (best < 0 || counts[i] > counts[best])) {
                best = i;
            }
        }
        if (best >= 0 && current >= 0 && current < counts.length && counts[current] == counts[best]) {
            return current;
        }
        return best;
    }
}
