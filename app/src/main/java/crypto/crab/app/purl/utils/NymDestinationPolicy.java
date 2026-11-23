package crypto.crab.app.purl.utils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Set;

import okhttp3.HttpUrl;

/** Local destination checks. Resolver authentication and current route authority are separate gates. */
public final class NymDestinationPolicy {
    private static final Set<String> LOCAL_SUFFIXES = Set.of(
            "localhost", "local", "localdomain", "internal", "lan", "home",
            "home.arpa", "in-addr.arpa", "ip6.arpa", "alt", "invalid", "test", "onion", "i2p");

    public static boolean permitsUrl(String url) { return permitsUrl(url, false); }

    /** A credential-bearing HTTPS address eligible for the explicit Visit/Cleaning decision. */
    public static final class CredentialLink {
        private final String original;
        private final String clean;
        private final String host;
        private final boolean hasPassword;

        private CredentialLink(String original, String clean, String host, boolean hasPassword) {
            this.original = original;
            this.clean = clean;
            this.host = host;
            this.hasPassword = hasPassword;
        }

        public String original() { return original; }
        public String clean() { return clean; }
        public String host() { return host; }
        public boolean hasPassword() { return hasPassword; }
    }

    public static CredentialLink credentialLink(String address) {
        if (address == null) return null;
        try {
            final var uri = new URI(address);
            final String authority = uri.getRawAuthority();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || authority == null) return null;
            final int separator = authority.indexOf('@');
            if (separator < 0 || separator != authority.lastIndexOf('@')) return null;
            // Parse user information independently so a Unicode destination does not hide malformed userinfo.
            final String userInfo = authority.substring(0, separator);
            if (!userInfo.equals(new URI("https://" + userInfo + "@example.org").getRawUserInfo())) return null;
            final int authorityStart = address.indexOf(':') + 3;
            if (!address.startsWith(authority, authorityStart)) return null;
            final String clean = address.substring(0, authorityStart) + address.substring(authorityStart + separator + 1);
            if (!permitsUrl(clean)) return null;
            // Show and admit the same ASCII destination that the HTTP adapter will use.
            final HttpUrl cleanTarget = HttpUrl.parse(clean);
            final HttpUrl originalTarget = HttpUrl.parse(address);
            if (cleanTarget == null || originalTarget == null
                    || !cleanTarget.host().equals(originalTarget.host())
                    || cleanTarget.port() != originalTarget.port()
                    || !permitsHost(cleanTarget.host(), cleanTarget.port())) return null;
            // An escaped colon is part of the username. Only the raw separator starts a password.
            final int passwordSeparator = userInfo.indexOf(':');
            final boolean hasPassword = passwordSeparator >= 0 && passwordSeparator < userInfo.length() - 1;
            return new CredentialLink(address, clean, cleanTarget.host(), hasPassword);
        } catch (URISyntaxException invalid) {
            return null;
        }
    }

    public static boolean permitsExplicitVisit(String address) {
        return permitsUrl(address) || credentialLink(address) != null;
    }

    /** Syntax admission grants no provider capability or TLS proof. */
    public static boolean permitsWebSocketUrl(String url) { return permitsUrl(url, true); }

    private static boolean permitsUrl(String url, boolean webSocket) {
        if (url == null) return false;
        try {
            final var uri = new URI(url);
            final var scheme = webSocket ? "wss" : "https";
            if (!scheme.equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || uri.getRawAuthority() == null || uri.getRawAuthority().indexOf('@') >= 0) return false;
            // Reuse HTTP parsing for IDN, raw authority and ambiguous IP checks.
            final var parsed = ViewerDestination.classifyUrl(webSocket
                    ? "https" + url.substring(url.indexOf(':')) : url);
            if (parsed.kind() != ViewerDestination.Kind.ORDINARY) return false;
            // URI.getPort() returns -1 for Unicode authorities even with an explicit port.
            // The shared parser validated the port digits/range. Check that same authority.
            final var authority = uri.getRawAuthority();
            final int colon = authority.lastIndexOf(':');
            final int port = colon < 0 ? 443 : Integer.parseInt(authority.substring(colon + 1));
            return permitsHost(parsed.host(), port);
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Native TCP has no URL scheme or user information. This grants no TLS capability. */
    public static boolean permitsHost(String host, int port) {
        if (port != 443) return false;
        final var parsed = ViewerDestination.classifyHost(host);
        if (parsed.kind() != ViewerDestination.Kind.ORDINARY) return false;
        final var canonical = parsed.host();
        final int dot = canonical.lastIndexOf('.');
        if (dot < 1 || canonical.indexOf(':') >= 0) return false;
        // The shared classifier accepts strict IPv4 as ordinary. Nym accepts DNS names only.
        if (canonical.substring(dot + 1).matches("[0-9]+")) return false;
        for (final var suffix : LOCAL_SUFFIXES) {
            if (canonical.equals(suffix) || canonical.endsWith("." + suffix)) return false;
        }
        return true;
    }

    /** Ordinary unicast addresses from raw DNS records, before any Java address conversion. */
    public static boolean permitsPublicAddress(byte[] address) {
        if (address == null) return false;
        if (address.length == 4) return permitsPublicIpv4(address);
        if (address.length != 16) return false;

        // Global unicast 2000::/3 excludes mapped, translation, local and multicast prefixes.
        if ((address[0] & 0xe0) != 0x20) return false;
        final int first = ((address[0] & 0xff) << 8) | (address[1] & 0xff);
        final int second = ((address[2] & 0xff) << 8) | (address[3] & 0xff);
        return switch (first) {
            case 0x2001 -> second >= 0x0200 && second != 0x0db8; // Protocol and documentation.
            case 0x2002, 0x3ffe -> false; // 6to4 and the returned 6bone prefix.
            case 0x3fff -> second >= 0x1000; // Documentation 3fff::/20.
            default -> true;
        };
    }

    private static boolean permitsPublicIpv4(byte[] address) {
        final int first = address[0] & 0xff;
        final int second = address[1] & 0xff;
        final int third = address[2] & 0xff;
        return switch (first) {
            case 0, 10, 127 -> false;
            case 100 -> second < 64 || second >= 128;
            case 169 -> second != 254;
            case 172 -> second < 16 || second >= 32;
            case 192 -> second != 168 && (second != 0 || third != 0 && third != 2)
                    && (second != 88 || third != 99);
            case 198 -> second != 18 && second != 19 && (second != 51 || third != 100);
            case 203 -> second != 0 || third != 113;
            default -> first < 224; // Multicast, reserved and broadcast.
        };
    }

    private NymDestinationPolicy() { }
}
