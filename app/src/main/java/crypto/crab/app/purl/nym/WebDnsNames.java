package crypto.crab.app.purl.nym;

import java.util.Set;

import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Public DoH only. Apply before the first question and every alias, independent of URL admission. */
public final class WebDnsNames {
    private static final Set<String> SPECIAL = Set.of("arpa", "example", "example.org", "example.net",
            "example.com", "corp", "home", "mail", "private", "intranet", "localdomain", "localhost",
            "local", "internal", "lan", "invalid", "test", "alt", "onion", "i2p");

    public static boolean permits(String name) {
        if (!NymDestinationPolicy.permitsHost(name, 443)) return false;
        String canonical = ViewerDestination.classifyHost(name).host();
        for (String suffix : SPECIAL) {
            if (canonical.equals(suffix) || canonical.endsWith("." + suffix)) return false;
        }
        return true;
    }

    private WebDnsNames() { }
}
