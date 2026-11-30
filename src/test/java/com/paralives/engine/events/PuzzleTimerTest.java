package com.paralives.engine.events;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PuzzleTimerTest {
    private final AtomicLong now = new AtomicLong(1_000_000);
    private final PuzzleTimer timer = new PuzzleTimer(now::get);

    private void advance(long millis) {
        now.addAndGet(millis);
    }

    @Test
    void puzzleTimeRunsFromFirstOpenToSolve() {
        timer.startRun();
        advance(5_000);
        timer.startPuzzle(2);
        advance(30_000);
        timer.startPuzzle(2); // reopening does not restart the clock
        advance(12_000);

        assertEquals(42_000, timer.stopPuzzle(2));
        advance(9_000);
        assertEquals(42_000, timer.stopPuzzle(2), "a solved puzzle keeps its time");
        assertFalse(timer.isPuzzleRunning(2));
    }

    @Test
    void pausedTimeIsNotCounted() {
        timer.startRun();
        timer.startPuzzle(1);
        advance(10_000);
        timer.pause();
        advance(60_000); // pause menu / cutscene
        assertTrue(timer.isPaused());
        assertEquals(10_000, timer.runElapsedMs(), "run clock is frozen while paused");
        timer.resume();
        advance(5_000);

        assertEquals(15_000, timer.stopPuzzle(1));
        assertEquals(15_000, timer.runElapsedMs());
    }

    @Test
    void pausesBeforeAPuzzleStartsDoNotAffectIt() {
        timer.startRun();
        timer.pause();
        advance(20_000);
        timer.resume();
        timer.startPuzzle(3);
        advance(7_000);
        assertEquals(7_000, timer.stopPuzzle(3));
        assertEquals(7_000, timer.runElapsedMs());
    }

    @Test
    void puzzlesNeverOpenedHereHaveNoTime() {
        timer.startRun();
        assertEquals(-1, timer.stopPuzzle(4));
    }

    @Test
    void startRunResetsEverything() {
        timer.startRun();
        timer.startPuzzle(1);
        advance(3_000);
        timer.pause();
        timer.startRun();
        assertFalse(timer.isPaused());
        assertEquals(0, timer.runElapsedMs());
        assertEquals(-1, timer.stopPuzzle(1));
    }

    @Test
    void clockFormatting() {
        assertEquals("0:00", PuzzleTimer.formatClock(0));
        assertEquals("1:23", PuzzleTimer.formatClock(83_999));
        assertEquals("1:02:03", PuzzleTimer.formatClock(3_723_000));
    }

    @Test
    void puzzleNumbersFromIdsAndVideos() {
        assertEquals(1, PuzzleNumbers.of("puzzle1.mp4"));
        assertEquals(4, PuzzleNumbers.of("PLAYER_A-puzzle-4"));
        assertEquals(5, PuzzleNumbers.of("PLAYER_B-paradox-engine"));
        assertEquals(-1, PuzzleNumbers.of("intro.mp4"));
        assertEquals(-1, PuzzleNumbers.of(null));
    }

    @Test
    void undoTrackerListensForCommandUndone() {
        GameEventBus bus = new GameEventBus();
        UndoTracker tracker = new UndoTracker();
        GameEventBus.Subscription subscription = tracker.attach(bus);

        assertFalse(tracker.usedUndo(1));
        bus.publish(new GameEvent.CommandUndone(1, "removed a dot"));
        assertTrue(tracker.usedUndo(1));
        assertFalse(tracker.usedUndo(2));

        tracker.markUndo(2);
        assertTrue(tracker.usedUndo(2));
        tracker.reset();
        assertFalse(tracker.usedUndo(1));

        subscription.close();
        bus.publish(new GameEvent.CommandUndone(3, "after detach"));
        assertFalse(tracker.usedUndo(3));
    }

    @Test
    void continuedGamesResumeTheRunClockFromTheSavedTime() {
        timer.startRun();
        timer.restoreRunElapsed(600_000);
        org.junit.jupiter.api.Assertions.assertEquals(600_000, timer.runElapsedMs());
        now.addAndGet(5_000);
        timer.pause();
        now.addAndGet(60_000); // paused time is not counted
        timer.resume();
        org.junit.jupiter.api.Assertions.assertEquals(605_000, timer.runElapsedMs());
    }
}
