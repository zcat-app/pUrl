package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.ui.web.NativeRouteBroker;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import org.junit.Test;
import org.xbill.DNS.AAAARecord;
import org.xbill.DNS.ARecord;
import org.xbill.DNS.CNAMERecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import static org.junit.Assert.*;

/** The owned SDK fixture carries actual named TLS and DoH over numeric SOCKS. */
public class NymDohResolverTest {
    private static final byte[] LOOPBACK = {127, 0, 0, 1};
    private static final byte[] BOOTSTRAP = {11, 0, 0, 82};
    private static final byte[] ADDRESS = {11, 0, 0, 83};
    private static final Name SITE = Name.fromConstantString("site.purl-fixture.org.");
    private static final String RESOLVER = "resolver.example";
    private static final byte[] TLS_OPENING = {22, 3, 1, 0, 1, 1};
    private static final byte[] SOCKS_OK = {5, 0, 0, 1, 0, 0, 0, 0, 0, 0};

    @Test public void opensPublicDestinationOnlyAfterBothNamedTlsDnsRepliesAndLoad() throws Exception {
        verify(Scenario.POSITIVE);
    }

    @Test public void refusesResolverCertificateForADifferentNameBeforeSendingDns() throws Exception {
        verify(Scenario.WRONG_CERTIFICATE);
    }

    @Test public void refusesPublicAWhenAaaaFailedOrReturnsANonpublicAddress() throws Exception {
        verify(Scenario.FAILED_FAMILY);
        verify(Scenario.MIXED);
    }

    @Test public void refusesLocalAliasWithOrWithoutItsAddressInTheSameReply() throws Exception {
        verify(Scenario.LOCAL_ALIAS_ONLY);
        verify(Scenario.LOCAL_ALIAS_WITH_ADDRESS);
    }

    @Test public void resolver503CannotReplayTheDnsPostOrAdmitTheDestination() throws Exception {
        verify(Scenario.RETRY_AFTER_ZERO);
    }

