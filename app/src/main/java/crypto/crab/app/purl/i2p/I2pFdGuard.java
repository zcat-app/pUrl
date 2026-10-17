package crypto.crab.app.purl.i2p;

import java.io.IOException;

/** Initialize once, before any owned-file authority in the private router process. */
public final class I2pFdGuard {
    private static final int NEW = 0, READY = 1, FAILED = 2;
    private static int state = NEW;
    private static boolean loaded;

    private I2pFdGuard() { }

    // Call only in App's positively identified :i2p_prepare branch, in attachBaseContext before providers/state access.
    // Native code independently checks its fixed build-time process identity before changing limits.
    public static synchronized void initializeRouterProcess() throws IOException {
        if (state != NEW) {
            state = FAILED;
            if (loaded) nativeFence();
            throw new IOException("I2P FD guard initialization repeated");
        }
        state = FAILED; // Loading, native failure or unexpected exception cannot permit another attempt.
        try {
            loadNativeLibrary();
            if (!nativeInitialize()) throw new IOException("I2P FD guard refused");
            state = READY;
        } catch (LinkageError | SecurityException failure) {
            throw new IOException("I2P FD guard unavailable", failure);
        }
    }

    // Call before constructing the adapter/claiming its namespace, and before service admission.
    // This check cannot confer prior-generation provenance or retire any actor/descriptor.
    public static synchronized void requireAdmitted() throws IOException {
        if (state != READY) throw new IOException("I2P FD guard not admitted");
        try {
            if (nativeVerify()) return;
        } catch (LinkageError | SecurityException failure) {
            state = FAILED;
            throw new IOException("I2P FD guard verification unavailable", failure);
        }
        state = FAILED;
        throw new IOException("I2P FD guard lost");
    }

    private static void loadNativeLibrary() {
        if (!loaded) {
            System.loadLibrary("purl_i2p_fd_guard");
            loaded = true;
        }
    }

    /** ABI header constant only. Loading this accessor never initializes or grants the FD cap. */
    static synchronized int atomicCloseOnExecFlag() throws IOException {
        try {
            loadNativeLibrary();
            final int flag = nativeCloseOnExecFlag();
            if (flag <= 0) throw new IOException("Atomic close-on-exec flag unavailable");
            return flag;
        } catch (LinkageError | SecurityException failure) {
            throw new IOException("Atomic close-on-exec flag unavailable", failure);
        }
    }

    private static native int nativeCloseOnExecFlag();

    private static native boolean nativeInitialize();
    private static native boolean nativeVerify();
    private static native void nativeFence();
}
