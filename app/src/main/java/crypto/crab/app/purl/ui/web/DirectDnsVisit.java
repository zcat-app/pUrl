package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.net.ConnectivityManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.nym.WebDnsPreferences;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

/** One Direct viewer owns its DNS snapshot and the broker shared by its two client paths. */
final class DirectDnsVisit {
    private final WebDnsPreferences.Direct snapshot;
    private final ConnectivityManager network;
    // The visit can outlive configuration changes. Only the current viewer may receive this bit.
    private volatile java.lang.ref.WeakReference<WebActivity> observer = new java.lang.ref.WeakReference<>(null);
    private final java.util.concurrent.atomic.AtomicBoolean failed = new java.util.concurrent.atomic.AtomicBoolean();

    void observe(WebActivity owner) {
        observer = new java.lang.ref.WeakReference<>(owner);
        if (failed.get()) owner.showLookupFailure();
    }

    private void lookupFailed() {
        if (!failed.compareAndSet(false, true)) return;
        var target = observer;
        var owner = target.get();
        if (owner != null) owner.runOnUiThread(() -> {
            if (observer == target && !owner.isDestroyed() && !owner.isFinishing()) owner.showLookupFailure();
        });
    }

    DirectDnsVisit(Context context, WebDnsPreferences.Direct snapshot) {
        this.snapshot = snapshot;
        network = context.getApplicationContext().getSystemService(ConnectivityManager.class);
    }

    boolean original() { return snapshot != null && snapshot.original(); }
    String resolverHost() { return snapshot == null ? null : snapshot.host(); }

    NativeRouteIdentity identity() throws IOException {
        if (snapshot == null || !snapshot.available()) throw new IOException("Direct DNS unavailable");
        return NativeRouteIdentity.direct(this);
    }

    NativeRouteBroker broker(BooleanSupplier current, Runnable closed) throws IOException {
        if (original()) {
            var direct = NativeRouteConnector.direct();
            return new NativeRouteBroker(false, current, (host, port, owner) -> {
                requireDirect(host, port);
                try {
                    return direct.connect(host, port, owner);
                } catch (UnknownHostException failure) {
                    if (owner.isCurrent()) lookupFailed();
                    throw failure;
                }
            }, closed);
        }
        var resolver = NativeRouteConnector.observeLookups(snapshot.resolver(), current, this::lookupFailed);
        var connector = NativeRouteConnector.directManaged(snapshot.bootstrap(), resolver,
                this::numericSocket, 30_000);
        return NativeRouteBroker.directManaged(current, (host, port, owner) -> {
            requireDirect(host, port);
            if (crypto.crab.app.purl.nym.WebDnsNames.permits(host)) requireDirect(snapshot.host(), 443);
            return connector.connect(host, port, owner);
        }, closed);
    }

    /** Never query PAC or resolve a destination to determine policy. A proxy cannot be bypassed. */
    private void requireDirect(String host, int port) throws IOException {
        try {
            if (network == null || network.getDefaultProxy() != null)
                throw new ProtocolException("System proxy requires another transport");
            requireDirectSelector(ProxySelector.getDefault(), host, port);
        } catch (RuntimeException blocked) {
            throw new ProtocolException("System proxy policy unavailable");
        }
    }

    static void requireDirectSelector(ProxySelector selector, String host, int port) throws IOException {
        if (selector == null) throw new ProtocolException("System proxy policy unavailable");
        // Native SOCKS requests carry no scheme. Both schemes must permit a direct connection.
        for (String scheme : new String[]{"http", "https"}) {
            try {
                var proxies = selector.select(new URI(scheme, null, host, port, "/", null, null));
                if (proxies == null || proxies.size() != 1 || proxies.get(0) != Proxy.NO_PROXY)
                    throw new ProtocolException("Direct proxy policy refused");
            } catch (URISyntaxException invalid) {
                throw new ProtocolException("Invalid direct address");
            }
        }
    }

    private Socket numericSocket(InetSocketAddress target, NativeRouteBroker.SocketOwner owner, long deadline) {
        return new Socket(Proxy.NO_PROXY) {
            @Override public void connect(SocketAddress address, int timeout) throws IOException {
                if (!target.equals(address)) throw new ProtocolException("Unexpected numeric target");
                if (network == null || network.getDefaultProxy() != null || !owner.isCurrent())
                    throw new ProtocolException("Direct transport unavailable");
                long left = deadline - System.nanoTime();
                if (left <= 0) throw new java.net.SocketTimeoutException("Direct deadline");
                int remaining = (int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(left));
                super.connect(target, timeout == 0 ? remaining : Math.min(remaining, timeout));
                if (!owner.isCurrent()) throw new ProtocolException("Direct transport retired");
            }
        };
    }

    OkHttpClient client(NativeFormProxyCoordinator.RouteLease lease) throws IOException {
        if (!lease.isCurrent() || !identity().equals(lease.identity())) throw new IOException("Direct lease retired");
        if (original()) {
            var client = TorUtils.getHttpClient(false);
            return client.newBuilder().connectionPool(new ConnectionPool()).dns(name -> {
                try {
                    return client.dns().lookup(name);
                } catch (UnknownHostException failure) {
                    if (lease.isCurrent()) lookupFailed();
                    throw failure;
                }
            }).build();
        }
        return managedClient(lease.endpoint(), lease::isCurrent);
    }

    static OkHttpClient managedClient(InetSocketAddress endpoint, BooleanSupplier current) {
        var broker = NativeRouteRuntime.numericLoopback(endpoint);
        return TorUtils.getHttpClient(false).newBuilder().connectionPool(new ConnectionPool())
                .proxy(new Proxy(Proxy.Type.SOCKS, broker))
                .dns(host -> { throw new UnknownHostException("Direct broker must resolve names"); })
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).fastFallback(false)
                .addInterceptor(chain -> {
                    if (!current.getAsBoolean()) throw new ProtocolException("Direct lease retired");
                    return chain.proceed(chain.request());
                }).build();
    }

    void checkHop(okhttp3.HttpUrl url) throws IOException {
        if (!original()) requireDirect(url.host(), url.port());
    }
}
