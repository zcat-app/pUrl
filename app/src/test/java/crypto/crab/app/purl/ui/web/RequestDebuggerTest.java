package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** P-029: queue order, targeted decisions, release and cancellation of paused requests. */
public class RequestDebuggerTest {
    private final AtomicInteger changes = new AtomicInteger();
    private final RequestDebugger debugger = new RequestDebugger(changes::incrementAndGet);
    private final List<Thread> threads = new ArrayList<>();

    @After public void tearDown() throws InterruptedException {
        debugger.run();
        for (final var thread : threads) thread.join(2000);
    }

    /** Runs one checkpoint on its own thread and reports its decision. */
    private BlockingQueue<RequestDebugger.Decision> checkpoint(final Object owner, final String label, final AtomicBoolean current) {
        return checkpoint(owner, label, false, current);
    }

    private BlockingQueue<RequestDebugger.Decision> checkpoint(final Object owner, final String label,
                                                               final boolean sent, final AtomicBoolean current) {
        final BlockingQueue<RequestDebugger.Decision> result = new ArrayBlockingQueue<>(1);
        final var thread = new Thread(() -> {
            try { result.add(debugger.await(owner, label, sent, 0L, current::get)); }
            catch (InterruptedException ignored) { }
        });
        threads.add(thread);
        thread.start();
        return result;
    }

    private void awaitPending(final int count) throws InterruptedException {
        final long deadline = System.currentTimeMillis() + 2000;
        while (debugger.pendingCount() != count && System.currentTimeMillis() < deadline) Thread.sleep(5);
        assertEquals(count, debugger.pendingCount());
    }

    @Test public void notPausingContinuesImmediately() throws InterruptedException {
        assertEquals(RequestDebugger.Decision.CONTINUE,
                debugger.await(new Object(), "GET a", false, 0, () -> true));
        assertEquals(0, debugger.pendingCount());
    }

