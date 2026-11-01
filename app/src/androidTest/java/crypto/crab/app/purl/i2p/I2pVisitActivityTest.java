package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.os.Looper;
import android.widget.TextView;
import android.widget.CheckBox;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.Before;
import org.junit.After;
import android.webkit.WebView;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Actual local entry UI only; does not claim router, renderer or transport acceptance. */
@RunWith(AndroidJUnit4.class)
public final class I2pVisitActivityTest {
    private static final String URL = "http://" + "a".repeat(52) + ".b32.i2p:80/a?q=%2f#x";
    private boolean oldJs;
    @Before public void before() {
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context());
        SharedPreferencesUtils.setAppUseJavascript(context(), false);
    }
    @After public void after() { SharedPreferencesUtils.setAppUseJavascript(context(), oldJs); }
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private ActivityScenario<I2pVisitActivity> launch() {
        return ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
    }
    @Test public void privateNamingReaderCannotDisturbTheMainProcessWriter() throws Exception {
        try (final var writer = AndroidI2pNamingFiles.open(context())) {
            final var before = writer.refresh();
            assertThrows(java.io.IOException.class, () -> AndroidI2pNamingFiles.readAccepted(context(), 1));
            final var after = writer.refresh();
            assertEquals(before.status, after.status);
            if (before.snapshot != null)
                assertArrayEquals(I2pNamingCodec.encode(before.snapshot), I2pNamingCodec.encode(after.snapshot));
        }
    }
    @Test public void supportedHttpsEntryStillRequiresExplicitStartAndLoad() {
        final var before = new AtomicReference<Object>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> before.set(active()));
        for (final var url : new String[]{"https://" + "a".repeat(52) + ".b32.i2p/", "https://accepted.i2p/"}) {
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals(url, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
                    assertTrue(I2pBrowsingCapabilities.supportsPort(443));
                    assertEquals(443, I2pVisitDestination.parse(url).port);
                    assertTrue(activity.findViewById(R.id.i2p_visit_start).isEnabled());
                    assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    assertNull(field(activity, "preparation"));
                    assertSame(before.get(), active());
                    assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                });
            }
        }
    }
    @Test public void privacyNoticeIsReachableInAllLocalesWithBothTorPreferences() throws Exception {
        final var target = context();
        final String oldLanguage = SharedPreferencesUtils.getAppLanguage(target);
        final var oldLocale = java.util.Locale.getDefault();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(target);
        final var torController = crypto.crab.app.purl.tor.TorController.get(target);
        final boolean originalTorStarted = I2pLifetimeDeviceTest.main(torController::hasStarted);
        final Object originalOwner = I2pLifetimeDeviceTest.main(I2pVisitActivityTest::active);
        assertNull("Local notice check starts without an I2P preparation", originalOwner);
        android.util.Log.i("P053I2pNotice", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE + ",torInitiallyStarted=" + originalTorStarted);
        try {
            for (final boolean tor : new boolean[]{false, true}) {
                SharedPreferencesUtils.setAppUseTor(target, tor);
                for (final String language : new String[]{"en", "cs", "es", "ru"}) {
                    assertTrue(SharedPreferencesUtils.setAppLanguage(target, language));
                    try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                        final var revealTrace = new AtomicReference<String>("Notice not measured yet");
                        try {
                        I2pBrowsingDeviceTest.await(scenario, activity -> {
                            final TextView notice = activity.findViewById(R.id.tor_privacy_notice);
                            assertNotNull(notice);
                            assertEquals(language, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                            assertEquals(activity.getString(R.string.i2p_visit_privacy_lead), notice.getText().toString());
                            assertEquals(activity.getString(R.string.i2p_visit_privacy_limits), notice.getContentDescription().toString());
                            assertEquals(android.view.View.VISIBLE, notice.getVisibility());
                            if (notice.getWidth() <= 0 || notice.getHeight() <= 0 || notice.getLayout() == null) return false;
                            for (int line = 0; line < notice.getLayout().getLineCount(); line++)
                                assertEquals("The native notice is not ellipsized", 0, notice.getLayout().getEllipsisCount(line));
                            final var before = new android.graphics.Rect(); final boolean beforeVisible = notice.getGlobalVisibleRect(before);
                            final boolean requested = notice.requestRectangleOnScreen(new android.graphics.Rect(0, 0, notice.getWidth(), notice.getHeight()), true);
                            final var visible = new android.graphics.Rect(); final boolean afterVisible = notice.getGlobalVisibleRect(visible);
                            revealTrace.set("before=" + beforeVisible + ":" + before + " requested=" + requested + " after=" + afterVisible + ":" + visible);
                            return notice.isShown() && afterVisible && visible.width() > 0 && visible.height() > 0;
                        }, 10000, "Localized I2P limitation notice is laid out and reachable");
                        } catch (AssertionError failure) {
                            final var diagnostic = new AtomicReference<String>("Unavailable");
                            try { BoundedActivityAction.onActivity(scenario, a -> diagnostic.set(noticeGeometry(a))); }
                            catch (RuntimeException unavailable) { diagnostic.set(unavailable.toString()); }
                            throw new AssertionError("I2P notice language=" + language + " tor=" + tor + " " + revealTrace.get() + "\n" + diagnostic.get(), failure);
                        }
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            activity.findViewById(R.id.tor_privacy_notice).performClick();
                            final TextView full = activity.findViewById(R.id.viewer_privacy_full);
                            assertEquals(activity.getString(R.string.i2p_visit_privacy_limits), full.getText().toString());
                            assertTrue("Full warning is reachable through Details", full.isShown());
                            activity.findViewById(R.id.viewer_network_details_toggle).performClick();
                            assertSame(originalOwner, active()); assertNull(field(activity, "preparation"));
                            assertEquals("Local entry cannot change Tor startup ownership", originalTorStarted, torController.hasStarted());
                            final WebView view = activity.findViewById(R.id.activity_web_view); assertNotNull(view);
                            assertNull(activity.i2pRendererRoute(view)); assertTrue(view.getSettings().getBlockNetworkLoads());
                            assertFalse(view.getSettings().getJavaScriptEnabled());
                            assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                            assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                            assertEquals(android.view.View.GONE, activity.findViewById(R.id.tor_connection_panel).getVisibility());
                            assertEquals(tor, SharedPreferencesUtils.isAppUseTor(target));
                        });
                    }
                    assertSame(originalOwner, I2pLifetimeDeviceTest.main(I2pVisitActivityTest::active));
                }
            }
            android.util.Log.i("P053I2pNotice", "completed=en,cs,es,ru;torPreference=off,on;requests=0;preparation=none");
        } finally {
            SharedPreferencesUtils.setAppUseTor(target, oldTor);
            assertTrue(SharedPreferencesUtils.setAppLanguage(target, oldLanguage));
            java.util.Locale.setDefault(oldLocale);
        }
    }
    @Test public void progressResourcesResolveInAllShippedLocales() {
        final String[] languages = {"en", "cs", "es", "ru"};
        final String[] tunnels = {"Establishing tunnels", "Vytváření tunelů", "Estableciendo túneles", "Создание туннелей"};
        for (int i = 0; i < languages.length; i++) {
            final var configuration = new android.content.res.Configuration(context().getResources().getConfiguration());
            configuration.setLocale(java.util.Locale.forLanguageTag(languages[i]));
            final var localized = context().createConfigurationContext(configuration);
            assertEquals(tunnels[i], localized.getString(R.string.i2p_phase_tunnels));
            assertTrue(localized.getString(R.string.i2p_visit_observed_phase, tunnels[i]).contains(tunnels[i]));
            assertFalse(localized.getString(R.string.i2p_phase_unknown).isEmpty());
        }
    }
    @Test public void cleartextAdmissionIsSuffixScopedWhileAppSyntaxStillRefusesUnsupportedTargets() {
        final var policy = android.security.NetworkSecurityPolicy.getInstance();
        assertTrue(policy.isCleartextTrafficPermitted("name.i2p"));
        assertEquals(policy.isCleartextTrafficPermitted(), policy.isCleartextTrafficPermitted("ordinary.invalid"));
        assertNull(I2pVisitDestination.parse("http://name.i2p:4444/"));
        assertNull(I2pVisitDestination.parse("http://sub." + "a".repeat(52) + ".b32.i2p/"));
    }
    @Test public void actualHostDispatchSelectsI2pWithoutMutatingTorOrStartingWork() {
        final boolean tor = SharedPreferencesUtils.isAppUseTor(context());
        assertEquals(I2pVisitActivity.class.getName(), RequestUtils.viewerIntent(context(), URL).getComponent().getClassName());
        assertEquals(WebActivity.class.getName(), RequestUtils.viewerIntent(context(), "https://example.invalid/").getComponent().getClassName());
        assertEquals(URL, RequestUtils.viewerIntent(context(), URL).getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context()));
    }
    @Test public void initialScreenAndActualRecreationDoNotStartOrReplayAndLoadIsDisabled() {
        final var before = new AtomicReference<Object>();
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active()); assertEquals(URL, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertFalse(activity.findViewById(R.id.i2p_visit_cancel).isEnabled());
                assertFalse(activity.findViewById(R.id.i2p_visit_stop).isEnabled());
                // Status omits its decorative glyph; at large text Clear combines route and page facts.
                String expectedStatus = activity.getString(R.string.i2p_visit_not_started).substring(2);
                if (activity.presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.CLEAR
                        && activity.getResources().getConfiguration().fontScale >= 1.5f)
                    expectedStatus += " · " + activity.getString(R.string.viewer_page_not_loaded).substring(2);
                assertEquals(expectedStatus, ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString());
            });
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(URL, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
            });
        }
    }
    @Test public void sharedRendererStartsScriptlessNetworkBlockedWithoutNativeLeaseOrRequest() {
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final WebView view = activity.findViewById(R.id.activity_web_view);
                assertNotNull(view); assertFalse(view.getSettings().getJavaScriptEnabled());
                assertTrue(view.getSettings().getBlockNetworkLoads());
                assertNull(activity.i2pRendererRoute(view));
                assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                assertFalse(((Boolean) invoke(activity, "canCaptureArchive")));
                assertTrue(activity.findViewById(R.id.add_address).performClick());
                final var save = (android.app.Dialog) I2pBrowsingDeviceTest.field(activity, "dialog");
                assertNotNull(save);
                assertTrue(save.findViewById(R.id.dialog_add_archive_mht).performClick());
                assertNull("An unready route creates no capture job", I2pBrowsingDeviceTest.field(activity, "archiveJob"));
                assertNull("An unready route cannot launch a picker", I2pBrowsingDeviceTest.field(activity, "pendingExport"));
                assertNull(activity.i2pRendererRoute(view));
                assertTrue(view.getSettings().getBlockNetworkLoads());
                assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
            });
        }
    }
    @Test public void cancelActualOpenConsentDoesNotStartControllerOrChangePreference() {
        final boolean tor = SharedPreferencesUtils.isAppUseTor(context());
        final var before = new AtomicReference<Object>();
        final var canceled = new AtomicReference<AlertDialog>();
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active());
                activity.findViewById(R.id.i2p_visit_start).performClick();
                final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
                canceled.set(dialog);
                // The complete disclosure is three real views, each with its own full text: the exact destination, the full resource
                // notice, and the real unchecked consent (checked below). Visible content is read from the views the user sees.
                final TextView destination = dialog.findViewById(R.id.i2p_visit_dialog_destination);
                final TextView notice = dialog.findViewById(R.id.i2p_visit_dialog_notice);
                assertNotNull(destination); assertNotNull(notice);
                assertEquals(URL, destination.getText().toString());
                assertEquals(activity.getString(R.string.i2p_visit_resource_notice), notice.getText().toString());
                assertEquals("No second, hidden copy of the disclosure", android.view.View.GONE,
                        dialog.findViewById(android.R.id.message) == null ? android.view.View.GONE : dialog.findViewById(android.R.id.message).getVisibility());
                final CheckBox identity = dialog.findViewById(R.id.i2p_first_identity_consent);
                assertNotNull(identity); assertFalse(identity.isChecked()); identity.setChecked(true);
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            });
            assertNotSame("Dismissal polling stays off the UI thread", Looper.getMainLooper(), Looper.myLooper());
            final long deadline = SystemClock.elapsedRealtime() + 5000;
            final var dismissed = new AtomicReference<>(false);
            do {
                BoundedActivityAction.onActivity(scenario, activity -> dismissed.set(field(activity, "confirmation") == null));
                if (dismissed.get()) break;
                SystemClock.sleep(25);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertTrue("Actual OnDismiss clears the old confirmation within5seconds",
                    dismissed.get() && SystemClock.elapsedRealtime() <= deadline);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                activity.findViewById(R.id.i2p_visit_start).performClick();
                final var fresh = (AlertDialog) field(activity, "confirmation");
                assertNotNull(fresh); assertNotSame("Fresh Open creates a new dialog", canceled.get(), fresh);
                assertFalse(((CheckBox) fresh.findViewById(R.id.i2p_first_identity_consent)).isChecked());
                fresh.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context()));
            });
        }
    }
    @Test public void untrustedReadableNameRefusesBeforeCreatingPrivatePreparation() {
        final var before = new AtomicReference<Object>();
        final var url = "http://purl-unmapped-" + java.util.UUID.randomUUID().toString() + ".i2p/";
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active());
                activity.findViewById(R.id.i2p_visit_start).performClick();
                final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            final long deadline = SystemClock.elapsedRealtime() + 5000;
            final var finished = new AtomicReference<>(false);
            do {
                BoundedActivityAction.onActivity(scenario, activity -> finished.set(!(Boolean) field(activity, "readingNaming")));
                if (finished.get()) break;
                SystemClock.sleep(25);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertTrue("Local naming refusal completes", finished.get());
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(activity.getString(R.string.i2p_visit_blocked), ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString());
                assertFalse(((TextView) activity.findViewById(R.id.viewer_route_reason)).getText().toString().isEmpty());
            });
        }
    }
    @crypto.crab.app.purl.tor.IsolatedTorProbe
    @Test public void globalTorPreferenceCannotStartActualTorThroughI2pEntryConsentOrRecreation() throws Exception {
        final var context = context();
        final String refusedUrl;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var accepted = names.refresh();
            assertTrue("Local admission fixture requires known naming authority",
                    accepted.status == I2pNamingStore.Status.PRESENT || accepted.status == I2pNamingStore.Status.NEVER_INITIALIZED);
            final var used = new java.util.HashSet<String>();
            if (accepted.snapshot != null) for (final var entry : accepted.snapshot.entries) used.add(entry.name);
            String missing = null;
            for (int i = 0; i <= used.size(); i++) {
                final String candidate = "purl-no-mapping-test-" + i + ".i2p";
                if (!used.contains(candidate)) { missing = candidate; break; }
            }
            assertNotNull("A bounded positively unmapped name", missing);
            refusedUrl = "http://" + missing + "/";
        }
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final var nativeService = org.torproject.jni.TorService.class;
        assertNotNull("Actual service inventory must be available", context.getSystemService(Context.ACTIVITY_SERVICE));
        assertFalse("Requires fresh actual native Tor service absence",
                crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, nativeService));
        final var controller = crypto.crab.app.purl.tor.TorController.get(context);
        final Field started = controller.getClass().getDeclaredField("started"); started.setAccessible(true);
        final Field backend = controller.getClass().getDeclaredField("backend"); backend.setAccessible(true);
        assertEquals("Actual production backend, no fixture controller", "NativeBackend", backend.get(controller).getClass().getSimpleName());
        assertFalse("A previously started controller is not this acceptance cell", started.getBoolean(controller));
        final var snapshot = controller.snapshot();
        final var preparation = new AtomicReference<Object>();
        SharedPreferencesUtils.setAppUseTor(context, true);
        try {
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, refusedUrl));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    preparation.set(active());
                    assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                    assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    activity.findViewById(R.id.i2p_visit_start).performClick();
                    final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
                    assertSame(preparation.get(), active());
                });
                scenario.recreate();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                    assertSame(preparation.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    activity.findViewById(R.id.i2p_visit_start).performClick();
                    final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                });
                final long namingDeadline = SystemClock.elapsedRealtime() + 5000;
                final var namingFinished = new AtomicReference<>(false);
                do {
                    BoundedActivityAction.onActivity(scenario, activity -> namingFinished.set(!(Boolean) field(activity, "readingNaming")));
                    if (namingFinished.get()) break;
                    SystemClock.sleep(25);
                } while (SystemClock.elapsedRealtime() < namingDeadline);
                assertTrue("Local naming admission completes", namingFinished.get());
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals(activity.getString(R.string.i2p_visit_blocked),
                            ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString());
                    assertSame(preparation.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                });
                assertFalse("Inherited start/resume/recreation never starts actual Tor", started.getBoolean(controller));
                assertSame(snapshot, controller.snapshot());
                assertFalse(crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, nativeService));
            }
            assertTrue("Fixed I2P entry retains the global Tor preference", SharedPreferencesUtils.isAppUseTor(context));
            assertFalse("Actual viewer destruction cannot start delayed Tor", started.getBoolean(controller));
            assertSame(snapshot, controller.snapshot());
            assertFalse(crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, nativeService));
        } finally { SharedPreferencesUtils.setAppUseTor(context, previousTor); }
    }
    @Test public void i2pDebuggerArmsFutureAdmissionsWithoutStartOrReplayAndIsNotRestored() {
        final var before = new AtomicReference<Object>();
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active()); assertDebuggerNotice(activity);
                final androidx.appcompat.widget.SwitchCompat control = activity.findViewById(R.id.enable_debug_switch);
                assertFalse(control.isChecked());
                control.setChecked(true);
                assertTrue(control.isChecked()); assertTrue(control.isEnabled());
                assertSame(before.get(), active());
                assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(activity.getString(R.string.i2p_visit_not_started),
                        ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString());
            });
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertDebuggerNotice(activity);
                assertFalse(((androidx.appcompat.widget.SwitchCompat) activity.findViewById(R.id.enable_debug_switch)).isChecked());
                assertSame(before.get(), active());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
            });
        }
    }
    @Test public void i2pDetailsUsesSharedToggleWithoutAnotherRouteStrip() {
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(android.view.View.GONE, activity.findViewById(R.id.viewer_network_details).getVisibility());
                assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick());
                assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.viewer_network_details).getVisibility());
                assertEquals(activity.getString(R.string.i2p_visit_details_text) + "\n\n"
                                + activity.getString(R.string.i2p_visit_observed_phase, activity.getString(R.string.i2p_phase_none))
                                + "\n\n" + activity.getString(R.string.i2p_wire_unknown),
                        ((TextView) activity.findViewById(R.id.viewer_route_details)).getText().toString());
                assertSame(activity.findViewById(R.id.viewer_network_panel),
                        activity.findViewById(R.id.viewer_route_summary).getParent());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
            });
        }
    }
    private static void assertDebuggerNotice(I2pVisitActivity activity) {
        final androidx.appcompat.widget.SwitchCompat control = activity.findViewById(R.id.enable_debug_switch);
        assertFalse(control.isChecked()); assertTrue(control.isEnabled());
        final TextView notice = activity.findViewById(R.id.i2p_debugger_unavailable);
        assertEquals(android.view.View.VISIBLE, notice.getVisibility());
        assertEquals(activity.getString(R.string.i2p_debug_notice), notice.getText().toString());
    }

    private static Object invoke(Object owner, String name) {
        try { final var method = WebActivity.class.getDeclaredMethod(name); method.setAccessible(true); return method.invoke(owner); }
        catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
    }
    private static Object active() { return field(I2pController.get(), "active"); }
    private static Object field(Object owner, String name) {
        try { final Field field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
        catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
    }

    private static String noticeGeometry(android.app.Activity activity) {
        final var config=activity.getResources().getConfiguration();
        final var out=new StringBuilder("skin="+crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity)+" size="+config.screenWidthDp+"x"+config.screenHeightDp+" font="+config.fontScale+"\n");
        for(android.view.View v=activity.findViewById(R.id.tor_privacy_notice);v!=null;v=v.getParent() instanceof android.view.View parent?parent:null) appendBox(out,v);
        if(activity.findViewById(R.id.main) instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            var child=group.getChildAt(i);appendBox(out,child);
            if(child instanceof android.view.ViewGroup inner)for(int j=0;j<inner.getChildCount();j++)appendBox(out,inner.getChildAt(j));
        }
        return out.toString();
    }
    private static void appendBox(StringBuilder out,android.view.View view) {
        String name;try{name=view.getResources().getResourceEntryName(view.getId());}catch(RuntimeException absent){name=view.getClass().getSimpleName();}
        final var rect=new android.graphics.Rect();boolean visible=view.getGlobalVisibleRect(rect);
        out.append(name).append(" v=").append(view.getVisibility()).append(" size=").append(view.getWidth()).append('x').append(view.getHeight()).append(" measured=").append(view.getMeasuredHeight()).append(" scroll=").append(view.getScrollY()).append(" y=").append(view.getY()).append(" rect=").append(visible).append(':').append(rect).append('\n');
    }
}
