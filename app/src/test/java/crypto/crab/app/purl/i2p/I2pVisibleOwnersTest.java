package crypto.crab.app.purl.i2p;

import org.junit.Test;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Signal.*;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

/** Real pure reducers composed with synthetic events/identities. No Android lifecycle, native
 * clearing, router accounting or physical Binder/kernel-retirement claim. */
public final class I2pVisibleOwnersTest {
    private static final String HOST = "a".repeat(52) + ".b32.i2p";
    private static final class Cell {
        long now;
        final Object first = new Object(), network = new Object();
        final I2pParentAdmissionFacts facts = new I2pParentAdmissionFacts();
        final I2pParentAdmissionFacts.Registration registration = facts.start(true, true);
        final I2pGenerationOwner generation;
        final I2pPreparationAdmission admission;
        Cell() { this(Map.of()); }
        Cell(Map<String, String> mappings) {
            visible(first);
            facts.device(registration, YES, YES); facts.available(registration, network);
            facts.capabilities(registration, network, YES, YES, YES, YES); facts.blocked(registration, network, false);
            generation = new I2pGenerationOwner(0, () -> now, new I2pRoutePolicy(1, mappings),
                    facts.snapshot().network.token, first);
            admission = new I2pPreparationAdmission(facts.snapshot(), generation, first);
        }
        void visible(Object activity) { facts.created(registration, activity); facts.started(registration, activity); }
        I2pPreparationAdmission.Owner join(Object activity) {
            visible(activity); return admission.join(facts.snapshot(), HOST, 443, activity);
        }
        I2pGenerationOwner.Reattach detach(I2pPreparationAdmission.Owner owner, Object activity) {
            final var receipt = admission.detachBeforeConfigurationStop(owner, activity, facts.snapshot());
            admission.accept(facts.stopped(registration, activity, true)); return receipt;
        }
        void close(I2pPreparationAdmission.Owner owner, Object activity) {
            assertTrue(admission.fenceStopping(owner, activity));
            admission.accept(facts.stopped(registration, activity, false));
            assertTrue(admission.close(owner, activity));
        }
    }

    @Test public void compatibleJoinSharesEpochWorkerCohortAndOneRunWithoutResettingReadinessClock() {
        final var c = new Cell(); final var epoch = c.generation.epoch();
        final var cohort = c.generation.reserveNative(epoch); assertTrue(c.generation.beginServiceStart(epoch, cohort));
        final var worker = c.generation.acceptWorker(epoch, 101, 1000, 7, new Object()).worker;
        assertTrue(c.generation.claimRun(worker));
        assertTrue(c.generation.engineReady(worker, c.generation.policy(), c.facts.snapshot().network.token));
        c.now = 500;
        assertNotNull(c.generation.reportFullReady(c.generation.initialSession(), worker, cohort, c.first, new Object()));
        final var ready = c.generation.snapshot().firstReady;
        c.now = 600000; final var second = new Object(); final var joined = c.join(second);
        assertNotNull(joined); assertTrue(c.admission.current(joined, second));
        assertSame(epoch, c.generation.epoch()); assertSame(ready, c.generation.snapshot().firstReady);
        assertEquals(0, ready.confirmedStartMs); assertEquals(500, ready.elapsedAtReadinessMs);
        assertFalse(c.generation.beginServiceStart(epoch, cohort)); assertFalse(c.generation.claimRun(worker));
        assertEquals(1200500, c.generation.snapshot().deadlines.remainingMs);
    }

