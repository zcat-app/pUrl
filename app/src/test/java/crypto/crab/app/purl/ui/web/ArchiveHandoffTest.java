package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import crypto.crab.app.purl.model.ArchiveLimits;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class ArchiveHandoffTest {
    private static final ArchiveLimits LIMITS = ArchiveLimits.current();
    private final ArchiveTransferWorker worker = new ArchiveTransferWorker();
    private final ArchiveTransferWorker.Operation operation = new ArchiveTransferWorker.Operation();
    private final AtomicReference<ArchiveHandoff> bridge = new AtomicReference<>();

    private static ArchiveTransferWorker.Receipt seal(byte[] bytes) {
        return new ArchiveTransferWorker.Receipt(bytes.length, ArchiveWalk.sha256().digest(bytes));
    }

    private static void waitFor(CountDownLatch latch) throws Exception {
        assertTrue("fixture event", latch.await(5, TimeUnit.SECONDS));
    }

    private static void hold(CountDownLatch latch) throws IOException {
        boolean interrupted = false;
        try {
            for (;;) try {
                if (!latch.await(5, TimeUnit.SECONDS)) throw new IOException("fixture deadline");
                return;
            } catch (InterruptedException stopped) { interrupted = true; }
        } finally { if (interrupted) Thread.currentThread().interrupt(); }
    }

    private ArchiveTransferWorker.Receipt run(ArchiveHandoff.Capture capture, OutputStream output) throws IOException {
        return ArchiveHandoff.transfer(worker, LIMITS, sink -> {
            bridge.set(sink);
            return capture.collect(sink);
        }, () -> output, operation);
    }

    @Test public void spansNativeFramesAndFinalTailOnTheOriginalConsumerOnly() throws Exception {
        var owner = Thread.currentThread();
        byte[] source = new byte[5 * ArchiveHandoff.BLOCK + 13];
        new java.util.Random(71).nextBytes(source);
        var borrowed = new AtomicReference<byte[]>();
        var output = new ByteArrayOutputStream() {
            @Override public void write(byte[] bytes, int off, int count) {
                assertSame(owner, Thread.currentThread());
                assertTrue(count <= ArchiveHandoff.BLOCK);
                if (borrowed.get() == null) borrowed.set(bytes);
                assertSame(borrowed.get(), bytes);
                super.write(bytes, off, count);
            }
        };
        var receipt = run(sink -> {
            assertNotSame(owner, Thread.currentThread());
            try (sink) {
                sink.write(source[0]);
                sink.write(source, 1, 4096);
                sink.write(source, 4097, source.length - 4097);
            }
            return seal(source);
        }, output);
        assertArrayEquals(source, output.toByteArray());
        receipt.verify(source.length, ArchiveWalk.sha256().digest(source));
        assertArrayEquals(new byte[ArchiveHandoff.BLOCK], borrowed.get());
        assertTrue(bridge.get().detached());
        assertThrows(IOException.class, () -> bridge.get().write(1));
    }

    @Test public void blockedConsumerRetainsChargeAndNoReplacementWorkerOnBackpressure() throws Exception {
        var blocked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var stopped = new CountDownLatch(1);
        var closed = new AtomicBoolean();
        var task = new FutureTask<>(() -> run(sink -> {
            try (sink) {
                sink.write(new byte[4 * ArchiveHandoff.BLOCK]);
                throw new AssertionError("Producer ran past blocked consumer");
            } finally { stopped.countDown(); }
        }, new OutputStream() {
            @Override public void write(int value) { fail(); }
            @Override public void write(byte[] b, int off, int len) throws IOException {
                blocked.countDown();
                hold(release);
            }
            @Override public void close() { closed.set(true); }
        }));
        new Thread(task, "blocked-library").start();
        try {
            waitFor(blocked);
            assertFalse(bridge.get().detached());
            assertFalse(worker.submit(new ArchiveTransferWorker.Operation(), () -> fail("Queued replacement")));
            operation.cancel();
            waitFor(stopped);
            assertFalse(bridge.get().detached());
            assertFalse(task.isDone());
            assertFalse(closed.get());
        } finally { release.countDown(); }
        var failure = assertThrows(ExecutionException.class, () -> task.get(5, TimeUnit.SECONDS));
        assertTrue(failure.getCause() instanceof InterruptedIOException);
        assertTrue(closed.get());
        assertTrue(bridge.get().detached());
    }

    @Test public void interruptedConsumerWaitsForRealRetirementEvenAfterSinkFailure() throws Exception {
        var stopped = new CountDownLatch(1);
        var retired = new CountDownLatch(1);
        var closed = new AtomicBoolean();
        var interrupted = new AtomicBoolean();
        var task = new FutureTask<>(() -> {
            try {
                return run(sink -> {
                    try (sink) { sink.write(new byte[4 * ArchiveHandoff.BLOCK]); }
                    finally { stopped.countDown(); hold(retired); }
                    throw new AssertionError();
                }, new OutputStream() {
                    @Override public void write(int value) throws IOException { throw new IOException("Library refused"); }
                    @Override public void close() { closed.set(true); }
                });
            } finally { interrupted.set(Thread.currentThread().isInterrupted()); }
        });
        var consumer = new Thread(task, "interrupted-library");
        consumer.start();
        try {
            waitFor(stopped);
            consumer.interrupt();
            assertFalse(task.isDone());
            assertFalse(bridge.get().detached());
            assertFalse(closed.get());
            assertFalse(worker.submit(new ArchiveTransferWorker.Operation(), () -> fail("Queued replacement")));
        } finally { retired.countDown(); }
        var error = assertThrows(ExecutionException.class, () -> task.get(5, TimeUnit.SECONDS));
        assertEquals("Library refused", error.getCause().getMessage());
        assertTrue(interrupted.get());
        assertTrue(closed.get());
        assertTrue(bridge.get().detached());
    }

    @Test public void interruptWhileWaitingForDataFencesLateProducerAndRestoresInterrupt() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var task = new FutureTask<>(() -> {
            try {
                return run(sink -> {
                    started.countDown();
                    hold(release);
                    try (sink) { sink.write(123); }
                    throw new AssertionError();
                }, new ByteArrayOutputStream());
            } finally { interrupted.set(Thread.currentThread().isInterrupted()); }
        });
        var consumer = new Thread(task, "waiting-library");
        consumer.start();
        try {
            waitFor(started);
            consumer.interrupt();
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (!bridge.get().cancelled() && System.nanoTime() < until) Thread.sleep(5);
            assertTrue(bridge.get().cancelled());
            assertFalse(bridge.get().detached());
            assertFalse(task.isDone());
        } finally { release.countDown(); }
        var error = assertThrows(ExecutionException.class, () -> task.get(5, TimeUnit.SECONDS));
        assertTrue(error.getCause() instanceof InterruptedIOException);
        assertTrue(interrupted.get());
        assertTrue(bridge.get().detached());
    }

    @Test public void rejectsWrongDigest() {
        assertThrows(IOException.class, () -> run(sink -> {
            try (sink) { sink.write(1); }
            return seal(new byte[]{2});
        }, new ByteArrayOutputStream()));
        assertTrue(bridge.get().detached());
    }

    @Test public void rejectsMissingNativeSinkClose() {
        assertThrows(IOException.class, () -> run(sink -> {
            sink.write(1);
            return seal(new byte[]{1});
        }, new ByteArrayOutputStream()));
        assertTrue(bridge.get().detached());
    }

    @Test public void retainsTypedOverflowAfterExactOrdinaryLimit() {
        var error = assertThrows(ArchiveDocument.Limit.class, () -> run(sink -> {
            byte[] frame = new byte[ArchiveHandoff.BLOCK];
            try (sink) {
                for (int offset = 0; offset < LIMITS.inputBytes; offset += frame.length) sink.write(frame);
                sink.write(1);
            }
            throw new AssertionError();
        }, new OutputStream() {
            @Override public void write(int value) { fail(); }
            @Override public void write(byte[] b, int off, int n) {}
        }));
        assertEquals(ArchiveDocument.Limit.Kind.SIZE, error.kind);
        assertTrue(bridge.get().detached());
    }

    @Test public void sinkCloseFailureCannotProduceSuccess() {
        var error = assertThrows(IOException.class, () -> run(sink -> {
            try (sink) { sink.write(1); }
            return seal(new byte[]{1});
        }, new ByteArrayOutputStream() {
            @Override public void close() throws IOException { throw new IOException("failed close"); }
        }));
        assertEquals("failed close", error.getMessage());
        assertTrue(bridge.get().detached());
    }
}
