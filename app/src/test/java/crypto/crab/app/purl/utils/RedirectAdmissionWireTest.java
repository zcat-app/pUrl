package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Call;
import okhttp3.Cookie;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okio.BufferedSource;
import okio.ForwardingSource;
import okio.Okio;

/** Owned real HTTP/TLS loopback exchanges, with destination DNS/connect/wire counters. */
public class RedirectAdmissionWireTest {
    private static final byte[] BODY = "capture=žluťoučký&emoji=🦀".getBytes(StandardCharsets.UTF_8);
    private static final String REFERER = "https://source.purl.invalid/private?q=synthetic";

    @Test public void firstDestinationRefusalPrecedesDnsConnectAndWire() throws Exception {
        try (final var wire = new Wire(false, request -> reply(200, null))) {
            final var dns = new ArrayList<String>();
            final var client = client(dns);
            final var call = call(client, request(wire.url("a.purl.invalid", "/start")), false,
                    request -> { throw new IOException("Refused destination"); }, () -> { }, new Cookies());
            expectIo(call, "Refused destination");
            assertTrue(dns.isEmpty());
            assertEquals(0, wire.connections.get());
            assertTrue(wire.requests.isEmpty());
        }
    }

    @Test public void redirectRefusalHasNoDestinationDnsConnectOrSecondWire() throws Exception {
        try (final var forbidden = new Wire(false, request -> reply(200, null));
             final var first = new Wire(false, request -> reply(302, forbidden.url("blocked.i2p", "/end")))) {
            final var dns = new ArrayList<String>();
            final var admitted = new ArrayList<String>();
            final var call = call(client(dns), request(first.url("a.purl.invalid", "/start")), false,
                    request -> {
                        admitted.add(request.url().host());
                        if (request.url().host().equals("blocked.i2p")) throw new IOException("Wrong network");
                    }, () -> { }, new Cookies());
            expectIo(call, "Wrong network");
            assertEquals(List.of("a.purl.invalid", "blocked.i2p"), admitted);
            assertEquals(List.of("a.purl.invalid"), dns);
            assertEquals(1, first.requests.size());
            assertEquals(0, forbidden.connections.get());
            assertTrue(forbidden.requests.isEmpty());
        }
    }

    @Test public void ambiguousRawRedirectAuthoritiesRefuseBeforeCanonicalAdmissionOrDns() throws Exception {
        final var onion = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
        try (final var forbidden = new Wire(false, request -> reply(200, null))) {
            final int port = forbidden.port();
            final var unresolvablePort = "http://b.purl.invalid:\t" + port + "/end";
            final var targets = List.of(
                    "http://%70" + onion.substring(1) + ":" + port + "/end",
                    "http://" + onion.replace(".onion", ".\uff4fnion") + ":" + port + "/end",
                    "http://" + onion.replace(".onion", "\u3002onion") + ":" + port + "/end",
                    "http://b.purl.invalid\\@" + onion + ":" + port + "/end",
                    "http://%62.purl.invalid:" + port + "/end",
                    unresolvablePort,
                    "http://b.purl.invalid:" + port + "/e\tnd",
                    "http://ordinary@other@b.purl.invalid:" + port + "/end",
                    "http:////b.purl.invalid:" + port + "/end");
            for (final var target : targets) {
                try (final var first = new Wire(false, request -> reply(302, target))) {
                    final var dns = new ArrayList<String>();
                    final var admitted = new ArrayList<String>();
                    final var call = call(client(dns), request(first.url("a.purl.invalid", "/start")), false,
                            request -> {
                                admitted.add(request.url().host());
                                // Tor permits canonical valid onions. Raw spelling must still
                                // fail before this callback grants the canonical destination.
                                if (!ViewerDestination.classifyUrl(request.url().toString()).permits(true))
                                    throw new IOException("Wrong network");
                            }, () -> { }, new Cookies());
                    final var caseName = "raw redirect case " + targets.indexOf(target) + ": "
                            + target.replace("\t", "<TAB>");
                    if (target.equals(unresolvablePort)) {
                        // Pinned OkHttp encodes this port TAB to %09, then rejects
                        // the nonnumeric port. Unresolvable locations stay terminal;
                        // they never enter canonical admission or a second exchange.
                        try (final var response = call.execute()) {
                            assertEquals(caseName, 302, response.code());
                            assertEquals(caseName, "/start", response.request().url().encodedPath());
                            assertEquals(caseName, target, response.header("Location"));
                            assertNull(caseName, response.priorResponse());
                        }
                    } else {
                        // A TAB inside an already-encoded path is stripped by OkHttp;
                        // the raw URI guard must refuse before the normalized next hop.
                        expectProtocol(call, caseName);
                    }
                    assertEquals(target, List.of("a.purl.invalid"), admitted);
                    assertEquals(target, List.of("a.purl.invalid"), dns);
                    assertEquals(target, 1, first.connections.get());
                    assertEquals(target, 1, first.requests.size());
                    assertEquals(target, 0, forbidden.connections.get());
                    assertTrue(target, forbidden.requests.isEmpty());
                }
            }
        }
    }

