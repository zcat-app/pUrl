package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import crypto.crab.app.purl.utils.ViewerDestination;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Owned numeric-loopback wire tests. No DNS, Tor bootstrap or external destination. */
public final class NativeRouteBrokerTest {
    // A framing fixture. Real TLS is verified separately by NymDohResolverTest.
    private static final byte[] TLS_OPENING = {22, 3, 1, 0, 1, 1};
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";

    @Test public void nymBrokerRefusesWrongNativeDestinationsBeforeCallingConnector() throws Exception {
        final var calls = new AtomicInteger();
        try (var broker = NativeRouteBroker.nym(() -> true, () -> true, (host, port, owner) -> {
            calls.incrementAndGet(); throw new IOException("Unexpected connector");
        }, () -> { })) {
            for (String host : new String[]{"127.0.0.1", "8.8.8.8", "host.local", "site.i2p", ONION}) {
                try (var client = client(broker)) {
                    greet(client); domain(client, 1, host, 443);
                    assertEquals(host, 2, read(client, 10)[1]);
                }
            }
            try (var client = client(broker)) {
                greet(client); domain(client, 1, "example.org", 80);
                assertEquals(2, read(client, 10)[1]);
            }
            for (byte[] address : new byte[][]{
                    {1, 8, 8, 8, 8},
                    {4, 0x20, 1, 0x48, 0x60, 0x48, 0x60, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 0x88, (byte) 0x88}}) {
                try (var client = client(broker)) {
                    greet(client);
                    client.getOutputStream().write(new byte[]{5, 1, 0});
                    client.getOutputStream().write(address);
                    client.getOutputStream().write(new byte[]{1, (byte) 187});
                    assertEquals(2, read(client, 10)[1]);
                }
            }
            assertEquals(0, calls.get());
            stopped(broker);
        }
    }

    @Test public void nymBrokerKeepsItsListenerButWaitsForLoadBeforeConnecting() throws Exception {
        try (var fixture = server()) {
            final var seen = new CompletableFuture<String>();
            final var loadArmed = new AtomicBoolean();
            try (var broker = NativeRouteBroker.nym(() -> true, loadArmed::get, (host, port, owner) -> {
                seen.complete(host); assertEquals(443, port); return connect(fixture, owner);
            }, () -> { })) {
                try (var beforeLoad = client(broker)) {
                    assertEquals(-1, beforeLoad.getInputStream().read());
                    assertFalse(seen.isDone());
                }
                loadArmed.set(true);
                try (var client = client(broker)) {
                    greet(client); domain(client, 1, "EXAMPLE.ORG.", 443);
                    assertEquals(0, read(client, 10)[1]);
                    try (var upstream = fixture.accept()) {
                        assertEquals("example.org", seen.get(1, TimeUnit.SECONDS));
                        stopped(broker);
                    }
                }
            }
        }
    }

    @Test public void managedNymUsesOwnedNumericBootstrapAndFreshNumericDestinationForBothFamilies() throws Exception {
        final byte[] bootstrap = {1, 1, 1, 1};
        final byte[] ipv4 = {8, 8, 4, 4};
        final byte[] ipv6 = HexFormat.of().parseHex("26064700470000000000000000001111");
        final var loaded = new AtomicBoolean();
        final var resolutionCount = new AtomicInteger();
        try (var fixture = server();
             var broker = NativeRouteBroker.nymManaged(() -> true, loaded::get,
                     (InetSocketAddress) fixture.getLocalSocketAddress(), bootstrap, (name, dial, deadline) -> {
                         assertEquals("example.org", name);
                         final var answers = resolutionCount.getAndIncrement() == 0
                                 ? List.of(ipv4, ipv6) : List.of(ipv6);
                         try (var resolver = dial.connect()) {
                             resolver.setSoTimeout(1000);
                             assertEquals(29, resolver.getInputStream().read());
                         }
                         return new NativeRouteConnector.ResolvedAddresses(name, answers,
                                 System.nanoTime() + TimeUnit.SECONDS.toNanos(4));
                     }, () -> { })) {
            try (var beforeLoad = client(broker)) {
                assertEquals(-1, beforeLoad.getInputStream().read());
            }
            assertEquals(0, resolutionCount.get());
            loaded.set(true);
            for (byte[] target : new byte[][]{ipv4, ipv6}) {
                try (var client = client(broker)) {
                    greet(client);
                    domain(client, 1, "EXAMPLE.ORG.", 443);
                    try (var resolver = fixture.accept()) {
                        expectNumericNymConnect(resolver, bootstrap);
                        resolver.getOutputStream().write(29);
                        assertEquals(-1, resolver.getInputStream().read());
                    }
                    try (var destination = fixture.accept()) {
                        expectNumericNymConnect(destination, target);
                        assertEquals(0, read(client, 10)[1]);
                        client.getOutputStream().write(TLS_OPENING);
                        assertArrayEquals(TLS_OPENING, read(destination, TLS_OPENING.length));
                        client.getOutputStream().write(73);
                        assertEquals(73, destination.getInputStream().read());
                        destination.getOutputStream().write(74);
                        assertEquals(74, client.getInputStream().read());
                    }
                }
            }
            assertEquals(2, resolutionCount.get());
            stopped(broker);
        }
    }

    @Test public void managedNymRefusesMixedWrongNameAndExpiredAnswersBeforeDestinationConnect() throws Exception {
        final byte[] bootstrap = {1, 1, 1, 1};
        final byte[] publicAnswer = {8, 8, 4, 4};
        final var answerIndex = new AtomicInteger();
        try (var fixture = server();
             var broker = NativeRouteBroker.nymManaged(() -> true, () -> true,
                     (InetSocketAddress) fixture.getLocalSocketAddress(), bootstrap, (name, dial, deadline) -> {
                         try (var resolver = dial.connect()) {
                             resolver.setSoTimeout(1000);
                             assertEquals(29, resolver.getInputStream().read());
                         }
                         final long expiry = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
                         return switch (answerIndex.getAndIncrement()) {
                             case 0 -> new NativeRouteConnector.ResolvedAddresses(name,
                                     List.of(publicAnswer, new byte[]{10, 0, 0, 1}), expiry);
                             case 1 -> new NativeRouteConnector.ResolvedAddresses("different.example", List.of(publicAnswer), expiry);
                             default -> new NativeRouteConnector.ResolvedAddresses(name, List.of(publicAnswer), System.nanoTime() - 1);
                         };
                     }, () -> { })) {
            for (int answer = 0; answer < 3; answer++) {
                try (var client = client(broker)) {
                    greet(client);
                    domain(client, 1, "example.org", 443);
                    try (var resolver = fixture.accept()) {
                        expectNumericNymConnect(resolver, bootstrap);
                        resolver.getOutputStream().write(29);
                        assertEquals(-1, resolver.getInputStream().read());
                    }
                    assertEquals(-1, client.getInputStream().read());
                }
            }
            assertEquals(3, answerIndex.get());
            fixture.setSoTimeout(100);
            assertThrows(java.net.SocketTimeoutException.class, fixture::accept);
            stopped(broker);
        }
    }

