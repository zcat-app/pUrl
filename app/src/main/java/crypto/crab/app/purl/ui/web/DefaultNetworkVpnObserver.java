package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;

import java.util.function.Consumer;

/** Foreground, app-default-network observation. No requests, timers or router operations. */
final class DefaultNetworkVpnObserver {
    private final ConnectivityManager manager;
    private final Handler main;
    private final Consumer<VpnObservation.Result> changed;
    private final VpnObservation state = new VpnObservation();
    private ConnectivityManager.NetworkCallback callback;

    DefaultNetworkVpnObserver(Context context, Handler main, Consumer<VpnObservation.Result> changed) {
        manager = (ConnectivityManager) context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        this.main = main; this.changed = changed;
    }

    void start() {
        if (callback != null) return;
        final Object registration = state.start();
        changed.accept(state.result());
        if (manager == null) return;
        final var next = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) { observe(registration, network, null); }
            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                observe(registration, network, capabilities);
            }
            @Override public void onLost(Network network) { observe(registration, network, null); }
        };
        callback = next;
        try {
            manager.registerDefaultNetworkCallback(next, main);
            // Bracket the capabilities read: replacement makes the old sample unusable.
            final var network = manager.getActiveNetwork();
            final var capabilities = network == null ? null : manager.getNetworkCapabilities(network);
            observe(registration, network, capabilities);
        } catch (RuntimeException unavailable) {
            if (state.unavailable(registration)) changed.accept(state.result());
        }
    }

    private void observe(Object registration, Network network, NetworkCapabilities capabilities) {
        try {
            final var current = manager.getActiveNetwork();
            // Missing current capabilities is Unknown; no inference from onAvailable/onLost.
            final Boolean vpn = capabilities == null ? null : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            if (state.observe(registration, current, network, vpn)) changed.accept(state.result());
        } catch (RuntimeException unavailable) {
            if (state.unavailable(registration)) changed.accept(state.result());
        }
    }

    void stop() {
        final var previous = callback; callback = null;
        state.stop();
        if (previous != null && manager != null) {
            try { manager.unregisterNetworkCallback(previous); }
            catch (RuntimeException unavailable) { /* Identity already retired; callbacks cannot publish. */ }
        }
    }
}
