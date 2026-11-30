package com.paralives.engine.coop;

import com.paralives.engine.coop.DividedCombinationPuzzle.Clue;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rules of every co-op puzzle, played both in split-screen and over a loopback "LAN". */
class CoopPuzzlesTest {

    /** Two linked sessions, as if each king were on their own laptop. */
    private static CoopPuzzles[] lanPair(long[] clock) {
        LoopbackPuzzleChannel[] channels = LoopbackPuzzleChannel.pair();
        return new CoopPuzzles[]{
                new CoopPuzzles(channels[0], () -> clock[0]),
                new CoopPuzzles(channels[1], () -> clock[0])};
    }

    private static void openBoth(CoopPuzzleModel kingOneView, CoopPuzzleModel kingTwoView) {
        kingOneView.viewOpened(PlayerId.PLAYER_A);
        kingTwoView.viewOpened(PlayerId.PLAYER_B);
    }

    // ---------------------------------------------------------------- presence

    @Test
    void puzzleWaitsUntilBothKingsHaveItOpen() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        TransmissionPuzzle kingOne = lan[0].transmission();
        TransmissionPuzzle kingTwo = lan[1].transmission();

        kingTwo.viewOpened(PlayerId.PLAYER_B);
        kingTwo.sendDot();
        assertFalse(kingOne.bothPresent());
        assertEquals("", kingOne.signal(), "signals are ignored until King 1 arrives");

