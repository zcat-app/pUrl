package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ViewerTunnelCheckpointTest {
    @Test public void originalIndependentCloseBeforeStopRefusesTheClaim() {
        ViewerTunnelCheckpoint original=new ViewerTunnelCheckpoint();
        assertTrue(original.reached());
        original.independentClose();
        assertFalse(original.claimStop());
        assertFalse(original.validStop());
    }
    @Test public void originalStopBeforeReadClosureRetainsItsOwnCancellation() {
        ViewerTunnelCheckpoint original=new ViewerTunnelCheckpoint();
        assertTrue(original.reached()); assertTrue(original.claimStop());
        original.stopped(); original.independentClose();
        assertTrue(original.validStop());
        ViewerTunnelCheckpoint another=new ViewerTunnelCheckpoint();
        assertFalse(another.claimStop());
        assertFalse(another.validStop());
    }
    @Test public void closureBeforeCheckpointOrBeforeCompletedStopCannotCertify() {
        ViewerTunnelCheckpoint early=new ViewerTunnelCheckpoint();
        early.independentClose(); assertFalse(early.reached());
        ViewerTunnelCheckpoint pending=new ViewerTunnelCheckpoint();
        pending.reached(); pending.claimStop(); pending.independentClose();
        assertThrows(IllegalStateException.class,pending::stopped);
        assertFalse(pending.validStop());
    }
    @Test public void safetyExpiryOrInterruptionInvalidatesAnOtherwiseOwnedStop() {
        ViewerTunnelCheckpoint expired=new ViewerTunnelCheckpoint();
        expired.reached(); expired.claimStop(); expired.stopped(); expired.expired();
        assertFalse(expired.validStop()); assertTrue(expired.barrierFailed());
        ViewerTunnelCheckpoint interrupted=new ViewerTunnelCheckpoint();
        interrupted.reached(); interrupted.interrupted();
        assertFalse(interrupted.claimStop());
    }
}
