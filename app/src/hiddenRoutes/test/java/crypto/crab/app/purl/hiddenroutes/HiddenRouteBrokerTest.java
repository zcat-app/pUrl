package crypto.crab.app.purl.hiddenroutes;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Actual wire exchanges; no mocked parser/connector and no external addresses. */
public final class HiddenRouteBrokerTest {
    private static final String HOST = "synthetic.onion";

    @Test public void admittedDomainForwardsExactBytesToLoopback() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            final var receipt = new java.util.concurrent.CompletableFuture<byte[]>();
            final var fixture = new Thread(() -> {
                try (final var socket = destination.accept()) {
                    socket.setSoTimeout(1000);
                    final byte[] bytes = read(socket, 4);
                    receipt.complete(bytes); socket.getOutputStream().write(new byte[]{9, 8, 7});
                } catch (Exception failure) { receipt.completeExceptionally(failure); }
            }, "p045-test-fixture");
            fixture.setDaemon(true); fixture.start();
            try (final var client = client(broker)) {
                greet(client); request(client, 1, HOST, destination.getLocalPort());
                assertEquals(0, read(client, 10)[1]);
                client.getOutputStream().write(new byte[]{0, (byte) 255, 2, 3});
                assertArrayEquals(new byte[]{9, 8, 7}, read(client, 3));
                assertArrayEquals(new byte[]{0, (byte) 255, 2, 3}, receipt.get(2, TimeUnit.SECONDS));
            }
            fixture.join(2000); assertFalse(fixture.isAlive());
            assertEquals(1, broker.connectorCalls.get()); assertEquals(1, broker.domainRequests.get());
            stopped(broker);
        }
    }

    @Test public void deniedDomainWrongPortAndIpNeverDial() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            for (final var host : new String[]{"denied.i2p", HOST + ".", HOST.toUpperCase()}) {
                try (final var socket = client(broker)) {
                    greet(socket); request(socket, 1, host, destination.getLocalPort()); assertEquals(2, read(socket, 10)[1]);
                }
            }
            try (final var socket = client(broker)) {
                greet(socket); request(socket, 1, HOST, destination.getLocalPort() == 65535 ? 1 : destination.getLocalPort() + 1);
                assertEquals(2, read(socket, 10)[1]);
            }
            for (final int type : new int[]{1, 4}) {
                try (final var socket = client(broker)) {
                    greet(socket);
                    final var bytes = new ByteArrayOutputStream();
                    bytes.write(new byte[]{5, 1, 0, (byte) type});
                    bytes.write(new byte[type == 1 ? 4 : 16]);
                    bytes.write(destination.getLocalPort() >> 8); bytes.write(destination.getLocalPort());
                    socket.getOutputStream().write(bytes.toByteArray()); assertEquals(2, read(socket, 10)[1]);
                }
            }
            assertEquals(6, broker.denied.get()); assertEquals(0, broker.connectorCalls.get());
            assertEquals(1, broker.ipv4Requests.get()); assertEquals(1, broker.ipv6Requests.get()); stopped(broker);
        }
    }

    @Test public void unsupportedAuthenticationCommandsAndAddressTypeNeverDial() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            try (final var socket = client(broker)) {
                socket.getOutputStream().write(new byte[]{5, 1, 2}); assertArrayEquals(new byte[]{5, (byte) 255}, read(socket, 2));
            }
            for (final int command : new int[]{2, 3}) {
                try (final var socket = client(broker)) {
                    greet(socket); request(socket, command, HOST, destination.getLocalPort()); assertEquals(7, read(socket, 10)[1]);
                }
            }
            try (final var socket = client(broker)) {
                greet(socket); socket.getOutputStream().write(new byte[]{5, 1, 0, 9}); assertEquals(8, read(socket, 10)[1]);
            }
            assertEquals(4, broker.unsupported.get()); assertEquals(0, broker.connectorCalls.get()); stopped(broker);
        }
    }

    @Test public void malformedAndTruncatedFramesNeverDial() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            for (final byte[] bytes : new byte[][]{{4}, {5, 0}, {5, 1},
                    {5, 1, 0, 5, 1, 1, 3}, {5, 1, 0, 5, 1, 0, 3, 0},
                    {5, 1, 0, 5, 1, 0, 3, 1, (byte) 255, 0, 80},
                    {5, 1, 0, 5, 1, 0, 3, (byte) 254}, {5, 1, 0, 5, 1, 0, 3, 5, 97}}) {
                try (final var socket = client(broker)) {
                    socket.getOutputStream().write(bytes); socket.shutdownOutput();
                    while (socket.getInputStream().read() != -1) { }
                }
            }
            await(() -> broker.active.get() == 0);
            assertEquals(8, broker.malformed.get()); assertEquals(0, broker.connectorCalls.get()); stopped(broker);
        }
    }

    @Test public void absoluteHandshakeDeadlineExpiresDespitePartialInput() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort(), 150, 500)) {
            try (final var socket = client(broker)) {
                socket.getOutputStream().write(new byte[]{5});
                Thread.sleep(90); socket.getOutputStream().write(new byte[]{1});
                assertEquals(-1, socket.getInputStream().read());
            }
            await(() -> broker.active.get() == 0);
            assertEquals(1, broker.timedOut.get()); assertEquals(0, broker.connectorCalls.get()); stopped(broker);
        }
    }

    @Test public void closeRetiresPartiallyParsedAdmissionAndAllWorkers() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            try (final var socket = client(broker)) {
                greet(socket); socket.getOutputStream().write(new byte[]{5, 1, 0, 3, 5, 97});
                await(() -> broker.domainRequests.get() == 1);
                broker.close(); assertEquals(-1, socket.getInputStream().read());
                assertTrue(broker.awaitStopped(2000)); assertEquals(0, broker.connectorCalls.get());
                try (final var replacement = client(broker)) { fail("Retired listener accepted a new generation"); }
                catch (IOException expected) { }
            }
        }
    }

    @Test public void saturationDoesNotQueueOrSpawnAdditionalSessions() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            final var sockets = new ArrayList<Socket>();
            try {
                for (int i = 0; i < HiddenRouteBroker.MAX_SESSIONS; i++) sockets.add(client(broker));
                await(() -> broker.active.get() == HiddenRouteBroker.MAX_SESSIONS);
                try (final var excess = client(broker)) { assertEquals(-1, excess.getInputStream().read()); }
                assertEquals(1, broker.saturated.get()); assertEquals(HiddenRouteBroker.MAX_SESSIONS, broker.highWater.get());
                stopped(broker); assertEquals(0, broker.connectorCalls.get());
            } finally { for (final var socket : sockets) socket.close(); }
        }
    }

    @Test public void closeCancelsAnAdmittedIdleRelay() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            try (final var socket = client(broker)) {
                greet(socket); request(socket, 1, HOST, destination.getLocalPort()); assertEquals(0, read(socket, 10)[1]);
                try (final var upstream = destination.accept()) {
                    upstream.setSoTimeout(2000); stopped(broker);
                    assertEquals(-1, socket.getInputStream().read()); assertEquals(-1, upstream.getInputStream().read());
                    assertEquals("Explicit cancellation is not a timeout", 0, broker.timedOut.get());
                }
            }
        }
    }

    @Test public void admittedRelayHasAnAbsoluteLifetime() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort(), 150, 400)) {
            final long started = System.nanoTime();
            try (final var socket = client(broker)) {
                greet(socket); request(socket, 1, HOST, destination.getLocalPort()); assertEquals(0, read(socket, 10)[1]);
                try (final var upstream = destination.accept()) {
                    upstream.setSoTimeout(2000);
                    final var fixtureResult = new java.util.concurrent.CompletableFuture<Integer>();
                    final var echo = new Thread(() -> {
                        int count = 0;
                        try {
                            int value;
                            while ((value = upstream.getInputStream().read()) != -1) {
                                upstream.getOutputStream().write(value); count++;
                            }
                            fixtureResult.complete(count);
                        } catch (java.net.SocketException deadlineClosure) { fixtureResult.complete(count); }
                        catch (IOException failedEcho) { fixtureResult.completeExceptionally(failedEcho); }
                    }, "p045-lifetime-echo");
                    echo.setDaemon(true); echo.start();
                    int replies = 0;
                    long lastReply = started, largestGap = 0;
                    boolean retired = false;
                    try {
                        // Both relay reads stay active; an inactivity timeout cannot satisfy this test.
                        while (System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(1000)) {
                            try {
                                socket.getOutputStream().write(42);
                                final int value = socket.getInputStream().read();
                                if (value == -1) { retired = true; break; }
                                assertEquals(42, value); replies++;
                                final long now = System.nanoTime();
                                largestGap = Math.max(largestGap, now - lastReply); lastReply = now;
                            } catch (java.net.SocketException deadlineClosure) { retired = true; break; }
                            Thread.sleep(20);
                        }
                        final long ended = System.nanoTime();
                        largestGap = Math.max(largestGap, ended - lastReply);
                        assertTrue("Bidirectional traffic positive control missing", replies >= 3);
                        assertTrue("Active traffic outlived the absolute deadline", retired);
                        assertTrue("Retirement exceeded bounded absolute deadline observation",
                                ended - started < TimeUnit.MILLISECONDS.toNanos(600));
                        assertTrue("Relay retired before its lifetime positive control",
                                ended - started >= TimeUnit.MILLISECONDS.toNanos(300));
                        assertTrue("An inactivity timeout could satisfy the observation; traffic control was not continuous",
                                largestGap < TimeUnit.MILLISECONDS.toNanos(200));
                        assertTrue(fixtureResult.get(2, TimeUnit.SECONDS) >= 3);
                        await(() -> broker.active.get() == 0);
                        assertEquals("Concurrent timeout paths must record exactly once", 1, broker.timedOut.get());
                        stopped(broker);
                    } finally {
                        broker.close(); upstream.close(); echo.join(2000);
                        assertFalse("Owned echo worker survived cleanup", echo.isAlive());
                    }
                }
            }
        }
    }

    @Test public void combinedRelayByteBudgetStopsWithoutForwardingExcess() throws Exception {
        try (final var destination = server(); final var broker = new HiddenRouteBroker(HOST, destination.getLocalPort())) {
            try (final var socket = client(broker)) {
                greet(socket); request(socket, 1, HOST, destination.getLocalPort()); assertEquals(0, read(socket, 10)[1]);
                try (final var upstream = destination.accept()) {
                    upstream.setSoTimeout(2000);
                    socket.getOutputStream().write(new byte[HiddenRouteBroker.MAX_RELAY_BYTES + 4096]);
                    final byte[] buffer = new byte[4096]; int total = 0, count;
                    while ((count = upstream.getInputStream().read(buffer)) != -1) total += count;
                    assertTrue("Broker forwarded excess bytes", total <= HiddenRouteBroker.MAX_RELAY_BYTES);
                    await(() -> broker.active.get() == 0);
                    assertEquals(1, broker.byteLimit.get()); assertEquals(1, broker.connectorCalls.get()); stopped(broker);
                }
            }
        }
    }

    private static ServerSocket server() throws IOException {
        final var socket = new ServerSocket();
        socket.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0));
        socket.setSoTimeout(2000); return socket;
    }
    private static Socket client(final HiddenRouteBroker broker) throws IOException {
        final var socket = new Socket();
        socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), broker.port()), 1000);
        socket.setSoTimeout(2000); return socket;
    }
    private static void greet(final Socket socket) throws IOException {
        socket.getOutputStream().write(new byte[]{5, 1, 0}); assertArrayEquals(new byte[]{5, 0}, read(socket, 2));
    }
    private static void request(final Socket socket, final int command, final String host, final int port) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final byte[] name = host.getBytes(StandardCharsets.US_ASCII);
        bytes.write(new byte[]{5, (byte) command, 0, 3, (byte) name.length}); bytes.write(name);
        bytes.write(port >> 8); bytes.write(port); socket.getOutputStream().write(bytes.toByteArray());
    }
    private static byte[] read(final Socket socket, final int count) throws IOException {
        final byte[] bytes = new byte[count]; int offset = 0;
        while (offset < count) { final int n = socket.getInputStream().read(bytes, offset, count - offset);
            if (n < 0) throw new java.io.EOFException(); offset += n; }
        return bytes;
    }
    private static void stopped(final HiddenRouteBroker broker) throws Exception {
        broker.close(); assertTrue("Owned broker workers survived close", broker.awaitStopped(2000));
    }
    private static void await(final BooleanSupplier condition) throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue("Bounded observation did not complete", condition.getAsBoolean());
    }
}
