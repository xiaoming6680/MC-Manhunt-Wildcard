package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/**
 * Step 4, keys: three keycaps for the console, the shop and the status card, each labelled with the key the player
 * has actually bound. Pressing the key (or clicking the cap) pushes the cap down, lights it lime and builds a small
 * picture of what the key opens under it, skeleton first, content next, colour last: the console's page index and
 * page, the shop's offer cards dropping in one frame apart, the status card sliding in (and out again on the next
 * press, as the key toggles it). The spectating and duel keys sit on a quiet line below (two where one is too narrow).
 */
final class KeysAct implements Act {
    private static final long NEVER = -100_000L;
    private static final String[] NAMES = {"intro.keys.console", "intro.keys.shop", "intro.keys.status"};
    private static final String[] DESCS = {"intro.keys.console_desc", "intro.keys.shop_desc", "intro.keys.status_desc"};
    private static final String[] SHOP_ICONS = {"bread", "apple", "pearl", "isword", "helmet", "potion_speed"};

    private final long[] pressedAt = {NEVER, NEVER, NEVER};
    private final int[] presses = new int[3];

    @Override
    public String chip() {
        return IntroScreen.tr("intro.step.keys");
    }

    @Override
    public String title(IntroScreen s) {
        return IntroScreen.tr("intro.keys.title");
    }

    @Override
    public String sub(IntroScreen s) {
        return IntroScreen.tr("intro.keys.sub");
    }

    @Override
    public boolean done() {
        return presses[0] > 0 && presses[1] > 0 && presses[2] > 0;
    }

    @Override
    public boolean keyPressed(IntroScreen s, KeyEvent input) {
        if (HunterWildcardKeyBindings.isPanelKey(input)) {
            press(0);
        } else if (HunterWildcardKeyBindings.isShopKey(input)) {
            press(1);
        } else if (HunterWildcardKeyBindings.isHudKey(input)) {
            press(2);
        } else {
            return false;
        }
        return true;
    }

    private void press(int i) {
        boolean before = done();
        pressedAt[i] = Ui.now();
        presses[i]++;
        Sfx.play(presses[i] == 1 ? Sfx.UNLOCK : Sfx.CLICK, presses[i] == 1 ? 0.5F : 0.45F);
        if (!before && done()) {
            Sfx.play(Sfx.CONFIRM, 0.5F);
        }
    }

    private static String keyName(int i) {
        return switch (i) {
            case 0 -> HunterWildcardKeyBindings.openPanelKeyName();
            case 1 -> HunterWildcardKeyBindings.shopKeyName();
            default -> HunterWildcardKeyBindings.hudKeyName();
        };
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        Font font = s.font();
        long now = Ui.now();
        int colW = st.w() / 3;
        int count = (presses[0] > 0 ? 1 : 0) + (presses[1] > 0 ? 1 : 0) + (presses[2] > 0 ? 1 : 0);
        String progress = IntroScreen.tr("intro.keys.progress", count, 3);
        Ui.textRight(g, font, progress, st.right() - 8, st.y() + 6, count == 3 ? Ui.LIME : Ui.MUTED, false);
        int bottomRow = st.bottom() - 16 * moreKeysRows(font, st);
        for (int i = 0; i < 3; i++) {
            int e = IntroScreen.enter(t, 3 + i, 16);
            if (e == Integer.MIN_VALUE) {
                continue;
            }
            column(s, g, i, st.x() + i * colW + e, st.y() + 14, colW, bottomRow - 6 - (st.y() + 14), now);
        }
        moreKeys(s, g, st, bottomRow);
    }

