package crypto.crab.app.purl.model;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public final class OwnedLiveTransportPhaseTest {
    @Test public void expiryDuringHeldLocalAdmissionPreservesReceiptButExplicitCancelStillFences() throws Exception {
        final var phase=new OwnedLiveTransportPhase();final var fences=new AtomicInteger();
        final var localEntered=new CountDownLatch(1);final var releaseLocal=new CountDownLatch(1);
        final var local=new Thread(()->{assertTrue(phase.retired());localEntered.countDown();try{releaseLocal.await();}catch(InterruptedException e){throw new AssertionError(e);}});
        local.start();try {
            assertTrue(localEntered.await(2,TimeUnit.SECONDS));
            assertFalse(phase.revoke(true,fences::incrementAndGet));assertEquals(0,fences.get());
            assertTrue(phase.revoke(false,fences::incrementAndGet));assertEquals(1,fences.get());
            assertTrue(phase.revoke(false,fences::incrementAndGet));assertEquals(1,fences.get());
        }finally{releaseLocal.countDown();local.join(2000);assertFalse(local.isAlive());}
    }
    @Test public void expiryBeforeRetirementPreventsAdmissionAndNeverRefundsOrRepeatsFencing() {
        final var phase=new OwnedLiveTransportPhase();final var fences=new AtomicInteger();
        assertTrue(phase.revoke(true,fences::incrementAndGet));assertFalse(phase.retired());
        assertFalse(phase.revoke(true,fences::incrementAndGet));assertEquals(1,fences.get());
        assertTrue(phase.revoke(false,fences::incrementAndGet));assertEquals(1,fences.get());
    }
}
