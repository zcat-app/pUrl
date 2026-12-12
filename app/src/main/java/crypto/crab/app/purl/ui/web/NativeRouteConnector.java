package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ViewerDestination;
import crypto.crab.app.purl.utils.NymDestinationPolicy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.SocketFactory;

/** Raw upstream sockets for the policy broker. No TLS interception, logging or transport fallback. */
public final class NativeRouteConnector {
    private static final int TIMEOUT_MS = 5000;

    public static NativeRouteBroker.Connector direct() { return create(null, TIMEOUT_MS, false); }

    public static NativeRouteBroker.Connector tor(final InetSocketAddress endpoint) {
        return tor(endpoint, TIMEOUT_MS);
    }

    static NativeRouteBroker.Connector direct(final int timeoutMs) { return create(null, timeoutMs, false); }

    static NativeRouteBroker.Connector tor(final InetSocketAddress endpoint, final int timeoutMs) {
        if (endpoint == null || endpoint.isUnresolved() || !endpoint.getAddress().isLoopbackAddress()
                || endpoint.getPort() < 1) throw new IllegalArgumentException("Invalid Tor endpoint");
        return create(endpoint, timeoutMs, false);
    }

    /** Caller must prove listener/requester authority, then fence every step with SocketOwner. */
    public static NativeRouteBroker.Connector nym(final InetSocketAddress endpoint) {
        return create(NativeRouteRuntime.numericLoopback(endpoint), TIMEOUT_MS, true);
    }

    @FunctionalInterface
    public interface NymResolver {
        /** Authenticate the configured resolver over these sockets and check every DNS reply. */
        ResolvedAddresses resolve(String canonicalHost, ResolverSocket resolverSocket,
                                  long deadlineNanos) throws IOException;
    }

    /** Reports the lookup phase only. Never copy a name, URL or exception into a UI event. */
    public static NymResolver observeLookups(NymResolver resolver, BooleanSupplier current, Runnable failed) {
        return (name, socket, deadline) -> {
            try {
                var result = resolver.resolve(name, socket, deadline);
                if (result == null || !name.equals(result.canonicalHost))
                    throw new ProtocolException("DNS name mismatch");
                return result;
            } catch (IOException | RuntimeException error) {
                if (current.getAsBoolean()) failed.run();
                throw error;
            }
        };
    }

    /** The resolver can only open an owned socket to its numeric bootstrap through the SDK. */
    public abstract static class ResolverSocket extends SocketFactory {
        private final InetSocketAddress bootstrap;

        private ResolverSocket(InetSocketAddress bootstrap) { this.bootstrap = bootstrap; }

        public final InetAddress bootstrapAddress() { return bootstrap.getAddress(); }

        @Override public abstract Socket createSocket() throws IOException;

        /** Use during the resolver call on its broker thread. Close before the next acquisition. */
        public final Socket connect() throws IOException {
            final var socket = createSocket();
            try {
                socket.connect(bootstrap);
                return socket;
            } catch (IOException | RuntimeException failure) {
                try { socket.close(); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
                throw failure;
            }
        }

        @Override public final Socket createSocket(String host, int port) throws IOException {
            throw new ProtocolException("Resolver must use its owned numeric socket");
        }

        @Override public final Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
            throw new ProtocolException("Resolver must use its owned numeric socket");
        }

        @Override public final Socket createSocket(InetAddress host, int port) throws IOException {
            throw new ProtocolException("Resolver must use its owned numeric socket");
        }

