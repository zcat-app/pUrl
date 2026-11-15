package crypto.crab.app.purl.live;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class OwnedProcessObserverTest {
    @Test public void sourceLengthGrantsEnoughOriginalObservationsAndExhaustionOpensNothing() throws Exception {
        final byte[] boot="aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa".getBytes(StandardCharsets.US_ASCII);
        final byte[] role="crypto.crab.app.purl:live_transfer".getBytes(StandardCharsets.US_ASCII);
        final var stat=new StringBuilder("123 (live_transfer) S");for(int field=4;field<=22;field++)stat.append(' ').append(field==22?456:0);stat.append('\n');
        final byte[][] fields={(new String(boot,StandardCharsets.US_ASCII)+"\n").getBytes(StandardCharsets.US_ASCII),
            (new String(role,StandardCharsets.US_ASCII)+"\0ignored").getBytes(StandardCharsets.US_ASCII),
            "Pid:\t123\nUid:\t1000\t1000\t1000\t1000\nState:\tS (sleeping)\n".getBytes(StandardCharsets.US_ASCII),stat.toString().getBytes(StandardCharsets.US_ASCII)};
        final var opens=new AtomicInteger();
        final int maximum=OwnedProcessObserver.attemptsForSource(128L*1024*1024);
        assertEquals(4096+128+36,maximum);
        final var observer=new OwnedProcessObserver(field->{opens.incrementAndGet();return new ByteArrayInputStream(fields[field]);},123,1000,role,boot,456,maximum);
        for(int i=0;i<maximum;i++)assertEquals(456,observer.observeSourceAttempt());
        assertEquals(4*maximum,opens.get());assertTrue(observer.probeQuiescent());
        assertThrows(IOException.class,observer::observeSourceAttempt);assertEquals(4*maximum,opens.get());
        assertThrows(IOException.class,observer::observe);assertEquals(4*maximum,opens.get());
    }
    @Test public void sourceAttemptEnvelopeCoversEmptyAndRepresentationalCeiling() throws Exception {
        assertEquals(37,OwnedProcessObserver.attemptsForSource(0));assertEquals(39,OwnedProcessObserver.attemptsForSource(32769));
        assertEquals(OwnedProcessObserver.MAX_SOURCE_ATTEMPTS,OwnedProcessObserver.attemptsForSource(LiveFilePolicy.MAX_BYTES));
        assertThrows(IOException.class,()->OwnedProcessObserver.attemptsForSource(-1));assertThrows(IOException.class,()->OwnedProcessObserver.attemptsForSource(LiveFilePolicy.MAX_BYTES+1));
    }
}
