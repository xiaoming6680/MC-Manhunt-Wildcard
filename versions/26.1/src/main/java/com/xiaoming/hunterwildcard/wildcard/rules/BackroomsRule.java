package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.backrooms.BackroomsDimension;
import com.xiaoming.hunterwildcard.backrooms.BackroomsSession;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.fx.FxMarks;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "Backrooms!": everyone drops into the yellow maze. Every twenty seconds everyone in it glows for five
 * seconds (hunters red, runners blue), so both sides learn where the other is; hunters keep their compass.
 * Finding a hole in the floor sends you home; once a whole side is out, the wildcard ends and everyone sinks back.
 *
 * <p>Everyone in the maze sees under the wildcard card how long until the next reveal and, during it, how long it lasts
 * (a countdown meter), refreshed every second; a client without it is told of each reveal in the action bar.</p>
 */
public class BackroomsRule implements WildcardRule {
    private static final int GLOW_INTERVAL_TICKS = 20 * 20;
    private static final int GLOW_TICKS = 100;
    private static final int PLACED_BLOCK_TTL_TICKS = 20 * 10;
    private static final int SIDE_CHECK_INTERVAL_TICKS = 20;

    private final List<PlacedBlock> placedBlocks = new ArrayList<>();
    private int ticks;

    @Override
    public int getDurationTicks(ModConfig config, Random random) {
        return config.getBackroomsDurationTicks();
    }

    @Override
    public void onStart(GameContext context) {
        ticks = 0;
        placedBlocks.clear();
        // Glow colour comes from the round-wide scoreboard teams: hunters red, runners blue.
        BackroomsSession.begin(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        ticks++;
        if (ticks % GLOW_INTERVAL_TICKS == 0) {
            for (ServerPlayer participant : context.getParticipants()) {
                if (BackroomsDimension.isInBackrooms(participant)) {
                    participant.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false, false));
                    FxMarks.tag(participant, HunterWildcardText.wildcardNameKey(WildcardIds.BACKROOMS), GLOW_TICKS);
                    if (!meter(participant)) {
                        participant.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.backrooms.glow", GLOW_TICKS / 20).withStyle(ChatFormatting.YELLOW), true);
                    }
                    PlayerSounds.cue(participant, SoundEvents.NOTE_BLOCK_BIT, 0.8F, 1.5F);
                } else {
                    meter(participant);
                }
            }
        } else if (ticks % 20 == 0) {
            for (ServerPlayer participant : context.getParticipants()) {
                meter(participant);
            }
        }

        if (!placedBlocks.isEmpty()) {
            Iterator<PlacedBlock> iterator = placedBlocks.iterator();
            while (iterator.hasNext()) {
                PlacedBlock placed = iterator.next();
                if (ticks < placed.expireTick) {
                    continue;
                }
                ServerLevel world = context.getServer().getLevel(placed.worldKey);
                if (world != null && world.getBlockState(placed.pos).is(placed.state.getBlock())) {
                    world.removeBlock(placed.pos, false);
                }
                iterator.remove();
            }
        }

        if (ticks % SIDE_CHECK_INTERVAL_TICKS == 0 && BackroomsSession.isActive() && ticks > BackroomsSession.ENTRY_TELEPORT_AT + 20) {
            if (BackroomsSession.sideFullyOut(context, PlayerRole.HUNTER) || BackroomsSession.sideFullyOut(context, PlayerRole.RUNNER)) {
                context.getServer().getPlayerList().broadcastSystemMessage(
                        HunterWildcardText.prefixed(HunterWildcardText.translatable("msg.wildcard.backrooms.side_out")), false);
                GameManager.getInstance().requestWildcardStop();
                ticks = 0; // stop is applied after this tick; don't spam the message meanwhile
            }
        }
    }

    @Override
    public void onBlockPlaced(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        if (BackroomsDimension.isBackrooms(world)) {
            placedBlocks.add(new PlacedBlock(world.dimension(), pos.immutable(), state, ticks + PLACED_BLOCK_TTL_TICKS));
        }
    }

    /**
     * The time to the next reveal, or what is left of the current one, for a player in the maze (folded for anyone
     * else); false when the player's client cannot show it.
     */
    private boolean meter(ServerPlayer player) {
        int cycle = ticks % GLOW_INTERVAL_TICKS;
        boolean revealed = ticks >= GLOW_INTERVAL_TICKS && cycle < GLOW_TICKS;
        return HunterWildcardPackets.sendCardMeter(player, WildcardIds.BACKROOMS,
                revealed ? HunterWildcardPackets.COUNTDOWN_ACTIVE : HunterWildcardPackets.COUNTDOWN_NEXT, 1,
                revealed ? GLOW_TICKS - cycle : GLOW_INTERVAL_TICKS - cycle, revealed ? GLOW_TICKS : GLOW_INTERVAL_TICKS,
                BackroomsDimension.isInBackrooms(player));
    }

    @Override
    public void onStop(GameContext context) {
        HunterWildcardPackets.clearCardMeter(context.getServer(), WildcardIds.BACKROOMS);
        for (PlacedBlock placed : placedBlocks) {
            ServerLevel world = context.getServer().getLevel(placed.worldKey);
            if (world != null && world.getBlockState(placed.pos).is(placed.state.getBlock())) {
                world.removeBlock(placed.pos, false);
            }
        }
        placedBlocks.clear();
        BackroomsSession.end(context);
    }

    private record PlacedBlock(ResourceKey<Level> worldKey, BlockPos pos, BlockState state, int expireTick) {
    }
}
