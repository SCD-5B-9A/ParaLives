package com.paralives.engine.save;

import com.paralives.db.HibernateUtil;
import com.paralives.db.model.Player;
import com.paralives.db.service.AuthService;
import com.paralives.db.service.SaveService;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Saves through the real database (PostgreSQL from docker compose). */
class SaveGamesTest {
    private final SaveGames saves = new SaveGames();
    private long playerId;

    @BeforeEach
    void createPlayer() {
        Player player = new AuthService().register("Save Tester",
                "save_" + System.nanoTime() + "@paralives.test", "password123");
        playerId = player.getId();
    }

    @AfterEach
    void deletePlayer() {
        // Removing the player cascades to their save slots, keeping the database clean.
        try (var session = HibernateUtil.getSessionFactory().openSession()) {
            var transaction = session.beginTransaction();
            Player player = session.find(Player.class, playerId);
            if (player != null) {
                session.remove(player);
            }
            transaction.commit();
        }
    }

    private static SaveSnapshot snapshot(long playTime, String... solved) {
        return new SaveSnapshot(SaveSnapshot.CURRENT_VERSION, SaveSnapshot.MODE_LOCAL, null, null, playTime,
                LocalDateTime.now().withNano(0),
                List.of(new RealmSnapshot(PlayerId.PLAYER_A, 0, 900, List.of(solved)),
                        new RealmSnapshot(PlayerId.PLAYER_B, 0, 800, List.of())));
    }

    @Test
    void newPlayersHaveThreeEmptySlots() {
        List<SaveGames.SlotInfo> slots = saves.listSlots(playerId);
        assertEquals(3, slots.size());
        assertTrue(slots.stream().allMatch(SaveGames.SlotInfo::isEmpty));
        assertEquals("Empty", slots.getFirst().summary());
    }

    @Test
    void saveListOverwriteLoadAndDelete() {
        saves.save(playerId, 2, snapshot(60_000, "PLAYER_A-puzzle-1"));
        saves.save(playerId, 2, snapshot(125_000, "PLAYER_A-puzzle-1", "PLAYER_A-puzzle-2")); // overwrite

        SaveGames.SlotInfo slot2 = saves.listSlots(playerId).get(1);
        assertTrue(slot2.isLoadable());
        assertEquals(2, slot2.snapshot().puzzlesSolved());
        assertTrue(slot2.summary().startsWith("2/5 puzzles  •  2:05 played"), slot2.summary());
        assertEquals(125_000, saves.load(playerId, 2).orElseThrow().playTimeMs());
        assertEquals(2, new SaveService().load(playerId, 2).orElseThrow().getPuzzleIndex(),
                "puzzle_index column holds the number of puzzles solved");

        saves.delete(playerId, 2);
        assertTrue(saves.listSlots(playerId).get(1).isEmpty());
        assertTrue(saves.load(playerId, 2).isEmpty());
    }

    @Test
    void damagedSavesAreShownAsUnloadable() {
        new SaveService().save(playerId, 3, "{ this is not a save", 0);

        SaveGames.SlotInfo slot3 = saves.listSlots(playerId).get(2);
        assertFalse(slot3.isEmpty());
        assertFalse(slot3.isLoadable());
        assertTrue(slot3.summary().startsWith("Can't be loaded"), slot3.summary());
        assertTrue(saves.load(playerId, 3).isEmpty());
    }
}
