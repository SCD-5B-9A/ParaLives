package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * The Twin Clockwork: two linked mechanisms, one per dimension, run through ten beats.
 *
 * <p>King 1 can only turn the <b>Sun</b> gear and King 2 only the <b>Moon</b> gear. Each king's
 * indicator shows just the beats on which <em>their</em> gear must turn, so they must talk:
 * a beat on both lists is a "together" beat (both gears within {@link #TOGETHER_WINDOW_MS}),
 * a beat on neither list means either king lets the beat pass with Wait. The sequence is
 * shared, and any wrong action (or a together beat that times out) sends both kings back to the
 * start of the current stage (see {@link #STAGE_STARTS}). Undo is not offered here: mistakes
 * reset by rule.
 */
public final class TwinClockworkPuzzle extends CoopPuzzleModel {
    /** What a beat of the sequence asks for: one gear, both together, or letting it pass. */
    public enum Beat {
        SUN("Sun Gear"),
        MOON("Moon Gear"),
        WAIT("Wait"),
        TOGETHER("Together");

        private final String label;

        Beat(String label) {
            this.label = label;
        }

        /** Display name, e.g. "Sun Gear". */
        public String label() {
            return label;
        }
    }

    /** What happened on the most recent action, for the views' feedback line. */
    public enum Outcome {
        NONE,
        ADVANCED,
        HALF_TOGETHER,
        WRONG_ACTION,
        TOO_SLOW,
        COMPLETED
    }

    /** The ten beats, in order. */
    public static final List<Beat> SEQUENCE = List.of(
            Beat.SUN, Beat.WAIT, Beat.MOON, Beat.TOGETHER, Beat.WAIT,
            Beat.SUN, Beat.SUN, Beat.MOON, Beat.WAIT, Beat.TOGETHER);

    /** Both gears must turn within this window on a together beat. */
    public static final long TOGETHER_WINDOW_MS = 1200;

    /**
     * The ten beats are played in three stages (beats 1-3, 4-6 and 7-10). A mistake only sends
     * the gears back to the start of the current stage, not to beat 1, so planning and talking
     * matter more than flawless reflexes. These are the 0-based first beats of each stage.
     */
    public static final List<Integer> STAGE_STARTS = List.of(0, 3, 6);

    /** 1-based stage (1-3) containing 0-based beat index {@code step}. */
    public static int stageOf(int step) {
        int stage = 0;
        for (int i = 0; i < STAGE_STARTS.size(); i++) {
            if (step >= STAGE_STARTS.get(i)) {
                stage = i;
            }
        }
        return stage + 1;
    }

    /** 0-based first beat of the stage containing {@code step}. */
    public static int stageStart(int step) {
        return STAGE_STARTS.get(stageOf(step) - 1);
    }

    static final String SUN = "SUN";
    static final String MOON = "MOON";
    static final String WAIT = "WAIT";

    private final LongSupplier clock;
    private int step;
    private Beat pendingGear;          // first gear turned on a together beat, or null
    private long pendingSinceMs;       // authority only
    private Outcome lastOutcome = Outcome.NONE;
    private String lastDetail = "";
    private int resets;

    /** Creates the puzzle timed by the system clock. */
    public TwinClockworkPuzzle(String id, PuzzleChannel channel) {
        this(id, channel, System::currentTimeMillis);
    }

    /**
     * Creates the puzzle with an injectable clock (milliseconds), so tests can control the together
     * window.
     */
    public TwinClockworkPuzzle(String id, PuzzleChannel channel, LongSupplier clock) {
        super(id, channel);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** 1-based beats on which the Sun gear turns (alone or together). */
    public static List<Integer> sunBeats() {
        return beatsFor(Beat.SUN);
    }

    /** 1-based beats on which the Moon gear turns (alone or together). */
    public static List<Integer> moonBeats() {
        return beatsFor(Beat.MOON);
    }

    private static List<Integer> beatsFor(Beat gear) {
        List<Integer> beats = new ArrayList<>();
        for (int i = 0; i < SEQUENCE.size(); i++) {
            if (SEQUENCE.get(i) == gear || SEQUENCE.get(i) == Beat.TOGETHER) {
                beats.add(i + 1);
            }
        }
        return beats;
    }

    /** Number of beats already locked in (0-10). */
    public int step() {
        return step;
    }

    /** The gear already turned on the current together beat, or null. */
    public Beat pendingGear() {
        return pendingGear;
    }

    /** What the most recent action did. */
    public Outcome lastOutcome() {
        return lastOutcome;
    }

    /** Human-readable explanation of {@link #lastOutcome()}. */
    public String lastDetail() {
        return lastDetail;
    }

    /** How many times a mistake has sent the gears back. */
    public int resets() {
        return resets;
    }

    @Override
    public boolean isSolved() {
        return step >= SEQUENCE.size();
    }

    // --- actions ---

    /** King 1 turns the Sun gear. */
    public void turnSunGear() {
        perform(PlayerId.PLAYER_A, SUN, "");
    }

    /** King 2 turns the Moon gear. */
    public void turnMoonGear() {
        perform(PlayerId.PLAYER_B, MOON, "");
    }

    /** Either king lets the current beat pass. */
    public void letBeatPass(PlayerId by) {
        perform(by, WAIT, "");
    }

    /** Expires a together beat whose partner never turned their gear. Call regularly. */
    public void tick() {
        if (isAuthority() && pendingGear != null && clock.getAsLong() - pendingSinceMs > TOGETHER_WINDOW_MS) {
            reset(Outcome.TOO_SLOW, "Too slow! Both gears must turn together.");
            publish();
        }
    }

    @Override
    protected boolean applyAction(PlayerId by, String action, String argument) {
        if (isSolved() || !bothPresent()) {
            return false;
        }
        Beat input;
        switch (action) {
            case SUN -> input = Beat.SUN;
            case MOON -> input = Beat.MOON;
            case WAIT -> input = Beat.WAIT;
            default -> {
                return false;
            }
        }
        if ((input == Beat.SUN && by != PlayerId.PLAYER_A) || (input == Beat.MOON && by != PlayerId.PLAYER_B)) {
            return false; // each king can only reach their own gear
        }
        long now = clock.getAsLong();
        Beat expected = SEQUENCE.get(step);
        int beatNumber = step + 1;

        if (expected == Beat.TOGETHER) {
            if (input == Beat.WAIT) {
                reset(Outcome.WRONG_ACTION, "Beat " + beatNumber + " needed both gears, not Wait.");
                return true;
            }
            if (pendingGear == null) {
                pendingGear = input;
                pendingSinceMs = now;
                lastOutcome = Outcome.HALF_TOGETHER;
                lastDetail = input.label() + " turned. "
                        + (input == Beat.SUN ? "King 2: turn the Moon gear now!" : "King 1: turn the Sun gear now!");
                return true;
            }
            if (pendingGear == input) {
                return false; // the same gear twice changes nothing
            }
            if (now - pendingSinceMs > TOGETHER_WINDOW_MS) {
                reset(Outcome.TOO_SLOW, "Too slow! Both gears must turn together.");
                return true;
            }
            advance(beatNumber, "Both gears turned together");
            return true;
        }
        if (input == expected) {
            advance(beatNumber, expected == Beat.WAIT ? "The beat passed" : expected.label() + " turned");
        } else {
            reset(Outcome.WRONG_ACTION, "Wrong move on beat " + beatNumber + " (" + input.label()
                    + "). The gears jam.");
        }
        return true;
    }

    private void advance(int beatNumber, String what) {
        step++;
        pendingGear = null;
        if (isSolved()) {
            lastOutcome = Outcome.COMPLETED;
            lastDetail = "All ten beats synchronized! The passage opens.";
        } else {
            lastOutcome = Outcome.ADVANCED;
            lastDetail = "Beat " + beatNumber + " locked: " + what + ".";
        }
    }

    /** A mistake: back to the first beat of the current stage, for both kings. */
    private void reset(Outcome outcome, String detail) {
        int stage = stageOf(step);
        step = stageStart(step);
        pendingGear = null;
        resets++;
        lastOutcome = outcome;
        lastDetail = detail + " Back to the start of stage " + stage + " (beat " + (step + 1) + ").";
    }

    /** Restart Puzzle (pause menu): back to beat 1. */
    @Override
    protected void resetToStart() {
        step = 0;
        pendingGear = null;
        lastOutcome = Outcome.NONE;
        lastDetail = "";
    }

    @Override
    protected Map<String, String> encodeState() {
        Map<String, String> state = new LinkedHashMap<>();
        state.put("step", Integer.toString(step));
        state.put("pending", pendingGear == null ? "" : pendingGear.name());
        state.put("outcome", lastOutcome.name());
        state.put("detail", lastDetail);
        state.put("resets", Integer.toString(resets));
        return state;
    }

    @Override
    protected void decodeState(Map<String, String> state) {
        step = Math.max(0, Math.min(SEQUENCE.size(), intValue(state, "step", 0)));
        String pending = state.getOrDefault("pending", "");
        pendingGear = pending.isEmpty() ? null : Beat.valueOf(pending);
        try {
            lastOutcome = Outcome.valueOf(state.getOrDefault("outcome", "NONE"));
        } catch (IllegalArgumentException exception) {
            lastOutcome = Outcome.NONE;
        }
        lastDetail = state.getOrDefault("detail", "");
        resets = intValue(state, "resets", 0);
    }
}
