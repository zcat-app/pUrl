package crypto.crab.app.purl.tor;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import net.freehaven.tor.control.TorControlConnection;

import org.torproject.jni.TorService;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.Objects;
import java.net.Socket;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;

/** Process-owned Tor binding with bounded, asynchronous readiness checks. */
public final class TorController {
    public enum State { STARTING, READY, FAILED }
    public enum Failure { TIMEOUT, UNAVAILABLE, RESTART_REQUIRED }

    public static final class Snapshot {
        public final State state;
        public final Failure failure;
        public final long generation;
        private final long verifiedAt;
        private final OkHttpClient client;
        private final InetSocketAddress endpoint;

        private Snapshot(final State state, final Failure failure, final long generation,
                         final long verifiedAt, final OkHttpClient client) {
            this(state, failure, generation, verifiedAt, client, null);
        }

        // Package-local construction is used by pure transport-identity regression tests.
        Snapshot(final State state, final Failure failure, final long generation,
                 final long verifiedAt, final OkHttpClient client, final InetSocketAddress endpoint) {
            this.state = state;
            this.failure = failure;
            this.generation = generation;
            this.verifiedAt = verifiedAt;
            this.client = client;
            this.endpoint = endpoint;
        }
    }

    /** One verified transport capture; refreshed observations of the same transport remain valid. */
    public static final class ReadyRoute {
        private final TorController owner;
        public final long generation;
        public final InetSocketAddress endpoint;
        private final OkHttpClient client;

        private ReadyRoute(TorController owner, Snapshot snapshot, InetSocketAddress endpoint) {
            this.owner = owner;
            this.generation = snapshot.generation;
            this.endpoint = endpoint;
            this.client = snapshot.client;
        }

        public OkHttpClient client() { return client; }
        public boolean isCurrent() { return owner.isCurrent(this); }
    }

    public interface Listener {
        void onTorStateChanged(Snapshot snapshot);
    }

    interface Clock { long elapsedRealtime(); }
    interface BackendEvents {
        void bound();
        void unavailable(boolean restartRequired);
    }
    interface Backend {
        void bind(BackendEvents events);
        ProbeResult probe() throws IOException;
    }

    static final class ProbeResult {
        final boolean controlAvailable;
        final InetSocketAddress endpoint;

        private ProbeResult(final boolean controlAvailable, final InetSocketAddress endpoint) {
            this.controlAvailable = controlAvailable;
            this.endpoint = endpoint;
        }

        static ProbeResult waitingForControl() { return new ProbeResult(false, null); }
        static ProbeResult waitingForCircuit() { return new ProbeResult(true, null); }
        static ProbeResult ready(final InetSocketAddress endpoint) {
            return new ProbeResult(true, endpoint);
        }
    }

    static final class Timing {
        final long controlTimeoutMs;
        final long startupTimeoutMs;
        final long probeTimeoutMs;
        final long pollIntervalMs;
        final long freshnessMs;

        Timing(final long controlTimeoutMs, final long startupTimeoutMs, final long probeTimeoutMs,
               final long pollIntervalMs, final long freshnessMs) {
            if (controlTimeoutMs <= 0 || startupTimeoutMs < controlTimeoutMs || probeTimeoutMs <= 0
                    || pollIntervalMs <= 0 || freshnessMs <= pollIntervalMs) {
                throw new IllegalArgumentException("Invalid Tor timing");
            }
            this.controlTimeoutMs = controlTimeoutMs;
            this.startupTimeoutMs = startupTimeoutMs;
            this.probeTimeoutMs = probeTimeoutMs;
            this.pollIntervalMs = pollIntervalMs;
            this.freshnessMs = freshnessMs;
        }
    }

    private static volatile TorController instance;
    private final Handler main;
    private final Backend backend;
    private final Clock clock;
    private final Timing timing;
    private final Function<InetSocketAddress, OkHttpClient> clientFactory;
    private final Set<Listener> listeners = new HashSet<>();
    private final TorProbeGate probes = new TorProbeGate();
    private volatile Snapshot current = new Snapshot(State.STARTING, null, 0, 0, null);
    // All fields below, and all probe leases, belong to the main thread.
    private boolean started;
    private boolean backendBound;
    private volatile boolean closed;
    private boolean controlSeen;
    private long attemptStartedAt;
    private Thread worker;
    private Runnable probeDeadline;
    private InetSocketAddress clientEndpoint;
    private OkHttpClient readyClient;

    private final Runnable poll = this::probeIfNeeded;
    private final Runnable startupDeadline = this::checkStartupDeadline;
    private final BackendEvents backendEvents = new BackendEvents() {
        @Override public void bound() {
            onMain(() -> {
                backendBound = true;
                probeIfNeeded();
            });
        }
        @Override public void unavailable(final boolean restartRequired) {
            onMain(() -> fail(restartRequired ? Failure.RESTART_REQUIRED : Failure.UNAVAILABLE));
        }
    };

