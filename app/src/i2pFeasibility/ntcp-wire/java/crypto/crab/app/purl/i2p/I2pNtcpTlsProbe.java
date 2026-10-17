package crypto.crab.app.purl.i2p;

import net.i2p.router.transport.ntcp.WireBudget;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/** Diagnostic adapter to the actual counted platform TLS implementation, not a replacement transport. */
public final class I2pNtcpTlsProbe {
    private I2pNtcpTlsProbe() { }
    public static long consume(WireBudget budget, int port, byte[] certificate) throws Exception {
        if (port <= 1024 || port >= 65536 || certificate == null || certificate.length > 8192)
            throw new IOException("Owned TLS fixture input");
        final var trust = KeyStore.getInstance(KeyStore.getDefaultType()); trust.load(null);
        trust.setCertificateEntry("owned-local-fixture", CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certificate)));
        final var managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); managers.init(trust);
        final var tls = SSLContext.getInstance("TLS"); tls.init(null, managers.getTrustManagers(), null);
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        final var closed = new AtomicBoolean();
        final I2pCountedTlsChannel.FetchOwner owner = () -> {
            // Register independent retirement before returning the fetch window, including
            // provider acquisition/blocked cleanup. Closure alone disarms this original deadline.
            new Thread(() -> {
                while (!closed.get() && System.nanoTime() < deadline) android.os.SystemClock.sleep(10);
                if (!closed.get()) {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    Runtime.getRuntime().halt(0);
                }
            }, "p046-counted-tls-deadline").start();
            return new I2pCountedTlsChannel.FetchWindow() {
            @Override public void check() throws IOException { if (remainingMs() <= 0) throw new IOException("Fixture fetch deadline"); }
            @Override public long remainingMs() throws IOException {
                long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                if (left <= 0) throw new IOException("Fixture fetch deadline"); return left;
            }
            @Override public void closeAfterChannelClosure() { closed.set(true); }
            };
        };
        try (var channel = I2pCountedTlsChannel.open(budget, owner, "localhost", port, tls,
                host -> new InetAddress[]{InetAddress.getByAddress(new byte[]{127, 0, 0, 1})})) {
            channel.writeRequest("GET /owned HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                    .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            final byte[] buffer = new byte[8192]; long total = 0; int count;
            while ((count = channel.read(buffer)) != -1) {
                if (count <= 0 || total + count > 1024 * 1024 + 1024) throw new IOException("Fixture body bound");
                total += count;
            }
            if (total < 1024 * 1024) throw new IOException("Fixture content missing");
            return total;
        }
    }
}