    @Test public void theCallDeadlineClosesAnIncompleteTlsResponseAfterItsHeadersArrive() throws Exception {
        final var cert = new HeldCertificate.Builder()
                .addSubjectAlternativeName(RESOLVER).addSubjectAlternativeName("site.purl-fixture.org").build();
        final var fixtureTls = new HandshakeCertificates.Builder().heldCertificate(cert).build();
        final var appTrust = new HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate()).build();
        final var resolver = new NymDohResolver(HttpUrl.get("https://" + RESOLVER + "/dns-query"),
                new OkHttpClient.Builder().sslSocketFactory(appTrust.sslSocketFactory(), appTrust.trustManager()));
        try (var sdk = new ServerSocket(0, 1, InetAddress.getByAddress(LOOPBACK));
             var broker = NativeRouteBroker.nymManaged(() -> true, () -> true,
                     (InetSocketAddress) sdk.getLocalSocketAddress(), BOOTSTRAP, resolver, () -> { })) {
            sdk.setSoTimeout(4000);
            final var exchange = new FutureTask<Void>(() -> {
                serveDns(sdk, fixtureTls, Scenario.POSITIVE, RESOLVER, "/dns-query", BOOTSTRAP);
                try (var destination = sdk.accept()) {
                    expectConnect(destination, ADDRESS);
                    try (var tls = (SSLSocket) fixtureTls.sslSocketFactory()
                            .createSocket(destination, "site.purl-fixture.org", 443, true)) {
                        tls.setUseClientMode(false);
                        tls.setSoTimeout(6000);
                        final var input = tls.getInputStream();
                        assertEquals("GET / HTTP/1.1", line(input));
                        while (!line(input).isEmpty()) { /* Consume the fixture request's headers. */ }
                        final var output = tls.getOutputStream();
                        output.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\n*".getBytes(StandardCharsets.US_ASCII));
                        output.flush();
                        try { assertEquals(-1, input.read()); }
                        catch (SSLException | SocketException closed) { /* Abrupt cancellation is also valid. */ }
                    }
                }
                return null;
            });
            final var fixtureThread = new Thread(exchange, "p063-response-deadline-fixture");
            fixtureThread.setDaemon(true);
            fixtureThread.start();

            final var client = NymHttpClient.create(broker.endpoint(), () -> true).newBuilder()
                    .sslSocketFactory(appTrust.sslSocketFactory(), appTrust.trustManager()).build();
            assertEquals(NativeRouteBroker.NYM_CONNECTION_LIFETIME_MS, client.callTimeoutMillis());
            final var call = client.newCall(new Request.Builder().url("https://site.purl-fixture.org/").build());
            call.timeout().timeout(3, TimeUnit.SECONDS); // Shorten only this fixture's deadline.
            try (var response = call.execute()) {
                assertEquals(200, response.code());
                final var body = response.body().byteStream();
                assertEquals('*', body.read());
                assertThrows(IOException.class, body::read);
                assertTrue(call.isCanceled());
            }
            exchange.get(8, TimeUnit.SECONDS);
            broker.close();
            assertTrue(broker.awaitStopped(2000));
        }
    }

    private enum Scenario {
        POSITIVE, WRONG_CERTIFICATE, FAILED_FAMILY, MIXED, RETRY_AFTER_ZERO,
        LOCAL_ALIAS_ONLY, LOCAL_ALIAS_WITH_ADDRESS
    }

    @Test public void additionalPresetsAuthenticateAndRefuseWrongNamesAndMixedAnswersOffline() throws Exception {
        for (var mode : new NymRequesterPolicy.Resolver[]{
                NymRequesterPolicy.Resolver.CLOUDFLARE_STANDARD, NymRequesterPolicy.Resolver.GOOGLE_PUBLIC}) {
            for (var scenario : new Scenario[]{Scenario.POSITIVE, Scenario.WRONG_CERTIFICATE,
                    Scenario.FAILED_FAMILY, Scenario.MIXED}) {
                verify(scenario, mode.endpoint, mode.bootstrap());
            }
        }
    }

    @Test public void customEndpointsUseExactNamedPathAndBothNumericFamiliesOffline() throws Exception {
        for (var numeric : new String[]{"11.0.0.82", "2600::52"}) {
            var custom = NymCustomDns.parse("https://resolver.purl-fixture.org/synthetic/doh", numeric);
            assertNotNull(custom);
            for (var scenario : new Scenario[]{Scenario.POSITIVE, Scenario.WRONG_CERTIFICATE, Scenario.MIXED}) {
                verify(scenario, custom.endpoint(), custom.bootstrap());
            }
        }
    }

    private static void verify(Scenario scenario) throws Exception {
        verify(scenario, HttpUrl.get("https://" + RESOLVER + "/dns-query"), BOOTSTRAP);
    }

    private static void verify(Scenario scenario, HttpUrl endpoint, byte[] bootstrap) throws Exception {
        final var cert = new HeldCertificate.Builder().addSubjectAlternativeName(
                scenario == Scenario.WRONG_CERTIFICATE ? "other.example" : endpoint.host()).build();
        final var fixtureTls = new HandshakeCertificates.Builder().heldCertificate(cert).build();
        final var appTrust = new HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate()).build();
        final var resolver = new NymDohResolver(endpoint,
                new OkHttpClient.Builder().sslSocketFactory(appTrust.sslSocketFactory(), appTrust.trustManager()));
        final var loadArmed = new AtomicBoolean();
        try (var sdk = new ServerSocket(0, 1, InetAddress.getByAddress(LOOPBACK));
             var broker = NativeRouteBroker.nymManaged(() -> true, loadArmed::get,
                     (InetSocketAddress) sdk.getLocalSocketAddress(), bootstrap, resolver, () -> { })) {
            sdk.setSoTimeout(2000);
            try (var beforeLoad = brokerClient(broker)) {
                assertEquals(-1, beforeLoad.getInputStream().read());
            }
            sdk.setSoTimeout(100);
            assertThrows(SocketTimeoutException.class, sdk::accept);
            sdk.setSoTimeout(2000);

            final var exchange = new FutureTask<Void>(() -> {
                serveDns(sdk, fixtureTls, scenario, endpoint.host(), endpoint.encodedPath(), bootstrap);
                if (scenario == Scenario.POSITIVE) {
                    try (var destination = sdk.accept()) {
                        expectConnect(destination, ADDRESS);
                        assertArrayEquals(TLS_OPENING, read(destination.getInputStream(), TLS_OPENING.length));
                        destination.getOutputStream().write(42);
                    }
                } else {
                    sdk.setSoTimeout(150);
                    assertThrows(SocketTimeoutException.class, () -> {
                        try (var unexpected = sdk.accept()) {
                            fail("Refused DNS result opened a second SOCKS connection");
                        }
                    });
                }
                return null;
            });
            final var fixtureThread = new Thread(exchange, "p063-doh-fixture");
            fixtureThread.setDaemon(true);
            fixtureThread.start();
            loadArmed.set(true);
            try (var client = brokerClient(broker)) {
                client.getOutputStream().write(new byte[]{5, 1, 0});
                assertArrayEquals(new byte[]{5, 0}, read(client.getInputStream(), 2));
                final byte[] name = "site.purl-fixture.org".getBytes(StandardCharsets.US_ASCII);
                client.getOutputStream().write(new byte[]{5, 1, 0, 3, (byte) name.length});
                client.getOutputStream().write(name);
                client.getOutputStream().write(new byte[]{1, (byte) 187});
                if (scenario == Scenario.POSITIVE) {
                    assertArrayEquals(new byte[]{5, 0, 0, 1, 127, 0, 0, 1, 0, 0},
                            read(client.getInputStream(), SOCKS_OK.length));
                    client.getOutputStream().write(TLS_OPENING);
                    assertEquals(42, client.getInputStream().read());
                } else {
                    assertEquals(-1, client.getInputStream().read());
                }
            }
            exchange.get(5, TimeUnit.SECONDS);
            broker.close();
            assertTrue(broker.awaitStopped(2000));
        }
    }

    private static void serveDns(ServerSocket listener, HandshakeCertificates fixtureTls, Scenario scenario,
                                 String host, String path, byte[] bootstrap)
            throws Exception {
        try (var socket = listener.accept()) {
            expectConnect(socket, bootstrap);
            try (var tls = (SSLSocket) fixtureTls.sslSocketFactory().createSocket(socket, host, 443, true)) {
                tls.setUseClientMode(false);
                tls.setSoTimeout(2000);
                if (scenario == Scenario.WRONG_CERTIFICATE) {
                    try {
                        assertEquals(-1, tls.getInputStream().read());
                    } catch (SSLException rejected) {
                        // Hostname refusal can arrive as an alert or an EOF without any HTTP request.
                    }
                    return;
                }
                final var input = new PushbackInputStream(tls.getInputStream());
                for (int type : new int[]{Type.A, Type.AAAA}) {
                    final var query = readDnsQuery(input, host, path);
                    assertEquals(SITE, query.getQuestion().getName());
                    assertEquals(type, query.getQuestion().getType());
                    final var response = NymDnsMessageTest.response(query);
                    if (type == Type.A) {
                        response.addRecord(new ARecord(SITE, DClass.IN, 60, InetAddress.getByAddress(ADDRESS)), Section.ANSWER);
                    } else {
                        final byte[] ipv6 = new byte[16];
                        ipv6[0] = scenario == Scenario.MIXED ? (byte) 0xfc : 0x26;
                        ipv6[15] = scenario == Scenario.MIXED ? 1 : (byte) 0x83;
                        final boolean localAlias = scenario == Scenario.LOCAL_ALIAS_ONLY
                                || scenario == Scenario.LOCAL_ALIAS_WITH_ADDRESS;
                        final var target = localAlias ? Name.fromConstantString("alias.local.") : SITE;
                        if (localAlias) response.addRecord(new CNAMERecord(SITE, DClass.IN, 60, target), Section.ANSWER);
                        if (scenario != Scenario.LOCAL_ALIAS_ONLY) {
                            response.addRecord(new AAAARecord(target, DClass.IN, 60, ipv6), Section.ANSWER);
                        }
                    }
                    final boolean failedFamily = type == Type.AAAA
                            && (scenario == Scenario.FAILED_FAMILY || scenario == Scenario.RETRY_AFTER_ZERO);
                    final var status = failedFamily ? "503 Unavailable" : "200 OK";
                    final var retry = failedFamily && scenario == Scenario.RETRY_AFTER_ZERO ? "Retry-After: 0\r\n" : "";
                    final byte[] body = response.toWire();
                    final var headers = "HTTP/1.1 " + status + "\r\nContent-Type: application/dns-message\r\n"
                            + "Content-Length: " + body.length + "\r\n" + retry + "\r\n";
                    tls.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
                    tls.getOutputStream().write(body);
                    tls.getOutputStream().flush();
                }
                final int next = input.read();
                if (next != -1) {
                    input.unread(next);
                    final var extra = readDnsQuery(input, host, path).getQuestion();
                    fail("Resolver socket did not close and received another "
                            + Type.string(extra.getType()) + " query for " + extra.getName());
                }
            }
        }
    }

    private static Message readDnsQuery(InputStream input, String host, String path) throws IOException {
        assertEquals("POST " + path + " HTTP/1.1", line(input));
        boolean named = false;
        boolean doh = false;
        int length = 0;
        for (String header = line(input); !header.isEmpty(); header = line(input)) {
            final var lowered = header.toLowerCase(Locale.ROOT);
            if (lowered.equals("host: " + host)) named = true;
            if (lowered.equals("content-type: application/dns-message")) doh = true;
            if (lowered.startsWith("content-length: ")) length = Integer.parseInt(header.substring(16));
        }
        assertTrue(named && doh && length > 0);
        return new Message(read(input, length));
    }

    private static String line(InputStream input) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        for (int ch; (ch = input.read()) != '\n'; ) {
            if (ch < 0) throw new EOFException();
            if (ch != '\r') bytes.write(ch);
        }
        return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
    }

    private static void expectConnect(Socket socket, byte[] address) throws IOException {
        socket.setSoTimeout(2000);
        assertArrayEquals(new byte[]{5, 1, 0}, read(socket.getInputStream(), 3));
        socket.getOutputStream().write(new byte[]{5, 0});
        assertArrayEquals(new byte[]{5, 1, 0, (byte) (address.length == 4 ? 1 : 4)}, read(socket.getInputStream(), 4));
        assertArrayEquals(address, read(socket.getInputStream(), address.length));
        assertArrayEquals(new byte[]{1, (byte) 187}, read(socket.getInputStream(), 2));
        socket.getOutputStream().write(SOCKS_OK);
    }

    private static Socket brokerClient(NativeRouteBroker broker) throws IOException {
        final var client = new Socket(InetAddress.getByAddress(LOOPBACK), broker.port());
        client.setSoTimeout(3500);
        return client;
    }

    private static byte[] read(InputStream input, int count) throws IOException {
        final byte[] bytes = new byte[count];
        int offset = 0;
        while (offset < count) {
            final int received = input.read(bytes, offset, count - offset);
            if (received < 0) throw new EOFException("Truncated fixture stream");
            offset += received;
        }
        return bytes;
    }
}
