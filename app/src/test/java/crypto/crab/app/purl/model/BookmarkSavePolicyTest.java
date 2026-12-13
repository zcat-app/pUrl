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
        assertEquals(TOO_LONG, BookmarkSavePolicy.name(text,null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.topic(text,null));
        legacy.name = legacy.topic = text;
        assertEquals(FITS, BookmarkSavePolicy.name(text,legacy));
        assertEquals(FITS, BookmarkSavePolicy.topic(text,legacy));
        assertEquals(TOO_LONG, BookmarkSavePolicy.description(note,null));
        legacy.description = note;
        assertEquals(FITS, BookmarkSavePolicy.description(note,legacy));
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

    @Test public void metadataCountsWholeCodePointsAndRejectsBrokenBoundaries() {
        assertEquals(FITS, BookmarkSavePolicy.name("🌍".repeat(200), null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.name("🌍".repeat(200) + "x", null));
        assertEquals(FITS, BookmarkSavePolicy.topic("🌍".repeat(60), null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.topic("🌍".repeat(60) + "x", null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.topic("e\u0301".repeat(31), null));
        for (int limit : new int[]{60, 200}) {
            String full = "🌍".repeat(limit);
            assertEquals(FITS, BookmarkSavePolicy.metadataEdit(limit, full, 0, 2, "!🌍!", 1, 3));
            assertEquals(FITS, BookmarkSavePolicy.metadataEdit(limit, full, 0, 2, "", 0, 0));
            assertEquals(TOO_LONG, BookmarkSavePolicy.metadataEdit(limit, full, 0, 2, "ab", 0, 2));
            assertEquals(MALFORMED, BookmarkSavePolicy.metadataEdit(limit, full, 1, 2, "", 0, 0));
            assertEquals(MALFORMED, BookmarkSavePolicy.metadataEdit(limit, full, 0, 1, "", 0, 0));
            assertEquals(MALFORMED, BookmarkSavePolicy.metadataEdit(limit, full, 0, 2, "🌍", 0, 1));
        }
    }

    @Test public void notesUseUtf8BytesForWholeSelectionAndLegacyShortening() {
        final String exact = "🌍".repeat(512);
        assertTrue(BookmarkSavePolicy.noteAtLimit(exact));
        assertEquals(FITS, BookmarkSavePolicy.description(exact, null));
        assertEquals(TOO_LONG, BookmarkSavePolicy.description(exact+"x", null));
        assertEquals(FITS, BookmarkSavePolicy.noteEdit(exact, 0, 2, "!éé!", 1, 3));
        assertEquals(TOO_LONG, BookmarkSavePolicy.noteEdit(exact, 0, 2, "ééx", 0, 3));
        assertEquals(MALFORMED, BookmarkSavePolicy.noteEdit(exact, 0, 1, "", 0, 0));
        assertEquals(MALFORMED, BookmarkSavePolicy.noteEdit("", 0, 0, "\ud800", 0, 1));
        final String old = exact + "éé";
        assertEquals(FITS, BookmarkSavePolicy.noteEdit(old, 0, 2, "字", 0, 1));
        assertEquals(TOO_LONG, BookmarkSavePolicy.noteEdit(old, 0, 2, "🙂", 0, 2));
        final var original = new UrlRecord();
        original.description = old;
        assertEquals(FITS, BookmarkSavePolicy.description(old, original));
        assertEquals(TOO_LONG, BookmarkSavePolicy.description(exact+"é", original));
        assertEquals(FITS, BookmarkSavePolicy.description(exact, original));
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
