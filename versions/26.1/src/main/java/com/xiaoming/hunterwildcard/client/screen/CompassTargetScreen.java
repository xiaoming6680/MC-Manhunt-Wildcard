package com.xiaoming.hunterwildcard.client.screen;

import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.Icons;
import com.xiaoming.hunterwildcard.client.console.Sfx;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.CompassMenuPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.CompassSelectPayload;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.CompassTargetEntry;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Tracking target picker, drawn as a radar: the hunter in the centre, runners as blips placed by their direction
 * relative to the view and their distance (600 blocks to the edge; runners in another dimension sit on the rim),
 * and a list on the right with "nearest runner" first.
 *
 * <p>Motion: the range rings appear one after another with a one-frame white flash; a three-line sweep turns once
 * every 2.4 s and pings each blip it passes; choosing a target closes a lock frame on it in three steps and draws a
 * dotted line to it, and the current target's name pops in the header.</p>
 */
public class CompassTargetScreen extends Screen {
    private static final int RADAR_MAX = 600;
    private static final UUID NEAREST = new UUID(0L, 0L);

    private record Hit(int x1, int y1, int x2, int y2, UUID target) {
    }

    private record Blip(int x, int y, double rel, boolean far) {
    }

    private final CompassMenuPayload payload;
    private final List<Hit> hits = new ArrayList<>();
    private final Map<UUID, Long> pings = new HashMap<>();
    private UUID selected;
    private long selectedAt = -100_000L;
    private long openedAt;
    private UUID hovered;

    private CompassTargetScreen(CompassMenuPayload payload) {
        super(Component.translatable(HunterWildcardText.key("screen.compass.title")));
        this.payload = payload;
        selected = NEAREST;
        if (!payload.nearestSelected()) {
            for (CompassTargetEntry entry : payload.entries()) {
                if (entry.selected()) {
                    selected = entry.playerId();
                }
            }
        }
    }

    public static void open(CompassMenuPayload payload) {
        Minecraft.getInstance().setScreen(new CompassTargetScreen(payload));
    }

    @Override
    protected void init() {
        openedAt = Ui.now();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String tr(String key, Object... args) {
        return ConsoleScreen.tr(key, args);
    }

    private static String name(CompassTargetEntry entry) {
        return HunterWildcardText.fromSpec(entry.nameSpec()).getString();
    }

    private static String dimensionName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String key = "hunterwildcard.console.dimension." + path;
        return net.minecraft.locale.Language.getInstance().has(key) ? net.minecraft.client.resources.language.I18n.get(key) : path;
    }

    /** The entry the lock frame sits on: the chosen runner, or for "nearest" the closest one in this dimension. */
    private CompassTargetEntry lockedEntry() {
        CompassTargetEntry best = null;
        for (CompassTargetEntry entry : payload.entries()) {
            if (selected.equals(entry.playerId())) {
                return entry;
            }
            if (NEAREST.equals(selected) && entry.sameDimension() && (best == null || entry.distance() < best.distance())) {
                best = entry;
            }
        }
        return best;
    }

