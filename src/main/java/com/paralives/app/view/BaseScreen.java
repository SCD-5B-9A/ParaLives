package com.paralives.app.view;

import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.MenuBackdrop;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;

/**
 * Base for the menu screens.
 *
 * <p>Screens lay their components out with absolute coordinates on a 1280 x 720 design
 * canvas. This base keeps that canvas centred in the window whatever its size, and paints
 * the animated two-worlds {@link MenuBackdrop} behind it. Screens that install their own
 * layout manager (such as the game screen) opt out of both automatically.
 */
public abstract class BaseScreen extends JPanel {
    public static final int DESIGN_WIDTH = 1280;
    public static final int DESIGN_HEIGHT = 720;
    private static final String DESIGN_BOUNDS = "paralives.designBounds";
    private static final long START_NANOS = System.nanoTime();

    private final Timer animation = new Timer(1000 / 30, event -> repaint());
    private float backdropDim = 0.42f;

    protected BaseScreen() {
        setLayout(null);
        setBackground(KenneyUiTheme.SCREEN_BG);
        animation.setCoalesce(true);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                return;
            }
            if (isShowing() && usesDesignCanvas()) {
                animation.start();
            } else {
                animation.stop();
            }
        });
    }

    private boolean usesDesignCanvas() {
        return getLayout() == null;
    }

    /** How dark the backdrop is behind this screen's content (0 = none, 1 = black). */
    protected void setBackdropDim(float dim) {
        this.backdropDim = dim;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (!usesDesignCanvas()) {
            super.paintComponent(graphics);
            return;
        }
        double seconds = (System.nanoTime() - START_NANOS) / 1e9;
        MenuBackdrop.paint((Graphics2D) graphics, getWidth(), getHeight(), seconds, backdropDim);
    }

    /** Keeps the 1280 x 720 design canvas centred: every child keeps its designed position. */
    @Override
    public void doLayout() {
        if (!usesDesignCanvas()) {
            super.doLayout();
            return;
        }
        int offsetX = (getWidth() - DESIGN_WIDTH) / 2;
        int offsetY = (getHeight() - DESIGN_HEIGHT) / 2;
        for (Component child : getComponents()) {
            if (!(child instanceof JComponent component)) {
                continue;
            }
            Rectangle design = (Rectangle) component.getClientProperty(DESIGN_BOUNDS);
            if (design == null) {
                design = component.getBounds();
                component.putClientProperty(DESIGN_BOUNDS, design);
            }
            component.setBounds(design.x + offsetX, design.y + offsetY, design.width, design.height);
        }
    }

    /** Moves a child on the design canvas (use instead of setBounds after the screen is built). */
    protected void setDesignBounds(JComponent component, int x, int y, int width, int height) {
        component.putClientProperty(DESIGN_BOUNDS, new Rectangle(x, y, width, height));
        revalidate();
        repaint();
    }

    protected void addCenteredTitle(String text, int y, int fontSize) {
        int bannerWidth = Math.max(460, Math.min(760, text.length() * (fontSize / 2) + 220));
        int bannerHeight = Math.max(70, fontSize + 32);
        JLabel title = KenneyUiTheme.createTitleBanner(
                text, (DESIGN_WIDTH - bannerWidth) / 2, y, bannerWidth, bannerHeight, fontSize);
        add(title);
    }

    /** Cream subtitle line centred under a title. */
    protected JLabel addCenteredSubtitle(String text, int y, float size) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(KenneyUiTheme.font(Font.PLAIN, size));
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        label.setBounds(0, y, DESIGN_WIDTH, (int) (size * 1.6f));
        add(label);
        return label;
    }

    /** Framed slate card drawn behind a group of controls. Add it after the controls it frames. */
    protected JPanel addCard(int x, int y, int width, int height) {
        JPanel card = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        card.setOpaque(false);
        card.setLayout(null);
        card.setBounds(x, y, width, height);
        add(card);
        setComponentZOrder(card, getComponentCount() - 1); // behind everything added earlier
        return card;
    }

    protected JButton createButton(String text, int x, int y, int width, int height) {
        return KenneyUiTheme.createPixelButton(text, x, y, width, height);
    }

    protected JLabel createFormLabel(String text, int x, int y, int width, int height) {
        JLabel label = new JLabel(text);
        label.setBounds(x, y, width, height);
        KenneyUiTheme.styleFormLabel(label, 17, true);
        label.setForeground(KenneyUiTheme.TEXT_GOLD);
        return label;
    }
}
