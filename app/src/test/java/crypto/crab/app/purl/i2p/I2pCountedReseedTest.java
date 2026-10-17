package crypto.crab.app.purl.i2p;

import net.i2p.router.transport.ntcp.WireBudget;
import okhttp3.HttpUrl;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import org.junit.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.TrustManager;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Same owned localhost/platform-TLS fixture family as I2pReseedBootstrapTest.
 * Fixture clocks/trust are not generation watchdog/default-production-trust or Android proof. */
public final class I2pCountedReseedTest {
    @Test public void responseStagesExposeOnlyAuthenticatedNumericStatus() throws Exception {
        final var stages = new java.util.ArrayList<String>();
        I2pCountedHttpsResponse.readHeaders(bytes("HTTP/1.1 200 private-reason\r\nX-Secret: private-header\r\nContent-Length: 4\r\n\r\nseed"), stages::add);
        assertEquals(java.util.List.of("https-status-200"), stages);
        stages.clear();
        failure(() -> I2pCountedHttpsResponse.readHeaders(bytes("HTTP/1.1 503 private-reason\r\n\r\n"), stages::add));
        assertEquals(java.util.List.of("https-status-503"), stages);
        stages.clear();
        failure(() -> I2pCountedHttpsResponse.readHeaders(bytes("HTTP/1.1 200 OK\r\nTransfer-Encoding: private-value\r\n\r\n"), stages::add));
        assertEquals(java.util.List.of("https-status-200"), stages);
    }
    @Test(timeout = 30000) public void realTlsOneGetCountsHandshakeAndBodyAndClosesOwnedChannel() throws Exception {
        try (var wire = new Wire("HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nseed")) {
            final var budget = budget(); final var window = new Window();
            try (var tls = open(wire, budget, window, "localhost", wire.trusted())) {
                tls.writeRequest(I2pCountedHttpsResponse.request(wire.url("localhost")));
                assertArrayEquals("seed".getBytes(StandardCharsets.US_ASCII),
                        I2pCountedHttpsResponse.readHeaders(tls).readAllBytes());
                assertEquals(1, budget.snapshot().reseeds);
                assertTrue(budget.snapshot().received > 4);
                assertTrue(budget.snapshot().sent > wire.request.get().length());
            }
            wire.done(); assertEquals(1, wire.gets.get());
            assertEquals(0, budget.snapshot().reseeds); assertNull(budget.snapshot().terminal);
            assertEquals(1, window.closed.get());
            assertTrue(wire.request.get().startsWith("GET /i2pseeds.su3?netid=2 HTTP/1.1\r\n"));
            assertTrue(wire.request.get().contains("Accept-Encoding: identity\r\n"));
            assertTrue(wire.request.get().contains("Connection: close\r\n"));
        }
    }
    @Test(timeout = 30000) public void realWrongHostAndDefaultUntrustedChainCountFailedHandshakeBeforeAnyGet() throws Exception {
        for (boolean wrongHost : new boolean[]{true, false}) {
            try (var wire = new Wire("HTTP/1.1 200 OK\r\nContent-Length: 1\r\n\r\nx")) {
                final var budget = budget(); final var window = new Window();
                IOException refused = failure(() -> {
                    try (var ignored = open(wire, budget, window, wrongHost ? "wrong.invalid" : "localhost",
                            wrongHost ? wire.trusted() : null)) { fail("Handshake admitted"); }
                });
                assertTrue(refused.toString(), hasCause(refused, SSLException.class));
                wire.done(); assertEquals(0, wire.gets.get());
                assertTrue(budget.snapshot().sent > 0); assertTrue(budget.snapshot().received > 0);
                assertEquals(0, budget.snapshot().reseeds); assertEquals(1, window.closed.get());
            }
        }
    }
    @Test(timeout = 30000) public void realCloseDelimitedTlsClosureAndDeclaredTruncationRemainDistinct() throws Exception {
        try (var wire = new Wire("HTTP/1.0 200 OK\r\nConnection: close\r\n\r\nseed")) {
            final var budget = budget();
            try (var tls = open(wire, budget, new Window(), "localhost", wire.trusted())) {
                tls.writeRequest(I2pCountedHttpsResponse.request(wire.url("localhost")));
                assertArrayEquals("seed".getBytes(StandardCharsets.US_ASCII), I2pCountedHttpsResponse.readHeaders(tls).readAllBytes());
            }
            wire.done(); assertEquals(0, budget.snapshot().reseeds);
        }
        try (var wire = new Wire("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nseed")) {
            final var budget = budget();
            try (var tls = open(wire, budget, new Window(), "localhost", wire.trusted())) {
                tls.writeRequest(I2pCountedHttpsResponse.request(wire.url("localhost")));
                assertEquals("response-eof-length", failure(() -> I2pCountedHttpsResponse.readHeaders(tls).readAllBytes()).getMessage());
            }
            wire.done(); assertEquals(0, budget.snapshot().reseeds);
        }
    }
    @Test public void ambiguousEncodingStatusControlsAndHeaderBoundsRefuseAtTheActualParser() throws Exception {
        final String[] replies = {
                "HTTP/1.1 302 Elsewhere\r\nLocation: https://other.invalid/\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 1\r\nContent-Length: 1\r\n\r\nx",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Encoding: gzip\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 1048577\r\n\r\n",
                "HTTP/1.1 200 OK\r\n Bad: folded\r\n\r\n",
                "HTTP/1.1 200 OK\n\n",
                "HTTP/1.1 200 OK\r\nX: " + "a".repeat(I2pReseedBootstrap.MAX_HEADERS) + "\r\n\r\n"};
        for (String reply : replies) failure(() -> I2pCountedHttpsResponse.readHeaders(bytes(reply)));
    }
    @Test public void exactDeclaredEntityStopsAtBoundaryWithoutClaimingEveryLaterTcpRecord() throws Exception {
        final var input = bytes("HTTP/1.1 200 OK\r\nContent-Length: 1\r\n\r\nxy");
        final var response = I2pCountedHttpsResponse.readHeaders(input);
        assertEquals('x', response.read()); assertEquals(-1, response.read()); assertEquals('y', input.read());
    }
    @Test public void ownerIsAcquiredBeforeProviderDnsAndRefusedWindowCannotOpenAChannel() throws Exception {
        final var resolutions = new AtomicInteger(); final var closed = new AtomicInteger(); final var budget = budget();
        final var refused = new I2pCountedTlsChannel.FetchWindow() {
            @Override public void check() throws IOException { throw new IOException("owned-window-expired"); }
            @Override public long remainingMs() { fail("Refused window used"); return 0; }
            @Override public void closeAfterChannelClosure() { closed.incrementAndGet(); }
        };
        assertEquals("owned-window-expired", failure(() -> I2pCountedTlsChannel.open(budget, () -> refused,
                "localhost", 443, null, host -> { resolutions.incrementAndGet(); return new InetAddress[0]; })).getMessage());
        assertEquals(0, resolutions.get()); assertEquals(0, budget.snapshot().reseeds); assertEquals(1, closed.get());
    }
    @Test public void checkedLifetimeLossRefusesBeforeFetchOwnershipOrImport() throws Exception {
        final var lost = new IOException("owned-generation-lost");
        final var ownership = new AtomicInteger(); final var imports = new AtomicInteger();
        final var phases = new AtomicInteger(); final var budget = budget();
        final var observed = failure(() -> I2pReseedBootstrap.run(null, null, () -> { throw lost; },
                phase -> phases.incrementAndGet(), () -> 0,
                input -> { imports.incrementAndGet(); return 20; }, budget,
                () -> { ownership.incrementAndGet(); throw new AssertionError("Fetch must not start"); }));
        assertSame(lost, observed);
        assertEquals(0, ownership.get()); assertEquals(0, imports.get()); assertEquals(0, phases.get());
        assertEquals(0, budget.snapshot().reseeds);
        assertEquals(0, budget.snapshot().sent); assertEquals(0, budget.snapshot().received);
    }
    @Test(timeout = 30000) public void checkedLifetimeLossInPeerWaitStopsBeforeAnotherObservation() throws Exception {
        final var lost = new IOException("owned-generation-lost");
        final var gates = new AtomicInteger(); final var peers = new AtomicInteger(); final var phases = new AtomicInteger();
        final var observed = failure(() -> I2pReseedBootstrap.awaitPeers(
                () -> { peers.incrementAndGet(); return 0; },
                () -> { if (gates.incrementAndGet() == 2) throw lost; },
                phase -> { assertEquals("peer-admission", phase); phases.incrementAndGet(); }));
        assertSame(lost, observed);
        assertEquals(2, gates.get()); assertEquals(1, peers.get()); assertEquals(1, phases.get());
    }
    private static I2pCountedTlsChannel open(Wire wire, WireBudget budget, Window window, String host, SSLContext context) throws IOException {
        return I2pCountedTlsChannel.open(budget, () -> window, host, wire.server.getLocalPort(), context,
                ignored -> new InetAddress[]{InetAddress.getLoopbackAddress()});
    }
    private static WireBudget budget() { return new WireBudget(cause -> { throw new AssertionError("Unexpected terminal " + cause); }); }
    private static ByteArrayInputStream bytes(String value) { return new ByteArrayInputStream(value.getBytes(StandardCharsets.US_ASCII)); }
    private interface Action { void run() throws Exception; }
    private static IOException failure(Action action) throws Exception {
        try { action.run(); fail("Expected refusal"); return null; } catch (IOException expected) { return expected; }
    }
    private static boolean hasCause(Throwable failure, Class<?> type) {
        for (; failure != null; failure = failure.getCause()) if (type.isInstance(failure)) return true; return false;
    }
    private static final class Window implements I2pCountedTlsChannel.FetchWindow {
        final long deadline = System.nanoTime() + I2pReseedBootstrap.FETCH_MS * 1000000;
        final AtomicInteger closed = new AtomicInteger();
        @Override public void check() throws IOException { if (remainingMs() < 1) throw new IOException("fixture-window-expired"); }
        @Override public long remainingMs() { return Math.max(0, (deadline - System.nanoTime()) / 1000000); }
        @Override public void closeAfterChannelClosure() { assertEquals(1, closed.incrementAndGet()); }
    }
    private static final class Wire implements AutoCloseable {
        final HeldCertificate certificate = new HeldCertificate.Builder().commonName("localhost")
                .addSubjectAlternativeName("localhost").build();
        final HandshakeCertificates identity = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
        final SSLServerSocket server;
        final AtomicReference<String> request = new AtomicReference<>("");
        final AtomicReference<Throwable> unexpected = new AtomicReference<>();
        final AtomicInteger gets = new AtomicInteger();
        final Thread worker;
        volatile java.net.Socket active;
        Wire(String reply) throws Exception {
            server = (SSLServerSocket) identity.sslContext().getServerSocketFactory().createServerSocket(0, 1, InetAddress.getLoopbackAddress());
            worker = new Thread(() -> {
                try (var socket = server.accept()) {
                    active = socket; socket.setSoTimeout(5000);
                    final var input = socket.getInputStream(); final var header = new ByteArrayOutputStream();
                    int value;
                    while ((value = input.read()) >= 0) {
                        if (header.size() >= 4096) throw new IOException("fixture-request-bound");
                        header.write(value);
                        final var text = header.toString(StandardCharsets.US_ASCII);
                        if (text.endsWith("\r\n\r\n")) { request.set(text); gets.incrementAndGet(); break; }
                    }
                    if (gets.get() > 0) { socket.getOutputStream().write(reply.getBytes(StandardCharsets.US_ASCII)); socket.getOutputStream().flush(); }
                } catch (SSLException expectedHandshakeRefusal) { }
                catch (IOException peerHandshakeRefusal) { if (gets.get() > 0) unexpected.set(peerHandshakeRefusal); }
                catch (Throwable failure) { unexpected.set(failure); }
            }, "p046-owned-counted-tls-fixture");
            worker.start();
        }
        SSLContext trusted() throws Exception {
            final var trust = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
            final var context = SSLContext.getInstance("TLS"); context.init(null, new TrustManager[]{trust.trustManager()}, null); return context;
        }
        HttpUrl url(String host) { return HttpUrl.get("https://" + host + ":" + server.getLocalPort() + "/i2pseeds.su3?netid=2"); }
        void done() throws Exception { worker.join(5000); assertFalse("Fixture remained occupied", worker.isAlive()); assertNull(unexpected.get()); }
        @Override public void close() throws Exception { server.close(); if (active != null) active.close(); worker.join(5000); assertFalse(worker.isAlive()); }
    }
}
