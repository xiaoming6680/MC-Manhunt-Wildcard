package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.hud.CardMeters;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.rules.ShadowStepRule;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The wildcard meters under the card as the server drives them, with the test player as a runner and a bot hunter
 * landing the hits: Shadow Step's dodges (a hit costs one and the runner blinks away), Sneak Freeze's freeze and
 * cooldown (holding and letting go of sneak), Last Stand's band (at four hearts, gone after healing), and the World Tilt
 * and Space Shift countdowns, which used to tick in the action bar. Each meter folds when its wildcard ends. Stay Away!
 * is covered with the sword in {@link WildcardHudClientGameTest}, the airdrop countdown in
 * {@link NewWildcardsClientGameTest}.
 */
final class CardMeterAssertions {
    private CardMeterAssertions() {
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) {
        UUID playerId = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getUUID());
        AtomicReference<ServerPlayer> hunter = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            ServerPlayer bot = TestBots.add(server, "Striker", PlayerRole.HUNTER, player(server, playerId).position().add(2.0, 0.0, 0.0));
            TestBots.loaded(bot);
            hunter.set(bot);
        });

        // Shadow Step: three dodges; a hit from the hunter costs one. A blink needs a safe spot in a random direction,
        // so a hit that finds none lands as usual and the next one tries again.
        WildcardHudClientGameTest.testWildcard(world, WildcardIds.SHADOW_STEP);
        c.waitFor(client -> CardMeters.shown(WildcardIds.SHADOW_STEP) == 3, 80);
        AtomicReference<Vec3> before = new AtomicReference<>();
        for (int attempt = 0; attempt < 5 && c.computeOnClient(client -> CardMeters.shown(WildcardIds.SHADOW_STEP)) == 3; attempt++) {
            world.getServer().runOnServer(server -> {
                ServerPlayer player = player(server, playerId);
                player.setHealth(player.getMaxHealth());
                before.set(player.position());
                player.hurtServer((ServerLevel) player.level(), player.damageSources().playerAttack(hunter.get()), 1.0F);
            });
            // The same player cannot blink twice within half a second.
            c.waitTicks(12);
        }
        c.runOnClient(client -> check(CardMeters.shown(WildcardIds.SHADOW_STEP) == 2, "A dodge was spent: " + CardMeters.shown(WildcardIds.SHADOW_STEP)));
        // A blink lands in the block column 6 to 16 blocks out, so the feet end up within 0.75 of that range.
        world.getServer().runOnServer(server -> {
            Vec3 now = player(server, playerId).position();
            double moved = Math.hypot(now.x - before.get().x, now.z - before.get().z);
            check(moved >= ShadowStepRule.MIN_DISTANCE - 0.75 && moved <= ShadowStepRule.MAX_DISTANCE + 0.75,
                    "The runner blinked 6 to 16 blocks away from " + before.get() + ": " + moved);
        });
        WildcardHudClientGameTest.clearChat(c);
        c.takeScreenshot("wildcard-shadow-step");
        WildcardHudClientGameTest.stopWildcard(world);
        c.waitFor(client -> CardMeters.shown(WildcardIds.SHADOW_STEP) == -1, 40);

        // Sneak Freeze: no meter while ready; holding sneak freezes, letting go after more than half a second starts the
        // cooldown.
        WildcardHudClientGameTest.testWildcard(world, WildcardIds.SNEAK_FREEZE);
        c.waitTicks(25);
        c.runOnClient(client -> check(CardMeters.shown(WildcardIds.SNEAK_FREEZE) == -1, "No freeze meter while the freeze is ready"));
        c.getInput().holdKey(options -> options.keyShift);
        c.waitFor(client -> CardMeters.shown(WildcardIds.SNEAK_FREEZE) == HunterWildcardPackets.FREEZE_FROZEN, 60);
        c.waitTicks(15);
        WildcardHudClientGameTest.clearChat(c);
        c.takeScreenshot("wildcard-sneak-freeze");
        c.getInput().releaseKey(options -> options.keyShift);
        c.waitFor(client -> CardMeters.shown(WildcardIds.SNEAK_FREEZE) == HunterWildcardPackets.FREEZE_COOLING, 60);
        WildcardHudClientGameTest.stopWildcard(world);
        c.waitFor(client -> CardMeters.shown(WildcardIds.SNEAK_FREEZE) == -1, 40);

        // Last Stand: the band shows at four hearts or less (here three and a half, above the former three) and folds
        // after healing.
        WildcardHudClientGameTest.testWildcard(world, WildcardIds.BLOOD_RAGE);
        c.waitTicks(5);
        c.runOnClient(client -> check(CardMeters.shown(WildcardIds.BLOOD_RAGE) == -1, "No Last Stand band at full health"));
        world.getServer().runOnServer(server -> player(server, playerId).setHealth(7.0F));
        c.waitFor(client -> CardMeters.shown(WildcardIds.BLOOD_RAGE) == 1, 60);
        // Past the band's inverted first frame and its opening steps.
        c.waitTicks(4);
        WildcardHudClientGameTest.clearChat(c);
        c.takeScreenshot("wildcard-blood-rage");
        world.getServer().runOnServer(server -> player(server, playerId).setHealth(20.0F));
        c.waitFor(client -> CardMeters.shown(WildcardIds.BLOOD_RAGE) == -1, 60);
        WildcardHudClientGameTest.stopWildcard(world);

        // Countdowns: from the card's start to the tilt or the next shift, under the card instead of the action bar.
        for (String card : List.of(WildcardIds.WORLD_TILT, WildcardIds.SPACE_SHIFT)) {
            WildcardHudClientGameTest.testWildcard(world, card);
            c.waitFor(client -> CardMeters.shown(card) == HunterWildcardPackets.COUNTDOWN_NEXT, 60);
            c.waitTicks(25);
            WildcardHudClientGameTest.clearChat(c);
            c.takeScreenshot("wildcard-" + card.replace('_', '-') + "-countdown");
            WildcardHudClientGameTest.stopWildcard(world);
            c.waitFor(client -> CardMeters.shown(card) == -1, 40);
        }

        world.getServer().runOnServer(server -> TestBots.remove(server, hunter.get()));
        c.waitTicks(5);
    }

    private static ServerPlayer player(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayer(id);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
