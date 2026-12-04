package com.xiaoming.hunterwildcard.wildcard.rules;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「你是谁？」 (encounter deck): every player of the fight looks like Steve, name tags are hidden and every name reads as
 * "Player".
 * <p>
 * Server side this rule owns a scoreboard team (name tags off) and forces the display / tab-list name of the players
 * it holds ({@link #isAnonymous}) via mixins. The client swaps their skins for the default Steve: the fight's members
 * from the encounter sync, everyone while the card runs for the whole round (the debug page).
 * A player who joins the fight later is taken in; one who leaves it gets their name and team back.
 */
public class WhoAreYouRule implements WildcardRule {
    public static final String ID = "who_are_you";
    private static final String TEAM_NAME = "hw_anonymous";

    /** The players this card hides right now; read by the name mixins, possibly off the server thread. */
    private static final Set<UUID> ANONYMOUS = ConcurrentHashMap.newKeySet();

    private final Map<UUID, String> previousTeams = new HashMap<>();

    /** True while the card hides anyone. */
    public static boolean isActive() {
        return !ANONYMOUS.isEmpty();
    }

    public static boolean isAnonymous(ServerPlayer player) {
        return ANONYMOUS.contains(player.getUUID());
    }

    @Override
    public void onStart(GameContext context) {
        ANONYMOUS.clear();
        previousTeams.clear();
        MinecraftServer server = context.getServer();
        PlayerTeam team = team(server.getScoreboard());
        for (ServerPlayer player : context.getParticipants()) {
            hide(server.getScoreboard(), team, player);
        }
        refreshNames(server);
    }

    /** A player who joins the fight (or comes back into it) is hidden as well. */
    @Override
    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        if (!ANONYMOUS.contains(player.getUUID())) {
            MinecraftServer server = context.getServer();
            hide(server.getScoreboard(), team(server.getScoreboard()), player);
            refreshNames(server);
        }
    }

    private static PlayerTeam team(Scoreboard scoreboard) {
        PlayerTeam team = scoreboard.getPlayerTeam(TEAM_NAME);
        if (team == null) {
            team = scoreboard.addPlayerTeam(TEAM_NAME);
        }
        team.setNameTagVisibility(Team.Visibility.NEVER);
        // Everyone shares this team; vanilla would let both sides see each other through invisibility.
        team.setSeeFriendlyInvisibles(false);
        return team;
    }

    private void hide(Scoreboard scoreboard, PlayerTeam team, ServerPlayer player) {
        String holder = player.getScoreboardName();
        PlayerTeam current = scoreboard.getPlayersTeam(holder);
        if (current != null && !current.getName().equals(TEAM_NAME)) {
            previousTeams.put(player.getUUID(), current.getName());
        }
        scoreboard.addPlayerToTeam(holder, team);
        ANONYMOUS.add(player.getUUID());
    }

    @Override
    public void onStop(GameContext context) {
        ANONYMOUS.clear();
        MinecraftServer server = context.getServer();
        Scoreboard scoreboard = server.getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(TEAM_NAME);
        if (team != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                String holder = player.getScoreboardName();
                if (scoreboard.getPlayersTeam(holder) == team) {
                    scoreboard.removePlayerFromTeam(holder, team);
                }
                String previous = previousTeams.get(player.getUUID());
                // Someone who left the round during the card has no team to go back to.
                if (previous != null && context.getTeamManager().getRole(player) != null) {
                    PlayerTeam previousTeam = scoreboard.getPlayerTeam(previous);
                    if (previousTeam != null) {
                        scoreboard.addPlayerToTeam(holder, previousTeam);
                    }
                }
            }
            scoreboard.removePlayerTeam(team);
        }
        previousTeams.clear();

        refreshNames(server);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        ANONYMOUS.remove(player.getUUID());
        Scoreboard scoreboard = context.getServer().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(TEAM_NAME);
        String holder = player.getScoreboardName();
        if (team != null && scoreboard.getPlayersTeam(holder) == team) {
            scoreboard.removePlayerFromTeam(holder, team);
        }
        String previous = previousTeams.remove(player.getUUID());
        // Leaving the fight, not the round: the player goes back to their side's team.
        if (previous != null && context.getTeamManager().getRole(player) != null) {
            PlayerTeam previousTeam = scoreboard.getPlayerTeam(previous);
            if (previousTeam != null) {
                scoreboard.addPlayerToTeam(holder, previousTeam);
            }
        }
        refreshNames(context.getServer());
    }

    /** Pushes the (possibly anonymised) tab-list names to every client and refreshes the HUD status sync. */
    private static void refreshNames(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), players);
        for (ServerPlayer player : players) {
            player.connection.send(packet);
        }
        HunterWildcardPackets.syncAll(server);
    }
}