    @Test public void actualRawRedirectAuthorityRatherThanUserInfoControlsRouteAdmission() throws Exception {
        final var onion = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
        try (final var end = new Wire(false, request -> reply(200, null))) {
            // Special text in userinfo is ordinary; ordinary-looking userinfo must
            // never authorize a special destination for a fixed Direct viewer.
            for (final boolean specialTarget : new boolean[]{false, true}) {
                final var target = "http://" + (specialTarget ? "b.purl.invalid@" + onion : onion + "@b.purl.invalid")
                        + ":" + end.port() + "/end";
                try (final var first = new Wire(false, request -> reply(302, target))) {
                    final var dns = new ArrayList<String>();
                    final var call = call(client(dns), request(first.url("a.purl.invalid", "/start")), false,
                            request -> {
                                if (!ViewerDestination.classifyUrl(request.url().toString()).permits(false))
                                    throw new IOException("Wrong network");
                            }, () -> { }, new Cookies());
                    if (specialTarget) {
                        expectIo(call, "Wrong network");
                        assertEquals(List.of("a.purl.invalid"), dns);
                    } else {
                        try (final var response = call.execute()) { assertEquals(200, response.code()); }
                        assertEquals(List.of("a.purl.invalid", "b.purl.invalid"), dns);
                        assertEquals("b.purl.invalid:" + end.port(), end.requests.get(0).header("Host"));
                    }
                }
            }
            assertEquals(1, end.connections.get());
            assertEquals(1, end.requests.size());
        }
    }

    @Test public void queryOnlyRedirectRetainsPinnedWirePathInsteadOfUriResolutionPath() throws Exception {
        try (final var wire = new Wire(false, request -> request.target.endsWith("?original=1")
                ? reply(302, "?after=2") : reply(200, null))) {
            final var original = request(wire.url("a.purl.invalid", "/folder/start?original=1"));
            try (final var response = call(client(new ArrayList<>()), original, false,
                    ignored -> { }, () -> { }, new Cookies()).execute()) {
                assertEquals(200, response.code());
                assertEquals("/folder/start?after=2", response.request().url().encodedPath()
                        + "?" + response.request().url().encodedQuery());
            }
            assertEquals(2, wire.requests.size());
            assertEquals("/folder/start?after=2", wire.requests.get(1).target);
        }
    }

    @Test public void expandedIpv6RawRedirectAgreesWithCompressedWireAuthorityThroughSelectedProxy() throws Exception {
        try (final var proxy = new Wire(false, request -> request.target.contains("/start")
                ? reply(302, "http://[0:0:0:0:0:0:0:1]:8123/end") : reply(200, null))) {
            final var selected = client(new ArrayList<>()).newBuilder()
                    .proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", proxy.port())))
                    .dns(host -> { throw new AssertionError("Proxy must carry admitted literal"); }).build();
            try (final var response = call(selected, request("http://a.purl.invalid/start"), false,
                    request -> {
                        assertTrue(ViewerDestination.classifyUrl(request.url().toString()).permits(false));
                    }, () -> { }, new Cookies()).execute()) {
                assertEquals(200, response.code());
                assertEquals("::1", response.request().url().host());
            }
            assertEquals(2, proxy.requests.size());
            assertEquals("http://[::1]:8123/end", proxy.requests.get(1).target);
            assertEquals("[::1]:8123", proxy.requests.get(1).header("Host"));
        }
    }

    @Test public void cancellationDuringSecondAdmissionPreventsDestinationConnection() throws Exception {
        try (final var end = new Wire(false, request -> reply(200, null));
             final var first = new Wire(false, request -> reply(302, end.url("b.purl.invalid", "/end")))) {
            final var dns = new ArrayList<String>();
            final var owner = new AtomicReference<Call>();
            final var call = call(client(dns), request(first.url("a.purl.invalid", "/start")), false,
                    request -> { if (request.url().host().equals("b.purl.invalid")) owner.get().cancel(); },
                    () -> { }, new Cookies());
            owner.set(call);
            expectIo(call, null);
            assertTrue(call.isCanceled());
            assertEquals(List.of("a.purl.invalid"), dns);
            assertEquals(0, end.connections.get());
            assertEquals(1, first.requests.size());
        }
    }

    @Test public void retiredGenerationAfterResponseNeverStartsRedirect() throws Exception {
        try (final var end = new Wire(false, request -> reply(200, null));
             final var first = new Wire(false, request -> reply(302, end.url("b.purl.invalid", "/end")))) {
            final var dns = new ArrayList<String>();
            final var retired = new AtomicBoolean();
            final var client = client(dns).newBuilder().addNetworkInterceptor(chain -> {
                final var response = chain.proceed(chain.request());
                retired.set(true);
                return response;
            }).build();
            final var call = call(client, request(first.url("a.purl.invalid", "/start")), false,
                    request -> { }, () -> { if (retired.get()) throw new IOException("Generation retired"); },
                    new Cookies());
            expectIo(call, "Generation retired");
            assertEquals(List.of("a.purl.invalid"), dns);
            assertEquals(0, end.connections.get());
            assertEquals(1, first.requests.size());
        }
    }

