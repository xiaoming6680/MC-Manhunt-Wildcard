package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.BackroomsClient;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;

/**
 * The in-game HUD of the 2.0 prototype ({@code ui-prototype/index.html}, section 5), drawn as one HUD element so the
 * parts can hand layout to each other within a frame. Drawing order follows the prototype: compass rail and chips
 * ({@link TopRail}), current wildcard card ({@link WildcardDrawOverlay}) with the weapon heat and card meters under it
 * ({@link EffectPanels}), status card ({@link GameStatusHud}), wildcard countdown and reveal, supply-drop alert,
 * round-start band ({@link Banners}), death band ({@link DeathWaitOverlay}), the shop's channel, raid warning and
 * quick-buy plate ({@link ShopHud}), kill feed and points toasts ({@link CombatFeed}) and result banner. The shop's
 * quick-buy plate and the white-out of a Flashbang are a second element drawn over the chat: the plate asks for a key
 * within seconds while the chat often fills the same place above the hotbar, and a flash blinds the chat as well.
 *
 * <p>Everything is drawn at the HUD scale preference. Motion uses the toolkit's three shapes only (one-frame snap,
 * stepped jumps, fast-then-slow) with local one-frame inverts, and reduced motion shows every end state. The vanilla
 * boss bars are moved below the rail and chips so they never sit under them. Changes of the synced round state start
 * the round-start band, the slam and the result banner here; packets reach the parts through their own entry
 * points.</p>
 */
