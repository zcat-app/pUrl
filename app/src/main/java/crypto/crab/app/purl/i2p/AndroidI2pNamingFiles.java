package crypto.crab.app.purl.i2p;

import android.content.Context;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;

/** Fixed private no-backup naming namespace, held by the main process's single writer.
 * Public Android pathname operations require a trusted same-UID single-owner environment;
 * before/after identity checks detect substitutions, not malicious concurrent same-UID code.
 */
public final class AndroidI2pNamingFiles implements I2pNamingStore.Files {
    private static final HashSet<String> CLAIMED = new HashSet<>();
    private static final String DIRECTORY = "i2p-naming-v1";
    // Linux O_CLOEXEC is 02000000 on supported Android ABIs, including API26 where the Java
    // OsConstants field is not exposed. Pass atomically to open; never a racy later fcntl.
    private static final int CLOSE_ON_EXEC = 02000000;
    private final File parent, root, current, next, lockFile;
    private FileDescriptor parentFd, rootFd, stageFd, lockFd;
    private FileOutputStream lockStream;
    private FileLock writerLock;
    private StructStat parentIdentity, rootIdentity, lockIdentity, stageIdentity;
    private byte[] staged;
    private boolean closed, claimed;

    private AndroidI2pNamingFiles(final Context context) throws IOException {
        requireMainProcess(context);
        parent = context.getNoBackupFilesDir().getAbsoluteFile();
        root = new File(parent, DIRECTORY);
        current = new File(root, "current"); next = new File(root, "next"); lockFile = new File(root, "lock");
        synchronized (CLAIMED) {
            if (!CLAIMED.add(root.getPath())) throw new IOException("Naming writer already active");
            claimed = true;
        }
        try {
            parentIdentity = Os.lstat(parent.getPath()); directory(parentIdentity, false);
            parentFd = openDirectory(parent, parentIdentity, false);
            boolean created = false;
            try { Os.mkdir(root.getPath(), 0700); created = true; }
            catch (ErrnoException exists) { if (exists.errno != OsConstants.EEXIST) throw exists; }
            rootIdentity = Os.lstat(root.getPath()); directory(rootIdentity, true);
            rootFd = openDirectory(root, rootIdentity, true);
            if (created) Os.fsync(parentFd);
            StructStat priorLock = null;
            if (created) {
                lockFd = Os.open(lockFile.getPath(), OsConstants.O_RDWR | OsConstants.O_CREAT
                        | OsConstants.O_EXCL | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0600);
            } else {
                // Missing lock in an existing namespace is ambiguous, never a new empty store.
                priorLock = Os.lstat(lockFile.getPath()); regular(priorLock);
                lockFd = Os.open(lockFile.getPath(), OsConstants.O_RDWR | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0);
            }
            // Android's public descriptor constructor borrows the FD. Record ownership above
            // before constructing the wrapper so partial initialization also closes it explicitly.
            final var descriptor = lockFd;
            lockStream = new FileOutputStream(descriptor);
            lockIdentity = Os.fstat(descriptor); regular(lockIdentity);
            if (priorLock != null) same(priorLock, lockIdentity);
            same(lockIdentity, Os.lstat(lockFile.getPath()));
            try { writerLock = lockStream.getChannel().tryLock(); }
            catch (OverlappingFileLockException conflict) { throw new IOException("Naming writer already active", conflict); }
            if (writerLock == null) throw new IOException("Naming writer already active");
            if (created) { Os.fsync(descriptor); Os.fsync(rootFd); }
            checkRoot();
        } catch (ErrnoException failure) {
            final var wrapped = io(failure); closeAfterFailure(wrapped); throw wrapped;
        } catch (IOException | RuntimeException | Error failure) {
            closeAfterFailure(failure); throw failure;
        }
    }

    /** Open owns the lock until close. Does not create/accept mappings or start any network work. */
    public static I2pNamingStore open(final Context context) throws IOException {
        if (context == null) throw new IOException("Naming context absent");
        return new I2pNamingStore(new AndroidI2pNamingFiles(context.getApplicationContext()));
    }

