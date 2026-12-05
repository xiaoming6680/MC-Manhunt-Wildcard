package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.fx.WorldFx;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/**
 * 「背水一战」 (encounter deck): for the players of the fight, at four hearts or less every melee hit you land on an
 * opponent or a mob deals more damage ({@link com.xiaoming.hunterwildcard.config.ModConfig#bloodRageDamagePercent},
 * double by default; not on the ender dragon), and you glow for everyone to see. Runners sit that low far more often
 * than hunters, so without the glow the card leaned their way; now a raging player is also a marked one. While raging a
 * player sees a band under the wildcard card (a card meter); a client without it is told in the action bar.
 *
 * <p>The hits used to be lethal, which settled a fight with one swing; a multiplier keeps the comeback without that.</p>
 */
public class BloodRageRule implements WildcardRule {
    /** Health (four hearts) at or below which hits on opponents hit harder; three hearts came too rarely to matter. */
    public static final float RAGE_HEALTH = 8.0F;
    private static final int CHECK_INTERVAL_TICKS = 5;
    /** Refreshed every check, so the glow ends within half a second of healing above the threshold. */
    private static final int GLOW_TICKS = 10;
    private static final int SYNC_INTERVAL_TICKS = 20;

    /** Blood red motes for clients without the mod. */
    private static final DustParticleOptions RAGE_DUST = new DustParticleOptions(0xE0242A, 1.2F);

    private final Set<UUID> raging = new HashSet<>();

    @Override
    public void onStart(GameContext context) {
        raging.clear();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        if (remainingTicks % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            boolean low = player.isAlive() && player.getHealth() <= RAGE_HEALTH;
            UUID id = player.getUUID();
            if (low && raging.add(id)) {
                if (!sync(player)) {
                    player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.blood_rage.armed",
                            multiplier(context.getConfig().bloodRageDamagePercent)).withStyle(ChatFormatting.DARK_RED), true);
                }
                PlayerSounds.cue(player, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.2F);
            } else if (!low && raging.remove(id) && !sync(player)) {
                player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.blood_rage.calmed").withStyle(ChatFormatting.GRAY), true);
            }
            if (low) {
                RuleEffects.refresh(player, MobEffects.GLOWING, 0, GLOW_TICKS, false);
                FxMarks.tag(player, HunterWildcardText.wildcardNameKey(WildcardIds.BLOOD_RAGE), GLOW_TICKS);
                // Clients with the mod draw a red pulse around the player instead (FxMarks).
                FxMarks.rage(player, GLOW_TICKS);
            }
            if (low && player.level() instanceof ServerLevel world) {
                WorldFx.vanillaParticles(world, FxMarksPayload.TYPE, RAGE_DUST, player.position().add(0.0, 1.0, 0.0), 3, 0.3, 0.5, 0.0);
            }
        }
        // Once a second for everyone still raging, so the band also folds while they are dead or watching.
        if (remainingTicks % SYNC_INTERVAL_TICKS == 0) {
            for (ServerPlayer player : context.getParticipants()) {
                if (raging.contains(player.getUUID())) {
                    sync(player);
                }
            }
        }
    }

    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        // Melee hits on an opposing player or on a mob. Arrows, teammates and the ender dragon are out of scope: harder
        // hits would shorten the dragon fight, the runners' goal. Only by an attacker the card plays for: a fight's card
        // also sees hits on its members by players outside the fight.
        if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker && victim != attacker
                && attacker.isAlive() && attacker.getHealth() <= RAGE_HEALTH && !(victim instanceof EnderDragon)
                && context.includes(attacker)
                && (!(victim instanceof ServerPlayer target) || isOpponent(context, attacker, target))) {
            return amount * context.getConfig().bloodRageDamagePercent / 100.0F;
        }
        return amount;
    }

    /** The multiplier for the action bar: 200 percent reads "2", 250 reads "2.5". */
    static String multiplier(int percent) {
        return percent % 100 == 0 ? Integer.toString(percent / 100) : Double.toString(percent / 100.0);
    }

    private static boolean isOpponent(GameContext context, ServerPlayer attacker, ServerPlayer target) {
        var teams = context.getTeamManager();
        var a = teams.getRole(attacker);
        var b = teams.getRole(target);
        return a != null && b != null && a != b;
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        if (raging.remove(player.getUUID())) {
            sync(player);
        }
    }

    @Override
    public void onStop(GameContext context) {
        raging.clear();
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.BLOOD_RAGE);
    }

    /** Sends whether the player is raging; the band folds while they are out of the field. */
    private boolean sync(ServerPlayer player) {
        boolean rage = raging.contains(player.getUUID());
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.BLOOD_RAGE, rage ? 1 : 0, 1, 0, 1,
                rage && GameContext.isInField(player));
    }
}
