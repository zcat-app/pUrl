package crypto.crab.app.purl.model;

import java.io.IOException;

/** Source candidate only: initialize once, before any owned-file authority in this process. */
public final class OwnedContentFdGuard {
    private static final int NEW = 0, READY = 1, FAILED = 2;
    private static int state = NEW;
    private static boolean loaded;

    private OwnedContentFdGuard() { }

    // Call only in App's positively identified :owned_content branch, before returning from App.onCreate.
    // Native code independently checks its fixed build-time process identity before changing limits.
    public static synchronized void initializeStorageProcess() throws IOException {
        if (state != NEW) {
            state = FAILED;
            if (loaded) nativeFence();
            throw new IOException("Storage FD guard initialization repeated");
        }
        state = FAILED; // Loading, native failure or unexpected exception cannot permit another attempt.
        try {
            System.loadLibrary("purl_owned_fd_guard");
            loaded = true;
            if (!nativeInitialize()) throw new IOException("Storage FD guard refused");
            state = READY;
        } catch (LinkageError | SecurityException failure) {
            throw new IOException("Storage FD guard unavailable", failure);
        }
    }

    // Call before constructing the adapter/claiming its namespace, and before service admission.
    // This check cannot confer prior-generation provenance or retire any actor/descriptor.
    public static synchronized void requireAdmitted() throws IOException {
        if (state != READY) throw new IOException("Storage FD guard not admitted");
        try {
            if (nativeVerify()) return;
        } catch (LinkageError | SecurityException failure) {
            state = FAILED;
            throw new IOException("Storage FD guard verification unavailable", failure);
        }
        state = FAILED;
        throw new IOException("Storage FD guard lost");
    }

    static synchronized int atomicCloseOnExecFlag() throws IOException {
        requireAdmitted();
        final int flag = nativeCloseOnExecFlag();
        if (flag <= 0) throw new IOException("Atomic close-on-exec unavailable");
        return flag;
    }
    private static native int nativeCloseOnExecFlag();
    private static native boolean nativeInitialize();
    private static native boolean nativeVerify();
    private static native void nativeFence();
}
