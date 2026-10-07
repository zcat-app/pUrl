package crypto.crab.app.purl.ui.web;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Test APK only. Gates provider opening and stores only fixed synthetic transfer data. */
public final class ArchiveTransferProvider extends ContentProvider {
    static final String AUTHORITY = "crypto.crab.app.purl.test.archive_transfer";
    private volatile CountDownLatch gate = new CountDownLatch(1);
    private final AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger();
    static Uri uri(String path) { return Uri.parse("content://" + AUTHORITY + "/" + path); }
    @Override public boolean onCreate() { return true; }
    private String path(Uri uri) {
        if (!AUTHORITY.equals(uri.getAuthority())) throw new IllegalArgumentException();
        String path = uri.getLastPathSegment();
        if (!"import".equals(path) && !"blocked".equals(path) && !"export".equals(path)
                && !"fail-export".equals(path)) throw new IllegalArgumentException();
        return path;
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        Bundle result = new Bundle();
        if ("release".equals(method)) gate.countDown();
        if ("reset".equals(method)) {
            gate.countDown(); gate = new CountDownLatch(1); opened.set(0); closed.set(0);
            new File(getContext().getCacheDir(), "transfer-output.mht").delete();
        }
        result.putInt("opened", opened.get()); result.putInt("closed", closed.get());
        return result;
    }
    @Override public String getType(Uri uri) { path(uri); return "application/x-mimearchive"; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        path(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME} : projection;
        MatrixCursor cursor = new MatrixCursor(columns); var row = cursor.newRow();
        for (String column : columns) row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? "../outside.mht" : null);
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String path = path(uri);
        opened.incrementAndGet();
        if ("fail-export".equals(path)) throw new FileNotFoundException("Synthetic open failure");
        if ("blocked".equals(path)) {
            try {
                if (!gate.await(30, TimeUnit.SECONDS)) throw new FileNotFoundException("Synthetic gate deadline");
            } catch (InterruptedException error) { throw new FileNotFoundException("Synthetic gate interrupted"); }
        }
        try {
            File file = new File(getContext().getCacheDir(), "export".equals(path) ? "transfer-output.mht" : "transfer-input.mht");
            if (!"export".equals(path)) Files.write(file.toPath(), ArchiveResearchProvider.bytes(true));
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode),
                    new Handler(Looper.getMainLooper()), error -> closed.incrementAndGet());
        } catch (IOException failure) { throw new FileNotFoundException("Synthetic provider failure"); }
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
