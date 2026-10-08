package crypto.crab.app.purl.hiddenroutes;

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
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** P-045 test-only policy boundary. Never resolves or dials a requested destination. */
public final class HiddenRouteBroker implements AutoCloseable {
    public static final int MAX_SESSIONS = 4;
    public static final int MAX_RELAY_BYTES = 256 * 1024;
    public final AtomicInteger connectorCalls = new AtomicInteger();
    public final AtomicInteger denied = new AtomicInteger();
    public final AtomicInteger malformed = new AtomicInteger();
    public final AtomicInteger unsupported = new AtomicInteger();
    public final AtomicInteger timedOut = new AtomicInteger();
    public final AtomicInteger saturated = new AtomicInteger();
    public final AtomicInteger domainRequests = new AtomicInteger();
    public final AtomicInteger ipv4Requests = new AtomicInteger();
    public final AtomicInteger ipv6Requests = new AtomicInteger();
    public final AtomicInteger active = new AtomicInteger();
    public final AtomicInteger highWater = new AtomicInteger();
    public final AtomicInteger byteLimit = new AtomicInteger();
    private final Object lock = new Object();
    private final Set<Session> sessions = new HashSet<>();
    private final ServerSocket listener;
    private final InetSocketAddress fixture;
    private final String allowedHost;
    private final int handshakeMs, lifetimeMs;
    private final ThreadPoolExecutor workers = pool("p045-session");
    private final ThreadPoolExecutor pumps = pool("p045-pump");
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "p045-deadlines"));
    private final Thread acceptor;
    private volatile boolean closed;

    public HiddenRouteBroker(final String allowedHost, final int fixturePort) throws IOException {
        this(allowedHost, fixturePort, 2000, 10000);
    }

    HiddenRouteBroker(final String allowedHost, final int fixturePort,
                      final int handshakeMs, final int lifetimeMs) throws IOException {
        if (allowedHost == null || !allowedHost.matches("[a-z0-9.-]{1,253}")
                || fixturePort < 1 || fixturePort > 65535 || handshakeMs < 1 || lifetimeMs < handshakeMs) {
            throw new IllegalArgumentException("Bounded synthetic hostname/port/deadline required");
        }
        this.allowedHost = allowedHost;
        this.handshakeMs = handshakeMs;
        this.lifetimeMs = lifetimeMs;
        final var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        fixture = new InetSocketAddress(loopback, fixturePort);
        listener = new ServerSocket();
        listener.bind(new InetSocketAddress(loopback, 0), MAX_SESSIONS);
        acceptor = daemon(this::accept, "p045-accept");
        deadlines.scheduleWithFixedDelay(this::expire, 20, 20, TimeUnit.MILLISECONDS);
        acceptor.start();
    }

    public int port() { return listener.getLocalPort(); }

    private static Thread daemon(final Runnable runnable, final String name) {
        final var thread = new Thread(runnable, name);
        thread.setDaemon(true);
        return thread;
    }

    private static ThreadPoolExecutor pool(final String name) {
        return new ThreadPoolExecutor(MAX_SESSIONS, MAX_SESSIONS, 0, TimeUnit.MILLISECONDS,
                new SynchronousQueue<>(), r -> daemon(r, name), new ThreadPoolExecutor.AbortPolicy());
    }

    private void accept() {
        while (!closed) {
            Socket socket = null;
            try {
                socket = listener.accept();
                final Session session;
                synchronized (lock) {
                    if (closed || sessions.size() >= MAX_SESSIONS) {
                        if (!closed) saturated.incrementAndGet();
                        socket.close();
                        continue;
                    }
                    session = new Session(socket);
                    sessions.add(session);
                    final int count = active.incrementAndGet();
                    highWater.accumulateAndGet(count, Math::max);
                }
                try { workers.execute(() -> serve(session)); }
                catch (java.util.concurrent.RejectedExecutionException refusal) { retire(session); }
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
            if (!noAuth) { unsupported.incrementAndGet(); return; }
            if (octet(session, input) != 5) throw new BadFrame();
            final int command = octet(session, input), reserved = octet(session, input), type = octet(session, input);
            if (reserved != 0) throw new BadFrame();
            String host = null;
            if (type == 3) {
                domainRequests.incrementAndGet();
                final int length = octet(session, input);
                if (length == 0 || length > 253) throw new BadFrame();
                final byte[] bytes = new byte[length];
                for (int i = 0; i < length; i++) {
                    final int value = octet(session, input);
                    if (value < 33 || value > 126) throw new BadFrame();
                    bytes[i] = (byte) value;
                }
                host = new String(bytes, StandardCharsets.US_ASCII);
            } else if (type == 1 || type == 4) {
                if (type == 1) ipv4Requests.incrementAndGet(); else ipv6Requests.incrementAndGet();
                for (int i = 0; i < (type == 1 ? 4 : 16); i++) octet(session, input);
            } else { unsupported.incrementAndGet(); reply(session, 8); return; }
            final int port = (octet(session, input) << 8) | octet(session, input);
            if (port == 0) throw new BadFrame();
            if (command != 1) { unsupported.incrementAndGet(); reply(session, 7); return; }
            if (!allowedHost.equals(host) || port != fixture.getPort()) {
                denied.incrementAndGet(); reply(session, 2); return;
            }
            // The generation/admission linearization point precedes the sole connector.
            // Close holds this same lock; numeric loopback connect is bounded to one second.
            synchronized (lock) {
                if (closed || session.retired || System.nanoTime() >= session.deadline) return;
                session.upstream = new Socket();
                connectorCalls.incrementAndGet();
                session.upstream.connect(fixture, 1000);
            }
            reply(session, 0);
            session.handshaking = false;
            session.client.setSoTimeout(lifetimeMs);
            session.upstream.setSoTimeout(lifetimeMs);
            downstream = pumps.submit(() -> relay(session, session.upstream, session.client));
            relay(session, session.client, session.upstream);
        } catch (SocketTimeoutException timeout) {
            timeout(session);
        } catch (EOFException | BadFrame malformedFrame) {
            if (!session.retired && !closed) malformed.incrementAndGet();
        } catch (IOException | java.util.concurrent.RejectedExecutionException transportFailure) {
            // Closure/refusal never retries or starts another worker.
        } finally {
            session.close();
            if (downstream != null) {
                try { downstream.get(1500, TimeUnit.MILLISECONDS); }
                catch (Exception failedPump) { downstream.cancel(true); }
            }
            retire(session);
        }
    }

    private int octet(final Session session, final InputStream input) throws IOException, BadFrame {
        final long remaining = session.handshakeDeadline - System.nanoTime();
        if (remaining <= 0) throw new SocketTimeoutException("Handshake deadline");
        session.client.setSoTimeout((int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining)));
        final int value = input.read();
        if (value < 0) throw new EOFException();
        return value;
    }

    private static void reply(final Session session, final int code) throws IOException {
        session.client.getOutputStream().write(new byte[]{5, (byte) code, 0, 1, 127, 0, 0, 1, 0, 0});
    }

    private void relay(final Session session, final Socket from, final Socket to) {
        final byte[] buffer = new byte[4096];
        try {
            int read;
            while (!closed && !session.retired && (read = from.getInputStream().read(buffer)) != -1) {
                if (session.bytes.addAndGet(read) > MAX_RELAY_BYTES) {
                    if (session.limited.compareAndSet(false, true)) byteLimit.incrementAndGet();
                    break;
                }
                to.getOutputStream().write(buffer, 0, read);
            }
        } catch (SocketTimeoutException expiredRead) { timeout(session); }
        catch (IOException transportEnd) { /* watchdog/cancel/fixture EOF */ }
        finally { session.close(); }
    }

    /** All deadline paths record once before retiring; cancel/EOF wins if already retired. */
    private void timeout(final Session session) {
        synchronized (lock) {
            if (!closed && !session.retired && !session.timeoutRecorded) {
                session.timeoutRecorded = true;
                timedOut.incrementAndGet();
            }
            session.close();
        }
    }

    private void expire() {
        synchronized (lock) {
            final long now = System.nanoTime();
            for (final var session : sessions) {
                final long expires = session.handshaking ? session.handshakeDeadline : session.deadline;
                if (!session.retired && now >= expires) {
                    timeout(session);
                }
            }
        }
    }

    private void retire(final Session session) {
        session.close();
        synchronized (lock) { if (sessions.remove(session)) active.decrementAndGet(); }
    }

    @Override public void close() {
        synchronized (lock) {
            if (closed) return;
            closed = true;
            try { listener.close(); } catch (IOException ignored) { }
            for (final var session : sessions) session.close();
        }
        deadlines.shutdownNow();
        workers.shutdownNow();
        pumps.shutdownNow();
    }

    /** Off-main-thread bounded receipt; a timed-out cleanup must fail its caller's test. */
    public boolean awaitStopped(final long timeoutMs) throws InterruptedException {
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        acceptor.join(Math.max(1, timeoutMs));
        return !acceptor.isAlive() && await(workers, deadline) && await(pumps, deadline)
                && await(deadlines, deadline) && active.get() == 0;
    }

    private static boolean await(final java.util.concurrent.ExecutorService executor, final long deadline)
            throws InterruptedException {
        return executor.awaitTermination(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
    }

    private static void closeSocket(final Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }

    private final class Session {
        final Socket client;
        final long handshakeDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(handshakeMs);
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(lifetimeMs);
        final AtomicInteger bytes = new AtomicInteger();
        final java.util.concurrent.atomic.AtomicBoolean limited = new java.util.concurrent.atomic.AtomicBoolean();
        volatile Socket upstream;
        volatile boolean handshaking = true, retired;
        boolean timeoutRecorded; // guarded by broker lock
        Session(final Socket client) { this.client = client; }
        void close() {
            synchronized (lock) { retired = true; closeSocket(client); closeSocket(upstream); }
        }
    }

    private static final class BadFrame extends Exception { }
}
