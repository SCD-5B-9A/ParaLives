package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

/**
 * Carries co-op puzzle events between the two kings, independent of how they are connected.
 *
 * <p>On a LAN game each laptop controls one king and events travel over the network
 * ({@link LanPuzzleChannel}). In split-screen both kings live in the same process
 * ({@link #splitScreen()}), so nothing needs to be sent at all.
 *
 * <p>Listeners are called on the thread that delivers events; in the game that is the Swing
 * event thread (the LAN channel is pumped by the game screen's sync timer).
 */
public interface PuzzleChannel {

    /** Receives events for one puzzle id. */
    @FunctionalInterface
    interface Listener {
        /**
         * Called for each event from the partner.
         * @param from    the king whose machine sent it
         * @param type    the event kind, defined by the puzzle
         * @param payload the event data, defined by the puzzle
         */
        void onPuzzleEvent(PlayerId from, String type, String payload);
    }

    /** True if {@code player} is controlled on this machine. */
    boolean isLocal(PlayerId player);

    /** Sends an event about {@code puzzleId} to the partner's machine (no-op if there is none). */
    void send(String puzzleId, String type, String payload);

    /** Registers the listener for {@code puzzleId}, replacing any previous one. */
    void subscribe(String puzzleId, Listener listener);

    /** Both kings on this machine (split-screen): nothing is ever sent or received. */
    static PuzzleChannel splitScreen() {
        return new PuzzleChannel() {
            @Override
            public boolean isLocal(PlayerId player) {
                return true;
            }

            @Override
            public void send(String puzzleId, String type, String payload) {
                // both kings are local: there is no partner machine to tell
            }

            @Override
            public void subscribe(String puzzleId, Listener listener) {
                // never receives remote events
            }
        };
    }
}
