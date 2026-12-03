package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.ClientPoints;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.RoundDetailsPayload;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Frames of the HUD's own entrances in a made-up running round ({@code running} puts the made-up sync back, since the
 * server sends its own every so often; the caller restores the real one afterwards): the current wildcard card
 * unrolling, then settled with the kill feed, an objective notice and a points toast; the death band while waiting,
 * the revive part-way and folding; and the out band stamping and settled. The waits here are whole client ticks, so
 * the in-between frames are approximate.
 */
final class HudMotionShots {
    private HudMotionShots() {
    }

    static void run(ClientGameTestContext c, Runnable running) {
        c.runOnClient(client -> {
            running.run();
            WildcardDrawOverlay.setIntro(true, "world_tilt", "hunterwildcard.wildcard.world_tilt.description");
        });
        waitMillis(c, 60);
        c.takeScreenshot("hud-card-entering");
        c.runOnClient(client -> {
            running.run();
            CombatFeed.notice("hunterwildcard.hud.feedback.kill.title",
                    "hunterwildcard.hud.feedback.versus\u001FHunterOne\u001FRunnerOne",
                    HunterWildcardText.spec("hud.feedback.kill_target.remaining", 6, 4, 10), "kill");
            CombatFeed.objectiveNotice(HunterWildcardText.spec("hud.objective.distance_notice", 380), "coordinate");
            ClientPoints.set(ClientPoints.points() + 5, "hunterwildcard.console.shop.earn.kill_runner");
        });
        waitMillis(c, 700);
        c.takeScreenshot("hud-cards");
        c.runOnClient(client -> check(GameHud.layoutBoxes().containsKey("card") && GameHud.layoutBoxes().containsKey("feed"), "Wildcard card and kill feed are laid out"));

        c.runOnClient(client -> {
            running.run();
            DeathWaitOverlay.update(true, 7, "", "");
        });
        waitMillis(c, 600);
        c.takeScreenshot("hud-death-wait");
        c.runOnClient(client -> {
            running.run();
            DeathWaitOverlay.update(false, 0, "", "");
        });
        waitMillis(c, 120);
        c.takeScreenshot("hud-revive");
        c.runOnClient(client -> check(!DeathWaitOverlay.isVisible(), "The wait is over once the server clears it"));
        // The band starts folding 520 ms in; tick-sized waits land a little late.
        waitMillis(c, 370);
        c.takeScreenshot("hud-revive-fold");

        AtomicReference<RoundDetailsPayload> saved = new AtomicReference<>();
        c.runOnClient(client -> {
            running.run();
            saved.set(ClientGameStatus.details);
            ClientGameStatus.details = new RoundDetailsPayload(List.of(), "", "", List.of(), "", "",
                    "hunterwildcard.ui.member.out", 0, List.of());
        });
        waitMillis(c, 100);
        c.takeScreenshot("hud-out-stamp");
        c.runOnClient(client -> running.run());
        waitMillis(c, 600);
        c.takeScreenshot("hud-out");
        c.runOnClient(client -> {
            ClientGameStatus.details = saved.get();
            DeathWaitOverlay.reset();
            CombatFeed.clear();
        });
        c.waitTicks(2);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static void waitMillis(ClientGameTestContext c, long millis) {
        long until = System.currentTimeMillis() + millis;
        c.waitFor(client -> System.currentTimeMillis() >= until, 200);
    }
}
