package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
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
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 「潜行冻结」 (encounter deck): for the players of the fight, sneaking freezes you in place for at most five seconds: invisible and safe from other players and mobs, but
 * you cannot move, attack, use items or place blocks. Standing up ends it; a freeze of half a second or more is
 * followed by a fifteen-second cooldown.
 *
 * <p>Falls, the void, lava and commands still hurt a frozen player. Invisibility is short and refreshed while
 * frozen, so it fades by itself on thawing instead of being removed (which also deleted invisibility potions).</p>
 *
 * <p>The freeze and the cooldown run as a card meter under the wildcard card, sent when the state changes and once a
 * second; a client without it is told in the action bar.</p>
 */
public class SneakFreezeRule implements WildcardRule {
    private static final Identifier MODIFIER_ID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "sneak_freeze");
    private static final int MAX_FROZEN_TICKS = 5 * 20;
    private static final int COOLDOWN_TICKS = 15 * 20;
    private static final int COOLDOWN_AFTER_TICKS = 10;
    private static final int INVISIBILITY_REFRESH_TICKS = 2;
    private static final int INVISIBILITY_TICKS = 6;
    private static final int SYNC_INTERVAL_TICKS = 20;

    /**
     * Read by the interaction callbacks in GameManager. Shared by the fight's instance and the round's (debug) one,
     * which never run at once: a card the round plays is not drawn for a fight.
     */
    private static final Set<UUID> FROZEN = new HashSet<>();

    private final Map<UUID, Integer> frozenAt = new HashMap<>();
    private final Map<UUID, Integer> readyAt = new HashMap<>();
    private int ticks;

    public static boolean isFrozen(Player player) {
        return FROZEN.contains(player.getUUID());
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        FROZEN.clear();
        frozenAt.clear();
        readyAt.clear();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        for (ServerPlayer player : context.getParticipants()) {
            UUID id = player.getUUID();
            boolean wantsFreeze = GameContext.isInField(player) && player.isShiftKeyDown();
            Integer ready = readyAt.get(id);
            if (ready != null && ticks >= ready) {
                readyAt.remove(id);
                sync(player);
            }
            if (FROZEN.contains(id)) {
                int frozenFor = ticks - frozenAt.getOrDefault(id, ticks);
                boolean timeUp = frozenFor >= MAX_FROZEN_TICKS;
                if (!wantsFreeze || timeUp) {
                    thaw(player);
                    if (frozenFor >= COOLDOWN_AFTER_TICKS) {
                        readyAt.put(id, ticks + COOLDOWN_TICKS);
                    }
                    if (!sync(player) && timeUp) {
                        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.sneak_freeze.expired", COOLDOWN_TICKS / 20), true);
                    }
                } else if (ticks % INVISIBILITY_REFRESH_TICKS == 0) {
                    RuleEffects.refresh(player, MobEffects.INVISIBILITY, 0, INVISIBILITY_TICKS, false);
                }
            } else if (wantsFreeze) {
                int wait = readyAt.getOrDefault(id, 0) - ticks;
                if (wait <= 0) {
                    freeze(player);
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
     * Sends the player's state: frozen with the time left, cooling down with the time left, or ready (the meter shows
     * that briefly after a cooldown and stays folded otherwise). False when their client cannot show it.
     */
    private boolean sync(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean visible = GameContext.isInField(player);
        if (FROZEN.contains(id)) {
            int left = MAX_FROZEN_TICKS - (ticks - frozenAt.getOrDefault(id, ticks));
            return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.FREEZE_FROZEN, 1,
                    left, MAX_FROZEN_TICKS, visible);
        }
        Integer ready = readyAt.get(id);
        if (ready != null && ready > ticks) {
            return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.FREEZE_COOLING, 1,
                    ready - ticks, COOLDOWN_TICKS, visible);
        }
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.FREEZE_READY, 1, 0, 1, visible);
    }

    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        boolean fromSomeone = source.getEntity() != null || source.getDirectEntity() != null;
        if (fromSomeone && victim instanceof ServerPlayer victimPlayer && FROZEN.contains(victimPlayer.getUUID())) {
            return 0.0F;
        }
        if (source.getEntity() instanceof ServerPlayer attacker && FROZEN.contains(attacker.getUUID())) {
            return 0.0F;
        }
        return amount;
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        if (FROZEN.contains(player.getUUID())) {
            thaw(player);
        }
        readyAt.remove(player.getUUID());
        // Leaving the fight: the meter folds away for this player only.
        HunterWildcardPackets.sendCardMeter(player, WildcardIds.SNEAK_FREEZE, 0, 1, 0, 1, false);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            if (FROZEN.contains(player.getUUID())) {
                thaw(player);
            }
        }
        FROZEN.clear();
        frozenAt.clear();
        readyAt.clear();
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.SNEAK_FREEZE);
    }

    private void freeze(ServerPlayer player) {
        FROZEN.add(player.getUUID());
        frozenAt.put(player.getUUID(), ticks);
        addLock(player, Attributes.MOVEMENT_SPEED);
        addLock(player, Attributes.JUMP_STRENGTH);
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
        player.needsSync = true;
        RuleEffects.refresh(player, MobEffects.INVISIBILITY, 0, INVISIBILITY_TICKS, false);
        if (!sync(player)) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.sneak_freeze.frozen"), true);
        }
    }

    private void thaw(ServerPlayer player) {
        FROZEN.remove(player.getUUID());
        frozenAt.remove(player.getUUID());
        removeLock(player, Attributes.MOVEMENT_SPEED);
        removeLock(player, Attributes.JUMP_STRENGTH);
    }

    private static void addLock(ServerPlayer player, Holder<Attribute> attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && !instance.hasModifier(MODIFIER_ID)) {
            instance.addTransientModifier(new AttributeModifier(MODIFIER_ID, -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeLock(ServerPlayer player, Holder<Attribute> attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.hasModifier(MODIFIER_ID)) {
            instance.removeModifier(MODIFIER_ID);
        }
    }
}
