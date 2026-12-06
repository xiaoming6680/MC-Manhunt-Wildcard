package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FIELDS;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FR;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.HOVER_PLATE;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.locked;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.tr;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.wildcard.DrawWeighting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 02 Rules: the match set-up desk, ported from the approved prototype ({@code ui-prototype/index.html}, pageRules).
 * Presets on top; below them two facing columns, hunters (red) on the left and runners (blue) on the right. Each
 * column states its win condition as one line of large type with the key number in the team colour (arrows step it,
 * a click on it types a value in place), picks the goal with icon tiles, and sets lives (hearts for runners, see
 * {@link LivesRow}; a segmented switch and a stepper for hunters) and death drops. Then the wildcard pace
 * ({@link PaceSection}), the switch chips (the encounter cards chip also sets the trigger distance), and the draft
 * bar. The shared controls live in {@link RuleWidgets}. A link at the right end of the header switches everything under
 * the header to the "more settings" list ({@link MoreRules}) and back; it carries a change dot while that list has an
 * unapplied change. In a narrow window (854×480) every text stays whole: the preset buttons take widths that fit their
 * names, switches too narrow for their full labels show short ones, the drop switch follows its own row label, the
 * hunters' limited lives take a small number with ▲▼ and the switch chips leave out their icons.
 *
 * <p>Entrance: the columns slide in from both sides fast-then-slow; the frame they land their colour bars invert and
 * a diamond bursts on the seam; the goal tiles are stamped one per frame and the selection bar comes last. Picking a
 * goal pops the tile at its largest with an impact ring and a short line, shakes the column, blanks the headline for
 * two frames and stamps it back. Loading a preset writes the changed rules one after another, top to bottom. Edits
 * that are not allowed (not an operator, or a round-only rule during a round) are refused with a status message and
 * a shake of the control.</p>
 */
final class RulesPage {
    private static final float[] HEAD_POP = {1.22F, 1.08F, 1.02F, 1.0F};
    private static final int ICON_WELL = 0xFF24242C;
    private static final String[][] RUNNER_TILES = {{"DRAGON", "dragon"}, {"SURVIVE", "clock"}, {"COLLECT", "gem"}, {"REACH", "flag"}};
    private static final String[][] HUNTER_TILES = {{"ALL", "skull"}, {"ANY", "bheart"}, {"KILLS", "sword"}};
    /** Rules a preset may change, in the order its changes are written onto the page. */
    private static final String[] PRESET_ORDER = {"runnerWin", "hunterWin", "runnerLives", "hunterResp", "wildPace",
            "hunterDrop", "runnerDrop", "speedrunBoost", "shopOn"};
    private static final int PRESETS = 4;
    /** Room the ▲▼ of the trigger distance take on the encounter chip's state line, gap included. */
    private static final int TRIGGER_ARROWS = 10;
    /** What a switch chip takes besides its text: with the icon well, and without it on a narrow row. */
    private static final int CHIP_ICON = 28;
    private static final int CHIP_PAD = 8;

    /** One piece of a headline: a word in small (1) or large (2) type, a number rule, or the target item. */
    private sealed interface Seg permits Word, Num, Item {
    }

    private record Word(String text, int color, int size) implements Seg {
    }

    private record Num(String key, int color, int step) implements Seg {
    }

    private record Item(int color) implements Seg {
    }

    private final ConsoleScreen c;
    private final RuleWidgets widgets;
    private final LivesRow lives;
    private final ReachBlock reach;
    private final PaceSection pace;
    private final MoreRules more;
    /** True while the page shows the "more settings" list instead of the set-up desk. */
    private boolean moreOpen;
    private long rulesBase = -1;
    private int labelCol = 24;
    /** Where a switch chip's text starts: right of the icon well, or at the left edge on a narrow row. */
    private int chipText = 23;

    RulesPage(ConsoleScreen c) {
        this.c = c;
        this.widgets = new RuleWidgets(c);
        this.lives = new LivesRow(widgets);
        this.reach = new ReachBlock(widgets);
        this.pace = new PaceSection(widgets);
        this.more = new MoreRules(widgets);
    }

