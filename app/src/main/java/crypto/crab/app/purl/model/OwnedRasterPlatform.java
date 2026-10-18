package crypto.crab.app.purl.model;

import android.os.Build;
import java.io.IOException;

/** Dynamic kernel-enforced ownership domain v8. This is not a signal-handler map
 * or a fingerprint allowlist. Native guard admission precedes owned content, uses
 * TSYNC to cover all existing threads, and prohibits later process creation/exec.
 * Actual supported decoding/retirement remains subject to the functional gates.
 */
final class OwnedRasterPlatform {
    private OwnedRasterPlatform() { }
    static void requireAcceptedCell() throws IOException {
        if(Build.VERSION.SDK_INT<28)throw new IOException("Raster platform unavailable");
        OwnedContentFdGuard.requireAdmitted();
    }
    static void requireWorker() throws IOException {
        if(Build.VERSION.SDK_INT<28)throw new IOException("Raster platform unavailable");
        OwnedRasterNative.requireReady();
    }
    static void requireRetirementEvidence() throws IOException { requireAcceptedCell(); }
}
