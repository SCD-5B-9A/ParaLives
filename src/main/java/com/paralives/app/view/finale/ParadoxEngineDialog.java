package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.app.view.puzzles.CoopViewRole;
import com.paralives.engine.coop.CoopPuzzleModel;
import com.paralives.engine.finale.CommanderBattle;
import com.paralives.engine.finale.EnergyCalibration;
import com.paralives.engine.finale.LogicGrid;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;
import com.paralives.engine.finale.ParadoxEngine;
import com.paralives.engine.input.PlayerId;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The finale window: the Paradox Engine's three phases at the vault gate.
 *
 * <p>On a LAN game each laptop shows its own king's notes and controls; in split-screen one
 * window shows both kings' (they share the screen). The puzzle only reacts while both kings
 * have the window open, and progress survives closing it.
 */
public class ParadoxEngineDialog extends JDialog {
    static final int STAGE_W = 1280;
    static final int STAGE_H = 720;
    private static final int COLUMN_X = 380;
    private static final int COLUMN_W = 104;
    private static final Color TEXT = KenneyUiTheme.TEXT_CREAM;
    private static final Color GOOD = new Color(139, 224, 176);
    private static final Color BAD = new Color(255, 143, 154);

    private final ParadoxEngine engine;
    private final CoopViewRole role;
    private final BufferedImage backdrop;
    private final JLayeredPane layers = new JLayeredPane();
    private final JPanel stage;
    private final Timer animation;
    private final long openedAtNanos = System.nanoTime();
    private final Runnable changeListener;
    private boolean closingAfterVictory;

    // Shared chrome
    private final JLabel phasePlaque;
    private final NotesPanel leftNotes;
    private final NotesPanel rightNotes;
    private final JPanel waitingOverlay;
    private final JLabel waitingTitle;
    private final JLabel waitingBody;

    // Phase 1
    private final JPanel gridView = transparentPanel();
    private final List<JButton> glyphButtons = new ArrayList<>();
    private final List<JButton> energyButtons = new ArrayList<>();
    private final JButton engageButton;
    private final JLabel gridFeedback = label(" ", 18f, Font.BOLD, TEXT);

    // Phase 2
    private final JPanel calibrationView = transparentPanel();
    private final JLabel[] thresholdLabels = new JLabel[Energy.values().length];
    private final List<JButton> thresholdButtons = new ArrayList<>();
    private final JButton channelButton;
    private final JLabel calibrationFeedback = label(" ", 18f, Font.BOLD, TEXT);

    // Phase 3
    private final BattleView battleView;
    private final JLabel sequenceLabel = label(" ", 40f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
    private final JLabel windowLabel = label(" ", 20f, Font.BOLD, TEXT);
    /** The commander's 5-minute clock. */
    private final JLabel timerLabel = label(" ", 18f, Font.BOLD, TEXT);
    private final JButton undoButton = KenneyUiTheme.createPixelButton("Undo", 24, 20, 110, 40);
    private final JButton restartButton = KenneyUiTheme.createPixelButton("Restart Phase", 142, 20, 170, 40);
    private final JLabel outcomeLabel = label(" ", 19f, Font.BOLD, TEXT);
    private final AnswerCard kingOneCard;
    private final AnswerCard kingTwoCard;

    public ParadoxEngineDialog(JFrame owner, ParadoxEngine engine, CoopViewRole role) {
        super(owner, "05 - The Paradox Engine", true);
        this.engine = Objects.requireNonNull(engine, "engine");
        this.role = Objects.requireNonNull(role, "role");
        this.backdrop = AssetImageLoader.loadRaw(Path.of("resources", "Assets", "background",
                role == CoopViewRole.KING_2 ? "realm_2" : "realm_1", "7.jfif"));

        setMinimumSize(new Dimension(STAGE_W, STAGE_H));
        if (owner != null && owner.getWidth() >= STAGE_W && owner.getHeight() >= STAGE_H) {
            setBounds(owner.getBounds());
        } else {
            setSize(STAGE_W, STAGE_H);
            setLocationRelativeTo(owner);
        }
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel background = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintBackdrop((Graphics2D) graphics, getWidth(), getHeight());
            }
        };
        setContentPane(background);
        background.add(layers);
        stage = transparentPanel();
        stage.setBounds(0, 0, STAGE_W, STAGE_H);
        layers.add(stage, JLayeredPane.DEFAULT_LAYER);

