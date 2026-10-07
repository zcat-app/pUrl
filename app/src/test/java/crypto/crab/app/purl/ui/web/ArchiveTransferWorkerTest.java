package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class ArchiveTransferWorkerTest {
    private static final byte[] BYTES = new byte[]{1, 2, 3, 4};

    @Test public void successClosesBothStreamsAndPreservesBytes() throws Exception {
        Input input = new Input(); Output output = new Output();
        ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input, () -> output);
        assertArrayEquals(BYTES, output.bytes.toByteArray());
        assertTrue(input.closed); assertTrue(output.closed); assertTrue(output.flushed);
    }

    @Test public void boundedImportRejectsOverflowClosesStreamsAndAcceptsExactLimit() throws Exception {
        Input input = new Input(); Output output = new Output();
        assertThrows(IOException.class, () -> ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(),
                () -> input, () -> output, BYTES.length - 1));
        assertTrue(input.closed); assertTrue(output.closed);
        assertTrue(output.bytes.size() < BYTES.length);
        Input exact = new Input(); Output target = new Output();
        ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> exact, () -> target, BYTES.length);
        assertArrayEquals(BYTES, target.bytes.toByteArray());
    }

    @Test public void readFailureClosesBothStreams() throws Exception {
        Input input = new Input(); input.failRead = true; Output output = new Output();
        try {
            ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input, () -> output);
            fail("Read failure must propagate");
        } catch (IOException expected) { assertEquals("read", expected.getMessage()); }
        assertTrue(input.closed); assertTrue(output.closed);
    }

    @Test public void failedDestinationOpenClosesInput() throws Exception {
        Input input = new Input();
        try {
            ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input,
                    () -> { throw new IOException("open"); });
            fail("Open failure must propagate");
        } catch (IOException expected) { assertEquals("open", expected.getMessage()); }
        assertTrue(input.closed);
    }

    @Test public void failedOutputCloseIsNotSuccessAndStillClosesInput() throws Exception {
        Input input = new Input(); Output output = new Output(); output.failClose = true;
        try {
            ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input, () -> output);
            fail("Close failure must propagate");
        } catch (IOException expected) { assertEquals("close", expected.getMessage()); }
        assertTrue(input.closed); assertTrue(output.closed);
    }

    @Test public void writeAndFlushFailuresCloseBothStreams() throws Exception {
        for (boolean failWrite : new boolean[]{true, false}) {
            Input input = new Input();
            Output output = new Output() {
                @Override public void write(int value) throws IOException {
                    if (failWrite) throw new IOException("write");
                    super.write(value);
                }
                @Override public void flush() throws IOException { throw new IOException("flush"); }
            };
            try {
                ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input, () -> output);
                fail("Write/flush failure must propagate");
            } catch (IOException expected) { assertEquals(failWrite ? "write" : "flush", expected.getMessage()); }
            assertTrue(input.closed); assertTrue(output.closed);
        }
    }

    @Test public void cancellationDuringInputOpenNeverOpensDestination() throws Exception {
        Input input = new Input(); AtomicBoolean destinationOpened = new AtomicBoolean();
        var operation = new ArchiveTransferWorker.Operation();
        try {
            ArchiveTransferWorker.copy(operation, () -> { operation.cancel(); return input; },
                    () -> { destinationOpened.set(true); return new Output(); });
            fail("Cancelled open must stop before destination");
        } catch (InterruptedIOException expected) { }
        assertFalse(destinationOpened.get()); assertTrue(input.closed);
    }

    @Test public void cancellationDuringReadNeverWritesReturnedBytes() throws Exception {
        var operation = new ArchiveTransferWorker.Operation();
        Input input = new Input() {
            @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                int count = super.read(bytes, offset, length); operation.cancel(); return count;
            }
        };
        Output output = new Output();
        try {
            ArchiveTransferWorker.copy(operation, () -> input, () -> output);
            fail("Cancelled read must stop before write");
        } catch (InterruptedIOException expected) { }
        assertEquals(0, output.bytes.size()); assertTrue(input.closed); assertTrue(output.closed);
    }

    @Test public void nullInputDoesNotOpenDestination() throws Exception {
        AtomicBoolean destinationOpened = new AtomicBoolean();
        try {
            ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> null,
                    () -> { destinationOpened.set(true); return new Output(); });
            fail("Missing input must fail");
        } catch (IOException expected) { }
        assertFalse(destinationOpened.get());
    }

    @Test public void nullOutputStillClosesInput() throws Exception {
        Input input = new Input();
        try {
            ArchiveTransferWorker.copy(new ArchiveTransferWorker.Operation(), () -> input, () -> null);
            fail("Missing output must fail");
        } catch (IOException expected) { }
        assertTrue(input.closed);
    }

    @Test(timeout = 5000) public void cancelledBlockedWorkerDoesNotAdmitMoreJobs() throws Exception {
        var worker = new ArchiveTransferWorker();
        var operation = new ArchiveTransferWorker.Operation();
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1), done = new CountDownLatch(1);
        AtomicBoolean secondRan = new AtomicBoolean();
        assertTrue(worker.submit(operation, () -> {
            started.countDown();
            // Models a provider that ignores interruption. The test always releases it.
            while (true) {
                try { release.await(); break; } catch (InterruptedException ignored) { }
            }
            done.countDown();
        }));
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS));
            operation.cancel();
            assertFalse(worker.submit(new ArchiveTransferWorker.Operation(), () -> secondRan.set(true)));
            assertFalse(secondRan.get());
        } finally { release.countDown(); }
        assertTrue(done.await(2, TimeUnit.SECONDS));
    }

    private static class Input extends InputStream {
        final ByteArrayInputStream bytes = new ByteArrayInputStream(BYTES);
        boolean closed, failRead;
        @Override public int read() throws IOException {
            if (failRead) throw new IOException("read");
            return bytes.read();
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (failRead) throw new IOException("read");
            return bytes.read(b, off, len);
        }
        @Override public void close() { closed = true; }
    }
    private static class Output extends OutputStream {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean closed, flushed, failClose;
        @Override public void write(int value) throws IOException { bytes.write(value); }
        @Override public void flush() throws IOException { flushed = true; }
        @Override public void close() throws IOException {
            closed = true;
            if (failClose) throw new IOException("close");
        }
    }
}