    private void column(IntroScreen s, GuiGraphicsExtractor g, int i, int x, int y, int w, int h, long now) {
        Font font = s.font();
        int cx = x + w / 2;
        long dt = now - pressedAt[i];
        boolean down = dt >= 0 && dt < 6 * Ui.FRAME_MS && !Ui.reduce();
        boolean lit = presses[i] > 0;
        float pop = Ui.pop(dt, Ui.POP);
        int kw = Math.max(30, font.width(keyName(i)) + 12);
        int kh = 28;
        int kx = cx - kw / 2;
        boolean hover = s.mouseIn(kx, y, kx + kw, y + kh);
        g.pose().pushMatrix();
        g.pose().translate(cx, y + kh / 2.0F);
        g.pose().scale(pop, pop);
        g.pose().translate(-cx, -(y + kh / 2.0F));
        IntroDraw.keycap(g, font, kx, y, kw, kh, keyName(i), down, lit);
        g.pose().popMatrix();
        if (hover && !lit) {
            Ui.frame(g, kx - 1, y - 1, kw + 2, kh + 2, Ui.LIME);
        }
        if (Ui.first(dt)) {
            s.fx().ring(kx, y, kw, kh, Ui.LIME, 0);
        }
        int index = i;
        s.hit("key:" + i, kx, y, kx + kw, y + kh, () -> press(index));
        String name = IntroScreen.tr(NAMES[i]);
        Ui.textCentered(g, font, name, cx, y + kh + 6, lit ? Ui.PAPER : Ui.MUTED, false);
        List<String> desc = Ui.wrap(font, IntroScreen.tr(DESCS[i]), w - 14, 2);
        for (int l = 0; l < desc.size(); l++) {
            Ui.textCentered(g, font, desc.get(l), cx, y + kh + 17 + l * 10, Ui.DIM, false);
        }
        int py = y + kh + 19 + desc.size() * 10;
        int ph = Math.min(46, y + h - py);
        int pw = Math.min(w - 20, 112);
        if (ph >= 22) {
            picture(s, g, i, cx - pw / 2, py, pw, ph, dt, lit);
        }
    }

    /** What the key opens, in miniature; dark and hatched until the key has been pressed once. */
    private void picture(IntroScreen s, GuiGraphicsExtractor g, int i, int x, int y, int w, int h, long dt, boolean lit) {
        Ui.plate(g, x, y, w, h, Ui.alpha(Ui.INK, 0.85F), 3);
        if (!lit) {
            Ui.stripes(g, x + 2, y + 2, w - 4, h - 4, Ui.alpha(Ui.PAPER, 0.04F), 0);
            Ui.textCentered(g, s.font(), "?", x + w / 2, y + h / 2 - 4, Ui.DIM, false);
            return;
        }
        // The picture builds from the press of the first time; later presses restart it, the status card toggles.
        switch (i) {
            case 0 -> console(g, x, y, w, h, dt);
            case 1 -> shop(g, x, y, w, h, dt);
            default -> status(s, g, x, y, w, h, dt);
        }
    }

    private static void console(GuiGraphicsExtractor g, int x, int y, int w, int h, long dt) {
        int nav = 26;
        Ui.fill(g, x + nav, y + 3, x + nav + 1, y + h - 3, Ui.alpha(Ui.PAPER, 0.1F));
        int bars = Ui.reduce() ? 5 : (int) Math.min(5, dt / Ui.FRAME_MS + 1);
        for (int b = 0; b < bars; b++) {
            int by = y + 5 + b * 7;
            if (by + 3 > y + h - 3) {
                break;
            }
            Ui.fill(g, x + 5, by, x + nav - 4, by + 3, b == 1 ? Ui.LIME : Ui.alpha(Ui.PAPER, 0.3F));
        }
        long ct = dt - Math.round(5 * Ui.FRAME_MS);
        if (ct < 0 && !Ui.reduce()) {
            return;
        }
        int off = Math.round(10 * (1 - Ui.remain(ct)));
        int cx = x + nav + 5 + off;
        int cw = w - nav - 10;
        Ui.fill(g, cx, y + 5, cx + Math.round(cw * 0.6F), y + 8, Ui.PAPER);
        for (int r = 0; r < 3; r++) {
            int ry = y + 13 + r * 8;
            if (ry + 5 > y + h - 3) {
                break;
            }
            Ui.fill(g, cx, ry, cx + Math.round(cw * (0.9F - r * 0.15F)), ry + 5, r == 0 ? Ui.alpha(Ui.HUNT, 0.6F) : Ui.alpha(Ui.PAPER, 0.15F));
        }
    }

    private static void shop(GuiGraphicsExtractor g, int x, int y, int w, int h, long dt) {
        int cols = 3;
        int rows = h >= 40 ? 2 : 1;
        int gap = 3;
        int cw = (w - 8 - gap * (cols - 1)) / cols;
        int ch = (h - 8 - gap * (rows - 1)) / rows;
        for (int n = 0; n < cols * rows; n++) {
            long ct = dt - Math.round(n * Ui.FRAME_MS);
            if (ct < 0 && !Ui.reduce()) {
                continue;
            }
            int drop = Math.round(Ui.steps(ct, 1, 6.0F, 2.0F, 0.0F));
            int cx = x + 4 + (n % cols) * (cw + gap);
            int cy = y + 4 + (n / cols) * (ch + gap) - drop;
            Ui.plate(g, cx, cy, cw, ch, Ui.PANEL2, 2);
            Icons.draw(g, SHOP_ICONS[n], cx + 2, cy + 2, 1);
            Ui.fill(g, cx + 2, cy + ch - 4, cx + 2 + Math.max(2, cw / 3 + n % 3 * 2), cy + ch - 2, Ui.LIME);
        }
    }

