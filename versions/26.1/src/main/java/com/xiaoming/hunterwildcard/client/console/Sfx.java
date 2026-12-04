package com.xiaoming.hunterwildcard.client.console;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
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
    /** Five seconds rising to the wildcard reveal, under the countdown's ticks. */
    public static final String RISER = "riser";
    /** The hit of a wildcard's face and of a turning point of the round. */
    public static final String IMPACT = "impact";

    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    /** Hover sounds are rate limited so sweeping the mouse over a grid does not rattle. */
    private static long lastHover;

    private Sfx() {
    }

    public static void play(String name, float pitch, float volume) {
        start(name, pitch, volume);
    }

    /** Plays a sound and returns it, so it can be stopped before it ends ({@link #stop}); null without a sound manager. */
    public static SoundInstance start(String name, float pitch, float volume) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() == null) {
            return null;
        }
        SoundEvent event = EVENTS.computeIfAbsent(name,
                id -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "ui." + id)));
        SoundInstance sound = SimpleSoundInstance.forUI(event, pitch, volume);
        minecraft.getSoundManager().play(sound);
        return sound;
    }

    /** Stops a sound from {@link #start} if it still plays. */
    public static void stop(SoundInstance sound) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sound != null && minecraft.getSoundManager() != null) {
            minecraft.getSoundManager().stop(sound);
        }
    }

    /** True while a sound from {@link #start} plays. */
    public static boolean playing(SoundInstance sound) {
        Minecraft minecraft = Minecraft.getInstance();
        return sound != null && minecraft.getSoundManager() != null && minecraft.getSoundManager().isActive(sound);
    }

    public static void play(String name, float volume) {
        play(name, 1.0F, volume);
    }

    public static void play(String name) {
        play(name, 1.0F, 0.6F);
    }

    /**
     * Opening a menu (console, shop): the tab swish and the button knock, both lowered, so it is softer and fuller
     * than switching a page or pressing a button.
     */
    public static void open() {
        play(TAB, 0.7F, 0.45F);
        play(CLICK, 0.75F, 0.4F);
    }

    /**
     * Joining or switching a side ({@code join}) or leaving it: the confirm chime about five semitones lower (lower
     * still when leaving) and quieter, played once. The full-pitch chime sounded twice on a join, with the status
     * line and with the token's landing, and was harsh.
     */
    public static void team(boolean join) {
        play(CONFIRM, join ? 0.75F : 0.6F, 0.35F);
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
