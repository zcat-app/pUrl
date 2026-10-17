package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import org.junit.Test;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

/** Real owner receipts through the same arithmetic used by Controller and Service; no Binder proof. */
public final class I2pFirstReadyProtocolTest {
    @Test public void nonzeroBootTimeConvertsOwnerDurationBeforeWorkerValidation() throws Exception {
        final var f = new Fixture(86400000L);
        f.readyAfter(90000L);
        final var receipt = f.owner.snapshot().firstReady;
        assertEquals(90000L, receipt.elapsedAtReadinessMs);
        final long transmitted = I2pPreparationProtocol.firstReadyAt(receipt);
        assertEquals(86490000L, transmitted);
        assertEquals(88290000L, I2pPreparationProtocol.firstReadyDeadline(
                f.start, transmitted, f.clock.get(), f.start + 600000L));
        // The former controller payload was a duration and fails the unchanged worker range rule.
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(
                f.start, receipt.elapsedAtReadinessMs, f.clock.get(), f.start + 600000L));
    }

    @Test public void smallBootOffsetMustNotShortenTheWorkerSession() throws Exception {
        final var f = new Fixture(1000L); f.readyAfter(90000L);
        final long transmitted = I2pPreparationProtocol.firstReadyAt(f.owner.snapshot().firstReady);
        assertEquals(91000L, transmitted);
        final long deadline = I2pPreparationProtocol.firstReadyDeadline(f.start, transmitted, 501000L, 601000L);
        assertEquals(1891000L, deadline);
        assertEquals(f.owner.snapshot().deadlines.remainingMs, deadline - f.clock.get());
    }

    @Test public void laterReadinessAndDelayedDeliveryRetainOriginalDeadline() throws Exception {
        final var f = new Fixture(86400000L); f.readyAfter(90000L);
        final var original = f.owner.snapshot().firstReady;
        final long firstDeadline = I2pPreparationProtocol.firstReadyDeadline(f.start,
                I2pPreparationProtocol.firstReadyAt(original), f.clock.get(), f.start + 600000L);
        f.clock.set(f.start + 500000L);
        final Object secondRenderer = new Object();
        final var second = f.owner.join(secondRenderer);
        assertNotNull(f.owner.reportFullReady(second, f.worker, f.cohort, secondRenderer, new Object()));
        assertSame(original, f.owner.snapshot().firstReady);
        final long laterDeadline = I2pPreparationProtocol.firstReadyDeadline(f.start,
                I2pPreparationProtocol.firstReadyAt(f.owner.snapshot().firstReady), f.clock.get(), f.start + 600000L);
        assertEquals(firstDeadline, laterDeadline);
        assertEquals(f.owner.snapshot().deadlines.remainingMs, laterDeadline - f.clock.get());
    }

    @Test public void invalidFutureExpiredAndOverflowClocksRefuse() throws Exception {
        refused(() -> I2pPreparationProtocol.firstReadyAt(null));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(-1, 0, 0, 600000));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(1000, 999, 1001, 601000));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(1000, 1002, 1001, 601000));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(1000, 601000, 601000, 700000));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(1000, 2000, 601000, 601000));
        refused(() -> I2pPreparationProtocol.firstReadyDeadline(Long.MAX_VALUE - 100,
                Long.MAX_VALUE - 50, Long.MAX_VALUE - 49, Long.MAX_VALUE));
        final var nearMaximum = new Fixture(Long.MAX_VALUE - 100); nearMaximum.readyAfter(50);
        assertEquals(Long.MAX_VALUE - 50, I2pPreparationProtocol.firstReadyAt(nearMaximum.owner.snapshot().firstReady));
    }

    private interface Io { void run() throws IOException; }
    private static void refused(Io action) throws Exception {
        try { action.run(); fail("Invalid first-readiness clock accepted"); }
        catch (IOException expected) { /* fail closed */ }
    }
    private static final class Fixture {
        final long start;
        final AtomicLong clock;
        final Object network = new Object(), renderer = new Object(), binder = new Object();
        final I2pRoutePolicy policy = new I2pRoutePolicy(1, Collections.emptyMap());
        final I2pGenerationOwner owner;
        final I2pGenerationOwner.Cohort cohort;
        final I2pGenerationOwner.Worker worker;
        Fixture(long start) {
            this.start = start; clock = new AtomicLong(start);
            owner = new I2pGenerationOwner(start, clock::get, policy, network, renderer);
            cohort = owner.reserveNative(owner.epoch()); assertNotNull(cohort);
            assertTrue(owner.beginServiceStart(owner.epoch(), cohort));
            worker = owner.acceptWorker(owner.epoch(), 10, 100, 50, binder).worker;
            assertTrue(owner.claimRun(worker)); assertTrue(owner.engineReady(worker, policy, network));
        }
        void readyAfter(long elapsed) {
            clock.set(start + elapsed);
            assertNotNull(owner.reportFullReady(owner.initialSession(), worker, cohort, renderer, new Object()));
        }
    }
}
