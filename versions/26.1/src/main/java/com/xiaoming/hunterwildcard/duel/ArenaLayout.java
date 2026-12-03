package com.xiaoming.hunterwildcard.duel;

/**
 * The duel arena blueprint: which piece goes at each offset from the arena
 * centre. Pure geometry with no game classes, so the layout can be checked
 * (and drawn as text) without a game; {@link Arena} maps the pieces to blocks.
 *
 * <p>Coordinates are offsets from the centre block; {@code dy = 0} is where
 * the fighters stand, so the floor surface is {@code dy = -1}. West of the
 * centre ({@code dx < 0}) is side A (lime), east is side B (magenta).</p>
 *
 * <ul>
 *   <li>a round floating floor of radius {@link #R} with a glowing two-tone
 *       rim, a hazard band, a faint grid and two interlocking chevrons in the
 *       middle (each colour pointing at the other side);</li>
 *   <li>one start pad per side, four cover pillars, and a one-block glass curb
 *       so nobody walks off by accident (jumping or being knocked over it is
 *       still a fall);</li>
 *   <li>a stepped cone under the floor with light strips, so the platform reads
 *       from below and from the stands;</li>
 *   <li>three tiers of stands around a void gap, and four towers; the east and
 *       west towers carry beacons with a magenta and a lime beam.</li>
 * </ul>
 *
 * <p>Ported from the PlayerSwap mod (MIT licence, same authors).</p>
 */
public final class ArenaLayout {
    /** Bump when the blueprint changes: worlds rebuild their arena on the next duel. */
    public static final int VERSION = 1;

    /** Floor radius, in blocks. */
    public static final int R = 20;
    /** Fighters further than this from the centre (horizontally) are out of the arena. */
    public static final double BOUNDARY = R + 2.0;
    /** Falling this far below the standing level is out of the arena. */
    public static final int FALL_LIMIT = 6;
    /** Start pads sit this far west (A) and east (B) of the centre. */
    public static final int SPAWN_OFFSET = 13;
    /** The last ring the collapse leaves standing. */
    public static final int COLLAPSE_MIN_RADIUS = 5;

    /** Horizontal half size of the structure's bounding box. */
    public static final int EXTENT = 34;
    public static final int MIN_DY = -15;
    public static final int MAX_DY = 17;

    private static final double STAND_IN = 26.5;
    private static final double STAND_OUT = 33.5;
    private static final int TOWER_AT = 30;
    private static final int TOWER_TOP = 14;

    public enum Piece {
        AIR,
        /** Main floor (black concrete). */
        FLOOR,
        /** Grid lines in the floor. */
        GRID,
        /** Hazard band stripes. */
        HAZARD,
        LIME,
        MAGENTA,
        WHITE,
        /** Neutral light (sea lantern). */
        LIGHT,
        /** Side A light (verdant froglight). */
        LIGHT_A,
        /** Side B light (pearlescent froglight). */
        LIGHT_B,
        GLASS_A,
        GLASS_B,
        GLASS,
        /** Structure body under the floor and inside the stands. */
        BASE,
        /** Visible trim on edges and steps. */
        TRIM,
        PILLAR,
        /** Seat tops of the stands. */
        SEAT,
        /** Back wall of the stands. */
        WALL,
        IRON,
        BEACON,
        /** Tip of the spire under the floor. */
        TIP
    }

    private ArenaLayout() {
    }

    public static double dist(int dx, int dz) {
        return Math.sqrt((double) dx * dx + (double) dz * dz);
    }

    /** Side of an offset: -1 for A (west), 1 for B (east), 0 on the centre line. */
    private static int side(int dx) {
        return Integer.signum(dx);
    }

    private static Piece sideLight(int dx) {
        return switch (side(dx)) {
            case -1 -> Piece.LIGHT_A;
            case 1 -> Piece.LIGHT_B;
            default -> Piece.LIGHT;
        };
    }

    private static Piece sideGlass(int dx) {
        return switch (side(dx)) {
            case -1 -> Piece.GLASS_A;
            case 1 -> Piece.GLASS_B;
            default -> Piece.GLASS;
        };
    }

