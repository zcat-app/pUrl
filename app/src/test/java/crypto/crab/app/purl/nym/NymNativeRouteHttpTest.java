package crypto.crab.app.purl.nym;

import org.junit.Test;

import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteConnector;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.Request;

import static org.junit.Assert.*;

public class NymNativeRouteHttpTest {
    @Test public void adapterWaitsForLoadAndThenSendsUnresolvedHostnameThroughTheSelectedBroker() throws Exception {
        try (var fixture = new ServerSocket(0, 1, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}))) {
            fixture.setSoTimeout(3000);
            final var exchange = new FutureTask<Void>(() -> {
                try (var socket = fixture.accept()) {
                    socket.setSoTimeout(3000);
                    final var input = socket.getInputStream();
                    final var output = socket.getOutputStream();
                    assertEquals(5, input.read());
                    final int methodCount = input.read();
                    assertTrue(methodCount > 0);
                    final byte[] methods = input.readNBytes(methodCount);
                    assertEquals(methodCount, methods.length);
                    boolean noAuthentication = false;
                    for (byte method : methods) noAuthentication |= method == 0;
                    assertTrue(noAuthentication);
                    output.write(new byte[]{5, 0});
                    assertArrayEquals(new byte[]{5, 1, 0, 3}, input.readNBytes(4));
                    final int length = input.read();
                    assertEquals("example.org", new String(input.readNBytes(length), StandardCharsets.US_ASCII));
                    assertArrayEquals(new byte[]{1, (byte) 187}, input.readNBytes(2));
                    output.write(new byte[]{5, 2, 0, 1, 0, 0, 0, 0, 0, 0}); // Deliberate SOCKS refusal.
                }
                return null;
            });
            final var server = new Thread(exchange, "nym-socks-fixture");
            server.setDaemon(true);
            server.start();
            final var endpoint = (InetSocketAddress) fixture.getLocalSocketAddress();
            final var loadArmed = new AtomicBoolean();
            final var client = NymHttpClient.create(endpoint, loadArmed::get);
            final var request = new Request.Builder().url("https://example.org/").build();
            assertEquals("Nym request refused",
                    assertThrows(IOException.class, client.newCall(request)::execute).getMessage());
            loadArmed.set(true);
            final var call = client.newCall(request);
            call.timeout().timeout(4, TimeUnit.SECONDS);
            assertThrows(IOException.class, call::execute);
            exchange.get(5, TimeUnit.SECONDS);
        }
    }

    @Test public void staleLeaseAndInvalidDestinationAreRefusedBeforeCallingTheBroker() {
        final var local = InetSocketAddress.createUnresolved("localhost", 12345);
        assertThrows(IllegalArgumentException.class, () -> NymHttpClient.create(local, () -> true));
        final var endpoint = new InetSocketAddress("127.0.0.1", 9);
        final var stale = NymHttpClient.create(endpoint, () -> false);
        final var active = NymHttpClient.create(endpoint, () -> true);
        final var https = new Request.Builder().url("https://example.org/").build();
        final var cleartext = new Request.Builder().url("http://example.org:443/").build();
        assertEquals("Nym request refused", assertThrows(IOException.class, stale.newCall(https)::execute).getMessage());
        assertEquals("Nym request refused", assertThrows(IOException.class, active.newCall(cleartext)::execute).getMessage());
    }

    @Test public void expiredQualificationClosesAnActiveManagedStreamAndRefusesTheHttpAdapter() throws Exception {
        final var preset = NymRequesterPolicy.Resolver.QUAD9_SECURE;
        final var profile = new NymRequesterPolicy.Profile("test-window", "fixture", preset, 1_000, 2_000);
        final var elapsed = new AtomicLong();
        final var registry = new NymRequesterPolicy(List.of(profile), () -> 1_500);
        final var qualification = registry.forStart(profile.evidenceId(), elapsed::get, 600);
        assertNotNull(qualification);
        final var terminal = new CountDownLatch(1);
        final byte[] target = {8, 8, 4, 4};
        final var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        try (var fixture = new ServerSocket(0, 1, loopback);
             var broker = NativeRouteBroker.nymManaged(qualification::isCurrent, qualification::isCurrent,
                     (InetSocketAddress) fixture.getLocalSocketAddress(), preset.bootstrap(),
                     (name, dial, deadline) -> new NativeRouteConnector.ResolvedAddresses(name, List.of(target), deadline),
                     terminal::countDown);
             var socket = new Socket()) {
            fixture.setSoTimeout(3000);
            socket.connect(broker.endpoint());
            socket.setSoTimeout(3000);
            socket.getOutputStream().write(new byte[]{5, 1, 0});
            assertArrayEquals(new byte[]{5, 0}, socket.getInputStream().readNBytes(2));
            final byte[] host = "example.org".getBytes(StandardCharsets.US_ASCII);
            socket.getOutputStream().write(new byte[]{5, 1, 0, 3, (byte) host.length});
            socket.getOutputStream().write(host);
            socket.getOutputStream().write(new byte[]{1, (byte) 187});

            try (var upstream = fixture.accept()) {
                upstream.setSoTimeout(3000);
                final var input = upstream.getInputStream();
                final var output = upstream.getOutputStream();
                assertArrayEquals(new byte[]{5, 1, 0}, input.readNBytes(3));
                output.write(new byte[]{5, 0});
                assertArrayEquals(new byte[]{5, 1, 0, 1, 8, 8, 4, 4, 1, (byte) 187}, input.readNBytes(10));
                output.write(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0});
                assertEquals(0, socket.getInputStream().readNBytes(10)[1]);
                final byte[] tlsOpening = {22, 3, 1, 0, 1, 1};
                socket.getOutputStream().write(tlsOpening);
                assertArrayEquals(tlsOpening, input.readNBytes(tlsOpening.length));
                socket.getOutputStream().write(73);
                assertEquals("Forward relay delivers data before expiry", 73, input.read());
                output.write(74);
                assertEquals("Reverse relay delivers data before expiry", 74, socket.getInputStream().read());

                elapsed.set(500);
                assertTrue(terminal.await(3, TimeUnit.SECONDS));
                assertTrue("Both original relay tasks returned", broker.awaitStopped(3000));
                assertEquals("The client socket retired", -1, socket.getInputStream().read());
                assertEquals("The upstream socket retired", -1, input.read());
            }
            elapsed.set(0);
            assertFalse("An expired generation cannot resume", qualification.isCurrent());
            final var client = NymHttpClient.create(broker.endpoint(), qualification::isCurrent);
            final var request = new Request.Builder().url("https://example.org/").build();
            assertEquals("Nym request refused",
                    assertThrows(IOException.class, client.newCall(request)::execute).getMessage());
        }
    }
}
