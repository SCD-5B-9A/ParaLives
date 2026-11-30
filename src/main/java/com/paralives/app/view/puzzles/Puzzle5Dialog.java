package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.SpriteSheetSlicer;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Modal interface for the first two phases of Puzzle 5, "The Paradox Engine".
 */
public class Puzzle5Dialog extends JDialog {
    public enum Symbol {
        MOON("Moon", 0),
        CROWN("Crown", 1),
        GEAR("Gear", 2),
        STAR("Star sigil", 3),
        SUN("Sun", 4),
        PEARL("Pearl", 5);

        private final String label;
        private final int sheetColumn;

        Symbol(String label, int sheetColumn) {
            this.label = label;
            this.sheetColumn = sheetColumn;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Energy {
        FLAME("Flame", 0),
        FROST("Frost", 1),
        VOID("Void", 2),
        STAR("Star", 3),
        SOLAR("Solar", 4),
        LUNAR("Lunar", 5);

        private final String label;
        private final int sheetColumn;

        Energy(String label, int sheetColumn) {
            this.label = label;
            this.sheetColumn = sheetColumn;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private enum Phase {
        LOGIC_GRID,
        ENERGY_CALIBRATION
    }

    private static final Path CHAMBER_PATH = Path.of("resources", "Assets", "puzzles", "chamber.jfif");
    private static final Path SYMBOLS_ENERGIES_PATH =
            Path.of("resources", "Assets", "puzzles", "symbols_energies.jfif");
    private static final int SOURCE_WIDTH = 2752;
    private static final int SOURCE_HEIGHT = 1536;
    private static final int BLACK_BACKGROUND_THRESHOLD = 18;
    private static final int MAX_THRESHOLD = 160;
    private static final int SLOT_COUNT = 6;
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
    private static final Color TEXT_LIGHT = new Color(236, 246, 250);
    private static final Color TEXT_MUTED = new Color(161, 191, 201);
    private static final Color CYAN = new Color(91, 225, 232);
    private static final Color GOLD = new Color(248, 198, 111);
    private static final Color GREEN = new Color(139, 224, 176);
    private static final Color RED = new Color(255, 143, 154);
    private static final int[] SLOT_CENTER_X = {1232, 1792, 2350, 1232, 1792, 2350};
    private static final int[] SLOT_CENTER_Y = {384, 384, 384, 954, 954, 954};
    private static final int[] ENERGY_CENTER_Y = {534, 534, 534, 1136, 1136, 1136};
    private static final Energy[] CALIBRATION_ORDER = {
            Energy.SOLAR, Energy.FLAME, Energy.FROST,
            Energy.VOID, Energy.STAR, Energy.LUNAR
    };

    private final Runnable onSolved;
    private final BufferedImage chamber;
    private final BufferedImage[][] slicedSprites;
    private final Symbol[] placedSymbols = new Symbol[SLOT_COUNT];
    private final Energy[] placedEnergies = new Energy[SLOT_COUNT];
    private final JSlider[] thresholdSliders = new JSlider[SLOT_COUNT];
    private final JSpinner[] thresholdSpinners = new JSpinner[SLOT_COUNT];
    private final JPanel[] calibrationCards = new JPanel[SLOT_COUNT];
    private final StageCanvas stageCanvas;
    private final JPanel sidePanel;
    private final JLabel phaseTitle;
    private final JTextArea instructions;
    private final JLabel feedbackLabel;
    private final JButton checkButton;
    private final JButton resetButton;
    private final JButton closeButton;

    private Phase phase = Phase.LOGIC_GRID;
    private boolean phaseTwoComplete;
    private Symbol draggingSymbol;
    private Energy draggingEnergy;
    private int draggedFromSlot = -1;
    private Point dragPoint;

    public Puzzle5Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 05 - The Paradox Engine", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");
        this.chamber = Objects.requireNonNull(AssetImageLoader.loadRaw(CHAMBER_PATH),
                "Unable to load Puzzle 5 chamber background: " + CHAMBER_PATH);
        BufferedImage spriteSheet = Objects.requireNonNull(AssetImageLoader.loadRaw(SYMBOLS_ENERGIES_PATH),
                "Unable to load Puzzle 5 symbol and energy sheet: " + SYMBOLS_ENERGIES_PATH);
        this.slicedSprites = sliceSpriteSheet(spriteSheet);

        Dimension dialogSize = getDialogSize(owner);
        setResizable(true);
        setMinimumSize(new Dimension(Math.min(1080, dialogSize.width),
                Math.min(660, dialogSize.height)));
        setSize(dialogSize);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        stageCanvas = new StageCanvas();
        stageCanvas.setLayout(null);
        setContentPane(stageCanvas);

        phaseTitle = new JLabel("", SwingConstants.CENTER);
        phaseTitle.setForeground(CYAN);
        phaseTitle.setFont(KenneyUiTheme.font(Font.BOLD, 22f));

        instructions = new JTextArea();
        instructions.setEditable(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        instructions.setFont(KenneyUiTheme.font(Font.PLAIN, 16f));
        instructions.setForeground(TEXT_LIGHT);
        instructions.setBackground(new Color(8, 18, 27, 170));
        instructions.setBorder(new EmptyBorder(10, 10, 10, 10));

        feedbackLabel = new JLabel("", SwingConstants.CENTER);
        feedbackLabel.setFont(KenneyUiTheme.font(Font.BOLD, 14f));
        feedbackLabel.setForeground(TEXT_LIGHT);
        feedbackLabel.setOpaque(true);
        feedbackLabel.setBackground(new Color(7, 17, 26, 205));
        feedbackLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(65, 171, 190)),
                BorderFactory.createEmptyBorder(5, 6, 5, 6)));

