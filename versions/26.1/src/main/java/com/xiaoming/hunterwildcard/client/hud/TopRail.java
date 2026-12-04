package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.lobby.LobbyClient;
import com.xiaoming.hunterwildcard.client.render.SupplyDropsClient;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.network.CardHintsPayload;
import com.xiaoming.hunterwildcard.network.TeamMarksPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.ConfigSnapshot;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SupplyDrop;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.phys.Vec3;

/**
 * Top centre of the HUD.
 *
 * <ul>
 * <li>Compass rail (preparation and running only): a dark plate {@link HudLayout#railW} wide with a tick every 15°
 * and the four cardinal points turning with the view. A hunter sees the runner the tracking compass follows as a face
 * in a blue frame, without name or distance, wherever the compass is kept in the inventory (same dimension only), and
 * where a runner left this dimension (Rift Tracker, Hunter Radar) as a hollow blue diamond; everyone sees
 * supply drops as lime diamonds, but a hunter sees a drop's distance only while it is near the centre so the numbers
 * do not pile up. Everyone sees the own side ({@link TeamMarks}): each teammate's face in a frame of the side's
 * colour, the side's two nearest nether portals as purple diamonds and its end portals as teal squares, all with the
 * distance. Targets off the rail become a chevron at its edge. Motion: the plate opens and closes in three width
 * steps two frames apart; a marker appears with one inverted frame, and so does the tracking target when it changes; a
 * lime tick under the centre marks the heading once the rail is fully open.</li>
 * <li>Chips under the rail, one line each: waiting for the round, preparation clock, what the tracking compass cannot
 * show on the rail (jammed, the target's exit, the target in another dimension, no runner to track), spectating, the
 * next wildcard within 30 seconds. A new chip drops in from 4 px in two one-frame steps, its first frame
 * inverted.</li>
 * <li>Supply-drop alert in the centre slot: a striped banner with direction, distance and time to release. It slides
 * down fast-then-slow with one lime band frame and a four-frame lime outline, holds, and leaves by narrowing in
 * three one-frame steps; the drop then takes its place on the rail.</li>
 * </ul>
 */
final class TopRail {
    private static final long ALERT_MS = 2300L;
    private static final long ALERT_OUT_MS = 2200L;
    private static final int ALERT_H = 34;
    private static final String COMPASS_TAG = "hunterwildcard_compass";
    /** Nether portals of the own side shown at once: the nearest ones. */
    private static final int NETHER_PORTALS_SHOWN = 2;
    static final int NETHER_PORTAL = 0xFFB25CFF;
    static final int END_PORTAL = 0xFF4FE0C0;
    private static final String COMPASS_KEY = HunterWildcardText.key("item.tracking_compass.");
    private static final String TARGET_KEY = HunterWildcardText.key("item.tracking_compass.targeting");
    private static final String ELSEWHERE_KEY = HunterWildcardText.key("item.tracking_compass.targeting_other_dimension");
    private static final String PORTAL_KEY = HunterWildcardText.key("item.tracking_compass.targeting_portal");
    private static final String EXIT_KEY = HunterWildcardText.key("item.tracking_compass.targeting_exit");
    private static final String NONE_KEY = HunterWildcardText.key("item.tracking_compass.no_target");
    private static final String JAMMED_KEY = HunterWildcardText.key("item.tracking_compass.jammed");
    /** Widest the tracked runner's name gets on the rail before it is cut. */
    private static final Map<String, Long> CHIP_SEEN = new HashMap<>();
    private static final Set<String> DRAWN = new HashSet<>();
    private static final Set<BlockPos> KNOWN_DROPS = new HashSet<>();
    private static boolean shown;
    private static long shownAt = -100_000L;
    private static SupplyDrop alert;
    private static long alertAt = -100_000L;
    /** The tracking target last drawn on the rail and when it became the target, for its one inverted frame. */
    private static String trackKey = "";
    private static long trackAt = -100_000L;

    private record Part(String text, int color) {
    }

