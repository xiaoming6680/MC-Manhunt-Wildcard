package com.xiaoming.hunterwildcard.client.console;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 8×8 pixel icons of the console (one character per pixel, see {@link #PALETTE}) and the icon of every wildcard. */
public final class Icons {
    public static final int[] PALETTE = new int[128];

    static {
        PALETTE['c'] = 0xFF52EEDC;
        PALETTE['C'] = 0xFF2BA596;
        PALETTE['w'] = 0xFFEDEDED;
        PALETTE['b'] = 0xFF7A5230;
        PALETTE['g'] = 0xFFFFD83D;
        PALETTE['G'] = 0xFF3D8A2A;
        PALETTE['s'] = 0xFFB9B9B9;
        PALETTE['p'] = 0xFF15705F;
        PALETTE['P'] = 0xFF2FD3B4;
        PALETTE['k'] = 0xFF1E1E1E;
        PALETTE['m'] = 0xFFB0472E;
        PALETTE['y'] = 0xFFE0AE66;
        PALETTE['Y'] = 0xFF9B6B33;
        PALETTE['t'] = 0xFFE6C84A;
        PALETTE['e'] = 0xFF2FBF5B;
        PALETTE['n'] = 0xFF4A3F45;
        PALETTE['r'] = 0xFFC8283A;
        PALETTE['R'] = 0xFFFF5A5A;
        PALETTE['o'] = 0xFFFF9A2E;
        PALETTE['h'] = 0xFF4A3424;
        PALETTE['V'] = 0xFFE7B8FF;
        // Iron gear of the shop, and the liquids of its potions.
        PALETTE['i'] = 0xFFDADADA;
        PALETTE['I'] = 0xFF8E8E8E;
        PALETTE['a'] = 0xFF7CDFFF;
        PALETTE['A'] = 0xFF2F8FD6;
        PALETTE['v'] = 0xFFB4B4C8;
        // The shop's Cloak and Pick Wildcard.
        PALETTE['q'] = 0xFF8A4FD8;
        PALETTE['Q'] = 0xFF4B2A80;
    }

    public static final Map<String, String[]> ICONS = Map.ofEntries(
            Map.entry("sword", new String[]{"......cc", ".....cwc", "....cwc.", "b..cwc..", ".bcwc...", "..bc....", ".b.bb...", "b......."}),
            Map.entry("bow", new String[]{"...bbb..", "..b..s..", ".b...s..", ".b...s..", ".b...s..", ".b...s..", "..b..s..", "...bbb.."}),
            Map.entry("arrow", new String[]{".....sss", "......ss", ".....b.s", "....b...", "...b....", "..b.....", "ww......", "ww......"}),
            Map.entry("pearl", new String[]{"..pppp..", ".pPPPPp.", "pPPkkPPp", "pPkPPkPp", "pPkPPkPp", "pPPkkPPp", ".pPPPPp.", "..pppp.."}),
            Map.entry("apple", new String[]{"...b....", "....G...", ".gggggg.", "ggwggggg", "gggggggg", "gggggggg", ".gggggg.", "..gggg.."}),
            Map.entry("beef", new String[]{"........", "..mmmm..", ".mmyymm.", "mmyyyymm", "mmyyyymm", ".mmmmmm.", "..wm....", "..w....."}),
            Map.entry("bread", new String[]{"........", "........", "..YYYY..", ".YyyyyY.", "YyYyYyyY", "YyyyyyyY", ".YYYYYY.", "........"}),
            Map.entry("isword", new String[]{"......II", ".....IwI", "....IwI.", "b..IwI..", ".bIwI...", "..bI....", ".b.bb...", "b......."}),
            Map.entry("helmet", new String[]{"........", "..iiii..", ".iIIIIi.", "iI....Ii", "iI....Ii", "ii....ii", "........", "........"}),
            Map.entry("chest", new String[]{"ii....ii", "iIi..iIi", "iIIiiIIi", ".iIIIIi.", ".iIIIIi.", ".iIIIIi.", ".iIIIIi.", ".iiiiii."}),
            Map.entry("legs", new String[]{".iiiiii.", ".iIIIIi.", ".iI..Ii.", ".iI..Ii.", ".iI..Ii.", ".iI..Ii.", ".ii..ii.", "........"}),
            Map.entry("boots", new String[]{"........", "........", ".ii..ii.", ".iI..Ii.", ".iI..Ii.", "iII.iII.", "iii.iii.", "........"}),
            Map.entry("potion_speed", potion('a')),
            Map.entry("potion_invis", potion('v')),
            Map.entry("potion_chase", potion('A')),
            Map.entry("potion_fire", potion('o')),
            Map.entry("flare", new String[]{"..t...g.", "g..t.t..", "...gtg..", "..rRRr..", "..rRRr..", "..rRRr..", "..rRRr..", "..kkkk.."}),
            Map.entry("tracker", new String[]{"..ssss..", ".sppPps.", "spPPPRps", "sPPPRPPs", "sPPkPPPs", "spPPPPps", ".sppPps.", "..ssss.."}),
            Map.entry("decoy", new String[]{"c..RR..c", ".c.RR.c.", "c..ss..c", "...ss...", "...ss...", "..ssss..", ".sIIIIs.", ".kkkkkk."}),
            Map.entry("flash", new String[]{"...kk.t.", "..kssk.t", "..kkkkt.", ".kwwwwk.", ".kwiiwk.", ".kwwwwk.", ".kiiiik.", "..kkkk.."}),
            Map.entry("cloak", new String[]{"..qqqq..", ".qQkkQq.", ".qkkkkq.", ".qQkkQq.", "qqqqqqqq", "qQqqqqQq", "qQqqqqQq", "qqqqqqqq"}),
            Map.entry("evac", new String[]{"...aa...", "..aaaa..", ".aaaaaa.", "...aa...", "...aa...", ".AAaaAA.", "AAAAAAAA", ".AAAAAA."}),
            Map.entry("life", new String[]{".rr..rr.", "rRRrrRRr", "rRRwwRRr", "rRwwwwRr", ".rRwwRr.", "..rRRr..", "...rr...", "........"}),
            Map.entry("team_life", new String[]{".tt..tt.", "tggttggt", "tgggwggt", "tggwwwgt", ".tggwgt.", "..tggt..", "...tt...", "........"}),
            Map.entry("recall", new String[]{"..eeee..", ".e....e.", "e.r..r.e", "erRrrRre", "erRRRRre", "e.rRRr.e", ".e.rr.e.", "..eeee.."}),
            Map.entry("pulse", new String[]{"..cccc..", ".c....c.", "c..cc..c", "c.cRRc.c", "c.cRRc.c", "c..cc..c", ".c....c.", "..cccc.."}),
            Map.entry("slow", potion('v')),
            Map.entry("raid", new String[]{"...rr...", ".rrRRrr.", ".r.ww.r.", "rRwrrwRr", "rRwrrwRr", ".r.ww.r.", ".rrRRrr.", "...rr..."}),
            Map.entry("respawn", new String[]{"...ee...", "..eeee..", ".ee..ee.", "e..ee..e", "..eeee..", ".ee..ee.", "e......e", "........"}),
            Map.entry("pick_card", new String[]{".tttttt.", "tqqqqqqt", "tqqwwqqt", "tqwwwwqt", "tqqwwqqt", "tqwqqwqt", "tqqqqqqt", ".tttttt."}),
            Map.entry("gem", new String[]{"........", "..cccc..", ".cwCCCc.", "cwCCCCCc", ".cCCCCc.", "..cCCc..", "...cc...", "........"}),
            Map.entry("totem", new String[]{"..tttt..", ".tkttkt.", ".tttttt.", "e.tttt.e", "..tttt..", "..tttt..", "..t..t..", "..t..t.."}),
            Map.entry("axe", new String[]{"..nnn...", ".nnnnb..", ".nnnb...", "..nb....", "...b....", "....b...", ".....b..", "......b."}),
            Map.entry("heart", new String[]{".rr..rr.", "rRRrrRRr", "rRRRRRRr", "rRRRRRRr", ".rRRRRr.", "..rRRr..", "...rr...", "........"}),
            Map.entry("tnt", new String[]{"rrrrrrrr", "rRRrrRRr", "rrrrrrrr", "wwwwwwww", "wkwkkwkw", "wwwwwwww", "rrrrrrrr", "rRRrrRRr"}),
            Map.entry("xsword", new String[]{"c......c", ".c....c.", "..c..c..", "...cc...", "...cc...", "..b..b..", ".b....b.", "b......b"}),
            Map.entry("gsword", new String[]{"......tt", ".....tgt", "....tgt.", "b..tgt..", ".btgt...", "..bt....", ".b.bb...", "b......."}),
            Map.entry("compass", new String[]{"..ssss..", ".s....s.", "s..R...s", "s..Rk..s", "s...k..s", "s......s", ".s....s.", "..ssss.."}),
            Map.entry("pick", new String[]{"cccccc..", ".b...cc.", "..b...c.", "...b....", "....b...", ".....b..", "......b.", "........"}),
            Map.entry("block", new String[]{"GGGGGGGG", "GeGGeGGG", "bbbbbbbb", "bYbbbYbb", "bbbbbbbb", "bbYbbbbY", "bbbbbbbb", "bbbbbbbb"}),
            Map.entry("chestbox", new String[]{"YYYYYYYY", "YyyyyyyY", "YyyyyyyY", "YYYggYYY", "YyyggyyY", "YyyyyyyY", "YyyyyyyY", "YYYYYYYY"}),
            Map.entry("feather", new String[]{"......ww", ".....wsw", "....wsw.", "...wsw..", "..wsw...", ".wsw....", "ws......", "s......."}),
            Map.entry("wind", new String[]{"........", ".cccc...", "c....c..", "...cc.c.", ".cc...c.", "c...cc..", ".ccc....", "........"}),
            Map.entry("eye", new String[]{"........", "..wwww..", ".wwccww.", "wwckkcww", "wwckkcww", ".wwccww.", "..wwww..", "........"}),
            Map.entry("ice", new String[]{"cCCCCCCc", "CccCCcCC", "CCcCCCcC", "CCCccCCC", "CcCCcCCC", "CCcCCCcC", "cCCCCcCC", "cCCCCCCc"}),
            Map.entry("portal", new String[]{"nnnnnnnn", "nppppppn", "npPPPPpn", "npPkkPpn", "npPkkPpn", "npPPPPpn", "nppppppn", "nnnnnnnn"}),
            Map.entry("swap", new String[]{"...g....", "..gg....", ".ggggggg", "..gg....", "....rr..", "rrrrrrr.", "....rr..", "....r..."}),
            Map.entry("ybox", new String[]{"tttttttt", "tYYYYYYt", "tYttttYt", "tYtYYtYt", "tYtYYtYt", "tYttttYt", "tYYYYYYt", "tttttttt"}),
            Map.entry("dragon", new String[]{"n......n", "nn....nn", "nnnnnnnn", "nVnnnnVn", "nnnnnnnn", "nwnnnnwn", "nnkkkknn", ".nnnnnn."}),
            Map.entry("clock", new String[]{"..gggg..", ".gyyyyg.", "gyykyyyg", "gyykyyyg", "gyykkkyg", "gyyyyyyg", ".gyyyyg.", "..gggg.."}),
            Map.entry("skull", new String[]{".wwwwww.", "wwwwwwww", "wkkwwkkw", "wkkwwkkw", "wwwkkwww", ".wwwwww.", ".w.ww.w.", "........"}),
            Map.entry("bheart", new String[]{".rr..rr.", "rRRrkRRr", "rRRRkRRr", "rRRkRRRr", ".rRRkRr.", "..rkRr..", "...rr...", "........"}),
            Map.entry("flag", new String[]{"bRRRR...", "bRRRRR..", "bRRRR...", "b.......", "b.......", "b.......", "b.......", "bb......"}),
            Map.entry("tiny", new String[]{"........", "........", "...yy...", "...yy...", "..cccc..", "...cc...", "...cc...", "..c..c.."}),
            Map.entry("glow", new String[]{"...t....", "t..t..t.", ".t.t.t..", "..ttt...", "ttt.ttt.", "..ttt...", ".t.t.t..", "t..t..t."}),
            Map.entry("band", new String[]{"........", ".oo..oo.", "o..oo..o", "o......o", "o......o", "o..oo..o", ".oo..oo.", "........"}),
            Map.entry("chute", new String[]{".wwwwww.", "wwwwwwww", "s..ss..s", ".s.ss.s.", "..s..s..", "..YYYY..", "..YyyY..", "..YYYY.."}),
            Map.entry("sign", new String[]{"........", "YYYYYYY.", "YyyyyyyY", "YYYYYYY.", "...b....", "...b....", "...b....", "..bbb..."}),
            Map.entry("uparrow", new String[]{"...ee...", "..eeee..", ".eeeeee.", "eeeeeeee", "...ee...", "...ee...", "...ee...", "...ee..."}),
            Map.entry("hourglass", new String[]{"tttttttt", ".tYYYYt.", "..tYYt..", "...tt...", "...tt...", "..tYYt..", ".tYYYYt.", "tttttttt"}),
            Map.entry("ore", new String[]{"nnnnnnnn", "ngnnnncn", "nggnnccn", "nnnnnnnn", "nnonnggn", "noonnngn", "nnnccnnn", "nnnnnnnn"}),
            Map.entry("dice", new String[]{".wwwwww.", "wkwwwwkw", "wwwwwwww", "wwwkkwww", "wwwkkwww", "wwwwwwww", "wkwwwwkw", ".wwwwww."})
    );

    /** 7×6 heart used for lives (one colour, '#' on). */
    public static final String[] HEART = {".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."};

    private static final Map<String, String> WILDCARD_ICONS = Map.ofEntries(
            Map.entry("blood_rage", "heart"), Map.entry("weapon_overheat", "axe"), Map.entry("stay_away", "gsword"),
            Map.entry("duel", "xsword"), Map.entry("flash", "feather"), Map.entry("shadow_step", "pearl"),
            Map.entry("space_shift", "swap"), Map.entry("portal", "portal"), Map.entry("pearl_frenzy", "pearl"),
            Map.entry("wind_charge_brawl", "wind"), Map.entry("hunger_chase", "bread"), Map.entry("still_glow", "glow"),
            Map.entry("sneak_freeze", "ice"), Map.entry("hunter_radar", "compass"), Map.entry("who_are_you", "eye"),
            Map.entry("tiny_players", "tiny"), Map.entry("world_tilt", "swap"), Map.entry("supply_drop", "chestbox"),
            Map.entry("drop_bomb", "tnt"), Map.entry("chain_mining", "pick"), Map.entry("block_decay", "block"),
            Map.entry("backrooms", "ybox"), Map.entry("rubber_band", "band"), Map.entry("airdrop", "chute"),
            Map.entry("signpost", "sign"), Map.entry("loaner_gear", "chest"), Map.entry("safety_net", "totem"),
            Map.entry("underdog", "uparrow"), Map.entry("deadline", "hourglass"), Map.entry("harvest", "ore"));

    private Icons() {
    }

    /** A potion bottle with {@code liquid} as the colour of its content. */
    private static String[] potion(char liquid) {
        String l = String.valueOf(liquid);
        return new String[]{"...bb...", "...ss...", "..s..s..", ".sLLLLs.".replace("L", l), "sLwLLLLs".replace("L", l),
                "sLLLLLLs".replace("L", l), "sLLLLLLs".replace("L", l), ".ssssss."};
    }

    public static void draw(GuiGraphicsExtractor g, String icon, int x, int y, int u) {
        String[] rows = ICONS.get(icon);
        if (rows != null) {
            Ui.bitmap(g, rows, x, y, PALETTE, u);
        }
    }

    public static String forWildcard(String id) {
        return WILDCARD_ICONS.getOrDefault(id, "ybox");
    }

    /** One-colour heart for lives; {@code color} fills it. */
    public static void heart(GuiGraphicsExtractor g, int x, int y, int color) {
        int[] palette = new int[128];
        palette['#'] = color;
        Ui.bitmap(g, HEART, x, y, palette, 1);
    }
}
