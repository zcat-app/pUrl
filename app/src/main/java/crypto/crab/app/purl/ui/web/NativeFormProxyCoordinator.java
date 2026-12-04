package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.tor.TorController;

/**
 * Main-thread process-wide native proxy ownership for every online viewer's fixed route.
 * The fixed-route facade owns exactly one bounded policy-broker runtime; the endpoint API
 * remains for compatible callers and does not define production viewer routing.
 * Owners are WebView identities, not Activities or saved-state session identifiers.
 * Every owner must block and destroy its WebView before releaseAfterDestroy().
 */
public final class NativeFormProxyCoordinator {
    public enum Failure { UNSUPPORTED, BUSY, CONFIG, STALE, BROKER_START, RETIREMENT_BLOCKED }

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

    private enum State { IDLE, STARTING, APPLYING, READY, CLEARING, APPLY_FAILED, CLEAR_FAILED, RETIRED }

    private static final class Member {
        Callback pending;
        boolean ready;
        long version;
        RouteCallback routePending, granted;
        RouteLease lease;
    }

    private final Backend backend;
    private PreparationReservation preparation;
    private PrivateCohort privateCohort;

    /** An exact registry claim with no renderer, broker or proxy application. Not a route lease. */
    public static final class PreparationReservation {
        private final NativeFormProxyCoordinator coordinator;
        private final Object owner;
        private final AtomicBoolean current = new AtomicBoolean(true);
        private PreparationReservation(NativeFormProxyCoordinator coordinator, Object owner) {
            this.coordinator = coordinator; this.owner = owner;
        }
        public boolean isCurrent() { return current.get(); }
    }
    public static final class PreparationRetired {
        private final PreparationReservation reservation;
        private PreparationRetired(PreparationReservation reservation) { this.reservation = reservation; }
        public boolean matches(PreparationReservation expected) { return reservation == expected; }
    }

    /** Read-only preflight. A missing proxy capability must refuse before any router start. */
    public Failure preparationFailure() {
        backend.assertMainThread();
        if (preparation != null || state != State.IDLE || fixedMode || !members.isEmpty()
                || runtime.state() != NativeRouteRuntime.State.EMPTY) return Failure.BUSY;
        try { return backend.isSupported() ? null : Failure.UNSUPPORTED; }
        catch (RuntimeException unavailable) { return Failure.CONFIG; }
    }

    public PreparationReservation reservePreparation(Object owner) {
        backend.assertMainThread(); Objects.requireNonNull(owner);
        if (preparationFailure() != null) return null;
        preparation = new PreparationReservation(this, owner);
        notifyAvailability();
        return preparation;
    }

    /** Exact no-effects reservation retirement. The caller separately owes its process barriers. */
    public PreparationRetired releasePreparation(Object owner, PreparationReservation expected) {
        backend.assertMainThread();
        if (expected == null || expected != preparation || expected.coordinator != this
                || expected.owner != owner || (privateCohort != null && privateCohort.reservation == expected)) return null;
        expected.current.set(false); preparation = null;
        notifyAvailability();
        return new PreparationRetired(expected);
    }
    /** Exact conversion receipt. Construction is private; it cannot be recreated from a port. */
    public static final class PrivateCohort {
        private final NativeFormProxyCoordinator coordinator;
        private final PreparationReservation reservation;
        private final NativeRouteIdentity identity;
        private final NativeRouteRuntime.Token token;
        private final BooleanSupplier workerRetired;
        private volatile boolean finished;
        private Object nymRenderer; // Main-thread only, for the life of the original worker.
        private PrivateCohort(NativeFormProxyCoordinator coordinator, PreparationReservation reservation,
                          NativeRouteIdentity identity, NativeRouteRuntime.Token token, BooleanSupplier workerRetired) {
            this.coordinator = coordinator; this.reservation = reservation; this.identity = identity;
            this.token = token; this.workerRetired = workerRetired;
        }
        /** Exact engine admission only; each renderer separately needs its own RouteLease. */
        public boolean isCurrent() { return !finished && reservation.isCurrent() && token.isCurrent(); }
        public NativeRouteIdentity identity() { return identity; }
    }