public final class GameHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "game_hud");
    private static final Identifier OVER_CHAT_ID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "game_hud_over_chat");
    static final Deadline PHASE = new Deadline();
    static final Deadline NEXT_CARD = new Deadline();
    static final Deadline CARD_END = new Deadline();
    static final Deadline SURVIVE_END = new Deadline();
    private static GameState lastState;
    /** GUI pixels the vanilla boss bars move down, from the previous frame's rail and chips. */
    private static int bossBarShift;
    private static Map<String, int[]> lastBoxes = Map.of();
    private static TrackMark lastTrack;
    private static List<TeamMark> lastTeamMarks = List.of();
    private static Set<String> lastChips = Set.of();

    /**
     * The tracking target as the compass rail showed it in a frame: {@code mode} is "target" (the runner) or "exit" (where
     * the runner left this dimension), {@code x} the centre of its icon in HUD pixels, {@code edge} whether it sits at
     * the rail's end because it is off the rail, and {@code name} the runner it stands for, whose face it shows; no text
     * is drawn beside it.
     */
    public record TrackMark(String mode, int x, boolean edge, String name) {
    }

    /**
     * One mark of the own side on the compass rail in a frame: {@code kind} is "mate" (a teammate, whose face it shows),
     * "nether" or "end" (a portal); {@code x} the centre of its icon in HUD pixels, {@code edge} whether it sits at the
     * rail's end, {@code name} the teammate's name (empty for a portal) and {@code label} the distance drawn beside it.
     */
    public record TeamMark(String kind, int x, boolean edge, String name, String label) {
    }

    private GameHud() {
    }

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, vanilla -> (g, delta) -> {
            if (bossBarShift <= 0) {
                vanilla.extractRenderState(g, delta);
                return;
            }
            g.pose().pushMatrix();
            g.pose().translate(0.0F, bossBarShift);
            vanilla.extractRenderState(g, delta);
            g.pose().popMatrix();
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, ID, GameHud::render);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, OVER_CHAT_ID, GameHud::renderOverChat);
    }

    /** Clears every part (leaving a server). */
    public static void reset() {
        lastState = null;
        bossBarShift = 0;
        PHASE.clear();
        NEXT_CARD.clear();
        CARD_END.clear();
        SURVIVE_END.clear();
        TopRail.reset();
        WildcardDrawOverlay.reset();
        GameStatusHud.reset();
        Banners.reset();
        DuelHud.reset();
        KillFlash.reset();
        MomentBanner.reset();
        DeathWaitOverlay.reset();
        EffectPanels.reset();
        EncounterHud.reset();
        CombatFeed.clear();
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        bossBarShift = 0;
        if (mc.player == null) {
            return;
        }
        float scale = HudLayout.scale();
        HudFrame f = HudFrame.capture(g, mc, scale);
        // Round changes are followed even while the HUD is hidden, so nothing starts late when it returns.
        poll(f);
        if (hidden(mc)) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        CardEdges.render(f);
        TopRail.render(f);
        // The encounter strip first: a duel's bar and the out plate keep below it.
        EncounterHud.renderStrip(f);
        DuelHud.reserve(f);
        DeathWaitOverlay.reserve(f);
        WildcardDrawOverlay.renderCard(f);
        // The card meters hang under the card; the status card goes below both.
        EffectPanels.render(f);
        GameStatusHud.render(f);
        WildcardDrawOverlay.renderCountdown(f);
        WildcardDrawOverlay.renderReveal(f);
        TopRail.renderDropAlert(f);
        // A death in the first seconds of a round: the death band takes the place of the round-start band.
        if (!DeathWaitOverlay.showing(f)) {
            Banners.renderVersus(f);
        }
        DuelHud.render(f);
        EncounterHud.renderReveal(f);
        MomentBanner.render(f);
        DeathWaitOverlay.render(f);
        ShopHud.renderCenter(f);
        CombatFeed.render(f);
        Banners.renderResult(f);
        g.pose().popMatrix();
        bossBarShift = f.topBottom > 0 ? Math.round(f.topBottom * scale) : 0;
        lastBoxes = Map.copyOf(f.boxes);
        lastTrack = f.track;
        lastTeamMarks = List.copyOf(f.teamMarks);
        lastChips = Set.copyOf(f.chips);
    }

    /**
     * The shop's quick-buy plate and the Flashbang white-out, over the chat. The plate is left out while the chat is
     * open, where the shop key types into the chat instead. Its box joins the boxes of the frame's main element.
     */
    private static void renderOverChat(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || hidden(client)) {
            return;
        }
        float scale = HudLayout.scale();
        HudFrame f = HudFrame.capture(g, client, scale);
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        if (!(client.screen instanceof ChatScreen)) {
            ShopHud.renderQuick(f);
        }
        ShopHud.renderFlash(f);
        g.pose().popMatrix();
        if (!f.boxes.isEmpty()) {
            Map<String, int[]> boxes = new LinkedHashMap<>(lastBoxes);
            boxes.putAll(f.boxes);
            lastBoxes = Map.copyOf(boxes);
        }
    }

    private static boolean hidden(Minecraft client) {
        return client.options.hideGui || client.screen instanceof ConsoleScreen || BackroomsClient.isCoverVisible();
    }

    // ---------------------------------------------------------------- debug page previews

    /** Debug page: the round-start band with the current team sizes, on this client only. */
    public static void previewVersus() {
        Banners.intro(ClientGameStatus.latest(), Ui.now());
    }

    /** Debug page: the slam that starts a round, on this client only. */
    public static void previewSlam() {
        Banners.slam(Ui.now());
    }

    /** Debug page: the result banner of a win for {@code runnersWin}'s side with the reason {@code reasonSpec}. */
    public static void previewVictory(boolean runnersWin, String reasonSpec) {
        Banners.victory(runnersWin, reasonSpec);
    }

    /** Ends a previewed result banner; a real one stays while the round is ending. */
    public static void endPreviewVictory() {
        if (lastState != GameState.ENDING) {
            Banners.clearResult();
        }
    }

    /** The main panels of the last drawn frame as {x, y, w, h} in HUD pixels, for the layout checks of the tests. */
    public static Map<String, int[]> layoutBoxes() {
        return lastBoxes;
    }

    /** The tracking target on the compass rail in the last drawn frame; null when the rail showed none. For the tests. */
    public static TrackMark trackMark() {
        return lastTrack;
    }

    /** The own side's marks on the compass rail in the last drawn frame, for the tests. */
    public static List<TeamMark> teamMarks() {
        return lastTeamMarks;
    }

    /** Keys of the chips under the compass rail in the last drawn frame, for the tests. */
    public static Set<String> chips() {
        return lastChips;
    }

    /** Clocks from the latest sync, round state changes, and the events the parts watch for. */
    private static void poll(HudFrame f) {
        SyncConfigPayload sync = f.sync;
        if (sync != null) {
            long at = ClientGameStatus.receivedAt;
            PHASE.report(sync.phaseRemainingSeconds(), at);
            NEXT_CARD.report(sync.nextWildcardSeconds(), at);
            CARD_END.report(sync.activeWildcardRemainingSeconds(), at);
            // Elapsed seconds are rounded up, so one second more keeps every report at or after the true moment.
            int survive = sync.config().surviveTimeSeconds() - sync.roundSeconds() + 1;
            SURVIVE_END.report(f.running() ? Math.max(0, survive) : -1, at);
        }
        if (f.state != lastState) {
            onStateChange(lastState, f);
            lastState = f.state;
        }
        Banners.tick(f);
        DeathWaitOverlay.tick(f);
        TopRail.pollDrops(f);
        CombatFeed.pollPoints(f);
        WildcardDrawOverlay.tick(f);
        MomentBanner.tick(f);
    }

    private static void onStateChange(GameState from, HudFrame f) {
        GameState to = f.state;
        if (to != GameState.ENDING) {
            Banners.clearResult();
        }
        if (to != GameState.PREPARING) {
            Banners.clearVersus();
        }
        if (to == GameState.PREPARING) {
            Banners.intro(f.sync, f.now);
        } else if (to == GameState.RUNNING && from == GameState.PREPARING) {
            Banners.slam(f.now);
        }
        if (to != GameState.RUNNING) {
            TopRail.roundLeft();
            MomentBanner.clear();
            // A card's reveal, a fight's reveal and its closing plate go with the round; the card folds away.
            WildcardDrawOverlay.roundLeft(f.now);
            EncounterClient.reset();
            EncounterHud.reset();
        }
    }
}
