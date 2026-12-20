package crypto.crab.app.purl.model;

import android.content.Context;
import android.os.IBinder;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import crypto.crab.app.purl.live.OwnedServiceIdentity;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Android private-file operations only. No descriptor, channel or pathname is returned to callers. */
final class AndroidOwnedContentFiles implements OwnedContentStore.Files {
    private static final String DIRECTORY = "owned-content-v1";
    private static final HashSet<String> CLAIMED = new HashSet<>();
    private final File parent, root;
    private final String mainProcess;
    private final Context context;
    private volatile OwnedTransferBinding transfer;
    private volatile AndroidOwnedRasterWorker raster;
    private volatile java.util.function.BooleanSupplier rasterOwner=()->true;
    private android.os.IBinder rasterReleaseWitness;
    private int recoveredDomain = OwnedContentJournal.CONFIG_SERVICE;
    // Deliberate lifetime retention: no close-on-Activity/owner-loss shortcut.
    private FileChannel mutexChannel;
    private FileLock mutex;
    private long rootDevice, rootInode;

    private AndroidOwnedContentFiles(Context context) throws IOException {
        this.context=context;
        parent = context.getNoBackupFilesDir().getCanonicalFile();
        root = new File(parent, DIRECTORY);
        mainProcess = context.getPackageName() + ":owned_content";
        if (mainProcess == null || mainProcess.isEmpty()) throw new IOException("Unknown main process identity");
    }
    static OwnedContentStore open(Context context) throws IOException {
        return new OwnedContentStore(confined(context));
    }
    static OwnedContentStore open(Context context, ArchiveLimits limits) throws IOException {
        return new OwnedContentStore(confined(context), limits);
    }
    static AndroidOwnedContentFiles confined(Context context) throws IOException {
        if (!OwnedContentService.isStorageProcess(context))
            throw new IOException("Owned store requires the confined service process");
        OwnedContentFdGuard.requireAdmitted(); // Before parent/root construction, identity reads or file authority.
        closeOnExecFlag(); // Refuse unsupported descriptor semantics before claiming a namespace.
        return new AndroidOwnedContentFiles(context.getApplicationContext());
    }
    @Override public OwnedContentJournal.ProcessIdentity processIdentity() throws IOException {
        final var command = readSmall(new File("/proc/self/cmdline"), 1024);
        int end = 0; while (end < command.length && command[end] != 0) end++;
        if (!mainProcess.equals(new String(command, 0, end, StandardCharsets.UTF_8)))
            throw new IOException("Owned store requires the confined service process");
        final String bootText = new String(readSmall(new File("/proc/sys/kernel/random/boot_id"), 64), StandardCharsets.US_ASCII).trim();
        final UUID boot;
        try {
            boot = UUID.fromString(bootText);
            if (!boot.toString().equals(bootText) || boot.version() != 4 || boot.variant() != 2)
                throw new IllegalArgumentException();
        } catch (IllegalArgumentException failure) { throw new IOException("Unknown kernel boot identity", failure); }
        final String stat = new String(readSmall(new File("/proc/self/stat"), 8192), StandardCharsets.US_ASCII).trim();
        final int opening = stat.indexOf('('), closing = stat.lastIndexOf(") ");
        try {
            if (opening < 2 || closing <= opening || Long.parseLong(stat.substring(0, opening).trim()) != Process.myPid())
                throw new IllegalArgumentException();
            final var fields = stat.substring(closing + 2).split(" +");
            final long ticks = Long.parseLong(fields[19]); // Field 22, with field 3 at index zero.
            if (ticks <= 0) throw new IllegalArgumentException();
            return new OwnedContentJournal.ProcessIdentity(boot, Process.myPid(), ticks);
        } catch (IllegalArgumentException | IndexOutOfBoundsException failure) {
            throw new IOException("Unknown owner task incarnation", failure);
        }
    }
    @Override public int ownershipVersion() { return OwnedContentJournal.CONFIG_SERVICE; }
    @Override public OwnedContentJournal.State reconcile(OwnedContentJournal.Generation old,
            OwnedContentJournal.ProcessIdentity current) throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        final var actual=processIdentity();
        if(current==null || !actual.boot.equals(current.boot) || actual.pid!=current.pid
                || actual.startTicks!=current.startTicks) throw new IOException("Recovery context identity mismatch");
        OwnedContentRecovery.requirePixelMemoryRetirement(old,actual);
        if ((old.version != OwnedContentJournal.CAPPED_SERVICE && old.version != OwnedContentJournal.WORKER_SERVICE
                && old.version != OwnedContentJournal.TRANSFER_SERVICE && old.version != OwnedContentJournal.INBOUND_SERVICE
                && old.version != OwnedContentJournal.LIBRARY_SERVICE && old.version != OwnedContentJournal.UI_SERVICE && old.version != OwnedContentJournal.LIVE_SERVICE && old.version != OwnedContentJournal.GENERIC_SERVICE && old.version != OwnedContentJournal.CONFIG_SERVICE
                && !OwnedContentJournal.archiveVersion(old.version))
                || old.state.worker != null || old.kernel.boot.version() != 4 || old.kernel.boot.variant() != 2)
            throw new IOException("Unknown prior service provenance or boot identity");
        if ((old.state.flags & 4) == 0 && old.kernel.boot.equals(current.boot)) {
            // Same-boot occupied/reused PID and EPERM refuse. A positively different boot
            // has retired all old tasks/FDs; never signal a prior-boot PID in the new kernel.
            // ESRCH covers only the capped nondelegating storage owner; external records are proved separately above.
            if (old.kernel.pid == current.pid || old.kernel.pid > Integer.MAX_VALUE) throw new IOException("Unknown prior service retirement");
            try { Os.kill((int) old.kernel.pid, 0); throw new IOException("Prior PID occupied"); }
            catch (ErrnoException result) {
                if (result.errno != OsConstants.ESRCH) throw io(result);
            }
        }
        final var observed = new java.util.HashMap<Long, OwnedContentRecovery.FileState>();
        for (final var e : old.state.entries) {
            if ((e.flags & 256) != 0) continue;
            final var file = member(e.id);
            try {
                final var before = Os.lstat(file.getPath()); regular(before);
                if (before.st_size < 0 || before.st_size > e.charged) throw new IOException("Payload ceiling");
                byte[] digest = null;
                if ((e.flags & 2) != 0) digest = hashOwned(file, before);
                observed.put(e.id, new OwnedContentRecovery.FileState(before.st_dev, before.st_ino, before.st_size, digest));
            } catch (ErrnoException failure) {
                if (failure.errno != OsConstants.ENOENT) throw io(failure);
            }
        }
        final var state = OwnedContentRecovery.plan(old, observed);
        // next is never an authority. Its capacity remains charged throughout this deletion.
        try { Os.remove(new File(root, "next").getPath()); }
        catch (ErrnoException absent) { if (absent.errno != OsConstants.ENOENT) throw io(absent); }
        forceDirectory();
        return state;
    }
    @Override public OwnedContentStore.WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending) throws IOException {
        return authenticateWorker(pending, null);
    }
    @Override public OwnedContentStore.WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending,UUID owner) throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        if(pending==null || pending.phase!=OwnedContentJournal.WorkerPhase.SPAWN_PENDING || transfer!=null || raster!=null)
            throw new IOException("Owned worker slot unavailable");
        if(pending.kind==OwnedContentJournal.WorkerKind.RASTER || pending.kind==OwnedContentJournal.WorkerKind.PIXELS) {
            if(owner==null)throw new IOException("Missing raster owner epoch");
            raster=new AndroidOwnedRasterWorker(context,pending,owner,rasterOwner,rasterReleaseWitness);
            return raster.authenticate();
        }
        if(pending.kind!=OwnedContentJournal.WorkerKind.TRANSFER && pending.kind!=OwnedContentJournal.WorkerKind.INBOUND)
            throw new IOException("Unknown worker kind");
        transfer=new OwnedTransferBinding(context,pending);
        return transfer.authenticate();
    }
    @Override public OwnedRasterDerivation.Worker rasterWorker(OwnedContentJournal.Worker exact) throws IOException {
        return pixelsWorker(exact);
    }
    @Override public AndroidOwnedRasterWorker pixelsWorker(OwnedContentJournal.Worker exact) throws IOException {
        if(raster==null)throw new IOException("Missing original raster endpoint");
        raster.requireExact(exact);return raster;
    }
    /** Eligibility only: durable full reservation and the later native witness still precede Source_OPEN. */
    @Override public void requireFileSpace(long maximum)throws IOException {
        checkRoot();
        if(maximum<0 || maximum>crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES)throw new IOException("Invalid file reservation");
        checkAvailable(maximum);
    }
    @Override public void requireArchiveSpace(long maximum) throws IOException {
        checkRoot();
        if (maximum < 0 || maximum > OwnedContentLedger.GENERAL_PENDING_LIMIT)
            throw new IOException("Invalid aggregate disk reservation");
        checkAvailable(maximum);
    }
    private void checkAvailable(long maximum) throws IOException {
        try {if(new android.os.StatFs(root.getPath()).getAvailableBytes()<Math.addExact(maximum,32L*1024*1024))throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.SPACE);}
        catch(IllegalArgumentException failure){throw new IOException("Free storage unavailable",failure);}
    }
    @Override public void requireTransferWorkspace(long maximum) throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        processIdentity();
        if(maximum!=crypto.crab.app.purl.live.LiveFilePolicy.WORKING_BYTES || transfer!=null)
            throw new IOException("Transfer producer profile unavailable");
    }
    OwnedTransferBinding transfer(OwnedContentJournal.Worker exact) throws IOException {
        if (transfer == null || !transfer.matches(exact)) throw new IOException("Unknown transfer endpoint");
        return transfer;
    }
    boolean claimTransferParent(OwnedServiceIdentity.Challenge challenge, IBinder witness, int pid, UUID epoch,
            BooleanSupplier current) {
        final var pending=transfer;
        return pending!=null && pending.claimParentProof(challenge,witness,pid,epoch,current);
    }
    void setRasterOwner(java.util.function.BooleanSupplier current,android.os.IBinder originalClient){
        rasterOwner=current;rasterReleaseWitness=originalClient;
    }
    void requestRasterRetirement(){final var original=raster;if(original!=null)original.requestRetirement(null);}
    void requestTransferRetirement() {
        final var retained=transfer; if(retained!=null) retained.requestRetirement();
    }
    /** v8 raster authority is confined to original filtered processes and copied frames.
     * Earlier profiles and transfer/native helpers retain their conservative boundary. */
    @Override public void proveWorkerRetirement(OwnedContentJournal.Worker worker,
            OwnedContentJournal.ProcessIdentity current) throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        final var actual=processIdentity();
        if(worker==null || current==null || current.boot==null || worker.boot==null
                || !actual.boot.equals(current.boot) || actual.pid!=current.pid || actual.startTicks!=current.startTicks
                || worker.boot.version()!=4 || worker.boot.variant()!=2)
            throw new IOException("Retirement context mismatch");
        if(!actual.boot.equals(worker.boot))return; // Positively changed actual kernel retires all old actors.
        if(recoveredDomain>=OwnedContentJournal.LIVE_SERVICE &&
                (worker.kind==OwnedContentJournal.WorkerKind.TRANSFER || worker.kind==OwnedContentJournal.WorkerKind.INBOUND)) {
            if(worker.pid<1 || worker.pid>Integer.MAX_VALUE || worker.startTicks<1)
                throw new IOException("Unresolved transfer spawn");
            try {Os.kill((int)worker.pid,0);throw new IOException("Original transfer still present");}
            catch(ErrnoException observed){if(observed.errno!=OsConstants.ESRCH)throw io(observed);}
            transfer=null;return;
        }
        if((recoveredDomain!=OwnedContentJournal.LIBRARY_SERVICE && recoveredDomain!=OwnedContentJournal.UI_SERVICE && recoveredDomain!=OwnedContentJournal.LIVE_SERVICE && recoveredDomain!=OwnedContentJournal.GENERIC_SERVICE && recoveredDomain!=OwnedContentJournal.CONFIG_SERVICE
                && !OwnedContentJournal.archiveVersion(recoveredDomain))
                || (worker.kind!=OwnedContentJournal.WorkerKind.RASTER && worker.kind!=OwnedContentJournal.WorkerKind.PIXELS))
            throw new IOException("External worker retirement unknown");
        if(raster!=null) {
            raster.proveRetired(worker,current);
            raster.closePayloadParcels(); // Original owner thread; scrub/close before releasing worker pins.
            raster=null;return;
        }
        // Startup only: v8 registered the exact filtered worker durably before any input.
        // The old storage owner is separately reconciled before namespace cleanup. Never
        // bind a replacement to infer retirement, or guess an unresolved SPAWN_PENDING PID.
        if(worker.pid<1 || worker.pid>Integer.MAX_VALUE || worker.startTicks<1)
            throw new IOException("Unresolved raster spawn");
        try { Os.kill((int)worker.pid,0); throw new IOException("Prior raster PID occupied"); }
        catch(ErrnoException observed) {
            if(observed.errno!=OsConstants.ESRCH)throw io(observed);
        }
    }
    @Override public void proveUiRetirement(OwnedContentJournal.UiHolder holder,
            OwnedContentJournal.ProcessIdentity current) throws IOException {
        OwnedContentFdGuard.requireAdmitted();final var actual=processIdentity();
        if(holder==null || !OwnedContentJournal.uiPolicy(holder.policy) || holder.process==null
                || holder.process.boot==null || holder.process.boot.version()!=4 || holder.process.boot.variant()!=2
                || holder.process.pid<1 || holder.process.pid>Integer.MAX_VALUE || holder.process.startTicks<1
                || current==null || !actual.boot.equals(current.boot) || actual.pid!=current.pid || actual.startTicks!=current.startTicks)
            throw new IOException("UI retirement context unavailable");
        OwnedContentRecovery.requireUiPolicyRetirement(holder,actual);
        if(!actual.boot.equals(holder.process.boot))return;
        if(holder.process.pid==actual.pid)throw new IOException("UI process remains alive");
        try {Os.kill((int)holder.process.pid,0);throw new IOException("UI PID remains occupied");}
        catch(ErrnoException observed){if(observed.errno!=OsConstants.ESRCH)throw io(observed);}
        if(!actual.boot.equals(processIdentity().boot))throw new IOException("UI retirement boot raced");
    }
    @Override public void closeNamespace() throws IOException {
        // Store has already committed a proven-empty terminal generation. No old token can mutate it.
        if (mutex == null || mutexChannel == null) throw new IOException("Unknown mutex ownership");
        mutex.release(); mutexChannel.close();
        if (mutex.isValid() || mutexChannel.isOpen()) throw new IOException("Mutex retirement uncertain");
        mutex = null; mutexChannel = null;
        synchronized (CLAIMED) { CLAIMED.remove(root.getPath()); }
    }
    private static byte[] hashOwned(File file, StructStat expected) throws IOException {
        FileDescriptor fd = null;
        try {
            fd = Os.open(file.getPath(), OsConstants.O_RDONLY | closeOnExecFlag() | OsConstants.O_NOFOLLOW, 0);
            final var info = Os.fstat(fd); regular(info); same(expected, info);
            if (info.st_size != expected.st_size) throw new IOException("Payload size changed");
            final var hash = OwnedContentJournal.sha256(); final var buffer = new byte[65536];
            long consumed = 0;
            while (consumed < info.st_size) {
                final int count = Os.read(fd, buffer, 0, (int) Math.min(buffer.length, info.st_size - consumed));
                if (count <= 0) throw new IOException("Truncated payload"); hash.update(buffer, 0, count); consumed += count;
            }
            final var after = Os.fstat(fd); same(info, after);
            if (after.st_size != info.st_size) throw new IOException("Payload changed");
            return hash.digest();
        } catch (ErrnoException failure) { throw io(failure); }
        finally { if (fd != null) close(fd); }
    }
    @Override public boolean initialize() throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        synchronized (CLAIMED) {
            if (!CLAIMED.add(root.getPath())) throw new IOException("Owned namespace already claimed in this process");
        }
        // Preserve a failed claim for this process. Retrying initialization cannot make uncertain files disappear.
        boolean fresh = false;
        try {
            final var parentStat = Os.lstat(parent.getPath()); directory(parentStat);
            try { Os.mkdir(root.getPath(), 0700); fresh = true; }
            catch (ErrnoException existing) { if (existing.errno != OsConstants.EEXIST) throw existing; }
            final var info = Os.lstat(root.getPath()); directory(info);
            rootDevice = info.st_dev; rootInode = info.st_ino;
            final var lock = new File(root, "mutex");
            if (fresh) {
                try (final var created = create(lock, 0)) { created.force(); }
                force(parent); forceDirectory();
            }
            final var lockStat = Os.lstat(lock.getPath()); regular(lockStat);
            if (lockStat.st_size != 0) throw new IOException("Invalid owned mutex");
            mutexChannel = FileChannel.open(lock.toPath(), StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            try { mutex = mutexChannel.tryLock(); }
            catch (OverlappingFileLockException busy) { throw new IOException("Owned metadata busy", busy); }
            if (mutex == null) throw new IOException("Owned metadata busy");
            final var after = Os.lstat(lock.getPath()); regular(after);
            same(lockStat, after);
            if (after.st_size != 0) throw new IOException("Invalid owned mutex");
            return fresh;
        } catch (ErrnoException failure) { throw io(failure); }
    }
    @Override public byte[] readCurrent() throws IOException {
        checkRoot();
        final var bytes=readOwned(new File(root,"current"),OwnedContentJournal.UI_MAX_BYTES);
        recoveredDomain=OwnedContentJournal.decode(bytes).version;
        return bytes;
    }
    @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
        checkRoot();
        try (final var paths = java.nio.file.Files.newDirectoryStream(root.toPath())) {
            int count = 0;
            for (final var path : paths) {
                if (++count > OwnedContentLedger.ALLOCATION_LIMIT + 3)
                    throw new IOException("Unknown owned namespace inventory");
                final String name = path.getFileName().toString();
                final var info = Os.lstat(path.toString()); regular(info);
                if (name.equals("mutex")) {
                    if (info.st_size != 0) throw new IOException("Invalid owned mutex");
                } else if (name.equals("current") || name.equals("next")) {
                    if (info.st_size > OwnedContentJournal.UI_MAX_BYTES) throw new IOException("Oversized owned journal");
                } else {
                    if (!name.matches("p-[0-9a-f]{16}")) throw new IOException("Unknown owned member");
                    final long id;
                    try { id = Long.parseLong(name.substring(2), 16); }
                    catch (NumberFormatException failure) { throw new IOException("Unknown owned identity", failure); }
                    if (!allocations.contains(id)) throw new IOException("Unjournaled owned member");
                }
            }
        } catch (ErrnoException failure) { throw io(failure); }
    }
    @Override public OwnedContentStore.Handle createNext() throws IOException {
        checkRoot(); return create(new File(root, "next"), OwnedContentJournal.UI_MAX_BYTES);
    }
    @Override public void replaceCurrent() throws IOException {
        checkRoot();
        try {
            Os.rename(new File(root,"next").getPath(),new File(root,"current").getPath());
            recoveredDomain=OwnedContentJournal.CONFIG_SERVICE;
        }
        catch (ErrnoException failure) { throw io(failure); }
    }
    @Override public void forceDirectory() throws IOException { checkRoot(); force(root); }
    @Override public OwnedContentStore.Handle createPayload(long allocation) throws IOException {
        return createPayload(allocation,OwnedContentLedger.PENDING_LIMIT);
    }
    @Override public OwnedContentStore.Handle createPayload(long allocation,long maximum)throws IOException {
        if(maximum<0 || maximum>crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES)throw new IOException("Invalid journaled payload ceiling");
        checkRoot();return create(member(allocation),maximum);
    }
    @Override public OwnedContentStore.ReadHandle openPayload(long allocation) throws IOException {
        checkRoot(); final var file = member(allocation);
        try {
            final var descriptor = Os.open(file.getPath(), OsConstants.O_RDONLY | closeOnExecFlag() | OsConstants.O_NOFOLLOW, 0);
            try { return new PrivateReadHandle(file, descriptor); }
            catch (RuntimeException | Error failure) {
                try { close(descriptor); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
                throw failure;
            }
        } catch (ErrnoException failure) { throw io(failure); }
    }
    private final class PrivateReadHandle implements OwnedContentStore.ReadHandle {
        private final File file;
        private final FileDescriptor descriptor;
        private boolean attempted, closed;
        PrivateReadHandle(File file, FileDescriptor descriptor) { this.file = file; this.descriptor = descriptor; }
        private void active() throws IOException { if (attempted) throw new IOException("Owned read descriptor retired or uncertain"); }
        @Override public int readAt(long position,byte[] bytes,int offset,int length) throws IOException {
            active();checkRoot();
            if(position<0 || length<1 || length>OwnedContentStore.SOURCE_AUTH_CHUNK
                    || offset<0 || offset>bytes.length-length)throw new IOException("Private frame bound");
            try { return Os.pread(descriptor,bytes,offset,length,position); }
            catch(ErrnoException failure){throw io(failure);}
        }
        @Override public int read(byte[] bytes, int offset, int length) throws IOException {
            active(); checkRoot();
            if (bytes == null || offset < 0 || length < 1 || length > OwnedContentStore.READ_CHUNK_LIMIT
                    || offset > bytes.length - length) throw new IOException("Invalid private read bound");
            try { return Os.read(descriptor, bytes, offset, length); }
            catch (ErrnoException failure) { throw io(failure); }
        }
        @Override public long[] identity() throws IOException {
            active(); checkRoot();
            try {
                final var current = Os.fstat(descriptor); regular(current);
                final var named = Os.lstat(file.getPath()); regular(named); same(current, named);
                if (current.st_size < 0 || current.st_size != named.st_size) throw new IOException("Owned read pathname changed");
                return new long[]{current.st_dev, current.st_ino, current.st_size};
            } catch (ErrnoException failure) { throw io(failure); }
        }
        @Override public void checkIdentity(long device, long inode, long length) throws IOException {
            active(); checkRoot();
            try {
                final var current=Os.fstat(descriptor); regular(current);
                final var named=Os.lstat(file.getPath()); regular(named); same(current,named);
                if(current.st_size<0 || current.st_size!=named.st_size || current.st_dev!=device
                        || current.st_ino!=inode || current.st_size!=length)
                    throw new IOException("Owned read identity or length changed");
            } catch(ErrnoException failure) { throw io(failure); }
        }
        @Override public void close() throws IOException {
            if (closed) return;
            active(); attempted = true;
            try { Os.close(descriptor); closed = true; }
            catch (ErrnoException failure) { throw io(failure); }
        }
    }
    @Override public void removePayload(long allocation, long[] identity, long maximum) throws IOException {
        checkRoot(); final var file = member(allocation);
        try {
            StructStat info;
            try { info = Os.lstat(file.getPath()); }
            catch (ErrnoException absent) {
                if (absent.errno == OsConstants.ENOENT && identity == null) return;
                throw absent;
            }
            regular(info);
            if (identity == null || info.st_dev != identity[0] || info.st_ino != identity[1] || info.st_size > maximum)
                throw new IOException("Owned member identity or bound changed");
            Os.remove(file.getPath());
        } catch (ErrnoException failure) { throw io(failure); }
    }
    private File member(long id) throws IOException {
        if (id <= 0) throw new IOException("Invalid owned identity");
        return new File(root, "p-" + String.format(java.util.Locale.ROOT, "%016x", id));
    }
    private void checkRoot() throws IOException {
        OwnedContentFdGuard.requireAdmitted();
        try {
            final var info = Os.lstat(root.getPath()); directory(info);
            if (info.st_dev != rootDevice || info.st_ino != rootInode) throw new IOException("Owned root changed");
        } catch (ErrnoException failure) { throw io(failure); }
    }
    private static PrivateHandle create(File file, long limit) throws IOException {
        try {
            final var descriptor = Os.open(file.getPath(), OsConstants.O_WRONLY | OsConstants.O_CREAT
                    | OsConstants.O_EXCL | closeOnExecFlag() | OsConstants.O_NOFOLLOW, 0600);
            try { return new PrivateHandle(descriptor, limit); }
            catch (RuntimeException | Error failure) {
                try { close(descriptor); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
                throw failure;
            }
        } catch (ErrnoException failure) { throw io(failure); }
    }
    private static final class PrivateHandle implements OwnedContentStore.Handle {
        private final FileDescriptor descriptor;
        private final long limit;
        private long written;
        private boolean closeAttempted, closed;
        PrivateHandle(FileDescriptor descriptor, long limit) { this.descriptor = descriptor; this.limit = limit; }
        private void active() throws IOException { if (closeAttempted) throw new IOException("Owned descriptor retired or uncertain"); }
        @Override public int write(byte[] bytes, int offset, int length) throws IOException {
            active();
            if (length < 0 || length > limit - written) throw new IOException("Owned file ceiling");
            try {
                final int count = Os.write(descriptor, bytes, offset, length);
                if (count <= 0 || count > length) throw new IOException("Invalid owned OS write");
                written += count; return count;
            } catch (ErrnoException failure) { throw io(failure); }
        }
        @Override public long[] identity() throws IOException {
            active();
            try { final var info = Os.fstat(descriptor); regular(info); return new long[]{info.st_dev, info.st_ino}; }
            catch (ErrnoException failure) { throw io(failure); }
        }
        @Override public void force() throws IOException {
            active(); try { Os.fsync(descriptor); } catch (ErrnoException failure) { throw io(failure); }
        }
        @Override public void close() throws IOException {
            if (closed) return;
            active(); closeAttempted = true;
            try { Os.close(descriptor); closed = true; } catch (ErrnoException failure) { throw io(failure); }
        }
    }
    private static byte[] readOwned(File file, int maximum) throws IOException {
        FileDescriptor fd = null;
        try {
            fd = Os.open(file.getPath(), OsConstants.O_RDONLY | closeOnExecFlag() | OsConstants.O_NOFOLLOW, 0);
            final var info = Os.fstat(fd); regular(info);
            if (info.st_size < 0 || info.st_size > maximum) throw new IOException("Owned file ceiling");
            final var bytes = new byte[(int) info.st_size]; int offset = 0;
            while (offset < bytes.length) {
                final int count = Os.read(fd, bytes, offset, bytes.length - offset);
                if (count <= 0) throw new IOException("Truncated owned journal"); offset += count;
            }
            final var after = Os.fstat(fd); same(info, after);
            if (after.st_size != info.st_size) throw new IOException("Owned journal changed");
            return bytes;
        } catch (ErrnoException failure) { throw io(failure); }
        finally { if (fd != null) close(fd); }
    }
    private static byte[] readSmall(File file, int maximum) throws IOException {
        // proc files often report size zero: bound the actual read, never allocate from stat size.
        try (final var input = new java.io.FileInputStream(file)) {
            final var bytes = new byte[maximum + 1]; int count = 0;
            while (count < bytes.length) {
                final int n = input.read(bytes, count, bytes.length - count);
                if (n < 0) break; if (n == 0) throw new IOException("Unknown proc read"); count += n;
            }
            if (count == 0 || count > maximum) throw new IOException("Unknown proc bound");
            return java.util.Arrays.copyOf(bytes, count);
        }
    }
    private static void force(File directory) throws IOException {
        FileDescriptor fd = null;
        try {
            final var before = Os.lstat(directory.getPath()); directory(before);
            fd = Os.open(directory.getPath(), OsConstants.O_RDONLY
                    | closeOnExecFlag() | OsConstants.O_NOFOLLOW, 0);
            final var opened = Os.fstat(fd); directory(opened); same(before, opened);
            Os.fsync(fd);
        } catch (ErrnoException failure) { throw io(failure); }
        finally { if (fd != null) close(fd); }
    }
    private static int closeOnExecFlag() throws IOException {
        return OwnedContentFdGuard.atomicCloseOnExecFlag();
    }
    private static void close(FileDescriptor fd) throws IOException {
        try { Os.close(fd); } catch (ErrnoException failure) { throw io(failure); }
    }
    private static void directory(StructStat info) throws IOException {
        if (!OsConstants.S_ISDIR(info.st_mode) || info.st_uid != Process.myUid()) throw new IOException("Unknown owned directory");
    }
    private static void regular(StructStat info) throws IOException {
        if (!OsConstants.S_ISREG(info.st_mode) || info.st_uid != Process.myUid() || info.st_nlink != 1)
            throw new IOException("Unknown owned file");
    }
    private static void same(StructStat first, StructStat next) throws IOException {
        if (first.st_dev != next.st_dev || first.st_ino != next.st_ino) throw new IOException("Owned identity changed");
    }
    private static IOException io(ErrnoException failure) { return new IOException("Owned filesystem operation failed", failure); }
}
