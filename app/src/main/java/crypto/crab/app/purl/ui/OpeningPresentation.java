package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.i2p.I2pVisitDestination;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Local UI facts only. Dispatch, naming, consent and live route admission keep their original owners. */
record OpeningPresentation(ViewerDestination.Kind kind, Route route, boolean supported) {
    enum Route { NONE, DIRECT, TOR, I2P }

    static OpeningPresentation forInput(final String exact, final boolean ordinaryTor) {
        final var kind = ViewerDestination.classifyUrl(exact).kind();
        return switch (kind) {
            case ORDINARY -> new OpeningPresentation(kind, ordinaryTor ? Route.TOR : Route.DIRECT, true);
            case ONION -> new OpeningPresentation(kind, Route.TOR, true);
            case UNSUPPORTED_I2P -> new OpeningPresentation(kind, Route.I2P, I2pVisitDestination.parse(exact) != null);
            case INVALID -> new OpeningPresentation(kind, Route.NONE, false);
        };
    }

    boolean fixedByDestination() {
        return kind == ViewerDestination.Kind.ONION || kind == ViewerDestination.Kind.UNSUPPORTED_I2P;
    }
}
