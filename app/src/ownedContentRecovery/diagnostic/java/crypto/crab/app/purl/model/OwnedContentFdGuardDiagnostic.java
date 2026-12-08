package crypto.crab.app.purl.model;

import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;

/** Finite opt-in helpers for the held fixture; not a Service, runner, product API or retirement proof. */
public final class OwnedContentFdGuardDiagnostic {
    private OwnedContentFdGuardDiagnostic() { }
    public static long[] snapshot() {
        System.loadLibrary("purl_owned_fd_guard");
        return nativeSnapshot(); // {pid,tid,uid,soft,hard,effective,permitted,inheritable}
    }
    /** Invoke the real package-private factory from its app classloader; return only its refusal. */
    public static String mainProcessFactoryRefusal(Context context) {
        if (android.os.Build.VERSION.SDK_INT < 28)
            throw new AssertionError("Current-Android diagnostic only");
        if (!"crypto.crab.app.purl.ownedrecovery".equals(context.getPackageName())
                || !context.getPackageName().equals(android.app.Application.getProcessName()))
            throw new AssertionError("Factory refusal probe requires the diagnostic main process");
        try {
            AndroidOwnedContentFiles.open(context);
            throw new AssertionError("Main-process owned factory unexpectedly admitted");
        } catch (IOException refused) { return refused.getMessage(); }
    }
    private static void lowCopies(File file, int expected) {
        final var numbers = nativeDescriptorNumbers(file.getAbsolutePath());
        if (numbers.length != expected) throw new AssertionError("Unexpected synthetic descriptor copies");
        for (final long fd : numbers)
            if (fd < 0 || fd >= 1024) throw new AssertionError("Owned regular descriptor high");
    }
    // File is one existing, closed, unique fixture payload; no path or FD crosses Binder.
    static void javaOriginalOpensAndDup(File file) throws IOException, ErrnoException {
        OwnedContentFdGuard.requireAdmitted(); lowCopies(file, 0);
        final var original = Os.open(file.getAbsolutePath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW, 0);
        try {
            lowCopies(file, 1);
            final var copy = Os.dup(original);
            try { lowCopies(file, 2); }
            finally { Os.close(copy); }
            try {
                final var unexpected = Os.dup2(original, 1024);
                Os.close(unexpected); throw new AssertionError("Java high dup2 admitted");
            } catch (ErrnoException refused) {
                if (refused.errno != OsConstants.EBADF) throw refused;
            }
            try (final var parcelCopy = ParcelFileDescriptor.dup(original)) { lowCopies(file, 2); }
        } finally { Os.close(original); }
        try (final var input = new FileInputStream(file)) { lowCopies(file, 1); }
        try (final var channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)) { lowCopies(file, 1); }
        lowCopies(file, 0); // Actual wrapper closes, not GC.
    }
    // Execute on the fixture's single original owner/writer thread. It deliberately fences this store.
    // Reserve durably BEFORE pressure, then require failed checkpoint/open and unchanged charges.
    static long[] emfileRetainsAndRefuses(OwnedContentStore store) throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        final var allocation = store.reserve(store.operation(), OwnedContentLedger.Kind.RECEIVED_BYTES, 4096);
        final var before = store.status();
        Throwable observed = null;
        int pressure = -1;
        try {
            pressure = nativeExhaust();
            if (pressure <= 0) throw new AssertionError("EMFILE fixture not admitted");
            try (final var unexpected = store.writer(allocation)) {
                throw new AssertionError("Writer authority granted under EMFILE");
            } catch (IOException | IllegalStateException failure) { observed = failure; }
        } finally { nativeReleasePressure(); }
        boolean emfile = false;
        for (Throwable cause = observed; cause != null; cause = cause.getCause())
            if (cause instanceof ErrnoException && ((ErrnoException) cause).errno == OsConstants.EMFILE) emfile = true;
        final var after = store.status();
        if (!emfile || after.pendingBytes != before.pendingBytes || after.keptBytes != before.keptBytes
                || after.allocations != before.allocations || !after.recoveryBlocked || !after.ownerLost)
            throw new AssertionError("EMFILE failed to retain/fence authority", observed);
        try (final var unexpected = store.writer(allocation)) {
            throw new AssertionError("Post-pressure writer retry admitted");
        } catch (OwnedContentLedger.Refused refused) {
            if (refused.reason != OwnedContentLedger.Reason.RECOVERY_BLOCKED) throw refused;
        }
        OwnedContentFdGuard.requireAdmitted(); // Process cap survives; store authority stays fenced.
        return new long[]{pressure, after.pendingBytes, after.keptBytes, after.allocations, 1, 1};
    }

    static void fatalAbort() throws IOException {
        OwnedContentFdGuard.requireAdmitted(); nativeAbort();
        throw new AssertionError("Native abort returned");
    }
    static long[] descriptors(File file) throws IOException {
        OwnedContentFdGuard.requireAdmitted(); return nativeDescriptorNumbers(file.getAbsolutePath());
    }
    private static native void nativeAbort();
    private static native long[] nativeSnapshot();
    private static native long[] nativeDescriptorNumbers(String path);
    private static native int nativeExhaust();
    private static native void nativeReleasePressure();
}
