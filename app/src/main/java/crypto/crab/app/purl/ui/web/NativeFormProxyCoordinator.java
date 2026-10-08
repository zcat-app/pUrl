package crypto.crab.app.purl.ui.web;

import android.os.Handler;
import android.os.Looper;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.net.InetSocketAddress;
import java.util.IdentityHashMap;
import java.util.Objects;

/**
 * Main-thread process-wide proxy lease for consenting native-form viewers.
 * Owners are WebView identities, not Activities or saved-state session identifiers.
 * Every owner must block and destroy its WebView before releaseAfterDestroy().
 */
public final class NativeFormProxyCoordinator {
    public enum Failure { UNSUPPORTED, BUSY, CONFIG }

    public interface Callback {
        void acquired();
        void failed(Failure reason);
    }

    /** Operations complete on the main thread; post must enqueue, never run inline. */
    interface Backend {
        void assertMainThread();
        boolean isSupported();
        void apply(InetSocketAddress endpoint, Runnable completion);
        void clear(Runnable completion);
        void post(Runnable notification);
    }

    private enum State { IDLE, APPLYING, READY, CLEARING, APPLY_FAILED, CLEAR_FAILED }

    private static final class Member {
        Callback pending;
        boolean ready;
        long version;
    }

    private final Backend backend;
    private final IdentityHashMap<Object, Member> members = new IdentityHashMap<>();
    private State state = State.IDLE;
    private InetSocketAddress route;
    private NativeRouteIdentity routeIdentity;
    private long operation;
    // Once the last old owner releases, its pending application must be cleaned up
    // even if a same-route replacement joins before the application callback.
    private boolean draining;

    NativeFormProxyCoordinator(Backend backend) {
        this.backend = Objects.requireNonNull(backend);
    }

    private static volatile NativeFormProxyCoordinator instance;

    public static NativeFormProxyCoordinator getInstance() {
        AndroidBackend.checkMainThread();
        if (instance == null) instance = new NativeFormProxyCoordinator(new AndroidBackend());
        return instance;
    }

    /** Instrumentation-only provider simulation; returns the previous instance for restoration. */
    static synchronized NativeFormProxyCoordinator setInstanceForTests(final NativeFormProxyCoordinator replacement) {
        final var previous = instance;
        instance = replacement;
        return previous;
    }

    /**
     * Null endpoint means the platform's standard route, not an explicit DIRECT
     * fallback in a SOCKS configuration. Callbacks are always deferred. Reacquiring
     * an owner replaces/suppresses its older pending callback without navigation.
     */
    public void acquire(Object owner, InetSocketAddress endpoint, Callback callback) {
        acquire(owner, NativeRouteIdentity.legacy(endpoint), endpoint, callback);
    }

    /** Explicit fixed policy/generation; endpoint is the admitted broker, not the Tor upstream. */
    public void acquire(Object owner, NativeRouteIdentity identity, InetSocketAddress endpoint, Callback callback) {
        backend.assertMainThread();
        Objects.requireNonNull(identity, "route identity");
        Objects.requireNonNull(owner);
        Objects.requireNonNull(callback);
        if (state == State.CLEAR_FAILED) {
            fail(callback, Failure.CONFIG);
            return;
        }
        if (state != State.IDLE && (!Objects.equals(route, endpoint) || !Objects.equals(routeIdentity, identity))) {
            fail(callback, Failure.BUSY);
            return;
        }
        if (state == State.APPLY_FAILED) {
            fail(callback, Failure.CONFIG);
            return;
        }
        if (state == State.IDLE) {
            final boolean supported;
            try {
                supported = backend.isSupported();
            } catch (RuntimeException unavailable) {
                fail(callback, Failure.CONFIG);
                return;
            }
            if (!supported) {
                fail(callback, Failure.UNSUPPORTED);
                return;
            }
            route = endpoint;
            routeIdentity = identity;
        }
        final var member = members.computeIfAbsent(owner, ignored -> new Member());
        member.pending = callback;
        member.version++;
        if (state == State.IDLE) {
            beginApply();
        } else if (state == State.READY) {
            grant(owner, member);
        }
        // APPLYING/CLEARING: same-route cohort waits for the serialized operation.
    }

    public boolean isOwnerReady(Object owner, InetSocketAddress endpoint) {
        return isOwnerReady(owner, NativeRouteIdentity.legacy(endpoint), endpoint);
    }

