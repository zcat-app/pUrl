package crypto.crab.app.purl.i2p;

import java.net.URI;
import java.net.URISyntaxException;
import net.i2p.data.Base32;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Exact local entry syntax only. A readable name still requires an accepted local mapping.
 * No lookup, naming enrollment, router startup or reachability claim occurs here.
 */
public final class I2pVisitDestination {
    public enum Kind { STANDARD_B32, READABLE }
    public final String exactUrl, host;
    public final int port;
    public final Kind kind;
    private I2pVisitDestination(String url, String host, int port, Kind kind) {
        this.exactUrl = url; this.host = host; this.port = port; this.kind = kind;
    }
    public static I2pVisitDestination parse(String exactUrl) {
        final var destination = ViewerDestination.classifyUrl(exactUrl);
        if (destination.kind() != ViewerDestination.Kind.UNSUPPORTED_I2P) return null;
        try {
            final var uri = new URI(exactUrl);
            final var host = uri.getHost();
            // The route policy accepts exact ASCII names, without root-dot/case/IDNA aliases.
            if (host == null || !host.equals(destination.host()) || !host.endsWith(".i2p")) return null;
            for (int i = 0; i < host.length(); i++) if (host.charAt(i) > 127) return null;
            final boolean https = "https".equalsIgnoreCase(uri.getScheme());
            final int port = uri.getPort() < 0 ? (https ? 443 : 80) : uri.getPort();
            if (port != (https ? 443 : 80)) return null;
            if (host.endsWith(".b32.i2p")) {
                final var label = host.substring(0, host.length() - ".b32.i2p".length());
                if (!label.matches("[a-z2-7]{52}")) return null;
                final var decoded = Base32.decode(label);
                if (decoded == null || decoded.length != 32 || !label.equals(Base32.encode(decoded))) return null;
                return new I2pVisitDestination(exactUrl, host, port, Kind.STANDARD_B32);
            }
            return new I2pVisitDestination(exactUrl, host, port, Kind.READABLE);
        } catch (URISyntaxException | IllegalArgumentException invalid) { return null; }
    }
}