    @Test public void unknownReadableNameWrongPortDuplicateActivityAndForeignNetworkJoinRefuse() {
        final var c = new Cell(); final var other = new Object(); c.visible(other);
        assertNull(c.admission.join(c.facts.snapshot(), "unknown.i2p", 443, other));
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 444, other));
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 80, c.first));
        assertEquals(1, c.admission.owners().size());
        final var foreign = new Cell(); assertNull(c.admission.join(foreign.facts.snapshot(), HOST, 443, other));
        c.admission.accept(c.facts.available(c.registration, new Object()));
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 443, other));
        assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, c.generation.snapshot().cause);
    }

    @Test public void acceptedReadableJoinUsesSameImmutableNamingPolicyWithoutTrustingAliases() throws Exception {
        final var bytes = new byte[387]; bytes[0] = 1;
        final var target = new net.i2p.data.Destination(net.i2p.data.Base64.encode(bytes));
        final var c = new Cell(Map.of("accepted.i2p", target.toBase64()));
        final var policy = c.generation.policy(); final var second = new Object(); c.visible(second);
        assertNotNull(c.admission.join(c.facts.snapshot(), "accepted.i2p", 80, second));
        assertSame(policy, c.generation.policy()); assertEquals(1, policy.namingGeneration());
        final var third = new Object(); c.visible(third);
        assertNull(c.admission.join(c.facts.snapshot(), "sub.accepted.i2p", 80, third));
        assertNull(c.admission.join(c.facts.snapshot(), "ACCEPTED.i2p", 80, third));
        c.generation.revoke(I2pGenerationOwner.Cause.MAPPING_CHANGED);
        assertNull(c.admission.join(c.facts.snapshot(), "accepted.i2p", 80, third));
    }

    @Test public void positiveCapabilitiesCannotReviveTransientlyRevokedFenceForJoin() {
        final var c = new Cell(); final var other = new Object(); c.visible(other);
        final var negative = c.facts.capabilities(c.registration, c.network, YES, YES, NO, YES);
        final var positive = c.facts.capabilities(c.registration, c.network, YES, YES, YES, YES);
        assertNull(c.admission.join(positive, HOST, 443, other));
        c.admission.accept(negative);
        assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, c.generation.snapshot().cause);
        assertEquals(1, c.admission.owners().size());
    }

    @Test public void closingOneOwnerPreservesOtherAndClosingLastLatchesRealBackground() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        c.close(c.admission.initialOwner(), c.first);
        assertNull(c.generation.snapshot().cause); assertTrue(c.admission.current(joined, second));
        assertFalse(c.admission.current(c.admission.initialOwner(), c.first));
        c.close(joined, second);
        assertFalse(c.admission.current()); assertEquals(I2pGenerationOwner.Cause.BACKGROUND, c.generation.snapshot().cause);
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 443, new Object()));
    }

    @Test public void lastI2pOwnerCloseEndsGenerationEvenWhenUnrelatedActivityRemainsVisible() {
        final var c = new Cell(); c.visible(new Object());
        c.close(c.admission.initialOwner(), c.first);
        assertEquals(I2pGenerationOwner.Cause.OWNER_LOST, c.generation.snapshot().cause);
        assertFalse(c.admission.current());
    }

    @Test public void oneOwnerConfigurationDetachDoesNotSuspendOtherOwnerAndExactReattachIsOneUse() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var first = c.admission.initialOwner(); final var receipt = c.detach(first, c.first);
        assertNotNull(receipt); assertFalse(c.admission.current(first, c.first));
        assertTrue(c.admission.current(joined, second)); assertFalse(c.admission.configurationGap());
        final var replacement = new Object(); c.now = 9999; c.visible(replacement);
        assertTrue(c.admission.reattachOwner(first, c.facts.snapshot(), receipt, replacement));
        assertTrue(c.admission.current(first, replacement)); assertTrue(c.admission.current(joined, second));
        assertFalse(c.admission.reattachOwner(first, c.facts.snapshot(), receipt, new Object()));
        assertFalse(c.admission.close(first, c.first)); assertTrue(c.admission.current(first, replacement));
    }

    @Test public void allDetachedRefusesReplacementJoinEvenWithUnrelatedVisibleActivity() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var firstReceipt = c.detach(c.admission.initialOwner(), c.first); assertNotNull(firstReceipt);
        final var secondReceipt = c.detach(joined, second); assertNotNull(secondReceipt);
        final var unrelated = new Object(); c.visible(unrelated);
        assertFalse(c.admission.current()); assertTrue(c.admission.configurationGap());
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 443, unrelated));
        c.now = 9999; final var replacement = new Object(); c.visible(replacement);
        assertTrue(c.admission.reattachOwner(joined, c.facts.snapshot(), secondReceipt, replacement));
        assertTrue(c.admission.current(joined, replacement));
        assertFalse(c.admission.current(c.admission.initialOwner(), c.first));
    }

    @Test public void detachedOwnerExpiresAtOriginalTenSecondsWithoutEndingOtherAttachedOwner() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        c.now = 100; final var receipt = c.detach(c.admission.initialOwner(), c.first);
        c.now = 10100; final var replacement = new Object(); c.visible(replacement);
        assertNull(c.admission.receipt(c.admission.initialOwner()));
        assertFalse(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), receipt, replacement));
        assertNull(c.generation.snapshot().cause); assertTrue(c.admission.current(joined, second));
        assertEquals(1, c.admission.owners().size());
    }

    @Test public void allDetachedExpiryCannotBeReplacedByFreshVisibleOwner() {
        final var c = new Cell(); c.now = 100; final var receipt = c.detach(c.admission.initialOwner(), c.first);
        c.now = 10100; final var replacement = new Object(); c.visible(replacement);
        assertFalse(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), receipt, replacement));
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 443, replacement));
        assertEquals(I2pGenerationOwner.Cause.OWNER_LOST, c.generation.snapshot().cause);
    }

    @Test public void foreignReceiptCannotReattachAnotherOwnerOrRebindExistingActivity() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var receipt = c.detach(c.admission.initialOwner(), c.first);
        final var replacement = new Object(); c.visible(replacement);
        final var other = new Cell(); final var foreign = other.detach(other.admission.initialOwner(), other.first);
        assertFalse(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), foreign, replacement));
        assertFalse(c.admission.reattachOwner(joined, c.facts.snapshot(), receipt, replacement));
        assertFalse(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), receipt, second));
        assertTrue(c.admission.current(joined, second));
        assertTrue(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), receipt, replacement));
    }

    @Test public void staleActivityCannotUnsubscribeNewObserverOrCloseReattachedOwner() {
        final var c = new Cell(); final var handle = c.admission.initialOwner();
        final var oldCalls = new AtomicInteger(); final java.util.function.Consumer<I2pGenerationOwner.Snapshot> old = s -> oldCalls.incrementAndGet();
        assertTrue(c.admission.observe(handle, c.first, old)); final var receipt = c.detach(handle, c.first);
        final var replacement = new Object(); c.visible(replacement);
        assertTrue(c.admission.reattachOwner(handle, c.facts.snapshot(), receipt, replacement));
        final var newCalls = new AtomicInteger(); final java.util.function.Consumer<I2pGenerationOwner.Snapshot> fresh = s -> newCalls.incrementAndGet();
        assertTrue(c.admission.observe(handle, replacement, fresh));
        c.admission.removeObserver(handle, c.first, old);
        c.admission.removeObserver(handle, c.first, fresh);
        assertFalse(c.admission.observe(handle, c.first, old));
        assertFalse(c.admission.close(handle, c.first));
        c.admission.publish(); assertEquals(0, oldCalls.get()); assertEquals(1, newCalls.get());
    }

    @Test public void reentrantObserverCloseSkipsCapturedStaleDeliveryInEitherIterationOrder() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var calls = new AtomicInteger();
        assertTrue(c.admission.observe(c.admission.initialOwner(), c.first, s -> {
            calls.incrementAndGet(); c.admission.close(joined, second);
        }));
        assertTrue(c.admission.observe(joined, second, s -> {
            calls.incrementAndGet(); c.admission.close(c.admission.initialOwner(), c.first);
        }));
        c.admission.publish(); assertEquals(1, calls.get()); assertNull(c.generation.snapshot().cause);
    }

    @Test public void sharedStopUpdatesEveryObserverAndDoesNotManufactureRetirementBarriers() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var cohort = c.generation.reserveNative(c.generation.epoch());
        assertTrue(c.generation.beginServiceStart(c.generation.epoch(), cohort));
        final var worker = c.generation.acceptWorker(c.generation.epoch(), 101, 1000, 5, new Object()).worker;
        assertTrue(c.generation.claimRun(worker)); final var seen = new AtomicInteger();
        final java.util.function.Consumer<I2pGenerationOwner.Snapshot> stopped = state -> {
            assertEquals(I2pGenerationOwner.Cause.STOP, state.cause);
            assertEquals(I2pGenerationOwner.Retirement.STOPPING, state.retirement); seen.incrementAndGet();
        };
        c.admission.observe(c.admission.initialOwner(), c.first, stopped); c.admission.observe(joined, second, stopped);
        c.generation.revoke(I2pGenerationOwner.Cause.STOP); c.admission.publish(); assertEquals(2, seen.get());
        assertFalse(c.admission.current(joined, second)); assertNull(c.join(new Object()));
        assertTrue(c.generation.binderDied(worker)); assertTrue(c.generation.processAbsent(worker));
        assertEquals(I2pGenerationOwner.Retirement.STOPPING, c.generation.snapshot().retirement);
        assertTrue(c.generation.writersRetired(worker));
        assertEquals(I2pGenerationOwner.Retirement.STOPPING, c.generation.snapshot().retirement);
        assertTrue(c.generation.nativeCleared(cohort));
        assertEquals(I2pGenerationOwner.Retirement.COMPLETE, c.generation.snapshot().retirement);
    }

    @Test public void reentrantStopCannotDeliverEarlierActiveSnapshotToAnotherObserver() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var count = new AtomicInteger(); final var seen = new AtomicReference<I2pGenerationOwner.Cause>();
        final java.util.function.Consumer<I2pGenerationOwner.Snapshot> callback = state -> {
            if (count.incrementAndGet() == 1) c.generation.revoke(I2pGenerationOwner.Cause.STOP);
            else seen.set(state.cause);
        };
        c.admission.observe(c.admission.initialOwner(), c.first, callback); c.admission.observe(joined, second, callback);
        c.admission.publish(); assertEquals(2, count.get()); assertEquals(I2pGenerationOwner.Cause.STOP, seen.get());
    }

    @Test public void joinCannotResetStartupOrExpiredSessionAndAbsoluteGenerationObservation() {
        final var c = new Cell(); c.now = 599999;
        final var second = new Object(); final var joined = c.join(second); assertNotNull(joined);
        assertEquals(1, c.generation.snapshot().deadlines.remainingMs);
        c.now = 600000; assertNull(c.join(new Object()));
        assertEquals(I2pGenerationDeadlines.Reason.STARTUP_LIMIT, c.generation.snapshot().deadlines.reason);
        assertFalse(c.admission.current(joined, second));
        final var d = new Cell(); final var cohort = d.generation.reserveNative(d.generation.epoch());
        assertTrue(d.generation.beginServiceStart(d.generation.epoch(), cohort));
        final var worker = d.generation.acceptWorker(d.generation.epoch(), 102, 1000, 8, new Object()).worker;
        assertTrue(d.generation.claimRun(worker));
        assertTrue(d.generation.engineReady(worker, d.generation.policy(), d.facts.snapshot().network.token));
        d.now = 100; assertNotNull(d.generation.reportFullReady(d.generation.initialSession(), worker, cohort, d.first, new Object()));
        d.now = 1800099; assertNotNull(d.join(new Object())); assertEquals(1, d.generation.snapshot().deadlines.remainingMs);
        d.now = 1800100; assertNull(d.join(new Object()));
        assertEquals(I2pGenerationDeadlines.Reason.SESSION_LIMIT, d.generation.snapshot().deadlines.reason);
        d.now = 2400000; assertNull(d.join(new Object()));
        assertEquals(0, d.generation.snapshot().deadlines.remainingMs);
    }
    @Test public void cancellingInitialOwnerPreservesJoinedOwnerAndIndependentReadOnlyStatus() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var epoch = c.generation.epoch(); final var calls = new AtomicInteger();
        c.admission.observe(c.admission.initialOwner(), c.first, state -> calls.incrementAndGet());
        c.now = 1000; assertTrue(c.admission.cancelOwner(c.admission.initialOwner(), c.first));
        assertTrue(c.admission.withdrawn(c.admission.initialOwner(), c.first));
        assertFalse(c.admission.current(c.admission.initialOwner(), c.first));
        assertTrue(c.admission.current(joined, second)); assertNull(c.generation.snapshot().cause);
        assertSame(epoch, c.generation.epoch()); assertEquals(599000, c.generation.snapshot().deadlines.remainingMs);
        c.admission.publish(); assertEquals(1, calls.get());
        assertFalse(c.admission.cancelOwner(c.admission.initialOwner(), c.first));
    }

    @Test public void cancellingJoiningOwnerCannotCancelInitialOwnerOrRestoreCancelledSession() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        assertTrue(c.admission.cancelOwner(joined, second));
        assertTrue(c.admission.current(c.admission.initialOwner(), c.first));
        assertFalse(c.admission.current(joined, second)); assertNull(c.generation.snapshot().cause);
        assertNull(c.admission.join(c.facts.snapshot(), HOST, 443, second));
        assertNull(c.admission.receipt(joined));
    }

    @Test public void lastOwnerCancelIsCancelledUntilEveryPhysicalBarrierIsReported() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        final var cohort = c.generation.reserveNative(c.generation.epoch());
        assertTrue(c.generation.beginServiceStart(c.generation.epoch(), cohort));
        final var worker = c.generation.acceptWorker(c.generation.epoch(), 104, 1000, 9, new Object()).worker;
        assertTrue(c.generation.claimRun(worker));
        assertTrue(c.admission.cancelOwner(joined, second));
        assertTrue(c.admission.cancelOwner(c.admission.initialOwner(), c.first));
        final var displayed = new AtomicReference<I2pGenerationOwner.Snapshot>();
        assertTrue(c.admission.observe(c.admission.initialOwner(), c.first, displayed::set));
        c.admission.publish(); assertEquals(I2pGenerationOwner.Cause.CANCEL, displayed.get().cause);
        assertEquals(I2pGenerationOwner.Retirement.STOPPING, displayed.get().retirement);
        assertTrue(c.generation.binderDied(worker)); assertTrue(c.generation.processAbsent(worker));
        assertTrue(c.generation.writersRetired(worker));
        c.admission.publish(); assertEquals(I2pGenerationOwner.Retirement.STOPPING, displayed.get().retirement);
        assertTrue(c.generation.nativeCleared(cohort)); c.admission.publish();
        assertEquals(I2pGenerationOwner.Retirement.COMPLETE, displayed.get().retirement);
        assertNull(c.join(new Object()));
    }

    @Test public void staleActivityCancelCannotWithdrawReattachedOwner() {
        final var c = new Cell(); final var handle = c.admission.initialOwner();
        final var receipt = c.detach(handle, c.first); final var replacement = new Object(); c.visible(replacement);
        assertTrue(c.admission.reattachOwner(handle, c.facts.snapshot(), receipt, replacement));
        assertFalse(c.admission.cancelOwner(handle, c.first));
        assertFalse(c.admission.withdrawn(handle, replacement)); assertTrue(c.admission.current(handle, replacement));
        assertNull(c.generation.snapshot().cause);
    }

    @Test public void cancellingAttachedOwnerPreservesOtherExactConfigurationReceiptWithoutExtendingIt() {
        final var c = new Cell(); final var second = new Object(); final var joined = c.join(second);
        c.now = 100; final var receipt = c.detach(c.admission.initialOwner(), c.first);
        assertTrue(c.admission.cancelOwner(joined, second));
        assertNull(c.generation.snapshot().cause); assertTrue(c.admission.configurationGap());
        c.now = 10099; final var replacement = new Object(); c.visible(replacement);
        assertTrue(c.admission.reattachOwner(c.admission.initialOwner(), c.facts.snapshot(), receipt, replacement));
        assertTrue(c.admission.current(c.admission.initialOwner(), replacement));
        assertEquals(589901, c.generation.snapshot().deadlines.remainingMs);
    }

}
