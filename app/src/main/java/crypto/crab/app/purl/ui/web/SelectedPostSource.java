package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import okhttp3.HttpUrl;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Uncalled quarantine-only source preparation. Structural results are not candidates
 * authorized for UI publication, scan receipts, static-raster validity or decoder authority.
 * No file/provider, network, script, WebView or platform raster API is used.
 */
final class SelectedPostSource {
    static final int TEXT_LIMIT = 512 * 1024, ENTRY_LIMIT = 512;
    static final int RASTER_BYTE_LIMIT = 4 * 1024 * 1024;
    private static final Set<String> EXCLUDED = Set.of("head", "script", "style", "template", "noscript");
    private static final Set<String> MEDIA = Set.of("video", "audio", "object", "embed", "iframe");

    enum Omission { MISSING, UNSUPPORTED }

    /** Distinguishes source-content refusal from storage/index integrity failures. */
    static final class SourceFormatException extends IOException {
        SourceFormatException(String message) { super(message); }
    }

    @FunctionalInterface
    interface ByteSink {
        void write(byte[] bytes, int offset, int count) throws IOException;
    }

    /** Exact MIME/data decoded bytes or bounded on-demand offset into the owned resource file. */
    static final class Part {
        private final int ordinal;
        private final String mimeType;
        private final byte[] bytes;
        private final int offset, length, width, height;
        private boolean closed;
        private Part(int ordinal, String mimeType, byte[] bytes) {
            this.ordinal = ordinal; this.mimeType = mimeType; this.bytes = bytes.clone();
            this.offset = -1; this.length = this.bytes.length; this.width = -1; this.height = -1;
        }
        private Part(int ordinal, String mimeType, int offset, int length, int width, int height) {
            this.ordinal = ordinal; this.mimeType = mimeType; this.bytes = null;
            this.offset = offset; this.length = length; this.width = width; this.height = height;
        }
        int ordinal() { return ordinal; }
        String mimeType() { return mimeType; }
        int offset() { return offset; }
        int length() { return length; }
        int width() { return width; }
        int height() { return height; }
        boolean stored() { return bytes == null && offset >= 0; }
        boolean inMemory() { return bytes != null; }
        synchronized byte[] bytes() {
            if (closed) throw new IllegalStateException("Saved part retired");
            if (bytes == null) throw new IllegalStateException("Saved part is streamed on demand");
            return bytes.clone();
        }
        private synchronized int copyChunk(int offset, byte[] dest, int max) {
            if (closed) throw new IllegalStateException("Saved part retired");
            if (bytes == null) throw new IllegalStateException("Saved part is streamed on demand");
            if (offset < 0 || offset > bytes.length) throw new IndexOutOfBoundsException();
            final int count = Math.min(max, bytes.length - offset);
            System.arraycopy(bytes, offset, dest, 0, count);
            return count;
        }
        private synchronized void close() { closed = true; if (bytes != null) Arrays.fill(bytes, (byte) 0); }
    }

    /** Ordered text or image/media occurrence; never preselected or published by this class. */
    static final class Entry {
        private final String text;
        private final Part part;
        private final Omission omission;
        private final boolean normalized;
        private Entry(String text, boolean normalized, Part part, Omission omission) {
            this.text = text; this.normalized = normalized; this.part = part; this.omission = omission;
        }
        String text() { return text; }
        boolean normalized() { return normalized; }
        Part part() { return part; }
        Omission omission() { return omission; }
    }

