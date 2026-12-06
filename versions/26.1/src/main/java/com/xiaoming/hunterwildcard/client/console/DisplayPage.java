package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.intro.IntroGate;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 04 Display: this device's HUD preferences on the left, a miniature game screen on the right where the wildcard
 * card, the status card and the kill feedback sit as the current settings place them. Every change is saved at once;
 * this page has no draft and no apply step. "Replay tutorial" beside "restore defaults" opens the new-player tutorial.
 *
 * <p>Motion: the intro and the form rows slide in one after another, fast then slow; the preview slides in from the
 * right. Any change flashes the preview frame inverted for one frame. In the preview the kill feedback slides in,
 * stays for the chosen hold time and leaves, over and over, so the hold time, the motion switch and the flash switch
 * can be judged without a round.</p>
 */
final class DisplayPage {
    private static final int ROW = 16;
    private static final int GROUP = 14;
    /** The narrowest a slider or number box gets beside a long label. */
    private static final int CONTROL_MIN = 56;
    private static final String PREVIEW_MARK = "display:preview";

    /** Draws a row's control into the given box. */
    @FunctionalInterface
    private interface Control {
        void draw(GuiGraphicsExtractor g, int x, int y, int w, int h);
    }

    /**
     * A form row: a field with an optional hover description, or a group title when {@code control} is null. A
     * switch's control is only as wide as the switch and its word, leaving the rest to the label.
     */
    private record Row(String label, String desc, Control control, boolean toggle) {
        Row(String label, String desc, Control control) {
            this(label, desc, control, false);
        }

        static Row group(String label) {
            return new Row(label, null, null);
        }

        static Row toggle(String label, String desc, Control control) {
            return new Row(label, desc, control, true);
        }

        boolean isGroup() {
            return control == null;
        }
    }

    private final ConsoleScreen c;
    /** The preferences as last drawn; a difference means a change, which flashes the preview frame. */
    private String prefSnap;

    DisplayPage(ConsoleScreen c) {
        this.c = c;
    }

    void render(GuiGraphicsExtractor g) {
        Font font = c.font();
        c.pageHeader(g, "04", ConsoleScreen.tr("console.tab.display"), "DISPLAY", ConsoleScreen.tr("console.display.local_only"), Ui.MUTED);
        int x0 = c.cx0();
        int cw = c.cw();
        List<Row> rows = rows();
        // A label that would be cut beside its control widens the form (up to 72 per cent of the page); the preview narrows.
        int formW = Math.max((int) Math.floor(cw * 0.56), Math.min(formNeed(rows) + 10, (int) Math.floor(cw * 0.72)));
        int pvX = x0 + formW + 10;
        int pvW = cw - formW - 12;
        int pvH = Math.round(pvW * 9 / 16.0F);
        ConsoleScreen.Enter e1 = c.enter(1);
        if (e1.vis()) {
            List<String> lines = Ui.wrap(font, ConsoleScreen.tr("console.display.intro"), formW - 4, 2);
            for (int i = 0; i < lines.size(); i++) {
                Ui.text(g, font, lines.get(i), x0 + e1.dx(), 31 + i * 10, Ui.MUTED, false);
            }
        }
        form(g, rows, x0 + 6, 54, formW - 10, c.gh() - 32);
        ConsoleScreen.Enter e2 = c.enterFrom(2, 30);
        if (e2.vis()) {
            preview(g, pvX + e2.dx(), 34, pvW, pvH);
        }
        String reset = ConsoleScreen.tr("console.display.reset");
        int bw = Math.max(56, font.width(reset) + 16);
        c.btn(g, "display:reset", x0 + cw - bw, c.gh() - 28, bw, 13, reset, false, this::restoreDefaults);
        String replay = ConsoleScreen.tr("console.display.replay_intro");
        int rw = Math.max(56, font.width(replay) + 16);
        c.btn(g, "display:replayIntro", x0 + cw - bw - 6 - rw, c.gh() - 28, rw, 13, replay, false, IntroGate::replay);
    }

