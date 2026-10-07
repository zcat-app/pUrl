package crypto.crab.app.purl.ui.web;

import org.apache.james.mime4j.MimeException;
import org.apache.james.mime4j.stream.*;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.parser.Parser;
import org.jsoup.Jsoup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import okhttp3.HttpUrl;

/** Bounded document acceptance and offline anchor indexing. Never performs network I/O. */
public final class ArchiveDocument {
    public static final int INPUT_LIMIT = 16 * 1024 * 1024, HTML_LIMIT = 2 * 1024 * 1024;
    public static final int PART_LIMIT = 256, LINK_LIMIT = 512, URL_LIMIT = 2048;

    public static final class Link {
        public final String label, url;
        Link(String label, String url) { this.label = label; this.url = url; }
    }
    public enum Format { HTML, MHT }
    public enum IndexState { READY, LIMITED, UNAVAILABLE, FAILED }
    public final Format format;
    public final Result index;
    private ArchiveDocument(Format format, Result index) { this.format = format; this.index = index; }

    public static final class Result {
        public final IndexState state;
        public final List<Link> links;
        public final int omitted, duplicates, parts, bytes;
        Result(List<Link> links, int omitted, int duplicates, int parts, int bytes) {
            this(IndexState.READY, links, omitted, duplicates, parts, bytes);
        }
        Result(IndexState state, List<Link> links, int omitted, int duplicates, int parts, int bytes) {
            this.state = state;
            this.links = Collections.unmodifiableList(new ArrayList<>(links));
            this.omitted = omitted; this.duplicates = duplicates; this.parts = parts; this.bytes = bytes;
        }
    }
    private static final class Part {
        final Map<String, String> headers = new HashMap<>();
        byte[] html;
        String charset;
    }

    // Caller owns the stream; copy gives parsing one immutable, bounded byte sequence.
    public static ArchiveDocument read(InputStream input, BooleanSupplier cancelled) throws IOException {
        byte[] bytes = read(input, INPUT_LIMIT, cancelled);
        if (isHtml(bytes)) {
            if (bytes.length > HTML_LIMIT) throw invalid("HTML byte limit");
            return new ArchiveDocument(Format.HTML, index(bytes, null, null, 1, bytes.length, cancelled));
        }
        return new ArchiveDocument(Format.MHT, readMime(bytes, cancelled));
    }

    private static Result readMime(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        var config = MimeConfig.custom().setStrictParsing(true).setMaxLineLen(4096)
                .setMaxHeaderLen(8192).setMaxHeaderCount(64).setMaxContentLen(INPUT_LIMIT)
                .setMaxTotalHeaderCount(2048).setMaxTotalHeaderLen(128 * 1024)
                .setMaxPartCount(PART_LIMIT + 1).setMaxNestingDepth(2).build();
        var mime = new MimeTokenStream(config);
        mime.parse(new ByteArrayInputStream(bytes));
        Part outer = new Part(), current = outer;
        List<Part> parts = new ArrayList<>();
        int multipart = 0, headerBytes = 0;
        boolean ended = false;
        try {
            for (EntityState state = mime.getState(); state != EntityState.T_END_OF_STREAM; state = mime.next()) {
                check(cancelled);
                switch (state) {
                    case T_START_MESSAGE:
                        if (current != outer) throw invalid("Nested message unsupported");
                        break;
                    case T_START_BODYPART:
                        if (multipart != 1 || parts.size() >= PART_LIMIT) throw invalid("Part limit or nesting");
                        current = new Part(); parts.add(current); break;
                    case T_FIELD:
                        Field field = mime.getField();
                        headerBytes += field.getName().length() + field.getBody().length();
                        if (headerBytes > 128 * 1024) throw invalid("Header budget");
                        String key = field.getName().toLowerCase(Locale.ROOT);
                        // These are authority-bearing singleton headers; tolerate repeated unrelated metadata.
                        if (key.equals("content-type") || key.equals("content-id")
                                || key.equals("content-location") || key.equals("content-transfer-encoding")
                                || key.equals("content-base")) {
                            if (current.headers.put(key, field.getBody().trim()) != null)
                                throw invalid("Duplicate metadata");
                        }
                        break;
                    case T_START_MULTIPART:
                        if (++multipart != 1 || current != outer
                                || !"multipart/related".equalsIgnoreCase(mime.getBodyDescriptor().getMimeType()))
                            throw invalid("Only flat multipart/related supported");
                        break;
                    case T_END_MULTIPART: multipart--; ended = true; break;
                    case T_BODY:
                        if (current == outer || multipart != 1) throw invalid("Missing related container");
                        var descriptor = mime.getBodyDescriptor();
                        parameters(current.headers.get("content-type"));
                        String encoding = descriptor.getTransferEncoding().toLowerCase(Locale.ROOT);
                        if (!Set.of("base64", "quoted-printable", "7bit", "8bit", "binary").contains(encoding))
                            throw invalid("Unknown transfer encoding");
                        if ("text/html".equalsIgnoreCase(descriptor.getMimeType())) {
                            current.html = read(mime.getDecodedInputStream(), HTML_LIMIT, cancelled);
                            current.charset = parameters(current.headers.get("content-type")).get("charset");
                        }
                        break;
                    default: break;
                }
            }
        } catch (MimeException | IllegalArgumentException e) { throw new IOException("Unsupported/malformed archive", e); }
        if (!ended || parts.isEmpty()) throw invalid("Incomplete archive");
        Map<String, String> params = parameters(outer.headers.get("content-type"));
        String start = params.get("start");
        String type = params.get("type");
        if (type != null && !type.equalsIgnoreCase("text/html")) throw invalid("Unsupported related root type");
        Set<String> ids = new HashSet<>();
        Part root = start == null ? parts.get(0) : null;
        for (Part part : parts) {
            String id = part.headers.get("content-id");
            if (id != null && !ids.add(id)) throw invalid("Duplicate content ID");
            if (start != null && start.equals(id)) root = part;
        }
        if (root == null || root != parts.get(0) || root.html == null)
            throw invalid("The declared root must be the first HTML part");
        Set<String> locations = new HashSet<>();
        for (Part part : parts) {
            String location = part.headers.get("content-location");
            if (location != null && !locations.add(location)) throw invalid("Duplicate content location");
        }
        if (root.headers.containsKey("content-base") || outer.headers.containsKey("content-base"))
            throw invalid("Legacy base unsupported");
        HttpUrl location = destination(root.headers.get("content-location"), null);
        return index(root.html, root.charset, location, parts.size(), bytes.length, cancelled);
    }

