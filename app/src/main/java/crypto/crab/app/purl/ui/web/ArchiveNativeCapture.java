package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveLimits;

import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Bounded native MHT output, collected on the existing single archive worker.
 * The caller owns the unique stage and retains its producer until collect returns.
 * No Activity, WebView, collector thread or replacement worker is created here.
 * A deadline invalidates output; it never proves native retirement or refunds work.
 */
final class ArchiveNativeCapture extends ArchiveCapture {
    private static final int PIPE_BYTES = 4096;
    // Linux UAPI fcntl commands, shared by the supported Android ABIs.
    private static final int F_SETPIPE_SZ = 1031, F_GETPIPE_SZ = 1032;
    private static final long CAPTURE_MS = 30_000;
    final File stage;
    private final java.io.OutputStream pending;
    final String destination;
    final int capacity;
    final long originalInode, originalDevice;
    final long limit;
    final BooleanSupplier cancellation;
    ParcelFileDescriptor reader, anchor;
    volatile ParcelFileDescriptor probe;
    volatile FileDescriptor outputDescriptor;
    private FileOutputStream outputStream;
    volatile long received, stored;
    volatile int probeDrained;
    volatile boolean eof, overflow, cancelled, noWriterProven;
    volatile boolean callbackSeen;
    private final long deadline = SystemClock.elapsedRealtime() + CAPTURE_MS;
    private boolean invoked, refused, collecting, probeVerified;
    private String saved;
    private volatile IOException failure;

    /** Ownership I/O only. The stage must be minted by the caller's archive owner. */
    ArchiveNativeCapture(File stage, long limit, BooleanSupplier cancellation) throws IOException {
        this(stage, null, limit, cancellation);
    }

    ArchiveNativeCapture(File stage, java.io.OutputStream pending, long limit, BooleanSupplier cancellation) throws IOException {
        this(stage, pending, limit, ArchiveLimits.current(), cancellation);
    }

    ArchiveNativeCapture(File stage, java.io.OutputStream pending, ArchiveLimits limits,
                          BooleanSupplier cancellation) throws IOException {
        this(stage, pending, limits.inputBytes, limits, cancellation);
    }

    private ArchiveNativeCapture(File stage, java.io.OutputStream pending, long limit,
                          ArchiveLimits limits, BooleanSupplier cancellation) throws IOException {
        offMain();
        if (limit < 1 || limit > limits.inputBytes) throw new IOException("Native archive output limit");
        this.stage = pending == null ? Objects.requireNonNull(stage) : null;
        this.pending = pending;
        this.limit = limit;
        this.cancellation = Objects.requireNonNull(cancellation);
        try {
            final var descriptors = ParcelFileDescriptor.createPipe();
            reader = descriptors[0]; anchor = descriptors[1];
            final var identity = Os.fstat(reader.getFileDescriptor());
            if ((identity.st_mode & OsConstants.S_IFMT) != OsConstants.S_IFIFO)
                throw new IOException("Native archive pipe identity unavailable");
            originalInode = identity.st_ino; originalDevice = identity.st_dev;
            capacity = configurePipe(reader.getFileDescriptor(), anchor.getFileDescriptor());
            destination = "/proc/self/fd/" + anchor.getFd();
        } catch (IOException | ErrnoException | RuntimeException error) {
            closeOwned(reader); closeOwned(anchor); // No pathname has been handed to native code.
            throw new IOException("Native archive pipe unavailable", error);
        }
    }

    @Override String destination() { return destination; }

