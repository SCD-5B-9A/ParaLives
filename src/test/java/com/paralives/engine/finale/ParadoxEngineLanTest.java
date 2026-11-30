package com.paralives.engine.finale;

import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.LanPuzzleChannel;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.network.CoopLink;
import com.paralives.engine.network.CoopSession;
import org.junit.jupiter.api.Test;

import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** The whole finale played by two "laptops" over a real TCP connection on localhost. */
class ParadoxEngineLanTest {
    @Test
    void theFinaleIsPlayableOverARealConnection() throws Exception {
        try (CoopSession host = new CoopSession(CoopLink.host(0, PlayerId.PLAYER_A))) {
            try (CoopSession client = new CoopSession(
                    CoopLink.join("127.0.0.1", host.link().localPort(), PlayerId.PLAYER_B))) {
                pump(host, client, "connected", () -> host.isConnected() && client.isConnected());

                LanPuzzleChannel hostChannel = new LanPuzzleChannel(PlayerId.PLAYER_A);
                LanPuzzleChannel clientChannel = new LanPuzzleChannel(PlayerId.PLAYER_B);
                hostChannel.attach(host);
                clientChannel.attach(client);
                ParadoxEngine kingOne = new CoopPuzzles(hostChannel).paradoxEngine();
                ParadoxEngine kingTwo = new CoopPuzzles(clientChannel).paradoxEngine();

                kingOne.viewOpened(PlayerId.PLAYER_A);
                kingTwo.viewOpened(PlayerId.PLAYER_B);
                pump(host, client, "both at the engine", () -> kingOne.bothPresent() && kingTwo.bothPresent());

                // Phase 1: symbols from King 1's laptop, energies from King 2's.
                for (int i = 0; i < LogicGrid.POSITIONS; i++) {
                    kingOne.setGlyph(i, LogicGrid.SOLUTION_GLYPHS[i]);
                    kingTwo.setEnergy(i, LogicGrid.SOLUTION_ENERGIES[i]);
                }
                pump(host, client, "grid mirrored", () -> kingTwo.glyphAt(4) == LogicGrid.Glyph.SUN
                        && kingOne.energyAt(4) == Energy.VOID);
                kingTwo.engage(PlayerId.PLAYER_B);
                pump(host, client, "calibration on both",
                        () -> kingOne.phase() == ParadoxEngine.Phase.CALIBRATION
                                && kingTwo.phase() == ParadoxEngine.Phase.CALIBRATION);

                // Phase 2: each laptop sets its own king's controls.
                for (Energy energy : Energy.values()) {
                    ParadoxEngine side = EnergyCalibration.ownerOf(energy) == PlayerId.PLAYER_A ? kingOne : kingTwo;
                    side.setThreshold(energy, EnergyCalibration.SOLUTION[energy.ordinal()]);
                }
                // Wait for every threshold: King 2 sends Void before Frost, so Void alone isn't enough.
                pump(host, client, "thresholds reached the host", () -> java.util.Arrays.stream(Energy.values())
                        .allMatch(e -> kingOne.threshold(e) == EnergyCalibration.SOLUTION[e.ordinal()]));
                kingOne.channel(PlayerId.PLAYER_A);
                pump(host, client, "commander on both", () -> kingTwo.phase() == ParadoxEngine.Phase.COMMANDER);

                // Phase 3: both answer every sequence in time.
                for (int hit = 1; hit <= CommanderBattle.HITS_TO_WIN; hit++) {
                    int answer = kingTwo.battle().current().answer();
                    kingTwo.answer(PlayerId.PLAYER_B, answer);
                    pump(host, client, "King 2's answer reached the host",
                            () -> kingOne.battle().hasAnswered(PlayerId.PLAYER_B));
                    kingOne.answer(PlayerId.PLAYER_A, answer);
                    int expectedHits = hit;
                    pump(host, client, "hit " + hit + " mirrored", () -> kingTwo.battle().hits() == expectedHits);
                }
                pump(host, client, "victory on both", () -> kingOne.isSolved() && kingTwo.isSolved());
                assertTrue(kingOne.solveDurationMs() >= 0);
                assertTrue(kingTwo.solveDurationMs() >= 0);
                assertEquals(CommanderBattle.HITS_TO_WIN, kingTwo.battle().hits());
            }
        }
    }

    private static void pump(CoopSession host, CoopSession client, String what, BooleanSupplier condition)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000; // upper bound only; generous for busy machines
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                fail("Timed out waiting for: " + what);
            }
            long now = System.currentTimeMillis();
            host.tick(null, now);
            client.tick(null, now);
            Thread.sleep(10);
        }
    }
}
