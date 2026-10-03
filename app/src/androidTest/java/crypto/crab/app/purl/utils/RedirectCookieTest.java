package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.CHILD;
import static org.junit.Assert.*;

import android.content.Context;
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
import java.lang.reflect.Field;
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

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Real HTTP exchanges, real browser cookie matching, and the viewer's inspector path. */
@RunWith(AndroidJUnit4.class)
public class RedirectCookieTest {
    private static final String POST_BODY = "cookie-fixture=žluťoučký";
    private CookieManager cookies;
    private boolean oldAcceptCookies;
    private final List<String[]> cleanup = new ArrayList<>();

    @Before public void setUp() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            cookies = CookieManager.getInstance();
            oldAcceptCookies = cookies.acceptCookie();
            cookies.setAcceptCookie(true); // Fixture setup only; restored after every test.
        });
    }

    @After public void tearDown() throws Exception {
        try {
            for (final var entry : cleanup) setCookie(entry[0], entry[1]);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setAcceptCookie(oldAcceptCookies));
        }
    }

    @Test public void baselineForwardingLeaksHostAndPathCookiesOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            seed(fixture);
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final var target : List.of(fixture.url(B, "/end"), fixture.url(A, "/public/end"))) {
                    final var initial = fixture.url(A, "/private/start");
                    fixture.redirect(A, "/private/start", 302, target);
                    final int before = fixture.receipts().size();
                    final var request = request(initial);
                    // Deliberately unwrapped control reconstructs the previous viewer call.
                    execute(fixture.client(proxied), request, false);
                    final var pair = fixture.receipts().subList(before, before + 2);
                    assertCookies(request.header("Cookie"), pair.get(0).cookie);
                    assertCookies(request.header("Cookie"), pair.get(1).cookie);
                    assertTrue(tokens(pair.get(1).cookie).contains("p012_path=private"));
                    assertFalse("Control must differ from the browser's target cookies",
                            tokens(cookies.getCookie(target)).equals(tokens(pair.get(1).cookie)));
                    assertEquals(proxied, pair.get(0).proxied);
                    assertEquals(proxied, pair.get(1).proxied);
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void correctedHopsOnlyRemoveCookiesAcrossOriginsAndWithinPathsOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            seed(fixture);
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final var target : List.of(fixture.url(B, "/end"), fixture.url(CHILD, "/end"),
                        fixture.alternateUrl(A, "/end"), fixture.url(A, "/admin/end"),
                        fixture.url(A, "/public/end"), fixture.url(A, "/private/end"))) {
                    final var initial = fixture.url(A, "/private/start");
                    fixture.redirect(A, "/private/start", 302, target);
                    final var request = request(initial);
                    final int before = fixture.receipts().size();
                    execute(fixture.client(proxied), request, true);
                    final var pair = fixture.receipts().subList(before, before + 2);
                    assertCookies(request.header("Cookie"), pair.get(0).cookie);
                    final var parsed = HttpUrl.get(target);
                    if (!A.equals(parsed.host()) || parsed.port() != HttpUrl.get(initial).port()) {
                        assertNull("No destination or shared-domain credentials across origins", pair.get(1).cookie);
                    } else {
                        final var expected = tokens(request.header("Cookie"));
                        expected.retainAll(tokens(cookies.getCookie(target)));
                        assertEquals(expected, tokens(pair.get(1).cookie));
                        assertFalse(tokens(pair.get(1).cookie).contains("p012_admin=secret"));
                    }
                    assertEquals(proxied, pair.get(0).proxied);
                    assertEquals(proxied, pair.get(1).proxied);
                }
            }
            setCookie(fixture.url(B, "/"), "p012_b=; Max-Age=0; Path=/");
            assertTrue(tokens(cookies.getCookie(fixture.url(B, "/empty"))).isEmpty());
            for (final boolean proxied : new boolean[]{false, true}) {
                fixture.redirect(A, "/private/start", 302, fixture.url(B, "/empty"));
                execute(fixture.client(proxied), request(fixture.url(A, "/private/start")), true);
                final var last = fixture.receipts().get(fixture.receipts().size() - 1);
                assertNull("Empty lookup must remove the inherited header", last.cookie);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void returningToOriginalRestoresOriginalCookiesOnBothTransports() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            seed(fixture);
            for (final boolean proxied : new boolean[]{false, true}) {
                final var original = fixture.url(A, "/private/start");
                final var target = fixture.url(B, "/middle");
                fixture.redirectOnce(A, "/private/start", target);
                fixture.redirect(B, "/middle", 302, original);
                final var request = request(original);
                final int before = fixture.receipts().size();
                execute(fixture.client(proxied), request, true);
                final var chain = fixture.receipts().subList(before, before + 3);
                assertCookies(request.header("Cookie"), chain.get(0).cookie);
                assertNull("Do not add B's stored credentials", chain.get(1).cookie);
                assertCookies(request.header("Cookie"), chain.get(2).cookie);
                for (final var receipt : chain) assertEquals(proxied, receipt.proxied);
            }
            fixture.assertHealthy();
        }
    }

    @Test public void secureCookieIsRemovedForHttpTargetWithoutRelaxingCleartextPolicy() throws Exception {
        // Production Android policy can reject HTTP before a network interceptor.
        // Check real CookieManager matching and the actual hop transform without
        // weakening that policy or claiming an HTTP wire leak was observed.
        final var initial = "https://" + A + "/private/start";
        addCookie(initial, "p012_secure=secure; Path=/; Secure", "p012_secure=; Max-Age=0; Path=/; Secure");
        addCookie(initial, "p012_plain=plain; Path=/", "p012_plain=; Max-Age=0; Path=/");
        final var original = request(initial);
        assertTrue(tokens(original.header("Cookie")).contains("p012_secure=secure"));
        final var redirected = original.newBuilder().url("http://" + A + "/private/end").build();
        assertTrue("Baseline builder still carries Secure cookie",
                tokens(redirected.header("Cookie")).contains("p012_secure=secure"));
        assertEquals(Set.of("p012_plain=plain"), tokens(cookies.getCookie(redirected.url().toString())));
        final var corrected = RedirectCookieUtils.forHop(original, redirected, false, cookies::getCookie, () -> { });
        assertNull("Scheme changes strip even non-Secure cookies", corrected.header("Cookie"));
    }

    @Test public void noIncomingPersistenceOrAcceptanceChangesAndNoInitialCookieInjection() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            seed(fixture);
            final var initial = fixture.url(A, "/private/start");
            final var target = fixture.url(B, "/end");
            fixture.reply(A, "/private/start", 302, "Location: " + target
                    + "\r\nSet-Cookie: p012_incoming=first; Path=/\r\n", "");
            fixture.reply(B, "/end", 200, "Set-Cookie: p012_incoming=last; Path=/\r\n", "OK");
            cleanup.add(new String[]{initial, "p012_incoming=; Max-Age=0; Path=/"});
            cleanup.add(new String[]{target, "p012_incoming=; Max-Age=0; Path=/"});
            final var beforeA = tokens(cookies.getCookie(initial));
            final var beforeB = tokens(cookies.getCookie(target));
            final boolean accepted = cookies.acceptCookie();
            final var view = new WebView[1];
            final var thirdParty = new AtomicBoolean();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                view[0] = new WebView(InstrumentationRegistry.getInstrumentation().getTargetContext());
                thirdParty.set(cookies.acceptThirdPartyCookies(view[0]));
            });
            try {
                final var client = fixture.client(false);
                assertSame(CookieJar.NO_COOKIES, client.cookieJar());
                // The current inspector normally supplies cookies, but absence is
                // still part of the caller's original request and must stay absent.
                execute(client, new Request.Builder().url(initial).build(), true);
                assertNull(fixture.receipts().get(0).cookie);
                assertNull("An empty initial request cannot acquire B credentials", fixture.receipts().get(1).cookie);
                assertEquals(beforeA, tokens(cookies.getCookie(initial)));
                assertEquals(beforeB, tokens(cookies.getCookie(target)));
                assertSame(CookieJar.NO_COOKIES, client.cookieJar());
                assertEquals(accepted, cookies.acceptCookie());
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                        assertEquals(thirdParty.get(), cookies.acceptThirdPartyCookies(view[0])));
            } finally {
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> view[0].destroy());
            }
            fixture.assertHealthy();
        }
    }

    @Test public void unavailableSelectedProxyNeverFallsBackToDirectDestination() throws Exception {
        try (final var fixture = new RedirectCookieFixture();
             final var unavailable = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            final int port = unavailable.getLocalPort();
            unavailable.close();
            final var client = fixture.configure(TorUtils.createTorClient(new InetSocketAddress("127.0.0.1", port)));
            try {
                execute(client, new Request.Builder().url(fixture.url(A, "/probe")).build(), true);
                fail("Unavailable selected proxy must fail");
            } catch (IOException expected) { }
            assertEquals(0, fixture.directConnections.get());
            assertTrue(fixture.receipts().isEmpty());
            fixture.assertHealthy();
        }
    }

    @Test public void viewerInspectorRetains307And308PostBodiesWithScopedCookies() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field field = TorUtils.class.getDeclaredField("httpClientNoTor");
        field.setAccessible(true);
        final var previous = (OkHttpClient) field.get(null);
        try (final var fixture = new RedirectCookieFixture()) {
            seed(fixture);
            fixture.page(A, "/private/page", "<!doctype html><html><head><title>cookie-ready</title>"
                    + "<link rel='icon' href='data:,'></head><body><script>"
                    + "function cookieProbe(code){var x=new XMLHttpRequest();x.open('POST','/private/xhr'+code);"
                    + "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                    + "x.onload=function(){document.title='cookie-done-'+code+'-'+x.status;};"
                    + "x.send('" + POST_BODY + "');}</script>Fixture</body></html>");
            for (final int code : new int[]{307, 308}) {
                fixture.redirect(A, "/private/xhr" + code, code, fixture.url(B, "/xhr-end" + code));
            }
            field.set(null, fixture.client(false));
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var intent = new Intent(context, WebActivity.class);
            intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/private/page"));
            try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                awaitTitle(scenario, "cookie-ready");
                scenario.onActivity(activity -> assertEquals(View.GONE,
                        activity.findViewById(R.id.redirect_cookie_notice).getVisibility()));
                for (final int code : new int[]{307, 308}) {
                    scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                            .evaluateJavascript("cookieProbe(" + code + ")", ignored -> { }));
                    awaitTitle(scenario, "cookie-done-" + code + "-502");
                    final var posts = new ArrayList<RedirectCookieFixture.Receipt>();
                    for (final var receipt : fixture.receipts()) {
                        if (receipt.path.equals("/private/xhr" + code) || receipt.path.equals("/xhr-end" + code)) {
                            posts.add(receipt);
                        }
                    }
                    assertEquals("Exactly one original and one followed request", 2, posts.size());
                    assertCookies(cookies.getCookie(fixture.url(A, "/private/xhr" + code)), posts.get(0).cookie);
                    assertNull("The redirect must not sign in to B", posts.get(1).cookie);
                    for (final var receipt : posts) {
                        assertEquals("POST", receipt.method);
                        assertEquals(POST_BODY, receipt.body);
                        assertFalse(receipt.proxied);
                    }
                    scenario.onActivity(activity -> {
                        final View notice = activity.findViewById(R.id.redirect_cookie_notice);
                        assertEquals(code == 307 ? View.VISIBLE : View.GONE, notice.getVisibility());
                        final TextView text = notice.findViewById(R.id.info_view);
                        assertEquals(activity.getString(R.string.redirect_cookies_blocked), text.getText().toString());
                        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, text.getAccessibilityLiveRegion());
                        if (code == 307) {
                            // Simulate expiration without sleeping five seconds. A
                            // second redirect on this page must not show it again.
                            hideNotice(activity);
                        }
                    });
                }
                scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                        .loadUrl(fixture.url(A, "/private/page")));
                awaitTitle(scenario, "cookie-ready");
                scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                        .evaluateJavascript("cookieProbe(307)", ignored -> { }));
                awaitTitle(scenario, "cookie-done-307-502");
                scenario.onActivity(activity -> assertEquals("Fresh navigation gets one new notice", View.VISIBLE,
                        activity.findViewById(R.id.redirect_cookie_notice).getVisibility()));
            }
            fixture.assertHealthy();
        } finally {
            field.set(null, previous);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private void seed(final RedirectCookieFixture fixture) throws Exception {
        final var a = fixture.url(A, "/private/start");
        addCookie(a, "p012_a=one; Path=/", "p012_a=; Max-Age=0; Path=/");
        addCookie(a, "p012_path=private; Path=/private", "p012_path=; Max-Age=0; Path=/private");
        addCookie(a, "p012_secure=secure; Path=/; Secure", "p012_secure=; Max-Age=0; Path=/; Secure");
        addCookie(a, "p012_domain=shared; Domain=" + A + "; Path=/",
                "p012_domain=; Max-Age=0; Domain=" + A + "; Path=/");
        addCookie(fixture.url(A, "/admin/"), "p012_admin=secret; Path=/admin",
                "p012_admin=; Max-Age=0; Path=/admin");
        addCookie(fixture.url(B, "/"), "p012_b=two; Path=/", "p012_b=; Max-Age=0; Path=/");
        assertTrue(tokens(cookies.getCookie(a)).contains("p012_a=one"));
        assertTrue(tokens(cookies.getCookie(a)).contains("p012_path=private"));
    }
    private void addCookie(final String url, final String value, final String deletion) throws Exception {
        cleanup.add(new String[]{url, deletion});
        setCookie(url, value);
    }
    private void setCookie(final String url, final String value) throws Exception {
        final var done = new CountDownLatch(1);
        final var accepted = new AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> cookies.setCookie(url, value, result -> {
            accepted.set(Boolean.TRUE.equals(result)); done.countDown();
        }));
        assertTrue("Cookie callback timeout", done.await(5, TimeUnit.SECONDS));
        assertTrue("Fixture cookie was rejected", accepted.get());
    }
    private Request request(final String url) {
        final var cookie = cookies.getCookie(url);
        assertNotNull("Fixture original cookies must exist", cookie);
        return new Request.Builder().url(url).header("Cookie", cookie).build();
    }
    private static void execute(final OkHttpClient client, final Request request, final boolean corrected) throws IOException {
        final var call = corrected ? RedirectCookieUtils.createCall(client, request) : client.newCall(request);
        try (final var response = call.execute()) {
            assertEquals(200, response.code());
            assertEquals("OK", response.body().string());
        }
    }
    private static Set<String> tokens(final String header) {
        return header == null || header.isEmpty() ? new HashSet<>()
                : new HashSet<>(Arrays.asList(header.split(";\\s*")));
    }
    private static void assertCookies(final String expected, final String actual) {
        assertEquals(tokens(expected), tokens(actual));
    }
    private static void hideNotice(final WebActivity activity) {
        try {
            final var method = WebActivity.class.getDeclaredMethod("hideCookieNotice");
            method.setAccessible(true);
            method.invoke(activity);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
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
