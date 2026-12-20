package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.zip.CRC32;

/**
 * Quarantine-only byte structure checks. No platform decoder, pixel validity,
 * Android JPEG compatibility, scan admission, owned-worker or publication authority.
 * Selected envelope fields are checked; full JPEG coding/entropy conformance is not.
 */
public final class SelectedPostRaster {
    enum Format { PNG, JPEG_BASELINE, JPEG_PROGRESSIVE }
    enum Failure { MALFORMED, UNSUPPORTED, LIMIT }

    static final class Refused extends IOException {
        private final Failure reason;
        private Refused(Failure reason) { super("Raster structure refused: " + reason); this.reason = reason; }
        Failure reason() { return reason; }
    }

    /** Identity of inspected bytes, not an admitted source or valid pixel image. */
    public static final class Structure {
        private final Format format;
        private final int width, height, encodedWidth, encodedHeight, length;
        private final byte[] digest;
        private Structure(Format format, Dimensions dimensions, byte[] bytes, BooleanSupplier cancelled)
                throws IOException {
            this.format = format; encodedWidth=dimensions.width; encodedHeight=dimensions.height;
            final boolean quarterTurn=dimensions.orientation>=5;
            width=quarterTurn?encodedHeight:encodedWidth; height=quarterTurn?encodedWidth:encodedHeight;
            length = bytes.length;
            final MessageDigest hash;
            try { hash = MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException unavailable) { throw new IOException("SHA-256 unavailable", unavailable); }
            for (int offset = 0; offset < bytes.length; offset += 65536) {
                check(cancelled); hash.update(bytes, offset, Math.min(65536, bytes.length - offset));
            }
            digest = hash.digest();
        }
        Format format() { return format; }
        public int width() { return width; }
        public int height() { return height; }
        /** Encoded SOF dimensions for entropy validation; display dimensions include EXIF orientation. */
        public int encodedWidth() { return encodedWidth; }
        public int encodedHeight() { return encodedHeight; }
        int length() { return length; }
        byte[] sha256() { return digest.clone(); }
    }

