package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.ViewerDestination.Kind.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Locale;

public class ViewerDestinationTest {
    // Published Tor ONIONADDRESS examples, not addresses synthesized by the implementation.
    // https://spec.torproject.org/rend-spec/encoding-onion-addresses.html
    private static final String ONION_HOST = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
    private static final String[] VECTORS = {
            ONION_HOST,
            "sp3k262uwy4r2k3ycr5awluarykdpag6a7y33jxop4cs2lu5uz5sseqd.onion",
            "xa4r2iadxm55fbnqgwwi5mymqdcofiu3w6rpbtqn7b2dyn7mgwj64jyd.onion",
            // Public Internet Archive address from https://community.torproject.org/onion-services/
            "archivep75mbjunhxc6x4j5mwjmomyxb573v42baldlqu56ruil2oiad.onion"
    };

    @Test public void publishedOnionIdentitiesRequireTorOnEveryEntry() {
        for (final var host : VECTORS) {
            assertHostAndUrl(ONION, host);
            assertHostAndUrl(ONION, host.toUpperCase(Locale.ROOT) + ".");
            assertHostAndUrl(ONION, "news.mobile-2." + host);
            final var result = ViewerDestination.classifyHost(host);
            assertFalse(host, result.permits(false));
            assertTrue(host, result.permits(true));
        }
    }

    @Test public void validLengthAndAlphabetDoNotReplaceChecksumAndVersion() {
        // Independent fixed mutations decoded/encoded with Python stdlib base64/hashlib:
        // first public-key byte changed without checksum, first checksum byte changed,
        // and version 2 with its *correct* SHA3 checksum. No checksum oracle copies production code.
        for (final var host : new String[]{
                "pc6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion",
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4psaryd.onion",
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4p2jxyc.onion",
                "3g2upl4pq6kufc4m.onion", "onion", "a.onion",
                ONION_HOST.replace('7', '8'), "a" + ONION_HOST, ONION_HOST.substring(1)
        }) assertHostAndUrl(INVALID, host);
    }

    @Test public void exactInputIsRetainedWhileAdmissionHasCanonicalHost() {
        final var url = "HtTpS://user:p%40ss@NEWS." + ONION_HOST.toUpperCase(Locale.ROOT)
                + ".:000443/p%2fath?q=%5c&q=2#fragment%2f?other=3";
        final var result = ViewerDestination.classifyUrl(url);
        assertEquals(ONION, result.kind());
        assertSame(url, result.original());
        assertEquals("news." + ONION_HOST, result.host());
        assertHostAndUrl(ORDINARY, "bücher.example");
        assertEquals("xn--bcher-kva.example", ViewerDestination.classifyHost("bücher.example").host());
        final var ordinary = "https://bücher.example/p%2fath?x=%40&y=%5c#%00";
        assertEquals(ORDINARY, ViewerDestination.classifyUrl(ordinary).kind());
        assertSame(ordinary, ViewerDestination.classifyUrl(ordinary).original());
    }

    @Test public void actualAuthorityControlsRoutingRatherThanTextElsewhere() {
        for (final var url : new String[]{
                "https://" + ONION_HOST + "@example.com/",
                "https://example.com/" + ONION_HOST + "?host=" + ONION_HOST + "#" + ONION_HOST,
                "https://" + ONION_HOST + ".example.com/",
                "https://site.i2p.example.com/", "https://example.com/?url=https://site.i2p/"
        }) assertEquals(url, ORDINARY, ViewerDestination.classifyUrl(url).kind());
        assertEquals(ONION, ViewerDestination.classifyUrl("https://example.com@" + ONION_HOST + "/").kind());
        assertEquals(UNSUPPORTED_I2P, ViewerDestination.classifyUrl("https://example.com@site.i2p/").kind());
    }

    @Test public void specialHostAmbiguitiesAndMalformedNativeNamesAreRefused() {
        for (final var host : new String[]{
                ONION_HOST + "..", "." + ONION_HOST, "a.." + ONION_HOST, "-news." + ONION_HOST,
                "news-." + ONION_HOST, "news_." + ONION_HOST, "é." + ONION_HOST,
                ONION_HOST.replace(".onion", ".\uff4f\uff4e\uff49\uff4f\uff4e"),
                ONION_HOST.replace('.', '\u3002'), ONION_HOST.replace('.', '\uff0e'), ONION_HOST.replace('.', '\uff61'),
                "%70" + ONION_HOST.substring(1), ONION_HOST + "%2e", "example.com%2f@" + ONION_HOST,
                "example.com\\" + ONION_HOST, ONION_HOST + "\u0000", ONION_HOST + " ", ONION_HOST + "/",
                ONION_HOST + ":80", "user@" + ONION_HOST, "", "[::1]evil", "[::1%25lo]", "::1%lo",
                "a..example.com", "example.com..", "example\u3002com", "\ud800.example"
        }) {
            final var result = ViewerDestination.classifyHost(host);
            assertEquals(host, INVALID, result.kind());
            assertNull(host, result.host());
            assertFalse(host, result.permits(false));
            assertFalse(host, result.permits(true));
            assertSame(host, result.original());
        }
        assertEquals(INVALID, ViewerDestination.classifyHost(null).kind());
    }

