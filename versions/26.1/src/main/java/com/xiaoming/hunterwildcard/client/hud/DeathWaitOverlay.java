package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Death and elimination, on a dark band across the upper third of the screen.
 *
 * <ul>
 * <li>Waiting to respawn: how the player died (or "复活倒计时"), a large respawn digit with a lime offset shadow
 * that lands at its largest and drops back in two-frame steps, ticking once per second, then the teammate being
 * watched and the keys to switch teammates with the lives left. When the server clears the wait, "已复活" shows
 * for 0.6 s, its first two frames in paper.</li>
 * <li>Out of lives: a large magenta "已出局" with a paper ghost offset for its first three frames, a note that the
 * whole map may be observed and the keys to switch players. It stays while the round runs.</li>
 * </ul>
 */
public final class DeathWaitOverlay {
    private static final long REVIVED_MS = 600L;
    private static final Deadline RESPAWN = new Deadline();
    private static boolean visible;
    private static boolean spectating;
    private static boolean out;
    private static String targetName = "";
    private static int targetCount;
    private static String line1 = "";
    private static String line2 = "";
    private static long deathAt = -100_000L;
    private static long revivedAt = -100_000L;
    private static long outAt = -100_000L;
    private static int lastDigit = -1;

    private DeathWaitOverlay() {
    }

    /** Death-wait packet: remaining seconds and two info lines (how the player died, lives left); hidden when false. */
    public static void update(boolean show, int seconds, String first, String second) {
        long now = Ui.now();
        if (show && !visible) {
            RESPAWN.clear();
            deathAt = now;
            lastDigit = -1;
            Sfx.play(Sfx.DENY, 0.6F);
        }
        if (!show && visible && roundRunning() && !out) {
            revivedAt = now;
            Sfx.play(Sfx.UNLOCK, 0.7F);
        }
        visible = show;
        if (show) {
            RESPAWN.report(Math.max(0, seconds), now);
        } else {
            RESPAWN.clear();
        }
        line1 = first == null ? "" : first;
        line2 = second == null ? "" : second;
    }

    public static void reset() {
        visible = false;
        out = false;
        RESPAWN.clear();
        revivedAt = -100_000L;
        line1 = "";
        line2 = "";
        updateSpectating(false, "", 0);
    }

    public static boolean isVisible() {
        return visible;
    }

    public static void updateSpectating(boolean active, String name, int count) {
        spectating = active;
        targetName = name == null ? "" : name;
        targetCount = Math.max(0, count);
    }

    public static boolean isSpectating() {
        return spectating;
    }

    private static boolean roundRunning() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        return sync != null && sync.gameState() == GameState.RUNNING;
    }

    /** Out of lives in the running round, from the round details. */
    static void tick(HudFrame f) {
        RoundDetailsPayload details = ClientGameStatus.details;
        boolean nowOut = f.running() && details != null && details.ownState().endsWith("ui.member.out");
        if (nowOut && !out) {
            outAt = f.now;
            Sfx.play(Sfx.END, 0.5F);
        }
        out = nowOut;
    }

    static void render(HudFrame f) {
        if (Minecraft.getInstance().player.isDeadOrDying()) {
            return;
        }
        int y = Math.round(f.gh * 0.3F);
        if (out) {
            band(f, y);
            drawOut(f, y);
        } else if (visible) {
            band(f, y);
            drawCountdown(f, y);
        } else if (f.now - revivedAt >= 0 && f.now - revivedAt <= REVIVED_MS) {
            band(f, y);
            Ui.textCentered(f.g, f.font, HudLayout.tr("hud2.death.revived"), f.gw / 2, y + 4,
                    Ui.first(f.now - revivedAt, 2) ? Ui.PAPER : Ui.LIME, true);
        }
    }

    private static void band(HudFrame f, int y) {
        Ui.fill(f.g, 0, y - 20, f.gw, y + 52, Ui.alpha(Ui.INK, 0.62F));
    }

    private static void drawCountdown(HudFrame f, int y) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int cx = f.gw / 2;
        String header = line1.isBlank() ? HudLayout.tr("hud2.death.header") : HudLayout.spec(line1);
        Ui.textCentered(g, font, Ui.fit(font, header, f.gw - 20), cx, y - 15, Ui.MUTED, false);
        long left = RESPAWN.left(f.now);
        int n = Math.max(1, (int) Math.ceil(Math.max(0L, left) / 1000.0));
        if (n != lastDigit) {
            lastDigit = n;
            if (f.now - deathAt > 50) {
                Sfx.play(n == 1 ? Sfx.TICK_LAST : Sfx.TICK, 0.5F);
            }
        }
        long ndt = RESPAWN.known() ? f.now - (RESPAWN.at() - n * 1000L) : f.now - deathAt;
        float k = Ui.steps(ndt, 2, 4.6F, 4.2F, 4.0F);
        String s = Integer.toString(n);
        WildcardDrawOverlay.shadowedDigit(g, font, s, cx - font.width(s) * k / 2, y - 4, k);
        String watch = spectating && !targetName.isBlank()
                ? HudLayout.tr("hud2.death.watch", HudLayout.spec(targetName))
                : HudLayout.tr("hud2.death.free");
        Ui.textCentered(g, font, Ui.fit(font, watch, f.gw - 20), cx, y + 30, Ui.PAPER, true);
        String keys = spectating && targetCount > 1
                ? HudLayout.tr("hud2.death.switch", HunterWildcardKeyBindings.previousTeammateKeyName(), HunterWildcardKeyBindings.nextTeammateKeyName())
                : "";
        Ui.textCentered(g, font, Ui.fit(font, HudLayout.join(keys, HudLayout.spec(line2)), f.gw - 20), cx, y + 42, Ui.MUTED, true);
    }

    private static void drawOut(HudFrame f, int y) {
        GuiGraphicsExtractor g = f.g;
        Font font = f.font;
        int cx = f.gw / 2;
        String title = HudLayout.tr("ui.death.out");
        int k = 3;
        float tx = f.gw / 2.0F - font.width(title) * k / 2.0F;
        if (Ui.first(f.now - outAt, 3)) {
            Ui.big(g, font, title, tx - 3, y - 12, k, Ui.alpha(Ui.PAPER, 0.8F), false);
        }
        Ui.big(g, font, title, tx, y - 12, k, Ui.MAG, true);
        Ui.textCentered(g, font, Ui.fit(font, HudLayout.tr("hud2.out.line"), f.gw - 20), cx, y + 18, Ui.PAPER, true);
        if (spectating && targetCount > 0) {
            String keys = HudLayout.tr("hud2.out.switch", HunterWildcardKeyBindings.previousTeammateKeyName(), HunterWildcardKeyBindings.nextTeammateKeyName());
            Ui.textCentered(g, font, keys, cx, y + 31, Ui.MUTED, true);
        }
    }
}
