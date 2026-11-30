package com.paralives.engine.network;

import java.util.Objects;

/**
 * Game-level view of a LAN co-op connection: publishes this player's {@link PeerState},
 * keeps the partner's latest state, and decides when both kings may pass the realm gate.
 *
 * <p>Call {@link #tick(PeerState, long)} once per game-loop tick from the UI thread.
 */
public final class CoopSession implements AutoCloseable {
    /** Send at least this often even when nothing changed, so the partner knows we are alive. */
    static final long HEARTBEAT_MS = 250;
    /** Never send more often than this, even while moving (about 20 updates per second). */
    static final long MIN_SEND_INTERVAL_MS = 50;

    private final CoopLink link;
    private PeerState lastSent;
    private long lastSentAtMs = Long.MIN_VALUE / 2;
    private PeerState partner;
    private java.util.function.Consumer<CoopMessage.PuzzleEvent> puzzleListener;

    /** Wraps an established link; the session takes ownership and closes it on {@link #close()}. */
    public CoopSession(CoopLink link) {
        this.link = Objects.requireNonNull(link, "link");
    }

    /** The underlying connection. */
    public CoopLink link() {
        return link;
    }

    /** Current connection status of the underlying link. */
    public CoopLink.Status status() {
        return link.status();
    }

    /** True while the link is {@link CoopLink.Status#CONNECTED}. */
    public boolean isConnected() {
        return link.status() == CoopLink.Status.CONNECTED;
    }

    /** The partner's most recent state, or null before the first update arrives. */
    public PeerState partnerState() {
        return partner;
    }

    /** Receives pending partner updates and sends ours if it changed or a heartbeat is due. */
    public void tick(PeerState local, long nowMs) {
        CoopMessage message;
        while ((message = link.poll()) != null) {
            if (message instanceof CoopMessage.StateUpdate update) {
                partner = update.state();
            } else if (message instanceof CoopMessage.PuzzleEvent event && puzzleListener != null) {
                puzzleListener.accept(event);
            }
        }
        if (local == null || !isConnected()) {
            return;
        }
        long sinceLast = nowMs - lastSentAtMs;
        boolean changed = local.differsVisiblyFrom(lastSent);
        if ((changed && sinceLast >= MIN_SEND_INTERVAL_MS) || sinceLast >= HEARTBEAT_MS) {
            link.send(new CoopMessage.StateUpdate(local));
            lastSent = local;
            lastSentAtMs = nowMs;
        }
    }

    /**
     * True when this player is waiting at the gate and the partner has also reached it
     * (or has already gone through, if their update arrived before ours was processed).
     */
    public static boolean bothReachedGate(PeerState local, PeerState partner) {
        if (local == null || partner == null || !local.waitingAtGate()) {
            return false;
        }
        if (partner.sceneIndex() > local.sceneIndex()) {
            return true;
        }
        return partner.sceneIndex() == local.sceneIndex() && partner.waitingAtGate();
    }

    /** Receives co-op puzzle events from the partner, delivered during {@link #tick}. */
    public void setPuzzleEventListener(java.util.function.Consumer<CoopMessage.PuzzleEvent> listener) {
        this.puzzleListener = listener;
    }

    /** Sends a co-op puzzle event to the partner (dropped while not connected). */
    public void sendPuzzleEvent(CoopMessage.PuzzleEvent event) {
        link.send(event);
    }

    @Override
    public void close() {
        link.close();
    }
}
