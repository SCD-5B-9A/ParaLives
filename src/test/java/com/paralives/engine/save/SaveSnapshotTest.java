package com.paralives.engine.save;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveSnapshotTest {
    private static SaveSnapshot soloSave() {
        return new SaveSnapshot(SaveSnapshot.CURRENT_VERSION, SaveSnapshot.MODE_SOLO, "Rift", PlayerId.PLAYER_B,
                754_321, LocalDateTime.of(2026, 12, 1, 14, 5, 9),
                List.of(new RealmSnapshot(PlayerId.PLAYER_A, 0, 2410.5,
                                List.of("PLAYER_A-puzzle-1", "PLAYER_A-puzzle-2")),
                        new RealmSnapshot(PlayerId.PLAYER_B, 1, 120,
                                List.of("PLAYER_B-puzzle-1", "PLAYER_B-puzzle-2", "PLAYER_B-puzzle-4",
                                        "PLAYER_B-puzzle-3"))));
    }

    @Test
    void jsonRoundTripKeepsEverything() {
        SaveSnapshot original = soloSave();
        SaveSnapshot copy = SaveSnapshot.fromJson(original.toJson());

        assertEquals(original, copy);
        assertTrue(copy.isSolo());
        assertEquals(PlayerId.PLAYER_B, copy.activeKing());
        assertEquals(2410.5, copy.realmOf(PlayerId.PLAYER_A).worldX());
        assertEquals(1, copy.realmOf(PlayerId.PLAYER_B).sceneIndex());
    }

    @Test
    void puzzlesSolvedCountsEachPuzzleOnceAcrossRealms() {
        assertEquals(4, soloSave().puzzlesSolved());
        SaveSnapshot finished = new SaveSnapshot(1, SaveSnapshot.MODE_LOCAL, null, null, 0, LocalDateTime.now(),
                List.of(new RealmSnapshot(PlayerId.PLAYER_A, 1, 0, List.of("PLAYER_A-paradox-engine"))));
        assertEquals(1, finished.puzzlesSolved());
    }

    @Test
    void splitScreenSavesHaveNoSoloFields() {
        SaveSnapshot local = new SaveSnapshot(1, SaveSnapshot.MODE_LOCAL, null, null, 1000, LocalDateTime.now(),
                List.of(new RealmSnapshot(PlayerId.PLAYER_A, 0, 120, List.of())));
        SaveSnapshot copy = SaveSnapshot.fromJson(local.toJson());
        assertNull(copy.switchStrategy());
        assertNull(copy.activeKing());
        assertEquals(1000, copy.playTimeMs());
    }

    @Test
    void savesFromOtherVersionsAreRefusedWithAClearMessage() {
        String json = soloSave().toJson();
        SaveFormatException older = assertThrows(SaveFormatException.class,
                () -> SaveSnapshot.fromJson(json.replace("\"version\":1", "\"version\":0")));
        assertTrue(older.getMessage().contains("older version"), older.getMessage());
        SaveFormatException newer = assertThrows(SaveFormatException.class,
                () -> SaveSnapshot.fromJson(json.replace("\"version\":1", "\"version\":7")));
        assertTrue(newer.getMessage().contains("newer version"), newer.getMessage());
    }

    @Test
    void damagedSavesAreRefusedNotCrashed() {
        String json = soloSave().toJson();
        for (String bad : List.of("", "not json", "[1,2,3]", "{\"version\":1}",
                json.substring(0, json.length() / 2),
                json.replace("\"PLAYER_A\"", "\"PLAYER_Z\""),
                json.replace("\"mode\":\"SOLO\"", "\"mode\":\"LAN\""),
                json.replace("2026-12-01T14:05:09", "yesterday"),
                json.replace("\"scene\":1", "\"scene\":9"))) {
            assertThrows(SaveFormatException.class, () -> SaveSnapshot.fromJson(bad), bad);
        }
    }

    @Test
    void miniJsonEscapesAndParsesStrings() {
        String tricky = "quote\" backslash\\ newline\n tab\t unicode é";
        Object parsed = MiniJson.parse(MiniJson.write(java.util.Map.of("text", tricky)));
        assertEquals(tricky, ((java.util.Map<?, ?>) parsed).get("text"));
        assertEquals(List.of(1.0, true, "x"), MiniJson.parse(" [ 1 , true , \"x\" ] "));
    }

    @Test
    void playTimeFormatting() {
        assertEquals("0:00", SaveGames.formatPlayTime(0));
        assertEquals("12:34", SaveGames.formatPlayTime(754_000));
        assertEquals("1:02:03", SaveGames.formatPlayTime(3_723_000));
    }

    @Test
    void usedLeversAndValvesSurviveASaveAndOldSavesStillLoad() {
        var realms = java.util.List.of(new RealmSnapshot(PlayerId.PLAYER_A, 0, 1400, java.util.List.of()),
                new RealmSnapshot(PlayerId.PLAYER_B, 0, 900, java.util.List.of()));
        SaveSnapshot withEffects = new SaveSnapshot(SaveSnapshot.CURRENT_VERSION, SaveSnapshot.MODE_LOCAL, null, null,
                5_000, java.time.LocalDateTime.now(), realms, java.util.List.of("reveal-path", "drain-flood"));

        SaveSnapshot reloaded = SaveSnapshot.fromJson(withEffects.toJson());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("reveal-path", "drain-flood"),
                reloaded.crossEffects());

        String oldFormat = withEffects.toJson().replaceAll(",\\s*\"crossEffects\"\\s*:\\s*\\[[^\\]]*\\]", "");
        org.junit.jupiter.api.Assertions.assertFalse(oldFormat.contains("crossEffects"), oldFormat);
        org.junit.jupiter.api.Assertions.assertTrue(SaveSnapshot.fromJson(oldFormat).crossEffects().isEmpty());
    }
}
