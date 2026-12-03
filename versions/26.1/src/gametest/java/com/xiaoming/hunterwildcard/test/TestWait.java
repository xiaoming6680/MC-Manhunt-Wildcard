package com.xiaoming.hunterwildcard.test;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;

/** Waiting for a server-side state instead of a fixed number of ticks: goes on as soon as it holds. */
final class TestWait {
    private TestWait() {
    }

    /** Checks {@code condition} on the server once per tick; fails after {@code maxTicks} ticks. */
    static void untilServer(ClientGameTestContext c, TestSingleplayerContext world, Predicate<MinecraftServer> condition,
                            int maxTicks, String what) {
        for (int i = 0; i <= maxTicks; i++) {
            if (world.getServer().computeOnServer(condition::test)) {
                return;
            }
            c.waitTick();
        }
        throw new AssertionError("Timed out after " + maxTicks + " ticks waiting for: " + what);
    }
}