    /** Existing accepted bytes only, under the main parent's current RouteUse/fence.
     * Never create, enroll, stage or acquire naming-writer authority in the worker.
     */
    static I2pNamingCodec.Snapshot readAccepted(final Context context, final long generation) throws IOException {
        if (context == null || generation < 1 || !I2pPreparationService.isWorkerProcess(context))
            throw new IOException("Private naming reader required");
        FileDescriptor parentFd = null, rootFd = null, lockFd = null;
        FileInputStream lockStream = null;
        FileLock readLock = null;
        Throwable primary = null;
        try {
            final var parent = new File(new File(context.getApplicationInfo().dataDir).getCanonicalFile(), "no_backup");
            final var root = new File(parent, DIRECTORY);
            final var lock = new File(root, "lock");
            final var current = new File(root, "current");
            final var parentIdentity = Os.lstat(parent.getPath()); directory(parentIdentity, false);
            parentFd = openDirectory(parent, parentIdentity, false);
            final var rootIdentity = Os.lstat(root.getPath()); directory(rootIdentity, true);
            rootFd = openDirectory(root, rootIdentity, true);
            requireAcceptedInventory(root);
            final var lockIdentity = Os.lstat(lock.getPath()); regular(lockIdentity);
            lockFd = Os.open(lock.getPath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0);
            regular(Os.fstat(lockFd)); same(lockIdentity, Os.fstat(lockFd));
            lockStream = new FileInputStream(lockFd); // Borrowed Android FD; close raw ownership below.
            readLock = lockStream.getChannel().tryLock(0, Long.MAX_VALUE, true);
            if (readLock == null) throw new IOException("Naming writer still active");
            if (!Arrays.equals(new byte[]{1}, readDescriptor(lockFd, 1)))
                throw new IOException("Accepted naming enrollment required");
            final var currentIdentity = Os.lstat(current.getPath()); regular(currentIdentity);
            final byte[] bytes;
            final var member = Os.open(current.getPath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0);
            try {
                regular(Os.fstat(member)); same(currentIdentity, Os.fstat(member));
                bytes = readDescriptor(member, I2pNamingCodec.MAX_RECORD_BYTES);
            } finally { Os.close(member); }
            final var snapshot = I2pNamingCodec.decode(bytes);
            if (snapshot.generation != generation) throw new IOException("Accepted naming generation changed");
            regular(Os.lstat(current.getPath())); same(currentIdentity, Os.lstat(current.getPath()));
            regular(Os.lstat(lock.getPath())); same(lockIdentity, Os.lstat(lock.getPath()));
            directory(Os.lstat(root.getPath()), true); same(rootIdentity, Os.lstat(root.getPath()));
            directory(Os.lstat(parent.getPath()), false); same(parentIdentity, Os.lstat(parent.getPath()));
            same(rootIdentity, Os.fstat(rootFd)); same(parentIdentity, Os.fstat(parentFd));
            requireAcceptedInventory(root);
            return snapshot;
        } catch (ErrnoException failure) {
            final var wrapped = io(failure); primary = wrapped; throw wrapped;
        } catch (IOException | RuntimeException | Error failure) {
            primary = failure; throw failure;
        } finally {
            IOException closing = null;
            try { if (readLock != null) readLock.release(); } catch (IOException failed) { closing = failed; }
            try { if (lockStream != null) lockStream.close(); }
            catch (IOException failed) { if (closing == null) closing = failed; else closing.addSuppressed(failed); }
            for (final var descriptor : new FileDescriptor[]{lockFd, rootFd, parentFd}) {
                if (descriptor == null) continue;
                try { Os.close(descriptor); }
                catch (ErrnoException failed) { if (closing == null) closing = io(failed); else closing.addSuppressed(failed); }
            }
            if (closing != null) { if (primary != null) primary.addSuppressed(closing); else throw closing; }
        }
    }