    public static boolean inBox(int dx, int dy, int dz) {
        return Math.abs(dx) <= EXTENT && Math.abs(dz) <= EXTENT && dy >= MIN_DY && dy <= MAX_DY;
    }

    /** True for columns of the fighting floor (floor and curb): the part that collapses. */
    public static boolean isFloorColumn(int dx, int dz) {
        return dist(dx, dz) <= R + 1.5;
    }

    public static Piece piece(int dx, int dy, int dz) {
        if (!inBox(dx, dy, dz)) {
            return Piece.AIR;
        }
        Piece tower = tower(dx, dy, dz);
        if (tower != null) {
            return tower;
        }
        double d = dist(dx, dz);
        if (d <= R + 1.5) {
            return platform(dx, dy, dz, d);
        }
        if (d >= STAND_IN && d <= STAND_OUT) {
            return stands(dx, dy, dz, d);
        }
        return Piece.AIR;
    }

    // ---------------------------------------------------------------- platform

    private static Piece platform(int dx, int dy, int dz, double d) {
        if (dy == -1) {
            return d <= R + 0.5 ? floor(dx, dz, d) : Piece.TRIM;
        }
        if (dy >= 0) {
            if (d > R + 0.5) {
                return dy == 0 ? sideGlass(dx) : Piece.AIR;
            }
            return pillar(dx, dy, dz);
        }
        return underside(dx, dy, dz, d);
    }

    private static Piece floor(int dx, int dz, double d) {
        if (d > R - 0.5) {
            return sideLight(dx);
        }
        Piece pad = pad(dx, dz);
        if (pad != null) {
            return pad;
        }
        if (d > R - 3.5) {
            // Hazard band: diagonal stripes, 2 on / 2 off.
            return Math.floorMod(dx + dz, 4) < 2 ? Piece.HAZARD : Piece.FLOOR;
        }
        if (d > R - 4.5) {
            return Piece.TRIM;
        }
        Piece emblem = emblem(dx, dz);
        if (emblem != null) {
            return emblem;
        }
        if (Math.floorMod(dx, 6) == 0 || Math.floorMod(dz, 6) == 0) {
            return Piece.GRID;
        }
        return Piece.FLOOR;
    }

    /** 3x3 start pad with a light in the middle and a white frame, one per side. */
    private static Piece pad(int dx, int dz) {
        for (int s : new int[] {-1, 1}) {
            int px = dx - s * SPAWN_OFFSET;
            if (Math.abs(px) <= 2 && Math.abs(dz) <= 2) {
                if (px == 0 && dz == 0) {
                    return s < 0 ? Piece.LIGHT_A : Piece.LIGHT_B;
                }
                if (Math.abs(px) <= 1 && Math.abs(dz) <= 1) {
                    return s < 0 ? Piece.LIME : Piece.MAGENTA;
                }
                return Piece.WHITE;
            }
        }
        return null;
    }

    /**
     * Two chevrons, three blocks thick: the lime one (A's colour) points east
     * at B's side, the magenta one points west at A's side. They cross in the
     * middle, woven: lime on top in the north half, magenta in the south.
     */
    private static Piece emblem(int dx, int dz) {
        int a = Math.abs(dz);
        if (a > 7) {
            return null;
        }
        boolean lime = dx <= 4 - a && dx >= 2 - a;     // apex at x = +4
        boolean magenta = dx >= a - 4 && dx <= a - 2;  // apex at x = -4
        if (lime && magenta) {
            return dz < 0 ? Piece.LIME : Piece.MAGENTA;
        }
        if (lime) {
            return Piece.LIME;
        }
        if (magenta) {
            return Piece.MAGENTA;
        }
        return null;
    }

    /** Four 2x2 cover pillars, four blocks high, with a side-coloured glass band and a light on top. */
    private static Piece pillar(int dx, int dy, int dz) {
        if (dy > 4) {
            return Piece.AIR;
        }
        for (int sx : new int[] {-1, 1}) {
            for (int sz : new int[] {-1, 1}) {
                int x0 = sx < 0 ? -7 : 6;
                int z0 = sz < 0 ? -10 : 9;
                if (dx >= x0 && dx <= x0 + 1 && dz >= z0 && dz <= z0 + 1) {
                    if (dy == 4) {
                        return Piece.LIGHT;
                    }
                    return dy == 2 ? (sx < 0 ? Piece.GLASS_A : Piece.GLASS_B) : Piece.PILLAR;
                }
            }
        }
        return Piece.AIR;
    }

