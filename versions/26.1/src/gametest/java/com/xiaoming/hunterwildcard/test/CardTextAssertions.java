package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiaoming.hunterwildcard.client.console.CardPreview;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.lobby.LobbyScreen;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.Font;

/**
 * Every card of the catalogue has its text in both languages: the name and the short description of the HUD and the
 * draw overlay, and the console's full description in the enlarged card. A missing key shows as the raw key in game,
 * and the game's English fallback would hide a key missing only in Chinese, so the files are read directly.
 *
 * <p>The short description also has to show whole, in the reveal and on the current card, at their narrowest: the
 * smallest GUI width the game picks by itself and the narrowest card. So does the full description in the enlarged
 * card of the console and the lobby, above the lobby's bottom bar on the lowest GUI the game picks by itself, under
 * the card's big-event or encounter note. A cut one ends in an ellipsis.</p>
 */
final class CardTextAssertions {
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");
    /** The game keeps the scaled GUI at least this wide and this high when it picks the scale itself. */
    private static final int MIN_GUI_WIDTH = 320;
    private static final int MIN_GUI_HEIGHT = 240;

    private CardTextAssertions() {
    }

    static void run(ClientGameTestContext c) {
        keys();
        percents();
        joins();
        c.runOnClient(client -> whole(client.font));
    }

    private static void keys() {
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

    /**
     * Every per cent sign in the mod's strings is a placeholder ({@code %s}, {@code %1$s}) or a written-out one
     * ({@code %%}): the game formats a string even without arguments, and a bare one shows "Format error" instead.
     */
    private static void percents() {
        List<String> bare = new ArrayList<>();
        for (String language : LANGUAGES) {
            for (var entry : load(language).entrySet()) {
                String rest = entry.getValue().getAsString().replace("%%", "").replaceAll("%(\\d+\\$)?s", "");
                if (rest.indexOf('%') >= 0) {
                    bare.add(language + " " + entry.getKey());
                }
            }
        }
        if (!bare.isEmpty()) {
            throw new AssertionError("Bare per cent sign (" + bare.size() + "): " + String.join(", ", bare));
        }
    }

    /**
     * No string joins pieces of information with a middle dot or a bar: they are written as a sentence, with commas,
     * semicolons or colons. Only the old screens' footer separator is a bar on its own.
     */
    private static void joins() {
        List<String> joined = new ArrayList<>();
        for (String language : LANGUAGES) {
            for (var entry : load(language).entrySet()) {
                String text = entry.getValue().getAsString();
                if (!entry.getKey().equals("hunterwildcard.screen.footer.separator") && (text.contains("·") || text.contains(" | "))) {
                    joined.add(language + " " + entry.getKey());
                }
            }
        }
        if (!joined.isEmpty()) {
            throw new AssertionError("Information joined with a dot or a bar (" + joined.size() + "): " + String.join(", ", joined));
        }
    }

    private static void whole(Font font) {
        List<String> cut = new ArrayList<>();
        for (String language : LANGUAGES) {
            JsonObject strings = load(language);
            for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
                String text = strings.get("hunterwildcard.wildcard." + card.id() + ".description").getAsString();
                if (!shown(text, WildcardDrawOverlay.revealLines(font, MIN_GUI_WIDTH, text))) {
                    cut.add(language + " reveal " + card.id());
                }
                if (!shown(text, WildcardDrawOverlay.cardLines(font, WildcardDrawOverlay.MIN_CARD_WIDTH, text))) {
                    cut.add(language + " card " + card.id());
                }
                String desc = strings.get("hunterwildcard.console.card." + card.id() + ".desc").getAsString();
                String note = card.event() ? strings.get("hunterwildcard.console.wild.event_note").getAsString()
                        : card.encounter() ? strings.get("hunterwildcard.console.wild.encounter_note").getAsString() : "";
                if (!shown(desc, CardPreview.descLines(font, desc, note, MIN_GUI_HEIGHT - LobbyScreen.BAR_H))) {
                    cut.add(language + " enlarged " + card.id());
                }
            }
        }
        if (!cut.isEmpty()) {
            throw new AssertionError("Card description cut (" + cut.size() + "): " + String.join(", ", cut));
        }
    }

    /** True when the lines hold the whole text; wrapping only drops the spaces it breaks at. */
    private static boolean shown(String text, List<String> lines) {
        return String.join("", lines).replace(" ", "").equals(text.replace(" ", ""));
    }

    /**
     * The mod's strings in one language, read from the JAR (not through resource packs); {@link TextWrapAssertions}
     * reads them too.
     */
    static JsonObject load(String language) {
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
