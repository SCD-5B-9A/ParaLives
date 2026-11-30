package com.paralives.app.view.screens;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScreenLogicTest {
    @Test
    void solveTimesAreShownAsMinutesSecondsTenths() {
        assertEquals("0:00.0", LeaderboardScreen.formatTime(0));
        assertEquals("0:09.8", LeaderboardScreen.formatTime(9_870));
        assertEquals("1:23.4", LeaderboardScreen.formatTime(83_450));
        assertEquals("12:00.0", LeaderboardScreen.formatTime(720_000));
    }

    @Test
    void puzzleNumbersComeFromVideoNamesAndCheckpointIds() {
        assertEquals(1, GameScreen.puzzleNumber("puzzle1.mp4"));
        assertEquals(3, GameScreen.puzzleNumber("puzzle3.mp4"));
        assertEquals(4, GameScreen.puzzleNumber("PLAYER_A-puzzle-4"));
        assertEquals(2, GameScreen.puzzleNumber("PLAYER_B-puzzle-2"));
        assertEquals(-1, GameScreen.puzzleNumber("intro.mp4"));
    }
}
