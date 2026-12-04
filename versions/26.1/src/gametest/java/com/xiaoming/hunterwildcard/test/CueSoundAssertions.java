package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.wildcard.rules.BloodRageRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HunterRadarRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SpaceShiftRule;
import java.util.Random;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * A card's cue for one player must reach that player and nobody else. {@code playSound} on a server player sends the
 * sound to everyone nearby except that player (vanilla expects the player's own client to have played it already):
 * the runner never heard the hunter radar while the hunter next to them did, and a player on their own heard no
 * Space Shift countdown at all.
 *
 * <p>Two stand-in players record every packet the server sends them ({@link PacketRecorder}), so the checks do not
 * depend on a sound device.</p>
 */
final class CueSoundAssertions {
    private CueSoundAssertions() {
    }

    static void run(MinecraftServer server) {
        Vec3 home = server.getPlayerList().getPlayers().getFirst().position().add(0.0, 0.0, 30.0);
        ServerPlayer runner = PacketRecorder.bot(server, "CueRunner", PlayerRole.RUNNER, home);
        ServerPlayer hunter = PacketRecorder.bot(server, "CueHunter", PlayerRole.HUNTER, home.add(3.0, 0.0, 0.0));
        try {
            GameContext context = new GameContext(server, new ModConfig(), teams(runner, hunter), new Random(7));
            radar(context, runner, hunter);
            heartbeat(context, runner, hunter);
            hunter.setPos(home.add(40.0, 0.0, 0.0));
            countdown(context, runner, hunter);
        } finally {
            for (ServerPlayer bot : new ServerPlayer[] {runner, hunter}) {
                TestBots.remove(server, bot);
                GameManager.getInstance().getTeamManager().remove(bot.getUUID());
            }
        }
    }

    /** A hunter three blocks away: the runner hears the warning, the hunter must not. */
    private static void radar(GameContext context, ServerPlayer runner, ServerPlayer hunter) {
        HunterRadarRule rule = new HunterRadarRule();
        rule.onStart(context);
        PacketRecorder.clear(runner, hunter);
        rule.onTick(context, 2400);
        int own = count(runner, SoundEvents.NOTE_BLOCK_BIT.value());
        int leaked = count(hunter, SoundEvents.NOTE_BLOCK_BIT.value());
        rule.onStop(context);
        check(own == 1, "The warned runner hears the radar beep once: " + own);
        check(leaked == 0, "The hunter beside the runner does not hear the runner's radar beep: " + leaked);
    }

    /** Last Stand arms at low health with a heartbeat for that player only. */
    private static void heartbeat(GameContext context, ServerPlayer runner, ServerPlayer hunter) {
        BloodRageRule rule = new BloodRageRule();
        rule.onStart(context);
        float health = runner.getHealth();
        runner.setHealth(2.0F);
        PacketRecorder.clear(runner, hunter);
        rule.onTick(context, 2400);
        int own = count(runner, SoundEvents.WARDEN_HEARTBEAT);
        int leaked = count(hunter, SoundEvents.WARDEN_HEARTBEAT);
        rule.onStop(context);
        runner.setHealth(health);
        check(own == 1, "A player at low health hears the Last Stand heartbeat once: " + own);
        check(leaked == 0, "A player nearby does not hear someone else's heartbeat: " + leaked);
    }

    /** Each player on their own (the other is 40 blocks away) hears their own countdown, every second of it. */
    private static void countdown(GameContext context, ServerPlayer runner, ServerPlayer hunter) {
        SpaceShiftRule rule = new SpaceShiftRule();
        rule.onStart(context);
        int interval = context.getConfig().getSpaceShiftIntervalTicks();
        PacketRecorder.clear(runner, hunter);
        // Up to the tick before the shift itself, which would move both players.
        for (int i = 1; i < interval - 1; i++) {
            rule.onTick(context, 100_000);
        }
        int heardRunner = count(runner, SoundEvents.NOTE_BLOCK_PLING.value());
        int heardHunter = count(hunter, SoundEvents.NOTE_BLOCK_PLING.value());
        rule.onStop(context);
        check(heardRunner >= 3, "A player on their own hears the Space Shift countdown: " + heardRunner);
        check(heardRunner == heardHunter, "Both hear their own countdown and only it: " + heardRunner + " / " + heardHunter);
    }

    private static TeamManager teams(ServerPlayer runner, ServerPlayer hunter) {
        TeamManager teams = new TeamManager();
        teams.join(runner, PlayerRole.RUNNER);
        teams.join(hunter, PlayerRole.HUNTER);
        return teams;
    }

    private static int count(ServerPlayer player, SoundEvent sound) {
        int n = 0;
        for (Packet<?> packet : PacketRecorder.sent(player)) {
            if (packet instanceof ClientboundSoundPacket played && played.getSound().value() == sound) {
                n++;
            }
        }
        return n;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
