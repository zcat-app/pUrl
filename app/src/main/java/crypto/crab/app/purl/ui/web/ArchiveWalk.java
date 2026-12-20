package crypto.crab.app.purl.ui.web;

import org.apache.james.mime4j.stream.MimeTokenStream;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static crypto.crab.app.purl.ui.web.ArchiveDocument.*;

/** Per-parse counters and scratch. A failed walk never transfers a usable index. */
final class ArchiveWalk {
    enum Mode { BROWSER, VALIDATE, STORE, MIGRATED_STORE, SELECT_STORE, LEGACY_RAW, LEGACY_SELECTED, LEGACY_VALIDATE }
    final Mode mode;
    final BooleanSupplier cancelled;
    final int inputLimit, decodedLimit;
    final List<byte[]> hashes = new ArrayList<>();
    private final OutputStream store;
    private final MessageDigest chunk = sha256();
    private final byte[] scratch = new byte[4096];
    int decoded, stored;

    ArchiveWalk(Mode mode, int inputLimit, int decodedLimit, OutputStream store, BooleanSupplier cancelled) {
        if (decodedLimit < 1 || decodedLimit > inputLimit) throw new IllegalArgumentException("Decoded limit");
        this.mode = mode;
        this.inputLimit = inputLimit;
        this.decodedLimit = decodedLimit;
        this.store = store;
        this.cancelled = cancelled;
    }

    static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    /** Count/hash only the first pass, before any buffering, sniffing or MIME read-ahead. */
    final class Wire extends InputStream {
        private final InputStream source;
        final MessageDigest digest = sha256();
        private final byte[] single = new byte[1];
        int bytes;
        private boolean eof;
        Wire(InputStream source) { this.source = source; }
        @Override public int read() throws IOException {
            return read(single, 0, 1) == -1 ? -1 : single[0] & 255;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (eof) return -1;
            check(cancelled);
            int want = Math.min(inputLimit - bytes + 1, len);
            int n = source.read(b, off, want);
            check(cancelled);
            if (n == -1) { eof = true; return -1; }
            if (n <= 0 || n > want) throw new IOException("Invalid archive read");
            if (n > inputLimit - bytes) throw new Limit("Input byte limit");
            digest.update(b, off, n);
            bytes += n;
            return n;
        }
    }

    boolean validating() { return mode == Mode.VALIDATE || mode == Mode.LEGACY_VALIDATE; }
    boolean checksMimeVersion() { return validating() || mode == Mode.SELECT_STORE; }

    void body(Part part, boolean root, String encoding, MimeTokenStream mime) throws IOException {
        boolean html = "text/html".equals(part.mimeType);
        boolean legacy = mode == Mode.LEGACY_RAW || mode == Mode.LEGACY_SELECTED;
        // Existing B-4 and receipt validation never decoded non-HTML resources.
        // Preserve that admission contract, including MIME4J's treatment of padding
        // in retained bodies. Newly composed stores and large walks verify every tail.
        boolean ordinary = mode == Mode.LEGACY_VALIDATE || mode == Mode.BROWSER && inputLimit == INPUT_LIMIT;
        if (ordinary && !html) return;
        boolean keep = legacy || root && html && !validating();
        boolean spool = (mode == Mode.STORE || mode == Mode.MIGRATED_STORE) && !root && supportedResource(part.mimeType);
        boolean rasterCandidate = mode == Mode.SELECT_STORE && !root
                && ("image/png".equals(part.mimeType) || "image/jpeg".equals(part.mimeType));
        int limit = decodedLimit - decoded;
        if (html) limit = Math.min(limit, HTML_LIMIT);
        if (mode == Mode.LEGACY_SELECTED && ("image/png".equals(part.mimeType) || "image/jpeg".equals(part.mimeType)))
            limit = Math.min(limit, 4 * 1024 * 1024);
        if (spool) part.offset = stored;
        if (rasterCandidate) {
            var buffer = new BoundedRasterBuffer(SelectedPostSource.RASTER_BYTE_LIMIT);
            try {
                if ("quoted-printable".equals(encoding)) {
                    part.length = decodeQuotedPrintable(mime.getInputStream(), scratch, cancelled, limit, buffer, true);
                } else {
                    InputStream body = "base64".equals(encoding) ? new ArchiveBase64(mime.getInputStream()) : mime.getInputStream();
                    part.length = copyToSink(body, buffer, limit);
                }
                if (!buffer.overflowed && part.length > 0) {
                    byte[] candidate = buffer.take();
                    try {
                        int[] dims = SelectedPostRaster.inspectOwnedDimensions(candidate, part.mimeType, cancelled);
                        part.width = dims[0];
                        part.height = dims[1];
                        part.offset = stored;
                        append(candidate, 0, candidate.length);
                    } catch (SelectedPostRaster.Refused unsupported) {
                        part.offset = -1;
                        part.width = 0;
                        part.height = 0;
                    } finally { java.util.Arrays.fill(candidate, (byte) 0); }
                }
            } finally { buffer.scrub(); }
        } else if (mode == Mode.MIGRATED_STORE) {
            // The original Raw display used MIME4J for every body. Preserve
            // that decoder, including quoted-printable boundary behavior.
            part.length = copy(mime.getDecodedInputStream(), part, keep, spool, limit);
        } else if ("quoted-printable".equals(encoding) && !ordinary && !legacy) {
            var retained = keep ? new ByteArrayOutputStream() : null;
            OutputStream output = spool ? new BufferedOutputStream(new ResourceSink(), 4096) : retained;
            part.length = decodeQuotedPrintable(mime.getInputStream(), scratch, cancelled, limit, output, true);
            if (output != null) output.flush();
            if (keep) part.decoded = retained.toByteArray();
        } else if ("quoted-printable".equals(encoding) && !keep && !spool) {
            part.length = (int) countQuotedPrintable(mime.getInputStream(), scratch, cancelled, limit);
        } else {
            InputStream body = ordinary || legacy ? mime.getDecodedInputStream()
                    : "base64".equals(encoding) ? new ArchiveBase64(mime.getInputStream()) : mime.getInputStream();
            part.length = copy(body, part, keep, spool, limit);
        }
        decoded += part.length;
        if (html) part.html = keep ? part.decoded : VALIDATED_HTML;
    }

