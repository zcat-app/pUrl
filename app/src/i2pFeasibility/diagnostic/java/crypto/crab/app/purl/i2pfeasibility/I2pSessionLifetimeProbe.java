package crypto.crab.app.purl.i2pfeasibility;

import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import crypto.crab.app.purl.i2p.I2pOwnedSession;
import crypto.crab.app.purl.i2p.I2pSessionProbeAccess;

import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.data.Destination;
import net.i2p.router.RouterContext;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** One selected router-rejection race in the existing private local cell. No extra router/client.
 * A pre-mapped fixed diagnostic receipt survives process death without Binder/file I/O in the callback.
 * It is not authoritative persistent app state and is removed only after identity-specific retirement.
 */
final class I2pSessionLifetimeProbe {
    static final String RECEIPT = "lifetime-receipt.bin";
    static final int MAGIC = 0x4932504c, BYTES = 64;
    final I2pOwnedSession session;
    private final MappedByteBuffer evidence;

    I2pSessionLifetimeProbe(final File root, final I2PSocketManager manager) throws IOException {
        final var path = new File(root, RECEIPT);
        setup("receipt-canonical");
        final boolean literal = path.getAbsoluteFile().equals(path.getCanonicalFile());
        Log.i(I2pOfflineProbe.TAG, "lifetime setup receiptLiteral=" + literal);
        if (!literal) throw new IOException("Fresh lifetime receipt required");
        setup("receipt-create");
        if (!path.createNewFile()) throw new IOException("Fresh lifetime receipt required");
        setup("receipt-open");
        try (final var file = new RandomAccessFile(path, "rw")) {
            setup("receipt-length");
            file.setLength(BYTES);
            setup("receipt-map");
            evidence = file.getChannel().map(FileChannel.MapMode.READ_WRITE, 0, BYTES);
            setup("receipt-close");
        }
        setup("manager-adopt");
        session = I2pSessionProbeAccess.adopt(manager, () -> true, reason -> {
            try {
                evidence.putInt(4, reason.ordinal() + 1);
                evidence.putLong(16, SystemClock.elapsedRealtime());
                evidence.putInt(0, MAGIC);
            } finally {
                // No log, IPC, file flush, upstream destructor or callback to a service lock.
                Process.killProcess(Process.myPid());
            }
            throw new AssertionError("Self-retirement returned");
        });
        setup("ready");
    }

    private static void setup(final String fixedStage) {
        Log.i(I2pOfflineProbe.TAG, "lifetime setup stage=" + fixedStage);
    }

    /** Called on the authenticated parent Stop command, after successful real streaming evidence. */
    void rejectRouterDuringConnect(final RouterContext owner, final Destination target) {
        final var entered = new CountDownLatch(1);
        final var returned = new AtomicReference<Throwable>();
        final var connector = new Thread(() -> {
            try {
                final var options = session.options();
                options.setPort(80); options.setLocalPort(0);
                options.setConnectTimeout(5000); options.setReadTimeout(5000); options.setWriteTimeout(5000);
                entered.countDown();
                final var socket = session.connect(target, options);
                try { if (socket != null) socket.reset(); }
                finally { returned.set(new AssertionError("Connect unexpectedly completed before rejection")); }
            } catch (Throwable failed) { returned.set(failed); }
        }, "p046-lifetime-concurrent-connect");
        connector.start();
        try {
            if (!entered.await(1, TimeUnit.SECONDS)) throw new IOException("Concurrent connect absent");
            final long deadline = SystemClock.elapsedRealtime() + 1000;
            boolean actualConnect = false;
            do {
                if (returned.get() != null || !connector.isAlive()) throw new IOException("Concurrent connect ended early");
                if (connector.getState() == Thread.State.WAITING || connector.getState() == Thread.State.TIMED_WAITING) {
                    for (final var frame : connector.getStackTrace()) {
                        if (frame.getClassName().equals("net.i2p.client.streaming.impl.I2PSocketManagerFull")
                                && frame.getMethodName().equals("connect")) { actualConnect = true; break; }
                    }
                }
                if (!actualConnect) Thread.sleep(5);
            } while (!actualConnect && SystemClock.elapsedRealtime() < deadline);
            if (!actualConnect) throw new IOException("Actual upstream connect not positively blocked");
            evidence.putInt(8, 1);
            evidence.putLong(24, SystemClock.elapsedRealtime());
            // Supported real router API sends DisconnectMessage; it is not a synthetic listener callback.
            evidence.putInt(12, 1);
            owner.clientManager().shutdown();
            // Shutdown returning is not success. Only the guard marker and physical retirement pass.
            final long retireDeadline = SystemClock.elapsedRealtime() + 1000;
            while (SystemClock.elapsedRealtime() < retireDeadline) Thread.sleep(5);
        } catch (Throwable failure) {
            // A watchdog/abort kill with absent SESSION_ERROR marker is a failed cell, never success.
            evidence.putInt(32, 1);
        }
        Process.killProcess(Process.myPid());
        throw new AssertionError("Failure retirement returned");
    }
}