    private static void requireAcceptedInventory(final File root) throws IOException {
        final var names = root.list();
        if (names == null || names.length != 2 || !new HashSet<>(Arrays.asList(names)).equals(java.util.Set.of("lock", "current")))
            throw new IOException("Ambiguous accepted naming inventory");
    }

    @Override public I2pNamingStore.Disk read() throws IOException {
        checkRoot();
        try {
            final var members = root.list();
            if (members == null) throw new IOException("Naming inventory unavailable");
            boolean ambiguous = false, hasCurrent = false, temporary = false, hasLock = false;
            for (final var member : members) {
                if (member.equals("current")) hasCurrent = true;
                else if (member.equals("next")) temporary = true;
                else if (member.equals("lock")) hasLock = true;
                else ambiguous = true;
            }
            if (!hasLock) ambiguous = true;
            final var marker = readDescriptor(lockStream.getFD(), 1);
            final boolean enrolled = marker.length == 1 && marker[0] == 1;
            if (marker.length != 0 && !enrolled) ambiguous = true;
            byte[] bytes = null; long device = 0, inode = 0;
            if (hasCurrent) {
                final var before = Os.lstat(current.getPath()); regular(before);
                final var descriptor = Os.open(current.getPath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0);
                try {
                    final var opened = Os.fstat(descriptor); regular(opened); same(before, opened);
                    bytes = readDescriptor(descriptor, I2pNamingCodec.MAX_RECORD_BYTES);
                    final var after = Os.lstat(current.getPath()); regular(after); same(opened, after);
                    device = opened.st_dev; inode = opened.st_ino;
                } finally { Os.close(descriptor); }
            }
            if (temporary) regular(Os.lstat(next.getPath()));
            checkRoot();
            return new I2pNamingStore.Disk(enrolled, temporary, ambiguous, bytes, device, inode);
        } catch (ErrnoException failure) { throw io(failure); }
    }

    @Override public void enroll() throws IOException {
        checkRoot();
        try {
            final var marker = readDescriptor(lockStream.getFD(), 1);
            if (marker.length == 1 && marker[0] == 1) return;
            if (marker.length != 0) throw new IOException("Ambiguous naming enrollment");
            Os.lseek(lockStream.getFD(), 0, OsConstants.SEEK_SET);
            if (Os.write(lockStream.getFD(), new byte[]{1}, 0, 1) != 1) throw new IOException("Naming enrollment write");
            Os.fsync(lockStream.getFD());
            checkRoot();
        } catch (ErrnoException failure) { throw io(failure); }
    }

    @Override public void stage(final byte[] bytes) throws IOException {
        checkRoot();
        if (stageFd != null || bytes == null || bytes.length > I2pNamingCodec.MAX_RECORD_BYTES)
            throw new IOException("Naming staging unavailable");
        try {
            stageFd = Os.open(next.getPath(), OsConstants.O_WRONLY | OsConstants.O_CREAT
                    | OsConstants.O_EXCL | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0600);
            stageIdentity = Os.fstat(stageFd); regular(stageIdentity);
            same(stageIdentity, Os.lstat(next.getPath()));
            int offset = 0;
            while (offset < bytes.length) {
                final int written = Os.write(stageFd, bytes, offset, bytes.length - offset);
                if (written <= 0 || written > bytes.length - offset) throw new IOException("Naming staged write");
                offset += written;
            }
            Os.fsync(stageFd);
            final var after = Os.fstat(stageFd); regular(after); same(stageIdentity, after);
            if (after.st_size != bytes.length) throw new IOException("Naming staged length");
            staged = bytes.clone();
            checkRoot();
        } catch (ErrnoException failure) { throw io(failure); }
    }

