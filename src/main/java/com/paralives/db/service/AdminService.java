package com.paralives.db.service;

import com.paralives.db.HibernateUtil;
import com.paralives.db.model.Admin;
import com.paralives.db.model.Leaderboard;
import com.paralives.db.model.Player;
import org.hibernate.Session;
import org.hibernate.Transaction;
import org.hibernate.query.Query;
import org.mindrot.jbcrypt.BCrypt;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class AdminService {
    /** Highest leaderboard puzzle number (1-4 puzzles, 5 Paradox Engine, 6 Full Run). */
    public static final int MAX_PUZZLE_NUMBER = 6;
    /** Rows returned by the admin list queries at most. */
    private static final int LIST_LIMIT = 500;

    /** One player as shown in the admin panel. */
    public record PlayerRow(long id, String name, String email, boolean guest, boolean blocked,
                            LocalDateTime createdAt) {
    }

    /** One leaderboard entry as shown in the admin panel. */
    public record LeaderboardRow(long id, String playerName, long solveTimeMs, LocalDateTime completedAt) {
    }

    /** Solve statistics for one puzzle; {@code averageMs} and {@code bestMs} are null with no solves. */
    public record PuzzleStats(int puzzleNumber, long completions, Double averageMs, Long bestMs) {
    }

    /**
     * Admin dashboard numbers.
     *
     * @param activeLastWeek players who created their account, saved a game or set a leaderboard
     *                       time in the last 7 days
     */
    public record Dashboard(long totalPlayers, long registeredPlayers, long guestPlayers, long blockedPlayers,
                            long activeLastWeek, List<PuzzleStats> puzzles, Map<String, Long> achievementPlayers) {
        /**
         * The puzzle (1-5) the fewest players have completed, ties broken by the slowest average;
         * empty when nothing has been solved yet. Failures are not tracked, so this is the closest
         * honest stand-in for "most failed".
         */
        public Optional<PuzzleStats> hardestPuzzle() {
            if (puzzles.stream().noneMatch(stats -> stats.completions() > 0)) {
                return Optional.empty();
            }
            PuzzleStats hardest = null;
            for (PuzzleStats stats : puzzles) {
                if (stats.puzzleNumber() > 5) {
                    continue;
                }
                if (hardest == null || stats.completions() < hardest.completions()
                        || (stats.completions() == hardest.completions() && average(stats) > average(hardest))) {
                    hardest = stats;
                }
            }
            return Optional.ofNullable(hardest);
        }

        private static double average(PuzzleStats stats) {
            return stats.averageMs() == null ? 0 : stats.averageMs();
        }
    }

    /** Number of admin accounts; zero means the first-run setup should be offered. */
    public long countAdmins() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery("SELECT COUNT(a) FROM Admin a", Long.class).uniqueResult();
        }
    }

    /** True if an admin with this username exists. */
    public boolean adminExists(String username) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Query<Long> query = session.createQuery(
                    "SELECT COUNT(a) FROM Admin a WHERE a.username = :username", Long.class);
            query.setParameter("username", username);
            return query.uniqueResult() > 0;
        }
    }

    /** Players whose name or email contains {@code search} (case-insensitive), newest first. */
    public List<PlayerRow> listPlayers(String search) {
        String pattern = "%" + (search == null ? "" : search.trim().toLowerCase()) + "%";
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Query<Object[]> query = session.createQuery(
                    "SELECT p.id, p.name, p.email, p.isGuest, p.blocked, p.createdAt FROM Player p "
                            + "WHERE LOWER(p.name) LIKE :pattern OR LOWER(p.email) LIKE :pattern "
                            + "ORDER BY p.createdAt DESC, p.id DESC",
                    Object[].class);
            query.setParameter("pattern", pattern);
            query.setMaxResults(LIST_LIMIT);
            return query.list().stream()
                    .map(row -> new PlayerRow(((Number) row[0]).longValue(), (String) row[1], (String) row[2],
                            Boolean.TRUE.equals(row[3]), Boolean.TRUE.equals(row[4]), (LocalDateTime) row[5]))
                    .toList();
        }
    }

    /** Every entry of one puzzle's leaderboard, fastest first. */
    public List<LeaderboardRow> listLeaderboard(int puzzleNumber) {
        checkPuzzleNumber(puzzleNumber);
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Query<Object[]> query = session.createQuery(
                    "SELECT l.id, p.name, l.solveTimeMs, l.completedAt FROM Leaderboard l JOIN l.player p "
                            + "WHERE l.puzzleNumber = :puzzleNumber ORDER BY l.solveTimeMs ASC, l.id ASC",
                    Object[].class);
            query.setParameter("puzzleNumber", puzzleNumber);
            query.setMaxResults(LIST_LIMIT);
            return query.list().stream()
                    .map(row -> new LeaderboardRow(((Number) row[0]).longValue(), (String) row[1],
                            ((Number) row[2]).longValue(), (LocalDateTime) row[3]))
                    .toList();
        }
    }

    /** Deletes every entry of one puzzle's leaderboard; returns how many were removed. */
    public int resetLeaderboard(int puzzleNumber) {
        return resetLeaderboard(puzzleNumber, null);
    }

    /**
     * Deletes one puzzle's entries, optionally only those of {@code onlyPlayerId} (null = everyone).
     * The player filter lets tests exercise the reset without touching real players' times.
     */
    int resetLeaderboard(int puzzleNumber, Long onlyPlayerId) {
        checkPuzzleNumber(puzzleNumber);
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            var delete = session.createMutationQuery("DELETE FROM Leaderboard l WHERE l.puzzleNumber = :puzzleNumber"
                    + (onlyPlayerId == null ? "" : " AND l.playerId = :playerId"));
            delete.setParameter("puzzleNumber", puzzleNumber);
            if (onlyPlayerId != null) {
                delete.setParameter("playerId", onlyPlayerId);
            }
            int deleted = delete.executeUpdate();
            transaction.commit();
            return deleted;
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    /** Player counts, weekly activity, per-puzzle solve stats and achievement counts. */
    public Dashboard dashboard() {
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            long total = session.createQuery("SELECT COUNT(p) FROM Player p", Long.class).uniqueResult();
            long guests = session.createQuery(
                    "SELECT COUNT(p) FROM Player p WHERE p.isGuest = true", Long.class).uniqueResult();
            long blocked = session.createQuery(
                    "SELECT COUNT(p) FROM Player p WHERE p.blocked = true", Long.class).uniqueResult();

            Set<Long> active = new HashSet<>();
            active.addAll(session.createQuery("SELECT p.id FROM Player p WHERE p.createdAt >= :since", Long.class)
                    .setParameter("since", weekAgo).list());
            active.addAll(session.createQuery(
                            "SELECT DISTINCT l.playerId FROM Leaderboard l WHERE l.completedAt >= :since", Long.class)
                    .setParameter("since", weekAgo).list());
            active.addAll(session.createQuery(
                            "SELECT DISTINCT s.playerId FROM SaveSlot s WHERE s.saveTimestamp >= :since", Long.class)
                    .setParameter("since", weekAgo).list());

            Map<Integer, PuzzleStats> byPuzzle = new HashMap<>();
            for (Object[] row : session.createQuery(
                    "SELECT l.puzzleNumber, COUNT(DISTINCT l.playerId), AVG(l.solveTimeMs), MIN(l.solveTimeMs) "
                            + "FROM Leaderboard l GROUP BY l.puzzleNumber", Object[].class).list()) {
                int puzzle = ((Number) row[0]).intValue();
                byPuzzle.put(puzzle, new PuzzleStats(puzzle, ((Number) row[1]).longValue(),
                        row[2] == null ? null : ((Number) row[2]).doubleValue(),
                        row[3] == null ? null : ((Number) row[3]).longValue()));
            }
            List<PuzzleStats> puzzles = new ArrayList<>();
            for (int puzzle = 1; puzzle <= MAX_PUZZLE_NUMBER; puzzle++) {
                puzzles.add(byPuzzle.getOrDefault(puzzle, new PuzzleStats(puzzle, 0, null, null)));
            }

            Map<String, Long> achievements = new LinkedHashMap<>();
            for (Object[] row : session.createQuery(
                    "SELECT a.achievementCode, COUNT(DISTINCT a.playerId) FROM Achievement a "
                            + "GROUP BY a.achievementCode ORDER BY a.achievementCode", Object[].class).list()) {
                achievements.put((String) row[0], ((Number) row[1]).longValue());
            }
            return new Dashboard(total, total - guests, guests, blocked, active.size(), List.copyOf(puzzles),
                    achievements);
        }
    }

    /** Deletes an admin account by username (used by tests and to remove old admins). */
    public void deleteAdmin(String username) {
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            session.createMutationQuery("DELETE FROM Admin a WHERE a.username = :username")
                    .setParameter("username", username)
                    .executeUpdate();
            transaction.commit();
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    private static void checkPuzzleNumber(int puzzleNumber) {
        if (puzzleNumber < 1 || puzzleNumber > MAX_PUZZLE_NUMBER) {
            throw new IllegalArgumentException("Puzzle number must be between 1 and " + MAX_PUZZLE_NUMBER);
        }
    }

    // Authenticates an admin user
    public Optional<Admin> loginAdmin(String username, String password) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Query<Admin> query = session.createQuery(
                    "FROM Admin WHERE username = :username", Admin.class);
            query.setParameter("username", username);
            Admin admin = query.uniqueResult();

            if (admin != null && BCrypt.checkpw(password, admin.getPasswordHash())) {
                return Optional.of(admin);
            }
            return Optional.empty();
        }
    }

    // Blocks a player account
    public void blockPlayer(Long playerId) {
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            Player player = session.find(Player.class, playerId);
            if (player != null) {
                player.setBlocked(true);
                session.merge(player);
            }
            transaction.commit();
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    // Unblocks a player account
    public void unblockPlayer(Long playerId) {
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            Player player = session.find(Player.class, playerId);
            if (player != null) {
                player.setBlocked(false);
                session.merge(player);
            }
            transaction.commit();
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    // Deletes a player account and all related data
    public void deletePlayer(Long playerId) {
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            Player player = session.find(Player.class, playerId);
            if (player != null) {
                session.remove(player);
            }
            transaction.commit();
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    // Deletes a specific leaderboard entry
    public void deleteLeaderboardEntry(Long entryId) {
        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            Leaderboard entry = session.find(Leaderboard.class, entryId);
            if (entry != null) {
                session.remove(entry);
            }
            transaction.commit();
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }

    // Returns system statistics
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Query<Long> totalPlayersQuery = session.createQuery(
                    "SELECT COUNT(p) FROM Player p WHERE p.isGuest = false", Long.class);
            stats.put("totalPlayers", totalPlayersQuery.uniqueResult());

            Query<Long> activePlayersQuery = session.createQuery(
                    "SELECT COUNT(p) FROM Player p WHERE p.blocked = false AND p.isGuest = false", Long.class);
            stats.put("activePlayers", activePlayersQuery.uniqueResult());

            Query<Long> blockedPlayersQuery = session.createQuery(
                    "SELECT COUNT(p) FROM Player p WHERE p.blocked = true", Long.class);
            stats.put("blockedPlayers", blockedPlayersQuery.uniqueResult());

            Query<Long> totalScoresQuery = session.createQuery(
                    "SELECT COUNT(l) FROM Leaderboard l", Long.class);
            stats.put("totalScores", totalScoresQuery.uniqueResult());

            Query<Double> avgSolveTimeQuery = session.createQuery(
                    "SELECT AVG(l.solveTimeMs) FROM Leaderboard l", Double.class);
            stats.put("avgSolveTimeMs", avgSolveTimeQuery.uniqueResult());

            for (int puzzle = 1; puzzle <= 6; puzzle++) {
                Query<Long> puzzleAttemptsQuery = session.createQuery(
                        "SELECT COUNT(l) FROM Leaderboard l WHERE l.puzzleNumber = :puzzleNumber", Long.class);
                puzzleAttemptsQuery.setParameter("puzzleNumber", puzzle);
                stats.put("puzzle" + puzzle + "Attempts", puzzleAttemptsQuery.uniqueResult());
            }

            return stats;
        }
    }

    // Creates a new admin account
    public Admin createAdmin(String username, String password) {
        String passwordHash = BCrypt.hashpw(password, BCrypt.gensalt());
        Admin admin = new Admin(username, passwordHash);

        Transaction transaction = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            transaction = session.beginTransaction();
            session.persist(admin);
            transaction.commit();
            return admin;
        } catch (RuntimeException exception) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }
            throw exception;
        }
    }
}
