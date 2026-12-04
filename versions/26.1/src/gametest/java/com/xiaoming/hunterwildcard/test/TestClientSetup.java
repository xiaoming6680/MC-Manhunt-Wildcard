package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.client.ui.DisplayPreferences;
import net.fabricmc.api.ClientModInitializer;

/**
 * Client set-up shared by every client test: the new-player tutorial counts as seen, so it does not open over the
 * worlds the tests create. {@link IntroClientGameTest} clears the flag again for its own world.
 */
public final class TestClientSetup implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        DisplayPreferences.get.introSeen = true;
    }
}
