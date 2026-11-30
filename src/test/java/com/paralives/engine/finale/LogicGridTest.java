package com.paralives.engine.finale;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogicGridTest {
    @Test
    void theSolutionSatisfiesEveryClue() {
        for (LogicGrid.Clue clue : LogicGrid.allClues()) {
            assertTrue(clue.holds(LogicGrid.SOLUTION_GLYPHS, LogicGrid.SOLUTION_ENERGIES), clue.text());
        }
        assertTrue(LogicGrid.isSolution(LogicGrid.SOLUTION_GLYPHS, LogicGrid.SOLUTION_ENERGIES));
    }

    @Test
    void bothKingsNotesTogetherAllowExactlyOneArrangement() {
        assertEquals(1, LogicGrid.countSolutions(LogicGrid.allClues()));
    }

    @Test
    void neitherKingCanSolveItAlone() {
        assertTrue(LogicGrid.countSolutions(LogicGrid.KING_1_CLUES) > 1, "King 1's notes alone");
        assertTrue(LogicGrid.countSolutions(LogicGrid.KING_2_CLUES) > 1, "King 2's notes alone");
    }

    @Test
    void everyClueIsNeeded() {
        List<LogicGrid.Clue> all = LogicGrid.allClues();
        for (LogicGrid.Clue dropped : all) {
            List<LogicGrid.Clue> rest = new ArrayList<>(all);
            rest.remove(dropped);
            assertTrue(LogicGrid.countSolutions(rest) > 1, "redundant clue: " + dropped.text());
        }
    }

    @Test
    void anIncompleteArrangementIsNotASolution() {
        LogicGrid.Glyph[] glyphs = LogicGrid.SOLUTION_GLYPHS.clone();
        glyphs[4] = null;
        assertFalse(LogicGrid.isSolution(glyphs, LogicGrid.SOLUTION_ENERGIES));
    }
}
