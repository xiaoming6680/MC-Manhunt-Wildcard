package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

final class DrawOverlayAssertions {
    static void run(ClientGameTestContext context) {
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> {
            client.options.guiScale().set(3);
            client.setScreen(null);
            WildcardDrawOverlay.setIntro(true, "flash", "hunterwildcard.wildcard.flash.description");
            GameStatusHud.setObjective(true, "Survive for 04:35", "runner", "Hunter kills: 4 / 10");
            CombatFeed.kill("HunterLongName123", "RunnerLongName456", 4, 10, false);
            CombatFeed.notice("Respawn", "Runner returned to the chase", "3 lives remaining", "respawn");
        });
        waitMillis(context, 350);
        context.takeScreenshot("hud-layout-wide");
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(5);
        context.takeScreenshot("draw-objective-before");
        context.runOnClient(client -> WildcardDrawOverlay.start("flash"));
        waitMillis(context, 350);
        context.takeScreenshot("draw-objective-hidden");
        // An objective sync arriving during the reveal updates the status card; the reveal holds until it times out.
        context.runOnClient(client -> GameStatusHud.setObjective(true, "Survive for 04:30", "runner", "Hunter kills: 5 / 10"));
        waitMillis(context, 5100);
        context.takeScreenshot("draw-objective-restored");
        context.runOnClient(client -> GameHud.reset());
    }

    /**
     * Window sizes and GUI scales from wide to portrait: the rail and chips, the wildcard card, the status card and the
     * kill feed never overlap. The chips are far wider than the rail, which the side panels used to ignore. Needs the
     * lobby with a team member, so the status card is shown; leaves the window at 1920x1080.
     */
    static void layoutSweep(ClientGameTestContext context) {
        int[][] sizes = {{1920, 1080, 3}, {1920, 1080, 4}, {1280, 1024, 3}, {1024, 768, 2}, {1920, 820, 3},
                {854, 480, 2}, {800, 600, 3}, {900, 1000, 3}};
        for (int[] size : sizes) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.runOnClient(client -> {
                client.options.guiScale().set(size[2]);
                client.setScreen(null);
                CombatFeed.clear();
                WildcardDrawOverlay.setIntro(true, "world_tilt", "hunterwildcard.wildcard.world_tilt.description");
                GameStatusHud.setObjective(true, "Survive for 04:35", "runner", "Hunter kills: 4 / 10");
                CombatFeed.kill("HunterLongName123", "RunnerLongName456", 4, 10, false);
                CombatFeed.notice("Respawn", "Runner returned to the chase", "3 lives remaining", "respawn");
            });
            waitMillis(context, 900);
            String name = "hud-layout-" + size[0] + "x" + size[1] + "-gui" + size[2];
            context.takeScreenshot(name);
            context.runOnClient(client -> {
                var boxes = GameHud.layoutBoxes();
                for (String key : java.util.List.of("top", "card", "status", "feed")) {
                    check(boxes.containsKey(key), name + ": " + key + " is drawn");
                }
                var keys = java.util.List.copyOf(boxes.keySet());
                for (int i = 0; i < keys.size(); i++) {
                    for (int j = i + 1; j < keys.size(); j++) {
                        int[] a = boxes.get(keys.get(i));
                        int[] b = boxes.get(keys.get(j));
                        boolean overlap = a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
                        check(!overlap, name + ": " + keys.get(i) + " " + java.util.Arrays.toString(a) + " overlaps "
                                + keys.get(j) + " " + java.util.Arrays.toString(b));
                    }
                }
            });
        }
        context.runOnClient(client -> GameHud.reset());
        context.getInput().resizeWindow(1920, 1080);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static void waitMillis(ClientGameTestContext context, long millis) {
        long until = System.currentTimeMillis() + millis;
        context.waitFor(client -> System.currentTimeMillis() >= until, 2000);
    }
}