    /** What the tracking compass says, read from its title. */
    private enum Mode {
        /** Pointing at the runner, in this dimension. */
        TARGET,
        /** Pointing at where the runner left this dimension (Rift Tracker, Hunter Radar). */
        EXIT,
        /** The runner is in another dimension; the compass spins. */
        ELSEWHERE,
        /** No runner can be tracked (all waiting to respawn); the compass spins. */
        NONE,
        /** A Signal Jammer runs; the compass spins. */
        JAMMED,
        /** A title the rail does not know, such as a compass not updated yet. */
        UNKNOWN
    }

    /**
     * The tracking compass: what it says, the runner it names (null when it names none), its lodestone position, and
     * the seconds of signal jamming left (-1: not jammed).
     */
    private record Track(Mode mode, String name, GlobalPos target, int jamSeconds) {
    }

    private TopRail() {
    }

    static void reset() {
        shown = false;
        shownAt = -100_000L;
        trackKey = "";
        trackAt = -100_000L;
        CHIP_SEEN.clear();
        roundLeft();
    }

    /** The round stopped running: drops of this round are forgotten. */
    static void roundLeft() {
        KNOWN_DROPS.clear();
        alert = null;
    }

    static void render(HudFrame f) {
        Track track = f.running() && "hunter".equals(f.team) ? track() : null;
        boolean rail = drawRail(f, track);
        DRAWN.clear();
        if (rail) {
            int full = HudLayout.railW(f.gw);
            f.topLeft = Math.round((f.gw - full) / 2.0F);
            f.topRight = f.topLeft + full;
        }
        int cy = chips(f, track, HudLayout.RAIL_Y + HudLayout.RAIL_H + 5);
        CHIP_SEEN.keySet().retainAll(DRAWN);
        f.chips.addAll(DRAWN);
        f.slotY = Math.max(HudLayout.SLOT_MIN, cy + 6);
        f.topBottom = rail || !DRAWN.isEmpty() ? cy : 0;
        if (f.topBottom > 0) {
            f.box("top", f.topLeft, HudLayout.RAIL_Y, f.topRight - f.topLeft, f.topBottom - HudLayout.RAIL_Y);
        }
    }

    /** New supply drops of the running round raise the alert once. */
    static void pollDrops(HudFrame f) {
        if (!f.running()) {
            return;
        }
        for (SupplyDrop drop : SupplyDropsClient.visibleDrops()) {
            if (KNOWN_DROPS.add(drop.pos()) && drop.phase() == 0) {
                alert = drop;
                alertAt = f.now;
                Sfx.play(Sfx.ALERT);
            }
        }
    }

    // ---------------------------------------------------------------- rail

    /** Draws the rail; true while any of it is visible. */
    private static boolean drawRail(HudFrame f, Track track) {
        boolean want = f.inGame();
        if (want != shown) {
            shown = want;
            shownAt = f.now;
        }
        long dt = f.now - shownAt;
        float open = shown ? Ui.steps(dt, 2, 0.25F, 0.6F, 1.0F) : Ui.steps(dt, 2, 0.6F, 0.25F, 0.0F);
        if (open <= 0) {
            return false;
        }
        GuiGraphicsExtractor g = f.g;
        int full = HudLayout.railW(f.gw);
        int rw = Math.max(6, Math.round(full * open));
        int rx = Math.round((f.gw - rw) / 2.0F);
        int ry = HudLayout.RAIL_Y;
        int rh = HudLayout.RAIL_H;
        int cx = f.gw / 2;
        float ppd = full / 160.0F;
        Ui.plate(g, rx, ry, rw, rh, Ui.alpha(Ui.INK, 0.74F), 3);
        g.enableScissor(rx + 2, ry, rx + rw - 2, ry + rh);
        for (int d = 0; d < 360; d += 15) {
            float rel = HudLayout.wrap180(d - f.yaw);
            int x = Math.round(cx + rel * ppd);
            if (d % 90 == 0) {
                Ui.textCentered(g, f.font, HudLayout.dirName(d), x, ry + 2, Math.abs(rel) < 12 ? Ui.PAPER : Ui.MUTED, false);
            } else {
                Ui.fill(g, x, ry + (d % 45 == 0 ? 4 : 7), x + 1, ry + rh - 2, Ui.alpha(Ui.PAPER, d % 45 == 0 ? 0.55F : 0.28F));
            }
        }
        dropMarkers(f, track != null, rx, rw, cx, ppd);
        goalMarker(f, rx, rw, cx, ppd);
        cardMarkers(f, rx, rw, cx, ppd);
        teamMarkers(f, rx, rw, cx, ppd);
        if (track != null && (track.mode() == Mode.TARGET || track.mode() == Mode.EXIT) && track.target() != null
                && track.target().dimension().equals(f.dimension)) {
            trackMarker(f, track, rx, rw, cx, ppd);
        }
        g.disableScissor();
        if (open >= 1) {
            Ui.fill(g, cx, ry + rh, cx + 1, ry + rh + 3, Ui.LIME);
        }
        return true;
    }

