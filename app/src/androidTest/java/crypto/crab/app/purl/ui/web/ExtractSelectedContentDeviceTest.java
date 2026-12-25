package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.webkit.ValueCallback;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import okhttp3.OkHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Ordinary Direct viewer and Library. Only the test HTTPS response and explicitly held failures are synthetic. */
@RunWith(AndroidJUnit4.class)
public class ExtractSelectedContentDeviceTest {
    private static final String PAGE = "https://owned-extraction.example/page";
    private static final String SECOND = "https://owned-extraction.example/second";
    private final AtomicInteger requests = new AtomicInteger(), captures = new AtomicInteger(), pickers = new AtomicInteger();
    private final CountDownLatch deliver = new CountDownLatch(1);
    private final AtomicReference<ValueCallback<String>> held = new AtomicReference<>();
    private Context context;
    private boolean tor, js, safe;
    private Field client;
    private OkHttpClient original, fixture;
    private android.app.Instrumentation.ActivityMonitor libraryLaunch;

    @Before public void setup() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        context = instrumentation.getTargetContext();
        tor = SharedPreferencesUtils.isAppUseTor(context);
        js = SharedPreferencesUtils.isAppUseJavascript(context);
        safe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        original = TorUtils.getHttpClient(false);
        client = TorUtils.class.getDeclaredField("httpClientNoTor");
        client.setAccessible(true);
        fixture = original.newBuilder().dispatcher(new okhttp3.Dispatcher())
                .connectionPool(new okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
                .addInterceptor(chain -> {
                    requests.incrementAndGet();
                    final boolean second = SECOND.equals(chain.request().url().toString());
                    if ((!second && !PAGE.equals(chain.request().url().toString())) || !"GET".equals(chain.request().method()))
                        throw new IOException("Unexpected fixture request");
                    try {
                        if (!deliver.await(20, TimeUnit.SECONDS)) throw new IOException("Fixture held too long");
                    } catch (InterruptedException stopped) { throw new IOException(stopped); }
                    return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200).message("OK").header("Content-Type","text/html; charset=utf-8")
                            .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(
                                    "<!doctype html><html><head><title>" + (second ? "second-probe" : "extract-probe") + "</title><link rel=icon href='data:,'></head>"
                                            + "<body><p>Owned selection fixture</p></body></html>",
                                    okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
                }).build();
        client.set(null, fixture);
        WebViewExportActivity.beforeArchivePickerLaunchForTests = intent -> pickers.incrementAndGet();
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            captures.incrementAndGet();
            view.saveWebArchive(path, false, callback);
        };
        libraryLaunch = instrumentation.addMonitor(PrivateLibraryActivity.class.getName(), null, false);
    }

    @After public void restore() throws Exception {
        deliver.countDown();
        try {
            releaseHeld();
            closeLibrary();
            await(() -> active() == null, "Private storage owner retired after the test");
        } finally {
            if (libraryLaunch != null) InstrumentationRegistry.getInstrumentation().removeMonitor(libraryLaunch);
            WebViewExportActivity.beforeArchivePickerLaunchForTests = null;
            WebViewExportActivity.archiveCaptureInvokerForTests = null;
            if (client != null) client.set(null, original);
            if (fixture != null) {
                fixture.dispatcher().executorService().shutdownNow();
                fixture.connectionPool().evictAll();
            }
            SharedPreferencesUtils.setAppUseTor(context, tor);
            SharedPreferencesUtils.setAppUseJavascript(context, js);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, safe);
        }
    }

    private static <T> T main(Supplier<T> read) {
        final var result = new AtomicReference<T>();
        BoundedActivityAction.onMain(() -> result.set(read.get()), 5000);
        return result.get();
    }

    private static void await(BooleanSupplier condition, String reason) {
        final long deadline = SystemClock.elapsedRealtime() + 30000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(40);
        }
        fail(reason);
    }

    private static Object field(Class<?> owner, Object instance, String name) {
        try {
            final var f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(instance);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static PrivateLibrarySession active() {
        synchronized (PrivateLibrarySession.class) {
            return (PrivateLibrarySession) field(PrivateLibrarySession.class, null, "active");
        }
    }

    private static PrivateLibraryActivity resumedLibrary() {
        for (final var activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
            if (activity instanceof PrivateLibraryActivity library && !library.isFinishing()) return library;
        return null;
    }

    private static void closeLibrary() {
        BoundedActivityAction.onMain(() -> {
            final var library = resumedLibrary();
            if (library != null) library.finish();
        }, 5000);
    }

    private static Dialog dialog(WebActivity viewer) {
        return (Dialog) field(WebViewExportActivity.class, viewer, "dialog");
    }

    private ActivityScenario<WebActivity> launch() {
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, PAGE));
    }

    private static Dialog save(WebActivity viewer) {
        assertTrue(viewer.findViewById(R.id.add_address).performClick());
        final var sheet = dialog(viewer);
        assertNotNull(sheet);
        assertTrue(sheet.findViewById(R.id.dialog_add_address_book).isShown());
        return sheet;
    }

    private static void loaded(ActivityScenario<WebActivity> scenario, String title) {
        ViewerTestReadiness.awaitTitle(scenario, title, 15000);
        await(() -> main(() -> {
            final var ready = new java.util.concurrent.atomic.AtomicBoolean();
            scenario.onActivity(viewer -> ready.set(viewer.canCaptureArchive()));
            return ready.get();
        }), "Loaded page ready for capture");
    }

    private static void extract(ActivityScenario<WebActivity> scenario) {
        loaded(scenario, "extract-probe");
        BoundedActivityAction.onActivity(scenario, viewer -> {
            final var sheet = save(viewer);
            assertTrue(sheet.findViewById(R.id.dialog_add_archive_mht).isShown());
            final var row = sheet.findViewById(R.id.dialog_extract_selected);
            assertTrue(row.isShown());
            assertTrue(row.performClick());
        });
    }

    @Test public void loadedPageOpensComposerOnceAndDiscardsPrivateSource() {
        deliver.countDown();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            final var viewer = new AtomicReference<WebActivity>();
            BoundedActivityAction.onActivity(scenario, viewer::set);
            try {
                extract(scenario);
                await(() -> main(() -> resumedLibrary() != null), "Native capture opened Library");
                final var first = main(ExtractSelectedContentDeviceTest::resumedLibrary);
                final var session = active();
                assertNotNull(session);
                final var source = main(() -> {
                    assertSame(session, field(PrivateLibraryActivity.class, first, "session"));
                    assertNull(first.getIntent().getData());
                    assertNull(first.getIntent().getClipData());
                    assertEquals(PrivateLibrarySession.State.SELECT, session.state);
                    assertFalse(session.busy);
                    assertEquals(0, session.draft.count());
                    assertEquals("", session.source);
                    assertNull(session.item);
                    assertEquals(OwnedLibraryClient.Kind.RAW_PAGE, session.original.kind());
                    assertTrue(session.original.length() > 0 && session.original.length() <= ArchiveDocument.INPUT_LIMIT);
                    final RecyclerView rows = first.findViewById(R.id.library_rows);
                    rows.scrollToPosition(2);
                    return session.original;
                });
                await(() -> main(() -> first.findViewById(R.id.library_candidate) != null), "Saved text candidate rendered");
                BoundedActivityAction.onMain(() -> {
                    final EditText input = first.findViewById(R.id.library_candidate);
                    final int from = input.getText().toString().indexOf("selection");
                    assertTrue(from >= 0);
                    assertTrue(input.requestFocus());
                    input.setSelection(from, from + "selection".length());
                    assertTrue(first.findViewById(R.id.library_add_range).performClick());
                    assertEquals("selection", session.draft.selections().get(0).text());
                    first.recreate();
                }, 5000);
                await(() -> main(() -> resumedLibrary() != null && resumedLibrary() != first), "Recreated composer");
                BoundedActivityAction.onMain(() -> {
                    final var library = resumedLibrary();
                    assertSame(session, field(PrivateLibraryActivity.class, library, "session"));
                    assertSame(source, session.original);
                    assertEquals(PrivateLibrarySession.State.SELECT, session.state);
                    assertEquals("selection", session.draft.selections().get(0).text());
                    assertTrue(library.findViewById(R.id.library_back).performClick());
                    final var confirmation = (AlertDialog) field(PrivateLibraryActivity.class, library, "confirmation");
                    assertEquals(library.getString(R.string.draft_keep_editing),
                            confirmation.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
                    assertEquals(library.getString(R.string.library_delete_pending_short),
                            confirmation.getButton(DialogInterface.BUTTON_NEGATIVE).getText().toString());
                    assertTrue(confirmation.getButton(DialogInterface.BUTTON_NEGATIVE).performClick());
                }, 5000);
                await(() -> main(() -> !session.busy && session.state == PrivateLibrarySession.State.LIBRARY),
                        "Confirmed discard returned to Library without a Raw decision");
                BoundedActivityAction.onMain(() -> {
                    assertNull(session.original);
                    assertNull(session.draft);
                    assertFalse(session.items.stream().anyMatch(item -> item.id() == source.id()));
                    assertTrue(((java.util.Map<?,?>)field(PrivateLibrarySession.class, session, "pending")).isEmpty());
                }, 5000);
                assertEquals(1, captures.get());
                assertEquals(1, requests.get());
                assertEquals(0, pickers.get());
            } finally {
                closeLibrary();
                // ActivityScenario cannot close during the transient RESTARTED stage.
                await(() -> main(() -> ActivityLifecycleMonitorRegistry.getInstance()
                                .getLifecycleStageOf(viewer.get()) == Stage.RESUMED),
                        "Original viewer resumed after closing Library");
            }
        }
    }

    @Test public void loadingPageOffersOnlyBookmark() {
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            try {
                await(() -> requests.get() == 1, "Local fixture is holding the document response");
                BoundedActivityAction.onActivity(scenario, viewer -> {
                    assertFalse(viewer.canCaptureArchive());
                    final var sheet = save(viewer);
                    for (int id : new int[]{R.id.dialog_add_archive_mht,R.id.dialog_extract_selected,
                            R.id.save_sheet_divider,R.id.save_extract_divider})
                        assertEquals(View.GONE, sheet.findViewById(id).getVisibility());
                    assertTrue(sheet.findViewById(R.id.dialog_archive_unavailable).isShown());
                    assertTrue(sheet.findViewById(R.id.dialog_add_close).performClick());
                });
            } finally { deliver.countDown(); }
            ViewerTestReadiness.awaitTitle(scenario,"extract-probe",15000);
            assertEquals(0, captures.get());
            assertEquals(0, pickers.get());
            assertEquals(0, libraryLaunch.getHits());
        }
    }

    private void holdCapture() {
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            captures.incrementAndGet();
            held.set(callback);
        };
        deliver.countDown();
    }

    private void releaseHeld() {
        BoundedActivityAction.onMain(() -> {
            final var callback = held.getAndSet(null);
            if (callback != null) callback.onReceiveValue(null);
        }, 5000);
    }

    @Test public void cancelWaitsForOriginalCallbackWithoutLaunching() {
        holdCapture();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            extract(scenario);
            await(() -> held.get() != null, "Original invocation reached");
            final var owner = active();
            assertNotNull(owner);
            BoundedActivityAction.onActivity(scenario, viewer -> {
                assertTrue(dialog(viewer).findViewById(R.id.info_close).performClick());
                assertNull(dialog(viewer));
                assertNull(field(WebViewExportActivity.class, viewer, "archiveJob"));
            });
            assertSame(owner, active());
            releaseHeld();
            await(() -> active() == null, "Cancelled producer and storage retired");
            BoundedActivityAction.onActivity(scenario, viewer -> assertNull(dialog(viewer)));
            assertEquals(0, libraryLaunch.getHits());
            assertEquals(0, pickers.get());
            assertEquals(1, captures.get());
        }
    }

    @Test public void failedCaptureShowsExtractionError() {
        holdCapture();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            extract(scenario);
            await(() -> held.get() != null, "Original invocation reached");
            releaseHeld();
            await(() -> main(() -> {
                final var failed = new java.util.concurrent.atomic.AtomicBoolean();
                scenario.onActivity(viewer -> {
                    final Dialog current = dialog(viewer);
                    final TextView message = current == null ? null : current.findViewById(R.id.info_label);
                    failed.set(message != null && viewer.getString(R.string.save_extract_failed).contentEquals(message.getText()));
                });
                return failed.get();
            }), "Extraction-specific failure shown");
            BoundedActivityAction.onActivity(scenario, viewer -> {
                final Dialog result = dialog(viewer);
                final TextView title = result.findViewById(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(viewer)
                        ? R.id.info_title : R.id.info_headline);
                assertEquals(viewer.getString(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(viewer)
                        ? R.string.save_extract_selected : R.string.save_extract_failure_title), title.getText().toString());
                assertTrue(result.findViewById(R.id.info_close).performClick());
            });
            assertNull(active());
            assertEquals(1, captures.get());
            assertEquals(0, libraryLaunch.getHits());
            assertEquals(0, pickers.get());
        }
    }

    @Test public void sameHostReplacementRetiresEverySaveAction() {
        deliver.countDown();
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var bookmarks = instrumentation.addMonitor(
                crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.class.getName(), null, true);
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            loaded(scenario, "extract-probe");
            final var old = new AtomicReference<Dialog>();
            BoundedActivityAction.onActivity(scenario, viewer -> {
                old.set(save(viewer));
                assertTrue(old.get().findViewById(R.id.dialog_extract_selected).isShown());
                viewer.getWebView().loadUrl(SECOND);
            });
            loaded(scenario, "second-probe");
            BoundedActivityAction.onActivity(scenario, viewer -> {
                assertFalse(old.get().isShowing());
                final var fresh = save(viewer);
                assertEquals(SECOND, ((TextView) fresh.findViewById(R.id.save_sheet_url)).getText().toString());
                for (int id : new int[]{R.id.dialog_add_address_book, R.id.dialog_add_archive_mht,
                        R.id.dialog_extract_selected}) {
                    assertTrue(old.get().findViewById(id).performClick());
                    assertSame(fresh, dialog(viewer));
                    assertTrue(fresh.isShowing());
                    assertNull(field(WebViewExportActivity.class, viewer, "archiveJob"));
                    assertNull(field(WebViewExportActivity.class, viewer, "pendingExport"));
                }
                fresh.findViewById(R.id.dialog_add_close).performClick();
            });
            assertEquals(0, bookmarks.getHits());
            assertEquals(2, requests.get());
            assertEquals(0, captures.get());
            assertEquals(0, pickers.get());
            assertEquals(0, libraryLaunch.getHits());
        } finally { instrumentation.removeMonitor(bookmarks); }
    }

    private static byte[] mht(String html) {
        final String encoded = java.util.Base64.getMimeEncoder().encodeToString(
                ("<!doctype html><html><body>" + html + "</body></html>").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=BOUND\r\n\r\n"
                + "--BOUND\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: " + PAGE
                + "\r\nContent-Transfer-Encoding: base64\r\n\r\n" + encoded + "\r\n--BOUND--\r\n")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    private void refused(ActivityScenario<WebActivity> scenario, byte[] payload, int reason) throws IOException {
        final int limitMiB = crypto.crab.app.purl.model.ArchiveLimitSettings.read(context);
        final String expected = reason == R.string.size_archive_exceeded
                ? context.getString(reason, limitMiB) : context.getString(reason);
        final var destination = new AtomicReference<String>();
        WebViewExportActivity.archiveCaptureInvokerForTests = (view, path, callback) -> {
            captures.incrementAndGet();
            destination.set(path);
            held.set(callback);
        };
        extract(scenario);
        await(() -> held.get() != null, "Original capture invocation");
        final var path = destination.get();
        try (var out = path.startsWith("content:") ? context.getContentResolver()
                .openOutputStream(android.net.Uri.parse(path), "wt") : new java.io.FileOutputStream(path)) {
            assertNotNull(out);
            if (payload != null) out.write(payload);
            else {
                final byte[] block = new byte[32768];
                for (int offset = 0; offset < limitMiB * 1024 * 1024; offset += block.length) out.write(block);
                try { out.write(1); } catch (IOException overflow) { /* Proxy rejects the extra byte at write. */ }
            }
        } finally {
            BoundedActivityAction.onMain(() -> held.getAndSet(null).onReceiveValue(path), 5000);
        }
        await(() -> active() == null, "Refused capture storage retired");
        await(() -> main(() -> {
            final var result = new AtomicReference<Dialog>();
            scenario.onActivity(viewer -> result.set(dialog(viewer)));
            final TextView message = result.get() == null ? null : result.get().findViewById(R.id.info_label);
            return message != null && message.isShown() && expected.contentEquals(message.getText());
        }), "Visible failure " + expected);
        BoundedActivityAction.onActivity(scenario, viewer ->
                assertTrue(dialog(viewer).findViewById(R.id.info_close).performClick()));
        assertEquals(0, libraryLaunch.getHits());
        assertEquals(0, pickers.get());
    }

    @Test public void limitsAndMalformedSnapshotShowDistinctReasons() throws Exception {
        deliver.countDown();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            refused(scenario, mht("<p>x</p>".repeat(513)), R.string.save_extract_item_limit);
            refused(scenario, mht("<p>" + "x".repeat(512 * 1024 + 1) + "</p>"), R.string.save_extract_text_limit);
            refused(scenario, mht("<div>".repeat(130) + "x" + "</div>".repeat(130)), R.string.save_extract_structure_limit);
            refused(scenario, new byte[]{1, 2, 3}, R.string.save_extract_failed);
            refused(scenario, null, R.string.size_archive_exceeded);
            assertEquals(5, captures.get());
            assertEquals(1, requests.get());
        }
    }

    @Test public void contentMemorySinkWaitsForWriterOnSuccessCancelAndOverflow() throws Exception {
        final var resolver = context.getContentResolver();
        for (String outcome : new String[]{"success", "cancel", "overflow"}) {
            final var bytes = new java.io.ByteArrayOutputStream();
            final var capture = new ArchiveContentCapture(context.getPackageName(), null, bytes, 3, () -> false);
            final var worker = java.util.concurrent.Executors.newSingleThreadExecutor();
            final var finished = worker.submit(() -> { capture.collect(); return null; });
            try {
                assertTrue(main(capture::beginNative));
                try (var writer = resolver.openFileDescriptor(capture.uri(), "wt")) {
                    assertNotNull(writer);
                    final var fd = writer.getFileDescriptor();
                    final byte[] data = {7, 9, 12};
                    assertEquals(3, android.system.Os.pwrite(fd, data, 0, 3, 0));
                    if ("overflow".equals(outcome)) {
                        final var refused = assertThrows(android.system.ErrnoException.class,
                                () -> android.system.Os.pwrite(fd, data, 0, 1, 3));
                        assertEquals(android.system.OsConstants.ENOSPC, refused.errno);
                    }
                    BoundedActivityAction.onMain(() -> {
                        if ("cancel".equals(outcome)) capture.refuseBeforeInvocation();
                        capture.complete(capture.destination());
                    }, 5000);
                    assertThrows(java.util.concurrent.TimeoutException.class, () -> finished.get(150, TimeUnit.MILLISECONDS));
                    assertArrayEquals(data, bytes.toByteArray());
                }
                if ("success".equals(outcome)) finished.get(10, TimeUnit.SECONDS);
                else {
                    final var cause = assertThrows(java.util.concurrent.ExecutionException.class,
                            () -> finished.get(10, TimeUnit.SECONDS)).getCause();
                    if ("overflow".equals(outcome))
                        assertEquals(ArchiveDocument.Limit.Kind.SIZE, ((ArchiveDocument.Limit) cause).kind);
                    else assertTrue(cause instanceof java.io.InterruptedIOException);
                }
                assertThrows(java.io.FileNotFoundException.class, () -> resolver.openFileDescriptor(capture.uri(), "wt"));
                assertNull(field(ArchiveOutputProvider.class, null, "current"));
            } finally {
                capture.refuseBeforeInvocation();
                capture.complete(null);
                worker.shutdownNow();
            }
        }
    }

    private static void setField(Object owner, String name, Object value) {
        try {
            final var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(owner, value);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private PrivateLibrarySession prepareSelection() {
        final var ready = new CountDownLatch(1);
        final var result = new AtomicReference<PrivateLibrarySession>();
        final var snapshot = mht("<p>First entry</p><p>Second entry</p>");
        final var bridge = new AtomicReference<ArchiveHandoff>();
        final var session = main(() -> PrivateLibrarySession.capturePage(context, sink -> {
            captures.incrementAndGet();
            bridge.set(sink);
            try (sink) { sink.write(snapshot); }
            return new ArchiveTransferWorker.Receipt(snapshot.length, ArchiveWalk.sha256().digest(snapshot));
        }, owner -> { result.set(owner); ready.countDown(); }));
        assertNotNull(session);
        await(() -> ready.getCount() == 0, "Original capture prepared");
        assertSame(session, result.get());
        assertTrue(bridge.get().detached());
        assertTrue(main(session::canHandOff));
        return session;
    }

    @Test public void originalOwnerLossRefusesOfferClaimAndDisplayWithoutReplay() {
        final var session = prepareSelection();
        final var intent = new AtomicReference<Intent>();
        try {
            BoundedActivityAction.onMain(() -> {
                final var launcher = new android.app.Activity() {
                    @Override public String getPackageName() { return context.getPackageName(); }
                    @Override public void startActivity(Intent next) { intent.set(next); }
                };
                final var binding = field(PrivateLibrarySession.class, session, "captureOwner");
                assertSame(binding, field(PrivateLibrarySession.class, session, "client"));
                // Model a loss observation without killing storage or losing the real cleanup channel.
                setField(binding, "dead", true);
                try {
                    assertFalse(session.canHandOff());
                    assertThrows(IllegalStateException.class, () -> PrivateLibraryActivity.openCapturedPage(launcher, session));
                    assertNull(intent.get());
                } finally { setField(binding, "dead", false); }
                PrivateLibraryActivity.openCapturedPage(launcher, session);
                final var ticket = intent.get().getStringExtra("private_library_capture_ticket");
                assertNotNull(ticket);
                // Even a live binding cannot claim the page after original identity loss.
                setField(session, "captureOwner", null);
                try {
                    final var claim = PrivateLibraryActivity.class.getDeclaredMethod("claimCapturedPage", String.class);
                    claim.setAccessible(true);
                    assertNull(claim.invoke(null, ticket));
                    assertNull(field(PrivateLibraryActivity.class, null, "offered"));
                    assertNull(claim.invoke(null, ticket));
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            }, 5000);
            await(() -> active() == null, "Lost claim retired its original source");
        } finally { BoundedActivityAction.onMain(session::close, 5000); }

        deliver.countDown();
        try (var scenario = launch(); var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            final var viewer = new AtomicReference<WebActivity>();
            BoundedActivityAction.onActivity(scenario, viewer::set);
            try {
                extract(scenario);
                await(() -> main(() -> resumedLibrary() != null), "Original selection displayed");
                final var owner = active();
                BoundedActivityAction.onMain(() -> {
                    final var activity = resumedLibrary();
                    assertEquals(PrivateLibrarySession.State.SELECT, owner.state);
                    final var binding = field(PrivateLibrarySession.class, owner, "captureOwner");
                    setField(binding, "dead", true);
                    try {
                        owner.fenceLostSelection();
                        assertEquals(PrivateLibrarySession.State.UNAVAILABLE, owner.state);
                        assertNull(activity.findViewById(R.id.library_candidate));
                        assertFalse(owner.canHandOff());
                        assertNull(owner.raw);
                    } finally { setField(binding, "dead", false); }
                }, 5000);
                assertEquals(2, captures.get());
                assertEquals(1, requests.get());
                assertEquals(0, pickers.get());
            } finally {
                closeLibrary();
                await(() -> main(() -> ActivityLifecycleMonitorRegistry.getInstance()
                        .getLifecycleStageOf(viewer.get()) == Stage.RESUMED), "Viewer resumed after stale selection");
            }
        }
    }

    /** Preview denies one description lookup. Edit holds real capacity on the original worker
     * until the first preparation workspace closes, then permits the one recovery attempt. */
    private static final class RefuseOnce extends java.util.HashMap<Long, OwnedLibraryClient.Memory> {
        final PrivateLibrarySession owner;
        volatile boolean denyDescription;
        volatile OwnedLibraryClient.Memory pressure;
        final AtomicInteger hits = new AtomicInteger();
        RefuseOnce(PrivateLibrarySession owner) { this.owner = owner; }
        @Override public OwnedLibraryClient.Memory get(Object key) {
            final var value = super.get(key);
            if (denyDescription && value != null && value.maximum() == 2L * 1024 * 1024
                    && owner.draft == null && owner.reedit != null) {
                denyDescription = false;
                hits.incrementAndGet();
                return null;
            }
            return value;
        }
        @Override public OwnedLibraryClient.Memory remove(Object key) {
            final var released = super.remove(key);
            if (pressure != null && released != null && released.maximum() == 8L * 1024 * 1024) {
                final var held = pressure;
                pressure = null;
                try { held.close(); } catch (IOException failure) { throw new AssertionError(failure); }
                hits.incrementAndGet();
            }
            return released;
        }
    }

    @SuppressWarnings("unchecked")
    @Test public void latePreviewAndEditRefusalsRestoreExactSelectionFromOriginalBytes() throws Exception {
        final var session = prepareSelection();
        try {
            final var source = session.original;
            final var memory = new RefuseOnce(session);
            BoundedActivityAction.onMain(() -> {
                final var owner = field(PrivateLibrarySession.class, session, "client");
                memory.putAll((java.util.Map<Long, OwnedLibraryClient.Memory>) field(OwnedLibraryClient.class, owner, "memories"));
                setField(owner, "memories", memory);
                session.addRange(0, 0, 5);
                session.addRange(1, 0, 6);
                assertTrue(session.textChanged(0, "first edit"));
                assertTrue(session.textChanged(1, "second edit"));
                session.move(1, 0);
                session.metadataChanged(0, PAGE);
                session.metadataChanged(1, "Author");
                session.metadataChanged(2, "2026-12-17");
            }, 5000);
            for (int attempt = 1; attempt <= 2; attempt++) {
                final boolean edit = attempt == 2;
                if (edit) {
                    BoundedActivityAction.onMain(session::previewSelected, 5000);
                    await(() -> main(() -> !session.busy), "Explicit second Preview settled");
                    assertEquals(PrivateLibrarySession.State.POST, session.state);
                    assertNotNull(session.review);
                }
                if (edit) {
                    // The client can still reserve 8 MiB for preparation. The service cannot
                    // also reserve its 16 MiB selection walk under the 64 MiB pending cap.
                    final var worker = (java.util.concurrent.ExecutorService)
                            field(PrivateLibrarySession.class, session, "worker");
                    final var client = (OwnedLibraryClient) field(PrivateLibrarySession.class, session, "client");
                    memory.pressure = worker.submit(() -> client.reserveMemory(40L * 1024 * 1024))
                            .get(10, java.util.concurrent.TimeUnit.SECONDS);
                } else memory.denyDescription = true;
                BoundedActivityAction.onMain(() -> {
                    if (edit) session.selectSaved(); else session.previewSelected();
                }, 5000);
                await(() -> main(() -> !session.busy), "Recovery settled");
                assertEquals(attempt, memory.hits.get());
                assertNull(memory.pressure);
                BoundedActivityAction.onMain(() -> {
                    assertSame(source, session.original);
                    assertEquals(PrivateLibrarySession.State.SELECT, session.state);
                    assertEquals(edit ? PrivateLibrarySession.Notice.LIMIT : PrivateLibrarySession.Notice.STORAGE,
                            session.notice);
                    assertNull(session.review);
                    assertNull(session.item);
                    assertNull(session.raw);
                    assertFalse(session.kept);
                    assertEquals(java.util.List.of("second edit", "first edit"), session.textEdits);
                    final var snapshot = session.draft.snapshot();
                    assertEquals(PAGE, snapshot.source());
                    assertEquals("Author", snapshot.author());
                    assertEquals("2026-12-17", snapshot.date());
                    assertEquals(2, snapshot.records().size());
                    assertEquals(1, snapshot.records().get(0).sourceOrdinal());
                    assertEquals(0, snapshot.records().get(1).sourceOrdinal());
                    assertEquals("second edit", snapshot.records().get(0).text());
                    assertEquals("first edit", snapshot.records().get(1).text());
                    final var pending = (java.util.Map<?, ?>) field(PrivateLibrarySession.class, session, "pending");
                    assertEquals(1, pending.size());
                    assertSame(source, pending.get(source.id()));
                }, 5000);
            }
            assertEquals(1, captures.get());
            assertEquals(0, requests.get());
            assertEquals(0, pickers.get());
            assertEquals(0, libraryLaunch.getHits());
        } finally { BoundedActivityAction.onMain(session::close, 5000); }
    }
}
