package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FR;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.NEVER;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.tr;

import com.xiaoming.hunterwildcard.config.ModConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Wildcard pace on the rules page (prototype {@code paceSection}, {@code paceTimeline}): the pace switch and the
 * preparation stepper, a timeline of the first 20 minutes (preparation hatched, one block per wildcard), and one
 * sentence stating the pace. A hand-written pace (CUSTOM) selects no segment and states its own timings.
 *
 * <p>When the pace changes (or the page opens, or a preset changes it) a bright line sweeps over the timeline from the
 * left, fast then slow, and every block it reaches is stamped white for one frame; the wildcard count in the sentence
 * rolls one step per frame and kicks up when it changes.</p>
 */
final class PaceSection {
    private static final String[] PACES = {"RELAXED", "STANDARD", "INTENSE", "OFF"};
    private static final int TIMELINE_SECONDS = 20 * 60;
    /** Seconds a wildcard draw takes before the card starts; shown as the gap before every block. */
    private static final int DRAW_SECONDS = 5;

    /** A run of a translated line; {@code count} is the wildcard count that rolls and kicks. */
    private record Run(String text, int color, boolean count) {
    }

    private final ConsoleScreen c;
    private final RuleWidgets widgets;
    private long sweepFrom = NEVER;

    PaceSection(RuleWidgets widgets) {
        this.widgets = widgets;
        this.c = widgets.c;
    }

    /** Starts the bright line over the timeline at {@code at} (ms, may lie ahead). */
    void sweep(long at) {
        sweepFrom = at;
    }

