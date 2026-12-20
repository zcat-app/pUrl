package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.os.Looper;
import android.view.View;
import android.view.MotionEvent;
import android.view.KeyEvent;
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
import crypto.crab.app.purl.StartChoiceChecks;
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
    @Test public void supportedHttpsEntryStillRequiresExplicitStartAndLoad() throws Exception {
        I2pBrowsingDeviceTest.requireUnmapped("https-unmapped.i2p");
        final var before = new AtomicReference<Object>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> before.set(active()));
        for (final var url : new String[]{"https://" + "a".repeat(52) + ".b32.i2p/", "https://https-unmapped.i2p/"}) {
            try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                final boolean readable = I2pVisitDestination.parse(url).kind == I2pVisitDestination.Kind.READABLE;
                I2pBrowsingDeviceTest.awaitAction(scenario, readable ? R.string.i2p_address_add : R.string.i2p_visit_start);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals(url, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
                    assertTrue(I2pBrowsingCapabilities.supportsPort(443));
                    assertEquals(443, I2pVisitDestination.parse(url).port);
                    if (readable) assertMissingName(activity);
                    else assertTrue(I2pBrowsingDeviceTest.canStart(activity));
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
                        I2pBrowsingDeviceTest.await(scenario, activity -> {
                            final android.view.View entry = activity.findViewById(R.id.i2p_connection_privacy);
                            assertEquals(language, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                            if (entry == null || entry.getWidth() <= 0 || entry.getHeight() <= 0) return false;
                            entry.requestRectangleOnScreen(new android.graphics.Rect(0, 0, entry.getWidth(), entry.getHeight()), true);
                            return entry.getGlobalVisibleRect(new android.graphics.Rect());
                        }, 10000, "Localized I2P privacy entry is laid out and reachable");
                        final var sheet = new AtomicReference<android.app.Dialog>();
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            final View privacy = activity.findViewById(R.id.i2p_connection_privacy);
                            final TextView lead = privacy.findViewById(R.id.i2p_connection_dns_warning);
                            assertTrue(lead.isShown());
                            assertEquals(activity.getString(R.string.i2p_connection_dns_lead), lead.getText().toString());
                            assertTrue(privacy.createAccessibilityNodeInfo().getContentDescription().toString()
                                    .contains(activity.getString(R.string.i2p_visit_privacy_limits)));
                            assertTrue(privacy.performClick());
                            sheet.set((android.app.Dialog) field(field(activity, "sheets"), "dialog"));
                        });
                        I2pBrowsingDeviceTest.await(scenario, activity -> {
                            final TextView full = sheet.get().findViewById(R.id.i2p_connection_privacy_full);
                            assertEquals(activity.getString(R.string.i2p_visit_privacy_limits), full.getText().toString());
                            if (full.getLayout() == null) return false;
                            for (int line = 0; line < full.getLayout().getLineCount(); line++)
                                assertEquals("The native warning wraps without ellipsis", 0, full.getLayout().getEllipsisCount(line));
                            final android.view.View close = sheet.get().findViewById(R.id.i2p_connection_close);
                            final var bounds = new android.graphics.Rect();
                            return close.getGlobalVisibleRect(bounds) && bounds.height() == close.getHeight();
                        }, 10000, "The warning and pinned Close are available together");
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            assertTrue(sheet.get().findViewById(R.id.i2p_connection_close).performClick());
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
    private static void initialHint(AlertDialog dialog) {
        final var context = dialog.getContext();
        final boolean locked = dialog.findViewById(R.id.i2p_first_identity_consent) != null;
        final var check = context.getString(R.string.start_check_identity, context.getString(R.string.i2p_confirm_identity_label));
        final var open = context.getString(R.string.start_auto_open);
        StartChoiceChecks.centeredHint(dialog, locked ? check : open);
        final var matches = new java.util.ArrayList<View>();
        dialog.getWindow().getDecorView().findViewsWithText(matches, locked ? open : check, View.FIND_VIEWS_WITH_TEXT);
        for (final var match : matches) assertFalse("Only the current instruction is visible", match.isShown());
    }

    @Test public void onlyFreshI2pViewerOffersConnectAndOpenAndDismissingStartsNothing() {
        final var baseline = new AtomicReference<Object>();
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                baseline.set(active());
                assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (AlertDialog) field(activity, "confirmation");
                assertNotNull(dialog);
                StartChoiceChecks.eligible(dialog);
                initialHint(dialog);
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isShown());
                assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isShown());
                dialog.dismiss();
                assertSame(baseline.get(), active());
            });
            scenario.recreate();
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (AlertDialog) field(activity, "confirmation");
                assertNotNull(dialog);
                StartChoiceChecks.plain(dialog, R.string.i2p_visit_start_confirm);
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isShown());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertSame(baseline.get(), active());
                dialog.dismiss();
            });
        }
    }

    @Test public void initialScreenAndActualRecreationDoNotStartOrReplayAndLoadIsDisabled() {
        final var before = new AtomicReference<Object>();
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active()); assertEquals(URL, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertTrue(activity.findViewById(R.id.i2p_visit_cancel).isShown());
                assertFalse(activity.findViewById(R.id.i2p_visit_stop).isEnabled());
            });
            assertUnloadedRouteStatus(scenario, R.string.i2p_visit_not_started);
            scenario.recreate();
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(URL, ((TextView) activity.findViewById(R.id.i2p_visit_destination)).getText().toString());
            });
            assertUnloadedRouteStatus(scenario, R.string.i2p_visit_not_started);
        }
    }
    @Test public void sharedRendererStartsScriptlessNetworkBlockedWithoutNativeLeaseOrRequest() {
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitStart(scenario);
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
                assertEquals(View.GONE, save.findViewById(R.id.dialog_add_archive_mht).getVisibility());
                assertEquals(View.VISIBLE, save.findViewById(R.id.dialog_archive_unavailable).getVisibility());
                assertTrue(save.findViewById(R.id.dialog_add_address_book).isEnabled());
                assertFalse(save.findViewById(R.id.dialog_add_archive_mht).performClick());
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
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active());
                activity.findViewById(R.id.i2p_visit_start).performClick();
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (AlertDialog) field(activity, "confirmation"); assertNotNull(dialog);
                canceled.set(dialog);
                final TextView destination = dialog.findViewById(R.id.i2p_visit_dialog_destination);
                final TextView notice = dialog.findViewById(R.id.i2p_visit_dialog_notice);
                StartChoiceChecks.eligible(dialog);
                initialHint(dialog);
                assertNotNull(destination); assertNotNull(notice);
                assertEquals(URL, destination.getText().toString());
                assertEquals(activity.getText(R.string.start_data), notice.getText());
                assertTrue(notice.isShown());
                StartChoiceChecks.visibleCopy(dialog, activity.getString(R.string.start_i2p_dns));
                StartChoiceChecks.visibleCopy(dialog, activity.getString(R.string.start_i2p_lifetime,
                        activity.getString(R.string.load_page)));
                assertEquals("No second, hidden copy of the disclosure", View.GONE,
                        dialog.findViewById(android.R.id.message) == null ? View.GONE
                                : dialog.findViewById(android.R.id.message).getVisibility());
                final CheckBox identity = dialog.findViewById(R.id.i2p_first_identity_consent);
                StartChoiceChecks.visibleCopy(dialog, activity.getString(identity == null
                        ? R.string.start_saved_identity : R.string.start_store_identity));
                if (identity != null) {
                    assertFalse(identity.isSaveEnabled());
                    StartChoiceChecks.visibleCopy(dialog, activity.getString(R.string.start_check_identity,
                            activity.getString(R.string.i2p_confirm_identity_label)));
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                    assertTrue(dialog.isShowing());
                    assertSame(before.get(), active());
                }
                I2pBrowsingDeviceTest.consent(dialog, identity != null);
                StartChoiceChecks.centeredHint(dialog, activity.getString(R.string.start_auto_open));
                if (identity != null) {
                    assertEquals(activity.getText(R.string.i2p_confirm_identity_label), identity.getText());
                    identity.setChecked(false);
                    assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
                    initialHint(dialog);
                    identity.setChecked(true);
                    StartChoiceChecks.centeredHint(dialog, activity.getString(R.string.start_auto_open));
                }
                assertTrue(dialog.findViewById(R.id.viewer_start_details).performClick());
                StartChoiceChecks.advanced(dialog, true);
                StartChoiceChecks.informationGroup(dialog, R.string.i2p_start_limits,
                        R.string.i2p_start_technical, R.string.i2p_start_session);
                if (identity != null) {
                    StartChoiceChecks.informationGroup(dialog, R.string.i2p_start_identity,
                            R.string.i2p_confirm_identity_limits);
                } else {
                    final var matches = new java.util.ArrayList<View>();
                    dialog.getWindow().getDecorView().findViewsWithText(matches,
                            activity.getString(R.string.i2p_start_identity), View.FIND_VIEWS_WITH_TEXT);
                    for (var match : matches) assertFalse(match.isShown());
                }
            });
            I2pBrowsingDeviceTest.await(scenario, a -> {
                final View choice = canceled.get().findViewById(R.id.viewer_connect_only);
                return choice.isLaidOut() && !choice.isLayoutRequested();
            }, 5000, "Expanded option laid out");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = canceled.get();
                final CheckBox choice = dialog.findViewById(R.id.viewer_connect_only);
                final View details = dialog.findViewById(R.id.viewer_start_details);
                final int target = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                for (View control : new View[]{details, choice, dialog.getButton(AlertDialog.BUTTON_POSITIVE),
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)}) {
                    assertTrue(control.isShown() && control.isFocusable() && control.isClickable());
                    assertTrue(control.getWidth() >= target && control.getHeight() >= target);
                }
                final var node = choice.createAccessibilityNodeInfo();
                assertTrue(node.isCheckable() && !node.isChecked() && node.isClickable());
                assertEquals(activity.getString(R.string.viewer_connect_without_opening), node.getText().toString());
                assertTrue(choice.requestFocusFromTouch());
                assertTrue(choice.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)));
                assertFalse("Key down alone must not select Connect only", choice.isChecked());
                // CompoundButton toggles before returning its OnClickListener result. This checkbox
                // uses OnCheckedChangeListener, so an effective key up can return false.
                choice.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
                assertTrue("Key up selects Connect only", choice.isChecked());
                StartChoiceChecks.primary(dialog, R.string.viewer_connect_only);
            });
            I2pBrowsingDeviceTest.await(scenario, a -> canceled.get().<CheckBox>findViewById(
                    R.id.viewer_connect_only).isChecked(), 5000, "Keyboard selects connect only");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = canceled.get();
                final CheckBox choice = dialog.findViewById(R.id.viewer_connect_only);
                assertTrue(choice.createAccessibilityNodeInfo().isChecked());
                StartChoiceChecks.primary(dialog, R.string.viewer_connect_only);
                choice.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null);
                assertFalse(choice.isChecked());
                StartChoiceChecks.primary(dialog, R.string.viewer_connect_and_open);
                final var visible = new android.graphics.Rect();
                assertTrue(choice.getLocalVisibleRect(visible));
                final int[] location = new int[2];
                choice.getLocationInWindow(location);
                final long down = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                            location[0] + visible.centerX(), location[1] + visible.centerY(), 0);
                    event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    try {
                        assertTrue(dialog.dispatchTouchEvent(event));
                    } finally {
                        event.recycle();
                    }
                }
            });
            I2pBrowsingDeviceTest.await(scenario, a -> canceled.get().<CheckBox>findViewById(
                    R.id.viewer_connect_only).isChecked(), 5000, "Dialog touch selects connect only");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = canceled.get();
                final CheckBox choice = dialog.findViewById(R.id.viewer_connect_only);
                assertTrue(dialog.findViewById(R.id.viewer_start_details).performClick());
                StartChoiceChecks.advanced(dialog, false);
                assertFalse(choice.isShown());
                StartChoiceChecks.centeredHint(dialog, activity.getString(R.string.start_open_later));
                StartChoiceChecks.primary(dialog, R.string.viewer_connect_only);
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
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var fresh = (AlertDialog) field(activity, "confirmation");
                assertNotNull(fresh); assertNotSame("Fresh Open creates a new dialog", canceled.get(), fresh);
                StartChoiceChecks.eligible(fresh);
                final CheckBox freshBox = fresh.findViewById(R.id.i2p_first_identity_consent);
                assertEquals(canceled.get().findViewById(R.id.i2p_first_identity_consent) != null, freshBox != null);
                if (freshBox != null) assertFalse(freshBox.isChecked());
                fresh.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(before.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context()));
            });
        }
    }
    private static void assertMissingName(I2pVisitActivity activity) {
        assertNull(field(activity, "confirmation"));
        assertNull(field(activity, "preparation"));
        assertEquals(activity.getString(R.string.i2p_address_missing),
                activity.<TextView>findViewById(R.id.viewer_route_reason).getText().toString());
        assertEquals(activity.getString(R.string.i2p_address_add),
                activity.<TextView>findViewById(R.id.i2p_visit_start).getText().toString());
        assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
        assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
    }

    @Test public void missingNameOffersExactAddWithNoDestinationOrConsentAndPreservesVisitOnReturn() {
        final var host = "missing-" + java.util.UUID.randomUUID() + ".i2p";
        final String url = "https://" + host + "/a?q=%2f#part";
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(crypto.crab.app.purl.ui.I2pNamesActivity.class.getName(), null, false);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, R.string.i2p_address_add);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertMissingName(activity);
                assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
                assertNull(field(activity, "confirmation"));
            });
            final var child = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
            assertNotNull(child);
            try {
                I2pBrowsingDeviceTest.await(scenario, activity -> {
                    final TextView name = child.findViewById(R.id.i2p_names_name);
                    return name != null && name.isShown() && host.contentEquals(name.getText());
                }, 5000, "Only the exact readable host is prefilled");
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("", child.<TextView>findViewById(R.id.i2p_names_destination).getText().toString());
                    assertEquals("", child.<TextView>findViewById(R.id.i2p_names_provenance).getText().toString());
                    assertFalse(child.findViewById(R.id.i2p_names_confirm).isShown());
                    assertNull(field(activity, "preparation"));
                });
            } finally { BoundedActivityAction.onActivity(scenario, activity -> child.finish()); }
            I2pBrowsingDeviceTest.await(scenario, activity -> child.isDestroyed() && activity.hasWindowFocus()
                    && I2pBrowsingDeviceTest.offers(activity, R.string.i2p_address_add), 5000, "Return to the original Visit");
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertMissingName(activity);
                assertTrue((Boolean) field(activity, "mayOfferInitialOpen"));
                assertEquals(url, activity.<TextView>findViewById(R.id.i2p_visit_destination).getText().toString());
            });
        } finally { instrumentation.removeMonitor(monitor); }
    }

    @Test public void untrustedReadableNameRefusesBeforeCreatingPrivatePreparation() {
        final var before = new AtomicReference<Object>();
        final var url = "http://purl-unmapped-" + java.util.UUID.randomUUID().toString() + ".i2p/";
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context(), I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, R.string.i2p_address_add);
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active());
                assertMissingName(activity);
                assertSame(before.get(), active());
            });
            assertUnloadedRouteStatus(scenario, R.string.i2p_visit_not_started);
        }
    }
    @crypto.crab.app.purl.tor.IsolatedTorProbe
    @Test public void globalTorPreferenceCannotStartActualTorThroughI2pEntryConsentOrRecreation() throws Exception {
        final var context = context();
        assertNull("Offline refusal requires a disconnected guest",
                context.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork());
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
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                I2pBrowsingDeviceTest.awaitStart(scenario);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    preparation.set(active());
                    assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                    assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    assertEquals(I2pController.StartRefusal.NETWORK, I2pController.get().startRefusal(activity));
                    assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
                });
                I2pBrowsingDeviceTest.awaitConfirmation(scenario);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final var dialog = (AlertDialog) field(activity, "confirmation");
                    assertNotNull(dialog);
                    StartChoiceChecks.eligible(dialog);
                    initialHint(dialog);
                    I2pBrowsingDeviceTest.consent(dialog, dialog.findViewById(R.id.i2p_first_identity_consent) != null);
                    StartChoiceChecks.centeredHint(dialog, activity.getString(R.string.start_auto_open));
                    StartChoiceChecks.selectPlain(dialog, R.string.i2p_visit_start_confirm);
                    assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
                });
                I2pBrowsingDeviceTest.await(scenario, activity -> field(activity, "confirmation") == null
                        && activity.getString(R.string.i2p_visit_network_required).contentEquals(
                        activity.<TextView>findViewById(R.id.viewer_route_reason).getText()), 5000, "Eligible Start refused offline");
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertFalse((Boolean) field(activity, "mayOfferInitialOpen"));
                    assertNull(field(activity, "preparation"));
                    assertSame(preparation.get(), active());
                    assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                });
                assertFalse(started.getBoolean(controller));
                assertSame(snapshot, controller.snapshot());
                assertFalse(crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, nativeService));
                scenario.recreate();
                I2pBrowsingDeviceTest.awaitStart(scenario);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                    assertSame(preparation.get(), active()); assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                    assertNull(field(activity, "confirmation"));
                    assertNull(field(activity, "preparation"));
                    assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
                    assertFalse((Boolean) field(activity, "mayOfferInitialOpen"));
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
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(active()); assertDebuggerNotice(activity);
                final androidx.appcompat.widget.SwitchCompat control = activity.findViewById(R.id.enable_debug_switch);
                assertFalse(control.isChecked());
                control.setChecked(true);
                assertTrue(control.isChecked()); assertTrue(control.isEnabled());
                assertSame(before.get(), active());
                assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
            });
            assertUnloadedRouteStatus(scenario, R.string.i2p_visit_not_started);
            scenario.recreate();
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertDebuggerNotice(activity);
                assertFalse(((androidx.appcompat.widget.SwitchCompat) activity.findViewById(R.id.enable_debug_switch)).isChecked());
                assertSame(before.get(), active());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
            });
        }
    }
    private static void assertUnloadedRouteStatus(ActivityScenario<I2pVisitActivity> scenario, int status) {
        I2pBrowsingDeviceTest.await(scenario, activity -> {
            final TextView route = activity.findViewById(R.id.private_viewer_route_status);
            final TextView page = activity.findViewById(R.id.private_viewer_page_status);
            // The route resource starts with a glyph that the strip draws as a separate drawable.
            return route != null && route.isShown()
                    && activity.getString(status).substring(2).contentEquals(route.getText())
                    && page != null && page.isShown()
                    && activity.getString(R.string.nym_viewer_page_not_loaded).contentEquals(page.getText())
                    && activity.getString(R.string.viewer_page_not_loaded).substring(2).equals(page.getContentDescription());
        }, 5000, "The new strip shows separate route and not-loaded page states");
    }

    @Test public void i2pDetailsUsesThemedSheetWithoutAnotherRouteStrip() {
        try (final var scenario = launch(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                final View route = activity.findViewById(R.id.private_viewer_route_status);
                return route != null && route.isShown() && route.isClickable();
            }, 5000, "The visible route status opens Network details");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final View pane = activity.findViewById(R.id.viewer_network_details);
                final View route = activity.findViewById(R.id.private_viewer_route_status);
                assertEquals(View.GONE, pane.getVisibility());
                assertTrue(route.performClick());
                final var sheet = (android.app.Dialog) field(field(activity, "sheets"), "dialog");
                assertTrue(sheet.isShowing());
                assertEquals(View.GONE, pane.getVisibility());
                assertSame(route, activity.findViewById(R.id.private_viewer_route_status));
                assertNull(sheet.findViewById(R.id.private_viewer_route_status));
                assertNull(sheet.findViewById(R.id.viewer_route_summary));
                final var facts = new java.util.ArrayList<View>();
                sheet.getWindow().getDecorView().findViewsWithText(facts, activity.getString(R.string.i2p_wire_unknown),
                        View.FIND_VIEWS_WITH_TEXT);
                assertEquals(1, facts.size());
                final String text = ((TextView) facts.get(0)).getText().toString();
                assertTrue(text.contains(activity.getString(R.string.i2p_visit_details_text)));
                assertTrue(text.contains(activity.getString(R.string.i2p_visit_observed_phase, activity.getString(R.string.i2p_phase_none))));
                assertTrue(text.contains(activity.getString(R.string.viewer_page_not_loaded).substring(2)));
                assertTrue(sheet.findViewById(R.id.i2p_connection_close).performClick());
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertNull(field(activity, "preparation"));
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

}
