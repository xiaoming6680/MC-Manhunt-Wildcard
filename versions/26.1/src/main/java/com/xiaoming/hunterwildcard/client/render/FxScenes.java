package com.xiaoming.hunterwildcard.client.render;

import com.xiaoming.hunterwildcard.network.FxBurstPayload;

/**
 * The timelines of the world effects, in ticks, drawn with {@link FxDraw} at positions relative to the camera.
 *
 * <p>Teleports share one language in the colour of the player's side: where someone leaves, the light collapses
 * inwards and up; where they arrive, it bursts outwards from the ground. A short blink in the same dimension also
 * leaves a streak from one end to the other, and the arrival waits for the streak's head to get there.</p>
 */
final class FxScenes {
    /** A streak longer than this would cross half the view: only the two ends are drawn. */
    private static final double STREAK_RANGE = 64.0;
    private static final int HEART = 0xE0242A;
    private static final int EMBER = 0xFF6A3D;
    private static final int FUSE = 0xE0242A;
    /** Last Stand's heartbeat: 16 ticks a beat is 75 beats a minute. */
    private static final float BEAT_TICKS = 16.0F;

    private FxScenes() {
    }

    /** How long a burst lasts, in ticks, including the arrival's wait for the streak. */
    static int duration(FxBurstPayload fx) {
        return switch (fx.style()) {
            case FxBurstPayload.STEP -> fx.arrive() ? arrivalDelay(fx) + 9 : 8;
            case FxBurstPayload.SHIFT -> fx.arrive() ? arrivalDelay(fx) + 16 : 16;
            default -> fx.arrive() ? 18 : 14;
        };
    }

    /** Ticks an arrival waits for the streak's head; none when there is no streak. */
    private static int arrivalDelay(FxBurstPayload fx) {
        if (!hasStreak(fx)) {
            return 0;
        }
        return fx.style() == FxBurstPayload.STEP ? 2 : 4;
    }

    private static boolean hasStreak(FxBurstPayload fx) {
        return fx.style() != FxBurstPayload.DROP && fx.link() != null
                && fx.link().distanceToSqr(fx.at()) <= STREAK_RANGE * STREAK_RANGE;
    }

    /**
     * One end of a teleport, {@code t} ticks after it was received; {@code (x, y, z)} is the player's feet and
     * {@code (lx, ly, lz)} the feet at the other end (used only when the burst has a streak).
     */
    static void burst(FxDraw d, FxBurstPayload fx, float t, int seed, double x, double y, double z, double lx, double ly,
            double lz) {
        int c = fx.color();
        int core = FxDraw.whiter(c);
        if (!fx.arrive()) {
            if (hasStreak(fx)) {
                comet(d, fx.style() == FxBurstPayload.STEP ? 3.0F : 5.0F, t, x, y + 1.0, z, lx, ly + 1.0, lz, c, core,
                        fx.style() == FxBurstPayload.STEP ? 0.12F : 0.15F);
            }
            switch (fx.style()) {
                case FxBurstPayload.STEP -> stepOut(d, t / 8.0F, x, y, z, c, core);
                case FxBurstPayload.SHIFT -> shiftOut(d, t / 16.0F, seed, x, y, z, c, core);
                default -> dropOut(d, t / 14.0F, seed, x, y, z, c, core);
            }
            return;
        }
        float local = t - arrivalDelay(fx);
        if (local < 0.0F) {
            return;
        }
        switch (fx.style()) {
            case FxBurstPayload.STEP -> stepIn(d, local / 9.0F, x, y, z, c, core);
            case FxBurstPayload.SHIFT -> shiftIn(d, local / 16.0F, seed, x, y, z, c, core);
            default -> dropIn(d, local / 18.0F, seed, x, y, z, c, core);
        }
    }

    /** A drop away: a pillar of light that narrows and shoots up, a ring pulled in, sparks flung upwards. */
    private static void dropOut(FxDraw d, float p, int seed, double x, double y, double z, int c, int core) {
        float fade = 1.0F - p;
        float half = 0.6F * fade * fade;
        float height = 2.4F + 5.0F * out(p);
        d.column(x, y, z, half, height, c, fade);
        d.column(x, y, z, half * 0.35F, height, core, fade);
        if (p < 0.6F) {
            float q = p / 0.6F;
            d.ring(x, y + 0.04, z, 0.1F + 1.5F * (1.0F - out(q)), 0.35F, c, 1.0F - q);
        }
        for (int i = 0; i < 10; i++) {
            double a = rand(seed, i) * Math.PI * 2.0;
            float r = 0.45F * fade * rand(seed, i + 20);
            double sy = y + 0.2 + (3.5 + 2.0 * rand(seed, i + 40)) * out(p);
            d.spark(x + Math.cos(a) * r, sy, z + Math.sin(a) * r, 0.14F * fade, i % 3 == 0 ? core : c, fade);
        }
    }

