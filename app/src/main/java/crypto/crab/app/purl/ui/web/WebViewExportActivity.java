package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.Manifest.permission.READ_EXTERNAL_STORAGE;
import static android.view.View.VISIBLE;
import static crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL;
import static crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_NAME;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import static crypto.crab.app.purl.utils.WebViewUtils.getExportFileName;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.Context;
import android.content.ContentResolver;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;

public abstract class WebViewExportActivity  extends TorActivity {

    private static final int PERMISSIONS_REQUEST_READ_FILE = 2;

    private Dialog dialog;
    private static final ArchiveTransferWorker ARCHIVE_WORKER = new ArchiveTransferWorker();
    private final Handler archiveHandler = new Handler(Looper.getMainLooper());
    private static volatile ArchiveSnapshotOwners snapshotOwners;
    private static boolean bootstrapSubmitted;
    private static volatile boolean bootstrapFailed;
    static volatile boolean deferArchiveAcceptanceForTests;
    static volatile boolean omitArchiveRetentionForTests;
    protected ArchiveSnapshotOwners.Committed archiveCommitted;
    private boolean archiveRetained;
    private static final String STATE_IMPORTED = "archive.hadCommittedSnapshot";
    private static final String STATE_EXPORT = "archive.hadExport";
    private PendingExport pendingExport;
    private boolean exportAgain;
    private Object captureGeneration = new Object();
    static volatile Consumer<Intent> beforeArchivePickerLaunchForTests;
    interface CaptureInvoker { void save(WebView view, String path, android.webkit.ValueCallback<String> callback); }
    static volatile CaptureInvoker archiveCaptureInvokerForTests;

    /** No renderer, route, provider URI or Activity is retained by the picker receipt. */
    private static final class PendingExport {
        final ArchiveSnapshotOwners.Exported receipt;
        final String name;
        PendingExport(ArchiveSnapshotOwners.Exported receipt, String name) { this.receipt = receipt; this.name = name; }
    }
    private static final class RetainedArchive {
        final ArchiveSnapshotOwners.Committed committed;
        final PendingExport pending;
        RetainedArchive(ArchiveSnapshotOwners.Committed committed, PendingExport pending) {
            this.committed = committed; this.pending = pending;
        }
    }

    /** App main-process bootstrap; filesystem/locking runs in the existing finite worker. */
    public static synchronized void bootstrapArchiveOwnership(Context context, boolean confirmedMainProcess) {
        if (bootstrapSubmitted || snapshotOwners != null) return;
        if (!confirmedMainProcess) return; // Never guess secondary/unknown process ownership.
        bootstrapSubmitted = true;
        final Context application = context.getApplicationContext();
        final var operation = new ArchiveTransferWorker.Operation();
        if (!ARCHIVE_WORKER.submit(operation, () -> {
            try {
                final var namespace = new ArchiveSnapshotNamespace(application.getCacheDir().getCanonicalFile(), true);
                ArchiveSnapshotNamespace exports = null;
                try {
                    final var external = application.getExternalFilesDir(null);
                    if (external == null) throw new IOException("Archive directory unavailable");
                    final var saved = new File(external, "SavedWebArchives");
                    if (!saved.isDirectory() && !saved.mkdirs()) throw new IOException("Archive directory unavailable");
                    exports = new ArchiveSnapshotNamespace(saved.getCanonicalFile(), true);
                } catch (IOException | RuntimeException unavailable) {
                    // Cache imports keep their independent availability. Export fails visibly.
                }
                final var owners = new ArchiveSnapshotOwners(namespace, exports, java.nio.file.Files::delete);
                snapshotOwners = owners;
                owners.requestAbandonedScan(true);
            } catch (IOException | RuntimeException failure) { bootstrapFailed = true; }
        })) bootstrapFailed = true;
    }
    protected final ArchiveSnapshotOwners snapshotOwners() { return snapshotOwners; }
    boolean archiveCandidateReadyForTests() {
        final var job = archiveJob;
        return job != null && !job.exporting && job.owner != null && job.owners.ready(job.owner) != null;
    }
    private ArchiveJob archiveJob;
    private boolean archiveForeground;
    private boolean archiveDestroyed;

