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
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.OkHttpClient;

/** Wire compression/framing through the actual viewer; synthetic SOCKS is not native Tor. */
@RunWith(AndroidJUnit4.class)
public class WebResponseEncodingTest {
    private static final String BODY = "Encoding: žluťoučký café";
    private static final String TYPE = "Content-Type: text/plain; charset=UTF-8\r\n";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field field;
    private OkHttpClient previous;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        field = TorUtils.class.getDeclaredField("httpClientNoTor");
        field.setAccessible(true);
        previous = (OkHttpClient) field.get(null);
    }

    @After public void tearDown() throws Exception {
        if (field != null) field.set(null, previous);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void gzipAndChunkedWireResponsesDeliverDecodedUtf8AndConsistentHeaders() throws Exception {
        try (final var fixture = fixture()) {
            fixture.replyBytes(A, "/encoding/identity", 200, TYPE, BODY.getBytes(StandardCharsets.UTF_8), false);
            fixture.replyBytes(A, "/encoding/gzip", 200, TYPE + "Content-Encoding: gzip\r\n", gzip(), false);
            fixture.replyBytes(A, "/encoding/chunked", 200, TYPE, BODY.getBytes(StandardCharsets.UTF_8), true);
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "encoding-ready");
                    final int before = fixture.receipts().size();
                    xhr(scenario, "/encoding/identity", false, "x.status+'|'+x.responseText");
                    awaitTitle(scenario, "/encoding/identity|200|" + BODY);
                    xhr(scenario, "/encoding/gzip", false,
                            "x.status+'|'+x.responseText+'|'+x.getResponseHeader('Content-Encoding')+'|'+x.getResponseHeader('Content-Length')");
                    // This provider synthesizes 0 for unknown InputStream length. The wire's
                    // compressed length must not survive; the full decoded body is asserted.
                    awaitTitle(scenario, "/encoding/gzip|200|" + BODY + "|null|0");
                    scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                            .evaluateJavascript("(function(){var x=new XMLHttpRequest();x.open('HEAD','/encoding/gzip');"
                                    + "x.onload=function(){document.title='head|'+x.status+'|'+x.responseText+'|'+x.getResponseHeader('Content-Encoding');};"
                                    + "x.send();})()", ignored -> { }));
                    awaitTitle(scenario, "head|200||gzip");
                    xhr(scenario, "/encoding/chunked", false,
                            "x.status+'|'+x.responseText+'|'+x.getResponseHeader('Transfer-Encoding')");
                    awaitTitle(scenario, "/encoding/chunked|200|" + BODY + "|null");
                    final var receipts = fixture.receipts();
                    assertEquals("HEAD", receipts.get(before + 2).method);
                    assertEquals("", receipts.get(before + 2).body);
                    assertEquals("Four XHRs produce four wire requests", before + 4, receipts.size());
                    for (int i = before; i < receipts.size(); i++) {
                        final var receipt = receipts.get(i);
                        assertEquals(i == before + 2 ? "HEAD" : "GET", receipt.method);
                        assertEquals(proxied, receipt.proxied);
                        assertEquals("OkHttp owns the supported compression negotiation", "gzip", receipt.headers.get("accept-encoding"));
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void noContentKeepsRepresentationCodingMetadataWithoutDecodingAnAbsentBody() throws Exception {
        try (final var fixture = fixture()) {
            for (final String coding : new String[]{"gzip", "br"})
                fixture.replyBytes(A, "/encoding/no-content-" + coding, 204,
                        "Content-Encoding: " + coding + "\r\n", new byte[0], false);
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "encoding-ready");
                    for (final String coding : new String[]{"gzip", "br"}) {
                        final int before = fixture.receipts().size();
                        scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                                .evaluateJavascript("(function(){var x=new XMLHttpRequest();x.open('PUT','/encoding/no-content-" + coding + "');"
                                        + "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                                        + "x.onload=function(){document.title='put|'+x.status+'|'+x.responseText+'|'+x.getResponseHeader('Content-Encoding');};"
                                        + "x.send('state=updated');})()", ignored -> { }));
                        awaitTitle(scenario, "put|204||" + coding);
                        final var receipts = fixture.receipts();
                        assertEquals(before + 1, receipts.size());
                        assertEquals("PUT", receipts.get(before).method);
                        assertEquals("state=updated", receipts.get(before).body);
                        assertEquals(proxied, receipts.get(before).proxied);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void unsupportedCodingAndUndecodedRangeGzipFailWithoutBodyMislabeling() throws Exception {
        try (final var fixture = fixture()) {
            fixture.replyBytes(A, "/encoding/br", 200, TYPE + "Content-Encoding: br\r\n",
                    "opaque-coded-body".getBytes(StandardCharsets.UTF_8), false);
            fixture.replyBytes(A, "/encoding/double-gzip", 200, TYPE
                    + "Content-Encoding: gzip\r\nContent-Encoding: gzip\r\n", gzip(gzip()), false);
            fixture.replyBytes(A, "/encoding/range-gzip", 206, TYPE + "Content-Encoding: gzip\r\n", gzip(), false);
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "encoding-ready");
                    final var message = new AtomicReference<String>();
                    scenario.onActivity(activity -> message.set(activity.getString(R.string.web_request_error)));
                    final int before = fixture.receipts().size();
                    xhr(scenario, "/encoding/br", false, "x.status+'|'+x.responseText+'|'+x.getResponseHeader('Cache-Control')");
                    awaitTitle(scenario, "/encoding/br|502|" + message.get() + "|no-store");
                    xhr(scenario, "/encoding/double-gzip", false, "x.status+'|'+x.responseText+'|'+x.getResponseHeader('Cache-Control')");
                    awaitTitle(scenario, "/encoding/double-gzip|502|" + message.get() + "|no-store");
                    xhr(scenario, "/encoding/range-gzip", true, "x.status+'|'+x.responseText+'|'+x.getResponseHeader('Cache-Control')");
                    awaitTitle(scenario, "/encoding/range-gzip|502|" + message.get() + "|no-store");
                    final var receipts = fixture.receipts();
                    assertEquals("Rejected responses must not trigger a retry", before + 3, receipts.size());
                    assertEquals("gzip", receipts.get(before).headers.get("accept-encoding"));
                    assertEquals("bytes=0-999", receipts.get(before + 2).headers.get("range"));
                    assertEquals("Range requests avoid transparent gzip negotiation", "identity",
                            receipts.get(before + 2).headers.get("accept-encoding"));
                    for (final var receipt : receipts.subList(before, receipts.size())) assertEquals(proxied, receipt.proxied);
                }
                fixture.assertHealthy();
            }
        }
    }

    private static RedirectCookieFixture fixture() throws Exception {
        final var fixture = new RedirectCookieFixture();
        fixture.page(A, "/encoding/ready", "<!doctype html><html><head><title>encoding-ready</title>"
                + "<link rel='icon' href='data:,'></head><body>Encoding fixture</body></html>");
        return fixture;
    }
    private static byte[] gzip() throws Exception { return gzip(BODY.getBytes(StandardCharsets.UTF_8)); }
    private static byte[] gzip(final byte[] payload) throws Exception {
        final var bytes = new ByteArrayOutputStream();
        try (final var gzip = new GZIPOutputStream(bytes)) { gzip.write(payload); }
        return bytes.toByteArray();
    }
    private void select(final RedirectCookieFixture fixture, final boolean proxied) throws Exception {
        field.set(null, previous);
        field.set(null, fixture.client(proxied));
    }
    private ActivityScenario<WebActivity> launch(final RedirectCookieFixture fixture) {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/encoding/ready"));
        return ActivityScenario.launch(intent);
    }
    private static void xhr(final ActivityScenario<WebActivity> scenario, final String path,
                            final boolean range, final String expression) {
        scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view)).evaluateJavascript(
                "(function(){var x=new XMLHttpRequest();x.open('GET','" + path + "');"
                        + (range ? "x.setRequestHeader('Range','bytes=0-999');" : "")
                        + "x.onload=function(){document.title='" + path + "|'+(" + expression + ");};"
                        + "x.onerror=function(){document.title='encoding-xhr-error';};x.send();})()", ignored -> { }));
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
