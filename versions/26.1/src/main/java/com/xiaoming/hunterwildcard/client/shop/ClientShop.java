package com.xiaoming.hunterwildcard.client.shop;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The shop on the client between screens: the HUD state the server sends ({@link ShopPayloads.State}), the quick-buy
 * hint ({@link ShopPayloads.Hint}), the lists of the items that need a target ({@link ShopPayloads.Pick}), and the shop
 * key.
 *
 * <p>The shop key: with a quick offer on screen (a hint, or Instant Respawn while this player waits to respawn), holding
 * it for {@link #HOLD_MS} buys that offer, and letting go earlier opens the shop with the offer armed. Without one, a
 * press opens the shop at once. A quick purchase's answer from the server shows where the hint was.</p>
 *
 * <p>Changes between two states start the one-off parts of the HUD: a Flashbang that struck this player (a new
 * Flashbang timer) whites the screen out, and a channel that vanished well before its end shows as broken.</p>
 */
public final class ClientShop {
    public static final long HOLD_MS = 600L;
    public static final long HINT_MS = 8000L;
    public static final long RESULT_MS = 2600L;
    public static final long BROKEN_MS = 1400L;
    /** A channel that vanishes with more than this left was broken, not finished. */
    private static final long BROKEN_LEFT_MS = 300L;
    /** A bar that moves less than this between two states keeps its old end, so it runs smoothly. */
    private static final long SAME_END_MS = 300L;
    private static final long RESULT_WAIT_MS = 3000L;

    /**
     * A row of the shop HUD as the client runs it: {@code endMs} and {@code totalMs} are client time, {@code label} is
     * the resolved text of the server's spec (may be empty), {@code shownAt} when the row first appeared.
     */
    public record LiveBar(String offer, int kind, long endMs, long totalMs, String label, long shownAt) {
        public long left(long now) {
            return Math.max(0L, endMs - now);
        }

        public float fraction(long now) {
            return Math.clamp(left(now) / (float) Math.max(1L, totalMs), 0.0F, 1.0F);
        }

        boolean same(ShopPayloads.Bar bar, String text) {
            return offer.equals(bar.offer()) && kind == bar.kind() && label.equals(text);
        }
    }

    /** A purchase result shown in the hint's place. */
    public record Result(String text, boolean success, long at) {
    }

    /** A channel that broke: its offer, and when. */
    public record Broken(String offer, long at) {
    }

    private static List<LiveBar> bars = List.of();
    private static Set<UUID> hidden = Set.of();
    private static List<String> fits = List.of();
    private static Map<String, Integer> teamBought = Map.of();
    private static ShopPayloads.Hint hint;
    private static long hintAt = -100_000L;
    private static Result result;
    private static Broken broken;
    private static long flashAt = -100_000L;
    private static String flashBy = "";
    /** The offer the shop key is held for, and since when; null while it is not held for one. */
    private static String holding;
    private static long holdStart;
    private static boolean keyWasDown;
    private static long quickSentAt = -100_000L;

    private ClientShop() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ShopPayloads.State.TYPE, (payload, context) ->
                context.client().execute(() -> receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ShopPayloads.Hint.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    hint = payload;
                    hintAt = Ui.now();
                }));
        ClientPlayNetworking.registerGlobalReceiver(ShopPayloads.Pick.TYPE, (payload, context) ->
                context.client().execute(() -> ShopPickScreen.open(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        bars = List.of();
        hidden = Set.of();
        fits = List.of();
        teamBought = Map.of();
        hint = null;
        result = null;
        broken = null;
        flashAt = -100_000L;
        holding = null;
        quickSentAt = -100_000L;
    }

    private static void receive(ShopPayloads.State state) {
        long now = Ui.now();
        List<LiveBar> next = new ArrayList<>(state.bars().size());
        for (ShopPayloads.Bar bar : state.bars()) {
            String text = HunterWildcardText.fromSpec(bar.label()).getString();
            long end = now + bar.remaining() * 50L;
            LiveBar old = find(bar, text);
            if (old == null) {
                if (ShopPayloads.State.TIMER == bar.kind() && "flashbang".equals(bar.offer())) {
                    flashAt = now;
                    flashBy = text;
                }
                next.add(new LiveBar(bar.offer(), bar.kind(), end, bar.total() * 50L, text, now));
            } else {
                long kept = Math.abs(old.endMs() - end) < SAME_END_MS ? old.endMs() : end;
                next.add(new LiveBar(bar.offer(), bar.kind(), kept, bar.total() * 50L, text, old.shownAt()));
            }
        }
        for (LiveBar old : bars) {
            if (old.kind() == ShopPayloads.State.CHANNEL && old.left(now) > BROKEN_LEFT_MS
                    && next.stream().noneMatch(bar -> bar.offer().equals(old.offer()) && bar.kind() == old.kind())) {
                broken = new Broken(old.offer(), now);
                Sfx.play(Sfx.DENY, 0.6F);
            }
        }
        bars = List.copyOf(next);
        hidden = Set.copyOf(new HashSet<>(state.hidden()));
        fits = state.fits();
        teamBought = state.teamBought();
    }

    private static LiveBar find(ShopPayloads.Bar bar, String text) {
        for (LiveBar old : bars) {
            if (old.same(bar, text)) {
                return old;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- read by the HUD, the shop and the renderer

    public static List<LiveBar> bars() {
        return bars;
    }

    /** A channel or the raider's wait, drawn under the crosshair rather than in the left column. */
    public static boolean centre(LiveBar bar) {
        return bar.kind() == ShopPayloads.State.CHANNEL || bar.kind() == ShopPayloads.State.TIMER && "raid".equals(bar.offer());
    }

    /** True while a centre bar or a broken channel shows under the crosshair, where the quick-buy plate would cover it. */
    public static boolean centreBusy() {
        long now = Ui.now();
        for (LiveBar bar : bars) {
            if (centre(bar) && bar.left(now) > 0) {
                return true;
            }
        }
        return broken != null && now - broken.at() < BROKEN_MS;
    }

    /** True when the renderer should skip {@code player}: a cloaked runner seen by someone who is not a runner. */
    public static boolean hidden(UUID player) {
        return hidden.contains(player);
    }

    /** Offers that fit this player's situation now, most urgent first. */
    public static List<String> fits() {
        return fits;
    }

    /** This side's purchases of the offers sold once per side. */
    public static int teamBought(String offer) {
        return teamBought.getOrDefault(offer, 0);
    }

    public static Result result() {
        return result;
    }

    public static Broken broken() {
        return broken;
    }

    /** When a Flashbang last struck this player ({@link Ui#now()} time), and who threw it (may be empty). */
    public static long flashAt() {
        return flashAt;
    }

    public static String flashBy() {
        return flashBy;
    }

    /** The shop key's hold, 0 to 1; 0 while it is not held for a quick offer. */
    public static float holdProgress() {
        return holding == null ? 0.0F : Math.clamp((Ui.now() - holdStart) / (float) HOLD_MS, 0.0F, 1.0F);
    }

    /** True while the hint (not a death-wait offer) is shown. */
    public static boolean hintShowing() {
        return hint != null && Ui.now() - hintAt < HINT_MS && usable(hint.offer());
    }

    /** How much of the hint's time is left, 1 to 0. */
    public static float hintLeft() {
        return Math.clamp(1.0F - (Ui.now() - hintAt) / (float) HINT_MS, 0.0F, 1.0F);
    }

    /**
     * The offer the shop key buys when held: the hint while it shows, otherwise Instant Respawn while this player
     * waits to respawn and can buy it; null for none. Shop hints switched off leave none.
     */
    public static String quickOffer() {
        if (!DisplayPreferences.get.shopHints || !running() || centreBusy()) {
            return null;
        }
        if (hintShowing()) {
            return hint.offer();
        }
        if (DeathWaitOverlay.isVisible() && fits.contains("instant_respawn") && usable("instant_respawn")) {
            return "instant_respawn";
        }
        return null;
    }

    /** On sale, affordable, and not at its limit as far as the client knows. */
    private static boolean usable(String offerId) {
        ShopCatalog.Offer offer = ShopCatalog.get(offerId);
        if (offer == null || !ShopScreen.offers().contains(offer) || ClientPoints.points() < ShopScreen.price(offer)) {
            return false;
        }
        int bought = offer.teamLimit() ? teamBought(offerId) : ShopScreen.bought(offerId);
        return bought < offer.limit();
    }

    private static boolean running() {
        var sync = ClientGameStatus.latest();
        return sync != null && sync.gameState() == GameState.RUNNING && sync.config().shopEnabled();
    }

    // ---------------------------------------------------------------- the shop key

    /** Called once a client tick with the shop key. */
    public static void tickKey(Minecraft client, KeyMapping key) {
        int clicks = 0;
        while (key.consumeClick()) {
            clicks++;
        }
        boolean down = key.isDown();
        boolean began = !keyWasDown && (down || clicks > 0);
        keyWasDown = down;
        if (client.player == null || client.level == null || client.screen != null) {
            holding = null;
            return;
        }
        if (began && holding == null) {
            String quick = quickOffer();
            if (quick == null) {
                openShop(client, null);
                return;
            }
            holding = quick;
            holdStart = Ui.now();
            Sfx.play(Sfx.CLICK, 0.5F);
        }
        if (holding == null) {
            return;
        }
        if (Ui.now() - holdStart >= HOLD_MS) {
            buy(holding);
            holding = null;
        } else if (!down) {
            String focus = holding;
            holding = null;
            openShop(client, focus);
        }
    }

    private static void openShop(Minecraft client, String focus) {
        client.setScreen(new ShopScreen(focus));
        Sfx.open();
    }

    private static void buy(String offer) {
        if (ClientPlayNetworking.canSend(HunterWildcardPackets.C2S_SHOP_BUY)) {
            ClientPlayNetworking.send(new HunterWildcardPackets.ShopBuyPayload(offer));
            quickSentAt = Ui.now();
            hint = null;
            Sfx.play(Sfx.CONFIRM, 0.6F);
        }
    }

    /** The server's answer to a purchase; shown on the HUD when it answers a quick purchase. */
    public static void receiveOperationResult(HunterWildcardPackets.OperationResultPayload payload) {
        long now = Ui.now();
        if (now - quickSentAt > RESULT_WAIT_MS || payload.message().isEmpty()) {
            return;
        }
        quickSentAt = -100_000L;
        result = new Result(HunterWildcardText.fromSpec(payload.message()).getString(), payload.success(), now);
        Sfx.play(payload.success() ? Sfx.POINTS : Sfx.DENY, 0.6F);
    }
}