    /** Carries original and decoded sets separately; no policy infers scan coverage from either. */
    static final class Quarantine implements AutoCloseable {
        private final byte[] original;
        private final ArchiveDocument.Format format;
        private final List<Part> parts;
        private final List<Entry> entries;
        private final int storedBytes;
        private byte[][] hashes;
        private RawSavedPage.Frames frames;
        private final BooleanSupplier alive;
        private boolean closed;
        private Quarantine(byte[] original, ArchiveDocument.Format format, List<Part> parts, List<Entry> entries) {
            this(original, format, parts, entries, 0, null, null, () -> true);
        }
        private Quarantine(byte[] original, ArchiveDocument.Format format, List<Part> parts, List<Entry> entries,
                           int storedBytes, byte[][] hashes, RawSavedPage.Frames frames, BooleanSupplier alive) {
            this.original = original; this.format = format;
            this.parts = Collections.unmodifiableList(new ArrayList<>(parts));
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
            this.storedBytes = storedBytes; this.hashes = hashes; this.frames = frames;
            this.alive = alive == null ? () -> true : alive;
        }
        private void current() { if (closed) throw new IllegalStateException("Saved extraction retired"); }
        synchronized byte[] original() {
            current();
            if (original == null) throw new IllegalStateException("Streamed extraction has no whole-archive copy");
            return original.clone();
        }
        synchronized ArchiveDocument.Format format() { current(); return format; }
        synchronized List<Part> parts() { current(); return parts; }
        synchronized List<Entry> entries() { current(); return entries; }
        synchronized long retainedByteBudget() {
            current();
            if (original != null) {
                long bytes = 4L * 1024 * 1024 + original.length;
                for (final var part : parts) if (part.bytes != null) bytes += part.bytes.length;
                for (final var entry : entries) if (entry.text != null) bytes += 4L * entry.text.length();
                return bytes;
            }
            long bytes = 512L * 1024 + (hashes == null ? 0L : hashes.length * 32L);
            for (final var part : parts) if (part.bytes != null) bytes += part.bytes.length;
            for (final var entry : entries) if (entry.text != null) bytes += 4L * entry.text.length();
            return bytes;
        }
        /** Streams one exact part into sink in authenticated <=32 KiB chunks without retaining unselected bodies. */
        void copyPart(Part part, ByteSink sink, BooleanSupplier cancelled) throws IOException {
            if (part == null || sink == null) throw new IllegalArgumentException("Missing saved part or sink");
            check(cancelled);
            final boolean inMemory;
            final RawSavedPage.Frames frameReader;
            final byte[][] expectedHashes;
            final int totalStored;
            synchronized (this) {
                current();
                if (!parts.contains(part)) throw new IllegalArgumentException("Unknown saved part");
                if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                if (part.inMemory()) {
                    if (part.length < 0 || part.length > RASTER_BYTE_LIMIT)
                        throw new ArchiveDocument.Limit("Source raster byte limit");
                    inMemory = true;
                    frameReader = null; expectedHashes = null; totalStored = 0;
                } else {
                    if (!part.stored() || frames == null || hashes == null
                            || part.length < 1 || part.length > RASTER_BYTE_LIMIT
                            || part.offset < 0 || part.offset > storedBytes - part.length)
                        throw new IOException("Saved part unavailable");
                    inMemory = false;
                    frameReader = frames; expectedHashes = hashes; totalStored = storedBytes;
                }
            }
            if (inMemory) {
                final byte[] chunk = new byte[Math.min(ArchiveDocument.CHUNK_BYTES, Math.max(1, part.length))];
                try {
                    for (int at = 0; at < part.length;) {
                        check(cancelled);
                        final int count;
                        synchronized (this) {
                            current();
                            if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                            count = part.copyChunk(at, chunk, chunk.length);
                        }
                        if (count <= 0) throw new IOException("Truncated saved part");
                        check(cancelled);
                        sink.write(chunk, 0, count);
                        Arrays.fill(chunk, 0, count, (byte) 0);
                        at += count;
                    }
                    check(cancelled);
                    synchronized (this) {
                        current();
                        if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                    }
                    return;
                } finally { Arrays.fill(chunk, (byte) 0); }
            }
            int copied = 0;
            while (copied < part.length) {
                check(cancelled);
                int position = part.offset + copied;
                int number = position / ArchiveDocument.CHUNK_BYTES;
                int start = position % ArchiveDocument.CHUNK_BYTES;
                int expectedLen = Math.min(ArchiveDocument.CHUNK_BYTES, totalStored - number * ArchiveDocument.CHUNK_BYTES);
                final byte[] expectedHash;
                synchronized (this) {
                    current();
                    if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                    if (hashes != expectedHashes || number >= expectedHashes.length) throw new IOException("Saved frame bounds");
                    expectedHash = expectedHashes[number].clone();
                }
                byte[] frame = frameReader.read(number);
                if (frame == null) throw new IOException("Missing saved frame");
                try {
                    if (frame.length != expectedLen || !MessageDigest.isEqual(ArchiveWalk.sha256().digest(frame), expectedHash))
                        throw new IOException("Saved frame changed");
                    check(cancelled);
                    synchronized (this) {
                        current();
                        if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                    }
                    int count = Math.min(part.length - copied, frame.length - start);
                    sink.write(frame, start, count);
                    copied += count;
                } finally { Arrays.fill(frame, (byte) 0); }
            }
            check(cancelled);
            synchronized (this) {
                current();
                if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
            }
        }
        byte[] readPartBytes(Part part, BooleanSupplier cancelled) throws IOException {
            if (part == null) throw new IllegalArgumentException("Missing saved part");
            if (part.length < 0 || part.length > RASTER_BYTE_LIMIT) throw new ArchiveDocument.Limit("Source raster byte limit");
            check(cancelled);
            if (part.inMemory()) {
                final byte[] copy;
                synchronized (this) {
                    current();
                    if (!parts.contains(part)) throw new IllegalArgumentException("Unknown saved part");
                    if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                    copy = part.bytes();
                }
                try {
                    check(cancelled);
                    synchronized (this) {
                        current();
                        if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
                    }
                    return copy;
                } catch (IOException | RuntimeException | Error failure) {
                    Arrays.fill(copy, (byte) 0);
                    throw failure;
                }
            }
            final byte[] result = new byte[part.length];
            final int[] at = new int[1];
            try {
                copyPart(part, (bytes, off, count) -> {
                    if (count > result.length - at[0]) throw new IOException("Saved part length changed");
                    System.arraycopy(bytes, off, result, at[0], count);
                    at[0] += count;
                }, cancelled);
                if (at[0] != result.length) throw new IOException("Truncated saved part");
                return result;
            } catch (IOException | RuntimeException | Error failure) {
                Arrays.fill(result, (byte) 0);
                throw failure;
            }
        }
        @Override public synchronized void close() {
            if (closed) return;
            closed = true;
            if (original != null) Arrays.fill(original, (byte) 0);
            if (hashes != null) {
                for (final var hash : hashes) Arrays.fill(hash, (byte) 0);
                hashes = null;
            }
            frames = null;
            for (final var part : parts) part.close();
        }
    }

