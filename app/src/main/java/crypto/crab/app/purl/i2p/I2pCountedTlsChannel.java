package crypto.crab.app.purl.i2p;

import net.i2p.router.transport.ntcp.WireBudget;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLException;

import okhttp3.ConnectionSpec;

/** Stock provider TLS over one counted channel. No crypto implementation or independent timer. */
final class I2pCountedTlsChannel extends InputStream {
    static final int BUFFER_BYTES = 65536;
    /** The private generation must register this window with its independent retirement watchdog
     * BEFORE returning it. A caller-side clock/check is not a production implementation. */
    interface FetchOwner { FetchWindow beginFetch() throws IOException; }
    interface FetchWindow {
        void check() throws IOException;
        /** Positive remainder of the original 30s fetch window, also capped by generation expiry. */
        long remainingMs() throws IOException;
        /** Only after the actual channel and selector are proved closed. */
        void closeAfterChannelClosure() throws IOException;
    }
    interface Resolver { InetAddress[] resolve(String host) throws IOException; }
    private final FetchWindow window;
    private final WireBudget.Lease lease;
    private SocketChannel channel;
    private Selector selector;
    private SelectionKey key;
    private SSLEngine engine;
    private ByteBuffer encryptedIn, encryptedOut, plainIn;
    private boolean inboundClosed, closed, bound, closeComplete;
    private static final ByteBuffer EMPTY = ByteBuffer.allocate(0).asReadOnlyBuffer();

