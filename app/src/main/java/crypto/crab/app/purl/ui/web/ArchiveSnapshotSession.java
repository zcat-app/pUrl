package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import crypto.crab.app.purl.model.ArchiveLimits;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Process-local ownership of minted archive staging and published immutable snapshots.
 * No renderer, Activity or provider references are retained. Producers must close all
 * streams before adopting/closing their Stage; consumers release a Lease only after
 * their renderer is destroyed. Neither handle may be inferred from a saved pathname.
 *
 * Filesystem work is synchronous on the caller, outside the state lock. A caller must
 * schedule potentially slow operations off the UI thread. close() rejects admissions
 * immediately, then attempts eligible cleanup; completion waits for all Stage/Lease
 * releases and successful cleanup, exposed through status(). It never waits for a
 * live reader or silently forgets a failed deletion. retryCleanup() is explicit.
 *
 * The dedicated root must be a fresh exact absolute child of an existing private
 * directory, with no symlink ancestors. File identity requires nonnull fileKey;
 * unsupported filesystems fail closed. At most 16 owned/creating files and 64 reader
 * leases are admitted; failed cleanup consumes its slot until explicitly retried.
 * This is an ownership protocol for cooperating
 * app-private producers, not protection against arbitrary same-process filesystem
 * modification or a process-death restoration/namespace cleanup implementation.
 */
final class ArchiveSnapshotSession implements AutoCloseable {
    static final int FILE_LIMIT = 16, READER_LIMIT = 64;
    interface Deleter { void delete(Path path) throws IOException; }
    interface Mover { void move(Path source, Path destination) throws IOException; }

    static final class Snapshot {
        final File file;
        final String name;
        final ArchiveDocument document;
        private Snapshot(final Path path, final String name, final ArchiveDocument document) {
            this.file = path.toFile(); this.name = name; this.document = document;
        }
    }

    static final class Status {
        final boolean closed, complete, rootCleanupFailed, rootCleaning;
        final int ownedFiles, producers, readers, failedFiles, cleaningFiles;
        private Status(final boolean closed, final boolean complete, final boolean rootCleanupFailed,
                       final int ownedFiles, final int producers, final int readers,
                       final int failedFiles, final int cleaningFiles, final boolean rootCleaning) {
            this.closed = closed; this.complete = complete; this.rootCleanupFailed = rootCleanupFailed;
            this.ownedFiles = ownedFiles; this.producers = producers; this.readers = readers;
            this.failedFiles = failedFiles; this.cleaningFiles = cleaningFiles; this.rootCleaning = rootCleaning;
        }
    }

    final class Stage implements AutoCloseable {
        private final Entry entry;
        private boolean released;
        private Stage(final Entry entry) { this.entry = entry; }
        File file() { return entry.stageFile; }
        @Override public void close() {
            synchronized (lock) {
                if (released) return;
                released = true; entry.producer = false; entry.retired = true;
            }
            cleanup(false);
        }
    }

    final class Lease implements AutoCloseable {
        private final Entry entry;
        private final Snapshot snapshot;
        private boolean released;
        private Lease(final Entry entry) { this.entry = entry; this.snapshot = entry.snapshot; }
        Snapshot snapshot() { return snapshot; }
        @Override public void close() {
            synchronized (lock) {
                if (released) return;
                released = true;
                if (entry.readers <= 0) throw new IllegalStateException("Archive reader ownership lost");
                entry.readers--;
            }
            cleanup(false);
        }
    }

    private static final class Entry {
        final File stageFile;
        final ArchiveDiskBudget.Charge charge;
        Path path;
        Object key;
        long size;
        FileTime modified;
        Snapshot snapshot;
        int readers;
        boolean producer = true, busy, retired, cleaning;
        IOException failure;
        Entry(final Path path, ArchiveDiskBudget.Charge charge) { this.charge = charge; this.path = path; this.stageFile = path.toFile(); }
        void identity(final BasicFileAttributes attributes) throws IOException {
            key = requireKey(attributes);
            size = attributes.size(); modified = attributes.lastModifiedTime();
        }
    }

    private final Object lock = new Object();
    private final Path root;
    private final Object rootKey;
    private final Deleter deleter;
    private final Mover mover;
    private final LinkedHashMap<Path, Entry> entries = new LinkedHashMap<>();
    private Entry current;
    private boolean closed, rootDeleted, rootCleaning, publishing;
    private IOException rootFailure;
    private int creating;

