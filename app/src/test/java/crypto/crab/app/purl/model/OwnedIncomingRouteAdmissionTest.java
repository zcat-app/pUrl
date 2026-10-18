package crypto.crab.app.purl.model;

import org.junit.Test;
import static org.junit.Assert.*;

/** Original intent phase only; no forged storage receipt, budget, worker or route authority. */
public class OwnedIncomingRouteAdmissionTest {
    private static OwnedIncomingRouteAdmission fresh(){return new OwnedIncomingRouteAdmission(11,12,13,14);}
    @Test public void originalCaptureThenCompletionAreSingleUse() {
        final var state=fresh();assertTrue(state.live());assertFalse(state.captured());assertFalse(state.dispatched());
        assertTrue(state.capture(11,12,13,14));assertTrue(state.captured());
        assertTrue(state.complete(11,12,13,14));assertTrue(state.dispatched());
        assertFalse(state.complete(11,12,13,14));assertFalse(state.live());
    }
    @Test public void completionCannotPrecedeOriginalCaptureAdmission() {
        final var state=fresh();assertFalse(state.complete(11,12,13,14));assertFalse(state.live());
        assertFalse(state.capture(11,12,13,14));
    }
    @Test public void changedControlWorkerOperationOrGenerationFencesCapture() {
        for(int changed=0;changed<4;changed++) {
            final var state=fresh();final long[] exact={11,12,13,14};exact[changed]++;
            assertFalse(state.capture(exact[0],exact[1],exact[2],exact[3]));assertFalse(state.live());
            assertFalse(state.capture(11,12,13,14));
        }
    }
    @Test public void changedOriginalIdentityCannotCompleteAnAdmittedCapture() {
        for(int changed=0;changed<4;changed++) {
            final var state=fresh();assertTrue(state.capture(11,12,13,14));
            final long[] exact={11,12,13,14};exact[changed]++;
            assertFalse(state.complete(exact[0],exact[1],exact[2],exact[3]));assertFalse(state.live());
            assertFalse(state.complete(11,12,13,14));
        }
    }
    @Test public void duplicateCaptureCannotCreateASecondLeasePermission() {
        final var state=fresh();assertTrue(state.capture(11,12,13,14));
        assertFalse(state.capture(11,12,13,14));assertFalse(state.live());assertFalse(state.complete(11,12,13,14));
    }
    @Test public void cancellationBeforeCaptureOrBetweenPhasesNeverRestarts() {
        for(boolean captured:new boolean[]{false,true}) {
            final var state=fresh();if(captured)assertTrue(state.capture(11,12,13,14));
            state.fence();state.fence();assertFalse(state.live());assertFalse(state.captured());assertFalse(state.dispatched());
            assertFalse(state.capture(11,12,13,14));assertFalse(state.complete(11,12,13,14));
        }
    }
    @Test public void uncertainDispatchCannotReturnToReserveOrCapture() {
        final var state=fresh();assertTrue(state.capture(11,12,13,14));assertTrue(state.complete(11,12,13,14));
        state.fence();assertFalse(state.complete(11,12,13,14));assertFalse(state.capture(11,12,13,14));assertFalse(state.live());
    }
    @Test public void racingOwnerLossCannotLeaveAReusablePermission() throws Exception {
        for(boolean completion:new boolean[]{false,true})for(int iteration=0;iteration<64;iteration++) {
            final var state=fresh();if(completion)assertTrue(state.capture(11,12,13,14));
            final var start=new java.util.concurrent.CountDownLatch(1);
            final var thread=new Thread(()->{try {start.await();state.fence();}catch(InterruptedException error){throw new AssertionError(error);}},"original-route-cancel-race");
            thread.start();start.countDown();
            if(completion)state.complete(11,12,13,14);else state.capture(11,12,13,14);
            thread.join(2000);assertFalse(thread.isAlive());assertFalse(state.live());
            assertFalse(state.capture(11,12,13,14));assertFalse(state.complete(11,12,13,14));
        }
    }
    @Test public void duplicateCompletionRaceAdmitsAtMostOneProducerAndNoReplacement() throws Exception {
        final var state=fresh();assertTrue(state.capture(11,12,13,14));
        final var start=new java.util.concurrent.CountDownLatch(1);final var admitted=new java.util.concurrent.atomic.AtomicInteger();
        final Runnable attempt=()->{try {start.await();if(state.complete(11,12,13,14))admitted.incrementAndGet();}catch(InterruptedException error){throw new AssertionError(error);}};
        final var first=new Thread(attempt,"original-route-complete-first");final var second=new Thread(attempt,"original-route-complete-second");
        first.start();second.start();start.countDown();first.join(2000);second.join(2000);
        assertFalse(first.isAlive());assertFalse(second.isAlive());assertTrue(admitted.get()<=1);assertFalse(state.live());
    }
    @Test public void invalidOriginalIdentifiersCannotCreateTheIntentPhase() {
        assertThrows(IllegalArgumentException.class,()->new OwnedIncomingRouteAdmission(0,12,13,14));
        assertThrows(IllegalArgumentException.class,()->new OwnedIncomingRouteAdmission(11,0,13,14));
        assertThrows(IllegalArgumentException.class,()->new OwnedIncomingRouteAdmission(11,12,0,14));
        assertThrows(IllegalArgumentException.class,()->new OwnedIncomingRouteAdmission(11,12,13,0));
    }
}