    /** Drops on the rail; the one being announced joins it when its alert ends, with one inverted frame. */
    private static void dropMarkers(HudFrame f, boolean hunterTrack, int rx, int rw, int cx, float ppd) {
        long alertEnd = alertAt + ALERT_MS;
        for (SupplyDrop drop : SupplyDropsClient.visibleDrops()) {
            boolean announced = alert != null && alert.pos().equals(drop.pos());
            if (announced && f.now < alertEnd) {
                continue;
            }
            BlockPos p = drop.pos();
            double bearing = HudLayout.bearing(f.eye, p.getX() + 0.5, p.getZ() + 0.5);
            boolean near = Math.abs(HudLayout.wrap180(bearing - f.yaw)) < 20;
            String label = !hunterTrack || near ? Integer.toString(distance(f, p)) : "";
            marker(f, bearing, label, Ui.LIME, rx, rw, cx, ppd, announced ? f.now - alertEnd : -1L);
        }
    }

    /**
     * The runners' goal in reach-location rounds, in its own dimension only: a lime-framed square with an ink core and
     * the distance, inverted for its first frame when the rail opens.
     */
    private static void goalMarker(HudFrame f, int rx, int rw, int cx, float ppd) {
        ConfigSnapshot config = f.sync == null ? null : f.sync.config();
        if (config == null || !f.inGame()
                || RunnerVictoryType.fromConfig(config.runnerVictoryType(), RunnerVictoryType.DRAGON) != RunnerVictoryType.REACH_LOCATION
                || !f.dimension.identifier().toString().equals(config.targetDimension())) {
            return;
        }
        BlockPos goal = new BlockPos(config.targetX(), config.targetY(), config.targetZ());
        marker(f, HudLayout.bearing(f.eye, goal.getX() + 0.5, goal.getZ() + 0.5), Integer.toString(distance(f, goal)), Ui.LIME,
                rx, rw, cx, ppd, f.now - shownAt, true);
    }

    /**
     * Positions the running card marks, in this dimension only: an incoming airdrop in magenta, the structure each
     * runner is heading for in the runner colour with the runner's name, and a runner's own next structure as a lime
     * square.
     */
    private static void cardMarkers(HudFrame f, int rx, int rw, int cx, float ppd) {
        String here = f.dimension.identifier().toString();
        for (CardHintsPayload.Mark mark : CardHints.marks()) {
            if (!mark.dimension().equals(here)) {
                continue;
            }
            BlockPos p = new BlockPos(mark.x(), (int) Math.floor(f.eye.y), mark.z());
            double bearing = HudLayout.bearing(f.eye, p.getX() + 0.5, p.getZ() + 0.5);
            String dist = Integer.toString(distance(f, p));
            switch (mark.kind()) {
                case CardHintsPayload.AIRDROP -> marker(f, bearing, dist, Ui.MAG, rx, rw, cx, ppd, -1L);
                case CardHintsPayload.ROUTE -> marker(f, bearing, mark.label().isEmpty() ? dist : mark.label() + " " + dist,
                        Ui.RUN, rx, rw, cx, ppd, -1L);
                default -> marker(f, bearing, dist, Ui.LIME, rx, rw, cx, ppd, -1L, true);
            }
        }
    }