    void render(GuiGraphicsExtractor g) {
        long base = c.pageBase();
        if (rulesBase != base) {
            rulesBase = base;
            pace.sweep(base + (long) (14 * FR));
            widgets.resetEases();
            c.clearFx();
        }
        String right = !ConsoleScreen.op() ? tr("console.rules.read_only")
                : ConsoleScreen.inGame() ? tr("console.rules.locked_in_round") : null;
        c.pageHeader(g, "02", tr("console.tab.rules"), "RULES", right, Ui.MUTED, moreLinkReserve());
        if (!RulesDraft.ready()) {
            ConsoleScreen.Enter e = c.enter(1);
            if (e.vis()) {
                Ui.text(g, c.font(), tr("console.rules.waiting"), c.cx0() + e.dx(), 34, Ui.MUTED, false);
            }
            return;
        }
        moreLink(g);
        if (moreOpen) {
            more.render(g, c.cx0() + 6, 31, c.cw() - 14, c.gh() - 32);
            c.drawFx(g);
            c.draftBar(g);
            return;
        }
        // The labels on the left of each column row; the prototype's 24 pixels, wider only for longer words.
        labelCol = Math.max(24, widgets.maxWidth(tr("console.rules.label.goal"), tr("console.rules.label.lives"),
                tr("console.rules.label.respawn"), tr("console.rules.label.items")) + 6);
        int x0 = c.cx0();
        int cw = c.cw();
        int y = 31;
        presetRow(g, x0, y, cw);
        y += 18;
        int colW = (cw - 6) / 2;
        int colH = 92;
        ConsoleScreen.Enter hunters = c.enterFrom(2, -44);
        ConsoleScreen.Enter runners = c.enterFrom(2, 44);
        // While sliding in, the columns must not cross the page index on the left.
        c.clip(ConsoleScreen.LW + 2, y - 2, c.gw(), y + colH + 2);
        if (hunters.vis()) {
            teamColumn(g, "hunter", x0 + hunters.dx(), y, colW, colH, hunters);
        }
        if (runners.vis()) {
            teamColumn(g, "runner", x0 + colW + 6 + runners.dx(), y, colW, colH, runners);
        }
        c.unclip();
        // The frame the columns meet, a diamond bursts on the seam: largest first, gone in three frames.
        long sd = hunters.d() - (long) (7 * FR);
        if (sd >= 0 && sd < 4 * FR && !Ui.reduce()) {
            int r = Math.round(Ui.steps(sd, 1, 7, 4, 2, 0));
            if (r > 0) {
                Ui.diamond(g, x0 + colW + 3, y + 10, r, Ui.PAPER);
                Ui.diamond(g, x0 + colW + 3, y + 10, Math.max(0, r - 2), Ui.LIME);
            }
        }
        y += colH + 5;
        ConsoleScreen.Enter e4 = c.enter(4);
        if (e4.vis()) {
            pace.render(g, x0 + 5 + e4.dx(), y, cw - 5);
        }
        y += 40;
        ConsoleScreen.Enter e5 = c.enter(5);
        if (e5.vis()) {
            chips(g, x0 + e5.dx(), y, cw);
        }
        c.drawFx(g);
        c.draftBar(g);
    }

    // ---------------------------------------------------------------- more settings

    /** Room the link to the other view takes at the header's right end: the longer of its two words, the change dot, a gap. */
    private int moreLinkReserve() {
        return widgets.maxWidth(tr("console.rules.more.open"), tr("console.rules.more.back")) + 14;
    }

    /** "More settings" / "Basic settings" at the header's right end; the click inverts it for a frame and swaps the view. */
    private void moreLink(GuiGraphicsExtractor g) {
        ConsoleScreen.Enter e = c.enter(0);
        if (!e.vis()) {
            return;
        }
        Font font = c.font();
        String label = tr(moreOpen ? "console.rules.more.back" : "console.rules.more.open");
        int w = font.width(label);
        int x = c.cx0() + c.cw() - w;
        int y = 14;
        boolean hov = c.mouseIn(x - 2, y - 2, x + w + 2, y + 11);
        boolean inv = Ui.first(c.t() - c.markT("rules:more"));
        if (inv) {
            Ui.plate(g, x - 2, y - 2, w + 4, 12, Ui.PAPER, 1);
        }
        Ui.text(g, font, label, x, y, inv ? Ui.INK : hov ? Ui.PAPER : c.acc(Ui.LIME), false);
        Ui.fill(g, x, y + 9, x + w, y + 10, hov ? c.acc(Ui.LIME) : Ui.alpha(Ui.LIME, 0.35F));
        widgets.changeDot(g, !moreOpen && MoreRules.anyChanged(), x - 6, y + 3);
        if (hov && !moreOpen) {
            widgets.tip(200, tr("console.rules.more.tip"));
        }
        c.hit("rules:more", x - 2, y - 2, x + w + 2, y + 11, () -> {
            moreOpen = !moreOpen;
            c.mark("rules:more");
            if (moreOpen) {
                more.opened();
            }
            Sfx.play(Sfx.CLICK, 0.5F);
        });
    }

    // ---------------------------------------------------------------- presets

