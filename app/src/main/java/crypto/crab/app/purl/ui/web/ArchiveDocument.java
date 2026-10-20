package crypto.crab.app.purl.ui.web;

import org.apache.james.mime4j.MimeException;
import org.apache.james.mime4j.stream.*;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Document;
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
import crypto.crab.app.purl.utils.ViewerDestination;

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
    /** Declared main-part origin only. This is not capture provenance or online authority. */
    public final ViewerDestination.Kind sourceKind;
    private ArchiveDocument(Format format, Result index, HttpUrl source) {
        this.format = format; this.index = index;
        sourceKind = ViewerDestination.classifyUrl(source == null ? null : source.toString()).kind();
    }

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
    static final class Part {
        final Map<String, String> headers = new HashMap<>();
        byte[] html;
        String charset;
        String mimeType;
        byte[] decoded;
    }

    /** Internal structural bytes only; no scan, candidate-publication or pixel authority. */
    static final class Source {
        final Format format;
        final Part root;
        final List<Part> parts;
        final HttpUrl location;
        Source(Format format, Part root, List<Part> parts, HttpUrl location) {
            this.format = format; this.root = root; this.parts = parts; this.location = location;
        }
    }

    static Source source(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (bytes.length > INPUT_LIMIT) throw invalid("Input byte limit");
        if (!isHtml(bytes)) return parseMime(bytes, cancelled, true);
        if (bytes.length > HTML_LIMIT) throw invalid("HTML byte limit");
        var part = new Part();
        part.html = bytes; part.decoded = bytes; part.mimeType = "text/html";
        return new Source(Format.HTML, part, List.of(part), null);
    }

    /** Raw B-4 display retains bounded MIME parts without applying selected-post
     * PNG/JPEG source limits. No raster decoder or candidate publication runs here. */
    static Source rawSource(byte[] bytes,BooleanSupplier cancelled) throws IOException {
        check(cancelled);if(bytes==null || bytes.length>INPUT_LIMIT)throw invalid("Input byte limit");
        if(isHtml(bytes))return source(bytes,cancelled);
        return parseMime(bytes,cancelled,true,false,false);
    }

    // Caller owns the stream; copy gives parsing one immutable, bounded byte sequence.
    public static ArchiveDocument read(InputStream input, BooleanSupplier cancelled) throws IOException {
        byte[] bytes = read(input, INPUT_LIMIT, cancelled);
        if (isHtml(bytes)) {
            if (bytes.length > HTML_LIMIT) throw invalid("HTML byte limit");
            return new ArchiveDocument(Format.HTML, index(bytes, null, null, 1, bytes.length, cancelled), null);
        }
        return readMime(bytes, cancelled);
    }

    private static ArchiveDocument readMime(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        var source = parseMime(bytes, cancelled, false);
        return new ArchiveDocument(Format.MHT,
                index(source.root.html, source.root.charset, source.location, source.parts.size(), bytes.length, cancelled),
                source.location);
    }

    /** Byte identification shared with ordinary B-4 import; names/provider MIME are never consulted. */
    public static boolean identifiesHtmlSnapshot(byte[] owned) { return isHtml(owned); }

    /** Same B-4 structure/root limits, without links, extracted text or decoded HTML producers.
     * Input must remain privately owned/immutable throughout this synchronous validation. */
    public static Format validateOwnedSnapshot(byte[] owned, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if(owned==null || owned.length>INPUT_LIMIT) throw invalid("Input byte limit");
        if(isHtml(owned)) {
            if(owned.length>HTML_LIMIT) throw invalid("HTML byte limit");
            check(cancelled);return Format.HTML;
        }
        parseMime(owned,cancelled,false,true);check(cancelled);return Format.MHT;
    }
    private static Source parseMime(byte[] bytes, BooleanSupplier cancelled, boolean retainDecoded) throws IOException {
        return parseMime(bytes,cancelled,retainDecoded,false);
    }
    private static Source parseMime(byte[] bytes, BooleanSupplier cancelled, boolean retainDecoded,boolean validationOnly) throws IOException {
        return parseMime(bytes,cancelled,retainDecoded,validationOnly,true);
    }
    private static Source parseMime(byte[] bytes, BooleanSupplier cancelled, boolean retainDecoded,boolean validationOnly,boolean selectedRasterBounds) throws IOException {
        final byte[] drain=validationOnly?new byte[4096]:null;
        var config = MimeConfig.custom().setStrictParsing(true).setMaxLineLen(4096)
                .setMaxHeaderLen(8192).setMaxHeaderCount(64).setMaxContentLen(INPUT_LIMIT)
                .setMaxTotalHeaderCount(2048).setMaxTotalHeaderLen(128 * 1024)
                .setMaxPartCount(PART_LIMIT + 1).setMaxNestingDepth(2).build();
        var mime = new MimeTokenStream(config);
        mime.parse(new ByteArrayInputStream(bytes));
        Part outer = new Part(), current = outer;
        List<Part> parts = new ArrayList<>();
        int multipart = 0, headerBytes = 0;
        long decodedBytes = 0;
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
                        if(validationOnly && key.equals("mime-version")) {
                            if(!field.getBody().trim().equals("1.0") || current.headers.put(key,field.getBody().trim())!=null)
                                throw invalid("Ambiguous/unsupported MIME version");
                        }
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
                        current.mimeType = descriptor.getMimeType().toLowerCase(Locale.ROOT);
                        if ("text/html".equals(current.mimeType)) {
                            if(validationOnly && encoding.equals("quoted-printable")) {
                                countQuotedPrintable(mime.getInputStream(),drain,cancelled);current.html=VALIDATED_HTML;
                            } else current.html = validationOnly ? drainHtml(mime.getDecodedInputStream(),drain,cancelled)
                                    : read(mime.getDecodedInputStream(), HTML_LIMIT, cancelled);
                            current.charset = parameters(current.headers.get("content-type")).get("charset");
                            if (retainDecoded) current.decoded = current.html;
                        } else if (retainDecoded) {
                            int limit = selectedRasterBounds && Set.of("image/png", "image/jpeg").contains(current.mimeType)
                                    ? 4 * 1024 * 1024 : INPUT_LIMIT;
                            current.decoded = read(mime.getDecodedInputStream(), limit, cancelled);
                        }
                        if (retainDecoded && (decodedBytes += current.decoded.length) > INPUT_LIMIT)
                            throw invalid("Decoded part byte budget");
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
        check(cancelled);
        return new Source(Format.MHT, root, parts, location);
    }

    /** Validation-only counterpart of the pinned strict QP decoder's length/refusal behavior.
     * Pending blanks are scalar counts; decoded bytes and payload-bearing diagnostics never exist.
     * Ordinary read/source still use MimeTokenStream's configured decoder unchanged. */
    static long countQuotedPrintable(InputStream encoded,byte[] arena,BooleanSupplier cancelled) throws IOException {
        final var input=new QpInput(encoded,arena,cancelled);final var size=new QpSize();boolean lastCR=false;
        for(int value=input.next();value!=-1;value=input.next()) {
            if(lastCR && value!='\n')throw invalid("Found CR without LF");
            if(!lastCR && value=='\n')throw invalid("Found LF without CR");
            if(value=='\r') {lastCR=true;continue;}
            lastCR=false;
            if(value=='\n') {
                if(size.pending==0 || size.first!='=') {size.transfer('\r',false);size.transfer('\n',false);}
                size.pending=0;continue;
            }
            if(value=='=') {
                final int first=input.next();
                if(first=='=') {
                    size.transfer('=',true);
                    if(input.peek(0)=='\n' || input.peek(0)=='\r' && input.peek(1)=='\n')size.blank('=');
                } else if(Character.isWhitespace(first)) {
                    if(first!='\r' || input.peek(0)!='\n')throw invalid("Non-standard soft line break");
                    lastCR=true;size.transfer(-1,true);size.blank('=');size.blank(first);
                } else {
                    final int second=input.next();final int high=qpHex(first),low=qpHex(second);
                    if(high>=0 && low>=0)size.transfer((high<<4)|low,true);
                    else { // Pinned strict decoder warns here but does not throw; preserve its literals.
                        size.transfer('=',true);size.transfer(first,false);size.transfer(second,false);
                    }
                }
            } else if(Character.isWhitespace(value))size.blank(value);
            else size.transfer(value,true);
        }
        // Pinned decoder leaves terminal pending blanks and terminal CR un-emitted at actual EOF.
        check(cancelled);return size.decoded;
    }
    private static int qpHex(int value) {
        if(value>='0' && value<='9')return value-'0';
        if(value>='A' && value<='F')return value-'A'+10;
        if(value>='a' && value<='f')return value-'a'+10;
        return -1;
    }
    private static final class QpSize {
        long decoded,pending;int first;
        void blank(int value) {if(pending==0)first=value;pending++;}
        void transfer(int value,boolean flush) throws IOException {
            if(flush) {decoded+=pending;pending=0;}
            else if(pending>0)throw invalid("ignored blanks");
            if(value!=-1)decoded++;
            if(decoded>HTML_LIMIT)throw invalid("Byte budget");
        }
    }
    /** At most three scalar lookahead bytes; every fill reuses the one parser-owned arena. */
    private static final class QpInput {
        private final InputStream input;private final byte[] arena;private final BooleanSupplier cancelled;
        private int position,limit,a=-2,b=-2,c=-2;private boolean eof;
        QpInput(InputStream input,byte[] arena,BooleanSupplier cancelled) {this.input=input;this.arena=arena;this.cancelled=cancelled;}
        private int raw() throws IOException {
            if(position==limit) {
                if(eof)return -1;check(cancelled);
                final int count=input.read(arena,0,arena.length);check(cancelled);
                if(count==-1) {eof=true;return -1;}
                if(count<=0 || count>arena.length)throw invalid("Invalid encoded read");
                position=0;limit=count;
            }
            return arena[position++]&255;
        }
        int peek(int index) throws IOException {
            if(a==-2)a=raw();if(index==0)return a;
            if(b==-2)b=raw();if(index==1)return b;
            if(c==-2)c=raw();return c;
        }
        int next() throws IOException {final int value=peek(0);a=b;b=c;c=-2;return value;}
    }
    private static final byte[] VALIDATED_HTML = new byte[0];
    private static byte[] drainHtml(InputStream input,byte[] arena,BooleanSupplier cancelled) throws IOException {
        int total=0;check(cancelled);
        for(;;) {
            final int n=input.read(arena,0,Math.min(arena.length,HTML_LIMIT+1-total));
            check(cancelled);
            if(n==-1) return VALIDATED_HTML;
            if(n<=0 || n>Math.min(arena.length,HTML_LIMIT+1-total)) throw invalid("Invalid decoded read");
            total+=n;if(total>HTML_LIMIT) throw invalid("Byte budget");
        }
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
        var document = parseHtml(html, charset, cancelled);
        // jsoup deliberately parses noscript islands differently from a scripts-off browser.
        // A base inside one may govern outside anchors; skipping only its children is unsafe.
        if (document.selectFirst("noscript") != null) throw invalid("Unverified noscript interpretation");
        boolean legacyQueryEncoding = document.charset().name().equalsIgnoreCase("windows-1252");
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

    static Document parseHtml(byte[] html, String charset, BooleanSupplier cancelled) throws IOException {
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
        check(cancelled);
        return document;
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

    static HttpUrl destination(String raw, HttpUrl base, boolean legacyQueryEncoding) {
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
            // Validate the original authority before OkHttp can decode host escapes or IDNA aliases.
            // I2P remains a local index entry; only explicit Visit owns capability/route admission.
            final String authorityUrl;
            if (uri.isAbsolute()) authorityUrl = raw;
            else if (uri.getRawAuthority() != null) authorityUrl = base == null ? null : base.scheme() + ":" + raw;
            else authorityUrl = base == null ? null : base.toString();
            if (authorityUrl == null) return null;
            final var admitted = ViewerDestination.classifyUrl(authorityUrl);
            if (admitted.kind() == ViewerDestination.Kind.INVALID) return null;
            HttpUrl url = uri.isAbsolute() ? HttpUrl.parse(raw) : base == null ? null : base.resolve(raw);
            final HttpUrl authority = HttpUrl.parse(authorityUrl);
            if (url == null || authority == null || !authority.host().equals(url.host())
                    || !authority.scheme().equals(url.scheme())
                    || ViewerDestination.classifyUrl(url.toString()).kind() != admitted.kind()) return null;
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
