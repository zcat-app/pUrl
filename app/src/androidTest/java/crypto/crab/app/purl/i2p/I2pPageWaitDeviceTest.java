package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.graphics.Rect;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.P075Preview;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

/** Real network-enabled router on a disposable guest. All intercepted page requests terminate locally. */
@IsolatedTorProbe
public final class I2pPageWaitDeviceTest {
    private static final String ROOT = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p";
    private static final String URL = ROOT + "/owned-page";
    private static final String LINK = ROOT + "/held";
    private static final String PAGE = "<!doctype html><title>Owned link</title><link rel='icon' href='data:,'>"
            + "<meta name='viewport' content='width=device-width'>"
            + "<a style='position:fixed;inset:0;background:#0ac09b' href='/held'>Follow link</a>";
    private final AtomicInteger requests = new AtomicInteger();
    private final CountDownLatch held = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch returned = new CountDownLatch(1);

    @Test public void firstErrorExplicitLoadLinkWaitCancelAndStop() throws Exception {
        assertEquals("ranchu", Build.HARDWARE);
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlExpectedSdk"));
        assertEquals("true", InstrumentationRegistry.getArguments().getString("purlI2pPageWait"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        I2pRunAdmission.requireAvailable();
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var routerKey = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1/router.keys.dat");
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        final var original = new AtomicReference<I2pController.Preparation>();
        final var previousOwner = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        assertTrue(previousOwner == null || I2pLifetimeDeviceTest.main(() ->
                previousOwner.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE));
        final var route = new AtomicReference<I2pController.RendererRoute>();

        try (final var naming = AndroidI2pNamingFiles.open(context)) {
            final var accepted = naming.refresh();
            if (accepted.status == I2pNamingStore.Status.NEVER_INITIALIZED) {
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        naming.commitAccepted(naming.prepare(accepted, List.of())).status);
            } else assertEquals(I2pNamingStore.Status.PRESENT, accepted.status);
        }
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
             final var finish = BoundedActivityAction.finishBeforeClose(scenario);
             final AutoCloseable unblock = release::countDown) {
            BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Owned foreground I2P admission");
            BoundedActivityAction.onActivity(scenario, I2pPageWaitDeviceTest::noPageWait);
            I2pBrowsingDeviceTest.start(scenario, !Files.exists(routerKey));
            final var last = new AtomicReference<String>();
            final var firstSecond = new AtomicInteger(-1);
            final var latestSecond = new AtomicInteger(-1);
            I2pBrowsingDeviceTest.await(scenario, a -> {
                assertEquals("0", text(a, R.id.request_counter_value));
                assertFalse("No Stop loading before Load", a.findViewById(R.id.viewer_cancel_loading).isShown());
                if (I2pBrowsingDeviceTest.observeLoadReadiness(a, last)) {
                    noPageWait(a);
                    assertTrue("Real connection clock advanced before readiness",
                            firstSecond.get() >= 0 && latestSecond.get() > firstSecond.get());
                    return true;
                }
                final int elapsed = connectionWait(a);
                firstSecond.compareAndSet(-1, elapsed);
                assertTrue("Connection clock did not restart", latestSecond.getAndSet(elapsed) <= elapsed);
                return false;
            }, 8 * 60_000L, "Empty I2P route ready after connection progress");
            BoundedActivityAction.onActivity(scenario, a -> {
                original.set(I2pBrowsingDeviceTest.preparation(a));
                final WebView view = a.findViewById(R.id.activity_web_view);
                route.set(a.i2pRendererRoute(view));
                assertNotNull(route.get());
                assertTrue(route.get().isCurrent());
                assertFalse(view.getSettings().getJavaScriptEnabled());
                assertEquals("Start does not load", "0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
                try {
                    assign(route.get(), "client", route.get().client().newBuilder().addInterceptor(this::respond).build());
                } catch (IOException failure) { throw new AssertionError(failure); }
                load(a);
            });
            I2pBrowsingDeviceTest.await(scenario, a -> text(a, R.id.viewer_page_summary)
                    .contains(a.getString(R.string.viewer_page_http_error, 503))
                    && ViewerNetworkDisplayDeviceTest.showsErrorBody(a.findViewById(R.id.activity_web_view)),
                    20000, "First 503 title and both colours inside the visible renderer");
            BoundedActivityAction.onActivity(scenario, a -> {
                ready(a, route.get());
                noPageWait(a);
                assertTrue(text(a, R.id.viewer_page_summary).startsWith(label(a, R.string.viewer_page_failed)));
                assertEquals(1, requests.get());
                load(a);
            });
            final var target = new Rect();
            I2pBrowsingDeviceTest.await(scenario, a -> {
                final WebView web = a.findViewById(R.id.activity_web_view);
                return text(a, R.id.viewer_page_summary).equals(label(a, R.string.viewer_page_loaded))
                        && web != null && "Owned link".equals(web.getTitle()) && web.getProgress() == 100
                        && web.isShown() && web.getGlobalVisibleRect(target);
            }, 20000, "Explicit Load recovers to a tappable link");
            assertEquals(2, requests.get());
            final long beforeTap = SystemClock.uptimeMillis();
            P075Preview.tap(target);
            assertTrue("Real link GET", held.await(10, TimeUnit.SECONDS));
            I2pBrowsingDeviceTest.await(scenario, a -> waiting(a, route.get(), R.string.viewer_opening),
                    5000, "Opening indicator and Stop loading");
            I2pBrowsingDeviceTest.await(scenario, a -> waiting(a, route.get(), R.string.viewer_slow_load),
                    35000, "Still waiting after 25 seconds");
            assertTrue("No early slow-load notice", SystemClock.uptimeMillis() - beforeTap >= 25_000);
            BoundedActivityAction.onActivity(scenario, a -> {
                ready(a, route.get());
                assertTrue(a.findViewById(R.id.viewer_cancel_loading).performClick());
                noPageWait(a);
                // The previous successful page may still be visible. Hide it as a sentinel
                // to make an erroneous reveal by this deliberately late callback observable.
                final WebView web = a.findViewById(R.id.activity_web_view);
                web.setVisibility(View.INVISIBLE);
                web.getWebViewClient().onPageFinished(web, LINK);
                assertFalse(web.isShown());
            });
            release.countDown();
            assertTrue(returned.await(5, TimeUnit.SECONDS));
            BoundedActivityAction.onActivity(scenario, a -> {
                ready(a, route.get());
                noPageWait(a);
                assertFalse(a.findViewById(R.id.activity_web_view).isShown());
                assertTrue(text(a, R.id.viewer_page_summary).contains(a.getString(R.string.viewer_page_stopped)));
                assertTrue(a.findViewById(R.id.i2p_visit_load).isEnabled());
                assertFalse(a.findViewById(R.id.activity_web_view_loading).isShown());
            });
            I2pBrowsingDeviceTest.stop(scenario);
            I2pBrowsingDeviceTest.awaitRetired(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                assertEquals(I2pGenerationOwner.Cause.STOP, original.get().owner.snapshot().cause);
                assertEquals(I2pGenerationOwner.Retirement.COMPLETE, original.get().owner.snapshot().retirement);
                assertFalse(route.get().isCurrent());
                noPageWait(a);
                assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
            });
            assertEquals("Only two explicit Loads and one link", 3, requests.get());
        } finally {
            try { I2pLifetimeDeviceTest.awaitControllerRetirement(previousOwner); }
            finally { SharedPreferencesUtils.setAppUseJavascript(context, previousScripts); }
        }
    }

