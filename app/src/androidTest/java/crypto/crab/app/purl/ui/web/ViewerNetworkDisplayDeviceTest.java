package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.StartChoiceChecks.visibleCopy;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CleanupPreview;
import crypto.crab.app.purl.P075Preview;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Controlled production-viewer presentation. The Tor backend and proxy application are fixtures;
 * an in-process HTTP interceptor records requests. This measures neither VPN traffic coverage,
 * native Tor readiness nor live DNS/WebRTC containment. Native captures are separately opt-in
 * on owned profiles that restore their capture policy and appearance.
 */
@RunWith(AndroidJUnit4.class)
public class ViewerNetworkDisplayDeviceTest {
    private static final String URL = "https://purl.invalid/network-display";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private String oldLanguage;
    private NativeFormProxyCoordinator previous, coordinator;
    private FakeBackend backend;
    private TorFixtureController tor;
    private Field directField;
    private OkHttpClient previousDirect;
    private final AtomicInteger requests = new AtomicInteger();
    private final ConcurrentLinkedQueue<String> requestReceipts = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<okhttp3.Request> observedRequests = new ConcurrentLinkedQueue<>();
    private volatile int responseCode = 200;
    private volatile boolean requestFails;
    private volatile PageGate pageGate;
    private static final String DEFAULT_PAGE = "<!doctype html><title>network-display</title>"
            + "<link rel='icon' href='data:,'><p>Owned response</p>";
    private volatile String responsePage = DEFAULT_PAGE;

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context); oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        final var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            final int sequence = requests.incrementAndGet();
            if (sequence <= 32) {
                final String receipt = sequence + " " + chain.request().method() + " " + chain.request().url().encodedPath();
                requestReceipts.add(receipt);
                observedRequests.add(chain.request());
                android.util.Log.i("P052OwnedRequest", receipt);
            }
            final PageGate gate = URL.equals(chain.request().url().toString()) ? pageGate : null;
            try {
                if (gate != null) {
                    gate.entered.countDown();
                    try {
                        if (!gate.release.await(15, TimeUnit.SECONDS)) throw new java.io.IOException("Owned page gate timed out");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt(); throw new java.io.IOException("Owned page gate interrupted", interrupted);
                    }
                }
                if (requestFails) throw new javax.net.ssl.SSLHandshakeException("Synthetic main TLS refusal");
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                        .code(responseCode).message(responseCode == 200 ? "OK" : "Synthetic failure")
                        .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                        .body(ResponseBody.create(MediaType.parse("text/html"),
                                responsePage))
                        .build();
            } finally { if (gate != null) gate.exited.countDown(); }
        }).build();
        directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        previousDirect = (OkHttpClient) directField.get(null); directField.set(null, client);
        final var endpoint = new InetSocketAddress("127.0.0.1", 19050);
        tor = new TorFixtureController(endpoint, value -> client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, value)).build());
        backend = new FakeBackend();
        onMain(() -> {
            previous = NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Replace only an idle process coordinator", NativeFormProxyCoordinator.Availability.IDLE, previous.availability());
            coordinator = new NativeFormProxyCoordinator(backend);
            NativeFormProxyCoordinator.setInstanceForTests(coordinator);
        });
    }

    @After public void after() throws Exception {
        try {
            releasePageGate();
            onMain(() -> { backend.stall = false; backend.release(); });
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            final var state = new AtomicReference<NativeFormProxyCoordinator.Availability>();
            final var checkedRetirement = new java.util.concurrent.atomic.AtomicBoolean();
            do {
                onMain(() -> {
                    state.set(coordinator.availability());
                    if (state.get() == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                            && checkedRetirement.compareAndSet(false, true)) coordinator.retryRetirement();
                });
                if (state.get() == NativeFormProxyCoordinator.Availability.IDLE) break;
                SystemClock.sleep(20);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals("Actual fixture worker/proxy retirement", NativeFormProxyCoordinator.Availability.IDLE, state.get());
        } finally {
            onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(previous));
            if (tor != null) tor.close();
            if (directField != null) directField.set(null, previousDirect);
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe); SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
        }
    }

    @Rule public final TestRule p075OwnedPreview = P075Preview.guard("capturesP075DebuggerConsoleShortcut");

    @Test @IsolatedTorProbe public void capturesP075DebuggerConsoleShortcut() throws Exception {
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        final boolean protectedScreen = SharedPreferencesUtils.isAppProtectScreenContent(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, "cs"));
            assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                final Appearance.Mode mode = skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK;
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin).mode(mode)));
                captureP075Shortcut(skin, false);
                awaitIdle();
                captureP075Shortcut(skin, true);
                awaitIdle();
            }
        } finally {
            try { assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> original)); }
            finally { assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, protectedScreen)); }
        }
    }

    private void captureP075Shortcut(Appearance.Skin skin, boolean withTor) throws Exception {
        final String prefix = skin.name().toLowerCase(java.util.Locale.ROOT) + (withTor ? "-tor" : "-direct");
        final int requestCount = requests.get();
        try (final var scenario = launch(withTor); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded))
                    && a.findViewById(R.id.advanced).isShown(), "Owned fixture page loaded");
            final var rendered = new CountDownLatch(1);
            final var renderer = new AtomicReference<WebView>();
            BoundedActivityAction.onActivity(scenario, a -> {
                P075Preview.assertAppearance(a, skin);
                if (withTor) assertEquals(statusLabel(a, R.string.viewer_tor_ready), text(a, R.id.viewer_route_summary));
                assertTrue(a.findViewById(R.id.advanced).getContentDescription().toString()
                        .startsWith(a.getString(R.string.debugger_heading)));
                final WebView web = a.findViewById(R.id.activity_web_view);
                renderer.set(web);
                web.postVisualStateCallback(1L, new WebView.VisualStateCallback() {
                    @Override public void onComplete(long id) { rendered.countDown(); }
                });
            });
            assertTrue("Owned page drew its document", rendered.await(10, TimeUnit.SECONDS));
            captureP075Window(scenario, prefix + "-page");
            BoundedActivityAction.onActivity(scenario, a -> assertP075Dock(a, skin));
            navigateP075DockWithKeyboard(scenario);
            assertEquals(requestCount + 1, requests.get());

            revealP075Target(scenario, R.id.advanced);
            tapP075Target(scenario, R.id.advanced);
            await(scenario, a -> a.findViewById(R.id.debugger_heading).isShown(), "Debugger opens in one tap");
            revealP075Target(scenario, R.id.debugger_console_shortcut);
            BoundedActivityAction.onActivity(scenario, a -> {
                final ViewGroup log = a.findViewById(R.id.debugger_log_bar);
                final TextView shortcut = a.findViewById(R.id.debugger_console_shortcut);
                assertTrue("Both actions fit in the same row", fullyVisible(a, log));
                assertEquals(log.getHeight(), shortcut.getHeight());
                assertEquals(a.getString(R.string.ux_viewer_console_view), shortcut.getText().toString());
                final TextView title = (TextView) log.getChildAt(0);
                final TextView count = log.findViewById(R.id.debugger_log_count);
                assertTextFits(title);
                assertTextFits(count);
                assertTextFits(shortcut);
                assertEquals("The Czech Log label fits on one line", 1, title.getLayout().getLineCount());
                assertEquals("The Czech Console label fits on one line", 1, shortcut.getLayout().getLineCount());
                final int logHeight = Math.max(textHeight(title), textHeight(count))
                        + log.getPaddingTop() + log.getPaddingBottom();
                final int minHeight = Math.round(60 * a.getResources().getDisplayMetrics().density);
                assertEquals("Pinned actions use their minimum or the taller label's height",
                        Math.max(minHeight, Math.max(logHeight, textHeight(shortcut))), log.getHeight());
                assertEquals(R.id.debugger_log_bar, shortcut.getAccessibilityTraversalAfter());
                assertEquals(android.widget.Button.class.getName(),
                        shortcut.createAccessibilityNodeInfo().getClassName().toString());
                assertFalse(((android.widget.CompoundButton) a.findViewById(R.id.enable_debug_switch)).isChecked());
            });
            captureP075Window(scenario, prefix + "-debugger");

            tapP075Target(scenario, R.id.debugger_console_shortcut);
            final var consoleWindow = new AtomicReference<View>();
            onView(withId(R.id.dialog_console_log)).inRoot(isDialog()).check((view, error) -> {
                assertNull(error);
                assertTrue("The real live console is shown without the chooser", view.isShown());
                assertTrue(((RecyclerView) view).getAdapter().getItemCount() > 0);
                assertTrue(view.getRootView().findViewById(R.id.console_copy).isEnabled());
                consoleWindow.set(view.getRootView());
            });
            P075Preview.capture("option-a-" + prefix + "-console", consoleWindow.get());
            final var instrumentation = InstrumentationRegistry.getInstrumentation();
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            await(scenario, a -> consoleWindow.get().hasWindowFocus() && !consoleWindow.get().isInTouchMode(),
                    "The real Console enters keyboard mode before Back");
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            await(scenario, a -> a.hasWindowFocus() && !a.findViewById(R.id.debugger_console_shortcut).isInTouchMode()
                            && a.findViewById(R.id.debugger_console_shortcut).isFocused(),
                    "Keyboard focus returns to the Console shortcut", R.id.debugger_console_shortcut);

            revealP075Target(scenario, R.id.debugger_log_bar);
            tapP075Target(scenario, R.id.debugger_log_bar);
            onView(withId(R.id.ux_viewer_workspace_picker)).inRoot(isDialog()).check((view, error) -> {
                assertNull(error);
                assertEquals(view.getContext().getString(R.string.ux_viewer_requests_view),
                        ((TextView) view).getText().toString());
            });
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            revealP075Target(scenario, R.id.debugger_heading);
            keyboardActivate(scenario, R.id.debugger_heading);
            await(scenario, a -> a.hasWindowFocus() && a.findViewById(R.id.advanced).isFocused()
                    && renderer.get() == a.findViewById(R.id.activity_web_view) && renderer.get().isShown(),
                    "Closing Debugger restores focus to its entry and the same page", R.id.advanced);
            captureP075Window(scenario, prefix + "-return");
            assertEquals("Debugger and its Console send no additional requests", requestCount + 1, requests.get());
            checkP075DockActions(scenario, requestCount + 1);
        }
    }

    private static int textHeight(TextView label) {
        return label.getLayout().getHeight() + label.getCompoundPaddingTop() + label.getCompoundPaddingBottom();
    }

    private void assertP075Dock(WebActivity activity, Appearance.Skin skin) {
        final int[] actions = {R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle};
        final int[] labels = {R.id.action_reload_label, R.id.add_address_label, R.id.advanced_label,
                R.id.viewer_network_details_toggle_label};
        final int[] names = {R.string.reload, R.string.design_save, R.string.debugger_heading, R.string.viewer_dock_details_name};
        final float density = activity.getResources().getDisplayMetrics().density;
        final boolean large = activity.getResources().getConfiguration().fontScale >= 1.5f;
        final boolean oneIconRow = large && skin == Appearance.Skin.CLEAR;
        final int columns = large && skin == Appearance.Skin.ZORRO ? 2 : 4;
        int targetWidth = 0;
        Rect previous = null;
        for (int i = 0; i < actions.length; i++) {
            final ViewGroup target = activity.findViewById(actions[i]);
            final Rect bounds = screenBounds(target);
            assertTrue("Fully visible dock action " + i, fullyVisible(activity, target));
            assertTrue("48dp action size " + i, bounds.width() >= 48 * density && bounds.height() >= 48 * density);
            if (i == 0) targetWidth = bounds.width();
            assertTrue("Equal-width lane " + i, Math.abs(targetWidth - bounds.width()) <= Math.ceil(density));
            if (previous != null) {
                if (i % columns == 0) {
                    assertTrue("Rows keep reading order", previous.bottom <= bounds.top);
                } else {
                    assertEquals("Icons start on one horizontal line", previous.top, bounds.top);
                    assertEquals("Touch lanes are contiguous", previous.right, bounds.left);
                }
            }
            final var node = target.createAccessibilityNodeInfo();
            assertTrue("Dock action is focusable and clickable", node.isFocusable() && node.isClickable());
            assertTrue(node.getContentDescription().toString().startsWith(activity.getString(names[i])));
            final TextView label = target.findViewById(labels[i]);
            assertEquals("Existing responsive label visibility", !oneIconRow, label.isShown());
            if (!oneIconRow) assertTextFits(label);
            final View icon = target.getChildAt(0);
            final Rect iconBounds = screenBounds(icon);
            assertTrue("The icon group stays inside its action", bounds.contains(iconBounds));
            assertEquals("The icon group stays centered in its lane", bounds.exactCenterX(), iconBounds.exactCenterX(), density);
            previous = bounds;
        }

        assertP075DetailLabel(activity);
        final TextView count = activity.findViewById(R.id.request_counter_value);
        final View debugger = activity.findViewById(R.id.advanced);
        final Rect badge = screenBounds(count);
        assertEquals("1", count.getText().toString());
        assertTextFits(count);
        assertTrue("The count stays inside the Debugger lane", screenBounds(debugger).contains(badge));
        assertEquals("The count is read through the Debugger control",
                View.IMPORTANT_FOR_ACCESSIBILITY_NO, count.getImportantForAccessibility());
    }

    private void assertP075DetailLabel(WebActivity activity) {
        final View details = activity.findViewById(R.id.viewer_network_details_toggle);
        assertEquals("Detail", text(activity, R.id.viewer_network_details_toggle_label));
        assertEquals("Detail sítě", details.createAccessibilityNodeInfo().getContentDescription().toString());
    }

    private void navigateP075DockWithKeyboard(ActivityScenario<WebActivity> scenario) {
        final var twoRows = new AtomicReference<Boolean>();
        BoundedActivityAction.onActivity(scenario, a -> twoRows.set(
                a.findViewById(R.id.action_reload).getParent() != a.findViewById(R.id.advanced).getParent()));
        focusWithKeyboard(scenario, R.id.action_reload);
        moveP075DockFocus(scenario, KeyEvent.KEYCODE_DPAD_RIGHT, R.id.add_address);
        if (twoRows.get()) {
            moveP075DockFocus(scenario, KeyEvent.KEYCODE_DPAD_DOWN, R.id.viewer_network_details_toggle);
            moveP075DockFocus(scenario, KeyEvent.KEYCODE_DPAD_LEFT, R.id.advanced);
        } else {
            moveP075DockFocus(scenario, KeyEvent.KEYCODE_DPAD_RIGHT, R.id.advanced);
            moveP075DockFocus(scenario, KeyEvent.KEYCODE_DPAD_RIGHT, R.id.viewer_network_details_toggle);
        }
    }

    private void moveP075DockFocus(ActivityScenario<WebActivity> scenario, int key, int target) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key);
        await(scenario, a -> a.hasWindowFocus() && a.findViewById(target).isFocused(),
                "A hardware direction key moves to the adjacent dock action", target);
    }

    private void checkP075DockActions(ActivityScenario<WebActivity> scenario, int beforeReload) {
        revealP075Target(scenario, R.id.add_address);
        tapP075Target(scenario, R.id.add_address);
        onView(withId(R.id.save_sheet_title)).inRoot(isDialog()).check((view, error) -> {
            assertNull(error);
            assertTrue("Existing Save opens from its lane", view.isShown());
        });
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);

        revealP075Target(scenario, R.id.viewer_network_details_toggle);
        tapP075Target(scenario, R.id.viewer_network_details_toggle);
        await(scenario, a -> a.findViewById(R.id.viewer_network_details).isShown(), "Details opens from its lane");
        BoundedActivityAction.onActivity(scenario, a -> {
            assertEquals("Podrobnosti sítě", text(a, R.id.viewer_details_title));
            assertEquals("Skrýt", text(a, R.id.viewer_network_details_toggle_label));
        });
        click(scenario, R.id.viewer_details_close);
        await(scenario, a -> !a.findViewById(R.id.viewer_network_details).isShown(), "Details closes");
        BoundedActivityAction.onActivity(scenario, this::assertP075DetailLabel);
        assertEquals("Save and Details send no request", beforeReload, requests.get());

        revealP075Target(scenario, R.id.action_reload);
        tapP075Target(scenario, R.id.action_reload);
        await(scenario, a -> requests.get() == beforeReload + 1
                && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                "Reload in its lane sends the existing explicit request");
    }

    private void captureP075Window(ActivityScenario<WebActivity> scenario, String name) {
        final var window = new AtomicReference<View>();
        await(scenario, a -> {
            if (!a.hasWindowFocus() || a.findViewById(R.id.main).isLayoutRequested()) return false;
            window.set(a.getWindow().getDecorView());
            return true;
        }, "Focused capture window " + name);
        P075Preview.capture("option-a-" + name, window.get());
    }

    private void revealP075Target(ActivityScenario<WebActivity> scenario, int id) {
        await(scenario, a -> {
            final View control = a.findViewById(id);
            if (!a.hasWindowFocus() || !control.isShown() || !control.isEnabled() || !control.isLaidOut()) return false;
            control.requestRectangleOnScreen(new Rect(0, 0, control.getWidth(), control.getHeight()), true);
            return fullyVisible(a, control);
        }, "Reachable preview control", id);
    }

    private void tapP075Target(ActivityScenario<WebActivity> scenario, int id) {
        final var bounds = new AtomicReference<Rect>();
        BoundedActivityAction.onActivity(scenario, a -> {
            final View target = a.findViewById(id);
            final float density = target.getResources().getDisplayMetrics().density;
            assertTrue("48dp target width and height", target.getWidth() >= 48 * density && target.getHeight() >= 48 * density);
            bounds.set(screenBounds(target));
        });
        P075Preview.tap(bounds.get());
    }

    @Test public void backDuringProviderStartupLeavesOnlyAFreshDirectVisitEligibleToLoad() {
        final var release = holdProviderStartup(true);
        final var first = new AtomicReference<WebActivity>();
        try {
            try (final var scenario = launchExplicitDirect()) {
                await(scenario, a -> release.get() != null && a.hasWindowFocus(), "Focused viewer shell while provider is pending");
                BoundedActivityAction.onActivity(scenario, a -> {
                    first.set(a);
                    assertFalse(a.hasRendererForTests());
                    assertTrue(a.findViewById(R.id.back_arrow).isShown());
                    a.getOnBackPressedDispatcher().onBackPressed();
                    assertTrue(a.isFinishing());
                });
            }
            assertEquals(0, requests.get());
            try (final var scenario = launchExplicitDirect(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario, a -> assertFalse(a.hasRendererForTests()));
                onMain(release.get());
                await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                        "Fresh Direct visit loaded through its own lease");
                onMain(() -> {
                    assertTrue(first.get().isDestroyed());
                    assertEquals(0L, first.get().rendererGenerationForTests());
                });
                assertTlsRequestIdentities();
            }
        } finally {
            onMain(() -> WebActivity.providerStartupForTests = null);
        }
    }

    @Test public void recreationDuringProviderStartupRequiresAFreshExplicitLoad() {
        final var release = holdProviderStartup(true);
        try (final var scenario = launchExplicitDirect(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> release.get() != null, "Provider startup held before recreation");
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, a -> assertFalse(a.hasRendererForTests()));
            onMain(release.get());
            await(scenario, a -> a.hasRendererForTests() && a.findViewById(R.id.tor_load_page).isEnabled(),
                    "Recreated viewer prepares an empty route and offers Load");
            assertEquals(0, requests.get());
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                    "Explicit Load reaches the recreated renderer");
            assertTlsRequestIdentities();
        } finally {
            onMain(() -> WebActivity.providerStartupForTests = null);
        }
    }

    @Test public void failedProviderKeepsDirectTorAndArchiveClosedUntilProcessRestart() throws Exception {
        final boolean capture = "1".equals(InstrumentationRegistry.getArguments().getString("purlViewerProviderFailureCapture"));
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        final boolean protectedScreen = SharedPreferencesUtils.isAppProtectScreenContent(context);
        if (capture) assertFalse(SharedPreferencesUtils.didScreenCaptureLoadFail(context));
        try {
            if (capture) {
                assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
                for (final var skin : Appearance.Skin.values()) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                            .mode(skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK)));
                    checkFailedProvider(true);
                }
            } else checkFailedProvider(false);
        } finally {
            if (capture) {
                try { assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> original)); }
                finally { assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, protectedScreen)); }
            }
        }
    }

    @Test public void nymShowsViewerPreparationAndKeepsCloseReachable() throws Exception {
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        final boolean protectedScreen = SharedPreferencesUtils.isAppProtectScreenContent(context);
        try {
            if (CleanupPreview.enabled()) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                        .mode(skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK)));
                checkNymProviderPreparation(skin);
            }
        } finally {
            try { assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> original)); }
            finally {
                if (CleanupPreview.enabled())
                    assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, protectedScreen));
            }
        }
    }

    private void checkNymProviderPreparation(Appearance.Skin skin) {
        final var fail = holdProviderStartup(false);
        final var intent = crypto.crab.app.purl.utils.RequestUtils.nymViewerIntent(context, "https://example.org/");
        try (final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(intent);
                final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> fail.get() != null && a.hasWindowFocus(), "Nym viewer shell while WebView opens");
            final var scene = new AtomicReference<View>();
            BoundedActivityAction.onActivity(scenario, a -> {
                final TextView route = a.findViewById(R.id.viewer_route_summary);
                final View start = a.findViewById(R.id.nym_visit_start);
                final View close = a.findViewById(R.id.back_arrow);
                assertFalse(a.hasRendererForTests());
                assertEquals(a.getString(R.string.nym_preparing_viewer), route.getText().toString());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, route.getAccessibilityLiveRegion());
                assertNull(route.getContentDescription());
                assertTrue(route.isShown());
                assertTrue(start.isShown());
                assertFalse(start.isEnabled());
                assertFalse(a.findViewById(R.id.nym_visit_load).isShown());
                assertFalse(a.findViewById(R.id.viewer_cancel_loading).isShown());
                assertFalse(a.findViewById(R.id.native_forms_notice).isShown());
                assertFalse(a.findViewById(R.id.tor_javascript_panel).isShown());
                assertTrue(fullyVisible(a, close) && close.isEnabled());
                scene.set(a.getWindow().getDecorView());
            });
            CleanupPreview.capture(context, skin == Appearance.Skin.CLEAR
                    ? "clear-light-nym-preparing-viewer" : "zorro-dark-nym-preparing-viewer", scene.get());
            BoundedActivityAction.onActivity(scenario, a -> {
                final TextView route = a.findViewById(R.id.viewer_route_summary);
                final View next = a.findViewById(R.id.viewer_strip_scroll_right);
                assertTrue(fullyVisible(a, route));
                if (next.isShown()) {
                    final var statusBounds = new Rect();
                    final var chevronBounds = new Rect();
                    assertTrue(route.getGlobalVisibleRect(statusBounds));
                    assertTrue(next.getGlobalVisibleRect(chevronBounds));
                    assertFalse(Rect.intersects(statusBounds, chevronBounds));
                }
                checkNymRouteAnnouncements(a);
            });
            onMain(fail.get());
            BoundedActivityAction.onActivity(scenario, a -> {
                assertNymBlockedAnnouncement(a);
                assertFalse(a.findViewById(R.id.nym_visit_start).isEnabled());
                assertFalse(a.hasRendererForTests());
            });
            assertEquals(0, requests.get());
        } finally {
            onMain(() -> WebActivity.providerStartupForTests = null);
        }
    }

    private static void checkNymRouteAnnouncements(WebActivity activity) {
        // Drive the real themed strip with route observations, independently of live network readiness.
        final var strip = NymViewerStatusStrip.find(activity.findViewById(R.id.main));
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.NOT_STARTED,
                R.string.nym_not_started, R.string.nym_viewer_route_off);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.CONNECTING,
                R.string.nym_starting, R.string.nym_starting);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.PREPARING,
                R.string.nym_preparing, R.string.nym_preparing);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.READY,
                R.string.nym_ready, R.string.nym_route_name);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.RETIRING,
                R.string.nym_stopping, R.string.nym_stopping);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.OFF,
                R.string.nym_stopped, R.string.nym_viewer_route_off);
        strip.showRoute(activity.getString(R.string.viewer_provider_start_failed), ViewerNetworkDisplay.Stage.BLOCKED);
        assertNymBlockedAnnouncement(activity);
        assertNymRouteAnnouncement(activity, strip, ViewerNetworkDisplay.Stage.PREPARING,
                R.string.nym_preparing_viewer, R.string.nym_preparing_viewer);
    }

    private static void assertNymRouteAnnouncement(WebActivity activity, NymViewerStatusStrip strip,
                                                   ViewerNetworkDisplay.Stage stage, int detail, int label) {
        final String expected = activity.getString(detail);
        strip.showRoute(expected, stage);
        final TextView route = activity.findViewById(R.id.viewer_route_summary);
        assertTrue(stage.name(), route.isShown());
        assertEquals(stage.name(), View.ACCESSIBILITY_LIVE_REGION_POLITE, route.getAccessibilityLiveRegion());
        assertFalse(stage.name(), activity.findViewById(R.id.viewer_route_reason).isShown());
        final var node = route.createAccessibilityNodeInfo();
        assertEquals(stage.name(), activity.getString(label), node.getText().toString());
        final var description = node.getContentDescription();
        assertEquals(stage.name(), expected, description == null ? node.getText().toString() : description.toString());
        if (stage == ViewerNetworkDisplay.Stage.PREPARING || stage == ViewerNetworkDisplay.Stage.CONNECTING)
            assertNull(stage.name(), description);
    }

    private static void assertNymBlockedAnnouncement(WebActivity activity) {
        final TextView route = activity.findViewById(R.id.viewer_route_summary);
        final TextView reason = activity.findViewById(R.id.viewer_route_reason);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, route.getAccessibilityLiveRegion());
        assertTrue(reason.isShown());
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, reason.getAccessibilityLiveRegion());
        final var node = reason.createAccessibilityNodeInfo();
        assertEquals(activity.getString(R.string.viewer_provider_start_failed), node.getText().toString());
        assertNull(node.getContentDescription());
    }

    @Test public void offlineArchiveRestartTitleFitsAllAppLanguages() throws Exception {
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        final String originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                        .mode(skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK)));
                for (String language : new String[]{"en", "cs", "es", "ru"}) {
                    assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                    final var fail = holdProviderStartup(false);
                    try (final var archive = ActivityScenario.launch(WebActivity.class);
                            final var cleanup = BoundedActivityAction.finishBeforeClose(archive)) {
                        await(archive, a -> fail.get() != null, "Offline archive shell starts provider");
                        onMain(fail.get());
                        await(archive, a -> {
                            final TextView message = a.findViewById(R.id.tor_connection_message);
                            final View close = a.findViewById(R.id.viewer_close);
                            return a.hasWindowFocus() && a.viewerProviderFailed() && message.isShown()
                                    && message.getLayout() != null && fullyVisible(a, close)
                                    && a.getString(R.string.viewer_provider_start_failed).contentEquals(message.getText())
                                    && !a.findViewById(R.id.main).isLayoutRequested();
                        }, skin + " " + language + " archive refusal is laid out", R.id.tor_connection_message);
                        BoundedActivityAction.onActivity(archive, this::assertArchiveRestartTitle);
                    } finally {
                        onMain(() -> WebActivity.providerStartupForTests = null);
                    }
                }
            }
        } finally {
            try { assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> original)); }
            finally { assertTrue(SharedPreferencesUtils.setAppLanguage(context, originalLanguage)); }
        }
    }

    private void assertArchiveRestartTitle(WebActivity activity) {
        final TextView title = activity.findViewById(R.id.viewer_host_title);
        final int label = AppearanceActivity.isZorro(activity) ? R.string.archive_import_title_short : R.string.archive_import_title;
        assertEquals(activity.getString(label), title.getText().toString());
        assertTrue("Archive restart title fits: " + viewportDiagnostic(activity, title), fullyVisible(activity, title));
        assertTextFits(title);
        final var layout = title.getLayout();
        assertEquals(title.length(), layout.getLineEnd(layout.getLineCount() - 1));
        assertTrue("Close is visible below the full title", fullyVisible(activity, activity.findViewById(R.id.viewer_close)));
        final TextView notice = activity.findViewById(R.id.tor_connection_message);
        assertTextFits(notice);
        final var noticeLayout = notice.getLayout();
        final int lastLine = noticeLayout.getLineCount() - 1;
        assertEquals(notice.length(), noticeLayout.getLineEnd(lastLine));

        // Long translations can use the existing notice scroller without moving the fixed Close action.
        for (int line : new int[]{0, lastLine}) {
            final int contentTop = notice.getTotalPaddingTop();
            final var lineBounds = new Rect(0, contentTop + noticeLayout.getLineTop(line),
                    notice.getWidth(), contentTop + noticeLayout.getLineBottom(line));
            notice.requestRectangleOnScreen(new Rect(lineBounds), true);
            final var visible = new Rect();
            assertTrue("Restart instruction line " + line + " is reachable: " + viewportDiagnostic(activity, notice),
                    notice.getLocalVisibleRect(visible) && visible.contains(lineBounds));
            assertTrue("Close stays visible while reading the instruction",
                    fullyVisible(activity, activity.findViewById(R.id.viewer_close)));
        }
    }

    private void checkFailedProvider(boolean capture) throws Exception {
        final var failStartup = holdProviderStartup(false);
        try {
            try (final var direct = launchExplicitDirect(); final var cleanup = BoundedActivityAction.finishBeforeClose(direct)) {
                await(direct, a -> failStartup.get() != null, "Direct shell started a single provider attempt");
                onMain(failStartup.get());
                checkProviderRefusal(direct, "direct", capture);
            }
            try (final var tor = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(tor)) {
                checkProviderRefusal(tor, "tor", capture);
            }
            try (final var archive = ActivityScenario.launch(WebActivity.class);
                    final var cleanup = BoundedActivityAction.finishBeforeClose(archive)) {
                checkProviderRefusal(archive, "archive", capture);
            }
            assertEquals(0, requests.get());
        } finally {
            onMain(() -> WebActivity.providerStartupForTests = null);
        }
    }

    private void captureProviderRefusal(ActivityScenario<WebActivity> scenario, String mode) throws Exception {
        final var scene = new AtomicReference<View>();
        BoundedActivityAction.onActivity(scenario, a -> scene.set(a.getWindow().getDecorView()));
        final int font = Math.round(scene.get().getResources().getConfiguration().fontScale * 100);
        final Appearance appearance = SharedPreferencesUtils.getAppearance(context);
        final String skin = appearance.skin() == Appearance.Skin.CLEAR ? "clear-light" : "zorro-dark";
        final var bitmap = CleanupPreview.takeSettledScreenshot(scene.get());
        try {
            CleanupPreview.streamScreenshot(bitmap, "webview-provider-failure", skin + "-" + mode + "-font" + font + ".png");
        } finally {
            bitmap.recycle();
        }
    }

    private void checkProviderRefusal(ActivityScenario<WebActivity> scenario, String mode, boolean capture)
            throws Exception {
        await(scenario, a -> {
            final TextView message = a.findViewById(R.id.tor_connection_message);
            final View close = a.findViewById(R.id.viewer_close);
            return a.hasWindowFocus() && message.isShown() && message.getLayout() != null
                    && close.isShown() && close.getWidth() > 0 && close.getHeight() > 0
                    && a.getString(R.string.viewer_provider_start_failed).contentEquals(message.getText());
        }, mode + " provider failure screen has focus and measured controls", R.id.tor_connection_message);
        if (capture) captureProviderRefusal(scenario, mode);
        final var activity = new AtomicReference<WebActivity>();
        final int[] unavailable = {R.id.tor_retry, R.id.tor_load_page, R.id.tor_javascript_choice,
                R.id.open_archive, R.id.archive_panel, R.id.action_reload, R.id.add_address, R.id.advanced,
                R.id.viewer_network_panel, R.id.viewer_network_details_toggle, R.id.viewer_url_chevron,
                R.id.native_forms_notice, R.id.request_body_inspection_notice, R.id.archive_import_again,
                R.id.archive_display_snapshot};
        BoundedActivityAction.onActivity(scenario, a -> {
            activity.set(a);
            assertFalse(a.hasRendererForTests());
            final View root = a.findViewById(R.id.main);
            final TextView notice = a.findViewById(R.id.tor_connection_message);
            final View close = a.findViewById(R.id.viewer_close);
            assertTrue(mode + " failure instruction fits in the initial viewport; "
                    + viewportDiagnostic(a, notice), fullyVisible(a, notice));
            assertTrue(mode + " Close fits in the initial viewport; "
                    + viewportDiagnostic(a, close), fullyVisible(a, close));
            assertEquals(1, countVisibleText(root, a.getString(R.string.viewer_provider_start_failed)));
            assertEquals(1, countVisibleText(root, a.getString(R.string.viewer_close)));
            assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, notice.getAccessibilityLiveRegion());
            assertTextFits(notice);
            assertEquals("The layout includes the entire recovery instruction", notice.length(),
                    notice.getLayout().getLineEnd(notice.getLayout().getLineCount() - 1));
            assertTextFits((TextView) close);
            final int target = Math.round(48 * a.getResources().getDisplayMetrics().density);
            assertTrue(mode + " Close preserves a 48dp target; " + viewportDiagnostic(a, close),
                    close.getWidth() >= target && close.getHeight() >= target);
            assertTrue(mode + " Close is enabled and clickable", close.isEnabled() && close.isClickable());
            assertTrue(mode + " Close is keyboard focusable", close.isFocusable());
            for (int id : unavailable) {
                assertFalse(a.getResources().getResourceEntryName(id), a.findViewById(id).isShown());
            }
            assertFalse(a.findViewById(R.id.open_archive).isEnabled());
            assertFalse("Terminal provider refusal disables the painted chooser",
                    a.findViewById(R.id.archive_choose_visual).isEnabled());
            assertTrue(a.findViewById(R.id.back_arrow).isShown());
            if (mode.equals("archive")) assertArchiveRestartTitle(a);
            if (!mode.equals("archive")) {
                final View strip = a.findViewById(R.id.private_viewer_status_strip);
                assertEquals(mode + " status strip reserves no header space",
                        View.GONE, ((View) strip.getParent()).getVisibility());
                assertFalse(a.findViewById(R.id.viewer_strip_scroll_left).isShown());
                assertFalse(a.findViewById(R.id.viewer_strip_scroll_right).isShown());
            }
        });

        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var touchMode = new AtomicReference<Boolean>();
        BoundedActivityAction.onActivity(scenario, a -> touchMode.set(a.findViewById(R.id.main).isInTouchMode()));
        try {
            // Traverse from the screen's initial focus with actual keystrokes, without requesting
            // focus on Close or making it take focus in touch mode.
            final var reached = new AtomicReference<Boolean>(false);
            for (int press = 0; press < 5 && !reached.get(); press++) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                BoundedActivityAction.onActivity(scenario, a -> {
                    final View close = a.findViewById(R.id.viewer_close);
                    reached.set(!close.isInTouchMode() && close.isFocused());
                });
            }
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue(mode + " TAB traverses to Close; " + controlDiagnostic(a, R.id.viewer_close), reached.get());
                final var focusable = a.findViewById(R.id.main).getFocusables(View.FOCUS_FORWARD);
                assertTrue(focusable.contains(a.findViewById(R.id.viewer_close)));
                for (int id : unavailable) {
                    assertFalse(a.getResources().getResourceEntryName(id), focusable.contains(a.findViewById(id)));
                }
            });
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            onMain(() -> assertTrue(mode + " keyboard Close finishes the viewer",
                    activity.get().isFinishing() || activity.get().isDestroyed()));
        } finally {
            instrumentation.setInTouchMode(touchMode.get());
        }
    }

    private static int countVisibleText(View view, String text) {
        if (!view.isShown()) return 0;
        if (view instanceof TextView label) return text.contentEquals(label.getText()) ? 1 : 0;
        int count = 0;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) count += countVisibleText(group.getChildAt(i), text);
        }
        return count;
    }

    private AtomicReference<Runnable> holdProviderStartup(boolean succeeds) {
        final var release = new AtomicReference<Runnable>();
        onMain(() -> WebActivity.providerStartupForTests = new ViewerProviderStartup((context, ready, failed) -> {
            assertNull("Only one provider startup attempt per process owner", release.getAndSet(succeeds ? ready : failed));
        }));
        return release;
    }

    private ActivityScenario<WebActivity> launchExplicitDirect() {
        return ActivityScenario.launch(crypto.crab.app.purl.utils.RequestUtils.viewerIntent(context, URL, false));
    }

    @Test public void directHasChecksWithoutRoutineStagesAndCancelCannotReplay() throws Exception {
        backend.stall = true;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null, "Delayed native admission");
            assertDirectStatus(scenario, R.id.viewer_strip_dns, R.string.viewer_dns_not_tested);
            assertDirectStatus(scenario, R.id.viewer_strip_webrtc, R.string.viewer_webrtc_not_tested);
            revealDirectStatus(scenario, R.id.private_viewer_route_status);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(statusLabel(a, R.string.viewer_route_direct), text(a, R.id.private_viewer_route_status));
                assertFalse(a.findViewById(R.id.tor_connection_message).isShown());
                assertTrue(a.findViewById(R.id.private_viewer_route_status).isClickable());
                assertTrue(a.findViewById(R.id.viewer_cancel_loading).performClick());
            });
            onMain(backend::release);
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled(), "Admitted empty Direct viewer");
            assertEquals("Cancel and delayed grant do not send GET", 0, requests.get());
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Explicit Direct load");
            click(scenario, R.id.viewer_network_details_toggle);
            await(scenario, a -> a.findViewById(R.id.viewer_details_request_inspection).isShown(),
                    "Request inspection is reachable in Network details");
            click(scenario, R.id.viewer_details_request_inspection);
            BoundedActivityAction.onActivity(scenario, a -> {
                final var disclosures = (ViewGroup) a.findViewById(R.id.viewer_network_details);
                final var text = a.findViewById(R.id.request_body_inspection_notice);
                assertFalse("The original inline notice is outside the loaded page", text.isShown());
                final var copy = new java.util.ArrayList<View>();
                disclosures.findViewsWithText(copy, ((TextView)text).getText(), View.FIND_VIEWS_WITH_TEXT);
                assertTrue("The full original inspection notice is visible in Details",
                        copy.stream().anyMatch(v -> v instanceof TextView row && row.isShown()
                                && row.getText().toString().contentEquals(((TextView)text).getText())));
            });
            click(scenario, R.id.viewer_details_close);
            revealDirectStatus(scenario, R.id.private_viewer_scripts_status);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertFalse(a.findViewById(R.id.debugger_heading).isShown());
                assertFalse(a.findViewById(R.id.native_forms_notice).isShown());
                assertTrue(a.findViewById(R.id.private_viewer_scripts_status).performClick());
            });
            final var title = new AtomicReference<String>();
            BoundedActivityAction.onActivity(scenario, a -> title.set(a.getString(R.string.debugger_page_controls)));
            final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            final long deadline = SystemClock.elapsedRealtime() + 5000;
            boolean found = false;
            do {
                final var window = automation.getRootInActiveWindow();
                found = window != null && !window.findAccessibilityNodeInfosByText(title.get()).isEmpty();
                if (!found) SystemClock.sleep(25);
            } while (!found && SystemClock.elapsedRealtime() < deadline);
            assertTrue("First loaded Direct page opens Page controls before Inspect", found);
            assertEquals(1, requests.get());
        }
    }

    @Test public void directRefreshSendsOneGetAndKeepsShortAndHorizontalDrags() throws Exception {
        responsePage = "<!doctype html><meta name='viewport' content='width=device-width, initial-scale=1'>"
                + "<link rel='icon' href='data:,'><div style='height:200vh'>Owned response</div>";
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitLoaded(scenario);
            final var page = pageBounds(scenario);
            final float density = context.getResources().getDisplayMetrics().density;
            final float startX = page.exactCenterX(), startY = page.top + 16 * density;
            drag(startX, startY, 0, 25 * density);
            drag(startX, startY, 100 * density, 15 * density);
            SystemClock.sleep(350);
            assertEquals("Short and sideways drags leave the GET alone", 1, requests.get());

            drag(startX, startY, 0, 108 * density);
            await(scenario, a -> requests.get() == 2, "A deliberate page pull uses Reload exactly once");
            awaitLoaded(scenario);
            SystemClock.sleep(350);
            assertEquals(java.util.List.of("1 GET /network-display", "2 GET /network-display"),
                    new java.util.ArrayList<>(requestReceipts));
        }
    }

    @Test public void directRefreshDoesNotTakeTouchFromAnInnerScroller() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        responsePage = "<!doctype html><meta name='viewport' content='width=device-width, initial-scale=1'>"
                + "<link rel='icon' href='data:,'><div id='inner' style='height:48vh;overflow-y:scroll'>"
                + "<div style='height:180vh'>Inner scroll content</div></div><div style='height:130vh'>Root</div>";
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitLoaded(scenario);
            final var page = pageBounds(scenario);
            final float density = context.getResources().getDisplayMetrics().density;
            js(scenario, "document.getElementById('inner').scrollTop=240");
            final double before = Double.parseDouble(js(scenario, "document.getElementById('inner').scrollTop"));
            assertTrue(before >= 180);
            drag(page.exactCenterX(), page.top + 28 * density, 0, 108 * density);
            SystemClock.sleep(350);
            assertTrue("The browser consumed the drag inside the element",
                    Double.parseDouble(js(scenario, "document.getElementById('inner').scrollTop")) < before);
            assertEquals("0", js(scenario, "window.scrollY"));
            assertEquals("Inner scrolling leaves the GET alone", 1, requests.get());
        }
    }

    private void awaitLoaded(ActivityScenario<WebActivity> scenario) {
        await(scenario, a -> a.findViewById(R.id.activity_web_view) instanceof WebView web && web.isShown()
                && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Loaded Direct fixture");
    }

    private Rect pageBounds(ActivityScenario<WebActivity> scenario) {
        final var result = new Rect();
        BoundedActivityAction.onActivity(scenario, a -> {
            final View view = a.findViewById(R.id.activity_web_view);
            assertTrue(view instanceof ViewerWebView);
            assertTrue(view.isShown());
            result.set(screenBounds(view));
            assertTrue("Fixture touch stays inside the page", result.height() > 135 * view.getResources().getDisplayMetrics().density);
        });
        return result;
    }

    private static String js(ActivityScenario<WebActivity> scenario, String script) throws InterruptedException {
        final var result = new AtomicReference<String>();
        final var done = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, a -> a.<WebView>findViewById(R.id.activity_web_view)
                .evaluateJavascript(script, value -> { result.set(value); done.countDown(); }));
        assertTrue("Browser evaluated the fixture observation", done.await(5, TimeUnit.SECONDS));
        return result.get();
    }

    private static void drag(float x, float y, float dx, float dy) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final long down = SystemClock.uptimeMillis();
        final var props = new MotionEvent.PointerProperties[]{new MotionEvent.PointerProperties()};
        props[0].id = 0;
        props[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        final var coords = new MotionEvent.PointerCoords[]{new MotionEvent.PointerCoords()};
        coords[0].pressure = 1f;
        coords[0].size = 1f;
        for (int step = 0; step <= 16; step++) {
            final int action = step == 0 ? MotionEvent.ACTION_DOWN
                    : step == 16 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            final float fraction = step / 16f;
            coords[0].x = x + dx * fraction;
            coords[0].y = y + dy * fraction;
            final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1, props, coords,
                    0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            try { instrumentation.sendPointerSync(event); }
            finally { event.recycle(); }
            if (step < 16) SystemClock.sleep(22);
        }
    }

    @Test public void rejectedOldMarkerAndOvertakenRefusalCannotFailNewSameAddressPage() throws Exception {
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Initial owned page");
            final var registry = new AtomicReference<RedirectHandoffRegistry<Object>>();
            final var old = new AtomicReference<RedirectHandoffRegistry.Ticket>();
            BoundedActivityAction.onActivity(scenario, a -> {
                @SuppressWarnings("unchecked") final var actual = (RedirectHandoffRegistry<Object>) field(a, "redirectHandoffs");
                registry.set(actual); old.set(actual.authorizeFetch(URL, SystemClock.uptimeMillis()));
                assertNotNull(old.get());
            });
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> requests.get() == 2 && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "New same-address page after old ticket invalidation");
            final var ownedWeb = new AtomicReference<WebView>();
            final var callback = new AtomicReference<android.webkit.WebViewClient>();
            BoundedActivityAction.onActivity(scenario, a -> {
                ownedWeb.set(a.findViewById(R.id.activity_web_view)); callback.set(ownedWeb.get().getWebViewClient());
            });
            final var marked = refusalRequest(java.util.Map.of(RedirectHandoffRegistry.HEADER, old.get().nonce));
            final var rejected = callback.get().shouldInterceptRequest(ownedWeb.get(), marked);
            assertNotNull("Stale marked carrier still refuses", rejected); assertEquals(502, rejected.getStatusCode());
            if (rejected.getData() != null) rejected.getData().close();
            assertUnchangedLoadedPage(scenario, 2);

            // Capture an actual unmarked REJECT decision before the next explicit Load.
            final var overtaken = registry.get().claim(java.util.Map.of(), URL, true, "GET", SystemClock.uptimeMillis());
            assertEquals(RedirectHandoffRegistry.Outcome.REJECT, overtaken.outcome);
            assertTrue(registry.get().isCurrent(overtaken));
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> requests.get() == 3 && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Third explicit same-address page");
            assertFalse("Load invalidates the captured refusal decision", registry.get().isCurrent(overtaken));
            final var activity = new AtomicReference<WebActivity>(); final var renderer = new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, a -> { activity.set(a); renderer.set(field(a, "renderer")); });
            final var request = new AppRequestMatcher().createWebViewRequest(refusalRequest(java.util.Map.of()));
            final var record = WebActivity.class.getDeclaredMethod("recordReservedRedirectRefusal", renderer.get().getClass(),
                    com.acsbendi.requestinspectorwebview.WebViewRequest.class, RedirectHandoffRegistry.Decision.class);
            record.setAccessible(true); record.invoke(activity.get(), renderer.get(), request, overtaken);
            // Only this app-owned recording path is tested: no credential-less HTTP-error
            // callback is invented or claimed to carry the stale marker's identity.
            BoundedActivityAction.onActivity(scenario, a -> {
                ownedWeb.get().getWebViewClient().onPageFinished(ownedWeb.get(), URL);
                assertTrue(a.findViewById(R.id.viewer_network_details_toggle).performClick());
            });
            assertUnchangedLoadedPage(scenario, 3);
        }
    }

    private void assertUnchangedLoadedPage(ActivityScenario<WebActivity> scenario, int count) {
        final long deadline = SystemClock.elapsedRealtime() + 500;
        do {
            BoundedActivityAction.onActivity(scenario, a -> {
                final var page = (ViewerPageState) field(a, "displayedPage");
                assertEquals(ViewerPageState.Outcome.LOADED, page.outcome());
                assertEquals(0, page.failureMessage()); assertEquals(0, page.httpStatus());
                assertEquals(statusLabel(a, R.string.viewer_page_loaded), text(a, R.id.viewer_page_summary));
            });
            assertEquals("Old marker/overtaken decision sends no extra request: " + requestReceipts, count, requests.get());
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
    }
    private android.webkit.WebResourceRequest refusalRequest(java.util.Map<String, String> headers) {
        return ownedResource(URL, true, headers);
    }

    private static android.webkit.WebResourceRequest ownedResource(
            String url, boolean main, java.util.Map<String, String> headers) {
        return new android.webkit.WebResourceRequest() {
            @Override public android.net.Uri getUrl() { return android.net.Uri.parse(url); }
            @Override public boolean isForMainFrame() { return main; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return "GET"; }
            @Override public java.util.Map<String, String> getRequestHeaders() { return headers; }
        };
    }

    @Test public void successfulDocumentAndFailedFaviconHaveSeparateAdapterOutcomes() throws Exception {
        assertAdapterOutcomes(200, 408, ViewerPageState.Outcome.LOADED);
    }

    @Test public void failedDocumentAndSuccessfulFaviconHaveSeparateAdapterOutcomes() throws Exception {
        assertAdapterOutcomes(408, 200, ViewerPageState.Outcome.FAILED);
    }

    private void assertAdapterOutcomes(int documentStatus, int faviconStatus, ViewerPageState.Outcome expected) throws Exception {
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                    "Bootstrap document through the current Direct renderer");
            final var probe = new AtomicReference<ViewerAdapterProbe>();
            final var view = new AtomicReference<WebView>();
            final var callback = new AtomicReference<android.webkit.WebViewClient>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                view.set(activity.findViewById(R.id.activity_web_view));
                callback.set(view.get().getWebViewClient());
                probe.set(ViewerAdapterProbe.install(activity));
            });
            try {
                // Exercise the real adapter with controlled WebView callbacks. In particular,
                // the test does not depend on Chromium deciding to request an icon for a failed page.
                final String documentUrl = URL + "?synthetic-outcome=1";
                responseCode = documentStatus;
                final var document = callback.get().shouldInterceptRequest(view.get(), ownedResource(documentUrl, true, java.util.Map.of()));
                assertNotNull(document);
                assertEquals(documentStatus, document.getStatusCode());
                document.getData().close();

                responseCode = faviconStatus;
                final var favicon = callback.get().shouldInterceptRequest(view.get(),
                        ownedResource("https://purl.invalid/favicon.ico", false, java.util.Map.of()));
                assertNotNull(favicon);
                assertEquals(faviconStatus, favicon.getStatusCode());
                favicon.getData().close();
                BoundedActivityAction.onActivity(scenario, ignored -> callback.get().onPageFinished(view.get(), documentUrl));
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertEquals(expected, a.findViewById(R.id.viewer_page_summary).getTag(R.id.viewer_page_summary));
                    assertEquals(expected == ViewerPageState.Outcome.FAILED ? documentStatus : 0,
                            ((ViewerPageState) field(a, "displayedPage")).httpStatus());
                });
                assertEquals(new ViewerAdapterProbe.Outcome(documentStatus, "NONE"), probe.get().main());
                assertEquals(new ViewerAdapterProbe.Outcome(faviconStatus, "NONE"), probe.get().favicon());
                assertEquals(0, probe.get().otherResponses());
            } finally {
                BoundedActivityAction.onActivity(scenario, probe.get()::uninstall);
            }
        }
    }

    @Test public void torEngineReadyWithPendingLeaseIsPreparingAndDetailsSendsNothing() throws Exception {
        backend.stall = true;
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null && text(a, R.id.viewer_route_summary).equals(statusLabel(a, R.string.viewer_tor_preparing)), "Engine-ready/lease-pending display");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(View.GONE, a.findViewById(R.id.viewer_direct_checks).getVisibility());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, a.findViewById(R.id.viewer_route_summary).getAccessibilityLiveRegion());
            });
            assertEquals(0, requests.get()); click(scenario, R.id.viewer_network_details_toggle);
            assertEquals("Details is a local action", 0, requests.get());
            onMain(backend::release);
            await(scenario, a -> text(a, R.id.viewer_route_summary).equals(statusLabel(a, R.string.viewer_tor_ready))
                    && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Matching actual fixture lease plus completed page");
            assertEquals(1, requests.get());
        }
    }

    @Test public void directUnsupportedRefusalStaysCompactBesideUntestedChecks() throws Exception {
        backend.supported = false;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_route_summary).contains(a.getString(R.string.archive_direct_unsupported)), "Direct actual lease refusal");
            assertDirectStatus(scenario, R.id.viewer_strip_dns, R.string.viewer_dns_not_tested);
            assertDirectStatus(scenario, R.id.viewer_strip_webrtc, R.string.viewer_webrtc_not_tested);
            revealDirectStatus(scenario, R.id.private_viewer_page_status);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue(a.findViewById(R.id.tor_retry).isShown());
                assertTrue(a.findViewById(R.id.viewer_route_reason).isShown());
                assertEquals(a.getString(R.string.archive_direct_unsupported), text(a, R.id.viewer_route_reason));
                assertFalse(a.hasRendererForTests());
                assertEquals(a.getString(R.string.nym_viewer_page_not_loaded), text(a, R.id.private_viewer_page_status));
            });
            revealDirectStatus(scenario, R.id.private_viewer_route_status);
            click(scenario, R.id.private_viewer_route_status);
            await(scenario, a -> a.findViewById(R.id.viewer_network_details).isShown(), "Direct Details opens from route status");
            assertEquals(0, requests.get());
        }
    }

    @Test public void laterTorHttpFailureRestoresExplicitLoadOnTheSameRoute() throws Exception {
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                    "Owned first Tor page loaded");
            responseCode = 503;
            BoundedActivityAction.onActivity(scenario, a -> {
                assertFalse(a.findViewById(R.id.tor_load_page).isShown());
                a.<WebView>findViewById(R.id.activity_web_view).loadUrl(URL + "/later");
            });
            await(scenario, a -> text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_http_error, 503))
                    && a.findViewById(R.id.tor_load_page).isShown() && a.findViewById(R.id.tor_load_page).isEnabled(),
                    "A later Tor HTTP failure restores the explicit Load control");
            BoundedActivityAction.onActivity(scenario, a ->
                    assertEquals(statusLabel(a, R.string.viewer_tor_ready), text(a, R.id.viewer_route_summary)));
            assertEquals("No replay when the next page fails", 2, requests.get());
            responseCode = 200;
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)),
                    "Explicit Load after the later failure");
            assertEquals("Explicit Load sends exactly one fresh request", 3, requests.get());
        }
    }

    public static final String ERROR_PAGE = "<!doctype html><title>Owned503</title><link rel='icon' href='data:,'>"
            + "<meta name='viewport' content='width=device-width'>"
            + "<body style='margin:0;color:white;background:#cd1588'>"
            + "<div style='background:#0ac09b;height:25vh'></div><h1>Owned 503 response</h1>";

    // Draw only the visible WebView clip in memory, without changing screen protection.
    public static boolean showsErrorBody(WebView view) {
        final var clip = new Rect();
        if (view == null || !view.isShown() || !view.getLocalVisibleRect(clip) || clip.isEmpty()
                || view.getProgress() != 100 || !"Owned503".equals(view.getTitle())) return false;
        final var bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        try {
            final var canvas = new Canvas(bitmap);
            canvas.scale(64f / clip.width(), 64f / clip.height());
            canvas.translate(-clip.left, -clip.top);
            view.draw(canvas);
            int teal = 0, pink = 0;
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
                final int color = bitmap.getPixel(x, y);
                if (color == 0xff0ac09b) teal++;
                if (color == 0xffcd1588) pink++;
            }
            return teal > 100 && pink > 100;
        } finally { bitmap.recycle(); }
    }

    private void awaitFirstError(ActivityScenario<WebActivity> scenario, boolean withTor) {
        await(scenario, a -> text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_http_error, 503))
                && showsErrorBody(a.findViewById(R.id.activity_web_view)), "Visible first 503 body with both fixture colours");
        BoundedActivityAction.onActivity(scenario, a -> {
            assertEquals(statusLabel(a, withTor ? R.string.viewer_tor_ready : R.string.viewer_route_direct),
                    text(a, R.id.viewer_route_summary));
            final View load = a.findViewById(R.id.tor_load_page);
            assertTrue("A healthy route keeps explicit Load reachable", load.isShown() && load.isEnabled());
            assertFalse(a.findViewById(R.id.activity_web_view_loading).isShown());
            assertTrue(text(a, R.id.viewer_page_summary).startsWith(statusLabel(a, R.string.viewer_page_failed)));
        });
        assertFixtureGets(1);
    }

    private void assertFixtureGets(int count) {
        assertEquals(requestReceipts.toString(), count, requests.get());
        assertEquals(count, observedRequests.size());
        for (final var request : observedRequests) {
            assertEquals("GET", request.method());
            assertEquals(URL, request.url().toString());
        }
    }

    @Test public void firstDirectErrorRequiresExplicitLoadToRecover() throws Exception {
        firstErrorRecovery(false);
    }

    @Test public void firstTorErrorRequiresExplicitLoadToRecover() throws Exception {
        firstErrorRecovery(true);
    }

    private void firstErrorRecovery(boolean withTor) throws Exception {
        responseCode = 503;
        responsePage = ERROR_PAGE;
        try (final var scenario = launch(withTor); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitFirstError(scenario, withTor);
            responseCode = 200;
            responsePage = DEFAULT_PAGE;
            click(scenario, R.id.tor_load_page);
            await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded))
                    && "network-display".equals(a.<WebView>findViewById(R.id.activity_web_view).getTitle()),
                    "Only explicit Load replaces the error document");
            assertFixtureGets(2);
        }
    }

    @Test public void cancelledFirstTorRequestCannotRevealLateDocument() throws Exception {
        final var gate = new PageGate();
        pageGate = gate;
        responseCode = 503;
        responsePage = ERROR_PAGE;
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> {
                if (gate.entered.getCount() != 0 || !a.viewerPageLoading()
                        || field(a, "progressStage") != VisitProgressPanel.Stage.PAGE) return false;
                final var panel = (VisitProgressPanel) field(a, "visitProgress");
                return panel != null && panel.isShown() && fullyVisible(a,
                        visibleCopy(panel, a.getString(R.string.viewer_stop_loading)));
            }, "First Tor GET held with a visible Stop loading action");
            BoundedActivityAction.onActivity(scenario, a -> {
                final var panel = (VisitProgressPanel) field(a, "visitProgress");
                assertFalse(a.findViewById(R.id.main).isShown());
                visibleCopy(panel, a.getString(R.string.vp_dns, "Tor"));
                visibleCopy(panel, a.getString(R.string.vp_website));
                visibleCopy(panel, a.getString(R.string.wait_tor_page));
                assertTrue(visibleCopy(panel, a.getString(R.string.visit_more)).isClickable());
                final var disclosures = new java.util.ArrayList<android.view.View>();
                panel.findViewsWithText(disclosures, a.getString(R.string.vp_details),
                        android.view.View.FIND_VIEWS_WITH_TEXT);
                for (var disclosure : disclosures) assertFalse(disclosure.isShown());
                final var stop = visibleCopy(panel, a.getString(R.string.viewer_stop_loading));
                assertTrue(stop.isEnabled() && stop.isClickable() && fullyVisible(a, stop));
                assertTrue(stop.performClick());
                assertNull(field(a, "visitProgress"));
                assertFalse(panel.isAttachedToWindow());
                assertTrue(a.findViewById(R.id.main).isShown());
            });
            releasePageGate();
            BoundedActivityAction.onActivity(scenario, a -> {
                assertNull(field(a, "visitProgress"));
                final WebView view = a.findViewById(R.id.activity_web_view);
                assertFalse(view.isShown());
                view.getWebViewClient().onPageFinished(view, URL);
                assertFalse("Late finish after cancellation", view.isShown());
                assertTrue(text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_stopped)));
                assertTrue(a.findViewById(R.id.tor_load_page).isEnabled());
            });
            assertFixtureGets(1);
        } finally { releasePageGate(); }
    }

    @Test public void httpFailureKeepsHealthyTorReadyThroughFinishAndRecreationDoesNotReplay() throws Exception {
        responseCode = 503;
        responsePage = ERROR_PAGE;
        try (final var scenario = launch(true); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitFirstError(scenario, true);
            final var retired = new AtomicReference<WebView>();
            final var callback = new AtomicReference<android.webkit.WebViewClient>();
            BoundedActivityAction.onActivity(scenario, a -> {
                retired.set(a.findViewById(R.id.activity_web_view));
                callback.set(retired.get().getWebViewClient());
            });
            assertEquals(1, requests.get()); scenario.recreate();
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isShown()
                    || a.findViewById(R.id.tor_retry).isShown(), "Recreated empty viewer exposes Load or owned refusal");
            final var refused = new AtomicReference<Boolean>(false);
            BoundedActivityAction.onActivity(scenario, a -> {
                android.util.Log.i("P052RecreatedRoute", diagnostic(a));
                refused.set(a.findViewById(R.id.tor_retry).isShown());
                if (refused.get()) {
                    assertEquals("Only the existing owner-retirement BUSY barrier is expected: " + diagnostic(a),
                            NativeFormProxyCoordinator.Failure.BUSY, field(a, "displayedRouteFailure"));
                    assertTrue("BUSY refusal exposes its reason", text(a, R.id.viewer_route_summary)
                            .contains(a.getString(R.string.viewer_route_conflict)));
                    assertTrue("Explicit Retry is actionable", a.findViewById(R.id.tor_retry).isEnabled());
                    assertFalse("Refused recreated renderer is destroyed", a.hasRendererForTests());
                }
            });
            assertEquals("Recreation cannot replay: " + requestReceipts, 1, requests.get());
            if (refused.get()) {
                awaitIdle();
                click(scenario, R.id.tor_retry);
            }
            await(scenario, a -> a.findViewById(R.id.tor_load_page).isShown()
                    && a.findViewById(R.id.tor_load_page).isEnabled(), "Recreated/retried empty viewer requires explicit Load");
            BoundedActivityAction.onActivity(scenario, a ->
                    assertEquals(statusLabel(a, R.string.viewer_tor_ready), text(a, R.id.viewer_route_summary)));
            BoundedActivityAction.onActivity(scenario, a -> {
                final WebView current = a.findViewById(R.id.activity_web_view);
                assertNotSame(retired.get(), current);
                callback.get().onPageFinished(retired.get(), URL);
                assertFalse("Retired finish cannot reveal the replacement viewer", current.isShown());
            });
            assertFixtureGets(1);
        }
    }

    @Test public void ownedTlsFailureStaysVisibleWhileDirectAdmissionRemainsHealthy() throws Exception {
        requestFails = true;
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_tls_error)), "Owned TLS request failure");
            await(scenario, a -> ((WebView) a.findViewById(R.id.activity_web_view)).getProgress() == 100, "Browser completion of refused request");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(statusLabel(a, R.string.viewer_route_direct), text(a, R.id.viewer_route_summary));
                assertTrue(text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_tls_error)));
                assertFalse("Adapter refusal must not invent destination HTTP 502",
                        text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_http_error, 502)));
            });
            assertTlsRequestIdentities();
        }
    }

    @Test public void controlledVpnResultsAndAllLocalesArePresentationOnly() throws Exception {
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        try {
            for (final var skin : Appearance.Skin.values()) {
                SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                        .mode(skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK));
                checkLocalizedDirectStatuses();
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, current -> original);
        }
    }

    private void checkLocalizedDirectStatuses() throws Exception {
        // The VPN values are already-derived observations injected for presentation.
        for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
            SharedPreferencesUtils.setAppLanguage(context, locale);
            backend.stall = true;
            try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                await(scenario, a -> backend.held != null, "Empty localized viewer");
                BoundedActivityAction.onActivity(scenario, a -> {
                    final var configuration = a.getResources().getConfiguration();
                    assertEquals(locale, configuration.getLocales().get(0).getLanguage());
                    final String expectedScale = InstrumentationRegistry.getArguments().getString("purlStatusFontScale");
                    if (expectedScale != null) {
                        assertEquals(Float.parseFloat(expectedScale), configuration.fontScale, 0f);
                    }
                    android.util.Log.i("P052NetworkLayout", "locale=" + locale
                            + " skin=" + SharedPreferencesUtils.getAppearance(context).skin() + " font=" + configuration.fontScale);
                });
                final int[] expected = {R.string.viewer_vpn_unknown, R.string.viewer_vpn_no_default,
                        R.string.viewer_vpn_reported, R.string.viewer_vpn_none};
                int i = 0;
                for (final var result : VpnObservation.Result.values()) {
                    BoundedActivityAction.onActivity(scenario, a -> publishVpnResult(a, result));
                    assertDirectStatus(scenario, R.id.viewer_strip_vpn, expected[i++]);
                }
                assertDirectStatus(scenario, R.id.viewer_strip_dns, R.string.viewer_dns_not_tested);
                assertDirectStatus(scenario, R.id.viewer_strip_webrtc, R.string.viewer_webrtc_not_tested);
                revealDirectStatus(scenario, R.id.private_viewer_route_status);
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertTrue(a.findViewById(R.id.private_viewer_route_status).getHeight()
                            >= Math.round(48 * a.getResources().getDisplayMetrics().density));
                });
                assertEquals("Localized status never sends an endpoint probe", 0, requests.get());
            }
            onMain(() -> { backend.release(); backend.held = null; });
            awaitIdle();
        }
    }

    @Test public void observerUnregistersOnStopAndLocalImportRegistersNoObserver() throws Exception {
        backend.stall = true;
        final var delayed = new AtomicReference<android.net.ConnectivityManager.NetworkCallback>();
        final var observedNetwork = new AtomicReference<android.net.Network>();
        try (final var scenario = launch(false); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, a -> backend.held != null, "Empty online viewer");
            BoundedActivityAction.onActivity(scenario, a -> {
                delayed.set((android.net.ConnectivityManager.NetworkCallback) observerCallback(a));
                assertNotNull(delayed.get());
                observedNetwork.set(((android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetwork());
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            BoundedActivityAction.onActivity(scenario, a -> assertNull(observerCallback(a)));
            if (observedNetwork.get() != null) {
                onMain(() -> delayed.get().onCapabilitiesChanged(observedNetwork.get(),
                        new android.net.NetworkCapabilities()));
                BoundedActivityAction.onActivity(scenario, a -> {
                    try {
                        final var result = WebActivity.class.getDeclaredField("vpnResult"); result.setAccessible(true);
                        assertEquals("Old registration cannot publish after stop", VpnObservation.Result.UNKNOWN, result.get(a));
                    } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                });
            }
            assertEquals(0, requests.get());
        }
        onMain(backend::release); awaitIdle();
        final Appearance original = SharedPreferencesUtils.getAppearance(context);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                try (final var scenario = ActivityScenario.launch(WebActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    BoundedActivityAction.onActivity(scenario, a -> {
                        assertEquals(skin, a.presentation().skin());
                        final View panel = a.findViewById(R.id.viewer_network_panel);
                        if (skin == Appearance.Skin.CLEAR) {
                            assertEquals(View.GONE, panel.getVisibility());
                        } else {
                            assertEquals(View.VISIBLE, panel.getVisibility());
                            final TextView route = a.findViewById(R.id.viewer_route_summary);
                            assertEquals(View.VISIBLE, route.getVisibility());
                            assertEquals(a.getString(R.string.archive_import_status), route.getText().toString());
                            assertFalse(route.isClickable());
                        }
                        for (int id : new int[]{R.id.viewer_direct_checks, R.id.viewer_online_actions,
                                R.id.viewer_network_details_toggle, R.id.advanced}) {
                            assertEquals(View.GONE, a.findViewById(id).getVisibility());
                        }
                        assertNull(observerCallback(a));
                    });
                    assertEquals(0, requests.get());
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> original));
        }
    }

    /** The exact local-runner profile owns/restores the disposable emulator font setting. */
    @Test @IsolatedTorProbe public void largeTextLandscapeKeepsLocalizedStatusAndControlsReachable() throws Exception {
        assertTrue("Requires explicitly selected owned-emulator layout profile",
                Boolean.parseBoolean(InstrumentationRegistry.getArguments().getString("purlNetworkLayoutProbe", "false")));
        assertEquals("Layout profile requires explicit SDK36", "36",
                InstrumentationRegistry.getArguments().getString("purlExpectedSdk"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        android.util.Log.i("P053NetworkLayout", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        final var previousLocale = java.util.Locale.getDefault();
        try {
            for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
                SharedPreferencesUtils.setAppLanguage(context, locale);
                backend.supported = false; backend.stall = false;
                final var originalOrientation = new AtomicInteger(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                try (final var scenario = launch(false)) {
                    boolean closedByControl = false;
                    try {
                        await(scenario, a -> a.findViewById(R.id.tor_retry).isShown(), "Controlled initial Direct refusal");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue("Actual selected font scale is at least 1.6", a.getResources().getConfiguration().fontScale >= 1.6f);
                            originalOrientation.set(a.getRequestedOrientation());
                            a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                        });
                        await(scenario, a -> a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                                && a.hasWindowFocus() && !a.findViewById(R.id.main).isLayoutRequested()
                                && a.findViewById(R.id.main).getWidth() > a.findViewById(R.id.main).getHeight(), "Actual landscape viewer layout");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            final var config = a.getResources().getConfiguration();
                            assertTrue(config.fontScale >= 1.6f);
                            assertEquals("Actual viewer resource language", locale, config.getLocales().get(0).getLanguage());
                            android.util.Log.i("P052NetworkLayout", "locale=" + locale + " font=" + config.fontScale
                                    + " orientation=" + config.orientation + " widthDp=" + config.screenWidthDp
                                    + " heightDp=" + config.screenHeightDp);
                            final TextView reason = a.findViewById(R.id.viewer_route_reason);
                            assertTrue(reason.isShown());
                            assertTextFits(reason);
                        });
                        for (int id : new int[]{R.id.private_viewer_route_status, R.id.private_viewer_page_status,
                                R.id.viewer_strip_vpn, R.id.viewer_strip_dns, R.id.viewer_strip_webrtc}) {
                            revealDirectStatus(scenario, id);
                            BoundedActivityAction.onActivity(scenario, a -> assertTextFits(a.findViewById(id)));
                        }
                        revealControl(scenario, R.id.tor_retry);
                        onMain(() -> { backend.supported = true; backend.stall = true; });
                        click(scenario, R.id.tor_retry);
                        await(scenario, a -> backend.held != null, "Empty recovered viewer with controlled pending admission");
                        final int beforePresentation = requests.get();
                        revealDirectStatus(scenario, R.id.private_viewer_route_status);
                        revealControl(scenario, R.id.private_viewer_route_status);
                        keyboardActivate(scenario, R.id.private_viewer_route_status);
                        await(scenario, a -> a.findViewById(R.id.viewer_network_details).getVisibility() == View.VISIBLE, "Keyboard opened Details");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue(a.findViewById(R.id.private_viewer_route_status).isFocused());
                            publishVpnResult(a, VpnObservation.Result.VPN_REPORTED);
                        });
                        await(scenario, a -> !a.findViewById(R.id.main).isLayoutRequested(), "Status wrapping after passive presentation input");
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertTrue("Presentation update does not steal keyboard focus",
                                    a.findViewById(R.id.private_viewer_route_status).isFocused());
                            assertFalse("Connection starts collapsed", a.findViewById(R.id.viewer_route_details).isShown());
                            assertFalse("Direct Details hide the Tor-only DNS warning",
                                    a.findViewById(R.id.viewer_privacy_full).isShown());
                            final View i2pClock = a.findViewById(R.id.i2p_visit_elapsed);
                            assertTrue("Direct must not show the I2P session clock", i2pClock == null || !i2pClock.isShown());
                        });
                        expandDetailsSection(scenario, R.id.viewer_details_connection);
                        BoundedActivityAction.onActivity(scenario, a -> {
                            final TextView route = a.findViewById(R.id.viewer_route_details);
                            assertTrue("Actual localized route details include wrapped prose", route.getLineCount() > 1);
                            assertEquals(a.getString(R.string.viewer_direct_details), route.getText().toString());
                            assertEquals(a.getString(R.string.viewer_vpn_reported), text(a, R.id.viewer_vpn_details));
                            publishVpnResult(a, VpnObservation.Result.NO_VPN_REPORTED);
                        });
                        await(scenario, a -> a.findViewById(R.id.viewer_details_connection).isFocused()
                                && a.findViewById(R.id.viewer_route_details).isShown()
                                && text(a, R.id.viewer_vpn_details).equals(a.getString(R.string.viewer_vpn_none))
                                && !a.findViewById(R.id.main).isLayoutRequested(),
                                "VPN update retains focus and expanded Connection section");
                        BoundedActivityAction.onActivity(scenario, a -> publishVpnResult(a, VpnObservation.Result.VPN_REPORTED));
                        assertReachableDetailsText(scenario, a -> a.findViewById(R.id.viewer_route_details), "Direct route details");
                        assertReachableDetailsText(scenario, a -> a.findViewById(R.id.viewer_vpn_details), "VPN observation");
                        for (int copy : new int[]{R.string.viewer_vpn_scope, R.string.viewer_vpn_limits, R.string.viewer_external_scope}) {
                            assertDetailsCopy(scenario, copy);
                        }
                        expandDetailsSection(scenario, R.id.viewer_details_leak_checks);
                        assertLeakFact(scenario, R.string.nym_viewer_dns_leak);
                        assertLeakFact(scenario, R.string.nym_viewer_webrtc_leak);
                        assertDetailsCopy(scenario, R.string.viewer_active_tests_unavailable);
                        assertDetailsCopy(scenario, R.string.viewer_leak_limits);
                        expandDetailsSection(scenario, R.id.viewer_details_address);
                        BoundedActivityAction.onActivity(scenario, a -> assertEquals(URL,
                                ViewerUrlBreaks.canonicalOf(a.<TextView>findViewById(R.id.viewer_details_url))));
                        assertReachableDetailsText(scenario, a -> a.findViewById(R.id.viewer_details_url), "Complete page address");
                        assertDetailsCopy(scenario, R.string.viewer_page_scope);
                        expandDetailsSection(scenario, R.id.viewer_details_request_inspection);
                        assertDetailsCopy(scenario, R.string.request_body_inspection_unavailable);
                        keyboardActivate(scenario, R.id.viewer_details_close);
                        await(scenario, a -> !a.findViewById(R.id.viewer_network_details).isShown(), "Keyboard closed Details");
                        assertDirectStatus(scenario, R.id.viewer_strip_vpn, R.string.viewer_vpn_reported);
                        assertEquals("Status and keyboard Details send no request", beforePresentation, requests.get());
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertEquals(statusLabel(a, R.string.viewer_page_not_loaded), text(a, R.id.viewer_page_summary));
                            assertEquals("Empty route admission has no page load to cancel", View.GONE,
                                    a.findViewById(R.id.viewer_cancel_loading).getVisibility());
                        });
                        onMain(backend::release);
                        await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled(), "Empty recovered viewer becomes admitted");
                        assertEquals("Empty admission never sends a GET", beforePresentation, requests.get());
                        final var gate = new PageGate(); pageGate = gate;
                        revealControl(scenario, R.id.tor_load_page); keyboardActivate(scenario, R.id.tor_load_page);
                        await(scenario, a -> gate.entered.getCount() == 0
                                && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loading))
                                && a.findViewById(R.id.viewer_cancel_loading).isShown(), "Owned actual page Loading offers Cancel");
                        assertEquals("Explicit first Load sends exactly one GET", beforePresentation + 1, requests.get());
                        revealControl(scenario, R.id.viewer_cancel_loading);
                        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.viewer_cancel_loading)
                                .performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)));
                        releasePageGate();
                        await(scenario, a -> a.findViewById(R.id.tor_load_page).isEnabled()
                                && text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_not_loaded)),
                                "Cancelled response cannot complete the retired page observation");
                        assertEquals("Cancel and released response do not replay", beforePresentation + 1, requests.get());
                        revealControl(scenario, R.id.tor_load_page); keyboardActivate(scenario, R.id.tor_load_page);
                        await(scenario, a -> text(a, R.id.viewer_page_summary).equals(statusLabel(a, R.string.viewer_page_loaded)), "Keyboard Load is explicit fresh GET");
                        assertEquals("Only separate fresh Load adds one GET", beforePresentation + 2, requests.get());
                        // Restore the per-Activity orientation request and finish in this same short UI action;
                        // no global rotation setting or app Configuration object is changed.
                        BoundedActivityAction.onActivity(scenario, a -> {
                            assertFalse("The recovery Close is hidden beside a loaded page", a.findViewById(R.id.viewer_close).isShown());
                            final View close = a.findViewById(R.id.back_arrow);
                            final float minimum = 48 * a.getResources().getDisplayMetrics().density;
                            assertTrue("The header Close is fully visible", fullyVisible(a, close));
                            assertTrue(close.getWidth() + 1 >= minimum && close.getHeight() + 1 >= minimum);
                            a.setRequestedOrientation(originalOrientation.get());
                            assertTrue(close.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
                            assertTrue("The header Close finishes the viewer", a.isFinishing());
                        });
                        closedByControl = true;
                    } finally {
                        try { releasePageGate(); }
                        finally {
                            if (!closedByControl && scenario.getState() != Lifecycle.State.DESTROYED) BoundedActivityAction.onActivity(scenario, a -> {
                                a.setRequestedOrientation(originalOrientation.get()); a.finish();
                            });
                        }
                    }
                }
                awaitIdle();
                android.util.Log.i("P053NetworkLayout", "completed locale=" + locale);
            }
            android.util.Log.i("P053NetworkLayout", "completed=en,cs,es,ru;font>=1.6;landscape=true;keyboard=details,disclosures,load;accessibility=cancel,close");
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
            java.util.Locale.setDefault(previousLocale);
        }
    }

    private void expandDetailsSection(ActivityScenario<WebActivity> scenario, int id) {
        revealControl(scenario, id);
        keyboardActivate(scenario, id);
        await(scenario, a -> {
            final View header = a.findViewById(id);
            return header.isFocused() && a.getString(R.string.design_disclosure_expanded).contentEquals(header.getStateDescription())
                    && !a.findViewById(R.id.main).isLayoutRequested();
        }, "Keyboard expanded Details section", id);
    }

    private void assertLeakFact(ActivityScenario<WebActivity> scenario, int label) {
        final String name = context.getResources().getResourceEntryName(label);
        assertReachableDetailsText(scenario, a -> detailCopy(a, label), name);
        assertReachableDetailsText(scenario, a -> {
            final TextView title = detailCopy(a, label);
            if (title == null || !(title.getParent() instanceof ViewerFactRow row) || row.getChildCount() != 2) return null;
            if (!(row.getChildAt(1) instanceof TextView value) || !value.isShown()) return null;
            assertEquals(a.getString(R.string.nym_viewer_not_tested), value.getText().toString());
            return value;
        }, name + " result");
    }

    private void assertDetailsCopy(ActivityScenario<WebActivity> scenario, int resource) {
        assertReachableDetailsText(scenario, a -> detailCopy(a, resource), context.getResources().getResourceEntryName(resource));
    }

    private static TextView detailCopy(WebActivity a, int resource) {
        final String expected = a.getString(resource);
        final var matches = new java.util.ArrayList<View>();
        a.findViewById(R.id.viewer_network_details).findViewsWithText(matches, expected, View.FIND_VIEWS_WITH_TEXT);
        for (View match : matches) {
            if (match instanceof TextView text && text.isShown() && expected.contentEquals(text.getText())) return text;
        }
        return null;
    }

    private void assertReachableDetailsText(ActivityScenario<WebActivity> scenario, Function<WebActivity, TextView> find,
            String description) {
        BoundedActivityAction.onActivity(scenario, a -> {
            final TextView text = find.apply(a);
            assertNotNull(description, text);
            assertTrue(description + " is shown", text.isShown());
            assertTextFits(text);
        });
        for (boolean lastLine : new boolean[]{false, true}) {
            BoundedActivityAction.onActivity(scenario, a -> {
                final TextView text = find.apply(a);
                text.requestRectangleOnScreen(detailLine(text, lastLine), true);
            });
            await(scenario, a -> {
                final TextView text = find.apply(a);
                final var visible = new Rect();
                return text != null && text.getLocalVisibleRect(visible) && visible.contains(detailLine(text, lastLine));
            }, description + (lastLine ? " final line is reachable" : " first line is reachable"));
        }
    }

    private static Rect detailLine(TextView text, boolean lastLine) {
        final var bounds = new Rect();
        text.getLineBounds(lastLine ? text.getLineCount() - 1 : 0, bounds);
        bounds.left = text.getCompoundPaddingLeft();
        bounds.right = text.getWidth() - text.getCompoundPaddingRight();
        return bounds;
    }

    private void revealDirectStatus(ActivityScenario<WebActivity> scenario, int id) {
        BoundedActivityAction.onActivity(scenario, a -> {
            final RecyclerView strip = a.findViewById(R.id.private_viewer_status_strip);
            assertTrue(strip.isShown());
            final var adapter = strip.getAdapter();
            int position = 0;
            while (position < adapter.getItemCount() && adapter.getItemId(position) != id) position++;
            assertTrue("Status is in the Direct row: " + id, position < adapter.getItemCount());
            final View leadingChevron = a.findViewById(R.id.viewer_strip_scroll_left);
            // Reserve room for the leading overlay, which can appear after the scroll.
            ((LinearLayoutManager) strip.getLayoutManager()).scrollToPositionWithOffset(
                    position, leadingChevron.getLayoutParams().width);
        });
        await(scenario, a -> {
            final View item = a.findViewById(id);
            return item != null && item.isShown() && !a.findViewById(R.id.main).isLayoutRequested()
                    && (hasNetworkMarker(id) ? markerClearsChevrons(a, (TextView) item)
                    : unobscuredStatusBounds(a, item).contains(boundsOnScreen(item)));
        }, "Status scrolls into view clear of the chevrons: " + context.getResources().getResourceEntryName(id), id);
    }

    private static boolean hasNetworkMarker(int id) {
        return id == R.id.viewer_strip_vpn || id == R.id.viewer_strip_dns || id == R.id.viewer_strip_webrtc;
    }

    private static Rect boundsOnScreen(View view) {
        final int[] position = new int[2];
        view.getLocationOnScreen(position);
        return new Rect(position[0], position[1], position[0] + view.getWidth(), position[1] + view.getHeight());
    }

    private static boolean markerClearsChevrons(WebActivity activity, TextView item) {
        final var layout = item.getLayout();
        if (layout == null || item.length() == 0) return false;
        // The localized VPN, DNS and WebRTC strings each start with their indicator.
        final int afterMarker = Character.charCount(Character.codePointAt(item.getText(), 0));
        final float first = layout.getPrimaryHorizontal(0);
        final float last = layout.getPrimaryHorizontal(afterMarker);
        final Rect marker = statusLineBounds(item, Math.min(first, last), Math.max(first, last));
        return !marker.isEmpty() && unobscuredStatusBounds(activity, item).contains(marker);
    }

    private static Rect statusLineBounds(TextView item, float first, float last) {
        final Rect itemBounds = boundsOnScreen(item);
        final int left = itemBounds.left + item.getTotalPaddingLeft() - item.getScrollX();
        final int top = itemBounds.top + item.getTotalPaddingTop() - item.getScrollY();
        final var layout = item.getLayout();
        return new Rect(left + (int) Math.floor(first), top + layout.getLineTop(0),
                left + (int) Math.ceil(last), top + layout.getLineBottom(0));
    }

    private static Rect unobscuredStatusBounds(WebActivity activity, View item) {
        final Rect visible = new Rect(), window = new Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(window);
        if (!item.getGlobalVisibleRect(visible) || !visible.intersect(window)) return new Rect();
        for (int id : new int[]{R.id.viewer_strip_scroll_left, R.id.viewer_strip_scroll_right}) {
            final View chevron = activity.findViewById(id);
            final var buttonBounds = new Rect();
            if (!chevron.isShown() || !chevron.getGlobalVisibleRect(buttonBounds)
                    || !Rect.intersects(visible, buttonBounds)) continue;
            if (id == R.id.viewer_strip_scroll_left) visible.left = Math.max(visible.left, buttonBounds.right);
            else visible.right = Math.min(visible.right, buttonBounds.left);
        }
        return visible;
    }

    private static Rect statusTextBounds(TextView item) {
        // The adapter sizes each passive label to its localized text. Check the entire
        // text drawing area against the viewport in addition to the TextView layout.
        final int width = item.getWidth() - item.getTotalPaddingLeft() - item.getTotalPaddingRight();
        return statusLineBounds(item, 0, width);
    }

    private static Rect statusInkBounds(TextView item) {
        final var layout = item.getLayout();
        final int margin = (int) Math.ceil(item.getTextSize());
        final int width = Math.max(statusTextBounds(item).width(), (int) Math.ceil(layout.getLineRight(0)));
        final Bitmap reference = Bitmap.createBitmap(width + 2 * margin, layout.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            // Draw the same shaped line with space beyond the TextView's clipping edge.
            final Canvas canvas = new Canvas(reference);
            canvas.translate(margin, 0);
            layout.draw(canvas);
            final int[] row = new int[reference.getWidth()];
            int first = row.length;
            int last = -1;
            for (int y = 0; y < reference.getHeight(); y++) {
                reference.getPixels(row, 0, row.length, 0, y, row.length, 1);
                for (int x = 0; x < row.length; x++) {
                    if ((row[x] >>> 24) == 0) continue;
                    first = Math.min(first, x);
                    last = Math.max(last, x);
                }
            }
            assertTrue("Unclipped reference contains glyphs", first <= last);
            return statusLineBounds(item, first - margin, last + 1 - margin);
        } finally {
            reference.recycle();
        }
    }

    private static void assertStatusInkFitsBox(Rect textBox, Rect ink, CharSequence label) {
        assertTrue("Status text clips inside its own box for " + label + ": box=" + textBox + ", ink=" + ink,
                textBox.contains(ink));
    }

    private static Rect visibleStatusText(WebActivity activity, TextView item, Rect text) {
        final Rect visible = unobscuredStatusBounds(activity, item);
        if (visible.top > text.top || visible.bottom < text.bottom || !visible.intersect(text)) return new Rect();
        visible.offset(-text.left, 0);
        return visible;
    }

    private void assertDirectStatus(ActivityScenario<WebActivity> scenario, int id, int expected) {
        revealDirectStatus(scenario, id);
        final var leadingEnd = new AtomicInteger();
        final var textWidth = new AtomicInteger();
        final var latestCoverage = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, a -> {
            final TextView item = a.findViewById(id);
            assertTrue("The drawn network marker clears both chevrons", markerClearsChevrons(a, item));
            assertEquals(a.getString(expected), item.getText().toString());
            assertEquals(a.getString(expected), item.createAccessibilityNodeInfo().getContentDescription().toString());
            assertTextFits(item);
            assertEquals("The status renders in one horizontal line", 1, item.getLayout().getLineCount());
            final Rect text = statusTextBounds(item);
            final Rect ink = statusInkBounds(item);
            assertStatusInkFitsBox(text, ink, item.getText());
            if (expected == R.string.viewer_vpn_no_default
                    && "cs".equals(a.getResources().getConfiguration().getLocales().get(0).getLanguage())) {
                final Rect shortBoxOnScreen = new Rect(text.left, text.top, ink.centerX(), text.bottom);
                assertTrue("The narrowed box would pass the viewport check",
                        unobscuredStatusBounds(a, item).contains(shortBoxOnScreen));
                final TextView narrowed = new TextView(item.getContext());
                NymViewerStatusStrip.styleLabel(narrowed, item.getCurrentTextColor());
                narrowed.setText(item.getText());
                final int narrowWidth = shortBoxOnScreen.width();
                narrowed.measure(View.MeasureSpec.makeMeasureSpec(narrowWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(item.getHeight(), View.MeasureSpec.EXACTLY));
                narrowed.layout(0, 0, narrowWidth, item.getHeight());
                assertTextFits(narrowed);
                final Rect narrowInk = statusInkBounds(narrowed);
                assertThrows("The visible narrowed box must still fail the ink check", AssertionError.class,
                        () -> assertStatusInkFitsBox(statusTextBounds(narrowed), narrowInk, narrowed.getText()));
            }
            final Rect leading = visibleStatusText(a, item, text);
            assertFalse("The leading text is unobscured", leading.isEmpty());
            assertEquals("The visible run starts at the first glyph", 0, leading.left);
            leadingEnd.set(leading.right);
            textWidth.set(text.width());
            if (leading.right < text.width()) {
                final RecyclerView strip = a.findViewById(R.id.private_viewer_status_strip);
                strip.scrollBy(text.width() - leading.right + 2, 0);
            }
        });
        if (leadingEnd.get() == textWidth.get()) return;
        try {
            await(scenario, a -> {
                final TextView item = a.findViewById(id);
                if (item == null || !item.isShown() || item.getLayout() == null) return false;
                final Rect text = statusTextBounds(item);
                final Rect trailing = visibleStatusText(a, item, text);
                latestCoverage.set("leading=0–" + leadingEnd.get() + " trailing=" + trailing.left
                        + "–" + trailing.right + " width=" + text.width() + " text=" + text.toShortString()
                        + " label=" + boundsOnScreen(item).toShortString()
                        + " viewport=" + unobscuredStatusBounds(a, item).toShortString());
                return text.width() == textWidth.get() && !trailing.isEmpty()
                        && trailing.left <= leadingEnd.get() && trailing.right == textWidth.get();
            }, "The second scroll position shows the rest of the status text with no gap", id);
        } catch (AssertionError failure) {
            throw new AssertionError(failure.getMessage() + "; " + latestCoverage.get(), failure);
        }
        android.util.Log.i("P052NetworkLayout", context.getResources().getResourceEntryName(id) + " " + latestCoverage.get());
    }

    private static void publishVpnResult(WebActivity activity, VpnObservation.Result result) {
        try {
            final var field = WebActivity.class.getDeclaredField("vpnResult");
            field.setAccessible(true);
            field.set(activity, result);
            final var render = WebActivity.class.getDeclaredMethod("updateNetworkDisplay");
            render.setAccessible(true);
            render.invoke(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private void revealControl(ActivityScenario<WebActivity> scenario, int id) {
        BoundedActivityAction.onActivity(scenario, a -> {
            final View view = a.findViewById(id);
            assertTrue("Control enabled and shown: " + controlDiagnostic(a, id), view.isEnabled() && view.isShown());
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
        });
        await(scenario, a -> fullyVisible(a, a.findViewById(id)) && !a.findViewById(R.id.main).isLayoutRequested(),
                "Full control scrolls into viewport: " + context.getResources().getResourceEntryName(id), id);
        BoundedActivityAction.onActivity(scenario, a -> {
            final TextView control = a.findViewById(id);
            final float minimum = 48 * a.getResources().getDisplayMetrics().density;
            assertTrue("Measured 48dp control width: " + controlDiagnostic(a, id), control.getWidth() + 1 >= minimum);
            assertTrue("Measured 48dp control height: " + controlDiagnostic(a, id), control.getHeight() + 1 >= minimum);
            try { assertTextFits(control); }
            catch (AssertionError failure) { throw new AssertionError("Control text fits: " + controlDiagnostic(a, id), failure); }
        });
    }
    private void keyboardActivate(ActivityScenario<WebActivity> scenario, int id) {
        focusWithKeyboard(scenario, id);
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
    }

    private void focusWithKeyboard(ActivityScenario<WebActivity> scenario, int id) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
        await(scenario, a -> !a.findViewById(id).isInTouchMode(), "Hardware keyboard leaves touch mode");
        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(id).requestFocus()));
        await(scenario, a -> a.hasWindowFocus() && a.findViewById(id).isFocused(), "Keyboard target focused");
    }
    private boolean fullyVisible(WebActivity activity, View view) {
        final var visible = new Rect();
        final var frame = new Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        return view.isShown() && view.getWidth() > 0 && view.getHeight() > 0 && view.getLocalVisibleRect(visible)
                && visible.contains(0, 0, view.getWidth(), view.getHeight()) && frame.contains(screenBounds(view));
    }

    private static Rect screenBounds(View view) {
        final int[] xy = new int[2];
        view.getLocationOnScreen(xy);
        return new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
    }

    private String viewportDiagnostic(WebActivity activity, View view) {
        final var frame = new Rect();
        final var local = new Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        view.getLocalVisibleRect(local);
        return "screen=" + screenBounds(view) + " localVisible=" + local + " frame=" + frame
                + " stage=" + screenBounds(activity.findViewById(R.id.viewer_stage))
                + " notices=" + screenBounds(activity.findViewById(R.id.viewer_notices))
                + " stateBar=" + screenBounds(activity.findViewById(R.id.viewer_state_bar))
                + "; " + controlDiagnostic(activity, view.getId());
    }
    private void assertTextFits(TextView view) {
        final var layout = view.getLayout(); assertNotNull("Actual text layout id=" + view.getId() + " visibility=" + view.getVisibility(), layout); assertTrue(view.getWidth() > 0);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("No ellipsis: " + view.getText(), 0, layout.getEllipsisCount(line));
            assertTrue("Each line fits: " + view.getText(), layout.getLineMax(line) <= layout.getWidth() + 1);
        }
        assertTrue("All text height is measured", layout.getHeight() <= view.getHeight()
                - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom() + 1);
    }

    private Object observerCallback(WebActivity activity) {
        try {
            Field owner = WebActivity.class.getDeclaredField("vpnObserver"); owner.setAccessible(true);
            Field callback = DefaultNetworkVpnObserver.class.getDeclaredField("callback"); callback.setAccessible(true);
            return callback.get(owner.get(activity));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private ActivityScenario<WebActivity> launch(boolean withTor) {
        SharedPreferencesUtils.setAppUseTor(context, withTor);
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
    }
    private void click(ActivityScenario<WebActivity> scenario, int id) {
        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(id).performClick()));
    }
    private static String statusLabel(WebActivity activity, int id) {
        return ViewerPresentation.plain(activity.getString(id));
    }

    private String text(WebActivity activity, int id) { return ((TextView) activity.findViewById(id)).getText().toString(); }
    private void await(ActivityScenario<WebActivity> scenario, Predicate<WebActivity> condition, String description) {
        await(scenario, condition, description, 0);
    }
    private void await(ActivityScenario<WebActivity> scenario, Predicate<WebActivity> condition, String description, int controlId) {
        final long deadline = SystemClock.elapsedRealtime() + 15000; final var found = new AtomicReference<Boolean>(false);
        do { BoundedActivityAction.onActivity(scenario, a -> found.set(condition.test(a))); if (found.get()) return;
            SystemClock.sleep(25); } while (SystemClock.elapsedRealtime() < deadline);
        final var state = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, a -> state.set(controlId == 0 ? diagnostic(a) : controlDiagnostic(a, controlId)));
        fail(description + "; " + state.get());
    }
    private String controlDiagnostic(WebActivity activity, int id) {
        final View view = activity.findViewById(id);
        return activity.getResources().getResourceEntryName(id) + " visibility=" + view.getVisibility()
                + " shown=" + view.isShown() + " enabled=" + view.isEnabled() + " focused=" + view.isFocused()
                + " focusable=" + view.isFocusable() + " touchMode=" + view.isInTouchMode()
                + " windowFocus=" + activity.hasWindowFocus() + " laidOut=" + view.isLaidOut()
                + " layoutRequested=" + view.isLayoutRequested()
                + " width=" + view.getWidth() + " height=" + view.getHeight() + "; " + diagnostic(activity);
    }
    private void assertTlsRequestIdentities() {
        int main = 0, favicon = 0;
        final String faviconUrl = okhttp3.HttpUrl.parse(URL).resolve("/favicon.ico").toString();
        for (final var request : observedRequests) {
            assertEquals("Only observed synthetic GET requests are admitted: " + requestReceipts, "GET", request.method());
            if (URL.equals(request.url().toString())) main++;
            else if (faviconUrl.equals(request.url().toString())) favicon++;
            else fail("Unexpected full fixture URL: " + request.url() + "; " + requestReceipts);
        }
        assertEquals("Exactly one owned main GET: " + requestReceipts, 1, main);
        assertTrue("At most one actually observed owned favicon GET: " + requestReceipts, favicon <= 1);
        assertEquals("No unrecorded/other/duplicate request: " + requestReceipts, main + favicon, requests.get());
    }
    private void releasePageGate() throws InterruptedException {
        final var gate = pageGate; pageGate = null;
        if (gate == null) return;
        gate.release.countDown();
        if (gate.entered.getCount() == 0) assertTrue("Owned gated interceptor exits after release",
                gate.exited.await(5, TimeUnit.SECONDS));
    }
    private Object field(WebActivity activity, String name) {
        try { final var field = WebActivity.class.getDeclaredField(name); field.setAccessible(true); return field.get(activity); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private String diagnostic(WebActivity activity) {
        return "availability=" + coordinator.availability() + " renderer=" + activity.hasRendererForTests()
                + " generation=" + activity.rendererGenerationForTests() + " nativeReady=" + field(activity, "nativeFormsReady")
                + " failure=" + field(activity, "displayedRouteFailure") + " nativeFailure=" + field(activity, "nativeFormsFailure")
                + " routeAttemptAllowed=" + field(activity, "routeAttemptAllowed") + " needsLoad=" + field(activity, "needsExplicitLoad")
                + " route=" + text(activity, R.id.viewer_route_summary) + " page=" + text(activity, R.id.viewer_page_summary)
                + " requests=" + requestReceipts;
    }
    private void awaitIdle() {
        final long deadline = SystemClock.elapsedRealtime() + 10000; final var idle = new AtomicReference<Boolean>(false);
        do { onMain(() -> idle.set(coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE));
            if (idle.get()) return; SystemClock.sleep(20); } while (SystemClock.elapsedRealtime() < deadline);
        fail("Fixture retirement");
    }
    private static void onMain(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }

    private static final class PageGate {
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), exited = new CountDownLatch(1);
    }

    private static final class FakeBackend implements NativeFormProxyCoordinator.Backend {
        private final Handler main = new Handler(Looper.getMainLooper());
        volatile boolean stall, supported = true;
        volatile Runnable held;
        @Override public void assertMainThread() { assertEquals(Looper.getMainLooper(), Looper.myLooper()); }
        @Override public boolean isSupported() { return supported; }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            if (stall) held = completion; else main.post(completion);
        }
        @Override public void clear(Runnable completion) { main.post(completion); }
        @Override public void post(Runnable action) { main.post(action); }
        void release() { stall = false; final var previous = held; held = null; if (previous != null) main.post(previous); }
    }
}
