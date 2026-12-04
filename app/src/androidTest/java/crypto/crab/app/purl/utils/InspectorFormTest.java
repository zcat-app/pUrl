package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.OkHttpClient;

/** Production inspector regression; synthetic SOCKS is not native Tor verification. */
@RunWith(AndroidJUnit4.class)
public class InspectorFormTest {
    private static final String EXPECTED_BODY = "value=fixture-post&empty=&repeat=first&repeat=second";

    @Test public void submitEventOmitsUnnamedControlsWithoutChangingTheForm() throws Exception {
        submitForm("requestSubmit", 1);
    }

    @Test public void programmaticSubmitOmitsUnnamedControlsWithoutChangingTheForm() throws Exception {
        submitForm("submit", 0);
    }

    private static void submitForm(final String submissionMethod, final int expectedEvents) throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        final var previous = (OkHttpClient) clientField.get(null);
        try (final var fixture = new RedirectCookieFixture()) {
            fixture.page(A, "/form", "<!doctype html><html><head><title>form-initializing</title>"
                    + "<link rel='icon' href='data:,'></head><body>"
                    + "<form id='form' method='POST' action='/submitted'>"
                    + "<input name='value' value='fixture-post'>"
                    + "<input id='unnamed' value='unnamed-must-not-send'>"
                    + "<input name='' value='empty-name-must-not-send'>"
                    + "<input name='empty' value=''>"
                    + "<input name='repeat' value='first'>"
                    + "<input name='repeat' value='second'>"
                    + "<button type='submit'>Submit</button></form>"
                    + "<script>window.formSubmitEvents=0;"
                    + "document.getElementById('form').addEventListener('submit',function(){"
                    + "window.formSubmitEvents++;});document.title='form-ready';</script></body></html>");
            fixture.page(A, "/submitted", "<!doctype html><html><head><title>form-complete</title>"
                    + "<link rel='icon' href='data:,'></head><body>Submitted</body></html>");
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            for (final boolean proxied : new boolean[]{false, true}) {
                // Keep real WebActivity interception while choosing a bounded fixture transport.
                // Tor startup, consent and browser-wide containment are separate checks.
                clientField.set(null, fixture.client(proxied));
                final int before = fixture.receipts().size();
                final var intent = new Intent(context, WebActivity.class);
                intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/form"));
                try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                    awaitTitle(scenario, "form-ready");
                    final var result = new AtomicReference<String>();
                    final var evaluated = new CountDownLatch(1);
                    // Both submission paths synchronously run the recorder. Check the same DOM
                    // immediately afterward, before the destination document replaces it.
                    final var script = "(function(){var form=document.getElementById('form');"
                            + "var controls=Array.from(form.elements);var html=form.outerHTML;"
                            + "var initial=controls.length===7 && controls[1].name===''"
                            + " && controls[2].name==='' && controls[6].name==='';"
                            + "form." + submissionMethod + "();"
                            + "return initial && form.outerHTML===html"
                            + " && controls.every(function(control,index){return form.elements[index]===control;})"
                            + " && window.formSubmitEvents===" + expectedEvents + ";})()";
                    scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                            .evaluateJavascript(script, value -> { result.set(value); evaluated.countDown(); }));
                    assertTrue("Submission JavaScript callback timed out", evaluated.await(5, TimeUnit.SECONDS));
                    assertEquals("Recorder must preserve controls/DOM and the submission event semantics",
                            "true", result.get());
                    awaitTitle(scenario, "form-complete");
                    SystemClock.sleep(300);
                    final var posts = new ArrayList<RedirectCookieFixture.Receipt>();
                    final var observed = fixture.receipts();
                    for (final var receipt : observed.subList(before, observed.size())) {
                        assertEquals("Fixture requests use the selected transport", proxied, receipt.proxied);
                        if (receipt.method.equals("POST")) posts.add(receipt);
                    }
                    assertEquals("One user submission must produce one POST, without replay", 1, posts.size());
                    assertEquals("/submitted", posts.get(0).path);
                    assertEquals("Omit unnamed controls, preserve named empty values and duplicate order",
                            EXPECTED_BODY, posts.get(0).body);
                    fixture.assertHealthy();
                }
            }
        } finally {
            clientField.set(null, previous);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static void awaitTitle(final ActivityScenario<WebActivity> scenario, final String expected) {
        final var matched = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            scenario.onActivity(activity -> matched.set(expected.equals(
                    ((WebView) activity.findViewById(R.id.activity_web_view)).getTitle())));
            if (matched.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Viewer did not reach fixture title: " + expected);
    }
}
