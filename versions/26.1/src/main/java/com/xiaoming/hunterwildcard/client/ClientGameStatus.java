package com.xiaoming.hunterwildcard.client;

import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.ConfigSnapshot;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;

/**
 * Client-side copy of the latest server sync, kept even while no screen is open so HUDs can read it.
 */
public final class ClientGameStatus {
    private static SyncConfigPayload latest;
    public static com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload details;

    private ClientGameStatus() {
    }

    /** Client clock when the latest sync arrived, to count seconds between syncs. */
    public static long receivedAt;

    public static void update(SyncConfigPayload payload) {
        latest = payload;
        receivedAt = net.minecraft.util.Util.getMillis();
    }

    public static void clear() {
        latest = null;
        details = null;
    }

    public static SyncConfigPayload latest() {
        return latest;
    }

    public static boolean hasSync() {
        return latest != null;
    }

    public static boolean isWaiting() {
        return latest == null || latest.gameState() == GameState.WAITING;
    }

    public static boolean isWildcardActive(String wildcardId) {
        // During the draw animation the card is announced but not running yet (remaining seconds is -1 then).
        return latest != null && latest.activeWildcardRunning() && latest.activeWildcardRemainingSeconds() >= 0
                && wildcardId.equals(latest.activeWildcard());
    }

    public static boolean canManage() {
        return latest != null && latest.canManage();
    }

    public static boolean isStatusHudToggled() {
        return com.xiaoming.hunterwildcard.client.ui.DisplayPreferences.get.statusHud;
    }

    public static void toggleStatusHud() {
        var prefs=com.xiaoming.hunterwildcard.client.ui.DisplayPreferences.get;
        prefs.statusHud = !prefs.statusHud;
        prefs.save();
    }

    /** Enabled cards of both decks; the duel is not a card and is not counted. */
    public static int enabledWildcardCount(ConfigSnapshot config) {
        int count = 0;
        for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
            if (config.enabledWildcards().getOrDefault(card.id(), Boolean.TRUE)) {
                count++;
            }
        }
        return count;
    }

    public static int totalWildcardCount() {
        return WildcardCatalog.CARDS.size();
    }
}
