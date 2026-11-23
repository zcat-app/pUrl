package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.i2p.I2pBrowsingCapabilities;
import crypto.crab.app.purl.i2p.I2pVisitDestination;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Local fixed-route choice only; grants no engine, naming, readiness or GET authority. */
final class ArchiveChildRoute {
    private ArchiveChildRoute() { }

    static NativeRouteIdentity.Policy select(String destination, boolean ordinaryTor) {
        return switch (ViewerDestination.classifyUrl(destination).kind()) {
            case ORDINARY -> ordinaryTor ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP;
            case ONION -> NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
            case UNSUPPORTED_I2P -> permits(destination, NativeRouteIdentity.Policy.I2P_ONLY)
                    ? NativeRouteIdentity.Policy.I2P_ONLY : null;
            case INVALID -> null;
        };
    }

    static boolean permits(String destination, NativeRouteIdentity.Policy policy) {
        if (policy == null) return false;
        if (policy == NativeRouteIdentity.Policy.NYM_HTTPS) return NymDestinationPolicy.permitsUrl(destination);
        if (policy == NativeRouteIdentity.Policy.I2P_ONLY) {
            final var parsed = I2pVisitDestination.parse(destination);
            return parsed != null && I2pBrowsingCapabilities.supportsPort(parsed.port);
        }
        return ViewerDestination.classifyUrl(destination).permits(policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION);
    }
}
