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
import crypto.crab.app.purl.ui.web.ViewerAdapterProbe;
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
                });
                final var first = load(scenario, "b32-first");
                LoadResult retry = null;
                if (!first.success() && first.routeCurrent() && first.loadAvailable()) {
                    retry = load(scenario, "b32-explicit-retry");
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
                final var restartResult = new android.os.Bundle();
                restartResult.putString("purl_i2p_stop_restart", "same identity, no replay, original workers retired");
                instrumentation.sendStatus(2, restartResult);
                // Keep the live-load acceptance assertion while letting its successful route
                // run the independently observable Stop and configuration lifecycle checks.
                if (!first.success()) {
                    assertTrue("Explicit retry requires a current route and available Load: " + first,
                            first.routeCurrent() && first.loadAvailable());
                    assertTrue("Public I2P retry did not render the expected document. First " + first + "; retry " + retry,
                            retry != null && retry.success());
                    assertTrue("First Load still requires a public-network disposition: " + first,
                            first.main() != null && first.main().failure().equals("LOOKUP_REFUSED"));
                }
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
                final var namedLoad = load(named, "named-first");
                assertTrue("Accepted readable I2P project name: " + namedLoad, namedLoad.success());
                stop(named); awaitRetired(named);
                assertTrue("Readable visit preserves the same identity", java.util.Arrays.equals(identity, Files.readAllBytes(routerRoot.resolve("router.keys.dat"))));
            }
            // Supported HTTPS entry still grants no startup, navigation or certificate trust.
            final var tlsIntent = crypto.crab.app.purl.utils.RequestUtils.viewerIntent(context, "https://i2p-projekt.i2p/en/");
            try (final ActivityScenario<I2pVisitActivity> tls = ActivityScenario.launch(tlsIntent);
                 final var tlsCleanup = BoundedActivityAction.finishBeforeClose(tls)) {
                chooseScriptsOff(tls);
                awaitStart(tls);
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
            return true;
        }, 5000, "Actual I2P viewer renderer and containment capability");
        if (supported.get()) selectScriptChoice(scenario, enabled);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final boolean documentStart = androidx.webkit.WebViewFeature.isFeatureSupported(
                    androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT);
            assertEquals("Contained I2P scripts follow the installed provider's document-start support",
                    documentStart, supported.get());
            if (!supported.get()) assertScriptsUnavailable(activity);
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

    static void selectScriptChoice(ActivityScenario<I2pVisitActivity> scenario, boolean enabled) {
        final var choice = new AtomicReference<AlertDialog>();
        await(scenario, activity -> {
            final var dialog = (AlertDialog) field(activity, "torJavaScriptDialog");
            final View details = dialog == null ? null : dialog.findViewById(R.id.consent_details);
            if (dialog == null || !dialog.isShowing() || details == null || !details.isShown()
                    || !details.isAttachedToWindow()) return false;
            choice.set(dialog);
            return true;
        }, 5000, "I2P script choice with an attached Details action");

        final var details = new AtomicReference<AlertDialog>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var current = choice.get();
            assertSame(current, field(activity, "torJavaScriptDialog"));
            assertTrue(current.findViewById(R.id.consent_details).performClick());
            final var opened = (AlertDialog) current.getWindow().getDecorView().getTag(R.id.consent_details);
            assertNotNull("Details opens the full I2P warning", opened);
            assertTrue(opened.isShowing());
            final TextView message = opened.findViewById(android.R.id.message);
            assertNotNull(message);
            assertTrue("The full warning belongs to the shown Details dialog", message.isShown());
            assertEquals(activity.getString(R.string.i2p_javascript_warning), message.getText().toString());
            assertTrue("Details leaves the decision pending", current.isShowing());
            details.set(opened);
            assertTrue(opened.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });

        await(scenario, activity -> !details.get().isShowing(), 5000, "Details OK returns to the pending choice");
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var current = choice.get();
            assertSame(current, field(activity, "torJavaScriptDialog"));
            assertTrue(current.isShowing());
            final var action = current.getButton(enabled ? AlertDialog.BUTTON_NEGATIVE : AlertDialog.BUTTON_POSITIVE);
            assertTrue("The original decision is actionable after Details", action.isShown() && action.isEnabled());
            assertTrue(action.performClick());
        });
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

    public static void awaitStart(ActivityScenario<I2pVisitActivity> scenario) {
        awaitAction(scenario, R.string.i2p_visit_start);
    }

    public static void awaitAction(ActivityScenario<I2pVisitActivity> scenario, int label) {
        await(scenario, activity -> offers(activity, label) && activity.findViewById(R.id.activity_web_view) != null,
                15000, "Expected I2P action " + InstrumentationRegistry.getInstrumentation().getTargetContext().getString(label));
    }

    public static boolean canStart(I2pVisitActivity activity) {
        return offers(activity, R.string.i2p_visit_start);
    }

    public static boolean offers(I2pVisitActivity activity, int label) {
        final TextView start = activity.findViewById(R.id.i2p_visit_start);
        return start != null && start.isShown() && start.isEnabled() && activity.getString(label).contentEquals(start.getText());
    }

    /** Establish the fixture precondition without deleting or overwriting an accepted mapping. */
    public static void requireUnmapped(String host) throws java.io.IOException {
        try (var store = AndroidI2pNamingFiles.open(InstrumentationRegistry.getInstrumentation().getTargetContext())) {
            final var state = store.refresh();
            assertTrue(state.status == I2pNamingStore.Status.NEVER_INITIALIZED
                    || state.status == I2pNamingStore.Status.PRESENT
                    && state.snapshot.entries.stream().noneMatch(entry -> host.equals(entry.name)));
        }
    }

    static void awaitStartControl(ActivityScenario<I2pVisitActivity> scenario) {
        await(scenario, I2pBrowsingDeviceTest::canStart, 15000, "I2P preparation offers explicit Start");
    }

    public static void awaitConfirmation(ActivityScenario<I2pVisitActivity> scenario) {
        await(scenario, a -> field(a, "confirmation") instanceof AlertDialog dialog && dialog.isShowing(),
                5000, "Read-only identity observation and Start confirmation");
    }

    static void consent(AlertDialog dialog, boolean firstIdentity) {
        final CheckBox box = dialog.findViewById(R.id.i2p_first_identity_consent);
        assertEquals(firstIdentity, box != null);
        final var plain = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final View open = dialog.findViewById(R.id.viewer_connect_and_open);
        if (box != null) {
            assertFalse(box.isChecked());
            assertFalse(plain.isEnabled());
            if (open != null) assertFalse(open.isEnabled());
            box.setChecked(true);
        }
        assertTrue(plain.isEnabled());
        if (open != null) assertTrue(open.isEnabled());
    }

    static void start(ActivityScenario<I2pVisitActivity> scenario, boolean firstIdentity) {
        awaitStartControl(scenario);
        final var previous = new AtomicReference<I2pController.Preparation>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            previous.set(preparation(activity));
            assertTrue("Explicit Start reachable", canStart(activity));
            assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
        });
        I2pBrowsingDeviceTest.awaitConfirmation(scenario);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
            consent(dialog, firstIdentity);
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
        await(scenario, activity -> observeLoadReadiness(activity, lastStatus), timeout,
                "Actual router, client tunnels and matching viewer lease");
    }

    static boolean observeLoadReadiness(I2pVisitActivity activity, AtomicReference<String> lastStatus) {
        final var p = preparation(activity); failIfStopped(p);
        final View load = activity.findViewById(R.id.i2p_visit_load);
        final boolean ready = load != null && load.isEnabled();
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
        if (load != null && p != null && !ready && p.owner.snapshot().retirement == I2pGenerationOwner.Retirement.ACTIVE) {
            assertTrue("Cancel remains reachable during real preparation", activity.findViewById(R.id.i2p_visit_cancel).isEnabled());
            assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_NONE, activity.findViewById(R.id.i2p_visit_elapsed).getAccessibilityLiveRegion());
            assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE, activity.findViewById(R.id.viewer_route_summary).getAccessibilityLiveRegion());
            if (I2pVisitDisplay.state(p.owner.snapshot(), p.observedStage) == I2pVisitDisplay.State.CONNECTING)
                assertTrue("Actual observed phase is visible", ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString()
                        .startsWith(activity.getString(R.string.i2p_visit_connecting_phase, "")));
        }
        return ready;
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
    private record LoadResult(boolean routeCurrent, String routePhase, boolean loadAvailable, String page, String title,
                              ViewerAdapterProbe.Outcome main, ViewerAdapterProbe.Outcome favicon,
                              int otherResponses, long elapsedMs) {
        boolean success() {
            return routeCurrent && page.equals("LOADED") && title.equals("I2P_MARKER")
                    && main != null && main.status() >= 200 && main.status() < 400 && main.failure().equals("NONE");
        }
    }

    private static LoadResult load(ActivityScenario<I2pVisitActivity> scenario, String attempt) {
        final var opened = new AtomicReference<ViewerAdapterProbe>();
        final var result = new AtomicReference<LoadResult>();
        final long started = SystemClock.elapsedRealtime();
        final long deadline = started + 90000;
        BoundedActivityAction.onActivity(scenario, activity -> {
            final View load = activity.findViewById(R.id.i2p_visit_load);
            assertTrue("The explicit Load action is available", load.isShown() && load.isEnabled());
            opened.set(ViewerAdapterProbe.install(activity));
            assertTrue(load.performClick());
        });
        final var probe = opened.get();
        try {
            do {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView view = activity.findViewById(R.id.activity_web_view);
                    final var route = view == null ? null : activity.i2pRendererRoute(view);
                    final View load = activity.findViewById(R.id.i2p_visit_load);
                    final View pageLabel = activity.findViewById(R.id.viewer_page_summary);
                    final String page = String.valueOf(pageLabel.getTag(R.id.viewer_page_summary));
                    final String title = view == null ? null : view.getTitle();
                    final var preparation = preparation(activity);
                    final String phase = I2pVisitDisplay.phase(preparation == null ? null : preparation.owner.snapshot(),
                            preparation == null ? null : preparation.observedStage).name();
                    result.set(new LoadResult(route != null && route.isCurrent(), phase,
                            load.isShown() && load.isEnabled(), page,
                            title == null || title.isBlank() ? "ABSENT" : title.contains("I2P") ? "I2P_MARKER" : "OTHER",
                            probe.main(), probe.favicon(), probe.otherResponses(), SystemClock.elapsedRealtime() - started));
                });
                final var latest = result.get();
                if (latest.success() || latest.page().equals("FAILED") && latest.main() != null) break;
                SystemClock.sleep(200);
            } while (SystemClock.elapsedRealtime() < deadline);
            final var status = new android.os.Bundle();
            status.putString("purl_i2p_load_attempt", attempt);
            status.putString("purl_i2p_load_outcome", result.get().toString());
            InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
            return result.get();
        } finally {
            BoundedActivityAction.onActivity(scenario, probe::uninstall);
        }
    }
}