    private List<Row> rows() {
        DisplayPreferences p = DisplayPreferences.get;
        String holdLabel = ConsoleScreen.tr("console.display.feedback_hold");
        ConsoleScreen.NumSpec holdSpec = new ConsoleScreen.NumSpec(holdLabel, true, null,
                DisplayPreferences.HOLD_MIN, DisplayPreferences.HOLD_MAX);
        String px = ConsoleScreen.tr("console.display.unit_px");
        List<Row> rows = new ArrayList<>(List.of(
                new Row(ConsoleScreen.tr("console.display.hud_scale"), null, (g, x, y, w, h) -> c.slider(g, "display:hudScale", x, y, w, h,
                        Math.round(p.scale * 100), DisplayPreferences.SCALE_MIN, DisplayPreferences.SCALE_MAX, "%",
                        v -> change(() -> p.scale = v / 100.0F))),
                new Row(ConsoleScreen.tr("console.display.opacity"), null, (g, x, y, w, h) -> c.slider(g, "display:opacity", x, y, w, h,
                        p.opacity, DisplayPreferences.OPACITY_MIN, DisplayPreferences.OPACITY_MAX, "%",
                        v -> change(() -> p.opacity = v))),
                new Row(ConsoleScreen.tr("console.display.inset"), null, (g, x, y, w, h) -> c.slider(g, "display:inset", x, y, w, h,
                        p.inset, DisplayPreferences.INSET_MIN, DisplayPreferences.INSET_MAX, px,
                        v -> change(() -> p.inset = v))),
                new Row(holdLabel, null, (g, x, y, w, h) -> c.numBox(g, "display:feedStay", x, y, w, h, holdSpec,
                        p.feedbackHoldSeconds, false, false, v -> change(() -> p.feedbackHoldSeconds = v))),
                Row.group(ConsoleScreen.tr("console.display.group_switches")),
                Row.toggle(ConsoleScreen.tr("console.display.motion"), null, (g, x, y, w, h) -> c.toggle(g, "display:anim", x, y, w, h,
                        !p.reducedMotion, false, on -> change(() -> p.reducedMotion = !on))),
                Row.toggle(ConsoleScreen.tr("console.display.flash"), null, (g, x, y, w, h) -> c.toggle(g, "display:flash", x, y, w, h,
                        p.killFlash, false, on -> change(() -> p.killFlash = on))),
                Row.toggle(ConsoleScreen.tr("console.display.status_hud"),
                        ConsoleScreen.tr("console.display.status_hud_desc", HunterWildcardKeyBindings.hudKeyName()),
                        (g, x, y, w, h) -> c.toggle(g, "display:statusHud", x, y, w, h,
                                p.statusHud, false, on -> change(() -> p.statusHud = on))),
                Row.toggle(ConsoleScreen.tr("console.display.teammate_glow"), ConsoleScreen.tr("console.display.teammate_glow_desc"),
                        (g, x, y, w, h) -> c.toggle(g, "display:teammateGlow", x, y, w, h,
                                p.teammateGlow, false, on -> change(() -> p.teammateGlow = on))),
                Row.toggle(ConsoleScreen.tr("console.display.shop_hints"),
                        ConsoleScreen.tr("console.display.shop_hints_desc", HunterWildcardKeyBindings.shopKeyName()),
                        (g, x, y, w, h) -> c.toggle(g, "display:shopHints", x, y, w, h,
                                p.shopHints, false, on -> change(() -> p.shopHints = on)))));
        // Only builds that carry the music have something to switch.
        if (MusicDirector.available()) {
            rows.add(Row.toggle(ConsoleScreen.tr("console.display.music"), ConsoleScreen.tr("console.display.music_desc"),
                    (g, x, y, w, h) -> c.toggle(g, "display:music", x, y, w, h,
                            p.modMusic, false, on -> change(() -> p.modMusic = on))));
        }
        rows.add(Row.toggle(ConsoleScreen.tr("console.display.title"), ConsoleScreen.tr("console.display.title_desc"),
                (g, x, y, w, h) -> c.toggle(g, "display:title", x, y, w, h,
                        p.customTitle, false, on -> change(() -> p.customTitle = on))));
        return rows;
    }