    @Test public void managedNymBrokerCloseRetiresAnActiveRelay() throws Exception {
        final byte[] address = {8, 8, 4, 4};
        try (var fixture = server();
             var broker = NativeRouteBroker.nymManaged(() -> true, () -> true,
                     (InetSocketAddress) fixture.getLocalSocketAddress(), new byte[]{9, 9, 9, 9},
                     (name, dial, deadline) -> new NativeRouteConnector.ResolvedAddresses(name, List.of(address), deadline),
                     () -> { });
             var client = client(broker)) {
            greet(client);
            domain(client, 1, "example.org", 443);
            try (var upstream = fixture.accept()) {
                expectNumericNymConnect(upstream, address);
                assertEquals(0, read(client, 10)[1]);
                client.getOutputStream().write(TLS_OPENING, 0, 2);
                upstream.setSoTimeout(100);
                assertThrows(java.net.SocketTimeoutException.class, upstream.getInputStream()::read);
                client.getOutputStream().write(TLS_OPENING, 2, TLS_OPENING.length - 2);
                upstream.setSoTimeout(1000);
                assertArrayEquals(TLS_OPENING, read(upstream, TLS_OPENING.length));
                client.getOutputStream().write(41);
                assertEquals(41, upstream.getInputStream().read());
                upstream.getOutputStream().write(42);
                assertEquals(42, client.getInputStream().read());

                stopped(broker);
                assertEquals(-1, client.getInputStream().read());
                assertEquals(-1, upstream.getInputStream().read());
            }
        }
    }

    @Test public void nymRelayRefusesNonTlsBytesWithoutForwardingThem() throws Exception {
        try (var destination = server();
             var broker = NativeRouteBroker.nym(() -> true, () -> true,
                     (host, port, owner) -> connect(destination, owner), () -> { });
             var client = client(broker)) {
            greet(client);
            domain(client, 1, "example.org", 443);
            assertEquals(0, read(client, 10)[1]);
            try (var upstream = destination.accept()) {
                upstream.setSoTimeout(1000);
                client.getOutputStream().write('X');
                assertEquals(-1, upstream.getInputStream().read());
                assertEquals(-1, client.getInputStream().read());
            }
            stopped(broker);
        }
    }

    @Test public void nymStopClosesBothSidesWhileAwaitingAnIncompleteTlsOpening() throws Exception {
        try (var destination = server();
             var broker = NativeRouteBroker.nym(() -> true, () -> true,
                     (host, port, owner) -> connect(destination, owner), () -> { });
             var client = client(broker)) {
            greet(client);
            domain(client, 1, "example.org", 443);
            assertEquals(0, read(client, 10)[1]);
            try (var upstream = destination.accept()) {
                upstream.setSoTimeout(1000);
                client.getOutputStream().write(TLS_OPENING, 0, 2);
                stopped(broker);
                assertEquals(-1, upstream.getInputStream().read());
            }
        }
    }

    @Test public void managedNymRetirementClosesAResolverSocketAndRefusesTheLateAnswer() throws Exception {
        final byte[] bootstrap = {1, 1, 1, 1};
        final var readStarted = new CountDownLatch(1);
        final var resolverRetired = new CompletableFuture<Boolean>();
        try (var fixture = server();
             var broker = NativeRouteBroker.nymManaged(() -> true, () -> true,
                     (InetSocketAddress) fixture.getLocalSocketAddress(), bootstrap, (name, dial, deadline) -> {
                         try (var resolver = dial.connect()) {
                             readStarted.countDown();
                             try {
                                 resolverRetired.complete(resolver.getInputStream().read() == -1);
                             } catch (SocketException retired) {
                                 resolverRetired.complete(resolver.isClosed());
                             }
                         }
                         return new NativeRouteConnector.ResolvedAddresses(name, List.of(new byte[]{8, 8, 4, 4}),
                                 System.nanoTime() + TimeUnit.SECONDS.toNanos(4));
                     }, () -> { });
             var client = client(broker)) {
            greet(client);
            domain(client, 1, "example.org", 443);
            try (var resolver = fixture.accept()) {
                expectNumericNymConnect(resolver, bootstrap);
                assertTrue(readStarted.await(1, TimeUnit.SECONDS));
                stopped(broker);
                assertEquals(-1, resolver.getInputStream().read());
                assertTrue(resolverRetired.get(1, TimeUnit.SECONDS));
                assertEquals(-1, client.getInputStream().read());
            }
            fixture.setSoTimeout(100);
            assertThrows(java.net.SocketTimeoutException.class, fixture::accept);
        }
    }

    @Test public void forwardsExactRequestResponseAndPreservesClientHalfClose() throws Exception {
        try (final var fixture = server()) {
            final var calls = new AtomicInteger();
            final var request = new CompletableFuture<byte[]>();
            final var fixtureWorker = daemon(() -> {
                try (final var upstream = fixture.accept()) {
                    upstream.setSoTimeout(2000);
                    final var bytes = new ByteArrayOutputStream();
                    int value;
                    while ((value = upstream.getInputStream().read()) != -1) bytes.write(value);
                    request.complete(bytes.toByteArray());
                    // A response after EOF proves the broker did not close both directions.
                    upstream.getOutputStream().write(new byte[]{9, 0, (byte) 255, 8});
                    upstream.shutdownOutput();
                } catch (Exception failure) { request.completeExceptionally(failure); }
            });
            try (final var broker = broker(false, fixture, calls); final var client = client(broker)) {
                greet(client);
                domain(client, 1, "EXAMPLE.COM.", 443);
                assertEquals(0, read(client, 10)[1]);
                assertEquals(0, broker.observeConnections().length);
                assertNull(broker.observeConnection(client.getLocalPort(), 0));
                client.getOutputStream().write(new byte[]{0, (byte) 255, 2, 3});
                client.shutdownOutput();
                assertArrayEquals(new byte[]{9, 0, (byte) 255, 8}, read(client, 4));
                assertEquals(-1, client.getInputStream().read());
                assertArrayEquals(new byte[]{0, (byte) 255, 2, 3}, request.get(2, TimeUnit.SECONDS));
                assertEquals(1, calls.get());
                stopped(broker);
            } finally { fixtureWorker.join(2000); assertFalse(fixtureWorker.isAlive()); }
        }
    }

