package crypto.crab.app.purl.ui.web;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/** Test-only deterministic S4 extraction fixtures with exact archive and raster boundaries. */
final class ExtractLargeFixture {
    static final String SENTINEL_FONT = "S4_UNSELECTED_FONT_SENTINEL";
    static final String SENTINEL_PNG = "S4_UNSELECTED_PNG_SENTINEL";
    static final String SENTINEL_MARKER_META = "S4_MARKER_ANC_META";
    static final String PARA_1 = "Alpha extraction paragraph";
    static final String PARA_2 = "Omega untouched paragraph";
    private ExtractLargeFixture() {}

    /** Exact mib MiB MHT containing two paragraphs, repeated marker PNG references,
     * a baseline JPEG, an unselected sentinel PNG, a video omission, and font padding. */
    static void write(OutputStream output, int mib) throws IOException {
        var mime = Base64.getMimeEncoder(76, new byte[]{13, 10});
        var prefix = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4TEST\r\n\r\n"
                + "--S4TEST\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/page\r\n\r\n"
                + "<!doctype html><html><head><title>S4-" + mib + "</title></head><body>"
                + "<p>" + PARA_1 + "</p><p>" + PARA_2 + "</p>"
                + "<img src='cid:marker'><img src='https://example.invalid/marker.png'>"
                + "<img src='cid:photo'><img src='cid:unused'>"
                + "<video src='https://missing.invalid/video'>Ignored video fallback</video>"
                + "<!--" + ("x".repeat(1000) + "\r\n").repeat(40) + "-->"
                + "</body></html>"
                + "\r\n--S4TEST\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\n"
                + "Content-ID: <marker>\r\nContent-Location: marker.png\r\n\r\n"
                + mime.encodeToString(markerPng())
                + "\r\n--S4TEST\r\nContent-Type: image/jpeg\r\nContent-Transfer-Encoding: base64\r\n"
                + "Content-ID: <photo>\r\nContent-Location: photo.jpg\r\n\r\n"
                + mime.encodeToString(jpeg())
                + "\r\n--S4TEST\r\nContent-Type: font/woff\r\nContent-Transfer-Encoding: binary\r\n"
                + "Content-ID: <pad>\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
        var tail = ("\r\n--S4TEST\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\n"
                + "Content-ID: <unused>\r\nContent-Location: unused.png\r\n\r\n"
                + mime.encodeToString(unusedPng())
                + "\r\n--S4TEST--\r\n").getBytes(StandardCharsets.US_ASCII);
        int remaining = mib * 1024 * 1024 - prefix.length - tail.length;
        if (remaining < 0) throw new IOException("Target MiB too small for fixture");
        output.write(prefix);
        byte[] line = (SENTINEL_FONT + "_".repeat(1024 - SENTINEL_FONT.length() - 1) + "\n").getBytes(StandardCharsets.US_ASCII);
        byte[] chunk = new byte[32768];
        for (int off = 0; off < chunk.length; off += line.length)
            System.arraycopy(line, 0, chunk, off, Math.min(line.length, chunk.length - off));
        for (int n = remaining; n > 0; n -= chunk.length) output.write(chunk, 0, Math.min(n, chunk.length));
        output.write(tail);
    }

    /** MHT containing one valid PNG of exact rasterBytes (4 MiB or 4 MiB + 1). */
    static void writeRasterBoundary(OutputStream output, int rasterBytes) throws IOException {
        var prefix = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4BOUND\r\n\r\n"
                + "--S4BOUND\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/bound\r\n\r\n"
                + "<!doctype html><html><body><p>Boundary text</p><img src='cid:bound'></body></html>"
                + "\r\n--S4BOUND\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: binary\r\n"
                + "Content-ID: <bound>\r\nContent-Location: bound.png\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
        var tail = "\r\n--S4BOUND--\r\n".getBytes(StandardCharsets.US_ASCII);
        output.write(prefix);
        output.write(exactPngBytes(rasterBytes, "S4_BOUNDARY"));
        output.write(tail);
    }