    private void status(IntroScreen s, GuiGraphicsExtractor g, int x, int y, int w, int h, long dt) {
        boolean shown = presses[2] % 2 == 1;
        float p = Ui.remain(dt, 0.62);
        float open = shown ? p : 1 - p;
        int cw = w - 12;
        int cx = x + 6 - Math.round((cw + 8) * (1 - open));
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        int team = "runner".equals(s.side()) ? Ui.RUN : Ui.HUNT;
        Ui.plate(g, cx, y + 5, cw, h - 10, Ui.PANEL2, 2);
        Ui.fill(g, cx, y + 6, cx + 2, y + h - 6, team);
        Ui.fill(g, cx + 6, y + 9, cx + Math.round(cw * 0.5F), y + 11, Ui.alpha(Ui.PAPER, 0.4F));
        Ui.fill(g, cx + 6, y + 15, cx + Math.round(cw * 0.85F), y + 18, Ui.PAPER);
        for (int i = 0; i < 3 && y + 22 + 6 <= y + h - 5; i++) {
            Icons.heart(g, cx + 6 + i * 9, y + 22, Ui.HEART);
        }
        g.disableScissor();
        if (!shown && p >= 0.99F) {
            Ui.textCentered(g, s.font(), IntroScreen.tr("intro.keys.status_hidden"), x + w / 2, y + h / 2 - 4, Ui.DIM, false);
        }
    }

    /** The quiet rows under the keys: one, or two where the spectating and the duel hints do not fit side by side. */
    private static int moreKeysRows(Font font, Stage st) {
        return spectateWidth(font) + 16 + duelWidth(font) <= st.w() - 16 ? 1 : 2;
    }

    private static int capWidth(Font font, String key) {
        return Math.max(12, font.width(key) + 6);
    }

    private static int spectateWidth(Font font) {
        return capWidth(font, HunterWildcardKeyBindings.previousTeammateKeyName()) + 2
                + capWidth(font, HunterWildcardKeyBindings.nextTeammateKeyName()) + 4 + font.width(IntroScreen.tr("intro.keys.spectate"));
    }

    private static int duelWidth(Font font) {
        return capWidth(font, HunterWildcardKeyBindings.duelWatchKeyName()) + 4 + font.width(IntroScreen.tr("intro.keys.duel"));
    }

    /**
     * The spectating keys and the duel stands key, as small caps with their meaning: on one line, or each on its own
     * line where they do not fit side by side (the English hints at the default GUI scale), so neither is dropped.
     */
    private static void moreKeys(IntroScreen s, GuiGraphicsExtractor g, Stage st, int y) {
        Font font = s.font();
        int room = st.w() - 16;
        int sw = spectateWidth(font);
        int dw = duelWidth(font);
        boolean oneLine = moreKeysRows(font, st) == 1;
        String z = HunterWildcardKeyBindings.previousTeammateKeyName();
        String xk = HunterWildcardKeyBindings.nextTeammateKeyName();
        String v = HunterWildcardKeyBindings.duelWatchKeyName();
        int x = st.cx() - (oneLine ? sw + 16 + dw : Math.min(sw, room)) / 2;
        IntroDraw.keycap(g, font, x, y, capWidth(font, z), 13, z, false, false);
        x += capWidth(font, z) + 2;
        IntroDraw.keycap(g, font, x, y, capWidth(font, xk), 13, xk, false, false);
        x += capWidth(font, xk) + 4;
        Ui.text(g, font, Ui.fit(font, IntroScreen.tr("intro.keys.spectate"), st.right() - 8 - x), x, y + 2, Ui.DIM, false);
        if (oneLine) {
            x = st.cx() - (sw + 16 + dw) / 2 + sw + 16;
        } else {
            x = st.cx() - Math.min(dw, room) / 2;
            y += 16;
        }
        IntroDraw.keycap(g, font, x, y, capWidth(font, v), 13, v, false, false);
        x += capWidth(font, v) + 4;
        Ui.text(g, font, Ui.fit(font, IntroScreen.tr("intro.keys.duel"), st.right() - 8 - x), x, y + 2, Ui.DIM, false);
    }
}
