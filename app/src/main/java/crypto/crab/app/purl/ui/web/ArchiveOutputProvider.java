package crypto.crab.app.purl.ui.web;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.storage.StorageManager;

import java.io.FileNotFoundException;
import java.io.IOException;

/** Same-process writer entry for the one owned native archive capture. */
public final class ArchiveOutputProvider extends ContentProvider {
    private static ArchiveContentCapture current;

    static synchronized void register(ArchiveContentCapture capture) throws IOException {
        if (current != null) throw new IOException("Native archive URI already owned");
        current = capture;
    }

    static synchronized void retire(ArchiveContentCapture capture) {
        if (current == capture) current = null;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        final ArchiveContentCapture capture;
        synchronized (ArchiveOutputProvider.class) {
            capture = current;
            if (Binder.getCallingUid() != Process.myUid() || !"wt".equals(mode)
                    || capture == null || !capture.uri().equals(uri))
                throw new FileNotFoundException("Native archive output unavailable");
        }
        return capture.open(getContext().getSystemService(StorageManager.class));
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
