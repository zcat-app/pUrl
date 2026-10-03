package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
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
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

@RunWith(AndroidJUnit4.class)
public class WebActivityJavaScriptTest {
    private static final String FIXTURE_URL = "https://purl.invalid/fixture";
    private static final String BLOCKED_TITLE = "script-blocked";
    private static final String EXECUTED_TITLE = "script-executed";
    private static final String POST_BODY = "fixture=value";
    private static final String HTML = "<!doctype html><html><head><title>script-blocked</title>"
            + "</head><body><script>document.title='script-executed';"
            + "function sendFixture(){var x=new XMLHttpRequest();x.open('POST','/body');"
            + "x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');"
            + "x.send('fixture=value');}</script>Fixture</body></html>";

    private Context context;
    private boolean previousJavaScript;
    private boolean previousTor;
    private boolean previousSafeBrowsing;
    private Field clientField;
    private OkHttpClient previousClient;
    private final AtomicInteger pageRequests = new AtomicInteger();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private final CountDownLatch postReceived = new CountDownLatch(1);

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        previousClient = (OkHttpClient) clientField.get(null);
        // Exercise the real WebView/adapter without contacting a network destination.
        clientField.set(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"purl.invalid".equals(request.url().host())) {
                throw new java.io.IOException("Unexpected fixture destination");
            }
            if ("POST".equals(request.method())) {
                final var buffer = new Buffer();
                if (request.body() != null) {
                    request.body().writeTo(buffer);
                }
                receivedBody.set(buffer.readUtf8());
                postReceived.countDown();
            }
            var responseHtml = HTML;
            if ("/fixture".equals(request.url().encodedPath())) {
                final var documentId = pageRequests.incrementAndGet();
                responseHtml = HTML.replace(BLOCKED_TITLE, BLOCKED_TITLE + "-" + documentId)
                        .replace(EXECUTED_TITLE, EXECUTED_TITLE + "-" + documentId);
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                    .header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), responseHtml)).build();
        }).build());
    }

    @After
    public void tearDown() throws Exception {
        if (clientField != null) {
            clientField.set(null, previousClient);
        }
        SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
        SharedPreferencesUtils.setAppUseTor(context, previousTor);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
    }

    @Test
    public void javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation() {
        try (final var scenario = launchViewer()) {
            scenario.onActivity(activity -> assertFalse("JavaScript-off was overridden during setup",
                    webView(activity).getSettings().getJavaScriptEnabled()));
            awaitPage(scenario, BLOCKED_TITLE, 1);
            scenario.onActivity(activity -> {
                assertFalse("JavaScript-off was overridden during setup",
                        webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getDomStorageEnabled());
                assertEquals(SharedPreferencesUtils.isAppUseSafeBrowsing(context),
                        webView(activity).getSettings().getSafeBrowsingEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
            final var beforeReload = pageRequests.get();
            scenario.onActivity(activity -> activity.findViewById(R.id.action_reload).performClick());
            awaitPage(scenario, BLOCKED_TITLE, beforeReload + 1);
            final var beforeRecreation = pageRequests.get();
            scenario.recreate();
            SystemClock.sleep(250);
            assertEquals("Recreation must not automatically replay navigation", beforeRecreation, pageRequests.get());
            scenario.onActivity(activity -> activity.findViewById(R.id.tor_load_page).performClick());
            awaitPage(scenario, BLOCKED_TITLE, beforeRecreation + 1);
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
        }
    }

    @Test
    public void javascriptOffIsReappliedWhenViewerResumes() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer()) {
            awaitPage(scenario, EXECUTED_TITLE, 1);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var beforeResume = pageRequests.get();
            scenario.moveToState(Lifecycle.State.RESUMED);
            SystemClock.sleep(250);
            assertEquals("Resume must apply settings without reloading", beforeResume, pageRequests.get());
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getSafeBrowsingEnabled());
            });
            scenario.onActivity(activity -> activity.findViewById(R.id.action_reload).performClick());
            awaitPage(scenario, BLOCKED_TITLE, beforeResume + 1);
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getSafeBrowsingEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
        }
    }

    @Test
    public void javascriptOnExecutesScriptsAndPreservesPostBodyInspection() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer()) {
            awaitPage(scenario, EXECUTED_TITLE, 1);
            scenario.onActivity(activity -> {
                assertTrue(webView(activity).getSettings().getJavaScriptEnabled());
                assertTrue(webView(activity).getSettings().getDomStorageEnabled());
                assertInspectionNotice(activity, View.GONE);
                webView(activity).evaluateJavascript("sendFixture()", value -> { });
            });
            assertTrue("Inspected POST did not reach the adapter", postReceived.await(15, TimeUnit.SECONDS));
            assertEquals("Inspector must preserve the request body", POST_BODY, receivedBody.get());
        }
    }

    private ActivityScenario<WebActivity> launchViewer() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, FIXTURE_URL);
        return ActivityScenario.launch(intent);
    }

    private static WebView webView(final WebActivity activity) {
        return activity.findViewById(R.id.activity_web_view);
    }

    private static void assertInspectionNotice(final WebActivity activity, final int visibility) {
        final TextView notice = activity.findViewById(R.id.request_body_inspection_notice);
        assertEquals(visibility, notice.getVisibility());
        assertEquals(activity.getString(R.string.request_body_inspection_unavailable), notice.getText().toString());
    }

    private void awaitPage(final ActivityScenario<WebActivity> scenario,
                           final String expectedTitle, final int minimumRequests) {
        final var finished = new AtomicBoolean();
        final var title = new AtomicReference<String>();
        final var expectedDocumentTitle = new AtomicReference<String>();
        final var deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> {
                title.set(webView(activity).getTitle());
                expectedDocumentTitle.set(expectedTitle + "-" + pageRequests.get());
                finished.set(webView(activity).getVisibility() == View.VISIBLE
                        && webView(activity).getProgress() == 100
                        && expectedDocumentTitle.get().equals(title.get()) && pageRequests.get() >= minimumRequests);
            });
            if (finished.get()) {
                return;
            }
            SystemClock.sleep(50);
        }
        assertEquals("Controlled page produced the wrong script-execution result", expectedDocumentTitle.get(), title.get());
        assertTrue("Controlled page did not finish through the HTTP adapter", finished.get());
    }
}