    public static TorController get(final Context context) {
        var result = instance;
        if (result == null) {
            synchronized (TorController.class) {
                result = instance;
                if (result == null) {
                    result = new TorController(new Handler(Looper.getMainLooper()),
                            new NativeBackend(context.getApplicationContext()), SystemClock::elapsedRealtime,
                            new Timing(30_000, 90_000, 5_000, 5_000, 10_000));
                    instance = result;
                }
            }
        }
        return result;
    }

    TorController(final Handler main, final Backend backend, final Clock clock, final Timing timing) {
        this(main, backend, clock, timing, TorUtils::createTorClient);
    }

    TorController(final Handler main, final Backend backend, final Clock clock, final Timing timing,
                  final Function<InetSocketAddress, OkHttpClient> clientFactory) {
        this.main = main;
        this.backend = backend;
        this.clock = clock;
        this.timing = timing;
        this.clientFactory = clientFactory;
    }

    public Snapshot snapshot() { return current; }

    /** Main-thread startup observation only; grants no readiness, lease or restart permission. */
    public boolean hasStarted() {
        if (Looper.myLooper() != main.getLooper()) throw new IllegalStateException("Main thread required");
        return started;
    }

    public void addListener(final Listener listener) {
        onMain(() -> {
            if (!listeners.add(listener)) return;
            if (started && current.state == State.READY && !isFresh(current)) {
                beginAttempt();
            } else {
                listener.onTorStateChanged(current);
                if (current.state == State.READY) schedulePoll(0);
            }
        });
    }

    public void removeListener(final Listener listener) {
        onMain(() -> {
            listeners.remove(listener);
            if (listeners.isEmpty() && current.state == State.READY) main.removeCallbacks(poll);
        });
    }

    /** Starting an already-failed instance never silently retries it. */
    public void start() {
        onMain(() -> {
            if (!started) {
                started = true;
                beginAttempt();
            }
        });
    }

    /** Recheck the existing engine. Never stop or restart native Tor. */
    public void retry() {
        onMain(() -> {
            if (current.state != State.FAILED) return;
            started = true;
            beginAttempt();
        });
    }

    /** May be called from a request thread; unavailable Tor cannot yield a direct client. */
    public OkHttpClient requireReadyClient() throws IOException {
        final var snapshot = current;
        if (snapshot.state != State.READY || snapshot.client == null) {
            throw new IOException("Tor is unavailable");
        }
        if (!isFresh(snapshot)) {
            onMain(() -> {
                if (current == snapshot) fail(Failure.TIMEOUT);
            });
            throw new IOException("Tor readiness expired");
        }
        return snapshot.client;
    }

    /** Pure readiness read. It never binds, retries, stops or starts the native engine. */
    public ReadyRoute requireReadyRoute() throws IOException {
        final var snapshot = current;
        if (closed || snapshot.state != State.READY || snapshot.client == null
                || snapshot.generation < 0 || !isFresh(snapshot)) throw new IOException("Tor route unavailable");
        final var endpoint = numericEndpoint(snapshot.endpoint);
        final var proxy = snapshot.client.proxy();
        if (proxy == null || proxy.type() != Proxy.Type.SOCKS
                || !endpoint.equals(proxy.address())) throw new IOException("Tor route mismatch");
        return new ReadyRoute(this, snapshot, endpoint);
    }

    /** Request/broker-thread gate; no Handler posts or controller mutation during watchdog checks. */
    public boolean isCurrent(final ReadyRoute route) {
        final var snapshot = current;
        return route != null && route.owner == this && !closed && snapshot.state == State.READY
                && isFresh(snapshot) && snapshot.generation == route.generation
                && snapshot.client == route.client && Objects.equals(snapshot.endpoint, route.endpoint);
    }

    private static InetSocketAddress numericEndpoint(InetSocketAddress endpoint) throws IOException {
        if (endpoint == null || endpoint.isUnresolved() || endpoint.getPort() < 1
                || !endpoint.getAddress().isLoopbackAddress()) throw new IOException("Tor endpoint unavailable");
        return new InetSocketAddress(InetAddress.getByAddress(endpoint.getAddress().getAddress()), endpoint.getPort());
    }

    private boolean isFresh(final Snapshot snapshot) {
        return clock.elapsedRealtime() - snapshot.verifiedAt < timing.freshnessMs;
    }

