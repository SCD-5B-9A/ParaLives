package com.paralives.engine.coop;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.finale.LogicGrid.Glyph;
import com.paralives.engine.finale.ParadoxEngine;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.network.CoopLink;
import com.paralives.engine.network.CoopSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Undo and restart stay consistent between two "laptops" over a real localhost connection. */
class UndoLanTest {
    @Test
    void undoAndRestartAreMirroredOnBothLaptops() throws Exception {
        try (CoopSession host = new CoopSession(CoopLink.host(0, PlayerId.PLAYER_A))) {
            try (CoopSession client = new CoopSession(
                    CoopLink.join("127.0.0.1", host.link().localPort(), PlayerId.PLAYER_B))) {
                pump(host, client, "connected", () -> host.isConnected() && client.isConnected());

                LanPuzzleChannel hostChannel = new LanPuzzleChannel(PlayerId.PLAYER_A);
                LanPuzzleChannel clientChannel = new LanPuzzleChannel(PlayerId.PLAYER_B);
                hostChannel.attach(host);
                clientChannel.attach(client);
                CoopPuzzles hostPuzzles = new CoopPuzzles(hostChannel);
                CoopPuzzles clientPuzzles = new CoopPuzzles(clientChannel);
                GameEventBus clientBus = new GameEventBus();
                List<GameEvent> clientEvents = new ArrayList<>();
                clientBus.subscribeAll(clientEvents::add);
                clientPuzzles.setEventBus(clientBus);

                // Morse: King 2 sends from the client laptop and undoes there; the host follows.
                TransmissionPuzzle hostMorse = hostPuzzles.transmission();
                TransmissionPuzzle clientMorse = clientPuzzles.transmission();
                hostMorse.viewOpened(PlayerId.PLAYER_A);
                clientMorse.viewOpened(PlayerId.PLAYER_B);
                pump(host, client, "both at the transmitter", () -> hostMorse.bothPresent() && clientMorse.bothPresent());

                clientMorse.sendDash();
                pump(host, client, "dash arrived", () -> hostMorse.signal().equals("-"));
                clientMorse.sendDot();
                pump(host, client, "dot arrived", () -> hostMorse.signal().equals("-.")
                        && clientMorse.canUndo(PlayerId.PLAYER_B));
                clientMorse.undo();
                pump(host, client, "undo mirrored", () -> hostMorse.signal().equals("-")
                        && clientMorse.signal().equals("-"));
                assertTrue(hostPuzzles.undoUsed(1));
                pump(host, client, "client knows undo was used", () -> clientPuzzles.undoUsed(1));
                assertTrue(clientEvents.stream().anyMatch(event -> event instanceof GameEvent.CommandUndone undone
                        && undone.puzzleNumber() == 1), "the client publishes CommandUndone too");

                // Restart from King 1's laptop empties the client's signal as well.
                hostMorse.restart();
                pump(host, client, "restart mirrored", () -> clientMorse.signal().isEmpty()
                        && clientMorse.resetCount() == 1);
                assertFalse(clientMorse.canUndo(PlayerId.PLAYER_B));
                pump(host, client, "client published the reset",
                        () -> clientEvents.contains(new GameEvent.PuzzleReset(1)));

                // Logic grid: each laptop undoes only its own king's placement.
                ParadoxEngine hostEngine = hostPuzzles.paradoxEngine();
                ParadoxEngine clientEngine = clientPuzzles.paradoxEngine();
                hostEngine.viewOpened(PlayerId.PLAYER_A);
                clientEngine.viewOpened(PlayerId.PLAYER_B);
                pump(host, client, "both at the engine", () -> hostEngine.bothPresent() && clientEngine.bothPresent());
                hostEngine.setGlyph(2, Glyph.STAR);
                clientEngine.setEnergy(2, com.paralives.engine.finale.LogicGrid.Energy.SOLAR);
                pump(host, client, "placements mirrored", () -> clientEngine.glyphAt(2) == Glyph.STAR
                        && hostEngine.energyAt(2) != null);
                clientEngine.undo(PlayerId.PLAYER_B);
                pump(host, client, "King 2's undo mirrored", () -> hostEngine.energyAt(2) == null
                        && clientEngine.energyAt(2) == null);
                assertEquals(Glyph.STAR, hostEngine.glyphAt(2), "King 1's symbol stays");
                assertEquals(Glyph.STAR, clientEngine.glyphAt(2));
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
