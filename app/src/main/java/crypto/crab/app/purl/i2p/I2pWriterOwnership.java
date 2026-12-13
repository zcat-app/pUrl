package crypto.crab.app.purl.i2p;

import android.content.Context;
import android.os.Bundle;
import android.os.DeadObjectException;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.IBinder;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;

/** Fixed router-root writer handoff. No parent writes, PID kills, repair, deletion or guessed recovery.
 * The policy label is internal provenance, not attestation. Separate RUN gates require real
 * early-cap/no-delegation/helper evidence before this source candidate can be exposed.
 */
final class I2pWriterOwnership {
    private static final String ROOT = "i2p-router-v1", RECORD = "writer-v1", NEXT = "writer-v1.next";
    private I2pWriterOwnership() { }

    enum IdentityAdmission { ADMITTED, CONSENT_REQUIRED, UNAVAILABLE }

    /** Read-only preflight, before any preparation/RUN responsibility. Absence is accepted only
     * from ENOENT beneath positively observed canonical owned directories. This grants no writer
     * authority: claim() still validates the actual namespace and consent in the private worker.
     */
    static IdentityAdmission identityAdmission(Context context, boolean explicitFirstIdentity) {
        try {
            final var data = new File(context.getApplicationInfo().dataDir).getCanonicalFile().toPath();
            directory(data);
            final var parent = data.resolve("no_backup");
            final var root = parent.resolve(ROOT);
            if (presentDirectory(parent) && presentDirectory(root)) {
                final byte[] writer = read(root);
                requireRoot(root, I2pWriterRecord.decode(writer));
                I2pRouterState.requirePublicEnrollment(root);
                if (!Arrays.equals(writer, read(root))) return IdentityAdmission.UNAVAILABLE;
                return IdentityAdmission.ADMITTED;
            }
            return explicitFirstIdentity ? IdentityAdmission.ADMITTED : IdentityAdmission.CONSENT_REQUIRED;
        } catch (IOException | RuntimeException | LinkageError unavailable) { return IdentityAdmission.UNAVAILABLE; }
    }

    private static boolean presentDirectory(Path path) throws IOException {
        try { Os.lstat(path.toString()); }
        catch (ErrnoException failure) {
            if (failure.errno == OsConstants.ENOENT) return false;
            throw new IOException("Identity namespace observation unavailable", failure);
        }
        directory(path); return true;
    }

    /** Only observeRetired can construct this after reading the exact completed record. */
    static final class Retired {
        private final byte[] bytes;
        private final IBinder binder;
        private Retired(byte[] bytes, IBinder binder) { this.bytes = bytes.clone(); this.binder = binder; }
        void put(Bundle command) { command.putByteArray("retiredWriter", bytes.clone()); command.putBinder("retiredWriterBinder", binder); }
    }

    /** A private worker-local root claim, completed before any initial configuration/upstream write. */
    static final class Lease implements I2pRouterState.Writer {
        final Path root;
        final boolean fresh;
        private final byte[] bytes;
        private final I2pWriterRecord record;
        private Lease(Path root, boolean fresh, I2pWriterRecord record) {
            this.root = root; this.fresh = fresh; this.record = record; this.bytes = record.encode();
        }
        @Override public Path root() { return root; }
        @Override public boolean fresh() { return fresh; }
        @Override public void requireCurrent() throws IOException {
            I2pFdGuard.requireAdmitted();
            try {
                if (!I2pPreparationProtocol.boot().equals(record.boot)
                        || !I2pProcessIdentity.retained(record.pid, record.uid, record.ticks)
                        .same(I2pProcessIdentity.readSelf())) throw new IOException("Writer incarnation changed");
                requireRoot(root, record);
                if (!Arrays.equals(bytes, read(root))) throw new IOException("Writer record changed");
            } catch (IOException failure) { throw failure; }
            catch (Exception failure) { throw new IOException("Writer observation unavailable", failure); }
        }
    }

    /** A canonical fixed path without Context's directory-creating getter; parent uses this read-only. */
    private static Path base(Context context) throws IOException {
        final var path = new File(context.getApplicationInfo().dataDir, "no_backup").getCanonicalFile().toPath();
        directory(path); return path;
    }