    private void presetRow(GuiGraphicsExtractor g, int x0, int y, int cw) {
        ConsoleScreen.Enter e = c.enter(1);
        if (!e.vis()) {
            return;
        }
        Font font = c.font();
        String label = tr("console.rules.presets");
        int x = x0 + e.dx() + c.shakeX("presets");
        Ui.text(g, font, label, x, y + 3, Ui.MUTED, false);
        int bx = x + font.width(label) + 8;
        int[] widths = presetWidths(font, cw - font.width(label) - 8 - 9);
        boolean off = !ConsoleScreen.op() || ConsoleScreen.inGame();
        for (int i = 0; i < PRESETS; i++) {
            int pw = widths[i];
            boolean act = RulesDraft.presetActive(i);
            boolean hov = !off && c.mouseIn(bx, y, bx + pw, y + 13);
            boolean inv = Ui.first(c.t() - c.markT("preset:" + i));
            Ui.plate(g, bx, y, pw, 13, inv ? Ui.PAPER : act ? Ui.INK : hov ? HOVER_PLATE : Ui.PANEL2, 2);
            if (act && !inv) {
                Ui.frame(g, bx, y, pw, 13, c.acc(Ui.LIME));
            }
            String name = tr("console.rules.preset." + i);
            Ui.textCentered(g, font, Ui.fit(font, name, pw - 6), bx + pw / 2, y + 3,
                    inv ? Ui.INK : act ? c.acc(Ui.LIME) : off ? Ui.DIM : Ui.PAPER, false);
            if (c.mouseIn(bx, y, bx + pw, y + 13)) {
                widgets.tip(180, presetDesc(i));
            }
            int index = i;
            int px = bx;
            c.hit(bx, y, bx + pw, y + 13, () -> pickPreset(index, px, y, pw));
            bx += pw + 3;
        }
    }

    /**
     * The preset buttons' widths in {@code room}: equal shares, or, when an equal share would cut a name and the names
     * fit together, each name's width plus an equal part of the room left.
     */
    private static int[] presetWidths(Font font, int room) {
        int[] need = new int[PRESETS];
        int sum = 0;
        boolean cut = false;
        for (int i = 0; i < PRESETS; i++) {
            need[i] = font.width(tr("console.rules.preset." + i)) + 6;
            sum += need[i];
            cut |= need[i] > room / PRESETS;
        }
        boolean shared = cut && sum <= room;
        int[] widths = new int[PRESETS];
        for (int i = 0; i < PRESETS; i++) {
            widths[i] = shared ? need[i] + (room - sum) / PRESETS : room / PRESETS;
        }
        return widths;
    }

    private static String presetDesc(int i) {
        return i == 2 ? tr("console.rules.preset.2.desc", RulesDraft.d().surviveBorderRadius) : tr("console.rules.preset." + i + ".desc");
    }

    private void pickPreset(int index, int x, int y, int w) {
        if (!ConsoleScreen.op()) {
            c.shake("presets");
            c.status(tr("console.rules.op_only"), Ui.MAG);
            return;
        }
        if (ConsoleScreen.inGame()) {
            c.shake("presets");
            c.status(tr("console.rules.preset_locked"), Ui.MAG);
            return;
        }
        c.mark("preset:" + index);
        c.fxRing(x, y, w, 13, Ui.LIME, 0);
        loadPreset(index);
        c.status(tr("console.rules.preset_loaded", tr("console.rules.preset." + index)), Ui.LIME);
    }

    /** Applies a preset and stamps each changed rule one after another, top to bottom, three frames apart. */
    private void loadPreset(int index) {
        Map<String, Object> before = new HashMap<>();
        for (String key : PRESET_ORDER) {
            before.put(key, RulesDraft.value(key));
        }
        RulesDraft.applyPreset(index);
        long now = c.t();
        int n = 0;
        for (String key : PRESET_ORDER) {
            Object after = RulesDraft.value(key);
            if (Objects.equals(before.get(key), after)) {
                continue;
            }
            long delay = (long) ((2 + n * 3) * FR);
            n++;
            switch (key) {
                case "runnerWin", "hunterWin" -> {
                    c.mark("tile:" + key + ":" + after, delay);
                    c.mark("sent:" + key, delay + (long) (2 * FR));
                }
                case "runnerLives" -> lives.presetChange((Integer) before.get(key), (Integer) after, now, delay);
                case "hunterResp", "wildPace", "hunterDrop", "runnerDrop" -> {
                    c.mark("seg:" + key, delay);
                    if ("wildPace".equals(key)) {
                        pace.sweep(now + delay);
                    }
                }
                default -> c.mark("chip:" + key, delay);
            }
        }
    }

    // ---------------------------------------------------------------- team columns

    private void teamColumn(GuiGraphicsExtractor g, String team, int x0, int y, int w, int h, ConsoleScreen.Enter ent) {
        Font font = c.font();
        boolean runner = "runner".equals(team);
        int col = ConsoleScreen.teamColor(team);
        int x = x0 + c.shakeX("col:" + team) + (runner
                ? c.shakeX("big:surviveTime") + c.shakeX("big:itemN") + c.shakeX("big:item")
                : c.shakeX("big:killTarget"));
        boolean landed = ent.d() >= 7 * FR || Ui.reduce();
        boolean contact = !Ui.reduce() && ent.d() >= 7 * FR && ent.d() < 8 * FR;
        Ui.plate(g, x, y, w, h, Ui.PANEL, 4);
        Ui.fill(g, x, y, x + w - 4, y + 2, contact ? Ui.PAPER : landed ? col : Ui.alpha(col, 0.5F));
        String title = tr("console.rules.col." + team);
        Ui.text(g, font, title, x + 6, y + 6, col, false);
        String micro = runner ? "RUNNERS" : "HUNTERS";
        int mw = Ui.spacedWidth(font, micro, 1);
        if (x + 12 + font.width(title) + mw < x + w - 6) {
            Ui.spaced(g, font, micro, x + w - 6 - mw, y + 6, Ui.DIM, 1);
        }
        widgets.changeDot(g, goalChanged(runner), x + 2, y + 21);
        goalHeadline(g, runner, x + 6, y + 17, w - 12);
        goalTiles(g, runner, x, y + 39);
        if (runner) {
            lives.render(g, x, y + 62, w, labelCol);
        } else {
            respawnRow(g, x, y + 62, w);
        }
        dropRow(g, team, x, y + 78, w);
    }

