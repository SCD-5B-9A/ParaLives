package com.paralives.app.view.realm;

import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.app.view.finale.ParadoxEngineScreenHost;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.puzzles.CoopViewRole;
import com.paralives.app.view.puzzles.Puzzle1Dialog;
import com.paralives.app.view.puzzles.Puzzle2Dialog;
import com.paralives.app.view.puzzles.Puzzle3Dialog;
import com.paralives.app.view.puzzles.Puzzle4Dialog;
import com.paralives.engine.coop.CodebreakerGate;
import com.paralives.engine.coop.CoopPuzzleModel;
import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.input.PlayerControls;
import com.paralives.engine.input.PlayerId;

import javax.swing.JFrame;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Configures each king's realm (background, sprite, guards, puzzles and end-of-realm gate),
 * decoupled from the scrolling panel that draws it.
 *
 * <p>Realm 1 belongs to King 1 (Player A, the LAN host); Realm 2 belongs to King 2
 * (Player B, the LAN client). Positions are authored for Realm 1 and scaled to Realm 2's
 * narrower panorama, so each guard sits at the same relative point of the journey.
 */
public final class RealmCatalog {
    private static final Path BACKGROUNDS = Path.of("resources", "Assets", "background");
    private static final Path CHARACTERS = Path.of("resources", "Assets", "characters");
    private static final Path TEXT_CLOUD_UI = Path.of("resources", "Assets", "ui", "textCloud.jfif");

    /** Cutscene played once both kings reach the end of their realm. */
    public static final Path REALM_END_VIDEO = Path.of("resources", "Media", "Puzzles", "puzzle5.mp4");

    // Realm 1 world width at 720p: 11622 x 1513 panorama -> 5531 px.
    private static final double REALM_1_WORLD_WIDTH = 11622 * 720.0 / 1513;
    // Realm 2 world width at 720p: 10687 x 1514 panorama -> 5082 px.
    private static final double REALM_2_WORLD_WIDTH = 10687 * 720.0 / 1514;

    // Authored against Realm 1 (720p world pixels).
    private static final double[] GUARD_X_REALM_1 = {1020.0, 2200.0, 3220.0, 5030.0};
    private static final double GATE_X_REALM_1 = 5080.0; // a few steps past the last guard
    // Both chambers (7.jfif, 1290 px wide at 720p) show the vault gate at about 82% of the width.
    private static final double VAULT_GATE_X = 1060.0;

    /** Everything that differs between the two realms. */
    public record RealmDefinition(String title,
                                  PlayerId owner,
                                  Path panorama,
                                  Path playerSheet,
                                  double positionScale,
                                  Path nextSceneBackground,
                                  double nextSceneStartX,
                                  int nextSceneGroundOffset,
                                  double nextSceneRightWallX) {
        public double guardX(int index) {
            return GUARD_X_REALM_1[index] * positionScale;
        }

        public double gateX() {
            return GATE_X_REALM_1 * positionScale;
        }

        /** The Paradox Engine's vault gate in the chamber after the realm's gate (scene 1). */
        public double vaultGateX() {
            return VAULT_GATE_X;
        }
    }

    public static final RealmDefinition REALM_1 = new RealmDefinition(
            "Realm 1",
            PlayerId.PLAYER_A,
            BACKGROUNDS.resolve("realm_1").resolve("realm1.png"),
            CHARACTERS.resolve("player1.jfif"),
            1.0,
            BACKGROUNDS.resolve("realm_1").resolve("7.jfif"),
            120.0,
            55,
            960.0);

    public static final RealmDefinition REALM_2 = new RealmDefinition(
            "Realm 2",
            PlayerId.PLAYER_B,
            BACKGROUNDS.resolve("realm_2").resolve("realm2.png"),
            CHARACTERS.resolve("player2.jfif"),
            REALM_2_WORLD_WIDTH / REALM_1_WORLD_WIDTH,
            BACKGROUNDS.resolve("realm_2").resolve("7.jfif"),
            120.0,
            55,
            960.0);

    // Rift positions for single-player "Rift" switching, authored for Realm 1 and scaled like the
    // guards. They sit between guards so a rift is never inside a guard's talk radius.
    private static final double[] RIFTS_SCENE_0 = {380.0, 1600.0, 2700.0, 4300.0};
    private static final double[] RIFTS_SCENE_1 = {300.0};