    @Test public void upstreamHalfCloseStillAllowsTheRemainingClientUpload() throws Exception {
        try (final var fixture = server(); final var broker = broker(false, fixture, new AtomicInteger());
             final var client = client(broker)) {
            greet(client); domain(client, 1, "example.com", 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) {
                upstream.setSoTimeout(2000);
                upstream.getOutputStream().write(9); upstream.shutdownOutput();
                assertEquals(9, client.getInputStream().read());
                assertEquals(-1, client.getInputStream().read());
                client.getOutputStream().write(new byte[]{10, 11}); client.shutdownOutput();
                assertArrayEquals(new byte[]{10, 11}, read(upstream, 2));
                assertEquals(-1, upstream.getInputStream().read());
                await(() -> broker.activeSessions() == 0); stopped(broker);
            }
        }
    }

    @Test public void directAndTorPolicyDenialsNeverInvokeConnector() throws Exception {
        for (final boolean tor : new boolean[]{false, true}) {
            final var calls = new AtomicInteger();
            try (final var broker = new NativeRouteBroker(tor, () -> true, (host, port, owner) -> {
                calls.incrementAndGet(); throw new IOException("Unexpected connector");
            })) {
                final var hosts = new ArrayList<>(Arrays.asList("site.i2p", "SITE.I2P.", "a.onion",
                        "3g2upl4pq6kufc4m.onion", "pc6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion",
                        "a..example.com", "example.com%2e", "127.1", "0177.0.0.1", "0x7f000001",
                        "a\\example.com", "example.com:443", "[::1%lo]"));
                if (!tor) hosts.addAll(Arrays.asList(ONION, "news." + ONION.toUpperCase(Locale.ROOT) + "."));
                for (final var host : hosts) {
                    try (final var client = client(broker)) {
                        greet(client); domain(client, 1, host, 443);
                        assertEquals(host, 2, read(client, 10)[1]);
                    }
                }
                assertEquals(0, calls.get());
                stopped(broker);
            }
        }
    }

    @Test public void torAdmitsCanonicalOrdinaryAndOnionNamesWithoutBrokerDns() throws Exception {
        for (final var name : new String[]{"EXAMPLE.COM.", "NEWS." + ONION.toUpperCase(Locale.ROOT) + ".", ONION}) {
            try (final var fixture = server()) {
                final var seen = new CompletableFuture<String>();
                final var calls = new AtomicInteger();
                try (final var broker = new NativeRouteBroker(true, () -> true, (host, port, owner) -> {
                    calls.incrementAndGet(); seen.complete(host);
                    assertEquals(443, port);
                    return connect(fixture, owner);
                }); final var client = client(broker)) {
                    greet(client); domain(client, 1, name, 443); assertEquals(0, read(client, 10)[1]);
                    try (final var upstream = fixture.accept()) {
                        assertEquals(ViewerDestination.classifyUrl("https://" + name + "/").host(),
                                seen.get(1, TimeUnit.SECONDS));
                        assertEquals(1, calls.get());
                        stopped(broker);
                    }
                }
            }
        }
    }

