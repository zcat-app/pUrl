package crypto.crab.app.purl.i2p;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/** Synthetic transport failures. No Binder obituary or process-retirement claim. */
public final class I2pStopDeliveryTest {
    @Test public void successfulSubmissionIsNotRepeated() throws Exception {
        var calls = new AtomicInteger();
        I2pStopDelivery.send(() -> true, calls::incrementAndGet);
        assertEquals(1, calls.get());
    }

    @Test public void transientFailureRepeatsOriginalTransactionOnce() throws Exception {
        var calls = new AtomicInteger();
        I2pStopDelivery.send(() -> true, () -> {
            if (calls.incrementAndGet() == 1) throw new IOException();
        });
        assertEquals(2, calls.get());
    }

    @Test public void unavailableWorkerDoesNotLoopOrHideFailure() {
        var calls = new AtomicInteger();
        assertThrows(IOException.class, () -> I2pStopDelivery.send(() -> true, () -> {
            calls.incrementAndGet();
            throw new IOException();
        }));
        assertEquals(2, calls.get());
    }

    @Test public void staleQueuedCommandIsSkipped() throws Exception {
        I2pStopDelivery.send(() -> false, () -> fail("stale dispatch"));
    }

    @Test public void lostTargetBetweenAttemptsStopsRetry() {
        var calls = new AtomicInteger();
        assertThrows(IOException.class, () -> I2pStopDelivery.send(() -> calls.get() == 0, () -> {
            calls.incrementAndGet();
            throw new IOException();
        }));
        assertEquals(1, calls.get());
    }
}
