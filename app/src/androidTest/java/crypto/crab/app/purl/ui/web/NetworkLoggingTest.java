package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

@RunWith(AndroidJUnit4.class)
public class NetworkLoggingTest {
    private final String secret = "purl-private-" + UUID.randomUUID();
    private Context context;
    private boolean previousJavaScript;
    private boolean previousTor;
    private Field directField;
    private Field torField;
    private OkHttpClient previousDirect;
    private OkHttpClient previousTorClient;

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        directField = clientField("httpClientNoTor");
        torField = clientField("httpClientWithTor");
        previousDirect = (OkHttpClient) directField.get(null);
        previousTorClient = (OkHttpClient) torField.get(null);
        // Construct both production configurations; no Tor service or network is needed.
        TorUtils.createHttpClientsInThread(true);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
    }

    @After
    public void tearDown() throws Exception {
        directField.set(null, previousDirect);
        torField.set(null, previousTorClient);
        SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
        SharedPreferencesUtils.setAppUseTor(context, previousTor);
    }

    @Test
    public void directAndTorClientsDoNotLogRequestOrResponseSecrets() throws Exception {
        for (boolean withTor : new boolean[]{false, true}) {
            final var actual = TorUtils.getHttpClient(withTor);
            if (withTor) {
                assertEquals(Proxy.Type.SOCKS, actual.proxy().type());
            } else {
                assertNull(actual.proxy());
            }
            final var received = new AtomicReference<String>();
            // Append to the real client: any production logging interceptor still runs.
            final var client = actual.newBuilder().addInterceptor(chain -> {
                final var buffer = new Buffer();
                chain.request().body().writeTo(buffer);
                received.set(buffer.readUtf8());
                assertEquals(secret + "-auth", chain.request().header("Authorization"));
                assertEquals(secret + "-cookie", chain.request().header("Cookie"));
                return response(chain.request(), secret + "-response");
            }).build();
            final var request = new Request.Builder().url("https://purl.invalid/?token=" + secret)
                    .header("Authorization", secret + "-auth").header("Cookie", secret + "-cookie")
                    .post(RequestBody.create(MediaType.parse("text/plain"), secret + "-body")).build();
            try (final var result = client.newCall(request).execute()) {
                assertEquals(secret + "-response", result.body().string());
                assertEquals(secret + "-response-cookie", result.header("Set-Cookie"));
            }
            assertEquals(secret + "-body", received.get());
        }
        assertNoSecretInLogcat();
    }

    @Test
    public void viewerKeepsInspectionWithoutLoggingPagesLocalRequestsOrErrors() throws Exception {
        final var receivedBody = new AtomicReference<String>();
        final var html = "<!doctype html><link rel='icon' href='data:,'><title>fixture-ready</title><script>"
                + "function sendFixture(){var x=new XMLHttpRequest();x.open('POST','/body');"
                + "x.onload=function(){document.title='post-complete'};"
                + "x.setRequestHeader('Content-Type','text/plain');x.send('" + secret + "-post');}"
                + "</script>" + secret + "-html";
        directField.set(null, TorUtils.getHttpClient(false).newBuilder().addInterceptor(chain -> {
            if (!"purl.invalid".equals(chain.request().url().host())) {
                throw new java.io.IOException("Unexpected fixture destination");
            }
            if (chain.request().url().encodedPath().equals("/failure")) {
                throw new AssertionError(secret + "-error");
            }
            if ("POST".equals(chain.request().method())) {
                final var buffer = new Buffer();
                chain.request().body().writeTo(buffer);
                receivedBody.set(buffer.readUtf8());
            }
            return response(chain.request(), html);
        }).build());
        final var intent = new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "https://purl.invalid/fixture?token=" + secret);
        try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
            awaitTitle(scenario, "fixture-ready");
            scenario.onActivity(activity -> {
                activity.findViewById(R.id.advanced).performClick();
                final TextView requestUrl = activity.findViewById(R.id.request_url);
                assertTrue("In-app request inspection lost the URL", requestUrl.getText().toString().contains(secret));
                webView(activity).evaluateJavascript("sendFixture()", value -> { });
            });
            awaitTitle(scenario, "post-complete");
            assertEquals(secret + "-post", receivedBody.get());
            // Exercise the actual inspector dispatch and application branches without I/O.
            scenario.onActivity(activity -> {
                final var view = webView(activity);
                assertNotNull(view.getWebViewClient().shouldInterceptRequest(view,
                        resource("file:///" + secret + ".mht")));
                assertNotNull(view.getWebViewClient().shouldInterceptRequest(view,
                        resource("context://" + secret)));
                assertNotNull(view.getWebViewClient().shouldInterceptRequest(view,
                        resource("https://purl.invalid/failure?token=" + secret)));
            });
            assertNoSecretInLogcat();
        }
    }

    private Response response(Request request, String body) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                .header("Cache-Control", "no-store").header("Set-Cookie", secret + "-response-cookie")
                .header("X-Fixture", secret + "-response-header")
                .body(ResponseBody.create(MediaType.parse("text/html"), body)).build();
    }

    private WebResourceRequest resource(String url) {
        return new WebResourceRequest() {
            public Uri getUrl() { return Uri.parse(url); }
            public boolean isForMainFrame() { return false; }
            public boolean isRedirect() { return false; }
            public boolean hasGesture() { return false; }
            public String getMethod() { return "GET"; }
            public Map<String, String> getRequestHeaders() {
                return Collections.singletonMap("Cookie", secret + "-local-cookie");
            }
        };
    }

    private void assertNoSecretInLogcat() throws Exception {
        final var marker = "capture-control-" + UUID.randomUUID();
        Log.i("PurlLoggingTest", marker);
        String logs = "";
        final var deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) {
            final var descriptor = InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .executeShellCommand("logcat -d -v brief --pid=" + android.os.Process.myPid());
            try (final var input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
                 final var output = new java.io.ByteArrayOutputStream()) {
                final var buffer = new byte[8192];
                int size;
                while ((size = input.read(buffer)) != -1) { output.write(buffer, 0, size); }
                logs = output.toString(StandardCharsets.UTF_8.name());
            }
            if (logs.contains(marker)) { break; }
            SystemClock.sleep(50);
        }
        assertTrue("Logcat capture did not include its control marker", logs.contains(marker));
        assertFalse("Synthetic network secret appeared in app Logcat", logs.contains(secret));
    }

    private static Field clientField(String name) throws Exception {
        final var field = TorUtils.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static WebView webView(WebActivity activity) {
        return activity.findViewById(R.id.activity_web_view);
    }

    private static void awaitTitle(ActivityScenario<WebActivity> scenario, String expected) {
        final var ready = new AtomicBoolean();
        final var deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final WebView view = webView(activity);
                ready.set(view != null && expected.equals(view.getTitle()) && view.getProgress() == 100);
            });
            if (ready.get()) { return; }
            SystemClock.sleep(50);
        }
        fail("Fixture did not finish: " + expected);
    }
}
