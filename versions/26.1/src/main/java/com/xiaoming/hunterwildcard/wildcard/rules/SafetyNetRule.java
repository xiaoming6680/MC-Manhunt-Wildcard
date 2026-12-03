package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.Landings;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.SafeSpots;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Safety net: for everyone in the field, a death the other side did not cause (a fall, lava, fire, drowning, a wall,
 * the void, a mob) does not happen. The player keeps their life and items, is healed and fed, put back where they
 * stood a few seconds earlier and briefly made very resistant. A kill by an opponent (including a runner dying
 * within the hunter's kill-credit window) and {@code /kill} resolve as usual.
 *
 * <p>The card notes each player's position every half second while they stand on safe ground. The move itself
 * happens on the next tick, outside the damage call that would have killed them.</p>
 */
public class SafetyNetRule implements WildcardRule {
    private static final int RECORD_TICKS = 10;
    private static SafetyNetRule active;
    private GameContext context;
    private int ticks;
    private final Map<UUID, Deque<Spot>> history = new HashMap<>();
    private final List<UUID> pending = new ArrayList<>();

    private record Spot(ResourceKey<Level> dimension, BlockPos feet, int tick) {
    }

    public static void registerEvents() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player) || active == null || !active.catchFall(player, source));
    }

    @Override
    public void onStart(GameContext context) {
        this.context = context;
        ticks = 0;
        history.clear();
        pending.clear();
        active = this;
        record(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (ticks % RECORD_TICKS == 0) {
            record(context);
        }
        if (!pending.isEmpty()) {
            List<UUID> due = new ArrayList<>(pending);
            pending.clear();
            for (UUID id : due) {
                ServerPlayer player = context.getServer().getPlayerList().getPlayer(id);
                if (player != null && player.isAlive()) {
                    rewind(context, player);
                }
            }
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        history.remove(player.getUUID());
        pending.remove(player.getUUID());
    }

    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        history.remove(player.getUUID());
    }

    @Override
    public void onStop(GameContext context) {
        if (active == this) {
            active = null;
        }
        history.clear();
        pending.clear();
        this.context = null;
    }

    /** True when the other side caused this damage, so a death from it must resolve normally. */
    public static boolean byOpponent(GameContext context, ServerPlayer player, DamageSource source) {
        if (source.getEntity() instanceof Player attacker && attacker != player) {
            return true;
        }
        return context.getTeamManager().isRunner(player)
                && GameManager.getInstance().getRespawnManager().hitByHunterRecently(player, context.getConfig());
    }

    /**
     * Called when a player would die; true when the card takes the death away. The player's health is already zero
     * here, so {@link GameContext#isInField} (which asks {@code isAlive()}) would always say no; membership is checked
     * on the full participant list instead.
     */
    private boolean catchFall(ServerPlayer player, DamageSource source) {
        if (context == null || source.is(DamageTypes.GENERIC_KILL) || player.isSpectator() || player.isRemoved()
                || !context.getParticipants().contains(player) || byOpponent(context, player, source)) {
            return false;
        }
        ModConfig config = context.getConfig();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);
        player.clearFire();
        player.setAirSupply(player.getMaxAirSupply());
        player.fallDistance = 0.0F;
        int resistance = ModConfig.ticksOf(config.safetyNetResistanceSeconds);
        if (resistance > 0) {
            RuleEffects.refresh(player, MobEffects.RESISTANCE, config.safetyNetResistanceLevel - 1, resistance, true);
        }
        if (!pending.contains(player.getUUID())) {
            pending.add(player.getUUID());
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE,
                SoundSource.PLAYERS, 0.8F, 1.2F);
        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.safety_net.saved",
                config.safetyNetRewindSeconds), true);
        return true;
    }

    private void rewind(GameContext context, ServerPlayer player) {
        ServerLevel world = player.level();
        int rewind = ModConfig.ticksOf(context.getConfig().safetyNetRewindSeconds);
        Spot chosen = null;
        Deque<Spot> spots = history.get(player.getUUID());
        if (spots != null) {
            // Newest first: the first spot at least the rewind time old; failing that the oldest one, in this dimension.
            for (Iterator<Spot> it = spots.iterator(); it.hasNext(); ) {
                Spot spot = it.next();
                if (spot.dimension() != world.dimension()) {
                    continue;
                }
                chosen = spot;
                if (ticks - spot.tick() >= rewind) {
                    break;
                }
            }
        }
        BlockPos feet = chosen != null && SafeSpots.isSafeStanding(world, chosen.feet()) ? chosen.feet() : null;
        if (feet == null) {
            feet = Landings.groundIn(world, player.blockPosition());
        }
        if (feet == null) {
            ServerLevel spawnWorld = context.getServer().overworld();
            BlockPos spawn = spawnWorld.getRespawnData().pos();
            BlockPos ground = Landings.groundIn(spawnWorld, spawn);
            Landings.teleport(player, spawnWorld, ground != null ? ground : spawn);
        } else {
            Landings.teleport(player, world, feet);
        }
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.fallDistance = 0.0F;
        history.remove(player.getUUID());
    }

    private void record(GameContext context) {
        int keep = ModConfig.ticksOf(context.getConfig().safetyNetRewindSeconds) + 100;
        for (ServerPlayer player : context.getActiveParticipants()) {
            ServerLevel world = player.level();
            BlockPos feet = player.blockPosition();
            if (!player.onGround() || player.isInLava() || player.isOnFire() || player.isInWater()
                    || !SafeSpots.isSafeStanding(world, feet)) {
                continue;
            }
            Deque<Spot> spots = history.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
            spots.addFirst(new Spot(world.dimension(), feet.immutable(), ticks));
            while (!spots.isEmpty() && ticks - spots.peekLast().tick() > keep) {
                spots.removeLast();
            }
        }
    }
}
