package com.xiaoming.hunterwildcard.client.shop;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The list a shop item opens when it needs a target: the teammate to recall, the runner to raid, the wildcard to play.
 * One row per choice (number, name, detail wrapped to at most three lines, the row growing with it); a click or the
 * row's number key sends the choice and closes the list. A title too long for large type is shown in normal type.
 * Closing it any other way sends an empty choice, so the server forgets the list and the item stays in the inventory.
 *
 * <p>Rows drop in one frame apart, a hovered row is framed in lime, and the chosen row is paper for one frame before
 * the list closes.</p>
 */
public final class ShopPickScreen extends Screen {
    private static final int ROW_H = 30;
    /** The most lines a row's detail wraps to; a longer one is cut with an ellipsis. */
    private static final int DETAIL_LINES = 3;
    private static final int GAP = 4;
    private static final long CLOSE_AFTER_MS = 80L;

    private record Hit(int x1, int y1, int x2, int y2, int index) {
    }

    private final ShopPayloads.Pick pick;
    private final List<Hit> hits = new ArrayList<>();
    private long openedAt;
    private int chosen = -1;
    private long chosenAt;
    private boolean answered;
    private int scroll;
    private int maxScroll;

    private ShopPickScreen(ShopPayloads.Pick pick) {
        super(Component.literal(HunterWildcardText.fromSpec(pick.title()).getString()));
        this.pick = pick;
    }

