package crypto.crab.app.purl.i2p;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pGenerationDeadlines.Notice.*;
import static crypto.crab.app.purl.i2p.I2pGenerationDeadlines.Reason.*;

public final class I2pGenerationDeadlinesTest {
    @Test public void startupNoticesDiscardAndCeilingUseConfirmedStart() {
        final var clock = new AtomicLong(1000);
        final var limits = new I2pGenerationDeadlines(1000, clock::get);
        clock.set(1000 + 59_999);
        assertEquals(NONE, limits.observe().notice);
        assertFalse(limits.observe().discardPendingVisit);
        clock.set(1000 + 60_000);
        assertEquals(STILL_CONNECTING, limits.observe().notice);
        assertFalse(limits.observe().discardPendingVisit);
        clock.set(1000 + 119_999);
        assertEquals(STILL_CONNECTING, limits.observe().notice);
        assertFalse(limits.observe().discardPendingVisit);
        clock.set(1000 + 120_000);
        assertEquals(LOAD_REQUIRED, limits.observe().notice);
        assertTrue(limits.observe().discardPendingVisit);
        assertEquals(ACTIVE, limits.observe().reason);
        clock.set(600999); assertEquals(1, limits.observe().remainingMs);
        clock.set(601000); assertEquals(STARTUP_LIMIT, limits.observe().reason);
        assertFalse(limits.recordFullViewerReadiness().hasReachedFullViewerReadiness);
    }

    @Test public void cancellationSuppressesStartupNoticesWhileRetirementIsPending() {
        for (long elapsed : new long[] {59_999, 60_000, 119_999, 120_000}) {
            final var clock = new AtomicLong(elapsed - 1);
            final var limits = new I2pGenerationDeadlines(0, clock::get);
            assertEquals(CANCELLED, limits.cancel().reason);
            clock.set(elapsed);
            final var pending = limits.observe();
            assertEquals(CANCELLED, pending.reason);
            assertEquals(NONE, pending.notice);
            assertTrue(pending.discardPendingVisit);
            assertFalse(limits.recordFullViewerReadiness().hasReachedFullViewerReadiness);
        }
    }

    @Test public void missedWatchdogTickCannotRestorePendingVisitOnLateReadiness() {
        final var clock = new AtomicLong(120000);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        final var ready = limits.recordFullViewerReadiness();
        assertEquals(ACTIVE, ready.reason);
        assertTrue(ready.hasReachedFullViewerReadiness);
        assertTrue(ready.discardPendingVisit);
        assertEquals(NONE, ready.notice);
        clock.set(150000); assertTrue(limits.recordFullViewerReadiness().discardPendingVisit);
    }

    @Test public void earlyFullReadinessDoesNotInventDiscardOfAlreadyConsumedVisit() {
        final var clock = new AtomicLong(119999);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertFalse(limits.recordFullViewerReadiness().discardPendingVisit);
        clock.set(120000); assertFalse(limits.observe().discardPendingVisit);
    }

    @Test public void firstReadinessAnchorsSessionAndNoticesWithoutRenewal() {
        final var clock = new AtomicLong(90000);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(1800000, limits.recordFullViewerReadiness().remainingMs);
        // Another viewer/recovered readiness must retain the first anchor.
        clock.set(500000); assertEquals(1390000, limits.recordFullViewerReadiness().remainingMs);
        clock.set(1589999); assertEquals(NONE, limits.observe().notice);
        clock.set(1590000); assertEquals(FIVE_MINUTES, limits.observe().notice);
        clock.set(1830000); assertEquals(ONE_MINUTE, limits.observe().notice);
        clock.set(1889999); assertEquals(1, limits.observe().remainingMs);
        clock.set(1890000); assertEquals(SESSION_LIMIT, limits.observe().reason);
        assertEquals(SESSION_LIMIT, limits.recordFullViewerReadiness().reason);
    }

    @Test public void missedTicksStillReportTheEarlierApplicableStartupCeiling() {
        final var clock = new AtomicLong(2400000);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(STARTUP_LIMIT, limits.recordFullViewerReadiness().reason);
        assertFalse(limits.observe().hasReachedFullViewerReadiness);
        assertTrue(limits.observe().discardPendingVisit);
    }

    @Test public void latestAdmittedReadinessStillExpiresBeforeFortyMinutes() {
        final var clock = new AtomicLong(599999);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(ACTIVE, limits.recordFullViewerReadiness().reason);
        clock.set(2399998); assertEquals(1, limits.observe().remainingMs);
        clock.set(2399999); assertEquals(SESSION_LIMIT, limits.observe().reason);
        clock.set(2400000); assertEquals(SESSION_LIMIT, limits.observe().reason);
    }

