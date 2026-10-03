package crypto.crab.app.purl.ui.web;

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
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Exercises real WebView conversion; protocol-labelled fixtures are not wire HTTP/2 tests. */
@RunWith(AndroidJUnit4.class)
public class WebResponseTest {
    private static final String ROOT = "https://response.purl.invalid";
    private static final String BODY = "Chyba: žluťoučký";
    private Context context;
    private boolean oldTor, oldJs;
    private Field clientField;
    private OkHttpClient oldClient, fixtureClient;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"response.purl.invalid".equals(request.url().host())) throw new IOException("Outside fixture");
            final String path = request.url().encodedPath();
            final boolean xhr = "/xhr".equals(path);
            final boolean error = xhr || "/missing".equals(path);
            final String payload = xhr ? BODY : "<!doctype html><html><head><link rel='icon' href='data:,'>"
                    + "<title>response-" + (error ? "404" : "200") + "</title></head><body>"
                    + "<script>function responseProbe(){var x=new XMLHttpRequest();x.open('GET','/xhr');"
                    + "x.onload=function(){document.title=x.status+'|'+x.getResponseHeader('X-Purl-Fixture')+'|'+x.responseText;};"
                    + "x.onerror=function(){document.title='xhr-failed';};x.send();}</script></body></html>";
            return new Response.Builder().request(request).protocol(Protocol.HTTP_2)
                    .code(error ? 404 : 200).message("")
                    .header("Content-Type", (xhr ? "text/plain" : "text/html") + "; charset=UTF-8")
                    .header("X-Purl-Fixture", "preserved").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse(xhr ? "text/plain; charset=UTF-8" : "text/html; charset=UTF-8"), payload))
                    .build();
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
            scenario.onActivity(activity -> web(activity).evaluateJavascript("responseProbe()", ignored -> { }));
            awaitTitle(scenario, "404|preserved|" + BODY);
        }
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
