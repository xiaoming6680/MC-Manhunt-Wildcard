package com.xiaoming.hunterwildcard.duel;

import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 「决斗」: one hunter and one runner in the field are drawn at random (or, for a stalemate duel, the pair set by
 * {@link #presetPair}) and taken to the arena dimension for a one-on-one. Five seconds of countdown (fighters held on their spots, no damage), then up to 90 seconds of fighting
 * while the arena floor collapses ring by ring.
 *
 * <ul>
 * <li>Both fighters fight with the same kit ({@link DuelKit}); what they carried before is kept on the server and
 * handed back when they leave the arena, also after losing.</li>
 * <li>The loser dies the ordinary way: the round's respawn rules take one life (or count a kill for the hunters in
 * kill-count rounds), and the respawn starts from where the loser stood before the duel.</li>
 * <li>A runner who wins (a forfeit included) gains one life, even beyond the lives the round started with.</li>
 * <li>A fighter who leaves the server forfeits; when time runs out the duel is a draw and nobody loses anything.</li>
 * <li>The winner (and both on a draw) goes back to the saved spot, health and hunger after two seconds.</li>
 * <li>Anyone not fighting may press the duel key to watch from the stands in spectator mode, and press it again to
 * go back; every watcher is sent back when the duel ends.</li>
 * </ul>
 */
public class DuelRule implements WildcardRule {
    public static final int COUNTDOWN_TICKS = 5 * 20;
    private static final int RETURN_DELAY_TICKS = 40;
    private static final double HOLD_SLACK = 0.6;
    /** Arena sides by sign ({@link Arena#spawnSpot}): the hunter starts on the west pad, the runner on the east pad. */
    private static final int HUNTER_SIDE = -1;
    private static final int RUNNER_SIDE = 1;
    /** Lives a runner gains by winning a duel; may go beyond the lives the round started with. */
    public static final int RUNNER_WIN_LIVES = 1;

    /** Where and how a player was before entering the arena. */
    public record Saved(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch, GameType mode, float health, int food, float saturation) {
        static Saved of(ServerPlayer player) {
            return new Saved(player.level().dimension(), player.position(), player.getYRot(), player.getXRot(),
                    player.gameMode.getGameModeForPlayer(), player.getHealth(), player.getFoodData().getFoodLevel(),
                    player.getFoodData().getSaturationLevel());
        }
    }

    private enum Phase { NONE, COUNTDOWN, FIGHT, DONE }

    /** The duel in progress (at most one: it is a single wildcard), for the static queries below. */
    private static DuelRule active;
    /** Respawn origins of fighters who died in the arena, taken by the respawn manager. */
    private static final Map<UUID, Saved> DEATH_ORIGINS = new HashMap<>();

    private Phase phase = Phase.NONE;
    private int ticks;
    /** The fight's length, taken from the config when the duel starts ({@code duelFightSeconds}). */
    private int fightTicks;
    private int doneTicks;
    private UUID hunterId;
    private UUID runnerId;
    private String hunterName = "";
    private String runnerName = "";
    private String winnerName = "";
    private final Map<UUID, Saved> fighters = new LinkedHashMap<>();
    private final Map<UUID, Saved> watchers = new LinkedHashMap<>();
    /** What each fighter carried before the duel, until it is handed back. */
    private final Map<UUID, List<ItemStack>> stashes = new HashMap<>();
    /** The pair the next start takes instead of a random one; used once. */
    private UUID presetHunter;
    private UUID presetRunner;

    @Override
    public String getName() {
        return WildcardIds.DUEL;
    }

    @Override
    public int getDurationTicks(com.xiaoming.hunterwildcard.config.ModConfig config, Random random) {
        return COUNTDOWN_TICKS + fightTicks(config) + RETURN_DELAY_TICKS + 20;
    }

    private static int fightTicks(com.xiaoming.hunterwildcard.config.ModConfig config) {
        return com.xiaoming.hunterwildcard.config.ModConfig.ticksOf(config.duelFightSeconds);
    }

    /** A duel needs a hunter and a runner in the field. */
    @Override
    public boolean canStart(GameContext context) {
        return !context.getActiveHunters().isEmpty() && !context.getActiveRunners().isEmpty();
    }

    // ---------------------------------------------------------------- static queries

    public static boolean isFighter(ServerPlayer player) {
        DuelRule duel = active;
        return duel != null && (duel.phase == Phase.COUNTDOWN || duel.phase == Phase.FIGHT) && duel.fighters.containsKey(player.getUUID());
    }

    /**
     * The inventory a fighter carried before the duel, once; null for everyone else. Taken when the fighter dies, so
     * the pre-duel inventory, not the kit, is what the death keeps.
     */
    public static List<ItemStack> takeStash(ServerPlayer player) {
        DuelRule duel = active;
        return duel == null ? null : duel.stashes.remove(player.getUUID());
    }

    /** The pre-duel spot of a fighter who died in the arena, once; null for everyone else. */
    public static Saved takeDeathOrigin(ServerPlayer player) {
        return DEATH_ORIGINS.remove(player.getUUID());
    }

    /** Duel key: enter or leave the stands. */
    public static void toggleWatch(ServerPlayer player) {
        DuelRule duel = active;
        if (duel == null || (duel.phase != Phase.COUNTDOWN && duel.phase != Phase.FIGHT)) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.duel.watch_none"), true);
            return;
        }
        if (duel.fighters.containsKey(player.getUUID())) {
            return;
        }
        if (duel.watchers.containsKey(player.getUUID())) {
            duel.sendBack(player, duel.watchers.remove(player.getUUID()), false);
            return;
        }
        if (GameManager.getInstance().isWaitingForRespawn(player)) {
            player.sendSystemMessage(HunterWildcardText.translatable("msg.wildcard.duel.watch_respawning"), true);
            return;
        }
        MinecraftServer server = player.level().getServer();
        duel.watchers.put(player.getUUID(), Saved.of(player));
        Vec3 spot = Arena.spectatorSpot(Arena.center(server), duel.watchers.size() - 1);
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(Arena.level(server), spot.x, spot.y, spot.z, Set.of(),
                Arena.yawToCenter(Arena.center(server), spot), 20.0F, false);
    }

    /** A player who joins while standing in the arena with no duel for them is taken back to the world. */
    public static void rescueOnJoin(ServerPlayer player) {
        DuelRule duel = active;
        boolean belongs = duel != null && (duel.fighters.containsKey(player.getUUID()) || duel.watchers.containsKey(player.getUUID()));
        if (Arena.isArenaLevel(player.level()) && !belongs) {
            MinecraftServer server = player.level().getServer();
            Vec3 spot = Arena.worldSpawnSurface(server);
            if (player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR && GameManager.getInstance().getTeamManager().getRole(player) != null) {
                player.setGameMode(GameType.SURVIVAL);
            }
            player.teleportTo(server.overworld(), spot.x, spot.y, spot.z, Set.of(), player.getYRot(), player.getXRot(), false);
        }
    }

    // ---------------------------------------------------------------- rule

    @Override
    public void onStart(GameContext context) {
        active = this;
        phase = Phase.NONE;
        ticks = 0;
        fightTicks = fightTicks(context.getConfig());
        doneTicks = 0;
        fighters.clear();
        watchers.clear();
        stashes.clear();
        winnerName = "";
        ServerPlayer hunter = preset(context.getActiveHunters(), presetHunter);
        ServerPlayer runner = preset(context.getActiveRunners(), presetRunner);
        presetHunter = null;
        presetRunner = null;
        if (hunter == null || runner == null) {
            hunter = pick(context.getActiveHunters(), context.getRandom());
            runner = pick(context.getActiveRunners(), context.getRandom());
        }
        if (hunter == null || runner == null) {
            GameManager.getInstance().getMessageManager().toParticipants(context, HunterWildcardText.translatable("msg.wildcard.duel.no_pair"));
            phase = Phase.DONE;
            doneTicks = RETURN_DELAY_TICKS;
            return;
        }
        MinecraftServer server = context.getServer();
        // Restoring rebuilds every block of the layout, so a fresh or outdated arena is built here too.
        Arena.restore(server);
        hunterId = hunter.getUUID();
        runnerId = runner.getUUID();
        hunterName = PlayerUtil.displayNameSpec(hunter);
        runnerName = PlayerUtil.displayNameSpec(runner);
        enter(server, hunter, HUNTER_SIDE);
        enter(server, runner, RUNNER_SIDE);
        phase = Phase.COUNTDOWN;
        broadcast(server);
        GameManager.getInstance().getMessageManager().toParticipants(context,
                HunterWildcardText.translatable("msg.wildcard.duel.started", HunterWildcardText.fromSpec(hunterName), HunterWildcardText.fromSpec(runnerName)));
    }

    /**
     * The next start takes this pair if both are still in the field, a random pair otherwise; nulls forget a pair whose
     * duel is not going to start.
     */
    public void presetPair(UUID hunter, UUID runner) {
        presetHunter = hunter;
        presetRunner = runner;
    }

    /** True while a stalemate pair waits for the next start; for tests. */
    public boolean hasPresetPair() {
        return presetHunter != null || presetRunner != null;
    }

    private static ServerPlayer preset(List<ServerPlayer> players, UUID id) {
        for (ServerPlayer player : players) {
            if (player.getUUID().equals(id)) {
                return player;
            }
        }
        return null;
    }

    private static ServerPlayer pick(List<ServerPlayer> players, Random random) {
        return players.isEmpty() ? null : players.get(random.nextInt(players.size()));
    }

    /** Saves the fighter, takes them to their side of the arena, swaps in the kit and fills health and hunger. */
    private void enter(MinecraftServer server, ServerPlayer player, int side) {
        fighters.put(player.getUUID(), Saved.of(player));
        stashes.put(player.getUUID(), DuelKit.stashAndEquip(player));
        BlockPos center = Arena.center(server);
        Vec3 spot = Arena.spawnSpot(center, side);
        player.stopRiding();
        player.stopFallFlying();
        player.teleportTo(Arena.level(server), spot.x, spot.y, spot.z, Set.of(), Arena.spawnYaw(side), 0.0F, false);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);
        player.clearFire();
        player.resetFallDistance();
    }

    @Override
    public void onTick(GameContext context, int remainingTicks) {
        MinecraftServer server = context.getServer();
        ticks++;
        switch (phase) {
            case COUNTDOWN -> {
                holdOnSpots(server);
                if (ticks >= COUNTDOWN_TICKS) {
                    phase = Phase.FIGHT;
                    broadcast(server);
                    for (ServerPlayer p : fighterPlayers(server)) {
                        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
                    }
                }
            }
            case FIGHT -> tickFight(context, server);
            case DONE -> {
                doneTicks++;
                if (doneTicks >= RETURN_DELAY_TICKS) {
                    GameManager.getInstance().getWildcardManager().requestStop();
                }
            }
            default -> {
            }
        }
    }

    /** During the countdown the fighters stay on their spots (they may look around). */
    private void holdOnSpots(MinecraftServer server) {
        BlockPos center = Arena.center(server);
        for (UUID id : fighters.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            Vec3 spot = Arena.spawnSpot(center, id.equals(hunterId) ? HUNTER_SIDE : RUNNER_SIDE);
            if (p != null && Arena.isArenaLevel(p.level()) && p.position().distanceToSqr(spot) > HOLD_SLACK * HOLD_SLACK) {
                p.teleportTo(Arena.level(server), spot.x, spot.y, spot.z, Set.of(), p.getYRot(), p.getXRot(), false);
                p.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    private void tickFight(GameContext context, MinecraftServer server) {
        int fought = ticks - COUNTDOWN_TICKS;
        float progress = Math.min(1.0F, fought / (float) fightTicks);
        Arena.collapseTick(server, progress);
        BlockPos center = Arena.center(server);
        for (ServerPlayer p : fighterPlayers(server)) {
            if (!Arena.isArenaLevel(p.level())) {
                // Taken out by something else (another mod, a command): the duel cannot go on fairly.
                finish(context, null);
                return;
            }
            if (Arena.fellOff(center, p.getY())) {
                p.hurtServer((ServerLevel) p.level(), p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            } else if (!Arena.contains(center, p.getX(), p.getZ())) {
                Vec3 back = Arena.clamp(center, p.position());
                p.teleportTo(Arena.level(server), back.x, back.y, back.z, Set.of(), p.getYRot(), p.getXRot(), false);
            }
        }
        if (phase == Phase.FIGHT && fought >= fightTicks) {
            finish(context, null);
        }
    }

    /** No damage to the fighters while the countdown runs. */
    @Override
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        if (phase == Phase.COUNTDOWN && victim instanceof ServerPlayer p && fighters.containsKey(p.getUUID())) {
            return 0.0F;
        }
        return amount;
    }

    @Override
    public void onPlayerDeath(GameContext context, ServerPlayer player) {
        if ((phase != Phase.COUNTDOWN && phase != Phase.FIGHT) || !fighters.containsKey(player.getUUID())) {
            return;
        }
        // The respawn starts from where the loser stood before the duel, not in the arena.
        DEATH_ORIGINS.put(player.getUUID(), fighters.remove(player.getUUID()));
        UUID winner = player.getUUID().equals(hunterId) ? runnerId : hunterId;
        ServerPlayer winnerPlayer = context.getServer().getPlayerList().getPlayer(winner);
        GameManager.getInstance().awardDuelPoints(winnerPlayer, ShopCatalog.DUEL_WIN);
        GameManager.getInstance().awardDuelPoints(player, ShopCatalog.DUEL_LOSS);
        finish(context, winner);
    }

    @Override
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        Saved watcher = watchers.remove(player.getUUID());
        if (watcher != null) {
            sendBack(player, watcher, false);
            return;
        }
        Saved fighter = fighters.remove(player.getUUID());
        if (fighter == null) {
            return;
        }
        sendBack(player, fighter, true);
        if (phase == Phase.COUNTDOWN || phase == Phase.FIGHT) {
            UUID winner = player.getUUID().equals(hunterId) ? runnerId : hunterId;
            GameManager.getInstance().awardDuelPoints(context.getServer().getPlayerList().getPlayer(winner), ShopCatalog.DUEL_WIN);
            finish(context, winner);
        }
    }

    @Override
    public void onStop(GameContext context) {
        MinecraftServer server = context.getServer();
        for (Map.Entry<UUID, Saved> e : new ArrayList<>(fighters.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isAlive()) {
                sendBack(p, e.getValue(), true);
            }
        }
        for (Map.Entry<UUID, Saved> e : new ArrayList<>(watchers.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                sendBack(p, e.getValue(), false);
            }
        }
        fighters.clear();
        watchers.clear();
        // A fighter who left the field some other way (a death after the duel was decided) still gets the
        // inventory back once they are around and alive again.
        for (Map.Entry<UUID, List<ItemStack>> e : stashes.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isAlive()) {
                DuelKit.restore(p, e.getValue());
            }
        }
        stashes.clear();
        if (phase != Phase.NONE) {
            Arena.restore(server);
        }
        phase = Phase.NONE;
        broadcast(server);
        DEATH_ORIGINS.clear();
        active = null;
    }

    /** Ends the fight: {@code winner} null for a draw. Everyone returns after a short delay. */
    private void finish(GameContext context, UUID winner) {
        if (phase == Phase.DONE) {
            return;
        }
        MinecraftServer server = context.getServer();
        phase = Phase.DONE;
        doneTicks = 0;
        winnerName = winner == null ? "" : winner.equals(hunterId) ? hunterName : runnerName;
        broadcast(server);
        var message = winner == null
                ? HunterWildcardText.translatable("msg.wildcard.duel.draw")
                : HunterWildcardText.translatable("msg.wildcard.duel.won", HunterWildcardText.fromSpec(winnerName));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendSystemMessage(HunterWildcardText.prefixed(message));
        }
        ServerPlayer runner = winner != null && winner.equals(runnerId) ? server.getPlayerList().getPlayer(runnerId) : null;
        if (runner != null && GameManager.getInstance().getRespawnManager().grantLives(context, runner, RUNNER_WIN_LIVES)) {
            GameManager.getInstance().getMessageManager().toParticipants(context,
                    HunterWildcardText.translatable("msg.wildcard.duel.runner_life", HunterWildcardText.fromSpec(runnerName)));
        }
    }

    /** Back to the saved spot; fighters also get their inventory, saved health and hunger back. */
    private void sendBack(ServerPlayer player, Saved saved, boolean fighter) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(saved.dimension());
        if (level == null) {
            level = server.overworld();
        }
        if (player.gameMode.getGameModeForPlayer() != saved.mode()) {
            player.setGameMode(saved.mode());
        }
        player.teleportTo(level, saved.pos().x, saved.pos().y, saved.pos().z, Set.of(), saved.yaw(), saved.pitch(), false);
        player.resetFallDistance();
        if (fighter) {
            List<ItemStack> stash = stashes.remove(player.getUUID());
            if (stash != null) {
                DuelKit.restore(player, stash);
            }
            player.setHealth(Math.max(1.0F, Math.min(player.getMaxHealth(), saved.health())));
            player.getFoodData().setFoodLevel(saved.food());
            player.getFoodData().setSaturation(saved.saturation());
        }
    }

    private List<ServerPlayer> fighterPlayers(MinecraftServer server) {
        List<ServerPlayer> list = new ArrayList<>();
        for (UUID id : fighters.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    /** Tells every client the duel state for the HUD (opening band, timer bar, watch hint). */
    private void broadcast(MinecraftServer server) {
        int remaining = switch (phase) {
            case COUNTDOWN -> COUNTDOWN_TICKS - ticks;
            case FIGHT -> Math.max(0, COUNTDOWN_TICKS + fightTicks - ticks);
            default -> 0;
        };
        HunterWildcardPackets.sendDuel(server, new HunterWildcardPackets.DuelPayload(phase.ordinal(), hunterName, runnerName,
                Math.max(0, remaining), fightTicks, winnerName, hunterId == null ? new UUID(0, 0) : hunterId,
                runnerId == null ? new UUID(0, 0) : runnerId));
    }
}
