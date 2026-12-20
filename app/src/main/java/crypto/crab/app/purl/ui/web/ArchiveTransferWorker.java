package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One provider job at a time, with no queue behind an uncooperative provider. */
final class ArchiveTransferWorker {
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new SynchronousQueue<>(), runnable -> {
                Thread thread = new Thread(runnable, "purl-archive-transfer");
                thread.setDaemon(true);
                return thread;
            });

    static final class Operation {
        private volatile boolean cancelled;
        private Thread thread;

        synchronized void cancel() {
            cancelled = true;
            if (thread != null) thread.interrupt();
        }

        boolean isCancelled() { return cancelled; }

        void check() throws InterruptedIOException {
            if (cancelled || Thread.currentThread().isInterrupted())
                throw new InterruptedIOException("Archive transfer cancelled");
        }
    }

    boolean submit(Operation operation, Runnable task) {
        try {
            executor.execute(() -> {
                synchronized (operation) { operation.thread = Thread.currentThread(); }
                try { task.run(); }
                finally {
                    synchronized (operation) { operation.thread = null; }
                    Thread.interrupted(); // Do not carry this operation's cancellation into another job.
                }
            });
            return true;
        } catch (RejectedExecutionException busy) {
            return false;
        }
    }

    static final class LimitExceeded extends IOException {LimitExceeded(){super("Source exceeds admitted size");}}
    interface Input { InputStream open() throws IOException; }
    interface Output { OutputStream open() throws IOException; }

    /** Own both streams, including when opening the second stream fails. */
    static void copy(Operation operation, Input source, Output destination) throws IOException {
        copy(operation, source, destination, Long.MAX_VALUE);
    }

    static final class Receipt {
        final long length;
        private final byte[] digest;
        Receipt(long length, byte[] digest) { this.length = length; this.digest = digest.clone(); }
        byte[] digest() { return digest.clone(); }
        void verify(ArchiveDocument document) throws IOException {
            verify(document.index.bytes, document.sourceDigest());
        }
        void verify(long expected, byte[] sha256) throws IOException {
            if (length != expected || !java.security.MessageDigest.isEqual(digest, sha256))
                throw new IOException("Archive identity changed");
        }
    }

    static Receipt hash(java.io.File source, long limit) throws IOException {
        return copy(new Operation(), () -> new java.io.FileInputStream(source), () -> new OutputStream() {
            @Override public void write(int value) {}
            @Override public void write(byte[] buffer, int offset, int count) {}
        }, limit);
    }

    /** Import bounds apply while reading, before any document is rendered or parsed. */
    static Receipt copy(Operation operation, Input source, Output destination, long limit) throws IOException {
        operation.check();
        byte[] buffer = new byte[32 * 1024];
        var digest = ArchiveWalk.sha256();
        long copied = 0;
        try (InputStream input = requireInput(source.open());
             OutputStream output = openDestination(operation, destination)) {
            int count;
            while (true) {
                operation.check();
                int want = limit - copied >= buffer.length ? buffer.length : (int)(limit - copied) + 1;
                count = input.read(buffer, 0, want);
                operation.check();
                if (count == -1) break;
                if (count <= 0 || count > want) throw new IOException("Invalid archive read");
                if (count > limit - copied) throw new LimitExceeded();
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
                copied += count;
            }
            operation.check();
            output.flush();
        } finally {
            java.util.Arrays.fill(buffer, (byte) 0);
        }
        operation.check(); // Close failures and cancellation cannot be reported as success.
        return new Receipt(copied, digest.digest());
    }

    private static OutputStream openDestination(Operation operation, Output destination) throws IOException {
        operation.check(); // A cancelled, blocked input open must not truncate a destination afterwards.
        return requireOutput(destination.open());
    }

    private static InputStream requireInput(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("No archive input stream");
        return stream;
    }

    private static OutputStream requireOutput(OutputStream stream) throws IOException {
        if (stream == null) throw new IOException("No archive output stream");
        return stream;
    }
}
