package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Weapon heat (while the weapon-overheat card runs), drawn as a channel bar: a plate with the level above one segment
 * per heat level, lime while filling and magenta when full; the segment just filled is paper for one frame, the next
 * one to fill is framed in lime, and reaching full turns every segment paper for two frames. The other wildcards'
 * meters ({@link CardMeters}) stack below it, and the rows of the shop's effects ({@link ShopHud}) below those.
 *
 * <p>The stack hangs under the current wildcard card on the left, as wide as the card and following its slide, so the
 * state of a card sits with the card and the middle of the screen stays clear. Without a card it takes the card's
 * place. The status card goes below it.</p>
 */
public final class EffectPanels {
    private static boolean heatVisible;
    private static int heat;
    private static int maxHeat = 1;
    private static long heatChangedAt = -100_000L;

    private EffectPanels() {
    }

    /** Weapon-overheat packet: current heat out of the maximum, or hidden. */
    public static void setWeaponOverheat(int value, int max, boolean visible) {
        int v = Math.max(0, value);
        if (v != heat) {
            heatChangedAt = Ui.now();
        }
        heatVisible = visible;
        heat = v;
        maxHeat = Math.max(1, max);
    }

    static void reset() {
        heatVisible = false;
        heat = 0;
        CardMeters.reset();
    }

    /** Draws the stack under the wildcard card, which is drawn first, and moves {@link HudFrame#leftBottom} below it. */
    static void render(HudFrame f) {
        boolean card = f.leftBottom > 0;
        int x = card ? f.cardX : HudLayout.inset();
        int w = card ? f.cardW : WildcardDrawOverlay.cardWidth(f);
        int start = card ? f.leftBottom + CardMeters.GAP : WildcardDrawOverlay.cardTop(f);
        int top = start;
        if (heatVisible) {
            weaponHeat(f, x, top, w);
            top += CardMeters.HEIGHT + CardMeters.GAP;
        }
        top = CardMeters.render(f, x, top, w);
        top = ShopHud.renderBars(f, x, top, w);
        if (top > start) {
            f.box("meters", x, start, w, top - CardMeters.GAP - start);
            f.leftBottom = top - CardMeters.GAP;
        }
    }

    /** The plate spans {@code width} from {@code x0}, its top at {@code top}. */
    private static void weaponHeat(HudFrame f, int x0, int top, int width) {
        GuiGraphicsExtractor g = f.g;
        int shown = Math.min(heat, maxHeat);
        boolean full = shown >= maxHeat;
        String label = HudLayout.tr(full ? "hud2.overheat.full" : "hud2.overheat.label", shown, maxHeat);
        int w = Math.max(width - 10, f.font.width(label));
        int x = x0 + 5;
        int y = top + 13;
        long dt = f.now - heatChangedAt;
        boolean fresh = Ui.first(dt);
        boolean fullFlash = full && Ui.first(dt, 2);
        Ui.plate(g, x - 5, y - 13, w + 10, 22, Ui.alpha(Ui.INK, 0.7F), 3);
        Ui.text(g, f.font, label, x, y - 10, full ? Ui.MAG : Ui.MUTED, false);
        for (int i = 0; i < maxHeat; i++) {
            int sx = x + i * w / maxHeat;
            int ex = x + (i + 1) * w / maxHeat - (i < maxHeat - 1 ? 1 : 0);
            int color = fullFlash ? Ui.PAPER
                    : i >= shown ? Ui.alpha(Ui.PAPER, 0.16F) : fresh && i == shown - 1 ? Ui.PAPER : full ? Ui.MAG : Ui.LIME;
            Ui.fill(g, sx, y, ex, y + 5, color);
            if (!full && i == shown) {
                Ui.frame(g, sx - 1, y - 1, ex - sx + 2, 7, Ui.LIME);
            }
        }
    }
}