    /** Caller must supply owned immutable-generation bytes and later retain/retire worker authority. */
    static Quarantine read(byte[] input, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (input == null || input.length > ArchiveDocument.INPUT_LIMIT) throw invalid("Input byte limit");
        final var original = input.clone();
        final var source = ArchiveDocument.source(original, cancelled);
        final var parts = new ArrayList<Part>();
        final var ids = new HashMap<String, Part>();
        final var locations = new HashMap<String, Part>();
        final org.jsoup.nodes.Document document = parseRoot(source.root.html, source.root.charset, cancelled);
        final boolean legacy = document.charset().name().equalsIgnoreCase("windows-1252");
        final HttpUrl base = resolveBase(document, source.location, legacy, cancelled);
        long decodedBytes = 0;
        for (int i = 0; i < source.parts.size(); i++) {
            check(cancelled);
            final var raw = source.parts.get(i);
            // Every retained part now supplies identity; legacy base authority is unsupported.
            if (raw.headers.containsKey("content-base")) throw invalid("Unsupported saved part base");
            final var part = new Part(i, raw.mimeType, raw.decoded);
            parts.add(part);
            decodedBytes += part.length;
            registerIdentity(part, raw.headers.get("content-id"), raw.headers.get("content-location"),
                    source.location, legacy, ids, locations);
        }
        final var entries = extractEntries(document, base, legacy, parts, ids, locations,
                decodedBytes, ArchiveDocument.INPUT_LIMIT, cancelled);
        check(cancelled);
        return new Quarantine(original, source.format, parts, entries);
    }

