package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.network.ShopPayloads;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The shop's HUD, from the state in {@link ClientShop}.
 *
 * <ul>
 * <li>Effect rows (Decoy, Cloak, Pulse and its cooldown, being blinded or slowed, Chase Swiftness, the respawn boost),
 * in the meter stack under the wildcard card: the offer's icon, what runs and the seconds left over a bar that runs
 * out; magenta when the effect works against this player or in its last five seconds, a cooldown fills up in grey.
 * A row opens from the left in three steps.</li>
 * <li>Channels (Evac, Recall) and the hunter's own Raid under the crosshair: a bar that fills up; a channel that
 * breaks turns into a magenta note that shakes.</li>
 * <li>A raid coming at this runner above the crosshair: a magenta slab with the hunter and the seconds left, its
 * edges beating once a second.</li>
 * <li>The quick-buy plate above the hotbar: the offer that helps now, its price with the points this player holds
 * under it, what it does and the key; holding the key fills the plate's bottom edge in lime, otherwise that edge
 * shows the hint's time left. The answer to a quick purchase takes the plate's place. While this player waits to
 * respawn, Instant Respawn sits under the death band instead.</li>
 * <li>A Flashbang that struck this player whites the screen out and fades over {@link #FLASH_MS}; without flashes
 * the screen greys out instead of turning white.</li>
 * </ul>
 */
public final class ShopHud {
    private static final long FLASH_MS = 2600L;
    private static final long FLASH_HOLD_MS = 300L;
    private static final long WARN_MS = 5000L;
    private static final float[] OPEN = {0.3F, 0.7F, 1.0F};
    private static final int CHANNEL_W = 150;
    private static final int QUICK_H = 40;
    /** The points the quick-buy plate showed in the last frame it was drawn in; -1 when it showed none. */
    private static int shownBalance = -1;

    private ShopHud() {
    }

    /** The text of a row: "hud2.shop.decoy.timer", with ".named" and the player when the server named one. */
    static String label(ClientShop.LiveBar bar) {
        String kind = switch (bar.kind()) {
            case ShopPayloads.State.COOLDOWN -> "cooldown";
            case ShopPayloads.State.CHANNEL -> "channel";
            case ShopPayloads.State.WARNING -> "warning";
            default -> "timer";
        };
        String key = "hud2.shop." + bar.offer() + "." + kind;
        return bar.label().isEmpty() ? HudLayout.tr(key) : HudLayout.tr(key + ".named", bar.label());
    }

    /** Effects that work against the player who sees the row. */
    private static boolean hostile(ClientShop.LiveBar bar) {
        return "flashbang".equals(bar.offer()) || "slow_splash".equals(bar.offer());
    }

    private static String icon(String offer) {
        ShopCatalog.Offer o = ShopCatalog.get(offer);
        return o == null ? "ybox" : o.icon();
    }

    // ---------------------------------------------------------------- effect rows

    /**
     * Draws the effect rows from {@code x0}, at least {@code width} wide, the first plate at {@code top}; returns where
     * the next plate goes.
     */
    static int renderBars(HudFrame f, int x0, int top, int width) {
        for (ClientShop.LiveBar bar : ClientShop.bars()) {
            if (ClientShop.centre(bar) || bar.kind() == ShopPayloads.State.WARNING || bar.left(f.now) <= 0) {
                continue;
            }
            // A row too wide to sit beside the compass rail goes below it, and the rest of the column with it.
            if (top < f.topBottom && x0 + rowWidth(f, bar, width) + 10 > f.topLeft - 4) {
                top = f.topBottom + 4;
            }
            row(f, bar, x0, top, width);
            top += CardMeters.HEIGHT + CardMeters.GAP;
        }
        return top;
    }

    /** Width of a row's bar: the column's, or wider for a long name. */
    private static int rowWidth(HudFrame f, ClientShop.LiveBar bar, int width) {
        return Math.max(width - 10, 11 + f.font.width(label(bar)) + 8 + f.font.width(HudLayout.tr("hud2.meter.seconds", 888)));
    }

    private static void row(HudFrame f, ClientShop.LiveBar bar, int x0, int top, int width) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String text = label(bar);
        String seconds = HudLayout.tr("hud2.meter.seconds", (bar.left(f.now) + 999) / 1000);
        int w = rowWidth(f, bar, width);
        long since = f.now - bar.shownAt();
        float open = Ui.reduce() ? 1.0F : Ui.steps(since, 1, OPEN);
        if (open < 1.0F) {
            Ui.plate(g, x0, top, Math.max(2, Math.round((w + 10) * open)), CardMeters.HEIGHT, Ui.alpha(Ui.INK, 0.7F), 3);
            return;
        }
        int x = x0 + 5;
        int y = top + 13;
        Ui.plate(g, x0, top, w + 10, CardMeters.HEIGHT, Ui.alpha(Ui.INK, 0.7F), 3);
        if (Ui.first(since - (long) (3 * Ui.FRAME_MS))) {
            Ui.frame(g, x0, top, w + 10, CardMeters.HEIGHT, Ui.PAPER);
        }
        boolean cooldown = bar.kind() == ShopPayloads.State.COOLDOWN;
        boolean hostile = hostile(bar);
        boolean ending = !cooldown && bar.left(f.now) <= WARN_MS;
        Icons.draw(g, icon(bar.offer()), x, y - 11, 1);
        Ui.text(g, font, Ui.fit(font, text, w - 19 - font.width(seconds)), x + 11, y - 10, hostile ? Ui.MAG : cooldown ? Ui.MUTED : Ui.PAPER, false);
        Ui.textRight(g, font, seconds, x + w, y - 10, hostile || ending ? Ui.MAG : Ui.MUTED, false);
        Ui.fill(g, x, y, x + w, y + 5, Ui.alpha(Ui.PAPER, 0.16F));
        float fill = cooldown ? 1.0F - bar.fraction(f.now) : bar.fraction(f.now);
        int color = cooldown ? Ui.alpha(Ui.PAPER, 0.5F) : hostile || ending ? Ui.MAG : Ui.LIME;
        Ui.fill(g, x, y, x + Math.round(w * fill), y + 5, color);
    }

    // ---------------------------------------------------------------- centre: channels, raids

    static void renderCenter(HudFrame f) {
        ClientShop.LiveBar channel = null;
        ClientShop.LiveBar warning = null;
        for (ClientShop.LiveBar bar : ClientShop.bars()) {
            if (ClientShop.centre(bar) && channel == null) {
                channel = bar;
            } else if (bar.kind() == ShopPayloads.State.WARNING && warning == null) {
                warning = bar;
            }
        }
        if (warning != null && warning.left(f.now) > 0) {
            warning(f, warning);
        }
        ClientShop.Broken broken = ClientShop.broken();
        if (channel != null && channel.left(f.now) > 0) {
            channel(f, channel);
        } else if (broken != null && f.now - broken.at() < ClientShop.BROKEN_MS) {
            broken(f, broken);
        }
    }

    private static void channel(HudFrame f, ClientShop.LiveBar bar) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String text = label(bar);
        int w = Math.max(CHANNEL_W, font.width(text) + 40);
        int x = f.gw / 2 - w / 2;
        int y = f.gh / 2 + 14;
        long since = f.now - bar.shownAt();
        float open = Ui.reduce() ? 1.0F : Ui.steps(since, 1, OPEN);
        int pw = Math.max(2, Math.round(w * open));
        Ui.plate(g, f.gw / 2 - pw / 2, y, pw, 24, Ui.alpha(Ui.INK, 0.75F), 3);
        if (open < 1.0F) {
            return;
        }
        f.box("shop_channel", x, y, w, 24);
        float progress = 1.0F - bar.fraction(f.now);
        Icons.draw(g, icon(bar.offer()), x + 5, y + 4, 1);
        Ui.text(g, font, Ui.fit(font, text, w - 50), x + 16, y + 4, Ui.PAPER, false);
        Ui.textRight(g, font, Math.round(progress * 100) + "%", x + w - 5, y + 4, Ui.LIME, false);
        Ui.fill(g, x + 5, y + 15, x + w - 5, y + 20, Ui.alpha(Ui.PAPER, 0.16F));
        Ui.fill(g, x + 5, y + 15, x + 5 + Math.round((w - 10) * progress), y + 20, Ui.LIME);
    }

    private static void broken(HudFrame f, ClientShop.Broken broken) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        ShopCatalog.Offer offer = ShopCatalog.get(broken.offer());
        String name = offer == null ? "" : Component.translatable(offer.nameKey()).getString();
        String text = HudLayout.tr("hud2.shop.broken", name);
        int w = Math.max(CHANNEL_W, font.width(text) + 16);
        long since = f.now - broken.at();
        int x = f.gw / 2 - w / 2 + (Ui.reduce() ? 0 : Ui.shake(since));
        int y = f.gh / 2 + 14;
        boolean inv = Ui.first(since);
        Ui.plate(g, x, y, w, 16, inv ? Ui.PAPER : Ui.alpha(Ui.INK, 0.8F), 3);
        Ui.fill(g, x, y + 2, x + 2, y + 14, Ui.MAG);
        Ui.textCentered(g, font, text, x + w / 2, y + 4, inv ? Ui.INK : Ui.MAG, false);
        f.box("shop_channel", x, y, w, 16);
    }

    /** A raid coming at this runner: a magenta slab above the crosshair whose edges beat once a second. */
    private static void warning(HudFrame f, ClientShop.LiveBar bar) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String title = HudLayout.tr("hud2.shop.raid.warning.title");
        String line = label(bar);
        String seconds = HudLayout.tr("hud2.meter.seconds", (bar.left(f.now) + 999) / 1000);
        int w = Math.max(180, Math.max(font.width(line), font.width(title) * 2 + font.width(seconds) * 2 + 24) + 20);
        int x = f.gw / 2 - w / 2;
        int y = f.gh / 2 - 58;
        long since = f.now - bar.shownAt();
        boolean inv = Ui.first(since, 2);
        int shake = Ui.reduce() ? 0 : Ui.shake(since);
        Ui.slab(g, x + shake, y, w, 22, inv ? Ui.PAPER : Ui.MAG);
        Ui.big(g, font, title, x + shake + 10, y + 3, 2, inv ? Ui.MAG : Ui.PAPER, false);
        Ui.big(g, font, seconds, x + shake + w - 10 - font.width(seconds) * 2, y + 3, 2, inv ? Ui.MAG : Ui.PAPER, false);
        Ui.plate(g, x, y + 24, w, 13, Ui.alpha(Ui.INK, 0.8F), 2);
        Ui.textCentered(g, font, Ui.fit(font, line, w - 10), f.gw / 2, y + 27, Ui.PAPER, false);
        boolean beat = !Ui.reduce() && Math.floorMod(bar.left(f.now), 1000L) > 850L;
        if (beat) {
            Ui.frame(g, x - 2, y - 2, w + 4, 41, Ui.MAG);
        }
        f.box("shop_warning", x, y, w, 37);
        // The kill feed and the points toasts keep clear of it, as of a wildcard reveal.
        f.revealRight = Math.max(f.revealRight, x + w + 2);
        f.revealBottom = Math.max(f.revealBottom, y + 39);
    }

    // ---------------------------------------------------------------- quick buy

    /** The points the quick-buy plate showed in the last frame it was drawn in; -1 when it showed none. For the tests. */
    public static int shownBalance() {
        return shownBalance;
    }

    /** The quick-buy plate's width and its three left-hand lines as drawn: the name, what it does and the keys. */
    public record QuickPlate(int w, String name, String effect, String keys) {
    }

    /**
     * Lays out the quick-buy plate in a HUD {@code gw} pixels wide: at least 170 px, wide enough for its widest line
     * and at most 20 px short of the HUD; a line is cut only when the plate is at its widest. Public for the tests.
     */
    public static QuickPlate quickPlate(Font font, int gw, String name, String price, String effect, String balance,
                                        String key, String keys) {
        // Each line runs from x + 26 to 6 px before the plate's right edge, and shares it with what stands beside it:
        // the price 4 px after the name, the points held 8 px after what it does, the key's tag 4 px before the keys.
        int nameAside = 36 + font.width(price);
        int effectAside = 40 + font.width(balance);
        int keysAside = 36 + font.width(key) + 6;
        int w = Math.min(gw - 20, Math.max(170, Math.max(font.width(name) + nameAside,
                Math.max(font.width(effect) + effectAside, font.width(keys) + keysAside))));
        return new QuickPlate(w, Ui.fit(font, name, w - nameAside), Ui.fit(font, effect, w - effectAside),
                Ui.fit(font, keys, w - keysAside));
    }

    /**
     * Left edge of a centred plate {@code w} by {@code h} at {@code y}, moved 4 px clear of a side panel of this frame
     * that reaches into its rows, as the status card does on a narrow window. A panel across the centre (the respawn
     * band the plate sits under) is not one to move from.
     */
    private static int clearOfSides(HudFrame f, int y, int w, int h) {
        int mid = f.gw / 2;
        int x = mid - w / 2;
        for (Map.Entry<String, int[]> panel : GameHud.layoutBoxes().entrySet()) {
            int[] b = panel.getValue();
            boolean rows = b[1] < y + h && y < b[1] + b[3];
            if (panel.getKey().equals("shop_hint") || !rows || b[0] <= mid && mid < b[0] + b[2]) {
                continue;
            }
            x = b[0] + b[2] <= mid ? Math.max(x, b[0] + b[2] + 4) : Math.min(x, b[0] - 4 - w);
        }
        return Math.clamp(x, 4, f.gw - 4 - w);
    }

    /** The quick-buy plate, or the answer to a quick purchase, above the hotbar. */
    static void renderQuick(HudFrame f) {
        shownBalance = -1;
        int bottom = Math.round((f.g.guiHeight() - 72) / HudLayout.scale());
        ClientShop.Result result = ClientShop.result();
        if (result != null && f.now - result.at() < ClientShop.RESULT_MS) {
            result(f, result, bottom);
            return;
        }
        String offerId = ClientShop.quickOffer();
        ShopCatalog.Offer offer = offerId == null ? null : ShopCatalog.get(offerId);
        if (offer == null) {
            return;
        }
        // While waiting to respawn there is no hotbar to sit above, so the offer goes under the respawn band, also
        // while it is the hint the death pushed.
        boolean underBand = "instant_respawn".equals(offerId) && DeathWaitOverlay.isVisible();
        quick(f, offer, underBand ? DeathWaitOverlay.bandBottom(f) + 6 + QUICK_H : bottom);
    }

    private static void quick(HudFrame f, ShopCatalog.Offer offer, int bottom) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        String name = Component.translatable(offer.nameKey()).getString() + (offer.count() > 1 ? " ×" + offer.count() : "");
        String price = HudLayout.tr("hud2.shop.hint.price", ShopScreen.price(offer));
        // What the offer does: the plate shows when the situation it helps in is already there.
        String effect = Component.translatable(offer.effectKey()).getString();
        // The points held, under the price: the plate only offers what they pay for, and shows by how much.
        int points = ClientPoints.points();
        String balance = HudLayout.tr("hud2.shop.hint.balance", points);
        String key = HunterWildcardKeyBindings.shopKeyName();
        String keys = HudLayout.tr("hud2.shop.hint.keys", key);
        QuickPlate plate = quickPlate(font, f.gw, name, price, effect, balance, key, keys);
        int w = plate.w();
        int y = bottom - QUICK_H;
        int x = clearOfSides(f, y, w, QUICK_H);
        float hold = ClientShop.holdProgress();
        Ui.plate(g, x, y, w, QUICK_H, Ui.alpha(Ui.INK, 0.82F), 4);
        Ui.fill(g, x, y + 2, x + 2, y + QUICK_H - 2, Ui.LIME);
        Ui.fill(g, x + 6, y + 5, x + 22, y + 21, 0xFF24242C);
        Icons.draw(g, offer.icon(), x + 6, y + 5, 2);
        Ui.text(g, font, plate.name(), x + 26, y + 5, Ui.PAPER, true);
        Ui.textRight(g, font, price, x + w - 6, y + 5, Ui.LIME, false);
        Ui.text(g, font, plate.effect(), x + 26, y + 15, Ui.MUTED, false);
        Ui.textRight(g, font, balance, x + w - 6, y + 15, Ui.PAPER, false);
        shownBalance = points;
        int kw = font.width(key) + 6;
        Ui.plate(g, x + 26, y + 26, kw, 10, hold > 0 ? Ui.LIME : Ui.PAPER, 1);
        Ui.text(g, font, key, x + 29, y + 27, Ui.INK, false);
        Ui.text(g, font, plate.keys(), x + 30 + kw, y + 27, Ui.DIM, false);
        int bw = w - 4;
        if (hold > 0) {
            Ui.fill(g, x + 2, y + QUICK_H - 2, x + 2 + Math.round(bw * hold), y + QUICK_H, Ui.LIME);
        } else if (ClientShop.hintShowing()) {
            Ui.fill(g, x + 2, y + QUICK_H - 1, x + 2 + Math.round(bw * ClientShop.hintLeft()), y + QUICK_H, Ui.alpha(Ui.PAPER, 0.3F));
        }
        f.box("shop_hint", x, y, w, QUICK_H);
    }

    private static void result(HudFrame f, ClientShop.Result result, int bottom) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int w = Math.min(f.gw - 20, font.width(result.text()) + 16);
        int y = bottom - 16;
        int x = clearOfSides(f, y, w, 16);
        boolean inv = Ui.first(f.now - result.at());
        int color = result.success() ? Ui.LIME : Ui.MAG;
        Ui.plate(g, x, y, w, 16, inv ? Ui.PAPER : Ui.alpha(Ui.INK, 0.85F), 3);
        Ui.fill(g, x, y + 2, x + 2, y + 14, color);
        Ui.text(g, font, Ui.fit(font, result.text(), w - 12), x + 8, y + 4, inv ? Ui.INK : Ui.PAPER, false);
        f.box("shop_hint", x, y, w, 16);
    }

    // ---------------------------------------------------------------- flashbang

    /** The white-out of a Flashbang that struck this player; drawn over the whole HUD. */
    static void renderFlash(HudFrame f) {
        long t = f.now - ClientShop.flashAt();
        if (t < 0 || t >= FLASH_MS) {
            return;
        }
        float a = t < FLASH_HOLD_MS ? 1.0F : 1.0F - (t - FLASH_HOLD_MS) / (float) (FLASH_MS - FLASH_HOLD_MS);
        a = a * a;
        boolean white = Ui.flashes();
        Ui.fill(f.g, 0, 0, f.gw, f.gh, white ? Ui.alpha(Ui.PAPER, a) : Ui.alpha(0xFF7A7A7A, 0.7F * a));
        String by = ClientShop.flashBy();
        String text = by.isEmpty() ? HudLayout.tr("hud2.shop.flashbang.flash") : HudLayout.tr("hud2.shop.flashbang.flash.named", by);
        if (a > 0.2F) {
            Ui.textCentered(f.g, f.font, text, f.gw / 2, f.gh / 2 - 30, Ui.alpha(Ui.INK, Math.min(1.0F, a)), false);
        }
    }
}
