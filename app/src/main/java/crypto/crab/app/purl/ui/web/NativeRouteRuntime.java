package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** One process coordinator's broker lifetime. No renderer registry, proxy or navigation authority. */
final class NativeRouteRuntime {
    enum State { EMPTY, STARTING, LIVE, RETIRING, BLOCKED }
    enum Failure { NONE, START, STALE, STOP }

    interface Main {
        void assertMainThread();
        /** Always enqueue; never call inline, including from a worker. */
        void post(Runnable action);
    }

    interface Broker {
        InetSocketAddress endpoint();
        void close();
        boolean awaitStopped(long timeoutMs) throws InterruptedException;
    }

    interface Factory {
        /** Return the owned broker even if retired races construction. Never abandon a created broker. */
        Broker create(NativeRouteIdentity identity, BooleanSupplier current, Runnable closed) throws IOException;
    }

    static final class Token {
        final NativeRouteIdentity identity;
        private final BooleanSupplier transportCurrent;
        private final AtomicBoolean live = new AtomicBoolean(true);
        private volatile InetSocketAddress endpoint;
        // Main-thread ownership; live can be revoked by the broker's terminal callback.
        private Broker broker;

        Token(NativeRouteIdentity identity, BooleanSupplier transportCurrent) {
            this.identity = identity;
            this.transportCurrent = transportCurrent;
        }

        boolean isCurrent() {
            if (!live.get()) return false;
            try {
                if (transportCurrent.getAsBoolean()) return live.get();
            } catch (RuntimeException unavailable) { /* terminal refusal below */ }
            live.set(false);
            return false;
        }

        InetSocketAddress endpoint() { return endpoint; }
        void revoke() { live.set(false); }
    }

    private final Main main;
    private final Executor worker;
    private final Factory factory;
    private final long stopWaitMs;
    private Runnable observer = () -> { };
    private State state = State.EMPTY;
    private Failure failure = Failure.NONE;
    private Token token;
    private boolean inFlight, notificationPosted;

    NativeRouteRuntime(Main main, Executor worker, Factory factory, long stopWaitMs) {
        this.main = Objects.requireNonNull(main);
        this.worker = Objects.requireNonNull(worker);
        this.factory = Objects.requireNonNull(factory);
        if (stopWaitMs < 0 || stopWaitMs > 1000) throw new IllegalArgumentException("Bounded stop observation required");
        this.stopWaitMs = stopWaitMs;
    }

