package crypto.crab.app.purl.model;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import crypto.crab.app.purl.model.BookmarkTransferCodec.ExportFailure;
import crypto.crab.app.purl.model.BookmarkTransferCodec.ExportReason;
import crypto.crab.app.purl.model.BookmarkTransferCodec.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class BookmarkTransferCodecTest {
    private static final String ROW = "{\"url\":\"https://example.invalid/\",\"name\":\"name\",\"timestampMs\":0}";
    @Test public void exactFieldsAndSignedLongExtremesRoundTrip() throws Exception {
        for (final long timestamp : new long[]{Long.MIN_VALUE, -1, 0, Long.MAX_VALUE}) {
            final var row = new BookmarkTransferRecord("https://example.invalid/č?q=%2f&q=2#část", "🦀\r\nname", null, "", timestamp, true);
            final var bytes = new ByteArrayOutputStream();
            try (final var writer = BookmarkTransferCodec.writer(bytes)) {
                BookmarkTransferCodec.start(writer); BookmarkTransferCodec.writeRecord(writer, row, false); BookmarkTransferCodec.finish(writer);
            }
            final var actual = BookmarkTransferCodec.read(new ByteArrayInputStream(bytes.toByteArray())).records.get(0);
            assertTrue(actual.valid); assertTrue(row.sameFields(actual)); assertNull(actual.topic); assertEquals("", actual.description);
        }
        final var doc = read(envelope(ROW.replace("\"name\":\"name\"", "\"name\":\"name\",\"extra\":{\"a\":[null,true,2]}")));
        assertEquals(1, doc.ignoredFields); assertNull(doc.records.get(0).topic);
        assertTrue(doc.records.get(0).sameFields(read(envelope(ROW)).records.get(0)));
    }
    @Test public void invalidRowsDoNotHideLaterValidRows() throws Exception {
        for (final String stamp : new String[]{"1.0", "1e0", "\"1\"", "9223372036854775808", "null", "true"}) {
            final var doc = read(envelope(ROW.replace("\"timestampMs\":0", "\"timestampMs\":" + stamp) + "," + ROW));
            assertEquals(2, doc.records.size()); assertFalse(doc.records.get(0).valid); assertTrue(doc.records.get(1).valid);
        }
        final var doc = read(envelope("false," + ROW.replace("\"name\":\"name\"", "\"name\":[]") + "," + ROW));
        assertFalse(doc.records.get(0).valid); assertFalse(doc.records.get(1).valid); assertTrue(doc.records.get(2).valid);
    }
    @Test public void structuralErrorsRejectWholeFile() throws Exception {
        for (final String json : new String[]{envelope(ROW) + "false", envelope(ROW).replace("\"version\":1", "\"version\":1.0"),
                envelope(ROW).replace("\"version\":1", "\"version\":2"),
                envelope(ROW).replace("\"name\":\"name\"", "\"name\":\"x\",\"name\":\"y\""),
                envelope(ROW).replace("\"name\":\"name\"", "\"name\":\"\\ud800\""),
                envelope(ROW).replace("\"name\":\"name\"", "\"name\":\"\\u００４１\""),
                envelope(ROW).replace("\"records\":", "\"extra\":{\"x\":1,\"x\":2},\"records\":"),
                envelope(ROW).replace("0}", "01}"), envelope(ROW).replace("0}", "+1}"), envelope(ROW).replace("0}", "0,}"),
                envelope(ROW).substring(0, envelope(ROW).length()-1)}) reject(json);
        final var malformed = envelope(ROW).getBytes(StandardCharsets.UTF_8); malformed[3] = (byte) 0xff;
        try { BookmarkTransferCodec.read(new ByteArrayInputStream(malformed)); fail(); } catch (IOException expected) { }
        assertTrue(read(envelope(ROW.replace("\"name\":\"name\"", "\"name\":\"\\ud83e\\udd80\""))).records.get(0).valid);
    }
    @Test public void decodedFieldBoundsAreUtf8AndNeverTruncate() throws Exception {
        for (final var field : new Object[][]{{"url", 16384}, {"name", 4096}, {"topic", 4096}, {"description", 65536}}) {
            final var key = (String) field[0]; final int limit = (Integer) field[1];
            final String row = "{\"" + key + "\":\"" + "a".repeat(limit) + "\"}";
            assertEquals(1, read(envelope(row)).records.size()); reject(envelope(row.replace("a".repeat(limit), "a".repeat(limit+1))));
        }
        final var unicode = ROW.replace("\"name\":\"name\"", "\"name\":\"" + "é".repeat(2048) + "\"");
        assertTrue(read(envelope(unicode)).records.get(0).valid); reject(envelope(unicode.replace("é".repeat(2048), "é".repeat(2049))));
    }
    @Test public void everyStructuralBudgetIsEnforced() throws Exception {
        final String nesting = "[".repeat(15) + "0" + "]".repeat(15);
        read(extension("x", nesting)); reject(extension("x", "[" + nesting + "]"));
        final var members = new StringBuilder();
        for (int i = 0; i < 29; i++) members.append(",\"x").append(i).append("\":null");
        final String full = envelope("").replace("\"records\":[]", "\"records\":[]" + members);
        read(full); reject(full.replace("\"x28\":null", "\"x28\":null,\"extra\":null"));
        read(extension("x".repeat(256), "null")); reject(extension("x".repeat(257), "null"));
        read(extension("x", "1".repeat(128))); reject(extension("x", "1".repeat(129)));
        final String rows = String.join(",", Collections.nCopies(10000, "false"));
        assertEquals(10000, read(envelope(rows)).records.size()); reject(envelope(rows + ",false"));
        final String ignored = String.join(",", Collections.nCopies(16, "\"" + "x".repeat(65536) + "\""));
        reject(extension("x", "[" + ignored + "]"));
        // 16 string quote pairs, 15 commas, brackets and the unknown member's ,"x": syntax.
        final int syntax = 32 + 15 + 2 + ",\"x\":".length();
        final String atStringLimit = "[" + String.join(",", Collections.nCopies(15, "\"" + "x".repeat(65536) + "\""))
                + ",\"" + "x".repeat(65536 - syntax) + "\"]";
        read(extension("x", atStringLimit));
        reject(extension("x", atStringLimit.substring(0, atStringLimit.length()-2) + "x\"]"));
        final String small = envelope("");
        read(small + " ".repeat(BookmarkTransferCodec.MAX_BYTES-small.length()));
        reject(small + " ".repeat(BookmarkTransferCodec.MAX_BYTES-small.length()+1));
        try (final var writer = BookmarkTransferCodec.writer(new ByteArrayOutputStream())) {
            writer.write(" ".repeat(BookmarkTransferCodec.MAX_BYTES+1)); writer.flush(); fail();
        } catch (IOException expected) { }
    }
    @Test public void literalAndStructureHeavyUnknownMaterialRejectsWholeFileAtOneByteOver() throws Exception {
        for (final String token : new String[]{"true", "false", "null", "{}", "[]", "{\"a\":null}"}) {
            final int repetitions = (BookmarkTransferCodec.MAX_IGNORED - ",\"x\":".length() - 1) / (token.length()+1);
            final String body = String.join(",", Collections.nCopies(repetitions, token));
            final int padding = BookmarkTransferCodec.MAX_IGNORED - ",\"x\":".length() - body.length() - 2;
            final String atLimit = "[" + body + " ".repeat(padding) + "]";
            final String known = envelope(ROW);
            final String prefix = known.substring(0, known.length()-1) + ",\"x\":";
            final var accepted = read(prefix + atLimit + "}");
            assertEquals(1, accepted.records.size()); assertTrue(accepted.records.get(0).valid);
            assertEquals(1, accepted.ignoredFields);
            reject(prefix + atLimit.substring(0,atLimit.length()-1) + " ]}");
        }
        // Preserve the reviewer's concrete literal-heavy regressions, each beside a valid row.
        final String known = envelope(ROW); final String prefix = known.substring(0,known.length()-1) + ",\"x\":[";
        for (final String token : new String[]{"true", "null"})
            reject(prefix + String.join(",",Collections.nCopies(262145,token)) + "]}");
        reject(prefix + String.join(",",Collections.nCopies(209716,"false")) + "]}");
    }
    @Test public void classificationExcludesAmbiguousGroupsAndKeepsRawIdentitiesDistinct() {
        final var a = row("https://example.invalid/a?q=%2f", "a", 1);
        final var b = row("https://example.invalid/a?q=%2F", "b", 2);
        final var invalid = new BookmarkTransferRecord(a.url, null, null, null, 1, false);
        final var preview = new BookmarkTransferPreview(Arrays.asList(a, a, invalid, b), 1, Collections.emptyMap());
        assertEquals(Arrays.asList(BookmarkTransferPreview.Status.AMBIGUOUS, BookmarkTransferPreview.Status.AMBIGUOUS,
                BookmarkTransferPreview.Status.AMBIGUOUS, BookmarkTransferPreview.Status.NEW), preview.statuses);
        final var saved = new java.util.HashMap<String, BookmarkTransferRecord>(); saved.put(a.url, a); saved.put(b.url, row(b.url,"changed",2));
        assertEquals(Arrays.asList(BookmarkTransferPreview.Status.SAVED, BookmarkTransferPreview.Status.DUPLICATE,
                BookmarkTransferPreview.Status.CONFLICT), new BookmarkTransferPreview(Arrays.asList(a,a,b),0,saved).statuses);
        assertEquals(2, new BookmarkTransferPreview(Arrays.asList(a,row(a.url,"a",2)),0,Collections.emptyMap())
                .counts[BookmarkTransferPreview.Status.AMBIGUOUS.ordinal()]);
    }
    private static BookmarkTransferRecord row(String url, String name, long stamp) { return new BookmarkTransferRecord(url,name,null,"",stamp,true); }
    private static String envelope(String rows) { return "{\"format\":\"purl-address-book\",\"version\":1,\"records\":["+rows+"]}"; }
    private static String extension(String key, String value) { return envelope("").replace("\"records\":[]", "\"records\":[],\""+key+"\":"+value); }
    private static BookmarkTransferCodec.Document read(String json) throws IOException { return BookmarkTransferCodec.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))); }
    private static void reject(String json) throws Exception { try { read(json); fail("Expected whole-file rejection"); } catch (IOException expected) { } }

    @Test public void exportFieldsUseUtf8BytesAndRefuseWithoutWritingValues() throws Exception {
        for (final var field : Field.values()) {
            final int limit = switch (field) {
                case URL -> 16384;
                case NAME, TOPIC -> 4096;
                case DESCRIPTION -> 65536;
            };
            final String exact = "🦀".repeat(limit / 4);
            final var output = new StringWriter();
            BookmarkTransferCodec.writeRecord(output, withField(field, exact), 1);
            assertTrue(output.toString().contains(exact));
            for (final String value : new String[]{exact + "x", "private\ud800", "private\udc00"}) {
                final var refused = new StringWriter();
                final var error = assertThrows(ExportFailure.class, () ->
                        BookmarkTransferCodec.writeRecord(refused, withField(field, value), 7));
                assertEquals(value.startsWith("private") ? ExportReason.MALFORMED_UNICODE
                        : ExportReason.FIELD_BYTES, error.reason);
                assertEquals(field, error.field);
                assertEquals(7, error.ordinal);
                assertFalse(error.toString().contains("private"));
                assertFalse(error.toString().contains("🦀"));
                assertNull(error.getCause());
                assertEquals("", refused.toString());
            }
        }
    }

    private static BookmarkTransferRecord withField(Field field, String value) {
        return new BookmarkTransferRecord(field == Field.URL ? value : "https://example.invalid/",
                field == Field.NAME ? value : "name", field == Field.TOPIC ? value : null,
                field == Field.DESCRIPTION ? value : "", 1, true);
    }

    @Test public void exportCountAndEncodedDocumentLimitsAreDistinct() throws Exception {
        BookmarkTransferCodec.checkExportCount(10000);
        final var count = assertThrows(ExportFailure.class,
                () -> BookmarkTransferCodec.checkExportCount(10001));
        assertEquals(ExportReason.ROW_COUNT, count.reason);
        assertNull(count.field);
        assertEquals(0, count.ordinal);
        for (final boolean flush : new boolean[]{true, false}) {
            final var bytes = new ByteArrayOutputStream();
            final var writer = BookmarkTransferCodec.writer(bytes);
            final String block = "č".repeat(4096);
            for (int i = 0; i < 1024; i++) writer.write(block);
            writer.flush();
            assertEquals(8 * 1024 * 1024, bytes.size());
            final var tooBig = assertThrows(ExportFailure.class, () -> {
                writer.write('x');
                if (flush) writer.flush(); else writer.close();
            });
            assertEquals(ExportReason.DOCUMENT_BYTES, tooBig.reason);
            assertNull(tooBig.field);
            assertEquals(0, tooBig.ordinal);
            assertEquals(8 * 1024 * 1024, bytes.size());
        }
    }

    @Test public void stageFailuresRetainOriginalIOException() {
        for (final String operation : new String[]{"write", "flush", "close"}) {
            final var failure = new IOException(operation);
            final var stream = new OutputStream() {
                @Override public void write(int b) throws IOException {
                    if ("write".equals(operation)) throw failure;
                }
                @Override public void flush() throws IOException {
                    if ("flush".equals(operation)) throw failure;
                }
                @Override public void close() throws IOException {
                    if ("close".equals(operation)) throw failure;
                }
            };
            assertSame(failure, assertThrows(IOException.class, () -> {
                final var writer = BookmarkTransferCodec.writer(stream);
                BookmarkTransferCodec.start(writer);
                if ("close".equals(operation)) writer.close(); else writer.flush();
            }));
        }
    }

    @Test public void ordinalExportKeepsV1BytesIncludingLegacyValues() throws Exception {
        final var bytes = new ByteArrayOutputStream();
        try (final var writer = BookmarkTransferCodec.writer(bytes)) {
            BookmarkTransferCodec.start(writer);
            final var row = new BookmarkTransferRecord("č", "", null, "\n", -1, true);
            BookmarkTransferCodec.writeRecord(writer, row, 1);
            BookmarkTransferCodec.writeRecord(writer, row, 2);
            BookmarkTransferCodec.finish(writer);
        }
        final String expected = "{\"url\":\"č\",\"name\":\"\",\"topic\":null,"
                + "\"description\":\"\\n\",\"timestampMs\":-1}";
        assertArrayEquals(("{\"format\":\"purl-address-book\",\"version\":1,\"records\":["
                + expected + "," + expected + "]}\n").getBytes(StandardCharsets.UTF_8), bytes.toByteArray());
    }
}
