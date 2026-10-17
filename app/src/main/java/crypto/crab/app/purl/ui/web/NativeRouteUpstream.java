package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/** Owned pending acquisition or connected duplex stream. No Socket emulation or TLS policy. */
public interface NativeRouteUpstream {
    InputStream input() throws IOException;
    OutputStream output() throws IOException;
    void finishOutput() throws IOException;
    /** Revoke pending work and wake blocked I/O. Late sockets must be aborted on bind. */
    void abort();
    boolean isConnected();
    boolean isClosed();

    final class SocketStream implements NativeRouteUpstream {
        final Socket socket;
        SocketStream(final Socket socket) { this.socket = socket; }
        @Override public InputStream input() throws IOException { return socket.getInputStream(); }
        @Override public OutputStream output() throws IOException { return socket.getOutputStream(); }
        @Override public void finishOutput() throws IOException { socket.shutdownOutput(); }
        @Override public void abort() { try { socket.close(); } catch (IOException ignored) { } }
        @Override public boolean isConnected() { return socket.isConnected(); }
        @Override public boolean isClosed() { return socket.isClosed(); }
    }
}