    @Override public void replace(final I2pNamingStore.Disk expected) throws IOException {
        checkRoot();
        if (stageFd == null || staged == null || stageIdentity == null) throw new IOException("No complete naming stage");
        final var observed = read();
        if (!observed.enrolled || !observed.temporary || observed.ambiguous
                || observed.device != expected.device || observed.inode != expected.inode
                || !Arrays.equals(observed.current, expected.current)) throw new IOException("Naming base changed");
        try {
            final var atPath = Os.lstat(next.getPath()); regular(atPath); same(stageIdentity, atPath);
            final var atFd = Os.fstat(stageFd); regular(atFd); same(stageIdentity, atFd);
            if (atPath.st_size != staged.length || atFd.st_size != staged.length) throw new IOException("Naming stage changed");
            // The staged descriptor stays owned across rename. No delete/copy fallback is allowed.
            Os.rename(next.getPath(), current.getPath());
            final var committed = Os.lstat(current.getPath()); regular(committed); same(stageIdentity, committed);
            checkRoot();
            // Close failures leave uncertainty; never retry a close against a potentially recycled FD.
            final var closing = stageFd; stageFd = null; Os.close(closing);
            staged = null; stageIdentity = null;
        } catch (ErrnoException failure) { throw io(failure); }
    }

    @Override public void syncDirectory() throws IOException {
        checkRoot();
        try {
            Os.fsync(rootFd); checkRoot();
            // A rename can have completed before its following check/close failed. A later explicit
            // refresh may resolve that outcome. Retire the exact retained FD, never a temp pathname.
            if (stageFd != null) {
                final var members = root.list();
                if (members == null) throw new IOException("Naming inventory unavailable");
                if (!Arrays.asList(members).contains("next")) {
                    final var committed = Os.lstat(current.getPath()); regular(committed);
                    same(stageIdentity, committed);
                    final var closing = stageFd; stageFd = null; Os.close(closing);
                    staged = null; stageIdentity = null;
                }
            }
        }
        catch (ErrnoException failure) { throw io(failure); }
    }

