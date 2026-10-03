package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.ForwardingSource;
import okio.Okio;

/** Actual Activity lifecycle wiring with synthetic owned pending payloads, not a network-timing/Tor probe. */
@RunWith(AndroidJUnit4.class)
public class RedirectHandoffLifecycleTest {
    private static final String ROOT = "https://handoff-lifecycle.purl.invalid";
    private static final String TARGET = ROOT + "/held-final";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient previous, client;
    private final AtomicInteger calls = new AtomicInteger();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        previous = (OkHttpClient) clientField.get(null);
        client = new OkHttpClient.Builder().addInterceptor(chain -> {
            if (!"handoff-lifecycle.purl.invalid".equals(chain.request().url().host())) throw new IOException("Outside fixture");
            calls.incrementAndGet();
            final String title = "/replacement".equals(chain.request().url().encodedPath())
                    ? "replacement-ready" : "lifecycle-ready";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("Fixture")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html; charset=UTF-8"),
                            "<!doctype html><html><head><title>" + title + "</title><link rel='icon' href='data:,'></head><body>Ready</body></html>"))
                    .build();
        }).build();
        clientField.set(null, client);
    }

    @After public void tearDown() throws Exception {
        if (clientField != null) clientField.set(null, previous);
        if (client != null) {
            client.dispatcher().cancelAll();
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
        }
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void pauseDisposesPendingResponseAndStaleClaimCannotDestroyResumedReplacement() throws Exception {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ROOT + "/ready");
        final var first = new TrackingBody();
        final var replacement = new TrackingBody();
        final var registry = new AtomicReference<RedirectHandoffRegistry<Object>>();
        final var oldTicket = new AtomicReference<RedirectHandoffRegistry.Ticket>();
        final var replacementTicket = new AtomicReference<RedirectHandoffRegistry.Ticket>();
        try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
            awaitReady(scenario);
            final int baselineCalls = calls.get();
            scenario.onActivity(activity -> {
                try {
                    registry.set(registry(activity));
                    oldTicket.set(retain(activity, registry.get(), first));
                    assertTrue(registry.get().isActive(oldTicket.get(), SystemClock.uptimeMillis()));
                } catch (Exception error) { throw new AssertionError(error); }
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            assertClosedOnceOffUi(first);
            assertEquals("Pause clears scheduled retained work", Long.MAX_VALUE, registry.get().nextExpiryMillis());
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitReady(scenario);
            scenario.onActivity(activity -> {
                try {
                    replacementTicket.set(retain(activity, registry.get(), replacement));
                    final var rejected = registry.get().claim(Map.of(RedirectHandoffRegistry.HEADER, oldTicket.get().nonce),
                            TARGET, true, "GET", SystemClock.uptimeMillis());
                    assertEquals(RedirectHandoffRegistry.Outcome.REJECT, rejected.outcome);
                    assertTrue("Rejecting old identity must preserve replacement ownership",
                            registry.get().isActive(replacementTicket.get(), SystemClock.uptimeMillis()));
                    assertEquals(0, replacement.closes.get());
                } catch (Exception error) { throw new AssertionError(error); }
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            SystemClock.sleep(300);
            assertEquals("Resume and a stale carrier claim must not replay a network request", baselineCalls, calls.get());
            scenario.moveToState(Lifecycle.State.DESTROYED);
            assertClosedOnceOffUi(replacement);
            assertEquals(1, first.closes.get());
            assertEquals("Destruction must not replay retained work", baselineCalls, calls.get());
            assertEquals(RedirectHandoffRegistry.Outcome.REJECT,
                    registry.get().claim(Map.of(RedirectHandoffRegistry.HEADER, replacementTicket.get().nonce),
                            TARGET, true, "GET", SystemClock.uptimeMillis()).outcome);
        }
    }

    @Test public void nativeMainFrameAdmissionClosesRetainedWorkAndOldQueuedHandoffCannotReplaceIt() throws Exception {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ROOT + "/ready");
        final var first = new TrackingBody();
        final var newer = new TrackingBody();
        final var registry = new AtomicReference<RedirectHandoffRegistry<Object>>();
        final var oldTicket = new AtomicReference<RedirectHandoffRegistry.Ticket>();
        final var newTicket = new AtomicReference<RedirectHandoffRegistry.Ticket>();
        final var oldPayload = new AtomicReference<Object>();
        try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
            awaitReady(scenario);
            final int baselineCalls = calls.get();
            scenario.onActivity(activity -> {
                try {
                    registry.set(registry(activity));
                    oldTicket.set(retain(activity, registry.get(), first, oldPayload));
                    // This deliberately bypasses the app's explicit navigation preparation.
                    web(activity).loadUrl(ROOT + "/replacement");
                } catch (Exception error) { throw new AssertionError(error); }
            });
            awaitTitle(scenario, "replacement-ready");
            assertClosedOnceOffUi(first);
            assertEquals("The replacement main frame fetches once", baselineCalls + 1, calls.get());
            scenario.onActivity(activity -> {
                try {
                    newTicket.set(retain(activity, registry.get(), newer));
                    final var queue = WebActivity.class.getDeclaredMethod("queueRedirectHandoff", WebView.class,
                            RedirectHandoffRegistry.Ticket.class, oldPayload.get().getClass());
                    queue.setAccessible(true);
                    queue.invoke(activity, web(activity), oldTicket.get(), oldPayload.get());
                    assertEquals(RedirectHandoffRegistry.Outcome.REJECT,
                            registry.get().claim(Map.of(RedirectHandoffRegistry.HEADER, oldTicket.get().nonce),
                                    TARGET, true, "GET", SystemClock.uptimeMillis()).outcome);
                    assertTrue("Rejecting old queued work must preserve a newer same-target payload",
                            registry.get().isActive(newTicket.get(), SystemClock.uptimeMillis()));
                    assertEquals(0, newer.closes.get());
                } catch (Exception error) { throw new AssertionError(error); }
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            final long quietDeadline = SystemClock.elapsedRealtime() + 500;
            do {
                scenario.onActivity(activity -> {
                    assertEquals("replacement-ready", web(activity).getTitle());
                    assertEquals(ROOT + "/replacement", web(activity).getUrl());
                });
                assertEquals("Old queued handoff and claim must not fetch", baselineCalls + 1, calls.get());
                SystemClock.sleep(25);
            } while (SystemClock.elapsedRealtime() < quietDeadline);
            scenario.moveToState(Lifecycle.State.DESTROYED);
            assertClosedOnceOffUi(newer);
            assertEquals(1, first.closes.get());
        }
    }

    @SuppressWarnings("unchecked")
    private static RedirectHandoffRegistry<Object> registry(final WebActivity activity) throws Exception {
        final var field = WebActivity.class.getDeclaredField("redirectHandoffs");
        field.setAccessible(true);
        return (RedirectHandoffRegistry<Object>) field.get(activity);
    }
    private RedirectHandoffRegistry.Ticket retain(final WebActivity activity,
                                                  final RedirectHandoffRegistry<Object> registry,
                                                  final TrackingBody body) throws Exception {
        return retain(activity, registry, body, null);
    }
    private RedirectHandoffRegistry.Ticket retain(final WebActivity activity,
                                                  final RedirectHandoffRegistry<Object> registry,
                                                  final TrackingBody body,
                                                  final AtomicReference<Object> retainedPayload) throws Exception {
        final var field = WebActivity.class.getDeclaredField("requestScope");
        field.setAccessible(true);
        final var scope = (ViewerRequestScope) field.get(activity);
        final var work = scope.beginRequest();
        assertNotNull(work);
        final var response = new Response.Builder().request(new Request.Builder().url(TARGET).build())
                .protocol(Protocol.HTTP_1_1).code(200).message("Fixture").body(body).build();
        assertTrue(work.ownResponse(response));
        final var payloadClass = Class.forName(WebActivity.class.getName() + "$RetainedRedirect");
        final var constructor = payloadClass.getDeclaredConstructor(Response.class, ViewerRequestScope.Handle.class,
                boolean.class, long.class, OkHttpClient.class, RedirectCookieNoticeState.Token.class);
        constructor.setAccessible(true);
        final var noticeField = WebActivity.class.getDeclaredField("redirectCookieNotices");
        noticeField.setAccessible(true);
        final var notices = (RedirectCookieNoticeState) noticeField.get(activity);
        final var navigation = notices.requestStarted(web(activity).getUrl(), false, false);
        assertTrue("Synthetic pending response belongs to the visible page", notices.isCurrent(navigation));
        final var payload = constructor.newInstance(response, work, false, 0L, client, navigation);
        if (retainedPayload != null) retainedPayload.set(payload);
        final var ticket = registry.retain(TARGET, payload, SystemClock.uptimeMillis());
        assertNotNull(ticket);
        return ticket;
    }
    private static void assertClosedOnceOffUi(final TrackingBody body) throws Exception {
        assertTrue("Pending response close timed out", body.closed.await(5, TimeUnit.SECONDS));
        assertEquals(1, body.closes.get());
        assertFalse("Owned response cleanup must not run on the UI thread", body.closedOnUi.get());
    }
    private static final class TrackingBody extends ResponseBody {
        final AtomicInteger closes = new AtomicInteger();
        final AtomicBoolean closedOnUi = new AtomicBoolean();
        final CountDownLatch closed = new CountDownLatch(1);
        final BufferedSource source = Okio.buffer(new ForwardingSource(new Buffer().writeUtf8("retained fixture")) {
            @Override public void close() throws IOException {
                closedOnUi.set(Looper.myLooper() == Looper.getMainLooper());
                closes.incrementAndGet();
                try { super.close(); } finally { closed.countDown(); }
            }
        });
        @Override public MediaType contentType() { return MediaType.parse("text/plain; charset=UTF-8"); }
        @Override public long contentLength() { return 16; }
        @Override public BufferedSource source() { return source; }
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void awaitReady(final ActivityScenario<WebActivity> scenario) { awaitTitle(scenario, "lifecycle-ready"); }
    private static void awaitTitle(final ActivityScenario<WebActivity> scenario, final String expected) {
        final var actual = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            scenario.onActivity(activity -> actual.set(((WebView) activity.findViewById(R.id.activity_web_view)).getTitle()));
            if (expected.equals(actual.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(expected, actual.get());
    }
}
