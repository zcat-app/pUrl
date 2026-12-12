package crypto.crab.app.purl.model;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Strict streaming version-1 JSON. No tree for ignored values and no floating-point conversion. */
public final class BookmarkTransferCodec {
    public static final int MAX_BYTES = 8 * 1024 * 1024, MAX_ROWS = 10000;
    public static final int MAX_URL = 16384, MAX_NAME = 4096, MAX_TOPIC = 4096,
            MAX_DESCRIPTION = 65536, MAX_DEPTH = 16, MAX_MEMBERS = 32,
            MAX_KEY = 256, MAX_IGNORED = 1024 * 1024, MAX_NUMBER = 128;
    private static final Object OTHER = new Object();

    public static final class Document {
        public final List<BookmarkTransferRecord> records;
        public final int ignoredFields;
        Document(List<BookmarkTransferRecord> records, int ignoredFields) {
            this.records = Collections.unmodifiableList(records);
            this.ignoredFields = ignoredFields;
        }
    }

    public static Document read(InputStream input) throws IOException {
        final var decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        return new Parser(new InputStreamReader(new BoundedInput(input), decoder)).document();
    }

    public static Writer writer(OutputStream output) {
        return new OutputStreamWriter(new BoundedOutput(output), StandardCharsets.UTF_8);
    }

    public static void start(Writer writer) throws IOException {
        writer.write("{\"format\":\"purl-address-book\",\"version\":1,\"records\":[");
    }

    public static void finish(Writer writer) throws IOException { writer.write("]}\n"); }

    public enum ExportReason { FIELD_BYTES, MALFORMED_UNICODE, ROW_COUNT, DOCUMENT_BYTES }
    public enum Field { URL, NAME, TOPIC, DESCRIPTION }

    /** Only codec refusals. Underlying stream exceptions propagate unchanged. */
    public static final class ExportFailure extends IOException {
        public final ExportReason reason;
        public final Field field; // null for whole-document limits
        public final int ordinal; // one-based in export order, zero when unavailable

        private ExportFailure(ExportReason reason, Field field, int ordinal) {
            super("Bookmark export refused: " + reason);
            this.reason = reason;
            this.field = field;
            this.ordinal = ordinal;
        }
    }

    public static void checkExportCount(int count) throws ExportFailure {
        if (count > MAX_ROWS) throw new ExportFailure(ExportReason.ROW_COUNT, null, 0);
    }

    public static void writeRecord(Writer writer, BookmarkTransferRecord record, int ordinal)
            throws IOException {
        if (ordinal < 1) throw new IllegalArgumentException("Expected one-based ordinal");
        checkExportCount(ordinal);
        writeRecord(writer, record, ordinal > 1, ordinal);
    }

    public static void writeRecord(Writer writer, BookmarkTransferRecord record, boolean comma)
            throws IOException {
        writeRecord(writer, record, comma, comma ? 0 : 1);
    }

    private static void writeRecord(Writer writer, BookmarkTransferRecord record, boolean comma,
                                    int ordinal) throws IOException {
        checkExportField(record.url, MAX_URL, Field.URL, ordinal);
        checkExportField(record.name, MAX_NAME, Field.NAME, ordinal);
        checkExportField(record.topic, MAX_TOPIC, Field.TOPIC, ordinal);
        checkExportField(record.description, MAX_DESCRIPTION, Field.DESCRIPTION, ordinal);
        if (comma) writer.write(',');
        writer.write("{\"url\":"); string(writer, record.url);
        writer.write(",\"name\":"); string(writer, record.name);
        writer.write(",\"topic\":"); string(writer, record.topic);
        writer.write(",\"description\":"); string(writer, record.description);
        writer.write(",\"timestampMs\":"); writer.write(Long.toString(record.timestamp)); writer.write('}');
    }

    public static void checkString(String value, int bound) throws IOException {
        if (stringProblem(value, bound) != null) throw invalid();
    }

    /** Never let an oversized URL mask malformed text or another field refusal. */
    static boolean oversizedUrl(BookmarkTransferRecord record, int ordinal) throws ExportFailure {
        final var problem = stringProblem(record.url, MAX_URL);
        if (problem != ExportReason.FIELD_BYTES) return false; // Strict writer checks malformed text.
        checkExportField(record.name, MAX_NAME, Field.NAME, ordinal);
        checkExportField(record.topic, MAX_TOPIC, Field.TOPIC, ordinal);
        checkExportField(record.description, MAX_DESCRIPTION, Field.DESCRIPTION, ordinal);
        return true;
    }

    private static void checkExportField(String value, int bound, Field field, int ordinal)
            throws ExportFailure {
        final var problem = stringProblem(value, bound);
        if (problem != null) throw new ExportFailure(problem, field, ordinal);
    }

