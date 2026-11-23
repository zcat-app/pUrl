package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class NymGenerationTest {
    private static void refused(Runnable action) {
        assertThrows(IllegalStateException.class, action::run);
    }
    @Test public void startAndReadyAloneNeverAdmitOldGeneration() {
        NymGeneration gate = new NymGeneration();
        long one = gate.start();
        assertFalse(gate.admits(one));
        assertFalse(gate.ready(one + 1));
        assertTrue(gate.ready(one));
        assertTrue(gate.admits(one));
        gate.stop(one);
        assertFalse(gate.admits(one));
        assertFalse(gate.ready(one));
    }
    @Test public void replacementRequiresEveryOriginalWitness() {
        NymGeneration gate = new NymGeneration();
        long one = gate.start();
        refused(gate::start);
        gate.stop(one);
        refused(gate::start);
        refused(() -> gate.retired(one, false, true, true));
        refused(() -> gate.retired(one, true, false, true));
        refused(() -> gate.retired(one, true, true, false));
        refused(() -> gate.retired(one + 1, true, true, true));
        refused(gate::start);
        gate.retired(one, true, true, true);
        long two = gate.start();
        assertNotEquals(one, two);
        assertFalse(gate.ready(one));
        assertFalse(gate.admits(two));
        assertTrue(gate.ready(two));
    }
    @Test public void startupFailureAndRepeatedStopKeepSlotOccupied() {
        NymGeneration gate = new NymGeneration();
        long one = gate.start();
        gate.stop(one);
        gate.stop(one);
        refused(gate::start);
        assertFalse(gate.ready(one));
        refused(() -> gate.retired(one, false, false, true));
        refused(gate::start);
    }
    @Test public void originalDeathClosesReadyLoadAndRegistrationAdmissionButKeepsOwnership() {
        NymGeneration gate = new NymGeneration();
        long one = gate.start();
        assertTrue(gate.ready(one));
        gate.observedDeath(one);
        assertFalse(gate.admits(one));
        assertFalse(gate.ready(one));
        refused(gate::start);
        refused(() -> gate.retired(one, true, false, true));
        refused(() -> gate.retired(one, true, true, false));
        gate.retired(one, true, true, true);
        long two = gate.start();
        assertTrue(gate.ready(two));
        gate.observedDeath(one);
        assertTrue(gate.admits(two));
    }
}
