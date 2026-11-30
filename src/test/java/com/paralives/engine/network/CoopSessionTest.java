package com.paralives.engine.network;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import static com.paralives.engine.network.CoopLinkTest.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoopSessionTest {
    private static PeerState state(PlayerId player, int scene, boolean atGate) {
        return new PeerState(player, player == PlayerId.PLAYER_A ? "Realm 1" : "Realm 2",
                scene, 5000, 95, 4, 4, atGate);
    }

    @Test
    void gateOpensOnlyWhenBothKingsArrived() {
        PeerState kingOneWaiting = state(PlayerId.PLAYER_A, 0, true);

        assertFalse(CoopSession.bothReachedGate(kingOneWaiting, null), "no partner info yet");
        assertFalse(CoopSession.bothReachedGate(kingOneWaiting, state(PlayerId.PLAYER_B, 0, false)));
        assertTrue(CoopSession.bothReachedGate(kingOneWaiting, state(PlayerId.PLAYER_B, 0, true)));
        assertFalse(CoopSession.bothReachedGate(state(PlayerId.PLAYER_A, 0, false),
                state(PlayerId.PLAYER_B, 0, true)), "local king has not arrived");
    }

    @Test
    void gateOpensIfPartnerAlreadyWentThrough() {
        // The partner saw both kings at the gate first and moved on to the next scene.
        assertTrue(CoopSession.bothReachedGate(state(PlayerId.PLAYER_A, 0, true),
                state(PlayerId.PLAYER_B, 1, false)));
    }

    @Test
    void sessionsShareStateOverTheNetwork() throws Exception {
        try (CoopSession host = new CoopSession(CoopLink.host(0, PlayerId.PLAYER_A))) {
            try (CoopSession client = new CoopSession(
                    CoopLink.join("127.0.0.1", host.link().localPort(), PlayerId.PLAYER_B))) {
                await("connected", () -> host.isConnected() && client.isConnected());
                assertNull(host.partnerState());

                PeerState kingOne = state(PlayerId.PLAYER_A, 0, true);
                PeerState kingTwo = state(PlayerId.PLAYER_B, 0, true);
                await("states exchanged", () -> {
                    long now = System.currentTimeMillis();
                    host.tick(kingOne, now);
                    client.tick(kingTwo, now);
                    return kingTwo.equals(host.partnerState()) && kingOne.equals(client.partnerState());
                });

                assertTrue(CoopSession.bothReachedGate(kingOne, host.partnerState()));
                assertEquals("Realm 2", host.partnerState().realmName());
            }
        }
    }

    @Test
    void visibleChangesAreDetected() {
        PeerState base = state(PlayerId.PLAYER_A, 0, false);
        assertFalse(base.differsVisiblyFrom(new PeerState(PlayerId.PLAYER_A, "Realm 1", 0, 5000.4, 95, 4, 4, false)));
        assertTrue(base.differsVisiblyFrom(new PeerState(PlayerId.PLAYER_A, "Realm 1", 0, 5006, 95, 4, 4, false)));
        assertTrue(base.differsVisiblyFrom(state(PlayerId.PLAYER_A, 0, true)));
        assertTrue(base.differsVisiblyFrom(null));
    }
}
