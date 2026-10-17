package crypto.crab.app.purl.i2pfeasibility;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Independent raw stream return counts, never reading the router's counters. */
final class I2pNtcpWireRelay implements AutoCloseable {
    static final int BUFFER = 8192;
    final AtomicLong fromTarget = new AtomicLong(), toTarget = new AtomicLong();
    final AtomicLong targetEof = new AtomicLong(), pumpIoTerminations = new AtomicLong();
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    final ServerSocketChannel listener;
    final Thread acceptor;
    final List<SocketChannel> channels = new ArrayList<>();
    final List<Thread> pumps = new ArrayList<>();
    final List<int[]> targetTuples = new ArrayList<>();
    final int upstreamPort;
    final boolean targetAccepted;
    volatile boolean closed;
    volatile int accepted, maximumTargetWriteBuffer;

    I2pNtcpWireRelay(int upstreamPort, boolean targetAccepted) throws Exception {
        this.upstreamPort = upstreamPort; this.targetAccepted = targetAccepted;
        listener = ServerSocketChannel.open(); listener.bind(new InetSocketAddress(loopback(), 0), 2);
        acceptor = new Thread(this::accept, "p046-owned-wire-relay"); acceptor.start();
    }
    static InetAddress loopback() throws IOException { return InetAddress.getByAddress(new byte[]{127, 0, 0, 1}); }
    int port() throws IOException { return ((InetSocketAddress) listener.getLocalAddress()).getPort(); }
    private void accept() {
        try {
            while (!closed) {
                final var incoming = listener.accept();
                synchronized (channels) { channels.add(incoming); }
                if (++accepted > 4) throw new IOException("Owned relay connection bound");
                final var upstream = SocketChannel.open();
                synchronized (channels) { channels.add(upstream); }
                upstream.connect(new InetSocketAddress(loopback(), upstreamPort));
                final SocketChannel target = targetAccepted ? incoming : upstream;
                final SocketChannel other = targetAccepted ? upstream : incoming;
                synchronized (targetTuples) {
                    targetTuples.add(new int[]{target.socket().getPort(), target.socket().getLocalPort()});
                }
                target.socket().setSendBufferSize(32768);
                maximumTargetWriteBuffer = Math.max(maximumTargetWriteBuffer, target.socket().getSendBufferSize());
                startPump(target, other, true); startPump(other, target, false);
            }
        } catch (Throwable error) { if (!closed) failure.compareAndSet(null, error); }
    }
    private void startPump(SocketChannel source, SocketChannel destination, boolean sourceIsTarget) {
        final var thread = new Thread(() -> {
            try {
                final var buffer = ByteBuffer.allocate(BUFFER);
                while (!closed) {
                    buffer.clear(); final int read = source.read(buffer);
                    if (read < 0) {
                        if (sourceIsTarget) targetEof.incrementAndGet();
                        destination.shutdownOutput(); return;
                    }
                    if (read == 0) throw new IOException("Unexpected zero blocking read");
                    if (sourceIsTarget) fromTarget.addAndGet(read);
                    buffer.flip();
                    while (buffer.hasRemaining()) {
                        int written = destination.write(buffer);
                        if (written <= 0) throw new IOException("Unexpected nonpositive blocking write");
                        if (!sourceIsTarget) toTarget.addAndGet(written);
                    }
                }
            } catch (IOException terminal) {
                // Resets are preserved as observations, never relabelled complete draining/byte equality.
                pumpIoTerminations.incrementAndGet();
            } catch (Throwable error) { if (!closed) failure.compareAndSet(null, error); }
        }, "p046-owned-wire-pump");
        synchronized (pumps) { pumps.add(thread); } thread.start();
    }
    boolean observedTargetTuple(int localPort, int remotePort) {
        synchronized (targetTuples) {
            return targetTuples.stream().anyMatch(tuple -> tuple[0] == localPort && tuple[1] == remotePort);
        }
    }
    long total() { return fromTarget.get() + toTarget.get(); }
    boolean allPumpsStopped() {
        synchronized (pumps) { return !pumps.isEmpty() && pumps.stream().noneMatch(Thread::isAlive); }
    }
    @Override public void close() throws Exception {
        closed = true; listener.close();
        synchronized (channels) { for (SocketChannel channel : channels) channel.close(); }
        acceptor.join(3000); if (acceptor.isAlive()) throw new IOException("Relay acceptor retirement");
        synchronized (pumps) {
            for (Thread thread : pumps) { thread.join(3000); if (thread.isAlive()) throw new IOException("Relay pump retirement"); }
        }
        if (failure.get() != null) throw new IOException("Relay failure", failure.get());
    }
}
