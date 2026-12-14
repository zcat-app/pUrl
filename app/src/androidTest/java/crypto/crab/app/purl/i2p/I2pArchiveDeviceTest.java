package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.CheckBox;
import androidx.appcompat.app.AlertDialog;
import androidx.activity.result.ActivityResult;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.ui.web.ArchiveCaptureTestAccess;
import crypto.crab.app.purl.ui.web.ArchiveDocument;
import crypto.crab.app.purl.ui.web.ArchiveTransferProvider;
import crypto.crab.app.purl.ui.web.ViewerUrlTextView;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.WebViewExportActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewerDestination;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Opt-in real I2P capture. No fake route, replacement document, renderer or callback. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class I2pArchiveDeviceTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/en/";

    @Test public void actualI2pCaptureSurvivesRetirementAndReopensOffline() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit owned-emulator I2P archive check", "true".equals(args.getString("purlI2pArchive")));
        final Context context = instrumentation.getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(Integer.parseInt(args.getString("purlI2pArchiveExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertTrue(android.os.Build.VERSION.SDK_INT >= 30); assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit()); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "cell").put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName)
                .put("version", provider.versionName).put("fingerprint", android.os.Build.FINGERPRINT));
        I2pRunAdmission.requireAvailable();
        final I2pController.Preparation previous = I2pLifetimeDeviceTest.main(() ->
                (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE,
                I2pLifetimeDeviceTest.main(() -> previous.owner.snapshot().retirement));
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        assertNotNull(manager); assertNotNull(manager.getRunningAppProcesses());
        for (final var running : manager.getRunningAppProcesses())
            assertNotEquals("No existing private worker is displaced", context.getPackageName() + ":i2p_prepare", running.processName);
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final byte[] priorIdentity = Files.isRegularFile(key) ? I2pLifetimeDeviceTest.boundedIdentity(key) : null;
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context), oldTor = SharedPreferencesUtils.isAppUseTor(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final boolean torRunning = TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class);
        final var external = context.getExternalFilesDir(null); assertNotNull(external);
        final var savedDirectory = new File(external, "SavedWebArchives");
        final Set<String> originalSaved = names(savedDirectory);
        final var captures = new AtomicInteger(); final var pickers = new AtomicInteger(); final var requests = new AtomicInteger();
        File retained = null; byte[] bytes = null; String title = null;
        I2pController.Preparation original = null;
        try (final var observed = ArchiveCaptureTestAccess.observe(captures, intent -> {
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.getAction()); pickers.incrementAndGet();
        })) {
            SharedPreferencesUtils.setAppUseJavascript(context, false); SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false); providerCall(context, "reset");
            final byte[] naming = acceptPublishedName(context);
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
                 final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    observeRequests(activity, requests);
                    assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                });
                I2pBrowsingDeviceTest.await(scenario, activity -> I2pController.get().startRefusal(activity,
                        I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Real foreground/unmetered admission");
                I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
                I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("Preparation never visits", 0, requests.get());
                    assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
                });
                I2pBrowsingDeviceTest.await(scenario, I2pArchiveDeviceTest::loadedI2pPage, 120000,
                        "Actual explicitly loaded I2P page");
                assertTrue(requests.get() > 0);
                original = read(scenario, I2pBrowsingDeviceTest::preparation);
                final var identity = I2pLifetimeDeviceTest.boundedIdentity(key);
                if (priorIdentity != null) assertArrayEquals(priorIdentity, identity);
                title = read(scenario, activity -> ((WebView) activity.findViewById(R.id.activity_web_view)).getTitle());
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertTrue(activity.i2pRendererRoute(view).isCurrent()); assertFalse(view.getSettings().getJavaScriptEnabled());
                    assertEquals(ViewerDestination.Kind.UNSUPPORTED_I2P, ViewerDestination.classifyUrl(view.getUrl()).kind());
                    assertTrue(activity.findViewById(R.id.add_address).performClick());
                    final var dialog = (Dialog) I2pBrowsingDeviceTest.field(activity, "dialog"); assertNotNull(dialog);
                    assertTrue(dialog.findViewById(R.id.dialog_add_archive_mht).performClick());
                });
                I2pBrowsingDeviceTest.await(scenario, activity -> pickers.get() == 1
                        && I2pBrowsingDeviceTest.field(activity, "pendingExport") != null, 35000, "Original capture sealed before picker");
                final Object receipt = read(scenario, I2pArchiveDeviceTest::receipt);
                final Object snapshot = I2pBrowsingDeviceTest.field(receipt, "snapshot");
                final File stage = (File) I2pBrowsingDeviceTest.field(snapshot, "file");
                final var document = (ArchiveDocument) I2pBrowsingDeviceTest.field(snapshot, "document");
                assertEquals(ArchiveDocument.Format.MHT, document.format);
                assertEquals(ViewerDestination.Kind.UNSUPPORTED_I2P, document.sourceKind);
                final var capturedIdentity = Os.stat(stage.getAbsolutePath());
                bytes = bounded(stage); assertEquals(1, captures.get()); assertEquals(0, providerCall(context, "status").getInt("opened"));
                final int requestsBefore = requests.get();
                scenario.recreate(); I2pBrowsingDeviceTest.awaitReady(scenario, 15000);
                assertSame(original, read(scenario, I2pBrowsingDeviceTest::preparation));
                assertSame(receipt, read(scenario, I2pArchiveDeviceTest::receipt));
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("Recreation never replays", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                    observeRequests(activity, requests);
                });
                assertEquals(1, captures.get()); assertEquals(1, pickers.get()); assertEquals(requestsBefore, requests.get());
                scenario.moveToState(Lifecycle.State.CREATED);
                final var retiring = original;
                await(() -> I2pLifetimeDeviceTest.main(() -> retiring.owner.snapshot().retirement) == I2pGenerationOwner.Retirement.COMPLETE,
                        30000, "Original I2P retirement while picker is away");
                assertRetired(original); assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
                scenario.moveToState(Lifecycle.State.STARTED);
                BoundedActivityAction.onActivity(scenario, activity -> deliver(activity, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export")));
                assertEquals(0, providerCall(context, "status").getInt("opened"));
                assertFalse(read(scenario, activity -> (Boolean) I2pBrowsingDeviceTest.field(
                        I2pBrowsingDeviceTest.field(activity, "archiveJob"), "submitted")));
                scenario.moveToState(Lifecycle.State.RESUMED);
                I2pBrowsingDeviceTest.await(scenario, activity -> I2pBrowsingDeviceTest.field(activity, "archiveJob") == null
                        && providerCall(context, "status").getInt("closed") == 1, 15000, "Sealed export after original route retired");
                assertRetired(original); assertEquals(1, captures.get()); assertEquals(1, pickers.get()); assertEquals(requestsBefore, requests.get());
                final var newlySaved = new ArrayList<File>();
                for (final File file : savedDirectory.listFiles()) if (file.isFile() && !originalSaved.contains(file.getName())) newlySaved.add(file);
                assertEquals(1, newlySaved.size());
                final File savedOriginal = newlySaved.get(0); assertArrayEquals(bytes, bounded(savedOriginal));
                final var publishedIdentity = Os.stat(savedOriginal.getAbsolutePath());
                assertEquals(capturedIdentity.st_dev, publishedIdentity.st_dev); assertEquals(capturedIdentity.st_ino, publishedIdentity.st_ino);
                assertFalse("Publication moved the original stage", stage.exists()); retained = savedOriginal;
                try (final var input = context.getContentResolver().openInputStream(ArchiveTransferProvider.uri("export"))) {
                    assertNotNull(input); final byte[] copy = I2pLifetimeDeviceTest.boundedInput(input, ArchiveDocument.INPUT_LIMIT);
                    assertTrue(copy.length <= ArchiveDocument.INPUT_LIMIT); assertArrayEquals(bytes, copy);
                }
                final int opened = providerCall(context, "status").getInt("opened");
                BoundedActivityAction.onActivity(scenario, activity -> deliver(activity, true, Activity.RESULT_OK, ArchiveTransferProvider.uri("export")));
                assertEquals(opened, providerCall(context, "status").getInt("opened"));
                assertEquals(1, captures.get()); assertEquals(requestsBefore, requests.get());
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                });
                emit(new JSONObject().put("event", "sealed_export_after_retirement").put("bytes", bytes.length)
                        .put("captures", captures.get()).put("picker_launches", pickers.get()).put("replayed_requests", requests.get() - requestsBefore));
            }
            assertNotNull(retained); assertNotNull(bytes); assertNotNull(title);
            final File saved = retained; final String expectedTitle = title; final int beforeOffline = requests.get();
            try (final ActivityScenario<WebActivity> offline = ActivityScenario.launch(new Intent(context, WebActivity.class));
                 final var finish = BoundedActivityAction.finishBeforeClose(offline)) {
                BoundedActivityAction.onActivity(offline, activity -> {
                    observeRequests(activity, requests); deliver(activity, false, Activity.RESULT_OK, Uri.fromFile(saved));
                });
                await(() -> read(offline, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    return view != null && expectedTitle.equals(view.getTitle()) && view.getProgress() == 100;
                }), 15000, "Separate explicit offline import");
                final Object snapshot = read(offline, activity -> I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "archiveCommitted"), "snapshot"));
                assertArrayEquals(bytes, bounded((File) I2pBrowsingDeviceTest.field(snapshot, "file")));
                BoundedActivityAction.onActivity(offline, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertFalse(view.getSettings().getJavaScriptEnabled()); assertTrue(view.getSettings().getBlockNetworkLoads());
                    assertEquals(activity.getString(R.string.destination_offline_snapshot) + "\n"
                                    + DestinationLabels.savedSource(activity, ViewerDestination.Kind.UNSUPPORTED_I2P),
                            ((TextView) activity.findViewById(R.id.archive_source_category)).getText().toString());
                    assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                });
                assertRetired(original); assertSame(original, I2pLifetimeDeviceTest.main(() ->
                        I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
                assertEquals(1, captures.get()); assertEquals(1, pickers.get()); assertEquals(beforeOffline, requests.get());
                assertEquals(torRunning, TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
                assertArrayEquals(naming, currentNaming(context));
                emit(new JSONObject().put("event", "offline_roundtrip").put("bytes", bytes.length).put("category", "I2P_EEPSITE")
                        .put("new_router", false).put("scripts", false).put("network_blocked", true));
            }
        } finally {
            try {
                I2pLifetimeDeviceTest.awaitControllerRetirement(previous);
                if (priorIdentity != null) assertArrayEquals(priorIdentity, I2pLifetimeDeviceTest.boundedIdentity(key));
            } finally {
                providerCall(context, "release");
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs); SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
                if (retained != null && !originalSaved.contains(retained.getName())) Files.deleteIfExists(retained.toPath());
            }
        }
    }

    @Test public void actualI2pChildRetiresParentAndReturnsToExactOfflineBytes() throws Exception {
        final Context context = requireChildCell();
        I2pRunAdmission.requireAvailable();
        final var previous = I2pLifetimeDeviceTest.main(() ->
                (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE,
                I2pLifetimeDeviceTest.main(() -> previous.owner.snapshot().retirement));
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        assertNotNull(manager); assertNotNull(manager.getRunningAppProcesses());
        for (final var process : manager.getRunningAppProcesses())
            assertNotEquals("Existing workers are never displaced", context.getPackageName() + ":i2p_prepare", process.processName);
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final byte[] priorIdentity = Files.isRegularFile(key) ? I2pLifetimeDeviceTest.boundedIdentity(key) : null;
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context), oldTor = SharedPreferencesUtils.isAppUseTor(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final boolean torRunning = TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class);
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var childOwner = new AtomicReference<I2pVisitActivity>();
        final var parentRequests = new AtomicInteger(); final var childRequests = new AtomicInteger();
        final File source = File.createTempFile("p053-owned-archive-child-", ".html", context.getCacheDir());
        final var monitor = instrumentation.addMonitor(I2pVisitActivity.class.getName(), null, false);
        final byte[] bytes = ("<!doctype html><title>P053_LOCAL_PARENT</title><a href='" + URL + "'>I2P project</a>").getBytes(StandardCharsets.UTF_8);
        try {
            SharedPreferencesUtils.setAppUseJavascript(context, false); SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final byte[] naming = acceptPublishedName(context);
            Files.write(source.toPath(), bytes);
            try (final ActivityScenario<WebActivity> parent = ActivityScenario.launch(new Intent(context, WebActivity.class));
                 final var finish = BoundedActivityAction.finishBeforeClose(parent)) {
                BoundedActivityAction.onActivity(parent, activity -> {
                    activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    observeRequests(activity, parentRequests); deliver(activity, false, Activity.RESULT_OK, Uri.fromFile(source));
                });
                await(() -> read(parent, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    return view != null && "P053_LOCAL_PARENT".equals(view.getTitle()) && view.getProgress() == 100;
                }), 15000, "Actual original local snapshot");
                final WebActivity originalParent = read(parent, activity -> activity);
                final Object committed = read(parent, activity -> I2pBrowsingDeviceTest.field(activity, "archiveCommitted"));
                final Object snapshot = I2pBrowsingDeviceTest.field(committed, "snapshot");
                final File stage = (File) I2pBrowsingDeviceTest.field(snapshot, "file");
                final ArchiveDocument document = (ArchiveDocument) I2pBrowsingDeviceTest.field(snapshot, "document");
                assertArrayEquals(bytes, bounded(stage)); assertEquals(ViewerDestination.Kind.INVALID, document.sourceKind);
                assertEquals(1, document.index.links.size()); assertEquals(URL, document.index.links.get(0).url);
                final WebView originalView = read(parent, activity -> activity.findViewById(R.id.activity_web_view));
                final Object reader = read(parent, activity -> {
                    final var readers = (java.util.List<?>) I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "renderer"), "readers");
                    assertEquals(1, readers.size()); return readers.get(0);
                });
                BoundedActivityAction.onActivity(parent, I2pArchiveDeviceTest::assertLocalParent);
                Files.delete(source.toPath()); // Recovery must use committed bytes, never the original URI.
                final var destroyed = new AtomicReference<WebView>(); final var liveAtDestroy = new AtomicBoolean();
                final var releasedAtLaunch = new AtomicBoolean(); final var rendererAbsentAtLaunch = new AtomicBoolean();
                final var retainedAtLaunch = new AtomicBoolean(); final var launchAvailability = new AtomicReference<NativeFormProxyCoordinator.Availability>();
                final var launchIntent = new AtomicReference<Intent>(); final var launches = new AtomicInteger();
                try (final var observed = ArchiveCaptureTestAccess.observeChild(view -> {
                    if (view == originalView) {
                        destroyed.set(view); liveAtDestroy.set(!(Boolean) I2pBrowsingDeviceTest.field(reader, "released"));
                    }
                }, intent -> {
                    launches.incrementAndGet(); launchIntent.set(new Intent(intent));
                    releasedAtLaunch.set((Boolean) I2pBrowsingDeviceTest.field(reader, "released"));
                    rendererAbsentAtLaunch.set(I2pBrowsingDeviceTest.field(originalParent, "renderer") == null);
                    retainedAtLaunch.set(I2pBrowsingDeviceTest.field(originalParent, "archiveCommitted") == committed);
                    launchAvailability.set(NativeFormProxyCoordinator.getInstance(context).availability());
                })) {
                    BoundedActivityAction.onActivity(parent, activity -> {
                        openChildConfirmation(activity);
                        assertTrue(linksDialog(activity).getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
                        assertLocalParent(activity);
                    });
                    assertEquals(0, launches.get()); assertEquals(0, parentRequests.get());
                    assertSame(previous, I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
                    assertEquals(torRunning, TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
                    BoundedActivityAction.onActivity(parent, activity -> {
                        openChildConfirmation(activity);
                        assertTrue(linksDialog(activity).getButton(AlertDialog.BUTTON_POSITIVE).performClick());
                    });
                    final var shown = instrumentation.waitForMonitorWithTimeout(monitor, 10000); assertTrue(shown instanceof I2pVisitActivity);
                    final I2pVisitActivity child = (I2pVisitActivity) shown; childOwner.set(child);
                    I2pLifetimeDeviceTest.main(() -> {
                        assertSame(originalView, destroyed.get()); assertTrue(liveAtDestroy.get()); assertTrue(releasedAtLaunch.get());
                        assertTrue(rendererAbsentAtLaunch.get()); assertTrue(retainedAtLaunch.get());
                        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, launchAvailability.get());
                        assertEquals(1, launches.get()); assertEquals(URL, launchIntent.get().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                        assertNotNull(I2pBrowsingDeviceTest.field(child, "archiveEntry"));
                        assertTrue((Boolean) I2pBrowsingDeviceTest.field(child, "entryAdmitted"));
                        assertNull(I2pBrowsingDeviceTest.preparation(child));
                        child.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        observeRequests(child, childRequests); return null;
                    });
                    assertEquals(0, childRequests.get()); assertEquals(0, parentRequests.get());
                    await(() -> I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.canStart(child)
                            && I2pController.get().startRefusal(child, I2pVisitDestination.parse(URL))
                            == I2pController.StartRefusal.NONE), 15000, "Actual foreground child admission and mounted Start");
                    final boolean firstIdentity = !Files.exists(root);
                    I2pLifetimeDeviceTest.main(() -> {
                        assertNull(I2pBrowsingDeviceTest.preparation(child));
                        assertFalse(child.findViewById(R.id.i2p_visit_load).isEnabled());
                        assertEquals("The child makes no requests before explicit Start", 0, childRequests.get());
                        assertTrue(child.findViewById(R.id.i2p_visit_start).isEnabled());
                        assertTrue(child.findViewById(R.id.i2p_visit_start).performClick());
                        return null;
                    });
                    await(() -> I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(child, "confirmation") != null),
                            5000, "Child identity observation");
                    I2pLifetimeDeviceTest.main(() -> {
                        final var confirmation = (AlertDialog) I2pBrowsingDeviceTest.field(child, "confirmation"); assertNotNull(confirmation);
                        I2pBrowsingDeviceTest.consent(confirmation, firstIdentity);
                        assertTrue(confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick()); return null;
                    });
                    await(() -> I2pLifetimeDeviceTest.main(() -> {
                        final var current = I2pBrowsingDeviceTest.preparation(child);
                        return current != null && current != previous && I2pController.get().ownerFor(current, child) != null;
                    }), 15000, "Confirmed child establishes its original preparation");
                    final I2pController.Preparation original = I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.preparation(child));
                    await(() -> I2pLifetimeDeviceTest.main(() -> {
                        assertSame(original, I2pBrowsingDeviceTest.preparation(child));
                        if (original.owner.snapshot().cause != null) fail("Actual child startup stopped: " + original.owner.snapshot().cause);
                        return child.findViewById(R.id.i2p_visit_load).isEnabled();
                    }), 10 * 60 * 1000L, "Real child router/client/native route");
                    assertEquals("Start prepares an empty route", 0, childRequests.get());
                    final var childCalls = new I2pDebuggerCallObservation();
                    I2pLifetimeDeviceTest.main(() -> {
                        final WebView view = child.findViewById(R.id.activity_web_view);
                        final var route = child.i2pRendererRoute(view);
                        assertTrue(route.isCurrent()); assertFalse(view.getSettings().getJavaScriptEnabled());
                        observeOriginalCalls(route, childCalls);
                        assertTrue(child.findViewById(R.id.i2p_visit_load).performClick()); return null;
                    });
                    try {
                        await(() -> I2pLifetimeDeviceTest.main(() -> loadedI2pPage(child)),
                                120000, "Actual child explicitly loaded public I2P page");
                    } catch (Exception | AssertionError failure) {
                        // Preserve the original failure before finish/retirement changes its Call.
                        android.util.Log.i("P053ArchiveCalls", "child_failed_before_teardown:" + childCalls.freeze());
                        throw failure;
                    }
                    android.util.Log.i("P053ArchiveCalls", "child_loaded_original:" + childCalls.snapshot());
                    final byte[] identity = I2pLifetimeDeviceTest.boundedIdentity(key);
                    if (priorIdentity != null) assertArrayEquals(priorIdentity, identity);
                    final int requestsAtStop = I2pLifetimeDeviceTest.main(() -> {
                        final var confirmation = I2pBrowsingDeviceTest.stopDecision(child);
                        assertTrue(confirmation.findViewById(R.id.i2p_connection_confirm_stop).performClick());
                        // Admitted-request observations are delivered on this same UI thread.
                        return childRequests.get();
                    });
                    assertTrue("The explicit child Load admitted requests", requestsAtStop > 0);
                    await(() -> I2pLifetimeDeviceTest.main(() -> original.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE),
                            30000, "Original real child Stop retirement");
                    assertRetired(original, I2pGenerationOwner.Cause.STOP);
                    assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key)); assertArrayEquals(naming, currentNaming(context));
                    I2pLifetimeDeviceTest.main(() -> { child.finish(); return null; });
                    await(() -> I2pLifetimeDeviceTest.main(child::isDestroyed), 10000, "Original child actually destroyed");
                    await(() -> read(parent, Activity::hasWindowFocus), 10000, "Original offline parent foreground");
                    BoundedActivityAction.onActivity(parent, activity -> {
                        assertNull(I2pBrowsingDeviceTest.field(activity, "renderer"));
                        assertSame(committed, I2pBrowsingDeviceTest.field(activity, "archiveCommitted"));
                    });
                    parent.recreate();
                    BoundedActivityAction.onActivity(parent, activity -> {
                        observeRequests(activity, parentRequests);
                        assertNull(I2pBrowsingDeviceTest.field(activity, "renderer"));
                        assertSame(committed, I2pBrowsingDeviceTest.field(activity, "archiveCommitted"));
                        assertTrue(activity.findViewById(R.id.archive_display_snapshot).performClick());
                    });
                    await(() -> read(parent, activity -> {
                        final WebView view = activity.findViewById(R.id.activity_web_view);
                        return view != null && "P053_LOCAL_PARENT".equals(view.getTitle()) && view.getProgress() == 100;
                    }), 15000, "Explicit local reconstruction without original source URI");
                    BoundedActivityAction.onActivity(parent, I2pArchiveDeviceTest::assertLocalParent);
                    assertArrayEquals(bytes, bounded(stage)); assertEquals(URL, document.index.links.get(0).url);
                    assertEquals(0, parentRequests.get()); assertEquals(requestsAtStop, childRequests.get()); assertEquals(1, launches.get());
                    assertSame(original, I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
                    assertRetired(original, I2pGenerationOwner.Cause.STOP);
                    assertEquals(torRunning, TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
                    emit(new JSONObject().put("event", "actual_child_stop_local_recovery").put("bytes", bytes.length)
                            .put("launches", launches.get()).put("old_reader_released", releasedAtLaunch.get())
                            .put("parent_requests", parentRequests.get()).put("child_requests", requestsAtStop).put("source_exists", source.exists()));
                } finally {
                    final var child = childOwner.get();
                    if (child != null) I2pLifetimeDeviceTest.main(() -> { if (!child.isDestroyed()) child.finish(); return null; });
                    I2pLifetimeDeviceTest.awaitControllerRetirement(previous);
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor); Files.deleteIfExists(source.toPath());
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs); SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static Context requireChildCell() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit owned-emulator I2P archive check", "true".equals(args.getString("purlI2pArchive")));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(Integer.parseInt(args.getString("purlI2pArchiveExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertTrue(android.os.Build.VERSION.SDK_INT >= 30); assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit()); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "child_cell").put("sdk", android.os.Build.VERSION.SDK_INT).put("abi", "x86_64")
                .put("page_size", 4096).put("provider", provider.packageName).put("version", provider.versionName)
                .put("fingerprint", android.os.Build.FINGERPRINT));
        return context;
    }
    private static void assertLocalParent(WebActivity activity) {
        final WebView view = activity.findViewById(R.id.activity_web_view); assertNotNull(view);
        assertFalse(view.getSettings().getJavaScriptEnabled()); assertTrue(view.getSettings().getLoadsImagesAutomatically());
        assertTrue(view.getSettings().getBlockNetworkLoads()); assertFalse(view.getSettings().getAllowContentAccess());
        assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
        assertEquals(activity.getString(R.string.destination_offline_snapshot) + "\n" + activity.getString(R.string.destination_source_unknown),
                ((TextView) activity.findViewById(R.id.archive_source_category)).getText().toString());
    }
    private static AlertDialog linksDialog(WebActivity activity) {
        return (AlertDialog) I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "archiveLinks"), "dialog");
    }
    private static void openChildConfirmation(WebActivity activity) {
        assertTrue(activity.findViewById(R.id.archive_links).performClick());
        final var dialog = linksDialog(activity); assertNotNull(dialog);
        final var list = findShownView(dialog.getWindow().getDecorView(), ListView.class);
        assertNotNull(list); assertTrue(list.isShown()); assertEquals(1, list.getCount());
        final var adapter = list.getAdapter();
        assertTrue(adapter.getItem(0).toString().contains(activity.getString(R.string.destination_eepsite)));
        assertTrue(list.performItemClick(adapter.getView(0, null, list), 0, adapter.getItemId(0)));
        final var confirmation = linksDialog(activity); assertNotNull(confirmation);
        final var message = findShownView(confirmation.getWindow().getDecorView(), ViewerUrlTextView.class);
        assertNotNull("The rendered consent owns the complete message", message);
        final String text = message.getText().toString();
        assertEquals(activity.getString(R.string.archive_i2p_confirmation, URL, activity.getString(R.string.i2p_visit_start),
                activity.getString(R.string.load_page)), text);
    }

    private static <T extends View> T findShownView(View view, Class<T> type) {
        if (!view.isShown()) return null;
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final var found = findShownView(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean loadedI2pPage(I2pVisitActivity activity) {
        final TextView label = activity.findViewById(R.id.viewer_page_summary);
        final String outcome = String.valueOf(label.getTag(R.id.viewer_page_summary));
        if ("FAILED".equals(outcome)) fail("Actual I2P page failed: " + label.getText());
        final WebView view = activity.findViewById(R.id.activity_web_view);
        return "LOADED".equals(outcome)
                && activity.getString(R.string.viewer_page_loaded).substring(2).contentEquals(label.getText())
                && view != null && view.getProgress() == 100 && view.getTitle() != null && view.getTitle().contains("I2P");
    }

    private static byte[] acceptPublishedName(Context context) throws Exception {
        final String destination;
        try (final var input = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("i2p-project-destination.txt")) {
            final byte[] bytes = I2pLifetimeDeviceTest.boundedInput(input, 4096); assertTrue(bytes.length <= 4096);
            destination = new String(bytes, StandardCharsets.US_ASCII).trim();
        }
        try (final var store = AndroidI2pNamingFiles.open(context)) {
            final var current = store.refresh();
            assertTrue(current.status == I2pNamingStore.Status.NEVER_INITIALIZED || current.status == I2pNamingStore.Status.PRESENT);
            final var entries = new ArrayList<I2pNamingCodec.Entry>(); if (current.snapshot != null) entries.addAll(current.snapshot.entries);
            final var prior = entries.stream().filter(entry -> entry.name.equals("i2p-projekt.i2p")).findFirst();
            if (prior.isPresent()) assertEquals("Existing mappings are never replaced", destination, prior.get().destination);
            else {
                entries.add(new I2pNamingCodec.Entry("i2p-projekt.i2p", destination, "Explicit published I2P project integration fixture"));
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(store.prepare(current, entries)).status);
            }
        }
        return currentNaming(context);
    }
    private static byte[] currentNaming(Context context) throws Exception {
        try (final var store = AndroidI2pNamingFiles.open(context)) {
            final var current = store.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
            return I2pNamingCodec.encode(current.snapshot);
        }
    }
    private static void assertRetired(I2pController.Preparation original) throws Exception {
        assertRetired(original, I2pGenerationOwner.Cause.BACKGROUND);
    }
    private static void assertRetired(I2pController.Preparation original, I2pGenerationOwner.Cause cause) throws Exception {
        assertNotNull(original);
        I2pLifetimeDeviceTest.main(() -> {
            assertEquals(cause, original.owner.snapshot().cause);
            assertEquals(I2pGenerationOwner.Retirement.COMPLETE, original.owner.snapshot().retirement);
            assertTrue(original.binderDead.get()); assertTrue(original.processAbsent); assertTrue(original.namingReleased);
            assertNotNull(original.retiredWriter); assertTrue(original.renderers.isEmpty()); return null;
        });
        assertTrue(I2pProcessIdentity.retired(original.workerIdentity));
    }
    private static Object receipt(I2pVisitActivity activity) {
        final var pending = I2pBrowsingDeviceTest.field(activity, "pendingExport"); assertNotNull(pending);
        return I2pBrowsingDeviceTest.field(pending, "receipt");
    }
    private static void observeRequests(WebActivity activity, AtomicInteger requests) {
        try { final var field = WebActivity.class.getDeclaredField("admittedRequestObserverForTests"); field.setAccessible(true);
            field.set(activity, (Consumer<Object>) ignored -> requests.incrementAndGet()); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static void observeOriginalCalls(I2pController.RendererRoute route, I2pDebuggerCallObservation observation)
            throws ReflectiveOperationException, java.io.IOException {
        final var field = I2pController.RendererRoute.class.getDeclaredField("client"); field.setAccessible(true);
        final var client = route.client();
        final var observed = client.newBuilder().addInterceptor(chain -> {
            final var attempt = observation.observe(chain.call());
            try { return chain.proceed(chain.request()); }
            catch (java.io.IOException failure) {
                if (attempt != null) attempt.interceptorFailed(failure);
                throw failure;
            }
        }).build();
        assertSame(client.connectionPool(), observed.connectionPool());
        assertEquals(client.protocols(), observed.protocols());
        assertSame(client.eventListenerFactory(), observed.eventListenerFactory());
        field.set(route, observed);
    }
    private static void deliver(WebActivity activity, boolean exporting, int result, Uri uri) {
        try {
            final var method = WebViewExportActivity.class.getDeclaredMethod(exporting ? "handleExportArchiveFileResult" : "handleImportArchiveFileResult", ActivityResult.class);
            method.setAccessible(true); method.invoke(activity, new ActivityResult(result, uri == null ? null : new Intent().setData(uri)));
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static android.os.Bundle providerCall(Context context, String method) {
        return context.getContentResolver().call(ArchiveTransferProvider.uri("import"), method, null, null);
    }
    private static Set<String> names(File directory) {
        final var result = new HashSet<String>(); final File[] files = directory.listFiles();
        if (files != null) for (final File file : files) if (file.isFile()) result.add(file.getName()); return result;
    }
    private static byte[] bounded(File file) throws Exception {
        try (final var input = Files.newInputStream(file.toPath())) {
            final byte[] bytes = I2pLifetimeDeviceTest.boundedInput(input, ArchiveDocument.INPUT_LIMIT);
            assertTrue(bytes.length > 0 && bytes.length <= ArchiveDocument.INPUT_LIMIT); return bytes;
        }
    }
    private static <A extends WebActivity, T> T read(ActivityScenario<A> scenario, java.util.function.Function<A, T> observation) {
        final var value = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> value.set(observation.apply(activity)));
        return value.get();
    }
    @FunctionalInterface private interface Check { boolean get() throws Exception; }
    private static void await(Check check, long timeout, String label) throws Exception {
        final long end = SystemClock.elapsedRealtime() + timeout;
        do { if (check.get()) return; SystemClock.sleep(50); } while (SystemClock.elapsedRealtime() < end);
        fail(label + " did not complete within its functional deadline");
    }
    private static void emit(JSONObject event) { android.util.Log.i("PurlI2pArchive053", event.toString()); }
}