    static NativeRouteRuntime production(Main main) {
        final var worker = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), action -> {
                    final var thread = new Thread(action, "purl-native-lifetime");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        worker.allowCoreThreadTimeOut(true);
        return new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
            if (identity.policy() != NativeRouteIdentity.Policy.DIRECT_HTTP
                    && identity.policy() != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION)
                throw new IOException("Private route requires authenticated worker adoption");
            if (identity.directVisit() != null) return identity.directVisit().broker(current, closed);
            final boolean tor = identity.policy() == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
            return new NativeRouteBroker(tor, current,
                    tor ? NativeRouteConnector.tor(identity.upstream()) : NativeRouteConnector.direct(), closed);
        }, 250);
    }

    void observe(Runnable observer) {
        main.assertMainThread();
        this.observer = Objects.requireNonNull(observer);
    }

    State state() { main.assertMainThread(); return state; }
    Failure failure() { main.assertMainThread(); return failure; }
    Token token() { main.assertMainThread(); return token; }

    /** Only an explicit coordinator acquisition can start a factory. No requests are queued here. */
    boolean prepare(NativeRouteIdentity identity, BooleanSupplier transportCurrent) {
        main.assertMainThread();
        Objects.requireNonNull(identity);
        Objects.requireNonNull(transportCurrent);
        if ((identity.policy() != NativeRouteIdentity.Policy.DIRECT_HTTP
                && identity.policy() != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION)
                || state != State.EMPTY || inFlight) return false;
        final var starting = new Token(identity, transportCurrent);
        if (!starting.isCurrent()) { failure = Failure.STALE; changed(); return false; }
        token = starting;
        failure = Failure.NONE;
        state = State.STARTING;
        inFlight = true;
        changed();
        try {
            worker.execute(() -> {
                Broker created = null;
                try {
                    if (starting.isCurrent()) {
                        created = factory.create(identity, starting::isCurrent, () -> {
                            // Revocation is synchronous even if the main thread is paused/busy.
                            starting.revoke();
                            main.post(() -> brokerClosed(starting));
                        });
                    }
                } catch (IOException | RuntimeException failedStart) {
                    // A production factory transfers a successful constructor result exactly once.
                }
                final var result = created;
                main.post(() -> created(starting, result));
            });
        } catch (RuntimeException rejected) {
            inFlight = false;
            starting.revoke();
            token = null;
            state = State.EMPTY;
            failure = Failure.START;
            changed();
        }
        return true;
    }

    /** Transfer an existing authenticated private broker, never create another router/listener.
     * Retirement proof belongs to the Controller, not to a successful port connect or close.
     */
    boolean adoptPrivate(NativeRouteIdentity identity, BooleanSupplier current, BooleanSupplier retired) {
        main.assertMainThread();
        Objects.requireNonNull(current); Objects.requireNonNull(retired);
        if (identity == null || !identity.ownsPrivateBroker()
                || state != State.EMPTY || inFlight) return false;
        final var adopted = new Token(identity, current);
        if (!adopted.isCurrent()) return false;
        adopted.endpoint = numericLoopback(identity.upstream());
        adopted.broker = new Broker() {
            @Override public InetSocketAddress endpoint() { return adopted.endpoint; }
            @Override public void close() { /* Controller terminal fence retires the private process. */ }
            @Override public boolean awaitStopped(long timeoutMs) {
                // Never poll a socket/listener as generation retirement proof.
                return retired.getAsBoolean();
            }
        };
        token = adopted;
        state = State.LIVE;
        failure = Failure.NONE;
        changed();
        return true;
    }

    private void created(Token starting, Broker created) {
        main.assertMainThread();
        // The old slot is never replaced until this completion and its stop receipt.
        if (token != starting) throw new IllegalStateException("Broker ownership lost");
        inFlight = false;
        starting.broker = created;
        if (created == null) {
            starting.revoke();
            token = null;
            state = State.EMPTY;
            if (failure == Failure.NONE) failure = Failure.START;
            changed();
            return;
        }
        try { starting.endpoint = numericLoopback(created.endpoint()); }
        catch (RuntimeException invalidEndpoint) {
            failure = Failure.START;
            starting.revoke();
        }
        if (!starting.isCurrent() || state == State.RETIRING) {
            if (failure == Failure.NONE) failure = Failure.STALE;
            retire();
        } else {
            state = State.LIVE;
            changed();
        }
    }

    private void brokerClosed(Token closed) {
        main.assertMainThread();
        if (token != closed) return;
        if (failure == Failure.NONE) failure = Failure.STALE;
        if (state == State.LIVE || state == State.STARTING) retire();
        // A close from our stop worker is already accounted for by that in-flight receipt.
    }

    void retire() {
        main.assertMainThread();
        if (token == null) return;
        token.revoke();
        if (state == State.BLOCKED) return;
        state = State.RETIRING;
        changed();
        if (!inFlight && token.broker != null) stop(token);
    }

    /** Explicit retry only checks the retained object; it never starts a replacement. */
    void checkRetirement() {
        main.assertMainThread();
        if (state == State.BLOCKED && !inFlight && token != null) {
            state = State.RETIRING;
            changed();
            stop(token);
        }
    }

    private void stop(Token retiring) {
        inFlight = true;
        try {
            worker.execute(() -> {
                boolean stopped = false;
                try {
                    retiring.broker.close();
                    stopped = retiring.broker.awaitStopped(stopWaitMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (RuntimeException cleanupFailure) {
                    // Retain the object; failed cleanup is not an empty process slot.
                }
                final boolean result = stopped;
                main.post(() -> stopped(retiring, result));
            });
        } catch (RuntimeException rejected) {
            inFlight = false;
            state = State.BLOCKED;
            failure = Failure.STOP;
            changed();
        }
    }

    private void stopped(Token retiring, boolean stopped) {
        main.assertMainThread();
        if (token != retiring) throw new IllegalStateException("Retirement ownership lost");
        inFlight = false;
        if (stopped) {
            token = null;
            state = State.EMPTY;
        } else {
            state = State.BLOCKED;
            failure = Failure.STOP;
        }
        changed();
    }

    private void changed() {
        if (notificationPosted) return;
        notificationPosted = true;
        main.post(() -> {
            main.assertMainThread();
            notificationPosted = false;
            observer.run();
        });
    }

    /** Rebuild from raw address bytes so a resolved hostname never reaches proxy formatting. */
    static InetSocketAddress numericLoopback(InetSocketAddress endpoint) {
        if (endpoint == null || endpoint.isUnresolved() || endpoint.getPort() < 1
                || !endpoint.getAddress().isLoopbackAddress()) {
            throw new IllegalArgumentException("Numeric loopback endpoint required");
        }
        try {
            return new InetSocketAddress(InetAddress.getByAddress(endpoint.getAddress().getAddress()), endpoint.getPort());
        } catch (java.net.UnknownHostException invalidBytes) {
            throw new IllegalArgumentException("Invalid numeric loopback endpoint", invalidBytes);
        }
    }
}
