package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * The M console of Manhunt Wildcard 2.0: identity and page index on the left, the page on the right, ported from
 * the approved prototype ({@code ui-prototype/index.html}).
 *
 * <p>Opening builds the screen in order: rule line, title, page index one entry per frame, page content sliding in,
 * accent colour last. Switching pages slides the new content in and marks the index with one inverted frame. This
 * class holds the frame (identity, page index, side column, footer, status bar, tooltip), page switching and input
 * routing; each page is its own class ({@link MatchPage}, {@link RulesPage}, {@link WildPage}, {@link DisplayPage},
 * {@link ResultPage}). The shared widgets live in {@link ConsoleWidgets}, number and text editing in
 * {@link ConsoleEdit}, the dropdown in {@link ConsoleDropdown}, one-shot effects in {@link ConsoleFx} and the per-key
 * animation clocks in {@link ConsoleMotion}; pages reach them through the methods of this class.</p>
 *
 * <p>Input follows the prototype: every interactive element registers a hit box while it is drawn; a click goes to
 * the last box under the mouse (the one drawn on top). Boxes outside the current clip band are dropped, so a
 * scrolled-away row cannot be clicked.</p>
 */
public final class ConsoleScreen extends Screen {
    public static final int LW = 122;
    /**
     * The mod's title in the top left corner (the tutorial's frame shows it too), drawn by
     * scripts/make_title_assets.py at {@link #LOGO_W} x {@link #LOGO_H} units, 4 texels each.
     */
    public static final Identifier LOGO = Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "textures/gui/console/logo.png");
    public static final int LOGO_W = 90;
    public static final int LOGO_H = 23;
    /** What the logo reads; a language whose name for the mod says the same does not repeat it under the logo. */
    private static final String LOGO_WORDS = "Manhunt Wildcard";
    private static final long STATUS_MS = 2600L;

    /** A page index entry; {@code num} 00 is the result page, shown only after a round. */
    private record Tab(String id, String num, String nameKey, String micro) {
    }

    private static final Tab RESULT = new Tab("result", "00", "console.tab.result", "RESULT");
    private static final Tab MATCH = new Tab("match", "01", "console.tab.match", "MATCH");
    private static final Tab RULES = new Tab("rules", "02", "console.tab.rules", "RULES");
    private static final Tab WILD = new Tab("wild", "03", "console.tab.wild", "WILDCARDS");
    private static final Tab DISPLAY = new Tab("display", "04", "console.tab.display", "DISPLAY");
    private static final Tab DEBUG = new Tab("debug", "05", "console.tab.debug", "DEBUG");

    private record Hit(int x1, int y1, int x2, int y2, Runnable click, Runnable down, String id) {
    }

    private record ScrollArea(String key, int x1, int y1, int x2, int y2, int max) {
    }

    /** One entry of a dropdown: stored value, shown label, optional 8×8 icon name. */
    public record Option(String value, String label, String icon) {
        public Option(String value, String label) {
            this(value, label, null);
        }
    }

    /** Number box spec: TIME shows m:ss and accepts seconds or m:ss; NUM shows the unit after the value. */
    public record NumSpec(String label, boolean time, String unit, int min, int max) {
    }

    public record Enter(boolean vis, int dx, long d) {
    }

    // ---------------------------------------------------------------- state

    private final List<Hit> hits = new ArrayList<>();
    private final List<ScrollArea> scrollAreas = new ArrayList<>();
    private final Map<String, Integer> scroll = new HashMap<>();
    private final ConsoleMotion motion = new ConsoleMotion();
    private final ConsoleFx fx = new ConsoleFx();
    private final ConsoleEdit edit = new ConsoleEdit(this);
    private final ConsoleDropdown dropdown = new ConsoleDropdown(this);
    private final ConsoleWidgets widgets = new ConsoleWidgets(this);
    private final MatchPage matchPage = new MatchPage(this);
    private final RulesPage rulesPage = new RulesPage(this);
    private final WildPage wildPage = new WildPage(this);
    private final DisplayPage displayPage = new DisplayPage(this);
    private final ResultPage resultPage = new ResultPage(this);
    private final DebugPage debugPage = new DebugPage(this);

    private GuiGraphicsExtractor current;
    private long openedAt;
    /** The last console closed on the debug page: the next one opens there again (see {@link DebugPage}). */
    private static boolean reopenDebug;

    private String tab = MATCH.id();
    private String prevTab = MATCH.id();
    private long tabAt = -100_000L;
    private int[] clip;
    private String hoveredId;
    private List<String> tip;
    private int tipX;
    private int tipY;
    private String status;
    private int statusColor;
    private long statusAt = -100_000L;
    private long lastPending;
    private int mouseX = -1;
    private int mouseY = -1;

    public ConsoleScreen() {
        super(Component.translatable("hunterwildcard.console.title"));
    }

    /**
     * Opens on the debug page when the last console was closed there (a preview closes it), on the result page right
     * after a round, otherwise on the match page.
     */
    public static ConsoleScreen open() {
        ConsoleScreen screen = new ConsoleScreen();
        if (reopenDebug && DebugPage.available()) {
            screen.tab = DEBUG.id();
            screen.prevTab = DEBUG.id();
        } else if (hasResult()) {
            screen.tab = RESULT.id();
            screen.prevTab = RESULT.id();
        }
        return screen;
    }

    @Override
    protected void init() {
        openedAt = Ui.now();
        RulesDraft.rebase();
        if (ClientPlayNetworking.canSend(HunterWildcardPackets.C2S_REQUEST_CONFIG)) {
            ClientPlayNetworking.send(new HunterWildcardPackets.RequestConfigPayload());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- data shortcuts for pages

    public Font font() {
        return font;
    }

    public GuiGraphicsExtractor g() {
        return current;
    }

    public int gw() {
        return width;
    }

    public int gh() {
        return height;
    }

    public long t() {
        return Ui.now();
    }

    public int mx() {
        return mouseX;
    }

    public int my() {
        return mouseY;
    }

    public static SyncConfigPayload sync() {
        return ClientGameStatus.latest();
    }

    public static boolean op() {
        return ClientGameStatus.canManage();
    }

    public static GameState phase() {
        SyncConfigPayload s = sync();
        return s == null ? GameState.WAITING : s.gameState();
    }

    public static boolean inGame() {
        GameState p = phase();
        return p == GameState.PREPARING || p == GameState.RUNNING;
    }

    /** "hunter", "runner" or "none" for the local player. */
    public static String role() {
        SyncConfigPayload s = sync();
        if (s == null || !s.playerInTeam()) {
            return "none";
        }
        return s.playerRole().endsWith("role.hunter") ? "hunter" : s.playerRole().endsWith("role.runner") ? "runner" : "none";
    }

    public static boolean hasResult() {
        var d = ClientGameStatus.details;
        return d != null && !d.winner().isEmpty() && phase() != GameState.RUNNING && phase() != GameState.PREPARING;
    }

    public static int teamColor(String team) {
        return "hunter".equals(team) ? Ui.HUNT : "runner".equals(team) ? Ui.RUN : Ui.MUTED;
    }

    /** Translated console string, {@code hunterwildcard.} prefixed. */
    public static String tr(String key, Object... args) {
        return I18n.get("hunterwildcard." + key, args);
    }

    /** A string that may be a translation key (server specs) shown as text. */
    public static String text(String keyOrText) {
        return keyOrText != null && keyOrText.startsWith("hunterwildcard.") && net.minecraft.locale.Language.getInstance().has(keyOrText) ? I18n.get(keyOrText) : keyOrText;
    }

    public void send(CustomPacketPayload payload) {
        if (ClientPlayNetworking.canSend(payload.type())) {
            ClientPlayNetworking.send(payload);
        } else {
            status(tr("console.status.no_server"), Ui.MAG);
        }
    }

    // ---------------------------------------------------------------- timing helpers

    public long since(long at) {
        return Ui.now() - at;
    }

    public long guiT() {
        return since(openedAt);
    }

    /** Time base of the current page's entrance: the later of opening and switching to it. */
    public long pageBase() {
        return Math.max(openedAt, tabAt);
    }

    /** Skeleton and content first, accent colour last (first 12 frames after opening). */
    public int acc(int color) {
        return guiT() < 12 * Ui.FRAME_MS && !Ui.reduce() ? Ui.PAPER : color;
    }

    /** Content block {@code i} slides in from 22 pixels right, fast then slow. */
    public Enter enter(int i) {
        long d = Ui.now() - pageBase() - (long) ((4 + i * 2) * Ui.FRAME_MS);
        return new Enter(d >= 0 || Ui.reduce(), Math.round(22 * (1 - Ui.remain(d))), d);
    }

    /** Block {@code i} slides in from {@code dist} pixels (negative: from the left), fast then slow. */
    public Enter enterFrom(int i, int dist) {
        long d = Ui.now() - pageBase() - (long) ((3 + i * 2) * Ui.FRAME_MS);
        return new Enter(d >= 0 || Ui.reduce(), Math.round(dist * (1 - Ui.remain(d, 0.62))), d);
    }

    public int cx0() {
        return LW + 16;
    }

    public int cw() {
        return width - LW - 16 - 14;
    }

    // ---------------------------------------------------------------- per-key animation clocks (see ConsoleMotion)

    public void mark(String key) {
        motion.mark(key);
    }

    public void mark(String key, long delayMs) {
        motion.mark(key, delayMs);
    }

    public long markT(String key) {
        return motion.markT(key);
    }

    public void shake(String key) {
        motion.shake(key);
    }

    public int shakeX(String key) {
        return motion.shakeX(key);
    }

    /** Odometer number: walks one step per frame towards {@code target}; returns {value, ms since last step}. */
    public int[] roll(String key, int target) {
        return motion.roll(key, target);
    }

    // ---------------------------------------------------------------- hits, clip, scroll

    public void hit(int x1, int y1, int x2, int y2, Runnable click) {
        addHit(x1, y1, x2, y2, click, null, null);
    }

    public void hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
        addHit(x1, y1, x2, y2, click, null, id);
    }

    /** The box registered under {@code id} in the last frame as {x1, y1, x2, y2} in GUI pixels, for the tests; or null. */
    public int[] hitRect(String id) {
        for (Hit h : hits) {
            if (id.equals(h.id())) {
                return new int[]{h.x1(), h.y1(), h.x2(), h.y2()};
            }
        }
        return null;
    }

    /** A box that acts on mouse down (press-and-hold buttons, slider drags). */
    public void hitDown(int x1, int y1, int x2, int y2, Runnable down) {
        addHit(x1, y1, x2, y2, null, down, null);
    }

    /** Registers a hit box clipped to the current band; {@code down}, when set, runs on mouse down instead of {@code click}. */
    void addHit(int x1, int y1, int x2, int y2, Runnable click, Runnable down, String id) {
        if (clip != null) {
            y1 = Math.max(y1, clip[0]);
            y2 = Math.min(y2, clip[1]);
            if (y2 <= y1) {
                return;
            }
        }
        hits.add(new Hit(x1, y1, x2, y2, click, down, id == null ? x1 + ":" + y1 : id));
    }

    public boolean mouseIn(int x1, int y1, int x2, int y2) {
        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2
                && (clip == null || (mouseY >= clip[0] && mouseY < clip[1]));
    }

    /** Clips drawing and hit boxes to the band {@code y0..y1} (and {@code x0..x1} for drawing). */
    public void clip(int x0, int y0, int x1, int y1) {
        current.enableScissor(x0, y0, x1, y1);
        clip = new int[]{y0, y1};
    }

    public void unclip() {
        current.disableScissor();
        clip = null;
    }

    /** Registers a wheel-scrollable area and returns its clamped offset. */
    public int scroll(String key, int x1, int y1, int x2, int y2, int max) {
        int v = Math.max(0, Math.min(max, scroll.getOrDefault(key, 0)));
        scroll.put(key, v);
        scrollAreas.add(new ScrollArea(key, x1, y1, x2, y2, max));
        return v;
    }

    public void setScroll(String key, int value) {
        scroll.put(key, value);
    }

    public void scrollbar(GuiGraphicsExtractor g, int x, int y0, int y1, int total, int offset, int max) {
        widgets.scrollbar(g, x, y0, y1, total, offset, max);
    }

    // ---------------------------------------------------------------- feedback

    public void status(String message, int color) {
        status(message, color, true);
    }

    /** {@code chime} false: the caller plays its own sound for the action. */
    public void status(String message, int color, boolean chime) {
        status = message;
        statusColor = color;
        statusAt = Ui.now();
        if (chime) {
            Sfx.play(color == Ui.MAG ? Sfx.DENY : Sfx.CONFIRM, 0.6F);
        }
    }

    public boolean statusShown() {
        return status != null && since(statusAt) < STATUS_MS;
    }

    public void tip(List<String> lines, int x, int y) {
        tip = lines;
        tipX = x;
        tipY = y;
    }

    /** Tooltip near the mouse, wrapped to 180 pixels. */
    public void tipAtMouse(String... lines) {
        List<String> wrapped = new ArrayList<>();
        for (String line : lines) {
            wrapped.addAll(Ui.wrap(font, line, 180, 4));
        }
        tip(wrapped, mouseX + 8, mouseY + 8);
    }

    // ---------------------------------------------------------------- one-shot effects (see ConsoleFx)

    /** Impact frame: four frames growing outwards, one step per frame. */
    public void fxRing(int x, int y, int w, int h, int color, long delayMs) {
        fx.ring(x, y, w, h, color, delayMs);
    }

    /** A falling shard with gravity. */
    public void fxShard(int x, int y, float vx, float vy, int size, int color, long delayMs) {
        fx.shard(x, y, vx, vy, size, color, delayMs);
    }

    /** Cause-to-effect line: reaches down in two frames, withdraws in three. */
    public void fxDrop(int x, int y0, int y1, int color, long delayMs) {
        fx.drop(x, y0, y1, color, delayMs);
    }

    /** A token that jumps along an arc from (x0, y0) to (x1, y1), fast then slow, with two trailing frames. */
    public void fxToken(int x0, int y0, int x1, int y1, int arc, int color, Runnable onLand) {
        fx.token(x0, y0, x1, y1, arc, color, onLand);
    }

    /** A bright line sweeping from y0 to y1 (applying rules). */
    public void fxScan(int x0, int x1, int y0, int y1) {
        fx.scan(x0, x1, y0, y1);
    }

    /** A heart breaking into six pieces. */
    public void heartBurst(int cx, int cy, long delayMs) {
        fx.heartBurst(cx, cy, delayMs);
    }

    public void clearFx() {
        fx.clear();
    }

    public void drawFx(GuiGraphicsExtractor g) {
        fx.draw(g);
    }

    // ---------------------------------------------------------------- frame

    private List<Tab> tabs() {
        List<Tab> list = new ArrayList<>();
        if (hasResult()) {
            list.add(RESULT);
        }
        list.add(MATCH);
        list.add(RULES);
        list.add(WILD);
        list.add(DISPLAY);
        if (DebugPage.available()) {
            list.add(DEBUG);
        }
        return list;
    }

    /** Switches to page {@code id} ("match", "rules", "wild", "display", "result", "debug") with the usual entrance. */
    public void showTab(String id) {
        switchTab(id);
    }

    private void switchTab(String id) {
        if (id.equals(tab)) {
            return;
        }
        commitFocus(false);
        prevTab = tab;
        tab = id;
        tabAt = Ui.now();
        dropdown.close();
        clearFx();
        Sfx.play(Sfx.TAB, 0.5F);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, Ui.alpha(Ui.INK, 0.88F));
        Ui.scanlines(g, 0, 0, width, height, 0x06FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        current = g;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        scrollAreas.clear();
        tip = null;
        clip = null;
        Ui.fade = 1.0F;
        RulesDraft.rebase();
        watchPending();
        List<Tab> list = tabs();
        if (list.stream().noneMatch(t -> t.id().equals(tab))) {
            tab = MATCH.id();
        }
        long ot = guiT();
        Ui.fill(g, LW, 10, LW + 1, 10 + Math.round((height - 30) * Ui.steps(ot, 1, 0.35F, 0.7F, 1.0F)), Ui.alpha(Ui.PAPER, 0.14F));
        drawIdentity(g, ot);
        drawIndex(g, ot, list);
        drawSide(g, list.size());
        drawFooter(g);
        switch (tab) {
            case "result" -> resultPage.render(g);
            case "rules" -> rulesPage.render(g);
            case "wild" -> wildPage.render(g);
            case "display" -> displayPage.render(g);
            case "debug" -> debugPage.render(g);
            default -> matchPage.render(g);
        }
        clip = null;
        Ui.fade = 1.0F;
        if (statusShown()) {
            drawStatus(g, cx0(), height - 28, cw() - 96);
        }
        dropdown.draw(g);
        drawTip(g);
        String nowHovered = null;
        for (Hit h : hits) {
            if (mouseX >= h.x1() && mouseX < h.x2() && mouseY >= h.y1() && mouseY < h.y2()) {
                nowHovered = h.id();
            }
        }
        if (nowHovered != null && !nowHovered.equals(hoveredId)) {
            Sfx.hover();
        }
        hoveredId = nowHovered;
        widgets.fireHeld();
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    /** Reports the server's answer to an apply request (the draft bar shows it). */
    private void watchPending() {
        if (lastPending != 0 && ConfigDraft.pendingId == 0) {
            if (ConfigDraft.failed) {
                status(text(ConfigDraft.message), Ui.MAG);
            } else {
                // No revert: the next snapshot becomes the base, so edits made while waiting stay as changes.
                status(tr("console.status.applied"), Ui.LIME);
            }
        }
        lastPending = ConfigDraft.pendingId;
    }

    private void drawIdentity(GuiGraphicsExtractor g, long ot) {
        if (ot < 2 * Ui.FRAME_MS && !Ui.reduce()) {
            return;
        }
        if (Ui.first(ot - (long) (2 * Ui.FRAME_MS), 3)) {
            Ui.image(g, LOGO, 8, 9, LOGO_W, LOGO_H, Ui.HUNT);
        }
        Ui.image(g, LOGO, 11, 9, LOGO_W, LOGO_H, 0xFFFFFFFF);
        String name = tr("console.title");
        if (!name.equalsIgnoreCase(LOGO_WORDS)) {
            Ui.chevron(g, 14, 37, 1, acc(Ui.LIME), 5);
            Ui.chevron(g, 19, 37, 1, acc(Ui.LIME), 5);
            Ui.textFit(g, font, name, 27, 36, LW - 30, Ui.MUTED, false);
        }
    }

    private void drawIndex(GuiGraphicsExtractor g, long ot, List<Tab> list) {
        int y0 = 54;
        int step = 18;
        long tt = since(tabAt);
        int ti = indexOf(list, tab);
        int pi = Math.max(0, indexOf(list, prevTab));
        int barY = Math.round(y0 + pi * step + (ti - pi) * step * Ui.remain(tt, 0.6));
        for (int i = 0; i < list.size(); i++) {
            Tab t = list.get(i);
            int iy = y0 + i * step;
            long at = ot - (long) ((3 + i) * Ui.FRAME_MS);
            if (at < 0 && !Ui.reduce()) {
                continue;
            }
            boolean active = t.id().equals(tab);
            boolean hover = mouseIn(8, iy - 4, LW - 6, iy + 13);
            boolean inv = Ui.first(at) || (active && Ui.first(tt));
            if (inv) {
                Ui.fill(g, 8, iy - 3, LW - 10, iy + 11, Ui.PAPER);
            }
            int hx = hover && !active ? 2 : 0;
            int numColor = t == RESULT ? Ui.MAG : Ui.LIME;
            String name = tr(t.nameKey());
            Ui.text(g, font, t.num(), 14 + hx, iy, inv ? Ui.INK : active ? acc(numColor) : Ui.DIM, false);
            Ui.text(g, font, name, 30 + hx, iy, inv ? Ui.INK : active || hover ? Ui.PAPER : Ui.MUTED, !inv);
            if (active && LW - 14 - Ui.spacedWidth(font, t.micro(), 1) > 34 + font.width(name) + 6) {
                Ui.spaced(g, font, t.micro(), LW - 12 - Ui.spacedWidth(font, t.micro(), 1), iy, Ui.DIM, 1);
            }
            if (hover && !active) {
                Ui.fill(g, 30 + hx, iy + 10, 30 + hx + font.width(name), iy + 11, Ui.MAG);
            }
            String id = t.id();
            hit("tab:" + id, 8, iy - 4, LW - 6, iy + 13, () -> switchTab(id));
        }
        if (ot >= 3 * Ui.FRAME_MS || Ui.reduce()) {
            Ui.fill(g, 8, barY - 2, 10, barY + 10, acc(Ui.LIME));
        }
    }

    private static int indexOf(List<Tab> list, String id) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(id)) {
                return i;
            }
        }
        return 0;
    }

    /** Own team and (while the shop is on) the points counter at the bottom of the left column. */
    private void drawSide(GuiGraphicsExtractor g, int tabCount) {
        int y = height - 52;
        if (y <= 54 + tabCount * 18 + 6) {
            return;
        }
        String r = role();
        Ui.text(g, font, "none".equals(r) ? tr("console.team.none") : tr("console.team." + r), 14, y - 12, teamColor(r), false);
        SyncConfigPayload s = sync();
        if (s == null || !s.config().shopEnabled()) {
            return;
        }
        String label = tr("console.points");
        Ui.text(g, font, label, 14, y, Ui.MUTED, false);
        Ui.spaced(g, font, "POINTS", 14 + font.width(label) + 6, y, Ui.DIM, 1);
        String value = String.valueOf(ClientPoints.points());
        long pd = since(ClientPoints.changedAt());
        int k = Ui.scaleToFit(font, value, 3, LW - 30);
        if (Ui.first(pd, 3)) {
            Ui.big(g, font, String.valueOf(ClientPoints.before()), 14, y + 8, k, Ui.alpha(Ui.MAG, 0.9F), false);
        }
        Ui.big(g, font, value, 14, y + 11, k, Ui.first(pd) ? Ui.PAPER : acc(Ui.LIME), true);
        int bx = 14 + font.width(value) * k + 6;
        String shop = tr("console.shop_hint");
        if (bx + font.width(shop) < LW - 4) {
            Ui.text(g, font, shop, bx, y + 26, Ui.DIM, false);
        }
    }

    private void drawFooter(GuiGraphicsExtractor g) {
        String hint = tr("console.footer");
        int hw = font.width(hint);
        int fy = height - 11;
        Ui.text(g, font, hint, width - 12 - hw, fy, Ui.MUTED, false);
        int x1 = cx0();
        int x2 = width - 22 - hw;
        if (x2 - x1 <= 40) {
            return;
        }
        // Coordinate ticker: only there to be seen, stepped ten times a second.
        String tick = "X+00128 Z-00064 // X-01204 Z+00588 // X+00932 Z+01377 // X-00415 Z-00870 // ";
        int tw = font.width(tick) + 1;
        int off = Ui.reduce() ? 0 : (int) ((Ui.now() / 100) % tw);
        g.enableScissor(x1, fy - 1, x2, fy + 9);
        for (int x = x1 - off; x < x2; x += tw) {
            Ui.text(g, font, tick, x, fy, Ui.alpha(Ui.MUTED, 0.38F), false);
        }
        g.disableScissor();
    }

    private void drawStatus(GuiGraphicsExtractor g, int x, int y, int maxW) {
        String shown = Ui.fit(font, status, maxW - 12);
        int w = font.width(shown) + 12;
        boolean inv = Ui.first(since(statusAt));
        Ui.plate(g, x, y, w, 12, inv ? Ui.PAPER : Ui.alpha(Ui.INK, 0.95F), 2);
        Ui.fill(g, x, y + 2, x + 2, y + 10, statusColor);
        Ui.text(g, font, shown, x + 7, y + 2, inv ? Ui.INK : Ui.PAPER, false);
    }

    private void drawTip(GuiGraphicsExtractor g) {
        if (tip == null || tip.isEmpty()) {
            return;
        }
        int w = 0;
        for (String line : tip) {
            w = Math.max(w, font.width(line));
        }
        w += 12;
        int h = tip.size() * 10 + 6;
        int x = Math.min(tipX, width - w - 4);
        int y = Math.min(tipY, height - h - 4);
        Ui.plate(g, x, y, w, h, Ui.alpha(Ui.INK, 0.96F), 2);
        Ui.fill(g, x, y + 2, x + 2, y + h - 2, Ui.LIME);
        for (int i = 0; i < tip.size(); i++) {
            Ui.text(g, font, tip.get(i), x + 7, y + 3 + i * 10, Ui.PAPER, false);
        }
    }

    // ---------------------------------------------------------------- shared widgets (see ConsoleWidgets)

    public void pageHeader(GuiGraphicsExtractor g, String num, String title, String micro, String right, int rightColor) {
        widgets.pageHeader(g, num, title, micro, right, rightColor);
    }

    /** A page header whose right end keeps {@code reserve} pixels free for the page's own control. */
    public void pageHeader(GuiGraphicsExtractor g, String num, String title, String micro, String right, int rightColor, int reserve) {
        widgets.pageHeader(g, num, title, micro, right, rightColor, reserve);
    }

    public void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
        widgets.panel(g, x, y, w, h, accent);
    }

    /**
     * Small button. {@code primary}: accent background; {@code danger}: press and hold for 0.9 s; {@code color}: a
     * side bar in that colour (0 for none); a disabled button draws dim and registers no hit box.
     */
    public void btn(GuiGraphicsExtractor g, String id, int x, int y, int w, int h, String label,
                    boolean primary, boolean disabled, boolean danger, int color, Runnable action) {
        widgets.btn(g, id, x, y, w, h, label, primary, disabled, danger, color, action);
    }

    public void btn(GuiGraphicsExtractor g, String id, int x, int y, int w, int h, String label, boolean primary, Runnable action) {
        widgets.btn(g, id, x, y, w, h, label, primary, false, false, 0, action);
    }

    /** Underlined text link; returns its width. */
    public int linkBtn(GuiGraphicsExtractor g, int x, int y, String label, int color, Runnable action) {
        return widgets.linkBtn(g, x, y, label, color, action);
    }

    /** The width a switch needs, its word included. */
    public int toggleWidth() {
        return widgets.toggleWidth();
    }

    /** On/off switch with its state word on the left; the knob slides fast then slow. */
    public void toggle(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, boolean on, boolean off, Consumer<Boolean> set) {
        widgets.toggle(g, key, x, y, w, h, on, off, set);
    }

    /** Horizontal slider with its value on the right; drag or click on the track. */
    public void slider(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, int value, int min, int max, String unit, IntConsumer set) {
        widgets.slider(g, key, x, y, w, h, value, min, max, unit, set);
    }

    /** The draft bar of the rules and wildcard pages: change count on the left, revert and apply on the right. */
    public void draftBar(GuiGraphicsExtractor g) {
        widgets.draftBar(g);
    }

    // ---------------------------------------------------------------- dropdown (see ConsoleDropdown)

    public void dropBox(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, List<Option> options, String value,
                        boolean off, Consumer<String> pick) {
        dropdown.box(g, key, x, y, w, h, options, value, off, pick);
    }

    public boolean dropdownOpen(String key) {
        return dropdown.isOpen(key);
    }

    void closeDropdown() {
        dropdown.close();
    }

    // ---------------------------------------------------------------- number and text editing (see ConsoleEdit)

    /** Formats a number box value: m:ss for times, the plain number otherwise. */
    public static String fmt(NumSpec spec, int v) {
        return spec.time() ? Ui.mmss(v) : String.valueOf(v);
    }

    /**
     * Number box: click to type, Enter or a click elsewhere commits; out-of-range input is refused with a status
     * message. {@code kick} (+1/-1) set through {@link #kick} nudges the digits after a stepper press.
     */
    public void numBox(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, NumSpec spec, int value, boolean off,
                       boolean showUnit, IntConsumer set) {
        edit.numBox(g, key, x, y, w, h, spec, value, off, showUnit, set);
    }

    /**
     * Starts typing a number for {@code key} without a drawn box, for pages that draw the value themselves (large
     * type). Register the click area with {@code hit("num:" + key, ...)} so clicks on it keep the focus; read what is
     * typed with {@link #editBuffer}. Enter commits (out-of-range input is refused), Escape cancels.
     */
    public void beginEdit(String key, NumSpec spec, int value, IntConsumer set) {
        edit.beginEdit(key, spec, value, set);
    }

    /** What is being typed for {@code key}; null when that number is not being edited. */
    public String editBuffer(String key) {
        return edit.editBuffer(key);
    }

    /** True right after editing starts, before the first key (the whole value is selected and is replaced by typing). */
    public boolean editFresh(String key) {
        return edit.editFresh(key);
    }

    /** The refusal message after Enter on bad input, or null. */
    public String editError(String key) {
        return edit.editError(key);
    }

    /** Marks a value change made by a stepper so the number box nudges in that direction. */
    public void kick(String key, int dir) {
        edit.kick(key, dir);
    }

    /** True while a text or number box has the keyboard (pages must not treat keys as shortcuts then). */
    public boolean typing() {
        return edit.typing();
    }

    public boolean focused(String key) {
        return edit.focused(key);
    }

    /**
     * Free-text box (search): typing updates the value at once through {@code set}; Enter or Escape leaves the box.
     * Shows {@code placeholder} in dim text while empty and unfocused.
     */
    public void textBox(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String value, String placeholder,
                        int maxLength, Consumer<String> set) {
        edit.textBox(g, key, x, y, w, h, value, placeholder, maxLength, set);
    }

    /** Commits the focused number box. Strict (Enter): keeps the box open on bad input; otherwise restores the value. */
    public void commitFocus(boolean strict) {
        edit.commitFocus(strict);
    }

    /** Leaves the focused box without committing it. */
    void cancelEdit() {
        edit.cancel();
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(click, doubled);
        }
        Hit top = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (click.x() >= h.x1() && click.x() < h.x2() && click.y() >= h.y1() && click.y() < h.y2()) {
                top = h;
                break;
            }
        }
        boolean keepFocus = top != null && edit.ownsHit(top.id());
        if (!keepFocus) {
            commitFocus(false);
        }
        if (top == null) {
            dropdown.close();
            return super.mouseClicked(click, doubled);
        }
        if (top.down() != null) {
            top.down().run();
        } else if (top.click() != null) {
            top.click().run();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        widgets.release();
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
        if (widgets.dragTo(click.x())) {
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        dropdown.close();
        for (int i = scrollAreas.size() - 1; i >= 0; i--) {
            ScrollArea a = scrollAreas.get(i);
            if (mx >= a.x1() && mx < a.x2() && my >= a.y1() && my < a.y2() && a.max() > 0) {
                int v = scroll.getOrDefault(a.key(), 0) - (int) Math.round(vertical * 16);
                scroll.put(a.key(), Math.max(0, Math.min(a.max(), v)));
                return true;
            }
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int key = input.key();
        if (edit.keyPressed(key)) {
            return true;
        }
        if (dropdown.isOpen() && key == GLFW.GLFW_KEY_ESCAPE) {
            dropdown.close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            List<Tab> list = tabs();
            int i = indexOf(list, tab);
            int next = (i + (input.hasShiftDown() ? list.size() - 1 : 1)) % list.size();
            switchTab(list.get(next).id());
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return edit.charTyped(event) || super.charTyped(event);
    }

    /** Server answers to team and game actions (not rule saves, which the draft bar reports). */
    public static void receiveOperationResult(HunterWildcardPackets.OperationResultPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof ConsoleScreen screen && !payload.message().isEmpty()) {
            screen.status(com.xiaoming.hunterwildcard.util.HunterWildcardText.fromSpec(payload.message()).getString(),
                    payload.success() ? Ui.LIME : Ui.MAG);
        }
    }

    public static void closeFromServer() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.screen instanceof ConsoleScreen) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void removed() {
        reopenDebug = DEBUG.id().equals(tab);
        commitFocus(false);
        super.removed();
    }
}
