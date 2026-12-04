package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.client.console.ConsoleFx;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The new-player tutorial: a cold open ({@link ColdOpen}) and five short steps, each a headline, one line and a toy
 * to play with instead of a text to read ({@link SidesAct}, {@link ChaseAct}, {@link DeckAct}, {@link KeysAct},
 * {@link StartAct}). {@link IntroGate} opens it the first time a player enters a world with the mod; the console's
 * Display page opens it again.
 *
 * <p>The frame keeps one layout for every step: the console's logo with the step count and the skip link, the headline,
 * the line under it, the stage and a footer with the step chips and the next button. Switching steps cuts to the new
 * stage with one inverted frame (no exit motion), the headline and the stage sliding in fast then slow, as the console
 * switches pages. Leaving the screen in any way (finishing, skipping, Esc, opening the console) marks the tutorial as
 * seen on this device.</p>
 */
public final class IntroScreen extends Screen {
    private record Hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
    }

    private final ColdOpen open = new ColdOpen();
    private final List<Act> acts = List.of(new SidesAct(), new ChaseAct(), new DeckAct(), new KeysAct(), new StartAct());
    private final ConsoleFx fx = new ConsoleFx();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Long> pressed = new HashMap<>();
    private long openedAt = Ui.now();
    /** Current step, -1 for the cold open. */
    private int act = -1;
    private int reached = -1;
    private long actAt;
    private boolean wasDone;
    private long doneAt = -100_000L;
    /** The side picked on the first step ("hunter" or "runner"), null until picked. */
    private String side;
    private int mouseX = -1;
    private int mouseY = -1;

    public IntroScreen() {
        super(Component.translatable("hunterwildcard.intro.title"));
    }

    // ---------------------------------------------------------------- for the steps

    public Font font() {
        return font;
    }

    long openedAt() {
        return openedAt;
    }

    int mouseX() {
        return mouseX;
    }

    int mouseY() {
        return mouseY;
    }

    boolean mouseIn(int x1, int y1, int x2, int y2) {
        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
    }

    /** Registers a click box for this frame; a click goes to the last box under the mouse (the one drawn on top). */
    void hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
        hits.add(new Hit(id, x1, y1, x2, y2, click));
    }

    /** When the box {@code id} was last clicked (for one inverted frame). */
    long pressedAt(String id) {
        return pressed.getOrDefault(id, -100_000L);
    }

    ConsoleFx fx() {
        return fx;
    }

    public String side() {
        return side;
    }

    void side(String value) {
        side = value;
    }

    static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }

    /**
     * Element {@code i} slides in from {@code dx} pixels right, two frames after element i - 1; MIN_VALUE before.
     * With reduced motion every element stands in place from the first frame. Public for the client tests.
     */
    public static int enter(long t, int i, int dx) {
        if (Ui.reduce()) {
            return 0;
        }
        long d = t - (long) (i * 2 * Ui.FRAME_MS);
        if (d < 0) {
            return Integer.MIN_VALUE;
        }
        return Math.round(dx * (1 - Ui.remain(d)));
    }

    // ---------------------------------------------------------------- navigation (public for the client tests)

    /** Current step: -1 while the cold open plays, then 0 to 4. */
    public int act() {
        return act;
    }

    public boolean actDone() {
        return act >= 0 && acts.get(act).done();
    }

    /** Ends the cold open's animation at once (as a click does). */
    public void skipOpening() {
        open.skip();
    }

    /** Moves the cold open to {@code ms} after it began (the client tests screenshot fixed moments of it). */
    public void seekOpening(long ms) {
        openedAt = Ui.now() - ms;
    }

    public void goTo(int index) {
        if (index == act || index < 0 || index >= acts.size()) {
            return;
        }
        act = index;
        reached = Math.max(reached, index);
        actAt = Ui.now();
        fx.clear();
        Act a = acts.get(index);
        a.enter(this);
        wasDone = a.done();
        Sfx.play(Sfx.TAB, 1.0F, 0.45F);
    }

    void next() {
        if (act < acts.size() - 1) {
            goTo(act + 1);
        } else {
            onClose();
        }
    }

    private void back() {
        if (act > 0) {
            goTo(act - 1);
        }
    }

    /** Leaves the tutorial for the console's match page, where the player joins a side. */
    void openConsole() {
        markSeen();
        if (minecraft != null) {
            minecraft.setScreen(ConsoleScreen.open());
            Sfx.open();
        }
    }

    /** GUI rectangle {x1, y1, x2, y2} of the click box {@code id} drawn last frame, or null (for the client tests). */
    public int[] hitRect(String id) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.id().equals(id)) {
                return new int[]{h.x1(), h.y1(), h.x2(), h.y2()};
            }
        }
        return null;
    }

    /**
     * Step 1's layout drawn last frame, for the client tests: {stage left, stage right, seam x halfway down the sides'
     * contents, hunters' name centre x, runners' name centre x, compass frame}; null on other steps.
     */
    public float[] sidesLayout() {
        return act == 0 ? ((SidesAct) acts.get(0)).layout() : null;
    }

    /** GUI position of the chase step's other dot (the fleeing runner or the chasing hunter), or null (client tests). */
    public float[] chaseTarget() {
        return act == 1 ? ((ChaseAct) acts.get(1)).target() : null;
    }

    private static void markSeen() {
        DisplayPreferences p = DisplayPreferences.get;
        if (!p.introSeen) {
            p.introSeen = true;
            p.save();
        }
    }

    // ---------------------------------------------------------------- screen

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        // Opaque throughout: behind a see-through backdrop the world's HUD (hotbar, chat) would show through the stage.
        g.fill(0, 0, width, height, Ui.INK);
        Ui.scanlines(g, 0, 0, width, height, 0x06FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        Ui.fade = 1.0F;
        if (act < 0) {
            open.render(this, g, width, height);
        } else {
            frame(g);
        }
        fx.draw(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void frame(GuiGraphicsExtractor g) {
        Font font = this.font;
        Act a = acts.get(act);
        long now = Ui.now();
        long t = now - actAt;
        boolean done = a.done();
        if (done && !wasDone) {
            doneAt = now;
        }
        wasDone = done;
        int cw = Math.min(width - 32, 520);
        int x0 = (width - cw) / 2;
        int fh = Math.min(height - 12, 320);
        int y0 = (height - fh) / 2;
        // The console's logo as the frame's mark, at the size it is painted for (so it stays sharp at every GUI
        // scale), the step count and the skip link on its middle.
        Ui.image(g, ConsoleScreen.LOGO, x0, y0 - 4, ConsoleScreen.LOGO_W, ConsoleScreen.LOGO_H, 0xFFFFFFFF);
        int my = y0 + 4;
        int lx = x0 + ConsoleScreen.LOGO_W + 8;
        Ui.spaced(g, font, "TUTORIAL", lx, my, Ui.DIM, 1);
        String count = String.format("%02d / %02d", act + 1, acts.size());
        Ui.text(g, font, count, lx + Ui.spacedWidth(font, "TUTORIAL", 1) + 8, my, Ui.MUTED, false);
        skipLink(g, x0 + cw, my);
        int ty = y0 + ConsoleScreen.LOGO_H + 1;
        String title = a.title(this);
        int e = enter(t, 0, 22);
        if (e != Integer.MIN_VALUE) {
            int k = Ui.scaleToFit(font, title, 2, cw);
            if (Ui.first(t, 3)) {
                Ui.big(g, font, title, x0 - 3 + e, ty, k, Ui.LIME, false);
            }
            Ui.big(g, font, title, x0 + e, ty, k, Ui.PAPER, true);
        }
        List<String> sub = Ui.wrap(font, a.sub(this), cw, 2);
        int e2 = enter(t, 1, 22);
        if (e2 != Integer.MIN_VALUE) {
            for (int i = 0; i < sub.size(); i++) {
                Ui.text(g, font, sub.get(i), x0 + e2, ty + 19 + i * 10, Ui.MUTED, false);
            }
        }
        int stageTop = ty + 21 + sub.size() * 10 + 4;
        int stageBottom = y0 + fh - 20;
        int e3 = enter(t, 2, 30);
        if (e3 != Integer.MIN_VALUE) {
            Act.Stage st = new Act.Stage(x0 + e3, stageTop, cw, stageBottom - stageTop);
            Ui.plate(g, st.x(), st.y(), st.w(), st.h(), Ui.first(t) ? Ui.PAPER : Ui.alpha(Ui.PANEL, 0.94F), 5);
            if (!Ui.first(t)) {
                a.render(this, g, st, t);
            }
        }
        int fy = y0 + fh - 13;
        chips(g, x0, fy, t);
        nextButton(g, a, x0 + cw, fy - 1, done);
    }

    private void skipLink(GuiGraphicsExtractor g, int right, int y) {
        Font font = this.font;
        String label = tr("intro.skip");
        String key = "ESC";
        int w = font.width(label) + 6 + font.width(key);
        int x = right - w;
        boolean hover = mouseIn(x - 2, y - 2, right + 2, y + 10);
        Ui.text(g, font, label, x, y, hover ? Ui.PAPER : Ui.MUTED, false);
        Ui.text(g, font, key, right - font.width(key), y, Ui.DIM, false);
        if (hover) {
            Ui.fill(g, x, y + 9, x + font.width(label), y + 10, Ui.PAPER);
        }
        hit("skip", x - 2, y - 2, right + 2, y + 10, this::onClose);
    }

    /** Step chips: the current one lime with its name, visited ones clickable, a lime corner on finished ones. */
    private void chips(GuiGraphicsExtractor g, int x0, int y, long t) {
        Font font = this.font;
        int x = x0;
        for (int i = 0; i < acts.size(); i++) {
            Act a = acts.get(i);
            boolean current = i == act;
            boolean seen = i <= reached;
            String num = String.format("%02d", i + 1);
            String label = current ? num + " " + a.chip() : num;
            int w = font.width(label) + 8;
            boolean hover = seen && !current && mouseIn(x, y, x + w, y + 12);
            int plate = current ? (Ui.first(t) ? Ui.PAPER : Ui.LIME) : hover ? Ui.HOVER : seen ? Ui.PANEL2 : Ui.PANEL;
            Ui.plate(g, x, y, w, 12, plate, 2);
            int ink = current ? Ui.INK : seen ? Ui.PAPER : Ui.DIM;
            Ui.text(g, font, label, x + 4, y + 2, ink, false);
            if (a.done() && !current) {
                Ui.fill(g, x + w - 4, y, x + w, y + 2, Ui.LIME);
            }
            if (seen && !current) {
                int index = i;
                hit("chip:" + i, x, y, x + w, y + 12, () -> goTo(index));
            }
            x += w + 3;
        }
    }

    /** Next ("skip step" while the step's toy is unplayed, "finish" on the last step); Enter does the same. */
    private void nextButton(GuiGraphicsExtractor g, Act a, int right, int y, boolean done) {
        Font font = this.font;
        boolean last = act == acts.size() - 1;
        String label = tr(last ? "intro.finish" : done ? "intro.next" : "intro.skip_step");
        boolean primary = done;
        int w = IntroDraw.buttonWidth(font, label, primary);
        int x = right - w;
        float pop = Ui.pop(Ui.now() - doneAt, Ui.POP);
        if (pop > 1.0F) {
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2.0F, y + 7);
            g.pose().scale(pop, pop);
            g.pose().translate(-(x + w / 2.0F), -(y + 7));
        }
        IntroDraw.button(this, g, "next", x, y, 14, label, primary, this::next);
        if (pop > 1.0F) {
            g.pose().popMatrix();
        }
        String hint = "ENTER";
        Ui.text(g, font, hint, x - 6 - font.width(hint), y + 3, Ui.DIM, false);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(click, doubled);
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (click.x() >= h.x1() && click.x() < h.x2() && click.y() >= h.y1() && click.y() < h.y2()) {
                pressed.put(h.id(), Ui.now());
                h.click().run();
                return true;
            }
        }
        if (act < 0) {
            open.skipOrStart(this);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int key = input.key();
        if (act >= 0 && acts.get(act).keyPressed(this, input)) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        boolean confirm = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE;
        if (act < 0) {
            if (confirm) {
                open.skipOrStart(this);
            }
            return true;
        }
        if (confirm || key == GLFW.GLFW_KEY_RIGHT) {
            pressed.put("next", Ui.now());
            next();
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT) {
            back();
            return true;
        }
        return super.keyPressed(input);
    }

    /** The tutorial has its own music while it is open (the lobby loop, quieter, fading in over two bars). */
    @Override
    public void added() {
        super.added();
        MusicDirector.cue(MusicDirector.Scene.INTRO);
    }

    @Override
    public void removed() {
        markSeen();
        MusicDirector.end(MusicDirector.Scene.INTRO);
        super.removed();
    }
}
