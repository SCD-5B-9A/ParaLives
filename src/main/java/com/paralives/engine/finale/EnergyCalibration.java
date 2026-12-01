package com.paralives.engine.finale;

import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.input.PlayerId;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Phase 2 of the Paradox Engine, "Energy Calibration": six threshold controls, one per
 * energy, each from {@value #MIN} to {@value #MAX}. The relationships are split between the
 * kings and so are the controls: King 1 sets Solar, Flame and Star; King 2 sets Frost, Void
 * and Lunar. Neither king's equations fix the values alone; together they have exactly one
 * solution in range.
 *
 * <p>Values are indexed by {@link Energy#ordinal()}: Flame, Frost, Void, Star, Solar, Lunar.
 */
public final class EnergyCalibration {
    /** Lowest value a threshold control can take. */
    public static final int MIN = 0;
    /** Highest value a threshold control can take. */
    public static final int MAX = 160;

    /** Flame 72, Frost 36, Void 148, Star 144, Solar 4, Lunar 40. */
    public static final int[] SOLUTION = {72, 36, 148, 144, 4, 40};

    /** One relationship between the thresholds. */
    public record Equation(String text, Predicate<int[]> rule, Predicate<int[]> possibleRule) {
        public Equation(String text, Predicate<int[]> rule) {
            this(text, rule, values -> true);
        }

        /** True if {@code values} (indexed by {@link Energy#ordinal()}) satisfy this equation. */
        public boolean holds(int[] values) {
            return rule.test(values);
        }

        private boolean couldHold(int[] partialValues) {
            return possibleRule.test(partialValues);
        }
    }

    private static final int FLAME = Energy.FLAME.ordinal();
    private static final int FROST = Energy.FROST.ordinal();
    private static final int VOID = Energy.VOID.ordinal();
    private static final int STAR = Energy.STAR.ordinal();
    private static final int SOLAR = Energy.SOLAR.ordinal();
    private static final int LUNAR = Energy.LUNAR.ordinal();
    private static final int[] SEARCH_ORDER = {SOLAR, FROST, FLAME, STAR, VOID, LUNAR};

    /** The relationships King 1 can see. */
    public static final List<Equation> KING_1_EQUATIONS = List.of(
            equalTo("Solar is exactly 4.", SOLAR, 4),
            multiple("Flame is exactly twice Frost.", FLAME, FROST, 2),
            multiple("Star is exactly twice Flame.", STAR, FLAME, 2));

    /** The relationships King 2 can see. */
    public static final List<Equation> KING_2_EQUATIONS = List.of(
            multiple("Frost is Solar times 9.", FROST, SOLAR, 9),
            sum("Void equals Star plus Solar.", VOID, STAR, SOLAR),
            sum("Lunar equals Solar plus Frost.", LUNAR, SOLAR, FROST));

    private EnergyCalibration() {
    }

    /** The king who works the control for {@code energy}. */
    public static PlayerId ownerOf(Energy energy) {
        return switch (energy) {
            case SOLAR, FLAME, STAR -> PlayerId.PLAYER_A;
            case FROST, VOID, LUNAR -> PlayerId.PLAYER_B;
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
        if (limit <= 0) {
            return 0;
        }
        int[] values = new int[Energy.values().length];
        java.util.Arrays.fill(values, -1);
        return countSolutions(equations, values, 0, limit);
    }

    private static int countSolutions(List<Equation> equations, int[] values, int depth, int limit) {
        if (depth == SEARCH_ORDER.length) {
            return equations.stream().allMatch(equation -> equation.holds(values)) ? 1 : 0;
        }
        int count = 0;
        int energy = SEARCH_ORDER[depth];
        for (int value = MIN; value <= MAX; value++) {
            values[energy] = value;
            boolean possible = equations.stream().allMatch(equation -> equation.couldHold(values));
            if (possible) {
                count += countSolutions(equations, values, depth + 1, limit - count);
                if (count >= limit) {
                    values[energy] = -1;
                    return count;
                }
            }
        }
        values[energy] = -1;
        return count;
    }

    private static Equation equalTo(String text, int index, int expected) {
        return new Equation(text, values -> values[index] == expected,
                values -> values[index] < 0 || values[index] == expected);
    }

    private static Equation multiple(String text, int result, int base, int factor) {
        return new Equation(text, values -> values[result] == values[base] * factor, values -> {
            int resultValue = values[result];
            int baseValue = values[base];
            if (resultValue >= 0 && baseValue >= 0) {
                return resultValue == baseValue * factor;
            }
            if (resultValue >= 0) {
                return resultValue % factor == 0 && resultValue / factor <= MAX;
            }
            return baseValue < 0 || baseValue * factor <= MAX;
        });
    }

    private static Equation sum(String text, int result, int first, int second) {
        return new Equation(text, values -> values[result] == values[first] + values[second], values -> {
            int firstValue = values[first];
            int secondValue = values[second];
            int resultValue = values[result];
            if (firstValue >= 0 && secondValue >= 0) {
                int sum = firstValue + secondValue;
                return resultValue < 0 ? sum <= MAX : resultValue == sum;
            }
            if (resultValue >= 0) {
                int assignedSum = Math.max(0, firstValue) + Math.max(0, secondValue);
                int remainingTerms = (firstValue < 0 ? 1 : 0) + (secondValue < 0 ? 1 : 0);
                return resultValue >= assignedSum
                        && resultValue <= assignedSum + remainingTerms * MAX;
            }
            return true;
        });
    }
}
