package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.BackroomsClient;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.EffectPanels;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.KillFlash;
import com.xiaoming.hunterwildcard.client.hud.MomentBanner;
import com.xiaoming.hunterwildcard.client.hud.SwapCross;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.render.BoundaryFenceClient;
import com.xiaoming.hunterwildcard.client.render.WorldFxClient;
import com.xiaoming.hunterwildcard.fx.WorldFx;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import com.xiaoming.hunterwildcard.network.FxBurstPayload;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.BackroomsPhase;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;

/**
 * The previews of the debug page ({@link DebugPage}). Each one plays an effect on this client only, through the entry
 * point its packet uses, and takes it down again after a few seconds: nothing is sent to the server and other players
 * see nothing. Later steps run on the client tick, timed in {@link Ui#now()} milliseconds like the effects themselves.
 * Where a real effect of the same kind may be showing (a wildcard card, a death, the preparation fences), the preview is
 * not offered, and the step that takes a preview down leaves real ones alone.
 */
public final class DebugPreviews {
    /** The page's categories in order; "wild" (wildcard tests) and "sound" are laid out by the page itself. */
    static final List<String> CATEGORIES = List.of("wild", "screen", "hud", "world", "sound");

    /** The mod's sounds ({@code sounds.json}), grouped as the page lists them. */
    static final List<String> UI_SOUNDS = List.of("ui.hover", "ui.click", "ui.tab", "ui.confirm", "ui.deny", "ui.alert",
            "ui.blip", "ui.tick", "ui.tick_last", "ui.riser", "ui.reveal", "ui.impact", "ui.swap", "ui.vs", "ui.fight",
            "ui.unlock", "ui.points", "ui.vote", "ui.end");
    static final List<String> WORLD_SOUNDS = List.of("fx.blink_out", "fx.blink_in", "fx.bomb_beep");
    static final List<String> AMBIENT_SOUNDS = List.of("backrooms_ambience");

    /** Blocks between the two ends of a previewed teleport, straight ahead of the player. */
    private static final double BLINK_DISTANCE = 6.0;
    private static final int FENCE_RADIUS = 10;
    private static final int BOMB_COLOR = 0xE0242A;
    private static final long FENCE_MS = 10_000L;
    private static final long CARD_MS = 10_000L;
    private static final long RESULT_MS = 5_000L;
    private static final long SLAM_AFTER_MS = 4_000L;
    private static final int DEATH_SECONDS = 5;
    private static final int BOMB_TICKS = 100;
    private static final int MARK_TICKS = 160;
    /** The camera sinks for half a second, then the cover holds for four (the waiting text shows after three). */
    private static final long SINK_MS = 500L;
    private static final int COVER_TICKS = 80;
    private static final float SOUND_VOLUME = 0.7F;
    /** The ambience is mixed quiet in game (0.1); the preview plays it a little louder but well below the cues. */
    private static final float AMBIENT_VOLUME = 0.25F;

    private static final BooleanSupplier ALWAYS = () -> true;

    /**
     * A preview: {@code id} names its label and description keys, {@code group} its heading within the category (none
     * when empty); {@code ready} is false while it is not offered.
     */
    record Preview(String category, String group, String id, BooleanSupplier ready, Runnable run) {
    }

