package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.RunProgress;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;

/**
 * Deadline: each runner gets one task from their place on the route ({@link RunProgress}), shown under the compass
 * rail. Done before the card ends: one more life and a burst of speed. Not done: the runner glows for a minute and
 * every hunter is dropped 40 to 70 blocks from them (the airdrop ring). Only drawn in dragon rounds.
 *
 * <p>The penalty is applied on the card's last tick, not in {@link #onStop}, so ending the round or stopping the card
 * by hand never punishes anyone.</p>
 */
public class DeadlineRule implements WildcardRule {
    private static final int CHECK_TICKS = 10;
    private final Map<UUID, Task> tasks = new HashMap<>();

    /** One runner's task; {@code base} is the rod or pearl count when it was set. */
    public static final class Task {
        public final RunProgress.Stage stage;
        final int base;
        float dragonDamage;
        public boolean done;

        Task(RunProgress.Stage stage, int base) {
            this.stage = stage;
            this.base = base;
        }
    }

    @Override
    public int getDurationTicks(ModConfig config, Random random) {
        return ModConfig.ticksOf(config.deadlineDurationSeconds);
    }

    @Override
    public boolean canStart(GameContext context) {
        return context.getConfig().getRunnerVictoryType() == RunnerVictoryType.DRAGON && !context.getActiveRunners().isEmpty();
    }

    @Override
    public void onStart(GameContext context) {
        tasks.clear();
        for (ServerPlayer runner : context.getActiveRunners()) {
            assign(context, runner);
        }
        sendHints(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks <= 0) {
            fail(context);
            return;
        }
        if (remainingTicks % CHECK_TICKS != 0) {
            return;
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            Task task = tasks.get(runner.getUUID());
            if (task == null) {
                assign(context, runner);
            } else if (!task.done && complete(context, runner, task)) {
                reward(context, runner, task);
            }
        }
        sendHints(context);
    }

    @Override
    public void onDamageDealt(GameContext context, ServerPlayer attacker, LivingEntity victim, float damageDealt) {
        Task task = tasks.get(attacker.getUUID());
        if (task != null && !task.done && task.stage == RunProgress.Stage.DRAGON && victim instanceof EnderDragon) {
            task.dragonDamage += damageDealt;
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        tasks.remove(player.getUUID());
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        tasks.clear();
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardHintsPayload.clear(player);
        }
    }

    public Task taskOf(ServerPlayer runner) {
        return tasks.get(runner.getUUID());
    }

    /** The amount a task asks for (rods, pearls, dragon damage), or 0 for the "go somewhere" tasks. */
    public static int goal(RunProgress.Stage stage, ModConfig config) {
        return switch (stage) {
            case BLAZE_RODS -> config.deadlineBlazeRods;
            case ENDER_PEARLS -> config.deadlineEnderPearls;
            case DRAGON -> config.deadlineDragonDamage;
            default -> 0;
        };
    }

