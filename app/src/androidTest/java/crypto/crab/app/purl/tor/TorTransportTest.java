package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.torproject.jni.TorService;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.Request;
import okhttp3.tls.HeldCertificate;
import okhttp3.tls.HandshakeCertificates;

/** Real sockets check the upgraded HTTP client with an unavailable Tor endpoint. */
public class TorTransportTest {
    @Test public void unavailableTorNeverFallsBackToDirectConnection() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse("Requires a fresh test process", TorActivity.isServiceRunning(context, TorService.class));
        try (var proxyProbe = new Socket()) {
            proxyProbe.connect(new InetSocketAddress("127.0.0.1", 9050), 1000);
            fail("The fixture requires no listener on the production Tor port");
        } catch (java.io.IOException expected) { }
        var certificate = new HeldCertificate.Builder().commonName("127.0.0.1")
                .addSubjectAlternativeName("127.0.0.1").build();
        var serverTls = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
        var clientTls = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        try (var destination = serverTls.sslContext().getServerSocketFactory()
                .createServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            var hits = new AtomicInteger();
            Thread server = new Thread(() -> {
                try {
                    while (!destination.isClosed()) {
                        try (var socket = destination.accept()) {
                            socket.setSoTimeout(3000);
                            var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                            String line;
                            while ((line = reader.readLine()) != null && !line.isEmpty()) { }
                            hits.incrementAndGet();
                            socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes(StandardCharsets.US_ASCII));
                        }
                    }
                } catch (java.io.IOException expectedOnClose) { }
            }, "purl-routing-fixture");
            server.setDaemon(true);
            server.start();
            var request = new Request.Builder().url("https://127.0.0.1:" + destination.getLocalPort() + "/synthetic").build();
            try (var response = TorUtils.getHttpClient(false).newBuilder()
                    .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager())
                    .callTimeout(3, TimeUnit.SECONDS).build().newCall(request).execute()) {
                assertEquals("OK", response.body().string());
            }
            assertEquals(1, hits.get());
            // App initialization creates this client asynchronously when Tor is off.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (TorUtils.getHttpClient(true) == null && System.nanoTime() < deadline) Thread.sleep(10);
            assertNotNull(TorUtils.getHttpClient(true));
            var client = TorUtils.getHttpClient(true).newBuilder()
                    .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager())
                    .callTimeout(3, TimeUnit.SECONDS).build();
            try (var ignored = client.newCall(request).execute()) {
                fail("Unavailable Tor must fail, not connect directly");
            } catch (java.io.IOException expected) { }
            assertEquals("No direct fallback reached the destination", 1, hits.get());
        }
    }
}
