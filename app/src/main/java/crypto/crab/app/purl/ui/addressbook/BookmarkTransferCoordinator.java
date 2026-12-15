package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.model.BookmarkTransferCodec;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.UrlRecordDao;

/** Application-owned operation; contains no UI references, managed Realm or queued provider jobs. */
final class BookmarkTransferCoordinator {
    enum State { IDLE, PICK_IMPORT, READING, PREVIEW, EXPORTING, REVIEW_EXPORT, PICK_EXPORT, WRITING, APPLY_PENDING, APPLYING, COMPLETE, FAILED, CANCELLED }
    enum Failure { NONE, FORMAT, STORAGE, PROVIDER, BUSY }
    private static final String PREFIX = "purl-bookmarks-";
    private static BookmarkTransferCoordinator instance;
    static synchronized BookmarkTransferCoordinator get(Context context) {
        if (instance == null) instance = new BookmarkTransferCoordinator(context.getApplicationContext());
        return instance;
    }

    // Keep only structural metadata and a bounded display label. A Throwable can carry suppressed provider or file details.
    record ExportIssue(BookmarkTransferCodec.ExportReason reason, BookmarkTransferCodec.Field field,
                       int ordinal, String label) { }

    static final class Session {
        final String token = UUID.randomUUID().toString();
        State state = State.IDLE;
        Failure failure = Failure.NONE;
        UrlRecordDao.Candidate candidate;
        ExportIssue exportIssue;
        boolean stageFailed;
        volatile boolean cancelled;
        long started;
        BookmarkTransferCodec.Document document;
        BookmarkTransferPreview preview;
        boolean[] selected;
        File stage;
        boolean legacyInvalid, refreshed;
        int added;
    }
    static final class Snapshot {
        final State state;
        final Failure failure;
        final UrlRecordDao.Candidate candidate;
        final ExportIssue exportIssue;
        final boolean stageFailed;
        final BookmarkTransferPreview preview;
        final boolean[] selected;
        final boolean legacyInvalid, refreshed, slow, busy;
        final int added;
        Snapshot(Session session, boolean busy) {
            this.busy = busy;
            candidate = session.candidate;
            exportIssue = session.exportIssue;
            stageFailed = session.stageFailed;
            state = session.state; failure = session.failure; preview = session.preview;
            selected = session.selected == null ? null : session.selected.clone();
            legacyInvalid = session.legacyInvalid; refreshed = session.refreshed; added = session.added;
            slow = System.nanoTime() - session.started > TimeUnit.SECONDS.toNanos(30);
        }
    }

