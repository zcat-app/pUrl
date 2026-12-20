package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.DeviceTestDigest;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Offline deterministic MHT model paired byte-for-byte with app/src/androidTest/peer/main.go.
 * Computes exact SHA-256 digests in bounded memory without target-APK S5 class dependencies.
 */
final class S5MhtFixture {
    static final int MAX_BYTES = 256 * 1024 * 1024;
    static final String SVG =
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"64\" height=\"64\" viewBox=\"0 0 1 1\">"
                    + "<rect width=\"1\" height=\"1\" fill=\"#ff00ff\"/></svg>";

    private S5MhtFixture() { }

    static String title(int size) {
        return "S5-MHT-" + size;
    }

    static String sha256(int size) throws IOException {
        return sha256(size, false);
    }

    static String sha256(int size, boolean malformed) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        final long[] total = {0L};
        final var sink = new OutputStream() {
            @Override public void write(int b) { total[0]++; }
            @Override public void write(byte[] b, int off, int len) { total[0] += len; }
        };
        write(new DigestOutputStream(sink, digest), size, malformed);
        if (total[0] != size) {
            throw new IOException("Fixture byte count mismatch: expected=" + size + " actual=" + total[0]);
        }
        return DeviceTestDigest.hex(digest.digest());
    }

    static void write(OutputStream output, int size, boolean malformed) throws IOException {
        if (size < 0 || size > MAX_BYTES) {
            throw new IllegalArgumentException("Unsupported MHT fixture size: " + size);
        }
        final String sizeText = Integer.toString(size);
        final String version = malformed ? "2.0" : "1.0";
        final byte[] prefix = ("MIME-Version: " + version + "\r\n"
                + "Content-Type: multipart/related; boundary=PURLS5MHT\r\n\r\n"
                + "--PURLS5MHT\r\n"
                + "Content-Type: text/html; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: 7bit\r\n"
                + "Content-Location: https://example.invalid/s5-mht\r\n\r\n"
                + "<!doctype html><html><head><title>S5-MHT-" + sizeText + "</title><meta name=\"viewport\" content=\"width=device-width\"></head>"
                + "<body style=\"margin:0\"><img width=\"64\" height=\"64\" src=\"badge.svg\"><p>S5 MHT " + sizeText + "</p>"
                + "<script>document.title='bad'</script></body></html>\r\n"
                + "--PURLS5MHT\r\n"
                + "Content-Type: image/svg+xml\r\n"
                + "Content-Transfer-Encoding: 7bit\r\n"
                + "Content-ID: <badge>\r\n"
                + "Content-Location: badge.svg\r\n\r\n"
                + SVG + "\r\n"
                + "--PURLS5MHT\r\n"
                + "Content-Type: font/woff\r\n"
                + "Content-Transfer-Encoding: binary\r\n"
                + "Content-ID: <pad>\r\n"
                + "Content-Location: https://example.invalid/s5-pad.woff\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        final byte[] tail = "\r\n--PURLS5MHT--\r\n".getBytes(StandardCharsets.US_ASCII);
        final int padLen = size - prefix.length - tail.length;
        if (padLen < 1) {
            throw new IllegalArgumentException("MHT fixture size too small: " + size);
        }
        output.write(prefix);
        final byte[] chunk = new byte[32768];
        int written = 0;
        while (written < padLen) {
            final int count = Math.min(chunk.length, padLen - written);
            for (int j = 0; j < count; j++) {
                final int i = written + j;
                if ((i & 63) == 63) {
                    chunk[j] = '\n';
                } else {
                    chunk[j] = (byte) ('a' + (((i & 63) * 31 + ((i >>> 10) & 255) * 17 + 7) & 15));
                }
            }
            output.write(chunk, 0, count);
            written += count;
        }
        output.write(tail);
    }
}
