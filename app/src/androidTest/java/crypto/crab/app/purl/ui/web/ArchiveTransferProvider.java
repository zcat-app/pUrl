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
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Test APK only. Gates provider opening and stores only explicit test-owned transfer data. */
public final class ArchiveTransferProvider extends ContentProvider {
    private static final String AUTHORITY_SUFFIX = ".archive_transfer";
    private volatile CountDownLatch gate = new CountDownLatch(1);
    private final AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger(), queried = new AtomicInteger();
    public static Uri uri(String path) {
        final var testPackage = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
        return Uri.parse("content://" + testPackage + AUTHORITY_SUFFIX + "/" + path);
    }
    @Override public boolean onCreate() { return true; }
    private String path(Uri uri) {
        if (!(getContext().getPackageName() + AUTHORITY_SUFFIX).equals(uri.getAuthority()))
            throw new IllegalArgumentException();
        String path = uri.getLastPathSegment();
        if (!"s4-overflow".equals(path) && !"s4-mime-dup".equals(path) && !"s4-mime-bad".equals(path) && !"s4-inline-near".equals(path) && !"s4-captured".equals(path) && !"s4-513".equals(path) && !"s4-512".equals(path) && !"s4-4m-over".equals(path) && !"s4-4m-ok".equals(path) && !"s4-over".equals(path) && !"s4-128".equals(path) && !"s4-64".equals(path) && !"s4-16".equals(path) && !"s4-1".equals(path) && !"s3-legacy".equals(path) && !"s3-links".equals(path) && !"s3-128-over".equals(path) && !"s3-over".equals(path) && !"s3-128".equals(path) && !"s3-64".equals(path) && !"s3-16".equals(path) && !"s3-1".equals(path) && !"import".equals(path) && !"blocked".equals(path) && !"export".equals(path)
                && !"fail-export".equals(path) && !"post".equals(path) && !"raw-links".equals(path)
                && !"empty".equals(path) && !"ambiguous".equals(path) && !"bad-format".equals(path)
                && !"raw-i2p-b32".equals(path) && !"raw-i2p-links".equals(path) && !"post-large".equals(path) && !"raw-large".equals(path) && !"raw-http".equals(path) && !"post-jpeg".equals(path) && !"generic-max".equals(path) && !"generic-empty".equals(path) && !"generic-limit-edge".equals(path)) throw new IllegalArgumentException();
        return path;
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        Bundle result = new Bundle();
        if ("grant-live-export".equals(method)) getContext().grantUriPermission("crypto.crab.app.purl",
                LiveExportProvider.tree(),android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION | android.content.Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if ("revoke-live-export".equals(method)) getContext().revokeUriPermission(LiveExportProvider.tree(),
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        if ("release".equals(method)) gate.countDown();
        if ("reset".equals(method)) {
            gate.countDown(); gate = new CountDownLatch(1); opened.set(0); closed.set(0); queried.set(0);
            new File(getContext().getCacheDir(), "transfer-output.mht").delete();
            new File(getContext().getCacheDir(), "s4-captured.mht").delete();
        }
        result.putInt("opened", opened.get()); result.putInt("closed", closed.get()); result.putInt("queried",queried.get());
        return result;
    }
    @Override public String getType(Uri uri) { path(uri); return "application/x-mimearchive"; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        queried.incrementAndGet();path(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME} : projection;
        MatrixCursor cursor = new MatrixCursor(columns); var row = cursor.newRow();
        for (String column : columns) row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? "../outside.mht" : null);
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String path = path(uri);
        opened.incrementAndGet();
        if ("fail-export".equals(path)) throw new FileNotFoundException("Synthetic open failure");
        if ("blocked".equals(path) || ("export".equals(path) && "true".equals(uri.getQueryParameter("hold")))) {
            try {
                if (!gate.await(30, TimeUnit.SECONDS)) throw new FileNotFoundException("Synthetic gate deadline");
            } catch (InterruptedException error) { throw new FileNotFoundException("Synthetic gate interrupted"); }
        }
        try {
            File file = new File(getContext().getCacheDir(), "export".equals(path) ? "transfer-output.mht"
                    : "s4-captured".equals(path) ? "s4-captured.mht" : "transfer-input.mht");
            if("s4-captured".equals(path)){
                if(!mode.contains("w") && !file.isFile())throw new FileNotFoundException("Missing captured S4 fixture");
            }else if(path.startsWith("s4-")){
                try(var output=new java.io.FileOutputStream(file)){
                    if(path.equals("s4-over")){ExtractLargeFixture.write(output,64);output.write(0);}
                    else if(path.equals("s4-4m-ok"))ExtractLargeFixture.writeRasterBoundary(output,SelectedPostSource.RASTER_BYTE_LIMIT);
                    else if(path.equals("s4-4m-over"))ExtractLargeFixture.writeRasterBoundary(output,SelectedPostSource.RASTER_BYTE_LIMIT+1);
                    else if(path.equals("s4-512"))ExtractLargeFixture.writeEntries(output,512);
                    else if(path.equals("s4-513"))ExtractLargeFixture.writeEntries(output,513);
                    else if(path.equals("s4-inline-near"))ExtractLargeFixture.writeInlineNearCeiling(output);
                    else if(path.equals("s4-mime-bad"))output.write(ExtractLargeFixture.mimeVersionMht(false));
                    else if(path.equals("s4-mime-dup"))output.write(ExtractLargeFixture.mimeVersionMht(true));
                    else if(path.equals("s4-overflow"))ExtractLargeFixture.writeOverflowFixture(output);
                    else ExtractLargeFixture.write(output,Integer.parseInt(path.substring(3)));
                }
            }else if(path.startsWith("s3-")){
                try(var output=new java.io.FileOutputStream(file)){
                    if(path.equals("s3-legacy"))RawLargeFixture.write(output,1,true);
                    else if(path.equals("s3-links"))RawLargeFixture.write(output,1,false,true);
                    else if(path.equals("s3-128-over")){RawLargeFixture.write(output,128);output.write(0);}
                    else if(path.equals("s3-over")){RawLargeFixture.write(output,64);output.write(0);}
                    else RawLargeFixture.write(output,Integer.parseInt(path.substring(3)));
                }
            }else if(path.startsWith("generic-")) {
                try(final var output=new java.io.FileOutputStream(file)) {
                    final var chunk=new byte[32768];
                    final int length=switch(path){
                        case "generic-empty"->0;
                        case "generic-limit-edge"->1024*1024+1;
                        default->128*1024*1024;
                    };
                    for(int offset=0;offset<length;offset+=chunk.length){for(int i=0;i<chunk.length;i++)chunk[i]=(byte)((offset+i)*31+7);output.write(chunk,0,Math.min(chunk.length,length-offset));}
                }
            } else if (!"export".equals(path)) Files.write(file.toPath(),switch(path){
                case "post"->post();
                case "post-large"->post(true);
                case "post-jpeg"->orientedPost(uri);
                // Keep the HTML root below its independent 2 MiB limit. The saved resource
                // takes the complete MHT above the threshold for two renderer reservations.
                case "raw-large"->new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                    .replace("--archive-research--", "--archive-research\r\nContent-Type: application/octet-stream\r\n"
                        +"Content-Location: https://archive.purl.invalid/data.bin\r\nContent-Transfer-Encoding: binary\r\n\r\n"
                        +("x".repeat(510)+"\r\n").repeat(12288)+"\r\n--archive-research--")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "raw-http"->new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                    .replace("https://archive.purl.invalid","http://archive.purl.invalid").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "raw-links"->new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                    .replace("</body>","<a href='https://purl.invalid/fixture'>Online fixture</a></body>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "raw-i2p-b32"->new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                    .replace("</body>","<a href='http://" + "a".repeat(52) + ".b32.i2p/a?q=1#saved'>I2P fixture</a></body>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "raw-i2p-links"->new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                    .replace("</body>","<a href='http://demo.i2p/a?q=1#saved'>I2P fixture</a></body>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "empty"->"<!doctype html><html><body><script>ignored()</script></body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "ambiguous"->"<!doctype html><html><body><noscript>Unverified tree</noscript></body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "bad-format"->new byte[]{0,1,2};
                default->ArchiveResearchProvider.bytes(true);
            });
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode),
                    new Handler(Looper.getMainLooper()), error -> closed.incrementAndGet());
        } catch (IOException failure) { throw new FileNotFoundException("Synthetic provider failure"); }
    }
    private static byte[] orientedPost(Uri uri) {
        final int orientation=Integer.parseInt(uri.getQueryParameter("orientation"));
        if(orientation!=6 && orientation!=8)throw new IllegalArgumentException();
        final var bytes=crypto.crab.app.purl.fixtures.JpegOrientationFixture.tagged(
                "true".equals(uri.getQueryParameter("progressive")),orientation,orientation==6);
        return ("<!doctype html><html><body><img src='data:image/jpeg;base64,"
            +java.util.Base64.getEncoder().encodeToString(bytes)+"'></body></html>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    private static byte[] post() throws IOException {
        return post(false);
    }
    private static byte[] post(boolean large) throws IOException {
        final int side=large?2000:2;
        final var bitmap=android.graphics.Bitmap.createBitmap(side,side,android.graphics.Bitmap.Config.ARGB_8888);
        final var output=new java.io.ByteArrayOutputStream();
        try {
            if(large)bitmap.eraseColor(android.graphics.Color.RED);
            else bitmap.setPixels(new int[]{android.graphics.Color.RED,android.graphics.Color.GREEN,android.graphics.Color.BLUE,android.graphics.Color.WHITE},0,2,0,0,2,2);
            if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output))throw new IOException("Fixture encoding failed");
            return ("<!doctype html><html><head><title>private-library-fixture</title></head><body><p>Alpha saved text</p><img src='data:image/png;base64,"
                +java.util.Base64.getEncoder().encodeToString(output.toByteArray())+"'><p>Omega saved text</p><p hidden>Hidden fixture</p><script>ignored()</script></body></html>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } finally {bitmap.recycle();}
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
