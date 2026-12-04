package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.respawn.RespawnManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Points and purchases of the current round (server side). Points are earned during a running round, spent in the
 * shop and reset when the next round starts; they stay readable through the ending phase for the result page.
 * Every change is sent to the player at once, with the reason and the prices on sale, so the HUD and the shop show it.
 *
 * <p>Catch-up: a hunter's runner kills pay 5, 4, then 3 points for every further kill of the round, and the side with
 * fewer players earns {@link ShopCatalog#CATCH_UP_MULTIPLIER} times the points.</p>
 *
 * <p>Buying: a player in the field gets the item at once, in the first free hotbar slot when there is one (the held
 * slot does not change); a player waiting to respawn can buy too and gets the item when back in the field. Offers
 * sold once per side count the purchases of the whole side. Every purchase is told to the buyer's side and written to
 * the server log.</p>
 */
public final class PointsManager {
    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> bought = new HashMap<>();
    private final Map<UUID, Integer> runnerKills = new HashMap<>();
    /** Purchases per side of the offers sold once per side. */
    private final Map<PlayerRole, Map<String, Integer>> teamBought = new EnumMap<>(PlayerRole.class);
    /** Items bought while waiting to respawn, handed over when the player is back in the field. */
    private final Map<UUID, List<ItemStack>> pending = new HashMap<>();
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
        teamBought.clear();
        pending.clear();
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

    /** Purchases of the offers sold once per side, by {@code role}'s side this round (offer id -> count). */
    public Map<String, Integer> teamBought(PlayerRole role) {
        Map<String, Integer> side = teamBought.get(role);
        return side == null ? Map.of() : Map.copyOf(side);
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

    /** Purchases that count towards the offer's limit: the player's own, or the side's for an offer sold once per side. */
    private int counted(ServerPlayer player, PlayerRole role, ShopCatalog.Offer offer) {
        Map<String, Integer> counts = offer.teamLimit() ? teamBought.getOrDefault(role, Map.of()) : bought.getOrDefault(player.getUUID(), Map.of());
        return counts.getOrDefault(offer.id(), 0);
    }

    /** True when the player could buy {@code offer} now as far as sale, side, limit and points go (for the hints). */
    public boolean canBuy(GameContext context, ServerPlayer player, ShopCatalog.Offer offer) {
        PlayerRole role = context.getTeamManager().getRole(player);
        int cost = price(offer);
        return context.getConfig().shopEnabled && cost >= 0 && role != null && (offer.only() == null || offer.only() == role)
                && counted(player, role, offer) < offer.limit() && points(player.getUUID()) >= cost;
    }

    /**
     * Sells {@code offerId} to a player of a running round who is in the field or waiting to respawn, within the
     * offer's side and limit and the player's points. An offer that takes effect when bought is applied through
     * {@code effects}; otherwise the item goes into the inventory (or drops at the player's feet when it is full), or
     * waits until a player waiting to respawn is back.
     */
    public Purchase buy(GameContext context, ServerPlayer player, String offerId, ShopEffects effects, RespawnManager respawns) {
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
        if (respawns.isOut(player)) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.out"));
        }
        boolean waiting = !GameContext.isInField(player);
        if (waiting && !respawns.isWaitingForRespawn(player)) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.not_in_field"));
        }
        if (offer.only() != null && offer.only() != role) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.side", offer.nameKey(), offer.only().getTranslationKey()));
        }
        if (counted(player, role, offer) >= offer.limit()) {
            return new Purchase(false, HunterWildcardText.spec(offer.teamLimit() ? "shop.error.team_limit" : "shop.error.limit", offer.nameKey()));
        }
        int have = points(player.getUUID());
        if (have < cost) {
            return new Purchase(false, HunterWildcardText.spec("shop.error.points", cost - have));
        }
        if (offer.instant()) {
            String error = effects.instantError(context, player, offer);
            if (error != null) {
                return new Purchase(false, error);
            }
        }
        int left = have - cost;
        points.put(player.getUUID(), left);
        bought.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).merge(offer.id(), 1, Integer::sum);
        if (offer.teamLimit()) {
            teamBought.computeIfAbsent(role, r -> new HashMap<>()).merge(offer.id(), 1, Integer::sum);
        }
        String message;
        if (offer.instant()) {
            effects.applyInstant(context, player, offer);
            message = HunterWildcardText.spec("shop.bought.applied", offer.nameKey(), left);
        } else {
            ItemStack stack = offer.stack();
            ShopItems.bind(stack, round);
            if (waiting) {
                pending.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(stack);
                message = HunterWildcardText.spec("shop.bought.pending", offer.nameKey(), left);
            } else {
                message = give(player, stack, offer, left);
            }
        }
        HunterWildcardMod.LOGGER.info("[Shop] {} ({}) bought {} for {} points, {} left", player.getName().getString(),
                role.name().toLowerCase(java.util.Locale.ROOT), offer.id(), cost, left);
        for (ServerPlayer teammate : role == PlayerRole.RUNNER ? context.getRunners() : context.getHunters()) {
            if (teammate != player) {
                HunterWildcardPackets.sendHudFeedback(teammate, HunterWildcardText.spec("shop.notice.bought.title"),
                        HunterWildcardText.spec("shop.notice.bought.line", PlayerUtil.displayNameSpec(player), offer.nameKey()), "",
                        role == PlayerRole.RUNNER ? "runner" : "hunter");
            }
        }
        send(player, -cost, HunterWildcardText.spec("points.reason.bought", offer.nameKey()));
        return new Purchase(true, message, offer);
    }

    /** Puts a bought stack into the inventory and says where it went. */
    private static String give(ServerPlayer player, ItemStack stack, ShopCatalog.Offer offer, int left) {
        Inventory inventory = player.getInventory();
        boolean joins = inventory.getSlotWithRemainingSpace(stack) >= 0;
        int free = inventory.getFreeSlot();
        if (!inventory.add(stack) || !stack.isEmpty()) {
            if (!stack.isEmpty()) {
                player.drop(stack, false);
            }
            return HunterWildcardText.spec("shop.bought.dropped", offer.nameKey(), left);
        }
        if (!joins && free >= 0 && free < Inventory.getSelectionSize()) {
            return HunterWildcardText.spec("shop.bought.hotbar", offer.nameKey(), free + 1, left);
        }
        return HunterWildcardText.spec("shop.bought.inventory", offer.nameKey(), left);
    }

    /** Hands over what the player bought while waiting to respawn. */
    public void deliverPending(ServerPlayer player) {
        List<ItemStack> stacks = pending.remove(player.getUUID());
        if (stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
        player.sendSystemMessage(HunterWildcardText.translatable("shop.notice.pending_delivered", stacks.size()).withStyle(ChatFormatting.GREEN), true);
    }
}
