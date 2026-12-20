package crypto.crab.app.purl.live;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveFilePolicyTest {
    @Test public void configurableSizeHasExplicitBoundsAndUsesLongByteArithmetic() {
        assertEquals(128L*1024*1024,LiveFilePolicy.configuredBytes(LiveFilePolicy.RECOMMENDED_MIB));
        assertEquals(2047L*1024*1024,LiveFilePolicy.configuredBytes(2047));
        assertTrue(LiveFilePolicy.configuredBytes(2047)<Integer.MAX_VALUE);
        for(int n:new int[]{-1,0,2048,Integer.MAX_VALUE})assertThrows(IllegalArgumentException.class,()->LiveFilePolicy.configuredBytes(n));
    }
    @Test public void namesMatchTheSafeWireOfferRatherThanProviderPaths() {
        for(String name:new String[]{null,"",".","..","../file","a/b","a\\b"," file","file ","\u00a0file","file\u2007","a\nfile","a\u2028file","a\u2029file","a\u202efile","\ud800"})
            assertEquals("shared-file.bin",LiveFilePolicy.offeredName(name));
        for(String name:new String[]{"file","report.pdf","photo.jpg","video.mp4","app.apk","archive.zip","český soubor","😀"})
            assertEquals(name,LiveFilePolicy.offeredName(name));
    }
    @Test public void offerBoundIsUtf8BytesAndNeverTruncatesOrChangesContent() {
        String admitted="é".repeat(127)+"x";
        assertEquals(admitted,LiveFilePolicy.offeredName(admitted));
        assertEquals("shared-file.bin",LiveFilePolicy.offeredName("é".repeat(128)));
        assertEquals("x".repeat(255),LiveFilePolicy.offeredName("x".repeat(255)));
        assertEquals("shared-file.bin",LiveFilePolicy.offeredName("x".repeat(256)));
    }
    @Test public void senderSessionTimingSwitchesAbove16MiBAndPreserves60sOfferAndIdle() {
        assertEquals(300_000L,LiveFilePolicy.SHORT_SESSION_MS);
        assertEquals(7_200_000L,LiveFilePolicy.MAX_SESSION_MS);
        assertEquals(60_000L,LiveFilePolicy.OFFER_DECISION_MS);
        assertEquals(60_000L,LiveFilePolicy.IDLE_TIMEOUT_MS);
        final long boundary=16L*1024*1024;
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS,LiveFilePolicy.sendSessionMillis(0));
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS,LiveFilePolicy.sendSessionMillis(boundary-1));
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS,LiveFilePolicy.sendSessionMillis(boundary));
        assertEquals(LiveFilePolicy.MAX_SESSION_MS,LiveFilePolicy.sendSessionMillis(boundary+1));
        assertEquals(LiveFilePolicy.MAX_SESSION_MS,LiveFilePolicy.sendSessionMillis(64L*1024*1024));
        assertEquals(LiveFilePolicy.MAX_SESSION_MS,LiveFilePolicy.sendSessionMillis(128L*1024*1024));
        assertEquals(LiveFilePolicy.MAX_SESSION_MS,LiveFilePolicy.sendSessionMillis(LiveFilePolicy.MAX_BYTES));
        for(long invalid:new long[]{-1,Long.MIN_VALUE,LiveFilePolicy.MAX_BYTES+1,Long.MAX_VALUE})
            assertThrows(IllegalArgumentException.class,()->LiveFilePolicy.sendSessionMillis(invalid));
    }
}
