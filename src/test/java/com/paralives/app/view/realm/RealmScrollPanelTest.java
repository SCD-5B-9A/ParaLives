package com.paralives.app.view.realm;

import com.paralives.app.view.checkpoint.GuardCheckpoint;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
    void clampsAcrossMultipleSequentialCheckpoints() {
        GuardCheckpoint cp1 = createTestCheckpoint("p1", 600.0);
        GuardCheckpoint cp2 = createTestCheckpoint("p2", 1800.0);
        List<GuardCheckpoint> checkpoints = List.of(cp1, cp2);

        double blockedAtFirst = RealmScrollPanel.clampAgainstCheckpoints(900.0, 110, 720, checkpoints);
        assertEquals(cp1.clampPlayerX(900.0, 110, 720), blockedAtFirst, 0.01);

        cp1.markSolved();
        double blockedAtSecond = RealmScrollPanel.clampAgainstCheckpoints(2000.0, 110, 720, checkpoints);
        assertEquals(cp2.clampPlayerX(2000.0, 110, 720), blockedAtSecond, 0.01);

        cp2.markSolved();
        assertEquals(2000.0, RealmScrollPanel.clampAgainstCheckpoints(2000.0, 110, 720, checkpoints), 0.01);
    }

    @Test
    void findsNearestCheckpointWithinProximity() {
        GuardCheckpoint cp1 = createTestCheckpoint("p1", 600.0);
        GuardCheckpoint cp2 = createTestCheckpoint("p2", 1800.0);
        List<GuardCheckpoint> checkpoints = List.of(cp1, cp2);

        assertNull(RealmScrollPanel.findNearestCheckpoint(100.0, 720, checkpoints));
        assertSame(cp1, RealmScrollPanel.findNearestCheckpoint(500.0, 720, checkpoints));
        assertSame(cp2, RealmScrollPanel.findNearestCheckpoint(1750.0, 720, checkpoints));
    }

    @Test
    void virtualViewIsAlways720PixelsTall() {
        assertEquals(1280, RealmScrollPanel.virtualWidth(1280, 720));
        assertEquals(2560, RealmScrollPanel.virtualWidth(1280, 360), "split-screen half shows a wider view");
        assertEquals(1280, RealmScrollPanel.virtualWidth(1920, 1080));
    }

    @Test
    void mechanismAnimationFramesTrackProgressAndClampToTheSequence() {
        assertEquals(0, RealmScrollPanel.mechanismFrameIndex(0.0, 5));
        assertEquals(2, RealmScrollPanel.mechanismFrameIndex(0.5, 5));
        assertEquals(4, RealmScrollPanel.mechanismFrameIndex(1.0, 5));
        assertEquals(0, RealmScrollPanel.mechanismFrameIndex(-0.2, 5));
        assertEquals(4, RealmScrollPanel.mechanismFrameIndex(1.2, 5));
    }

    private static GuardCheckpoint createTestCheckpoint(String id, double x) {
        BufferedImage img = new BufferedImage(138, 192, BufferedImage.TYPE_INT_ARGB);
        return new GuardCheckpoint(id, id, x, 230.0, img, img,
                new String[]{"Blocked (%s)"}, new String[]{"Open"}, onSolved -> { });
    }
}

