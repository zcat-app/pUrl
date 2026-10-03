package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.Call;
import okhttp3.EventListener;
import okhttp3.OkHttpClient;

/** Renderer navigation cancellation over real local TLS; synthetic SOCKS is not native Tor. */
@RunWith(AndroidJUnit4.class)
public class RedirectReplacementTest {
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient oldClient;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
    }

    @After public void tearDown() throws Exception {
        if (clientField != null) clientField.set(null, oldClient);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void laterFormNavigationCancelsEarlierHeldPostAndPreventsItsRedirectHandoff() throws Exception {
        for (final boolean proxied : new boolean[]{false, true}) {
            try (final var fixture = new RedirectCookieFixture()) {
                fixture.page(A, "/replacement/forms", html("two-forms-ready",
                        form("first", "/replacement/first", "first") + form("second", "/replacement/second", "second")));
                fixture.redirect(A, "/replacement/first", 303, fixture.url(A, "/replacement/stale"));
                fixture.page(A, "/replacement/stale", html("stale-page-must-not-render", "Stale"));
                fixture.redirect(A, "/replacement/second", 303, fixture.url(A, "/replacement/newer"));
                fixture.page(A, "/replacement/newer", html("newer-page", "Newer"));
                final var firstCall = new AtomicReference<Call>();
                final var firstFinished = new CountDownLatch(1);
                final var gate = fixture.holdResponse(A, "/replacement/first",
                        () -> firstCall.get() != null && firstCall.get().isCanceled());
                final var listener = new EventListener() {
                    @Override public void callStart(final Call call) {
                        if ("/replacement/first".equals(call.request().url().encodedPath())) firstCall.set(call);
                    }
                    @Override public void callEnd(final Call call) {
                        if (call == firstCall.get()) firstFinished.countDown();
                    }
                    @Override public void callFailed(final Call call, final IOException failure) {
                        if (call == firstCall.get()) firstFinished.countDown();
                    }
                };
                clientField.set(null, oldClient);
                final var selected = fixture.client(proxied).newBuilder().eventListener(listener)
                        // Longer than the response gate: timeout cancellation cannot satisfy this test.
                        .callTimeout(30, TimeUnit.SECONDS).build();
                clientField.set(null, selected);
                final var intent = new Intent(context, WebActivity.class);
                intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/replacement/forms"));
                try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                    awaitTitle(scenario, "two-forms-ready");
                    submit(scenario, "first");
                    assertTrue("First POST did not reach its response gate", gate.entered.await(5, TimeUnit.SECONDS));
                    assertNotNull(firstCall.get());
                    assertFalse("First request must still be pending before replacement", firstCall.get().isCanceled());
                    // No first-response headers exist yet, so the original form DOM remains.
                    submit(scenario, "second");
                    awaitTitle(scenario, "newer-page");
                    gate.release.countDown();
                    assertTrue("Held fixture response did not finish", gate.finished.await(5, TimeUnit.SECONDS));
                    assertTrue("First call did not reach a terminal event", firstFinished.await(5, TimeUnit.SECONDS));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    final long quietDeadline = SystemClock.elapsedRealtime() + 750;
                    do {
                        scenario.onActivity(activity -> {
                            assertEquals("Late first response replaced the newer document", "newer-page", web(activity).getTitle());
                            assertEquals(fixture.url(A, "/replacement/newer"), web(activity).getUrl());
                        });
                        SystemClock.sleep(25);
                    } while (SystemClock.elapsedRealtime() < quietDeadline);
                    assertTrue("Renderer replacement must cancel the old OkHttp call", firstCall.get().isCanceled());
                    assertTrue("Cancellation must precede release of the held response", gate.skippedCanceledReply);
                    final var endpoints = new ArrayList<RedirectCookieFixture.Receipt>();
                    for (final var receipt : fixture.receipts()) {
                        assertEquals("Every receipt follows selected transport: " + receipt, proxied, receipt.proxied);
                        for (final var header : receipt.headers.keySet())
                            assertFalse("Internal handoff marker reached the wire", header.startsWith("x-purl-"));
                        if ("/favicon.ico".equals(receipt.path)) {
                            assertEquals("GET", receipt.method);
                            assertEquals("", receipt.body);
                        } else endpoints.add(receipt);
                    }
                    assertEquals("Initial page, two POSTs and only the newer final GET: " + endpoints, 4, endpoints.size());
                    assertRequest(endpoints.get(0), "/replacement/forms", "GET", "");
                    assertRequest(endpoints.get(1), "/replacement/first", "POST", "value=first");
                    assertRequest(endpoints.get(2), "/replacement/second", "POST", "value=second");
                    assertRequest(endpoints.get(3), "/replacement/newer", "GET", "");
                    if (proxied) assertEquals(0, fixture.directConnections.get());
                    fixture.assertHealthy();
                } finally {
                    gate.release.countDown();
                }
            }
        }
    }

    private static String form(final String id, final String path, final String value) {
        return "<form id='" + id + "' method='POST' action='" + path + "'>"
                + "<input name='value' value='" + value + "'><button type='submit'>Submit</button></form>";
    }
    private static String html(final String title, final String body) {
        return "<!doctype html><html><head><title>" + title + "</title><link rel='icon' href='data:,'></head><body>" + body + "</body></html>";
    }
    private static void assertRequest(final RedirectCookieFixture.Receipt receipt, final String path,
                                      final String method, final String body) {
        assertEquals(path, receipt.path);
        assertEquals(method, receipt.method);
        assertEquals(body, receipt.body);
    }
    private static void submit(final ActivityScenario<WebActivity> scenario, final String id) {
        scenario.onActivity(activity -> web(activity).evaluateJavascript(
                "document.getElementById('" + id + "').requestSubmit()", ignored -> { }));
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void awaitTitle(final ActivityScenario<WebActivity> scenario, final String expected) {
        final var actual = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            scenario.onActivity(activity -> actual.set(web(activity).getTitle()));
            if (expected.equals(actual.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(expected, actual.get());
    }
}