    @Test public void cancelIsTerminalWithoutClaimingRetirement() {
        final var clock = new AtomicLong(20);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(CANCELLED, limits.cancel().reason);
        clock.set(21);
        assertEquals(CANCELLED, limits.recordFullViewerReadiness().reason);
        assertFalse(limits.observe().hasReachedFullViewerReadiness);
        assertTrue(limits.observe().discardPendingVisit);
        assertEquals(0, limits.observe().remainingMs);
    }

    @Test public void terminalReasonSurvivesLaterCancelAndClockFailure() {
        final var clock = new AtomicLong(600000);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(STARTUP_LIMIT, limits.observe().reason);
        clock.set(-1);
        assertEquals(STARTUP_LIMIT, limits.cancel().reason);
    }

    @Test public void clockRegressionNegativeOrFailureNeverRenewsGeneration() {
        final var clock = new AtomicLong(100);
        final var limits = new I2pGenerationDeadlines(0, clock::get);
        assertEquals(ACTIVE, limits.observe().reason);
        clock.set(99); assertEquals(CLOCK_UNAVAILABLE, limits.observe().reason);
        clock.set(101); assertEquals(CLOCK_UNAVAILABLE, limits.recordFullViewerReadiness().reason);
        assertEquals(CLOCK_UNAVAILABLE, new I2pGenerationDeadlines(0, () -> -1).observe().reason);
        assertEquals(CLOCK_UNAVAILABLE, new I2pGenerationDeadlines(0, () -> {
            throw new IllegalStateException("synthetic unavailable clock");
        }).observe().reason);
        assertEquals(CLOCK_UNAVAILABLE, new I2pGenerationDeadlines(100, () -> 99).observe().reason);
    }

    @Test public void largeMonotonicValuesUseDifferencesWithoutDeadlineOverflow() {
        final long start = Long.MAX_VALUE - 600000;
        final var clock = new AtomicLong(start);
        final var limits = new I2pGenerationDeadlines(start, clock::get);
        assertEquals(600000, limits.observe().remainingMs);
        clock.set(Long.MAX_VALUE - 1); assertEquals(1, limits.observe().remainingMs);
        clock.set(Long.MAX_VALUE); assertEquals(STARTUP_LIMIT, limits.observe().reason);
    }

    @Test public void cancelRacingReadinessCannotLeaveAdmissionOpenOrRenewAuthority() throws Exception {
        final var limits = new I2pGenerationDeadlines(0, () -> 120000);
        race(() -> limits.cancel(), () -> limits.recordFullViewerReadiness());
        assertEquals(CANCELLED, limits.observe().reason);
        assertTrue(limits.observe().discardPendingVisit);
        assertEquals(CANCELLED, limits.recordFullViewerReadiness().reason);
    }

    @Test public void expiryRacingReadinessAlwaysRefusesAtExactCeiling() throws Exception {
        final var limits = new I2pGenerationDeadlines(0, () -> 600000);
        race(() -> limits.observe(), () -> limits.recordFullViewerReadiness());
        assertEquals(STARTUP_LIMIT, limits.observe().reason);
        assertFalse(limits.observe().hasReachedFullViewerReadiness);
    }

    private static void race(final Runnable first, final Runnable second) throws Exception {
        final var arrived = new CountDownLatch(2);
        final var release = new CountDownLatch(1);
        final var done = new CountDownLatch(2);
        final var failure = new AtomicReference<Throwable>();
        final Thread[] threads = new Thread[2];
        final Runnable[] actions = { first, second };
        for (int i = 0; i < 2; i++) {
            final Runnable action = actions[i];
            threads[i] = new Thread(() -> {
                try {
                    arrived.countDown();
                    if (!release.await(2, TimeUnit.SECONDS)) throw new AssertionError("Barrier expired");
                    action.run();
                } catch (Throwable failed) { failure.compareAndSet(null, failed); }
                finally { done.countDown(); }
            });
            threads[i].setDaemon(true);
            threads[i].start();
        }
        try {
            assertTrue("Both contenders arrived", arrived.await(2, TimeUnit.SECONDS));
            release.countDown();
            assertTrue("Both contenders retired", done.await(2, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError(failure.get());
        } finally {
            release.countDown();
            for (final var thread : threads) { thread.interrupt(); thread.join(2000); }
        }
    }
}
