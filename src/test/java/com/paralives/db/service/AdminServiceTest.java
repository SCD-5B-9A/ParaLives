package com.paralives.db.service;

import com.paralives.db.HibernateUtil;
import com.paralives.db.model.Achievement;
import com.paralives.db.model.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Integration tests against the real database; every row created here is deleted afterwards. */
class AdminServiceTest {
    private final AdminService admin = new AdminService();
    private final AuthService auth = new AuthService();
    private final LeaderboardService leaderboard = new LeaderboardService();
    private final List<Long> playerIds = new ArrayList<>();
    private final List<String> adminNames = new ArrayList<>();
    private final String tag = "admtest" + System.nanoTime();

    @AfterEach
    void cleanUp() {
        playerIds.forEach(admin::deletePlayer); // cascades to scores, saves and achievements
        adminNames.forEach(admin::deleteAdmin);
    }

    private Player newPlayer(String name) {
        Player player = auth.register(name + " " + tag, name.toLowerCase() + "." + tag + "@paralives.test", "password123");
        playerIds.add(player.getId());
        return player;
    }

    @Test
    void playersCanBeFoundBlockedUnblockedAndDeleted() {
        Player player = newPlayer("Ada");

        List<AdminService.PlayerRow> found = admin.listPlayers(tag);
        assertEquals(1, found.size());
        assertEquals("Ada " + tag, found.getFirst().name());
        assertFalse(found.getFirst().blocked());
        assertFalse(found.getFirst().guest());

        admin.blockPlayer(player.getId());
        assertTrue(admin.listPlayers(tag).getFirst().blocked());
        assertTrue(auth.login(player.getEmail(), "password123").isEmpty(), "blocked players can't log in");

        admin.unblockPlayer(player.getId());
        assertFalse(admin.listPlayers(tag).getFirst().blocked());

        admin.deletePlayer(player.getId());
        assertTrue(admin.listPlayers(tag).isEmpty());
    }

    @Test
    void searchMatchesEmailCaseInsensitively() {
        newPlayer("Grace");
        assertEquals(1, admin.listPlayers(("GRACE." + tag).toUpperCase()).size());
        assertTrue(admin.listPlayers("no-such-player-" + tag).isEmpty());
    }

    @Test
    void leaderboardEntriesCanBeDeletedAndBoardsReset() {
        Player player = newPlayer("Linus");
        leaderboard.submitScore(player.getId(), 6, 300_000);
        leaderboard.submitScore(player.getId(), 6, 200_000);

        List<AdminService.LeaderboardRow> mine = admin.listLeaderboard(6).stream()
                .filter(row -> row.playerName().equals("Linus " + tag)).toList();
        assertEquals(2, mine.size());
        assertEquals(200_000, mine.getFirst().solveTimeMs(), "fastest first");

        admin.deleteLeaderboardEntry(mine.getFirst().id());
        assertEquals(1, admin.listLeaderboard(6).stream()
                .filter(row -> row.playerName().equals("Linus " + tag)).count());
    }

    @Test
    void resettingABoardRemovesThatPuzzlesEntriesOnly() {
        // Real players' times live on the same boards, so the reset is scoped to this test's
        // player; it runs the same delete query the admin panel uses for a full reset.
        Player player = newPlayer("Margaret");
        leaderboard.submitScore(player.getId(), 5, 90_000);
        leaderboard.submitScore(player.getId(), 5, 80_000);
        leaderboard.submitScore(player.getId(), 4, 45_000);

        int deleted = admin.resetLeaderboard(5, player.getId());

        assertEquals(2, deleted);
        assertTrue(admin.listLeaderboard(5).stream().noneMatch(row -> row.playerName().equals("Margaret " + tag)));
        assertTrue(admin.listLeaderboard(4).stream().anyMatch(row -> row.playerName().equals("Margaret " + tag)),
                "other puzzles' boards are untouched");
    }

    @Test
    void dashboardCountsPlayersActivityStatsAndAchievements() {
        AdminService.Dashboard before = admin.dashboard();
        Player player = newPlayer("Alan");
        leaderboard.submitScore(player.getId(), 2, 10_000);
        leaderboard.submitScore(player.getId(), 2, 30_000);
        unlock(player.getId(), "FIRST_SOLVE");

        AdminService.Dashboard after = admin.dashboard();

        assertEquals(before.totalPlayers() + 1, after.totalPlayers());
        assertEquals(before.registeredPlayers() + 1, after.registeredPlayers());
        assertTrue(after.activeLastWeek() >= before.activeLastWeek() + 1, "a brand-new player is active");
        assertEquals(6, after.puzzles().size());
        AdminService.PuzzleStats puzzle2 = after.puzzles().get(1);
        assertEquals(2, puzzle2.puzzleNumber());
        assertTrue(puzzle2.completions() >= 1);
        assertTrue(puzzle2.bestMs() <= 10_000);
        assertEquals(before.achievementPlayers().getOrDefault("FIRST_SOLVE", 0L) + 1,
                after.achievementPlayers().get("FIRST_SOLVE"));
    }

    @Test
    void hardestPuzzleIsTheLeastCompletedRealmPuzzle() {
        AdminService.Dashboard dashboard = new AdminService.Dashboard(3, 3, 0, 0, 3, List.of(
                new AdminService.PuzzleStats(1, 3, 20_000.0, 9_000L),
                new AdminService.PuzzleStats(2, 2, 60_000.0, 30_000L),
                new AdminService.PuzzleStats(3, 1, 90_000.0, 70_000L),
                new AdminService.PuzzleStats(4, 1, 120_000.0, 80_000L),
                new AdminService.PuzzleStats(5, 1, 100_000.0, 95_000L),
                new AdminService.PuzzleStats(6, 0, null, null)), java.util.Map.of());

        Optional<AdminService.PuzzleStats> hardest = dashboard.hardestPuzzle();

        assertEquals(4, hardest.orElseThrow().puzzleNumber(), "fewest completions, slowest average wins ties");
        assertTrue(new AdminService.Dashboard(0, 0, 0, 0, 0, List.of(
                new AdminService.PuzzleStats(1, 0, null, null)), java.util.Map.of()).hardestPuzzle().isEmpty());
    }

    @Test
    void adminsCanBeCreatedAndSignIn() {
        String name = "admin_" + tag;
        adminNames.add(name);
        long before = admin.countAdmins();

        admin.createAdmin(name, "s3cret-pass");

        assertEquals(before + 1, admin.countAdmins());
        assertTrue(admin.adminExists(name));
        assertTrue(admin.loginAdmin(name, "s3cret-pass").isPresent());
        assertTrue(admin.loginAdmin(name, "wrong-pass").isEmpty());

        admin.deleteAdmin(name);
        assertFalse(admin.adminExists(name));
    }

    private static void unlock(long playerId, String code) {
        try (var session = HibernateUtil.getSessionFactory().openSession()) {
            var transaction = session.beginTransaction();
            session.persist(new Achievement(playerId, code));
            transaction.commit();
        }
    }
}
