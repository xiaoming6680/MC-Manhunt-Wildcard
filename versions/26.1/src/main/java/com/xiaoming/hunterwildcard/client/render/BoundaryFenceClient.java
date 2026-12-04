package com.xiaoming.hunterwildcard.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The hunters' preparation boundary as a fence on the ground, in the look of the 2.0 HUD: thin red posts with
 * warning lights, a band of hazard tape at waist height, a rail on top and a red glow rising from the ground.
 *
 * <p>Motion follows {@link Ui}: when the countdown starts the posts rise one after another from the point nearest
 * the viewer to the far side, fast then slow, each white for its first frame; the lights run around the ring in
 * steps and the tape drifts along it. Close to the edge of their own fence a hunter sees the glow rise and brighten,
 * and touching the edge turns the stretch around the touch white for a frame, raises and brightens it before it
 * settles, and sends a white pulse round the ring both ways that fades as it travels. When the countdown ends the
 * posts sink the same way. The reduced-motion preference shows every end state at once and the flash preference governs the white
 * frames. Nothing is placed in the world; the server keeps enforcing the boundary on its own.</p>
 *
 * <p>Each post stands on the ground nearest to the height of the centre (16 blocks up or down, then the height map),
 * measured again twice a second so dug or placed blocks are followed. The server sends one boundary per hunter, all
 * around the round's start point; of boundaries whose centres lie less than four blocks apart only one fence is drawn:
 * the viewer's own while it stands, else one that stands, so a hunter who leaves does not take the shared fence down
 * with them.</p>
 */
