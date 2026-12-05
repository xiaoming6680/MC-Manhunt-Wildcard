package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The right-hand column of the HUD under the key panel: the kill feed and the points toasts.
 *
 * <ul>
 * <li>Feed (up to four cards, newest at the bottom; cut at the top-left and bottom-right, mirrored from the left-hand
 * cards): a kill is a ticket, the attacker's name on a slab of their team colour, a chevron and the victim's name in
 * theirs, struck through a few frames after the card lands, with a muted line under it (lives left, out,
 * kill-target progress); other notices (respawn, objective update) start with a square in their colour and show
 * their title and text, a repeated notice counts up instead of stacking. A notice's title wraps to at most two lines
 * and its muted line to at most four, and the card grows with them. A card slides in 40 px from the right
 * fast-then-slow with its first frame inverted, stays for the feedback-hold preference, then leaves to the right in
 * four one-frame steps. It moves under the rail when it would overlap it and stops above the supply-drop card.</li>
 * <li>Points toasts (when the server reports a gain with a reason): a lime stub with a large "+N" that pops in at its
 * largest, inverted for its first frame, joined to a dark strip with the reason; in and out like a feed card, 2.7 s
 * each.</li>
 * </ul>
 *
 * <p>Victory notices are not cards: they raise the result banner ({@link Banners}).</p>
 */
public final class CombatFeed {
    private static final int SHOWN = 4;
    private static final int KEPT = 16;
    /** A card with a one-line head and one muted line; each further line adds 10. */
    private static final int CARD_H = 23;
    /** The most lines a notice's title wraps to; a longer one is cut with an ellipsis. */
    public static final int TITLE_LINES = 2;
    /** The most lines the muted line wraps to; a longer one is cut with an ellipsis. */
    public static final int SUB_LINES = 4;
    /** Narrowest the feed gets beside the wildcard reveal before it moves below it instead. */
    public static final int MIN_BESIDE_REVEAL = 100;
    private static final int TOAST_H = 22;
    private static final long TOAST_MS = 2700L;
    private static final long TOAST_OUT_MS = 2500L;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<Toast> TOASTS = new ArrayList<>();
    private static long pointsSeen = ClientPoints.changedAt();

    /** A feed card: "a › b" when {@code versus}, otherwise the title {@code a}; {@code sub} is the muted line. */
    private static final class Entry {
        final long t0;
        final boolean versus;
        final String a;
        final int ca;
        final String b;
        final int cb;
        final String sub;
        final String key;
        int count = 1;

        Entry(boolean versus, String a, int ca, String b, int cb, String sub, String key) {
            this.t0 = Ui.now();
            this.versus = versus;
            this.a = a;
            this.ca = ca;
            this.b = b;
            this.cb = cb;
            this.sub = sub;
            this.key = key;
        }
    }

    private record Toast(long t0, int amount, String reason) {
    }

    private CombatFeed() {
    }

    public static void clear() {
        ENTRIES.clear();
        TOASTS.clear();
    }

    /** Cards currently held by the feed. */
    public static int queuedCount() {
        return ENTRIES.size();
    }

    /** Titles of the cards currently held (the attacker's name for a kill card), for the tests. */
    public static List<String> titles() {
        return ENTRIES.stream().map(e -> e.a).toList();
    }

    /** Kill-count mode: a hunter (or the environment) killed a runner; the line under it shows the kill target. */
    public static void kill(String hunter, String runner, int current, int target, boolean environment) {
        String progress = target > 0 && current >= target
                ? HudLayout.tr("hud.feedback.kill_target.complete")
                : HudLayout.tr("hud2.feed.kill_progress", current, Math.max(1, target));
        push(new Entry(true, HudLayout.spec(hunter), environment ? Ui.MUTED : Ui.HUNT, HudLayout.spec(runner), Ui.RUN, progress, ""));
    }

