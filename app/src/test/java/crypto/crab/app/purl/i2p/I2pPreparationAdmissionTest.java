package crypto.crab.app.purl.i2p;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Signal.*;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

/** Synthetic event composition only; not Android process, route or naming authority evidence. */
public final class I2pPreparationAdmissionTest {
    private static final class Cell {
        long now;
        final Object activity = new Object();
        final String network = new String("network");
        final I2pParentAdmissionFacts facts = new I2pParentAdmissionFacts();
        final I2pParentAdmissionFacts.Registration registration = facts.start(true, true);
        final I2pGenerationOwner owner;
        final I2pPreparationAdmission admission;
        Cell() {
            facts.created(registration, activity); facts.started(registration, activity);
            facts.device(registration, YES, YES); facts.available(registration, network);
            facts.capabilities(registration, network, YES, YES, YES, YES); facts.blocked(registration, network, false);
            owner = new I2pGenerationOwner(0, () -> now, new I2pRoutePolicy(1, Map.of()), facts.snapshot().network.token, activity);
            admission = new I2pPreparationAdmission(facts.snapshot(), owner);
        }
        void resume(Object replacement) { facts.created(registration, replacement); facts.started(registration, replacement); }
    }

    @Test public void actualStopDetachesBeforeDeferredMainWorkAndCannotShiftTenSecondOrigin() {
        final var c = new Cell(); c.now = 100;
        final var gap = c.facts.stopped(c.registration, c.activity, true);
        final var receipt = c.admission.detachAtConfigurationStop(gap); assertNotNull(receipt);
        assertFalse(c.admission.current());
        // Snapshot display/progress is delayed; lifecycle detach already captured the actual origin.
        c.now = 10100; c.admission.accept(gap); c.resume(new Object());
        assertFalse(c.admission.canReattach(c.facts.snapshot()));
        assertNull(c.owner.reattach(receipt, new Object()));
        assertEquals(I2pGenerationOwner.Cause.OWNER_LOST, c.owner.snapshot().cause);
    }

    @Test public void duplicateAndCrossThreadGapSnapshotsCannotReplaceReceiptOrRestartOrigin() {
        final var c = new Cell(); c.now = 100;
        final var gap = c.facts.stopped(c.registration, c.activity, true);
        final var receipt = c.admission.detachAtConfigurationStop(gap); assertNotNull(receipt);
        c.now = 9000;
        final var duplicate = c.facts.device(c.registration, YES, YES);
        c.admission.accept(duplicate); assertNull(c.admission.detachAtConfigurationStop(duplicate));
        c.now = 10100; c.resume(new Object());
        assertFalse(c.admission.canReattach(c.facts.snapshot()));
        assertNull(c.owner.reattach(receipt, new Object()));
    }

    @Test public void exactOwnerConfigurationStopSuspendsEvenWhenAnotherActivityRemainsVisible() {
        final var c = new Cell(); final Object other = new Object(); c.resume(other);
        final var stopped = c.facts.stopped(c.registration, c.activity, true);
        assertEquals(I2pParentAdmissionFacts.Visibility.VISIBLE, stopped.visibility);
        final var receipt = c.admission.detachAtConfigurationStop(stopped); assertNotNull(receipt);
        assertFalse(c.admission.current()); assertNull(c.owner.snapshot().cause);
        final Object replacement = new Object(); c.now = 9999; c.resume(replacement);
        assertTrue(c.admission.reattachOwner(c.facts.snapshot(), receipt, replacement));
        assertTrue(c.admission.current()); assertNull(c.owner.reattach(receipt, new Object()));
    }

    @Test public void currentCommandsStaySuspendedUntilExactOwnerReceiptSucceeds() {
        final var c = new Cell();
        final var receipt = c.admission.detachAtConfigurationStop(c.facts.stopped(c.registration, c.activity, true));
        final Object replacement = new Object(); c.resume(replacement);
        assertTrue(c.admission.canReattach(c.facts.snapshot())); assertFalse(c.admission.current());
        final var other = new Cell();
        final var foreign = other.owner.detachForRecreation(other.owner.initialSession());
        assertFalse(c.admission.reattachOwner(c.facts.snapshot(), foreign, replacement));
        assertFalse(c.admission.current());
        assertTrue(c.admission.reattachOwner(c.facts.snapshot(), receipt, replacement)); assertTrue(c.admission.current());
        assertFalse(c.admission.reattachOwner(c.facts.snapshot(), receipt, new Object()));
    }

