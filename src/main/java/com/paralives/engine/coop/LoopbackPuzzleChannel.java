package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Two in-memory channel endpoints wired to each other, one per king. Behaves like a LAN
 * connection without sockets, which makes it ideal for testing two puzzle models talking.
 *
 * <p>Delivery is synchronous but queued: an event sent while another is being delivered is
 * handled right after it, never recursively, so replies cannot overtake earlier messages.
 */
public final class LoopbackPuzzleChannel implements PuzzleChannel {
    private final PlayerId localPlayer;
    private final Map<String, Listener> listeners = new HashMap<>();
    private final Deque<Runnable> sharedQueue;
    private final boolean[] delivering;
    private LoopbackPuzzleChannel partner;

    private LoopbackPuzzleChannel(PlayerId localPlayer, Deque<Runnable> sharedQueue, boolean[] delivering) {
        this.localPlayer = localPlayer;
        this.sharedQueue = sharedQueue;
        this.delivering = delivering;
    }

    /** Returns {King 1's endpoint, King 2's endpoint}. */
    public static LoopbackPuzzleChannel[] pair() {
        Deque<Runnable> queue = new ArrayDeque<>();
        boolean[] delivering = {false};
        LoopbackPuzzleChannel kingOne = new LoopbackPuzzleChannel(PlayerId.PLAYER_A, queue, delivering);
        LoopbackPuzzleChannel kingTwo = new LoopbackPuzzleChannel(PlayerId.PLAYER_B, queue, delivering);
        kingOne.partner = kingTwo;
        kingTwo.partner = kingOne;
        return new LoopbackPuzzleChannel[]{kingOne, kingTwo};
    }

    @Override
    public boolean isLocal(PlayerId player) {
        return player == localPlayer;
    }

    @Override
    public void send(String puzzleId, String type, String payload) {
        LoopbackPuzzleChannel target = partner;
        PlayerId from = localPlayer;
        sharedQueue.add(() -> {
            Listener listener = target.listeners.get(puzzleId);
            if (listener != null) {
                listener.onPuzzleEvent(from, type, payload);
            }
        });
        if (delivering[0]) {
            return;
        }
        delivering[0] = true;
        try {
            Runnable next;
            while ((next = sharedQueue.poll()) != null) {
                next.run();
            }
        } finally {
            delivering[0] = false;
        }
    }

    @Override
    public void subscribe(String puzzleId, Listener listener) {
        listeners.put(Objects.requireNonNull(puzzleId, "puzzleId"), Objects.requireNonNull(listener, "listener"));
    }
}
