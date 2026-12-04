package com.xiaoming.hunterwildcard.game;

import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * The turning points of a running round, each shown as a band across the HUD ({@code MomentBanner} on the client):
 * the late game, a stalemate warning (to the two players only), a runner out and the last runner left, the first runner
 * in the Nether and in the End, and the end portal opening (once a round). They travel as HUD feedback in
 * {@link HunterWildcardPackets#MOMENT_STYLE}, the kind as the title and the line under the band as a spec.
 *
 * <p>Nothing here is news to anyone: the late game and runners going out are announced in chat and the kill feed, a
 * runner's dimension shows on the hunters' compass screen, and the game itself plays the end portal's opening sound to
 * every player. Only the side that opened the portal is told that it is on the compass rail.</p>
 */
public final class RoundMoments {
    public static final String LATE_GAME = "late_game";
    public static final String STALEMATE = "stalemate";
    public static final String RUNNER_OUT = "runner_out";
    public static final String LAST_RUNNER = "last_runner";
    public static final String NETHER = "nether";
    public static final String END_PORTAL = "end_portal";
    public static final String END = "end";
    /** Every kind, in the order the debug page plays them. */
    public static final List<String> KINDS = List.of(LATE_GAME, STALEMATE, RUNNER_OUT, LAST_RUNNER, NETHER, END_PORTAL, END);

    /** Runners' dimensions are looked at this often. */
    private static final int CHECK_TICKS = 10;

    private boolean nether;
    private boolean end;
    private boolean endPortal;
    private int ticks;

    public void reset() {
        nether = false;
        end = false;
        endPortal = false;
        ticks = 0;
    }

    /** One running tick: the first runner in the Nether, then in the End. */
    public void tick(GameContext context) {
        if (++ticks % CHECK_TICKS != 0 || nether && end) {
            return;
        }
        for (ServerPlayer runner : context.getActiveRunners()) {
            var dimension = runner.level().dimension();
            if (!nether && dimension.equals(Level.NETHER)) {
                nether = true;
                toAll(context.getServer(), NETHER, HunterWildcardText.spec("hud.moment.nether.line", PlayerUtil.displayNameSpec(runner)));
            } else if (!end && dimension.equals(Level.END)) {
                end = true;
                // Coming through the End's own portal also means the Nether is behind the runners.
                nether = true;
                toAll(context.getServer(), END, HunterWildcardText.spec("hud.moment.end.line", PlayerUtil.displayNameSpec(runner)));
            }
        }
    }

    /** The end portal opened; the opener's side learns it is on the compass rail. Once a round. */
    public void endPortalOpened(GameContext context, ServerPlayer opener) {
        if (endPortal) {
            return;
        }
        endPortal = true;
        PlayerRole side = context.getTeamManager().getRole(opener);
        for (ServerPlayer player : context.getServer().getPlayerList().getPlayers()) {
            boolean own = side != null && side == context.getTeamManager().getRole(player);
            send(player, END_PORTAL, own ? HunterWildcardText.spec("hud.moment.end_portal.own") : "");
        }
    }

    public static void lateGame(MinecraftServer server) {
        toAll(server, LATE_GAME, HunterWildcardText.spec("hud.moment.late_game.line"));
    }

    /** {@code player} and {@code other} have {@code seconds} left to fight before they go to a duel. */
    public static void stalemate(ServerPlayer player, ServerPlayer other, int seconds) {
        send(player, STALEMATE, HunterWildcardText.spec("hud.moment.stalemate.line", PlayerUtil.displayNameSpec(other), seconds));
    }

    /** {@code runner} is out and the round goes on with {@code left}, the runners not out (held seats included). */
    public static void runnerOut(GameContext context, ServerPlayer runner, List<UUID> left) {
        MinecraftServer server = context.getServer();
        String out = PlayerUtil.displayNameSpec(runner);
        if (left.size() == 1) {
            ServerPlayer last = server.getPlayerList().getPlayer(left.getFirst());
            toAll(server, LAST_RUNNER, last == null
                    ? HunterWildcardText.spec("hud.moment.last_runner.away", out)
                    : HunterWildcardText.spec("hud.moment.last_runner.line", out, PlayerUtil.displayNameSpec(last)));
        } else if (left.size() > 1) {
            toAll(server, RUNNER_OUT, HunterWildcardText.spec("hud.moment.runner_out.line", out, left.size()));
        }
    }

    private static void toAll(MinecraftServer server, String kind, String line) {
        HunterWildcardPackets.sendHudFeedback(server, kind, line, "", HunterWildcardPackets.MOMENT_STYLE);
    }

    private static void send(ServerPlayer player, String kind, String line) {
        HunterWildcardPackets.sendHudFeedback(player, kind, line, "", HunterWildcardPackets.MOMENT_STYLE);
    }
}
