package com.xiaoming.hunterwildcard.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Supply drops on the client: a gold beam over every announced or unopened drop, and a HUD card for the nearest one
 * with its direction, distance, state and the high-value items already rolled for the chest.
 *
 * <p>The beams use the vanilla beacon geometry and nothing is placed in the world. Beyond the usual view distance a
 * beam is moved closer along the same line of sight and scaled with it, so it keeps its direction and apparent size at
 * any range; its width grows with distance so it never disappears.</p>
 */
public final class SupplyDropsClient {
    private static final int BEAM_COLOR = 0xFFFFC832;
    private static final int GOLD = 0xFFFFC832;
    private static final int INK = 0xD00A0A10;
    private static final int PAPER = 0xFFEDEBE4;
    private static final int MUTED = 0xFF9A98A2;
    private static final int HEIGHT = 1024;
    /** Side of the direction socket at the card's left. */
    private static final int SOCKET = 26;
    private static final double FAR = 160.0;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static String dimension = "";
    private static List<HunterWildcardPackets.SupplyDrop> drops = List.of();
    /** The drop the card shows and when it took the card, for the entrance. */
    private static BlockPos cardPos;
    private static long cardAt;

    private SupplyDropsClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_SUPPLY_DROPS, (payload, context) ->
                context.client().execute(() -> {
                    // One dimension at a time: an empty list for another dimension must not clear this one.
                    if (!payload.drops().isEmpty() || payload.dimension().equals(dimension)) {
                        dimension = payload.dimension();
                        drops = payload.drops();
                    }
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> drops = List.of());
        LevelRenderEvents.COLLECT_SUBMITS.register(SupplyDropsClient::submitBeams);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "supply_drop_card"),
                (graphics, tickCounter) -> renderCard(graphics));
    }

    private static boolean visibleHere(Minecraft mc) {
        return !drops.isEmpty() && mc.level != null && mc.level.dimension().identifier().toString().equals(dimension);
    }

    /** Drops in the player's dimension (empty elsewhere); the HUD rail marks them and the HUD alert announces new ones. */
    public static List<HunterWildcardPackets.SupplyDrop> visibleDrops() {
        return visibleHere(Minecraft.getInstance()) ? drops : List.of();
    }

    /** Top edge of the supply card in GUI pixels, so the HUD's right-hand column can stop above it. */
    public static int cardTop(int guiHeight) {
        return Math.round(guiHeight * 0.30F);
    }

    private static void submitBeams(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (!visibleHere(mc)) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        float time = (net.minecraft.util.Util.getMillis() % 40_000L) / 50.0F;
        PoseStack pose = context.poseStack();
        for (HunterWildcardPackets.SupplyDrop drop : drops) {
            BlockPos beam = drop.pos();
            double dx = beam.getX() + 0.5 - cam.x;
            double dy = beam.getY() - cam.y;
            double dz = beam.getZ() + 0.5 - cam.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            double k = distance > FAR ? FAR / distance : 1.0;
            double shown = distance * k;
            float solid = (float) Math.max(0.2, shown * 0.0025);
            float glow = (float) Math.max(0.25, shown * 0.0035);
            pose.pushPose();
            // submitBeaconBeam centres on the block (+0.5); the beam starts in the chest and leaves through the lid.
            pose.translate(dx * k - 0.5, dy * k, dz * k - 0.5);
            BeaconRenderer.submitBeaconBeam(pose, context.submitNodeCollector(), BeaconRenderer.BEAM_LOCATION,
                    1.0F, time, 0, (int) Math.max(64, HEIGHT * k), BEAM_COLOR, solid, glow);
            pose.popPose();
        }
    }

    /** The nearest drop: title, direction and distance; its state; up to four high-value items. */
    private static void renderCard(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!visibleHere(mc) || mc.player == null || mc.options.hideGui) {
            return;
        }
        Vec3 me = mc.player.position();
        HunterWildcardPackets.SupplyDrop nearest = null;
        double best = Double.MAX_VALUE;
        for (HunterWildcardPackets.SupplyDrop drop : drops) {
            double d = me.distanceToSqr(Vec3.atCenterOf(drop.pos()));
            if (d < best) {
                best = d;
                nearest = drop;
            }
        }
        if (nearest == null) {
            return;
        }
        Font font = mc.font;
        String title = I18n.get(HunterWildcardText.key("hud.supply_drop.title"));
        int distance = (int) Math.round(Math.sqrt(best));
        String where = I18n.get(HunterWildcardText.key("hud.supply_drop.distance"), distance);
        String state = switch (nearest.phase()) {
            case 0 -> I18n.get(HunterWildcardText.key("hud.supply_drop.eta"), nearest.etaSeconds());
            case 1 -> I18n.get(HunterWildcardText.key("hud.supply_drop.falling"));
            default -> I18n.get(HunterWildcardText.key("hud.supply_drop.landed"));
        };
        // Wide enough for the texts beside the socket, within a limit; longer ones are shortened.
        int need = Math.max(font.width(title) + 8 + font.width(where), font.width(state));
        int w = Math.max(132, Math.min(172, SOCKET + 7 + need + 6));
        int x = g.guiWidth() - w - 6;
        int y = cardTop(g.guiHeight());
        int items = nearest.highlights().size();
        int h = 36 + (items > 0 ? 28 : 10) + (drops.size() > 1 ? 10 : 0);
        // Same panel and entrance as the other HUD cards: slides in from the right fast-then-slow, inverted for its
        // first frame, whenever another drop becomes the nearest.
        if (!nearest.pos().equals(cardPos)) {
            cardPos = nearest.pos();
            cardAt = Ui.now();
        }
        long dt = Ui.now() - cardAt;
        x += Math.round(40 * (1 - Ui.remain(dt)));
        boolean inv = Ui.first(dt);
        // A crate label: the card hangs from a gold band with hazard stripes, the direction sits in a gold-framed socket.
        Ui.plate(g, x, y, w, h, inv ? Ui.PAPER : INK, 3);
        Ui.fill(g, x, y, x + w - 3, y + 2, GOLD);
        Ui.stripes(g, x + 1, y + 3, SOCKET, SOCKET, Ui.alpha(GOLD, 0.18F), 0);
        Ui.frame(g, x + 1, y + 3, SOCKET, SOCKET, GOLD);
        String arrow = arrow(mc, nearest.pos());
        Ui.big(g, font, arrow, x + 1 + SOCKET / 2.0F - font.width(arrow), y + 3 + SOCKET / 2.0F - 8, 2,
                inv ? Ui.INK : GOLD, false);

        int tx = x + SOCKET + 7;
        g.text(font, Ui.fit(font, title, x + w - 6 - 8 - font.width(where) - tx), tx, y + 6, GOLD, true);
        g.text(font, where, x + w - 6 - font.width(where), y + 6, PAPER, false);
        g.text(font, Ui.fit(font, state, x + w - 6 - tx), tx, y + 18, MUTED, false);

        int iy = y + 32;
        if (items == 0) {
            g.text(font, I18n.get(HunterWildcardText.key("hud.supply_drop.no_highlights")), x + 7, iy, MUTED, false);
            iy += 10;
        } else {
            g.text(font, I18n.get(HunterWildcardText.key("hud.supply_drop.highlights")), x + 7, iy, MUTED, false);
            int ix = x + 7;
            for (ItemStack stack : nearest.highlights()) {
                g.item(stack, ix, iy + 10);
                g.itemDecorations(font, stack, ix, iy + 10);
                ix += 20;
            }
            iy += 30;
        }
        if (drops.size() > 1) {
            g.text(font, I18n.get(HunterWildcardText.key("hud.supply_drop.more"), drops.size() - 1), x + 7, iy, MUTED, false);
        }
    }

    /** One of eight arrows pointing from the player's view to the drop. */
    private static String arrow(Minecraft mc, BlockPos pos) {
        Vec3 me = mc.player.position();
        double dx = pos.getX() + 0.5 - me.x;
        double dz = pos.getZ() + 0.5 - me.z;
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = ((target - mc.player.getYRot()) % 360.0 + 540.0) % 360.0 - 180.0;
        int index = (int) Math.floorMod(Math.round(relative / 45.0), 8L);
        return ARROWS[index];
    }
}
