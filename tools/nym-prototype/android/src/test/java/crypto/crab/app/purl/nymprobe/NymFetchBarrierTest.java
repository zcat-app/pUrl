package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class NymFetchBarrierTest {
    @Test public void stopRequiresLiveHeadersBarrier() {
        NymFetchBarrier barrier = new NymFetchBarrier();
        assertFalse(barrier.claimStop());
        barrier.headersReached();
        assertTrue(barrier.claimStop());
        assertTrue(barrier.validStop());
        assertFalse(barrier.claimStop());
    }
    @Test public void expiryBeforeStopCannotCertifyCancellation() {
        NymFetchBarrier barrier = new NymFetchBarrier();
        barrier.headersReached();
        barrier.expired();
        assertFalse(barrier.claimStop());
        assertFalse(barrier.validStop());
    }
    @Test public void expiryAfterClaimStillInvalidatesExperiment() {
        NymFetchBarrier barrier = new NymFetchBarrier();
        barrier.headersReached();
        assertTrue(barrier.claimStop());
        barrier.expired();
        assertFalse(barrier.validStop());
        assertTrue(barrier.expiredOrInterrupted());
    }
    @Test public void interruptionBeforeOrAfterStopFailsExperiment() {
        NymFetchBarrier before = new NymFetchBarrier();
        before.headersReached();
        before.interrupted();
        assertFalse(before.claimStop());
        assertFalse(before.validStop());
        NymFetchBarrier after = new NymFetchBarrier();
        after.headersReached();
        assertTrue(after.claimStop());
        after.interrupted();
        assertFalse(after.validStop());
    }
}