    static Retired observeRetired(Context context, String boot, I2pProcessIdentity.Snapshot worker,
                                  String epoch, String nonce, IBinder binder) throws IOException {
        if (worker == null || binder == null) throw new IOException("Original writer observations required");
        final var root = base(context).resolve(ROOT);
        final byte[] bytes = read(root);
        final var record = I2pWriterRecord.decode(bytes);
        final var info = directory(root);
        if (!record.matches(boot, worker.uid, worker.pid, worker.startTicks, epoch, nonce, info.st_dev, info.st_ino))
            throw new IOException("Retired writer record mismatch");
        requireRetired(context, context.getPackageName(), record, binder);
        if (!Arrays.equals(bytes, read(root))) throw new IOException("Retired writer changed");
        return new Retired(bytes, binder);
    }

    /** Called in authenticated RUN with the current identity and previous parent's retained observation.
     * Root identity and old-writer retirement precede provenance replacement. Saved content is
     * admitted immediately after this claim, before Router construction or content mutation.
     * A refused content admission may update this provenance only, never reset authoritative data.
     * Cold saved-state recovery uses a distinct confinement/kernel boundary, never active Stop proof.
     */
    static Lease claim(Context context, boolean explicitFirstIdentity, String boot,
                       I2pProcessIdentity.Snapshot own, String epoch, String nonce,
                       byte[] retiredBytes, IBinder retiredBinder) throws IOException {
        I2pFdGuard.requireAdmitted();
        if (own == null || own.pid != Process.myPid() || own.uid != Process.myUid()) throw new IOException("Current writer required");
        try {
            if (!boot.equals(I2pPreparationProtocol.boot()) || !own.same(I2pProcessIdentity.readSelf()))
                throw new IOException("Current writer identity changed");
        } catch (IOException failure) { throw failure; }
        catch (Exception failure) { throw new IOException("Current writer unavailable", failure); }
        // Worker-only fixed base creation; read-only parent observation never calls a creating getter.
        final var data = new File(context.getApplicationInfo().dataDir).getCanonicalFile().toPath();
        directory(data);
        final var expectedBase = data.resolve("no_backup");
        if (!Files.exists(expectedBase, LinkOption.NOFOLLOW_LINKS)) { Files.createDirectory(expectedBase); force(data); }
        final var base = base(context); final var root = base.resolve(ROOT);
        final boolean fresh = !Files.exists(root, LinkOption.NOFOLLOW_LINKS);
        final byte[] previous;
        if (fresh) {
            previous = null;
            if (!explicitFirstIdentity || retiredBytes != null || retiredBinder != null) throw new IOException("Explicit first identity required");
            Files.createDirectory(root); // Only an empty namespace precedes provenance; interruption remains blocked.
            force(base);
        } else {
            previous = read(root);
            final var record = I2pWriterRecord.decode(previous);
            requireRoot(root, record);
            if (retiredBytes != null || retiredBinder != null) {
                if (retiredBytes == null || retiredBinder == null || !Arrays.equals(previous, retiredBytes))
                    throw new IOException("Retained old writer proof unavailable");
                requireRetired(context, context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX, record, retiredBinder); // Existing independently observed Stop/handoff path.
            } else {
                requireColdRetired(context, root, record); // No fabricated Binder-death observation or Stop status.
            }
            if (!Arrays.equals(previous, read(root))) throw new IOException("Old writer changed before handoff");
        }
        I2pFdGuard.requireAdmitted();
        if (!fresh) {
            if (!Arrays.equals(previous, read(root))) throw new IOException("Old writer changed before commit");
            final var record = I2pWriterRecord.decode(previous);
            if (retiredBytes == null && retiredBinder == null) requireColdRetired(context, root, record);
            else requireRetired(context, context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX, record, retiredBinder);
        }
        final var rootInfo = directory(root);
        final var next = new I2pWriterRecord(boot, own.uid, own.pid, own.startTicks, epoch, nonce, rootInfo.st_dev, rootInfo.st_ino);
        final var target = root.resolve(fresh ? RECORD : NEXT);
        writeNew(target, next.encode());
        requireRoot(root, next);
        if (!fresh) {
            if (!Arrays.equals(previous, read(root, true))) throw new IOException("Old writer changed during commit");
            try { Os.rename(target.toString(), root.resolve(RECORD).toString()); }
            catch (ErrnoException failure) { throw new IOException("Writer commit unavailable", failure); }
        }
        force(root);
        final var lease = new Lease(root, fresh, next); lease.requireCurrent(); return lease;
    }

