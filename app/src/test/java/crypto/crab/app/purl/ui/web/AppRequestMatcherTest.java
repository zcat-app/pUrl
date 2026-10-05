package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** Pure metadata regressions: no mocked Android objects or platform calls. */
public class AppRequestMatcherTest {
    private static final String ID = "x-purl-01234567-89abcdef-01234567-89abcdef";

    @Test public void markerIsFoundCaseInsensitivelyByFieldAndRemovedWithoutLosingCallerLanguage() {
        final var headers = AppRequestMatcher.lowercase(Map.of("Content-Language", "cs, en;q=0.5, " + ID));
        assertEquals(ID, AppRequestMatcher.captureToken(headers));
        AppRequestMatcher.stripToken(headers, ID);
        assertEquals("cs, en;q=0.5", headers.get("content-language"));
        assertNull(AppRequestMatcher.captureToken(headers));
    }

    @Test public void otherwiseAbsentLanguageHeaderDisappearsAfterOwnedMarkerRemoval() {
        final var headers = new HashMap<>(Map.of("content-language", ID, "content-type", "text/plain"));
        AppRequestMatcher.stripToken(headers, ID);
        assertFalse(headers.containsKey("content-language"));
        assertEquals("text/plain", headers.get("content-type"));
    }

    @Test public void fallbackUsesAcceptLanguageWithoutChangingTheOtherField() {
        final var headers = new HashMap<>(Map.of("content-language", "cs", "accept-language", "en, " + ID));
        assertEquals(ID, AppRequestMatcher.captureToken(headers));
        AppRequestMatcher.stripToken(headers, ID);
        assertEquals(Map.of("content-language", "cs", "accept-language", "en"), headers);
    }

    @Test public void duplicateAndMalformedReservedTokensAreAmbiguousRatherThanFirstWins() {
        for (final var headers : java.util.List.of(Map.of("content-language", ID + ", " + ID),
                Map.of("content-language", ID, "accept-language", ID),
                Map.of("content-language", "x-purl-malformed"),
                Map.of("content-language", "prefix-" + ID),
                Map.of("content-language", ID + ";q=0.5"))) {
            assertEquals("", AppRequestMatcher.captureToken(headers));
        }
    }

    @Test public void ordinaryLanguageValuesAreNotCaptureMetadata() {
        assertNull(AppRequestMatcher.captureToken(Map.of("content-language", "cs, en", "accept-language", "en;q=0.5")));
        final var headers = new HashMap<>(Map.of("content-language", "cs"));
        AppRequestMatcher.stripToken(headers, ID);
        assertEquals("cs", headers.get("content-language"));
    }
}
