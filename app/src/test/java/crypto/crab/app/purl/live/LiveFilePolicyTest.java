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
}
