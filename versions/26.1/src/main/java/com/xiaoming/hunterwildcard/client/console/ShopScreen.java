package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.shop.ClientShop;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * The B-key points shop: an earn panel, then a grid of offer cards (icon, name, category or limit, price, purchase
 * pips, and when the offer helps). Only the offers of the player's side are shown. The offers that fit the player's
 * situation now come first, edged in lime and tagged on the price row, in the server's order of urgency; the rest
 * follow in catalog order. A card's name and its line of when the offer helps wrap onto a second line where they need
 * it, and every card of the grid then grows to the tallest. Clicking a card arms it for three seconds and a second
 * click buys it; the armed card shows a draining bar. A finished purchase inverts the card for one frame. The footer
 * describes the card under the mouse, wrapped; it keeps as many lines as the longest description on sale needs, at
 * most three, and an answer to a purchase covers it the same way. Opened from a quick-buy hint, the hinted offer
 * starts armed. Prices and the offers on sale come from the server (the config file can change both); before the
 * server has sent them, the catalog defaults are shown.
 */
public final class ShopScreen extends Screen {
    private static final long CONFIRM_MS = 3000L;
    private static final long STATUS_MS = 2600L;
    /** The widest the shop's content gets, in GUI pixels. */
    public static final int MAX_W = 400;
    private static final int GAP = 5;
    /** The grid takes as many columns as fit offer cards at least this wide. */
    public static final int MIN_CARD_W = 91;
    /** A card's name and its line of when the offer helps take at most this many lines each. */
    private static final int CARD_LINES = 2;
    /** The lines under the grid take at most this many lines; so does an answer to a purchase. */
    private static final int FOOTER_LINES = 3;
    private static final int RULES_LINES = 2;
    private static final int EMPTY_LINES = 3;
    private static Map<String, Integer> bought = Map.of();
    /** Offer id -> price of every offer on sale, in catalog order; null until the server has sent them. */
    private static Map<String, Integer> prices;