    private void select(UUID target) {
        if (target.equals(selected)) {
            return;
        }
        selected = target;
        selectedAt = Ui.now();
        Sfx.play(Sfx.CONFIRM, 0.6F);
        if (ClientPlayNetworking.canSend(com.xiaoming.hunterwildcard.network.HunterWildcardPackets.C2S_COMPASS_SELECT)) {
            ClientPlayNetworking.send(NEAREST.equals(target) ? CompassSelectPayload.trackNearest() : CompassSelectPayload.track(target));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, Ui.alpha(Ui.INK, 0.84F));
        Ui.scanlines(g, 0, 0, width, height, 0x06FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        Ui.fade = 1.0F;
        Font font = this.font;
        long t = Ui.now() - openedAt;
        int cw = Math.min(width - 32, 400);
        int x0 = (width - cw) / 2;
        Ui.spaced(g, font, "COMPASS TARGET", x0, 12, Ui.DIM, 1);
        String title = tr("console.target.title");
        if (Ui.first(t, 3)) {
            Ui.big(g, font, title, x0 - 3, 23, 2, Ui.RUN, false);
        }
        Ui.big(g, font, title, x0, 23, 2, Ui.PAPER, true);
        header(g, x0, cw);
        Ui.fill(g, x0, 44, x0 + Math.round(cw * Ui.steps(t, 1, 0.3F, 0.7F, 1.0F)), 45, Ui.alpha(Ui.PAPER, 0.12F));
        int top = 50;
        int bottom = height - 20;
        int r = Math.max(36, Math.min(72, (bottom - top) / 2 - 6));
        int cx = x0 + r + 4;
        int cy = top + (bottom - top) / 2;
        hovered = null;
        radar(g, cx, cy, r, mouseX, mouseY);
        list(g, cx + r + 14, x0 + cw, top, mouseX, mouseY);
        Ui.textFit(g, font, tr("console.target.footer"), x0, height - 13, cw, Ui.MUTED, false);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void header(GuiGraphicsExtractor g, int x0, int cw) {
        Font font = this.font;
        CompassTargetEntry locked = NEAREST.equals(selected) ? null : lockedEntry();
        String current = locked == null ? tr("console.target.nearest_short") : name(locked);
        current = Ui.fit(font, current, cw / 2 / 2);
        float k = Ui.pop(Ui.now() - selectedAt, new float[]{1.2F, 1.06F, 1.0F});
        String label = tr("console.target.current");
        Ui.text(g, font, label, x0 + cw - font.width(current) * 2 - 6 - font.width(label), 30, Ui.MUTED, false);
        g.pose().pushMatrix();
        g.pose().translate(x0 + cw - font.width(current), 31);
        g.pose().scale(k, k);
        Ui.big(g, font, current, -font.width(current), -8, 2, Ui.first(Ui.now() - selectedAt) ? Ui.PAPER : Ui.RUN, true);
        g.pose().popMatrix();
    }

    private Map<UUID, Blip> radar(GuiGraphicsExtractor g, int cx, int cy, int r, int mouseX, int mouseY) {
        Font font = this.font;
        for (int dy = -r; dy <= r; dy++) {
            int h = (int) Math.floor(Math.sqrt((double) r * r - dy * dy));
            Ui.fill(g, cx - h, cy + dy, cx + h + 1, cy + dy + 1, 0xE0101A16);
        }
        float[] rings = {1 / 3F, 2 / 3F, 1F};
        for (int i = 0; i < rings.length; i++) {
            long at = openedAt + (long) ((3 + i * 3) * Ui.FRAME_MS);
            if (Ui.now() < at && !Ui.reduce()) {
                continue;
            }
            int color = Ui.first(Ui.now() - at) ? Ui.PAPER : Ui.alpha(Ui.RUN, i == 2 ? 0.55F : 0.28F);
            int rr = Math.round(r * rings[i]);
            int step = i == 2 ? 3 : 6;
            for (int a = 0; a < 360; a += step) {
                double rad = Math.toRadians(a);
                int x = (int) Math.round(cx + Math.sin(rad) * rr);
                int y = (int) Math.round(cy - Math.cos(rad) * rr);
                Ui.fill(g, x, y, x + 1, y + 1, color);
            }
            if (i < 2) {
                Ui.text(g, font, String.valueOf(Math.round(RADAR_MAX * rings[i])), cx + 2, cy - rr + 1, Ui.DIM, false);
            }
        }
        Ui.fill(g, cx - r, cy, cx + r + 1, cy + 1, Ui.alpha(Ui.PAPER, 0.06F));
        Ui.fill(g, cx, cy - r, cx + 1, cy + r + 1, Ui.alpha(Ui.PAPER, 0.06F));
        Ui.textCentered(g, font, tr("console.target.ahead"), cx, cy - r - 10, Ui.MUTED, false);
        Ui.text(g, font, tr("console.target.blocks"), cx + 4 + font.width(String.valueOf(RADAR_MAX / 3)), cy - Math.round(r / 3F) + 1, Ui.DIM, false);
        double sweep = Ui.reduce() ? 0 : (Ui.now() / 2400.0 * 360) % 360;
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(sweep - k * 5);
            for (int d = 4; d < r; d += 2) {
                int x = (int) Math.round(cx + Math.sin(a) * d);
                int y = (int) Math.round(cy - Math.cos(a) * d);
                Ui.fill(g, x, y, x + 1, y + 1, Ui.alpha(Ui.LIME, 0.7F - k * 0.25F));
            }
        }
        var player = Minecraft.getInstance().player;
        Ui.face(g, player == null ? "" : player.getName().getString(), cx - 4, cy - 4, 1);
        float yaw = player == null ? 0 : player.getYRot();
        Map<UUID, Blip> blips = new HashMap<>();
        CompassTargetEntry locked = lockedEntry();
        for (CompassTargetEntry entry : payload.entries()) {
            boolean far = !entry.sameDimension();
            double bearing = Math.toDegrees(Math.atan2(-entry.dx(), entry.dz()));
            double rel = Math.toRadians(far ? 180 : bearing - yaw);
            double dist = far ? r - 2 : Math.min(r - 6, entry.distance() / (double) RADAR_MAX * r);
            Blip b = new Blip((int) Math.round(cx + Math.sin(rel) * dist), (int) Math.round(cy - Math.cos(rel) * dist), rel, far);
            blips.put(entry.playerId(), b);
            double deg = (Math.toDegrees(rel) % 360 + 360) % 360;
            double diff = ((sweep - deg) % 360 + 360) % 360;
            Long ping = pings.get(entry.playerId());
            if (diff < 10 && (ping == null || Ui.now() - ping > 600)) {
                pings.put(entry.playerId(), Ui.now());
                ping = Ui.now();
            }
            long pd = ping == null ? 100_000L : Ui.now() - ping;
            if (pd < 5 * Ui.FRAME_MS && !Ui.reduce()) {
                int k = (int) (pd / Ui.FRAME_MS);
                int gq = 3 + k * 2;
                Ui.frame(g, b.x() - gq, b.y() - gq, gq * 2 + 1, gq * 2 + 1, Ui.alpha(Ui.RUN, 0.8F - k * 0.15F));
            }
            boolean fresh = pd < Ui.FRAME_MS;
            Ui.diamond(g, b.x(), b.y(), fresh ? 3 : 2, fresh ? Ui.PAPER : Ui.RUN);
            int off = entry == locked ? 9 : 5;
            String label = far ? tr("console.target.far_label", name(entry), dimensionName(entry.dimension())) : name(entry);
            int lx = b.x() + off + font.width(label) > cx + r + 30 ? b.x() - off - font.width(label) : b.x() + off;
            Ui.fill(g, lx - 1, b.y() - 4, lx + font.width(label) + 1, b.y() + 5, Ui.alpha(Ui.INK, 0.7F));
            Ui.text(g, font, label, lx, b.y() - 3, far ? Ui.MUTED : Ui.PAPER, false);
            if (Ui.inside(mouseX, mouseY, b.x() - 6, b.y() - 6, 13, 13)) {
                hovered = entry.playerId();
            }
            hits.add(new Hit(b.x() - 6, b.y() - 6, b.x() + 7, b.y() + 7, entry.playerId()));
        }
        if (locked != null) {
            Blip sp = blips.get(locked.playerId());
            long d = Ui.now() - selectedAt;
            int gq = Math.round(Ui.reduce() ? 5 : Ui.steps(d, 1, 14, 9, 6, 5));
            int color = Ui.first(d) ? Ui.PAPER : Ui.LIME;
            for (int[] s : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
                int ex = sp.x() + s[0] * gq;
                int ey = sp.y() + s[1] * gq;
                Ui.fill(g, Math.min(ex, ex - s[0] * 3), ey, Math.max(ex, ex - s[0] * 3) + 1, ey + 1, color);
                Ui.fill(g, ex, Math.min(ey, ey - s[1] * 3), ex + 1, Math.max(ey, ey - s[1] * 3) + 1, color);
            }
            double len = Math.hypot(sp.x() - cx, sp.y() - cy);
            for (int i = 6; i < 200 && i < len; i += 3) {
                double p = i / len;
                int x = (int) Math.round(cx + (sp.x() - cx) * p);
                int y = (int) Math.round(cy + (sp.y() - cy) * p);
                Ui.fill(g, x, y, x + 1, y + 1, Ui.alpha(Ui.LIME, 0.45F));
            }
        }
        if (hovered != null) {
            for (CompassTargetEntry entry : payload.entries()) {
                if (entry.playerId().equals(hovered)) {
                    tooltip(g, List.of(name(entry), entry.sameDimension() ? tr("console.target.distance", entry.distance())
                            : tr("console.target.elsewhere", dimensionName(entry.dimension()))), mouseX + 8, mouseY + 10);
                }
            }
        }
        return blips;
    }

    private void list(GuiGraphicsExtractor g, int lx0, int right, int top, int mouseX, int mouseY) {
        Font font = this.font;
        int lw = right - lx0;
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{NEAREST, tr("console.target.nearest"), tr("console.target.nearest_note"), null});
        for (CompassTargetEntry entry : payload.entries()) {
            String sub = entry.sameDimension()
                    ? tr("console.target.row", entry.distance(), dimensionName(entry.dimension()))
                    : tr("console.target.elsewhere", dimensionName(entry.dimension()));
            rows.add(new Object[]{entry.playerId(), name(entry), sub, entry});
        }
        int maxRows = Math.max(1, (height - 20 - top) / 30);
        for (int i = 0; i < Math.min(rows.size(), maxRows); i++) {
            long at = openedAt + (long) ((4 + i * 2) * Ui.FRAME_MS);
            if (Ui.now() < at && !Ui.reduce()) {
                continue;
            }
            Object[] row = rows.get(i);
            UUID id = (UUID) row[0];
            int y = top + i * 30;
            boolean sel = id.equals(selected);
            boolean hover = Ui.inside(mouseX, mouseY, lx0, y, lw, 26) || id.equals(hovered);
            boolean flash = sel && Ui.first(Ui.now() - selectedAt);
            int dx = Ui.reduce() ? 0 : Math.round(16 * (1 - Ui.remain(Ui.now() - at, 0.62)));
            Ui.plate(g, lx0 + dx, y, lw, 26, flash ? Ui.PAPER : sel ? Ui.LIME : hover ? Ui.PANEL2 : Ui.PANEL, 3);
            if (!sel) {
                Ui.fill(g, lx0 + dx, y + 3, lx0 + dx + 2, y + 23, Ui.RUN);
            }
            Ui.fill(g, lx0 + dx + 5, y + 4, lx0 + dx + 23, y + 22, sel ? Ui.INK : 0xFF24242C);
            if (row[3] != null) {
                Ui.face(g, (String) row[1], lx0 + dx + 6, y + 5, 2);
            } else {
                Icons.draw(g, "compass", lx0 + dx + 6, y + 5, 2);
            }
            Ui.text(g, font, Ui.fit(font, (String) row[1], lw - 34), lx0 + dx + 28, y + 4, sel || flash ? Ui.INK : Ui.PAPER, !(sel || flash));
            Ui.text(g, font, Ui.fit(font, (String) row[2], lw - 34), lx0 + dx + 28, y + 15, sel ? Ui.alpha(Ui.INK, 0.7F) : Ui.MUTED, false);
            hits.add(new Hit(lx0, y, lx0 + lw, y + 26, id));
        }
        if (rows.size() > maxRows) {
            Ui.text(g, font, tr("console.match.more", rows.size() - maxRows), lx0, top + maxRows * 30, Ui.DIM, false);
        }
    }

    private void tooltip(GuiGraphicsExtractor g, List<String> lines, int x, int y) {
        int w = 0;
        for (String line : lines) {
            w = Math.max(w, font.width(line));
        }
        w += 12;
        int h = lines.size() * 10 + 6;
        x = Math.min(x, width - w - 4);
        y = Math.min(y, height - h - 4);
        Ui.plate(g, x, y, w, h, Ui.alpha(Ui.INK, 0.96F), 2);
        Ui.fill(g, x, y + 2, x + 2, y + h - 2, Ui.LIME);
        for (int i = 0; i < lines.size(); i++) {
            Ui.text(g, font, lines.get(i), x + 7, y + 3 + i * 10, Ui.PAPER, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (click.x() >= h.x1() && click.x() < h.x2() && click.y() >= h.y1() && click.y() < h.y2()) {
                    select(h.target());
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }
}
