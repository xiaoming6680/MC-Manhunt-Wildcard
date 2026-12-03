package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Points and purchases of the current round (server side). Points are earned during a running round, spent in the
 * shop and reset when the next round starts; they stay readable through the ending phase for the result page.
 * Every change is sent to the player at once, with the reason, so the HUD and the shop show it.
 */
public final class PointsManager {
    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> bought = new HashMap<>();

    /** Result of a purchase request: {@code message} is a translation spec for the buyer. */
    public record Purchase(boolean success, String message) {
    }

    public void reset() {
        points.clear();
        bought.clear();
    }

    public int points(UUID player) {
        return points.getOrDefault(player, 0);
    }

    /** Adds the points of {@code earn} and tells the player why. */
    public void award(ServerPlayer player, ShopCatalog.Earn earn) {
        int now = points(player.getUUID()) + earn.amount();
        points.put(player.getUUID(), now);
        send(player, earn.amount(), HunterWildcardText.spec("points.reason." + earn.id()));
    }

    /** Re-sends the current state, e.g. after joining or when a round starts. */
    public void send(ServerPlayer player) {
        send(player, 0, "");
    }

    private void send(ServerPlayer player, int delta, String reason) {
        HunterWildcardPackets.sendPoints(player, points(player.getUUID()), delta, reason,
                new LinkedHashMap<>(bought.getOrDefault(player.getUUID(), Map.of())));
    }

    /**
     * Sells {@code offerId} to a player in the field of a running round, within the offer's side and limit and the
     * player's points; the item goes into the inventory, or drops at the player's feet when it is full.
     */
    public Purchase buy(GameContext context, ServerPlayer player, String offerId) {
        ShopCatalog.Offer offer = ShopCatalog.get(offerId);
        if (offer == null) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.unknown"));
        }
        if (!context.getConfig().shopEnabled) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.disabled"));
        }
        PlayerRole role = context.getTeamManager().getRole(player);
        if (role == null) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.no_team"));
        }
        if (!GameContext.isInField(player)) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.not_in_field"));
        }
        if (offer.only() != null && offer.only() != role) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.side", offer.item().getDescriptionId(), offer.only().getTranslationKey()));
        }
        Map<String, Integer> mine = bought.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        int owned = mine.getOrDefault(offer.id(), 0);
        if (owned >= offer.limit()) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.limit", offer.item().getDescriptionId()));
        }
        int have = points(player.getUUID());
        if (have < offer.cost()) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.points", offer.cost() - have));
        }
        points.put(player.getUUID(), have - offer.cost());
        mine.put(offer.id(), owned + 1);
        ItemStack stack = offer.stack();
        String name = offer.item().getDescriptionId();
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
        String reason = HunterWildcardText.spec("points.reason.bought", name);
        send(player, -offer.cost(), reason);
        return new Purchase(true, HunterWildcardText.spec("shop.bought", name, have - offer.cost()));
    }
}
