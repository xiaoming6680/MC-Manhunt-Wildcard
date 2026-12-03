package com.xiaoming.hunterwildcard.client.hud;

import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

/**
 * Shared geometry and helpers of the in-game HUD: the local HUD scale, the top rail position, panel ink at the
 * preferred opacity, team colours, compass bearings and the text helpers (HUD keys, server translation specs).
 */
public final class HudLayout {
    static final int RAIL_Y = 3;
    static final int RAIL_H = 12;
    /** Highest top edge of the centre slot (countdown digits, card reveal, drop alert). */
    static final int SLOT_MIN = RAIL_Y + 36;

    private HudLayout() {
    }

    public static float scale() {
        return DisplayPreferences.get.scale;
    }

    static int inset() {
        return DisplayPreferences.get.inset;
    }

    /** Full width of the compass rail for a HUD {@code gw} pixels wide. */
    static int railW(int gw) {
        return Math.round(Math.clamp(gw * 0.42F, 140.0F, 220.0F));
    }

    /** Panel ink at the preferred HUD opacity, plus {@code extra}. */
    static int panel(float extra) {
        return Ui.alpha(Ui.INK, DisplayPreferences.get.opacity / 100.0F + extra);
    }

    /** A HUD text: {@code key} is relative to the mod's language namespace. */
    static String tr(String key, Object... args) {
        return I18n.get(HunterWildcardText.key(key), args);
    }

    /** Text sent by the server as a translation spec (or a literal); empty for blank input. */
    static String spec(String spec) {
        return spec == null || spec.isBlank() ? "" : HunterWildcardText.fromSpec(spec).getString();
    }

    /** Two parts on one line, separated the way the language separates list items; blank parts are left out. */
    static String join(String a, String b) {
        if (a == null || a.isBlank()) {
            return b == null ? "" : b;
        }
        return b == null || b.isBlank() ? a : tr("hud2.join", a, b);
    }

    /** "hunter", "runner" or "none" for a role spec such as {@code hunterwildcard.role.hunter}. */
    static String team(String roleSpec) {
        if (roleSpec == null) {
            return "none";
        }
        return roleSpec.endsWith("role.hunter") ? "hunter" : roleSpec.endsWith("role.runner") ? "runner" : "none";
    }

    static int teamColor(String team) {
        return switch (team) {
            case "hunter" -> Ui.HUNT;
            case "runner" -> Ui.RUN;
            default -> Ui.MUTED;
        };
    }

    static String teamName(String team) {
        return tr("console.team." + team);
    }

    /** {@code degrees} folded into -180..180. */
    static float wrap180(double degrees) {
        return (float) (((degrees % 360.0) + 540.0) % 360.0 - 180.0);
    }

    /** Compass bearing from {@code from} to (x, z) in the yaw convention of the game (0 = south, 90 = west). */
    static double bearing(Vec3 from, double x, double z) {
        return Math.toDegrees(Math.atan2(-(x - from.x), z - from.z));
    }

    /** One of eight direction names for a bearing. */
    static String dirName(double bearing) {
        return tr("hud2.dir." + Math.floorMod(Math.round(bearing / 45.0), 8));
    }

    /** Minutes and seconds left, rounded up, for a span in milliseconds. */
    static String clock(long ms) {
        return Ui.mmss((Math.max(0L, ms) + 999L) / 1000L);
    }
}
