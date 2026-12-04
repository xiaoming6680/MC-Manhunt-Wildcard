package com.xiaoming.hunterwildcard.lobby;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.command.HunterWildcardCommand;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The lobby a round starts from. An operator opens it for everyone online; the members pick sides and vote on the
 * format, the wildcards to ban for this round and three key settings, and the host decides each step (the votes only
 * advise). The game stays in {@link GameState#WAITING} throughout, so sides change the usual way. When the countdown
 * runs out the decisions are written to the config and the round starts as from the console; until then closing the
 * lobby leaves the rules as they were. A round started some other way closes the lobby.
 *
 * <p>If the host leaves or loses operator rights, another operator online takes over; with none online the lobby
 * closes. Every member gets the same snapshot, sent again whenever anything in it changes.
 */
public final class LobbyManager {
    /** Cards each member may vote to ban. */
    public static final int MAX_BAN_VOTES = 3;
    /** Cards the host may ban for one round. */
    public static final int MAX_BANS = 5;
    private static final int COUNTDOWN_TICKS = 3 * 20;
    private static final LobbyManager INSTANCE = new LobbyManager();

    /** Members who have the snapshot last built. */
    private final Set<UUID> upToDate = new HashSet<>();
    private LobbySession session;
    private LobbyStatePayload sent;
    private boolean registered;

    private LobbyManager() {
    }

    public static LobbyManager getInstance() {
        return INSTANCE;
    }

    public void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        ServerPlayNetworking.registerGlobalReceiver(LobbyActionPayload.TYPE, (payload, context) -> act(context.player(), payload));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset());
    }

    public boolean isOpen() {
        return session != null;
    }

    /** Opens the lobby with {@code host} as host; returns why it cannot as a translation spec, or null. */
    public String open(ServerPlayer host) {
        GameManager game = GameManager.getInstance();
        if (session != null) {
            return HunterWildcardText.spec("msg.lobby.already_open");
        }
        if (game.getState() != GameState.WAITING) {
            return HunterWildcardText.spec("msg.game.already_started_or_ending");
        }
        reset();
        session = new LobbySession(host.getUUID());
        MinecraftServer server = host.level().getServer();
        game.getMessageManager().broadcast(server,
                HunterWildcardText.translatable("msg.lobby.opened", PlayerUtil.displayNameText(host)));
        publish(server, session);
        return null;
    }

    /** Closes the lobby without starting a round; false when none is open. */
    public boolean cancel(MinecraftServer server) {
        if (session == null) {
            return false;
        }
        close(server, HunterWildcardText.spec("msg.lobby.closed.cancelled"), true);
        return true;
    }

    private void reset() {
        session = null;
        sent = null;
        upToDate.clear();
    }

    // ---------------------------------------------------------------- every tick

    private void tick(MinecraftServer server) {
        LobbySession s = session;
        if (s == null) {
            return;
        }
        GameManager game = GameManager.getInstance();
        if (game.getState() != GameState.WAITING) {
            close(server, HunterWildcardText.spec("msg.lobby.closed.started"), false);
            return;
        }
        Set<UUID> online = server.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
        s.retain(online);
        upToDate.retainAll(online);
        if (!keepHost(server, s)) {
            return;
        }
        if (s.countdownTicks > 0 && --s.countdownTicks == 0) {
            finish(server, s);
            if (session == null) {
                return;
            }
        }
        publish(server, s);
    }

    /** Hands the lobby to another operator when the host is gone; false when it closed for want of one. */
    private boolean keepHost(MinecraftServer server, LobbySession s) {
        ServerPlayer host = server.getPlayerList().getPlayer(s.host);
        if (host != null && canManage(host)) {
            return true;
        }
        ServerPlayer next = server.getPlayerList().getPlayers().stream().filter(LobbyManager::canManage).findFirst().orElse(null);
        if (next == null) {
            close(server, HunterWildcardText.spec("msg.lobby.closed.no_host"), true);
            return false;
        }
        s.host = next.getUUID();
        s.notice = HunterWildcardText.spec("msg.lobby.host_changed", PlayerUtil.displayNameSpec(next));
        GameManager.getInstance().getMessageManager().broadcastSpec(server, s.notice);
        return true;
    }

    /** Sends the snapshot to every member who does not have it yet. */
    private void publish(MinecraftServer server, LobbySession s) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        LobbyStatePayload now = snapshot(s, players, GameManager.getInstance().getTeamManager());
        if (!now.equals(sent)) {
            sent = now;
            upToDate.clear();
        }
        for (ServerPlayer player : players) {
            if (!upToDate.contains(player.getUUID()) && ServerPlayNetworking.canSend(player, LobbyStatePayload.TYPE)) {
                ServerPlayNetworking.send(player, now);
                upToDate.add(player.getUUID());
            }
        }
    }

    private static LobbyStatePayload snapshot(LobbySession s, List<ServerPlayer> players, TeamManager teams) {
        List<LobbyStatePayload.Member> members = new ArrayList<>();
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            PlayerRole role = teams.getRole(player);
            int[] votes = s.paramVotes.get(id);
            members.add(new LobbyStatePayload.Member(id, player.getScoreboardName(),
                    role == null ? "none" : role.name().toLowerCase(Locale.ROOT), canManage(player), s.ready.contains(id),
                    s.formatVotes.getOrDefault(id, -1), List.copyOf(s.banVotes.getOrDefault(id, Set.of())),
                    votes == null ? LobbyStatePayload.NO_PARAMS : boxed(votes)));
        }
        int countdown = s.counting() ? (s.countdownTicks + 19) / 20 : -1;
        return new LobbyStatePayload(true, "", s.host, s.step.ordinal(), countdown, List.copyOf(members), s.format,
                List.copyOf(s.bans), boxed(s.params), s.notice);
    }

    private static List<Integer> boxed(int[] values) {
        return java.util.Arrays.stream(values).boxed().toList();
    }

    private void close(MinecraftServer server, String reason, boolean announce) {
        reset();
        LobbyStatePayload closed = LobbyStatePayload.closed(reason);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(player, LobbyStatePayload.TYPE)) {
                ServerPlayNetworking.send(player, closed);
            }
        }
        if (announce) {
            GameManager.getInstance().getMessageManager().broadcastSpec(server, reason);
        }
    }

    // ---------------------------------------------------------------- starting the round

    /** The countdown ran out: writes the decisions to the config and starts the round. */
    private void finish(MinecraftServer server, LobbySession s) {
        GameManager game = GameManager.getInstance();
        String missing = sidesMissing(game);
        if (missing != null) {
            backToSides(server, s, missing);
            return;
        }
        ModConfig next = new ModConfig();
        next.copyFrom(game.getConfig());
        if (s.format >= 0 && s.format < RulePresets.KEEP) {
            RulePresets.apply(next, s.format);
        }
        for (LobbyParam param : LobbyParam.values()) {
            int tier = s.params[param.ordinal()];
            if (tier >= 0) {
                param.apply(next, tier);
            }
        }
        next.validate();
        game.applyConfig(next);
        if (!game.saveConfig()) {
            HunterWildcardMod.LOGGER.warn("The lobby's rules apply to this round but could not be saved to the config file");
        }
        game.setRoundBans(s.bans);
        ServerPlayer host = server.getPlayerList().getPlayer(s.host);
        game.start(host != null ? host.createCommandSourceStack() : server.createCommandSourceStack());
        if (game.getState() == GameState.WAITING) {
            // start() refused (it checks the sides again): nothing was started, so the bans go too.
            game.setRoundBans(Set.of());
            backToSides(server, s, HunterWildcardText.spec("msg.game.need_teams"));
            return;
        }
        if (!s.bans.isEmpty()) {
            game.getMessageManager().broadcast(server, HunterWildcardText.translatable("msg.lobby.round_bans", cardList(s.bans)));
        }
        HunterWildcardPackets.closeConfigScreens(server);
        HunterWildcardPackets.syncAll(server);
        close(server, HunterWildcardText.spec("msg.lobby.closed.started"), false);
    }

    private static String sidesMissing(GameManager game) {
        TeamManager teams = game.getTeamManager();
        return teams.count(PlayerRole.HUNTER) == 0 || teams.count(PlayerRole.RUNNER) == 0
                ? HunterWildcardText.spec("msg.game.need_teams") : null;
    }

    private static void backToSides(MinecraftServer server, LobbySession s, String reason) {
        s.countdownTicks = -1;
        s.step = LobbyStep.SIDES;
        s.notice = reason;
        GameManager.getInstance().getMessageManager().broadcastSpec(server, reason);
    }

    private static Component cardList(Collection<String> ids) {
        MutableComponent list = Component.empty();
        boolean first = true;
        for (String id : ids) {
            if (!first) {
                list.append(HunterWildcardText.translatable("common.list_separator"));
            }
            list.append(HunterWildcardText.wildcardName(id));
            first = false;
        }
        return list;
    }

    // ---------------------------------------------------------------- what members do

    /**
     * One thing {@code player} does in the lobby, as their client sent it; every field and who may do it is checked
     * here. Public so that tests can act for stand-in players, who have no client.
     */
    public void act(ServerPlayer player, LobbyActionPayload action) {
        LobbySession s = session;
        if (s == null) {
            HunterWildcardPackets.fail(player, HunterWildcardText.spec("msg.lobby.none"));
            return;
        }
        GameManager game = GameManager.getInstance();
        UUID id = player.getUUID();
        switch (action.kind()) {
            case SIDE -> {
                if (s.counting()) {
                    HunterWildcardPackets.fail(player, HunterWildcardText.spec("msg.lobby.locked"));
                    return;
                }
                setSide(player, action.text());
            }
            case READY -> {
                if (action.value() != 0) {
                    s.ready.add(id);
                } else {
                    s.ready.remove(id);
                }
            }
            case VOTE_FORMAT -> {
                if (action.value() < 0) {
                    s.formatVotes.remove(id);
                } else if (action.value() <= RulePresets.KEEP) {
                    s.formatVotes.put(id, action.value());
                }
            }
            case VOTE_BAN -> voteBan(player, s, action.text(), action.value() != 0);
            case VOTE_PARAM -> {
                LobbyParam param = LobbyParam.byName(action.text());
                if (param != null && action.value() >= -1 && action.value() < LobbyParam.TIERS) {
                    s.paramVotes.computeIfAbsent(id, k -> LobbySession.newParams())[param.ordinal()] = action.value();
                }
            }
            case CANCEL -> {
                if (!id.equals(s.host) && !canManage(player)) {
                    HunterWildcardPackets.fail(player, HunterWildcardText.spec("msg.permission.denied"));
                    return;
                }
                cancel(player.level().getServer());
            }
            default -> {
                if (!id.equals(s.host)) {
                    HunterWildcardPackets.fail(player, HunterWildcardText.spec("msg.lobby.host_only"));
                    return;
                }
                hostAction(player, s, game, action);
            }
        }
    }

    private void hostAction(ServerPlayer host, LobbySession s, GameManager game, LobbyActionPayload action) {
        MinecraftServer server = host.level().getServer();
        switch (action.kind()) {
            case ASSIGN -> {
                ServerPlayer target = server.getPlayerList().getPlayer(action.target());
                if (s.counting()) {
                    HunterWildcardPackets.fail(host, HunterWildcardText.spec("msg.lobby.locked"));
                } else if (target != null) {
                    setSide(target, action.text());
                }
            }
            case BALANCE -> {
                if (s.counting()) {
                    HunterWildcardPackets.fail(host, HunterWildcardText.spec("msg.lobby.locked"));
                } else {
                    balance(server, game);
                }
            }
            case DECIDE_FORMAT -> {
                if (action.value() >= 0 && action.value() <= RulePresets.KEEP) {
                    s.format = action.value();
                }
            }
            case DECIDE_BAN -> decideBan(host, s, action.text(), action.value() != 0);
            case DECIDE_PARAM -> {
                LobbyParam param = LobbyParam.byName(action.text());
                if (param != null && action.value() >= -1 && action.value() < LobbyParam.TIERS) {
                    s.params[param.ordinal()] = action.value();
                }
            }
            case MAJORITY -> takeMajority(s, game);
            case STEP -> {
                if (s.counting()) {
                    if (action.value() < 0) {
                        s.countdownTicks = -1;
                    }
                } else {
                    s.step = s.step.moved(action.value());
                    s.notice = "";
                }
            }
            case START -> {
                if (s.step != LobbyStep.READY || s.counting()) {
                    return;
                }
                String missing = sidesMissing(game);
                if (missing != null) {
                    backToSides(server, s, missing);
                    return;
                }
                s.countdownTicks = COUNTDOWN_TICKS;
                s.notice = "";
            }
            default -> {
                // Member actions were handled by the caller.
            }
        }
    }

    private static void voteBan(ServerPlayer player, LobbySession s, String card, boolean ban) {
        if (!enabledCards(GameManager.getInstance()).contains(card)) {
            return;
        }
        Set<String> mine = s.banVotes.computeIfAbsent(player.getUUID(), k -> new LinkedHashSet<>());
        if (!ban) {
            mine.remove(card);
        } else if (!mine.contains(card)) {
            if (mine.size() >= MAX_BAN_VOTES) {
                HunterWildcardPackets.fail(player, HunterWildcardText.spec("msg.lobby.ban_vote_limit", MAX_BAN_VOTES));
                return;
            }
            mine.add(card);
        }
    }

    private static void decideBan(ServerPlayer host, LobbySession s, String card, boolean ban) {
        if (!enabledCards(GameManager.getInstance()).contains(card)) {
            return;
        }
        if (!ban) {
            s.bans.remove(card);
        } else if (!s.bans.contains(card)) {
            if (s.bans.size() >= MAX_BANS) {
                HunterWildcardPackets.fail(host, HunterWildcardText.spec("msg.lobby.ban_limit", MAX_BANS));
                return;
            }
            s.bans.add(card);
        }
    }

    /** Takes the members' choice on the step shown: the format, the bans or the parameters with the most votes. */
    private static void takeMajority(LobbySession s, GameManager game) {
        switch (s.step) {
            case FORMAT -> {
                int top = s.topFormat();
                if (top >= 0) {
                    s.format = top;
                }
            }
            case CARDS -> {
                s.bans.clear();
                s.bans.addAll(s.topBans(enabledCards(game), MAX_BAN_VOTES));
            }
            case PARAMS -> {
                for (LobbyParam param : LobbyParam.values()) {
                    int top = s.topParam(param);
                    if (top >= 0) {
                        s.params[param.ordinal()] = top;
                    }
                }
            }
            default -> {
                // Sides and readiness are not voted on.
            }
        }
    }

    private static void setSide(ServerPlayer player, String side) {
        PlayerRole role = switch (side) {
            case "hunter" -> PlayerRole.HUNTER;
            case "runner" -> PlayerRole.RUNNER;
            default -> null;
        };
        GameManager.getInstance().setSide(player, role);
        HunterWildcardPackets.syncAll(player.level().getServer());
    }

    /** Moves members between the sides at random until they differ by one at most; members without a side stay out. */
    private static void balance(MinecraftServer server, GameManager game) {
        TeamManager teams = game.getTeamManager();
        List<ServerPlayer> hunters = new ArrayList<>(teams.getHunters(server));
        List<ServerPlayer> runners = new ArrayList<>(teams.getRunners(server));
        Collections.shuffle(hunters);
        Collections.shuffle(runners);
        while (Math.abs(hunters.size() - runners.size()) > 1) {
            boolean fromHunters = hunters.size() > runners.size();
            ServerPlayer moved = (fromHunters ? hunters : runners).removeLast();
            (fromHunters ? runners : hunters).add(moved);
            game.setSide(moved, fromHunters ? PlayerRole.RUNNER : PlayerRole.HUNTER);
        }
        HunterWildcardPackets.syncAll(server);
    }

    /** Ids of the cards enabled in the config, in the order the game registers them. */
    private static List<String> enabledCards(GameManager game) {
        return game.getWildcardManager().getRuleStatuses(game.getConfig()).stream()
                .filter(WildcardManager.WildcardStatus::enabled)
                .map(WildcardManager.WildcardStatus::name)
                .toList();
    }

    private static boolean canManage(ServerPlayer player) {
        return HunterWildcardCommand.canManageGame(player.createCommandSourceStack());
    }
}
