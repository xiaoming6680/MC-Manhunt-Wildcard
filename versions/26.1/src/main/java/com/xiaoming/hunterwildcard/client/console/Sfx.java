package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Client-only UI and HUD sounds ({@code assets/hunterwildcard/sounds/ui/*.ogg}, the synthesised set shared with the
 * PlayerSwap mod). They play on the vanilla "Interface" volume slider.
 */
public final class Sfx {
    public static final String HOVER = "hover";
    public static final String CLICK = "click";
    public static final String CONFIRM = "confirm";
    public static final String DENY = "deny";
    public static final String TAB = "tab";
    public static final String TICK = "tick";
    public static final String TICK_LAST = "tick_last";
    public static final String REVEAL = "reveal";
    public static final String SWAP = "swap";
    public static final String VS = "vs";
    public static final String FIGHT = "fight";
    public static final String ALERT = "alert";
    public static final String BLIP = "blip";
    public static final String UNLOCK = "unlock";
    public static final String POINTS = "points";
    public static final String VOTE = "vote";
    public static final String END = "end";

    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    /** Hover sounds are rate limited so sweeping the mouse over a grid does not rattle. */
    private static long lastHover;

    private Sfx() {
    }

    public static void play(String name, float pitch, float volume) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() == null) {
            return;
        }
        SoundEvent event = EVENTS.computeIfAbsent(name,
                id -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "ui." + id)));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    public static void play(String name, float volume) {
        play(name, 1.0F, volume);
    }

    public static void play(String name) {
        play(name, 1.0F, 0.6F);
    }

    public static void hover() {
        long now = Ui.now();
        if (now - lastHover < 60L) {
            return;
        }
        lastHover = now;
        play(HOVER, 1.0F, 0.3F);
    }
}