    /**
     * Generic HUD feedback from the server (title, two lines, style), all translation specs. A first line of the form
     * "versus␟attacker␟victim" becomes a kill card; the victory titles raise the result banner instead.
     */
    public static void notice(String title, String line1, String line2, String style) {
        String t = title == null ? "" : title;
        String first = line1 == null ? "" : line1;
        String second = line2 == null ? "" : line2;
        String s = style == null ? "neutral" : style;
        boolean runnersWon = t.equals(HunterWildcardText.key("hud.feedback.runner_victory.title"));
        if (runnersWon || t.equals(HunterWildcardText.key("hud.feedback.hunter_victory.title"))) {
            Banners.victory(runnersWon, first);
            return;
        }
        String[] parts = first.split(HunterWildcardText.SPEC_SEPARATOR, -1);
        if (parts.length == 3 && parts[0].equals(HunterWildcardText.key("hud.feedback.versus"))) {
            boolean runnerFirst = "runner".equals(s);
            int ca = runnerFirst ? Ui.RUN : parts[1].equals(HunterWildcardText.key("common.environment")) ? Ui.MUTED : Ui.HUNT;
            push(new Entry(true, HudLayout.spec(parts[1]), ca, HudLayout.spec(parts[2]), runnerFirst ? Ui.HUNT : Ui.RUN,
                    HudLayout.spec(second.isBlank() ? t : second), ""));
            return;
        }
        String key = t + '\n' + first + '\n' + second;
        for (Entry e : ENTRIES) {
            if (!e.versus && e.key.equals(key)) {
                e.count++;
                return;
            }
        }
        push(new Entry(false, HudLayout.spec(t), styleColor(s), "", 0, HudLayout.join(HudLayout.spec(first), HudLayout.spec(second)), key));
    }

    /** Objective notice (for example the distance to the target point) as a feed card. */
    public static void objectiveNotice(String message, String style) {
        if (message != null && !message.isBlank()) {
            notice(HunterWildcardText.key("hud.objective.notice_title"), message, "", style);
        }
    }

    private static int styleColor(String style) {
        return switch (style) {
            case "runner", "coordinate", "time", "item" -> Ui.RUN;
            case "hunter", "kill" -> Ui.HUNT;
            case "respawn", "shop" -> Ui.LIME;
            default -> Ui.MUTED;
        };
    }

    private static void push(Entry e) {
        ENTRIES.add(e);
        while (ENTRIES.size() > KEPT) {
            ENTRIES.removeFirst();
        }
        Sfx.play(Sfx.BLIP, 0.5F);
    }

    /** A gain reported by the server with a reason becomes a toast. */
    static void pollPoints(HudFrame f) {
        long changed = ClientPoints.changedAt();
        if (changed == pointsSeen) {
            return;
        }
        pointsSeen = changed;
        int gain = ClientPoints.points() - ClientPoints.before();
        if (gain > 0 && !ClientPoints.reason().isBlank()) {
            TOASTS.add(new Toast(f.now, gain, HudLayout.spec(ClientPoints.reason())));
            Sfx.play(Sfx.POINTS, 0.6F);
        }
    }

    // ---------------------------------------------------------------- drawing

