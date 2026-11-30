package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.engine.coop.CoopPuzzleModel;
import com.paralives.engine.input.PlayerId;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Glue between a co-op puzzle window and its shared model:
 * <ul>
 *   <li>reports the window opening/closing (presence) for the king(s) it shows,</li>
 *   <li>refreshes the window on every model change and closes it once solved,</li>
 *   <li>draws a "Waiting for King 2..." overlay while the partner's window is not open.</li>
 * </ul>
 */
final class CoopDialogSupport {
    private final JDialog dialog;
    private final CoopPuzzleModel model;
    private final CoopViewRole role;
    private final Runnable refresh;
    private final JPanel waitingOverlay;
    private final JLabel waitingLabel;
    private final String partnerPlace;
    private final Runnable changeListener;

    /**
     * @param partnerPlace where the partner must go, e.g. "the transmitter" (used in
     *                     "Waiting for King 2 to reach the transmitter...")
     */
    CoopDialogSupport(JDialog dialog, JLayeredPane layeredPane, CoopPuzzleModel model,
                      CoopViewRole role, String partnerPlace, Runnable refresh) {
        this.dialog = dialog;
        this.model = model;
        this.role = role;
        this.refresh = refresh;
        this.partnerPlace = partnerPlace;

        waitingOverlay = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(8, 10, 18, 170));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        waitingOverlay.setOpaque(false);
        waitingLabel = new JLabel("", SwingConstants.CENTER);
        waitingLabel.setFont(KenneyUiTheme.font(Font.BOLD, 22f));
        waitingLabel.setForeground(KenneyUiTheme.TEXT_GOLD);
        waitingLabel.setOpaque(true);
        waitingLabel.setBackground(new Color(16, 20, 30, 240));
        waitingLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(KenneyUiTheme.TEXT_GOLD, 2),
                BorderFactory.createEmptyBorder(14, 26, 14, 26)));
        waitingOverlay.add(waitingLabel);
        // Swallow clicks so controls under the overlay stay inert while waiting.
        waitingOverlay.addMouseListener(new java.awt.event.MouseAdapter() { });
        layeredPane.add(waitingOverlay, JLayeredPane.POPUP_LAYER);

        changeListener = () -> SwingUtilities.invokeLater(this::onModelChanged);
        model.addChangeListener(changeListener);
        model.addSolvedListener(() -> SwingUtilities.invokeLater(dialog::dispose));

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                for (PlayerId player : PlayerId.values()) {
                    if (role.shows(player)) {
                        model.viewOpened(player);
                    }
                }
                onModelChanged();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                model.removeChangeListener(changeListener);
                for (PlayerId player : PlayerId.values()) {
                    if (role.shows(player)) {
                        model.viewClosed(player);
                    }
                }
            }
        });
        onModelChanged();
    }

    /** True while the partner has not opened their window (controls should be disabled). */
    boolean waitingForPartner() {
        return !model.bothPresent();
    }

    void layout(int width, int height) {
        waitingOverlay.setBounds(0, 0, width, height);
        int labelWidth = Math.min(width - 80, 760);
        waitingLabel.setBounds((width - labelWidth) / 2, (height - 90) / 2, labelWidth, 90);
    }

    private void onModelChanged() {
        boolean waiting = waitingForPartner() && !model.isSolved();
        PlayerId partner = role.partner();
        if (waiting && partner != null) {
            waitingLabel.setText("<html><center>Waiting for " + CoopPuzzleModel.kingName(partner)
                    + " to reach " + partnerPlace + "...<br><font size='3'>The puzzle starts when both kings are here."
                    + "</font></center></html>");
        }
        waitingOverlay.setVisible(waiting && partner != null);
        refresh.run();
        dialog.repaint();
    }
}
