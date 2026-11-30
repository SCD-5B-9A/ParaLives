package com.paralives.engine.coop;

import com.paralives.engine.command.Command;
import com.paralives.engine.command.CommandHistory;
import com.paralives.engine.events.GameEvent;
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
import java.util.function.Consumer;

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

    /** Generic action: undo the acting king's last command ("ANY" argument: anyone's, split screen). */
    static final String UNDO_COMMAND = "CMD_UNDO";
    /** Generic action: put the puzzle (or its current phase) back to its start for both kings. */
    static final String RESTART_COMMAND = "CMD_RESTART";
    static final String ANY = "ANY";

    private static final java.util.concurrent.atomic.AtomicLong OPEN_ORDER = new java.util.concurrent.atomic.AtomicLong();

    private final String id;
    private final PuzzleChannel channel;
    private final Map<PlayerId, Boolean> viewOpen = new EnumMap<>(PlayerId.class);
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> solvedListeners = new CopyOnWriteArrayList<>();
    private boolean solvedAnnounced;

    // Command pattern: the authority executes undoable actions through this history.
    private final CommandHistory history = new CommandHistory();
    // Replicated so the partner's machine can enable its Undo button and track achievements.
    private final Map<PlayerId, Integer> undoable = new EnumMap<>(PlayerId.class);
    private int undoCount;
    private int resetCount;
    private boolean undoUsed;
    private String lastUndoDescription = "";
    private long openedOrder;
    private Consumer<GameEvent> eventSink = event -> { };

    protected CoopPuzzleModel(String id, PuzzleChannel channel) {
        this.id = Objects.requireNonNull(id, "id");
        this.channel = Objects.requireNonNull(channel, "channel");
        for (PlayerId player : PlayerId.values()) {
            viewOpen.put(player, false);
            undoable.put(player, 0);
        }
        channel.subscribe(id, this::onPuzzleEvent);
    }

    /**
     * The puzzle's number in the design document (1 Transmission, 2 Combination, 3 Codebreaker,
     * 4 Twin Clockwork, 5 Paradox Engine), or -1.
     */
    public final int puzzleNumber() {
        if (id.startsWith("puzzle-")) {
            try {
                return Integer.parseInt(id.substring("puzzle-".length()));
            } catch (NumberFormatException exception) {
                return -1;
            }
        }
        return id.equals(CoopPuzzles.PARADOX_ENGINE) ? 5 : -1;
    }

    /** Where undo and reset events are published (normally the session's GameEventBus). */
    public final void setEventSink(Consumer<GameEvent> sink) {
        this.eventSink = sink == null ? event -> { } : sink;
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
        openedOrder = OPEN_ORDER.incrementAndGet();
        channel.send(id, OPEN, player.name());
        changed();
    }

    /** Increases each time a local window of any co-op puzzle opens; 0 if never opened here. */
    public final long openedOrder() {
        return openedOrder;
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
            if (dispatch(by, action, argument == null ? "" : argument)) {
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
            channel.send(id, STATE, encode(fullState()));
        }
    }

    private Map<String, String> fullState() {
        refreshUndoCounts();
        Map<String, String> state = new LinkedHashMap<>(encodeState());
        state.put("_undoA", Integer.toString(undoable.get(PlayerId.PLAYER_A)));
        state.put("_undoB", Integer.toString(undoable.get(PlayerId.PLAYER_B)));
        state.put("_undos", Integer.toString(undoCount));
        state.put("_resets", Integer.toString(resetCount));
        state.put("_undoUsed", Boolean.toString(undoUsed));
        state.put("_undoDesc", lastUndoDescription);
        return state;
    }

    private void adoptBaseState(Map<String, String> state) {
        undoable.put(PlayerId.PLAYER_A, intValue(state, "_undoA", 0));
        undoable.put(PlayerId.PLAYER_B, intValue(state, "_undoB", 0));
        int undos = intValue(state, "_undos", 0);
        int resets = intValue(state, "_resets", 0);
        undoUsed = Boolean.parseBoolean(state.getOrDefault("_undoUsed", "false"));
        lastUndoDescription = state.getOrDefault("_undoDesc", "");
        boolean newUndo = undos > undoCount;
        boolean newReset = resets > resetCount;
        undoCount = undos;
        resetCount = resets;
        // The partner's machine learns about undo/reset from the replicated counters, so
        // both laptops publish the same events.
        if (newUndo) {
            eventSink.accept(new GameEvent.CommandUndone(puzzleNumber(), lastUndoDescription));
        }
        if (newReset) {
            eventSink.accept(new GameEvent.PuzzleReset(puzzleNumber()));
        }
    }

    private void refreshUndoCounts() {
        if (isAuthority()) {
            for (PlayerId player : PlayerId.values()) {
                undoable.put(player, history.countFor(player));
            }
        }
    }

    // ---------------------------------------------------------------------
    // Command pattern: undo and restart
    // ---------------------------------------------------------------------

    /**
     * Applies an action on the authority: the generic undo and restart actions are handled
     * here, everything else by the puzzle's {@link #applyAction}.
     */
    private boolean dispatch(PlayerId by, String action, String argument) {
        if (UNDO_COMMAND.equals(action)) {
            return applyUndo(by, ANY.equals(argument) && isSplitScreen());
        }
        if (RESTART_COMMAND.equals(action)) {
            return applyRestart();
        }
        return applyAction(by, action, argument);
    }

    private boolean applyUndo(PlayerId by, boolean anyKing) {
        if (isSolved() || !supportsUndo() || !bothPresent()) {
            return false;
        }
        java.util.Optional<Command> undone = anyKing ? history.undo() : history.undo(by);
        if (undone.isEmpty()) {
            return false;
        }
        undoCount++;
        undoUsed = true;
        lastUndoDescription = undone.get().description();
        eventSink.accept(new GameEvent.CommandUndone(puzzleNumber(), lastUndoDescription));
        return true;
    }

    private boolean applyRestart() {
        if (isSolved() || !supportsRestart()) {
            return false;
        }
        resetToStart();
        history.clear();
        history.markUndoUsed();
        resetCount++;
        undoUsed = true;
        eventSink.accept(new GameEvent.PuzzleReset(puzzleNumber()));
        return true;
    }

    /**
     * Executes an undoable action for {@code owner} through the history (authority only, from
     * {@link #applyAction}). Returns true for convenience.
     */
    protected final boolean execute(PlayerId owner, Command command) {
        history.execute(owner, command);
        return true;
    }

    /** Forgets recorded commands, e.g. when a multi-phase puzzle moves to its next phase. */
    protected final void forgetHistory() {
        history.clear();
    }

    /** Whether the puzzle currently offers Undo (default: no). */
    public boolean supportsUndo() {
        return false;
    }

    /** Whether the puzzle can be restarted (default: yes). */
    public boolean supportsRestart() {
        return true;
    }

    /** Puts the puzzle back to its starting state (authority only). Override if restartable. */
    protected void resetToStart() {
    }

    /** True if {@code player} has something to undo (replicated to both machines). */
    public final boolean canUndo(PlayerId player) {
        refreshUndoCounts();
        return supportsUndo() && !isSolved() && undoable.get(player) > 0;
    }

    /** True if either king has something to undo. */
    public final boolean canUndoAny() {
        return canUndo(PlayerId.PLAYER_A) || canUndo(PlayerId.PLAYER_B);
    }

    /** Undoes {@code player}'s most recent action (both machines stay in sync). */
    public final void undo(PlayerId player) {
        perform(player, UNDO_COMMAND, "");
    }

    /** Split screen: undoes the most recent action of either king. */
    public final void undoLatest() {
        PlayerId by = isLocal(PlayerId.PLAYER_A) ? PlayerId.PLAYER_A : PlayerId.PLAYER_B;
        perform(by, UNDO_COMMAND, ANY);
    }

    /** Restarts the puzzle for both kings, acting for whichever king is on this machine. */
    public final void restart() {
        PlayerId by = isLocal(PlayerId.PLAYER_A) ? PlayerId.PLAYER_A : PlayerId.PLAYER_B;
        perform(by, RESTART_COMMAND, "");
    }

    /** True once anything in this puzzle was undone or restarted (for the NO_UNDO achievement). */
    public final boolean undoUsed() {
        return undoUsed;
    }

    /** How many undos and restarts happened (replicated counters). */
    public final int undoCount() {
        return undoCount;
    }

    public final int resetCount() {
        return resetCount;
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
                    channel.send(id, STATE, encode(fullState()));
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
                if (dispatch(from, parts[1], parts.length > 2 ? parts[2] : "")) {
                    publish();
                }
            }
            case STATE -> {
                if (!isAuthority()) {
                    Map<String, String> state = decode(payload);
                    decodeState(state);
                    adoptBaseState(state);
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