    public boolean isOwnerReady(Object owner, NativeRouteIdentity identity, InetSocketAddress endpoint) {
        backend.assertMainThread();
        final var member = members.get(owner);
        return state == State.READY && !draining && member != null && member.ready
                && Objects.equals(route, endpoint) && Objects.equals(routeIdentity, identity);
    }

    /** Suppress late acquisition after pause/timeout; ownership stays reserved. */
    public void cancelPending(Object owner) {
        backend.assertMainThread();
        final var member = members.get(owner);
        if (member != null) {
            member.pending = null;
            member.ready = false;
            member.version++;
        }
    }

    /** Never call merely after stopLoading: native redirects may still be live. */
    public void releaseAfterDestroy(Object owner) {
        backend.assertMainThread();
        final var removed = members.remove(owner);
        if (removed == null) return;
        removed.pending = null;
        removed.ready = false;
        removed.version++;
        if (!members.isEmpty()) return;
        if (state == State.APPLYING) {
            draining = true;
        } else if (state == State.READY || state == State.APPLY_FAILED) {
            beginClear();
        }
        // An in-flight clear owns the route until its callback. A failed clear
        // stays quarantined: no owner may assume the platform changed its route.
    }

    private void beginApply() {
        state = State.APPLYING;
        draining = false;
        final long token = ++operation;
        try {
            backend.apply(route, () -> applied(token));
        } catch (RuntimeException configurationFailure) {
            if (state != State.APPLYING || token != operation) return;
            state = State.APPLY_FAILED;
            if (draining || members.isEmpty()) beginClear();
            else failMembers();
        }
    }

    private void applied(long token) {
        backend.assertMainThread();
        if (state != State.APPLYING || token != operation) return;
        if (draining || members.isEmpty()) {
            beginClear();
            return;
        }
        state = State.READY;
        for (final var entry : members.entrySet()) {
            if (entry.getValue().pending != null) grant(entry.getKey(), entry.getValue());
        }
    }

    private void grant(Object owner, Member member) {
        final var callback = member.pending;
        final long version = member.version;
        member.ready = true;
        backend.post(() -> {
            backend.assertMainThread();
            if (state != State.READY || members.get(owner) != member
                    || !member.ready || member.version != version || member.pending != callback) return;
            member.pending = null;
            callback.acquired();
        });
    }

    private void beginClear() {
        state = State.CLEARING;
        draining = true;
        final long token = ++operation;
        try {
            backend.clear(() -> cleared(token));
        } catch (RuntimeException configurationFailure) {
            if (state != State.CLEARING || token != operation) return;
            state = State.CLEAR_FAILED;
            failMembers();
        }
    }

    private void cleared(long token) {
        backend.assertMainThread();
        if (state != State.CLEARING || token != operation) return;
        draining = false;
        if (members.isEmpty()) {
            route = null;
            routeIdentity = null;
            state = State.IDLE;
        } else {
            beginApply();
        }
    }

    private void failMembers() {
        for (final var entry : members.entrySet()) {
            final var owner = entry.getKey();
            final var member = entry.getValue();
            member.ready = false;
            final var callback = member.pending;
            final long version = member.version;
            if (callback == null) continue;
            backend.post(() -> {
                backend.assertMainThread();
                if (members.get(owner) != member || member.version != version
                        || member.pending != callback) return;
                member.pending = null;
                callback.failed(Failure.CONFIG);
            });
        }
    }

    private void fail(Callback callback, Failure reason) {
        backend.post(() -> callback.failed(reason));
    }

    private static final class AndroidBackend implements Backend {
        private final Handler main = new Handler(Looper.getMainLooper());

        static void checkMainThread() {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                throw new IllegalStateException("Proxy leases require the main thread");
            }
        }

        @Override public void assertMainThread() { checkMainThread(); }
        @Override public boolean isSupported() {
            return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
        }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            if (endpoint == null) {
                clear(completion);
                return;
            }
            String host = endpoint.getHostString();
            if (host.indexOf(':') >= 0 && !host.startsWith("[")) host = "[" + host + "]";
            final var config = new ProxyConfig.Builder()
                    .addProxyRule("socks://" + host + ":" + endpoint.getPort())
                    .removeImplicitRules().build();
            ProxyController.getInstance().setProxyOverride(config, main::post, completion);
        }
        @Override public void clear(Runnable completion) {
            ProxyController.getInstance().clearProxyOverride(main::post, completion);
        }
        @Override public void post(Runnable notification) { main.post(notification); }
    }
}
