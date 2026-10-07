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

/** Test-only feasibility subset. Not an archive validator or production security boundary. */
public final class ArchiveLinksProbe {
    public static final int INPUT_LIMIT = 512 * 1024, HTML_LIMIT = 64 * 1024;
    public static final int PART_LIMIT = 64, LINK_LIMIT = 128, URL_LIMIT = 2048;
    private ArchiveLinksProbe() { }

    public static final class Link {
        public final String label, url;
        Link(String label, String url) { this.label = label; this.url = url; }
    }
    public static final class Result {
        public final List<Link> links;
        public final int omitted, duplicates, parts, bytes;
        Result(List<Link> links, int omitted, int duplicates, int parts, int bytes) {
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
    public static Result extract(InputStream input, BooleanSupplier cancelled) throws IOException {
        byte[] bytes = read(input, INPUT_LIMIT, cancelled);
        var config = MimeConfig.custom().setStrictParsing(true).setMaxLineLen(4096)
                .setMaxHeaderLen(8192).setMaxHeaderCount(64).setMaxContentLen(INPUT_LIMIT)
                .setMaxTotalHeaderCount(256).setMaxTotalHeaderLen(16384)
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
                        if (headerBytes > 16384) throw invalid("Header budget");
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
        if (root == null || root.html == null) throw invalid("Unresolved HTML root");
        if (root.headers.containsKey("content-base") || outer.headers.containsKey("content-base"))
            throw invalid("Legacy base unsupported");
        HttpUrl location = destination(root.headers.get("content-location"), null);
        return anchors(root.html, root.charset, location, parts.size(), bytes.length, cancelled);
    }

    private static Result anchors(byte[] html, String charset, HttpUrl location, int parts, int bytes,
                                  BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        // Input bytes bound allocation before construction. Node/depth budgets below reject the result;
        // they are not a pre-allocation heap or CPU guarantee. No network-capable jsoup API is used.
        var document = Jsoup.parse(new ByteArrayInputStream(html), charset, "", Parser.htmlParser().setMaxDepth(256));
        String actualCharset = document.charset().name();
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
            if (++count > 4096 || depth >= 128) throw invalid("HTML structure budget");
            for (Node child : node.childNodes()) { nodes.push(child); depths.push(depth + 1); }
        }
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
        Element baseElement = document.selectFirst("base[href]");
        if (baseElement != null) base = destination(baseElement.attr("href"), location);
        var links = new LinkedHashMap<String, Link>(); int omitted = 0, duplicates = 0, anchors = 0;
        for (Element anchor : document.select("a[href]")) {
            check(cancelled);
            if (++anchors > LINK_LIMIT) throw invalid("Anchor budget");
            String href = anchor.attr("href");
            HttpUrl url = anchor.tag().namespace().equals(Parser.NamespaceHtml) ? destination(href, base) : null;
            if (href.startsWith("#") || url == null || anchor.closest("template") != null) { omitted++; continue; }
            String target = url.toString();
            if (links.containsKey(target)) { duplicates++; continue; }
            String label = anchor.text();
            if (label.isEmpty()) {
                Element image = anchor.selectFirst("img[alt]");
                if (image != null) label = image.attr("alt");
            }
            if (label.isEmpty()) label = target;
            if (label.length() > 256) label = label.substring(0, 256);
            links.put(target, new Link(label, target));
        }
        check(cancelled);
        return new Result(new ArrayList<>(links.values()), omitted, duplicates, parts, bytes);
    }

    private static HttpUrl destination(String raw, HttpUrl base) {
        if (raw == null || raw.isEmpty() || raw.length() > URL_LIMIT) return null;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c <= 32 || c == 127 || c == '\\' || Character.isWhitespace(c)) return null;
            if (c == '%' && i + 2 < raw.length()) {
                try { int value = Integer.parseInt(raw.substring(i + 1, i + 3), 16);
                    if (value < 32 || value == 127) return null;
                } catch (NumberFormatException ignored) { return null; }
            }
        }
        try {
            var uri = new URI(raw);
            if (uri.getRawUserInfo() != null) return null;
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
