package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import com.xiaoming.hunterwildcard.client.console.CardFace;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.lobby.LobbyClient;
import com.xiaoming.hunterwildcard.client.lobby.LobbyEntrance;
import com.xiaoming.hunterwildcard.client.lobby.LobbyScreen;
import com.xiaoming.hunterwildcard.client.music.MusicDirector;
import com.xiaoming.hunterwildcard.client.music.Track;
import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RunnerVictoryType;
import com.xiaoming.hunterwildcard.lobby.LobbyManager;
import com.xiaoming.hunterwildcard.lobby.LobbyParam;
import com.xiaoming.hunterwildcard.lobby.LobbyStep;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload.Kind;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import com.xiaoming.hunterwildcard.team.PlayerRole;
import com.xiaoming.hunterwildcard.wildcard.WildcardIds;
import com.xiaoming.hunterwildcard.wildcard.WildcardManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The lobby ({@code HW_LOBBY_TEST_ONLY=1} runs only this). The test client is the host; five stand-in players
 * ({@link TestBots}) are the other members and act through {@link LobbyManager#act}, as their clients would.
 *
 * <p>Checked: a host without operator rights hands the lobby to the operator online; a member who is not an operator
 * cannot cancel it, the host can, and the rules stay as they were; the screen pops up for the host, stays closed after
 * the host closes it until the countdown starts, and a member who joins late is in the next snapshot; a click on a
 * member in a side's column picks that member; votes and the host's decisions on every step reach the client; the mouse
 * on a card shows its description with the hover sound, and a click on it chimes; a start without runners goes back
 * to the sides step; when the countdown runs out the decisions are in the config, the bans hold for this round only
 * and the screen closes. Every step is screenshotted while it comes in and once settled, at the default size and in a
 * small window.</p>
 */
public final class LobbyClientGameTest implements FabricClientGameTest {
    private static final String[] NAMES = {"Alex", "Steve", "Kai", "Noor", "Mira"};
    /** Ticks after a change for the screen to finish its entrance or wipe. */
    private static final int SETTLE = 30;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (TestOnly.skip("HW_LOBBY_TEST_ONLY")) {
            return;
        }
        c.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = c.worldBuilder()
                .adjustSettings(creator -> {
                    creator.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                    creator.setAllowCommands(true);
                })
                .create()) {
            world.getClientLevel().waitForChunksRender();
            TestServerContext server = world.getServer();
            server.runCommand("time set 6000");
            server.runCommand("gamerule advance_time false");
            setLanguage(c, "zh_cn");
            ModConfig saved = server.computeOnServer(s -> copy(GameManager.getInstance().getConfig()));
            List<ServerPlayer> bots = server.computeOnServer(LobbyClientGameTest::addBots);
            try {
                hostHandover(c, server, bots);
                cancel(c, server, bots, saved);
                round(c, server, bots);
            } finally {
                server.runOnServer(s -> {
                    GameManager game = GameManager.getInstance();
                    LobbyManager.getInstance().cancel(s);
                    if (game.getState() != GameState.WAITING) {
                        game.stop(s.createCommandSourceStack());
                        HunterWildcardPackets.syncAll(s);
                    }
                    for (ServerPlayer bot : bots) {
                        if (s.getPlayerList().getPlayer(bot.getUUID()) != null) {
                            TestBots.remove(s, bot);
                        }
                        game.getTeamManager().remove(bot.getUUID());
                    }
                    game.getTeamManager().remove(player(s).getUUID());
                    game.applyConfig(saved);
                    game.saveConfig();
                });
                c.runOnClient(client -> client.setScreen(null));
                c.waitTicks(5);
            }
            setLanguage(c, "en_us");
        }
    }

    /**
     * Opened with a stand-in as host, who is no operator: on the next tick the test client, an operator, takes over. The
     * screen pops up with the entrance, and a click during it goes straight to its parting.
     */
    private static void hostHandover(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots) {
        server.runOnServer(s -> check(LobbyManager.getInstance().open(bots.getFirst()) == null, "The lobby opens"));
        waitFor(c, "the lobby screen to pop up", client -> client.screen instanceof LobbyScreen, 40);
        long before = c.computeOnClient(LobbyClientGameTest::entranceMs);
        check(before >= 0 && before < LobbyEntrance.PART_AT, "The lobby screen opens with its entrance: " + before + " ms in");
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
        long after = c.computeOnClient(LobbyClientGameTest::entranceMs);
        check(after >= LobbyEntrance.PART_AT, "A click during the entrance skips to its parting: " + after + " ms in");
        waitFor(c, "the entrance to end", client -> client.screen instanceof LobbyScreen lobby && !lobby.entering(), 20);
        UUID me = server.computeOnServer(s -> player(s).getUUID());
        waitFor(c, "the host to pass to the operator online", client -> {
            LobbyStatePayload state = LobbyClient.state();
            return state != null && me.equals(state.host()) && !state.notice().isEmpty();
        }, 40);
    }

    /** A member who is no operator cannot cancel; the host can, the screen closes and the rules stay as they were. */
    private static void cancel(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, ModConfig saved) {
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            lobby.act(bots.get(1), new LobbyActionPayload(Kind.CANCEL));
            check(lobby.isOpen(), "A member who is not an operator cannot cancel the lobby");
            lobby.act(player(s), new LobbyActionPayload(Kind.DECIDE_FORMAT, 0));
            lobby.act(player(s), new LobbyActionPayload(Kind.CANCEL));
            check(!lobby.isOpen(), "The host cancels the lobby");
            check(GameManager.getInstance().getConfig().runnerVictoryType.equals(saved.runnerVictoryType)
                    && GameManager.getInstance().getConfig().wildcardPace.equals(saved.wildcardPace),
                    "Cancelling leaves the rules as they were");
        });
        waitFor(c, "the client to learn the lobby closed",
                client -> !LobbyClient.isOpen() && !(client.screen instanceof LobbyScreen), 40);
        if (c.computeOnClient(client -> MusicDirector.available())) {
            waitFor(c, "the lobby music to stop", client -> MusicDirector.voices().isEmpty(), 80);
        }
    }

    /** The whole way from opening to the round, one step at a time. */
    private static void round(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots) {
        server.runOnServer(s -> check(LobbyManager.getInstance().open(player(s)) == null, "The lobby opens again"));
        waitFor(c, "the lobby screen to pop up", client -> client.screen instanceof LobbyScreen, 40);
        boolean music = c.computeOnClient(client -> MusicDirector.available());
        if (music) {
            // The entrance music comes in from silence under the screen's entrance.
            float early = c.computeOnClient(client -> mainGain(Track.LOBBY_IN));
            check(early < 0.6F, "The lobby's entrance music fades in from silence: " + early + " as the screen pops up");
        }
        waitFor(c, "the entrance's title to land", client -> entranceMs(client) >= 450, 40);
        c.takeScreenshot("lobby-entrance");
        waitFor(c, "the entrance to part", client -> entranceMs(client) >= LobbyEntrance.PART_AT + 60, 40);
        c.takeScreenshot("lobby-entrance-part");
        waitFor(c, "the entrance to end", client -> client.screen instanceof LobbyScreen lobby && !lobby.entering(), 40);
        c.takeScreenshot("lobby-sides-entering");
        if (music) {
            waitFor(c, "the lobby entrance music to start", client -> playing(Track.LOBBY_IN), 100);
            waitFor(c, "the lobby's entrance music to reach its full level", client -> mainGain(Track.LOBBY_IN) >= 0.95F, 80);
        }
        c.waitTicks(SETTLE);
        check(c.computeOnClient(client -> LobbyClient.state().members().size()) == 6, "All six players are members");

        List<String> cut = new ArrayList<>();
        sides(c, server, bots, cut);
        format(c, server, bots, cut);
        cards(c, server, bots, cut);
        params(c, server, bots, cut);
        ready(c, server, bots, cut);
    }

    /**
     * The texts cut on the step open now, in Chinese and then in English, added to {@code cut}; the English screen is
     * screenshotted as {@code shot} with {@code -en}, and the round goes on in Chinese.
     */
    private static void whole(ClientGameTestContext c, String step, String shot, List<String> cut) {
        cut.addAll(TextFitAssertions.cuts(c, "zh_cn lobby " + step));
        setLanguage(c, "en_us");
        c.waitTicks(SETTLE);
        cut.addAll(TextFitAssertions.cuts(c, "en_us lobby " + step));
        c.takeScreenshot(shot + "-en");
        setLanguage(c, "zh_cn");
        c.waitTicks(SETTLE);
    }

    private static void sides(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, List<String> cut) {
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            lobby.act(player(s), new LobbyActionPayload(Kind.SIDE, "hunter", 0));
            lobby.act(bots.get(0), new LobbyActionPayload(Kind.SIDE, "runner", 0));
            lobby.act(bots.get(1), new LobbyActionPayload(Kind.SIDE, "hunter", 0));
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.SIDE, "runner", 0));
            lobby.act(bots.get(3), new LobbyActionPayload(Kind.SIDE, "none", 0));
            lobby.act(player(s), new LobbyActionPayload(Kind.ASSIGN, 0, "runner", bots.get(4).getUUID()));
        });
        waitFor(c, "the sides to reach the client", client -> count(LobbyClient.state(), "runner") == 3
                && count(LobbyClient.state(), "hunter") == 2 && count(LobbyClient.state(), "none") == 1, 40);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-sides");
        whole(c, "sides", "lobby-sides", cut);
        String host = c.computeOnClient(client -> client.player.getGameProfile().name());
        check(c.computeOnClient(client -> Ui.skinFace(host) && Ui.skinFace(NAMES[0])),
                "The members' faces are their skins: they are on the player list");
        check(c.computeOnClient(client -> !Ui.skinFace("Nobody_Here") && !Ui.skinFace("")),
                "A name no player has keeps the face made from the name");

        // The host picks a member from a side's column: a click on the row picks that member, a second click lets go.
        UUID runner = bots.getFirst().getUUID();
        cursorOn(c, "col:" + runner);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
        check(runner.equals(c.computeOnClient(client -> client.screen instanceof LobbyScreen lobby ? lobby.selectedMember() : null)),
                "A click on a member in a side's column picks that member");
        cursorOn(c, "col:" + runner);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
        check(c.computeOnClient(client -> client.screen instanceof LobbyScreen lobby && lobby.selectedMember() == null),
                "A second click on the picked member lets go");
        c.getInput().setCursorPos(0, 0);

        // A member closes the screen: it stays closed while the lobby changes, the HUD line says how to get back.
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitTicks(3);
        server.runOnServer(s -> LobbyManager.getInstance().act(bots.get(3), new LobbyActionPayload(Kind.SIDE, "hunter", 0)));
        c.waitTicks(10);
        check(c.computeOnClient(client -> !(client.screen instanceof LobbyScreen)), "A closed lobby screen stays closed");
        c.takeScreenshot("lobby-hud-hint");
        c.runOnClient(LobbyClient::reopen);
        waitFor(c, "the panel key to open the lobby again", client -> client.screen instanceof LobbyScreen, 10);

        // A late joiner is in the next snapshot.
        ServerPlayer late = server.computeOnServer(s -> TestBots.add(s, "Late", PlayerRole.RUNNER, player(s).position().add(0, 0, 20)));
        waitFor(c, "the late joiner to be a member", client -> LobbyClient.state().members().size() == 7, 20);
        server.runOnServer(s -> {
            TestBots.remove(s, late);
            GameManager.getInstance().getTeamManager().remove(late.getUUID());
        });
        waitFor(c, "the member who left to be gone", client -> LobbyClient.state().members().size() == 6, 20);
    }

    private static void format(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, List<String> cut) {
        step(c, server, LobbyStep.FORMAT, "lobby-format");
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            lobby.act(bots.get(0), new LobbyActionPayload(Kind.VOTE_FORMAT, 2));
            lobby.act(bots.get(1), new LobbyActionPayload(Kind.VOTE_FORMAT, 2));
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.VOTE_FORMAT, 1));
            lobby.act(bots.get(3), new LobbyActionPayload(Kind.VOTE_FORMAT, 4));
            // Votes are a member's own: one who is not host cannot decide.
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.DECIDE_FORMAT, 1));
            lobby.act(player(s), new LobbyActionPayload(Kind.MAJORITY));
        });
        waitFor(c, "the format with the most votes to be taken", client -> LobbyClient.state().format() == 2, 20);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-format");
        whole(c, "format", "lobby-format", cut);
    }

    private static void cards(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, List<String> cut) {
        List<String> enabled = server.computeOnServer(s -> {
            GameManager game = GameManager.getInstance();
            return game.getWildcardManager().getRuleStatuses(game.getConfig()).stream()
                    .filter(WildcardManager.WildcardStatus::enabled).map(WildcardManager.WildcardStatus::name).toList();
        });
        check(enabled.size() >= 7, "Enough cards are enabled to vote on: " + enabled.size());
        step(c, server, LobbyStep.CARDS, "lobby-cards");
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            for (int i = 0; i <= LobbyManager.MAX_BAN_VOTES; i++) {
                // The vote after the limit is refused.
                lobby.act(bots.get(0), new LobbyActionPayload(Kind.VOTE_BAN, enabled.get(i), 1));
            }
            lobby.act(bots.get(1), new LobbyActionPayload(Kind.VOTE_BAN, enabled.get(1), 1));
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.VOTE_BAN, enabled.get(1), 1));
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.VOTE_BAN, "no_such_card", 1));
            // The host bans any number of cards: six here.
            for (int i = 1; i <= 6; i++) {
                lobby.act(player(s), new LobbyActionPayload(Kind.DECIDE_BAN, enabled.get(i), 1));
            }
        });
        List<String> banned = enabled.subList(1, 7);
        waitFor(c, "the host's six bans to reach the client", client -> LobbyClient.state().bans().equals(banned), 20);
        LobbyStatePayload state = c.computeOnClient(client -> LobbyClient.state());
        UUID first = bots.getFirst().getUUID();
        check(state.members().stream().filter(m -> m.id().equals(first)).findFirst().orElseThrow().bans().size()
                == LobbyManager.MAX_BAN_VOTES, "A member's ban votes stop at " + LobbyManager.MAX_BAN_VOTES);
        // A member's hint on this step states that same limit.
        String hint = c.computeOnClient(client -> I18n.get("hunterwildcard.lobby.hint.member.cards", LobbyManager.MAX_BAN_VOTES));
        check(hint.contains(String.valueOf(LobbyManager.MAX_BAN_VOTES)),
                "A member's hint on the card step states the limit of " + LobbyManager.MAX_BAN_VOTES + " votes: " + hint);
        check(state.members().stream().noneMatch(m -> m.bans().contains("no_such_card")), "A card that does not exist cannot be voted on");
        // The screen opened over the world with the mouse in the window's middle, on a card: move it off the cards.
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-cards");
        // The cards are as wide as the language's longest name needs, in two lines when it has to.
        whole(c, "cards", "lobby-cards", cut);
        cardHover(c, enabled.getFirst());
        encounterCards(c, enabled.getFirst());
        smallWindow(c, "lobby-cards-small");
    }

    /**
     * Scrolled down, the list shows the encounter deck below the situation cards: Sneak Vanish and, in the row below,
     * Shadow Step and Loaner Gear (that row cut by the list's bottom edge), all with their icons whole, to check them;
     * scrolled back afterwards.
     */
    private static void encounterCards(ClientGameTestContext c, String firstCard) {
        // CardFace draws a card's icon 8 to 24 units below the card's top; hit areas are cut to the visible part of the list.
        int iconTop = 8;
        int iconBottom = 24;
        String vanish = "card:" + WildcardIds.SNEAK_FREEZE;
        String step = "card:" + WildcardIds.SHADOW_STEP;
        String loaner = "card:" + WildcardIds.LOANER_GEAR;
        cursorOn(c, "card:" + firstCard);
        c.getInput().scroll(-20);
        c.waitTicks(SETTLE);
        // From the end, back up a notch at a time until the icon of the upper card is below the top edge and that of the
        // lower card above the bottom edge: a notch (16 units) is less than the slack the two icons leave in the list.
        boolean shown = false;
        for (int i = 0; i < 12 && !shown; i++) {
            int[] up = lobbyRect(c, vanish);
            int[] down = lobbyRect(c, step);
            int cardH = c.computeOnClient(client -> CardFace.h());
            shown = up != null && down != null && up[3] - up[1] >= cardH - iconTop && down[3] - down[1] >= iconBottom;
            if (!shown) {
                c.getInput().scroll(1);
                c.waitTicks(5);
            }
        }
        check(shown, "Scrolled down, the list shows the icons of Sneak Vanish and, a row below, Shadow Step whole");
        int[] l = lobbyRect(c, loaner);
        check(l != null && l[3] - l[1] >= iconBottom, "Loaner Gear, in Shadow Step's row, shows its icon whole");
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(5);
        c.takeScreenshot("lobby-cards-encounter");
        cursorOn(c, step);
        c.getInput().scroll(20);
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(5);
    }

    /**
     * The mouse on a card shows its description beside it, with the hover sound; a click bans the card (the test
     * client is the host, so the click decides) with the decision's chime, and a second click lifts the ban again.
     */
    private static void cardHover(ClientGameTestContext c, String id) {
        List<String> played = new CopyOnWriteArrayList<>();
        SoundEventListener listener = (sound, events, range) -> played.add(sound.getIdentifier().toString());
        c.runOnClient(client -> client.getSoundManager().addListener(listener));
        try {
            cursorOn(c, "card:" + id);
            c.waitTicks(10);
            String shown = c.computeOnClient(client -> client.screen instanceof LobbyScreen lobby ? lobby.previewCard() : null);
            check(id.equals(shown), "The hovered card's description shows beside it: " + shown);
            check(played.contains("hunterwildcard:ui.hover"), "Moving onto a card plays the hover sound: " + played);
            c.takeScreenshot("lobby-cards-hover");
            played.clear();
            c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            waitFor(c, "the clicked ban to reach the client", client -> LobbyClient.state().bans().contains(id), 20);
            check(played.contains("hunterwildcard:ui.confirm"), "The host's decision on a card plays the confirm sound: " + played);
            c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            waitFor(c, "the ban to be lifted", client -> !LobbyClient.state().bans().contains(id), 20);
        } finally {
            c.runOnClient(client -> client.getSoundManager().removeListener(listener));
        }
        c.getInput().setCursorPos(0, 0);
        c.waitTicks(5);
    }

    /** The lobby's hit box {@code id} as registered in the last frame, cut to the visible part of its list; null when absent. */
    private static int[] lobbyRect(ClientGameTestContext c, String id) {
        return c.computeOnClient(client -> client.screen instanceof LobbyScreen lobby ? lobby.hitRect(id) : null);
    }

    /** Moves the mouse to the middle of the lobby's hit box {@code id}, as registered in the last frame. */
    private static void cursorOn(ClientGameTestContext c, String id) {
        double[] at = c.computeOnClient(client -> {
            int[] r = client.screen instanceof LobbyScreen lobby ? lobby.hitRect(id) : null;
            double k = client.getWindow().getGuiScale();
            return r == null ? null : new double[]{(r[0] + r[2]) / 2.0 * k, (r[1] + r[3]) / 2.0 * k};
        });
        check(at != null, "The box " + id + " is on the lobby screen");
        c.getInput().setCursorPos(at[0], at[1]);
        c.waitTicks(2);
    }

    private static void params(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, List<String> cut) {
        step(c, server, LobbyStep.PARAMS, "lobby-params");
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            lobby.act(bots.get(0), new LobbyActionPayload(Kind.VOTE_PARAM, LobbyParam.PREPARING.name(), 0));
            lobby.act(bots.get(1), new LobbyActionPayload(Kind.VOTE_PARAM, LobbyParam.PREPARING.name(), 0));
            lobby.act(bots.get(2), new LobbyActionPayload(Kind.VOTE_PARAM, LobbyParam.RUNNER_LIVES.name(), 3));
            lobby.act(bots.get(3), new LobbyActionPayload(Kind.VOTE_PARAM, LobbyParam.PACE.name(), 3));
            lobby.act(player(s), new LobbyActionPayload(Kind.MAJORITY));
            // The host overrides the vote on the pace: the format's pace stays.
            lobby.act(player(s), new LobbyActionPayload(Kind.DECIDE_PARAM, LobbyParam.PACE.name(), -1));
        });
        waitFor(c, "the parameters to reach the client", client -> LobbyClient.state().params().equals(List.of(0, 3, -1)), 20);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-params");
        whole(c, "params", "lobby-params", cut);
    }

    private static void ready(ClientGameTestContext c, TestServerContext server, List<ServerPlayer> bots, List<String> cut) {
        step(c, server, LobbyStep.READY, "lobby-ready");
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            for (int i = 0; i < 3; i++) {
                lobby.act(bots.get(i), new LobbyActionPayload(Kind.READY, 1));
            }
        });
        waitFor(c, "the ready members to reach the client",
                client -> LobbyClient.state().members().stream().filter(LobbyStatePayload.Member::ready).count() == 3, 20);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-ready");
        whole(c, "ready", "lobby-ready", cut);
        // Every step's line, hint and box shows whole in both languages; in the small window the ready step's summary
        // too (its line and the host's hint are only logged there).
        cut.addAll(smallBothLanguages(c, "lobby-ready-small", "hunterwildcard.lobby.step.ready.desc", "hunterwildcard.lobby.hint.host.ready"));
        TextFitAssertions.report(cut);

        // Without runners the start goes back to the sides step and says why.
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            for (ServerPlayer bot : bots) {
                lobby.act(player(s), new LobbyActionPayload(Kind.ASSIGN, 0, "hunter", bot.getUUID()));
            }
            lobby.act(player(s), new LobbyActionPayload(Kind.START));
        });
        waitFor(c, "a start without runners to go back to the sides step",
                client -> LobbyClient.state().step() == LobbyStep.SIDES.ordinal() && !LobbyClient.state().notice().isEmpty()
                        && LobbyClient.state().countdown() < 0, 20);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-need-runners");
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            for (int i : new int[] {0, 2, 4}) {
                lobby.act(player(s), new LobbyActionPayload(Kind.ASSIGN, 0, "runner", bots.get(i).getUUID()));
            }
            for (int i = 0; i < LobbyStep.READY.ordinal(); i++) {
                lobby.act(player(s), new LobbyActionPayload(Kind.STEP, 1));
            }
        });
        waitFor(c, "the host to step on to the ready step again", client -> LobbyClient.state().step() == LobbyStep.READY.ordinal(), 20);

        // The host starts the round and is not waited for: once every member on a side is ready, the start button starts
        // the countdown at once instead of asking to confirm a start with players not ready.
        server.runOnServer(s -> {
            LobbyManager lobby = LobbyManager.getInstance();
            for (ServerPlayer bot : bots) {
                lobby.act(bot, new LobbyActionPayload(Kind.READY, 1));
            }
        });
        waitFor(c, "every member to be ready", client -> LobbyClient.state().members().stream()
                .filter(m -> !m.id().equals(LobbyClient.state().host())).allMatch(LobbyStatePayload.Member::ready), 20);
        c.waitTicks(SETTLE);
        c.takeScreenshot("lobby-ready-all");
        cursorOn(c, "btn:start");
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitFor(c, "the start button to start the countdown at once", client -> LobbyClient.state().countdown() >= 0, 20);
        waitFor(c, "the countdown's own screen to cover the lobby",
                client -> client.screen instanceof LobbyScreen lobby && lobby.launching(), 5);
        server.runOnServer(s -> LobbyManager.getInstance().act(player(s), new LobbyActionPayload(Kind.STEP, -1)));
        waitFor(c, "the countdown to stop and the lobby to come back", client -> LobbyClient.state().countdown() < 0
                && client.screen instanceof LobbyScreen lobby && !lobby.launching(), 20);
        c.getInput().setCursorPos(0, 0);

        // The countdown: sides lock, the screen pops up again after it was closed.
        c.waitTicks(SETTLE);
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitTicks(3);
        server.runOnServer(s -> LobbyManager.getInstance().act(player(s), new LobbyActionPayload(Kind.START)));
        waitFor(c, "the countdown to pop the screen up again",
                client -> client.screen instanceof LobbyScreen && LobbyClient.state().countdown() == 3, 20);
        server.runOnServer(s -> LobbyManager.getInstance().act(bots.get(3), new LobbyActionPayload(Kind.SIDE, "runner", 0)));
        c.waitTicks(4);
        c.takeScreenshot("lobby-countdown-3");
        smallWindow(c, "lobby-countdown-small");
        if (c.computeOnClient(client -> MusicDirector.available())) {
            // What played drops back at once; the entrance comes in on a bar line and rises over its first bar.
            waitFor(c, "the countdown to bring back the entrance music", client -> playing(Track.LOBBY_IN), 60);
            float gain = c.computeOnClient(client -> mainGain(Track.LOBBY_IN));
            if (gain >= 0.9F) {
                throw new AssertionError("Lobby: the entrance music came in at level " + gain + " instead of fading in");
            }
        }
        waitFor(c, "the countdown to reach 1", client -> LobbyClient.state() != null && LobbyClient.state().countdown() == 1, 60);
        c.takeScreenshot("lobby-countdown-1");

        // The start: the start word on the lobby screen, then the screen folds shut and closes itself.
        waitFor(c, "the round to start with the start word on the lobby screen",
                client -> client.screen instanceof LobbyScreen lobby && lobby.going(), 40);
        c.takeScreenshot("lobby-launch-go");
        if (c.computeOnClient(client -> MusicDirector.available())) {
            waitFor(c, "the entrance music to reach its full level", client -> mainGain(Track.LOBBY_IN) >= 0.95F, 60);
        }

        waitFor(c, "the round to start and the screen to close",
                client -> !LobbyClient.isOpen() && !(client.screen instanceof LobbyScreen), 60);
        server.runOnServer(s -> {
            GameManager game = GameManager.getInstance();
            ModConfig config = game.getConfig();
            check(game.getState() == GameState.PREPARING, "The round started: " + game.getState());
            check(game.getTeamManager().getRole(bots.get(3)) == PlayerRole.HUNTER, "Sides were locked during the countdown");
            check(config.runnerVictoryType.equals(RunnerVictoryType.SURVIVE_TIME.name()), "The format decided is in the config");
            check(config.preparingSeconds == 30 && config.runnerLives == 5, "The parameters decided are in the config");
            check(config.wildcardPace.equals("STANDARD"), "A parameter left unchanged follows the format");
            check(game.getRoundBans().size() == 6, "The bans decided hold for this round: " + game.getRoundBans());
        });
        if (c.computeOnClient(client -> MusicDirector.available())) {
            waitFor(c, "the hunter's waiting music to follow the countdown music", client -> playing(Track.LOBBY_LOOP), 200);
        }
        server.runOnServer(s -> {
            GameManager game = GameManager.getInstance();
            game.stop(s.createCommandSourceStack());
            // As the stop command does: the clients learn the round is over.
            HunterWildcardPackets.syncAll(s);
            check(game.getRoundBans().isEmpty(), "The round's bans are gone when the round ends");
        });
        if (c.computeOnClient(client -> MusicDirector.available())) {
            waitFor(c, "the waiting music to stop with the round", client -> MusicDirector.voices().isEmpty(), 120);
        }
        HunterWildcardMod.LOGGER.info("Lobby test: every step passed");
    }

    /** The host steps on; the wipe is screenshotted coming in, the new step once it settled. */
    private static void step(ClientGameTestContext c, TestServerContext server, LobbyStep to, String shot) {
        server.runOnServer(s -> LobbyManager.getInstance().act(player(s), new LobbyActionPayload(Kind.STEP, 1)));
        waitFor(c, "the step " + to + " to reach the client", client -> LobbyClient.state().step() == to.ordinal(), 20);
        c.waitTicks(2);
        c.takeScreenshot(shot + "-wipe");
        c.waitTicks(SETTLE);
    }

    /**
     * The same screen in a small window (854 by 480, the smallest the launcher offers). The texts it cuts there are
     * logged rather than failed: only the ready step is held to the small window ({@link #smallBothLanguages}).
     */
    private static void smallWindow(ClientGameTestContext c, String shot) {
        c.getInput().resizeWindow(854, 480);
        c.waitTicks(10);
        List<String> cut = TextFitAssertions.cuts(c, shot);
        if (!cut.isEmpty()) {
            HunterWildcardMod.LOGGER.info("Lobby test: texts cut in the small window ({}): {}", cut.size(), String.join("; ", cut));
        }
        c.takeScreenshot(shot);
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(5);
    }

    /**
     * The texts cut on the screen open now in the small window, in Chinese and then in English, each language
     * screenshotted ({@code shot}, and {@code shot} with {@code -en}); the window is made large again and the round goes
     * on in Chinese. A cut part of the text of one of {@code loggedKeys} is logged instead of returned.
     */
    private static List<String> smallBothLanguages(ClientGameTestContext c, String shot, String... loggedKeys) {
        c.getInput().resizeWindow(854, 480);
        c.waitTicks(10);
        List<String> cut = smallCuts(c, "zh_cn " + shot, loggedKeys);
        c.takeScreenshot(shot);
        setLanguage(c, "en_us");
        c.waitTicks(SETTLE);
        cut.addAll(smallCuts(c, "en_us " + shot, loggedKeys));
        c.takeScreenshot(shot + "-en");
        setLanguage(c, "zh_cn");
        c.getInput().resizeWindow(1920, 1080);
        c.waitTicks(SETTLE);
        return cut;
    }

    /** The texts cut now, noted with {@code where}, but for those logged: the end of the text of one of {@code loggedKeys}. */
    private static List<String> smallCuts(ClientGameTestContext c, String where, String... loggedKeys) {
        List<String> logged = c.computeOnClient(client -> java.util.Arrays.stream(loggedKeys).map(I18n::get).toList());
        List<String> cut = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        for (String line : TextFitAssertions.cuts(c, where)) {
            String text = line.substring(where.length() + 2);
            (logged.stream().anyMatch(full -> full.endsWith(text)) ? kept : cut).add(line);
        }
        if (!kept.isEmpty()) {
            HunterWildcardMod.LOGGER.info("Lobby test: texts cut in the small window, not held there ({}): {}", kept.size(), String.join("; ", kept));
        }
        return cut;
    }

    private static List<ServerPlayer> addBots(MinecraftServer server) {
        Vec3 home = player(server).position().add(0.0, 0.0, 30.0);
        List<ServerPlayer> bots = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            ServerPlayer bot = TestBots.add(server, NAMES[i], PlayerRole.RUNNER, home.add(i * 2.0, 0.0, 0.0));
            GameManager.getInstance().setSide(bot, null);
            bots.add(bot);
        }
        return bots;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.getScoreboardName().equals("Late")
                && !List.of(NAMES).contains(p.getScoreboardName())).findFirst().orElseThrow();
    }

    private static ModConfig copy(ModConfig config) {
        ModConfig copy = new ModConfig();
        copy.copyFrom(config);
        return copy;
    }

    private static long count(LobbyStatePayload state, String role) {
        return state == null ? -1 : state.members().stream().filter(m -> m.role().equals(role)).count();
    }

    private static boolean playing(Track track) {
        return MusicDirector.voices().stream().anyMatch(v -> v.main() && v.track() == track && v.startedAt() != 0L);
    }

    /** Milliseconds since the lobby screen's entrance began; -1 without one or without a lobby screen. */
    private static long entranceMs(Minecraft client) {
        return client.screen instanceof LobbyScreen lobby ? lobby.entranceMs() : -1L;
    }

    /** The level of the track that carries the music, or 0 when another track carries it. */
    private static float mainGain(Track track) {
        return MusicDirector.voices().stream().filter(v -> v.main() && v.track() == track).map(v -> v.gain())
                .findFirst().orElse(0.0F);
    }

    private static void waitFor(ClientGameTestContext c, String what, Predicate<Minecraft> condition, int maxTicks) {
        for (int i = 0; i <= maxTicks; i++) {
            if (c.computeOnClient(condition::test)) {
                return;
            }
            c.waitTick();
        }
        throw new AssertionError("Lobby: timed out after " + maxTicks + " ticks waiting for " + what);
    }

    private static void setLanguage(ClientGameTestContext c, String code) {
        c.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        c.waitFor(client -> client.getOverlay() == null, 1200);
        c.waitTicks(5);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError("Lobby: " + message);
        }
    }
}