    @Test public void postToGetCodesRemoveBodyHeadersWhile307308KeepExactCapturedBytes() throws Exception {
        for (final int code : new int[]{300, 301, 302, 303, 307, 308}) {
            try (final var wire = new Wire(false, request -> request.target.contains("/start")
                    ? reply(code, "/end") : reply(200, null))) {
                final var request = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                        .post(RequestBody.create(MediaType.parse("text/plain; charset=utf-8"), BODY))
                        .header("Content-Length", Integer.toString(BODY.length)).header("X-Fixture", "keep")
                        .header("Authorization", "synthetic").build();
                try (final var response = call(client(new ArrayList<>()), request, false,
                        ignored -> { }, () -> { }, new Cookies()).execute()) {
                    assertEquals(200, response.code());
                    assertEquals(code, response.priorResponse().code());
                    assertEquals(request.url().toString(), response.priorResponse().request().url().toString());
                    assertEquals("final", response.body().string());
                }
                assertEquals(2, wire.requests.size());
                assertArrayEquals(BODY, wire.requests.get(0).body);
                final var next = wire.requests.get(1);
                assertEquals("keep", next.header("X-Fixture"));
                assertEquals("synthetic", next.header("Authorization"));
                final boolean preserve = code == 307 || code == 308;
                assertEquals(preserve ? "POST" : "GET", next.method);
                assertArrayEquals(preserve ? BODY : new byte[0], next.body);
                if (preserve) {
                    assertEquals(Integer.toString(BODY.length), next.header("Content-Length"));
                    assertEquals("text/plain; charset=utf-8", next.header("Content-Type"));
                } else {
                    assertNull(next.header("Content-Length"));
                    assertNull(next.header("Content-Type"));
                    assertNull(next.header("Transfer-Encoding"));
                }
            }
        }
    }

    @Test public void pinnedPropfindQueryAndHeadRedirectRulesRemainOnActualWire() throws Exception {
        for (final var method : List.of("PROPFIND", "QUERY", "HEAD")) {
            for (final int code : new int[]{301, 303, 307}) {
                try (final var wire = new Wire(false, request -> request.target.contains("/start")
                        ? reply(code, "/end") : reply(200, null))) {
                    final var request = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                            .method(method, method.equals("HEAD") ? null : RequestBody.create(null, BODY)).build();
                    try (final var response = call(client(new ArrayList<>()), request, false,
                            ignored -> { }, () -> { }, new Cookies()).execute()) {
                        assertEquals(200, response.code());
                    }
                    final boolean toGet = method.equals("QUERY") && code == 303;
                    assertEquals(toGet ? "GET" : method, wire.requests.get(1).method);
                    assertArrayEquals(toGet || method.equals("HEAD") ? new byte[0] : BODY,
                            wire.requests.get(1).body);
                }
            }
        }
    }

    @Test public void crossOriginStripsAuthorizationCookiesAndNeverRestoresRestrictedReferrer() throws Exception {
        final var cookies = new Cookies();
        final var blocked = new AtomicInteger();
        try (final var wire = new Wire(false, request -> {
            if (request.target.contains("/start")) return reply(302, "/second")
                    .header("Referrer-Policy", "origin");
            if (request.target.contains("/second")) return reply(307,
                    "http://b.purl.invalid:" + request.header("Host").split(":")[1] + "/third")
                    .header("Referrer-Policy", "no-referrer");
            if (request.target.contains("/third")) return reply(302,
                    "http://a.purl.invalid:" + request.header("Host").split(":")[1] + "/end")
                    .header("Referrer-Policy", "unsafe-url");
            return reply(200, null);
        })) {
            cookies.eligible = "original=1; destination=secret";
            final var original = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                    .header("Cookie", "original=1").header("Authorization", "synthetic")
                    .header("Referer", REFERER).build();
            try (final var response = RedirectCookieUtils.createCall(client(new ArrayList<>()), original,
                    false, blocked::incrementAndGet, () -> { }, ignored -> { }, () -> { }, cookies).execute()) {
                assertEquals(200, response.code());
            }
            assertEquals(4, wire.requests.size());
            assertEquals(REFERER, wire.requests.get(0).header("Referer"));
            assertEquals("https://source.purl.invalid/", wire.requests.get(1).header("Referer"));
            assertEquals("original=1", wire.requests.get(1).header("Cookie"));
            assertNull(wire.requests.get(2).header("Cookie"));
            assertNull(wire.requests.get(2).header("Authorization"));
            assertNull(wire.requests.get(2).header("Referer"));
            assertNull(wire.requests.get(3).header("Referer"));
            assertNull(wire.requests.get(3).header("Authorization"));
            assertEquals("original=1", wire.requests.get(3).header("Cookie"));
            assertEquals(1, blocked.get());
            assertEquals(2, cookies.lookups.get());
        }
    }

    @Test public void acceptedOriginalResponseCookiesAddScopedAuthorityBeforeNextWire() throws Exception {
        final var cookies = new Cookies();
        cookies.eligible = "original=1; destination=secret";
        final var used = new AtomicInteger();
        try (final var wire = new Wire(false, request -> request.target.contains("/start")
                ? reply(302, "/end").header("Set-Cookie", "issued=2; Path=/")
                    .header("Set-Cookie", "rejected=3; Path=/")
                : reply(200, null))) {
            cookies.rejectName = "rejected";
            final var original = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                    .header("Cookie", "original=1").build();
            try (final var response = RedirectCookieUtils.createCall(client(new ArrayList<>()), original,
                    true, () -> { }, used::incrementAndGet, ignored -> { }, () -> { }, cookies).execute()) {
                assertEquals(200, response.code());
            }
            assertEquals(2, cookies.stored.size());
            assertEquals("original=1; issued=2", wire.requests.get(1).header("Cookie"));
            assertEquals(1, used.get());
        }
    }

