package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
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

/** Actual production renderer, controlled loopback TLS only; no native Tor/privacy claim. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ScreenCaptureViewerDeviceTest {
    private Context context;
    private AccessibilityServiceInfo originalServiceInfo;
    private boolean oldPolicy, oldTor, oldJs, oldSafe;
    private String oldLanguage;
    private Field clientField;
    private OkHttpClient oldClient;
    private ArchivePolicyFixture origin;
    private ActivityScenario<WebActivity> scenario;
    private NativeFormProxyCoordinator coordinator;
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
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context); oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, true));
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false)); assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false)); assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
        assertTrue("Unsupported-provider refusal is not popup evidence", onMain(() -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)));
        coordinator = onMain(() -> NativeFormProxyCoordinator.getInstance(context));
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, onMain(coordinator::availability));
        origin = new ArchivePolicyFixture();
        origin.html("/capture", "<!doctype html><title>P050_CAPTURE</title><link rel='icon' href='data:,'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'><body>"
                + "<p>Synthetic private content</p><select aria-label='P050_SELECT' style='font-size:24px'>"
                + "<option selected>P050_CURRENT</option><option>P050_PRIVATE_OPTION_HJQ482</option><option>Other</option></select></body>");
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor"); clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null); clientField.set(null, origin.client);
        scenario = ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, origin.url("/capture")));
        await(() -> read(activity -> web(activity) != null && "P050_CAPTURE".equals(web(activity).getTitle())), "Actual fixture rendered");
        assertEquals(1, count()); origin.healthy();
    }
    @After public void after() throws Exception {
        try {
            if (scenario != null) { BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); }
            if (coordinator != null) await(() -> onMain(coordinator::availability) == NativeFormProxyCoordinator.Availability.IDLE, "Actual native route retired");
        } finally {
            if (originalServiceInfo != null) InstrumentationRegistry.getInstrumentation().getUiAutomation().setServiceInfo(originalServiceInfo);
            if (clientField != null) clientField.set(null, oldClient);
            if (origin != null) origin.close();
            if (context != null && context.getPackageName().endsWith(".screencapture")) {
                assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldPolicy));
                SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe); SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
            }
        }
    }
    @Test public void acceptedDisplayChangesKeepTheActualRendererAndNeverReplayDestinationGet() throws Exception {
        final WebActivity owner = read(Function.identity()); final WebView renderer = read(ScreenCaptureViewerDeviceTest::web);
        final String url = read(activity -> web(activity).getUrl());
        final int requests = read(activity -> integer(activity, "requestCounter")), responses = read(activity -> integer(activity, "responseCounter"));
        set(false); set(true); SystemClock.sleep(250);
        assertSame(owner, read(Function.identity())); assertSame(renderer, read(ScreenCaptureViewerDeviceTest::web));
        assertEquals(url, read(activity -> web(activity).getUrl())); assertEquals("P050_CAPTURE", read(activity -> web(activity).getTitle()));
        assertEquals(requests, (int) read(activity -> integer(activity, "requestCounter")));
        assertEquals(responses, (int) read(activity -> integer(activity, "responseCounter")));
        assertEquals("No setting-induced replay", 1, count()); origin.healthy();
    }
    @Test public void actualHtmlSelectPopupRequiresOffPositiveAndOnPixelExclusion() throws Exception {
        set(false);
        try {
            await(() -> read(Activity::hasWindowFocus), "Actual viewer window ready for native select tap");
            await(() -> ScreenCapturePixelProbe.exactTextBounds(context, "P050_CURRENT") != null, "Actual visible select label has native bounds");
            final Rect controlBounds = ScreenCapturePixelProbe.exactTextBounds(context, "P050_CURRENT"); assertNotNull(controlBounds);
            final Rect viewport = read(activity -> {
                final Rect visible = new Rect(); assertTrue(web(activity).getGlobalVisibleRect(visible)); return visible;
            });
            assertTrue("Native select target lies in actual renderer viewport", viewport.contains(controlBounds.centerX(), controlBounds.centerY()));
            ScreenCapturePixelProbe.touch(controlBounds.exactCenterX(), controlBounds.exactCenterY(), false);
            await(() -> ScreenCapturePixelProbe.exactTextBounds(context, "P050_PRIVATE_OPTION_HJQ482") != null, "Actual private option popup shown");
            final Rect bounds = ScreenCapturePixelProbe.exactTextBounds(context, "P050_PRIVATE_OPTION_HJQ482");
            final Bitmap off = ScreenCapturePixelProbe.capture(context, "html-select-off");
            try {
                final Bitmap control = ScreenCapturePixelProbe.capture(context, "html-select-off-positive");
                try { assertTrue(ScreenCapturePixelProbe.survivingTextEdges(off, control, bounds) > .9); }
                finally { if (control != null) control.recycle(); }
                final WebView renderer = read(ScreenCaptureViewerDeviceTest::web);
                set(true);
                assertNotNull("Option nodes remain accessible", ScreenCapturePixelProbe.exactTextBounds(context, "P050_PRIVATE_OPTION_HJQ482"));
                ScreenCapturePixelProbe.awaitMatch(context, "html-select-on", off, bounds, false);
                assertSame(renderer, read(ScreenCaptureViewerDeviceTest::web)); assertEquals(1, count());
                set(false);
                ScreenCapturePixelProbe.awaitMatch(context, "html-select-off-restored", off, bounds, true);
            } finally { if (off != null) off.recycle(); }
        } catch (AssertionError | Exception failure) {
            try {
                final boolean visible = read(activity -> !activity.isDestroyed()
                        && activity.getWindow().getDecorView().isShown()
                        && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                            == androidx.test.runner.lifecycle.Stage.RESUMED);
                ScreenCapturePixelProbe.recordFailure(context, "html-select", visible, failure);
            } catch (AssertionError | Exception diagnostic) { failure.addSuppressed(diagnostic); }
            throw failure;
        }
    }
    private int count() { return (int) origin.receipts().stream().filter("GET /capture"::equals).count(); }
    private void set(boolean enabled) throws Exception {
        BoundedActivityAction.onActivity(scenario, activity -> assertTrue(ScreenCapturePolicy.requestChange(activity, enabled)));
        await(() -> read(activity -> !ScreenCapturePolicy.isPending()), "Setting save completed");
        assertEquals(enabled, SharedPreferencesUtils.isAppProtectScreenContent(context)); assertFalse(read(activity -> ScreenCapturePolicy.didSaveFail()));
    }
    private <T> T read(Function<WebActivity,T> query) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> result.set(query.apply(activity))); return result.get();
    }
    private static WebView web(WebActivity activity) { return (WebView) field(activity, "webView"); }
    private static int integer(WebActivity activity, String name) { return (Integer) field(activity, name); }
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
        final long deadline = SystemClock.elapsedRealtime()+10000;
        while (SystemClock.elapsedRealtime()<deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(40); }
        fail(label);
    }
}
