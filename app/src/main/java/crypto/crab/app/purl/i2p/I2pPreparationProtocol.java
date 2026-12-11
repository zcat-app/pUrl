package crypto.crab.app.purl.i2p;

import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Same-incarnation PREPARE/RUN observations; engine-ready never grants a viewer lease/Visit. */
final class I2pPreparationProtocol {
    static final int PREPARE = 1, IDENTITY = 2, ACCEPT = 3, PREPARED = 4, STOP = 5, RUN = 6, STAGE = 7, ENGINE_READY = 8, FIRST_READY = 9;
    static final String WORKER_DESCRIPTOR = "crypto.crab.app.purl.i2p.I2pPreparationWorker";
    static final String PARENT_DESCRIPTOR = "crypto.crab.app.purl.i2p.I2pPreparationParent";
    static final int MAX_PARCEL_BYTES = 65536;
    static final String PROCESS_SUFFIX = ":i2p_prepare";
    static final long STARTUP_MS = 600000, UNCLAIMED_MS = 10000, OBSERVATION_MS = 10000;
    private I2pPreparationProtocol() { }

    static int transactionCode(int command) { return IBinder.FIRST_CALL_TRANSACTION + command; }
    static int commandCode(int transaction) { return transaction - IBinder.FIRST_CALL_TRANSACTION; }

    /** Synchronous two-way call (flags=0) delivers kernel-authenticated Binder.getCallingPid().
     * Only STOP uses FLAG_ONEWAY so a wedged worker cannot block retirement dispatch.
     */
    static void transact(IBinder target, String descriptor, int command, Bundle payload, boolean oneway)
            throws RemoteException {
        if (target == null || descriptor == null || payload == null) throw new RemoteException("Missing Binder endpoint");
        final var request = Parcel.obtain();
        final var reply = oneway ? null : Parcel.obtain();
        try {
            request.writeInterfaceToken(descriptor);
            request.writeBundle(payload);
            if (!target.transact(transactionCode(command), request, reply, oneway ? IBinder.FLAG_ONEWAY : 0))
                throw new RemoteException("Peer Binder refused transaction " + command);
            if (reply != null) reply.readException();
        } finally {
            request.recycle();
            if (reply != null) reply.recycle();
        }
    }

    /** The owner receipt records a duration; Binder carries an absolute elapsedRealtime value.
     * Keep the original receipt rather than using the time of delivery or later readiness.
     */
    static long firstReadyAt(I2pGenerationOwner.FirstReady receipt) throws IOException {
        if (receipt == null || receipt.confirmedStartMs < 0 || receipt.elapsedAtReadinessMs < 0
                || receipt.elapsedAtReadinessMs >= STARTUP_MS)
            throw new IOException("Original first-readiness receipt required");
        try { return Math.addExact(receipt.confirmedStartMs, receipt.elapsedAtReadinessMs); }
        catch (ArithmeticException overflow) { throw new IOException("First-readiness clock overflow", overflow); }
    }

    /** Validate same-boot absolute clock values after caller authentication and one-use checks.
     * An arrival at the existing deadline cannot revive the worker. This never observes a clock
     * itself, resets an origin, or proves readiness/retirement.
     */
    static long firstReadyDeadline(long confirmedStart, long at, long now, long currentDeadline)
            throws IOException {
        if (confirmedStart < 0 || at < confirmedStart || at > now || now >= currentDeadline
                || at - confirmedStart >= STARTUP_MS)
            throw new IOException("First-readiness clock refused");
        try { return Math.min(Math.addExact(confirmedStart, 2400000L), Math.addExact(at, 1800000L)); }
        catch (ArithmeticException overflow) { throw new IOException("Session deadline overflow", overflow); }
    }

    static I2pWireTerminalRecord terminalRecord(String epoch, String nonce, String boot,
            int parentPid, long parentTicks, int workerPid, long workerTicks, int uid,
            long confirmedStart, long namingGeneration) {
        return new I2pWireTerminalRecord(epoch, nonce, boot, parentPid, workerPid, uid,
                parentTicks, workerTicks, confirmedStart, namingGeneration);
    }

    static boolean nonce(String value) { return value != null && value.matches("[a-f0-9]{32}"); }

    static String boot() throws IOException {
        final var value = read("/proc/sys/kernel/random/boot_id", 64).trim();
        if (!value.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))
            throw new IOException("Boot identity unavailable");
        return value;
    }

    /**
     * Diagnostic/test-only cross-process {@code /proc/<pid>/cmdline} reader.
     * Release-unsafe on non-debuggable Android builds ({@code PR_SET_DUMPABLE=0} + {@code hidepid=2});
     * production code authenticates peer roles via {@link I2pPeerProcess}.
     */
    static String processName(int pid) throws IOException {
        if (pid <= 0) throw new IOException("Process identity required");
        final var value = read("/proc/" + pid + "/cmdline", 256);
        final int end = value.indexOf('\0');
        if (end < 1) throw new IOException("Process name unavailable");
        return value.substring(0, end);
    }

    private static String read(String path, int maximum) throws IOException {
        final byte[] bytes = new byte[maximum + 1]; int size = 0;
        try (final var input = new FileInputStream(path)) {
            int count;
            while (size < bytes.length && (count = input.read(bytes, size, bytes.length - size)) != -1) size += count;
        }
        if (size == 0 || size > maximum) throw new IOException("Identity observation bound");
        return new String(bytes, 0, size, StandardCharsets.US_ASCII);
    }
}