    private static final class ArchiveJob {
        final ArchiveTransferWorker.Operation operation = new ArchiveTransferWorker.Operation();
        final boolean exporting;
        final WeakReference<WebViewExportActivity> target;
        final Object generation;
        ArchiveSnapshotOwners owners;
        ArchiveSnapshotOwners.Candidate owner;
        volatile ArchiveNativeCapture capture;
        ArchiveSnapshotOwners.Exported exported;
        Uri destination;
        String name;
        volatile String savedPath;
        boolean submitted;
        volatile boolean completed;
        volatile boolean importFailed;
        Runnable timeout; // Main-only; removed on every UI terminal transition.
        ArchiveJob(boolean exporting, WebViewExportActivity target) {
            this.exporting = exporting; this.target = new WeakReference<>(target); generation = target.captureGeneration;
        }
        void discardStage() {
            if (owners == null) return;
            if (exported != null) owners.retire(exported);
            else if (owner != null) owners.cancel(owner);
        }
    }

    protected String url;

    private ActivityResultLauncher<Intent> requestFileWriteLauncher;

    private ActivityResultLauncher<Intent> requestFileReadLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final var retained = archiveRetentionPayload(getLastCustomNonConfigurationInstance());
        if (retained instanceof RetainedArchive value && snapshotOwners != null) {
            archiveCommitted = value.committed; pendingExport = value.pending;
        }
        exportAgain = savedInstanceState != null && savedInstanceState.getBoolean(STATE_EXPORT) && pendingExport == null;

        requestFileWriteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                this::handleExportArchiveFileResult
        );

        requestFileReadLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                this::handleImportArchiveFileResult
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        archiveForeground = true;
        // Run after WebActivity has restored its route/lifecycle gates.
        archiveHandler.post(() -> {
            ArchiveJob job = archiveJob;
            if (current(job) && archiveForeground) {
                showArchiveProgress(job);
                if (job.exporting && job.destination != null && !job.submitted) submitSealedCopy(job);
                if (job.completed) new ExportCopyCompletion(job).run();
            } else if (exportAgain && !archiveDestroyed && pendingExport == null && archiveJob == null) {
                exportAgain = false; createInfoDialog(getString(R.string.archive_export_again), true);
            }
        });
    }

    @Override
    protected void onPause() {
        // A picker result may arrive before resume. A later pause of active work cancels it.
        if (archiveForeground) cancelArchiveJob(archiveJob);
        archiveForeground = false;
        super.onPause();
        resetDialog();
    }

    @Override
    protected void onDestroy() {
        archiveDestroyed = true;
        cancelArchiveJob(archiveJob);
        // WebActivity's Readers/member release follows actual renderer destruction.
        if (!archiveRetained && archiveCommitted != null && snapshotOwners != null)
            snapshotOwners.retire(archiveCommitted);
        if (!archiveRetained) retirePendingExport();
        resetDialog();
        super.onDestroy();
    }

    @Override public Object onRetainCustomNonConfigurationInstance() {
        archiveRetained = !omitArchiveRetentionForTests && (archiveCommitted != null || pendingExport != null);
        return archiveRetained ? new RetainedArchive(archiveCommitted, pendingExport) : null;
    }
    /** Specializations unwrap their composite owner without restoring any route authority. */
    protected Object archiveRetentionPayload(Object retained) { return retained; }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean(STATE_IMPORTED, archiveCommitted != null);
        state.putBoolean(STATE_EXPORT, pendingExport != null || archiveJob != null && archiveJob.exporting);
        super.onSaveInstanceState(state);
    }
    protected final boolean lostArchiveAuthority(Bundle state) {
        return archiveCommitted == null && state != null && state.getBoolean(STATE_IMPORTED);
    }

    private boolean current(ArchiveJob job) {
        return job != null && archiveJob == job && !archiveDestroyed && !job.operation.isCancelled();
    }

    private void cancelArchiveJob(ArchiveJob job) {
        if (job == null) return;
        if (job.timeout != null) archiveHandler.removeCallbacks(job.timeout);
        job.discardStage();
        if (job.capture != null) job.capture.refuseBeforeInvocation();
        job.operation.cancel();
        if (archiveJob == job) archiveJob = null;
    }

    /** New page/renderer/route invalidates capture, never already sealed local bytes. */
    protected final void invalidateArchiveCapture() {
        captureGeneration = new Object();
        if (archiveJob != null && archiveJob.exporting && archiveJob.exported == null) {
            cancelArchiveJob(archiveJob); resetDialog();
        }
    }

    private void showArchiveProgress(ArchiveJob job) {
        if (!current(job)) return;
        createInfoDialog(getString(job.exporting ? R.string.processing_mht : R.string.archive_import_progress), false);
        TextView cancel = dialog.findViewById(R.id.info_close);
        cancel.setText(R.string.archive_cancel);
        cancel.setVisibility(VISIBLE);
        cancel.setOnClickListener(view -> { cancelArchiveJob(job); resetDialog(); });
        dialog.setOnCancelListener(ignored -> cancelArchiveJob(job));
    }

    private void archiveFailed(ArchiveJob job) {
        if (current(job)) {
            cancelArchiveJob(job);
            if (archiveForeground && isSafeContext(context))
                createInfoDialog(getString(job.exporting ? R.string.archive_export_fail : R.string.archive_import_failed), true);
        } else job.discardStage();
    }

    private ArchiveJob startArchiveJob(boolean exporting) {
        if (archiveDestroyed) return null;
        if (archiveJob != null || pendingExport != null) {
            Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
            return null;
        }
        ArchiveJob job = new ArchiveJob(exporting, this);
        archiveJob = job;
        if (archiveForeground) showArchiveProgress(job);
        return job;
    }

    //----------------------------------------------------------------------------------------------

    protected boolean permitsOnlineArchiveExport() { return true; }
    protected boolean canCaptureArchive() { return getWebView() != null; }

    protected void createSaveDialog(final String url, final String title) {
        resetDialog();

        dialog = new Dialog(context);
        dialog.setTitle("Save dialog");
        dialog.setContentView(R.layout.webview_save_dialog);
        dialog.setCanceledOnTouchOutside(true);

        dialog.findViewById(R.id.dialog_add_address_book).setOnClickListener(v -> {
            resetDialog();
            final var intent = new Intent(context, AddressBookDetailActivity.class);
            intent.putExtra(EDIT_URL_DETAIL, url);
            intent.putExtra(EDIT_URL_NAME, title);
            startActivity(intent);
        });

        dialog.findViewById(R.id.dialog_add_archive_mht).setOnClickListener(v -> {
            if (!permitsOnlineArchiveExport()) {
                Toast.makeText(context, R.string.i2p_archive_unavailable, Toast.LENGTH_LONG).show(); return;
            }
            captureArchiveForExport();
        });

        dialog.findViewById(R.id.dialog_add_close).setOnClickListener(v -> {
            resetDialog();
        });

        dialog.setOnCancelListener(dialogLocal -> {
            resetDialog();
        });

        WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        dialog.getWindow().setAttributes(params);
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    protected void createInfoDialog(final String message, final boolean cancelable) {
        resetDialog();

        dialog = new Dialog(context);
        dialog.setTitle("Processing dialog");
        dialog.setContentView(R.layout.webview_info_dialog);
        dialog.setCanceledOnTouchOutside(cancelable);

        if (cancelable) {
            dialog.setOnCancelListener(dialogLocal -> {
                resetDialog();
            });

            final var closeView = dialog.findViewById(R.id.info_close);
            closeView.setVisibility(VISIBLE);
            closeView.setOnClickListener(v -> {
                resetDialog();
            });
        }

        TextView info = dialog.findViewById(R.id.info_label);
        info.setText(message);

        WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        dialog.getWindow().setAttributes(params);
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    protected void resetDialog() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    //----------------------------------------------------------------------------------------------

    private void retirePendingExport() {
        final var pending = pendingExport; pendingExport = null;
        if (pending != null && snapshotOwners != null) snapshotOwners.retire(pending.receipt);
    }

    private void handleExportArchiveFileResult(ActivityResult result) {
        final var pending = pendingExport; pendingExport = null; // Consume before any external I/O.
        if (pending == null) return; // Stale/process-loss result cannot capture or open a provider.
        final Uri destination = result.getResultCode() == Activity.RESULT_OK && result.getData() != null
                ? result.getData().getData() : null;
        if (destination == null || archiveDestroyed) {
            snapshotOwners.retire(pending.receipt); return;
        }
        final var job = startArchiveJob(true);
        if (job == null) { snapshotOwners.retire(pending.receipt); return; }
        job.owners = snapshotOwners; job.exported = pending.receipt; job.name = pending.name; job.destination = destination;
        // Result delivery can precede resume. It grants no background provider open.
        if (archiveForeground) submitSealedCopy(job);
    }

    /** Capture is the user's Save action. Only its sealed result can launch SAF. */
    protected final void captureArchiveForExport() {
        if (!permitsOnlineArchiveExport()) {
            Toast.makeText(context, R.string.i2p_archive_unavailable, Toast.LENGTH_LONG).show(); return;
        }
        if (!archiveForeground || !canCaptureArchive()) {
            Toast.makeText(context, R.string.archive_display_failed, Toast.LENGTH_LONG).show(); return;
        }
        final var owners = snapshotOwners;
        if (owners == null) { Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show(); return; }
        final var job = startArchiveJob(true); if (job == null) return;
        exportAgain = false; job.owners = owners; job.name = getExportFileName(getWebView().getUrl(), "mht");
        try {
            job.owner = owners.reserveExport();
            if (!owners.prepareStage(job.owner)) throw new IOException("Archive preparation busy");
        } catch (IOException unavailable) { archiveFailed(job); return; }
        if (!ARCHIVE_WORKER.submit(job.operation, new CaptureWork(job))) {
            cancelArchiveJob(job); resetDialog(); Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
        } else {
            job.timeout = new CaptureDeadline(job); archiveHandler.postDelayed(job.timeout, 30_000);
        }
    }

    private static final class CaptureDeadline implements Runnable {
        final ArchiveJob job;
        CaptureDeadline(ArchiveJob job) { this.job = job; }
        @Override public void run() {
            final var activity = job.target.get();
            if (activity != null && activity.current(job) && job.exported == null)
                activity.archiveFailed(job); // Logical refusal only; original worker/producer stay charged.
        }
    }

    private static final class CaptureWork implements Runnable {
        final ArchiveJob job;
        CaptureWork(ArchiveJob job) { this.job = job; }
        @Override public void run() {
            ArchiveSnapshotOwners.Producer producer = null;
            try {
                job.operation.check(); producer = job.owners.awaitProducer(job.owner);
                final File stage = producer.file();
                final var capture = new ArchiveNativeCapture(stage, ArchiveDocument.INPUT_LIMIT, job.operation::isCancelled);
                job.capture = capture;
                new Handler(Looper.getMainLooper()).post(new CaptureDispatch(job, capture));
                capture.collect(); // Actual callback/FD/EOF retirement; no timeout refund.
                job.operation.check();
                final ArchiveDocument document;
                try (final var input = new FileInputStream(stage)) {
                    document = ArchiveDocument.read(input, job.operation::isCancelled);
                }
                if (document.format != ArchiveDocument.Format.MHT) throw new IOException("Native archive format unavailable");
                job.operation.check();
                if (!producer.prepare(job.name, document)) throw new IOException("Archive publication busy");
            } catch (Exception failure) { job.importFailed = true; job.discardStage(); }
            finally {
                // collect cannot return while an original native writer/descriptor is unproved.
                if (producer != null) producer.close();
                new Handler(Looper.getMainLooper()).post(new CaptureCompletion(job));
            }
        }
    }
    private static final class CaptureDispatch implements Runnable {
        final ArchiveJob job; final ArchiveNativeCapture capture;
        CaptureDispatch(ArchiveJob job, ArchiveNativeCapture capture) { this.job = job; this.capture = capture; }
        @Override public void run() {
            final var activity = job.target.get();
            if (activity == null || !activity.current(job) || !activity.archiveForeground
                    || activity.captureGeneration != job.generation || !activity.canCaptureArchive()
                    || !activity.permitsOnlineArchiveExport()) { capture.refuseBeforeInvocation(); return; }
            if (!capture.beginNative()) return;
            try {
                final var fixture = archiveCaptureInvokerForTests;
                if (fixture != null) fixture.save(activity.getWebView(), capture.destination, capture::complete);
                else activity.getWebView().saveWebArchive(capture.destination, false, capture::complete);
            } catch (RuntimeException failure) { capture.invocationFailed(failure); }
        }
    }
    private static final class CaptureCompletion implements Runnable {
        final ArchiveJob job;
        CaptureCompletion(ArchiveJob job) { this.job = job; }
        @Override public void run() {
            final var activity = job.target.get();
            if (activity == null || !activity.current(job)) { job.discardStage(); return; }
            if (job.importFailed || job.owners.failure(job.owner) != null || !activity.archiveForeground
                    || activity.captureGeneration != job.generation || !activity.canCaptureArchive()) {
                activity.archiveFailed(job); return;
            }
            final var ready = job.owners.ready(job.owner);
            if (ready == null) { activity.archiveHandler.postDelayed(this, 20); return; }
            try {
                job.exported = ready.sealForExport();
                if (job.timeout != null) activity.archiveHandler.removeCallbacks(job.timeout);
                activity.pendingExport = new PendingExport(job.exported, job.name);
                activity.archiveJob = null; activity.resetDialog();
                final var intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/webarchive");
                intent.putExtra(Intent.EXTRA_TITLE, job.name);
                final var fixture = beforeArchivePickerLaunchForTests;
                if (fixture != null) fixture.accept(intent);
                else activity.requestFileWriteLauncher.launch(intent);
            } catch (IOException | RuntimeException failure) {
                ready.close(); activity.retirePendingExport(); job.discardStage();
                if (activity.current(job)) activity.cancelArchiveJob(job);
                if (!activity.archiveDestroyed && activity.archiveForeground && isSafeContext(activity.context))
                    activity.createInfoDialog(activity.getString(R.string.archive_export_fail), true);
            }
        }
    }

    private void submitSealedCopy(ArchiveJob job) {
        if (!current(job) || job.submitted || job.exported == null || job.destination == null || !archiveForeground) return;
        job.submitted = true;
        if (!ARCHIVE_WORKER.submit(job.operation, new SealedCopy(job, getApplicationContext().getContentResolver()))) {
            cancelArchiveJob(job); resetDialog(); Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
        }
    }
    private static final class SealedCopy implements Runnable {
        final ArchiveJob job; final ContentResolver resolver;
        SealedCopy(ArchiveJob job, ContentResolver resolver) { this.job = job; this.resolver = resolver; }
        @Override public void run() {
            ArchiveSnapshotOwners.ReadRequest request = null;
            ArchiveSnapshotOwners.Reader reader = null;
            try {
                job.operation.check(); request = job.owners.prepareTransferReader(job.exported);
                reader = request.await(); job.operation.check();
                if (!reader.claimTransfer()) throw new IOException("Archive transfer claim refused");
                final File source = reader.snapshot().file;
                ArchiveTransferWorker.copy(job.operation, () -> new FileInputStream(source),
                        () -> resolver.openOutputStream(job.destination, "wt"), ArchiveDocument.INPUT_LIMIT);
                // Provider streams are actually closed before releasing this original lease.
                reader.close(); reader = null; job.operation.check();
                if ("file".equalsIgnoreCase(job.destination.getScheme())) job.savedPath = job.destination.getPath();
                else job.savedPath = job.owners.publishRetained(job.exported).getAbsolutePath();
            } catch (Exception failure) { job.importFailed = true; }
            finally {
                if (reader != null) reader.close();
                if (request != null) request.close();
                job.owners.retire(job.exported); job.completed = true;
                new Handler(Looper.getMainLooper()).post(new ExportCopyCompletion(job));
            }
        }
    }
    private static final class ExportCopyCompletion implements Runnable {
        final ArchiveJob job;
        ExportCopyCompletion(ArchiveJob job) { this.job = job; }
        @Override public void run() {
            final var activity = job.target.get();
            if (activity == null || !activity.current(job)) { job.discardStage(); return; }
            if (!activity.archiveForeground) return; // Resume observes completion; never repeats the copy.
            if (!isSafeContext(activity.context)) { activity.cancelArchiveJob(job); return; }
            activity.archiveJob = null;
            activity.createInfoDialog(activity.getString(job.importFailed ? R.string.archive_export_fail : R.string.processing_mht_ok,
                    job.savedPath), true);
        }
    }

    private void checkPermission(final String permission, final int permissionCode) {
        if (permissionCode != PERMISSIONS_REQUEST_READ_FILE) return;
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
            checkImportPermissionWithArchiveWebViewIntent();
        else ActivityCompat.requestPermissions(this, new String[]{permission}, PERMISSIONS_REQUEST_READ_FILE);
    }

    //-------------------------------------------------------------------------------------------------
    protected void onImportArchive() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            checkPermission(READ_EXTERNAL_STORAGE, PERMISSIONS_REQUEST_READ_FILE);
        }
        else {
            checkImportPermissionWithArchiveWebViewIntent();
        }
    }

    private void handleImportArchiveFileResult(ActivityResult activityResult) {
        if (activityResult.getResultCode() == Activity.RESULT_OK && activityResult.getData() != null) {
            Uri uri = activityResult.getData().getData();
            if (uri != null) {
                onArchiveSelected(uri);
            }
        }
        // Picker cancellation is not a permission failure.
    }

    private void checkImportPermissionWithArchiveWebViewIntent() {
        final var intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        requestFileReadLauncher.launch(intent);
    }

    /** The viewer can hold selection for its consent decision before any provider work starts. */
    protected void onArchiveSelected(Uri uri) {
        importWebView(uri);
    }

    protected final void cancelArchiveImport() {
        if (archiveJob != null && !archiveJob.exporting) {
            cancelArchiveJob(archiveJob);
            resetDialog();
        }
    }

    private void importWebView(final Uri uri) {
        final var owners = snapshotOwners;
        if (owners == null) {
            Toast.makeText(context, bootstrapFailed ? R.string.archive_import_failed : R.string.archive_busy,
                    Toast.LENGTH_LONG).show();
            return;
        }
        final ArchiveJob job = startArchiveJob(false);
        if (job == null) return;
        job.owners = owners;
        try {
            job.owner = owners.reserve();
            if (!owners.prepareStage(job.owner)) throw new IOException("Archive preparation busy");
        } catch (IOException failure) { cancelArchiveJob(job); resetDialog();
            Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show(); return; }
        final Context application = getApplicationContext();
        final WeakReference<WebViewExportActivity> target = new WeakReference<>(this);
        if (!ARCHIVE_WORKER.submit(job.operation, () -> {
            ArchiveSnapshotOwners.Producer producer = null;
            try {
                job.operation.check();
                producer = owners.awaitProducer(job.owner);
                final File stage = producer.file();
                final ContentResolver resolver = application.getContentResolver();
                final String name = "file".equalsIgnoreCase(uri.getScheme()) ? uri.getLastPathSegment()
                        : importFileName(resolver, uri);
                ArchiveTransferWorker.copy(job.operation, () -> resolver.openInputStream(uri),
                        () -> new FileOutputStream(stage), ArchiveDocument.INPUT_LIMIT);
                final ArchiveDocument document;
                try (var input = new FileInputStream(stage)) {
                    document = ArchiveDocument.read(input, job.operation::isCancelled);
                }
                job.operation.check();
                if (!producer.prepare(name, document)) throw new IOException("Archive admission busy");
            } catch (Exception failure) { job.importFailed = true; owners.cancel(job.owner); }
            finally {
                // Cancel never releases producer authority while provider/parser streams remain live.
                if (producer != null) producer.close();
                new Handler(Looper.getMainLooper()).post(new ImportCompletion(target, job));
            }
        })) { cancelArchiveJob(job); resetDialog();
            Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show(); }
    }

    private static String importFileName(ContentResolver resolver, Uri uri) {
        try (var cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) return cursor.getString(column);
            }
        } catch (RuntimeException unavailable) { /* Optional display metadata, never ownership. */ }
        return uri.getLastPathSegment();
    }
    private static final class ImportCompletion implements Runnable {
        private final WeakReference<WebViewExportActivity> target;
        private final ArchiveJob job;
        ImportCompletion(WeakReference<WebViewExportActivity> target, ArchiveJob job) { this.target = target; this.job = job; }
        @Override public void run() {
            final var activity = target.get();
            if (activity == null || !activity.current(job)) { job.owners.cancel(job.owner); return; }
            if (job.importFailed || job.owners.failure(job.owner) != null) {
                activity.archiveJob = null; activity.resetDialog();
                if (activity.archiveForeground && isSafeContext(activity.context))
                    activity.createInfoDialog(activity.getString(R.string.archive_import_failed), true);
                return;
            }
            final var ready = job.owners.ready(job.owner);
            if (ready == null || !activity.archiveForeground || deferArchiveAcceptanceForTests) {
                activity.archiveHandler.postDelayed(this, 20); return;
            }
            try {
                final var old = activity.archiveCommitted;
                final var committed = activity.acceptArchiveSnapshot(ready);
                activity.archiveCommitted = committed;
                if (old != null) job.owners.retire(old);
                activity.archiveJob = null; activity.resetDialog();
                activity.archiveCommittedChanged();
            } catch (IOException | RuntimeException failure) {
                ready.close(); job.owners.cancel(job.owner);
                activity.archiveJob = null; activity.resetDialog(); activity.archiveDisplayFailed();
            }
        }
    }

    //----------------------------------------------------------------------------------------------

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        switch (requestCode) {
            case PERMISSIONS_REQUEST_READ_FILE: {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    checkImportPermissionWithArchiveWebViewIntent();
                } else {
                    Toast.makeText(context, context.getString(R.string.file_read_permission_error), Toast.LENGTH_SHORT).show();
                    resetDialog();
                }
            }
            break;
        }
    }


    //----------------------------------------------------------------------------------------------

    abstract protected WebView getWebView();

    abstract protected ArchiveSnapshotOwners.Committed acceptArchiveSnapshot(ArchiveSnapshotOwners.Ready ready) throws IOException;
    abstract protected void archiveCommittedChanged();
    abstract protected void archiveDisplayFailed();
}
