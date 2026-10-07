package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.activity.result.ActivityResult;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public class ArchiveTransferDeviceTest {
    private Context context;
    private boolean oldTor, oldJs;
    private final Set<String> originalExports = new HashSet<>();
    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, false);
        call("reset");
        File[] files = archiveDirectory().listFiles();
        if (files != null) for (File file : files) originalExports.add(file.getName());
    }
    @After public void tearDown() throws Exception {
        call("release");
        SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        File[] files = archiveDirectory().listFiles();
        if (files != null) for (File file : files) if (!originalExports.contains(file.getName())) Files.deleteIfExists(file.toPath());
    }

    @Test public void blockedImportCanBeCancelledAndNeverLoadsLate() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
            // This main-thread observation must remain responsive while a remote provider blocks.
            BoundedActivityAction.onActivity(scenario, activity -> {
                Dialog dialog = dialog(activity);
                assertNotNull(dialog);
                View cancel = dialog.findViewById(R.id.info_close);
                assertTrue(cancel.isShown()); assertTrue(cancel.isEnabled()); assertTrue(cancel.isClickable());
                assertTrue(cancel.performClick());
            });
            assertNull(read(scenario, this::currentJob));
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            assertNull("Busy worker must not queue another job", read(scenario, this::currentJob));
            assertEquals(1, call("status").getInt("opened"));
            call("release");
            await(() -> call("status").getInt("closed") >= 1, "Cancelled stream closed after provider returned");
            SystemClock.sleep(250);
            assertNull("Cancelled selection never navigates", read(scenario, a -> web(a).getUrl()));
        }
    }

    @Test public void contentCopyLivesUntilViewerDestruction() throws Exception {
        File imported;
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(scenario);
            imported = new File(Uri.parse(read(scenario, a -> web(a).getUrl())).getPath());
            assertTrue(imported.exists());
            assertEquals(context.getCacheDir().getCanonicalFile(), imported.getCanonicalFile().getParentFile());
            assertArrayEquals(ArchiveResearchProvider.bytes(true), Files.readAllBytes(imported.toPath()));
        }
        assertFalse("Owned copy deleted after WebView destruction", imported.exists());
    }

    @Test public void fileImportStagesSnapshotKeepsSourceAndDisablesSiblingScripts() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        File directory = Files.createTempDirectory(context.getCacheDir().toPath(), "p031-relative-").toFile();
        File source = new File(directory, "index.html"), script = new File(directory, "relative.js");
        byte[] html = "<html><head><title>waiting</title></head><body><script src='relative.js'></script></body></html>".getBytes(StandardCharsets.UTF_8);
        Files.write(source.toPath(), html);
        Files.write(script.toPath(), "document.title='relative-ok';".getBytes(StandardCharsets.UTF_8));
        try {
            try (var scenario = launch();
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                deliver(scenario, false, Activity.RESULT_OK, Uri.fromFile(source));
                await(() -> "waiting".equals(read(scenario, a -> web(a).getTitle())), "Snapshot rendered with scripts disabled");
                assertNotEquals(Uri.fromFile(source).toString(), read(scenario, a -> web(a).getUrl()));
                assertFalse(read(scenario, a -> web(a).getSettings().getJavaScriptEnabled()));
            }
            assertArrayEquals("External source untouched", html, Files.readAllBytes(source.toPath()));
        } finally { Files.deleteIfExists(script.toPath()); Files.deleteIfExists(source.toPath()); Files.deleteIfExists(directory.toPath()); }
    }

    @Test public void pauseCancelsBlockedImportWithoutLoadingOnResume() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
            call("release");
            await(() -> call("status").getInt("closed") >= 1, "Cancelled source closed");
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            assertNull(read(scenario, this::currentJob));
            assertNull(read(scenario, ArchiveTransferDeviceTest::dialog));
            assertNull(read(scenario, a -> web(a).getUrl()));
        }
    }

    @Test public void destroyedViewerDiscardsBlockedImportAndDoesNotAffectNewViewer() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("blocked"));
            await(() -> call("status").getInt("opened") == 1, "Provider open blocked");
        }
        call("release");
        await(() -> call("status").getInt("closed") >= 1, "Destroyed viewer source closed");
        try (var next = launch();
             var finish = BoundedActivityAction.finishBeforeClose(next)) {
            assertNull(read(next, ArchiveTransferDeviceTest::dialog));
            assertNull(read(next, a -> web(a).getUrl()));
            deliver(next, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(next);
        }
    }

    @Test public void fileExportCompletesWithoutRetainedPrivateCopy() throws Exception {
        File destination = File.createTempFile("p031-export-", ".mht", context.getCacheDir());
        try {
            try (var scenario = launch();
                 var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
                awaitTitle(scenario);
                deliver(scenario, true, Activity.RESULT_OK, Uri.fromFile(destination));
                await(() -> read(scenario, this::currentJob) == null, "File export completed");
                assertEquals(context.getString(R.string.processing_mht_ok, destination.getAbsolutePath()), read(scenario,
                        a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString()));
                assertTrue(new String(Files.readAllBytes(destination.toPath()), StandardCharsets.UTF_8).contains("multipart/related"));
                File[] files = archiveDirectory().listFiles();
                if (files != null) for (File file : files) assertTrue("File export retains no private copy", originalExports.contains(file.getName()));
            }
        } finally { Files.deleteIfExists(destination.toPath()); }
    }

    @Test public void cancelledPickerIsQuiet() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_CANCELED, null);
            deliver(scenario, true, Activity.RESULT_CANCELED, null);
            assertNull(read(scenario, ArchiveTransferDeviceTest::dialog));
            assertNull(read(scenario, this::currentJob));
            assertEquals(0, call("status").getInt("opened"));
        }
    }

    @Test public void exportClosesDestinationAndRoundTripsWithoutProviderChosenPath() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(scenario);
            await(() -> call("status").getInt("closed") >= 1, "Import source closed");
            int closedBefore = call("status").getInt("closed");
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            await(() -> read(scenario, this::currentJob) == null, "Export completed");
            await(() -> call("status").getInt("closed") > closedBefore, "Destination closed");
            String message = read(scenario, a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString());
            assertFalse(message.contains("outside.mht"));
            assertFalse(message.contains(context.getString(R.string.archive_export_fail)));
            File[] copies = archiveDirectory().listFiles();
            assertNotNull(copies);
            File saved = null;
            for (File file : copies) if (!originalExports.contains(file.getName())) saved = file;
            assertNotNull("Successful private copy retained", saved);
            assertTrue("Success identifies the retained private copy", message.contains(saved.getAbsolutePath()));
            byte[] output;
            try (var input = context.getContentResolver().openInputStream(ArchiveTransferProvider.uri("export"))) {
                assertNotNull(input); var bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[1024]; int n;
                while ((n = input.read(buffer)) != -1) { bytes.write(buffer, 0, n); assertTrue(bytes.size() < 65536); }
                output = bytes.toByteArray();
            }
            assertArrayEquals(Files.readAllBytes(saved.toPath()), output);
            assertTrue(new String(output, StandardCharsets.UTF_8).contains("multipart/related"));
            BoundedActivityAction.onActivity(scenario, a -> dialog(a).dismiss());
            String previous = read(scenario, a -> web(a).getUrl());
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
            await(() -> read(scenario, this::currentJob) == null
                    && !previous.equals(read(scenario, a -> web(a).getUrl())), "New exported document opened");
            awaitTitle(scenario);
        }
    }

    @Test public void destinationOpenFailureShowsFailureAndRemovesNewStage() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            deliver(scenario, false, Activity.RESULT_OK, ArchiveTransferProvider.uri("import"));
            awaitTitle(scenario);
            deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("fail-export"));
            await(() -> read(scenario, this::currentJob) == null, "Failed export completed");
            assertEquals(context.getString(R.string.archive_export_fail), read(scenario,
                    a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString()));
            File[] files = archiveDirectory().listFiles();
            if (files != null) for (File file : files) assertTrue("No failed staging retained", originalExports.contains(file.getName()));
        }
    }

    @Test public void failedCaptureNeverOpensDestination() throws Exception {
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            AtomicReference<WebView> original = new AtomicReference<>();
            AtomicReference<HeldCaptureView> held = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> {
                original.set(a.getWebView()); held.set(new HeldCaptureView(a)); setWebView(a, held.get());
            });
            try {
                deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
                await(() -> held.get().callback != null, "Capture dispatched");
                BoundedActivityAction.onActivity(scenario, a -> held.get().callback.onReceiveValue(null));
                await(() -> read(scenario, this::currentJob) == null, "Capture failure delivered");
                assertEquals(0, call("status").getInt("opened"));
                assertEquals(context.getString(R.string.archive_export_fail), read(scenario,
                        a -> ((TextView) dialog(a).findViewById(R.id.info_label)).getText().toString()));
                assertFalse(new File(held.get().path).exists());
            } finally {
                BoundedActivityAction.onActivity(scenario, a -> { setWebView(a, original.get()); held.get().destroy(); });
            }
        }
    }

    @Test public void destroyedViewerRejectsLateCaptureAndDeletesItsStage() throws Exception {
        AtomicReference<HeldCaptureView> held = new AtomicReference<>();
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            AtomicReference<WebView> original = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> {
                original.set(a.getWebView()); held.set(new HeldCaptureView(a)); setWebView(a, held.get());
            });
            try {
                deliver(scenario, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export"));
                await(() -> held.get().callback != null, "Capture dispatched");
            } finally {
                // Restore the real viewer before its normal destruction and route-lease release.
                BoundedActivityAction.onActivity(scenario, a -> { setWebView(a, original.get()); held.get().destroy(); });
            }
        }
        File stage = new File(held.get().path);
        // A native capture may finish after the owner has gone away. Control that boundary.
        Files.write(stage.toPath(), ArchiveResearchProvider.bytes(true));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> held.get().callback.onReceiveValue(held.get().path));
        assertFalse("Late native completion cleans its unique path", stage.exists());
        assertEquals("Destroyed owner never opens the selected destination", 0, call("status").getInt("opened"));
        try (var next = launch();
             var finish = BoundedActivityAction.finishBeforeClose(next)) { assertNull(read(next, ArchiveTransferDeviceTest::dialog)); }
    }

    private static final class HeldCaptureView extends WebView {
        volatile String path;
        volatile android.webkit.ValueCallback<String> callback;
        HeldCaptureView(Context context) { super(context); }
        @Override public void saveWebArchive(String filename, boolean autoname, android.webkit.ValueCallback<String> result) {
            path = filename; callback = result;
        }
    }
    private static void setWebView(WebActivity activity, WebView view) {
        try { var f = WebActivity.class.getDeclaredField("webView"); f.setAccessible(true); f.set(activity, view); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private File archiveDirectory() { return new File(context.getExternalFilesDir(null), "SavedWebArchives"); }
    private android.os.Bundle call(String method) { return context.getContentResolver().call(ArchiveTransferProvider.uri("import"), method, null, null); }
    private ActivityScenario<WebActivity> launch() { return ActivityScenario.launch(new Intent(context, WebActivity.class)); }
    private static WebView web(WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private Object currentJob(WebActivity activity) { return field(activity, "archiveJob"); }
    private static Dialog dialog(WebActivity activity) { return (Dialog) field(activity, "dialog"); }
    private static Object field(WebActivity activity, String name) {
        try { var f = WebViewExportActivity.class.getDeclaredField(name); f.setAccessible(true); return f.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T> T read(ActivityScenario<WebActivity> scenario, Function<WebActivity,T> fn) {
        AtomicReference<T> result = new AtomicReference<>();
        BoundedActivityAction.onActivity(scenario, a -> result.set(fn.apply(a))); return result.get();
    }
    private static void deliver(ActivityScenario<WebActivity> scenario, boolean export, int result, Uri uri) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            try {
                var callback = WebViewExportActivity.class.getDeclaredMethod(export ? "handleExportArchiveFileResult" : "handleImportArchiveFileResult", ActivityResult.class);
                callback.setAccessible(true);
                callback.invoke(activity, new ActivityResult(result, uri == null ? null : new Intent().setData(uri)));
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
    }
    private static void awaitTitle(ActivityScenario<WebActivity> scenario) {
        await(() -> "archive-probe".equals(read(scenario, a -> web(a).getTitle())), "Synthetic archive rendered");
    }
    private interface Condition { boolean get(); }
    private static void await(Condition condition, String description) {
        long deadline = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.get()) return; SystemClock.sleep(30); }
        fail(description);
    }
}