    private Response respond(Interceptor.Chain chain) throws IOException {
        final int index = requests.incrementAndGet();
        final var request = chain.request();
        if (index > 3 || !"GET".equals(request.method()) || !(index == 3 ? LINK : URL).equals(request.url().toString()))
            throw new IOException("Unexpected I2P page request");
        if (index == 3) {
            held.countDown();
            try {
                if (!release.await(60, TimeUnit.SECONDS)) throw new IOException("Held response timed out");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            } finally { returned.countDown(); }
        }
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(index == 1 ? 503 : 200).message(index == 1 ? "Unavailable" : "OK")
                .header("Content-Type", "text/html").header("Cache-Control", "no-store")
                .body(ResponseBody.create(MediaType.parse("text/html"), index == 1
                        ? ViewerNetworkDisplayDeviceTest.ERROR_PAGE : index == 2 ? PAGE : "<title>Late</title>")).build();
    }

    private static void ready(I2pVisitActivity a, I2pController.RendererRoute route) {
        assertTrue(route.isCurrent());
        assertEquals(label(a, R.string.i2p_visit_ready), text(a, R.id.viewer_route_summary));
    }

    private static boolean waiting(I2pVisitActivity a, I2pController.RendererRoute route, int message) {
        ready(a, route);
        final View cancel = a.findViewById(R.id.viewer_cancel_loading);
        return a.findViewById(R.id.activity_web_view_loading).isShown()
                && a.findViewById(R.id.viewer_slow_load).isShown()
                && a.findViewById(R.id.viewer_wait_phase).isShown()
                && a.getString(message).equals(text(a, R.id.viewer_wait_phase))
                && text(a, R.id.viewer_wait_elapsed).matches("[0-9]{2}:[0-5][0-9]")
                && a.findViewById(R.id.viewer_wait_elapsed).getAccessibilityLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_NONE
                && cancel.isShown() && cancel.isEnabled()
                && a.getString(R.string.viewer_stop_loading).equals(text(a, R.id.viewer_cancel_loading))
                && !a.findViewById(R.id.i2p_visit_load).isShown();
    }

