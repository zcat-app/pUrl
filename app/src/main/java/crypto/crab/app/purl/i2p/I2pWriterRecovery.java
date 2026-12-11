package crypto.crab.app.purl.i2p;

import java.io.IOException;

/** Cold saved-state policy only. It does not report active Stop, Binder death or native clearing. */
final class I2pWriterRecovery {
    enum Boundary { CONFINED_SAME_BOOT_KERNEL_RETIREMENT, CHANGED_KERNEL_BOOT }
    interface Observations {
        void requireConfinement() throws IOException;
        String boot() throws IOException;
        KernelProcess kernel(I2pWriterRecord record) throws IOException;
    }
    /** Absent means an actual ESRCH observation; present carries a positively read incarnation;
     * foreign carries a positively observed non-writer occupant of the same numeric PID.
     */
    static final class KernelProcess {
        final int pid, uid;
        final long ticks;
        final boolean foreign;
        private KernelProcess(int pid, int uid, long ticks, boolean foreign) {
            this.pid = pid; this.uid = uid; this.ticks = ticks; this.foreign = foreign;
        }
        static KernelProcess absent() { return new KernelProcess(0, 0, 0, false); }
        static KernelProcess present(int pid, int uid, long ticks) throws IOException {
            if (pid <= 0 || uid < 0 || ticks <= 0) throw new IOException("Recovery process observation malformed");
            return new KernelProcess(pid, uid, ticks, false);
        }
        static KernelProcess foreign(int pid) throws IOException {
            if (pid <= 0) throw new IOException("Recovery foreign PID malformed");
            return new KernelProcess(pid, -1, 0, true);
        }
    }
    private I2pWriterRecovery() { }

    /** Android constructs the real observer privately; test observers exercise decisions, not proof. */
    static Boundary require(I2pWriterRecord record, int currentUid, int rootUid,
                            long rootDevice, long rootInode, Observations observations) throws IOException {
        if (observations == null) throw new IOException("Writer recovery observations unavailable");
        observations.requireConfinement(); // A record's policy label cannot satisfy this gate.
        if (record == null || currentUid < 10000 || record.uid != currentUid || rootUid != currentUid
                || record.device != rootDevice || record.inode != rootInode)
            throw new IOException("Writer recovery provenance/root mismatch");
        final String before = observations.boot(); requireBoot(before);
        final Boundary boundary;
        if (record.boot.equals(before)) {
            final var observed = observations.kernel(record);
            if (observed == null || (observed.pid != 0 && observed.pid != record.pid))
                throw new IOException("Recovery original PID observation unavailable");
            if (!observed.foreign && observed.pid != 0 && observed.uid == record.uid && observed.ticks == record.ticks)
                throw new IOException("Previous writer remains live");
            // A positive different incarnation excludes the old writer. Never signal/refer to it as old.
            boundary = Boundary.CONFINED_SAME_BOOT_KERNEL_RETIREMENT;
        } else {
            // A reused numeric PID in a different kernel is unrelated; do not probe or kill it.
            boundary = Boundary.CHANGED_KERNEL_BOOT;
        }
        final String after = observations.boot(); requireBoot(after);
        if (!before.equals(after)) throw new IOException("Writer recovery kernel changed during observation");
        return boundary;
    }

    private static void requireBoot(String boot) throws IOException {
        if (boot == null || !boot.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))
            throw new IOException("Writer recovery boot observation unavailable");
    }
}
