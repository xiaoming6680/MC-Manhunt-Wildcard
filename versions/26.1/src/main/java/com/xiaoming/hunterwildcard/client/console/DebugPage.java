package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.Track;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 05 Debug: shown only to operators who ran {@code /hw debug true}. A bar splits it into five categories:
 *
 * <ul>
 * <li>Wildcards: stops the running wildcard and starts any single wildcard on the operator, grouped by the side it
 * favours, and the duel, which needs a hunter and a runner in the field. The server checks permission and the debug switch again for every request.</li>
 * <li>Screen effects, HUD, world effects: previews of the effects ({@link DebugPreviews}), played on this client only.
 * Pressing one closes the console so the effect is seen in full; the console opens on this page again.</li>
 * <li>Sounds: every sound of the mod, played with the console open, and a button that stops them.</li>
 * </ul>
 */
final class DebugPage {
    private static final int CELL_H = 14;
    private static final int GAP = 4;
    private static final int GROUP_H = 16;
    private static final int PREVIEW_BTN_W = 104;
    private static final int SEGMENT_MAX_W = 84;
    private static final String CATEGORY_MARK = "debug:category";

    /** The category shown, kept across consoles so the page reopens where it was left. */
    private static String category = DebugPreviews.CATEGORIES.getFirst();

    private final ConsoleScreen c;

    /** One block of the scrolling list: a group heading, a row of buttons or a preview with its description. */
    private record Item(int h, Consumer<int[]> draw) {
    }

    DebugPage(ConsoleScreen c) {
        this.c = c;
    }

    /** Whether the page should be offered: the server reports this player as a manager with the debug switch on. */
    static boolean available() {
        HunterWildcardPackets.SyncConfigPayload s = ClientGameStatus.latest();
        return s != null && s.canManage() && s.debugPageEnabled();
    }

    /** The category the page shows (for the tests). */
    static String category() {
        return category;
    }

    void render(GuiGraphicsExtractor g) {
        Font font = c.font();
        c.pageHeader(g, "05", ConsoleScreen.tr("console.tab.debug"), "DEBUG", ConsoleScreen.tr("console.debug.op_only"), Ui.MAG);
        int x0 = c.cx0();
        int cw = c.cw();
        int y = 31;
        ConsoleScreen.Enter e1 = c.enter(1);
        List<String> intro = Ui.wrap(font, ConsoleScreen.tr("console.debug.intro"), cw - 4, 2);
        if (e1.vis()) {
            for (int i = 0; i < intro.size(); i++) {
                Ui.text(g, font, intro.get(i), x0 + e1.dx(), y + i * 10, Ui.MUTED, false);
            }
        }
        y += intro.size() * 10 + 4;
        ConsoleScreen.Enter e2 = c.enter(2);
        if (e2.vis()) {
            categoryBar(g, x0 + e2.dx(), y, cw);
        }
        y += CELL_H + 6;
        boolean testable = testable();
        List<String> hint = Ui.wrap(font, ConsoleScreen.tr("console.debug.hint." + category), cw - 4, 2);
        ConsoleScreen.Enter e3 = c.enter(3);
        if (e3.vis()) {
            int color = category.equals("wild") && !testable ? Ui.MAG : Ui.DIM;
            for (int i = 0; i < hint.size(); i++) {
                Ui.text(g, font, hint.get(i), x0 + e3.dx(), y + i * 10, color, false);
            }
        }
        y += hint.size() * 10 + 6;
        List<Item> items = switch (category) {
            case "wild" -> wildItems(cw, testable);
            case "sound" -> soundItems(cw);
            default -> previewItems(cw);
        };
        // Ends where the other pages end, above the footer with the ESC and TAB hints.
        list(g, x0, y, cw, c.gh() - 32, items);
    }

    // ---------------------------------------------------------------- category bar

