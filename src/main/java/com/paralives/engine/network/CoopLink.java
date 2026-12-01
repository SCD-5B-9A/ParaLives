package com.paralives.engine.network;

import com.paralives.engine.input.PlayerId;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.BindException;
import java.net.ConnectException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A two-way TCP connection between the two laptops of a LAN co-op game.
 *
 * <p>One laptop {@link #host hosts} on a port; the other {@link #join joins} with the host's
 * IP address and that port. Connecting happens on background threads, so the UI never
 * freezes; poll {@link #status()} and {@link #poll()} from the game loop.
 *
 * <p>Incoming objects are filtered to the game's own message types before they are
 * deserialized, so a stray program on the port cannot make the game load arbitrary classes.
 */
public final class CoopLink implements AutoCloseable {
    /** Lifecycle of the connection, as returned by {@link #status()}. */
    public enum Status {
        /** Host is listening and no partner has joined yet. */
        WAITING_FOR_PARTNER,
        /** Client is trying to reach the host. */
        CONNECTING,
        /** Both sides exchanged a valid {@link CoopMessage.Hello}. */
        CONNECTED,
        /** The partner left, the connection dropped, or the handshake failed. */
        DISCONNECTED,
        /** Hosting or joining could not start (port in use, host unreachable, ...). */
        FAILED,
        /** {@link #close()} was called locally. */
        CLOSED
    }

    /** TCP port used when the players do not choose one. */
    public static final int DEFAULT_PORT = 54545;
    /** No message for this long means the partner is gone (they send a heartbeat every ~250 ms). */
    static final int READ_TIMEOUT_MS = 6000;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    /** The writer sends a {@link CoopMessage.Ping} if it has been idle this long. */
    static final long KEEPALIVE_MS = 1000;

    static final Set<Class<?>> ALLOWED_CLASSES = Set.of(
            CoopMessage.Hello.class,
            CoopMessage.StateUpdate.class,
            CoopMessage.Ping.class,
            CoopMessage.PuzzleEvent.class,
            CoopMessage.Goodbye.class,
            PeerState.class,
            PlayerId.class,
            Enum.class,
            String.class);

    private final PlayerId localPlayer;
    private final BlockingDeque<CoopMessage> outbox = new LinkedBlockingDeque<>();
    private final ConcurrentLinkedQueue<CoopMessage> inbox = new ConcurrentLinkedQueue<>();
    private final AtomicReference<Status> status = new AtomicReference<>();
    private volatile String statusDetail = "";
    private volatile PlayerId partnerPlayer;
    private volatile ServerSocket serverSocket;
    private volatile Socket socket;
    private volatile int localPort;

    private CoopLink(PlayerId localPlayer, Status initialStatus) {
        this.localPlayer = Objects.requireNonNull(localPlayer, "localPlayer");
        this.status.set(initialStatus);
    }

    /**
     * Starts listening on {@code port} (0 picks a free port) and accepts one partner in the
     * background. Throws immediately if the port cannot be opened, e.g. it is already in use.
     */
    public static CoopLink host(int port, PlayerId localPlayer) throws IOException {
        CoopLink link = new CoopLink(localPlayer, Status.WAITING_FOR_PARTNER);
        ServerSocket server = new ServerSocket();
        try {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(port));
        } catch (BindException exception) {
            server.close();
            throw new IOException("Port " + port + " is already in use. Try another port.", exception);
        }
        link.serverSocket = server;
        link.localPort = server.getLocalPort();
        Thread.ofVirtual().name( "coop-accept").start(link::acceptPartner);
        return link;
    }

    /** Connects to a host in the background; watch {@link #status()} for the outcome. */
    public static CoopLink join(String hostAddress, int port, PlayerId localPlayer) {
        CoopLink link = new CoopLink(localPlayer, Status.CONNECTING);
        String address = hostAddress == null ? "" : hostAddress.trim();
        Thread.ofVirtual().name("coop-connect").start(() -> link.connectToHost(address, port));
        return link;
    }

    private void acceptPartner() {
        try {
            Socket accepted = serverSocket.accept();
            closeQuietly(serverSocket); // exactly one partner per game
            startSession(accepted);
        } catch (IOException exception) {
            if (status.get() != Status.CLOSED) {
                fail(Status.FAILED, "Stopped waiting for a partner: " + exception.getMessage());
            }
        }
    }

    private void connectToHost(String address, int port) {
        try {
            if (address.isEmpty()) {
                throw new UnknownHostException("No host address entered");
            }
            Socket connected = new Socket();
            connected.connect(new InetSocketAddress(address, port), CONNECT_TIMEOUT_MS);
            startSession(connected);
        } catch (UnknownHostException exception) {
            fail(Status.FAILED, "Unknown host address: " + address);
        } catch (ConnectException | SocketTimeoutException exception) {
            fail(Status.FAILED, "No game is hosted at " + address + ":" + port
                    + ". Check the IP and port, and that both laptops are on the same network.");
        } catch (IOException exception) {
            fail(Status.FAILED, "Could not connect: " + exception.getMessage());
        }
    }

    private void startSession(Socket connected) throws IOException {
        if (status.get() == Status.CLOSED) {
            closeQuietly(connected);
            return;
        }
        socket = connected;
        connected.setTcpNoDelay(true);
        connected.setSoTimeout(READ_TIMEOUT_MS);
        ObjectOutputStream out = new ObjectOutputStream(
                new BufferedOutputStream(connected.getOutputStream()));
        out.flush(); // send the stream header before blocking on the partner's header
        ObjectInputStream in = new ObjectInputStream(
                new BufferedInputStream(connected.getInputStream()));
        in.setObjectInputFilter(CoopLink::filter);

        outbox.addFirst(new CoopMessage.Hello(CoopMessage.PROTOCOL_VERSION, localPlayer));
        Thread.ofVirtual().name("coop-writer").start(() -> writeLoop(out));
        Thread.ofVirtual().name("coop-reader").start(() -> readLoop(in));
    }

    private void writeLoop(ObjectOutputStream out) {
        long lastWriteMs = System.currentTimeMillis();
        try {
            while (isOpen()) {
                CoopMessage message = outbox.poll(200, TimeUnit.MILLISECONDS);
                if (message == null) {
                    if (System.currentTimeMillis() - lastWriteMs < KEEPALIVE_MS) {
                        continue;
                    }
                    message = new CoopMessage.Ping();
                }
                lastWriteMs = System.currentTimeMillis();
                out.writeObject(message);
                out.reset(); // don't let the stream cache every message we ever sent
                out.flush();
                if (message instanceof CoopMessage.Goodbye) {
                    return;
                }
            }
        } catch (IOException exception) {
            fail(Status.DISCONNECTED, "Lost connection to your partner.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void readLoop(ObjectInputStream in) {
        try {
            while (isOpen()) {
                Object value = in.readObject();
                if (!(value instanceof CoopMessage message)) {
                    continue;
                }
                switch (message) {
                    case CoopMessage.Hello hello -> handleHello(hello);
                    case CoopMessage.Ping ping -> {
                        // keep-alive only: receiving it already reset the read timeout
                    }
                    case CoopMessage.Goodbye goodbye -> {
                        fail(Status.DISCONNECTED, "Your partner left the game"
                                + (goodbye.reason().isBlank() ? "." : ": " + goodbye.reason()));
                        return;
                    }
                    case CoopMessage.PuzzleEvent event -> {
                        if (status.get() == Status.CONNECTED) {
                            inbox.add(event);
                        }
                    }
                    case CoopMessage.StateUpdate update -> {
                        if (status.get() == Status.CONNECTED) {
                            inbox.add(update);
                        }
                    }
                }
            }
        } catch (SocketTimeoutException exception) {
            fail(Status.DISCONNECTED, "Your partner stopped responding.");
        } catch (EOFException | SocketException exception) {
            fail(Status.DISCONNECTED, "Lost connection to your partner.");
        } catch (IOException | ClassNotFoundException exception) {
            fail(Status.DISCONNECTED, "Received invalid data from the partner's game.");
        }
    }

    private void handleHello(CoopMessage.Hello hello) {
        if (hello.protocolVersion() != CoopMessage.PROTOCOL_VERSION) {
            send(new CoopMessage.Goodbye("game versions differ"));
            fail(Status.DISCONNECTED, "Your partner is running a different version of the game.");
        } else if (hello.player() == localPlayer) {
            send(new CoopMessage.Goodbye("both laptops chose the same player"));
            fail(Status.DISCONNECTED, "Both laptops are playing as the same king.");
        } else {
            partnerPlayer = hello.player();
            status.compareAndSet(Status.WAITING_FOR_PARTNER, Status.CONNECTED);
            status.compareAndSet(Status.CONNECTING, Status.CONNECTED);
            statusDetail = "";
        }
    }

    private static ObjectInputFilter.Status filter(ObjectInputFilter.FilterInfo info) {
        // Per-object limits only: references() counts over the whole long-lived stream.
        if (info.depth() > 5 || info.arrayLength() > 64) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) {
            return ObjectInputFilter.Status.UNDECIDED;
        }
        return ALLOWED_CLASSES.contains(type)
                ? ObjectInputFilter.Status.ALLOWED
                : ObjectInputFilter.Status.REJECTED;
    }

    /**
     * Queues a message for the partner. State updates are dropped until the handshake has
     * finished, so the partner always receives our {@link CoopMessage.Hello} first.
     */
    public void send(CoopMessage message) {
        Objects.requireNonNull(message, "message");
        if ((message instanceof CoopMessage.StateUpdate || message instanceof CoopMessage.PuzzleEvent)
                && status.get() != Status.CONNECTED) {
            return;
        }
        if (isOpen()) {
            outbox.add(message);
        }
    }

    /** Next message received from the partner, or null. */
    public CoopMessage poll() {
        return inbox.poll();
    }

    /** Current connection status; see {@link #statusDetail()} for an explanation. */
    public Status status() {
        return status.get();
    }

    /** Human-readable explanation of the current status (empty when all is well). */
    public String statusDetail() {
        return statusDetail;
    }

    /** The player controlled on this machine. */
    public PlayerId localPlayer() {
        return localPlayer;
    }

    /** The partner's player, once connected. */
    public PlayerId partnerPlayer() {
        return partnerPlayer;
    }

    /** Port the host is listening on (useful when hosting on port 0). */
    public int localPort() {
        return localPort;
    }

    private boolean isOpen() {
        Status current = status.get();
        return current == Status.WAITING_FOR_PARTNER
                || current == Status.CONNECTING
                || current == Status.CONNECTED;
    }

    private void fail(Status newStatus, String detail) {
        Status previous;
        do {
            previous = status.get();
            if (previous == Status.CLOSED || previous == Status.DISCONNECTED || previous == Status.FAILED) {
                return; // keep the first reason
            }
        } while (!status.compareAndSet(previous, newStatus));
        statusDetail = detail;
        closeQuietly(socket);
        closeQuietly(serverSocket);
    }

    /** Tells the partner we are leaving (best effort) and closes the connection. */
    @Override
    public void close() {
        if (status.get() == Status.CONNECTED && socket != null) {
            try {
                // The writer thread owns the stream; queue the goodbye and give it a moment.
                outbox.add(new CoopMessage.Goodbye("left the game"));
                Thread.sleep(150);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        status.set(Status.CLOSED);
        closeQuietly(socket);
        closeQuietly(serverSocket);
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
            // closing is best effort
        }
    }

    /**
     * IPv4 addresses of this machine on the local network, for showing to the host so they
     * can tell the other player what to type. Loopback and virtual adapters are skipped.
     */
    public static List<String> localNetworkAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                    continue;
                }
                String name = nic.getName().toLowerCase();
                if (name.startsWith("docker") || name.startsWith("br-") || name.startsWith("veth")
                        || name.startsWith("virbr") || name.startsWith("vmnet")) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        addresses.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException ignored) {
            // fall through with whatever we found
        }
        return addresses;
    }
}