    static final List<Preview> PREVIEWS = List.of(
            new Preview("screen", "", "swap", ALWAYS, SwapCross::start),
            new Preview("screen", "", "kill", ALWAYS, KillFlash::start),
            new Preview("screen", "", "backrooms", () -> !BackroomsClient.isCovered(), DebugPreviews::backrooms),
            new Preview("hud", "wildcard", "reveal", ALWAYS, DebugPreviews::reveal),
            new Preview("hud", "wildcard", "card", () -> !wildcardRunning(), DebugPreviews::card),
            new Preview("hud", "round", "versus", ALWAYS, DebugPreviews::versus),
            new Preview("hud", "round", "runners_win", ALWAYS, () -> victory(true)),
            new Preview("hud", "round", "hunters_win", ALWAYS, () -> victory(false)),
            new Preview("hud", "round", "moments", ALWAYS, DebugPreviews::moments),
            new Preview("hud", "combat", "kill_feed", ALWAYS, DebugPreviews::killFeed),
            new Preview("hud", "combat", "notice", ALWAYS, DebugPreviews::notice),
            new Preview("hud", "combat", "death", () -> !DeathWaitOverlay.isVisible(), DebugPreviews::death),
            new Preview("world", "teleport", "blink_drop", ALWAYS, () -> blink(FxBurstPayload.DROP)),
            new Preview("world", "teleport", "blink_step", ALWAYS, () -> blink(FxBurstPayload.STEP)),
            new Preview("world", "teleport", "blink_shift", ALWAYS, () -> blink(FxBurstPayload.SHIFT)),
            new Preview("world", "marks", "bomb", ALWAYS, DebugPreviews::bomb),
            new Preview("world", "marks", "rage", ALWAYS, DebugPreviews::rage),
            new Preview("world", "marks", "tag", ALWAYS, DebugPreviews::tag),
            new Preview("world", "area", "fence", () -> ConsoleScreen.phase() != GameState.PREPARING, DebugPreviews::fence));

    private record Step(String key, long at, Runnable run) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
    /** The camera mode before a preview switched to third person; null while no preview holds the camera. */
    private static CameraType cameraBefore;

