package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.util.Objects;

/** Immutable selected default and conditions, independent of a later observer's capture. */
final class PhoneNetworkSelection {
    final String network;
    private final boolean wifiRequired,vpnExpected;
    PhoneNetworkSelection(String network,boolean wifiRequired,boolean vpnExpected) {
        this.network=Objects.requireNonNull(network);if(network.isEmpty())throw new IllegalArgumentException("Selected Network required");
        this.wifiRequired=wifiRequired;this.vpnExpected=vpnExpected;
    }
    boolean matches(String current,boolean wifi,boolean vpn,boolean validated) {
        return network.equals(current) && validated && vpn==vpnExpected && (!wifiRequired || wifi);
    }
    void require(String current,boolean wifi,boolean vpn,boolean validated) throws IOException {
        if(!matches(current,wifi,vpn,validated))throw new IOException("Selected Network/conditions changed before admission");
    }
}
