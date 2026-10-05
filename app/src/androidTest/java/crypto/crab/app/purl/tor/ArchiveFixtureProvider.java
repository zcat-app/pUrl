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

/**
 * Test-APK provider with fixed, synthetic MHTs. Never serves application/user files.
 * The link fixture (P-028) contains one full-page HTTPS link to a loopback test fixture.
 */
public final class ArchiveFixtureProvider extends ContentProvider {
    public static final Uri URI = Uri.parse("content://crypto.crab.app.purl.test.archive_fixture/fixture.mht");
    private static final String LINK_PATH = "/link.mht";
    private static final String PROBE_PATH = "/probe.mht";
    private static final String MHT = "From: <Saved by pURL test>\r\n"
            + "Subject: Synthetic archive\r\nMIME-Version: 1.0\r\n"
            + "Content-Type: multipart/related; boundary=fixture-boundary; type=\"text/html\"\r\n\r\n"
            + "--fixture-boundary\r\nContent-Type: text/html; charset=utf-8\r\n"
            + "Content-Transfer-Encoding: 8bit\r\nContent-Location: https://archive.invalid/fixture\r\n\r\n"
            + "<!doctype html><html><head><title>Archive fixture</title></head>"
            + "<body>ARCHIVE_SENTINEL</body></html>\r\n--fixture-boundary--\r\n";

    /** A synthetic MHT whose page is one full-page link to {@code target} (an HTTPS loopback URL). */
    public static Uri linkUri(final String target) {
        return URI.buildUpon().path(LINK_PATH).appendQueryParameter("target", target).build();
    }
    /** A synthetic MHT whose inline script records that it ran and opens a WebSocket to {@code target}. */
    public static Uri probeUri(final String target) {
        return URI.buildUpon().path(PROBE_PATH).appendQueryParameter("target", target).build();
    }
    /** The same probe as an HTML page, for imports that the viewer loads without the MHT copy. */
    public static String probeHtml(final String title, final String target) {
        return "<!doctype html><html><head><title>" + title + "</title></head><body>PROBE<script>"
                + "document.title='" + title + "-script-ran';try{new WebSocket('" + target + "');}catch(e){}"
                + "</script></body></html>";
    }
    @Override public boolean onCreate() { return true; }
    private static void requireFixture(final Uri uri) {
        if (!URI.equals(uri) && linkTarget(uri) == null) throw new IllegalArgumentException("Unknown synthetic archive");
    }
    private static String linkTarget(final Uri uri) {
        if (!URI.getAuthority().equals(uri.getAuthority())) return null;
        final String target = uri.getQueryParameter("target");
        if (target == null) return null;
        if (LINK_PATH.equals(uri.getPath())) return target.matches("https://127\\.0\\.0\\.1:[0-9]{1,5}/[a-z/-]*") ? target : null;
        if (PROBE_PATH.equals(uri.getPath())) return target.matches("wss://127\\.0\\.0\\.1:[0-9]{1,5}/[a-z/-]*") ? target : null;
        return null;
    }
    private static String content(final Uri uri) {
        final String target = linkTarget(uri);
        if (target == null) return MHT;
        if (PROBE_PATH.equals(uri.getPath())) return "From: <Saved by pURL test>\r\n"
                + "Subject: Synthetic probe archive\r\nMIME-Version: 1.0\r\n"
                + "Content-Type: multipart/related; boundary=fixture-boundary; type=\"text/html\"\r\n\r\n"
                + "--fixture-boundary\r\nContent-Type: text/html; charset=utf-8\r\n"
                + "Content-Transfer-Encoding: 8bit\r\nContent-Location: https://archive.invalid/probe\r\n\r\n"
                + probeHtml("mht-probe", target) + "\r\n--fixture-boundary--\r\n";
        return "From: <Saved by pURL test>\r\n"
                + "Subject: Synthetic link archive\r\nMIME-Version: 1.0\r\n"
                + "Content-Type: multipart/related; boundary=fixture-boundary; type=\"text/html\"\r\n\r\n"
                + "--fixture-boundary\r\nContent-Type: text/html; charset=utf-8\r\n"
                + "Content-Transfer-Encoding: 8bit\r\nContent-Location: https://archive.invalid/link\r\n\r\n"
                + "<!doctype html><html><head><title>Archive link fixture</title></head><body style='margin:0'>"
                + "<a href='" + target + "' style='display:block;width:100%;height:4000px;font-size:48px'>"
                + "ARCHIVE_LINK</a></body></html>\r\n--fixture-boundary--\r\n";
    }
    @Override public String getType(final Uri uri) { requireFixture(uri); return "application/x-mimearchive"; }
    @Override public Cursor query(final Uri uri, final String[] projection, final String selection,
                                  final String[] args, final String order) {
        requireFixture(uri);
        final var columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        final var cursor = new MatrixCursor(columns);
        final var row = cursor.newRow();
        for (final String column : columns) row.add(OpenableColumns.DISPLAY_NAME.equals(column)
                ? (URI.equals(uri) ? "fixture.mht" : uri.getLastPathSegment())
                : OpenableColumns.SIZE.equals(column) ? content(uri).getBytes(StandardCharsets.UTF_8).length : null);
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(final Uri uri, final String mode) throws FileNotFoundException {
        requireFixture(uri);
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only fixture");
        final var file = new File(getContext().getCacheDir(), URI.equals(uri) ? "synthetic-consent.mht" : "synthetic-" + uri.getLastPathSegment());
        try { Files.write(file.toPath(), content(uri).getBytes(StandardCharsets.UTF_8)); }
        catch (java.io.IOException failure) { throw new FileNotFoundException("Fixture creation failed"); }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