    /** Main immediately before the sole saveWebArchive invocation. False forbids it. */
    @Override synchronized boolean beginNative() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Main thread required");
        if (invoked || refused) return false;
        if (stopRequested()) { refused = true; notifyAll(); return false; }
        invoked = true; return true;
    }

    /** Exact native callback only; descriptor I/O remains on the collecting worker. */
    @Override synchronized void complete(String result) {
        if (!invoked || callbackSeen) return;
        saved = result; callbackSeen = true; notifyAll();
    }

    /** A stale dispatch cannot later open a descriptor number retired by collect. */
    @Override synchronized void refuseBeforeInvocation() {
        if (!invoked) refused = true;
        cancelled = true; problem(new InterruptedIOException("Native archive dispatch cancelled")); notifyAll();
    }

    /** A thrown invocation does not establish that native work never started. */
    @Override synchronized void invocationFailed(RuntimeException error) {
        problem(new IOException("Native archive invocation unavailable", error)); notifyAll();
    }

    /** Returns/throws only after actual original descriptor/writer retirement.
     * Missing callback or unproved closure keeps this original worker occupied.
     */
    @Override ArchiveTransferWorker.Receipt collect() throws IOException {
        offMain();
        synchronized (this) {
            if (collecting) throw new IOException("Native archive collector already owned");
            collecting = true;
        }
        final var digest = ArchiveWalk.sha256();
        final byte[] bytes = new byte[PIPE_BYTES];
        try (final var output = pending == null ? (outputStream = new FileOutputStream(stage)) : pending) {
            if (outputStream != null) outputDescriptor = outputStream.getFD();
            while (true) {
                final boolean stop = stopRequested();
                synchronized (this) { if (stop && !invoked) refused = true; }
                if (callbackSeen) prepareProbe();
                if (stop && (received > 0 || terminalNative())) break;
                final int amount = (int) Math.min(bytes.length, Math.max(1, limit - stored));
                final int count = read(bytes, amount);
                if (count < 0) continue; // Nonblocking EAGAIN or a finite poll without data.
                if (count == 0) { eof = true; break; }
                received += count;
                if (count > limit - stored) {
                    overflow = true; problem(new ArchiveDocument.Limit(ArchiveDocument.Limit.Kind.SIZE, "Native archive output exceeds limit")); break;
                }
                digest.update(bytes, 0, count);
                output.write(bytes, 0, count); stored += count;
            }
            output.flush();
            if (eof && !stopRequested() && outputDescriptor != null) outputDescriptor.sync();
        } catch (IOException | ErrnoException | RuntimeException error) {
            problem(new IOException("Native archive collection unavailable", error));
        } finally {
            Arrays.fill(bytes, (byte) 0);
            retireOriginal();
            if (outputStream != null && (outputDescriptor == null || outputDescriptor.valid())) {
                problem(new IOException("Original native archive output descriptor closure unproved")); quarantine();
            }
            outputStream = null;
        }
        final IOException error;
        synchronized (this) {
            if (!invoked || !callbackSeen || !destination.equals(saved) || !eof || cancelled || overflow)
                problem(new IOException("Native archive save refused"));
            error = failure;
        }
        if (error != null) throw error;
        return new ArchiveTransferWorker.Receipt(stored, digest.digest());
    }

    private synchronized boolean terminalNative() { return refused && !invoked || callbackSeen; }
    private synchronized void problem(IOException error) { if (failure == null) failure = error; }
    private boolean stopRequested() {
        if (Looper.myLooper() != Looper.getMainLooper() && Thread.interrupted()) {
            cancelled = true; problem(new InterruptedIOException("Native archive collector interrupted"));
        }
        try {
            if (cancellation.getAsBoolean()) {
                cancelled = true; problem(new InterruptedIOException("Native archive capture cancelled"));
            }
        }
        catch (RuntimeException error) { problem(new IOException("Native archive cancellation unavailable", error)); }
        if (SystemClock.elapsedRealtime() >= deadline) problem(new IOException("Native archive capture deadline"));
        return cancelled || failure != null;
    }
    private int read(byte[] bytes, int amount) throws ErrnoException, IOException {
        final var poll = new StructPollfd(); poll.fd = reader.getFileDescriptor();
        poll.events = (short) OsConstants.POLLIN;
        try {
            if (Os.poll(new StructPollfd[]{poll}, 100) == 0) return -1;
            if ((poll.revents & (OsConstants.POLLERR | OsConstants.POLLNVAL)) != 0)
                throw new IOException("Original native archive reader unavailable");
            return Os.read(poll.fd, bytes, 0, amount);
        } catch (ErrnoException error) {
            if (error.errno == OsConstants.EAGAIN || error.errno == OsConstants.EINTR) return -1;
            throw error;
        }
    }
    /** Public API30 descriptor operations only; this creates/closes no descriptor. */
    private static int configurePipe(FileDescriptor input, FileDescriptor output) throws ErrnoException, IOException {
        final var first = Os.fstat(input); final var second = Os.fstat(output);
        if ((first.st_mode & OsConstants.S_IFMT) != OsConstants.S_IFIFO
                || (second.st_mode & OsConstants.S_IFMT) != OsConstants.S_IFIFO
                || first.st_dev != second.st_dev || first.st_ino != second.st_ino)
            throw new IOException("Original archive pipe identity unavailable");
        configureFlags(input, OsConstants.O_RDONLY); configureFlags(output, OsConstants.O_WRONLY);
        final long page = Os.sysconf(OsConstants._SC_PAGESIZE);
        if ((page != 4096 && page != 16384) || Os.fcntlInt(input, F_SETPIPE_SZ, (int) page) != page
                || Os.fcntlInt(input, F_GETPIPE_SZ, 0) != page)
            throw new IOException("Native archive pipe capacity unavailable");
        return (int) page;
    }
    private static void configureFlags(FileDescriptor descriptor, int access) throws ErrnoException, IOException {
        final int flags = Os.fcntlInt(descriptor, OsConstants.F_GETFL, 0);
        final int descriptorFlags = Os.fcntlInt(descriptor, OsConstants.F_GETFD, 0);
        if ((flags & OsConstants.O_ACCMODE) != access
                || Os.fcntlInt(descriptor, OsConstants.F_SETFL, flags | OsConstants.O_NONBLOCK) != 0
                || Os.fcntlInt(descriptor, OsConstants.F_SETFD, descriptorFlags | OsConstants.FD_CLOEXEC) != 0
                || (Os.fcntlInt(descriptor, OsConstants.F_GETFL, 0) & OsConstants.O_NONBLOCK) == 0
                || (Os.fcntlInt(descriptor, OsConstants.F_GETFD, 0) & OsConstants.FD_CLOEXEC) == 0)
            throw new IOException("Native archive pipe flags unavailable");
    }
    private void prepareProbe() throws IOException, ErrnoException {
        if (probeVerified) return;
        if (probe != null) throw new IOException("Native archive retirement probe incomplete");
        // The original writer remains open: read-only open cannot wait for a writer.
        // PFD owns the new descriptor directly, without an untracked dup temporary.
        probe = ParcelFileDescriptor.open(new File(destination), ParcelFileDescriptor.MODE_READ_ONLY);
        final var identity = Os.fstat(probe.getFileDescriptor());
        if ((identity.st_mode & OsConstants.S_IFMT) != OsConstants.S_IFIFO
                || identity.st_dev != originalDevice || identity.st_ino != originalInode)
            throw new IOException("Native archive retirement identity changed");
        configureFlags(probe.getFileDescriptor(), OsConstants.O_RDONLY);
        closeOwned(anchor); // Only after the actual callback and same-inode probe.
        probeVerified = true;
    }
    private void retireOriginal() {
        // If native has not claimed the pathname, revoke it atomically before closure.
        synchronized (this) { if (!invoked) refused = true; }
        if (!invoked) {
            closeOwned(reader); closeOwned(anchor); noWriterProven = true; return;
        }
        // Keep the last reader for a late native open, even after output failure.
        final byte[] first = new byte[1];
        while (received == 0 && !callbackSeen) {
            try {
                final int count = read(first, 1);
                if (count > 0) received += count;
                if (count == 0) { problem(new IOException("Native archive EOF before callback")); awaitCallback(); break; }
            } catch (IOException | ErrnoException | RuntimeException error) {
                problem(new IOException("Native archive original reader retirement unavailable", error));
                awaitCallback(); break;
            }
        }
        Arrays.fill(first, (byte) 0);
        closeOwned(reader); awaitCallback();
        final byte[] residue = new byte[PIPE_BYTES];
        try {
            prepareProbe();
            while (true) {
                final int count = Os.read(probe.getFileDescriptor(), residue, 0,
                        Math.min(residue.length, Math.max(1, capacity - probeDrained)));
                if (count == 0) break;
                probeDrained += count;
                if (probeDrained > capacity) throw new IOException("Native archive residual bytes exceed original capacity");
            }
            noWriterProven = true;
        } catch (IOException | ErrnoException | RuntimeException error) {
            problem(new IOException("Original native archive writer retirement unproved", error)); quarantine();
        } finally { Arrays.fill(residue, (byte) 0); }
        closeOwned(probe);
    }
    private synchronized void awaitCallback() {
        while (!callbackSeen) {
            try { wait(); }
            catch (InterruptedException interrupted) { cancelled = true; }
        }
    }
    private void closeOwned(ParcelFileDescriptor descriptor) {
        if (descriptor == null) return;
        try { descriptor.close(); }
        catch (IOException error) { problem(error); }
        if (descriptor.getFileDescriptor().valid()) {
            problem(new IOException("Original native archive descriptor closure unproved")); quarantine();
        }
    }
    /** Fail-preserved original worker, with no replacement task/thread or elapsed refund. */
    private synchronized void quarantine() {
        while (true) {
            try { wait(); }
            catch (InterruptedException interrupted) { cancelled = true; }
        }
    }
    private static void offMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Archive ownership I/O on main");
    }
}