    void render(GuiGraphicsExtractor g, int x, int y, int w) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        String label = tr("console.rules.pace.label");
        Ui.text(g, font, label, x, y + 2, Ui.MUTED, false);
        widgets.changeDot(g, "wildPace", x - 5, y + 4);
        int sx = x + font.width(label) + 6;
        String[][] opts = new String[PACES.length][];
        int need = 0;
        for (int i = 0; i < PACES.length; i++) {
            opts[i] = new String[]{PACES[i], tr("console.rules.pace." + PACES[i]), tr("console.rules.pace." + PACES[i] + ".short")};
            need = Math.max(need, (font.width(opts[i][1]) + 6) * PACES.length);
        }
        String prep = tr("console.rules.prep");
        int px = x + w - 59 - font.width(prep) - 3;
        // Up to the preparation stepper; a switch too narrow for the full names shows the short ones.
        int segW = Math.min(Math.max(132, need), px - 6 - sx);
        widgets.segmented(g, "wildPace", sx, y, segW, 12, opts, v -> {
            RulesDraft.d().wildcardPace = v;
            RulesDraft.d().validate();
            sweep(c.t() + (long) (2 * FR));
        });
        Ui.text(g, font, prep, px, y + 2, Ui.MUTED, false);
        widgets.changeDot(g, "preparing", px - 5, y + 4);
        widgets.stepper(g, "preparing", px + font.width(prep) + 3, y, 34, 10);
        int n = timeline(g, x, y + 17, w, 9, d);
        line(g, x, y, w, n, d);
    }

    /** Interval and duration seconds drawn on the timeline; {@code null} while wildcards are off. */
    private static int[] timing(ModConfig d) {
        if (d.wildcardsOff()) {
            return null;
        }
        int[] named = ModConfig.WILDCARD_PACES.get(d.wildcardPace);
        if (named != null) {
            return named;
        }
        int interval = "RANDOM".equals(d.wildcardIntervalMode)
                ? (d.wildcardIntervalMinSeconds + d.wildcardIntervalMaxSeconds) / 2 : d.wildcardIntervalSeconds;
        int duration = "RANDOM".equals(d.wildcardDurationMode)
                ? (d.wildcardDurationMinSeconds + d.wildcardDurationMaxSeconds) / 2 : d.wildcardDurationSeconds;
        return new int[]{interval, duration};
    }

    private static String intervalText(ModConfig d) {
        return "RANDOM".equals(d.wildcardIntervalMode)
                ? Ui.mmss(d.wildcardIntervalMinSeconds) + "–" + Ui.mmss(d.wildcardIntervalMaxSeconds) : Ui.mmss(d.wildcardIntervalSeconds);
    }

    private static String durationText(ModConfig d) {
        return "RANDOM".equals(d.wildcardDurationMode)
                ? Ui.mmss(d.wildcardDurationMinSeconds) + "–" + Ui.mmss(d.wildcardDurationMaxSeconds) : Ui.mmss(d.wildcardDurationSeconds);
    }

    private static String paceText(ModConfig d) {
        if (d.wildcardsOff()) {
            return tr("console.rules.pace.tip_off");
        }
        int[] named = ModConfig.WILDCARD_PACES.get(d.wildcardPace);
        if (named == null) {
            return tr("console.rules.pace.tip", tr("console.rules.pace.CUSTOM"), intervalText(d), durationText(d));
        }
        return tr("console.rules.pace.tip", tr("console.rules.pace." + d.wildcardPace), Ui.mmss(named[0]), Ui.mmss(named[1]));
    }

    /** Time in ms after the sweep starts at which the bright line reaches {@code px} (same curve as the sweep). */
    private static long sweepAt(int px, int w) {
        return px <= 0 ? 0 : (long) (FR * Math.log(1 - Math.min(0.999, px / (double) w)) / Math.log(0.86));
    }

    /** Draws the timeline and returns the number of wildcards in the first 20 minutes. */
    private int timeline(GuiGraphicsExtractor g, int x, int y, int w, int h, ModConfig d) {
        Font font = c.font();
        int[] timing = timing(d);
        float sx = w / (float) TIMELINE_SECONDS;
        long now = c.t();
        Ui.fill(g, x, y + h / 2, x + w, y + h / 2 + 1, Ui.alpha(Ui.PAPER, 0.16F));
        float sweep = now < sweepFrom ? 0 : Math.max(0, Math.min(1, Ui.remain(now - sweepFrom, 0.86)));
        int edge = Math.round(w * sweep);
        boolean draw = edge > 0;
        if (draw) {
            g.enableScissor(x, y - 1, x + edge, y + h + 1);
            int pw = Math.max(2, Math.round(d.preparingSeconds * sx));
            Ui.fill(g, x, y + 1, x + pw, y + h - 1, Ui.alpha(Ui.LIME, 0.14F));
            Ui.stripes(g, x, y + 1, pw, h - 2, Ui.alpha(Ui.LIME, 0.55F), 0);
        }
        int n = 0;
        if (timing != null) {
            int t = d.preparingSeconds + timing[0] + DRAW_SECONDS;
            while (t < TIMELINE_SECONDS) {
                int bx = x + Math.round(t * sx);
                int bw = Math.max(2, Math.round(timing[1] * sx));
                if (draw) {
                    long at = sweepFrom + sweepAt(bx - x, w);
                    Ui.fill(g, bx, y, Math.min(x + w, bx + bw), y + h, Ui.first(now - at) ? Ui.PAPER : Ui.LIME);
                }
                n++;
                t += timing[1] + timing[0] + DRAW_SECONDS;
            }
        } else if (draw) {
            String none = tr("console.rules.pace.none");
            int tw = font.width(none) + 8;
            Ui.fill(g, Math.round(x + w / 2.0F - tw / 2.0F), y - 1, Math.round(x + w / 2.0F + tw / 2.0F), y + h + 1, Ui.INK);
            Ui.textCentered(g, font, none, x + w / 2, y + 1, Ui.MAG, false);
        }
        if (draw) {
            g.disableScissor();
        }
        if (sweep > 0 && sweep < 0.995F && !Ui.reduce()) {
            Ui.fill(g, x + edge, y - 2, x + edge + 1, y + h + 2, Ui.PAPER);
        }
        // A tick every five minutes; only the start and the end are labelled.
        for (int m = 0; m <= 20; m += 5) {
            int tx = x + Math.round(m * 60 * sx) - (m == 20 ? 1 : 0);
            Ui.fill(g, tx, y + h + 1, tx + 1, y + h + 3, Ui.DIM);
        }
        String end = tr("console.rules.pace.end");
        Ui.text(g, font, "0", x, y + h + 4, Ui.DIM, false);
        Ui.text(g, font, end, x + w - font.width(end), y + h + 4, Ui.DIM, false);
        if (c.mouseIn(x, y - 2, x + w, y + h + 12)) {
            widgets.tip(240, paceText(d), tr("console.rules.pace.legend"));
        }
        return n;
    }

    /** One sentence under the timeline; the wildcard count rolls one step per frame and kicks up when it changes. */
    private void line(GuiGraphicsExtractor g, int x, int y, int w, int n, ModConfig d) {
        Font font = c.font();
        int[] timing = timing(d);
        int[] roll = c.roll("rules:pace", n);
        if (timing == null) {
            return;
        }
        int kick = !Ui.reduce() && roll[1] < 2 * FR ? -1 : 0;
        List<Run> runs;
        if (ModConfig.WILDCARD_PACES.containsKey(d.wildcardPace)) {
            Object[] args = {Ui.mmss(timing[0]), Ui.mmss(timing[1]), roll[0]};
            runs = splitRuns("console.rules.pace.line", args, new int[]{Ui.PAPER, Ui.PAPER, Ui.LIME}, 2);
            // Centred between the end labels; when it would touch them, only the first half stays.
            if (runsWidth(runs) > w - 2 * (font.width(tr("console.rules.pace.end")) + 6)) {
                runs = splitRuns("console.rules.pace.line_short", args, new int[]{Ui.PAPER, Ui.PAPER, Ui.LIME}, -1);
            }
        } else {
            Object[] args = {intervalText(d), durationText(d)};
            runs = splitRuns("console.rules.pace.custom_line", args, new int[]{Ui.PAPER, Ui.PAPER}, -1);
            // As above: a line that would touch the end labels drops its lead-in.
            if (runsWidth(runs) > w - 2 * (font.width(tr("console.rules.pace.end")) + 6)) {
                runs = splitRuns("console.rules.pace.line_short", args, new int[]{Ui.PAPER, Ui.PAPER}, -1);
            }
        }
        int cx = Math.round(x + w / 2.0F - runsWidth(runs) / 2.0F);
        for (Run run : runs) {
            if (run.count()) {
                Ui.text(g, font, run.text(), cx, y + 30 + kick, Ui.first(roll[1]) ? Ui.PAPER : c.acc(Ui.LIME), false);
            } else {
                Ui.text(g, font, run.text(), cx, y + 30, run.color(), false);
            }
            cx += font.width(run.text());
        }
    }

    /**
     * Splits a translated line into runs so its values can take their own colours in any word order: plain text is
     * muted, argument {@code i} takes {@code colors[i]}, argument {@code countArg} is the rolling count.
     */
    private static List<Run> splitRuns(String key, Object[] args, int[] colors, int countArg) {
        Object[] marked = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            marked[i] = "\u0001" + i + "\u0002";
        }
        String s = tr(key, marked);
        List<Run> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            int a = s.indexOf('\u0001', i);
            int b = a < 0 ? -1 : s.indexOf('\u0002', a);
            if (b < 0) {
                out.add(new Run(s.substring(i), Ui.MUTED, false));
                break;
            }
            if (a > i) {
                out.add(new Run(s.substring(i, a), Ui.MUTED, false));
            }
            int idx = Integer.parseInt(s.substring(a + 1, b));
            out.add(new Run(String.valueOf(args[idx]), colors[idx], idx == countArg));
            i = b + 1;
        }
        return out;
    }

    private int runsWidth(List<Run> runs) {
        int w = 0;
        for (Run run : runs) {
            w += c.font().width(run.text());
        }
        return w;
    }
}