    private static boolean isHtml(byte[] bytes) {
        // Acceptance is based on document bytes, never provider names or MIME claims.
        String prefix = new String(bytes, 0, Math.min(bytes.length, 4096), java.nio.charset.StandardCharsets.UTF_8);
        if (prefix.startsWith("\uFEFF")) prefix = prefix.substring(1);
        prefix = prefix.trim();
        while (prefix.startsWith("<!--")) {
            int end = prefix.indexOf("-->");
            if (end < 0) return false;
            prefix = prefix.substring(end + 3).trim();
        }
        return prefix.toLowerCase(Locale.ROOT).matches("(?s)^<(?:!doctype\\s+html|html|head|body)(?:[\\s>]).*");
    }

    private static Result index(byte[] html, String charset, HttpUrl location, int parts, int bytes,
                                BooleanSupplier cancelled) throws IOException {
        try { return anchors(html, charset, location, parts, bytes, cancelled); }
        catch (InterruptedIOException cancellation) { throw cancellation; }
        catch (IndexLimit limit) { return new Result(IndexState.LIMITED, Collections.emptyList(), 0, 0, parts, bytes); }
        catch (IOException | IllegalArgumentException unavailable) {
            return new Result(IndexState.UNAVAILABLE, Collections.emptyList(), 0, 0, parts, bytes);
        }
    }

    private static final class IndexLimit extends IOException { }

