package com.paralives.engine.command;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandHistoryTest {
    @Test
    void undoAllReturnsToTheInitialStateAfterManyActions() {
        int[] slots = {0, 0, 0, 0, 0};
        StringBuilder signal = new StringBuilder();
        CommandHistory history = new CommandHistory();

        for (int i = 0; i < 40; i++) {
            int slot = i % slots.length;
            int target = i + 1;
            history.execute("A", new MoveCommand<>("set " + slot, () -> slots[slot], v -> slots[slot] = v, target));
            int before = signal.length();
            history.execute("B", new InteractCommand("dot", () -> signal.append('.'), () -> signal.setLength(before)));
        }
        assertEquals(80, history.size());
        assertFalse(history.wasUndoUsed());

        assertEquals(80, history.undoAll());

        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, slots);
        assertEquals("", signal.toString());
        assertFalse(history.canUndo());
        assertTrue(history.wasUndoUsed());
    }

    @Test
    void undoRevertsTheMostRecentCommandFirst() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();
        history.execute(new InteractCommand("one", () -> log.add("+1"), () -> log.add("-1")));
        history.execute(new InteractCommand("two", () -> log.add("+2"), () -> log.add("-2")));

        assertEquals("two", history.undo().orElseThrow().description());
        assertEquals(List.of("+1", "+2", "-2"), log);
        assertEquals(1, history.size());
    }

    @Test
    void eachOwnerUndoesOnlyTheirOwnCommands() {
        int[] glyph = {-1};
        int[] energy = {-1};
        CommandHistory history = new CommandHistory();
        history.execute("King 1", new MoveCommand<>("glyph", () -> glyph[0], v -> glyph[0] = v, 3));
        history.execute("King 2", new MoveCommand<>("energy", () -> energy[0], v -> energy[0] = v, 2));

        history.undo("King 1"); // not the newest command, but King 1's newest

        assertEquals(-1, glyph[0]);
        assertEquals(2, energy[0], "King 2's move is untouched");
        assertFalse(history.canUndo("King 1"));
        assertTrue(history.canUndo("King 2"));
        assertTrue(history.undo("nobody").isEmpty());
    }

    @Test
    void moveCommandRemembersWhatItReplaced() {
        int[] dial = {7};
        MoveCommand<Integer> move = new MoveCommand<>("dial", () -> dial[0], v -> dial[0] = v, 4);
        assertTrue(move.wouldChange());
        move.execute();
        assertEquals(4, dial[0]);
        assertFalse(move.wouldChange());
        move.undo();
        assertEquals(7, dial[0]);
    }

    @Test
    void clearForgetsWithoutUndoingAndRestartCountsAsUndo() {
        int[] value = {0};
        CommandHistory history = new CommandHistory();
        history.execute(new MoveCommand<>("v", () -> value[0], v -> value[0] = v, 5));
        history.clear();
        assertEquals(5, value[0]);
        assertFalse(history.canUndo());
        assertFalse(history.wasUndoUsed());
        history.markUndoUsed();
        assertTrue(history.wasUndoUsed());
    }

    @Test
    void historyIsBounded() {
        int[] value = {0};
        CommandHistory history = new CommandHistory();
        for (int i = 0; i < CommandHistory.MAX_SIZE + 50; i++) {
            int target = i;
            history.execute(new MoveCommand<>("v", () -> value[0], v -> value[0] = v, target));
        }
        assertEquals(CommandHistory.MAX_SIZE, history.size());
    }
}
