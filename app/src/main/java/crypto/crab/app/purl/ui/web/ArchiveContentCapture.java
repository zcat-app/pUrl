package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveLimits;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.ProxyFileDescriptorCallback;
import android.os.storage.StorageManager;
import android.system.ErrnoException;
import android.system.OsConstants;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** A write-only, bounded WebView destination backed by the existing owned archive stage. */
final class ArchiveContentCapture extends ArchiveCapture {
    // Chromium 151 changed the MHTML pathname open to NOFOLLOW. Its Android URI path opens wt.
    private static final int CHROMIUM_URI_ARCHIVE_MILESTONE = 151;
    private static final Pattern CHROMIUM_VERSION =
            Pattern.compile("([1-9][0-9]*)\\.[0-9]+\\.[0-9]+\\.[0-9]+(?:[.\\-+ ].*)?");
    private static Handler writerHandler;

    private final Uri uri;
    private final long limit;
    private final BooleanSupplier cancellation;
    private final java.io.OutputStream output;
    private final FileDescriptor outputDescriptor;
    private boolean invoked, revoked, callbackSeen, openClaimed, opening, writerIssued, writerReleased;
    private long stored;
    private final java.security.MessageDigest digest = ArchiveWalk.sha256();
    private IOException failure;

    ArchiveContentCapture(String packageName, File stage, long limit, BooleanSupplier cancellation) throws IOException {
        this(packageName, stage, null, limit, cancellation);
    }

    ArchiveContentCapture(String packageName, File stage, java.io.OutputStream pending, long limit,
                          BooleanSupplier cancellation) throws IOException {
        this(packageName, stage, pending, limit, ArchiveLimits.current(), cancellation);
    }

    ArchiveContentCapture(String packageName, File stage, java.io.OutputStream pending, ArchiveLimits limits,
                          BooleanSupplier cancellation) throws IOException {
        this(packageName, stage, pending, limits.inputBytes, limits, cancellation);
    }

    private ArchiveContentCapture(String packageName, File stage, java.io.OutputStream pending, long limit,
                          ArchiveLimits limits, BooleanSupplier cancellation) throws IOException {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Archive setup on main");
        if (limit < 1 || limit > limits.inputBytes) throw new IOException("Native archive output limit");
        this.limit = limit;
        this.cancellation = cancellation;
        uri = new Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(packageName + ".archive-output")
                .appendPath(UUID.randomUUID().toString()).appendPath("capture.mht").build();
        output = pending == null ? new FileOutputStream(stage) : pending;
        try {
            outputDescriptor = pending == null ? ((FileOutputStream) output).getFD() : null;
            ArchiveOutputProvider.register(this);
        } catch (IOException | RuntimeException error) {
            try { output.close(); }
            catch (IOException closeError) { error.addSuppressed(closeError); }
            throw error;
        }
    }

    static boolean supports(String packageName, String versionName) {
        if (packageName == null || packageName.isBlank() || versionName == null) return false;
        final var version = CHROMIUM_VERSION.matcher(versionName);
        if (!version.matches()) return false;
        try { return Integer.parseInt(version.group(1)) >= CHROMIUM_URI_ARCHIVE_MILESTONE; }
        catch (NumberFormatException unavailable) { return false; }
    }

    Uri uri() { return uri; }
    @Override String destination() { return uri.toString(); }

