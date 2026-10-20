package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public final class I2pClientDisposalsTest {
    @Test public void originalMembershipSurvivesWorkerSuccessUntilExactMainReceipt() throws Exception {
        final var h = new Harness(); final var task = h.add();
        h.disposals.drain(); h.disposals.drain();
        assertEquals(1, h.worker.size()); assertEquals(1, h.members.size());
        h.work();
        assertEquals(List.of("cancel", "evict"), h.operations);
        assertEquals("DISPOSED", task.state()); assertEquals(1, h.members.size());
        assertEquals(0, h.releases); assertEquals(1, h.main.size());
        h.complete();
        assertTrue(task.released()); assertEquals("RELEASED", task.state());
        assertEquals(0, h.members.size()); assertEquals(1, h.releases);
        assertEquals(1, h.changes); assertTrue(h.worker.isEmpty());
    }

    @Test public void throwingCancelStillAttemptsEvictionButNeverReleasesOrRetries() throws Exception {
        final var h = new Harness();
        final var task = h.add(() -> { h.offMain(); throw new IllegalStateException("private message"); }, h::evict);
        h.disposals.drain(); h.work(); h.complete();
        assertEquals(List.of("evict"), h.operations); assertEquals(1, h.failures);
        assertEquals(1, h.members.size()); assertFalse(task.released()); assertEquals("FAILED", task.state());
        assertEquals("java.lang.IllegalStateException", task.failureClass());
        for (int i = 0; i < 10; i++) h.disposals.drain();
        assertTrue(h.worker.isEmpty()); assertEquals(0, h.releases);
    }

    @Test public void throwingEvictionRetainsOriginalMemberAndDoesNotHideBehindCancellation() throws Exception {
        final var h = new Harness();
        final var task = h.add(h::cancel, () -> { h.offMain(); throw new AssertionError("synthetic close failure"); });
        h.disposals.drain(); h.work(); h.complete();
        assertEquals(List.of("cancel"), h.operations); assertEquals(1, h.failures);
        assertEquals(1, h.members.size()); assertFalse(task.released());
        assertEquals("java.lang.AssertionError", task.failureClass()); assertTrue(h.worker.isEmpty());
    }

    @Test public void blockedOriginalDisposalDoesNotAccumulateJobsOrReleaseAnotherOwner() throws Exception {
        final var h = new Harness(); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var first = h.add(() -> {
            h.offMain(); entered.countDown();
            try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
            catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
        }, h::evict);
        final var second = h.add(); h.disposals.drain();
        final var original = h.start(h.worker.remove());
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            for (int i = 0; i < 10; i++) h.disposals.drain();
            assertTrue(h.worker.isEmpty()); assertTrue(h.main.isEmpty());
            assertEquals(2, h.members.size()); assertFalse(first.released()); assertTrue(second.available());
        } finally { release.countDown(); original.join(3000); assertFalse(original.isAlive()); }
        h.complete(); assertEquals(1, h.members.size()); assertEquals(1, h.worker.size());
        h.work(); h.complete(); assertTrue(second.released()); assertEquals(2, h.releases);
    }

    @Test public void duplicateWorkerAndMainDeliveriesCannotDisposeOrReleaseTwice() throws Exception {
        final var h = new Harness(); final var task = h.add(); h.disposals.drain();
        final var work = h.worker.remove(); h.run(work); h.run(work);
        assertEquals(List.of("cancel", "evict"), h.operations); assertEquals(2, h.main.size());
        final var completion = h.main.remove(); completion.run(); completion.run(); h.complete();
        assertTrue(task.released()); assertEquals(1, h.releases); assertEquals(1, h.changes);
    }

    @Test public void staleFirstReceiptCannotReleaseTheNextOriginalOwner() throws Exception {
        final var h = new Harness(); final var first = h.add(); final var second = h.add();
        h.disposals.drain(); h.work(); final var old = h.main.remove(); old.run();
        assertTrue(first.released()); assertFalse(second.released()); assertEquals(1, h.worker.size());
        old.run(); assertEquals(1, h.members.size()); assertEquals(1, h.releases);
        h.work(); h.complete(); assertTrue(second.released()); assertEquals(2, h.releases);
    }

    @Test public void rejectedWorkerKeepsEveryOriginalOwnerWithoutRecursiveQueueGrowth() {
        final var h = new Harness(); h.rejectWorker = true; h.reenter = true;
        final var tasks = new ArrayList<I2pClientDisposals.Task>();
        for (int i = 0; i < 16; i++) tasks.add(h.add());
        h.disposals.drain();
        assertEquals(16, h.failures); assertEquals(16, h.members.size());
        assertTrue(h.worker.isEmpty()); assertTrue(h.main.isEmpty()); assertTrue(h.operations.isEmpty());
        for (final var task : tasks) { assertFalse(task.released()); assertFalse(task.available()); }
        h.disposals.drain(); assertEquals(16, h.failures);
    }

    @Test public void rejectedMainDeliveryIsNotAWorkerSuccessReleaseReceipt() throws Exception {
        final var h = new Harness(); h.rejectMain = true; final var task = h.add();
        h.disposals.drain(); h.work();
        assertEquals(List.of("cancel", "evict"), h.operations); assertEquals("DELIVERY_FAILED", task.state());
        assertEquals(1, h.members.size()); assertTrue(h.main.isEmpty()); assertEquals(0, h.releases);
        h.disposals.drain();
        assertEquals(1, h.failures); assertFalse(task.released()); assertEquals(1, h.members.size());
        assertTrue(h.worker.isEmpty());
    }

    @Test public void completionFailureRetainsMembershipAndOtherOwnersStillDispose() throws Exception {
        final var h = new Harness(); final var first = h.add(); final var second = h.add();
        h.failOwner = first.owner; h.disposals.drain(); h.work(); h.complete();
        assertFalse(first.released()); assertEquals("FAILED", first.state()); assertEquals(1, h.failures);
        assertEquals(2, h.members.size()); assertEquals(1, h.worker.size());
        h.work(); h.complete(); assertTrue(second.released()); assertEquals(1, h.members.size());
    }

    @Test public void lateRejectedWorkerCannotExecuteCleanupOrPromoteItsFailedReceipt() throws Exception {
        final var h = new Harness(); h.rejectWorker = true; final var task = h.add();
        h.disposals.drain(); assertNotNull(h.rejectedWork);
        h.run(h.rejectedWork); assertTrue(h.operations.isEmpty()); h.complete();
        assertFalse(task.released()); assertEquals(1, h.failures); assertEquals(1, h.members.size());
    }

    @Test public void offMainDrainCannotClaimAnOriginalOwner() throws Exception {
        final var h = new Harness(); final var task = h.add(); final var failure = new AtomicReference<Throwable>();
        final var thread = new Thread(() -> {
            try { h.disposals.drain(); } catch (Throwable rejected) { failure.set(rejected); }
        }); thread.start(); thread.join(3000); assertFalse(thread.isAlive());
        assertTrue(failure.get() instanceof IllegalStateException); assertTrue(task.available());
        assertTrue(h.worker.isEmpty()); assertTrue(h.main.isEmpty());
    }

    @Test public void noCandidatesCauseNoWorkerOrCompletionAllocation() {
        final var h = new Harness(); h.disposals.drain(); h.disposals.drain();
        assertTrue(h.worker.isEmpty()); assertTrue(h.main.isEmpty()); assertEquals(0, h.changes);
    }

    private static final class Harness implements I2pClientDisposals.Owner {
        final Thread mainThread = Thread.currentThread();
        final ArrayDeque<Runnable> worker = new ArrayDeque<>();
        final ConcurrentLinkedQueue<Runnable> main = new ConcurrentLinkedQueue<>();
        final List<I2pClientDisposals.Task> originals = new ArrayList<>();
        final IdentityHashMap<Object, I2pClientDisposals.Task> members = new IdentityHashMap<>();
        final List<String> operations = new ArrayList<>();
        boolean rejectWorker, rejectMain, reenter;
        Object failOwner;
        Runnable rejectedWork;
        int releases, failures, changes;
        final I2pClientDisposals disposals = new I2pClientDisposals(this::onMain, action -> {
            onMain();
            if (rejectWorker) { rejectedWork = action; throw new RejectedExecutionException(); }
            worker.add(action);
        }, action -> {
            offMain(); if (rejectMain) throw new RejectedExecutionException(); main.add(action);
        }, this);
        I2pClientDisposals.Task add() { return add(this::cancel, this::evict); }
        I2pClientDisposals.Task add(Runnable cancel, Runnable evict) {
            final var task = new I2pClientDisposals.Task(new Object(), cancel, evict);
            originals.add(task); members.put(task.owner, task); return task;
        }
        void onMain() { if (Thread.currentThread() != mainThread) throw new IllegalStateException("Main required"); }
        void offMain() { if (Thread.currentThread() == mainThread) throw new IllegalStateException("Worker required"); }
        void cancel() { offMain(); operations.add("cancel"); }
        void evict() { offMain(); operations.add("evict"); }
        void work() throws Exception { run(worker.remove()); }
        void run(Runnable work) throws Exception { final var thread = start(work); thread.join(3000); assertFalse(thread.isAlive()); }
        Thread start(Runnable work) { final var thread = new Thread(work, "owned-client-disposal-test"); thread.start(); return thread; }
        void complete() { onMain(); assertNotNull(main.peek()); main.remove().run(); }
        @Override public I2pClientDisposals.Task next() {
            onMain(); for (final var task : originals) if (task.available()) return task; return null;
        }
        @Override public void completed(I2pClientDisposals.Task task) {
            onMain(); assertSame(task, members.get(task.owner));
            if (task.owner == failOwner) throw new IllegalStateException("Original owner completion failed");
            members.remove(task.owner); releases++;
        }
        @Override public void failed(I2pClientDisposals.Task task) { onMain(); assertSame(task, members.get(task.owner)); failures++; }
        @Override public void changed(I2pClientDisposals.Task task) { onMain(); changes++; if (reenter) disposals.drain(); }
    }
}