    /** Where each king's realm has glowing rifts, per scene (used by the Rift switch rule). */
    public static final com.paralives.engine.switching.RiftSwitch.RiftMap RIFTS = (king, sceneIndex) -> {
        double[] base = sceneIndex == 0 ? RIFTS_SCENE_0 : RIFTS_SCENE_1;
        // The chamber (scene 1) uses unscaled positions; scene 0 scales with the realm panorama.
        double scale = sceneIndex == 0 ? forPlayer(king).positionScale() : 1.0;
        double[] scaled = new double[base.length];
        for (int i = 0; i < base.length; i++) {
            scaled[i] = base[i] * scale;
        }
        return scaled;
    };

    private RealmCatalog() {
    }

    public static RealmDefinition forPlayer(PlayerId player) {
        return player == PlayerId.PLAYER_B ? REALM_2 : REALM_1;
    }

    /**
     * Builds the scrolling panel for {@code realm} with its own standalone puzzles.
     * Prefer {@link #createRealmPanel(RealmDefinition, JFrame, PlayerControls, BiConsumer, CoopPuzzles)}
     * so both realms share one set of co-op puzzles.
     */
    public static RealmScrollPanel createRealmPanel(RealmDefinition realm,
                                                    JFrame owner,
                                                    PlayerControls controls,
                                                    BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        return createRealmPanel(realm, owner, controls, puzzleEntryLauncher,
                new CoopPuzzles(PuzzleChannel.splitScreen()));
    }

    /**
     * Builds the scrolling panel for {@code realm}. Its guards are the realm's half of the
     * session's shared co-op puzzles: a puzzle solved by the two kings together opens the
     * matching guard in both realms.
     *
     * @param puzzleEntryLauncher plays a puzzle's intro video (first argument, may be missing)
     *                            and then runs the dialog opener (second argument)
     * @param coop                the session's co-op puzzles (shared by both realms in split-screen)
     * @param paradoxEngineScreenHost hosts Phase 3 and its cutscenes in the main game window
     */
    public static RealmScrollPanel createRealmPanel(RealmDefinition realm,
                                                    JFrame owner,
                                                    PlayerControls controls,
                                                    BiConsumer<Path, Runnable> puzzleEntryLauncher,
                                                    CoopPuzzles coop) {
        return createRealmPanel(realm, owner, controls, puzzleEntryLauncher, coop, null);
    }

    public static RealmScrollPanel createRealmPanel(RealmDefinition realm,
                                                    JFrame owner,
                                                    PlayerControls controls,
                                                    BiConsumer<Path, Runnable> puzzleEntryLauncher,
                                                    CoopPuzzles coop,
                                                    ParadoxEngineScreenHost paradoxEngineScreenHost) {
        PlayerId king = realm.owner();
        boolean kingOne = king == PlayerId.PLAYER_A;
        CoopViewRole lanRole = CoopViewRole.of(king);

        GuardCheckpoint transmission = createCoopCheckpoint(
                coop, coop.transmission(), king, realm.owner().name() + "-puzzle-1", "Puzzle 1",
                realm.guardX(0), "guard1", AnimationScreen.puzzleAnimationPath("puzzle1.mp4"),
                kingOne
                        ? new String[]{"Halt! Give the secret", "Keyword to Pass.", "(Press %s to Listen)"}
                        : new String[]{"A signal tower!", "Send King 1 the keyword.", "(Press %s to Transmit)"},
                new String[]{"Keyword Accepted!", "You may Pass Ahead."},
                role -> new Puzzle1Dialog(owner, coop.transmission(), role).setVisible(true),
                lanRole, puzzleEntryLauncher);

        GuardCheckpoint combination = createCoopCheckpoint(
                coop, coop.combination(), king, realm.owner().name() + "-puzzle-2", "Puzzle 2",
                realm.guardX(1), "guard2", AnimationScreen.puzzleAnimationPath("puzzle2.mp4"),
                kingOne
                        ? new String[]{"The Royal Archive.", "Share its clues with King 2.", "(Press %s to Search)"}
                        : new String[]{"Security Lock Active!", "Deduce the code with King 1.", "(Press %s to Enter)"},
                new String[]{"Combination Verified!", "Gate Unlocked Ahead."},
                role -> new Puzzle2Dialog(owner, coop.combination(), role).setVisible(true),
                lanRole, puzzleEntryLauncher);

        GuardCheckpoint clockwork = createCoopCheckpoint(
                coop, coop.clockwork(), king, realm.owner().name() + "-puzzle-4", "Puzzle 4",
                realm.guardX(2), "guard3", AnimationScreen.puzzleAnimationPath("puzzle4.mp4"),
                kingOne
                        ? new String[]{"The Sun Mechanism!", "Sync it with King 2's Moon.", "(Press %s to Operate)"}
                        : new String[]{"The Moon Mechanism!", "Sync it with King 1's Sun.", "(Press %s to Operate)"},
                new String[]{"Gears Synchronized!", "Passage is Open."},
                role -> new Puzzle4Dialog(owner, coop.clockwork(), role).setVisible(true),
                lanRole, puzzleEntryLauncher);

        GuardCheckpoint codebreaker = createCodebreakerCheckpoint(
                coop.codebreaker(), king, owner, realm.owner().name() + "-puzzle-3", realm.guardX(3),
                puzzleEntryLauncher);

        GuardCheckpoint paradoxEngine = createParadoxEngineCheckpoint(
                coop, realm, owner, lanRole, puzzleEntryLauncher, paradoxEngineScreenHost);

        RealmScrollPanel panel = new RealmScrollPanel(
                realm.title(),
                realm.panorama(),
                realm.playerSheet(),
                TEXT_CLOUD_UI,
                List.of(transmission, combination, clockwork, codebreaker, paradoxEngine),
                controls);
        // Levers, valves and blocked paths that link this realm to the other one.
        panel.setCrossDimensionWorld(coop.crossEffects(RealmCatalog::positionScaleFor), king);
        return panel;
    }

