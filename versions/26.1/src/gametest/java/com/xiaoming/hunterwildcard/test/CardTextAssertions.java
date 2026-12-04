package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Every card of the catalogue has its text in both languages: the name and the short description of the HUD and the
 * draw overlay, and the console's full description in the enlarged card. A missing key shows as the raw key in game,
 * and the game's English fallback would hide a key missing only in Chinese, so the files are read directly.
 */
final class CardTextAssertions {
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");

    private CardTextAssertions() {
    }

    static void run() {
        List<String> missing = new ArrayList<>();
        for (String language : LANGUAGES) {
            JsonObject strings = load(language);
            for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
                String id = card.id();
                for (String key : List.of("hunterwildcard.wildcard." + id + ".name", "hunterwildcard.wildcard." + id + ".description",
                        "hunterwildcard.console.card." + id + ".desc")) {
                    JsonElement value = strings.get(key);
                    if (value == null || value.getAsString().isBlank()) {
                        missing.add(language + " " + key);
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new AssertionError("Card text missing (" + missing.size() + "): " + String.join(", ", missing));
        }
    }

    private static JsonObject load(String language) {
        String path = "/assets/hunterwildcard/lang/" + language + ".json";
        try (InputStream in = CardTextAssertions.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new AssertionError("Language file not found: " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
