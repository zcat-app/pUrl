package crypto.crab.app.purl.i2p;

import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

/** Actual connected slot ownership; neither fake Android nor a physical-retirement receipt.
 * Controlled clock tests the unchanged fixed30s boundary. Threads prove observer independence. */
public final class I2pFetchWatchdogSlotTest {
    @Test public void registrationIsVisibleBeforeExternalWorkAndChecksCannotRenewIt() throws Exception {
        final var now = new AtomicLong(100); final var ceiling = new AtomicLong(600100);
        final var slot = new I2pFetchWatchdogSlot(now::get, ceiling::get);
        final var window = slot.begin();
        assertEquals(30000, window.remainingMs()); assertFalse(slot.expired());
        now.set(15000); ceiling.set(1800000);
        for (int i = 0; i < 10; i++) window.check();
        assertEquals(15100, window.remainingMs());
        now.set(30100); assertTrue(slot.expired()); failure(window::check);
    }
    @Test(timeout = 10000) public void independentExpiryObservationDoesNotWaitForAnOccupiedWorker() throws Exception {
        final var now = new AtomicLong(100); final var slot = new I2pFetchWatchdogSlot(now::get, () -> 600100);
        final var registered = slot.begin();
        final var occupied = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var observed = new CountDownLatch(1); final var terminal = new AtomicBoolean();
        final var worker = new Thread(() -> {
            occupied.countDown();
            try { release.await(); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }, "p046-owned-blocked-fetch-fixture");
        final var observer = new Thread(() -> { terminal.set(slot.expired()); observed.countDown(); }, "p046-existing-watchdog-fixture");
        worker.start();
        try {
            assertTrue(occupied.await(2, TimeUnit.SECONDS)); now.set(30100); observer.start();
            assertTrue("Observer waited for worker", observed.await(2, TimeUnit.SECONDS));
            assertTrue(terminal.get()); assertTrue("Worker unexpectedly returned", worker.isAlive());
            failure(registered::closeAfterChannelClosure); assertTrue(slot.expired());
        } finally { release.countDown(); worker.join(2000); observer.join(2000); }
        assertFalse(worker.isAlive()); assertFalse(observer.isAlive());
    }
    @Test public void lateCloseAndSecondFetchCannotDiscardExpiredRegistration() throws Exception {
        final var now = new AtomicLong(0); final var slot = new I2pFetchWatchdogSlot(now::get, () -> 600000);
        final var window = slot.begin(); now.set(30000);
        failure(window::closeAfterChannelClosure); assertTrue(slot.expired());
        failure(slot::begin); failure(window::remainingMs); assertTrue(slot.expired());
    }
    @Test public void earlierGenerationCeilingRollbackAndUnavailableClockAreStickyRefusals() throws Exception {
        final var now = new AtomicLong(100); final var ceiling = new AtomicLong(1000);
        final var shortSlot = new I2pFetchWatchdogSlot(now::get, ceiling::get); final var shortWindow = shortSlot.begin();
        assertEquals(900, shortWindow.remainingMs()); ceiling.set(600100);
        assertEquals("Extending generation cannot extend this fetch", 900, shortWindow.remainingMs());
        ceiling.set(101); now.set(101);
        failure(shortWindow::check); assertTrue(shortSlot.expired());
        now.set(100); ceiling.set(600100);
        final var rollback = new I2pFetchWatchdogSlot(now::get, ceiling::get); final var prior = rollback.begin();
        now.set(99); failure(prior::closeAfterChannelClosure); assertTrue(rollback.expired());
        final var unavailable = new AtomicBoolean();
        final var clockSlot = new I2pFetchWatchdogSlot(() -> {
            if (unavailable.get()) throw new IllegalStateException("fixture-clock-unavailable"); return 100;
        }, () -> 600100);
        final var clockWindow = clockSlot.begin(); unavailable.set(true);
        assertTrue(clockSlot.expired()); failure(clockWindow::closeAfterChannelClosure);
    }
    @Test public void successfulCloseDisarmsTheOneRegistrationWithoutAuthorizingReplacement() throws Exception {
        final var now = new AtomicLong(100); final var slot = new I2pFetchWatchdogSlot(now::get, () -> 600100);
        final var window = slot.begin(); now.set(200); window.closeAfterChannelClosure();
        now.set(100000); assertFalse(slot.expired()); failure(window::check);
        failure(slot::begin); assertTrue(slot.expired());
    }
    @Test public void failedInitialClockOrOverflowNeverPublishesAUsableWindow() throws Exception {
        final var expired = new I2pFetchWatchdogSlot(() -> 100, () -> 100);
        failure(expired::begin); assertTrue(expired.expired());
        final var overflow = new I2pFetchWatchdogSlot(() -> Long.MAX_VALUE - 1, () -> Long.MAX_VALUE);
        failure(overflow::begin); assertTrue(overflow.expired());
        final var unavailable = new I2pFetchWatchdogSlot(() -> { throw new IllegalStateException("missing clock"); }, () -> 600100);
        failure(unavailable::begin); assertTrue(unavailable.expired());
    }
    private interface Action { void run() throws IOException; }
    private static void failure(Action action) {
        try { action.run(); fail("Expected owned-window refusal"); } catch (IOException expected) { }
    }
}
