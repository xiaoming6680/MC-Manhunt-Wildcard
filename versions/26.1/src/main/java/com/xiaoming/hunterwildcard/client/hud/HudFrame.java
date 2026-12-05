package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.render.SupplyDropsClient;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One frame of the HUD in HUD pixels (GUI pixels divided by the HUD scale): the graphics, the clock, the synced round,
 * the view, and the layout values the elements hand to each other in drawing order (centre slot under the chips, top
 * and bottom of the right-hand column, bottom of the kill feed).
 */
final class HudFrame {
    final GuiGraphicsExtractor g;
    final Font font;
    final long now;
    final int gw;
    final int gh;
    /** Latest server sync; null when the server does not run the mod. */
    final SyncConfigPayload sync;
    final GameState state;
    final String team;
    /** Position and heading of the camera entity (a spectated teammate while dead). */
    final Vec3 eye;
    final float yaw;
    final ResourceKey<Level> dimension;

    /** Top of the centre slot, set by {@link TopRail} under the rail and chips. */
    int slotY = HudLayout.SLOT_MIN;
    /** Bottom of the rail and chips (0 when nothing is drawn there); the vanilla boss bars move below it. */
    int topBottom;
    /** Top of the right-hand column: below the vanilla effect icons, then below the key panel. */
    int rightTop;
    /** Bottom limit of the right-hand column: above the supply-drop card when it is shown. */
    int rightLimit;
    /** Bottom of the kill feed, where the points toasts start. */
    int feedBottom;
    /**
     * Left and right edge of the rail and chips ({@code gw} and 0 while nothing is drawn there). The chips can be far
     * wider than the rail, so the side panels check against these, not against the rail width.
     */
    int topLeft;
    int topRight;
    /**
     * Bottom of the left column's top block: the current wildcard card, then the card meters under it (0 while
     * neither is shown). The status card goes below it.
     */
    int leftBottom;
    /** Left edge (following its slide) and width of the current wildcard card; the card meters hang under it. */
    int cardX;
    int cardW;
    /**
     * Right edge and bottom of what is shown at the top of the centre column: the wildcard reveal with its description
     * and the out plate of an eliminated player (0 while neither is shown); the kill feed and the points toasts keep
     * clear of them.
     */
    int revealRight;
    int revealBottom;
    /**
     * The main panels drawn this frame as {x, y, w, h}: for the layout checks of the client tests, and for the
     * turning-point band, which keeps clear of the left column's panels.
     */
    final Map<String, int[]> boxes = new LinkedHashMap<>();
    /** The tracking target {@link TopRail} drew this frame (null for none) and its chips' keys, for the client tests. */
    GameHud.TrackMark track;
    final Set<String> chips = new HashSet<>();
    /** The own side's marks {@link TopRail} drew this frame (teammates and portals), for the client tests. */
    final java.util.List<GameHud.TeamMark> teamMarks = new java.util.ArrayList<>();

    private HudFrame(GuiGraphicsExtractor g, Minecraft mc, float scale) {
        this.g = g;
        this.font = mc.font;
        this.now = Ui.now();
        this.gw = (int) (g.guiWidth() / scale);
        this.gh = (int) (g.guiHeight() / scale);
        this.sync = ClientGameStatus.latest();
        this.state = sync == null ? null : sync.gameState();
        this.team = sync == null ? "none" : HudLayout.team(sync.playerRole());
        Entity camera = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        this.eye = camera.position();
        this.yaw = camera.getYRot();
        this.dimension = mc.level == null ? Level.OVERWORLD : mc.level.dimension();
        this.rightTop = Math.max(HudLayout.inset(), (int) Math.ceil(effectIconsBottom(mc) / scale) + 2);
        this.rightLimit = SupplyDropsClient.visibleDrops().isEmpty()
                ? gh - 40
                : (int) (SupplyDropsClient.cardTop(g.guiHeight()) / scale) - 3;
        this.feedBottom = rightTop;
        this.topLeft = gw;
    }

    void box(String key, int x, int y, int w, int h) {
        boxes.put(key, new int[]{x, y, w, h});
    }

    /** The panels of the left column, as the boxes name them: the current card, its meters, the status card. */
    private static final List<String> LEFT_COLUMN = List.of("card", "meters", "status");

    /**
     * Just right of the widest panel of the left column drawn so far this frame that reaches into the rows from
     * {@code top} to {@code bottom}, 4 pixels off; 0 when none does. Parts drawn over the play area that would cover such
     * a panel in a small window start here instead.
     */
    int leftColumnRight(int top, int bottom) {
        int right = 0;
        for (String key : LEFT_COLUMN) {
            int[] b = boxes.get(key);
            if (b != null && b[1] < bottom && b[1] + b[3] > top) {
                right = Math.max(right, b[0] + b[2] + 4);
            }
        }
        return right;
    }

    static HudFrame capture(GuiGraphicsExtractor g, Minecraft mc, float scale) {
        return new HudFrame(g, mc, scale);
    }

    boolean running() {
        return state == GameState.RUNNING;
    }

    boolean inGame() {
        return state == GameState.PREPARING || state == GameState.RUNNING;
    }

    /** Bottom of the vanilla status-effect icons at the top right, in GUI pixels (0 without icons). */
    private static int effectIconsBottom(Minecraft mc) {
        boolean beneficial = false;
        boolean harmful = false;
        for (MobEffectInstance effect : mc.player.getActiveEffects()) {
            if (!effect.showIcon()) {
                continue;
            }
            if (effect.getEffect().value().isBeneficial()) {
                beneficial = true;
            } else {
                harmful = true;
            }
        }
        return harmful ? 52 : beneficial ? 26 : 0;
    }
}