    /** Atomic no-idle-gap conversion. Same Controller owns currentness and worker retirement facts. */
    public PrivateCohort convertPreparation(Object owner, PreparationReservation expected,
                                       NativeRouteIdentity identity, BooleanSupplier engineCurrent,
                                       BooleanSupplier workerRetired) {
        backend.assertMainThread();
        if (expected == null || preparation != expected || expected.coordinator != this
                || expected.owner != owner || !expected.isCurrent() || privateCohort != null
                || identity == null || !identity.belongsTo(owner) || engineCurrent == null || workerRetired == null
                || state != State.IDLE || fixedMode || !members.isEmpty()
                || runtime.state() != NativeRouteRuntime.State.EMPTY) return null;
        try {
            if (!backend.isSupported() || !engineCurrent.getAsBoolean() || workerRetired.getAsBoolean()) return null;
        } catch (RuntimeException unavailable) { return null; }
        if (!runtime.adoptPrivate(identity, engineCurrent, workerRetired)) return null;
        fixedMode = true; fixedRetired = false; proxyCleared = true; draining = false;
        routeIdentity = identity; runtimeToken = runtime.token(); route = runtimeToken.endpoint();
        state = State.STARTING;
        privateCohort = new PrivateCohort(this, expected, identity, runtimeToken, workerRetired);
        notifyAvailability();
        return privateCohort;
    }

    public void acquirePrivate(Object renderer, PrivateCohort expected, RouteCallback callback) {
        backend.assertMainThread(); Objects.requireNonNull(renderer); Objects.requireNonNull(callback);
        if (expected == null || expected != privateCohort || expected.coordinator != this
                || !fixedMode || fixedRetired || !expected.isCurrent()) {
            routeFail(callback, Failure.STALE); return;
        }
        if (expected.identity.policy() == NativeRouteIdentity.Policy.NYM_HTTPS) {
            if (expected.nymRenderer != null && expected.nymRenderer != renderer) {
                routeFail(callback, Failure.BUSY);
                return;
            }
            expected.nymRenderer = renderer;
        }
        final var member = members.computeIfAbsent(renderer, ignored -> new Member());
        setRouteCallback(member, callback);
        if (state == State.READY) grantRoute(renderer, member);
        else if (state == State.STARTING && runtime.state() == NativeRouteRuntime.State.LIVE) beginApply();
        // APPLYING is serialized by the existing process-wide proxy owner.
    }

    /** Close admission before the Controller sends STOP. Does not claim worker death or renderer destruction. */
    public void retirePrivate(PrivateCohort expected) {
        backend.assertMainThread();
        if (expected == privateCohort && expected != null && expected.coordinator == this) retireFixed(Failure.STALE);
    }

    /** Explicit retained-worker check; never starts or replaces a broker. */
    public void checkPrivateRetirement(PrivateCohort expected) {
        backend.assertMainThread();
        if (expected == null || expected != privateCohort || expected.coordinator != this || expected.finished) return;
        if (!expected.isCurrent()) retireFixed(Failure.STALE);
        if (fixedRetired) {
            try { if (expected.workerRetired.getAsBoolean()) runtime.checkRetirement(); }
            catch (RuntimeException unavailable) { /* Unproved retirement retains the cohort. */ }
        }
        drainFixed();
    }

