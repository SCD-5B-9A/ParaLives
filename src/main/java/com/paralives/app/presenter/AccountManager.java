package com.paralives.app.presenter;

import com.paralives.db.model.Player;
import com.paralives.db.service.AuthService;
import com.paralives.db.service.SessionContext;

import java.util.Optional;

/**
 * Who is playing: a registered account, a guest saved in the database, or an offline guest
 * when the database cannot be reached (so the game still runs on a laptop without it).
 *
 * <p>All methods that touch the database block; call them off the Swing thread.
 */
public final class AccountManager {
    /** Outcome of an account action, with a message suitable for showing to the player. */
    public record Result(boolean ok, String message) {
        static Result success() {
            return new Result(true, "");
        }

        static Result failure(String message) {
            return new Result(false, message);
        }
    }

    public static final String DATABASE_HINT =
            "Is the database running? Start it with: docker compose up -d";

    private final AuthService authService;
    private String displayName;
    private Long playerId;
    private boolean guest;

    public AccountManager() {
        this(new AuthService());
    }

    AccountManager(AuthService authService) {
        this.authService = authService;
    }

    public synchronized boolean isSignedIn() {
        return displayName != null;
    }

    public synchronized String displayName() {
        return displayName == null ? "" : displayName;
    }

    public synchronized boolean isGuest() {
        return guest;
    }

    /** Database id of the player, if they are saved in the database (not an offline guest). */
    public synchronized Optional<Long> playerId() {
        return Optional.ofNullable(playerId);
    }

    public Result login(String email, String password) {
        String trimmedEmail = email == null ? "" : email.trim();
        if (trimmedEmail.isEmpty() || password == null || password.isEmpty()) {
            return Result.failure("Enter your email and password.");
        }
        try {
            Optional<Player> player = authService.login(trimmedEmail, password);
            if (player.isEmpty()) {
                return Result.failure("Wrong email or password.");
            }
            signIn(player.get(), false);
            return Result.success();
        } catch (Throwable error) {
            return Result.failure(databaseError(error));
        }
    }

    public Result register(String name, String email, String password) {
        String trimmedName = name == null ? "" : name.trim();
        String trimmedEmail = email == null ? "" : email.trim();
        if (trimmedName.isEmpty()) {
            return Result.failure("Choose a player name.");
        }
        if (trimmedName.length() > 100) {
            return Result.failure("That name is too long (100 characters max).");
        }
        if (!authService.isValidEmail(trimmedEmail)) {
            return Result.failure("Enter a valid email address.");
        }
        if (!authService.isValidPassword(password)) {
            return Result.failure("Passwords need at least 8 characters.");
        }
        try {
            if (authService.emailExists(trimmedEmail)) {
                return Result.failure("An account with that email already exists. Log in instead.");
            }
            Player player = authService.register(trimmedName, trimmedEmail, password);
            signIn(player, false);
            return Result.success();
        } catch (Throwable error) {
            return Result.failure(databaseError(error));
        }
    }

    /**
     * Plays as a guest. The guest is saved to the database when it is reachable (so their
     * times can appear on the leaderboard); otherwise they play offline.
     *
     * @return success, with a message explaining offline play when the database is down
     */
    public Result playAsGuest(String name) {
        String trimmedName = name == null || name.isBlank() ? "Guest" : name.trim();
        if (trimmedName.length() > 100) {
            trimmedName = trimmedName.substring(0, 100);
        }
        try {
            signIn(authService.createGuest(trimmedName), true);
            return Result.success();
        } catch (Throwable error) {
            synchronized (this) {
                displayName = trimmedName;
                playerId = null;
                guest = true;
            }
            return new Result(true, "Playing offline: the database isn't reachable, so times won't be saved.");
        }
    }

    public synchronized void logout() {
        displayName = null;
        playerId = null;
        guest = false;
        try {
            SessionContext.getInstance().clearSession();
        } catch (Throwable ignored) {
            // nothing to clear
        }
    }

    private synchronized void signIn(Player player, boolean asGuest) {
        displayName = player.getName();
        playerId = player.getId();
        guest = asGuest;
        SessionContext.getInstance().setCurrentPlayer(player);
    }

    /** Turns low-level database failures into a short message for the player. */
    static String databaseError(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String text = String.valueOf(root.getMessage()).toLowerCase();
        boolean unreachable = error instanceof ExceptionInInitializerError
                || error instanceof NoClassDefFoundError
                || text.contains("connection") || text.contains("connect")
                || text.contains("refused") || root instanceof java.net.ConnectException;
        return unreachable
                ? "Can't reach the database. " + DATABASE_HINT
                : "Something went wrong talking to the database: " + root.getMessage();
    }
}
