package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import crypto.crab.app.purl.model.ArchiveLimits;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Process-local strong ownership registry, never an Activity/job/provider registry.
 * One candidate session per import. UI authority changes only through Ready.commit;
 * background adoption can never replace another committed owner. Committed is an
 * immutable snapshot plus an opaque process-local token, suitable for custom non-
 * configuration retention, never Bundle/path/process-death restoration.
 *
 * 16 reservations/candidates/current/retired/failed-cleanup owners are admitted in
 * total. This temporary ownership ceiling is not a saved-library quota. One finite
 * preparation slot and one coalesced cleanup slot are independent of the existing
 * provider worker. Busy work keeps its slot; no queue/replacement/per-owner threads.
 * Production construction uses two fixed single-thread executors; injected test
 * executors MUST dispatch off the calling/UI thread and accept at most our one task.
 *
 * Exported retains sealed bytes without inventing a renderer. Transfer readers use
 * the same finite preparation/cleanup owners and release ONLY after stream finally.
 * Producer.close is called ONLY in provider finally AFTER all streams/parser unwind;
 * it records release, then actual Stage.close runs on cleanup I/O. UI cancellation
 * never releases a claimed live producer. Reader.attach precedes a renderer touching
 * bytes; attached readers close ONLY after that renderer is destroyed. Unattached
 * prepared results are reclaimed on cancellation without any completion callback.
 * No callback, View, Activity, Context, URI, stream or navigation closure is stored.
 */
