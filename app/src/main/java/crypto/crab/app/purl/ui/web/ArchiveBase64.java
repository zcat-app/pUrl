package crypto.crab.app.purl.ui.web;

import org.apache.james.mime4j.codec.Base64InputStream;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** MIME4J can stop decoding on padding. Validate the entire encoded part, including
 * read-ahead and the tail after the last decoded byte. */
final class ArchiveBase64 extends InputStream {
    private final CheckedPart encoded;
    private final InputStream decoded;

    ArchiveBase64(InputStream input) {
        encoded = new CheckedPart(input);
        decoded = new Base64InputStream(encoded, true);
    }

    @Override public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) return 0;
        int n = decoded.read(b, off, len);
        if (n == -1) {
            while (encoded.read(b, off, len) != -1) { /* verify remaining padding and whitespace */ }
        }
        return n;
    }

    @Override public int read() throws IOException {
        int n = decoded.read();
        if (n == -1) while (encoded.read() != -1) { /* see above */ }
        return n;
    }

    private static final class CheckedPart extends FilterInputStream {
        int digits, padding;
        CheckedPart(InputStream input) { super(input); }
        private void inspect(int b) throws IOException {
            if (b == -1) {
                if ((digits + padding) % 4 == 0) return;
            } else if (b == ' ' || b == '\t' || b == '\r' || b == '\n') return;
            else if (b == '=') {
                if (digits % 4 >= 2 && ++padding <= 4 - digits % 4) return;
            } else if (padding == 0 && (b >= 'A' && b <= 'Z' || b >= 'a' && b <= 'z'
                    || b >= '0' && b <= '9' || b == '+' || b == '/')) {
                digits++;
                return;
            }
            throw new IOException("Malformed Base64 part");
        }
        @Override public int read() throws IOException {
            int b = super.read();
            inspect(b);
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n == -1) inspect(-1);
            for (int i = 0; i < n; i++) inspect(b[off + i] & 255);
            return n;
        }
    }
}
