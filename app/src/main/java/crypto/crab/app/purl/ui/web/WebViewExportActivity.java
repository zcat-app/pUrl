package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveLimitSettings;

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
import android.view.View;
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
    interface CaptureInvoker {
        void save(WebView view, String path, android.webkit.ValueCallback<String> callback);
    }
    static volatile CaptureInvoker archiveCaptureInvokerForTests;
    static volatile long[] extractionDeadlinesMsForTests;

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
    static ArchiveTransferWorker archiveWorker() { return ARCHIVE_WORKER; }
    protected final ArchiveSnapshotOwners snapshotOwners() { return snapshotOwners; }
    boolean archiveCandidateReadyForTests() {
        final var job = archiveJob;
        return job != null && !job.exporting && job.owner != null && job.owners.ready(job.owner) != null;
    }
    private ArchiveJob archiveJob;
    protected final boolean archiveImportPending() { return archiveJob != null && !archiveJob.exporting; }
    private boolean archiveForeground;
    private boolean archiveDestroyed;
    private long importLabelGeneration;

    // This label is advisory. Never occupy the exclusive capture worker for a UI refresh.
    private static final java.util.concurrent.ThreadPoolExecutor LIMIT_LABELS =
            new java.util.concurrent.ThreadPoolExecutor(0, 1, 15, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.ArrayBlockingQueue<>(8), task -> {
                        final var thread = new Thread(task, "archive-limit-label");
                        thread.setDaemon(true);
                        return thread;
                    });

    private void refreshImportLimit() {
        if (!ArchiveLimitSettings.available()) return;
        final TextView label = findViewById(R.id.archive_import_limits);
        if (label == null) return;
        final long request = ++importLabelGeneration;
        final var application = getApplicationContext();
        label.setText(R.string.live_limit_loading);
        try {
            LIMIT_LABELS.execute(() -> {
                int value;
                try { value = ArchiveLimitSettings.read(application); }
                catch (IOException | RuntimeException unavailable) { value = 0; }
                final int shown = value;
                archiveHandler.post(() -> {
                    if (request != importLabelGeneration || archiveDestroyed || !archiveForeground
                            || !isSafeContext(this) || label != findViewById(R.id.archive_import_limits)) return;
                    label.setText(shown == 0 ? getString(R.string.size_archive_repair)
                            : getString(R.string.size_import_limits, shown));
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException busy) {
            label.setText(R.string.live_limit_unavailable);
        }
    }

    private static final class ArchiveJob {
        final ArchiveTransferWorker.Operation operation = new ArchiveTransferWorker.Operation();
        final boolean exporting;
        final CaptureInvoker fixture = archiveCaptureInvokerForTests;
        private final Context application;
        volatile ArchiveLimits limits;
        // Called by the stage owner before reserving disk space, never from a UI callback.
        ArchiveLimits freezeIntake() throws IOException {
            limits = ArchiveLimitSettings.snapshot(application);
            return limits;
        }
        final WeakReference<WebViewExportActivity> target;
        final Object generation;
        ArchiveSnapshotOwners owners;
        ArchiveSnapshotOwners.Candidate owner;
        volatile ArchiveCapture capture;
        ArchiveSnapshotOwners.Exported exported;
        Uri destination;
        String name;
        CaptureSource source;
        boolean extracting;
        volatile PrivateLibrarySession extraction;
        volatile DirectExtractionDeadline deadline;
        boolean extracting() { return extracting; }
        volatile String savedPath;
        boolean submitted;
        volatile boolean completed;
        volatile boolean importFailed;
        volatile ArchiveDocument.Limit.Kind limit;
        volatile ArchiveAdmissionException.Reason admission;
        void failed(Exception failure) {
            if (failure instanceof ArchiveAdmissionException refused) admission = refused.reason;
            if (failure instanceof ArchiveDocument.Limit refused) limit = refused.kind;
            if (failure instanceof ArchiveTransferWorker.LimitExceeded) limit = ArchiveDocument.Limit.Kind.SIZE;
            importFailed = true;
        }
        volatile boolean retentionUnavailable;
        Runnable timeout; // Main-only; removed on every UI terminal transition.
        ArchiveJob(boolean exporting, WebViewExportActivity target) {
            application = target.getApplicationContext();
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
        refreshImportLimit();
        // Run after WebActivity has restored its route/lifecycle gates.
        archiveHandler.post(() -> {
            ArchiveJob job = archiveJob;
            if (current(job) && archiveForeground) {
                showArchiveProgress(job);
                if (job.exporting && job.destination != null && !job.submitted) submitSealedCopy(job);
                if (job.completed) new ExportCopyCompletion(job).run();
            } else if (exportAgain && !archiveDestroyed && pendingExport == null && archiveJob == null) {
                exportAgain = false; createFailureDialog(getString(R.string.archive_export_again), true);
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
        state.putBoolean(STATE_EXPORT, pendingExport != null || archiveJob != null && archiveJob.exporting && !archiveJob.extracting());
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
        if (job.deadline != null) job.deadline.cancel();
        job.discardStage();
        final var capture = job.capture;
        if (capture != null) capture.refuseBeforeInvocation();
        job.operation.cancel();
        if (job.extraction != null) job.extraction.close();
        if (archiveJob == job) archiveJob = null;
    }

    private void expireArchiveJob(ArchiveJob job) {
        if (job == null || archiveJob != job || archiveDestroyed) return;
        cancelArchiveJob(job);
        if (archiveForeground && isSafeContext(context))
            createExtractionFailureDialog(R.string.save_extract_failed);
    }

    private static void onExtractionDeadlineExpired(ArchiveJob job) {
        final var capture = job.capture;
        if (capture != null) capture.refuseBeforeInvocation();
        job.operation.cancel();
        final var extraction = job.extraction;
        if (extraction != null) extraction.expireCapture();
        new Handler(Looper.getMainLooper()).post(() -> {
            final var activity = job.target.get();
            if (activity != null) activity.expireArchiveJob(job);
        });
    }

    /** New page/renderer/route invalidates capture, never already sealed local bytes. */
    protected final void invalidateArchiveCapture() {
        invalidateArchiveCapture(false);
    }

    protected final void archiveNavigationStarted(String address) {
        // A bookmark-only sheet grants no page access. The delayed first start
        // of the displayed URL can leave that exact link available.
        invalidateArchiveCapture(bookmarkOnly && address != null && address.equals(saveSheetAddress)
                && getWebView() != null && address.equals(getWebView().getUrl()));
    }

    private void invalidateArchiveCapture(boolean retainBookmark) {
        captureGeneration = new Object();
        if (!retainBookmark && saveSheet != null && dialog == saveSheet) resetDialog();
        if (archiveJob != null && archiveJob.exporting && archiveJob.exported == null) {
            cancelArchiveJob(archiveJob); resetDialog();
        }
    }

    private void showArchiveProgress(ArchiveJob job) {
        if (!current(job)) return;
        createInfoDialog(getString(job.extracting() ? R.string.save_extract_progress : job.exporting ? R.string.processing_mht : R.string.archive_import_progress), false);
        if (dialog != null) ViewerPresentation.showArchiveProgress(dialog.findViewById(R.id.main), job.exporting, job.exporting ? job.name : null, job.extracting());
        TextView cancel = dialog.findViewById(R.id.info_close);
        cancel.setText(R.string.archive_cancel);
        cancel.setVisibility(VISIBLE);
        cancel.setOnClickListener(view -> { cancelArchiveJob(job); resetDialog(); });
        dialog.setOnCancelListener(ignored -> cancelArchiveJob(job));
    }

    static int admissionMessage(ArchiveAdmissionException.Reason reason) {
        return switch (reason) {
            case SETTING -> R.string.size_archive_repair;
            case CHANGED -> R.string.size_archive_changed;
            case SPACE -> R.string.size_space_low;
            case STAGE_FULL -> R.string.size_stage_full;
            case BUSY -> R.string.archive_busy;
            case UNAVAILABLE -> R.string.size_stage_unavailable;
        };
    }

    private void archiveFailed(ArchiveJob job) {
        if (current(job)) {
            cancelArchiveJob(job);
            if (archiveForeground && isSafeContext(context)) {
                final var extraction = job.extraction;
                final boolean uncertain = extraction != null && extraction.captureCleanupUncertain;
                if (uncertain || job.admission != null) {
                    int message = uncertain ? R.string.library_cleanup_error : admissionMessage(job.admission);
                    if (job.extracting()) createExtractionFailureDialog(message);
                    else createFailureDialog(getString(message), job.exporting);
                    return;
                }
                final var limit = job.limit;
                final int reason = limit == null ? 0 : switch (limit) {
                    case SIZE -> R.string.save_extract_size_limit;
                    case TEXT -> R.string.save_extract_text_limit;
                    case ITEMS -> R.string.save_extract_item_limit;
                    case STRUCTURE -> R.string.save_extract_structure_limit;
                };
                if (limit == ArchiveDocument.Limit.Kind.SIZE && ArchiveLimitSettings.available()) {
                    final String message = job.limits == null ? getString(R.string.save_extract_structure_limit)
                            : getString(R.string.size_archive_exceeded, job.limits.inputBytes / 1048576);
                    if (job.extracting()) {
                        createInfoDialog(message, true);
                        if (dialog != null) ViewerPresentation.showExtractionFailure(dialog.findViewById(R.id.main), message);
                    } else createFailureDialog(message, job.exporting);
                } else if (job.extracting()) createExtractionFailureDialog(reason != 0 ? reason
                        : job.extraction != null && job.extraction.captureCapacityLimit
                        ? R.string.library_limit_error : R.string.save_extract_failed);
                else createFailureDialog(reason != 0 ? getString(reason) : job.exporting
                        ? getString(R.string.archive_export_fail) : importFailure(job), job.exporting);
            }
        } else job.discardStage();
    }

    private ArchiveJob startArchiveJob(boolean exporting, String name) {
        return startArchiveJob(exporting, name, null);
    }

    private ArchiveJob startArchiveJob(boolean exporting, String name, CaptureSource source) {
        if (archiveDestroyed) return null;
        if (archiveJob != null || pendingExport != null) {
            Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
            return null;
        }
        ArchiveJob job = new ArchiveJob(exporting, this);
        job.name = name;
        job.source = source;
        job.extracting = source != null && name == null;
        archiveJob = job;
        if (archiveForeground) showArchiveProgress(job);
        return job;
    }

    //----------------------------------------------------------------------------------------------

    protected boolean permitsOnlineArchiveExport() { return true; }
    protected boolean canCaptureArchive() { return getWebView() != null; }
    protected Object saveDocumentIdentity() { return getWebView(); }

    private record CaptureSource(String address, Object document) {
        boolean current(WebViewExportActivity activity) {
            return document == activity.saveDocumentIdentity() && activity.getWebView() != null
                    && address.equals(activity.getWebView().getUrl())
                    && activity.permitsOnlineArchiveExport() && activity.canCaptureArchive();
        }
    }

    private Dialog saveSheet;
    private String saveSheetAddress;
    private boolean bookmarkOnly;
    protected final void archiveAddressObserved(String address) {
        // Do not discard an intermediate callback when getUrl() has already
        // returned to the original address. The earlier acceptance expired.
        final var job = archiveJob;
        if (job != null && job.source != null && job.exported == null
                && (!job.source.address().equals(address) || getWebView() == null
                || !job.source.address().equals(getWebView().getUrl()))) {
            invalidateArchiveCapture();
        } else if (saveSheet != null && dialog == saveSheet && (getWebView() == null
                || !java.util.Objects.equals(saveSheetAddress, address)
                || !java.util.Objects.equals(saveSheetAddress, getWebView().getUrl()))) resetDialog();
    }

    protected void createSaveDialog(final String url, final String title) {
        resetDialog();

        dialog = new Dialog(context);
        dialog.setTitle(R.string.save_sheet_title);
        dialog.setContentView(skinLayout(this, R.layout.webview_save_dialog));
        dialog.setCanceledOnTouchOutside(true);

        // A route may support archives before its first page has loaded.
        final Object shownGeneration = captureGeneration;
        final Object shownDocument = saveDocumentIdentity();
        final boolean archiveOffered = archiveForeground && permitsOnlineArchiveExport() && canCaptureArchive();
        bookmarkOnly = !archiveOffered;
        final Dialog sheet = saveSheet = dialog;
        final var shownView = getWebView();
        final String shownAddress = saveSheetAddress = shownView == null ? null : shownView.getUrl();
        final java.util.function.BooleanSupplier stillShown = () -> {
            if (dialog != sheet || !sheet.isShowing()) return false;
            if (archiveForeground && shownView != null && shownView == getWebView()
                    && (!archiveOffered || shownGeneration == captureGeneration && shownDocument == saveDocumentIdentity())
                    && java.util.Objects.equals(shownAddress, shownView.getUrl())) return true;
            resetDialog();
            return false;
        };
        // Clear's large-text rule (as in Settings): the decorative icon tiles and chevrons go, so each card's title and note use the row.
        ViewerPresentation.saveSheetLargeText(dialog.findViewById(R.id.main));
        ViewerUrlBreaks.show(dialog.findViewById(R.id.save_sheet_url), url, ViewerUrlBreaks.Kind.URL, false);
        final String savePreviewName = archiveOffered ? getExportFileName(shownAddress, "mht") : null;
        final TextView nameView = dialog.findViewById(R.id.save_sheet_file_name);
        if (savePreviewName != null) { ViewerUrlBreaks.show(nameView, savePreviewName, ViewerUrlBreaks.Kind.FILE, false); nameView.setContentDescription(getString(R.string.save_file_name_description, savePreviewName)); }
        else nameView.setText(null);
        if (!archiveOffered) {
            for (final int id : new int[] {R.id.dialog_add_archive_mht, R.id.dialog_extract_selected, R.id.save_extract_divider, R.id.save_sheet_limit, R.id.save_sheet_divider}) {
                final View hidden = dialog.findViewById(id);
                if (hidden != null) hidden.setVisibility(View.GONE);
            }
            dialog.findViewById(R.id.dialog_archive_unavailable).setVisibility(View.VISIBLE);
        }

        dialog.findViewById(R.id.dialog_add_address_book).setOnClickListener(v -> {
            if (!stillShown.getAsBoolean()) return;
            resetDialog();
            final var intent = new Intent(context, AddressBookDetailActivity.class);
            intent.putExtra(EDIT_URL_DETAIL, url);
            intent.putExtra(EDIT_URL_NAME, title);
            startActivity(intent);
        });

        if (archiveOffered) {
            final View.OnClickListener capture = v -> {
                if (!stillShown.getAsBoolean()) return;
                if (!permitsOnlineArchiveExport() || !canCaptureArchive()) {
                    resetDialog();
                    return;
                }
                final var source = new CaptureSource(shownAddress, shownDocument);
                if (v.getId() == R.id.dialog_extract_selected) captureForSelection(source);
                else captureArchiveForExport(savePreviewName, source);
            };
            sheet.findViewById(R.id.dialog_add_archive_mht).setOnClickListener(capture);
            sheet.findViewById(R.id.dialog_extract_selected).setOnClickListener(capture);
        }

        sheet.findViewById(R.id.dialog_add_close).setOnClickListener(v -> {
            if (dialog == sheet) resetDialog();
        });
        sheet.setOnCancelListener(dialogLocal -> {
            if (dialog == sheet) resetDialog();
        });

        ViewerPresentation.placeDialog(dialog, true); // a bottom sheet, as the Save templates draw it
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    protected void createInfoDialog(final String message, final boolean cancelable) {
        resetDialog();

        dialog = new Dialog(context);
        dialog.setTitle(R.string.viewer_label_status);
        dialog.setContentView(skinLayout(this, R.layout.webview_info_dialog));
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

        ViewerPresentation.placeDialog(dialog, crypto.crab.app.purl.ui.AppearanceActivity.isZorro(this)); // E draws archiving, its result and failure as a sheet, B as a centred card
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    protected void createExtractionFailureDialog(int message) {
        createInfoDialog(getString(message), true);
        if (dialog != null) ViewerPresentation.showExtractionFailure(dialog.findViewById(R.id.main), message);
    }

    /** A failed capture, export or import: the same dialog and Close, drawn as the designs' failure variant (no retry is offered). */
    protected void createFailureDialog(final String message, final boolean exporting) {
        createInfoDialog(message, true);
        if (dialog != null) ViewerPresentation.showArchiveFailure(dialog.findViewById(R.id.main), message, exporting);
    }

    /**
     * The archive export result: the same dialog and Close as {@link #createInfoDialog}, drawn as the designs' success/failure sheet. E's
     * Open snapshot is an entry into the existing explicit "Open a saved snapshot" command (the same Activity entry Browse uses): it carries
     * no file, URI or provider grant, and the person still chooses the file in the picker there.
     */
    protected void createResultDialog(final String message, final String path, final boolean success) {
        createInfoDialog(message, true);
        if (dialog == null) return;
        ViewerPresentation.showResult(dialog.findViewById(R.id.main), message, path, success);
        final View open = dialog.findViewById(R.id.info_open);
        if (open != null) open.setOnClickListener(v -> {
            resetDialog();
            startActivity(new Intent(context, WebActivity.class));
        });
    }

    protected void resetDialog() {
        saveSheet = null; saveSheetAddress = null; bookmarkOnly = false;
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
        final var job = startArchiveJob(true, pending.name);
        if (job == null) { snapshotOwners.retire(pending.receipt); return; }
        job.owners = snapshotOwners; job.exported = pending.receipt; job.name = pending.name; job.destination = destination;
        // Result delivery can precede resume. It grants no background provider open.
        if (archiveForeground) submitSealedCopy(job);
    }

    private void captureForSelection(CaptureSource source) {
        final var job = startArchiveJob(true, null, source);
        if (job == null) return;
        final var provider = WebView.getCurrentWebViewPackage();
        final boolean content = provider != null && ArchiveContentCapture.supports(provider.packageName, provider.versionName);
        final String packageName = getPackageName();
        final boolean large = ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES;
        if (large) {
            final long[] override = extractionDeadlinesMsForTests;
            final var deadline = override != null && override.length == 2
                    ? new DirectExtractionDeadline(android.os.SystemClock::elapsedRealtimeNanos, override[0], override[1])
                    : new DirectExtractionDeadline(android.os.SystemClock::elapsedRealtimeNanos);
            job.deadline = deadline;
            job.extraction = PrivateLibrarySession.capturePage(getApplicationContext(),
                    sink -> collectForSelection(job, packageName, content, sink),
                    deadline,
                    owner -> completeSelection(job, owner));
            if (job.extraction == null) { job.admission = ArchiveAdmissionException.Reason.BUSY; archiveFailed(job); return; }
            deadline.arm(() -> onExtractionDeadlineExpired(job));
        } else {
            job.extraction = PrivateLibrarySession.capturePage(getApplicationContext(),
                    sink -> collectForSelection(job, packageName, content, sink),
                    owner -> completeSelection(job, owner));
            if (job.extraction == null) { job.admission = ArchiveAdmissionException.Reason.BUSY; archiveFailed(job); return; }
            job.timeout = new CaptureDeadline(job);
            archiveHandler.postDelayed(job.timeout, 30_000);
        }
    }

    /** Already on the single archive worker. Never call the Library writer here. */
    private static ArchiveTransferWorker.Receipt collectForSelection(ArchiveJob job, String packageName,
                                                boolean content, ArchiveHandoff sink) throws IOException {
        job.operation.check();
        java.util.function.BooleanSupplier cancelled = () -> job.operation.isCancelled() || sink.cancelled()
                || (job.deadline != null && job.deadline.isStopped());
        job.limits = sink.limits;
        final ArchiveCapture capture = content
                ? new ArchiveContentCapture(packageName, null, sink, sink.limits, cancelled)
                : new ArchiveNativeCapture(null, sink, sink.limits, cancelled);
        job.capture = capture;
        try {
            try {
                if (!new Handler(Looper.getMainLooper()).post(new CaptureDispatch(job, capture)))
                    capture.refuseBeforeInvocation();
            } catch (RuntimeException unavailable) { capture.refuseBeforeInvocation(); }
            return capture.collect();
        } catch (ArchiveDocument.Limit limit) {
            job.limit = limit.kind;
            throw limit;
        } finally { job.capture = null; }
    }

    private static void completeSelection(ArchiveJob job, PrivateLibrarySession owner) {
        final var activity = job.target.get();
        if (activity == null || activity.archiveJob != job || activity.archiveDestroyed) {
            if (owner != null) owner.close();
            return;
        }
        final boolean expired = job.deadline != null && job.deadline.isExpired();
        if (!expired && job.operation.isCancelled()) {
            if (owner != null) owner.close();
            return;
        }
        if (job.extraction != null) {
            if (job.extraction.captureLimit != null) job.limit = job.extraction.captureLimit;
            job.admission = job.extraction.captureAdmission;
        }
        if (expired || owner == null || owner != job.extraction || !owner.canHandOff() || !activity.archiveForeground
                || activity.captureGeneration != job.generation || !job.source.current(activity)
                || !isSafeContext(activity.context)) {
            if (expired) activity.expireArchiveJob(job);
            else activity.archiveFailed(job);
            return;
        }
        if (job.deadline != null && !job.deadline.admitHandoff()) {
            activity.expireArchiveJob(job);
            return;
        }
        if (job.timeout != null) activity.archiveHandler.removeCallbacks(job.timeout);
        try {
            owner.clearCaptureDeadline();
            PrivateLibraryActivity.openCapturedPage(activity, owner);
            activity.archiveJob = null;
            activity.resetDialog();
        } catch (RuntimeException failure) { activity.archiveFailed(job); }
    }

    /** Capture is the user's Save action. Only its sealed result can launch SAF. */
    private void captureArchiveForExport(final String name, CaptureSource source) {
        if (!archiveForeground || !permitsOnlineArchiveExport() || !canCaptureArchive()) {
            Toast.makeText(context, R.string.save_archive_load_page, Toast.LENGTH_LONG).show(); return;
        }
        final var owners = snapshotOwners;
        if (owners == null) {
            Toast.makeText(context, bootstrapFailed ? R.string.size_stage_unavailable : R.string.archive_busy,
                    Toast.LENGTH_LONG).show(); return;
        }
        final var job = startArchiveJob(true, name, source); if (job == null) return;
        exportAgain = false; job.owners = owners;
        try {
            job.owner = owners.reserveExport();
            if (!owners.prepareStageForIntake(job.owner, job::freezeIntake)) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.BUSY);
        } catch (IOException unavailable) { job.failed(unavailable); archiveFailed(job); return; }
        final var webViewProvider = WebView.getCurrentWebViewPackage();
        final boolean useContentOutput = webViewProvider != null
                && ArchiveContentCapture.supports(webViewProvider.packageName, webViewProvider.versionName);
        if (!ARCHIVE_WORKER.submit(job.operation, new CaptureWork(job, getPackageName(), useContentOutput))) {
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
        final String packageName;
        final boolean useContentOutput;
        CaptureWork(ArchiveJob job, String packageName, boolean useContentOutput) {
            this.job = job;
            this.packageName = packageName;
            this.useContentOutput = useContentOutput;
        }
        @Override public void run() {
            ArchiveSnapshotOwners.Producer producer = null;
            try {
                job.operation.check(); producer = job.owners.awaitProducer(job.owner);
                final File stage = producer.file();
                final ArchiveCapture capture = useContentOutput
                        ? new ArchiveContentCapture(packageName, stage, null, job.limits, job.operation::isCancelled)
                        : new ArchiveNativeCapture(stage, null, job.limits, job.operation::isCancelled);
                job.capture = capture;
                new Handler(Looper.getMainLooper()).post(new CaptureDispatch(job, capture));
                final var receipt = capture.collect(); // Actual callback/FD/EOF retirement; no timeout refund.
                job.operation.check();
                final var document = ArchiveDocument.read(stage, job.limits, receipt.length,
                        receipt.digest(), job.operation::isCancelled);
                if (document.format != ArchiveDocument.Format.MHT) throw new IOException("Native archive format unavailable");
                job.operation.check();
                if (!producer.prepare(job.name, document)) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.BUSY);
            } catch (Exception failure) {
                job.failed(failure); job.discardStage();
            }
            finally {
                // collect cannot return while an original native writer/descriptor is unproved.
                if (producer != null) producer.close();
                new Handler(Looper.getMainLooper()).post(new CaptureCompletion(job));
            }
        }
    }
    private static final class CaptureDispatch implements Runnable {
        final ArchiveJob job; final ArchiveCapture capture;
        CaptureDispatch(ArchiveJob job, ArchiveCapture capture) { this.job = job; this.capture = capture; }
        @Override public void run() {
            final var activity = job.target.get();
            if (activity == null || !activity.current(job) || !activity.archiveForeground
                    || activity.captureGeneration != job.generation || !job.source.current(activity)
                    || (job.deadline != null && job.deadline.isStopped())) {
                capture.refuseBeforeInvocation(); return;
            }
            if (!capture.beginNative()) return;
            try {
                final var fixture = job.fixture;
                if (fixture != null) fixture.save(activity.getWebView(), capture.destination(), capture::complete);
                else activity.getWebView().saveWebArchive(capture.destination(), false, capture::complete);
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
                    || activity.captureGeneration != job.generation || !job.source.current(activity)) {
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
                    activity.createFailureDialog(activity.getString(R.string.archive_export_fail), true);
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
                final var sealed = reader.snapshot().document;
                ArchiveTransferWorker.copy(job.operation, () -> new FileInputStream(source),
                        () -> resolver.openOutputStream(job.destination, "wt"), sealed.index.bytes).verify(sealed);
                // Provider streams are actually closed before releasing this original lease.
                reader.close(); reader = null; job.operation.check();
                if ("file".equalsIgnoreCase(job.destination.getScheme())) {
                    job.savedPath = job.destination.getPath();
                } else {
                    try {
                        job.savedPath = job.owners.publishRetained(job.exported).getAbsolutePath();
                    } catch (IOException | RuntimeException retentionFailure) {
                        job.retentionUnavailable = true;
                    }
                }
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
            if (job.importFailed) {
                activity.createResultDialog(activity.getString(R.string.archive_export_fail), null, false);
            } else if (job.retentionUnavailable) {
                activity.createResultDialog(activity.getString(R.string.archive_saved_without_private_copy), null, true);
            } else {
                activity.createResultDialog(activity.getString(R.string.processing_mht_ok, job.savedPath), job.savedPath, true);
            }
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
        try {
            requestFileReadLauncher.launch(intent);
        } catch (RuntimeException unavailable) {
            createFailureDialog(getString(R.string.archive_picker_failed), false);
        }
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

    private String importFailure(ArchiveJob job) {
        if (job.admission != null) return getString(admissionMessage(job.admission));
        if (!ArchiveLimitSettings.available()) return getString(R.string.archive_import_failed);
        if (job.limits == null) return getString(R.string.size_stage_unavailable);
        if (job.limit == ArchiveDocument.Limit.Kind.SIZE)
            return getString(R.string.size_archive_exceeded, job.limits.inputBytes / 1048576);
        if (job.limit != null) return getString(R.string.save_extract_structure_limit);
        return getString(R.string.size_import_failed, job.limits.inputBytes / 1048576);
    }

    private void importWebView(final Uri uri) {
        final var owners = snapshotOwners;
        if (owners == null) {
            Toast.makeText(context, bootstrapFailed ? R.string.size_stage_unavailable : R.string.archive_busy,
                    Toast.LENGTH_LONG).show();
            return;
        }
        final ArchiveJob job = startArchiveJob(false, null);
        if (job == null) return;
        job.owners = owners;
        try {
            job.owner = owners.reserve();
            if (!owners.prepareStageForIntake(job.owner, job::freezeIntake)) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.BUSY);
        } catch (IOException failure) { job.failed(failure); archiveFailed(job); return; }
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
                final var receipt = ArchiveTransferWorker.copy(job.operation, () -> resolver.openInputStream(uri),
                        () -> new FileOutputStream(stage), job.limits.inputBytes);
                final var document = ArchiveDocument.read(stage, job.limits, receipt.length,
                        receipt.digest(), job.operation::isCancelled);
                job.operation.check();
                if (!producer.prepare(name, document)) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.BUSY);
            } catch (Exception failure) { job.failed(failure); owners.cancel(job.owner); }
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
                    activity.createFailureDialog(activity.importFailure(job), false);
                return;
            }
            final var ready = job.owners.ready(job.owner);
            if (ready == null || !activity.archiveForeground || activity.archiveRendererStartupPending()
                    || deferArchiveAcceptanceForTests) {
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

    abstract protected boolean archiveRendererStartupPending();
    abstract protected ArchiveSnapshotOwners.Committed acceptArchiveSnapshot(ArchiveSnapshotOwners.Ready ready) throws IOException;
    abstract protected void archiveCommittedChanged();
    abstract protected void archiveDisplayFailed();
}
