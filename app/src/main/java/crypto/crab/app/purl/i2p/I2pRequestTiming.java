package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.Arrays;
import okhttp3.Call;
import okhttp3.Connection;
import okhttp3.EventListener;

/** Actual published-client events plus read-only worker clocks; never transport or pause authority. */
public final class I2pRequestTiming {
    interface Source {
        boolean current();
        InetSocketAddress endpoint() throws IOException;
        I2pConnectionTimes times();
        long nowMs();
        long sessionRemainingMs();
    }
    public enum Kind { NOT_CONNECTED, CONNECTION, RELEASED, UNAVAILABLE, FAILED }
    public static final class Snapshot {
        public final Kind kind;
        public final long sessionMs, idleMs, activeMs, incarnation;
        private Snapshot(Kind kind, long session, long idle, long active, long incarnation) {
            this.kind = kind; sessionMs = session; idleMs = idle; activeMs = active; this.incarnation = incarnation;
        }
    }
    private static final class Binding {
        final Connection connection;
        final long acquiredAtMs;
        long incarnation;
        Binding(Connection connection, long at) { this.connection = connection; acquiredAtMs = at; }
    }
    private final Object lock = new Object(), owner;
    private final Source source;
    private Call call;
    private Binding binding;
    private boolean released, failed, ended, invalid, closed;

    I2pRequestTiming(Object owner, Source source) {
        this.owner = java.util.Objects.requireNonNull(owner); this.source = java.util.Objects.requireNonNull(source);
    }

    EventListener listenerFor(Object expectedOwner, Call original) {
        java.util.Objects.requireNonNull(original);
        synchronized (lock) {
            if (owner != expectedOwner || call != null || closed)
                throw new IllegalStateException("Timing observation belongs to one original route/Call");
            call = original;
        }
        return new EventListener() {
            @Override public void connectionAcquired(Call actual, Connection connection) {
                final long at = source.nowMs();
                synchronized (lock) {
                    if (closed) return;
                    if (actual != call || binding != null || connection == null || failed || ended) { invalid = true; return; }
                    binding = new Binding(connection, at); released = false;
                }
            }
            @Override public void connectionReleased(Call actual, Connection connection) {
                synchronized (lock) {
                    if (closed || failed) return;
                    if (actual != call || binding == null || binding.connection != connection) { invalid = true; return; }
                    binding = null; released = true;
                }
            }
            @Override public void callFailed(Call actual, IOException failure) {
                synchronized (lock) { if (!closed && actual == call) { failed = true; binding = null; } }
            }
            @Override public void callEnd(Call actual) {
                synchronized (lock) {
                    if (closed) return;
                    if (actual != call || binding != null) invalid = true;
                    ended = true;
                }
            }
        };
    }

    /** Nonblocking local reads only. The UI must not turn an elapsed countdown into a decision. */
    public Snapshot snapshot() {
        long session = 0;
        try {
            if (!source.current()) return unavailable(0);
            session = source.sessionRemainingMs();
            if (session < 0) return unavailable(0);
            final Binding selected;
            final long expectedIncarnation;
            synchronized (lock) {
                if (closed || invalid) return unavailable(session);
                if (failed) return new Snapshot(Kind.FAILED, session, 0, 0, 0);
                selected = binding;
                if (selected == null) return new Snapshot(released ? Kind.RELEASED : Kind.NOT_CONNECTED, session, 0, 0, 0);
                expectedIncarnation = selected.incarnation;
            }
            final var proxy = selected.connection.route().proxy();
            final var endpoint = source.endpoint();
            final var socket = selected.connection.socket();
            if (proxy.type() != Proxy.Type.SOCKS || !endpoint.equals(proxy.address()) || socket.isClosed() || !socket.isConnected()
                    || !Arrays.equals(new byte[]{127,0,0,1}, socket.getLocalAddress().getAddress())) return unavailable(session);
            final int port = socket.getLocalPort();
            final var table = source.times();
            final var remaining = table == null || expectedIncarnation == 0 && !table.observedAfter(selected.acquiredAtMs)
                    ? null : table.find(port, expectedIncarnation, source.nowMs());
            if (remaining == null || socket.isClosed() || !source.current()) return unavailable(session);
            synchronized (lock) {
                if (closed || invalid || failed || selected != binding
                        || (selected.incarnation != 0 && selected.incarnation != remaining.incarnation)) return unavailable(session);
                if (selected.incarnation == 0) selected.incarnation = remaining.incarnation;
                return new Snapshot(Kind.CONNECTION, session, remaining.idleMs, remaining.activeMs, remaining.incarnation);
            }
        } catch (IOException | RuntimeException unavailable) { return unavailable(session); }
    }

    /** Drops observation references only. Original request owners separately owe actual disposal. */
    public void close() { synchronized (lock) { closed = true; call = null; binding = null; } }
    private static Snapshot unavailable(long session) { return new Snapshot(Kind.UNAVAILABLE, session, 0, 0, 0); }
}
