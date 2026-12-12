package crypto.crab.app.purl.nym;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;

import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.utils.NymDestinationPolicy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

/** Main-process owner of a single explicit Nym Start and its original private worker. */
public final class NymVisitController implements ServiceConnection {
    public enum State { STARTING, WORKER_READY, STOPPING, STOPPED, RETIREMENT_UNPROVED }
    public enum Failure { NONE, UNAVAILABLE, ENTRY_UNAVAILABLE, START_TIMEOUT, LOAD_TIMEOUT, ROUTE_LOST }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger replies = new Messenger(new Handler(main.getLooper(), this::onReply));
    private final NativeFormProxyCoordinator coordinator;
    private final NymCommandAdmission admission = new NymCommandAdmission();
    // Owns the local record operations and at most one of each original Binder command.
    private final ExecutorService commands = Executors.newSingleThreadExecutor(r -> new Thread(r, "purl-nym-commands"));
    private final ConnectivityManager connectivity;
    private final Network network;
    private final NymDefaultNetworkWatch networkWatch;
    private final NymRequesterPolicy.Qualification qualification;
    private final String confirmedUrl;
    private final String exactGateway;
    private final String epoch = UUID.randomUUID().toString().replace("-", "");
    // The worker can serve only one attempt. The binding epoch is distinct across parents and retries.
    private static final long GENERATION = 1;
    private volatile State state = State.STARTING;
    private Failure failure = Failure.NONE;
    private volatile boolean binderDead;
    private boolean workerLostDuringStart;
    private boolean bound;
    private boolean watchingNetwork;
    private boolean reservationChecked;
    private volatile boolean ownershipRetired;
    private boolean retirementProbePending;
    private boolean clientDisposed = true;
    private volatile IBinder worker;
    private NativeFormProxyCoordinator.PreparationReservation reservation;
    private NativeFormProxyCoordinator.PrivateCohort cohort;
    private NativeFormProxyCoordinator.Observation availability;
    private Runnable observer;
    private Runnable lookupFailure;

    void onLookupFailure(Runnable action) {
        requireMain();
        lookupFailure = action;
    }
    private Object claimedRenderer;
    private volatile RendererRoute route;
    private static final long START_TIMEOUT_MS = 100_000, LOAD_TIMEOUT_MS = 10_000;
    private long startUntil, loadUntil;
    private Runnable pendingLoad;
    private final Runnable startDeadline = () -> fail(Failure.START_TIMEOUT);
    private final Runnable loadDeadline = () -> { if (pendingLoad != null) fail(Failure.LOAD_TIMEOUT); };
    private final Runnable retirementPoll = this::checkRetirement;
    private final Runnable stopDeadline = () -> {
        if (state == State.STOPPING) {
            state = State.RETIREMENT_UNPROVED;
            unbind();
            checkRetirement();
            if (state != State.STOPPED) observer.run();
        }
    };

    private NymVisitController(Context app, NativeFormProxyCoordinator coordinator, ConnectivityManager connectivity,
                               Network network,
                               NymRequesterPolicy.Qualification qualification, String confirmedUrl, String exactGateway, Runnable observer) {
        this.app = app;
        this.coordinator = coordinator;
        this.connectivity = connectivity;
        this.network = network;
        this.networkWatch = new NymDefaultNetworkWatch(network, this::networkLost);
        this.qualification = qualification;
        this.confirmedUrl = confirmedUrl;
        this.exactGateway = exactGateway;
        this.observer = observer;
    }

    /** Call only for a confirmed user Start. Failure never selects a different route. */
    static NymVisitController start(Context context, String exactUrl, NymDestinationPolicy.CredentialLink initialLink,
                                    NymRequesterPolicy.Profile profile, String exactGateway, Runnable observer) throws IOException {
        return startConfirmed(context, exactUrl, initialLink, new NymRequesterPolicy.Confirmation(profile, null),
                exactGateway, observer);
    }

