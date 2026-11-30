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
    void neitherKingsEquationsAreEnoughAlone() {
        assertTrue(EnergyCalibration.countSolutions(EnergyCalibration.KING_1_EQUATIONS, 2) > 1);
        assertTrue(EnergyCalibration.countSolutions(EnergyCalibration.KING_2_EQUATIONS, 2) > 1);
    }

    @Test
    void controlsAreSplitBetweenTheKings() {
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.SOLAR));
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.FLAME));
        assertEquals(PlayerId.PLAYER_A, EnergyCalibration.ownerOf(Energy.STORM));
        assertEquals(PlayerId.PLAYER_B, EnergyCalibration.ownerOf(Energy.FROST));
        assertEquals(PlayerId.PLAYER_B, EnergyCalibration.ownerOf(Energy.VOID));
    }
}
