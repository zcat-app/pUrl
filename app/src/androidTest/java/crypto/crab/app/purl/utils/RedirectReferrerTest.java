package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Synthetic TLS wire evidence. The SOCKS fixture does not establish native Tor readiness. */
@RunWith(AndroidJUnit4.class)
public class RedirectReferrerTest {
    private static final String BODY = "referrer-fixture=žluťoučký";

    @Test public void rawClientControlLeaksReferrerDespiteRedirectNoReferrer() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            final var source = fixture.url(A, "/private/source?token=synthetic");
            redirect(fixture, A, "/start", fixture.url(A, "/end"), "no-referrer");
            for (final boolean proxied : new boolean[]{false, true}) {
                final int before = fixture.receipts().size();
                final var request = post(fixture.url(A, "/start"), source);
                try (final var response = fixture.client(proxied).newCall(request).execute()) {
                    assertEquals(200, response.code());
                    assertEquals("OK", response.body().string());
                }
                final var chain = receipts(fixture, before, 2, proxied);
                assertEquals(source, chain.get(0).headers.get("referer"));
                assertEquals("Unwrapped control must reproduce the old wire disclosure",
                        source, chain.get(1).headers.get("referer"));
            }
            fixture.assertHealthy();
        }
    }

    @Test public void noReferrerRemovesFollowupWithoutChangingInitialOrInventingAbsentHeader() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            redirect(fixture, A, "/start", fixture.url(A, "/end"), "no-referrer");
            final var source = fixture.url(A, "/private/source?token=synthetic");
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean topLevel : new boolean[]{false, true}) {
                    for (final var initial : new String[]{source, null}) {
                        final int before = fixture.receipts().size();
                        execute(fixture.client(proxied), post(fixture.url(A, "/start"), initial), topLevel);
                        final var chain = receipts(fixture, before, 2, proxied);
                        assertEquals(initial, chain.get(0).headers.get("referer"));
                        assertNull(chain.get(1).headers.get("referer"));
                    }
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void explicitPolicyReducesCrossOriginButUnknownSourcePolicyRemainsUnchanged() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            final var source = fixture.url(A, "/private/source?token=synthetic");
            final var origin = fixture.url(A, "/");
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean topLevel : new boolean[]{false, true}) {
                    for (final var policy : new String[]{"origin", "strict-origin-when-cross-origin", null, "not-a-policy"}) {
                        for (final var target : List.of(fixture.url(B, "/end"), fixture.alternateUrl(A, "/end"))) {
                            redirect(fixture, A, "/start", target, policy);
                            final int before = fixture.receipts().size();
                            execute(fixture.client(proxied), post(fixture.url(A, "/start"), source), topLevel);
                            final var chain = receipts(fixture, before, 2, proxied);
                            assertEquals(source, chain.get(0).headers.get("referer"));
                            assertEquals(policy == null || policy.equals("not-a-policy") ? source : origin,
                                    chain.get(1).headers.get("referer"));
                        }
                    }
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void policiesInheritAndCannotRestoreSuppressedOrExpandReducedReferrer() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            final var source = fixture.url(A, "/private/source?token=synthetic");
            final var origin = fixture.url(A, "/");
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean topLevel : new boolean[]{false, true}) {
                    // The last recognized token across response header lines wins.
                    fixture.reply(A, "/start", 307, "Location: " + fixture.url(A, "/middle")
                            + "\r\nReferrer-Policy: unsafe-url, no-referrer\r\n"
                            + "Referrer-Policy: origin, invalid-token\r\n", "");
                    redirect(fixture, A, "/middle", fixture.url(A, "/invalid"), null);
                    redirect(fixture, A, "/invalid", fixture.url(B, "/suppressed"), "invalid-token");
                    redirect(fixture, B, "/suppressed", fixture.url(A, "/looser"), "no-referrer");
                    redirect(fixture, A, "/looser", fixture.url(A, "/end"), "unsafe-url");
                    final int before = fixture.receipts().size();
                    execute(fixture.client(proxied), post(fixture.url(A, "/start"), source), topLevel);
                    final var chain = receipts(fixture, before, 6, proxied);
                    assertEquals(source, chain.get(0).headers.get("referer"));
                    for (int index = 1; index <= 3; index++) {
                        assertEquals("Missing/invalid policy inherits the reduced origin", origin,
                                chain.get(index).headers.get("referer"));
                    }
                    assertNull(chain.get(4).headers.get("referer"));
                    assertNull("A later permissive policy cannot resurrect a removed header",
                            chain.get(5).headers.get("referer"));

                    redirect(fixture, A, "/start", fixture.url(B, "/reduced"), "origin");
                    redirect(fixture, B, "/reduced", fixture.url(A, "/end"), "unsafe-url");
                    final int second = fixture.receipts().size();
                    execute(fixture.client(proxied), post(fixture.url(A, "/start"), source), topLevel);
                    final var reduced = receipts(fixture, second, 3, proxied);
                    assertEquals(source, reduced.get(0).headers.get("referer"));
                    assertEquals(origin, reduced.get(1).headers.get("referer"));
                    assertEquals("A later permissive policy cannot expand an origin back to a path", origin,
                            reduced.get(2).headers.get("referer"));
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void explicitUnsafeUrlPreservesFullReferrerAsPositiveControl() throws Exception {
        try (final var fixture = new RedirectCookieFixture()) {
            final var source = fixture.url(A, "/private/source?token=synthetic");
            redirect(fixture, A, "/start", fixture.url(B, "/end"), "unsafe-url");
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean topLevel : new boolean[]{false, true}) {
                    final int before = fixture.receipts().size();
                    execute(fixture.client(proxied), post(fixture.url(A, "/start"), source), topLevel);
                    for (final var receipt : receipts(fixture, before, 2, proxied)) {
                        assertEquals(source, receipt.headers.get("referer"));
                    }
                }
            }
            fixture.assertHealthy();
        }
    }

    @Test public void viewerOwnedPostHonorsRedirectPolicyOnDirectAndSyntheticSocks() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        final var previous = (OkHttpClient) clientField.get(null);
        try (final var fixture = new RedirectCookieFixture()) {
            final var pagePath = "/private/page?token=synthetic";
            final var source = fixture.url(A, pagePath);
            fixture.page(A, pagePath, "<!doctype html><html><head><title>referrer-ready</title>"
                    + "<meta name='referrer' content='unsafe-url'><link rel='icon' href='data:,'>"
                    + "</head><body><script>function referrerProbe(){"
                    + "var x=new XMLHttpRequest();x.open('POST','/viewer-start');"
                    + "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                    + "x.onload=function(){document.title='referrer-done-'+x.status;};"
                    + "x.send('" + BODY + "');}</script>Fixture</body></html>");
            redirect(fixture, A, "/viewer-start", fixture.url(B, "/viewer-end"), "no-referrer");
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            for (final boolean proxied : new boolean[]{false, true}) {
                // Exercise the actual inspector with the selected transport. Tor readiness
                // and consent remain deliberately outside this synthetic routing check.
                clientField.set(null, fixture.client(proxied));
                final var intent = new Intent(context, WebActivity.class);
                intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, source);
                try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                    awaitTitle(scenario, "referrer-ready");
                    final int before = fixture.receipts().size();
                    scenario.onActivity(activity -> ((WebView) activity.findViewById(R.id.activity_web_view))
                            .evaluateJavascript("referrerProbe()", ignored -> { }));
                    // Redirected XHR display is unsupported; the already-followed wire
                    // exchanges must still obey the redirect referrer policy below.
                    awaitTitle(scenario, "referrer-done-502");
                    final var posts = new java.util.ArrayList<RedirectCookieFixture.Receipt>();
                    final var observed = fixture.receipts();
                    for (final var receipt : observed.subList(before, observed.size())) {
                        if (receipt.path.equals("/viewer-start") || receipt.path.equals("/viewer-end")) posts.add(receipt);
                    }
                    assertEquals("Exactly one source and one followed POST, without replay", 2, posts.size());
                    assertEquals(source, posts.get(0).headers.get("referer"));
                    assertNull(posts.get(1).headers.get("referer"));
                    for (final var receipt : posts) assertPost(receipt, proxied);
                }
            }
            fixture.assertHealthy();
        } finally {
            clientField.set(null, previous);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static void redirect(final RedirectCookieFixture fixture, final String host, final String path,
                                 final String target, final String policy) {
        fixture.reply(host, path, 307, "Location: " + target + "\r\n"
                + (policy == null ? "" : "Referrer-Policy: " + policy + "\r\n"), "");
    }

    private static Request post(final String url, final String referrer) {
        final var builder = new Request.Builder().url(url)
                .post(RequestBody.create(MediaType.parse("text/plain; charset=UTF-8"), BODY));
        if (referrer != null) builder.header("Referer", referrer);
        return builder.build();
    }

    private static void execute(final OkHttpClient client, final Request request, final boolean topLevel) throws Exception {
        try (final var response = RedirectCookieUtils.createCall(client, request, topLevel, () -> { }, () -> { }).execute()) {
            assertEquals(200, response.code());
            assertEquals("OK", response.body().string());
        }
    }

    private static List<RedirectCookieFixture.Receipt> receipts(final RedirectCookieFixture fixture,
                                                               final int before, final int count, final boolean proxied) {
        final var all = fixture.receipts();
        assertEquals("Exact hop count: no replay or skipped destination", before + count, all.size());
        final var chain = all.subList(before, all.size());
        for (final var receipt : chain) {
            assertPost(receipt, proxied);
            assertNull("Referrer filtering must not acquire cookies", receipt.cookie);
        }
        return chain;
    }

    private static void assertPost(final RedirectCookieFixture.Receipt receipt, final boolean proxied) {
        assertEquals("POST", receipt.method);
        assertEquals(BODY, receipt.body);
        assertEquals(proxied, receipt.proxied);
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
