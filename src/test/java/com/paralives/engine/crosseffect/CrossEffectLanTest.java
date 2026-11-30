package com.paralives.engine.crosseffect;

import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.LanPuzzleChannel;
import com.paralives.engine.events.GameEvent;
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

/** Cross-dimension effects between two laptops over a real localhost connection. */
class CrossEffectLanTest {

    @Test
    void kingOnePullsALeverAndKingTwosPathOpensOnTheOtherLaptop() throws Exception {
        try (CoopSession host = new CoopSession(CoopLink.host(0, PlayerId.PLAYER_A))) {
            try (CoopSession client = new CoopSession(
                    CoopLink.join("127.0.0.1", host.link().localPort(), PlayerId.PLAYER_B))) {
                pump(host, client, "connected", () -> host.isConnected() && client.isConnected());

                LanPuzzleChannel hostChannel = new LanPuzzleChannel(PlayerId.PLAYER_A);
                LanPuzzleChannel clientChannel = new LanPuzzleChannel(PlayerId.PLAYER_B);
                hostChannel.attach(host);
                clientChannel.attach(client);
                CrossDimensionWorld kingOne = new CoopPuzzles(hostChannel).crossEffects(king -> 1.0);
                CrossDimensionWorld kingTwo = new CoopPuzzles(clientChannel).crossEffects(king -> 0.92);
                List<GameEvent.CrossEffectFired> onKingTwosLaptop = new ArrayList<>();
                kingTwo.setEventSink(event -> onKingTwosLaptop.add((GameEvent.CrossEffectFired) event));

                // King 2's laptop cannot pull King 1's lever...
                assertFalse(kingTwo.interact(CrossEffectLayout.LEVER, PlayerId.PLAYER_A));
                // ...but King 1 can, and the path opens on King 2's laptop.
                assertTrue(kingOne.interact(CrossEffectLayout.LEVER, PlayerId.PLAYER_A));
                pump(host, client, "path open on King 2's laptop",
                        () -> kingTwo.isOpen(CrossEffectLayout.HIDDEN_PATH));
                assertTrue(kingTwo.isActivated(CrossEffectLayout.LEVER), "the lever shows as pulled there too");
                assertEquals(1, onKingTwosLaptop.size());
                assertTrue(onKingTwosLaptop.getFirst().remote());

                // And the other way: King 2's valve drains King 1's flood.
                assertTrue(kingTwo.interact(CrossEffectLayout.VALVE, PlayerId.PLAYER_B));
                pump(host, client, "flood drained on King 1's laptop",
                        () -> kingOne.isOpen(CrossEffectLayout.FLOOD));
                assertEquals(kingOne.firedEffects(), kingTwo.firedEffects());
            }
        }
    }

    private static void pump(CoopSession host, CoopSession client, String what, BooleanSupplier condition)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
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
