package crypto.crab.app.purl.utils;

import java.util.HexFormat;

import okhttp3.Headers;

import org.junit.Test;
import static org.junit.Assert.*;

public class NymDestinationPolicyTest {
    @Test public void eligibleHttpsNamesHaveNoSiteAllowlist() {
        for (String url : new String[]{
                "https://zecsite.org/", "HTTPS://EXAMPLE.COM.:443/path?q=1#f",
                "https://bücher.de:443/", "https://xn--bcher-kva.de/", "https://new.example.org/a",
                "https://example.com:00443/"}) {
            assertTrue(url, NymDestinationPolicy.permitsUrl(url));
        }
    }

    @Test public void urlPolicyRejectsSchemeCredentialsPortsAndMalformedAuthorities() {
        for (String url : new String[]{
                null, "", "http://example.com:443/", "wss://example.com/", "https:example.com",
                "https://u:p@example.com/", "https://@example.com/", "https://user%40name@example.com/",
                "https://example.com:80/", "https://example.com:8443/", "https://bücher.de:8443/",
                "https://bücher.de:/", "https://example.com:/", "https://example.com%2e/",
                "https://example.com\\evil.org/", "https://example.com/ a"}) {
            assertFalse(String.valueOf(url), NymDestinationPolicy.permitsUrl(url));
        }
    }

    @Test public void explicitVisitIdentifiesOnlyOtherwiseEligibleCredentialLinks() {
        final String clean = "HTTPS://BÜCHER.de:443/%2f?q=a%40b#@";
        for (String userInfo : new String[]{"name%40site:p%3Ass", "", ":"}) {
            final String original = "HTTPS://" + userInfo + "@" + clean.substring("HTTPS://".length());
            final var link = NymDestinationPolicy.credentialLink(original);
            assertNotNull(link);
            assertEquals(original, link.original());
            assertEquals(clean, link.clean());
            assertEquals("xn--bcher-kva.de", link.host());
            assertTrue(NymDestinationPolicy.permitsExplicitVisit(original));
            assertFalse(NymDestinationPolicy.permitsUrl(original));
        }
        assertTrue(NymDestinationPolicy.permitsExplicitVisit(clean));
        assertNull(NymDestinationPolicy.credentialLink(clean));
        for (String refused : new String[]{
                "https://a@@example.org/", "https://u@example.org:444/", "https://u@node.local/",
                "https://u@8.8.8.8/", "https://u@drop.i2p/", "https://u@host.onion/",
                "http://u@example.org/", "https:////u@example.org/"}) {
            assertFalse(refused, NymDestinationPolicy.permitsExplicitVisit(refused));
        }
    }

    @Test public void disclosedHostMatchesTheAdapterForOriginalAndCleanIdnLinks() {
        for (String[] names : new String[][]{
                {"faß.example.org", "xn--fa-hia.example.org"},
                {"bücher.example.org", "xn--bcher-kva.example.org"},
                {"example.org", "example.org"}
        }) {
            final String clean = "https://" + names[0] + "/%2f?q=a%40b#fragment";
            final String original = "https://synthetic:fixture@" + clean.substring("https://".length());
            final var link = NymDestinationPolicy.credentialLink(original);
            assertNotNull(link);
            assertEquals(names[1], link.host());
            assertEquals(original, link.original());
            assertEquals(clean, link.clean());
            assertEquals(link.host(), WebRequestUtils.build(link.original(), "GET", Headers.of(), null).url().host());
            assertEquals(link.host(), WebRequestUtils.build(link.clean(), "GET", Headers.of(), null).url().host());
        }
    }

    @Test public void passwordNoticeRequiresANonemptyPasswordInTheAuthority() {
        for (String userInfo : new String[]{"name:password", ":password", "name:%3A"}) {
            assertTrue(NymDestinationPolicy.credentialLink("https://" + userInfo + "@example.org/").hasPassword());
        }
        for (String userInfo : new String[]{"name", "name:", "name%3Apassword", "", ":"}) {
            assertFalse(NymDestinationPolicy.credentialLink("https://" + userInfo + "@example.org/a:b").hasPassword());
        }
    }

    @Test public void nativePolicyRejectsLiteralsAmbiguousIpsAndRecognizedLocalNames() {
        for (String host : new String[]{
                null, "", "127.0.0.1", "8.8.8.8", "2130706433", "0177.0.0.1", "127.1",
                "0x7f000001", "::1", "[2001:4860:4860::8888]", "::ffff:127.0.0.1",
                "localhost", "host.localhost", "printer.local", "server.internal",
                "site.home.arpa", "host.lan", "host.localdomain", "host.home",
                "1.0.0.127.in-addr.arpa", "site.ip6.arpa", "host.alt",
                "site.i2p", "invalid.onion", "site.test", "site.invalid",
                "example.com%2f", "example.com:443", "example..com", "example.com..",
                "example。com"}) {
            assertFalse(String.valueOf(host), NymDestinationPolicy.permitsHost(host, 443));
        }
        assertTrue(NymDestinationPolicy.permitsHost("EXAMPLE.COM.", 443));
        assertFalse(NymDestinationPolicy.permitsHost("example.com", 80));
        assertFalse(NymDestinationPolicy.permitsHost("example.com", 0));
        assertFalse(NymDestinationPolicy.permitsHost("example.com", 65536));
    }

    @Test public void webSocketsHaveTheSameHostnamePortAndCredentialBoundary() {
        assertTrue(NymDestinationPolicy.permitsWebSocketUrl("wss://example.org/path"));
        assertTrue(NymDestinationPolicy.permitsWebSocketUrl("WSS://bücher.de:443/path"));
        for (String url : new String[]{"ws://example.org:443/", "wss://u@example.org/",
                "wss://bücher.de:8443/", "wss://localhost/", "wss://8.8.8.8/",
                "https://example.org/", "wss://example.org:80/"}) {
            assertFalse(url, NymDestinationPolicy.permitsWebSocketUrl(url));
        }
    }

    @Test public void resolvedAddressPolicyUsesRawFamilyAndRejectsSpecialUseRanges() {
        final var hex = HexFormat.of();
        for (String raw : new String[]{"01010101", "643f0000",
                "64800001", "abfffffe", "ac200001", "c0000101", "c614ffff",
                "26064700470000000000000000001111"}) {
            assertTrue(raw, NymDestinationPolicy.permitsPublicAddress(hex.parseHex(raw)));
        }
        for (String raw : new String[]{
                "00000001", "0affffff", "64400000", "647fffff", "7f000001", "a9fe0101", "ac100001",
                "ac1fffff", "c0000009", "c0000201", "c0586302", "c0a80101", "c6120001", "c613ffff",
                "c6336401", "cb007101", "e0000001", "ffffffff", "abcd",
                "00000000000000000000ffff7f000001", "0064ff9b00000000000000000a000001",
                "20010000000000000000000000000001", "20010db8000000000000000000000001",
                "20027f00000100000000000000000001", "3ffe0000000000000000000000000001",
                "3fff0fff000000000000000000000001", "fc000000000000000000000000000001",
                "fe800000000000000000000000000001", "ff020000000000000000000000000001"}) {
            assertFalse(raw, NymDestinationPolicy.permitsPublicAddress(hex.parseHex(raw)));
        }
    }
}
