package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.JButton;
import java.awt.Font;

public class SaveSlotScreen extends BaseScreen {
    public SaveSlotScreen(AppPresenter presenter) {
        addCenteredTitle("Choose Save Slot", 50, 44);
        addCenteredSubtitle("Both kings share this keyboard and screen.", 146, 21f);
        addCenteredSubtitle("King 1 (top):  W A S D  to move,  E  to interact      "
                + "King 2 (bottom):  Arrow keys  to move,  Enter  to interact", 182, 18f)
                .setForeground(KenneyUiTheme.TEXT_GOLD);

        for (int slot = 1; slot <= 3; slot++) {
            JButton slotButton = createButton("<html><center>Slot " + slot
                    + "<br><br><span style='font-size:80%'>New game</span></center></html>",
                    250 + (slot - 1) * 270, 280, 240, 190);
            slotButton.setFont(KenneyUiTheme.font(Font.BOLD, 24f));
            slotButton.addActionListener(event -> presenter.startLocalGame());
            add(slotButton);
        }
        addCard(220, 252, 840, 246);

        JButton backButton = createButton("Back", 515, 540, 250, 54);
        backButton.addActionListener(event -> presenter.openMainMenu());
        add(backButton);
    }
}
