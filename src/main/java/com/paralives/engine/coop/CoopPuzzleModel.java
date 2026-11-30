package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Shared state of one co-op puzzle, kept consistent between the two kings.
 *
 * <p><b>Authority:</b> the machine that controls King 1 owns the truth. Actions by King 1 are
 * applied there directly; actions by King 2 on another laptop are sent to it as
 * {@value #ACTION} events. After every change the authority broadcasts the full state
 * ({@value #STATE}), which the other machine adopts. In split-screen both kings are local,
 * so everything is applied in-process and nothing is sent.
 *
 * <p><b>Presence:</b> each king's puzzle window reports when it opens or closes
 * ({@link #viewOpened}, {@link #viewClosed}). A puzzle only "starts" while both windows are
 * open ({@link #bothPresent()}); state survives a window being closed and reopened.
 *
 * <p>Not thread-safe: use from one thread (the Swing event thread in the game).
 */
public abstract class CoopPuzzleModel {
    static final String OPEN = "OPEN";
    static final String PRESENT = "PRESENT";
    static final String CLOSE = "CLOSE";
    static final String ACTION = "ACTION";
    static final String STATE = "STATE";

    private final String id;
    private final PuzzleChannel channel;
    private final Map<PlayerId, Boolean> viewOpen = new EnumMap<>(PlayerId.class);
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> solvedListeners = new CopyOnWriteArrayList<>();
    private boolean solvedAnnounced;

    protected CoopPuzzleModel(String id, PuzzleChannel channel) {
        this.id = Objects.requireNonNull(id, "id");
        this.channel = Objects.requireNonNull(channel, "channel");
        for (PlayerId player : PlayerId.values()) {
            viewOpen.put(player, false);
        }
        channel.subscribe(id, this::onPuzzleEvent);
    }

    public final String id() {
        return id;
    }

    /** True on the machine that applies actions and owns the state (King 1's machine). */
    public final boolean isAuthority() {
        return channel.isLocal(PlayerId.PLAYER_A);
    }

    /** True if {@code player} is controlled on this machine. */
    public final boolean isLocal(PlayerId player) {
        return channel.isLocal(player);
    }

    /** True when both kings are on this machine. */
    public final boolean isSplitScreen() {
        return channel.isLocal(PlayerId.PLAYER_A) && channel.isLocal(PlayerId.PLAYER_B);
    }

    public abstract boolean isSolved();

    // ---------------------------------------------------------------------
    // Listeners
    // ---------------------------------------------------------------------

    /** Called after any state or presence change (views refresh themselves here). */
    public final void addChangeListener(Runnable listener) {
        changeListeners.add(Objects.requireNonNull(listener));
    }

    public final void removeChangeListener(Runnable listener) {
        changeListeners.remove(listener);
    }

    /** Called once, the first time the puzzle becomes solved on this machine. */
    public final void addSolvedListener(Runnable listener) {
        solvedListeners.add(Objects.requireNonNull(listener));
        if (solvedAnnounced) {
            listener.run();
        }
    }

    protected final void changed() {
        for (Runnable listener : changeListeners) {
            listener.run();
        }
        if (isSolved() && !solvedAnnounced) {
            solvedAnnounced = true;
            for (Runnable listener : solvedListeners) {
                listener.run();
            }
        }
    }

    // ---------------------------------------------------------------------
    // Presence
    // ---------------------------------------------------------------------

    public final void viewOpened(PlayerId player) {
        if (!isLocal(player) || viewOpen.get(player)) {
            return;
        }
        viewOpen.put(player, true);
        channel.send(id, OPEN, player.name());
        changed();
    }

    public final void viewClosed(PlayerId player) {
        if (!isLocal(player) || !viewOpen.get(player)) {
            return;
        }
        viewOpen.put(player, false);
        channel.send(id, CLOSE, player.name());
        changed();
    }

    public final boolean isViewOpen(PlayerId player) {
        return viewOpen.get(player);
    }

    /** True while both kings have this puzzle's window open (always true for a solved puzzle). */
    public final boolean bothPresent() {
        return isSolved() || (viewOpen.get(PlayerId.PLAYER_A) && viewOpen.get(PlayerId.PLAYER_B));
    }

    private boolean anyLocalViewOpen() {
        for (PlayerId player : PlayerId.values()) {
            if (isLocal(player) && viewOpen.get(player)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------
    // Actions and replication
    // ---------------------------------------------------------------------

    /**
     * Performs an action for a local king: applied here if this is the authority, otherwise
     * sent to the authority. Actions for a king not controlled here are ignored.
     */
    protected final void perform(PlayerId by, String action, String argument) {
        if (!isLocal(by)) {
            return;
        }
        if (isAuthority()) {
            if (applyAction(by, action, argument == null ? "" : argument)) {
                publish();
            }
        } else {
            channel.send(id, ACTION, by.name() + "|" + action + "|" + (argument == null ? "" : argument));
        }
    }

    /** Broadcasts the current state (authority only) and notifies local listeners. */
    protected final void publish() {
        changed();
        if (isAuthority()) {
            channel.send(id, STATE, encode(encodeState()));
        }
    }

    private void onPuzzleEvent(PlayerId from, String type, String payload) {
        if (from == null || isLocal(from)) {
            return; // events only ever come from the partner's king
        }
        switch (type) {
            case OPEN -> {
                viewOpen.put(from, true);
                if (anyLocalViewOpen()) {
                    channel.send(id, PRESENT, "");
                }
                if (isAuthority()) {
                    channel.send(id, STATE, encode(encodeState()));
                }
                changed();
            }
            case PRESENT -> {
                viewOpen.put(from, true);
                changed();
            }
            case CLOSE -> {
                viewOpen.put(from, false);
                changed();
            }
            case ACTION -> {
                if (!isAuthority()) {
                    return;
                }
                String[] parts = payload.split("\\|", 3);
                if (parts.length < 2 || !from.name().equals(parts[0])) {
                    return; // a machine may only act for its own king
                }
                if (applyAction(from, parts[1], parts.length > 2 ? parts[2] : "")) {
                    publish();
                }
            }
            case STATE -> {
                if (!isAuthority()) {
                    decodeState(decode(payload));
                    changed();
                }
            }
            default -> {
                // unknown event types from a newer build are ignored
            }
        }
    }

    /** Applies an action on the authority; returns true if the state changed. */
    protected abstract boolean applyAction(PlayerId by, String action, String argument);

    protected abstract Map<String, String> encodeState();

    protected abstract void decodeState(Map<String, String> state);

    // ---------------------------------------------------------------------
    // Tiny "key=value;key=value" codec (values URL-encoded)
    // ---------------------------------------------------------------------

    static String encode(Map<String, String> state) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : state.entrySet()) {
            if (!out.isEmpty()) {
                out.append(';');
            }
            out.append(entry.getKey()).append('=')
                    .append(URLEncoder.encode(entry.getValue() == null ? "" : entry.getValue(), StandardCharsets.UTF_8));
        }
        return out.toString();
    }

    static Map<String, String> decode(String payload) {
        Map<String, String> state = new LinkedHashMap<>();
        if (payload == null || payload.isEmpty()) {
            return state;
        }
        for (String pair : payload.split(";")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                state.put(pair.substring(0, eq), URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return state;
    }

    protected static int intValue(Map<String, String> state, String key, int fallback) {
        try {
            return Integer.parseInt(state.getOrDefault(key, Integer.toString(fallback)));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    protected static String partnerName(PlayerId player) {
        return player == PlayerId.PLAYER_A ? "King 2" : "King 1";
    }

    public static String kingName(PlayerId player) {
        return player == PlayerId.PLAYER_A ? "King 1" : "King 2";
    }
}
