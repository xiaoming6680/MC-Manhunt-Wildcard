package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.CardPreview;
import com.xiaoming.hunterwildcard.client.console.ConsoleScreen;
import com.xiaoming.hunterwildcard.client.console.RulesDraft;
import com.xiaoming.hunterwildcard.client.console.ShopScreen;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.lobby.LobbyScreen;
import com.xiaoming.hunterwildcard.client.shop.ShopPickScreen;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.shop.ShopCatalog;
import com.xiaoming.hunterwildcard.shop.ShopItems;
import com.xiaoming.hunterwildcard.util.HunterWildcardText;
import com.xiaoming.hunterwildcard.util.ModItems;
import com.xiaoming.hunterwildcard.wildcard.WildcardCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.lwjgl.glfw.GLFW;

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
 * description and every answer to a purchase);</li>
 * <li>every page of the console in a 1920×1080 window, the size the README's pictures are taken at: nothing drawn on
 * it is cut ({@link #console}); every page also in an 854×480 window.</li>
 * </ul>
 *
 * <p>The last three read names and descriptions through the game's language, in a world ({@link #translated},
 * {@link #console}).</p>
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
    /** The runners' and the hunters' goal shown together while the console is checked: each goal of each side once. */
    private static final List<String[]> GOALS = List.of(new String[]{"DRAGON", "ALL"}, new String[]{"SURVIVE", "ANY"},
            new String[]{"COLLECT", "KILLS"}, new String[]{"REACH", "ALL"});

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

    /** The windows the console is checked in: the size the README's pictures are taken at, and the smallest the launcher offers. */
    private static final int[][] CONSOLE_WINDOWS = {{1920, 1080}, {854, 480}};

    /**
     * Every page of the console in each language, in a 1920×1080 and an 854×480 window (a GUI 480 by 270 and 427 by
     * 240): no text drawn on it is cut ({@link Ui#recordCuts}). The match and rules pages are checked with each goal of
     * each side (the rules page with limited hunter respawns once); the wildcard page is scrolled through so that every
     * card's face is drawn ({@link #wildCards}); the result page shows {@link ConsoleClientGameTest#madeUpRound}.
     * Elsewhere the mouse rests in the top left corner, over nothing, but on entering the wildcard page in the window's
     * middle, on a card; the configuration and the round are put back afterwards, and the game is left in English in a
     * 1920×1080 window.
     */
    static void console(ClientGameTestContext c) {
        List<String> cut = new ArrayList<>();
        for (String language : LANGUAGES) {
            ShopTestKit.setLanguage(c, language);
            for (int[] size : CONSOLE_WINDOWS) {
                c.getInput().resizeWindow(size[0], size[1]);
                c.waitTicks(10);
                // The small window's pages are screenshotted too: overlaps are not cuts, so they are looked at.
                consolePages(c, cut, size[0] == 1920 ? language : language + " " + size[0] + "x" + size[1],
                        size[0] == 1920 ? null : "console-" + size[0] + "-" + language);
            }
            c.getInput().resizeWindow(1920, 1080);
            c.waitTicks(10);
        }
        ShopTestKit.setLanguage(c, "en_us");
        report(cut);
    }

    /** Every page of a console opened in the window as it is, each text cut noted with {@code where} and the page. */
    private static void consolePages(ClientGameTestContext c, List<String> cut, String where, String shot) {
        AtomicReference<HunterWildcardPackets.RoundDetailsPayload> round = new AtomicReference<>();
        ModConfig base = new ModConfig();
        c.runOnClient(client -> client.setScreen(ConsoleScreen.open()));
        c.waitTicks(40);
        // Opening the console puts the mouse in the window's middle, where on the rules page a tooltip would cover rows.
        double[] middle = c.computeOnClient(client -> new double[]{client.getWindow().getWidth() / 2.0, client.getWindow().getHeight() / 2.0});
        c.getInput().setCursorPos(0, 0);
        // The match page reads the server's rules (the client's copy of them), the rules page the edited draft.
        c.runOnClient(client -> base.copyFrom(RulesDraft.base()));
        for (String[] goal : GOALS) {
            c.runOnClient(client -> {
                RulePresets.setRunnerWin(RulesDraft.base(), goal[0]);
                RulePresets.setHunterWin(RulesDraft.base(), goal[1]);
            });
            record(c, cut, where + " match " + goal[0] + "/" + goal[1]);
            screenshot(c, shot, "match-" + goal[0].toLowerCase(java.util.Locale.ROOT));
        }
        c.runOnClient(client -> RulesDraft.base().copyFrom(base));
        c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
        c.waitTicks(40);
        rulesPage(c, cut, where + " rules");
        screenshot(c, shot, "rules");
        // Back in the middle the mouse rests on a card, whose enlarged copy the picture shows above the draft bar.
        c.getInput().setCursorPos(middle[0], middle[1]);
        c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
        c.waitTicks(40);
        screenshot(c, shot, "wild");
        wildCards(c, cut, where + " wild");
        c.getInput().pressKey(GLFW.GLFW_KEY_TAB);
        c.waitTicks(40);
        record(c, cut, where + " display");
        screenshot(c, shot, "display");
        c.runOnClient(client -> {
            round.set(ClientGameStatus.details);
            ClientGameStatus.details = ConsoleClientGameTest.madeUpRound();
            ((ConsoleScreen) client.screen).showTab("result");
        });
        c.waitTicks(60);
        record(c, cut, where + " result");
        screenshot(c, shot, "result");
        c.runOnClient(client -> {
            client.setScreen(null);
            ClientGameStatus.details = round.get();
        });
        c.waitTicks(5);
    }

    /** A screenshot named {@code shot}-{@code page}, when {@code shot} is set. */
    private static void screenshot(ClientGameTestContext c, String shot, String page) {
        if (shot != null) {
            c.takeScreenshot(shot + "-" + page);
        }
    }

    /**
     * The rules page of the open console with each goal of each side (and limited hunter respawns once), each noted
     * with {@code where}; the draft is put back afterwards.
     */
    static void rulesPage(ClientGameTestContext c, List<String> cut, String where) {
        for (String[] goal : GOALS) {
            c.runOnClient(client -> {
                RulesDraft.setRunnerWin(goal[0]);
                RulesDraft.setHunterWin(goal[1]);
                RulesDraft.setHunterResp("ANY".equals(goal[1]) ? "LIM" : "INF");
            });
            record(c, cut, where + " " + goal[0] + "/" + goal[1]);
        }
        c.runOnClient(client -> RulesDraft.revert());
    }

    /**
     * The wildcard page, scrolled from the top two notches at a time with the mouse on the grid until every card has
     * been drawn, so that each card's name is checked once; scrolled back afterwards, the mouse in the top left corner.
     */
    private static void wildCards(ClientGameTestContext c, List<String> cut, String where) {
        List<String> ids = WildcardCatalog.CARDS.stream().map(WildcardCatalog.Card::id).toList();
        double[] at = c.computeOnClient(client -> {
            int[] r = ((ConsoleScreen) client.screen).hitRect("card:" + ids.getFirst());
            if (r == null) {
                throw new AssertionError("The wildcard page shows its first card at the top");
            }
            double k = client.getWindow().getGuiScale();
            return new double[]{(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        c.getInput().setCursorPos(at[0], at[1]);
        Set<String> drawn = new HashSet<>();
        Set<String> here = new LinkedHashSet<>();
        for (int i = 0; i < 20 && drawn.size() < ids.size(); i++) {
            List<String> seen = new ArrayList<>();
            record(c, seen, where);
            here.addAll(seen);
            drawn.addAll(c.computeOnClient(client -> ids.stream()
                    .filter(id -> ((ConsoleScreen) client.screen).hitRect("card:" + id) != null).toList()));
            c.getInput().scroll(-2);
        }
        if (drawn.size() < ids.size()) {
            throw new AssertionError("Scrolled through, the wildcard page draws every card: " + drawn.size() + " of " + ids.size());
        }
        cut.addAll(here);
        c.getInput().scroll(40);
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(10);
    }

    /** The texts cut on the screen open now, each noted with {@code where}. */
    static List<String> cuts(ClientGameTestContext c, String where) {
        List<String> cut = new ArrayList<>();
        record(c, cut, where);
        return cut;
    }

    /** The texts cut in a few frames drawn after what changed has settled, each noted with {@code where}. */
    private static void record(ClientGameTestContext c, List<String> cut, String where) {
        c.waitTicks(10);
        c.runOnClient(client -> Ui.recordCuts());
        c.waitTicks(3);
        c.runOnClient(client -> Ui.recordedCuts().forEach(text -> cut.add(where + ": " + text)));
    }

    /** Fails with every text in {@code cut}, if there is any. */
    static void report(List<String> cut) {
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
