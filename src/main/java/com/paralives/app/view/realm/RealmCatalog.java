package com.paralives.app.view.realm;

import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.puzzles.Puzzle1Dialog;
import com.paralives.app.view.puzzles.Puzzle2Dialog;
import com.paralives.app.view.puzzles.Puzzle4Dialog;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JFrame;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Configures realm assets and ordered puzzle checkpoints decoupled from the scrolling panel.
 */
public final class RealmCatalog {
    private static final Path REALM_1_PANORAMA = Path.of("resources", "Assets", "background", "realm_1", "realm1.png");
    private static final Path PLAYER_1_SHEET = Path.of("resources", "Assets", "characters", "player1.jfif");
    private static final Path TEXT_CLOUD_UI = Path.of("resources", "Assets", "ui", "textCloud.jfif");
    private static final Path GUARD_1_BLOCKING = Path.of("resources", "Assets", "characters", "guard1_a.jfif");
    private static final Path GUARD_1_SOLVED = Path.of("resources", "Assets", "characters", "guard1_b.jfif");
    private static final Path GUARD_2_BLOCKING = Path.of("resources", "Assets", "characters", "guard2_a.jfif");
    private static final Path GUARD_2_SOLVED = Path.of("resources", "Assets", "characters", "guard2_b.jfif");
    private static final Path GUARD_3_BLOCKING = Path.of("resources", "Assets", "characters", "guard3_a.jfif");
    private static final Path GUARD_3_SOLVED = Path.of("resources", "Assets", "characters", "guard3_b.jfif");

    private RealmCatalog() {
    }

    public static RealmScrollPanel createRealm1Panel(JFrame owner, AppSettings settings,
                                                       Runnable onPauseRequested,
                                                       BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        List<GuardCheckpoint> checkpoints = List.of(
                createPuzzleCheckpoint(
                        "puzzle-1",
                        "Puzzle 1",
                        1020.0,
                        GUARD_1_BLOCKING,
                        GUARD_1_SOLVED,
                        AnimationScreen.puzzleAnimationPath("puzzle1.mp4"),
                        new String[]{
                                "Halt! Give the secret",
                                "keyword to pass Puzzle 1.",
                                "(Press %s to answer)"
                        },
                        new String[]{
                                "Keyword accepted!",
                                "You may pass ahead."
                        },
                        onSolved -> new Puzzle1Dialog(owner, onSolved).setVisible(true),
                        puzzleEntryLauncher),
                createPuzzleCheckpoint(
                        "puzzle-2",
                        "Puzzle 2",
                        2200.0,
                        GUARD_2_BLOCKING,
                        GUARD_2_SOLVED,
                        AnimationScreen.puzzleAnimationPath("puzzle2.mp4"),
                        new String[]{
                                "Security lock active!",
                                "Solve Puzzle 2 to pass.",
                                "(Press %s to enter code)"
                        },
                        new String[]{
                                "Combination verified!",
                                "Gate unlocked ahead."
                        },
                        onSolved -> new Puzzle2Dialog(owner, onSolved).setVisible(true),
                        puzzleEntryLauncher),
                createPuzzleCheckpoint(
                        "puzzle-4",
                        "Puzzle 4",
                        3220.0,
                        GUARD_3_BLOCKING,
                        GUARD_3_SOLVED,
                        AnimationScreen.puzzleAnimationPath("puzzle4.mp4"),
                        new String[]{
                                "Twin Clockwork locked!",
                                "Sync all 10 steps to pass.",
                                "(Press %s to operate)"
                        },
                        new String[]{
                                "Gears synchronized!",
                                "Passage is open."
                        },
                        onSolved -> new Puzzle4Dialog(owner, onSolved).setVisible(true),
                        puzzleEntryLauncher)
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

    private static GuardCheckpoint createPuzzleCheckpoint(String id,
                                                          String puzzleLabel,
                                                          double worldXAt720p,
                                                          Path blockingSpritePath,
                                                          Path solvedSpritePath,
                                                          Path entryAnimationPath,
                                                          String[] blockedLines,
                                                          String[] solvedLines,
                                                          java.util.function.Consumer<Runnable> dialogOpener,
                                                          BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        return new GuardCheckpoint(
                id,
                puzzleLabel,
                worldXAt720p,
                GuardCheckpoint.DEFAULT_PROXIMITY_AT_720P,
                blockingSpritePath,
                solvedSpritePath,
                blockedLines,
                solvedLines,
                onSolved -> puzzleEntryLauncher.accept(
                        entryAnimationPath,
                        () -> dialogOpener.accept(onSolved)));
    }
}
