package com.paralives.engine.finale;

import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnergyCalibrationTest {
    @Test
    void theSolutionSatisfiesEveryEquationAndIsInRange() {
        for (EnergyCalibration.Equation equation : EnergyCalibration.allEquations()) {
            assertTrue(equation.holds(EnergyCalibration.SOLUTION), equation.text());
        }
        for (int value : EnergyCalibration.SOLUTION) {
            assertTrue(value >= EnergyCalibration.MIN && value <= EnergyCalibration.MAX);
        }
    }

    @Test
    void bothKingsEquationsTogetherHaveExactlyOneSolutionInRange() {
        assertEquals(1, EnergyCalibration.countSolutions(EnergyCalibration.allEquations(), Integer.MAX_VALUE));
    }

    @Test
    void everyEquationIsNeededForTheUniqueSolution() {
        var all = EnergyCalibration.allEquations();
        for (EnergyCalibration.Equation dropped : all) {
            var remaining = new java.util.ArrayList<>(all);
            remaining.remove(dropped);
            assertTrue(EnergyCalibration.countSolutions(remaining, 2) > 1, dropped.text());
        }
    }

    @Test
    void neitherKingsEquationsAreEnoughAlone() {
        assertTrue(EnergyCalibration.countSolutions(EnergyCalibration.KING_1_EQUATIONS, 2) > 1);
        assertTrue(EnergyCalibration.countSolutions(EnergyCalibration.KING_2_EQUATIONS, 2) > 1);
    }

    @Test
    void controlsAreSplitBetweenTheKings() {
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.SOLAR));
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.FLAME));
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.STAR));
        assertEquals(PlayerId.PLAYER_B, EnergyCalibration.ownerOf(Energy.FROST));
        assertEquals(PlayerId.PLAYER_B, EnergyCalibration.ownerOf(Energy.VOID));
        assertEquals(PlayerId.PLAYER_B, EnergyCalibration.ownerOf(Energy.LUNAR));
    }

    @Test
    void thresholdValuesRetainSingleUnitPrecisionWithinTheRange() {
        assertEquals(37, EnergyCalibration.clamp(37));
        assertEquals(EnergyCalibration.MIN, EnergyCalibration.clamp(EnergyCalibration.MIN - 1));
        assertEquals(EnergyCalibration.MAX, EnergyCalibration.clamp(EnergyCalibration.MAX + 1));
    }
}