    /** Restores bounded selection candidates from a storage-verified index without retaining whole archives or unselected bodies. */
    static Quarantine restore(byte[] index, long expectedLength, byte[] expectedDigest, int decodedLimit,
                              RawSavedPage.Frames frames, BooleanSupplier alive, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (index == null || expectedDigest == null || expectedDigest.length != 32
                || expectedLength < 1 || expectedLength > decodedLimit || frames == null || alive == null)
            throw new IOException("Selection index bounds");
        if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
        final var in = new DataInputStream(new ByteArrayInputStream(index));
        final byte[] digest = new byte[32];
        in.readFully(digest);
        final int length = in.readInt(), formatOrdinal = in.readUnsignedByte();
        if (!MessageDigest.isEqual(digest, expectedDigest) || length != expectedLength
                || formatOrdinal >= ArchiveDocument.Format.values().length)
            throw new IOException("Selection index identity");
        final var format = ArchiveDocument.Format.values()[formatOrdinal];
        final String rootLocation = readString(in);
        final String rootCharset = readString(in);
        final String rootId = readString(in);
        final int htmlLen = in.readInt();
        if (htmlLen < 0 || htmlLen > ArchiveDocument.HTML_LIMIT || htmlLen > in.available())
            throw new IOException("Selection root bounds");
        final byte[] html = new byte[htmlLen];
        try {
            in.readFully(html);
            final int storedBytes = in.readInt(), count = in.readInt();
            if (storedBytes < 0 || storedBytes > length - htmlLen || count < 0 || count >= ArchiveDocument.PART_LIMIT)
                throw new IOException("Selection part bounds");
            if (format == ArchiveDocument.Format.HTML && (count != 0 || storedBytes != 0))
                throw new IOException("Standalone HTML selection bounds");
            final var parts = new ArrayList<Part>(count + 1);
            final var partIds = new ArrayList<String>(count + 1);
            final var partLocations = new ArrayList<String>(count + 1);
            parts.add(new Part(0, "text/html", -1, htmlLen, 0, 0));
            partIds.add(rootId);
            partLocations.add(rootLocation);
            int position = 0;
            long decodedBytes = htmlLen;
            for (int i = 0; i < count; i++) {
                check(cancelled);
                final String mime = readString(in);
                readString(in); // charset unused for selection
                final String location = readString(in);
                final String id = readString(in);
                final int offset = in.readInt(), partLen = in.readInt(), width = in.readInt(), height = in.readInt();
                if (mime == null || partLen < 0 || offset < -1) throw new IOException("Selection part shape");
                if (offset >= 0) {
                    if (!raster(mime) || partLen < 1 || partLen > RASTER_BYTE_LIMIT
                            || offset != position || partLen > storedBytes - position
                            || width < 1 || height < 1 || width > SelectedPostCodec.MAX_DIMENSION
                            || height > SelectedPostCodec.MAX_DIMENSION
                            || (long) width * height > SelectedPostCodec.MAX_IMAGE_PIXELS)
                        throw new IOException("Selection raster range");
                    position += partLen;
                } else if (width != 0 || height != 0) {
                    throw new IOException("Unspooled selection part dimensions");
                }
                decodedBytes += partLen;
                if (decodedBytes > length) throw new IOException("Selection decoded bounds");
                parts.add(new Part(i + 1, mime, offset, partLen, width, height));
                partIds.add(id);
                partLocations.add(location);
            }
            final byte[][] hashes = new byte[(storedBytes + ArchiveDocument.CHUNK_BYTES - 1) / ArchiveDocument.CHUNK_BYTES][32];
            for (final byte[] hash : hashes) in.readFully(hash);
            if (in.available() != 0 || position != storedBytes) throw new IOException("Selection index tail");

            final org.jsoup.nodes.Document document = parseRoot(html, rootCharset, cancelled);
            final boolean legacy = document.charset().name().equalsIgnoreCase("windows-1252");
            final HttpUrl rootUrl = ArchiveDocument.destination(rootLocation, null);
            final HttpUrl base = resolveBase(document, rootUrl, legacy, cancelled);
            final var ids = new HashMap<String, Part>();
            final var locations = new HashMap<String, Part>();
            for (int i = 0; i < parts.size(); i++) {
                check(cancelled);
                registerIdentity(parts.get(i), partIds.get(i), partLocations.get(i), rootUrl, legacy, ids, locations);
            }
            final var entries = extractEntries(document, base, legacy, parts, ids, locations,
                    decodedBytes, decodedLimit, cancelled);
            check(cancelled);
            if (!alive.getAsBoolean()) throw new IOException("Saved source owner unavailable");
            return new Quarantine(null, format, parts, entries, storedBytes, hashes, frames, alive);
        } finally {
            Arrays.fill(html, (byte) 0);
        }
    }