    private I2pCountedTlsChannel(FetchWindow window, WireBudget.Lease lease) {
        this.window = window; this.lease = lease;
    }
    static I2pCountedTlsChannel open(WireBudget budget, FetchOwner owner, String host, int port)
            throws IOException {
        return open(budget, owner, host, port, null, InetAddress::getAllByName);
    }
    /** Fixture-only trust/resolution seam, inaccessible outside the production package. */
    static I2pCountedTlsChannel open(WireBudget budget, FetchOwner owner, String host, int port,
                                    SSLContext fixtureContext, Resolver resolver) throws IOException {
        if (budget == null || owner == null || host == null || resolver == null || port < 1 || port > 65535)
            throw new IOException("tls-configuration");
        final var window = owner.beginFetch();
        if (window == null) throw new IOException("tls-fetch-window-missing");
        I2pCountedTlsChannel result = null;
        Throwable primary = null;
        try {
            window.check();
            // Pending provider/DNS acquisition retains the sole reseed slot.
            result = new I2pCountedTlsChannel(window, budget.reserveReseed());
            SSLContext context = fixtureContext;
            if (context == null) {
                context = SSLContext.getInstance("TLS"); context.init(null, null, null);
            }
            window.check();
            result.engine = context.createSSLEngine(host, port);
            result.engine.setUseClientMode(true);
            final var parameters = result.engine.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setServerNames(List.of(new SNIHostName(host)));
            result.engine.setSSLParameters(parameters);
            result.applyModernPolicy(); result.checkSessionBounds();
            result.encryptedIn = ByteBuffer.allocate(BUFFER_BYTES);
            result.encryptedOut = ByteBuffer.allocate(BUFFER_BYTES);
            result.plainIn = ByteBuffer.allocate(BUFFER_BYTES); result.plainIn.flip();
            window.check();
            final var addresses = resolver.resolve(host); window.check();
            if (addresses == null || addresses.length == 0 || addresses[0] == null)
                throw new IOException("tls-address-unavailable");
            // No fallback/racing/retry. A failed selected address fails this attempt.
            result.lease.requireOpen();
            result.channel = SocketChannel.open(); result.lease.bind(result.channel); result.bound = true;
            result.channel.configureBlocking(false);
            result.selector = Selector.open(); result.key = result.channel.register(result.selector, 0);
            if (!result.channel.connect(new InetSocketAddress(addresses[0], port)))
                while (!result.channel.finishConnect()) result.waitReady(SelectionKey.OP_CONNECT);
            window.check(); result.engine.beginHandshake(); result.handshake();
            if (result.plainIn.hasRemaining()) throw new IOException("tls-unsolicited-application-data");
            return result;
        } catch (GeneralSecurityException unavailable) {
            primary = unavailable; throw new IOException("tls-platform-unavailable", unavailable);
        } catch (IOException | RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            if (primary != null) {
                try {
                    if (result == null) window.closeAfterChannelClosure(); else result.close();
                } catch (IOException | RuntimeException | Error cleanup) { primary.addSuppressed(cleanup); }
            }
        }
    }
    private void applyModernPolicy() throws IOException {
        final var modern = ConnectionSpec.MODERN_TLS;
        final var protocols = new ArrayList<String>();
        for (final var enabled : engine.getEnabledProtocols())
            for (final var allowed : modern.tlsVersions())
                if (enabled.equals(allowed.javaName())) { protocols.add(enabled); break; }
        final var suites = new ArrayList<String>();
        for (final var enabled : engine.getEnabledCipherSuites())
            for (final var allowed : modern.cipherSuites())
                if (suiteName(enabled).equals(suiteName(allowed.javaName()))) { suites.add(enabled); break; }
        if (protocols.isEmpty() || suites.isEmpty()) throw new IOException("tls-modern-policy-unavailable");
        engine.setEnabledProtocols(protocols.toArray(new String[0]));
        engine.setEnabledCipherSuites(suites.toArray(new String[0]));
    }
    private static String suiteName(String value) {
        return value.startsWith("SSL_") ? "TLS_" + value.substring(4) : value;
    }
    private void checkSessionBounds() throws IOException {
        final var session = engine.getSession();
        if (session.getPacketBufferSize() < 1 || session.getPacketBufferSize() > BUFFER_BYTES
                || session.getApplicationBufferSize() < 1 || session.getApplicationBufferSize() > BUFFER_BYTES)
            throw new IOException("tls-provider-buffer-bound");
    }
    private void check() throws IOException {
        if (closed) throw new IOException("tls-channel-closed");
        window.check(); lease.requireOpen();
    }
    private void waitReady(int operation) throws IOException {
        check(); key.interestOps(operation);
        while (true) {
            long remaining = window.remainingMs();
            if (remaining < 1 || remaining > I2pReseedBootstrap.FETCH_MS) throw new IOException("tls-fetch-deadline");
            int count = selector.select(remaining); check();
            selector.selectedKeys().clear();
            if (count > 0) return;
        }
    }
    private void drainEncrypted() throws IOException {
        encryptedOut.flip();
        while (encryptedOut.hasRemaining()) {
            check(); if (lease.write(encryptedOut) == 0) waitReady(SelectionKey.OP_WRITE);
        }
    }
    private void receiveEncrypted() throws IOException {
        if (!encryptedIn.hasRemaining()) throw new IOException("tls-packet-buffer-bound");
        while (true) {
            check(); int count = lease.read(encryptedIn);
            if (count > 0) return;
            if (count == 0) { waitReady(SelectionKey.OP_READ); continue; }
            // A raw EOF without the provider observing close_notify is not authenticated TLS EOF.
            engine.closeInbound(); inboundClosed = true;
            return;
        }
    }
    private SSLEngineResult unwrap() throws IOException {
        if (plainIn.hasRemaining()) throw new IOException("tls-unconsumed-application-buffer");
        check(); plainIn.clear(); encryptedIn.flip();
        final SSLEngineResult result;
        try { result = engine.unwrap(encryptedIn, plainIn); }
        finally { encryptedIn.compact(); plainIn.flip(); }
        checkSessionBounds();
        if (result.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW)
            throw new IOException("tls-application-buffer-bound");
        if (result.getStatus() == SSLEngineResult.Status.CLOSED) inboundClosed = true;
        return result;
    }
    private SSLEngineResult wrap(ByteBuffer input) throws IOException {
        check(); encryptedOut.clear();
        final var result = engine.wrap(input, encryptedOut); checkSessionBounds();
        if (result.getStatus() != SSLEngineResult.Status.OK)
            throw new SSLException("tls-wrap-" + result.getStatus());
        drainEncrypted(); return result;
    }
    private void handshake() throws IOException {
        while (true) {
            check();
            final var status = engine.getHandshakeStatus();
            switch (status) {
                case NOT_HANDSHAKING, FINISHED -> { return; }
                case NEED_TASK -> {
                    boolean ran = false;
                    for (Runnable task; (task = engine.getDelegatedTask()) != null;) {
                        check(); ran = true; task.run(); check();
                    }
                    if (!ran) throw new IOException("tls-missing-delegated-task");
                }
                case NEED_WRAP -> {
                    final var result = wrap(EMPTY.duplicate());
                    if (result.bytesProduced() == 0 && engine.getHandshakeStatus() == status)
                        throw new IOException("tls-wrap-no-progress");
                }
                case NEED_UNWRAP -> {
                    if (plainIn.hasRemaining()) throw new IOException("tls-handshake-application-surplus");
                    final var result = unwrap();
                    if (inboundClosed) throw new SSLException("tls-closed-during-handshake");
                    if (result.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW) receiveEncrypted();
                    else if (result.bytesConsumed() == 0 && result.bytesProduced() == 0
                            && engine.getHandshakeStatus() == status) throw new IOException("tls-unwrap-no-progress");
                }
                // No API29-only methods or provider-specific engine extension on API26.
                default -> throw new IOException("tls-unsupported-handshake-state");
            }
        }
    }
    void writeRequest(byte[] bytes) throws IOException {
        final var request = ByteBuffer.wrap(bytes);
        while (request.hasRemaining()) {
            handshake();
            final var result = wrap(request);
            if (result.bytesConsumed() == 0 && result.bytesProduced() == 0
                    && engine.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING)
                throw new IOException("tls-request-no-progress");
        }
        handshake();
    }
    @Override public int read() throws IOException {
        byte[] one = new byte[1]; return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
    }
    @Override public int read(byte[] bytes, int offset, int length) throws IOException {
        java.util.Objects.checkFromIndexSize(offset, length, bytes.length);
        if (length == 0) return 0;
        check();
        while (!plainIn.hasRemaining()) {
            if (inboundClosed) return -1;
            handshake();
            if (plainIn.hasRemaining()) break;
            final var result = unwrap();
            if (result.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW) receiveEncrypted();
            else if (!inboundClosed && result.bytesConsumed() == 0 && result.bytesProduced() == 0)
                receiveEncrypted();
        }
        int count = Math.min(length, plainIn.remaining()); plainIn.get(bytes, offset, count); return count;
    }
    /** No graceful TLS I/O on cancellation: actual close is the ownership barrier. */
    @Override public void close() throws IOException {
        if (closed) { if (!closeComplete) throw new IOException("tls-close-unproved"); return; }
        closed = true;
        // Any unproved close holds the budget occupied and invokes its nonreturning terminal owner.
        if (!bound && channel != null) {
            channel.close(); if (channel.isOpen()) throw new IOException("tls-unbound-channel-close-unproved");
        }
        lease.closeChannel();
        if (selector != null) { selector.close(); if (selector.isOpen()) throw new IOException("tls-selector-close-unproved"); }
        lease.cleanupComplete(); window.closeAfterChannelClosure(); closeComplete = true;
    }
}