    static void render(HudFrame f) {
        long stay = DisplayPreferences.get.feedbackHoldSeconds * 1000L;
        ENTRIES.removeIf(e -> f.now - e.t0 >= stay + 400);
        int maxW = Math.max(60, Math.min(220, f.gw / 2));
        List<Entry> recent = ENTRIES.subList(Math.max(0, ENTRIES.size() - SHOWN), ENTRIES.size());
        int widest = 0;
        for (Entry e : recent) {
            widest = Math.max(widest, width(f.font, e, maxW));
        }
        // Beside the rail and chips when the widest entry clears them, otherwise below them.
        int y = f.gw - HudLayout.inset() - widest >= f.topRight + 4
                ? f.rightTop
                : Math.max(f.rightTop, f.topBottom + 4);
        // While a wildcard is revealed in the centre: narrower on its right when there is room, otherwise below it.
        if (y < f.revealBottom && f.gw - HudLayout.inset() - widest < f.revealRight + 4) {
            int room = f.gw - HudLayout.inset() - f.revealRight - 4;
            if (room >= MIN_BESIDE_REVEAL) {
                maxW = room;
                widest = Math.min(widest, room);
            } else {
                y = f.revealBottom + 4;
            }
        }
        int top = y;
        // The newest cards that fit above the right-hand column's limit, oldest on top.
        int fit = 0;
        int used = 0;
        while (fit < recent.size()) {
            Entry e = recent.get(recent.size() - 1 - fit);
            int h = height(f.font, e, width(f.font, e, maxW)) + 3;
            if (used + h > f.rightLimit - y + 3) {
                break;
            }
            used += h;
            fit++;
        }
        for (Entry e : recent.subList(recent.size() - fit, recent.size())) {
            int w = width(f.font, e, maxW);
            drawEntry(f, e, y, w, stay);
            y += height(f.font, e, w) + 3;
        }
        if (fit > 0) {
            f.box("feed", f.gw - HudLayout.inset() - widest, top, widest, y - 3 - top);
        }
        f.feedBottom = y;
        renderToasts(f);
    }

    private static String title(Entry e) {
        return e.count > 1 ? HudLayout.tr("hud2.feed.repeat", e.a, e.count) : e.a;
    }

    /** Room the attacker's slab adds around the name: padding and the slant. */
    private static final int SLAB_PAD = 15;
    /** From the end of the attacker's slab to the victim's name: the chevron and the space around it. */
    private static final int ARROW_W = 14;

    private static int width(Font font, Entry e, int maxW) {
        int head = e.versus ? font.width(e.a) + SLAB_PAD + ARROW_W + font.width(e.b) : 9 + font.width(title(e));
        return Math.min(maxW, Math.max(head, font.width(e.sub)) + 14);
    }

    /** A card {@code w} wide: the head (a kill's names, or a notice's title wrapped), then the muted line wrapped. */
    private static int height(Font font, Entry e, int w) {
        return CARD_H + 10 * (headLines(font, e, w) - 1) + 10 * (Math.max(1, subLines(font, e.sub, w).size()) - 1);
    }

    private static int headLines(Font font, Entry e, int w) {
        return e.versus ? 1 : Math.max(1, titleLines(font, title(e), w).size());
    }