    @Override synchronized boolean beginNative() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Main thread required");
        if (invoked || revoked) return false;
        if (cancellation.getAsBoolean()) {
            refuseBeforeInvocation();
            return false;
        }
        invoked = true;
        return true;
    }

    @Override synchronized void complete(String result) {
        if (!invoked || callbackSeen) return;
        callbackSeen = true;
        revoked = true;
        if (!destination().equals(result)) fail(new IOException("Native archive save refused"));
        notifyAll();
    }

    @Override synchronized void refuseBeforeInvocation() {
        revoked = true;
        fail(new InterruptedIOException("Native archive capture cancelled"));
    }

    @Override synchronized void invocationFailed(RuntimeException error) {
        // A throw at the invocation boundary cannot prove the original writer retired.
        revoked = true;
        fail(new IOException("Native archive invocation unavailable", error));
    }

    ParcelFileDescriptor open(StorageManager storage) throws FileNotFoundException {
        synchronized (this) {
            if (!invoked || revoked || openClaimed || cancellation.getAsBoolean())
                throw new FileNotFoundException("Native archive write authority unavailable");
            openClaimed = true;
            opening = true;
        }
        try {
            final var descriptor = storage.openProxyFileDescriptor(ParcelFileDescriptor.MODE_WRITE_ONLY,
                    new BoundedWriter(), writerHandler());
            synchronized (this) { writerIssued = true; }
            return descriptor;
        } catch (IOException | RuntimeException error) {
            synchronized (this) { fail(new IOException("Native archive writer unavailable", error)); }
            throw new FileNotFoundException("Native archive writer unavailable");
        } finally {
            synchronized (this) { opening = false; notifyAll(); }
        }
    }

    private final class BoundedWriter extends ProxyFileDescriptorCallback {
        @Override public long onGetSize() {
            synchronized (ArchiveContentCapture.this) { return stored; }
        }

        @Override public int onWrite(long offset, int size, byte[] bytes) throws ErrnoException {
            synchronized (ArchiveContentCapture.this) {
                if (revoked || failure != null || cancellation.getAsBoolean())
                    throw new ErrnoException("archive write", OsConstants.EIO);
                if (offset != stored || size < 0 || size > bytes.length) {
                    fail(new IOException("Native archive write position unavailable"));
                    throw new ErrnoException("archive write", OsConstants.EIO);
                }
                if (size > limit - stored) {
                    fail(new ArchiveDocument.Limit(ArchiveDocument.Limit.Kind.SIZE, "Native archive output exceeds limit"));
                    throw new ErrnoException("archive write", OsConstants.ENOSPC);
                }
            }
            try { digest.update(bytes, 0, size); output.write(bytes, 0, size); }
            catch (IOException | RuntimeException error) {
                synchronized (ArchiveContentCapture.this) { fail(new IOException("Native archive write unavailable", error)); }
                throw new ErrnoException("archive write", OsConstants.EIO);
            }
            synchronized (ArchiveContentCapture.this) { stored += size; }
            return size;
        }

        @Override public void onFsync() throws ErrnoException {
            try { if (outputDescriptor != null) outputDescriptor.sync(); else output.flush(); }
            catch (IOException error) {
                synchronized (ArchiveContentCapture.this) { fail(new IOException("Native archive sync unavailable", error)); }
                throw new ErrnoException("archive sync", OsConstants.EIO);
            }
        }

        @Override public void onRelease() {
            synchronized (ArchiveContentCapture.this) { writerReleased = true; ArchiveContentCapture.this.notifyAll(); }
        }
    }

    @Override ArchiveTransferWorker.Receipt collect() throws IOException {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Archive collection on main");
        try (output) {
            synchronized (this) {
                if (cancellation.getAsBoolean()) refuseBeforeInvocation();
                while ((!revoked && !invoked) || (invoked && !callbackSeen) || opening || (writerIssued && !writerReleased))
                    awaitOwnership();
                if (cancellation.getAsBoolean()) refuseBeforeInvocation();
                if (!invoked || !callbackSeen || !writerIssued || !writerReleased || stored == 0)
                    fail(new IOException("Native archive save refused"));
                if (failure != null) throw failure;
            }
            if (outputDescriptor != null) outputDescriptor.sync(); else output.flush();
        } finally {
            synchronized (this) {
                // A failed close may leave the original stage writer alive. Keep its ownership charged.
                while (outputDescriptor != null && outputDescriptor.valid()) awaitOwnership();
            }
            ArchiveOutputProvider.retire(this);
        }
        return new ArchiveTransferWorker.Receipt(stored, digest.digest());
    }

    private void awaitOwnership() {
        try { wait(); }
        catch (InterruptedException interrupted) { refuseBeforeInvocation(); }
    }

    private void fail(IOException error) {
        // Callers hold this monitor. Keep the original refusal when native completion arrives later.
        if (failure == null) failure = error;
        notifyAll();
    }

    private static synchronized Handler writerHandler() {
        if (writerHandler == null) {
            final var thread = new HandlerThread("purl-archive-output");
            thread.setDaemon(true);
            thread.start();
            writerHandler = new Handler(thread.getLooper());
        }
        return writerHandler;
    }
}
