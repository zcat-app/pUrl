package crypto.crab.app.purl.i2p;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Network;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;

import java.util.UUID;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.io.IOException;
import android.webkit.WebView;
import android.view.ViewGroup;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;

/** One production private-generation owner. RUN stays behind named missing admission proofs; no Visit API.
 * Action methods are package-private until the complete B-12 flow has passed its separate gates.
 */
public final class I2pController {
    private static I2pController instance;
    private final Application app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor observations = worker("purl-i2p-observation", 4), commands = worker("purl-i2p-command", 8);
    private final I2pClientDisposals clientDisposals = new I2pClientDisposals(I2pController::requireMain,
            worker("purl-i2p-client-disposal", 1), action -> {
                if (!main.post(action)) throw new java.util.concurrent.RejectedExecutionException("Parent main unavailable");
            }, new I2pClientDisposals.Owner() {
                @Override public I2pClientDisposals.Task next() {
                    final var value = active;
                    if (value != null) for (final var renderer : value.renderers.values()) {
                        if (renderer.disposal != null && renderer.disposal.available()) return renderer.disposal;
                    }
                    return null;
                }
                @Override public void completed(I2pClientDisposals.Task task) { clientDisposed(task); }
                @Override public void failed(I2pClientDisposals.Task task) { clientDisposalFailed(task); }
                @Override public void changed(I2pClientDisposals.Task task) {
                    progress(((RendererRoute) task.owner).preparation);
                }
            });
    private final AndroidI2pParentAdmission parentFacts;
    private volatile Preparation active;
    private final crypto.crab.app.purl.ui.web.I2pDebuggerCapacity debuggerCapacity = new crypto.crab.app.purl.ui.web.I2pDebuggerCapacity();
    private I2pNamingCodec.Snapshot naming;
    private I2pNamingStore.Status namingStatus = I2pNamingStore.Status.UNAVAILABLE;
    private boolean namingRead;
    private long namingRevision;
    private I2pNamingSession namingSession;
    private NamingRead namingObservation;
    private static final class NamingRead {
        final Consumer<I2pNamingStore.Status> completed;
        I2pNamingSession.Editor editor;
        I2pNamingSession.Watch watch;
        Runnable changed, retireTimeout;
        I2pNamingCodec.Snapshot snapshot;
        I2pNamingStore.Status status = I2pNamingStore.Status.UNAVAILABLE;
        boolean closing, waitingForRetire;
        NamingRead(Consumer<I2pNamingStore.Status> completed) { this.completed = completed; }
    }
    private I2pWriterOwnership.Retired lastRetiredWriter;

    public static void install(Application app) {
        requireMain();
        if (instance != null) throw new IllegalStateException("I2P parent already installed");
        // Worker App branches do not reach installation. Observer installation must precede Activities.
        if (I2pPreparationService.isWorkerProcess(app)) throw new IllegalStateException("Parent process required");
        instance = new I2pController(app);
    }
    static I2pController get() { requireMain(); if (instance == null) throw new IllegalStateException("Parent unavailable"); return instance; }
    private I2pController(Application app) {
        this.app = app;
        AndroidI2pParentAdmission observed = null;
        try { observed = AndroidI2pParentAdmission.observe(app, this::parentEvent, this::owningActivityStopped, this::beforeOwningActivityStopped); }
        catch (RuntimeException unavailable) { /* No I2P action may proceed; ordinary routes still open normally. */ }
        parentFacts = observed;
    }

    /**
     * Number of trusted names in the already-accepted local snapshot, or -1 (unknown) whenever that snapshot is not present, a read is
     * in progress, the session has no revision to compare, or the naming revision changed since the read. Pure presentation value:
     * no lookup, I/O, session open, preparation, mapping acceptance, route or native authority, and never a guess.
     */
    int cachedTrustedNameCount() {
        requireMain();
        return naming != null && namingStatus == I2pNamingStore.Status.PRESENT && !namingRead && namingSession != null
                && namingSession.revision() == namingRevision ? naming.entries.size() : -1;
    }

    /** Display evidence only. Never claims naming, a generation or writer authority. */
    void observeIdentity(Consumer<I2pWriterOwnership.IdentityAdmission> completed) {
        requireMain();
        try {
            observations.execute(() -> {
                final var observation = I2pWriterOwnership.identityAdmission(app, false);
                main.post(() -> completed.accept(observation));
            });
        } catch (RuntimeException rejected) {
            completed.accept(I2pWriterOwnership.IdentityAdmission.UNAVAILABLE);
        }
    }

    record StartAuthority(I2pWriterOwnership.IdentityAdmission identity, I2pNamingStore.Status naming) { }

    /** One synchronously claimed local read spans both asynchronous observations. It is not a
     * native reservation or writer promise. A second visible Start cannot queue a competing read.
     */
    void readStartAuthority(boolean explicitFirstIdentity, java.util.function.BooleanSupplier permitted,
                            Consumer<StartAuthority> completed) {
        requireMain(); java.util.Objects.requireNonNull(completed); claimNamingRead();
        try {
            observations.execute(() -> {
                final var result = I2pWriterOwnership.identityAdmission(app, explicitFirstIdentity);
                main.post(() -> {
                    if (!permitted.getAsBoolean() || result != I2pWriterOwnership.IdentityAdmission.ADMITTED) {
                        namingRead = false;
                        completed.accept(new StartAuthority(result, I2pNamingStore.Status.UNAVAILABLE));
                    } else {
                        // Retain the same shared admission; no Activity callback or main-loop yield
                        // separates identity observation from acquiring the actual naming reader.
                        beginNamingRead(status -> completed.accept(new StartAuthority(result, status)));
                    }
                });
            });
        } catch (RuntimeException rejected) {
            namingRead = false;
            completed.accept(new StartAuthority(I2pWriterOwnership.IdentityAdmission.UNAVAILABLE,
                    I2pNamingStore.Status.UNAVAILABLE));
        }
    }

    /** Explicit local read via the existing single naming writer/route-exclusion owner. No setup,
     * empty-store initialization, reset, mapping acceptance or network action is inferred here.
     */
    void readNamingAuthority(Consumer<I2pNamingStore.Status> completed) {
        requireMain(); java.util.Objects.requireNonNull(completed); claimNamingRead();
        beginNamingRead(completed);
    }
    private void claimNamingRead() {
        requireMain();
        if (namingRead || (active != null
                && active.owner.snapshot().retirement != I2pGenerationOwner.Retirement.COMPLETE))
            throw new IllegalStateException("Naming observation unavailable while preparation is owned");
        namingRead = true; naming = null; namingStatus = I2pNamingStore.Status.UNAVAILABLE;
    }
    private void beginNamingRead(Consumer<I2pNamingStore.Status> completed) {
        if (namingSession == null) namingSession = AndroidI2pNamingSession.get(app);
        final var read = new NamingRead(completed); namingObservation = read;
        read.changed = () -> main.post(() -> progressNamingRead(read));
        read.watch = namingSession.observe(read.changed);
        final var attempt = namingSession.tryOpenOrRetiring();
        read.editor = attempt.editor;
        if (read.editor == null) {
            if (attempt.retiring) {
                read.waitingForRetire = true;
                read.retireTimeout = () -> {
                    if (read == namingObservation && read.editor == null) finishNamingRead(read);
                };
                main.postDelayed(read.retireTimeout, 1000);
                return;
            }
            finishNamingRead(read); return;
        }
        main.post(() -> progressNamingRead(read));
    }
    private void progressNamingRead(NamingRead read) {
        requireMain(); if (read != namingObservation) return;
        if (read.editor == null) {
            if (!read.waitingForRetire) return;
            final var attempt = namingSession.tryOpenOrRetiring();
            read.editor = attempt.editor;
            if (read.editor == null) {
                if (!attempt.retiring) finishNamingRead(read);
                return;
            }
            read.waitingForRetire = false;
            if (read.retireTimeout != null) { main.removeCallbacks(read.retireTimeout); read.retireTimeout = null; }
        }
        final var view = read.editor.view();
        if (!read.closing && view.phase != I2pNamingSession.Phase.READING) {
            read.status = view.status;
            read.snapshot = view.phase == I2pNamingSession.Phase.READY
                    && view.status == I2pNamingStore.Status.PRESENT ? view.snapshot : null;
            read.closing = true; read.editor.close();
        }
        if (read.closing && !read.editor.isWorking() && !namingSession.isBusy()) {
            if (namingSession.isWriterBlocked() || view.phase == I2pNamingSession.Phase.CLOSE_FAILED) {
                read.status = I2pNamingStore.Status.UNAVAILABLE; read.snapshot = null;
            }
            finishNamingRead(read);
        }
    }
    private void finishNamingRead(NamingRead read) {
        if (read != namingObservation) return;
        if (read.retireTimeout != null) { main.removeCallbacks(read.retireTimeout); read.retireTimeout = null; }
        if (read.watch != null) read.watch.close();
        namingObservation = null; namingRead = false; naming = read.snapshot; namingStatus = read.status;
        namingRevision = namingSession.revision();
        read.completed.accept(namingStatus);
    }

