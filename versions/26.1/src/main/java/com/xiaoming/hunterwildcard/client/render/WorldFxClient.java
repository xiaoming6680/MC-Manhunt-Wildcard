package com.xiaoming.hunterwildcard.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.network.FxBurstPayload;
import com.xiaoming.hunterwildcard.network.FxMarksPayload;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The mod's own world effects on the client, from {@link FxBurstPayload} and {@link FxMarksPayload}: teleport bursts,
 * the fuse ring of a thrown bomb, Last Stand's heartbeat and the reason a glowing player glows, written above them.
 *
 * <p>Time is counted in client ticks while the game runs, so the effects stop with the game when it pauses. Marks
 * stay until the server's next set replaces them: it sends one as soon as a mark ends.</p>
 */
public final class WorldFxClient {
    private static final int MAX_BURSTS = 96;
    /** Marks are drawn on entities this close to the camera. */
    private static final double MARK_RANGE = 96.0;
    /** A mark the server stops refreshing without a new set (it never should) is dropped after this. */
    private static final int MARK_GRACE_TICKS = 60;
    /** Glow reasons are written at the size of a name tag up close and grow up to this factor far away. */
    private static final float TAG_MAX_SCALE = 3.0F;
    private static final RandomSource SOUND_RANDOM = RandomSource.create();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final Map<Integer, Fuse> FUSES = new HashMap<>();
    private static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
    private static String marksDimension = "";
    private static List<Marked> marks = List.of();
    private static long ticks;
    private static int bursts;
    /** Marks drawn in the last frame (for tests). */
    private static int drawnMarks;

    private WorldFxClient() {
    }

    private record Burst(FxBurstPayload fx, long start, int seed) {
    }

    /** A mark as received: {@code until} in client ticks; {@code fuseEnd} is when a bomb explodes. */
    private record Marked(int entityId, int kind, long until, long fuseEnd, int totalTicks, int color, String label) {
    }

