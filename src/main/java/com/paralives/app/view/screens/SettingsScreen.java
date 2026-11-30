package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.engine.input.GameCommand;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

public class SettingsScreen extends BaseScreen {
    private final AppSettings settings;
    private final List<Runnable> refreshers = new ArrayList<>();

    public SettingsScreen(AppPresenter presenter, AppSettings settings) {
        this.settings = settings;
        addCenteredTitle("Settings", 26, 44);

        // Sound
        add(createFormLabel("Master volume", 250, 132, 200, 30));
        JSlider volumeSlider = new JSlider(0, 100, settings.getMasterVolume());
        volumeSlider.setOpaque(false);
        volumeSlider.setFocusable(false);
        volumeSlider.setBounds(450, 130, 420, 36);
        volumeSlider.addChangeListener(event -> settings.setMasterVolume(volumeSlider.getValue()));
        add(volumeSlider);

        JCheckBox muteToggle = new JCheckBox("Mute", settings.isMuted());
        muteToggle.setOpaque(false);
        muteToggle.setFocusable(false);
        muteToggle.setForeground(KenneyUiTheme.TEXT_CREAM);
        muteToggle.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        muteToggle.setBounds(900, 130, 140, 36);
        muteToggle.addActionListener(event -> {
            settings.setMuted(muteToggle.isSelected());
            com.paralives.app.MusicDirector.refresh();
        });
        add(muteToggle);

        // Controls
        add(KenneyUiTheme.createPlaqueLabel("King 1  (Realm 1)", 230, 200, 380, 42, 19));
        add(KenneyUiTheme.createPlaqueLabel("King 2  (Realm 2)", 670, 200, 380, 42, 19));
        GameCommand[] commands = GameCommand.values();
        for (int index = 0; index < commands.length; index++) {
            int y = 256 + index * 52;
            addBindingRow(commands[index], true, 230, y);
            addBindingRow(commands[index], false, 670, y);
        }

        JLabel hint = new JLabel("On a LAN game you can use either set of keys. Click a key to change it.",
                SwingConstants.CENTER);
        hint.setFont(KenneyUiTheme.font(Font.PLAIN, 17f));
        hint.setForeground(KenneyUiTheme.TEXT_CREAM);
        hint.setBounds(200, 520, 880, 28);
        add(hint);

        JButton resetButton = createButton("Reset Keys", 400, 572, 220, 52);
        resetButton.addActionListener(event -> {
            settings.resetKeyBindings();
            settings.save();
            refreshers.forEach(Runnable::run);
        });
        add(resetButton);

        JButton saveButton = createButton("Save & Back", 660, 572, 220, 52);
        saveButton.addActionListener(event -> {
            settings.save();
            presenter.openMainMenu();
        });
        add(saveButton);

        addCard(200, 106, 880, 80);
        addCard(200, 192, 880, 368);
    }

    private static String commandLabel(GameCommand command) {
        return switch (command) {
            case MOVE_UP -> "Move up";
            case MOVE_DOWN -> "Move down";
            case MOVE_LEFT -> "Move left";
            case MOVE_RIGHT -> "Move right";
            case INTERACT -> "Interact";
        };
    }

    private void addBindingRow(GameCommand command, boolean playerA, int x, int y) {
        JLabel label = createFormLabel(commandLabel(command), x + 20, y, 170, 42);
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        add(label);

        JButton keyButton = createButton("", x + 190, y, 170, 42);
        keyButton.setFont(KenneyUiTheme.font(Font.BOLD, 17f));
        Runnable refresh = () -> keyButton.setText(InputHandler.keyName(playerA
                ? settings.getPlayerAKey(command)
                : settings.getPlayerBKey(command)));
        refresh.run();
        refreshers.add(refresh);
        keyButton.addActionListener(event -> captureKey(command, playerA, refresh));
        add(keyButton);
    }

    private void captureKey(GameCommand command, boolean playerA, Runnable refresh) {
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Rebind", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        panel.setLayout(null);
        panel.add(KenneyUiTheme.createTitleBanner(commandLabel(command), 50, 22, 320, 54, 24));
        JLabel prompt = new JLabel("Press a key for King " + (playerA ? "1" : "2") + "   (Esc to cancel)",
                SwingConstants.CENTER);
        prompt.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        prompt.setForeground(KenneyUiTheme.TEXT_CREAM);
        prompt.setBounds(20, 96, 380, 40);
        panel.add(prompt);
        dialog.setContentPane(panel);
        dialog.setSize(420, 170);
        dialog.setLocationRelativeTo(owner);
        dialog.setFocusable(true);

        dialog.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                int keyCode = event.getKeyCode();
                if (keyCode == KeyEvent.VK_ESCAPE) {
                    dialog.dispose();
                    return;
                }
                boolean rebound = playerA
                        ? settings.rebindPlayerA(command, keyCode)
                        : settings.rebindPlayerB(command, keyCode);
                if (!rebound) {
                    ThemedDialog.message(dialog, "Key In Use",
                            InputHandler.keyName(keyCode) + " is already used. Choose another key.");
                    return;
                }
                refresh.run();
                dialog.dispose();
            }
        });
        SwingUtilities.invokeLater(dialog::requestFocusInWindow);
        dialog.setVisible(true);
    }
}
