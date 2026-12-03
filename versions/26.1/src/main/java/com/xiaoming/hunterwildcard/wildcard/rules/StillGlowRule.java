package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.RuleEffects;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * Stand still for one second and you glow (team-coloured) until five seconds after you move again.
 *
 * <p>The glow lasts {@link #GLOW_TICKS} and is refreshed every tick while the player keeps still. When it faded within
 * half a second of moving, stopping for a moment cost nothing; now hiding still gives the spot away for a while. It
 * cannot outlive the card by more than those five seconds. Nothing is removed explicitly: that used to delete glowing
 * from other sources too, such as the killer highlight or a spectral arrow.</p>
 */
public class StillGlowRule implements WildcardRule {
    private static final int STILL_THRESHOLD_TICKS = 20;
    private static final double MOVE_THRESHOLD_SQUARED = 0.0004;
    private static final int GLOW_TICKS = 5 * 20;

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
        for (ServerPlayer player : context.getActiveParticipants()) {
            UUID id = player.getUUID();
            Vec3 pos = player.position();
            Vec3 last = lastPositions.put(id, pos);
            boolean moved = last == null || last.distanceToSqr(pos) > MOVE_THRESHOLD_SQUARED;
            int still = moved ? 0 : stillTicks.getOrDefault(id, 0) + 1;
            stillTicks.put(id, still);

            if (still >= STILL_THRESHOLD_TICKS) {
                RuleEffects.refresh(player, MobEffects.GLOWING, 0, GLOW_TICKS, false);
                if (glowing.add(id)) {
                    player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.still_glow.glowing"), true);
                }
            } else if (moved) {
                glowing.remove(id);
            }
        }
    }

    @Override
    public void onStop(GameContext context) {
        lastPositions.clear();
        stillTicks.clear();
        glowing.clear();
    }
}
