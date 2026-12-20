package crypto.crab.app.purl.live;
import org.junit.Test;
import static org.junit.Assert.*;
public final class OwnedLiveDeadlineTest {
    @Test public void originalDeadlineCannotBePastExtendedOrWrappedAndGateClosesAtBoundary() {
        assertTrue(OwnedLiveDeadline.start(true,300100,100));assertTrue(OwnedLiveDeadline.start(true,LiveFilePolicy.MAX_SESSION_MS+100,100));assertTrue(OwnedLiveDeadline.start(true,101,100));
        for(final long deadline:new long[]{0,-1,100,LiveFilePolicy.MAX_SESSION_MS+101,Long.MAX_VALUE})assertFalse(OwnedLiveDeadline.start(true,deadline,100));
        assertTrue(OwnedLiveDeadline.start(false,0,100));assertFalse(OwnedLiveDeadline.start(false,101,100));
        assertFalse(OwnedLiveDeadline.start(true,100,-1));assertTrue(OwnedLiveDeadline.current(300100,300099));
        assertFalse(OwnedLiveDeadline.current(300100,300100));assertFalse(OwnedLiveDeadline.current(300100,300101));
        assertTrue(OwnedLiveDeadline.current(0,100));assertFalse(OwnedLiveDeadline.current(0,-1));
    }
    @Test public void frozenReceiverWindowEnforces5MinVs2HourBoundaryAndSenderRequiresZero() {
        assertTrue(OwnedLiveDeadline.start(true,300_100,100,LiveFilePolicy.SHORT_SESSION_MS));
        assertFalse(OwnedLiveDeadline.start(true,300_101,100,LiveFilePolicy.SHORT_SESSION_MS));
        assertFalse(OwnedLiveDeadline.start(true,100,100,LiveFilePolicy.SHORT_SESSION_MS));
        assertTrue(OwnedLiveDeadline.start(true,7_200_100,100,LiveFilePolicy.MAX_SESSION_MS));
        assertFalse(OwnedLiveDeadline.start(true,7_200_101,100,LiveFilePolicy.MAX_SESSION_MS));
        assertFalse(OwnedLiveDeadline.start(true,200,100,0));
        assertFalse(OwnedLiveDeadline.start(true,200,100,LiveFilePolicy.MAX_SESSION_MS+1));
        assertTrue(OwnedLiveDeadline.start(false,0,100,LiveFilePolicy.SHORT_SESSION_MS));
        assertFalse(OwnedLiveDeadline.start(false,101,100,LiveFilePolicy.SHORT_SESSION_MS));
    }
    @Test public void senderCodeWindowAndReceiverOfferCutoffEnforceExactBounds() {
        final long mib16=16L*1024*1024;
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(0,300_000));
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(mib16,300_000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(mib16,300_001));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(mib16,7_200_000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(mib16,0));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(mib16,-1));
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(mib16+1,300_001));
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(mib16+1,7_200_000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(mib16+1,7_200_001));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(-1,1000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(LiveFilePolicy.MAX_BYTES+1,1000));

        assertTrue(OwnedLiveDeadline.offerRemaining(1));
        assertTrue(OwnedLiveDeadline.offerRemaining(60_000));
        assertFalse(OwnedLiveDeadline.offerRemaining(0));
        assertFalse(OwnedLiveDeadline.offerRemaining(-1));
        assertFalse(OwnedLiveDeadline.offerRemaining(60_001));

        assertEquals(61_000L,OwnedLiveDeadline.offerCutoff(1_000L,60_000,301_000L));
        assertEquals(25_000L,OwnedLiveDeadline.offerCutoff(1_000L,60_000,25_000L));
        assertEquals(Long.MAX_VALUE,OwnedLiveDeadline.offerCutoff(Long.MAX_VALUE-10,60_000,Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,()->OwnedLiveDeadline.offerCutoff(1_000L,60_001,301_000L));
        assertThrows(IllegalArgumentException.class,()->OwnedLiveDeadline.offerCutoff(1_000L,0,301_000L));
        assertThrows(IllegalArgumentException.class,()->OwnedLiveDeadline.offerCutoff(301_000L,1_000,301_000L));
        assertThrows(IllegalArgumentException.class,()->OwnedLiveDeadline.offerCutoff(-1L,1_000,301_000L));
    }
}
