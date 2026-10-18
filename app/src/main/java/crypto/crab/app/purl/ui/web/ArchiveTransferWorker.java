package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;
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
        final CompletableFuture<String> saved = new CompletableFuture<>();

        synchronized void cancel() {
            cancelled = true;
            saved.cancel(false);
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

    interface Input { InputStream open() throws IOException; }
    interface Output { OutputStream open() throws IOException; }

    /** Own both streams, including when opening the second stream fails. */
    static void copy(Operation operation, Input source, Output destination) throws IOException {
        copy(operation, source, destination, Long.MAX_VALUE);
    }

    /** Import bounds apply while reading, before any document is rendered or parsed. */
    static void copy(Operation operation, Input source, Output destination, long limit) throws IOException {
        operation.check();
        byte[] buffer = new byte[16 * 1024];
        try (InputStream input = requireInput(source.open());
             OutputStream output = openDestination(operation, destination)) {
            int count;
            long copied = 0;
            while (true) {
                operation.check();
                count = input.read(buffer);
                operation.check();
                if (count == -1) break;
                if (count > limit - copied) throw new IOException("Archive input exceeds limit");
                if (count != 0) output.write(buffer, 0, count);
                copied += count;
            }
            operation.check();
            output.flush();
        } finally {
            java.util.Arrays.fill(buffer, (byte) 0);
        }
        operation.check(); // Close failures and cancellation cannot be reported as success.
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
