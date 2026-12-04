package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.game.GameContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * The round as an encounter card sees it: only the players of one fight are participants, hunters or runners. The
 * card runs exactly as it would for the whole round, so its code needs no notion of a fight; everyone else is simply
 * not there for it.
 *
 * <p>The member set is the fight's own live set, so a context kept by a card stays right as players join or leave the
 * fight.</p>
 */
public class EncounterContext extends GameContext {
    private final Set<UUID> members;

    EncounterContext(GameContext round, Set<UUID> members) {
        super(round.getServer(), round.getConfig(), round.getTeamManager(), round.getRandom());
        this.members = members;
    }

    public boolean isMember(ServerPlayer player) {
        return player != null && members.contains(player.getUUID());
    }

    @Override
    public boolean includes(ServerPlayer player) {
        return isMember(player) && super.includes(player);
    }

    @Override
    public List<ServerPlayer> getParticipants() {
        return members(super.getParticipants());
    }

    @Override
    public List<ServerPlayer> getHunters() {
        return members(super.getHunters());
    }

    @Override
    public List<ServerPlayer> getRunners() {
        return members(super.getRunners());
    }

    private List<ServerPlayer> members(List<ServerPlayer> players) {
        List<ServerPlayer> result = new ArrayList<>(players.size());
        for (ServerPlayer player : players) {
            if (members.contains(player.getUUID())) {
                result.add(player);
            }
        }
        return result;
    }
}
