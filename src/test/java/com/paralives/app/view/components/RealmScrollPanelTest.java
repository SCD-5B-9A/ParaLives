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

    @Test
    void blocksPlayerAtGuardUntilPuzzle1IsSolved() {
        double guardX = 565.0;
        int guardWidth = 138;
        int playerWidth = 110;

        double blocked = RealmScrollPanel.clampPlayerBeforeGuard(620.0, guardX, guardWidth, playerWidth, false);
        assertEquals(guardX - (guardWidth * 0.52) - (playerWidth * 0.72), blocked, 0.01);

        double allowed = RealmScrollPanel.clampPlayerBeforeGuard(620.0, guardX, guardWidth, playerWidth, true);
        assertEquals(620.0, allowed, 0.01);
    }

    @Test
    void detectsGuardProximityThreshold() {
        assertEquals(true, RealmScrollPanel.isWithinProximity(400.0, 565.0, 230.0));
        assertEquals(false, RealmScrollPanel.isWithinProximity(150.0, 565.0, 230.0));
    }
}