    ArchiveSnapshotSession(final File freshPrivateRoot) throws IOException {
        this(freshPrivateRoot, Files::delete);
    }

    ArchiveSnapshotSession(final File freshPrivateRoot, final Deleter deleter) throws IOException {
        this(freshPrivateRoot, deleter, (source, destination) -> Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE));
    }

    ArchiveSnapshotSession(final File freshPrivateRoot, final Deleter deleter, final Mover mover) throws IOException {
        root = exactAbsolute(Objects.requireNonNull(freshPrivateRoot).toPath());
        this.deleter = Objects.requireNonNull(deleter);
        this.mover = Objects.requireNonNull(mover);
        if (root.getParent() == null) throw new IOException("Missing archive root parent");
        requireDirectoryChain(root.getParent());
        Files.createDirectory(root); // Existing/borrowed roots are never adopted.
        try {
            rootKey = requireKey(readDirectory(root));
        } catch (IOException failure) {
            try { Files.delete(root); } catch (IOException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    private final ArchiveDiskBudget localBudget = new ArchiveDiskBudget();

    Stage createStage() throws IOException {
        return createStage(ArchiveLimits.current(), localBudget);
    }

    Stage createStage(ArchiveLimits limits, ArchiveDiskBudget budget) throws IOException {
        synchronized (lock) {
            if (closed || publishing) throw new IOException("Archive session admission closed");
            if (entries.size() + creating >= FILE_LIMIT) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.STAGE_FULL);
            creating++;
        }
        Entry created = null;
        ArchiveDiskBudget.Charge charge = null;
        IOException failure = null;
        try {
            validateRoot();
            charge = budget.reserve(limits, root.toFile().getUsableSpace());
            final var path = Files.createTempFile(root, "snapshot-", ".pending");
            created = new Entry(path, charge);
            created.identity(readRegular(path));
        } catch (IOException error) { failure = error; }
        catch (RuntimeException error) { failure = new IOException("Archive filesystem unavailable", error); }
        if (created == null && charge != null) charge.release();
        final Stage stage;
        synchronized (lock) {
            creating--;
            if (created != null) {
                entries.put(created.path, created);
                stage = new Stage(created);
                if (failure != null || closed) {
                    stage.released = true; created.producer = false; created.retired = true;
                    if (failure == null) failure = new IOException("Archive session closed");
                }
            } else stage = null;
        }
        cleanup(false);
        if (failure != null) throw failure;
        return stage;
    }

    /**
     * Consumes one minted Stage after all writer/parser streams close. document must
     * describe these exact bytes; this owner does not run a second parser. Snapshot
     * is immutable metadata, while acquireCurrent() supplies renderer read authority.
     */
    Snapshot adopt(final Stage stage, final String name, final ArchiveDocument document) throws IOException {
        Objects.requireNonNull(document);
        final Entry entry;
        synchronized (lock) {
            if (closed || publishing) throw new IOException("Archive session admission closed");
            entry = requireStage(stage);
            if (entry.busy) throw new IOException("Archive stage busy");
            entry.busy = true;
        }
        Path moved = null;
        BasicFileAttributes published = null;
        IOException failure = null;
        try {
            validateRoot();
            validateIdentity(entry, false);
            if (document.index.bytes < 1 || document.index.bytes > entry.charge.capacity
                    || Files.size(entry.path) != document.index.bytes)
                throw new IOException("Archive snapshot length mismatch");
            var receipt = ArchiveTransferWorker.hash(entry.stageFile, document.index.bytes);
            receipt.verify(document);
            final var destination = entry.path.resolveSibling(entry.path.getFileName()
                    + (document.format == ArchiveDocument.Format.HTML ? ".html" : ".mht"));
            Files.move(entry.path, destination); // No REPLACE_EXISTING or unknown-file deletion.
            moved = destination;
            published = readRegular(destination);
            if (published.size() != document.index.bytes || !Objects.equals(entry.key, requireKey(published)))
                throw new IOException("Archive snapshot identity changed");
        } catch (IOException error) { failure = error; }
        catch (RuntimeException error) { failure = new IOException("Archive filesystem unavailable", error); }
        final Snapshot snapshot;
        synchronized (lock) {
            if (moved != null) {
                entries.remove(entry.path); entry.path = moved; entries.put(moved, entry);
            }
            entry.busy = false;
            if (failure == null && (closed || stage.released)) failure = new IOException("Archive admission retired");
            if (failure == null) {
                entry.charge.seal(document.index.bytes);
                entry.size = published.size(); entry.modified = published.lastModifiedTime();
                entry.snapshot = new Snapshot(entry.path, name, document);
                stage.released = true; entry.producer = false;
                if (current != null) current.retired = true;
                current = entry;
                snapshot = entry.snapshot;
            } else {
                // A failed/late admission never replaces the current snapshot. A move
                // that did happen is still tracked; Stage.close retires its exact bytes.
                snapshot = null;
                if (closed || stage.released) entry.retired = true;
            }
        }
        cleanup(false);
        if (failure != null) throw failure;
        return snapshot;
    }

    Snapshot current() {
        synchronized (lock) { return closed || current == null ? null : current.snapshot; }
    }

    /** Ownership I/O after provider streams and every original reader have closed.
     * The namespace supplies a fresh name in its fixed private saved directory.
     * Claiming publication is the commit point; later retirement waits for this I/O.
     * Atomic move forbids a cross-filesystem copy or a second output producer.
     * This protocol assumes cooperating private writers, like stage adoption.
     */
    File publishCurrent(final File freshDestination) throws IOException {
        final Path destination = exactAbsolute(Objects.requireNonNull(freshDestination).toPath());
        final Entry entry;
        synchronized (lock) {
            if (closed || publishing || current == null || creating != 0) throw new IOException("Archive publication unavailable");
            for (final var owned : entries.values())
                if (owned.producer || owned.readers != 0 || owned.busy || owned.cleaning)
                    throw new IOException("Archive publication still has an original owner");
            entry = current;
            if (entry.retired || entry.failure != null) throw new IOException("Archive publication retired");
            entry.busy = true; publishing = true;
        }
        boolean published = false;
        try {
            validateRoot(); validateIdentity(entry, true);
            if (destination.getParent() == null || destination.getParent().equals(root))
                throw new IOException("Archive saved destination unavailable");
            requireDirectoryChain(destination.getParent());
            requireAbsent(destination); // Never replace an existing saved/unknown file.
            mover.move(entry.path, destination);
            published = true;
            return destination.toFile();
        } finally {
            synchronized (lock) {
                entry.busy = false; publishing = false;
                if (published) { entries.remove(entry.path); current = null; entry.charge.release(); }
            }
            cleanup(false);
        }
    }

    Lease acquireCurrent() throws IOException {
        final Entry entry;
        synchronized (lock) {
            if (closed || publishing || current == null) throw new IOException("Archive snapshot unavailable");
            int readers = 0;
            for (final var owned : entries.values()) readers += owned.readers;
            if (readers >= READER_LIMIT) throw new IOException("Archive reader limit");
            entry = current; entry.readers++;
        }
        IOException failure = null;
        try {
            validateRoot(); validateIdentity(entry, true);
        } catch (IOException error) { failure = error; }
        catch (RuntimeException error) { failure = new IOException("Archive filesystem unavailable", error); }
        final Lease lease;
        synchronized (lock) {
            if (failure == null && (closed || current != entry)) failure = new IOException("Archive reader admission retired");
            if (failure == null) lease = new Lease(entry);
            else { entry.readers--; lease = null; }
        }
        if (failure != null) { cleanup(false); throw failure; }
        return lease;
    }

    @Override public void close() {
        synchronized (lock) {
            closed = true; current = null;
            for (final var entry : entries.values()) entry.retired = true;
        }
        cleanup(false);
    }

    Status status() {
        synchronized (lock) {
            int producers = creating, readers = 0, failed = 0, cleaning = 0;
            for (final var entry : entries.values()) {
                if (entry.producer) producers++;
                readers += entry.readers;
                if (entry.failure != null) failed++;
                if (entry.cleaning) cleaning++;
            }
            return new Status(closed, closed && rootDeleted, rootFailure != null,
                    entries.size(), producers, readers, failed, cleaning, rootCleaning);
        }
    }

    /** Retry only retired exact entries and the owned empty root; never traverse it. */
    void retryCleanup() { cleanup(true); }

    private void cleanup(final boolean retryFailures) {
        final List<Entry> eligible = new ArrayList<>();
        synchronized (lock) {
            for (final var entry : entries.values()) {
                if (entry.retired && !entry.producer && !entry.busy && entry.readers == 0 && !entry.cleaning
                        && (retryFailures || entry.failure == null)) {
                    entry.cleaning = true; eligible.add(entry);
                }
            }
        }
        for (final var entry : eligible) {
            IOException failure = null;
            try {
                validateRoot();
                boolean exists = true;
                try { validateIdentity(entry, false); }
                catch (NoSuchFileException alreadyAbsent) { exists = false; }
                if (exists) { deleter.delete(entry.path); requireAbsent(entry.path); }
            } catch (IOException error) { failure = error; }
            catch (RuntimeException error) { failure = new IOException("Archive cleanup unavailable", error); }
            synchronized (lock) {
                entry.cleaning = false; entry.failure = failure;
                if (failure == null) { entries.remove(entry.path); entry.charge.release(); }
            }
        }
        final boolean deleteRoot;
        synchronized (lock) {
            deleteRoot = closed && entries.isEmpty() && creating == 0 && !rootDeleted && !rootCleaning
                    && (retryFailures || rootFailure == null);
            if (deleteRoot) rootCleaning = true;
        }
        if (!deleteRoot) return;
        IOException failure = null;
        try { validateRoot(); deleter.delete(root); requireAbsent(root); }
        catch (NoSuchFileException alreadyAbsent) { /* An absent root needs no filesystem traversal. */ }
        catch (IOException error) { failure = error; }
        catch (RuntimeException error) { failure = new IOException("Archive root cleanup unavailable", error); }
        synchronized (lock) {
            rootCleaning = false; rootFailure = failure;
            if (failure == null) rootDeleted = true;
        }
    }

    private Entry requireStage(final Stage stage) throws IOException {
        if (stage == null || stage.released || entries.get(stage.entry.path) != stage.entry
                || !stage.entry.producer || stage.entry.retired || stage.entry.snapshot != null)
            throw new IOException("Archive stage ownership unavailable");
        return stage.entry;
    }

    private void validateRoot() throws IOException {
        requireDirectoryChain(root.getParent());
        if (!Objects.equals(rootKey, requireKey(readDirectory(root))))
            throw new IOException("Archive root identity changed");
    }

    private void validateIdentity(final Entry entry, final boolean immutable) throws IOException {
        final var path = exactAbsolute(entry.path);
        if (!root.equals(path.getParent())) throw new IOException("Archive file outside owned root");
        final var attributes = readRegular(path);
        if (!Objects.equals(entry.key, requireKey(attributes))) throw new IOException("Archive file identity changed");
        if (immutable && (entry.size != attributes.size() || !entry.modified.equals(attributes.lastModifiedTime())))
            throw new IOException("Archive snapshot bytes changed");
    }

    private static void requireAbsent(final Path path) throws IOException {
        try { Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS); }
        catch (NoSuchFileException absent) { return; }
        throw new IOException("Archive cleanup did not remove owned path");
    }

    private static Path exactAbsolute(final Path path) throws IOException {
        if (!path.isAbsolute() || !path.equals(path.normalize())) throw new IOException("Archive path must be exact absolute");
        return path;
    }
    private static BasicFileAttributes readRegular(final Path path) throws IOException {
        final var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile() || attributes.isSymbolicLink()) throw new IOException("Archive file must be regular");
        return attributes;
    }
    private static BasicFileAttributes readDirectory(final Path path) throws IOException {
        final var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isDirectory() || attributes.isSymbolicLink()) throw new IOException("Archive root must be a real directory");
        return attributes;
    }
    private static void requireDirectoryChain(final Path directory) throws IOException {
        var path = directory.getRoot();
        readDirectory(path);
        for (final var part : directory) { path = path.resolve(part); readDirectory(path); }
    }
    private static Object requireKey(final BasicFileAttributes attributes) throws IOException {
        final var key = attributes.fileKey();
        if (key == null) throw new IOException("Archive file identity unavailable");
        return key;
    }
}
