package com.paralives.app.view.assets;

import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KenneyUiThemeTest {
    @Test
    void loadsKenneyFutureNarrowFont() {
        Font font = KenneyUiTheme.font(Font.BOLD, 18f);
        assertNotNull(font);
        assertEquals("Kenney Future Narrow", font.getFamily());
    }
    @Test
    void loadsCoreKenneyTilesFromPack() {
        assertNotNull(KenneyUiTheme.loadTile("tile_0000.png"), "Cream wood tile should load");
        assertNotNull(KenneyUiTheme.loadTile("tile_0001.png"), "Brown wood tile should load");
        assertNotNull(KenneyUiTheme.loadTile("tile_0016.png"), "Dark slate rivets tile should load");
        assertNotNull(KenneyUiTheme.loadTile("tile_0043.png"), "Ribbon left cap should load");
        assertNotNull(KenneyUiTheme.loadTile("tile_0044.png"), "Ribbon middle should load");
        assertNotNull(KenneyUiTheme.loadTile("tile_0045.png"), "Ribbon right cap should load");
    }

    @Test
    void rendersHudBannerAndUiComponentsWithoutErrors() {
        BufferedImage canvas = new BufferedImage(640, 240, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = canvas.createGraphics();
        int width = KenneyUiTheme.drawHudBanner(g2, "Realm 1  •  50%    (Press E to talk)", 24, 18, 44);
        g2.dispose();
        assertTrue(width > 100);

        JButton button = KenneyUiTheme.createPixelButton("Play", 10, 10, 200, 50);
        assertEquals("Play", button.getText());
        button.paint(canvas.getGraphics());

        JLabel title = KenneyUiTheme.createTitleBanner("ParaLives", 10, 70, 400, 64, 36);
        assertEquals("ParaLives", title.getText());
        title.paint(canvas.getGraphics());

        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE);
        panel.setSize(300, 200);
        panel.paint(canvas.getGraphics());
    }
}

