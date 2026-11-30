package com.paralives.engine.finale;

import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.input.PlayerId;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Phase 2 of the Paradox Engine, "Energy Calibration": five threshold controls, one per
 * energy, each from {@value #MIN} to {@value #MAX}. The relationships are split between the
 * kings and so are the controls: King 1 sets Solar, Flame and Storm; King 2 sets Frost and
 * Void. Neither king's equations fix the values alone; together they have exactly one
 * solution in range ({@code EnergyCalibrationTest} checks every combination).
 *
 * <p>Values are indexed by {@link Energy#ordinal()}: Solar, Void, Frost, Flame, Storm.
 */
public final class EnergyCalibration {
    /** Lowest value a threshold control can take. */
    public static final int MIN = 0;
    /** Highest value a threshold control can take. */
    public static final int MAX = 40;

    /** Solar 5, Void 32, Frost 9, Flame 18, Storm 23. */
    public static final int[] SOLUTION = {5, 32, 9, 18, 23};

    /** One relationship between the thresholds. */
    public record Equation(String text, Predicate<int[]> rule) {
        /** True if {@code values} (indexed by {@link Energy#ordinal()}) satisfy this equation. */
        public boolean holds(int[] values) {
            return rule.test(values);
        }
    }

    private static final int SOLAR = Energy.SOLAR.ordinal();
    private static final int VOID = Energy.VOID.ordinal();
    private static final int FROST = Energy.FROST.ordinal();
    private static final int FLAME = Energy.FLAME.ordinal();
    private static final int STORM = Energy.STORM.ordinal();

    /** The relationships King 1 can see. */
    public static final List<Equation> KING_1_EQUATIONS = List.of(
            new Equation("Flame is exactly twice Frost.", v -> v[FLAME] == 2 * v[FROST]),
            new Equation("Storm equals Flame plus Solar.", v -> v[STORM] == v[FLAME] + v[SOLAR]),
            new Equation("Solar and Void add up to 37.", v -> v[SOLAR] + v[VOID] == 37));

    /** The relationships King 2 can see. */
    public static final List<Equation> KING_2_EQUATIONS = List.of(
            new Equation("Frost is Solar plus 4.", v -> v[FROST] == v[SOLAR] + 4),
            new Equation("Void equals Storm plus Frost.", v -> v[VOID] == v[STORM] + v[FROST]));

    private EnergyCalibration() {
    }

    /** The king who works the control for {@code energy}. */
    public static PlayerId ownerOf(Energy energy) {
        return switch (energy) {
            case SOLAR, FLAME, STORM -> PlayerId.PLAYER_A;
            case FROST, VOID -> PlayerId.PLAYER_B;
        };
    }

    /** True if {@code values} are exactly the {@linkplain #SOLUTION unique solution}. */
    public static boolean isSolution(int[] values) {
        return java.util.Arrays.equals(values, SOLUTION);
    }

    /** Both kings' equations combined, as a new list. */
    public static List<Equation> allEquations() {
        List<Equation> all = new ArrayList<>(KING_1_EQUATIONS);
        all.addAll(KING_2_EQUATIONS);
        return all;
    }

    /** Limits {@code value} to {@link #MIN} to {@link #MAX}. */
    public static int clamp(int value) {
        return Math.max(MIN, Math.min(MAX, value));
    }

    /**
     * Number of in-range value sets satisfying {@code equations}, counting at most
     * {@code limit} (so "is it ambiguous?" stays fast).
     */
    public static int countSolutions(List<Equation> equations, int limit) {
        int count = 0;
        int[] v = new int[5];
        for (v[0] = MIN; v[0] <= MAX; v[0]++) {
            for (v[1] = MIN; v[1] <= MAX; v[1]++) {
                for (v[2] = MIN; v[2] <= MAX; v[2]++) {
                    for (v[3] = MIN; v[3] <= MAX; v[3]++) {
                        for (v[4] = MIN; v[4] <= MAX; v[4]++) {
                            boolean fits = true;
                            for (Equation equation : equations) {
                                if (!equation.holds(v)) {
                                    fits = false;
                                    break;
                                }
                            }
                            if (fits && ++count >= limit) {
                                return count;
                            }
                        }
                    }
                }
            }
        }
        return count;
    }
}