    static void open(ShopPayloads.Pick pick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        mc.setScreen(new ShopPickScreen(pick));
        Sfx.open();
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = Ui.now();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, Ui.alpha(Ui.INK, 0.8F));
        Ui.scanlines(g, 0, 0, width, height, 0x06FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        Font font = this.font;
        long t = Ui.now() - openedAt;
        int cw = contentWidth(width);
        int x0 = (width - cw) / 2;
        ShopCatalog.Offer offer = ShopCatalog.get(pick.itemId());
        Ui.spaced(g, font, "SELECT", x0, 14, Ui.DIM, 1);
        if (offer != null) {
            Ui.fill(g, x0, 25, x0 + 16, 41, 0xFF24242C);
            Icons.draw(g, offer.icon(), x0, 25, 2);
        }
        String title = titleLine(font, getTitle().getString(), width);
        int k = Ui.scaleToFit(font, title, 2, cw - 22);
        int ty = k == 2 ? 25 : 29;
        if (Ui.first(t, 3)) {
            Ui.big(g, font, title, x0 + 19, ty, k, Ui.LIME, false);
        }
        Ui.big(g, font, title, x0 + 22, ty, k, Ui.PAPER, true);
        Ui.fill(g, x0, 46, x0 + Math.round(cw * Ui.steps(t, 1, 0.3F, 0.7F, 1.0F)), 47, Ui.alpha(Ui.PAPER, 0.12F));
        int y0 = 52;
        int y1 = height - 20;
        List<List<String>> details = new ArrayList<>();
        int contentH = -GAP;
        for (ShopPayloads.Option option : pick.options()) {
            List<String> lines = detailLines(font, HunterWildcardText.fromSpec(option.detail()).getString(), width);
            details.add(lines);
            contentH += rowHeight(lines) + GAP;
        }
        maxScroll = Math.max(0, contentH - (y1 - y0));
        scroll = Math.clamp(scroll, 0, maxScroll);
        g.enableScissor(x0 - 2, y0, x0 + cw + 2, y1);
        int rowTop = y0;
        for (int i = 0; i < pick.options().size(); i++) {
            int h = rowHeight(details.get(i));
            long rt = t - (long) ((4 + i) * Ui.FRAME_MS);
            int y = rowTop - scroll - Math.round(Ui.steps(rt, 1, 6.0F, 2.0F, 0.0F));
            rowTop += h + GAP;
            if (rt < 0 && !Ui.reduce() || y > y1 || y + h < y0) {
                continue;
            }
            row(g, font, i, details.get(i), x0, y, cw, h, mouseX, mouseY, y0, y1);
            int top = Math.max(y, y0);
            int bottom = Math.min(y + h, y1);
            if (bottom > top) {
                hits.add(new Hit(x0, top, x0 + cw, bottom, i));
            }
        }
        g.disableScissor();
        Ui.textFit(g, font, ConsoleScreen.tr("shop.pick.footer"), x0, height - 13, cw, Ui.MUTED, false);
        if (chosen >= 0 && Ui.now() - chosenAt >= CLOSE_AFTER_MS) {
            onClose();
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void row(GuiGraphicsExtractor g, Font font, int i, List<String> detail, int x, int y, int w, int h, int mouseX,
                     int mouseY, int y0, int y1) {
        ShopPayloads.Option option = pick.options().get(i);
        boolean hover = chosen < 0 && mouseX >= x && mouseX < x + w && mouseY >= Math.max(y, y0) && mouseY < Math.min(y + h, y1);
        boolean flash = i == chosen && Ui.first(Ui.now() - chosenAt, 2);
        Ui.plate(g, x, y, w, h, flash ? Ui.PAPER : hover ? Ui.PANEL2 : Ui.PANEL, 4);
        String number = i < 9 ? String.valueOf(i + 1) : "";
        Ui.big(g, font, number, x + 7, y + (h - 14) / 2, 2, flash ? Ui.INK : Ui.LIME, !flash);
        int tx = x + 24;
        String label = HunterWildcardText.fromSpec(option.label()).getString();
        Ui.text(g, font, Ui.fit(font, label, w - tx + x - 6), tx, y + 5, flash ? Ui.INK : Ui.PAPER, !flash);
        int ly = y + 17;
        for (String line : detail) {
            Ui.text(g, font, line, tx, ly, flash ? Ui.INK : Ui.MUTED, false);
            ly += 10;
        }
        if (hover) {
            Ui.frame(g, x, y, w, h, Ui.alpha(Ui.LIME, 0.7F));
        }
    }

    /** A row with one detail line is {@link #ROW_H} high; each further line adds 10. */
    private static int rowHeight(List<String> detail) {
        return ROW_H + 10 * (Math.max(1, detail.size()) - 1);
    }

    /** Width of the list on a screen {@code screenWidth} wide. */
    private static int contentWidth(int screenWidth) {
        return Math.min(screenWidth - 32, 300);
    }

    /**
     * The title on a screen {@code screenWidth} wide: in large type when it fits, else in normal type, cut with an
     * ellipsis only when even that is too long.
     */
    public static String titleLine(Font font, String title, int screenWidth) {
        return Ui.fit(font, title, contentWidth(screenWidth) - 22);
    }

    /** A row's detail under its name on a screen {@code screenWidth} wide, wrapped to at most {@link #DETAIL_LINES}. */
    public static List<String> detailLines(Font font, String detail, int screenWidth) {
        return Ui.wrap(font, detail, contentWidth(screenWidth) - 30, DETAIL_LINES);
    }

    /** Whether the footer shows whole on a screen {@code screenWidth} wide. */
    public static boolean footerFits(Font font, String footer, int screenWidth) {
        return font.width(footer) <= contentWidth(screenWidth);
    }

    private void choose(int index) {
        if (chosen >= 0 || index < 0 || index >= pick.options().size()) {
            return;
        }
        chosen = index;
        chosenAt = Ui.now();
        answer(pick.options().get(index).id());
        Sfx.play(Sfx.CONFIRM, 0.6F);
    }

    /** Sends the choice once; an empty one closes the list on the server. */
    private void answer(String choice) {
        if (answered) {
            return;
        }
        answered = true;
        if (ClientPlayNetworking.canSend(ShopPayloads.Choice.TYPE)) {
            ClientPlayNetworking.send(new ShopPayloads.Choice(pick.itemId(), choice));
        }
    }

    @Override
    public void removed() {
        answer("");
        super.removed();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (Hit h : hits) {
                if (click.x() >= h.x1() && click.x() < h.x2() && click.y() >= h.y1() && click.y() < h.y2()) {
                    choose(h.index());
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (maxScroll > 0) {
            scroll = Math.clamp(scroll - (int) Math.round(vertical * 16), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int key = input.key();
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            choose(key - GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(input);
    }
}