    /** No live-generation/off/native authority is created here. The real missing confinement gate
     * refuses before this path can accept an old policy label as descriptor/helper proof.
     */
    private static void requireColdRetired(Context context, Path root, I2pWriterRecord record) throws IOException {
        final var info = directory(root);
        final var workerRole = context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX;
        I2pWriterRecovery.require(record, Process.myUid(), info.st_uid, info.st_dev, info.st_ino,
                new I2pWriterRecovery.Observations() {
                    @Override public void requireConfinement() throws IOException {
                        I2pRunAdmission.requireWriterConfinement();
                    }
                    @Override public String boot() throws IOException {
                        try { return I2pPreparationProtocol.boot(); }
                        catch (Exception failure) { throw new IOException("Recovery boot unavailable", failure); }
                    }
                    @Override public I2pWriterRecovery.KernelProcess kernel(I2pWriterRecord old) throws IOException {
                        try {
                            return I2pProcessIdentity.observeForWriterRecovery(context, workerRole, workerRole,
                                    I2pProcessIdentity.retained(old.pid, old.uid, old.ticks));
                        } catch (Exception failure) { throw new IOException("Recovery original incarnation unavailable", failure); }
                    }
                });
        requireRoot(root, record);
    }

    private static void requireRetired(Context context, String selfProcessName, I2pWriterRecord record, IBinder binder) throws IOException {
        if (binder == null || record.uid != Process.myUid()) throw new IOException("Original writer Binder not retired");
        final var workerRole = context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX;
        try {
            final var original = I2pProcessIdentity.retained(record.pid, record.uid, record.ticks);
            if (!record.boot.equals(I2pPreparationProtocol.boot())
                    || !I2pProcessIdentity.retired(context, selfProcessName, workerRole, original))
                throw new IOException("Original writer kernel retirement unproved");
            // Forwarding the dead handle creates a different local BinderProxy. Its
            // optimistic cached alive bit does not inherit the parent's obituary.
            // Prove the exact old kernel incarnation gone BEFORE probing that proxy.
            synchronizeRetiredBinder(binder);
            if (!record.boot.equals(I2pPreparationProtocol.boot())
                    || !I2pProcessIdentity.retired(context, selfProcessName, workerRole, original)
                    || binder.isBinderAlive()) throw new IOException("Original writer kernel retirement unproved");
        } catch (IOException failure) { throw failure; }
        catch (Exception failure) { throw new IOException("Original writer retirement unavailable", failure); }
    }

    /** Refresh this exact proxy's native death cache; neither a send nor an exception is proof. */
    private static void synchronizeRetiredBinder(IBinder binder) throws IOException {
        if (!binder.isBinderAlive()) return;
        final var data = Parcel.obtain();
        try {
            try {
                // Reserved, empty, one-way: wait for the driver, never a target reply
                // or DeathRecipient dispatch. An alive/busy target cannot hold a reply.
                binder.transact(IBinder.PING_TRANSACTION, data, null, IBinder.FLAG_ONEWAY);
            } catch (DeadObjectException observed) {
                // JNI can also map FAILED_TRANSACTION here. Only the native cached
                // false below is accepted; a heuristic exception remains refusal.
            } catch (RemoteException unavailable) {
                throw new IOException("Original writer Binder observation unavailable", unavailable);
            }
            if (binder.isBinderAlive()) throw new IOException("Original writer Binder not retired");
        } finally { data.recycle(); }
    }

