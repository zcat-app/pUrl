package crypto.crab.app.purl.tor;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Test-APK provider with one fixed, offline MHT. Never serves application/user files. */
public final class ArchiveFixtureProvider extends ContentProvider {
    public static final Uri URI = Uri.parse("content://crypto.crab.app.purl.test.archive_fixture/fixture.mht");
    private static final String MHT = "From: <Saved by pURL test>\r\n"
            + "Subject: Synthetic archive\r\nMIME-Version: 1.0\r\n"
            + "Content-Type: multipart/related; boundary=fixture-boundary; type=\"text/html\"\r\n\r\n"
            + "--fixture-boundary\r\nContent-Type: text/html; charset=utf-8\r\n"
            + "Content-Transfer-Encoding: 8bit\r\nContent-Location: https://archive.invalid/fixture\r\n\r\n"
            + "<!doctype html><html><head><title>Archive fixture</title></head>"
            + "<body>ARCHIVE_SENTINEL</body></html>\r\n--fixture-boundary--\r\n";
    @Override public boolean onCreate() { return true; }
    private static void requireFixture(final Uri uri) {
        if (!URI.equals(uri)) throw new IllegalArgumentException("Unknown synthetic archive");
    }
    @Override public String getType(final Uri uri) { requireFixture(uri); return "application/x-mimearchive"; }
    @Override public Cursor query(final Uri uri, final String[] projection, final String selection,
                                  final String[] args, final String order) {
        requireFixture(uri);
        final var columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        final var cursor = new MatrixCursor(columns);
        final var row = cursor.newRow();
        for (final String column : columns) row.add(OpenableColumns.DISPLAY_NAME.equals(column)
                ? "fixture.mht" : OpenableColumns.SIZE.equals(column) ? MHT.length() : null);
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(final Uri uri, final String mode) throws FileNotFoundException {
        requireFixture(uri);
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only fixture");
        final var file = new File(getContext().getCacheDir(), "synthetic-consent.mht");
        try { Files.write(file.toPath(), MHT.getBytes(StandardCharsets.UTF_8)); }
        catch (java.io.IOException failure) { throw new FileNotFoundException("Fixture creation failed"); }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
