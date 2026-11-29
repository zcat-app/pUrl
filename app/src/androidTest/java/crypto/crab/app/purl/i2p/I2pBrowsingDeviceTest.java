package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Opt-in real browsing through the ordinary controller, worker, broker and renderer.
 * Uses the I2P project's published public Destination, never an address subscription.
 * https://i2p.net/en/blog/2018/10/23/developing-privacy-aware-applications-with-python-and-i2p/
 */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class I2pBrowsingDeviceTest {
    private static final String HOST = "udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p";
    private static final String URL = "http://" + HOST + "/en/";

    @Test public void ordinaryStartLoadStopAndSameIdentityRestart() throws Exception {
        Assume.assumeTrue("Explicit public-network browsing check required",
                "true".equals(InstrumentationRegistry.getArguments().getString("purlI2pBrowsing")));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        assertEquals("Ordinary application required", "crypto.crab.app.purl", context.getPackageName());
        I2pRunAdmission.requireAvailable();
        final boolean freshPhone = "true".equals(InstrumentationRegistry.getArguments().getString("purlI2pFreshPhone"));
        final var routerRoot = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        if (freshPhone) {
            assertTrue("Fresh-phone validation requires the development app", (context.getApplicationInfo().flags
                    & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
            assertFalse("Refuse to touch an existing phone router authority", Files.exists(routerRoot));
        }
        final byte[] previousIdentity = Files.isRegularFile(routerRoot.resolve("router.keys.dat"))
                ? Files.readAllBytes(routerRoot.resolve("router.keys.dat")) : null;
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final var oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean torWasRunning = crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class);
        SharedPreferencesUtils.setAppUseTor(context, true);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try {
            // This fixture runs only on a runner-owned emulator or explicitly authorized fresh phone installation. Existing authorities are
            // preserved; a conflicting trusted mapping refuses instead of being replaced.
            final String publicDestination;
            try (final var input = instrumentation.getContext().getAssets().open("i2p-project-destination.txt")) {
                publicDestination = new String(crypto.crab.app.purl.DeviceTestInput.readBounded(input,8192), java.nio.charset.StandardCharsets.US_ASCII).trim();
            }
            try (final var store = AndroidI2pNamingFiles.open(context)) {
                final var current = store.refresh();
                if (freshPhone) assertEquals("Refuse to change accepted phone naming authority",
                        I2pNamingStore.Status.NEVER_INITIALIZED, current.status);
                assertTrue("Usable naming authority required", current.status == I2pNamingStore.Status.NEVER_INITIALIZED
                        || current.status == I2pNamingStore.Status.PRESENT);
                final var entries = new ArrayList<I2pNamingCodec.Entry>();
                if (current.snapshot != null) entries.addAll(current.snapshot.entries);
                boolean present = false;
                for (final var entry : entries) if ("i2p-projekt.i2p".equals(entry.name)) {
                    assertEquals("Preserve a conflicting existing mapping", publicDestination, entry.destination);
                    present = true;
                }
                if (!present) {
                    entries.add(new I2pNamingCodec.Entry("i2p-projekt.i2p", publicDestination,
                            "Explicit integration fixture: I2P project published public Destination"));
                    final var candidate = store.prepare(current, entries);
                    assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(candidate).status);
                }
            }
            byte[] identity;
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                chooseScriptsOff(scenario);
                await(scenario, activity -> I2pController.get().startRefusal(activity,
                        I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000,
                        "Foreground unmetered network and free native route");
                start(scenario, !Files.exists(routerRoot));
                awaitReady(scenario, 10 * 60 * 1000L);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("Prepare never loads a page", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertNotNull(activity.i2pRendererRoute(view));
                    assertTrue(activity.i2pRendererRoute(view).isCurrent());
                    assertFalse(view.getSettings().getJavaScriptEnabled());
                    assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
                });
                final var lookupRefused = new java.util.concurrent.atomic.AtomicBoolean();
                await(scenario, activity -> {
                    final String page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                    if (page.startsWith(activity.getString(R.string.viewer_page_failed))) {
                        if (requestFailure(activity).contains("SOCKS: Host unreachable")) {
                            final WebView view = activity.findViewById(R.id.activity_web_view);
                            assertTrue("Lookup refusal preserves the healthy route", activity.i2pRendererRoute(view).isCurrent());
                            assertTrue("Explicit Load remains reachable", activity.findViewById(R.id.i2p_visit_load).isEnabled());
                            lookupRefused.set(true); return true;
                        }
                        fail("Real I2P page failed: " + page + "; " + requestFailure(activity));
                    }
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    return page.equals(activity.getString(R.string.viewer_page_loaded))
                            && view.getTitle() != null && view.getTitle().contains("I2P");
                }, 90000, "Real I2P project page in the ordinary viewer");
                if (lookupRefused.get()) {
                    BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.i2p_visit_load).performClick());
                    await(scenario, activity -> {
                        final String page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                        if (page.startsWith(activity.getString(R.string.viewer_page_failed)))
                            fail("Explicit second Load failed: " + requestFailure(activity));
                        final WebView view = activity.findViewById(R.id.activity_web_view);
                        return page.equals(activity.getString(R.string.viewer_page_loaded))
                                && view.getTitle() != null && view.getTitle().contains("I2P");
                    }, 90000, "Page after one explicit user Load");
                }
                identity = Files.readAllBytes(routerRoot.resolve("router.keys.dat"));
                if (previousIdentity != null) assertTrue("Initial Start preserves the existing authority",
                        java.util.Arrays.equals(previousIdentity, identity));
                stop(scenario);
                awaitRetired(scenario);
                assertTrue("Stop preserves router identity", java.util.Arrays.equals(identity, Files.readAllBytes(routerRoot.resolve("router.keys.dat"))));

                // An explicit successor must reopen the actual authority without resetting it.
                final var previous = new AtomicReference<I2pController.Preparation>();
                final var replayed = new java.util.concurrent.atomic.AtomicInteger();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    previous.set(preparation(activity));
                    try {
                        final var observer = WebActivity.class.getDeclaredField("admittedRequestObserverForTests");
                        observer.setAccessible(true);
                        observer.set(activity, (java.util.function.Consumer<Object>) ignored -> replayed.incrementAndGet());
                    } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                });
                start(scenario, false);
                await(scenario, activity -> preparation(activity) != null && preparation(activity) != previous.get(),
                        15000, "New preparation after asynchronous naming admission");
                awaitReady(scenario, 3 * 60 * 1000L);
                assertEquals("Explicit Start never replays a page", 0, replayed.get());
                final var retained = new AtomicReference<I2pController.Preparation>();
                BoundedActivityAction.onActivity(scenario, activity -> retained.set(preparation(activity)));
                scenario.recreate();
                awaitReady(scenario, 15000);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertSame("Configuration retains the actual generation", retained.get(), preparation(activity));
                    assertNull("Viewer script choice survives recreation", field(activity, "torJavaScriptDialog"));
                    assertEquals("Recreation never replays a page", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    assertFalse(view.getSettings().getJavaScriptEnabled());
                });
                stop(scenario);
                awaitRetired(scenario);
                assertTrue("Restart preserves the same identity", java.util.Arrays.equals(identity, Files.readAllBytes(routerRoot.resolve("router.keys.dat"))));
            }
            // A readable local name uses the accepted Destination through the common app entry.
            final var namedIntent = crypto.crab.app.purl.utils.RequestUtils.viewerIntent(context, "http://i2p-projekt.i2p/en/");
            assertEquals(I2pVisitActivity.class.getName(), namedIntent.getComponent().getClassName());
            try (final ActivityScenario<I2pVisitActivity> named = ActivityScenario.launch(namedIntent);
                 final var namedCleanup = BoundedActivityAction.finishBeforeClose(named)) {
                final boolean namedScriptsSupported = chooseScripts(named, true);
                start(named, false);
                awaitReady(named, 3 * 60 * 1000L);
                BoundedActivityAction.onActivity(named, activity ->
                        assertEquals("Named Start never loads a page", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString()));
                // No public page/resource has been admitted in this worker.
                if (namedScriptsSupported) nativeSockets(named);
                else BoundedActivityAction.onActivity(named, I2pBrowsingDeviceTest::assertScriptsUnavailable);
                BoundedActivityAction.onActivity(named, activity -> {
                    assertTrue(activity.findViewById(R.id.i2p_visit_load).performClick());
                });
                await(named, activity -> {
                    final String page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                    if (page.startsWith(activity.getString(R.string.viewer_page_failed))) fail("Readable I2P page failed: " + requestFailure(activity));
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    return page.equals(activity.getString(R.string.viewer_page_loaded)) && view.getTitle() != null && view.getTitle().contains("I2P");
                }, 90000, "Accepted readable I2P project name");
                stop(named); awaitRetired(named);
                assertTrue("Readable visit preserves the same identity", java.util.Arrays.equals(identity, Files.readAllBytes(routerRoot.resolve("router.keys.dat"))));
            }
            // Supported HTTPS entry still grants no startup, navigation or certificate trust.
            final var tlsIntent = crypto.crab.app.purl.utils.RequestUtils.viewerIntent(context, "https://i2p-projekt.i2p/en/");
            try (final ActivityScenario<I2pVisitActivity> tls = ActivityScenario.launch(tlsIntent);
                 final var tlsCleanup = BoundedActivityAction.finishBeforeClose(tls)) {
                chooseScriptsOff(tls);
                BoundedActivityAction.onActivity(tls, activity -> {
                    assertTrue(activity.findViewById(R.id.i2p_visit_start).isEnabled());
                    assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    assertNull(preparation(activity));
                    assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                });
                assertTrue("Unstarted HTTPS entry preserves identity", java.util.Arrays.equals(identity, Files.readAllBytes(routerRoot.resolve("router.keys.dat"))));
            }
            if (!torWasRunning) assertFalse("I2P with global Tor selected never starts native Tor",
                    crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
            assertTrue("I2P preserves global Tor selection", SharedPreferencesUtils.isAppUseTor(context));
        } finally {
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
        }
    }

    private static void nativeSockets(ActivityScenario<I2pVisitActivity> scenario) throws Exception {
        final var adapterCalls = new java.util.concurrent.atomic.AtomicInteger();
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertTrue("Scripts require the admitted fresh document", view.getSettings().getJavaScriptEnabled());
            assertTrue(activity.i2pRendererRoute(view).isCurrent());
            view.stopLoading();
            try {
                final var observer = WebActivity.class.getDeclaredField("admittedRequestObserverForTests");
                observer.setAccessible(true);
                observer.set(activity, (java.util.function.Consumer<Object>) ignored -> adapterCalls.incrementAndGet());
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            // Owned online test bytes remove the public page's CSP/resources. The same
            // real renderer/generation/native proxy remains; no local-file/provider grant.
            view.loadDataWithBaseURL("http://i2p-projekt.i2p/en/", "<!doctype html><link rel=\"icon\" href=\"data:,\"><title>purl-native-ready</title><body>Native route fixture</body>", "text/html", "UTF-8", null);
        });
        await(scenario, activity -> "purl-native-ready".equals(((WebView) activity.findViewById(R.id.activity_web_view)).getTitle()),
                15000, "Owned native-transport document");
        BoundedActivityAction.onActivity(scenario, activity ->
                assertNotNull("Passive HTTP observer remains installed", field(activity, "admittedRequestObserverForTests")));
        assertEquals("Owned native document makes no HTTP-adapter request", 0, adapterCalls.get());
        nativeSocket(scenario, "ws://i2p-projekt.i2p/en/", false);
        nativeSocket(scenario, "wss://i2p-projekt.i2p/en/", true);
        assertEquals("Native browser sockets bypass the application HTTP adapter", 0, adapterCalls.get());
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertTrue("Native socket refusal retains the fixed I2P route", activity.i2pRendererRoute(view).isCurrent());
            assertNotNull("Native checks retain the passive HTTP observer", field(activity, "admittedRequestObserverForTests"));
        });
    }

    private static void nativeSocket(ActivityScenario<I2pVisitActivity> scenario, String url, boolean requireRefusal) throws Exception {
        final var ended = new java.util.concurrent.atomic.AtomicBoolean();
        final var opened = new java.util.concurrent.atomic.AtomicBoolean();
        final String quoted = org.json.JSONObject.quote(url);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            view.evaluateJavascript("window.__purlNativeDone=false;window.__purlNativeOpen=false;"
                    + "window.__purlNativeSocket=new WebSocket(" + quoted + ");"
                    + "window.__purlNativeSocket.onopen=function(){window.__purlNativeOpen=true;window.__purlNativeSocket.close();window.__purlNativeDone=true;};"
                    + "window.__purlNativeSocket.onerror=function(){window.__purlNativeDone=true;};"
                    + "window.__purlNativeSocket.onclose=function(){window.__purlNativeDone=true;};", ignored -> { });
        });
        await(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            view.evaluateJavascript("window.__purlNativeOpen===true", value -> opened.set("true".equals(value)));
            view.evaluateJavascript("window.__purlNativeDone===true", value -> ended.set("true".equals(value)));
            return ended.get();
        }, 95000, "Native socket completion under existing acquisition/inactivity bounds");
        if (requireRefusal) assertFalse("Untrusted/unavailable native HTTPS never opens", opened.get());
    }

    static void chooseScriptsOff(ActivityScenario<I2pVisitActivity> scenario) { chooseScripts(scenario, false); }
    static boolean chooseScripts(ActivityScenario<I2pVisitActivity> scenario, boolean enabled) {
        final var supported = new java.util.concurrent.atomic.AtomicBoolean();
        await(scenario, activity -> {
            final WebView view = activity.findViewById(R.id.activity_web_view);
            if (view == null) return false;
            supported.set((boolean) field(activity, "torScriptsContainable"));
            if (!supported.get()) { assertScriptsUnavailable(activity); return true; }
            final var dialog = (AlertDialog) field(activity, "torJavaScriptDialog");
            return dialog != null && dialog.isShowing();
        }, 5000, "I2P-specific script choice or actual provider refusal");
        BoundedActivityAction.onActivity(scenario, activity -> {
            final boolean documentStart = androidx.webkit.WebViewFeature.isFeatureSupported(
                    androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT);
            if (supported.get()) {
                assertTrue("Contained scripts require document-start support", documentStart);
                final var dialog = (AlertDialog) field(activity, "torJavaScriptDialog");
                assertEquals(activity.getString(R.string.i2p_javascript_warning), ((TextView) dialog.findViewById(android.R.id.message)).getText().toString());
                assertTrue(dialog.getButton(enabled ? AlertDialog.BUTTON_NEGATIVE : AlertDialog.BUTTON_POSITIVE).performClick());
            } else assertScriptsUnavailable(activity);
            assertTrue("Viewer choice preserves global JavaScript preference", SharedPreferencesUtils.isAppUseJavascript(activity));
            assertEquals("Script choice/refusal never authorizes Load", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
            final String report = "requested=" + enabled + ",containable=" + supported.get()
                    + ",documentStart=" + documentStart + ",sdk=" + android.os.Build.VERSION.SDK_INT;
            android.util.Log.i("P053I2pScripts", report);
            final var status = new android.os.Bundle(); status.putString("p053_i2p_scripts", report);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
        });
        return supported.get();
    }

    private static void assertScriptsUnavailable(I2pVisitActivity activity) {
        final WebView view = activity.findViewById(R.id.activity_web_view);
        assertNotNull(view);
        assertFalse(view.getSettings().getJavaScriptEnabled());
        final TextView notice = activity.findViewById(R.id.tor_javascript_notice);
        assertEquals(activity.getString(R.string.i2p_javascript_unavailable), notice.getText().toString());
        assertEquals("Themed Options offers no unavailable JavaScript command", 0, activity.scriptActionLabel());
        assertEquals(android.view.View.GONE, activity.findViewById(R.id.tor_javascript_choice).getVisibility());
        final var dialog = (AlertDialog) field(activity, "torJavaScriptDialog");
        assertTrue(dialog == null || !dialog.isShowing());
    }

    static void start(ActivityScenario<I2pVisitActivity> scenario, boolean firstIdentity) {
        final var previous = new AtomicReference<I2pController.Preparation>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            previous.set(preparation(activity));
            assertTrue("Explicit Start reachable", activity.findViewById(R.id.i2p_visit_start).isEnabled());
            activity.findViewById(R.id.i2p_visit_start).performClick();
            final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
            ((CheckBox) dialog.findViewById(R.id.i2p_first_identity_consent)).setChecked(firstIdentity);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        // Confirmed Start first reads naming authority asynchronously. A retained
        // terminal display is not the newly requested attempt and must not be
        // mistaken for a new startup failure while that admission is pending.
        await(scenario, activity -> {
            final var current = preparation(activity);
            return current != null && current != previous.get()
                    && I2pController.get().ownerFor(current, activity) != null;
        }, 15000, "Explicit Start establishes a new actual preparation owner");
    }
    static void stop(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var p = preparation(activity); assertNotNull(p);
            stopDecision(activity).findViewById(R.id.i2p_connection_confirm_stop).performClick();
        });
    }

    static android.app.Dialog stopDecision(I2pVisitActivity activity) {
        final View action = activity.findViewById(R.id.i2p_visit_stop);
        assertTrue("Explicit Stop reachable", action.isEnabled() && action.isShown());
        assertTrue(action.performClick());
        final var dialog = (android.app.Dialog) field(field(activity, "sheets"), "dialog");
        assertNotNull(dialog);
        assertTrue(dialog.findViewById(R.id.i2p_connection_close).isShown());
        return dialog;
    }

    static void awaitReady(ActivityScenario<I2pVisitActivity> scenario, long timeout) {
        final var lastStatus = new AtomicReference<String>();
        await(scenario, activity -> {
            final var p = preparation(activity); failIfStopped(p);
            final boolean ready = activity.findViewById(R.id.i2p_visit_load).isEnabled();
            final var snapshot = p == null ? null : p.owner.snapshot();
            final String phase = I2pVisitDisplay.phase(snapshot, p == null ? null : p.observedStage).name();
            final String state = phase + ":" + (snapshot == null ? "NONE" : snapshot.retirement.name()) + ":" + ready;
            if (!state.equals(lastStatus.getAndSet(state))) {
                final var status = new android.os.Bundle();
                status.putString("i2p_startup_phase", phase);
                status.putString("i2p_retirement", snapshot == null ? "NONE" : snapshot.retirement.name());
                status.putBoolean("i2p_viewer_ready", ready);
                InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
            }
            if (p != null && !ready && p.owner.snapshot().retirement == I2pGenerationOwner.Retirement.ACTIVE) {
                assertTrue("Cancel remains reachable during real preparation", activity.findViewById(R.id.i2p_visit_cancel).isEnabled());
                assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_NONE, activity.findViewById(R.id.i2p_visit_elapsed).getAccessibilityLiveRegion());
                assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE, activity.findViewById(R.id.viewer_route_summary).getAccessibilityLiveRegion());
                if (I2pVisitDisplay.state(p.owner.snapshot(), p.observedStage) == I2pVisitDisplay.State.CONNECTING)
                    assertTrue("Actual observed phase is visible", ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString()
                            .startsWith(activity.getString(R.string.i2p_visit_connecting_phase, "")));
            }
            return ready;
        }, timeout, "Actual router, client tunnels and matching viewer lease");
    }
    static void awaitRetired(ActivityScenario<I2pVisitActivity> scenario) {
        await(scenario, activity -> {
            final var p = preparation(activity); assertNotNull(p);
            final var snapshot = p.owner.snapshot();
            if (snapshot.retirement == I2pGenerationOwner.Retirement.BLOCKED)
                fail("Actual private-worker/native/writer retirement blocked");
            return snapshot.retirement == I2pGenerationOwner.Retirement.COMPLETE;
        }, 30000, "Authenticated Binder/kernel/writer and native route retirement");
    }
    private static void failIfStopped(I2pController.Preparation p) {
        if (p != null && p.owner.snapshot().cause != null)
            fail("I2P startup stopped: " + p.owner.snapshot().cause + "; run=" + p.runRequested + "; stage=" + p.observedStage);
    }
    static I2pController.Preparation preparation(I2pVisitActivity activity) {
        return (I2pController.Preparation) field(activity, "preparation");
    }
    static void await(ActivityScenario<I2pVisitActivity> scenario, Predicate<I2pVisitActivity> condition,
                              long timeout, String description) {
        final long deadline = SystemClock.elapsedRealtime() + timeout;
        final var done = new AtomicReference<>(false);
        do {
            BoundedActivityAction.onActivity(scenario, activity -> done.set(condition.test(activity)));
            if (done.get()) return;
            SystemClock.sleep(200);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail(description + " did not complete within its functional deadline");
    }
    static void openInspector(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            if (activity.findViewById(R.id.advanced_layout).isShown()) return;
            final View dockInspect = activity.findViewById(R.id.advanced);
            if (dockInspect.isShown()) {
                assertTrue(dockInspect.performClick());
            } else {
                final View options = activity.findViewById(R.id.i2p_connection_options);
                assertTrue(options.isShown());
                assertTrue(options.performClick());
                final var sheets = field(activity, "sheets");
                final var dialog = (android.app.Dialog) field(sheets, "dialog");
                final View inspect = dialog.findViewById(R.id.i2p_connection_inspect);
                assertTrue(inspect.isShown());
                assertTrue(inspect.performClick());
            }
        });
    }

    static Object field(Object owner, String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try { final Field field = type.getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
            catch (NoSuchFieldException absent) { /* Continue to the actual field owner. */ }
            catch (IllegalAccessException failure) { throw new AssertionError(failure); }
        }
        throw new AssertionError("Missing field " + name);
    }
    private static String requestFailure(I2pVisitActivity activity) {
        final var messages = (java.util.List<?>) field(activity, "consoleLogItems");
        String failure = "No adapter failure detail recorded";
        for (final var item : messages) if (item instanceof crypto.crab.app.purl.ui.web.WebConsoleItem row) {
            final int marker = row.message.indexOf(" failed: ");
            if (marker >= 0) failure = row.message.substring(marker + " failed: ".length());
        }
        if (failure.length() > 512) failure = failure.substring(0, 512);
        final WebView view = activity.findViewById(R.id.activity_web_view);
        final var route = activity.i2pRendererRoute(view);
        return "routeCurrent=" + (route != null && route.isCurrent()) + "; requestFailure=" + failure;
    }
}