    @Test public void embeddedOrCrossOriginResponseCookiesNeverReachStorage() throws Exception {
        for (final boolean topLevel : new boolean[]{false, true}) {
            final var cookies = new Cookies();
            try (final var wire = new Wire(false, request -> request.target.contains("/start")
                    ? reply(302, "http://b.purl.invalid:" + request.header("Host").split(":")[1] + "/end")
                    : reply(200, null).header("Set-Cookie", "destination=secret; Path=/"))) {
                try (final var response = call(client(new ArrayList<>()), request(wire.url("a.purl.invalid", "/start")),
                        topLevel, ignored -> { }, () -> { }, cookies).execute()) {
                    assertEquals(200, response.code());
                }
                assertTrue(cookies.stored.isEmpty());
            }
        }
    }

    @Test public void cookieStorageFailureClosesIntermediateAndNeverConnectsDestination() throws Exception {
        final var cookies = new Cookies();
        cookies.fail = true;
        final var closes = new AtomicInteger();
        try (final var end = new Wire(false, request -> reply(200, null));
             final var first = new Wire(false, request -> reply(302, end.url("b.purl.invalid", "/end"))
                     .header("Set-Cookie", "issued=2; Path=/"))) {
            final var dns = new ArrayList<String>();
            final var call = call(trackClose(client(dns), closes), request(first.url("a.purl.invalid", "/start")),
                    true, ignored -> { }, () -> { }, cookies);
            expectIo(call, "Storage unavailable");
            assertEquals(1, closes.get());
            assertEquals(List.of("a.purl.invalid"), dns);
            assertEquals(0, end.connections.get());
            assertEquals(1, first.requests.size());
        }
    }

    @Test public void twentyRedirectBoundClosesAllBodiesAndKeepsCompleteMetadataHistory() throws Exception {
        for (final int redirects : new int[]{3, 20, 21}) {
            final var closes = new AtomicInteger();
            try (final var wire = new Wire(false, request -> {
                final int hop = Integer.parseInt(request.target.substring(1));
                return hop < redirects ? reply(302, "/" + (hop + 1)) : reply(200, null);
            })) {
                final var call = call(trackClose(client(new ArrayList<>()), closes),
                        request(wire.url("a.purl.invalid", "/0")), false, ignored -> { }, () -> { }, new Cookies());
                if (redirects > 20) {
                    expectProtocol(call);
                    assertEquals(21, wire.requests.size());
                    assertEquals(21, closes.get());
                } else {
                    try (final var response = call.execute()) {
                        assertEquals(200, response.code());
                        assertEquals(redirects, closes.get());
                        int count = 0;
                        for (var prior = response.priorResponse(); prior != null; prior = prior.priorResponse()) {
                            assertEquals(302, prior.code());
                            assertEquals("/" + (redirects - ++count), prior.request().url().encodedPath());
                            try { prior.body().source(); fail("History must not retain a live stream"); }
                            catch (IllegalStateException expected) { }
                        }
                        assertEquals(redirects, count);
                    }
                    assertEquals(redirects + 1, closes.get());
                }
            }
        }
    }

    @Test public void implicitResponseRetriesFailOnceWithoutReplayingBodyOrExtraDns() throws Exception {
        for (final var retry : new String[]{"0", "000", "2147483648", "9".repeat(100)}) {
            for (final int code : new int[]{421, 503}) {
                try (final var wire = new Wire(false, request -> reply(code, null).header("Retry-After", retry))) {
                    final var dns = new ArrayList<String>();
                    final var original = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                            .post(RequestBody.create(null, BODY)).build();
                    expectProtocol(call(client(dns), original, false, ignored -> { }, () -> { }, new Cookies()));
                    assertEquals(List.of("a.purl.invalid"), dns);
                    assertEquals(1, wire.connections.get());
                    assertEquals(1, wire.requests.size());
                    assertArrayEquals(BODY, wire.requests.get(0).body);
                }
            }
        }
        for (final String retry : new String[]{null, "1", "2147483647", "unknown", "999x"}) {
            try (final var wire = new Wire(false, request -> {
                final var reply = reply(503, null);
                return retry == null ? reply : reply.header("Retry-After", retry);
            })) {
                try (final var response = call(client(new ArrayList<>()), request(wire.url("a.purl.invalid", "/start")),
                        false, ignored -> { }, () -> { }, new Cookies()).execute()) {
                    assertEquals(503, response.code());
                    assertEquals(retry, response.header("Retry-After"));
                }
                assertEquals(1, wire.requests.size());
            }
        }
    }

    @Test public void selectedHttpProxyIsRetainedWithoutDestinationDnsAndTransportResourcesAreShared() throws Exception {
        try (final var proxy = new Wire(false, request -> request.target.contains("/start")
                ? reply(302, "http://b.purl.invalid/end") : reply(200, null))) {
            final var base = client(new ArrayList<>());
            final var selected = base.newBuilder()
                    .proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", proxy.port())))
                    .dns(host -> { throw new AssertionError("Proxy must carry destination names"); })
                    .addInterceptor(chain -> {
                        assertSame(base.connectionPool(), chain.getConnectionPool());
                        assertSame(base.socketFactory(), chain.getSocketFactory());
                        assertSame(base.hostnameVerifier(), chain.getHostnameVerifier());
                        assertSame(base.certificatePinner(), chain.getCertificatePinner());
                        assertEquals(Proxy.Type.HTTP, chain.getProxy().type());
                        return chain.proceed(chain.request());
                    }).build();
            try (final var response = call(selected, request("http://a.purl.invalid/start"), false,
                    ignored -> { }, () -> { }, new Cookies()).execute()) {
                assertEquals(200, response.code());
            }
            assertEquals(2, proxy.requests.size());
            assertEquals("http://a.purl.invalid/start", proxy.requests.get(0).target);
            assertEquals("http://b.purl.invalid/end", proxy.requests.get(1).target);
        }
    }