        @Override public final Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
            throw new ProtocolException("Resolver must use its owned numeric socket");
        }
    }

    /** One authenticated answer set, bound to the name and its earliest expiry. */
    public static final class ResolvedAddresses {
        private final String canonicalHost;
        private final byte[] address;
        private final long expiryNanos;

        public ResolvedAddresses(String canonicalHost, List<byte[]> candidates,
                                 long expiryNanos) throws ProtocolException {
            if (canonicalHost == null || candidates == null) {
                throw new ProtocolException("Nym answer unavailable");
            }
            byte[] selected = null;
            for (var candidate : candidates) {
                final byte[] snapshot = candidate == null ? null : candidate.clone();
                if (!NymDestinationPolicy.permitsPublicAddress(snapshot)) {
                    throw new ProtocolException("Nym address refused");
                }
                if (selected == null) selected = snapshot;
            }
            if (selected == null) throw new ProtocolException("Nym answer contained no addresses");
            this.canonicalHost = canonicalHost;
            this.address = selected;
            this.expiryNanos = expiryNanos;
        }
    }

    static NativeRouteBroker.Connector nymManaged(final InetSocketAddress endpoint, final byte[] bootstrap,
                                                  final NymResolver resolver, final int timeoutMs) {
        final var loopback = NativeRouteRuntime.numericLoopback(endpoint);
        if (bootstrap == null || resolver == null || timeoutMs < 1) {
            throw new IllegalArgumentException("Nym resolver unavailable");
        }
        final byte[] bootstrapAddress = bootstrap.clone();
        if (!NymDestinationPolicy.permitsPublicAddress(bootstrapAddress)) {
            throw new IllegalArgumentException("Nym resolver address refused");
        }
        return (host, port, owner) -> {
            if (owner == null || !NymDestinationPolicy.permitsHost(host, port)) {
                throw new ProtocolException("Destination refused");
            }
            final var canonicalHost = ViewerDestination.classifyHost(host).host();
            final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            requireCurrent(owner, deadline);
            final var resolverThread = new AtomicReference<>(Thread.currentThread());
            final var resolverOwner = new NativeRouteBroker.SocketOwner() {
                @Override public boolean own(Socket socket) { return owner.own(socket); }
                @Override public boolean isCurrent() {
                    return Thread.currentThread() == resolverThread.get() && owner.isCurrent();
                }
            };
            final ResolvedAddresses resolved;
            try {
                final var bootstrapEndpoint = new InetSocketAddress(InetAddress.getByAddress(bootstrapAddress), 443);
                resolved = resolver.resolve(canonicalHost, new ResolverSocket(bootstrapEndpoint) {
                    @Override public Socket createSocket() throws IOException {
                        requireCurrent(resolverOwner, deadline);
                        final var socket = new Socket(Proxy.NO_PROXY) {
                            @Override public void connect(SocketAddress address, int timeout) throws IOException {
                                if (!bootstrapEndpoint.equals(address)) {
                                    throw new ProtocolException("Unexpected resolver endpoint");
                                }
                                requireCurrent(resolverOwner, deadline);
                                final int readTimeout = getSoTimeout();
                                final int remaining = remainingMs(deadline);
                                final int connectTimeout = timeout == 0 ? remaining : Math.min(timeout, remaining);
                                super.connect(loopback, connectTimeout);
                                handshake(this, numericRequest(bootstrapAddress, 443), resolverOwner, deadline);
                                requireCurrent(resolverOwner, deadline);
                                setSoTimeout(readTimeout);
                            }
                        };
                        if (!resolverOwner.own(socket)) throw new ProtocolException("Route retired");
                        return socket;
                    }
                }, deadline);
            } finally {
                resolverThread.set(null);
            }
            if (resolved == null || !canonicalHost.equals(resolved.canonicalHost)) {
                throw new ProtocolException("Nym answer name did not match");
            }
            final long now = System.nanoTime();
            final long dialDeadline = resolved.expiryNanos - now < deadline - now ? resolved.expiryNanos : deadline;
            return openSocks(loopback, numericRequest(resolved.address, port), owner, dialDeadline);
        };
    }

    /** Each socket is registered before connect. The factory binds it to one numeric target. */
    @FunctionalInterface
    interface DirectSockets {
        Socket create(InetSocketAddress target, NativeRouteBroker.SocketOwner owner, long deadline) throws IOException;
    }

    static NativeRouteBroker.Connector directManaged(byte[] bootstrap, NymResolver resolver, DirectSockets sockets,
                                                      int timeoutMs) throws IOException {
        if (!NymDestinationPolicy.permitsPublicAddress(bootstrap) || resolver == null || timeoutMs < 1)
            throw new ProtocolException("Direct resolver unavailable");
        var numeric = new InetSocketAddress(InetAddress.getByAddress(bootstrap), 443);
        return (host, port, owner) -> {
            var destination = ViewerDestination.classifyHost(host);
            if (!destination.permits(false) || port < 1 || port > 65535)
                throw new ProtocolException("Direct destination refused");
            var canonical = destination.host();
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            requireCurrent(owner, deadline);
            // An admitted literal is a destination, never a public DNS question.
            var literal = org.xbill.DNS.Address.toByteArray(canonical,
                    canonical.contains(":") ? org.xbill.DNS.Address.IPv6 : org.xbill.DNS.Address.IPv4);
            final byte[] address;
            if (literal != null) {
                address = literal;
            } else {
                if (!crypto.crab.app.purl.nym.WebDnsNames.permits(canonical))
                    throw new ProtocolException("Public DNS name refused");
                final long acquisition = deadline;
                var resolved = resolver.resolve(canonical, new ResolverSocket(numeric) {
                    @Override public Socket createSocket() throws IOException {
                        requireCurrent(owner, acquisition);
                        var socket = sockets.create(numeric, owner, acquisition);
                        if (!owner.own(socket)) throw new IOException("Direct resolver retired");
                        return socket;
                    }
                }, acquisition);
                if (resolved == null || !canonical.equals(resolved.canonicalHost))
                    throw new ProtocolException("Direct DNS name mismatch");
                deadline = Math.min(deadline, resolved.expiryNanos);
                address = resolved.address;
            }
            requireCurrent(owner, deadline);
            var target = new InetSocketAddress(InetAddress.getByAddress(address), port);
            var socket = sockets.create(target, owner, deadline);
            try {
                if (!owner.own(socket)) throw new IOException("Direct destination retired");
                requireCurrent(owner, deadline);
                socket.connect(target, remainingMs(deadline));
                requireCurrent(owner, deadline);
                return socket;
            } catch (IOException | RuntimeException error) {
                socket.close();
                throw error;
            }
        };
    }

    private static NativeRouteBroker.Connector create(final InetSocketAddress endpoint,
                                                       final int timeoutMs, final boolean nym) {
        if (timeoutMs < 1 || timeoutMs > TIMEOUT_MS) throw new IllegalArgumentException("Bounded timeout required");
        return (host, port, owner) -> {
            final var destination = ViewerDestination.classifyHost(host);
            if (owner == null || (nym ? !NymDestinationPolicy.permitsHost(host, port)
                    : !destination.permits(endpoint != null)) || port < 1 || port > 65535)
                throw new ProtocolException("Destination refused");
            final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            if (endpoint != null) return openSocks(endpoint, nameRequest(destination.host(), port), owner, deadline);
            final var socket = new Socket(Proxy.NO_PROXY);
            boolean delivered = false;
            try {
                if (!owner.own(socket)) throw new ProtocolException("Route retired");
                requireCurrent(owner, deadline);
                // Only ordinary Direct names are resolved locally. A stalled resolver retains
                // this registered socket/session slot; after returning it must recheck before dial.
                final var address = new InetSocketAddress(destination.host(), port);
                requireCurrent(owner, deadline);
                socket.connect(address, remainingMs(deadline));
                requireCurrent(owner, deadline);
                socket.setSoTimeout(0);
                delivered = true;
                return socket;
            } finally {
                if (!delivered) socket.close();
            }
        };
    }

    private static Socket openSocks(final InetSocketAddress endpoint, final byte[] request,
                                    final NativeRouteBroker.SocketOwner owner, final long deadline) throws IOException {
        requireCurrent(owner, deadline);
        final var socket = new Socket(Proxy.NO_PROXY);
        boolean delivered = false;
        try {
            if (!owner.own(socket)) throw new ProtocolException("Route retired");
            requireCurrent(owner, deadline);
            socket.connect(endpoint, remainingMs(deadline));
            handshake(socket, request, owner, deadline);
            requireCurrent(owner, deadline);
            socket.setSoTimeout(0);
            delivered = true;
            return socket;
        } finally {
            if (!delivered) socket.close();
        }
    }

    private static byte[] nameRequest(final String host, final int port) throws ProtocolException {
        final var name = host.getBytes(StandardCharsets.US_ASCII);
        if (name.length < 1 || name.length > 253) throw new ProtocolException("Destination refused");
        final var request = connectRequest(3, name.length + 1, port);
        request[4] = (byte) name.length;
        System.arraycopy(name, 0, request, 5, name.length);
        return request;
    }

    private static byte[] numericRequest(final byte[] address, final int port) {
        final var request = connectRequest(address.length == 4 ? 1 : 4, address.length, port);
        System.arraycopy(address, 0, request, 4, address.length);
        return request;
    }

    private static byte[] connectRequest(final int type, final int addressLength, final int port) {
        final var request = new byte[addressLength + 6];
        request[0] = 5;
        request[1] = 1;
        request[3] = (byte) type;
        request[request.length - 2] = (byte) (port >>> 8);
        request[request.length - 1] = (byte) port;
        return request;
    }

    private static void handshake(final Socket socket, final byte[] request,
                                  final NativeRouteBroker.SocketOwner owner, final long deadline) throws IOException {
        requireCurrent(owner, deadline);
        socket.getOutputStream().write(new byte[]{5, 1, 0});
        if (octet(socket, owner, deadline) != 5 || octet(socket, owner, deadline) != 0)
            throw new ProtocolException("SOCKS authentication unavailable");
        requireCurrent(owner, deadline);
        socket.getOutputStream().write(request);
        if (octet(socket, owner, deadline) != 5 || octet(socket, owner, deadline) != 0
                || octet(socket, owner, deadline) != 0) throw new ProtocolException("SOCKS connection unavailable");
        final int type = octet(socket, owner, deadline);
        final int length;
        if (type == 1) length = 4;
        else if (type == 4) length = 16;
        else if (type == 3) {
            length = octet(socket, owner, deadline);
            if (length == 0) throw new ProtocolException("Invalid SOCKS reply");
        } else throw new ProtocolException("Invalid SOCKS reply");
        for (int i = 0; i < length + 2; i++) octet(socket, owner, deadline);
        // The reply bound address is opaque. Never resolve it or select it as a fallback.
    }

    private static int octet(final Socket socket, final NativeRouteBroker.SocketOwner owner,
                             final long deadline) throws IOException {
        requireCurrent(owner, deadline);
        socket.setSoTimeout(remainingMs(deadline));
        final int value = socket.getInputStream().read();
        requireCurrent(owner, deadline);
        if (value < 0) throw new ProtocolException("Truncated SOCKS reply");
        return value;
    }

    private static void requireCurrent(final NativeRouteBroker.SocketOwner owner, final long deadline) throws IOException {
        if (!owner.isCurrent()) throw new ProtocolException("Route retired");
        remainingMs(deadline);
    }

    private static int remainingMs(final long deadline) throws SocketTimeoutException {
        final long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new SocketTimeoutException("Native connection deadline");
        return (int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining));
    }

    private NativeRouteConnector() { }
}
