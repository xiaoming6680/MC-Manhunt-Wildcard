package com.xiaoming.hunterwildcard.client.music;

import net.minecraft.resources.Identifier;

/**
 * The tracks of the mod's music. They live in the private resource namespace {@value #NAMESPACE}, which only private
 * builds carry (see scripts/make_music_assets.py); without it every track is unavailable and the mod plays no music.
 */
public enum Track {
    MENU_INTRO("menu_intro", 0),
    MENU_LOOP("menu_loop", 0),
    LOBBY_IN("lobby_in", 0),
    LOBBY_LOOP("lobby_loop", 0),
    /** Runs at full level to its last sample, so the director fades its last two bars. */
    VICTORY("victory", 8),
    /** Runs at full level to its last sample, so the director fades its last bar. */
    DEFEAT("defeat", 4);

    public static final String NAMESPACE = "hunterwildcard_bgm";

    private final String key;
    private final Identifier id;
    final int tailBeats;

    Track(String key, int tailBeats) {
        this.key = key;
        this.id = Identifier.fromNamespaceAndPath(NAMESPACE, key);
        this.tailBeats = tailBeats;
    }

    /** The sound event, as named in the private sounds.json. */
    public Identifier id() {
        return id;
    }

    /** The name in file names and translation keys, such as {@code menu_intro}. */
    public String key() {
        return key;
    }

    /** The beat grid and loudness envelopes, written next to the sound by the music script. */
    Identifier mapFile() {
        return Identifier.fromNamespaceAndPath(NAMESPACE, "music/" + key + ".json");
    }
}