    @Test public void realHttpsRedirectPreservesOrdinaryTrustAndHostnameValidation() throws Exception {
        try (final var wire = new Wire(true, request -> request.target.contains("/start")
                ? reply(307, "/end") : reply(200, null))) {
            final var dns = new ArrayList<String>();
            final var selected = trusted(client(dns));
            try (final var response = call(selected, request(wire.url("a.purl.invalid", "/start")),
                    false, ignored -> { }, () -> { }, new Cookies()).execute()) {
                assertEquals(200, response.code());
                assertNotNull(response.handshake());
                assertEquals("final", response.body().string());
            }
            assertEquals(2, wire.requests.size());
        }
        for (final boolean wrongName : new boolean[]{false, true}) {
            try (final var wire = new Wire(true, request -> reply(200, null))) {
                wire.allowTlsRejection = true;
                final var selected = wrongName ? trusted(client(new ArrayList<>())) : client(new ArrayList<>());
                final var call = call(selected, request(wire.url(wrongName ? "wrong.purl.invalid" : "a.purl.invalid", "/start")),
                        false, ignored -> { }, () -> { }, new Cookies());
                expectIo(call, null);
                assertEquals(1, wire.connections.get());
                assertTrue("Invalid TLS must send no HTTP request", wire.requests.isEmpty());
            }
        }
    }

    @Test public void admittedManualRedirectsKeepEngineDisabledAndCheckEveryHop() throws Exception {
        try (final var wire = new Wire(false, request -> request.target.contains("/start")
                ? reply(302, "/end") : reply(200, null))) {
            final var admitted = new ArrayList<String>();
            final var selected = client(new ArrayList<>()).newBuilder().followRedirects(false).followSslRedirects(false).build();
            try (final var response = RedirectCookieUtils.createCall(selected,
                    request(wire.url("a.purl.invalid", "/start")), false, () -> { }, () -> { },
                    hop -> admitted.add(hop.url().encodedPath()), () -> { }, new Cookies(),
                    RedirectCookieUtils.RedirectPolicy.ADMITTED_HTTP_HTTPS).execute()) {
                assertEquals(200, response.code()); assertEquals("/end", response.request().url().encodedPath());
                assertEquals("final", response.body().string());
            }
            assertEquals(List.of("/start", "/end"), admitted);
            assertEquals(2, wire.requests.size());
            assertFalse(selected.followRedirects()); assertFalse(selected.followSslRedirects());
        }
    }

    @Test public void admittedManualRedirectRefusalPrecedesSecondDestinationDnsAndWire() throws Exception {
        try (final var forbidden = new Wire(false, request -> reply(200, null));
             final var first = new Wire(false, request -> reply(302, forbidden.url("blocked.i2p", "/end")))) {
            final var dns = new ArrayList<String>();
            final var selected = client(dns).newBuilder().followRedirects(false).followSslRedirects(false).build();
            final var attempted = new ArrayList<String>();
            final var call = RedirectCookieUtils.createCall(selected, request(first.url("a.purl.invalid", "/start")),
                    false, () -> { }, () -> { }, hop -> {
                        attempted.add(hop.url().host());
                        if (hop.url().host().equals("blocked.i2p")) throw new IOException("Wrong network");
                    }, () -> { }, new Cookies(), RedirectCookieUtils.RedirectPolicy.ADMITTED_HTTP_HTTPS);
            expectIo(call, "Wrong network");
            assertEquals(List.of("a.purl.invalid", "blocked.i2p"), attempted);
            assertEquals(List.of("a.purl.invalid"), dns);
            assertEquals(1, first.requests.size()); assertEquals(0, forbidden.connections.get());
            assertTrue(forbidden.requests.isEmpty());
        }
    }

    @Test public void nymRejectsEmptyUserInfoBeforeCanonicalRedirectAdmission() throws Exception {
        for (final var authority : List.of("@b.example.org", ":@b.example.org")) {
            final var target = "https://" + authority + "/end";
            assertFalse(NymDestinationPolicy.permitsUrl(target));
            assertTrue(NymDestinationPolicy.permitsUrl(HttpUrl.get(target).toString()));
            try (final var first = new Wire(true, request -> reply(302, target))) {
                final var dns = new ArrayList<String>();
                final var selected = trusted(client(dns)).newBuilder().followRedirects(false).build();
                final var admitted = new ArrayList<String>();
                final var call = RedirectCookieUtils.createCall(selected,
                        request(first.url("a.purl.invalid", "/start")), false, () -> { }, () -> { },
                        hop -> {
                            admitted.add(hop.url().host());
                            if (admitted.size() > 1) throw new IOException("Unexpected second admission");
                        }, () -> { }, new Cookies(), RedirectCookieUtils.RedirectPolicy.ADMITTED_NYM_HTTPS);
                expectIo(call, "Ambiguous redirect destination refused");
                assertEquals(List.of("a.purl.invalid"), admitted);
                assertEquals(List.of("a.purl.invalid"), dns);
                assertEquals(1, first.requests.size());
            }
        }
    }