    static final class Preparation {
        final I2pGenerationOwner owner;
        final I2pPreparationAdmission admission;
        final Network network;
        final long confirmedStart;
        final String epoch = UUID.randomUUID().toString().replace("-", "");
        final AtomicBoolean binderDead = new AtomicBoolean();
        final AtomicBoolean polling = new AtomicBoolean();
        I2pGenerationOwner.Cohort cohort;
        NativeFormProxyCoordinator registry;
        NativeFormProxyCoordinator.PreparationReservation reservation;
        I2pProcessIdentity.Snapshot parentIdentity, workerIdentity;
        I2pGenerationOwner.Worker worker;
        String boot, workerNonce;
        volatile IBinder binder;
        IBinder conflictingBinder, parentEndpoint;
        ServiceConnection connection;
        long dispatchedAt, preIdentityWaitStart;
        boolean bound, dispatched, bindingFailed, prepared, stopQueued,
                observationFailed, preIdentityPolling, preIdentityFailed, preIdentityStopIssued, nativeCleanupFailed, protocolConflict, tickPosted, runRequested, firstReadySent;
        volatile boolean processAbsent, engineReadyObserved;
        ReadyRoute readyRoute;
        NativeFormProxyCoordinator.PrivateCohort nativeCohort;
        final IdentityHashMap<WebView, RendererRoute> renderers = new IdentityHashMap<>();
        String runRefusal, observedStage;
        int brokerPort;
        volatile I2pConnectionTimes connectionTimes;
        boolean explicitFirstIdentity;
        I2pRunFence runFence;
        boolean terminalPending, terminalObserved;
        I2pWireTerminalMap terminalMap;
        I2pWriterOwnership.Retired priorWriter, retiredWriter;
        I2pNamingSession.RouteUse namingUse;
        I2pNamingSession.Watch namingWatch;
        Runnable namingChanged;
        boolean namingReleased;
        boolean writerObservationPending, writerObservationFailed;
        Preparation(Activity activity, long start, I2pRoutePolicy policy,
                    I2pParentAdmissionFacts.Snapshot facts, Network network,
                    Consumer<I2pGenerationOwner.Snapshot> changed) {
            confirmedStart = start; this.network = network;
            owner = new I2pGenerationOwner(start, SystemClock::elapsedRealtime, policy, facts.network.token, activity);
            admission = new I2pPreparationAdmission(facts, owner, activity);
            admission.observe(admission.initialOwner(), activity, changed);
        }
    }

    /** Exact authenticated engine incarnation. Not a renderer lease or navigation permission.
     * The identity/endpoint cannot be supplied by an Activity or reconstructed from its intent.
     */
    static final class ReadyRoute {
        private final Preparation preparation;
        private final NativeRouteIdentity identity;
        private ReadyRoute(Preparation preparation, NativeRouteIdentity identity) {
            this.preparation = preparation; this.identity = identity;
        }
        boolean isCurrent() {
            final var cohort = preparation.nativeCohort;
            return engineCurrent(preparation) && cohort != null && cohort.isCurrent();
        }
    }
    interface RendererCallback {
        void ready(RendererRoute route);
        /** Invalidate captures/calls/retained responses immediately. Controller then destroys view. */
        void refused(NativeFormProxyCoordinator.Failure reason);
    }
    /** Actual renderer + exact owner session + native lease. No caller-provided ready booleans. */
    public static final class RendererRoute {
        private final Preparation preparation;
        private final WebView view;
        private final I2pGenerationOwner.Session session;
        private final I2pPreparationAdmission.Owner visibleOwner;
        private final Object activity;
        private final RendererCallback callback;
        private volatile boolean retired;
        private boolean destroyed;
        private I2pGenerationOwner.Visit initialVisit;
        private I2pClientDisposals.Task disposal;
        private volatile NativeFormProxyCoordinator.RouteLease lease;
        private volatile I2pGenerationOwner.Ready ready;
        private volatile okhttp3.OkHttpClient client;
        private RendererRoute(Preparation preparation, WebView view, I2pGenerationOwner.Session session,
                              RendererCallback callback, I2pPreparationAdmission.Owner visibleOwner, Object activity) {
            this.preparation = preparation; this.view = view; this.session = session; this.callback = callback;
            this.visibleOwner = visibleOwner; this.activity = activity;
        }
        /** Safe on request threads, with no WebView access or main-thread wait. */
        public boolean isCurrent() {
            final var currentLease = lease; final var currentReady = ready;
            return !retired && preparation.admission.current(visibleOwner, activity) && engineCurrent(preparation)
                    && currentLease != null && currentLease.isCurrent() && currentReady != null
                    && preparation.owner.isCurrent(currentReady) && !retired;
        }
        public InetSocketAddress endpoint() throws IOException {
            if (!isCurrent()) throw new IOException("I2P renderer route unavailable");
            return lease.endpoint();
        }
        public boolean admits(String exactUrl) {
            final var destination = I2pVisitDestination.parse(exactUrl);
            return destination != null && I2pBrowsingCapabilities.supportsPort(destination.port) && isCurrent()
                    && preparation.owner.policy().admit(destination.host, destination.port) != null;
        }
        public okhttp3.OkHttpClient client() throws IOException {
            if (!isCurrent() || client == null) throw new IOException("I2P renderer client retired");
            return client;
        }
        /** Shared across renderers and old-generation main-process cleanup; no route authority. */
        public crypto.crab.app.purl.ui.web.I2pDebuggerCapacity.Claim reserveDebugger() throws IOException {
            if (!isCurrent()) throw new IOException("I2P debugger route unavailable");
            final var claim = instance.debuggerCapacity.tryAcquire();
            if (!isCurrent()) { if (claim != null) claim.releaseIfUnattached(); throw new IOException("I2P debugger route retired"); }
            return claim;
        }

        /** Create only after eligible-handle admission. Observation itself grants no request permission. */
        public I2pRequestTiming newRequestTiming() throws IOException {
            if (!isCurrent()) throw new IOException("I2P renderer timing unavailable");
            return new I2pRequestTiming(this, new I2pRequestTiming.Source() {
                @Override public boolean current() { return RendererRoute.this.isCurrent(); }
                @Override public InetSocketAddress endpoint() throws IOException { return RendererRoute.this.endpoint(); }
                @Override public I2pConnectionTimes times() { return preparation.connectionTimes; }
                @Override public long nowMs() { return SystemClock.elapsedRealtime(); }
                @Override public long sessionRemainingMs() { return preparation.owner.snapshot().deadlines.remainingMs; }
            });
        }
        NativeFormProxyCoordinator.RouteLease nativeLease() { return lease; }
        boolean owns(WebView expected) { return view == expected; }
    }
    ReadyRoute readyRoute(Preparation value) {
        requireMain();
        return value == active && value != null && value.admission.current()
                && value.readyRoute != null && value.readyRoute.isCurrent() ? value.readyRoute : null;
    }
    ReadyRoute readyRoute(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity) {
        requireMain(); return value != null && value.admission.current(owner, activity) ? readyRoute(value) : null;
    }
    NativeRouteIdentity readyIdentity(Preparation value, I2pPreparationAdmission.Owner owner,
                                      Activity activity) throws IOException {
        final var route = readyRoute(value, owner, activity);
        if (route == null) throw new IOException("Exact I2P owner route unavailable");
        return route.identity;
    }
    NativeRouteIdentity readyIdentity(Preparation value) throws IOException {
        final var route = readyRoute(value);
        if (route == null) throw new IOException("Exact I2P engine route unavailable");
        return route.identity;
    }