    /** A drop in: a flash of light from the ground up, a shock ring and a smaller echo, sparks thrown out low. */
    private static void dropIn(FxDraw d, float p, int seed, double x, double y, double z, int c, int core) {
        float fade = 1.0F - p;
        if (p < 0.5F) {
            float q = p / 0.5F;
            float half = 0.7F * (1.0F - out(q));
            d.column(x, y, z, half, 3.6F - p, c, 1.0F - q);
            d.column(x, y, z, half * 0.35F, 3.6F - p, core, 1.0F - q);
        }
        d.ring(x, y + 0.04, z, 0.3F + 2.9F * out(p), 0.1F + 0.5F * fade, c, (float) Math.pow(fade, 1.5));
        if (p > 0.15F) {
            float q = (p - 0.15F) / 0.85F;
            d.ring(x, y + 0.05, z, 0.2F + 1.8F * out(q), 0.25F, core, 0.6F * (1.0F - q));
        }
        for (int i = 0; i < 12; i++) {
            double a = (i + rand(seed, i)) * Math.PI * 2.0 / 12.0;
            float r = 0.3F + (1.5F + rand(seed, i + 20)) * out(p);
            double sy = y + 0.1 + 0.7 * Math.sin(Math.PI * p) * rand(seed, i + 40);
            d.spark(x + Math.cos(a) * r, sy, z + Math.sin(a) * r, 0.12F * fade, i % 3 == 0 ? core : c, fade);
        }
    }

    /** A blink away: a slit of light that snaps shut and a small ring pulled in. */
    private static void stepOut(FxDraw d, float p, double x, double y, double z, int c, int core) {
        float fade = 1.0F - p;
        float half = 0.45F * (1.0F - out(p));
        d.column(x, y, z, half, 2.0F, c, fade);
        d.column(x, y, z, half * 0.3F, 2.0F, core, fade);
        d.ring(x, y + 0.04, z, 0.9F * (1.0F - out(p)), 0.2F, c, fade);
    }

    /** A blink in: a slit that opens and closes and a small ring pushed out. */
    private static void stepIn(FxDraw d, float p, double x, double y, double z, int c, int core) {
        float half = 0.42F * (float) Math.sin(Math.PI * Math.min(1.0F, p / 0.7F));
        float strength = 1.0F - 0.6F * p;
        d.column(x, y, z, half, 2.0F, c, strength);
        d.column(x, y, z, half * 0.3F, 2.0F, core, strength);
        d.ring(x, y + 0.04, z, 0.2F + 1.1F * out(p), 0.2F, c, 1.0F - p);
    }

    /** Space Shift away: a wide ring pulled in, motes spiralling into a narrowing column. */
    private static void shiftOut(FxDraw d, float p, int seed, double x, double y, double z, int c, int core) {
        float fade = 1.0F - p;
        float half = 0.5F * (float) Math.pow(fade, 1.5);
        d.column(x, y, z, half, 2.6F, c, fade);
        d.column(x, y, z, half * 0.3F, 2.6F, core, fade);
        if (p < 0.7F) {
            float q = p / 0.7F;
            d.ring(x, y + 0.04, z, 0.1F + 1.7F * (1.0F - out(q)), 0.3F, c, 1.0F - q);
        }
        spiral(d, seed, x, y, z, 1.3F * fade, p * 6.0F, c, core, fade);
    }

    /** Space Shift in: a column that fades, a ring pushed out, motes spiralling outwards. */
    private static void shiftIn(FxDraw d, float p, int seed, double x, double y, double z, int c, int core) {
        float fade = 1.0F - p;
        float half = 0.5F * (float) Math.pow(fade, 1.2);
        d.column(x, y, z, half, 2.6F, c, fade);
        d.column(x, y, z, half * 0.3F, 2.6F, core, fade);
        d.ring(x, y + 0.04, z, 0.2F + 1.8F * out(p), 0.3F, c, fade);
        spiral(d, seed, x, y, z, 0.2F + 1.2F * out(p), -p * 6.0F, c, core, fade);
    }

