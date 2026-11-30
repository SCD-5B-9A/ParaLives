package com.paralives.app.view.admin;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminUiLogicTest {
    @Test
    void newAdminsNeedAUsernameAndAnEightCharacterPassword() {
        assertEquals("Choose a username.", AdminSignIn.validateNewAdmin(" ", "password1").orElseThrow());
        assertEquals("The password needs at least 8 characters.",
                AdminSignIn.validateNewAdmin("root", "short").orElseThrow());
        assertTrue(AdminSignIn.validateNewAdmin("root", "longenough").isEmpty());
    }

    @Test
    void everyKnownAchievementIsListedEvenWithNoPlayers() {
        Map<String, Long> rows = AchievementsView.rowsFor(Map.of("SPEEDRUN", 3L, "LEGACY_CODE", 1L));
        assertEquals(List.of("FIRST_SOLVE", "NO_UNDO", "SPEEDRUN", "TEAMWORK", "FINALE", "LEGACY_CODE"),
                List.copyOf(rows.keySet()));
        assertEquals(0L, rows.get("FIRST_SOLVE"));
        assertEquals(3L, rows.get("SPEEDRUN"));
    }

    @Test
    void timesAndPuzzleNamesAreFormattedForTheTables() {
        assertEquals("1:23.4", AdminUi.time(83_450));
        assertEquals("-", AdminUi.time(null));
        assertEquals("Twin Clockwork", AdminUi.puzzleName(4));
        assertEquals("Full Run", AdminUi.puzzleName(6));
    }
}
