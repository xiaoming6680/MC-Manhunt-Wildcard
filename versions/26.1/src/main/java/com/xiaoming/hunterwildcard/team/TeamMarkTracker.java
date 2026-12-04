package com.xiaoming.hunterwildcard.team;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.TeamMarksPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.rules.WhoAreYouRule;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * What each side's compass rail shows of its own side, sent to every participant twice a second: where each teammate
 * is, and the portals the side used or opened (both ends of every nether portal a member went through; the end portal
 * a member filled with eyes of ender or stepped into). Teammates are left out during "Who are you?", whose point is
 * that nobody can tell who is who; the portals stay.
 */
public final class TeamMarkTracker {
    static final int SEND_INTERVAL_TICKS = 10;
    /** Portal blocks of one kind this close (horizontally, same dimension) count as the same portal. */
    static final int SAME_PORTAL_BLOCKS = 16;
    /** Portals kept per side; the oldest nether portal goes first. */
    static final int MAX_PORTALS = 16;
    /** How far around a player's block a portal block is looked for when the player changed dimension. */
    private static final int PORTAL_SEARCH = 2;

    private final Map<PlayerRole, List<TeamMarksPayload.Portal>> portals = new EnumMap<>(PlayerRole.class);
    private final Map<UUID, GlobalPos> lastSeen = new HashMap<>();
    private int ticks;

    public void reset() {
        portals.clear();
        lastSeen.clear();
        ticks = 0;
    }

    /** Ends the round's marks: every online player's rail forgets them. */
    public void clear(MinecraftServer server) {
        reset();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                TeamMarksPayload.clear(player);
            }
        }
    }

    public void tick(GameContext context) {
        TeamManager teams = context.getTeamManager();
        List<ServerPlayer> participants = context.getParticipants();
        for (ServerPlayer player : participants) {
            PlayerRole role = teams.getRole(player);
            if (role == null || player.isSpectator()) {
                // A player waiting to respawn is a spectator: a respawn elsewhere is not taken for a portal.
                lastSeen.remove(player.getUUID());
                continue;
            }
            GlobalPos now = GlobalPos.of(player.level().dimension(), player.blockPosition());
            GlobalPos before = lastSeen.put(player.getUUID(), now);
            if (before != null && !before.dimension().equals(now.dimension())) {
                crossed(context.getServer(), role, before, now);
            }
        }
        if (++ticks % SEND_INTERVAL_TICKS == 0) {
            send(teams, participants);
        }
    }

    /**
     * A member filled the last eye of ender into an end portal frame: the side's rails mark the portal at once and the
     * side is told in chat.
     */
    public void endPortalOpened(GameContext context, ServerPlayer opener, BlockPos center) {
        TeamManager teams = context.getTeamManager();
        PlayerRole role = teams.getRole(opener);
        if (role == null) {
            return;
        }
        add(role, TeamMarksPayload.END, opener.level().dimension(), center);
        List<ServerPlayer> participants = context.getParticipants();
        for (ServerPlayer member : participants) {
            if (teams.getRole(member) == role) {
                member.sendSystemMessage(HunterWildcardText.translatable("msg.team.end_portal_opened", opener.getDisplayName())
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        send(teams, participants);
    }

    /** The portals marked for one side, oldest first; for tests. */
    public List<TeamMarksPayload.Portal> portals(PlayerRole role) {
        return List.copyOf(portals.getOrDefault(role, List.of()));
    }

    /**
     * A member arrived in another dimension. Through a nether portal both the block left and the block arrived at are
     * nether portal blocks: both ends are marked. Stepping into an end portal marks that portal.
     */
    private void crossed(MinecraftServer server, PlayerRole role, GlobalPos before, GlobalPos now) {
        ServerLevel from = server.getLevel(before.dimension());
        ServerLevel to = server.getLevel(now.dimension());
        if (from == null || to == null) {
            return;
        }
        BlockPos left = near(from, before.pos(), Blocks.NETHER_PORTAL);
        BlockPos arrived = near(to, now.pos(), Blocks.NETHER_PORTAL);
        if (left != null && arrived != null) {
            add(role, TeamMarksPayload.NETHER, before.dimension(), left);
            add(role, TeamMarksPayload.NETHER, now.dimension(), arrived);
            return;
        }
        BlockPos end = near(from, before.pos(), Blocks.END_PORTAL);
        if (end != null && !before.dimension().equals(Level.END)) {
            add(role, TeamMarksPayload.END, before.dimension(), end);
        }
    }

    /** A block of {@code block} within {@link #PORTAL_SEARCH} of {@code pos}, in loaded chunks only; null when none. */
    private static BlockPos near(ServerLevel level, BlockPos pos, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-PORTAL_SEARCH, -PORTAL_SEARCH, -PORTAL_SEARCH),
                pos.offset(PORTAL_SEARCH, PORTAL_SEARCH, PORTAL_SEARCH))) {
            if (level.hasChunkAt(p) && level.getBlockState(p).is(block)) {
                return p.immutable();
            }
        }
        return null;
    }

    private void add(PlayerRole role, int kind, ResourceKey<Level> dimension, BlockPos pos) {
        String dim = dimension.identifier().toString();
        List<TeamMarksPayload.Portal> list = portals.computeIfAbsent(role, r -> new ArrayList<>());
        for (TeamMarksPayload.Portal portal : list) {
            long dx = portal.x() - pos.getX();
            long dz = portal.z() - pos.getZ();
            if (portal.kind() == kind && portal.dimension().equals(dim) && dx * dx + dz * dz <= (long) SAME_PORTAL_BLOCKS * SAME_PORTAL_BLOCKS) {
                return;
            }
        }
        list.add(new TeamMarksPayload.Portal(kind, dim, pos.getX(), pos.getY(), pos.getZ()));
        while (list.size() > MAX_PORTALS) {
            int oldestNether = -1;
            for (int i = 0; i < list.size() && oldestNether < 0; i++) {
                if (list.get(i).kind() == TeamMarksPayload.NETHER) {
                    oldestNether = i;
                }
            }
            list.remove(oldestNether >= 0 ? oldestNether : 0);
        }
    }

    /**
     * Each participant's teammates and the side's portals. A teammate hidden by 「你是谁？」 (a fighter of that encounter
     * card) is left out, so neither the outline nor the rail gives away who stands behind a borrowed face.
     */
    private void send(TeamManager teams, List<ServerPlayer> participants) {
        for (ServerPlayer viewer : participants) {
            PlayerRole role = teams.getRole(viewer);
            if (role == null) {
                continue;
            }
            List<TeamMarksPayload.Mate> mates = new ArrayList<>();
            for (ServerPlayer mate : participants) {
                if (mate != viewer && teams.getRole(mate) == role && !mate.isSpectator() && !WhoAreYouRule.isAnonymous(mate)) {
                    BlockPos at = mate.blockPosition();
                    mates.add(new TeamMarksPayload.Mate(mate.getScoreboardName(), mate.level().dimension().identifier().toString(),
                            at.getX(), at.getY(), at.getZ()));
                }
            }
            TeamMarksPayload.send(viewer, mates, portals.getOrDefault(role, List.of()));
        }
    }
}