    /** A clickable offer card on screen, {@code id} being the offer's. */
    private record Hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
    }

    private final List<Hit> hits = new ArrayList<>();
    private long openedAt;
    private String confirmId;
    private long confirmAt;
    /** The shop opened with an offer armed: the grid scrolls to it on the first frame. */
    private boolean focusPending = true;
    private String flashId;
    private long flashAt = -100_000L;
    private int scroll;
    private int maxScroll;
    private int gridY0;
    private int gridY1;
    private String status;
    private int statusColor;
    private long statusAt = -100_000L;
    private int mouseX;
    private int mouseY;

    private ShopCatalog.Offer hovered;

    public ShopScreen() {
        this(null);
    }

    /** The shop with {@code focus} (an offer id, may be null) armed as if clicked once. */
    public ShopScreen(String focus) {
        super(Component.translatable("hunterwildcard.console.shop.title"));
        if (focus != null && ShopCatalog.get(focus) != null) {
            confirmId = focus;
            confirmAt = Ui.now();
        }
    }

    /** Points and purchases from the server; reset when leaving a server. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_POINTS, (payload, context) ->
                context.client().execute(() -> {
                    ClientPoints.set(payload.points(), payload.reason());
                    bought = Map.copyOf(payload.bought());
                    prices = payload.prices();
                    if (Minecraft.getInstance().screen instanceof ShopScreen shop && payload.delta() < 0) {
                        shop.purchased();
                    }
                }));
    }

    public static void reset() {
        bought = Map.of();
        prices = null;
    }

    /** The offers on sale, in catalog order. */
    public static List<ShopCatalog.Offer> offers() {
        Map<String, Integer> sale = prices;
        if (sale == null) {
            return ShopCatalog.OFFERS;
        }
        List<ShopCatalog.Offer> list = new ArrayList<>();
        for (ShopCatalog.Offer offer : ShopCatalog.OFFERS) {
            if (sale.containsKey(offer.id())) {
                list.add(offer);
            }
        }
        return list;
    }

    /** This player's purchases of {@code offerId} this round. */
    public static int bought(String offerId) {
        return bought.getOrDefault(offerId, 0);
    }

    /** Purchases that count against the offer's limit: the side's for an offer sold once per side. */
    static int counted(ShopCatalog.Offer offer) {
        return offer.teamLimit() ? ClientShop.teamBought(offer.id()) : bought(offer.id());
    }

    /**
     * The offers this player's side can buy (every offer without a side), those that fit now first in the server's
     * order, then the rest in catalog order.
     */
    public static List<ShopCatalog.Offer> shown(String role) {
        PlayerRole side = "hunter".equals(role) ? PlayerRole.HUNTER : "runner".equals(role) ? PlayerRole.RUNNER : null;
        List<ShopCatalog.Offer> mine = new ArrayList<>();
        for (ShopCatalog.Offer offer : offers()) {
            if (side == null || offer.only() == null || offer.only() == side) {
                mine.add(offer);
            }
        }
        List<ShopCatalog.Offer> sorted = new ArrayList<>();
        for (String id : ClientShop.fits()) {
            ShopCatalog.Offer offer = ShopCatalog.get(id);
            if (offer != null && mine.contains(offer) && !sorted.contains(offer)) {
                sorted.add(offer);
            }
        }
        for (ShopCatalog.Offer offer : mine) {
            if (!sorted.contains(offer)) {
                sorted.add(offer);
            }
        }
        return sorted;
    }

    /** Current price of an offer on sale. */
    public static int price(ShopCatalog.Offer offer) {
        Map<String, Integer> sale = prices;
        return sale == null ? offer.cost() : sale.getOrDefault(offer.id(), offer.cost());
    }

    /** Display name of an offer, with its count when it comes in a stack. */
    public static String name(ShopCatalog.Offer offer) {
        int count = offer.count();
        return Component.translatable(offer.nameKey()).getString() + (count > 1 ? " ×" + count : "");
    }

    /** Width of the shop's content on a GUI {@code width} pixels wide. */
    public static int contentWidth(int width) {
        return Math.min(width - 32, MAX_W);
    }

    private static int columns(int cw) {
        return Math.max(1, (cw + GAP) / (MIN_CARD_W + GAP));
    }

    /** Width of an offer card in content {@code cw} wide. */
    public static int cardWidth(int cw) {
        int cols = columns(cw);
        return (cw - GAP * (cols - 1)) / cols;
    }

    /** The name's lines beside the icon of a card {@code cardW} wide. */
    public static List<String> nameLines(Font font, String name, int cardW) {
        return Ui.wrap(font, name, cardW - 30, CARD_LINES);
    }

    /** The side, limit or category line under the name on a card {@code cardW} wide. */
    public static String subLine(Font font, String sub, int cardW) {
        return Ui.fit(font, sub, cardW - 30);
    }

    /** The lines of when the offer helps, at the foot of a card {@code cardW} wide. */
    public static List<String> whenLines(Font font, String when, int cardW) {
        return Ui.wrap(font, when, cardW - 10, CARD_LINES);
    }

    /** The lines under the grid (an offer's description or the hint) in content {@code cw} wide. */
    public static List<String> footerLines(Font font, String text, int cw) {
        return Ui.wrap(font, text, cw, FOOTER_LINES);
    }

    /** The lines of an answer to a purchase in content {@code cw} wide. */
    public static List<String> statusLines(Font font, String status, int cw) {
        return Ui.wrap(font, status, cw - 12, FOOTER_LINES);
    }

    /** The lines of the earn rules at the foot of the earn panel in content {@code cw} wide. */
    public static List<String> rulesLines(Font font, String rules, int cw) {
        return Ui.wrap(font, rules, cw - 16, RULES_LINES);
    }

    /** The lines of the note shown in place of the grid when nothing is on sale, in content {@code cw} wide. */
    public static List<String> emptyLines(Font font, String text, int cw) {
        return Ui.wrap(font, text, cw, EMPTY_LINES);
    }

    private static String hint() {
        return tr("console.shop.footer", com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings.shopKeyName());
    }

    private static String description(ShopCatalog.Offer offer) {
        return Component.translatable(offer.loreKey()).getString();
    }

    private static String when(ShopCatalog.Offer offer) {
        return Component.translatable(offer.whenKey()).getString();
    }

    /** Lines kept under the grid: as many as the hint or the longest description of an offer on sale needs. */
    private static int footerRoom(Font font, int cw) {
        int lines = footerLines(font, hint(), cw).size();
        for (ShopCatalog.Offer offer : offers()) {
            lines = Math.max(lines, footerLines(font, description(offer), cw).size());
        }
        return lines;
    }

    /** The visible part of the card of offer {@code id} in the last frame, {x1, y1, x2, y2} in GUI pixels, or null. */
    public int[] hitRect(String id) {
        for (Hit h : hits) {
            if (id.equals(h.id())) {
                return new int[]{h.x1(), h.y1(), h.x2(), h.y2()};
            }
        }
        return null;
    }

    /** Server answers to purchases. */
    public static void receiveOperationResult(HunterWildcardPackets.OperationResultPayload payload) {
        if (Minecraft.getInstance().screen instanceof ShopScreen shop && !payload.message().isEmpty()) {
            shop.say(HunterWildcardText.fromSpec(payload.message()).getString(), payload.success() ? Ui.LIME : Ui.MAG);
        }
    }

    @Override
    protected void init() {
        openedAt = Ui.now();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void say(String message, int color) {
        status = message;
        statusColor = color;
        statusAt = Ui.now();
        Sfx.play(color == Ui.MAG ? Sfx.DENY : Sfx.CONFIRM, 0.6F);
    }

    private void purchased() {
        flashId = confirmId;
        flashAt = Ui.now();
        confirmId = null;
        Sfx.play(Sfx.POINTS, 0.6F);
    }

    private static String role() {
        return ConsoleScreen.role();
    }

    private static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }

    private int acc(int color) {
        return Ui.now() - openedAt < 12 * Ui.FRAME_MS && !Ui.reduce() ? Ui.PAPER : color;
    }

    /** Block {@code i} slides in from 22 pixels right, fast then slow; MIN_VALUE until it is due. */
    private int enter(int i) {
        long d = Ui.now() - openedAt - (long) ((4 + i * 2) * Ui.FRAME_MS);
        if (d < 0 && !Ui.reduce()) {
            return Integer.MIN_VALUE;
        }
        return Math.round(22 * (1 - Ui.remain(d)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, Ui.alpha(Ui.INK, 0.86F));
        Ui.scanlines(g, 0, 0, width, height, 0x06FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        Ui.fade = 1.0F;
        Font font = this.font;
        long t = Ui.now() - openedAt;
        int cw = contentWidth(width);
        int x0 = (width - cw) / 2;
        Ui.spaced(g, font, "SHOP", x0, 12, Ui.DIM, 1);
        // Moving magenta hatching beside the title: the one element of the shop that moves while nobody acts.
        Ui.stripes(g, x0 - 14, 23, 10, 16, Ui.alpha(Ui.MAG, 0.8F), Ui.reduce() ? 0 : (int) (Ui.now() / 120L));
        String title = tr("console.shop.title");
        if (Ui.first(t, 3)) {
            Ui.big(g, font, title, x0 - 3, 23, 2, Ui.LIME, false);
        }
        Ui.big(g, font, title, x0, 23, 2, Ui.PAPER, true);
        String r = role();
        String who = "none".equals(r) ? tr("console.shop.no_team") : tr("console.shop.identity", tr("console.team." + r));
        Ui.text(g, font, who, x0 + font.width(title) * 2 + 10, 30, "none".equals(r) ? Ui.MAG : ConsoleScreen.teamColor(r), false);
        String ps = String.valueOf(ClientPoints.points());
        int pk = 3;
        long pd = Ui.now() - ClientPoints.changedAt();
        int px = x0 + cw - font.width(ps) * pk;
        if (Ui.first(pd, 3)) {
            Ui.big(g, font, String.valueOf(ClientPoints.before()), px - 3, 14, pk, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        Ui.big(g, font, ps, px, 14, pk, Ui.first(pd) ? Ui.PAPER : acc(Ui.LIME), true);
        String label = tr("console.points");
        Ui.text(g, font, label, px - 5 - font.width(label), 30, Ui.MUTED, false);
        float grow = Ui.steps(t, 1, 0.3F, 0.7F, 1.0F);
        Ui.fill(g, x0, 44, x0 + Math.round(cw * grow), 45, Ui.alpha(Ui.PAPER, 0.12F));
        hovered = null;
        int room = footerRoom(font, cw);
        body(g, x0, cw, 50, height - 10 - 10 * room);
        if (status != null && Ui.now() - statusAt < STATUS_MS) {
            // The answer stands on the screen's foot and grows upward, one line per ten pixels.
            List<String> msg = statusLines(font, status, cw);
            int w = 12;
            for (String line : msg) {
                w = Math.max(w, font.width(line) + 12);
            }
            boolean inv = Ui.first(Ui.now() - statusAt);
            int h = 2 + 10 * msg.size();
            int y = height - 3 - h;
            Ui.plate(g, x0, y, w, h, inv ? Ui.PAPER : Ui.alpha(Ui.INK, 0.95F), 2);
            Ui.fill(g, x0, y + 2, x0 + 2, y + h - 2, statusColor);
            for (int i = 0; i < msg.size(); i++) {
                Ui.text(g, font, msg.get(i), x0 + 7, y + 2 + 10 * i, inv ? Ui.INK : Ui.PAPER, false);
            }
        } else {
            boolean over = hovered != null;
            List<String> lines = footerLines(font, over ? description(hovered) : hint(), cw);
            for (int i = 0; i < lines.size(); i++) {
                Ui.text(g, font, lines.get(i), x0, height - 3 - 10 * room + 10 * i, over ? Ui.PAPER : Ui.MUTED, false);
            }
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void body(GuiGraphicsExtractor g, int x0, int cw, int fy, int gy1) {
        Font font = this.font;
        if (confirmId != null && Ui.now() - confirmAt > CONFIRM_MS) {
            confirmId = null;
        }
        // Earn panel: the ways to earn points, wrapped into as many lines as needed.
        List<String[]> earn = new ArrayList<>();
        for (ShopCatalog.Earn e : ShopCatalog.EARN) {
            earn.add(new String[]{tr("console.shop.earn." + e.id()) + " ", "+" + e.amount()});
        }
        int lines = 1;
        int cx = x0 + 8;
        for (String[] e : earn) {
            int iw = font.width(e[0] + e[1]);
            if (cx > x0 + 8 && cx + iw > x0 + cw - 8) {
                cx = x0 + 8;
                lines++;
            }
            cx += iw + 10;
        }
        List<String> rules = rulesLines(font, tr("console.shop.earn_rules", ShopCatalog.KILL_RUNNER_MIN, ShopCatalog.CATCH_UP_MULTIPLIER), cw);
        int fh = 29 + lines * 11 + 10 * (rules.size() - 1);
        int e1 = enter(1);
        if (e1 != Integer.MIN_VALUE) {
            int x = x0 + e1;
            Ui.plate(g, x, fy, cw, fh, Ui.PANEL, 4);
            Ui.fill(g, x, fy, x + cw - 4, fy + 1, Ui.alpha(Ui.PAPER, 0.07F));
            // Accent tick above the panel title.
            Ui.fill(g, x + 8, fy + 1, x + 16, fy + 3, acc(Ui.LIME));
            String head = tr("console.shop.earn");
            Ui.text(g, font, head, x + 8, fy + 4, Ui.PAPER, false);
            Ui.spaced(g, font, "EARN", x + 14 + font.width(head), fy + 4, Ui.DIM, 1);
            Ui.textRight(g, font, tr("console.shop.reset_note"), x + cw - 8, fy + 4, Ui.DIM, false);
            int lx = x + 8;
            int ly = fy + 15;
            for (String[] e : earn) {
                int iw = font.width(e[0] + e[1]);
                if (lx > x + 8 && lx + iw > x + cw - 8) {
                    lx = x + 8;
                    ly += 11;
                }
                Ui.text(g, font, e[0], lx, ly, Ui.MUTED, false);
                Ui.text(g, font, e[1], lx + font.width(e[0]), ly, acc(Ui.LIME), false);
                lx += iw + 10;
            }
            for (int i = 0; i < rules.size(); i++) {
                Ui.text(g, font, rules.get(i), x + 8, ly + 11 + 10 * i, Ui.DIM, false);
            }
        }
        grid(g, x0, cw, fy + fh + 6, gy1);
    }

    private void grid(GuiGraphicsExtractor g, int x0, int cw, int gy0, int gy1) {
        Font font = this.font;
        int gap = GAP;
        int cols = columns(cw);
        int cwid = cardWidth(cw);
        String r = role();
        List<ShopCatalog.Offer> offers = shown(r);
        // Every card is as tall as the tallest: a name or a line of when it helps that wraps adds ten pixels.
        int nameRows = 1;
        int whenRows = 1;
        for (ShopCatalog.Offer offer : offers) {
            nameRows = Math.max(nameRows, nameLines(font, name(offer), cwid).size());
            whenRows = Math.max(whenRows, whenLines(font, when(offer), cwid).size());
        }
        int ne = 10 * (nameRows - 1);
        int ch = 58 + ne + 10 * (whenRows - 1);
        List<String> fits = ClientShop.fits();
        if (focusPending && confirmId != null) {
            focusPending = false;
            for (int i = 0; i < offers.size(); i++) {
                if (offers.get(i).id().equals(confirmId)) {
                    scroll = (i / cols) * (ch + gap);
                }
            }
        }
        if (offers.isEmpty()) {
            List<String> empty = emptyLines(font, tr("console.shop.empty"), cw);
            for (int i = 0; i < empty.size(); i++) {
                Ui.text(g, font, empty.get(i), x0, gy0 + 4 + 10 * i, Ui.DIM, false);
            }
            maxScroll = 0;
            return;
        }
        int rows = (offers.size() + cols - 1) / cols;
        int contentH = rows * (ch + gap) - gap;
        maxScroll = Math.max(0, contentH - (gy1 - gy0));
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        gridY0 = gy0;
        gridY1 = gy1;
        g.enableScissor(x0 - 4, gy0, x0 + cw + 4, gy1);
        int points = ClientPoints.points();
        for (int i = 0; i < offers.size(); i++) {
            ShopCatalog.Offer it = offers.get(i);
            int col = i % cols;
            int row = i / cols;
            // Cards drop into place one frame apart: 6, 2, then 0 pixels above their slot.
            long ct = Ui.now() - openedAt - (long) ((6 + i) * Ui.FRAME_MS);
            if (ct < 0 && !Ui.reduce()) {
                continue;
            }
            int x = x0 + col * (cwid + gap);
            int y = gy0 + row * (ch + gap) - scroll - Math.round(Ui.steps(ct, 1, 6.0F, 2.0F, 0.0F));
            if (y > gy1 || y + ch < gy0) {
                continue;
            }
            int owned = counted(it);
            boolean fit = fits.contains(it.id());
            boolean full = owned >= it.limit();
            int price = price(it);
            boolean afford = points >= price;
            String only = it.only() == null ? null : it.only() == PlayerRole.HUNTER ? "hunter" : "runner";
            boolean barred = "none".equals(r) || (only != null && !only.equals(r));
            boolean hover = mouseX >= x && mouseX < x + cwid && mouseY >= Math.max(y, gy0) && mouseY < Math.min(y + ch, gy1);
            boolean armed = it.id().equals(confirmId);
            boolean flash = it.id().equals(flashId) && Ui.first(Ui.now() - flashAt);
            Ui.plate(g, x, y, cwid, ch, flash ? Ui.PAPER : hover && !full && !barred ? Ui.PANEL2 : Ui.PANEL, 4);
            if ((!afford || barred) && !full) {
                Ui.stripes(g, x + 1, y + 1, cwid - 2, ch - 2, Ui.alpha(Ui.PAPER, 0.035F), 0);
            }
            Ui.fade = full || barred ? 0.4F : 1.0F;
            if (fit && !full) {
                Ui.fill(g, x, y + 2, x + 2, y + ch - 2, Ui.LIME);
            }
            Ui.fill(g, x + 5, y + 5, x + 21, y + 21, 0xFF24242C);
            Icons.draw(g, it.icon(), x + 5, y + 5, 2);
            List<String> names = nameLines(font, name(it), cwid);
            for (int j = 0; j < names.size(); j++) {
                Ui.text(g, font, names.get(j), x + 25, y + 5 + 10 * j, flash ? Ui.INK : Ui.PAPER, !flash);
            }
            String sub = it.teamLimit() ? tr("console.shop.team_limit", it.limit())
                    : "none".equals(r) && only != null ? tr("console.shop.only." + only) : tr("console.shop.cat." + it.category());
            int subColor = it.teamLimit() ? Ui.LIME : "none".equals(r) && only != null ? ConsoleScreen.teamColor(only) : Ui.DIM;
            // The side, limit or category line keeps right under this card's own name, which may take one line fewer.
            Ui.text(g, font, subLine(font, sub, cwid), x + 25, y + 5 + 10 * names.size(), flash ? Ui.INK : subColor, false);
            List<String> whens = whenLines(font, when(it), cwid);
            for (int j = 0; j < whens.size(); j++) {
                Ui.text(g, font, whens.get(j), x + 5, y + 45 + ne + 10 * j, flash ? Ui.INK : fit ? Ui.LIME : Ui.MUTED, false);
            }
            String cost = String.valueOf(price);
            Ui.big(g, font, cost, x + 5, y + 26 + ne, 2, afford ? acc(Ui.LIME) : Ui.MAG, true);
            Ui.text(g, font, tr("console.shop.unit"), x + 7 + font.width(cost) * 2, y + 33 + ne, Ui.MUTED, false);
            if (it.limit() <= 6) {
                for (int p = 0; p < it.limit(); p++) {
                    int qx = x + cwid - 6 - (it.limit() - p) * 5;
                    Ui.fill(g, qx, y + 36 + ne, qx + 3, y + 40 + ne, p < owned ? Ui.PAPER : Ui.alpha(Ui.PAPER, 0.2F));
                }
            }
            Ui.fade = 1.0F;
            String note = null;
            int noteColor = Ui.MAG;
            if (full) {
                note = tr("console.shop.full");
                noteColor = Ui.MUTED;
            } else if (barred && hover) {
                note = tr("none".equals(r) ? "console.shop.no_team_short" : "console.shop.wrong_side");
            } else if (!afford && hover) {
                note = tr("console.shop.short", price - points);
            }
            if (note != null) {
                Ui.textRight(g, font, note, x + cwid - 6, y + 26 + ne, noteColor, false);
            } else if (fit && !full) {
                // The lime tag of an offer that fits now sits on the price row, where a hovered card's note goes.
                String tag = tr("console.shop.fits");
                int tagW = font.width(tag) + 6;
                Ui.plate(g, x + cwid - tagW - 3, y + 25 + ne, tagW, 10, Ui.LIME, 1);
                Ui.text(g, font, tag, x + cwid - tagW, y + 26 + ne, Ui.INK, false);
            }
            if (hover) {
                hovered = it;
            }
            if (hover && !full && !barred && !armed) {
                Ui.frame(g, x, y, cwid, ch, Ui.alpha(Ui.LIME, 0.7F));
            }
            if (armed) {
                float left = 1 - (Ui.now() - confirmAt) / (float) CONFIRM_MS;
                Ui.frame(g, x, y, cwid, ch, Ui.LIME);
                Ui.fill(g, x + 1, y + ch - 11, x + 1 + Math.round((cwid - 2) * left), y + ch - 1, Ui.LIME);
                Ui.text(g, font, Ui.fit(font, tr("console.shop.confirm"), cwid - 10), x + 5, y + ch - 10, Ui.INK, false);
            }
            int top = Math.max(y, gy0);
            int bottom = Math.min(y + ch, gy1);
            if (bottom > top) {
                hits.add(new Hit(it.id(), x, top, x + cwid, bottom, () -> buy(it, only)));
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int th = Math.max(10, Math.round((gy1 - gy0) * (float) (gy1 - gy0) / contentH));
            int ty = gy0 + Math.round((gy1 - gy0 - th) * scroll / (float) maxScroll);
            Ui.fill(g, x0 + cw + 6, gy0, x0 + cw + 7, gy1, Ui.alpha(Ui.PAPER, 0.08F));
            Ui.fill(g, x0 + cw + 5, ty, x0 + cw + 8, ty + th, acc(Ui.LIME));
        }
    }

    private void buy(ShopCatalog.Offer it, String only) {
        String r = role();
        String name = Component.translatable(it.nameKey()).getString();
        int price = price(it);
        var sync = ClientGameStatus.latest();
        if (sync == null || !sync.config().shopEnabled()) {
            say(tr("console.shop.disabled"), Ui.MAG);
        } else if ("none".equals(r)) {
            say(tr("console.shop.need_team"), Ui.MAG);
        } else if (sync.gameState() != GameState.RUNNING) {
            say(tr("console.shop.not_running"), Ui.MAG);
        } else if (only != null && !only.equals(r)) {
            say(tr("console.shop.side_only", name, tr("console.team." + only)), Ui.MAG);
        } else if (counted(it) >= it.limit()) {
            say(tr(it.teamLimit() ? "console.shop.team_limit_reached" : "console.shop.limit", name), Ui.MAG);
        } else if (ClientPoints.points() < price) {
            say(tr("console.shop.need_points", price - ClientPoints.points()), Ui.MAG);
        } else if (it.id().equals(confirmId) && Ui.now() - confirmAt <= CONFIRM_MS) {
            if (ClientPlayNetworking.canSend(HunterWildcardPackets.C2S_SHOP_BUY)) {
                ClientPlayNetworking.send(new HunterWildcardPackets.ShopBuyPayload(it.id()));
            }
        } else {
            confirmId = it.id();
            confirmAt = Ui.now();
            Sfx.play(Sfx.CLICK, 0.6F);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (click.x() >= h.x1() && click.x() < h.x2() && click.y() >= h.y1() && click.y() < h.y2()) {
                    h.click().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (my >= gridY0 && my < gridY1 && maxScroll > 0) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(vertical * 16)));
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings.isShopKey(input)) {
            onClose();
            return true;
        }
        return super.keyPressed(input);
    }
}
