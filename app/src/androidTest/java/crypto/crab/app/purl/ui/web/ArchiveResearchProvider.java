package crypto.crab.app.purl.ui.web;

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

/** P-030 test APK only: two fixed synthetic documents, never user files or caller content. */
public final class ArchiveResearchProvider extends ContentProvider {
    static final String BASE = "https://archive.purl.invalid";
    static final String PIXEL = "PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHdpZHRoPSIxNjAiIGhlaWdodD0iMTYwIj48cmVjdCB3aWR0aD0iMTYwIiBoZWlnaHQ9IjE2MCIgZmlsbD0iIzExY2I3NyIvPjwvc3ZnPg==";
    static final String HTML = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<title>archive-probe</title><link rel='icon' href='data:,'></head>"
            + "<body style='margin:0;background:white'><img width='160' height='160' src='" + BASE + "/pixel.svg'>"
            + "<p id='generated'>BEFORE_SCRIPT</p><input id='field' value='INITIAL_FORM_VALUE'>"
            + "<canvas id='canvas' width='32' height='32'></canvas>"
            + "<button onclick=\"document.title='HANDLER_RAN'\">HANDLER_BUTTON</button>"
            + "<script type='application/json'>{\"marker\":\"JSON_DATA_MARKER\"}</script>"
            + "<script src='" + BASE + "/external.js'></script>"
            + "<script>/* ORIGINAL_INLINE_MARKER */document.title='archive-probe-ran';"
            + "document.getElementById('generated').textContent='GENERATED_DOM_MARKER';"
            + "document.getElementById('field').value='CHANGED_FORM_VALUE';"
            + "var c=document.getElementById('canvas').getContext('2d');c.fillStyle='#db1737';c.fillRect(0,0,32,32);"
            + "</script></body></html>";
    static final String MHT = "From: <Saved by pURL synthetic test>\r\nMIME-Version: 1.0\r\n"
            + "Content-Type: multipart/related; boundary=archive-research; type=\"text/html\"\r\n\r\n"
            + "--archive-research\r\nContent-Type: text/html; charset=utf-8\r\n"
            + "Content-Transfer-Encoding: 8bit\r\nContent-Location: " + BASE + "/page\r\n\r\n" + HTML
            + "\r\n--archive-research\r\nContent-Type: image/svg+xml\r\nContent-Transfer-Encoding: base64\r\n"
            + "Content-Location: " + BASE + "/pixel.svg\r\n\r\n" + PIXEL
            + "\r\n--archive-research\r\nContent-Type: application/javascript\r\nContent-Transfer-Encoding: 8bit\r\n"
            + "Content-Location: " + BASE + "/external.js\r\n\r\n/* ORIGINAL_EXTERNAL_MARKER */window.externalMarker=true;"
            + "\r\n--archive-research--\r\n";

    static Uri uri(boolean mht) {
        return Uri.parse("content://crypto.crab.app.purl.test.archive_research/" + (mht ? "probe.mht" : "probe.html"));
    }
    static byte[] bytes(boolean mht) { return (mht ? MHT : HTML).getBytes(StandardCharsets.UTF_8); }
    private static boolean isMht(Uri uri) {
        if (uri(true).equals(uri)) return true;
        if (uri(false).equals(uri)) return false;
        throw new IllegalArgumentException("Unknown synthetic fixture");
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return isMht(uri) ? "application/x-mimearchive" : "text/html"; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        boolean mht = isMht(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : columns) row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? uri.getLastPathSegment()
                : OpenableColumns.SIZE.equals(column) ? bytes(mht).length : null);
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        boolean mht = isMht(uri);
        if (!"r".equals(mode)) throw new FileNotFoundException("Read-only synthetic fixture");
        File file = new File(getContext().getCacheDir(), "archive-research" + (mht ? ".mht" : ".html"));
        try { Files.write(file.toPath(), bytes(mht)); }
        catch (java.io.IOException failure) { throw new FileNotFoundException("Cannot create synthetic fixture"); }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
