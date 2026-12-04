package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Meters of the wildcards that leave each player something to count, stacked under the current wildcard card below
 * the weapon heat ({@link EffectPanels}): Last Stand's lethal band, the one-blow kills left on the Stay Away! sword,
 * Shadow Step's blinks with the time to the next one, Sneak Freeze's freeze and cooldown, and the countdowns that
 * used to tick in the action bar (World Tilt, Space Shift, the Backrooms reveal, the airdrop). The server sends a meter
 * when it changes and once a second; the timers run on here in between.
 *
 * <p>A meter opens from the card's left edge in three steps and folds back the same way, and its outline is paper for
 * the first frame it stands open. A change marks what it concerns in paper for one frame; a loss also turns the lost
 * cells magenta for a moment and shakes the meter. A spent sword and a freeze that is ready again stay for
 * {@link #LINGER_MS} and then fold. Nothing here flashes the whole screen.</p>
 */
public final class CardMeters {
    /** Height of one meter, and the gap to the next one. */
    static final int HEIGHT = 22;
    static final int GAP = 4;
    private static final long LINGER_MS = 1200L;
    private static final long LOSS_MS = 180L;
    /** The last second of a freeze turns the bar magenta: it is about to end by itself. */
    private static final long FREEZE_WARN_MS = 1000L;
    private static final long FAR_PAST = -100_000L;
    /** The supply drops' gold: the Stay Away! sword is a golden one. */
    private static final int GOLD = 0xFFFFC832;
    /** A countdown running out turns magenta for its last seconds, as long as the server beeps for them. */
    private static final long COUNTDOWN_WARN_MS = 5000L;
    private static final long SPACE_SHIFT_WARN_MS = 3000L;
    /** A countdown that starts over (Space Shift) jumps back by more than this, and is marked like a change. */
    private static final long RESTART_MS = 1500L;
    /** The countdown meters and the phases each one shows ({@link HunterWildcardPackets#COUNTDOWN_NEXT} and on). */
    private static final Map<String, int[]> COUNTDOWNS = Map.of(
            WildcardIds.WORLD_TILT, new int[] {HunterWildcardPackets.COUNTDOWN_NEXT},
            WildcardIds.SPACE_SHIFT, new int[] {HunterWildcardPackets.COUNTDOWN_NEXT},
            WildcardIds.BACKROOMS, new int[] {HunterWildcardPackets.COUNTDOWN_NEXT, HunterWildcardPackets.COUNTDOWN_ACTIVE},
            WildcardIds.AIRDROP, new int[] {HunterWildcardPackets.COUNTDOWN_NEXT, HunterWildcardPackets.COUNTDOWN_INCOMING});
    private static final float[] OPEN = {0.3F, 0.7F, 1.0F};
    private static final float[] FOLD = {0.7F, 0.3F, 0.0F};

    /** In drawing order, top to bottom. */
    private static final Map<String, Meter> METERS = new LinkedHashMap<>();

    static {
        for (String card : new String[] {WildcardIds.BLOOD_RAGE, WildcardIds.STAY_AWAY, WildcardIds.SHADOW_STEP, WildcardIds.SNEAK_FREEZE,
                WildcardIds.WORLD_TILT, WildcardIds.SPACE_SHIFT, WildcardIds.BACKROOMS, WildcardIds.AIRDROP}) {
            METERS.put(card, new Meter());
        }
    }

    private CardMeters() {
    }

    private static final class Meter {
        boolean visible;
        int value;
        int previous;
        int max = 1;
        /** {@link Ui#now()} time the timer runs out; 0 without one. */
        long timerEnd;
        long timerTotal = 1L;
        long shownAt = FAR_PAST;
        long hiddenAt = FAR_PAST;
        long changedAt = FAR_PAST;
        long foldAt = Long.MAX_VALUE;
    }

    /** Card meter packet; a card this client has no meter for is ignored. */
    public static void set(String card, int value, int max, int timerTicks, int timerTotalTicks, boolean visible) {
        Meter m = METERS.get(card);
        if (m == null) {
            return;
        }
        long now = Ui.now();
        settle(m, now);
        boolean wasVisible = m.visible;
        boolean quiet = quiet(card, value);
        if (!visible || quiet && !m.visible) {
            if (m.visible) {
                m.visible = false;
                m.hiddenAt = now;
            }
        } else if (!m.visible) {
            m.visible = true;
            m.shownAt = now;
            m.changedAt = FAR_PAST;
            m.foldAt = Long.MAX_VALUE;
        } else if (value != m.value) {
            m.previous = m.value;
            m.changedAt = now;
            m.foldAt = quiet ? now + LINGER_MS : Long.MAX_VALUE;
        }
        long timerEnd = timerTicks > 0 ? now + timerTicks * 50L : 0L;
        if (wasVisible && m.visible && COUNTDOWNS.containsKey(card) && value == m.value && timerEnd > m.timerEnd + RESTART_MS) {
            m.previous = m.value;
            m.changedAt = now;
        }
        m.value = value;
        m.max = Math.max(1, max);
        m.timerEnd = timerEnd;
        m.timerTotal = Math.max(1, timerTotalTicks) * 50L;
    }

    /** Shows a meter as it is {@code sinceShownMs} after it opened and {@code sinceChangeMs} after its last change: for screenshots. */
    public static void seek(String card, long sinceShownMs, long sinceChangeMs) {
        Meter m = METERS.get(card);
        if (m != null) {
            long now = Ui.now();
            m.shownAt = now - sinceShownMs;
            m.changedAt = now - sinceChangeMs;
        }
    }

    /** The value a meter shows, or -1 while it is folded: for the tests. */
    public static int shown(String card) {
        Meter m = METERS.get(card);
        if (m == null) {
            return -1;
        }
        settle(m, Ui.now());
        return m.visible ? m.value : -1;
    }

    static void reset() {
        METERS.replaceAll((card, meter) -> new Meter());
    }

    /**
     * Draws the meters from {@code x0}, at least {@code width} wide, the plate of the first one at {@code top};
     * returns where the next element's plate goes.
     */
    static int render(HudFrame f, int x0, int top, int width) {
        for (Map.Entry<String, Meter> entry : METERS.entrySet()) {
            Meter m = entry.getValue();
            settle(m, f.now);
            float open = m.visible ? Ui.steps(f.now - m.shownAt, 1, OPEN) : Ui.steps(f.now - m.hiddenAt, 1, FOLD);
            if (open <= 0.0F) {
                continue;
            }
            draw(f, entry.getKey(), m, x0, top, width, open);
            top += HEIGHT + GAP;
        }
        return top;
    }

    /** A spent sword and a ready freeze: shown for a moment after the change, never opened for. */
    private static boolean quiet(String card, int value) {
        return WildcardIds.STAY_AWAY.equals(card) && value <= 0
                || WildcardIds.SNEAK_FREEZE.equals(card) && value == HunterWildcardPackets.FREEZE_READY;
    }

    private static void settle(Meter m, long now) {
        if (m.visible && now >= m.foldAt) {
            m.visible = false;
            m.hiddenAt = m.foldAt;
            m.foldAt = Long.MAX_VALUE;
        }
    }

    private static void draw(HudFrame f, String card, Meter m, int x0, int top, int width, float open) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        boolean band = WildcardIds.BLOOD_RAGE.equals(card);
        int w = Math.max(width - 10, labelWidth(font, card, m) + timerWidth(font, card));
        long sinceOpen = f.now - m.shownAt - (long) (2 * Ui.FRAME_MS);
        long sinceChange = f.now - m.changedAt;
        boolean lost = m.value < m.previous && sinceChange < LOSS_MS;
        int shake = lost ? Ui.shake(sinceChange) : band ? Ui.shake(sinceOpen) : 0;
        int x = x0 + 5 + shake;
        int y = top + 13;
        if (open < 1.0F) {
            // Opening or folding: only the plate, growing from or shrinking to the card's left edge.
            int pw = Math.max(2, Math.round((w + 10) * open));
            if (band) {
                Ui.slab(g, x0, top, pw, 15, Ui.MAG);
            } else {
                Ui.plate(g, x0, top, pw, HEIGHT, Ui.alpha(Ui.INK, 0.7F), 3);
            }
            return;
        }
        if (band) {
            lethalBand(f, x, y, w, sinceOpen);
            return;
        }
        Ui.plate(g, x - 5, y - 13, w + 10, HEIGHT, Ui.alpha(Ui.INK, 0.7F), 3);
        if (Ui.first(sinceOpen)) {
            Ui.frame(g, x - 5, y - 13, w + 10, HEIGHT, Ui.PAPER);
        }
        long left = m.timerEnd > 0 ? Math.max(0L, m.timerEnd - f.now) : 0L;
        String seconds = HudLayout.tr("hud2.meter.seconds", (left + 999) / 1000);
        switch (card) {
            case WildcardIds.SHADOW_STEP -> {
                boolean charging = m.value < m.max && m.timerEnd > 0;
                Ui.text(g, font, HudLayout.tr("hud2.meter.shadow_step", m.value, m.max), x, y - 10, m.value == 0 ? Ui.MAG : Ui.MUTED, false);
                if (charging) {
                    Ui.textRight(g, font, seconds, x + w, y - 10, Ui.MUTED, false);
                }
                float progress = charging ? 1.0F - left / (float) m.timerTotal : 0.0F;
                cells(f, m, x, y, w, Ui.LIME, progress, sinceChange, lost);
            }
            case WildcardIds.STAY_AWAY -> {
                String label = m.value > 0 ? HudLayout.tr("hud2.meter.stay_away", m.value, m.max) : HudLayout.tr("hud2.meter.stay_away.spent");
                Ui.text(g, font, label, x, y - 10, m.value > 0 ? Ui.MUTED : Ui.MAG, false);
                cells(f, m, x, y, w, GOLD, 0.0F, sinceChange, lost);
            }
            case WildcardIds.SNEAK_FREEZE -> freeze(f, m, x, y, w, left, seconds, sinceChange);
            default -> countdown(f, card, m, x, y, w, left, seconds, sinceChange);
        }
    }

    /**
     * A countdown: what comes next and the seconds left, over a bar that runs out towards the left. Its last seconds
     * turn the bar and the time magenta and mark each new second in paper for one frame; an effect running out and
     * something coming at the player are magenta throughout. A countdown that starts over marks the bar in paper.
     */
    private static void countdown(HudFrame f, String card, Meter m, int x, int y, int w, long left, String seconds, long sinceChange) {
        GuiGraphicsExtractor g = f.g;
        long warnMs = WildcardIds.SPACE_SHIFT.equals(card) ? SPACE_SHIFT_WARN_MS : COUNTDOWN_WARN_MS;
        boolean alarm = m.value != HunterWildcardPackets.COUNTDOWN_NEXT;
        boolean warn = alarm || left <= warnMs;
        boolean newSecond = left > 0 && left <= warnMs && Ui.first(Math.floorMod(-left, 1000L));
        Ui.text(g, f.font, HudLayout.tr(countdownKey(card, m.value)), x, y - 10, alarm ? Ui.MAG : Ui.MUTED, false);
        Ui.textRight(g, f.font, seconds, x + w, y - 10, newSecond ? Ui.PAPER : warn ? Ui.MAG : Ui.MUTED, false);
        float fill = Math.clamp(left / (float) m.timerTotal, 0.0F, 1.0F);
        Ui.fill(g, x, y, x + w, y + 5, Ui.alpha(Ui.PAPER, 0.16F));
        Ui.fill(g, x, y, x + Math.round(w * fill), y + 5, Ui.first(sinceChange) ? Ui.PAPER : warn ? Ui.MAG : Ui.LIME);
    }

    /** "hud2.meter.backrooms.active" and the like: the countdown's label for a phase. */
    private static String countdownKey(String card, int phase) {
        String name = switch (phase) {
            case HunterWildcardPackets.COUNTDOWN_ACTIVE -> "active";
            case HunterWildcardPackets.COUNTDOWN_INCOMING -> "incoming";
            default -> "next";
        };
        return "hud2.meter." + card + "." + name;
    }

    /** One slanted cell per count: filled, empty, or (Shadow Step) the next one filling up. */
    private static void cells(HudFrame f, Meter m, int x, int y, int w, int color, float progress, long sinceChange, boolean lost) {
        boolean gained = m.value > m.previous;
        boolean marked = Ui.first(sinceChange);
        for (int i = 0; i < m.max; i++) {
            int sx = x + i * w / m.max;
            int ex = x + (i + 1) * w / m.max - (i < m.max - 1 ? 2 : 0);
            // A slab five rows high leans two pixels to the right.
            int cw = ex - sx - 2;
            int c;
            if (i < m.value) {
                c = gained && i >= m.previous && marked ? Ui.PAPER : color;
            } else if (lost && i < m.previous) {
                c = marked ? Ui.PAPER : Ui.MAG;
            } else {
                c = Ui.alpha(Ui.PAPER, 0.16F);
            }
            Ui.slab(f.g, sx, y, cw, 5, c);
            // The cell just lost shows its loss first; it starts filling up again after that.
            if (i == m.value && progress > 0.0F && !(lost && i < m.previous)) {
                Ui.slab(f.g, sx, y, Math.round(cw * Math.min(1.0F, progress)), 5, Ui.alpha(color, 0.45F));
            }
        }
    }

    /** Frozen: the time left runs out from the right. Cooling down: the bar fills up. Ready: full, then folds. */
    private static void freeze(HudFrame f, Meter m, int x, int y, int w, long left, String seconds, long sinceChange) {
        GuiGraphicsExtractor g = f.g;
        float fill;
        int color;
        String label;
        int labelColor;
        if (m.value == HunterWildcardPackets.FREEZE_FROZEN) {
            fill = left / (float) m.timerTotal;
            color = left <= FREEZE_WARN_MS ? Ui.MAG : Ui.LIME;
            label = HudLayout.tr("hud2.meter.sneak_freeze.frozen");
            labelColor = Ui.LIME;
        } else if (m.value == HunterWildcardPackets.FREEZE_COOLING) {
            fill = 1.0F - left / (float) m.timerTotal;
            color = Ui.alpha(Ui.PAPER, 0.5F);
            label = HudLayout.tr("hud2.meter.sneak_freeze.cooling");
            labelColor = Ui.MUTED;
        } else {
            fill = 1.0F;
            color = Ui.LIME;
            label = HudLayout.tr("hud2.meter.sneak_freeze.ready");
            labelColor = Ui.LIME;
        }
        Ui.text(g, f.font, label, x, y - 10, labelColor, false);
        if (m.value != HunterWildcardPackets.FREEZE_READY) {
            Ui.textRight(g, f.font, seconds, x + w, y - 10, Ui.MUTED, false);
        }
        Ui.fill(g, x, y, x + w, y + 5, Ui.alpha(Ui.PAPER, 0.16F));
        Ui.fill(g, x, y, x + Math.round(w * Math.clamp(fill, 0.0F, 1.0F)), y + 5, Ui.first(sinceChange) ? Ui.PAPER : color);
    }

    /**
     * Last Stand: a magenta band, inverted (paper with magenta text) for its first open frame, which shakes in; a line
     * under it beats once a second, as the heartbeat heard when it began.
     */
    private static void lethalBand(HudFrame f, int x, int y, int w, long sinceOpen) {
        GuiGraphicsExtractor g = f.g;
        String text = HudLayout.tr("hud2.meter.blood_rage");
        boolean marked = Ui.first(sinceOpen);
        int bx = x - 5;
        int by = y - 13;
        int bw = w + 10;
        int bh = 15;
        Ui.slab(g, bx, by, bw, bh, marked ? Ui.PAPER : Ui.MAG);
        int ty = by + 4;
        Ui.text(g, f.font, text, Ui.slabCenterX(f.font, text, bx, by, bw, bh, ty, 1), ty, marked ? Ui.MAG : Ui.PAPER, false);
        boolean beat = !Ui.reduce() && Math.floorMod(sinceOpen, 1000L) < 150L;
        int lw = beat ? bw : bw / 3;
        Ui.fill(g, bx + bw / 2 - lw / 2, by + bh + 2, bx + bw / 2 + (lw + 1) / 2, by + bh + 3, Ui.MAG);
    }

    /** The widest label the meter can show, so it keeps its width while its text changes. */
    private static int labelWidth(Font font, String card, Meter m) {
        return switch (card) {
            case WildcardIds.BLOOD_RAGE -> font.width(HudLayout.tr("hud2.meter.blood_rage"));
            case WildcardIds.STAY_AWAY -> Math.max(font.width(HudLayout.tr("hud2.meter.stay_away", m.max, m.max)),
                    font.width(HudLayout.tr("hud2.meter.stay_away.spent")));
            case WildcardIds.SHADOW_STEP -> font.width(HudLayout.tr("hud2.meter.shadow_step", m.max, m.max));
            case WildcardIds.SNEAK_FREEZE -> Math.max(font.width(HudLayout.tr("hud2.meter.sneak_freeze.frozen")),
                    Math.max(font.width(HudLayout.tr("hud2.meter.sneak_freeze.cooling")), font.width(HudLayout.tr("hud2.meter.sneak_freeze.ready"))));
            default -> IntStream.of(COUNTDOWNS.get(card)).map(phase -> font.width(HudLayout.tr(countdownKey(card, phase)))).max().orElse(0);
        };
    }

    /**
     * Room for the time, and a gap before it, on the meters that show one: two digits, three for the countdowns (a
     * Space Shift interval can run past 99 seconds).
     */
    private static int timerWidth(Font font, String card) {
        if (COUNTDOWNS.containsKey(card)) {
            return 8 + font.width(HudLayout.tr("hud2.meter.seconds", 888));
        }
        if (!WildcardIds.SHADOW_STEP.equals(card) && !WildcardIds.SNEAK_FREEZE.equals(card)) {
            return 0;
        }
        return 8 + font.width(HudLayout.tr("hud2.meter.seconds", 88));
    }
}