    private static String readString(DataInputStream input) throws IOException {
        int n = input.readInt();
        if (n == -1) return null;
        if (n < 0 || n > 512 * 1024 || n > input.available()) throw new IOException("Selection string bounds");
        byte[] bytes = new byte[n];
        input.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static org.jsoup.nodes.Document parseRoot(byte[] html, String charset, BooleanSupplier cancelled) throws IOException {
        final org.jsoup.nodes.Document document;
        try { document = ArchiveDocument.parseHtml(html, charset, cancelled); }
        catch (ArchiveDocument.Limit limit) { throw limit; }
        catch (InterruptedIOException cancellation) { throw cancellation; }
        catch (IllegalArgumentException | IOException unsupported) { throw invalid("Unsupported source charset or structure"); }
        // Conservatively retain B-4's known ambiguity refusal, rather than infer scripts-off noscript semantics.
        if (document.selectFirst("noscript") != null) throw invalid("Unverified noscript interpretation");
        return document;
    }

    private static HttpUrl resolveBase(org.jsoup.nodes.Document document, HttpUrl rootLocation,
                                       boolean legacy, BooleanSupplier cancelled) throws IOException {
        HttpUrl base = rootLocation;
        int bases = 0;
        for (Element element : document.select("base[href]")) {
            check(cancelled);
            if (!eligible(element, true)) continue;
            if (++bases > 1) throw invalid("Ambiguous saved base");
            // Reuse B-4 destination admission, including refusal of legacy non-ASCII query ambiguity.
            base = ArchiveDocument.destination(element.attr("href"), rootLocation, legacy);
        }
        return base;
    }

    private static void registerIdentity(Part part, String id, String location, HttpUrl rootLocation,
                                         boolean legacy, HashMap<String, Part> ids,
                                         HashMap<String, Part> locations) throws IOException {
        if (id != null) {
            if (id.length() < 3 || !id.startsWith("<") || !id.endsWith(">")) throw invalid("Unsupported content ID");
            final String key = id.substring(1, id.length() - 1);
            if (!identifier(key) || ids.put(key, part) != null) throw invalid("Ambiguous content ID");
        }
        if (location != null) {
            // MIME relative locations use the saved root location, never a live/cache/provider origin.
            final HttpUrl resolved = ArchiveDocument.destination(location, rootLocation, legacy);
            if (resolved != null && locations.put(resolved.toString(), part) != null)
                throw invalid("Ambiguous saved location");
        }
    }

    private static List<Entry> extractEntries(org.jsoup.nodes.Document document, HttpUrl base, boolean legacy,
                                              List<Part> parts, HashMap<String, Part> ids,
                                              HashMap<String, Part> locations, long decodedBytes,
                                              int decodedLimit, BooleanSupplier cancelled) throws IOException {
        final var entries = new ArrayList<Entry>();
        final var nodes = new ArrayDeque<Node>();
        nodes.push(document);
        long textBytes = 0;
        while (!nodes.isEmpty()) {
            check(cancelled);
            final Node node = nodes.pop();
            if (node instanceof Element) {
                final var element = (Element) node;
                if (!eligible(element, false)) continue;
                if (element.normalName().equals("img")) {
                    final String src = element.attr("src");
                    Part part = null;
                    Omission omission = Omission.MISSING;
                    if (src.startsWith("data:")) {
                        part = inline(src, parts.size(), cancelled);
                        if (part == null) omission = Omission.UNSUPPORTED;
                        else {
                            decodedBytes += part.length;
                            if (decodedBytes > decodedLimit) throw new ArchiveDocument.Limit("Decoded part byte budget");
                            parts.add(part);
                        }
                    } else if (src.startsWith("cid:")) {
                        final String key = src.substring(4);
                        if (identifier(key)) part = ids.get(key);
                        else omission = Omission.UNSUPPORTED;
                    } else {
                        final HttpUrl resolved = ArchiveDocument.destination(src, base, legacy);
                        if (resolved != null) part = locations.get(resolved.toString());
                        else if (!src.isEmpty()) omission = Omission.UNSUPPORTED;
                    }
                    if (part != null && !raster(part.mimeType)) { part = null; omission = Omission.UNSUPPORTED; }
                    if (part != null && part.length > RASTER_BYTE_LIMIT) throw new ArchiveDocument.Limit("Source raster byte limit");
                    if (part != null && !part.inMemory() && !part.stored()) { part = null; omission = Omission.UNSUPPORTED; }
                    add(entries, new Entry(null, false, part, part == null ? omission : null));
                } else if (MEDIA.contains(element.normalName())) {
                    add(entries, new Entry(null, false, null, Omission.UNSUPPORTED));
                    continue;
                }
            } else if (node instanceof TextNode) {
                final var whole = ((TextNode) node).getWholeText();
                final SelectedPostCodec.Normalization normalized;
                try { normalized = SelectedPostCodec.normalizeSenderText(whole); }
                catch (IllegalArgumentException malformed) { throw invalid("Unsupported source text"); }
                if (!normalized.getText().isBlank()) {
                    textBytes += normalized.getText().getBytes(StandardCharsets.UTF_8).length;
                    if (textBytes > TEXT_LIMIT) throw new ArchiveDocument.Limit(ArchiveDocument.Limit.Kind.TEXT, "Candidate text byte limit");
                    add(entries, new Entry(normalized.getText(), normalized.isChanged(), null, null));
                }
            }
            for (int i = node.childNodeSize() - 1; i >= 0; i--) nodes.push(node.childNode(i));
        }
        return entries;
    }

    private static boolean eligible(Element element, boolean allowHead) {
        for (Element current = element; current != null; current = current.parent()) {
            if (!Parser.NamespaceHtml.equals(current.tag().namespace())) return false;
            if (EXCLUDED.contains(current.normalName()) && !(allowHead && current.normalName().equals("head"))) return false;
        }
        return true;
    }

    private static Part inline(String src, int ordinal, BooleanSupplier cancelled) throws IOException {
        final int comma = src.indexOf(',');
        if (comma < 0 || comma > 64) return null;
        final String header = src.substring(5, comma);
        final String mime;
        if (header.equalsIgnoreCase("image/png;base64")) mime = "image/png";
        else if (header.equalsIgnoreCase("image/jpeg;base64")) mime = "image/jpeg";
        else return null;
        final int length = src.length() - comma - 1;
        if (length > ((RASTER_BYTE_LIMIT + 2L) / 3) * 4) throw new ArchiveDocument.Limit("Inline raster byte limit");
        check(cancelled);
        final byte[] bytes;
        try { bytes = Base64.getDecoder().decode(src.substring(comma + 1)); }
        catch (IllegalArgumentException malformed) { throw invalid("Malformed inline image"); }
        if (bytes.length == 0) throw invalid("Empty inline image");
        if (bytes.length > RASTER_BYTE_LIMIT) throw new ArchiveDocument.Limit("Inline raster byte limit");
        // Java accepts missing/noncanonical padding. Do not silently rewrite ambiguous data-image bytes.
        if (!Base64.getEncoder().encodeToString(bytes).equals(src.substring(comma + 1)))
            throw invalid("Noncanonical inline image");
        return new Part(ordinal, mime, bytes);
    }

    private static boolean identifier(String value) {
        if (value.isEmpty() || value.length() > ArchiveDocument.URL_LIMIT) return false;
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (c <= 32 || c >= 127 || c == '%' || c == '<' || c == '>' || c == '\\') return false;
        }
        return true;
    }
    private static boolean raster(String mime) { return "image/png".equals(mime) || "image/jpeg".equals(mime); }
    private static void add(List<Entry> entries, Entry entry) throws IOException {
        if (entries.size() >= ENTRY_LIMIT) throw new ArchiveDocument.Limit(ArchiveDocument.Limit.Kind.ITEMS, "Candidate count limit");
        entries.add(entry);
    }
    private static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
    }
    private static IOException invalid(String message) { return new SourceFormatException(message); }
    private SelectedPostSource() { }
}
