package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * The co-op puzzles of one game session, shared by both realms on this machine.
 * Puzzle ids match the realm checkpoints so both realms refer to the same puzzle.
 */
public final class CoopPuzzles {
    public static final String TRANSMISSION = "puzzle-1";
    public static final String COMBINATION = "puzzle-2";
    public static final String CLOCKWORK = "puzzle-4";
    public static final String CODEBREAKER = "puzzle-3";
    /** The finale at the vault gate after both realms' last puzzle. */
    public static final String PARADOX_ENGINE = "paradox-engine";

    private final PuzzleChannel channel;
    private final TransmissionPuzzle transmission;
    private final DividedCombinationPuzzle combination;
    private final TwinClockworkPuzzle clockwork;
    private final CodebreakerGate codebreaker;
    private final com.paralives.engine.finale.ParadoxEngine paradoxEngine;
    private final Map<String, Set<PlayerId>> arrivals = new HashMap<>();
    // Cross-dimension objects (levers, valves, ...), installed once the realm scales are known.
    private com.paralives.engine.crosseffect.CrossDimensionWorld crossEffects;
    private com.paralives.engine.events.GameEventBus eventBus;

    public CoopPuzzles(PuzzleChannel channel) {
        this(channel, System::currentTimeMillis);
    }

    public CoopPuzzles(PuzzleChannel channel, LongSupplier clock) {
        this.channel = Objects.requireNonNull(channel, "channel");
        this.transmission = new TransmissionPuzzle(TRANSMISSION, channel);
        this.combination = new DividedCombinationPuzzle(COMBINATION, channel);
        this.clockwork = new TwinClockworkPuzzle(CLOCKWORK, channel, clock);
        this.codebreaker = new CodebreakerGate(CODEBREAKER, channel);
        this.paradoxEngine = new com.paralives.engine.finale.ParadoxEngine(PARADOX_ENGINE, channel, clock);
    }

    public PuzzleChannel channel() {
        return channel;
    }

    public TransmissionPuzzle transmission() {
        return transmission;
    }

    public DividedCombinationPuzzle combination() {
        return combination;
    }

    public TwinClockworkPuzzle clockwork() {
        return clockwork;
    }

    public CodebreakerGate codebreaker() {
        return codebreaker;
    }

    public com.paralives.engine.finale.ParadoxEngine paradoxEngine() {
        return paradoxEngine;
    }

    public List<CoopPuzzleModel> all() {
        return List.of(transmission, combination, clockwork, codebreaker, paradoxEngine);
    }

    /** The puzzle for a checkpoint id, or null. */
    public CoopPuzzleModel byId(String puzzleId) {
        for (CoopPuzzleModel model : all()) {
            if (model.id().equals(puzzleId)) {
                return model;
            }
        }
        return null;
    }

    /** True when both kings play on this machine. */
    public boolean isSplitScreen() {
        return channel.isLocal(PlayerId.PLAYER_A) && channel.isLocal(PlayerId.PLAYER_B);
    }

    /**
     * Split-screen only: records that {@code player} reached their guard for {@code puzzleId}.
     * Returns true once both kings have arrived (the shared puzzle window can open).
     */
    public boolean arrive(String puzzleId, PlayerId player) {
        Set<PlayerId> arrived = arrivals.computeIfAbsent(puzzleId, key -> EnumSet.noneOf(PlayerId.class));
        arrived.add(player);
        return arrived.size() == PlayerId.values().length;
    }

    /** Split-screen only: true if {@code player} is at the guard and still waiting for the partner. */
    public boolean isWaitingForPartner(String puzzleId, PlayerId player) {
        Set<PlayerId> arrived = arrivals.get(puzzleId);
        return arrived != null && arrived.contains(player) && arrived.size() < PlayerId.values().length;
    }

    /**
     * Publishes undo and reset events of every puzzle on {@code bus} (null stops publishing).
     */
    public void setEventBus(com.paralives.engine.events.GameEventBus bus) {
        this.eventBus = bus;
        for (CoopPuzzleModel model : all()) {
            model.setEventSink(bus == null ? null : bus::publish);
        }
        if (crossEffects != null) {
            crossEffects.setEventSink(bus == null ? null : bus::publish);
        }
    }

    /**
     * The session's cross-dimension objects, created on first call with each realm's position
     * scale (relative to Realm 1). Later calls return the same world.
     */
    public com.paralives.engine.crosseffect.CrossDimensionWorld crossEffects(
            java.util.function.ToDoubleFunction<PlayerId> positionScale) {
        if (crossEffects == null) {
            crossEffects = com.paralives.engine.crosseffect.CrossEffectLayout.standard(channel, positionScale);
            crossEffects.setEventSink(eventBus == null ? null : eventBus::publish);
        }
        return crossEffects;
    }

    /** The cross-dimension objects if already created (see {@link #crossEffects(java.util.function.ToDoubleFunction)}), else null. */
    public com.paralives.engine.crosseffect.CrossDimensionWorld crossEffects() {
        return crossEffects;
    }

    /** The puzzle with design-document number {@code puzzleNumber}, or null. */
    public CoopPuzzleModel byNumber(int puzzleNumber) {
        for (CoopPuzzleModel model : all()) {
            if (model.puzzleNumber() == puzzleNumber) {
                return model;
            }
        }
        return null;
    }

    /**
     * Undo tracking for the "solved without undo" achievement: true if anything in puzzle
     * {@code puzzleNumber} was undone or restarted this session (on either laptop).
     */
    public boolean undoUsed(int puzzleNumber) {
        CoopPuzzleModel model = byNumber(puzzleNumber);
        return model != null && model.undoUsed();
    }

    /**
     * The puzzle the Pause menu's "Restart Puzzle" should restart: the one whose window was
     * opened most recently on this machine, if it is unsolved and restartable. Null otherwise.
     */
    public CoopPuzzleModel restartCandidate() {
        CoopPuzzleModel latest = null;
        for (CoopPuzzleModel model : all()) {
            if (model.openedOrder() > 0 && (latest == null || model.openedOrder() > latest.openedOrder())) {
                latest = model;
            }
        }
        return latest != null && !latest.isSolved() && latest.supportsRestart() ? latest : null;
    }

    /** Advances time-based rules (clockwork window, commander answer window). Call a few times a second. */
    public void tick() {
        clockwork.tick();
        paradoxEngine.tick();
    }
}