    private static void spiral(FxDraw d, int seed, double x, double y, double z, float radius, float turn, int c, int core,
            float strength) {
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0 + turn;
            double sy = y + 0.2 + 2.0 * rand(seed, i);
            d.spark(x + Math.cos(a) * radius, sy, z + Math.sin(a) * radius, 0.11F, i % 2 == 0 ? core : c, strength);
        }
    }

    /**
     * A streak from A to B: its bright head reaches B in {@code travel} ticks, its tail follows and the whole
     * streak fades out.
     */
    private static void comet(FxDraw d, float travel, float t, double ax, double ay, double az, double bx, double by,
            double bz, int c, int core, float half) {
        float head = out(Math.min(1.0F, t / travel));
        float tail = Math.clamp((t - travel * 0.5F) / (travel * 1.7F), 0.0F, 1.0F);
        if (tail >= head) {
            return;
        }
        float fade = 1.0F - Math.clamp((t - travel) / (travel * 1.5F), 0.0F, 1.0F);
        double hx = ax + (bx - ax) * head, hy = ay + (by - ay) * head, hz = az + (bz - az) * head;
        double tx = ax + (bx - ax) * tail, ty = ay + (by - ay) * tail, tz = az + (bz - az) * tail;
        d.streak(tx, ty, tz, hx, hy, hz, half, c, 0.0F, fade);
        d.streak(tx, ty, tz, hx, hy, hz, half * 0.35F, core, 0.0F, fade);
        d.spark(hx, hy, hz, 0.22F, core, fade);
    }

    /**
     * A thrown item about to explode: a ring on the ground whose arc runs down with the fuse, a short beacon over it,
     * and the blast ring showing how far the explosion reaches. Every beep flashes the beacon and the blast ring, and
     * both brighten as the fuse burns.
     *
     * @param fuse  fuse left, 1 when thrown and 0 when it explodes
     * @param flash 1 on a beep, falling to 0 before the next
     */
    static void bomb(FxDraw d, double x, double y, double z, float fuse, float flash, float blastRadius) {
        float burnt = 1.0F - fuse;
        d.ring(x, y + 0.03, z, 0.55F, 0.16F, FUSE, 0.3F);
        d.arc(x, y + 0.035, z, 0.55F, 0.2F, FUSE, 1.0F, burnt, fuse);
        d.ring(x, y + 0.03, z, blastRadius, 0.2F, FUSE, 0.3F + 0.25F * burnt + 0.45F * flash);
        d.column(x, y, z, 0.22F + 0.1F * flash, 1.6F, FUSE, 0.35F + 0.25F * burnt + 0.4F * flash);
        d.spark(x, y + 0.3, z, 0.35F + 0.2F * flash, FUSE, 0.5F + 0.5F * flash);
        d.spark(x, y + 0.3, z, 0.15F + 0.1F * flash, FxDraw.whiter(FUSE), 0.3F + 0.7F * flash);
    }

    /**
     * Last Stand: a heartbeat in the floor ring and a ripple on every beat; with {@code body}, a faint red aura and
     * embers rising round the player (left out for the player's own first-person view).
     */
    static void rage(FxDraw d, double x, double y, double z, float now, int seed, boolean body) {
        float phase = (now + (seed & 15)) % BEAT_TICKS;
        float pulse = beat(phase) + beat(phase - BEAT_TICKS) + beat(phase + BEAT_TICKS);
        d.ring(x, y + 0.03, z, 0.6F + 0.12F * pulse, 0.18F, HEART, 0.35F + 0.65F * pulse);
        if (phase < 10.0F) {
            float q = phase / 10.0F;
            d.ring(x, y + 0.035, z, 0.6F + 1.2F * out(q), 0.14F, HEART, 0.5F * (1.0F - q));
        }
        if (!body) {
            return;
        }
        d.column(x, y, z, 0.6F, 2.4F, HEART, 0.2F + 0.3F * pulse);
        for (int i = 0; i < 8; i++) {
            float q = ((now + i * 3.0F + rand(seed, i) * 24.0F) % 24.0F) / 24.0F;
            double a = rand(seed, i + 10) * Math.PI * 2.0 + q * 1.5;
            float r = 0.35F + 0.2F * rand(seed, i + 20);
            d.spark(x + Math.cos(a) * r, y + 0.1 + 2.2 * q, z + Math.sin(a) * r, 0.09F * (1.0F - q * 0.5F), EMBER,
                    (float) Math.sin(Math.PI * q));
        }
    }

    /** A double beat: the strong first sound and a weaker second one 3.6 ticks later. */
    private static float beat(float phase) {
        double a = phase / 1.2, b = (phase - 3.6) / 1.2;
        return (float) (Math.exp(-a * a) + 0.6 * Math.exp(-b * b));
    }

    /** Fast then slow. */
    private static float out(float p) {
        float q = 1.0F - Math.clamp(p, 0.0F, 1.0F);
        return 1.0F - q * q * q;
    }

    /** A fixed pseudo-random number in [0, 1) for {@code seed} and {@code i}, the same every frame. */
    static float rand(int seed, int i) {
        int h = seed * 0x9E3779B9 + i * 0x85EBCA6B;
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return (h >>> 8) / (float) (1 << 24);
    }
}
