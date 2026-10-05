package crypto.crab.app.purl.ui.web;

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
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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
import java.io.InputStream;
import java.io.OutputStream;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;

public abstract class WebViewExportActivity  extends TorActivity {

    private static final int PERMISSIONS_REQUEST_WRITE_FILE = 1;
    private static final int PERMISSIONS_REQUEST_READ_FILE = 2;

    private Dialog dialog;

    protected String url;

    private ActivityResultLauncher<Intent> requestFileWriteLauncher;

    private ActivityResultLauncher<Intent> requestFileReadLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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
    protected void onPause() {
        super.onPause();
        resetDialog();
    }

    //----------------------------------------------------------------------------------------------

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
        dialog.show();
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
        dialog.show();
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
        else {
            createInfoDialog(context.getString(R.string.file_write_permission_error), true);
        }
    }

    private void checkExportPermissionWithArchiveWebViewIntent() {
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
        createInfoDialog(context.getString(R.string.processing_mht), false);
        var fileName = getFileName(uri);
        if (fileName == null) {
            fileName = getExportFileName(url, "mht");
        }

        if ("file".equalsIgnoreCase(uri.getScheme())) {
            getWebView().saveWebArchive(uri.getPath());
        }
        else {
            // SAF cont
            try {
                final var outputStream = getContentResolver().openOutputStream(uri);
                if (outputStream == null) {
                    createInfoDialog(context.getString(R.string.processing_mht_fail), true);
                    return;
                }

                final var tempFilePath = getPrivateFileArchivePath(fileName);
                getWebView().saveWebArchive(tempFilePath, false, (savedFileName) -> {
                    if (isSafeContext(context)) {
                        try {
                            if (savedFileName == null) {
                                createInfoDialog(context.getString(R.string.processing_mht_fail), true);
                            }
                            else {
                                copyFileToUri(new File(savedFileName), outputStream);
                                createInfoDialog(context.getString(R.string.processing_mht_ok, savedFileName), true);
                            }
                        }
                        catch(IOException e) {
                            createInfoDialog(context.getString(R.string.processing_mht_fail), true);
                        }
                    }
                });
            }
            catch (IOException e) {
                createInfoDialog(context.getString(R.string.processing_mht_fail), true);
            }
        }
    }

    private String getFileName(Uri uri) {
        String fileName = null;
        var cursor = getContentResolver().query(uri, null, null, null, null);
        if (cursor != null) {
            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (nameIndex != -1 && cursor.moveToFirst()) {
                fileName = cursor.getString(nameIndex);
            }
            cursor.close();
        }
        return fileName;
    }

    private String getPrivateFileArchivePath(String fileName) {
        File dir = new File(getExternalFilesDir(null), "SavedWebArchives");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, fileName).getAbsolutePath();
    }

    private void copyFileToUri(File sourceFile, OutputStream outputStream) throws IOException {
        InputStream inputStream = new FileInputStream(sourceFile);
        byte[] buffer = new byte[1024];
        int length;
        while ((length = inputStream.read(buffer)) > 0) {
            outputStream.write(buffer, 0, length);
        }
        outputStream.flush();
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
                importWebView(uri);
            }
        }
        else {
            createInfoDialog(context.getString(R.string.file_read_permission_error), true);
        }
    }

    private void checkImportPermissionWithArchiveWebViewIntent() {
        final var intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        requestFileReadLauncher.launch(intent);
    }

    private void importWebView(final Uri uri) {
        createInfoDialog(context.getString(R.string.processing_mht), false);

        if ("file".equalsIgnoreCase(uri.getScheme())) {
            resetDialog(); // as for content imports: nothing is processed asynchronously here
            loadLocalFile(uri.toString(), uri.getLastPathSegment());
        }
        else {
            try {
                final var inputStream = getContentResolver().openInputStream(uri);
                if (inputStream == null) {
                    createInfoDialog(context.getString(R.string.processing_mht_fail), true);
                    return;
                }

                var tempFile = createTempFileFromInputStream(inputStream);
                if (tempFile != null) {
                    resetDialog();
                    loadLocalFile(tempFile.getAbsolutePath(), getFileName(uri));
                }
                else {
                    createInfoDialog(context.getString(R.string.processing_mht_fail), true);
                }
            }
            catch (IOException e) {
                createInfoDialog(context.getString(R.string.processing_mht_fail), true);
            }
        }
    }

    private File createTempFileFromInputStream(InputStream inputStream) throws IOException {
        var tempFile = File.createTempFile("webview_", ".mht", getCacheDir());
        var outputStream = new FileOutputStream(tempFile);
        byte[] buffer = new byte[1024];
        int bytesRead;
        while ((bytesRead = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, bytesRead);
        }
        outputStream.close();

        return tempFile;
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

    abstract protected void loadLocalFile(String filePath, String fileName);
}
