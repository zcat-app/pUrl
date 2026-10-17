package crypto.crab.app.purl.i2p;
import org.junit.Test;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pGenerationOwner.*;
public final class I2pWireObservationTest {
    private static final class Fixture {
        final AtomicLong clock = new AtomicLong(100);
        final I2pGenerationOwner owner = new I2pGenerationOwner(100, clock::get,
                new I2pRoutePolicy(1, Collections.emptyMap()), new Object(), new Object());
        final Cohort cohort = owner.reserveNative(owner.epoch());
        final Worker worker;
        Fixture() {
            assertTrue(owner.beginServiceStart(owner.epoch(), cohort));
            worker = owner.acceptWorker(owner.epoch(), 10, 100, 50, new Object()).worker;
            assertTrue(owner.claimRun(worker));
        }
        void dead() { assertTrue(owner.binderDied(worker)); assertTrue(owner.processAbsent(worker)); }
    }
    @Test public void reasonRequiresBothOriginalProcessFactsAndGrantsNoBarrier() {
        final var f = new Fixture(); final var reason = I2pWireTerminalRecord.Reason.BYTE_LIMIT;
        assertFalse(f.owner.observeWireTerminal(f.worker, reason)); f.owner.binderDied(f.worker);
        assertFalse(f.owner.observeWireTerminal(f.worker, reason)); f.owner.processAbsent(f.worker);
        assertTrue(f.owner.observeWireTerminal(f.worker, reason));
        assertEquals(Cause.PROCESS_LOST, f.owner.snapshot().cause);
        assertEquals(reason, f.owner.snapshot().wireTerminal);
        assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        f.owner.nativeCleared(f.cohort); assertEquals(Retirement.STOPPING, f.owner.snapshot().retirement);
        f.owner.writersRetired(f.worker); assertEquals(Retirement.COMPLETE, f.owner.snapshot().retirement);
    }
    @Test public void everyPriorExplicitOrNegativeReasonRetainsPrecedence() {
        for (final var cause : Cause.values()) {
            if (cause == Cause.PROCESS_LOST) continue;
            final var f = new Fixture(); f.owner.revoke(cause); f.dead();
            assertTrue(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.BYTE_LIMIT));
            assertEquals(cause, f.owner.snapshot().cause); assertNull(f.owner.snapshot().wireTerminal);
        }
    }
    @Test public void foreignMissingAndRepeatedTerminalObservationAreRefused() {
        final var f = new Fixture(); final var other = new Fixture(); f.dead();
        assertFalse(f.owner.observeWireTerminal(other.worker, I2pWireTerminalRecord.Reason.BYTE_LIMIT));
        assertFalse(f.owner.observeWireTerminal(f.worker, null));
        assertTrue(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.BYTE_LIMIT));
        assertFalse(f.owner.observeWireTerminal(f.worker, I2pWireTerminalRecord.Reason.STOP));
        assertEquals(I2pWireTerminalRecord.Reason.BYTE_LIMIT, f.owner.snapshot().wireTerminal);
    }
    @Test public void snapshotsAreMonotoneOriginalAndDoNotGrantReadiness() {
        final var f = new Fixture(); final var other = new Fixture();
        final var first = new WireObservation(101, 10, 20, 30, 1, 1, 2);
        assertFalse(f.owner.observeWire(other.worker, first)); assertTrue(f.owner.observeWire(f.worker, first));
        assertEquals(Retirement.ACTIVE, f.owner.snapshot().retirement);
        assertFalse(f.owner.observeWire(f.worker, new WireObservation(100, 11, 20, 31, 1, 0, 2)));
        assertFalse(f.owner.observeWire(f.worker, new WireObservation(102, 9, 22, 31, 1, 0, 2)));
        assertFalse(f.owner.observeWire(f.worker, new WireObservation(103, 11, 22, 33, 1, 0, 3)));
        assertSame(first, f.owner.snapshot().wire);
        f.owner.revoke(Cause.STOP);
        assertFalse(f.owner.observeWire(f.worker, new WireObservation(103, 11, 22, 33, 1, 0, 2)));
        assertSame(first, f.owner.snapshot().wire);
    }
    @Test public void malformedOrOverflowingCountersAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new WireObservation(1, -1, 2, 1, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WireObservation(1, Long.MAX_VALUE, 1, 0, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WireObservation(1, 1, 2, 4, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WireObservation(1, 1, 2, 3, 2, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WireObservation(1, 1, 2, 3, 1, 2, 1));
    }
}
