package crypto.crab.app.purl.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParseURLUtilsTest {
    @Test
    public void queryValueDoesNotAbsorbOrdinaryFragment() {
        final var parsed = ParseURLUtils.parseURLWithParams("https://example.org/p?utm=x#section");
        assertEquals("https://example.org/p", parsed.baseUrl);
        assertEquals("x", parsed.parameters.get(0).value);
        assertFalse(parsed.parameters.get(0).shouldBeAdded);
    }

    @Test
    public void questionMarkInsideOrdinaryAnchorIsNotServerQuery() {
        final var parsed = ParseURLUtils.parseURLWithParams("https://example.org/#section?note");
        assertTrue(parsed.parameters.isEmpty());
    }

    @Test
    public void rawValuesAndDuplicateOccurrencesRemainDistinct() {
        final var parsed = ParseURLUtils.parseURLWithParams("https://example.org/?flag&empty=&a=1&a=1&raw=a%26b%3Dc+z");
        assertEquals(5, parsed.parameters.size());
        assertNull(parsed.parameters.get(0).value);
        assertEquals("", parsed.parameters.get(1).value);
        assertNotSame(parsed.parameters.get(2), parsed.parameters.get(3));
        assertEquals("a%26b%3Dc+z", parsed.parameters.get(4).value);
    }

    @Test
    public void essentialVideoAndSearchParametersDefaultToKept() {
        final var video = ParseURLUtils.parseURLWithParams("https://www.youtube.com/watch?v=video&utm_source=x");
        assertTrue(video.parameters.get(0).shouldBeAdded);
        assertFalse(video.parameters.get(1).shouldBeAdded);
        final var search = ParseURLUtils.parseURLWithParams("https://www.google.com/search?q=words&utm_source=x");
        assertTrue(search.parameters.get(0).shouldBeAdded);
        assertFalse(search.parameters.get(1).shouldBeAdded);
    }

    @Test
    public void ordinaryFragmentsAreOpaqueEvenWhenTheyLookLikeParameters() {
        for (final var suffix : new String[]{"#section", "#x=1", "#/route?x=1", "#section?note", "#"}) {
            assertEquals("https://example.org/p" + suffix,
                    clean("https://example.org/p?utm=x" + suffix));
        }
    }

    @Test
    public void keptOccurrencesRoundTripRawSyntaxAndInputOrder() {
        final var input = "https://example.org/p?flag&empty=&a=1&a=1&raw=a%26b%3Dc+z&eq=x=y&=value#section";
        final var parsed = ParseURLUtils.parseURLWithParams(input);
        for (final var parameter : parsed.parameters) {
            parameter.shouldBeAdded = true;
        }
        assertEquals(input, ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(2).shouldBeAdded = false;
        assertEquals("https://example.org/p?flag&empty=&a=1&raw=a%26b%3Dc+z&eq=x=y&=value#section",
                ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void explicitEmptySelectionDoesNotReapplyKnownDefaults() {
        final var parsed = ParseURLUtils.parseURLWithParams("https://www.youtube.com/watch?v=video&utm=x#section");
        parsed.parameters.get(0).shouldBeAdded = false;
        assertEquals("https://www.youtube.com/watch#section", ParseURLUtils.rebuildURL(parsed));
        assertEquals("https://www.youtube.com/watch#section", ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void nullAndEmptyInputAreSafeDuringEditing() {
        assertEquals("", clean(null));
        assertEquals("", clean(""));
        assertEquals("https://example.org/path", clean("https://example.org/path"));
    }

    @Test
    public void freshParseUsesCurrentValuesAndDefaults() {
        assertEquals("https://www.youtube.com/watch?v=new", clean("https://www.youtube.com/watch?v=new&utm=x"));
        assertEquals("https://example.org/", clean("https://example.org/?v=old"));
        assertEquals("https://www.google.com/search?q=words", clean("https://www.google.com/search?q=words&utm=x"));
    }

    @Test
    public void novinkyFragmentParametersAreDroppedOrKeptInTheFragment() {
        // Shape observed in Novinky links on Seznam; content ID and values are synthetic.
        final var input = "https://www.novinky.cz/clanek/fixture-123"
                + "#dop_ab_variant=0&dop_source_zone_name=novinky.sznhp.box&dop_vert_ab="
                + "&dop_id=123&source=hp&seq_no=1&utm_source=www.seznam.cz&utm_medium=z-boxiku";
        final var parsed = ParseURLUtils.parseURLWithParams(input);
        assertEquals(8, parsed.parameters.size());
        assertEquals("https://www.novinky.cz/clanek/fixture-123", ParseURLUtils.rebuildURL(parsed));
        for (final var parameter : parsed.parameters) {
            assertTrue(parameter.inFragment);
            parameter.shouldBeAdded = true;
        }
        assertEquals(input, ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(0).shouldBeAdded = false;
        assertTrue(ParseURLUtils.rebuildURL(parsed).contains("#dop_source_zone_name="));
    }

    @Test
    public void serverQueryAndKnownFragmentHaveIndependentOccurrences() {
        final var parsed = ParseURLUtils.parseURLWithParams("https://novinky.cz/p?x=query&flag#x=fragment&x=fragment&empty=");
        assertEquals(5, parsed.parameters.size());
        parsed.parameters.get(0).shouldBeAdded = true;
        parsed.parameters.get(3).shouldBeAdded = true;
        parsed.parameters.get(4).shouldBeAdded = true;
        assertEquals("https://novinky.cz/p?x=query#x=fragment&empty=", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(0).shouldBeAdded = false;
        assertEquals("https://novinky.cz/p#x=fragment&empty=", ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void fragmentRuleMatchesActualHttpHostBoundaries() {
        for (final var base : new String[]{"https://novinky.cz/p", "https://www.novinky.cz/p",
                "http://WWW.NOVINKY.CZ:8080/p", "https://novinky.cz./p"}) {
            assertEquals(base, clean(base + "#x=1"));
        }
        for (final var base : new String[]{"https://novinky.cz.evil.example/p", "https://evilnovinky.cz/p",
                "https://novinky.cz@evil.example/p", "https://evil.example/novinky.cz",
                "file://novinky.cz/p", "https://invalid host/novinky.cz"}) {
            assertEquals(base + "#x=1", clean(base + "#x=1"));
        }
        for (final var fragment : new String[]{"#section", "#/route?x=1", "#section?x=1", "#"}) {
            assertEquals("https://novinky.cz/p" + fragment, clean("https://novinky.cz/p" + fragment));
        }
    }

    @Test
    public void suppliedNovinkyExampleKeepsSelectedRequestIdInFragment() {
        final var base = "https://www.novinky.cz/clanek/ekonomika-evropa-spustila-konkurenci-vise-a-mastercard-40600317";
        final var parsed = ParseURLUtils.parseURLWithParams(base + "#dop_ab_variant=0&dop_id=40600317"
                + "&dop_req_id=synthetic-request-id&dop_source_zone_name=novinky.web.nexttoart");
        assertEquals(base, ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(2).shouldBeAdded = true;
        assertEquals(base + "#dop_req_id=synthetic-request-id", ParseURLUtils.rebuildURL(parsed));
    }

    private static String clean(String input) {
        return ParseURLUtils.rebuildURL(ParseURLUtils.parseURLWithParams(input));
    }
}
