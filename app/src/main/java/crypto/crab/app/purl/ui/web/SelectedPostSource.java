package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import okhttp3.HttpUrl;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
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

    /** Exact MIME/data decoded bytes. Declared raster type is not pixel/animation admission. */
    static final class Part {
        private final int ordinal;
        private final String mimeType;
        private final byte[] bytes;private boolean closed;
        private Part(int ordinal, String mimeType, byte[] bytes) {
            this.ordinal = ordinal; this.mimeType = mimeType; this.bytes = bytes.clone();
        }
        int ordinal() { return ordinal; }
        String mimeType() { return mimeType; }
        synchronized byte[] bytes() {if(closed)throw new IllegalStateException("Saved part retired");return bytes.clone();}
        private synchronized void close(){closed=true;java.util.Arrays.fill(bytes,(byte)0);}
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
        private final List<Entry> entries;private boolean closed;
        private Quarantine(byte[] original, ArchiveDocument.Format format, List<Part> parts, List<Entry> entries) {
            this.original = original; this.format = format;
            this.parts = Collections.unmodifiableList(new ArrayList<>(parts));
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        }
        private void current(){if(closed)throw new IllegalStateException("Saved extraction retired");}
        synchronized byte[] original() {current();return original.clone();}
        synchronized ArchiveDocument.Format format() {current();return format;}
        synchronized List<Part> parts() {current();return parts;}
        synchronized List<Entry> entries() {current();return entries;}
        synchronized long retainedByteBudget(){
            current();long bytes=4L*1024*1024+original.length;
            for(final var part:parts)bytes+=part.bytes.length;
            for(final var entry:entries)if(entry.text!=null)bytes+=4L*entry.text.length();
            return bytes;
        }
        @Override public synchronized void close(){
            if(closed)return;closed=true;java.util.Arrays.fill(original,(byte)0);
            for(final var part:parts)part.close();
        }
    }

    /** Caller must supply owned immutable-generation bytes and later retain/retire worker authority. */
    static Quarantine read(byte[] input, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (input == null || input.length > ArchiveDocument.INPUT_LIMIT) throw invalid("Input byte limit");
        final var original = input.clone();
        final var source = ArchiveDocument.source(original, cancelled);
        final org.jsoup.nodes.Document document;
        try { document = ArchiveDocument.parseHtml(source.root.html, source.root.charset, cancelled); }
        catch (IllegalArgumentException unsupported) { throw invalid("Unsupported source charset or structure"); }
        // Conservatively retain B-4's known ambiguity refusal, rather than infer scripts-off noscript semantics.
        if (document.selectFirst("noscript") != null) throw invalid("Unverified noscript interpretation");
        boolean legacy = document.charset().name().equalsIgnoreCase("windows-1252");
        HttpUrl base = source.location;
        int bases = 0;
        for (Element element : document.select("base[href]")) {
            check(cancelled);
            if (!eligible(element, true)) continue;
            if (++bases > 1) throw invalid("Ambiguous saved base");
            // Reuse B-4 destination admission, including refusal of legacy non-ASCII query ambiguity.
            base = ArchiveDocument.destination(element.attr("href"), source.location, legacy);
        }
        final var parts = new ArrayList<Part>();
        final var ids = new HashMap<String, Part>();
        final var locations = new HashMap<String, Part>();
        for (int i = 0; i < source.parts.size(); i++) {
            check(cancelled);
            final var raw = source.parts.get(i);
            // Every retained part now supplies identity; legacy base authority is unsupported.
            if (raw.headers.containsKey("content-base")) throw invalid("Unsupported saved part base");
            final var part = new Part(i, raw.mimeType, raw.decoded);
            parts.add(part);
            final String id = raw.headers.get("content-id");
            if (id != null) {
                if (id.length() < 3 || !id.startsWith("<") || !id.endsWith(">")) throw invalid("Unsupported content ID");
                final String key = id.substring(1, id.length() - 1);
                if (!identifier(key) || ids.put(key, part) != null) throw invalid("Ambiguous content ID");
            }
            final String location = raw.headers.get("content-location");
            if (location != null) {
                // MIME relative locations use the saved root location, never a live/cache/provider origin.
                final HttpUrl resolved = ArchiveDocument.destination(location, source.location, legacy);
                if (resolved != null && locations.put(resolved.toString(), part) != null)
                    throw invalid("Ambiguous saved location");
            }
        }
        final var entries = new ArrayList<Entry>();
        final var nodes = new ArrayDeque<Node>();
        nodes.push(document);
        long textBytes = 0;
        long decodedBytes = 0;
        for (Part part : parts) decodedBytes += part.bytes.length;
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
                            decodedBytes += part.bytes.length;
                            if (decodedBytes > ArchiveDocument.INPUT_LIMIT) throw invalid("Decoded part byte budget");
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
                    if (part != null && part.bytes.length > RASTER_BYTE_LIMIT) throw invalid("Source raster byte limit");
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
                    if (textBytes > TEXT_LIMIT) throw invalid("Candidate text byte limit");
                    add(entries, new Entry(normalized.getText(), normalized.isChanged(), null, null));
                }
            }
            for (int i = node.childNodeSize() - 1; i >= 0; i--) nodes.push(node.childNode(i));
        }
        check(cancelled);
        return new Quarantine(original, source.format, parts, entries);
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
        if (length > ((RASTER_BYTE_LIMIT + 2L) / 3) * 4) throw invalid("Inline raster byte limit");
        check(cancelled);
        final byte[] bytes;
        try { bytes = Base64.getDecoder().decode(src.substring(comma + 1)); }
        catch (IllegalArgumentException malformed) { throw invalid("Malformed inline image"); }
        if (bytes.length == 0 || bytes.length > RASTER_BYTE_LIMIT) throw invalid("Inline raster byte limit");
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
        if (entries.size() >= ENTRY_LIMIT) throw invalid("Candidate count limit");
        entries.add(entry);
    }
    private static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
    }
    private static IOException invalid(String message) { return new IOException(message); }
    private SelectedPostSource() { }
}