    /** MHT containing exact count paragraph entries (512 or 513). */
    static void writeEntries(OutputStream output, int count) throws IOException {
        var body = new StringBuilder("<!doctype html><html><body>");
        for (int i = 0; i < count; i++) body.append("<p>E").append(i).append("</p>");
        body.append("</body></html>");
        var wire = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4ENT\r\n\r\n"
                + "--S4ENT\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/ent\r\n\r\n"
                + body + "\r\n--S4ENT--\r\n").getBytes(StandardCharsets.US_ASCII);
        output.write(wire);
    }

    /** MHT with near-ceiling inline data: PNG (1.5M raw bytes -> 2,000,000 base64 chars inside 2 MiB HTML limit). */
    static void writeInlineNearCeiling(OutputStream output) throws IOException {
        byte[] inlinePng = exactPngBytes(1_500_000, "S4_INLINE");
        String b64 = Base64.getEncoder().encodeToString(inlinePng);
        var wire = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4INL\r\n\r\n"
                + "--S4INL\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/inl\r\n\r\n"
                + "<!doctype html><html><body><p>Inline near ceiling</p><img src='data:image/png;base64,"
                + b64 + "'></body></html>\r\n--S4INL--\r\n").getBytes(StandardCharsets.US_ASCII);
        output.write(wire);
    }

    /** Malformed (2.0) or repeated (1.0 twice) MIME-Version MHT with one valid raster part. */
    static byte[] mimeVersionMht(boolean repeated) throws IOException {
        String header = repeated
                ? "MIME-Version: 1.0\r\nMIME-Version: 1.0\r\n"
                : "MIME-Version: 2.0\r\n";
        String b64 = Base64.getMimeEncoder(76, new byte[]{13, 10}).encodeToString(exactPngBytes(128, "S4_MV"));
        return (header + "Content-Type: multipart/related; boundary=S4MV\r\n\r\n"
                + "--S4MV\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/mv\r\n\r\n"
                + "<!doctype html><html><body><p>Mime version</p><img src='cid:pic'></body></html>"
                + "\r\n--S4MV\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <pic>\r\n\r\n"
                + b64 + "\r\n--S4MV--\r\n").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] randomOpaquePng(int width, int height, long seed) throws IOException {
        int[] pixels = new int[width * height];
        var rng = new java.util.Random(seed);
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xff000000 | rng.nextInt(1 << 24);
        var bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        try {
            var out = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("PNG compress failed");
            return out.toByteArray();
        } finally { bitmap.recycle(); }
    }

    /** MHT with 6 repeated references to a ~3.4 MiB random PNG plus 1 tuned helper PNG so
     * k repeated copies overflow 16 MiB while (k-1) copies + helper sit ~100 KiB under 16 MiB
     * for exact 16 MiB / 16 MiB+1 boundary verification via text records. */
    static void writeOverflowFixture(OutputStream output) throws IOException {
        final int side = 992;
        byte[] big = randomOpaquePng(side, side, 101L);
        int baseCopies = (int) (16_470_000L / big.length);
        long targetFit = 16_670_000L - (long) baseCopies * big.length;
        int fitH = (int) Math.max(16, Math.min(side, Math.round((double) targetFit / big.length * side)));
        byte[] fit = randomOpaquePng(side, fitH, 202L);
        for (int pass = 0; pass < 3; pass++) {
            long total = (long) baseCopies * big.length + fit.length;
            if (total >= 16_580_000L && total <= 16_740_000L) break;
            fitH = (int) Math.max(16, Math.min(side, Math.round((double) targetFit / fit.length * fitH)));
            fit = randomOpaquePng(side, fitH, 202L + pass + 1);
        }
        var html = new StringBuilder("<!doctype html><html><body><p>pad</p>");
        for (int i = 0; i < 6; i++) html.append("<img src='cid:big'>");
        html.append("<img src='cid:fit'></body></html>");
        var head = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=S4OVF\r\n\r\n"
                + "--S4OVF\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/ovf\r\n\r\n"
                + html
                + "\r\n--S4OVF\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <big>\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        var mid = ("\r\n--S4OVF\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <fit>\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        var tail = "\r\n--S4OVF--\r\n".getBytes(StandardCharsets.US_ASCII);
        output.write(head);
        output.write(big);
        output.write(mid);
        output.write(fit);
        output.write(tail);
    }

    /** 64x64 4-quadrant RGBA PNG (RED/GREEN/BLUE/WHITE) with a 40 KiB ancillary tEXt chunk
     * so source reading spans multiple authenticated 32 KiB frames and canonicalization strips tEXt. */
    static byte[] markerPng() throws IOException {
        return quadrantPng(64, 40_000, SENTINEL_MARKER_META);
    }

    /** Unselected 64x64 solid MAGENTA PNG carrying SENTINEL_PNG in an ancillary chunk. */
    static byte[] unusedPng() throws IOException {
        var idat = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(idat)) {
            byte[] row = new byte[64 * 4];
            for (int x = 0; x < 64; x++) {
                row[x * 4] = (byte) 255; row[x * 4 + 1] = 0; row[x * 4 + 2] = (byte) 255; row[x * 4 + 3] = (byte) 255;
            }
            for (int y = 0; y < 64; y++) { z.write(0); z.write(row); }
        }
        return assemblePng(64, 64, idat.toByteArray(), 40_000, SENTINEL_PNG);
    }

    /** 32x16 baseline JPEG (solid CYAN) encoded by Android Bitmap.compress. */
    static byte[] jpeg() throws IOException {
        var bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.CYAN);
            var out = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException("JPEG compress failed");
            return out.toByteArray();
        } finally { bitmap.recycle(); }
    }

    /** 2x2 4-color PNG padded via ancillary tEXt chunk to exact totalBytes. */
    static byte[] exactPngBytes(int totalBytes, String tag) throws IOException {
        var idat = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(idat)) {
            z.write(new byte[]{0, (byte) 255, 0, 0, (byte) 255, 0, (byte) 255, 0, (byte) 255});
            z.write(new byte[]{0, 0, 0, (byte) 255, (byte) 255, (byte) 255, (byte) 255, (byte) 255, (byte) 255});
        }
        byte[] idatBytes = idat.toByteArray();
        int baseLen = 8 + (12 + 13) + (12 + idatBytes.length) + 12;
        int dataLen = totalBytes - baseLen - 12;
        if (dataLen < tag.length() + 1) throw new IOException("Target PNG size too small");
        byte[] result = assemblePng(2, 2, idatBytes, dataLen, tag);
        if (result.length != totalBytes) throw new IOException("PNG size mismatch " + result.length);
        return result;
    }

    private static byte[] quadrantPng(int side, int textDataLen, String tag) throws IOException {
        int half = side / 2;
        var idat = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(idat)) {
            byte[] row = new byte[side * 4];
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) {
                    int r, g, b;
                    if (y < half && x < half) { r = 255; g = 0; b = 0; }
                    else if (y < half) { r = 0; g = 255; b = 0; }
                    else if (x < half) { r = 0; g = 0; b = 255; }
                    else { r = 255; g = 255; b = 255; }
                    row[x * 4] = (byte) r; row[x * 4 + 1] = (byte) g; row[x * 4 + 2] = (byte) b; row[x * 4 + 3] = (byte) 255;
                }
                z.write(0); z.write(row);
            }
        }
        return assemblePng(side, side, idat.toByteArray(), textDataLen, tag);
    }

    private static byte[] assemblePng(int width, int height, byte[] idat, int textDataLen, String tag) throws IOException {
        var out = new ByteArrayOutputStream(idat.length + textDataLen + 96);
        var d = new DataOutputStream(out);
        d.writeLong(0x89504e470d0a1a0aL);
        var ihdr = new ByteArrayOutputStream(13);
        var h = new DataOutputStream(ihdr);
        h.writeInt(width); h.writeInt(height); h.write(new byte[]{8, 6, 0, 0, 0});
        chunk(d, "IHDR", ihdr.toByteArray());
        chunk(d, "IDAT", idat);
        if (textDataLen > 0) {
            byte[] tagBytes = tag.getBytes(StandardCharsets.US_ASCII);
            byte[] text = new byte[textDataLen];
            Arrays.fill(text, (byte) 'M');
            System.arraycopy(tagBytes, 0, text, 0, tagBytes.length);
            text[tagBytes.length] = 0;
            chunk(d, "tEXt", text);
        }
        chunk(d, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(DataOutputStream out, String name, byte[] data) throws IOException {
        byte[] tag = name.getBytes(StandardCharsets.US_ASCII);
        var crc = new CRC32(); crc.update(tag); crc.update(data);
        out.writeInt(data.length); out.write(tag); out.write(data); out.writeInt((int) crc.getValue());
    }
}