    private void assign(GameContext context, ServerPlayer runner) {
        RunProgress.Stage stage = RunProgress.stage(runner, context.getConfig());
        RunProgress.Counts counts = RunProgress.count(runner);
        int base = stage == RunProgress.Stage.BLAZE_RODS ? counts.rods() : stage == RunProgress.Stage.ENDER_PEARLS ? counts.pearls() : 0;
        tasks.put(runner.getUUID(), new Task(stage, base));
        int goal = goal(stage, context.getConfig());
        runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.deadline.assigned",
                HunterWildcardText.translatable("hud.card_task." + key(stage), 0, goal))
                .withStyle(ChatFormatting.YELLOW), false);
    }

    private static boolean complete(GameContext context, ServerPlayer runner, Task task) {
        ModConfig config = context.getConfig();
        var dimension = runner.level().dimension();
        return switch (task.stage) {
            case ENTER_NETHER -> dimension == Level.NETHER || dimension == Level.END;
            case BLAZE_RODS -> RunProgress.count(runner).rods() >= task.base + config.deadlineBlazeRods;
            case ENDER_PEARLS -> RunProgress.count(runner).pearls() >= task.base + config.deadlineEnderPearls;
            case STRONGHOLD -> dimension == Level.END || RunProgress.inStronghold(runner);
            case ENTER_END -> dimension == Level.END;
            case DRAGON -> task.dragonDamage >= config.deadlineDragonDamage;
        };
    }

    private void reward(GameContext context, ServerPlayer runner, Task task) {
        task.done = true;
        ModConfig config = context.getConfig();
        boolean life = GameManager.getInstance().getRespawnManager().grantLives(context, runner, config.deadlineRewardLives);
        int speed = ModConfig.ticksOf(config.deadlineRewardSpeedSeconds);
        if (speed > 0) {
            runner.addEffect(new MobEffectInstance(MobEffects.SPEED, speed, config.deadlineRewardSpeedLevel - 1, false, false, true));
        }
        PlayerSounds.cue(runner, SoundEvents.PLAYER_LEVELUP, 1.0F, 1.2F);
        runner.sendSystemMessage(HunterWildcardText.translatable(life ? "msg.wildcard.deadline.done_life" : "msg.wildcard.deadline.done",
                config.deadlineRewardLives).withStyle(ChatFormatting.GREEN), false);
        Component notice = HunterWildcardText.translatable("msg.wildcard.deadline.done_notice", runner.getName());
        for (ServerPlayer player : context.getParticipants()) {
            if (player != runner) {
                player.sendSystemMessage(notice, false);
            }
        }
    }

    /** Last tick of the card: every runner with an unfinished task glows, and the hunters are dropped near them. */
    private void fail(GameContext context) {
        ModConfig config = context.getConfig();
        List<ServerPlayer> failed = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            Task task = tasks.get(runner.getUUID());
            if (task != null && !task.done && !complete(context, runner, task)) {
                failed.add(runner);
            } else if (task != null && !task.done) {
                reward(context, runner, task);
            }
        }
        if (failed.isEmpty()) {
            return;
        }
        int glow = ModConfig.ticksOf(config.deadlineGlowSeconds);
        for (ServerPlayer runner : failed) {
            if (glow > 0) {
                runner.addEffect(new MobEffectInstance(MobEffects.GLOWING, glow, 0, false, false, true));
                FxMarks.tag(runner, HunterWildcardText.wildcardNameKey(WildcardIds.DEADLINE), glow);
            }
            runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.deadline.failed").withStyle(ChatFormatting.RED), false);
        }
        List<ServerPlayer> hunters = context.getActiveHunters();
        for (int i = 0; i < hunters.size(); i++) {
            ServerPlayer hunter = hunters.get(i);
            ServerPlayer runner = failed.get(i % failed.size());
            BlockPos spot = Landings.ring(runner.level(), runner.position(), config.airdropMinBlocks, config.airdropMaxBlocks,
                    context.getRandom());
            if (spot != null) {
                Landings.teleport(hunter, runner.level(), spot);
                hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.deadline.dropped", runner.getName()), false);
            }
        }
    }

    private void sendHints(GameContext context) {
        ModConfig config = context.getConfig();
        for (ServerPlayer runner : context.getActiveRunners()) {
            Task task = tasks.get(runner.getUUID());
            if (task == null) {
                continue;
            }
            String spec;
            if (task.done) {
                spec = HunterWildcardText.spec("hud.card_task.done");
            } else {
                int goal = goal(task.stage, config);
                int have = switch (task.stage) {
                    case BLAZE_RODS -> RunProgress.count(runner).rods() - task.base;
                    case ENDER_PEARLS -> RunProgress.count(runner).pearls() - task.base;
                    case DRAGON -> (int) task.dragonDamage;
                    default -> 0;
                };
                spec = HunterWildcardText.spec("hud.card_task." + key(task.stage), Math.max(0, Math.min(have, goal)), goal);
            }
            CardHintsPayload.send(runner, List.of(), spec);
        }
    }

    private static String key(RunProgress.Stage stage) {
        return stage.name().toLowerCase(java.util.Locale.ROOT);
    }
}
