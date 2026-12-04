package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameContext;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * Stand still for one second and you glow (team-coloured) until five seconds after you move again. Every second a
 * runner keeps still also adds {@link #SPEED_PER_STILL_SECOND_TICKS} of Speed V to every hunter, up to
 * {@link #MAX_SPEED_TICKS} left; two runners standing still add twice as much.
 *
 * <p>The glow lasts {@link #GLOW_TICKS} and is refreshed every tick while the player keeps still. When it faded within
 * half a second of moving, stopping for a moment cost nothing; now hiding still gives the spot away for a while. It
 * cannot outlive the card by more than those five seconds. Nothing is removed explicitly: that used to delete glowing
 * from other sources too, such as the killer highlight or a spectral arrow. The same goes for the hunters' speed, which
 * runs out on its own, at most {@link #MAX_SPEED_TICKS} after the card.</p>
 *
 * <p>A glow alone did little against a runner hiding far away; the speed lets the hunters close in on the light.</p>
 */
public class StillGlowRule implements WildcardRule {
    private static final int STILL_THRESHOLD_TICKS = 20;
    private static final double MOVE_THRESHOLD_SQUARED = 0.0004;
    private static final int GLOW_TICKS = 5 * 20;
    public static final int SPEED_AMPLIFIER = 4;
    public static final int SPEED_PER_STILL_SECOND_TICKS = 2 * 20;
    public static final int MAX_SPEED_TICKS = 30 * 20;

    private final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private final Map<UUID, Integer> stillTicks = new HashMap<>();
    private final Set<UUID> glowing = new HashSet<>();

    @Override
    public void onStart(GameContext context) {
        lastPositions.clear();
        stillTicks.clear();
        glowing.clear();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        int stillRunnerSeconds = 0;
        for (ServerPlayer player : context.getActiveParticipants()) {
            UUID id = player.getUUID();
            Vec3 pos = player.position();
            Vec3 last = lastPositions.put(id, pos);
            boolean moved = last == null || last.distanceToSqr(pos) > MOVE_THRESHOLD_SQUARED;
            int still = moved ? 0 : stillTicks.getOrDefault(id, 0) + 1;
            stillTicks.put(id, still);

            if (still >= STILL_THRESHOLD_TICKS) {
                RuleEffects.refresh(player, MobEffects.GLOWING, 0, GLOW_TICKS, false);
                FxMarks.tag(player, HunterWildcardText.wildcardNameKey(WildcardIds.STILL_GLOW), GLOW_TICKS);
                if (glowing.add(id)) {
                    player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.still_glow.glowing"), true);
                }
            } else if (moved) {
                glowing.remove(id);
            }
            if (still > 0 && still % STILL_THRESHOLD_TICKS == 0 && context.getTeamManager().isRunner(player)) {
                stillRunnerSeconds++;
            }
        }
        if (stillRunnerSeconds > 0) {
            for (ServerPlayer hunter : context.getActiveHunters()) {
                addSpeed(hunter, stillRunnerSeconds * SPEED_PER_STILL_SECOND_TICKS);
            }
        }
    }

    /**
     * Adds to the Speed V the hunter has left, up to {@link #MAX_SPEED_TICKS}. What is left is read from the effect
     * itself, so speed lost on death is not paid out again.
     */
    private static void addSpeed(ServerPlayer hunter, int ticks) {
        MobEffectInstance current = hunter.getEffect(MobEffects.SPEED);
        int left = current != null && current.getAmplifier() == SPEED_AMPLIFIER ? current.getDuration() : 0;
        hunter.addEffect(new MobEffectInstance(MobEffects.SPEED, Math.min(MAX_SPEED_TICKS, left + ticks), SPEED_AMPLIFIER,
                false, true, true));
        // Told once per stretch; a hunter already faster from elsewhere keeps that effect on top and is not told.
        if (left == 0 && (current == null || current.getAmplifier() < SPEED_AMPLIFIER)) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.still_glow.hunter_speed"), true);
        }
    }

    @Override
    public void onStop(GameContext context) {
        lastPositions.clear();
        stillTicks.clear();
        glowing.clear();
    }
}
