package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static org.hamcrest.Matchers.anyOf;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;

/** Production import, native confirmation and actual separate browsing Activity. */
@RunWith(AndroidJUnit4.class)
public class ArchiveSnapshotDeviceTest {
    private Context context;
    private boolean oldTor, oldJs, oldSafe, oldCapture;
    private String cookieUrl;
    private ArchivePolicyFixture fixture;
    private Field clientField;
    private OkHttpClient oldClient;
    private ActivityScenario<WebActivity> active;
    private final List<File> files = new ArrayList<>();

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        oldCapture = SharedPreferencesUtils.isAppProtectScreenContent(context);
        // Pixel assertions need the app's explicit screenshot opt-out; restore the prior setting below.
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        fixture = new ArchivePolicyFixture();
        fixture.html("/chosen?q=1&q=2", "<!doctype html><title>ONLINE</title><link rel='icon' href='data:,'><p>Online</p>");
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true); oldClient = (OkHttpClient) clientField.get(null);
        clientField.set(null, fixture.client);
    }
    @After public void after() throws Exception {
        if (cookieUrl != null) cookie(cookieUrl, "p035_shared=; Max-Age=0; Path=/chosen; Secure");
        if (clientField != null) clientField.set(null, oldClient);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldCapture));
        for (File file : files) Files.deleteIfExists(file.toPath());
        if (fixture != null) { fixture.healthy(); fixture.close(); }
    }

    @Test public void touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot() throws Exception { online("touch"); }
    @Test public void duplicateDeliveredConfirmationsLaunchOnlyOnce() throws Exception { online("duplicate"); }
    @Test public void keyboardCanSelectAndConfirmProductionLink() throws Exception { online("keyboard"); }
    @Test public void accessibilityCanSelectAndConfirmProductionLink() throws Exception { online("accessibility"); }

    @Test public void legacyQueryUsesVerifiedEscapesAfterProductionConfirmation() throws Exception {
        String destination = fixture.url("/chosen?q=caf%E9");
        fixture.html("/chosen?q=caf%E9", "<!doctype html><title>LEGACY_ONLINE</title><link rel='icon' href='data:,'>");
        String html = "<!doctype html><html><head><meta charset='windows-1252'><title>LEGACY_SNAPSHOT</title>"
                + "</head><body><a href='/chosen?q=café'>Unverified</a>"
                + "<a href='/chosen?q=caf%E9'>Visit</a></body></html>";
        String part = "Content-Type: text/html; charset=windows-1252\r\nContent-Location: " + fixture.url("/original")
                + "\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                + java.util.Base64.getEncoder().encodeToString(html.getBytes(java.nio.charset.Charset.forName("windows-1252")));
        byte[] bytes = ArchiveLinksCorpus.multipart("", part);
        var index = ArchiveDocument.read(new java.io.ByteArrayInputStream(bytes), () -> false).index;
        assertEquals(1, index.omitted); assertEquals(1, index.links.size());
        assertEquals(destination, index.links.get(0).url);
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            select(scenario, Uri.fromFile(file(bytes)));
            await(() -> "LEGACY_SNAPSHOT".equals(read(scenario, ArchiveSnapshotDeviceTest::currentTitle)), "Legacy snapshot rendered");
            showLinks(scenario, "touch");
            selectOnlineDestination(scenario, destination, "touch");
            assertEquals("Selection never connects", 0, fixture.connections.get());
            var monitor = instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(), null, false);
            WebActivity child = null;
            try {
                activate(context.getString(R.string.archive_open_online), "touch");
                child = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull("Actual separate legacy-query viewer", child);
                await(() -> fixture.receipts().contains("GET /chosen?q=caf%E9"), "Exact encoded query reached fixture");
                assertEquals(1, fixture.receipts().stream().filter(x -> x.equals("GET /chosen?q=caf%E9")).count());
                assertFalse(fixture.receipts().contains("GET /chosen?q=caf%C3%A9"));
                assertEquals(destination, onMainRead(child, a -> web(a).getUrl()));
            } finally {
                instrumentation.removeMonitor(monitor);
                if (child != null) {
                    WebActivity close = child; instrumentation.runOnMainSync(close::finish);
                    await(close::isDestroyed, "Legacy-query child destroyed");
                }
            }
        }
    }

    private void online(String input) throws Exception {
        String controls = input.equals("duplicate") ? "touch" : input;
        String destination = fixture.url("/chosen?q=1&q=2#saved");
        cookieUrl = destination;
        cookie(destination, "p035_shared=ordinary; Path=/chosen; Secure; SameSite=Lax");
        File source = file(ArchiveLinksCorpus.archive("<html><head><title>SNAPSHOT</title></head><body>"
                + "<a href='" + destination.replace("&", "&amp;") + "'>Visit</a></body></html>", fixture.url("/original")));
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            select(scenario, Uri.fromFile(source));
            await(() -> "SNAPSHOT".equals(read(scenario, ArchiveSnapshotDeviceTest::currentTitle)), "Snapshot rendered");
            final WebView originalPage = read(scenario, ArchiveSnapshotDeviceTest::web);
            File stage = new File(Uri.parse(read(scenario, a -> web(a).getUrl())).getPath());
            assertTrue(stage.exists());
            assertFalse(read(scenario, a -> web(a).getSettings().getJavaScriptEnabled()));
            showLinks(scenario, controls);
            selectOnlineDestination(scenario, destination, controls);
            assertEquals("Selection never connects", 0, fixture.connections.get());
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
            SystemClock.sleep(350);
            assertEquals("Cancel never connects", 0, fixture.connections.get());
            // A global route change must not change the direct archive's confirmed child route.
            SharedPreferencesUtils.setAppUseTor(context, true);
            showLinks(scenario, controls);
            selectOnlineDestination(scenario, destination, controls);
            onView(withText(context.getString(R.string.archive_online_confirmation, destination,
                    context.getString(R.string.archive_route_direct)))).inRoot(isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
            var monitor = instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(), null, false);
            WebActivity child = null;
            try {
                if (input.equals("duplicate")) {
                    BoundedActivityAction.onActivity(scenario, a -> {
                        var button = linksDialog(a).getButton(android.content.DialogInterface.BUTTON_POSITIVE);
                        assertTrue(button.performClick()); assertTrue(button.performClick());
                    });
                } else activate(context.getString(R.string.archive_open_online), controls);
                child = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull("Actual separate viewer launched", child);
                WebActivity shown = child;
                await(() -> fixture.receipts().contains("GET /chosen?q=1&q=2"), "Confirmed GET reached fixture");
                await(() -> onMainRead(shown, a -> "ONLINE".equals(currentTitle(a))), "Online document rendered");
                assertEquals(destination, onMainRead(shown, a -> web(a).getUrl()));
                ArchivePolicyFixture.WireRequest wire = fixture.wireRequests.stream()
                        .filter(r -> r.path.equals("/chosen?q=1&q=2")).findFirst().orElseThrow();
                assertEquals("GET", wire.method);assertEquals(0, wire.body.length);
                assertNull("No archive referrer", wire.headers.get("Referer"));
                assertNull("No archive origin", wire.headers.get("Origin"));
                assertNull("No archive MIME metadata", wire.headers.get("Content-Location"));
                assertTrue("Ordinary browsing cookie remains available", String.valueOf(wire.headers.get("Cookie")).contains("p035_shared=ordinary"));
                assertTrue(onMainRead(shown, a -> web(a).getSettings().getJavaScriptEnabled()));
                assertEquals(1, fixture.receipts().stream().filter(x -> x.equals("GET /chosen?q=1&q=2")).count());
            } finally {
                instrumentation.removeMonitor(monitor);
                if (child != null) { WebActivity close = child; instrumentation.runOnMainSync(close::finish);
                    await(close::isDestroyed, "Child destroyed"); }
            }
            assertTrue("Parent stage lives through the child", stage.exists());
            await(() -> read(scenario, a -> a.hasWindowFocus() && web(a) == originalPage
                            && a.findViewById(R.id.archive_links).isShown()),
                    "Same-route Back keeps the original offline page and its Links action");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertFalse(a.findViewById(R.id.archive_recovery_panel).isShown());
                assertEquals("SNAPSHOT", web(a).getTitle());
                assertFalse(web(a).getSettings().getJavaScriptEnabled());
                assertTrue(web(a).getSettings().getBlockNetworkLoads());
            });
            assertEquals(1, fixture.receipts().stream().filter(x -> x.equals("GET /chosen?q=1&q=2")).count());
        }
    }

    @Test public void staleConfirmationCannotLaunchAfterPause() throws Exception {
        File source = file(ArchiveLinksCorpus.archive("<html><title>SNAPSHOT</title><a href='"
                + fixture.url("/chosen?q=1&q=2") + "'>Visit</a></html>", fixture.url("/original")));
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            select(scenario, Uri.fromFile(source));
            await(() -> "SNAPSHOT".equals(read(scenario, ArchiveSnapshotDeviceTest::currentTitle)), "Snapshot rendered");
            showLinks(scenario, "touch");
            onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
            AtomicReference<androidx.appcompat.app.AlertDialog> old = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> {
                try {
                    var field = WebActivity.class.getDeclaredField("archiveLinks");field.setAccessible(true);
                    var controller = field.get(a);
                    var dialog = ArchiveLinksController.class.getDeclaredField("dialog");dialog.setAccessible(true);
                    old.set((androidx.appcompat.app.AlertDialog) dialog.get(controller));
                } catch (Exception failure) { throw new AssertionError(failure); }
            });
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            BoundedActivityAction.onActivity(scenario, a -> old.get().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
            SystemClock.sleep(350);
            assertEquals(0, fixture.connections.get());
            assertEquals("SNAPSHOT", read(scenario, a -> web(a).getTitle()));
            // A delayed old Cancel/Back callback must not close the newer confirmation either.
            settled(scenario);
            showLinks(scenario, "touch");
            onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
            var current = read(scenario, ArchiveSnapshotDeviceTest::linksDialog);
            BoundedActivityAction.onActivity(scenario, a -> {
                old.get().getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
                old.get().cancel();
            });
            assertSame(current, read(scenario, ArchiveSnapshotDeviceTest::linksDialog));
            assertTrue(read(scenario, a -> linksDialog(a).isShowing()));
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
            assertEquals(0, fixture.connections.get());
        }
    }

    @Test public void rejectedFormatAndAcceptedUnavailableOrUnresolvedIndexesDiffer() throws Exception {
        String first = ArchiveLinksCorpus.part("<one>", "https://saved.invalid/one", "<title>FIRST</title>");
        final int limitMiB = crypto.crab.app.purl.model.ArchiveLimitSettings.read(context);
        File ambiguous = file(ArchiveLinksCorpus.multipart("; start=\"<two>\"", first,
                ArchiveLinksCorpus.part("<two>", "https://saved.invalid/two", "<title>SECOND</title>")));
        try (var scenario = launch();
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            select(scenario, Uri.fromFile(ambiguous));
            await(() -> read(scenario, a -> archiveDialog(a) != null
                    && context.getString(R.string.size_import_failed, limitMiB).contentEquals(
                    ((TextView) archiveDialog(a).findViewById(R.id.info_label)).getText())), "Rejected format feedback");
            assertNull(read(scenario, a -> web(a).getUrl()));
            BoundedActivityAction.onActivity(scenario, a -> archiveDialog(a).dismiss());
            File unavailable = file(ArchiveLinksCorpus.archive("<meta charset='windows-1252'><title>UNAVAILABLE</title><a href='/a'>A</a>", "https://saved.invalid/"));
            select(scenario, Uri.fromFile(unavailable));
            await(() -> "UNAVAILABLE".equals(read(scenario, ArchiveSnapshotDeviceTest::currentTitle)), "Accepted snapshot still rendered");
            assertEquals(context.getString(R.string.archive_links_unavailable), read(scenario, a ->
                    ((TextView) a.findViewById(R.id.archive_links_status)).getText().toString()));
            File unresolved = file("<!doctype html><title>UNRESOLVED</title><a href='relative'>Unknown</a>".getBytes(StandardCharsets.UTF_8));
            select(scenario, Uri.fromFile(unresolved));
            await(() -> "UNRESOLVED".equals(read(scenario, ArchiveSnapshotDeviceTest::currentTitle)), "Unresolved link snapshot rendered");
            assertEquals(context.getString(R.string.archive_links_count, 0, 1, 0), read(scenario, a ->
                    ((TextView) a.findViewById(R.id.archive_links_status)).getText().toString()));
        }
    }

    @Test public void realSavedEmbeddedImageRendersWithGlobalScriptsOffWithoutRefetch() throws Exception {
        fixture.put("/green.svg", "image/svg+xml", android.util.Base64.decode(ArchiveResearchProvider.PIXEL, android.util.Base64.DEFAULT));
        fixture.html("/image-page", "<!doctype html><html><head><title>IMAGE</title><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<link rel='icon' href='data:,'></head><body style='margin:0;background:white'>"
                + "<img width='160' height='160' src='" + fixture.url("/green.svg") + "'></body></html>");
        File saved = file(new byte[0]);
        try (var source = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url("/image-page")));
             var finish = BoundedActivityAction.finishBeforeClose(source)) {
            try {
                // The initial blank WebView can also report 100% before the fixture loads.
                await(() -> "IMAGE".equals(read(source, ArchiveSnapshotDeviceTest::currentTitle)), "Source document loaded");
                settled(source);
                await(() -> "IMAGE".equals(read(source, ArchiveSnapshotDeviceTest::currentTitle)) && pixels(17, 203, 119) > 100, "Visible source image positive");
            } catch (AssertionError failure) {
                android.util.Log.i("PurlArchiveSnapshot", "IMAGE_DIAGNOSTIC receipts=" + fixture.receipts()
                        + " pixels=" + pixels(17, 203, 119) + " view=" + read(source, a ->
                        web(a) == null ? ViewerTestReadiness.describe(a) : "title=" + web(a).getTitle() + " url=" + web(a).getUrl() + " progress=" + web(a).getProgress()
                        + " height=" + web(a).getHeight() + " content=" + web(a).getContentHeight()
                        + " js=" + web(a).getSettings().getJavaScriptEnabled()
                        + " images=" + web(a).getSettings().getLoadsImagesAutomatically()
                        + " status=" + ((TextView)a.findViewById(R.id.status)).getText()));
                logScreen();
                var dom = new java.util.concurrent.CountDownLatch(1);
                BoundedActivityAction.onActivity(source, a -> {
                    if (web(a) == null) { dom.countDown(); return; }
                    web(a).evaluateJavascript(
                        "JSON.stringify({image:[...document.images].map(i=>[i.complete,i.naturalWidth,i.naturalHeight,i.currentSrc]),body:document.body.innerHTML})",
                        result -> { android.util.Log.i("PurlArchiveSnapshot", "IMAGE_DOM " + result);dom.countDown(); });
                });
                dom.await(3, java.util.concurrent.TimeUnit.SECONDS);
                throw failure;
            }
            var done = new java.util.concurrent.CountDownLatch(1);
            AtomicReference<String> path = new AtomicReference<>();
            BoundedActivityAction.onActivity(source, a -> web(a).saveWebArchive(saved.getPath(), false, result -> { path.set(result); done.countDown(); }));
            assertTrue(done.await(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(saved.getPath(), path.get());
        }
        assertTrue(fixture.receipts().contains("GET /green.svg"));
        int before = fixture.connections.get();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (var archive = launch();
             var finish = BoundedActivityAction.finishBeforeClose(archive)) {
            select(archive, Uri.fromFile(saved));
            await(() -> "IMAGE".equals(read(archive, ArchiveSnapshotDeviceTest::currentTitle)) && pixels(17, 203, 119) > 100, "Embedded image rendered in production snapshot");
            assertTrue(read(archive, a -> web(a).getSettings().getLoadsImagesAutomatically()));
            assertFalse(read(archive, a -> web(a).getSettings().getJavaScriptEnabled()));
            SystemClock.sleep(500);
            assertEquals("Embedded image requires no live resource", before, fixture.connections.get());
        }
    }

    @Test public void htmlBlocksMissingResourcesLocalFilesProvidersAndRefresh() throws Exception {
        File red = file(("<svg xmlns='http://www.w3.org/2000/svg' width='160' height='160'>"
                + "<rect width='160' height='160' fill='#db1737'/></svg>").getBytes(StandardCharsets.UTF_8));
        context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "reset", null, null);
        try (var positive = context.getContentResolver().openInputStream(ArchiveTransferProvider.uri("import"))) {
            assertNotNull(positive);assertTrue(positive.read() >= 0);
        }
        assertEquals("Provider observer positive", 1, context.getContentResolver().call(
                ArchiveTransferProvider.uri("import"), "status", null, null).getInt("opened"));
        context.getContentResolver().call(ArchiveTransferProvider.uri("import"), "reset", null, null);
        File source = file(("<!doctype html><html><head><title>BLOCKED_RESOURCES</title>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<meta http-equiv='refresh' content='1;url=" + fixture.url("/automatic") + "'></head><body>"
                + "<img width='100' height='100' src='data:image/svg+xml;base64," + ArchiveResearchProvider.PIXEL + "'>"
                + "<img width='100' height='100' src='" + Uri.fromFile(red) + "'>"
                + "<img src='" + fixture.url("/missing.svg") + "'>"
                + "<link rel='stylesheet' href='" + fixture.url("/missing.css") + "'>"
                + "<iframe src='" + ArchiveTransferProvider.uri("import") + "'></iframe>"
                + "<iframe src='" + fixture.url("/frame") + "'></iframe>"
                + "<script>document.title='SCRIPT_RAN'</script></body></html>").getBytes(StandardCharsets.UTF_8));
        try (var archive = launch();
             var finish = BoundedActivityAction.finishBeforeClose(archive)) {
            select(archive, Uri.fromFile(source));
            await(() -> "BLOCKED_RESOURCES".equals(read(archive, ArchiveSnapshotDeviceTest::currentTitle)) && pixels(17, 203, 119) > 100, "HTML and data image rendered");
            SystemClock.sleep(1800);
            assertEquals("Automatic navigation cannot replace snapshot", "BLOCKED_RESOURCES", read(archive, a -> web(a).getTitle()));
            assertEquals("Local image is not read", 0, pixels(219, 23, 55));
            assertEquals("No provider resource is opened", 0, context.getContentResolver()
                    .call(ArchiveTransferProvider.uri("import"), "status", null, null).getInt("opened"));
            assertEquals("No missing resource or refresh connects", 0, fixture.connections.get());
        }
    }

    @Test public void directChildConflictRequiresRecoveryAndExplicitLoad() throws Exception {
        AtomicReference<WebView> owner = new AtomicReference<>();
        var ready = new java.util.concurrent.CountDownLatch(1);
        instrumentation().runOnMainSync(() -> {
            owner.set(new WebView(context));
            NativeFormProxyCoordinator.getInstance().acquire(owner.get(),
                    new java.net.InetSocketAddress("127.0.0.1", 19999), new NativeFormProxyCoordinator.Callback() {
                public void acquired() { ready.countDown(); }
                public void failed(NativeFormProxyCoordinator.Failure reason) { throw new AssertionError(reason); }
            });
        });
        assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
        File source = file(ArchiveLinksCorpus.archive("<html><title>CONFLICT</title><a href='"
                + fixture.url("/chosen?q=1&q=2") + "'>Visit</a></html>", fixture.url("/saved")));
        var monitor = instrumentation().addMonitor(ArchiveOnlineActivity.class.getName(), null, false);
        WebActivity child = null;
        try (var archive = launch();
             var finish = BoundedActivityAction.finishBeforeClose(archive)) {
            select(archive, Uri.fromFile(source));
            await(() -> "CONFLICT".equals(read(archive, ArchiveSnapshotDeviceTest::currentTitle)), "Local snapshot under foreign route");
            settled(archive);
            showLinks(archive, "touch");
            onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            child = (WebActivity) instrumentation().waitForMonitorWithTimeout(monitor, 10000);
            assertNotNull(child);WebActivity shown = child;
            await(() -> onMainRead(shown, a -> a.findViewById(R.id.tor_retry).getVisibility() == View.VISIBLE), "Conflict offers Retry");
            assertEquals(0, fixture.connections.get());
            assertNull("A blocked child never owns a renderer", onMainRead(shown, ArchiveSnapshotDeviceTest::web));
            destroyOwner(owner);
            SystemClock.sleep(500);
            assertEquals("Lease release cannot replay", 0, fixture.connections.get());
            onView(withId(R.id.tor_retry)).perform(click());
            await(() -> onMainRead(shown, a -> a.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE), "Recovery offers explicit Load");
            assertEquals("Retry cannot replay", 0, fixture.connections.get());
            onView(withId(R.id.tor_load_page)).perform(click());
            await(() -> fixture.receipts().contains("GET /chosen?q=1&q=2"), "Explicit load uses Direct after release");
            instrumentation().runOnMainSync(shown::finish);await(shown::isDestroyed, "Child closes");child = null;
        } finally {
            if (child != null) { WebActivity close = child;instrumentation().runOnMainSync(close::finish);await(close::isDestroyed, "Child cleanup"); }
            destroyOwner(owner);instrumentation().removeMonitor(monitor);
        }
    }
    private static void destroyOwner(AtomicReference<WebView> owner) {
        instrumentation().runOnMainSync(() -> {
            WebView view = owner.getAndSet(null);
            if (view != null) { view.destroy();NativeFormProxyCoordinator.getInstance().releaseAfterDestroy(view); }
        });
    }

    @Test public void replacementInvalidatesConfirmationAndInPageFormsNeverConnect() throws Exception {
        String destination = fixture.url("/chosen?q=1&q=2");
        File first = file(ArchiveLinksCorpus.archive("<html><title>FIRST</title><a href='" + destination + "'>Visit</a></html>", fixture.url("/saved")));
        File second = file(("<!doctype html><html><head><title>SECOND</title><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                + "<body><a href='#section'>Section</a><div id='section'>Local section</div>"
                + "<form method='post' action='" + destination + "'><input name='secret' value='archive-body'><button>Send POST</button></form>"
                + "<form method='get' action='" + destination + "'><button>Send GET</button></form></body></html>").getBytes(StandardCharsets.UTF_8));
        try (var archive = launch();
             var finish = BoundedActivityAction.finishBeforeClose(archive)) {
            select(archive, Uri.fromFile(first));
            await(() -> "FIRST".equals(read(archive, ArchiveSnapshotDeviceTest::currentTitle)), "First loaded");settled(archive);
            showLinks(archive, "touch");onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
            var old = read(archive, ArchiveSnapshotDeviceTest::linksDialog);
            select(archive, Uri.fromFile(second));
            await(() -> "SECOND".equals(read(archive, ArchiveSnapshotDeviceTest::currentTitle)), "Replacement loaded");settled(archive);
            BoundedActivityAction.onActivity(archive, a -> old.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
            SystemClock.sleep(250);assertEquals(0, fixture.connections.get());
            tapPageControl("Section");SystemClock.sleep(250);
            assertEquals(0, fixture.connections.get());
            android.util.Log.i("PurlArchiveSnapshot", "LOCAL_SECTION url=" + read(archive, a -> web(a).getUrl()));
            tapPageControl("Send GET");SystemClock.sleep(350);assertEquals(0, fixture.connections.get());
            // The old renderer can still report SECOND while the asynchronous import is pending.
            final var previous = read(archive, WebActivity::archiveSnapshotForTests);
            assertNotNull(previous);
            select(archive, Uri.fromFile(second));
            await(() -> read(archive, a -> {
                final var current = a.archiveSnapshotForTests();
                final var page = web(a);
                return current != null && current != previous && page != null
                        && Uri.fromFile(current.file).toString().equals(page.getUrl())
                        && "SECOND".equals(page.getTitle()) && page.getProgress() == 100;
            }), "The reimported snapshot owns the displayed form document");
            settled(archive);
            final var committed = read(archive, WebActivity::archiveSnapshotForTests);
            tapPageControl("Send POST");
            await(() -> read(archive, a -> a.findViewById(R.id.archive_show_snapshot) != null
                    && a.findViewById(R.id.archive_show_snapshot).isShown()
                    && !a.hasRendererForTests()), "Blocked submission shows native recovery");
            assertEquals(0, fixture.connections.get());
            archive.recreate();
            await(() -> read(archive, a -> a.findViewById(R.id.archive_show_snapshot) != null
                    && a.findViewById(R.id.archive_show_snapshot).isShown()
                    && !a.hasRendererForTests()), "Recreation keeps recovery and waits for Show snapshot");
            assertSame(committed, read(archive, WebActivity::archiveSnapshotForTests));
            onView(withId(R.id.archive_show_snapshot)).perform(click());
            await(() -> read(archive, a -> {
                final var page = web(a);
                return a.archiveSnapshotForTests() == committed && page != null
                        && Uri.fromFile(committed.file).toString().equals(page.getUrl())
                        && "SECOND".equals(page.getTitle()) && page.getProgress() == 100;
            }), "Show snapshot displays the same committed offline document");
            assertEquals(0, fixture.connections.get());
        }
    }

    @Test public void confirmationRemainsReachableInAllLocalesAtLargeFont() throws Exception {
        String oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        String oldScale = android.provider.Settings.System.getString(context.getContentResolver(), "font_scale");
        File source = file(ArchiveLinksCorpus.archive("<html><title>LANGUAGE</title><a href='"
                + fixture.url("/chosen?q=1&q=2#saved") + "'>Visit</a></html>", fixture.url("/saved")));
        try {
            shell("settings put system font_scale 2.0");
            for (String language : new String[]{"en", "cs", "es", "ru"}) {
                SharedPreferencesUtils.setAppLanguage(context, language);
                try (var archive = launch();
                     var finish = BoundedActivityAction.finishBeforeClose(archive)) {
                    await(() -> read(archive, a -> a.getResources().getConfiguration().fontScale >= 1.99f), "Large font applied");
                    select(archive, Uri.fromFile(source));
                    await(() -> read(archive, a -> {
                        final WebView view = web(a);
                        return view != null && "LANGUAGE".equals(view.getTitle());
                    }), "Localized snapshot rendered");
                    settled(archive);
                    showLinks(archive, "touch");
                    onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
                    String expected = read(archive, a -> a.getString(R.string.archive_online_confirmation, fixture.url("/chosen?q=1&q=2#saved"),
                            a.getString(R.string.archive_route_direct)));
                    String actual = read(archive, a -> confirmationMessage(linksDialog(a)).getText().toString());
                    assertEquals(expected, actual);
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed()));
                    try {
                        onView(withId(android.R.id.button2)).inRoot(isDialog())
                                .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed()))
                                .perform(click());
                    } catch (RuntimeException | AssertionError failure) { logScreen(); throw failure; }
                    assertEquals(0, fixture.connections.get());
                }
            }
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
            if (oldScale == null) shell("settings delete system font_scale");
            else shell("settings put system font_scale " + Float.parseFloat(oldScale));
        }
    }
    private static void shell(String command) throws Exception {
        try (var descriptor = instrumentation().getUiAutomation().executeShellCommand(command);
             var stream = new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] discard = new byte[256];while (stream.read(discard) != -1) { }
        }
    }

    static void tapPageControl(String label) {
        AccessibilityNodeInfo target = node(label);
        android.graphics.Rect bounds = new android.graphics.Rect();
        try { assertTrue("Page control enabled: " + label, target.isEnabled());target.getBoundsInScreen(bounds); }
        finally { target.recycle(); }
        assertFalse(bounds.isEmpty());
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            var event = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.centerX(), bounds.centerY(), 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { instrumentation().sendPointerSync(event); } finally { event.recycle(); }
            SystemClock.sleep(60);
        }
    }

    private static void cookie(String url, String value) throws Exception {
        var done = new java.util.concurrent.CountDownLatch(1);
        instrumentation().runOnMainSync(() -> android.webkit.CookieManager.getInstance().setCookie(url, value, accepted -> done.countDown()));
        assertTrue(done.await(5, java.util.concurrent.TimeUnit.SECONDS));
    }
    private static android.app.Instrumentation instrumentation() { return InstrumentationRegistry.getInstrumentation(); }
    private void selectOnlineDestination(ActivityScenario<WebActivity> scenario, String destination, String input) {
        var list = read(scenario, ArchiveSnapshotDeviceTest::linksDialog);
        String kind = read(scenario, a -> crypto.crab.app.purl.utils.DestinationLabels.destination(a, destination));
        activate(kind + "\nVisit\n" + destination, input, true);
        await(() -> read(scenario, a -> {
            var confirmation = linksDialog(a);
            if (confirmation == null || confirmation == list || !confirmation.isShowing()) return false;
            TextView message = confirmationMessage(confirmation);
            return message != null && message.getText().toString().startsWith(destination + "\n");
        }), "Selection opens the destination confirmation");
    }

    private static TextView confirmationMessage(androidx.appcompat.app.AlertDialog dialog) {
        final View custom = dialog.findViewById(androidx.appcompat.R.id.custom);
        return custom == null ? null : custom.findViewById(android.R.id.message);
    }
    private void showLinks(ActivityScenario<WebActivity> scenario, String input) throws Exception {
        settled(scenario);
        onView(withId(R.id.archive_links)).perform(androidx.test.espresso.action.ViewActions.scrollTo());
        activate(read(scenario, a -> a.getString(R.string.archive_links)), input);
        await(() -> read(scenario, a -> linksDialog(a) != null && linksDialog(a).isShowing()), "Links dialog shown");
    }
    private static void settled(ActivityScenario<WebActivity> scenario) throws Exception {
        await(() -> read(scenario, a -> web(a) != null && web(a).getProgress() == 100 && a.hasWindowFocus()), "Page and foreground window ready");
        var painted = new java.util.concurrent.CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, a -> web(a).postVisualStateCallback(1, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { painted.countDown(); }
        }));
        assertTrue(painted.await(5, java.util.concurrent.TimeUnit.SECONDS));
    }
    private static void logScreen() {
                var bitmap = instrumentation().getUiAutomation().takeScreenshot();
                var bytes = new java.io.ByteArrayOutputStream();
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes);bitmap.recycle();
                String image = android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP);
                for (int offset = 0; offset < image.length(); offset += 2400)
                    android.util.Log.i("PurlArchiveSnapshot", "IMAGE_SCREEN " + offset + " " + image.substring(offset, Math.min(offset + 2400, image.length())));
    }
    private static int pixels(int red, int green, int blue) {
        var bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(bitmap); int count = 0;
        try {
            for (int y = 0; y < bitmap.getHeight(); y += 4) for (int x = 0; x < bitmap.getWidth(); x += 4) {
                int c = bitmap.getPixel(x, y);
                if (Math.abs(android.graphics.Color.red(c) - red) < 8 && Math.abs(android.graphics.Color.green(c) - green) < 8
                        && Math.abs(android.graphics.Color.blue(c) - blue) < 8) count++;
            }
        } finally { bitmap.recycle(); }
        return count;
    }

    private void activate(String label, String input) {
        activate(label, input, false);
    }
    private void activate(String label, String input, boolean listRow) {
        if (input.equals("touch")) {
            onView(anyOf(withText(label), withContentDescription(label))).perform(click());
            return;
        }
        // A shown dialog can have local view focus before its input window is ready.
        await(() -> read(active, a -> {
            var dialog = linksDialog(a);
            return dialog != null && dialog.isShowing()
                    ? dialog.getWindow().getDecorView().hasWindowFocus() : a.hasWindowFocus();
        }), "Input window ready: " + label);
        AccessibilityNodeInfo node = node(label);
        try {
            if (input.equals("accessibility")) assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            else {
                int count = 0;
                while (!keyboardTarget(node, listRow) && count++ < 24)
                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                assertTrue("Keyboard focus/selection: " + label, keyboardTarget(node, listRow));
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
            }
        } finally { node.recycle(); }
    }
    private boolean keyboardTarget(AccessibilityNodeInfo node, boolean listRow) {
        if (listRow) {
            return read(active, a -> {
                var dialog = linksDialog(a);
                final View row = dialog == null ? null : dialog.findViewById(android.R.id.text1);
                // The themed dialog hosts its own list. Enter activates the selected row.
                return row != null && row.getParent() instanceof android.widget.ListView list
                        && !list.isInTouchMode() && list.hasFocus()
                        && list.getSelectedItemPosition() == list.getPositionForView(row);
            });
        }
        return node.refresh() && node.isFocused();
    }
    private static androidx.appcompat.app.AlertDialog linksDialog(WebActivity activity) {
        try {
            var field = WebActivity.class.getDeclaredField("archiveLinks");field.setAccessible(true);
            var value = field.get(activity);
            var dialog = ArchiveLinksController.class.getDeclaredField("dialog");dialog.setAccessible(true);
            return (androidx.appcompat.app.AlertDialog) dialog.get(value);
        } catch (Exception failure) { throw new AssertionError(failure); }
    }
    private static AccessibilityNodeInfo node(String label) {
        long until = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < until) {
            var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            if (android.os.Build.VERSION.SDK_INT >= 34) automation.clearCache();
            var root = automation.getRootInActiveWindow();
            if (root != null) { try { var found = find(root, label, 0); if (found != null) return found; } finally { root.recycle(); } }
            SystemClock.sleep(40);
        }
        throw new AssertionError("Missing accessible control: " + label);
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, int depth) {
        if (depth > 24) return null;
        if ((label.equalsIgnoreCase(String.valueOf(node.getText())) || label.contentEquals(String.valueOf(node.getContentDescription())))
                && node.isVisibleToUser() && node.isClickable()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) { var child = node.getChild(i); if (child == null) continue;
            try { var found = find(child, label, depth + 1); if (found != null) return found; } finally { child.recycle(); } }
        return null;
    }
    private File file(byte[] bytes) throws Exception {
        File file = File.createTempFile("p035-source-", ".unknown", context.getCacheDir());
        files.add(file); Files.write(file.toPath(), bytes); return file;
    }
    private ActivityScenario<WebActivity> launch() { active = ActivityScenario.launch(new Intent(context, WebActivity.class)); return active; }
    private static WebView web(WebActivity a) { return a.findViewById(R.id.activity_web_view); }
    private static String currentTitle(WebActivity activity) {
        WebView page = web(activity);
        return page == null ? null : page.getTitle();
    }
    private static android.app.Dialog archiveDialog(WebActivity a) {
        try { var f = WebViewExportActivity.class.getDeclaredField("dialog");f.setAccessible(true);return (android.app.Dialog)f.get(a); }
        catch (Exception failure) { throw new AssertionError(failure); }
    }
    private static void select(ActivityScenario<WebActivity> scenario, Uri uri) {
        // Cold launch can mount the shell before archive ownership and the WebView provider are ready.
        await(() -> read(scenario, a -> a.snapshotOwners() != null && a.viewerProviderAvailable()),
                "Archive ownership and viewer provider ready");
        BoundedActivityAction.onActivity(scenario, a -> a.onArchiveSelected(uri));
    }
    private static <T> T read(ActivityScenario<WebActivity> scenario, Function<WebActivity,T> fn) {
        AtomicReference<T> result = new AtomicReference<>();
        BoundedActivityAction.onActivity(scenario, a -> result.set(fn.apply(a))); return result.get();
    }
    private static <T> T onMainRead(WebActivity activity, Function<WebActivity,T> fn) {
        AtomicReference<T> result = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> result.set(fn.apply(activity))); return result.get();
    }
    private static void await(BooleanSupplier condition, String message) {
        long until = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < until) { if (condition.getAsBoolean()) return; SystemClock.sleep(30); }
        fail(message);
    }
}
