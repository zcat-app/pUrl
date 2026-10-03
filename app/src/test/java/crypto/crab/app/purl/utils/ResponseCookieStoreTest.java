package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class ResponseCookieStoreTest {
    @Test public void acceptanceCallbackControlsAuthorityAndOffDisablesSubmission() throws Exception {
        final var backend = new FakeBackend();
        final var writer = new ResponseCookieStore.Writer(backend);
        assertTrue(write(writer));
        backend.result = false;
        assertFalse(write(writer));
        backend.accepting = false;
        assertFalse(write(writer));
        assertEquals(2, backend.submissions);
    }

    @Test public void timeoutKeepsOneSubmittedSlotOccupiedUntilItsLateCallback() throws Exception {
        final var backend = new FakeBackend();
        backend.complete = false;
        final var writer = new ResponseCookieStore.Writer(backend);
        fails(() -> writer.store("https://fixture.invalid", "sid=one", deadline(20)), "timeout");
        for (int i = 0; i < 10; i++) fails(() -> write(writer), "busy");
        assertEquals(1, backend.submissions);
        // Platform completion is uncancellable; it may persist that one write.
        // Its callback only releases the slot, never retries the failed request.
        backend.pending.accept(true);
        assertEquals(1, backend.submissions);
        backend.complete = true;
        assertTrue(write(writer));
        assertEquals(2, backend.submissions);
    }

    @Test public void queuedStartIsCancelledAtDeadlineAndCannotWriteAfterwards() throws Exception {
        final var backend = new FakeBackend();
        backend.runPosted = false;
        final var writer = new ResponseCookieStore.Writer(backend);
        fails(() -> writer.store("https://fixture.invalid", "sid=one", deadline(20)), "timeout");
        assertTrue(backend.removed);
        backend.posted.run(); // A dispatch already racing cancellation is also suppressed.
        assertEquals(0, backend.submissions);
        backend.runPosted = true;
        assertTrue(write(writer));
    }

    @Test public void deadlineAndMainThreadRejectionsNeverSubmitAndPlatformThrowReleasesSlot() throws Exception {
        final var backend = new FakeBackend();
        final var writer = new ResponseCookieStore.Writer(backend);
        fails(() -> writer.store("https://fixture.invalid", "sid=one", System.nanoTime() - 1), "timeout");
        backend.mainThread = true;
        fails(() -> write(writer), "worker");
        assertEquals(0, backend.submissions);
        backend.mainThread = false;
        backend.throwOnSet = true;
        fails(() -> write(writer), "failed");
        backend.throwOnSet = false;
        assertTrue(write(writer));
    }

    @Test public void sharedBatchDeadlineDoesNotResetAfterEachCookie() throws Exception {
        final var backend = new FakeBackend();
        final var writer = new ResponseCookieStore.Writer(backend);
        final long expiredBatch = System.nanoTime() - 1;
        for (int i = 0; i < 10; i++) {
            fails(() -> writer.store("https://fixture.invalid", "sid=one", expiredBatch), "timeout");
        }
        assertEquals(0, backend.submissions);
    }

    private interface Action { void run() throws IOException; }
    private static void fails(final Action action, final String message) throws Exception {
        try { action.run(); fail("Expected storage failure"); }
        catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains(message)); }
    }
    private static long deadline(final long millis) { return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis); }
    private static boolean write(final ResponseCookieStore.Writer writer) throws IOException {
        return writer.store("https://fixture.invalid", "sid=one", deadline(1000));
    }
    private static final class FakeBackend implements ResponseCookieStore.Backend {
        boolean accepting = true, complete = true, result = true, runPosted = true;
        boolean mainThread, removed, throwOnSet;
        int submissions;
        Runnable posted;
        Consumer<Boolean> pending;
        @Override public boolean isMainThread() { return mainThread; }
        @Override public boolean accepting() { return accepting; }
        @Override public boolean post(final Runnable task) { posted = task; if (runPosted) task.run(); return true; }
        @Override public void remove(final Runnable task) { removed = true; }
        @Override public void set(final String url, final String header, final Consumer<Boolean> callback) {
            submissions++;
            if (throwOnSet) throw new IllegalStateException("fixture");
            pending = callback;
            if (complete) callback.accept(result);
        }
    }
}
