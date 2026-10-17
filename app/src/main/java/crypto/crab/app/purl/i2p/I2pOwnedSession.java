package crypto.crab.app.purl.i2p;

import net.i2p.I2PAppContext;
import net.i2p.I2PException;
import net.i2p.client.I2PSession;
import net.i2p.client.I2PSessionListener;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.client.streaming.I2PSocketManagerFactory;
import net.i2p.client.streaming.I2PSocketOptions;
import net.i2p.client.streaming.IncomingConnectionFilter;
import net.i2p.data.Destination;

import java.io.IOException;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** One internal client, owned until private-process retirement. No router/start/visit authority.
 * The caller must already own an admitted private router generation and its independent watchdog.
 * Session-open is not route readiness: tunnels, transport, ownership and native lease remain external.
 */
public final class I2pOwnedSession {
    public enum Reason { START_FAILED, SESSION_ERROR, SESSION_DISCONNECTED, STOP, LISTENER_FAILURE }
    public interface Retirement {
        /** Must synchronously self-retire the current private process, without IPC/cleanup first.
         * Never return, including when another caller has already requested retirement.
         */
        void retire(Reason reason);
    }
    interface Factory { I2PSocketManager create(Properties options) throws I2PException; }
    private static final int NEW = 0, CONNECTING = 1, OPEN = 2, TERMINAL = 3;
    private static final int GUARD_PROTOCOL = 254;
    private final I2PSocketManager manager;
    private final I2PSession session;
    private final BooleanSupplier generationCurrent;
    private final Retirement retirement;
    private final AtomicInteger state = new AtomicInteger(NEW);

    /** Does not connect. No manager or mutable session reference is returned to the caller. */
    public static I2pOwnedSession create(final Properties options,
                                         final BooleanSupplier generationCurrent,
                                         final Retirement retirement) throws IOException {
        if (!I2PAppContext.getGlobalContext().isRouterContext())
            throw new IOException("An owned internal router context is required");
        return create(options, generationCurrent, retirement, selected ->
                I2PSocketManagerFactory.createDisconnectedManager(null, null, 0, selected,
                        IncomingConnectionFilter.DENY));
    }

    static I2pOwnedSession create(final Properties options, final BooleanSupplier current,
                                  final Retirement retirement, final Factory factory) throws IOException {
        Objects.requireNonNull(current); Objects.requireNonNull(retirement); Objects.requireNonNull(factory);
        if (!current.getAsBoolean()) throw new IOException("Generation retired");
        try { return new I2pOwnedSession(factory.create(fixedOptions(options)), current, retirement); }
        catch (I2PException | RuntimeException failure) {
            retirement.retire(Reason.START_FAILED);
            throw new IllegalStateException("Private-process retirement returned", failure);
        }
    }

    /** Package-only adoption exists for an already-owned diagnostic fixture, never a public manager escape. */
    I2pOwnedSession(final I2PSocketManager manager, final BooleanSupplier current, final Retirement retirement) {
        this.manager = Objects.requireNonNull(manager);
        this.session = Objects.requireNonNull(manager.getSession());
        this.generationCurrent = Objects.requireNonNull(current);
        this.retirement = Objects.requireNonNull(retirement);
        try {
            if (!session.isClosed() || manager.isDestroyed() || !manager.getSubsessions().isEmpty()
                    || manager.getDefaultOptions().getLocalPort() != 0)
                throw new IllegalArgumentException("A new disconnected single client is required");
            // The factory pins streaming at (6,0). This separate mux key preserves its message listener.
            session.addSessionListener(new I2PSessionListener() {
                @Override public void disconnected(I2PSession ignored) { terminate(Reason.SESSION_DISCONNECTED); }
                @Override public void errorOccurred(I2PSession ignored, String message, Throwable cause) {
                    // Router rejection propagates this BEFORE destroySession closes to CLOSED.
                    terminate(Reason.SESSION_ERROR);
                }
                @Override public void messageAvailable(I2PSession ignored, int messageId, long size) {
                    // No application protocol uses this reserved listener key.
                    terminate(Reason.LISTENER_FAILURE);
                }
                @Override public void reportAbuse(I2PSession ignored, int severity) { }
            }, GUARD_PROTOCOL, I2PSession.PORT_ANY);
            manager.addDisconnectListener(() -> terminate(Reason.SESSION_DISCONNECTED));
        } catch (RuntimeException failure) {
            terminate(Reason.LISTENER_FAILURE);
        }
    }