    /** Scrollable form: group titles and field rows, the fields sliding in one after another. */
    private void form(GuiGraphicsExtractor g, List<Row> rows, int x0, int y0, int cw, int y1) {
        Font font = c.font();
        int total = 0;
        for (Row r : rows) {
            total += r.isGroup() ? GROUP : ROW;
        }
        int max = Math.max(0, total - (y1 - y0));
        int off = c.scroll("display", x0 - 8, y0, x0 + cw + 6, y1, max);
        int ctrlW = Math.max(CONTROL_MIN, Math.min(Math.min(124, (int) Math.floor(cw * 0.46)), cw - longestLabel(rows, false) - 22));
        c.clip(x0 - 8, y0, x0 + cw + 2, y1);
        int y = y0 - off;
        int field = 0;
        for (Row r : rows) {
            if (r.isGroup()) {
                if (y + GROUP > y0 && y < y1) {
                    Ui.text(g, font, r.label(), x0, y + 4, Ui.MUTED, false);
                    Ui.fill(g, x0 + font.width(r.label()) + 6, y + 8, x0 + cw, y + 9, Ui.alpha(Ui.PAPER, 0.08F));
                }
                y += GROUP;
                continue;
            }
            ConsoleScreen.Enter e = c.enter(3 + Math.min(field++, 8));
            if (e.vis() && y + ROW > y0 && y < y1) {
                fieldRow(g, r, x0 + e.dx(), y, cw, ctrlW);
            }
            y += ROW;
        }
        c.unclip();
        c.scrollbar(g, x0 + cw + 5, y0, y1, total, off, max);
    }

    /** The width the form's rows need for every label to show whole beside its control. */
    private int formNeed(List<Row> rows) {
        return Math.max(longestLabel(rows, true) + 22 + c.toggleWidth(), longestLabel(rows, false) + 22 + CONTROL_MIN);
    }

    /** The widest label among the switches ({@code toggles}) or among the other fields. */
    private int longestLabel(List<Row> rows, boolean toggles) {
        int w = 0;
        for (Row r : rows) {
            if (!r.isGroup() && r.toggle() == toggles) {
                w = Math.max(w, c.font().width(r.label()));
            }
        }
        return w;
    }

    /** Label on the left (a small "i" when it has a description), control on the right. */
    private void fieldRow(GuiGraphicsExtractor g, Row r, int x, int y, int cw, int ctrlW) {
        Font font = c.font();
        if (c.mouseIn(x - 6, y, x + cw, y + ROW)) {
            Ui.fill(g, x - 6, y, x + cw, y + ROW, Ui.alpha(Ui.PAPER, 0.035F));
        }
        int w = r.toggle() ? Math.min(ctrlW, c.toggleWidth()) : ctrlW;
        int cx = x + cw - w;
        String label = Ui.fit(font, r.label(), cw - w - 22);
        Ui.text(g, font, label, x, y + 4, Ui.PAPER, false);
        if (r.desc() != null) {
            int ix = x + font.width(label) + 4;
            Ui.fill(g, ix, y + 5, ix + 1, y + 6, Ui.DIM);
            Ui.fill(g, ix, y + 7, ix + 1, y + 11, Ui.DIM);
        }
        r.control().draw(g, cx, y + 2, w, 12);
        if (r.desc() != null && c.mouseIn(x - 6, y, cx - 2, y + ROW)) {
            c.tipAtMouse(r.desc());
        }
    }

