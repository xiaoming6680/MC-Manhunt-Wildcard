package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Step 5, starting a round: the three steps of the README's quick start as three numbered plates, joined by a lime
 * line drawn through them once all three have landed, then the way out: "open console" (to the match page, where
 * the player joins a side) or "enter the world". The side picked on the first step is named under the first plate.
 */
final class StartAct implements Act {
    @Override
    public String chip() {
        return IntroScreen.tr("intro.step.start");
    }

    @Override
    public String title(IntroScreen s) {
        return IntroScreen.tr("intro.start.title");
    }

    @Override
    public String sub(IntroScreen s) {
        return IntroScreen.tr("intro.start.sub");
    }

    @Override
    public boolean done() {
        return true;
    }

    @Override
    public void render(IntroScreen s, GuiGraphicsExtractor g, Stage st, long t) {
        Font font = s.font();
        String[] texts = {
                IntroScreen.tr("intro.start.step1", HunterWildcardKeyBindings.openPanelKeyName()),
                IntroScreen.tr("intro.start.step2"),
                IntroScreen.tr("intro.start.step3")
        };
        boolean row = st.w() >= 360;
        int gap = 10;
        int pw = row ? (st.w() - 24 - gap * 2) / 3 : st.w() - 24;
        int ph = row ? Math.min(72, st.h() - 60) : Math.max(26, (st.h() - 60 - gap * 2) / 3);
        int top = st.y() + 12;
        int lineY = top + 14;
        int landed = 0;
        for (int i = 0; i < 3; i++) {
            int e = IntroScreen.enter(t, 3 + i * 2, 22);
            if (e == Integer.MIN_VALUE) {
                continue;
            }
            landed++;
            int x = row ? st.x() + 12 + i * (pw + gap) : st.x() + 12;
            int y = row ? top : top + i * (ph + gap);
            plate(s, g, x + e, y, pw, ph, i, texts[i], row);
        }
        if (row && landed == 3) {
            long lt = t - Math.round(12 * 2 * Ui.FRAME_MS);
            float grow = lt < 0 && !Ui.reduce() ? 0.0F : Ui.steps(lt, 1, 0.3F, 0.65F, 1.0F);
            int x1 = st.x() + 12 + pw - 6;
            int x2 = st.x() + 12 + 2 * (pw + gap) + 6;
            int end = x1 + Math.round((x2 - x1) * grow);
            for (int k = 0; k < 2; k++) {
                int cx = st.x() + 12 + (k + 1) * (pw + gap) - gap / 2;
                if (cx < end) {
                    Ui.chevron(g, cx - 2, lineY - 3, 1, Ui.LIME, 7);
                }
            }
        }
        int by = row ? top + ph + 14 : top + 3 * (ph + gap) + 4;
        buttons(s, g, st, by, t);
    }

    private void plate(IntroScreen s, GuiGraphicsExtractor g, int x, int y, int w, int h, int i, String text, boolean row) {
        Font font = s.font();
        Ui.plate(g, x, y, w, h, i == 0 ? Ui.PANEL2 : Ui.alpha(Ui.PANEL2, 0.7F), 4);
        Ui.fill(g, x + 6, y, x + 14, y + 2, i == 0 ? Ui.LIME : Ui.alpha(Ui.PAPER, 0.3F));
        String num = String.valueOf(i + 1);
        Ui.big(g, font, num, x + 6, y + 6, 3, i == 0 ? Ui.LIME : Ui.PAPER, true);
        int tx = x + 26;
        int tw = w - 32;
        int maxLines = Math.max(1, (h - 8) / 10);
        List<String> lines = Ui.wrap(font, text, tw, maxLines);
        for (int l = 0; l < lines.size(); l++) {
            Ui.text(g, font, lines.get(l), tx, y + 7 + l * 10, Ui.PAPER, false);
        }
        String side = s.side();
        if (i == 1 && side != null && row) {
            String team = IntroScreen.tr("console.team." + side);
            String note = IntroScreen.tr("intro.start.side_note", team);
            int ny = y + h - 13;
            if (ny > y + 7 + lines.size() * 10) {
                Ui.textFit(g, font, note, tx, ny, tw, "hunter".equals(side) ? Ui.HUNT : Ui.RUN, false);
            }
        }
    }

    /** "Open console" (primary) and "Enter the world", centred, with the replay note under them. */
    private static void buttons(IntroScreen s, GuiGraphicsExtractor g, Stage st, int y, long t) {
        long bt = t - Math.round(10 * 2 * Ui.FRAME_MS);
        if (bt < 0 && !Ui.reduce()) {
            return;
        }
        Font font = s.font();
        int rise = Math.round(Ui.steps(bt, 1, 8.0F, 3.0F, 0.0F));
        String console = IntroScreen.tr("intro.start.console", HunterWildcardKeyBindings.openPanelKeyName());
        String play = IntroScreen.tr("intro.start.play");
        int cw = IntroDraw.buttonWidth(font, console, true);
        int pw = IntroDraw.buttonWidth(font, play, false);
        int x = st.cx() - (cw + 8 + pw) / 2;
        y = Math.min(y, st.bottom() - 34) + rise;
        IntroDraw.button(s, g, "console", x, y, 16, console, true, s::openConsole);
        IntroDraw.button(s, g, "play", x + cw + 8, y, 16, play, false, s::onClose);
        Ui.textCentered(g, font, IntroScreen.tr("intro.start.replay_note"), st.cx(), y + 22, Ui.DIM, false);
    }
}