    private void beginAttempt() {
        if (probes.isBusy()) {
            fail(Failure.RESTART_REQUIRED);
            return;
        }
        probes.nextGeneration();
        main.removeCallbacks(poll);
        main.removeCallbacks(startupDeadline);
        controlSeen = false;
        attemptStartedAt = clock.elapsedRealtime();
        clientEndpoint = null;
        readyClient = null;
        publish(new Snapshot(State.STARTING, null, probes.generation(), 0, null));
        main.postDelayed(startupDeadline, timing.controlTimeoutMs);
        try {
            // The backend keeps a successful binding; a denied initial bind may be retried.
            if (!backendBound) backend.bind(backendEvents);
        } catch (RuntimeException failure) {
            fail(Failure.UNAVAILABLE);
            return;
        }
        probeIfNeeded();
    }

    private void probeIfNeeded() {
        if (!started || current.state == State.FAILED || probes.isBusy()
                || (current.state == State.READY && listeners.isEmpty())) return;
        main.removeCallbacks(poll);
        if (current.state == State.STARTING && startupExpired()) return;
        final var probe = probes.acquire(clock.elapsedRealtime(), timing.probeTimeoutMs);
        probeDeadline = () -> {
            if (probes.isCurrent(probe) && probe.expired(clock.elapsedRealtime())) {
                fail(Failure.RESTART_REQUIRED);
                // Cancellation is best effort. Keep the slot until the runnable really exits.
                if (worker != null) worker.interrupt();
            }
        };
        main.postDelayed(probeDeadline, timing.probeTimeoutMs);
        worker = new Thread(() -> {
            ProbeResult result = null;
            Failure failure = null;
            try {
                result = backend.probe();
            } catch (RestartRequiredException error) {
                failure = Failure.RESTART_REQUIRED;
            } catch (IOException | RuntimeException error) {
                failure = Failure.UNAVAILABLE;
            } finally {
                final var completedResult = result;
                final var completedFailure = failure;
                main.post(() -> completeProbe(probe, completedResult, completedFailure));
            }
        }, "purl-tor-control");
        worker.setDaemon(true);
        worker.start();
    }

    private void completeProbe(final TorProbeGate.Probe probe, final ProbeResult result, final Failure failure) {
        // Posting from finally can race the last instructions of Thread.run. Do not
        // release its lease until the thread itself has actually terminated.
        if (worker != null && worker.isAlive()) {
            main.postDelayed(() -> completeProbe(probe, result, failure), 1);
            return;
        }
        boolean accepted = probes.release(probe);
        worker = null;
        if (probeDeadline != null) main.removeCallbacks(probeDeadline);
        if (closed || !accepted || current.state == State.FAILED) return;
        // A reply arriving after its deadline cannot win a race with a delayed Handler callback.
        if (probe.expired(clock.elapsedRealtime())) {
            fail(Failure.RESTART_REQUIRED);
            return;
        }
        if (current.state == State.STARTING && startupExpired()) return;
        if (failure != null || result == null) {
            fail(failure == null ? Failure.UNAVAILABLE : failure);
            return;
        }
        controlSeen |= result.controlAvailable;
        if (result.endpoint != null) {
            try {
                if (!result.endpoint.equals(clientEndpoint)) {
                    readyClient = clientFactory.apply(result.endpoint);
                    clientEndpoint = result.endpoint;
                }
                if (readyClient == null) throw new IllegalArgumentException("Missing Tor client");
            } catch (RuntimeException error) {
                fail(Failure.UNAVAILABLE);
                return;
            }
            main.removeCallbacks(startupDeadline);
            publish(new Snapshot(State.READY, null, probes.generation(), clock.elapsedRealtime(), readyClient, clientEndpoint));
            if (!listeners.isEmpty()) schedulePoll(timing.pollIntervalMs);
        } else if (current.state == State.READY) {
            fail(Failure.UNAVAILABLE);
        } else {
            checkStartupDeadline();
            if (current.state == State.STARTING) schedulePoll(Math.min(1_000, timing.pollIntervalMs));
        }
    }

    private boolean startupExpired() {
        long limit = controlSeen ? timing.startupTimeoutMs : timing.controlTimeoutMs;
        if (clock.elapsedRealtime() - attemptStartedAt < limit) return false;
        fail(Failure.TIMEOUT);
        return true;
    }

    private void checkStartupDeadline() {
        main.removeCallbacks(startupDeadline);
        if (current.state != State.STARTING || startupExpired()) return;
        long limit = controlSeen ? timing.startupTimeoutMs : timing.controlTimeoutMs;
        main.postDelayed(startupDeadline, limit - (clock.elapsedRealtime() - attemptStartedAt));
    }

    private void schedulePoll(final long delayMs) {
        main.removeCallbacks(poll);
        main.postDelayed(poll, delayMs);
    }

    private void fail(final Failure failure) {
        if (closed) return;
        if (current.state == State.FAILED
                && (current.failure == failure || failure != Failure.RESTART_REQUIRED)) return;
        probes.nextGeneration();
        main.removeCallbacks(poll);
        main.removeCallbacks(startupDeadline);
        publish(new Snapshot(State.FAILED, failure, probes.generation(), 0, null));
    }

