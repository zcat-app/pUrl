package crypto.crab.app.purl.ui.web;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Dedicated namespace under a canonical app-private parent. Call on ownership I/O, never the UI.
 * The caller must positively establish main-process identity before construction
 * or abandonment scanning. This class does not infer identity from a pathname.
 *
 * One exclusive incarnation lock remains open until process death or explicit
 * test shutdown. Startup cleanup accepts only our bounded versioned manifests,
 * exact UUID directories, recorded regular-file identities and a non-busy old
 * lock. Unknown entries, symlinks, unsupported/ambiguous fileKey representations,
 * changed identities and inaccessible locks preserve that entire incarnation.
 * No general cache sweep, recursive deletion or saved-path restoration exists.
 *
 * Durable identity deliberately requires the Unix NIO fileKey representation
 * (device/inode). Actual Android filesystem support requires supported-cell device proof;
 * unsupported providers fail closed. Cooperating app-private writers only.
 */
final class ArchiveSnapshotNamespace implements AutoCloseable {
    static final String VERSION = "archive-snapshots-v1";
    private static final String MAGIC = "purl-archive-ownership-v1";
    private static final int ENTRY_LIMIT = 64, RECORD_LIMIT = 4096;

    static final class Entry {
        final ArchiveSnapshotSession session;
        final Path root, manifest;
        final String rootKey;
        String manifestKey;
        IOException failure;
        Entry(ArchiveSnapshotSession session, Path root, Path manifest, String rootKey) {
            this.session = session; this.root = root; this.manifest = manifest; this.rootKey = rootKey;
        }
    }
    static final class Scan {
        final int removed, preserved;
        Scan(int removed, int preserved) { this.removed = removed; this.preserved = preserved; }
    }
    private static final class Record {
        final String rootKey, file, fileKey;
        Record(String rootKey, String file, String fileKey) {
            this.rootKey = rootKey; this.file = file; this.fileKey = fileKey;
        }
    }
    private final Path namespace, incarnation, lockPath;
    private final String parentKey, namespaceKey, namespaceMarkerKey, incarnationKey, lockKey;
    private final FileChannel channel;
    private final FileLock processLock;
    private volatile boolean closed;

    ArchiveSnapshotNamespace(File canonicalPrivateCache, boolean confirmedMainProcess) throws IOException {
        if (!confirmedMainProcess) throw new IOException("Archive namespace requires confirmed main process");
        Path cache = canonicalPrivateCache.toPath();
        requireExactChain(cache);
        if (!canonicalPrivateCache.equals(canonicalPrivateCache.getCanonicalFile()))
            throw new IOException("Archive cache must be canonical");
        parentKey = key(directory(cache));
        namespace = cache.resolve(VERSION);
        try {
            Files.createDirectory(namespace);
            String key = key(directory(namespace));
            writeNew(namespace.resolve(".namespace"), record(key, "", ""));
        } catch (java.nio.file.FileAlreadyExistsException existing) {
            // Existing namespace must prove exact ownership; never mint a marker in it.
        }
        namespaceKey = key(directory(namespace));
        namespaceMarkerKey = key(regular(namespace.resolve(".namespace")));
        Record marker = readRecord(namespace.resolve(".namespace"));
        if (!namespaceKey.equals(marker.rootKey) || !marker.file.isEmpty() || !marker.fileKey.isEmpty())
            throw new IOException("Archive namespace ownership unavailable");
        incarnation = namespace.resolve("incarnation-" + UUID.randomUUID());
        Files.createDirectory(incarnation);
        incarnationKey = key(directory(incarnation));
        lockPath = incarnation.resolve(".lock");
        FileChannel created = null;
        FileLock acquired = null;
        String createdKey = null;
        try {
            created = FileChannel.open(lockPath, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS);
            createdKey = key(regular(lockPath));
            writeAll(created, record(incarnationKey, ".lock", createdKey));
            created.force(true);
            acquired = created.tryLock();
            if (acquired == null) throw new IOException("Archive incarnation lock unavailable");
        } catch (IOException | RuntimeException failure) {
            if (acquired != null) acquired.release();
            if (created != null) created.close();
            // A partial incarnation remains in the dedicated namespace, fail-preserved.
            throw new IOException("Archive incarnation creation unavailable", failure);
        }
        channel = created; processLock = acquired; lockKey = createdKey;
    }