    @Test public void stepAndDropActOnTheOldestRequestOnly() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final var first = checkpoint(new Object(), "GET first", current);
        awaitPending(1);
        final var second = checkpoint(new Object(), "GET second", current);
        awaitPending(2);
        assertEquals("GET first", debugger.head().label);
        assertTrue(debugger.drop());
        assertEquals(RequestDebugger.Decision.DROP, first.poll(2, TimeUnit.SECONDS));
        assertNull("The other request is untouched", second.poll(200, TimeUnit.MILLISECONDS));
        awaitPending(1);
        assertEquals("GET second", debugger.head().label);
        assertTrue(debugger.step());
        assertEquals(RequestDebugger.Decision.CONTINUE, second.poll(2, TimeUnit.SECONDS));
        awaitPending(0);
        assertFalse("Nothing left to decide", debugger.step());
    }

    @Test public void steppedRequestKeepsItsPlaceAtItsNextCheckpoint() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final Object older = new Object();
        final var olderFirst = checkpoint(older, "GET older #1", current);
        awaitPending(1);
        final var newer = checkpoint(new Object(), "GET newer #1", current);
        awaitPending(2);
        assertTrue(debugger.step());
        assertEquals(RequestDebugger.Decision.CONTINUE, olderFirst.poll(2, TimeUnit.SECONDS));
        awaitPending(1);
        // The older request reaches its next checkpoint after the newer one paused: it is still first.
        final var olderSecond = checkpoint(older, "GET older #2", current);
        awaitPending(2);
        assertEquals("GET older #2", debugger.head().label);
        assertTrue(debugger.drop());
        assertEquals(RequestDebugger.Decision.DROP, olderSecond.poll(2, TimeUnit.SECONDS));
        assertNull(newer.poll(200, TimeUnit.MILLISECONDS));
    }

    @Test public void responsePauseRetainsItsSentFlag() throws InterruptedException {
        debugger.setPausing(true);
        final var response = checkpoint(new Object(), "POST sent", true, new AtomicBoolean(true));
        awaitPending(1);
        final var pause = debugger.head();
        assertTrue(pause.sent);
        final var dropped = debugger.dropOldest();
        assertSame("Feedback uses the exact dropped pause", pause, dropped);
        assertTrue(dropped.sent);
        assertEquals(RequestDebugger.Decision.DROP, response.poll(2, TimeUnit.SECONDS));
    }

    @Test public void identicalLabelsStillHaveIndependentDecisions() throws InterruptedException {
        debugger.setPausing(true);
        final var first = checkpoint(new Object(), "GET same", new AtomicBoolean(true));
        awaitPending(1);
        final var named = debugger.head();
        final var second = checkpoint(new Object(), "GET same", new AtomicBoolean(true));
        awaitPending(2);
        assertSame(named, debugger.dropOldest());
        assertEquals(RequestDebugger.Decision.DROP, first.poll(2, TimeUnit.SECONDS));
        assertNull("Matching display text must not target the other owner", second.poll(200, TimeUnit.MILLISECONDS));
        assertFalse(debugger.drop(named));
        assertTrue(debugger.step());
        assertEquals(RequestDebugger.Decision.CONTINUE, second.poll(2, TimeUnit.SECONDS));
    }

    @Test public void retirementAfterStepWinsBeforeContinuation() throws InterruptedException {
        assertRetirementWins(false);
    }

    @Test public void retirementAfterRunWinsBeforeContinuation() throws InterruptedException {
        assertRetirementWins(true);
    }

    /** The real scope retires after the decision but before the request consumes it. */
    private void assertRetirementWins(final boolean runAll) throws InterruptedException {
        final var published = new CountDownLatch(1);
        final var continueWaiter = new CountDownLatch(1);
        final var firstChange = new AtomicBoolean(true);
        final var failure = new AtomicReference<Throwable>();
        final var testThread = Thread.currentThread();
        final var queue = new RequestDebugger(() -> {
            if (Thread.currentThread() != testThread && firstChange.compareAndSet(true, false)) {
                published.countDown();
                try { assertTrue("Test did not release request", continueWaiter.await(5, TimeUnit.SECONDS)); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
            }
        });
        final var scope = new ViewerRequestScope(Runnable::run);
        final var old = scope.beginRequest();
        final BlockingQueue<RequestDebugger.Decision> result = new ArrayBlockingQueue<>(1);
        queue.setPausing(true);
        final var waiter = new Thread(() -> {
            try { result.add(queue.await(old, "GET same", false, 0, old::isCurrent)); }
            catch (Throwable thrown) { failure.set(thrown); }
        });
        waiter.start();
        try {
            assertTrue("Request did not publish its pause", published.await(2, TimeUnit.SECONDS));
            if (runAll) queue.run(); else assertTrue(queue.step());
            scope.replaceWork();
            continueWaiter.countDown();
            assertEquals("Retirement overrides an unconsumed CONTINUE", RequestDebugger.Decision.DROP,
                    result.poll(2, TimeUnit.SECONDS));
            assertNull(failure.get());
            assertFalse(old.isCurrent());
            final var fresh = scope.beginRequest();
            assertTrue(fresh.isCurrent());
            queue.run();
            assertEquals(RequestDebugger.Decision.CONTINUE,
                    queue.await(fresh, "GET same", false, 0, fresh::isCurrent));
            fresh.finish();
        } finally {
            continueWaiter.countDown();
            scope.close();
            queue.run();
            waiter.join(2000);
            assertFalse("Request thread leaked", waiter.isAlive());
        }
    }

    @Test public void runReleasesAllAndStopsPausing() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final var a = checkpoint(new Object(), "GET a", current);
        final var b = checkpoint(new Object(), "GET b", current);
        awaitPending(2);
        debugger.run();
        assertEquals(RequestDebugger.Decision.CONTINUE, a.poll(2, TimeUnit.SECONDS));
        assertEquals(RequestDebugger.Decision.CONTINUE, b.poll(2, TimeUnit.SECONDS));
        assertFalse(debugger.isPausing());
        assertEquals(RequestDebugger.Decision.CONTINUE, debugger.await(new Object(), "GET c", false, 0, () -> true));
    }

    @Test public void debugOffReleasesLikeRun() throws InterruptedException {
        debugger.setPausing(true);
        final var a = checkpoint(new Object(), "GET a", new AtomicBoolean(true));
        awaitPending(1);
        debugger.setPausing(false);
        assertEquals(RequestDebugger.Decision.CONTINUE, a.poll(2, TimeUnit.SECONDS));
    }

    @Test public void invalidatedWorkIsDroppedWhenWoken() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final var a = checkpoint(new Object(), "GET a", current);
        awaitPending(1);
        current.set(false);
        debugger.wake();
        assertEquals(RequestDebugger.Decision.DROP, a.poll(2, TimeUnit.SECONDS));
        awaitPending(0);
        assertEquals("Already invalid work never pauses", RequestDebugger.Decision.DROP,
                debugger.await(new Object(), "GET b", false, 0, current::get));
    }

    @Test public void invalidatedWorkIsNeverStepped() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final var a = checkpoint(new Object(), "GET a", current);
        awaitPending(1);
        current.set(false);
        assertFalse("An invalidated pause is no STEP target", debugger.step());
        debugger.wake();
        assertEquals(RequestDebugger.Decision.DROP, a.poll(2, TimeUnit.SECONDS));
    }

    @Test public void promptDropTargetsTheNamedPauseOnly() throws InterruptedException {
        debugger.setPausing(true);
        final var current = new AtomicBoolean(true);
        final var a = checkpoint(new Object(), "GET a", current);
        awaitPending(1);
        final var named = debugger.head();
        final var b = checkpoint(new Object(), "GET b", current);
        awaitPending(2);
        assertTrue(debugger.step()); // a continues; the prompt still names a's ended pause
        assertEquals(RequestDebugger.Decision.CONTINUE, a.poll(2, TimeUnit.SECONDS));
        awaitPending(1);
        assertFalse("A prompt for an ended pause cannot drop another request", debugger.drop(named));
        assertFalse(debugger.isPaused(named));
        final var bPause = debugger.head();
        assertTrue(debugger.drop(bPause));
        assertEquals(RequestDebugger.Decision.DROP, b.poll(2, TimeUnit.SECONDS));
    }

    /** Invalidated pauses leave the queue: STEP/DROP and the count skip them even before they exit. */
    @Test public void invalidatedPausesAreNotTargetsWhileLeaving() throws InterruptedException {
        debugger.setPausing(true);
        final var old = new AtomicBoolean(true);
        final var oldPage = checkpoint(new Object(), "GET old", old);
        awaitPending(1);
        final var fresh = checkpoint(new Object(), "GET new", new AtomicBoolean(true));
        awaitPending(2);
        old.set(false); // invalidated, not yet woken
        assertEquals(1, debugger.pendingCount());
        assertEquals("GET new", debugger.head().label);
        assertTrue(debugger.step());
        assertEquals("STEP went to the live request", RequestDebugger.Decision.CONTINUE, fresh.poll(2, TimeUnit.SECONDS));
        debugger.wake();
        assertEquals(RequestDebugger.Decision.DROP, oldPage.poll(2, TimeUnit.SECONDS));
    }

    /**
     * Structural check: no decision means no release (the class has no timed wait; this bounded
     * observation would not by itself catch a long timeout).
     */
    @Test public void pausedRequestIsNeverReleasedByElapsedTime() throws InterruptedException {
        debugger.setPausing(true);
        final var a = checkpoint(new Object(), "GET a", new AtomicBoolean(true));
        awaitPending(1);
        final var head = debugger.head();
        assertNull("No decision means no release", a.poll(1500, TimeUnit.MILLISECONDS));
        assertSame(head, debugger.head());
        assertTrue(changes.get() > 0);
    }
}