    private void publish(final Snapshot snapshot) {
        current = snapshot;
        for (final var listener : new HashSet<>(listeners)) {
            if (listeners.contains(listener)) listener.onTorStateChanged(snapshot);
        }
    }

    private void onMain(final Runnable action) {
        if (Looper.myLooper() == main.getLooper()) {
            if (!closed) action.run();
        } else {
            main.post(() -> { if (!closed) action.run(); });
        }
    }

    static synchronized TorController setInstanceForTests(final TorController replacement) {
        var previous = instance;
        instance = replacement;
        return previous;
    }

    int listenerCountForTests() { return listeners.size(); }

    void closeForTests() {
        onMain(() -> {
            closed = true;
            probes.nextGeneration();
            listeners.clear();
            main.removeCallbacks(poll);
            main.removeCallbacks(startupDeadline);
            if (probeDeadline != null) main.removeCallbacks(probeDeadline);
            if (worker != null) worker.interrupt();
        });
    }

    private static final class RestartRequiredException extends IOException { }

    /** This owner only holds the application context, never an Activity. */
    private static final class NativeBackend implements Backend {
        private final Context app;
        private volatile TorService service;
        private TorControlConnection ownedConnection;
        private BackendEvents events;
        private boolean bound;
        private boolean receiverRegistered;
        private volatile boolean engineFailed;

        private final ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(final ComponentName name, final IBinder binder) {
                if (!(binder instanceof TorService.LocalBinder)) {
                    engineFailed = true;
                    events.unavailable(true);
                    return;
                }
                service = ((TorService.LocalBinder) binder).getService();
                events.bound();
            }
            @Override public void onServiceDisconnected(final ComponentName name) {
                service = null;
                engineFailed = true;
                events.unavailable(true);
            }
            @Override public void onBindingDied(final ComponentName name) {
                onServiceDisconnected(name);
            }
            @Override public void onNullBinding(final ComponentName name) {
                engineFailed = true;
                events.unavailable(true);
            }
        };

        private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
            @Override public void onReceive(final Context context, final Intent intent) {
                if (!app.getPackageName().equals(intent.getStringExtra(TorService.EXTRA_SERVICE_PACKAGE_NAME))) return;
                String status = intent.getStringExtra(TorService.EXTRA_STATUS);
                if (TorService.ACTION_ERROR.equals(intent.getAction()) || TorService.STATUS_OFF.equals(status)
                        || TorService.STATUS_STOPPING.equals(status)) {
                    engineFailed = true;
                    events.unavailable(true);
                } else if (TorService.STATUS_ON.equals(status)) {
                    // A status broadcast asks for verification; it is not proof of readiness.
                    events.bound();
                }
            }
        };

        private NativeBackend(final Context app) { this.app = app; }

        @Override public void bind(final BackendEvents events) {
            this.events = events;
            if (engineFailed) {
                events.unavailable(true);
                return;
            }
            if (bound) return;
            if (!receiverRegistered) {
                final var filter = new IntentFilter(TorService.ACTION_STATUS);
                filter.addAction(TorService.ACTION_ERROR);
                ContextCompat.registerReceiver(app, statusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
                receiverRegistered = true;
            }
            bound = app.bindService(new Intent(app, TorService.class), connection, Context.BIND_AUTO_CREATE);
            if (!bound) events.unavailable(false);
        }

        @Override public ProbeResult probe() throws IOException {
            if (engineFailed) throw new RestartRequiredException();
            final var currentService = service;
            if (currentService == null) return ProbeResult.waitingForControl();
            final var control = currentService.getTorControlConnection();
            // The library publishes its controller before authenticating it. Its listener
            // discovery occurs after authentication; -1 means that initialization is pending.
            if (control == null || currentService.getSocksPort() < 0) return ProbeResult.waitingForControl();
            final String circuit;
            final String listeners;
            try {
                if (ownedConnection != control) {
                    control.takeOwnership();
                    ownedConnection = control;
                }
                circuit = control.getInfo("status/circuit-established");
                listeners = control.getInfo("net/listeners/socks");
            } catch (IOException error) {
                throw new RestartRequiredException();
            }
            if (!"1".equals(circuit)) return ProbeResult.waitingForCircuit();
            final var endpoint = TorEndpoint.parse(listeners);
            // Verify the advertised SOCKS listener without opening any destination.
            try (final var socket = new Socket()) {
                socket.connect(endpoint, 1_000);
                socket.setSoTimeout(1_000);
                socket.getOutputStream().write(new byte[] {5, 1, 0});
                if (socket.getInputStream().read() != 5 || socket.getInputStream().read() != 0) {
                    throw new IOException("Tor SOCKS listener unavailable");
                }
            }
            return ProbeResult.ready(endpoint);
        }
    }
}
