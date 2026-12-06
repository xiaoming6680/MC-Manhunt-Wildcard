package com.xiaoming.hunterwildcard.shop;

import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.respawn.RespawnManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.PlayerUtil;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import com.xiaoming.hunterwildcard.wildcard.WildcardRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BountyRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ExposureRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.phys.Vec3;

/**
 * What the shop's offers do (server side) and the state they leave for the rest of the round: the shop's own items
 * when they are used, the offers that take effect when bought, and the HUD state and quick-buy hints of every player.
 * Finding and hiding is in {@link ShopStealth}, moving players in {@link ShopMoves}, the hints in {@link ShopHints}.
 *
 * <p>Every use shows: particles and a sound where it happens, a HUD row for whoever it concerns (running time,
 * channel, warning) and a notice for the side it concerns, or for everyone when it is public.</p>
 */
public final class ShopEffects {
    static final double FLASH_RADIUS = 8.0;
    static final int FLASH_TICKS = 8 * 20;
    static final double SLOW_RADIUS = 4.0;
    static final int SLOW_TICKS = 6 * 20;
    static final int RESPAWN_BOOST_TICKS = 20 * 20;
    static final int CHASE_TICKS = 2 * 60 * 20;
    private static final int SYNC_INTERVAL = 5;
    private static final int HINT_INTERVAL = 10;
    private static final int FLASH_COLOR = 0xFFFFFF;
    private static final int SLOW_COLOR = 0x8BAFE0;

    /** What a use did: the item is used up ({@code DONE}), will be when the use completes ({@code STARTED}), or kept. */
    public enum Outcome { DONE, STARTED, FAILED }

    /** Outcome of using an item; {@code error} is a translation spec for the user when nothing happened. */
    public record Use(Outcome outcome, String error) {
        static final Use DONE = new Use(Outcome.DONE, "");
        static final Use STARTED = new Use(Outcome.STARTED, "");

        static Use fail(String path, Object... args) {
            return new Use(Outcome.FAILED, HunterWildcardText.spec(path, args));
        }
    }

    /** A running effect on one player, shown as a HUD row. */
    private record Timer(int start, int end, String label) {
    }

    private final ShopStealth stealth = new ShopStealth();
    private final ShopMoves moves = new ShopMoves();
    private final ShopHints hints = new ShopHints();
    private RespawnManager respawns = new RespawnManager();
    private CompassTracker compass;
    private WildcardManager wildcards;
    private PointsManager points = new PointsManager();
    private boolean riftTracker;
    /** Players brought back by Instant Respawn, who get its boost once they stand in the field again. */
    private final Set<UUID> boosts = new HashSet<>();
    /** Player -> item id of the choice list they have open. */
    private final Map<UUID, String> picking = new HashMap<>();
    /** Player -> offer -> effect running on them. */
    private final Map<UUID, Map<String, Timer>> timers = new HashMap<>();
    /** Player -> last HUD state sent, with end ticks in place of the remaining ticks. */
    private final Map<UUID, ShopPayloads.State> sent = new HashMap<>();

    public void bind(RespawnManager respawns, CompassTracker compass, WildcardManager wildcards, PointsManager points) {
        this.respawns = respawns;
        this.compass = compass;
        this.wildcards = wildcards;
        this.points = points;
    }

    public void reset() {
        stealth.reset();
        moves.reset();
        hints.reset();
        riftTracker = false;
        boosts.clear();
        picking.clear();
        timers.clear();
        sent.clear();
    }

