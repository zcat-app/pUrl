package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import crypto.crab.app.purl.model.ArchiveLimits;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class DirectExtractionDeadlineTest {
    private static final long NS_PER_MS = 1_000_000L;
    private static final long CAPTURE_NS = DirectExtractionDeadline.CAPTURE_TIMEOUT_MS * NS_PER_MS;
    private static final long PREP_NS = DirectExtractionDeadline.PREPARE_TIMEOUT_MS * NS_PER_MS;

    private static final class FakeClock implements DirectExtractionDeadline.Clock {
        long now;
        FakeClock(long start) { this.now = start; }
        @Override public long nowNanos() { return now; }
        void advanceNanos(long delta) { now += delta; }
        void advanceMs(long ms) { now += ms * NS_PER_MS; }
    }

    private static final class ManualTask implements ScheduledFuture<Object> {
        final Runnable task;
        final long delayNanos;
        boolean cancelled;
        boolean done;
        ManualTask(Runnable task, long delayNanos) { this.task = task; this.delayNanos = delayNanos; }
        void fire() { if (!cancelled) { done = true; task.run(); } }
        @Override public long getDelay(TimeUnit unit) { return unit.convert(delayNanos, TimeUnit.NANOSECONDS); }
        @Override public int compareTo(Delayed other) { return Long.compare(delayNanos, other.getDelay(TimeUnit.NANOSECONDS)); }
        @Override public boolean cancel(boolean mayInterruptIfRunning) {
            if (done) return false;
            cancelled = true;
            return true;
        }
        @Override public boolean isCancelled() { return cancelled; }
        @Override public boolean isDone() { return done || cancelled; }
        @Override public Object get() { return null; }
        @Override public Object get(long timeout, TimeUnit unit) { return null; }
    }

    private static final class FakeScheduler implements DirectExtractionDeadline.Scheduler {
        final List<ManualTask> tasks = new ArrayList<>();
        @Override public ScheduledFuture<?> schedule(Runnable task, long delayNanos) {
            final var entry = new ManualTask(task, delayNanos);
            tasks.add(entry);
            return entry;
        }
        ManualTask last() { return tasks.get(tasks.size() - 1); }
    }

    @Test public void phase1ExactBoundaryTransitionsBefore30sAndFailsClosedAt30s() {
        final var clock = new FakeClock(1_000_000L);
        final var scheduler = new FakeScheduler();
        final var expirations = new AtomicInteger();
        final var deadline = new DirectExtractionDeadline(clock, scheduler, 30_000L, 60_000L);
        deadline.arm(expirations::incrementAndGet);
        assertEquals(CAPTURE_NS, scheduler.last().delayNanos);

        // 1 ns before 30s capture deadline transitions cleanly into Phase 2.
        clock.advanceNanos(CAPTURE_NS - 1L);
        assertFalse(deadline.isStopped());
        assertTrue(deadline.markReceiptSealedAndVerified());
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, deadline.phase());
        assertEquals(0, expirations.get());
        assertTrue("Phase 1 watchdog must be cancelled on transition", scheduler.tasks.get(0).cancelled);
        assertEquals(PREP_NS, scheduler.last().delayNanos);
        assertEquals(29_999L, deadline.captureElapsedMs());

        // Separate instance at exact 30s boundary fails closed and refuses transition.
        final var clock2 = new FakeClock(5_000_000L);
        final var scheduler2 = new FakeScheduler();
        final var expirations2 = new AtomicInteger();
        final var deadline2 = new DirectExtractionDeadline(clock2, scheduler2, 30_000L, 60_000L);
        deadline2.arm(expirations2::incrementAndGet);
        clock2.advanceNanos(CAPTURE_NS);
        assertFalse(deadline2.markReceiptSealedAndVerified());
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, deadline2.phase());
        assertEquals(DirectExtractionDeadline.Phase.CAPTURE, deadline2.expiredPhase());
        assertTrue(deadline2.isExpired());
        assertTrue(deadline2.isStopped());
        assertEquals(1, expirations2.get());
        assertFalse(deadline2.admitHandoff());
    }

    @Test public void phase2ExactBoundaryAdmitsBefore60sAndFailsClosedAt60sWithoutQueueExtension() {
        final var clock = new FakeClock(10_000_000L);
        final var scheduler = new FakeScheduler();
        final var expirations = new AtomicInteger();
        final var deadline = new DirectExtractionDeadline(clock, scheduler, 30_000L, 60_000L);
        // Simulate 4s queue delay before arming: must NOT extend Phase 1 beyond start + 30s.
        clock.advanceMs(4_000L);
        deadline.arm(expirations::incrementAndGet);
        assertEquals(26_000L * NS_PER_MS, scheduler.last().delayNanos);

        // Receipt seals at t=24s; Phase 2 must end at exactly t=84s.
        clock.advanceMs(20_000L);
        assertTrue(deadline.markReceiptSealedAndVerified());
        assertEquals(24_000L, deadline.captureElapsedMs());
        assertEquals(PREP_NS, scheduler.last().delayNanos);

        // 1 ns before 60s preparation deadline admits handoff and cancels watchdog.
        clock.advanceNanos(PREP_NS - 1L);
        assertFalse(deadline.isStopped());
        assertTrue(deadline.admitHandoff());
        assertEquals(DirectExtractionDeadline.Phase.COMPLETED, deadline.phase());
        assertEquals(59_999L, deadline.preparationElapsedMs());
        assertTrue(scheduler.last().cancelled);
        assertEquals(0, expirations.get());

        // Separate instance: preparation finishes at +59s, main queue delays 1s -> exact 60s -> fail closed.
        final var clock2 = new FakeClock(20_000_000L);
        final var scheduler2 = new FakeScheduler();
        final var expirations2 = new AtomicInteger();
        final var deadline2 = new DirectExtractionDeadline(clock2, scheduler2, 30_000L, 60_000L);
        deadline2.arm(expirations2::incrementAndGet);
        clock2.advanceMs(24_000L);
        assertTrue(deadline2.markReceiptSealedAndVerified());
        clock2.advanceMs(59_000L);
        assertFalse(deadline2.isStopped()); // Worker finished at 59s.
        clock2.advanceMs(1_000L); // Main queue delayed 1s -> now at exact 60s boundary.
        assertFalse(deadline2.admitHandoff());
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, deadline2.phase());
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, deadline2.expiredPhase());
        assertEquals(1, expirations2.get());
    }

    @Test public void staleDuplicateAndOutOfOrderCallbacksNeverExtendOrPublish() {
        final var clock = new FakeClock(0L);
        final var scheduler = new FakeScheduler();
        final var expirations = new AtomicInteger();
        final var deadline = new DirectExtractionDeadline(clock, scheduler, 30_000L, 60_000L);
        deadline.arm(expirations::incrementAndGet);
        final var phase1Task = scheduler.last();

        // Cannot publish before receipt is sealed and verified.
        assertFalse(deadline.admitHandoff());
        assertEquals(DirectExtractionDeadline.Phase.CAPTURE, deadline.phase());

        clock.advanceMs(10_000L);
        assertTrue(deadline.markReceiptSealedAndVerified());
        final var phase2Task = scheduler.last();

        // Stale Phase 1 watchdog firing after Phase 2 started must NOT expire Phase 2.
        clock.advanceMs(25_000L); // t=35s (>30s capture, only 25s into 60s prep).
        phase1Task.task.run(); // Simulate already-dequeued Phase 1 watchdog racing transition.
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, deadline.phase());
        assertEquals(0, expirations.get());

        // Duplicate receipt seal callback must NOT reset/extend the 60s preparation budget.
        assertFalse(deadline.markReceiptSealedAndVerified());
        assertEquals(2, scheduler.tasks.size());

        // Advance past original 10s + 60s = 70s (35s + 35s = 70s): Phase 2 expires on schedule.
        clock.advanceMs(35_000L);
        phase2Task.fire();
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, deadline.phase());
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, deadline.expiredPhase());
        assertEquals(1, expirations.get());

        // Late handoff and late receipt seal cannot revive expired deadline; onExpire fires once.
        assertFalse(deadline.admitHandoff());
        assertFalse(deadline.markReceiptSealedAndVerified());
        assertEquals(1, expirations.get());
    }

    @Test public void cancellationStopsWatchdogAndBlocksAllLaterTransitions() {
        for (final boolean cancelInPhase2 : new boolean[]{false, true}) {
            final var clock = new FakeClock(500L);
            final var scheduler = new FakeScheduler();
            final var expirations = new AtomicInteger();
            final var deadline = new DirectExtractionDeadline(clock, scheduler, 30_000L, 60_000L);
            deadline.arm(expirations::incrementAndGet);
            if (cancelInPhase2) {
                clock.advanceMs(5_000L);
                assertTrue(deadline.markReceiptSealedAndVerified());
            }
            deadline.cancel();
            assertEquals(DirectExtractionDeadline.Phase.CANCELLED, deadline.phase());
            assertTrue(deadline.isStopped());
            assertFalse(deadline.isExpired());
            assertTrue(scheduler.last().cancelled);
            clock.advanceMs(120_000L);
            assertFalse(deadline.markReceiptSealedAndVerified());
            assertFalse(deadline.admitHandoff());
            assertEquals(0, expirations.get());
        }
    }

    @Test public void monotonicWraparoundAcrossLongMaxValuePreservesExactBounds() {
        final var clock = new FakeClock(Long.MAX_VALUE - 5_000L * NS_PER_MS);
        final var scheduler = new FakeScheduler();
        final var expirations = new AtomicInteger();
        final var deadline = new DirectExtractionDeadline(clock, scheduler, 30_000L, 60_000L);
        deadline.arm(expirations::incrementAndGet);

        // Advances past Long.MAX_VALUE into negative long values: still 20s < 30s.
        clock.advanceMs(20_000L);
        assertFalse(deadline.isStopped());
        assertTrue(deadline.markReceiptSealedAndVerified());
        assertEquals(20_000L, deadline.captureElapsedMs());

        clock.advanceMs(59_999L);
        assertFalse(deadline.isStopped());
        clock.advanceMs(1L);
        assertFalse(deadline.admitHandoff());
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, deadline.phase());
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, deadline.expiredPhase());
        assertEquals(1, expirations.get());
    }

    @Test public void realWatchdogFailsClosedOffMainEvenWhenCallerBlockedAndAbortsArchiveHandoff() throws Exception {
        // Phase 1 real watchdog expiry aborts a stalled ArchiveHandoff while caller thread is blocked.
        final var worker = new ArchiveTransferWorker();
        final var operation = new ArchiveTransferWorker.Operation();
        final var entered = new CountDownLatch(1);
        final var expired = new CountDownLatch(1);
        final var expiryThread = new AtomicReference<Thread>();
        final var mainThread = Thread.currentThread();

        final var deadline = new DirectExtractionDeadline(System::nanoTime, 80L, 5_000L);
        deadline.arm(() -> {
            expiryThread.set(Thread.currentThread());
            operation.cancel();
            expired.countDown();
        });

        final var task = new FutureTask<>(() -> ArchiveHandoff.transfer(worker, ArchiveLimits.current(), sink -> {
            entered.countDown();
            while (!operation.isCancelled() && !deadline.isStopped()) {
                try { Thread.sleep(10); }
                catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Capture interrupted");
                }
            }
            throw new InterruptedIOException("Capture expired");
        }, ByteArrayOutputStream::new, operation));
        final var consumer = new Thread(task, "test-private-library");
        consumer.start();

        assertTrue(entered.await(5, TimeUnit.SECONDS));
        // Simulate blocked main thread waiting on an external latch: watchdog must fire off-main.
        assertTrue("Watchdog must expire off-main while caller is blocked", expired.await(5, TimeUnit.SECONDS));
        assertNotSame(mainThread, expiryThread.get());
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, deadline.phase());
        assertEquals(DirectExtractionDeadline.Phase.CAPTURE, deadline.expiredPhase());
        assertFalse(deadline.markReceiptSealedAndVerified());
        assertFalse(deadline.admitHandoff());

        final var failure = assertThrows(ExecutionException.class, () -> task.get(5, TimeUnit.SECONDS));
        assertTrue(failure.getCause() instanceof IOException);

        // Phase 2 real watchdog expiry also fires off-main when caller is blocked.
        final var prepExpired = new CountDownLatch(1);
        final var prepExpiryThread = new AtomicReference<Thread>();
        final var prepDeadline = new DirectExtractionDeadline(System::nanoTime, 5_000L, 80L);
        prepDeadline.arm(() -> {
            prepExpiryThread.set(Thread.currentThread());
            prepExpired.countDown();
        });
        assertTrue(prepDeadline.markReceiptSealedAndVerified());
        assertTrue("Phase 2 watchdog must expire off-main", prepExpired.await(5, TimeUnit.SECONDS));
        assertNotSame(mainThread, prepExpiryThread.get());
        assertEquals(DirectExtractionDeadline.Phase.EXPIRED, prepDeadline.phase());
        assertEquals(DirectExtractionDeadline.Phase.PREPARATION, prepDeadline.expiredPhase());
        assertFalse(prepDeadline.admitHandoff());
    }
}
