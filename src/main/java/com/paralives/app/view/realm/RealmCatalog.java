package com.paralives.app.view.realm;

import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.app.view.puzzles.Puzzle1Dialog;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JFrame;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Configures realm assets and ordered puzzle checkpoints decoupled from the scrolling panel.
 */
public final class RealmCatalog {
    private static final Path REALM_1_PANORAMA = Path.of("resources", "Assets", "background", "realm_1", "realm1.png");
    private static final Path PLAYER_1_SHEET = Path.of("resources", "Assets", "characters", "player1.jfif");
    private static final Path TEXT_CLOUD_UI = Path.of("resources", "Assets", "ui", "textCloud.jfif");
    private static final Path GUARD_1_BLOCKING = Path.of("resources", "Assets", "characters", "guard1_a.jfif");
    private static final Path GUARD_1_SOLVED = Path.of("resources", "Assets", "characters", "guard1_b.jfif");

    private RealmCatalog() {
    }

    public static RealmScrollPanel createRealm1Panel(JFrame owner, AppSettings settings,
                                                       Runnable onPauseRequested,
                                                       Consumer<Runnable> modalPuzzleRunner) {
        List<GuardCheckpoint> checkpoints = List.of(
                new GuardCheckpoint(
                        "puzzle-1",
                        "Puzzle 1",
                        1020.0,
                        GuardCheckpoint.DEFAULT_PROXIMITY_AT_720P,
                        GUARD_1_BLOCKING,
                        GUARD_1_SOLVED,
                        new String[]{
                                "Halt! Give the secret",
                                "keyword to pass Puzzle 1.",
                                "(Press %s to answer)"
                        },
                        new String[]{
                                "Keyword accepted!",
                                "You may pass ahead."
                        },
                        onSolved -> modalPuzzleRunner.accept(
                                () -> new Puzzle1Dialog(owner, onSolved).setVisible(true))
                )
        );

        return new RealmScrollPanel(
                "Realm 1",
                REALM_1_PANORAMA,
                PLAYER_1_SHEET,
                TEXT_CLOUD_UI,
                checkpoints,
                settings,
                onPauseRequested);
    }
}