    /**
     * One feed card, cut at the top-left and bottom-right (mirrored from the left-hand cards, as it hangs from the
     * right edge). A kill is a ticket: the attacker's name on a slab of their team colour, a chevron, the victim's
     * name in theirs, struck through in three one-frame steps a few frames after the card lands. Other notices start
     * with a square in their colour.
     */
    private static void drawEntry(HudFrame f, Entry e, int y, int w, long stay) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        long dt = f.now - e.t0;
        int x = f.gw - HudLayout.inset() - w + Math.round(40 * (1 - Ui.remain(dt)));
        if (dt > stay) {
            x += Math.round(Ui.steps(dt - stay, 1, 12.0F, 30.0F, 70.0F, 200.0F));
        }
        Ui.plateMirrored(g, x, y, w, height(font, e, w), Ui.first(dt) ? Ui.PAPER : HudLayout.panel(0.04F), 3);
        int room = w - 12;
        if (e.versus) {
            String a = e.a;
            String b = e.b;
            if (font.width(a) + SLAB_PAD + ARROW_W + font.width(b) > room) {
                a = Ui.fit(font, a, (room - SLAB_PAD - ARROW_W) / 2);
                b = Ui.fit(font, b, room - SLAB_PAD - ARROW_W - font.width(a));
            }
            int aw = font.width(a);
            Ui.slab(g, x + 5, y + 2, aw + 8, 11, e.ca);
            Ui.text(g, font, a, Ui.slabCenterX(font, a, x + 5, y + 2, aw + 8, 11, y + 4, 1), y + 4, Ui.INK, false);
            int ax = x + 5 + aw + SLAB_PAD;
            Ui.chevron(g, ax, y + 5, 1, Ui.PAPER, 5);
            int bx = ax + ARROW_W - 4;
            Ui.text(g, font, b, bx, y + 4, e.cb, true);
            long strike = dt - Math.round(5 * Ui.FRAME_MS);
            if (strike >= 0 || Ui.reduce()) {
                float k = Ui.steps(strike, 1, 0.35F, 0.7F, 1.0F);
                Ui.fill(g, bx - 1, y + 7, bx + Math.round((font.width(b) + 2) * k), y + 8, Ui.alpha(Ui.PAPER, 0.85F));
            }
        } else {
            Ui.fill(g, x + 6, y + 5, x + 11, y + 10, e.ca);
            int ty = y + 4;
            for (String line : titleLines(font, title(e), w)) {
                Ui.text(g, font, line, x + 15, ty, e.ca == Ui.MUTED ? Ui.PAPER : e.ca, true);
                ty += 10;
            }
        }
        int ly = y + 14 + 10 * (headLines(font, e, w) - 1);
        for (String line : subLines(font, e.sub, w)) {
            Ui.text(g, font, line, x + 6, ly, Ui.MUTED, false);
            ly += 10;
        }
    }

    /** A notice's title on a card {@code w} wide, after its square, wrapped to at most {@link #TITLE_LINES} lines. */
    public static List<String> titleLines(Font font, String title, int w) {
        return Ui.wrap(font, title, w - 21, TITLE_LINES);
    }

    /** The muted line under the title on a card {@code w} wide, wrapped to at most {@link #SUB_LINES} lines. */
    public static List<String> subLines(Font font, String sub, int w) {
        return Ui.wrap(font, sub, w - 12, SUB_LINES);
    }

    private static void renderToasts(HudFrame f) {
        TOASTS.removeIf(t -> f.now - t.t0() >= TOAST_MS);
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int widest = 0;
        for (Toast t : TOASTS) {
            widest = Math.max(widest, toastWidth(font, t));
        }
        int y = f.gw - HudLayout.inset() - widest >= f.topRight + 4
                ? f.feedBottom + 4
                : Math.max(f.feedBottom + 4, f.topBottom + 4);
        if (y < f.revealBottom && f.gw - HudLayout.inset() - widest < f.revealRight + 4) {
            y = f.revealBottom + 4;
        }
        for (Toast t : TOASTS) {
            if (y + TOAST_H > f.rightLimit) {
                break;
            }
            long dt = f.now - t.t0();
            String gain = "+" + t.amount();
            int w = toastWidth(font, t);
            int x = f.gw - HudLayout.inset() - w + Math.round(40 * (1 - Ui.remain(dt)));
            if (dt > TOAST_OUT_MS) {
                x += Math.round(Ui.steps(dt - TOAST_OUT_MS, 1, 12.0F, 30.0F, 70.0F));
            }
            int bw = gainWidth(font, gain);
            Ui.plate(g, x + bw - 3, y, w - bw + 3, TOAST_H, Ui.alpha(Ui.INK, 0.82F), 3);
            Ui.text(g, font, t.reason(), x + bw + 5, y + 7, Ui.PAPER, false);
            // The gain is a lime stub, popped in at its largest and inverted for its first frame.
            float k = Ui.pop(dt, Ui.POP);
            g.pose().pushMatrix();
            g.pose().translate(x + bw / 2.0F, y + TOAST_H / 2.0F);
            g.pose().scale(k, k);
            g.pose().translate(-bw / 2.0F, -TOAST_H / 2.0F);
            boolean inv = Ui.first(dt);
            Ui.plate(g, 0, 0, bw, TOAST_H, inv ? Ui.PAPER : Ui.LIME, 3);
            Ui.big(g, font, gain, bw / 2.0F - font.width(gain) + 1, 4, 2, Ui.INK, false);
            g.pose().popMatrix();
            y += TOAST_H + 4;
        }
    }

    private static int gainWidth(Font font, String gain) {
        return font.width(gain) * 2 + 10;
    }

    private static int toastWidth(Font font, Toast t) {
        return gainWidth(font, "+" + t.amount()) + font.width(t.reason()) + 11;
    }
}