    private static int connectionWait(I2pVisitActivity a) {
        assertEquals("Observed engine stage", I2pVisitPresentation.plain(a.i2pStatusText()),
                text(a, R.id.viewer_route_summary));
        final var panel = (View) I2pBrowsingDeviceTest.field(a, "visitProgress");
        assertNotNull(panel);
        assertTrue(panel.isShown());
        assertFalse(a.findViewById(R.id.main).isShown());
        final var cancel = progressText(panel, "stop");
        assertEquals(a.getString(R.string.i2p_visit_cancel), cancel.getText().toString());
        assertTrue(cancel.isEnabled() && cancel.isClickable());
        assertEquals(a.getString(R.string.vp_dns, "I2P"), progressText(panel, "warning").getText().toString());
        assertEquals(a.getString(R.string.vp_manual, a.getString(R.string.load_page)),
                progressText(panel, "next").getText().toString());
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,
                progressText(panel, "active").getAccessibilityLiveRegion());
        final TextView clock = progressText(panel, "timer");
        assertTrue(clock.isShown());
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, clock.getAccessibilityLiveRegion());
        final String value = clock.getText().toString();
        assertEquals(text(a, R.id.viewer_wait_elapsed), value);
        assertTrue(value, value.matches("[0-9]{2}:[0-5][0-9]"));
        final int seconds = Integer.parseInt(value.substring(0, 2)) * 60 + Integer.parseInt(value.substring(3));
        final int phase = seconds < 5 ? 0 : seconds < 15 ? 1 : seconds < 30 ? 2 : seconds < 60 ? 3 : 4;
        final boolean local = I2pBrowsingDeviceTest.field(a, "pendingStart") != null;
        assertEquals(local ? a.getString(seconds < 60 ? R.string.i2p_check_preparing : R.string.i2p_check_still)
                : a.getResources().getStringArray(R.array.viewer_wait_route)[phase], text(a, R.id.viewer_wait_phase));
        return seconds;
    }

    private static TextView progressText(View panel, String name) {
        final var label = (TextView) I2pBrowsingDeviceTest.field(panel, name);
        assertTrue(name, label.isShown() && label.length() > 0);
        return label;
    }

    private static void noPageWait(I2pVisitActivity a) {
        assertNull(I2pBrowsingDeviceTest.field(a, "visitProgress"));
        assertTrue(a.findViewById(R.id.main).isShown());
        assertFalse(a.findViewById(R.id.activity_web_view_loading).isShown());
        assertFalse(a.findViewById(R.id.viewer_wait_elapsed).isShown());
        assertFalse(a.findViewById(R.id.viewer_slow_load).isShown());
        assertFalse(a.findViewById(R.id.viewer_cancel_loading).isShown());
    }

    private static void load(I2pVisitActivity a) {
        final View load = a.findViewById(R.id.i2p_visit_load);
        assertTrue(load.isShown() && load.isEnabled() && load.performClick());
    }

    private static String label(I2pVisitActivity a, int id) {
        return I2pVisitPresentation.plain(a.getString(id));
    }

    private static String text(I2pVisitActivity a, int id) {
        return a.<TextView>findViewById(id).getText().toString();
    }

    private static void assign(Object owner, String name, Object value) {
        try {
            final var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(owner, value);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(name, failure); }
    }
}
