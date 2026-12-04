package com.xiaoming.hunterwildcard.client.lobby;

import com.xiaoming.hunterwildcard.client.console.Backdrop;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.music.Rhythm;
import com.xiaoming.hunterwildcard.lobby.LobbyStep;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload.Kind;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload.Member;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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
 * The lobby every player sees between the host opening it and the round starting: the step rail, the members, the
 * step's choices in the middle and the actions at the bottom, over a backdrop that moves with the music
 * ({@link Backdrop}). Everyone sees the same state; members vote, the host decides and moves the steps.
 *
 * <p>The first screen after the lobby opened starts with the entrance ({@link LobbyEntrance}); input waits for it to
 * end, and a click skips to its parting, behind which the frame is built.</p>
 *
 * <p>Motion, following the design notes in findings.md: the frame is built in batches when the screen opens (rules,
 * members, stage, then the accent colour). The header, the members and the bottom bar never move when the step
 * changes; only the stage does: a slanted wipe covers it, the new step is uncovered on the next beat line of the music
 * (at once without music), its title is inverted for one frame and the big step number behind it lands in steps.
 * When the countdown starts, a wipe covers everything between the marquee and the bottom bar and uncovers the round
 * about to start as a screen of its own ({@link LobbyLaunch}); stopping the countdown brings the lobby back. When the
 * round starts, the start word holds, then the screen folds shut onto its centre line and closes. One-frame flashes
 * are local and follow the flash preference; with reduced motion everything shows its end state.</p>
 */
public final class LobbyScreen extends Screen {
    private static final long ARM_MS = 3_000L;
    private static final long STATUS_MS = 3_200L;
    private static final long WIPE_IN_MS = 100L;
    private static final long WIPE_OUT_MS = 117L;
    private static final long MAX_HOLD_MS = 800L;
    private static final int STEPS = LobbyStep.values().length;
    /** The bottom bar's height: the bar with the step's hint and buttons starts this far above the screen's bottom. */
    public static final int BAR_H = 22;

