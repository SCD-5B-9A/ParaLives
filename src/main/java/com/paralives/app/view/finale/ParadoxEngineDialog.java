package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.app.view.assets.SpriteSheetSlicer;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.puzzles.CoopViewRole;
import com.paralives.engine.coop.CoopPuzzleModel;
import com.paralives.engine.finale.CommanderBattle;
import com.paralives.engine.finale.EnergyCalibration;
import com.paralives.engine.finale.LogicGrid;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;
import com.paralives.engine.finale.ParadoxEngine;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.sound.SoundManager;
import com.paralives.engine.sound.SoundPaths;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFormattedTextField;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicSliderUI;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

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
    private static final int SOURCE_WIDTH = 2752;
    private static final int SOURCE_HEIGHT = 1536;
    private static final int BLACK_BACKGROUND_THRESHOLD = 18;
    private static final int[][] SYMBOL_SPRITE_CROPS = {
            {116, 155, 442, 460},
            {575, 155, 442, 460},
            {1034, 155, 442, 460},
            {1488, 155, 361, 460},
            {1852, 155, 440, 460},
            {2297, 155, 387, 460}
    };
    private static final int[][] ENERGY_SPRITE_CROPS = {
            {214, 765, 293, 594},
            {624, 765, 295, 594},
            {1030, 765, 296, 594},
            {1439, 765, 295, 594},
            {1846, 765, 295, 594},
            {2265, 765, 295, 594}
    };
    private static final int[] SLOT_CENTER_X = {1232, 1792, 2350, 1232, 1792, 2350};
    private static final int[] SLOT_CENTER_Y = {384, 384, 384, 954, 954, 954};
    private static final int[] ENERGY_CENTER_Y = {534, 534, 534, 1136, 1136, 1136};
    private static final int[] CALIBRATION_ROW_Y = {250, 470, 690, 910, 1130, 1350};
    private static final int[][] FIRE_SPRITE_CROPS = {
            {360, 250, 220, 400},
            {600, 250, 320, 400},
            {970, 250, 380, 400},
            {1360, 250, 380, 400},
            {1720, 250, 390, 400}
    };
    private static final long FIRE_FLIGHT_DURATION_MS = 600;
    private static final long FIRE_IMPACT_DURATION_MS = 320;
    private static final int FIRE_FRAME_DURATION_MS = 200;
    private static final Energy[] CALIBRATION_ORDER = {
            Energy.FLAME, Energy.FROST, Energy.VOID, Energy.STAR, Energy.SOLAR, Energy.LUNAR
    };
    private static final Color TEXT = KenneyUiTheme.TEXT_CREAM;
    private static final Color GOOD = new Color(139, 224, 176);
    private static final Color BAD = new Color(255, 143, 154);

    private final ParadoxEngine engine;
    private final CoopViewRole role;
    private final BufferedImage backdrop;
    private final BufferedImage chamber;
    private final BufferedImage phaseTwoBackground;
    private final BufferedImage alienFightBackground;
    private final BufferedImage alienSprite;
    private final BufferedImage[][] slicedSprites;
    private final BufferedImage[] fireSprites;
    private final JLayeredPane layers = new JLayeredPane();
    private final JPanel background;
    private final JPanel stage;
    private final JLabel titleBanner;
    private final Timer animation;
    private final long openedAtNanos = System.nanoTime();
    private final Runnable changeListener;
    private final BiConsumer<Path, Runnable> cutsceneLauncher;
    private final ParadoxEngineScreenHost screenHost;
    private boolean openingAnimationPlayed;
    private boolean victoryAnimationPlayed;
    private boolean embeddedInMainWindow;
    private ParadoxEngine.Phase displayedPhase;
    private long fireShotStartedAtMs = -1;
    private int displayedBattleHits;
    private Timer victoryCutsceneTimer;

    // Shared chrome
    private final JLabel phasePlaque;
    private final JTextArea instructions;
    private final JLabel phaseFeedback;
    private final JPanel phasePanel;
    private final JButton phaseActionButton;
    private final JButton resetPhaseButton;
    private final JButton exitButton;
    private final JButton returnToGameButton;
    private final JPanel waitingOverlay;
    private final JLabel waitingTitle;
    private final JLabel waitingBody;

    // Phase 1
    private final GridView gridView = new GridView();

    // Phase 2
    private final JSlider[] thresholdSliders = new JSlider[Energy.values().length];
    private final JSpinner[] thresholdSpinners = new JSpinner[Energy.values().length];
    private boolean updatingCalibrationControls;

    // Phase 3
    private final BattleView battleView;
    private final JLabel sequenceLabel = label(" ", 40f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
    private final JLabel windowLabel = label(" ", 20f, Font.BOLD, TEXT);
    /** The commander's 5-minute clock. */
    private final JLabel timerLabel = label(" ", 18f, Font.BOLD, TEXT);
    private final JButton undoButton = KenneyUiTheme.createPixelButton("Undo", 24, 20, 110, 40);
    private final JButton restartButton = KenneyUiTheme.createPixelButton("Restart", 142, 20, 170, 40);
    private final JLabel outcomeLabel = label(" ", 19f, Font.BOLD, TEXT);
    private final AnswerCard kingOneCard;
    private final AnswerCard kingTwoCard;

    public ParadoxEngineDialog(JFrame owner, ParadoxEngine engine, CoopViewRole role,
                               BiConsumer<Path, Runnable> cutsceneLauncher,
                               ParadoxEngineScreenHost screenHost) {
        super(owner, "05 - The Paradox Engine", true);
        this.engine = Objects.requireNonNull(engine, "engine");
        this.role = Objects.requireNonNull(role, "role");
        this.cutsceneLauncher = Objects.requireNonNull(cutsceneLauncher, "cutsceneLauncher");
        this.screenHost = screenHost;
        this.displayedPhase = engine.phase();
        this.backdrop = AssetImageLoader.loadRaw(Path.of("resources", "Assets", "background",
                role == CoopViewRole.KING_2 ? "realm_2" : "realm_1", "7.jfif"));
        this.chamber = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "chamber.jfif")),
                "Unable to load Paradox Engine phase-one background");
        this.phaseTwoBackground = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "puzzle5_2.jfif")),
                "Unable to load Paradox Engine phase-two background");
        this.alienFightBackground = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "alien_fight.jfif")),
                "Unable to load Paradox Engine fight background");
        BufferedImage spriteSheet = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "symbols_energies.jfif")),
                "Unable to load Paradox Engine symbols and energies");
        this.slicedSprites = sliceSpriteSheet(spriteSheet);
        BufferedImage fireSheet = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "ui", "fire.jfif")),
                "Unable to load Paradox Engine fire sprites");
        this.fireSprites = sliceFireSpriteSheet(fireSheet);
        BufferedImage alienSheet = Objects.requireNonNull(AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "characters", "alien.jfif")),
                "Unable to load alien sprite");
        this.alienSprite = scaleBossSprite(SpriteSheetSlicer.extractTransparentSprite(alienSheet));

        setMinimumSize(new Dimension(900, 560));
        if (owner != null) {
            setSize(owner.getWidth(), Math.max(560, owner.getHeight() - 48));
            setLocationRelativeTo(owner);
        } else {
            setSize(STAGE_W, STAGE_H - 48);
            setLocationRelativeTo(null);
        }
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        background = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintBackdrop((Graphics2D) graphics, getWidth(), getHeight());
            }
        };
        setContentPane(background);
        background.add(layers);
        stage = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                BufferedImage phaseBackground = phaseBackground();
                if (phaseBackground != null) {
                    Graphics2D g2 = (Graphics2D) graphics.create();
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g2.drawImage(phaseBackground, 0, 0, getWidth(), getHeight(), null);
                    g2.dispose();
                }
            }
        };
        stage.setOpaque(false);
        stage.setBounds(0, 0, STAGE_W, STAGE_H);
        layers.add(stage, JLayeredPane.DEFAULT_LAYER);

        // --- chrome ---
        titleBanner = KenneyUiTheme.createTitleBanner("05 - The Paradox Engine", 420, 3, 440, 42, 18);
        stage.add(titleBanner);
        phasePlaque = label(" ", 16f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
        phasePlaque.setBorder(new EmptyBorder(6, 4, 6, 4));
        instructions = new JTextArea();
        instructions.setEditable(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        instructions.setOpaque(false);
        instructions.setForeground(TEXT);
        instructions.setFont(KenneyUiTheme.font(Font.PLAIN, 16f));
        instructions.setBorder(new EmptyBorder(10, 10, 10, 10));
        phaseFeedback = label(" ", 15f, Font.BOLD, TEXT);
        phaseActionButton = KenneyUiTheme.createPixelButton("Engage", 0, 0, 116, 50);
        phaseActionButton.addActionListener(event -> {
            if (engine.phase() == ParadoxEngine.Phase.GRID) {
                engine.engage(actingKing());
            } else if (engine.phase() == ParadoxEngine.Phase.CALIBRATION) {
                engine.channel(actingKing());
            }
        });
        resetPhaseButton = KenneyUiTheme.createPixelButton("Restart", 0, 0, 116, 50);
        resetPhaseButton.addActionListener(event -> restartPhase());
        exitButton = KenneyUiTheme.createPixelButton("Exit", 0, 0, 84, 50);
        exitButton.addActionListener(event -> dispose());
        returnToGameButton = KenneyUiTheme.createPixelButton("Return", 0, 0, 112, 38);
        returnToGameButton.addActionListener(event -> returnToGame());
        phasePanel = createPhasePanel();
        phasePanel.setBounds(toStageRect(20, 118, 900, 1340));
        stage.add(phasePanel);
        installCommandControls();

        // --- phase views ---
        buildGridView();
        buildCalibrationView();
        battleView = new BattleView();
        kingOneCard = new AnswerCard(PlayerId.PLAYER_A, 150);
        kingTwoCard = new AnswerCard(PlayerId.PLAYER_B, 730);
        buildBattleView();
        stage.setComponentZOrder(phasePanel, 0);
        stage.setComponentZOrder(undoButton, 1);
        stage.setComponentZOrder(restartButton, 2);
        stage.setComponentZOrder(returnToGameButton, 3);

        // --- waiting overlay ---
        waitingOverlay = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(8, 10, 18, 175));
                g2.fillRect(0, 0, getWidth(), getHeight());
                Rectangle panel = stageRect(290, 270, 700, 170);
                KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS,
                        panel.x, panel.y, panel.width, panel.height);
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
                layoutStage();
            }
        });
        layers.setBounds(0, 0, STAGE_W, STAGE_H);
        layoutStage();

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
                if (victoryCutsceneTimer != null) {
                    victoryCutsceneTimer.stop();
                }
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
        undoButton.setBounds(18, 8, 104, 38);
        undoButton.setToolTipText("Take back your last placement or setting (Ctrl+Z)");
        undoButton.addActionListener(event -> undo());
        restartButton.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
        restartButton.setBounds(130, 8, 154, 38);
        restartButton.setToolTipText("Start the current phase again for both kings");
        restartButton.addActionListener(event -> restartPhase());
        stage.add(undoButton);
        stage.add(restartButton);
        stage.add(returnToGameButton);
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
            case GRID -> "Empty all six terminals for both kings?";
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
        boolean battle = engine.phase() == ParadoxEngine.Phase.COMMANDER
                || engine.phase() == ParadoxEngine.Phase.DEFEATED;
        boolean active = engine.bothPresent() && !engine.isSolved();
        undoButton.setVisible(engine.supportsUndo());
        undoButton.setEnabled(active && canUndoHere());
        restartButton.setVisible(battle && !engine.isSolved());
        restartButton.setEnabled(battle && active);
        resetPhaseButton.setEnabled(!battle && active);
    }

    /** The king a shared action (Engage, Channel) is made for: this laptop's king, or King 1. */
    private PlayerId actingKing() {
        return role.player() != null ? role.player() : PlayerId.PLAYER_A;
    }

    // ------------------------------------------------------------------------------------
    // Building the phase views
    // ------------------------------------------------------------------------------------

    private JPanel createPhasePanel() {
        JPanel panel = new JPanel(new java.awt.BorderLayout(0, 9)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(7, 15, 23, 222));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g2.setColor(new Color(81, 202, 217, 180));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));
        phasePlaque.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(phasePlaque, java.awt.BorderLayout.NORTH);

        JScrollPane instructionScroll = new JScrollPane(instructions);
        instructionScroll.setBorder(BorderFactory.createLineBorder(new Color(54, 118, 134)));
        instructionScroll.getViewport().setBackground(new Color(8, 18, 27));
        panel.add(instructionScroll, java.awt.BorderLayout.CENTER);

        JPanel footer = new JPanel(new java.awt.BorderLayout(0, 6));
        footer.setOpaque(false);
        footer.add(phaseFeedback, java.awt.BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
        buttons.setOpaque(false);
        buttons.add(phaseActionButton);
        buttons.add(resetPhaseButton);
        buttons.add(exitButton);
        footer.add(buttons, java.awt.BorderLayout.SOUTH);
        panel.add(footer, java.awt.BorderLayout.SOUTH);
        return panel;
    }

    private void layoutStage() {
        int contentWidth = background.getWidth();
        int contentHeight = background.getHeight();
        if (contentWidth <= 1 || contentHeight <= 1) {
            return;
        }
        double scale = Math.min(contentWidth / (double) STAGE_W, contentHeight / (double) STAGE_H);
        int width = Math.max(1, (int) Math.round(STAGE_W * scale));
        int height = Math.max(1, (int) Math.round(STAGE_H * scale));
        layers.setBounds((contentWidth - width) / 2, (contentHeight - height) / 2, width, height);
        stage.setBounds(0, 0, width, height);
        titleBanner.setBounds(stageRect(420, 3, 440, 42));
        phasePanel.setBounds(toStageRect(20, 118, 780, 1340));
        layoutPhaseButtons();
        undoButton.setBounds(stageRect(18, 8, 104, 38));
        restartButton.setBounds(stageRect(130, 8, 154, 38));
        returnToGameButton.setBounds(stageRect(1140, 8, 120, 38));
        gridView.setBounds(0, 0, width, height);
        for (int row = 0; row < CALIBRATION_ORDER.length; row++) {
            Energy energy = CALIBRATION_ORDER[row];
            Rectangle rowBounds = calibrationRowBounds(row);
            thresholdSliders[energy.ordinal()].setBounds(rowBounds.x, rowBounds.y,
                    rowBounds.width, rowBounds.height);
            Rectangle counterBounds = calibrationCounterBounds(row);
            thresholdSpinners[energy.ordinal()].setBounds(counterBounds);
        }
        battleView.setBounds(stageRect(0, 120, STAGE_W, 340));
        sequenceLabel.setBounds(stageRect(240, 452, 800, 54));
        timerLabel.setBounds(stageRect(940, 82, 330, 32));
        windowLabel.setBounds(stageRect(240, 588, 800, 30));
        outcomeLabel.setBounds(stageRect(290, 624, 700, 30));
        kingOneCard.setBounds(stageRect(150, 510, 400, 74));
        kingTwoCard.setBounds(stageRect(730, 510, 400, 74));
        kingOneCard.doLayout();
        kingTwoCard.doLayout();
        waitingOverlay.setBounds(0, 0, width, height);
        waitingTitle.setBounds(stageRect(300, 300, 680, 40));
        waitingBody.setBounds(stageRect(300, 360, 680, 34));
        stage.revalidate();
        stage.repaint();
    }

    private void layoutPhaseButtons() {
        double scale = Math.min(1.0, (phasePanel.getWidth() - 40) / 356.0);
        phaseActionButton.setPreferredSize(new Dimension(
                (int) Math.round(132 * scale), (int) Math.round(52 * scale)));
        resetPhaseButton.setPreferredSize(new Dimension(
                (int) Math.round(132 * scale), (int) Math.round(52 * scale)));
        exitButton.setPreferredSize(new Dimension(
                (int) Math.round(92 * scale), (int) Math.round(52 * scale)));
        float fontSize = (float) Math.max(12, 18 * scale);
        phaseActionButton.setFont(KenneyUiTheme.font(Font.BOLD, fontSize));
        resetPhaseButton.setFont(KenneyUiTheme.font(Font.BOLD, fontSize));
        exitButton.setFont(KenneyUiTheme.font(Font.BOLD, fontSize));
    }

    private Rectangle stageRect(int x, int y, int width, int height) {
        double scaleX = (double) stage.getWidth() / STAGE_W;
        double scaleY = (double) stage.getHeight() / STAGE_H;
        return new Rectangle(
                (int) Math.round(x * scaleX),
                (int) Math.round(y * scaleY),
                Math.max(1, (int) Math.round(width * scaleX)),
                Math.max(1, (int) Math.round(height * scaleY)));
    }

    static BufferedImage[][] sliceSpriteSheet(BufferedImage sheet) {
        BufferedImage[][] sprites = new BufferedImage[2][SYMBOL_SPRITE_CROPS.length];
        for (int column = 0; column < SYMBOL_SPRITE_CROPS.length; column++) {
            sprites[0][column] = extractSprite(sheet, SYMBOL_SPRITE_CROPS[column]);
            sprites[1][column] = extractSprite(sheet, ENERGY_SPRITE_CROPS[column]);
        }
        return sprites;
    }

    static BufferedImage[] sliceFireSpriteSheet(BufferedImage sheet) {
        BufferedImage[] sprites = new BufferedImage[FIRE_SPRITE_CROPS.length];
        for (int frame = 0; frame < FIRE_SPRITE_CROPS.length; frame++) {
            int[] crop = FIRE_SPRITE_CROPS[frame];
            double scaleX = (double) sheet.getWidth() / SOURCE_WIDTH;
            double scaleY = (double) sheet.getHeight() / SOURCE_HEIGHT;
            int x = (int) Math.round(crop[0] * scaleX);
            int y = (int) Math.round(crop[1] * scaleY);
            int right = (int) Math.round((crop[0] + crop[2]) * scaleX);
            int bottom = (int) Math.round((crop[1] + crop[3]) * scaleY);
            BufferedImage sprite = sheet.getSubimage(x, y, right - x, bottom - y);
            sprites[frame] = SpriteSheetSlicer.trimTransparentBounds(
                    SpriteSheetSlicer.removeCheckerboardBackground(sprite));
        }
        return sprites;
    }

    private static BufferedImage scaleBossSprite(BufferedImage sprite) {
        return AssetImageLoader.scaleByFactor(sprite, 290.0 / Math.max(1, sprite.getHeight()));
    }

    private static BufferedImage extractSprite(BufferedImage sheet, int[] sourceCrop) {
        double scaleX = (double) sheet.getWidth() / SOURCE_WIDTH;
        double scaleY = (double) sheet.getHeight() / SOURCE_HEIGHT;
        int x = (int) Math.round(sourceCrop[0] * scaleX);
        int y = (int) Math.round(sourceCrop[1] * scaleY);
        int right = (int) Math.round((sourceCrop[0] + sourceCrop[2]) * scaleX);
        int bottom = (int) Math.round((sourceCrop[1] + sourceCrop[3]) * scaleY);
        BufferedImage transparent = SpriteSheetSlicer.removeCheckerboardBackground(
                sheet.getSubimage(x, y, right - x, bottom - y));
        for (int py = 0; py < transparent.getHeight(); py++) {
            for (int px = 0; px < transparent.getWidth(); px++) {
                int argb = transparent.getRGB(px, py);
                int brightest = Math.max((argb >> 16) & 0xFF,
                        Math.max((argb >> 8) & 0xFF, argb & 0xFF));
                if ((argb >>> 24) == 0 || brightest <= BLACK_BACKGROUND_THRESHOLD) {
                    transparent.setRGB(px, py, 0x00000000);
                }
            }
        }
        return SpriteSheetSlicer.trimTransparentBounds(transparent);
    }

    private Rectangle toStageRect(int x, int y, int width, int height) {
        double scaleX = (double) stage.getWidth() / SOURCE_WIDTH;
        double scaleY = (double) stage.getHeight() / SOURCE_HEIGHT;
        return new Rectangle(
                (int) Math.round(x * scaleX),
                (int) Math.round(y * scaleY),
                Math.max(1, (int) Math.round(width * scaleX)),
                Math.max(1, (int) Math.round(height * scaleY)));
    }

    private BufferedImage phaseBackground() {
        return switch (engine.phase()) {
            case GRID -> chamber;
            case CALIBRATION -> phaseTwoBackground;
            case COMMANDER, DEFEATED -> alienFightBackground;
        };
    }

    private void buildGridView() {
        gridView.setBounds(0, 0, STAGE_W, STAGE_H);
        gridView.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
                    gridView.beginDrag(event.getPoint());
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                gridView.finishDrag(event.getPoint());
            }
        });
        gridView.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent event) {
                gridView.updateDrag(event.getPoint());
            }
        });
        stage.add(gridView);
    }

    private void buildCalibrationView() {
        for (int row = 0; row < CALIBRATION_ORDER.length; row++) {
            Energy energy = CALIBRATION_ORDER[row];
            boolean mine = role.shows(EnergyCalibration.ownerOf(energy));
            JSlider slider = createCalibrationSlider(FinaleArt.energyColor(energy));
            JSpinner spinner = createCalibrationSpinner(FinaleArt.energyColor(energy));
            thresholdSliders[energy.ordinal()] = slider;
            thresholdSpinners[energy.ordinal()] = spinner;

            slider.addChangeListener(event -> {
                if (updatingCalibrationControls) {
                    return;
                }
                updatingCalibrationControls = true;
                spinner.setValue(slider.getValue());
                updatingCalibrationControls = false;
                if (!slider.getValueIsAdjusting()) {
                    engine.setThreshold(energy, slider.getValue());
                }
            });
            spinner.addChangeListener(event -> {
                if (updatingCalibrationControls) {
                    return;
                }
                int value = (int) spinner.getValue();
                updatingCalibrationControls = true;
                slider.setValue(value);
                updatingCalibrationControls = false;
                engine.setThreshold(energy, value);
            });
            slider.setEnabled(mine);
            spinner.setEnabled(mine);
            slider.setBounds(calibrationRowBounds(row));
            spinner.setBounds(calibrationCounterBounds(row));
            stage.add(slider);
            stage.add(spinner);
        }
    }

    private Rectangle calibrationRowBounds(int row) {
        return toStageRect(1310, CALIBRATION_ROW_Y[row] - 55, 920, 110);
    }

    private Rectangle calibrationCounterBounds(int row) {
        return toStageRect(2290, CALIBRATION_ROW_Y[row] - 45, 230, 90);
    }

    private JSlider createCalibrationSlider(Color accent) {
        JSlider slider = new JSlider(EnergyCalibration.MIN, EnergyCalibration.MAX, EnergyCalibration.MIN);
        slider.setOpaque(false);
        slider.setBorder(BorderFactory.createEmptyBorder());
        slider.setSnapToTicks(false);
        slider.setMinorTickSpacing(1);
        slider.setPaintTicks(false);
        slider.setFocusable(true);
        slider.setUI(new BasicSliderUI(slider) {
            @Override
            public void paintTrack(Graphics graphics) {
            }

            @Override
            public void paintFocus(Graphics graphics) {
            }

            @Override
            protected Dimension getThumbSize() {
                return new Dimension(20, 42);
            }

            @Override
            public void paintThumb(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                int centerX = thumbRect.x + thumbRect.width / 2;
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 120));
                g2.fillRoundRect(centerX - 5, thumbRect.y + 2, 10, thumbRect.height - 4, 8, 8);
                g2.setColor(accent);
                g2.drawRoundRect(centerX - 5, thumbRect.y + 2, 10, thumbRect.height - 4, 8, 8);
                g2.dispose();
            }
        });
        return slider;
    }

    private JSpinner createCalibrationSpinner(Color accent) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(
                EnergyCalibration.MIN, EnergyCalibration.MIN, EnergyCalibration.MAX, 1));
        spinner.setOpaque(false);
        spinner.setBorder(BorderFactory.createEmptyBorder());
        JFormattedTextField valueField =
                ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
        valueField.setOpaque(false);
        valueField.setBorder(BorderFactory.createEmptyBorder());
        valueField.setBackground(new Color(6, 10, 19, 220));
        valueField.setHorizontalAlignment(SwingConstants.CENTER);
        valueField.setForeground(accent);
        valueField.setCaretColor(accent);
        valueField.setFont(KenneyUiTheme.font(Font.BOLD, 26f));
        for (java.awt.Component component : spinner.getComponents()) {
            if (component instanceof JButton button) {
                button.setOpaque(false);
                button.setContentAreaFilled(false);
                button.setBorderPainted(false);
                button.setForeground(accent);
                button.setFocusable(false);
            }
        }
        return spinner;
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

    // ------------------------------------------------------------------------------------
    // Refreshing from the model
    // ------------------------------------------------------------------------------------

    private void refresh() {
        ParadoxEngine.Phase phase = engine.phase();
        boolean openingTransition = displayedPhase == ParadoxEngine.Phase.CALIBRATION
                && phase == ParadoxEngine.Phase.COMMANDER && !openingAnimationPlayed;
        boolean victoryTransition = displayedPhase != ParadoxEngine.Phase.DEFEATED
                && phase == ParadoxEngine.Phase.DEFEATED && !victoryAnimationPlayed;
        displayedPhase = phase;
        boolean waiting = !engine.bothPresent() && !engine.isSolved();
        PlayerId partner = role.partner();
        waitingOverlay.setVisible(waiting && partner != null);
        if (partner != null) {
            waitingTitle.setText("Waiting for " + CoopPuzzleModel.kingName(partner) + " to reach the vault gate...");
        }

        gridView.setVisible(phase == ParadoxEngine.Phase.GRID);
        boolean calibration = phase == ParadoxEngine.Phase.CALIBRATION;
        boolean battle = phase == ParadoxEngine.Phase.COMMANDER || phase == ParadoxEngine.Phase.DEFEATED;
        updateCommandControls();
        for (var component : List.of(battleView, sequenceLabel, windowLabel, outcomeLabel, kingOneCard, kingTwoCard)) {
            component.setVisible(battle);
        }
        timerLabel.setVisible(phase == ParadoxEngine.Phase.COMMANDER);
        phasePanel.setVisible(!battle);

        switch (phase) {
            case GRID -> {
                phasePlaque.setText("PHASE 1 OF 3  -  THE ALIEN LOGIC GRID");
                showNotes(LogicGrid.KING_1_CLUES.stream().map(LogicGrid.Clue::text).toList(),
                        LogicGrid.KING_2_CLUES.stream().map(LogicGrid.Clue::text).toList(),
                        "Engine Notes", "Each symbol and energy is used once.",
                        "You set the symbols. King 2 sets the energies and holds the other notes.",
                        "You set the energies. King 1 sets the symbols and holds the other notes.");
                phaseActionButton.setText("Engage");
                phaseFeedback.setForeground(engine.gridRejects() > 0 ? BAD : TEXT);
                phaseFeedback.setText(engine.gridRejects() > 0
                        ? "The engine rejects the arrangement (" + engine.gridRejects() + ")."
                        : "Fill all six terminals, then engage.");
            }
            case CALIBRATION -> {
                phasePlaque.setText("PHASE 2 OF 3  -  ENERGY CALIBRATION");
                showNotes(EnergyCalibration.KING_1_EQUATIONS.stream().map(EnergyCalibration.Equation::text).toList(),
                        EnergyCalibration.KING_2_EQUATIONS.stream().map(EnergyCalibration.Equation::text).toList(),
                        "Calibration Readings", "All six thresholds must be exact.",
                        "You work the top three controls: Flame, Frost and Void.",
                        "You work the bottom three controls: Star, Solar and Lunar.");
                phaseActionButton.setText("Channel");
                phaseFeedback.setForeground(engine.calibrationRejects() > 0 ? BAD : TEXT);
                phaseFeedback.setText(engine.calibrationRejects() > 0
                        ? "Not enough power: the gate stays shut (" + engine.calibrationRejects() + ")."
                        : "Set all six thresholds, then channel the power.");
                updatingCalibrationControls = true;
                for (Energy energy : Energy.values()) {
                    JSlider slider = thresholdSliders[energy.ordinal()];
                    JSpinner spinner = thresholdSpinners[energy.ordinal()];
                    slider.setVisible(true);
                    spinner.setVisible(true);
                    if (!slider.getValueIsAdjusting()) {
                        slider.setValue(engine.threshold(energy));
                    }
                    spinner.setValue(engine.threshold(energy));
                }
                updatingCalibrationControls = false;
            }
            case COMMANDER, DEFEATED -> {
                phasePlaque.setText(phase == ParadoxEngine.Phase.DEFEATED
                        ? "THE COMMANDER FALLS!" : "PHASE 3 OF 3  -  THE ALIEN COMMANDER");
                refreshBattleTexts();
            }
        }
        for (Energy energy : Energy.values()) {
            thresholdSliders[energy.ordinal()].setVisible(calibration);
            thresholdSpinners[energy.ordinal()].setVisible(calibration);
        }
        returnToGameButton.setVisible(embeddedInMainWindow && battle);
        boolean active = !waiting;
        phaseActionButton.setEnabled(active && !battle);
        gridView.setInteractionEnabled(active);

        if (openingTransition) {
            openingAnimationPlayed = true;
            playCutscene(AnimationScreen.animationPath("chamber_opened.mp4"), false);
        } else if (victoryTransition) {
            victoryAnimationPlayed = true;
            long fireElapsed = System.currentTimeMillis() - fireShotStartedAtMs;
            int delay = fireShotStartedAtMs < 0 ? 0
                    : (int) Math.max(0, FIRE_FLIGHT_DURATION_MS + FIRE_IMPACT_DURATION_MS - fireElapsed);
            if (delay == 0) {
                playCutscene(AnimationScreen.animationPath("freed.mp4"), true);
            } else {
                victoryCutsceneTimer = new Timer(delay, event -> {
                    victoryCutsceneTimer = null;
                    if (isDisplayable() && engine.isSolved()) {
                        playCutscene(AnimationScreen.animationPath("freed.mp4"), true);
                    }
                });
                victoryCutsceneTimer.setRepeats(false);
                victoryCutsceneTimer.start();
            }
        }
        background.repaint();
        stage.repaint();
    }

    private void playCutscene(Path videoPath, boolean autoContinueOnEnd) {
        animation.stop();
        if (screenHost == null) {
            setVisible(false);
            SwingUtilities.invokeLater(() -> cutsceneLauncher.accept(videoPath, () -> {
                refresh();
                animation.start();
                setVisible(true);
            }));
            return;
        }
        if (!embeddedInMainWindow) {
            setVisible(false);
        }
        SwingUtilities.invokeLater(() -> screenHost.playCutscene(videoPath, autoContinueOnEnd, () -> {
            if (!embeddedInMainWindow) {
                setContentPane(new JPanel(null));
                embeddedInMainWindow = true;
            }
            refresh();
            animation.start();
            screenHost.showPuzzleScreen(background);
        }));
    }

    private void returnToGame() {
        if (screenHost != null && embeddedInMainWindow) {
            screenHost.closePuzzleScreen(background);
        }
        dispose();
    }

    private void showNotes(List<String> kingOne, List<String> kingTwo, String title, String footer,
                           String kingOneHint, String kingTwoHint) {
        StringBuilder text = new StringBuilder(title).append("\n\n");
        switch (role) {
            case KING_1 -> {
                appendClues(text, "King 1's notes", kingOne);
                text.append("\n\n").append(kingOneHint);
            }
            case KING_2 -> {
                appendClues(text, "King 2's notes", kingTwo);
                text.append("\n\n").append(kingTwoHint);
            }
            case BOTH -> {
                appendClues(text, "King 1's notes", kingOne);
                text.append("\n\n");
                appendClues(text, "King 2's notes", kingTwo);
            }
        }
        text.append("\n\n").append(footer);
        if (engine.phase() == ParadoxEngine.Phase.GRID) {
            text.append("\n\nKing 1 places symbols; King 2 places energies. Positions run left-to-right "
                    + "across the top row, then left-to-right across the bottom row.");
        } else if (engine.phase() == ParadoxEngine.Phase.CALIBRATION) {
            text.append("\n\nUse the sliders or enter whole-number values from ")
                    .append(EnergyCalibration.MIN).append(" to ").append(EnergyCalibration.MAX).append('.');
        }
        instructions.setText(text.toString());
        instructions.setCaretPosition(0);
    }

    private static void appendClues(StringBuilder text, String heading, List<String> clues) {
        text.append(heading).append(":\n");
        for (String clue : clues) {
            text.append("- ").append(clue).append('\n');
        }
    }

    private void refreshBattleTexts() {
        CommanderBattle battle = engine.battle();
        long now = System.currentTimeMillis();
        if (battle.hits() > displayedBattleHits) {
            displayedBattleHits = battle.hits();
            fireShotStartedAtMs = now;
            SoundManager.getInstance().playSFX(SoundPaths.SFX_FIRE_ATTACK);
        } else if (battle.hits() < displayedBattleHits) {
            displayedBattleHits = battle.hits();
            fireShotStartedAtMs = -1;
        }
        if (engine.isSolved()) {
            sequenceLabel.setText("The shield shatters!");
            windowLabel.setText(" ");
            outcomeLabel.setForeground(GOOD);
            outcomeLabel.setText("The commander falls. The princess is free!");
        } else {
            long timeLeft = engine.commanderTimeRemainingMs();
            timerLabel.setForeground(timeLeft < 60_000 ? BAD : KenneyUiTheme.TEXT_GOLD);
            timerLabel.setText(String.format("Shield resets in %d:%02d",
                    timeLeft / 60_000, timeLeft / 1000 % 60));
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
        boolean puzzlePhase = phaseBackground() != null;
        if (!puzzlePhase && backdrop != null) {
            double scale = Math.max(width / (double) backdrop.getWidth(), height / (double) backdrop.getHeight());
            int w = (int) (backdrop.getWidth() * scale);
            int h = (int) (backdrop.getHeight() * scale);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(backdrop, (width - w) / 2, (height - h) / 2, w, h, null);
        }
        boolean battle = engine.phase() == ParadoxEngine.Phase.COMMANDER || engine.isSolved();
        if (!puzzlePhase) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, battle ? 0.35f : 0.55f));
            g2.setColor(new Color(6, 8, 16));
            g2.fillRect(0, 0, width, height);
            g2.setComposite(AlphaComposite.SrcOver);
        }
    }

    // ------------------------------------------------------------------------------------
    // Components
    // ------------------------------------------------------------------------------------

    /** Main-branch drag-and-drop layout, backed by the cooperative six-terminal model. */
    private final class GridView extends JPanel {
        private Glyph draggingGlyph;
        private Energy draggingEnergy;
        private int draggedFromSlot = -1;
        private Point dragPoint;
        private boolean interactionEnabled;

        GridView() {
            setOpaque(false);
        }

        void setInteractionEnabled(boolean enabled) {
            interactionEnabled = enabled;
            if (!enabled) {
                draggingGlyph = null;
                draggingEnergy = null;
                draggedFromSlot = -1;
                dragPoint = null;
            }
        }

        void beginDrag(Point point) {
            if (!interactionEnabled || engine.phase() != ParadoxEngine.Phase.GRID) {
                return;
            }
            if (role.shows(PlayerId.PLAYER_A)) {
                for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                    if (engine.glyphAt(i) != null && symbolTarget(i).contains(point)) {
                        draggingGlyph = engine.glyphAt(i);
                        draggedFromSlot = i;
                        dragPoint = point;
                        repaint();
                        return;
                    }
                }
                for (Glyph glyph : Glyph.values()) {
                    if (!isGlyphPlaced(glyph) && symbolTrayBounds(glyph).contains(point)) {
                        draggingGlyph = glyph;
                        dragPoint = point;
                        repaint();
                        return;
                    }
                }
            }
            if (role.shows(PlayerId.PLAYER_B)) {
                for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                    if (engine.energyAt(i) != null && energyTarget(i).contains(point)) {
                        draggingEnergy = engine.energyAt(i);
                        draggedFromSlot = i;
                        dragPoint = point;
                        repaint();
                        return;
                    }
                }
                for (Energy energy : Energy.values()) {
                    if (!isEnergyPlaced(energy) && energyTrayBounds(energy).contains(point)) {
                        draggingEnergy = energy;
                        dragPoint = point;
                        repaint();
                        return;
                    }
                }
            }
        }

        void updateDrag(Point point) {
            if (draggingGlyph != null || draggingEnergy != null) {
                dragPoint = point;
                repaint();
            }
        }

        void finishDrag(Point point) {
            if (draggingGlyph != null) {
                int target = findSymbolTarget(point);
                if (target >= 0 && !isGlyphPlacedElsewhere(draggingGlyph, target, draggedFromSlot)) {
                    if (draggedFromSlot >= 0 && draggedFromSlot != target) {
                        engine.setGlyph(draggedFromSlot, null);
                    }
                    engine.setGlyph(target, draggingGlyph);
                }
            } else if (draggingEnergy != null) {
                int target = findEnergyTarget(point);
                if (target >= 0 && !isEnergyPlacedElsewhere(draggingEnergy, target, draggedFromSlot)) {
                    if (draggedFromSlot >= 0 && draggedFromSlot != target) {
                        engine.setEnergy(draggedFromSlot, null);
                    }
                    engine.setEnergy(target, draggingEnergy);
                }
            }
            draggingGlyph = null;
            draggingEnergy = null;
            draggedFromSlot = -1;
            dragPoint = null;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                drawTarget(g2, symbolTarget(i), FinaleArt.CYAN);
                drawTarget(g2, energyTarget(i), FinaleArt.GOLD);
                Glyph glyph = engine.glyphAt(i);
                Energy energy = engine.energyAt(i);
                if (glyph != null && !(draggedFromSlot == i && draggingGlyph != null)) {
                    drawGlyph(g2, glyph, centeredBounds(
                            SLOT_CENTER_X[i], SLOT_CENTER_Y[i], 220, 220));
                }
                if (energy != null && !(draggedFromSlot == i && draggingEnergy != null)) {
                    Point center = energyCenter(i);
                    drawEnergy(g2, energy, centeredBounds(center.x, center.y, 150, 180));
                }
            }

            if (role.shows(PlayerId.PLAYER_A)) {
                for (Glyph glyph : Glyph.values()) {
                    drawTrayPiece(g2, glyph, symbolTrayBounds(glyph), isGlyphPlaced(glyph));
                }
            }
            if (role.shows(PlayerId.PLAYER_B)) {
                for (Energy energy : Energy.values()) {
                    drawTrayPiece(g2, energy, energyTrayBounds(energy), isEnergyPlaced(energy));
                }
            }
            if (dragPoint != null && draggingGlyph != null) {
                drawGlyph(g2, draggingGlyph, centeredScreenBounds(dragPoint, 78, 78));
            } else if (dragPoint != null && draggingEnergy != null) {
                drawEnergy(g2, draggingEnergy, centeredScreenBounds(dragPoint, 58, 76));
            }
            g2.dispose();
        }

        private void drawTarget(Graphics2D g2, Rectangle bounds, Color color) {
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 95));
            g2.setStroke(new java.awt.BasicStroke(2f));
            g2.drawOval(bounds.x, bounds.y, bounds.width, bounds.height);
        }

        private void drawTrayPiece(Graphics2D g2, Object item, Rectangle bounds, boolean placed) {
            g2.setColor(placed ? new Color(9, 20, 30, 95) : new Color(8, 19, 28, 180));
            g2.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 12, 12);
            g2.setColor(placed ? new Color(99, 150, 155, 120) : new Color(77, 201, 214, 200));
            g2.drawRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 12, 12);
            if (placed) {
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
                g2.setColor(new Color(161, 191, 201));
                drawCentered(g2, "PLACED", bounds.x + bounds.width / 2, bounds.y + bounds.height - 8,
                        new Color(161, 191, 201));
                return;
            }

            double scale = (double) stage.getWidth() / STAGE_W;
            int spriteWidth = Math.max(1, (int) Math.round(52 * scale));
            int spriteHeight = Math.max(1, (int) Math.round(46 * scale));
            Rectangle spriteBounds = new Rectangle(bounds.x + (bounds.width - spriteWidth) / 2,
                    bounds.y + 2, spriteWidth, spriteHeight);
            if (item instanceof Glyph glyph) {
                drawGlyph(g2, glyph, spriteBounds);
            } else {
                drawEnergy(g2, (Energy) item, spriteBounds);
            }
            g2.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
            g2.setColor(new Color(236, 246, 250));
            drawCentered(g2, item instanceof Glyph glyph ? glyph.label() : ((Energy) item).label(),
                    bounds.x + bounds.width / 2, bounds.y + bounds.height - 7, new Color(236, 246, 250));
        }

        private void drawGlyph(Graphics2D g2, Glyph glyph, Rectangle bounds) {
            drawFitted(g2, slicedSprites[0][glyph.ordinal()], bounds);
        }

        private void drawEnergy(Graphics2D g2, Energy energy, Rectangle bounds) {
            drawFitted(g2, slicedSprites[1][energy.ordinal()], bounds);
        }

        private boolean isGlyphPlaced(Glyph glyph) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (engine.glyphAt(i) == glyph) {
                    return true;
                }
            }
            return false;
        }

        private boolean isEnergyPlaced(Energy energy) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (engine.energyAt(i) == energy) {
                    return true;
                }
            }
            return false;
        }

        private boolean isGlyphPlacedElsewhere(Glyph glyph, int target, int source) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (i != target && i != source && engine.glyphAt(i) == glyph) {
                    return true;
                }
            }
            return false;
        }

        private boolean isEnergyPlacedElsewhere(Energy energy, int target, int source) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (i != target && i != source && engine.energyAt(i) == energy) {
                    return true;
                }
            }
            return false;
        }

        private Rectangle symbolTarget(int slot) {
            return toStageRect(SLOT_CENTER_X[slot] - 140, SLOT_CENTER_Y[slot] - 140, 280, 280);
        }

        private Rectangle energyTarget(int slot) {
            Point center = energyCenter(slot);
            return toStageRect(center.x - 78, center.y - 78, 156, 156);
        }

        private Point energyCenter(int slot) {
            return new Point(SLOT_CENTER_X[slot] + 160, ENERGY_CENTER_Y[slot]);
        }

        private Rectangle symbolTrayBounds(Glyph glyph) {
            return trayBounds(glyph.ordinal(), 1234);
        }

        private Rectangle energyTrayBounds(Energy energy) {
            return trayBounds(energy.ordinal(), 1386);
        }

        private Rectangle trayBounds(int index, int y) {
            int centerX = 1000 + index * 310;
            return toStageRect(centerX - 150, y, 300, 150);
        }

        private int findSymbolTarget(Point point) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (symbolTarget(i).contains(point)) {
                    return i;
                }
            }
            return -1;
        }

        private int findEnergyTarget(Point point) {
            for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                if (energyTarget(i).contains(point)) {
                    return i;
                }
            }
            return -1;
        }

        private Rectangle centeredBounds(int sourceX, int sourceY, int sourceWidth, int sourceHeight) {
            return toStageRect(sourceX - sourceWidth / 2, sourceY - sourceHeight / 2,
                    sourceWidth, sourceHeight);
        }

        private Rectangle centeredScreenBounds(Point center, int width, int height) {
            int scaledWidth = Math.max(1, (int) Math.round(width * stage.getWidth() / (double) STAGE_W));
            int scaledHeight = Math.max(1, (int) Math.round(height * stage.getHeight() / (double) STAGE_H));
            return new Rectangle(center.x - scaledWidth / 2, center.y - scaledHeight / 2,
                    scaledWidth, scaledHeight);
        }
    }

    /** The alien, its shield, and the two kings over the provided fight scene. */
    private final class BattleView extends JPanel {
        BattleView() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.scale(getWidth() / (double) STAGE_W, getHeight() / 340.0);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float pulse = (float) (0.5 + 0.5 * Math.sin((System.nanoTime() - openedAtNanos) / 2.5e8));
            int ground = 320;
            FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player1.jfif", true, 150), 200, ground);
            FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player2.jfif", false, 150), 1080, ground);
            int bossCenter = 640;
            boolean defeated = engine.isSolved();
            long fireElapsed = fireShotStartedAtMs < 0
                    ? FIRE_FLIGHT_DURATION_MS + FIRE_IMPACT_DURATION_MS
                    : System.currentTimeMillis() - fireShotStartedAtMs;
            boolean showAlien = !defeated
                    || fireElapsed < FIRE_FLIGHT_DURATION_MS + FIRE_IMPACT_DURATION_MS;
            if (showAlien) {
                FinaleArt.drawSprite(g2, alienSprite, bossCenter, ground);
            }
            if (!defeated) {
                FinaleArt.drawShield(g2, bossCenter, ground - alienSprite.getHeight() / 2,
                        (int) (alienSprite.getHeight() * 0.62), engine.battle().hits(),
                        CommanderBattle.HITS_TO_WIN, pulse);
            }

            // Shield strength bar
            if (!defeated) {
                int hits = engine.battle().hits();
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
                drawCentered(g2, "Shield", bossCenter, 18, KenneyUiTheme.TEXT_GOLD);
                int pipStart = bossCenter - CommanderBattle.HITS_TO_WIN * 28 / 2;
                for (int i = 0; i < CommanderBattle.HITS_TO_WIN; i++) {
                    g2.setColor(i < CommanderBattle.HITS_TO_WIN - hits ? FinaleArt.CYAN : new Color(40, 46, 60));
                    g2.fillRoundRect(pipStart + i * 28, 26, 24, 12, 6, 6);
                }
            }
            drawFireAttack(g2, ground);
            g2.dispose();
        }

        private void drawFireAttack(Graphics2D g2, int ground) {
            if (fireShotStartedAtMs < 0) {
                return;
            }
            long elapsed = System.currentTimeMillis() - fireShotStartedAtMs;
            int shieldY = ground - alienSprite.getHeight() / 2;
            if (elapsed < FIRE_FLIGHT_DURATION_MS) {
                double progress = elapsed / (double) FIRE_FLIGHT_DURATION_MS;
                int frame = Math.min(fireSprites.length - 3,
                        (int) (elapsed / FIRE_FRAME_DURATION_MS));
                int leftX = 380 + (int) Math.round(progress * 210);
                int rightX = 900 - (int) Math.round(progress * 210);
                Rectangle leftBounds = new Rectangle(leftX - 70, shieldY - 45, 140, 90);
                Rectangle rightBounds = new Rectangle(rightX - 70, shieldY - 45, 140, 90);
                drawFitted(g2, fireSprites[frame], leftBounds);
                drawFittedMirrored(g2, fireSprites[frame], rightBounds);
            } else if (elapsed < FIRE_FLIGHT_DURATION_MS + FIRE_IMPACT_DURATION_MS) {
                int impactFrame = elapsed < FIRE_FLIGHT_DURATION_MS + 120
                        ? fireSprites.length - 2 : fireSprites.length - 1;
                drawFitted(g2, fireSprites[impactFrame],
                        new Rectangle(530, shieldY - 75, 180, 150));
                drawFittedMirrored(g2, fireSprites[impactFrame],
                        new Rectangle(570, shieldY - 75, 180, 150));
            }
        }
    }

    /** One king's answer box (editable only on that king's screen). */
    private final class AnswerCard extends JPanel {
        private final PlayerId king;
        private final JTextField field = PixelFields.textField("?");
        private final JLabel name;
        private final JButton strike;
        private final JLabel status = label(" ", 17f, Font.BOLD, TEXT);

        AnswerCard(PlayerId king, int x) {
            super(null);
            this.king = king;
            setOpaque(false);
            setBounds(x, 510, 400, 74);
            boolean mine = role.shows(king);
            name = label(CoopPuzzleModel.kingName(king), 18f, Font.BOLD, KenneyUiTheme.TEXT_GOLD);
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

        @Override
        public void doLayout() {
            double scaleX = getWidth() / 400.0;
            double scaleY = getHeight() / 74.0;
            name.setBounds(scaleBounds(16, 6, 120, 28, scaleX, scaleY));
            field.setBounds(scaleBounds(16, 34, 140, 34, scaleX, scaleY));
            strike.setBounds(scaleBounds(166, 30, 116, 40, scaleX, scaleY));
            status.setBounds(scaleBounds(role.shows(king) ? 288 : 140, 34,
                    role.shows(king) ? 110 : 250, 34, scaleX, scaleY));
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

    // ------------------------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------------------------

    private static JLabel label(String text, float size, int style, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(KenneyUiTheme.font(style, size));
        label.setForeground(color);
        return label;
    }

    private static void drawFitted(Graphics2D g2, BufferedImage image, Rectangle bounds) {
        double factor = Math.min((double) bounds.width / image.getWidth(),
                (double) bounds.height / image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * factor));
        int height = Math.max(1, (int) Math.round(image.getHeight() * factor));
        int x = bounds.x + (bounds.width - width) / 2;
        int y = bounds.y + (bounds.height - height) / 2;
        g2.drawImage(image, x, y, width, height, null);
    }

    private static void drawFittedMirrored(Graphics2D g2, BufferedImage image, Rectangle bounds) {
        Graphics2D mirrored = (Graphics2D) g2.create();
        mirrored.translate(2 * bounds.x + bounds.width, 0);
        mirrored.scale(-1, 1);
        drawFitted(mirrored, image, bounds);
        mirrored.dispose();
    }

    private static void drawCentered(Graphics2D g2, String text, int cx, int baseline, Color color) {
        int width = g2.getFontMetrics().stringWidth(text);
        g2.setColor(KenneyUiTheme.TEXT_SHADOW);
        g2.drawString(text, cx - width / 2 + 2, baseline + 2);
        g2.setColor(color);
        g2.drawString(text, cx - width / 2, baseline);
    }

    private static Rectangle scaleBounds(int x, int y, int width, int height, double scaleX, double scaleY) {
        return new Rectangle((int) Math.round(x * scaleX), (int) Math.round(y * scaleY),
                Math.max(1, (int) Math.round(width * scaleX)),
                Math.max(1, (int) Math.round(height * scaleY)));
    }

}
