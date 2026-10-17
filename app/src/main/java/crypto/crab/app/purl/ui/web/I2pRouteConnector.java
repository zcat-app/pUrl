package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.i2p.I2pOwnedSession;

import net.i2p.I2PException;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.client.streaming.I2PSocketOptions;
import net.i2p.data.Destination;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;
import java.util.function.BooleanSupplier;

/** Supported internal streaming API, fixed naming/router generation; no fallback or TLS substitution. */
public final class I2pRouteConnector implements NativeRouteBroker.StreamConnector {
    /** Fixed SOCKS status only; caller messages/identities never become protocol output. */
    static final class AcquisitionFailure extends IOException {
        final int replyCode;
        private AcquisitionFailure(int replyCode, IOException cause) {
            super("I2P acquisition refused", cause); this.replyCode = replyCode;
        }
    }
    interface Backend {
        Destination lookup(String standardB32, long timeoutMs) throws IOException;
        I2PSocketOptions options() throws IOException;
        I2PSocket connect(Destination destination, I2PSocketOptions options) throws IOException;
        boolean current();
    }
    private final I2pRoutePolicy policy;
    private final Backend backend;

    /** Unowned-manager adapter retained for existing diagnostic callers; production uses I2pOwnedSession.
     * readyCurrent must capture the actual ready router/client and exact naming generation.
     * It must not infer readiness from an open socket, listener, broker or renderer lease.
     */
    public I2pRouteConnector(final I2pRoutePolicy policy, final I2PSocketManager manager,
                             final BooleanSupplier readyCurrent) {
        this(policy, live(manager, readyCurrent));
    }

    /** Production private-generation session; the exact readiness supplier remains independently required. */
    public static I2pRouteConnector forOwnedSession(final I2pRoutePolicy policy, final I2pOwnedSession session,
                                                    final BooleanSupplier readyCurrent) {
        return new I2pRouteConnector(policy, guarded(session, readyCurrent));
    }

    private static Backend guarded(final I2pOwnedSession session, final BooleanSupplier readyCurrent) {
        if (session == null || readyCurrent == null) throw new IllegalArgumentException("Owned client required");
        return new Backend() {
            @Override public Destination lookup(String host, long timeout) throws IOException {
                return session.lookup(host, timeout);
            }
            @Override public I2PSocketOptions options() throws IOException { return session.options(); }
            @Override public I2PSocket connect(Destination destination, I2PSocketOptions options) throws IOException {
                return session.connect(destination, options);
            }
            @Override public boolean current() { return readyCurrent.getAsBoolean() && session.isCurrent(); }
        };
    }

    I2pRouteConnector(final I2pRoutePolicy policy, final Backend backend) {
        if (policy == null || backend == null) throw new IllegalArgumentException("Fixed route required");
        this.policy = policy;
        this.backend = backend;
    }

    private static Backend live(final I2PSocketManager manager, final BooleanSupplier readyCurrent) {
        if (manager == null || readyCurrent == null) throw new IllegalArgumentException("Ready client required");
        return new Backend() {
            @Override public Destination lookup(final String host, final long timeout) throws IOException {
                try { return manager.getSession().lookupDest(host, timeout); }
                catch (I2PException failure) { throw new IOException("I2P lookup failed", failure); }
            }
            @Override public I2PSocketOptions options() {
                final var properties = new Properties();
                // Per-connection options; prevent inherited asynchronous connectDelay.
                properties.setProperty("i2p.streaming.connectDelay", "-1");
                return manager.buildOptions(properties);
            }
            @Override public I2PSocket connect(final Destination destination, final I2PSocketOptions options)
                    throws IOException {
                try { return manager.connect(destination, options); }
                catch (I2PException failure) { throw new IOException("I2P connect failed", failure); }
            }
            @Override public boolean current() {
                return readyCurrent.getAsBoolean() && !manager.getSession().isClosed();
            }
        };
    }

