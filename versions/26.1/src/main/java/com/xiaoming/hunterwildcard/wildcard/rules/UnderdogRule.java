package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Underdog: on each side, the player who died most this round gets more maximum health plus Resistance, Strength
 * and Speed until the card ends. A tie goes to the one with less armour; when nobody on a side has died, the one
 * with the least armour is chosen.
 *
 * <p>The health bonus is a transient attribute modifier (re-applied after a respawn, which builds a new player
 * entity); the effects are short and refreshed like every card effect.</p>
 */
public class UnderdogRule implements WildcardRule {
    private static final Identifier HEALTH_ID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "underdog_health");
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.RESISTANCE, MobEffects.STRENGTH, MobEffects.SPEED);
    private static final int REFRESH_TICKS = 10;
    private static final int EFFECT_TICKS = 30;
    private final Set<UUID> chosen = new HashSet<>();
    private int amplifier;

    @Override
    public void onStart(GameContext context) {
        chosen.clear();
        amplifier = context.getConfig().underdogEffectLevel - 1;
        var log = GameManager.getInstance().getRoundLog();
        ToIntFunction<ServerPlayer> deaths = player -> log.deaths(player.getUUID());
        ServerPlayer hunter = pick(context.getActiveHunters(), deaths);
        ServerPlayer runner = pick(context.getActiveRunners(), deaths);
        for (ServerPlayer player : new ServerPlayer[]{hunter, runner}) {
            if (player != null) {
                chosen.add(player.getUUID());
                boost(context, player, true);
            }
        }
        Component hunterName = hunter == null ? HunterWildcardText.translatable("msg.wildcard.underdog.nobody") : hunter.getName();
        Component runnerName = runner == null ? HunterWildcardText.translatable("msg.wildcard.underdog.nobody") : runner.getName();
        Component message = HunterWildcardText.translatable("msg.wildcard.underdog.chosen", hunterName, runnerName)
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : context.getParticipants()) {
            player.sendSystemMessage(message, false);
        }
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % REFRESH_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            if (chosen.contains(player.getUUID())) {
                boost(context, player, false);
            }
        }
    }

    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        if (chosen.contains(player.getUUID())) {
            boost(context, player, true);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        unboost(player);
        chosen.remove(player.getUUID());
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            if (chosen.contains(player.getUUID())) {
                unboost(player);
            }
        }
        chosen.clear();
    }

    public boolean isChosen(ServerPlayer player) {
        return chosen.contains(player.getUUID());
    }

    /** Most deaths first, then least armour; null for an empty side. */
    public static ServerPlayer pick(List<ServerPlayer> side, ToIntFunction<ServerPlayer> deaths) {
        ServerPlayer best = null;
        for (ServerPlayer player : side) {
            if (best == null) {
                best = player;
                continue;
            }
            int d = deaths.applyAsInt(player);
            int bestD = deaths.applyAsInt(best);
            if (d > bestD || d == bestD && player.getArmorValue() < best.getArmorValue()) {
                best = player;
            }
        }
        return best;
    }

    private void boost(GameContext context, ServerPlayer player, boolean heal) {
        ModConfig config = context.getConfig();
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null && config.underdogHealthPercent > 100 && !health.hasModifier(HEALTH_ID)) {
            health.addOrUpdateTransientModifier(new AttributeModifier(HEALTH_ID, config.underdogHealthPercent / 100.0 - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            heal = true;
        }
        if (heal) {
            player.setHealth(player.getMaxHealth());
        }
        for (Holder<MobEffect> effect : EFFECTS) {
            RuleEffects.refresh(player, effect, amplifier, EFFECT_TICKS, true);
        }
    }

    private void unboost(ServerPlayer player) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.removeModifier(HEALTH_ID);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        for (Holder<MobEffect> effect : EFFECTS) {
            RuleEffects.removeOwn(player, effect, amplifier);
        }
    }
}
