package com.paralives.engine.network;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class CoopLinkTest {
    private final List<AutoCloseable> toClose = new ArrayList<>();

    @AfterEach
    void closeAll() throws Exception {
        for (AutoCloseable closeable : toClose) {
            closeable.close();
        }
    }

    private <T extends AutoCloseable> T track(T closeable) {
        toClose.add(closeable);
        return closeable;
    }

    @Test
    void hostAndClientConnectAndExchangeStateBothWays() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        assertEquals(CoopLink.Status.WAITING_FOR_PARTNER, host.status());

        CoopLink client = track(CoopLink.join("127.0.0.1", host.localPort(), PlayerId.PLAYER_B));
        await("both sides connected",
                () -> host.status() == CoopLink.Status.CONNECTED && client.status() == CoopLink.Status.CONNECTED);
        assertEquals(PlayerId.PLAYER_B, host.partnerPlayer());
        assertEquals(PlayerId.PLAYER_A, client.partnerPlayer());

        PeerState hostState = new PeerState(PlayerId.PLAYER_A, "Realm 1", 0, 1500, 27, 1, 4, false);
        PeerState clientState = new PeerState(PlayerId.PLAYER_B, "Realm 2", 0, 900, 18, 0, 4, false);
        host.send(new CoopMessage.StateUpdate(hostState));
        client.send(new CoopMessage.StateUpdate(clientState));

        assertEquals(hostState, receiveState(client));
        assertEquals(clientState, receiveState(host));
    }

    @Test
    void longSessionsStayConnected() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        CoopLink client = track(CoopLink.join("127.0.0.1", host.localPort(), PlayerId.PLAYER_B));
        await("connected", () -> host.status() == CoopLink.Status.CONNECTED
                && client.status() == CoopLink.Status.CONNECTED);

        // A few minutes of play at 20 updates per second, compressed.
        for (int i = 0; i < 500; i++) {
            client.send(new CoopMessage.StateUpdate(
                    new PeerState(PlayerId.PLAYER_B, "Realm 2", 0, i * 6.0, i % 100, 0, 4, false)));
        }
        PeerState last = null;
        long deadline = System.currentTimeMillis() + 20_000; // upper bound only; generous for busy machines
        while ((last == null || last.worldX() < 499 * 6.0) && System.currentTimeMillis() < deadline) {
            CoopMessage message = host.poll();
            if (message instanceof CoopMessage.StateUpdate update) {
                last = update.state();
            } else {
                Thread.sleep(5);
            }
        }
        assertEquals(499 * 6.0, last == null ? -1 : last.worldX(), 0.001);
        assertEquals(CoopLink.Status.CONNECTED, host.status());
        assertEquals(CoopLink.Status.CONNECTED, client.status());
    }

    @Test
    void keepAliveHoldsAnIdleConnectionOpen() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        CoopLink client = track(CoopLink.join("127.0.0.1", host.localPort(), PlayerId.PLAYER_B));
        await("connected", () -> host.status() == CoopLink.Status.CONNECTED
                && client.status() == CoopLink.Status.CONNECTED);

        Thread.sleep(CoopLink.READ_TIMEOUT_MS + 1500L); // no game messages at all

        assertEquals(CoopLink.Status.CONNECTED, host.status());
        assertEquals(CoopLink.Status.CONNECTED, client.status());
    }

    @Test
    void goodbyeTellsThePartnerTheyLeft() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        CoopLink client = track(CoopLink.join("localhost", host.localPort(), PlayerId.PLAYER_B));
        await("connected", () -> host.status() == CoopLink.Status.CONNECTED
                && client.status() == CoopLink.Status.CONNECTED);

        client.close();

        await("host sees partner left", () -> host.status() == CoopLink.Status.DISCONNECTED);
        assertTrue(host.statusDetail().contains("left"), host.statusDetail());
    }

    @Test
    void bothLaptopsChoosingTheSameKingIsRejected() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        CoopLink client = track(CoopLink.join("127.0.0.1", host.localPort(), PlayerId.PLAYER_A));

        await("both rejected", () -> host.status() == CoopLink.Status.DISCONNECTED
                && client.status() == CoopLink.Status.DISCONNECTED);
    }

    @Test
    void joiningAPortWithNoGameFailsWithAHelpfulMessage() throws Exception {
        int unusedPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            unusedPort = probe.getLocalPort();
        }
        CoopLink client = track(CoopLink.join("127.0.0.1", unusedPort, PlayerId.PLAYER_B));

        await("join failed", () -> client.status() == CoopLink.Status.FAILED);
        assertTrue(client.statusDetail().contains("No game is hosted"), client.statusDetail());
    }

    @Test
    void hostingOnAPortInUseThrowsImmediately() throws Exception {
        CoopLink first = track(CoopLink.host(0, PlayerId.PLAYER_A));
        IOException error = assertThrows(IOException.class,
                () -> track(CoopLink.host(first.localPort(), PlayerId.PLAYER_A)));
        assertTrue(error.getMessage().contains("already in use"), error.getMessage());
    }

    @Test
    void unexpectedObjectTypesAreRefused() throws Exception {
        CoopLink host = track(CoopLink.host(0, PlayerId.PLAYER_A));
        // The host drops the connection as soon as it sees the foreign class, so writing or
        // closing on our side may fail with "broken pipe"; that is the expected outcome.
        try (Socket intruder = new Socket("127.0.0.1", host.localPort())) {
            try {
                ObjectOutputStream out = new ObjectOutputStream(intruder.getOutputStream());
                out.writeObject(new ArrayList<>(List.of("not a game message")));
                out.flush();
            } catch (IOException expectedWhenHostHangsUp) {
                // fine
            }
            await("host refuses the data", () -> host.status() == CoopLink.Status.DISCONNECTED);
        }
        assertEquals(CoopLink.Status.DISCONNECTED, host.status());
    }

    private static PeerState receiveState(CoopLink link) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15_000; // upper bound only
        while (System.currentTimeMillis() < deadline) {
            CoopMessage message = link.poll();
            if (message instanceof CoopMessage.StateUpdate update) {
                return update.state();
            }
            Thread.sleep(10);
        }
        return fail("no state update received");
    }

    static void await(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000; // upper bound only; generous for busy machines
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                fail("Timed out waiting for: " + what);
            }
            Thread.sleep(10);
        }
    }
}