    /** Stepped cone under the floor, light strip on every step, a spire at the bottom. */
    private static Piece underside(int dx, int dy, int dz, double d) {
        if (dy == -2) {
            return d <= R + 1.5 ? Piece.BASE : Piece.AIR;
        }
        int step = -2 - dy;            // 1 at dy = -3
        double r = R - 3.0 * step + 2; // 19, 16, 13, ...
        if (r >= 2.5) {
            if (d > r + 0.5) {
                return Piece.AIR;
            }
            if (d > r - 0.5) {
                // The outer ring of each step is trim with a light every few blocks.
                int around = (int) Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 15.0);
                return Math.floorMod(around, 2) == 0 ? sideLight(dx) : Piece.TRIM;
            }
            return Piece.BASE;
        }
        // Spire under the cone.
        if (dx == 0 && dz == 0) {
            return dy == MIN_DY ? Piece.TIP : Piece.TRIM;
        }
        return Piece.AIR;
    }

    // ---------------------------------------------------------------- stands

    private static Piece stands(int dx, int dy, int dz, double d) {
        int top;
        if (d < 28.5) {
            top = 1;
        } else if (d < 30.5) {
            top = 2;
        } else if (d < 32.5) {
            top = 3;
        } else {
            top = 6; // back wall
        }
        if (dy == -2) {
            return Piece.TRIM;
        }
        if (dy < -2 || dy > top) {
            return Piece.AIR;
        }
        if (top == 6) {
            if (dy == 6) {
                int around = (int) Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 6.0);
                return Math.floorMod(around, 3) == 0 ? sideLight(dx) : Piece.TRIM;
            }
            return Piece.WALL;
        }
        return dy == top ? Piece.SEAT : Piece.BASE;
    }

    /**
     * Four 5x5 towers at the cardinal points of the stands. The east and west
     * ones carry a beacon on a 3x3 iron base, with stained glass above it.
     */
    private static Piece tower(int dx, int dy, int dz) {
        int[][] centres = {{-TOWER_AT, 0}, {TOWER_AT, 0}, {0, -TOWER_AT}, {0, TOWER_AT}};
        for (int i = 0; i < centres.length; i++) {
            int tx = dx - centres[i][0];
            int tz = dz - centres[i][1];
            if (Math.abs(tx) > 2 || Math.abs(tz) > 2) {
                continue;
            }
            boolean beacon = i < 2;
            boolean core = Math.abs(tx) <= 1 && Math.abs(tz) <= 1;
            boolean corner = Math.abs(tx) == 2 && Math.abs(tz) == 2;
            if (dy < -6 || dy > TOWER_TOP + 2) {
                return Piece.AIR;
            }
            if (dy == TOWER_TOP + 2) {
                return beacon && tx == 0 && tz == 0 ? sideGlass(centres[i][0]) : Piece.AIR;
            }
            if (dy == TOWER_TOP + 1) {
                if (tx == 0 && tz == 0) {
                    return beacon ? Piece.BEACON : Piece.LIGHT;
                }
                return corner ? Piece.TRIM : Piece.AIR;
            }
            if (dy == TOWER_TOP) {
                return core ? (beacon ? Piece.IRON : Piece.BASE) : Piece.TRIM;
            }
            if (dy == -6) {
                return Piece.TRIM;
            }
            if (corner) {
                return Piece.TRIM;
            }
            // A light slit up the face that looks at the arena.
            boolean inner = (centres[i][0] != 0 && tx == -Integer.signum(centres[i][0]) * 2 && tz == 0)
                    || (centres[i][1] != 0 && tz == -Integer.signum(centres[i][1]) * 2 && tx == 0);
            if (inner && dy >= 0 && dy % 2 == 0) {
                return centres[i][0] != 0 ? sideLight(centres[i][0]) : Piece.LIGHT;
            }
            return Piece.BASE;
        }
        return null;
    }
}