    /**
     * The own side, in this dimension only: the side's end portals as teal squares, its two nearest nether portals as
     * purple diamonds, and each teammate's face in a frame of the side's colour, all with the distance beside them. Off
     * the rail they become chevrons at its ends, still with the distance. A teammate within 2 blocks of the camera is
     * left out: that is the teammate a player waiting to respawn watches.
     */
    private static void teamMarkers(HudFrame f, int rx, int rw, int cx, float ppd) {
        String here = f.dimension.identifier().toString();
        List<TeamMarksPayload.Portal> nether = new ArrayList<>();
        for (TeamMarksPayload.Portal portal : TeamMarks.portals()) {
            if (!portal.dimension().equals(here)) {
                continue;
            }
            if (portal.kind() == TeamMarksPayload.END) {
                portalMarker(f, "end", portal, END_PORTAL, true, rx, rw, cx, ppd);
            } else {
                nether.add(portal);
            }
        }
        nether.sort(Comparator.comparingDouble(p -> f.eye.distanceToSqr(p.x() + 0.5, f.eye.y, p.z() + 0.5)));
        for (int i = 0; i < Math.min(NETHER_PORTALS_SHOWN, nether.size()); i++) {
            portalMarker(f, "nether", nether.get(i), NETHER_PORTAL, false, rx, rw, cx, ppd);
        }
        int color = "hunter".equals(f.team) ? Ui.HUNT : Ui.RUN;
        for (TeamMarksPayload.Mate mate : TeamMarks.mates()) {
            if (!mate.dimension().equals(here)) {
                continue;
            }
            int dist = distance(f, new BlockPos(mate.x(), mate.y(), mate.z()));
            if (dist > 2) {
                mateMarker(f, mate, Integer.toString(dist), color, rx, rw, cx, ppd);
            }
        }
    }

    private static void portalMarker(HudFrame f, String kind, TeamMarksPayload.Portal portal, int color, boolean square,
                                     int rx, int rw, int cx, float ppd) {
        BlockPos p = new BlockPos(portal.x(), portal.y(), portal.z());
        double bearing = HudLayout.bearing(f.eye, p.getX() + 0.5, p.getZ() + 0.5);
        String label = Integer.toString(distance(f, p));
        marker(f, bearing, label, color, rx, rw, cx, ppd, -1L, square);
        f.teamMarks.add(new GameHud.TeamMark(kind, railX(f, bearing, rx, rw, cx, ppd), offRail(f, bearing), "", label));
    }

    /** A teammate: the face in a frame of the side's colour with the distance beside it, or a chevron off the rail. */
    private static void mateMarker(HudFrame f, TeamMarksPayload.Mate mate, String label, int color, int rx, int rw, int cx, float ppd) {
        GuiGraphicsExtractor g = f.g;
        int ry = HudLayout.RAIL_Y;
        double bearing = HudLayout.bearing(f.eye, mate.x() + 0.5, mate.z() + 0.5);
        boolean edge = offRail(f, bearing);
        int x = railX(f, bearing, rx, rw, cx, ppd);
        int lw = f.font.width(label);
        int tx;
        if (edge) {
            boolean right = HudLayout.wrap180(bearing - f.yaw) > 0;
            int ex = right ? rx + rw - 9 : rx + 4;
            Ui.chevron(g, ex, ry + 4, right ? 1 : -1, color, 5);
            tx = right ? ex - 4 - lw : ex + 7;
        } else {
            Ui.fill(g, x - 5, ry + 1, x + 5, ry + 11, color);
            Ui.face(g, mate.name(), x - 4, ry + 2, 1);
            tx = x + 7 + lw < rx + rw - 3 ? x + 7 : x - 7 - lw;
        }
        Ui.fill(g, tx - 1, ry + 1, tx + lw + 1, ry + 11, Ui.alpha(Ui.INK, 0.8F));
        Ui.text(g, f.font, label, tx, ry + 2, Ui.PAPER, false);
        f.teamMarks.add(new GameHud.TeamMark("mate", x, edge, mate.name(), label));
    }

    /** Whether a bearing is beyond the rail's ends (a chevron then stands for it). */
    private static boolean offRail(HudFrame f, double bearing) {
        return Math.abs(HudLayout.wrap180(bearing - f.yaw)) > 76;
    }

