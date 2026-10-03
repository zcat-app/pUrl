package crypto.crab.app.purl.utils;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class WebResponseUtilsTest {
    @Test public void missingAndBlankPhrasesHaveNonblankAsciiFallback() {
        for (final String phrase : new String[]{null, "", " ", "\t\r\n"}) {
            assertEquals("HTTP response", WebResponseUtils.reasonPhrase(phrase));
        }
    }

    @Test public void nonAsciiPhrasesHaveFallbackIncludingUnicodeWhitespaceAndSurrogates() {
        for (final var phrase : new String[]{"Přijato", "\u00a0", "OK\u0080", "\ud83d\ude00", "\ud800"}) {
            assertEquals("HTTP response", WebResponseUtils.reasonPhrase(phrase));
        }
    }

    @Test public void validPhrasesArePreservedWithoutImplyingSuccess() {
        for (final var phrase : new String[]{"OK", "Not Found", "Internal Server Error", " custom phrase "}) {
            assertEquals(phrase, WebResponseUtils.reasonPhrase(phrase));
        }
    }
}
