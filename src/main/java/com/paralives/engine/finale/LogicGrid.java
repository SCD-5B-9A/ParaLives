package com.paralives.engine.finale;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Phase 1 of the Paradox Engine, "The Alien Logic Grid": six terminals, each needing one
 * symbol and one energy. The engine's statements are split between the two kings, and neither
 * half pins down the arrangement alone; together exactly one arrangement fits.
 * {@code LogicGridTest} checks this by brute force over all 720 x 720 arrangements.
 *
 * <p>King 1 sets the symbols and King 2 sets the energies, so each king also needs the other
 * to act on their notes.
 */
public final class LogicGrid {
    /** Number of terminals, and so of symbols and energies in an arrangement. */
    public static final int POSITIONS = 6;

    /** The symbols that can be placed on a terminal. */
    public enum Glyph {
        MOON("Moon"), CROWN("Crown"), GEAR("Gear"), STAR("Star"), SUN("Sun"), PEARL("Pearl");

        private final String label;

        Glyph(String label) {
            this.label = label;
        }

        /** Display name, e.g. "Crown". */
        public String label() {
            return label;
        }
    }

    /** The energies that can power a terminal. */
    public enum Energy {
        FLAME("Flame"), FROST("Frost"), VOID("Void"), STAR("Star"), SOLAR("Solar"), LUNAR("Lunar");

        private final String label;

        Energy(String label) {
            this.label = label;
        }

        /** Display name, e.g. "Solar". */
        public String label() {
            return label;
        }
    }

    /** One statement from the engine, checked against a full arrangement. */
    public record Clue(String text, BiPredicate<Glyph[], Energy[]> rule) {
        /**
         * True if the given full arrangement (index = terminal position, left to right) satisfies this
         * clue.
         */
        public boolean holds(Glyph[] glyphs, Energy[] energies) {
            return rule.test(glyphs, energies);
        }
    }

    /** The arrangement that opens the gate, left to right. */
    public static final Glyph[] SOLUTION_GLYPHS = {
            Glyph.MOON, Glyph.CROWN, Glyph.STAR, Glyph.GEAR, Glyph.PEARL, Glyph.SUN
    };
    /** The energy for each terminal of the opening arrangement, left to right. */
    public static final Energy[] SOLUTION_ENERGIES = {
            Energy.FLAME, Energy.FROST, Energy.SOLAR, Energy.STAR, Energy.LUNAR, Energy.VOID
    };

    /** King 1's engine notes. */
    public static final List<Clue> KING_1_CLUES = List.of(
            new Clue("The Void terminal is the sixth, at the far right.",
                    (g, e) -> e[5] == Energy.VOID),
            new Clue("The Star sits somewhere to the right of the Moon.",
                    (g, e) -> indexOf(g, Glyph.STAR) > indexOf(g, Glyph.MOON)),
            new Clue("The Frost terminal is directly right of the Flame terminal.",
                    (g, e) -> indexOf(e, Energy.FROST) == indexOf(e, Energy.FLAME) + 1),
            new Clue("The Pearl sits immediately before the Sun.",
                    (g, e) -> indexOf(g, Glyph.SUN) == indexOf(g, Glyph.PEARL) + 1));

    /** King 2's engine notes. */
    public static final List<Clue> KING_2_CLUES = List.of(
            new Clue("The Crown symbol is powered by Frost.",
                    (g, e) -> e[indexOf(g, Glyph.CROWN)] == Energy.FROST),
            new Clue("The Star symbol is powered by Solar.",
                    (g, e) -> e[indexOf(g, Glyph.STAR)] == Energy.SOLAR),
            new Clue("The middle terminal is powered by neither Star nor Void.",
                    (g, e) -> e[2] != Energy.STAR && e[2] != Energy.VOID),
            new Clue("The Gear symbol is powered by Star.",
                    (g, e) -> e[indexOf(g, Glyph.GEAR)] == Energy.STAR),
            new Clue("The Gear sits somewhere to the right of the Moon.",
                    (g, e) -> indexOf(g, Glyph.GEAR) > indexOf(g, Glyph.MOON)));

    private LogicGrid() {
    }

    /** True if every position is filled with the solution's symbol and energy. */
    public static boolean isSolution(Glyph[] glyphs, Energy[] energies) {
        return Arrays.equals(glyphs, SOLUTION_GLYPHS) && Arrays.equals(energies, SOLUTION_ENERGIES);
    }

    /** All clues, both kings' notes. */
    public static List<Clue> allClues() {
        List<Clue> all = new ArrayList<>(KING_1_CLUES);
        all.addAll(KING_2_CLUES);
        return all;
    }

    /** Number of arrangements (distinct symbols, distinct energies) satisfying every clue. */
    public static int countSolutions(List<Clue> clues) {
        int count = 0;
        List<Glyph[]> glyphOrders = permutations(Glyph.values());
        List<Energy[]> energyOrders = permutations(Energy.values());
        for (Glyph[] glyphs : glyphOrders) {
            for (Energy[] energies : energyOrders) {
                boolean fits = true;
                for (Clue clue : clues) {
                    if (!clue.holds(glyphs, energies)) {
                        fits = false;
                        break;
                    }
                }
                if (fits) {
                    count++;
                }
            }
        }
        return count;
    }

    private static <T> int indexOf(T[] values, T target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) {
                return i;
            }
        }
        return -1;
    }

    static <T> List<T[]> permutations(T[] items) {
        List<T[]> out = new ArrayList<>();
        permute(items.clone(), 0, out);
        return out;
    }

    private static <T> void permute(T[] items, int start, List<T[]> out) {
        if (start == items.length) {
            out.add(items.clone());
            return;
        }
        for (int i = start; i < items.length; i++) {
            T swap = items[start];
            items[start] = items[i];
            items[i] = swap;
            permute(items, start + 1, out);
            items[i] = items[start];
            items[start] = swap;
        }
    }
}
