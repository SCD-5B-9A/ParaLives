package com.paralives.app.view.components;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RealmScrollPanelTest {
    @Test
    void loadsRealm1BackgroundsInNumericOrder() {
        Path realmDir = Path.of("resources", "Assets", "background", "realm_1");
        if (!Files.isDirectory(realmDir)) {
            return;
        }
        List<Path> ordered = RealmScrollPanel.listOrderedBackgrounds(realmDir);
        List<String> names = ordered.stream()
                .map(path -> path.getFileName().toString())
                .toList();

        assertEquals(List.of("1.jfif", "2.jfif", "3.jfif", "4.jfif", "5.jfif", "6.jfif", "7.jfif"), names);
    }

    @Test
    void clampsHorizontalCameraToWorldBounds() {
        int viewWidth = 1280;
        int worldWidth = 1280 * 7;

        assertEquals(0.0, RealmScrollPanel.clampCameraX(100, 136, viewWidth, worldWidth));
        assertEquals(1280.0, RealmScrollPanel.clampCameraX(1280 + 640 - 68, 136, viewWidth, worldWidth));
        assertEquals(worldWidth - viewWidth,
                RealmScrollPanel.clampCameraX(worldWidth - 136, 136, viewWidth, worldWidth));
    }

    @Test
    void computesCurrentSceneIndexFromPlayerCenter() {
        assertEquals(0, RealmScrollPanel.currentSceneIndex(200, 1280, 7));
        assertEquals(1, RealmScrollPanel.currentSceneIndex(1400, 1280, 7));
        assertEquals(6, RealmScrollPanel.currentSceneIndex(9000, 1280, 7));
    }
}

