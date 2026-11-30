package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoopbackPuzzleChannelTest {
    @Test
    void endpointsDeliverToEachOtherWithTheSenderAsFrom() {
        LoopbackPuzzleChannel[] pair = LoopbackPuzzleChannel.pair();
        List<String> kingOneHeard = new ArrayList<>();
        List<String> kingTwoHeard = new ArrayList<>();
        pair[0].subscribe("p", (from, type, payload) -> kingOneHeard.add(from + ":" + type + ":" + payload));
        pair[1].subscribe("p", (from, type, payload) -> kingTwoHeard.add(from + ":" + type + ":" + payload));

        pair[0].send("p", "HI", "1");
        pair[1].send("p", "HELLO", "2");
        pair[1].send("other", "IGNORED", "3");

        assertEquals(List.of("PLAYER_A:HI:1"), kingTwoHeard);
        assertEquals(List.of("PLAYER_B:HELLO:2"), kingOneHeard);
        assertTrue(pair[0].isLocal(PlayerId.PLAYER_A));
        assertFalse(pair[0].isLocal(PlayerId.PLAYER_B));
    }

    @Test
    void repliesAreQueuedInsteadOfNested() {
        LoopbackPuzzleChannel[] pair = LoopbackPuzzleChannel.pair();
        List<String> order = new ArrayList<>();
        pair[1].subscribe("p", (from, type, payload) -> {
            order.add("B got " + type);
            if ("PING".equals(type)) {
                pair[1].send("p", "PONG", "");
                order.add("B sent PONG");
            }
        });
        pair[0].subscribe("p", (from, type, payload) -> order.add("A got " + type));

        pair[0].send("p", "PING", "");

        assertEquals(List.of("B got PING", "B sent PONG", "A got PONG"), order);
    }

    @Test
    void splitScreenChannelOwnsBothKingsAndSendsNothing() {
        PuzzleChannel local = PuzzleChannel.splitScreen();
        assertTrue(local.isLocal(PlayerId.PLAYER_A));
        assertTrue(local.isLocal(PlayerId.PLAYER_B));
        local.send("p", "X", ""); // must not throw
    }
}