    /** Pin options before manager construction; caller defaults/mutable Properties are not retained. */
    static Properties fixedOptions(final Properties supplied) {
        final var selected = new Properties();
        if (supplied != null) for (final var key : supplied.stringPropertyNames())
            selected.setProperty(key, supplied.getProperty(key));
        selected.setProperty("i2p.streaming.enforceProtocol", "true");
        selected.setProperty("i2p.streaming.connectDelay", "-1");
        selected.setProperty("i2cp.closeOnIdle", "false");
        selected.setProperty("i2cp.reduceOnIdle", "false");
        return selected;
    }

    /** Exactly one startup call, before any destination operation. Never reconnect after failure. */
    public void connectInitial() throws IOException {
        if (!generationCurrent.getAsBoolean()) {
            state.set(TERMINAL);
            throw new IOException("Generation retired before initial connection");
        }
        if (!state.compareAndSet(NEW, CONNECTING)) throw new IOException("Initial client connection refused");
        try { session.connect(); }
        catch (I2PException | RuntimeException failed) { terminate(Reason.START_FAILED); }
        if (!generationCurrent.getAsBoolean()) { terminate(Reason.STOP); }
        if (session.isClosed()) { terminate(Reason.SESSION_DISCONNECTED); }
        if (!state.compareAndSet(CONNECTING, OPEN)) throw new IOException("Client retired during startup");
    }

    /** Admission fact only; never infer tunnel/transport/viewer readiness from this method. */
    public boolean isCurrent() {
        if (state.get() != OPEN) return false;
        if (!generationCurrent.getAsBoolean()) { state.set(TERMINAL); return false; }
        if (session.isClosed() || manager.isDestroyed()) terminate(Reason.SESSION_DISCONNECTED);
        if (!generationCurrent.getAsBoolean()) { state.set(TERMINAL); return false; }
        return state.get() == OPEN;
    }

    public Destination lookup(final String standardB32, final long timeoutMs) throws IOException {
        requireCurrent();
        if (timeoutMs < 1 || timeoutMs > 30000) throw new IOException("Lookup deadline refused");
        final Destination result;
        try { result = session.lookupDest(standardB32, timeoutMs); }
        catch (I2PException failed) { throw new IOException("I2P lookup failed", failed); }
        requireCurrent();
        return result;
    }

    /** Per-connection copy only; there is no session/default-options mutation API. */
    public I2PSocketOptions options() throws IOException {
        requireCurrent();
        final var selected = new Properties(); selected.setProperty("i2p.streaming.connectDelay", "-1");
        return manager.buildOptions(selected);
    }

    public I2PSocket connect(final Destination destination, final I2PSocketOptions options) throws IOException {
        requireCurrent();
        final I2PSocket socket;
        try { socket = manager.connect(destination, options); }
        catch (I2PException failed) { throw new IOException("I2P connection failed", failed); }
        if (!isCurrent()) {
            if (socket != null) try { socket.reset(); } catch (IOException ignored) { }
            throw new IOException("Generation retired during connection");
        }
        return socket;
    }

    /** Public identity copy only, for the owning router's effective-client/tunnel check. */
    Destination ownedDestination() throws IOException {
        requireCurrent();
        try { return new Destination(session.getMyDestination().toBase64()); }
        catch (net.i2p.data.DataFormatException | RuntimeException invalid) {
            throw new IOException("Owned public client identity unavailable", invalid);
        }
    }

    public void stop() { terminate(Reason.STOP); }

    private void requireCurrent() throws IOException {
        if (!isCurrent()) throw new IOException("Client is not current");
    }

    private void terminate(final Reason reason) {
        // No CAS early return: a losing error/disconnect caller must never return to upstream reconnect.
        state.set(TERMINAL);
        retirement.retire(reason);
        throw new IllegalStateException("Private-process retirement returned");
    }
}
