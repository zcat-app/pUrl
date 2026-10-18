package crypto.crab.app.purl.model;

import java.io.ByteArrayOutputStream;
import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Local version1 framing validation only, for quarantined immutable bytes.
 * A valid envelope is neither malware admission nor proof of PNG pixel validity.
 * This class never decodes pixels, accesses storage, resolves hosts or authorizes preview.
 */
public final class SelectedPostCodec {
    public static final int MAX_PACKAGE_BYTES = 16 * 1024 * 1024;
    public static final int MAX_RECORDS = 64;
    public static final int MAX_SOURCE_BYTES = 2048;
    public static final int MAX_AUTHOR_BYTES = 1024;
    public static final int MAX_DATE_BYTES = 128;
    public static final int MAX_TEXT_BYTES = 32 * 1024;
    public static final int MAX_TOTAL_TEXT_BYTES = 256 * 1024;
    public static final int MAX_IMAGES = 8;
    public static final int MAX_PNG_BYTES = 4 * 1024 * 1024;
    public static final int MAX_DIMENSION = 4096;
    public static final long MAX_IMAGE_PIXELS = 4_000_000;
    public static final long MAX_TOTAL_IMAGE_PIXELS = 16_000_000;
    private static final byte[] MAGIC = "PURLPOST".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_SIGNATURE = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private static final int TEXT = 1;
    private static final int PNG = 2;

    public static final class InvalidPackageException extends IllegalArgumentException {
        private InvalidPackageException() { super("Invalid selected-post envelope"); }
    }

    /**
     * Immutable structurally validated framing/PNG-envelope receipt.
     * No pixel-validity, scan-admission or rendering authority is attached.
     */
    public static final class Envelope {
        private final String source;
        private final String author;
        private final String date;
        private final List<Record> records;
        private final byte[] wire;

        private Envelope(final String source, final String author, final String date,
                         final List<Record> records, final byte[] wire) {
            this.source = source;
            this.author = author;
            this.date = date;
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
            this.wire = wire;
        }

        /** Empty metadata means absent. Values retain their received spelling. */
        public String getSource() { return source; }
        public String getAuthor() { return author; }
        public String getDate() { return date; }
        public List<Record> getRecords() { return records; }
        public byte[] getWireBytes() { return wire.clone(); }
    }

    /** A plain-text record or a structurally validated canonical-PNG envelope. */
    public static final class Record {
        private final String text;
        private final int width;
        private final int height;
        private final byte[] png;

        private Record(final String text, final int width, final int height, final byte[] png) {
            this.text = text;
            this.width = width;
            this.height = height;
            this.png = png;
        }

        public boolean isText() { return text != null; }
        public String getText() { return text; }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
        public byte[] getPngBytes() { return png == null ? null : png.clone(); }
    }

    /** Sender-only changes must be shown in review by the eventual caller. */
    public static final class Normalization {
        private final String text;
        private final boolean changed;

        private Normalization(final String text, final boolean changed) {
            this.text = text;
            this.changed = changed;
        }

        public String getText() { return text; }
        public boolean isChanged() { return changed; }
    }

    public static Record text(final String text) {
        final var bytes = encodeText(text, MAX_TEXT_BYTES);
        require(bytes.length > 0);
        return new Record(text, 0, 0, null);
    }

    public static Record png(final int width, final int height, final byte[] png) {
        require(png != null && png.length <= MAX_PNG_BYTES);
        final var copy = png.clone();
        validatePng(copy, width, height);
        return new Record(null, width, height, copy);
    }

