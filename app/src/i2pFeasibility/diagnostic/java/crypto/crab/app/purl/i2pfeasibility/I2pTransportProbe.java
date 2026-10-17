package crypto.crab.app.purl.i2pfeasibility;

import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;

import crypto.crab.app.purl.i2p.I2pOwnedSession;
import crypto.crab.app.purl.ui.web.I2pRouteConnector;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteUpstream;

import net.i2p.client.streaming.I2PServerSocket;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.data.Destination;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Additional exact connector check in the existing no-INTERNET local router/Stop cell.
 * It creates no router/native listener and is not a whole broker/native-renderer check.
 */
final class I2pTransportProbe {
    private I2pTransportProbe() { }
    static void run(final I2PSocketManager client, final I2PSocketManager server,
                    final I2PServerSocket listener, final Bundle result) throws Exception {
        run(client, server, listener, result, null);
    }
    static void run(final I2PSocketManager client, final I2PSocketManager server,
                    final I2PServerSocket listener, final Bundle result, final I2pOwnedSession owned) throws Exception {
        final var target = server.getSession().getMyDestination();
        final var expectedClient = client.getSession().getMyDestination();
        final var current = new AtomicBoolean(true);
        final var policy = new I2pRoutePolicy(1, Collections.singletonMap("owned.i2p", target.toBase64()));
        final java.util.function.BooleanSupplier ready =
                () -> current.get() && !client.getSession().isClosed() && !server.getSession().isClosed();
        final var connector = owned == null ? new I2pRouteConnector(policy, client, ready)
                : I2pRouteConnector.forOwnedSession(policy, owned, ready);
        final var request = new byte[]{0, (byte)255, 9, 1};
        final var response = new byte[]{(byte)255, 0, 7};
        final var failure = new AtomicReference<Throwable>();
        final var resetAccepted = new CountDownLatch(1);
        final var cancellationRequested = new AtomicBoolean();
        final var fixture = new Thread(() -> {
            try {
                try (final var incoming = listener.accept()) {
                    identity(incoming, target, expectedClient);
                    incoming.setReadTimeout(2000);
                    require(Arrays.equals(request, read(incoming.getInputStream(), request.length)), "Transport request bytes");
                    require(incoming.getInputStream().read() == -1, "Transport request EOF");
                    incoming.getOutputStream().write(response); incoming.getOutputStream().flush();
                    incoming.getOutputStream().close();
                }
                try (final var incoming = listener.accept()) {
                    identity(incoming, target, expectedClient);
                    incoming.setReadTimeout(2000);
                    final var input = incoming.getInputStream(); resetAccepted.countDown();
                    cancelledRead(input, cancellationRequested);
                }
            } catch (Throwable failed) { diagnostic("fixture", failed); failure.set(failed); }
        }, "p046-transport-fixture");
        final var first = new Owner(current); final var second = new Owner(current);
        Thread reader = null;
        fixture.start();
        try {
            final var stream = connector.connect("owned.i2p", 80, first);
            require(stream == first.pending && stream.isConnected(), "Owned stream missing");
            stream.output().write(request); stream.output().flush(); stream.finishOutput();
            require(Arrays.equals(response, read(stream.input(), response.length)), "Transport response bytes");
            require(stream.input().read() == -1, "Transport response EOF");
            stream.abort();
            result.putBoolean("transportBinaryEof", true);
            final var resetStream = connector.connect("owned.i2p", 80, second);
            require(resetAccepted.await(2, TimeUnit.SECONDS), "Reset peer absent");
            final var entered = new CountDownLatch(1);
            final var resetObserved = new AtomicBoolean();
            reader = new Thread(() -> {
                try {
                    final var input = resetStream.input(); entered.countDown();
                    cancelledRead(input, cancellationRequested); resetObserved.set(true);
                } catch (Throwable failed) { failure.compareAndSet(null, failed); }
            }, "p046-transport-reset-read");
            reader.start(); require(entered.await(1, TimeUnit.SECONDS), "Reset read absent");
            final long blockedDeadline = SystemClock.elapsedRealtime() + 500;
            while (reader.isAlive() && fixture.isAlive() && (!blocked(reader) || !blocked(fixture))
                    && SystemClock.elapsedRealtime() < blockedDeadline) Thread.sleep(5);
            require(blocked(reader) && blocked(fixture) && failure.get() == null,
                    "Cancellation reads not positively blocked");
            require(resetStream == second.pending && resetStream.isConnected() && !resetStream.isClosed(),
                    "Cancellation stream ownership missing");
            current.set(false); cancellationRequested.set(true); second.pending.abort();
            require(second.pending.isClosed() && !second.pending.isConnected(), "Aborted stream usable");
            refused(resetStream::input, "Aborted input acquisition succeeded");
            refused(resetStream::output, "Aborted output acquisition succeeded");
            refused(resetStream::finishOutput, "Aborted output finish succeeded");
            reader.join(1000); require(!reader.isAlive() && resetObserved.get(), "Reset reader did not retire correctly");
            fixture.join(2000); require(!fixture.isAlive(), "Transport fixture survived");
            if (failure.get() != null) throw new AssertionError("Transport fixture failed", failure.get());
            result.putBoolean("transportResetRetired", true);
            result.putBoolean("transportConnectorOwned", true);
        } catch (Exception | Error failed) {
            Log.i(I2pOfflineProbe.TAG, "transport result flags owned="
                    + result.getBoolean("transportConnectorOwned") + " binaryEof="
                    + result.getBoolean("transportBinaryEof") + " resetRetired="
                    + result.getBoolean("transportResetRetired"));
            diagnostic("caller", failed);
            if (failure.get() != null) diagnostic("async", failure.get());
            throw failed;
        } finally {
            current.set(false); first.abort(); second.abort();
            if (reader != null) reader.join(1000);
            // Existing outer listener/manager cleanup and independent private-Stop watchdog own any survivor.
            fixture.join(1000);
            require((reader == null || !reader.isAlive()) && !fixture.isAlive(), "Transport workers survived cleanup");
        }
    }
    private static boolean blocked(final Thread thread) {
        return thread.isAlive() && (thread.getState() == Thread.State.WAITING
                || thread.getState() == Thread.State.TIMED_WAITING);
    }
    private static void cancelledRead(final InputStream input, final AtomicBoolean cancellationRequested) {
        final int value;
        try { value = input.read(); }
        catch (IOException expectedReset) {
            require(!(expectedReset instanceof InterruptedIOException), "Cancellation read timed out or interrupted");
            require(cancellationRequested.get(), "Read failed before cancellation");
            return;
        }
        require(cancellationRequested.get(), "Read completed before cancellation");
        require(value == -1, "Cancellation read returned a byte");
    }
    private interface IoAction { void run() throws IOException; }
    private static void refused(final IoAction action, final String fixed) {
        try { action.run(); }
        catch (IOException expectedRevocation) { return; }
        require(false, fixed);
    }
    private static void identity(final I2PSocket socket, final Destination server, final Destination client) {
        require(server.equals(socket.getThisDestination()) && client.equals(socket.getPeerDestination())
                && socket.getLocalPort() == 80 && socket.getPort() == 0, "Transport fixture identity/port");
    }
    private static byte[] read(final InputStream input, final int length) throws IOException {
        final var bytes = new byte[length]; int offset = 0;
        while (offset < length) {
            final int count = input.read(bytes, offset, length - offset);
            if (count < 0) throw new EOFException(); offset += count;
        }
        return bytes;
    }
    private static void require(final boolean condition, final String fixed) {
        if (!condition) {
            fixedPredicate(fixed);
            throw new IllegalStateException(fixed);
        }
    }
    // All callers supply source-fixed synthetic labels. Never log arbitrary exception messages.
    private static void fixedPredicate(final String fixed) {
        Log.i(I2pOfflineProbe.TAG, "transport failed predicate=" + fixed);
    }
    private static void diagnostic(final String actor, final Throwable failure) {
        Throwable item = failure;
        for (int cause = 0; cause < 2 && item != null; cause++, item = item.getCause()) {
            Log.i(I2pOfflineProbe.TAG, "transport failure actor=" + actor
                    + " cause=" + cause + " type=" + item.getClass().getName());
            final var frames = item.getStackTrace();
            for (int frame = 0; frame < Math.min(6, frames.length); frame++) {
                final var at = frames[frame];
                Log.i(I2pOfflineProbe.TAG, "transport frame actor=" + actor + " cause=" + cause
                        + " frame=" + frame + " at=" + at.getClassName() + "."
                        + at.getMethodName() + ":" + at.getLineNumber());
            }
        }
    }
    private static final class Owner implements NativeRouteBroker.StreamOwner {
        final AtomicBoolean current; final long absolute = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        NativeRouteUpstream pending; int phase;
        Owner(final AtomicBoolean current) { this.current = current; }
        @Override public boolean own(final NativeRouteUpstream stream) {
            final boolean accepted;
            synchronized (this) { accepted = isCurrent() && pending == null; if (accepted) pending = stream; }
            if (!accepted) stream.abort();
            return accepted;
        }
        @Override public boolean isCurrent() { return current.get() && System.nanoTime() < absolute; }
        @Override public synchronized boolean beginConnect() { if (!isCurrent() || phase != 0) return false; phase = 1; return true; }
        @Override public int remainingAcquisitionMs() throws IOException {
            if (!isCurrent()) throw new IOException("Transport fixture retired");
            return (int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(absolute - System.nanoTime()));
        }
        void abort() { if (pending != null) pending.abort(); }
    }
}