    @Test public void transientMeteredEventDeliveredAfterNewPositiveStillEndsExactAttempt() {
        final var c = new Cell();
        final var negative = c.facts.capabilities(c.registration, c.network, YES, YES, NO, YES);
        final var positive = c.facts.capabilities(c.registration, c.network, YES, YES, YES, YES);
        c.admission.accept(positive); assertNull(c.owner.snapshot().cause);
        assertFalse(c.admission.current()); // Old observation does not revive with positive capabilities.
        c.admission.accept(negative);
        assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, c.owner.snapshot().cause);
        assertFalse(c.admission.canReattach(positive));
    }

    @Test public void configurationReceiptReattachesOnlySameIntervalBeforeTenSeconds() {
        final var c = new Cell(); final var session = c.owner.initialSession();
        final var initial = c.owner.prepareInitialVisit(session, "https://example.i2p/");
        final var gap = c.facts.stopped(c.registration, c.activity, true);
        c.admission.accept(gap); assertNull(c.owner.snapshot().cause); assertFalse(c.admission.current());
        final var receipt = c.owner.detachForRecreation(session); assertNotNull(receipt);
        final Object replacement = new Object(); c.now = 9999; c.resume(replacement);
        assertTrue(c.admission.canReattach(c.facts.snapshot()));
        assertSame(session, c.owner.reattach(receipt, replacement));
        assertNull(c.owner.consume(initial, null)); assertNull(c.owner.snapshot().cause);
        assertNull(c.owner.reattach(receipt, new Object()));
    }

    @Test public void lockDuringConfigurationGapCannotDisappearBehindLaterPositive() {
        final var c = new Cell();
        c.admission.accept(c.facts.stopped(c.registration, c.activity, true));
        final var receipt = c.owner.detachForRecreation(c.owner.initialSession());
        final var locked = c.facts.device(c.registration, YES, NO);
        c.facts.device(c.registration, YES, YES); c.resume(new Object());
        c.admission.accept(c.facts.snapshot()); c.admission.accept(locked);
        assertEquals(I2pGenerationOwner.Cause.LOCKED, c.owner.snapshot().cause);
        assertFalse(c.admission.canReattach(c.facts.snapshot()));
        assertNull(c.owner.reattach(receipt, new Object()));
    }

    @Test public void equalNetworkReappearanceIsAReplacementNotContinuity() {
        final var c = new Cell();
        final var lost = c.facts.lost(c.registration, c.network);
        c.facts.available(c.registration, new String("network"));
        c.facts.capabilities(c.registration, c.network, YES, YES, YES, YES);
        c.facts.blocked(c.registration, c.network, false);
        c.admission.accept(c.facts.snapshot()); c.admission.accept(lost);
        assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, c.owner.snapshot().cause);
        assertFalse(c.admission.canReattach(c.facts.snapshot()));
    }

    @Test public void backgroundCannotRestoreWithLaterActivityAndExpiredGapCannotReattach() {
        final var c = new Cell();
        final var background = c.facts.stopped(c.registration, c.activity, false);
        c.resume(new Object()); c.admission.accept(c.facts.snapshot()); c.admission.accept(background);
        assertEquals(I2pGenerationOwner.Cause.BACKGROUND, c.owner.snapshot().cause);
        final var d = new Cell(); d.admission.accept(d.facts.stopped(d.registration, d.activity, true));
        final var receipt = d.owner.detachForRecreation(d.owner.initialSession());
        d.now = 10000; d.resume(new Object());
        assertFalse(d.admission.canReattach(d.facts.snapshot())); assertNull(d.owner.reattach(receipt, new Object()));
        assertEquals(I2pGenerationOwner.Cause.OWNER_LOST, d.owner.snapshot().cause);
    }

    @Test public void foreignRegistrationAndPreActionEventCannotEndAnotherAttempt() {
        final var old = new Cell(); final var negative = old.facts.device(old.registration, YES, NO);
        old.facts.device(old.registration, YES, YES);
        final var fresh = new I2pGenerationOwner(0, () -> 0, new I2pRoutePolicy(1, Map.of()),
                old.facts.snapshot().network.token, old.activity);
        final var gate = new I2pPreparationAdmission(old.facts.snapshot(), fresh);
        gate.accept(negative); gate.accept(new Cell().facts.snapshot());
        assertNull(fresh.snapshot().cause); assertTrue(gate.current());
    }

    @Test public void exactStartedActivityMembershipCannotBeInventedByEqualValues() {
        final var c = new Cell(); final Object a = new String("equal"), b = new String("equal");
        c.facts.created(c.registration, a); c.facts.started(c.registration, a);
        assertTrue(c.facts.isVisibleActivity(a)); assertFalse(c.facts.isVisibleActivity(b));
        c.facts.stopped(c.registration, a, true); assertFalse(c.facts.isVisibleActivity(a));
        c.facts.started(c.registration, a); c.facts.unavailable(c.registration);
        assertFalse(c.facts.isVisibleActivity(a));
    }
}
