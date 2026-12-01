package com.paralives.app.view.overlay;

import com.paralives.app.view.assets.KenneyUiTheme;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemedDialogTest {
    @Test
    void wrapsDialogInstructionsAndFitsOptionLabelsWithinTheirButtons() {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        Font font = KenneyUiTheme.font(Font.PLAIN, 19f);
        FontMetrics metrics = graphics.getFontMetrics(font);
        String instruction = "Your IP address: 172.28.64.10 or 192.168.1.20";

        List<String> wrapped = ThemedDialog.wrapText(instruction, metrics, 180);
        assertTrue(wrapped.size() > 1);
        assertEquals(instruction, String.join(" ", wrapped));
        assertTrue(wrapped.stream().allMatch(line -> metrics.stringWidth(line) <= 180));

        JButton button = KenneyUiTheme.createPixelButton("Cooldown", 0, 0, 110, 52);
        Font buttonFont = ThemedDialog.fittingButtonFont(button, "Cooldown", 110);
        int availableTextWidth = 110 - button.getInsets().left - button.getInsets().right - 4;
        assertTrue(button.getFontMetrics(buttonFont).stringWidth("Cooldown") <= availableTextWidth);
        graphics.dispose();
    }
}
