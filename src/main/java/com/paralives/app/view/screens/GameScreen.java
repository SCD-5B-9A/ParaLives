package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.finale.ParadoxEngineScreenHost;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.overlay.PauseOverlay;
import com.paralives.app.view.realm.RealmCatalog;
import com.paralives.app.view.realm.RealmCatalog.RealmDefinition;
import com.paralives.app.view.realm.RealmScrollPanel;
import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.LanPuzzleChannel;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.input.KeyboardState;
import com.paralives.engine.input.PlayerControls;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.network.CoopLink;
import com.paralives.engine.network.CoopSession;
import com.paralives.engine.network.NetworkRole;
import com.paralives.engine.network.PeerState;
import com.paralives.engine.settings.AppSettings;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Hosts a game session in one of three modes:
 * <ul>
 *   <li><b>Local</b>: split screen on one laptop. Realm 1 (King 1, WASD + E) on top and
 *       Realm 2 (King 2, arrows + Enter) below, both moving at the same time.</li>
 *   <li><b>LAN host</b>: this laptop plays King 1 in Realm 1 full screen and waits for the
 *       partner to join on the chosen port.</li>
 *   <li><b>LAN client</b>: this laptop plays King 2 in Realm 2 full screen.</li>
 * </ul>
 * In every mode the end-of-realm cutscene only plays once <em>both</em> kings reach the gate.
 */
public class GameScreen extends BaseScreen implements AppPresenter.GameSessionListener, ParadoxEngineScreenHost {
    private static final int SYNC_INTERVAL_MS = 16;
    private static final String KING_1 = "King 1";
    private static final String KING_2 = "King 2";

    private final AppPresenter presenter;
    private final JFrame owner;
    private final AppSettings settings;
    private final KeyboardState keyboard = new KeyboardState();
    private final JLayeredPane layeredPane = new JLayeredPane();
    private final JPanel realmContainer = new JPanel();
    private final JButton pauseButton;
    private final Timer syncTimer;
    private final List<RealmSlot> realms = new ArrayList<>();
    /** Observer hub for this screen's game sessions (see {@link #events()}). */
    private final com.paralives.engine.events.GameEventBus events = new com.paralives.engine.events.GameEventBus();

    // Single-player (SOLO): which king is controlled, and the switch-key edge and messages.
    private com.paralives.engine.switching.DimensionSwitcher switcher;
    private boolean switchKeyWasDown;
    private String switchMessage = "";
    private long switchMessageUntilMs;
    private final SwitchFlash switchFlash = new SwitchFlash();
    private long builtSessionId = -1;
    private NetworkRole role = NetworkRole.LOCAL;
    private CoopSession coop;
    // Co-op puzzles shared by both realms of this session (see createCoopPuzzles()).
    private CoopPuzzles coopPuzzles;
    private LanPuzzleChannel lanPuzzleChannel;
    private final Timer coopPuzzleClock = new Timer(100, event -> tickCoopPuzzles());
    private String connectionError;
    private String hostAddressesText;
    private boolean transitionPlaying;
    // Sound: last x of each realm's king (for footsteps).
    private final java.util.Map<RealmScrollPanel, Double> lastPlayerX = new java.util.HashMap<>();
    // Observer wiring for the current session (see subscribeSessionObservers()).
    private final com.paralives.engine.events.PuzzleTimer timer = new com.paralives.engine.events.PuzzleTimer();
    private final com.paralives.engine.events.UndoTracker undoTracker = new com.paralives.engine.events.UndoTracker();
    private final List<com.paralives.engine.events.GameEventBus.Subscription> sessionSubscriptions = new ArrayList<>();
    private final java.util.Set<Integer> announcedStarts = new java.util.HashSet<>();
    private final java.util.Set<Integer> announcedSolves = new java.util.HashSet<>();
    private boolean paused;
    private boolean paradoxPuzzleScreenActive;
    private boolean suppressSolveEvents;
    private long lastTimerTickSecond = -1;

    /** One realm on screen and the definition it was built from. */
    private record RealmSlot(RealmDefinition definition, RealmScrollPanel panel) {
    }