    /** The x of a bearing on the rail, or of the chevron at the end it falls off. */
    private static int railX(HudFrame f, double bearing, int rx, int rw, int cx, float ppd) {
        float rel = HudLayout.wrap180(bearing - f.yaw);
        if (Math.abs(rel) <= 76) {
            return Math.round(cx + rel * ppd);
        }
        return rel > 0 ? rx + rw - 7 : rx + 6;
    }

    private static void marker(HudFrame f, double bearing, String label, int color, int rx, int rw, int cx, float ppd, long markedAgo) {
        marker(f, bearing, label, color, rx, rw, cx, ppd, markedAgo, false);
    }

    /** One target on the rail: a diamond (a square for the goal) when in view, an edge chevron otherwise. */
    private static void marker(HudFrame f, double bearing, String label, int color, int rx, int rw, int cx, float ppd, long markedAgo,
                               boolean square) {
        GuiGraphicsExtractor g = f.g;
        int ry = HudLayout.RAIL_Y;
        float rel = HudLayout.wrap180(bearing - f.yaw);
        int mc = Ui.first(markedAgo) ? Ui.PAPER : color;
        boolean onRail = Math.abs(rel) <= 76;
        boolean right = rel > 0;
        if (label.isEmpty()) {
            if (onRail) {
                Ui.diamond(g, Math.round(cx + rel * ppd), ry + 6, 2, mc);
            } else {
                Ui.chevron(g, right ? rx + rw - 9 : rx + 4, ry + 4, right ? 1 : -1, mc, 5);
            }
            return;
        }
        int lw = f.font.width(label);
        int tx;
        if (onRail) {
            int x = Math.round(cx + rel * ppd);
            if (square) {
                Ui.fill(g, x - 3, ry + 3, x + 4, ry + 10, mc);
                Ui.fill(g, x - 2, ry + 4, x + 3, ry + 9, Ui.INK);
            } else {
                Ui.diamond(g, x, ry + 6, 3, mc);
            }
            tx = x + 6 + lw < rx + rw - 3 ? x + 6 : x - 6 - lw;
        } else {
            int ex = right ? rx + rw - 9 : rx + 4;
            Ui.chevron(g, ex, ry + 4, right ? 1 : -1, mc, 5);
            tx = right ? ex - 4 - lw : ex + 7;
        }
        Ui.fill(g, tx - 1, ry + 1, tx + lw + 1, ry + 11, Ui.alpha(Ui.INK, 0.8F));
        Ui.text(g, f.font, label, tx, ry + 2, Ui.PAPER, false);
    }

    /**
     * The tracked runner: an 8×8 face (the console's name-derived face, so "Who are you?" shows one face for all) in a
     * blue frame; where the runner left this dimension: a hollow blue diamond. Off the rail both become a blue chevron at
     * its edge. Like the compass itself, the mark gives the direction only: no name, since it is always the runner being
     * tracked, and no distance. Inverted for one frame when the rail opens or the target changes.
     */
    private static void trackMarker(HudFrame f, Track track, int rx, int rw, int cx, float ppd) {
        GuiGraphicsExtractor g = f.g;
        int ry = HudLayout.RAIL_Y;
        boolean exit = track.mode() == Mode.EXIT;
        String name = track.name() == null ? "" : track.name();
        String key = track.mode() + ":" + name;
        if (!key.equals(trackKey)) {
            trackKey = key;
            trackAt = f.now;
        }
        int color = Ui.first(f.now - shownAt) || Ui.first(f.now - trackAt) ? Ui.PAPER : Ui.RUN;
        BlockPos p = track.target().pos();
        float rel = HudLayout.wrap180(HudLayout.bearing(f.eye, p.getX() + 0.5, p.getZ() + 0.5) - f.yaw);
        boolean onRail = Math.abs(rel) <= 76;
        int x;
        if (onRail) {
            x = Math.round(cx + rel * ppd);
            if (exit) {
                Ui.diamond(g, x, ry + 6, 4, color);
                Ui.diamond(g, x, ry + 6, 2, Ui.INK);
            } else {
                Ui.fill(g, x - 5, ry + 1, x + 5, ry + 11, color);
                Ui.face(g, name, x - 4, ry + 2, 1);
            }
        } else {
            boolean right = rel > 0;
            int ex = right ? rx + rw - 9 : rx + 4;
            Ui.chevron(g, ex, ry + 4, right ? 1 : -1, color, 5);
            x = ex + 2;
        }
        f.track = new GameHud.TrackMark(exit ? "exit" : "target", x, !onRail, name);
    }

