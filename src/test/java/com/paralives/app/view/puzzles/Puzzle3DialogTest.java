package com.paralives.app.view.puzzles;

import com.paralives.engine.codebreaker.CodebreakerEngine;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Puzzle3DialogTest {
    private final CodebreakerEngine engine = new CodebreakerEngine();

    @org.junit.jupiter.api.BeforeEach
    void freshSession() {
        Puzzle3Dialog.resetVerifiedCodes();
    }

    @Test
    void handGuessesAreRefusedUntilTheProgramCracksTheCode() {
        assertEquals(Puzzle3Dialog.GateResult.UNVERIFIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "982"),
                "even the right code is refused if no program found it");
        assertEquals(Puzzle3Dialog.GateResult.UNVERIFIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "123"));

        Puzzle3Dialog.markVerified(PlayerId.PLAYER_A, "982"); // the terminal reported ACCESS GRANTED
        assertEquals(Puzzle3Dialog.GateResult.SOLVED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, " 982 "));
        assertEquals(Puzzle3Dialog.GateResult.UNVERIFIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_B, "982"),
                "King 1's cracked code does not unlock King 2's gate");

        Puzzle3Dialog.resetVerifiedCodes();
        assertEquals(Puzzle3Dialog.GateResult.UNVERIFIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "982"),
                "a new game session forgets cracked codes");
    }

    @Test
    void gateSolvesOnlyWithThePlayersOwnCode() {
        Puzzle3Dialog.markVerified(PlayerId.PLAYER_A, "982");
        Puzzle3Dialog.markVerified(PlayerId.PLAYER_A, "973");
        Puzzle3Dialog.markVerified(PlayerId.PLAYER_B, "973");
        assertEquals(Puzzle3Dialog.GateResult.SOLVED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "982"));
        assertEquals(Puzzle3Dialog.GateResult.SOLVED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_B, " 973 "));
        assertEquals(Puzzle3Dialog.GateResult.DENIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "973"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "98"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "abc"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, null));
    }

    @Test
    void labelsPlayers() {
        assertEquals("King 1", Puzzle3Dialog.playerLabel(PlayerId.PLAYER_A));
        assertEquals("King 2", Puzzle3Dialog.playerLabel(PlayerId.PLAYER_B));
    }
}
