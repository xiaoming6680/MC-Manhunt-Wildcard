package com.xiaoming.hunterwildcard.client.key;

import com.mojang.blaze3d.platform.InputConstants;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class HunterWildcardKeyBindings {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "hunter_wildcard"));
    private static KeyMapping openPanelKey;
    private static KeyMapping openShopKey;
    private static KeyMapping duelWatchKey;
    private static KeyMapping toggleHudKey;
    private static KeyMapping previousTeammateKey, nextTeammateKey;

    private HunterWildcardKeyBindings() {
    }

    public static void register() {
        if (openPanelKey != null) {
            return;
        }

        openPanelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.hunterwildcard.open_config",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                CATEGORY
        ));

        openShopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hunterwildcard.open_shop", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));
        duelWatchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hunterwildcard.duel_watch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY));
        toggleHudKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hunterwildcard.toggle_hud",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_H,CATEGORY));
        previousTeammateKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hunterwildcard.previous_teammate",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_Z,CATEGORY));
        nextTeammateKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hunterwildcard.next_teammate",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_X,CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (previousTeammateKey.consumeClick()) cycleTeammate(client, true);
            while (nextTeammateKey.consumeClick()) cycleTeammate(client, false);
            while(toggleHudKey.consumeClick()) if(client.player!=null && client.screen==null) com.xiaoming.hunterwildcard.client.ClientGameStatus.toggleStatusHud();
            while (duelWatchKey.consumeClick()) {
                var id = com.xiaoming.hunterwildcard.network.HunterWildcardPackets.C2S_DUEL_WATCH;
                if (client.player != null && client.screen == null && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(id)) {
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new com.xiaoming.hunterwildcard.network.HunterWildcardPackets.DuelWatchPayload());
                }
            }
            while (openShopKey.consumeClick()) {
                if (client.player != null && client.level != null && client.screen == null) {
                    client.setScreen(new com.xiaoming.hunterwildcard.client.console.ShopScreen());
                    com.xiaoming.hunterwildcard.client.console.Sfx.open();
                }
            }
            while (openPanelKey.consumeClick()) {
                if (client.player == null || client.level == null || client.screen != null) {
                    continue;
                }

                // The key opens the lobby while one is open, the panel otherwise; the status HUD toggle lives on the
                // panel's GAME page.
                if (com.xiaoming.hunterwildcard.client.lobby.LobbyClient.isOpen()) {
                    com.xiaoming.hunterwildcard.client.lobby.LobbyClient.reopen(client);
                } else {
                    client.setScreen(com.xiaoming.hunterwildcard.client.console.ConsoleScreen.open());
                }
                com.xiaoming.hunterwildcard.client.console.Sfx.open();
            }
        });
    }

    /** True when {@code input} is the key bound to the shop (it also closes the shop). */
    public static boolean isShopKey(net.minecraft.client.input.KeyEvent input) {
        return openShopKey != null && openShopKey.matches(input);
    }

    /**
     * True when {@code input} is the key bound to the console (the tutorial asks the player to press it; it also
     * closes the lobby).
     */
    public static boolean isPanelKey(net.minecraft.client.input.KeyEvent input) {
        return openPanelKey != null && openPanelKey.matches(input);
    }

    /** True when {@code input} is the key bound to the status card toggle. */
    public static boolean isHudKey(net.minecraft.client.input.KeyEvent input) {
        return toggleHudKey != null && toggleHudKey.matches(input);
    }

    public static String shopKeyName() {
        return openShopKey == null ? "B" : openShopKey.getTranslatedKeyMessage().getString();
    }

    public static String duelWatchKeyName() {
        return duelWatchKey == null ? "V" : duelWatchKey.getTranslatedKeyMessage().getString();
    }

    public static String panelKeyName() {
        return openPanelKey == null ? "M" : openPanelKey.getTranslatedKeyMessage().getString();
    }

    public static String hudKeyName(){return toggleHudKey==null?"H":toggleHudKey.getTranslatedKeyMessage().getString();}

    private static void cycleTeammate(net.minecraft.client.Minecraft client, boolean previous) {
        if (client.player == null || client.screen != null || !com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay.isSpectating()) return;
        var id = com.xiaoming.hunterwildcard.network.HunterWildcardPackets.C2S_CYCLE_DEATH_SPECTATE;
        if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(id)) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new com.xiaoming.hunterwildcard.network.HunterWildcardPackets.CycleDeathSpectatePayload(previous));
        }
    }

    public static String previousTeammateKeyName(){return previousTeammateKey==null?"Z":previousTeammateKey.getTranslatedKeyMessage().getString();}
    public static String nextTeammateKeyName(){return nextTeammateKey==null?"X":nextTeammateKey.getTranslatedKeyMessage().getString();}

    public static String openPanelKeyName() {
        return openPanelKey == null ? "M" : openPanelKey.getTranslatedKeyMessage().getString();
    }
}