    public GameScreen(AppPresenter presenter, JFrame owner, AppSettings settings) {
        this.presenter = presenter;
        this.owner = owner;
        this.settings = settings;
        presenter.setGameSessionListener(this);

        setLayout(new java.awt.BorderLayout());
        layeredPane.setLayout(null);
        add(layeredPane, java.awt.BorderLayout.CENTER);

        realmContainer.setBackground(Color.BLACK);
        layeredPane.add(realmContainer, JLayeredPane.DEFAULT_LAYER);

        pauseButton = createButton("Pause", 1100, 20, 145, 42);
        pauseButton.setFocusable(false);
        pauseButton.addActionListener(event -> openPauseMenu());
        layeredPane.add(pauseButton, JLayeredPane.PALETTE_LAYER);
        layeredPane.add(switchFlash, JLayeredPane.POPUP_LAYER);

        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "pause");
        getActionMap().put("pause", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                openPauseMenu();
            }
        });

        syncTimer = new Timer(SYNC_INTERVAL_MS, event -> syncTick());
        syncTimer.setCoalesce(true);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutChildren();
            }
        });
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                return;
            }
            if (isShowing() && presenter.getGameSessionId() != builtSessionId) {
                startSession();
            } else if (!realms.isEmpty()) {
                // Hidden while a cutscene plays or Settings is open: the clocks stop.
                setPaused(!isShowing());
            }
        });
    }

    /** Split screen and single-player: both kings live in this process. */
    private boolean bothKingsOnThisMachine() {
        return role == NetworkRole.LOCAL || role == NetworkRole.SOLO;
    }

    /** The event bus game systems publish to and subscribe on. */
    public com.paralives.engine.events.GameEventBus events() {
        return events;
    }

    private void layoutChildren() {
        int width = getWidth();
        int height = getHeight();
        realmContainer.setBounds(0, 0, width, height);
        switchFlash.setBounds(0, 0, width, height);
        pauseButton.setBounds(Math.max(20, width - 170), 20, 145, 42);
        realmContainer.revalidate();
    }

    // -------------------------------------------------------------------------
    // Session lifecycle
    // -------------------------------------------------------------------------

    private void startSession() {
        endGameSession();
        builtSessionId = presenter.getGameSessionId();
        role = presenter.getNetworkRole();
        connectionError = null;
        hostAddressesText = null;
        transitionPlaying = false;
        lastPlayerX.clear();
        keyboard.install(owner);
        resetSessionTracking();
        subscribeSessionObservers();
        createCoopPuzzles();

        switch (role) {
            case LOCAL -> {
                addRealm(RealmCatalog.REALM_1,
                        PlayerControls.sharedKeyboard(keyboard, settings, PlayerId.PLAYER_A));
                addRealm(RealmCatalog.REALM_2,
                        PlayerControls.sharedKeyboard(keyboard, settings, PlayerId.PLAYER_B));
            }
            case SOLO -> {
                addRealm(RealmCatalog.REALM_1, PlayerControls.soloKeyboard(keyboard, settings));
                addRealm(RealmCatalog.REALM_2, PlayerControls.soloKeyboard(keyboard, settings));
                switcher = new com.paralives.engine.switching.DimensionSwitcher(
                        com.paralives.engine.switching.SwitchStrategies.create(
                                presenter.getSwitchStrategyName(), RealmCatalog.RIFTS),
                        events);
                switchKeyWasDown = false;
                switchMessageUntilMs = 0;
            }
            case HOST -> {
                addRealm(RealmCatalog.REALM_1, PlayerControls.soloKeyboard(keyboard, settings));
                try {
                    coop = new CoopSession(CoopLink.host(presenter.getNetworkPort(), PlayerId.PLAYER_A));
                } catch (IOException exception) {
                    connectionError = exception.getMessage();
                }
            }
            case CLIENT -> {
                addRealm(RealmCatalog.REALM_2, PlayerControls.soloKeyboard(keyboard, settings));
                coop = new CoopSession(CoopLink.join(
                        presenter.getNetworkHostAddress(), presenter.getNetworkPort(), PlayerId.PLAYER_B));
            }
        }

        attachCoopPuzzleChannel();
        prepareFinale();
        applyPendingSnapshot();
        subscribeAutosave();
        if (role == NetworkRole.SOLO) {
            realmContainer.setLayout(new java.awt.CardLayout());
            for (RealmSlot slot : realms) {
                realmContainer.add(slot.panel(), slot.definition().owner().name());
            }
            showActiveRealm();
        } else {
            realmContainer.setLayout(new GridLayout(realms.size(), 1, 0, 4));
            for (RealmSlot slot : realms) {
                realmContainer.add(slot.panel());
            }
        }
        layoutChildren();
        syncTick();
        syncTimer.start();
    }

    private void addRealm(RealmDefinition definition, PlayerControls controls) {
        RealmScrollPanel panel = RealmCatalog.createRealmPanel(
                definition, owner, controls, this::launchPuzzleWithIntro, coopPuzzles, this);
        RealmSlot slot = new RealmSlot(definition, panel);
        panel.setSceneTransitionTrigger(definition.gateX(), () -> {
            events.publish(new com.paralives.engine.events.GameEvent.GateReached(definition.owner()));
            checkGate();
        });
        watchCheckpoints(slot);
        realms.add(slot);
    }

    // -------------------------------------------------------------------------
    // Co-op puzzles
    // -------------------------------------------------------------------------

    /**
     * Creates this session's shared co-op puzzles. Split-screen keeps both kings in-process;
     * on a LAN game the puzzles talk over the connection, attached once it exists.
     */
    private void createCoopPuzzles() {
        if (bothKingsOnThisMachine()) {
            lanPuzzleChannel = null;
            coopPuzzles = new CoopPuzzles(PuzzleChannel.splitScreen());
        } else {
            lanPuzzleChannel = new LanPuzzleChannel(role == NetworkRole.HOST ? PlayerId.PLAYER_A : PlayerId.PLAYER_B);
            coopPuzzles = new CoopPuzzles(lanPuzzleChannel);
        }
        connectCoopPuzzlesToEvents();
        coopPuzzleClock.start();
    }

    /** Co-op puzzles publish CommandUndone / PuzzleReset on this screen's event bus. */
    private void connectCoopPuzzlesToEvents() {
        if (coopPuzzles != null) {
            coopPuzzles.setEventBus(events());
        }
    }

    /** Display name of a co-op puzzle for the pause menu's "Restart Puzzle". */
    /** Design-document title of a puzzle number (1–5). */
    static String puzzleTitle(int puzzleNumber) {
        return switch (puzzleNumber) {
            case 1 -> "The Silent Transmission";
            case 2 -> "The Divided Combination";
            case 3 -> "The Codebreaker";
            case 4 -> "The Twin Clockwork";
            case 5 -> "The Paradox Engine";
            default -> "Puzzle " + puzzleNumber;
        };
    }

    /** "Puzzle Solved!" banner on every realm on screen, with the solve time when known. */
    private void celebrate(int puzzleNumber, long solveTimeMs) {
        String subtitle = puzzleTitle(puzzleNumber)
                + (solveTimeMs > 0 ? "   •   " + LeaderboardScreen.formatTime(solveTimeMs) : "");
        String title = puzzleNumber == 5 ? "Engine Broken!" : "Puzzle Solved!";
        realms.forEach(slot -> slot.panel().showCelebration(title, subtitle));
    }

    private static String puzzleDisplayName(com.paralives.engine.coop.CoopPuzzleModel model) {
        return switch (model.puzzleNumber()) {
            case 1 -> "The Silent Transmission";
            case 2 -> "The Divided Combination";
            case 4 -> "The Twin Clockwork";
            case 5 -> "the current Paradox Engine phase";
            default -> "the puzzle";
        };
    }

    /** Routes LAN puzzle events through the connection created in startSession(). */
    private void attachCoopPuzzleChannel() {
        if (lanPuzzleChannel != null) {
            lanPuzzleChannel.attach(coop);
        }
    }

    /** Expires timed co-op rules (the clockwork's together window) even with no window open. */
    private void tickCoopPuzzles() {
        if (coopPuzzles != null) {
            coopPuzzles.tick();
        }
    }

    // -------------------------------------------------------------------------
    // Finale: the Paradox Engine and the victory screen
    // -------------------------------------------------------------------------

    private boolean victoryShown;
    private com.paralives.engine.finale.FinaleResult pendingFinaleResult;
    private CoopPuzzles pendingFinalePuzzles;
    private java.util.function.Consumer<com.paralives.engine.finale.FinaleResult> finaleListener = result -> { };

    /**
     * Called once when the commander falls, with the Paradox Engine's solve time and the whole
     * run's time (session start to victory), both measured on this machine.
     */
    public void setFinaleListener(java.util.function.Consumer<com.paralives.engine.finale.FinaleResult> listener) {
        this.finaleListener = listener != null ? listener : result -> { };
    }

    /** Starts the run clock and waits for the Paradox Engine to be solved. */
    private void prepareFinale() {
        victoryShown = false;
        pendingFinaleResult = null;
        pendingFinalePuzzles = null;
        CoopPuzzles puzzles = coopPuzzles;
        puzzles.paradoxEngine().addSolvedListener(
                () -> SwingUtilities.invokeLater(() -> onParadoxEngineSolved(puzzles)));
        applyDevSceneShortcut();
    }

    private void onParadoxEngineSolved(CoopPuzzles puzzles) {
        if (puzzles != coopPuzzles || victoryShown) {
            return; // a previous session's puzzle, or already handled
        }
        victoryShown = true;
        com.paralives.engine.finale.FinaleResult result = new com.paralives.engine.finale.FinaleResult(
                puzzles.paradoxEngine().solveDurationMs(), timer.runElapsedMs());
        pendingFinaleResult = result;
        pendingFinalePuzzles = puzzles;
        finaleListener.accept(result);
        events.publish(new com.paralives.engine.events.GameEvent.FinaleCompleted(
                result.paradoxEngineMs(), result.totalRunMs()));
    }

    private void showPendingFinaleVictory() {
        if (pendingFinaleResult == null || pendingFinalePuzzles == null) {
            return;
        }
        com.paralives.engine.finale.FinaleResult result = pendingFinaleResult;
        CoopPuzzles puzzles = pendingFinalePuzzles;
        pendingFinaleResult = null;
        pendingFinalePuzzles = null;
        showVictory(result, puzzles);
    }

    private void showVictory(com.paralives.engine.finale.FinaleResult result, CoopPuzzles puzzles) {
        if (puzzles != coopPuzzles) {
            return;
        }
        realms.forEach(slot -> slot.panel().pause());
        new com.paralives.app.view.finale.VictoryDialog(owner, result, presenter::openMainMenu).setVisible(true);
        // Closed with the window's X: carry on in the chamber (a no-op after Return to Main Menu).
        realms.forEach(slot -> slot.panel().resume());
    }

    /**
     * Developer shortcut: {@code -Dparalives.devScene=finale} starts both realms in the vault
     * chamber with the earlier puzzles marked solved, to test the finale quickly. LAN players
     * must both pass it.
     */
    private void applyDevSceneShortcut() {
        if (!"finale".equalsIgnoreCase(System.getProperty("paralives.devScene"))) {
            return;
        }
        suppressSolveEvents = true; // skipped puzzles must not earn achievements or times
        for (RealmSlot slot : realms) {
            slot.panel().getCheckpoints().stream()
                    .filter(checkpoint -> checkpoint.sceneIndex() == 0)
                    .forEach(com.paralives.app.view.checkpoint.GuardCheckpoint::markSolved);
            RealmDefinition definition = slot.definition();
            slot.panel().loadNewBackground(definition.nextSceneBackground(), definition.nextSceneStartX(),
                    definition.nextSceneGroundOffset(), definition.nextSceneRightWallX());
        }
        suppressSolveEvents = false;
    }

    private void stopCoopPuzzles() {
        coopPuzzleClock.stop();
        coopPuzzles = null;
        lanPuzzleChannel = null;
    }

    /** Called when the player returns to the menus: closes the connection and clears the realms. */
    @Override
    public void endGameSession() {
        syncTimer.stop();
        switcher = null;
        unsubscribeSessionObservers();
        com.paralives.engine.sound.SoundManager.getInstance()
                .stopSFX(com.paralives.engine.sound.SoundPaths.SFX_FOOTSTEP);
        stopCoopPuzzles();
        if (coop != null) {
            coop.close();
            coop = null;
        }
        for (RealmSlot slot : realms) {
            slot.panel().stop();
        }
        realms.clear();
        realmContainer.removeAll();
        keyboard.uninstall();
        builtSessionId = -1;
    }

    // -------------------------------------------------------------------------
    // Per-frame co-op logic
    // -------------------------------------------------------------------------

    private void syncTick() {
        if (realms.isEmpty()) {
            return;
        }
        playFootsteps();
        publishTimerTick();
        if (bothKingsOnThisMachine()) {
            for (RealmSlot slot : realms) {
                String partner = partnerName(slot.definition().owner());
                slot.panel().setOverlayMessage(slot.panel().isAtGate() && !transitionPlaying
                        ? (role == NetworkRole.SOLO
                                ? new String[]{"You reached the gate", "Switch to " + partner
                                        + " (Q) and bring them to their gate"}
                                : gateWaitingLines(partner))
                        : new String[0]);
            }
            if (role == NetworkRole.SOLO) {
                soloTick();
            }
            checkGate();
            return;
        }

        RealmScrollPanel panel = realms.getFirst().panel();
        PeerState local = localState(realms.getFirst());
        if (coop != null) {
            coop.tick(local, System.currentTimeMillis());
        }

        String[] overlay = connectionOverlay();
        boolean connected = overlay.length == 0;
        panel.setInputEnabled(connected);
        if (connected && panel.isAtGate() && !transitionPlaying) {
            overlay = gateWaitingLines(partnerName(realms.getFirst().definition().owner()));
        }
        panel.setOverlayMessage(overlay);
        updatePartnerPanel(panel);

        if (connected) {
            checkGate();
        }
    }

    private PeerState localState(RealmSlot slot) {
        RealmScrollPanel panel = slot.panel();
        return new PeerState(
                slot.definition().owner(),
                slot.definition().title(),
                panel.getSceneIndex(),
                panel.getPlayerWorldX(),
                panel.progressPercent(),
                panel.solvedPuzzleCount(),
                panel.getCheckpoints().size(),
                panel.isAtGate());
    }

    private String[] connectionOverlay() {
        if (connectionError != null) {
            return new String[]{"Couldn't host the game", connectionError,
                    "Press Esc and choose Quit to Main Menu to try again."};
        }
        if (coop == null) {
            return new String[0];
        }
        return switch (coop.status()) {
            case CONNECTED -> new String[0];
            case WAITING_FOR_PARTNER -> {
                if (hostAddressesText == null) { // enumerating adapters is slow: do it once
                    List<String> addresses = CoopLink.localNetworkAddresses();
                    hostAddressesText = addresses.isEmpty()
                            ? "(no network found)" : String.join("  or  ", addresses);
                }
                String ip = hostAddressesText;
                yield new String[]{"Waiting for " + KING_2 + " to join...",
                        "On the other laptop choose Join LAN Game and enter:",
                        "IP address: " + ip + "      Port: " + coop.link().localPort(),
                        "Both laptops must be on the same Wi-Fi / network."};
            }
            case CONNECTING -> new String[]{"Connecting to " + KING_1 + "...",
                    "Host " + presenter.getNetworkHostAddress() + "  port " + presenter.getNetworkPort()};
            case FAILED -> new String[]{"Couldn't join the game", coop.link().statusDetail(),
                    "Press Esc and choose Quit to Main Menu to try again."};
            case DISCONNECTED, CLOSED -> new String[]{"Connection lost", coop.link().statusDetail(),
                    "Press Esc and choose Quit to Main Menu."};
        };
    }

    private void updatePartnerPanel(RealmScrollPanel panel) {
        if (coop == null || !coop.isConnected()) {
            panel.setPartner(null);
            panel.setPartnerNotice(null);
            return;
        }
        PeerState partner = coop.partnerState();
        String name = partnerName(realms.getFirst().definition().owner());
        if (partner == null) {
            panel.setPartner(null);
            panel.setPartnerNotice(name + " connected");
            return;
        }
        panel.setPartnerNotice(null);
        panel.setPartner(new RealmScrollPanel.PartnerInfo(name, partner.realmName(),
                partner.progressPercent(), partner.puzzlesSolved(), partner.puzzleCount(),
                partner.waitingAtGate(), partner.sceneIndex() > 0));
    }

    private static String partnerName(PlayerId localOwner) {
        return localOwner == PlayerId.PLAYER_A ? KING_2 : KING_1;
    }

    private static String[] gateWaitingLines(String partnerName) {
        return new String[]{"You reached the gate", "Waiting for " + partnerName + " to reach theirs..."};
    }

    /** Plays the end-of-realm cutscene once every king has reached their gate. */
    private void checkGate() {
        if (transitionPlaying || realms.isEmpty()) {
            return;
        }
        boolean allArrived;
        if (bothKingsOnThisMachine()) {
            allArrived = realms.stream().allMatch(slot -> slot.panel().isAtGate());
        } else {
            allArrived = coop != null && coop.isConnected()
                    && CoopSession.bothReachedGate(localState(realms.getFirst()), coop.partnerState());
        }
        if (allArrived) {
            playRealmEndTransition();
        }
    }

    private void playRealmEndTransition() {
        transitionPlaying = true;
        realms.forEach(slot -> {
            slot.panel().setOverlayMessage();
            slot.panel().pause();
        });
        presenter.playAnimation(
                RealmCatalog.REALM_END_VIDEO,
                AnimationScreen.PUZZLE_START_PROMPT,
                false,
                () -> SwingUtilities.invokeLater(() -> {
                    presenter.openGame();
                    for (RealmSlot slot : realms) {
                        RealmDefinition definition = slot.definition();
                        slot.panel().loadNewBackground(
                                definition.nextSceneBackground(),
                                definition.nextSceneStartX(),
                                definition.nextSceneGroundOffset(),
                                definition.nextSceneRightWallX());
                        slot.panel().resume();
                    }
                    transitionPlaying = false;
                    autosave(); // passing the gate is a checkpoint worth keeping
                }));
    }

    // -------------------------------------------------------------------------
    // Single-player switching (Strategy pattern, see engine.switching)
    // -------------------------------------------------------------------------

    private RealmSlot slotFor(PlayerId king) {
        for (RealmSlot slot : realms) {
            if (slot.definition().owner() == king) {
                return slot;
            }
        }
        return realms.getFirst();
    }

    /** Shows the controlled king's realm and lets only that king move. */
    private void showActiveRealm() {
        if (switcher == null) {
            return;
        }
        for (RealmSlot slot : realms) {
            slot.panel().setInputEnabled(slot.definition().owner() == switcher.activeKing());
            slot.panel().setSwitchStatus(null, false);
        }
        ((java.awt.CardLayout) realmContainer.getLayout()).show(realmContainer, switcher.activeKing().name());
    }

    private void soloTick() {
        if (switcher == null) {
            return;
        }
        RealmSlot active = slotFor(switcher.activeKing());
        RealmSlot inactive = slotFor(switcher.inactiveKing());
        RealmScrollPanel panel = active.panel();
        long now = System.currentTimeMillis();

        boolean switchKeyDown = keyboard.isDown(java.awt.event.KeyEvent.VK_Q);
        if (switchKeyDown && !switchKeyWasDown && isShowing() && !transitionPlaying) {
            requestSwitch(now);
            active = slotFor(switcher.activeKing());
            inactive = slotFor(switcher.inactiveKing());
            panel = active.panel();
        }
        switchKeyWasDown = switchKeyDown;

        boolean warning = now < switchMessageUntilMs;
        String rule = switcher.strategy().name();
        panel.setSwitchStatus(rule + " switching  •  " + (warning ? switchMessage
                : switcher.status(now, panel.getPlayerCenterX(), panel.getSceneIndex())), warning);

        if (switcher.strategy() instanceof com.paralives.engine.switching.RiftSwitch rift) {
            for (RealmSlot slot : realms) {
                slot.panel().setRiftMarkers(rift.riftsFor(slot.definition().owner(), slot.panel().getSceneIndex()));
            }
        }

        PeerState other = localState(inactive);
        panel.setPartner(new RealmScrollPanel.PartnerInfo(partnerName(active.definition().owner()),
                other.realmName(), other.progressPercent(), other.puzzlesSolved(), other.puzzleCount(),
                other.waitingAtGate(), other.sceneIndex() > 0));
    }

    private void requestSwitch(long now) {
        RealmScrollPanel panel = slotFor(switcher.activeKing()).panel();
        var result = switcher.trySwitch(now, panel.getPlayerCenterX(), panel.getSceneIndex());
        var sound = com.paralives.engine.sound.SoundManager.getInstance();
        if (result.switched()) {
            showActiveRealm();
            switchFlash.flash(result.activeKing() == PlayerId.PLAYER_A
                    ? new Color(101, 215, 232) : new Color(185, 160, 255));
            sound.playSFX(com.paralives.engine.sound.SoundPaths.SFX_DIMENSION_SWITCH);
        } else {
            switchMessage = result.message();
            switchMessageUntilMs = now + 1500;
            sound.playSFX(com.paralives.engine.sound.SoundPaths.UI_ERROR);
        }
    }

    /** Brief full-screen colour wash when the player switches realms. */
    private static final class SwitchFlash extends JComponent {
        private static final long DURATION_NANOS = 420_000_000L;
        private final Timer fade = new Timer(16, event -> repaint());
        private Color color = Color.WHITE;
        private long startedNanos;

        SwitchFlash() {
            setOpaque(false);
            fade.setCoalesce(true);
        }

        void flash(Color flashColor) {
            color = flashColor;
            startedNanos = System.nanoTime();
            fade.start();
        }

        @Override
        public boolean contains(int x, int y) {
            return false; // never intercept clicks
        }

        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            long elapsed = System.nanoTime() - startedNanos;
            if (startedNanos == 0 || elapsed >= DURATION_NANOS) {
                fade.stop();
                return;
            }
            float alpha = 0.75f * (1f - elapsed / (float) DURATION_NANOS);
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) graphics.create();
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
            g2.setColor(color);
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
        }
    }

    // -------------------------------------------------------------------------
    // Sound
    // -------------------------------------------------------------------------

    /** Footsteps while any king walks (other sounds come from the SoundEffects subscriber). */
    private void playFootsteps() {
        var sound = com.paralives.engine.sound.SoundManager.getInstance();
        String footstep = com.paralives.engine.sound.SoundPaths.SFX_FOOTSTEP;
        boolean walking = false;
        for (RealmSlot slot : realms) {
            RealmScrollPanel panel = slot.panel();
            double x = panel.getPlayerWorldX();
            Double previous = lastPlayerX.put(panel, x);
            if (previous != null && Math.abs(x - previous) > 0.5 && panel.isShowing()) {
                walking = true;
            }
        }
        if (walking && !sound.isPlaying(footstep)) {
            sound.playSFX(footstep);
        } else if (!walking) {
            sound.stopSFX(footstep);
        }
    }

    // -------------------------------------------------------------------------
    // Save and load (snapshots stored by Saim's SaveService)
    // -------------------------------------------------------------------------

    private final com.paralives.engine.save.SaveGames saveGames = new com.paralives.engine.save.SaveGames();

    /** {@code toSnapshot()}: the state needed to continue this game later. */
    com.paralives.engine.save.SaveSnapshot captureSnapshot() {
        List<com.paralives.engine.save.RealmSnapshot> saved = new ArrayList<>();
        for (RealmSlot slot : realms) {
            RealmScrollPanel panel = slot.panel();
            List<String> solved = panel.getCheckpoints().stream()
                    .filter(com.paralives.app.view.checkpoint.GuardCheckpoint::isSolved)
                    .map(com.paralives.app.view.checkpoint.GuardCheckpoint::getId)
                    .toList();
            saved.add(new com.paralives.engine.save.RealmSnapshot(slot.definition().owner(),
                    Math.min(1, panel.getSceneIndex()), Math.max(0, panel.getPlayerWorldX()), solved));
        }
        boolean solo = role == NetworkRole.SOLO;
        return new com.paralives.engine.save.SaveSnapshot(
                com.paralives.engine.save.SaveSnapshot.CURRENT_VERSION,
                solo ? com.paralives.engine.save.SaveSnapshot.MODE_SOLO
                        : com.paralives.engine.save.SaveSnapshot.MODE_LOCAL,
                solo ? presenter.getSwitchStrategyName() : null,
                solo && switcher != null ? switcher.activeKing() : null,
                timer.runElapsedMs(),
                java.time.LocalDateTime.now(),
                saved,
                coopPuzzles == null || coopPuzzles.crossEffects() == null
                        ? List.of() : List.copyOf(coopPuzzles.crossEffects().firedEffects()));
    }

    /**
     * {@code fromSnapshot()}: applies a continued game to the freshly built realms: opened guards,
     * scenes, king positions, the play clock and (single player) the controlled king. Restored
     * puzzles don't count as new solves, so they earn no times or achievements again.
     */
    private void applyPendingSnapshot() {
        com.paralives.engine.save.SaveSnapshot snapshot = presenter.takePendingSnapshot();
        if (snapshot == null || !bothKingsOnThisMachine()) {
            return;
        }
        suppressSolveEvents = true;
        try {
            for (RealmSlot slot : realms) {
                com.paralives.engine.save.RealmSnapshot saved = snapshot.realmOf(slot.definition().owner());
                if (saved == null) {
                    continue;
                }
                RealmScrollPanel panel = slot.panel();
                java.util.Set<String> solvedIds = new java.util.HashSet<>(saved.solvedCheckpoints());
                for (var checkpoint : panel.getCheckpoints()) {
                    if (solvedIds.contains(checkpoint.getId())) {
                        checkpoint.markSolved();
                        int puzzle = puzzleNumber(checkpoint.getId());
                        if (puzzle > 0) {
                            announcedSolves.add(puzzle);
                        }
                    }
                }
                if (saved.sceneIndex() >= 1 && panel.getSceneIndex() == 0) {
                    RealmDefinition definition = slot.definition();
                    panel.loadNewBackground(definition.nextSceneBackground(), saved.worldX(),
                            definition.nextSceneGroundOffset(), definition.nextSceneRightWallX());
                } else {
                    panel.setPlayerWorldX(saved.worldX());
                }
            }
        } finally {
            suppressSolveEvents = false;
        }
        timer.restoreRunElapsed(snapshot.playTimeMs());
        if (coopPuzzles != null && coopPuzzles.crossEffects() != null) {
            coopPuzzles.crossEffects().restoreFiredEffects(snapshot.crossEffects());
        }
        if (switcher != null && snapshot.activeKing() != null) {
            switcher.restoreActiveKing(snapshot.activeKing());
        }
        String message = "Welcome back! Continuing Slot " + presenter.getCurrentSaveSlot();
        realms.forEach(slot -> slot.panel().showToast(message));
    }

    /** Autosaves after every solved puzzle (the gate autosaves from the transition). */
    private void subscribeAutosave() {
        sessionSubscriptions.add(events.subscribe(com.paralives.engine.events.GameEvent.PuzzleSolved.class,
                event -> SwingUtilities.invokeLater(this::autosave)));
    }

    /** Saves to the current slot without asking; silent when there's nothing to save to. */
    private void autosave() {
        saveGame(false, message -> realms.forEach(slot -> slot.panel().showToast(message)));
    }

    /**
     * Saves the game for the signed-in player.
     *
     * @param manual true from the pause menu: asks for a slot if the game has none and explains
     *               why saving isn't possible; false (autosave) stays silent in those cases
     * @param onDone receives a short result message on the Swing thread
     */
    private void saveGame(boolean manual, java.util.function.Consumer<String> onDone) {
        if (!bothKingsOnThisMachine() || realms.isEmpty()) {
            if (manual) {
                onDone.accept("Saving: single player or split screen only");
            }
            return;
        }
        java.util.Optional<Long> playerId = presenter.getAccounts().playerId();
        if (playerId.isEmpty()) {
            if (manual) {
                onDone.accept("Saving needs an account (or a guest saved in the database)");
            }
            return;
        }
        int slot = presenter.getCurrentSaveSlot();
        if (slot == 0) {
            if (!manual) {
                return;
            }
            slot = askForSlot();
            if (slot == 0) {
                onDone.accept("Not saved");
                return;
            }
            presenter.setCurrentSaveSlot(slot);
        }
        com.paralives.engine.save.SaveSnapshot snapshot = captureSnapshot();
        long id = playerId.get();
        int target = slot;
        com.paralives.app.view.Background.run(() -> {
            try {
                saveGames.save(id, target, snapshot);
                return "Game saved to Slot " + target;
            } catch (Throwable error) {
                return "Couldn't save: the database isn't reachable";
            }
        }, onDone);
    }

    private int askForSlot() {
        return com.paralives.app.view.overlay.ThemedDialog.create(owner, "Save Game")
                .line("Choose a slot for this game. Anything saved there will be replaced.")
                .buttons("Slot 1", "Slot 2", "Slot 3", "Cancel")
                .show()
                .filter(choice -> choice.startsWith("Slot "))
                .map(choice -> Integer.parseInt(choice.substring(5)))
                .orElse(0);
    }

    // -------------------------------------------------------------------------
    // Events (Observer): producers publish on the bus, focused subscribers react
    // -------------------------------------------------------------------------

    /** "puzzle3.mp4" or "PLAYER_A-puzzle-3" -> 3 (see {@link com.paralives.engine.events.PuzzleNumbers}). */
    static int puzzleNumber(String name) {
        return com.paralives.engine.events.PuzzleNumbers.of(name);
    }

    /** The session's undo record; the command system marks undos by publishing CommandUndone. */
    public com.paralives.engine.events.UndoTracker undoTracker() {
        return undoTracker;
    }

    private void resetSessionTracking() {
        timer.startRun();
        undoTracker.reset();
        announcedStarts.clear();
        announcedSolves.clear();
        paused = false;
        suppressSolveEvents = false;
        lastTimerTickSecond = -1;
        com.paralives.app.view.puzzles.Puzzle3Dialog.resetVerifiedCodes();
    }

    /** Subscribes this session's consumers: sound, leaderboard, achievements, timer and toasts. */
    private void subscribeSessionObservers() {
        unsubscribeSessionObservers();
        java.util.function.Supplier<java.util.Optional<Long>> playerId = () -> presenter.getAccounts().playerId();
        sessionSubscriptions.addAll(new com.paralives.app.events.SoundEffects().subscribe(events));
        sessionSubscriptions.addAll(new com.paralives.app.events.LeaderboardRecorder(playerId).subscribe(events));
        sessionSubscriptions.addAll(new com.paralives.app.events.AchievementTracker(playerId).subscribe(events));
        sessionSubscriptions.add(undoTracker.attach(events));
        sessionSubscriptions.add(events.subscribe(com.paralives.engine.events.GameEvent.GamePaused.class, event -> {
            if (event.paused()) {
                timer.pause();
            } else {
                timer.resume();
            }
        }));
        sessionSubscriptions.add(events.subscribe(com.paralives.engine.events.GameEvent.PuzzleSolved.class,
                event -> celebrate(event.puzzleNumber(), event.solveTimeMs())));
        sessionSubscriptions.add(events.subscribe(com.paralives.engine.events.GameEvent.AchievementUnlocked.class,
                event -> realms.forEach(slot -> slot.panel().showToast(event.title()))));
        sessionSubscriptions.add(events.subscribe(com.paralives.engine.events.GameEvent.CrossEffectFired.class,
                this::onCrossEffectFired));
    }

    /** A lever/valve in one realm changed the other: play a sound and tell the affected king. */
    private void onCrossEffectFired(com.paralives.engine.events.GameEvent.CrossEffectFired event) {
        var sound = com.paralives.engine.sound.SoundManager.getInstance();
        sound.playSFX(event.remote()
                ? com.paralives.engine.sound.SoundPaths.SFX_DOOR_OPEN
                : com.paralives.engine.sound.SoundPaths.SFX_LEVER_PULL);
        String by = event.triggeredBy() == PlayerId.PLAYER_A ? "King 1" : "King 2";
        for (RealmSlot slot : realms) {
            if (slot.definition().owner() == event.targetRealm()) {
                slot.panel().showToast("THE OTHER REALM CHANGED", by + ": " + event.effectName() + "!");
            }
        }
    }

    private void unsubscribeSessionObservers() {
        sessionSubscriptions.forEach(com.paralives.engine.events.GameEventBus.Subscription::close);
        sessionSubscriptions.clear();
    }

    /** Publishes DoorOpened and (once per puzzle) PuzzleSolved when a realm's checkpoint opens. */
    private void watchCheckpoints(RealmSlot slot) {
        PlayerId owner = slot.definition().owner();
        for (var checkpoint : slot.panel().getCheckpoints()) {
            checkpoint.addSolvedListener(() -> {
                if (SwingUtilities.isEventDispatchThread()) {
                    onCheckpointSolved(checkpoint.getId(), owner);
                } else {
                    SwingUtilities.invokeLater(() -> onCheckpointSolved(checkpoint.getId(), owner));
                }
            });
        }
    }

    private void onCheckpointSolved(String checkpointId, PlayerId owner) {
        if (suppressSolveEvents || realms.isEmpty()) {
            return;
        }
        events.publish(new com.paralives.engine.events.GameEvent.DoorOpened(checkpointId, owner));
        int puzzle = puzzleNumber(checkpointId);
        if (puzzle > 0 && announcedSolves.add(puzzle)) {
            long solveTime = timer.stopPuzzle(puzzle);
            events.publish(new com.paralives.engine.events.GameEvent.PuzzleSolved(
                    puzzle, owner, solveTime, undoTracker.usedUndo(puzzle)));
        }
    }

    /** Pauses or resumes the session clocks, publishing GamePaused only when it changes. */
    private void setPaused(boolean nowPaused) {
        if (paused == nowPaused) {
            return;
        }
        paused = nowPaused;
        events.publish(new com.paralives.engine.events.GameEvent.GamePaused(nowPaused));
    }

    /** About once a second while playing: TimerTick on the bus and the HUD's run clock. */
    private void publishTimerTick() {
        long elapsed = timer.runElapsedMs();
        String clock = com.paralives.engine.events.PuzzleTimer.formatClock(elapsed);
        realms.forEach(slot -> slot.panel().setRunTime(clock));
        long second = elapsed / 1000;
        if (!paused && second != lastTimerTickSecond) {
            lastTimerTickSecond = second;
            events.publish(new com.paralives.engine.events.GameEvent.TimerTick(elapsed));
        }
    }

    /** Which king this machine is announcing for (split screen reports King 1). */
    private PlayerId localKing() {
        return role == NetworkRole.CLIENT ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
    }

    // -------------------------------------------------------------------------
    // Puzzles and pause
    // -------------------------------------------------------------------------

    private void launchPuzzleWithIntro(Path introAnimationPath, Runnable dialogLauncher) {
        launchPuzzleWithIntro(introAnimationPath, false, dialogLauncher);
    }

    private void launchPuzzleWithIntro(Path introAnimationPath,
                                       boolean autoContinueOnEnd,
                                       Runnable dialogLauncher) {
        int puzzle = puzzleNumber(introAnimationPath == null ? "" : introAnimationPath.getFileName().toString());
        if (puzzle > 0 && announcedStarts.add(puzzle)) {
            timer.startPuzzle(puzzle);
            events.publish(new com.paralives.engine.events.GameEvent.PuzzleStarted(puzzle, localKing()));
        }
        if (introAnimationPath != null && Files.isRegularFile(introAnimationPath)) {
            presenter.playAnimation(
                    introAnimationPath,
                    AnimationScreen.PUZZLE_START_PROMPT,
                    false,
                    autoContinueOnEnd,
                    () -> {
                        presenter.openGame();
                        SwingUtilities.invokeLater(() -> runModalPuzzle(dialogLauncher));
                    });
            return;
        }
        runModalPuzzle(dialogLauncher);
    }

    private void runModalPuzzle(Runnable dialogLauncher) {
        realms.forEach(slot -> slot.panel().pause());
        dialogLauncher.run(); // modal: returns when the puzzle window closes
        realms.forEach(slot -> slot.panel().resume());
    }

    @Override
    public void playCutscene(Path videoPath, boolean autoContinueOnEnd, Runnable onComplete) {
        boolean finaleRescueVideo = AnimationScreen.animationPath("freed.mp4")
                .toAbsolutePath().normalize().equals(videoPath.toAbsolutePath().normalize());
        presenter.playAnimation(videoPath, AnimationScreen.DEFAULT_PROMPT, false, autoContinueOnEnd, () -> {
            presenter.openGame();
            SwingUtilities.invokeLater(() -> {
                onComplete.run();
                if (finaleRescueVideo) {
                    showPendingFinaleVictory();
                }
            });
        });
    }

    @Override
    public void showPuzzleScreen(JPanel screen) {
        if (!paradoxPuzzleScreenActive) {
            realms.forEach(slot -> slot.panel().pause());
            paradoxPuzzleScreenActive = true;
        }
        presenter.showPuzzleScreen(screen);
    }

    @Override
    public void closePuzzleScreen(JPanel screen) {
        presenter.closePuzzleScreen(screen);
        if (paradoxPuzzleScreenActive) {
            realms.forEach(slot -> slot.panel().resume());
            paradoxPuzzleScreenActive = false;
        }
    }

    private void openPauseMenu() {
        if (!isShowing() || realms.isEmpty()) {
            return;
        }
        realms.forEach(slot -> slot.panel().pause());
        setPaused(true);
        // "Restart Puzzle" targets the puzzle opened most recently, if it is unsolved.
        com.paralives.engine.coop.CoopPuzzleModel restartTarget =
                coopPuzzles == null ? null : coopPuzzles.restartCandidate();
        new PauseOverlay(
                owner,
                presenter,
                () -> realms.forEach(slot -> slot.panel().resume()),
                () -> realms.forEach(slot -> slot.panel().pause()),
                restartTarget == null ? null : puzzleDisplayName(restartTarget),
                restartTarget == null ? null : restartTarget::restart,
                bothKingsOnThisMachine() ? done -> saveGame(true, done) : null,
                "Saving: single player or split screen only").setVisible(true);
        // The overlay is modal. If it was closed with the window's X button, resume here too
        // (a no-op after Quit to Main Menu, which already ended the session).
        realms.forEach(slot -> slot.panel().resume());
        if (!realms.isEmpty()) {
            setPaused(!isShowing()); // still paused if the player went to Settings
        }
    }
}
