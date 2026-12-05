package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.EncounterPayload;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The encounter card on the HUD of the players in the fight ({@link EncounterClient}); players outside it only get the
 * chat line.
 *
 * <ul>
 * <li>Reveal, when this player joins a fight: a paper cut line crosses the upper third for one frame, then a magenta
 * slab slides in from the left fast-then-slow with the card's icon and name, under an ink tag naming the deck. It holds
 * for a second and a half and folds in three steps. While a situation card's reveal is on screen too, the band runs
 * below that card instead; it never runs above the top of the centre column (the strip, a duel's bar, the out plate).
 * In a small window, where it would cover a panel of the left column, the slab lands just right of that panel.
 * A player waiting to respawn keeps the death band: a reveal that comes while it shows is left out, not shown late.
 * A turning point on screen gives way to the reveal ({@link MomentBanner}).</li>
 * <li>Strip, while the fight runs: centred under the compass rail and its chips, within their width, so it never runs
 * under the situation card beside them; whatever hangs below the rail (the boss bars, the countdown and reveal of a
 * situation card) moves down for it. A magenta head with the icon and the name; the fighters' faces, hunters in red
 * frames and runners in blue ones, this player's frame in paper; the time until the fight calms down. Under it the calm fuse, which shrinks while the sides neither hurt nor see each other,
 * turns magenta in its last five seconds and fills paper for one frame when a hit or a sighting refills it after it had
 * burnt down. While 「不屈」 boosts this player's side a lime line
 * says so.</li>
 * <li>End: a grey plate with the reason the fight ended stays for a moment in the strip's place, then folds.</li>
 * </ul>
 */
public final class EncounterHud {
    private static final long REVEAL_HOLD_MS = 1500L;
    /** The narrowest the reveal's slab gets beside the left column in a small window; with less room it stays centred. */
    private static final int MIN_SIDE_SLAB = 120;
    private static final long END_HOLD_MS = 1600L;
    private static final int STRIP_H = 14;
    private static final int FUSE_H = 3;
    private static final int LINE_H = 11;
    private static final int FACE_STEP = 11;
    /** The fuse turns magenta for its last stretch. */
    private static final float FUSE_WARN_TICKS = 100.0F;
    /**
     * The fuse flashes on a refill only once it had burnt down this far: while the sides see each other the server
     * tops it up every second, which would otherwise flash it every second.
     */
    private static final float REFILL_SHOWN_TICKS = 30.0F;

    private static long revealFor = -100_000L;
    /** The reveal left out because the death band held the screen when it came. */
    private static long skippedFor = -100_000L;
    /**
     * Centre of the reveal's band once a situation card's reveal has shared the screen with it (0 until then): the band
     * moves below that card and stays there for the rest of the reveal, so it moves at most once.
     */
    private static int revealLowY;
    private static long endedFor = -100_000L;
    private static float lastCalm;
    private static long refillAt = -100_000L;
    private static boolean underdog;

    private EncounterHud() {
    }

    public static void reset() {
        revealFor = -100_000L;
        skippedFor = -100_000L;
        revealLowY = 0;
        endedFor = -100_000L;
        lastCalm = 0.0F;
        refillAt = -100_000L;
        underdog = false;
    }

    /** 「不屈」's meter packet: whether this player's side gets the underdog's bonus now. */
    public static void underdog(boolean boosted) {
        underdog = boosted;
    }

    /**
     * The strip (or the end plate) under the compass rail; moves {@link HudFrame#topBottom} (the vanilla boss bars) and
     * {@link HudFrame#slotY} (a situation card's countdown and reveal, the drop alert) below it.
     */
    static void renderStrip(HudFrame f) {
        String card = EncounterClient.memberCard();
        long sinceEnd = f.now - EncounterClient.endedAt();
        boolean ending = card.isEmpty() && !EncounterClient.endedCard().isEmpty() && sinceEnd >= 0 && sinceEnd < END_HOLD_MS + 100;
        if (card.isEmpty() && !ending) {
            lastCalm = 0.0F;
            return;
        }
        int inset = HudLayout.inset();
        boolean rail = f.topBottom > 0 && f.topRight > f.topLeft;
        int left = rail ? f.topLeft : inset;
        int right = rail ? f.topRight : f.gw - inset;
        int top = rail ? f.topBottom + 2 : inset;
        int bottom = ending ? endPlate(f, left, right, top, sinceEnd) : strip(f, card, left, right, top);
        if (bottom > top) {
            f.topBottom = bottom;
            f.slotY = Math.max(f.slotY, bottom + 6);
        }
        if (ending && endedFor != EncounterClient.endedAt()) {
            endedFor = EncounterClient.endedAt();
            Sfx.play(Sfx.END, 0.5F);
        }
    }

    /** True while the reveal holds the upper third of the screen, where the round's turning points would run. */
    static boolean revealing(long now) {
        long dt = now - EncounterClient.joinedAt();
        return !EncounterClient.memberCard().isEmpty() && skippedFor != EncounterClient.joinedAt() && dt >= 0
                && dt <= REVEAL_HOLD_MS + 200;
    }

    /**
     * The reveal, over the play area; drawn after the round's own bands and after a situation card's countdown and
     * reveal and a drop alert, whose bottom {@link HudFrame#revealBottom} then holds: while one of them is on screen the
     * band runs below it.
     */
    static void renderReveal(HudFrame f) {
        if (!revealing(f.now)) {
            return;
        }
        if (DeathWaitOverlay.bandShown(f)) {
            skippedFor = EncounterClient.joinedAt();
            return;
        }
        String card = EncounterClient.memberCard();
        long dt = f.now - EncounterClient.joinedAt();
        if (revealFor != EncounterClient.joinedAt()) {
            revealFor = EncounterClient.joinedAt();
            revealLowY = 0;
            Sfx.play(Sfx.FIGHT, 0.6F);
        }
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int sw = Math.round(Math.min(f.gw * 0.5F, 190.0F));
        int sh = 22;
        if (f.revealBottom > 0) {
            // Clear of the card's description: the deck tag above the slab, then the slab's upper half.
            revealLowY = Math.max(revealLowY, f.revealBottom + 16 + sh / 2);
        }
        // The deck tag above the slab stays clear of the top of the centre column.
        int bandY = Math.max(Math.round(f.gh * 0.3F), f.slotY + 12 + sh / 2);
        if (revealLowY > 0) {
            // Above the hotbar and the status bars even on a short screen.
            bandY = Math.min(Math.max(bandY, revealLowY), f.gh - 70);
        }
        if (Ui.first(dt)) {
            Ui.fill(g, 0, bandY - 1, f.gw, bandY + 1, Ui.PAPER);
        }
        float open = dt < REVEAL_HOLD_MS ? 1.0F : Ui.steps(dt - REVEAL_HOLD_MS, 2, 0.6F, 0.25F, 0.0F);
        int h = Math.round(sh * open);
        if (h <= 0) {
            return;
        }
        // In a small window, where the slab and its tag would cover a panel of the left column, they land just right
        // of it, narrower when the room asks for it.
        int left = f.leftColumnRight(bandY - sh / 2 - 12, bandY + sh / 2);
        int target = Math.round(f.gw / 2.0F - sw / 2.0F);
        if (target < left && f.gw - left - 4 >= MIN_SIDE_SLAB) {
            sw = Math.min(sw, f.gw - left - 4);
            target = left;
        }
        int sx = Math.round(-sw - 12 + (target + sw + 12) * Ui.remain(dt, 0.7));
        int sy = bandY - h / 2;
        Ui.slab(g, sx, sy, sw, h, Ui.MAG);
        // With the deck tag above the slab, where it lands.
        f.box("encounter_reveal", target, bandY - sh / 2 - 12, sw, sh + 12);
        if (open < 1.0F) {
            return;
        }
        String tag = HudLayout.tr("console.wild.encounter");
        int tw = font.width(tag) + 8;
        Ui.plate(g, sx + 10, sy - 12, tw, 11, Ui.alpha(Ui.INK, 0.85F), 2);
        Ui.text(g, font, tag, sx + 14, sy - 10, Ui.PAPER, false);
        Ui.fill(g, sx + 12, sy + 3, sx + 30, sy + sh - 3, Ui.INK);
        Icons.draw(g, Icons.forWildcard(card), sx + 13, sy + 3, 1);
        String name = Ui.fit(font, name(card), sw - 52);
        int k = Ui.scaleToFit(font, name, 2, sw - 52);
        int ty = sy + sh / 2 - 4 * k + 1;
        Ui.big(g, font, name, Ui.slabLeftX(sx + 24, sy, sh, ty, k, 10), ty, k, Ui.INK, false);
    }

    private static int strip(HudFrame f, String card, int left, int right, int top) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        EncounterPayload state = EncounterClient.state();
        float calm = EncounterClient.calmTicks();
        if (calm > lastCalm + 10.0F && lastCalm < state.calmMax() - REFILL_SHOWN_TICKS) {
            refillAt = f.now;
        }
        lastCalm = calm;
        String clock = HudLayout.clock(Math.round(calm * 50.0F));
        String vs = "VS";
        int room = right - left;
        int facesW = (state.hunters().size() + state.runners().size()) * FACE_STEP + font.width(vs) + 12;
        int clockW = font.width(clock) + 10;
        String name = Ui.fit(font, name(card), Math.max(0, room - facesW - clockW - 22));
        int headW = 22 + font.width(name);
        int w = Math.min(room, headW + facesW + clockW);
        int x = left + (room - w) / 2;
        int y = top;
        f.box("encounter", x, y, w, STRIP_H + FUSE_H + (underdog ? LINE_H : 0));
        // The panel behind the faces and the clock, then the head over its left end.
        Ui.fill(g, x + headW - 3, y, x + w, y + STRIP_H, HudLayout.panel(0.1F));
        Ui.plate(g, x, y, headW, STRIP_H, Ui.first(f.now - EncounterClient.joinedAt()) ? Ui.PAPER : Ui.MAG, 3);
        Ui.fill(g, x + 2, y + 1, x + 14, y + STRIP_H - 1, Ui.INK);
        Icons.draw(g, Icons.forWildcard(card), x + 4, y + 3, 1);
        Ui.text(g, font, name, x + 18, y + 3, Ui.INK, false);
        int fx = x + headW + 4;
        fx = faces(g, state.hunters(), fx, y + 3, Ui.HUNT);
        Ui.text(g, font, vs, fx + 2, y + 3, Ui.MUTED, false);
        faces(g, state.runners(), fx + font.width(vs) + 6, y + 3, Ui.RUN);
        boolean warn = calm <= FUSE_WARN_TICKS;
        Ui.text(g, font, clock, x + w - 5 - font.width(clock), y + 3, warn ? Ui.MAG : Ui.PAPER, false);
        y += STRIP_H;
        // Calm fuse.
        Ui.fill(g, x, y, x + w, y + FUSE_H, HudLayout.panel(0.1F));
        if (Ui.first(f.now - refillAt)) {
            Ui.fill(g, x, y, x + w, y + FUSE_H, Ui.PAPER);
        } else {
            float fraction = state.calmMax() > 0 ? Math.min(1.0F, calm / state.calmMax()) : 0.0F;
            Ui.fill(g, x, y + 1, x + Math.round(w * fraction), y + FUSE_H - 1, warn ? Ui.MAG : Ui.PAPER);
        }
        y += FUSE_H;
        if (underdog) {
            String line = Ui.fit(font, HudLayout.tr("hud2.encounter.underdog"), w - 8);
            int lw = font.width(line) + 8;
            int lx = x + (w - lw) / 2;
            Ui.fill(g, lx, y, lx + lw, y + LINE_H, HudLayout.panel(0.1F));
            Ui.text(g, font, line, lx + 4, y + 2, Ui.LIME, false);
            y += LINE_H;
        }
        return y;
    }

    /**
     * One side's faces in a row from {@code x}, each in a one-pixel frame of the side's colour (paper for this player);
     * returns where the row ends.
     */
    private static int faces(GuiGraphicsExtractor g, List<String> names, int x, int y, int color) {
        String self = selfName();
        for (String name : names) {
            Ui.frame(g, x - 1, y - 1, 10, 10, name.equals(self) ? Ui.PAPER : color);
            Ui.face(g, name, x, y, 1);
            x += FACE_STEP;
        }
        return x;
    }

    /** A grey plate with the reason, for a moment after the fight ended; folds in two steps. */
    private static int endPlate(HudFrame f, int left, int right, int top, long sinceEnd) {
        float open = sinceEnd < END_HOLD_MS ? 1.0F : Ui.steps(sinceEnd - END_HOLD_MS, 2, 0.5F, 0.0F);
        int h = Math.round(STRIP_H * open);
        if (h <= 0) {
            return top;
        }
        String reason = Ui.fit(f.font, HudLayout.tr("hud2.encounter.ended." + endKey(EncounterClient.endedWhy())), right - left - 8);
        int w = f.font.width(reason) + 10;
        int x = left + (right - left - w) / 2;
        Ui.plate(f.g, x, top, w, h, Ui.first(sinceEnd) ? Ui.PAPER : Ui.MUTED, Math.min(3, h / 2));
        if (open >= 1.0F) {
            Ui.text(f.g, f.font, reason, x + 5, top + 3, Ui.INK, false);
        }
        f.box("encounter", x, top, w, h);
        return top + h;
    }

    private static String endKey(int why) {
        return switch (why) {
            case EncounterPayload.CALM -> "calm";
            case EncounterPayload.APART -> "apart";
            case EncounterPayload.DOWN -> "down";
            case EncounterPayload.TIME -> "time";
            default -> "stopped";
        };
    }

    private static String name(String card) {
        return HudLayout.tr("wildcard." + card + ".name");
    }

    private static String selfName() {
        var player = Minecraft.getInstance().player;
        return player == null ? "" : player.getGameProfile().name();
    }
}
