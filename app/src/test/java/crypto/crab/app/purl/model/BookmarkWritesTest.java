package crypto.crab.app.purl.model;

import static org.junit.Assert.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public final class BookmarkWritesTest {
    private final BookmarkWrites writes = new BookmarkWrites();

    @Test public void currentReadsProbeStorageAndPropagateFailures() {
        final var revision = writes.revision();
        final var reads = new AtomicInteger();
        for (int i=0; i<10; i++) assertTrue(writes.isCurrent(revision, () -> reads.incrementAndGet() > 0));
        assertEquals(10, reads.get());
        assertFalse(writes.isCurrent(revision, () -> false));
        assertThrows(AddressBookException.class, () -> writes.isCurrent(revision, () -> {
            throw new AddressBookException();
        }));
    }

    @Test public void aWriteCrossingTheReadInvalidatesItsResult() {
        final var revision = writes.revision();
        assertFalse(writes.isCurrent(revision, () -> {
            writes.run(() -> {});
            return true;
        }));
        assertFalse(writes.isCurrent(revision, () -> true));
    }

    @Test public void rollbackRetiresTheOldRevisionAndAllowsFreshReads() {
        final var revision = writes.revision();
        assertThrows(IllegalStateException.class, () -> writes.run(() -> {
            throw new IllegalStateException();
        }));
        assertNotSame(revision, writes.revision());
        assertTrue(writes.isCurrent(writes.revision(), () -> true));
    }

    @Test public void overlappingWritersNeverPublishAnIntermediateRevision() throws Exception {
        final var started = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var old = writes.revision();
        final var worker = new FutureTask<Void>(() -> writes.run(() -> {
            started.countDown();
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        }), null);
        new Thread(worker).start();
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertFalse(writes.isCurrent(old, () -> true));
            writes.run(() -> assertNull(writes.revision()));
            assertNull(writes.revision());
            assertFalse(writes.isCurrent(null, () -> true));
        } finally {
            release.countDown();
            worker.get(5, TimeUnit.SECONDS);
        }
        assertFalse(writes.isCurrent(old, () -> true));
        assertTrue(writes.isCurrent(writes.revision(), () -> true));
    }
}
