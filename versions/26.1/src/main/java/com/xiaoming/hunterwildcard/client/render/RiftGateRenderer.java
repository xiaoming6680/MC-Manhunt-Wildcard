package com.xiaoming.hunterwildcard.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.block.RiftGate;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a rift gate: an oval of light about two blocks tall that always turns to face the viewer.
 *
 * <p>Layers, back to front, all additive and full-bright: a soft halo, two spiral sheets turning in opposite
 * directions (the texture turns inside a fixed oval, the outline never wobbles), and a white core that beats.
 * A thin beam in the pair colour rises above the gate so a partner can find theirs from afar. On opening the
 * oval appears at full size, overshoots and settles (fast then slow).</p>
 */
public final class RiftGateRenderer implements BlockEntityRenderer<RiftGate.GateEntity, RiftGateRenderer.State> {
    private static final Identifier SWIRL = tex("rift_swirl");
    private static final Identifier HALO = tex("rift_halo");
    private static final Identifier CORE = tex("rift_core");
    private static final int SEGMENTS = 32;
    private static final float RX = 0.62F;
    private static final float RY = 1.05F;

    public RiftGateRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "textures/effect/" + name + ".png");
    }

    public static final class State extends BlockEntityRenderState {
        float time;
        float age;
        float yaw;
        int color;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(RiftGate.GateEntity gate, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(gate, state, partialTicks, camera, breakProgress);
        long now = gate.getLevel() == null ? 0L : gate.getLevel().getGameTime();
        state.time = (float) (now % 72000L) + partialTicks;
        state.age = gate.openedAt == Long.MIN_VALUE ? 0.0F : (now - gate.openedAt) + partialTicks;
        double dx = camera.x - (gate.getBlockPos().getX() + 0.5);
        double dz = camera.z - (gate.getBlockPos().getZ() + 0.5);
        state.yaw = (float) Math.atan2(dx, dz);
        state.color = RiftGate.color(gate.getBlockState());
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        // Beam first, from the block origin like vanilla beacons.
        BeaconRenderer.submitBeaconBeam(poseStack, collector, BeaconRenderer.BEAM_LOCATION, 1.0F, state.time, 2, 22, 0xFF000000 | state.color, 0.06F, 0.11F);

        float open = openScale(state.age);
        if (open <= 0.0F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 1.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotation(state.yaw));
        poseStack.scale(open, open, open);
        float t = state.time;
        float beat = 1.0F + 0.12F * (float) Math.sin(t * 0.32F);
        int c = state.color;
        collector.submitCustomGeometry(poseStack, RenderTypes.eyes(HALO), (pose, buffer) ->
                disc(pose, buffer, RX * 1.45F, RY * 1.3F, t * 0.01F, argb(0.85F, c), 0.0F));
        collector.submitCustomGeometry(poseStack, RenderTypes.eyes(SWIRL), (pose, buffer) -> {
            disc(pose, buffer, RX, RY, t * 0.11F, argb(1.0F, c), 0.002F);
            disc(pose, buffer, RX * 0.82F, RY * 0.82F, -t * 0.17F, argb(0.7F, lighten(c)), 0.004F);
        });
        collector.submitCustomGeometry(poseStack, RenderTypes.eyes(CORE), (pose, buffer) ->
                disc(pose, buffer, RX * 0.42F * beat, RY * 0.5F * beat, t * 0.05F, 0xFFFFFFFF, 0.006F));
        poseStack.popPose();
    }

    /** Opening: appears at full size at once, overshoots to 1.25 and settles to 1 (remaining factor 0.8 per tick). */
    private static float openScale(float age) {
        if (age < 1.0F) {
            return 1.0F;
        }
        return 1.0F + 0.25F * (float) Math.pow(0.8, age - 1.0F);
    }

    /**
     * A filled oval of {@code SEGMENTS} wedges whose texture is turned by {@code spin} radians around the centre.
     * Each wedge is a quad with two equal centre corners, wound counter-clockwise as seen from +Z (the viewer side);
     * the eyes render type culls back faces. {@code z} pushes later layers towards the viewer.
     */
    private static void disc(PoseStack.Pose pose, VertexConsumer buffer, float rx, float ry, float spin, int argb, float z) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = i * Math.PI * 2.0 / SEGMENTS;
            double a1 = (i + 1) * Math.PI * 2.0 / SEGMENTS;
            vertex(pose, buffer, 0.0F, 0.0F, z, 0.5F, 0.5F, argb);
            vertex(pose, buffer, (float) Math.cos(a0) * rx, (float) Math.sin(a0) * ry, z,
                    0.5F + 0.5F * (float) Math.cos(a0 + spin), 0.5F + 0.5F * (float) Math.sin(a0 + spin), argb);
            vertex(pose, buffer, (float) Math.cos(a1) * rx, (float) Math.sin(a1) * ry, z,
                    0.5F + 0.5F * (float) Math.cos(a1 + spin), 0.5F + 0.5F * (float) Math.sin(a1 + spin), argb);
            vertex(pose, buffer, 0.0F, 0.0F, z, 0.5F, 0.5F, argb);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int argb) {
        buffer.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    /** The eyes render type adds light, so strength goes into the colour itself (alpha is ignored by the blend). */
    private static int argb(float strength, int rgb) {
        int r = Math.round(((rgb >> 16) & 255) * strength), g = Math.round(((rgb >> 8) & 255) * strength), b = Math.round((rgb & 255) * strength);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int lighten(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return ((r + 255) / 2 << 16) | ((g + 255) / 2 << 8) | (b + 255) / 2;
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
