package com.xiaoming.hunterwildcard.client.title;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.intro.IntroLogo;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.Rhythm;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The mod's look for the game's own title screen. The screen stays the vanilla {@link TitleScreen} with its own
 * buttons, so everything they do (worlds, servers, Realms, options, quitting, the demo, a disabled multiplayer, buttons
 * other mods add) works as before; only the drawing is ours ({@code TitleScreenMixin} hands it over) and the buttons
 * are moved into our layout:
 *
 * <ul>
 * <li>the text buttons, row by row as the game laid them out, become a column of slanted plates under the logo, a
 * row's buttons sharing its width; they stay the click and keyboard-focus targets, we only draw them;</li>
 * <li>the icon buttons (language, accessibility, friends) go to the top right corner and the copyright line to the
 * bottom right, both still drawn by the game;</li>
 * <li>the music switch sits left of the icons when this build carries the music.</li>
 * </ul>
 *
 * <p>The first title after loading takes over from the loading screen ({@link TitleRelay}) and builds up over the
 * entrance track's lead-in ({@link TitleClock}); the world behind is {@link TitleScene}. Before the entrance has
 * settled, a click or key press settles it and does nothing else. The look can be switched off on the console's display
 * page; the vanilla screen comes back the next time the title opens.</p>
 */
public final class TitleSkin {
    /** Implemented by {@code TitleScreenMixin}: the skin a title screen carries, if any. */
    public interface Holder {
        TitleSkin hunterwildcard$skin();

        void hunterwildcard$setSkin(TitleSkin skin);
    }

    private static final int ICON_GAP = 4;
    /** The music switch's indicator before its label: 2 pixels wide, 4 pixels to the label. */
    private static final int MUSIC_MARK = 6;
    /** The first title of the session takes over from the loading screen; later ones do not. */
    private static boolean relayed;

    private final TitleScreen screen;
    private final TitleClock clock;
    private final TitleScene scene = new TitleScene();
    private final String modLine;
    private final String gameLine;
    private TitleLayout layout = TitleLayout.of(320, 240);
    private final List<List<AbstractWidget>> rows = new ArrayList<>();
    private final List<AbstractWidget> icons = new ArrayList<>();
    private final List<AbstractWidget> others = new ArrayList<>();
    private int rowStep = TitleLayout.ROW_H + TitleLayout.ROW_GAP;
    private int rowH = TitleLayout.ROW_H;
    /** The music switch: {x, y, w, h}, or null when this build has no music. */
    private int[] musicSwitch;
    private AbstractWidget hovered;
    /** The label of the button lit on the last frame, for the tests. */
    private String litLabel = "";