    private static Result anchors(byte[] html, String charset, HttpUrl location, int parts, int bytes,
                                  BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        // Input bytes bound allocation before construction. Node/depth budgets below reject the result;
        // they are not a pre-allocation heap or CPU guarantee. No network-capable jsoup API is used.
        var document = Jsoup.parse(new ByteArrayInputStream(html), charset, "", Parser.htmlParser().setMaxDepth(256));
        String actualCharset = document.charset().name();
        // These decoders have matching device observations. Others may render but have no index.
        if (!actualCharset.equalsIgnoreCase("UTF-8") && !actualCharset.equalsIgnoreCase("windows-1252"))
            throw invalid("Unverified indexing charset");
        if (charset != null && !Charset.forName(charset).name().equals(actualCharset))
            throw invalid("Conflicting MIME/BOM charset");
        // Reject bytes the parser could otherwise replace silently during decoding.
        document.charset().newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(html));
        var nodes = new ArrayDeque<Node>(); var depths = new ArrayDeque<Integer>();
        nodes.push(document); depths.push(0); int count = 0;
        while (!nodes.isEmpty()) {
            check(cancelled);
            Node node = nodes.pop(); int depth = depths.pop();
            if (++count > 32768 || depth >= 128) throw new IndexLimit();
            for (Node child : node.childNodes()) { nodes.push(child); depths.push(depth + 1); }
        }
        // jsoup deliberately parses noscript islands differently from a scripts-off browser.
        // A base inside one may govern outside anchors; skipping only its children is unsafe.
        if (document.selectFirst("noscript") != null) throw invalid("Unverified noscript interpretation");
        boolean legacyQueryEncoding = actualCharset.equalsIgnoreCase("windows-1252");
        // Do not let HTML metadata silently disagree with the MIME decoding used above.
        for (Element meta : document.select("meta")) {
            String value = meta.hasAttr("charset") ? meta.attr("charset")
                    : "content-type".equalsIgnoreCase(meta.attr("http-equiv"))
                    ? parameters(meta.attr("content")).get("charset") : null;
            try {
                if (value != null && !Charset.forName(value).name().equals(actualCharset))
                    throw invalid("Conflicting charset metadata");
            } catch (IllegalArgumentException invalidCharset) { throw invalid("Invalid charset metadata"); }
        }
        HttpUrl base = location;
        Element baseElement = null;
        for (Element candidate : document.select("base[href]")) {
            if (activeHtmlElement(candidate)) { baseElement = candidate; break; }
        }
        if (baseElement != null) base = destination(baseElement.attr("href"), location, legacyQueryEncoding);
        var links = new LinkedHashMap<String, Link>(); int omitted = 0, duplicates = 0, anchors = 0;
        for (Element anchor : document.select("a[href]")) {
            check(cancelled);
            if (++anchors > LINK_LIMIT) throw new IndexLimit();
            String href = anchor.attr("href");
            HttpUrl url = activeHtmlElement(anchor) ? destination(href, base, legacyQueryEncoding) : null;
            if (url == null) { omitted++; continue; }
            String target = url.toString();
            if (links.containsKey(target)) { duplicates++; continue; }
            String label = anchor.text().replaceAll("[\\p{Cc}\\p{Cf}]", " ");
            if (label.isEmpty()) {
                Element image = anchor.selectFirst("img[alt]");
                if (image != null) label = image.attr("alt").replaceAll("[\\p{Cc}\\p{Cf}]", " ");
            }
            if (label.isEmpty()) label = target;
            if (label.length() > 256) label = label.substring(0, 256);
            links.put(target, new Link(label, target));
        }
        check(cancelled);
        return new Result(new ArrayList<>(links.values()), omitted, duplicates, parts, bytes);
    }

    /** jsoup keeps template contents under their element; the browser gives them a separate tree. */
    private static boolean activeHtmlElement(Element element) {
        if (!Parser.NamespaceHtml.equals(element.tag().namespace())) return false;
        for (Element parent = element.parent(); parent != null; parent = parent.parent()) {
            if (parent.normalName().equals("template") && Parser.NamespaceHtml.equals(parent.tag().namespace()))
                return false;
        }
        return true;
    }

    static HttpUrl destination(String raw, HttpUrl base) {
        return destination(raw, base, false);
    }

    private static HttpUrl destination(String raw, HttpUrl base, boolean legacyQueryEncoding) {
        if (raw == null || raw.isEmpty() || raw.length() > URL_LIMIT) return null;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c <= 32 || c == 127 || c == '\\' || Character.isWhitespace(c) || Character.getType(c) == Character.FORMAT) return null;
            if (c == '%' && i + 2 < raw.length()) {
                try { int value = Integer.parseInt(raw.substring(i + 1, i + 3), 16);
                    if (value < 32 || value == 127) return null;
                } catch (NumberFormatException ignored) { return null; }
            }
        }
        try {
            var uri = new URI(raw);
            if (uri.getRawUserInfo() != null) return null;
            // Hostless absolute forms use browser special-scheme/base semantics, not RFC absoluteness.
            // Only explicit authorities establish an independently parsed HTTP(S) destination.
            if (uri.isAbsolute() && uri.getRawAuthority() == null) return null;
            // HTML legacy encodings affect query bytes, while OkHttp always uses UTF-8.
            // Already percent-encoded queries and non-ASCII paths/fragments are unaffected.
            String query = uri.getRawQuery();
            if (legacyQueryEncoding && query != null && query.chars().anyMatch(c -> c > 127)) return null;
            HttpUrl url = uri.isAbsolute() ? HttpUrl.parse(raw) : base == null ? null : base.resolve(raw);
            if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                    || url.toString().length() > URL_LIMIT) return null;
            return url;
        } catch (Exception unsupported) { return null; }
    }

    private static Map<String, String> parameters(String contentType) throws IOException {
        if (contentType == null) throw invalid("Missing Content-Type");
        var raw = RawFieldParser.DEFAULT.parseRawBody(new RawField("Content-Type", contentType));
        var values = new HashMap<String, String>();
        for (NameValuePair param : raw.getParams()) {
            String name = param.getName().toLowerCase(Locale.ROOT);
            if (param.getValue() == null || values.put(name, param.getValue()) != null)
                throw invalid("Ambiguous Content-Type parameters");
        }
        return values;
    }
    private static byte[] read(InputStream input, int limit, BooleanSupplier cancelled) throws IOException {
        var out = new ByteArrayOutputStream(); byte[] buffer = new byte[4096]; int n;
        check(cancelled);
        while ((n = input.read(buffer, 0, Math.min(buffer.length, limit + 1 - out.size()))) != -1) {
            check(cancelled);
            out.write(buffer, 0, n);
            if (out.size() > limit) throw invalid("Byte budget");
        }
        return out.toByteArray();
    }
    private static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Cancelled");
    }
    private static IOException invalid(String message) { return new IOException(message); }
}
