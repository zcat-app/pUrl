package crypto.crab.app.purl.nym;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Set;

import org.xbill.DNS.Address;

import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ViewerDestination;
import okhttp3.HttpUrl;

/** Local syntax and routing checks only. Paths may contain secrets. Never print the URL. */
final class NymCustomDns {
    private static final Set<String> PRESET_ALIASES = Set.of("one.one.one.one", "dns.cloudflare.com",
            "mozilla.cloudflare-dns.com", "dns.google.com");
    private final HttpUrl endpoint;
    private final String numeric;
    private final byte[] bootstrap;

    private NymCustomDns(HttpUrl endpoint, String numeric, byte[] bootstrap) {
        this.endpoint = endpoint;
        this.numeric = numeric;
        this.bootstrap = bootstrap;
    }

    static NymCustomDns parse(String url, String numeric) {
        var endpoint = checkedEndpoint(url);
        var bytes = checkedAddress(numeric);
        return endpoint == null || bytes == null ? null : new NymCustomDns(endpoint, numeric, bytes);
    }

    static HttpUrl checkedEndpoint(String url) {
        if (url == null || url.length() > 2048) return null;
        try {
            var uri = new URI(url);
            if (!NymDestinationPolicy.permitsUrl(url) || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || uri.getRawUserInfo() != null) return null;
            var endpoint = HttpUrl.parse(url);
            if (endpoint == null || endpoint.toString().length() > 2048 || !endpoint.isHttps() || endpoint.port() != 443
                    || !NymDestinationPolicy.permitsHost(endpoint.host(), 443)) return null;
            var host = endpoint.host();
            if (!host.equals(ViewerDestination.classifyUrl(url).host())
                    || host.endsWith(".") || !WebDnsNames.permits(host) || presetHost(host)) return null;
            // Reject URL normalizations that could change the selected endpoint.
            var path = uri.getRawPath();
            if (!path.isEmpty() && !endpoint.encodedPath().equals(path)) return null;
            return endpoint;
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return null;
        }
    }

    static byte[] checkedAddress(String numeric) {
        if (numeric == null || numeric.length() > 45 || !numeric.matches("[0-9a-fA-F:.]+")) return null;
        try {
            if (ViewerDestination.classifyHost(numeric).kind() != ViewerDestination.Kind.ORDINARY) return null;
            var bytes = Address.toByteArray(numeric, numeric.contains(":") ? Address.IPv6 : Address.IPv4);
            return NymDestinationPolicy.permitsPublicAddress(bytes) ? bytes : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static boolean presetHost(String host) {
        if (PRESET_ALIASES.contains(host)) return true;
        for (var preset : NymRequesterPolicy.Provider.values()) {
            if (host.equals(preset.endpoint.host())) return true;
        }
        return false;
    }

    HttpUrl endpoint() { return endpoint; }
    String numeric() { return numeric; }
    byte[] bootstrap() { return bootstrap.clone(); }

    @Override public boolean equals(Object other) {
        return other instanceof NymCustomDns value && endpoint.equals(value.endpoint) && numeric.equals(value.numeric);
    }

    @Override public int hashCode() { return 31 * endpoint.hashCode() + numeric.hashCode(); }
    @Override public String toString() { return "NymCustomDns[redacted]"; }
}