final class ArchiveSnapshotOwners implements AutoCloseable {
    static final int OWNER_LIMIT = 16;
    static final class Committed {
        final ArchiveSnapshotSession.Snapshot snapshot;
        private final UUID token;
        private Committed(Candidate owner, ArchiveSnapshotSession.Snapshot snapshot) {
            token = owner.token; this.snapshot = snapshot;
        }
    }
    static final class Exported {
        final ArchiveSnapshotSession.Snapshot snapshot;
        private final UUID token;
        private Exported(Candidate owner, ArchiveSnapshotSession.Snapshot snapshot) {
            token = owner.token; this.snapshot = snapshot;
        }
    }
    static final class Status {
        final int owners, retired, failures, producers, readers;
        final boolean preparationBusy, cleanupBusy, cleanupRequested, closed;
        Status(int owners, int retired, int failures, int producers, int readers,
               boolean preparationBusy, boolean cleanupBusy, boolean cleanupRequested, boolean closed) {
            this.owners = owners; this.retired = retired; this.failures = failures;
            this.producers = producers; this.readers = readers; this.preparationBusy = preparationBusy;
            this.cleanupBusy = cleanupBusy; this.cleanupRequested = cleanupRequested; this.closed = closed;
        }
    }
    static final class Candidate {
        private final UUID token = UUID.randomUUID();
        private final ArchiveSnapshotNamespace namespace;
        private ArchiveSnapshotNamespace.Entry entry;
        private ArchiveSnapshotSession.Stage stage;
        private boolean busy, retired, producerClaimed, producerReleased, publicationRequested, published, sessionClosed;
        private boolean retry, cleanupFailed;
        private boolean retainedPublicationClaimed;
        private Committed receipt;
        private Exported exported;
        private IOException failure;
        private Ready ready;
        private final List<Reader> readers = new ArrayList<>();
        private Candidate(ArchiveSnapshotNamespace namespace) { this.namespace = namespace; }
    }
    final class Producer implements AutoCloseable {
        private final Candidate owner;
        private Producer(Candidate owner) { this.owner = owner; }
        File file() { synchronized (lock) { return owner.stage.file(); } }
        /** All writing/parser streams must already be closed. Rejection never queues/replays. */
        boolean prepare(String name, ArchiveDocument document) {
            if (document == null) throw new NullPointerException("document");
            synchronized (lock) {
                if (owner.producerReleased || owner.publicationRequested) return false;
            }
            return submit(owner, () -> {
                ArchiveSnapshotSession.Snapshot snapshot = owner.entry.session.adopt(owner.stage, name, document);
                ArchiveSnapshotSession.Lease lease = owner.entry.session.acquireCurrent();
                synchronized (lock) {
                    Reader reader = new Reader(owner, lease);
                    owner.readers.add(reader);
                    owner.ready = new Ready(owner, snapshot, reader);
                }
            }, true);
        }
        @Override public void close() {
            synchronized (lock) {
                if (owner.producerReleased) return;
                owner.producerReleased = true;
                // Closing without a submitted publication retires an unfinished candidate.
                if (!owner.publicationRequested) owner.retired = true;
            }
            requestCleanup();
        }
    }
    final class Reader implements AutoCloseable {
        private final Candidate owner;
        private final ArchiveSnapshotSession.Lease lease;
        private final boolean transfer;
        private boolean attached, released, cleaning, done;
        private Reader(Candidate owner, ArchiveSnapshotSession.Lease lease) { this(owner, lease, false); }
        private Reader(Candidate owner, ArchiveSnapshotSession.Lease lease, boolean transfer) {
            this.owner = owner; this.lease = lease; this.transfer = transfer;
        }
        ArchiveSnapshotSession.Snapshot snapshot() { return lease.snapshot(); }
        /** One renderer may attach once, before any loadLocalFile attempt. */
        boolean attach() {
            return claim(false);
        }
        /** Provider worker, before opening any stream. Close only after actual I/O finally. */
        boolean claimTransfer() {
            return claim(true);
        }
        private boolean claim(boolean forTransfer) {
            synchronized (lock) {
                if (transfer != forTransfer || !live(owner) || released || attached) return false;
                attached = true; return true;
            }
        }
        @Override public void close() {
            synchronized (lock) { if (released) return; released = true; }
            requestCleanup();
        }
    }
    final class Ready implements AutoCloseable {
        final ArchiveSnapshotSession.Snapshot snapshot;
        final Reader reader;
        private final Candidate owner;
        private boolean consumed;
        private Ready(Candidate owner, ArchiveSnapshotSession.Snapshot snapshot, Reader reader) {
            this.owner = owner; this.snapshot = snapshot; this.reader = reader;
        }
        /** UI only after accepted local load issuance. Previous owner is retired explicitly. */
        Committed commit() throws IOException {
            synchronized (lock) {
                if (consumed || owner.ready != this || !live(owner) || !reader.attached || reader.released)
                    throw new IOException("Archive ready authority stale");
                consumed = true; owner.ready = null; owner.published = true;
                owner.receipt = new Committed(owner, snapshot); return owner.receipt;
            }
        }
        /** Publish sealed bytes for a picker/transfer, without issuing a renderer load. */
        Exported sealForExport() throws IOException {
            final Exported result;
            synchronized (lock) {
                if (consumed || owner.ready != this || !live(owner) || reader.attached || reader.released)
                    throw new IOException("Archive export authority stale");
                consumed = true; owner.ready = null; owner.published = true;
                reader.released = true; // This prepared renderer never touched the bytes.
                result = owner.exported = new Exported(owner, snapshot);
            }
            requestCleanup();
            return result;
        }
        @Override public void close() {
            synchronized (lock) {
                if (consumed) return;
                consumed = true; owner.retired = true; owner.ready = null;
            }
            requestCleanup();
        }
    }
    final class ReadRequest implements AutoCloseable {
        private final Candidate owner;
        private Reader reader;
        private boolean cancelled, taken, finished;
        private IOException failure;
        private ReadRequest(Candidate owner) { this.owner = owner; }
        /** Poll on UI; result absent until preparation completed, never blocks or does I/O. */
        Reader take() {
            synchronized (lock) {
                if (!finished || cancelled || taken || !live(owner)) return null;
                taken = true; return reader;
            }
        }
        /** Existing archive worker only; cancellation/retirement never yields a late reader. */
        Reader await() throws IOException, InterruptedException {
            synchronized (lock) {
                while (!finished && !cancelled && live(owner)) lock.wait();
                if (failure != null) throw failure;
                if (!finished || cancelled || taken || !live(owner) || reader == null)
                    throw new IOException("Archive transfer reader unavailable");
                taken = true; return reader;
            }
        }
        IOException failure() { synchronized (lock) { return failure; } }
        @Override public void close() {
            synchronized (lock) {
                if (cancelled || taken) return;
                cancelled = true;
                if (reader != null) reader.released = true;
                lock.notifyAll();
            }
            requestCleanup();
        }
    }
    @FunctionalInterface private interface Preparation { void run() throws IOException; }
    private final Object lock = new Object();
    private final LinkedHashMap<UUID, Candidate> owners = new LinkedHashMap<>();
    private final ArchiveSnapshotNamespace namespace, exportNamespace;
    private final ArchiveSnapshotSession.Deleter deleter;
    private final Executor preparation, cleanup;
    private boolean preparationBusy, cleanupBusy, cleanupRequested, scanRequested, closed;
    private ArchiveSnapshotNamespace.Scan lastScan;
    private IOException scanFailure;

