package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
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
     * kill feed never overlap. The chips are far wider than the rail, which the side panels used to ignore. The card
     * is the one with the longest description, which it shows whole, with a count meter and a countdown under it.
     * Needs the lobby with a team member, so the status card is shown; leaves the window at 1920x1080.
     */
    static void layoutSweep(ClientGameTestContext context) {
        int[][] sizes = {{1920, 1080, 3}, {1920, 1080, 4}, {1280, 1024, 3}, {1024, 768, 2}, {1920, 820, 3},
                {854, 480, 2}, {800, 600, 3}, {900, 1000, 3}};
        String longest = context.computeOnClient(client -> com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.CARDS.stream()
                .map(com.xiaoming.hunterwildcard.wildcard.WildcardCatalog.Card::id)
                .max(java.util.Comparator.comparingInt(id -> client.font.width(
                        net.minecraft.client.resources.language.I18n.get("hunterwildcard.wildcard." + id + ".description"))))
                .orElseThrow());
        for (int[] size : sizes) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.runOnClient(client -> {
                client.options.guiScale().set(size[2]);
                client.setScreen(null);
                CombatFeed.clear();
                WildcardDrawOverlay.setIntro(true, longest, "hunterwildcard.wildcard." + longest + ".description");
                GameStatusHud.setObjective(true, "Survive for 04:35", "runner", "Hunter kills: 4 / 10");
                CombatFeed.kill("HunterLongName123", "RunnerLongName456", 4, 10, false);
                CombatFeed.notice("Respawn", "Runner returned to the chase", "3 lives remaining", "respawn");
                CardMeters.set(WildcardIds.SHADOW_STEP, 2, 3, 200, 400, true);
                CardMeters.set(WildcardIds.WORLD_TILT, HunterWildcardPackets.COUNTDOWN_NEXT, 1, 360, 600, true);
            });
            waitMillis(context, 900);
            String name = "hud-layout-" + size[0] + "x" + size[1] + "-gui" + size[2];
            context.takeScreenshot(name);
            context.runOnClient(client -> {
                var boxes = GameHud.layoutBoxes();
                for (String key : java.util.List.of("top", "card", "meters", "status", "feed")) {
                    check(boxes.containsKey(key), name + ": " + key + " is drawn");
                }
                // The card meters hang under the wildcard card, on its left edge, not under the crosshair.
                int[] card = boxes.get("card");
                int[] meters = boxes.get("meters");
                check(meters[0] == card[0] && meters[1] >= card[1] + card[3] && meters[1] <= card[1] + card[3] + 6,
                        name + ": meters " + java.util.Arrays.toString(meters) + " are not under the card " + java.util.Arrays.toString(card));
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

    /**
     * Screenshots of the motion pieces that only show in a running round: the alert chip (next wildcard within ten
     * seconds), the swap transition mid-way, and the console clock with its ruler. A made-up running sync is put in
     * after the console's own sync request has been answered, and the real one is restored afterwards.
     */
    static void motionShots(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext world) {
        var saved = new java.util.concurrent.atomic.AtomicReference<com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload>();
        // A reach-location goal 120 blocks east, so the rail shows the goal marker; restored at the end.
        var savedGoal = new java.util.concurrent.atomic.AtomicReference<com.xiaoming.hunterwildcard.config.ModConfig>();
        world.getServer().runOnServer(server -> {
            var config = com.xiaoming.hunterwildcard.game.GameManager.getInstance().getConfig();
            var copy = new com.xiaoming.hunterwildcard.config.ModConfig();
            copy.copyFrom(config);
            savedGoal.set(copy);
            var player = server.getPlayerList().getPlayers().getFirst();
            config.runnerVictoryType = "REACH_LOCATION";
            config.targetDimension = player.level().dimension().identifier().toString();
            config.targetX = (int) player.getX() + 120;
            config.targetY = (int) player.getY();
            config.targetZ = (int) player.getZ();
            com.xiaoming.hunterwildcard.network.HunterWildcardPackets.syncAll(server);
        });
        context.waitTicks(5);
        context.runOnClient(client -> {
            saved.set(com.xiaoming.hunterwildcard.client.ClientGameStatus.latest());
            client.setScreen(null);
            GameHud.reset();
            running(saved.get(), 8);
        });
        context.waitTicks(6);
        context.runOnClient(client -> {
            running(saved.get(), 8);
            com.xiaoming.hunterwildcard.client.hud.EffectPanels.setWeaponOverheat(2, 4, true);
        });
        context.waitTicks(4);
        context.takeScreenshot("hud-alert-chip");
        meterShots(context, () -> running(saved.get(), 8));
        // The swap and the kill flash are post effects over the world; the HUD on top stays sharp. Each picture is set to
        // a moment of the effect (seek), since a real wait between pictures is far longer than these effects; the
        // picture itself comes a frame or two after that moment.
        context.runOnClient(client -> com.xiaoming.hunterwildcard.client.hud.SwapCross.start());
        context.takeScreenshot("hud-swap-0ms");
        for (int ms : new int[] {50, 100, 140, 220, 320}) {
            context.runOnClient(client -> com.xiaoming.hunterwildcard.client.hud.SwapCross.seek(ms));
            context.takeScreenshot("hud-swap-" + ms + "ms");
        }
        context.runOnClient(client -> {
            com.xiaoming.hunterwildcard.client.hud.SwapCross.seek(100_000L);
            running(saved.get(), 8);
            com.xiaoming.hunterwildcard.client.hud.CombatFeed.kill("HunterOne", "RunnerOne", 4, 10, false);
            com.xiaoming.hunterwildcard.client.hud.KillFlash.start();
        });
        context.takeScreenshot("hud-kill-0ms");
        for (int ms : new int[] {40, 90, 130, 220}) {
            context.runOnClient(client -> com.xiaoming.hunterwildcard.client.hud.KillFlash.seek(ms));
            context.takeScreenshot("hud-kill-" + ms + "ms");
        }
        context.runOnClient(client -> {
            com.xiaoming.hunterwildcard.client.hud.KillFlash.seek(100_000L);
            com.xiaoming.hunterwildcard.client.hud.CombatFeed.clear();
        });
        context.runOnClient(client -> com.xiaoming.hunterwildcard.client.hud.CombatFeed.clear());
        HudMotionShots.run(context, () -> running(saved.get(), 8));
        context.runOnClient(client -> client.setScreen(com.xiaoming.hunterwildcard.client.console.ConsoleScreen.open()));
        context.waitTicks(10);
        context.runOnClient(client -> running(saved.get(), 60));
        context.waitTicks(30);
        context.takeScreenshot("console-match-running");
        context.runOnClient(client -> {
            client.setScreen(null);
            com.xiaoming.hunterwildcard.client.ClientGameStatus.update(saved.get());
            GameHud.reset();
        });
        world.getServer().runOnServer(server -> {
            com.xiaoming.hunterwildcard.game.GameManager.getInstance().getConfig().copyFrom(savedGoal.get());
            com.xiaoming.hunterwildcard.network.HunterWildcardPackets.syncAll(server);
        });
        context.waitTicks(5);
    }

    /**
     * The wildcard meters under the card, all four at once (one wildcard runs at a time, so a round shows one; this
     * only sets them side by side, without the weapon heat above them): settled, then just after a blink and a strike
     * were spent, then a freeze about to end and a spent sword. Then the countdowns: World Tilt in its last seconds,
     * a Backrooms reveal running out and a hunter's airdrop coming at the player.
     */
    private static void meterShots(ClientGameTestContext context, Runnable running) {
        String[] cards = {WildcardIds.BLOOD_RAGE, WildcardIds.STAY_AWAY, WildcardIds.SHADOW_STEP, WildcardIds.SNEAK_FREEZE};
        context.runOnClient(client -> {
            running.run();
            com.xiaoming.hunterwildcard.client.hud.EffectPanels.setWeaponOverheat(0, 4, false);
            CardMeters.set(WildcardIds.BLOOD_RAGE, 1, 1, 0, 1, true);
            CardMeters.set(WildcardIds.STAY_AWAY, com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES, com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES, 0, 1, true);
            CardMeters.set(WildcardIds.SHADOW_STEP, 3, 3, 0, 400, true);
            CardMeters.set(WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.FREEZE_COOLING, 1, 180, 300, true);
            CardMeters.set(WildcardIds.STAY_AWAY, com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES - 2, com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES, 0, 1, true);
            CardMeters.set(WildcardIds.SHADOW_STEP, 2, 3, 240, 400, true);
            for (String card : cards) {
                CardMeters.seek(card, 10_000L, 10_000L);
            }
        });
        context.waitTicks(2);
        context.takeScreenshot("hud-meters");
        context.runOnClient(client -> {
            check(CardMeters.shown(WildcardIds.SHADOW_STEP) == 2 && CardMeters.shown(WildcardIds.STAY_AWAY) == com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES - 2,
                    "The meters show the counts they were sent");
            CardMeters.seek(WildcardIds.STAY_AWAY, 10_000L, 50L);
            CardMeters.seek(WildcardIds.SHADOW_STEP, 10_000L, 50L);
        });
        context.takeScreenshot("hud-meters-loss");
        context.runOnClient(client -> {
            CardMeters.set(WildcardIds.SNEAK_FREEZE, HunterWildcardPackets.FREEZE_FROZEN, 1, 16, 100, true);
            CardMeters.set(WildcardIds.STAY_AWAY, 0, com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule.STRIKES, 0, 1, true);
            for (String card : cards) {
                CardMeters.seek(card, 10_000L, 300L);
            }
        });
        context.waitTicks(2);
        context.takeScreenshot("hud-meters-frozen");
        context.runOnClient(client -> {
            for (String card : cards) {
                CardMeters.set(card, 0, 1, 0, 1, false);
            }
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            for (String card : cards) {
                check(CardMeters.shown(card) == -1, "Meter " + card + " folded");
            }
            com.xiaoming.hunterwildcard.client.hud.EffectPanels.setWeaponOverheat(2, 4, true);
        });
        String[] countdowns = {WildcardIds.WORLD_TILT, WildcardIds.BACKROOMS, WildcardIds.AIRDROP};
        context.runOnClient(client -> {
            com.xiaoming.hunterwildcard.client.hud.EffectPanels.setWeaponOverheat(0, 4, false);
            CardMeters.set(WildcardIds.WORLD_TILT, HunterWildcardPackets.COUNTDOWN_NEXT, 1, 84, 600, true);
            CardMeters.set(WildcardIds.BACKROOMS, HunterWildcardPackets.COUNTDOWN_ACTIVE, 1, 60, 100, true);
            CardMeters.set(WildcardIds.AIRDROP, HunterWildcardPackets.COUNTDOWN_INCOMING, 1, 50, 60, true);
            for (String card : countdowns) {
                CardMeters.seek(card, 10_000L, 10_000L);
            }
        });
        context.waitTicks(2);
        context.takeScreenshot("hud-countdowns");
        context.runOnClient(client -> {
            check(CardMeters.shown(WildcardIds.BACKROOMS) == HunterWildcardPackets.COUNTDOWN_ACTIVE
                    && CardMeters.shown(WildcardIds.AIRDROP) == HunterWildcardPackets.COUNTDOWN_INCOMING, "The countdowns show their phases");
            check(GameHud.layoutBoxes().containsKey("meters"), "The countdowns are drawn in the meter stack");
            for (String card : countdowns) {
                CardMeters.set(card, 0, 1, 0, 1, false);
            }
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            for (String card : countdowns) {
                check(CardMeters.shown(card) == -1, "Countdown " + card + " folded");
            }
            com.xiaoming.hunterwildcard.client.hud.EffectPanels.setWeaponOverheat(2, 4, true);
        });
    }

    private static void running(com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload real, int nextWildcard) {
        com.xiaoming.hunterwildcard.client.ClientGameStatus.update(new com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload(
                com.xiaoming.hunterwildcard.game.GameState.RUNNING, 1, 1, "", "hunterwildcard.role.hunter", true, false,
                0, -1, nextWildcard, true, false, real.config(), 95));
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
