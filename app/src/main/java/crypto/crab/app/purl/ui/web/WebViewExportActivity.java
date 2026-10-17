package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.Manifest.permission.READ_EXTERNAL_STORAGE;
import static android.Manifest.permission.WRITE_EXTERNAL_STORAGE;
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
import java.util.concurrent.TimeUnit;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;

public abstract class WebViewExportActivity  extends TorActivity {

    private static final int PERMISSIONS_REQUEST_WRITE_FILE = 1;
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
                final var owners = new ArchiveSnapshotOwners(namespace);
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
        volatile File stage;
        Runnable pendingUi; // Export only. Import completion contains no Activity closure.
        ArchiveSnapshotOwners owners;
        ArchiveSnapshotOwners.Candidate owner;
        volatile boolean importFailed;
        ArchiveJob(boolean exporting) { this.exporting = exporting; }
        void discardStage() {
            if (!exporting) { if (owners != null && owner != null) owners.cancel(owner); return; }
            File file = stage;
            if (file != null) file.delete(); // Only a unique file created by this operation.
        }
    }

    protected String url;

    private ActivityResultLauncher<Intent> requestFileWriteLauncher;

    private ActivityResultLauncher<Intent> requestFileReadLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final var retained = getLastCustomNonConfigurationInstance();
        if (retained instanceof ArchiveSnapshotOwners.Committed && snapshotOwners != null)
            archiveCommitted = (ArchiveSnapshotOwners.Committed) retained;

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
                if (job.pendingUi != null) {
                    Runnable action = job.pendingUi;
                    job.pendingUi = null;
                    action.run();
                }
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
        resetDialog();
        super.onDestroy();
    }

    @Override public Object onRetainCustomNonConfigurationInstance() {
        archiveRetained = !omitArchiveRetentionForTests && archiveCommitted != null;
        return archiveRetained ? archiveCommitted : null;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean(STATE_IMPORTED, archiveCommitted != null);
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
        job.operation.cancel();
        job.pendingUi = null;
        job.discardStage();
        if (archiveJob == job) archiveJob = null;
    }

    private void forCurrent(ArchiveJob job, Runnable action) {
        archiveHandler.post(() -> {
            if (!current(job)) { job.discardStage(); return; }
            if (archiveForeground) action.run();
            else job.pendingUi = action;
        });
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
        job.discardStage();
        forCurrent(job, () -> {
            archiveJob = null;
            createInfoDialog(getString(job.exporting ? R.string.archive_export_fail : R.string.archive_import_failed), true);
        });
    }

    private ArchiveJob startArchiveJob(boolean exporting) {
        if (archiveDestroyed) return null;
        if (archiveJob != null) {
            Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
            return null;
        }
        ArchiveJob job = new ArchiveJob(exporting);
        archiveJob = job;
        if (archiveForeground) showArchiveProgress(job);
        return job;
    }

    private void submitArchiveJob(ArchiveJob job, Runnable task) {
        if (!ARCHIVE_WORKER.submit(job.operation, task)) {
            cancelArchiveJob(job);
            resetDialog();
            if (isSafeContext(context)) Toast.makeText(context, R.string.archive_busy, Toast.LENGTH_LONG).show();
        }
    }

    //----------------------------------------------------------------------------------------------

    protected boolean permitsOnlineArchiveExport() { return true; }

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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                checkPermission(WRITE_EXTERNAL_STORAGE, PERMISSIONS_REQUEST_WRITE_FILE);
            }
            else {
                checkExportPermissionWithArchiveWebViewIntent();
            }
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

    private void handleExportArchiveFileResult(ActivityResult activityResult) {
        if (activityResult.getResultCode() == Activity.RESULT_OK && activityResult.getData() != null) {
            Uri uri = activityResult.getData().getData();
            if (uri != null) {
                exportWebView(uri);
            }
        }
        // Picker cancellation is not a permission failure.
    }

    private void checkExportPermissionWithArchiveWebViewIntent() {
        if (!permitsOnlineArchiveExport()) {
            Toast.makeText(context, R.string.i2p_archive_unavailable, Toast.LENGTH_LONG).show(); return;
        }
        final var intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/webarchive");
        intent.putExtra(Intent.EXTRA_TITLE, getExportFileName(url, "mht"));
        requestFileWriteLauncher.launch(intent);
    }

    private void checkPermission(final String permission, final int permissionCode) {
        switch (permissionCode) {
            case PERMISSIONS_REQUEST_WRITE_FILE:
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    checkExportPermissionWithArchiveWebViewIntent();
                }
                else {
                    ActivityCompat.requestPermissions(this, new String[]{permission}, PERMISSIONS_REQUEST_WRITE_FILE);
                }
                break;
            case PERMISSIONS_REQUEST_READ_FILE:
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    checkImportPermissionWithArchiveWebViewIntent();
                }
                else {
                    ActivityCompat.requestPermissions(this, new String[]{permission}, PERMISSIONS_REQUEST_READ_FILE);
                }
                break;

        }
    }

    private void exportWebView(Uri uri) {
        if (!permitsOnlineArchiveExport()) {
            Toast.makeText(context, R.string.i2p_archive_unavailable, Toast.LENGTH_LONG).show(); return;
        }
        if (getWebView() == null) { Toast.makeText(this, R.string.archive_display_failed, Toast.LENGTH_LONG).show(); return; }
        boolean fileDestination = "file".equalsIgnoreCase(uri.getScheme());
        ArchiveJob job = startArchiveJob(true);
        if (job == null) return;
        submitArchiveJob(job, () -> {
            try {
                job.operation.check();
                File root = fileDestination ? getCacheDir() : getExternalFilesDir(null);
                if (root == null) throw new IOException("Archive directory unavailable");
                File directory = fileDestination ? root : new File(root, "SavedWebArchives");
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create archive directory");
                File stage = File.createTempFile("website-", ".mht", directory);
                job.stage = stage;
                job.operation.check();
                forCurrent(job, () -> {
                    try {
                        getWebView().saveWebArchive(stage.getAbsolutePath(), false, saved -> {
                            if (job.operation.isCancelled() || job.operation.saved.isCancelled() || archiveDestroyed) job.discardStage();
                            else job.operation.saved.complete(saved);
                        });
                    } catch (RuntimeException failure) {
                        job.operation.saved.completeExceptionally(failure);
                    }
                });
                String saved = job.operation.saved.get(30, TimeUnit.SECONDS);
                job.operation.check();
                if (!stage.getAbsolutePath().equals(saved)) throw new IOException("Archive save failed");
                ArchiveTransferWorker.copy(job.operation, () -> new FileInputStream(stage),
                        () -> getContentResolver().openOutputStream(uri, "wt"));
                if (fileDestination) job.discardStage();
                forCurrent(job, () -> {
                    job.stage = null; // Only content exports retain a private copy, as before.
                    archiveJob = null;
                    createInfoDialog(getString(R.string.processing_mht_ok,
                            fileDestination ? uri.getPath() : stage.getAbsolutePath()), true);
                });
            } catch (Exception failure) {
                // A timed-out capture can still invoke its callback later; that callback must clean up.
                job.operation.saved.cancel(false);
                archiveFailed(job);
            }
        });
    }

    private String getFileName(Uri uri) {
        try (var cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column != -1 && cursor.moveToFirst()) return cursor.getString(column);
            }
        } catch (RuntimeException unavailable) {
            // Display metadata is optional and never controls the staging path.
        }
        return uri.getLastPathSegment();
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
            case PERMISSIONS_REQUEST_WRITE_FILE: {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    checkExportPermissionWithArchiveWebViewIntent();
                } else {
                    Toast.makeText(context, context.getString(R.string.file_write_permission_error), Toast.LENGTH_SHORT).show();
                    resetDialog();
                }
            }
            break;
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
