package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.Arena;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.EncounterPayload;
import com.xiaoming.hunterwildcard.team.TeamManager;
import com.xiaoming.hunterwildcard.ui.MessageManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The encounter deck: a card drawn the moment a hunter and a runner come face to face, played only for the players of
 * that fight until it is over.
 *
 * <ul>
 *   <li>Two players <em>see each other</em> when they are in the field, in one dimension outside the duel arena,
 *       within {@link ModConfig#encounterTriggerBlocks}, neither is invisible and no block cuts the line from one's
 *       eyes to the other's. This is checked once a second.</li>
 *   <li>A fight starts when a hunter and a runner see each other, or when a participant hurts one of the other side
 *       (from any distance, so a shot from afar counts), while no fight runs, the cooldown after the last one is over
 *       and no stalemate duel is revealed or fought. Its members are the two of them and every participant in the
 *       field within {@link ModConfig#encounterJoinRadiusBlocks} of either.</li>
 *   <li>A participant who sees a member of the other side, or trades a hit with one, joins the fight midway (the card
 *       treats them as a player coming back into the field). A member who gets farther than
 *       {@link ModConfig#encounterSeparationBlocks} from every member of the other side leaves it again, and the card
 *       takes back what it gave them.</li>
 *   <li>The fight ends when for {@link ModConfig#encounterCalmSeconds} no hunter and runner of it hurt or saw each
 *       other, when none of them are within the separation distance any more, when one side has nobody left in the
 *       field, or after {@link ModConfig#encounterMaxSeconds}. Then {@link ModConfig#encounterCooldownSeconds} pass
 *       before the next one. A stalemate duel that begins ends the fight at once, so no card follows its two fighters
 *       into the arena.</li>
 * </ul>
 *
 * <p>One fight runs at a time: rules keep state, and the players of one round seldom fight in two places at once. The
 * card runs through an {@link EncounterContext}, so it sees only the fight's members as participants. These rules are
 * instances of their own, apart from the ones the situation deck holds; a card the situation side runs right now (the
 * debug page can start any card there) is not drawn for a fight.</p>
 */
public class EncounterManager {
    /** Members get the fuse this often; everyone gets the start, the end and every change of members at once. */
    private static final int SYNC_INTERVAL_TICKS = 10;
    /** Members, strays, newcomers and who sees whom are checked this often: line-of-sight tests cost too much per tick. */
    private static final int CHECK_INTERVAL_TICKS = 20;

    private final List<WildcardRule> rules = new ArrayList<>();
    private final MessageManager messageManager;
    private final Map<String, Integer> drawCounts = new HashMap<>();
    private Encounter current;
    private int cooldownTicks;
    /** Ticks since the last look for a hunter and a runner in sight of each other while no fight runs. */
    private int idleTicks;
    private int serial;
    private String lastDrawn;
    private Supplier<Set<String>> roundBans = Set::of;
    private Function<GameContext, DrawWeighting.Situation> situationSource = context -> DrawWeighting.Situation.EVEN;
    /** The id of the card the situation side runs or reveals now, or null. */
    private Supplier<String> situationCard = () -> null;
    private Consumer<String> startListener = id -> {
    };

    /** One running fight. */
    private static final class Encounter {
        final WildcardRule rule;
        final Set<UUID> members = new LinkedHashSet<>();
        int ticks;
        int calmTicks;

        Encounter(WildcardRule rule) {
            this.rule = rule;
        }
    }

    public EncounterManager(MessageManager messageManager) {
        this.messageManager = messageManager;
        for (WildcardRule rule : WildcardRuleRegistry.createRegisteredRules()) {
            if (WildcardCatalog.isEncounter(rule.getName())) {
                rules.add(rule);
            }
        }
    }

    public void roundBansSource(Supplier<Set<String>> source) {
        roundBans = source;
    }

    public void drawSituationSource(Function<GameContext, DrawWeighting.Situation> source) {
        situationSource = source;
    }

    public void situationCardSource(Supplier<String> source) {
        situationCard = source;
    }

    /** Told the id of every encounter card that starts, for the round log. */
    public void onRuleStarted(Consumer<String> listener) {
        startListener = listener;
    }

    /** A new round: no fight, no cooldown, no card drawn yet. Call {@link #clear} first if a fight may still run. */
    public void reset() {
        current = null;
        cooldownTicks = 0;
        idleTicks = 0;
        lastDrawn = null;
        drawCounts.clear();
    }

    /** Ends the running fight, if any, without a cooldown (the round ended or was reset). */
    public void clear(GameContext round) {
        if (current != null) {
            end(round, EncounterPayload.STOPPED);
        }
        cooldownTicks = 0;
    }

    public boolean isRunning() {
        return current != null;
    }

    /** The running fight's card id, or null. */
    public String activeCardId() {
        return current == null ? null : current.rule.getName();
    }

    /** The running fight's card while {@code player} is in that fight, otherwise null. */
    public WildcardRule ruleFor(Entity player) {
        return current != null && player != null && current.members.contains(player.getUUID()) ? current.rule : null;
    }

    public boolean isMember(ServerPlayer player) {
        return ruleFor(player) != null;
    }

    /** Ticks left before the next fight can start; 0 when one can start now. */
    public int cooldownTicks() {
        return cooldownTicks;
    }

    /** The situation side starts a card that a fight plays right now (only the debug page does): the fight ends first. */
    public void yieldCard(GameContext round, String cardId) {
        if (current != null && current.rule.getName().equals(cardId)) {
            end(round, EncounterPayload.STOPPED);
        }
    }

    public void tick(GameContext round) {
        if (cooldownTicks > 0) {
            cooldownTicks--;
        }
        Encounter fight = current;
        if (fight == null) {
            if (++idleTicks >= CHECK_INTERVAL_TICKS) {
                idleTicks = 0;
                startOnSight(round);
            }
            return;
        }
        ModConfig config = round.getConfig();
        if (!encountersOn(config) || duelOn()) {
            end(round, EncounterPayload.STOPPED);
            return;
        }
        fight.ticks++;
        fight.calmTicks--;
        EncounterContext context = context(round, fight);
        if (fight.ticks % CHECK_INTERVAL_TICKS == 0) {
            int reason = checkMembers(round, context, fight);
            if (reason != EncounterPayload.RUNNING) {
                end(round, reason);
                return;
            }
            watchSight(round, context, fight);
            if (current != fight) {
                return;
            }
        }
        if (fight.calmTicks <= 0) {
            end(round, EncounterPayload.CALM);
            return;
        }
        int maxTicks = config.encounterMaxSeconds * 20;
        if (fight.ticks >= maxTicks) {
            end(round, EncounterPayload.TIME);
            return;
        }
        fight.rule.onTick(context, maxTicks - fight.ticks);
        if (current == fight && fight.ticks % SYNC_INTERVAL_TICKS == 0) {
            for (ServerPlayer member : context.getParticipants()) {
                EncounterPayload.send(member, payload(context, fight, true, EncounterPayload.RUNNING));
            }
        }
    }

    /**
     * A participant hurt one of the other side: starts a fight, adds a newcomer to the running one or keeps it
     * going. Only called during a running round.
     */
    public void onCrossTeamHit(GameContext round, ServerPlayer attacker, ServerPlayer victim) {
        TeamManager teams = round.getTeamManager();
        if (teams.getRole(attacker) == null || teams.getRole(victim) == null || teams.getRole(attacker) == teams.getRole(victim)
                || !GameContext.isInField(attacker) || !GameContext.isInField(victim)
                || Arena.isArenaLevel(attacker.level()) || Arena.isArenaLevel(victim.level())) {
            return;
        }
        Encounter fight = current;
        if (fight == null) {
            tryStart(round, attacker, victim);
            return;
        }
        boolean attackerIn = fight.members.contains(attacker.getUUID());
        boolean victimIn = fight.members.contains(victim.getUUID());
        if (!attackerIn && !victimIn) {
            // A second fight elsewhere: one fight at a time, it gets no card.
            return;
        }
        fight.calmTicks = round.getConfig().encounterCalmSeconds * 20;
        if (!attackerIn) {
            join(round, fight, attacker);
        } else if (!victimIn) {
            join(round, fight, victim);
        }
    }

    /**
     * Starts a fight with exactly these members and this card, ignoring the cooldown, the switches and the draw; for
     * the client tests.
     */
    public boolean forceStart(GameContext round, String cardId, List<ServerPlayer> members) {
        if (current != null) {
            end(round, EncounterPayload.STOPPED);
        }
        for (WildcardRule rule : rules) {
            if (rule.getName().equals(cardId)) {
                Set<UUID> ids = new LinkedHashSet<>();
                members.forEach(player -> ids.add(player.getUUID()));
                start(round, rule, ids);
                return true;
            }
        }
        return false;
    }

    /** The closest hunter and runner who see each other start a fight, when one can start. */
    private void startOnSight(GameContext round) {
        if (!canStart(round.getConfig())) {
            return;
        }
        int blocks = round.getConfig().encounterTriggerBlocks;
        ServerPlayer hunter = null;
        ServerPlayer runner = null;
        double closest = Double.MAX_VALUE;
        for (ServerPlayer h : round.getActiveHunters()) {
            for (ServerPlayer r : round.getActiveRunners()) {
                double distance = h.distanceToSqr(r);
                if (distance < closest && inSight(h, r, blocks)) {
                    closest = distance;
                    hunter = h;
                    runner = r;
                }
            }
        }
        if (hunter != null) {
            tryStart(round, hunter, runner);
        }
    }

    /**
     * Once a second during a fight: a participant who sees a member of the other side joins it, and while any hunter
     * and runner of it see each other the fight stays as fresh as after a hit.
     */
    private void watchSight(GameContext round, EncounterContext context, Encounter fight) {
        ModConfig config = round.getConfig();
        int blocks = config.encounterTriggerBlocks;
        TeamManager teams = round.getTeamManager();
        List<ServerPlayer> hunters = context.getActiveHunters();
        List<ServerPlayer> runners = context.getActiveRunners();
        boolean seen = false;
        for (ServerPlayer player : round.getActiveParticipants()) {
            boolean hunter = teams.isHunter(player);
            List<ServerPlayer> foes = hunter ? runners : hunters;
            boolean member = fight.members.contains(player.getUUID());
            if (member && !hunter) {
                // Every hunter-and-runner pair is looked at once, from the hunter's side.
                continue;
            }
            for (ServerPlayer foe : foes) {
                if (inSight(player, foe, blocks)) {
                    seen = true;
                    if (!member) {
                        join(round, fight, player);
                    }
                    break;
                }
            }
            if (current != fight) {
                return;
            }
        }
        if (seen) {
            fight.calmTicks = config.encounterCalmSeconds * 20;
        }
    }

    /**
     * Whether {@code a} and {@code b} see each other within {@code blocks}: one dimension outside the duel arena,
     * neither of them invisible, and no block on the line from one's eyes to the other's.
     */
    private static boolean inSight(ServerPlayer a, ServerPlayer b, int blocks) {
        return a.level() == b.level() && !Arena.isArenaLevel(a.level())
                && a.distanceToSqr(b) <= (double) blocks * blocks
                && !a.isInvisible() && !b.isInvisible()
                && a.hasLineOfSight(b);
    }

    private void tryStart(GameContext round, ServerPlayer one, ServerPlayer other) {
        ModConfig config = round.getConfig();
        if (!canStart(config)) {
            return;
        }
        Set<UUID> members = new LinkedHashSet<>();
        members.add(one.getUUID());
        members.add(other.getUUID());
        double reach = (double) config.encounterJoinRadiusBlocks * config.encounterJoinRadiusBlocks;
        for (ServerPlayer player : round.getActiveParticipants()) {
            if (player.level() == one.level() && (player.distanceToSqr(one) <= reach || player.distanceToSqr(other) <= reach)) {
                members.add(player.getUUID());
            }
        }
        Encounter probe = new Encounter(null);
        probe.members.addAll(members);
        EncounterContext context = context(round, probe);
        List<WildcardRule> candidates = candidates(context);
        if (candidates.isEmpty()) {
            return;
        }
        start(round, pick(context, candidates), members);
    }

    private static boolean encountersOn(ModConfig config) {
        return config.encounterCards && !config.wildcardsOff();
    }

    /** No fight runs or follows within the cooldown, the deck is on, and no stalemate duel holds the stage. */
    private boolean canStart(ModConfig config) {
        return current == null && cooldownTicks == 0 && encountersOn(config) && !duelOn();
    }

    /** The situation side reveals or runs the duel (a stalemate's, or one the debug page started). */
    private boolean duelOn() {
        return WildcardIds.DUEL.equals(situationCard.get());
    }

    /** Enabled, not banned this round, not run by the situation side now, able to start; not the last card if possible. */
    private List<WildcardRule> candidates(EncounterContext context) {
        ModConfig config = context.getConfig();
        Set<String> bans = roundBans.get();
        String busy = situationCard.get();
        List<WildcardRule> candidates = new ArrayList<>();
        for (WildcardRule rule : rules) {
            String id = rule.getName();
            if (config.isWildcardEnabled(id) && !bans.contains(id) && !id.equals(busy) && rule.canStart(context)) {
                candidates.add(rule);
            }
        }
        if (lastDrawn != null && candidates.size() > 1) {
            candidates.removeIf(rule -> rule.getName().equals(lastDrawn));
        }
        return candidates;
    }

    /**
     * Cards drawn earlier this round weigh less, and the weighted draw's lean by the situation applies as for the
     * situation deck. The round's tally of leaning cards ({@link DrawWeighting.Tally}) counts the situation deck only:
     * a fight's card helps the fighters for a few seconds, and counting it would hold back the other deck's cards.
     */
    private WildcardRule pick(GameContext context, List<WildcardRule> candidates) {
        ModConfig config = context.getConfig();
        DrawWeighting.Situation situation = config.adaptiveWildcardDraw ? situationSource.apply(context) : DrawWeighting.Situation.EVEN;
        double[] weights = new double[candidates.size()];
        double total = 0.0;
        for (int i = 0; i < candidates.size(); i++) {
            WildcardRule rule = candidates.get(i);
            WildcardCatalog.Card card = WildcardCatalog.get(rule.getName());
            weights[i] = DrawWeighting.leanFactor(card.lean(), situation, null, config) / (1 + drawCounts.getOrDefault(rule.getName(), 0));
            total += weights[i];
        }
        Random random = context.getRandom();
        double roll = random.nextDouble() * total;
        for (int i = 0; i < candidates.size(); i++) {
            roll -= weights[i];
            if (roll <= 0.0) {
                return candidates.get(i);
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    private void start(GameContext round, WildcardRule rule, Set<UUID> members) {
        Encounter fight = new Encounter(rule);
        fight.members.addAll(members);
        fight.calmTicks = round.getConfig().encounterCalmSeconds * 20;
        current = fight;
        serial++;
        lastDrawn = rule.getName();
        drawCounts.merge(rule.getName(), 1, Integer::sum);

        EncounterContext context = context(round, fight);
        CardItems.beginSession(rule.getName());
        rule.onStart(context);
        if (current != fight) {
            return;
        }
        Component hunters = names(context.getHunters());
        Component runners = names(context.getRunners());
        for (ServerPlayer player : round.getParticipants()) {
            boolean member = fight.members.contains(player.getUUID());
            EncounterPayload.send(player, payload(context, fight, member, EncounterPayload.RUNNING));
            player.sendSystemMessage(HunterWildcardText.prefixed(member
                    ? HunterWildcardText.translatable("msg.encounter.started", rule.getDisplayName())
                    : HunterWildcardText.translatable("msg.encounter.elsewhere", hunters, runners, rule.getDisplayName())));
        }
        startListener.accept(rule.getName());
    }

    private void join(GameContext round, Encounter fight, ServerPlayer player) {
        fight.members.add(player.getUUID());
        EncounterContext context = context(round, fight);
        fight.rule.onPlayerRespawn(context, player);
        messageManager.direct(player, HunterWildcardText.translatable("msg.encounter.joined", fight.rule.getDisplayName()));
        sendMembers(round, context, fight);
    }

    private void leave(GameContext round, Encounter fight, ServerPlayer player, boolean tell) {
        EncounterContext context = context(round, fight);
        fight.rule.onPlayerLeave(context, player);
        fight.members.remove(player.getUUID());
        if (tell) {
            messageManager.direct(player, HunterWildcardText.translatable("msg.encounter.left", fight.rule.getDisplayName()));
        }
        EncounterPayload.send(player, payload(context, fight, false, EncounterPayload.RUNNING));
        sendMembers(round, context, fight);
    }

    /**
     * Drops members who left the round and members who strayed from the fight; returns why the fight is over, or
     * {@link EncounterPayload#RUNNING}.
     */
    private int checkMembers(GameContext round, EncounterContext context, Encounter fight) {
        TeamManager teams = round.getTeamManager();
        fight.members.removeIf(id -> {
            ServerPlayer player = round.getServer().getPlayerList().getPlayer(id);
            return player == null || teams.getRole(player) == null;
        });
        List<ServerPlayer> hunters = context.getActiveHunters();
        List<ServerPlayer> runners = context.getActiveRunners();
        if (hunters.isEmpty() || runners.isEmpty()) {
            return EncounterPayload.DOWN;
        }
        double apart = (double) round.getConfig().encounterSeparationBlocks * round.getConfig().encounterSeparationBlocks;
        List<ServerPlayer> strayed = new ArrayList<>();
        boolean anyClose = false;
        for (ServerPlayer hunter : hunters) {
            boolean close = closeToAny(hunter, runners, apart);
            anyClose |= close;
            if (!close) {
                strayed.add(hunter);
            }
        }
        for (ServerPlayer runner : runners) {
            if (!closeToAny(runner, hunters, apart)) {
                strayed.add(runner);
            }
        }
        if (!anyClose) {
            return EncounterPayload.APART;
        }
        for (ServerPlayer player : strayed) {
            leave(round, fight, player, true);
        }
        return EncounterPayload.RUNNING;
    }

    private static boolean closeToAny(ServerPlayer player, List<ServerPlayer> others, double maxSquared) {
        for (ServerPlayer other : others) {
            if (other.level() == player.level() && other.distanceToSqr(player) <= maxSquared) {
                return true;
            }
        }
        return false;
    }

    private void end(GameContext round, int reason) {
        Encounter fight = current;
        if (fight == null) {
            return;
        }
        EncounterContext context = context(round, fight);
        List<ServerPlayer> members = context.getParticipants();
        current = null;
        fight.rule.onStop(context);
        CardItems.endSession(fight.rule.getName());
        cooldownTicks = reason == EncounterPayload.STOPPED ? 0 : round.getConfig().encounterCooldownSeconds * 20;
        EncounterPayload over = new EncounterPayload(serial, "", false, 0, 0, List.of(), List.of(), reason);
        for (ServerPlayer player : round.getParticipants()) {
            EncounterPayload.send(player, over);
        }
        if (reason != EncounterPayload.STOPPED) {
            for (ServerPlayer member : members) {
                messageManager.direct(member, HunterWildcardText.translatable("msg.encounter.ended." + reasonKey(reason),
                        fight.rule.getDisplayName()));
            }
        }
    }

    private static String reasonKey(int reason) {
        return switch (reason) {
            case EncounterPayload.CALM -> "calm";
            case EncounterPayload.APART -> "apart";
            case EncounterPayload.DOWN -> "down";
            default -> "time";
        };
    }

    private void sendMembers(GameContext round, EncounterContext context, Encounter fight) {
        for (ServerPlayer player : round.getParticipants()) {
            boolean member = fight.members.contains(player.getUUID());
            EncounterPayload.send(player, payload(context, fight, member, EncounterPayload.RUNNING));
        }
    }

    private EncounterPayload payload(EncounterContext context, Encounter fight, boolean member, int ended) {
        return new EncounterPayload(serial, fight.rule.getName(), member, fight.calmTicks,
                context.getConfig().encounterCalmSeconds * 20, plainNames(context.getHunters()), plainNames(context.getRunners()), ended);
    }

    private static List<String> plainNames(List<ServerPlayer> players) {
        List<String> names = new ArrayList<>(players.size());
        for (ServerPlayer player : players) {
            names.add(player.getName().getString());
        }
        return names;
    }

    /** The players' names as one list, with the separator of the reader's language. */
    private static Component names(List<ServerPlayer> players) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < players.size(); i++) {
            if (i > 0) {
                list.append(HunterWildcardText.translatable("msg.encounter.name_separator"));
            }
            list.append(players.get(i).getDisplayName());
        }
        return list;
    }

    private static EncounterContext context(GameContext round, Encounter fight) {
        return new EncounterContext(round, fight.members);
    }

    // ---------------------------------------------------------------- events, for the fight's members only

    /** Called before the player is taken off their team, so the card still sees them as a member. */
    public void onPlayerLeave(GameContext round, ServerPlayer player) {
        Encounter fight = current;
        if (fight != null && fight.members.contains(player.getUUID())) {
            leave(round, fight, player, false);
        }
    }

    /** A member back in the field rejoins only when the fight is still near; otherwise they are out of it. */
    public void onPlayerRespawn(GameContext round, ServerPlayer player) {
        Encounter fight = current;
        if (fight == null || !fight.members.contains(player.getUUID())) {
            return;
        }
        EncounterContext context = context(round, fight);
        List<ServerPlayer> foes = round.getTeamManager().isHunter(player) ? context.getActiveRunners() : context.getActiveHunters();
        double apart = (double) round.getConfig().encounterSeparationBlocks * round.getConfig().encounterSeparationBlocks;
        if (closeToAny(player, foes, apart)) {
            fight.rule.onPlayerRespawn(context, player);
        } else {
            leave(round, fight, player, true);
        }
    }

    public void onPlayerDeath(GameContext round, ServerPlayer player) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onPlayerDeath(context(round, current), player);
        }
    }

    public void onEntityKilled(GameContext round, ServerPlayer killer, LivingEntity killed) {
        WildcardRule rule = ruleFor(killer);
        if (rule != null) {
            rule.onEntityKilled(context(round, current), killer, killed);
        }
    }

    public void onPlayerAttack(GameContext round, ServerPlayer player, Entity target) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onPlayerAttack(context(round, current), player, target);
        }
    }

    public void onPlayerDamaged(GameContext round, ServerPlayer player, DamageSource source, float damageTaken) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onPlayerDamaged(context(round, current), player, source, damageTaken);
        }
    }

    public void onPlayerAteFood(GameContext round, ServerPlayer player, ItemStack eatenStack) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onPlayerAteFood(context(round, current), player, eatenStack);
        }
    }

    public void onItemUse(GameContext round, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onItemUse(context(round, current), player, hand, stack);
        }
    }

    public void onBlockPlaced(GameContext round, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, BlockState before) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onBlockPlaced(context(round, current), player, world, pos, state, before);
        }
    }

    public void onBlockBroken(GameContext round, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onBlockBroken(context(round, current), player, world, pos, state);
        }
    }

    public void onDamageDealt(GameContext round, ServerPlayer attacker, LivingEntity victim, float damageDealt) {
        WildcardRule rule = ruleFor(attacker);
        if (rule != null) {
            rule.onDamageDealt(context(round, current), attacker, victim, damageDealt);
        }
    }

    public void onItemDropped(GameContext round, ServerPlayer player, ItemEntity item) {
        WildcardRule rule = ruleFor(player);
        if (rule != null) {
            rule.onItemDropped(context(round, current), player, item);
        }
    }

    /** The fight's card rescales damage a member takes or deals. */
    public float modifyDamage(GameContext round, LivingEntity victim, DamageSource source, float amount) {
        Encounter fight = current;
        if (fight == null) {
            return amount;
        }
        boolean involved = fight.members.contains(victim.getUUID())
                || source.getEntity() instanceof ServerPlayer attacker && fight.members.contains(attacker.getUUID());
        return involved ? fight.rule.modifyDamage(context(round, fight), victim, source, amount) : amount;
    }
}
