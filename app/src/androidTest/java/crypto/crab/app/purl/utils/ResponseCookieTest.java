package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.CHILD;
import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.Cookie;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Real browser acceptance and actual TLS receipts for top-level session cookies. */
@RunWith(AndroidJUnit4.class)
public class ResponseCookieTest {
    private CookieManager cookies;
    private boolean oldAcceptCookies;
    private final List<String[]> cleanup = new ArrayList<>();

    @Before public void setUp() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            cookies = CookieManager.getInstance();
            oldAcceptCookies = cookies.acceptCookie();
            cookies.setAcceptCookie(true);
        });
    }

    @After public void tearDown() throws Exception {
        try {
            acceptance(true);
            for (final var entry : cleanup) setCookie(entry[0], entry[1]);
        } finally {
            acceptance(oldAcceptCookies);
        }
    }

    @Test public void finalResponseStoresSeparateHeadersAndFreshVisitsSendBothOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                final var url = fixture.url(A, "/p014/store");
                final var first = "p014_first_" + proxied + "=one";
                final var second = "p014_second_" + proxied + "=two";
                final var headers = responseCookies(url, first + "; Path=/; Secure; HttpOnly",
                        second + "; Path=/; Secure");
                fixture.reply(A, "/p014/store", 200, headers, "OK");
                final var client = fixture.client(proxied);
                final int before = fixture.receipts().size();
                final var used = new AtomicInteger();
                execute(client, new Request.Builder().url(url).build(), true, used);
                assertTrue(tokens(cookies.getCookie(url)).containsAll(Set.of(first, second)));
                assertNull("No initial cookie injection", fixture.receipts().get(before).cookie);
                assertEquals("Storage alone is not redirect use", 0, used.get());
                fixture.page(A, "/p014/fresh", "OK");
                execute(client, browserRequest(fixture.url(A, "/p014/fresh")), true, used);
                assertTrue(tokens(fixture.receipts().get(before + 1).cookie).containsAll(Set.of(first, second)));
                assertEquals(proxied, fixture.receipts().get(before + 1).proxied);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void strictOverloadAndNonTopLevelDoNotStoreServerCookiesOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean strictOverload : new boolean[]{false, true}) {
                    final var url = fixture.url(A, "/p014/control");
                    final var pair = "p014_control_" + proxied + "_" + strictOverload + "=absent";
                    fixture.reply(A, "/p014/control", 302, "Location: /p014/control-end\r\n"
                            + responseCookies(url, pair + "; Path=/; Secure"), "");
                    fixture.page(A, "/p014/control-end", "OK");
                    final var client = fixture.client(proxied);
                    final var request = new Request.Builder().url(url).build();
                    final int before = fixture.receipts().size();
                    final var used = new AtomicInteger();
                    if (strictOverload) {
                        try (final var response = RedirectCookieUtils.createCall(client, request).execute()) {
                            assertEquals(200, response.code());
                            assertEquals("OK", response.body().string());
                        }
                    } else execute(client, request, false, used);
                    assertFalse(tokens(cookies.getCookie(url)).contains(pair));
                    assertNull(fixture.receipts().get(before + 1).cookie);
                    assertEquals(0, used.get());
                    assertEquals(proxied, fixture.receipts().get(before + 1).proxied);
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void disabledAcceptancePreventsStorageAndRedirectUseOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                final var url = fixture.url(A, "/p014/disabled");
                final var pair = "p014_disabled_" + proxied + "=absent";
                fixture.reply(A, "/p014/disabled", 302, "Location: /p014/disabled-end\r\n"
                        + responseCookies(url, pair + "; Path=/; Secure"), "");
                final var used = new AtomicInteger();
                acceptance(false);
                execute(fixture.client(proxied), new Request.Builder().url(url).build(), true, used);
                assertFalse(cookies.acceptCookie());
                assertEquals(0, used.get());
                assertNull(fixture.receipts().get(fixture.receipts().size() - 1).cookie);
                acceptance(true);
                assertFalse(tokens(cookies.getCookie(url)).contains(pair));
            }
            fixture.assertHealthy();
        }
    }

    @Test public void issuedCookiesRespectReplacementDeletionScopeAndExpiryOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                final var start = fixture.url(A, "/p014/private/start");
                final var end = fixture.url(A, "/p014/end");
                final var prefix = "p014_chain_" + proxied + "_";
                seed(start, prefix + "replace=old; Path=/; Secure");
                seed(start, prefix + "delete=old; Path=/; Secure");
                seed(end, prefix + "destination=secret; Path=/p014/end; Secure");
                fixture.reply(A, "/p014/private/start", 302, "Location: /p014/private/middle\r\n"
                        + responseCookies(start, prefix + "replace=new; Path=/; Secure",
                        prefix + "delete=; Max-Age=0; Path=/; Secure",
                        prefix + "fresh=new; Path=/; Secure",
                        prefix + "scoped=private; Path=/p014/private; Secure",
                        prefix + "expired=absent; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/; Secure",
                        prefix + "wrongdomain=absent; Domain=" + B + "; Path=/; Secure"), "");
                fixture.reply(A, "/p014/private/middle", 302, "Location: /p014/end\r\n"
                        + responseCookies(start, prefix + "replace=newer; Path=/; Secure",
                        prefix + "fresh=; Max-Age=0; Path=/; Secure"), "");
                final int before = fixture.receipts().size();
                final var used = new AtomicInteger();
                execute(fixture.client(proxied), browserRequest(start), true, used);
                final var chain = fixture.receipts().subList(before, before + 3);
                assertTrue(tokens(chain.get(0).cookie).contains(prefix + "replace=old"));
                assertEquals(Set.of(prefix + "replace=new", prefix + "fresh=new", prefix + "scoped=private"),
                        prefixedTokens(chain.get(1).cookie, prefix));
                assertEquals(Set.of(prefix + "replace=newer"), prefixedTokens(chain.get(2).cookie, prefix));
                assertTrue("Destination-only credential remains stored but excluded from this chain",
                        tokens(cookies.getCookie(end)).contains(prefix + "destination=secret"));
                assertEquals(2, used.get());
                for (final var receipt : chain) assertEquals(proxied, receipt.proxied);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void crossOriginResponseCookiesAreIgnoredAndEveryCrossOriginHopIsEmpty() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                final var prefix = "p014_cross_" + proxied + "_";
                final var start = fixture.url(A, "/p014/cross-start");
                final var child = fixture.url(CHILD, "/p014/cross-child");
                final var other = fixture.url(B, "/p014/cross-other");
                seed(start, prefix + "original=one; Path=/; Secure");
                seed(other, prefix + "destination=secret; Path=/; Secure");
                fixture.reply(A, "/p014/cross-start", 302, "Location: " + child + "\r\n"
                        + responseCookies(start, prefix + "issued=two; Domain=" + A + "; Path=/; Secure"), "");
                fixture.reply(CHILD, "/p014/cross-child", 302, "Location: " + other + "\r\n"
                        + responseCookies(child, prefix + "child=absent; Domain=" + A + "; Path=/; Secure"), "");
                fixture.reply(B, "/p014/cross-other", 302, "Location: " + fixture.url(A, "/p014/cross-end") + "\r\n"
                        + responseCookies(other, prefix + "other=absent; Path=/; Secure"), "");
                final int before = fixture.receipts().size();
                final var used = new AtomicInteger();
                final var blocked = new AtomicInteger();
                try (final var response = RedirectCookieUtils.createCall(fixture.client(proxied),
                        browserRequest(start), true, blocked::incrementAndGet, used::incrementAndGet).execute()) {
                    assertEquals(200, response.code());
                    assertEquals("OK", response.body().string());
                }
                final var chain = fixture.receipts().subList(before, before + 4);
                assertNull(chain.get(1).cookie);
                assertNull(chain.get(2).cookie);
                assertEquals(Set.of(prefix + "original=one", prefix + "issued=two"),
                        prefixedTokens(chain.get(3).cookie, prefix));
                assertFalse(tokens(cookies.getCookie(start)).contains(prefix + "child=absent"));
                assertFalse(tokens(cookies.getCookie(other)).contains(prefix + "other=absent"));
                assertTrue(blocked.get() >= 2);
                assertEquals(1, used.get());
                for (final var receipt : chain) assertEquals(proxied, receipt.proxied);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void topLevelCookieCallWithUnavailableProxyDoesNotReplayDirectly() throws Exception {
        try (final var fixture = new RedirectCookieFixture();
             final var unavailable = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            final int port = unavailable.getLocalPort();
            unavailable.close();
            final var client = fixture.configure(TorUtils.createTorClient(new InetSocketAddress("127.0.0.1", port)));
            try {
                execute(client, new Request.Builder().url(fixture.url(A, "/p014/proxy")).build(),
                        true, new AtomicInteger());
                fail("Unavailable selected proxy must fail");
            } catch (IOException expected) { }
            assertEquals(0, fixture.directConnections.get());
            assertTrue(fixture.receipts().isEmpty());
            fixture.assertHealthy();
        }
    }

    @Test public void viewerStoresFinalResponseThenCompletesSessionRedirectWithVisibleNotice() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var field = TorUtils.class.getDeclaredField("httpClientNoTor");
        field.setAccessible(true);
        final var previous = (OkHttpClient) field.get(null);
        try (final var fixture = new RedirectCookieFixture()) {
            final var store = fixture.url(A, "/p014/viewer-store");
            final var start = fixture.url(A, "/p014/viewer-start");
            fixture.reply(A, "/p014/viewer-store", 200,
                    responseCookies(store, "p014_view_persist=stored; Path=/; Secure; HttpOnly"),
                    page("session-stored"));
            fixture.reply(A, "/p014/viewer-start", 302, "Location: /p014/viewer-end\r\n"
                    + responseCookies(start, "p014_view_session=issued; Path=/; Secure; HttpOnly"), "");
            fixture.pageRequiringCookie(A, "/p014/viewer-end", "p014_view_session=issued", page("session-success"));
            field.set(null, fixture.client(false));
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var intent = new Intent(context, WebActivity.class);
            intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, store);
            try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                awaitTitle(scenario, "session-stored");
                assertTrue(tokens(cookies.getCookie(store)).contains("p014_view_persist=stored"));
                scenario.onActivity(activity -> {
                    assertEquals(View.GONE, activity.findViewById(R.id.redirect_cookie_notice).getVisibility());
                    ((WebView) activity.findViewById(R.id.activity_web_view)).loadUrl(start);
                });
                awaitTitle(scenario, "session-success");
                final var requests = new ArrayList<RedirectCookieFixture.Receipt>();
                for (final var receipt : fixture.receipts()) {
                    if (receipt.path.equals("/p014/viewer-start") || receipt.path.equals("/p014/viewer-end")) requests.add(receipt);
                }
                assertEquals("One original request and one redirect, no replay", 2, requests.size());
                assertTrue(tokens(requests.get(0).cookie).contains("p014_view_persist=stored"));
                assertFalse(tokens(requests.get(0).cookie).contains("p014_view_session=issued"));
                assertTrue(tokens(requests.get(1).cookie).containsAll(
                        Set.of("p014_view_persist=stored", "p014_view_session=issued")));
                scenario.onActivity(activity -> {
                    final View notice = activity.findViewById(R.id.redirect_cookie_notice);
                    assertEquals(View.VISIBLE, notice.getVisibility());
                    final TextView text = notice.findViewById(R.id.info_view);
                    assertEquals(activity.getString(R.string.redirect_cookies_used), text.getText().toString());
                    assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, text.getAccessibilityLiveRegion());
                });
            }
            fixture.assertHealthy();
        } finally {
            field.set(null, previous);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private String responseCookies(final String url, final String... headers) throws Exception {
        final var result = new StringBuilder();
        for (final var header : headers) {
            track(url, header);
            result.append("Set-Cookie: ").append(header).append("\r\n");
        }
        return result.toString();
    }

    private void track(final String url, final String header) throws Exception {
        final var cookie = Cookie.parse(HttpUrl.get(url), header);
        if (cookie == null) return;
        final var deletion = cookie.name() + "=; Max-Age=0; Path=" + cookie.path()
                + (cookie.hostOnly() ? "" : "; Domain=" + cookie.domain()) + (cookie.secure() ? "; Secure" : "");
        for (final var entry : cleanup) {
            if (entry[0].equals(url) && entry[1].equals(deletion)) return;
        }
        cleanup.add(new String[]{url, deletion});
        // Reset only this synthetic cookie, including leftovers from an interrupted run.
        setCookie(url, deletion);
    }

    private void seed(final String url, final String value) throws Exception {
        track(url, value);
        setCookie(url, value);
    }

    private void setCookie(final String url, final String value) throws Exception {
        final var done = new CountDownLatch(1);
        final var accepted = new AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setCookie(url, value, result -> {
            accepted.set(Boolean.TRUE.equals(result));
            done.countDown();
        }));
        assertTrue("Cookie callback timeout", done.await(5, TimeUnit.SECONDS));
        assertTrue("Fixture cookie rejected", accepted.get());
    }

    private void acceptance(final boolean accept) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setAcceptCookie(accept));
    }

    private Request browserRequest(final String url) {
        final var request = new Request.Builder().url(url);
        final var header = cookies.getCookie(url);
        if (header != null) request.header("Cookie", header);
        return request.build();
    }

    private static void execute(final OkHttpClient client, final Request request, final boolean topLevel,
                                final AtomicInteger used) throws IOException {
        try (final var response = RedirectCookieUtils.createCall(client, request, topLevel,
                () -> { }, used::incrementAndGet).execute()) {
            assertEquals(200, response.code());
            assertEquals("OK", response.body().string());
        }
    }

    private static Set<String> tokens(final String header) {
        return header == null || header.isEmpty() ? new HashSet<>()
                : new HashSet<>(Arrays.asList(header.split(";\\s*")));
    }

    private static Set<String> prefixedTokens(final String header, final String prefix) {
        final var result = tokens(header);
        result.removeIf(pair -> !pair.startsWith(prefix));
        return result;
    }

    private static String page(final String title) {
        return "<!doctype html><html><head><title>" + title
                + "</title><link rel='icon' href='data:,'></head><body>Session fixture</body></html>";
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
