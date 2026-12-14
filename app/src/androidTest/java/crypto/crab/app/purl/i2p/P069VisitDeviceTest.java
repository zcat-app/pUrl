package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.app.Dialog;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.button.MaterialButtonToggleGroup;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CleanupPreview;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.I2pNamesActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.ui.web.ViewerChecklist;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.ArrayList;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Local presentation and input on the ordinary Android APK. No router starts or page requests. */
@RunWith(AndroidJUnit4.class)
public final class P069VisitDeviceTest {
    private static final String ADDRESS = "https://example.org/exact?a=1&a=2#raw";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final android.content.Context app = instrumentation.getTargetContext();
    private Appearance original;
    private String originalLanguage;
    private boolean originalScreenProtection;

    @Before public void rememberAppearance() {
        original = SharedPreferencesUtils.getAppearance(app);
        if ("cs".equals(InstrumentationRegistry.getArguments().getString("purlFidelityLocale"))) {
            originalLanguage = SharedPreferencesUtils.getAppLanguage(app);
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, "cs"));
        }
        if (CleanupPreview.enabled()) {
            originalScreenProtection = SharedPreferencesUtils.isAppProtectScreenContent(app);
            assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(app, false));
        }
    }

    @After public void restoreAppearance() {
        SharedPreferencesUtils.updateAppearance(app, current -> original);
        if ("cs".equals(InstrumentationRegistry.getArguments().getString("purlFidelityLocale"))) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, originalLanguage));
        }
        if (CleanupPreview.enabled())
            assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(app, originalScreenProtection));
    }

    @Test public void i2pPreparationControlsFollowTheFocusedViewerShell() {
        final boolean configuredScripts = SharedPreferencesUtils.isAppUseJavascript(app);
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        try {
            for (final var skin : Appearance.Skin.values()) {
                choose(skin);
                final var shells = new ArrayList<I2pVisitActivity>();
                final var phase = new java.util.concurrent.atomic.AtomicReference<String>();
                I2pVisitActivity.beforePreparationMountForTests = activity -> {
                    assertTrue("The native shell already owns window focus", activity.hasWindowFocus());
                    assertTrue(activity.findViewById(R.id.main).isLaidOut());
                    assertTrue(activity.findViewById(R.id.back_arrow).isShown());
                    assertNull(activity.findViewById(R.id.i2p_visit_start));
                    assertNull(activity.findViewById(R.id.i2p_visit_load));
                    assertFalse(I2pBrowsingDeviceTest.canStart(activity));
                    assertFalse(I2pBrowsingDeviceTest.observeLoadReadiness(activity, phase));
                    assertNull(activity.findViewById(R.id.activity_web_view));
                    assertNull(I2pBrowsingDeviceTest.preparation(activity));
                    shells.add(activity);
                };
                try (final var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                        final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                    awaitUnstartedPreparation(viewer);
                    BoundedActivityAction.onActivity(viewer, a -> {
                        assertEquals(java.util.List.of(a), shells);
                        assertFalse(I2pBrowsingDeviceTest.observeLoadReadiness(a, phase));
                    });
                    viewer.recreate();
                    awaitUnstartedPreparation(viewer);
                    BoundedActivityAction.onActivity(viewer, a -> {
                        assertEquals(2, shells.size());
                        assertTrue(shells.get(0).isDestroyed());
                        assertSame(a, shells.get(1));
                        assertFalse(I2pBrowsingDeviceTest.observeLoadReadiness(a, phase));
                    });
                }
            }
        } finally {
            I2pVisitActivity.beforePreparationMountForTests = null;
            SharedPreferencesUtils.setAppUseJavascript(app, configuredScripts);
        }
    }

    private void awaitUnstartedPreparation(ActivityScenario<I2pVisitActivity> viewer) {
        I2pBrowsingDeviceTest.awaitAction(viewer, R.string.i2p_address_add);
        BoundedActivityAction.onActivity(viewer, a -> {
            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
            assertNull(I2pBrowsingDeviceTest.preparation(a));
            assertEquals("0", a.<TextView>findViewById(R.id.request_counter_value).getText().toString());
        });
    }

    @Test public void contextualInfoAndToolsKeepTheExactDraftAndSelection() {
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        for (final var skin : Appearance.Skin.values()) {
            choose(skin);
            try (final var visit = ActivityScenario.launch(VisitActivity.class);
                    final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                instrumentation.addMonitor(monitor);
                try {
                    BoundedActivityAction.onActivity(visit, activity -> {
                        final EditText field = activity.findViewById(R.id.visit_url);
                        field.setText(ADDRESS);
                        field.setSelection(11, 18);
                        activity.<MaterialButtonToggleGroup>findViewById(R.id.visit_route_group).check(R.id.visit_route_nym);
                    });
                    tap(R.id.visit_info);
                    BoundedActivityAction.onActivity(visit, activity -> {
                        final Dialog info = (Dialog) I2pBrowsingDeviceTest.field(activity, "presentationDialog");
                        assertTrue(info.isShowing());
                        assertEquals(activity.getString(R.string.nym_route_choice_description),
                                info.<TextView>findViewById(R.id.visit_info_body1).getText().toString());
                        assertTrue(info.findViewById(R.id.visit_info_heading1).isAccessibilityHeading());
                        assertTrue(launches.isEmpty());
                    });
                    touchControl("android", "button1");
                    BoundedActivityAction.onActivity(visit, P069VisitDeviceTest::assertDraft);
                    revealVisitTools(visit);
                    tap(R.id.visit_more);
                    BoundedActivityAction.onActivity(visit, activity -> {
                        final Dialog tools = (Dialog) I2pBrowsingDeviceTest.field(activity, "presentationDialog");
                        assertTrue(tools.findViewById(R.id.visit_snapshot).isShown());
                        assertTrue(tools.findViewById(R.id.visit_i2p_names).isShown());
                        assertTrue(launches.isEmpty());
                    });
                    touchVisitToolsClose(visit);
                    BoundedActivityAction.onActivity(visit, P069VisitDeviceTest::assertDraft);
                    revealVisitTools(visit);
                    tap(R.id.visit_more);
                    tap(R.id.visit_snapshot);
                    BoundedActivityAction.onActivity(visit, activity -> {
                        assertEquals(1, launches.size());
                        assertEquals(WebActivity.class.getName(), launches.remove(0).getComponent().getClassName());
                        assertDraft(activity);
                    });
                    revealVisitTools(visit);
                    tap(R.id.visit_more);
                    tap(R.id.visit_i2p_names);
                    BoundedActivityAction.onActivity(visit, activity -> {
                        assertEquals(1, launches.size());
                        assertEquals(I2pNamesActivity.class.getName(), launches.remove(0).getComponent().getClassName());
                        assertDraft(activity);
                    });
                } finally { instrumentation.removeMonitor(monitor); }
            }
        }
    }

    @Test public void i2pRouteCaptionsKeepContrastAfterViewerStartup() {
        final boolean scripts = SharedPreferencesUtils.isAppUseJavascript(app);
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        try {
            for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{
                    Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> old.select(skin).mode(mode)));
                try (var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                     var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                    awaitUnstartedPreparation(viewer);
                    BoundedActivityAction.onActivity(viewer, a -> {
                        assertEquals(skin, a.presentation().skin());
                        assertEquals(mode == Appearance.Mode.DARK, a.presentation().dark());
                        final var presenter = (I2pVisitSheets) I2pBrowsingDeviceTest.field(a, "sheets");
                        final var inline = (TextView) I2pBrowsingDeviceTest.field(presenter, "checkStatus");
                        assertTrue(a.findViewById(R.id.i2p_connection_options).performClick());
                        assertTrue(sheet(a).findViewById(R.id.i2p_connection_facts).performClick());
                        assertRouteCaptions(a, presenter, inline);
                        assertTrue(sheet(a).findViewById(R.id.i2p_connection_checks).performClick());
                        assertRouteCaptions(a, presenter, inline);
                        sheet(a).dismiss();
                        assertNull(I2pBrowsingDeviceTest.preparation(a));
                        assertEquals("0", a.<TextView>findViewById(R.id.request_counter_value).getText().toString());
                    });
                }
            }
        } finally { SharedPreferencesUtils.setAppUseJavascript(app, scripts); }
    }

    private static void assertRouteCaptions(I2pVisitActivity a, I2pVisitSheets presenter, TextView inline) {
        final TextView phase = sheet(a).findViewById(R.id.i2p_connection_phase);
        for (var tone : I2pVisitPresentation.Tone.values()) {
            final var panel = new I2pVisitPresentation.Panel(tone.name(), "", "", "",
                    true, false, false, false, false, false, false, "", "", false, false, tone);
            presenter.update(panel, ViewerChecklist.i2p(3), false);
            for (var caption : new TextView[]{inline, phase}) {
                assertEquals(tone.name(), caption.getText().toString());
                assertNotNull(caption.getCompoundDrawablesRelative()[0]);
                final int fill = captionFill(caption);
                final double ratio = androidx.core.graphics.ColorUtils.calculateContrast(caption.getCurrentTextColor(), fill);
                assertTrue(a.presentation() + " " + tone + " contrast " + ratio, ratio >= 7);
            }
        }
    }

    private static int captionFill(View caption) {
        for (var parent = caption.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view.getBackground() instanceof android.graphics.drawable.GradientDrawable shape
                    && shape.getColor() != null && android.graphics.Color.alpha(shape.getColor().getDefaultColor()) == 255)
                return shape.getColor().getDefaultColor();
        }
        throw new AssertionError("Missing I2P caption surface");
    }

    @Test public void stoppedI2pVisitNamesBothActionsInOrder() {
        for (String tag : new String[]{"en", "cs", "es", "ru"}) {
            final var config = new android.content.res.Configuration();
            config.setLocale(java.util.Locale.forLanguageTag(tag));
            final var local = app.createConfigurationContext(config);
            final String message = local.getString(R.string.i2p_visit_stopped);
            final int start = message.indexOf(local.getString(R.string.i2p_visit_start));
            assertTrue(tag, start >= 0);
            assertTrue(tag, message.indexOf(local.getString(R.string.i2p_connection_load)) > start);
            if ("en".equals(tag)) assertEquals("The visit ended. When Start is available, tap it to reconnect. "
                    + "Then tap Load to open the site.", message);
        }
    }

    @Test public void i2pOptionsChecksAndStopUseReachableLocalSheets() {
        for (final var skin : Appearance.Skin.values()) {
            choose(skin);
            try (final var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                    final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                settleI2pScriptConsent(viewer, instrumentation.getUiAutomation(), false);
                I2pBrowsingDeviceTest.await(viewer, activity -> {
                    final View options = activity.findViewById(R.id.i2p_connection_options);
                    if (!options.isLaidOut()) return false;
                    final View start = activity.findViewById(R.id.i2p_visit_start);
                    final int gap = Math.round(11 * activity.getResources().getDisplayMetrics().density);
                    return options.getTop() - start.getBottom() == gap;
                }, 10000, "the approved action gap is laid out");
                BoundedActivityAction.onActivity(viewer, activity -> {
                    final TextView page = activity.findViewById(R.id.private_viewer_page_status);
                    assertTrue(page.isShown());
                    assertFalse(activity.findViewById(R.id.viewer_task_bar_wrap).isShown());
                    assertEquals(activity.getString(R.string.nym_viewer_page_not_loaded), page.getText().toString());
                    assertEquals(activity.getString(R.string.viewer_page_not_loaded).substring(2), page.getContentDescription());
                });
                touchI2p(viewer, R.id.i2p_connection_options, false, true);
                touchI2p(viewer, R.id.i2p_connection_inspect, true, true);
                if (CleanupPreview.enabled()) {
                    I2pBrowsingDeviceTest.await(viewer, activity -> {
                        final View heading = activity.findViewById(R.id.debugger_heading);
                        return activity.hasWindowFocus() && heading.isShown() && heading.getGlobalVisibleRect(new Rect());
                    }, 10000, "Initial Inspect heading is visible");
                    CleanupPreview.capture(app, skin.name().toLowerCase(java.util.Locale.ROOT) + "-i2p-prepare-inspect-first");
                }
                final Rect pauseBounds = i2pTarget(viewer, R.id.enable_debug_switch, false, true);
                CleanupPreview.capture(app, skin.name().toLowerCase(java.util.Locale.ROOT) + "-i2p-prepare-inspect");
                injectTap(instrumentation.getUiAutomation(), "enable_debug_switch", pauseBounds);
                I2pBrowsingDeviceTest.await(viewer, activity ->
                        activity.<android.widget.CompoundButton>findViewById(R.id.enable_debug_switch).isChecked(),
                        10000, "physical touch enables Inspect before Load");
                BoundedActivityAction.onActivity(viewer, activity -> {
                    assertFalse(activity.findViewById(R.id.action_reload_command).isEnabled());
                    assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
                    assertNull(I2pBrowsingDeviceTest.preparation(activity));
                });
                touchI2p(viewer, R.id.enable_debug_switch, false, true);
                I2pBrowsingDeviceTest.await(viewer, activity ->
                        !activity.<android.widget.CompoundButton>findViewById(R.id.enable_debug_switch).isChecked(),
                        10000, "physical touch disables Inspect again");
                i2pTarget(viewer, R.id.i2p_visit_start, false, true);
                i2pTarget(viewer, R.id.i2p_connection_options, false, true);
                touchI2p(viewer, R.id.debugger_heading, false, true);
                touchI2p(viewer, R.id.i2p_connection_options, false, true);
                touchI2p(viewer, R.id.i2p_connection_facts, true, true);
                BoundedActivityAction.onActivity(viewer, activity -> {
                    final Dialog details = sheet(activity);
                    final TextView facts = details.findViewById(R.id.i2p_connection_facts_text);
                    for (int resource : new int[]{R.string.viewer_vpn_scope, R.string.viewer_vpn_limits,
                            R.string.viewer_active_tests_unavailable}) {
                        assertTrue(facts.getText().toString().contains(activity.getString(resource)));
                    }
                    final String[] samples = {"VPN_REPORTED", "NO_VPN_REPORTED", "UNKNOWN"};
                    final int[] expected = {R.string.viewer_vpn_reported, R.string.viewer_vpn_none, R.string.viewer_vpn_unknown};
                    for (int index = 0; index < samples.length; index++) {
                        setVpnFixture(activity, samples[index]);
                        assertTrue(facts.getText().toString().contains(activity.getString(expected[index])));
                        assertSame(details, sheet(activity));
                    }
                    final Object page = I2pBrowsingDeviceTest.field(activity, "displayedPage");
                    callFixture(page, page.getClass(), "prepare");
                    callFixture(activity, WebActivity.class, "updatePageDisplay");
                    assertTrue(facts.getText().toString()
                            .contains(activity.getString(R.string.viewer_page_loading).substring(2)));
                    assertTrue(activity.findViewById(R.id.viewer_task_bar_wrap).isShown());
                    callFixture(page, page.getClass(), "reset");
                    callFixture(activity, WebActivity.class, "updatePageDisplay");
                    assertTrue(facts.getText().toString()
                            .contains(activity.getString(R.string.viewer_page_not_loaded).substring(2)));
                    assertFalse(activity.findViewById(R.id.viewer_task_bar_wrap).isShown());
                    assertNull(I2pBrowsingDeviceTest.preparation(activity));
                });
                touchI2p(viewer, R.id.i2p_connection_checks, true, true);
                BoundedActivityAction.onActivity(viewer, activity -> {
                    final Dialog checks = sheet(activity);
                    final TextView phase = checks.findViewById(R.id.i2p_connection_phase);
                    assertEquals(activity.getString(R.string.i2p_connection_unchecked), phase.getText().toString());
                    assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, phase.getAccessibilityLiveRegion());
                    // Only the presentation consumes this controlled phase. The router observes nothing.
                    final var panel = new I2pVisitPresentation.Panel("Controlled waiting state", "", "", "",
                            false, false, true, false, true, false, true, "", "", false, false,
                            I2pVisitPresentation.Tone.PENDING);
                    final var presenter = (I2pVisitSheets) I2pBrowsingDeviceTest.field(activity, "sheets");
                    I2pVisitPresentation.apply(activity.findViewById(R.id.main), panel);
                    presenter.update(panel, ViewerChecklist.i2p(3), false);
                    assertEquals(panel.stage(), phase.getText().toString());
                    assertTrue(checks.findViewById(R.id.i2p_visit_checklist).isShown());
                    assertNull(I2pBrowsingDeviceTest.preparation(activity));
                });
                touchI2p(viewer, R.id.i2p_connection_close, true, false);
                touchI2p(viewer, R.id.i2p_visit_stop, false, false);
                BoundedActivityAction.onActivity(viewer, activity -> {
                    final Dialog stop = sheet(activity);
                    assertEquals(activity.getString(R.string.i2p_visit_stop_shared),
                            stop.<TextView>findViewById(android.R.id.message).getText().toString());
                    assertTrue(stop.findViewById(R.id.i2p_connection_confirm_stop).isShown());
                });
                touchI2p(viewer, R.id.i2p_connection_close, true, false);
                BoundedActivityAction.onActivity(viewer, activity -> assertNull(I2pBrowsingDeviceTest.preparation(activity)));
            }
        }
    }

    @Test public void unavailableI2pJavaScriptExplainsTheLimitAndKeepsFormsReachable() throws Exception {
        final var unsupported = crypto.crab.app.purl.ui.web.TorBrowserContainment.class
                .getDeclaredField("documentStartUnsupportedForTests");
        unsupported.setAccessible(true);
        final boolean originalProviderFlag = unsupported.getBoolean(null);
        unsupported.setBoolean(null, true);
        try {
            for (final var skin : Appearance.Skin.values()) {
                choose(skin);
                try (final var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                        final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                    I2pBrowsingDeviceTest.await(viewer, activity -> activity.findViewById(R.id.activity_web_view) != null,
                            10000, "The I2P renderer reports the provider's actual capabilities");
                    touchI2p(viewer, R.id.i2p_connection_options, false, true);
                    touchI2p(viewer, R.id.i2p_connection_scripts, true, true);
                    BoundedActivityAction.onActivity(viewer, P069VisitDeviceTest::assertUnavailableScripts);
                    touchI2p(viewer, R.id.i2p_connection_close, true, false);
                    BoundedActivityAction.onActivity(viewer, activity ->
                            activity.<androidx.recyclerview.widget.RecyclerView>findViewById(R.id.private_viewer_status_strip)
                                    .scrollToPosition(2));
                    touchI2p(viewer, R.id.private_viewer_scripts_status, false, true);
                    BoundedActivityAction.onActivity(viewer, P069VisitDeviceTest::assertUnavailableScripts);
                    touchI2p(viewer, R.id.i2p_connection_forms_action, true, true);
                    BoundedActivityAction.onActivity(viewer, activity -> {
                        final Dialog consent = (Dialog) I2pBrowsingDeviceTest.field(activity, "nativeFormsDialog");
                        assertNotNull(consent);
                        assertTrue(consent.isShowing());
                        assertNull(I2pBrowsingDeviceTest.preparation(activity));
                    });
                }
            }
        } finally {
            unsupported.setBoolean(null, originalProviderFlag);
        }
    }

    private static void assertUnavailableScripts(I2pVisitActivity activity) {
        final Dialog current = sheet(activity);
        assertTrue(current.isShowing());
        final TextView notice = current.findViewById(R.id.i2p_connection_script_notice);
        assertTrue(notice.isShown());
        assertEquals(activity.getString(R.string.i2p_javascript_unavailable), notice.getText().toString());
        assertNull(current.findViewById(R.id.i2p_connection_script_action));
        assertTrue(current.findViewById(R.id.i2p_connection_forms_action).isEnabled());
        assertFalse(activity.<android.webkit.WebView>findViewById(R.id.activity_web_view).getSettings().getJavaScriptEnabled());
        assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
    }

    @Test public void i2pFormsActionTracksReadinessWithoutDispatchingStaleInput() {
        for (final var skin : Appearance.Skin.values()) {
            choose(skin);
            try (final var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                    final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                settleI2pScriptConsent(viewer, instrumentation.getUiAutomation(), false);
                touchI2p(viewer, R.id.i2p_connection_options, false, true);
                touchI2p(viewer, R.id.i2p_connection_scripts, true, true);
                BoundedActivityAction.onActivity(viewer, activity -> {
                    final Dialog scripts = sheet(activity);
                    // Simulate the presentation inputs after consent. This grants no renderer lease.
                    setFormsFixture(activity, true, false);
                    final View retry = scripts.findViewById(R.id.i2p_connection_forms_action);
                    assertNotNull(retry);
                    assertTrue(containsVisibleText(retry, activity.getString(R.string.native_forms_retry)));
                    setFormsFixture(activity, true, true);
                    final View disable = scripts.findViewById(R.id.i2p_connection_forms_action);
                    assertNotSame(retry, disable);
                    assertTrue(containsVisibleText(disable, activity.getString(R.string.native_forms_disable)));
                    assertTrue(retry.performClick());
                    assertSame(scripts, sheet(activity));
                    assertEquals(true, I2pBrowsingDeviceTest.field(activity, "nativeFormsConsent"));
                    final TextView notice = activity.findViewById(R.id.i2p_connection_forms_limits);
                    assertTrue(notice.isShown());
                    assertEquals(activity.getString(R.string.native_forms_enabled), notice.getText().toString());
                    final TextView state = scripts.findViewById(R.id.i2p_connection_forms_state);
                    assertEquals(notice.getText().toString(), state.getText().toString());
                });
                touchI2p(viewer, R.id.i2p_connection_forms_action, true, true);
                I2pBrowsingDeviceTest.await(viewer, activity ->
                        Boolean.FALSE.equals(I2pBrowsingDeviceTest.field(activity, "nativeFormsConsent"))
                                && !activity.findViewById(R.id.i2p_connection_forms_limits).isShown()
                                && sheet(activity) == null, 10000, "current Disable removes consent and limitation");
                BoundedActivityAction.onActivity(viewer, activity -> assertNull(I2pBrowsingDeviceTest.preparation(activity)));
            }
        }
    }

    private static boolean containsVisibleText(View view, String text) {
        final var matches = new java.util.ArrayList<View>();
        view.findViewsWithText(matches, text, View.FIND_VIEWS_WITH_TEXT);
        return matches.stream().anyMatch(match -> match instanceof TextView label && label.isShown()
                && text.contentEquals(label.getText()));
    }

    private static void setVpnFixture(WebActivity activity, String value) {
        try {
            final var field = WebActivity.class.getDeclaredField("vpnResult");
            field.setAccessible(true);
            for (Object option : field.getType().getEnumConstants()) {
                if (((Enum<?>) option).name().equals(value)) {
                    field.set(activity, option);
                    callFixture(activity, WebActivity.class, "updateNetworkDisplay");
                    return;
                }
            }
            fail("Missing VPN fixture option " + value);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void setFormsFixture(WebActivity activity, boolean consent, boolean ready) {
        try {
            final var consentField = WebActivity.class.getDeclaredField("nativeFormsConsent");
            final var readyField = WebActivity.class.getDeclaredField("nativeFormsReady");
            consentField.setAccessible(true);
            readyField.setAccessible(true);
            consentField.setBoolean(activity, consent);
            readyField.setBoolean(activity, ready);
            final var failure = WebActivity.class.getDeclaredField("nativeFormsFailure");
            failure.setAccessible(true);
            failure.setInt(activity, ready ? 0 : R.string.native_forms_connection_unavailable);
            callFixture(activity, WebActivity.class, "updateNativeFormsNotice");
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void callFixture(Object target, Class<?> owner, String method) {
        try {
            final var call = owner.getDeclaredMethod(method);
            call.setAccessible(true);
            call.invoke(target);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private void settleI2pScriptConsent(ActivityScenario<I2pVisitActivity> viewer, UiAutomation automation,
                                        boolean withTalkBack) {
        final var decision = new java.util.concurrent.atomic.AtomicReference<Rect>();
        I2pBrowsingDeviceTest.await(viewer, activity -> {
            if (activity.findViewById(R.id.activity_web_view) == null) return false;
            final Dialog prompt = (Dialog) I2pBrowsingDeviceTest.field(activity, "torJavaScriptDialog");
            if (prompt == null) return activity.hasWindowFocus();
            final TextView disable = prompt.findViewById(android.R.id.button1);
            if (disable == null || !disable.hasWindowFocus() || !disable.isLaidOut()) return false;
            assertEquals(activity.getText(R.string.tor_javascript_choose_off).toString(), disable.getText().toString());
            final var bounds = new Rect();
            if (!disable.getLocalVisibleRect(bounds)) return false;
            final int[] origin = new int[2];
            disable.getLocationOnScreen(origin);
            bounds.offset(origin[0], origin[1]);
            decision.set(bounds);
            return true;
        }, 10000, "The I2P viewer has a renderer and it or its JavaScript consent owns the window");
        if (decision.get() != null) {
            if (withTalkBack) {
                final var disable = control(automation, "android:id/button1");
                if (!disable.isAccessibilityFocused())
                    assertTrue(disable.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
                assertTrue(disable.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            } else {
                injectTap(automation, "Disable JavaScript", decision.get());
            }
            android.util.Log.i("P069Device", "Explicitly chose Disable in the I2P JavaScript consent dialog");
        }
        I2pBrowsingDeviceTest.await(viewer, activity -> activity.hasWindowFocus()
                && activity.findViewById(R.id.activity_web_view) != null
                && I2pBrowsingDeviceTest.field(activity, "torJavaScriptDialog") == null,
                10000, "I2P viewer is focused after the consent step");
        BoundedActivityAction.onActivity(viewer, activity -> {
            final var webView = (android.webkit.WebView) I2pBrowsingDeviceTest.field(activity, "webView");
            assertFalse(webView.getSettings().getJavaScriptEnabled());
            assertNull(I2pBrowsingDeviceTest.preparation(activity));
        });
    }

    private void touchI2p(ActivityScenario<I2pVisitActivity> viewer, int id, boolean inSheet, boolean reveal) {
        final Rect bounds = i2pTarget(viewer, id, inSheet, reveal);
        injectTap(instrumentation.getUiAutomation(), app.getResources().getResourceEntryName(id), bounds);
    }

    private Rect i2pTarget(ActivityScenario<I2pVisitActivity> viewer, int id, boolean inSheet, boolean reveal) {
        final var bounds = new Rect();
        final var observation = new java.util.concurrent.atomic.AtomicReference<>("target was absent");
        final String name = app.getResources().getResourceEntryName(id);
        try {
            I2pBrowsingDeviceTest.await(viewer, activity -> {
                final Dialog dialog = inSheet ? sheet(activity) : null;
                final View view = inSheet ? dialog == null ? null : dialog.findViewById(id) : activity.findViewById(id);
                if (view == null) return false;
                final boolean focused = inSheet ? dialog.getWindow().getDecorView().hasWindowFocus() : activity.hasWindowFocus();
                if (reveal && view.isLaidOut())
                    view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
                final boolean visible = view.getLocalVisibleRect(bounds);
                observation.set("shown=" + view.isShown() + " enabled=" + view.isEnabled() + " focused=" + focused
                        + " localVisible=" + (visible ? bounds : "empty")
                        + (id == R.id.enable_debug_switch ? describeBounds(view) : ""));
                if (!view.isLaidOut() || !view.isShown() || !view.isEnabled() || !focused || !visible
                        || bounds.width() < view.getWidth() || bounds.height() < view.getHeight()) return false;
                final int[] xy = new int[2];
                view.getLocationOnScreen(xy);
                bounds.offset(xy[0], xy[1]);
                return true;
            }, 10000, "Visible touch target " + name);
        } catch (AssertionError failure) {
            throw new AssertionError(failure.getMessage() + " [" + observation.get() + "]", failure);
        }
        if (id == R.id.enable_debug_switch) Log.i("PurlInspectTarget", observation.get());
        return bounds;
    }

    private static String describeBounds(View target) {
        final var description = new StringBuilder();
        final var global = new Rect();
        for (View view = target; view != null; view = view.getParent() instanceof View parent ? parent : null) {
            final String name = view.getId() == View.NO_ID ? view.getClass().getSimpleName()
                    : view.getResources().getResourceEntryName(view.getId());
            description.append(" ").append(name).append(" measured=").append(view.getMeasuredWidth())
                    .append("x").append(view.getMeasuredHeight()).append(" laidOut=").append(view.getWidth())
                    .append("x").append(view.getHeight()).append(" globalVisible=")
                    .append(view.getGlobalVisibleRect(global) ? global.toShortString() : "empty");
            if (view.getId() == R.id.main) break;
        }
        return description.toString();
    }

    private void choose(Appearance.Skin skin) {
        SharedPreferencesUtils.updateAppearance(app, old -> old.select(skin)
                .mode(skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT));
    }

    private static Dialog sheet(I2pVisitActivity activity) {
        return (Dialog) I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity, "sheets"), "dialog");
    }

    private static void assertDraft(VisitActivity activity) {
        final EditText field = activity.findViewById(R.id.visit_url);
        assertEquals(ADDRESS, field.getText().toString());
        assertEquals(11, field.getSelectionStart());
        assertEquals(18, field.getSelectionEnd());
        assertEquals(R.id.visit_route_nym,
                activity.<MaterialButtonToggleGroup>findViewById(R.id.visit_route_group).getCheckedButtonId());
    }

    private static void revealVisitTools(ActivityScenario<VisitActivity> visit) {
        final var visible = new java.util.concurrent.atomic.AtomicBoolean();
        await(() -> {
            BoundedActivityAction.onActivity(visit, activity -> {
                visible.set(false);
                if (!activity.hasWindowFocus() || I2pBrowsingDeviceTest.field(activity, "presentationDialog") != null)
                    return;
                final View tools = activity.findViewById(R.id.visit_more);
                if (!tools.isLaidOut()) return;
                final var bounds = new Rect(0, 0, tools.getWidth(), tools.getHeight());
                tools.requestRectangleOnScreen(bounds, true);
                visible.set(tools.getLocalVisibleRect(bounds) && bounds.height() == tools.getHeight());
            });
            return visible.get();
        }, "Tools is fully visible in the focused Visit window");
    }

    private void touchVisitToolsClose(ActivityScenario<VisitActivity> visit) {
        final var bounds = new java.util.concurrent.atomic.AtomicReference<Rect>();
        await(() -> {
            BoundedActivityAction.onActivity(visit, activity -> {
                final Dialog sheet = (Dialog) I2pBrowsingDeviceTest.field(activity, "presentationDialog");
                if (sheet == null || !sheet.isShowing() || !sheet.getWindow().getDecorView().hasWindowFocus()) return;
                final View close = sheet.findViewById(R.id.visit_options_close);
                final var visible = new Rect();
                if (close != null && close.isEnabled() && close.getLocalVisibleRect(visible)
                        && visible.width() == close.getWidth() && visible.height() == close.getHeight()) {
                    final int[] location = new int[2];
                    close.getLocationOnScreen(location);
                    visible.offset(location[0], location[1]);
                    bounds.set(visible);
                }
            });
            return bounds.get() != null;
        }, "The focused Tools sheet has a fully visible Close button");
        injectTap(instrumentation.getUiAutomation(), appId(R.id.visit_options_close), bounds.get());
    }

    private void tap(int id) { touchControl(app.getPackageName(), app.getResources().getResourceEntryName(id)); }

    @IsolatedTorProbe
    @Test public void visitInfoAndToolsAnnounceAndRestoreFocusWithInstalledTalkBack() throws Exception {
        withTalkBack(automation -> {
            for (final var skin : Appearance.Skin.values()) {
                choose(skin);
                try (final var visit = ActivityScenario.launch(VisitActivity.class);
                        final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                    if (skin == Appearance.Skin.ZORRO) {
                        final String guideId = appId(R.id.visit_zorro_guide_text);
                        final var guide = control(automation, guideId);
                        final var expected = new java.util.concurrent.atomic.AtomicReference<String>();
                        BoundedActivityAction.onActivity(visit,
                                activity -> expected.set(activity.getString(R.string.visit_zorro_guide)));
                        assertEquals(expected.get(), guide.getText().toString());
                        android.util.Log.i("P069TalkBack", "reading Visit guide: " + expected.get());
                        if (!guide.isAccessibilityFocused())
                            assertTrue(guide.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
                        await(() -> {
                            final var active = automation.getRootInActiveWindow();
                            final var focus = active == null ? null : active.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                            return focus != null && guideId.equals(focus.getViewIdResourceName());
                        }, "Zorro Visit guide accepts accessibility focus");
                        automation.waitForIdle(700, 4000);
                        android.util.Log.i("P069TalkBack", "read Visit guide");
                    }
                    final String title = app.getString(R.string.visit_help_title);
                    roundTrip(automation, appId(R.id.visit_info), "android:id/button1", title);
                    revealVisitTools(visit);
                    roundTrip(automation, appId(R.id.visit_more), appId(R.id.visit_options_close),
                            app.getString(R.string.visit_more_title));
                }
            }
        });
    }

    @IsolatedTorProbe
    @Test public void i2pSheetsAnnounceAndRestoreFocusWithInstalledTalkBack() throws Exception {
        withTalkBack(automation -> {
            for (final var skin : Appearance.Skin.values()) {
                choose(skin);
                try (final var viewer = ActivityScenario.<I2pVisitActivity>launch(new Intent(app, I2pVisitActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://local-check.i2p/exact"));
                        final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                    settleI2pScriptConsent(viewer, automation, true);
                    final String optionsId = appId(R.id.i2p_connection_options);
                    final var options = control(automation, optionsId);
                    if (!options.isAccessibilityFocused())
                        assertTrue(options.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
                    assertTrue(control(automation, optionsId).performAction(AccessibilityNodeInfo.ACTION_CLICK));
                    assertTrue(control(automation, appId(R.id.i2p_connection_inspect))
                            .performAction(AccessibilityNodeInfo.ACTION_CLICK));
                    assertNotNull(control(automation, appId(R.id.enable_debug_switch)));
                    assertTrue(control(automation, appId(R.id.debugger_heading))
                            .performAction(AccessibilityNodeInfo.ACTION_CLICK));
                    await(() -> {
                        final var active = automation.getRootInActiveWindow();
                        final var focus = active == null ? null : active.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                        return focus != null && optionsId.equals(focus.getViewIdResourceName());
                    }, "closing pre-Load Inspect restores Options focus");
                    for (final int[] sheet : new int[][]{
                            {R.id.i2p_connection_options, R.string.i2p_connection_options},
                            {R.id.i2p_connection_checks, R.string.i2p_connection_checks},
                            {R.id.i2p_connection_privacy, R.string.i2p_connection_privacy}}) {
                        BoundedActivityAction.onActivity(viewer, activity -> {
                            final View entry = activity.findViewById(sheet[0]);
                            entry.requestRectangleOnScreen(new Rect(0, 0, entry.getWidth(), entry.getHeight()), true);
                        });
                        if (sheet[0] == R.id.i2p_connection_privacy) {
                            final var warning = control(automation, appId(sheet[0]));
                            final var fullWarning = new java.util.concurrent.atomic.AtomicReference<String>();
                            BoundedActivityAction.onActivity(viewer, activity ->
                                    fullWarning.set(activity.getString(R.string.i2p_visit_privacy_limits)));
                            assertTrue(warning.getContentDescription().toString().contains(fullWarning.get()));
                            android.util.Log.i("P069TalkBack", "reading the standing I2P warning");
                            if (!warning.isAccessibilityFocused())
                                assertTrue(warning.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
                            automation.waitForIdle(700, 4000);
                            android.util.Log.i("P069TalkBack", "read the standing I2P warning");
                        }
                        roundTrip(automation, appId(sheet[0]), appId(R.id.i2p_connection_close),
                                app.getString(sheet[1]));
                    }
                }
            }
        });
    }

    @FunctionalInterface private interface TalkBackCheck {
        void run(UiAutomation automation) throws Exception;
    }

    private void withTalkBack(TalkBackCheck check) throws Exception {
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlP069TalkBack"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        final var manager = app.getSystemService(AccessibilityManager.class);
        final var component = new ComponentName("com.google.android.marvin.talkback",
                "com.google.android.marvin.talkback.TalkBackService");
        assertTrue(manager.getInstalledAccessibilityServiceList().stream()
                .anyMatch(info -> component.equals(ComponentName.unflattenFromString(info.getId()))));
        final var automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        final var resolver = app.getContentResolver();
        final String servicesKey = android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        final String enabledKey = android.provider.Settings.Secure.ACCESSIBILITY_ENABLED;
        final String services = android.provider.Settings.Secure.getString(resolver, servicesKey);
        final String enabled = android.provider.Settings.Secure.getString(resolver, enabledKey);
        final var observer = automation.getServiceInfo();
        final int originalFlags = observer.flags;
        final String notifications = android.Manifest.permission.POST_NOTIFICATIONS;
        final boolean needsNotificationPermission = app.getPackageManager().checkPermission(notifications, component.getPackageName())
                != android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean granted = false;
        automation.adoptShellPermissionIdentity(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try {
            if (needsNotificationPermission) {
                automation.grantRuntimePermission(component.getPackageName(), notifications);
                granted = true;
            }
            observer.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(observer);
            final String selected = services == null || services.isEmpty() ? component.flattenToString()
                    : services + ":" + component.flattenToString();
            assertTrue(android.provider.Settings.Secure.putString(resolver, servicesKey, selected));
            assertTrue(android.provider.Settings.Secure.putInt(resolver, enabledKey, 1));
            await(() -> manager.isTouchExplorationEnabled()
                    && manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
                    .stream().anyMatch(info -> component.equals(ComponentName.unflattenFromString(info.getId()))),
                    "Installed TalkBack is enabled");
            check.run(automation);
        } finally {
            try {
                android.provider.Settings.Secure.putString(resolver, servicesKey, services);
                android.provider.Settings.Secure.putString(resolver, enabledKey, enabled);
                if (granted) automation.revokeRuntimePermission(component.getPackageName(), notifications);
            } finally {
                observer.flags = originalFlags;
                automation.setServiceInfo(observer);
                automation.dropShellPermissionIdentity();
            }
        }
    }

    private void roundTrip(UiAutomation automation, String opener, String close, String title) throws Exception {
        final var button = control(automation, opener);
        if (!button.isAccessibilityFocused()) assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
        final var event = automation.executeAndWaitForEvent(
                () -> assertTrue(control(automation, opener).performAction(AccessibilityNodeInfo.ACTION_CLICK)),
                observed -> observed.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                        && app.getPackageName().equals(String.valueOf(observed.getPackageName()))
                        && observed.getText().stream().anyMatch(value -> value.toString().contains(title)), 8000);
        assertNotNull(event);
        android.util.Log.i("P069TalkBack", "opened " + title + " from " + opener);
        // Give the installed service a quiet window to announce the pane before closing it.
        automation.waitForIdle(700, 4000);
        assertTrue(control(automation, close).performAction(AccessibilityNodeInfo.ACTION_CLICK));
        await(() -> {
            final var root = automation.getRootInActiveWindow();
            final var focus = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            return focus != null && opener.equals(focus.getViewIdResourceName());
        }, "Accessibility focus returns to " + opener);
        android.util.Log.i("P069TalkBack", "restored " + opener);
    }

    private String appId(int id) { return app.getPackageName() + ":id/" + app.getResources().getResourceEntryName(id); }

    private static AccessibilityNodeInfo control(UiAutomation automation, String id) {
        final var found = new java.util.concurrent.atomic.AtomicReference<AccessibilityNodeInfo>();
        await(() -> {
            final var root = automation.getRootInActiveWindow();
            if (root == null) return false;
            for (final var node : root.findAccessibilityNodeInfosByViewId(id)) {
                if (node.isVisibleToUser() && node.isEnabled()) {
                    found.set(node);
                    return true;
                }
            }
            return false;
        }, "Reachable Android control " + id);
        return found.get();
    }

    private static void await(java.util.function.BooleanSupplier condition, String description) {
        final long deadline = SystemClock.uptimeMillis() + 8000;
        do {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        fail(description);
    }

    private void touchControl(String packageName, String name) {
        final String id = packageName + ":id/" + name;
        final var automation = instrumentation.getUiAutomation();
        final Rect bounds = new Rect();
        control(automation, id).getBoundsInScreen(bounds);
        assertFalse("Visible bounds for " + id, bounds.isEmpty());
        injectTap(automation, id, bounds);
    }

    private static void injectTap(UiAutomation automation, String id, Rect bounds) {
        final long downAt = SystemClock.uptimeMillis();
        for (final int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            final var event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action,
                    bounds.exactCenterX(), bounds.exactCenterY(), 0);
            try {
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                assertTrue("Physical input for " + id, automation.injectInputEvent(event, true));
            } finally { event.recycle(); }
        }
    }
}
