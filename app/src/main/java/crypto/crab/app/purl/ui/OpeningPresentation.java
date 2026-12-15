package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitDestination;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Local UI facts only. Dispatch, naming, consent and live route admission keep their original owners. */
record OpeningPresentation(ViewerDestination.Kind kind, Route route, boolean supported) {
    enum Route { NONE, DIRECT, TOR, I2P }

    static OpeningPresentation forInput(final String exact, final boolean ordinaryTor) {
        final var kind = crypto.crab.app.purl.utils.BookmarkUrlValidator.isValid(exact)
                ? ViewerDestination.classifyUrl(exact).kind() : ViewerDestination.Kind.INVALID;
        return switch (kind) {
            case ORDINARY -> new OpeningPresentation(kind, ordinaryTor ? Route.TOR : Route.DIRECT, true);
            case ONION -> new OpeningPresentation(kind, Route.TOR, true);
            case UNSUPPORTED_I2P -> new OpeningPresentation(kind, Route.I2P, I2pVisitDestination.parse(exact) != null);
            case INVALID -> new OpeningPresentation(kind, Route.NONE, false);
        };
    }

    /** Explain an already refused literal. Never repair input or use this diagnostic for admission. */
    static int correction(String exact) {
        if (exact == null || exact.isEmpty()) return R.string.error_add_not_valid_url;
        for (int i = 0; i < exact.length(); i++) {
            char c = exact.charAt(i);
            if (Character.isSpaceChar(c) || Character.isWhitespace(c)) return R.string.visit_fix_spaces;
        }
        try {
            final var uri = new java.net.URI(exact);
            final String host = uri.getHost();
            if (host == null || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
                return R.string.visit_help_invalid;
            final String lower = host.toLowerCase(java.util.Locale.ROOT);
            final int port = uri.getPort();
            if (lower.endsWith(".i2p")) {
                if (port != -1 && port != ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80))
                    return R.string.visit_fix_i2p;
                return lower.endsWith(".b32.i2p") ? R.string.visit_fix_b32 : R.string.visit_fix_i2p;
            }
            if (port == 0 || port > 65535) return R.string.visit_fix_port;
            if (lower.endsWith(".onion")) return R.string.visit_fix_onion;
        } catch (java.net.URISyntaxException invalid) { /* General syntax guidance below. */ }
        return R.string.visit_help_invalid;
    }

    boolean fixedByDestination() {
        return kind == ViewerDestination.Kind.ONION || kind == ViewerDestination.Kind.UNSUPPORTED_I2P;
    }
}
