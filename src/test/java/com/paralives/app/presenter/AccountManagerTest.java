package com.paralives.app.presenter;

import com.paralives.db.service.LeaderboardService;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountManagerTest {
    @Test
    void invalidInputIsRejectedBeforeTouchingTheDatabase() {
        AccountManager accounts = new AccountManager();
        assertEquals("Enter your email and password.", accounts.login("", "").message());
        assertEquals("Choose a player name.", accounts.register(" ", "a@b.com", "password1").message());
        assertEquals("Enter a valid email address.", accounts.register("Kai", "not-an-email", "password1").message());
        assertEquals("Passwords need at least 8 characters.", accounts.register("Kai", "kai@b.com", "short").message());
        assertFalse(accounts.isSignedIn());
    }

    @Test
    void databaseOutagesGetAFriendlyMessage() {
        String message = AccountManager.databaseError(
                new RuntimeException("JDBC failure", new ConnectException("Connection refused")));
        assertTrue(message.startsWith("Can't reach the database."), message);
        assertTrue(message.contains("docker compose up -d"), message);
    }

    @Test
    void registeredPlayersAppearOnTheLeaderboardWithTheirBestTime() {
        AccountManager accounts = new AccountManager();
        String email = "lb_" + System.nanoTime() + "@paralives.test";
        var result = accounts.register("Speedy Tester", email, "password123");
        assertTrue(result.ok(), result.message());
        long id = accounts.playerId().orElseThrow();

        try {
            LeaderboardService leaderboard = new LeaderboardService();
            leaderboard.submitScore(id, 2, 2_000);
            leaderboard.submitScore(id, 2, 1_000); // best time
            leaderboard.submitScore(id, 2, 3_000);

            var mine = leaderboard.getTopTenWithNames(2).stream()
                    .filter(entry -> entry.playerName().equals("Speedy Tester"))
                    .toList();
            assertFalse(mine.isEmpty(), "registered player should be on the leaderboard");
            assertEquals(1_000, mine.getFirst().solveTimeMs(), "only the best time is listed");

            accounts.logout();
            assertFalse(accounts.isSignedIn());
        } finally {
            deletePlayer(id); // keep test players off the real leaderboard (scores cascade)
        }
    }

    private static void deletePlayer(long id) {
        try (var session = com.paralives.db.HibernateUtil.getSessionFactory().openSession()) {
            var transaction = session.beginTransaction();
            var player = session.find(com.paralives.db.model.Player.class, id);
            if (player != null) {
                session.remove(player);
            }
            transaction.commit();
        }
    }
}
