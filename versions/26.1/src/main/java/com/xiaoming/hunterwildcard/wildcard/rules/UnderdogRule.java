package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

/**
 * 「不屈」 (encounter deck): the side of the fight that is behind on health gets Resistance and Strength at
 * {@link com.xiaoming.hunterwildcard.config.ModConfig#underdogEffectLevel} for as long as it stays behind.
 *
 * <p>A side's health is the sum of the health (absorption included) of its players in the field, so a player alone
 * against two counts as behind until they are ahead on health. A side becomes the underdog once it trails by
 * {@link #MARGIN} or more and stays so until it has caught up, so the bonus does not flicker between the sides on
 * every hit. The effects are short and refreshed like every card effect; a player who stops being the underdog loses
 * exactly the instances this card gave.</p>
 */
public class UnderdogRule implements WildcardRule {
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.RESISTANCE, MobEffects.STRENGTH);
    /** Health (two hearts) a side must trail by before it counts as behind. */
    public static final float MARGIN = 4.0F;
    private static final int REFRESH_TICKS = 10;
    private static final int EFFECT_TICKS = 30;
    private PlayerRole behind;
    private int amplifier;

    @Override
    public void onStart(GameContext context) {
        behind = null;
        amplifier = Math.max(0, context.getConfig().underdogEffectLevel - 1);
        update(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % REFRESH_TICKS == 0) {
            update(context);
        }
    }

    /** A player who joins the fight (or comes back into it) changes the totals at once. */
    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        update(context);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        unboost(player);
        HunterWildcardPackets.sendCardMeter(player, WildcardIds.UNDERDOG, 0, 1, 0, 1, false);
    }

    @Override
    public void onStop(GameContext context) {
        for (ServerPlayer player : context.getParticipants()) {
            unboost(player);
        }
        behind = null;
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.UNDERDOG);
    }

    /** The side that gets the bonus now, or null while neither trails. */
    public PlayerRole behind() {
        return behind;
    }

    /** Total health of the players in the field; for tests. */
    public static float health(List<ServerPlayer> side) {
        float total = 0.0F;
        for (ServerPlayer player : side) {
            total += player.getHealth() + player.getAbsorptionAmount();
        }
        return total;
    }

    private void update(GameContext context) {
        List<ServerPlayer> hunters = context.getActiveHunters();
        List<ServerPlayer> runners = context.getActiveRunners();
        float hunterHealth = health(hunters);
        float runnerHealth = health(runners);
        PlayerRole next = behind;
        if (behind == PlayerRole.HUNTER && hunterHealth >= runnerHealth || behind == PlayerRole.RUNNER && runnerHealth >= hunterHealth) {
            next = null;
        }
        if (next == null && !hunters.isEmpty() && !runners.isEmpty()) {
            if (hunterHealth + MARGIN <= runnerHealth) {
                next = PlayerRole.HUNTER;
            } else if (runnerHealth + MARGIN <= hunterHealth) {
                next = PlayerRole.RUNNER;
            }
        }
        if (next != behind) {
            changeSide(context, next);
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            boolean boosted = behind != null && context.getTeamManager().getRole(player) == behind;
            if (boosted) {
                for (Holder<MobEffect> effect : EFFECTS) {
                    RuleEffects.refresh(player, effect, amplifier, EFFECT_TICKS, true);
                }
            }
            HunterWildcardPackets.sendCardMeter(player, WildcardIds.UNDERDOG, boosted ? 1 : 0, 1, 0, 1, true);
        }
    }

    private void changeSide(GameContext context, PlayerRole next) {
        for (ServerPlayer player : context.getParticipants()) {
            if (behind != null && context.getTeamManager().getRole(player) == behind) {
                unboost(player);
            }
        }
        behind = next;
        if (next == null) {
            return;
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            boolean own = context.getTeamManager().getRole(player) == next;
            player.sendSystemMessage(HunterWildcardText.translatable(own ? "msg.wildcard.underdog.own_side" : "msg.wildcard.underdog.other_side")
                    .withStyle(own ? ChatFormatting.GOLD : ChatFormatting.GRAY), true);
            if (own) {
                PlayerSounds.cue(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8F, 1.0F);
            }
        }
    }

    private void unboost(ServerPlayer player) {
        for (Holder<MobEffect> effect : EFFECTS) {
            RuleEffects.removeOwn(player, effect, amplifier);
        }
    }
}
