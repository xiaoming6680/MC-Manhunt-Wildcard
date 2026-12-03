package com.xiaoming.hunterwildcard.client.console;

import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FR;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.FIELDS;
import static com.xiaoming.hunterwildcard.client.console.RuleWidgets.tr;

import com.xiaoming.hunterwildcard.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The reach-a-location goal, right of the runners' large "Reach" (prototype {@code reachBlock}): two tabs, random spot
 * and my position, with an underline that slides fast-then-slow to the chosen one; below them the distance from spawn
 * (the server picks the spot when the round starts) or the coordinates recorded where the operator stood.
 *
 * <p>Switching tabs inverts the second row for one frame. Recording scrambles the digits for three frames, then lands
 * them with one inverted frame.</p>
 */
final class ReachBlock {
    private final ConsoleScreen c;
    private final RuleWidgets widgets;

    ReachBlock(RuleWidgets widgets) {
        this.widgets = widgets;
        this.c = widgets.c;
    }

    /** Width the block wants: its two tabs, or its second row, whichever is wider. */
    int need() {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        int tabs = font.width(tr("console.rules.reach.random")) + 6 + font.width(tr("console.rules.reach.here"));
        int row = "HERE".equals(d.reachMode)
                ? font.width(d.targetX + ", " + d.targetZ) + 4 + font.width(tr("console.rules.reach.update")) + 6
                : font.width(tr("console.rules.reach.from_spawn")) + 4 + font.width(String.valueOf(d.reachDistance)) + 2
                + font.width(tr("console.rules.reach.unit")) + 3 + 7;
        return Math.max(tabs, row);
    }

    private String[] labels(int w) {
        Font font = c.font();
        String random = tr("console.rules.reach.random");
        String here = tr("console.rules.reach.here");
        if (font.width(random) + 6 + font.width(here) <= w) {
            return new String[]{random, here};
        }
        return new String[]{tr("console.rules.reach.random_short"), tr("console.rules.reach.here_short")};
    }

