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
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.OkHttpClient;

/** Real viewer/inspector requests over bounded direct and synthetic SOCKS transports, not native Tor. */
@RunWith(AndroidJUnit4.class)
public class WebRequestMethodTest {
    @Test public void headAndTextBodiesReachSelectedTransportExactlyOnce() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var field = TorUtils.class.getDeclaredField("httpClientNoTor");
        field.setAccessible(true);
        final var previous = (OkHttpClient) field.get(null);
        try (final var fixture = new RedirectCookieFixture()) {
            fixture.page(A, "/methods", "<!doctype html><html><head><title>methods-ready</title>"
                    + "<link rel='icon' href='data:,'></head><body>Methods</body></html>");
            final String[] methods = {"HEAD", "GET", "POST", "PUT", "POST"};
            final String[] bodies = {"", "", "posted=žluťoučký", "put=fixture", ""};
            for (int i = 0; i < methods.length; i++) fixture.reply(A, "/method-" + i, 200, "", "fixture-body");
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            for (final boolean proxied : new boolean[]{false, true}) {
                // Inject the selected transport while preserving production WebActivity interception.
                field.set(null, fixture.client(proxied));
                final int before = fixture.receipts().size();
                final var intent = new Intent(context, WebActivity.class);
                intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/methods"));
                try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                    awaitTitle(scenario, "methods-ready");
                    for (int i = 0; i < methods.length; i++) {
                        final String path = "/method-" + i;
                        final String expected = "done-" + i + "|200|" + (i == 0 ? "" : "fixture-body");
                        final String send = i < 2 ? "x.send()" : "x.send('" + bodies[i] + "')";
                        final String script = "(function(){var x=new XMLHttpRequest();x.open('" + methods[i]
                                + "','" + path + "');x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                                + "x.onload=function(){document.title='done-" + i + "|'+x.status+'|'+x.responseText;};"
                                + "x.onerror=function(){document.title='method-error';};" + send + ";})()";
                        scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                                .evaluateJavascript(script, ignored -> { }));
                        awaitTitle(scenario, expected);
                    }
                    final var requests = new ArrayList<RedirectCookieFixture.Receipt>();
                    final var observed = fixture.receipts();
                    for (final var receipt : observed.subList(before, observed.size())) {
                        assertEquals("Every fixture request uses the selected transport", proxied, receipt.proxied);
                        if (receipt.path.startsWith("/method-")) requests.add(receipt);
                    }
                    assertEquals("Five XHRs produce five wire receipts, without replay", methods.length, requests.size());
                    for (int i = 0; i < methods.length; i++) {
                        assertEquals("/method-" + i, requests.get(i).path);
                        assertEquals("HEAD must not become GET", methods[i], requests.get(i).method);
                        assertEquals("Preserve inspected text and empty request bodies", bodies[i], requests.get(i).body);
                    }
                    if (proxied) {
                        final int unavailablePort;
                        try (final var reserved = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
                            unavailablePort = reserved.getLocalPort();
                        }
                        field.set(null, fixture.configure(TorUtils.createTorClient(
                                new InetSocketAddress("127.0.0.1", unavailablePort))));
                        final int receiptsBeforeFailure = fixture.receipts().size();
                        final int directBeforeFailure = fixture.directConnections.get();
                        scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                                .evaluateJavascript("(function(){var x=new XMLHttpRequest();x.open('GET','/unavailable');"
                                        + "x.onload=function(){document.title='unavailable|'+x.status;};"
                                        + "x.onerror=function(){document.title='unavailable-xhr-error';};x.send();})()", ignored -> { }));
                        awaitTitle(scenario, "unavailable|502");
                        assertEquals("Unavailable proxy must not fall back to a direct receipt",
                                receiptsBeforeFailure, fixture.receipts().size());
                        assertEquals("Unavailable proxy must not open a direct fixture connection",
                                directBeforeFailure, fixture.directConnections.get());
                    }
                    fixture.assertHealthy();
                }
            }
        } finally {
            field.set(null, previous);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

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