    /** Construct sender bytes without normalization or implicit optional metadata. */
    public static Envelope create(final String source, final String author, final String date,
                                  final List<Record> records) {
        final var sourceBytes = encodeText(source, MAX_SOURCE_BYTES);
        require(source.isEmpty() || validSource(source));
        final var authorBytes = encodeText(author, MAX_AUTHOR_BYTES);
        final var dateBytes = encodeText(date, MAX_DATE_BYTES);
        require(records != null && records.size() >= 1 && records.size() <= MAX_RECORDS);
        final var ownedRecords = new ArrayList<>(records);
        require(ownedRecords.size() >= 1 && ownedRecords.size() <= MAX_RECORDS);
        long size = MAGIC.length + 8L + 12 + sourceBytes.length + authorBytes.length + dateBytes.length;
        long textBytes = 0;
        long pixels = 0;
        int images = 0;
        for (final var record : ownedRecords) {
            require(record != null);
            if (record.isText()) {
                final int length = encodeText(record.text, MAX_TEXT_BYTES).length;
                require(length > 0);
                textBytes += length;
                size += 8L + length;
            } else {
                // Records can only originate from validated factories or decode.
                images++;
                pixels += (long) record.width * record.height;
                size += 16L + record.png.length;
            }
            require(textBytes <= MAX_TOTAL_TEXT_BYTES && images <= MAX_IMAGES
                    && pixels <= MAX_TOTAL_IMAGE_PIXELS && size <= MAX_PACKAGE_BYTES);
        }
        final var output = new ByteArrayOutputStream((int) size);
        output.write(MAGIC, 0, MAGIC.length);
        write16(output, 1);
        write16(output, 0);
        write16(output, ownedRecords.size());
        write16(output, 0);
        writeBytes(output, sourceBytes);
        writeBytes(output, authorBytes);
        writeBytes(output, dateBytes);
        for (final var record : ownedRecords) {
            output.write(record.isText() ? TEXT : PNG);
            output.write(0);
            write16(output, 0);
            if (record.isText()) {
                writeBytes(output, encodeText(record.text, MAX_TEXT_BYTES));
            } else {
                write32(output, 8L + record.png.length);
                write32(output, record.width);
                write32(output, record.height);
                output.write(record.png, 0, record.png.length);
            }
        }
        return new Envelope(source, author, date, ownedRecords, output.toByteArray());
    }

    /** Exact version1 framing for the owned streaming producer. Framing alone grants no
     * admission: the complete closed immutable package must pass strict final review. */
    public static byte[] frameHeader(String source,String author,String date,int count) {
        require(count>=1 && count<=MAX_RECORDS);
        final var sourceBytes=encodeText(source,MAX_SOURCE_BYTES);require(source.isEmpty() || validSource(source));
        final var authorBytes=encodeText(author,MAX_AUTHOR_BYTES);final var dateBytes=encodeText(date,MAX_DATE_BYTES);
        final var out=new ByteArrayOutputStream(28+sourceBytes.length+authorBytes.length+dateBytes.length);
        out.write(MAGIC,0,MAGIC.length);write16(out,1);write16(out,0);write16(out,count);write16(out,0);
        writeBytes(out,sourceBytes);writeBytes(out,authorBytes);writeBytes(out,dateBytes);return out.toByteArray();
    }
    public static byte[] frameText(String text) {
        final var bytes=encodeText(text,MAX_TEXT_BYTES);require(bytes.length>0);
        final var out=new ByteArrayOutputStream(8+bytes.length);out.write(TEXT);out.write(0);write16(out,0);writeBytes(out,bytes);return out.toByteArray();
    }
    public static byte[] framePng(int width,int height,long length) {
        validateDimensions(width,height);require(length>=1 && length<=MAX_PNG_BYTES);
        final var out=new ByteArrayOutputStream(16);out.write(PNG);out.write(0);write16(out,0);
        write32(out,8+length);write32(out,width);write32(out,height);return out.toByteArray();
    }

    /** Reject the complete received package on any violation; never repair its bytes. */
    public static Envelope decode(final byte[] received) {
        require(received != null && received.length <= MAX_PACKAGE_BYTES);
        return parse(received.clone(), -1, true).envelope();
    }

