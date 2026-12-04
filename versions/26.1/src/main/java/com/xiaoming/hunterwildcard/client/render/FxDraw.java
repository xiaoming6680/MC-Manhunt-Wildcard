package com.xiaoming.hunterwildcard.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Shapes of light for the world effects, in coordinates relative to the camera. They are drawn full-bright with the
 * {@code eyes} render type, which blends by alpha: the textures are white with the shape in their alpha, the vertex
 * colour carries the hue, and a shape fades through its alpha.
 *
 * <p>An effect is drawn in two passes, one per texture: bands (columns, rings, streaks) with {@link #SOFT} and points
 * of light with {@link #GLOW}. Each pass gets its own instance and ignores the shapes of the other, so an effect can
 * describe all its shapes once and be run in both passes.</p>
 *
 * <p>Every quad is emitted in both windings, since that render type culls back faces and the shapes are seen from
 * any side.</p>
 */
final class FxDraw {
    /** Across u: clear at both edges, opaque in the middle; a soft band whatever its length. */
    static final Identifier SOFT = tex("fx_soft");
    /** A round soft dot for points of light. */
    static final Identifier GLOW = tex("fx_dot");
    private static final int SEGMENTS = 48;
    /** A column this close to the camera, horizontally, would fill the view: it is left out. */
    private static final double COLUMN_CLEARANCE = 1.0;

    private final PoseStack.Pose pose;
    private final VertexConsumer buffer;
    private final boolean glowPass;
    private final Quaternionf cameraRotation;

    FxDraw(PoseStack.Pose pose, VertexConsumer buffer, boolean glowPass, Quaternionf cameraRotation) {
        this.pose = pose;
        this.buffer = buffer;
        this.glowPass = glowPass;
        this.cameraRotation = cameraRotation;
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "textures/effect/" + name + ".png");
    }

    /** {@code rgb} with {@code strength} (0 to 1) as its alpha. */
    static int lit(int rgb, float strength) {
        int alpha = Math.round(Math.clamp(strength, 0.0F, 1.0F) * 255.0F);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    /** Halfway to white: the hot core of a coloured flash. */
    static int whiter(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return ((r + 255) / 2 << 16) | ((g + 255) / 2 << 8) | (b + 255) / 2;
    }

    /**
     * An upright band turned to the camera about the vertical axis: full strength over its lower half, fading to
     * nothing at the top. {@code (x, y, z)} is the bottom centre.
     */
    void column(double x, double y, double z, float half, float height, int rgb, float strength) {
        double len = Math.sqrt(x * x + z * z);
        if (glowPass || half <= 0.0F || height <= 0.0F || strength <= 0.0F || len < COLUMN_CLEARANCE) {
            return;
        }
        float rx = (float) (-z / len), rz = (float) (x / len);
        float x0 = (float) x - rx * half, z0 = (float) z - rz * half;
        float x1 = (float) x + rx * half, z1 = (float) z + rz * half;
        float y0 = (float) y, y1 = (float) y + height * 0.5F, y2 = (float) y + height;
        int full = lit(rgb, strength);
        int none = lit(rgb, 0.0F);
        quad(x0, y0, z0, 0.0F, full, x1, y0, z1, 1.0F, full, x1, y1, z1, 1.0F, full, x0, y1, z0, 0.0F, full);
        quad(x0, y1, z0, 0.0F, full, x1, y1, z1, 1.0F, full, x1, y2, z1, 1.0F, none, x0, y2, z0, 0.0F, none);
    }

    /** A flat soft ring lying at height {@code y} around {@code (x, z)}. */
    void ring(double x, double y, double z, float radius, float width, int rgb, float strength) {
        arc(x, y, z, radius, width, rgb, strength, 0.0F, 1.0F);
    }

    /**
     * Part of a flat ring: {@code fraction} of a full turn from {@code startFraction}, where 0 is north and the turn
     * runs clockwise as seen from above (the way a clock hand moves).
     */
    void arc(double x, double y, double z, float radius, float width, int rgb, float strength, float startFraction,
            float fraction) {
        if (glowPass || radius <= 0.0F || width <= 0.0F || strength <= 0.0F || fraction <= 0.0F) {
            return;
        }
        int color = lit(rgb, strength);
        float in = Math.max(0.0F, radius - width / 2.0F), out = radius + width / 2.0F;
        int steps = Math.max(2, Math.round(SEGMENTS * Math.min(1.0F, fraction)));
        float fx = (float) x, fy = (float) y, fz = (float) z;
        for (int i = 0; i < steps; i++) {
            double a0 = angle(startFraction + fraction * i / steps);
            double a1 = angle(startFraction + fraction * (i + 1) / steps);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(fx + c0 * in, fy, fz + s0 * in, 0.0F, color,
                    fx + c0 * out, fy, fz + s0 * out, 1.0F, color,
                    fx + c1 * out, fy, fz + s1 * out, 1.0F, color,
                    fx + c1 * in, fy, fz + s1 * in, 0.0F, color);
        }
    }

    /** North (-Z) at 0, then clockwise seen from above (towards +X). */
    private static double angle(float fraction) {
        return -Math.PI / 2.0 + fraction * Math.PI * 2.0;
    }

    /** A band from A to B turned to face the camera along its length; each end has its own strength. */
    void streak(double ax, double ay, double az, double bx, double by, double bz, float half, int rgb, float strengthA,
            float strengthB) {
        if (glowPass || half <= 0.0F || (strengthA <= 0.0F && strengthB <= 0.0F)) {
            return;
        }
        Vector3f dir = new Vector3f((float) (bx - ax), (float) (by - ay), (float) (bz - az));
        Vector3f mid = new Vector3f((float) (ax + bx) / 2.0F, (float) (ay + by) / 2.0F, (float) (az + bz) / 2.0F);
        Vector3f side = dir.cross(mid, new Vector3f());
        if (side.lengthSquared() < 1.0E-8F) {
            return;
        }
        side.normalize(half);
        int ca = lit(rgb, strengthA), cb = lit(rgb, strengthB);
        quad((float) ax - side.x, (float) ay - side.y, (float) az - side.z, 0.0F, ca,
                (float) ax + side.x, (float) ay + side.y, (float) az + side.z, 1.0F, ca,
                (float) bx + side.x, (float) by + side.y, (float) bz + side.z, 1.0F, cb,
                (float) bx - side.x, (float) by - side.y, (float) bz - side.z, 0.0F, cb);
    }

    /** A round point of light facing the camera; {@code size} is its half width. */
    void spark(double x, double y, double z, float size, int rgb, float strength) {
        if (!glowPass || size <= 0.0F || strength <= 0.0F) {
            return;
        }
        Vector3f right = cameraRotation.transform(new Vector3f(size, 0.0F, 0.0F));
        Vector3f up = cameraRotation.transform(new Vector3f(0.0F, size, 0.0F));
        int color = lit(rgb, strength);
        float cx = (float) x, cy = (float) y, cz = (float) z;
        vertex(cx - right.x - up.x, cy - right.y - up.y, cz - right.z - up.z, 0.0F, 1.0F, color);
        vertex(cx + right.x - up.x, cy + right.y - up.y, cz + right.z - up.z, 1.0F, 1.0F, color);
        vertex(cx + right.x + up.x, cy + right.y + up.y, cz + right.z + up.z, 1.0F, 0.0F, color);
        vertex(cx - right.x + up.x, cy - right.y + up.y, cz - right.z + up.z, 0.0F, 0.0F, color);
        vertex(cx - right.x - up.x, cy - right.y - up.y, cz - right.z - up.z, 0.0F, 1.0F, color);
        vertex(cx - right.x + up.x, cy - right.y + up.y, cz - right.z + up.z, 0.0F, 0.0F, color);
        vertex(cx + right.x + up.x, cy + right.y + up.y, cz + right.z + up.z, 1.0F, 0.0F, color);
        vertex(cx + right.x - up.x, cy + right.y - up.y, cz + right.z - up.z, 1.0F, 1.0F, color);
    }

    /** One quad in both windings; v is constant, the band texture only varies across u. */
    private void quad(float x0, float y0, float z0, float u0, int c0, float x1, float y1, float z1, float u1, int c1,
            float x2, float y2, float z2, float u2, int c2, float x3, float y3, float z3, float u3, int c3) {
        vertex(x0, y0, z0, u0, 0.5F, c0);
        vertex(x1, y1, z1, u1, 0.5F, c1);
        vertex(x2, y2, z2, u2, 0.5F, c2);
        vertex(x3, y3, z3, u3, 0.5F, c3);
        vertex(x0, y0, z0, u0, 0.5F, c0);
        vertex(x3, y3, z3, u3, 0.5F, c3);
        vertex(x2, y2, z2, u2, 0.5F, c2);
        vertex(x1, y1, z1, u1, 0.5F, c1);
    }

    private void vertex(float x, float y, float z, float u, float v, int argb) {
        buffer.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
