package com.paralives.app.view;

import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

public abstract class BaseScreen extends JPanel {
    protected BaseScreen() {
        setLayout(null);
        setBackground(KenneyUiTheme.SCREEN_BG);
    }

    protected void addCenteredTitle(String text, int y, int fontSize) {
        int bannerWidth = Math.max(460, Math.min(720, text.length() * (fontSize / 2) + 200));
        int bannerHeight = Math.max(64, fontSize + 28);
        JLabel title = KenneyUiTheme.createTitleBanner(
                text, (1280 - bannerWidth) / 2, y, bannerWidth, bannerHeight, fontSize);
        add(title);
    }

    protected JButton createButton(String text, int x, int y, int width, int height) {
        return KenneyUiTheme.createPixelButton(text, x, y, width, height);
    }

    protected JLabel createFormLabel(String text, int x, int y, int width, int height) {
        JLabel label = new JLabel(text);
        label.setBounds(x, y, width, height);
        return KenneyUiTheme.styleFormLabel(label, 15, true);
    }
}
