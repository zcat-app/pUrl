package crypto.crab.app.purl.i2p;

import android.os.Build;
import crypto.crab.app.purl.BuildConfig;
import net.i2p.CoreVersion;
import net.i2p.router.RouterVersion;
import net.i2p.util.SystemVersion;
import java.io.IOException;

/** Platform admission only. Naming, writer, network, lifetime and renderer ownership
 * are checked by their owners before the corresponding effects.
 */
final class I2pRunAdmission {
    enum Refusal { UNSUPPORTED_ANDROID_RUNTIME, PINNED_RUNTIME_UNAVAILABLE }
    private I2pRunAdmission() { }

    static Refusal firstMissing() {
        try {
            // The private worker currently requires UID-specific blocked-network observation.
            if (!SystemVersion.isAndroid() || Build.VERSION.SDK_INT < 29)
                return Refusal.UNSUPPORTED_ANDROID_RUNTIME;
            return hasPinnedVersions() ? null : Refusal.PINNED_RUNTIME_UNAVAILABLE;
        } catch (LinkageError | RuntimeException unavailable) {
            return Refusal.PINNED_RUNTIME_UNAVAILABLE;
        }
    }

    static boolean hasPinnedVersions() {
        return BuildConfig.I2P_RUNTIME_VERSION.equals(CoreVersion.getVersion())
                && BuildConfig.I2P_RUNTIME_VERSION.equals(RouterVersion.VERSION);
    }

    static void requireWriterConfinement() throws IOException {
        // Installed for every worker thread before state opens. Cold recovery separately
        // checks the new durable policy and original kernel incarnation.
        I2pFdGuard.requireAdmitted();
    }

    static void requireAvailable() throws IOException {
        final var refusal = firstMissing();
        if (refusal != null) throw new IOException(refusal.name());
    }
}