    private void checkRoot() throws IOException {
        if (closed || parentFd == null || rootFd == null || lockFd == null || lockStream == null || writerLock == null || !writerLock.isValid())
            throw new IOException("Naming owner unavailable");
        try {
            final var parentAtPath = Os.lstat(parent.getPath()); directory(parentAtPath, false); same(parentIdentity, parentAtPath);
            final var parentAtFd = Os.fstat(parentFd); directory(parentAtFd, false); same(parentIdentity, parentAtFd);
            final var rootAtPath = Os.lstat(root.getPath()); directory(rootAtPath, true); same(rootIdentity, rootAtPath);
            final var rootAtFd = Os.fstat(rootFd); directory(rootAtFd, true); same(rootIdentity, rootAtFd);
            final var lockAtPath = Os.lstat(lockFile.getPath()); regular(lockAtPath); same(lockIdentity, lockAtPath);
            final var lockAtFd = Os.fstat(lockStream.getFD()); regular(lockAtFd); same(lockIdentity, lockAtFd);
        } catch (ErrnoException failure) { throw io(failure); }
    }
    private static FileDescriptor openDirectory(final File directory, final StructStat expected, final boolean privateMode)
            throws ErrnoException, IOException {
        final var descriptor = Os.open(directory.getPath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW | CLOSE_ON_EXEC, 0);
        try {
            final var opened = Os.fstat(descriptor); directory(opened, privateMode); same(expected, opened); return descriptor;
        } catch (ErrnoException | IOException failure) { Os.close(descriptor); throw failure; }
    }
    private static byte[] readDescriptor(final FileDescriptor descriptor, final int maximum) throws ErrnoException, IOException {
        final var before = Os.fstat(descriptor); regular(before);
        if (before.st_size < 0 || before.st_size > maximum) throw new IOException("Naming file bound");
        Os.lseek(descriptor, 0, OsConstants.SEEK_SET);
        final var bytes = new byte[(int) before.st_size]; int offset = 0;
        while (offset < bytes.length) {
            final int count = Os.read(descriptor, bytes, offset, bytes.length - offset);
            if (count <= 0) throw new IOException("Truncated naming file"); offset += count;
        }
        if (Os.read(descriptor, new byte[1], 0, 1) != 0) throw new IOException("Naming file grew");
        final var after = Os.fstat(descriptor); regular(after); same(before, after);
        if (before.st_size != after.st_size) throw new IOException("Naming file changed");
        return bytes;
    }
    private static void requireMainProcess(final Context context) throws IOException {
        // Public read-only process identity, bounded; no API28-only Application.getProcessName dependency.
        try (final var input = new FileInputStream("/proc/self/cmdline")) {
            final var bytes = new byte[256]; int offset = 0;
            while (offset < bytes.length) {
                final int count = input.read(bytes, offset, bytes.length - offset);
                if (count < 0) break; if (count == 0) throw new IOException("Process identity unavailable"); offset += count;
            }
            int end = 0; while (end < offset && bytes[end] != 0) end++;
            if (end == offset || !context.getPackageName().equals(new String(bytes, 0, end, StandardCharsets.UTF_8)))
                throw new IOException("Naming writer requires main process");
        }
    }
    private static void directory(final StructStat stat, final boolean privateMode) throws IOException {
        // ContextImpl creates no_backup as 0771 for the app's group. The child namespace is
        // strictly 0700; do not chmod the platform-owned parent or reject its normal group bits.
        if (!OsConstants.S_ISDIR(stat.st_mode) || stat.st_uid != Process.myUid()
                || stat.st_gid != Os.getgid() || (stat.st_mode & 0002) != 0
                || (privateMode && (stat.st_mode & 0777) != 0700))
            throw new IOException("Unsafe naming directory");
    }
    private static void regular(final StructStat stat) throws IOException {
        if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_uid != Process.myUid() || stat.st_nlink != 1
                || (stat.st_mode & 0777) != 0600) throw new IOException("Unsafe naming member");
    }
    private static void same(final StructStat expected, final StructStat actual) throws IOException {
        if (expected.st_dev != actual.st_dev || expected.st_ino != actual.st_ino)
            throw new IOException("Naming identity changed");
    }
    private static IOException io(final ErrnoException failure) { return new IOException("Naming filesystem operation failed", failure); }
    private void closeAfterFailure(final Throwable original) {
        try { close(); } catch (IOException closing) { original.addSuppressed(closing); }
    }
    @Override public void close() throws IOException {
        if (closed) return; closed = true;
        IOException failure = null;
        // Release data/directory descriptors before writer ownership. Never remove failed stages.
        for (final var descriptor : new FileDescriptor[]{stageFd, rootFd, parentFd}) {
            if (descriptor == null) continue;
            try { Os.close(descriptor); }
            catch (ErrnoException closing) { if (failure == null) failure = io(closing); else failure.addSuppressed(closing); }
        }
        stageFd = null; rootFd = null; parentFd = null;
        try {
            if (writerLock != null) {
                try { writerLock.release(); }
                catch (IOException closing) { if (failure == null) failure = closing; else failure.addSuppressed(closing); }
            }
            if (lockStream != null) {
                try { lockStream.close(); }
                catch (IOException closing) { if (failure == null) failure = closing; else failure.addSuppressed(closing); }
            }
        } finally {
            // Both FileOutputStream(fd) and its channel borrow this Android descriptor. Neither
            // closes it. Retire our raw ownership exactly once, even if wrapper cleanup throws.
            final var closing = lockFd; lockFd = null;
            if (closing != null) {
                try { Os.close(closing); }
                catch (ErrnoException closeFailure) {
                    if (failure == null) failure = io(closeFailure); else failure.addSuppressed(closeFailure);
                }
            }
        }
        // Do not permit another same-process owner if descriptor retirement is uncertain. POSIX
        // record locks can be released by closing *any* FD for that inode, hence the pre-open guard.
        if (failure != null) throw failure;
        synchronized (CLAIMED) { if (claimed) { CLAIMED.remove(root.getPath()); claimed = false; } }
    }
}
