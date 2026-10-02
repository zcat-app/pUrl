package crypto.crab.app.purl.utils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Explicit site exceptions; unrelated fragments stay opaque. */
public final class FragmentQueryRules {
    // Each entry includes the domain itself and its dot-delimited subdomains.
    // Add sites only with an observed URL and regression cases; see docs/design/cleaning.md.
    private static final Set<String> HOSTS = Set.of("novinky.cz");
    private static final Pattern FLAT_PARAMETERS = Pattern.compile("[^&=/?#]+=[\\s\\S]*");

    public static boolean usesFragmentParameters(final String baseUrl, final String fragment) {
        if (!FLAT_PARAMETERS.matcher(fragment).matches()) {
            return false;
        }
        try {
            final var uri = new URI(baseUrl);
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            var host = uri.getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) {
                host = host.substring(0, host.length() - 1);
            }
            for (final var domain : HOSTS) {
                if (host.equals(domain) || host.endsWith("." + domain)) {
                    return true;
                }
            }
        } catch (URISyntaxException ignored) {
            // Partial or malformed editor input does not activate a site exception.
        }
        return false;
    }

    private FragmentQueryRules() {
        // private
    }
}