        kingOne.viewOpened(PlayerId.PLAYER_A);
        assertTrue(kingOne.bothPresent());
        assertTrue(kingTwo.bothPresent(), "King 2 learns that King 1 arrived");
    }

    @Test
    void closingAndReopeningKeepsProgress() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        TransmissionPuzzle kingOne = lan[0].transmission();
        TransmissionPuzzle kingTwo = lan[1].transmission();
        openBoth(kingOne, kingTwo);
        kingTwo.sendDash();
        kingTwo.sendDot();

        kingOne.viewClosed(PlayerId.PLAYER_A);
        assertFalse(kingTwo.bothPresent(), "King 2 sees King 1 step away");
        kingOne.viewOpened(PlayerId.PLAYER_A);

        assertTrue(kingTwo.bothPresent());
        assertEquals("-.", kingOne.signal());
        assertEquals("-.", kingTwo.signal());
    }

    @Test
    void aMachineCannotActForTheOtherKing() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        openBoth(lan[0].transmission(), lan[1].transmission());

        lan[0].transmission().sendDot();        // King 1's laptop pressing King 2's pad
        lan[1].transmission().guess("CROWN");   // King 2's laptop typing King 1's answer

        assertEquals("", lan[0].transmission().signal());
        assertFalse(lan[0].transmission().isSolved());
    }

    @Test
    void stateCodecRoundTripsAwkwardText() {
        Map<String, String> state = Map.of("signal", "-.-. / .-.;=&%", "empty", "");
        assertEquals(state, CoopPuzzleModel.decode(CoopPuzzleModel.encode(state)));
    }

    // ---------------------------------------------------------------- puzzle 1

    @Test
    void transmissionStreamsSignalsAndSolvesForBothKings() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        TransmissionPuzzle kingOne = lan[0].transmission();
        TransmissionPuzzle kingTwo = lan[1].transmission();
        List<String> solvedOn = new ArrayList<>();
        kingOne.addSolvedListener(() -> solvedOn.add("king1"));
        kingTwo.addSolvedListener(() -> solvedOn.add("king2"));
        openBoth(kingOne, kingTwo);

        for (String letter : MorseCode.encode("CROWN").split(" / ")) {
            for (char signal : letter.toCharArray()) {
                if (signal == '.') {
                    kingTwo.sendDot();
                } else {
                    kingTwo.sendDash();
                }
            }
            kingTwo.sendLetterGap();
        }
        kingTwo.undo(); // drop the trailing gap
        assertEquals(MorseCode.encode("CROWN"), kingOne.signal(), "King 1 receives exactly what was sent");
        assertEquals("CROWN", MorseCode.decode(kingOne.signal()));

        kingOne.guess("KING");
        assertEquals(1, kingTwo.wrongGuesses(), "King 2 sees the wrong guess");
        assertFalse(kingTwo.isSolved());

        kingOne.guess("crown");
        assertTrue(kingOne.isSolved());
        assertTrue(kingTwo.isSolved());
        assertEquals(List.of("king1", "king2"), solvedOn);
    }

    @Test
    void letterGapsCannotStack() {
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen());
        TransmissionPuzzle puzzle = local.transmission();
        openBoth(puzzle, puzzle);
        puzzle.sendLetterGap();
        puzzle.sendDot();
        puzzle.sendLetterGap();
        puzzle.sendLetterGap();
        assertEquals("." + MorseCode.LETTER_GAP, puzzle.signal());
        puzzle.clearSignal();
        assertEquals("", puzzle.signal());
    }

    // ---------------------------------------------------------------- puzzle 2

    @Test
    void eachHalfOfTheCluesIsAmbiguousButTogetherTheyAreUnique() {
        List<String> archiveOnly = DividedCombinationPuzzle.solutions(DividedCombinationPuzzle.ARCHIVE_CLUES);
        List<String> vaultOnly = DividedCombinationPuzzle.solutions(DividedCombinationPuzzle.VAULT_CLUES);
        assertTrue(archiveOnly.size() > 1, "King 1's clues alone must not give the code: " + archiveOnly.size());
        assertTrue(vaultOnly.size() > 1, "King 2's clues alone must not give the code: " + vaultOnly.size());
        assertTrue(archiveOnly.contains(DividedCombinationPuzzle.SECRET_CODE));
        assertTrue(vaultOnly.contains(DividedCombinationPuzzle.SECRET_CODE));

        List<Clue> all = new ArrayList<>(DividedCombinationPuzzle.ARCHIVE_CLUES);
        all.addAll(DividedCombinationPuzzle.VAULT_CLUES);
        assertEquals(List.of(DividedCombinationPuzzle.SECRET_CODE), DividedCombinationPuzzle.solutions(all));
    }

    @Test
    void onlyKingTwoCanDialAndBothSeeTheResult() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        DividedCombinationPuzzle kingOne = lan[0].combination();
        DividedCombinationPuzzle kingTwo = lan[1].combination();
        openBoth(kingOne, kingTwo);

        kingOne.tryCode("042"); // King 1 has no keypad
        assertFalse(kingOne.isSolved());

        kingTwo.tryCode("123");
        assertEquals("123", kingOne.lastAttempt(), "King 1 sees King 2's failed try");
        assertEquals(1, kingTwo.failedAttempts());
        kingTwo.tryCode("12");  // malformed codes are ignored
        assertEquals(1, kingTwo.failedAttempts());

        kingTwo.tryCode("042");
        assertTrue(kingOne.isSolved());
        assertTrue(kingTwo.isSolved());
    }

    // ---------------------------------------------------------------- twin clockwork

    @Test
    void indicatorsSplitTheRhythmBetweenTheKings() {
        assertEquals(List.of(1, 4, 6, 7, 10), TwinClockworkPuzzle.sunBeats());
        assertEquals(List.of(3, 4, 8, 10), TwinClockworkPuzzle.moonBeats());
    }

    @Test
    void fullSequenceWithTogetherBeatsCompletes() {
        long[] clock = {0};
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]);
        TwinClockworkPuzzle puzzle = local.clockwork();
        openBoth(puzzle, puzzle);

        playBeats(puzzle, clock, TwinClockworkPuzzle.SEQUENCE.size());

        assertTrue(puzzle.isSolved());
        assertEquals(TwinClockworkPuzzle.Outcome.COMPLETED, puzzle.lastOutcome());
    }

    @Test
    void wrongMoveResetsProgress() {
        long[] clock = {0};
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]);
        TwinClockworkPuzzle puzzle = local.clockwork();
        openBoth(puzzle, puzzle);

        playBeats(puzzle, clock, 2);
        puzzle.turnSunGear(); // beat 3 is the Moon gear: a mistake in stage 1
        assertEquals(0, puzzle.step(), "stage 1 restarts at beat 1");
        assertEquals(TwinClockworkPuzzle.Outcome.WRONG_ACTION, puzzle.lastOutcome());
        assertEquals(1, puzzle.resets());

        playBeats(puzzle, clock, 3);
        assertEquals(3, puzzle.step());
        puzzle.letBeatPass(PlayerId.PLAYER_A); // beat 4 needs both gears
        assertEquals(3, puzzle.step(), "a mistake in stage 2 only restarts stage 2 (beat 4)");
        assertTrue(puzzle.lastDetail().contains("stage 2"), puzzle.lastDetail());
        assertEquals(2, puzzle.resets());
    }

    @Test
    void mistakesInTheLastStageKeepTheFirstTwoStages() {
        long[] clock = {0};
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]);
        TwinClockworkPuzzle puzzle = local.clockwork();
        openBoth(puzzle, puzzle);

        playBeats(puzzle, clock, 8);
        assertEquals(8, puzzle.step());
        puzzle.turnSunGear(); // beat 9 is Wait
        assertEquals(6, puzzle.step(), "back to beat 7, the start of stage 3");
        assertEquals(List.of(0, 3, 6), TwinClockworkPuzzle.STAGE_STARTS);
        assertEquals(3, TwinClockworkPuzzle.stageOf(9));
    }

    @Test
    void togetherBeatTimesOutIfThePartnerIsTooSlow() {
        long[] clock = {0};
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]);
        TwinClockworkPuzzle puzzle = local.clockwork();
        openBoth(puzzle, puzzle);
        playBeats(puzzle, clock, 3);

        puzzle.turnSunGear();
        assertEquals(TwinClockworkPuzzle.Beat.SUN, puzzle.pendingGear());
        clock[0] += TwinClockworkPuzzle.TOGETHER_WINDOW_MS - 1;
        local.tick();
        assertEquals(3, puzzle.step(), "still inside the window");

        clock[0] += 5;
        local.tick();
        assertEquals(3, puzzle.step(), "back to the start of stage 2");
        assertEquals(TwinClockworkPuzzle.Outcome.TOO_SLOW, puzzle.lastOutcome());
    }

    @Test
    void lateSecondGearAlsoCountsAsTooSlow() {
        long[] clock = {0};
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]);
        TwinClockworkPuzzle puzzle = local.clockwork();
        openBoth(puzzle, puzzle);
        playBeats(puzzle, clock, 3);

        puzzle.turnMoonGear();
        puzzle.turnMoonGear(); // pressing your own gear twice changes nothing
        clock[0] += TwinClockworkPuzzle.TOGETHER_WINDOW_MS + 300;
        puzzle.turnSunGear();  // arrives before any tick expired the beat
        assertEquals(3, puzzle.step());
        assertEquals(TwinClockworkPuzzle.Outcome.TOO_SLOW, puzzle.lastOutcome());
    }

    @Test
    void eachKingOnlyReachesTheirOwnGearOverTheNetwork() {
        long[] clock = {0};
        CoopPuzzles[] lan = lanPair(clock);
        TwinClockworkPuzzle kingOne = lan[0].clockwork();
        TwinClockworkPuzzle kingTwo = lan[1].clockwork();
        openBoth(kingOne, kingTwo);

        kingTwo.turnSunGear();  // King 2's laptop has no Sun gear
        kingOne.turnMoonGear(); // King 1's laptop has no Moon gear
        assertEquals(0, kingOne.step());
        assertEquals(0, kingOne.resets());

        kingOne.turnSunGear();                    // beat 1
        kingTwo.letBeatPass(PlayerId.PLAYER_B);   // beat 2
        kingTwo.turnMoonGear();                   // beat 3
        kingTwo.turnMoonGear();                   // beat 4: Moon first...
        assertEquals(TwinClockworkPuzzle.Beat.MOON, kingOne.pendingGear());
        clock[0] += 600;
        kingOne.turnSunGear();                    // ...Sun within the window
        assertEquals(4, kingOne.step());
        assertEquals(4, kingTwo.step(), "King 2's laptop mirrors the shared mechanism");
        assertEquals(kingOne.lastDetail(), kingTwo.lastDetail());
    }

    /** Plays the first {@code beats} beats correctly (both gears local). */
    private static void playBeats(TwinClockworkPuzzle puzzle, long[] clock, int beats) {
        for (int i = 0; i < beats; i++) {
            clock[0] += 400;
            switch (TwinClockworkPuzzle.SEQUENCE.get(i)) {
                case SUN -> puzzle.turnSunGear();
                case MOON -> puzzle.turnMoonGear();
                case WAIT -> puzzle.letBeatPass(PlayerId.PLAYER_B);
                case TOGETHER -> {
                    puzzle.turnSunGear();
                    clock[0] += 300;
                    puzzle.turnMoonGear();
                }
            }
        }
    }

    // ---------------------------------------------------------------- codebreaker gate

    @Test
    void codebreakerGateNeedsBothKings() {
        CoopPuzzles[] lan = lanPair(new long[]{0});
        CodebreakerGate kingOne = lan[0].codebreaker();
        CodebreakerGate kingTwo = lan[1].codebreaker();

        kingTwo.codeAccepted(PlayerId.PLAYER_B);
        assertTrue(kingOne.isCracked(PlayerId.PLAYER_B), "the host learns King 2 cracked theirs");
        assertTrue(kingTwo.isCracked(PlayerId.PLAYER_B));
        assertFalse(kingTwo.isSolved(), "one code is not enough");

        kingTwo.codeAccepted(PlayerId.PLAYER_A); // cannot claim the other king's code
        assertFalse(kingOne.isCracked(PlayerId.PLAYER_A));

        kingOne.codeAccepted(PlayerId.PLAYER_A);
        assertTrue(kingOne.isSolved());
        assertTrue(kingTwo.isSolved());
    }

    // ---------------------------------------------------------------- split-screen arrival

    @Test
    void splitScreenOpensTheSharedWindowWhenTheSecondKingArrives() {
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen());
        assertTrue(local.isSplitScreen());

        assertFalse(local.arrive(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_A));
        assertTrue(local.isWaitingForPartner(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_A));
        assertFalse(local.isWaitingForPartner(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_B));

        assertTrue(local.arrive(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_B));
        assertFalse(local.isWaitingForPartner(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_A));
        assertTrue(local.arrive(CoopPuzzles.TRANSMISSION, PlayerId.PLAYER_A), "reopening later needs no wait");
    }

    @Test
    void puzzlesAreFoundByCheckpointId() {
        CoopPuzzles local = new CoopPuzzles(PuzzleChannel.splitScreen());
        assertSame(local.clockwork(), local.byId("puzzle-4"));
        assertSame(local.codebreaker(), local.byId("puzzle-3"));
        assertNull(local.byId("puzzle-9"));
    }
}