    static NymVisitController startConfirmed(Context context, String exactUrl,
            NymDestinationPolicy.CredentialLink initialLink, NymRequesterPolicy.Confirmation confirmed,
            String exactGateway, Runnable observer) throws IOException {
        requireMain();
        final var qualification = NymRequesterPolicy.PRODUCTION.authorizeConfirmed(confirmed, SystemClock::elapsedRealtime);
        final boolean permitted = NymDestinationPolicy.permitsUrl(exactUrl)
                || initialLink != null && initialLink.original().equals(exactUrl);
        if (observer == null || !permitted || qualification == null
                || exactGateway != null && !NymEntryCatalog.validIdentity(exactGateway)) {
            throw new IOException("Nym destination or qualification unavailable");
        }
        final var app = context.getApplicationContext();
        if (!NymReleaseAdmission.permits(app)) throw new IOException("Nym release configuration unavailable");
        final var connectivity = app.getSystemService(ConnectivityManager.class);
        final var selected = connectivity == null ? null : connectivity.getActiveNetwork();
        if (selected == null || !NymWorkerService.eligible(connectivity.getNetworkCapabilities(selected)))
            throw new IOException("Nym network unavailable");
        final var coordinator = NativeFormProxyCoordinator.getInstance(app);
        final var session = new NymVisitController(app, coordinator, connectivity, selected, qualification, exactUrl, exactGateway, observer);
        session.reservation = coordinator.reservePreparation(session);
        if (session.reservation == null) throw new IOException("Nym route unavailable");
        session.availability = coordinator.observeAvailability(session::checkRetirement);
        session.startUntil = SystemClock.uptimeMillis() + START_TIMEOUT_MS;
        session.main.postAtTime(session.startDeadline, session.startUntil);
        if (session.watchNetwork()) session.commands.execute(session::reserveWorker);
        else session.main.post(() -> session.onWorkerReservation(false));
        return session;
    }

