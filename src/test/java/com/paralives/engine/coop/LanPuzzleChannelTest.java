package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;
import com.paralives.engine.network.CoopLink;
import com.paralives.engine.network.CoopSession;
import org.junit.jupiter.api.Test;

import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Co-op puzzles played over a real TCP connection on localhost. */
class LanPuzzleChannelTest {

    @Test
    void puzzleEventsTravelBothWaysOverARealConnection() throws Exception {
        try (CoopSession host = new CoopSession(CoopLink.host(0, PlayerId.PLAYER_A))) {
            try (CoopSession client = new CoopSession(
                    CoopLink.join("127.0.0.1", host.link().localPort(), PlayerId.PLAYER_B))) {
                pump(host, client, "connected", () -> host.isConnected() && client.isConnected());

                LanPuzzleChannel hostChannel = new LanPuzzleChannel(PlayerId.PLAYER_A);
                LanPuzzleChannel clientChannel = new LanPuzzleChannel(PlayerId.PLAYER_B);
                hostChannel.attach(host);
                clientChannel.attach(client);
                CoopPuzzles kingOne = new CoopPuzzles(hostChannel);
                CoopPuzzles kingTwo = new CoopPuzzles(clientChannel);

                // Presence crosses the network in both directions.
                kingTwo.transmission().viewOpened(PlayerId.PLAYER_B);
                kingOne.transmission().viewOpened(PlayerId.PLAYER_A);
                pump(host, client, "both present",
                        () -> kingOne.transmission().bothPresent() && kingTwo.transmission().bothPresent());

                // King 2 -> King 1: Morse signals.
                kingTwo.transmission().sendDash();
                kingTwo.transmission().sendDot();
                pump(host, client, "signal received", () -> "-.".equals(kingOne.transmission().signal()));

                // King 1 -> King 2: the authority's state, including a wrong guess.
                kingOne.transmission().guess("KING");
                pump(host, client, "wrong guess mirrored", () -> kingTwo.transmission().wrongGuesses() == 1);
                assertEquals("-.", kingTwo.transmission().signal());

                // Solving on King 1's laptop opens the puzzle on King 2's too.
                kingOne.transmission().guess("CROWN");
                pump(host, client, "solved on both", () -> kingTwo.transmission().isSolved());
                assertTrue(kingOne.transmission().isSolved());

                // The Codebreaker gate: each laptop reports its own king.
                kingTwo.codebreaker().codeAccepted(PlayerId.PLAYER_B);
                pump(host, client, "King 2's code reached the host",
                        () -> kingOne.codebreaker().isCracked(PlayerId.PLAYER_B));
                kingOne.codebreaker().codeAccepted(PlayerId.PLAYER_A);
                pump(host, client, "gate open on both", () -> kingTwo.codebreaker().isSolved());
            }
        }
    }

    /** Runs both sessions' ticks (as the game screens would) until the condition holds. */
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
