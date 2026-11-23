package crypto.crab.app.purl.nymprobe;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneStartBoundaryTest {
    @Test public void revokedWhileBinderPendingDispatchesNothingAndRetiresBoundResource() throws Exception {
        PhoneEpisode owner=new PhoneEpisode();PhoneDefaultOwner network=new PhoneDefaultOwner("B",owner);
        CountDownLatch waiting=new CountDownLatch(1),release=new CountDownLatch(1);
        AtomicInteger starts=new AtomicInteger(),retired=new AtomicInteger();AtomicReference<Throwable> failure=new AtomicReference<>();
        Thread binding=new Thread(() -> {
            try {
                waiting.countDown();if(!release.await(3,TimeUnit.SECONDS))throw new AssertionError("Binder not released");
                assertFalse(PhoneStartBoundary.afterBinding(owner,() -> {},starts::incrementAndGet));
            }catch(Throwable error) { failure.set(error); }
            finally { retired.incrementAndGet(); }
        });binding.start();assertTrue(waiting.await(2,TimeUnit.SECONDS));
        network.available("C");release.countDown();binding.join(2000);
        assertFalse(binding.isAlive());assertNull(failure.get());assertEquals(0,starts.get());assertEquals(1,retired.get());
    }
    @Test public void matchingBindingClaimsExactlyOnce() throws Exception {
        PhoneEpisode owner=new PhoneEpisode();AtomicInteger starts=new AtomicInteger();
        assertTrue(PhoneStartBoundary.afterBinding(owner,() -> { assertFalse(Thread.holdsLock(owner)); },() -> { assertFalse(Thread.holdsLock(owner));starts.incrementAndGet(); }));
        assertFalse(PhoneStartBoundary.afterBinding(owner,() -> {},starts::incrementAndGet));assertEquals(1,starts.get());
    }
    @Test public void revocationDuringSelectedNetworkCheckCannotDispatch() throws Exception {
        PhoneEpisode owner=new PhoneEpisode();AtomicInteger starts=new AtomicInteger();
        assertFalse(PhoneStartBoundary.afterBinding(owner,() -> owner.invalidate("NETWORK_REPLACED"),starts::incrementAndGet));
        assertEquals(0,starts.get());
    }
    @Test public void unstartedSlotNeedsEveryOwnedRetirementWitness() {
        NymGeneration slots=new NymGeneration();long generation=slots.start();slots.stop(generation);
        assertThrows(IllegalStateException.class,() -> slots.retiredUnstarted(generation,true,true,true));
        assertThrows(IllegalStateException.class,() -> slots.retiredUnstarted(generation,false,false,true));
        assertThrows(IllegalStateException.class,() -> slots.retiredUnstarted(generation,false,true,false));
        assertThrows(IllegalStateException.class,slots::start);
        slots.retiredUnstarted(generation,false,true,true);assertTrue(slots.start()>generation);
    }
    @Test public void bindingCheckpointNeverRunsPublicationUnderItsMonitorOrTwice() throws Exception {
        PhoneBindingBarrier barrier=new PhoneBindingBarrier();AtomicInteger publications=new AtomicInteger();
        barrier.connected(() -> { assertFalse(Thread.holdsLock(barrier));publications.incrementAndGet(); });
        assertEquals(0,publications.get());barrier.release();barrier.release();assertEquals(1,publications.get());
        PhoneBindingBarrier early=new PhoneBindingBarrier();early.release();early.connected(publications::incrementAndGet);early.release();assertEquals(2,publications.get());
    }
}
