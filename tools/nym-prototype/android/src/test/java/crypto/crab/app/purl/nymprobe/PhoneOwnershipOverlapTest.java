package crypto.crab.app.purl.nymprobe;

import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

/** Regression for the exact lock cycle, using no network connection or Android APIs. */
public class PhoneOwnershipOverlapTest {
    @Test public void replacementOverlappingRegistrationMustFinishAndRetire() throws Exception {
        PhoneEpisode episode=new PhoneEpisode();PhoneDefaultOwner network=new PhoneDefaultOwner("A",episode);
        CountDownLatch queryEntered=new CountDownLatch(1),revokeEntered=new CountDownLatch(1),queryMayFinish=new CountDownLatch(1);
        PhoneControls controls=new PhoneControls(episode,() -> {
            queryEntered.countDown();
            try { if(!queryMayFinish.await(3,TimeUnit.SECONDS))throw new AssertionError("query release missing"); }
            catch(InterruptedException e) { throw new AssertionError(e); }
            return !network.closed();
        });
        episode.bind(() -> { revokeEntered.countDown();controls.revoke(() -> {}); });
        AtomicReference<Throwable> failure=new AtomicReference<>();Socket socket=new Socket();
        Thread registering=new Thread(() -> {
            try(PhoneControls.Permit permit=controls.permit()) { permit.register(socket); }
            catch(java.io.IOException expected) { /* Revoked registration is correct. */ }
            catch(Throwable error) { failure.set(error); }
        },"registration-overlap");
        Thread replacement=new Thread(() -> network.available("B"),"replacement-overlap");
        registering.setDaemon(true);replacement.setDaemon(true);
        registering.start();assertTrue(queryEntered.await(2,TimeUnit.SECONDS));
        replacement.start();assertTrue(revokeEntered.await(2,TimeUnit.SECONDS));queryMayFinish.countDown();
        registering.join(1500);replacement.join(1500);
        Object bean=Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null);
        long[] dead=(long[])Class.forName("java.lang.management.ThreadMXBean").getMethod("findMonitorDeadlockedThreads").invoke(bean);
        assertFalse("registration/replacement monitor deadlock: "+java.util.Arrays.toString(dead),registering.isAlive() || replacement.isAlive());
        assertNull(failure.get());assertEquals(0,controls.active());assertTrue(controls.awaitRetired());socket.close();
    }
    @Test public void revocationEffectsAreOutsideMonitorsAndFenceRetirement() throws Exception {
        PhoneEpisode owner=new PhoneEpisode();PhoneDefaultOwner network=new PhoneDefaultOwner("A",owner);
        PhoneControls[] pool={null};
        pool[0]=new PhoneControls(owner,() -> { assertFalse(Thread.holdsLock(pool[0]));return true; });
        CountDownLatch effectEntered=new CountDownLatch(1),releaseEffect=new CountDownLatch(1);
        owner.bind(() -> {
            assertFalse(Thread.holdsLock(owner));assertFalse(Thread.holdsLock(network));
            pool[0].revoke(() -> {
                assertFalse(Thread.holdsLock(pool[0]));effectEntered.countDown();
                try { if(!releaseEffect.await(3,TimeUnit.SECONDS))throw new AssertionError("effect release missing"); }
                catch(InterruptedException error) { throw new AssertionError(error); }
            });
        });
        Thread callback=new Thread(() -> network.available("B"));callback.setDaemon(true);callback.start();
        try {
            assertTrue(effectEntered.await(2,TimeUnit.SECONDS));assertFalse(owner.current());assertFalse(pool[0].retired());
            try(PhoneControls.Permit permit=pool[0].permit();Socket socket=new Socket()) {
                assertThrows(java.io.IOException.class,() -> permit.register(socket));assertTrue(socket.isClosed());
            }
        } finally { releaseEffect.countDown();callback.join(2000); }
        assertFalse(callback.isAlive());assertTrue(pool[0].awaitRetired());
    }
    @Test public void pendingReadinessQueryRemainsOwnedUntilItsCallerFinishes() throws Exception {
        PhoneEpisode owner=new PhoneEpisode();CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        PhoneControls controls=new PhoneControls(owner,() -> {
            entered.countDown();try { if(!release.await(3,TimeUnit.SECONDS))throw new AssertionError("query not released"); }
            catch(InterruptedException error) { throw new AssertionError(error); }return true;
        });
        owner.bind(() -> controls.revoke(() -> {}));
        Thread caller=new Thread(() -> {
            try(PhoneControls.Permit permit=controls.permit();Socket socket=new Socket()) { permit.register(socket); }
            catch(java.io.IOException expected) {}
        });caller.setDaemon(true);caller.start();
        try {
            assertTrue(entered.await(2,TimeUnit.SECONDS));owner.invalidate("NETWORK_REPLACED");
            assertEquals(0,controls.active());assertEquals(1,controls.producers());assertFalse(controls.retired());
        } finally { release.countDown();caller.join(2000); }
        assertFalse(caller.isAlive());assertEquals(0,controls.producers());assertTrue(controls.awaitRetired());
    }
}
