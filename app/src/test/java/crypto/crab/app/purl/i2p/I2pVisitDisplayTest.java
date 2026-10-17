package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

/** Real generation-owner transitions; this does not fabricate Android/Binder/native proofs. */
public final class I2pVisitDisplayTest {
    @Test public void expiredClockExplainsUnclassifiedWorkerLossWithoutRewritingItsCause() {
        for (final boolean ready : new boolean[]{false, true}) {
            final var f = new Fixture();
            if (ready) {
                assertTrue(f.owner.claimRun(f.worker)); assertTrue(f.owner.engineReady(f.worker, f.policy, f.network));
                assertNotNull(f.owner.reportFullReady(f.owner.initialSession(), f.worker, f.cohort, f.renderer, new Object()));
            }
            f.clock.addAndGet(ready ? 1800000L : 600000L);
            f.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
            final var observed = f.owner.snapshot();
            assertEquals(I2pGenerationOwner.Cause.PROCESS_LOST, observed.cause);
            assertEquals(ready ? I2pGenerationDeadlines.Reason.SESSION_LIMIT : I2pGenerationDeadlines.Reason.STARTUP_LIMIT,
                    I2pVisitDisplay.observedLimit(observed));
            assertEquals("A display reason proves no physical retirement", I2pGenerationOwner.Retirement.STOPPING, observed.retirement);
        }
    }
    @Test public void earlierLossAndExplicitStopDoNotBecomeClockExpiry() {
        final var early = new Fixture(); early.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
        assertNull(I2pVisitDisplay.observedLimit(early.owner.snapshot()));
        early.clock.addAndGet(1800000L);
        assertEquals(I2pGenerationDeadlines.Reason.CANCELLED, early.owner.snapshot().deadlines.reason);
        assertNull(I2pVisitDisplay.observedLimit(early.owner.snapshot()));
        for (final var cause : new I2pGenerationOwner.Cause[]{I2pGenerationOwner.Cause.STOP, I2pGenerationOwner.Cause.BACKGROUND}) {
            final var f = new Fixture(); f.clock.addAndGet(600000L); f.owner.revoke(cause);
            assertNull(I2pVisitDisplay.observedLimit(f.owner.snapshot()));
        }
    }
    @Test public void specificWireTerminalRetainsPrecedenceOverAnExpiredClock() {
        for (final var reason : I2pWireTerminalRecord.Reason.values()) {
            final var f = new Fixture(); assertTrue(f.owner.claimRun(f.worker));
            f.clock.addAndGet(600000L); f.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
            assertTrue(f.owner.binderDied(f.worker)); assertTrue(f.owner.processAbsent(f.worker));
            assertTrue(f.owner.observeWireTerminal(f.worker, reason));
            final var observed = f.owner.snapshot();
            assertEquals(I2pGenerationDeadlines.Reason.STARTUP_LIMIT, observed.deadlines.reason);
            assertEquals(reason, observed.wireTerminal);
            assertNull(I2pVisitDisplay.observedLimit(observed));
        }
    }
    @Test public void savedStateRefusalIsAdvisoryAndCannotReplacePhysicalWriterOrNativeProof() {
        final var f = new Fixture(); assertTrue(f.owner.claimRun(f.worker));
        f.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
        assertFalse(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.SAVED_STATE_UNAVAILABLE));
        assertTrue(f.owner.binderDied(f.worker));
        assertFalse(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.SAVED_STATE_UNAVAILABLE));
        assertTrue(f.owner.processAbsent(f.worker));
        assertTrue(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.SAVED_STATE_UNAVAILABLE));
        assertEquals(I2pGenerationOwner.Retirement.STOPPING, f.owner.snapshot().retirement);
        assertTrue(f.owner.writersRetired(f.worker));
        assertEquals(I2pGenerationOwner.Retirement.STOPPING, f.owner.snapshot().retirement);
        assertTrue(f.owner.nativeCleared(f.cohort));
        assertEquals(I2pGenerationOwner.Retirement.COMPLETE, f.owner.snapshot().retirement);
    }
    @Test public void authenticatedHttpRefusalExplainsOnlyTheMatchingWorkerLoss() {
        final var f = new Fixture();
        assertEquals(I2pVisitDisplay.BootstrapRefusal.NONE, I2pVisitDisplay.bootstrapRefusal(f.owner.snapshot(), "https-status-429"));
        f.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
        assertEquals(I2pVisitDisplay.BootstrapRefusal.RATE_LIMITED, I2pVisitDisplay.bootstrapRefusal(f.owner.snapshot(), "https-status-429"));
        assertEquals(I2pVisitDisplay.BootstrapRefusal.HTTP_REFUSED, I2pVisitDisplay.bootstrapRefusal(f.owner.snapshot(), "https-status-503"));
        for (final var stage : new String[]{null, "https-status-200", "https-status-private", "https-status-429/private"})
            assertEquals(I2pVisitDisplay.BootstrapRefusal.NONE, I2pVisitDisplay.bootstrapRefusal(f.owner.snapshot(), stage));
        final var stopped = new Fixture(); stopped.owner.revoke(I2pGenerationOwner.Cause.STOP);
        assertEquals(I2pVisitDisplay.BootstrapRefusal.NONE, I2pVisitDisplay.bootstrapRefusal(stopped.owner.snapshot(), "https-status-429"));
    }
    @Test public void observedPhasesAreFiniteAndCannotReviveRetiredOrUnknownState() {
        final var f = new Fixture();
        assertEquals(I2pVisitDisplay.Phase.NONE, I2pVisitDisplay.phase(null, "connecting-client"));
        assertEquals(I2pVisitDisplay.Phase.BOOTSTRAP, I2pVisitDisplay.phase(f.owner.snapshot(), "verifying-bootstrap"));
        assertEquals(I2pVisitDisplay.Phase.CLIENT, I2pVisitDisplay.phase(f.owner.snapshot(), "connecting-client"));
        assertEquals(I2pVisitDisplay.Phase.TUNNELS, I2pVisitDisplay.phase(f.owner.snapshot(), "establishing-tunnels"));
        assertEquals(I2pVisitDisplay.Phase.VIEWER, I2pVisitDisplay.phase(f.owner.snapshot(), "engine-route-ready"));
        assertNull("A stage alone never supplies full readiness", f.owner.snapshot().firstReady);
        for (final var unknown : new String[]{null, "private-url-or-message", "connecting-client/old"})
            assertEquals(I2pVisitDisplay.Phase.UNKNOWN, I2pVisitDisplay.phase(f.owner.snapshot(), unknown));
        f.owner.revoke(I2pGenerationOwner.Cause.STOP);
        assertEquals(I2pVisitDisplay.Phase.NONE, I2pVisitDisplay.phase(f.owner.snapshot(), "engine-route-ready"));
    }
    @Test public void neverStartedDoesNotClaimVerifiedOff() {
        assertEquals(I2pVisitDisplay.State.UNSTARTED, I2pVisitDisplay.state(null, null));
    }
    @Test public void cancelNeedsAllActualBarrierReportsBeforeDisplayOff() {
        final var f = new Fixture();
        f.owner.revoke(I2pGenerationOwner.Cause.CANCEL);
        assertEquals(I2pVisitDisplay.State.STOPPING, I2pVisitDisplay.state(f.owner.snapshot(), null));
        f.owner.binderDied(f.worker);
        assertEquals(I2pVisitDisplay.State.STOPPING, I2pVisitDisplay.state(f.owner.snapshot(), null));
        f.owner.processAbsent(f.worker);
        assertEquals(I2pVisitDisplay.State.STOPPING, I2pVisitDisplay.state(f.owner.snapshot(), null));
        f.owner.nativeCleared(f.cohort);
        assertEquals(I2pVisitDisplay.State.OFF, I2pVisitDisplay.state(f.owner.snapshot(), null));
    }
    @Test public void ambiguousRetirementRemainsWarningWithoutOffOrRestart() {
        final var f = new Fixture(); f.owner.revoke(I2pGenerationOwner.Cause.STOP);
        f.owner.retirementFailed(f.worker, I2pGenerationOwner.Barrier.PROCESS);
        assertEquals(I2pVisitDisplay.State.BLOCKED, I2pVisitDisplay.state(f.owner.snapshot(), null));
        assertNull(f.owner.join(new Object()));
    }
    @Test public void engineReadyWithoutViewerLeaseIsPreparingAndHasNoFirstReadyClock() {
        final var f = new Fixture(); assertTrue(f.owner.claimRun(f.worker));
        assertTrue(f.owner.engineReady(f.worker, f.policy, f.network));
        assertEquals(I2pVisitDisplay.State.PREPARING_VIEWER, I2pVisitDisplay.state(f.owner.snapshot(), "engine-route-ready"));
        assertNull(f.owner.snapshot().firstReady);
    }
    @Test public void globalFirstReadyCannotGreenAnEntryWithoutItsOwnRendererLease() {
        final var f = new Fixture(); assertTrue(f.owner.claimRun(f.worker));
        assertTrue(f.owner.engineReady(f.worker, f.policy, f.network));
        assertNotNull(f.owner.reportFullReady(f.owner.initialSession(), f.worker, f.cohort, f.renderer, new Object()));
        assertNotNull(f.owner.snapshot().firstReady);
        assertEquals(I2pVisitDisplay.State.PREPARING_VIEWER, I2pVisitDisplay.state(f.owner.snapshot(), "engine-route-ready"));
    }
    private static final class Fixture {
        final AtomicLong clock = new AtomicLong(10000);
        final I2pRoutePolicy policy = new I2pRoutePolicy(1, Map.of());
        final Object network = new Object(), renderer = new Object();
        final I2pGenerationOwner owner = new I2pGenerationOwner(10000, clock::get, policy, network, renderer);
        final I2pGenerationOwner.Cohort cohort = owner.reserveNative(owner.epoch());
        final I2pGenerationOwner.Worker worker;
        Fixture() {
            assertTrue(owner.beginServiceStart(owner.epoch(), cohort));
            worker = owner.acceptWorker(owner.epoch(), 12, 100, 40, new Object()).worker;
        }
    }
}
