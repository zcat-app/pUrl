package crypto.crab.app.purl.i2p;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Own-UID private-process identity. Inaccessible or reused identity is never retirement proof. */
public final class I2pProcessIdentity {
    private I2pProcessIdentity() { }

    public static final class Snapshot {
        public final int pid, uid;
        public final long startTicks;
        private Snapshot(int pid, int uid, long startTicks) {
            this.pid = pid;
            this.uid = uid;
            this.startTicks = startTicks;
        }
        public boolean same(Snapshot other) {
            return other != null && pid == other.pid && uid == other.uid && startTicks == other.startTicks;
        }
    }

    public static Snapshot read(int pid, int uid) throws Exception {
        if (pid <= 0 || uid < 0) throw new IOException("Invalid process identity");
        String directory = "/proc/" + pid;
        if (Os.stat(directory).st_uid != uid) throw new IOException("Process UID mismatch");
        byte[] bytes = new byte[4097];
        int total = 0;
        try (var input = new FileInputStream(directory + "/stat")) {
            int count;
            while (total < bytes.length && (count = input.read(bytes, total, bytes.length - total)) != -1) {
                total += count;
            }
        }
        if (total == 0 || total > 4096) throw new IOException("Process observation bound");
        Snapshot value = parseStat(new String(bytes, 0, total, StandardCharsets.US_ASCII), pid, uid);
        if (Os.stat(directory).st_uid != uid) throw new IOException("Process UID changed");
        return value;
    }

    /** Reconstitutes bounded retained fields only; never establishes life or retirement. */
    public static Snapshot retained(int pid, int uid, long ticks) throws IOException {
        if (pid <= 0 || uid < 10000 || ticks <= 0) throw new IOException("Invalid retained process identity");
        return new Snapshot(pid, uid, ticks);
    }

    /** The validated kernel identity scopes retained process start ticks. */
    public static String bootId() throws IOException { return I2pPreparationProtocol.boot(); }

    /** Handles spaces/parentheses in comm; field22 is starttime, never a substring PID match. */
    public static Snapshot parseStat(String text, int pid, int uid) throws IOException {
        if (pid <= 0 || uid < 0 || text == null || text.length() > 4096)
            throw new IOException("Invalid process record");
        int firstSpace = text.indexOf(' '), endComm = text.lastIndexOf(')');
        if (firstSpace <= 0 || firstSpace + 1 >= text.length() || text.charAt(firstSpace + 1) != '('
                || endComm < firstSpace + 2 || endComm + 2 >= text.length()
                || text.charAt(endComm + 1) != ' ') throw new IOException("Invalid process fields");
        try {
            if (Integer.parseInt(text.substring(0, firstSpace)) != pid)
                throw new IOException("Process PID mismatch");
            String[] fields = text.substring(endComm + 2).trim().split("\\s+");
            if (fields.length < 20 || fields[0].length() != 1) throw new IOException("Incomplete process fields");
            long start = Long.parseLong(fields[19]);
            if (start <= 0) throw new IOException("Invalid start identity");
            return new Snapshot(pid, uid, start);
        } catch (NumberFormatException invalid) {
            throw new IOException("Invalid numeric process identity");
        }
    }

    /** Only a fresh kernel ESRCH is absence; a disappearing proc read requires another probe. */
    public static boolean retired(Snapshot admitted) throws Exception {
        if (admitted == null) throw new IOException("Missing admitted identity");
        if (kernelAbsent(admitted.pid)) return true;
        final Snapshot observed;
        try {
            observed = read(admitted.pid, admitted.uid);
        } catch (Exception observation) {
            if (!procDisappearance(observation)) throw observation;
            return kernelAbsent(admitted.pid);
        }
        if (!admitted.same(observed))
            throw new IOException("PID identity changed before retirement proof");
        return false;
    }

    /** Cold writer recovery only, after the independent no-delegation/confinement gate.
     * Unlike active Stop's retired(), a positively read newer/different incarnation is useful:
     * it excludes the old incarnation without treating the new process as owned or killing it.
     */
    static I2pWriterRecovery.KernelProcess observeForWriterRecovery(Snapshot admitted) throws Exception {
        if (admitted == null) throw new IOException("Missing recorded writer identity");
        if (kernelAbsent(admitted.pid)) return I2pWriterRecovery.KernelProcess.absent();
        final Snapshot observed;
        try {
            final int observedUid = Os.stat("/proc/" + admitted.pid).st_uid;
            observed = read(admitted.pid, observedUid);
        } catch (Exception observation) {
            if (!procDisappearance(observation)) throw observation;
            if (kernelAbsent(admitted.pid)) return I2pWriterRecovery.KernelProcess.absent();
            throw new IOException("Recovery process changed during read", observation);
        }
        return I2pWriterRecovery.KernelProcess.present(observed.pid, observed.uid, observed.startTicks);
    }

    /** Signal zero only observes; never sends a terminating signal to a remembered PID. */
    private static boolean kernelAbsent(int pid) throws ErrnoException {
        try {
            Os.kill(pid, 0);
            return false;
        } catch (ErrnoException observation) {
            if (observation.errno == OsConstants.ESRCH) return true;
            throw observation; // EPERM/other errors are not evidence of death.
        }
    }

    /** FileInputStream exposes the actual syscall errno as an immediate IOException cause. */
    private static boolean procDisappearance(Exception observation) {
        final Throwable cause = observation instanceof ErrnoException ? observation
                : observation instanceof IOException ? observation.getCause() : null;
        if (!(cause instanceof ErrnoException) || observation.getSuppressed().length != 0
                || cause.getSuppressed().length != 0) return false;
        final int errno = ((ErrnoException) cause).errno;
        return errno == OsConstants.ENOENT || errno == OsConstants.ESRCH;
    }
}