    private boolean watchNetwork() {
        watchingNetwork = true;
        try {
            connectivity.registerDefaultNetworkCallback(networkWatch, main);
            return selectedNetworkCurrent();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private void networkLost() {
        if (watchingNetwork) connectionLost();
    }

    private void unwatchNetwork() {
        if (!watchingNetwork) return;
        watchingNetwork = false;
        try { connectivity.unregisterNetworkCallback(networkWatch); }
        catch (RuntimeException unavailable) { /* Later callbacks cannot act after revocation. */ }
    }

    private void reserveWorker() {
        boolean reserved = false;
        try { reserved = NymWorkerOwnership.open(app).reserve(epoch); }
        catch (Exception unavailable) { /* Indeterminate predecessor state cannot authorize binding. */ }
        final boolean accepted = reserved;
        main.post(() -> onWorkerReservation(accepted));
    }

    private void onWorkerReservation(boolean accepted) {
        reservationChecked = true;
        if (!accepted || state != State.STARTING) {
            // No effectful bind was attempted. A pending record from a canceled Start may be superseded.
            ownershipRetired = true;
            if (state == State.STARTING) fail(Failure.UNAVAILABLE);
            else checkRetirement();
            return;
        }
        final var intent = new Intent(app, NymWorkerService.class)
                .setData(Uri.fromParts("purl-nym-worker", epoch, null));
        bound = true;
        try {
            if (app.bindService(intent, this, Context.BIND_AUTO_CREATE)) return;
        } catch (RuntimeException rejected) {
            // Settle the published epoch even if the binding call failed partway through.
        }
        fail(Failure.UNAVAILABLE);
    }

    @Override public void onServiceConnected(ComponentName component, IBinder binder) {
        requireMain();
        if (worker != null || state == State.STOPPED) return;
        worker = binder;
        try {
            binder.linkToDeath(() -> {
                admission.revoke();
                binderDead = true; // Close request admission before main-thread cleanup can run.
                main.post(this::workerDied);
            }, 0);
        } catch (RemoteException alreadyDead) {
            admission.revoke();
            binderDead = true;
            workerDied();
            return;
        }
        if (state != State.STARTING || binderDead) {
            unbind();
            return;
        }
        postCommand(binder, NymWorkerService.START);
    }

    @Override public void onServiceDisconnected(ComponentName component) { workerConnectionLost(); }
    @Override public void onBindingDied(ComponentName component) { workerConnectionLost(); unbind(); }
    @Override public void onNullBinding(ComponentName component) { fail(Failure.UNAVAILABLE); unbind(); }

    private void postCommand(IBinder original, int what) {
        commands.execute(() -> {
            if (binderDead || (what == NymWorkerService.START && state != State.STARTING)
                    || (what == NymWorkerService.ARM_LOAD && state != State.WORKER_READY)) return;
            if (what != NymWorkerService.STOP && (!selectedNetworkCurrent() || !qualification.isCurrent())) {
                main.post(this::connectionLost);
                return;
            }
            final var message = commandMessage(what);
            if (what == NymWorkerService.START && !admission.claimStart()) return;
            if (what == NymWorkerService.ARM_LOAD && !admission.claimLoad()) return;
            try {
                new Messenger(original).send(message);
            } catch (RemoteException unavailable) {
                main.post(() -> {
                    if (worker != original || binderDead) return;
                    workerConnectionLost();
                    unbind();
                });
            }
        });
    }

    private boolean selectedNetworkCurrent() {
        try {
            final var connectivity = app.getSystemService(ConnectivityManager.class);
            return connectivity != null && network.equals(connectivity.getActiveNetwork())
                    && NymWorkerService.eligible(connectivity.getNetworkCapabilities(network));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private Message commandMessage(int what) {
        final var message = Message.obtain(null, what);
        final var data = new Bundle();
        data.putString(NymWorkerService.EPOCH, epoch);
        data.putLong(NymWorkerService.GENERATION, GENERATION);
        if (what == NymWorkerService.START) {
            data.putString(NymWorkerService.PROFILE, profile().evidenceId());
            var custom = confirmation().custom();
            data.putString(NymWorkerService.RESOLUTION_KIND, custom == null ? "preset" : "custom");
            if (custom != null) {
                data.putString(NymWorkerService.CUSTOM_ENDPOINT, custom.endpoint().toString());
                data.putString(NymWorkerService.CUSTOM_BOOTSTRAP, custom.numeric());
            }
            data.putString(NymWorkerService.ENTRY_GATEWAY, exactGateway);
            data.putLong(NymWorkerService.QUALIFICATION_DEADLINE, qualification.deadlineElapsedMs());
            data.putParcelable(NymWorkerService.NETWORK, network);
        }
        message.setData(data);
        message.replyTo = replies;
        return message;
    }

    private boolean onReply(Message reply) {
        if (reply.sendingUid != Process.myUid()
                || reply.replyTo == null || !reply.replyTo.getBinder().equals(worker)) return true;
        final var data = reply.getData();
        if (data.getLong(NymWorkerService.GENERATION) != GENERATION
                || !epoch.equals(data.getString(NymWorkerService.EPOCH))) return true;
        if (reply.what == NymWorkerService.ENTRY_UNAVAILABLE && exactGateway != null
                && admission.startWasClaimed()) {
            // The original worker can die after sending this terminal reply but before it is dispatched.
            // It may explain its own Start failure and never grants route or request admission.
            if (state == State.STARTING) fail(Failure.ENTRY_UNAVAILABLE);
            else if (workerLostDuringStart && failure == Failure.UNAVAILABLE) {
                failure = Failure.ENTRY_UNAVAILABLE;
                observer.run();
            }
            return true;
        }
        if (binderDead || !admission.startCurrent()) return true;
        if (reply.what == NymWorkerService.LOOKUP_FAILED) {
            // A one-way presentation signal. It cannot grant, repeat or retire a Load.
            if (route != null && route.permitsRequests() && lookupFailure != null) {
                var notify = lookupFailure;
                lookupFailure = null;
                notify.run();
            }
            return true;
        }
        if (reply.what == NymWorkerService.LOAD_ARMED) {
            completeLoad();
            return true;
        }
        if (state != State.STARTING) return true;
        if (SystemClock.uptimeMillis() >= startUntil) {
            fail(Failure.START_TIMEOUT);
            return true;
        }
        final int port = data.getInt(NymWorkerService.BROKER_PORT);
        if (reply.what != NymWorkerService.READY || port < 1 || port > 65535 || !qualification.isCurrent()) {
            fail(Failure.UNAVAILABLE);
            return true;
        }
        try {
            final var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
            final var identity = NativeRouteIdentity.nym(this, GENERATION, new InetSocketAddress(loopback, port));
            state = State.WORKER_READY;
            cohort = coordinator.convertPreparation(this, reservation, identity, this::workerCurrent,
                    this::originalWorkerRetired);
            if (cohort == null) fail(Failure.UNAVAILABLE);
            else {
                main.removeCallbacks(startDeadline);
                observer.run();
            }
        } catch (IOException unavailable) {
            fail(Failure.UNAVAILABLE);
        }
        return true;
    }

    NymRequesterPolicy.Profile profile() { return qualification.profile(); }
    NymRequesterPolicy.Confirmation confirmation() { return qualification.confirmation(); }

    private boolean workerCurrent() {
        return state == State.WORKER_READY && !binderDead && admission.startCurrent() && qualification.isCurrent();
    }

    public State state() { return state; }
    public Failure failure() { requireMain(); return failure; }

    public NativeRouteIdentity readyIdentity() throws IOException {
        requireMain();
        if (!workerCurrent() || cohort == null || !cohort.isCurrent()) throw new IOException("Nym worker unavailable");
        return cohort.identity();
    }

    /** The viewer receives readiness only after its own renderer's lease exists. */
    public void acquireRenderer(Object renderer, NativeFormProxyCoordinator.RouteCallback callback) {
        requireMain();
        if (!NymReleaseAdmission.permits(app)) {
            main.post(() -> {
                rememberFailure(Failure.UNAVAILABLE);
                callback.failed(NativeFormProxyCoordinator.Failure.UNSUPPORTED);
                stop();
            });
            return;
        }
        if (claimedRenderer != null && claimedRenderer != renderer) {
            main.post(() -> callback.failed(NativeFormProxyCoordinator.Failure.BUSY));
            return;
        }
        claimedRenderer = renderer;
        coordinator.acquirePrivate(renderer, cohort, new NativeFormProxyCoordinator.RouteCallback() {
            @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) {
                if (!workerCurrent() || cohort == null || !cohort.identity().equals(lease.identity())
                        || !coordinator.isRouteReady(renderer, lease)) {
                    rememberFailure(Failure.UNAVAILABLE);
                    callback.failed(NativeFormProxyCoordinator.Failure.STALE);
                    stop();
                    return;
                }
                if (route != null && route.lease != lease) {
                    rememberFailure(Failure.UNAVAILABLE);
                    callback.failed(NativeFormProxyCoordinator.Failure.STALE);
                    stop();
                    return;
                }
                if (route == null) route = new RendererRoute(renderer, lease);
                callback.acquired(lease);
            }
            @Override public void failed(NativeFormProxyCoordinator.Failure failure) {
                rememberFailure(Failure.UNAVAILABLE);
                callback.failed(failure);
                stop();
            }
            @Override public void invalidated(NativeFormProxyCoordinator.Failure failure) {
                rememberFailure(Failure.ROUTE_LOST);
                callback.invalidated(failure);
                stop();
            }
        });
    }

    public RendererRoute rendererRoute(Object renderer) {
        final var current = route;
        return current != null && current.renderer == renderer && current.isCurrent() ? current : null;
    }

    /** Request the original worker acknowledgement for this renderer and confirmed destination. */
    public void armLoad(Object renderer, String exactUrl, Runnable onArmed) throws IOException {
        requireMain();
        final var selected = rendererRoute(renderer);
        if (selected == null || selected.loadArmed || pendingLoad != null || onArmed == null
                || !confirmedUrl.equals(exactUrl)) throw new IOException("Nym Load unavailable");
        if (selected.workerLoadArmed) {
            onArmed.run();
            return;
        }
        pendingLoad = onArmed;
        loadUntil = SystemClock.uptimeMillis() + LOAD_TIMEOUT_MS;
        main.postAtTime(loadDeadline, loadUntil);
        postCommand(worker, NymWorkerService.ARM_LOAD);
    }

    private void completeLoad() {
        final var selected = route;
        final var onArmed = pendingLoad;
        if (onArmed == null || selected == null || !selected.isCurrent()) return;
        if (SystemClock.uptimeMillis() >= loadUntil) {
            fail(Failure.LOAD_TIMEOUT);
            return;
        }
        pendingLoad = null;
        main.removeCallbacks(loadDeadline);
        selected.workerLoadArmed = true;
        onArmed.run();
    }

    /** Give the current renderer destination authority when the explicit action can dispatch. */
    boolean activateLoad(Object renderer, String exactUrl) {
        requireMain();
        final var selected = rendererRoute(renderer);
        if (selected == null || !selected.workerLoadArmed || selected.loadArmed
                || !confirmedUrl.equals(exactUrl) || !selectedNetworkCurrent()) return false;
        selected.loadArmed = true;
        return true;
    }

    public final class RendererRoute {
        private final Object renderer;
        private final NativeFormProxyCoordinator.RouteLease lease;
        private final OkHttpClient client;
        private boolean workerLoadArmed;
        private volatile boolean loadArmed;
        private RendererRoute(Object renderer, NativeFormProxyCoordinator.RouteLease lease) {
            this.renderer = renderer;
            this.lease = lease;
            client = NymHttpClient.create(lease.endpoint(), this::permitsRequests);
        }
        public boolean isCurrent() { return workerCurrent() && lease.isCurrent(); }
        public boolean permitsRequests() { return loadArmed && isCurrent(); }
        public OkHttpClient client() { return client; }
    }

    /** Revoke the visit before WebView teardown, keeping the original failure visible after retirement. */
    void rendererLost() {
        fail(Failure.ROUTE_LOST);
    }

    /** Call after destruction of the exact WebView, never from stopLoading alone. */
    public void releaseRendererAfterDestroy(Object renderer) {
        requireMain();
        if (claimedRenderer != renderer) return;
        coordinator.releaseAfterDestroy(renderer);
        stop();
    }

    /** Revocation precedes SDK cancellation. Original process and proxy retirement remain separate. */
    public void stop() {
        requireMain();
        if (state == State.STOPPED || state == State.STOPPING || state == State.RETIREMENT_UNPROVED) return;
        final boolean cancelClaimedStart = admission.revoke();
        state = State.STOPPING;
        final var originalRoute = route;
        clientDisposed = originalRoute == null;
        unwatchNetwork();
        main.removeCallbacks(startDeadline);
        main.removeCallbacks(loadDeadline);
        pendingLoad = null;
        main.postDelayed(stopDeadline, 15_000);
        if (cohort != null) coordinator.retirePrivate(cohort);
        if (worker != null && !binderDead && cancelClaimedStart) postCommand(worker, NymWorkerService.STOP);
        else unbind();
        // Evicting an idle TLS connection can send close_notify. Post the original STOP
        // first, then dispose the original client off main without releasing its reservation.
        if (originalRoute != null) commands.execute(() -> disposeClient(originalRoute.client));
        checkRetirement();
        if (state != State.STOPPED) observer.run();
    }

    private void disposeClient(OkHttpClient client) {
        try {
            try { client.dispatcher().cancelAll(); }
            finally { client.connectionPool().evictAll(); }
        } catch (RuntimeException unavailable) {
            // No completion receipt. The existing Stop deadline exposes unproved retirement.
            return;
        }
        main.post(() -> {
            clientDisposed = true;
            checkRetirement();
        });
    }

    /** Keep registry ownership through original client, worker and proxy retirement. */
    public void checkRetirement() {
        requireMain();
        if (state != State.STOPPING && state != State.RETIREMENT_UNPROVED) return;
        if (!originalWorkerRetired()) {
            if (reservationChecked && !retirementProbePending && (worker == null || binderDead)) {
                main.removeCallbacks(retirementPoll);
                retirementProbePending = true;
                commands.execute(this::observeWorkerRetirement);
            }
            return;
        }
        if (!clientDisposed) return;
        final NativeFormProxyCoordinator.PreparationRetired retired;
        if (cohort == null) retired = coordinator.releasePreparation(this, reservation);
        else {
            coordinator.checkPrivateRetirement(cohort);
            retired = coordinator.releasePrivate(this, cohort);
        }
        if (retired != null && retired.matches(reservation)) finish();
    }

    private boolean originalWorkerRetired() { return ownershipRetired && (worker == null || binderDead); }

    private void observeWorkerRetirement() {
        boolean retired = false;
        try { retired = NymWorkerOwnership.open(app).retire(epoch); }
        catch (Exception unavailable) { /* Never release from an unavailable observation. */ }
        final boolean observed = retired;
        main.post(() -> {
            retirementProbePending = false;
            if (observed) {
                ownershipRetired = true;
                checkRetirement();
            } else if (state == State.STOPPING) {
                main.postDelayed(retirementPoll, 200);
            }
        });
    }

    public void detachObserver() {
        requireMain();
        observer = () -> { };
        lookupFailure = null;
    }

    private void rememberFailure(Failure cause) {
        requireMain();
        if (failure == Failure.NONE && (state == State.STARTING || state == State.WORKER_READY)) failure = cause;
    }

    private void fail(Failure cause) {
        rememberFailure(cause);
        stop();
    }

    private void connectionLost() {
        fail(state == State.STARTING ? Failure.UNAVAILABLE : Failure.ROUTE_LOST);
    }

    private void workerConnectionLost() {
        if (state == State.STARTING && failure == Failure.NONE && admission.startWasClaimed())
            workerLostDuringStart = true;
        connectionLost();
    }

    private void workerDied() {
        unbind();
        workerConnectionLost();
        checkRetirement();
    }

    private void unbind() {
        if (!bound) return;
        bound = false;
        try { app.unbindService(this); }
        catch (IllegalArgumentException absent) { /* No connection was registered. */ }
    }

    private void finish() {
        main.removeCallbacks(startDeadline);
        main.removeCallbacks(stopDeadline);
        main.removeCallbacks(retirementPoll);
        availability.close();
        commands.shutdownNow();
        state = State.STOPPED;
        route = null;
        observer.run();
    }

    private static void requireMain() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Main thread required");
    }
}
