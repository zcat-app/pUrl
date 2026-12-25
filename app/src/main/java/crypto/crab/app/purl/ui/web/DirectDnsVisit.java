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

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsPreferences;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

/** One Direct viewer owns its DNS snapshot and the broker shared by its two client paths. */
final class DirectDnsVisit {
    private final WebDnsPreferences.Direct snapshot;
    private final ConnectivityManager network;
    // The visit can outlive configuration changes. Only the current viewer receives the reason.
    private volatile java.lang.ref.WeakReference<WebActivity> observer = new java.lang.ref.WeakReference<>(null);
    private final java.util.concurrent.atomic.AtomicInteger failure = new java.util.concurrent.atomic.AtomicInteger();

    void observe(WebActivity owner) {
        observer = new java.lang.ref.WeakReference<>(owner);
        int message = failure.get();
        if (message != 0) owner.showLookupFailure(message);
    }

    void clearLookupFailure() {
        failure.compareAndSet(R.string.web_dns_lookup_failed, 0);
    }

    private void lookupFailed() { report(R.string.web_dns_lookup_failed); }

    private void report(int message) {
        // A later generic lookup failure must not hide a specific proxy remedy.
        int prior = failure.getAndUpdate(old -> old != 0 && message == R.string.web_dns_lookup_failed ? old : message);
        if (prior == message || failure.get() != message) return;
        var target = observer;
        var owner = target.get();
        if (owner != null) owner.runOnUiThread(() -> {
            if (observer == target && failure.get() == message && !owner.isDestroyed() && !owner.isFinishing())
                owner.showLookupFailure(message);
        });
    }

    DirectDnsVisit(Context context, WebDnsPreferences.Direct snapshot) {
        this(context.getApplicationContext().getSystemService(ConnectivityManager.class), snapshot);
    }

    DirectDnsVisit(ConnectivityManager network, WebDnsPreferences.Direct snapshot) {
        this.snapshot = snapshot;
        this.network = network;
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
                requireDirect(host, port, R.string.web_dns_proxy_destination, owner::isCurrent);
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
            checkManaged(host, port, owner::isCurrent);
            return connector.connect(host, port, owner);
        }, closed);
    }

    private void checkManaged(String host, int port, BooleanSupplier current) throws IOException {
        requireDirect(host, port, R.string.web_dns_proxy_destination, current);
        if (crypto.crab.app.purl.nym.WebDnsNames.permits(host))
            requireDirect(snapshot.host(), 443, R.string.web_dns_proxy_resolver, current);
    }

    /** Never query PAC or resolve a destination to determine policy. A proxy cannot be bypassed. */
    private void requireDirect(String host, int port, int message, BooleanSupplier current) throws IOException {
        try {
            if (network == null || network.getDefaultProxy() != null)
                throw new ProtocolException("System proxy requires another transport");
            requireDirectSelector(ProxySelector.getDefault(), host, port);
        } catch (IOException blocked) {
            if (current.getAsBoolean()) report(message);
            throw blocked;
        } catch (RuntimeException blocked) {
            if (current.getAsBoolean()) report(message);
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
                if (!owner.isCurrent()) throw new ProtocolException("Direct transport retired");
                // A default proxy may have appeared since admission. It blocks the whole visit.
                try {
                    if (network == null || network.getDefaultProxy() != null)
                        throw new ProtocolException("Direct transport unavailable");
                } catch (ProtocolException | RuntimeException blocked) {
                    if (owner.isCurrent()) report(R.string.web_dns_proxy_destination);
                    throw new ProtocolException("Direct transport unavailable");
                }
                if (!owner.isCurrent()) throw new ProtocolException("Direct transport retired");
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
        checkHop(url, () -> true);
    }

    void checkHop(okhttp3.HttpUrl url, BooleanSupplier current) throws IOException {
        if (!original()) checkManaged(url.host(), url.port(), current);
    }
}
