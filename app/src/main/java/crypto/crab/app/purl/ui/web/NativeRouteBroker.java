package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ViewerDestination;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Bounded SOCKS5 TCP admission for one fixed viewer policy/controller generation.
 * This helper performs no destination resolution or transport selection. It is not a
 * DNS/UDP/system-service boundary. A controller must retire its broker on generation
 * changes; repeated local checks cannot atomically freeze an external controller.
 */
public final class NativeRouteBroker implements AutoCloseable, NativeRouteRuntime.Broker {
    public static final long NYM_CONNECTION_LIFETIME_MS = TimeUnit.MINUTES.toMillis(15);

    /** The sole upstream operation. Register one fresh socket BEFORE resolve/connect/handshake
     * I/O, abort if registration refuses, and return that connected raw socket. Close it on
     * failure. All I/O must have bounded deadlines; closing cannot interrupt every resolver.
     * A blocked connector retains its session slot, preventing replacement-worker buildup.
     */
    public interface Connector {
        Socket connect(String host, int port, SocketOwner owner) throws IOException;
    }

    public interface SocketOwner {
        /** Transfers socket ownership, including pending connection cancellation, to the broker.
         * Refusal closes the supplied socket. This method never dials or resolves.
         */
        boolean own(Socket socket);
        /** Recheck after potentially blocking work and before the next upstream operation. */
        boolean isCurrent();
    }

    /** A pending object must be owned before lookup/connect. It is returned unchanged on success. */
    public interface StreamConnector {
        NativeRouteUpstream connect(String host, int port, StreamOwner owner) throws IOException;
    }
    public interface StreamOwner {
        /** Own before any lookup/connect; refusal aborts outside the owner lock. */
        boolean own(NativeRouteUpstream upstream);
        boolean isCurrent();
        /** One transition from lookup to connect; never extends a revoked lookup. */
        boolean beginConnect();
        int remainingAcquisitionMs() throws IOException;
    }

    static final class Limits {
        final int sessions, framingMs, idleMs, bufferBytes, acquisitionMs;
        final long lifetimeMs;
        Limits(final int sessions, final int framingMs, final int idleMs,
               final long lifetimeMs, final int bufferBytes) {
            this(sessions, framingMs, idleMs, lifetimeMs, bufferBytes, 30000);
        }
        Limits(final int sessions, final int framingMs, final int idleMs,
               final long lifetimeMs, final int bufferBytes, final int acquisitionMs) {
            if (acquisitionMs < 1 || acquisitionMs > 30000 || sessions < 1 || sessions > 16 || framingMs < 1 || framingMs > 5000 || idleMs < 1 || idleMs > 60000
                    || lifetimeMs < 1 || lifetimeMs > TimeUnit.MINUTES.toMillis(15)
                    || bufferBytes < 1 || bufferBytes > 16 * 1024) {
                throw new IllegalArgumentException("Positive bounded broker limits required");
            }
            this.sessions = sessions;
            this.framingMs = framingMs;
            this.idleMs = idleMs;
            this.lifetimeMs = lifetimeMs;
            this.bufferBytes = bufferBytes;
            this.acquisitionMs = acquisitionMs;
        }
    }

    private final Object lock = new Object();
    private final Set<Session> sessions = new HashSet<>();
    private final boolean tor;
    private final boolean nym;
    private final boolean managedResolution;
    private final BooleanSupplier generationCurrent;
    private final BooleanSupplier destinationCurrent;
    private final StreamConnector connector;
    private final I2pRoutePolicy i2pPolicy;
    private final Limits limits;
    private final ServerSocket listener;
    private final InetSocketAddress endpoint;
    private final Runnable onClosed;
    private final boolean terminalBeforeCleanup;
    private final ThreadPoolExecutor workers, pumps;
    private final ScheduledExecutorService deadlines;
    private final Thread acceptor;
    private volatile boolean closed;
    private long nextObservedIncarnation; // broker lock; observation identity only, never route authority