    record Hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
    }

    final List<Hit> hits = new ArrayList<>();
    private final Backdrop backdrop = new Backdrop();
    private final LobbyStage stage = new LobbyStage(this);
    private final LobbyLaunch launch = new LobbyLaunch(this);
    private final LobbyEntrance entrance = new LobbyEntrance(this);
    private final Map<String, Long> marks = new HashMap<>();
    /** When the frame starts building: with the entrance, when the entrance parts. */
    long openedAt;
    /** When the entrance began, or -1 when this screen has none. */
    private long introAt = -1L;
    int mouseX;
    int mouseY;
    Rhythm.Beat beat = Rhythm.now();
    /** Host: the member picked to be moved to a side. */
    UUID selected;

    private int stageStep;
    private int pendingStep = -1;
    private long wipeAt = -100_000L;
    private long revealAt = -100_000L;
    private long revealedAt = -100_000L;
    private float railFrom;
    private long railAt = -100_000L;
    private int countdownShown = -1;
    private long countdownAt = -100_000L;
    /** When the countdown began on this screen, or -1 while none runs: the takeover covers the lobby from then. */
    private long launchAt = -1L;
    /** When the round started, or -1: the start word, then the fold. */
    private long goAt = -1L;
    /** The state last drawn: the lobby is closed once the round starts, and the screen still shows it as it folds. */
    private LobbyStatePayload last;
    private String armed;
    private long armedAt;
    /** The hit box under the mouse in the last frame: moving onto another one plays the hover sound. */
    private String hoveredId;
    private String status;
    private int statusColor;
    private long statusAt = -100_000L;

    public LobbyScreen() {
        super(Component.translatable("hunterwildcard.lobby.title"));
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = Ui.now();
            LobbyStatePayload s = LobbyClient.state();
            stageStep = s == null ? 0 : s.step();
            railFrom = stageStep;
            countdownShown = s == null ? -1 : s.countdown();
            boolean intro = LobbyClient.takeEntrance();
            if (countdownShown >= 0) {
                // Popped up during the countdown: the takeover is uncovered at once, without the wipe coming in.
                launchAt = openedAt - LobbyLaunch.WIPE_IN_MS;
            } else if (intro && !Ui.reduce()) {
                introAt = openedAt;
                openedAt += LobbyEntrance.PART_AT;
            }
            Sfx.open();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- state changes

    /** A new state from the server while this screen is open. */
    void update(LobbyStatePayload prev, LobbyStatePayload next) {
        long now = Ui.now();
        int target = pendingStep >= 0 ? pendingStep : stageStep;
        if (next.step() != target) {
            startWipe(next.step(), now);
        }
        if (next.countdown() != countdownShown) {
            if (next.countdown() >= 0) {
                Sfx.play(countdownShown < 0 ? Sfx.ALERT : next.countdown() <= 1 ? Sfx.TICK_LAST : Sfx.TICK, 0.6F);
                if (countdownShown < 0) {
                    endEntrance(now);
                    launchAt = now;
                }
            } else {
                // Stopped: the lobby is back, its stage uncovered as after a step change.
                launchAt = -1L;
                revealedAt = now;
            }
            countdownShown = next.countdown();
            countdownAt = now;
        }
        for (Member m : next.members()) {
            Member before = prev == null ? null : find(prev, m.id());
            // Any change of a member's side, votes or readiness: their roster tag flips for one frame and their face
            // drops into the option they picked.
            if (before == null || !before.equals(m)) {
                mark("member:" + m.id());
            }
        }
        if (!next.notice().isEmpty() && (prev == null || !next.notice().equals(prev.notice()))) {
            say(HunterWildcardText.fromSpec(next.notice()).getString(), Ui.MAG);
        }
        if (selected != null && find(next, selected) == null) {
            selected = null;
        }
    }

    private void startWipe(int step, long now) {
        railFrom = railPos(now);
        railAt = now;
        selected = null;
        stage.resetScroll();
        if (Ui.reduce()) {
            stageStep = step;
            pendingStep = -1;
            revealedAt = now;
            return;
        }
        if (pendingStep < 0) {
            wipeAt = now;
            long hold = WIPE_IN_MS;
            Rhythm.Beat b = Rhythm.now();
            if (b.live()) {
                double to = b.toNextBeat() * 1000.0;
                if (to < WIPE_IN_MS) {
                    to += b.seconds() * 1000.0;
                }
                hold = Math.min(MAX_HOLD_MS, Math.round(to));
            }
            revealAt = now + hold;
        }
        pendingStep = step;
        Sfx.play(Sfx.SWAP, 0.35F);
    }

    /** Server answers to lobby actions (refusals, mostly). */
    public static void receiveOperationResult(HunterWildcardPackets.OperationResultPayload payload) {
        if (Minecraft.getInstance().screen instanceof LobbyScreen lobby && !payload.message().isEmpty()) {
            lobby.say(HunterWildcardText.fromSpec(payload.message()).getString(), payload.success() ? Ui.LIME : Ui.MAG);
        }
    }

    void say(String message, int color) {
        status = message;
        statusColor = color;
        statusAt = Ui.now();
        if (color == Ui.MAG) {
            Sfx.play(Sfx.DENY, 0.5F);
        }
    }

    // ---------------------------------------------------------------- shared with the stage

    static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }

    static void send(LobbyActionPayload action) {
        if (ClientPlayNetworking.canSend(LobbyActionPayload.TYPE)) {
            ClientPlayNetworking.send(action);
        }
    }

    UUID self() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? LobbyStatePayload.NOBODY : mc.player.getUUID();
    }

    boolean host(LobbyStatePayload s) {
        return s.host().equals(self());
    }

    static Member find(LobbyStatePayload s, UUID id) {
        for (Member m : s.members()) {
            if (m.id().equals(id)) {
                return m;
            }
        }
        return null;
    }

    void hit(String id, int x1, int y1, int x2, int y2, Runnable click) {
        hits.add(new Hit(id, x1, y1, x2, y2, click));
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

    /** The member the host picked to move to a side, for the tests; or null. */
    public UUID selectedMember() {
        return selected;
    }

    /** The card whose enlarged description was drawn in the last frame, for the tests; or null. */
    public String previewCard() {
        return stage.previewShown();
    }

    /** Whether the countdown's own screen covers the lobby, for the tests. */
    public boolean launching() {
        return launchAt >= 0;
    }

    /** Whether the round started and the screen is on its way out, for the tests. */
    public boolean going() {
        return goAt >= 0;
    }

    /** Whether the entrance still plays, for the tests: until its parting has finished. */
    public boolean entering() {
        long t = entranceMs();
        return t >= 0 && t < LobbyEntrance.TOTAL_MS;
    }

    /** Milliseconds since the entrance began, for the tests; -1 when this screen has none. */
    public long entranceMs() {
        return introAt < 0 ? -1L : Ui.now() - introAt;
    }

    /** The countdown or the round took over during the entrance: it stops, the frame builds from now at the latest. */
    private void endEntrance(long now) {
        if (introAt >= 0) {
            introAt = -1L;
            openedAt = Math.min(openedAt, now);
        }
    }

    /** A click during the entrance: it goes straight to the parting, and the frame starts building now. */
    private void skipEntrance(long now) {
        introAt = now - LobbyEntrance.PART_AT;
        openedAt = now;
        entrance.skip();
    }

    /** The round started: the start word holds, then the screen folds shut and closes ({@link #tick}). */
    void go() {
        if (goAt >= 0) {
            return;
        }
        endEntrance(Ui.now());
        goAt = Ui.now();
        if (launchAt < 0) {
            launchAt = goAt - LobbyLaunch.WIPE_IN_MS;
        }
        Sfx.play(Sfx.FIGHT, 0.7F);
    }

    @Override
    public void tick() {
        if (goAt >= 0 && Ui.now() - goAt >= LobbyLaunch.GO_MS) {
            onClose();
        }
    }

    boolean hover(int x, int y, int w, int h) {
        return Ui.inside(mouseX, mouseY, x, y, w, h);
    }

    void mark(String key) {
        marks.put(key, Ui.now());
    }

    /** Milliseconds since {@link #mark}, a large number when never marked. */
    long since(String key) {
        Long at = marks.get(key);
        return at == null ? 100_000L : Ui.now() - at;
    }

    /** The accent colour, paper for the first frames after opening (colour arrives last). */
    int acc(int color) {
        return Ui.now() - openedAt < 12 * Ui.FRAME_MS && !Ui.reduce() ? Ui.PAPER : color;
    }

    /** Frames-since-open entrance offset: MIN_VALUE until it is due, then 22 pixels sliding to 0, fast then slow. */
    int enter(int delayFrames) {
        long d = Ui.now() - openedAt - (long) (delayFrames * Ui.FRAME_MS);
        if (d < 0 && !Ui.reduce()) {
            return Integer.MIN_VALUE;
        }
        return Math.round(22 * (1 - Ui.remain(d)));
    }

    Font font() {
        return font;
    }

    /** Milliseconds since the stage's current step was uncovered. */
    long sinceReveal() {
        return Ui.now() - revealedAt;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int[] open = openRows();
        g.fill(0, open[0], width, open[1], Ui.alpha(Ui.INK, 0.97F));
        Ui.scanlines(g, 0, open[0], width, open[1] - open[0], 0x07FFFFFF);
    }

    /** The rows still open while the screen folds shut onto its centre line after the start: all of them before. */
    private int[] openRows() {
        if (goAt < 0) {
            return new int[]{0, height};
        }
        int half = Math.round(height * LobbyLaunch.fold(Ui.now() - goAt) / 2.0F);
        return new int[]{height / 2 - half, height / 2 + half};
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        Ui.fade = 1.0F;
        LobbyStatePayload s = goAt >= 0 ? last : LobbyClient.state();
        if (s == null) {
            super.extractRenderState(g, mouseX, mouseY, partialTick);
            return;
        }
        last = s;
        long now = Ui.now();
        beat = Rhythm.now();
        backdrop.advance(beat);
        if (pendingStep >= 0 && now >= revealAt) {
            stageStep = pendingStep;
            pendingStep = -1;
            revealedAt = now;
            Sfx.play(Sfx.TAB, 0.5F);
        }
        int[] open = openRows();
        boolean folding = open[1] - open[0] < height;
        if (folding) {
            g.enableScissor(0, open[0], width, open[1]);
        }
        int x0 = 14;
        int x1 = width - 14;
        int barY = height - BAR_H;
        backdrop.marquee(g, font, 0, 0, width, marqueeTokens(s), beat);
        long t = launchAt < 0 ? -1L : now - launchAt;
        if (t >= LobbyLaunch.WIPE_IN_MS || t >= 0 && Ui.reduce()) {
            // The round about to start, between the marquee and the bottom bar; the stop button stays below it.
            launch.draw(g, s, width, 16, barY - 5, t, now - countdownAt, goAt < 0 ? -1L : now - goAt);
            stage.dropHover();
            if (goAt < 0) {
                bottomBar(g, s, x0, x1, barY);
            }
        } else if (entering()) {
            // The frame is built behind the entrance once it parts; nothing under it answers the mouse until it ends.
            long e = entranceMs();
            if (e >= LobbyEntrance.PART_AT) {
                lobby(g, s, x0, x1, barY, now);
            }
            entrance.draw(g, s, width, height, e);
            hits.clear();
            stage.dropHover();
        } else {
            lobby(g, s, x0, x1, barY, now);
            if (t >= 0) {
                launch.cover(g, width, 16, barY - 5, t);
            }
        }
        // Above everything and outside the stage's clip: it may reach over the roster, but not over the bottom bar's
        // buttons.
        stage.preview(g, width, barY, now);
        if (folding) {
            g.disableScissor();
            Ui.fill(g, 0, open[0], width, open[0] + 1, Ui.LIME);
            Ui.fill(g, 0, open[1] - 1, width, open[1], Ui.LIME);
        }
        hoverSound();
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    /** The lobby itself: the side spectrums, the header, the step rail, the members, the stage and the bottom bar. */
    private void lobby(GuiGraphicsExtractor g, LobbyStatePayload s, int x0, int x1, int barY, long now) {
        int spectrumTop = 16;
        int spectrumH = height - 28 - spectrumTop;
        backdrop.spectrum(g, 0, spectrumTop, spectrumH, true, Ui.HUNT, beat);
        backdrop.spectrum(g, width, spectrumTop, spectrumH, false, Ui.RUN, beat);
        header(g, s, x0, x1, 15);
        rail(g, s, x0, x1, 45, now);
        int rule = enter(2);
        if (rule != Integer.MIN_VALUE) {
            backdrop.belt(g, x0, 63, x1 - x0, beat);
        }
        int bodyY = 70;
        int bodyH = barY - 6 - bodyY;
        int rw = Math.clamp(width / 4, 96, 132);
        roster(g, s, x0, bodyY, rw, bodyH);
        int sx = x0 + rw + 8;
        stageArea(g, s, sx, bodyY, x1 - sx, bodyH, now);
        bottomBar(g, s, x0, x1, barY);
    }

    private void hoverSound() {
        String now = null;
        for (Hit h : hits) {
            if (mouseX >= h.x1() && mouseX < h.x2() && mouseY >= h.y1() && mouseY < h.y2()) {
                now = h.id();
            }
        }
        if (now != null && !now.equals(hoveredId)) {
            Sfx.hover();
        }
        hoveredId = now;
    }

    private List<String> marqueeTokens(LobbyStatePayload s) {
        Member host = find(s, s.host());
        LobbyStep step = LobbyStep.of(s.step());
        String bpm = beat.live() ? String.valueOf(Math.round(60.0 / beat.seconds())) : "--";
        return List.of("HUNTER WILDCARD", "LOBBY", "STEP 0" + (step.ordinal() + 1) + " / 0" + STEPS,
                step.name(), "MEMBERS " + s.members().size(), "HOST " + (host == null ? "-" : host.name().toUpperCase(Locale.ROOT)),
                "BPM " + bpm);
    }

    private void header(GuiGraphicsExtractor g, LobbyStatePayload s, int x0, int x1, int y) {
        Font font = this.font;
        long t = Ui.now() - openedAt;
        Ui.spaced(g, font, "LOBBY", x0, y, Ui.DIM, 1);
        String title = tr("lobby.title");
        if (Ui.first(t, 3)) {
            Ui.big(g, font, title, x0 - 3, y + 10, 2, Ui.LIME, false);
        }
        Ui.big(g, font, title, x0, y + 10, 2, Ui.PAPER, true);
        int tx = x0 + font.width(title) * 2 + 12;
        Backdrop.ticker(g, font, tx, y + 16, beat);
        // Host plate: who decides, at the right end of the header.
        Member host = find(s, s.host());
        String name = host == null ? "-" : host.name();
        String label = host(s) ? tr("lobby.host.you") : tr("lobby.host");
        int hw = Math.max(font.width(name), font.width(label)) + 34;
        int hx = x1 - hw;
        int e = enter(1);
        if (e != Integer.MIN_VALUE) {
            hx += e;
            Ui.plate(g, hx, y + 1, hw, 26, Ui.PANEL, 4);
            Ui.fill(g, hx, y + 1, hx + 2, y + 27, acc(Ui.LIME));
            Ui.face(g, name, hx + 7, y + 6, 2);
            Ui.text(g, font, label, hx + 28, y + 5, host(s) ? acc(Ui.LIME) : Ui.MUTED, false);
            Ui.text(g, font, name, hx + 28, y + 15, Ui.PAPER, false);
        }
    }

    /** Where the rail's marker is now, as a step index that slides fast then slow to the shown step. */
    private float railPos(long now) {
        LobbyStatePayload s = LobbyClient.state();
        int target = s == null ? 0 : s.step();
        return railFrom + (target - railFrom) * Ui.remain(now - railAt);
    }

    private void rail(GuiGraphicsExtractor g, LobbyStatePayload s, int x0, int x1, int y, long now) {
        Font font = this.font;
        int gap = 4;
        int w = (x1 - x0 - gap * (STEPS - 1)) / STEPS;
        float grow = Ui.steps(now - openedAt, 1, 0.3F, 0.7F, 1.0F);
        Ui.fill(g, x0, y + 15, x0 + Math.round((x1 - x0) * grow), y + 16, Ui.alpha(Ui.PAPER, 0.1F));
        for (int i = 0; i < STEPS; i++) {
            int e = enter(2 + i);
            if (e == Integer.MIN_VALUE) {
                continue;
            }
            int x = x0 + i * (w + gap);
            boolean active = i == s.step();
            boolean done = i < s.step();
            Ui.slab(g, x, y, w, 13, active ? acc(Ui.LIME) : done ? Ui.PANEL2 : Ui.PANEL);
            String num = "0" + (i + 1);
            String name = tr("lobby.step." + LobbyStep.of(i).name().toLowerCase(Locale.ROOT));
            int ink = active ? Ui.INK : done ? Ui.PAPER : Ui.DIM;
            int lx = Ui.slabLeftX(x, y, 13, y + 3, 1, 6);
            Ui.text(g, font, num, lx, y + 3, active ? Ui.INK : Ui.DIM, false);
            Ui.textFit(g, font, name, lx + font.width(num) + 5, y + 3, w - font.width(num) - 16, ink, false);
        }
        float pos = railPos(now);
        int mx = x0 + Math.round(pos * (w + gap));
        Ui.fill(g, mx, y + 15, mx + w, y + 17, acc(Ui.LIME));
    }

    private void roster(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h) {
        Font font = this.font;
        int e = enter(3);
        if (e == Integer.MIN_VALUE) {
            return;
        }
        x -= e;
        Ui.plate(g, x, y, w, h, Ui.PANEL, 4);
        Ui.fill(g, x + 8, y + 1, x + 16, y + 3, acc(Ui.LIME));
        Ui.text(g, font, tr("lobby.members"), x + 8, y + 5, Ui.PAPER, false);
        Ui.textRight(g, font, String.valueOf(s.members().size()), x + w - 7, y + 5, Ui.DIM, false);
        List<Member> list = new ArrayList<>(s.members());
        list.sort((a, b) -> Boolean.compare(b.id().equals(s.host()), a.id().equals(s.host())));
        int rowH = 12;
        int fit = Math.max(1, (h - 20) / rowH);
        boolean more = list.size() > fit;
        int shown = more ? fit - 1 : list.size();
        boolean isHost = host(s);
        UUID me = self();
        for (int i = 0; i < shown; i++) {
            Member m = list.get(i);
            long d = Ui.now() - openedAt - (long) ((5 + i) * Ui.FRAME_MS);
            if (d < 0 && !Ui.reduce()) {
                continue;
            }
            int ry = y + 17 + i * rowH - Math.round(Ui.steps(d, 1, 6.0F, 2.0F, 0.0F));
            boolean mine = m.id().equals(me);
            boolean picked = m.id().equals(selected);
            if (mine) {
                Ui.fill(g, x + 2, ry - 1, x + w - 2, ry + rowH - 1, Ui.HOVER);
            }
            Ui.fill(g, x + 3, ry, x + 5, ry + 9, "none".equals(m.role()) ? Ui.DIM : ConsoleScreen.teamColor(m.role()));
            Ui.face(g, m.name(), x + 8, ry + 1, 1);
            String tag = rosterTag(s, m);
            int tagColor = m.id().equals(s.host()) ? acc(Ui.LIME) : LobbyStage.acted(m, s.step()) ? Ui.PAPER : Ui.DIM;
            int tagW = font.width(tag);
            Ui.textFit(g, font, m.name(), x + 19, ry + 1, w - 30 - tagW, mine ? Ui.PAPER : Ui.MUTED, false);
            long md = since("member:" + m.id());
            boolean inv = Ui.first(md);
            if (inv) {
                Ui.fill(g, x + w - 8 - tagW, ry, x + w - 4, ry + 9, Ui.PAPER);
            }
            Ui.text(g, font, tag, x + w - 6 - tagW, ry + 1, inv ? Ui.INK : tagColor, false);
            if (picked) {
                Ui.frame(g, x + 1, ry - 2, w - 2, rowH + 1, Ui.LIME);
            }
            if (isHost && s.step() == LobbyStep.SIDES.ordinal() && s.countdown() < 0) {
                hit("member:" + m.id(), x, ry - 1, x + w, ry + rowH - 1, () -> pick(m.id()));
            }
        }
        if (more) {
            Ui.text(g, font, tr("lobby.members.more", list.size() - shown), x + 8, y + 17 + shown * rowH + 1, Ui.DIM, false);
        }
    }

    /** The short mark at the end of a member's row: the host, or what the member has done on this step. */
    private static String rosterTag(LobbyStatePayload s, Member m) {
        if (m.id().equals(s.host())) {
            return tr("lobby.tag.host");
        }
        LobbyStep step = LobbyStep.of(s.step());
        boolean acted = LobbyStage.acted(m, s.step());
        return switch (step) {
            case SIDES -> tr("lobby.side." + m.role());
            case READY -> tr(acted ? "lobby.tag.ready" : "lobby.tag.waiting");
            default -> tr(acted ? "lobby.tag.voted" : "lobby.tag.waiting");
        };
    }

    /** Host on the sides step: pick a member (again to drop the pick), then a side column to move them there. */
    void pick(UUID id) {
        selected = id.equals(selected) ? null : id;
        Sfx.play(Sfx.CLICK, 0.5F);
    }

    private void stageArea(GuiGraphicsExtractor g, LobbyStatePayload s, int x, int y, int w, int h, long now) {
        int e = enter(6);
        if (e == Integer.MIN_VALUE) {
            return;
        }
        boolean counting = s.countdown() >= 0;
        Backdrop.brackets(g, x, y, w, h, Ui.alpha(counting ? Ui.MAG : Ui.PAPER, 0.35F), beat);
        float pop = Ui.pop(now - revealedAt, Ui.POP_BIG);
        Backdrop.numeral(g, font, "0" + (stageStep + 1), x + w - 4, y + h - 4, Math.max(3, Math.min(8, h / 22)), pop, beat);
        int dx = e + Math.round(12 * (1 - Ui.remain(now - revealedAt)));
        boolean inv = Ui.first(now - revealedAt) && pendingStep < 0;
        g.enableScissor(x, y, x + w, y + h);
        int hitsBefore = hits.size();
        stage.draw(g, s, stageStep, x + 6 + dx, y + 4, w - 12, h - 8, inv);
        Ui.fade = 1.0F;
        if (counting || pendingStep >= 0) {
            // Nothing on a stage about to be covered takes clicks or shows a card's description.
            hits.subList(hitsBefore, hits.size()).clear();
            stage.dropHover();
        }
        wipe(g, x, y, w, h, now);
        g.disableScissor();
    }

    /** The slanted wipe: a panel slab with a lime leading edge covers the stage, then leaves it to the right. */
    private void wipe(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
        int start = x - (h - 1) / 2 - 6;
        if (pendingStep >= 0) {
            float f = Ui.remain(now - wipeAt, 0.5);
            int front = start + Math.round((x + w - start) * f);
            Ui.slab(g, start, y, front - start, h, Ui.PANEL2);
            Ui.slab(g, front, y, 5, h, Ui.LIME);
        } else if (now - revealedAt < WIPE_OUT_MS && !Ui.reduce()) {
            float f = Ui.remain(now - revealedAt, 0.5);
            int back = start + Math.round((x + w + 6 - start) * f);
            Ui.slab(g, back, y, 5, h, Ui.LIME);
            Ui.slab(g, back + 5, y, x + w + h - back, h, Ui.PANEL2);
        }
    }

    // ---------------------------------------------------------------- bottom bar

    private void bottomBar(GuiGraphicsExtractor g, LobbyStatePayload s, int x0, int x1, int y) {
        Font font = this.font;
        int e = enter(8);
        if (e == Integer.MIN_VALUE) {
            return;
        }
        Ui.fill(g, x0, y - 3, x1, y - 2, Ui.alpha(Ui.PAPER, 0.08F));
        if (armed != null && Ui.now() - armedAt > ARM_MS) {
            armed = null;
        }
        int right = x1;
        LobbyStep step = LobbyStep.of(s.step());
        boolean counting = s.countdown() >= 0;
        Member me = find(s, self());
        if (host(s)) {
            if (counting) {
                right = button(g, right, y, "stop", tr("lobby.btn.stop"), true, false, () -> send(new LobbyActionPayload(Kind.STEP, -1)));
            } else if (step == LobbyStep.READY) {
                int waiting = LobbyStage.notReady(s);
                right = button(g, right, y, "start", tr("lobby.btn.start"), true, true, () -> {
                    if (waiting > 0 && !"start".equals(armed)) {
                        arm("start", tr("lobby.confirm.start", waiting));
                    } else {
                        armed = null;
                        send(new LobbyActionPayload(Kind.START));
                    }
                });
            } else {
                right = button(g, right, y, "next", tr("lobby.btn.next"), true, true, () -> send(new LobbyActionPayload(Kind.STEP, 1)));
            }
            if (!counting && (step == LobbyStep.FORMAT || step == LobbyStep.CARDS || step == LobbyStep.PARAMS)) {
                right = button(g, right, y, "majority", tr("lobby.btn.majority"), true, false, () -> send(new LobbyActionPayload(Kind.MAJORITY)));
            }
            if (!counting && step == LobbyStep.SIDES) {
                right = button(g, right, y, "balance", tr("lobby.btn.balance"), true, false, () -> send(new LobbyActionPayload(Kind.BALANCE)));
            }
            if (!counting) {
                right = button(g, right, y, "back", tr("lobby.btn.back"), step != LobbyStep.SIDES, false,
                        () -> send(new LobbyActionPayload(Kind.STEP, -1)));
            }
        } else if (step == LobbyStep.READY && me != null && !"none".equals(me.role()) && !counting) {
            right = button(g, right, y, "ready", tr(me.ready() ? "lobby.btn.unready" : "lobby.btn.ready"), true, !me.ready(),
                    () -> send(new LobbyActionPayload(Kind.READY, me.ready() ? 0 : 1)));
        }
        if (host(s) || ConsoleScreen.op()) {
            right = button(g, right, y, "cancel", tr("lobby.btn.cancel"), true, false, () -> {
                if (!"cancel".equals(armed)) {
                    arm("cancel", tr("lobby.confirm.cancel"));
                } else {
                    armed = null;
                    send(new LobbyActionPayload(Kind.CANCEL));
                }
            });
        }
        int room = right - x0 - 10;
        String line;
        int color;
        if (status != null && Ui.now() - statusAt < STATUS_MS) {
            line = status;
            color = statusColor;
        } else {
            line = LobbyStage.hint(this, s, me);
            color = Ui.MUTED;
        }
        boolean inv = Ui.first(Ui.now() - statusAt) && line.equals(status);
        List<String> lines = Ui.wrap(font, line, room - 8, 2);
        int lineH = 10;
        int ty = lines.size() > 1 ? y + 1 : y + 3;
        int textW = 0;
        for (String l : lines) {
            textW = Math.max(textW, font.width(l));
        }
        if (inv) {
            Ui.plate(g, x0, ty - 3, textW + 12, lines.size() * lineH + 4, Ui.PAPER, 2);
        }
        Ui.fill(g, x0, ty - 1, x0 + 2, ty + lines.size() * lineH - 1, color == Ui.MUTED ? Ui.DIM : color);
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), x0 + 7, ty + i * lineH, inv ? Ui.INK : color == Ui.MUTED ? Ui.MUTED : Ui.PAPER, false);
        }
    }

    private void arm(String key, String message) {
        armed = key;
        armedAt = Ui.now();
        say(message, Ui.LIME);
        Sfx.play(Sfx.CLICK, 0.6F);
    }

    /** A slanted button ending at {@code right}; returns the x where the next button to the left ends. */
    private int button(GuiGraphicsExtractor g, int right, int y, String key, String label, boolean enabled, boolean primary, Runnable click) {
        Font font = this.font;
        boolean isArmed = key.equals(armed);
        int w = font.width(label) + 18;
        int x = right - w - 7;
        boolean hov = enabled && hover(x, y, w + 7, 14);
        boolean inv = Ui.first(since("btn:" + key));
        int fill = inv ? Ui.PAPER : isArmed ? Ui.LIME : primary ? acc(Ui.LIME) : hov ? Ui.HOVER : Ui.PANEL2;
        Ui.fade = enabled ? 1.0F : 0.4F;
        Ui.slab(g, x, y, w, 14, fill);
        if (isArmed) {
            float left = 1 - (Ui.now() - armedAt) / (float) ARM_MS;
            Ui.fill(g, x + 3, y + 12, x + 3 + Math.round((w - 3) * left), y + 14, Ui.INK);
        }
        int ink = inv || isArmed || primary ? Ui.INK : Ui.PAPER;
        Ui.text(g, font, label, Ui.slabCenterX(font, label, x, y, w, 14, y + 3, 1), y + 3, ink, false);
        if (hov && !primary && !isArmed) {
            Ui.slab(g, x, y + 13, w, 1, Ui.LIME);
        }
        Ui.fade = 1.0F;
        if (enabled) {
            hit("btn:" + key, x, y, x + w + 7, y + 14, () -> {
                mark("btn:" + key);
                Sfx.play(Sfx.CLICK, 0.55F);
                click.run();
            });
        }
        return x - 4;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (entering()) {
            if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && entranceMs() < LobbyEntrance.PART_AT) {
                skipEntrance(Ui.now());
            }
            return true;
        }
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
        if (stage.scroll(mx, my, vertical)) {
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (HunterWildcardKeyBindings.isPanelKey(input)) {
            onClose();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void onClose() {
        LobbyClient.dismiss();
        super.onClose();
    }
}
