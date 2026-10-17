package crypto.crab.app.purl.live;

import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class RootCollector {
    private RootCollector() { }
    static final int MAX_ROOTS = 512, MAX_DER = 32768, MAX_ROOT_BYTES = 16777216;
    static final class Snapshot {
        private final byte[] frame;
        final int count;
        final Set<String> certificates;
        Snapshot(byte[] frame, int count, Set<String> certificates) {
            this.frame = frame.clone(); this.count = count;
            this.certificates = Collections.unmodifiableSet(new HashSet<>(certificates));
        }
        byte[] bytes() { return frame.clone(); }
        boolean same(Snapshot other) { return Arrays.equals(frame, other.frame); }
    }
    static void offUi() throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new Exception("ui_thread_refused");
    }
    static String digest(byte[] bytes) throws Exception {
        final var hex = new StringBuilder();
        for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes))
            hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return hex.toString();
    }
    static Snapshot collect() throws Exception {
        offUi(); final var first = once(); final var second = once();
        if (!first.same(second)) throw new Exception("system_roots_changed");
        return second;
    }
    private static Snapshot once() throws Exception {
        final var store = KeyStore.getInstance("AndroidCAStore"); store.load(null);
        final var names = new ArrayList<String>();
        final var aliases = store.aliases();
        while (aliases.hasMoreElements()) {
            final String name = aliases.nextElement();
            if (name.startsWith("system:")) {
                if (names.size() == MAX_ROOTS) throw new Exception("system_root_count");
                names.add(name);
            }
        }
        if (names.isEmpty()) throw new Exception("system_roots_unavailable");
        Collections.sort(names);
        final var output = new ByteArrayOutputStream();
        final var data = new DataOutputStream(output); data.writeInt(names.size());
        final var identities = new HashSet<String>();
        for (String name : names) {
            final var certificate = store.getCertificate(name);
            if (!(certificate instanceof X509Certificate)) throw new Exception("system_root_changed");
            if (((X509Certificate) certificate).getBasicConstraints() < 0)
                throw new Exception("system_root_not_ca");
            final byte[] der = certificate.getEncoded();
            if (der.length == 0 || der.length > MAX_DER || (long) output.size() + 4 + der.length > MAX_ROOT_BYTES)
                throw new Exception("system_root_bytes");
            data.writeInt(der.length); data.write(der); identities.add(digest(der));
        }
        data.flush(); return new Snapshot(output.toByteArray(), names.size(), identities);
    }
}
