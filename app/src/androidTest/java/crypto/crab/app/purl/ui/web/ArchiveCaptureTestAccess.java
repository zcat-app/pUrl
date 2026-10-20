package crypto.crab.app.purl.ui.web;

import android.content.Intent;
import android.os.Looper;
import android.webkit.WebView;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Test APK only: observe actual native calls and hold the external picker boundary.
 * It supplies no bytes, callback, readiness, transport or archive authority.
 */
public final class ArchiveCaptureTestAccess {
    private ArchiveCaptureTestAccess() { }

    public static AutoCloseable observe(AtomicInteger captures, Consumer<Intent> picker) {
        if (WebViewExportActivity.archiveCaptureInvokerForTests != null
                || WebViewExportActivity.beforeArchivePickerLaunchForTests != null)
            throw new AssertionError("An existing archive observer is never replaced");
        final WebViewExportActivity.CaptureInvoker actual = (view, path, callback) -> {
            if (Looper.myLooper() != Looper.getMainLooper()) throw new AssertionError("Native capture on main");
            captures.incrementAndGet();
            view.saveWebArchive(path, false, callback);
        };
        WebViewExportActivity.archiveCaptureInvokerForTests = actual;
        WebViewExportActivity.beforeArchivePickerLaunchForTests = picker;
        return () -> {
            if (WebViewExportActivity.archiveCaptureInvokerForTests != actual
                    || WebViewExportActivity.beforeArchivePickerLaunchForTests != picker)
                throw new AssertionError("Original archive observer ownership changed");
            WebViewExportActivity.archiveCaptureInvokerForTests = null;
            WebViewExportActivity.beforeArchivePickerLaunchForTests = null;
        };
    }

    /** Observe completed native destruction and the real launch boundary; never replace them. */
    public static AutoCloseable observeChild(Consumer<WebView> destroyed, Consumer<Intent> launched) {
        if (WebActivity.afterRendererDestroyForTests != null || WebActivity.beforeArchiveChildLaunchForTests != null)
            throw new AssertionError("An existing child observer is never replaced");
        WebActivity.afterRendererDestroyForTests = destroyed;
        WebActivity.beforeArchiveChildLaunchForTests = launched;
        return () -> {
            if (WebActivity.afterRendererDestroyForTests != destroyed || WebActivity.beforeArchiveChildLaunchForTests != launched)
                throw new AssertionError("Original child observer ownership changed");
            WebActivity.afterRendererDestroyForTests = null;
            WebActivity.beforeArchiveChildLaunchForTests = null;
        };
    }
}
