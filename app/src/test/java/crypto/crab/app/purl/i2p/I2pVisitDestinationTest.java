package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import org.junit.Test;

public final class I2pVisitDestinationTest {
    private static final String B32 = "a".repeat(52) + ".b32.i2p";
    @Test public void supportedDefaultsAndExplicitPortsPreserveExactVisibleUrl() {
        final var raw = "HTTPS://" + B32 + ":443/a%2fb?q=%2f&q=2#part?x=3";
        final var entry = I2pVisitDestination.parse(raw);
        assertNotNull(entry); assertEquals(I2pVisitDestination.Kind.STANDARD_B32, entry.kind);
        assertEquals(raw, entry.exactUrl); assertEquals(B32, entry.host); assertEquals(443, entry.port);
        assertEquals(80, I2pVisitDestination.parse("http://" + B32 + "/").port);
        assertEquals(443, I2pVisitDestination.parse("https://name.i2p/").port);
    }
    @Test public void readableNamesAreSyntaxOnlyAndDoNotInheritMappings() {
        assertEquals(I2pVisitDestination.Kind.READABLE, I2pVisitDestination.parse("http://name.i2p/").kind);
        assertEquals("sub.name.i2p", I2pVisitDestination.parse("http://sub.name.i2p/").host);
    }
    @Test public void noncanonicalStandardAndExtendedDestinationsAreRefused() {
        for (final var host : new String[]{"a".repeat(51)+"b.b32.i2p", "a".repeat(51)+".b32.i2p",
                "a".repeat(53)+".b32.i2p", "sub."+B32, "NAME.i2p", B32+".", "i2p"})
            assertNull(host, I2pVisitDestination.parse("http://"+host+"/"));
    }
    @Test public void portsAndMalformedOrWrongNetworkUrlsFailLocally() {
        for (final var url : new String[]{"http://name.i2p:443/", "https://name.i2p:80/", "http://name.i2p:4444/",
                "http://name.i2p:/", "http://name%2ei2p/", "http://name.i2p\\.invalid/", "http://name.i2p:65536/",
                "http://na\u3002me.i2p/", "file:///name.i2p", "https://example.invalid/", "http://name.onion/", "http://name.i2p/a b"})
            assertNull(url, I2pVisitDestination.parse(url));
        assertNull(I2pVisitDestination.parse(null));
    }
}