    /** One-use final proof; no renderer/proxy/private-worker barrier can be bypassed. */
    public PreparationRetired releasePrivate(Object owner, PrivateCohort expected) {
        backend.assertMainThread();
        if (expected == null || expected.coordinator != this || expected.reservation != preparation
                || expected.reservation.owner != owner || !expected.finished || !members.isEmpty()
                || fixedMode || state != State.IDLE || runtime.state() != NativeRouteRuntime.State.EMPTY) return null;
        try { if (!expected.workerRetired.getAsBoolean()) return null; }
        catch (RuntimeException unavailable) { return null; }
        expected.reservation.current.set(false); preparation = null; privateCohort = null;
        notifyAvailability();
        return new PreparationRetired(expected.reservation);
    }

    private final IdentityHashMap<Object, Member> members = new IdentityHashMap<>();
    private State state = State.IDLE;
    private InetSocketAddress route;
    private NativeRouteIdentity routeIdentity;
    private long operation;
    // Once the last old owner releases, its pending application must be cleaned up
    // even if a same-route replacement joins before the application callback.
    private boolean draining;
    private final NativeRouteRuntime runtime;
    private RouteSource source;
    private boolean fixedMode, fixedRetired, proxyCleared = true;
    private NativeRouteRuntime.Token runtimeToken;
    private Observation transportObservation;
    private final IdentityHashMap<AvailabilityObservation, Boolean> observations = new IdentityHashMap<>();

    NativeFormProxyCoordinator(Backend backend) { this(backend, null, null); }

    NativeFormProxyCoordinator(Backend backend, RouteSource source, NativeRouteRuntime runtime) {
        this.backend = Objects.requireNonNull(backend);
        this.source = source;
        this.runtime = runtime == null ? NativeRouteRuntime.production(new NativeRouteRuntime.Main() {
            @Override public void assertMainThread() { backend.assertMainThread(); }
            @Override public void post(Runnable action) { backend.post(action); }
        }) : runtime;
        this.runtime.observe(this::runtimeChanged);
    }

    private static volatile NativeFormProxyCoordinator instance;

    public static NativeFormProxyCoordinator getInstance() {
        AndroidBackend.checkMainThread();
        if (instance == null) instance = new NativeFormProxyCoordinator(new AndroidBackend());
        return instance;
    }

    /** Bind only the process controller dependency; this neither starts Tor nor changes a live route. */
    public static NativeFormProxyCoordinator getInstance(Context context) {
        final var result = getInstance();
        if (result.source == null) result.source = new ControllerSource(TorController.get(context.getApplicationContext()));
        return result;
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
        acquireLegacy(owner, NativeRouteIdentity.legacy(endpoint), endpoint, callback);
    }

    /** Explicit fixed policy/generation; endpoint is the admitted broker, not the Tor upstream. */
    public void acquire(Object owner, NativeRouteIdentity identity, InetSocketAddress endpoint, Callback callback) {
        backend.assertMainThread();
        Objects.requireNonNull(callback);
        final InetSocketAddress numeric;
        try { numeric = NativeRouteRuntime.numericLoopback(endpoint); }
        catch (IllegalArgumentException invalid) { fail(callback, Failure.CONFIG); return; }
        acquireLegacy(owner, identity, numeric, callback);
    }

    private void acquireLegacy(Object owner, NativeRouteIdentity identity, InetSocketAddress endpoint, Callback callback) {
        backend.assertMainThread();
        Objects.requireNonNull(identity, "route identity");
        if (identity.policy() != NativeRouteIdentity.Policy.DIRECT_HTTP
                && identity.policy() != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION) {
            fail(callback, Failure.STALE); return;
        }
        Objects.requireNonNull(owner);
        Objects.requireNonNull(callback);
        if (preparation != null) { fail(callback, Failure.BUSY); return; }
        if (state == State.CLEAR_FAILED) {
            fail(callback, Failure.CONFIG);
            return;
        }
        if (fixedMode) { fail(callback, Failure.BUSY); return; }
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
        return !fixedMode && state == State.READY && !draining && member != null && member.ready
                && Objects.equals(route, endpoint) && Objects.equals(routeIdentity, identity);
    }

