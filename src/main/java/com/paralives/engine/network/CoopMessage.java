package com.paralives.engine.network;

import com.paralives.engine.input.PlayerId;

import java.io.Serial;
import java.io.Serializable;

/**
 * Messages exchanged between the two laptops in a LAN co-op game.
 * Add new record types here (and to {@link CoopLink#ALLOWED_CLASSES}) for future
 * cross-realm interactions, e.g. a lever in one world opening a bridge in the other.
 */
public sealed interface CoopMessage extends Serializable
        permits CoopMessage.Hello, CoopMessage.StateUpdate, CoopMessage.Ping, CoopMessage.PuzzleEvent,
                CoopMessage.Goodbye {

    /** Bumped whenever the message format changes, so mismatched builds refuse to connect. */
    int PROTOCOL_VERSION = 2;

    /** First message each side sends after connecting. */
    record Hello(int protocolVersion, PlayerId player) implements CoopMessage {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** Periodic summary of the sender's own world; also acts as a heartbeat. */
    record StateUpdate(PeerState state) implements CoopMessage {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * Keep-alive sent by the network thread itself when nothing else was sent recently, so a
     * busy UI thread (e.g. scaling a huge background) never makes the partner time out.
     */
    record Ping() implements CoopMessage {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * An event inside a co-op puzzle (see {@code com.paralives.engine.coop}): a king opening a
     * puzzle window, an action such as sending a Morse dot, or the puzzle's replicated state.
     */
    record PuzzleEvent(String puzzleId, String type, String payload) implements CoopMessage {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** Sent when a player quits on purpose, so the partner can tell it apart from a crash. */
    record Goodbye(String reason) implements CoopMessage {
        @Serial
        private static final long serialVersionUID = 1L;
    }
}
