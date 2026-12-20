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
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.ui.web.ArchiveWalk.Mode;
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
    public static final int INPUT_LIMIT = crypto.crab.app.purl.model.ArchiveLimits.CURRENT_BYTES, HTML_LIMIT = 2 * 1024 * 1024;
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
    private final byte[] digest;
    public byte[] sourceDigest() { return digest.clone(); }

    private ArchiveDocument(Format format, Result index, HttpUrl source, byte[] digest) {
        this.digest = digest;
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
        int offset = -1, length, width, height;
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
        if (!isHtml(bytes)) return legacy(bytes, cancelled, Mode.LEGACY_SELECTED);
        if (bytes.length > HTML_LIMIT) throw new Limit("HTML byte limit");
        var part = new Part();
        part.html = bytes; part.decoded = bytes; part.mimeType = "text/html";
        return new Source(Format.HTML, part, List.of(part), null);
    }

    /** Raw B-4 display retains bounded MIME parts without applying selected-post
     * PNG/JPEG source limits. No raster decoder or candidate publication runs here. */
    static Source rawSource(byte[] bytes,BooleanSupplier cancelled) throws IOException {
        check(cancelled);if(bytes==null || bytes.length>INPUT_LIMIT)throw invalid("Input byte limit");
        if(isHtml(bytes))return source(bytes,cancelled);
        return legacy(bytes, cancelled, Mode.LEGACY_RAW);
    }

    private static Source legacy(byte[] bytes, BooleanSupplier cancelled, Mode mode) throws IOException {
        return parseMime(new ByteArrayInputStream(bytes), new ArchiveWalk(mode, INPUT_LIMIT, INPUT_LIMIT, null, cancelled));
    }

    public static final int CHUNK_BYTES = 32 * 1024;

    static boolean supportedResource(String mime) {
        return mime != null && (mime.equals("text/css") || mime.startsWith("image/")
                || mime.startsWith("font/") || mime.equals("application/font-woff")
                || mime.equals("application/vnd.ms-fontobject"));
    }

    /** Metadata for every non-root part, including omitted bodies (offset -1). */
    public static final class Resource {
        public final String mimeType, id, location, charset;
        public final int offset, length, width, height;
        private Resource(Part part) {
            mimeType = part.mimeType;
            id = part.headers.get("content-id");
            location = part.headers.get("content-location");
            charset = part.charset;
            offset = part.offset;
            length = part.length;
            width = part.width;
            height = part.height;
        }
    }

    public static final class Streamed {
        public final ArchiveDocument document;
        /** Caller owns the retained HTML and its eventual disposal. */
        public final byte[] html;
        public final String charset, location, id;
        public final List<Resource> resources;
        public final int decodedBytes, storedBytes;
        private final List<byte[]> hashes;
        public byte[] sourceDigest() { return document.sourceDigest(); }
        public byte[] chunkDigest(int index) { return hashes.get(index).clone(); }

        private Streamed(ArchiveDocument document, Source source, ArchiveWalk walk) {
            this.document = document;
            html = source.root.html;
            charset = source.root.charset;
            id = source.root.headers.get("content-id");
            location = source.root.headers.get("content-location");
            List<Resource> entries = new ArrayList<>();
            for (Part part : source.parts) if (part != source.root) entries.add(new Resource(part));
            resources = List.copyOf(entries);
            decodedBytes = walk.decoded;
            storedBytes = walk.stored;
            hashes = List.copyOf(walk.hashes);
        }
    }

    /** Caller owns both streams. The output must start empty, remain private and be
     * discarded on any failure. Verify source ownership, digest and length, and seal
     * and close the output successfully before using any metadata or resource. */
    public static Streamed stream(InputStream input, ArchiveLimits limits, int decodedLimit,
                                  OutputStream resources, BooleanSupplier cancelled) throws IOException {
        return parse(input, new ArchiveWalk(Mode.STORE, limits.inputBytes, decodedLimit,
                java.util.Objects.requireNonNull(resources), cancelled));
    }

    /** Bounded streaming source walk for selection. Spools only structurally eligible
     * PNG/JPEG parts up to 4 MiB while validating every part and header. */
    public static Streamed streamSelection(InputStream input, ArchiveLimits limits, int decodedLimit,
                                           OutputStream resources, BooleanSupplier cancelled) throws IOException {
        var walk = new ArchiveWalk(Mode.SELECT_STORE, limits.inputBytes, decodedLimit,
                java.util.Objects.requireNonNull(resources), cancelled);
        var wire = walk.new Wire(input);
        Source source = consume(wire, walk);
        var result = new Result(IndexState.UNAVAILABLE, Collections.emptyList(), 0, 0, source.parts.size(), wire.bytes);
        check(cancelled);
        return new Streamed(new ArchiveDocument(source.format, result, source.location, wire.digest.digest()), source, walk);
    }

    /** Only for a stored identity bearing original v12-or-earlier decoder provenance. */
    public static Streamed migratedRaw(InputStream input, int length, OutputStream resources,
                                       BooleanSupplier cancelled) throws IOException {
        return parse(input,new ArchiveWalk(Mode.MIGRATED_STORE,INPUT_LIMIT,length,
                java.util.Objects.requireNonNull(resources),cancelled));
    }

    public static ArchiveDocument read(InputStream input, BooleanSupplier cancelled) throws IOException {
        return read(input, ArchiveLimits.current(), cancelled);
    }

    public static ArchiveDocument read(InputStream input, ArchiveLimits limits, BooleanSupplier cancelled) throws IOException {
        return parse(input, new ArchiveWalk(Mode.BROWSER, limits.inputBytes, limits.inputBytes, null, cancelled)).document;
    }

    public static ArchiveDocument read(File file, ArchiveLimits limits, long expectedBytes, byte[] expectedSha256,
                                       BooleanSupplier cancelled) throws IOException {
        if (expectedBytes < 1 || expectedBytes > limits.inputBytes || expectedSha256 == null || expectedSha256.length != 32)
            throw invalid("Invalid archive receipt");
        byte[] expected = expectedSha256.clone();
        ArchiveDocument document;
        try (var input = new FileInputStream(file)) {
            document = read(input, limits, cancelled);
        }
        check(cancelled);
        if (document.index.bytes != expectedBytes || !MessageDigest.isEqual(document.digest, expected))
            throw invalid("Archive receipt mismatch");
        return document;
    }

    private static Streamed parse(InputStream input, ArchiveWalk walk) throws IOException {
        var wire = walk.new Wire(input);
        Source source = consume(wire, walk);
        var result = index(source.root.html, source.root.charset, source.location,
                source.parts.size(), wire.bytes, walk.cancelled);
        check(walk.cancelled);
        return new Streamed(new ArchiveDocument(source.format, result, source.location, wire.digest.digest()), source, walk);
    }

    public static boolean identifiesHtmlSnapshot(byte[] owned) { return isHtml(owned); }
    public static boolean identifiesHtmlSnapshot(byte[] owned, int length) { return isHtml(owned, length); }

    /** Validation does not produce links, retained HTML or a resource store. */
    public static Format validateOwnedSnapshot(byte[] owned, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (owned == null || owned.length > INPUT_LIMIT) throw invalid("Input byte limit");
        var walk = new ArchiveWalk(Mode.LEGACY_VALIDATE, INPUT_LIMIT, INPUT_LIMIT, null, cancelled);
        return consume(walk.new Wire(new ByteArrayInputStream(owned)), walk).format;
    }

    /** Derive the category without a DOM, a retained root or a display grant. */
    public static ViewerDestination.Kind storedCategory(InputStream input, ArchiveLimits limits,
                                                         BooleanSupplier cancelled) throws IOException {
        return storedCategory(input,limits,false,cancelled);
    }
    public static ViewerDestination.Kind storedCategory(InputStream input, ArchiveLimits limits,
                                                         boolean migrated, BooleanSupplier cancelled) throws IOException {
        int maximum=migrated?INPUT_LIMIT:limits.supportedBytes;
        var walk = new ArchiveWalk(migrated?Mode.LEGACY_VALIDATE:Mode.VALIDATE, maximum, maximum, null, cancelled);
        var source = consume(walk.new Wire(input), walk);
        return ViewerDestination.classifyUrl(source.location==null?null:source.location.toString()).kind();
    }

    static ArchiveDocument restored(Format format, Source source, int bytes, byte[] digest,
                                    BooleanSupplier cancelled) throws IOException {
        var result=index(source.root.html,source.root.charset,source.location,source.parts.size(),bytes,cancelled);
        return new ArchiveDocument(format,result,source.location,digest.clone());
    }

    public static Format validateStream(InputStream input, ArchiveLimits limits, int decodedLimit,
                                        BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        var walk = new ArchiveWalk(Mode.VALIDATE, limits.inputBytes, decodedLimit, null, cancelled);
        return consume(walk.new Wire(input), walk).format;
    }

    /** Ordinary v12 streaming validation matching validateOwnedSnapshot without a full-archive array. */
    public static Format validateLegacyStream(InputStream input, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        var walk = new ArchiveWalk(Mode.LEGACY_VALIDATE, INPUT_LIMIT, INPUT_LIMIT, null, cancelled);
        return consume(walk.new Wire(input), walk).format;
    }

    private static Source consume(ArchiveWalk.Wire wire, ArchiveWalk walk) throws IOException {
        var input = new BufferedInputStream(wire, 8192);
        input.mark(4096);
        byte[] prefix = new byte[4096];
        int used = 0;
        while (used < prefix.length) {
            int n = input.read(prefix, used, prefix.length - used);
            if (n == -1) break;
            used += n;
        }
        input.reset();
        Source source;
        if (isHtml(prefix, used)) {
            var part = new Part();
            part.mimeType = "text/html";
            walk.standalone(input, part);
            source = new Source(Format.HTML, part, List.of(part), null);
        } else source = parseMime(input, walk);
        walk.finish(input);
        if (walk.decoded > wire.bytes) throw new Limit("Decoded archive exceeds input");
        return source;
    }

    private static Source parseMime(InputStream input, ArchiveWalk walk) throws IOException {
        BooleanSupplier cancelled = walk.cancelled;
        var config = MimeConfig.custom().setStrictParsing(true).setMaxLineLen(4096)
                .setMaxHeaderLen(8192).setMaxHeaderCount(64).setMaxContentLen(walk.inputLimit)
                .setMaxTotalHeaderCount(2048).setMaxTotalHeaderLen(128 * 1024)
                .setMaxPartCount(PART_LIMIT + 1).setMaxNestingDepth(2).build();
        var mime = new MimeTokenStream(config);
        mime.parse(input);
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
                        if (multipart != 1) throw invalid("Part nesting");
                        if (parts.size() >= PART_LIMIT) throw new Limit("Part limit");
                        current = new Part(); parts.add(current); break;
                    case T_FIELD:
                        Field field = mime.getField();
                        headerBytes += field.getName().length() + field.getBody().length();
                        if (headerBytes > 128 * 1024) throw new Limit("Header budget");
                        String key = field.getName().toLowerCase(Locale.ROOT);
                        if(walk.checksMimeVersion() && key.equals("mime-version")) {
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
                        String charset = parameters(current.headers.get("content-type")).get("charset");
                        String encoding = descriptor.getTransferEncoding().toLowerCase(Locale.ROOT);
                        if (!Set.of("base64", "quoted-printable", "7bit", "8bit", "binary").contains(encoding))
                            throw invalid("Unknown transfer encoding");
                        current.mimeType = descriptor.getMimeType().toLowerCase(Locale.ROOT);
                        // RawSavedPage supplies this field to WebResourceResponse. Ordinary
                        // callers historically expose only the HTML part's charset.
                        if (walk.mode == Mode.STORE || "text/html".equals(current.mimeType)) current.charset = charset;
                        if ((walk.mode == Mode.STORE || walk.mode == Mode.SELECT_STORE || walk.mode == Mode.VALIDATE)
                                && current.headers.containsKey("content-base"))
                            throw invalid("Unsupported saved part base");
                        walk.body(current, parts.size() == 1, encoding, mime);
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

    /** Legacy receipt validation keeps its scalar counter and MIME4J compatibility. */
    static long countQuotedPrintable(InputStream encoded, byte[] arena, BooleanSupplier cancelled) throws IOException {
        return countQuotedPrintable(encoded, arena, cancelled, HTML_LIMIT);
    }

    static long countQuotedPrintable(InputStream encoded, byte[] arena, BooleanSupplier cancelled, int limit) throws IOException {
        return decodeQuotedPrintable(encoded, arena, cancelled, limit, null, false);
    }

    /** The new walks use identical lookahead for validation and byte emission,
     * including a double equals followed by CRLF across any buffer boundary.
     * With no output, pending blanks are counted without retaining payload. */
    static int decodeQuotedPrintable(InputStream encoded, byte[] arena, BooleanSupplier cancelled,
                                      int limit, OutputStream output, boolean boundedBlanks) throws IOException {
        final var input = new QpInput(encoded, arena, cancelled);
        final var size = new QpSize(limit, output, boundedBlanks);
        boolean lastCR = false;
        for(int value=input.next();value!=-1;value=input.next()) {
            if(lastCR && value!='\n')throw invalid("Found CR without LF");
            if(!lastCR && value=='\n')throw invalid("Found LF without CR");
            if(value=='\r') {lastCR=true;continue;}
            lastCR=false;
            if(value=='\n') {
                if(size.pending==0 || size.first!='=') {size.transfer('\r',false);size.transfer('\n',false);}
                size.clearBlanks();continue;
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
        final int limit;
        final OutputStream output;
        final boolean boundedBlanks;
        final ByteArrayOutputStream blanks;
        int decoded, pending, first;

        QpSize(int limit, OutputStream output, boolean boundedBlanks) {
            this.limit = limit;
            this.output = output;
            this.boundedBlanks = boundedBlanks;
            blanks = output == null ? null : new ByteArrayOutputStream();
        }

        void blank(int value) throws IOException {
            if (boundedBlanks && pending == HTML_LIMIT) throw new Limit("Quoted printable whitespace budget");
            if (pending == 0) first = value;
            pending++;
            if (blanks != null) blanks.write(value);
        }

        void clearBlanks() {
            pending = 0;
            if (blanks != null) blanks.reset();
        }

        void transfer(int value, boolean flush) throws IOException {
            if (!flush && pending > 0) throw invalid("ignored blanks");
            int count = pending + (value == -1 ? 0 : 1);
            if (count > limit - decoded) throw new Limit("Byte budget");
            decoded += count;
            if (pending > 0) {
                if (blanks != null) blanks.writeTo(output);
                clearBlanks();
            }
            if (output != null && value != -1) output.write(value);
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
    static final byte[] VALIDATED_HTML = new byte[0];

    private static boolean isHtml(byte[] bytes) {
        return isHtml(bytes, bytes.length);
    }
    private static boolean isHtml(byte[] bytes, int length) {
        if (bytes == null || length <= 0) return false;
        // Acceptance is based on document bytes, never provider names or MIME claims.
        String prefix = new String(bytes, 0, Math.min(Math.min(length, bytes.length), 4096), java.nio.charset.StandardCharsets.UTF_8);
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

    /** Typed refusals cross worker boundaries without interpreting exception text. */
    public static class Limit extends IOException {
        enum Kind { SIZE, TEXT, ITEMS, STRUCTURE }
        final Kind kind;
        Limit(String message) { this(Kind.STRUCTURE, message); }
        Limit(Kind kind, String message) { super(message); this.kind = kind; }
    }

    private static final class IndexLimit extends Limit {
        IndexLimit() { super("Document structure limit"); }
    }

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
    static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Cancelled");
    }
    private static IOException invalid(String message) { return new IOException(message); }
}
