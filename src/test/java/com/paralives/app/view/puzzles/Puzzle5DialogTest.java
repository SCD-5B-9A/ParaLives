package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Puzzle5DialogTest {
    @Test
    void dialogLeavesRoomForScreenDecorationsAndFooter() {
        assertEquals(new Dimension(1280, 688),
                Puzzle5Dialog.calculateDialogSize(
                        new Rectangle(0, 0, 1518, 768),
                        new Insets(0, 0, 0, 0)));
    }

    @Test
    void logicGridCluesHaveExactlyOneSolution() {
        List<List<Puzzle5Dialog.Symbol>> symbolArrangements =
                permutations(List.of(Puzzle5Dialog.Symbol.values()));
        List<List<Puzzle5Dialog.Energy>> energyArrangements =
                permutations(List.of(Puzzle5Dialog.Energy.values()));

        List<Puzzle5Dialog.Symbol> solvedSymbols = null;
        List<Puzzle5Dialog.Energy> solvedEnergies = null;
        int solutionCount = 0;
        for (List<Puzzle5Dialog.Symbol> symbols : symbolArrangements) {
            for (List<Puzzle5Dialog.Energy> energies : energyArrangements) {
                if (Puzzle5Dialog.isValidArrangement(symbols, energies)) {
                    solutionCount++;
                    solvedSymbols = symbols;
                    solvedEnergies = energies;
                }
            }
        }

        assertEquals(1, solutionCount);
        assertEquals(List.of(
                Puzzle5Dialog.Symbol.PEARL,
                Puzzle5Dialog.Symbol.MOON,
                Puzzle5Dialog.Symbol.CROWN,
                Puzzle5Dialog.Symbol.GEAR,
                Puzzle5Dialog.Symbol.STAR,
                Puzzle5Dialog.Symbol.SUN), solvedSymbols);
        assertEquals(List.of(
                Puzzle5Dialog.Energy.LUNAR,
                Puzzle5Dialog.Energy.FLAME,
                Puzzle5Dialog.Energy.FROST,
                Puzzle5Dialog.Energy.STAR,
                Puzzle5Dialog.Energy.SOLAR,
                Puzzle5Dialog.Energy.VOID), solvedEnergies);
    }

    @Test
    void calibrationAcceptsTheUniqueThresholdsAndRejectsAnIncorrectValue() {
        assertTrue(Puzzle5Dialog.areThresholdsCorrect(4, 72, 36, 148, 144, 40));
        assertFalse(Puzzle5Dialog.areThresholdsCorrect(4, 72, 37, 148, 144, 40));
        assertFalse(Puzzle5Dialog.areThresholdsCorrect(4, 72, 36, 148, 144, 161));
    }

    @Test
    void suppliedPhaseTwoBackgroundMatchesTheOverlayCoordinateSpace() {
        BufferedImage background = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "puzzle5_2.jfif"));

        assertTrue(background != null);
        assertEquals(2752, background.getWidth());
        assertEquals(1536, background.getHeight());
    }

    @Test
    void suppliedSpriteSheetSlicesIntoSixSymbolsAndSixEnergies() {
        BufferedImage sheet = AssetImageLoader.loadRaw(
                Path.of("resources", "Assets", "puzzles", "symbols_energies.jfif"));

        assertTrue(sheet != null);
        BufferedImage[][] sprites = Puzzle5Dialog.sliceSpriteSheet(sheet);
        assertEquals(2, sprites.length);
        assertEquals(6, sprites[0].length);
        assertEquals(6, sprites[1].length);
        for (int row = 0; row < sprites.length; row++) {
            for (int col = 0; col < sprites[row].length; col++) {
                BufferedImage sprite = sprites[row][col];
                assertTrue(sprite.getWidth() > 10);
                assertTrue(sprite.getHeight() > 10);
                if (row == 0) {
                    assertTrue(sprite.getWidth() >= sprite.getHeight() * 0.72,
                            "Symbol crop should retain its broad centered artwork");
                } else {
                    assertTrue(sprite.getWidth() < sprite.getHeight() * 0.65,
                            "Energy crop should retain its tall centered artwork");
                }
                for (int y = 0; y < sprite.getHeight(); y++) {
                    for (int x = 0; x < sprite.getWidth(); x++) {
                        int argb = sprite.getRGB(x, y);
                        int brightness = Math.max((argb >> 16) & 0xFF,
                                Math.max((argb >> 8) & 0xFF, argb & 0xFF));
                        assertTrue((argb >>> 24) == 0 || brightness > 18,
                                "Expected black background pixels to be transparent");
                    }
                }
            }
        }
    }

    private static <T> List<List<T>> permutations(List<T> values) {
        List<List<T>> result = new ArrayList<>();
        collectPermutations(new ArrayList<>(values), new ArrayList<>(), result);
        return result;
    }

    private static <T> void collectPermutations(List<T> remaining, List<T> current,
                                                List<List<T>> result) {
        if (remaining.isEmpty()) {
            result.add(List.copyOf(current));
            return;
        }
        for (int i = 0; i < remaining.size(); i++) {
            List<T> next = new ArrayList<>(remaining);
            T selected = next.remove(i);
            current.add(selected);
            collectPermutations(next, current, result);
            current.remove(current.size() - 1);
        }
    }
}
