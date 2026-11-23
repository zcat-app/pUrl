package crypto.crab.app.purl.nym;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Observes only the captured app-default network. It can revoke a visit, never reopen one. */
final class NymDefaultNetworkWatch extends ConnectivityManager.NetworkCallback {
    private final Network original;
    private final Runnable revoke;

    NymDefaultNetworkWatch(Network original, Runnable revoke) {
        this.original = original;
        this.revoke = revoke;
    }

    @Override public void onAvailable(Network value) {
        if (!original.equals(value)) revoke.run();
    }

    @Override public void onCapabilitiesChanged(Network value, NetworkCapabilities capabilities) {
        if (!original.equals(value) || !NymWorkerService.eligible(capabilities)) revoke.run();
    }

    @Override public void onBlockedStatusChanged(Network value, boolean blocked) {
        if (!original.equals(value) || blocked) revoke.run();
    }

    @Override public void onLost(Network value) {
        if (original.equals(value)) revoke.run();
    }
}
