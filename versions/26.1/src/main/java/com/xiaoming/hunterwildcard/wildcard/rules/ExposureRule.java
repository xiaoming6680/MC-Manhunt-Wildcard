package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerSounds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * 「暴露」: every {@link com.xiaoming.hunterwildcard.config.ModConfig#exposureScanSeconds} (and once when the card
 * starts) a scan marks where every runner stands on the hunters' compass rail, whatever the distance. The marks stay
 * where the scan saw them until the next scan, so a runner can still slip away in between; each runner sees the spot
 * the hunters were shown and a countdown to the next scan.
 *
 * <p>A runner in another dimension is marked there; the hunters' rail shows marks of their own dimension only, so the
 * task line counts the runners the scan found elsewhere.</p>
 */
public class ExposureRule implements WildcardRule {
    /** Marks of the last scan, by runner. */
    private final Map<UUID, CardHintsPayload.Mark> seen = new HashMap<>();
    private int untilScan;

    @Override
    public void onStart(GameContext context) {
        seen.clear();
        scan(context);
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        untilScan--;
        if (untilScan <= 0) {
            if (remainingTicks > 0) {
                scan(context);
            }
        } else if (untilScan % 20 == 0) {
            sendHints(context);
        }
    }

    /** A player back in the field gets the last scan's marks at once. */
    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        sendHints(context);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        seen.remove(player.getUUID());
        CardHintsPayload.clear(player);
    }

    @Override
    public void onStop(GameContext context) {
        seen.clear();
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            CardHintsPayload.clear(player);
        }
    }

    /** Seconds until the next scan; for tests and the task line. */
    public int secondsToScan() {
        return Math.max(0, (untilScan + 19) / 20);
    }

    /** The marks of the last scan; for tests. */
    public List<CardHintsPayload.Mark> lastScan() {
        return List.copyOf(seen.values());
    }

    private void scan(GameContext context) {
        untilScan = Math.max(20, context.getConfig().exposureScanSeconds * 20);
        seen.clear();
        List<ServerPlayer> runners = context.getActiveRunners();
        for (ServerPlayer runner : runners) {
            seen.put(runner.getUUID(), new CardHintsPayload.Mark(CardHintsPayload.EXPOSED, runner.level().dimension().identifier().toString(),
                    runner.getBlockX(), runner.getBlockZ(), runner.getName().getString()));
            runner.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.exposure.scanned_runner", secondsToScan())
                    .withStyle(ChatFormatting.RED), true);
            PlayerSounds.cue(runner, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.0F);
        }
        for (ServerPlayer hunter : context.getActiveHunters()) {
            hunter.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.exposure.scanned_hunter", runners.size())
                    .withStyle(ChatFormatting.GOLD), true);
            PlayerSounds.cue(hunter, SoundEvents.BEACON_POWER_SELECT, 0.8F, 1.6F);
        }
        sendHints(context);
    }

    private void sendHints(GameContext context) {
        int seconds = secondsToScan();
        for (ServerPlayer hunter : context.getActiveHunters()) {
            String dimension = hunter.level().dimension().identifier().toString();
            int elsewhere = 0;
            for (CardHintsPayload.Mark mark : seen.values()) {
                if (!mark.dimension().equals(dimension)) {
                    elsewhere++;
                }
            }
            String task = elsewhere > 0
                    ? HunterWildcardText.spec("hud.card_task.exposure.hunter_elsewhere", seconds, elsewhere)
                    : HunterWildcardText.spec("hud.card_task.exposure.hunter", seconds);
            CardHintsPayload.send(hunter, new ArrayList<>(seen.values()), task);
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            CardHintsPayload.Mark mark = seen.get(runner.getUUID());
            List<CardHintsPayload.Mark> own = mark == null ? List.of()
                    : List.of(new CardHintsPayload.Mark(CardHintsPayload.EXPOSED_SELF, mark.dimension(), mark.x(), mark.z(), ""));
            CardHintsPayload.send(runner, own, HunterWildcardText.spec("hud.card_task.exposure.runner", seconds));
        }
    }
}