    /** When a bomb beeps next and when it last did. */
    private static final class Fuse {
        long nextBeep;
        long lastBeep = Long.MIN_VALUE;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FxBurstPayload.TYPE, (payload, context) ->
                context.client().execute(() -> onBurst(payload)));
        ClientPlayNetworking.registerGlobalReceiver(FxMarksPayload.TYPE, (payload, context) ->
                context.client().execute(() -> onMarks(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(WorldFxClient::clear));
        ClientTickEvents.END_CLIENT_TICK.register(WorldFxClient::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldFxClient::submit);
    }

    /** Debug page: plays {@code fx} on this client only, as if the server had sent it. */
    public static void preview(FxBurstPayload fx) {
        onBurst(fx);
    }

    /** Debug page: replaces the marks on this client only; the server's next set replaces them again. */
    public static void preview(FxMarksPayload set) {
        onMarks(set);
    }

    /** Teleport bursts still being drawn (for tests). */
    public static int burstCount() {
        return BURSTS.size();
    }

    /** Marks received for the current set, of {@code kind} ({@link FxMarksPayload#BOMB} and so on; for tests). */
    public static int markCount(int kind) {
        return (int) marks.stream().filter(mark -> mark.kind() == kind).count();
    }

    /** Marks drawn in the last frame, of every kind (for tests). */
    public static int drawnMarkCount() {
        return drawnMarks;
    }

    private static void clear() {
        BURSTS.clear();
        FUSES.clear();
        marks = List.of();
        marksDimension = "";
    }

    private static void onBurst(FxBurstPayload fx) {
        if (BURSTS.size() >= MAX_BURSTS) {
            BURSTS.removeFirst();
        }
        BURSTS.add(new Burst(fx, ticks, ++bursts));
        float pitch = fx.style() == FxBurstPayload.STEP ? 1.35F : 0.9F;
        float volume = fx.style() == FxBurstPayload.STEP ? 0.7F : 1.0F;
        Vec3 at = fx.at();
        play(fx.arrive() ? "blink_in" : "blink_out", at.x, at.y + 1.0, at.z, volume, pitch);
    }

    private static void onMarks(FxMarksPayload payload) {
        List<Marked> next = new ArrayList<>(payload.marks().size());
        for (FxMarksPayload.Mark mark : payload.marks()) {
            long until = ticks + Math.max(mark.ticksLeft(), 0) + MARK_GRACE_TICKS;
            next.add(new Marked(mark.entityId(), mark.kind(), until, ticks + Math.max(mark.ticksLeft(), 0),
                    Math.max(1, mark.totalTicks()), mark.color(), mark.label()));
        }
        marksDimension = payload.dimension();
        marks = List.copyOf(next);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        ticks++;
        BURSTS.removeIf(burst -> ticks - burst.start() > FxScenes.duration(burst.fx()));
        if (!marks.isEmpty() && marks.stream().anyMatch(mark -> mark.until() <= ticks)) {
            marks = marks.stream().filter(mark -> mark.until() > ticks).toList();
        }
        beepBombs(mc);
    }

    /** Bombs beep faster as the fuse burns: every 10 ticks when thrown, every 2 at the end, rising in pitch. */
    private static void beepBombs(Minecraft mc) {
        Set<Integer> live = new HashSet<>();
        if (here(mc)) {
            for (Marked mark : marks) {
                if (mark.kind() != FxMarksPayload.BOMB || ticks >= mark.fuseEnd()) {
                    continue;
                }
                Entity item = mc.level.getEntity(mark.entityId());
                if (item == null) {
                    continue;
                }
                live.add(mark.entityId());
                Fuse fuse = FUSES.computeIfAbsent(mark.entityId(), id -> {
                    Fuse created = new Fuse();
                    created.nextBeep = ticks;
                    return created;
                });
                if (ticks >= fuse.nextBeep) {
                    float left = fuseLeft(mark, ticks);
                    play("bomb_beep", item.getX(), item.getY() + 0.25, item.getZ(), 0.6F, 1.0F + 0.6F * (1.0F - left));
                    fuse.lastBeep = ticks;
                    fuse.nextBeep = ticks + Math.max(2, Math.round(2.0F + 8.0F * left));
                }
            }
        }
        FUSES.keySet().retainAll(live);
    }

    private static float fuseLeft(Marked mark, float now) {
        return Math.clamp((mark.fuseEnd() - now) / mark.totalTicks(), 0.0F, 1.0F);
    }

    private static boolean here(Minecraft mc) {
        return mc.level != null && mc.level.dimension().identifier().toString().equals(marksDimension);
    }

    private static void play(String name, double x, double y, double z, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        SoundEvent event = SOUNDS.computeIfAbsent(name,
                id -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "fx." + id)));
        mc.getSoundManager().play(new SimpleSoundInstance(event, SoundSource.PLAYERS, volume, pitch, SOUND_RANDOM, x, y, z));
    }

    /** A marked entity resolved for this frame, at its interpolated position relative to the camera. */
    private record Placed(Marked mark, double x, double y, double z, float height, boolean self) {
    }

    private static void submit(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (BURSTS.isEmpty() && marks.isEmpty())) {
            drawnMarks = 0;
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.position();
        Quaternionf rotation = new Quaternionf(camera.rotation());
        float now = ticks + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        boolean firstPerson = !camera.isDetached();
        List<Burst> bursts = List.copyOf(BURSTS);
        List<Placed> placed = place(mc, cam, now);
        drawnMarks = placed.size();
        Map<Integer, Fuse> fuses = Map.copyOf(FUSES);
        PoseStack pose = context.poseStack();
        SubmitNodeCollector out = context.submitNodeCollector();
        for (boolean glow : new boolean[] {false, true}) {
            out.submitCustomGeometry(pose, RenderTypes.eyes(glow ? FxDraw.GLOW : FxDraw.SOFT), (p, buffer) -> {
                FxDraw d = new FxDraw(p, buffer, glow, rotation);
                for (Burst burst : bursts) {
                    drawBurst(d, burst, now, cam);
                }
                for (Placed mark : placed) {
                    drawMark(d, mark, now, fuses, firstPerson);
                }
            });
        }
        if (!mc.options.hideGui) {
            submitTags(pose, out, mc.font, rotation, placed);
        }
    }

    private static List<Placed> place(Minecraft mc, Vec3 cam, float now) {
        if (marks.isEmpty() || !here(mc)) {
            return List.of();
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<Placed> placed = new ArrayList<>();
        for (Marked mark : marks) {
            if (mark.kind() == FxMarksPayload.BOMB && now >= mark.fuseEnd()) {
                continue;
            }
            Entity entity = mc.level.getEntity(mark.entityId());
            if (entity == null || entity.isRemoved()) {
                continue;
            }
            // A runner under the shop's Cloak is not drawn for this player, so neither are a card's marks on them:
            // a red pulse or a reason badge in mid-air would show where the runner stands.
            if (entity instanceof Player player && ClientShop.hidden(player.getUUID())) {
                continue;
            }
            Vec3 at = entity.getPosition(partial);
            if (at.distanceToSqr(cam) > MARK_RANGE * MARK_RANGE) {
                continue;
            }
            placed.add(new Placed(mark, at.x - cam.x, at.y - cam.y, at.z - cam.z, entity.getBbHeight(), entity == mc.player));
        }
        return placed;
    }

    private static void drawBurst(FxDraw d, Burst burst, float now, Vec3 cam) {
        FxBurstPayload fx = burst.fx();
        Vec3 at = fx.at();
        Vec3 link = fx.link() == null ? at : fx.link();
        FxScenes.burst(d, fx, now - burst.start(), burst.seed(), at.x - cam.x, at.y - cam.y, at.z - cam.z,
                link.x - cam.x, link.y - cam.y, link.z - cam.z);
    }

    private static void drawMark(FxDraw d, Placed placed, float now, Map<Integer, Fuse> fuses, boolean firstPerson) {
        Marked mark = placed.mark();
        switch (mark.kind()) {
            case FxMarksPayload.BOMB -> {
                Fuse fuse = fuses.get(mark.entityId());
                float flash = fuse == null || fuse.lastBeep == Long.MIN_VALUE
                        ? 0.0F : Math.clamp(1.0F - (now - fuse.lastBeep) / 3.0F, 0.0F, 1.0F);
                FxScenes.bomb(d, placed.x(), placed.y(), placed.z(), fuseLeft(mark, now), flash, DropBombRule.EXPLOSION_POWER);
            }
            case FxMarksPayload.RAGE -> FxScenes.rage(d, placed.x(), placed.y(), placed.z(), now, mark.entityId(),
                    !(placed.self() && firstPerson));
            default -> {
                // Tags are text, drawn by submitTags.
            }
        }
    }

    /**
     * The reasons a player glows, one badge each just above their name tag: white text on a deep shade of their side's
     * colour, so it does not read as a second name. Like a name tag it shows faintly through walls, as the glow outline does; far
     * away it grows so it stays legible.
     */
    private static void submitTags(PoseStack pose, SubmitNodeCollector out, Font font, Quaternionf rotation,
            List<Placed> placed) {
        Map<Integer, List<Placed>> byEntity = new LinkedHashMap<>();
        for (Placed mark : placed) {
            if (mark.mark().kind() == FxMarksPayload.TAG && !mark.self() && !mark.mark().label().isEmpty()) {
                byEntity.computeIfAbsent(mark.mark().entityId(), id -> new ArrayList<>()).add(mark);
            }
        }
        for (List<Placed> tags : byEntity.values()) {
            Placed first = tags.getFirst();
            double distance = Math.sqrt(first.x() * first.x() + first.y() * first.y() + first.z() * first.z());
            float scale = 0.025F * Math.clamp((float) distance / 16.0F, 1.0F, TAG_MAX_SCALE);
            pose.pushPose();
            pose.translate(first.x(), first.y() + first.height() + 0.5, first.z());
            pose.mulPose(rotation);
            pose.scale(scale, -scale, scale);
            for (int i = 0; i < tags.size(); i++) {
                Placed tag = tags.get(i);
                FormattedCharSequence text = Component.literal(I18n.get(tag.mark().label())).getVisualOrderText();
                float x = -font.width(text) / 2.0F;
                float y = -12.0F - 11.0F * i;
                out.submitText(pose, x, y, text, false, Font.DisplayMode.SEE_THROUGH, 0xF000F0, 0x80FFFFFF,
                        0xC0000000 | deep(tag.mark().color()), 0);
                out.submitText(pose, x, y, text, false, Font.DisplayMode.NORMAL, 0xF000F0, 0xFFFFFFFF, 0, 0);
            }
            pose.popPose();
        }
    }

    /** The colour at 60 % brightness, dark enough under white text. */
    private static int deep(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return (r * 3 / 5 << 16) | (g * 3 / 5 << 8) | b * 3 / 5;
    }
}
