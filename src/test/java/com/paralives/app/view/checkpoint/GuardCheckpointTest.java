package com.paralives.app.view.checkpoint;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardCheckpointTest {
    @Test
    void solvedListenersRunExactlyOnce() {
        BufferedImage sprite = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        GuardCheckpoint checkpoint = new GuardCheckpoint("PLAYER_A-puzzle-2", "Puzzle 2", 100, 230,
                sprite, sprite, new String[0], new String[0], Runnable::run);
        int[] calls = {0};
        checkpoint.addSolvedListener(() -> calls[0]++);

        checkpoint.markSolved();
        checkpoint.markSolved(); // e.g. the partner's realm reports it too

        assertEquals(1, calls[0]);
        assertTrue(checkpoint.isSolved());
    }

    @Test
    void swapsSpriteAndUnblocksWhenPuzzleIsSolved() {
        BufferedImage blocking = new BufferedImage(138, 192, BufferedImage.TYPE_INT_ARGB);
        BufferedImage solved = new BufferedImage(120, 192, BufferedImage.TYPE_INT_ARGB);

        GuardCheckpoint checkpoint = new GuardCheckpoint(
                "puzzle-1",
                "Puzzle 1",
                1020.0,
                230.0,
                blocking,
                solved,
                new String[]{"Halt!", "(Press %s)"},
                new String[]{"You may pass."},
                Runnable::run);

        assertFalse(checkpoint.isSolved());
        assertSame(blocking, checkpoint.activeSprite());
        assertArrayEquals(new String[]{"Halt!", "(Press E)"}, checkpoint.activeSpeechLines("E"));

        double clamped = checkpoint.clampPlayerX(1100.0, 110, 720);
        assertTrue(clamped < 1020.0);

        checkpoint.launchPuzzle();

        assertTrue(checkpoint.isSolved());
        assertSame(solved, checkpoint.activeSprite());
        assertArrayEquals(new String[]{"You may pass."}, checkpoint.activeSpeechLines("E"));
        assertEquals(1100.0, checkpoint.clampPlayerX(1100.0, 110, 720), 0.01);
    }

    @Test
    void detectsProximityScaledByViewportHeight() {
        BufferedImage sprite = new BufferedImage(100, 192, BufferedImage.TYPE_INT_ARGB);
        GuardCheckpoint checkpoint = new GuardCheckpoint(
                "puzzle-2",
                "Puzzle 2",
                1000.0,
                200.0,
                sprite,
                sprite,
                new String[0],
                new String[0],
                null);

        assertTrue(checkpoint.isPlayerNear(850.0, 720));
        assertFalse(checkpoint.isPlayerNear(700.0, 720));
        assertTrue(checkpoint.isPlayerNear(1250.0, 1080));
    }
}

