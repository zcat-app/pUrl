package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Base64;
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
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Real WebView conversion; injected protocol-labelled fixtures are not wire HTTP/2 tests. */
@RunWith(AndroidJUnit4.class)
public class WebResponseTest {
    private static final String ROOT = "https://response.purl.invalid";
    private static final String BODY = "Chyba: žluťoučký";
    private static final String LATIN = "café déjà vu";
    private static final byte[] PNG = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=", Base64.DEFAULT);
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient oldClient, fixtureClient;
    private final AtomicInteger pixelRequests = new AtomicInteger();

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
        oldClient = (OkHttpClient) clientField.get(null);
        fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"response.purl.invalid".equals(request.url().host())) throw new IOException("Outside fixture");
            final String path = request.url().encodedPath();
            if ("/io-error".equals(path)) throw new IOException("Synthetic failure");
            final var response = new Response.Builder().request(request).protocol(Protocol.HTTP_2)
                    .code(200).message("").header("X-Purl-Fixture", "preserved")
                    .header("Cache-Control", "no-store");
            String type = "text/plain; charset=UTF-8";
            byte[] bytes = BODY.getBytes(StandardCharsets.UTF_8);
            if (path.startsWith("/status/")) {
                response.code(Integer.parseInt(path.substring("/status/".length())));
            } else if ("/xhr".equals(path)) {
                response.code(404);
            } else if ("/latin".equals(path)) {
                type = "Text/Plain; CHARSET=\"ISO-8859-1\"";
                bytes = LATIN.getBytes(StandardCharsets.ISO_8859_1);
            } else if ("/invalid-charset".equals(path)) {
                type = "text/plain; charset=";
                bytes = "empty-charset-survives".getBytes(StandardCharsets.UTF_8);
            } else if ("/no-type".equals(path)) {
                type = null;
                bytes = "missing-type-survives".getBytes(StandardCharsets.UTF_8);
            } else if ("/pixel".equals(path)) {
                pixelRequests.incrementAndGet();
                type = "image/png";
                bytes = PNG;
            } else if ("/cache".equals(path)) {
                response.header("Cache-Control", "no-store").addHeader("Cache-Control", "max-age=0");
            } else if ("/conflicting-header".equals(path)) {
                response.addHeader("X-Purl-Singleton", "one").addHeader("X-Purl-Singleton", "two");
            } else if ("/csp".equals(path)) {
                // Both policies must apply. Semicolon-flattening would allow the inline script.
                response.addHeader("Content-Security-Policy", "script-src 'unsafe-inline'; img-src 'none'")
                        .addHeader("Content-Security-Policy", "script-src 'none'; img-src *");
                type = "text/html; charset=UTF-8";
                bytes = ("<!doctype html><html><head><link rel='icon' href='data:,'><title>csp-ready</title></head>"
                        + "<body><script>document.documentElement.setAttribute('data-script-ran','yes');</script>"
                        + "<img id='blocked' src='/pixel'></body></html>").getBytes(StandardCharsets.UTF_8);
            } else if ("/ok".equals(path) || "/missing".equals(path)) {
                final boolean error = "/missing".equals(path);
                response.code(error ? 404 : 200);
                type = "text/html; charset=UTF-8";
                bytes = ("<!doctype html><html><head><link rel='icon' href='data:,'><title>response-"
                        + (error ? "404" : "200") + "</title></head><body>Fixture</body></html>")
                        .getBytes(StandardCharsets.UTF_8);
            } else {
                throw new IOException("Unknown fixture route");
            }
            if (type != null) response.header("Content-Type", type);
            // Raw bytes and header are independent: malformed/missing MIME must reach the adapter intact.
            return response.body(ResponseBody.create(null, bytes)).build();
        }).build();
        clientField.set(null, fixtureClient);
    }

    @After public void tearDown() throws Exception {
        if (clientField != null) clientField.set(null, oldClient);
        if (fixtureClient != null) {
            fixtureClient.dispatcher().cancelAll();
            fixtureClient.connectionPool().evictAll();
            fixtureClient.dispatcher().executorService().shutdownNow();
        }
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void missingPhraseRendersSuccessAndErrorPagesWithScriptsOff() {
        for (final String path : new String[]{"/ok", "/missing"}) {
            try (final var scenario = launch(path)) {
                awaitTitle(scenario, path.equals("/ok") ? "response-200" : "response-404");
                scenario.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            }
        }
    }

    @Test public void missingPhrasePreservesXhrErrorStatusHeaderAndUtf8Body() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/ok")) {
            awaitTitle(scenario, "response-200");
            xhr(scenario, "/xhr", "x.status+'|'+x.getResponseHeader('X-Purl-Fixture')+'|'+x.responseText");
            awaitTitle(scenario, "404|preserved|" + BODY);
        }
    }

    @Test public void extensionStatusesRemainVisibleAndUnrepresentableOrFailedResponsesAre502() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/ok")) {
            awaitTitle(scenario, "response-200");
            for (final int status : new int[]{299, 499, 599}) {
                xhr(scenario, "/status/" + status, "x.status+'|'+x.responseText");
                awaitTitle(scenario, status + "|" + BODY);
            }
            final var failureBody = new AtomicReference<String>();
            scenario.onActivity(activity -> failureBody.set(activity.getString(R.string.web_request_error)));
            for (final String path : new String[]{"/status/302", "/status/304", "/io-error", "/conflicting-header"}) {
                // Include the route to ensure each asynchronous assertion observes this request.
                xhr(scenario, path, "'" + path + "|'+x.status+'|'+x.getResponseHeader('Cache-Control')+'|'"
                        + "+x.getResponseHeader('Content-Type')+'|'+x.responseText");
                awaitTitle(scenario, path + "|502|no-store|text/plain|" + failureBody.get());
            }
        }
    }

    @Test public void mimeParsingKeepsLatinBytesAndSurvivesEmptyCharsetAndAbsentType() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/ok")) {
            awaitTitle(scenario, "response-200");
            xhr(scenario, "/latin", "x.status+'|'+x.responseText");
            awaitTitle(scenario, "200|" + LATIN);
            xhr(scenario, "/invalid-charset", "x.status+'|'+x.responseText");
            awaitTitle(scenario, "200|empty-charset-survives");
            xhr(scenario, "/no-type", "x.status+'|'+x.responseText");
            awaitTitle(scenario, "200|missing-type-survives");
            evaluate(scenario, "var image=new Image();image.onload=function(){document.title='image|'+image.naturalWidth+'|'+image.naturalHeight;};"
                    + "image.onerror=function(){document.title='image-failed';};image.src='/pixel';document.body.appendChild(image);");
            awaitTitle(scenario, "image|1|1");
            xhr(scenario, "/pixel", "x.status+'|'+x.getResponseHeader('Content-Type')");
            awaitTitle(scenario, "200|image/png");
        }
    }

    @Test public void repeatedCacheDirectivesAreCommaJoined() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/ok")) {
            awaitTitle(scenario, "response-200");
            xhr(scenario, "/cache", "x.status+'|'+x.getResponseHeader('Cache-Control')");
            awaitTitle(scenario, "200|no-store, max-age=0");
        }
    }

    @Test public void repeatedCspPoliciesBothRestrictTheDocument() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/csp")) {
            awaitTitle(scenario, "csp-ready");
            final var actual = new AtomicReference<String>();
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            do {
                actual.set(evaluateResult(scenario, "document.readyState"));
                if ("\"complete\"".equals(actual.get())) break;
                SystemClock.sleep(50);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals("\"complete\"", actual.get());
            assertEquals("null", evaluateResult(scenario, "document.documentElement.getAttribute('data-script-ran')"));
            assertEquals("true", evaluateResult(scenario, "document.getElementById('blocked').complete && document.getElementById('blocked').naturalWidth===0"));
            assertEquals("The image policy must prevent fetching the fixture", 0, pixelRequests.get());
        }
    }

    private static void xhr(final ActivityScenario<WebActivity> scenario, final String path, final String result) {
        evaluate(scenario, "(function(){var x=new XMLHttpRequest();x.open('GET','" + path + "');"
                + "x.onload=function(){document.title=" + result + ";};"
                + "x.onerror=function(){document.title='xhr-failed';};x.send();})()");
    }
    private static void evaluate(final ActivityScenario<WebActivity> scenario, final String script) {
        scenario.onActivity(activity -> web(activity).evaluateJavascript(script, ignored -> { }));
    }
    private static String evaluateResult(final ActivityScenario<WebActivity> scenario, final String script) throws Exception {
        final var value = new AtomicReference<String>();
        final var done = new CountDownLatch(1);
        scenario.onActivity(activity -> web(activity).evaluateJavascript(script, result -> { value.set(result); done.countDown(); }));
        if (!done.await(5, TimeUnit.SECONDS)) {
            // WebView drops a pending reply when the frame commits a new document first; the
            // renderer stays responsive. Polling callers retry; value callers fail on null.
            android.util.Log.w("PurlTest", "JavaScript reply lost across a navigation; continuing");
            return null;
        }
        return value.get();
    }
    private ActivityScenario<WebActivity> launch(final String path) {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, ROOT + path);
        return ActivityScenario.launch(intent);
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