    /** The categories as one segmented bar; the chosen one is lime, inverted for its first frame. */
    private void categoryBar(GuiGraphicsExtractor g, int x0, int y, int cw) {
        Font font = c.font();
        List<String> cats = DebugPreviews.CATEGORIES;
        int sw = Math.min(SEGMENT_MAX_W, cw / cats.size());
        boolean inv = Ui.first(c.since(c.markT(CATEGORY_MARK)));
        for (int i = 0; i < cats.size(); i++) {
            String cat = cats.get(i);
            int bx = x0 + i * sw;
            boolean on = cat.equals(category);
            boolean hov = !on && c.mouseIn(bx, y, bx + sw - 1, y + CELL_H);
            int plate = on ? (inv ? Ui.PAPER : c.acc(Ui.LIME)) : hov ? Ui.HOVER : Ui.PANEL2;
            Ui.plate(g, bx, y, sw - 1, CELL_H, plate, i == 0 ? 2 : 0);
            Ui.textCentered(g, font, Ui.fit(font, ConsoleScreen.tr("console.debug.cat." + cat), sw - 6), bx + (sw - 1) / 2,
                    y + (CELL_H - 8) / 2, on ? Ui.INK : Ui.PAPER, false);
            c.hit("debug:cat:" + cat, bx, y, bx + sw - 1, y + CELL_H, () -> {
                if (!category.equals(cat)) {
                    category = cat;
                    c.mark(CATEGORY_MARK);
                    Sfx.play(Sfx.CLICK, 0.5F);
                }
            });
        }
    }

    // ---------------------------------------------------------------- scrolling list