    private final Context context;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> {
                final var thread = new Thread(task, "purl-bookmark-transfer"); thread.setDaemon(true); return thread;
            });
    private Session current;
    private boolean busy;
    private Thread worker;
    private Session workerSession;

    private BookmarkTransferCoordinator(Context context) { this.context = context; }
    synchronized Session create() {
        if (current != null) cancel(current.token);
        current = new Session();
        if (busy) { current.state = State.FAILED; current.failure = Failure.BUSY; }
        return current;
    }
    synchronized boolean exists(String token) { return current != null && current.token.equals(token); }
    synchronized Snapshot snapshot(String token) { return exists(token) ? new Snapshot(current, busy) : null; }

    synchronized boolean chooseImport(String token) {
        if (!ready(token)) return false;
        clear(current); current.state = State.PICK_IMPORT; return true;
    }
    synchronized boolean export(String token) {
        if (!ready(token)) return false;
        final var session = current; clear(session); session.state = State.EXPORTING;
        return submit(session, () -> {
            final String[] label = {""};
            try {
                cleanupOld(session); check(session); session.stage = stage();
                final UrlRecordDao.Candidate candidate;
                try (final var output = new FileOutputStream(session.stage);
                     final var writer = BookmarkTransferCodec.writer(output)) {
                    candidate = UrlRecordDao.stageExport(writer, value -> label[0] = value);
                }
                synchronized (this) {
                    check(session);
                    session.candidate = candidate;
                    session.legacyInvalid = candidate.legacyInvalid();
                    session.state = candidate.omissions().isEmpty() ? State.PICK_EXPORT : State.REVIEW_EXPORT;
                }
            } catch (AddressBookException failure) { fail(session, Failure.STORAGE); }
            catch (BookmarkTransferCodec.ExportFailure failure) {
                failExport(session, new ExportIssue(failure.reason, failure.field, failure.ordinal, label[0]));
            } catch (IOException | java.nio.file.DirectoryIteratorException | SecurityException failure) {
                failExport(session, null);
            }
        });
    }
    synchronized boolean consent(String token, UrlRecordDao.Candidate candidate) {
        if (!reviewing(token, candidate) || candidate.included() == 0) return false;
        current.state = State.PICK_EXPORT;
        return true;
    }

    synchronized boolean abandonToEdit(String token, UrlRecordDao.Candidate candidate) {
        if (!reviewing(token, candidate)) return false;
        cancel(token);
        return true;
    }

    private boolean reviewing(String token, UrlRecordDao.Candidate candidate) {
        return exists(token) && current.state == State.REVIEW_EXPORT && candidate != null
                && current.candidate == candidate && !current.cancelled;
    }

    synchronized boolean read(String token, Uri source) {
        if (!exists(token) || current.state != State.PICK_IMPORT || source == null) return false;
        final var session = current; session.state = State.READING;
        return submit(session, () -> {
            try {
                cleanupOld(session); check(session); session.stage = stage();
                copy(session, () -> context.getContentResolver().openInputStream(source),
                        () -> new FileOutputStream(session.stage));
                check(session);
                final BookmarkTransferCodec.Document document;
                try (final var input = new FileInputStream(session.stage)) {
                    try { document = BookmarkTransferCodec.read(input); }
                    catch (IOException invalid) { throw new FormatFailure(); }
                }
                check(session);
                final var preview = analyze(document);
                synchronized (this) {
                    check(session); session.document = document; installPreview(session, preview, null);
                }
                deleteStage(session);
            } catch (FormatFailure failure) { fail(session, Failure.FORMAT); }
            catch (AddressBookException failure) { fail(session, Failure.STORAGE); }
            catch (IOException failure) { fail(session, Failure.PROVIDER); }
            catch (RuntimeException failure) { fail(session, Failure.PROVIDER); }
        });
    }
    synchronized boolean write(String token, Uri destination) {
        if (!exists(token) || current.state != State.PICK_EXPORT || destination == null) return false;
        final var session = current; session.state = State.WRITING;
        return submit(session, () -> {
            try {
                copy(session, () -> new FileInputStream(session.stage),
                        () -> context.getContentResolver().openOutputStream(destination, "w"));
                check(session); publish(session, State.COMPLETE, Failure.NONE);
            } catch (IOException failure) { fail(session, Failure.PROVIDER); }
            catch (RuntimeException failure) { fail(session, Failure.PROVIDER); }
            finally { deleteStage(session); }
        });
    }
    synchronized void select(String token, int row, boolean selected) {
        if (exists(token) && current.state == State.PREVIEW && row >= 0 && row < current.selected.length
                && current.preview.statuses.get(row) == BookmarkTransferPreview.Status.NEW)
            current.selected[row] = selected;
    }
    synchronized boolean apply(String token) {
        if (!exists(token) || current.state != State.PREVIEW || busy) return false;
        final var session = current;
        final var rows = new ArrayList<crypto.crab.app.purl.model.BookmarkTransferRecord>();
        final var eligible = new java.util.HashSet<String>();
        for (int i = 0; i < session.selected.length; i++) {
            if (session.preview.statuses.get(i) == BookmarkTransferPreview.Status.NEW)
                eligible.add(session.preview.records.get(i).url);
            if (session.selected[i]) rows.add(session.preview.records.get(i));
        }
        if (rows.isEmpty()) return false;
        session.state = State.APPLY_PENDING;
        return submit(session, () -> {
            synchronized (this) {
                if (session.cancelled) return;
                // Transaction admission is the cutoff; pending work can still be cancelled.
                session.state = State.APPLYING;
            }
            try {
                if (UrlRecordDao.importNew(rows) == UrlRecordDao.ImportResult.CONFLICT) {
                    final var preview = new BookmarkTransferPreview(session.document.records,
                            session.document.ignoredFields, UrlRecordDao.transferOccupancy(session.document.records), session.preview);
                    synchronized (this) {
                        session.refreshed = true; installPreview(session, preview, eligible);
                    }
                } else {
                    synchronized (this) { session.added = rows.size(); }
                    publish(session, State.COMPLETE, Failure.NONE);
                }
            } catch (AddressBookException failure) {
                synchronized (this) { session.selected = new boolean[session.preview.records.size()]; }
                fail(session, Failure.STORAGE);
            }
        });
    }

    synchronized void pickerFailed(String token) {
        if (exists(token)) { current.state = State.FAILED; current.failure = Failure.PROVIDER; }
        if (exists(token) && current.stage != null && !busy) {
            final var session = current; submit(session, () -> deleteStage(session));
        }
    }

    synchronized void cancel(String token) {
        if (!exists(token) || current.state == State.APPLYING) return;
        final var session = current; session.cancelled = true; session.state = State.CANCELLED;
        session.candidate = null;
        session.document = null; session.preview = null; session.selected = null;
        if (worker != null && workerSession == session) worker.interrupt();
        if (!busy && session.stage != null) submit(session, () -> deleteStage(session));
    }
    private boolean ready(String token) {
        if (!exists(token)) return false;
        if (busy) { current.failure = Failure.BUSY; return false; }
        return current.state == State.IDLE || current.state == State.COMPLETE
                || current.state == State.FAILED || current.state == State.CANCELLED;
    }
    private void clear(Session session) {
        session.cancelled = false; session.failure = Failure.NONE; session.document = null;
        session.preview = null; session.selected = null; session.legacyInvalid = false;
        session.refreshed = false; session.added = 0;
        session.candidate = null; session.exportIssue = null; session.stageFailed = false;
    }
    private synchronized boolean submit(Session session, Runnable task) {
        if (busy) { session.failure = Failure.BUSY; session.state = State.FAILED; return false; }
        busy = true; session.started = System.nanoTime();
        try {
            executor.execute(() -> {
                synchronized (this) { worker = Thread.currentThread(); workerSession = session; }
                try { task.run(); }
                finally {
                    if (session.cancelled || session.state == State.FAILED) deleteStage(session);
                    synchronized (this) { worker = null; workerSession = null; busy = false; }
                    Thread.interrupted();
                }
            });
            return true;
        } catch (RejectedExecutionException failure) {
            busy = false; session.failure = Failure.BUSY; session.state = State.FAILED; return false;
        }
    }
    private BookmarkTransferPreview analyze(BookmarkTransferCodec.Document document) {
        return new BookmarkTransferPreview(document.records, document.ignoredFields,
                UrlRecordDao.transferOccupancy(document.records));
    }
    private void installPreview(Session session, BookmarkTransferPreview preview, java.util.Set<String> eligible) {
        session.preview = preview; session.selected = new boolean[preview.records.size()];
        for (int i = 0; i < session.selected.length; i++) session.selected[i] =
                preview.statuses.get(i) == BookmarkTransferPreview.Status.NEW
                && (eligible == null || eligible.contains(preview.records.get(i).url));
        session.state = State.PREVIEW; session.failure = Failure.NONE;
    }
    private synchronized void publish(Session session, State state, Failure failure) {
        if (!session.cancelled) { session.state = state; session.failure = failure; }
    }
    private synchronized void failExport(Session session, ExportIssue issue) {
        if (session.cancelled) return;
        session.exportIssue = issue;
        session.stageFailed = issue == null;
        fail(session, session.stageFailed ? Failure.STORAGE : Failure.FORMAT);
    }
    private void fail(Session session, Failure failure) { publish(session, State.FAILED, failure); }
    private static void check(Session session) throws InterruptedIOException {
        if (session.cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Transfer cancelled");
    }
    private File stage() throws IOException { return File.createTempFile(PREFIX, ".json", context.getCacheDir()); }
    private void cleanupOld(Session session) throws IOException {
        // Count every entry, including unrelated files; glob filtering would leave enumeration unbounded.
        try (DirectoryStream<java.nio.file.Path> files = Files.newDirectoryStream(context.getCacheDir().toPath())) {
            final var iterator = files.iterator();
            int count = 0;
            while (count < 64) {
                check(session);
                if (!iterator.hasNext()) break;
                check(session);
                final var file = iterator.next(); count++;
                final var name = file.getFileName().toString();
                if (name.startsWith(PREFIX) && name.endsWith(".json")) Files.deleteIfExists(file);
            }
        }
    }
    private void deleteStage(Session session) {
        final var file = session.stage;
        if (file != null) { file.delete(); session.stage = null; }
    }
    interface Input { InputStream open() throws IOException; }
    interface Output { OutputStream open() throws IOException; }
    static void copy(Session session, Input source, Output destination) throws IOException {
        check(session);
        try (InputStream input = requireInput(source.open());
             OutputStream output = openOutput(session, destination)) {
            final var bytes = new byte[16384]; long copied = 0;
            while (true) {
                check(session); final int count = input.read(bytes); check(session);
                if (count == -1) break;
                if (count > BookmarkTransferCodec.MAX_BYTES - copied) throw new FormatFailure();
                if (count != 0) output.write(bytes, 0, count); copied += count;
            }
            check(session); output.flush();
        }
        check(session);
    }
    private static InputStream requireInput(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("No transfer input"); return stream;
    }
    private static OutputStream openOutput(Session session, Output destination) throws IOException {
        check(session); final var stream = destination.open();
        if (stream == null) throw new IOException("No transfer output"); return stream;
    }
    private static final class FormatFailure extends IOException { }
}
