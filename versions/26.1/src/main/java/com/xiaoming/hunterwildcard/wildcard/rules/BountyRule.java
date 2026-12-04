package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * 「悬赏」: one runner, picked at random, carries a bounty for {@link ModConfig#bountySeconds}. The hunters (and the
 * other runners) see that runner's live position on the compass rail the whole time; the runner is warned and sees
 * how long to hold out. A runner who is still alive when the card ends gains {@link ModConfig#bountyRewardLives}
 * lives. When the runner dies (to anyone or anything) the bounty is claimed and the card ends at once.
 *
 * <p>The reward is given on the card's last tick, not in {@link #onStop}, so ending the round or stopping the card by
 * hand never gives a life. A bounty runner who leaves the round voids the bounty.</p>
 */
public class BountyRule implements WildcardRule {
    private static final int HINT_TICKS = 10;
    private UUID target;
    private String targetName = "";
    private boolean over;

    @Override
    public int getDurationTicks(ModConfig config, Random random) {
        return ModConfig.ticksOf(config.bountySeconds);
    }

    @Override
    public boolean canStart(GameContext context) {
        return !candidates(context).isEmpty() && !context.getActiveHunters().isEmpty();
    }

    @Override
    public void onStart(GameContext context) {
        over = false;
        List<ServerPlayer> candidates = candidates(context);
        if (candidates.isEmpty()) {
            target = null;
            over = true;
            return;
        }
        ServerPlayer runner = candidates.get(context.getRandom().nextInt(candidates.size()));
        target = runner.getUUID();
        targetName = runner.getName().getString();
        int seconds = ModConfig.ticksOf(context.getConfig().bountySeconds) / 20;
        Component notice = HunterWildcardText.translatable("msg.wildcard.bounty.posted", runner.getName(), seconds,
                context.getConfig().bountyRewardLives);
        for (ServerPlayer player : context.getParticipants()) {
            if (player == runner) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.bounty.target", seconds,
                        context.getConfig().bountyRewardLives).withStyle(ChatFormatting.RED), false);
                PlayerSounds.cue(player, SoundEvents.RAID_HORN.value(), 0.7F, 1.0F);
            } else {
                player.sendSystemMessage(notice.copy().withStyle(ChatFormatting.GOLD), false);
                PlayerSounds.cue(player, SoundEvents.BELL_BLOCK, 0.8F, 0.9F);
            }
        }
        sendHints(context, seconds);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (over) {
            return;
        }
        if (remainingTicks <= 0) {
            survived(context);
            return;
        }
        if (remainingTicks % HINT_TICKS == 0) {
            sendHints(context, (remainingTicks + 19) / 20);
        }
    }

    @Override
    public void onPlayerDeath(GameContext context, ServerPlayer player) {
        if (over || !player.getUUID().equals(target)) {
            return;
        }
        over = true;
        clearHints(context);
        Component name = player.getName();
        ServerPlayer killer = player.getLastHurtByMob() instanceof ServerPlayer hunter && context.getTeamManager().isHunter(hunter)
                ? hunter : null;
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("hud.feedback.bounty.claimed.title"),
                killer == null
                        ? HunterWildcardText.spec("hud.feedback.bounty.claimed.line", PlayerUtil.displayNameSpec(player))
                        : HunterWildcardText.spec("hud.feedback.versus", PlayerUtil.displayNameSpec(killer), PlayerUtil.displayNameSpec(player)),
                "", "hunter");
        for (ServerPlayer participant : context.getParticipants()) {
            participant.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.bounty.claimed", name).withStyle(ChatFormatting.GOLD), false);
        }
        GameManager.getInstance().requestWildcardStop();
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        CardHintsPayload.clear(player);
        if (!over && player.getUUID().equals(target)) {
            over = true;
            clearHints(context);
            for (ServerPlayer participant : context.getParticipants()) {
                if (participant != player) {
                    participant.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.bounty.void", player.getName())
                            .withStyle(ChatFormatting.GRAY), false);
                }
            }
            GameManager.getInstance().requestWildcardStop();
        }
    }

    @Override
    public void onStop(GameContext context) {
        clearHints(context);
        target = null;
        targetName = "";
        over = true;
    }

    /** The bounty runner while the bounty runs, or null. */
    public UUID target() {
        return over ? null : target;
    }

    private static List<ServerPlayer> candidates(GameContext context) {
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            if (!Arena.isArenaLevel(runner.level())) {
                result.add(runner);
            }
        }
        return result;
    }

    private ServerPlayer targetPlayer(GameContext context) {
        return target == null ? null : context.getServer().getPlayerList().getPlayer(target);
    }

    /** Last tick: the runner held out. */
    private void survived(GameContext context) {
        over = true;
        clearHints(context);
        ServerPlayer runner = targetPlayer(context);
        if (runner == null || !GameContext.isInField(runner)) {
            return;
        }
        int lives = context.getConfig().bountyRewardLives;
        boolean granted = GameManager.getInstance().getRespawnManager().grantLives(context, runner, lives);
        PlayerSounds.cue(runner, SoundEvents.PLAYER_LEVELUP, 1.0F, 1.2F);
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("hud.feedback.bounty.survived.title"),
                HunterWildcardText.spec(granted ? "hud.feedback.bounty.survived.life" : "hud.feedback.bounty.survived.line",
                        PlayerUtil.displayNameSpec(runner), lives),
                "", "runner");
        for (ServerPlayer participant : context.getParticipants()) {
            participant.sendSystemMessage(HunterWildcardText.translatable(granted ? "msg.wildcard.bounty.survived_life" : "msg.wildcard.bounty.survived",
                    runner.getName(), lives).withStyle(ChatFormatting.GREEN), false);
        }
    }

    /**
     * Everyone but the target sees the target's live position (a runner in another dimension is marked there, which
     * the rail does not show); the target sees the time left to hold out.
     */
    private void sendHints(GameContext context, int seconds) {
        ServerPlayer runner = targetPlayer(context);
        if (runner == null) {
            return;
        }
        boolean present = GameContext.isInField(runner);
        List<CardHintsPayload.Mark> marks = present
                ? List.of(new CardHintsPayload.Mark(CardHintsPayload.BOUNTY, runner.level().dimension().identifier().toString(),
                        runner.getBlockX(), runner.getBlockZ(), targetName))
                : List.of();
        String others = HunterWildcardText.spec("hud.card_task.bounty.others", targetName, seconds);
        for (ServerPlayer player : context.getActiveParticipants()) {
            if (player == runner) {
                CardHintsPayload.send(player, List.of(new CardHintsPayload.Mark(CardHintsPayload.BOUNTY_SELF,
                        runner.level().dimension().identifier().toString(), runner.getBlockX(), runner.getBlockZ(), targetName)),
                        HunterWildcardText.spec("hud.card_task.bounty.target", seconds));
            } else {
                CardHintsPayload.send(player, marks, others);
            }
        }
    }

    private static void clearHints(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardHintsPayload.clear(player);
        }
    }
}
