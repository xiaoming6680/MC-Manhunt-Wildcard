package com.xiaoming.hunterwildcard.client.music;

import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.console.Ui;
import com.xiaoming.hunterwildcard.client.hud.DuelHud;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.game.RoundMoments;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.SyncConfigPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The music of a running round, from the mod's own tracks: none most of the time, so the chase keeps the game's own
 * sounds and music, and a track at the moments that carry the round (private builds only; without the music the
 * director stays silent).
 *
 * <ul>
 * <li>A duel, for its two fighters and whoever watches from the stands: the entrance track, from the countdown to the
 * decision ({@link MusicDirector.Scene#DUEL}).</li>
 * <li>The End, once the first runner gets there: the title's entrance building up to its drop and then the title loop,
 * until the round ends ({@link MusicDirector.Scene#FINALE}).</li>
 * <li>The late game and the last runner left: the lobby loop, quieter, for {@value #TENSION_MS} ms
 * ({@link MusicDirector.Scene#TENSION}).</li>
 * </ul>
 *
 * <p>A duel goes before the End, the End before the quieter stretch. The round's result plays its own track
 * ({@code Banners}); the tutorial, when opened during a round, keeps its own music.</p>
 */
public final class RoundMusic {
    static final long TENSION_MS = 120_000L;
    private static final List<MusicDirector.Scene> SCENES =
            List.of(MusicDirector.Scene.DUEL, MusicDirector.Scene.FINALE, MusicDirector.Scene.TENSION);

    private static boolean finale;
    private static long tensionUntil = -1L;

    private RoundMusic() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
    }

    /** A turning point of the round arrived ({@link RoundMoments}). */
    public static void moment(String kind) {
        if (!running()) {
            return;
        }
        switch (kind) {
            case RoundMoments.END -> finale = true;
            case RoundMoments.LATE_GAME, RoundMoments.LAST_RUNNER -> tensionUntil = Ui.now() + TENSION_MS;
            default -> {
            }
        }
    }

    /** The scene the round asks for now, or NONE. */
    public static MusicDirector.Scene wanted() {
        if (!running()) {
            finale = false;
            tensionUntil = -1L;
            return MusicDirector.Scene.NONE;
        }
        int duel = DuelHud.phase();
        if ((duel == 1 || duel == 2) && DuelHud.involved()) {
            return MusicDirector.Scene.DUEL;
        }
        if (finale) {
            return MusicDirector.Scene.FINALE;
        }
        return Ui.now() < tensionUntil ? MusicDirector.Scene.TENSION : MusicDirector.Scene.NONE;
    }

    private static void tick() {
        MusicDirector.Scene want = wanted();
        for (MusicDirector.Scene scene : SCENES) {
            if (scene != want) {
                MusicDirector.end(scene);
            }
        }
        if (want != MusicDirector.Scene.NONE && MusicDirector.requested() != MusicDirector.Scene.INTRO) {
            MusicDirector.cue(want);
        }
    }

    private static boolean running() {
        SyncConfigPayload sync = ClientGameStatus.latest();
        return sync != null && sync.gameState() == GameState.RUNNING;
    }
}
