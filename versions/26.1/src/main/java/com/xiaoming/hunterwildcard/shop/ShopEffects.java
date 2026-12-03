package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * What the shop's own items do (server side), and the state they leave for the rest of the round.
 *
 * <ul>
 *   <li>Signal Jammer (runners): every tracking compass spins and shows no target for {@link #JAM_TICKS}; a second
 *       jammer adds the same time again.</li>
 *   <li>Wildcard Foresight (runners): tells the user which card comes next; that card is then the next one drawn.</li>
 *   <li>Rift Tracker (hunters): for the rest of the round, a runner in another dimension is shown at the spot where
 *       they left the hunter's dimension (usually the portal they took).</li>
 *   <li>Supply Flare (both): a supply drop lands near the user; everyone sees where, twenty seconds ahead.</li>
 *   <li>Reroll (both): while a card is being revealed, it is replaced by another; each card can be rerolled once per
 *       round across the whole server.</li>
 *   <li>Hasten (both): when no card is in play, the next card comes at once.</li>
 * </ul>
 *
 * <p>Every use is announced on the HUD: to the user, to the side it concerns, or to everyone for the public ones.</p>
 */
public final class ShopEffects {
    public static final int JAM_TICKS = 30 * 20;

    private int jamUntilTick;
    private final Set<UUID> riftTrackers = new HashSet<>();

    /** Outcome of using an item; {@code error} is a translation spec for the user when nothing happened. */
    public record Use(boolean done, String error) {
        static final Use DONE = new Use(true, "");

        static Use fail(String path, Object... args) {
            return new Use(false, HunterWildcardText.spec(path, args));
        }
    }

    public void reset() {
        jamUntilTick = 0;
        riftTrackers.clear();
    }

    public boolean jammed(MinecraftServer server) {
        return server != null && server.getTickCount() < jamUntilTick;
    }

    public int jamSecondsLeft(MinecraftServer server) {
        return server == null ? 0 : Math.max(0, (jamUntilTick - server.getTickCount() + 19) / 20);
    }

    public boolean hasRiftTracker(UUID hunter) {
        return riftTrackers.contains(hunter);
    }

    public Use use(GameContext context, ServerPlayer player, String itemId, WildcardManager wildcards, CompassTracker compass) {
        return switch (itemId) {
            case "supply_flare" -> supplyFlare(context, player);
            case "signal_jammer" -> jam(context, player, compass);
            case "wildcard_foresight" -> foresee(context, player, wildcards);
            case "rift_tracker" -> riftTracker(player, compass);
            case "wildcard_reroll" -> reroll(context, player, wildcards);
            case "wildcard_hasten" -> hasten(context, player, wildcards);
            default -> Use.fail("shop.error.unknown");
        };
    }

    private Use supplyFlare(GameContext context, ServerPlayer player) {
        BlockPos pos = SupplyDropRule.callDrop(context, player);
        if (pos == null) {
            return Use.fail("shop.error.flare_blocked");
        }
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.flare.title"),
                HunterWildcardText.spec("shop.notice.flare.line", PlayerUtil.displayNameSpec(player), pos.getX(), pos.getZ()), "", "shop");
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0F, 0.8F);
        return Use.DONE;
    }

    private Use jam(GameContext context, ServerPlayer player, CompassTracker compass) {
        MinecraftServer server = context.getServer();
        jamUntilTick = Math.max(jamUntilTick, server.getTickCount()) + JAM_TICKS;
        int seconds = jamSecondsLeft(server);
        HunterWildcardPackets.sendHudFeedback(player, HunterWildcardText.spec("shop.notice.jam.title"),
                HunterWildcardText.spec("shop.notice.jam.runner", seconds), "", "shop");
        for (ServerPlayer hunter : context.getHunters()) {
            HunterWildcardPackets.sendHudFeedback(hunter, HunterWildcardText.spec("shop.notice.jam.hunter_title"),
                    HunterWildcardText.spec("shop.notice.jam.hunter", seconds), "", "hunter");
            play(hunter, SoundEvents.BEACON_DEACTIVATE, 0.7F);
        }
        play(player, SoundEvents.BEACON_POWER_SELECT, 1.4F);
        compass.refreshSoon();
        return Use.DONE;
    }

    private Use foresee(GameContext context, ServerPlayer player, WildcardManager wildcards) {
        if (context.getConfig().wildcardsOff()) {
            return Use.fail("shop.error.wildcards_off");
        }
        String next = wildcards.foresee(context);
        if (next == null) {
            return Use.fail("shop.error.no_next_wildcard");
        }
        int ticks = wildcards.getTicksUntilNextWildcard();
        String when = ticks >= 0
                ? HunterWildcardText.spec("shop.notice.foresight.in", Math.max(1, (ticks + 19) / 20))
                : HunterWildcardText.spec("shop.notice.foresight.after");
        HunterWildcardPackets.sendHudFeedback(player, HunterWildcardText.spec("shop.notice.foresight.title"),
                HunterWildcardText.spec("shop.notice.foresight.line", HunterWildcardText.wildcardNameKey(next)), when, "shop");
        play(player, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F);
        return Use.DONE;
    }

    private Use riftTracker(ServerPlayer player, CompassTracker compass) {
        if (!riftTrackers.add(player.getUUID())) {
            return Use.fail("shop.error.tracker_active");
        }
        HunterWildcardPackets.sendHudFeedback(player, HunterWildcardText.spec("shop.notice.tracker.title"),
                HunterWildcardText.spec("shop.notice.tracker.line"), "", "shop");
        play(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.3F);
        compass.refreshSoon();
        return Use.DONE;
    }

    private Use reroll(GameContext context, ServerPlayer player, WildcardManager wildcards) {
        WildcardManager.Reroll result = wildcards.reroll(context);
        return switch (result.outcome()) {
            case NOT_REVEALING -> Use.fail("shop.error.reroll_window");
            case ALREADY_REROLLED -> Use.fail("shop.error.reroll_used", HunterWildcardText.wildcardNameKey(result.from()));
            case NO_OTHER_CARD -> Use.fail("shop.error.no_next_wildcard");
            case DONE -> {
                HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.reroll.title"),
                        HunterWildcardText.spec("shop.notice.reroll.line", PlayerUtil.displayNameSpec(player),
                                HunterWildcardText.wildcardNameKey(result.from())),
                        HunterWildcardText.spec("shop.notice.reroll.next", HunterWildcardText.wildcardNameKey(result.to())), "shop");
                yield Use.DONE;
            }
        };
    }

    private Use hasten(GameContext context, ServerPlayer player, WildcardManager wildcards) {
        if (context.getConfig().wildcardsOff()) {
            return Use.fail("shop.error.wildcards_off");
        }
        if (!wildcards.hasten()) {
            return Use.fail("shop.error.card_in_play");
        }
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.hasten.title"),
                HunterWildcardText.spec("shop.notice.hasten.line", PlayerUtil.displayNameSpec(player)), "", "shop");
        return Use.DONE;
    }

    private static void play(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.8F, pitch);
    }
}
