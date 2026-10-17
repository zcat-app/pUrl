package crypto.crab.app.purl.utils;

import org.junit.Test;

import static crypto.crab.app.purl.utils.SharingServerConfig.*;
import static org.junit.Assert.*;

/** Local syntax/canonical pair/route policy. No resolver, certificate, connection or transfer proof. */
public class SharingServerConfigTest {
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
    private static SharingServerConfig custom(String url) { return SharingServerConfig.custom(url, "transit.example", "4001"); }
    private static Invalid bad(Field field, Runnable parse) {
        final var failure = assertThrows(Invalid.class, parse::run); assertEquals(field, failure.field()); return failure;
    }
    @Test public void officialProjectDefaultsAreTwoExplicitCanonicalEndpoints() {
        final var c = official(); assertEquals(Mode.OFFICIAL, c.mode());
        assertEquals("wss://relay.magic-wormhole.io:443/v1", c.mailboxUrl());
        assertEquals("relay.magic-wormhole.io", c.mailbox().host()); assertEquals(443, c.mailbox().port());
        assertEquals("transit.magic-wormhole.io", c.fileRelay().host()); assertEquals(4001, c.fileRelay().port());
        assertEquals("transit.magic-wormhole.io:4001", c.fileRelay().authority()); assertSame(c, c.requireRoute(false));
    }
    @Test public void omittedMailboxPortAndPathHaveVisibleDefaults() {
        assertEquals("wss://relay.example:443/v1", custom("wss://relay.example").mailboxUrl());
        assertEquals("/", custom("wss://relay.example/").mailboxPath());
        assertEquals("wss://relay.example:8443/rendezvous/v1", custom("wss://relay.example:8443/rendezvous/v1").mailboxUrl());
    }
    @Test public void dnsCaseRootDotIdnaAndPortsUseOneAsciiConstructorIdentity() {
        final var c = SharingServerConfig.custom("WSS://BÜCHER.Example.:00443/v1", "TRANSIT.Example.", "0004001");
        assertEquals("wss://xn--bcher-kva.example:443/v1", c.mailboxUrl());
        assertEquals("xn--bcher-kva.example:443", c.mailbox().authority());
        assertEquals("transit.example:4001", c.fileRelay().authority());
        assertEquals(Mode.CUSTOM, c.mode());
    }
    @Test public void ipv6BracketExpandedAndIpv4TailFormsNormalizeLocally() {
        final String[][] vectors = {
                {"0:0:0:0:0:0:0:1", "::1"}, {"::", "::"},
                {"2001:0DB8:0000:0000:0000:0000:0000:1", "2001:db8::1"},
                {"2001:0:0:1:0:0:1:1", "2001::1:0:0:1:1"},
                {"::ffff:192.0.2.1", "::ffff:c000:201"}, {"1:2:3:4:5:6:7:8", "1:2:3:4:5:6:7:8"}
        };
        for (final var v : vectors) {
            final var c = SharingServerConfig.custom("wss://[" + v[0] + "]:0443/v1", "[" + v[0] + "]", "4001");
            assertEquals(v[1], c.mailbox().host()); assertEquals(v[1], c.fileRelay().host());
            assertEquals("wss://[" + v[1] + "]:443/v1", c.mailboxUrl());
            assertEquals("[" + v[1] + "]:4001", c.fileRelay().authority());
        }
    }
    @Test public void ordinaryIpv4AndNumericPortExtremesRemainExact() {
        final var c = SharingServerConfig.custom("wss://192.0.2.1:1/v1", "255.255.255.255", "65535");
        assertEquals("192.0.2.1:1", c.mailbox().authority()); assertEquals("255.255.255.255:65535", c.fileRelay().authority());
        assertSame(c, c.requireRoute(true));
    }
    @Test public void relativeOpaqueNonWssAndAuthoritylessMailboxInputsAreRefused() {
        for (final var url : new String[]{"ws://relay.example/v1", "http://relay.example/v1", "https://relay.example/v1", "ftp://relay.example/", "relay.example", "wss:relay.example", "wss:/relay.example", "wss:///v1", "wss://", ""})
            bad(Field.MAILBOX, () -> custom(url));
        bad(Field.MAILBOX, () -> custom(null));
    }
    @Test public void userinfoQueryFragmentEvenEmptyNeverEnterAMailboxConfig() {
        for (final var url : new String[]{"wss://name@relay.example/v1", "wss://name:password@relay.example/v1", "wss://@relay.example/v1", "wss://relay.example/v1?", "wss://relay.example/v1?relay=other.example", "wss://relay.example/v1#", "wss://relay.example/v1#other", "wss://a@b@relay.example/v1", "wss://relay%40example/v1"})
            bad(Field.MAILBOX, () -> custom(url));
    }
    @Test public void malformedZonesBracketsAndAmbiguousAuthoritiesAreRefused() {
        for (final var url : new String[]{"wss://[fe80::1%25eth0]/v1", "wss://::1/v1", "wss://[::1]evil/v1", "wss://[xyz]/v1", "wss://[::1]:443:80/v1", "wss://relay.example\\@other.example/v1", "wss://relay.example%2e/v1"})
            bad(Field.MAILBOX, () -> custom(url));
        for (final var host : new String[]{"::1%eth0", "[::1%25eth0]", "[::1]evil", "[xyz]", "transit.example:4001", "user@transit.example", "transit.example/path"})
            bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", host, "4001"));
    }
    @Test public void legacyNumericAddressesAndMalformedDnsNeverBecomeDestinations() {
        for (final var host : new String[]{"127.1", "2130706433", "0x7f000001", "0177.0.0.1", "127.00.0.1", "256.1.1.1", "a..example", "-a.example", "a-.example", "a_example", "example。com", "example.."}) {
            bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", host, "4001"));
            bad(Field.MAILBOX, () -> custom("wss://" + host + "/v1"));
        }
    }
    @Test public void allFieldsRejectWhitespaceControlsAndMalformedScalars() {
        for (final var bad : new String[]{" ", "\t", "\n", "\r", "\u0000", "\u00a0", "\u200b", "\u202e", "\ud800"}) {
            bad(Field.MAILBOX, () -> custom("wss://relay.example/v1" + bad));
            bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit" + bad + ".example", "4001"));
            bad(Field.FILE_PORT, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.example", "4" + bad + "001"));
        }
    }
    @Test public void escapedControlsWhitespaceAndMalformedPathEscapesAreRefused() {
        for (final var path : new String[]{"/%00", "/%0a", "/%20", "/%7f", "/%C2%A0", "/%5c", "/%xz", "/%"})
            bad(Field.MAILBOX, () -> custom("wss://relay.example" + path));
    }
    @Test public void absolutePathAndUnicodePathArePreservedAsAsciiForUseAndDisplay() {
        final var c = custom("wss://relay.example:8443/équipe/%2Fv1");
        assertEquals("/" + "%C3%A9quipe/%2Fv1", c.mailboxPath());
        assertEquals("wss://relay.example:8443/%C3%A9quipe/%2Fv1", c.mailboxUrl());
        assertEquals("wss://relay.example:443//v1", custom("wss://relay.example//v1").mailboxUrl());
    }
    @Test public void mailboxBoundsApplyToInputUtf8AndCanonicalOutgoingAddress() {
        final var prefix = "wss://relay.example:443/";
        final var maximum = prefix + "a".repeat(MAILBOX_LIMIT - prefix.length());
        assertEquals(maximum, custom(maximum).mailboxUrl());
        assertEquals(Problem.TOO_LONG, bad(Field.MAILBOX, () -> custom(maximum + "a")).problem());
        bad(Field.MAILBOX, () -> custom("wss://relay.example/" + "é".repeat(1024)));
        // Input UTF8 fits, but percent-escaped ASCII actually passed to a future constructor does not.
        assertEquals(Problem.TOO_LONG, bad(Field.MAILBOX, () -> custom(prefix + "é".repeat(400))).problem());
    }
    @Test public void fileHostHasUtf8AndDnsLabelBoundsBeforeAnyPairExists() {
        assertEquals(Problem.TOO_LONG, bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", "é".repeat(128), "4001")).problem());
        bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", "a".repeat(64) + ".example", "4001"));
        final var maximum = "a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
        assertEquals(253, maximum.length()); assertEquals(maximum, SharingServerConfig.custom("wss://relay.example/v1", maximum, "4001").fileRelay().host());
    }
    @Test public void missingNonnumericZeroOverflowAndHugePortsAreFieldSpecific() {
        for (final var value : new String[]{"", "0", "65536", "-1", "+443", "4.001", "４４３", "99999999999999999999999"}) {
            bad(Field.FILE_PORT, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.example", value));
            bad(Field.MAILBOX, () -> custom("wss://relay.example:" + value + "/v1"));
        }
        bad(Field.FILE_PORT, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.example", null));
        assertEquals(Problem.TOO_LONG, bad(Field.FILE_PORT, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.example", "0".repeat(2049) + "1")).problem());
    }
    @Test public void partialPairNeverProducesAConfigOrDerivesAFileEndpoint() {
        bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", null, "4001"));
        bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", "", "4001"));
        bad(Field.FILE_PORT, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.example", ""));
    }
    @Test public void i2pIsUnavailableInEitherEndpointForBothRoutes() {
        assertEquals(Problem.I2P_UNAVAILABLE, bad(Field.MAILBOX, () -> custom("wss://mail.i2p/v1")).problem());
        assertEquals(Problem.I2P_UNAVAILABLE, bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", "transit.i2p", "4001")).problem());
    }
    @Test public void publishedV3OnionIsLocallyValidButDirectPrestartIsRefused() {
        final var mailbox = custom("wss://" + ONION.toUpperCase(java.util.Locale.ROOT) + "/v1");
        assertEquals(ONION, mailbox.mailbox().host()); assertSame(mailbox, mailbox.requireRoute(true));
        assertEquals(Problem.ONION_REQUIRES_TOR, bad(Field.MAILBOX, () -> mailbox.requireRoute(false)).problem());
        final var transit = SharingServerConfig.custom("wss://relay.example/v1", ONION, "4001");
        assertSame(transit, transit.requireRoute(true));
        assertEquals(Problem.ONION_REQUIRES_TOR, bad(Field.FILE_HOST, () -> transit.requireRoute(false)).problem());
    }
    @Test public void wrongOnionChecksumAndIdnaSpecialSuffixAreRejected() {
        bad(Field.MAILBOX, () -> custom("wss://pc6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/v1"));
        bad(Field.FILE_HOST, () -> SharingServerConfig.custom("wss://relay.example/v1", ONION.replace("onion", "ｏｎｉｏｎ"), "4001"));
    }
    @Test public void explicitCustomModeAndEarlierSnapshotNeverChangeWhenAnotherPairIsParsed() {
        final var captured = custom("wss://first.example:8443/one");
        final var changed = SharingServerConfig.custom("wss://second.example:9443/two", "new-transit.example", "5001");
        assertEquals("wss://first.example:8443/one", captured.mailboxUrl()); assertEquals("transit.example:4001", captured.fileRelay().authority());
        assertEquals("wss://second.example:9443/two", changed.mailboxUrl());
        assertEquals(Mode.CUSTOM, SharingServerConfig.custom(OFFICIAL_MAILBOX, OFFICIAL_FILE_HOST, "4001").mode());
    }
}
