package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

/** Production viewer checks over local TLS and synthetic SOCKS; no native Tor/privacy claim. */
@RunWith(AndroidJUnit4.class)
public class RedirectIdentityTest {
    private static final String FORM_BODY = "value=fixture-post&empty=&repeat=first&repeat=second";
    private Context context;
    private boolean oldTor, oldJs, oldSafe, oldAccept;
    private Field clientField;
    private OkHttpClient oldClient;
    private final List<String[]> cookieCleanup = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        oldAccept = CookieManager.getInstance().acceptCookie();
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> CookieManager.getInstance().setAcceptCookie(true));
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
    }

    @After public void tearDown() throws Exception {
        try {
            for (final var cookie : cookieCleanup) setCookie(cookie[0], cookie[1]);
        } finally {
            if (clientField != null) clientField.set(null, oldClient);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> CookieManager.getInstance().setAcceptCookie(oldAccept));
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    @Test public void finalGetUsesFinalIdentityRelativeAssetsCspAndExplicitReloadWithoutCarrierRefetch() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                for (final boolean crossOrigin : new boolean[]{false, true}) {
                    final String host = crossOrigin ? B : A;
                    final String other = crossOrigin ? A : B;
                    final String start = "/p025/start/" + crossOrigin;
                    final String path = "/p025/landing/" + crossOrigin + "/page";
                    final String asset = "/p025/landing/" + crossOrigin + "/asset";
                    final String target = fixture.url(host, path);
                    final String cookieName = "p025_destination_" + proxied + "_" + crossOrigin;
                    seedCookie(target, cookieName + "=secret; Path=/p025/landing/; Secure", cookieName);
                    fixture.redirect(A, start, 302, target);
                    final String destination = html("identity-final", "<div id='message'>destination-žluťoučký</div>"
                            + "<script>document.documentElement.setAttribute('data-script-ran','yes');</script>"
                            + "<img src='asset'><img id='forbidden' src='" + fixture.url(other, "/p025/forbidden") + "'>");
                    final String policy = "Content-Security-Policy: script-src 'none'; img-src 'self'\r\n";
                    if (crossOrigin) {
                        fixture.replyBytes(host, path, 404, policy + "Content-Encoding: gzip\r\n", gzip(destination), false);
                    } else fixture.reply(host, path, 200, policy, destination);
                    fixture.page(host, asset, "asset");
                    final int before = fixture.receipts().size();
                    final int directBefore = fixture.directConnections.get();
                    try (final var scenario = launch(fixture.url(A, start))) {
                        awaitTitle(scenario, "identity-final");
                        awaitTrue(scenario, "document.readyState==='complete'");
                        assertIdentity(scenario, target);
                        assertEquals("destination-žluťoučký", evaluateString(scenario, "document.getElementById('message').textContent"));
                        assertEquals("null", evaluate(scenario, "document.documentElement.getAttribute('data-script-ran')"));
                        assertEquals("true", evaluate(scenario, "document.getElementById('forbidden').complete && document.getElementById('forbidden').naturalWidth===0"));
                        final var receipts = since(fixture, before, proxied);
                        assertEquals("Original GET, followed GET and relative asset only; synthetic receipts=" + receipts, 3, receipts.size());
                        assertReceipt(receipts.get(0), A, start, "GET", "", proxied);
                        assertReceipt(receipts.get(1), host, path, "GET", "", proxied);
                        assertReceipt(receipts.get(2), host, asset, "GET", "", proxied);
                        assertFalse("Internal carrier must not add destination-only cookie authority",
                                String.valueOf(receipts.get(1).cookie).contains(cookieName + "="));
                        assertNoMarkers(receipts);
                        // Exercise the actual provider callback with a reserved target and no
                        // internal marker. This is an ambient load, not the app's authorized reload.
                        final String message = unsupportedMessage(scenario);
                        final int rejectedBefore = fixture.receipts().size();
                        BoundedActivityAction.onActivity(scenario, activity -> web(activity).loadUrl(target));
                        awaitTrue(scenario, "document.body && document.body.textContent.indexOf(" + JSONObject.quote(message) + ")!==-1");
                        assertEquals("Missing-marker navigation must not refetch the retained target; synthetic receipts=" + fixture.receipts(),
                                0, since(fixture, rejectedBefore, proxied).size());
                        // Main-document DOM has no status API; a renderer XHR independently
                        // verifies the same reserved-target rejection's visible HTTP status.
                        evaluate(scenario, "(function(){var x=new XMLHttpRequest();x.open('GET'," + JSONObject.quote(target) + ");"
                                + "x.onload=function(){document.title='missing-marker|'+x.status+'|'+x.responseText;};"
                                + "x.onerror=function(){document.title='missing-marker-xhr-error';};x.send();})()");
                        awaitTitle(scenario, "missing-marker|502|" + message);
                        assertEquals("Missing-marker XHR must not refetch either; synthetic receipts=" + fixture.receipts(),
                                0, since(fixture, rejectedBefore, proxied).size());
                        // Change the served title so a stale title cannot satisfy the reload assertion.
                        fixture.page(host, path, html("explicit-reload-final", "Reloaded final GET"));
                        final int reloadBefore = fixture.receipts().size();
                        BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.action_reload).performClick());
                        awaitTitle(scenario, "explicit-reload-final");
                        assertIdentity(scenario, target);
                        final var reload = since(fixture, reloadBefore, proxied);
                        assertEquals("Explicit app reload fetches final GET once; synthetic receipts=" + reload, 1, reload.size());
                        assertReceipt(reload.get(0), host, path, "GET", "", proxied);
                        assertNoMarkers(reload);
                    }
                    if (proxied) assertEquals("SOCKS cases open no direct fixture connection", directBefore, fixture.directConnections.get());
                    fixture.assertHealthy();
                }
            }
        }
    }

    @Test public void reservedSelfRevisitKeepsOwnedRefusalWithoutSyntheticHttpOrRefetch() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            select(fixture, false);
            final String start = "/p052/refusal/start", path = "/p052/refusal/final";
            final String target = fixture.url(A, path);
            fixture.redirect(A, start, 302, target);
            fixture.page(A, path, html("p052-retained-ready", "<a id='self' href='" + target + "'>Revisit</a>"));
            try (final var scenario = launch(fixture.url(A, start));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitTitle(scenario, "p052-retained-ready");
                awaitPageSummary(scenario, R.string.viewer_page_loaded);
                assertIdentity(scenario, target);
                assertTwoHopGet(since(fixture, 0, false), start, path, false);
                final int before = fixture.receipts().size();
                // A real DOM link uses the provider's unmarked navigation path.
                evaluate(scenario, "document.getElementById('self').click()");
                final String refusal = unsupportedMessage(scenario);
                awaitTrue(scenario, "document.body && document.body.textContent.indexOf(" + JSONObject.quote(refusal) + ")!==-1");
                awaitPageSummary(scenario, R.string.viewer_page_failed);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    // Actual provider API, deliberately repeated after owned refusal.
                    web(activity).getWebViewClient().onPageFinished(web(activity), target);
                    assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick());
                });
                final long quietDeadline = SystemClock.elapsedRealtime() + 750;
                do {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final String page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                        assertTrue("Owned redirect reason remains visible: " + page, page.contains(refusal));
                        assertTrue(page.startsWith(pageStatusText(activity, R.string.viewer_page_failed)));
                        assertFalse("Synthetic refusal is not destination HTTP", page.contains(activity.getString(R.string.viewer_page_http_error, 502)));
                    });
                    assertEquals("Reserved self-revisit and delayed finish never refetch; " + fixture.receipts(),
                            0, since(fixture, before, false).size());
                    SystemClock.sleep(25);
                } while (SystemClock.elapsedRealtime() < quietDeadline);
                fixture.page(A, path, html("p052-explicit-load", "Fresh response"));
                BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
                awaitTitle(scenario, "p052-explicit-load"); awaitPageSummary(scenario, R.string.viewer_page_loaded);
                final var loaded = since(fixture, before, false);
                assertEquals("Only separate explicit Load sends a fresh GET", 1, loaded.size());
                assertReceipt(loaded.get(0), A, path, "GET", "", false);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void returnToEarlierReservedTargetFromAnotherPageShowsOwnedRefusalWithoutRefetch() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            select(fixture, false);
            final String start = "/p052/cross/start", path = "/p052/cross/reserved", next = "/p052/cross/ordinary";
            final String target = fixture.url(A, path), ordinary = fixture.url(A, next);
            fixture.redirect(A, start, 302, target);
            fixture.page(A, path, html("p052-reserved-B", "<a id='next' href='" + ordinary + "'>Next</a>"));
            fixture.page(A, next, html("p052-ordinary-C", "<a id='back' href='" + target + "'>Back</a>"));
            try (final var scenario = launch(fixture.url(A, start));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                awaitTitle(scenario, "p052-reserved-B"); awaitPageSummary(scenario, R.string.viewer_page_loaded);
                assertIdentity(scenario, target); assertTwoHopGet(since(fixture, 0, false), start, path, false);
                evaluate(scenario, "document.getElementById('next').click()");
                awaitTitle(scenario, "p052-ordinary-C"); awaitPageSummary(scenario, R.string.viewer_page_loaded);
                assertIdentity(scenario, ordinary);
                final var beforeReturn = since(fixture, 0, false);
                assertEquals("A then retained B then ordinary C each fetched once", 3, beforeReturn.size());
                assertReceipt(beforeReturn.get(2), A, next, "GET", "", false);
                final int before = fixture.receipts().size();
                evaluate(scenario, "document.getElementById('back').click()");
                final String refusal = unsupportedMessage(scenario);
                awaitTrue(scenario, "document.body && document.body.textContent.indexOf(" + JSONObject.quote(refusal) + ")!==-1");
                awaitPageSummary(scenario, R.string.viewer_page_failed);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("Refusal document is at B", target, web(activity).getUrl());
                    web(activity).getWebViewClient().onPageFinished(web(activity), ordinary);
                    web(activity).getWebViewClient().onPageFinished(web(activity), target);
                    assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick());
                });
                final long deadline = SystemClock.elapsedRealtime() + 750;
                do {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final String page = ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString();
                        assertTrue("Current main refusal is compact: " + page, page.startsWith(pageStatusText(activity, R.string.viewer_page_failed)));
                        assertTrue("Owned refusal reason remains: " + page, page.contains(refusal));
                        assertFalse("No invented destination HTTP502", page.contains(activity.getString(R.string.viewer_page_http_error, 502)));
                    });
                    assertEquals("C to reserved B refuses without any new fetch: " + fixture.receipts(), 0, since(fixture, before, false).size());
                    SystemClock.sleep(25);
                } while (SystemClock.elapsedRealtime() < deadline);
            }
            fixture.assertHealthy();
        }
    }

    private static String pageStatusText(WebActivity activity, int status) {
        // Localized resources prefix a glyph that the status strip draws separately.
        return activity.getString(status).substring(2);
    }

    private static void awaitPageSummary(ActivityScenario<WebActivity> scenario, int prefix) {
        final var actual = new AtomicReference<String>(); final var expected = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> {
                actual.set(((TextView) activity.findViewById(R.id.viewer_page_summary)).getText().toString());
                expected.set(pageStatusText(activity, prefix));
            });
            if (actual.get().startsWith(expected.get())) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Page summary: " + actual.get(), actual.get().startsWith(expected.get()));
    }

    @Test public void realFormPost302And303GetPreserveNamedBytesOnceAndFinalIdentity() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                for (final int code : new int[]{302, 303}) {
                    final String formPath = "/p025/form-" + code;
                    final String submitPath = "/p025/submit-" + code;
                    final String finalPath = "/p025/result-" + code + "/page";
                    final String assetPath = "/p025/result-" + code + "/asset";
                    fixture.page(A, formPath, form("form-ready", submitPath));
                    fixture.redirect(A, submitPath, code, fixture.url(B, finalPath));
                    fixture.page(B, finalPath, html("form-final", "<img src='asset'>Form result"));
                    fixture.page(B, assetPath, "asset");
                    final int before = fixture.receipts().size();
                    try (final var scenario = launch(fixture.url(A, formPath))) {
                        awaitTitle(scenario, "form-ready");
                        evaluate(scenario, "document.getElementById('form').requestSubmit()");
                        awaitTitle(scenario, "form-final");
                        awaitTrue(scenario, "document.readyState==='complete'");
                        assertIdentity(scenario, fixture.url(B, finalPath));
                        final var receipts = since(fixture, before, proxied);
                        assertEquals("Form page, one POST, one final GET and one relative asset; synthetic receipts=" + receipts, 4, receipts.size());
                        assertReceipt(receipts.get(0), A, formPath, "GET", "", proxied);
                        assertReceipt(receipts.get(1), A, submitPath, "POST", FORM_BODY, proxied);
                        assertReceipt(receipts.get(2), B, finalPath, "GET", "", proxied);
                        assertReceipt(receipts.get(3), B, assetPath, "GET", "", proxied);
                        assertNoMarkers(receipts);
                    }
                    fixture.assertHealthy();
                }
            }
        }
    }

    @Test public void scriptsOffDocumentRedirectWorksAndOrdinaryFrameStaysEmbedded() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            fixture.redirect(A, "/p025/off-start", 302, fixture.url(B, "/p025/off-final"));
            fixture.page(B, "/p025/off-final", html("off-final", "<script>document.title='script-ran';</script>Final"));
            fixture.page(A, "/p025/frame-parent", html("parent-stays", "<iframe id='frame' src='/p025/frame-ordinary'></iframe>"));
            fixture.page(A, "/p025/frame-ordinary", html("ordinary-frame", "Frame only"));
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                SharedPreferencesUtils.setAppUseJavascript(context, false);
                int before = fixture.receipts().size();
                try (final var scenario = launch(fixture.url(A, "/p025/off-start"))) {
                    awaitTitle(scenario, "off-final");
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                        assertEquals(fixture.url(B, "/p025/off-final"), web(activity).getUrl());
                    });
                    final var receipts = since(fixture, before, proxied);
                    assertEquals("Two redirect hops; synthetic receipts=" + receipts, 2, receipts.size());
                    assertReceipt(receipts.get(0), A, "/p025/off-start", "GET", "", proxied);
                    assertReceipt(receipts.get(1), B, "/p025/off-final", "GET", "", proxied);
                    assertNoMarkers(receipts);
                }
                SharedPreferencesUtils.setAppUseJavascript(context, true);
                before = fixture.receipts().size();
                try (final var scenario = launch(fixture.url(A, "/p025/frame-parent"))) {
                    awaitTitle(scenario, "parent-stays");
                    awaitTrue(scenario, "document.getElementById('frame').contentDocument.title==='ordinary-frame'");
                    assertIdentity(scenario, fixture.url(A, "/p025/frame-parent"));
                    final var receipts = since(fixture, before, proxied);
                    assertEquals("Ordinary iframe must not trigger a top-level reissue; synthetic receipts=" + receipts, 2, receipts.size());
                    assertReceipt(receipts.get(0), A, "/p025/frame-parent", "GET", "", proxied);
                    assertReceipt(receipts.get(1), A, "/p025/frame-ordinary", "GET", "", proxied);
                    assertNoMarkers(receipts);
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void xhrFrameAndFinalPostRedirectsFailClearlyWithoutRenderingOrReplayingFinalBody() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            fixture.page(A, "/p025/unsupported-parent", html("unsupported-parent", "Parent"));
            fixture.redirect(A, "/p025/xhr-start", 302, fixture.url(A, "/p025/xhr-final"));
            fixture.page(A, "/p025/xhr-final", html("must-not-render", "secret-final-body"));
            fixture.redirect(A, "/p025/frame-start", 302, fixture.url(A, "/p025/frame-final"));
            fixture.page(A, "/p025/frame-final", html("must-not-render", "secret-final-body"));
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture.url(A, "/p025/unsupported-parent"))) {
                    awaitTitle(scenario, "unsupported-parent");
                    final String message = unsupportedMessage(scenario);
                    int before = fixture.receipts().size();
                    evaluate(scenario, "(function(){var x=new XMLHttpRequest();x.open('GET','/p025/xhr-start');"
                            + "x.onload=function(){document.title='xhr|'+x.status+'|'+x.responseText;};"
                            + "x.onerror=function(){document.title='xhr-network-error';};x.send();})()");
                    awaitTitle(scenario, "xhr|502|" + message);
                    assertIdentity(scenario, fixture.url(A, "/p025/unsupported-parent"));
                    assertTwoHopGet(since(fixture, before, proxied), "/p025/xhr-start", "/p025/xhr-final", proxied);
                    before = fixture.receipts().size();
                    evaluate(scenario, "var frame=document.createElement('iframe');frame.id='frame';frame.src='/p025/frame-start';document.body.appendChild(frame);");
                    awaitTrue(scenario, "document.getElementById('frame').contentDocument.body.textContent.indexOf(" + JSONObject.quote(message) + ")!==-1");
                    assertEquals("false", evaluate(scenario, "document.getElementById('frame').contentDocument.body.textContent.includes('secret-final-body')"));
                    assertIdentity(scenario, fixture.url(A, "/p025/unsupported-parent"));
                    assertTwoHopGet(since(fixture, before, proxied), "/p025/frame-start", "/p025/frame-final", proxied);
                }
                for (final int code : new int[]{307, 308}) {
                    final String formPath = "/p025/post-form-" + code;
                    final String startPath = "/p025/post-start-" + code;
                    final String finalPath = "/p025/post-final-" + code;
                    fixture.page(A, formPath, form("post-form-ready", startPath));
                    fixture.redirect(A, startPath, code, fixture.url(A, finalPath));
                    fixture.page(A, finalPath, html("must-not-render", "secret-final-body"));
                    try (final var scenario = launch(fixture.url(A, formPath))) {
                        awaitTitle(scenario, "post-form-ready");
                        final String message = unsupportedMessage(scenario);
                        final int before = fixture.receipts().size();
                        evaluate(scenario, "document.getElementById('form').requestSubmit()");
                        awaitTrue(scenario, "document.body && document.body.textContent.indexOf(" + JSONObject.quote(message) + ")!==-1");
                        assertEquals("false", evaluate(scenario, "document.body.textContent.includes('secret-final-body')"));
                        final var receipts = since(fixture, before, proxied);
                        assertEquals(code + " follows once; unsupported final POST is not replayed for display; synthetic receipts=" + receipts, 2, receipts.size());
                        assertReceipt(receipts.get(0), A, startPath, "POST", FORM_BODY, proxied);
                        assertReceipt(receipts.get(1), A, finalPath, "POST", FORM_BODY, proxied);
                        assertNoMarkers(receipts);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    private void select(final RedirectCookieFixture fixture, final boolean proxied) throws Exception {
        // The direct fixture builder must not inherit the previous scenario's synthetic proxy.
        clientField.set(null, oldClient);
        clientField.set(null, fixture.client(proxied));
    }
    private ActivityScenario<WebActivity> launch(final String url) {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
        return ActivityScenario.launch(intent);
    }
    private static byte[] gzip(final String value) throws Exception {
        final var bytes = new ByteArrayOutputStream();
        try (final var gzip = new GZIPOutputStream(bytes)) { gzip.write(value.getBytes(StandardCharsets.UTF_8)); }
        return bytes.toByteArray();
    }
    private static String html(final String title, final String body) {
        return "<!doctype html><html><head><title>" + title + "</title><link rel='icon' href='data:,'></head><body>" + body + "</body></html>";
    }
    private static String form(final String title, final String action) {
        return html(title, "<form id='form' method='POST' action='" + action + "'>"
                + "<input name='value' value='fixture-post'><input value='unnamed-must-not-send'>"
                + "<input name='' value='empty-name-must-not-send'><input name='empty' value=''>"
                + "<input name='repeat' value='first'><input name='repeat' value='second'><button type='submit'>Submit</button></form>");
    }
    private static List<RedirectCookieFixture.Receipt> since(final RedirectCookieFixture fixture,
                                                            final int before, final boolean proxied) {
        final var all = fixture.receipts();
        final var observed = all.subList(before, all.size());
        assertNoMarkers(observed);
        final var endpoints = new ArrayList<RedirectCookieFixture.Receipt>();
        for (final var receipt : observed) {
            assertEquals("Every receipt, including an automatic favicon, uses the selected transport: " + receipt,
                    proxied, receipt.proxied);
            if ("/favicon.ico".equals(receipt.path)) {
                // Only this provider-generated icon is separate from the controlled endpoints.
                // Unknown paths remain in the exact endpoint counts and fail their assertions.
                assertEquals("Automatic favicon method", "GET", receipt.method);
                assertEquals("Automatic favicon has no body", "", receipt.body);
            } else endpoints.add(receipt);
        }
        return endpoints;
    }
    private static void assertReceipt(final RedirectCookieFixture.Receipt receipt, final String host, final String path,
                                      final String method, final String body, final boolean proxied) {
        assertEquals(host, receipt.host);
        assertEquals(path, receipt.path);
        assertEquals(method, receipt.method);
        assertEquals(body, receipt.body);
        assertEquals(proxied, receipt.proxied);
    }
    private static void assertNoMarkers(final List<RedirectCookieFixture.Receipt> receipts) {
        for (final var receipt : receipts) for (final var header : receipt.headers.keySet()) {
            assertFalse("Internal handoff marker reached the wire", header.startsWith("x-purl-"));
        }
    }
    private static void assertTwoHopGet(final List<RedirectCookieFixture.Receipt> receipts,
                                        final String start, final String end, final boolean proxied) {
        assertEquals("Blocked redirect must not add an extra fetch; synthetic receipts=" + receipts, 2, receipts.size());
        assertReceipt(receipts.get(0), A, start, "GET", "", proxied);
        assertReceipt(receipts.get(1), A, end, "GET", "", proxied);
        assertNoMarkers(receipts);
    }
    private static void assertIdentity(final ActivityScenario<WebActivity> scenario, final String target) throws Exception {
        final var parsed = HttpUrl.get(target);
        final String origin = parsed.scheme() + "://" + parsed.host() + ":" + parsed.port();
        assertEquals(target, evaluateString(scenario, "location.href"));
        assertEquals(origin, evaluateString(scenario, "location.origin"));
        assertEquals(target, evaluateString(scenario, "document.baseURI"));
        BoundedActivityAction.onActivity(scenario, activity -> assertEquals(target, web(activity).getUrl()));
    }
    private static String unsupportedMessage(final ActivityScenario<WebActivity> scenario) {
        final var message = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, activity -> message.set(activity.getString(R.string.web_redirect_unsupported)));
        return message.get();
    }
    private void seedCookie(final String url, final String cookie, final String name) throws Exception {
        final String deletion = name + "=; Max-Age=0; Path=/p025/landing/; Secure";
        cookieCleanup.add(new String[]{url, deletion});
        setCookie(url, deletion);
        setCookie(url, cookie);
    }
    private static void setCookie(final String url, final String value) throws Exception {
        final var done = new CountDownLatch(1);
        final var accepted = new AtomicReference<Boolean>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> CookieManager.getInstance().setCookie(url, value,
                result -> { accepted.set(result); done.countDown(); }));
        assertTrue("Cookie callback timed out", done.await(5, TimeUnit.SECONDS));
        assertEquals(Boolean.TRUE, accepted.get());
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static String evaluateString(final ActivityScenario<WebActivity> scenario, final String script) throws Exception {
        final String raw = evaluate(scenario, script);
        assertNotNull("JavaScript value reply was lost", raw);
        final Object value = new JSONTokener(raw).nextValue();
        assertTrue("JavaScript result must be a JSON string", value instanceof String);
        return (String) value;
    }
    private static String evaluate(final ActivityScenario<WebActivity> scenario, final String script) throws Exception {
        final var result = new AtomicReference<String>();
        final var done = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> web(activity).evaluateJavascript(script, value -> { result.set(value); done.countDown(); }));
        if (!done.await(5, TimeUnit.SECONDS)) {
            // WebView drops a pending reply when the frame commits a new document first; the
            // renderer stays responsive. Polling callers retry; value callers fail on null.
            android.util.Log.w("PurlTest", "JavaScript reply lost across a navigation; continuing");
            return null;
        }
        return result.get();
    }
    private static void awaitTrue(final ActivityScenario<WebActivity> scenario, final String expression) throws Exception {
        String actual;
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            actual = evaluate(scenario, "(function(){try{return !!(" + expression + ");}catch(e){return false;}})()");
            if ("true".equals(actual)) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals("Timed out: " + expression, "true", actual);
    }
    private static void awaitTitle(final ActivityScenario<WebActivity> scenario, final String expected) {
        final var actual = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> actual.set(web(activity).getTitle()));
            if (expected.equals(actual.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(expected, actual.get());
    }
}