    public NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                             final Connector connector) throws IOException {
        this(tor, generationCurrent, connector, () -> { });
    }

    NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                      final Connector connector, final Runnable onClosed) throws IOException {
        this(tor, generationCurrent, connector,
                new Limits(16, 5000, 60000, TimeUnit.MINUTES.toMillis(15), 16 * 1024), onClosed);
    }

    NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                      final Connector connector, final Limits limits) throws IOException {
        this(tor, generationCurrent, connector, limits, () -> { });
    }

    NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                      final Connector connector, final Limits limits, final Runnable onClosed) throws IOException {
        this(tor, null, generationCurrent, generationCurrent, socketAdapter(connector), limits, onClosed, false);
    }

    static NativeRouteBroker directManaged(BooleanSupplier current, Connector connector, Runnable closed)
            throws IOException {
        return new NativeRouteBroker(false, null, current, current, socketAdapter(connector),
                new Limits(16, 5000, 60000, TimeUnit.MINUTES.toMillis(15), 16 * 1024),
                closed, false, false, true);
    }

    /** Worker policy seam. This bind grants no SDK or requester readiness. */
    public static NativeRouteBroker nym(final BooleanSupplier lifetimeCurrent,
                                       final BooleanSupplier destinationCurrent, final Connector connector,
                                       final Runnable terminal) throws IOException {
        return new NativeRouteBroker(false, null, lifetimeCurrent, destinationCurrent, socketAdapter(connector),
                new Limits(16, 5000, 60000, NYM_CONNECTION_LIFETIME_MS, 16 * 1024),
                terminal, true, true);
    }

    /** The app-owned resolver and destination use one occupied session and the original SDK listener. */
    public static NativeRouteBroker nymManaged(final BooleanSupplier lifetimeCurrent,
                                               final BooleanSupplier destinationCurrent,
                                               final InetSocketAddress sdkEndpoint, final byte[] resolverBootstrap,
                                               final NativeRouteConnector.NymResolver resolver,
                                               final Runnable terminal) throws IOException {
        final var limits = new Limits(16, 5000, 60000, NYM_CONNECTION_LIFETIME_MS, 16 * 1024);
        final var connector = NativeRouteConnector.nymManaged(sdkEndpoint, resolverBootstrap, resolver,
                limits.acquisitionMs);
        return new NativeRouteBroker(false, null, lifetimeCurrent, destinationCurrent, socketAdapter(connector),
                limits, terminal, true, true, true);
    }

    /** Unwired transport seam. This does not grant router readiness or a renderer lease. */
    public static NativeRouteBroker i2p(final I2pRoutePolicy policy,
                                       final BooleanSupplier generationCurrent,
                                       final StreamConnector connector) throws IOException {
        return i2p(policy, generationCurrent, connector,
                new Limits(16, 5000, 60000, TimeUnit.MINUTES.toMillis(15), 16 * 1024));
    }

    static NativeRouteBroker i2p(final I2pRoutePolicy policy, final BooleanSupplier current,
                                final StreamConnector connector, final Limits limits) throws IOException {
        if (policy == null) throw new IllegalArgumentException("Fixed I2P policy required");
        return new NativeRouteBroker(false, policy, current, current, connector, limits, () -> { }, false);
    }

    /** Private worker endpoint: lifetime survives the bounded unowned recreation gap,
     * but no destination work/active streams survive that gap. Terminal close self-retires
     * the worker through its existing fatal Generation callback.
     */
    public static NativeRouteBroker i2p(final I2pRoutePolicy policy, final BooleanSupplier lifetimeCurrent,
                                       final BooleanSupplier destinationCurrent, final StreamConnector connector,
                                       final Runnable terminal) throws IOException {
        if (policy == null) throw new IllegalArgumentException("Fixed I2P policy required");
        return new NativeRouteBroker(false, policy, lifetimeCurrent, destinationCurrent, connector,
                new Limits(16, 5000, 60000, TimeUnit.MINUTES.toMillis(15), 16 * 1024), terminal, true);
    }

    private static StreamConnector socketAdapter(final Connector connector) {
        if (connector == null) throw new IllegalArgumentException("Connector required");
        return (host, port, owner) -> {
            final var registered = new NativeRouteUpstream.SocketStream[1];
            final var socket = connector.connect(host, port, new SocketOwner() {
                @Override public boolean own(final Socket socket) {
                    if (socket == null) return false;
                    if (registered[0] != null && registered[0].socket == socket)
                        return owner.own(registered[0]);
                    final var stream = new NativeRouteUpstream.SocketStream(socket);
                    if (!owner.own(stream)) return false;
                    registered[0] = stream;
                    return true;
                }
                @Override public boolean isCurrent() { return owner.isCurrent(); }
            });
            if (registered[0] == null || registered[0].socket != socket) {
                closeSocket(socket);
                throw new IOException("Unowned upstream return");
            }
            if (socket.isConnected() && !socket.isClosed()) socket.setSoTimeout(0);
            return registered[0];
        };
    }

    private NativeRouteBroker(final boolean tor, final I2pRoutePolicy i2pPolicy,
                              final BooleanSupplier generationCurrent, final BooleanSupplier destinationCurrent,
                              final StreamConnector connector, final Limits limits, final Runnable onClosed,
                              final boolean terminalBeforeCleanup) throws IOException {
        this(tor, i2pPolicy, generationCurrent, destinationCurrent, connector, limits,
                onClosed, terminalBeforeCleanup, false);
    }

    private NativeRouteBroker(final boolean tor, final I2pRoutePolicy i2pPolicy,
                              final BooleanSupplier generationCurrent, final BooleanSupplier destinationCurrent,
                              final StreamConnector connector, final Limits limits, final Runnable onClosed,
                              final boolean terminalBeforeCleanup, final boolean nym) throws IOException {
        this(tor, i2pPolicy, generationCurrent, destinationCurrent, connector, limits,
                onClosed, terminalBeforeCleanup, nym, false);
    }

    private NativeRouteBroker(final boolean tor, final I2pRoutePolicy i2pPolicy,
                              final BooleanSupplier generationCurrent, final BooleanSupplier destinationCurrent,
                              final StreamConnector connector, final Limits limits, final Runnable onClosed,
                              final boolean terminalBeforeCleanup, final boolean nym,
                              final boolean managedResolution) throws IOException {
        if (generationCurrent == null || destinationCurrent == null || connector == null || limits == null || onClosed == null) {
            throw new IllegalArgumentException("Fixed policy, generation and connector required");
        }
        this.tor = tor;
        this.nym = nym;
        this.managedResolution = managedResolution;
        this.i2pPolicy = i2pPolicy;
        this.generationCurrent = generationCurrent;
        this.destinationCurrent = destinationCurrent;
        this.connector = connector;
        this.limits = limits;
        this.onClosed = onClosed;
        this.terminalBeforeCleanup = terminalBeforeCleanup;
        listener = new ServerSocket();
        try {
            // Construct the numeric address locally; no loopback hostname lookup.
            listener.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0),
                    limits.sessions);
        } catch (IOException failure) {
            try { listener.close(); } catch (IOException ignored) { }
            throw failure;
        }
        endpoint = (InetSocketAddress) listener.getLocalSocketAddress();
        workers = pool("purl-native-session", limits.sessions);
        pumps = pool("purl-native-pump", limits.sessions);
        deadlines = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "purl-native-deadline"));
        acceptor = daemon(this::accept, "purl-native-accept");
        // Only one periodic task is scheduled; there is no per-session deadline task queue.
        deadlines.scheduleWithFixedDelay(this::expire, 20, 20, TimeUnit.MILLISECONDS);
        acceptor.start();
    }

    public int port() { return listener.getLocalPort(); }

    @Override public InetSocketAddress endpoint() { return endpoint; }

    private static Thread daemon(final Runnable runnable, final String name) {
        final var thread = new Thread(runnable, name);
        thread.setDaemon(true);
        return thread;
    }

    private static ThreadPoolExecutor pool(final String name, final int count) {
        return new ThreadPoolExecutor(count, count, 0, TimeUnit.MILLISECONDS,
                new SynchronousQueue<>(), r -> daemon(r, name), new ThreadPoolExecutor.AbortPolicy());
    }

    private void accept() {
        while (!closed) {
            Socket socket = null;
            try {
                socket = listener.accept();
                final Session session;
                synchronized (lock) {
                    session = closed || sessions.size() >= limits.sessions || !destinationValid()
                            ? null : new Session(socket);
                    if (session != null) sessions.add(session);
                }
                if (session == null) { closeSocket(socket); continue; }
                try { workers.execute(() -> serve(session)); }
                catch (RejectedExecutionException refusal) { retire(session); }
            } catch (IOException failedAccept) {
                closeSocket(socket);
                if (!closed) close();
            }
        }
    }

    private void serve(final Session session) {
        Future<?> downstream = null;
        boolean admittedRequest = false, successReplyStarted = false;
        try {
            final var input = session.client.getInputStream();
            if (octet(session, input) != 5) throw new BadFrame();
            final int count = octet(session, input);
            if (count == 0) throw new BadFrame();
            boolean noAuth = false;
            for (int i = 0; i < count; i++) noAuth |= octet(session, input) == 0;
            session.client.getOutputStream().write(new byte[]{5, (byte) (noAuth ? 0 : 255)});
            if (!noAuth) return;
            if (octet(session, input) != 5) throw new BadFrame();
            final int command = octet(session, input);
            if (octet(session, input) != 0) throw new BadFrame();
            final int type = octet(session, input);
            final String host;
            if (type == 3) {
                final int length = octet(session, input);
                if (length == 0) throw new BadFrame();
                final byte[] bytes = new byte[length];
                for (int i = 0; i < length; i++) {
                    final int value = octet(session, input);
                    if (value < 33 || value > 126) throw new BadFrame();
                    bytes[i] = (byte) value;
                }
                host = new String(bytes, StandardCharsets.US_ASCII);
            } else if (type == 1) {
                host = octet(session, input) + "." + octet(session, input) + "."
                        + octet(session, input) + "." + octet(session, input);
            } else if (type == 4) {
                // Render literal groups directly, preserving IPv6 even for mapped IPv4.
                final var literal = new StringBuilder();
                for (int i = 0; i < 8; i++) {
                    if (i > 0) literal.append(':');
                    literal.append(Integer.toHexString((octet(session, input) << 8) | octet(session, input)));
                }
                host = literal.toString();
            } else {
                reply(session, 8);
                return;
            }
            final int port = (octet(session, input) << 8) | octet(session, input);
            if (port == 0) throw new BadFrame();
            if (command != 1) { reply(session, 7); return; }
            final var destination = ViewerDestination.classifyHost(host);
            final String admitted = i2pPolicy == null
                    ? ((nym ? crypto.crab.app.purl.utils.NymDestinationPolicy.permitsHost(host, port)
                            : destination.permits(tor)) ? destination.host() : null)
                    : (type == 3 ? i2pPolicy.admit(host, port) : null);
            if (admitted == null) { reply(session, 2); return; }
            admittedRequest = true;
            // Admission is linearized under the lock. Network work never holds that lock.
            synchronized (lock) {
                if (!session.current()) return;
                if (i2pPolicy != null || managedResolution) {
                    session.phase = 1;
                    session.phaseDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.acquisitionMs);
                }
            }
            final var upstream = connector.connect(admitted, port, session);
            final boolean usable;
            synchronized (lock) {
                usable = upstream != null && upstream == session.upstream && session.current()
                        && (i2pPolicy == null || session.phase == 2)
                        && upstream.isConnected() && !upstream.isClosed();
                if (usable) {
                    // Ownership persists until the connector and BOTH pump tasks finish.
                    session.phase = 3;
                    session.lastActivity = System.nanoTime();
                }
            }
            if (!usable) { abort(upstream); return; }
            successReplyStarted = true;
            reply(session, 0);
            if (nym) forwardTlsOpening(session, input, upstream);
            // Watchdog owns idle/absolute expiration; per-direction read timeouts would
            // wrongly kill a half-closed upload while its response direction stays active.
            session.client.setSoTimeout(0);
            downstream = pumps.submit(() -> relay(session, upstream, new NativeRouteUpstream.SocketStream(session.client)));
            relay(session, new NativeRouteUpstream.SocketStream(session.client), upstream);
            // EOF only half-closes the destination. Let its remaining response finish.
            downstream.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | BadFrame | java.util.concurrent.ExecutionException
                 | RuntimeException failure) {
            // Refusal/cancellation/transport failure never retries or chooses another route.
            if (i2pPolicy != null && admittedRequest && !successReplyStarted) {
                final int code = failure instanceof I2pRouteConnector.AcquisitionFailure refused ? refused.replyCode : 1;
                try { reply(session, code); } catch (IOException alreadyClosed) { /* No replay or second channel. */ }
            }
        } finally {
            session.close();
            // Do not free the admission slot while the other task still owns a relay buffer.
            if (downstream != null) {
                boolean interrupted = false;
                while (!downstream.isDone()) {
                    try { downstream.get(); }
                    catch (InterruptedException waitInterrupted) { interrupted = true; }
                    catch (java.util.concurrent.ExecutionException finishedFailure) { break; }
                }
                if (interrupted) Thread.currentThread().interrupt();
            }
            retire(session);
        }
    }

    /** Reject non-TLS openings before relaying browser bytes. The client still authenticates TLS. */
    private void forwardTlsOpening(Session session, InputStream input, NativeRouteUpstream upstream)
            throws IOException, BadFrame {
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.framingMs);
        final byte[] opening = new byte[6]; // TLSPlaintext header followed by the handshake type.
        final int handshake = 22;
        final int clientHello = 1;
        opening[0] = (byte) octet(session, input, deadline);
        if (opening[0] != handshake) throw new BadFrame();
        for (int i = 1; i < opening.length; i++) opening[i] = (byte) octet(session, input, deadline);
        final int recordLength = Byte.toUnsignedInt(opening[3]) * 256 + Byte.toUnsignedInt(opening[4]);
        if (opening[1] != 3 || opening[2] < 1 || opening[2] > 3
                || recordLength == 0 || recordLength > 16 * 1024 || opening[5] != clientHello
                || !session.isCurrent()) throw new BadFrame();
        upstream.output().write(opening);
    }

    private int octet(final Session session, final InputStream input) throws IOException {
        return octet(session, input, session.handshakeDeadline);
    }

    private int octet(final Session session, final InputStream input, final long framingDeadline) throws IOException {
        final long remaining = Math.min(framingDeadline, session.deadline) - System.nanoTime();
        if (remaining <= 0) throw new SocketTimeoutException("Native framing expired");
        session.client.setSoTimeout((int) Math.max(1, Math.min(Integer.MAX_VALUE,
                TimeUnit.NANOSECONDS.toMillis(remaining))));
        final int value = input.read();
        if (value < 0) throw new EOFException();
        return value;
    }

    private static void reply(final Session session, final int code) throws IOException {
        session.client.getOutputStream().write(new byte[]{5, (byte) code, 0, 1, 127, 0, 0, 1, 0, 0});
    }

    private void relay(final Session session, final NativeRouteUpstream from, final NativeRouteUpstream to) {
        final byte[] buffer = new byte[limits.bufferBytes];
        try {
            while (session.isCurrent()) {
                final int read = from.input().read(buffer);
                if (read < 0) {
                    if (session.isCurrent()) to.finishOutput();
                    return;
                }
                if (!session.isCurrent()) return;
                session.lastActivity = System.nanoTime();
                to.output().write(buffer, 0, read);
                session.lastActivity = System.nanoTime();
            }
        } catch (IOException transportEnd) {
            session.close();
        }
    }

    private boolean generationValid() {
        try { return generationCurrent.getAsBoolean(); }
        catch (RuntimeException unavailable) { return false; }
    }

    private boolean destinationValid() {
        try { return generationValid() && destinationCurrent.getAsBoolean(); }
        catch (RuntimeException unavailable) { return false; }
    }

    private void expire() {
        // close's terminal notification must never run while the broker lock is held.
        if (!generationValid()) {
            close();
            return;
        }
        final Set<Session> expired = new HashSet<>();
        synchronized (lock) {
            for (final var session : sessions) if (!session.current()) expired.add(session);
        }
        for (final var session : expired) session.close();
    }

    private void retire(final Session session) {
        session.close();
        synchronized (lock) { sessions.remove(session); }
    }

    @Override public void close() {
        final Set<Session> retiring;
        synchronized (lock) {
            if (closed) return;
            closed = true;
            retiring = new HashSet<>(sessions);
        }
        // The private-worker terminal callback must never wait behind stream/socket cleanup.
        // Its production callback self-retires this process and never returns.
        if (terminalBeforeCleanup) onClosed.run();
        try { listener.close(); } catch (IOException ignored) { }
        for (final var session : retiring) session.close();
        deadlines.shutdownNow();
        // Interrupt workers without discarding queued work: both executors have no queue.
        workers.shutdownNow();
        pumps.shutdownNow();
        if (!terminalBeforeCleanup) try { onClosed.run(); } catch (RuntimeException ignored) { }
    }

    /** Off-main-thread bounded cleanup receipt. False means an owned worker remains; it must
     * not be treated as permission to spawn a replacement with an unbounded connector.
     */
    public boolean awaitStopped(final long timeoutMs) throws InterruptedException {
        if (timeoutMs < 0) throw new IllegalArgumentException("Nonnegative wait required");
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        final long remaining = deadline - System.nanoTime();
        if (remaining > 0) TimeUnit.NANOSECONDS.timedJoin(acceptor, remaining);
        return !acceptor.isAlive() && await(workers, deadline) && await(pumps, deadline)
                && await(deadlines, deadline) && activeSessions() == 0;
    }

    private static boolean await(final ExecutorService executor, final long deadline)
            throws InterruptedException {
        return executor.awaitTermination(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
    }

    /** Current original I2P relay clocks. No pause, progress, route or cleanup authority. */
    public static final class ConnectionTimers {
        public final int clientPort;
        public final long incarnation, observedAtNanos, idleRemainingNanos, activeRemainingNanos;
        private ConnectionTimers(int clientPort, long incarnation, long at, long idle, long active) {
            this.clientPort = clientPort; this.incarnation = incarnation; observedAtNanos = at;
            idleRemainingNanos = idle; activeRemainingNanos = active;
        }
    }

    /** Read only: the authenticated caller separately owes generation/current Connection binding.
     * Initial lookup uses zero; every later lookup must retain the returned incarnation.
     * No remote supplier, socket I/O or observer callback runs under this lock.
     */
    public ConnectionTimers observeConnection(int clientPort, long expectedIncarnation) {
        if (i2pPolicy == null || clientPort < 1 || clientPort > 65535 || expectedIncarnation < 0) return null;
        synchronized (lock) {
            if (closed) return null;
            for (final var session : sessions) {
                if (session.retired || session.phase != 3 || session.client.getPort() != clientPort) continue;
                if (expectedIncarnation != 0 && expectedIncarnation != session.observedIncarnation) return null;
                if (session.observedIncarnation == 0) {
                    if (nextObservedIncarnation == Long.MAX_VALUE) return null;
                    session.observedIncarnation = ++nextObservedIncarnation;
                }
                final long activity = session.lastActivity;
                final long at = System.nanoTime();
                return new ConnectionTimers(clientPort, session.observedIncarnation, at,
                        Math.max(0, TimeUnit.MILLISECONDS.toNanos(limits.idleMs) - (at - activity)),
                        Math.max(0, session.deadline - at));
            }
            return null;
        }
    }

    /** At most the original sixteen occupied relay sessions; no additional worker or queue. */
    public ConnectionTimers[] observeConnections() {
        synchronized (lock) {
            if (closed || i2pPolicy == null) return new ConnectionTimers[0];
            final var observed = new java.util.ArrayList<ConnectionTimers>(sessions.size());
            for (final var session : sessions) {
                final var value = observeConnection(session.client.getPort(), 0);
                if (value != null) observed.add(value);
            }
            return observed.toArray(new ConnectionTimers[0]);
        }
    }

    // Narrow package-local resource observations for actual wire/retirement regressions.
    int activeSessions() { synchronized (lock) { return sessions.size(); } }
    int workerCount() { return workers.getPoolSize(); }
    int pumpCount() { return pumps.getPoolSize(); }

    private static void closeSocket(final Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }

    private static void abort(final NativeRouteUpstream upstream) {
        if (upstream != null) upstream.abort();
    }

    private final class Session implements StreamOwner {
        final Socket client;
        final long handshakeDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.framingMs);
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.lifetimeMs);
        volatile long lastActivity = System.nanoTime();
        NativeRouteUpstream upstream; // guarded by broker lock; pending or connected
        int phase; // 0=framing/legacy connect, 1=lookup or managed DNS acquisition, 2=I2P connect, 3=relay
        long phaseDeadline;
        boolean retired; // guarded by broker lock
        long observedIncarnation; // broker lock; assigned only by read-only timer lookup
        Session(final Socket client) { this.client = client; }
        boolean current() { // caller holds lock
            final long now = System.nanoTime();
            return !closed && !retired && destinationValid() && now < deadline
                    && (phase == 0 ? now < handshakeDeadline : phase < 3 ? now < phaseDeadline
                    : now - lastActivity < TimeUnit.MILLISECONDS.toNanos(limits.idleMs));
        }
        @Override public boolean isCurrent() { synchronized (lock) { return current(); } }
        @Override public boolean beginConnect() {
            synchronized (lock) {
                if (!current() || upstream == null || phase != 1) return false;
                phase = 2;
                phaseDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.acquisitionMs);
                return true;
            }
        }
        @Override public int remainingAcquisitionMs() throws IOException {
            synchronized (lock) {
                if (!current() || phase < 1 || phase > 2) throw new IOException("Acquisition retired");
                return (int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(
                        Math.min(deadline, phaseDeadline) - System.nanoTime()));
            }
        }
        @Override public boolean own(final NativeRouteUpstream stream) {
            final boolean accepted;
            synchronized (lock) {
                final boolean closedResolverSocket = managedResolution && phase == 1
                        && upstream instanceof NativeRouteUpstream.SocketStream prior && prior.socket.isClosed();
                accepted = stream != null && current() && (upstream == null || upstream == stream || closedResolverSocket);
                if (accepted) upstream = stream;
            }
            if (!accepted) abort(stream);
            return accepted;
        }
        void close() {
            final NativeRouteUpstream owned;
            synchronized (lock) {
                if (retired) return;
                retired = true;
                owned = upstream;
            }
            // I2P reset and socket close must never run under the broker lock.
            closeSocket(client);
            abort(owned);
        }
    }

    private static final class BadFrame extends Exception { }
}