        // --- chrome ---
        stage.add(KenneyUiTheme.createTitleBanner("05 - The Paradox Engine", 370, 12, 540, 58, 24));
        phasePlaque = KenneyUiTheme.createPlaqueLabel(" ", 340, 80, 600, 36, 16);
        stage.add(phasePlaque);
        JButton stepBack = KenneyUiTheme.createPixelButton("Step Back", 1096, 18, 160, 44);
        stepBack.addActionListener(event -> dispose());
        stage.add(stepBack);
        installCommandControls();
        leftNotes = new NotesPanel(24, 134);
        rightNotes = new NotesPanel(924, 134);
        stage.add(leftNotes);
        stage.add(rightNotes);

        // --- phase views ---
        engageButton = KenneyUiTheme.createPixelButton("Engage the Engine", COLUMN_X + 120, 560, 280, 54);
        engageButton.addActionListener(event -> engine.engage(actingKing()));
        buildGridView();
        channelButton = KenneyUiTheme.createPixelButton("Channel the Power", COLUMN_X + 120, 560, 280, 54);
        channelButton.addActionListener(event -> engine.channel(actingKing()));
        buildCalibrationView();
        battleView = new BattleView();
        kingOneCard = new AnswerCard(PlayerId.PLAYER_A, 150);
        kingTwoCard = new AnswerCard(PlayerId.PLAYER_B, 730);
        buildBattleView();

