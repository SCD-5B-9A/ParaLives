package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;
import com.paralives.engine.network.CoopMessage;
import com.paralives.engine.network.CoopSession;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Puzzle channel over the LAN connection: events travel as {@link CoopMessage.PuzzleEvent}s.
 * Incoming events are delivered from {@link CoopSession#tick}, i.e. on the Swing thread.
 *
 * <p>The channel can be created before the session exists and {@link #attach attached} later;
 * events sent while detached are dropped (puzzles resynchronise when a view opens).
 */
public final class LanPuzzleChannel implements PuzzleChannel {
    private final PlayerId localPlayer;
    private final Map<String, Listener> listeners = new HashMap<>();
    private CoopSession session;

    /** Creates a detached channel for the king controlled on this machine. */
    public LanPuzzleChannel(PlayerId localPlayer) {
        this.localPlayer = Objects.requireNonNull(localPlayer, "localPlayer");
    }

    /** Connects the channel to a session; incoming puzzle events start flowing to listeners. */
    public void attach(CoopSession coopSession) {
        this.session = coopSession;
        if (coopSession != null) {
            coopSession.setPuzzleEventListener(this::deliver);
        }
    }

    private void deliver(CoopMessage.PuzzleEvent event) {
        Listener listener = listeners.get(event.puzzleId());
        if (listener != null) {
            listener.onPuzzleEvent(partner(), event.type(), event.payload());
        }
    }

    private PlayerId partner() {
        return localPlayer == PlayerId.PLAYER_A ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
    }

    @Override
    public boolean isLocal(PlayerId player) {
        return player == localPlayer;
    }

    @Override
    public void send(String puzzleId, String type, String payload) {
        if (session != null) {
            session.sendPuzzleEvent(new CoopMessage.PuzzleEvent(puzzleId, type, payload == null ? "" : payload));
        }
    }

    @Override
    public void subscribe(String puzzleId, Listener listener) {
        listeners.put(Objects.requireNonNull(puzzleId, "puzzleId"), Objects.requireNonNull(listener, "listener"));
    }
}
