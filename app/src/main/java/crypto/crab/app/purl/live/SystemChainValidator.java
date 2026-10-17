package crypto.crab.app.purl.live;

import android.net.http.X509TrustManagerExtensions;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

// Expected generated tlsprobe.Trust API; must be generated/compiled/tested by root.
final class SystemChainValidator implements deliverycore.Trust {
    private final String host;
    private final RootCollector.Snapshot roots;
    private final X509TrustManagerExtensions extensions;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private volatile long generation;
    final String provider, manager;

    SystemChainValidator(RootCollector.Snapshot roots, String host) throws Exception {
        if (host == null || host.isEmpty()) throw new Exception("endpoint_required");
        this.host = host;
        RootCollector.offUi(); this.roots = roots;
        final var factory = TrustManagerFactory.getInstance("PKIX");
        factory.init((KeyStore) null);
        provider = factory.getProvider().getName();
        // The selected diagnostic's actual app NSC is owned by AndroidNSSP.
        // An unexpected provider is refusal, never alternate-provider lookup.
        if (!"AndroidNSSP".equals(provider)) throw new Exception("platform_provider_refused");
        final var managers = factory.getTrustManagers();
        if (managers.length != 1 || !(managers[0] instanceof X509TrustManager))
            throw new Exception("platform_manager_refused");
        manager = managers[0].getClass().getName();
        extensions = new X509TrustManagerExtensions((X509TrustManager) managers[0]);
    }
    void admit(long generation) throws Exception {
        if (generation <= 0 || this.generation != 0) throw new Exception("generation_refused");
        this.generation = generation;
    }
    void cancel() { cancelled.set(true); }
    private void current(long expected) throws Exception {
        RootCollector.offUi();
        if (cancelled.get() || generation <= 0 || generation != expected)
            throw new Exception("generation_refused");
        if (!roots.same(RootCollector.collect())) throw new Exception("system_roots_changed");
    }
    @Override public int verify(long generation, byte[] peerDER, String host, String authType) throws Exception {
        try {
            current(generation);
            if (!this.host.equals(host) || !("GENERIC".equals(authType) || "ECDHE_RSA".equals(authType)
                    || "ECDHE_ECDSA".equals(authType) || "RSA".equals(authType)))
                throw new Exception("endpoint_auth_refused");
            final var certificates = decode(peerDER);
            final var verified = extensions.checkServerTrusted(certificates, authType, host);
            if (verified == null || verified.isEmpty()
                    || !Arrays.equals(verified.get(0).getEncoded(), certificates[0].getEncoded())
                    || !roots.certificates.contains(RootCollector.digest(verified.get(verified.size() - 1).getEncoded())))
                throw new Exception("system_anchor_refused");
            current(generation); return 1;
        } catch (Exception error) {
            // No upstream/provider exception text enters the diagnostic receipt.
            throw new Exception("platform_chain_refused");
        }
    }
    private static X509Certificate[] decode(byte[] bytes) throws Exception {
        if (bytes == null || bytes.length < 4 || bytes.length > 262144)
            throw new Exception("peer_bytes");
        final var input = new DataInputStream(new ByteArrayInputStream(bytes));
        final int count = input.readInt();
        if (count < 1 || count > 16) throw new Exception("peer_count");
        final var certificates = new X509Certificate[count];
        final var factory = CertificateFactory.getInstance("X.509");
        for (int i = 0; i < count; i++) {
            if (input.available() < 4) throw new Exception("peer_frame");
            final int length = input.readInt();
            if (length < 1 || length > 32768 || length > input.available())
                throw new Exception("peer_frame");
            final byte[] der = new byte[length]; input.readFully(der);
            final var derInput = new ByteArrayInputStream(der);
            final var certificate = factory.generateCertificate(derInput);
            if (!(certificate instanceof X509Certificate) || derInput.available() != 0
                    || !Arrays.equals(certificate.getEncoded(), der)) throw new Exception("peer_der");
            certificates[i] = (X509Certificate) certificate;
            if (i == 0 && certificates[i].getBasicConstraints() >= 0) throw new Exception("peer_leaf");
            if (i > 0) {
                if (certificates[i].getBasicConstraints() < 0
                        || !certificates[i - 1].getIssuerX500Principal().equals(certificates[i].getSubjectX500Principal()))
                    throw new Exception("peer_order");
                certificates[i - 1].verify(certificates[i].getPublicKey());
            }
        }
        if (input.available() != 0) throw new Exception("peer_surplus");
        return certificates;
    }
}
