package crypto.crab.app.purl.i2p;

import android.content.Context;
import android.os.Process;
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

    /** Reads only this process's own /proc/self/stat (safe on non-debuggable release builds). */
    public static Snapshot readSelf() throws Exception {
        final int pid = Process.myPid(), uid = Process.myUid();
        if (pid <= 0 || uid < 0) throw new IOException("Invalid process identity");
        final byte[] bytes = new byte[4097];
        int total = 0;
        try (var input = new FileInputStream("/proc/self/stat")) {
            int count;
            while (total < bytes.length && (count = input.read(bytes, total, bytes.length - total)) != -1) {
                total += count;
            }
        }
        if (total == 0 || total > 4096) throw new IOException("Process observation bound");
        return parseStat(new String(bytes, 0, total, StandardCharsets.US_ASCII), pid, uid);
    }

    /**
     * Diagnostic/test-only cross-process {@code /proc/<pid>/stat} reader.
     * Release-unsafe for other PIDs on non-debuggable Android builds ({@code PR_SET_DUMPABLE=0}
     * + {@code hidepid=2}); production code must use {@link #readSelf()} and AMS/Binder checks.
     */
    public static Snapshot read(int pid, int uid) throws Exception {
        if (pid <= 0 || uid < 0) throw new IOException("Invalid process identity");
        if (pid == Process.myPid() && uid == Process.myUid()) return readSelf();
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

    /** Only a fresh kernel ESRCH is absence without cross-process /proc reads. */
    public static boolean retired(Snapshot admitted) throws Exception {
        if (admitted == null) throw new IOException("Missing admitted identity");
        if (admitted.pid == Process.myPid()) throw new IOException("Current process cannot be retired");
        return kernelAbsent(admitted.pid);
    }

    /** Release-safe retirement check paired with Binder obituary: ESRCH (absent), EPERM (foreign UID),
     * or same-UID PID positively confirmed by AMS to belong to a non-worker role.
     * AMS absence never overrides a live kernel {@code kill(pid, 0) == 0}; if AMS omits the PID,
     * re-verify with the kernel directly.
     */
    static boolean retired(Context context, String selfProcessName, String workerProcessName,
                           Snapshot admitted) throws Exception {
        if (admitted == null) throw new IOException("Missing admitted identity");
        if (admitted.pid == Process.myPid()) return !admitted.same(readSelf());
        final int probe = probePid(admitted.pid);
        if (probe == PID_ABSENT || probe == PID_FOREIGN_UID) return true;
        final var role = I2pPeerProcess.classifyPid(context, selfProcessName, admitted.pid, workerProcessName);
        if (role == I2pPeerProcess.PidRole.OTHER_ROLE) return true;
        if (role == I2pPeerProcess.PidRole.ABSENT) return probePid(admitted.pid) != PID_SAME_UID;
        return false;
    }

    /** Cold writer recovery only, after the independent no-delegation/confinement gate.
     * Release-safe: never reads cross-process /proc/<other_pid>.
     */
    static I2pWriterRecovery.KernelProcess observeForWriterRecovery(Context context, String selfProcessName,
            String workerProcessName, Snapshot admitted) throws Exception {
        if (admitted == null) throw new IOException("Missing recorded writer identity");
        if (admitted.pid == Process.myPid()) {
            final var self = readSelf();
            return I2pWriterRecovery.KernelProcess.present(self.pid, self.uid, self.startTicks);
        }
        final int probe = probePid(admitted.pid);
        if (probe == PID_ABSENT) return I2pWriterRecovery.KernelProcess.absent();
        if (probe == PID_FOREIGN_UID) return I2pWriterRecovery.KernelProcess.foreign(admitted.pid);
        final var role = I2pPeerProcess.classifyPid(context, selfProcessName, admitted.pid, workerProcessName);
        if (role == I2pPeerProcess.PidRole.OTHER_ROLE) return I2pWriterRecovery.KernelProcess.foreign(admitted.pid);
        throw new IOException("Previous writer PID occupied or unverified");
    }

    private static final int PID_SAME_UID = 0, PID_ABSENT = 1, PID_FOREIGN_UID = 2;

    /** Signal zero only observes; never sends a terminating signal to a remembered PID. */
    private static int probePid(int pid) throws ErrnoException {
        try {
            Os.kill(pid, 0);
            return PID_SAME_UID;
        } catch (ErrnoException observation) {
            if (observation.errno == OsConstants.ESRCH) return PID_ABSENT;
            if (observation.errno == OsConstants.EPERM) return PID_FOREIGN_UID;
            throw observation;
        }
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
}
