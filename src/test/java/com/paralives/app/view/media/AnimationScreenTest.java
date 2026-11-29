package com.paralives.app.view.media;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationScreenTest {
    @Test
    void resolvesExistingAnimationsInResourcesFolder() {
        Path introPath = AnimationScreen.animationPath("intro.mp4");
        assertEquals(Path.of("resources", "Animations", "intro.mp4"), introPath);

        if (Files.isRegularFile(introPath)) {
            String uri = AnimationScreen.resolveMediaUri(introPath);
            assertNotNull(uri);
            assertTrue(uri.endsWith("/resources/Animations/intro.mp4"));
        }
    }

    @Test
    void usesPressEnterPromptTexts() {
        assertEquals("Press Enter to continue...", AnimationScreen.DEFAULT_PROMPT);
        assertEquals("Press Enter to start...", AnimationScreen.PUZZLE_START_PROMPT);
    }

    @Test
    void resolvesPuzzleAnimationsInMediaPuzzlesFolder() {
        Path puzzle1 = AnimationScreen.puzzleAnimationPath("puzzle1.mp4");
        assertEquals(Path.of("resources", "Media", "Puzzles", "puzzle1.mp4"), puzzle1);

        if (Files.isRegularFile(puzzle1)) {
            String uri = AnimationScreen.resolveMediaUri(puzzle1);
            assertNotNull(uri);
            assertTrue(uri.endsWith("/resources/Media/Puzzles/puzzle1.mp4"));
        }
    }

    @Test
    void returnsNullForMissingAnimationFile() {
        assertNull(AnimationScreen.resolveMediaUri(Path.of("resources", "Animations", "does-not-exist.mp4")));
        assertNull(AnimationScreen.resolveMediaUri(null));
    }
}