    @Override public NativeRouteUpstream connect(final String host, final int port,
                                                 final NativeRouteBroker.StreamOwner owner) throws IOException {
        // Local refusal precedes registration, lookup, option creation and connect.
        if (owner == null || !crypto.crab.app.purl.i2p.I2pBrowsingCapabilities.supportsPort(port)
                || policy.admit(host, port) == null) throw new IOException("Destination refused");
        final var pending = new Pending();
        boolean delivered = false;
        try {
            if (!owner.own(pending)) throw new IOException("Route retired");
            requireCurrent(owner);
            final var hash = I2pRoutePolicy.standardHash(host);
            final Destination destination;
            try { destination = hash == null ? policy.mapped(host) : backend.lookup(host, owner.remainingAcquisitionMs()); }
            catch (IOException failure) { throw new AcquisitionFailure(4, failure); }
            requireCurrent(owner);
            if (destination == null) {
                throw new AcquisitionFailure(4, null);
            }
            try {
                if (hash != null) I2pRoutePolicy.requireHash(destination, hash);
                else I2pRoutePolicy.requireSupported(destination);
            } catch (IOException failure) { throw new AcquisitionFailure(2, failure); }
            if (!owner.beginConnect()) throw new IOException("Route retired");
            final var options = backend.options();
            options.setPort(port);
            options.setLocalPort(0);
            options.setConnectTimeout(owner.remainingAcquisitionMs());
            // The broker owns aggregate idle expiration. Initial output timeout also bounds half-close.
            options.setReadTimeout(-1);
            options.setWriteTimeout(30000);
            options.setMaxBufferSize(16 * 1024);
            requireCurrent(owner);
            final I2PSocket socket;
            try { socket = backend.connect(destination, options); }
            catch (IOException failure) {
                throw new AcquisitionFailure(failure instanceof java.net.SocketTimeoutException ? 6 : 5, failure);
            }
            // Bind first so any validation failure owns/resets the returned socket too.
            if (!pending.bind(socket)) throw new IOException("Route retired");
            requireCurrent(owner);
            if (socket == null || socket.isClosed() || socket.getPort() != port) {
                throw new AcquisitionFailure(5, null);
            }
            try { I2pRoutePolicy.requireHash(socket.getPeerDestination(), destination.calculateHash().getData()); }
            catch (IOException failure) { throw new AcquisitionFailure(2, failure); }
            owner.remainingAcquisitionMs();
            delivered = true;
            return pending;
        } finally {
            if (!delivered) pending.abort();
        }
    }

    private void requireCurrent(final NativeRouteBroker.StreamOwner owner) throws IOException {
        final boolean current;
        try { current = owner.isCurrent() && backend.current(); }
        catch (RuntimeException unavailable) { throw new IOException("Route retired", unavailable); }
        if (!current) throw new IOException("Route retired");
    }

    /** Pending ownership exists before lookup. No I2P operation holds this object's lock. */
    private static final class Pending implements NativeRouteUpstream {
        private I2PSocket socket;
        private boolean revoked;
        boolean bind(final I2PSocket returned) {
            final boolean accepted;
            synchronized (this) {
                accepted = !revoked && socket == null && returned != null;
                if (accepted) socket = returned;
            }
            if (!accepted) reset(returned);
            return accepted;
        }
        private synchronized I2PSocket connected() throws IOException {
            if (revoked || socket == null) throw new IOException("Stream retired");
            return socket;
        }
        @Override public InputStream input() throws IOException { return connected().getInputStream(); }
        @Override public OutputStream output() throws IOException { return connected().getOutputStream(); }
        @Override public void finishOutput() throws IOException { connected().getOutputStream().close(); }
        @Override public void abort() {
            final I2PSocket owned;
            synchronized (this) {
                if (revoked) return;
                revoked = true;
                owned = socket;
            }
            reset(owned);
        }
        @Override public synchronized boolean isConnected() { return !revoked && socket != null; }
        @Override public boolean isClosed() {
            final I2PSocket observed;
            synchronized (this) { if (revoked) return true; observed = socket; }
            return observed != null && observed.isClosed();
        }
        private static void reset(final I2PSocket socket) {
            if (socket != null) try { socket.reset(); } catch (IOException ignored) { }
        }
    }
}
