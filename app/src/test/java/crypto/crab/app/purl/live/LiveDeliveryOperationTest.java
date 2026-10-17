package crypto.crab.app.purl.live;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.After;
import org.junit.Test;

import crypto.crab.app.purl.utils.SharingServerConfig;

import static crypto.crab.app.purl.live.LiveDeliveryOperation.*;
import static org.junit.Assert.*;

/** Pure lifecycle actors, not scanner grants, route identities, bytes or native success evidence. */
public class LiveDeliveryOperationTest {
    private static final class Time implements Clock {
        long now;
        @Override public long elapsedRealtime() { return now; }
    }
    private static final class Queue implements Executor {
        final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
        boolean ambiguousThrow;
        @Override public synchronized void execute(Runnable job) {
            jobs.add(job);
            if (ambiguousThrow) throw new IllegalStateException("Accepted then threw");
        }
        synchronized int count() { return jobs.size(); }
        synchronized Runnable take() { return jobs.remove(); }
        void drain() throws Exception {
            for (int i = 0; count() != 0 && i < 10; i++) {
                final var error = new AtomicReference<Throwable>(); final var job = take();
                final var thread = new Thread(() -> { try { job.run(); } catch (Throwable failure) { error.set(failure); } });
                thread.start(); thread.join(2000); assertFalse("Owned test worker did not retire", thread.isAlive());
                if (error.get() != null) throw new AssertionError(error.get());
            }
            assertEquals(0, count());
        }
    }
    private static final class Native implements NativeRetirement {
        volatile boolean active = true, retired, unavailable;
        int cancels;
        CountDownLatch sampleEntered, releaseSample;
        Thread callingThread;
        @Override public void requestCancel() { cancels++; callingThread = Thread.currentThread(); }
        @Override public boolean coreActive() throws Exception {
            if (sampleEntered != null) {
                sampleEntered.countDown();
                if (!releaseSample.await(2, TimeUnit.SECONDS)) throw new IOException("Held sample not released");
            }
            if (unavailable) throw new IOException("Unknown retirement");
            return active;
        }
        @Override public boolean retired() { return retired; }
    }
    private static final class Storage implements StorageRetirement {
        volatile boolean retired;
        int requests;
        final long stillChargedPendingBytes = 500;
        @Override public void requestRetirement() { requests++; }
        @Override public boolean retired() { return retired; }
    }
    private final ArrayList<Fixture> fixtures = new ArrayList<>();
    private final ArrayList<CallbackScope> scopes = new ArrayList<>();
    private static LiveDeliveryPlan plan(boolean send) throws Exception {
        final LiveDeliveryPlan.ConfigurationSource source = SharingServerConfig::official;
        return send ? LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.SELECTED_POST, 500, 1,
                LiveDeliveryPlan.Route.DIRECT, null)
                : LiveDeliveryPlan.captureReceive(source, LiveDeliveryPlan.Route.DIRECT, null);
    }
    private final class Fixture {
        final Time clock = new Time(); final Queue queue = new Queue(); final Native nativeActor = new Native();
        final Storage storage = new Storage(); final LiveDeliveryOperation operation;
        final long id;
        Fixture(boolean send) throws Exception {
            operation = LiveDeliveryOperation.prepare(plan(send), clock, queue, nativeActor, storage);
            id = operation.snapshot().identifier; fixtures.add(this);
        }
        void finishActors() { nativeActor.active = false; nativeActor.retired = true; storage.retired = true; }
        void pump() throws Exception { operation.refreshRetirement(); queue.drain(); }
        void sender() {
            assertTrue(operation.observeSenderSetup(id)); assertTrue(operation.observeCodeAllocated(id));
            assertTrue(operation.observeSenderPayloadStarted(id));
        }
        void receiver() { assertTrue(operation.observeReceiverConnect(id)); }
    }
    @After public void retireEveryTestActorWithoutAProductionReset() throws Exception {
        for (final var scope : scopes) scope.close();
        for (final var f : fixtures) {
            if (f.nativeActor.releaseSample != null) f.nativeActor.releaseSample.countDown();
            f.nativeActor.unavailable = false; f.queue.ambiguousThrow = false; f.finishActors();
            f.operation.cancel(Reason.CANCEL); f.queue.drain(); f.pump(); assertTrue(f.operation.retired());
        }
    }

    @Test public void productionAdmissionStaysClosedEvenWithModelActorsAndNoScannerSwitch() throws Exception {
        final var f = new Fixture(true);
        for (int i = 0; i < 3; i++) assertEquals(StartResult.UNAVAILABLE_REQUIRED_ADMISSION, f.operation.start());
        assertEquals(Phase.PREPARED, f.operation.snapshot().phase); assertEquals(0, f.queue.count());
        assertEquals(0, f.nativeActor.cancels); assertEquals(0, f.storage.requests);
        assertEquals(-1, f.operation.snapshot().absoluteDeadline);
    }
    @Test public void recreationReattachesSameProcessHandleWithoutStartOrCancellation() throws Exception {
        final var f = new Fixture(false); final var handle = f.operation.handle();
        final var old = f.operation.attach(); old.close(); final var next = f.operation.attach();
        assertNull(old.snapshot()); assertSame(f.operation, retained(handle));
        assertEquals(f.id, next.snapshot().identifier); assertEquals(Phase.PREPARED, next.snapshot().phase);
        assertEquals(0, f.queue.count()); assertEquals(0, f.nativeActor.cancels); next.close();
    }
    @Test public void senderExpiryStartsAtAllocationAndReceiverAtExplicitConnect() throws Exception {
        final var send = new Fixture(true); send.clock.now = 50_000;
        assertEquals(-1, send.operation.snapshot().absoluteDeadline);
        assertTrue(send.operation.observeSenderSetup(send.id)); assertEquals(-1, send.operation.snapshot().absoluteDeadline);
        send.clock.now = 70_000; assertTrue(send.operation.observeCodeAllocated(send.id));
        assertEquals(370_000, send.operation.snapshot().absoluteDeadline);
        send.finishActors(); send.operation.cancel(Reason.CANCEL); send.queue.drain();
        final var receive = new Fixture(false); receive.clock.now = 900_000; receive.receiver();
        assertEquals(1_200_000, receive.operation.snapshot().absoluteDeadline);
        assertFalse(receive.operation.observeReceiverConnect(receive.id));
    }
    @Test public void positiveIoExtendsOnlyIdleDeadlineAndCannotExtendAbsoluteExpiry() throws Exception {
        final var f = new Fixture(true); f.sender();
        for (long now : new long[]{50_000,100_000,150_000,200_000,250_000,299_999}) {
            f.clock.now = now; assertTrue(f.operation.observeProgress(f.id, 1));
        }
        assertEquals(300_000, f.operation.snapshot().absoluteDeadline);
        f.clock.now = 300_000; f.operation.tick(); assertEquals(Reason.EXPIRED, f.operation.snapshot().reason);
        f.queue.drain(); assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
        assertFalse(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED));
    }
    @Test public void zeroOrNegativeIoAndUiAttachmentNeverResetIdleExpiry() throws Exception {
        final var f = new Fixture(false); f.receiver(); f.clock.now = 59_999;
        assertFalse(f.operation.observeProgress(f.id, 0)); assertFalse(f.operation.observeProgress(f.id, -1));
        f.operation.attach().close(); assertEquals(60_000, f.operation.snapshot().ioDeadline);
        f.clock.now = 60_000; f.operation.tick(); assertEquals(Reason.IO_TIMEOUT, f.operation.snapshot().reason);
        assertEquals(1, f.queue.count());
    }
    @Test public void offerDecisionDeadlineCannotBeExtendedByIoOrWaiting() throws Exception {
        final var f = new Fixture(false); f.receiver();
        f.clock.now = 10_000; assertTrue(f.operation.observeProgress(f.id, 1)); assertTrue(f.operation.observeOffer(f.id));
        f.clock.now = 69_999; assertTrue(f.operation.observeProgress(f.id, 1));
        assertEquals(70_000, f.operation.snapshot().offerDeadline);
        f.clock.now = 70_000; assertFalse(f.operation.observeDecision(f.id, Decision.RECEIVE));
        assertEquals(Reason.OFFER_TIMEOUT, f.operation.snapshot().reason); assertTrue(f.operation.busy());
    }
    @Test public void receiveDecisionIsOneUseAndDoesNotResetIoDeadline() throws Exception {
        final var f = new Fixture(false); f.receiver(); f.clock.now = 1_000;
        assertTrue(f.operation.observeProgress(f.id, 1)); assertTrue(f.operation.observeOffer(f.id));
        f.clock.now = 50_000; assertTrue(f.operation.observeDecision(f.id, Decision.RECEIVE));
        assertFalse(f.operation.observeDecision(f.id, Decision.DECLINE));
        assertEquals(61_000, f.operation.snapshot().ioDeadline);
        assertEquals(Phase.TRANSFER, f.operation.snapshot().phase);
    }
    @Test public void declineFencesLateAcceptanceWithoutAssumingRetirement() throws Exception {
        final var f = new Fixture(false); f.receiver(); assertTrue(f.operation.observeOffer(f.id));
        assertTrue(f.operation.observeDecision(f.id, Decision.DECLINE));
        assertFalse(f.operation.observeDecision(f.id, Decision.RECEIVE)); f.queue.drain();
        assertEquals(Reason.DECLINED, f.operation.snapshot().reason); assertTrue(f.operation.busy());
    }
    @Test public void acknowledgedOutcomeAndInactiveCoreAreNotAllActorRetirement() throws Exception {
        final var f = new Fixture(true); f.sender();
        assertTrue(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED)); f.queue.drain();
        assertEquals(Outcome.TRANSPORT_ACKNOWLEDGED, f.operation.snapshot().outcome);
        f.nativeActor.active = false; f.nativeActor.retired = true; f.pump();
        assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
        assertThrows(IOException.class, () -> LiveDeliveryOperation.prepare(plan(false)));
        f.storage.retired = true; f.pump(); assertTrue(f.operation.retired());
        assertEquals(500, f.storage.stillChargedPendingBytes); // No quota release or pending-byte deletion exists here.
    }
    @Test public void enteredCallbackHoldsOwnerAfterNativeAndStorageRetirement() throws Exception {
        final var f = new Fixture(true); f.sender(); final var scope = f.operation.enterCallback(f.id);
        assertNotNull(scope); scopes.add(scope); f.finishActors();
        assertTrue(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED));
        f.queue.drain(); assertEquals(1, f.operation.snapshot().callbacks); assertTrue(f.operation.busy());
        assertNull(f.operation.enterCallback(f.id));
        assertFalse(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED));
        assertEquals(0, f.queue.count()); assertEquals(0, f.operation.snapshot().dispatches);
        assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
        scope.close(); scope.close();
        assertTrue(f.operation.retired()); assertEquals(0, f.operation.snapshot().callbacks);
    }
    @Test public void callbackBodyCanReallyRemainEnteredAcrossCancellation() throws Exception {
        final var f = new Fixture(true); f.sender();
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var error = new AtomicReference<Throwable>();
        final var callback = new Thread(() -> {
            try (final var scope = f.operation.enterCallback(f.id)) {
                assertNotNull(scope); entered.countDown(); assertTrue(release.await(2, TimeUnit.SECONDS));
            } catch (Throwable failure) { error.set(failure); }
        });
        callback.start();
        try {
            assertTrue(entered.await(1, TimeUnit.SECONDS)); f.finishActors(); f.operation.cancel(Reason.CANCEL); f.queue.drain();
            assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
            assertFalse(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED));
            assertEquals(0, f.queue.count()); assertEquals(0, f.operation.snapshot().dispatches);
            assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
        } finally { release.countDown(); callback.join(2000); }
        assertFalse(callback.isAlive()); assertNull(error.get()); assertTrue(f.operation.retired());
    }
    @Test public void blockedRetirementSampleHoldsDispatchWithoutHoldingOwnerLock() throws Exception {
        final var f = new Fixture(false); f.receiver(); f.finishActors();
        f.nativeActor.sampleEntered = new CountDownLatch(1); f.nativeActor.releaseSample = new CountDownLatch(1);
        f.operation.cancel(Reason.EXIT); final var job = f.queue.take(); final var thread = new Thread(job);
        thread.start();
        try {
            assertTrue(f.nativeActor.sampleEntered.await(1, TimeUnit.SECONDS));
            final var read = new AtomicReference<Snapshot>(); final var reader = new Thread(() -> read.set(f.operation.snapshot()));
            reader.start(); reader.join(1000); assertFalse("Native sampling held owner lock", reader.isAlive());
            assertNotNull(read.get()); assertEquals(1, read.get().dispatches); assertTrue(f.operation.busy());
            for (int i = 0; i < 10; i++) f.operation.refreshRetirement(); assertEquals(0, f.queue.count());
            assertNotSame(Thread.currentThread(), f.nativeActor.callingThread);
        } finally { f.nativeActor.releaseSample.countDown(); thread.join(2000); }
        assertFalse(thread.isAlive()); assertTrue(f.operation.retired());
    }
    @Test public void unavailableFactsAndAwaitingByTimeCannotReleaseOrReplaceOwner() throws Exception {
        final var f = new Fixture(true); f.sender(); f.nativeActor.unavailable = true;
        f.operation.cancel(Reason.CANCEL); f.queue.drain(); f.clock.now = 10_000_000;
        f.operation.tick(); f.queue.drain(); assertTrue(f.operation.busy());
        assertFalse(f.operation.retired()); assertThrows(IOException.class, () -> LiveDeliveryOperation.prepare(plan(false)));
    }
    @Test public void ambiguousSubmissionRetainsDispatchUntilItsActualRunnableReturns() throws Exception {
        final var f = new Fixture(false); f.receiver(); f.finishActors(); f.queue.ambiguousThrow = true;
        f.operation.cancel(Reason.CANCEL); assertEquals(1, f.operation.snapshot().dispatches);
        f.operation.refreshRetirement(); assertEquals(1, f.queue.count()); assertTrue(f.operation.busy());
        f.clock.now = 999_999; f.operation.tick(); assertTrue(f.operation.busy());
        f.queue.drain(); assertTrue(f.operation.retired());
    }
    @Test public void staleCallbacksAndHandleCannotActOnAReplacement() throws Exception {
        final var old = new Fixture(true); old.sender(); final var oldHandle = old.operation.handle();
        old.finishActors(); old.operation.cancel(Reason.CANCEL); old.queue.drain();
        final var next = new Fixture(false); next.receiver();
        assertNull(retained(oldHandle)); assertSame(next.operation, retained(next.operation.handle()));
        assertFalse(old.operation.observeOutcome(old.id, Outcome.TRANSPORT_ACKNOWLEDGED));
        old.operation.cancel(Reason.EXIT); old.operation.refreshRetirement();
        assertFalse(next.operation.observeProgress(old.id, 1)); assertTrue(next.operation.busy());
        assertEquals(Reason.NONE, next.operation.snapshot().reason); assertEquals(0, next.queue.count());
    }
    @Test public void roleAndPhaseMismatchCannotInventATransportReceipt() throws Exception {
        final var f = new Fixture(false); f.receiver(); assertTrue(f.operation.observeOffer(f.id));
        assertFalse(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_ACKNOWLEDGED));
        assertFalse(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_BYTES_RECEIVED));
        assertTrue(f.operation.observeDecision(f.id, Decision.RECEIVE));
        assertTrue(f.operation.observeOutcome(f.id, Outcome.TRANSPORT_BYTES_RECEIVED));
        assertEquals(Outcome.TRANSPORT_BYTES_RECEIVED, f.operation.snapshot().outcome);
    }
    @Test public void invalidClockFencesButStillRequiresActorRetirement() throws Exception {
        final var f = new Fixture(true); f.sender(); f.clock.now = -1;
        f.operation.tick(); f.queue.drain(); assertEquals(Reason.CLOCK_INVALID, f.operation.snapshot().reason);
        assertTrue(f.operation.busy()); assertFalse(f.operation.retired());
    }
    @Test public void productionPreparationWithoutActorsCannotInventNativeFacts() throws Exception {
        final var clock = new Time();
        final var operation = LiveDeliveryOperation.prepare(plan(true), clock, null, null, null);
        try {
            final long id = operation.snapshot().identifier;
            assertEquals(StartResult.UNAVAILABLE_REQUIRED_ADMISSION, operation.start());
            assertFalse(operation.observeSenderSetup(id)); assertFalse(operation.observeCodeAllocated(id));
            assertFalse(operation.observeSenderPayloadStarted(id)); assertNull(operation.enterCallback(id));
            assertFalse(operation.observeOutcome(id, Outcome.TRANSPORT_ACKNOWLEDGED));
            assertEquals(Phase.PREPARED, operation.snapshot().phase);
            assertEquals(Outcome.NONE, operation.snapshot().outcome);
        } finally { operation.cancel(Reason.CANCEL); }
        assertTrue(operation.retired());
    }
}