    ArchiveSnapshotOwners(ArchiveSnapshotNamespace namespace) { this(namespace, java.nio.file.Files::delete); }
    ArchiveSnapshotOwners(ArchiveSnapshotNamespace namespace, ArchiveSnapshotSession.Deleter deleter) {
        this(java.util.Objects.requireNonNull(namespace), null, java.util.Objects.requireNonNull(deleter),
                executor("purl-archive-prepare"), executor("purl-archive-cleanup"));
    }
    ArchiveSnapshotOwners(ArchiveSnapshotNamespace namespace, ArchiveSnapshotNamespace exportNamespace,
                          ArchiveSnapshotSession.Deleter deleter) {
        this(validateNamespaces(namespace, exportNamespace), exportNamespace, java.util.Objects.requireNonNull(deleter),
                executor("purl-archive-prepare"), executor("purl-archive-cleanup"));
    }
    ArchiveSnapshotOwners(ArchiveSnapshotNamespace namespace, ArchiveSnapshotSession.Deleter deleter,
                          Executor preparation, Executor cleanup) {
        this(namespace, null, deleter, preparation, cleanup);
    }
    ArchiveSnapshotOwners(ArchiveSnapshotNamespace namespace, ArchiveSnapshotNamespace exportNamespace,
                          ArchiveSnapshotSession.Deleter deleter, Executor preparation, Executor cleanup) {
        this.namespace = java.util.Objects.requireNonNull(namespace);
        if (exportNamespace == namespace) throw new IllegalArgumentException("Distinct export namespace required");
        this.exportNamespace = exportNamespace;
        this.deleter = java.util.Objects.requireNonNull(deleter);
        this.preparation = java.util.Objects.requireNonNull(preparation);
        this.cleanup = java.util.Objects.requireNonNull(cleanup);
    }
    private static ArchiveSnapshotNamespace validateNamespaces(ArchiveSnapshotNamespace namespace,
                                                                ArchiveSnapshotNamespace exports) {
        java.util.Objects.requireNonNull(namespace);
        if (exports == namespace) throw new IllegalArgumentException("Distinct export namespace required");
        return namespace;
    }
    /** One mailbox per fixed worker. Registry reservations prevent a work backlog.
     * The mailbox also accepts the final-return handoff without an executor idle race.
     * No executor framework queue, replacement worker, or thread per owner exists. */
    private static final class SlotExecutor implements Executor {
        private final Object monitor = new Object();
        private Runnable pending;
        private boolean stopped;
        SlotExecutor(String name) {
            Thread worker = new Thread(() -> {
                while (true) {
                    Runnable work;
                    synchronized (monitor) {
                        while (pending == null && !stopped) {
                            try { monitor.wait(); }
                            catch (InterruptedException interrupted) { stopped = true; Thread.currentThread().interrupt(); }
                        }
                        if (pending == null && stopped) return;
                        work = pending; pending = null;
                    }
                    work.run();
                }
            }, name);
            worker.setDaemon(true); worker.start();
        }
        @Override public void execute(Runnable work) {
            synchronized (monitor) {
                if (stopped || pending != null) throw new RejectedExecutionException("Archive finite slot unavailable");
                pending = work; monitor.notifyAll();
            }
        }
        void shutdown() { synchronized (monitor) { stopped = true; monitor.notifyAll(); } }
    }
    private static Executor executor(String name) { return new SlotExecutor(name); }
    Candidate reserve() throws IOException {
        return reserve(namespace);
    }
    Candidate reserveExport() throws IOException {
        if (exportNamespace == null) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.UNAVAILABLE);
        return reserve(exportNamespace);
    }
    private Candidate reserve(ArchiveSnapshotNamespace selected) throws IOException {
        synchronized (lock) {
            if (closed) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.UNAVAILABLE);
            if (owners.size() >= OWNER_LIMIT) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.STAGE_FULL);
            Candidate candidate = new Candidate(selected); owners.put(candidate.token, candidate); return candidate;
        }
    }
    /** Nonblocking submission. False means explicit busy/stale refusal, not a queued job. */
    private static final ArchiveDiskBudget PROCESS_BUDGET = new ArchiveDiskBudget();

    boolean prepareStage(Candidate candidate) { return prepareStage(candidate, ArchiveLimits.current()); }

    boolean prepareStage(Candidate candidate, ArchiveLimits limits) {
        return prepareStageForIntake(candidate, () -> limits);
    }
    @FunctionalInterface interface Intake { ArchiveLimits snapshot() throws IOException; }

    boolean prepareStageForIntake(Candidate candidate, Intake intake) {
        synchronized (lock) { if (candidate.entry != null) return false; }
        return submit(candidate, () -> {
            final var limits = intake.snapshot();
            try {
                ArchiveSnapshotNamespace.Entry entry = candidate.namespace.createSession(deleter);
                synchronized (lock) { candidate.entry = entry; }
                if (entry.failure != null) throw entry.failure;
                ArchiveSnapshotSession.Stage stage = entry.session.createStage(limits, PROCESS_BUDGET);
                synchronized (lock) { candidate.stage = stage; }
                candidate.namespace.recordStage(entry, stage);
            } catch (ArchiveAdmissionException refusal) { throw refusal; }
            catch (IOException | RuntimeException failure) {
                throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.UNAVAILABLE, failure);
            }
        }, false);
    }
    /** Provider worker only. Waits for preparation completion, never on UI. */
    Producer awaitProducer(Candidate candidate) throws IOException, InterruptedException {
        synchronized (lock) {
            while (candidate.busy && live(candidate)) lock.wait();
            if (candidate.failure != null) throw candidate.failure;
            if (!live(candidate) || candidate.stage == null || candidate.producerClaimed)
                throw new IOException("Archive producer authority unavailable", candidate.failure);
            candidate.producerClaimed = true; return new Producer(candidate);
        }
    }
    Ready ready(Candidate candidate) {
        synchronized (lock) { return live(candidate) && !candidate.published ? candidate.ready : null; }
    }
    IOException failure(Candidate candidate) { synchronized (lock) { return candidate.failure; } }
    void cancel(Candidate candidate) {
        synchronized (lock) {
            if (owners.get(candidate.token) != candidate || candidate.published) return;
            candidate.retired = true; lock.notifyAll();
        }
        requestCleanup();
    }
    void retire(Committed committed) {
        synchronized (lock) {
            Candidate owner = owners.get(committed.token);
            if (owner == null || owner.receipt != committed) return;
            owner.retired = true; lock.notifyAll();
        }
        requestCleanup();
    }
    void retire(Exported exported) {
        synchronized (lock) {
            Candidate owner = owners.get(exported.token);
            if (owner == null || owner.exported != exported) return;
            owner.retired = true; lock.notifyAll();
        }
        requestCleanup();
    }
    /** Reconstructing renderer reads are prepared off main; absent callback cancellation is explicit. */
    ReadRequest prepareReader(Committed committed) throws IOException {
        final Candidate owner;
        synchronized (lock) {
            owner = owners.get(committed.token);
            if (owner == null || owner.receipt != committed || !owner.published || !live(owner)) throw new IOException("Archive committed owner unavailable");
        }
        return prepareReader(owner, false);
    }
    /** Exact process-local sealed receipt; no provider is reopened to reconstruct it. */
    ReadRequest prepareTransferReader(Exported exported) throws IOException {
        synchronized (lock) {
            Candidate owner = owners.get(exported.token);
            if (owner == null || owner.exported != exported || !owner.published || !live(owner))
                throw new IOException("Archive export owner unavailable");
            for (Reader reader : owner.readers)
                if (reader.transfer && !reader.done) throw new IOException("Archive export reader still owned");
            if (owner.retainedPublicationClaimed) throw new IOException("Archive publication already claimed");
            // Keep admission atomic with submit; workers dispatch off this calling thread.
            return prepareReader(owner, true);
        }
    }
    /** Existing provider worker only, after stream finally and Reader.close.
     * Waits for actual original lease cleanup; cancellation interrupts the wait.
     * This claim commits publication. Retirement cannot race the subsequent move.
     */
    File publishRetained(Exported exported) throws IOException, InterruptedException {
        final Candidate owner;
        synchronized (lock) {
            owner = owners.get(exported.token);
            if (owner == null || owner.exported != exported || owner.namespace != exportNamespace
                    || exportNamespace == null || owner.retainedPublicationClaimed)
                throw new IOException("Archive retained publication unavailable");
            while (true) {
                if (!live(owner) || owner.failure != null)
                    throw new IOException("Archive retained publication retired", owner.failure);
                if (!owner.busy && owner.producerReleased && owner.readers.isEmpty()) break;
                lock.wait();
            }
            owner.retainedPublicationClaimed = true; owner.busy = true;
        }
        try { return owner.namespace.publishRetained(owner.entry); }
        finally {
            synchronized (lock) { owner.busy = false; owner.retired = true; lock.notifyAll(); }
            requestCleanup();
        }
    }
    private ReadRequest prepareReader(Candidate owner, boolean transfer) throws IOException {
        ReadRequest request = new ReadRequest(owner);
        if (!submit(owner, () -> {
            try {
                ArchiveSnapshotSession.Lease lease = owner.entry.session.acquireCurrent();
                synchronized (lock) {
                    Reader reader = new Reader(owner, lease, transfer); owner.readers.add(reader);
                    request.reader = reader; request.finished = true;
                    if (request.cancelled) reader.released = true;
                }
            } catch (IOException failure) {
                synchronized (lock) { request.failure = failure; request.finished = true; }
            }
        }, false)) throw new IOException("Archive preparation slot busy");
        return request;
    }
    private boolean live(Candidate owner) { return !closed && owners.get(owner.token) == owner && !owner.retired; }
    private boolean submit(Candidate owner, Preparation operation, boolean publication) {
        synchronized (lock) {
            if (!live(owner) || owner.busy || preparationBusy || (publication && owner.publicationRequested)) return false;
            owner.busy = true; preparationBusy = true;
            if (publication) owner.publicationRequested = true;
        }
        try {
            preparation.execute(() -> {
                IOException failure = null;
                try { operation.run(); }
                catch (IOException error) { failure = error; }
                catch (RuntimeException error) { failure = new IOException("Archive preparation unavailable", error); }
                synchronized (lock) {
                    if (failure != null) { owner.failure = failure; owner.retired = true; }
                    owner.busy = false; preparationBusy = false; lock.notifyAll();
                }
                requestCleanup();
            });
        } catch (RejectedExecutionException reject) {
            synchronized (lock) {
                owner.busy = false; preparationBusy = false;
                if (publication) {
                    owner.publicationRequested = false;
                    if (owner.producerReleased) owner.retired = true;
                }
                lock.notifyAll();
            }
            requestCleanup();
            return false;
        }
        return true;
    }
    private void requestCleanup() {
        synchronized (lock) {
            cleanupRequested = true;
            if (cleanupBusy) return;
            cleanupBusy = true;
        }
        try { cleanup.execute(this::cleanupLoop); }
        catch (RejectedExecutionException reject) {
            synchronized (lock) { cleanupBusy = false; } // Requested remains visible for explicit kick/retry.
        }
    }
    /** Main-process startup/explicit recovery only; coalesces on the existing cleanup slot. */
    void requestAbandonedScan(boolean confirmedMainProcess) throws IOException {
        if (!confirmedMainProcess) throw new IOException("Archive cleanup requires confirmed main process");
        synchronized (lock) {
            if (closed) throw new IOException("Archive registry closed");
            scanRequested = true;
        }
        requestCleanup();
    }
    ArchiveSnapshotNamespace.Scan lastScan() { synchronized (lock) { return lastScan; } }
    IOException scanFailure() { synchronized (lock) { return scanFailure; } }
    private void cleanupLoop() {
        while (true) {
            final List<Candidate> batch;
            final boolean scan;
            synchronized (lock) {
                cleanupRequested = false; scan = scanRequested; scanRequested = false;
                batch = new ArrayList<>(owners.values());
            }
            if (scan) {
                ArchiveSnapshotNamespace.Scan result = null;
                IOException failure = null;
                try {
                    result = namespace.cleanAbandoned(true);
                    if (exportNamespace != null) {
                        final var exports = exportNamespace.cleanAbandoned(true);
                        result = new ArchiveSnapshotNamespace.Scan(result.removed + exports.removed,
                                result.preserved + exports.preserved);
                    }
                }
                catch (IOException | RuntimeException error) { failure = new IOException("Archive abandonment scan unavailable", error); }
                synchronized (lock) { lastScan = result; scanFailure = failure; }
            }
            for (Candidate owner : batch) clean(owner);
            synchronized (lock) {
                if (!cleanupRequested) { cleanupBusy = false; lock.notifyAll(); return; }
            }
        }
    }
    private void clean(Candidate owner) {
        final List<Reader> releases = new ArrayList<>();
        final ArchiveSnapshotSession.Stage stage;
        final boolean closeSession, retry;
        synchronized (lock) {
            if (owner.busy || owners.get(owner.token) != owner) return;
            for (Reader reader : owner.readers) {
                if (owner.retired && !reader.attached) reader.released = true;
                if (reader.released && !reader.cleaning && !reader.done) { reader.cleaning = true; releases.add(reader); }
            }
            stage = owner.stage != null && (owner.producerReleased || (owner.retired && !owner.producerClaimed))
                    ? owner.stage : null;
            if (stage != null) owner.stage = null;
            closeSession = owner.retired && owner.entry != null && !owner.sessionClosed;
            if (closeSession) owner.sessionClosed = true;
            retry = owner.retry; owner.retry = false;
            if (releases.isEmpty() && stage == null && !closeSession && !retry
                    && !owner.retired) return;
            // Reserve only actionable cleanup against concurrent preparation.
            owner.busy = true;
        }
        IOException failure = null;
        boolean complete = false;
        try {
            for (Reader reader : releases) reader.lease.close();
            if (stage != null) stage.close();
            if (closeSession) owner.entry.session.close();
            if (retry && owner.entry != null) owner.entry.session.retryCleanup();
            if (owner.entry == null) complete = owner.retired;
            else if (owner.entry.session.status().complete && (!owner.cleanupFailed || retry)) {
                owner.namespace.removeManifest(owner.entry); complete = true;
            }
        } catch (IOException | RuntimeException error) { failure = new IOException("Archive owner cleanup unavailable", error); }
        synchronized (lock) {
            for (Reader reader : releases) { reader.done = true; reader.cleaning = false; }
            owner.readers.removeIf(reader -> reader.done);
            owner.busy = false;
            if (failure != null) { owner.failure = failure; owner.cleanupFailed = true; }
            if (complete) owners.remove(owner.token);
            lock.notifyAll();
        }
    }
    /** Explicit retry; failed ownership is never evicted to admit a new import. */
    void retryCleanup() {
        synchronized (lock) { for (Candidate owner : owners.values()) if (owner.retired) owner.retry = true; }
        requestCleanup();
    }
    Status status() {
        synchronized (lock) {
            int retired = 0, failures = 0, producers = 0, readers = 0;
            for (Candidate owner : owners.values()) {
                if (owner.retired) retired++;
                if (owner.failure != null) failures++;
                if (owner.stage != null && !owner.producerReleased) producers++;
                readers += owner.readers.size();
                if (owner.entry != null) {
                    ArchiveSnapshotSession.Status status = owner.entry.session.status();
                    if ((status.failedFiles > 0 || status.rootCleanupFailed) && owner.failure == null) failures++;
                }
            }
            return new Status(owners.size(), retired, failures, producers, readers,
                    preparationBusy, cleanupBusy, cleanupRequested, closed);
        }
    }
    /** Logical retirement is immediate; actual files/streams/readers settle on ownership I/O. */
    @Override public void close() {
        synchronized (lock) {
            closed = true; for (Candidate owner : owners.values()) owner.retired = true; lock.notifyAll();
        }
        requestCleanup();
    }
    /** Test/process shutdown only on I/O, after all owners and slots have completed. */
    void shutdownIfComplete() throws IOException {
        synchronized (lock) {
            if (!closed || !owners.isEmpty() || preparationBusy || cleanupBusy)
                throw new IOException("Archive owners still live");
        }
        if (preparation instanceof SlotExecutor) ((SlotExecutor) preparation).shutdown();
        if (cleanup instanceof SlotExecutor) ((SlotExecutor) cleanup).shutdown();
        try { namespace.close(); }
        finally { if (exportNamespace != null) exportNamespace.close(); }
    }
}