    /** Clears every client's shop HUD (a round starts or ends). */
    public void clearClients(MinecraftServer server) {
        sent.clear();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ShopPayloads.send(player, ShopPayloads.State.EMPTY);
            }
        }
    }

    // ---------------------------------------------------------------- read by the compass

    /** Where the compasses place {@code runner} while their Decoy stands; null otherwise. */
    public GlobalPos decoyOf(UUID runner) {
        return stealth.decoyOf(runner);
    }

    /** True while {@code runner} is cloaked: no compass and no Pulse finds them. */
    public boolean cloaked(UUID runner) {
        return stealth.cloaked(runner);
    }

    /**
     * The card in effect that keeps {@code runner} from the Cloak, as its id, or null. Exposure scans every runner and
     * a bounty shows its runner live, so while either is in effect against the runner the Cloak cannot be used, and
     * one already running ends.
     */
    String cardAgainstCloak(ServerPlayer runner) {
        WildcardRule card = wildcards.getActiveRule();
        if (card instanceof ExposureRule) {
            return WildcardIds.EXPOSURE;
        }
        if (card instanceof BountyRule bounty && runner.getUUID().equals(bounty.target())) {
            return WildcardIds.BOUNTY;
        }
        return null;
    }

    /** True once the hunters bought the Rift Tracker this round. */
    public boolean riftTrackerActive() {
        return riftTracker;
    }

    boolean wasRecalled(UUID runner) {
        return moves.wasRecalled(runner);
    }

    boolean pulseReady(int now) {
        return stealth.pulseCooldownLeft(now) == 0;
    }

    // ---------------------------------------------------------------- the shop's items

    /** Right-click with one of the shop's items, already checked for round, side and field. */
    public Use use(GameContext context, ServerPlayer player, ItemStack stack) {
        Item item = stack.getItem();
        if (item == ShopItems.DECOY) {
            // During Silence the compasses track nobody: a Decoy would only run out unseen, so it is kept for later.
            if (compass.silenced(context.getServer())) {
                return Use.fail("shop.error.decoy_silenced");
            }
            compass.refreshSoon();
            return stealth.placeDecoy(context, player);
        } else if (item == ShopItems.FLASHBANG || item == ShopItems.SLOW_SPLASH) {
            return throwItem(player, stack);
        } else if (item == ShopItems.CLOAK) {
            String card = cardAgainstCloak(player);
            if (card != null) {
                return Use.fail("shop.error.cloak_" + card);
            }
            compass.refreshSoon();
            return stealth.cloak(context, player);
        } else if (item == ShopItems.EVAC) {
            return moves.startEvac(context, player);
        } else if (item == ShopItems.RECALL) {
            return recall(context, player);
        } else if (item == ShopItems.PULSE) {
            return stealth.pulse(context, player);
        } else if (item == ShopItems.RAID) {
            return raid(context, player);
        } else if (item == ShopItems.PICK_WILDCARD) {
            return pickWildcard(context, player);
        } else if (item == ShopItems.SUPPLY_FLARE) {
            return supplyFlare(context, player);
        }
        return Use.fail("shop.error.unknown");
    }

    private static Use throwItem(ServerPlayer player, ItemStack stack) {
        ServerLevel level = player.level();
        Projectile.spawnProjectileFromRotation(Snowball::new, level, stack.copyWithCount(1), player, 0.0F, 1.5F, 1.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS,
                0.6F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        return Use.DONE;
    }

    /** A thrown Flashbang or Slow Splash landed at {@code at}; {@code thrower} may be gone. */
    public void thrownLanded(GameContext context, ItemStack item, ServerPlayer thrower, ServerLevel level, Vec3 at) {
        boolean flash = item.is(ShopItems.FLASHBANG);
        double radius = flash ? FLASH_RADIUS : SLOW_RADIUS;
        int now = context.getServer().getTickCount();
        int hit = 0;
        for (ServerPlayer target : context.getActiveParticipants()) {
            boolean side = flash ? context.getTeamManager().isHunter(target) : context.getTeamManager().isRunner(target);
            if (!side || target.level() != level || target.position().distanceToSqr(at) > radius * radius) {
                continue;
            }
            hit++;
            if (flash) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, FLASH_TICKS, 0, false, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, FLASH_TICKS, 0, false, false, true));
                addTimer(target, "flashbang", now, FLASH_TICKS, thrower == null ? "" : PlayerUtil.displayNameSpec(thrower));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SLOW_TICKS, 1, false, true, true));
                addTimer(target, "slow_splash", now, SLOW_TICKS, thrower == null ? "" : PlayerUtil.displayNameSpec(thrower));
            }
        }
        if (flash) {
            level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, FLASH_COLOR), at.x, at.y + 0.5, at.z, 3, 0.2, 0.2, 0.2, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.5, at.z, 40, 1.5, 1.0, 1.5, 0.15);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 2.0F, 1.6F);
        } else {
            level.levelEvent(LevelEvent.PARTICLES_SPELL_POTION_SPLASH, BlockPos.containing(at), SLOW_COLOR);
        }
        if (thrower != null) {
            String key = flash ? "shop.notice.flashbang.hit" : "shop.notice.slow_splash.hit";
            thrower.sendSystemMessage(HunterWildcardText.translatable(key, hit).withStyle(hit > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
        }
    }

    private Use recall(GameContext context, ServerPlayer runner) {
        List<ServerPlayer> out = recallable(context, runner);
        if (out.isEmpty()) {
            return Use.fail("shop.error.no_one_out");
        }
        if (out.size() == 1) {
            return moves.startRecall(context, runner, out.getFirst());
        }
        List<ShopPayloads.Option> options = new ArrayList<>();
        for (ServerPlayer target : out) {
            options.add(new ShopPayloads.Option(target.getUUID().toString(), PlayerUtil.displayNameSpec(target),
                    HunterWildcardText.spec("shop.pick.recall.detail")));
        }
        return openPick(runner, "recall", HunterWildcardText.spec("shop.pick.recall.title"), options);
    }

    private List<ServerPlayer> recallable(GameContext context, ServerPlayer runner) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer teammate : context.getRunners()) {
            if (teammate != runner && respawns.isOut(teammate) && teammate.isAlive() && !moves.wasRecalled(teammate.getUUID())) {
                out.add(teammate);
            }
        }
        return out;
    }

    private Use raid(GameContext context, ServerPlayer hunter) {
        List<ServerPlayer> targets = raidTargets(context, hunter);
        if (targets.isEmpty()) {
            return Use.fail("shop.error.no_runner_here");
        }
        if (targets.size() == 1) {
            return moves.startRaid(context, hunter, targets.getFirst());
        }
        List<ShopPayloads.Option> options = new ArrayList<>();
        for (ServerPlayer runner : targets) {
            options.add(new ShopPayloads.Option(runner.getUUID().toString(), PlayerUtil.displayNameSpec(runner),
                    HunterWildcardText.spec("shop.pick.raid.detail", PlayerUtil.roundDistance(Math.sqrt(hunter.distanceToSqr(runner))))));
        }
        return openPick(hunter, "raid", HunterWildcardText.spec("shop.pick.raid.title"), options);
    }

    private List<ServerPlayer> raidTargets(GameContext context, ServerPlayer hunter) {
        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer runner : context.getActiveRunners()) {
            if (runner.level() == hunter.level() && !stealth.cloaked(runner.getUUID())) {
                targets.add(runner);
            }
        }
        return targets;
    }

    private Use pickWildcard(GameContext context, ServerPlayer player) {
        String error = wildcardError(context);
        if (error != null) {
            return Use.fail(error);
        }
        List<ShopPayloads.Option> options = new ArrayList<>();
        for (String card : wildcards.drawableCards(context)) {
            options.add(new ShopPayloads.Option(card, HunterWildcardText.wildcardNameKey(card), HunterWildcardText.wildcardDescriptionKey(card)));
        }
        if (options.isEmpty()) {
            return Use.fail("shop.error.no_next_wildcard");
        }
        return openPick(player, "pick_wildcard", HunterWildcardText.spec("shop.pick.wildcard.title"), options);
    }

    private String wildcardError(GameContext context) {
        if (context.getConfig().wildcardsOff()) {
            return "shop.error.wildcards_off";
        }
        return wildcards.hasRuleInProgress() ? "shop.error.card_in_play" : null;
    }

    private Use openPick(ServerPlayer player, String itemId, String title, List<ShopPayloads.Option> options) {
        picking.put(player.getUUID(), itemId);
        ShopPayloads.send(player, new ShopPayloads.Pick(itemId, title, options));
        return Use.STARTED;
    }

    /** The choice for a list opened by {@link #openPick}; an empty choice closes it. */
    public void choose(GameContext context, ServerPlayer player, String itemId, String choice, long round) {
        String open = picking.remove(player.getUUID());
        if (open == null || !open.equals(itemId) || choice.isEmpty()) {
            return;
        }
        Item item = switch (itemId) {
            case "recall" -> ShopItems.RECALL;
            case "raid" -> ShopItems.RAID;
            default -> ShopItems.PICK_WILDCARD;
        };
        if (!GameContext.isInField(player) || !ShopItems.has(player, item, round)) {
            player.sendSystemMessage(HunterWildcardText.translatable("shop.error.item_gone").withStyle(ChatFormatting.RED), true);
            return;
        }
        Use use = switch (itemId) {
            case "recall" -> {
                ServerPlayer target = byId(context, choice);
                yield target != null && recallable(context, player).contains(target)
                        ? moves.startRecall(context, player, target) : Use.fail("shop.error.recall_gone");
            }
            case "raid" -> {
                ServerPlayer target = byId(context, choice);
                yield target != null && raidTargets(context, player).contains(target)
                        ? moves.startRaid(context, player, target) : Use.fail("shop.error.no_runner_here");
            }
            default -> playWildcard(context, player, choice);
        };
        if (use.outcome() == Outcome.DONE) {
            ShopItems.takeOne(player, item, round);
        } else if (use.outcome() == Outcome.FAILED) {
            player.sendSystemMessage(HunterWildcardText.fromSpec(use.error()).copy().withStyle(ChatFormatting.RED), true);
        }
    }

    private static ServerPlayer byId(GameContext context, String id) {
        try {
            return context.getServer().getPlayerList().getPlayer(UUID.fromString(id));
        } catch (IllegalArgumentException malformed) {
            // A client sent something that is no player id: treat it as a target that is gone.
            return null;
        }
    }

    private Use playWildcard(GameContext context, ServerPlayer player, String card) {
        String error = wildcardError(context);
        if (error != null) {
            return Use.fail(error);
        }
        if (!wildcards.drawableCards(context).contains(card) || !wildcards.playNow(context, card)) {
            return Use.fail("shop.error.card_unavailable");
        }
        player.level().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 60, 0.6, 0.8, 0.6, 0.6);
        play(player, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F);
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.pick_wildcard.title"),
                HunterWildcardText.spec("shop.notice.pick_wildcard.line", PlayerUtil.displayNameSpec(player),
                        HunterWildcardText.wildcardNameKey(card)), "", "shop");
        return Use.DONE;
    }

    private Use supplyFlare(GameContext context, ServerPlayer player) {
        BlockPos pos = SupplyDropRule.callDrop(context, player);
        if (pos == null) {
            return Use.fail("shop.error.flare_blocked");
        }
        ServerLevel level = player.level();
        // The rising sparks are for everyone else: falling back, they would fill the caller's own camera.
        forOthers(player, ParticleTypes.FIREWORK, player.getY() + 2.0, 40, 0.2, 2.0, 0.2, 0.05);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFF5A3C), player.getX(), player.getY() + 8.0, player.getZ(), 1, 0, 0, 0, 0);
        HunterWildcardPackets.sendHudFeedback(context, HunterWildcardText.spec("shop.notice.flare.title"),
                HunterWildcardText.spec("shop.notice.flare.line", PlayerUtil.displayNameSpec(player), pos.getX(), pos.getZ()), "", "shop");
        level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0F, 0.8F);
        return Use.DONE;
    }

    // ---------------------------------------------------------------- offers that take effect when bought

    /** Why {@code offer} cannot take effect for {@code player} now (a translation spec), or null when it can. */
    public String instantError(GameContext context, ServerPlayer player, ShopCatalog.Offer offer) {
        return switch (offer.id()) {
            case "extra_life", "team_life" -> respawns.livesFor(player) < 0 ? HunterWildcardText.spec("shop.error.lives_unlimited") : null;
            case "instant_respawn" -> respawnTarget(context, player) == null ? HunterWildcardText.spec("shop.error.no_one_waiting") : null;
            case "rift_tracker" -> riftTracker ? HunterWildcardText.spec("shop.error.tracker_active") : null;
            default -> null;
        };
    }

    /** Applies a bought offer that takes effect at once; {@link #instantError} said it can. */
    public void applyInstant(GameContext context, ServerPlayer player, ShopCatalog.Offer offer) {
        switch (offer.id()) {
            case "extra_life" -> {
                respawns.grantLives(context, player, 1);
                lifeEffect(player, respawns.livesFor(player));
            }
            case "team_life" -> {
                for (ServerPlayer runner : context.getRunners()) {
                    if (!respawns.isOut(runner) && respawns.grantLives(context, runner, 1)) {
                        lifeEffect(runner, respawns.livesFor(runner));
                    }
                }
            }
            case "instant_respawn" -> {
                ServerPlayer target = respawnTarget(context, player);
                respawns.reviveNow(target);
                boosts.add(target.getUUID());
                if (target != player) {
                    target.sendSystemMessage(HunterWildcardText.translatable("shop.notice.instant_respawn.by", PlayerUtil.displayNameText(player))
                            .withStyle(ChatFormatting.GREEN), true);
                }
            }
            case "rift_tracker" -> {
                riftTracker = true;
                compass.refreshSoon();
                for (ServerPlayer hunter : context.getHunters()) {
                    hunter.sendSystemMessage(HunterWildcardText.translatable("shop.notice.rift_tracker.line").withStyle(ChatFormatting.AQUA), true);
                    play(hunter, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.3F);
                    hunter.level().sendParticles(ParticleTypes.REVERSE_PORTAL, hunter.getX(), hunter.getY() + 1.0, hunter.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
                }
            }
            default -> {
                // Only the four offers above take effect when bought.
            }
        }
    }

    private static void lifeEffect(ServerPlayer runner, int lives) {
        if (runner.isSpectator()) {
            runner.sendSystemMessage(HunterWildcardText.translatable("shop.notice.life.gained", lives).withStyle(ChatFormatting.GREEN), true);
            return;
        }
        runner.level().sendParticles(ParticleTypes.HEART, runner.getX(), runner.getY() + 1.8, runner.getZ(), 8, 0.5, 0.3, 0.5, 0.0);
        runner.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, runner.getX(), runner.getY() + 1.0, runner.getZ(), 30, 0.5, 0.8, 0.5, 0.3);
        play(runner, SoundEvents.TOTEM_USE, 1.4F);
        runner.sendSystemMessage(HunterWildcardText.translatable("shop.notice.life.gained", lives).withStyle(ChatFormatting.GREEN), true);
    }

    /** Who Instant Respawn brings back for {@code buyer}: the buyer while they wait, else the teammate who waits longest. */
    private ServerPlayer respawnTarget(GameContext context, ServerPlayer buyer) {
        if (respawns.isWaitingForRespawn(buyer)) {
            return buyer;
        }
        ServerPlayer longest = null;
        for (ServerPlayer hunter : context.getHunters()) {
            if (respawns.isWaitingForRespawn(hunter) && (longest == null || respawns.waitSeconds(hunter) > respawns.waitSeconds(longest))) {
                longest = hunter;
            }
        }
        return longest;
    }

    // ---------------------------------------------------------------- events

    /** {@code attacker} hurt {@code victim}, both players of the round. */
    public void onPlayerHit(GameContext context, ServerPlayer victim, ServerPlayer attacker) {
        int now = context.getServer().getTickCount();
        boolean runnerHit = context.getTeamManager().isRunner(victim) && context.getTeamManager().isHunter(attacker);
        boolean hunterHit = context.getTeamManager().isHunter(victim) && context.getTeamManager().isRunner(attacker);
        if (runnerHit) {
            hints.fight(victim, attacker, true, now);
        } else if (hunterHit) {
            hints.fight(attacker, victim, false, now);
        }
    }

    /** {@code player} took damage: a channel breaks. */
    public void onDamaged(ServerPlayer player) {
        moves.interrupt(player);
    }

    /** {@code attacker} hurt someone: a Cloak ends. */
    public void onDamageDealt(ServerPlayer attacker) {
        if (stealth.reveal(attacker) && compass != null) {
            compass.refreshSoon();
            smoke(attacker, 20);
        }
    }

    /** {@code player} stands in the field again after waiting to respawn or being recalled. */
    public void onRevived(GameContext context, ServerPlayer player) {
        if (boosts.remove(player.getUUID())) {
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, RESPAWN_BOOST_TICKS, 1));
            player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, RESPAWN_BOOST_TICKS, 0));
            addTimer(player, "instant_respawn", context.getServer().getTickCount(), RESPAWN_BOOST_TICKS, "");
            player.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 1.0, 0.5, 0.4);
            play(player, SoundEvents.TOTEM_USE, 1.6F);
        }
    }

    /** {@code player} drank or ate a stack bought in the shop; the Chase Swiftness potion shows its running time. */
    public void onConsumed(GameContext context, ServerPlayer player, ItemStack stack) {
        Component name = stack.get(DataComponents.ITEM_NAME);
        if (stack.is(Items.POTION) && name != null && name.getContents() instanceof TranslatableContents key
                && key.getKey().equals(HunterWildcardText.key("item.shop.chase_swiftness"))) {
            addTimer(player, "chase_swiftness", context.getServer().getTickCount(), CHASE_TICKS, "");
            player.level().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 20, 0.4, 0.1, 0.4, 0.05);
            play(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.6F);
        }
    }

    private void addTimer(ServerPlayer player, String offer, int now, int ticks, String label) {
        timers.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).put(offer, new Timer(now, now + ticks, label));
    }

    // ---------------------------------------------------------------- tick and HUD state

    public void tick(GameContext context, long round) {
        int now = context.getServer().getTickCount();
        if (stealth.tick(context, this::cardAgainstCloak) && compass != null) {
            compass.refreshSoon();
        }
        moves.tick(context, respawns, round);
        dropOldTimers(now);
        if (now % 20 == 0) {
            stealth.showDecoys(context);
        }
        if (now % SYNC_INTERVAL != 0) {
            return;
        }
        boolean hint = now % HINT_INTERVAL == 0;
        for (ServerPlayer player : context.getParticipants()) {
            List<String> fits = hints.fits(context, player, respawns, compass, this, now);
            sync(context, player, fits, now);
            if (hint) {
                ShopPayloads.Hint next = hints.next(context, player, fits, points, now);
                if (next != null) {
                    ShopPayloads.send(player, next);
                }
            }
        }
    }

    private void dropOldTimers(int now) {
        Iterator<Map<String, Timer>> it = timers.values().iterator();
        while (it.hasNext()) {
            Map<String, Timer> mine = it.next();
            mine.values().removeIf(timer -> now >= timer.end());
            if (mine.isEmpty()) {
                it.remove();
            }
        }
    }

    /** Sends the player's HUD state when it changed. */
    private void sync(GameContext context, ServerPlayer player, List<String> fits, int now) {
        List<ShopPayloads.Bar> bars = new ArrayList<>();
        stealth.bars(context, player, now, bars);
        moves.bars(context, player, now, bars);
        for (Map.Entry<String, Timer> entry : timers.getOrDefault(player.getUUID(), Map.of()).entrySet()) {
            Timer timer = entry.getValue();
            bars.add(new ShopPayloads.Bar(entry.getKey(), ShopPayloads.State.TIMER, timer.end() - now, timer.end() - timer.start(), timer.label()));
        }
        List<UUID> hidden = context.getTeamManager().isRunner(player) ? List.of() : stealth.cloakedRunners();
        var role = context.getTeamManager().getRole(player);
        Map<String, Integer> team = role == null ? Map.of() : points.teamBought(role);
        List<ShopPayloads.Bar> absolute = new ArrayList<>(bars.size());
        for (ShopPayloads.Bar bar : bars) {
            absolute.add(new ShopPayloads.Bar(bar.offer(), bar.kind(), now + bar.remaining(), bar.total(), bar.label()));
        }
        ShopPayloads.State signature = new ShopPayloads.State(absolute, hidden, List.copyOf(fits), team);
        if (signature.equals(sent.get(player.getUUID()))) {
            return;
        }
        sent.put(player.getUUID(), signature);
        ShopPayloads.send(player, new ShopPayloads.State(bars, hidden, List.copyOf(fits), team));
    }

    static void play(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.8F, pitch);
    }

    /**
     * A puff of smoke round {@code player} as the Cloak starts or ends. Others see it at body height; the player sees
     * thin smoke at their feet, because large smoke at body height fills their own camera.
     */
    static void smoke(ServerPlayer player, int count) {
        player.level().sendParticles(player, ParticleTypes.SMOKE, false, false, player.getX(), player.getY() + 0.1, player.getZ(),
                count, 0.5, 0.05, 0.5, 0.02);
        forOthers(player, ParticleTypes.LARGE_SMOKE, player.getY() + 1.0, count, 0.4, 0.8, 0.4, 0.02);
    }

    /** Particles round {@code player} that everyone else sees; they would fill the player's own camera. */
    static void forOthers(ServerPlayer player, ParticleOptions type, double y, int count, double dx, double dy, double dz, double speed) {
        ServerLevel level = player.level();
        for (ServerPlayer viewer : level.players()) {
            if (viewer != player) {
                level.sendParticles(viewer, type, false, false, player.getX(), y, player.getZ(), count, dx, dy, dz, speed);
            }
        }
    }
}
