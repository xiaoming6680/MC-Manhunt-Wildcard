package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 「潜行隐身」 (encounter deck): for the players of the fight, sneaking makes you vanish for at most five seconds:
 * invisible and safe from other players and mobs. You still move at sneaking speed, but cannot attack, use items or
 * place blocks. Standing up ends it; a vanish of half a second or more is followed by a fifteen-second cooldown.
 *
 * <p>The card was called 「潜行冻结」 and kept you in place; its id {@code sneak_freeze} and the class name stay, so
 * saved configs keep their bans and votes.</p>
 *
 * <p>Falls, the void, lava and commands still hurt a vanished player. Invisibility is short and refreshed while
 * vanished, so it fades by itself on standing up instead of being removed (which also deleted invisibility potions).</p>
 *
 * <p>The vanish and the cooldown run as a card meter under the wildcard card, sent when the state changes and once a
 * second; a client without it is told in the action bar.</p>
 */
public class SneakFreezeRule implements WildcardRule {
    private static final int MAX_VANISHED_TICKS = 5 * 20;
    private static final int COOLDOWN_TICKS = 15 * 20;
    private static final int COOLDOWN_AFTER_TICKS = 10;
    private static final int INVISIBILITY_REFRESH_TICKS = 2;
    private static final int INVISIBILITY_TICKS = 6;
    private static final int SYNC_INTERVAL_TICKS = 20;

    /**
     * Read by the interaction callbacks in GameManager. Shared by the fight's instance and the round's (debug) one,
     * which never run at once: a card the round plays is not drawn for a fight.
     */
    private static final Set<UUID> VANISHED = new HashSet<>();

    private final Map<UUID, Integer> vanishedAt = new HashMap<>();
    private final Map<UUID, Integer> readyAt = new HashMap<>();
    private int ticks;

    public static boolean isVanished(Player player) {
        return VANISHED.contains(player.getUUID());
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        VANISHED.clear();
        vanishedAt.clear();
        readyAt.clear();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        for (ServerPlayer player : context.getParticipants()) {
            UUID id = player.getUUID();
            boolean wantsVanish = GameContext.isInField(player) && player.isShiftKeyDown();
            Integer ready = readyAt.get(id);
            if (ready != null && ticks >= ready) {
                readyAt.remove(id);
                sync(player);
            }
            if (VANISHED.contains(id)) {
                int vanishedFor = ticks - vanishedAt.getOrDefault(id, ticks);
                boolean timeUp = vanishedFor >= MAX_VANISHED_TICKS;
                if (!wantsVanish || timeUp) {
                    reappear(player);
                    if (vanishedFor >= COOLDOWN_AFTER_TICKS) {
                        readyAt.put(id, ticks + COOLDOWN_TICKS);
                    }
                    if (!sync(player) && timeUp) {
                        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.sneak_freeze.expired", COOLDOWN_TICKS / 20), true);
                    }
                } else if (ticks % INVISIBILITY_REFRESH_TICKS == 0) {
                    RuleEffects.refresh(player, MobEffects.INVISIBILITY, 0, INVISIBILITY_TICKS, false);
                }
            } else if (wantsVanish) {
                int wait = readyAt.getOrDefault(id, 0) - ticks;
                if (wait <= 0) {
                    vanish(player);
                } else if (wait % 20 == 0 && !sync(player)) {
                    player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.sneak_freeze.cooldown", wait / 20), true);
                }
            }
            if (ticks % SYNC_INTERVAL_TICKS == 0) {
                sync(player);
            }
        }
    }

    /**
     * Sends the player's state: vanished with the time left, cooling down with the time left, or ready (the meter shows
     * that briefly after a cooldown and stays folded otherwise). False when their client cannot show it.
     */
    private boolean sync(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean visible = GameContext.isInField(player);
        if (VANISHED.contains(id)) {
            int left = MAX_VANISHED_TICKS - (ticks - vanishedAt.getOrDefault(id, ticks));
            return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.VANISH_ACTIVE, 1,
                    left, MAX_VANISHED_TICKS, visible);
        }
        Integer ready = readyAt.get(id);
        if (ready != null && ready > ticks) {
            return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.VANISH_COOLING, 1,
                    ready - ticks, COOLDOWN_TICKS, visible);
        }
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.VANISH_READY, 1, 0, 1, visible);
    }

    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        boolean fromSomeone = source.getEntity() != null || source.getDirectEntity() != null;
        if (fromSomeone && victim instanceof ServerPlayer victimPlayer && VANISHED.contains(victimPlayer.getUUID())) {
            return 0.0F;
        }
        if (source.getEntity() instanceof ServerPlayer attacker && VANISHED.contains(attacker.getUUID())) {
            return 0.0F;
        }
        return amount;
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        if (VANISHED.contains(player.getUUID())) {
            reappear(player);
        }
        readyAt.remove(player.getUUID());
        // Leaving the fight: the meter folds away for this player only.
        HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, 0, 1, 0, 1, false);
    }

    @Override
    public void onStop(GameContext context) {
        VANISHED.clear();
        vanishedAt.clear();
        readyAt.clear();
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.SNEAK_FREEZE);
    }

    private void vanish(ServerPlayer player) {
        VANISHED.add(player.getUUID());
        vanishedAt.put(player.getUUID(), ticks);
        RuleEffects.refresh(player, MobEffects.INVISIBILITY, 0, INVISIBILITY_TICKS, false);
        if (!sync(player)) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.sneak_freeze.frozen"), true);
        }
    }

    private void reappear(ServerPlayer player) {
        VANISHED.remove(player.getUUID());
        vanishedAt.remove(player.getUUID());
    }
}