    private static final byte[] PNG_SIGNATURE = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};

    /** Declared MIME and signature must agree. Neither filename nor URL supplies identity. */
    public static Structure inspectSource(byte[] source, String mime, BooleanSupplier cancelled) throws IOException {
        final var bytes = copy(source, cancelled);
        final Dimensions dimensions;
        final Format format;
        if ("image/png".equals(mime)) {
            dimensions = png(bytes, false, null, cancelled); format = Format.PNG;
        } else if ("image/jpeg".equals(mime)) {
            dimensions = jpeg(bytes, cancelled); format = dimensions.progressive ? Format.JPEG_PROGRESSIVE : Format.JPEG_BASELINE;
        } else throw refused(Failure.UNSUPPORTED);
        final var result = new Structure(format, dimensions, bytes, cancelled);
        check(cancelled); return result;
    }

    /** Quarantine-only envelope/dimension check on a private non-escaping buffer.
     * Runs the exact same PNG/JPEG structural rules without cloning or redundant hashing. */
    static int[] inspectOwnedDimensions(byte[] owned, String mime, BooleanSupplier cancelled) throws IOException {
        Objects.requireNonNull(cancelled); check(cancelled);
        require(owned != null && owned.length > 0);
        if (owned.length > SelectedPostCodec.MAX_PNG_BYTES) throw refused(Failure.LIMIT);
        final Dimensions dimensions;
        if ("image/png".equals(mime)) dimensions = png(owned, false, null, cancelled);
        else if ("image/jpeg".equals(mime)) dimensions = jpeg(owned, cancelled);
        else throw refused(Failure.UNSUPPORTED);
        check(cancelled);
        final boolean quarterTurn = dimensions.orientation >= 5;
        return new int[]{quarterTurn ? dimensions.height : dimensions.width,
                quarterTurn ? dimensions.width : dimensions.height};
    }

    /**
     * Envelope pass ONLY on a future Android encoder's fresh-pixel output. The caller
     * still owes provenance, successful actual decode/draw/encode, ownership and scanning.
     * Passing original PNG bytes here does not establish sanitization. This pure helper
     * cannot authenticate encoder provenance and its Record remains an envelope only.
     */
    public static SelectedPostCodec.Record canonicalizeFreshEncoderPng(byte[] fresh, int width, int height,
                                                               BooleanSupplier cancelled) throws IOException {
        dimensions(width, height);
        final var bytes = copy(fresh, cancelled);
        final var output = new ByteArrayOutputStream(bytes.length);
        final var observed = png(bytes, true, output, cancelled);
        require(observed.width == width && observed.height == height);
        check(cancelled);
        // Existing codec owns canonical record framing and byte/pixel arithmetic.
        final var record = SelectedPostCodec.png(width, height, output.toByteArray());
        check(cancelled); return record;
    }

    private static final class Dimensions {
        final int width, height, orientation; final boolean progressive;
        Dimensions(int width, int height, boolean progressive) {
            this(width,height,progressive,1);
        }
        Dimensions(int width,int height,boolean progressive,int orientation) {
            this.width = width; this.height = height; this.progressive = progressive; this.orientation=orientation;
        }
    }

    private static Dimensions png(byte[] bytes, boolean fresh, ByteArrayOutputStream output,
                                  BooleanSupplier cancelled) throws IOException {
        final var in = new Reader(bytes);
        require(in.remaining() >= 8 && Arrays.equals(in.bytes(8), PNG_SIGNATURE));
        if (output != null) output.write(PNG_SIGNATURE, 0, 8);
        int width = 0, height = 0, depth = 0, color = -1, paletteEntries = 0;
        boolean header = false, palette = false, transparency = false, data = false, dataEnded = false;
        long dataBytes = 0;
        while (in.remaining() != 0) {
            check(cancelled);
            final int start = in.position;
            require(in.remaining() >= 12);
            final long length = in.u32();
            require(length <= in.remaining() - 8L);
            final int typeStart = in.position;
            final int type = (int) in.u32();
            for (int i = 0; i < 4; i++) {
                final int c = bytes[typeStart + i] & 255;
                require((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z'));
            }
            require((bytes[typeStart + 2] & 32) == 0); // Reserved PNG chunk-name bit.
            final int body = in.position;
            final int end = body + (int) length;
            final var crc = new CRC32();
            for (int offset = typeStart; offset < end; offset += 65536) {
                check(cancelled); crc.update(bytes, offset, Math.min(65536, end - offset));
            }
            in.position = end;
            require(in.u32() == crc.getValue()); // Also validate discarded ancillary chunks.
            final var chunk = new Reader(bytes, body, end);
            if (!header) require(type == 0x49484452);
            if (type == 0x6163544c || type == 0x6663544c || type == 0x66644154)
                throw refused(Failure.UNSUPPORTED); // acTL/fcTL/fdAT: never take an animation frame.
            if (data && type != 0x49444154) dataEnded = true;
            boolean keep = false;
            switch (type) {
                case 0x49484452: // IHDR
                    require(!header && start == 8 && length == 13);
                    final long w = chunk.u32(), h = chunk.u32(); dimensions(w, h);
                    width = (int) w; height = (int) h;
                    depth = chunk.u8(); color = chunk.u8();
                    require(legalDepth(depth, color) && chunk.u8() == 0 && chunk.u8() == 0);
                    final int interlace = chunk.u8(); require(interlace == 0 || interlace == 1);
                    if (fresh) require(depth == 8 && (color == 2 || color == 6) && interlace == 0);
                    header = true; keep = true; break;
                case 0x504c5445: // PLTE
                    require(!fresh && !palette && !data && !transparency && color != 0 && color != 4
                            && length > 0 && length <= 768 && length % 3 == 0);
                    paletteEntries = (int) length / 3;
                    if (color == 3) require(paletteEntries <= (1 << depth));
                    palette = true; break;
                case 0x74524e53: // tRNS affects pixels; stripping it from RGB would lose transparency.
                    require(!fresh && !transparency && !data);
                    require((color == 0 && length == 2) || (color == 2 && length == 6)
                            || (color == 3 && palette && length > 0 && length <= paletteEntries));
                    transparency = true; break;
                case 0x49444154: // IDAT
                    require(!dataEnded && (color != 3 || palette));
                    data = true; dataBytes += length; keep = true; break;
                case 0x49454e44: // IEND
                    require(data && dataBytes > 0 && length == 0 && in.remaining() == 0);
                    if (output != null) output.write(bytes, start, in.position - start);
                    check(cancelled); return new Dimensions(width, height, false);
                default:
                    if ((bytes[typeStart] & 32) == 0) throw refused(Failure.UNSUPPORTED);
                    // Bounded ancillary bytes are never interpreted/inflated or copied to fresh output.
            }
            if (keep && output != null) output.write(bytes, start, in.position - start);
        }
        throw refused(Failure.MALFORMED);
    }

    /** Only IFD0's inline SHORT orientation affects display dimensions. No offset graph,
     * thumbnails, strings or other metadata are interpreted or carried into output. */
    private static int exifOrientation(byte[] bytes,int start,int end,BooleanSupplier cancelled) throws IOException {
        require(end-start>=8);
        final boolean little=bytes[start]=='I' && bytes[start+1]=='I';
        require(little || (bytes[start]=='M' && bytes[start+1]=='M'));
        final var tiff=java.nio.ByteBuffer.wrap(bytes,start,end-start).slice()
                .order(little?java.nio.ByteOrder.LITTLE_ENDIAN:java.nio.ByteOrder.BIG_ENDIAN);
        require((tiff.getShort(2)&65535)==42);
        final long offset=Integer.toUnsignedLong(tiff.getInt(4));
        require(offset>=8 && offset<=tiff.limit()-2L);
        final int count=tiff.getShort((int)offset)&65535;
        require(offset+2L+12L*count+4L<=tiff.limit());
        int orientation=1;boolean found=false;
        for(int i=0;i<count;i++) {
            check(cancelled);final int entry=(int)offset+2+12*i;
            if((tiff.getShort(entry)&65535)!=0x0112)continue;
            require(!found && (tiff.getShort(entry+2)&65535)==3 && tiff.getInt(entry+4)==1);
            orientation=tiff.getShort(entry+8)&65535;require(orientation>=1 && orientation<=8);found=true;
        }
        return orientation;
    }

    private static boolean legalDepth(int depth, int color) {
        switch (color) {
            case 0: return depth == 1 || depth == 2 || depth == 4 || depth == 8 || depth == 16;
            case 2: case 4: case 6: return depth == 8 || depth == 16;
            case 3: return depth == 1 || depth == 2 || depth == 4 || depth == 8;
            default: return false;
        }
    }

    /** Huffman 8bit SOF0/SOF2 structure only; other coding processes are unsupported. */
    private static Dimensions jpeg(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        final var in = new Reader(bytes);
        require(in.u8() == 255 && in.u8() == 0xd8);
        int width = 0, height = 0, components = 0, restartInterval = 0, orientation=1;
        boolean exif=false;
        boolean frame = false, scan = false, progressive = false;
        final var ids = new boolean[256]; final var seen = new boolean[256];
        final var quantFor = new int[256]; final var quant = new boolean[4]; final var quantPrecision = new int[4];
        final var huffman = new boolean[2][4];
        while (in.remaining() > 0) {
            check(cancelled);
            require(in.u8() == 255);
            int marker = in.u8();
            while (marker == 255) { check(cancelled); marker = in.u8(); }
            require(marker != 0 && marker != 0xd8 && !(marker >= 0xd0 && marker <= 0xd7));
            if (marker == 0xd9) {
                require(frame && scan && in.remaining() == 0);
                for (int i = 0; i < ids.length; i++) require(!ids[i] || seen[i]);
                return new Dimensions(width, height, progressive,orientation);
            }
            if (!(marker == 0xc0 || marker == 0xc2 || marker == 0xc4 || marker == 0xdb
                    || marker == 0xdd || marker == 0xda || marker == 0xfe || (marker >= 0xe0 && marker <= 0xef)))
                throw refused(Failure.UNSUPPORTED);
            final int length = in.u16(); require(length >= 2 && length - 2 <= in.remaining());
            final int end = in.position + length - 2;
            final var segment = new Reader(bytes, in.position, end); in.position = end;
            if(marker==0xe1 && end-segment.position>=6
                    && bytes[segment.position]=='E' && bytes[segment.position+1]=='x'
                    && bytes[segment.position+2]=='i' && bytes[segment.position+3]=='f'
                    && bytes[segment.position+4]==0 && bytes[segment.position+5]==0) {
                require(!exif);exif=true;
                orientation=exifOrientation(bytes,segment.position+6,end,cancelled);
            }
            if (marker == 0xe2 && segment.remaining() >= 4 && segment.u32() == 0x4d504600L)
                throw refused(Failure.UNSUPPORTED); // APP2 MPF/MPO is a multi-picture source.
            if (marker == 0xc0 || marker == 0xc2) {
                require(!frame && !scan); progressive = marker == 0xc2;
                if (segment.u8() != 8) throw refused(Failure.UNSUPPORTED);
                height = segment.u16(); width = segment.u16(); dimensions(width, height);
                components = segment.u8();
                if (components != 1 && components != 3) throw refused(Failure.UNSUPPORTED);
                require(segment.remaining() == components * 3);
                int samples = 0;
                for (int i = 0; i < components; i++) {
                    final int id = segment.u8(), sampling = segment.u8(), q = segment.u8();
                    final int horizontal = sampling >> 4, vertical = sampling & 15;
                    require(!ids[id] && horizontal >= 1 && horizontal <= 4 && vertical >= 1 && vertical <= 4 && q < 4);
                    samples += horizontal * vertical; ids[id] = true; quantFor[id] = q;
                }
                require(samples <= 10); frame = true;
            } else if (marker == 0xdb) {
                require(segment.remaining() > 0);
                while (segment.remaining() > 0) {
                    check(cancelled); final int table = segment.u8();
                    require((table >> 4) <= 1 && (table & 15) < 4);
                    final int precision = table >> 4;
                    for (int i = 0; i < 64; i++) require((precision == 0 ? segment.u8() : segment.u16()) != 0);
                    quant[table & 15] = true; quantPrecision[table & 15] = precision;
                }
            } else if (marker == 0xc4) {
                require(segment.remaining() > 0);
                while (segment.remaining() > 0) {
                    check(cancelled); final int table = segment.u8(); require((table >> 4) < 2 && (table & 15) < 4);
                    int count = 0, slots = 1;
                    for (int i = 0; i < 16; i++) {
                        final int n = segment.u8(); count += n; slots = slots * 2 - n; require(slots >= 0);
                    }
                    require(count > 0 && count <= 256); segment.skip(count); huffman[table >> 4][table & 15] = true;
                }
            } else if (marker == 0xdd) {
                require(segment.remaining() == 2); restartInterval = segment.u16();
            } else if (marker == 0xda) {
                require(frame);
                final int count = segment.u8(); require(count >= 1 && count <= components && segment.remaining() == count * 2 + 3);
                final var scanIds = new boolean[256]; final var tables = new int[256];
                for (int i = 0; i < count; i++) {
                    final int id = segment.u8(), table = segment.u8();
                    require(ids[id] && !scanIds[id] && (table >> 4) < 4 && (table & 15) < 4 && quant[quantFor[id]]);
                    require(progressive || (!seen[id] && quantPrecision[quantFor[id]] == 0));
                    scanIds[id] = true; tables[id] = table; seen[id] = true;
                }
                final int first = segment.u8(), last = segment.u8(), approximation = segment.u8();
                if (progressive) {
                    require(first <= last && last <= 63 && (first != 0 || last == 0) && (first == 0 || count == 1));
                    final int high = approximation >> 4, low = approximation & 15;
                    require(high <= 13 && low <= 13 && (high == 0 || high == low + 1));
                } else require(first == 0 && last == 63 && approximation == 0);
                for (int id = 0; id < scanIds.length; id++) if (scanIds[id]) {
                    if (!progressive || (first == 0 && (approximation >> 4) == 0)) require(huffman[0][tables[id] >> 4]);
                    if (!progressive || first > 0) require(huffman[1][tables[id] & 15]);
                }
                entropy(in, restartInterval, cancelled); scan = true;
            }
        }
        throw refused(Failure.MALFORMED);
    }

    private static void entropy(Reader in, int restartInterval, BooleanSupplier cancelled) throws IOException {
        boolean payload = false; int nextRestart = 0;
        while (in.remaining() > 0) {
            if ((in.position & 4095) == 0) check(cancelled);
            if (in.u8() != 255) { payload = true; continue; }
            final int start = in.position - 1;
            int marker = in.u8();
            if (marker == 0) { payload = true; continue; }
            while (marker == 255) { check(cancelled); marker = in.u8(); }
            require(marker != 0);
            if (marker >= 0xd0 && marker <= 0xd7) {
                require(payload && restartInterval != 0 && marker == 0xd0 + nextRestart);
                nextRestart = (nextRestart + 1) & 7; continue;
            }
            require(payload); in.position = start; return;
        }
        throw refused(Failure.MALFORMED);
    }

    private static byte[] copy(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        Objects.requireNonNull(cancelled); check(cancelled);
        require(bytes != null && bytes.length > 0);
        if (bytes.length > SelectedPostCodec.MAX_PNG_BYTES) throw refused(Failure.LIMIT);
        final var copy = bytes.clone(); check(cancelled); return copy;
    }
    private static void dimensions(long width, long height) throws Refused {
        require(width > 0 && height > 0);
        if (width > SelectedPostCodec.MAX_DIMENSION || height > SelectedPostCodec.MAX_DIMENSION
                || width * height > SelectedPostCodec.MAX_IMAGE_PIXELS) throw refused(Failure.LIMIT);
    }
    private static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
    }
    private static void require(boolean valid) throws Refused { if (!valid) throw refused(Failure.MALFORMED); }
    private static Refused refused(Failure reason) { return new Refused(reason); }

    private static final class Reader {
        final byte[] bytes; final int end; int position;
        Reader(byte[] bytes) { this(bytes, 0, bytes.length); }
        Reader(byte[] bytes, int start, int end) { this.bytes = bytes; position = start; this.end = end; }
        int remaining() { return end - position; }
        int u8() throws Refused { require(remaining() >= 1); return bytes[position++] & 255; }
        int u16() throws Refused { return (u8() << 8) | u8(); }
        long u32() throws Refused { return ((long) u16() << 16) | u16(); }
        void skip(int length) throws Refused { require(length >= 0 && length <= remaining()); position += length; }
        byte[] bytes(int length) throws Refused {
            require(length >= 0 && length <= remaining()); final var result = Arrays.copyOfRange(bytes, position, position + length);
            position += length; return result;
        }
    }
    private SelectedPostRaster() { }
}
