package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;

import org.junit.Test;

public class TorProbeGateTest {
    @Test public void deadlineInvalidatesResultWithoutFreeingAStuckWorker() {
        var gate = new TorProbeGate();
        gate.nextGeneration();
        var stuck = gate.acquire(1_000, 5_000);
        assertFalse(stuck.expired(5_999));
        assertTrue(stuck.expired(6_000));
        gate.nextGeneration();
        assertFalse(gate.isCurrent(stuck));
        for (int retry = 0; retry < 100; retry++) {
            gate.nextGeneration();
            assertNull("Retry cannot create another worker", gate.acquire(6_000 + retry, 5_000));
        }
        assertTrue(gate.isBusy());
        assertFalse("Late completion may free the slot, never publish ready", gate.release(stuck));
        assertFalse(gate.isBusy());
        assertNotNull(gate.acquire(7_000, 5_000));
    }

    @Test public void completedProbeCannotReleaseANewerWorker() {
        var gate = new TorProbeGate();
        gate.nextGeneration();
        var first = gate.acquire(0, 50);
        assertTrue(gate.release(first));
        var second = gate.acquire(1, 50);
        assertFalse(gate.release(first));
        assertTrue(gate.isBusy());
        assertTrue(gate.isCurrent(second));
        assertTrue(gate.release(second));
    }

    @Test public void retryHasANewIdentityEvenWhenEndpointWouldBeUnchanged() {
        var gate = new TorProbeGate();
        long original = gate.nextGeneration();
        var old = gate.acquire(100, 50);
        assertTrue(gate.release(old));
        long retry = gate.nextGeneration();
        assertNotEquals(original, retry);
        var replacement = gate.acquire(150, 50);
        assertEquals(retry, replacement.generation);
        assertFalse(gate.isCurrent(old));
    }
}
