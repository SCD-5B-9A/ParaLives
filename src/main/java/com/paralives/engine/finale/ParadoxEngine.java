package com.paralives.engine.finale;

import com.paralives.engine.command.MoveCommand;
import com.paralives.engine.coop.CoopPuzzleModel;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;
import com.paralives.engine.input.PlayerId;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * The finale, "The Paradox Engine": one co-op puzzle in three phases, played at the vault gate
 * after both realms' last puzzle.
 * <ol>
 *   <li>{@link Phase#GRID}: the logic grid ({@link LogicGrid}). King 1 sets the six symbols,
 *       King 2 the six energies; either king engages the engine to test the arrangement.</li>
 *   <li>{@link Phase#CALIBRATION}: energy thresholds ({@link EnergyCalibration}). Each king
 *       works their own controls; either king channels the power to test them.</li>
 *   <li>{@link Phase#COMMANDER}: the alien commander's shield ({@link CommanderBattle}).</li>
 * </ol>
 * {@link Phase#DEFEATED} is the solved state. Like every co-op puzzle, King 1's machine owns the
 * state and replicates it (see {@link CoopPuzzleModel}); progress survives the window being
 * closed and reopened.
 */
public final class ParadoxEngine extends CoopPuzzleModel {
    /** The stages of the finale, in order; {@link #DEFEATED} means solved. */
    public enum Phase {
        GRID, CALIBRATION, COMMANDER, DEFEATED
    }

    static final String GLYPH = "GLYPH";
    static final String ENERGY = "ENERGY";
    static final String ENGAGE = "ENGAGE";
    static final String SET = "SET";
    static final String CHANNEL = "CHANNEL";
    static final String ANSWER = "ANSWER";

    private final LongSupplier clock;
    private Phase phase = Phase.GRID;
    private final int[] glyphs = {-1, -1, -1, -1, -1, -1};
    private final int[] energies = {-1, -1, -1, -1, -1, -1};
    private int gridRejects;
    private final int[] thresholds = new int[Energy.values().length];
    private int calibrationRejects;
    private final CommanderBattle battle = new CommanderBattle();

    // Timing, measured on this machine.
    private long startedAtMs = -1;
    private long solvedAtMs = -1;

    /**
     * Creates the finale puzzle.
     * @param clock source of the current time in milliseconds (injectable for tests); used for the
     *      commander's clocks and for timing the run
     */
    public ParadoxEngine(String id, PuzzleChannel channel, LongSupplier clock) {
        super(id, channel);
        this.clock = clock;
        addChangeListener(this::trackTiming);
    }

    private void trackTiming() {
        long now = clock.getAsLong();
        if (startedAtMs < 0 && bothPresent()) {
            startedAtMs = now;
        }
        if (solvedAtMs < 0 && isSolved()) {
            solvedAtMs = now;
        }
    }

    // ---------------------------------------------------------------------
    // Reading the state
    // ---------------------------------------------------------------------

    /** The current phase. */
    public Phase phase() {
        return phase;
    }

    @Override
    public boolean isSolved() {
        return phase == Phase.DEFEATED;
    }

    /** Symbol at {@code position}, or null while empty. */
    public Glyph glyphAt(int position) {
        return glyphs[position] < 0 ? null : Glyph.values()[glyphs[position]];
    }

    /** Energy at {@code position}, or null while empty. */
    public Energy energyAt(int position) {
        return energies[position] < 0 ? null : Energy.values()[energies[position]];
    }

    /** How many times the engine rejected an arrangement in the grid phase. */
    public int gridRejects() {
        return gridRejects;
    }

    /** The current value of the threshold control for {@code energy}. */
    public int threshold(Energy energy) {
        return thresholds[energy.ordinal()];
    }

    /** How many times the engine rejected the thresholds in the calibration phase. */
    public int calibrationRejects() {
        return calibrationRejects;
    }

    /**
     * The commander fight's state (live object, not a copy); only meaningful from {@link
     * Phase#COMMANDER}.
     */
    public CommanderBattle battle() {
        return battle;
    }

    /** Time from both kings first being at the engine to the commander's defeat, or -1. */
    public long solveDurationMs() {
        return startedAtMs < 0 || solvedAtMs < 0 ? -1 : solvedAtMs - startedAtMs;
    }

    // ---------------------------------------------------------------------
    // Actions (any local king; the authority applies them)
    // ---------------------------------------------------------------------

    /** King 1 puts {@code glyph} (null = clear) into {@code position}. */
    public void setGlyph(int position, Glyph glyph) {
        perform(PlayerId.PLAYER_A, GLYPH, position + ":" + (glyph == null ? -1 : glyph.ordinal()));
    }

    /** King 2 puts {@code energy} (null = clear) into {@code position}. */
    public void setEnergy(int position, Energy energy) {
        perform(PlayerId.PLAYER_B, ENERGY, position + ":" + (energy == null ? -1 : energy.ordinal()));
    }

    /** {@code by} tests the arrangement. */
    public void engage(PlayerId by) {
        perform(by, ENGAGE, "");
    }

    /** The control's owner sets a threshold. */
    public void setThreshold(Energy energy, int value) {
        perform(EnergyCalibration.ownerOf(energy), SET, energy.ordinal() + ":" + EnergyCalibration.clamp(value));
    }

    /** {@code by} tests the thresholds. */
    public void channel(PlayerId by) {
        perform(by, CHANNEL, "");
    }

    /** {@code by} answers the commander's current sequence. */
    public void answer(PlayerId by, int value) {
        perform(by, ANSWER, Integer.toString(value));
    }

    /** Closes the commander's answer window and enforces the time limit. Call a few times a second. */
    public void tick() {
        if (isAuthority() && phase == Phase.COMMANDER && battle.tick(clock.getAsLong())) {
            publish();
        }
    }

    /** Milliseconds left before the commander's shield regenerates. */
    public long commanderTimeRemainingMs() {
        return battle.timeRemainingMs(clock.getAsLong());
    }

    /** Undo is offered while arranging the grid and calibrating, not during the fight. */
    @Override
    public boolean supportsUndo() {
        return phase == Phase.GRID || phase == Phase.CALIBRATION;
    }

    /**
     * Restart puts the <em>current phase</em> back to its start: the grid empties, the
     * thresholds return to zero, or the commander's shield regenerates with a fresh clock.
     * Earlier phases are kept.
     */
    @Override
    protected void resetToStart() {
        switch (phase) {
            case GRID -> {
                java.util.Arrays.fill(glyphs, -1);
                java.util.Arrays.fill(energies, -1);
                gridRejects = 0;
            }
            case CALIBRATION -> {
                java.util.Arrays.fill(thresholds, 0);
                calibrationRejects = 0;
            }
            case COMMANDER -> battle.reset(clock.getAsLong());
            case DEFEATED -> {
            }
        }
    }

    @Override
    protected boolean applyAction(PlayerId by, String action, String argument) {
        if (!bothPresent() || isSolved()) {
            return false;
        }
        return switch (phase) {
            case GRID -> applyGrid(by, action, argument);
            case CALIBRATION -> applyCalibration(by, action, argument);
            case COMMANDER -> applyCommander(by, action, argument);
            case DEFEATED -> false;
        };
    }

    private boolean applyGrid(PlayerId by, String action, String argument) {
        switch (action) {
            case GLYPH, ENERGY -> {
                boolean symbols = GLYPH.equals(action);
                if (by != (symbols ? PlayerId.PLAYER_A : PlayerId.PLAYER_B)) {
                    return false;
                }
                int[] pair = parsePair(argument);
                int itemCount = symbols ? Glyph.values().length : Energy.values().length;
                if (pair == null || pair[0] < 0 || pair[0] >= LogicGrid.POSITIONS
                        || pair[1] < -1 || pair[1] >= itemCount) {
                    return false;
                }
                int[] slots = symbols ? glyphs : energies;
                int position = pair[0];
                if (slots[position] == pair[1]) {
                    return false;
                }
                String what = pair[1] < 0 ? "Clear"
                        : "Place " + (symbols ? Glyph.values()[pair[1]].label() : Energy.values()[pair[1]].label());
                return execute(by, new MoveCommand<>(what + " in slot " + (position + 1),
                        () -> slots[position], value -> slots[position] = value, pair[1]));
            }
            case ENGAGE -> {
                Glyph[] g = new Glyph[LogicGrid.POSITIONS];
                Energy[] e = new Energy[LogicGrid.POSITIONS];
                for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                    g[i] = glyphAt(i);
                    e[i] = energyAt(i);
                }
                if (LogicGrid.isSolution(g, e)) {
                    phase = Phase.CALIBRATION;
                    forgetHistory(); // grid moves can no longer be undone once the engine engages
                } else {
                    gridRejects++;
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean applyCalibration(PlayerId by, String action, String argument) {
        switch (action) {
            case SET -> {
                int[] pair = parsePair(argument);
                if (pair == null || pair[0] < 0 || pair[0] >= thresholds.length
                        || EnergyCalibration.ownerOf(Energy.values()[pair[0]]) != by) {
                    return false;
                }
                int index = pair[0];
                int target = EnergyCalibration.clamp(pair[1]);
                if (thresholds[index] == target) {
                    return false;
                }
                return execute(by, new MoveCommand<>(
                        "Set " + Energy.values()[index].label() + " to " + target,
                        () -> thresholds[index], value -> thresholds[index] = value, target));
            }
            case CHANNEL -> {
                if (EnergyCalibration.isSolution(thresholds)) {
                    phase = Phase.COMMANDER;
                    forgetHistory();
                    battle.begin(clock.getAsLong()); // the 5-minute clock starts now
                } else {
                    calibrationRejects++;
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean applyCommander(PlayerId by, String action, String argument) {
        if (!ANSWER.equals(action)) {
            return false;
        }
        int value;
        try {
            value = Integer.parseInt(argument.trim());
        } catch (NumberFormatException exception) {
            return false;
        }
        boolean changed = battle.submit(by, value, clock.getAsLong());
        if (battle.isDefeated()) {
            phase = Phase.DEFEATED;
        }
        return changed;
    }

    private static int[] parsePair(String argument) {
        String[] parts = argument.split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // Replication
    // ---------------------------------------------------------------------

    @Override
    protected Map<String, String> encodeState() {
        Map<String, String> state = new LinkedHashMap<>();
        state.put("phase", phase.name());
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            state.put("g" + i, Integer.toString(glyphs[i]));
            state.put("e" + i, Integer.toString(energies[i]));
            state.put("v" + i, Integer.toString(thresholds[i]));
        }
        state.put("gridRejects", Integer.toString(gridRejects));
        state.put("calRejects", Integer.toString(calibrationRejects));
        state.put("seq", Integer.toString(battle.sequenceIndex()));
        state.put("hits", Integer.toString(battle.hits()));
        state.put("regen", Integer.toString(battle.regenerations()));
        state.put("timeLeft", Long.toString(battle.hasBegun() ? battle.timeRemainingMs(clock.getAsLong()) : -1));
        Integer answerA = battle.answerOf(PlayerId.PLAYER_A);
        Integer answerB = battle.answerOf(PlayerId.PLAYER_B);
        state.put("ansA", answerA == null ? "" : answerA.toString());
        state.put("ansB", answerB == null ? "" : answerB.toString());
        // Relative, so the partner's clock never has to agree with ours.
        state.put("window", Long.toString(battle.windowRemainingMs(clock.getAsLong())));
        state.put("outcome", battle.lastOutcome().name());
        state.put("detail", battle.lastDetail());
        return state;
    }

    @Override
    protected void decodeState(Map<String, String> state) {
        try {
            phase = Phase.valueOf(state.getOrDefault("phase", Phase.GRID.name()));
        } catch (IllegalArgumentException exception) {
            phase = Phase.GRID;
        }
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            glyphs[i] = intValue(state, "g" + i, -1);
            energies[i] = intValue(state, "e" + i, -1);
            thresholds[i] = intValue(state, "v" + i, 0);
        }
        gridRejects = intValue(state, "gridRejects", 0);
        calibrationRejects = intValue(state, "calRejects", 0);
        CommanderBattle.Outcome outcome;
        try {
            outcome = CommanderBattle.Outcome.valueOf(state.getOrDefault("outcome", "NONE"));
        } catch (IllegalArgumentException exception) {
            outcome = CommanderBattle.Outcome.NONE;
        }
        long window;
        try {
            window = Long.parseLong(state.getOrDefault("window", "-1"));
        } catch (NumberFormatException exception) {
            window = -1;
        }
        long timeLeft;
        try {
            timeLeft = Long.parseLong(state.getOrDefault("timeLeft", "-1"));
        } catch (NumberFormatException exception) {
            timeLeft = -1;
        }
        battle.restore(intValue(state, "seq", 0), intValue(state, "hits", 0), intValue(state, "regen", 0),
                optionalInt(state.get("ansA")), optionalInt(state.get("ansB")),
                window, timeLeft, clock.getAsLong(), outcome, state.getOrDefault("detail", ""));
    }

    private static Integer optionalInt(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
