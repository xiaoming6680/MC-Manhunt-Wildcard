package com.xiaoming.hunterwildcard.client.console;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The console's one-shot effects: impact rings, falling shards, cause-to-effect drop lines, tokens jumping along an
 * arc and the scan line of applying rules. Each effect is queued with its start time, drawn frame by frame by
 * {@link #draw} and dropped once it has run its course (at once with reduced motion). Pages reach these through the
 * {@code fx*}, {@code heartBurst}, {@code clearFx} and {@code drawFx} methods of {@link ConsoleScreen}; the new-player
 * tutorial ({@code client.intro}) keeps its own instance.
 */
public final class ConsoleFx {
    /** One queued effect; which fields are used depends on {@link #type}. */
    private static final class Fx {
        String type;
        long at;
        int x;
        int y;
        int w;
        int h;
        int x1;
        int y1;
        float vx;
        float vy;
        int size;
        int color;
        int arc;
        Runnable onLand;
    }

    private final List<Fx> fx = new ArrayList<>();

    private Fx add(String type, long delayMs) {
        Fx e = new Fx();
        e.type = type;
        e.at = Ui.now() + delayMs;
        fx.add(e);
        return e;
    }

    public void ring(int x, int y, int w, int h, int color, long delayMs) {
        Fx e = add("ring", delayMs);
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
        e.color = color;
    }

    public void shard(int x, int y, float vx, float vy, int size, int color, long delayMs) {
        Fx e = add("shard", delayMs);
        e.x = x;
        e.y = y;
        e.vx = vx;
        e.vy = vy;
        e.size = size;
        e.color = color;
    }

    public void drop(int x, int y0, int y1, int color, long delayMs) {
        Fx e = add("drop", delayMs);
        e.x = x;
        e.y = y0;
        e.y1 = y1;
        e.color = color;
    }

    public void token(int x0, int y0, int x1, int y1, int arc, int color, Runnable onLand) {
        Fx e = add("token", 0);
        e.x = x0;
        e.y = y0;
        e.x1 = x1;
        e.y1 = y1;
        e.arc = arc;
        e.color = color;
        e.onLand = onLand;
    }

    public void scan(int x0, int x1, int y0, int y1) {
        Fx e = add("scan", 0);
        e.x = x0;
        e.w = x1;
        e.y = y0;
        e.y1 = y1;
    }

    /** A heart breaking into six shards. */
    public void heartBurst(int cx, int cy, long delayMs) {
        float[][] v = {{-1.2F, -2.2F}, {1.1F, -2.4F}, {-2F, -0.8F}, {2.1F, -1F}, {-0.6F, -1.4F}, {0.7F, -1.6F}};
        for (int j = 0; j < v.length; j++) {
            shard(cx - 1 + (j % 3) * 2, cy - 1 + (j > 2 ? 2 : 0), v[j][0], v[j][1], j < 2 ? 3 : 2, Ui.HEART, delayMs);
        }
    }

    public void clear() {
        fx.clear();
    }

    /**
     * Draws every effect that has started, newest first, and drops the finished ones. Tokens that have landed run
     * their callback after the whole list is drawn, so a callback may queue new effects.
     */
    public void draw(GuiGraphicsExtractor g) {
        List<Runnable> landed = new ArrayList<>();
        for (int i = fx.size() - 1; i >= 0; i--) {
            Fx e = fx.get(i);
            long d = Ui.now() - e.at;
            if (d < 0) {
                continue;
            }
            float f = d / Ui.FRAME_MS;
            boolean over = switch (e.type) {
                case "ring" -> drawRing(g, e, f);
                case "shard" -> drawShard(g, e, f);
                case "drop" -> drawDrop(g, e, f);
                case "token" -> drawToken(g, e, f);
                case "scan" -> drawScan(g, e, f);
                default -> true;
            };
            if (over) {
                fx.remove(i);
                // Only tokens carry a landing callback.
                if (e.onLand != null) {
                    landed.add(e.onLand);
                }
            }
        }
        landed.forEach(Runnable::run);
    }

    /** Impact frame: four frames growing outwards, one step per frame. Returns true once finished (nothing drawn). */
    private static boolean drawRing(GuiGraphicsExtractor g, Fx e, float f) {
        if (f > 4 || Ui.reduce()) {
            return true;
        }
        int k = (int) f;
        int grow = 1 + k * 2;
        Ui.frame(g, e.x - grow, e.y - grow, e.w + grow * 2, e.h + grow * 2, Ui.alpha(e.color, 1 - k * 0.24F));
        return false;
    }

    /** A falling shard with gravity, fading over sixteen frames. */
    private static boolean drawShard(GuiGraphicsExtractor g, Fx e, float f) {
        if (f > 16 || Ui.reduce()) {
            return true;
        }
        int x = Math.round(e.x + e.vx * f);
        int y = Math.round(e.y + e.vy * f + 0.16F * f * f);
        Ui.fill(g, x, y, x + e.size, y + e.size, Ui.alpha(e.color, Math.max(0, 1 - f / 16)));
        return false;
    }

    /** Cause-to-effect line: reaches down in two frames, withdraws in three. */
    private static boolean drawDrop(GuiGraphicsExtractor g, Fx e, float f) {
        if (f > 5 || Ui.reduce()) {
            return true;
        }
        int k = (int) f;
        float y1 = k == 0 ? e.y + (e.y1 - e.y) / 2.0F : e.y1;
        float y0 = k < 3 ? e.y : e.y + (e.y1 - e.y) * (k - 2) / 3.0F;
        Ui.fill(g, e.x, Math.round(y0), e.x + 1, Math.round(y1), e.color);
        return false;
    }

    /** A token jumping along an arc, fast then slow, with two trailing frames; lands after ten frames. */
    private static boolean drawToken(GuiGraphicsExtractor g, Fx e, float f) {
        if (f >= 10 || Ui.reduce()) {
            return true;
        }
        for (int trail = 2; trail >= 0; trail--) {
            double p = Math.max(0, 1 - Math.pow(0.66, Math.max(0, f - trail)));
            double a = Math.sin(Math.min(1, p) * Math.PI) * e.arc;
            int x = (int) Math.round(e.x + (e.x1 - e.x) * p);
            int y = (int) Math.round(e.y + (e.y1 - e.y) * p - a);
            int s = trail == 0 ? 4 : 2;
            Ui.fill(g, x - s / 2, y - s / 2, x + s / 2, y + s / 2,
                    trail == 0 ? e.color : Ui.alpha(e.color, 0.45F - trail * 0.15F));
        }
        return false;
    }

    /** A bright line sweeping from {@code y} to {@code y1} between {@code x} and {@code w}. */
    private static boolean drawScan(GuiGraphicsExtractor g, Fx e, float f) {
        if (f > 9 || Ui.reduce()) {
            return true;
        }
        int y = (int) Math.round(e.y + (e.y1 - e.y) * (1 - Math.pow(0.62, f)));
        Ui.fill(g, e.x, y, e.w, y + 1, Ui.PAPER);
        Ui.fill(g, e.x, y - 3, e.w, y, Ui.alpha(Ui.LIME, 0.35F));
        return false;
    }
}
