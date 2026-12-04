package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.Reach;
import com.xiaoming.hunterwildcard.wildcard.RunProgress;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * 「会师」: each side gathers around one of its own. After {@link ModConfig#regroupDelaySeconds} the runners are moved
 * next to the runner furthest along the route ({@link RunProgress}), the hunters next to the hunter nearest to a
 * runner. Until then everyone sees on the compass rail where they will land and who they gather at; the anchor is
 * told to stay somewhere safe.
 *
 * <p>The anchors are picked again at the moment of the move when the first pick is no longer in the field. A side with
 * fewer than two players in the field stays where it is. Each player lands on a safe spot (see {@link SafeSpots})
 * within a few blocks of the anchor; a player who is already close, in the duel arena or out of the field is not
 * moved.</p>
 */
public class RegroupRule implements WildcardRule {
    private static final int HINT_TICKS = 10;
    /** The card stays on the HUD this long after the move, so everyone sees what happened. */
    private static final int AFTER_TICKS = 60;
    private static final int CLOSE_ENOUGH = 8;
    private static final int SPOT_RADIUS = 3;

    private ServerPlayer runnerAnchor;
    private ServerPlayer hunterAnchor;
    private int untilMove;
    private boolean moved;

    @Override
    public int getDurationTicks(ModConfig config, Random random) {
        return ModConfig.ticksOf(config.regroupDelaySeconds) + AFTER_TICKS;
    }

    @Override
    public boolean canStart(GameContext context) {
        return context.getActiveRunners().size() >= 2 || context.getActiveHunters().size() >= 2;
    }

    @Override
    public void onStart(GameContext context) {
        moved = false;
        untilMove = ModConfig.ticksOf(context.getConfig().regroupDelaySeconds);
        pickAnchors(context);
        int seconds = (untilMove + 19) / 20;
        announce(context.getActiveRunners(), runnerAnchor, seconds);
        announce(context.getActiveHunters(), hunterAnchor, seconds);
        sendHints(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (moved) {
            return;
        }
        untilMove--;
        if (untilMove <= 0) {
            if (!GameContext.isInField(runnerAnchor) || !GameContext.isInField(hunterAnchor)) {
                pickAnchors(context);
            }
            gather(context.getActiveRunners(), runnerAnchor);
            gather(context.getActiveHunters(), hunterAnchor);
            moved = true;
            clearHints(context);
            return;
        }
        if (untilMove % HINT_TICKS == 0) {
            if (!GameContext.isInField(runnerAnchor) || !GameContext.isInField(hunterAnchor)) {
                pickAnchors(context);
            }
            sendHints(context);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        clearHints(context);
        runnerAnchor = null;
        hunterAnchor = null;
    }

    public ServerPlayer runnerAnchor() {
        return runnerAnchor;
    }

    public ServerPlayer hunterAnchor() {
        return hunterAnchor;
    }

    /** The runner furthest along the route (the one farther from the hunters on a tie); the hunter nearest to a runner. */
    private void pickAnchors(GameContext context) {
        List<ServerPlayer> runners = fieldOutsideArena(context.getActiveRunners());
        List<ServerPlayer> hunters = fieldOutsideArena(context.getActiveHunters());
        runnerAnchor = null;
        int bestStage = -1;
        double bestGap = -1.0;
        for (ServerPlayer runner : runners) {
            int stage = RunProgress.stage(runner, context.getConfig()).ordinal();
            double gap = Reach.nearest(runner, hunters);
            if (stage > bestStage || stage == bestStage && gap > bestGap) {
                runnerAnchor = runner;
                bestStage = stage;
                bestGap = gap;
            }
        }
        hunterAnchor = null;
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer hunter : hunters) {
            double reach = Reach.nearest(hunter, runners);
            if (hunterAnchor == null || reach < nearest) {
                hunterAnchor = hunter;
                nearest = reach;
            }
        }
    }

    private static List<ServerPlayer> fieldOutsideArena(List<ServerPlayer> players) {
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (!Arena.isArenaLevel(player.level())) {
                result.add(player);
            }
        }
        return result;
    }

    private static void announce(List<ServerPlayer> side, ServerPlayer anchor, int seconds) {
        if (anchor == null || side.size() < 2) {
            return;
        }
        for (ServerPlayer player : side) {
            if (player == anchor) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.regroup.anchor", seconds)
                        .withStyle(ChatFormatting.YELLOW), false);
            } else {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.regroup.moving", seconds, anchor.getName())
                        .withStyle(ChatFormatting.YELLOW), false);
            }
            PlayerSounds.cue(player, SoundEvents.BELL_BLOCK, 0.8F, 1.2F);
        }
    }

    private void sendHints(GameContext context) {
        int seconds = (untilMove + 19) / 20;
        hintSide(context.getActiveRunners(), runnerAnchor, seconds);
        hintSide(context.getActiveHunters(), hunterAnchor, seconds);
    }

    private static void hintSide(List<ServerPlayer> side, ServerPlayer anchor, int seconds) {
        if (anchor == null || side.size() < 2) {
            return;
        }
        CardHintsPayload.Mark rally = new CardHintsPayload.Mark(CardHintsPayload.RALLY, anchor.level().dimension().identifier().toString(),
                anchor.getBlockX(), anchor.getBlockZ(), anchor.getName().getString());
        for (ServerPlayer player : side) {
            if (player == anchor) {
                CardHintsPayload.send(player, List.of(), HunterWildcardText.spec("hud.card_task.regroup.anchor", seconds));
            } else {
                CardHintsPayload.send(player, List.of(rally),
                        HunterWildcardText.spec("hud.card_task.regroup.moving", anchor.getName().getString(), seconds));
            }
        }
    }

    private static void clearHints(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardHintsPayload.clear(player);
        }
    }

    /** Moves the side's players onto separate safe spots around the anchor, as far as there are spots. */
    private static void gather(List<ServerPlayer> side, ServerPlayer anchor) {
        if (anchor == null || side.size() < 2) {
            return;
        }
        ServerLevel world = anchor.level();
        List<BlockPos> spots = spotsAround(world, anchor);
        int next = 0;
        double close = (double) CLOSE_ENOUGH * CLOSE_ENOUGH;
        for (ServerPlayer player : side) {
            if (player == anchor || Arena.isArenaLevel(player.level())
                    || player.level() == world && player.distanceToSqr(anchor) <= close) {
                continue;
            }
            if (spots.isEmpty()) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.regroup.no_spot", anchor.getName())
                        .withStyle(ChatFormatting.GRAY), false);
                continue;
            }
            Landings.teleport(player, world, spots.get(next % spots.size()));
            next++;
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.regroup.arrived", anchor.getName())
                    .withStyle(ChatFormatting.GREEN), true);
        }
        if (next > 0) {
            anchor.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.regroup.gathered", next)
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }

    /** Safe spots in rings of one to {@link #SPOT_RADIUS} blocks around the anchor, nearest ring first. */
    private static List<BlockPos> spotsAround(ServerLevel world, ServerPlayer anchor) {
        BlockPos center = anchor.blockPosition();
        List<BlockPos> spots = new ArrayList<>();
        for (int radius = 1; radius <= SPOT_RADIUS; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    BlockPos spot = SafeSpots.nearestInColumn(world, center.offset(dx, 0, dz), 3);
                    if (spot != null && !spots.contains(spot)) {
                        spots.add(spot);
                    }
                }
            }
        }
        return spots;
    }
}
