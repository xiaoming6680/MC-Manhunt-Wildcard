package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.duel.DuelRule;
import com.xiaoming.hunterwildcard.game.GameContext;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.ui.BossBarManager;
import com.xiaoming.hunterwildcard.ui.MessageManager;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class WildcardManager {
    private static final int WILDCARD_DRAW_DELAY_TICKS = 100;

    private final List<WildcardRule> registeredRules = WildcardRuleRegistry.createRegisteredRules();
    private final BossBarManager bossBarManager;
    private final MessageManager messageManager;

    private WildcardRule activeRule;
    private WildcardRule pendingRule;
    private Class<?> lastDrawnRuleClass;
    private final Map<Class<?>, Integer> drawCounts = new HashMap<>();
    /**
     * Cards drawn in the current cycle: none of them comes again until every card that can be drawn has come once;
     * then a new cycle starts.
     */
    private final java.util.Set<Class<?>> drawnThisCycle = new java.util.HashSet<>();
    /** Leaning cards drawn this round, for the weighted draw to keep the round even. */
    private final DrawWeighting.Tally tally = new DrawWeighting.Tally();
    /** 2 in the late game (wildcards come twice as often), 1 otherwise. */
    private int paceDivisor = 1;
    /** False while the card being revealed is a stalemate duel, which does not count as a draw. */
    private boolean pendingCounted;
    private int activeRuleRemainingTicks;
    private int activeRuleDurationTicks;
    private int pendingRuleDrawTicks;
    private int ticksUntilNextWildcard = -1;
    private boolean stopRequested;
    /** The card a Wildcard Foresight showed; it is the next one drawn while it can still be drawn. */
    private WildcardRule foreseenRule;
    /** Cards rerolled this round; each card can be rerolled once per round across the whole server. */
    private final java.util.Set<String> rerolledCards = new java.util.HashSet<>();
    /** Told the id of every card that starts (after its draw animation), for the round log. */
    private java.util.function.Consumer<String> startListener = id -> {
    };
    /** Reports the match situation for the weighted draw; the game manager installs the real one. */
    private java.util.function.Function<GameContext, DrawWeighting.Situation> situationSource = context -> DrawWeighting.Situation.EVEN;
    private DrawWeighting.Situation lastSituation = DrawWeighting.Situation.EVEN;
    private java.util.function.Supplier<java.util.Set<String>> roundBans = java.util.Set::of;

    public WildcardManager(BossBarManager bossBarManager, MessageManager messageManager) {
        this.bossBarManager = bossBarManager;
        this.messageManager = messageManager;
    }

    public void onRuleStarted(java.util.function.Consumer<String> listener) {
        startListener = listener;
    }

    public void drawSituationSource(java.util.function.Function<GameContext, DrawWeighting.Situation> source) {
        situationSource = source;
    }

    /** Where the cards banned for this round only come from (the lobby's bans, kept by the game). */
    public void roundBansSource(java.util.function.Supplier<java.util.Set<String>> source) {
        roundBans = source;
    }

    /** Enabled in the config and not banned for this round. */
    private boolean allowed(ModConfig config, String ruleName) {
        return config.isWildcardEnabled(ruleName) && !roundBans.get().contains(ruleName);
    }

    /** The situation the last draw was weighted by ({@link DrawWeighting.Situation#EVEN} when weighting was off). */
    public DrawWeighting.Situation lastDrawSituation() {
        return lastSituation;
    }

    public void reset() {
        CardItems.endAllSessions();
        drawCounts.clear();
        drawnThisCycle.clear();
        tally.reset();
        paceDivisor = 1;
        lastDrawnRuleClass = null;
        activeRule = null;
        forgetStalematePair();
        pendingRule = null;
        activeRuleRemainingTicks = 0;
        pendingRuleDrawTicks = 0;
        ticksUntilNextWildcard = -1;
        stopRequested = false;
        foreseenRule = null;
        rerolledCards.clear();
    }

    /**
     * Lets a rule end itself from inside its own onTick. Stopping synchronously there would null out
     * activeRule while tick() still uses it, which crashed the server; the stop is applied after onTick.
     */
    public void requestStop() {
        stopRequested = true;
    }

    public void tick(GameContext context) {
        if (pendingRule != null) {
            pendingRuleDrawTicks--;
            if (pendingRuleDrawTicks <= 0) {
                activatePendingRule(context);
            }
            return;
        }

        if (activeRule != null) {
            activeRuleRemainingTicks--;
            activeRule.onTick(context, activeRuleRemainingTicks);
            if (activeRule == null) {
                // A rule stopped itself synchronously anyway; nothing left to tick.
                stopRequested = false;
                return;
            }
            bossBarManager.updateWildcardBar(context, activeRule.getName(), activeRuleRemainingTicks, Math.max(1, activeRuleDurationTicks));

            if (activeRuleRemainingTicks <= 0 || stopRequested) {
                stopRequested = false;
                stopActiveRuleInternal(context, true);
            }
            return;
        }
        stopRequested = false;

        if (context.getConfig().wildcardsOff()) {
            ticksUntilNextWildcard = -1;
            return;
        }
        if (ticksUntilNextWildcard < 0) {
            ticksUntilNextWildcard = rollInterval(context);
        }

        ticksUntilNextWildcard--;
        if (ticksUntilNextWildcard <= 0) {
            startRandomRule(context);
        }
    }

    /** Called before the player is taken off their team, so the rule still sees them as a participant. */
    public void onPlayerLeave(GameContext context, ServerPlayer player) {
        if (activeRule != null) {
            activeRule.onPlayerLeave(context, player);
        }
    }

    public void onPlayerRespawn(GameContext context, ServerPlayer player) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onPlayerRespawn(context, player);
        }
    }

    public void onPlayerDeath(GameContext context, ServerPlayer player) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onPlayerDeath(context, player);
        }
    }

    public void onEntityKilled(GameContext context, ServerPlayer killer, LivingEntity killed) {
        if (shouldForwardRuleEvent(context, killer)) {
            activeRule.onEntityKilled(context, killer, killed);
        }
    }

    public void onPlayerAttack(GameContext context, ServerPlayer player, Entity target) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onPlayerAttack(context, player, target);
        }
    }

    public void onPlayerDamaged(GameContext context, ServerPlayer player, DamageSource source, float damageTaken) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onPlayerDamaged(context, player, source, damageTaken);
        }
    }

    public void onPlayerAteFood(GameContext context, ServerPlayer player, ItemStack eatenStack) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onPlayerAteFood(context, player, eatenStack);
        }
    }

    public void onItemUse(GameContext context, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onItemUse(context, player, hand, stack);
        }
    }

    public void onBlockPlaced(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, BlockState before) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onBlockPlaced(context, player, world, pos, state, before);
        }
    }

    public void onBlockBroken(GameContext context, ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onBlockBroken(context, player, world, pos, state);
        }
    }

    public void onDamageDealt(GameContext context, ServerPlayer attacker, LivingEntity victim, float damageDealt) {
        if (shouldForwardRuleEvent(context, attacker)) {
            activeRule.onDamageDealt(context, attacker, victim, damageDealt);
        }
    }

    public void onItemDropped(GameContext context, ServerPlayer player, ItemEntity item) {
        if (shouldForwardRuleEvent(context, player)) {
            activeRule.onItemDropped(context, player, item);
        }
    }

    /** Applies the active rule's damage rescaling when the victim or the attacker takes part in the round. */
    public float modifyDamage(GameContext context, LivingEntity victim, DamageSource source, float amount) {
        if (activeRule == null) {
            return amount;
        }
        boolean involved = victim instanceof ServerPlayer victimPlayer && isParticipant(context, victimPlayer);
        if (!involved && source.getEntity() instanceof ServerPlayer attacker && isParticipant(context, attacker)) {
            involved = true;
        }
        return involved ? activeRule.modifyDamage(context, victim, source, amount) : amount;
    }

    public void clear(GameContext context) {
        if (activeRule != null) {
            activeRule.onStop(context);
            CardItems.endSession(activeRule.getName());
        }

        activeRule = null;
        forgetStalematePair();
        pendingRule = null;
        activeRuleRemainingTicks = 0;
        pendingRuleDrawTicks = 0;
        ticksUntilNextWildcard = -1;
        bossBarManager.clearWildcardBar();
        HunterWildcardPackets.clearWildcardIntro(context);
    }

    public void onConfigChanged(ModConfig config) {
        if (ticksUntilNextWildcard > config.getMaxWildcardIntervalTicks()) {
            ticksUntilNextWildcard = config.getMaxWildcardIntervalTicks();
        }
    }

    public boolean rollNow(GameContext context) {
        if (activeRule != null) {
            stopActiveRule(context);
        }
        if (pendingRule != null) {
            cancelPendingRule(context, false);
        }

        return startRandomRule(context);
    }

    /**
     * For the client tests: the card being revealed activates on the next tick instead of after the reveal delay,
     * through the same path as when the delay runs out.
     */
    public void skipDrawDelay() {
        if (pendingRule != null) {
            pendingRuleDrawTicks = Math.min(pendingRuleDrawTicks, 1);
        }
    }

    public boolean startRuleByName(GameContext context, String ruleName) {
        if (activeRule != null) {
            stopActiveRule(context);
        }
        if (pendingRule != null) {
            cancelPendingRule(context, false);
        }

        for (WildcardRule rule : registeredRules) {
            if (rule.getName().equals(ruleName) && allowed(context.getConfig(), rule.getName())) {
                return startRule(context, rule);
            }
        }

        messageManager.toParticipants(context, HunterWildcardText.translatable("msg.wildcard.unavailable_or_disabled", ruleName));
        return false;
    }

    /**
     * The situation cards a draw could pick right now: enabled, not banned this round, able to start; a big event only
     * while none ran this round and nobody is in the End. For a shop offer that plays a card of the player's choice.
     */
    public List<String> drawableCards(GameContext context) {
        List<String> ids = new ArrayList<>();
        for (WildcardRule rule : getEnabledRules(context.getConfig())) {
            if (drawable(context, rule)) {
                ids.add(rule.getName());
            }
        }
        return ids;
    }

    /**
     * Plays one card of {@link #drawableCards} through the usual reveal, counted as drawn. False while a card is being
     * revealed or runs, and for a card the draw could not pick now.
     */
    public boolean playNow(GameContext context, String cardId) {
        if (hasRuleInProgress() || !drawableCards(context).contains(cardId)) {
            return false;
        }
        WildcardRule rule = registeredRule(cardId);
        return rule != null && startRule(context, rule);
    }

    public boolean stopActiveRule(GameContext context) {
        if (pendingRule != null) {
            cancelPendingRule(context, true);
            return true;
        }

        if (activeRule == null) {
            return false;
        }

        stopActiveRuleInternal(context, true);
        return true;
    }

    public WildcardRule getActiveRule() {
        return activeRule;
    }

    public boolean hasRuleInProgress() {
        return activeRule != null || pendingRule != null;
    }

    public String getActiveRuleName() {
        if (activeRule != null) {
            return activeRule.getName();
        }
        return pendingRule == null ? null : pendingRule.getName();
    }

    public int getActiveRemainingTicks() {
        return activeRule == null ? -1 : Math.max(0, activeRuleRemainingTicks);
    }

    public int getTicksUntilNextWildcard() {
        return activeRule == null && pendingRule == null ? ticksUntilNextWildcard : -1;
    }

    /** The cards of both decks with their switch; the duel, which no deck holds, is left out. */
    public List<WildcardStatus> getRuleStatuses(ModConfig config) {
        List<WildcardStatus> statuses = new ArrayList<>();
        for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
            statuses.add(new WildcardStatus(card.id(), config.isWildcardEnabled(card.id())));
        }
        return statuses;
    }

    /** Outcome of a reroll; {@code from} and {@code to} are card ids (empty when unknown). */
    public record Reroll(RerollOutcome outcome, String from, String to) {
    }

    public enum RerollOutcome { DONE, NOT_REVEALING, ALREADY_REROLLED, NO_OTHER_CARD }

    /**
     * Wildcard Foresight: the id of the card that will be drawn next (picked now if it was not yet), or null when no
     * card can be drawn. The card is kept until it is drawn; if it can no longer be drawn by then, a random one comes.
     */
    public String foresee(GameContext context) {
        if (foreseenRule == null || !canDraw(context, foreseenRule)) {
            DrawWeighting.Situation situation = currentSituation(context);
            List<WildcardRule> candidates = drawCandidates(context);
            foreseenRule = candidates.isEmpty() ? null : pickWeighted(candidates, context.getRandom(), situation, context.getConfig());
        }
        return foreseenRule == null ? null : foreseenRule.getName();
    }

    /**
     * Reroll: only while a card is being revealed. The card is replaced by another one (never the same, never the
     * foreseen next card) and the reveal starts over for the new card.
     */
    public Reroll reroll(GameContext context) {
        if (pendingRule == null) {
            return new Reroll(RerollOutcome.NOT_REVEALING, "", "");
        }
        WildcardRule old = pendingRule;
        if (rerolledCards.contains(old.getName())) {
            return new Reroll(RerollOutcome.ALREADY_REROLLED, old.getName(), "");
        }
        List<WildcardRule> others = getEnabledRules(context.getConfig());
        others.removeIf(rule -> rule.getClass() == old.getClass() || rule == foreseenRule || !drawable(context, rule));
        if (others.isEmpty()) {
            return new Reroll(RerollOutcome.NO_OTHER_CARD, old.getName(), "");
        }
        rerolledCards.add(old.getName());
        // The replaced card was never played, so it does not count as drawn (a stalemate duel never counted).
        if (pendingCounted) {
            drawCounts.computeIfPresent(old.getClass(), (k, n) -> n > 1 ? n - 1 : null);
            drawnThisCycle.remove(old.getClass());
            tally.count(leanOf(old), -1);
        }
        forgetStalematePair();
        DrawWeighting.Situation situation = currentSituation(context);
        List<WildcardRule> fresh = new ArrayList<>(others);
        fresh.removeIf(rule -> drawnThisCycle.contains(rule.getClass()));
        List<WildcardRule> candidates = fresh.isEmpty() ? others : fresh;
        WildcardRule next = pickWeighted(candidates, context.getRandom(), situation, context.getConfig());
        startRule(context, next);
        return new Reroll(RerollOutcome.DONE, old.getName(), next.getName());
    }

    /** Hasten: the next card comes on the next tick; false while a card is being revealed or is active. */
    public boolean hasten() {
        if (activeRule != null || pendingRule != null) {
            return false;
        }
        ticksUntilNextWildcard = 1;
        return true;
    }

    /** The card Wildcard Foresight picked for the next draw; null when none was picked. */
    public String getForeseenRuleName() {
        return foreseenRule == null ? null : foreseenRule.getName();
    }

    public boolean wasRerolled(String cardId) {
        return rerolledCards.contains(cardId);
    }

    private boolean canDraw(GameContext context, WildcardRule rule) {
        return allowed(context.getConfig(), rule.getName()) && drawable(context, rule);
    }

    /**
     * The cards the next draw picks from: enabled, drawable cards not drawn yet in this cycle. When every drawable card
     * has come in this cycle, a new cycle starts. The card drawn last is left out whenever there is another choice.
     */
    private List<WildcardRule> drawCandidates(GameContext context) {
        List<WildcardRule> drawable = getEnabledRules(context.getConfig());
        drawable.removeIf(rule -> !drawable(context, rule));
        if (lastDrawnRuleClass != null && drawable.size() > 1) {
            drawable.removeIf(rule -> rule.getClass() == lastDrawnRuleClass);
        }
        List<WildcardRule> fresh = new ArrayList<>(drawable);
        fresh.removeIf(rule -> drawnThisCycle.contains(rule.getClass()));
        if (fresh.isEmpty()) {
            drawnThisCycle.clear();
            fresh = drawable;
        }
        return fresh;
    }

    private static WildcardCatalog.Lean leanOf(WildcardRule rule) {
        WildcardCatalog.Card card = WildcardCatalog.get(rule.getName());
        return card == null ? WildcardCatalog.Lean.NEUTRAL : card.lean();
    }

    /** Leaning cards drawn this round (for tests and the round summary). */
    public DrawWeighting.Tally tally() {
        return tally;
    }

    private boolean startRandomRule(GameContext context) {
        WildcardRule foreseen = foreseenRule;
        foreseenRule = null;
        if (foreseen != null && canDraw(context, foreseen)) {
            return startRule(context, foreseen);
        }
        DrawWeighting.Situation situation = currentSituation(context);
        List<WildcardRule> candidates = drawCandidates(context);

        if (candidates.isEmpty()) {
            ticksUntilNextWildcard = rollInterval(context);
            messageManager.toParticipants(context, HunterWildcardText.translatable("msg.wildcard.none_available"));
            return false;
        }

        lastSituation = situation;
        return startRule(context, pickWeighted(candidates, context.getRandom(), situation, context.getConfig()));
    }

    private DrawWeighting.Situation currentSituation(GameContext context) {
        return context.getConfig().adaptiveWildcardDraw ? situationSource.apply(context) : DrawWeighting.Situation.EVEN;
    }

    /** Big events weigh this much of an ordinary card. */
    private static final double EVENT_WEIGHT = 0.35;

    /**
     * Only cards of the situation deck are drawn on the clock; the encounter deck is drawn by fights
     * ({@link EncounterManager}), and the card a fight plays right now is not drawn here as well. Big events come at
     * most once per round and never while a participant is in the End, so the dragon fight is not turned upside down.
     */
    private boolean drawable(GameContext context, WildcardRule rule) {
        WildcardCatalog.Card card = WildcardCatalog.get(rule.getName());
        if (card == null || card.deck() != WildcardCatalog.Deck.SITUATION || !rule.canStart(context)) {
            return false;
        }
        if (!card.event()) {
            return true;
        }
        if (drawCounts.getOrDefault(rule.getClass(), 0) > 0) {
            return false;
        }
        for (ServerPlayer player : context.getActiveParticipants()) {
            if (player.level().dimension() == net.minecraft.world.level.Level.END) {
                return false;
            }
        }
        return true;
    }

    /**
     * Rules drawn earlier this round weigh less (1 / (1 + times drawn)), which matters when the draw falls back to cards
     * that already came; big events weigh {@link #EVENT_WEIGHT} of that; with the weighted draw on, the lean factor of
     * {@link DrawWeighting} (situation and the round's tally) applies on top.
     */
    private WildcardRule pickWeighted(List<WildcardRule> candidates, Random random, DrawWeighting.Situation situation, ModConfig config) {
        double total = 0.0;
        double[] weights = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            weights[i] = drawWeight(candidates.get(i), situation, config);
            total += weights[i];
        }
        double roll = random.nextDouble() * total;
        for (int i = 0; i < candidates.size(); i++) {
            roll -= weights[i];
            if (roll <= 0.0) {
                return candidates.get(i);
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** Weight of one candidate in the next draw; public for tests. */
    public double drawWeight(WildcardRule rule, DrawWeighting.Situation situation, ModConfig config) {
        WildcardCatalog.Card card = WildcardCatalog.get(rule.getName());
        double weight = (card != null && card.event() ? EVENT_WEIGHT : 1.0) / (1 + drawCounts.getOrDefault(rule.getClass(), 0));
        if (card == null || !config.adaptiveWildcardDraw) {
            return weight;
        }
        return weight * DrawWeighting.leanFactor(card.lean(), situation, tally.tilted(), config);
    }

    /** The registered rule with this id, or null; for tests. */
    public WildcardRule registeredRule(String id) {
        for (WildcardRule rule : registeredRules) {
            if (rule.getName().equals(id)) {
                return rule;
            }
        }
        return null;
    }

    private int rollInterval(GameContext context) {
        return Math.max(20, context.getConfig().rollWildcardIntervalTicks(context.getRandom()) / paceDivisor);
    }

    /** The late game began: wildcards come twice as often from now on, the wait for the next one included. */
    public void doublePace() {
        if (paceDivisor == 1) {
            paceDivisor = 2;
            if (ticksUntilNextWildcard > 0) {
                ticksUntilNextWildcard = Math.max(20, ticksUntilNextWildcard / 2);
            }
        }
    }

    /**
     * Reveals the Duel card for a stalemate between {@code hunter} and {@code runner}, whether or not the card is in the
     * deck, without counting it as a draw; false while another card is being drawn or runs.
     */
    public boolean startStalemateDuel(GameContext context, ServerPlayer hunter, ServerPlayer runner) {
        if (hasRuleInProgress() || !(registeredRule(WildcardIds.DUEL) instanceof DuelRule duel)) {
            return false;
        }
        duel.presetPair(hunter.getUUID(), runner.getUUID());
        pendingCounted = false;
        return reveal(context, duel);
    }

    /** A stalemate duel that is not going to start forgets its pair, so a later Duel! card picks at random again. */
    private void forgetStalematePair() {
        if (pendingRule instanceof DuelRule duel) {
            duel.presetPair(null, null);
        }
    }

    private boolean startRule(GameContext context, WildcardRule rule) {
        lastDrawnRuleClass = rule.getClass();
        drawCounts.merge(lastDrawnRuleClass, 1, Integer::sum);
        drawnThisCycle.add(lastDrawnRuleClass);
        tally.count(leanOf(rule), 1);
        pendingCounted = true;
        return reveal(context, rule);
    }

    /** The card's reveal starts; it runs once the reveal delay is over. */
    private boolean reveal(GameContext context, WildcardRule rule) {
        pendingRule = rule;
        pendingRuleDrawTicks = WILDCARD_DRAW_DELAY_TICKS;
        ticksUntilNextWildcard = -1;

        HunterWildcardPackets.sendWildcardDraw(context, pendingRule.getName());
        return true;
    }

    private void activatePendingRule(GameContext context) {
        if (pendingRule == null) {
            return;
        }

        activeRule = pendingRule;
        pendingRule = null;
        pendingRuleDrawTicks = 0;
        activeRuleDurationTicks = Math.max(20, activeRule.getDurationTicks(context.getConfig(), context.getRandom()));
        activeRuleRemainingTicks = activeRuleDurationTicks;

        CardItems.beginSession(activeRule.getName());
        activeRule.onStart(context);
        bossBarManager.updateWildcardBar(context, activeRule.getName(), activeRuleRemainingTicks, activeRuleDurationTicks);
        HunterWildcardPackets.sendWildcardIntro(context, activeRule.getName(), activeRule.getDescriptionKey());
        messageManager.toParticipants(context, HunterWildcardText.translatable("msg.wildcard.triggered", activeRule.getDisplayName()));
        startListener.accept(activeRule.getName());
        HunterWildcardPackets.syncAll(context.getServer());
    }

    private void cancelPendingRule(GameContext context, boolean resetInterval) {
        if (pendingRule != null) {
            messageManager.toParticipants(context, HunterWildcardText.translatable("msg.wildcard.draw_cancelled", pendingRule.getDisplayName()));
        }

        forgetStalematePair();
        pendingRule = null;
        pendingRuleDrawTicks = 0;
        ticksUntilNextWildcard = resetInterval ? rollInterval(context) : -1;
        bossBarManager.clearWildcardBar();
    }

    private void stopActiveRuleInternal(GameContext context, boolean resetInterval) {
        if (activeRule != null) {
            messageManager.toParticipants(context, HunterWildcardText.translatable("msg.wildcard.ended", activeRule.getDisplayName()));
            activeRule.onStop(context);
            CardItems.endSession(activeRule.getName());
        }

        activeRule = null;
        activeRuleRemainingTicks = 0;
        ticksUntilNextWildcard = resetInterval ? rollInterval(context) : -1;
        bossBarManager.clearWildcardBar();
        HunterWildcardPackets.clearWildcardIntro(context);
        HunterWildcardPackets.syncAll(context.getServer());
    }

    private List<WildcardRule> getEnabledRules(ModConfig config) {
        List<WildcardRule> enabledRules = new ArrayList<>();
        for (WildcardRule rule : registeredRules) {
            if (allowed(config, rule.getName())) {
                enabledRules.add(rule);
            }
        }
        return enabledRules;
    }

    private boolean shouldForwardRuleEvent(GameContext context, ServerPlayer player) {
        return activeRule != null && isParticipant(context, player);
    }

    private boolean isParticipant(GameContext context, ServerPlayer player) {
        UUID playerId = player.getUUID();
        for (ServerPlayer participant : context.getParticipants()) {
            if (participant.getUUID().equals(playerId)) {
                return true;
            }
        }
        return false;
    }

    public record WildcardStatus(String name, boolean enabled) {
    }
}
