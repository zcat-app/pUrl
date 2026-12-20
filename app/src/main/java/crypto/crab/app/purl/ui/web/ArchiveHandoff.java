package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import crypto.crab.app.purl.model.ArchiveLimits;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Single native producer, single Library consumer. The callback only sees this
 * sink, never the client or its writer. A full block applies backpressure.
 * The monitor protects a memory copy only, never descriptor or Library I/O.
 */
final class ArchiveHandoff extends OutputStream {
    static final int BLOCK = 32 * 1024;
    // Two blocks plus collector scratch, digest and write workspace.
    static final long WORKSPACE = 128 * 1024L;

    interface Capture {
        /** Return only after actual native callback and writer retirement. */
        ArchiveTransferWorker.Receipt collect(ArchiveHandoff sink) throws IOException;
    }

    private final ArchiveTransferWorker.Operation operation;
    final ArchiveLimits limits;
    private final int maximum;
    private byte[] pending = new byte[BLOCK];
    private int used, accepted;
    private boolean closed, retired;
    private volatile boolean aborted;
    private IOException failure;
    private ArchiveTransferWorker.Receipt receipt;

    private ArchiveHandoff(ArchiveLimits limits, ArchiveTransferWorker.Operation operation) {
        this.limits = limits;
        this.maximum = limits.inputBytes;
        this.operation = operation;
    }

    /** Caller holds the workspace charge from before allocation through this return. */
    static ArchiveTransferWorker.Receipt transfer(ArchiveTransferWorker worker, ArchiveLimits limits,
            Capture capture, ArchiveTransferWorker.Output destination, ArchiveTransferWorker.Operation operation)
            throws IOException {
        operation.check();
        var bridge = new ArchiveHandoff(limits, operation);
        byte[] block = new byte[BLOCK];
        boolean submitted = false;
        try (var output = destination.open()) {
            if (output == null) throw new IOException("Missing Library writer");
            operation.check();
            submitted = worker.submit(operation, () -> bridge.produce(capture));
            if (!submitted) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.BUSY);
            try {
                var digest = ArchiveWalk.sha256();
                int total = 0;
                for (int n; (n = bridge.take(block)) != -1;) {
                    operation.check();
                    digest.update(block, 0, n);
                    output.write(block, 0, n);
                    total += n;
                }
                operation.check();
                if (total == 0) throw new IOException("Empty private capture");
                bridge.receipt.verify(total, digest.digest());
                output.flush();
            } finally {
                // A sink failure must unblock a full producer before even closing
                // the sink. Only collect's actual return releases its ownership.
                bridge.abortAndAwait();
            }
        } finally {
            if (!submitted) bridge.detach();
            Arrays.fill(block, (byte) 0);
        }
        operation.check();
        return bridge.receipt;
    }

    private void produce(Capture capture) {
        ArchiveTransferWorker.Receipt result = null;
        IOException problem = null;
        try {
            operation.check();
            result = capture.collect(this);
        } catch (IOException error) { problem = error; }
        catch (RuntimeException error) { problem = new IOException("Native capture unavailable", error); }
        finally {
            synchronized (this) {
                receipt = result;
                failure = problem;
                retired = true;
                notifyAll();
            }
        }
    }

    boolean cancelled() { return aborted || operation.isCancelled(); }
    synchronized boolean detached() { return pending == null; }

    @Override public synchronized void write(int value) throws IOException {
        checkWriter(1);
        while (used == BLOCK) pause();
        pending[used++] = (byte) value;
        accepted++;
        if (used == BLOCK) notifyAll();
    }

    @Override public synchronized void write(byte[] bytes, int off, int count) throws IOException {
        if (off < 0 || count < 0 || off > bytes.length - count) throw new IndexOutOfBoundsException();
        checkWriter(count);
        while (count > 0) {
            while (used == BLOCK) pause();
            int n = Math.min(BLOCK - used, count);
            System.arraycopy(bytes, off, pending, used, n);
            used += n;
            accepted += n;
            count -= n;
            off += n;
            if (used == BLOCK) notifyAll();
        }
    }

    private void checkWriter(int count) throws IOException {
        operation.check();
        if (aborted || closed || retired) throw new IOException("Private capture stopped");
        if (count > maximum - accepted)
            throw new ArchiveDocument.Limit(ArchiveDocument.Limit.Kind.SIZE, "Native archive output exceeds limit");
    }

    @Override public synchronized void close() {
        closed = true;
        notifyAll();
    }

    private synchronized int take(byte[] block) throws IOException {
        operation.check();
        while (used < BLOCK && !retired) pause();
        if (failure != null) throw failure;
        if (retired && (receipt == null || !closed)) throw new IOException("Unsealed private capture");
        if (used == 0) return -1;
        int n = used;
        System.arraycopy(pending, 0, block, 0, n);
        used = 0;
        notifyAll();
        return n;
    }

    private void pause() throws IOException {
        try { wait(100); } // Also observe cancellation from a different thread.
        catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Private capture interrupted");
        }
        operation.check();
        if (aborted) throw new IOException("Private capture stopped");
    }

    private synchronized void abortAndAwait() {
        aborted = true;
        notifyAll();
        boolean interrupted = false;
        while (!retired) {
            try { wait(); }
            catch (InterruptedException stopped) { interrupted = true; }
        }
        detach();
        if (interrupted) Thread.currentThread().interrupt();
    }

    private void detach() {
        Arrays.fill(pending, (byte) 0);
        pending = null;
    }
}
