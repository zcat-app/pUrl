package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.http.SslCertificate;
import android.net.http.SslError;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.net.Proxy;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.OkHttpClient;
import okhttp3.tls.HandshakeCertificates;

/**
 * Production integration tests. No production request interceptor is replaced:
 * the delegating wrapper changes only test-fixture TLS acceptance and records callbacks.
 * Its certificate exception is exact URL + DER pin, confined to instrumentation.
 * These tests do not establish native Tor readiness or general WebView traffic containment.
 *
 * Scripts-ON behavior has broader coverage in BodyCaptureTest; here a real native submit
 * verifies it still uses the application's OkHttp adapter after the new OFF path exists.
 */
@RunWith(AndroidJUnit4.class)
public class NativeFormForwardingTest {
    private Context context;
    private boolean oldTor, oldJs, oldSafe, oldCookies;
    private Field clientField;
    private OkHttpClient oldClient, fixtureClient;
    private TorFixtureController fakeTor;
    private NativePostProxyFixture fixture;
    private final AtomicInteger adapterPosts = new AtomicInteger();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        InstrumentationRegistry.getInstrumentation().getUiAutomation();
        onMain(() -> {
            oldCookies = CookieManager.getInstance().acceptCookie();
            CookieManager.getInstance().setAcceptCookie(true);
        });
        fixture = new NativePostProxyFixture();
        final var cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(fixture.certificate));
        final var trusted = new HandshakeCertificates.Builder().addTrustedCertificate(cert).build();
        fixtureClient = new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
                .sslSocketFactory(trusted.sslSocketFactory(), trusted.trustManager())
                .addInterceptor(chain -> {
                    assertTrue("Adapter request escaped synthetic fixture", fixture.containsUrl(chain.request().url().toString()));
                    if ("POST".equals(chain.request().method())) adapterPosts.incrementAndGet();
                    return chain.proceed(chain.request());
                }).build();
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        clientField.set(null, fixtureClient);
    }

    @After public void tearDown() throws Exception {
        try {
            if (fixture != null) {
                final var removed = new CountDownLatch(3);
                onMain(() -> {
                    final var cookies = CookieManager.getInstance();
                    cookies.setCookie(fixture.url(0, "/"), fixture.seedCookie() + "=; Path=/; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(0, "/destination"), fixture.redirectCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(1, "/destination"), fixture.destinationCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                });
                assertTrue("Fixture cookie cleanup timed out", removed.await(5, TimeUnit.SECONDS));
                fixture.assertHealthy();
            }
        } finally {
            if (fakeTor != null) fakeTor.close();
            if (clientField != null) clientField.set(null, oldClient);
            if (fixture != null) fixture.close();
            if (context != null) {
                onMain(() -> CookieManager.getInstance().setAcceptCookie(oldCookies));
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    @Test public void defaultAndDeclinedConsentReturnBlockedResponseWithoutSendingPost() throws Exception {
        try (final var scenario = launch("/form")) {
            scenario.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            assertVisible(scenario, "native_forms_notice");
            tapForm(scenario, false);
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse("Default path must return a blocking response", scenario.client().nativePost.get());
            assertEquals(0, adapterPosts.get());
            assertEquals(0, count("POST", "/post"));

            load(scenario, "/form");
            awaitTitle(scenario, "native-form-ready");
            requestConsent();
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
            assertNoDialog();
            scenario.client().resetPost();
            tapForm(scenario, false);
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse(scenario.client().nativePost.get());
            assertEquals(0, adapterPosts.get());
            assertEquals(0, count("POST", "/post"));
            assertEquals(0, count("GET", "/destination"));
        }
    }

    @Test public void acceptedScriptsOffPostPreservesBytesCookiesAnd303DestinationNatively() throws Exception {
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            tapForm(scenario, false);
            awaitTitle(scenario, "native-destination-rendered");
            assertTrue("Production adapter must deliberately release this native POST", scenario.client().nativePost.get());
            assertEquals("Native body must not be reconstructed by OkHttp", 0, adapterPosts.get());
            assertPost(false, "/post", 0);
            assertDestination(scenario, 0, false);
            assertVisible(scenario, "native_forms_notice");
        }
    }

    @Test public void scriptAlternativeExplainsChoiceAndEnablesOnlyThisViewerWithoutReplay() throws Exception {
        try (final var scenario = launch("/form")) {
            final int before = fixture.receipts().size();
            onView(withId(R.id.native_forms_help)).perform(scrollTo(), click());
            onView(withText(R.string.native_forms_javascript_explanation)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            onView(withId(R.id.native_forms_javascript)).perform(scrollTo(), click());
            onView(withText(R.string.native_forms_javascript_explanation)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> assertTrue(web(activity).getSettings().getJavaScriptEnabled()));
            assertFalse("Viewer choice must not change the global script preference", SharedPreferencesUtils.isAppUseJavascript(context));
            assertEquals("Enabling scripts must not reload or submit", before, fixture.receipts().size());
            load(scenario, "/form");
            awaitTitle(scenario, "native-form-ready");
            tapForm(scenario, true);
            awaitTitle(scenario, "native-destination-rendered");
            assertEquals(1, adapterPosts.get());
            assertFalse("Scripts-on uses the adapter, not native forwarding", scenario.client().nativePost.get());
            assertPost(false, "/post", 0);
        }
        try (final var newViewer = launch("/form")) {
            newViewer.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
        }
    }

    @Test public void scriptsOffFrameSubmissionUsesSocksWithoutReplacingTheTopLevelAddress() throws Exception {
        useFakeTor();
        try (final var scenario = launch("/form-frame")) {
            approveConsent(scenario);
            tapForm(scenario, false);
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            while (count("GET", "/destination") == 0 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertTrue(scenario.client().nativePost.get());
            assertEquals(0, adapterPosts.get());
            assertPost(true, "/post", 0);
            scenario.onActivity(activity -> {
                assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                assertEquals(fixture.url(0, "/form-frame"), web(activity).getUrl());
                assertEquals(fixture.url(0, "/form-frame"), ((TextView) activity.findViewById(R.id.web_url)).getText().toString());
            });
        }
    }

    @Test public void acceptedScriptsOffPostUsesVerifiedControllerSocksWithoutDirectConnections() throws Exception {
        useFakeTor();
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            tapForm(scenario, false);
            awaitTitle(scenario, "native-destination-rendered");
            assertTrue(scenario.client().nativePost.get());
            assertEquals(0, adapterPosts.get());
            assertPost(true, "/post", 0);
            assertDestination(scenario, 0, false);
            assertEquals("Every completed fixture receipt must use SOCKS", 0, fixture.directConnections.get());
            for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
        }
    }

    @Test public void unavailableTorBlocksNativePostAndRecoveryDoesNotReplay() throws Exception {
        useFakeTor();
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            final int beforeReceipts = fixture.receipts().size();
            final int beforeDirect = fixture.directConnections.get();
            fakeTor.markUnavailable();
            tapForm(scenario, false);
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse("Unavailable selected Tor must return a blocked response", scenario.client().nativePost.get());
            assertEquals(beforeReceipts, fixture.receipts().size());
            assertEquals(beforeDirect, fixture.directConnections.get());
            assertEquals(0, adapterPosts.get());
            // B-2 lets an already-offered request wait for readiness; recovery itself must not
            // create requests. Every receipt after recovery must match a request WebView offered
            // (and that had not yet reached the fixture) before recover() ran.
            // Let WebView finish the blocked-response document (it may request a favicon) first.
            await(scenario, activity -> web(activity).getProgress() == 100, "Blocked response document");
            int stableSize = -1;
            final long quietDeadline = SystemClock.elapsedRealtime() + 5000;
            while (SystemClock.elapsedRealtime() < quietDeadline) {
                final int size = scenario.client().intercepted.size();
                if (size == stableSize) break;
                stableSize = size;
                SystemClock.sleep(1000);
            }
            final var pending = new ArrayList<>(scenario.client().intercepted);
            for (final var receipt : fixture.receipts()) pending.remove(receipt.method + " " + receipt.path);
            fakeTor.recover();
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            SystemClock.sleep(500); // bounded observation across controller/UI/proxy callbacks
            final var after = fixture.receipts();
            for (final var receipt : after.subList(beforeReceipts, after.size())) {
                assertTrue("Readiness recovery alone cannot create or resend a request: " + receipt.method + " "
                        + receipt.path + "; pending=" + pending + "; " + describe(scenario),
                        pending.remove(receipt.method + " " + receipt.path));
            }
            assertEquals("No page navigation may follow recovery", 1, count("GET", "/form"));
            assertEquals(beforeDirect, fixture.directConnections.get());
            assertEquals(0, count("POST", "/post"));
            scenario.onActivity(activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                assertEquals(View.VISIBLE, load.getVisibility());
                assertTrue(load.performClick());
            });
            // B-2/B-8: explicit Load requests the displayed address (/post) with a fresh bodyless GET.
            awaitTitle(scenario, "native-destination-rendered");
            final var reloaded = only("GET", "/post");
            assertEquals(0, reloaded.body.length);
            assertEquals(0, count("POST", "/post"));
            awaitReadyNotice(scenario);
            load(scenario, "/form");
            awaitTitle(scenario, "native-form-ready");
            scenario.client().resetPost();
            tapForm(scenario, false);
            final long deadline = SystemClock.elapsedRealtime() + 15000;
            while (count("GET", "/destination") < 2 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            awaitTitle(scenario, "native-destination-rendered");
            final var post = only("POST", "/post");
            assertTrue(post.proxied);
            assertArrayEquals(NativePostProxyFixture.BODY.getBytes(StandardCharsets.US_ASCII), post.body);
            assertEquals(2, count("GET", "/destination"));
            for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
            assertEquals(0, fixture.directConnections.get());
            assertEquals(0, adapterPosts.get());
        }
    }

    @Test public void nativeProxyFailureWhileControllerIsReadyDoesNotFallBackOrReplayOnResume() throws Exception {
        useFakeTor();
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            final int beforeReceipts = fixture.receipts().size();
            final int beforeDirect = fixture.directConnections.get();
            final int beforeProxied = fixture.proxyConnections.get();
            fixture.stopProxy(); // Test hook retains both TLS collectors and closes SOCKS accepts/tunnels.
            assertEquals(TorController.State.READY, fakeTor.controller().snapshot().state);
            final var client = scenario.client();
            tapForm(scenario, false);
            assertTrue("Production must release the approved native request", client.postCompleted.await(5, TimeUnit.SECONDS));
            assertTrue(client.nativePost.get());
            assertTrue("Native main-frame proxy refusal must be reported", client.networkFailure.await(20, TimeUnit.SECONDS));
            assertEquals("Unavailable native proxy cannot use a direct endpoint", beforeDirect, fixture.directConnections.get());
            assertEquals("Unavailable native proxy cannot use a stale tunnel", beforeProxied, fixture.proxyConnections.get());
            assertEquals(beforeReceipts, fixture.receipts().size());
            assertEquals(0, count("POST", "/post"));
            assertEquals(0, count("GET", "/destination"));
            assertEquals(0, adapterPosts.get());

            scenario.scenario.moveToState(Lifecycle.State.CREATED);
            scenario.scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.installClient();
            awaitReadyNotice(scenario);
            assertNoDialog();
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            SystemClock.sleep(1000); // Bounded production lifecycle observation, not arbitrary-later retries.
            assertEquals(TorController.State.READY, fakeTor.controller().snapshot().state);
            assertEquals("Resume must not replay failed native page/form", beforeReceipts, fixture.receipts().size());
            assertEquals(beforeDirect, fixture.directConnections.get());
            assertEquals(beforeProxied, fixture.proxyConnections.get());
            assertEquals(0, adapterPosts.get());
        }
    }

    @Test public void differentRouteViewerCannotReplaceAnExistingNativeRouteOwner() throws Exception {
        try (final var directViewer = launch("/form")) {
            approveConsent(directViewer);
            useFakeTor();
            try (final var torViewer = launchFrom(directViewer, "/form")) {
                requestConsent();
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                awaitNotice(torViewer, "native_forms_busy");
                tapForm(torViewer, false);
                assertTrue(torViewer.client().postCompleted.await(5, TimeUnit.SECONDS));
                assertFalse("Conflicting route cannot be released to native transport", torViewer.client().nativePost.get());
                assertEquals(0, count("POST", "/post"));
                assertEquals(0, adapterPosts.get());
            }
            directViewer.scenario.moveToState(Lifecycle.State.RESUMED);
            directViewer.installClient();
            awaitReadyNotice(directViewer);
            assertNoDialog();
            assertEquals("Closing conflicting viewer must not replay old work", 0, count("POST", "/post"));
            tapForm(directViewer, false);
            awaitTitle(directViewer, "native-destination-rendered");
            assertPost(false, "/post", 0);
            assertEquals(0, adapterPosts.get());
        }
    }

    @Test public void nativeOriginChangingRedirectUsesBrowserDestinationCookie() throws Exception {
        final var seeded = new CountDownLatch(1);
        onMain(() -> CookieManager.getInstance().setCookie(fixture.url(1, "/destination"), fixture.destinationCookie()
                + "=seeded; Path=/destination; Secure; HttpOnly; SameSite=Lax", accepted -> { if (accepted) seeded.countDown(); }));
        assertTrue(seeded.await(5, TimeUnit.SECONDS));
        try (final var scenario = launch("/form-cross")) {
            approveConsent(scenario);
            tapForm(scenario, false);
            awaitTitle(scenario, "native-destination-rendered");
            assertPost(false, "/post-cross", 1);
            assertTrue("Approved native route follows browser cookie semantics across ports",
                    hasCookie(only("GET", "/destination"), fixture.destinationCookie() + "=seeded"));
            assertFalse(hasCookie(only("POST", "/post-cross"), fixture.destinationCookie() + "=seeded"));
            assertDestination(scenario, 1, false);
            assertEquals(0, adapterPosts.get());
        }
    }

    @Test public void consentPersistsAcrossNavigationResumeAndRecreationButNewViewerNeedsChoice() throws Exception {
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            load(scenario, "/form-cross");
            awaitTitle(scenario, "native-form-ready");
            assertNoDialog();
            final int before = fixture.receipts().size();
            scenario.scenario.moveToState(Lifecycle.State.CREATED);
            scenario.scenario.moveToState(Lifecycle.State.RESUMED);
            assertNoDialog();
            assertVisible(scenario, "native_forms_enable");
            scenario.scenario.recreate();
            scenario.installClient();
            assertNoDialog();
            awaitReadyNotice(scenario);
            assertEquals("Lifecycle must not replay the earlier page", before, fixture.receipts().size());
            // Explicit app Load follows recreation; no direct WebView load bypasses app controls.
            scenario.onActivity(activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                assertEquals(View.VISIBLE, load.getVisibility());
                assertTrue(load.performClick());
            });
            awaitTitle(scenario, "native-form-ready");
            scenario.installClient(); // Load runs configureViewer(), restoring the production client.
            tapForm(scenario, false);
            awaitTitle(scenario, "native-destination-rendered");
            assertPost(false, "/post-cross", 1);
            assertEquals(0, adapterPosts.get());
        }
        try (final var nextViewer = launch("/form")) {
            assertVisible(nextViewer, "native_forms_enable");
            requestConsent();
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
        }
    }

    @Test public void initialNativePostHonorsActualDropAndStepButtonsBeforeDispatch() throws Exception {
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            setDebug(scenario, true);
            tapForm(scenario, false);
            await(scenario, activity -> activity.findViewById(R.id.action_drop).isEnabled(), "Initial native POST debugger hold");
            assertEquals("Held native POST must not have reached the wire", 0, count("POST", "/post"));
            scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.action_drop).performClick()));
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse("DROP must return a response rather than native dispatch", scenario.client().nativePost.get());
            assertEquals(0, count("POST", "/post"));
            assertEquals(0, count("GET", "/destination"));
            setDebug(scenario, false);
            load(scenario, "/form");
            awaitTitle(scenario, "native-form-ready");
            scenario.client().resetPost();
            setDebug(scenario, true);
            tapForm(scenario, false);
            await(scenario, activity -> activity.findViewById(R.id.action_step).isEnabled(), "Native POST STEP hold");
            assertEquals(0, count("POST", "/post"));
            scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.action_step).performClick()));
            // The viewer may expose further pre-dispatch inspection checkpoints.
            // Advance those through the real STEP control, checking the wire stays
            // empty at each hold, rather than assuming a particular checkpoint count.
            for (int checkpoint = 0; checkpoint < 4 && !scenario.client().postCompleted.await(250, TimeUnit.MILLISECONDS); checkpoint++) {
                await(scenario, activity -> activity.findViewById(R.id.action_step).isEnabled(), "Next native POST STEP checkpoint");
                assertEquals(0, count("POST", "/post"));
                scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.action_step).performClick()));
            }
            assertTrue("STEP must eventually release the original POST", scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            awaitTitle(scenario, "native-destination-rendered");
            assertTrue(scenario.client().nativePost.get());
            assertPost(false, "/post", 0);
            assertEquals(0, adapterPosts.get());
            setDebug(scenario, false);
        }
    }

    @Test public void destructionWhileInitialNativePostIsHeldDoesNotDispatchOrReplay() throws Exception {
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            setDebug(scenario, true);
            tapForm(scenario, false);
            await(scenario, activity -> activity.findViewById(R.id.action_drop).isEnabled(), "Native POST lifecycle hold");
            final var callback = scenario.client();
            scenario.close();
            assertTrue("Destroyed Activity must release the waiting interceptor", callback.postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse(callback.nativePost.get());
            assertEquals(0, count("POST", "/post"));
            assertEquals(0, count("GET", "/destination"));
        }
        try (final var nextViewer = launch("/form")) {
            assertVisible(nextViewer, "native_forms_enable");
            assertEquals("A new viewer cannot inherit or replay old native work", 0, count("POST", "/post"));
        }
    }

    @Test public void scriptsOnFormStillUsesExistingOkHttpBodyAndRedirectAdapter() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launch("/form")) {
            scenario.onActivity(activity -> assertTrue(web(activity).getSettings().getJavaScriptEnabled()));
            tapForm(scenario, true);
            awaitTitle(scenario, "native-destination-rendered");
            assertFalse("Scripts-ON POST must remain intercepted", scenario.client().nativePost.get());
            assertEquals("Exactly one reconstructed POST must use selected OkHttp", 1, adapterPosts.get());
            assertPost(false, "/post", 0);
            assertDestination(scenario, 0, true);
        }
    }

    private NativeScenario launch(final String path) throws Exception {
        final var result = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, path))));
        try {
            awaitTitle(result, "native-form-ready");
            result.installClient();
            return result;
        } catch (Throwable error) { result.close(); throw error; }
    }

    private NativeScenario launchFrom(final NativeScenario parent, final String path) throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(WebActivity.class.getName(), null, false);
        final NativeScenario result;
        try {
            parent.onActivity(activity -> activity.startActivity(new Intent(activity, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, path))));
            final var started = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
            assertNotNull("Child viewer did not start", started);
            result = new NativeScenario(started);
        } finally { instrumentation.removeMonitor(monitor); }
        try {
            awaitTitle(result, "native-form-ready");
            result.installClient();
            return result;
        } catch (Throwable error) { result.close(); throw error; }
    }

    private final class NativeScenario implements AutoCloseable {
        final ActivityScenario<WebActivity> scenario;
        // ActivityScenario.launch clears the task; a viewer started by another viewer keeps both alive.
        final WebActivity child;
        final List<PinnedDelegatingClient> clients = new ArrayList<>();
        boolean closed;
        NativeScenario(final ActivityScenario<WebActivity> scenario) { this.scenario = scenario; this.child = null; }
        NativeScenario(final WebActivity child) { this.scenario = null; this.child = child; }
        void onActivity(final ActivityScenario.ActivityAction<WebActivity> action) {
            if (scenario != null) { scenario.onActivity(action); return; }
            onMain(() -> {
                if (child.isDestroyed()) throw new NullPointerException("Child viewer has been destroyed already");
                action.perform(child);
            });
        }
        PinnedDelegatingClient client() { return clients.get(clients.size() - 1); }
        void installClient() {
            onActivity(activity -> {
                final var view = web(activity);
                final var original = view.getWebViewClient();
                assertNotNull("Production inspector must already be installed", original);
                if (original instanceof PinnedDelegatingClient) return;
                final var wrapped = new PinnedDelegatingClient(original);
                clients.add(wrapped);
                view.setWebViewClient(wrapped);
            });
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (scenario != null) {
                try { scenario.onActivity(activity -> web(activity).clearSslPreferences()); }
                finally { scenario.close(); }
                return;
            }
            onMain(() -> {
                if (!child.isDestroyed()) { web(child).clearSslPreferences(); child.finish(); }
            });
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            while (!child.isDestroyed() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertTrue("Child viewer was not destroyed", child.isDestroyed());
        }
    }

    /** Keep this forwarding list in sync with every production WebViewClient override. */
    private final class PinnedDelegatingClient extends WebViewClient {
        final WebViewClient delegate;
        volatile CountDownLatch postCompleted = new CountDownLatch(1), networkFailure = new CountDownLatch(1);
        volatile CountDownLatch navigationFinished = new CountDownLatch(0);
        volatile String expectedNavigation;
        final AtomicBoolean nativePost = new AtomicBoolean();
        /** "METHOD /path" for every request WebView offered while this wrapper was installed. */
        final List<String> intercepted = java.util.Collections.synchronizedList(new ArrayList<>());
        PinnedDelegatingClient(final WebViewClient delegate) { this.delegate = delegate; }
        void resetPost() { nativePost.set(false); postCompleted = new CountDownLatch(1); }
        @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final WebResourceRequest request) {
            final boolean post = "POST".equals(request.getMethod());
            intercepted.add(request.getMethod() + " " + request.getUrl().getPath());
            final var completed = postCompleted;
            try {
                final var response = delegate.shouldInterceptRequest(view, request);
                if (post) nativePost.set(response == null);
                return response;
            } finally { if (post) completed.countDown(); }
        }
        @SuppressWarnings("deprecation")
        @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final String url) {
            return delegate.shouldInterceptRequest(view, url);
        }
        @Override public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) {
            return delegate.shouldOverrideUrlLoading(view, request);
        }
        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(final WebView view, final String url) {
            return delegate.shouldOverrideUrlLoading(view, url);
        }
        @Override public void onPageStarted(final WebView view, final String url, final Bitmap icon) { delegate.onPageStarted(view, url, icon); }
        @Override public void onPageFinished(final WebView view, final String url) {
            delegate.onPageFinished(view, url);
            if (url.equals(expectedNavigation)) navigationFinished.countDown();
        }
        @Override public void onPageCommitVisible(final WebView view, final String url) { delegate.onPageCommitVisible(view, url); }
        @Override public void doUpdateVisitedHistory(final WebView view, final String url, final boolean reload) { delegate.doUpdateVisitedHistory(view, url, reload); }
        @Override public void onReceivedError(final WebView view, final WebResourceRequest request, final WebResourceError error) {
            delegate.onReceivedError(view, request, error);
            if (request.isForMainFrame()) networkFailure.countDown();
        }
        @Override public void onReceivedHttpError(final WebView view, final WebResourceRequest request, final WebResourceResponse response) {
            delegate.onReceivedHttpError(view, request, response);
        }
        @Override public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request, final int threat, final SafeBrowsingResponse response) {
            delegate.onSafeBrowsingHit(view, request, threat, response);
        }
        @Override public boolean onRenderProcessGone(final WebView view, final RenderProcessGoneDetail detail) {
            return delegate.onRenderProcessGone(view, detail);
        }
        @Override public void onReceivedSslError(final WebView view, final SslErrorHandler handler, final SslError error) {
            final var saved = SslCertificate.saveState(error.getCertificate());
            final byte[] cert = saved == null ? null : saved.getByteArray("x509-certificate");
            if (fixture.containsUrl(error.getUrl()) && Arrays.equals(fixture.certificate, cert)) handler.proceed();
            else handler.cancel();
        }
    }

    private int id(final String name) {
        final int result = context.getResources().getIdentifier(name, "id", context.getPackageName());
        assertTrue("Missing candidate UI resource: " + name, result != 0);
        return result;
    }
    private void requestConsent() {
        onView(withId(id("native_forms_enable"))).perform(scrollTo(), click());
        onView(withText(text("native_forms_warning"))).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button1)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button2)).inRoot(isDialog()).check(matches(isDisplayed()));
    }
    private void approveConsent(final NativeScenario scenario) {
        requestConsent();
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
        assertNoDialog();
        awaitReadyNotice(scenario);
        assertVisible(scenario, "native_forms_notice");
    }
    private String text(final String name) {
        final int resource = context.getResources().getIdentifier(name, "string", context.getPackageName());
        assertTrue("Missing candidate string resource: " + name, resource != 0);
        return context.getString(resource);
    }
    private void awaitReadyNotice(final NativeScenario scenario) {
        awaitNotice(scenario, "native_forms_enabled");
    }
    private void awaitNotice(final NativeScenario scenario, final String message) {
        await(scenario, activity -> {
            final View notice = activity.findViewById(id("native_forms_notice"));
            final TextView content = activity.findViewById(id("native_forms_status"));
            assertNotNull("Native notice must provide localized status", content);
            return notice.getVisibility() == View.VISIBLE && text(message).contentEquals(content.getText());
        }, "Native forwarding status " + message);
    }
    private void useFakeTor() {
        SharedPreferencesUtils.setAppUseTor(context, true);
        fakeTor = new TorFixtureController(new InetSocketAddress("127.0.0.1", fixture.proxyPort()),
                endpoint -> fixtureClient.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build());
    }
    private static void assertNoDialog() { onView(withId(android.R.id.message)).check(doesNotExist()); }
    private void assertVisible(final NativeScenario scenario, final String name) {
        scenario.onActivity(activity -> assertEquals(name, View.VISIBLE, activity.findViewById(id(name)).getVisibility()));
    }
    private static void setDebug(final NativeScenario scenario, final boolean enabled) {
        scenario.onActivity(activity -> {
            if (activity.findViewById(R.id.advanced_layout).getVisibility() != View.VISIBLE)
                assertTrue(activity.findViewById(R.id.advanced).performClick());
            final CompoundButton toggle = activity.findViewById(R.id.enable_debug_switch);
            // CompoundButton.performClick() returns false without an OnClickListener; assert the state.
            if (toggle.isChecked() != enabled) toggle.performClick();
            assertEquals(enabled, toggle.isChecked());
        });
    }
    private void load(final NativeScenario scenario, final String path) throws Exception {
        scenario.installClient(); // configureViewer() may have restored the production client.
        final var client = scenario.client();
        client.expectedNavigation = fixture.url(0, path);
        client.navigationFinished = new CountDownLatch(1);
        scenario.onActivity(activity -> web(activity).loadUrl(client.expectedNavigation));
        assertTrue("Explicit fixture navigation did not finish", client.navigationFinished.await(15, TimeUnit.SECONDS));
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void onMain(final Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private void awaitTitle(final NativeScenario scenario, final String title) {
        try {
            await(scenario, activity -> title.equals(web(activity).getTitle()), "Renderer title " + title);
        } catch (AssertionError timeout) {
            throw new AssertionError(timeout.getMessage() + "; " + describe(scenario), timeout);
        }
    }
    /** Synthetic fixture state only: no production URL, cookie or body values are involved. */
    private String describe(final NativeScenario scenario) {
        final var state = new StringBuilder();
        try {
            scenario.onActivity(activity -> {
                final var view = web(activity);
                state.append("url=").append(view.getUrl()).append(" title=").append(view.getTitle())
                        .append(" progress=").append(view.getProgress()).append(" visibleText=[");
                appendVisibleText(activity.getWindow().getDecorView(), state);
                state.append(']');
            });
        } catch (Throwable unavailable) { state.append("activity=").append(unavailable); }
        state.append(" receipts=[");
        for (final var receipt : fixture.receipts()) state.append(receipt.method).append(' ').append(receipt.path)
                .append(receipt.proxied ? "(socks)" : "").append(';');
        state.append("] direct=").append(fixture.directConnections.get())
                .append(" socks=").append(fixture.socksConnections.get())
                .append(" adapterPosts=").append(adapterPosts.get());
        return state.toString();
    }
    private static void appendVisibleText(final View view, final StringBuilder out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView && ((TextView) view).length() > 0)
            out.append(((TextView) view).getText()).append('|');
        if (view instanceof android.view.ViewGroup) {
            final var group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) appendVisibleText(group.getChildAt(i), out);
        }
    }
    private static void await(final NativeScenario scenario, final Predicate<WebActivity> condition, final String description) {
        final var success = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        do {
            scenario.onActivity(activity -> success.set(condition.test(activity)));
            if (success.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail(description + " did not complete within 15 seconds");
    }
    private static void tapForm(final NativeScenario scenario, final boolean scripts) throws Exception {
        final var point = new float[2];
        final var ready = new CountDownLatch(1);
        scenario.onActivity(activity -> {
            final var view = web(activity);
            assertEquals(scripts, view.getSettings().getJavaScriptEnabled());
            view.postVisualStateCallback(26, new WebView.VisualStateCallback() {
                @Override public void onComplete(final long requestId) { ready.countDown(); }
            });
        });
        assertTrue("Native form was not painted", ready.await(5, TimeUnit.SECONDS));
        await(scenario, activity -> {
            final var view = web(activity);
            final int height = Math.round(220 * view.getScale());
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), height), true);
            final var origin = new int[2]; view.getLocationOnScreen(origin);
            final var visible = new Rect();
            if (!view.getGlobalVisibleRect(visible)
                    || !visible.intersect(origin[0], origin[1], origin[0] + view.getWidth(), origin[1] + height)) return false;
            point[0] = visible.exactCenterX(); point[1] = visible.exactCenterY();
            return true;
        }, "Visible native form button");
        final long downAt = SystemClock.uptimeMillis();
        final var down = MotionEvent.obtain(downAt, downAt, MotionEvent.ACTION_DOWN, point[0], point[1], 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(down); } finally { down.recycle(); }
        SystemClock.sleep(60);
        final var up = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point[0], point[1], 0);
        up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(up); } finally { up.recycle(); }
    }
    private int count(final String method, final String path) {
        int count = 0;
        for (final var receipt : fixture.receipts()) if (method.equals(receipt.method) && path.equals(receipt.path)) count++;
        return count;
    }
    private NativePostProxyFixture.Receipt only(final String method, final String path) {
        assertEquals("Expected exactly one " + method + " " + path, 1, count(method, path));
        for (final var receipt : fixture.receipts()) if (method.equals(receipt.method) && path.equals(receipt.path)) return receipt;
        throw new AssertionError("Missing synthetic receipt");
    }
    private static boolean hasCookie(final NativePostProxyFixture.Receipt receipt, final String token) {
        return Arrays.asList(receipt.headers.getOrDefault("cookie", "").split(";\\s*")).contains(token);
    }
    private void assertPost(final boolean proxied, final String postPath, final int destinationOrigin) {
        final var post = only("POST", postPath);
        final var destination = only("GET", "/destination");
        assertEquals(0, post.origin); assertEquals(proxied, post.proxied);
        assertArrayEquals(NativePostProxyFixture.BODY.getBytes(StandardCharsets.US_ASCII), post.body);
        assertEquals(destinationOrigin, destination.origin); assertEquals(proxied, destination.proxied);
        assertEquals(0, destination.body.length);
        assertTrue(hasCookie(post, fixture.seedCookie() + "=ready"));
        assertTrue(hasCookie(destination, fixture.redirectCookie() + "=issued"));
        if (proxied) assertEquals("Native SOCKS route must not connect directly", 0, fixture.directConnections.get());
    }
    private void assertDestination(final NativeScenario scenario, final int origin, final boolean scripts) {
        scenario.onActivity(activity -> {
            assertEquals(scripts, web(activity).getSettings().getJavaScriptEnabled());
            assertEquals(fixture.url(origin, "/destination"), web(activity).getUrl());
            final TextView address = activity.findViewById(R.id.web_url);
            assertEquals("Viewer address must reflect native redirect destination",
                    fixture.url(origin, "/destination"), address.getText().toString());
        });
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            final var root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if (root != null) try { if (hasRendererText(root, false)) return; } finally { root.recycle(); }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Destination bytes were not visible in the renderer accessibility tree");
    }
    private static boolean hasRendererText(final android.view.accessibility.AccessibilityNodeInfo node, final boolean parentWeb) {
        final boolean inWeb = parentWeb || "android.webkit.WebView".contentEquals(node.getClassName() == null ? "" : node.getClassName());
        if (inWeb && node.getText() != null && node.getText().toString().contains("Native destination café")) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            final var child = node.getChild(i);
            if (child != null) try { if (hasRendererText(child, inWeb)) return true; } finally { child.recycle(); }
        }
        return false;
    }
}
