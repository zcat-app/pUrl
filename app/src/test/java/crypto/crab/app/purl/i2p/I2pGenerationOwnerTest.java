package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.i2p.I2pGenerationOwner.*;
import static org.junit.Assert.*;

/** Synthetic event ordering only. No Android authentication, native clear, writer or death proof. */
public final class I2pGenerationOwnerTest {
    private static final String URL = "https://owned.i2p/path?q=one#fragment";

    @Test public void confirmedAttemptIsNotEngineReadinessAndRunIsOneUse() {
        final var f = new Fixture();
        assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
        assertNotNull(f.owner.prepareInitialVisit(f.session, URL));
        assertNull(f.owner.reportFullReady(f.session, null, null, f.renderer, new Object()));
        assertFalse(f.owner.claimRun(null));
        f.launch();
        assertFalse(f.owner.beginServiceStart(f.owner.epoch(), f.cohort));
        assertTrue(f.owner.claimRun(f.worker));
        assertFalse(f.owner.claimRun(f.worker));
        assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
        assertFalse(f.owner.engineReady(f.worker, new I2pRoutePolicy(1, Collections.emptyMap()), f.network));
        assertFalse(f.owner.engineReady(f.worker, f.policy, new Object()));
        assertTrue(f.owner.engineReady(f.worker, f.policy, f.network));
        final var lease = new Object();
        final var ready = f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, lease);
        assertNotNull(ready);
        assertSame(ready, f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, lease));
        assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
    }

    @Test public void exactEpochAndWorkerIdentityRejectForeignDuplicateAndConflictingReceipts() {
        final var f = new Fixture(); final var foreign = new Fixture();
        assertNull(f.owner.reserveNative(foreign.owner.epoch()));
        f.launch(); foreign.launch();
        assertEquals(Acceptance.FOREIGN, f.owner.acceptWorker(foreign.owner.epoch(), 10, 100, 50, f.binder).acceptance);
        assertFalse(f.owner.claimRun(foreign.worker));
        final var repeated = f.owner.acceptWorker(f.owner.epoch(), 10, 100, 50, f.binder);
        assertEquals(Acceptance.DUPLICATE, repeated.acceptance); assertSame(f.worker, repeated.worker);
        final var conflict = f.owner.acceptWorker(f.owner.epoch(), 10, 100, 51, f.binder);
        assertEquals(Acceptance.CONFLICT, conflict.acceptance); assertSame(f.worker, conflict.worker);
        assertEquals(Cause.PROTOCOL_FAILURE, f.owner.snapshot().cause);
        assertFalse(f.owner.claimRun(f.worker));
        f.owner.binderDied(f.worker); f.owner.processAbsent(f.worker); f.owner.nativeCleared(f.cohort);
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
    }

    @Test public void cancelBeforeEffectsCompletesButPossibleDispatchRetainsLateWorker() {
        final var untouched = new Fixture();
        untouched.owner.revoke(Cause.CANCEL);
        assertEquals(Retirement.COMPLETE, untouched.owner.snapshot().retirement);
        assertNull(untouched.owner.reserveNative(untouched.owner.epoch()));
        final var f = new Fixture();
        f.cohort = f.owner.reserveNative(f.owner.epoch());
        assertTrue(f.owner.beginServiceStart(f.owner.epoch(), f.cohort));
        f.owner.revoke(Cause.CANCEL);
        f.owner.nativeCleared(f.cohort);
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        f.clock.set(900000); // Expected watchdog expiry is still not an observed process retirement.
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        final var late = f.owner.acceptWorker(f.owner.epoch(), 10, 100, 50, f.binder);
        assertEquals(Acceptance.ACCEPTED, late.acceptance); f.worker = late.worker;
        assertFalse(f.owner.claimRun(f.worker));
        assertFalse(f.owner.engineReady(f.worker, f.policy, f.network));
        assertTrue(f.owner.processAbsent(f.worker));
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        assertTrue(f.owner.binderDied(f.worker));
        assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement); // No RUN, no router writer.
        assertEquals(Cause.CANCEL, f.owner.snapshot().cause);
    }

    @Test public void allProcessAndNativeOrdersStillRequireSeparateWriterRetirement() {
        final int[][] orders = {{0,1,2}, {0,2,1}, {1,0,2}, {1,2,0}, {2,0,1}, {2,1,0}};
        for (final var order : orders) {
            final var f = new Fixture(); final var ready = f.ready();
            f.owner.revoke(Cause.STOP);
            assertFalse(f.owner.isCurrent(ready));
            assertFalse(f.owner.writersRetired(f.worker));
            for (final int step : order) {
                if (step == 0) f.owner.binderDied(f.worker);
                else if (step == 1) f.owner.processAbsent(f.worker);
                else f.owner.nativeCleared(f.cohort);
                assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
            }
            assertTrue(f.owner.writersRetired(f.worker));
            assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement);
            assertFalse(f.owner.claimRun(f.worker)); assertNull(f.owner.join(new Object()));
        }
    }

    @Test public void failuresRetainBarriersAndLateFailureCannotUndoPositiveProof() {
        final var f = new Fixture(); final var foreign = new Fixture(); f.ready(); foreign.ready();
        assertFalse(f.owner.processAbsent(foreign.worker));
        assertFalse(f.owner.nativeCleared(foreign.cohort));
        assertTrue(f.owner.retirementFailed(f.worker, Barrier.PROCESS));
        assertTrue(f.owner.nativeClearFailed(f.cohort));
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
        f.owner.binderDied(f.worker); f.owner.processAbsent(f.worker);
        assertFalse(f.owner.retirementFailed(f.worker, Barrier.PROCESS));
        assertTrue(f.owner.retirementFailed(f.worker, Barrier.WRITERS));
        f.owner.nativeCleared(f.cohort);
        assertFalse(f.owner.nativeClearFailed(f.cohort));
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
        f.owner.writersRetired(f.worker);
        assertFalse(f.owner.retirementFailed(f.worker, Barrier.WRITERS));
        assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement);
    }

    @Test public void initialVisitDiesAt120SecondsWithoutTickAndFreshLoadRemainsExplicit() {
        final var f = new Fixture();
        final var initial = f.owner.prepareInitialVisit(f.session, URL);
        f.clock.set(120000);
        final var ready = f.ready(); // No preceding periodic observation.
        assertNotNull(ready); assertTrue(f.owner.snapshot().deadlines.discardPendingVisit);
        assertNull(f.owner.consume(initial, ready));
        assertNull(f.owner.prepareInitialVisit(f.session, URL));
        final var explicit = f.owner.prepareLoad(ready, URL);
        assertNotNull(explicit); assertEquals(URL, f.owner.consume(explicit, ready));
        assertNull(f.owner.consume(explicit, ready));
    }

    @Test public void visitsAreExactOneUsePerSessionAndCancellationDoesNotStopSharedAttempt() {
        final var f = new Fixture();
        final var first = f.owner.prepareInitialVisit(f.session, URL);
        final var second = f.owner.prepareInitialVisit(f.session, URL + "2");
        final var ready = f.ready();
        assertNull(f.owner.consume(first, ready));
        f.owner.cancelVisit(first); // Stale cancellation must not remove the replacement.
        assertEquals(URL + "2", f.owner.consume(second, ready));
        final var otherRenderer = new Object();
        final var other = f.owner.join(otherRenderer);
        final var otherReady = f.owner.reportFullReady(other, f.worker, f.cohort, otherRenderer, new Object());
        final var otherVisit = f.owner.prepareLoad(otherReady, URL);
        assertNull(f.owner.consume(otherVisit, ready));
        f.owner.cancelVisit(otherVisit);
        assertNull(f.owner.consume(otherVisit, otherReady));
        assertTrue(f.owner.isCurrent(ready)); assertTrue(f.owner.isCurrent(otherReady));
        assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
        f.owner.revoke(Cause.STOP);
        assertFalse(f.owner.isCurrent(ready)); assertFalse(f.owner.isCurrent(otherReady));
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
    }

    @Test public void configurationGraceHasNoNewWorkAndReattachCannotRestoreOldNavigation() {
        final var f = new Fixture(); final var ready = f.ready();
        final var pending = f.owner.prepareLoad(ready, URL);
        final var receipt = f.owner.detachForRecreation(f.session);
        assertNotNull(receipt); assertNull(f.owner.detachForRecreation(f.session));
        assertFalse(f.owner.isCurrent(ready)); assertNull(f.owner.join(new Object()));
        assertNull(f.owner.prepareLoad(ready, URL));
        f.clock.set(9999);
        final var replacement = new Object();
        assertSame(f.session, f.owner.reattach(receipt, replacement));
        assertNull(f.owner.reattach(receipt, new Object()));
        assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
        final var current = f.owner.reportFullReady(f.session, f.worker, f.cohort, replacement, new Object());
        assertNotNull(current); assertNull(f.owner.consume(pending, current));
        assertEquals(URL, f.owner.consume(f.owner.prepareLoad(current, URL), current));
        assertEquals(0, f.owner.snapshot().firstReady.elapsedAtReadinessMs);
    }

    @Test public void exactGraceExpiryAndRealBackgroundPermanentlyRefuseReattachment() {
        final var f = new Fixture(); f.ready();
        final var expired = f.owner.detachForRecreation(f.session);
        f.clock.set(10000);
        assertNull(f.owner.reattach(expired, new Object()));
        assertEquals(Cause.OWNER_LOST, f.owner.snapshot().cause);
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        final var background = new Fixture(); background.ready();
        final var receipt = background.owner.detachForRecreation(background.session);
        background.owner.revoke(Cause.BACKGROUND);
        assertNull(background.owner.reattach(receipt, new Object()));
        assertEquals(Cause.BACKGROUND, background.owner.snapshot().cause);
    }

    @Test public void sharedOwnerExitDoesNotRenewClocksOrStopRemainingVisibleOwner() {
        final var f = new Fixture(); f.clock.set(200); f.ready();
        final var renderer = new Object(); final var second = f.owner.join(renderer);
        f.owner.closeSession(f.session);
        f.clock.set(200000);
        final var ready = f.owner.reportFullReady(second, f.worker, f.cohort, renderer, new Object());
        assertNotNull(ready); assertEquals(200, f.owner.snapshot().firstReady.elapsedAtReadinessMs);
        assertEquals(1600200, f.owner.snapshot().deadlines.remainingMs);
        f.owner.closeSession(second);
        assertEquals(Cause.OWNER_LOST, f.owner.snapshot().cause); assertFalse(f.owner.isCurrent(ready));
    }

    @Test public void networkAndMappingChangesNeverRestoreEvenWithSameGenerationNumber() {
        final var f = new Fixture(); final var ready = f.ready();
        f.owner.networkChanged(f.network); assertTrue(f.owner.isCurrent(ready));
        f.owner.networkChanged(new Object()); f.owner.networkChanged(f.network);
        assertFalse(f.owner.isCurrent(ready)); assertEquals(Cause.NETWORK_CHANGED, f.owner.snapshot().cause);
        final var naming = new Fixture(); final var namedReady = naming.ready();
        naming.owner.mappingChanged(new I2pRoutePolicy(1, Collections.emptyMap()));
        naming.owner.mappingChanged(naming.policy);
        assertFalse(naming.owner.isCurrent(namedReady)); assertEquals(Cause.MAPPING_CHANGED, naming.owner.snapshot().cause);
    }

    @Test public void originalFirstReadyReceiptSurvivesDelayAndLaterOwnersWithoutTimeRenewal() {
        final var f = new Fixture(1000); f.clock.set(91000); f.ready();
        final var receipt = f.owner.snapshot().firstReady;
        assertSame(f.owner.epoch(), receipt.epoch);
        assertEquals(1000, receipt.confirmedStartMs); assertEquals(90000, receipt.elapsedAtReadinessMs);
        f.clock.set(501000);
        assertSame(receipt, f.owner.snapshot().firstReady); // A later IPC sender must carry these original facts.
        assertEquals(1390000, f.owner.snapshot().deadlines.remainingMs);
        f.clock.set(1891000);
        assertEquals(Cause.DEADLINE, f.owner.snapshot().cause);
        assertEquals(I2pGenerationDeadlines.Reason.SESSION_LIMIT, f.owner.snapshot().deadlines.reason);
        assertSame(receipt, f.owner.snapshot().firstReady);
    }

    @Test public void startupExpiryAndClockFailureAreCheckedAtAdmissionWithoutWatchdog() {
        final var f = new Fixture(); f.launch(); assertTrue(f.owner.claimRun(f.worker));
        assertTrue(f.owner.engineReady(f.worker, f.policy, f.network));
        f.clock.set(600000);
        assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
        assertNull(f.owner.snapshot().firstReady);
        assertEquals(I2pGenerationDeadlines.Reason.STARTUP_LIMIT, f.owner.snapshot().deadlines.reason);
        final var clockFailure = new Fixture(); final var ready = clockFailure.ready();
        clockFailure.clock.set(-1);
        assertFalse(clockFailure.owner.isCurrent(ready));
        assertEquals(I2pGenerationDeadlines.Reason.CLOCK_UNAVAILABLE, clockFailure.owner.snapshot().deadlines.reason);
    }

    @Test public void revocationDoesNotWaitForOwnerMonitorAndLateReadinessCannotRestoreIt() throws Exception {
        final var f = new Fixture(); f.launch(); f.owner.claimRun(f.worker);
        f.owner.engineReady(f.worker, f.policy, f.network);
        final var revoked = new CountDownLatch(1);
        final var thread = new Thread(() -> { f.owner.revoke(Cause.STOP); revoked.countDown(); });
        thread.setDaemon(true);
        try {
            synchronized (f.owner) {
                thread.start(); assertTrue("Revocation cannot wait for parent event dispatch", revoked.await(1, TimeUnit.SECONDS));
            }
        } finally { thread.join(2000); }
        assertFalse(thread.isAlive());
        assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
        assertEquals(Cause.STOP, f.owner.snapshot().cause);
    }

    @Test public void competingConsumptionDeliversAtMostOnceAndStopRaceLeavesNoAuthority() throws Exception {
        final var f = new Fixture(); final var ready = f.ready();
        final var visit = f.owner.prepareLoad(ready, URL); final var deliveries = new AtomicInteger();
        final Runnable consume = () -> { if (URL.equals(f.owner.consume(visit, ready))) deliveries.incrementAndGet(); };
        race(consume, consume);
        assertEquals(1, deliveries.get()); assertNull(f.owner.consume(visit, ready));
        final var pending = f.owner.prepareLoad(ready, URL);
        race(() -> f.owner.revoke(Cause.STOP), () -> f.owner.consume(pending, ready));
        assertFalse(f.owner.isCurrent(ready)); assertNull(f.owner.consume(pending, ready));
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
    }

    @Test public void unrelatedSessionCannotDetachCloseConsumeOrClearThisAttempt() {
        final var f = new Fixture(); final var ready = f.ready(); final var other = new Fixture(); other.ready();
        assertNull(f.owner.detachForRecreation(other.session));
        f.owner.closeSession(other.session);
        assertNull(f.owner.reattach(other.owner.detachForRecreation(other.session), new Object()));
        assertFalse(f.owner.writersRetired(other.worker));
        assertTrue(f.owner.isCurrent(ready)); assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
    }

    @Test public void missingWorkerFailureBlocksExactAttemptUntilLateWorkerRetires() {
        final var foreign = new Fixture(); foreign.launch();
        for (final boolean deathFirst : new boolean[]{true, false}) {
            final var f = new Fixture();
            assertFalse(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
            assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
            f.cohort = f.owner.reserveNative(f.owner.epoch());
            assertFalse(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
            assertTrue(f.owner.beginServiceStart(f.owner.epoch(), f.cohort));
            assertFalse(f.owner.missingWorkerRetirementFailed(null));
            assertFalse(f.owner.missingWorkerRetirementFailed(foreign.owner.epoch()));
            assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
            assertNotNull(f.owner.prepareInitialVisit(f.session, URL));
            if (deathFirst) f.owner.revoke(Cause.START_FAILED);
            assertTrue(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
            assertEquals(deathFirst ? Cause.START_FAILED : Cause.PROCESS_LOST, f.owner.snapshot().cause);
            assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
            assertNull(f.owner.prepareInitialVisit(f.session, URL));
            assertFalse(f.owner.binderDied(null)); assertFalse(f.owner.processAbsent(null));
            f.clock.set(900000); // Elapsed time never turns missing identity into process absence.
            assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
            if (deathFirst) assertTrue(f.owner.nativeCleared(f.cohort));
            final var late = f.owner.acceptWorker(f.owner.epoch(), 10, 100, 50, f.binder);
            assertEquals(Acceptance.ACCEPTED, late.acceptance); f.worker = late.worker;
            assertSame(f.worker, f.owner.acceptWorker(f.owner.epoch(), 10, 100, 50, f.binder).worker);
            assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
            assertFalse(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
            assertFalse(f.owner.claimRun(f.worker));
            assertFalse(f.owner.engineReady(f.worker, f.policy, f.network));
            assertFalse(f.owner.binderDied(foreign.worker)); assertFalse(f.owner.processAbsent(foreign.worker));
            if (deathFirst) assertTrue(f.owner.binderDied(f.worker));
            else assertTrue(f.owner.processAbsent(f.worker));
            assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
            if (deathFirst) assertTrue(f.owner.processAbsent(f.worker));
            else assertTrue(f.owner.binderDied(f.worker));
            assertFalse(f.owner.retirementFailed(f.worker, Barrier.PROCESS));
            if (!deathFirst) {
                assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement); // Native barrier remains.
                assertTrue(f.owner.nativeCleared(f.cohort));
            }
            assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement); // No RUN, no router writer.
            assertFalse(f.owner.claimRun(f.worker)); assertNull(f.owner.join(new Object()));
            assertNull(f.owner.prepareInitialVisit(f.session, URL));
            assertNull(f.owner.reportFullReady(f.session, f.worker, f.cohort, f.renderer, new Object()));
        }
        assertFalse(foreign.owner.missingWorkerRetirementFailed(foreign.owner.epoch()));
        assertEquals(Retirement.ACTIVE, foreign.owner.snapshot().retirement);
        assertTrue(foreign.owner.claimRun(foreign.worker)); // Ignored event did not revoke another attempt.
    }

    @Test public void preIdentityServiceRetirementUnblocksMissingWorkerAndRejectsLateWorker() {
        final var foreign = new Fixture(); foreign.launch();
        final var f = new Fixture();
        assertFalse(f.owner.serviceRetirementObserved(f.owner.epoch()));
        f.cohort = f.owner.reserveNative(f.owner.epoch());
        assertTrue(f.owner.beginServiceStart(f.owner.epoch(), f.cohort));
        assertFalse(f.owner.serviceRetirementObserved(f.owner.epoch())); // Active, not revoked.
        assertFalse(f.owner.serviceRetirementObserved(foreign.owner.epoch()));
        assertTrue(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
        f.clock.set(900000);
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement); // Elapsed time never completes.
        assertTrue(f.owner.serviceRetirementObserved(f.owner.epoch()));
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement); // Native barrier still required.
        assertTrue(f.owner.nativeCleared(f.cohort));
        assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement);
        assertFalse(f.owner.missingWorkerRetirementFailed(f.owner.epoch()));
        final var late = f.owner.acceptWorker(f.owner.epoch(), 10, 100, 50, f.binder);
        assertEquals(Acceptance.CONFLICT, late.acceptance);
        assertEquals(Retirement.BLOCKED, f.owner.snapshot().retirement);
        assertFalse(foreign.owner.serviceRetirementObserved(foreign.owner.epoch()));
    }

    private static final class Fixture {
        final AtomicLong clock;
        final I2pRoutePolicy policy = new I2pRoutePolicy(1, Collections.emptyMap());
        final Object network = new Object(), renderer = new Object(), binder = new Object();
        final I2pGenerationOwner owner;
        final Session session;
        Worker worker;
        Cohort cohort;
        Fixture() { this(0); }
        Fixture(long start) {
            clock = new AtomicLong(start);
            owner = new I2pGenerationOwner(start, clock::get, policy, network, renderer);
            session = owner.initialSession();
        }
        void launch() {
            cohort = owner.reserveNative(owner.epoch()); assertNotNull(cohort);
            assertTrue(owner.beginServiceStart(owner.epoch(), cohort));
            final var accepted = owner.acceptWorker(owner.epoch(), 10, 100, 50, binder);
            assertEquals(Acceptance.ACCEPTED, accepted.acceptance); worker = accepted.worker;
        }
        Ready ready() {
            launch(); assertTrue(owner.claimRun(worker)); assertTrue(owner.engineReady(worker, policy, network));
            final var ready = owner.reportFullReady(session, worker, cohort, renderer, new Object());
            assertNotNull(ready); return ready;
        }
    }

    private static void race(Runnable first, Runnable second) throws Exception {
        final var arrived = new CountDownLatch(2); final var start = new CountDownLatch(1);
        final var done = new CountDownLatch(2); final var failure = new AtomicReference<Throwable>();
        final Thread[] threads = new Thread[2]; final Runnable[] work = {first, second};
        for (int i = 0; i < 2; i++) {
            final Runnable action = work[i];
            threads[i] = new Thread(() -> {
                try { arrived.countDown(); if (!start.await(2, TimeUnit.SECONDS)) throw new AssertionError("Start absent"); action.run(); }
                catch (Throwable problem) { failure.compareAndSet(null, problem); }
                finally { done.countDown(); }
            });
            threads[i].setDaemon(true); threads[i].start();
        }
        try {
            assertTrue(arrived.await(2, TimeUnit.SECONDS)); start.countDown(); assertTrue(done.await(2, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError(failure.get());
        } finally {
            start.countDown();
            for (final var thread : threads) { thread.interrupt(); thread.join(2000); assertFalse(thread.isAlive()); }
        }
    }
}
