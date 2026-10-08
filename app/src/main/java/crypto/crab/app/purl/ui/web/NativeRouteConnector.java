package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ViewerDestination;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Raw upstream sockets for the policy broker. No TLS interception, logging or transport fallback. */
public final class NativeRouteConnector {
    private static final int TIMEOUT_MS = 5000;

    public static NativeRouteBroker.Connector direct() { return create(null, TIMEOUT_MS); }

    public static NativeRouteBroker.Connector tor(final InetSocketAddress endpoint) {
        return tor(endpoint, TIMEOUT_MS);
    }

    static NativeRouteBroker.Connector direct(final int timeoutMs) { return create(null, timeoutMs); }

    static NativeRouteBroker.Connector tor(final InetSocketAddress endpoint, final int timeoutMs) {
        if (endpoint == null || endpoint.isUnresolved() || !endpoint.getAddress().isLoopbackAddress()
                || endpoint.getPort() < 1) throw new IllegalArgumentException("Invalid Tor endpoint");
        return create(endpoint, timeoutMs);
    }

    private static NativeRouteBroker.Connector create(final InetSocketAddress endpoint, final int timeoutMs) {
        if (timeoutMs < 1 || timeoutMs > TIMEOUT_MS) throw new IllegalArgumentException("Bounded timeout required");
        return (host, port, owner) -> {
            final var destination = ViewerDestination.classifyHost(host);
            if (owner == null || !destination.permits(endpoint != null) || port < 1 || port > 65535)
                throw new ProtocolException("Destination refused");
            final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            final var socket = new Socket(Proxy.NO_PROXY);
            boolean delivered = false;
            try {
                if (!owner.own(socket)) throw new ProtocolException("Route retired");
                requireCurrent(owner, deadline);
                // Only ordinary Direct names are resolved locally. A stalled resolver retains
                // this registered socket/session slot; after returning it must recheck before dial.
                final var address = endpoint == null
                        ? new InetSocketAddress(destination.host(), port) : endpoint;
                requireCurrent(owner, deadline);
                socket.connect(address, remainingMs(deadline));
                requireCurrent(owner, deadline);
                if (endpoint != null) handshake(socket, destination.host(), port, owner, deadline);
                requireCurrent(owner, deadline);
                socket.setSoTimeout(0);
                delivered = true;
                return socket;
            } finally {
                if (!delivered) socket.close();
            }
        };
    }

    private static void handshake(final Socket socket, final String host, final int port,
                                  final NativeRouteBroker.SocketOwner owner, final long deadline) throws IOException {
        socket.getOutputStream().write(new byte[]{5, 1, 0});
        if (octet(socket, owner, deadline) != 5 || octet(socket, owner, deadline) != 0)
            throw new ProtocolException("Tor SOCKS authentication unavailable");
        requireCurrent(owner, deadline);
        final var name = host.getBytes(StandardCharsets.US_ASCII);
        if (name.length < 1 || name.length > 253) throw new ProtocolException("Destination refused");
        final var request = new byte[name.length + 7];
        request[0] = 5;
        request[1] = 1;
        request[3] = 3; // Name delivered to Tor, without destination resolution by this connector.
        request[4] = (byte) name.length;
        System.arraycopy(name, 0, request, 5, name.length);
        request[request.length - 2] = (byte) (port >>> 8);
        request[request.length - 1] = (byte) port;
        socket.getOutputStream().write(request);
        if (octet(socket, owner, deadline) != 5 || octet(socket, owner, deadline) != 0
                || octet(socket, owner, deadline) != 0) throw new ProtocolException("Tor SOCKS connection unavailable");
        final int type = octet(socket, owner, deadline);
        final int length;
        if (type == 1) length = 4;
        else if (type == 4) length = 16;
        else if (type == 3) {
            length = octet(socket, owner, deadline);
            if (length == 0) throw new ProtocolException("Invalid Tor SOCKS reply");
        } else throw new ProtocolException("Invalid Tor SOCKS reply");
        for (int i = 0; i < length + 2; i++) octet(socket, owner, deadline);
        // The reply bound address is opaque. Never resolve it or select it as a fallback.
    }

    private static int octet(final Socket socket, final NativeRouteBroker.SocketOwner owner,
                             final long deadline) throws IOException {
        requireCurrent(owner, deadline);
        socket.setSoTimeout(remainingMs(deadline));
        final int value = socket.getInputStream().read();
        requireCurrent(owner, deadline);
        if (value < 0) throw new ProtocolException("Truncated Tor SOCKS reply");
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
