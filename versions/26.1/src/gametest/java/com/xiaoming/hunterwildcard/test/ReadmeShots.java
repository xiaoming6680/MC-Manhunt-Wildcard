package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.EffectPanels;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.client.hud.SwapCross;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.compass.CompassTracker;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;

/**
 * README pictures of the HUD in the current language (file names start with {@code p}): a made-up running round seen
 * by a hunter, with the wildcard card, status card, kill feed, alert chip, weapon heat, and on the rail the
 * reach-location goal and the runner the tracking compass follows (the compass kept in the backpack); then, without
 * those two cards and the kill feed, the rail, the wildcard reveal, the Space Shift transition and the revive.
 * Only taken with HW_README_SHOTS=1.
 */
final class ReadmeShots {
    /**
     * The runner on the hunter's rail, 96 blocks ahead-right of the camera and about 11° off the heading: near enough
     * that the name and distance fit to the right of the face, far enough that they clear the south mark.
     */
    private static final String TRACKED = "RunnerTwo";
    private static final int TRACKED_DX = -18;
    private static final int TRACKED_DZ = 94;

    private ReadmeShots() {
    }

    static void hud(ClientGameTestContext c, TestSingleplayerContext world, String p) {
        AtomicReference<ModConfig> savedConfig = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ModConfig config = GameManager.getInstance().getConfig();
            ModConfig copy = new ModConfig();
            copy.copyFrom(config);
            savedConfig.set(copy);
            var player = server.getPlayerList().getPlayers().getFirst();
            // A reach-location goal 380 blocks ahead-left of the camera, so the rail shows the goal marker.
            config.runnerVictoryType = "REACH_LOCATION";
            config.targetDimension = player.level().dimension().identifier().toString();
            config.targetX = (int) player.getX() + 270;
            config.targetY = (int) player.getY();
            config.targetZ = (int) player.getZ() + 270;
            HunterWildcardPackets.syncAll(server);
            trackingCompass(player);
        });
        c.waitTicks(5);
        AtomicReference<SyncConfigPayload> saved = new AtomicReference<>();
        c.runOnClient(client -> {
            saved.set(ClientGameStatus.latest());
            client.setScreen(null);
            GameHud.reset();
            running(saved.get());
            WildcardDrawOverlay.setIntro(true, "world_tilt", "hunterwildcard.wildcard.world_tilt.description");
            GameStatusHud.setObjective(true, HunterWildcardText.spec("hud.objective.distance_notice", 380), "runner",
                    HunterWildcardText.spec("hud.objective.runners_alive_lives", 2, 2, 5));
            CombatFeed.notice("hunterwildcard.hud.feedback.kill.title",
                    "hunterwildcard.hud.feedback.versus\u001FHunterOne\u001FRunnerOne",
                    HunterWildcardText.spec("hud.feedback.kill_target.remaining", 6, 4, 10), "kill");
            EffectPanels.setWeaponOverheat(2, 4, true);
        });
        // The server sends its own sync every so often; put the running one back just before the picture. The compass
        // unlocks recipes, and the vanilla toast would cover the rail's right end.
        c.waitTicks(20);
        c.runOnClient(client -> {
            running(saved.get());
            client.getToastManager().clear();
        });
        c.waitTicks(10);
        c.takeScreenshot(p + "hud");
        // The detail pictures are cropped from the middle of the screen: the wildcard card, the kill feed and the
        // status card (H) go first, so no part of them shows at a crop's edge.
        c.runOnClient(client -> {
            running(saved.get());
            EffectPanels.setWeaponOverheat(0, 4, false);
            WildcardDrawOverlay.reset();
            CombatFeed.clear();
            ClientGameStatus.toggleStatusHud();
        });
        c.waitTicks(10);
        c.runOnClient(client -> {
            running(saved.get());
            client.getToastManager().clear();
        });
        c.waitTicks(2);
        c.takeScreenshot(p + "rail");
        c.runOnClient(client -> {
            running(saved.get());
            WildcardDrawOverlay.start("backrooms");
        });
        // The card has flipped to its face by then (it flips from the sixth frame on).
        waitMillis(c, 500);
        c.takeScreenshot(p + "reveal");
        // Some 100 ms into the swap: the white of the cut has fallen off, the view is still smeared toward the centre
        // and the ring is well on its way out.
        c.runOnClient(client -> SwapCross.seek(100));
        c.takeScreenshot(p + "swap");
        c.runOnClient(client -> SwapCross.seek(100_000L));
        // The revive: a short wait, then the server clears it; the slab is open and the chevrons rise a little later.
        // The reveal above is still on screen, so it goes first.
        c.runOnClient(client -> {
            running(saved.get());
            WildcardDrawOverlay.reset();
            DeathWaitOverlay.update(true, 5, "", "");
        });
        c.waitTicks(10);
        c.runOnClient(client -> {
            running(saved.get());
            DeathWaitOverlay.update(false, 0, "", "");
        });
        waitMillis(c, 150);
        c.takeScreenshot(p + "revive");
        c.runOnClient(client -> {
            ClientGameStatus.toggleStatusHud();
            ClientGameStatus.update(saved.get());
            GameHud.reset();
        });
        world.getServer().runOnServer(server -> {
            GameManager.getInstance().getCompassTracker().removeCompass(server.getPlayerList().getPlayers().getFirst());
            GameManager.getInstance().getConfig().copyFrom(savedConfig.get());
            HunterWildcardPackets.syncAll(server);
        });
        c.waitTicks(5);
    }

    private static void waitMillis(ClientGameTestContext c, long millis) {
        long until = System.currentTimeMillis() + millis;
        c.waitFor(client -> System.currentTimeMillis() >= until, 200);
    }

    /**
     * The hunter's tracking compass in the backpack (slot 27, not the hotbar), named and pointed as the server does for
     * a runner in this dimension. No round runs, so the server leaves it as it is.
     */
    private static void trackingCompass(ServerPlayer player) {
        CompassTracker tracker = GameManager.getInstance().getCompassTracker();
        tracker.removeCompass(player);
        tracker.giveCompass(player);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (tracker.isHunterCompass(stack)) {
                inventory.setItem(slot, ItemStack.EMPTY);
                BlockPos runner = player.blockPosition().offset(TRACKED_DX, 0, TRACKED_DZ);
                stack.set(DataComponents.LODESTONE_TRACKER,
                        new LodestoneTracker(Optional.of(GlobalPos.of(player.level().dimension(), runner)), false));
                int distance = (int) Math.round(Math.sqrt(player.blockPosition().distSqr(runner)));
                stack.set(DataComponents.ITEM_NAME, HunterWildcardText.translatable("item.tracking_compass")
                        .withStyle(ChatFormatting.AQUA)
                        .append(Component.literal(" ").withStyle(ChatFormatting.GRAY))
                        .append(HunterWildcardText.translatable("item.tracking_compass.targeting",
                                Component.literal(TRACKED), distance).withStyle(ChatFormatting.YELLOW)));
                inventory.setItem(27, stack);
                return;
            }
        }
        throw new AssertionError("No tracking compass for the README pictures");
    }

    /** The real config, in a hunter's running round with the next wildcard 8 seconds away (the alert chip). */
    private static void running(SyncConfigPayload real) {
        ClientGameStatus.update(new SyncConfigPayload(GameState.RUNNING, 2, 2, "", "hunterwildcard.role.hunter", true, false,
                0, -1, 8, true, false, real.config(), 754));
    }
}