    private DebugPreviews() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(DebugPreviews::clear));
    }

    static List<Preview> of(String category) {
        return PREVIEWS.stream().filter(p -> p.category().equals(category)).toList();
    }

    /** Plays {@code preview} if it is offered now; false otherwise. */
    public static boolean play(String id) {
        for (Preview preview : PREVIEWS) {
            if (preview.id().equals(id)) {
                if (Minecraft.getInstance().player == null || !preview.ready().getAsBoolean()) {
                    return false;
                }
                preview.run().run();
                return true;
            }
        }
        return false;
    }

    /** Every sound the page lists, in page order (for the tests, which compare it with {@code sounds.json}). */
    public static List<String> sounds() {
        List<String> all = new ArrayList<>(UI_SOUNDS);
        all.addAll(WORLD_SOUNDS);
        all.addAll(AMBIENT_SOUNDS);
        return all;
    }

    /** Steps still waiting to run (for the tests). */
    public static int pending() {
        return STEPS.size();
    }

    /** Plays one of the mod's sounds ({@code sounds.json} key) on this client. */
    static void playSound(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        SoundEvent event = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, id));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(event, 1.0F, AMBIENT_SOUNDS.contains(id) ? AMBIENT_VOLUME : SOUND_VOLUME));
    }

    /** Stops every sound this client is playing, music included; the game starts its loops again by itself. */
    static void stopSounds() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() != null) {
            mc.getSoundManager().stop();
        }
    }

    // ---------------------------------------------------------------- scheduling

    private static void later(String key, long delayMs, Runnable run) {
        STEPS.add(new Step(key, Ui.now() + delayMs, run));
    }

    /** Drops the waiting steps of an earlier preview of the same kind: the new one schedules its own. */
    private static void cancel(String key) {
        STEPS.removeIf(step -> step.key().equals(key));
    }

    private static void tick() {
        if (STEPS.isEmpty()) {
            return;
        }
        long now = Ui.now();
        List<Step> due = STEPS.stream().filter(step -> step.at() <= now).toList();
        STEPS.removeAll(due);
        due.forEach(step -> step.run().run());
    }

    private static void clear() {
        STEPS.clear();
        restoreCamera();
    }

    // ---------------------------------------------------------------- screen effects

    /** Sinking through the floor, the black cover with its waiting text, then the drop from the ceiling. */
    private static void backrooms() {
        cancel("backrooms");
        BackroomsClient.onPhase(BackroomsPhase.FALL, 0);
        later("backrooms", SINK_MS, () -> BackroomsClient.onPhase(BackroomsPhase.ENTER, COVER_TICKS));
        later("backrooms", SINK_MS + COVER_TICKS * 50L, () -> {
            BackroomsClient.onPhase(BackroomsPhase.CLEAR, 0);
            BackroomsClient.previewArrival();
        });
    }

    // ---------------------------------------------------------------- HUD

    private static void reveal() {
        List<WildcardCatalog.Card> cards = WildcardCatalog.CARDS;
        WildcardDrawOverlay.start(cards.get(ThreadLocalRandom.current().nextInt(cards.size())).id());
    }

    /** The current-card panel with a meter of each kind under it: weapon heat, a band, cells, a timer, a countdown. */
    private static void card() {
        cancel("card");
        WildcardDrawOverlay.setIntro(true, WildcardIds.WORLD_TILT, HunterWildcardText.key("wildcard.world_tilt.description"));
        EffectPanels.setWeaponOverheat(2, 4, true);
        CardMeters.set(WildcardIds.BLOOD_RAGE, 1, 1, 0, 1, true);
        CardMeters.set(WildcardIds.STAY_AWAY, StayAwayRule.STRIKES - 2, StayAwayRule.STRIKES, 0, 1, true);
        CardMeters.set(WildcardIds.SHADOW_STEP, 2, 3, 240, 400, true);
        CardMeters.set(WildcardIds.WORLD_TILT, HunterWildcardPackets.COUNTDOWN_NEXT, 1, 200, 600, true);
        later("card", CARD_MS, () -> {
            for (String card : List.of(WildcardIds.BLOOD_RAGE, WildcardIds.STAY_AWAY, WildcardIds.SHADOW_STEP, WildcardIds.WORLD_TILT)) {
                if (!ClientGameStatus.isWildcardActive(card)) {
                    CardMeters.set(card, 0, 1, 0, 1, false);
                }
            }
            if (!ClientGameStatus.isWildcardActive(WildcardIds.WEAPON_OVERHEAT)) {
                EffectPanels.setWeaponOverheat(0, 4, false);
            }
            if (!wildcardRunning()) {
                WildcardDrawOverlay.setIntro(false, "", "");
            }
        });
    }

    /** The versus band, then the slam that starts the round. */
    private static void versus() {
        cancel("versus");
        GameHud.previewVersus();
        later("versus", SLAM_AFTER_MS, GameHud::previewSlam);
    }

    private static void victory(boolean runners) {
        cancel("victory");
        GameHud.previewVictory(runners, HunterWildcardText.spec(runners ? "hud.feedback.reason.dragon" : "hud.feedback.reason.all_runners_out"));
        later("victory", RESULT_MS, GameHud::endPreviewVictory);
    }

    /** Every turning point of the round in turn, with this player's name where a line names someone. */
    private static void moments() {
        String me = playerName();
        for (String kind : RoundMoments.KINDS) {
            String line = switch (kind) {
                case RoundMoments.STALEMATE -> HunterWildcardText.spec("hud.moment.stalemate.line", me, 30);
                case RoundMoments.RUNNER_OUT -> HunterWildcardText.spec("hud.moment.runner_out.line", me, 2);
                case RoundMoments.LAST_RUNNER -> HunterWildcardText.spec("hud.moment.last_runner.line", me, HunterWildcardText.key("role.runner"));
                case RoundMoments.END_PORTAL -> HunterWildcardText.spec("hud.moment.end_portal.own");
                case RoundMoments.LATE_GAME -> HunterWildcardText.spec("hud.moment.late_game.line");
                default -> HunterWildcardText.spec("hud.moment." + kind + ".line", me);
            };
            MomentBanner.push(kind, line);
        }
    }

    private static void killFeed() {
        CombatFeed.kill(playerName(), HunterWildcardText.key("role.runner"), 1, 3, false);
    }

    private static void notice() {
        CombatFeed.notice(HunterWildcardText.key("hud.feedback.respawn.title"),
                HunterWildcardText.spec("hud.feedback.respawn.player", playerName()),
                HunterWildcardText.spec("hud.feedback.lives_left", 2), "runner");
    }

    private static void death() {
        cancel("death");
        DeathWaitOverlay.update(true, DEATH_SECONDS, "", HunterWildcardText.spec("hud.feedback.lives_left", 2));
        later("death", DEATH_SECONDS * 1000L, () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            // A real death in the meantime keeps its band: the player then waits as a spectator.
            if (player != null && !player.isSpectator()) {
                DeathWaitOverlay.update(false, 0, "", "");
            }
        });
    }

    // ---------------------------------------------------------------- world effects

    /** Both ends of a teleport: away from the player's feet and in again a few blocks ahead. */
    private static void blink(int style) {
        LocalPlayer player = Minecraft.getInstance().player;
        Vec3 from = player.position();
        Vec3 look = player.getLookAngle();
        Vec3 ahead = new Vec3(look.x, 0.0, look.z);
        Vec3 to = from.add(ahead.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, BLINK_DISTANCE) : ahead.normalize().scale(BLINK_DISTANCE));
        int color = sideColor();
        WorldFxClient.preview(new FxBurstPayload(style, false, color, from, to));
        WorldFxClient.preview(new FxBurstPayload(style, true, color, to, from));
    }

    private static void bomb() {
        markSelf(BOMB_TICKS, List.of(mark(FxMarksPayload.BOMB, BOMB_TICKS, BOMB_TICKS, BOMB_COLOR, "")));
    }

    private static void rage() {
        markSelf(MARK_TICKS, List.of(mark(FxMarksPayload.RAGE, MARK_TICKS, 0, BOMB_COLOR, "")));
    }

    /** Two reasons at once, to show how the badges stack. */
    private static void tag() {
        int color = sideColor();
        markSelf(MARK_TICKS, List.of(
                mark(FxMarksPayload.TAG, MARK_TICKS, 0, color, HunterWildcardText.wildcardNameKey(WildcardIds.STAY_AWAY)),
                mark(FxMarksPayload.TAG, MARK_TICKS, 0, color, HunterWildcardText.wildcardNameKey(WildcardIds.BLOOD_RAGE))));
    }

    private static FxMarksPayload.Mark mark(int kind, int ticks, int total, int color, String label) {
        return new FxMarksPayload.Mark(Minecraft.getInstance().player.getId(), kind, ticks, total, color, label);
    }

    /** Marks on the player, seen from behind while they last; the set is emptied again when they end. */
    private static void markSelf(int ticks, List<FxMarksPayload.Mark> marks) {
        cancel("marks");
        long ms = ticks * 50L;
        thirdPerson(ms + 500L);
        String dimension = dimension();
        WorldFxClient.preview(new FxMarksPayload(dimension, marks));
        later("marks", ms, () -> WorldFxClient.preview(new FxMarksPayload(dimension, List.of())));
    }

    /** The player's own preparation fence round where they stand; it sinks again after a while. */
    private static void fence() {
        cancel("fence");
        LocalPlayer player = Minecraft.getInstance().player;
        BoundaryFenceClient.preview(List.of(new HunterWildcardPackets.PrepareBoundary(player.getUUID(), dimension(),
                player.getX(), player.getY(), player.getZ(), FENCE_RADIUS)));
        later("fence", FENCE_MS, () -> {
            if (ConsoleScreen.phase() != GameState.PREPARING) {
                BoundaryFenceClient.preview(List.of());
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    private static void thirdPerson(long ms) {
        Minecraft mc = Minecraft.getInstance();
        if (cameraBefore == null && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
            cameraBefore = CameraType.FIRST_PERSON;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (cameraBefore != null) {
            cancel("camera");
            later("camera", ms, DebugPreviews::restoreCamera);
        }
    }

    /** Back to first person, unless the player chose another view in the meantime. */
    private static void restoreCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (cameraBefore != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(cameraBefore);
        }
        cameraBefore = null;
    }

    private static boolean wildcardRunning() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        return sync != null && sync.activeWildcardRunning();
    }

    /** The colour the server would give this player's effects: their side's, or neutral outside a team. */
    private static int sideColor() {
        return switch (ConsoleScreen.role()) {
            case "hunter" -> WorldFx.HUNTER_COLOR;
            case "runner" -> WorldFx.RUNNER_COLOR;
            default -> WorldFx.NEUTRAL_COLOR;
        };
    }

    private static String playerName() {
        return Minecraft.getInstance().player.getGameProfile().name();
    }

    private static String dimension() {
        return Minecraft.getInstance().level.dimension().identifier().toString();
    }
}
