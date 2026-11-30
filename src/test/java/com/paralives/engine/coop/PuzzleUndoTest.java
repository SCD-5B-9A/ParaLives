package com.paralives.engine.coop;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.finale.EnergyCalibration;
import com.paralives.engine.finale.LogicGrid;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;
import com.paralives.engine.finale.ParadoxEngine;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Command-pattern undo and restart on every co-op puzzle that offers them. */
class PuzzleUndoTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final CoopPuzzles puzzles = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get);
    private final GameEventBus bus = new GameEventBus();
    private final List<GameEvent> events = new ArrayList<>();

    PuzzleUndoTest() {
        puzzles.setEventBus(bus);
        bus.subscribeAll(events::add);
    }

    private static void openBoth(CoopPuzzleModel model) {
        model.viewOpened(PlayerId.PLAYER_A);
        model.viewOpened(PlayerId.PLAYER_B);
    }

    @Test
    void morseUndoTakesBackSignalsOneAtATime() {
        TransmissionPuzzle morse = puzzles.transmission();
        openBoth(morse);
        morse.sendDash();
        morse.sendDot();
        morse.sendLetterGap();
        morse.sendDot();
        String full = morse.signal();

        morse.undo();
        assertEquals(full.substring(0, full.length() - 1), morse.signal());
        morse.undo(); // the letter gap goes as one step
        assertEquals("-.", morse.signal());
        assertTrue(morse.canUndo(PlayerId.PLAYER_B));
        assertFalse(morse.canUndo(PlayerId.PLAYER_A), "King 1 never sent anything");

        morse.clearSignal();
        assertEquals("", morse.signal());
        morse.undo(); // undoing a clear brings the signal back
        assertEquals("-.", morse.signal());

        assertTrue(puzzles.undoUsed(1));
        assertTrue(events.contains(new GameEvent.CommandUndone(1, "Send dot")));
    }

    @Test
    void restartEmptiesTheSignalForBothKings() {
        TransmissionPuzzle morse = puzzles.transmission();
        openBoth(morse);
        morse.sendDot();
        morse.guess("WRONG");
        assertEquals(1, morse.wrongGuesses());

        morse.restart();

        assertEquals("", morse.signal());
        assertEquals(0, morse.wrongGuesses());
        assertFalse(morse.canUndo(PlayerId.PLAYER_B), "restart clears the history");
        assertEquals(1, morse.resetCount());
        assertTrue(events.contains(new GameEvent.PuzzleReset(1)));
        assertTrue(morse.undoUsed());
    }

    @Test
    void combinationDialsAreSharedAndUndoable() {
        DividedCombinationPuzzle vault = puzzles.combination();
        openBoth(vault);
        vault.turnDial(1, 4);
        vault.turnDial(2, -8); // wraps: 0 - 8 -> 2
        assertEquals("042", vault.dialCode());

        vault.undo(PlayerId.PLAYER_B);
        assertEquals("040", vault.dialCode());
        vault.turnDial(2, 2);
        vault.submitDials();
        assertTrue(vault.isSolved());
        assertFalse(vault.canUndo(PlayerId.PLAYER_B), "no undo once solved");
    }

    @Test
    void combinationRestartZeroesDialsAndAttempts() {
        DividedCombinationPuzzle vault = puzzles.combination();
        openBoth(vault);
        vault.turnDial(0, 3);
        vault.submitDials();
        assertEquals(1, vault.failedAttempts());

        vault.restart();
        assertEquals("000", vault.dialCode());
        assertEquals(0, vault.failedAttempts());
    }

    @Test
    void logicGridUndoIsPerKing() {
        ParadoxEngine engine = puzzles.paradoxEngine();
        openBoth(engine);
        engine.setGlyph(0, Glyph.MOON);
        engine.setEnergy(0, Energy.FLAME);
        engine.setGlyph(0, Glyph.SUN); // King 1 changes their mind

        engine.undo(PlayerId.PLAYER_A);
        assertSame(Glyph.MOON, engine.glyphAt(0));
        assertSame(Energy.FLAME, engine.energyAt(0), "King 2's energy is untouched");
        engine.undo(PlayerId.PLAYER_A);
        assertNull(engine.glyphAt(0));

        engine.undoLatest(); // split screen: whoever acted last
        assertNull(engine.energyAt(0));
    }

    @Test
    void calibrationStepsAreUndoableAndPhasesForgetOldMoves() {
        ParadoxEngine engine = puzzles.paradoxEngine();
        openBoth(engine);
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            engine.setGlyph(i, LogicGrid.SOLUTION_GLYPHS[i]);
            engine.setEnergy(i, LogicGrid.SOLUTION_ENERGIES[i]);
        }
        engine.engage(PlayerId.PLAYER_A);
        assertEquals(ParadoxEngine.Phase.CALIBRATION, engine.phase());
        assertFalse(engine.canUndoAny(), "grid moves can't be undone after engaging");

        engine.setThreshold(Energy.SOLAR, 1);
        engine.setThreshold(Energy.SOLAR, 6);
        engine.setThreshold(Energy.SOLAR, 5);
        engine.undo(EnergyCalibration.ownerOf(Energy.SOLAR));
        assertEquals(6, engine.threshold(Energy.SOLAR));

        engine.restart(); // restarts the calibration phase only
        assertEquals(0, engine.threshold(Energy.SOLAR));
        assertEquals(ParadoxEngine.Phase.CALIBRATION, engine.phase(), "phase 1 is kept");
    }

    @Test
    void clockworkAndCodebreakerOfferNoUndo() {
        assertFalse(puzzles.clockwork().supportsUndo());
        assertTrue(puzzles.clockwork().supportsRestart());
        assertFalse(puzzles.codebreaker().supportsUndo());
        assertFalse(puzzles.codebreaker().supportsRestart());
    }

    @Test
    void restartCandidateIsTheLastOpenedUnsolvedPuzzle() {
        assertNull(puzzles.restartCandidate());
        puzzles.transmission().viewOpened(PlayerId.PLAYER_A);
        puzzles.combination().viewOpened(PlayerId.PLAYER_B);
        assertSame(puzzles.combination(), puzzles.restartCandidate());

        puzzles.codebreaker().viewOpened(PlayerId.PLAYER_A);
        assertNull(puzzles.restartCandidate(), "the Codebreaker can't be restarted");
    }

    @Test
    void undoTrackingIsPerPuzzle() {
        DividedCombinationPuzzle vault = puzzles.combination();
        openBoth(vault);
        vault.turnDial(0, 1);
        assertFalse(puzzles.undoUsed(2));
        vault.undo(PlayerId.PLAYER_B);
        assertTrue(puzzles.undoUsed(2));
        assertFalse(puzzles.undoUsed(1));
        assertFalse(puzzles.undoUsed(5));
        assertEquals(2, vault.puzzleNumber());
        assertEquals(5, puzzles.paradoxEngine().puzzleNumber());
    }
}
