package com.xiaoming.hunterwildcard.client.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.xiaoming.hunterwildcard.HunterWildcardMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Client-only preferences; never part of server rule snapshots. */
public final class DisplayPreferences {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("hunterwildcard-ui.json");
    /** Ranges of the console's display page (scale in percent); {@link #load()} clamps saved values to them. */
    public static final int SCALE_MIN = 50, SCALE_MAX = 200, OPACITY_MIN = 20, OPACITY_MAX = 100, INSET_MIN = 0, INSET_MAX = 24,
            HOLD_MIN = 1, HOLD_MAX = 30;
    /**
     * 2: the 2.0 status card carries the round objective (the old always-visible objective panel is gone), so it is
     * shown by default; files saved before keep everything else and get it switched on once.
     */
    private static final int CURRENT_VERSION = 2;

    public static DisplayPreferences get = load();

    public int version;
    public boolean compact = true, reducedMotion = false, killFlash = true, statusHud = true;
    /**
     * Shop hints during a round: the line above the hotbar naming an offer that helps right now, bought by holding the
     * shop key. Files saved before it existed lack the field and keep this default.
     */
    public boolean shopHints = true;
    /** The mod's own music in the menus, the lobby and the round result (only builds that carry the music have it). */
    public boolean modMusic = true;
    /** Teammates glow in their side's colour during a round (seen through blocks, on this client only). */
    public boolean teammateGlow = true;
    /** The mod's look for the title screen; off shows the game's own title screen. */
    public boolean customTitle = true;
    public float scale = 1.0F;
    public int opacity = 85, inset = 6, feedbackHoldSeconds = 4;
    /**
     * The new-player tutorial has been shown on this device (finished or skipped). Files saved before it existed lack
     * the field and read as false, so every player sees the tutorial once; "restore defaults" leaves it alone.
     */
    public boolean introSeen = false;

    public boolean save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
            return true;
        } catch (IOException e) {
            HunterWildcardMod.LOGGER.warn("Could not save display preferences to {}", FILE, e);
            return false;
        }
    }

    private static DisplayPreferences load() {
        if (Files.exists(FILE)) {
            try {
                DisplayPreferences p = GSON.fromJson(Files.readString(FILE), DisplayPreferences.class);
                if (p != null) {
                    p.scale = Float.isFinite(p.scale) ? Math.clamp(p.scale, SCALE_MIN / 100F, SCALE_MAX / 100F) : 1;
                    p.opacity = Math.clamp(p.opacity, OPACITY_MIN, OPACITY_MAX);
                    p.inset = Math.clamp(p.inset, INSET_MIN, INSET_MAX);
                    p.feedbackHoldSeconds = Math.clamp(p.feedbackHoldSeconds, HOLD_MIN, HOLD_MAX);
                    if (p.version < CURRENT_VERSION) {
                        p.statusHud = true;
                        p.version = CURRENT_VERSION;
                        p.save();
                    }
                    return p;
                }
            } catch (IOException | JsonParseException e) {
                HunterWildcardMod.LOGGER.warn("Could not read display preferences from {}; using defaults", FILE, e);
            }
        }
        DisplayPreferences fresh = new DisplayPreferences();
        fresh.version = CURRENT_VERSION;
        return fresh;
    }
}
