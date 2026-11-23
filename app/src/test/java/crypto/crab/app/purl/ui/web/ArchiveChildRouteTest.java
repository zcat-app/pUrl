package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.web.NativeRouteIdentity.Policy.*;
import org.junit.Test;

public final class ArchiveChildRouteTest {
    private static final String ONION = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";

    @Test public void ordinaryWebInitiallyUsesTheFrozenParentPreference() {
        for (final String url : new String[]{"https://example.com/a?q=.i2p#x.onion", "http://[::1]/", "https://example.com/redirect.i2p"}) {
            assertEquals(DIRECT_HTTP, ArchiveChildRoute.select(url, false));
            assertEquals(TOR_HTTP_AND_ONION, ArchiveChildRoute.select(url, true));
            assertFalse(ArchiveChildRoute.permits(url, I2P_ONLY));
        }
    }
    @Test public void directAndTorChoicesRefuseSpecialHostDowngrades() {
        // The confirmation now passes a frozen policy instead of rereading the global preference.
        for (String url : new String[]{"https://example.com/", "http://example.com/?next=demo.i2p"}) {
            assertTrue(ArchiveChildRoute.permits(url, DIRECT_HTTP));
            assertTrue(ArchiveChildRoute.permits(url, TOR_HTTP_AND_ONION));
            assertFalse(ArchiveChildRoute.permits(url, I2P_ONLY));
            assertFalse(ArchiveChildRoute.permits(url, null));
        }
        assertFalse(ArchiveChildRoute.permits(ONION, DIRECT_HTTP));
        assertFalse(ArchiveChildRoute.permits("http://demo.i2p/", DIRECT_HTTP));
        assertFalse(ArchiveChildRoute.permits("http://demo.i2p/", TOR_HTTP_AND_ONION));
        for (var policy : crypto.crab.app.purl.ui.web.NativeRouteIdentity.Policy.values()) {
            assertFalse(ArchiveChildRoute.permits("http://demo.i2p:81/", policy));
            assertFalse(ArchiveChildRoute.permits("file:///example.com/", policy));
        }
    }
    @Test public void nymIsAnExplicitChoiceOnlyForEligibleHttpsDestinations() {
        final String eligible = "https://book.example:443/page?q=1#section";
        assertEquals(DIRECT_HTTP, ArchiveChildRoute.select(eligible, false));
        assertEquals(TOR_HTTP_AND_ONION, ArchiveChildRoute.select(eligible, true));
        assertTrue(ArchiveChildRoute.permits(eligible, NYM_HTTPS));
        for (final String refused : new String[]{"http://book.example/", "https://book.example:444/",
                "https://user@book.example/", "https://127.0.0.1/", ONION, "https://book.i2p/"}) {
            assertFalse(refused, ArchiveChildRoute.permits(refused, NYM_HTTPS));
        }
    }
    @Test public void onionRequiresTorRegardlessOfPreference() {
        assertEquals(TOR_HTTP_AND_ONION, ArchiveChildRoute.select(ONION, false));
        assertEquals(TOR_HTTP_AND_ONION, ArchiveChildRoute.select(ONION, true));
        assertFalse(ArchiveChildRoute.permits(ONION, DIRECT_HTTP));
        assertFalse(ArchiveChildRoute.permits(ONION, I2P_ONLY));
    }
    @Test public void supportedI2pNeverInheritsTorOrDirect() {
        for (final String url : new String[]{"http://demo.i2p/a?q=x#y", "https://demo.i2p:443/", "http://" + "a".repeat(52) + ".b32.i2p/"}) {
            assertEquals(I2P_ONLY, ArchiveChildRoute.select(url, false));
            assertEquals(I2P_ONLY, ArchiveChildRoute.select(url, true));
            assertFalse(ArchiveChildRoute.permits(url, DIRECT_HTTP));
            assertFalse(ArchiveChildRoute.permits(url, TOR_HTTP_AND_ONION));
        }
    }
    @Test public void unsupportedAliasesPortsAndMalformedDestinationsRefuseLocally() {
        for (final String url : new String[]{"http://Demo.i2p/", "http://demo.i2p./", "http://demo.i2p:81/", "https://demo.i2p:80/",
                "http://short.b32.i2p/", "file:///demo.i2p", "https://fake.onion/", "http://example.com:99999/", null}) {
            assertNull(url, ArchiveChildRoute.select(url, false));
            assertNull(url, ArchiveChildRoute.select(url, true));
        }
        assertFalse(ArchiveChildRoute.permits("https://example.com/", null));
    }
}
