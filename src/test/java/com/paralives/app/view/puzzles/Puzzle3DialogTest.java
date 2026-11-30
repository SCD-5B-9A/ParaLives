package com.paralives.app.view.puzzles;

import com.paralives.engine.codebreaker.CodebreakerEngine;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Puzzle3DialogTest {
    private final CodebreakerEngine engine = new CodebreakerEngine();

    @Test
    void gateSolvesOnlyWithThePlayersOwnCode() {
        assertEquals(Puzzle3Dialog.GateResult.SOLVED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "982"));
        assertEquals(Puzzle3Dialog.GateResult.SOLVED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_B, " 973 "));
        assertEquals(Puzzle3Dialog.GateResult.DENIED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "973"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "98"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, "abc"));
        assertEquals(Puzzle3Dialog.GateResult.MALFORMED, Puzzle3Dialog.checkGate(engine, PlayerId.PLAYER_A, null));
    }

    @Test
    void labelsPlayers() {
        assertEquals("Player 1", Puzzle3Dialog.playerLabel(PlayerId.PLAYER_A));
        assertEquals("Player 2", Puzzle3Dialog.playerLabel(PlayerId.PLAYER_B));
    }
}
