package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FR;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.tr;

import com.xiaoming.hunterwildcard.config.CardTuning;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * "More settings" of the rules page: the numbers the page itself leaves out, in three groups (wildcard timing, borders
 * and ranges, respawn and round pace), as a scrolled list like the display page's form. Each row is a rule of
 * {@link RulesDraft} with a change dot, a label whose hover explains it, and a number box or a switch; the ranges are
 * the ones the server clamps to ({@link ModConfig}'s ranges and {@link CardTuning}).
 *
 * <p>The wildcard interval and duration belong to the pace: typing one turns the pace to Custom and keeps the other at
 * what the pace had ({@link RulePresets#setWildcardTiming}); while wildcards are off they take no input. The borders
 * are set up when a round starts, so they are locked during one ({@link RulesDraft#ROUND_ONLY}).</p>
 *
 * <p>Motion: opening the list slides its rows in from the right one after another, fast then slow, as a page's
 * blocks enter.</p>
 */
final class MoreRules {
    private static final int ROW = 16;
    private static final int GROUP = 14;
    /** Rows that belong to the pace: their change dot compares the timing, their input is refused while wildcards are off. */
    private static final Set<String> TIMING = Set.of("wildInterval", "wildDuration");

    enum Kind {
        TIME, BLOCKS, PERCENT, MINUTES, SWITCH
    }

    /**
     * A row: a group title when {@code kind} is null; otherwise the rule {@code key}, read and written on a config,
     * kept in {@code min..max}. {@code zeroOff}: 0 switches the feature off, which the row states beside the number.
     */
    record Row(String key, Kind kind, ToIntFunction<ModConfig> get, ObjIntConsumer<ModConfig> set, int min, int max, boolean zeroOff) {
        boolean isGroup() {
            return kind == null;
        }

        String label() {
            return tr(isGroup() ? "console.rules.more.group." + key : "console.rules.more." + key);
        }
    }

    static final List<Row> ROWS = List.of(
            group("wild"),
            timing("wildInterval", true),
            timing("wildDuration", false),
            card("bountyTime", Kind.TIME, "bountySeconds"),
            card("deadlineTime", Kind.TIME, "deadlineDurationSeconds"),
            num("backroomsTime", Kind.TIME, c -> c.backroomsDurationSeconds, (c, v) -> c.backroomsDurationSeconds = v, ModConfig.BACKROOMS_SECONDS),
            card("encounterMax", Kind.TIME, "encounterMaxSeconds"),
            card("encounterCalm", Kind.TIME, "encounterCalmSeconds"),
            card("encounterCooldown", Kind.TIME, "encounterCooldownSeconds"),
            card("duelTime", Kind.TIME, "duelFightSeconds"),
            group("range"),
            toggle("surviveBorder", c -> c.surviveBorderEnabled, (c, on) -> c.surviveBorderEnabled = on),
            num("surviveRadius", Kind.BLOCKS, c -> c.surviveBorderRadius, (c, v) -> c.surviveBorderRadius = v, ModConfig.SURVIVE_BORDER_RADIUS),
            toggle("prepFence", c -> c.hunterPrepareBoundaryEnabled, (c, on) -> c.hunterPrepareBoundaryEnabled = on),
            num("prepRadius", Kind.BLOCKS, c -> c.hunterPrepareBoundaryRadius, (c, v) -> c.hunterPrepareBoundaryRadius = v,
                    ModConfig.PREPARE_BOUNDARY_RADIUS),
            num("prepWarn", Kind.BLOCKS, c -> c.hunterPrepareBoundaryWarnDistance, (c, v) -> c.hunterPrepareBoundaryWarnDistance = v,
                    ModConfig.PREPARE_BOUNDARY_WARN),
            num("reachRadius", Kind.BLOCKS, c -> c.targetRadius, (c, v) -> c.targetRadius = v, ModConfig.TARGET_RADIUS),
            toggle("randomRespawn", c -> c.randomRespawnEnabled, (c, on) -> c.randomRespawnEnabled = on),
            num("runnerRespawnDist", Kind.BLOCKS, c -> c.runnerRespawnDistance, (c, v) -> c.runnerRespawnDistance = v, ModConfig.RESPAWN_DISTANCE),
            num("hunterRespawnDist", Kind.BLOCKS, c -> c.hunterRespawnDistance, (c, v) -> c.hunterRespawnDistance = v, ModConfig.RESPAWN_DISTANCE),
            num("hunterClearance", Kind.BLOCKS, c -> c.hunterRespawnRunnerClearance, (c, v) -> c.hunterRespawnRunnerClearance = v,
                    ModConfig.RESPAWN_CLEARANCE),
            group("pace"),
            num("hunterWait", Kind.TIME, c -> c.hunterRespawnSeconds, (c, v) -> c.hunterRespawnSeconds = v, ModConfig.RESPAWN_SECONDS),
            num("hunterPenalty", Kind.TIME, c -> c.hunterRespawnPenaltySeconds, (c, v) -> c.hunterRespawnPenaltySeconds = v,
                    ModConfig.RESPAWN_PENALTY_SECONDS),
            num("runnerWait", Kind.TIME, c -> c.runnerRespawnSeconds, (c, v) -> c.runnerRespawnSeconds = v, ModConfig.RESPAWN_SECONDS),
            card("seatGrace", Kind.TIME, "reconnectGraceSeconds"),
            card("partialDrop", Kind.PERCENT, "deathDropPartialPercent"),
            zeroOff(card("stalemateTime", Kind.TIME, "stalemateDuelSeconds")),
            card("stalemateDist", Kind.BLOCKS, "stalemateDuelBlocks"),
            zeroOff(card("lateGame", Kind.MINUTES, "lateGameMinutes")),
            num("compassRefresh", Kind.TIME, c -> c.compassUpdateSeconds, (c, v) -> c.compassUpdateSeconds = v, ModConfig.COMPASS_SECONDS));

    private final ConsoleScreen c;
    private final RuleWidgets widgets;
    /** When the list was last opened (ms); its rows enter from then. */
    private long openedAt;

    MoreRules(RuleWidgets widgets) {
        this.widgets = widgets;
        this.c = widgets.c;
    }

    // ---------------------------------------------------------------- table

    private static Row group(String key) {
        return new Row(key, null, null, null, 0, 0, false);
    }

    private static Row num(String key, Kind kind, ToIntFunction<ModConfig> get, ObjIntConsumer<ModConfig> set, ModConfig.Range range) {
        return new Row(key, kind, get, set, range.min(), range.max(), false);
    }

    /** A number kept in {@link CardTuning}, with the range the table gives it. */
    private static Row card(String key, Kind kind, String setting) {
        CardTuning.Setting s = CardTuning.get(setting);
        return new Row(key, kind, s.get(), s.set(), s.min(), s.max(), false);
    }

    private static Row timing(String key, boolean interval) {
        return new Row(key, Kind.TIME, c -> RulePresets.wildcardTiming(c, interval), (c, v) -> RulePresets.setWildcardTiming(c, interval, v),
                ModConfig.WILDCARD_SECONDS.min(), ModConfig.WILDCARD_SECONDS.max(), false);
    }

    private static Row toggle(String key, java.util.function.Predicate<ModConfig> get, java.util.function.BiConsumer<ModConfig, Boolean> set) {
        return new Row(key, Kind.SWITCH, c -> get.test(c) ? 1 : 0, (c, v) -> set.accept(c, v != 0), 0, 1, false);
    }

    private static Row zeroOff(Row r) {
        return new Row(r.key(), r.kind(), r.get(), r.set(), r.min(), r.max(), true);
    }

    /** The rows that are rules (every row but the group titles). */
    static List<Row> rules() {
        return ROWS.stream().filter(r -> !r.isGroup()).toList();
    }

    static boolean isTiming(String key) {
        return TIMING.contains(key);
    }

    /** True when a row of the list has an unapplied change, for the dot beside the page's link to it. */
    static boolean anyChanged() {
        for (Row r : ROWS) {
            if (!r.isGroup() && changed(r)) {
                return true;
            }
        }
        return false;
    }

    /** The timing rows share the pace's rule; their own dot lights when their own number differs. */
    private static boolean changed(Row r) {
        if (isTiming(r.key())) {
            return RulesDraft.d() != null && RulesDraft.base() != null && r.get().applyAsInt(RulesDraft.d()) != r.get().applyAsInt(RulesDraft.base());
        }
        return RulesDraft.changed(r.key());
    }

    // ---------------------------------------------------------------- drawing

    /** Opening the list: its rows enter again. */
    void opened() {
        openedAt = c.t();
    }

    /** Row {@code i} slides in from 22 pixels right after the list opened (or the page was entered), fast then slow. */
    private ConsoleScreen.Enter enter(int i) {
        long d = c.t() - Math.max(c.pageBase(), openedAt) - (long) ((2 + i * 2) * FR);
        return new ConsoleScreen.Enter(d >= 0 || Ui.reduce(), Math.round(22 * (1 - Ui.remain(d))), d);
    }

    /** The list between {@code y0} and {@code y1}, scrolled with the wheel. */
    void render(GuiGraphicsExtractor g, int x0, int y0, int w, int y1) {
        Font font = c.font();
        int total = 0;
        for (Row r : ROWS) {
            total += r.isGroup() ? GROUP : ROW;
        }
        int max = Math.max(0, total - (y1 - y0));
        int off = c.scroll("rules:more", x0 - 8, y0, x0 + w + 6, y1, max);
        int ctrlW = controlWidth();
        c.clip(x0 - 8, y0, x0 + w + 2, y1);
        int y = y0 - off;
        int field = 0;
        for (Row r : ROWS) {
            if (r.isGroup()) {
                if (y + GROUP > y0 && y < y1) {
                    String title = r.label();
                    Ui.text(g, font, title, x0, y + 4, Ui.MUTED, false);
                    Ui.fill(g, x0 + font.width(title) + 6, y + 8, x0 + w, y + 9, Ui.alpha(Ui.PAPER, 0.08F));
                }
                y += GROUP;
                continue;
            }
            ConsoleScreen.Enter e = enter(Math.min(field++, 8));
            if (e.vis() && y + ROW > y0 && y < y1) {
                row(g, r, x0 + e.dx(), y, w, ctrlW);
            }
            y += ROW;
        }
        c.unclip();
        c.scrollbar(g, x0 + w + 5, y0, y1, total, off, max);
    }

    /** One width for every number box: the widest value with its unit. */
    private int controlWidth() {
        Font font = c.font();
        int need = c.toggleWidth();
        for (Row r : ROWS) {
            if (!r.isGroup() && r.kind() != Kind.SWITCH) {
                String unit = unit(r.kind());
                need = Math.max(need, font.width(format(r, r.max())) + (unit == null ? 0 : font.width(unit) + 4) + 10);
            }
        }
        return need;
    }

    private static String unit(Kind kind) {
        return switch (kind) {
            case BLOCKS -> tr("console.rules.more.unit.blocks");
            case PERCENT -> tr("console.rules.more.unit.percent");
            case MINUTES -> tr("console.rules.more.unit.minutes");
            default -> null;
        };
    }

    private static String format(Row r, int v) {
        return r.kind() == Kind.TIME ? Ui.mmss(v) : String.valueOf(v);
    }

    /** Label on the left (a small "i": its hover explains the row), the change dot before it, the control on the right. */
    private void row(GuiGraphicsExtractor g, Row r, int x, int y, int w, int ctrlW) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        boolean off = locked(r);
        if (c.mouseIn(x - 6, y, x + w, y + ROW)) {
            Ui.fill(g, x - 6, y, x + w, y + ROW, Ui.alpha(Ui.PAPER, 0.035F));
        }
        widgets.changeDot(g, changed(r), x - 5, y + 7);
        boolean toggle = r.kind() == Kind.SWITCH;
        int cw = toggle ? c.toggleWidth() : ctrlW;
        int cx = x + w - cw + c.shakeX("more:" + r.key());
        int value = r.get().applyAsInt(d);
        String note = r.zeroOff() && value == 0 ? tr("console.rules.more.off_note") : null;
        int noteW = note == null ? 0 : font.width(note) + 6;
        String label = Ui.fit(font, r.label(), w - cw - noteW - 12);
        Ui.text(g, font, label, x, y + 4, off ? Ui.MUTED : Ui.PAPER, false);
        int ix = x + font.width(label) + 4;
        Ui.fill(g, ix, y + 5, ix + 1, y + 6, Ui.DIM);
        Ui.fill(g, ix, y + 7, ix + 1, y + 11, Ui.DIM);
        if (note != null) {
            Ui.text(g, font, note, cx - noteW, y + 4, Ui.DIM, false);
        }
        // The whole row answers a click on a locked control with the reason; drawn first, the control's own box wins.
        c.hit("more:" + r.key(), x - 6, y, x + w, y + ROW, () -> guard(r));
        if (toggle) {
            // The switch's own box sits on top of this one and takes the click while the row is open.
            c.hit("switch:more:" + r.key(), cx, y + 2, cx + cw, y + 14, () -> guard(r));
            c.toggle(g, "more:" + r.key(), cx, y + 2, cw, 12, value != 0, off, on -> r.set().accept(RulesDraft.d(), on ? 1 : 0));
        } else {
            ConsoleScreen.NumSpec spec = new ConsoleScreen.NumSpec(r.label(), r.kind() == Kind.TIME, unit(r.kind()), r.min(), r.max());
            c.numBox(g, "more:" + r.key(), cx, y + 2, cw, 12, spec, value, off, true, v -> r.set().accept(RulesDraft.d(), v));
        }
        if (c.mouseIn(x - 6, y, cx - 2, y + ROW)) {
            widgets.tip(240, tr("console.rules.more." + r.key() + ".desc"));
        }
    }

    // ---------------------------------------------------------------- locking

    private static boolean locked(Row r) {
        return RuleWidgets.locked(r.key()) || isTiming(r.key()) && RulesDraft.d().wildcardsOff();
    }

    /** A click on a locked row states why it takes no input; an open row does nothing more. */
    private void guard(Row r) {
        if (!widgets.guard(r.key(), "more:" + r.key())) {
            return;
        }
        if (isTiming(r.key()) && RulesDraft.d().wildcardsOff()) {
            c.status(tr("console.rules.more.pace_off"), Ui.MAG);
            c.shake("more:" + r.key());
        }
    }
}