public final class BoundaryFenceClient {
    private static final Identifier SOLID = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "dynamic/fence_solid");
    private static final Identifier TAPE = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "dynamic/fence_tape");
    private static final int TAPE_TEXELS = 16;

    /** Blocks between posts, before rounding to a whole number of posts around the ring. */
    private static final double SPACING = 2.0;
    private static final float POST_HEIGHT = 1.6F;
    private static final float POST_HALF_WIDTH = 0.045F;
    private static final float LIGHT_HALF = 0.075F;
    private static final float TAPE_LOW = 0.92F;
    private static final float TAPE_HIGH = 1.22F;
    private static final float RAIL_LOW = 1.47F;
    private static final float RAIL_HIGH = 1.53F;
    private static final float GLOW_HEIGHT = 1.25F;
    /** How much higher the glow stands right next to the viewer's own edge. */
    private static final float GLOW_RISE = 2.2F;
    /** Within this many blocks of a stretch of their own fence a hunter sees it react. */
    private static final double NEAR = 7.0;
    /** Fences are drawn only while the camera is within this many blocks of the ring. */
    private static final double VIEW_RANGE = 160.0;
    private static final double SAME_CENTER = 4.0;

    private static final long SWEEP_MS = 360L;
    private static final long EXIT_MS = SWEEP_MS + 400L;
    private static final long GROUND_MS = 500L;
    private static final long LIGHT_STEP_MS = 160L;
    private static final long HIT_COOLDOWN_MS = 400L;
    /** Speed of the pulse round the ring, in blocks per millisecond. */
    private static final double PULSE_SPEED = 0.024;
    private static final double PULSE_WIDTH = 3.0;
    /** The touched stretch: how far it reaches each way and how fast its glow settles (remaining factor per frame). */
    private static final double IMPACT_REACH = 4.0;
    private static final double IMPACT_DECAY = 0.93;
    private static final int GROUND_SEARCH = 16;

    private static final int GLOW_ALPHA_BASE = 56;
    private static final int GLOW_ALPHA_NEAR = 104;

    private static final Map<UUID, Fence> FENCES = new LinkedHashMap<>();
    private static long hitAt = Long.MIN_VALUE;
    private static double hitAngle;
    private static boolean texturesRegistered;

    private BoundaryFenceClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_PREPARE_BOUNDARIES, (payload, context) ->
                context.client().execute(() -> receive(payload.boundaries())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(BoundaryFenceClient::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(BoundaryFenceClient::submit);
    }

    /** Fences that are up or rising (not sinking), for the client tests. */
    public static List<HunterWildcardPackets.PrepareBoundary> standing() {
        List<HunterWildcardPackets.PrepareBoundary> list = new ArrayList<>();
        for (Fence fence : FENCES.values()) {
            if (fence.goneAt == Long.MIN_VALUE) {
                list.add(fence.boundary);
            }
        }
        return list;
    }

    /** The fences this client draws in its current dimension (see {@link #shown}), for the client tests. */
    public static List<HunterWildcardPackets.PrepareBoundary> drawn() {
        Minecraft mc = Minecraft.getInstance();
        List<HunterWildcardPackets.PrepareBoundary> list = new ArrayList<>();
        if (mc.level == null || mc.player == null) {
            return list;
        }
        for (Fence fence : shown(mc)) {
            list.add(fence.boundary);
        }
        return list;
    }

    /**
     * Debug page: raises the given fences on this client only, or lowers every fence for an empty list. The server's
     * next boundary update replaces them.
     */
    public static void preview(List<HunterWildcardPackets.PrepareBoundary> boundaries) {
        receive(boundaries);
    }

    /** Client clock when the local hunter last touched the edge of their own fence, for the client tests. */
    public static long lastTouch() {
        return hitAt;
    }

    private static void reset() {
        FENCES.clear();
        hitAt = Long.MIN_VALUE;
    }

    private static void receive(List<HunterWildcardPackets.PrepareBoundary> boundaries) {
        long now = Ui.now();
        Set<UUID> present = new HashSet<>();
        for (HunterWildcardPackets.PrepareBoundary boundary : boundaries) {
            present.add(boundary.owner());
            Fence fence = FENCES.get(boundary.owner());
            if (fence == null || fence.goneAt != Long.MIN_VALUE || moved(fence.boundary, boundary)) {
                FENCES.put(boundary.owner(), new Fence(boundary, now, viewerAngle(boundary)));
            } else if (fence.boundary.radius() != boundary.radius()) {
                fence.boundary = boundary;
                fence.ground = null;
            }
        }
        for (Fence fence : FENCES.values()) {
            if (!present.contains(fence.boundary.owner()) && fence.goneAt == Long.MIN_VALUE) {
                fence.goneAt = now;
                fence.sweepFrom = viewerAngle(fence.boundary);
            }
        }
    }

    private static boolean moved(HunterWildcardPackets.PrepareBoundary a, HunterWildcardPackets.PrepareBoundary b) {
        return !a.dimension().equals(b.dimension()) || Math.abs(a.x() - b.x()) > 0.5 || Math.abs(a.z() - b.z()) > 0.5
                || Math.abs(a.y() - b.y()) > 0.5;
    }

    /** Angle round the ring of the point nearest the camera: where the fence starts to rise and to sink. */
    private static double viewerAngle(HunterWildcardPackets.PrepareBoundary boundary) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return 0.0;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().position();
        return Math.atan2(eye.z - boundary.z(), eye.x - boundary.x());
    }

    private static void tick(Minecraft mc) {
        long now = Ui.now();
        FENCES.values().removeIf(fence -> fence.goneAt != Long.MIN_VALUE && (Ui.reduce() || now - fence.goneAt > EXIT_MS));
        if (mc.player == null || mc.level == null) {
            return;
        }
        Fence own = FENCES.get(mc.player.getUUID());
        if (own == null || own.goneAt != Long.MIN_VALUE || !inLevel(mc.level, own.boundary)) {
            return;
        }
        // The server pulls a hunter back once they are outside; the client sees them cross the line first.
        double dx = mc.player.getX() - own.boundary.x();
        double dz = mc.player.getZ() - own.boundary.z();
        boolean cooled = hitAt == Long.MIN_VALUE || now - hitAt > HIT_COOLDOWN_MS;
        if (cooled && Math.sqrt(dx * dx + dz * dz) > own.boundary.radius() - 0.15) {
            hitAt = now;
            hitAngle = Math.atan2(dz, dx);
        }
    }

    private static boolean inLevel(ClientLevel level, HunterWildcardPackets.PrepareBoundary boundary) {
        return level.dimension().identifier().toString().equals(boundary.dimension());
    }

    // ---------------------------------------------------------------- drawing

    private static void submit(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (FENCES.isEmpty() || mc.level == null || mc.player == null) {
            return;
        }
        registerTextures(mc);
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        long now = Ui.now();
        PoseStack pose = context.poseStack();
        for (Fence fence : shown(mc)) {
            double dx = cam.x - fence.boundary.x();
            double dz = cam.z - fence.boundary.z();
            if (Math.sqrt(dx * dx + dz * dz) > fence.boundary.radius() + VIEW_RANGE) {
                continue;
            }
            Ring ring = ring(mc, fence, cam, now);
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.eyes(SOLID), (p, buffer) -> drawSolid(p, buffer, ring));
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.eyes(TAPE), (p, buffer) -> drawTape(p, buffer, ring, now));
        }
    }

    /**
     * Fences in this dimension without a second fence around nearly the same centre: standing ones before sinking ones,
     * the viewer's own first among them.
     */
    private static List<Fence> shown(Minecraft mc) {
        Fence own = FENCES.get(mc.player.getUUID());
        List<Fence> order = new ArrayList<>(FENCES.values());
        // List.sort is stable: fences of the same rank keep the order they arrived in.
        order.sort(Comparator.comparingInt(fence -> (fence.goneAt == Long.MIN_VALUE ? 0 : 2) + (fence == own ? 0 : 1)));
        List<Fence> list = new ArrayList<>();
        for (Fence fence : order) {
            if (!inLevel(mc.level, fence.boundary)) {
                continue;
            }
            boolean duplicate = false;
            for (Fence kept : list) {
                double dx = kept.boundary.x() - fence.boundary.x();
                double dz = kept.boundary.z() - fence.boundary.z();
                if (dx * dx + dz * dz < SAME_CENTER * SAME_CENTER) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                list.add(fence);
            }
        }
        return list;
    }

    /** Everything one frame needs per post: position relative to the camera, ground, height factor and colours. */
    private record Ring(int posts, float[] x, float[] z, float[] ground, float[] rise, int[] color, float[] near,
            float tapeTiles) {
    }

    private static Ring ring(Minecraft mc, Fence fence, Vec3 cam, long now) {
        HunterWildcardPackets.PrepareBoundary b = fence.boundary;
        double radius = b.radius();
        int posts = Mth.clamp((int) Math.round(Math.PI * 2.0 * radius / SPACING), 12, 192);
        if (fence.ground == null || fence.ground.length != posts || now - fence.groundAt > GROUND_MS) {
            fence.ground = grounds(mc.level, b, posts);
            fence.groundAt = now;
        }
        boolean own = mc.player.getUUID().equals(b.owner()) && fence.goneAt == Long.MIN_VALUE;
        long sinceHit = own && hitAt != Long.MIN_VALUE ? now - hitAt : -1L;
        // The touched stretch flares up and settles fast then slow; a pulse runs on round the ring both ways.
        float impact = sinceHit < 0 ? 0.0F : 1.0F - Ui.remain(sinceHit, IMPACT_DECAY);
        double pulse = Ui.reduce() || sinceHit < 0 ? -1.0 : sinceHit * PULSE_SPEED;
        if (pulse > Math.PI * radius + PULSE_WIDTH) {
            pulse = -1.0;
        }
        float[] x = new float[posts];
        float[] z = new float[posts];
        float[] ground = new float[posts];
        float[] rise = new float[posts];
        int[] color = new int[posts];
        float[] near = new float[posts];
        for (int i = 0; i < posts; i++) {
            double angle = Math.PI * 2.0 * i / posts;
            double wx = b.x() + Math.cos(angle) * radius;
            double wz = b.z() + Math.sin(angle) * radius;
            x[i] = (float) (wx - cam.x);
            z[i] = (float) (wz - cam.z);
            ground[i] = (float) (fence.ground[i] - cam.y);
            long delay = Ui.reduce() ? 0L : Math.round(arc(angle, fence.sweepFrom) / Math.PI * SWEEP_MS);
            long dt;
            if (fence.goneAt == Long.MIN_VALUE) {
                dt = now - fence.bornAt - delay;
                rise[i] = dt < 0 ? 0.0F : Ui.remain(dt);
            } else {
                dt = now - fence.goneAt - delay;
                rise[i] = dt < 0 ? 1.0F : 1.0F - Ui.remain(dt);
            }
            int c = Ui.HUNT;
            float spot = 0.0F;
            if (sinceHit >= 0) {
                double along = arc(angle, hitAngle) * radius;
                if (pulse >= 0.0) {
                    double w = 1.0 - Math.abs(along - pulse) / PULSE_WIDTH;
                    if (w > 0.0) {
                        // Fainter the further it has run.
                        c = mix(c, Ui.PAPER, (float) (w * (1.0 - 0.7 * pulse / (Math.PI * radius))));
                    }
                }
                spot = along < IMPACT_REACH ? (float) (1.0 - along / IMPACT_REACH) * impact : 0.0F;
                c = mix(c, Ui.PAPER, spot);
                if (along < IMPACT_REACH && Ui.first(sinceHit, 2)) {
                    c = Ui.PAPER;
                }
            }
            if (dt >= 0 && Ui.first(dt)) {
                c = Ui.PAPER;
            }
            color[i] = c;
            if (own) {
                double px = mc.player.getX() - wx;
                double pz = mc.player.getZ() - wz;
                double k = Math.max(0.0, 1.0 - Math.sqrt(px * px + pz * pz) / NEAR);
                near[i] = Math.max((float) (k * k), spot);
            }
        }
        // A whole number of tape patterns round the ring, so the stripes meet without a seam.
        float tapeTiles = Math.max(1, Math.round((float) (Math.PI * 2.0 * radius / (TAPE_HIGH - TAPE_LOW))));
        return new Ring(posts, x, z, ground, rise, color, near, tapeTiles);
    }

    /** The glow, the top rail, the posts and their lights. */
    private static void drawSolid(PoseStack.Pose pose, VertexConsumer buffer, Ring r) {
        int lit = Ui.reduce() ? -1 : (int) Math.floorMod(Ui.now() / LIGHT_STEP_MS, 4L);
        for (int i = 0; i < r.posts; i++) {
            int j = (i + 1) % r.posts;
            float hi = r.rise[i];
            float hj = r.rise[j];
            if (hi <= 0.0F && hj <= 0.0F) {
                continue;
            }
            int ci = r.color[i];
            int cj = r.color[j];
            float gi = r.ground[i];
            float gj = r.ground[j];
            float topI = (GLOW_HEIGHT + GLOW_RISE * r.near[i]) * hi;
            float topJ = (GLOW_HEIGHT + GLOW_RISE * r.near[j]) * hj;
            int baseI = withAlpha(ci, GLOW_ALPHA_BASE + Math.round(GLOW_ALPHA_NEAR * r.near[i]));
            int baseJ = withAlpha(cj, GLOW_ALPHA_BASE + Math.round(GLOW_ALPHA_NEAR * r.near[j]));
            wall(pose, buffer, r.x[i], r.z[i], gi, gi + topI, r.x[j], r.z[j], gj, gj + topJ, 0.0F, 0.0F,
                    baseI, withAlpha(ci, 0), baseJ, withAlpha(cj, 0));
            wall(pose, buffer, r.x[i], r.z[i], gi + RAIL_LOW * hi, gi + RAIL_HIGH * hi, r.x[j], r.z[j],
                    gj + RAIL_LOW * hj, gj + RAIL_HIGH * hj, 0.0F, 0.0F, ci, ci, cj, cj);
        }
        for (int i = 0; i < r.posts; i++) {
            float h = r.rise[i];
            if (h <= 0.0F) {
                continue;
            }
            float g = r.ground[i];
            post(pose, buffer, r.x[i], r.z[i], g, g + POST_HEIGHT * h, POST_HALF_WIDTH, r.color[i]);
            // Warning lights: every fourth one lit, the lit ones stepping round the ring.
            int light = lit >= 0 && i % 4 == lit ? Ui.PAPER : mix(r.color[i], Ui.INK, 0.35F);
            float top = g + POST_HEIGHT * h;
            post(pose, buffer, r.x[i], r.z[i], top - LIGHT_HALF, top + LIGHT_HALF, LIGHT_HALF, light);
        }
    }

    /** The hazard tape between the posts, drifting along the ring. */
    private static void drawTape(PoseStack.Pose pose, VertexConsumer buffer, Ring r, long now) {
        float drift = Ui.reduce() ? 0.0F : (now % 100_000L) * 0.0006F;
        for (int i = 0; i < r.posts; i++) {
            int j = (i + 1) % r.posts;
            float hi = r.rise[i];
            float hj = r.rise[j];
            if (hi <= 0.0F && hj <= 0.0F) {
                continue;
            }
            float u0 = r.tapeTiles * i / r.posts + drift;
            float u1 = r.tapeTiles * (i + 1) / r.posts + drift;
            float gi = r.ground[i];
            float gj = r.ground[j];
            wall(pose, buffer, r.x[i], r.z[i], gi + TAPE_LOW * hi, gi + TAPE_HIGH * hi, r.x[j], r.z[j],
                    gj + TAPE_LOW * hj, gj + TAPE_HIGH * hj, u0, u1, r.color[i], r.color[i], r.color[j], r.color[j]);
        }
    }

    /**
     * One stretch between two posts, from {@code (b0..t0)} at the first to {@code (b1..t1)} at the second, with the
     * texture running from u0 to u1 and bottom to top. Sent front and back: the eyes render type culls back faces.
     */
    private static void wall(PoseStack.Pose pose, VertexConsumer buffer, float x0, float z0, float b0, float t0,
            float x1, float z1, float b1, float t1, float u0, float u1, int cb0, int ct0, int cb1, int ct1) {
        vertex(pose, buffer, x0, b0, z0, u0, 1.0F, cb0);
        vertex(pose, buffer, x1, b1, z1, u1, 1.0F, cb1);
        vertex(pose, buffer, x1, t1, z1, u1, 0.0F, ct1);
        vertex(pose, buffer, x0, t0, z0, u0, 0.0F, ct0);

        vertex(pose, buffer, x0, t0, z0, u0, 0.0F, ct0);
        vertex(pose, buffer, x1, t1, z1, u1, 0.0F, ct1);
        vertex(pose, buffer, x1, b1, z1, u1, 1.0F, cb1);
        vertex(pose, buffer, x0, b0, z0, u0, 1.0F, cb0);
    }

    /** An upright strip at (x, z) turned to face the camera, which sits at the origin. */
    private static void post(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float bottom, float top,
            float half, int argb) {
        float len = (float) Math.sqrt(x * x + z * z);
        if (len < 1.0E-4F) {
            return;
        }
        float rx = -z / len * half;
        float rz = x / len * half;
        wall(pose, buffer, x - rx, z - rz, bottom, top, x + rx, z + rz, bottom, top, 0.0F, 0.0F, argb, argb, argb, argb);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int argb) {
        buffer.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    // ---------------------------------------------------------------- helpers

    /** Distance round the circle between two angles, 0 to π. */
    private static double arc(double a, double b) {
        return Math.abs(Mth.wrapDegrees(Math.toDegrees(a - b))) * Math.PI / 180.0;
    }

    private static int withAlpha(int color, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (color & 0xFFFFFF);
    }

    private static int mix(int from, int to, float t) {
        float k = Mth.clamp(t, 0.0F, 1.0F);
        int a = Math.round(Mth.lerp(k, (from >>> 24) & 255, (to >>> 24) & 255));
        int r = Math.round(Mth.lerp(k, (from >> 16) & 255, (to >> 16) & 255));
        int g = Math.round(Mth.lerp(k, (from >> 8) & 255, (to >> 8) & 255));
        int b = Math.round(Mth.lerp(k, from & 255, to & 255));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Ground under every post, nearest to the height where the hunter began. */
    private static float[] grounds(ClientLevel level, HunterWildcardPackets.PrepareBoundary b, int posts) {
        float[] ground = new float[posts];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < posts; i++) {
            double angle = Math.PI * 2.0 * i / posts;
            ground[i] = groundAt(level, pos, b.x() + Math.cos(angle) * b.radius(), b.z() + Math.sin(angle) * b.radius(), b.y());
        }
        return ground;
    }

    /**
     * Top of the first floor found from {@code fromY} outwards (same height, one up, one down, two up, ...): a block
     * with a collision shape or a fluid, with a free space above it. Falls back to the height map, then to fromY.
     */
    private static float groundAt(ClientLevel level, BlockPos.MutableBlockPos pos, double x, double z, double fromY) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int by = Mth.floor(fromY + 0.01);
        for (int k = 0; k <= GROUND_SEARCH * 2; k++) {
            int y = by + ((k & 1) == 1 ? (k + 1) / 2 : -(k / 2));
            pos.set(bx, y, bz);
            BlockState space = level.getBlockState(pos);
            if (!space.getCollisionShape(level, pos).isEmpty() || !space.getFluidState().isEmpty()) {
                continue;
            }
            pos.set(bx, y - 1, bz);
            BlockState floor = level.getBlockState(pos);
            FluidState fluid = floor.getFluidState();
            if (!fluid.isEmpty()) {
                return y - 1 + fluid.getHeight(level, pos);
            }
            VoxelShape shape = floor.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                return (float) (y - 1 + shape.max(Direction.Axis.Y));
            }
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        return top > level.getMinY() ? top : (float) fromY;
    }

    /**
     * Two small repeating textures, made once: plain white for the glow, rail, posts and lights; hazard tape with a
     * line along each edge, white stripes over half-transparent ink. Tinted by the vertex colour.
     */
    private static void registerTextures(Minecraft mc) {
        if (texturesRegistered) {
            return;
        }
        var textures = mc.getTextureManager();
        NativeImage solid = new NativeImage(2, 2, true);
        solid.fillRect(0, 0, 2, 2, 0xFFFFFFFF);
        textures.register(SOLID, new DynamicTexture(() -> "hunterwildcard fence solid", solid));
        NativeImage tape = new NativeImage(TAPE_TEXELS, TAPE_TEXELS, true);
        int ink = (0x99 << 24) | (Ui.INK & 0xFFFFFF);
        for (int row = 0; row < TAPE_TEXELS; row++) {
            for (int col = 0; col < TAPE_TEXELS; col++) {
                boolean edge = row < 2 || row >= TAPE_TEXELS - 2;
                boolean stripe = Math.floorMod(col + row, TAPE_TEXELS) < TAPE_TEXELS / 2;
                tape.setPixel(col, row, edge || stripe ? 0xFFFFFFFF : ink);
            }
        }
        textures.register(TAPE, new DynamicTexture(() -> "hunterwildcard fence tape", tape));
        texturesRegistered = true;
    }

    private static final class Fence {
        HunterWildcardPackets.PrepareBoundary boundary;
        final long bornAt;
        long goneAt = Long.MIN_VALUE;
        double sweepFrom;
        float[] ground;
        long groundAt;

        Fence(HunterWildcardPackets.PrepareBoundary boundary, long bornAt, double sweepFrom) {
            this.boundary = boundary;
            this.bornAt = bornAt;
            this.sweepFrom = sweepFrom;
        }
    }
}