    private static boolean engineCurrent(Preparation value) {
        return value != null && value.runRequested && value.engineReadyObserved && value.worker != null
                && value.namingUse != null && value.namingUse.isCurrent()
                && !value.binderDead.get() && value.owner.snapshot().cause == null
                && (value.admission.current() || value.admission.configurationGap());
    }

    /** Acquisition performs no navigation. Only the current attached owner may add a renderer. */
    RendererRoute acquireRenderer(Preparation value, I2pPreparationAdmission.Owner visibleOwner,
                                  Activity activity, WebView view, String initialUrl, RendererCallback callback) throws IOException {
        requireMain();
        if (value == null || value != active || !value.admission.current(visibleOwner, activity)
                || !parentFacts.isVisibleActivity(activity) || view == null || callback == null
                || value.readyRoute == null || !value.readyRoute.isCurrent() || value.renderers.containsKey(view))
            throw new IOException("Exact I2P generation and renderer required");
        final var session = value.owner.join(view);
        if (session == null) throw new IOException("I2P owner retired");
        final var renderer = new RendererRoute(value, view, session, callback, visibleOwner, activity);
        if (initialUrl != null) renderer.initialVisit = value.owner.prepareInitialVisit(session, initialUrl);
        value.renderers.put(view, renderer);
        value.registry.acquirePrivate(view, value.nativeCohort, new NativeFormProxyCoordinator.RouteCallback() {
            @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) {
                if (renderer.retired || value != active || !value.admission.current(visibleOwner, activity)
                        || !value.readyRoute.isCurrent() || !lease.isCurrent()
                        || !value.readyRoute.identity.equals(lease.identity())
                        || !value.registry.isRouteReady(view, lease)) { invalidated(NativeFormProxyCoordinator.Failure.STALE); return; }
                final var full = value.owner.reportFullReady(session, value.worker, value.cohort, view, lease);
                if (full == null) { invalidated(NativeFormProxyCoordinator.Failure.STALE); return; }
                renderer.lease = lease; renderer.ready = full;
                // Fixed SOCKS only; normal platform TLS verification is unchanged. Redirects are
                // traversed by the existing pre-connection admission helper, never by OkHttp.
                renderer.client = new okhttp3.OkHttpClient.Builder()
                        .proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS, lease.endpoint()))
                        .dns(host -> { throw new java.net.UnknownHostException("Ordinary I2P destination DNS refused"); })
                        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false)
                        .connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
                        .writeTimeout(30, TimeUnit.SECONDS)
                        .eventListenerFactory(call -> {
                            final var timing = call.request().tag(I2pRequestTiming.class);
                            return timing == null ? okhttp3.EventListener.NONE : timing.listenerFor(renderer, call);
                        })
                        .addInterceptor(chain -> {
                            if (!renderer.admits(chain.request().url().toString())) throw new IOException("I2P request refused");
                            return chain.proceed(chain.request());
                        }).build();
                try { callback.ready(renderer); }
                catch (RuntimeException failedDisplay) { destroyRenderer(renderer); }
                progress(value); // Original full-ready observation is sent to the same worker clock.
            }
            @Override public void failed(NativeFormProxyCoordinator.Failure reason) { invalidated(reason); }
            @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) {
                if (renderer.retired) return;
                try { callback.refused(reason); } catch (RuntimeException ignored) { }
                destroyRenderer(renderer); progress(value);
            }
        });
        return renderer;
    }

    /** Must follow the caller's capture/call/response invalidation. Never releases on failed destroy. */
    boolean destroyRenderer(RendererRoute renderer) {
        requireMain();
        if (renderer == null) return true;
        final var value = renderer.preparation;
        if (renderer.retired) return renderer.destroyed && !value.nativeCleanupFailed;
        renderer.retired = true;
        value.registry.cancelPending(renderer.view);
        try {
            renderer.view.getSettings().setJavaScriptEnabled(false);
            renderer.view.getSettings().setBlockNetworkLoads(true); renderer.view.stopLoading();
            if (renderer.view.getParent() instanceof ViewGroup)
                ((ViewGroup) renderer.view.getParent()).removeView(renderer.view);
            renderer.view.destroy();
        } catch (RuntimeException failedDestroy) {
            value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort); return false;
        }
        return releaseRendererAfterDestroy(renderer);
    }
    /** Shared WebActivity calls only after its actual successful WebView.destroy and workload
     * invalidation. Retain membership until the original off-main client disposal completes.
     * The return value admits destruction/cleanup; it does not prove final native retirement.
     */
    boolean releaseRendererAfterDestroy(RendererRoute renderer) {
        requireMain();
        if (renderer == null) return true;
        final var value = renderer.preparation;
        renderer.retired = true;
        renderer.destroyed = true;
        if (renderer.disposal == null) {
            if (value.renderers.get(renderer.view) != renderer) {
                value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort); return false;
            }
            final var originalClient = renderer.client;
            renderer.disposal = new I2pClientDisposals.Task(renderer, () -> {
                requireClientDisposalThread();
                if (originalClient != null) originalClient.dispatcher().cancelAll();
            }, () -> {
                requireClientDisposalThread();
                if (originalClient != null) originalClient.connectionPool().evictAll();
            });
        }
        clientDisposals.drain();
        return !value.nativeCleanupFailed;
    }

    private void clientDisposed(I2pClientDisposals.Task task) {
        requireMain();
        final var renderer = (RendererRoute) task.owner;
        final var value = renderer.preparation;
        if (value != active || renderer.disposal != task || !renderer.retired || !renderer.destroyed
                || value.renderers.get(renderer.view) != renderer)
            throw new IllegalStateException("Original destroyed renderer disposal required");
        value.registry.releaseAfterDestroy(renderer.view);
        value.owner.closeSession(renderer.session); value.renderers.remove(renderer.view);
    }

    private void clientDisposalFailed(I2pClientDisposals.Task task) {
        requireMain();
        final var renderer = (RendererRoute) task.owner;
        if (renderer.disposal != task) return;
        final var value = renderer.preparation;
        value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort);
    }

    private static void requireClientDisposalThread() {
        if (Looper.myLooper() == Looper.getMainLooper())
            throw new IllegalStateException("I2P client disposal must leave the main thread");
    }

    boolean consumeInitialVisit(RendererRoute renderer, String exactUrl) {
        requireMain();
        if (renderer == null || !renderer.admits(exactUrl)) return false;
        final var visit = renderer.initialVisit;
        renderer.initialVisit = null;
        return exactUrl.equals(renderer.preparation.owner.consume(visit, renderer.ready)) && renderer.isCurrent();
    }

    void discardInitialVisit(RendererRoute renderer) {
        requireMain();
        if (renderer == null || renderer.initialVisit == null) return;
        renderer.preparation.owner.cancelVisit(renderer.initialVisit);
        renderer.initialVisit = null;
    }

    /** A fresh explicit Load is a one-use owner receipt; status callbacks never call this method. */
    String consumeLoad(RendererRoute renderer, String exactUrl) throws IOException {
        requireMain();
        final var destination = I2pVisitDestination.parse(exactUrl);
        if (renderer == null || destination == null || !renderer.isCurrent()
                || renderer.preparation.owner.policy().admit(destination.host, destination.port) == null)
            throw new IOException("I2P Load refused");
        final var owner = renderer.preparation.owner;
        final var visit = owner.prepareLoad(renderer.ready, exactUrl);
        final var accepted = owner.consume(visit, renderer.ready);
        if (accepted == null || !renderer.isCurrent()) throw new IOException("I2P Load retired");
        return accepted;
    }

    /** Exact handle and actual Activity incarnation; one display cannot replace another. */
    I2pPreparationAdmission.Owner ownerFor(Preparation value, Activity activity) {
        requireMain(); return value != null && value == active ? value.admission.find(activity) : null;
    }
    boolean observePreparation(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity,
                               Consumer<I2pGenerationOwner.Snapshot> changed) {
        requireMain();
        if (value == null || value != active || !value.admission.observe(owner, activity, changed)) return false;
        progress(value); return true;
    }
    void removePreparationObserver(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity,
                                   Consumer<I2pGenerationOwner.Snapshot> changed) {
        requireMain(); if (value != null && value == active) value.admission.removeObserver(owner, activity, changed);
    }
    // Existing PREPARE fixture initial-owner API, never used by the shared production Activity path.
    boolean observePreparation(Preparation value, Consumer<I2pGenerationOwner.Snapshot> changed) {
        requireMain();
        if (value == null || value != active) return false;
        final var owner = value.admission.initialOwner();
        if (!value.admission.observe(owner, value.admission.activity(owner), changed)) return false;
        progress(value); return true;
    }
    void removePreparationObserver(Preparation value, Consumer<I2pGenerationOwner.Snapshot> changed) {
        requireMain(); if (value != null && value == active) {
            final var owner = value.admission.initialOwner();
            value.admission.removeObserver(owner, value.admission.activity(owner), changed);
        }
    }
    I2pGenerationOwner.Snapshot preparationSnapshot(Preparation value) {
        requireMain(); return value != null && value == active ? value.owner.snapshot() : null;
    }

    enum StartRefusal { NONE, OBSERVATION, OTHER_OWNER, FOREGROUND, DEVICE_LOCKED, DEVICE_INACTIVE,
        NETWORK, METERED, NATIVE_CONFLICT, NATIVE_UNSUPPORTED, NATIVE_CONFIGURATION, UNSUPPORTED_PORT }
    /** Prompt explicit-action preflight only, no retained permission, reservation or startup effect. */
    StartRefusal startRefusal(Activity activity) { return startRefusal(activity, null); }
    StartRefusal startRefusal(Activity activity, I2pVisitDestination destination) {
        requireMain();
        if (destination != null && !I2pBrowsingCapabilities.supportsPort(destination.port))
            return StartRefusal.UNSUPPORTED_PORT;
        if (parentFacts == null) return StartRefusal.OBSERVATION;
        if (namingRead) return StartRefusal.OTHER_OWNER;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || !parentFacts.isVisibleActivity(activity)) return StartRefusal.FOREGROUND;
        final var facts = parentFacts.refreshDeviceState();
        final var condition = parentRefusal(facts.refusal);
        if (condition != StartRefusal.NONE) return condition;
        if (parentFacts.networkFor(facts) == null) return StartRefusal.NETWORK;
        if (active != null && active.owner.snapshot().retirement != I2pGenerationOwner.Retirement.COMPLETE)
            return compatible(active, activity, destination, facts) ? StartRefusal.NONE : StartRefusal.OTHER_OWNER;
        final var failure = NativeFormProxyCoordinator.getInstance(app).preparationFailure();
        return failure == null ? StartRefusal.NONE : switch (failure) {
            case UNSUPPORTED -> StartRefusal.NATIVE_UNSUPPORTED;
            case BUSY -> StartRefusal.NATIVE_CONFLICT;
            default -> StartRefusal.NATIVE_CONFIGURATION;
        };
    }

    static StartRefusal parentRefusal(I2pParentAdmissionFacts.Refusal refusal) {
        return switch (refusal) {
            case NONE -> StartRefusal.NONE;
            case VISIBILITY -> StartRefusal.FOREGROUND;
            case DEVICE_LOCKED -> StartRefusal.DEVICE_LOCKED;
            case DEVICE_INACTIVE -> StartRefusal.DEVICE_INACTIVE;
            case METERED -> StartRefusal.METERED;
            case CLOSED, DEVICE_UNKNOWN, OBSERVATION_FAILED -> StartRefusal.OBSERVATION;
            default -> StartRefusal.NETWORK;
        };
    }

    // Capture before the explicit-action recheck. A newer positive observation
    // cannot substitute for the original callback interval during local I/O.
    I2pParentAdmissionFacts.Snapshot confirmationFacts() {
        requireMain();
        return parentFacts == null ? null : parentFacts.snapshot();
    }

    private boolean compatible(Preparation value, Activity activity, I2pVisitDestination destination,
                               I2pParentAdmissionFacts.Snapshot facts) {
        return destination != null && parentFacts.isVisibleActivity(activity)
                && value.network.equals(parentFacts.networkFor(facts)) && value.namingUse != null && value.namingUse.isCurrent()
                && value.admission.compatible(facts, destination.host, destination.port)
                && (value.nativeCohort != null ? value.nativeCohort.isCurrent()
                    : value.reservation != null && value.reservation.isCurrent());
    }
    boolean hasActivePreparation() {
        requireMain();
        return active != null && active.owner.snapshot().retirement != I2pGenerationOwner.Retirement.COMPLETE;
    }

    /** Explicit compatible join only: no naming writer, new reservation, dispatch, RUN or clock. */
    Preparation joinPreparation(Activity activity, I2pVisitDestination destination,
                                Consumer<I2pGenerationOwner.Snapshot> changed) {
        requireMain(); final var value = active;
        if (value == null || value.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE) return null;
        if (changed == null || activity == null || activity.isFinishing() || activity.isDestroyed()
                || !compatible(value, activity, destination, parentFacts.refreshDeviceState()))
            throw new IllegalStateException("Existing I2P generation is incompatible or unavailable");
        final var joined = value.admission.join(parentFacts.snapshot(), destination.host, destination.port, activity);
        if (joined == null) throw new IllegalStateException("Current visible I2P owner required");
        value.admission.observe(joined, activity, changed); progress(value); return value;
    }

    /** Already-read local authority only; no DNS, lookup or implicit mapping trust. */
    boolean admitsNaming(I2pVisitDestination destination) {
        requireMain();
        return destination != null && naming != null && namingStatus == I2pNamingStore.Status.PRESENT
                && naming.policy().admit(destination.host, destination.port) != null;
    }

    /** Called only after an explicit preparation decision; consumes a real previously read authority. */
    Preparation beginPreparation(Activity activity, Consumer<I2pGenerationOwner.Snapshot> changed) {
        return beginPreparation(activity, changed, SystemClock.elapsedRealtime(), confirmationFacts());
    }

    Preparation beginPreparation(Activity activity, Consumer<I2pGenerationOwner.Snapshot> changed,
                                 long confirmedAt, I2pParentAdmissionFacts.Snapshot confirmed) {
        requireMain();
        if (parentFacts == null) throw new IllegalStateException("Parent network/device observation unavailable");
        if (activity == null || changed == null || activity.isFinishing() || activity.isDestroyed()
                || namingRead || namingStatus != I2pNamingStore.Status.PRESENT || naming == null
                || !parentFacts.isVisibleActivity(activity)
                || (active != null && active.owner.snapshot().retirement != I2pGenerationOwner.Retirement.COMPLETE))
            throw new IllegalStateException("Preparation owner or accepted naming authority unavailable");
        parentFacts.refreshDeviceState();
        final var network = parentFacts.networkFor(confirmed);
        if (network == null) throw new IllegalStateException("Original network admission expired");
        final var use = namingSession == null ? null : namingSession.tryJoin(namingRevision, naming.generation);
        if (use == null) throw new IllegalStateException("Exact local naming authority is busy or changed");
        final Preparation value;
        try {
            value = new Preparation(activity, confirmedAt, use.snapshot.policy(), confirmed, network, changed);
        } catch (RuntimeException refused) {
            // External callbacks can revoke the captured fence during construction. This use has
            // not reached native reservation, active ownership or dispatch, so no writer exists.
            use.releaseAfterRetirement();
            throw new IllegalStateException("Preparation admission changed before ownership transfer", refused);
        }
        value.namingUse = use; value.priorWriter = lastRetiredWriter;
        // The snapshot is consumed for this one attempt, never a permanent cached Start permission.
        naming = null; namingStatus = I2pNamingStore.Status.UNAVAILABLE;
        value.registry = NativeFormProxyCoordinator.getInstance(app);
        value.reservation = value.registry.reservePreparation(value.owner.epoch());
        if (value.reservation == null) {
            use.releaseAfterRetirement(); throw new IllegalStateException("Incompatible native registry ownership");
        }
        value.cohort = value.owner.reserveNative(value.owner.epoch());
        if (value.cohort == null) {
            final var released = value.registry.releasePreparation(value.owner.epoch(), value.reservation);
            if (released != null && released.matches(value.reservation)) use.releaseAfterRetirement();
            throw new IllegalStateException("Preparation expired before registry reservation");
        }
        active = value;
        value.namingChanged = () -> {
            if (!value.namingUse.isCurrent()) value.owner.revoke(I2pGenerationOwner.Cause.MAPPING_CHANGED);
            main.post(() -> progress(value));
        };
        value.namingWatch = namingSession.observe(value.namingChanged);
        try {
            observations.execute(() -> {
                I2pProcessIdentity.Snapshot identity = null; String boot = null;
                try { identity = I2pProcessIdentity.readSelf(); boot = I2pPreparationProtocol.boot(); }
                catch (Exception unavailable) { /* No dispatch has become possible. */ }
                final var captured = identity; final var capturedBoot = boot;
                main.post(() -> dispatch(value, captured, capturedBoot));
            });
        } catch (RuntimeException rejected) { value.owner.revoke(I2pGenerationOwner.Cause.START_FAILED); }
        progress(value);
        return value;
    }

    /** Original confirmed attempt only. Missing proofs refuse before RUN/writer/state/network effects. */
    void run(Preparation value, boolean explicitFirstIdentity) {
        requireMain();
        if (value == null || value != active || !value.prepared || value.worker == null || value.runRequested || value.terminalPending
                || !value.admission.current() || value.namingUse == null || !value.namingUse.isCurrent()
                || value.owner.snapshot().cause != null || !value.reservation.isCurrent())
            throw new IllegalStateException("Current prepared owner required");
        try { I2pRunAdmission.requireAvailable(); }
        catch (java.io.IOException missing) {
            value.runRefusal = missing.getMessage();
            terminate(value, I2pGenerationOwner.Cause.RESOURCE_REFUSAL); return;
        }
        value.runFence = new I2pRunFence(() -> {
            if (value != active || value.owner.snapshot().cause != null || value.namingUse == null
                    || !value.namingUse.isCurrent()) return I2pRunFence.TERMINAL;
            if (value.admission.current()) return I2pRunFence.OWNED;
            return value.admission.configurationGap() ? I2pRunFence.CONFIGURATION_GAP : I2pRunFence.TERMINAL;
        });
        value.terminalPending = true;
        try {
            observations.execute(() -> {
                I2pWireTerminalMap created = null;
                try {
                    created = I2pWireTerminalMap.create(app, I2pPreparationProtocol.terminalRecord(
                            value.epoch, value.workerNonce, value.boot, value.parentIdentity.pid,
                            value.parentIdentity.startTicks, value.worker.pid, value.worker.startTicks,
                            value.worker.uid, value.confirmedStart, value.owner.policy().namingGeneration()));
                } catch (Exception unavailable) { /* No engine/state effect; admission will close. */ }
                final var preparedMap = created;
                main.post(() -> {
                    value.terminalPending = false;
                    if (value != active || value.owner.snapshot().cause != null || !value.admission.current()
                            || value.namingUse == null || !value.namingUse.isCurrent()
                            || !value.reservation.isCurrent() || preparedMap == null
                            || !value.owner.claimRun(value.worker)) {
                        closeTerminalMap(preparedMap);
                        value.owner.revoke(I2pGenerationOwner.Cause.RESOURCE_REFUSAL); progress(value); return;
                    }
                    value.terminalMap = preparedMap;
                    value.runRequested = true; value.explicitFirstIdentity = explicitFirstIdentity;
                    queueCommand(value, I2pPreparationProtocol.RUN); progress(value);
                });
            });
        } catch (RuntimeException rejected) {
            value.terminalPending = false; value.owner.revoke(I2pGenerationOwner.Cause.RESOURCE_REFUSAL);
        }
        progress(value);
    }

    void cancel(Preparation value) { terminate(value, I2pGenerationOwner.Cause.CANCEL); }
    void stop(Preparation value) { terminate(value, I2pGenerationOwner.Cause.STOP); }
    void stop(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity) {
        requireMain();
        if (value != null && value == active && value.admission.current(owner, activity)) stop(value);
    }
    private void terminate(Preparation value, I2pGenerationOwner.Cause reason) {
        requireMain(); if (value == null || value != active) return;
        value.owner.revoke(reason); progress(value);
    }
    boolean ownerWithdrawn(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity) {
        requireMain(); return value != null && value == active && value.admission.withdrawn(owner, activity);
    }
    void cancelOwner(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity) {
        requireMain(); if (value == null || value != active || !value.admission.cancelOwner(owner, activity)) return;
        retireOwnerRenderers(value, owner); progress(value);
    }
    void closeOwner(Preparation value, I2pPreparationAdmission.Owner owner, Activity activity) {
        requireMain(); if (value == null || value != active || !value.admission.close(owner, activity)) return;
        retireOwnerRenderers(value, owner); progress(value);
    }
    private void retireOwnerRenderers(Preparation value, I2pPreparationAdmission.Owner owner) {
        for (final var renderer : new ArrayList<>(value.renderers.values())) {
            if (renderer.visibleOwner != owner || renderer.retired) continue;
            try { renderer.callback.refused(NativeFormProxyCoordinator.Failure.STALE); }
            catch (RuntimeException ignored) { }
            destroyRenderer(renderer);
        }
    }
    I2pGenerationOwner.Reattach configurationReceipt(Preparation value, I2pPreparationAdmission.Owner owner) {
        requireMain(); return value != null && value == active ? value.admission.receipt(owner) : null;
    }
    I2pGenerationOwner.Reattach configurationReceipt(Preparation value) {
        return value == null ? null : configurationReceipt(value, value.admission.initialOwner());
    }
    boolean reattach(Preparation value, I2pGenerationOwner.Reattach receipt, Activity activity) {
        return value != null && reattach(value, value.admission.initialOwner(), receipt, activity);
    }
    boolean reattach(Preparation value, I2pPreparationAdmission.Owner owner,
                     I2pGenerationOwner.Reattach receipt, Activity activity) {
        requireMain();
        if (value == null || value != active || receipt == null || activity == null
                || activity.isFinishing() || activity.isDestroyed() || !parentFacts.isVisibleActivity(activity)) return false;
        final var facts = parentFacts.refreshDeviceState();
        if (!value.network.equals(parentFacts.networkFor(facts))
                || !value.admission.reattachOwner(owner, facts, receipt, activity)) return false;
        if (!value.dispatched && value.parentIdentity != null) dispatch(value, value.parentIdentity, value.boot);
        else progress(value);
        return true;
    }

    private void parentEvent(I2pParentAdmissionFacts.Snapshot event) {
        final var value = active;
        if (value == null) return;
        value.admission.accept(event); // Irreversible negative event before any deferred main callback.
        main.post(() -> {
            if (value != active) return;
            progress(value);
        });
    }

    /** Fence only the actual stopping owner's work before facts publication/callbacks. */
    private void beforeOwningActivityStopped(Activity activity) {
        requireMain(); final var value = active;
        if (value == null) return;
        final var owner = value.admission.find(activity);
        if (owner == null) return;
        if (activity.isChangingConfigurations()) {
            if (value.admission.detachBeforeConfigurationStop(owner, activity, parentFacts.snapshot()) == null)
                value.admission.fenceStopping(owner, activity);
        } else value.admission.fenceStopping(owner, activity);
        // No renderer/observer callback or I/O before genuine stop/network facts are published.
    }
    /** Genuine background facts latch before closing the last ordinary owner session. */
    private void owningActivityStopped(Activity activity) {
        requireMain(); final var value = active;
        if (value == null) return;
        final var owner = value.admission.stoppedOwner(activity);
        if (owner != null) {
            if (value.admission.receipt(owner) == null) value.admission.close(owner, activity);
            retireOwnerRenderers(value, owner); value.admission.finishStop(owner, activity);
        }
        progress(value);
    }

    private void dispatch(Preparation value, I2pProcessIdentity.Snapshot identity, String boot) {
        requireMain();
        if (value != active || value.owner.snapshot().cause != null) { progress(value); return; }
        if (identity == null || boot == null || !value.reservation.isCurrent()) {
            value.owner.revoke(I2pGenerationOwner.Cause.START_FAILED); progress(value); return;
        }
        value.parentIdentity = identity; value.boot = boot;
        if (!value.admission.current()) {
            final var facts = parentFacts.snapshot(); value.admission.accept(facts);
            if (facts.visibility != I2pParentAdmissionFacts.Visibility.CONFIGURATION_GAP)
                value.owner.revoke(I2pGenerationOwner.Cause.START_FAILED);
            progress(value); return; // A valid reattach may resume only this not-yet-dispatched PREPARE.
        }
        value.parentEndpoint = parentEndpoint(value);
        value.connection = connection(value);
        if (!value.owner.beginServiceStart(value.owner.epoch(), value.cohort)) { progress(value); return; }
        value.dispatched = true; // Set before any framework effect; exceptions cannot undo this obligation.
        value.dispatchedAt = SystemClock.elapsedRealtime();
        try {
            final var intent = new Intent(app, I2pPreparationService.class);
            if (app.startService(intent) == null) throw new IllegalStateException("Explicit private start refused");
            value.bound = app.bindService(intent, value.connection, 0);
            if (!value.bound) value.owner.revoke(I2pGenerationOwner.Cause.START_FAILED);
        } catch (RuntimeException uncertainDispatch) { value.owner.revoke(I2pGenerationOwner.Cause.START_FAILED); }
        progress(value);
    }

    private IBinder parentEndpoint(Preparation value) {
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                final int kind = I2pPreparationProtocol.commandCode(code);
                if (kind != I2pPreparationProtocol.IDENTITY && kind != I2pPreparationProtocol.PREPARED
                        && kind != I2pPreparationProtocol.STAGE && kind != I2pPreparationProtocol.ENGINE_READY) {
                    return super.onTransact(code, data, reply, flags);
                }
                if (data.dataSize() > I2pPreparationProtocol.MAX_PARCEL_BYTES || data.hasFileDescriptors()) return false;
                data.enforceInterface(I2pPreparationProtocol.PARENT_DESCRIPTOR);
                final int callingUid = Binder.getCallingUid(), callingPid = Binder.getCallingPid();
                if ((flags & IBinder.FLAG_ONEWAY) != 0 || callingUid != Process.myUid()
                        || callingPid <= 0 || callingPid == Process.myPid()) return false;
                final Bundle payload = data.readBundle(app.getClassLoader());
                if (payload == null) return false;
                final IBinder bound = value.binder;
                final IBinder workerBinder = payload.getBinder("workerBinder");
                if (bound == null || workerBinder == null || workerBinder != bound
                        || callingPid != payload.getInt("pid", -1)) {
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                final boolean peerVerified;
                if (kind == I2pPreparationProtocol.IDENTITY) {
                    boolean matched = false;
                    final long identityToken = Binder.clearCallingIdentity();
                    try {
                        matched = I2pPeerProcess.matchesPeer(app, app.getPackageName(), callingPid,
                                app.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX)
                                && I2pPreparationProtocol.boot().equals(value.boot);
                    } catch (Exception unavailable) { matched = false; }
                    finally { Binder.restoreCallingIdentity(identityToken); }
                    peerVerified = matched;
                } else {
                    peerVerified = false;
                }
                main.post(() -> receipt(value, kind, callingPid, payload, peerVerified));
                if (reply != null) reply.writeNoException();
                return true;
            }
        };
    }

    private ServiceConnection connection(Preparation value) {
        return new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName component, IBinder binder) {
                if (value != active) {
                    try { app.unbindService(this); } catch (RuntimeException ignored) { }
                    return;
                }
                if (!new ComponentName(app, I2pPreparationService.class).equals(component) || binder == null) {
                    protocolConflict(value, binder); progress(value); return;
                }
                if (value.binder != null) {
                    if (value.binder != binder) protocolConflict(value, binder);
                    progress(value); return;
                }
                value.binder = binder;
                try {
                    binder.linkToDeath(() -> {
                        value.binderDead.set(true); value.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
                        main.post(() -> progress(value));
                    }, 0);
                    if (value.owner.snapshot().cause != null) queueCommand(value, I2pPreparationProtocol.STOP);
                    else queueCommand(value, I2pPreparationProtocol.PREPARE);
                } catch (Exception unavailable) {
                    value.binderDead.set(true); value.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST);
                }
                progress(value);
            }
            @Override public void onServiceDisconnected(ComponentName component) {
                value.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST); progress(value); // Not Binder death proof.
            }
            @Override public void onBindingDied(ComponentName component) {
                value.bindingFailed = true; onServiceDisconnected(component);
            }
            @Override public void onNullBinding(ComponentName component) {
                value.bindingFailed = true; onServiceDisconnected(component);
            }
        };
    }

    private void receipt(Preparation value, int kind, int callingPid, Bundle data, boolean peerVerified) {
        requireMain();
        if (value != active || (kind != I2pPreparationProtocol.IDENTITY && kind != I2pPreparationProtocol.PREPARED
                && kind != I2pPreparationProtocol.STAGE && kind != I2pPreparationProtocol.ENGINE_READY)) return;
        if (!value.epoch.equals(data.getString("epoch")) || !value.boot.equals(data.getString("boot"))
                || data.getInt("parentPid", -1) != value.parentIdentity.pid
                || data.getLong("parentTicks", -1) != value.parentIdentity.startTicks
                || data.getLong("confirmedStart", -1) != value.confirmedStart
                || data.getInt("uid", -1) != Process.myUid()
                || callingPid != data.getInt("pid", -1)
                || !value.network.equals(data.getParcelable("network"))
                || !I2pPreparationProtocol.nonce(data.getString("nonce")) || value.binder == null) return;
        if (value.worker != null) {
            if (callingPid != value.worker.pid || data.getLong("ticks", -1) != value.worker.startTicks
                    || !value.workerNonce.equals(data.getString("nonce"))) {
                protocolConflict(value, value.binder);
                progress(value); return;
            } else if (kind == I2pPreparationProtocol.PREPARED && value.owner.snapshot().cause == null
                    && value.admission.current()) { value.prepared = true; value.observedStage = "private-worker-prepared"; }
            // A delayed stage is only presentation for this exact authenticated incarnation.
            // It cannot revive readiness or admission after a terminal callback.
            if ((kind == I2pPreparationProtocol.STAGE || kind == I2pPreparationProtocol.ENGINE_READY)
                    && value.runRequested && data.getLong("namingGeneration", -1) == value.owner.policy().namingGeneration()) {
                final var stage = data.getString("stage");
                if (stage != null && stage.length() <= 96) value.observedStage = stage;
            }
            if ((kind == I2pPreparationProtocol.STAGE || kind == I2pPreparationProtocol.ENGINE_READY)
                    && value.runRequested && value.owner.snapshot().cause == null && value.admission.current()
                    && data.getLong("namingGeneration", -1) == value.owner.policy().namingGeneration()) {
                try {
                    final long at = data.getLong("timingAt", -1);
                    if (at < value.confirmedStart) throw new IllegalArgumentException("Timing predates generation");
                    value.connectionTimes = I2pConnectionTimes.decode(at, data.getIntArray("timingPorts"),
                            data.getLongArray("timingIds"), data.getLongArray("timingIdle"),
                            data.getLongArray("timingActive"), SystemClock.elapsedRealtime());
                } catch (RuntimeException unavailableTiming) { value.connectionTimes = null; }
                try {
                    final var observed = new I2pGenerationOwner.WireObservation(data.getLong("wireAt", -1),
                            data.getLong("wireReceived", -1), data.getLong("wireSent", -1),
                            data.getLong("wireTotal", -1), data.getInt("wirePeers", -1),
                            data.getInt("wireReseeds", -1), data.getInt("wirePeerLimit", -1));
                    if (observed.at >= value.confirmedStart && observed.at <= SystemClock.elapsedRealtime())
                        value.owner.observeWire(value.worker, observed);
                } catch (IllegalArgumentException invalidObservation) { /* Unknown, no authority. */ }
                if (kind == I2pPreparationProtocol.ENGINE_READY) {
                    int port = data.getInt("brokerPort", -1);
                    if (port < 1 || port > 65535 || !value.owner.engineReady(value.worker, value.owner.policy(), parentFacts.snapshot().network.token))
                        protocolConflict(value, value.binder);
                    else if (value.engineReadyObserved) {
                        if (value.brokerPort != port) protocolConflict(value, value.binder);
                    } else {
                        value.brokerPort = port; value.engineReadyObserved = true;
                        try {
                            // Numeric address construction only; receipt authentication above fixed this worker.
                            final var endpoint = new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), port);
                            final var identity = NativeRouteIdentity.i2p(value.owner.epoch(),
                                    value.owner.policy().namingGeneration(), endpoint);
                            value.nativeCohort = value.registry.convertPreparation(value.owner.epoch(), value.reservation,
                                    identity, () -> engineCurrent(value),
                                    () -> value.binderDead.get() && value.processAbsent);
                            if (value.nativeCohort == null) value.owner.revoke(I2pGenerationOwner.Cause.NATIVE_LOST);
                            else value.readyRoute = new ReadyRoute(value, identity);
                        } catch (IOException | RuntimeException failedRoute) {
                            value.owner.revoke(I2pGenerationOwner.Cause.NATIVE_LOST);
                        }
                    } // Engine readiness alone never confers full viewer readiness or Load.
                }
            }
            progress(value); return;
        }
        if (kind != I2pPreparationProtocol.IDENTITY) return;
        if (!peerVerified) {
            value.owner.missingWorkerRetirementFailed(value.owner.epoch());
            progress(value); return;
        }
        final I2pProcessIdentity.Snapshot identity;
        try {
            identity = I2pProcessIdentity.retained(callingPid, Process.myUid(), data.getLong("ticks", -1));
        } catch (IOException invalid) {
            value.owner.missingWorkerRetirementFailed(value.owner.epoch());
            progress(value); return;
        }
        final var accepted = value.owner.acceptWorker(value.owner.epoch(), identity.pid, identity.uid,
                identity.startTicks, value.binder);
        if (accepted.acceptance == I2pGenerationOwner.Acceptance.ACCEPTED) {
            value.worker = accepted.worker; value.workerIdentity = identity;
            value.workerNonce = data.getString("nonce");
            queueCommand(value, value.owner.snapshot().cause == null
                    && value.admission.current() ? I2pPreparationProtocol.ACCEPT : I2pPreparationProtocol.STOP);
        }
        progress(value);
    }

    private void queueCommand(Preparation value, int kind) {
        if (kind == I2pPreparationProtocol.STOP && value.stopQueued) return;
        final var remote = value.binder;
        if (remote == null) return;
        final var data = new Bundle();
        data.putBinder("parentBinder", value.parentEndpoint);
        data.putString("epoch", value.epoch); data.putString("boot", value.boot);
        data.putInt("parentPid", value.parentIdentity.pid); data.putLong("parentTicks", value.parentIdentity.startTicks);
        data.putLong("confirmedStart", value.confirmedStart); data.putParcelable("network", value.network);
        if (value.worker != null) {
            data.putString("nonce", value.workerNonce); data.putInt("pid", value.worker.pid); data.putLong("ticks", value.worker.startTicks);
        }
        if (kind == I2pPreparationProtocol.RUN) {
            data.putBinder("admissionBinder", value.runFence);
            data.putBoolean("explicitFirstIdentity", value.explicitFirstIdentity);
            data.putLong("namingGeneration", value.owner.policy().namingGeneration());
            if (value.priorWriter != null) value.priorWriter.put(data);
        }
        if (kind == I2pPreparationProtocol.FIRST_READY) {
            final var ready = value.owner.snapshot().firstReady;
            if (ready == null) return;
            try { data.putLong("firstReady", I2pPreparationProtocol.firstReadyAt(ready)); }
            catch (java.io.IOException invalidClock) {
                value.owner.revoke(I2pGenerationOwner.Cause.PROTOCOL_FAILURE);
                return; // progress observes the sticky cause and retires; never send a fabricated time.
            }
        }
        try {
            commands.execute(() -> {
                int actualKind = kind;
                // A queued ACCEPT cannot regain preparation admission after Cancel or a negative callback.
                if ((actualKind == I2pPreparationProtocol.ACCEPT || actualKind == I2pPreparationProtocol.RUN)
                        && (value.owner.snapshot().cause != null || !value.admission.current()))
                    actualKind = I2pPreparationProtocol.STOP;
                try {
                    if (actualKind == I2pPreparationProtocol.RUN) value.terminalMap.putRun(data);
                    if (kind == I2pPreparationProtocol.STOP) {
                        // Only the dedicated, deduplicated STOP gets a retry. A demoted ACCEPT/RUN
                        // already has a separate STOP from progress. Never retry admission commands.
                        I2pStopDelivery.send(() -> value == active && value.binder == remote
                                        && !value.binderDead.get() && !value.processAbsent,
                                () -> I2pPreparationProtocol.transact(remote, I2pPreparationProtocol.WORKER_DESCRIPTOR,
                                        I2pPreparationProtocol.STOP, data, true));
                    } else {
                        I2pPreparationProtocol.transact(remote, I2pPreparationProtocol.WORKER_DESCRIPTOR,
                                actualKind, data, actualKind == I2pPreparationProtocol.STOP);
                    }
                } catch (Exception unavailable) {
                    value.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST); main.post(() -> progress(value));
                } finally {
                    final android.os.ParcelFileDescriptor sent = data.getParcelable("terminalRecord");
                    if (sent != null) try { sent.close(); } catch (IOException ignored) { }
                }
            });
            if (kind == I2pPreparationProtocol.STOP) value.stopQueued = true;
        } catch (RuntimeException rejected) { value.owner.revoke(I2pGenerationOwner.Cause.PROCESS_LOST); }
    }

    private void progress(Preparation value) {
        requireMain(); if (value == null || value != active) return;
        final var facts = parentFacts.snapshot(); value.admission.accept(facts);
        if (value.namingUse != null && !value.namingUse.isCurrent()) value.owner.revoke(I2pGenerationOwner.Cause.MAPPING_CHANGED);
        for (final var owner : value.admission.owners()) {
            final var actor = value.admission.activity(owner);
            if (actor instanceof Activity activity && (activity.isDestroyed() || activity.isFinishing())) {
                value.admission.close(owner, activity); retireOwnerRenderers(value, owner);
            }
        }
        var state = value.owner.snapshot();
        if (value.worker != null && value.binderDead.get()) value.owner.binderDied(value.worker);
        if (value.worker != null && value.binderDead.get() && value.processAbsent
                && value.terminalMap != null && !value.terminalObserved) {
            value.terminalObserved = true;
            // Memory-only decode after original kernel retirement. The record proves no barrier.
            try { value.owner.observeWireTerminal(value.worker, value.terminalMap.readAfterRetirement()); }
            catch (RuntimeException invalidObservation) { /* Unknown, no action/grant/retry. */ }
            finally { closeTerminalMap(value.terminalMap); }
        }
        if (state.cause != null) {
            value.prepared = false; value.engineReadyObserved = false;
            if (value.nativeCohort != null) {
                value.registry.retirePrivate(value.nativeCohort); // Revoke before STOP or renderer callbacks.
                for (final var renderer : new ArrayList<>(value.renderers.values())) {
                    if (renderer.retired) continue;
                    try { renderer.callback.refused(NativeFormProxyCoordinator.Failure.STALE); }
                    catch (RuntimeException ignored) { }
                    destroyRenderer(renderer);
                }
            }
            if (!value.dispatched) clearReservation(value);
            else if (value.worker != null) {
                queueCommand(value, I2pPreparationProtocol.STOP);
                if (value.binderDead.get() && value.processAbsent) {
                    if (value.runRequested) {
                        if (value.retiredWriter != null) clearReservation(value);
                        else if (!value.writerObservationFailed) observeWriterRetirement(value);
                    } else clearReservation(value); // Existing PREPARE-only cleanup is unchanged.
                }
                else if (!value.observationFailed) observeRetirement(value);
            } else if (state.retirement != I2pGenerationOwner.Retirement.COMPLETE && !value.preIdentityFailed) {
                if (value.binder != null && !value.binderDead.get()) {
                    if (value.preIdentityWaitStart == 0) value.preIdentityWaitStart = SystemClock.elapsedRealtime();
                    queueCommand(value, I2pPreparationProtocol.STOP);
                    if (!value.preIdentityStopIssued) {
                        value.preIdentityStopIssued = true;
                        stopPreparationService();
                    }
                    if (SystemClock.elapsedRealtime() - value.preIdentityWaitStart >= I2pPreparationProtocol.OBSERVATION_MS) {
                        value.preIdentityFailed = true;
                        value.owner.missingWorkerRetirementFailed(value.owner.epoch());
                    }
                } else if (value.binderDead.get() || value.bindingFailed
                        || SystemClock.elapsedRealtime() - value.dispatchedAt >= I2pPreparationProtocol.UNCLAIMED_MS) {
                    if (value.bound) {
                        try { app.unbindService(value.connection); value.bound = false; }
                        catch (RuntimeException uncertain) {
                            value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort);
                        }
                    }
                    if (!value.preIdentityStopIssued) {
                        value.preIdentityStopIssued = true;
                        stopPreparationService();
                    }
                    if (!value.nativeCleanupFailed) observePreIdentityRetirement(value);
                }
            }
        }
        state = value.owner.snapshot();
        if (state.retirement == I2pGenerationOwner.Retirement.COMPLETE && !value.namingReleased) {
            value.namingReleased = true;
            if (value.namingWatch != null) value.namingWatch.close();
            if (value.namingUse != null) value.namingUse.releaseAfterRetirement();
        }
        if (value.runRequested && state.cause == null && state.firstReady != null && !value.firstReadySent) {
            value.firstReadySent = true; queueCommand(value, I2pPreparationProtocol.FIRST_READY);
        }
        value.admission.publish();
        if (state.retirement == I2pGenerationOwner.Retirement.ACTIVE
                || state.retirement == I2pGenerationOwner.Retirement.STOPPING) {
            if (!value.tickPosted) {
                value.tickPosted = true;
                main.postDelayed(() -> { value.tickPosted = false; progress(value); }, 250);
            }
        }
        clientDisposals.drain();
    }

    /** Filesystem observations stay off main; successful publication is exact-attempt and one-use.
     * RUN remains gated by the independent descriptor/no-delegation/runtime prerequisites.
     */
    private void observeWriterRetirement(Preparation value) {
        if (value.writerObservationPending || value.retiredWriter != null) return;
        value.writerObservationPending = true;
        try {
            observations.execute(() -> {
                I2pWriterOwnership.Retired observed = null;
                try {
                    if (!value.binderDead.get() || !value.processAbsent || value.protocolConflict)
                        throw new java.io.IOException("Exact old worker observations missing");
                    observed = I2pWriterOwnership.observeRetired(app, value.boot, value.workerIdentity,
                            value.epoch, value.workerNonce, value.binder);
                } catch (Exception unavailable) { /* No record/retirement guess or parent filesystem mutation. */ }
                final var receipt = observed;
                main.post(() -> {
                    value.writerObservationPending = false;
                    if (value != active) return;
                    if (receipt != null && !value.protocolConflict && value.binderDead.get() && value.processAbsent
                            && value.owner.writersRetired(value.worker)) {
                        value.retiredWriter = receipt; lastRetiredWriter = receipt;
                    } else {
                        value.writerObservationFailed = true;
                        value.owner.retirementFailed(value.worker, I2pGenerationOwner.Barrier.WRITERS);
                    }
                    progress(value);
                });
            });
        } catch (RuntimeException rejected) {
            value.writerObservationPending = false; value.writerObservationFailed = true;
            value.owner.retirementFailed(value.worker, I2pGenerationOwner.Barrier.WRITERS);
        }
    }

    private void observeRetirement(Preparation value) {
        if (value.processAbsent || !value.polling.compareAndSet(false, true)) return;
        try {
            observations.execute(() -> {
                boolean absent = false;
                final long end = SystemClock.elapsedRealtime() + I2pPreparationProtocol.OBSERVATION_MS;
                try {
                    do {
                        if (I2pProcessIdentity.retired(app, app.getPackageName(),
                                app.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX, value.workerIdentity)) {
                            absent = true; break;
                        }
                        SystemClock.sleep(25);
                    } while (SystemClock.elapsedRealtime() < end);
                } catch (Exception unavailable) { /* Not positive retirement evidence. */ }
                final boolean retired = absent;
                main.post(() -> {
                    value.polling.set(false);
                    if (retired) {
                        value.processAbsent = true; value.owner.processAbsent(value.worker);
                    }
                    else {
                        value.observationFailed = true;
                        value.owner.retirementFailed(value.worker, I2pGenerationOwner.Barrier.PROCESS);
                    }
                    // Do not automatically repeat a failed observation, spawn workers or retry Start.
                    if (retired) progress(value);
                    else value.admission.publish();
                });
            });
        } catch (RuntimeException rejected) {
            value.polling.set(false); value.observationFailed = true;
            value.owner.retirementFailed(value.worker, I2pGenerationOwner.Barrier.PROCESS);
        }
    }

    private void stopPreparationService() {
        try { app.stopService(new Intent(app, I2pPreparationService.class)); }
        catch (RuntimeException ignored) { /* Service absence is observed independently below. */ }
    }

    private void observePreIdentityRetirement(Preparation value) {
        if (value.preIdentityPolling || value.worker != null || value.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE) return;
        value.preIdentityPolling = true;
        try {
            observations.execute(() -> {
                boolean absent = false;
                final long end = SystemClock.elapsedRealtime() + I2pPreparationProtocol.OBSERVATION_MS;
                final var selfName = app.getPackageName();
                final var workerName = selfName + I2pPreparationProtocol.PROCESS_SUFFIX;
                try {
                    do {
                        if (value != active) break;
                        if (I2pPeerProcess.workerPresence(app, selfName, workerName) == I2pPeerProcess.WorkerPresence.ABSENT) {
                            absent = true;
                            break;
                        }
                        SystemClock.sleep(25);
                    } while (SystemClock.elapsedRealtime() < end);
                } catch (Exception unavailable) { /* Not positive retirement evidence. */ }
                final boolean retired = absent;
                main.post(() -> {
                    value.preIdentityPolling = false;
                    if (value != active || value.worker != null) return;
                    if (retired && !value.protocolConflict && !value.nativeCleanupFailed
                            && (value.binder == null || value.binderDead.get())
                            && value.owner.serviceRetirementObserved(value.owner.epoch())) {
                        clearReservation(value);
                        progress(value);
                    } else {
                        value.preIdentityFailed = true;
                        value.owner.missingWorkerRetirementFailed(value.owner.epoch());
                        value.admission.publish();
                    }
                });
            });
        } catch (RuntimeException rejected) {
            value.preIdentityPolling = false;
            value.preIdentityFailed = true;
            value.owner.missingWorkerRetirementFailed(value.owner.epoch());
            value.admission.publish();
        }
    }

    /** Explicit check of the same retained incarnation; never dispatches a replacement. */
    void checkRetirement(Preparation value) {
        requireMain(); if (value != active || value.owner.snapshot().cause == null) return;
        if (value.worker == null) {
            if (!value.dispatched || value.protocolConflict || value.nativeCleanupFailed) return;
            value.preIdentityFailed = false;
            value.preIdentityStopIssued = false;
            value.preIdentityWaitStart = SystemClock.elapsedRealtime();
            progress(value);
            return;
        }
        value.observationFailed = false;
        value.writerObservationFailed = false;
        if (value.processAbsent) progress(value);
        else observeRetirement(value);
    }

    private void clearReservation(Preparation value) {
        if (value.protocolConflict || value.nativeCleanupFailed) return; // Failed cleanup never retries automatically.
        if (value.reservation == null || !value.reservation.isCurrent()) return;
        if (value.bound) {
            try { app.unbindService(value.connection); value.bound = false; }
            catch (RuntimeException uncertain) { value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort); return; }
        }
        if (value.nativeCohort != null) {
            value.registry.checkPrivateRetirement(value.nativeCohort);
            final var proof = value.registry.releasePrivate(value.owner.epoch(), value.nativeCohort);
            if (proof != null && proof.matches(value.reservation)) value.owner.nativeCleared(value.cohort);
            else if (value.registry.availability() == NativeFormProxyCoordinator.Availability.QUARANTINED
                    || value.registry.availability() == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED) {
                value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort);
            } // Pending worker/member/proxy barriers remain amber; no releasePreparation bypass.
        } else {
            final var proof = value.registry.releasePreparation(value.owner.epoch(), value.reservation);
            if (proof != null && proof.matches(value.reservation)) value.owner.nativeCleared(value.cohort);
            else { value.nativeCleanupFailed = true; value.owner.nativeClearFailed(value.cohort); }
        }
    }

    private void protocolConflict(Preparation value, IBinder offered) {
        value.protocolConflict = true;
        if (value.conflictingBinder == null) value.conflictingBinder = offered;
        value.owner.revoke(I2pGenerationOwner.Cause.PROTOCOL_FAILURE);
        value.owner.nativeClearFailed(value.cohort);
    }

    private static void closeTerminalMap(I2pWireTerminalMap map) {
        if (map != null) try { map.close(); } catch (IOException ignored) { }
    }

    private static Executor worker(String name, int capacity) {
        final var executor = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(capacity),
                action -> { final var thread = new Thread(action, name); thread.setDaemon(true); return thread; },
                new ThreadPoolExecutor.AbortPolicy());
        executor.allowCoreThreadTimeOut(true); return executor;
    }
    private static void requireMain() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Parent main thread required");
    }
}
