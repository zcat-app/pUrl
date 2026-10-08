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
public final class NativeRouteBroker implements AutoCloseable {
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

    static final class Limits {
        final int sessions, framingMs, idleMs, bufferBytes;
        final long lifetimeMs;
        Limits(final int sessions, final int framingMs, final int idleMs,
               final long lifetimeMs, final int bufferBytes) {
            if (sessions < 1 || sessions > 16 || framingMs < 1 || framingMs > 5000 || idleMs < 1 || idleMs > 60000
                    || lifetimeMs < 1 || lifetimeMs > TimeUnit.MINUTES.toMillis(15)
                    || bufferBytes < 1 || bufferBytes > 16 * 1024) {
                throw new IllegalArgumentException("Positive bounded broker limits required");
            }
            this.sessions = sessions;
            this.framingMs = framingMs;
            this.idleMs = idleMs;
            this.lifetimeMs = lifetimeMs;
            this.bufferBytes = bufferBytes;
        }
    }

    private final Object lock = new Object();
    private final Set<Session> sessions = new HashSet<>();
    private final boolean tor;
    private final BooleanSupplier generationCurrent;
    private final Connector connector;
    private final Limits limits;
    private final ServerSocket listener;
    private final ThreadPoolExecutor workers, pumps;
    private final ScheduledExecutorService deadlines;
    private final Thread acceptor;
    private volatile boolean closed;

    public NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                             final Connector connector) throws IOException {
        this(tor, generationCurrent, connector,
                new Limits(16, 5000, 60000, TimeUnit.MINUTES.toMillis(15), 16 * 1024));
    }

    NativeRouteBroker(final boolean tor, final BooleanSupplier generationCurrent,
                      final Connector connector, final Limits limits) throws IOException {
        if (generationCurrent == null || connector == null || limits == null) {
            throw new IllegalArgumentException("Fixed policy, generation and connector required");
        }
        this.tor = tor;
        this.generationCurrent = generationCurrent;
        this.connector = connector;
        this.limits = limits;
        listener = new ServerSocket();
        try {
            // Construct the numeric address locally; no loopback hostname lookup.
            listener.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0),
                    limits.sessions);
        } catch (IOException failure) {
            try { listener.close(); } catch (IOException ignored) { }
            throw failure;
        }
        workers = pool("purl-native-session", limits.sessions);
        pumps = pool("purl-native-pump", limits.sessions);
        deadlines = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "purl-native-deadline"));
        acceptor = daemon(this::accept, "purl-native-accept");
        // Only one periodic task is scheduled; there is no per-session deadline task queue.
        deadlines.scheduleWithFixedDelay(this::expire, 20, 20, TimeUnit.MILLISECONDS);
        acceptor.start();
    }

    public int port() { return listener.getLocalPort(); }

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
                    if (closed || sessions.size() >= limits.sessions || !generationValid()) {
                        closeSocket(socket);
                        continue;
                    }
                    session = new Session(socket);
                    sessions.add(session);
                }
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
            if (!destination.permits(tor)) { reply(session, 2); return; }
            // Admission is linearized under the lock. Network work never holds that lock.
            synchronized (lock) {
                if (!session.current()) return;
            }
            final var upstream = connector.connect(destination.host(), port, session);
            synchronized (lock) {
                if (upstream == null || upstream != session.upstream || !session.current()
                        || !upstream.isConnected() || upstream.isClosed()) {
                    closeSocket(upstream);
                    return;
                }
                // Both known sockets remain owned until BOTH pump tasks finish.
                session.handshaking = false;
                session.lastActivity = System.nanoTime();
            }
            // Watchdog owns idle/absolute expiration; per-direction read timeouts would
            // wrongly kill a half-closed upload while its response direction stays active.
            session.client.setSoTimeout(0);
            upstream.setSoTimeout(0);
            reply(session, 0);
            downstream = pumps.submit(() -> relay(session, upstream, session.client));
            relay(session, session.client, upstream);
            // EOF only half-closes the destination. Let its remaining response finish.
            downstream.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | BadFrame | java.util.concurrent.ExecutionException
                 | RuntimeException failure) {
            // Refusal/cancellation/transport failure never retries or chooses another route.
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

    private int octet(final Session session, final InputStream input) throws IOException {
        final long remaining = Math.min(session.handshakeDeadline, session.deadline) - System.nanoTime();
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

    private void relay(final Session session, final Socket from, final Socket to) {
        final byte[] buffer = new byte[limits.bufferBytes];
        try {
            while (session.isCurrent()) {
                final int read = from.getInputStream().read(buffer);
                if (read < 0) {
                    if (session.isCurrent()) to.shutdownOutput();
                    return;
                }
                if (!session.isCurrent()) return;
                session.lastActivity = System.nanoTime();
                to.getOutputStream().write(buffer, 0, read);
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

    private void expire() {
        synchronized (lock) {
            if (!generationValid()) {
                close();
                return;
            }
            for (final var session : sessions) {
                if (!session.current()) session.close();
            }
        }
    }

    private void retire(final Session session) {
        session.close();
        synchronized (lock) { sessions.remove(session); }
    }

    @Override public void close() {
        synchronized (lock) {
            if (closed) return;
            closed = true;
            try { listener.close(); } catch (IOException ignored) { }
            for (final var session : sessions) session.close();
        }
        deadlines.shutdownNow();
        // Interrupt workers without discarding queued work: both executors have no queue.
        workers.shutdownNow();
        pumps.shutdownNow();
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

    // Narrow package-local resource observations for actual wire/retirement regressions.
    int activeSessions() { synchronized (lock) { return sessions.size(); } }
    int workerCount() { return workers.getPoolSize(); }
    int pumpCount() { return pumps.getPoolSize(); }

    private static void closeSocket(final Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }

    private final class Session implements SocketOwner {
        final Socket client;
        final long handshakeDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.framingMs);
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.lifetimeMs);
        volatile long lastActivity = System.nanoTime();
        Socket upstream; // guarded by broker lock until handed to relay tasks
        boolean handshaking = true, retired; // guarded by broker lock
        Session(final Socket client) { this.client = client; }
        boolean current() { // caller holds lock
            final long now = System.nanoTime();
            return !closed && !retired && generationValid() && now < deadline
                    && (handshaking ? now < handshakeDeadline
                    : now - lastActivity < TimeUnit.MILLISECONDS.toNanos(limits.idleMs));
        }
        @Override public boolean isCurrent() { synchronized (lock) { return current(); } }
        @Override public boolean own(final Socket socket) {
            synchronized (lock) {
                if (socket == null) return false;
                if (!current() || (upstream != null && upstream != socket)) {
                    closeSocket(socket);
                    return false;
                }
                upstream = socket;
                return true;
            }
        }
        void close() {
            synchronized (lock) {
                retired = true;
                closeSocket(client);
                closeSocket(upstream);
            }
        }
    }

    private static final class BadFrame extends Exception { }
}
