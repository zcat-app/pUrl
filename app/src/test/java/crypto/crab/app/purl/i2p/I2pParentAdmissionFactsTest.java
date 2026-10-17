package crypto.crab.app.purl.i2p;

import org.junit.Test;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Signal.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Refusal.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Visibility.VISIBLE;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Visibility.UNOWNED;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Visibility.CONFIGURATION_GAP;

public final class I2pParentAdmissionFactsTest {
    private static final class Cell {
        final I2pParentAdmissionFacts facts = new I2pParentAdmissionFacts();
        final I2pParentAdmissionFacts.Registration registration;
        final Object activity = new Object();
        final String network = new String("default-a");
        Cell(boolean blocking, boolean suspension) {
            registration = facts.start(blocking, suspension);
            facts.created(registration, activity); facts.started(registration, activity);
            facts.device(registration, YES, YES); facts.available(registration, network);
            facts.capabilities(registration, network, YES, YES, YES, YES);
            facts.blocked(registration, network, false);
        }
        Cell() { this(true, true); }
        I2pParentAdmissionFacts.Snapshot now() { return facts.snapshot(); }
        void good() {
            facts.device(registration, YES, YES);
            facts.capabilities(registration, network, YES, YES, YES, YES);
            facts.blocked(registration, network, false);
        }
    }
    @Test public void unknownUntilEveryRequiredObservationAndNoImplicitVisibleOwner() {
        var f = new I2pParentAdmissionFacts(); var r = f.start(true, true); Object activity = new Object();
        f.started(r, activity); assertEquals(0, f.snapshot().visibleActivities); assertNull(f.snapshot().fence);
        f.created(r, activity); f.started(r, activity); assertEquals(DEVICE_UNKNOWN, f.snapshot().refusal);
        f.device(r, YES, YES); assertEquals(NO_DEFAULT, f.snapshot().refusal);
        f.available(r, "a"); assertEquals(CAPABILITIES_UNKNOWN, f.snapshot().refusal);
        f.capabilities(r, "a", YES, YES, YES, YES); assertEquals(BLOCKING_UNKNOWN, f.snapshot().refusal);
        f.blocked(r, "a", false); assertNotNull(f.snapshot().fence); assertTrue(f.snapshot().fence.isCurrent());
    }
    @Test public void duplicatesDoNotCreateOwnersAndDestroyedIdentityCannotRestart() {
        var c = new Cell(); var fence = c.now().fence;
        c.facts.created(c.registration, c.activity); c.facts.started(c.registration, c.activity);
        assertEquals(1, c.now().visibleActivities); assertSame(fence, c.now().fence);
        c.facts.stopped(c.registration, c.activity, false); c.facts.stopped(c.registration, c.activity, true);
        assertEquals(UNOWNED, c.now().visibility); assertFalse(fence.isCurrent());
        c.facts.destroyed(c.registration, c.activity); long before = c.now().revision;
        c.facts.started(c.registration, c.activity); c.facts.stopped(c.registration, c.activity, false);
        assertEquals(before, c.now().revision); assertEquals(0, c.now().visibleActivities);
    }
    @Test public void equalActivityValuesRemainDistinctVisibleOwners() {
        var c = new Cell(); Object a = new String("same"), b = new String("same");
        c.facts.created(c.registration, a); c.facts.started(c.registration, a);
        c.facts.created(c.registration, b); c.facts.started(c.registration, b);
        c.facts.stopped(c.registration, c.activity, false); var fence = c.now().fence;
        assertEquals(2, c.now().visibleActivities);
        c.facts.stopped(c.registration, a, false); assertSame(fence, c.now().fence);
        c.facts.destroyed(c.registration, a); assertEquals(1, c.now().visibleActivities);
        c.facts.stopped(c.registration, b, false); assertFalse(fence.isCurrent()); assertNull(c.now().fence);
    }
    @Test public void anotherVisibleOwnerPreservesItsObservationFence() {
        var c = new Cell(); Object other = new Object(); var fence = c.now().fence;
        c.facts.created(c.registration, other); c.facts.started(c.registration, other);
        c.facts.stopped(c.registration, c.activity, true); c.facts.destroyed(c.registration, c.activity);
        assertEquals(VISIBLE, c.now().visibility); assertEquals(1, c.now().visibleActivities); assertSame(fence, c.now().fence);
    }
    @Test public void configurationGapRevokesImmediatelyWithoutTimerOrReattachAuthority() {
        var c = new Cell(); var old = c.now().fence;
        c.facts.stopped(c.registration, c.activity, true); assertFalse(old.isCurrent());
        assertEquals(CONFIGURATION_GAP, c.now().visibility); assertNull(c.now().fence);
        c.facts.destroyed(c.registration, c.activity); assertEquals(CONFIGURATION_GAP, c.now().visibility);
        Object replacement = new Object(); c.facts.created(c.registration, replacement); assertNull(c.now().fence);
        c.facts.started(c.registration, replacement); assertNotSame(old, c.now().fence); assertFalse(old.isCurrent());
    }
    @Test public void stopOrLockDoesNotBecomeEligibleByDeviceUnlockAlone() {
        var c = new Cell(); var old = c.now().fence;
        c.facts.stopped(c.registration, c.activity, false); c.facts.device(c.registration, YES, YES);
        assertEquals(UNOWNED, c.now().visibility); assertNull(c.now().fence); assertFalse(old.isCurrent());
        c.facts.started(c.registration, c.activity); var second = c.now().fence;
        c.facts.device(c.registration, NO, UNKNOWN); assertFalse(second.isCurrent()); assertEquals(DEVICE_INACTIVE, second.revokedBecause());
        c.facts.device(c.registration, YES, YES); assertFalse(second.isCurrent()); assertNotSame(second, c.now().fence);
    }
    @Test public void equalNetworkObjectsUseSameOpaqueIdentity() {
        var c = new Cell(); Object token = c.now().network.token; var fence = c.now().fence;
        c.facts.available(c.registration, new String(c.network));
        c.facts.capabilities(c.registration, new String(c.network), YES, YES, YES, YES);
        c.facts.blocked(c.registration, new String(c.network), false);
        assertSame(token, c.now().network.token); assertSame(fence, c.now().fence);
    }
    @Test public void replacementRevokesBeforeCapabilitiesAndOldCallbacksCannotRestoreIt() {
        var c = new Cell(); var old = c.now().fence; Object token = c.now().network.token;
        c.facts.available(c.registration, "replacement"); assertFalse(old.isCurrent());
        assertEquals(NETWORK_REPLACED, old.revokedBecause()); assertNull(c.now().fence); assertNotSame(token, c.now().network.token);
        long revision = c.now().revision;
        c.facts.capabilities(c.registration, c.network, YES, YES, YES, YES);
        c.facts.blocked(c.registration, c.network, false); c.facts.lost(c.registration, c.network);
        assertEquals(revision, c.now().revision); assertNull(c.now().fence);
        c.facts.capabilities(c.registration, "replacement", YES, YES, YES, YES);
        c.facts.blocked(c.registration, "replacement", false); assertNotNull(c.now().fence); assertFalse(old.isCurrent());
    }
    @Test public void lossAndReturnOfEqualNetworkCannotReviveOldToken() {
        var c = new Cell(); var old = c.now().fence; Object token = c.now().network.token;
        c.facts.lost(c.registration, new String(c.network)); assertFalse(old.isCurrent()); assertEquals(NO_DEFAULT, c.now().refusal);
        c.facts.available(c.registration, new String(c.network)); c.good();
        assertNotSame(token, c.now().network.token); assertNotSame(old, c.now().fence); assertFalse(old.isCurrent());
    }
    @Test public void eachNegativeCapabilityRevokesAtEffectBoundary() {
        for (int field = 0; field < 4; field++) {
            var c = new Cell(); var old = c.now().fence;
            c.facts.capabilities(c.registration, c.network, field == 0 ? NO : YES, field == 1 ? NO : YES,
                    field == 2 ? NO : YES, field == 3 ? NO : YES);
            assertFalse(old.isCurrent()); assertNull(c.now().fence);
            c.good(); assertFalse(old.isCurrent()); assertNotSame(old, c.now().fence);
        }
        var c = new Cell(); var old = c.now().fence; c.facts.blocked(c.registration, c.network, true);
        assertFalse(old.isCurrent()); assertEquals(BLOCKED, c.now().refusal);
    }
    @Test public void requiredUnknownFactsNeverKeepFence() {
        for (int field = 0; field < 4; field++) {
            var c = new Cell(); var old = c.now().fence;
            c.facts.capabilities(c.registration, c.network, field == 0 ? UNKNOWN : YES, field == 1 ? UNKNOWN : YES,
                    field == 2 ? UNKNOWN : YES, field == 3 ? UNKNOWN : YES);
            assertFalse(old.isCurrent()); assertNull(c.now().fence);
        }
        var c = new Cell(); var old = c.now().fence; c.facts.device(c.registration, UNKNOWN, YES);
        assertFalse(old.isCurrent()); assertEquals(DEVICE_UNKNOWN, c.now().refusal);
    }
    @Test public void missingPublicApiFactsStayUnsupportedEvenWithSyntheticPositivePayloads() {
        var api26 = new Cell(false, false); assertNull(api26.now().fence);
        assertEquals(UNSUPPORTED, api26.now().network.unsuspended); assertEquals(UNSUPPORTED, api26.now().network.unblocked);
        assertEquals(SUSPENSION_UNSUPPORTED, api26.now().refusal);
        var api28 = new Cell(false, true); assertNull(api28.now().fence); assertEquals(BLOCKING_UNSUPPORTED, api28.now().refusal);
        assertEquals(UNSUPPORTED, api28.now().network.unblocked);
    }
    @Test public void staleRegistrationEventsCannotMutateNewObservation() {
        var c = new Cell(); var old = c.now().fence; c.facts.stop(c.registration); var fresh = c.facts.start(true, true);
        long revision = c.now().revision;
        c.facts.created(c.registration, new Object()); c.facts.started(c.registration, c.activity);
        c.facts.device(c.registration, YES, YES); c.facts.available(c.registration, "old");
        c.facts.capabilities(c.registration, "old", YES, YES, YES, YES); c.facts.blocked(c.registration, "old", false);
        c.facts.lost(c.registration, "old"); c.facts.unavailable(c.registration); c.facts.stop(c.registration);
        assertEquals(revision, c.now().revision); assertFalse(old.isCurrent()); assertNull(c.now().fence);
        c.facts.created(fresh, c.activity); c.facts.started(fresh, c.activity); assertEquals(1, c.now().visibleActivities);
    }
    @Test public void unavailableObservationIsStickyUntilExplicitNewRegistration() {
        var c = new Cell(); var old = c.now().fence;
        c.facts.unavailable(c.registration); c.good(); c.facts.available(c.registration, "other");
        assertFalse(old.isCurrent()); assertNull(c.now().fence); assertEquals(OBSERVATION_FAILED, c.now().refusal);
    }
    @Test public void closeFencesBeforeAnyLaterObservationAndDoubleStartRefuses() {
        var c = new Cell(); var old = c.now().fence;
        try { c.facts.start(true, true); fail(); } catch (IllegalStateException expected) { }
        c.facts.stop(c.registration); assertFalse(old.isCurrent()); assertEquals(CLOSED, old.revokedBecause());
        c.good(); assertEquals(CLOSED, c.now().refusal); assertNull(c.now().fence);
    }
    @Test public void transientLockDuringGapSurvivesLaterPositiveSnapshot() {
        var c = new Cell(); var old = c.now().fence;
        var gap = c.facts.stopped(c.registration, c.activity, true);
        var locked = c.facts.device(c.registration, NO, NO);
        c.facts.device(c.registration, YES, YES);
        var restored = c.facts.started(c.registration, c.activity);
        assertEquals(CONFIGURATION_GAP, gap.visibility); assertEquals(YES, gap.interactive);
        assertEquals(NO, locked.interactive); assertEquals(NO, locked.unlocked);
        assertEquals(VISIBLE, restored.visibility); assertNotNull(restored.fence);
        assertTrue(gap.revision < locked.revision); assertTrue(locked.revision < restored.revision);
        assertSame(gap.registration, locked.registration); assertSame(locked.registration, restored.registration);
        assertFalse(old.isCurrent());
        // Listener ordering cannot erase the already returned lock event or revive the old fence.
    }
}