    private static ExportReason stringProblem(String value, int bound) {
        if (value == null) return null;
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i >= value.length() || !Character.isLowSurrogate(value.charAt(i)))
                    return ExportReason.MALFORMED_UNICODE;
            } else if (Character.isLowSurrogate(c)) return ExportReason.MALFORMED_UNICODE;
        }
        return value.length() > bound || value.getBytes(StandardCharsets.UTF_8).length > bound
                ? ExportReason.FIELD_BYTES : null;
    }

    private static void string(Writer writer, String value) throws IOException {
        if (value == null) { writer.write("null"); return; }
        writer.write('"');
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            switch (c) {
                case '"': writer.write("\\\""); break;
                case '\\': writer.write("\\\\"); break;
                case '\b': writer.write("\\b"); break;
                case '\f': writer.write("\\f"); break;
                case '\n': writer.write("\\n"); break;
                case '\r': writer.write("\\r"); break;
                case '\t': writer.write("\\t"); break;
                default:
                    if (c < 32) writer.write(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
                    else writer.write(c);
            }
        }
        writer.write('"');
    }

    private static IOException invalid() { return new IOException("Unsupported bookmark transfer"); }

    private static final class BoundedInput extends FilterInputStream {
        long count;
        BoundedInput(InputStream input) { super(input); }
        @Override public int read() throws IOException {
            final int value = in.read(); if (value != -1 && ++count > MAX_BYTES) throw invalid(); return value;
        }
        @Override public int read(byte[] bytes, int start, int length) throws IOException {
            final int got = in.read(bytes, start, length);
            if (got > 0 && (count += got) > MAX_BYTES) throw invalid(); return got;
        }
    }
    private static final class BoundedOutput extends FilterOutputStream {
        long count;
        BoundedOutput(OutputStream output) { super(output); }
        @Override public void write(int value) throws IOException {
            if (++count > MAX_BYTES) throw new ExportFailure(ExportReason.DOCUMENT_BYTES, null, 0);
            out.write(value);
        }
        @Override public void write(byte[] bytes, int start, int length) throws IOException {
            if ((count += length) > MAX_BYTES) throw new ExportFailure(ExportReason.DOCUMENT_BYTES, null, 0);
            out.write(bytes, start, length);
        }
    }

    private static final class NumberToken {
        final String value;
        NumberToken(String value) { this.value = value; }
    }

    private static final class Parser {
        final Reader reader;
        int next = -2, ignoredBytes, ignoredFields, keySyntaxBytes;
        Parser(Reader reader) { this.reader = reader; }
        int peek() throws IOException { if (next == -2) next = reader.read(); return next; }
        int take() throws IOException { final int c = peek(); next = -2; return c; }
        void whitespace() throws IOException { whitespace(false); }
        int whitespace(boolean skip) throws IOException {
            int count = 0;
            while (peek() == ' ' || peek() == '\r' || peek() == '\n' || peek() == '\t') {
                take(); count++; if (skip) ignored(1);
            }
            return count;
        }
        void expect(int c) throws IOException { expect(c, false); }
        void expect(int c, boolean skip) throws IOException {
            whitespace(skip); if (take() != c) throw invalid(); if (skip) ignored(1);
        }
        boolean end(int c) throws IOException { return end(c, false); }
        boolean end(int c, boolean skip) throws IOException {
            whitespace(skip);
            if (peek() == c) { take(); if (skip) ignored(1); return true; }
            return false;
        }
        void depth(int value) throws IOException { if (value > MAX_DEPTH) throw invalid(); }
        void ignored(String token) throws IOException {
            ignored(token.getBytes(StandardCharsets.UTF_8).length);
        }
        void ignored(int bytes) throws IOException {
            if (bytes > MAX_IGNORED - ignoredBytes) throw invalid();
            ignoredBytes += bytes;
        }
        String key(Set<String> keys, boolean skip) throws IOException {
            final int before = whitespace(skip); final String key = text(MAX_KEY);
            if (!keys.add(key) || keys.size() > MAX_MEMBERS) throw invalid();
            if (skip) { ignored(key); ignored(2); }
            final int after = whitespace(skip);
            expect(':', skip);
            // An unknown member in a known envelope/record is identified only after its key.
            keySyntaxBytes = before + after + 3 + (keys.size() > 1 ? 1 : 0);
            return key;
        }
        Document document() throws IOException {
            expect('{'); final var keys = new HashSet<String>();
            String format = null; String version = null; List<BookmarkTransferRecord> rows = null;
            if (!end('}')) do {
                final var key = key(keys, false);
                if (key.equals("records")) rows = records();
                else if (key.equals("format")) {
                    final var value = value(2, false, MAX_DESCRIPTION);
                    if (value instanceof String) format = (String) value;
                } else if (key.equals("version")) {
                    final var value = value(2, false, MAX_DESCRIPTION);
                    if (value instanceof NumberToken) version = ((NumberToken) value).value;
                } else { ignoredFields++; ignored(key); ignored(keySyntaxBytes); value(2, true, MAX_DESCRIPTION); }
                if (end('}')) break;
                expect(','); if (end('}')) throw invalid();
            } while (true);
            whitespace(); if (peek() != -1 || !"purl-address-book".equals(format)
                    || !"1".equals(version) || rows == null) throw invalid();
            return new Document(rows, ignoredFields);
        }
        List<BookmarkTransferRecord> records() throws IOException {
            expect('['); final var rows = new ArrayList<BookmarkTransferRecord>();
            if (!end(']')) do {
                if (rows.size() == MAX_ROWS) throw invalid();
                whitespace(); rows.add(peek() == '{' ? record() : invalidRow());
                if (end(']')) break;
                expect(','); if (end(']')) throw invalid();
            } while (true);
            return rows;
        }
        BookmarkTransferRecord invalidRow() throws IOException {
            value(3, false, MAX_DESCRIPTION);
            return new BookmarkTransferRecord(null, null, null, null, 0, false);
        }
        BookmarkTransferRecord record() throws IOException {
            expect('{'); final var keys = new HashSet<String>();
            Object url = OTHER, name = OTHER, topic = null, description = null, timestamp = OTHER;
            if (!end('}')) do {
                final var key = key(keys, false);
                switch (key) {
                    case "url": url = value(4, false, MAX_URL); break;
                    case "name": name = value(4, false, MAX_NAME); break;
                    case "topic": topic = value(4, false, MAX_TOPIC); break;
                    case "description": description = value(4, false, MAX_DESCRIPTION); break;
                    case "timestampMs": timestamp = value(4, false, MAX_DESCRIPTION); break;
                    default: ignoredFields++; ignored(key); ignored(keySyntaxBytes); value(4, true, MAX_DESCRIPTION);
                }
                if (end('}')) break;
                expect(','); if (end('}')) throw invalid();
            } while (true);
            long milliseconds = 0; boolean integer = false;
            if (timestamp instanceof NumberToken) {
                final var token = ((NumberToken) timestamp).value;
                if (token.length() <= 20 && token.matches("-?(0|[1-9][0-9]*)")) {
                    try { milliseconds = Long.parseLong(token); integer = true; }
                    catch (NumberFormatException invalid) { /* Excluded row, not a rounded number. */ }
                }
            }
            final boolean types = url instanceof String && name instanceof String
                    && (topic == null || topic instanceof String)
                    && (description == null || description instanceof String) && integer;
            return new BookmarkTransferRecord(asString(url), asString(name), asString(topic),
                    asString(description), milliseconds, types);
        }
        String asString(Object value) { return value instanceof String ? (String) value : null; }
        Object value(int nesting, boolean skip, int stringBound) throws IOException {
            whitespace(skip); final int c = peek();
            if (c == '"') {
                final var token = text(stringBound); if (skip) { ignored(token); ignored(2); } return token;
            }
            if (c == '{') {
                depth(nesting); take(); if (skip) ignored(1); final var keys = new HashSet<String>();
                if (!end('}', skip)) do {
                    key(keys, skip); value(nesting + 1, skip, MAX_DESCRIPTION);
                    if (end('}', skip)) break;
                    expect(',', skip); if (end('}', skip)) throw invalid();
                } while (true);
                return OTHER;
            }
            if (c == '[') {
                depth(nesting); take(); if (skip) ignored(1);
                if (!end(']', skip)) do {
                    value(nesting + 1, skip, MAX_DESCRIPTION);
                    if (end(']', skip)) break;
                    expect(',', skip); if (end(']', skip)) throw invalid();
                } while (true);
                return OTHER;
            }
            if (c == 'n') { literal("null", skip); return null; }
            if (c == 't') { literal("true", skip); return OTHER; }
            if (c == 'f') { literal("false", skip); return OTHER; }
            final var token = new StringBuilder();
            while (peek() != -1 && "-+0123456789.eE".indexOf(peek()) >= 0) {
                token.append((char) take()); if (token.length() > MAX_NUMBER) throw invalid();
            }
            final var number = token.toString();
            if (!number.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) throw invalid();
            if (skip) ignored(number); return new NumberToken(number);
        }
        void literal(String literal, boolean skip) throws IOException {
            for (int i = 0; i < literal.length(); i++) if (take() != literal.charAt(i)) throw invalid();
            if (skip) ignored(literal.length());
        }
        String text(int bound) throws IOException {
            if (take() != '"') throw invalid(); final var text = new StringBuilder();
            while (true) {
                int c = take(); if (c == '"') break;
                if (c < 32) throw invalid();
                if (c == '\\') {
                    c = take();
                    switch (c) {
                        case '"': case '\\': case '/': break;
                        case 'b': c = '\b'; break; case 'f': c = '\f'; break;
                        case 'n': c = '\n'; break; case 'r': c = '\r'; break;
                        case 't': c = '\t'; break;
                        case 'u':
                            c = 0;
                            for (int i = 0; i < 4; i++) {
                                final int character = take();
                                final int digit = character >= '0' && character <= '9' ? character - '0'
                                        : character >= 'a' && character <= 'f' ? character - 'a' + 10
                                        : character >= 'A' && character <= 'F' ? character - 'A' + 10 : -1;
                                if (digit < 0) throw invalid(); c = c * 16 + digit;
                            }
                            break;
                        default: throw invalid();
                    }
                }
                text.append((char) c);
                // UTF-16 length cannot exceed the permitted UTF-8 byte count for scalar strings.
                if (text.length() > bound) throw invalid();
            }
            final var result = text.toString(); checkString(result, bound); return result;
        }
    }
    private BookmarkTransferCodec() { }
}
