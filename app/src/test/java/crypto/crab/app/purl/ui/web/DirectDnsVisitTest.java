package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.RedirectCookieUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Request;
import org.junit.Test;

import static org.junit.Assert.*;

/** No external dial. The fake resolver and numeric sockets terminate on owned loopback. */
public final class DirectDnsVisitTest {
    private static final byte[] BOOTSTRAP = {11, 0, 0, 82};
    private static final byte[] PUBLIC = {11, 0, 0, 83};
    private static final String SITE = "site.purl-fixture.org";
    private static final String NEXT = "next.purl-fixture.org";

    @Test public void httpRedirectAndNativeSocksUseTheOriginalResolverAndNoSystemLookup() throws Exception {
        var current = new AtomicBoolean(true);
        var names = new CopyOnWriteArrayList<String>();
        var dials = new CopyOnWriteArrayList<InetSocketAddress>();
        try (var server = new ServerSocket(0, 4, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}))) {
            server.setSoTimeout(5000);
            var connector = NativeRouteConnector.directManaged(BOOTSTRAP, (host, sockets, deadline) -> {
                assertArrayEquals(BOOTSTRAP, sockets.bootstrapAddress().getAddress());
                names.add(host);
                return new NativeRouteConnector.ResolvedAddresses(host, List.of(PUBLIC), deadline);
            }, (target, owner, deadline) -> new Socket(Proxy.NO_PROXY) {
                @Override public void connect(SocketAddress address, int timeout) throws IOException {
                    assertEquals(target, address);
                    dials.add(target);
                    super.connect(server.getLocalSocketAddress(), timeout);
                }
            }, 4000);
            try (var broker = NativeRouteBroker.directManaged(current::get, connector, () -> { })) {
                var job = new FutureTask<Void>(() -> {
                    for (int i = 0; i < 2; i++) {
                        try (var socket = server.accept()) {
                            socket.setSoTimeout(4000);
                            var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                            assertEquals("GET / HTTP/1.1", input.readLine());
                            boolean host = false;
                            for (String line; !(line = input.readLine()).isEmpty(); )
                                if (line.equalsIgnoreCase("Host: " + (i == 0 ? SITE : NEXT))) host = true;
                            assertTrue(host);
                            String status = i == 0 ? "302 Found\r\nLocation: http://" + NEXT + "/" : "200 OK";
                            socket.getOutputStream().write(("HTTP/1.1 " + status
                                    + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        }
                    }
                    try (var socket = server.accept()) {
                        socket.setSoTimeout(4000);
                        assertEquals(42, socket.getInputStream().read());
                        socket.getOutputStream().write(43);
                    }
                    return null;
                });
                var thread = new Thread(job, "direct-dns-loopback");
                thread.setDaemon(true);
                thread.start();
                var client = DirectDnsVisit.managedClient(broker.endpoint(), current::get);
                var other = DirectDnsVisit.managedClient(broker.endpoint(), current::get);
                assertNotSame(client.connectionPool(), other.connectionPool());
                assertThrows(IOException.class, () -> client.dns().lookup(SITE));
                var request = new Request.Builder().url("http://" + SITE + "/").build();
                var admitted = new CopyOnWriteArrayList<String>();
                var call = RedirectCookieUtils.createCall(client, request, false, () -> { }, () -> { },
                        hop -> admitted.add(hop.url().host()), () -> { },
                        RedirectCookieUtils.RedirectPolicy.ADMITTED_HTTP_HTTPS);
                try (var response = call.execute()) {
                    assertEquals(200, response.code());
                    assertEquals(NEXT, response.request().url().host());
                }
                assertEquals(List.of(SITE, NEXT), admitted);
                try (var nativeSocket = new Socket(new Proxy(Proxy.Type.SOCKS, broker.endpoint()))) {
                    nativeSocket.connect(InetSocketAddress.createUnresolved(SITE, 443), 4000);
                    nativeSocket.setSoTimeout(4000);
                    nativeSocket.getOutputStream().write(42);
                    assertEquals(43, nativeSocket.getInputStream().read());
                }
                job.get(6, TimeUnit.SECONDS);
                assertEquals(List.of(SITE, NEXT, SITE), names);
                assertEquals(List.of(80, 80, 443), dials.stream().map(InetSocketAddress::getPort).toList());
                for (var target : dials) assertArrayEquals(PUBLIC, target.getAddress().getAddress());
                current.set(false);
                assertThrows(IOException.class, () -> client.newCall(request).execute());
                assertEquals(3, dials.size());
            }
        }
    }

    @Test public void refusedNamesAndLiteralsNeverEnterPublicDnsOrFallBack() throws Exception {
        var queried = new CopyOnWriteArrayList<String>();
        var attempts = new CopyOnWriteArrayList<InetSocketAddress>();
        var connector = NativeRouteConnector.directManaged(BOOTSTRAP, (host, sockets, deadline) -> {
            queried.add(host);
            throw new IOException("Synthetic refusal");
        }, (target, owner, deadline) -> {
            attempts.add(target);
            throw new IOException("Synthetic numeric stop");
        }, 2000);
        var owner = new NativeRouteBroker.SocketOwner() {
            @Override public boolean own(Socket socket) { return true; }
            @Override public boolean isCurrent() { return true; }
        };
        for (String name : List.of("printer", "printer.local", "x.onion", "x.i2p", "x.example", "x.invalid"))
            assertThrows(IOException.class, () -> connector.connect(name, 443, owner));
        assertTrue(queried.isEmpty());
        assertTrue(attempts.isEmpty());
        for (String literal : List.of("127.0.0.1", "2600::1"))
            assertThrows(IOException.class, () -> connector.connect(literal, 443, owner));
        assertTrue(queried.isEmpty());
        assertEquals(2, attempts.size());
        assertThrows(IOException.class, () -> connector.connect(SITE, 80, owner));
        assertEquals(List.of(SITE), queried);
        assertEquals(2, attempts.size());
    }

    @Test public void proxyRefusalDoesNotTakeDirectAlternative() throws Exception {
        var proxy = new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.invalid", 8080));
        var selected = new ProxySelector() {
            @Override public List<Proxy> select(URI uri) {
                return uri.getScheme().equals("https") ? List.of(proxy, Proxy.NO_PROXY) : List.of(Proxy.NO_PROXY);
            }
            @Override public void connectFailed(URI uri, SocketAddress address, IOException failure) { fail(); }
        };
        assertThrows(IOException.class, () -> DirectDnsVisit.requireDirectSelector(selected, SITE, 80));
        assertThrows(IOException.class, () -> DirectDnsVisit.requireDirectSelector(null, SITE, 443));
    }

    @Test public void clearLookupFailureResetsGenericFailureWithoutClearingProxyRemedies() throws Exception {
        final var visit = new DirectDnsVisit((android.net.ConnectivityManager) null, null);
        final var failureField = DirectDnsVisit.class.getDeclaredField("failure");
        failureField.setAccessible(true);
        final var failure = (java.util.concurrent.atomic.AtomicInteger) failureField.get(visit);
        final var report = DirectDnsVisit.class.getDeclaredMethod("report", int.class);
        report.setAccessible(true);
        final var lookupFailed = DirectDnsVisit.class.getDeclaredMethod("lookupFailed");
        lookupFailed.setAccessible(true);

        lookupFailed.invoke(visit);
        assertEquals(crypto.crab.app.purl.R.string.web_dns_lookup_failed, failure.get());
        visit.clearLookupFailure();
        assertEquals(0, failure.get());
        lookupFailed.invoke(visit);
        assertEquals(crypto.crab.app.purl.R.string.web_dns_lookup_failed, failure.get());

        // Specific proxy remedies survive clearLookupFailure() and cannot be overwritten by generic lookup failure.
        for (int proxyRemedy : new int[]{
                crypto.crab.app.purl.R.string.web_dns_proxy_destination,
                crypto.crab.app.purl.R.string.web_dns_proxy_resolver
        }) {
            report.invoke(visit, proxyRemedy);
            assertEquals(proxyRemedy, failure.get());
            visit.clearLookupFailure();
            assertEquals(proxyRemedy, failure.get());
            lookupFailed.invoke(visit);
            assertEquals(proxyRemedy, failure.get());
        }
    }

    @Test public void observeLookupsReportsOnlyWhileCurrentAndResetsAfterClear() throws Exception {
        final var current = new AtomicBoolean(true);
        final var visit = new DirectDnsVisit((android.net.ConnectivityManager) null, null);
        final var failureField = DirectDnsVisit.class.getDeclaredField("failure");
        failureField.setAccessible(true);
        final var failure = (java.util.concurrent.atomic.AtomicInteger) failureField.get(visit);
        final var lookupFailed = DirectDnsVisit.class.getDeclaredMethod("lookupFailed");
        lookupFailed.setAccessible(true);
        final NativeRouteConnector.NymResolver observed = NativeRouteConnector.observeLookups(
                (host, sockets, deadline) -> { throw new java.net.UnknownHostException("Synthetic lookup failure"); },
                current::get,
                () -> {
                    try { lookupFailed.invoke(visit); }
                    catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
        // Active lookup failure records generic failure; clearing allows a later active failure to report again.
        assertThrows(java.net.UnknownHostException.class, () -> observed.resolve(SITE, null, System.nanoTime() + 1_000_000_000L));
        assertEquals(crypto.crab.app.purl.R.string.web_dns_lookup_failed, failure.get());
        visit.clearLookupFailure();
        assertEquals(0, failure.get());
        // Stale (non-current) lookup failure must NOT record failure.
        current.set(false);
        assertThrows(java.net.UnknownHostException.class, () -> observed.resolve(SITE, null, System.nanoTime() + 1_000_000_000L));
        assertEquals("Stale callback must be ignored", 0, failure.get());
        // Restoring active ownership reports again cleanly.
        current.set(true);
        assertThrows(java.net.UnknownHostException.class, () -> observed.resolve(SITE, null, System.nanoTime() + 1_000_000_000L));
        assertEquals(crypto.crab.app.purl.R.string.web_dns_lookup_failed, failure.get());
    }
}