    private TitleSkin(TitleScreen screen, TitleClock clock) {
        this.screen = screen;
        this.clock = clock;
        String version = FabricLoader.getInstance().getModContainer(HunterWildcardMod.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
        modLine = tr("title.footer.mod", version);
        gameLine = "Minecraft " + SharedConstants.getCurrentVersion().name();
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen title) {
                attach(client, title, width, height);
            }
        });
    }

    /** The skin of a screen, for the tests; null for any other screen or a vanilla-looking title. */
    public static TitleSkin of(Screen screen) {
        return screen instanceof Holder holder ? holder.hunterwildcard$skin() : null;
    }

    private static void attach(Minecraft client, TitleScreen title, int width, int height) {
        Holder holder = (Holder) title;
        if (!DisplayPreferences.get.customTitle) {
            holder.hunterwildcard$setSkin(null);
            return;
        }
        TitleSkin skin = holder.hunterwildcard$skin();
        if (skin == null) {
            boolean relay = !relayed && client.getOverlay() != null;
            relayed = true;
            skin = new TitleSkin(title, new TitleClock(relay));
            holder.hunterwildcard$setSkin(skin);
        }
        skin.layout(width, height);
        // The screen's own event lists start empty on every init, so these never pile up.
        TitleSkin s = skin;
        ScreenMouseEvents.allowMouseClick(title).register((screen, click) -> s.allowClick(click));
        ScreenKeyboardEvents.allowKeyPress(title).register((screen, key) -> s.allowKey());
    }

    // ---------------------------------------------------------------- for the tests

    /** Shows the entrance at a fixed beat (null: the live clock again). */
    public static void freezeAt(Double beat) {
        TitleClock.frozen = beat;
    }

    public boolean relay() {
        return clock.relay();
    }

    public boolean settled() {
        return clock.settled();
    }

    public void settle() {
        clock.settle();
    }

    /** The label of the button lit on the last frame: the one under the mouse, else the focused one, else the first. */
    public String litLabel() {
        return litLabel;
    }

    /** The plate of the text button whose label is {@code label}: {x, y, w, h}, or null. */
    public int[] buttonRect(String label) {
        for (List<AbstractWidget> row : rows) {
            for (AbstractWidget w : row) {
                if (w.getMessage().getString().equals(label)) {
                    return new int[]{w.getX(), w.getY(), w.getWidth(), w.getHeight()};
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- layout

    private void layout(int width, int height) {
        layout = TitleLayout.of(width, height);
        rows.clear();
        icons.clear();
        others.clear();
        List<AbstractWidget> buttons = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget widget)) {
                continue;
            }
            if (widget instanceof SpriteIconButton) {
                icons.add(widget);
            } else if (widget instanceof Button && !(widget instanceof PlainTextButton)) {
                buttons.add(widget);
            } else {
                others.add(widget);
            }
        }
        buttons.sort(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX));
        for (AbstractWidget b : buttons) {
            if (rows.isEmpty() || Math.abs(rows.getLast().getFirst().getY() - b.getY()) > 4) {
                rows.add(new ArrayList<>());
            }
            rows.getLast().add(b);
        }
        // Rows 18 high with 4 between; squeezed when a mod adds so many that they would reach the footer.
        int room = layout.footerY() - 6 - layout.rowsY();
        rowStep = rows.isEmpty() ? 22 : Math.max(14, Math.min(TitleLayout.ROW_H + TitleLayout.ROW_GAP, (room + 4) / rows.size()));
        rowH = Math.min(TitleLayout.ROW_H, rowStep - 2);
        for (int r = 0; r < rows.size(); r++) {
            List<AbstractWidget> row = rows.get(r);
            int each = (layout.colW() - (row.size() - 1) * 4) / row.size();
            for (int i = 0; i < row.size(); i++) {
                AbstractWidget b = row.get(i);
                b.setX(layout.colX() + i * (each + 4));
                b.setY(layout.rowsY() + r * rowStep);
                b.setWidth(each);
                b.setHeight(rowH);
            }
        }
        int right = width - 6;
        int iconY = TitleLayout.MARQUEE_H + 5;
        for (AbstractWidget icon : icons) {
            right -= icon.getWidth();
            icon.setX(right);
            icon.setY(iconY);
            right -= ICON_GAP;
        }
        Font font = Minecraft.getInstance().font;
        if (MusicDirector.available()) {
            // The indicator and the longer label, 8 pixels clear on each side, plus the slant the slab leans by.
            int w = Math.max(font.width(tr("title.music.on")), font.width(tr("title.music.off"))) + MUSIC_MARK + 16
                    + slant(14);
            int logoRight = Math.round(layout.logoX() + IntroLogo.W * layout.k());
            // Beside the icons when the logo leaves room there, otherwise in the bottom right corner above the copyright.
            musicSwitch = right - w >= logoRight + 4 ? new int[]{right - w, iconY + 3, w, 14}
                    : new int[]{width - 6 - w, layout.footerY() - 7, w, 14};
        } else {
            musicSwitch = null;
        }
        for (AbstractWidget other : others) {
            if (other instanceof PlainTextButton) {
                other.setX(width - other.getWidth() - 4);
                other.setY(height - 12);
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Rhythm.Beat b = Rhythm.now();
        double beat = clock.beat();
        int w = layout.w();
        int h = layout.h();
        Ui.fill(g, 0, 0, w, h, Ui.INK);
        int shake = TitleRelay.shake(clock) + TitleScene.shake(clock);
        // The world zooms about the vanishing point (the beat punches of the build-up); the buttons and the footer do not.
        float zoom = TitleScene.zoom(clock);
        g.pose().pushMatrix();
        g.pose().translate(shake, 0);
        g.pose().translate(w / 2.0F, layout.horizon());
        g.pose().scale(zoom, zoom);
        g.pose().translate(-w / 2.0F, -layout.horizon());
        scene.back(g, font, clock, layout, b);
        TitleRelay.render(g, clock, layout);
        scene.logo(g, font, clock, layout, b);
        g.pose().popMatrix();
        if (TitleScene.impact(clock)) {
            // The impact frame is paper and ink only.
            return;
        }
        buttons(g, font, mouseX, mouseY);
        if (beat >= TitleClock.FOOTER) {
            long dt = clock.sinceBeat(TitleClock.FOOTER);
            int rise = Math.round(Ui.steps(dt, 1, 6.0F, 2.0F, 0.0F));
            footer(g, font, rise);
            for (AbstractWidget icon : icons) {
                icon.extractRenderState(g, mouseX, mouseY, partial);
            }
            for (AbstractWidget other : others) {
                other.extractRenderState(g, mouseX, mouseY, partial);
            }
            musicSwitch(g, font, mouseX, mouseY);
        }
        if (clock.relay() && beat > TitleClock.HOLD && beat < TitleClock.MAIN) {
            skipHint(g, font, w, h);
        }
    }

    /**
     * The text buttons as slanted plates. Before the drop each row's outline is traced in, one row every half beat;
     * from the drop on the rows themselves slam in, one every half beat. One button is lit at a time: the one under the
     * mouse, else the one with the keyboard focus, else Singleplayer.
     */
    private void buttons(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        boolean ready = clock.settled();
        AbstractWidget over = null;
        AbstractWidget focused = null;
        for (List<AbstractWidget> row : rows) {
            for (AbstractWidget wdg : row) {
                if (wdg.active && ready && Ui.inside(mouseX, mouseY, wdg.getX(), wdg.getY(), wdg.getWidth(), wdg.getHeight())) {
                    over = wdg;
                }
                if (wdg.active && wdg.isFocused()) {
                    focused = wdg;
                }
            }
        }
        AbstractWidget primary = rows.isEmpty() ? null : rows.getFirst().getFirst();
        AbstractWidget lit = over != null ? over : focused != null ? focused : primary;
        litLabel = lit == null ? "" : lit.getMessage().getString();
        double step = rowStep();
        for (int r = 0; r < rows.size(); r++) {
            long dt = clock.sinceBeat(TitleClock.MAIN + r * step);
            if (dt < 0) {
                outline(g, r);
                continue;
            }
            int slide = Math.round(Ui.steps(dt, 1, 24.0F, 8.0F, 2.0F, 0.0F));
            boolean arrive = Ui.first(dt);
            for (AbstractWidget wdg : rows.get(r)) {
                plate(g, font, wdg, slide, wdg == lit && wdg.active, arrive);
            }
        }
        if (over != hovered) {
            if (over != null) {
                Sfx.hover();
            }
            hovered = over;
        }
    }

    /** Beats between two rows, for both the outlines and the rows: half a beat, a quarter when a mod adds many rows. */
    private double rowStep() {
        return rows.size() <= 5 ? 0.5 : 0.25;
    }

    /**
     * Row {@code r}'s outline before its plates arrive: traced in from the left over three frames from its beat after
     * the floor has unfolded, brighter on each beat of the riser.
     */
    private void outline(GuiGraphicsExtractor g, int r) {
        long dt = clock.sinceBeat(Math.ceil(clock.hit(TitleClock.FLOOR)) + r * rowStep());
        if (dt < 0) {
            return;
        }
        long pulse = clock.sinceRiser();
        float a = pulse >= 0 && pulse < 3 * Ui.FRAME_MS ? 0.9F : 0.45F;
        float traced = Ui.steps(dt, 1, 0.35F, 0.7F, 1.0F);
        for (AbstractWidget wdg : rows.get(r)) {
            int h = wdg.getHeight();
            int x = wdg.getX() - slant(h) / 2;
            int w = wdg.getWidth();
            g.enableScissor(x, wdg.getY(), x + Math.round((w + slant(h)) * traced), wdg.getY() + h);
            slabOutline(g, x, wdg.getY(), w, h, Ui.alpha(Ui.LIME, a));
            g.disableScissor();
        }
    }

    /** The edge of {@link Ui#slab}: its top and bottom rows and one pixel at each end of the rows between. */
    private static void slabOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        for (int r = 0; r < h; r++) {
            int o = (h - 1 - r) / 2;
            if (r == 0 || r == h - 1) {
                Ui.fill(g, x + o, y + r, x + w + o, y + r + 1, color);
            } else {
                Ui.fill(g, x + o, y + r, x + o + 1, y + r + 1, color);
                Ui.fill(g, x + w + o - 1, y + r, x + w + o, y + r + 1, color);
            }
        }
    }

    /**
     * A button's plate, centred on the button as the eye sees it: a slab leans right by {@link #slant} pixels over its
     * height, so it starts half of that left of the button and ends half of it past the button's right edge. The lit
     * button is lime; a plate shows paper for the frame it arrives on.
     */
    private void plate(GuiGraphicsExtractor g, Font font, AbstractWidget wdg, int dx, boolean lit, boolean arrive) {
        int y = wdg.getY();
        int w = wdg.getWidth();
        int h = wdg.getHeight();
        int x = wdg.getX() + dx - slant(h) / 2;
        Ui.fade = wdg.active ? 1.0F : 0.4F;
        int fill = arrive ? Ui.PAPER : lit ? Ui.LIME : Ui.alpha(Ui.PANEL2, 0.94F);
        Ui.slab(g, x, y, w, h, fill);
        String label = Ui.fit(font, wdg.getMessage().getString(), w - 16);
        int ty = y + (h - 8) / 2;
        int ink = arrive || lit ? Ui.INK : wdg.active ? Ui.PAPER : Ui.MUTED;
        Ui.text(g, font, label, Ui.slabCenterX(font, label, x, y, w, h, ty, 1), ty, ink, false);
        Ui.fade = 1.0F;
    }

    /** How far right the top row of a slab of height {@code h} stands over its bottom row ({@link Ui#slab}). */
    private static int slant(int h) {
        return (h - 1) / 2;
    }

    /** The game's and the mod's versions, one per line, bottom left, on an ink plate over the floor. */
    private void footer(GuiGraphicsExtractor g, Font font, int rise) {
        int y = layout.footerY() + rise;
        int w = Math.max(font.width(gameLine), font.width(modLine));
        Ui.plate(g, 2, y - 3, w + 10, 23, Ui.alpha(Ui.INK, 0.85F), 3);
        Ui.text(g, font, gameLine, 6, y, Ui.MUTED, false);
        Ui.text(g, font, modLine, 6, y + 10, Ui.PAPER, false);
    }

    private void musicSwitch(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        if (musicSwitch == null) {
            return;
        }
        int[] r = musicSwitch;
        boolean on = DisplayPreferences.get.modMusic;
        boolean over = Ui.inside(mouseX, mouseY, r[0], r[1], r[2], r[3]);
        // Narrower by its slant, so the slab fills exactly its box.
        int inner = r[2] - slant(r[3]);
        Ui.slab(g, r[0], r[1], inner, r[3], over ? Ui.HOVER : Ui.alpha(Ui.PANEL2, 0.94F));
        String label = tr(on ? "title.music.on" : "title.music.off");
        // The indicator and the label as one group, centred in the slab on the rows the label sits on: the label
        // centred as the buttons' labels are (rounded once), then moved right by half the indicator.
        int ty = r[1] + 3;
        int tx = Ui.slabCenterX(font, label, r[0], r[1], inner, r[3], ty, 1) + MUSIC_MARK / 2;
        Ui.fill(g, tx - MUSIC_MARK, r[1] + 3, tx - MUSIC_MARK + 2, r[1] + r[3] - 3, on ? Ui.LIME : Ui.DIM);
        Ui.text(g, font, label, tx, ty, on ? Ui.PAPER : Ui.MUTED, false);
    }

    /** The skip line on a small ink plate, bottom centre, while the entrance plays. */
    private static void skipHint(GuiGraphicsExtractor g, Font font, int w, int h) {
        String hint = Ui.fit(font, tr("title.skip"), w - 32);
        int tw = font.width(hint);
        int x = (w - tw) / 2;
        Ui.plate(g, x - 6, h - 17, tw + 12, 13, Ui.alpha(Ui.INK, 0.85F), 2);
        Ui.text(g, font, hint, x, h - 14, Ui.MUTED, false);
    }

    // ---------------------------------------------------------------- input

    /** A click before the entrance has settled only settles it; the music switch is ours. */
    private boolean allowClick(MouseButtonEvent click) {
        if (!clock.settled()) {
            clock.settle();
            return false;
        }
        int[] r = musicSwitch;
        if (r != null && Ui.inside(click.x(), click.y(), r[0], r[1], r[2], r[3])) {
            DisplayPreferences.get.modMusic = !DisplayPreferences.get.modMusic;
            DisplayPreferences.get.save();
            Sfx.play(Sfx.CLICK, 0.55F);
            return false;
        }
        return true;
    }

    private boolean allowKey() {
        if (!clock.settled()) {
            clock.settle();
            return false;
        }
        return true;
    }

    static String tr(String key, Object... args) {
        return Component.translatable(HunterWildcardMod.MOD_ID + "." + key, args).getString();
    }
}