    @Test public void ipv4AndIpv6LiteralsUseTheSameAdmissionAsUrls() throws Exception {
        final byte[][] literals = {new byte[]{127, 0, 0, 1},
                new byte[]{0x20, 1, 0x0d, (byte) 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1},
                new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 255, (byte) 255, 127, 0, 0, 1}};
        final String[] expected = {"127.0.0.1", "2001:db8:0:0:0:0:0:1", "0:0:0:0:0:ffff:7f00:1"};
        for (final boolean tor : new boolean[]{false, true}) {
            for (int i = 0; i < literals.length; i++) {
                final int index = i;
                try (final var fixture = server()) {
                    final var seen = new CompletableFuture<String>();
                    try (final var broker = new NativeRouteBroker(tor, () -> true, (host, port, owner) -> {
                        seen.complete(host); return connect(fixture, owner);
                    }); final var client = client(broker)) {
                        greet(client); literal(client, literals[i], 443);
                        assertEquals(0, read(client, 10)[1]);
                        try (final var upstream = fixture.accept()) {
                            assertEquals(expected[index], seen.get(1, TimeUnit.SECONDS));
                            final var url = "https://" + (index == 0 ? expected[index] : "[" + expected[index] + "]") + "/";
                            assertEquals(ViewerDestination.classifyUrl(url).host(), seen.get());
                            stopped(broker);
                        }
                    }
                }
            }
        }
    }

    @Test public void unsupportedCommandsAuthAndAddressTypeNeverInvokeConnector() throws Exception {
        final var calls = new AtomicInteger();
        try (final var broker = denyUnexpectedConnector(calls)) {
            try (final var client = client(broker)) {
                client.getOutputStream().write(new byte[]{5, 1, 2});
                assertArrayEquals(new byte[]{5, (byte) 255}, read(client, 2));
            }
            for (final int command : new int[]{0, 2, 3, 255}) {
                try (final var client = client(broker)) {
                    greet(client); domain(client, command, "example.com", 443);
                    assertEquals(7, read(client, 10)[1]);
                }
            }
            try (final var client = client(broker)) {
                greet(client); client.getOutputStream().write(new byte[]{5, 1, 0, 9});
                assertEquals(8, read(client, 10)[1]);
            }
            assertEquals(0, calls.get());
            stopped(broker);
        }
    }

    @Test public void malformedTruncatedNonAsciiAndZeroPortFramesNeverInvokeConnector() throws Exception {
        final var calls = new AtomicInteger();
        try (final var broker = denyUnexpectedConnector(calls)) {
            for (final byte[] frame : new byte[][]{{4}, {5, 0}, {5, 1},
                    {5, 1, 0, 4, 1, 0, 3}, {5, 1, 0, 5, 1, 1, 3},
                    {5, 1, 0, 5, 1, 0, 3, 0}, {5, 1, 0, 5, 1, 0, 3, 1, (byte) 255, 0, 80},
                    {5, 1, 0, 5, 1, 0, 3, 1, 32, 0, 80},
                    {5, 1, 0, 5, 1, 0, 3, 1, 97, 0, 0},
                    {5, 1, 0, 5, 1, 0, 3, 5, 97}, {5, 1, 0, 5, 1, 0, 4, 0}}) {
                try (final var client = client(broker)) {
                    client.getOutputStream().write(frame); client.shutdownOutput();
                    try { while (client.getInputStream().read() != -1) { } }
                    catch (SocketException malformedFrameClosed) { /* Early refusal may reset unread framing. */ }
                }
            }
            assertEquals(0, calls.get());
            stopped(broker);
        }
    }

    @Test public void maximalBoundedFramesAndDnsRootDotAreParsedWithoutTruncation() throws Exception {
        final var label = "a".repeat(63);
        final var canonical = label + "." + label + "." + label + "." + "a".repeat(61);
        assertEquals(253, canonical.length());
        try (final var fixture = server(); final var broker = new NativeRouteBroker(false, () -> true,
                (host, port, owner) -> {
                    assertEquals(canonical, host); return connect(fixture, owner);
                }); final var client = client(broker)) {
            final var greeting = new byte[257]; greeting[0] = 5; greeting[1] = (byte) 255;
            Arrays.fill(greeting, 2, greeting.length, (byte) 2); greeting[256] = 0;
            client.getOutputStream().write(greeting); assertArrayEquals(new byte[]{5, 0}, read(client, 2));
            domain(client, 1, canonical + ".", 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) { stopped(broker); }
        }
    }

    @Test public void framingAbsoluteDeadlineClosesPartialProgressAndReusesSlot() throws Exception {
        final var calls = new AtomicInteger();
        try (final var broker = new NativeRouteBroker(false, () -> true, (host, port, owner) -> {
            calls.incrementAndGet(); throw new IOException("Fixture refusal");
        }, limits(1, 160, 1000, 3000))) {
            final long start = System.nanoTime();
            try (final var client = client(broker)) {
                client.getOutputStream().write(5); Thread.sleep(90); client.getOutputStream().write(1);
                assertEquals(-1, client.getInputStream().read());
            }
            assertTrue(System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(700));
            await(() -> broker.activeSessions() == 0);
            try (final var replacement = client(broker)) {
                greet(replacement); domain(replacement, 1, "example.com", 443);
                assertEquals(-1, replacement.getInputStream().read());
            }
            assertEquals(1, calls.get());
            stopped(broker);
        }
    }

    @Test public void generationLossClosesActiveSocketsAndStopsAdmission() throws Exception {
        final var current = new AtomicBoolean(true);
        final var calls = new AtomicInteger();
        try (final var fixture = server(); final var broker = new NativeRouteBroker(true, current::get,
                (host, port, owner) -> { calls.incrementAndGet(); return connect(fixture, owner); });
             final var client = client(broker)) {
            greet(client); domain(client, 1, ONION, 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) {
                upstream.setSoTimeout(2000); current.set(false);
                assertEquals(-1, client.getInputStream().read());
                assertEquals(-1, upstream.getInputStream().read());
                assertTrue(broker.awaitStopped(2000)); assertEquals(1, calls.get());
                try (final var refused = client(broker)) { fail("Stale listener still admitted"); }
                catch (IOException expected) { }
            }
        }
    }

    @Test public void staleGenerationBeforeConnectNeverInvokesConnector() throws Exception {
        final var current = new AtomicBoolean(true);
        final var calls = new AtomicInteger();
        try (final var broker = new NativeRouteBroker(true, current::get, (host, port, owner) -> {
            calls.incrementAndGet(); throw new IOException("Unexpected");
        }); final var client = client(broker)) {
            greet(client); current.set(false);
            try { domain(client, 1, ONION, 443); assertEquals(-1, client.getInputStream().read()); }
            catch (SocketException retiredSocket) { }
            assertTrue(broker.awaitStopped(2000)); assertEquals(0, calls.get());
        }
    }

    @Test public void closeOwnsRegisteredPendingSocketAndRejectsLateReturnWithoutBlocking() throws Exception {
        final var registered = new CompletableFuture<Socket>();
        final var release = new CountDownLatch(1);
        final var second = new CompletableFuture<Socket>();
        final var calls = new AtomicInteger();
        try (final var broker = new NativeRouteBroker(false, () -> true, (host, port, owner) -> {
            calls.incrementAndGet();
            final var upstream = new Socket(); assertTrue(owner.own(upstream)); registered.complete(upstream);
            // Model bounded blocking native work that ignores an interrupt, without network I/O.
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (release.getCount() != 0 && System.nanoTime() < deadline) {
                try { release.await(20, TimeUnit.MILLISECONDS); }
                catch (InterruptedException ignored) { }
            }
            final var late = new Socket(); assertFalse(owner.own(late)); second.complete(late);
            return upstream;
        }); final var client = client(broker)) {
            greet(client); domain(client, 1, "example.com", 443);
            final var upstream = registered.get(1, TimeUnit.SECONDS);
            final long started = System.nanoTime(); broker.close();
            assertTrue("Close blocked behind connector", System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(250));
            assertTrue(upstream.isClosed()); assertEquals(-1, client.getInputStream().read());
            assertFalse("Unfinished connector incorrectly reported retired", broker.awaitStopped(50));
            assertEquals(1, broker.activeSessions());
            release.countDown();
            assertTrue(second.get(1, TimeUnit.SECONDS).isClosed());
            assertTrue(broker.awaitStopped(2000)); assertEquals(1, calls.get());
        } finally { release.countDown(); }
    }

    @Test public void saturationHasNoQueueAndHandshakeFailureFreesOwnedSlot() throws Exception {
        final var calls = new AtomicInteger();
        try (final var fixture = server(); final var broker = new NativeRouteBroker(false, () -> true,
                (host, port, owner) -> { calls.incrementAndGet(); return connect(fixture, owner); },
                limits(2, 2000, 2000, 5000))) {
            final var held = new ArrayList<Socket>();
            try {
                for (int i = 0; i < 2; i++) { final var socket = client(broker); greet(socket); held.add(socket); }
                await(() -> broker.activeSessions() == 2);
                for (int i = 0; i < 4; i++) {
                    try (final var excess = client(broker)) { assertEquals(-1, excess.getInputStream().read()); }
                }
                assertEquals(2, broker.activeSessions()); assertTrue(broker.workerCount() <= 2);
                assertEquals(0, broker.pumpCount()); assertEquals(0, calls.get());
                held.get(0).getOutputStream().write(new byte[]{4}); held.get(0).shutdownOutput();
                assertEquals(-1, held.get(0).getInputStream().read());
                await(() -> broker.activeSessions() == 1);
                try (final var replacement = client(broker)) {
                    greet(replacement); domain(replacement, 1, "example.com", 443);
                    assertEquals(0, read(replacement, 10)[1]);
                    try (final var upstream = fixture.accept()) {
                        assertEquals(1, calls.get()); assertTrue(broker.workerCount() <= 2);
                        assertTrue(broker.pumpCount() <= 2); stopped(broker);
                    }
                }
            } finally { for (final var socket : held) socket.close(); }
        }
    }

    @Test public void closeCancelsBothDirectionsOfAnAdmittedActiveStream() throws Exception {
        try (final var fixture = server(); final var broker = broker(false, fixture, new AtomicInteger());
             final var client = client(broker)) {
            greet(client); domain(client, 1, "example.com", 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) {
                upstream.setSoTimeout(2000);
                client.getOutputStream().write(11); assertEquals(11, upstream.getInputStream().read());
                upstream.getOutputStream().write(12); assertEquals(12, client.getInputStream().read());
                stopped(broker);
                assertEquals(-1, client.getInputStream().read());
                assertEquals(-1, upstream.getInputStream().read());
            }
        }
    }

    @Test public void inactivityClosesIdleRelayWithoutWaitingForAbsoluteDeadline() throws Exception {
        try (final var fixture = server(); final var broker = new NativeRouteBroker(false, () -> true,
                (host, port, owner) -> connect(fixture, owner), limits(1, 1000, 150, 3000));
             final var client = client(broker)) {
            greet(client); domain(client, 1, "example.com", 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) {
                upstream.setSoTimeout(2000); final long start = System.nanoTime();
                assertEquals(-1, client.getInputStream().read());
                assertTrue(System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(700));
                assertEquals(-1, upstream.getInputStream().read());
                stopped(broker);
            }
        }
    }

    @Test public void activeBidirectionalTrafficStillExpiresAtAbsoluteDeadline() throws Exception {
        try (final var fixture = server(); final var broker = new NativeRouteBroker(false, () -> true,
                (host, port, owner) -> connect(fixture, owner), limits(1, 500, 250, 650));
             final var client = client(broker)) {
            final long start = System.nanoTime();
            greet(client); domain(client, 1, "example.com", 443); assertEquals(0, read(client, 10)[1]);
            try (final var upstream = fixture.accept()) {
                upstream.setSoTimeout(2000);
                final var echoWorker = daemon(() -> {
                    try {
                        int value;
                        while ((value = upstream.getInputStream().read()) != -1) upstream.getOutputStream().write(value);
                    } catch (IOException closedStream) { }
                });
                try {
                    int replies = 0; long largestGap = 0, lastReply = start; boolean expired = false;
                    while (System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(1500)) {
                        try {
                            client.getOutputStream().write(42);
                            final int value = client.getInputStream().read();
                            if (value == -1) { expired = true; break; }
                            assertEquals(42, value); replies++;
                            final long now = System.nanoTime(); largestGap = Math.max(largestGap, now - lastReply); lastReply = now;
                        } catch (SocketException closedStream) { expired = true; break; }
                        Thread.sleep(20);
                    }
                    final long elapsed = System.nanoTime() - start;
                    largestGap = Math.max(largestGap, System.nanoTime() - lastReply);
                    assertTrue("Missing traffic positive control", replies >= 5);
                    assertTrue("Active relay outlived absolute limit", expired);
                    assertTrue("Early retirement could be idle timeout", elapsed >= TimeUnit.MILLISECONDS.toNanos(500));
                    assertTrue("Absolute retirement exceeded bound", elapsed < TimeUnit.MILLISECONDS.toNanos(1000));
                    assertTrue("Traffic gap could satisfy inactivity limit", largestGap < TimeUnit.MILLISECONDS.toNanos(200));
                    stopped(broker);
                } finally { broker.close(); upstream.close(); echoWorker.join(2000); assertFalse(echoWorker.isAlive()); }
            }
        }
    }

    @Test public void connectorFailureClosesRegisteredSocketAndPermitsReplacement() throws Exception {
        final var sockets = new ArrayList<Socket>();
        final var calls = new AtomicInteger();
        try (final var fixture = server(); final var broker = new NativeRouteBroker(false, () -> true,
                (host, port, owner) -> {
                    calls.incrementAndGet(); final var socket = new Socket(); sockets.add(socket);
                    if (!owner.own(socket)) throw new IOException("Retired");
                    throw new IOException("Controlled handshake failure");
                }, limits(1, 1000, 1000, 3000))) {
            for (int i = 0; i < 2; i++) {
                try (final var client = client(broker)) {
                    greet(client); domain(client, 1, "example.com", 443);
                    assertEquals(-1, client.getInputStream().read());
                    await(() -> broker.activeSessions() == 0);
                }
            }
            assertEquals(2, calls.get()); assertEquals(2, sockets.size());
            for (final var socket : sockets) assertTrue(socket.isClosed());
            stopped(broker);
        }
    }

    private static final String B32 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.b32.i2p";

    @Test public void privateI2pBrokerRetainsLifetimeButRefusesDestinationWorkDuringRecreationGap() throws Exception {
        final var lifetime = new AtomicBoolean(true); final var admitted = new AtomicBoolean(true);
        final var terminal = new CountDownLatch(1); final var calls = new AtomicInteger();
        final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                lifetime::get, admitted::get,
                (host, port, owner) -> { calls.incrementAndGet(); throw new IOException("Controlled destination failure"); },
                terminal::countDown);
        try {
            try (final var before = client(broker)) {
                greet(before); domain(before, 1, B32, 80);
                assertEquals(1, read(before, 10)[1]);
                assertEquals(-1, before.getInputStream().read());
            }
            assertEquals(1, calls.get());
            admitted.set(false);
            try (final var gap = client(broker)) { assertEquals(-1, gap.getInputStream().read()); }
            assertEquals(1, calls.get()); assertEquals(1, terminal.getCount());
            admitted.set(true);
            try (final var after = client(broker)) {
                greet(after); domain(after, 1, B32, 80);
                assertEquals(1, read(after, 10)[1]);
                assertEquals(-1, after.getInputStream().read());
            }
            assertEquals(2, calls.get()); assertEquals(1, terminal.getCount());
            lifetime.set(false); assertTrue(terminal.await(2, TimeUnit.SECONDS));
            assertTrue(broker.awaitStopped(2000));
        } finally { stopped(broker); }
    }

    @Test public void i2pWrongNetworkPortAndLiteralRefuseBeforeAcquisition() throws Exception {
        final var calls = new AtomicInteger();
        try (final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                () -> true, (host, port, owner) -> { calls.incrementAndGet(); throw new IOException("Unexpected"); })) {
            for (final var host : new String[]{"example.com", ONION, "site.i2p", "sub." + B32,
                    B32.toUpperCase(Locale.ROOT), B32 + ".", "127.0.0.1"}) {
                try (final var front = client(broker)) {
                    greet(front); domain(front, 1, host, 80); assertEquals(2, read(front, 10)[1]);
                }
            }
            try (final var front = client(broker)) {
                greet(front); domain(front, 1, B32, 8080); assertEquals(2, read(front, 10)[1]);
            }
            try (final var front = client(broker)) {
                greet(front); literal(front, new byte[]{127, 0, 0, 1}, 80); assertEquals(2, read(front, 10)[1]);
            }
            assertEquals(0, calls.get()); stopped(broker);
        }
    }

    @Test public void i2pAcquisitionFailuresReturnOneStandardFailureFrameWithoutRetry() throws Exception {
        final var target = new net.i2p.data.Destination(net.i2p.data.Base64.encode(new byte[387]));
        for (int selected = 0; selected < 3; selected++) {
            final int mode = selected;
            final var lookups = new AtomicInteger(); final var connects = new AtomicInteger();
            final var backend = new I2pRouteConnector.Backend() {
                @Override public boolean current() { return true; }
                @Override public net.i2p.data.Destination lookup(String host, long timeout) throws IOException {
                    lookups.incrementAndGet();
                    if (mode == 0) return null;
                    if (mode == 2) {
                        final byte[] different = new byte[387]; different[0] = 1;
                        try { return new net.i2p.data.Destination(net.i2p.data.Base64.encode(different)); }
                        catch (net.i2p.data.DataFormatException invalid) { throw new IOException(invalid); }
                    }
                    return target;
                }
                @Override public net.i2p.client.streaming.I2PSocketOptions options() {
                    return (net.i2p.client.streaming.I2PSocketOptions) java.lang.reflect.Proxy.newProxyInstance(
                            getClass().getClassLoader(), new Class<?>[]{net.i2p.client.streaming.I2PSocketOptions.class},
                            (proxy, method, args) -> { assertTrue(method.getName().startsWith("set")); return null; });
                }
                @Override public net.i2p.client.streaming.I2PSocket connect(net.i2p.data.Destination destination,
                        net.i2p.client.streaming.I2PSocketOptions options) throws IOException {
                    connects.incrementAndGet(); throw new IOException("Controlled private detail never goes on the wire");
                }
            };
            try (final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                    () -> true, new I2pRouteConnector(new I2pRoutePolicy(1, java.util.Collections.emptyMap()), backend));
                 final var front = client(broker)) {
                greet(front); domain(front, 1, target.toBase32(), 80);
                assertArrayEquals(new byte[]{5, (byte) (mode == 0 ? 4 : mode == 1 ? 5 : 2), 0, 1, 127, 0, 0, 1, 0, 0}, read(front, 10));
                assertEquals(-1, front.getInputStream().read());
                assertEquals(1, lookups.get()); assertEquals(mode == 1 ? 1 : 0, connects.get());
                stopped(broker);
            }
        }
    }

    @Test public void i2pLookupDeadlineRevokesButRetainsBlockedSlotUntilReturn() throws Exception {
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var lateCurrent = new CompletableFuture<Boolean>();
        final var pending = new NativeRouteUpstream.SocketStream(new Socket());
        final var calls = new AtomicInteger();
        final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                () -> true, (host, port, owner) -> {
                    calls.incrementAndGet(); assertTrue(owner.own(pending)); entered.countDown();
                    boolean interrupted = false;
                    while (true) {
                        try { release.await(); break; }
                        catch (InterruptedException retained) { interrupted = true; }
                    }
                    lateCurrent.complete(owner.isCurrent());
                    assertFalse(owner.beginConnect());
                    if (interrupted) Thread.currentThread().interrupt();
                    return pending;
                }, new NativeRouteBroker.Limits(1, 1000, 1000, 3000, 16384, 100));
        try (final var front = client(broker)) {
            greet(front); domain(front, 1, B32, 80); assertTrue(entered.await(1, TimeUnit.SECONDS));
            await(() -> pending.isClosed()); assertEquals(1, broker.activeSessions());
            try (final var rejected = client(broker)) { assertEquals(-1, rejected.getInputStream().read()); }
            assertEquals(1, calls.get());
            broker.close(); assertFalse("Blocked connector slot released", broker.awaitStopped(50));
            release.countDown(); assertFalse(lateCurrent.get(1, TimeUnit.SECONDS));
            assertTrue(broker.awaitStopped(2000)); assertEquals(0, broker.activeSessions());
        } finally { release.countDown(); stopped(broker); }
    }

    @Test public void i2pConnectDeadlineRevokesButRetainsBlockedSlotUntilReturn() throws Exception {
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var lateCurrent = new CompletableFuture<Boolean>();
        final var pending = new NativeRouteUpstream.SocketStream(new Socket());
        final var calls = new AtomicInteger();
        final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                () -> true, (host, port, owner) -> {
                    calls.incrementAndGet(); assertTrue(owner.own(pending)); assertTrue(owner.beginConnect()); entered.countDown();
                    boolean interrupted = false;
                    while (true) {
                        try { release.await(); break; }
                        catch (InterruptedException retained) { interrupted = true; }
                    }
                    lateCurrent.complete(owner.isCurrent());
                    assertFalse(owner.beginConnect());
                    if (interrupted) Thread.currentThread().interrupt();
                    return pending;
                }, new NativeRouteBroker.Limits(1, 1000, 1000, 3000, 16384, 100));
        try (final var front = client(broker)) {
            greet(front); domain(front, 1, B32, 80); assertTrue(entered.await(1, TimeUnit.SECONDS));
            await(() -> pending.isClosed()); assertEquals(1, broker.activeSessions());
            try (final var rejected = client(broker)) { assertEquals(-1, rejected.getInputStream().read()); }
            assertEquals(1, calls.get());
            broker.close(); assertFalse("Blocked connector slot released", broker.awaitStopped(50));
            release.countDown(); assertFalse(lateCurrent.get(1, TimeUnit.SECONDS));
            assertTrue(broker.awaitStopped(2000)); assertEquals(0, broker.activeSessions());
        } finally { release.countDown(); stopped(broker); }
    }

    @Test public void i2pConnectPhaseCannotRepeat() throws Exception {
        final var transitioned = new CompletableFuture<Boolean>();
        final var repeat = new CompletableFuture<Boolean>();
        try (final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                () -> true, (host, port, owner) -> {
                    final var pending = new NativeRouteUpstream.SocketStream(new Socket());
                    assertTrue(owner.own(pending));
                    transitioned.complete(owner.beginConnect());
                    repeat.complete(owner.beginConnect());
                    throw new IOException("Controlled failure");
                }); final var front = client(broker)) {
            greet(front); domain(front, 1, B32, 443); assertEquals(1, read(front, 10)[1]);
            assertEquals(-1, front.getInputStream().read());
            assertTrue(transitioned.get(1, TimeUnit.SECONDS)); assertFalse(repeat.get(1, TimeUnit.SECONDS));
            stopped(broker);
        }
    }

    @Test public void i2pStreamSeamPreservesBinaryHalfCloseAndRemainingResponse() throws Exception {
        final var request = new CompletableFuture<byte[]>();
        try (final var fixture = server()) {
            final var worker = daemon(() -> {
                try (final var peer = fixture.accept()) {
                    peer.setSoTimeout(2000);
                    final var body = new ByteArrayOutputStream(); int b;
                    while ((b = peer.getInputStream().read()) != -1) body.write(b);
                    request.complete(body.toByteArray());
                    peer.getOutputStream().write(new byte[]{0, (byte)255, 9}); peer.shutdownOutput();
                } catch (Throwable failure) { request.completeExceptionally(failure); }
            });
            try (final var broker = NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()),
                    () -> true, (host, port, owner) -> {
                        final var socket = new Socket(); final var stream = new NativeRouteUpstream.SocketStream(socket);
                        if (!owner.own(stream) || !owner.beginConnect()) throw new IOException("Retired");
                        socket.connect(new InetSocketAddress(loopback(), fixture.getLocalPort()), 1000);
                        return stream;
                    }); final var front = client(broker)) {
                greet(front); domain(front, 1, B32, 80); assertEquals(0, read(front, 10)[1]);
                front.getOutputStream().write(new byte[]{(byte)255, 0, 1}); front.shutdownOutput();
                assertArrayEquals(new byte[]{0, (byte)255, 9}, read(front, 3));
                assertEquals(-1, front.getInputStream().read());
                assertArrayEquals(new byte[]{(byte)255, 0, 1}, request.get(2, TimeUnit.SECONDS));
                stopped(broker);
            } finally { worker.join(2000); assertFalse(worker.isAlive()); }
        }
    }

    @Test public void i2pTimerObservationUsesActualElapsedAndIoWithoutResettingActiveClock() throws Exception {
        try (final var fixture = server(); final var broker = timerBroker(fixture, 4000, 8000)) {
            long oldIncarnation;
            try (final var front = client(broker)) {
                await(() -> broker.activeSessions() == 1);
                assertNull(broker.observeConnection(front.getLocalPort(), 0));
                greet(front); domain(front, 1, B32, 80); assertEquals(0, read(front, 10)[1]);
                try (final var peer = fixture.accept()) {
                    final var first = broker.observeConnection(front.getLocalPort(), 0); assertNotNull(first);
                    assertEquals(front.getLocalPort(), first.clientPort); assertTrue(first.incarnation > 0);
                    oldIncarnation = first.incarnation;
                    final var batch = broker.observeConnections(); assertEquals(1, batch.length);
                    assertEquals(first.incarnation, batch[0].incarnation); assertEquals(front.getLocalPort(), batch[0].clientPort);
                    final long idleDeadline = first.observedAtNanos + first.idleRemainingNanos;
                    final long activeDeadline = first.observedAtNanos + first.activeRemainingNanos;
                    Thread.sleep(25);
                    final var elapsed = broker.observeConnection(front.getLocalPort(), first.incarnation); assertNotNull(elapsed);
                    assertTrue(elapsed.observedAtNanos > first.observedAtNanos);
                    assertTrue(elapsed.idleRemainingNanos < first.idleRemainingNanos);
                    assertTrue(elapsed.activeRemainingNanos < first.activeRemainingNanos);
                    assertEquals(idleDeadline, elapsed.observedAtNanos + elapsed.idleRemainingNanos);
                    assertEquals(activeDeadline, elapsed.observedAtNanos + elapsed.activeRemainingNanos);
                    assertNull(broker.observeConnection(front.getLocalPort(), first.incarnation + 1));
                    assertNull(broker.observeConnection(0, first.incarnation));
                    assertNull(broker.observeConnection(front.getLocalPort(), -1));
                    front.getOutputStream().write(7); assertEquals(7, peer.getInputStream().read());
                    await(() -> { final var current = broker.observeConnection(front.getLocalPort(), first.incarnation);
                        return current != null && current.observedAtNanos + current.idleRemainingNanos > idleDeadline; });
                    final var refreshed = broker.observeConnection(front.getLocalPort(), first.incarnation); assertNotNull(refreshed);
                    assertEquals(activeDeadline, refreshed.observedAtNanos + refreshed.activeRemainingNanos);
                }
            }
            await(() -> broker.activeSessions() == 0);
            try (final var replacement = client(broker)) {
                greet(replacement); domain(replacement, 1, B32, 80); assertEquals(0, read(replacement, 10)[1]);
                try (final var peer = fixture.accept()) {
                    assertNull(broker.observeConnection(replacement.getLocalPort(), oldIncarnation));
                    final var current = broker.observeConnection(replacement.getLocalPort(), 0); assertNotNull(current);
                    assertTrue(current.incarnation > oldIncarnation);
                    stopped(broker); assertNull(broker.observeConnection(replacement.getLocalPort(), current.incarnation));
                    assertEquals(0, broker.observeConnections().length);
                }
            }
        }
    }

    @Test public void i2pTimerPollingCannotPostponeActualIdleRetirement() throws Exception {
        try (final var fixture = server(); final var broker = timerBroker(fixture, 150, 3000); final var front = client(broker)) {
            greet(front); domain(front, 1, B32, 80); assertEquals(0, read(front, 10)[1]);
            try (final var peer = fixture.accept()) {
                final var first = broker.observeConnection(front.getLocalPort(), 0); assertNotNull(first);
                final long idleDeadline = first.observedAtNanos + first.idleRemainingNanos;
                final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
                while (System.nanoTime() < end) {
                    final var observed = broker.observeConnection(front.getLocalPort(), first.incarnation);
                    if (observed == null) break;
                    if (observed.idleRemainingNanos > 0) assertEquals(idleDeadline, observed.observedAtNanos + observed.idleRemainingNanos);
                    Thread.sleep(5);
                }
                assertEquals(-1, front.getInputStream().read());
                await(() -> broker.activeSessions() == 0);
                assertNull(broker.observeConnection(front.getLocalPort(), first.incarnation)); stopped(broker);
            }
        }
    }

    private static NativeRouteBroker timerBroker(ServerSocket fixture, int idleMs, long activeMs) throws IOException {
        return NativeRouteBroker.i2p(new I2pRoutePolicy(1, java.util.Collections.emptyMap()), () -> true,
                (host, port, owner) -> {
                    final var socket = new Socket(); final var stream = new NativeRouteUpstream.SocketStream(socket);
                    if (!owner.own(stream) || !owner.beginConnect()) throw new IOException("Retired");
                    socket.connect(new InetSocketAddress(loopback(), fixture.getLocalPort()), 1000); return stream;
                }, new NativeRouteBroker.Limits(1, 1000, idleMs, activeMs, 16384));
    }

    private static NativeRouteBroker broker(final boolean tor, final ServerSocket fixture,
                                             final AtomicInteger calls) throws IOException {
        return new NativeRouteBroker(tor, () -> true, (host, port, owner) -> {
            calls.incrementAndGet(); return connect(fixture, owner);
        });
    }
    private static NativeRouteBroker denyUnexpectedConnector(final AtomicInteger calls) throws IOException {
        return new NativeRouteBroker(false, () -> true, (host, port, owner) -> {
            calls.incrementAndGet(); throw new IOException("Unexpected connector");
        });
    }
    private static NativeRouteBroker.Limits limits(final int sessions, final int framingMs,
                                                   final int idleMs, final long lifetimeMs) {
        return new NativeRouteBroker.Limits(sessions, framingMs, idleMs, lifetimeMs, 16 * 1024);
    }
    private static Socket connect(final ServerSocket fixture, final NativeRouteBroker.SocketOwner owner) throws IOException {
        final var socket = new Socket();
        if (!owner.own(socket)) throw new IOException("Retired socket owner");
        try { socket.connect(new InetSocketAddress(loopback(), fixture.getLocalPort()), 1000); return socket; }
        catch (IOException failedConnect) { socket.close(); throw failedConnect; }
    }
    private static InetAddress loopback() throws IOException { return InetAddress.getByAddress(new byte[]{127, 0, 0, 1}); }
    private static ServerSocket server() throws IOException {
        final var socket = new ServerSocket(); socket.bind(new InetSocketAddress(loopback(), 0)); socket.setSoTimeout(2000); return socket;
    }
    private static Socket client(final NativeRouteBroker broker) throws IOException {
        final var socket = new Socket(); socket.connect(new InetSocketAddress(loopback(), broker.port()), 1000);
        socket.setSoTimeout(2000); return socket;
    }
    private static void greet(final Socket socket) throws IOException {
        socket.getOutputStream().write(new byte[]{5, 1, 0}); assertArrayEquals(new byte[]{5, 0}, read(socket, 2));
    }
    private static void expectNumericNymConnect(Socket socket, byte[] address) throws IOException {
        socket.setSoTimeout(2000);
        assertArrayEquals(new byte[]{5, 1, 0}, read(socket, 3));
        socket.getOutputStream().write(new byte[]{5, 0});
        assertArrayEquals(new byte[]{5, 1, 0, (byte) (address.length == 4 ? 1 : 4)}, read(socket, 4));
        assertArrayEquals(address, read(socket, address.length));
        assertArrayEquals(new byte[]{1, (byte) 187}, read(socket, 2));
        socket.getOutputStream().write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0});
    }
    private static void domain(final Socket socket, final int command, final String host, final int port) throws IOException {
        final var bytes = new ByteArrayOutputStream(); final byte[] name = host.getBytes(StandardCharsets.US_ASCII);
        bytes.write(new byte[]{5, (byte) command, 0, 3, (byte) name.length}); bytes.write(name);
        bytes.write(port >> 8); bytes.write(port); socket.getOutputStream().write(bytes.toByteArray());
    }
    private static void literal(final Socket socket, final byte[] address, final int port) throws IOException {
        final var bytes = new ByteArrayOutputStream(); bytes.write(new byte[]{5, 1, 0, (byte) (address.length == 4 ? 1 : 4)});
        bytes.write(address); bytes.write(port >> 8); bytes.write(port); socket.getOutputStream().write(bytes.toByteArray());
    }
    private static byte[] read(final Socket socket, final int count) throws IOException {
        final byte[] bytes = new byte[count]; int offset = 0;
        while (offset < count) { final int n = socket.getInputStream().read(bytes, offset, count - offset);
            if (n < 0) throw new EOFException(); offset += n; }
        return bytes;
    }
    private static Thread daemon(final Runnable work) {
        final var thread = new Thread(work, "p049-broker-fixture"); thread.setDaemon(true); thread.start(); return thread;
    }
    private static void stopped(final NativeRouteBroker broker) throws Exception {
        broker.close(); assertTrue("Broker ownership survived cleanup", broker.awaitStopped(2000));
    }
    private static void await(final BooleanSupplier condition) throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue("Bounded observation did not finish", condition.getAsBoolean());
    }
}
