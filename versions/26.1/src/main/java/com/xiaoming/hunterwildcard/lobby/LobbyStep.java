package com.xiaoming.hunterwildcard.lobby;

/** The steps of the lobby, in order; the host moves everyone from one to the next. */
public enum LobbyStep {
    SIDES,
    FORMAT,
    CARDS,
    PARAMS,
    READY;

    public static LobbyStep of(int ordinal) {
        LobbyStep[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, ordinal))];
    }

    public LobbyStep moved(int direction) {
        return of(ordinal() + Integer.signum(direction));
    }
}