    private static StructStat directory(Path path) throws IOException {
        if (!path.toAbsolutePath().equals(path.toFile().getCanonicalFile().toPath())) throw new IOException("Writer directory alias");
        try {
            final var info = Os.lstat(path.toString());
            directory(info);
            return info;
        } catch (ErrnoException failure) { throw new IOException("Writer directory unavailable", failure); }
    }
    private static void directory(StructStat info) throws IOException {
        if (!OsConstants.S_ISDIR(info.st_mode) || info.st_uid != Process.myUid()) throw new IOException("Writer directory shape");
    }
    private static void requireRoot(Path root, I2pWriterRecord record) throws IOException {
        final var info = directory(root);
        if (record.uid != info.st_uid || record.device != info.st_dev || record.inode != info.st_ino)
            throw new IOException("Writer root replaced");
    }
    private static void regular(StructStat info) throws IOException {
        if (!OsConstants.S_ISREG(info.st_mode) || info.st_uid != Process.myUid() || info.st_nlink != 1
                || info.st_size < 1 || info.st_size > I2pWriterRecord.MAX_BYTES) throw new IOException("Writer file shape");
    }
    private static void same(StructStat first, StructStat last) throws IOException {
        if (first.st_dev != last.st_dev || first.st_ino != last.st_ino || first.st_size != last.st_size)
            throw new IOException("Writer file replaced");
    }
    private static byte[] read(Path root) throws IOException { return read(root, false); }
    private static byte[] read(Path root, boolean committing) throws IOException {
        final var rootBefore = directory(root);
        if (!committing && Files.exists(root.resolve(NEXT), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Interrupted writer commit");
        final var path = root.resolve(RECORD); FileDescriptor fd = null;
        try {
            final var before = Os.lstat(path.toString()); regular(before);
            fd = Os.open(path.toString(), OsConstants.O_RDONLY | OsConstants.O_NONBLOCK | I2pFdGuard.atomicCloseOnExecFlag() | OsConstants.O_NOFOLLOW, 0);
            final var opened = Os.fstat(fd); regular(opened); same(before, opened);
            final byte[] buffer = new byte[I2pWriterRecord.MAX_BYTES + 1]; int total = 0, count;
            while (total < buffer.length && (count = Os.read(fd, buffer, total, buffer.length - total)) > 0) total += count;
            if (total != before.st_size) throw new IOException("Writer read bound/change");
            final var after = Os.fstat(fd); regular(after); same(opened, after);
            final var named = Os.lstat(path.toString()); regular(named); same(after, named);
            final var rootAfter = directory(root);
            if (rootBefore.st_dev != rootAfter.st_dev || rootBefore.st_ino != rootAfter.st_ino) throw new IOException("Writer directory changed");
            final var bytes = Arrays.copyOf(buffer, total); I2pWriterRecord.decode(bytes); return bytes;
        } catch (ErrnoException failure) { throw new IOException("Writer record unavailable", failure); }
        finally { close(fd); }
    }
    private static void writeNew(Path path, byte[] bytes) throws IOException {
        FileDescriptor fd = null;
        try {
            fd = Os.open(path.toString(), OsConstants.O_WRONLY | OsConstants.O_CREAT | OsConstants.O_EXCL
                    | I2pFdGuard.atomicCloseOnExecFlag() | OsConstants.O_NOFOLLOW, 0600);
            int written = 0;
            while (written < bytes.length) {
                final int count = Os.write(fd, bytes, written, bytes.length - written);
                if (count <= 0) throw new IOException("Writer write stalled");
                written += count;
            }
            Os.fsync(fd);
            final var opened = Os.fstat(fd); regular(opened);
            final var named = Os.lstat(path.toString()); regular(named); same(opened, named);
            if (opened.st_size != bytes.length) throw new IOException("Writer write incomplete");
        } catch (ErrnoException failure) { throw new IOException("Writer write unavailable", failure); }
        finally { close(fd); }
    }
    private static void force(Path path) throws IOException {
        FileDescriptor fd = null;
        try {
            final var before = directory(path);
            // A substituted FIFO must not stall open before the descriptor type/identity check.
            // Nonblocking is not a bound on ordinary filesystem IO or fsync latency.
            fd = Os.open(path.toString(), OsConstants.O_RDONLY | OsConstants.O_NONBLOCK | OsConstants.O_NOFOLLOW | I2pFdGuard.atomicCloseOnExecFlag(), 0);
            final var opened = Os.fstat(fd); directory(opened);
            if (before.st_dev != opened.st_dev || before.st_ino != opened.st_ino) throw new IOException("Writer force identity");
            Os.fsync(fd);
            final var afterFd = Os.fstat(fd); directory(afterFd);
            if (before.st_dev != afterFd.st_dev || before.st_ino != afterFd.st_ino) throw new IOException("Writer forced descriptor changed");
            final var after = directory(path);
            if (before.st_dev != after.st_dev || before.st_ino != after.st_ino) throw new IOException("Writer force root changed");
        } catch (ErrnoException failure) { throw new IOException("Writer directory force unavailable", failure); }
        finally { close(fd); }
    }
    private static void close(FileDescriptor fd) throws IOException {
        if (fd != null) try { Os.close(fd); } catch (ErrnoException failure) { throw new IOException("Writer descriptor closure unavailable", failure); }
    }
}