    private static int distance(HudFrame f, BlockPos pos) {
        return (int) Math.round(f.eye.distanceTo(Vec3.atCenterOf(pos)));
    }

    /**
     * The tracking compass anywhere in the inventory (hotbar, backpack, armour or offhand slots), recognised by the mod's
     * tag; null when the player carries none or is a spectator: a hunter waiting to respawn watches a teammate, and the
     * server does not update a spectator's compass.
     */
    private static Track track() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player.isSpectator()) {
            return null;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() != Items.COMPASS) {
                continue;
            }
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null || !data.copyTag().getBooleanOr(COMPASS_TAG, false)) {
                continue;
            }
            LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
            Component name = stack.get(DataComponents.ITEM_NAME);
            TranslatableContents title = title(name);
            String key = title == null ? "" : title.getKey();
            Mode mode = key.equals(TARGET_KEY) ? Mode.TARGET
                    : key.equals(PORTAL_KEY) || key.equals(EXIT_KEY) ? Mode.EXIT
                    : key.equals(ELSEWHERE_KEY) ? Mode.ELSEWHERE
                    : key.equals(NONE_KEY) ? Mode.NONE
                    : key.equals(JAMMED_KEY) ? Mode.JAMMED
                    : Mode.UNKNOWN;
            String first = title == null || title.getArgs().length == 0 ? null : argText(title.getArgs()[0]);
            int jam = -1;
            if (mode == Mode.JAMMED) {
                try {
                    jam = first == null ? 0 : Integer.parseInt(first);
                } catch (NumberFormatException e) {
                    // The countdown is only shown on the chip; an unreadable one still marks the compass as jammed.
                    jam = 0;
                }
            }
            // The runner is the first argument of the targeting titles; under "Who are you?" it reads "Player".
            String runner = mode == Mode.TARGET || mode == Mode.EXIT || mode == Mode.ELSEWHERE ? first : null;
            return new Track(mode, runner, tracker == null ? null : tracker.target().orElse(null), jam);
        }
        return null;
    }

    private static String argText(Object arg) {
        return arg instanceof Component c ? c.getString() : String.valueOf(arg);
    }

    /** The compass title's own translation: the name itself or its first translated part; null when there is none. */
    private static TranslatableContents title(Component name) {
        if (name == null) {
            return null;
        }
        if (name.getContents() instanceof TranslatableContents t && t.getKey().startsWith(COMPASS_KEY)) {
            return t;
        }
        for (Component sibling : name.getSiblings()) {
            TranslatableContents found = title(sibling);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- chips

    private static int chips(HudFrame f, Track track, int cy) {
        if (f.sync == null) {
            return cy;
        }
        String menuKey = HunterWildcardKeyBindings.openPanelKeyName();
        if (f.state == GameState.WAITING && !LobbyClient.isOpen()) {
            cy += chip(f, "wait", cy, new Part(HudLayout.tr("console.phase.waiting"), Ui.PAPER),
                    new Part(HudLayout.tr(f.sync.playerInTeam() ? "hud2.chip.wait_open" : "hud2.chip.wait_join", menuKey), Ui.MUTED));
        }
        if (f.state == GameState.PREPARING && !Banners.versusShown()) {
            // Hunters held inside the boundary read it as a warning.
            boolean held = "hunter".equals(f.team) && f.sync.config().hunterPrepareBoundaryEnabled();
            cy += chip(f, "prep", cy, held, new Part(HudLayout.tr("console.phase.preparing"), Ui.MUTED),
                    new Part(HudLayout.clock(GameHud.PHASE.left(f.now)), Ui.LIME), new Part(prepHint(f), Ui.MUTED));
        }
        if (!f.running()) {
            return cy;
        }
        if (DuelHud.watchHint()) {
            cy += chip(f, "duel", cy, new Part(HudLayout.tr("hud2.chip.duel"), Ui.LIME),
                    new Part(HudLayout.tr("hud2.chip.duel_watch", HunterWildcardKeyBindings.duelWatchKeyName()), Ui.MUTED));
        }
        cy = trackChip(f, track, cy);
        if (!CardHints.task().isEmpty()) {
            cy += chip(f, "card_task", cy, new Part(HudLayout.tr("hud2.chip.card_task"), Ui.MUTED),
                    new Part(HudLayout.spec(CardHints.task()), Ui.LIME));
        }
        if ("none".equals(f.team)) {
            cy += chip(f, "spec", cy, new Part(HudLayout.tr("hud2.chip.spectating"), Ui.PAPER),
                    new Part(HudLayout.tr("hud2.chip.spec_open", menuKey), Ui.MUTED));
        }
        long rem = GameHud.NEXT_CARD.left(f.now);
        if (paceOn(f.sync.config()) && rem > 5000 && rem <= 30_000 && !WildcardDrawOverlay.revealing(f.now)) {
            cy += chip(f, "wild", cy, rem <= 10_000, new Part(HudLayout.tr("hud2.chip.next_wildcard"), Ui.MUTED),
                    new Part(HudLayout.clock(rem), rem <= 10_000 ? Ui.LIME : Ui.PAPER));
        }
        return cy;
    }

    /**
     * What the tracking compass cannot show on the rail: jammed (alert, with the time left), the target's exit (the
     * rail marks the spot, the chip names the runner), the target in another dimension, no runner to track. A runner
     * on the rail needs no chip; the marker names them.
     */
    private static int trackChip(HudFrame f, Track track, int cy) {
        if (track == null) {
            return cy;
        }
        Part tracking = new Part(HudLayout.tr("hud2.chip.track"), Ui.MUTED);
        String runner = track.name() == null ? "" : track.name();
        return cy + switch (track.mode()) {
            case JAMMED -> chip(f, "jam", cy, true, new Part(HudLayout.tr("hud2.chip.jammed"), Ui.MAG),
                    new Part(HudLayout.clock(track.jamSeconds() * 1000L), Ui.PAPER));
            case EXIT -> chip(f, "track_exit", cy, tracking, new Part(runner, Ui.RUN),
                    new Part(HudLayout.tr("hud2.chip.track_portal"), Ui.MUTED));
            case ELSEWHERE -> chip(f, "track_elsewhere", cy, tracking, new Part(runner, Ui.RUN),
                    new Part(HudLayout.tr("hud2.chip.track_elsewhere"), Ui.MUTED));
            case NONE -> chip(f, "track_none", cy, new Part(HudLayout.tr("hud2.chip.track_none"), Ui.MUTED));
            default -> 0;
        };
    }

    static boolean paceOn(ConfigSnapshot config) {
        return !"OFF".equalsIgnoreCase(config.wildcardPace());
    }

    private static String prepHint(HudFrame f) {
        ConfigSnapshot config = f.sync.config();
        return "hunter".equals(f.team) && config.hunterPrepareBoundaryEnabled()
                ? HudLayout.tr("hud2.chip.prep_hunter", config.hunterPrepareBoundaryRadius())
                : HudLayout.tr("hud2.chip.prep_runner");
    }

    private static int chip(HudFrame f, String key, int y, Part... parts) {
        return chip(f, key, y, false, parts);
    }

    /**
     * One chip centred under the rail; returns the height it takes. An alert chip is darker, with magenta hatching
     * moving at its left end and a magenta bar at its right end.
     */
    private static int chip(HudFrame f, String key, int y, boolean alert, Part... parts) {
        DRAWN.add(key);
        long dt = f.now - CHIP_SEEN.computeIfAbsent(key, k -> f.now);
        String[] texts = new String[parts.length];
        int lead = alert ? 8 : 0;
        int w = 8 - 5 + lead + (alert ? 3 : 0);
        for (int i = 0; i < parts.length; i++) {
            texts[i] = parts[i].text();
            w += f.font.width(texts[i]) + 5;
        }
        int last = parts.length - 1;
        if (w > f.gw - 8) {
            int room = f.font.width(texts[last]) - (w - (f.gw - 8));
            w -= f.font.width(texts[last]);
            texts[last] = Ui.fit(f.font, texts[last], Math.max(0, room));
            w += f.font.width(texts[last]);
        }
        int x = Math.round(f.gw / 2.0F - w / 2.0F);
        f.topLeft = Math.min(f.topLeft, x);
        f.topRight = Math.max(f.topRight, x + w);
        int yy = y - Math.round(Ui.steps(dt, 1, 4.0F, 2.0F, 0.0F));
        boolean inv = Ui.first(dt);
        Ui.plate(f.g, x, yy, w, 11, inv ? Ui.PAPER : Ui.alpha(Ui.INK, alert ? 0.86F : 0.78F), 2);
        if (alert && !inv) {
            Ui.stripes(f.g, x + 1, yy + 1, 6, 9, Ui.MAG, Ui.reduce() ? 0 : (int) (f.now / 100L));
            Ui.fill(f.g, x + w - 3, yy + 2, x + w - 1, yy + 9, Ui.MAG);
        }
        int cx = x + 4 + lead;
        for (int i = 0; i < parts.length; i++) {
            Ui.text(f.g, f.font, texts[i], cx, yy + 2, inv ? Ui.INK : parts[i].color(), !inv);
            cx += f.font.width(texts[i]) + 5;
        }
        return 13;
    }

    // ---------------------------------------------------------------- drop alert

    /** True while a drop alert holds the top of the centre column. */
    static boolean alertShown(long now) {
        return alert != null && now - alertAt >= 0 && now - alertAt <= ALERT_MS;
    }

    static void renderDropAlert(HudFrame f) {
        long at = f.now - alertAt;
        if (alert == null || at < 0 || at > ALERT_MS) {
            return;
        }
        GuiGraphicsExtractor g = f.g;
        BlockPos p = alert.pos();
        String title = HudLayout.tr("hud2.drop.title");
        String sub = HudLayout.tr("hud2.drop.detail", HudLayout.dirName(HudLayout.bearing(f.eye, p.getX() + 0.5, p.getZ() + 0.5)),
                distance(f, p), Math.max(0, alert.etaSeconds() - (int) (at / 1000L)));
        int w = Math.max(f.font.width(title) * 2, f.font.width(sub)) + 30;
        int baseY = f.slotY;
        int y = Math.round(baseY - 22 * (1 - Ui.remain(at)));
        // The kill feed and the points toasts keep clear of it, as of a wildcard reveal.
        f.revealRight = Math.max(f.revealRight, f.gw / 2 + w / 2 + 2);
        f.revealBottom = Math.max(f.revealBottom, baseY + ALERT_H + 2);
        // Threat colour against the lime frame: the flash band and the hatching are magenta.
        if (Ui.first(at)) {
            Ui.fill(g, 0, baseY - 6, f.gw, baseY + ALERT_H + 6, Ui.alpha(Ui.MAG, 0.2F));
        }
        float k = at > ALERT_OUT_MS ? Ui.steps(at - ALERT_OUT_MS, 1, 0.6F, 0.25F, 0.05F) : 1.0F;
        g.pose().pushMatrix();
        g.pose().translate(f.gw / 2.0F, y);
        g.pose().scale(k, 1.0F);
        g.pose().translate(-w / 2.0F, 0.0F);
        if (Ui.first(at, 4)) {
            Ui.frame(g, -3, -3, w, ALERT_H, Ui.LIME);
        }
        Ui.plate(g, 0, 0, w, ALERT_H, Ui.alpha(Ui.INK, 0.9F), 4);
        Ui.stripes(g, 2, 2, 12, ALERT_H - 4, Ui.MAG, Ui.reduce() ? 0 : (int) (f.now / 100L));
        Ui.big(g, f.font, title, 20, 5, 2, Ui.PAPER, true);
        Ui.text(g, f.font, sub, 20, 23, Ui.MUTED, false);
        g.pose().popMatrix();
    }
}