    /** A shrunken game screen: sky, ground, crosshair, hotbar and the HUD boxes placed by the current preferences. */
    private void preview(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        DisplayPreferences p = DisplayPreferences.get;
        String snap = snapshot(p);
        if (!snap.equals(prefSnap)) {
            if (prefSnap != null) {
                c.mark(PREVIEW_MARK);
            }
            prefSnap = snap;
        }
        boolean inv = Ui.first(c.t() - c.markT(PREVIEW_MARK));
        Ui.plate(g, x - 2, y - 2, w + 4, h + 4, inv ? Ui.PAPER : Ui.PANEL2, 2);
        c.clip(x, y, x + w, y + h);
        int horizon = Math.round(h * 0.55F);
        Ui.fill(g, x, y, x + w, y + horizon, 0xFF7FA8F0);
        Ui.fill(g, x, y + horizon, x + w, y + h, 0xFF5F9B37);
        float k = w / (float) c.gw();
        float s = p.scale;
        float op = p.opacity / 100.0F;
        int ins = Math.round(p.inset * k);
        // Wildcard card, top left.
        miniBox(g, x + ins, y + ins, Math.max(8, Math.round(130 * k * s)), Math.max(6, Math.round(44 * k * s)), op, Ui.LIME);
        // Status card, left middle.
        if (p.statusHud) {
            miniBox(g, x + ins, y + Math.round(h / 2.0F - 30 * k * s), Math.round(108 * k * s), Math.round(56 * k * s), op, Ui.HUNT);
        }
        // Kill feedback, top right: slides in, stays for the hold time, then leaves for 1.5 s.
        long hold = p.feedbackHoldSeconds * 1000L;
        long phase = c.t() % (hold + 1500L);
        if (phase < hold) {
            int fw = Math.round(120 * k * s);
            int fh = Math.max(5, Math.round(23 * k * s));
            int slide = Math.round(12 * (1 - Ui.remain(phase, 0.62)));
            boolean flash = Ui.flashes() && phase < Ui.FRAME_MS;
            miniBox(g, x + w - ins - fw + slide, y + ins, fw, fh, op, flash ? Ui.PAPER : Ui.HUNT);
        }
        int mx = x + w / 2;
        int my = y + h / 2;
        Ui.fill(g, mx - 2, my, mx + 3, my + 1, Ui.alpha(Ui.PAPER, 0.8F));
        Ui.fill(g, mx, my - 2, mx + 1, my + 3, Ui.alpha(Ui.PAPER, 0.8F));
        Ui.fill(g, mx - 24, y + h - 6, mx + 24, y + h - 1, 0xB0242424);
        c.unclip();
        Ui.textCentered(g, c.font(), ConsoleScreen.tr("console.display.preview"), mx, y + h + 5, Ui.DIM, false);
    }

    /** A HUD box in the preview: background at the chosen opacity, a coloured strip and two text lines. */
    private static void miniBox(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity, int strip) {
        Ui.fill(g, x, y, x + w, y + h, Ui.alpha(Ui.INK, opacity));
        Ui.fill(g, x, y + 1, x + 1, y + h - 1, strip);
        Ui.fill(g, x + 3, y + 2, x + Math.round(w * 0.6F), y + 3, Ui.alpha(Ui.PAPER, 0.8F));
        Ui.fill(g, x + 3, y + 5, x + Math.round(w * 0.8F), y + 6, Ui.alpha(Ui.PAPER, 0.45F));
    }

    /** Applies a change and saves it when something actually changed (sliders report every drag step). */
    private void change(Runnable apply) {
        DisplayPreferences p = DisplayPreferences.get;
        String before = snapshot(p);
        apply.run();
        if (!before.equals(snapshot(p)) && !p.save() && !c.statusShown()) {
            c.status(ConsoleScreen.tr("console.display.status.save_failed"), Ui.MAG);
        }
    }

    /** Puts the preferences shown on this page back to their defaults and saves them. */
    private void restoreDefaults() {
        DisplayPreferences p = DisplayPreferences.get;
        DisplayPreferences d = new DisplayPreferences();
        p.scale = d.scale;
        p.opacity = d.opacity;
        p.inset = d.inset;
        p.feedbackHoldSeconds = d.feedbackHoldSeconds;
        p.reducedMotion = d.reducedMotion;
        p.killFlash = d.killFlash;
        p.statusHud = d.statusHud;
        p.teammateGlow = d.teammateGlow;
        p.shopHints = d.shopHints;
        p.modMusic = d.modMusic;
        p.customTitle = d.customTitle;
        if (p.save()) {
            c.status(ConsoleScreen.tr("console.display.status.reset"), Ui.LIME);
        } else {
            c.status(ConsoleScreen.tr("console.display.status.save_failed"), Ui.MAG);
        }
    }

    private static String snapshot(DisplayPreferences p) {
        return p.scale + "|" + p.opacity + "|" + p.inset + "|" + p.feedbackHoldSeconds + "|" + p.reducedMotion + "|" + p.killFlash
                + "|" + p.statusHud + "|" + p.teammateGlow + "|" + p.shopHints + "|" + p.modMusic + "|" + p.customTitle;
    }
}