    /** Location only, held privately by the owned Reader consumer. No borrowed byte array escapes.
     * The caller must own/fence the original buffer throughout validation and every subsequent copy.
     * Full framing, all text and all PNG envelopes are validated, including unselected records. */
    static record BorrowedImage(int offset, int length, int width, int height) { }
    static BorrowedImage inspectOwnedImage(final byte[] owned, final int ordinal) {
        require(owned != null && owned.length <= MAX_PACKAGE_BYTES && ordinal >= 0 && ordinal < MAX_RECORDS);
        final var result = parse(owned, ordinal, false).image();
        require(result != null); return result;
    }
    /** Complete structural validation over a privately owned immutable array; no envelope/image copies.
     * Caller must retain/fence the original array. This grants no scan, pixel or preview authority. */
    static void validateOwned(final byte[] owned) {
        require(owned != null && owned.length <= MAX_PACKAGE_BYTES);
        parse(owned, -1, false);
    }
    /** Complete inert preview projection: no original/compressed raster bytes escape. */
    public record PreviewRecord(String text,int width,int height) {
        public boolean isText(){return text!=null;}
    }
    public record Description(String source,String author,String date,List<PreviewRecord> records) {
        public Description {records=List.copyOf(records);}
    }
    static Description describeOwned(byte[] owned) {
        require(owned!=null && owned.length<=MAX_PACKAGE_BYTES);
        return parse(owned,-1,false,true).description();
    }
    private record Parsed(Envelope envelope,BorrowedImage image,Description description) { }
    private static Parsed parse(final byte[] wire,final int ordinal,final boolean materialize) {
        return parse(wire,ordinal,materialize,false);
    }
    private static Parsed parse(final byte[] wire,final int ordinal,final boolean materialize,final boolean describe) {
        final var input = new Reader(wire);
        require(Arrays.equals(input.bytes(MAGIC.length), MAGIC));
        require(input.u16() == 1 && input.u16() == 0);
        final int count = input.u16();
        require(count >= 1 && count <= MAX_RECORDS && input.u16() == 0);
        final var source = readText(input, MAX_SOURCE_BYTES);
        require(source.isEmpty() || validSource(source));
        final var author = readText(input, MAX_AUTHOR_BYTES);
        final var date = readText(input, MAX_DATE_BYTES);
        final var records = materialize ? new ArrayList<Record>(count) : null;
        final var summary=describe?new ArrayList<PreviewRecord>(count):null;
        BorrowedImage selected = null;
        long totalText = 0, totalPixels = 0;
        int images = 0;
        for (int i = 0; i < count; i++) {
            final int type = input.u8();
            require(input.u8() == 0 && input.u16() == 0);
            final long length = input.u32();
            if (type == TEXT) {
                require(length >= 1 && length <= MAX_TEXT_BYTES);
                totalText += length;
                require(totalText <= MAX_TOTAL_TEXT_BYTES);
                final var text = decodeText(input.bytes((int) length));
                if (materialize) records.add(new Record(text, 0, 0, null));
                if(describe)summary.add(new PreviewRecord(text,0,0));
            } else if (type == PNG) {
                require(length >= 8 && length <= 8L + MAX_PNG_BYTES && length <= input.remaining());
                final long width = input.u32(), height = input.u32();
                validateDimensions(width, height);
                images++; totalPixels += width * height;
                require(images <= MAX_IMAGES && totalPixels <= MAX_TOTAL_IMAGE_PIXELS);
                final int offset = input.position, pngLength = (int) length - 8;
                validatePng(wire, offset, pngLength, (int) width, (int) height);
                if (materialize) records.add(new Record(null, (int) width, (int) height, input.bytes(pngLength)));
                else input.skip(pngLength);
                if (i == ordinal) selected = new BorrowedImage(offset, pngLength, (int) width, (int) height);
                if(describe)summary.add(new PreviewRecord(null,(int)width,(int)height));
            } else throw new InvalidPackageException();
        }
        require(input.remaining() == 0);
        return new Parsed(materialize ? new Envelope(source,author,date,records,wire) : null,selected,
            describe?new Description(source,author,date,summary):null);
    }

