package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.SpriteSheetSlicer;
import com.paralives.app.view.media.AnimationScreen;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParadoxEngineDialogAssetsTest {
    @Test
    void loadsMainPuzzleBackgroundsAndSlicesTheSymbolSheet() {
        BufferedImage chamber = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "chamber.jfif"));
        BufferedImage phaseTwo = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "puzzle5_2.jfif"));
        BufferedImage spriteSheet = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "symbols_energies.jfif"));

        assertNotNull(chamber);
        assertNotNull(phaseTwo);
        assertNotNull(spriteSheet);

        BufferedImage[][] sprites = ParadoxEngineDialog.sliceSpriteSheet(spriteSheet);
        assertEquals(2, sprites.length);
        assertEquals(6, sprites[0].length);
        assertEquals(6, sprites[1].length);
        for (BufferedImage[] row : sprites) {
            for (BufferedImage sprite : row) {
                assertNotNull(sprite);
                assertTrue(sprite.getWidth() > 1);
                assertTrue(sprite.getHeight() > 1);
            }
        }
    }

    @Test
    void loadsFightSceneAlienAndVictoryVideo() {
        BufferedImage fightBackground = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "alien_fight.jfif"));
        BufferedImage alien = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "characters", "alien.jfif"));
        BufferedImage fireSheet = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "ui", "fire.jfif"));

        assertNotNull(fightBackground);
        assertNotNull(alien);
        assertNotNull(fireSheet);
        assertNotNull(SpriteSheetSlicer.extractTransparentSprite(alien));
        BufferedImage[] fireSprites = ParadoxEngineDialog.sliceFireSpriteSheet(fireSheet);
        assertEquals(5, fireSprites.length);
        for (BufferedImage fireSprite : fireSprites) {
            assertNotNull(fireSprite);
            assertTrue(fireSprite.getWidth() > 1);
            assertTrue(fireSprite.getHeight() > 1);
        }
        assertTrue(Files.isRegularFile(AnimationScreen.animationPath("freed.mp4")));
    }
}
