package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * After a thirty-second warning, players in the field switch to one exact cardinal gravity frame.
 * Camera, collision, movement and landing share that frame on the client and server.
 *
 * <p>The warning counts down under the wildcard card (a countdown meter), refreshed every second; a client without it
 * counts down in the action bar. The last five seconds also beep.</p>
 *
 * <p>Only players in the field are tilted: death-wait and out spectators fly freely and are turned
 * upright by {@link WorldTiltPhysics#tick}. A player who comes back during the card is tilted again.</p>
 */
public class WorldTiltRule implements WildcardRule {
    private static final int TILT_DELAY_TICKS = 30 * 20;
    /** The first thirty seconds are only the warning; a card shorter than this would end before anyone tilts. */
    private static final int MIN_TILTED_TICKS = 60 * 20;
    private static final int TRANSITION_TICKS = 1;
    private static final int RESYNC_INTERVAL_TICKS = 100;
    private static final int RETRY_INTERVAL_TICKS = 10;

    private int ticks;
    private boolean tilted;
    private double dirX;
    private double dirZ;

    @Override
    public int getDurationTicks(ModConfig config, Random random) {
        return Math.max(WildcardRule.super.getDurationTicks(config, random), TILT_DELAY_TICKS + MIN_TILTED_TICKS);
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        tilted = false;
        double angle = context.getRandom().nextInt(4) * Math.PI / 2.0;
        dirX = Math.round(Math.cos(angle));
        dirZ = Math.round(Math.sin(angle));
        for (ServerPlayer player : context.getParticipants()) {
            countdown(player, TILT_DELAY_TICKS);
        }
    }

    /** The time left to the tilt under the card; false when the player's client cannot show it. */
    private static boolean countdown(ServerPlayer player, int remainingTicks) {
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.WORLD_TILT, HunterWildcardPackets.COUNTDOWN_NEXT, 1,
                remainingTicks, TILT_DELAY_TICKS, true);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (tilted) {
            for (ServerPlayer player : context.getActiveParticipants()) {
                if (WorldTiltPhysics.gravity(player) == null) {
                    // Came back into the field (respawn) or had no room so far.
                    if (ticks % RETRY_INTERVAL_TICKS == 0) WorldTiltPhysics.set(player, true, TRANSITION_TICKS, dirX, dirZ);
                    continue;
                }
                TiltFrame.unstick(player);
                if (ticks % RESYNC_INTERVAL_TICKS == 0) {
                    HunterWildcardPackets.sendWorldTilt(player, true, 1, dirX, dirZ);
                }
            }
            return;
        }

        int remaining = TILT_DELAY_TICKS - ticks;
        if (remaining > 0) {
            if (remaining % 20 == 0) {
                int seconds = remaining / 20;
                for (ServerPlayer player : context.getParticipants()) {
                    if (!countdown(player, remaining)) {
                        player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.world_tilt.countdown", seconds)
                                .withStyle(seconds <= 5 ? ChatFormatting.RED : ChatFormatting.YELLOW), true);
                    }
                    if (seconds <= 5) {
                        PlayerSounds.cue(player, SoundEvents.NOTE_BLOCK_BASS, 1.0F, 0.6F);
                    }
                }
            }
            return;
        }

        tilted = true;
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.WORLD_TILT);
        for (ServerPlayer player : context.getActiveParticipants()) {
            WorldTiltPhysics.set(player, true, TRANSITION_TICKS, dirX, dirZ);
        }
        for (ServerPlayer player : context.getParticipants()) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.world_tilt.tilted").withStyle(ChatFormatting.RED), true);
            PlayerSounds.cue(player, SoundEvents.ENDER_DRAGON_GROWL, 1.0F, 0.6F);
            PlayerSounds.cue(player, SoundEvents.ANVIL_LAND, 0.8F, 0.5F);
        }
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        // Gravity is synced data, not saved with the player: whoever leaves sideways must be put upright now,
        // or they rejoin with a sideways position inside an upright body.
        if (WorldTiltPhysics.gravity(player) != null && !WorldTiltPhysics.set(player, false, TRANSITION_TICKS, 0, 0)) {
            WorldTiltPhysics.forceUpright(player);
        }
    }

    @Override
    public void onStop(GameContext context) {
        WorldTiltPhysics.stop(TRANSITION_TICKS);
        tilted = false;
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.WORLD_TILT);
    }
}
