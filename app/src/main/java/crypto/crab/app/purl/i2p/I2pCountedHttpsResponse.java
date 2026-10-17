package crypto.crab.app.purl.i2p;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.ProtocolException;
import java.nio.charset.StandardCharsets;

import okhttp3.HttpUrl;

/** One HTTP/1 response over authenticated counted TLS. No redirects, retries or encoding layer. */
final class I2pCountedHttpsResponse extends InputStream {
    private final InputStream tls;
    private long remaining;
    private int headerBytes;
    private I2pCountedHttpsResponse(InputStream tls) { this.tls = tls; }
    static byte[] request(HttpUrl endpoint) throws IOException {
        if (!endpoint.isHttps() || !endpoint.username().isEmpty() || !endpoint.password().isEmpty()
                || endpoint.fragment() != null) throw new IOException("https-request-configuration");
        String target = endpoint.encodedPath();
        if (endpoint.encodedQuery() != null) target += "?" + endpoint.encodedQuery();
        String authority = endpoint.host();
        if (authority.contains(":")) authority = "[" + authority + "]";
        if (endpoint.port() != 443) authority += ":" + endpoint.port();
        return ("GET " + target + " HTTP/1.1\r\nHost: " + authority + "\r\nAccept-Encoding: identity\r\n"
                + "Connection: close\r\nUser-Agent: Wget/1.11.4\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
    }
    static I2pCountedHttpsResponse readHeaders(InputStream tls) throws IOException {
        return readHeaders(tls, observed -> { });
    }
    static I2pCountedHttpsResponse readHeaders(InputStream tls, java.util.function.Consumer<String> phase) throws IOException {
        final var response = new I2pCountedHttpsResponse(tls);
        String status = response.line();
        if (!status.matches("HTTP/1\\.[01] [0-9]{3}( [\\x20-\\x7e]*)?"))
            throw new ProtocolException("https-status-format");
        phase.accept("https-status-" + status.substring(9, 12)); // Authenticated numeric status only; no reason/header values.
        if (!status.substring(9, 12).equals("200")) throw new ProtocolException("https-status-refused");
        boolean lengthSeen = false, encodingSeen = false;
        response.remaining = -1; // Preserve existing bounded close-delimited bootstrap acceptance.
        for (String line; !(line = response.line()).isEmpty();) {
            int colon = line.indexOf(':');
            if (colon < 1) throw new ProtocolException("response-header-format");
            String name = line.substring(0, colon);
            for (int i = 0; i < name.length(); i++)
                if (!token(name.charAt(i))) throw new ProtocolException("response-header-name");
            String value = line.substring(colon + 1).trim();
            if (name.equalsIgnoreCase("Transfer-Encoding")) {
                throw new ProtocolException("response-transfer-encoding");
            }
            if (name.equalsIgnoreCase("Content-Encoding")) {
                if (encodingSeen || !value.equalsIgnoreCase("identity")) throw new ProtocolException("response-encoding");
                encodingSeen = true;
            }
            if (name.equalsIgnoreCase("Content-Length")) {
                if (lengthSeen) throw new ProtocolException("response-length-ambiguous");
                lengthSeen = true;
                if (!value.matches("[0-9]{1,7}")) throw new ProtocolException("response-length-format");
                response.remaining = Long.parseLong(value);
                if (response.remaining < 1 || response.remaining > I2pReseedBootstrap.MAX_BYTES)
                    throw new ProtocolException("response-length-bound");
            }
        }
        return response;
    }
    private static boolean token(char value) {
        return value >= 'a' && value <= 'z' || value >= 'A' && value <= 'Z'
                || value >= '0' && value <= '9' || "!#$%&'*+-.^_`|~".indexOf(value) >= 0;
    }
    private String line() throws IOException {
        final var line = new StringBuilder();
        while (true) {
            int value = nextHeaderByte();
            if (value == '\r') {
                if (nextHeaderByte() != '\n') throw new ProtocolException("response-header-crlf");
                return line.toString();
            }
            // No bare LF, controls/obs-fold, non-ASCII or oversized retained line.
            if (value != '\t' && (value < 32 || value > 126)) throw new ProtocolException("response-header-character");
            line.append((char) value);
        }
    }
    private int nextHeaderByte() throws IOException {
        if (++headerBytes > I2pReseedBootstrap.MAX_HEADERS) throw new ProtocolException("response-headers-bound");
        int value = tls.read(); if (value < 0) throw new EOFException("response-header-eof"); return value;
    }
    @Override public int read() throws IOException {
        byte[] one = new byte[1]; return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
    }
    @Override public int read(byte[] bytes, int offset, int length) throws IOException {
        java.util.Objects.checkFromIndexSize(offset, length, bytes.length);
        if (length == 0) return 0;
        if (remaining == 0) return -1; // Exact declared entity boundary, not every later TCP record.
        int count = tls.read(bytes, offset, remaining < 0 ? length : (int) Math.min(length, remaining));
        if (count < 0 && remaining > 0) throw new EOFException("response-eof-length");
        if (count == 0) throw new IOException("response-body-no-progress");
        if (count > 0 && remaining > 0) remaining -= count;
        return count;
    }
    // The outer owner closes channel/selector/window. Closing this view grants no ownership receipt.
}