    Path incarnation() { return incarnation; }
    private void validate() throws IOException {
        if (closed || !processLock.isValid()) throw new IOException("Archive incarnation closed");
        requireExactChain(namespace.getParent());
        sameDirectory(namespace.getParent(), parentKey);
        sameDirectory(namespace, namespaceKey); sameDirectory(incarnation, incarnationKey);
        sameRegular(namespace.resolve(".namespace"), namespaceMarkerKey);
        Record marker = readRecord(namespace.resolve(".namespace"));
        if (!namespaceKey.equals(marker.rootKey) || !marker.file.isEmpty() || !marker.fileKey.isEmpty())
            throw new IOException("Archive namespace marker changed");
        sameRegular(lockPath, lockKey);
    }
    Entry createSession(ArchiveSnapshotSession.Deleter deleter) throws IOException {
        validate();
        String name = "session-" + UUID.randomUUID();
        Path root = incarnation.resolve(name);
        ArchiveSnapshotSession session = new ArchiveSnapshotSession(root.toFile(), deleter);
        Entry entry = new Entry(session, root, incarnation.resolve(name + ".owner"), key(directory(root)));
        try (FileChannel out = FileChannel.open(entry.manifest, StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            entry.manifestKey = key(regular(entry.manifest));
            writeAll(out, record(entry.rootKey, "", "")); out.force(true);
        } catch (IOException failure) {
            // Return minted ownership even if metadata writing fails. The registry
            // retires it, preserving failed root/manifest cleanup and its admission slot.
            entry.failure = failure;
        }
        return entry;
    }
    /** Persist identity before any provider receives the stage. One stage per owner. */
    void recordStage(Entry entry, ArchiveSnapshotSession.Stage stage) throws IOException {
        validate(); sameDirectory(entry.root, entry.rootKey); sameRegular(entry.manifest, entry.manifestKey);
        Path file = stage.file().toPath();
        if (!entry.root.equals(file.getParent()) || !stageName(file.getFileName().toString()))
            throw new IOException("Unexpected archive stage");
        byte[] bytes = record(entry.rootKey, file.getFileName().toString(), key(regular(file)));
        try (FileChannel out = FileChannel.open(entry.manifest, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS)) {
            sameRegular(entry.manifest, entry.manifestKey);
            out.truncate(0); writeAll(out, bytes); out.force(true);
        }
    }
    /** Exact sealed file, after actual transfer-reader cleanup. No second copy. */
    File publishRetained(Entry entry) throws IOException {
        validate();
        if (!incarnation.equals(entry.root.getParent())) throw new IOException("Foreign archive publication");
        sameDirectory(entry.root, entry.rootKey); sameRegular(entry.manifest, entry.manifestKey);
        final var snapshot = entry.session.current();
        if (snapshot == null) throw new IOException("Archive publication has no snapshot");
        final String suffix = snapshot.document.format == ArchiveDocument.Format.HTML ? ".html" : ".mht";
        final Path destination = namespace.getParent().resolve("website-" + UUID.randomUUID() + suffix);
        return entry.session.publishCurrent(destination.toFile());
    }
    /** Called only after helper completion. Failure retains registry ownership. */
    void removeManifest(Entry entry) throws IOException {
        validate();
        if (!entry.session.status().complete) throw new IOException("Archive owner still live");
        if (presentDirectory(entry.root)) throw new IOException("Archive root remains");
        try {
            regular(entry.manifest); // Missing unknown manifest is already settled, never deleted.
            if (entry.manifestKey == null) throw new IOException("Archive manifest identity unavailable");
            sameRegular(entry.manifest, entry.manifestKey); Files.delete(entry.manifest);
        }
        catch (NoSuchFileException absent) { return; }
    }

    Scan cleanAbandoned(boolean confirmedMainProcess) throws IOException {
        if (!confirmedMainProcess) throw new IOException("Archive cleanup requires confirmed main process");
        validate();
        List<Path> children = bounded(namespace);
        int removed = 0, preserved = 0;
        for (Path old : children) {
            String name = old.getFileName().toString();
            if (old.equals(incarnation) || name.equals(".namespace")) continue;
            if (!uuidName(name, "incarnation-")) { preserved++; continue; }
            try { if (cleanOld(old)) removed++; else preserved++; }
            catch (IOException | RuntimeException refuse) { preserved++; }
        }
        return new Scan(removed, preserved);
    }
    private boolean cleanOld(Path old) throws IOException {
        String oldKey = key(directory(old));
        Path oldLock = old.resolve(".lock");
        Record lockRecord = readRecord(oldLock);
        if (!oldKey.equals(lockRecord.rootKey) || !lockRecord.file.equals(".lock")
                || !key(regular(oldLock)).equals(lockRecord.fileKey)) return false;
        try (FileChannel oldChannel = FileChannel.open(oldLock, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            FileLock lock;
            try { lock = oldChannel.tryLock(); }
            catch (OverlappingFileLockException busy) { return false; }
            if (lock == null) return false;
            try {
                sameDirectory(old, oldKey); sameRegular(oldLock, lockRecord.fileKey);
                List<Path> children = bounded(old);
                List<Path> manifests = new ArrayList<>();
                for (Path child : children) {
                    String name = child.getFileName().toString();
                    if (name.equals(".lock")) continue;
                    if (name.endsWith(".owner") && uuidName(name.substring(0, name.length() - 6), "session-")) {
                        regular(child); manifests.add(child);
                    } else if (!uuidName(name, "session-") || !directory(child).isDirectory()) return false;
                }
                if (manifests.size() > ArchiveSnapshotOwners.OWNER_LIMIT) return false;
                // Preflight entire incarnation before deleting anything.
                for (Path child : children) {
                    if (uuidName(child.getFileName().toString(), "session-")
                            && !manifests.contains(old.resolve(child.getFileName() + ".owner"))) return false;
                }
                for (Path manifest : manifests) if (!verifySession(manifest, readRecord(manifest))) return false;
                for (Path manifest : manifests) {
                    String manifestKey = key(regular(manifest));
                    Record record = readRecord(manifest);
                    Path root = rootFor(manifest);
                    if (presentDirectory(root)) {
                        sameDirectory(root, record.rootKey);
                        if (!verifySession(manifest, record)) throw new IOException("Archive session changed");
                        for (Path file : bounded(root)) {
                            String name = file.getFileName().toString();
                            if (!(name.equals(record.file) || name.equals(record.file + ".html")
                                    || name.equals(record.file + ".mht"))) throw new IOException("Unknown archive entry");
                            sameRegular(file, record.fileKey); Files.delete(file);
                        }
                        sameDirectory(root, record.rootKey); Files.delete(root);
                    }
                    sameRegular(manifest, manifestKey); Files.delete(manifest);
                }
                sameRegular(oldLock, lockRecord.fileKey); Files.delete(oldLock);
                sameDirectory(old, oldKey); Files.delete(old);
                return true;
            } finally { lock.release(); }
        }
    }
    private boolean verifySession(Path manifest, Record record) throws IOException {
        Path root = rootFor(manifest);
        if (record.file.isEmpty() != record.fileKey.isEmpty()) return false;
        if (!record.file.isEmpty() && !stageName(record.file)) return false;
        if (!presentDirectory(root)) return true;
        sameDirectory(root, record.rootKey);
        List<Path> files = bounded(root);
        if (files.size() > 1) return false;
        for (Path file : files) {
            String name = file.getFileName().toString();
            if (record.file.isEmpty() || !(name.equals(record.file) || name.equals(record.file + ".html")
                    || name.equals(record.file + ".mht"))) return false;
            sameRegular(file, record.fileKey);
        }
        return true;
    }
    private static Path rootFor(Path manifest) {
        String name = manifest.getFileName().toString();
        return manifest.resolveSibling(name.substring(0, name.length() - 6));
    }
    private static boolean stageName(String value) { return value.matches("snapshot-[0-9]+\\.pending"); }
    private static boolean uuidName(String value, String prefix) {
        if (!value.startsWith(prefix)) return false;
        try { return UUID.fromString(value.substring(prefix.length())).toString().equals(value.substring(prefix.length())); }
        catch (IllegalArgumentException failure) { return false; }
    }
    private static List<Path> bounded(Path root) throws IOException {
        List<Path> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path child : stream) {
                if (result.size() >= ENTRY_LIMIT) throw new IOException("Archive enumeration bound");
                result.add(child);
            }
        }
        return result;
    }
    private static byte[] record(String rootKey, String file, String fileKey) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(MAGIC); out.writeUTF(rootKey); out.writeUTF(file); out.writeUTF(fileKey);
        }
        return bytes.toByteArray();
    }
    private static Record readRecord(Path path) throws IOException {
        String identity = key(regular(path));
        try (FileChannel input = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            sameRegular(path, identity);
            long length = input.size();
            if (length <= 0 || length > RECORD_LIMIT) throw new IOException("Archive record bound");
            ByteBuffer bytes = ByteBuffer.allocate((int) length);
            while (bytes.hasRemaining()) if (input.read(bytes) < 0) throw new IOException("Truncated archive record");
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.array()))) {
                if (!MAGIC.equals(in.readUTF())) throw new IOException("Unknown archive ownership version");
                Record record = new Record(in.readUTF(), in.readUTF(), in.readUTF());
                if (in.read() != -1) throw new IOException("Trailing archive ownership record");
                return record;
            }
        }
    }
    private static void writeNew(Path path, byte[] bytes) throws IOException {
        try (FileChannel out = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS)) { writeAll(out, bytes); out.force(true); }
    }
    private static void writeAll(FileChannel out, byte[] bytes) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) out.write(buffer);
    }
    private static boolean presentDirectory(Path path) throws IOException {
        try { directory(path); return true; }
        catch (NoSuchFileException absent) { return false; }
    }
    private static BasicFileAttributes directory(Path path) throws IOException {
        BasicFileAttributes value = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!value.isDirectory() || value.isSymbolicLink()) throw new IOException("Archive directory identity unavailable");
        return value;
    }
    private static BasicFileAttributes regular(Path path) throws IOException {
        BasicFileAttributes value = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!value.isRegularFile() || value.isSymbolicLink()) throw new IOException("Archive file identity unavailable");
        return value;
    }
    private static String key(BasicFileAttributes value) throws IOException {
        Object key = value.fileKey();
        if (key == null || !key.toString().matches("\\(dev=[0-9a-fA-Fx]+,ino=[0-9]+\\)"))
            throw new IOException("Durable archive file identity unsupported");
        return key.toString();
    }
    private static void sameDirectory(Path path, String identity) throws IOException {
        if (!Objects.equals(key(directory(path)), identity)) throw new IOException("Archive directory changed");
    }
    private static void sameRegular(Path path, String identity) throws IOException {
        if (!Objects.equals(key(regular(path)), identity)) throw new IOException("Archive file changed");
    }
    private static void requireExactChain(Path path) throws IOException {
        if (!path.isAbsolute() || !path.equals(path.normalize())) throw new IOException("Archive cache must be exact absolute");
        Path current = path.getRoot(); directory(current);
        for (Path part : path) { current = current.resolve(part); key(directory(current)); }
    }
    /** Explicit test/process shutdown only, after all producer/readers stop. No sweeping. */
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try { processLock.release(); } finally { channel.close(); }
    }
}
