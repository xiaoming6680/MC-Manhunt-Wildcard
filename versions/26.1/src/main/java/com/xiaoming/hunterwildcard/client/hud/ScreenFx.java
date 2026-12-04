package com.xiaoming.hunterwildcard.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.Ui;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Post-processing over the world for the Space Shift swap, the kill flash, the hit of a wildcard's face and the heavy
 * turning points of the round (post_effect/screen_fx.json and
 * shaders/post/screen_fx.fsh). It runs right after the world is drawn, so the HUD on top stays sharp and still, and
 * only while one of them is playing. The uniforms of a post chain are fixed when it loads, so this frame's strengths go
 * into a 4x1 texture ({@link #PIXELS}) the chain reads as "hunterwildcard:screen_fx", which the game looks up as
 * textures/effect/screen_fx.png; it is registered here before the chain loads, so there is no such file.
 */
public final class ScreenFx {
    public static final int WARP = 0;
    public static final int RING = 1;
    public static final int RING_AMOUNT = 2;
    public static final int PUNCH = 3;
    public static final int TINT = 4;
    public static final int EDGES = 5;
    /** Signed, -1..1 of the largest shake. */
    public static final int SHAKE_X = 6;
    public static final int SHAKE_Y = 7;
    public static final int WHITE = 8;
    public static final int DARK = 9;
    /** Red and blue channels swapped (0..1): the sides trade colours for a moment. */
    public static final int SWAP_RB = 10;

    private static final Identifier CHAIN = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "screen_fx");
    private static final Identifier PARAMS = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "textures/effect/screen_fx.png");
    /** Below one step of the 8-bit texture. */
    private static final float OFF = 0.5F / 255.0F;

    private static final float[] VALUES = new float[11];
    /** Pixels of the texture; the same as "width" of the Params input in screen_fx.json. */
    private static final int PIXELS = 4;
    private static DynamicTexture params;

    private ScreenFx() {
    }

    /** The strengths at {@code now}, indexed by the constants above, as {@link #apply} would write them; for the tests. */
    public static float[] at(long now) {
        float[] values = new float[VALUES.length];
        fill(now, values);
        return values;
    }

    /** Loads the chain ahead of the first effect, so the first swap or kill of a session does not stall on it. */
    public static void warm(Minecraft minecraft) {
        texture(minecraft);
        minecraft.getShaderManager().getPostChain(CHAIN, LevelTargetBundle.MAIN_TARGETS);
    }

    /**
     * Called right after the world is drawn, before the HUD. {@link PostChain#process} is marked deprecated, but it is
     * what GameRenderer itself calls for the vanilla post effect at this point.
     */
    @SuppressWarnings("deprecation")
    public static void apply(Minecraft minecraft, GraphicsResourceAllocator pool) {
        fill(Ui.now(), VALUES);
        if (!active()) {
            return;
        }
        NativeImage pixels = texture(minecraft).getPixels();
        pixels.setPixel(0, 0, argb(VALUES[WARP], VALUES[RING], VALUES[RING_AMOUNT]));
        pixels.setPixel(1, 0, argb(VALUES[PUNCH], VALUES[TINT], VALUES[EDGES]));
        pixels.setPixel(2, 0, argb(0.5F + 0.5F * VALUES[SHAKE_X], 0.5F + 0.5F * VALUES[SHAKE_Y], VALUES[WHITE]));
        pixels.setPixel(3, 0, argb(VALUES[DARK], VALUES[SWAP_RB], 0.0F));
        params.upload();
        PostChain chain = minecraft.getShaderManager().getPostChain(CHAIN, LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) {
            chain.process(minecraft.getMainRenderTarget(), pool);
        }
    }

    private static void fill(long now, float[] values) {
        Arrays.fill(values, 0.0F);
        SwapCross.fx(now, values);
        KillFlash.fx(now, values);
        WildcardDrawOverlay.fx(now, values);
        MomentBanner.fx(now, values);
    }

    /** Halves every {@code halfMs} milliseconds: 1 at the start. */
    static float pulse(long ms, double halfMs) {
        return ms < 0 ? 0.0F : (float) Math.pow(0.5, ms / halfMs);
    }

    /**
     * Brightness of a lightning-like flash {@code ms} after it struck: full on the first frame, then it falls off over
     * some 40 ms with a faint tail, and a weaker restrike follows at {@code restrikeMs}, so the light flickers once.
     */
    static float strike(long ms, long restrikeMs, double restrike) {
        double v = Ui.first(ms) ? 1.0 : Math.exp(-ms / 40.0) + 0.08 * Math.exp(-ms / 250.0);
        if (ms >= restrikeMs) {
            v += restrike * Math.exp(-(ms - restrikeMs) / 35.0);
        }
        return (float) Math.min(1.0, v);
    }

    /** How much darker the view is {@code ms} after a strike: deepest some 50 ms in, gone after about 300 ms. */
    static float afterDark(long ms) {
        return (float) (0.4 * (1.0 - Math.exp(-ms / 30.0)) * Math.exp(-ms / 110.0));
    }

    /** A new random shake offset (-1..1) every sixtieth of a second, the same for the same moment. */
    static float shake(long ms, int axis) {
        long step = (long) (ms / Ui.FRAME_MS);
        double h = Math.sin(step * 12.9898 + axis * 78.233) * 43758.5453;
        return (float) ((h - Math.floor(h)) * 2.0 - 1.0);
    }

    private static boolean active() {
        for (float value : VALUES) {
            if (Math.abs(value) > OFF) {
                return true;
            }
        }
        return false;
    }

    private static DynamicTexture texture(Minecraft minecraft) {
        if (params == null) {
            params = new DynamicTexture(() -> "hunterwildcard screen effects", PIXELS, 1, false);
            minecraft.getTextureManager().register(PARAMS, params);
        }
        return params;
    }

    private static int argb(float r, float g, float b) {
        return 0xFF000000 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value) {
        return Math.round(Math.clamp(value, 0.0F, 1.0F) * 255.0F);
    }
}