    /** Explicit sender transformation; illegal Cc/surrogates still fail, without truncation. */
    public static Normalization normalizeSenderText(final String text) {
        require(text != null);
        final var result = new StringBuilder();
        for (int i = 0; i < text.length();) {
            final int codePoint = text.codePointAt(i);
            require(codePoint < 0xD800 || codePoint > 0xDFFF);
            i += Character.charCount(codePoint);
            if (codePoint == '\r') {
                if (i < text.length() && text.charAt(i) == '\n') i++;
                result.append('\n');
            } else if (isBidiControl(codePoint)) {
                result.append("\\u").append(Integer.toHexString(codePoint));
            } else {
                require(allowedCodePoint(codePoint));
                result.appendCodePoint(codePoint);
            }
        }
        final var normalized = result.toString();
        return new Normalization(normalized, !normalized.equals(text));
    }

    private static String readText(final Reader reader, final int max) {
        final long length = reader.u32();
        require(length <= max);
        return decodeText(reader.bytes((int) length));
    }

    private static byte[] encodeText(final String text, final int max) {
        require(text != null);
        // Every code unit takes at least one UTF-8 byte; reject before encoding/allocation.
        require(text.length() <= max);
        for (int i = 0; i < text.length();) {
            final int codePoint = text.codePointAt(i);
            require((codePoint < 0xD800 || codePoint > 0xDFFF) && allowedCodePoint(codePoint));
            i += Character.charCount(codePoint);
        }
        final var bytes = text.getBytes(StandardCharsets.UTF_8);
        require(bytes.length <= max);
        return bytes;
    }

    private static String decodeText(final byte[] bytes) {
        try {
            final var text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            for (int i = 0; i < text.length();) {
                final int codePoint = text.codePointAt(i);
                require(allowedCodePoint(codePoint));
                i += Character.charCount(codePoint);
            }
            return text;
        } catch (CharacterCodingException invalid) {
            throw new InvalidPackageException();
        }
    }

    private static boolean allowedCodePoint(final int codePoint) {
        return !isBidiControl(codePoint) && (Character.getType(codePoint) != Character.CONTROL
                || codePoint == '\n' || codePoint == '\t');
    }

    private static boolean isBidiControl(final int codePoint) {
        return (codePoint >= 0x202A && codePoint <= 0x202E)
                || (codePoint >= 0x2066 && codePoint <= 0x2069);
    }

