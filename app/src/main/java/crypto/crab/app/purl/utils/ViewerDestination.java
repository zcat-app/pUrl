package crypto.crab.app.purl.utils;

import org.bouncycastle.crypto.digests.SHA3Digest;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Local destination admission shared by explicit visits, HTTP hops and native SOCKS names.
 * No DNS, router startup, URL rewriting or reachability/authentication inference occurs here.
 */
public final class ViewerDestination {
    public enum Kind { ORDINARY, ONION, UNSUPPORTED_I2P, INVALID }

    public static final class Result {
        private final Kind kind;
        private final String original;
        private final String host;

        private Result(final Kind kind, final String original, final String host) {
            this.kind = kind;
            this.original = original;
            this.host = host;
        }

        public Kind kind() { return kind; }
        /** Exact caller input, including URL case, encoding, credentials, port and fragment. */
        public String original() { return original; }
        /** Canonical ASCII host for admission/connection only; null for invalid input.
         * DNS root dots and IPv6 brackets are removed, without changing original().
         */
        public String host() { return host; }
        public boolean permits(final boolean tor) {
            return kind == Kind.ORDINARY || (tor && kind == Kind.ONION);
        }
    }

    public static Result classifyUrl(final String entered) {
        if (!validCharacters(entered)) return invalid(entered);
        try {
            final var uri = new URI(entered);
            if (uri.isOpaque() || !("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))) return invalid(entered);
            var authority = uri.getRawAuthority();
            if (authority == null || authority.isEmpty()) return invalid(entered);
            final int userEnd = authority.lastIndexOf('@');
            if (userEnd >= 0) {
                if (authority.indexOf('@') != userEnd) return invalid(entered);
                authority = authority.substring(userEnd + 1);
            }
            final String host;
            final String port;
            if (authority.startsWith("[")) {
                final int close = authority.indexOf(']');
                if (close < 0) return invalid(entered);
                host = authority.substring(0, close + 1);
                final var remainder = authority.substring(close + 1);
                if (!remainder.isEmpty() && !remainder.startsWith(":")) return invalid(entered);
                port = remainder.isEmpty() ? null : remainder.substring(1);
            } else {
                final int colon = authority.indexOf(':');
                if (colon != authority.lastIndexOf(':')) return invalid(entered);
                host = colon < 0 ? authority : authority.substring(0, colon);
                port = colon < 0 ? null : authority.substring(colon + 1);
            }
            if (port != null && (!port.matches("[0-9]+")
                    || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535)) {
                return invalid(entered);
            }
            final var destination = classifyHost(host);
            return new Result(destination.kind, entered, destination.host);
        } catch (URISyntaxException | IllegalArgumentException failure) {
            return invalid(entered);
        }
    }

    /** Accepts a DNS name or strict IP literal (native IPv6 may omit brackets).
     * SOCKS framing/port/command validation and route generation remain the caller's responsibility.
     */
    public static Result classifyHost(final String entered) {
        if (!validCharacters(entered) || entered.indexOf('%') >= 0
                || entered.indexOf('\\') >= 0 || entered.indexOf('\u3002') >= 0
                || entered.indexOf('\uff0e') >= 0 || entered.indexOf('\uff61') >= 0) {
            return invalid(entered);
        }
        if (entered.indexOf(':') >= 0 || entered.startsWith("[")) {
            return classifyIpv6(entered);
        }
        try {
            final var ascii = IDN.toASCII(entered, IDN.USE_STD3_ASCII_RULES)
                    .toLowerCase(Locale.ROOT);
            final var host = ascii.endsWith(".") ? ascii.substring(0, ascii.length() - 1) : ascii;
            if (host.isEmpty() || host.length() > 253) return invalid(entered);
            final var labels = host.split("\\.", -1);
            for (final var label : labels) {
                if (label.length() > 63 || !label.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")) {
                    return invalid(entered);
                }
            }
            final var suffix = labels[labels.length - 1];
            if ("onion".equals(suffix) || "i2p".equals(suffix)) {
                // Special-network labels must be entered as ASCII, never IDNA-mapped lookalikes.
                for (int i = 0; i < entered.length(); i++) {
                    if (entered.charAt(i) > 127) return invalid(entered);
                }
                if ("i2p".equals(suffix)) return new Result(Kind.UNSUPPORTED_I2P, entered, host);
                if (labels.length < 2 || !validOnionIdentity(labels[labels.length - 2])) {
                    return invalid(entered);
                }
                return new Result(Kind.ONION, entered, host);
            }
            // Browsers interpret legacy decimal/octal/hex forms as IPs. Admit only unambiguous IPv4.
            if (suffix.matches("[0-9]+") || suffix.matches("0x[0-9a-f]*")) {
                if (!validIpv4(labels)) return invalid(entered);
            }
            return new Result(Kind.ORDINARY, entered, host);
        } catch (IllegalArgumentException failure) {
            return invalid(entered);
        }
    }

    private static Result classifyIpv6(final String entered) {
        var literal = entered;
        if (literal.startsWith("[") && literal.endsWith("]")) {
            literal = literal.substring(1, literal.length() - 1);
        }
        if (!literal.matches("[0-9a-fA-F:.]+") || literal.indexOf(':') < 0) return invalid(entered);
        try {
            // URI validates an IP literal locally. InetAddress.getByName must never be used here.
            if (new URI("http://[" + literal + "]/").getHost() == null) return invalid(entered);
            // Keep IPv4 tails unambiguous under native and URL parser interpretations as well.
            if (literal.indexOf('.') >= 0 && !validIpv4(literal.substring(literal.lastIndexOf(':') + 1)
                    .split("\\.", -1))) return invalid(entered);
            return new Result(Kind.ORDINARY, entered, literal.toLowerCase(Locale.ROOT));
        } catch (URISyntaxException failure) {
            return invalid(entered);
        }
    }

    private static boolean validIpv4(final String[] octets) {
        if (octets.length != 4) return false;
        for (final var octet : octets) {
            if (!octet.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(octet) > 255) return false;
        }
        return true;
    }

    private static boolean validOnionIdentity(final String label) {
        if (!label.matches("[a-z2-7]{56}")) return false;
        final var decoded = new byte[35];
        int buffer = 0;
        int bits = 0;
        int offset = 0;
        for (int i = 0; i < label.length(); i++) {
            final char character = label.charAt(i);
            final int value = character <= 'z' && character >= 'a'
                    ? character - 'a' : character - '2' + 26;
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                decoded[offset++] = (byte) (buffer >> bits);
                buffer &= (1 << bits) - 1;
            }
        }
        if (decoded[34] != 3) return false;
        // Tor ONIONADDRESS: SHA3_256(".onion checksum" | 32-byte pubkey | version)[:2].
        // Use the maintained lightweight API on API26; do not register/replace platform providers.
        final var digest = new SHA3Digest(256);
        final var prefix = ".onion checksum".getBytes(StandardCharsets.US_ASCII);
        digest.update(prefix, 0, prefix.length);
        digest.update(decoded, 0, 32);
        digest.update(decoded[34]);
        final var checksum = new byte[32];
        digest.doFinal(checksum, 0);
        return decoded[32] == checksum[0] && decoded[33] == checksum[1];
    }

    private static boolean validCharacters(final String entered) {
        if (entered == null || entered.isEmpty()) return false;
        for (int i = 0; i < entered.length(); i++) {
            final char character = entered.charAt(i);
            if (Character.isWhitespace(character) || Character.isSpaceChar(character)
                    || Character.isISOControl(character)) return false;
            if (Character.isHighSurrogate(character)) {
                if (i + 1 >= entered.length() || !Character.isLowSurrogate(entered.charAt(++i))) return false;
            } else if (Character.isLowSurrogate(character)) return false;
        }
        return true;
    }

    private static Result invalid(final String entered) { return new Result(Kind.INVALID, entered, null); }
    private ViewerDestination() { }
}