    /** Suppress late acquisition after pause/timeout; ownership stays reserved. */
    public void cancelPending(Object owner) {
        backend.assertMainThread();
        final var member = members.get(owner);
        if (member != null) {
            member.pending = null;
            member.routePending = null;
            member.granted = null;
            revoke(member);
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
        removed.routePending = null;
        removed.granted = null;
        revoke(removed);
        removed.ready = false;
        removed.version++;
        if (!members.isEmpty()) return;
        if (fixedMode) {
            // I2P may retain its worker across a configuration gap. Nym has one renderer
            // for the life of the worker, with no configuration gap.
            if (privateCohort == null || fixedRetired
                    || privateCohort.identity.policy() == NativeRouteIdentity.Policy.NYM_HTTPS) {
                retireFixed(Failure.STALE);
                drainFixed();
            }
            return;
        }
        if (state == State.APPLYING) {
            draining = true;
        } else if (state == State.READY || state == State.APPLY_FAILED) {
            beginClear();
        }
        // An in-flight clear owns the route until its callback. A failed clear
        // stays quarantined: no owner may assume the platform changed its route.
    }

    private void beginApply() {
        if (fixedMode && (fixedRetired || runtimeToken == null || !runtimeToken.isCurrent())) {
            retireFixed(Failure.STALE);
            return;
        }
        state = State.APPLYING;
        if (fixedMode) proxyCleared = false;
        notifyAvailability();
        draining = false;
        final long token = ++operation;
        try {
            backend.apply(route, () -> applied(token));
        } catch (RuntimeException configurationFailure) {
            if (state != State.APPLYING || token != operation) return;
            state = State.APPLY_FAILED;
            notifyAvailability();
            if (fixedMode) { retireFixed(Failure.CONFIG); return; }
            if (draining || members.isEmpty()) beginClear();
            else failMembers();
        }
    }

    private void applied(long token) {
        backend.assertMainThread();
        if (state != State.APPLYING || token != operation) return;
        if (fixedMode) {
            if (draining || fixedRetired || (members.isEmpty() && privateCohort == null)
                    || runtimeToken == null || !runtimeToken.isCurrent()) {
                retireFixed(Failure.STALE);
                state = State.RETIRED;
                drainFixed();
            } else {
                state = State.READY;
                for (final var entry : members.entrySet()) {
                    if (entry.getValue().routePending != null) grantRoute(entry.getKey(), entry.getValue());
                }
                notifyAvailability();
            }
            return;
        }
        if (draining || members.isEmpty()) {
            beginClear();
            return;
        }
        state = State.READY;
        notifyAvailability();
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
        notifyAvailability();
        draining = true;
        final long token = ++operation;
        try {
            backend.clear(() -> cleared(token));
        } catch (RuntimeException configurationFailure) {
            if (state != State.CLEARING || token != operation) return;
            state = State.CLEAR_FAILED;
            notifyAvailability();
            if (fixedMode) {
                retireFixed(Failure.CONFIG);
                notifyAvailability();
            } else failMembers();
        }
    }

    private void cleared(long token) {
        backend.assertMainThread();
        if (state != State.CLEARING || token != operation) return;
        if (fixedMode) {
            proxyCleared = true;
            state = State.RETIRED;
            finishFixed();
            notifyAvailability();
            return;
        }
        draining = false;
        if (members.isEmpty()) {
            route = null;
            routeIdentity = null;
            state = State.IDLE;
            notifyAvailability();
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

    public enum Availability { IDLE, PREPARING, READY, CLEARING, RETIRING, RETIREMENT_BLOCKED, QUARANTINED, FAILED }

    public interface Observation extends AutoCloseable { @Override void close(); }

    public interface RouteCallback {
        void acquired(RouteLease lease);
        void failed(Failure reason);
        /** The already-granted capability was revoked before this deferred notification. */
        void invalidated(Failure reason);
    }

    public static final class RouteLease {
        private final NativeRouteRuntime.Token token;
        private final AtomicBoolean valid = new AtomicBoolean(true);
        private RouteLease(NativeRouteRuntime.Token token) { this.token = token; }
        public NativeRouteIdentity identity() { return token.identity; }
        public InetSocketAddress endpoint() { return token.endpoint(); }
        /** Safe on request threads. No WebView access, controller mutation or main-thread wait. */
        public boolean isCurrent() { return valid.get() && token.isCurrent() && valid.get(); }
    }

    interface RouteSource {
        NativeRouteIdentity readyIdentity() throws IOException;
        BooleanSupplier currentFor(NativeRouteIdentity expected) throws IOException;
        Observation observe(Runnable changed);
    }

    public NativeRouteIdentity readyIdentity(NativeRouteIdentity.Policy policy) throws IOException {
        backend.assertMainThread();
        Objects.requireNonNull(policy);
        if (policy != NativeRouteIdentity.Policy.DIRECT_HTTP
                && policy != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION)
            throw new IOException("Private route requires worker receipt");
        if (policy == NativeRouteIdentity.Policy.DIRECT_HTTP) return NativeRouteIdentity.direct();
        if (source == null) throw new IOException("Tor controller dependency unavailable");
        return source.readyIdentity();
    }

    /** Fixed route acquisition: the only endpoint used is our validated policy broker. */
    public void acquire(Object owner, NativeRouteIdentity expected, RouteCallback callback) {
        backend.assertMainThread();
        Objects.requireNonNull(owner);
        Objects.requireNonNull(expected);
        Objects.requireNonNull(callback);
        if (expected.policy() != NativeRouteIdentity.Policy.DIRECT_HTTP
                && expected.policy() != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION) {
            routeFail(callback, Failure.STALE); return;
        }
        if (preparation != null) { routeFail(callback, Failure.BUSY); return; }
        if (state == State.CLEAR_FAILED) { routeFail(callback, Failure.CONFIG); return; }
        if (fixedMode) {
            if (!Objects.equals(routeIdentity, expected)) { routeFail(callback, Failure.BUSY); return; }
            if (fixedRetired || runtime.state() == NativeRouteRuntime.State.BLOCKED) {
                routeFail(callback, runtime.state() == NativeRouteRuntime.State.BLOCKED
                        ? Failure.RETIREMENT_BLOCKED : Failure.BUSY);
                return;
            }
            final var active = runtime.token();
            if (active == null || !active.isCurrent()) {
                retireFixed(Failure.STALE);
                routeFail(callback, Failure.STALE);
                return;
            }
            final var member = members.computeIfAbsent(owner, ignored -> new Member());
            setRouteCallback(member, callback);
            if (state == State.READY) grantRoute(owner, member);
            return;
        }
        if (state != State.IDLE || runtime.state() != NativeRouteRuntime.State.EMPTY) {
            routeFail(callback, Failure.BUSY);
            return;
        }
        // Probe provider support before binding a broker or retaining a renderer.
        try {
            if (!backend.isSupported()) { routeFail(callback, Failure.UNSUPPORTED); return; }
        } catch (RuntimeException unavailable) { routeFail(callback, Failure.CONFIG); return; }
        final BooleanSupplier current;
        try {
            if (expected.policy() == NativeRouteIdentity.Policy.DIRECT_HTTP) {
                if (!expected.equals(NativeRouteIdentity.direct())) throw new IOException("Legacy policy refused");
                current = () -> true;
            } else {
                if (source == null) throw new IOException("Tor route unavailable");
                current = source.currentFor(expected);
                if (!current.getAsBoolean()) throw new IOException("Tor route stale");
            }
        } catch (IOException | RuntimeException unavailable) { routeFail(callback, Failure.STALE); return; }
        fixedMode = true;
        fixedRetired = false;
        proxyCleared = true;
        draining = false;
        routeIdentity = expected;
        route = null;
        state = State.STARTING;
        final var member = new Member();
        setRouteCallback(member, callback);
        members.put(owner, member);
        if (expected.policy() == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION) {
            try {
                transportObservation = source.observe(() -> {
                    final var active = runtime.token();
                    if (fixedMode && !fixedRetired && active != null && !active.isCurrent()) retireFixed(Failure.STALE);
                });
            } catch (RuntimeException unavailable) {
                retireFixed(Failure.STALE);
                return;
            }
        }
        if (!runtime.prepare(expected, current)) retireFixed(Failure.STALE);
        notifyAvailability();
    }

    public boolean isRouteReady(Object owner, RouteLease lease) {
        backend.assertMainThread();
        final var member = members.get(owner);
        return fixedMode && !fixedRetired && state == State.READY && member != null
                && member.ready && member.lease == lease && lease != null && lease.isCurrent();
    }

    boolean retiringDirectRoute() {
        backend.assertMainThread();
        return fixedMode && fixedRetired && NativeRouteIdentity.direct().equals(routeIdentity);
    }

    /** Explicit resource check only. No retained acquisition or navigation is resumed. */
    public void retryRetirement() {
        backend.assertMainThread();
        if (fixedMode && fixedRetired) runtime.checkRetirement();
    }

    public Availability availability() {
        backend.assertMainThread();
        if (preparation != null && privateCohort == null) return Availability.PREPARING;
        if (privateCohort != null && privateCohort.finished) return Availability.RETIRING;
        if (state == State.CLEAR_FAILED) return Availability.QUARANTINED;
        if (fixedMode && runtime.state() == NativeRouteRuntime.State.BLOCKED) return Availability.RETIREMENT_BLOCKED;
        if (state == State.CLEARING) return Availability.CLEARING;
        if (fixedMode && (fixedRetired || (runtimeToken != null && !runtimeToken.isCurrent()))) return Availability.RETIRING;
        if (state == State.IDLE) return Availability.IDLE;
        if (state == State.READY) return Availability.READY;
        if (state == State.APPLY_FAILED || state == State.RETIRED) return Availability.FAILED;
        return Availability.PREPARING;
    }

    public Observation observeAvailability(Runnable changed) {
        backend.assertMainThread();
        final var observation = new AvailabilityObservation(Objects.requireNonNull(changed));
        observations.put(observation, Boolean.TRUE);
        observation.post();
        return observation;
    }

    private final class AvailabilityObservation implements Observation {
        final Runnable changed;
        boolean posted;
        AvailabilityObservation(Runnable changed) { this.changed = changed; }
        void post() {
            if (posted) return;
            posted = true;
            backend.post(() -> {
                backend.assertMainThread();
                posted = false;
                if (observations.containsKey(this)) safely(changed);
            });
        }
        @Override public void close() { backend.assertMainThread(); observations.remove(this); }
    }

    private void notifyAvailability() {
        for (final var observation : new ArrayList<>(observations.keySet())) observation.post();
    }

    private void runtimeChanged() {
        backend.assertMainThread();
        if (!fixedMode) return;
        if (!fixedRetired && state == State.STARTING && !members.isEmpty() && runtime.state() == NativeRouteRuntime.State.LIVE) {
            runtimeToken = runtime.token();
            route = runtimeToken.endpoint();
            beginApply();
        } else if (!fixedRetired && runtime.state() != NativeRouteRuntime.State.STARTING
                && runtime.state() != NativeRouteRuntime.State.LIVE) {
            retireFixed(runtime.failure() == NativeRouteRuntime.Failure.START ? Failure.BROKER_START : Failure.STALE);
        }
        finishFixed();
        notifyAvailability();
    }

    private void setRouteCallback(Member member, RouteCallback callback) {
        revoke(member);
        member.ready = false;
        member.granted = null;
        member.routePending = callback;
        member.version++;
    }

    private static void revoke(Member member) {
        if (member.lease != null) member.lease.valid.set(false);
        member.lease = null;
    }

    private void grantRoute(Object owner, Member member) {
        if (fixedRetired || runtimeToken == null || !runtimeToken.isCurrent()) { retireFixed(Failure.STALE); return; }
        final var callback = member.routePending;
        final long version = member.version;
        final var lease = new RouteLease(runtimeToken);
        revoke(member);
        member.lease = lease;
        member.ready = true;
        backend.post(() -> {
            backend.assertMainThread();
            if (!fixedMode || fixedRetired || state != State.READY || members.get(owner) != member
                    || member.version != version || member.routePending != callback || member.lease != lease) return;
            if (!lease.isCurrent()) { retireFixed(Failure.STALE); return; }
            member.routePending = null;
            member.granted = callback;
            safely(() -> callback.acquired(lease));
        });
    }

    private void retireFixed(Failure reason) {
        if (!fixedMode || fixedRetired) return;
        fixedRetired = true;
        draining = true;
        // Revoke every grant before enqueueing any callback or asking the worker to close sockets.
        for (final var member : members.values()) { revoke(member); member.ready = false; }
        runtime.retire();
        if (transportObservation != null) {
            final var observation = transportObservation;
            transportObservation = null;
            safely(observation::close);
        }
        for (final var entry : members.entrySet()) {
            final var owner = entry.getKey();
            final var member = entry.getValue();
            final var pending = member.routePending;
            final var granted = member.granted;
            final long version = member.version;
            member.routePending = null;
            member.granted = null;
            if (pending != null || granted != null) backend.post(() -> {
                backend.assertMainThread();
                if (members.get(owner) != member || member.version != version) return;
                if (pending != null) safely(() -> pending.failed(reason));
                else safely(() -> granted.invalidated(reason));
            });
        }
        if (state == State.STARTING || state == State.READY) state = State.RETIRED;
        drainFixed();
        notifyAvailability();
    }

    private void drainFixed() {
        if (!fixedMode || !members.isEmpty()) return;
        if (state == State.APPLYING || state == State.CLEARING || state == State.CLEAR_FAILED) return;
        if (!proxyCleared) beginClear();
        else finishFixed();
    }

    private void finishFixed() {
        if (!fixedMode || !fixedRetired || !members.isEmpty() || !proxyCleared
                || runtime.state() != NativeRouteRuntime.State.EMPTY
                || state == State.APPLYING || state == State.CLEARING || state == State.CLEAR_FAILED) return;
        if (privateCohort != null) privateCohort.finished = true;
        runtimeToken = null;
        routeIdentity = null;
        route = null;
        fixedMode = false;
        fixedRetired = false;
        draining = false;
        state = State.IDLE;
        notifyAvailability();
    }

    private void routeFail(RouteCallback callback, Failure reason) {
        backend.post(() -> safely(() -> callback.failed(reason)));
    }

    private static void safely(Runnable notification) {
        try { notification.run(); } catch (RuntimeException ignored) { }
    }

    private static final class ControllerSource implements RouteSource {
        private final TorController controller;
        ControllerSource(TorController controller) { this.controller = controller; }
        @Override public NativeRouteIdentity readyIdentity() throws IOException {
            final var route = controller.requireReadyRoute();
            return NativeRouteIdentity.tor(route.generation, route.endpoint);
        }
        @Override public BooleanSupplier currentFor(NativeRouteIdentity expected) throws IOException {
            final var route = controller.requireReadyRoute();
            if (!NativeRouteIdentity.tor(route.generation, route.endpoint).equals(expected)) throw new IOException("Tor route changed");
            return route::isCurrent;
        }
        @Override public Observation observe(Runnable changed) {
            final TorController.Listener listener = ignored -> changed.run();
            controller.addListener(listener);
            return () -> controller.removeListener(listener);
        }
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
            String host = NativeRouteRuntime.numericLoopback(endpoint).getAddress().getHostAddress();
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