    private static boolean validSource(final String source) {
        for (int i = 0; i < source.length();) {
            final int codePoint = source.codePointAt(i);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)
                    || Character.isISOControl(codePoint)) return false;
            i += Character.charCount(codePoint);
        }
        try {
            final var uri = new URI(source);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.isOpaque() || uri.getRawUserInfo() != null) return false;
            final var authority = uri.getRawAuthority();
            if (authority == null || authority.isEmpty() || authority.indexOf('@') >= 0) return false;
            final String host;
            final String port;
            if (authority.startsWith("[")) {
                final int close = authority.indexOf(']');
                if (close < 0) return false;
                host = authority.substring(0, close + 1);
                final var rest = authority.substring(close + 1);
                if (!rest.isEmpty() && !rest.startsWith(":")) return false;
                port = rest.isEmpty() ? null : rest.substring(1);
                if (new URI("http://" + host + "/").getHost() == null) return false;
            } else {
                final int colon = authority.indexOf(':');
                if (colon != authority.lastIndexOf(':')) return false;
                host = colon < 0 ? authority : authority.substring(0, colon);
                port = colon < 0 ? null : authority.substring(colon + 1);
                if (host.isEmpty() || host.indexOf('%') >= 0) return false;
                final var ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES);
                final var labels = ascii.endsWith(".") ? ascii.substring(0, ascii.length() - 1) : ascii;
                if (labels.isEmpty() || labels.length() > 253) return false;
                if (labels.matches("[0-9.]+") && labels.indexOf('.') >= 0) {
                    final var octets = labels.split("\\.", -1);
                    if (octets.length != 4) return false;
                    for (final var octet : octets) {
                        if (octet.isEmpty() || octet.length() > 3 || Integer.parseInt(octet) > 255) return false;
                    }
                }
            }
            if (port != null) {
                if (port.isEmpty()) return false;
                int value = 0;
                for (int i = 0; i < port.length(); i++) {
                    final char digit = port.charAt(i);
                    if (digit < '0' || digit > '9') return false;
                    value = value * 10 + digit - '0';
                    if (value > 65535) return false;
                }
            }
            return true;
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static void validateDimensions(final long width, final long height) {
        require(width >= 1 && width <= MAX_DIMENSION && height >= 1 && height <= MAX_DIMENSION);
        require(width * height <= MAX_IMAGE_PIXELS);
    }

    private static void validatePng(final byte[] png, final int width, final int height) {
        validatePng(png, 0, png.length, width, height);
    }
    private static void validatePng(final byte[] png, final int offset, final int size, final int width, final int height) {
        validateDimensions(width, height);
        require(size <= MAX_PNG_BYTES);
        final var input = new Reader(png, offset, size);
        require(Arrays.equals(input.bytes(8), PNG_SIGNATURE));
        boolean header = false;
        boolean data = false;
        while (input.remaining() > 0) {
            require(input.remaining() >= 12);
            final long length = input.u32();
            require(length <= input.remaining() - 8L);
            final int chunkStart = input.position;
            final int type = (int) input.u32();
            final int payloadStart = input.position;
            if (type == 0x49484452) { // IHDR
                require(!header && !data && chunkStart == offset + 12 && length == 13);
                require(input.u32() == width && input.u32() == height);
                require(input.u8() == 8);
                final int color = input.u8();
                require((color == 2 || color == 6) && input.u8() == 0
                        && input.u8() == 0 && input.u8() == 0);
                header = true;
            } else if (type == 0x49444154) { // IDAT; only adjacent IDAT can follow it.
                require(header);
                input.skip((int) length);
                data = true;
            } else if (type == 0x49454E44) { // IEND
                require(header && data && length == 0);
            } else {
                throw new InvalidPackageException();
            }
            final var crc = new CRC32();
            crc.update(png, chunkStart, 4 + (int) length);
            require(input.position == payloadStart + length && input.u32() == crc.getValue());
            if (type == 0x49454E44) {
                require(input.remaining() == 0);
                return;
            }
        }
        throw new InvalidPackageException();
    }

    private static final class Reader {
        private final byte[] bytes;
        private int position;
        private final int end;

        private Reader(final byte[] bytes) { this(bytes, 0, bytes.length); }
        private Reader(final byte[] bytes, final int offset, final int length) {
            require(offset >= 0 && length >= 0 && offset <= bytes.length - length);
            this.bytes = bytes; position = offset; end = offset + length;
        }
        private int remaining() { return end - position; }
        private int u8() { require(remaining() >= 1); return bytes[position++] & 0xFF; }
        private int u16() { return (u8() << 8) | u8(); }
        private long u32() { return ((long) u16() << 16) | u16(); }
        private void skip(final int length) { require(length >= 0 && length <= remaining()); position += length; }
        private byte[] bytes(final int length) {
            require(length >= 0 && length <= remaining());
            final var result = Arrays.copyOfRange(bytes, position, position + length);
            position += length;
            return result;
        }
    }

    private static void write16(final ByteArrayOutputStream output, final int value) {
        output.write(value >>> 8);
        output.write(value);
    }

    private static void write32(final ByteArrayOutputStream output, final long value) {
        write16(output, (int) (value >>> 16));
        write16(output, (int) value);
    }

    private static void writeBytes(final ByteArrayOutputStream output, final byte[] bytes) {
        write32(output, bytes.length);
        output.write(bytes, 0, bytes.length);
    }

    private static void require(final boolean condition) {
        if (!condition) throw new InvalidPackageException();
    }

    private SelectedPostCodec() { }
}