    /** Scale of {@code king}'s realm positions relative to Realm 1 (used to place world objects). */
    public static double positionScaleFor(PlayerId king) {
        return forPlayer(king).positionScale();
    }

    /**
     * A guard guarding one king's half of a co-op puzzle.
     * <ul>
     *   <li>LAN: talking to the guard opens this king's half; it starts once the partner opens theirs.</li>
     *   <li>Split-screen: the first king to arrive waits (the guard says so); when the second king
     *       arrives, one window with both halves opens, since both kings share the screen.</li>
     * </ul>
     */
    private static GuardCheckpoint createCoopCheckpoint(CoopPuzzles coop,
                                                        CoopPuzzleModel model,
                                                        PlayerId king,
                                                        String id,
                                                        String puzzleLabel,
                                                        double worldXAt720p,
                                                        String guardSpriteName,
                                                        Path entryAnimationPath,
                                                        String[] blockedLines,
                                                        String[] solvedLines,
                                                        Consumer<CoopViewRole> dialogOpener,
                                                        CoopViewRole lanRole,
                                                        BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        GuardCheckpoint checkpoint = createPuzzleCheckpoint(id, puzzleLabel, worldXAt720p, guardSpriteName,
                entryAnimationPath, blockedLines, solvedLines,
                ignoredOnSolved -> {
                    if (coop.isSplitScreen()) {
                        dialogOpener.accept(CoopViewRole.BOTH);
                    } else {
                        dialogOpener.accept(lanRole);
                    }
                },
                (video, openDialog) -> {
                    if (coop.isSplitScreen() && !coop.arrive(model.id(), king)) {
                        return; // the guard now says "Waiting for King X..."
                    }
                    puzzleEntryLauncher.accept(video, openDialog);
                });
        checkpoint.setStatusLines(() -> coop.isWaitingForPartner(model.id(), king)
                ? new String[]{"Waiting for " + CoopPuzzleModel.kingName(partnerOf(king)),
                        "paradox-engine".equals(model.id()) ? "to reach the vault gate..." : "to reach their guard..."}
                : null);
        model.addSolvedListener(checkpoint::markSolved);
        return checkpoint;
    }