    /** The goal dot also lights for the goal's own numbers and target, so every pending change shows on the page. */
    private static boolean goalChanged(boolean runner) {
        if (!runner) {
            return RulesDraft.changed("hunterWin") || ("KILLS".equals(RulesDraft.value("hunterWin")) && RulesDraft.changed("killTarget"));
        }
        boolean goal = RulesDraft.changed("runnerWin");
        return switch (String.valueOf(RulesDraft.value("runnerWin"))) {
            case "SURVIVE" -> goal || RulesDraft.changed("surviveTime");
            case "COLLECT" -> goal || RulesDraft.changed("item") || RulesDraft.changed("itemN");
            case "REACH" -> goal || RulesDraft.changed("reachMode") || RulesDraft.changed("reachDist") || RulesDraft.changed("reachSpot");
            default -> goal;
        };
    }

    /** Goal tiles: stamped one per frame; the selection bar under them settles fast-then-slow on the picked tile. */
    private void goalTiles(GuiGraphicsExtractor g, boolean runner, int x, int ty) {
        String[][] tiles = runner ? RUNNER_TILES : HUNTER_TILES;
        String key = runner ? "runnerWin" : "hunterWin";
        int col = ConsoleScreen.teamColor(runner ? "runner" : "hunter");
        int ts = 18;
        long t0 = c.pageBase() + (long) ((runner ? 11 : 10) * FR);
        String current = String.valueOf(RulesDraft.value(key));
        int si = 0;
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i][0].equals(current)) {
                si = i;
            }
        }
        float bar = widgets.ease("sel:" + key, si, 0.5);
        int tx = x + 6 + labelCol;
        Ui.text(g, c.font(), tr("console.rules.label.goal"), x + 6, ty + 5, Ui.MUTED, false);
        for (int i = 0; i < tiles.length; i++) {
            iconTile(g, tx + i * (ts + 3), ty, ts, tiles[i][1], tiles[i][0].equals(current), col, key, tiles[i][0],
                    t0 + (long) (i * FR), runner);
        }
        if (c.t() >= t0 + tiles.length * FR || Ui.reduce()) {
            int bx = Math.round(tx + bar * (ts + 3));
            Ui.fill(g, bx, ty + ts + 1, bx + ts, ty + ts + 2, c.acc(col));
        }
    }

    /** Icon tile: stamped in one frame; selected is a team-colour rim around ink; a pick pops it at its largest. */
    private void iconTile(GuiGraphicsExtractor g, int x, int y, int s, String icon, boolean sel, int col, String key, String value,
                          long appearAt, boolean runner) {
        if (c.t() < appearAt && !Ui.reduce()) {
            return;
        }
        boolean off = locked(key);
        boolean hov = c.mouseIn(x, y, x + s, y + s);
        long mk = c.markT("tile:" + key + ":" + value);
        boolean inv = Ui.first(c.t() - appearAt) || Ui.first(c.t() - mk);
        float k = Ui.pop(c.t() - mk, Ui.POP_BIG);
        g.pose().pushMatrix();
        g.pose().translate(x + s / 2.0F, y + s / 2.0F);
        g.pose().scale(k, k);
        g.pose().translate(-s / 2.0F, -s / 2.0F);
        if (inv) {
            Ui.plate(g, 0, 0, s, s, Ui.PAPER, 3);
        } else if (sel) {
            Ui.plate(g, 0, 0, s, s, c.acc(col), 3);
            Ui.plate(g, 2, 2, s - 4, s - 4, Ui.INK, 2);
        } else {
            Ui.plate(g, 0, 0, s, s, hov && !off ? HOVER_PLATE : Ui.PANEL2, 3);
        }
        if (!sel && hov && !off && !inv) {
            Ui.frame(g, 0, 0, s, s, Ui.alpha(col, 0.8F));
        }
        float fade = Ui.fade;
        Ui.fade = sel || inv ? 1.0F : off ? 0.35F : 0.7F;
        Icons.draw(g, icon, (s - 16) / 2, (s - 16) / 2, 2);
        Ui.fade = fade;
        g.pose().popMatrix();
        if (hov) {
            widgets.tip(240, tr("console.rules.goal." + value));
        }
        String shakeKey = "col:" + (runner ? "runner" : "hunter");
        c.hit(x, y, x + s, y + s, () -> {
            if (!widgets.guard(key, shakeKey) || sel) {
                return;
            }
            if (runner) {
                RulesDraft.setRunnerWin(value);
            } else {
                RulesDraft.setHunterWin(value);
            }
            c.mark("tile:" + key + ":" + value);
            c.fxRing(x, y, s, s, col, 0);
            c.shake(shakeKey);
            c.fxDrop(x + s / 2, y - 1, y - 6, col, 0);
            c.mark("sent:" + key, (long) (2 * FR));
            Sfx.play(Sfx.CONFIRM, 0.55F);
        });
    }

    // ---------------------------------------------------------------- headline

    private List<Seg> goalSegs(boolean runner, int col) {
        ModConfig d = RulesDraft.d();
        if (runner) {
            return switch (RulesDraft.runnerWin(d)) {
                case "SURVIVE" -> List.of(new Word(tr("console.rules.head.survive"), Ui.PAPER, 2), new Num("surviveTime", col, 60));
                case "COLLECT" -> List.of(new Word(tr("console.rules.head.collect"), Ui.PAPER, 2), new Item(col));
                case "REACH" -> List.of(new Word(tr("console.rules.head.reach"), Ui.PAPER, 2));
                default -> List.of(new Word(tr("console.rules.head.defeat"), Ui.PAPER, 2), new Word(tr("console.rules.head.dragon"), col, 2));
            };
        }
        return switch (RulesDraft.hunterWin(d)) {
            case "ANY" -> List.of(new Word(tr("console.rules.head.any.small"), Ui.MUTED, 1), new Word(tr("console.rules.head.any.big"), col, 2));
            case "KILLS" -> List.of(new Word(tr("console.rules.head.kill"), Ui.PAPER, 2), new Num("killTarget", col, 1),
                    new Word(tr("console.rules.head.times"), Ui.PAPER, 1));
            default -> List.of(new Word(tr("console.rules.head.all.small"), Ui.MUTED, 1), new Word(tr("console.rules.head.all.big"), col, 2));
        };
    }

    private int segsWidth(List<Seg> segs) {
        Font font = c.font();
        int w = 0;
        for (Seg s : segs) {
            if (s instanceof Num n) {
                w += widgets.numWidth(n.key()) + 13 + 2;
            } else if (s instanceof Item) {
                w += 20;
            } else if (s instanceof Word word) {
                w += word.size() == 1 ? font.width(word.text()) + 3 : font.width(word.text()) * 2 + 2;
            }
        }
        return w;
    }

    /**
     * Longer languages: when the line would leave the column, the leading word drops to small type first, then every
     * word; numbers stay large. The Chinese line always fits and is never changed.
     */
    private List<Seg> fitSegs(List<Seg> segs, int max) {
        if (segsWidth(segs) <= max) {
            return segs;
        }
        List<Seg> lead = new ArrayList<>(segs);
        if (lead.getFirst() instanceof Word w && w.size() == 2) {
            lead.set(0, new Word(w.text(), w.color(), 1));
        }
        if (segsWidth(lead) <= max) {
            return lead;
        }
        return segs.stream().map(s -> s instanceof Word w ? (Seg) new Word(w.text(), w.color(), 1) : s).toList();
    }

    /** The win condition in large type; after a new goal it clears for two frames, then stamps back in place. */
    private void goalHeadline(GuiGraphicsExtractor g, boolean runner, int x, int y, int w) {
        String key = runner ? "runnerWin" : "hunterWin";
        int col = ConsoleScreen.teamColor(runner ? "runner" : "hunter");
        long d = c.t() - c.markT("sent:" + key);
        if (d >= -2 * FR && d < 0 && !Ui.reduce()) {
            Ui.fill(g, x, y + 15, x + Math.min(w, 60), y + 16, Ui.alpha(Ui.PAPER, 0.3F));
            return;
        }
        String goal = String.valueOf(RulesDraft.value(key));
        boolean collect = runner && "COLLECT".equals(goal);
        boolean toReach = runner && "REACH".equals(goal);
        int reserve = collect ? 1 + 8 + widgets.numWidth("itemN") + 13 : toReach ? 2 + reach.need() : 0;
        List<Seg> segs = fitSegs(goalSegs(runner, col), w + 6 - reserve);
        boolean inv = Ui.first(d);
        float k = Ui.pop(d, HEAD_POP);
        g.pose().pushMatrix();
        g.pose().translate(x, y + 8);
        g.pose().scale(k, k);
        g.pose().translate(-x, -(y + 8));
        if (inv) {
            Ui.plate(g, x - 3, y - 2, w + 6, 20, col, 2);
        }
        int used = headline(g, segs, x, y, inv);
        g.pose().popMatrix();
        // The goal's own parameters sit on the same line, right of the large type.
        if (collect) {
            int sx = x + used + 1;
            Ui.text(g, c.font(), "×", sx, y + 8, Ui.MUTED, false);
            widgets.bigNum(g, "itemN", sx + 8, y, col, 1);
        }
        if (toReach) {
            reach.render(g, x + used + 2, y - 1, w - used - 2, col);
        }
    }

    private int headline(GuiGraphicsExtractor g, List<Seg> segs, int x, int y, boolean inv) {
        Font font = c.font();
        int cx = x;
        for (Seg s : segs) {
            if (s instanceof Num n) {
                cx += widgets.bigNum(g, n.key(), cx, y, n.color(), n.step()) + 2;
            } else if (s instanceof Item item) {
                itemPicker(g, cx, y, item.color());
                cx += 20;
            } else if (s instanceof Word word) {
                int color = inv ? Ui.INK : word.color();
                if (word.size() == 1) {
                    Ui.text(g, font, word.text(), cx, y + 8, color, false);
                    cx += font.width(word.text()) + 3;
                } else {
                    Ui.big(g, font, word.text(), cx, y, 2, color, true);
                    cx += font.width(word.text()) * 2 + 2;
                }
            }
        }
        return cx - x;
    }

    /**
     * The target item as a large icon; a click opens the console's item list right under it. The stock dropdown box
     * is run fully transparent (text at alpha 0 is skipped, fills are invisible) and only while the mouse is over the
     * icon: its hit box is as wide as the list, and registering it only then keeps the click area to the icon itself
     * (hit boxes are rebuilt every frame from the current mouse position).
     */
    private void itemPicker(GuiGraphicsExtractor g, int x, int y, int col) {
        String id = RulesDraft.d().targetItemId;
        boolean off = locked("item");
        boolean hov = !off && c.mouseIn(x - 1, y - 1, x + 17, y + 17);
        if (hov) {
            Ui.frame(g, x - 1, y - 1, 18, 18, Ui.alpha(col, 0.8F));
        }
        Icons.draw(g, ItemChoices.icon(id), x, y, 2);
        if (off) {
            c.hit(x - 1, y - 1, x + 17, y + 17, () -> widgets.guard("item", "big:item"));
        } else if (hov) {
            List<ConsoleScreen.Option> options = ItemChoices.options();
            int listW = 70;
            for (ConsoleScreen.Option o : options) {
                listW = Math.max(listW, c.font().width(o.label()) + 23);
            }
            int lw = listW;
            float fade = Ui.fade;
            Ui.fade = 0.0F;
            c.dropBox(g, "item", x - 2, y - 2, lw, 20, options, id, false, v -> RulesDraft.d().targetItemId = v);
            Ui.fade = fade;
        }
        if (hov) {
            widgets.tip(240, tr("console.rules.item_tip", ItemChoices.label(id)), tr("console.rules.item_change"));
        }
    }

    // ---------------------------------------------------------------- hunter respawn, drops

    private void respawnRow(GuiGraphicsExtractor g, int x, int ly, int w) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        Ui.text(g, font, tr("console.rules.label.respawn"), x + 6, ly + 2, Ui.MUTED, false);
        widgets.changeDot(g, "hunterResp", x + 2, ly + 5);
        String[][] opts = {{"INF", tr("console.rules.resp.INF")}, {"LIM", tr("console.rules.resp.LIM")}};
        boolean lim = "LIM".equals(RulesDraft.hunterResp(d));
        int sx = x + 6 + labelCol;
        int room = x + w - 4 - sx;
        // In a narrow column the lives take the small number with ▲▼ of the runners' row instead of [−] n [+].
        boolean smallLives = lim && !widgets.labelsFit(opts, room - 4 - 47);
        int livesW = !lim ? 0 : smallLives ? 4 + font.width(String.valueOf(RulesDraft.hunterLives(d))) + 3 + 6 : 4 + 47;
        int segW = widgets.segWidth(opts, Math.min(52, room - livesW), room - livesW);
        widgets.segmented(g, "hunterResp", sx, ly, segW, 12, opts, RulesDraft::setHunterResp);
        int after = sx + segW + 4;
        if (smallLives) {
            int nw = widgets.miniNum(g, "hunterLives", after, ly + 2, Ui.PAPER, FIELDS.get("hunterLives").set());
            widgets.miniArrows(g, "hunterLives", after + nw + 3, ly + 1, 1, FIELDS.get("hunterLives").set());
            widgets.changeDot(g, "hunterLives", after - 2, ly - 3);
        } else if (lim) {
            widgets.stepper(g, "hunterLives", after, ly, 22, 1);
            widgets.changeDot(g, "hunterLives", after - 2, ly - 3);
        } else {
            String note = tr("console.rules.resp.wait", d.hunterRespawnSeconds);
            if (after + font.width(note) <= x + w - 4) {
                Ui.text(g, font, note, after, ly + 2, Ui.DIM, false);
            }
        }
        if (c.mouseIn(x + 6, ly - 2, sx + segW, ly + 14)) {
            widgets.tip(180, tr("console.rules.resp.desc", d.hunterRespawnSeconds, d.hunterRespawnPenaltySeconds));
        }
    }

    private void dropRow(GuiGraphicsExtractor g, String team, int x, int dy, int w) {
        Font font = c.font();
        String key = "runner".equals(team) ? "runnerDrop" : "hunterDrop";
        widgets.changeDot(g, key, x + 2, dy + 5);
        String[][] opts = {{"DROP", tr("console.rules.drop.DROP")},
                {"PARTIAL", tr("console.rules.drop.PARTIAL"), tr("console.rules.drop.PARTIAL.short")},
                {"KEEP", tr("console.rules.drop.KEEP")}};
        String label = tr("console.rules.label.items");
        int sx = x + 6 + labelCol;
        if (!widgets.labelsFit(opts, x + w - 4 - sx)) {
            // A narrow column: the switch follows its own label rather than the column's label width.
            sx = x + 6 + font.width(label) + 4;
        }
        int segW = widgets.segWidth(opts, 52, x + w - 4 - sx);
        Ui.text(g, font, label, x + 6, dy + 2, Ui.MUTED, false);
        widgets.segmented(g, key, sx, dy, segW, 12, opts, v -> RulesDraft.setDrop(team, v));
        int percent = RulesDraft.d().deathDropPartialPercent;
        String note = tr("console.rules.drop_note." + RulesDraft.value(key), percent);
        int after = sx + segW + 4;
        if (after + font.width(note) <= x + w - 4) {
            Ui.text(g, font, note, after, dy + 2, Ui.DIM, false);
        }
        if (c.mouseIn(x + 6, dy - 2, sx + segW, dy + 14)) {
            widgets.tip(180, tr("console.rules.drop_desc." + team, percent));
        }
    }

    // ---------------------------------------------------------------- switch chips

    private void chips(GuiGraphicsExtractor g, int x, int y, int cw) {
        ModConfig d = RulesDraft.d();
        boolean boost = RulesDraft.speedrunBoost(d);
        boolean shop = d.shopEnabled;
        boolean draw = d.adaptiveWildcardDraw;
        boolean encounter = d.encounterCards;
        String[] titles = {tr("console.rules.chip.boost"), tr("console.rules.chip.shop"), tr("console.rules.chip.adaptive_draw"),
                tr("console.rules.chip.encounter")};
        // While encounter cards are on, their chip states the trigger distance in place of "on", with ▲▼ to step it.
        String unit = tr("console.rules.chip.encounter_unit");
        String[] states = {tr(boost ? "console.rules.chip.on" : "console.rules.chip.off"),
                tr(shop ? "console.rules.chip.on" : "console.rules.chip.off"),
                tr(draw ? "console.rules.chip.on" : "console.rules.chip.off"),
                encounter ? d.encounterTriggerBlocks + " " + unit : tr("console.rules.chip.off")};
        int[] extra = {0, 0, 0, encounter ? TRIGGER_ARROWS : 0};
        int[] w = chipWidths(cw, 4, titles, states, extra, CHIP_ICON);
        // Too narrow for every title and state beside its icon: the chips leave the icon out.
        boolean compact = !chipsFit(w, titles, states, extra, CHIP_ICON);
        if (compact) {
            w = chipWidths(cw, 4, titles, states, extra, CHIP_PAD);
        }
        chipText = compact ? CHIP_PAD / 2 : 23;
        ruleChip(g, "speedrunBoost", x, y, w[0], 22, "pearl", titles[0], states[0], boost, () -> RulesDraft.setSpeedrunBoost(!boost),
                tr("console.rules.chip.boost_tip", d.piglinPearlChancePercent, d.blazeRodChancePercent));
        x += w[0] + 4;
        ruleChip(g, "shopOn", x, y, w[1], 22, "gem", titles[1], states[1], shop, () -> RulesDraft.d().shopEnabled = !shop,
                tr("console.rules.chip.shop_tip"));
        x += w[1] + 4;
        ruleChip(g, "adaptiveDraw", x, y, w[2], 22, "dice", titles[2], states[2], draw,
                () -> RulesDraft.d().adaptiveWildcardDraw = !draw,
                tr("console.rules.chip.adaptive_draw_tip", times(d.drawBehindWeightPercent), times(d.drawAheadWeightPercent),
                        DrawWeighting.TILT_AT));
        x += w[2] + 4;
        ruleChip(g, "encounterCards", x, y, w[3], 22, "xsword", titles[3], encounter ? "" : states[3], encounter,
                () -> RulesDraft.d().encounterCards = !encounter,
                tr("console.rules.chip.encounter_tip", d.encounterTriggerBlocks),
                tr("console.rules.chip.encounter_tip_end", d.encounterCalmSeconds, d.encounterSeparationBlocks, d.encounterCooldownSeconds),
                tr("console.rules.chip.encounter_tip_sight"));
        if (encounter) {
            triggerDistance(g, x, y, unit);
        }
        widgets.changeDot(g, "encounterTrigger", x + w[3] - 5, y + 2);
    }

    /**
     * The trigger distance on the state line of the encounter chip: the number (click to type it), its unit and ▲▼.
     * Drawn after the chip, so these take the click before the chip's own switch does.
     */
    private void triggerDistance(GuiGraphicsExtractor g, int x, int y, String unit) {
        Font font = c.font();
        int color = c.acc(Ui.LIME);
        int nx = x + chipText;
        nx += widgets.miniNum(g, "encounterTrigger", nx, y + 12, color, FIELDS.get("encounterTrigger").set()) + 2;
        Ui.text(g, font, unit, nx, y + 12, color, false);
        nx += font.width(unit) + 3;
        widgets.miniArrows(g, "encounterTrigger", nx, y + 11, 4, FIELDS.get("encounterTrigger").set());
    }

    /** A percentage as a factor without trailing zeros: 300 → "3", 25 → "0.25". */
    private static String times(int percent) {
        return percent % 100 == 0 ? Integer.toString(percent / 100) : Double.toString(percent / 100.0);
    }

    /**
     * Splits the chip row: each chip gets the width its title and state (plus {@code extra} pixels on the state line)
     * need and the room left over is shared equally; on a row too narrow for all of them, the width is shared in
     * proportion to need.
     */
    private int[] chipWidths(int cw, int gap, String[] titles, String[] states, int[] extra, int around) {
        Font font = c.font();
        int n = titles.length;
        int room = cw - gap * (n - 1);
        int[] need = new int[n];
        int sum = 0;
        for (int i = 0; i < n; i++) {
            need[i] = Math.max(font.width(titles[i]), font.width(states[i]) + extra[i]) + around;
            sum += need[i];
        }
        int[] w = new int[n];
        for (int i = 0; i < n; i++) {
            w[i] = sum <= room ? need[i] + (room - sum) / n : need[i] * room / sum;
        }
        return w;
    }

    /** True when every title and state shows whole on chips {@code w} wide that take {@code around} besides their text. */
    private boolean chipsFit(int[] w, String[] titles, String[] states, int[] extra, int around) {
        Font font = c.font();
        for (int i = 0; i < w.length; i++) {
            if (Math.max(font.width(titles[i]), font.width(states[i]) + extra[i]) > w[i] - around + 2) {
                return false;
            }
        }
        return true;
    }

    /**
     * Switch chip: on toggle the chip inverts for one frame, the icon pops, the state word climbs in from below in two
     * steps. Hovering it shows {@code desc}, one paragraph per string.
     */
    private void ruleChip(GuiGraphicsExtractor g, String key, int x0, int y, int w, int h, String icon, String title, String state,
                          boolean on, Runnable toggle, String... desc) {
        Font font = c.font();
        boolean off = locked(key);
        boolean hov = c.mouseIn(x0, y, x0 + w, y + h);
        long mk = c.markT("chip:" + key);
        boolean inv = Ui.first(c.t() - mk);
        int x = x0 + c.shakeX("chip:" + key);
        Ui.plate(g, x, y, w, h, inv ? Ui.PAPER : hov && !off ? Ui.PANEL2 : Ui.PANEL, 3);
        if (hov && !off && !inv) {
            Ui.frame(g, x, y, w, h, Ui.alpha(Ui.LIME, 0.6F));
        }
        if (chipText > CHIP_PAD) {
            Ui.fill(g, x + 3, y + 3, x + 19, y + 19, ICON_WELL);
            float k = Ui.pop(c.t() - mk, Ui.POP_BIG);
            g.pose().pushMatrix();
            g.pose().translate(x + 11, y + 11);
            g.pose().scale(k, k);
            g.pose().translate(-8, -8);
            float fade = Ui.fade;
            Ui.fade = on ? 1.0F : 0.35F;
            Icons.draw(g, icon, 0, 0, 2);
            Ui.fade = fade;
            g.pose().popMatrix();
        }
        int textW = w - chipText - 3;
        Ui.text(g, font, Ui.fit(font, title, textW), x + chipText, y + 3, inv ? Ui.INK : Ui.PAPER, false);
        int dy = Ui.reduce() ? 0 : Math.round(Ui.steps(c.t() - mk, 1, 4, 2, 0));
        g.enableScissor(x + chipText - 1, y + 11, x + w - 2, y + 20);
        Ui.text(g, font, Ui.fit(font, state, textW), x + chipText, y + 12 + dy, on ? c.acc(Ui.LIME) : Ui.MUTED, false);
        g.disableScissor();
        widgets.changeDot(g, key, x + w - 5, y + 2);
        if (hov) {
            widgets.tip(180, desc);
        }
        c.hit(x, y, x + w, y + h, () -> {
            if (!widgets.guard(key, "chip:" + key)) {
                return;
            }
            toggle.run();
            c.mark("chip:" + key);
            Sfx.play(Sfx.CLICK, 0.5F);
        });
    }
}