        // --- waiting overlay ---
        waitingOverlay = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(8, 10, 18, 175));
                g2.fillRect(0, 0, getWidth(), getHeight());
                KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, 290, 270, 700, 170);
                g2.dispose();
            }
        };
        waitingOverlay.setOpaque(false);
        waitingOverlay.setBounds(0, 0, STAGE_W, STAGE_H);
        waitingOverlay.addMouseListener(new MouseAdapter() { }); // controls below stay inert
        waitingTitle = label(" ", 26f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
        waitingTitle.setBounds(300, 300, 680, 40);
        waitingBody = label("The engine wakes when both kings stand before it.", 19f, Font.PLAIN, TEXT);
        waitingBody.setBounds(300, 360, 680, 34);
        waitingOverlay.add(waitingTitle);
        waitingOverlay.add(waitingBody);
        layers.add(waitingOverlay, JLayeredPane.POPUP_LAYER);

        background.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                int x = Math.max(0, (background.getWidth() - STAGE_W) / 2);
                int y = Math.max(0, (background.getHeight() - STAGE_H) / 2);
                layers.setBounds(x, y, STAGE_W, STAGE_H);
            }
        });
        layers.setBounds(0, 0, STAGE_W, STAGE_H);

        changeListener = () -> SwingUtilities.invokeLater(this::refresh);
        engine.addChangeListener(changeListener);
        animation = new Timer(100, event -> {
            if (engine.phase() == ParadoxEngine.Phase.COMMANDER || engine.isSolved()) {
                refreshBattleTexts();
                battleView.repaint();
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                for (PlayerId player : PlayerId.values()) {
                    if (role.shows(player)) {
                        engine.viewOpened(player);
                    }
                }
                animation.start();
                refresh();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                animation.stop();
                engine.removeChangeListener(changeListener);
                for (PlayerId player : PlayerId.values()) {
                    if (role.shows(player)) {
                        engine.viewClosed(player);
                    }
                }
            }
        });
        refresh();
    }

    // ------------------------------------------------------------------------------------
    // Command pattern: Undo (Ctrl+Z) during the grid and calibration, Restart Phase any time
    // ------------------------------------------------------------------------------------

    private void installCommandControls() {
        undoButton.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
        undoButton.setToolTipText("Take back your last placement or setting (Ctrl+Z)");
        undoButton.addActionListener(event -> undo());
        restartButton.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
        restartButton.setToolTipText("Start the current phase again for both kings");
        restartButton.addActionListener(event -> restartPhase());
        stage.add(undoButton);
        stage.add(restartButton);
        javax.swing.KeyStroke ctrlZ = javax.swing.KeyStroke.getKeyStroke(
                java.awt.event.KeyEvent.VK_Z, java.awt.event.InputEvent.CTRL_DOWN_MASK);
        getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW).put(ctrlZ, "engine-undo");
        getRootPane().getActionMap().put("engine-undo", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                undo();
            }
        });
    }

    private boolean canUndoHere() {
        return role.player() == null ? engine.canUndoAny() : engine.canUndo(role.player());
    }

    private void undo() {
        if (!canUndoHere()) {
            return;
        }
        if (role.player() == null) {
            engine.undoLatest();
        } else {
            engine.undo(role.player());
        }
    }

    private void restartPhase() {
        if (engine.isSolved()) {
            return;
        }
        String what = switch (engine.phase()) {
            case GRID -> "Empty all five terminals for both kings?";
            case CALIBRATION -> "Set every threshold back to zero for both kings?";
            default -> "Restore the commander's shield and restart the 5-minute clock?";
        };
        boolean confirmed = com.paralives.app.view.overlay.ThemedDialog.create(this, "Restart Phase")
                .line(what).buttons("Restart", "Cancel").show().filter("Restart"::equals).isPresent();
        if (confirmed) {
            engine.restart();
        }
    }

    private void updateCommandControls() {
        boolean active = engine.bothPresent() && !engine.isSolved();
        undoButton.setVisible(engine.supportsUndo());
        undoButton.setEnabled(active && canUndoHere());
        restartButton.setVisible(!engine.isSolved());
        restartButton.setEnabled(active);
    }

    /** The king a shared action (Engage, Channel) is made for: this laptop's king, or King 1. */
    private PlayerId actingKing() {
        return role.player() != null ? role.player() : PlayerId.PLAYER_A;
    }

    // ------------------------------------------------------------------------------------
    // Building the phase views
    // ------------------------------------------------------------------------------------

    private void buildGridView() {
        gridView.setBounds(0, 0, STAGE_W, STAGE_H);
        boolean symbols = role.shows(PlayerId.PLAYER_A);
        boolean energies = role.shows(PlayerId.PLAYER_B);
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            int position = i;
            int x = COLUMN_X + i * COLUMN_W;
            JButton glyphPrev = smallButton("<", x + 8, 400, () -> cycleGlyph(position, -1));
            JButton glyphNext = smallButton(">", x + 54, 400, () -> cycleGlyph(position, 1));
            JButton energyPrev = smallButton("<", x + 8, 470, () -> cycleEnergy(position, -1));
            JButton energyNext = smallButton(">", x + 54, 470, () -> cycleEnergy(position, 1));
            for (JButton button : List.of(glyphPrev, glyphNext)) {
                button.setVisible(symbols);
                glyphButtons.add(button);
                gridView.add(button);
            }
            for (JButton button : List.of(energyPrev, energyNext)) {
                button.setVisible(energies);
                energyButtons.add(button);
                gridView.add(button);
            }
        }
        JLabel symbolRow = label(symbols ? "Symbols (King 1)" : "Symbols: King 1 sets these", 15f, Font.BOLD,
                KenneyUiTheme.TEXT_GOLD);
        symbolRow.setBounds(COLUMN_X, 374, COLUMN_W * 5, 24);
        JLabel energyRow = label(energies ? "Energies (King 2)" : "Energies: King 2 sets these", 15f, Font.BOLD,
                KenneyUiTheme.TEXT_GOLD);
        energyRow.setBounds(COLUMN_X, 444, COLUMN_W * 5, 24);
        gridView.add(symbolRow);
        gridView.add(energyRow);
        gridView.add(engageButton);
        gridFeedback.setBounds(COLUMN_X - 20, 622, COLUMN_W * 5 + 40, 30);
        gridView.add(gridFeedback);
        gridView.add(new TerminalStrip());
        stage.add(gridView);
    }

    private void buildCalibrationView() {
        calibrationView.setBounds(0, 0, STAGE_W, STAGE_H);
        Energy[] energies = Energy.values();
        for (int i = 0; i < energies.length; i++) {
            Energy energy = energies[i];
            int x = COLUMN_X + i * COLUMN_W;
            boolean mine = role.shows(EnergyCalibration.ownerOf(energy));

            JLabel name = label(energy.label(), 17f, Font.BOLD, FinaleArt.energyColor(energy));
            name.setBounds(x, 136, COLUMN_W - 6, 26);
            calibrationView.add(name);
            JLabel value = label("0", 40f, Font.BOLD, TEXT);
            value.setBounds(x, 214, COLUMN_W - 6, 52);
            thresholdLabels[i] = value;
            calibrationView.add(value);

            int[] steps = {5, 1, -1, -5};
            for (int s = 0; s < steps.length; s++) {
                int step = steps[s];
                JButton button = smallButton((step > 0 ? "+" : "") + step, x + 6, 286 + s * 46,
                        () -> engine.setThreshold(energy, engine.threshold(energy) + step));
                button.setSize(86, 38);
                button.setVisible(mine);
                thresholdButtons.add(button);
                calibrationView.add(button);
            }
            JLabel ownerLabel = label(CoopPuzzleModel.kingName(EnergyCalibration.ownerOf(energy)), 15f, Font.BOLD,
                    mine ? KenneyUiTheme.TEXT_GOLD : new Color(160, 170, 186));
            ownerLabel.setBounds(x, 476, COLUMN_W - 6, 24);
            calibrationView.add(ownerLabel);
        }
        JLabel range = label("Every threshold is a whole number from " + EnergyCalibration.MIN + " to "
                + EnergyCalibration.MAX + ".", 16f, Font.PLAIN, TEXT);
        range.setBounds(COLUMN_X - 20, 516, COLUMN_W * 5 + 40, 26);
        calibrationView.add(range);
        calibrationView.add(channelButton);
        calibrationFeedback.setBounds(COLUMN_X - 20, 622, COLUMN_W * 5 + 40, 30);
        calibrationView.add(calibrationFeedback);
        calibrationView.add(new OrbRow());
        stage.add(calibrationView);
    }

    private void buildBattleView() {
        battleView.setBounds(0, 120, STAGE_W, 340);
        stage.add(battleView);
        sequenceLabel.setBounds(240, 452, 800, 54);
        timerLabel.setBounds(940, 82, 330, 32);
        stage.add(timerLabel);
        windowLabel.setBounds(240, 588, 800, 30);
        outcomeLabel.setBounds(290, 624, 700, 30);
        stage.add(sequenceLabel);
        stage.add(windowLabel);
        stage.add(outcomeLabel);
        stage.add(kingOneCard);
        stage.add(kingTwoCard);
    }

    private void cycleGlyph(int position, int direction) {
        Glyph current = engine.glyphAt(position);
        int count = Glyph.values().length;
        int next = current == null ? (direction > 0 ? 0 : count - 1) : Math.floorMod(current.ordinal() + direction, count);
        engine.setGlyph(position, Glyph.values()[next]);
    }

    private void cycleEnergy(int position, int direction) {
        Energy current = engine.energyAt(position);
        int count = Energy.values().length;
        int next = current == null ? (direction > 0 ? 0 : count - 1) : Math.floorMod(current.ordinal() + direction, count);
        engine.setEnergy(position, Energy.values()[next]);
    }

    // ------------------------------------------------------------------------------------
    // Refreshing from the model
    // ------------------------------------------------------------------------------------

    private void refresh() {
        ParadoxEngine.Phase phase = engine.phase();
        boolean waiting = !engine.bothPresent() && !engine.isSolved();
        PlayerId partner = role.partner();
        waitingOverlay.setVisible(waiting && partner != null);
        if (partner != null) {
            waitingTitle.setText("Waiting for " + CoopPuzzleModel.kingName(partner) + " to reach the vault gate...");
        }

        gridView.setVisible(phase == ParadoxEngine.Phase.GRID);
        calibrationView.setVisible(phase == ParadoxEngine.Phase.CALIBRATION);
        boolean battle = phase == ParadoxEngine.Phase.COMMANDER || phase == ParadoxEngine.Phase.DEFEATED;
        updateCommandControls();
        for (var component : List.of(battleView, sequenceLabel, windowLabel, outcomeLabel, kingOneCard, kingTwoCard,
                timerLabel)) {
            component.setVisible(battle);
        }
        leftNotes.setVisible(!battle);
        rightNotes.setVisible(!battle);

        switch (phase) {
            case GRID -> {
                phasePlaque.setText("PHASE 1 OF 3  -  THE ALIEN LOGIC GRID");
                showNotes(LogicGrid.KING_1_CLUES.stream().map(LogicGrid.Clue::text).toList(),
                        LogicGrid.KING_2_CLUES.stream().map(LogicGrid.Clue::text).toList(),
                        "Your Engine Notes", "Each symbol and energy is used once.",
                        "You set the symbols. King 2 sets the energies and holds the other notes.",
                        "You set the energies. King 1 sets the symbols and holds the other notes.");
                gridFeedback.setForeground(engine.gridRejects() > 0 ? BAD : TEXT);
                gridFeedback.setText(engine.gridRejects() > 0
                        ? "The engine rejects the arrangement (" + engine.gridRejects() + ")."
                        : "Fill all five terminals, then engage the engine.");
            }
            case CALIBRATION -> {
                phasePlaque.setText("PHASE 2 OF 3  -  ENERGY CALIBRATION");
                showNotes(EnergyCalibration.KING_1_EQUATIONS.stream().map(EnergyCalibration.Equation::text).toList(),
                        EnergyCalibration.KING_2_EQUATIONS.stream().map(EnergyCalibration.Equation::text).toList(),
                        "Calibration Readings", "All five thresholds must be exact.",
                        "You work Solar, Flame and Storm. King 2 works Frost and Void.",
                        "You work Frost and Void. King 1 works Solar, Flame and Storm.");
                for (Energy energy : Energy.values()) {
                    thresholdLabels[energy.ordinal()].setText(Integer.toString(engine.threshold(energy)));
                }
                calibrationFeedback.setForeground(engine.calibrationRejects() > 0 ? BAD : TEXT);
                calibrationFeedback.setText(engine.calibrationRejects() > 0
                        ? "Not enough power: the gate stays shut (" + engine.calibrationRejects() + ")."
                        : "Set every threshold, then channel the power.");
            }
            case COMMANDER, DEFEATED -> {
                phasePlaque.setText(phase == ParadoxEngine.Phase.DEFEATED
                        ? "THE COMMANDER FALLS!" : "PHASE 3 OF 3  -  THE ALIEN COMMANDER");
                refreshBattleTexts();
            }
        }
        boolean active = !waiting;
        engageButton.setEnabled(active);
        channelButton.setEnabled(active);
        glyphButtons.forEach(button -> button.setEnabled(active));
        energyButtons.forEach(button -> button.setEnabled(active));
        thresholdButtons.forEach(button -> button.setEnabled(active));

        if (engine.isSolved() && !closingAfterVictory) {
            closingAfterVictory = true;
            Timer close = new Timer(2200, event -> dispose());
            close.setRepeats(false);
            close.start();
        }
        stage.repaint();
    }

    private void showNotes(List<String> kingOne, List<String> kingTwo, String title, String footer,
                           String kingOneHint, String kingTwoHint) {
        switch (role) {
            case KING_1 -> {
                leftNotes.show("King 1: " + title, kingOne, footer);
                rightNotes.show("Talk to King 2", List.of(kingOneHint), "Their notes are not on your screen.");
            }
            case KING_2 -> {
                leftNotes.show("King 2: " + title, kingTwo, footer);
                rightNotes.show("Talk to King 1", List.of(kingTwoHint), "Their notes are not on your screen.");
            }
            case BOTH -> {
                leftNotes.show("King 1: " + title, kingOne, footer);
                rightNotes.show("King 2: " + title, kingTwo, footer);
            }
        }
    }

    private void refreshBattleTexts() {
        CommanderBattle battle = engine.battle();
        long now = System.currentTimeMillis();
        if (engine.isSolved()) {
            sequenceLabel.setText("The shield shatters!");
            windowLabel.setText(" ");
            outcomeLabel.setForeground(GOOD);
            outcomeLabel.setText("The commander falls. The princess is free!");
        } else {
            long timeLeft = engine.commanderTimeRemainingMs();
            timerLabel.setForeground(timeLeft < 60_000 ? BAD : KenneyUiTheme.TEXT_GOLD);
            timerLabel.setText(String.format("Shield regenerates in %d:%02d", timeLeft / 60_000, timeLeft / 1000 % 60));
            sequenceLabel.setText(battle.current().shown());
            long remaining = battle.windowRemainingMs(now);
            windowLabel.setForeground(remaining >= 0 && remaining < 2000 ? BAD : TEXT);
            windowLabel.setText(remaining < 0
                    ? "Both kings must strike within " + CommanderBattle.SYNC_WINDOW_MS / 1000 + " s of each other."
                    : String.format("Strike together! %.1f s left", remaining / 1000.0));
            outcomeLabel.setForeground(battle.lastOutcome() == CommanderBattle.Outcome.HIT ? GOOD : BAD);
            outcomeLabel.setText(battle.lastOutcome() == CommanderBattle.Outcome.NONE ? " " : battle.lastDetail());
        }
        kingOneCard.refresh();
        kingTwoCard.refresh();
    }

    private void paintBackdrop(Graphics2D g2, int width, int height) {
        g2.setColor(KenneyUiTheme.SCREEN_BG);
        g2.fillRect(0, 0, width, height);
        if (backdrop != null) {
            double scale = Math.max(width / (double) backdrop.getWidth(), height / (double) backdrop.getHeight());
            int w = (int) (backdrop.getWidth() * scale);
            int h = (int) (backdrop.getHeight() * scale);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(backdrop, (width - w) / 2, (height - h) / 2, w, h, null);
        }
        boolean battle = engine.phase() == ParadoxEngine.Phase.COMMANDER || engine.isSolved();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, battle ? 0.35f : 0.55f));
        g2.setColor(new Color(6, 8, 16));
        g2.fillRect(0, 0, width, height);
        g2.setComposite(AlphaComposite.SrcOver);
    }

    // ------------------------------------------------------------------------------------
    // Components
    // ------------------------------------------------------------------------------------

    /** The five terminals of the logic grid, showing the current symbols and energies. */
    private final class TerminalStrip extends JPanel {
        TerminalStrip() {
            setOpaque(false);
            setBounds(COLUMN_X, 132, COLUMN_W * 5, 236);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                int x = i * COLUMN_W;
                KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, x + 2, 0, COLUMN_W - 6, 232);
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
                g2.setColor(KenneyUiTheme.TEXT_GOLD);
                String number = Integer.toString(i + 1);
                g2.drawString(number, x + (COLUMN_W - g2.getFontMetrics().stringWidth(number)) / 2 - 2, 26);
                Glyph glyph = engine.glyphAt(i);
                Energy energy = engine.energyAt(i);
                int cx = x + COLUMN_W / 2 - 2;
                if (energy != null) {
                    FinaleArt.drawEnergy(g2, energy, cx, 82, 86);
                }
                if (glyph != null) {
                    FinaleArt.drawGlyph(g2, glyph, cx, 82, 52, energy == null ? TEXT : new Color(20, 20, 30));
                } else {
                    g2.setColor(new Color(150, 160, 178));
                    g2.drawOval(cx - 26, 56, 52, 52);
                }
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
                drawCentered(g2, glyph == null ? "-" : glyph.label(), cx, 160, TEXT);
                drawCentered(g2, energy == null ? "-" : energy.label(), cx, 196,
                        energy == null ? new Color(150, 160, 178) : FinaleArt.energyColor(energy));
            }
            g2.dispose();
        }
    }

    /** The calibration's five energy orbs, brighter as their threshold rises. */
    private final class OrbRow extends JPanel {
        OrbRow() {
            setOpaque(false);
            setBounds(COLUMN_X, 160, COLUMN_W * 5, 56);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            for (Energy energy : Energy.values()) {
                int cx = energy.ordinal() * COLUMN_W + COLUMN_W / 2 - 3;
                int size = 20 + engine.threshold(energy) * 36 / EnergyCalibration.MAX;
                FinaleArt.drawEnergy(g2, energy, cx, 28, size);
            }
            g2.dispose();
        }
    }

    /** The commander, his shield, the caged princess and the two kings. */
    private final class BattleView extends JPanel {
        BattleView() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float pulse = (float) (0.5 + 0.5 * Math.sin((System.nanoTime() - openedAtNanos) / 2.5e8));
            int ground = 320;
            FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player1.jfif", true, 150), 200, ground);
            FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player2.jfif", true, 150), 330, ground);
            BufferedImage princess = FinaleArt.characterFrame("princess.jfif", false, 140);
            FinaleArt.drawSprite(g2, princess, 1090, ground);
            if (!engine.isSolved()) {
                FinaleArt.drawCage(g2, 1090, ground + 4, 150, 170);
            }
            FinaleArt.drawCommander(g2, 760, ground, 290, engine.battle().hits(), CommanderBattle.HITS_TO_WIN,
                    engine.isSolved(), pulse);

            // Shield strength bar
            int hits = engine.battle().hits();
            g2.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
            drawCentered(g2, "Shield", 760, 18, KenneyUiTheme.TEXT_GOLD);
            int pipStart = 760 - CommanderBattle.HITS_TO_WIN * 28 / 2;
            for (int i = 0; i < CommanderBattle.HITS_TO_WIN; i++) {
                g2.setColor(i < CommanderBattle.HITS_TO_WIN - hits ? FinaleArt.CYAN : new Color(40, 46, 60));
                g2.fillRoundRect(pipStart + i * 28, 26, 24, 12, 6, 6);
            }
            g2.dispose();
        }
    }

    /** One king's answer box (editable only on that king's screen). */
    private final class AnswerCard extends JPanel {
        private final PlayerId king;
        private final JTextField field = PixelFields.textField("?");
        private final JButton strike;
        private final JLabel status = label(" ", 17f, Font.BOLD, TEXT);

        AnswerCard(PlayerId king, int x) {
            super(null);
            this.king = king;
            setOpaque(false);
            setBounds(x, 510, 400, 74);
            boolean mine = role.shows(king);
            JLabel name = label(CoopPuzzleModel.kingName(king), 18f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
            name.setHorizontalAlignment(SwingConstants.LEFT);
            name.setBounds(16, 6, 120, 28);
            add(name);
            field.setBounds(16, 34, 140, 34);
            field.setHorizontalAlignment(JTextField.CENTER);
            field.setFont(KenneyUiTheme.font(Font.BOLD, 20f));
            field.setVisible(mine);
            field.addActionListener(event -> submit());
            add(field);
            strike = KenneyUiTheme.createPixelButton("Strike!", 166, 30, 116, 40);
            strike.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
            strike.setMargin(new java.awt.Insets(0, 0, 0, 0));
            strike.setVisible(mine);
            strike.addActionListener(event -> submit());
            add(strike);
            status.setHorizontalAlignment(SwingConstants.LEFT);
            status.setBounds(mine ? 288 : 140, 34, mine ? 110 : 250, 34);
            add(status);
        }

        private void submit() {
            try {
                engine.answer(king, Integer.parseInt(field.getText().trim()));
                field.setText("");
            } catch (NumberFormatException exception) {
                field.selectAll();
            }
        }

        void refresh() {
            boolean answered = engine.battle().hasAnswered(king);
            boolean active = engine.bothPresent() && !engine.isSolved() && !answered;
            field.setEnabled(active);
            strike.setEnabled(active);
            status.setForeground(answered ? GOOD : new Color(170, 180, 196));
            status.setText(answered ? "Ready!" : (role.shows(king) ? " " : "Thinking..."));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, 0, 0, getWidth(), getHeight());
            g2.dispose();
        }
    }

    /** A framed column of notes (clues or equations), word-wrapped with the real font metrics. */
    private static final class NotesPanel extends JPanel {
        private static final int PAD = 20;
        private String heading = " ";
        private List<String> lines = List.of();
        private String note = " ";

        NotesPanel(int x, int y) {
            super(null);
            setOpaque(false);
            setBounds(x, y, 332, 480);
        }

        void show(String heading, List<String> lines, String note) {
            this.heading = heading;
            this.lines = List.copyOf(lines);
            this.note = note;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, 0, 0, getWidth(), getHeight());
            int width = getWidth() - 2 * PAD;

            g2.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
            int y = 40;
            for (String part : wrap(g2, heading, width)) {
                drawCentered(g2, part, getWidth() / 2, y, KenneyUiTheme.TEXT_GOLD);
                y += 24;
            }
            y += 16;

            g2.setFont(KenneyUiTheme.font(Font.PLAIN, 18f));
            int lineHeight = g2.getFontMetrics().getHeight() + 2;
            for (String line : lines) {
                g2.setColor(KenneyUiTheme.TEXT_GOLD);
                g2.fillRect(PAD, y - 9, 6, 6);
                for (String part : wrap(g2, line, width - 16)) {
                    g2.setColor(TEXT);
                    g2.drawString(part, PAD + 16, y);
                    y += lineHeight;
                }
                y += 12;
            }

            g2.setFont(KenneyUiTheme.font(Font.PLAIN, 15f));
            List<String> footer = wrap(g2, note, width);
            int footerY = getHeight() - 20 - (footer.size() - 1) * 20;
            for (String part : footer) {
                drawCentered(g2, part, getWidth() / 2, footerY, new Color(190, 198, 212));
                footerY += 20;
            }
            g2.dispose();
        }

        private static List<String> wrap(Graphics2D g2, String text, int width) {
            List<String> out = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : text.split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (g2.getFontMetrics().stringWidth(candidate) > width && !line.isEmpty()) {
                    out.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            if (!line.isEmpty()) {
                out.add(line.toString());
            }
            return out;
        }
    }

    // ------------------------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------------------------

    private static JPanel transparentPanel() {
        JPanel panel = new JPanel(null);
        panel.setOpaque(false);
        return panel;
    }

    private static JLabel label(String text, float size, int style, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(KenneyUiTheme.font(style, size));
        label.setForeground(color);
        return label;
    }

    private static JButton smallButton(String text, int x, int y, Runnable action) {
        JButton button = KenneyUiTheme.createPixelButton(text, x, y, 42, 36);
        button.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        button.setMargin(new java.awt.Insets(0, 0, 0, 0));
        button.addActionListener(event -> action.run());
        return button;
    }

    private static void drawCentered(Graphics2D g2, String text, int cx, int baseline, Color color) {
        int width = g2.getFontMetrics().stringWidth(text);
        g2.setColor(KenneyUiTheme.TEXT_SHADOW);
        g2.drawString(text, cx - width / 2 + 2, baseline + 2);
        g2.setColor(color);
        g2.drawString(text, cx - width / 2, baseline);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