    @Test public void disabledRedirectsUnsupportedLocationAndOneShotBodyRemainFinal() throws Exception {
        for (final int mode : new int[]{0, 1, 2}) {
            try (final var wire = new Wire(false, request -> reply(307, mode == 1 ? "ftp://unsupported.invalid/end" : "/end"))) {
                final var selected = client(new ArrayList<>()).newBuilder().followRedirects(mode != 0).build();
                final var body = new RequestBody() {
                    @Override public MediaType contentType() { return null; }
                    @Override public long contentLength() { return BODY.length; }
                    @Override public boolean isOneShot() { return true; }
                    @Override public void writeTo(final okio.BufferedSink sink) throws IOException { sink.write(BODY); }
                };
                final var original = request(wire.url("a.purl.invalid", "/start")).newBuilder()
                        .post(mode == 2 ? body : RequestBody.create(null, BODY)).build();
                try (final var response = call(selected, original, false, ignored -> { }, () -> { }, new Cookies()).execute()) {
                    assertEquals(307, response.code());
                }
                assertEquals(1, wire.requests.size());
            }
        }
    }

    private static Call call(final OkHttpClient client, final Request request, final boolean topLevel,
                             final RedirectCookieUtils.Admission admission, final RedirectCookieUtils.HopGuard guard,
                             final Cookies cookies) {
        return RedirectCookieUtils.createCall(client, request, topLevel, () -> { }, () -> { }, admission, guard, cookies);
    }
    private static Request request(final String url) { return new Request.Builder().url(url).build(); }
    private static OkHttpClient client(final List<String> dns) {
        return new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
                .connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS).dns(host -> {
                    dns.add(host);
                    return List.of(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
                }).build();
    }
    private static void expectIo(final Call call, final String message) throws Exception {
        try (final var response = call.execute()) { fail("Expected terminal refusal"); }
        catch (IOException expected) { if (message != null) assertEquals(message, expected.getMessage()); }
    }
    private static void expectProtocol(final Call call) throws Exception {
        expectProtocol(call, "protocol refusal");
    }
    private static void expectProtocol(final Call call, final String caseName) throws Exception {
        try (final var response = call.execute()) {
            fail(caseName + ": expected terminal protocol refusal, received HTTP " + response.code()
                    + " at " + response.request().url());
        } catch (ProtocolException expected) { }
    }
    private static OkHttpClient trackClose(final OkHttpClient client, final AtomicInteger closes) {
        return client.newBuilder().addNetworkInterceptor(chain -> {
            final var response = chain.proceed(chain.request());
            final var body = response.body();
            final var closed = new AtomicBoolean();
            final var source = Okio.buffer(new ForwardingSource(body.source()) {
                @Override public void close() throws IOException {
                    if (closed.compareAndSet(false, true)) closes.incrementAndGet();
                    super.close();
                }
            });
            return response.newBuilder().body(new ResponseBody() {
                @Override public MediaType contentType() { return body.contentType(); }
                @Override public long contentLength() { return body.contentLength(); }
                @Override public BufferedSource source() { return source; }
            }).build();
        }).build();
    }
    private static final class Cookies implements RedirectCookieUtils.CookieAccess {
        String eligible = "", rejectName;
        boolean fail;
        final AtomicInteger lookups = new AtomicInteger();
        final List<String> stored = new ArrayList<>();
        @Override public String get(final String url) { lookups.incrementAndGet(); return eligible; }
        @Override public boolean store(final String url, final String header, final long deadline) throws IOException {
            if (fail) throw new IOException("Storage unavailable");
            assertTrue(deadline > System.nanoTime());
            stored.add(header);
            final var cookie = Cookie.parse(okhttp3.HttpUrl.get(url), header);
            if (cookie.name().equals(rejectName)) return false;
            eligible += (eligible.isEmpty() ? "" : "; ") + header.split(";", 2)[0];
            return true;
        }
    }
    private static Reply reply(final int code, final String location) {
        final var reply = new Reply(code);
        return location == null ? reply : reply.header("Location", location);
    }
    private static final class Reply {
        final int code;
        final List<String> headers = new ArrayList<>();
        Reply(final int code) { this.code = code; }
        Reply header(final String name, final String value) { headers.add(name + ": " + value); return this; }
    }
    private static final class Seen {
        String method, target;
        byte[] body;
        final Map<String, String> headers = new LinkedHashMap<>();
        String header(final String name) { return headers.get(name.toLowerCase(Locale.ROOT)); }
    }
    private static final class Wire implements AutoCloseable {
        final ServerSocket server;
        final AtomicInteger connections = new AtomicInteger();
        final List<Seen> requests = Collections.synchronizedList(new ArrayList<>());
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final boolean tls;
        volatile boolean closed, allowTlsRejection;
        volatile Socket active;
        Wire(final boolean tls, final Function<Seen, Reply> replies) throws Exception {
            this.tls = tls;
            server = tls ? serverTls().getServerSocketFactory().createServerSocket() : new ServerSocket();
            server.bind(new InetSocketAddress("127.0.0.1", 0));
            worker.submit(() -> {
                while (!closed) {
                    try (final var socket = server.accept()) {
                        active = socket;
                        connections.incrementAndGet();
                        socket.setSoTimeout(2000);
                        final var in = socket.getInputStream();
                        final var start = line(in);
                        if (start == null) continue;
                        final var seen = new Seen();
                        final var parts = start.split(" ", 3);
                        seen.method = parts[0]; seen.target = parts[1];
                        String header;
                        while ((header = line(in)) != null && !header.isEmpty()) {
                            final int colon = header.indexOf(':');
                            if (colon < 1) throw new IOException("Malformed owned fixture header");
                            seen.headers.put(header.substring(0, colon).toLowerCase(Locale.ROOT), header.substring(colon + 1).trim());
                        }
                        final int length = seen.header("Content-Length") == null ? 0 : Integer.parseInt(seen.header("Content-Length"));
                        if (length > 65536) throw new IOException("Fixture body bound exceeded");
                        seen.body = in.readNBytes(length);
                        if (seen.body.length != length) throw new IOException("Incomplete fixture body");
                        requests.add(seen);
                        final var reply = replies.apply(seen);
                        final var out = socket.getOutputStream();
                        final var text = new StringBuilder("HTTP/1.1 ").append(reply.code).append(" Fixture\r\n")
                                .append("Connection: close\r\nContent-Length: 5\r\n");
                        for (final var value : reply.headers) text.append(value).append("\r\n");
                        text.append("\r\n");
                        out.write(text.toString().getBytes(StandardCharsets.UTF_8));
                        if (!seen.method.equals("HEAD")) out.write("final".getBytes(StandardCharsets.US_ASCII));
                        out.flush();
                    } catch (Throwable error) {
                        // Invalid trust/name negatives deliberately abort during TLS.
                        final boolean rejectedTls = allowTlsRejection && tls && requests.isEmpty()
                                && (error instanceof javax.net.ssl.SSLException
                                    || error instanceof java.net.SocketException);
                        if (!closed && !rejectedTls) failure.compareAndSet(null, error);
                    } finally { active = null; }
                }
            });
        }
        int port() { return server.getLocalPort(); }
        String url(final String host, final String path) { return (tls ? "https://" : "http://") + host + ":" + port() + path; }
        @Override public void close() throws Exception {
            closed = true;
            server.close();
            final var socket = active;
            if (socket != null) socket.close();
            worker.shutdownNow();
            assertTrue("Fixture worker retired", worker.awaitTermination(3, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Owned wire fixture failed", failure.get());
        }
    }
    private static String line(final java.io.InputStream in) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        int previous = -1;
        while (bytes.size() < 16384) {
            final int value = in.read();
            if (value == -1) return bytes.size() == 0 ? null : bytes.toString(StandardCharsets.ISO_8859_1);
            bytes.write(value);
            if (previous == '\r' && value == '\n') {
                final var result = bytes.toByteArray();
                return new String(result, 0, result.length - 2, StandardCharsets.ISO_8859_1);
            }
            previous = value;
        }
        throw new IOException("Fixture header bound exceeded");
    }
    private static X509Certificate certificate() throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new java.io.ByteArrayInputStream(Base64.getDecoder().decode(CERTIFICATE)));
    }
    private static SSLContext serverTls() throws Exception {
        final var store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null);
        final var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(PRIVATE_KEY)));
        store.setKeyEntry("owned-synthetic-fixture", key, new char[0], new java.security.cert.Certificate[]{certificate()});
        final var managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(store, new char[0]);
        final var context = SSLContext.getInstance("TLS");
        context.init(managers.getKeyManagers(), null, null);
        return context;
    }
    private static OkHttpClient trusted(final OkHttpClient client) throws Exception {
        final var store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null); store.setCertificateEntry("owned-synthetic-fixture", certificate());
        final var managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        managers.init(store);
        final var context = SSLContext.getInstance("TLS");
        context.init(null, managers.getTrustManagers(), null);
        return client.newBuilder().sslSocketFactory(context.getSocketFactory(), (X509TrustManager) managers.getTrustManagers()[0]).build();
    }
    // Public synthetic fixture key only. It authorizes no real service or release.
    private static final String CERTIFICATE = "MIIDUzCCAjugAwIBAgIUH6uJMIwFid8CAvW3nUOYouIVZuQwDQYJKoZIhvcNAQELBQAwGTEXMBUGA1UEAwwOYS5wdXJsLmludmFsaWQwIBcNMjYxMDA4MjE0ODMxWhgPMjEyNjA5MTQyMTQ4MzFaMBkxFzAVBgNVBAMMDmEucHVybC5pbnZhbGlkMIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA1LJKloqPwDucgm3g1yeA729OnupnwzyR6cnnuNMgwXlO7Bs0jYD047VMFodMuRofaYIc3igA67Mf9+Z9F7XCF9F/2c6zVD/90U9X8wvJen/HqenvXzQV8Sl71RDg/Z/tAF5sYn4uRvQpgx0mndL1/bjGzPq4aABeJoNer4IB+oJZ7dSjmKRV85pythjXMtohnasmQqEacsX57D/ueZxifueqTkKUoI20G+KaUD0TJAFiLIetrUTtGBa4nAzLwKfIUupcJlavSAH2khherahKkMzOCuUWNJKNx6L36LZBM3AahbpsA8N+hxT6viKo9GZWtq18pmemLZz8pf8SGhEZPwIDAQABo4GQMIGNMB0GA1UdDgQWBBTvkdZ1YbUzA/lyPUx2yWLUuCHSNzAfBgNVHSMEGDAWgBTvkdZ1YbUzA/lyPUx2yWLUuCHSNzAPBgNVHRMBAf8EBTADAQH/MDoGA1UdEQQzMDGCDmEucHVybC5pbnZhbGlkgg5iLnB1cmwuaW52YWxpZIIJbG9jYWxob3N0hwR/AAABMA0GCSqGSIb3DQEBCwUAA4IBAQBtVIIE7qD9fdb6io1TaLGo4+Mf/IK45yv9o645wPHzIfa0fiIACBQFarh9YNuGYm8RKwcDuUaAIf2ndbAT/1ffrj1g6vUzmy8ypxCI7ym5plVD/i06sYVeEVkaRC+cii5jt8NHaHbDByK6/U/GwxmUIZaDdGkVB2VVjMBdRlz2ggLPRVtVMWNhb3UvsoKEX26F9fB1fjdUIxbNKbxU//dDplUYwzNgoC3WknIhwO8kyrgOLTDYCA6z9TJCKaB56SZEvznObjDqpNTT5eMz6QIetOpeyspkt9N8Wxd8QicHcQ2ZTTES7Nc1LhQ7Y22MVQhk82+II0Y95HruN/gDYFCz";
    private static final String PRIVATE_KEY = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQDUskqWio/AO5yCbeDXJ4Dvb06e6mfDPJHpyee40yDBeU7sGzSNgPTjtUwWh0y5Gh9pghzeKADrsx/35n0XtcIX0X/ZzrNUP/3RT1fzC8l6f8ep6e9fNBXxKXvVEOD9n+0AXmxifi5G9CmDHSad0vX9uMbM+rhoAF4mg16vggH6glnt1KOYpFXzmnK2GNcy2iGdqyZCoRpyxfnsP+55nGJ+56pOQpSgjbQb4ppQPRMkAWIsh62tRO0YFricDMvAp8hS6lwmVq9IAfaSGF6tqEqQzM4K5RY0ko3HovfotkEzcBqFumwDw36HFPq+Iqj0Zla2rXymZ6YtnPyl/xIaERk/AgMBAAECggEARsWOYPn46/dJ0/JYqm6IDeNk7ybC4OkyCe73Lf3+O7IwCwrgWScsFOp5x1M8uaiSBCrZjSgValffTr7AJ9gAHanFV0VaUTG7tF4ovwPQhfSnjId88RolJOnvPM2Rd4KzuvgwKzOeFVjfyTM1arVLyaEmcQUJv/1DVqBGrLJfEymZwrTT9vlaNMnsW9Xt2JuzrQ3pSJiBbepn0O/L8+i30w7hmYIvQGow7yMJlpl6f9ueYDtsVLM60GDY/WCVpXst6nBBWCUUWC0PJIetAr/GyPyIOPKGwEK1peipmVs6TNpdol57izdGOAjsNi76QIQojz2bK4tKQBpOB5WsJmCRcQKBgQD49gxT6hdRnJIAAYt489KmX8dqzVdCnANCaFNx2ystVCbWMsUydeVQnDh5Kay5hzTlG7C/HNPqxDhw3NsbFw9rHO8BWOvAD02lCUQeGh4V73MlLlnl3tm9zD/zz+8ckcSEPThCXEH7myDSbQxmaO93dUnPsBUp+opcgEP3e0h2UQKBgQDatcOAetoJ2Z38UGXtQH8BSB6gPuI3mxQNVXN/5FB+FBrnoDPs9QUmqn808SjYtqFjwEReLV09SeA/icipS4uWNJCyapawKj4Gvwb2B9dFGQ4u4xjsvZm0GVe3blUYwwbE0Prq3laCjFs6e4kCdVGQDKWtRAJ1ZcyLW5oDW4xijwKBgQDTWW3VvyDUs6puPuF8aOEnRKAyVugBMBjEQ3Szb3AUJyBhLvChidyGtlhq46oyRkntRbiiRYLSBoozpgqL0OPR9toftrFMdrFfraIaO+nWjVSe995xeuI2cjLIdHl1M3o1GROtokyRoHwYp2Kjfens67Ehk0YkQQE8zdblPc+iQQKBgB43CkFPt5uwwtC+0rYKOQGWUxTUWzBPbl/BNGmwwyYH5Qem7EWKPCHxYA2SW5BE+trrDwbrwXvcHuzoPh6VXz1rGapsa1D/JP6NmYqX3refFISJv0HFl9x3u9SNm5gGKYM7U87q1IzIkznrIyyBxLjf5muff690VuPRzd804JolAoGADC6gvpczUcz5cDiNdJyQx9IlaPf0BuJQPMy2I2kBqVMngynSrmSUbrFk9kXjMrn0TA1ytAPx74qhXhHbvhQN8o3Ul/B7rBgnl6l48jxpkeznTo3VaDo7FCTL2MEx9MzZrc3HlU5aH/r4MiBNWY3CCSNjVdwJJsq1fmTt+e6dJko=";
}
