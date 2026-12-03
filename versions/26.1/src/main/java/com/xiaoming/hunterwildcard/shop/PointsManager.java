package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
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
 * Every change is sent to the player at once, with the reason and the prices on sale, so the HUD and the shop show it.
 *
 * <p>Catch-up: a hunter's runner kills pay 5, 4, then 3 points for every further kill of the round, and the side with
 * fewer players earns {@link ShopCatalog#CATCH_UP_MULTIPLIER} times the points.</p>
 */
public final class PointsManager {
    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> bought = new HashMap<>();
    private final Map<UUID, Integer> runnerKills = new HashMap<>();
    private final java.util.Random random = new java.util.Random();
    /** Identifies the round; the shop's own items only work in the round they were bought in. */
    private long round = random.nextLong();
    private ModConfig config = new ModConfig();

    /** Result of a purchase request: {@code message} is a translation spec for the buyer; {@code offer} is set on success. */
    public record Purchase(boolean success, String message, ShopCatalog.Offer offer) {
        public Purchase(boolean success, String message) {
            this(success, message, null);
        }
    }

    public void setConfig(ModConfig config) {
        this.config = config;
    }

    public void reset() {
        points.clear();
        bought.clear();
        runnerKills.clear();
        long next;
        do {
            next = random.nextLong();
        } while (next == 0L || next == round);
        round = next;
    }

    public long round() {
        return round;
    }

    public int points(UUID player) {
        return points.getOrDefault(player, 0);
    }

    /** The player's purchases of this round, offer id -> count, in catalog order. */
    public Map<String, Integer> bought(UUID player) {
        Map<String, Integer> mine = bought.getOrDefault(player, Map.of());
        Map<String, Integer> ordered = new LinkedHashMap<>();
        for (ShopCatalog.Offer offer : ShopCatalog.OFFERS) {
            Integer n = mine.get(offer.id());
            if (n != null && n > 0) {
                ordered.put(offer.id(), n);
            }
        }
        return ordered;
    }

    /** Current price of an offer, or -1 when its category is switched off in the config. */
    public int price(ShopCatalog.Offer offer) {
        return ShopCatalog.price(offer, config.shopPrices, config.shopCategories);
    }

    /** Offer id -> price for every offer on sale. */
    public Map<String, Integer> prices() {
        Map<String, Integer> prices = new LinkedHashMap<>();
        for (ShopCatalog.Offer offer : ShopCatalog.OFFERS) {
            int price = price(offer);
            if (price >= 0) {
                prices.put(offer.id(), price);
            }
        }
        return prices;
    }

    /**
     * Adds the points of {@code earn} and tells the player why: runner kills pay less with every kill of the same
     * hunter in this round, and a player of the smaller side earns more.
     */
    public void award(TeamManager teams, ServerPlayer player, ShopCatalog.Earn earn) {
        int amount = earn.amount();
        if (earn == ShopCatalog.KILL_RUNNER) {
            int kill = runnerKills.merge(player.getUUID(), 1, Integer::sum);
            amount = Math.max(ShopCatalog.KILL_RUNNER_MIN, earn.amount() - (kill - 1));
        }
        String reason = HunterWildcardText.spec("points.reason." + earn.id());
        if (outnumbered(teams, player)) {
            amount = (int) Math.round(amount * ShopCatalog.CATCH_UP_MULTIPLIER);
            reason = HunterWildcardText.spec("points.reason.catch_up", HunterWildcardText.key("points.reason." + earn.id()));
        }
        points.merge(player.getUUID(), amount, Integer::sum);
        send(player, amount, reason);
    }

    /** True when the player's side has fewer players than the other side. */
    private static boolean outnumbered(TeamManager teams, ServerPlayer player) {
        PlayerRole role = teams.getRole(player);
        if (role == null) {
            return false;
        }
        PlayerRole other = role == PlayerRole.HUNTER ? PlayerRole.RUNNER : PlayerRole.HUNTER;
        return teams.count(role) < teams.count(other);
    }

    /** Sets a player's points; for the client tests. */
    public void setPoints(ServerPlayer player, int value) {
        points.put(player.getUUID(), Math.max(0, value));
        send(player);
    }

    /** Re-sends the current state, e.g. after joining, when a round starts or when the prices changed. */
    public void send(ServerPlayer player) {
        send(player, 0, "");
    }

    private void send(ServerPlayer player, int delta, String reason) {
        HunterWildcardPackets.sendPoints(player, points(player.getUUID()), delta, reason, bought(player.getUUID()), prices());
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
        int cost = price(offer);
        if (cost < 0) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.off_sale", offer.nameKey()));
        }
        PlayerRole role = context.getTeamManager().getRole(player);
        if (role == null) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.no_team"));
        }
        if (!GameContext.isInField(player)) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.not_in_field"));
        }
        if (offer.only() != null && offer.only() != role) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.side", offer.nameKey(), offer.only().getTranslationKey()));
        }
        Map<String, Integer> mine = bought.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        int owned = mine.getOrDefault(offer.id(), 0);
        if (owned >= offer.limit()) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.limit", offer.nameKey()));
        }
        int have = points(player.getUUID());
        if (have < cost) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.points", cost - have));
        }
        points.put(player.getUUID(), have - cost);
        mine.put(offer.id(), owned + 1);
        ItemStack stack = offer.stack();
        ShopItems.bind(stack, round);
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
        send(player, -cost, HunterWildcardText.spec("points.reason.bought", offer.nameKey()));
        return new Purchase(true, HunterWildcardText.spec("shop.bought", offer.nameKey(), have - cost), offer);
    }
}
