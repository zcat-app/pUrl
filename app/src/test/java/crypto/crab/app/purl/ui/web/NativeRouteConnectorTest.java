package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Actual owned upstream exchanges; no external network or destination resolver fixture. */
public class NativeRouteConnectorTest {
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";

    @Test public void torDeliversCanonicalNamesWithoutResolvingThemLocally() throws Exception {
        for (final var host : new String[]{"NEWS." + ONION.toUpperCase(java.util.Locale.ROOT) + ".",
                "unresolvable.p049.invalid", "2001:db8::1"}) {
            final var expected = host.startsWith("NEWS") ? "news." + ONION : host;
            final var owner = new Owner();
            try (var fixture = new Fixture(socket -> {
                assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
                socket.getOutputStream().write(new byte[]{5, 0});
                assertArrayEquals(new byte[]{5, 1, 0, 3}, read(socket, 4));
                final int count = socket.getInputStream().read();
                assertEquals(expected, new String(read(socket, count), StandardCharsets.US_ASCII));
                assertArrayEquals(new byte[]{1, (byte) 187}, read(socket, 2)); // Port443.
                socket.getOutputStream().write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0});
                assertArrayEquals(new byte[]{11, 22}, read(socket, 2));
                socket.getOutputStream().write(new byte[]{33, 44});
            }); var upstream = NativeRouteConnector.tor(fixture.endpoint()).connect(host, 443, owner)) {
                assertSame(owner.socket, upstream);
                upstream.setSoTimeout(1000);
                upstream.getOutputStream().write(new byte[]{11, 22});
                assertArrayEquals(new byte[]{33, 44}, read(upstream, 2));
            }
        }
    }

    @Test public void directOwnedNumericEndpointCarriesOpaqueBytes() throws Exception {
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{0, 1, (byte) 255}, read(socket, 3));
            socket.getOutputStream().write(new byte[]{7, 8});
        }); var upstream = NativeRouteConnector.direct().connect("127.0.0.1", fixture.endpoint().getPort(), owner)) {
            assertSame(owner.socket, upstream);
            upstream.setSoTimeout(1000);
            upstream.getOutputStream().write(new byte[]{0, 1, (byte) 255});
            assertArrayEquals(new byte[]{7, 8}, read(upstream, 2));
        }
    }

    @Test public void wrongNetworksAndMalformedInputsNeverAcquireAnUpstreamSocket() throws Exception {
        for (final var connector : new NativeRouteBroker.Connector[]{NativeRouteConnector.direct(),
                NativeRouteConnector.tor(new InetSocketAddress("127.0.0.1", 9))}) {
            for (final var host : new String[]{"site.i2p", "invalid.onion", "example.com%2f", "user@host"}) {
                final var owner = new Owner();
                assertThrows(IOException.class, () -> connector.connect(host, 443, owner));
                assertNull(owner.socket);
            }
            for (final int port : new int[]{0, 65536, -1}) {
                final var owner = new Owner();
                assertThrows(IOException.class, () -> connector.connect("example.com", port, owner));
                assertNull(owner.socket);
            }
        }
        final var owner = new Owner();
        assertThrows(IOException.class, () -> NativeRouteConnector.direct().connect(ONION, 443, owner));
        assertNull(owner.socket);
        owner.current.set(false);
        assertThrows(IOException.class, () -> NativeRouteConnector.direct().connect("127.0.0.1", 9, owner));
        assertTrue(owner.socket.isClosed());
    }

    @Test public void everyBoundAddressFormIsConsumedBeforeOpaqueBytes() throws Exception {
        for (final var reply : new byte[][]{
                {5, 0, 0, 3, 3, 'a', 'b', 'c', 0, 0},
                {5, 0, 0, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0}}) {
            final var owner = new Owner();
            try (var fixture = new Fixture(socket -> {
                handshakeRequest(socket);
                socket.getOutputStream().write(reply);
                socket.getOutputStream().write(77);
            }); var upstream = NativeRouteConnector.tor(fixture.endpoint()).connect(ONION, 80, owner)) {
                upstream.setSoTimeout(1000);
                assertEquals(77, upstream.getInputStream().read());
            }
        }
    }

    @Test public void authenticationAndMalformedRepliesCloseTheRegisteredSocket() throws Exception {
        for (final var reply : new byte[][]{
                {4, 0, 0, 1, 127, 0, 0, 1, 0, 0}, {5, 4, 0, 1, 127, 0, 0, 1, 0, 0},
                {5, 0, 1, 1, 127, 0, 0, 1, 0, 0}, {5, 0, 0, 2}, {5, 0, 0, 3, 0}, {5, 0, 0, 1, 127}}) {
            final var owner = new Owner();
            try (var fixture = new Fixture(socket -> {
                handshakeRequest(socket);
                socket.getOutputStream().write(reply);
            })) {
                assertThrows(IOException.class, () -> NativeRouteConnector.tor(fixture.endpoint()).connect(ONION, 80, owner));
                assertTrue(owner.socket.isClosed());
            }
        }
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
            socket.getOutputStream().write(new byte[]{5, 2}); // No credentials or authentication fallback.
            assertEquals(-1, socket.getInputStream().read());
        })) {
            assertThrows(IOException.class, () -> NativeRouteConnector.tor(fixture.endpoint()).connect(ONION, 80, owner));
            assertTrue(owner.socket.isClosed());
        }
    }

    @Test public void aStalledReplyHasOneAbsoluteDeadlineAndClosesItsSocket() throws Exception {
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
            assertEquals(-1, socket.getInputStream().read());
        })) {
            assertThrows(SocketTimeoutException.class,
                    () -> NativeRouteConnector.tor(fixture.endpoint(), 200).connect(ONION, 80, owner));
            assertTrue(owner.socket.isClosed());
        }
    }

    @Test public void aRetiredGenerationCannotSendItsDestinationAfterGreeting() throws Exception {
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
            owner.current.set(false);
            socket.getOutputStream().write(new byte[]{5, 0});
            try {
                assertEquals(-1, socket.getInputStream().read());
            } catch (SocketException reset) {
                // Closing with an unread greeting byte may reset TCP. Neither outcome
                // carries a destination request; a timeout would still fail this fixture.
            }
        })) {
            assertThrows(IOException.class, () -> NativeRouteConnector.tor(fixture.endpoint()).connect(ONION, 80, owner));
            assertTrue(owner.socket.isClosed());
        }
    }

    @Test public void nymDeliversCanonicalUnresolvedNameAndRetainsSocketOwnership() throws Exception {
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
            socket.getOutputStream().write(new byte[]{5, 0});
            assertArrayEquals(new byte[]{5, 1, 0, 3}, read(socket, 4));
            final int length = socket.getInputStream().read();
            assertEquals("example.org", new String(read(socket, length), StandardCharsets.US_ASCII));
            assertArrayEquals(new byte[]{1, (byte) 187}, read(socket, 2));
            socket.getOutputStream().write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0, 42});
        }); var upstream = NativeRouteConnector.nym(fixture.endpoint()).connect("EXAMPLE.ORG.", 443, owner)) {
            assertSame(owner.socket, upstream);
            upstream.setSoTimeout(1000);
            assertEquals(42, upstream.getInputStream().read());
        }
    }

    @Test public void nymDenialsNeverAcquireASocketOrUseDirectRouting() throws Exception {
        final var endpoint = new InetSocketAddress("127.0.0.1", 9);
        for (String host : new String[]{"127.0.0.1", "8.8.8.8", "host.local", "site.i2p", ONION}) {
            final var owner = new Owner();
            assertThrows(IOException.class, () -> NativeRouteConnector.nym(endpoint).connect(host, 443, owner));
            assertNull(owner.socket);
        }
        final var owner = new Owner();
        assertThrows(IOException.class, () -> NativeRouteConnector.nym(endpoint).connect("example.org", 80, owner));
        assertNull(owner.socket);
        assertThrows(IllegalArgumentException.class, () -> NativeRouteConnector.nym(null));
        assertThrows(IllegalArgumentException.class,
                () -> NativeRouteConnector.nym(InetSocketAddress.createUnresolved("localhost", 1080)));
    }

    @Test public void expiredNymAnswerCannotSendTheTargetWhileTheSocksGreetingIsPending() throws Exception {
        final var owner = new Owner();
        try (var fixture = new Fixture(socket -> {
            assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
            socket.getOutputStream().write(5);
            // Missing the method byte holds the original greeting open through DNS expiry.
            assertEquals(-1, socket.getInputStream().read());
        })) {
            final var connector = NativeRouteConnector.nymManaged(fixture.endpoint(), new byte[]{1, 1, 1, 1},
                    (name, resolver, deadline) -> new NativeRouteConnector.ResolvedAddresses(name,
                            List.of(new byte[]{8, 8, 4, 4}),
                            System.nanoTime() + TimeUnit.SECONDS.toNanos(1)), 4000);
            assertThrows(SocketTimeoutException.class, () -> connector.connect("example.org", 443, owner));
            assertTrue(owner.socket.isClosed());
        }
    }

    private static void handshakeRequest(Socket socket) throws IOException {
        assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
        socket.getOutputStream().write(new byte[]{5, 0});
        assertArrayEquals(new byte[]{5, 1, 0, 3}, read(socket, 4));
        final int count = socket.getInputStream().read();
        assertTrue(count > 0 && count <= 253);
        read(socket, count + 2);
    }

    private static byte[] read(Socket socket, int count) throws IOException {
        final var bytes = socket.getInputStream().readNBytes(count);
        assertEquals("Complete fixture frame", count, bytes.length);
        return bytes;
    }

    private static final class Owner implements NativeRouteBroker.SocketOwner {
        final AtomicBoolean current = new AtomicBoolean(true);
        volatile Socket socket;
        @Override public boolean own(Socket next) {
            socket = next;
            if (!current.get()) {
                try { next.close(); } catch (IOException ignored) { }
                return false;
            }
            return true;
        }
        @Override public boolean isCurrent() { return current.get(); }
    }

    private interface Exchange { void run(Socket socket) throws Exception; }

    private static final class Fixture implements AutoCloseable {
        final ServerSocket listener = new ServerSocket();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final Thread worker;
        Fixture(Exchange exchange) throws IOException {
            listener.bind(new InetSocketAddress("127.0.0.1", 0));
            listener.setSoTimeout(2000);
            worker = new Thread(() -> {
                try (var socket = listener.accept()) {
                    socket.setSoTimeout(2000);
                    exchange.run(socket);
                } catch (Throwable error) { failure.set(error); }
            }, "p049-owned-upstream");
            worker.setDaemon(true);
            worker.start();
        }
        InetSocketAddress endpoint() { return (InetSocketAddress) listener.getLocalSocketAddress(); }
        @Override public void close() throws Exception {
            listener.close();
            worker.join(3000);
            assertFalse("Fixture worker still owns resources", worker.isAlive());
            if (failure.get() != null) throw new AssertionError("Fixture exchange failed", failure.get());
        }
    }

    @Test public void lookupFailureSignalPreservesTheOriginalRefusalAndRequiresACurrentVisit() throws Exception {
        var current = new AtomicBoolean(true);
        var notices = new java.util.concurrent.atomic.AtomicInteger();
        var refusal = new IOException("Synthetic lookup failure");
        var observed = NativeRouteConnector.observeLookups((name, socket, deadline) -> { throw refusal; },
                current::get, notices::incrementAndGet);
        assertSame(refusal, assertThrows(IOException.class, () -> observed.resolve("fixture.org", null, 1)));
        assertEquals(1, notices.get());
        current.set(false);
        assertSame(refusal, assertThrows(IOException.class, () -> observed.resolve("fixture.org", null, 1)));
        assertEquals(1, notices.get());
        current.set(true);
        var answer = new NativeRouteConnector.ResolvedAddresses("fixture.org", List.of(new byte[]{8,8,4,4}), 1);
        var other = NativeRouteConnector.observeLookups((name, socket, deadline) -> answer,
                current::get, notices::incrementAndGet);
        assertSame(answer, other.resolve("fixture.org", null, 1));
        assertEquals(1, notices.get());
        assertThrows(IOException.class, () -> other.resolve("other.org", null, 1));
        assertEquals(2, notices.get());
    }
}
