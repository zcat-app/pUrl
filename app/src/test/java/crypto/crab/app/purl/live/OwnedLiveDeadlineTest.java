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
}
