package crypto.crab.app.purl.ui.web;

import java.util.Objects;

/** Passive observation only. Neither a VPN result nor a network grants request admission. */
final class VpnObservation {
    enum Result { UNKNOWN, NO_DEFAULT_NETWORK, VPN_REPORTED, NO_VPN_REPORTED }
    private Object registration;
    private Object network;
    private Result result = Result.UNKNOWN;

    Object start() { registration = new Object(); network = null; result = Result.UNKNOWN; return registration; }
    void stop() { registration = null; network = null; result = Result.UNKNOWN; }
    Result result() { return result; }

    /** currentDefault comes from Android now, never from the delayed callback's network. */
    boolean observe(Object owner, Object currentDefault, Object callbackNetwork, Boolean vpn) {
        if (owner == null || owner != registration) return false;
        final var previous = result;
        if (!Objects.equals(network, currentDefault)) {
            network = currentDefault;
            result = currentDefault == null ? Result.NO_DEFAULT_NETWORK : Result.UNKNOWN;
        }
        if (currentDefault == null) result = Result.NO_DEFAULT_NETWORK;
        else if (Objects.equals(currentDefault, callbackNetwork))
            result = vpn == null ? Result.UNKNOWN : vpn ? Result.VPN_REPORTED : Result.NO_VPN_REPORTED;
        return previous != result;
    }

    boolean unavailable(Object owner) {
        if (owner == null || owner != registration) return false;
        final boolean changed = result != Result.UNKNOWN;
        network = null; result = Result.UNKNOWN;
        return changed;
    }
}