    private void list(GuiGraphicsExtractor g, int x0, int y0, int cw, int y1, List<Item> items) {
        int total = items.stream().mapToInt(Item::h).sum();
        int max = Math.max(0, total - (y1 - y0));
        int off = c.scroll("debug:" + category, x0, y0, x0 + cw, y1, max);
        c.clip(x0 - 2, y0, x0 + cw, y1);
        int y = y0 - off;
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            if (y + item.h() > y0 && y < y1) {
                int dx = slide(i);
                if (dx >= 0) {
                    item.draw().accept(new int[] {x0 + dx, y});
                }
            }
            y += item.h();
        }
        c.unclip();
        c.scrollbar(g, x0 + cw - 3, y0, y1, total, off, max);
    }

    /** Horizontal offset of list block {@code i}: in with the page, and again from the right after a category change. */
    private int slide(int i) {
        int n = Math.min(i, 8);
        ConsoleScreen.Enter e = c.enter(4 + n);
        if (!e.vis()) {
            return -1;
        }
        long d = c.since(c.markT(CATEGORY_MARK)) - (long) (n * Ui.FRAME_MS);
        if (d < 0 && !Ui.reduce()) {
            return -1;
        }
        return e.dx() + Math.round(16 * (1 - Ui.remain(d)));
    }

    private Item group(String label, int count) {
        return new Item(GROUP_H, p -> {
            GuiGraphicsExtractor g = c.g();
            Font font = c.font();
            String text = count >= 0 ? label + "  " + count : label;
            Ui.text(g, font, text, p[0], p[1] + 3, Ui.MUTED, false);
            Ui.fill(g, p[0] + font.width(text) + 6, p[1] + 7, p[0] + c.cw() - 6, p[1] + 8, Ui.alpha(Ui.PAPER, 0.08F));
        });
    }

    /** Buttons in rows of equal cells; {@code cell} draws the button of one entry at x, y with the cell width. */
    private void rows(List<Item> items, int cw, int count, CellDrawer cell) {
        int cols = Math.max(2, Math.min(5, (cw + GAP) / (96 + GAP)));
        int cellW = (cw - 8 - GAP * (cols - 1)) / cols;
        for (int start = 0; start < count; start += cols) {
            int from = start;
            items.add(new Item(CELL_H + GAP, p -> {
                for (int i = from; i < Math.min(count, from + cols); i++) {
                    cell.draw(i, p[0] + (i - from) * (cellW + GAP), p[1], cellW);
                }
            }));
        }
    }

    private interface CellDrawer {
        void draw(int index, int x, int y, int w);
    }

    // ---------------------------------------------------------------- wildcards

    private static boolean testable() {
        HunterWildcardPackets.SyncConfigPayload s = ClientGameStatus.latest();
        GameState state = s == null ? GameState.WAITING : s.gameState();
        return state != GameState.PREPARING && state != GameState.ENDING;
    }

    /**
     * The running wildcard with the stop button, then every wildcard grouped by the side it favours. The duel belongs to
     * neither deck and favours neither side; a round starts it only for a stalemate, so the neutral group carries it.
     */
    private List<Item> wildItems(int cw, boolean testable) {
        List<Item> items = new ArrayList<>();
        items.add(new Item(CELL_H + 8, p -> {
            HunterWildcardPackets.SyncConfigPayload s = ClientGameStatus.latest();
            boolean running = s != null && s.activeWildcardRunning();
            String active = running && s.activeWildcard() != null && !s.activeWildcard().isEmpty()
                    ? name(s.activeWildcard()) : ConsoleScreen.tr("console.debug.none_active");
            String stop = ConsoleScreen.tr("console.debug.stop_wildcard");
            int bw = Math.max(84, c.font().width(stop) + 16);
            Ui.textFit(c.g(), c.font(), ConsoleScreen.tr("console.debug.active", active), p[0], p[1] + 3, cw - bw - 16, Ui.PAPER, false);
            c.btn(c.g(), "debug:stopWildcard", p[0] + cw - 8 - bw, p[1], bw, CELL_H, stop, false, !running, false, Ui.MAG,
                    () -> c.send(new HunterWildcardPackets.DebugActionPayload(HunterWildcardPackets.DebugAction.STOP_WILDCARD)));
        }));
        for (String lean : new String[] {"hunter", "neutral", "runner"}) {
            List<String> ids = new ArrayList<>(WildcardCatalog.CARDS.stream().filter(card -> leanId(card).equals(lean))
                    .map(Card::id).toList());
            if (lean.equals("neutral")) {
                ids.add(WildcardIds.DUEL);
            }
            if (ids.isEmpty()) {
                continue;
            }
            items.add(group(ConsoleScreen.tr("console.wild.lean." + lean), ids.size()));
            int color = lean.equals("hunter") ? Ui.HUNT : lean.equals("runner") ? Ui.RUN : Ui.MUTED;
            rows(items, cw, ids.size(), (i, x, y, w) -> {
                String id = ids.get(i);
                c.btn(c.g(), "debug:test:" + id, x, y, w, CELL_H, Ui.fit(c.font(), name(id), w - 10),
                        ClientGameStatus.isWildcardActive(id), !testable, false, color,
                        () -> c.send(new HunterWildcardPackets.TestWildcardPayload(id)));
            });
        }
        return items;
    }

    private static String leanId(Card card) {
        return switch (card.lean()) {
            case HUNTER -> "hunter";
            case RUNNER -> "runner";
            default -> "neutral";
        };
    }

    private static String name(String id) {
        return HunterWildcardText.wildcardName(id).getString();
    }

    // ---------------------------------------------------------------- previews

    /** The previews of the category, each a button with its description beside it, in their groups. */
    private List<Item> previewItems(int cw) {
        Font font = c.font();
        List<Item> items = new ArrayList<>();
        String lastGroup = null;
        int descX = PREVIEW_BTN_W + 10;
        for (DebugPreviews.Preview preview : DebugPreviews.of(category)) {
            if (!preview.group().isEmpty() && !preview.group().equals(lastGroup)) {
                items.add(group(ConsoleScreen.tr("console.debug.group." + preview.group()), -1));
            }
            lastGroup = preview.group();
            String key = "console.debug.fx." + preview.id();
            List<String> desc = Ui.wrap(font, ConsoleScreen.tr(key + ".desc"), cw - descX - 8, 5);
            int h = Math.max(CELL_H, desc.size() * 10 - 1) + 6;
            items.add(new Item(h, p -> {
                boolean ready = preview.ready().getAsBoolean();
                c.btn(c.g(), "debug:fx:" + preview.id(), p[0], p[1], PREVIEW_BTN_W, CELL_H,
                        Ui.fit(font, ConsoleScreen.tr(key), PREVIEW_BTN_W - 10), false, !ready, false, Ui.LIME, () -> {
                            // Closed first, so the effect plays on a clear screen; the console opens here again.
                            Minecraft.getInstance().setScreen(null);
                            DebugPreviews.play(preview.id());
                        });
                for (int i = 0; i < desc.size(); i++) {
                    Ui.text(c.g(), font, desc.get(i), p[0] + descX, p[1] + 3 + i * 10, ready ? Ui.MUTED : Ui.DIM, false);
                }
            }));
        }
        return items;
    }

    // ---------------------------------------------------------------- sounds

    private List<Item> soundItems(int cw) {
        List<Item> items = new ArrayList<>();
        items.add(new Item(CELL_H + 8, p -> {
            String stop = ConsoleScreen.tr("console.debug.stop_sounds");
            int bw = Math.max(84, c.font().width(stop) + 16);
            c.btn(c.g(), "debug:stopSounds", p[0] + cw - 8 - bw, p[1], bw, CELL_H, stop, false, false, false, Ui.MAG,
                    DebugPreviews::stopSounds);
            String stopMusic = ConsoleScreen.tr("console.debug.stop_music");
            int mw = Math.max(84, c.font().width(stopMusic) + 16);
            c.btn(c.g(), "debug:stopMusic", p[0] + cw - 8 - bw - GAP - mw, p[1], mw, CELL_H, stopMusic, false,
                    !MusicDirector.available(), false, Ui.MAG, MusicDirector::silence);
        }));
        soundGroup(items, cw, "ui", DebugPreviews.UI_SOUNDS);
        soundGroup(items, cw, "world", DebugPreviews.WORLD_SOUNDS);
        soundGroup(items, cw, "ambient", DebugPreviews.AMBIENT_SOUNDS);
        musicGroup(items, cw);
        return items;
    }

    /** The mod's music, each track on its own; builds without the music say so and keep the buttons off. */
    private void musicGroup(List<Item> items, int cw) {
        Track[] tracks = Track.values();
        boolean available = MusicDirector.available();
        items.add(group(ConsoleScreen.tr("console.debug.sounds.music"), tracks.length));
        if (!available) {
            items.add(new Item(CELL_H, p -> Ui.textFit(c.g(), c.font(), ConsoleScreen.tr("console.debug.music.missing"),
                    p[0], p[1] + 3, cw - 8, Ui.DIM, false)));
        }
        rows(items, cw, tracks.length, (i, x, y, w) -> {
            Track track = tracks[i];
            c.btn(c.g(), "debug:music:" + track.key(), x, y, w, CELL_H,
                    Ui.fit(c.font(), ConsoleScreen.tr("console.debug.music." + track.key()), w - 10), false, !available,
                    false, 0, () -> MusicDirector.preview(track));
        });
    }

    private void soundGroup(List<Item> items, int cw, String group, List<String> sounds) {
        items.add(group(ConsoleScreen.tr("console.debug.sounds." + group), sounds.size()));
        rows(items, cw, sounds.size(), (i, x, y, w) -> {
            String id = sounds.get(i);
            c.btn(c.g(), "debug:sound:" + id, x, y, w, CELL_H, Ui.fit(c.font(), id, w - 10), false, false,
                    false, 0, () -> DebugPreviews.playSound(id));
        });
    }
}
