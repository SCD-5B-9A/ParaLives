package com.paralives.app.view.components;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RealmScrollPanelTest {
    @Test
    void clampsHorizontalCameraToWorldBounds() {
        int viewWidth = 1280;
        int worldWidth = 5531;

        assertEquals(0.0, RealmScrollPanel.clampCameraX(100, 136, viewWidth, worldWidth));
        assertEquals(1280.0, RealmScrollPanel.clampCameraX(1280 + 640 - 68, 136, viewWidth, worldWidth));
        assertEquals(worldWidth - viewWidth,
                RealmScrollPanel.clampCameraX(worldWidth - 136, 136, viewWidth, worldWidth));
    }

    @Test
    void scalesPanoramaWidthByAspectRatio() {
        assertEquals(5531, RealmScrollPanel.panoramaScaledWidth(11622, 1513, 1280, 720));
        assertEquals(1280, RealmScrollPanel.panoramaScaledWidth(800, 720, 1280, 720));
    }
}
