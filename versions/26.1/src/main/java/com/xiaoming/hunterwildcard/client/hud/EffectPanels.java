package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Weapon heat (under the crosshair, while the weapon-overheat card runs): one segment per heat level, lime while
 * filling and magenta when full; the segment just filled is paper for one frame. The label under it states the level.
 * The prototype has no read-out for this card; it is drawn in the prototype's style.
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
    }

    static void render(HudFrame f) {
        weaponHeat(f);
    }

    private static void weaponHeat(HudFrame f) {
        if (!heatVisible) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        int w = 64;
        int x = f.gw / 2 - w / 2;
        int y = f.gh / 2 + 14;
        int shown = Math.min(heat, maxHeat);
        boolean full = shown >= maxHeat;
        boolean fresh = Ui.first(f.now - heatChangedAt);
        Ui.fill(g, x - 1, y - 1, x + w + 1, y + 4, Ui.alpha(Ui.INK, 0.74F));
        for (int i = 0; i < maxHeat; i++) {
            int sx = x + i * w / maxHeat;
            int ex = x + (i + 1) * w / maxHeat - (i < maxHeat - 1 ? 1 : 0);
            int color = i >= shown ? Ui.alpha(Ui.PAPER, 0.12F) : fresh && i == shown - 1 ? Ui.PAPER : full ? Ui.MAG : Ui.LIME;
            Ui.fill(g, sx, y, ex, y + 3, color);
        }
        String label = HudLayout.tr(full ? "hud2.overheat.full" : "hud2.overheat.label", shown, maxHeat);
        Ui.textCentered(g, f.font, label, f.gw / 2, y + 6, full ? Ui.MAG : Ui.PAPER, true);
    }
}