    void standalone(InputStream input, Part part) throws IOException {
        decoded = part.length = copy(input, part, !validating(), false, Math.min(HTML_LIMIT, decodedLimit));
        part.html = part.decoded;
    }

    private int copy(InputStream input, Part part, boolean keep, boolean spool, int limit) throws IOException {
        var retained = keep ? new ByteArrayOutputStream() : null;
        int total = 0;
        for (;;) {
            check(cancelled);
            int want = Math.min(scratch.length, limit - total + 1);
            int count = input.read(scratch, 0, want);
            check(cancelled);
            if (count == -1) break;
            if (count <= 0 || count > want) throw new IOException("Invalid decoded read");
            if (count > limit - total) throw new Limit("Decoded part byte budget");
            total += count;
            if (keep) retained.write(scratch, 0, count);
            if (spool) append(scratch, 0, count);
        }
        if (keep) part.decoded = retained.toByteArray();
        return total;
    }

    private int copyToSink(InputStream input, OutputStream sink, int limit) throws IOException {
        int total = 0;
        for (;;) {
            check(cancelled);
            int want = Math.min(scratch.length, limit - total + 1);
            int count = input.read(scratch, 0, want);
            check(cancelled);
            if (count == -1) break;
            if (count <= 0 || count > want) throw new IOException("Invalid decoded read");
            if (count > limit - total) throw new Limit("Decoded part byte budget");
            total += count;
            sink.write(scratch, 0, count);
        }
        return total;
    }

    private static final class BoundedRasterBuffer extends OutputStream {
        private final int max;
        private byte[] buf = new byte[4096];
        private int size;
        boolean overflowed;
        BoundedRasterBuffer(int max) { this.max = max; }
        @Override public void write(int value) {
            if (overflowed) return;
            if (size == max) { scrub(); overflowed = true; return; }
            grow(1);
            buf[size++] = (byte) value;
        }
        @Override public void write(byte[] b, int off, int len) {
            if (overflowed || len == 0) return;
            if (len > max - size) { scrub(); overflowed = true; return; }
            grow(len);
            System.arraycopy(b, off, buf, size, len);
            size += len;
        }
        private void grow(int extra) {
            int needed = size + extra;
            if (needed <= buf.length) return;
            int nextLen = buf.length;
            while (nextLen < needed) nextLen = (int) Math.min((long) max, (long) nextLen * 2);
            byte[] next = new byte[nextLen];
            System.arraycopy(buf, 0, next, 0, size);
            java.util.Arrays.fill(buf, (byte) 0);
            buf = next;
        }
        byte[] take() {
            byte[] result;
            if (size == buf.length) { result = buf; buf = null; size = 0; }
            else { result = java.util.Arrays.copyOf(buf, size); scrub(); }
            return result;
        }
        void scrub() {
            if (buf != null) { java.util.Arrays.fill(buf, (byte) 0); buf = null; }
            size = 0;
        }
    }

    private final class ResourceSink extends OutputStream {
        @Override public void write(int value) throws IOException { append(new byte[]{(byte) value}, 0, 1); }
        @Override public void write(byte[] b, int off, int len) throws IOException { append(b, off, len); }
    }

    private void append(byte[] bytes, int off, int count) throws IOException {
        for (int end = off + count; off < end;) {
            check(cancelled);
            int n = Math.min(CHUNK_BYTES - stored % CHUNK_BYTES, end - off);
            chunk.update(bytes, off, n);
            store.write(bytes, off, n);
            check(cancelled);
            stored += n;
            off += n;
            if (stored % CHUNK_BYTES == 0) hashes.add(chunk.digest());
        }
    }

    void finish(InputStream input) throws IOException {
        // MIME may finish before a long epilogue. Include all remaining bytes in limits and digest.
        while (input.read(scratch) != -1) check(cancelled);
        if (stored % CHUNK_BYTES != 0) hashes.add(chunk.digest());
        java.util.Arrays.fill(scratch, (byte) 0);
        check(cancelled);
    }

}
