package crypto.crab.app.purl.live;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.http.X509TrustManagerExtensions;
import android.os.Build;
import android.security.KeyChain;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** Private Android NSC verifier. No exported roots, replacement trust store or DER roundtrip. */
final class PlatformSystemChainValidator implements deliverycore.Trust {
    private final String host;
    private final Class<?> certificateClass;
    private final CertificateFactory certificates;
    private final KeyStore membership;
    private final X509TrustManagerExtensions extensions;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicBoolean entered = new AtomicBoolean();
    private volatile long generation;
    // Retained by the original worker. Cancellation never unregisters while verification is entered.
    private final BroadcastReceiver trustChange;

    PlatformSystemChainValidator(Context context, String host) throws Exception {
        RootCollector.offUi();
        if (context == null || host == null || host.isEmpty() || host.length() > 255)
            throw new Exception("endpoint_required");
        this.host = host;
        final var boot = String.class.getClassLoader();
        certificateClass = Class.forName("com.android.org.conscrypt.OpenSSLX509Certificate", false, boot);
        final var sslProvider = Class.forName("com.android.org.conscrypt.OpenSSLProvider", false, boot);
        final var storeProvider = Class.forName("com.android.org.conscrypt.JSSEProvider", false, boot);
        final var nscProvider = Class.forName("android.security.net.config.NetworkSecurityConfigProvider", false, boot);
        final var managerClass = Class.forName("android.security.net.config.RootTrustManager", false, boot);
        // Exact original platform class identity, including its defining loader: a matching name is insufficient.
        if (certificateClass.getClassLoader() != boot || sslProvider.getClassLoader() != boot
                || storeProvider.getClassLoader() != boot || nscProvider.getClassLoader() != boot || managerClass.getClassLoader() != boot)
            throw new Exception("platform_class_refused");
        certificates = CertificateFactory.getInstance("X.509");
        membership = KeyStore.getInstance("AndroidCAStore"); membership.load(null);
        if (certificates.getProvider().getClass() != sslProvider || membership.getProvider().getClass() != storeProvider)
            throw new Exception("certificate_provider_refused");
        final var factory = TrustManagerFactory.getInstance("PKIX"); factory.init((KeyStore) null);
        if (!"AndroidNSSP".equals(factory.getProvider().getName()) || factory.getProvider().getClass() != nscProvider)
            throw new Exception("platform_provider_refused");
        final var managers = factory.getTrustManagers();
        if (managers.length != 1 || managers[0].getClass() != managerClass || !(managers[0] instanceof X509TrustManager))
            throw new Exception("platform_manager_refused");
        extensions = new X509TrustManagerExtensions((X509TrustManager) managers[0]);
        trustChange = new BroadcastReceiver() {
            @Override public void onReceive(Context ignored, Intent event) { cancel(); }
        };
        final var filter = new IntentFilter(KeyChain.ACTION_TRUST_STORE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(trustChange, filter, Context.RECEIVER_NOT_EXPORTED);
        else context.registerReceiver(trustChange, filter);
    }
    void admit(long generation) throws Exception {
        if (generation <= 0 || this.generation != 0 || cancelled.get()) throw new Exception("generation_refused");
        this.generation = generation;
    }
    void cancel() { cancelled.set(true); }
    private void current(long expected) throws Exception {
        RootCollector.offUi();
        if (cancelled.get() || expected <= 0 || generation != expected) throw new Exception("generation_refused");
    }
    private void enabledSystemAnchor(X509Certificate anchor) throws Exception {
        // Exact concrete class rejects subclasses overriding equals. Trusted platform implementation
        // uses native X509_cmp for both sides; no superclass getEncoded equality fallback is admitted.
        if (anchor == null || anchor.getClass() != certificateClass) throw new Exception("anchor_class_refused");
        final String alias = membership.getCertificateAlias(anchor);
        // Alias lookup checks the live removed-system marker, even if NSC still caches this anchor.
        // Original provider returns a kernel filename (NAME_MAX255) plus its seven-character prefix.
        if (alias == null || alias.length() > 262 || !alias.startsWith("system:")
                || !systemAlias(alias))
            throw new Exception("system_anchor_refused");
    }
    private static boolean systemAlias(String alias) {
        if (alias.length() < 17 || alias.charAt(15) != '.') return false;
        for (int i = 7; i < 15; i++) {
            final char c = alias.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        for (int i = 16; i < alias.length(); i++) {
            final char c = alias.charAt(i); if (c < '0' || c > '9') return false;
        }
        return true;
    }
    @Override public int verify(long expected, byte[] peerDER, String host, String authType) throws Exception {
        if (!entered.compareAndSet(false, true)) throw new Exception("platform_chain_refused");
        try {
            current(expected);
            if (!this.host.equals(host) || !("GENERIC".equals(authType) || "ECDHE_RSA".equals(authType)
                    || "ECDHE_ECDSA".equals(authType) || "RSA".equals(authType))) throw new Exception("endpoint_auth_refused");
            final var peers = decode(peerDER);
            final var verified = extensions.checkServerTrusted(peers, authType, host);
            if (verified == null || verified.isEmpty() || verified.get(0) != peers[0])
                throw new Exception("leaf_identity_refused");
            final var anchor = verified.get(verified.size() - 1);
            enabledSystemAnchor(anchor); current(expected);
            // Check membership again immediately before success, not merely after a broadcast.
            enabledSystemAnchor(anchor); current(expected);
            return 1;
        } catch (Exception failure) { throw new Exception("platform_chain_refused"); }
        finally { entered.set(false); } // Call admission only, never a workspace refund/retirement receipt.
    }
    private X509Certificate[] decode(byte[] bytes) throws Exception {
        if (bytes == null || bytes.length < 4 || bytes.length > 262144) throw new Exception("peer_bytes");
        final var input = ByteBuffer.wrap(bytes); final int count = input.getInt();
        if (count < 1 || count > 16) throw new Exception("peer_count");
        final var peers = new X509Certificate[count];
        for (int i = 0; i < count; i++) {
            if (input.remaining() < 4) throw new Exception("peer_frame");
            final int length = input.getInt();
            if (length < 1 || length > 32768 || length > input.remaining()) throw new Exception("peer_frame");
            final var slice = new ByteArrayInputStream(bytes, input.position(), length);
            final var value = certificates.generateCertificate(slice);
            if (value == null || value.getClass() != certificateClass || slice.available() != 0)
                throw new Exception("peer_der");
            peers[i] = (X509Certificate) value;
            peers[i].checkValidity();
            if ((i == 0) == (peers[i].getBasicConstraints() >= 0)) throw new Exception("peer_kind");
            input.position(input.position() + length);
        }
        if (input.hasRemaining()) throw new Exception("peer_surplus");
        // Strict DER/order/signature/hostname validation was mandatory before native framing/JNI;
        // Android additionally validates the complete chain. No getEncoded allocation is made here.
        return peers;
    }
}
