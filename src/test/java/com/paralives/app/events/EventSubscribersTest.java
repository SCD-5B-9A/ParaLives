package com.paralives.app.events;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.sound.SoundPaths;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventSubscribersTest {
    private static GameEvent.PuzzleSolved solved(int puzzle, long ms, boolean undo) {
        return new GameEvent.PuzzleSolved(puzzle, PlayerId.PLAYER_A, ms, undo);
    }

    @Test
    void leaderboardSavesEachTimedPuzzleOnceAndTheFinaleBoards() {
        GameEventBus bus = new GameEventBus();
        List<String> saved = new ArrayList<>();
        new LeaderboardRecorder(() -> Optional.of(7L),
                (player, board, ms) -> saved.add(player + ":" + board + ":" + ms), Runnable::run).subscribe(bus);

        bus.publish(solved(1, 40_000, false));
        bus.publish(solved(1, 41_000, false)); // same puzzle again (other realm): ignored
        bus.publish(solved(2, -1, false));     // solved by the partner, not timed here: skipped
        bus.publish(solved(5, 99_000, false)); // finale comes from FinaleCompleted instead
        bus.publish(new GameEvent.FinaleCompleted(120_000, 900_000));

        assertEquals(List.of("7:1:40000", "7:5:120000", "7:6:900000"), saved);
    }

    @Test
    void offlineGuestsAreNotSaved() {
        GameEventBus bus = new GameEventBus();
        List<String> saved = new ArrayList<>();
        new LeaderboardRecorder(Optional::empty, (p, b, ms) -> saved.add("x"), Runnable::run).subscribe(bus);
        bus.publish(solved(3, 30_000, false));
        bus.publish(new GameEvent.FinaleCompleted(1, 2));
        assertTrue(saved.isEmpty());
    }

    @Test
    void achievementsAreAwardedOnceAndAnnouncedOnTheBus() {
        GameEventBus bus = new GameEventBus();
        List<String> stored = new ArrayList<>();
        List<String> announced = new ArrayList<>();
        new AchievementTracker(() -> Optional.of(3L), (player, code) -> stored.add(code), Runnable::run)
                .subscribe(bus);
        bus.subscribe(GameEvent.AchievementUnlocked.class, event -> announced.add(event.code()));

        bus.publish(solved(1, 90_000, true));   // first solve, used undo, slow
        bus.publish(solved(2, 45_000, false));  // no undo + speedrun
        bus.publish(solved(4, 80_000, false));
        bus.publish(solved(3, 70_000, false));  // all four realm puzzles
        bus.publish(solved(3, 70_000, false));  // duplicate: nothing new
        bus.publish(new GameEvent.FinaleCompleted(100_000, 1_000_000));

        List<String> expected = List.of(AchievementTracker.FIRST_SOLVE, AchievementTracker.NO_UNDO,
                AchievementTracker.SPEEDRUN, AchievementTracker.TEAMWORK, AchievementTracker.FINALE);
        assertEquals(expected, announced);
        assertEquals(expected, stored);
    }

    @Test
    void offlineGuestsStillSeeAchievements() {
        GameEventBus bus = new GameEventBus();
        List<String> stored = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        new AchievementTracker(Optional::empty, (p, code) -> stored.add(code), Runnable::run).subscribe(bus);
        bus.subscribe(GameEvent.AchievementUnlocked.class, event -> titles.add(event.title()));

        bus.publish(solved(1, 10_000, false));

        assertTrue(stored.isEmpty(), "nothing is saved without an account");
        assertEquals(AchievementTracker.TITLES.get(AchievementTracker.FIRST_SOLVE), titles.getFirst());
        assertEquals(3, titles.size(), "first solve, no undo and speedrun");
    }

    @Test
    void soundEffectsPlayForSolvesDoorsAndAchievements() {
        GameEventBus bus = new GameEventBus();
        List<String> played = new ArrayList<>();
        new SoundEffects(played::add).subscribe(bus);

        bus.publish(solved(1, 10_000, false));
        bus.publish(new GameEvent.DoorOpened("PLAYER_A-puzzle-1", PlayerId.PLAYER_A));
        bus.publish(new GameEvent.DoorOpened("PLAYER_A-puzzle-1", PlayerId.PLAYER_A)); // same door: silent
        bus.publish(new GameEvent.AchievementUnlocked("FIRST_SOLVE", "First Steps"));
        bus.publish(new GameEvent.TimerTick(1000)); // not a sound event

        assertEquals(List.of(SoundPaths.SFX_PUZZLE_SOLVED, SoundPaths.SFX_DOOR_OPEN,
                SoundPaths.SFX_ACHIEVEMENT_UNLOCK), played);
    }

    @Test
    void closingTheSubscriptionsStopsTheSubscribers() {
        GameEventBus bus = new GameEventBus();
        List<String> played = new ArrayList<>();
        List<GameEventBus.Subscription> subscriptions = new ArrayList<>(new SoundEffects(played::add).subscribe(bus));
        subscriptions.forEach(GameEventBus.Subscription::close);

        bus.publish(solved(1, 10_000, false));

        assertTrue(played.isEmpty());
        assertEquals(0, bus.subscriberCount());
    }
}
