package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.xiaoming.hunterwildcard.client.console.CardPreview;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.lobby.LobbyScreen;
import com.xiaoming.hunterwildcard.client.shop.ShopPickScreen;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.ModItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Texts that sit in a box of fixed width show whole in both languages, at the narrowest the box gets:
 *
 * <ul>
 * <li>the notice cards of the right-hand feed, beside the wildcard reveal: every title and every line under it,
 * wrapped;</li>
 * <li>the shop's pick list on the narrowest GUI the game picks by itself: the title, each choice's detail (the
 * situation cards' short descriptions among them), wrapped, and the footer;</li>
 * <li>the big-event and encounter notes of the enlarged card, at the width the card takes for each such card, above
 * the lobby's bottom bar on the lowest GUI;</li>
 * <li>the descriptions in the tooltips of the shop's and the wildcards' items, wrapped within the narrowest GUI;</li>
 * <li>the shop screen: each offer's name, side or category line and situation line on the narrowest card, and across
 * the narrowest content the earn rules, the empty-shop note and the lines under the grid (the hint, each offer's
 * description and every answer to a purchase).</li>
 * </ul>
 *
 * <p>The last two read names and descriptions through the game's language, in a world ({@link #translated}).</p>
 *
 * <p>Placeholders are filled with a five-letter name, the longest value most of them take. A cut text ends in an
 * ellipsis.</p>
 */
final class TextFitAssertions {
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");
    private static final String PREFIX = "hunterwildcard.";
    /** The game keeps the scaled GUI at least this wide and this high when it picks the scale itself. */
    private static final int MIN_GUI_WIDTH = 320;
    private static final int MIN_GUI_HEIGHT = 240;
    private static final String SAMPLE = "Steve";
    /** Feed texts that never reach a notice card: the victory result raises a banner, a kill is its own card. */
    private static final List<String> NOT_CARDS = List.of("hud.feedback.runner_victory.", "hud.feedback.hunter_victory.",
            "hud.feedback.reason.", "hud.feedback.ending.", "hud.feedback.versus");

    private TextFitAssertions() {
    }

    static void run(ClientGameTestContext c) {
        List<String> cut = new ArrayList<>();
        c.runOnClient(client -> {
            Font font = client.font;
            for (String language : LANGUAGES) {
                JsonObject strings = CardTextAssertions.load(language);
                feed(font, language, strings, cut);
                pick(font, language, strings, cut);
                notes(font, language, strings, cut);
            }
        });
        report(cut);
    }

    /**
     * The texts read through the game's language, in each language: the item tooltips and the shop screen. Item stacks
     * need a world, so this runs in one; it leaves the game in English.
     */
    static void translated(ClientGameTestContext c) {
        List<String> cut = new ArrayList<>();
        for (String language : LANGUAGES) {
            ShopTestKit.setLanguage(c, language);
            c.runOnClient(client -> {
                JsonObject strings = CardTextAssertions.load(language);
                lore(client.font, language, strings, cut);
                shop(client.font, language, strings, cut);
            });
        }
        ShopTestKit.setLanguage(c, "en_us");
        report(cut);
    }

    private static void report(List<String> cut) {
        if (!cut.isEmpty()) {
            throw new AssertionError("Text cut (" + cut.size() + "): " + String.join("; ", cut));
        }
    }

    /** Every line of an item's description within the narrowest GUI with a margin, and the whole of it shown. */
    private static void lore(Font font, String language, JsonObject strings, List<String> cut) {
        for (String key : strings.keySet()) {
            String id = key.substring(PREFIX.length());
            if (!(id.startsWith("item.shop.") || id.startsWith("item.card.")) || !id.endsWith(".lore")) {
                continue;
            }
            ItemStack stack = ModItems.describe(new ItemStack(ShopItems.DECOY),
                    HunterWildcardText.translatable(id, "99", "99", "99"), HunterWildcardText.translatable("item.shop.use_hint"));
            String text = strings.get(key).getAsString().replaceAll("%(\\d+\\$)?s", "99").replace("%%", "%");
            List<Component> lines = stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL);
            StringBuilder shown = new StringBuilder();
            boolean wide = false;
            for (Component line : lines.subList(1, lines.size())) {
                wide |= font.width(line) > MIN_GUI_WIDTH - 8;
                shown.append(line.getString());
            }
            if (wide || !shown.toString().replace(" ", "").contains(text.replace(" ", ""))) {
                cut.add(language + " lore " + id);
            }
        }
    }

    private static void shop(Font font, String language, JsonObject strings, List<String> cut) {
        int cw = ShopScreen.contentWidth(MIN_GUI_WIDTH);
        int card = IntStream.rangeClosed(cw, ShopScreen.MAX_W).map(ShopScreen::cardWidth).min().orElseThrow();
        String longest = "";
        for (ShopCatalog.Offer offer : ShopCatalog.OFFERS) {
            String name = ShopScreen.name(offer);
            longest = font.width(name) > font.width(longest) ? name : longest;
            if (!shown(name, ShopScreen.nameLines(font, name, card))) {
                cut.add(language + " shop name " + offer.id());
            }
            String when = Component.translatable(offer.whenKey()).getString();
            if (!shown(when, ShopScreen.whenLines(font, when, card))) {
                cut.add(language + " shop when " + offer.id());
            }
            String lore = Component.translatable(offer.loreKey()).getString();
            if (!shown(lore, ShopScreen.footerLines(font, lore, cw))) {
                cut.add(language + " shop description " + offer.id());
            }
            String limit = filled(strings, PREFIX + "console.shop.team_limit").replace(SAMPLE, String.valueOf(offer.limit()));
            String sub = offer.teamLimit() ? limit : filled(strings, PREFIX + "console.shop.cat." + offer.category());
            if (!ShopScreen.subLine(font, sub, card).equals(sub)) {
                cut.add(language + " shop line " + offer.id());
            }
        }
        for (String side : List.of("hunter", "runner")) {
            String only = filled(strings, PREFIX + "console.shop.only." + side);
            if (!ShopScreen.subLine(font, only, card).equals(only)) {
                cut.add(language + " shop line only " + side);
            }
        }
        String hint = filled(strings, PREFIX + "console.shop.footer");
        if (!shown(hint, ShopScreen.footerLines(font, hint, cw))) {
            cut.add(language + " shop hint");
        }
        String rules = ConsoleScreen.tr("console.shop.earn_rules", ShopCatalog.KILL_RUNNER_MIN, ShopCatalog.CATCH_UP_MULTIPLIER);
        if (!shown(rules, ShopScreen.rulesLines(font, rules, cw))) {
            cut.add(language + " shop earn rules");
        }
        String empty = filled(strings, PREFIX + "console.shop.empty");
        if (!shown(empty, ShopScreen.emptyLines(font, empty, cw))) {
            cut.add(language + " shop empty");
        }
        // Answers name the offer first; the longest name stands in for it, a number for the rest.
        List<String> answers = List.of("shop.bought.", "shop.error.", "console.shop.disabled", "console.shop.need_team",
                "console.shop.not_running", "console.shop.side_only", "console.shop.limit", "console.shop.team_limit_reached",
                "console.shop.need_points");
        for (String key : strings.keySet()) {
            String id = key.substring(PREFIX.length());
            if (answers.stream().noneMatch(id::startsWith)) {
                continue;
            }
            String text = strings.get(key).getAsString().replaceFirst("%(\\d+\\$)?s", longest).replaceAll("%(\\d+\\$)?s", "99");
            if (!shown(text, ShopScreen.statusLines(font, text, cw))) {
                cut.add(language + " shop answer " + id);
            }
        }
    }

    private static void feed(Font font, String language, JsonObject strings, List<String> cut) {
        int w = CombatFeed.MIN_BESIDE_REVEAL;
        for (String key : strings.keySet()) {
            String id = key.substring(PREFIX.length());
            boolean feed = id.startsWith("hud.feedback.") || id.startsWith("shop.notice.")
                    || id.equals("hud.objective.dimension_reached") || id.equals("hud.objective.distance_notice")
                    || id.equals("hud.objective.notice_title");
            if (!feed || NOT_CARDS.stream().anyMatch(id::startsWith)) {
                continue;
            }
            String text = filled(strings, key);
            if (id.endsWith(".title") || id.endsWith("_title")) {
                if (!shown(text, CombatFeed.titleLines(font, text, w))) {
                    cut.add(language + " feed title " + id);
                }
            } else if (!shown(text, CombatFeed.subLines(font, text, w))) {
                cut.add(language + " feed line " + id);
            }
        }
    }

    private static void pick(Font font, String language, JsonObject strings, List<String> cut) {
        for (String key : strings.keySet()) {
            String id = key.substring(PREFIX.length());
            String text = filled(strings, key);
            if (id.startsWith("shop.pick.") && id.endsWith(".title") && !ShopPickScreen.titleLine(font, text, MIN_GUI_WIDTH).equals(text)) {
                cut.add(language + " pick title " + id);
            }
            if (id.startsWith("shop.pick.") && id.endsWith(".detail") && !shown(text, ShopPickScreen.detailLines(font, text, MIN_GUI_WIDTH))) {
                cut.add(language + " pick detail " + id);
            }
            if (id.equals("shop.pick.footer") && !ShopPickScreen.footerFits(font, text, MIN_GUI_WIDTH)) {
                cut.add(language + " pick footer");
            }
        }
        for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
            String text = filled(strings, PREFIX + "wildcard." + card.id() + ".description");
            if (!shown(text, ShopPickScreen.detailLines(font, text, MIN_GUI_WIDTH))) {
                cut.add(language + " pick card " + card.id());
            }
        }
    }

    private static void notes(Font font, String language, JsonObject strings, List<String> cut) {
        int bottom = MIN_GUI_HEIGHT - LobbyScreen.BAR_H;
        for (WildcardCatalog.Card card : WildcardCatalog.CARDS) {
            if (!card.event() && !card.encounter()) {
                continue;
            }
            String note = filled(strings, PREFIX + (card.event() ? "console.wild.event_note" : "console.wild.encounter_note"));
            String desc = filled(strings, PREFIX + "console.card." + card.id() + ".desc");
            if (!shown(note, CardPreview.noteLines(font, desc, note, bottom))) {
                cut.add(language + " note " + card.id());
            }
        }
    }

    /** The string with every placeholder filled with {@link #SAMPLE} and every written-out per cent sign as one. */
    private static String filled(JsonObject strings, String key) {
        return strings.get(key).getAsString().replaceAll("%(\\d+\\$)?s", SAMPLE).replace("%%", "%");
    }

    /** True when the lines hold the whole text; wrapping only drops the spaces it breaks at. */
    private static boolean shown(String text, List<String> lines) {
        return String.join("", lines).replace(" ", "").equals(text.replace(" ", ""));
    }
}