    /**
     * The Codebreaker guard: each king cracks their own code in their own terminal, but the
     * gate opens for both only once both codes are in.
     */
    private static GuardCheckpoint createCodebreakerCheckpoint(CodebreakerGate gate,
                                                               PlayerId king,
                                                               JFrame owner,
                                                               String id,
                                                               double worldXAt720p,
                                                               BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        GuardCheckpoint checkpoint = createPuzzleCheckpoint(id, "Puzzle 3", worldXAt720p, "guard4",
                AnimationScreen.puzzleAnimationPath("puzzle3.mp4"),
                new String[]{"Security Code Active!", "Break the 3-Digit Code", "(Press %s to Operate System)"},
                new String[]{"The Code is Breaked!", "You may Pass Ahead", "The Paradox Engine Awaits!!!"},
                // Each king brute-forces their own code (see CodebreakerSecrets).
                ignoredOnSolved -> new Puzzle3Dialog(owner, king, () -> gate.codeAccepted(king)).setVisible(true),
                (video, openDialog) -> {
                    if (!gate.isCracked(king)) {
                        puzzleEntryLauncher.accept(video, openDialog);
                    }
                });
        checkpoint.setStatusLines(() -> gate.isCracked(king)
                ? new String[]{"Code accepted!", "Waiting for " + CoopPuzzleModel.kingName(partnerOf(king)),
                "to crack theirs..."}
                : null);
        gate.addSolvedListener(checkpoint::markSolved);
        return checkpoint;
    }

    /**
     * The finale: the vault gate in the chamber after the realm's last puzzle. It is part of
     * the background art, so no guard is drawn; walking up to it and pressing interact opens
     * the Paradox Engine (both kings together, like the other co-op puzzles).
     */
    private static GuardCheckpoint createParadoxEngineCheckpoint(CoopPuzzles coop,
                                                                 RealmDefinition realm,
                                                                 JFrame owner,
                                                                 CoopViewRole lanRole,
                                                                 BiConsumer<Path, Runnable> puzzleEntryLauncher,
                                                                 ParadoxEngineScreenHost paradoxEngineScreenHost) {
        PlayerId king = realm.owner();
        GuardCheckpoint checkpoint = createCoopCheckpoint(
                coop, coop.paradoxEngine(), king, king.name() + "-paradox-engine", "Paradox Engine",
                realm.vaultGateX(), "paradox-engine-gate", null,
                new String[]{"The Paradox Engine!", "Open it with " + CoopPuzzleModel.kingName(partnerOf(king)) + ".",
                        "(Press %s to Begin)"},
                new String[]{"The gate stands open.", "The commander has fallen."},
                role -> showParadoxEngineDialog(
                        owner, coop, role, puzzleEntryLauncher, paradoxEngineScreenHost),
                lanRole, puzzleEntryLauncher);
        checkpoint.setSceneIndex(1);
        checkpoint.setMarkerOnly(true);
        checkpoint.setInteractHint("to touch the vault gate");
        return checkpoint;
    }

    private static void showParadoxEngineDialog(JFrame owner,
                                                CoopPuzzles coop,
                                                CoopViewRole role,
                                                BiConsumer<Path, Runnable> puzzleEntryLauncher,
                                                ParadoxEngineScreenHost paradoxEngineScreenHost) {
        new com.paralives.app.view.finale.ParadoxEngineDialog(
                owner, coop.paradoxEngine(), role, puzzleEntryLauncher, paradoxEngineScreenHost).setVisible(true);
    }

    private static PlayerId partnerOf(PlayerId king) {
        return king == PlayerId.PLAYER_A ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
    }

    private static GuardCheckpoint createPuzzleCheckpoint(String id,
                                                          String puzzleLabel,
                                                          double worldXAt720p,
                                                          String guardSpriteName,
                                                          Path entryAnimationPath,
                                                          String[] blockedLines,
                                                          String[] solvedLines,
                                                          Consumer<Runnable> dialogOpener,
                                                          BiConsumer<Path, Runnable> puzzleEntryLauncher) {
        return new GuardCheckpoint(
                id,
                puzzleLabel,
                worldXAt720p,
                GuardCheckpoint.DEFAULT_PROXIMITY_AT_720P,
                CHARACTERS.resolve(guardSpriteName + "_a.jfif"),
                CHARACTERS.resolve(guardSpriteName + "_b.jfif"),
                blockedLines,
                solvedLines,
                onSolved -> puzzleEntryLauncher.accept(
                        entryAnimationPath,
                        () -> dialogOpener.accept(onSolved)));
    }
}
