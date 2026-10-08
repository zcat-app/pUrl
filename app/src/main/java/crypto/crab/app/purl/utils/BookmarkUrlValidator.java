package crypto.crab.app.purl.utils;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;

/** Local admission only. Never returns a rewritten URL or resolves a host. */
public final class BookmarkUrlValidator {
    public static boolean isValid(final String entered) {
        if (entered == null || entered.isEmpty()) return false;
        for (int i = 0; i < entered.length(); i++) {
            final char character = entered.charAt(i);
            if (Character.isWhitespace(character) || Character.isSpaceChar(character)
                    || Character.isISOControl(character)) return false;
            if (Character.isHighSurrogate(character)) {
                if (i + 1 >= entered.length() || !Character.isLowSurrogate(entered.charAt(++i))) return false;
            } else if (Character.isLowSurrogate(character)) return false;
        }
        try {
            final var uri = new URI(entered);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.isOpaque()) return false;
            var authority = uri.getRawAuthority();
            if (authority == null || authority.isEmpty()) return false;
            final int userEnd = authority.lastIndexOf('@');
            if (userEnd >= 0) {
                if (authority.indexOf('@') != userEnd) return false;
                authority = authority.substring(userEnd + 1);
            }
            final String host;
            final String port;
            if (authority.startsWith("[")) {
                final int close = authority.indexOf(']');
                if (close < 0) return false;
                host = authority.substring(0, close + 1);
                final var remainder = authority.substring(close + 1);
                if (!remainder.isEmpty() && !remainder.startsWith(":")) return false;
                port = remainder.isEmpty() ? null : remainder.substring(1);
                // URI validates bracketed IPv6 syntax, including an optional zone identifier.
                if (new URI("http://" + host + "/").getHost() == null) return false;
            } else {
                final int colon = authority.indexOf(':');
                if (colon != authority.lastIndexOf(':')) return false;
                host = colon < 0 ? authority : authority.substring(0, colon);
                port = colon < 0 ? null : authority.substring(colon + 1);
                if (host.isEmpty() || host.indexOf('%') >= 0) return false;
                final var ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES);
                final var labels = (ascii.endsWith(".") ? ascii.substring(0, ascii.length() - 1) : ascii);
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
                if (port.isEmpty() || !port.matches("[0-9]+")
                        || Integer.parseInt(port) > 65535) return false;
            }
            return true;
        } catch (URISyntaxException | IllegalArgumentException failure) {
            return false;
        }
    }

    private BookmarkUrlValidator() { }
}