    @Test public void unsupportedI2pNeverHasAnAdmittedRoute() {
        for (final var host : new String[]{"site.i2p", "SITE.I2P.", "news.site.i2p", "i2p"}) {
            assertHostAndUrl(UNSUPPORTED_I2P, host);
            assertFalse(ViewerDestination.classifyHost(host).permits(false));
            assertFalse(ViewerDestination.classifyHost(host).permits(true));
        }
        assertHostAndUrl(INVALID, "site.\uff49\uff12\uff50");
        assertHostAndUrl(INVALID, ".i2p");
    }

    @Test public void ordinaryDnsAndStrictIpLiteralsShareAdmission() {
        for (final var host : new String[]{
                "example.com", "LOCALHOST", "example.com.", "onion.example", "example.onionx",
                "xn--bcher-kva.example", "127.0.0.1", "0.0.0.0", "255.255.255.255", "127.0.0.1."
        }) {
            assertHostAndUrl(ORDINARY, host);
            assertTrue(ViewerDestination.classifyHost(host).permits(false));
            assertTrue(ViewerDestination.classifyHost(host).permits(true));
        }
        for (final var host : new String[]{"::1", "::", "2001:DB8::1", "::ffff:192.0.2.1"}) {
            final var nativeDestination = ViewerDestination.classifyHost(host);
            final var urlDestination = ViewerDestination.classifyUrl("https://[" + host + "]:443/path");
            assertEquals(host, ORDINARY, nativeDestination.kind());
            assertEquals(host, nativeDestination.kind(), urlDestination.kind());
            assertEquals(host, nativeDestination.host(), urlDestination.host());
            assertEquals(nativeDestination.host(), ViewerDestination.classifyHost("[" + host + "]").host());
        }
        for (final var host : new String[]{
                "1.2.3", "999.1.1.1", "127.00.0.1", "0177.0.0.1", "0x7f.0.0.1",
                "0x7f000001", "2130706433", "127.1", "example.1", "1.2.3.4.5",
                "::ffff:192.00.2.1", "2001:db8:::1", "1:2:3:4:5:6:7:8:9", "[xyz]"
        }) assertEquals(host, INVALID, ViewerDestination.classifyHost(host).kind());
    }

    @Test public void dnsBoundsAlsoApplyToSupportedOnionSubdomains() {
        final var maximumHost = "a".repeat(63) + "." + "b".repeat(63) + "."
                + "c".repeat(62) + "." + ONION_HOST;
        assertEquals(253, maximumHost.length());
        assertHostAndUrl(ONION, maximumHost);
        assertHostAndUrl(ONION, maximumHost + ".");
        assertHostAndUrl(INVALID, maximumHost.replace("c".repeat(62), "c".repeat(63)));
        assertHostAndUrl(INVALID, "a".repeat(64) + "." + ONION_HOST);
        assertHostAndUrl(ORDINARY, "a".repeat(63) + ".example");
        assertHostAndUrl(INVALID, "a".repeat(64) + ".example");
    }

    @Test public void malformedUrlsHaveNoAdmittedHostAndNeverLoseTheirIdentity() {
        for (final var url : new String[]{
                "", "https://", "https:///" + ONION_HOST, "https:/" + ONION_HOST, ONION_HOST,
                "ftp://" + ONION_HOST, "file:///" + ONION_HOST, "https://?q=" + ONION_HOST,
                "https://a@b@" + ONION_HOST, "https://example.com\\@" + ONION_HOST,
                "https://" + ONION_HOST + ":/", "https://" + ONION_HOST + ":0/",
                "https://" + ONION_HOST + ":65536/", "https://" + ONION_HOST + ":-1/",
                "https://" + ONION_HOST + ":80:90/", "https://[::1]evil/", "https://::1/",
                "https://" + ONION_HOST + "/%xz", "https://" + ONION_HOST + "\n/", " https://" + ONION_HOST,
                "https://" + ONION_HOST.replace('.', '\u3002'), "https://%70" + ONION_HOST.substring(1),
                "https://" + ONION_HOST + "%2e/", "https://" + ONION_HOST + "/\ud800"
        }) {
            final var result = ViewerDestination.classifyUrl(url);
            assertEquals(url, INVALID, result.kind());
            assertNull(url, result.host());
            assertSame(url, result.original());
            assertFalse(result.permits(false));
            assertFalse(result.permits(true));
        }
        assertEquals(INVALID, ViewerDestination.classifyUrl(null).kind());
    }

    private static void assertHostAndUrl(final ViewerDestination.Kind expected, final String host) {
        final var nativeDestination = ViewerDestination.classifyHost(host);
        assertEquals(host, expected, nativeDestination.kind());
        for (final var scheme : new String[]{"http", "https"}) {
            final var url = scheme + "://" + host + ":8080/a%2fb?x=%40#%5c";
            final var urlDestination = ViewerDestination.classifyUrl(url);
            assertEquals(url, nativeDestination.kind(), urlDestination.kind());
            assertEquals(url, nativeDestination.host(), urlDestination.host());
            assertSame(url, urlDestination.original());
            assertEquals(url, nativeDestination.permits(false), urlDestination.permits(false));
            assertEquals(url, nativeDestination.permits(true), urlDestination.permits(true));
        }
    }
}
