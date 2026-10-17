package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONTokener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.ScreenCapturePixelProbe;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;

/** Missing fresh multi-select creation fact only; does not repair the failed live-change contract. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ScreenCaptureFreshPopupDeviceTest {
    private static final String OPTION = "P050_PRIVATE_OPTION_HJQ482";
    private static final String PATH = "/fresh-popup";
    private static final String STATE_QUERY = "JSON.stringify([document.getElementById('draft').value,"
            + "Array.from(document.getElementById('choices').selectedOptions).map(o=>o.value),"
            + "window.fixtureChanges,window.fixtureSubmits,window.fixtureReady])";
    private Context context;
    private AccessibilityServiceInfo originalServiceInfo;
    private boolean preferencesSaved, oldPolicy, oldTor, oldJs, oldSafe;
    private String oldLanguage;
    private Field clientField;
    private OkHttpClient oldClient;
    private ArchivePolicyFixture origin;
    private ActivityScenario<WebActivity> scenario;
    private NativeFormProxyCoordinator coordinator;
    private WebActivity owner;
    private WebView renderer;
    private String url;

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Disposable package required", context.getPackageName().endsWith(".screencapture"));
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        originalServiceInfo = automation.getServiceInfo(); assertNotNull(originalServiceInfo);
        final var info = automation.getServiceInfo(); assertNotNull(info);
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
        oldPolicy = SharedPreferencesUtils.isAppProtectScreenContent(context);
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        oldLanguage = SharedPreferencesUtils.getAppLanguage(context); preferencesSaved = true;
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, true));
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, true));
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
        assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
        assertTrue("Unsupported route is not popup evidence", onMain(() ->
                WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)));
        coordinator = onMain(() -> NativeFormProxyCoordinator.getInstance(context));
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, onMain(coordinator::availability));
        origin = new ArchivePolicyFixture();
        origin.html(PATH, "<!doctype html><title>P050_FRESH_POPUP</title><link rel='icon' href='data:,'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<body><form id='form'><input id='draft' aria-label='P050_DRAFT' value='P050_DRAFT_HJQ482'>"
                + "<p>Open the synthetic choices</p><select id='choices' aria-label='P050_SELECT' multiple size='1' "
                + "style='font-size:24px;width:100%'><option value='first' selected>P050_CURRENT</option>"
                + "<option value='second' selected>P050_SECOND_CURRENT</option>"
                + "<option value='private'>" + OPTION + "</option><option value='other'>Other</option></select></form>"
                + "<script>window.fixtureChanges=0;window.fixtureSubmits=0;"
                + "document.getElementById('form').addEventListener('change',()=>window.fixtureChanges++);"
                + "document.getElementById('form').addEventListener('submit',e=>{window.fixtureSubmits++;e.preventDefault()});"
                + "window.fixtureReady=true;</script></body>");
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor"); clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null); clientField.set(null, origin.client);
        scenario = ActivityScenario.launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url(PATH)));
        await(() -> read(activity -> web(activity) != null
                && "P050_FRESH_POPUP".equals(web(activity).getTitle())
                && web(activity).getProgress() == 100), "Actual fixture rendered");
        owner = read(Function.identity()); renderer = read(ScreenCaptureFreshPopupDeviceTest::web);
        url = read(activity -> web(activity).getUrl());
        final var provider = onMain(WebView::getCurrentWebViewPackage); assertNotNull(provider);
        Log.i("P050FreshPopup", "sdk=" + Build.VERSION.SDK_INT + " full="
                + (Build.VERSION.SDK_INT >= 36 ? Integer.toString(Build.VERSION.SDK_INT_FULL) : "unavailable-pre36")
                + " provider=" + provider.packageName + " version=" + provider.versionName);
        unchanged();
    }

    @After public void after() throws Exception {
        try {
            if (scenario != null) {
                BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close();
            }
            if (coordinator != null) await(() -> onMain(coordinator::availability)
                    == NativeFormProxyCoordinator.Availability.IDLE, "Actual native route retired");
        } finally {
            try {
                if (clientField != null) clientField.set(null, oldClient);
                if (origin != null) origin.close();
            } finally {
                try {
                    if (preferencesSaved) {
                        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldPolicy));
                        assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor));
                        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, oldJs));
                        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe));
                        assertTrue(SharedPreferencesUtils.setAppLanguage(context, oldLanguage));
                    }
                } finally {
                    if (originalServiceInfo != null) InstrumentationRegistry.getInstrumentation()
                            .getUiAutomation().setServiceInfo(originalServiceInfo);
                }
            }
        }
    }

    @Test public void freshMultiSelectCreatedUnderAcceptedProtectionExcludesPixels() throws Exception {
        Bitmap off = null;
        try {
            set(false); noPopup(); unchanged();
            final Popup positive = openPopup();
            off = ScreenCapturePixelProbe.capture(context, "html-select-off");
            final Bitmap repeat = ScreenCapturePixelProbe.capture(context, "html-select-off-positive");
            try { assertTrue(ScreenCapturePixelProbe.survivingTextEdges(off, repeat, positive.bounds) > .9); }
            finally { if (repeat != null) repeat.recycle(); }
            cancel(positive); unchanged();
            noPopup(); set(true); noPopup(); unchanged();
            final Popup protectedPopup = openPopup();
            assertEquals("Same actual glyph coordinates required for matched pixel measurement",
                    positive.bounds, protectedPopup.bounds);
            ScreenCapturePixelProbe.awaitMatch(context, "html-select-on", off, positive.bounds, false);
            final Popup stillOpen = popup(); assertNotNull("Protected popup remains accessible", stillOpen);
            assertEquals(protectedPopup.windowId, stillOpen.windowId);
            assertEquals(protectedPopup.bounds, stillOpen.bounds);
            unchanged(); cancel(protectedPopup); unchanged();
        } catch (AssertionError | Exception failure) {
            try {
                ScreenCapturePixelProbe.recordFailure(context, "html-select",
                        scenario != null && read(activity -> !activity.isDestroyed()
                                && activity.getWindow().getDecorView().isShown()), failure);
            } catch (AssertionError | Exception diagnostic) { failure.addSuppressed(diagnostic); }
            throw failure;
        } finally { if (off != null) off.recycle(); }
    }

    private Popup openPopup() throws Exception {
        noPopup();
        await(() -> read(Activity::hasWindowFocus), "Actual viewer window ready for native touch");
        await(() -> read(activity -> {
            final WebView current = web(activity);
            final Rect visible = new Rect();
            return current != null && current.isAttachedToWindow() && current.isShown()
                    && current.getWidth() > 0 && current.getHeight() > 0
                    && current.getGlobalVisibleRect(visible) && !visible.isEmpty();
        }), "Actual measured renderer obtains a nonempty visible viewport before native touch");
        await(() -> nativeSelectControl() != null, "Unique actual fixture multi-select control has native bounds");
        final Popup control = nativeSelectControl(); assertNotNull(control);
        final Rect target = control.bounds;
        final Rect viewport = read(activity -> {
            final Rect visible = new Rect(); assertTrue(web(activity).getGlobalVisibleRect(visible)); return visible;
        });
        assertNotNull(target); assertTrue("Control inside renderer", viewport.contains(target));
        Log.i("P050FreshPopup", "selectWindow=" + control.windowId + " nativeControl=" + target.toShortString()
                + " viewport=" + viewport.toShortString());
        ScreenCapturePixelProbe.touch(target.exactCenterX(), target.exactCenterY(), false);
        await(() -> popup() != null, "Actual distinct owned native multi-select popup exists");
        final Popup shown = popup(); assertNotNull(shown);
        final Rect glyphs = ScreenCapturePixelProbe.exactTextBounds(context, OPTION);
        assertEquals("Pixel target is actual native option", shown.bounds, glyphs);
        Log.i("P050FreshPopup", "popupWindow=" + shown.windowId + " activitySecure="
                + read(activity -> secure(activity)) + " nativeOption=" + shown.bounds.toShortString());
        return shown;
    }

    /** Fixture-specific native select observation; no label or guessed coordinate fallback. */
    private Popup nativeSelectControl() {
        final Popup surface = read(activity -> {
            assertSame("Current fixture Activity owner", owner, activity);
            assertSame("Current fixture renderer owner", renderer, web(activity));
            assertTrue("Current Activity ready for native touch", activity.hasWindowFocus());
            final Rect viewport = new Rect();
            assertTrue("Actual current renderer viewport", web(activity).getGlobalVisibleRect(viewport));
            assertFalse("Nonempty renderer viewport", viewport.isEmpty());
            final var decor = activity.getWindow().getDecorView().createAccessibilityNodeInfo();
            assertNotNull("Actual Activity decor accessibility node available", decor);
            try { return new Popup(decor.getWindowId(), viewport); }
            finally { decor.recycle(); }
        });
        assertTrue("Actual Activity accessibility window identity available", surface.windowId >= 0);
        final var windows = InstrumentationRegistry.getInstrumentation().getUiAutomation().getWindows();
        Popup found = null; int visited = 0, ownedWindows = 0;
        try {
            assertTrue("Bounded interactive windows", windows.size() <= 16);
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || window.getId() != surface.windowId) continue;
                assertTrue("Unique current Activity interactive window", ++ownedWindows == 1);
                assertTrue("Current Activity interactive window active and focused", window.isActive() && window.isFocused());
                final var root = window.getRoot(); if (root == null) continue;
                final var pending = new ArrayDeque<AccessibilityNodeInfo>(); pending.add(root);
                try {
                    assertTrue("Current Activity hierarchy owned", context.getPackageName().contentEquals(
                            root.getPackageName() == null ? "" : root.getPackageName()));
                    while (!pending.isEmpty()) {
                        final var node = pending.removeFirst();
                        try {
                            assertTrue("Bounded complete current Activity hierarchy", ++visited <= 512);
                            // This fixture has one native clickable generic View: its
                            // select. The draft is EditText; form/root are not clickable.
                            if (node.getWindowId() == surface.windowId
                                    && "android.view.View".contentEquals(node.getClassName() == null ? "" : node.getClassName())
                                    && context.getPackageName().contentEquals(node.getPackageName() == null ? "" : node.getPackageName())
                                    && node.isVisibleToUser() && node.isEnabled() && node.isClickable()) {
                                final Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
                                if (!bounds.isEmpty() && surface.bounds.contains(bounds)) {
                                    assertNull("Unique native clickable View inside current fixture viewport", found);
                                    found = new Popup(window.getId(), bounds);
                                }
                            }
                            final int children = node.getChildCount();
                            assertTrue("Bounded complete current Activity children", children <= 512 - visited - pending.size());
                            for (int index = 0; index < children; index++) {
                                final var child = node.getChild(index); if (child != null) pending.addLast(child);
                            }
                        } finally { node.recycle(); }
                    }
                } finally { while (!pending.isEmpty()) pending.removeFirst().recycle(); }
            }
            return found;
        } finally { for (AccessibilityWindowInfo window : windows) window.recycle(); }
    }

    private void cancel(Popup shown) throws Exception {
        final String cancel = context.getString(android.R.string.cancel);
        Popup action = nativeNode(cancel, "android.widget.Button");
        if (action == null && !cancel.equals(cancel.toUpperCase(Locale.ENGLISH)))
            action = nativeNode(cancel.toUpperCase(Locale.ENGLISH), "android.widget.Button");
        assertNotNull("Provider must expose an actual Cancel button; no alternate dismissal", action);
        assertEquals("Cancel belongs to actual option popup", shown.windowId, action.windowId);
        ScreenCapturePixelProbe.touch(action.bounds.exactCenterX(), action.bounds.exactCenterY(), false);
        await(() -> popup() == null && !windowExists(shown.windowId) && read(Activity::hasWindowFocus),
                "Actual Cancel removed the popup and returned Activity focus");
        noPopup();
    }

    private void noPopup() {
        assertNull("No visible native private option", popup());
        assertNull("Private option absent from actual owned accessibility tree",
                ScreenCapturePixelProbe.exactTextBounds(context, OPTION));
    }

    private Popup popup() { return nativeNode(OPTION, "android.widget.CheckedTextView"); }

    /** Bounded public accessibility observation; never reads hidden Window/provider internals. */
    private Popup nativeNode(String label, String expectedClass) {
        final int activityWindow = read(activity -> {
            final var node = activity.getWindow().getDecorView().createAccessibilityNodeInfo();
            assertNotNull("Actual Activity decor accessibility node available", node);
            try { return node.getWindowId(); }
            finally { node.recycle(); }
        });
        assertTrue("Actual Activity accessibility window identity available", activityWindow >= 0);
        final var windows = InstrumentationRegistry.getInstrumentation().getUiAutomation().getWindows();
        Popup found = null; int visited = 0;
        try {
            assertTrue("Bounded interactive windows", windows.size() <= 16);
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || window.getId() == activityWindow) continue;
                final var root = window.getRoot(); if (root == null) continue;
                if (!context.getPackageName().contentEquals(root.getPackageName() == null ? "" : root.getPackageName())) {
                    root.recycle(); continue;
                }
                final var pending = new ArrayDeque<AccessibilityNodeInfo>(); pending.add(root);
                try {
                    while (!pending.isEmpty()) {
                        final var node = pending.removeFirst();
                        try {
                            assertTrue("Bounded complete popup hierarchy", ++visited <= 512);
                            if (label.contentEquals(node.getText() == null ? "" : node.getText())
                                    && expectedClass.contentEquals(node.getClassName() == null ? "" : node.getClassName())
                                    && context.getPackageName().contentEquals(node.getPackageName() == null ? "" : node.getPackageName())
                                    && node.isVisibleToUser() && node.isEnabled()) {
                                final Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
                                assertFalse("Native node has actual bounds", bounds.isEmpty());
                                assertTrue("Native option is checkable or Cancel is clickable", node.isCheckable() || node.isClickable());
                                assertNull("Unique native popup label", found); found = new Popup(window.getId(), bounds);
                            }
                            final int children = node.getChildCount();
                            assertTrue("Bounded complete children", children <= 512 - visited - pending.size());
                            for (int index = 0; index < children; index++) {
                                final var child = node.getChild(index); if (child != null) pending.addLast(child);
                            }
                        } finally { node.recycle(); }
                    }
                } finally { while (!pending.isEmpty()) pending.removeFirst().recycle(); }
            }
            return found;
        } finally { for (AccessibilityWindowInfo window : windows) window.recycle(); }
    }

    private boolean windowExists(int id) {
        final var windows = InstrumentationRegistry.getInstrumentation().getUiAutomation().getWindows();
        try { for (AccessibilityWindowInfo window : windows) if (window.getId() == id) return true; return false; }
        finally { for (AccessibilityWindowInfo window : windows) window.recycle(); }
    }

    private void unchanged() throws Exception {
        assertSame(owner, read(Function.identity())); assertSame(renderer, read(ScreenCaptureFreshPopupDeviceTest::web));
        assertEquals(url, read(activity -> web(activity).getUrl()));
        assertEquals("P050_FRESH_POPUP", read(activity -> web(activity).getTitle()));
        assertTrue("Production Direct native route retained", read(activity -> (Boolean) field(activity, "nativeFormsReady")));
        assertTrue("Fixture scripts enabled through production setting", read(activity -> web(activity).getSettings().getJavaScriptEnabled()));
        assertFalse(SharedPreferencesUtils.isAppUseTor(context)); assertTrue(SharedPreferencesUtils.isAppUseJavascript(context));
        assertFalse(SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        final var value = new AtomicReference<String>(); final var done = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> web(activity).evaluateJavascript(STATE_QUERY,
                result -> { value.set(result); done.countDown(); }));
        assertTrue("Bounded fixture-only DOM reply", done.await(5, TimeUnit.SECONDS));
        final Object decoded = new JSONTokener(value.get()).nextValue();
        assertTrue("Exact initialized fixture reply required", decoded instanceof String);
        final var state = new JSONArray((String) decoded); assertEquals(5, state.length());
        assertEquals("P050_DRAFT_HJQ482", state.getString(0));
        assertEquals("[\"first\",\"second\"]", state.getJSONArray(1).toString());
        assertEquals(0, state.getInt(2)); assertEquals(0, state.getInt(3)); assertTrue(state.getBoolean(4));
        assertEquals("One original GET; no change/submit traffic or replay", Collections.singletonList("GET " + PATH), origin.receipts());
        origin.healthy();
    }

    private void set(boolean enabled) throws Exception {
        BoundedActivityAction.onActivity(scenario, activity -> assertTrue(ScreenCapturePolicy.requestChange(activity, enabled)));
        await(() -> !read(activity -> ScreenCapturePolicy.isPending()), "Setting save completed");
        assertEquals(enabled, SharedPreferencesUtils.isAppProtectScreenContent(context));
        assertFalse(read(activity -> ScreenCapturePolicy.didSaveFail())); assertEquals(enabled, read(ScreenCaptureFreshPopupDeviceTest::secure));
    }
    private static boolean secure(WebActivity activity) {
        return (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }
    private <T> T read(Function<WebActivity,T> query) {
        final var result = new AtomicReference<T>();
        BoundedActivityAction.onActivity(scenario, activity -> result.set(query.apply(activity))); return result.get();
    }
    private static WebView web(WebActivity activity) { return (WebView) field(activity, "webView"); }
    private static Object field(WebActivity activity, String name) {
        try { final Field field = WebActivity.class.getDeclaredField(name); field.setAccessible(true); return field.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T> T onMain(java.util.concurrent.Callable<T> query) {
        final var task = new FutureTask<T>(query); final var main = new Handler(Looper.getMainLooper()); assertTrue(main.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (Exception failure) { throw new AssertionError("Bounded main observation", failure); }
        finally { task.cancel(false); main.removeCallbacks(task); }
    }
    private static void await(BooleanSupplier condition, String label) throws Exception {
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(40); }
        fail(label);
    }
    private static final class Popup {
        final int windowId; final Rect bounds;
        Popup(int windowId, Rect bounds) { this.windowId = windowId; this.bounds = new Rect(bounds); }
    }
}