        checkButton = createButton("Check", 150);
        checkButton.addActionListener(event -> handleCheck());
        resetButton = createButton("Clear", 96);
        resetButton.addActionListener(event -> resetPhase());
        closeButton = createButton("Exit", 78);
        closeButton.addActionListener(event -> closeDialog());

        sidePanel = createSidePanel();
        stageCanvas.add(sidePanel);
        stageCanvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) {
                    beginDrag(event.getPoint());
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                finishDrag(event.getPoint());
            }
        });
        stageCanvas.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent event) {
                if (draggingSymbol != null || draggingEnergy != null) {
                    dragPoint = event.getPoint();
                    stageCanvas.repaint();
                }
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                updateCursor(event.getPoint());
            }
        });
        stageCanvas.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutOverlays();
            }
        });

        updatePhase();
        SwingUtilities.invokeLater(this::layoutOverlays);
    }

    static BufferedImage[][] sliceSpriteSheet(BufferedImage sheet) {
        BufferedImage[][] sprites = new BufferedImage[2][SLOT_COUNT];
        for (int column = 0; column < SLOT_COUNT; column++) {
            sprites[0][column] = extractSprite(sheet, SYMBOL_SPRITE_CROPS[column]);
            sprites[1][column] = extractSprite(sheet, ENERGY_SPRITE_CROPS[column]);
        }
        return sprites;
    }

    private static BufferedImage extractSprite(BufferedImage sheet, int[] sourceCrop) {
        double scaleX = (double) sheet.getWidth() / SOURCE_WIDTH;
        double scaleY = (double) sheet.getHeight() / SOURCE_HEIGHT;
        int x = (int) Math.round(sourceCrop[0] * scaleX);
        int y = (int) Math.round(sourceCrop[1] * scaleY);
        int right = (int) Math.round((sourceCrop[0] + sourceCrop[2]) * scaleX);
        int bottom = (int) Math.round((sourceCrop[1] + sourceCrop[3]) * scaleY);
        BufferedImage crop = sheet.getSubimage(x, y, right - x, bottom - y);
        BufferedImage transparent = SpriteSheetSlicer.removeCheckerboardBackground(crop);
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

    private static Dimension getDialogSize(JFrame owner) {
        GraphicsConfiguration configuration = owner == null
                ? GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getDefaultScreenDevice().getDefaultConfiguration()
                : owner.getGraphicsConfiguration();
        return calculateDialogSize(configuration.getBounds(),
                Toolkit.getDefaultToolkit().getScreenInsets(configuration));
    }

    static Dimension calculateDialogSize(Rectangle screenBounds, Insets screenInsets) {
        int availableWidth = screenBounds.width - screenInsets.left - screenInsets.right;
        int availableHeight = screenBounds.height - screenInsets.top - screenInsets.bottom;
        int width = Math.min(1280, Math.max(1, availableWidth - 32));
        int height = Math.min(720, Math.max(1, availableHeight - 80));
        return new Dimension(width, height);
    }

    public static boolean isValidArrangement(List<Symbol> symbols, List<Energy> energies) {
        if (!isCompletePermutation(symbols, Symbol.values().length, List.of(Symbol.values()))
                || !isCompletePermutation(energies, Energy.values().length, List.of(Energy.values()))) {
            return false;
        }

        int moon = symbols.indexOf(Symbol.MOON);
        int gear = symbols.indexOf(Symbol.GEAR);
        int star = symbols.indexOf(Symbol.STAR);
        int sun = symbols.indexOf(Symbol.SUN);

        return energies.indexOf(Energy.VOID) == SLOT_COUNT - 1
                && energies.indexOf(Energy.FROST) == energies.indexOf(Energy.FLAME) + 1
                && moon > 0
                && star > moon
                && star + 1 == sun
                && gear > moon
                && hasEnergy(symbols, energies, Symbol.MOON, Energy.FLAME)
                && hasEnergy(symbols, energies, Symbol.CROWN, Energy.FROST)
                && hasEnergy(symbols, energies, Symbol.GEAR, Energy.STAR)
                && hasEnergy(symbols, energies, Symbol.STAR, Energy.SOLAR)
                && hasEnergy(symbols, energies, Symbol.SUN, Energy.VOID)
                && hasEnergy(symbols, energies, Symbol.PEARL, Energy.LUNAR);
    }

    public static boolean areThresholdsCorrect(int solar, int flame, int frost,
                                               int voidEnergy, int star, int lunar) {
        if (!isThresholdInRange(solar) || !isThresholdInRange(flame)
                || !isThresholdInRange(frost) || !isThresholdInRange(voidEnergy)
                || !isThresholdInRange(star) || !isThresholdInRange(lunar)) {
            return false;
        }
        return solar == 4
                && frost == solar * 9
                && flame == frost * 2
                && star == flame * 2
                && voidEnergy == star + solar
                && lunar == solar + frost;
    }

    private static boolean isThresholdInRange(int value) {
        return value >= 0 && value <= MAX_THRESHOLD;
    }

    private static <T> boolean isCompletePermutation(List<T> values, int expectedSize,
                                                     List<T> expectedValues) {
        return values != null
                && values.size() == expectedSize
                && new HashSet<>(values).size() == expectedSize
                && values.containsAll(expectedValues);
    }

    private static boolean hasEnergy(List<Symbol> symbols, List<Energy> energies,
                                     Symbol symbol, Energy energy) {
        int position = symbols.indexOf(symbol);
        return position >= 0 && energies.get(position) == energy;
    }

    private JPanel createSidePanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 9)) {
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
        panel.setBorder(new EmptyBorder(14, 14, 12, 14));
        panel.add(phaseTitle, BorderLayout.NORTH);

        JScrollPane instructionScroll = new JScrollPane(instructions);
        instructionScroll.setBorder(BorderFactory.createLineBorder(new Color(54, 118, 134)));
        instructionScroll.getViewport().setBackground(new Color(8, 18, 27));
        panel.add(instructionScroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(feedbackLabel, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
        buttons.setOpaque(false);
        buttons.add(checkButton);
        buttons.add(resetButton);
        buttons.add(closeButton);
        footer.add(buttons, BorderLayout.SOUTH);
        panel.add(footer, BorderLayout.SOUTH);
        return panel;
    }

    private JButton createButton(String text, int width) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, width, 40);
        button.setPreferredSize(new Dimension(width, 40));
        return button;
    }

    private void updatePhase() {
        if (phase == Phase.LOGIC_GRID) {
            phaseTitle.setText("PARADOX ENGINE · PHASE 1");
            instructions.setText(
                    "Drag each into sockets. "
                            + "Use every piece once.\n\n"
                            + "• Slot 6 holds Sun / Void.\n\n"
                            + "• Star sigil / Solar is immediately before Sun.\n\n"
                            + "• Moon / Flame is immediately before Crown / Frost.\n\n"
                            + "• Gear carries Star energy; Pearl carries Lunar energy.\n\n"
                            + "• Moon is not in slot 1; Gear is later than Moon.\n");
            feedbackLabel.setText("Drag pieces into sockets.");
            resetButton.setEnabled(true);
            checkButton.setText("Check");
            removeCalibrationCards();
        } else {
            phaseTitle.setText("PARADOX ENGINE · PHASE 2");
            instructions.setText(
                    "Set the six energy thresholds. The slider changes by single units; "
                            + "the number field accepts exact values.\n\n"
                            + "Solar = 4\n"
                            + "Frost = Solar × 9\n"
                            + "Flame = Frost × 2\n"
                            + "Star = Flame × 2\n"
                            + "Void = Star + Solar\n"
                            + "Lunar = Solar + Frost\n\n"
                            + "Range: 0–160 units.");
            feedbackLabel.setText("Calibrate all six channels to unlock the next stage.");
            resetButton.setEnabled(true);
            checkButton.setText("Check thresholds");
            if (calibrationCards[0] == null) {
                createCalibrationCards();
            }
        }
        layoutOverlays();
        stageCanvas.repaint();
    }

    private void createCalibrationCards() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            Energy energy = CALIBRATION_ORDER[i];
            JPanel card = createControlCard(energy, i);
            calibrationCards[i] = card;
            stageCanvas.add(card);
        }
    }

    private JPanel createControlCard(Energy energy, int index) {
        JPanel card = new JPanel(new BorderLayout(2, 3)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(8, 18, 28, 222));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.setColor(new Color(76, 195, 211, 210));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(5, 5, 4, 5));

        JLabel icon = new JLabel(new ImageIcon(fitSprite(
                slicedSprites[1][energy.sheetColumn], 22, 30)));
        JLabel name = new JLabel(energy.toString(), SwingConstants.LEFT);
        name.setForeground(TEXT_LIGHT);
        name.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
        JPanel header = new JPanel(new FlowLayout(FlowLayout.CENTER, 3, 0));
        header.setOpaque(false);
        header.add(icon);
        header.add(name);
        card.add(header, BorderLayout.NORTH);

        JSlider slider = new JSlider(0, MAX_THRESHOLD, 0);
        slider.setOpaque(false);
        slider.setSnapToTicks(false);
        slider.setMinorTickSpacing(1);
        slider.setPaintTicks(false);
        slider.setFocusable(true);
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(0, 0, MAX_THRESHOLD, 1));
        spinner.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
        slider.addChangeListener(event -> {
            int value = slider.getValue();
            if ((int) spinner.getValue() != value) {
                spinner.setValue(value);
            }
        });
        spinner.addChangeListener(event -> {
            int value = (int) spinner.getValue();
            if (slider.getValue() != value) {
                slider.setValue(value);
            }
        });
        thresholdSliders[index] = slider;
        thresholdSpinners[index] = spinner;

        JPanel values = new JPanel(new BorderLayout(3, 0));
        values.setOpaque(false);
        values.add(slider, BorderLayout.CENTER);
        values.add(spinner, BorderLayout.EAST);
        card.add(values, BorderLayout.CENTER);
        return card;
    }

    private void removeCalibrationCards() {
        for (JPanel card : calibrationCards) {
            if (card != null) {
                stageCanvas.remove(card);
            }
        }
    }

    private void layoutOverlays() {
        int width = stageCanvas.getWidth() > 0 ? stageCanvas.getWidth() : 1280;
        int height = stageCanvas.getHeight() > 0 ? stageCanvas.getHeight() : 720;
        sidePanel.setBounds(toScreenRect(20, 118, 780, 1340, width, height));
        if (phase == Phase.ENERGY_CALIBRATION) {
            for (int i = 0; i < SLOT_COUNT; i++) {
                int centerX = SLOT_CENTER_X[i];
                int centerY = SLOT_CENTER_Y[i];
                calibrationCards[i].setBounds(toScreenRect(
                        centerX - 220, centerY - 155, 440, 310, width, height));
            }
        }
    }

    private static Rectangle toScreenRect(int x, int y, int width, int height,
                                          int canvasWidth, int canvasHeight) {
        double scaleX = (double) canvasWidth / SOURCE_WIDTH;
        double scaleY = (double) canvasHeight / SOURCE_HEIGHT;
        return new Rectangle(
                (int) Math.round(x * scaleX),
                (int) Math.round(y * scaleY),
                Math.max(1, (int) Math.round(width * scaleX)),
                Math.max(1, (int) Math.round(height * scaleY)));
    }

    private void handleCheck() {
        if (phaseTwoComplete) {
            closeDialog();
            return;
        }
        if (phase == Phase.LOGIC_GRID) {
            if (Arrays.stream(placedSymbols).anyMatch(Objects::isNull)
                    || Arrays.stream(placedEnergies).anyMatch(Objects::isNull)) {
                setFeedback("Incorrect Placement.", RED);
            } else if (isValidArrangement(Arrays.asList(placedSymbols), Arrays.asList(placedEnergies))) {
                phase = Phase.ENERGY_CALIBRATION;
                updatePhase();
                setFeedback("Logic grid aligned. Set all six exact energy thresholds.", GREEN);
            } else {
                setFeedback("Arrangement rejected. Recheck the clues; the engine will not reveal the answer.", RED);
            }
            return;
        }

        if (areThresholdsCorrect(
                threshold(Energy.SOLAR),
                threshold(Energy.FLAME),
                threshold(Energy.FROST),
                threshold(Energy.VOID),
                threshold(Energy.STAR),
                threshold(Energy.LUNAR))) {
            phaseTwoComplete = true;
            checkButton.setText("Return to realm");
            resetButton.setEnabled(false);
            Arrays.stream(thresholdSliders).forEach(slider -> slider.setEnabled(false));
            Arrays.stream(thresholdSpinners).forEach(spinner -> spinner.setEnabled(false));
            setFeedback("Energy stable. Phase 3 (Commander encounter) is future work.", GREEN);
        } else {
            setFeedback("Calibration rejected. Solve the equations and set each exact value.", RED);
        }
    }

    private int threshold(Energy energy) {
        for (int i = 0; i < CALIBRATION_ORDER.length; i++) {
            if (CALIBRATION_ORDER[i] == energy) {
                return thresholdSliders[i].getValue();
            }
        }
        throw new IllegalArgumentException("Unknown energy: " + energy);
    }

    private void resetPhase() {
        if (phase == Phase.LOGIC_GRID) {
            Arrays.fill(placedSymbols, null);
            Arrays.fill(placedEnergies, null);
            stageCanvas.repaint();
            setFeedback("All six pairs cleared. Drag the pieces into the sockets.", TEXT_LIGHT);
        } else {
            Arrays.stream(thresholdSliders).forEach(slider -> slider.setValue(0));
            setFeedback("All thresholds reset to zero.", TEXT_LIGHT);
        }
    }

    private void closeDialog() {
        if (phaseTwoComplete) {
            onSolved.run();
        }
        dispose();
    }

    private void setFeedback(String message, Color color) {
        feedbackLabel.setText(message);
        feedbackLabel.setForeground(color);
    }

    private void beginDrag(Point point) {
        if (phase != Phase.LOGIC_GRID) {
            return;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (placedSymbols[i] != null && symbolTarget(i).contains(point)) {
                draggingSymbol = placedSymbols[i];
                draggedFromSlot = i;
                dragPoint = point;
                return;
            }
            if (placedEnergies[i] != null && energyTarget(i).contains(point)) {
                draggingEnergy = placedEnergies[i];
                draggedFromSlot = i;
                dragPoint = point;
                return;
            }
        }
        for (Symbol symbol : Symbol.values()) {
            if (!isSymbolPlaced(symbol) && symbolTrayBounds(symbol).contains(point)) {
                draggingSymbol = symbol;
                dragPoint = point;
                return;
            }
        }
        for (Energy energy : Energy.values()) {
            if (!isEnergyPlaced(energy) && energyTrayBounds(energy).contains(point)) {
                draggingEnergy = energy;
                dragPoint = point;
                return;
            }
        }
    }

    private void finishDrag(Point point) {
        if (draggingSymbol != null) {
            if (draggedFromSlot >= 0) {
                placedSymbols[draggedFromSlot] = null;
            }
            int target = findSymbolTarget(point);
            if (target >= 0) {
                removeSymbolFromSlots(draggingSymbol);
                placedSymbols[target] = draggingSymbol;
            } else if (draggedFromSlot >= 0) {
                placedSymbols[draggedFromSlot] = draggingSymbol;
            }
        } else if (draggingEnergy != null) {
            if (draggedFromSlot >= 0) {
                placedEnergies[draggedFromSlot] = null;
            }
            int target = findEnergyTarget(point);
            if (target >= 0) {
                removeEnergyFromSlots(draggingEnergy);
                placedEnergies[target] = draggingEnergy;
            } else if (draggedFromSlot >= 0) {
                placedEnergies[draggedFromSlot] = draggingEnergy;
            }
        }
        draggingSymbol = null;
        draggingEnergy = null;
        draggedFromSlot = -1;
        dragPoint = null;
        stageCanvas.repaint();
    }

    private int findSymbolTarget(Point point) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (symbolTarget(i).contains(point)) {
                return i;
            }
        }
        return -1;
    }

    private int findEnergyTarget(Point point) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (energyTarget(i).contains(point)) {
                return i;
            }
        }
        return -1;
    }

    private Rectangle symbolTarget(int slot) {
        return toScreenRect(SLOT_CENTER_X[slot] - 140, SLOT_CENTER_Y[slot] - 140,
                280, 280, canvasWidth(), canvasHeight());
    }

    private Rectangle energyTarget(int slot) {
        Point center = energyCenter(slot);
        return toScreenRect(center.x - 78, center.y - 78,
                156, 156, canvasWidth(), canvasHeight());
    }

    private Point energyCenter(int slot) {
        return new Point(SLOT_CENTER_X[slot] + 160, ENERGY_CENTER_Y[slot]);
    }

    private Rectangle symbolTrayBounds(Symbol symbol) {
        return trayBounds(symbol.ordinal(), 1234);
    }

    private Rectangle energyTrayBounds(Energy energy) {
        return trayBounds(energy.ordinal(), 1386);
    }

    private Rectangle trayBounds(int index, int y) {
        int centerX = 1000 + index * 310;
        return toScreenRect(centerX - 150, y, 300, 150, canvasWidth(), canvasHeight());
    }

    private int canvasWidth() {
        return stageCanvas.getWidth() > 0 ? stageCanvas.getWidth() : 1280;
    }

    private int canvasHeight() {
        return stageCanvas.getHeight() > 0 ? stageCanvas.getHeight() : 720;
    }

    private void removeSymbolFromSlots(Symbol symbol) {
        for (int i = 0; i < placedSymbols.length; i++) {
            if (placedSymbols[i] == symbol) {
                placedSymbols[i] = null;
            }
        }
    }

    private void removeEnergyFromSlots(Energy energy) {
        for (int i = 0; i < placedEnergies.length; i++) {
            if (placedEnergies[i] == energy) {
                placedEnergies[i] = null;
            }
        }
    }

    private boolean isSymbolPlaced(Symbol symbol) {
        for (Symbol placed : placedSymbols) {
            if (placed == symbol) {
                return true;
            }
        }
        return false;
    }

    private boolean isEnergyPlaced(Energy energy) {
        for (Energy placed : placedEnergies) {
            if (placed == energy) {
                return true;
            }
        }
        return false;
    }

    private void updateCursor(Point point) {
        boolean interactive = phase == Phase.LOGIC_GRID
                && (isOverPiece(point) || findSymbolTarget(point) >= 0 || findEnergyTarget(point) >= 0);
        stageCanvas.setCursor(java.awt.Cursor.getPredefinedCursor(
                interactive ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
    }

    private boolean isOverPiece(Point point) {
        for (Symbol symbol : Symbol.values()) {
            if (!isSymbolPlaced(symbol) && symbolTrayBounds(symbol).contains(point)) {
                return true;
            }
        }
        for (Energy energy : Energy.values()) {
            if (!isEnergyPlaced(energy) && energyTrayBounds(energy).contains(point)) {
                return true;
            }
        }
        return false;
    }

    private static BufferedImage fitSprite(BufferedImage source, int maxWidth, int maxHeight) {
        double factor = Math.min((double) maxWidth / source.getWidth(),
                (double) maxHeight / source.getHeight());
        int width = Math.max(1, (int) Math.round(source.getWidth() * factor));
        int height = Math.max(1, (int) Math.round(source.getHeight() * factor));
        return AssetImageLoader.scale(source, width, height);
    }

    private void drawFitted(Graphics2D g2, BufferedImage image, Rectangle bounds) {
        double factor = Math.min((double) bounds.width / image.getWidth(),
                (double) bounds.height / image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * factor));
        int height = Math.max(1, (int) Math.round(image.getHeight() * factor));
        int x = bounds.x + (bounds.width - width) / 2;
        int y = bounds.y + (bounds.height - height) / 2;
        g2.drawImage(image, x, y, width, height, null);
    }

    private final class StageCanvas extends JPanel {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(chamber, 0, 0, getWidth(), getHeight(), null);
            if (phase == Phase.LOGIC_GRID) {
                drawLogicGrid(g2);
            } else {
                drawCalibrationNodes(g2);
            }
            g2.dispose();
        }

        private void drawLogicGrid(Graphics2D g2) {
            for (int i = 0; i < SLOT_COUNT; i++) {
                Rectangle symbolBounds = symbolTarget(i);
                Rectangle energyBounds = energyTarget(i);
                drawTarget(g2, symbolBounds, CYAN);
                drawTarget(g2, energyBounds, GOLD);

                if (placedSymbols[i] != null
                        && !(draggedFromSlot == i && draggingSymbol != null)) {
                    drawFitted(g2, slicedSprites[0][placedSymbols[i].sheetColumn],
                            centeredBounds(SLOT_CENTER_X[i], SLOT_CENTER_Y[i], 220, 220));
                }
                if (placedEnergies[i] != null
                        && !(draggedFromSlot == i && draggingEnergy != null)) {
                    Point energyCenter = energyCenter(i);
                    drawFitted(g2, slicedSprites[1][placedEnergies[i].sheetColumn],
                            centeredBounds(energyCenter.x, energyCenter.y, 150, 180));
                }
            }

            for (Symbol symbol : Symbol.values()) {
                drawTrayPiece(g2, symbol, symbolTrayBounds(symbol),
                        isSymbolPlaced(symbol), slicedSprites[0][symbol.sheetColumn]);
            }
            for (Energy energy : Energy.values()) {
                drawTrayPiece(g2, energy, energyTrayBounds(energy),
                        isEnergyPlaced(energy), slicedSprites[1][energy.sheetColumn]);
            }

            if (dragPoint != null && draggingSymbol != null) {
                drawFitted(g2, slicedSprites[0][draggingSymbol.sheetColumn],
                        centeredScreenBounds(dragPoint, 78, 78));
            } else if (dragPoint != null && draggingEnergy != null) {
                drawFitted(g2, slicedSprites[1][draggingEnergy.sheetColumn],
                        centeredScreenBounds(dragPoint, 58, 76));
            }
        }

        private void drawCalibrationNodes(Graphics2D g2) {
            for (int i = 0; i < CALIBRATION_ORDER.length; i++) {
                Energy energy = CALIBRATION_ORDER[i];
                Point center = screenPoint(SLOT_CENTER_X[i], SLOT_CENTER_Y[i]);
                drawFitted(g2, slicedSprites[1][energy.sheetColumn],
                        new Rectangle(center.x - 42, center.y - 52, 84, 105));
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
                g2.setColor(TEXT_LIGHT);
                String label = energy.toString();
                int textWidth = g2.getFontMetrics().stringWidth(label);
                g2.drawString(label, center.x - textWidth / 2, center.y + 61);
                Point energyBadge = energyCenter(i);
                Point badge = screenPoint(energyBadge.x, energyBadge.y);
                g2.setColor(new Color(6, 18, 29, 215));
                g2.fillRoundRect(badge.x - 25, badge.y - 14, 50, 28, 8, 8);
                g2.setColor(CYAN);
                g2.drawRoundRect(badge.x - 25, badge.y - 14, 50, 28, 8, 8);
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
                String value = Integer.toString(threshold(energy));
                g2.drawString(value, badge.x - g2.getFontMetrics().stringWidth(value) / 2, badge.y + 5);
            }
        }

        private void drawTarget(Graphics2D g2, Rectangle bounds, Color color) {
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 95));
            g2.setStroke(new java.awt.BasicStroke(2f));
            g2.drawOval(bounds.x, bounds.y, bounds.width, bounds.height);
        }

        private void drawTrayPiece(Graphics2D g2, Object item, Rectangle bounds,
                                   boolean placed, BufferedImage sprite) {
            g2.setColor(placed ? new Color(9, 20, 30, 95) : new Color(8, 19, 28, 180));
            g2.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 12, 12);
            g2.setColor(placed ? new Color(99, 150, 155, 120) : new Color(77, 201, 214, 200));
            g2.drawRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 12, 12);
            if (placed) {
                g2.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
                g2.setColor(TEXT_MUTED);
                drawCenteredText(g2, "PLACED", bounds.x + bounds.width / 2, bounds.y + bounds.height - 8);
                return;
            }

            int maxWidth = item instanceof Symbol ? 52 : 40;
            int maxHeight = 46;
            drawFitted(g2, sprite, new Rectangle(
                    bounds.x + (bounds.width - maxWidth) / 2,
                    bounds.y + 1,
                    maxWidth,
                    maxHeight));
            g2.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
            g2.setColor(TEXT_LIGHT);
            drawCenteredText(g2, item.toString(), bounds.x + bounds.width / 2,
                    bounds.y + bounds.height - 7);
        }

        private void drawCenteredText(Graphics2D g2, String text, int centerX, int baseline) {
            g2.drawString(text, centerX - g2.getFontMetrics().stringWidth(text) / 2, baseline);
        }

        private Rectangle centeredBounds(int sourceX, int sourceY, int sourceWidth, int sourceHeight) {
            return toScreenRect(sourceX - sourceWidth / 2, sourceY - sourceHeight / 2,
                    sourceWidth, sourceHeight, getWidth(), getHeight());
        }

        private Rectangle centeredScreenBounds(Point center, int width, int height) {
            return new Rectangle(center.x - width / 2, center.y - height / 2, width, height);
        }

        private Point screenPoint(int sourceX, int sourceY) {
            return new Point(
                    (int) Math.round((double) sourceX * getWidth() / SOURCE_WIDTH),
                    (int) Math.round((double) sourceY * getHeight() / SOURCE_HEIGHT));
        }
    }

}
