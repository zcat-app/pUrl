package crypto.crab.app.purl.model;

import static crypto.crab.app.purl.model.BookmarkSavePolicy.Status.*;
import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

public final class BookmarkSavePolicyTest {
    private static final String PREFIX = "https://example.invalid/";

    private static String url(int bytes) {
        final String tail = "é€🌍";
        return PREFIX + "x".repeat(bytes - PREFIX.length() - 9) + tail;
    }

    @Test public void manualKeyIsExactAndDistinctFromTheBackupBoundary() {
        assertEquals(FITS, BookmarkSavePolicy.url(url(2047), null));
        assertEquals(2048, url(2048).getBytes(StandardCharsets.UTF_8).length);
        assertEquals(AT_LIMIT, BookmarkSavePolicy.url(url(2048), null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.url(url(2049), null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.url(url(2049), url(2050)));
        assertEquals(UNCHANGED_LONG_URL, BookmarkSavePolicy.url(url(2049), url(2049)));
        assertEquals(UNCHANGED_LONG_URL, BookmarkSavePolicy.url(url(16384), url(16384)));
        assertEquals(BLOCKS_BACKUP, BookmarkSavePolicy.url(url(16385), url(16385)));
        assertEquals(TOO_LONG, BookmarkSavePolicy.url(url(20000), null));
        assertEquals(AT_LIMIT, BookmarkSavePolicy.url(url(2048), url(20000)));
    }

    @Test public void newAndChangedNamesRequireNonblankText() {
        final var legacy = new UrlRecord();
        legacy.name = "   ";
        for (String blank : new String[]{null, "", "   ", "\t\n", "\u2003\u00a0", "\u0001"}) {
            assertEquals(REQUIRED, BookmarkSavePolicy.name(blank, null));
        }
        assertEquals(FITS, BookmarkSavePolicy.name("   ", legacy));
        assertEquals(REQUIRED, BookmarkSavePolicy.name("  ", legacy));
        assertEquals(FITS, BookmarkSavePolicy.name("  é  ", null));
    }

    @Test public void multibyteMetadataChecksDoNotChangeLegacyValues() {
        final var legacy = new UrlRecord();
        final String text = "é".repeat(2048);
        final String note = "🌍".repeat(16384);
        assertEquals(FITS, BookmarkSavePolicy.name(text,null));
        assertEquals(FITS, BookmarkSavePolicy.topic(text,null));
        assertEquals(FITS, BookmarkSavePolicy.description(note,null));
        legacy.name = legacy.topic = text + "x";
        legacy.description = note + "x";
        assertEquals(TOO_LONG, BookmarkSavePolicy.name(legacy.name, null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.topic(legacy.topic, null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.description(legacy.description, null));
        assertEquals(BLOCKS_BACKUP, BookmarkSavePolicy.name(legacy.name, legacy));
        assertEquals(BLOCKS_BACKUP, BookmarkSavePolicy.topic(legacy.topic, legacy));
        assertEquals(BLOCKS_BACKUP, BookmarkSavePolicy.description(legacy.description, legacy));
        assertEquals(TOO_LONG, BookmarkSavePolicy.name(text + "y", legacy));
        assertEquals(TOO_LONG, BookmarkSavePolicy.topic(text + "y", legacy));
        assertEquals(TOO_LONG, BookmarkSavePolicy.description(note + "y", legacy));
        assertEquals(FITS, BookmarkSavePolicy.topic(null, legacy));
        assertEquals(FITS, BookmarkSavePolicy.description("", legacy));
    }

    @Test public void manualAdmissionRejectsInvalidNewDestinationsAndNonexactRenames() {
        final var value = new UrlRecord();
        value.name = "Fixture";
        value.url = "not a URL";
        assertFalse(BookmarkSavePolicy.accepts(value, null));
        value.url = url(2048);
        assertTrue(BookmarkSavePolicy.accepts(value, null));
        final var old = new UrlRecord();
        old.url = url(2049);
        value.url = old.url;
        assertTrue(BookmarkSavePolicy.accepts(value, old));
        value.url = old.url.replace('x', 'X');
        assertFalse(BookmarkSavePolicy.accepts(value, old));
    }

    @Test public void malformedUnicodeNeverCountsAsReplacementBytes() {
        for (String broken : new String[]{"a\ud800", "\udc00", "\ud800x"}) {
            assertEquals(MALFORMED, BookmarkSavePolicy.url(PREFIX + broken, null));
            assertEquals(MALFORMED, BookmarkSavePolicy.name(broken, null));
            assertEquals(MALFORMED, BookmarkSavePolicy.topic(broken, null));
            assertEquals(MALFORMED, BookmarkSavePolicy.description(broken, null));
        }
    }
}