    void render(GuiGraphicsExtractor g, int x, int y, int w, int col) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        boolean off = RuleWidgets.locked("reachMode");
        String[] modes = {"RANDOM", "HERE"};
        String[] labels = labels(w);
        int[][] pos = new int[2][];
        int mx = x;
        for (int i = 0; i < 2; i++) {
            pos[i] = new int[]{mx, font.width(labels[i])};
            mx += font.width(labels[i]) + 6;
        }
        int si = "HERE".equals(d.reachMode) ? 1 : 0;
        float bar = widgets.ease("reach", si, 0.5);
        for (int i = 0; i < 2; i++) {
            int px = pos[i][0];
            int pw = pos[i][1];
            boolean act = i == si;
            boolean hov = !off && !act && c.mouseIn(px - 1, y - 1, px + pw + 1, y + 9);
            Ui.text(g, font, labels[i], px, y, act ? c.acc(col) : hov ? Ui.PAPER : Ui.MUTED, false);
            String mode = modes[i];
            c.hit(px - 1, y - 1, px + pw + 1, y + 9, () -> {
                if (!widgets.guard("reachMode", "col:runner") || act) {
                    return;
                }
                RulesDraft.d().reachMode = mode;
                c.mark("reach");
                Sfx.play(Sfx.CLICK, 0.5F);
                if ("HERE".equals(mode)) {
                    recordHere();
                }
            });
        }
        float f = Math.max(0, Math.min(1, bar));
        int ux = Math.round(pos[0][0] + (pos[1][0] - pos[0][0]) * f);
        int uw = Math.round(pos[0][1] + (pos[1][1] - pos[0][1]) * f);
        Ui.fill(g, ux, y + 9, ux + uw, y + 10, c.acc(col));
        int ly = y + 12;
        boolean inv = Ui.first(c.t() - c.markT("reach"));
        if (inv) {
            Ui.plate(g, x - 1, ly - 1, w + 2, 10, col, 1);
        }
        if ("HERE".equals(d.reachMode)) {
            here(g, x, ly, w, col, inv, off);
        } else {
            random(g, x, ly, col, inv);
        }
    }

    private void random(GuiGraphicsExtractor g, int x, int ly, int col, boolean inv) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        int tc = inv ? Ui.INK : Ui.MUTED;
        String prefix = tr("console.rules.reach.from_spawn");
        int rx = x + c.shakeX("mini:reachDist");
        Ui.text(g, font, prefix, rx, ly, tc, false);
        int nx = rx + font.width(prefix) + 4;
        nx += widgets.miniNum(g, "reachDist", nx, ly, inv ? Ui.INK : c.acc(col), FIELDS.get("reachDist").set()) + 2;
        String unit = tr("console.rules.reach.unit");
        Ui.text(g, font, unit, nx, ly, tc, false);
        nx += font.width(unit) + 3;
        widgets.miniArrows(g, "reachDist", nx, ly - 1, 100, FIELDS.get("reachDist").set());
        if (c.mouseIn(x, ly - 1, nx + 7, ly + 9)) {
            widgets.tip(240, tr("console.rules.reach.random_tip", d.reachDistance), tr("console.rules.reach.win_tip", d.targetRadius));
        }
    }

    private void here(GuiGraphicsExtractor g, int x, int ly, int w, int col, boolean inv, boolean off) {
        Font font = c.font();
        ModConfig d = RulesDraft.d();
        long rd = c.t() - c.markT("reachRec");
        boolean scramble = rd >= 0 && rd < 3 * FR && !Ui.reduce();
        boolean land = Ui.first(rd - (long) (3 * FR));
        String sv = scramble ? jumble(d.targetX, rd) + ", " + jumble(d.targetZ, rd) : d.targetX + ", " + d.targetZ;
        String update = tr("console.rules.reach.update");
        int bw = font.width(update) + 6;
        int sw = font.width(sv);
        if (land) {
            Ui.plate(g, x - 1, ly - 1, sw + 2, 10, c.acc(col), 1);
        }
        Ui.text(g, font, Ui.fit(font, sv, w - bw - 4), x, ly, land || inv ? Ui.INK : scramble ? c.acc(col) : Ui.PAPER, false);
        int bx = x + Math.min(sw, w - bw - 4) + 4;
        boolean hov = !off && c.mouseIn(bx, ly - 1, bx + bw, ly + 9);
        boolean pressed = c.t() - c.markT("reachRec") < 2 * FR;
        Ui.plate(g, bx, ly - 1, bw, 10, pressed ? Ui.PAPER : hov ? c.acc(Ui.LIME) : Ui.PANEL2, 1);
        Ui.text(g, font, update, bx + 3, ly, pressed || hov ? Ui.INK : off ? Ui.DIM : Ui.PAPER, false);
        c.hit(bx, ly - 1, bx + bw, ly + 9, () -> {
            if (widgets.guard("reachMode", "col:runner")) {
                recordHere();
            }
        });
        if (c.mouseIn(x, ly - 1, bx + bw, ly + 9)) {
            widgets.tip(240, tr("console.rules.reach.here_tip", d.targetX, d.targetY, d.targetZ, dimName(d.targetDimension)),
                    tr("console.rules.reach.update_tip"), tr("console.rules.reach.win_tip", d.targetRadius));
        }
    }

    /** Digits of {@code n} replaced by a frame-stepped scramble. */
    private static String jumble(int n, long rd) {
        String s = String.valueOf(n);
        long frame = (long) (rd / FR);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            out.append(Character.isDigit(ch) ? (char) ('0' + (int) ((frame * 7 + i * 3 + 5) % 10)) : ch);
        }
        return out.toString();
    }

    private void recordHere() {
        if (Minecraft.getInstance().player == null) {
            c.status(tr("console.rules.reach.no_player"), Ui.MAG);
            return;
        }
        RulesDraft.recordHere();
        ModConfig d = RulesDraft.d();
        c.mark("reachRec");
        c.status(tr("console.rules.reach.recorded", d.targetX, d.targetZ, dimName(d.targetDimension)), Ui.LIME);
    }

    private static String dimName(String id) {
        return switch (id) {
            case "minecraft:overworld" -> tr("console.rules.dim.overworld");
            case "minecraft:the_nether" -> tr("console.rules.dim.the_nether");
            case "minecraft:the_end" -> tr("console.rules.dim.the_end");
            default -> id;
        };
    }
}
