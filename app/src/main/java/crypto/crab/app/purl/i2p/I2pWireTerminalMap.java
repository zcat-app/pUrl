package crypto.crab.app.purl.i2p;

import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.UUID;

/** One anonymous-after-unlink advisory record. Not router state or writer/retirement authority. */
final class I2pWireTerminalMap implements AutoCloseable {
    private final ParcelFileDescriptor descriptor;
    private final I2pWireTerminalRecord record;
    private ByteBuffer mapped;
    private I2pWireTerminalMap(ParcelFileDescriptor descriptor, I2pWireTerminalRecord record, ByteBuffer mapped) {
        this.descriptor = descriptor; this.record = record; this.mapped = mapped;
    }
    static I2pWireTerminalMap create(Context context, I2pWireTerminalRecord record) throws IOException {
        java.io.FileDescriptor opened = null; ParcelFileDescriptor retained = null;
        final var path = new File(context.getCacheDir(), "i2p-terminal-" + UUID.randomUUID() + ".tmp");
        boolean named = false;
        try {
            opened = Os.open(path.getAbsolutePath(), OsConstants.O_CREAT | OsConstants.O_EXCL | OsConstants.O_RDWR
                    | I2pFdGuard.atomicCloseOnExecFlag() | OsConstants.O_NOFOLLOW, 0600); named = true;
            Os.fchmod(opened, 0600); Os.ftruncate(opened, I2pWireTerminalRecord.BYTES);
            final var before = Os.fstat(opened); require(before, 1);
            retained = ParcelFileDescriptor.dup(opened);
            Os.remove(path.getAbsolutePath()); named = false;
            final var anonymous = Os.fstat(retained.getFileDescriptor()); require(anonymous, 0);
            same(before, anonymous);
            final var map = mapOriginal(retained);
            record.initialize(map);
            final var result = new I2pWireTerminalMap(retained, record, map); retained = null; return result;
        } catch (Exception refused) { throw new IOException("Owned terminal observation unavailable", refused); }
        finally {
            if (opened != null) try { Os.close(opened); } catch (Exception ignored) { }
            if (retained != null) try { retained.close(); } catch (IOException ignored) { }
            if (named) try { Os.remove(path.getAbsolutePath()); } catch (Exception ignored) { }
        }
    }
    /** Takes ownership of the received descriptor only after existing RUN authentication. */
    static I2pWireTerminalMap receive(ParcelFileDescriptor original, I2pWireTerminalRecord record, long device, long inode,
                                      java.util.function.Consumer<String> stage) throws IOException {
        if (original == null) throw new IOException("Missing original terminal descriptor");
        try {
            stage.accept("checking-terminal-identity");
            final var identity = Os.fstat(original.getFileDescriptor());
            if (identity.st_dev != device || identity.st_ino != inode) throw new IOException("Foreign original inode");
            final var map = mapOriginal(original, stage);
            stage.accept("checking-terminal-header");
            if (!record.matchesHeader(map)) throw new IOException("Foreign terminal generation");
            for (int i = I2pWireTerminalRecord.HEADER_BYTES; i < I2pWireTerminalRecord.BYTES; i++)
                if (map.get(i) != 0) throw new IOException("Terminal observation already used");
            return new I2pWireTerminalMap(original, record, map);
        } catch (Exception refused) {
            try { original.close(); } catch (IOException ignored) { }
            throw new IOException("Terminal descriptor refused", refused);
        }
    }
    private static ByteBuffer mapOriginal(ParcelFileDescriptor original) throws Exception {
        return mapOriginal(original, null);
    }
    private static ByteBuffer mapOriginal(ParcelFileDescriptor original, java.util.function.Consumer<String> stage) throws Exception {
        final var before = Os.fstat(original.getFileDescriptor()); require(before, 0);
        if (stage != null) stage.accept("checking-terminal-flags");
        final byte[] flags = new byte[513]; int count = 0;
        try (final var input = new java.io.FileInputStream("/proc/self/fdinfo/" + original.getFd())) {
            int read;
            while (count < flags.length && (read = input.read(flags, count, flags.length - count)) != -1) {
                if (read == 0) throw new IOException("Unprogressed descriptor observation");
                count += read;
            }
        }
        if (!I2pWireTerminalRecord.readWriteCloseOnExec(flags, count, I2pFdGuard.atomicCloseOnExecFlag()))
            throw new IOException("Terminal descriptor flags unavailable or not read/write close-on-exec");
        if (stage != null) stage.accept("mapping-terminal-record");
        // The original PFD stays open, so its fixed kernel alias cannot be reused.
        // READ/WRITE deliberately excludes CREATE: proc's fd directory is not writable.
        try (final var channel = FileChannel.open(java.nio.file.Path.of("/proc/self/fd/" + original.getFd()),
                java.nio.file.StandardOpenOption.READ, java.nio.file.StandardOpenOption.WRITE)) {
            if (channel.size() != I2pWireTerminalRecord.BYTES) throw new IOException("Terminal mapping size changed");
            final var mapped = channel.map(FileChannel.MapMode.READ_WRITE, 0, I2pWireTerminalRecord.BYTES);
            final var retained = Os.fstat(original.getFileDescriptor());
            require(retained, 0); same(before, retained);
            if (channel.size() != I2pWireTerminalRecord.BYTES) throw new IOException("Terminal mapping size changed");
            return mapped;
        }
    }
    private static void require(StructStat value, long links) throws IOException {
        if (!OsConstants.S_ISREG(value.st_mode) || (value.st_mode & 07777) != 0600
                || value.st_uid != Process.myUid() || value.st_nlink != links
                || value.st_size != I2pWireTerminalRecord.BYTES)
            throw new IOException("Unowned terminal inode");
    }
    private static void same(StructStat first, StructStat second) throws IOException {
        if (first.st_dev != second.st_dev || first.st_ino != second.st_ino || first.st_uid != second.st_uid
                || first.st_mode != second.st_mode || first.st_gid != second.st_gid || first.st_size != second.st_size)
            throw new IOException("Terminal inode replaced");
    }
    void putRun(android.os.Bundle data) throws IOException {
        try {
            final var identity = Os.fstat(descriptor.getFileDescriptor()); require(identity, 0);
            data.putLong("terminalDevice", identity.st_dev); data.putLong("terminalInode", identity.st_ino);
            data.putParcelable("terminalRecord", ParcelFileDescriptor.dup(descriptor.getFileDescriptor()));
        } catch (Exception refused) { throw new IOException("Terminal descriptor unavailable", refused); }
    }
    /** Caller has prepared this object before router work; terminal must always self-retire in finally. */
    void publish(I2pWireTerminalRecord.Reason cause) { record.publish(mapped, cause); }
    I2pWireTerminalRecord.Reason readAfterRetirement() { return mapped == null ? null : record.readAfterRetirement(mapped); }
    @Override public void close() throws IOException {
        mapped = null; descriptor.close(); // Standard mapped-buffer lifetime; no unsupported explicit unmap API.
    }
}
