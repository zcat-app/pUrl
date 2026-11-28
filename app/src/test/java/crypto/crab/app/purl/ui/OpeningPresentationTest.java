package crypto.crab.app.purl.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.OpeningPresentation.Route.*;

/** Required route is local syntax, never authorization, naming availability or readiness. */
public final class OpeningPresentationTest {
    private static final String ONION = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";

    @Test public void ordinaryOverridesAndUppercaseSchemesKeepTheirMeaning() {
        for (String exact : new String[]{"https://example.invalid/", "HTTP://example.invalid/path?x=1#part", "https://example.invalid/?url=http://demo.i2p/"}) {
            assertPresentation(exact, false, DIRECT, true, false);
            assertPresentation(exact, true, TOR, true, false);
        }
    }
    @Test public void onionRequiresTorRegardlessOfOrdinaryChoice() {
        for (boolean ordinaryTor : new boolean[]{false, true}) assertPresentation(ONION, ordinaryTor, TOR, true, true);
    }
    @Test public void i2pRequiresItsOwnRouteWithoutClaimingNamingReadiness() {
        for (boolean ordinaryTor : new boolean[]{false, true}) {
            assertPresentation("http://demo.i2p/", ordinaryTor, I2P, true, true);
            assertPresentation("HTTPS://demo.i2p:443/", ordinaryTor, I2P, true, true);
        }
    }
    @Test public void classifiedI2pIsDistinctFromAdmittedSyntax() {
        for (String exact : new String[]{"http://demo.i2p:444/", "http://short.b32.i2p/", "http://DEMO.i2p/"})
            assertPresentation(exact, true, I2P, false, true);
    }
    @Test public void malformedSpecialIdentitiesNeverDescribeAnOrdinaryRoute() {
        for (String exact : new String[]{"http://fake.onion/", "http://3g2upl4pq6kufc4m.onion/", "http://site..i2p/", "https://example.invalid\\fake.onion/"})
            for (boolean ordinaryTor : new boolean[]{false, true}) assertPresentation(exact, ordinaryTor, NONE, false, false);
    }
    @Test public void emptyUnsupportedAndMalformedInputHaveNoCleanOrRouteAdmission() {
        for (String exact : new String[]{null, "", "plain text", "mailto:user@example.invalid", "https://", "https://example.invalid:0/"})
            assertPresentation(exact, false, NONE, false, false);
    }
    private static void assertPresentation(String exact, boolean ordinaryTor, OpeningPresentation.Route route, boolean supported, boolean fixed) {
        final var shown = OpeningPresentation.forInput(exact, ordinaryTor);
        assertEquals(exact, route, shown.route());
        assertEquals(exact, supported, shown.supported());
        assertEquals(exact, fixed, shown.fixedByDestination());
    }
}
