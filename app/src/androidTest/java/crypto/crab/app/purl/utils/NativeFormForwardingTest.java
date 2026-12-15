package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.Matchers.containsString;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicReference;
import android.os.Handler;
import android.os.Looper;
import java.util.function.Consumer;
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

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CleanupPreview;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.ui.web.ViewerDeviceDisclosures;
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
    // Controlled Tor methods own an actual coordinator bound to their exact fake controller.
    private boolean ownedTorSelected, ownedCoordinatorInstalled;
    private NativeFormProxyCoordinator previousCoordinator, ownedCoordinator;
    private TorController previousController;
    private Consumer<WebView> previousDestroyObserver;
    private final List<NativeScenario> ownedScenarios = new ArrayList<>();
    private final IdentityHashMap<WebView, Boolean> ownedRenderers = new IdentityHashMap<>();
    private final IdentityHashMap<WebView, Object> ownedRendererStates = new IdentityHashMap<>();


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
        if (ownedTorSelected) { tearDownOwnedTor(); return; }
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
            verifyConsentChoiceOffered(scenario);
            tapForm(scenario, false);
            assertTrue(scenario.client().postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse("Default path must return a blocking response", scenario.client().nativePost.get());
            assertEquals(0, adapterPosts.get());
            assertEquals(0, count("POST", "/post"));

            load(scenario, "/form");
            awaitTitle(scenario, "native-form-ready");
            requestConsent(scenario);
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

    @Test public void formsWarningDismissalKeepsDetailsAndConsentAcrossRecreation() throws Exception {
        final Appearance originalAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean screenProtection = SharedPreferencesUtils.isAppProtectScreenContent(context);
        try {
            if (CleanupPreview.enabled()) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                final Appearance.Mode mode = skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin).mode(mode)));
                final String capture = skin.name().toLowerCase(java.util.Locale.ROOT) + "-direct-forms";
                try (final var scenario = launch("/form")) {
                    assertDismissalHidden(scenario);
                    final int receipts = fixture.receipts().size();
                    final int requests = viewerRequests(scenario);
                    scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.advanced).performClick()));
                    openPageControls(scenario);
                    choosePageControl(R.string.native_forms_enable);
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                    awaitReadyNotice(scenario);
                    revealCleanupControl(scenario, R.id.native_forms_dismiss);
                    await(scenario, activity -> drawn(activity.findViewById(R.id.debugger_heading)),
                            "The Inspector heading is drawn beside the Forms warning");
                    captureViewer(scenario, capture + "-before");
                    onView(withId(R.id.native_forms_dismiss)).perform(click());
                    await(scenario, activity -> !activity.findViewById(R.id.native_forms_notice).isShown()
                                    && drawn(activity.findViewById(R.id.debugger_heading)) && drawn(web(activity)),
                            "Dismissal hides the standing Forms warning while the page and Inspect stay visible");
                    assertEquals(receipts, fixture.receipts().size());
                    assertEquals(requests, viewerRequests(scenario));
                    captureViewer(scenario, capture + "-dismissed-inspect");

                    scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.debugger_heading).performClick()));
                    awaitClosedDetailsSheet(scenario);
                    assertDismissalHidden(scenario);
                    captureViewer(scenario, capture + "-dismissed-page");
                    scenario.onActivity(activity ->
                            assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick()));
                    revealCleanupControl(scenario, R.id.viewer_details_request_inspection);
                    scenario.onActivity(activity -> assertTrue(
                            activity.findViewById(R.id.viewer_details_request_inspection).performClick()));
                    await(scenario, activity -> {
                        final TextView heading = activity.findViewById(R.id.viewer_details_title);
                        final TextView detail = activity.findViewById(R.id.viewer_forms_full);
                        if (!drawn(heading) || !activity.getString(R.string.viewer_network_details).contentEquals(heading.getText())
                                || !detail.isLaidOut()) return false;
                        detail.requestRectangleOnScreen(new Rect(0, 0, detail.getWidth(),
                                Math.min(detail.getHeight(), detail.getLineHeight())), true);
                        return drawn(detail) && !activity.findViewById(R.id.debugger_heading).isShown()
                                && !activity.findViewById(R.id.native_forms_notice).isShown();
                    }, "Network details heading and Forms disclosure are on screen without the Inspector");
                    scenario.onActivity(activity -> {
                        final TextView detail = activity.findViewById(R.id.viewer_forms_full);
                        assertEquals(activity.getString(R.string.native_forms_enabled), detail.getText().toString());
                        assertEquals(true, readField(activity, "nativeFormsConsent"));
                        assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                    });
                    captureViewer(scenario, capture + "-network-details");
                    scenario.onActivity(activity ->
                            assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick()));
                    awaitClosedDetailsSheet(scenario);
                    assertCleanupPageControls(scenario, capture + "-page-controls");
                    assertEquals(receipts, fixture.receipts().size());
                    assertEquals(requests, viewerRequests(scenario));

                    scenario.scenario.recreate();
                    await(scenario, activity -> Boolean.TRUE.equals(readField(activity, "nativeFormsReady"))
                                    || activity.findViewById(R.id.tor_retry).isShown(),
                            "Recreated visit has its empty route or offers Retry");
                    if (requiresEmptyRouteRetry(scenario)) prepareEmptyRoute(scenario);
                    scenario.onActivity(activity -> {
                        assertNull("Recreation does not replay the page", web(activity).getUrl());
                        assertEquals(true, readField(activity, "nativeFormsConsent"));
                        assertFalse(activity.findViewById(R.id.native_forms_notice).isShown());
                    });
                    assertCleanupPageControls(scenario, capture + "-empty-page-controls");
                    openPageControls(scenario);
                    choosePageControl(R.string.native_forms_disable);
                    scenario.onActivity(activity -> assertEquals(false, readField(activity, "nativeFormsConsent")));
                    assertDismissalHidden(scenario);
                    assertEquals(receipts, fixture.receipts().size());
                }
                try (final var fresh = launch("/form")) {
                    assertDismissalHidden(fresh);
                    fresh.onActivity(activity -> assertEquals(false, readField(activity, "nativeFormsConsent")));
                    await(fresh, activity -> {
                        final TextView page = activity.findViewById(R.id.private_viewer_page_status);
                        return page.getText().toString().contains(activity.getString(R.string.nym_viewer_page_loaded))
                                && drawn(web(activity));
                    }, "Fresh Direct visit is visibly loaded before capture");
                    captureViewer(fresh, capture + "-fresh-visit");
                    openPageControls(fresh);
                    choosePageControl(R.string.native_forms_enable);
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                    awaitReadyNotice(fresh);
                    revealCleanupControl(fresh, R.id.native_forms_dismiss);
                    assertEquals("No presentation action submits a form", 0, count("POST", "/post"));
                }
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, current -> originalAppearance);
            if (CleanupPreview.enabled()) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, screenProtection));
        }
    }

    @Test public void dismissedFormsWarningDoesNotHideTorFailureOrReplacementRetry() throws Exception {
        useOwnedTor(TorFixtureController::withProductionTiming);
        final Appearance originalAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean capture = CleanupPreview.enabled();
        final boolean screenProtection = capture && SharedPreferencesUtils.isAppProtectScreenContent(context);
        try {
            if (capture) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                final Appearance.Mode mode = skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin).mode(mode)));
                checkTorFormsRecovery(skin.name().toLowerCase(java.util.Locale.ROOT) + "-tor-forms");
                awaitInactive(ownedCoordinator, "The preceding skin's renderer and proxy are retired");
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, current -> originalAppearance);
            if (capture) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, screenProtection));
        }
    }

    private void checkTorFormsRecovery(String capture) throws Exception {
        try (final var scenario = launch("/form")) {
            await(scenario, this::ownedTorReady, "The original Tor renderer owns its exact ready route");
            approveConsent(scenario);
            final var original = new AtomicReference<WebView>();
            scenario.onActivity(activity -> {
                original.set(web(activity));
                assertFalse("The loaded viewer uses its dock Load", activity.findViewById(R.id.tor_load_page).isShown());
            });
            final int receipts = fixture.receipts().size();
            revealCleanupControl(scenario, R.id.native_forms_dismiss);
            captureViewer(scenario, capture + "-before");
            onView(withId(R.id.native_forms_dismiss)).perform(click());
            await(scenario, activity -> !activity.findViewById(R.id.native_forms_notice).isShown() && drawn(web(activity)),
                    "Tor Forms warning is dismissed and the page remains drawn");
            captureViewer(scenario, capture + "-dismissed-page");

            fakeTor.markUnavailable();
            await(scenario, activity -> web(activity) == null
                            && activity.findViewById(R.id.tor_retry).isShown(),
                    "Tor route loss presents explicit connection Retry");
            awaitInactive(ownedCoordinator, "False readiness is retired before Retry");
            captureRecoveryOpening(scenario, capture + "-route-failure");
            revealCleanupControl(scenario, R.id.tor_retry);
            scenario.onActivity(activity -> {
                assertEquals(true, readField(activity, "nativeFormsConsent"));
                assertFalse("Route recovery owns the only Retry", activity.findViewById(R.id.native_forms_notice).isShown());
                assertEmptyTorPagePresentation(activity);
            });
            assertDismissalHidden(scenario);

            fakeTor.recover();
            await(scenario, activity -> activity.findViewById(R.id.tor_retry).isShown(), "Route Retry remains explicit");
            scenario.onActivity(activity ->
                    assertNull("Transport recovery alone must leave the retired renderer absent", web(activity)));
            assertEquals("Transport recovery alone must send no requests", receipts, fixture.receipts().size());

            revealCleanupControl(scenario, R.id.tor_retry);
            onView(withId(R.id.tor_retry)).perform(click());
            await(scenario, activity -> {
                final var current = web(activity);
                if (current == null || !ownedTorReady(activity)) return false;
                assertNotSame(original.get(), current);
                assertNull(current.getUrl());
                final View load = activity.findViewById(R.id.tor_load_page);
                return load.isShown() && load.isEnabled() && !activity.findViewById(R.id.native_forms_notice).isShown();
            }, "Replacement renderer is ready with no page or limitations banner");
            captureRecoveryOpening(scenario, capture + "-after-retry");
            revealCleanupControl(scenario, R.id.tor_load_page);
            scenario.onActivity(activity -> {
                assertEmptyTorPagePresentation(activity);
                assertFalse(activity.findViewById(R.id.tor_retry).isShown());
                assertEquals(true, readField(activity, "nativeFormsConsent"));
            });
            assertCleanupPageControls(scenario, capture + "-replacement-page-controls");
            assertEquals("Failure and Retry never replay the earlier page", receipts, fixture.receipts().size());
            final int earlierGets = count("GET", "/form");
            revealCleanupControl(scenario, R.id.tor_load_page);
            onView(withId(R.id.tor_load_page)).perform(click());
            awaitTitle(scenario, "native-form-ready");
            await(scenario, activity -> drawn(web(activity))
                            && !activity.findViewById(R.id.tor_load_page).isShown()
                            && activity.findViewById(R.id.action_reload).isShown(),
                    "A loaded recovery page replaces the primary Load with the dock action");
            assertEquals("Explicit Load sends exactly one GET", earlierGets + 1, count("GET", "/form"));
            assertEquals("Recovery does not send a form", 0, count("POST", "/post"));
            assertDismissalHidden(scenario);
            scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.advanced).performClick()));
            final var loadedRenderer = new AtomicReference<WebView>();
            scenario.onActivity(activity -> loadedRenderer.set(web(activity)));
            // Inspect may cover the viewport on a short screen. Verify the current
            // page is retained under it and fully reappears when the sheet closes.
            await(scenario, activity -> drawn(activity.findViewById(R.id.debugger_heading))
                            && web(activity) == loadedRenderer.get()
                            && "native-form-ready".equals(web(activity).getTitle()),
                    "Inspect shows its heading and retains the loaded replacement");
            captureViewer(scenario, capture + "-replacement-loaded-inspect");
            scenario.onActivity(activity -> {
                assertFalse("Inspect on the recovered page stays clear of the old Load",
                        activity.findViewById(R.id.tor_load_page).isShown());
                final var size = activity.getResources().getConfiguration();
                if (AppearanceActivity.isZorro(activity) && size.screenWidthDp <= 360
                        && size.screenHeightDp >= 560 && size.fontScale >= 1.8f) {
                    final var page = new Rect();
                    final int minimum = Math.round(26 * activity.getResources().getDisplayMetrics().density);
                    final boolean visible = web(activity).getGlobalVisibleRect(page);
                    assertTrue("The recovered page preview keeps its space above Inspect: " + page,
                            visible && page.height() >= minimum);
                }
            });
            scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.debugger_heading).performClick()));
            awaitClosedDetailsSheet(scenario);
            await(scenario, activity -> web(activity) == loadedRenderer.get() && drawn(web(activity)),
                    "Closing Inspect reveals the same loaded replacement");
            scenario.onActivity(activity -> {
                assertFalse("Closing Inspect does not restore the primary recovery Load",
                        activity.findViewById(R.id.tor_load_page).isShown());
                final RecyclerView strip = activity.findViewById(R.id.private_viewer_status_strip);
                assertTrue("Closing Inspect restores the horizontal status row", drawn(strip)
                        && strip.getLayoutManager().canScrollHorizontally());
                final View reload = activity.findViewById(R.id.action_reload);
                assertTrue("The remaining Load is reachable", drawn(reload) && reload.isEnabled());
                final var size = activity.getResources().getConfiguration();
                if (size.screenWidthDp <= 360 && size.fontScale >= 1.8f) {
                    final int target = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                    assertTrue(reload.getWidth() >= target && reload.getHeight() >= target);
                    assertNotNull(reload.getContentDescription());
                }
            });
            captureViewer(scenario, capture + "-replacement-loaded-return");

        }
    }

    private void captureRecoveryOpening(NativeScenario scenario, String name) {
        try {
            awaitFullRecoveryPresentation(scenario);
        } catch (AssertionError unreachable) {
            captureViewer(scenario, name + "-diagnostic");
            throw unreachable;
        }
        captureViewer(scenario, name);
    }

    private static void awaitFullRecoveryPresentation(NativeScenario scenario) {
        final var observation = new AtomicReference<String>();
        try {
            await(scenario, activity -> {
                final TextView message = activity.findViewById(R.id.tor_connection_message);
                final var layout = message.getLayout();
                final var textBounds = new Rect();
                final int top = message.getTotalPaddingTop();
                final View retry = activity.findViewById(R.id.tor_retry);
                final View action = retry.isShown() ? retry : activity.findViewById(R.id.tor_load_page);
                final var actionBounds = new Rect();
                final boolean messageDrawn = message.getLocalVisibleRect(textBounds);
                final boolean actionDrawn = action.getLocalVisibleRect(actionBounds);
                final int bottom = layout == null || layout.getLineCount() == 0 ? Integer.MAX_VALUE
                        : top + layout.getLineBottom(layout.getLineCount() - 1);
                final int minimum = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                observation.set("message " + textBounds + "; text height " + bottom + "; action " + actionBounds);
                return activity.hasWindowFocus() && message.isShown() && messageDrawn
                        && textBounds.top <= top && textBounds.bottom >= bottom
                        && actionDrawn && action.isShown() && action.isEnabled()
                        && actionBounds.width() == action.getWidth() && actionBounds.height() == action.getHeight()
                        && actionBounds.height() >= minimum;
            }, "The entire recovery message and primary action fit in the same viewport without scrolling");
        } catch (AssertionError failure) {
            throw new AssertionError(failure.getMessage() + " [" + observation.get() + "]", failure);
        }
    }

    private static void assertEmptyTorPagePresentation(WebActivity activity) {
        final TextView page = activity.findViewById(R.id.private_viewer_page_status);
        assertTrue("The horizontal row reports Not loaded", page.getText().toString()
                .contains(activity.getString(R.string.nym_viewer_page_not_loaded)));
        final TextView status = activity.findViewById(R.id.status);
        assertEquals("The old page completion is cleared", 0, status.length());
        assertFalse("The panel owns the route explanation", activity.findViewById(R.id.viewer_route_reason).isShown());
        assertFalse("The pinned action owns Load while the replacement is empty",
                activity.findViewById(R.id.action_reload).isShown());
        assertFalse(activity.findViewById(R.id.tor_javascript_panel).isShown());
        assertFalse(activity.findViewById(R.id.request_body_inspection_notice).isShown());
    }

    private boolean requiresEmptyRouteRetry(NativeScenario scenario) {
        final var retry = new AtomicBoolean();
        scenario.onActivity(activity -> retry.set(!Boolean.TRUE.equals(readField(activity, "nativeFormsReady"))));
        return retry.get();
    }

    private static void assertDismissalHidden(NativeScenario scenario) {
        scenario.onActivity(activity -> assertFalse(activity.findViewById(R.id.native_forms_dismiss).isShown()));
    }

    private static int viewerRequests(NativeScenario scenario) {
        final var requests = new AtomicInteger();
        scenario.onActivity(activity -> requests.set((int) readField(activity, "requestCounter")));
        return requests.get();
    }

    private void assertCleanupPageControls(NativeScenario scenario, String capture) {
        openPageControls(scenario);
        onView(withId(R.id.viewer_forms_full)).inRoot(isDialog()).check(matches(withText(R.string.native_forms_enabled)));
        onView(withText(R.string.native_forms_disable)).inRoot(isDialog()).check(matches(isDisplayed()));
        final var dialog = new AtomicReference<View>();
        if (CleanupPreview.enabled()) {
            onView(withId(R.id.debugger_dialog_close)).inRoot(isDialog()).check((view, error) -> {
                assertNull(error);
                assertTrue(drawn(view));
                dialog.set(view.getRootView());
            });
            CleanupPreview.capture(context, capture, dialog.get());
        }
        onView(withText(R.string.native_forms_javascript)).inRoot(isDialog()).perform(scrollTo())
                .check(matches(isDisplayed()));
        CleanupPreview.capture(context, capture + "-scripts", dialog.get());
        onView(withId(R.id.debugger_dialog_close)).inRoot(isDialog()).perform(click());
    }

    private void captureViewer(NativeScenario scenario, String name) {
        if (!CleanupPreview.enabled()) return;
        final var window = new AtomicReference<View>();
        scenario.onActivity(activity -> window.set(activity.getWindow().getDecorView()));
        CleanupPreview.capture(context, name, window.get());
    }

    private static boolean drawn(View view) {
        return view != null && view.isShown() && view.isLaidOut() && !view.isLayoutRequested()
                && view.getGlobalVisibleRect(new Rect());
    }

    private static void awaitClosedDetailsSheet(NativeScenario scenario) {
        await(scenario, activity -> !activity.findViewById(R.id.viewer_details_sheet).isShown()
                        && !activity.findViewById(R.id.debugger_heading).isShown() && drawn(web(activity)),
                "The full page is drawn with both Details and Inspect closed");
    }

    private void openPageControls(NativeScenario scenario) {
        await(scenario, activity -> activity.findViewById(R.id.native_forms_actions).getVisibility() == View.GONE,
                "The viewer has switched from inline Forms actions to Page controls");
        scenario.onActivity(activity -> {
            final RecyclerView strip = activity.findViewById(R.id.private_viewer_status_strip);
            if (!strip.isShown()) return;
            final var adapter = strip.getAdapter();
            int position = 0;
            while (position < adapter.getItemCount()
                    && adapter.getItemId(position) != R.id.private_viewer_scripts_status) position++;
            assertTrue(position < adapter.getItemCount());
            ((LinearLayoutManager) strip.getLayoutManager()).scrollToPositionWithOffset(position,
                    activity.findViewById(R.id.viewer_strip_scroll_left).getLayoutParams().width);
        });
        await(scenario, activity -> {
            final View status = activity.findViewById(R.id.private_viewer_scripts_status);
            if (status == null || !status.isShown()) return false;
            final String label = activity.getString(R.string.debugger_page_controls);
            return status.createAccessibilityNodeInfo().getActionList().stream().anyMatch(action ->
                    action.getId() == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
                            && label.contentEquals(action.getLabel() == null ? "" : action.getLabel()));
        }, "The visible script status advertises the Page controls action");
        revealCleanupControl(scenario, R.id.private_viewer_scripts_status);
        onView(org.hamcrest.Matchers.allOf(withId(R.id.private_viewer_scripts_status), isDisplayed())).perform(click());
        onView(withText(R.string.debugger_page_controls)).inRoot(isDialog()).check(matches(isDisplayed()));
    }

    private void revealCleanupControl(NativeScenario scenario, int id) {
        await(scenario, activity -> {
            final View view = activity.findViewById(id);
            if (view == null || !view.isLaidOut() || !view.isShown() || !view.isEnabled()) return false;
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
            final var visible = new Rect();
            return activity.hasWindowFocus() && view.getLocalVisibleRect(visible)
                    && visible.width() == view.getWidth() && visible.height() == view.getHeight();
        }, "Fully visible cleanup control " + id);
    }

    @Test public void scriptAlternativeExplainsChoiceAndEnablesOnlyThisViewerWithoutReplay() throws Exception {
        try (final var scenario = launch("/form")) {
            final int before = fixture.receipts().size();
            openPageControls(scenario);
            choosePageControl(R.string.native_forms_javascript);
            onView(withId(R.id.consent_details)).inRoot(isDialog()).perform(click());
            onView(withId(android.R.id.message)).inRoot(isDialog()).check(matches(
                    withText(containsString(context.getString(R.string.native_forms_javascript_explanation)))));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            assertEquals("Reading the explanation must not load or submit", before, fixture.receipts().size());
            openPageControls(scenario);
            choosePageControl(R.string.native_forms_javascript);
            onView(withId(R.id.consent_details)).inRoot(isDialog()).check(matches(isDisplayed()));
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
        useOwnedTor();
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
        useOwnedTor();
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
        useOwnedTor(TorFixtureController::withProductionTiming);
        try (final var scenario = launch("/form")) {
            approveConsent(scenario);
            final var oldClient = scenario.client();
            final var oldView = new AtomicReference<WebView>();
            final var oldLease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
            scenario.onActivity(activity -> {
                oldView.set(web(activity)); oldLease.set(currentOwnedLease(activity));
            });
            final var oldTransport = readyTransport();
            final int beforeReceipts = fixture.receipts().size();
            final int beforeDirect = fixture.directConnections.get();
            setDebug(scenario, true);
            tapForm(scenario, false); // Offer the actual consented form while its renderer is alive.
            await(scenario, activity -> activity.findViewById(R.id.action_drop).isShown()
                    && activity.findViewById(R.id.action_drop).isEnabled()
                    && fixture.url(0, "/post").contentEquals(((TextView) activity.findViewById(R.id.web_url)).getText()),
                    "Actual held native POST and displayed /post attribution");
            assertTrue("Real WebView offered the original POST", oldClient.intercepted.contains("POST /post"));
            assertEquals(1, oldClient.postCompleted.getCount());
            assertEquals(0, count("POST", "/post")); assertEquals(0, count("GET", "/destination"));
            assertEquals(beforeReceipts, fixture.receipts().size());
            assertEquals(beforeDirect, fixture.directConnections.get()); assertEquals(0, adapterPosts.get());

            fakeTor.markUnavailable();
            assertTrue("Revoked offered callback completes with refusal", oldClient.postCompleted.await(5, TimeUnit.SECONDS));
            assertFalse("Unavailable selected Tor must return a blocked response", oldClient.nativePost.get());
            await(scenario, activity -> web(activity) == null && !oldLease.get().isCurrent()
                    && Boolean.TRUE.equals(ownedRenderers.get(oldView.get())), "Actual old renderer destruction and lease revocation");
            awaitInactive(ownedCoordinator, "Revoked actual proxy clear/broker retirement");
            assertFalse(oldTransport.isCurrent());
            assertEquals(beforeReceipts, fixture.receipts().size());
            assertEquals(beforeDirect, fixture.directConnections.get()); assertEquals(0, adapterPosts.get());

            fakeTor.recover();
            setDebug(scenario, false); // Retired request authority is already canceled, so this cannot release it.
            SystemClock.sleep(500); // Original bounded recovery observation; no old document is read or tapped.
            assertEquals("Recovery cannot replay any canceled request", beforeReceipts, fixture.receipts().size());
            assertEquals("No page navigation may follow recovery", 1, count("GET", "/form"));
            assertEquals(beforeDirect, fixture.directConnections.get());
            assertEquals(0, count("POST", "/post")); assertEquals(0, count("GET", "/destination"));
            assertEquals(0, adapterPosts.get());
            scenario.onActivity(activity -> {
                assertNull("Recovery alone leaves the destroyed renderer absent", web(activity));
                final View retry = activity.findViewById(R.id.tor_retry);
                assertTrue("Only the actual visible enabled Retry may prepare", retry.isShown() && retry.isEnabled());
                assertTrue(retry.performClick());
            });
            await(scenario, activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                final WebView current = web(activity);
                if (current == null || !load.isShown() || !load.isEnabled()) return false;
                assertNull("Retry prepares an empty renderer and does not navigate", current.getUrl());
                assertNotSame("Retry prepares a fresh renderer", oldView.get(), current);
                currentOwnedLease(activity);
                return true;
            }, "Explicit Retry prepares current route and visible enabled Load");
            assertEquals("Retry preparation sends nothing", beforeReceipts, fixture.receipts().size());
            scenario.onActivity(activity -> {
                assertEquals(fixture.url(0, "/post"), ((TextView) activity.findViewById(R.id.web_url)).getText().toString());
                final View load = activity.findViewById(R.id.tor_load_page);
                assertTrue(load.isShown() && load.isEnabled()); assertTrue(load.performClick());
            });
            // B-2/B-8: Load requests the measured displayed /post with a fresh bodyless GET.
            awaitTitle(scenario, "native-destination-rendered");
            final var reloaded = only("GET", "/post");
            assertEquals(0, reloaded.body.length); assertTrue(reloaded.proxied);
            assertEquals(0, count("POST", "/post"));
            scenario.installClient(); // Only the new actual renderer's current production client is observed.
            scenario.onActivity(activity -> {
                final var transport = readyTransport();
                assertTrue(transport.generation > oldTransport.generation);
                assertNotSame(oldTransport.client(), transport.client()); currentOwnedLease(activity);
            });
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
            assertTrue(hasCookie(post, fixture.seedCookie() + "=ready"));
            assertEquals(2, count("GET", "/destination"));
            NativePostProxyFixture.Receipt laterDestination = null;
            for (final var receipt : fixture.receipts()) {
                assertTrue(receipt.proxied);
                if ("GET".equals(receipt.method) && "/destination".equals(receipt.path)) {
                    assertEquals(0, receipt.body.length); laterDestination = receipt;
                }
            }
            assertNotNull(laterDestination);
            // The later native303 carries its cookie; the earlier intercepted GET retains B-8 cookie policy.
            assertTrue(hasCookie(laterDestination, fixture.redirectCookie() + "=issued"));
            assertEquals(0, fixture.directConnections.get()); assertEquals(0, adapterPosts.get());
        }
    }

    @Test public void nativeProxyFailureWhileControllerIsReadyDoesNotFallBackOrReplayOnResume() throws Exception {
        useOwnedTor();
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
        useOwnedTor();
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var directViewer = launch("/form")) {
            approveConsent(directViewer);
            useFakeTor();
            final int before = fixture.receipts().size();
            // P-028: a Tor viewer needs its own route lease before loading, so the conflict blocks it outright.
            try (final var torViewer = startFrom(directViewer, "/form")) {
                await(torViewer, activity -> text("viewer_route_conflict").contentEquals(
                        ((TextView) activity.findViewById(R.id.tor_connection_message)).getText()), "Tor route busy notice");
                SystemClock.sleep(1000);
                assertEquals("A blocked Tor viewer sends nothing", before, fixture.receipts().size());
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
        try (final var retirement = new DirectFixtureRetirement(); final var scenario = launch("/form")) {
            retirement.observe(scenario);
            approveConsent(scenario);
            load(scenario, "/form-cross");
            awaitTitle(scenario, "native-form-ready");
            assertNoDialog();
            final int before = fixture.receipts().size();
            scenario.scenario.moveToState(Lifecycle.State.CREATED);
            scenario.scenario.moveToState(Lifecycle.State.RESUMED);
            assertNoDialog();
            assertVisible(scenario, "native_forms_notice");
            scenario.scenario.recreate();
            assertNoDialog();
            await(scenario, activity -> {
                final WebView view = web(activity);
                if (view == null) return false;
                assertNull("Recreation must not restore the earlier page", view.getUrl());
                final View load = activity.findViewById(R.id.tor_load_page);
                return load.isShown() && load.isEnabled()
                        && Boolean.TRUE.equals(readField(activity, "nativeFormsReady"));
            }, "Recreation prepares an empty route and offers explicit Load");
            scenario.onActivity(activity -> {
                assertFalse("Healthy Direct retirement needs no Retry", activity.findViewById(R.id.tor_retry).isShown());
                assertEquals(true, readField(activity, "nativeFormsConsent"));
            });
            assertEquals("Lifecycle must not replay the earlier page", before, fixture.receipts().size());
            // Explicit app Load follows recreation; no direct WebView load bypasses app controls.
            scenario.onActivity(activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                assertEquals(View.VISIBLE, load.getVisibility());
                assertTrue(load.performClick());
            });
            awaitTitle(scenario, "native-form-ready");
            awaitReadyNotice(scenario);
            scenario.installClient(); // Load runs configureViewer(), restoring the production client.
            tapForm(scenario, false);
            awaitTitle(scenario, "native-destination-rendered");
            assertPost(false, "/post-cross", 1);
            assertEquals(0, adapterPosts.get());
            retirement.observe(scenario);
        }
        try (final var retirement = new DirectFixtureRetirement(); final var nextViewer = launch("/form")) {
            retirement.observe(nextViewer);
            requestConsent(nextViewer);
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
        }
    }

    @Test public void initialNativePostHonorsActualDropAndStepButtonsBeforeDispatch() throws Exception {
        try (final var retirement = new DirectFixtureRetirement(); final var scenario = launch("/form")) {
            retirement.observe(scenario);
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
            retirement.observe(scenario);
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
            verifyConsentChoiceOffered(nextViewer);
            assertEquals("A new viewer cannot inherit or replay old native work", 0, count("POST", "/post"));
        }
    }

    /** P-028: a Tor viewer cannot navigate without its route lease, and nothing is replayed after Retry. */
    @Test public void torViewerWithoutRouteLeaseShowsBusyAndNeverLoadsUntilExplicitLoad() throws Exception {
        useOwnedTor();
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var directViewer = launch("/form")) {
            approveConsent(directViewer); // holds the direct (cleared-override) route lease
            useFakeTor();
            final int before = fixture.receipts().size();
            final int directBefore = fixture.directConnections.get();
            final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"));
            final var instrumentation = InstrumentationRegistry.getInstrumentation();
            final var monitor = instrumentation.addMonitor(WebActivity.class.getName(), null, false);
            final WebActivity torActivity;
            try {
                directViewer.onActivity(activity -> activity.startActivity(intent));
                torActivity = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull(torActivity);
            } finally { instrumentation.removeMonitor(monitor); }
            final var torViewer = new NativeScenario(torActivity);
            try {
                await(torViewer, activity -> text("viewer_route_conflict").contentEquals(
                        ((TextView) activity.findViewById(R.id.tor_connection_message)).getText()), "Tor route busy notice");
                SystemClock.sleep(1000);
                assertEquals("A Tor viewer without its route must not load anything", before, fixture.receipts().size());
                // Release the conflicting route, then recover explicitly.
                directViewer.onActivity(activity -> activity.finish());
                final long deadline = SystemClock.elapsedRealtime() + 10000;
                while (!directViewer.scenario.getState().equals(Lifecycle.State.DESTROYED)
                        && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
                torViewer.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_retry).performClick()));
                await(torViewer, activity -> activity.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE,
                        "Explicit load offered after route recovery");
                SystemClock.sleep(500);
                assertEquals("Route recovery alone must not load or replay", before, fixture.receipts().size());
                torViewer.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
                awaitTitle(torViewer, "native-form-ready");
                for (final var receipt : fixture.receipts().subList(before, fixture.receipts().size())) assertTrue(receipt.proxied);
                assertEquals("The Tor viewer never connects directly", directBefore, fixture.directConnections.get());
            } finally { torViewer.close(); }
        }
    }

    /** P-028: scripts-on Tor viewers have no WebRTC; scripts-on direct viewers keep it. */
    @Test public void scriptsOnTorViewerHasNoWebRtcWhileDirectViewerKeepsIt() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useOwnedTor();
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var direct = launch("/form")) {
            assertEquals("\"function\"", evaluateJs(direct, "typeof RTCPeerConnection"));
        }
        useFakeTor();
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"));
        try (final var tor = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            if (!choosePrivateScripts(tor, true, "scriptsOnTorViewerHasNoWebRtcWhileDirectViewerKeepsIt")) {
                assertUnsupportedScriptLifecycle(tor, "/form", "native-form-ready");
                return;
            }
            awaitTitle(tor, "native-form-ready");
            tor.onActivity(activity -> assertTrue(web(activity).getSettings().getJavaScriptEnabled()));
            assertEquals("\"undefined\"", evaluateJs(tor, "typeof RTCPeerConnection"));
            assertEquals("\"undefined\"", evaluateJs(tor,
                    "(function(){var f=document.createElement('iframe');document.body.appendChild(f);return typeof f.contentWindow.RTCPeerConnection;})()"));
        }
    }

    @Test public void exportedViewerIgnoresArchiveRouteExtraAndChildIsNotExported() throws Exception {
        useFakeTor();fakeTor.markUnavailable();
        var intent = new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"))
                .putExtra("crypto.crab.app.purl.archive.ROUTE_TOR", false);
        try (var viewer = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            await(viewer, activity -> {
                final View retry = activity.findViewById(R.id.tor_retry);
                return web(activity) != null && retry.isShown() && retry.isEnabled();
            }, "Global Tor blocks public viewer and offers Retry after provider startup");
            viewer.onActivity(a -> assertNull(web(a).getUrl()));
            assertTrue(fixture.receipts().isEmpty());assertEquals(0, fixture.directConnections.get());
            var info = context.getPackageManager().getActivityInfo(new android.content.ComponentName(context,
                    crypto.crab.app.purl.ui.web.ArchiveOnlineActivity.class), 0);
            assertFalse("External callers cannot invoke the route-inheriting entry", info.exported);
        }
    }

    /** P-035: explicit online confirmation refuses unavailable Tor without replay, then opens a same-route child. */
    @Test public void torArchiveLinkWaitsForRouteLeaseThenLoadsOnlyViaSocks() throws Exception {
        useFakeTor();
        fakeTor.markUnavailable();
        final int directBefore = fixture.directConnections.get();
        try (final var archive = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)))) {
            deliverImport(archive, crypto.crab.app.purl.tor.ArchiveFixtureProvider.linkUri(fixture.url(0, "/form")));
            // Ordinary archive rendering does not need the network route.
            await(archive, activity -> {
                final WebView view = web(activity);
                return view != null && "Archive link fixture".equals(view.getTitle())
                        && view.getProgress() == 100 && view.getContentHeight() > 0;
            }, "Synthetic link archive rendered");
            final var archiveUrl = new AtomicReference<String>();
            final var retained = new AtomicReference<Object>();
            archive.onActivity(activity -> {
                assertOfflineSnapshot(activity);
                archiveUrl.set(web(activity).getUrl());
                retained.set(snapshot(activity));
                assertNotNull(retained.get());
            });
            awaitArchivePaint(archive);
            onView(withId(R.id.archive_links)).perform(scrollTo(), click());
            onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            SystemClock.sleep(1500);
            archive.onActivity(activity -> {
                assertEquals("A refused link must not leave the archive", archiveUrl.get(), web(activity).getUrl());
                assertEquals("Archive link fixture", web(activity).getTitle());
            });
            assertEquals("Nothing reaches the network before the Tor route is ready", 0, fixture.receipts().size());
            fakeTor.recover();
            SystemClock.sleep(1000);
            archive.onActivity(activity -> {
                assertOfflineSnapshot(activity);
                assertSame("Transport recovery keeps the exact local bytes", retained.get(), snapshot(activity));
                assertEquals("Recovery must not follow the refused link", archiveUrl.get(), web(activity).getUrl());
            });
            assertEquals("Recovery alone sends nothing", 0, fixture.receipts().size());
            // The parent route is immutable even if Settings changed while it was open.
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            var instrumentation = InstrumentationRegistry.getInstrumentation();
            var monitor = instrumentation.addMonitor(crypto.crab.app.purl.ui.web.ArchiveOnlineActivity.class.getName(), null, false);
            try {
                awaitArchivePaint(archive);
                onView(withId(R.id.archive_links)).perform(scrollTo(), click());
                onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                WebActivity started = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull("Separate confirmed viewer", started);
                try (var child = new NativeScenario(started)) {
                    final boolean supported = privateScriptsSupported(child, "archive_child_scripts_off");
                    if (supported) {
                        onView(withText(R.string.tor_javascript_warning_title)).inRoot(isDialog()).check(matches(isDisplayed()));
                        assertTrue("The new viewer waits for its own script choice", fixture.receipts().isEmpty());
                        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // own choice: keep scripts off
                    }
                    awaitTitle(child, "native-form-ready");
                    if (!supported) verifyPrivateScriptsUnavailable(child);
                }
            } finally { instrumentation.removeMonitor(monitor); }
            archive.onActivity(activity -> {
                assertSame("Back retains the exact snapshot receipt", retained.get(), snapshot(activity));
                if (web(activity) == null) assertTrue(activity.findViewById(R.id.archive_display_snapshot).performClick());
            });
            awaitTitle(archive, "Archive link fixture");
            archive.onActivity(this::assertOfflineSnapshot);
            assertEquals(1, count("GET", "/form"));
            for (final var receipt : fixture.receipts()) assertTrue("Link traffic must use SOCKS", receipt.proxied);
            assertEquals("The archive link never connects directly", directBefore, fixture.directConnections.get());
        }
    }

    private static void awaitArchivePaint(NativeScenario archive) throws Exception {
        await(archive, activity -> {
            final WebView view = web(activity);
            return view != null && activity.hasWindowFocus() && view.getProgress() == 100;
        }, "Archive foreground and load complete");
        var painted = new CountDownLatch(1);
        archive.onActivity(a -> web(a).postVisualStateCallback(1, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { painted.countDown(); }
        }));
        assertTrue("Archive visual state ready", painted.await(5, TimeUnit.SECONDS));
    }

    /** P-035: both imported formats stay scriptless before readiness, after recovery and after resume/reimport. */
    @Test public void archiveScriptsRemainOffBeforeAndAfterTorRecovery() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        fakeTor.markUnavailable();
        final String socket = fixture.url(0, "/ws").replace("https://", "wss://");
        final var html = new java.io.File(context.getCacheDir(), "p028-probe.html");
        java.nio.file.Files.write(html.toPath(),
                crypto.crab.app.purl.tor.ArchiveFixtureProvider.probeHtml("html-probe", socket).getBytes(StandardCharsets.UTF_8));
        final var htmlUri = android.net.Uri.fromFile(html);
        final var mhtUri = crypto.crab.app.purl.tor.ArchiveFixtureProvider.probeUri(socket);
        final int directBefore = fixture.directConnections.get();
        final int socksBefore = fixture.socksConnections.get();
        try (final var archive = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)))) {
            deliverImport(archive, mhtUri);
            awaitTitle(archive, "mht-probe");
            assertNoDialog();
            deliverImport(archive, htmlUri);
            awaitTitle(archive, "html-probe");
            archive.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            fakeTor.recover();
            archive.onActivity(this::assertOfflineSnapshot);
            archive.scenario.moveToState(Lifecycle.State.CREATED);
            archive.scenario.moveToState(Lifecycle.State.RESUMED);
            deliverImport(archive, htmlUri);
            awaitTitle(archive, "html-probe");
            SystemClock.sleep(1000);
            archive.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            assertEquals("Snapshot never starts its WebSocket", socksBefore, fixture.socksConnections.get());
            assertEquals("Snapshot never connects directly", directBefore, fixture.directConnections.get());
        } finally {
            assertTrue(html.delete() || !html.exists());
        }
    }

    /**
     * P-028 review 3: Review on a page loaded scripts-off keeps that document scriptless (it never ran
     * the WebRTC removal); an explicit Load starts a new document whose scripts have no WebRTC.
     */
    @Test public void scriptsEnabledLaterStartOnlyWithANewDocumentWithoutWebRtc() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"));
        try (final var tor = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            if (!choosePrivateScripts(tor, false, "scriptsEnabledLaterStartOnlyWithANewDocumentWithoutWebRtc")) {
                assertUnsupportedScriptLifecycle(tor, "/form", "native-form-ready");
                return;
            }
            awaitTitle(tor, "native-form-ready");
            final View choice = ViewerDeviceDisclosures.reviewLoadedTorScripts(tor::onActivity, R.string.tor_javascript_off_notice);
            onView(withId(android.R.id.button2)).inRoot(withDecorView(sameInstance(choice))).perform(click());
            SystemClock.sleep(1000);
            tor.onActivity(activity -> {
                assertFalse("The scriptless document must not gain scripts", web(activity).getSettings().getJavaScriptEnabled());
                ViewerDeviceDisclosures.assertInlineTorScriptNotice(activity, R.string.tor_javascript_next_document);
                assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_load_page).getVisibility());
            });
            assertEquals("Review does not reload", 1, count("GET", "/form"));
            tor.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
            final long deadline = SystemClock.elapsedRealtime() + 15000;
            while (count("GET", "/form") < 2 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertEquals("Explicit Load fetches once", 2, count("GET", "/form"));
            await(tor, activity -> web(activity).getSettings().getJavaScriptEnabled()
                    && "native-form-ready".equals(web(activity).getTitle()), "New scripted document");
            assertEquals("\"undefined\"", evaluateJs(tor, "typeof RTCPeerConnection"));
            assertEquals("\"undefined\"", evaluateJs(tor,
                    "(function(){var f=document.createElement('iframe');document.body.appendChild(f);return typeof f.contentWindow.RTCPeerConnection;})()"));
            for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
            assertEquals(0, fixture.directConnections.get());
        }
    }

    /** P-035: ordinary JavaScript preferences and recreation cannot enable snapshot scripts. */
    @Test public void archiveControlsCannotEnableScriptsAcrossPreferencesAndRecreation() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        fakeTor.markUnavailable();
        final String socket = fixture.url(0, "/ws").replace("https://", "wss://");
        final var html = new java.io.File(context.getCacheDir(), "p028-button-probe.html");
        java.nio.file.Files.write(html.toPath(), ("<!doctype html><html><head><title>button-probe</title></head><body style='margin:0'>"
                + "<button onclick=\"document.title='clicked';new WebSocket('" + socket + "')\" "
                + "style='display:block;width:100%;height:4000px;font-size:48px'>PROBE</button></body></html>")
                .getBytes(StandardCharsets.UTF_8));
        final var htmlUri = android.net.Uri.fromFile(html);
        final int directBefore = fixture.directConnections.get();
        final int socksBefore = fixture.socksConnections.get();
        try (final var archive = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)))) {
            deliverImport(archive, htmlUri);
            awaitTitle(archive, "button-probe");
            assertNoDialog();
            archive.onActivity(activity -> {
                assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                assertEquals(View.GONE, activity.findViewById(R.id.tor_javascript_panel).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.native_forms_notice).getVisibility());
            });
            for (boolean preference : new boolean[]{false, true}) {
                archive.scenario.moveToState(Lifecycle.State.CREATED);
                SharedPreferencesUtils.setAppUseJavascript(context, preference);
                archive.scenario.moveToState(Lifecycle.State.RESUMED);
                archive.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            }
            archive.scenario.recreate();
            deliverImport(archive, htmlUri);
            awaitTitle(archive, "button-probe");
            SystemClock.sleep(1000);
            archive.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            assertEquals(socksBefore, fixture.socksConnections.get());
            assertEquals(directBefore, fixture.directConnections.get());
        } finally {
            assertTrue(html.delete() || !html.exists());
        }
    }

    /** P-035: missing archive iframes stay unfetched through route conflict, recovery and reimport. */
    @Test public void archiveIframeStaysBlockedAfterRouteRecoveryAndFreshImport() throws Exception {
        final var html = new java.io.File(context.getCacheDir(), "p028-iframe-probe.html");
        java.nio.file.Files.write(html.toPath(), ("<!doctype html><html><head><title>iframe-probe</title></head><body>"
                + "<iframe src='" + fixture.url(0, "/form") + "'></iframe></body></html>").getBytes(StandardCharsets.UTF_8));
        final var htmlUri = android.net.Uri.fromFile(html);
        useOwnedTor();
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var directViewer = launch("/form")) {
            approveConsent(directViewer); // holds the direct (cleared-override) route lease
            useFakeTor();
            final int before = fixture.receipts().size();
            final int directBefore = fixture.directConnections.get();
            final var instrumentation = InstrumentationRegistry.getInstrumentation();
            final var monitor = instrumentation.addMonitor(WebActivity.class.getName(), null, false);
            final WebActivity started;
            try {
                directViewer.onActivity(activity -> activity.startActivity(new Intent(context, WebActivity.class)));
                started = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull(started);
            } finally { instrumentation.removeMonitor(monitor); }
            final var archive = new NativeScenario(started);
            try {
                deliverImport(archive, htmlUri);
                await(archive, activity -> {
                    final WebView view = web(activity);
                    return view != null && "iframe-probe".equals(view.getTitle()) && view.getProgress() == 100;
                }, "Imported page rendered without its route");
                SystemClock.sleep(1500);
                assertEquals("The iframe fetches nothing before this viewer's Tor route", before, fixture.receipts().size());
                directViewer.onActivity(activity -> activity.finish());
                final long released = SystemClock.elapsedRealtime() + 10000;
                while (!directViewer.scenario.getState().equals(Lifecycle.State.DESTROYED)
                        && SystemClock.elapsedRealtime() < released) SystemClock.sleep(50);
                fakeTor.markUnavailable();
                archive.onActivity(this::assertOfflineSnapshot);
                fakeTor.recover();
                archive.onActivity(this::assertOfflineSnapshot);
                SystemClock.sleep(1000);
                assertEquals("Route recovery refetches nothing", before, fixture.receipts().size());
                deliverImport(archive, htmlUri); // a fresh user action
                SystemClock.sleep(1500);
                assertEquals("Fresh imports still cannot fetch missing iframe content", before, fixture.receipts().size());
                assertEquals("Never direct", directBefore, fixture.directConnections.get());
            } finally { archive.close(); }
        } finally {
            assertTrue(html.delete() || !html.exists());
        }
    }

    /** A contained document resumes normally, but route loss retires it without replay. */
    @Test public void routeLossRetiresPausedDocumentAndRequiresExplicitNewLoad() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        final var intent = new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/pause-a"));
        try (final var viewer = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            if (!choosePrivateScripts(viewer, true, "routeLossRetiresPausedDocumentAndRequiresExplicitNewLoad")) {
                assertUnsupportedScriptLifecycle(viewer, "/pause-a", "pause-a");
                return;
            }
            await(viewer, activity -> ownedTorReady(activity) && web(activity).getSettings().getJavaScriptEnabled()
                    && "pause-a".equals(web(activity).getTitle()), "Contained scripted HTTPS document");
            final var original = new AtomicReference<WebView>();
            viewer.onActivity(activity -> original.set(web(activity)));
            viewer.scenario.moveToState(Lifecycle.State.CREATED);
            viewer.scenario.moveToState(Lifecycle.State.RESUMED);
            await(viewer, activity -> ownedTorReady(activity) && web(activity).getSettings().getJavaScriptEnabled(),
                    "Unchanged contained document resumes");
            assertEquals("\"undefined\"", evaluateJs(viewer, "typeof RTCPeerConnection"));
            final int before = fixture.receipts().size();
            viewer.scenario.moveToState(Lifecycle.State.CREATED);
            fakeTor.markUnavailable();
            viewer.scenario.moveToState(Lifecycle.State.RESUMED);
            await(viewer, activity -> web(activity) == null, "Stale renderer actually retired");
            viewer.onActivity(activity -> {
                assertEquals(Boolean.TRUE, ownedRenderers.get(original.get()));
                assertFalse(members(ownedCoordinator).containsKey(original.get()));
            });
            fakeTor.recover();
            SystemClock.sleep(1000);
            viewer.onActivity(activity -> {
                assertNull("Recovered transport restores no renderer", web(activity));
            });
            assertEquals("Recovery sends no request", before, fixture.receipts().size());
            prepareEmptyRoute(viewer);
            assertEquals("Retry prepares without a page request", before, fixture.receipts().size());
            viewer.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
            await(viewer, activity -> ownedTorReady(activity) && web(activity).getSettings().getJavaScriptEnabled()
                    && "pause-a".equals(web(activity).getTitle()), "Explicit new contained document");
            viewer.onActivity(activity -> assertNotSame(original.get(), web(activity)));
            assertEquals(2, count("GET", "/pause-a"));
            assertEquals("\"undefined\"", evaluateJs(viewer, "typeof RTCPeerConnection"));
            for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
            assertEquals(0, fixture.directConnections.get());
        }
    }

    /**
     * P-028 review 5: a navigation demonstrably in flight when a scripts-on Tor viewer pauses (the
     * load and the pause run in one main-thread step, so nothing can commit in between) is not
     * replayed after resume, scripts stay off for the remaining document, and only an explicit Load
     * starts a new contained document.
     */
    @Test public void navigationInFlightAtPauseIsNotReplayedAndScriptsWaitForANewDocument() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (final var tor = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            if (!choosePrivateScripts(tor, true, "navigationInFlightAtPauseIsNotReplayedAndScriptsWaitForANewDocument")) {
                assertUnsupportedScriptLifecycle(tor, "/form", "native-form-ready");
                return;
            }
            await(tor, activity -> web(activity).getSettings().getJavaScriptEnabled()
                    && "native-form-ready".equals(web(activity).getTitle()), "Contained scripted page");
            final var activityRef = new java.util.concurrent.atomic.AtomicReference<WebActivity>();
            final var progressAtPause = new java.util.concurrent.atomic.AtomicInteger();
            tor.onActivity(activity -> {
                activityRef.set(activity);
                web(activity).loadUrl(fixture.url(0, "/destination"));
                progressAtPause.set(web(activity).getProgress());
                instrumentation.callActivityOnPause(activity);
            });
            assertTrue("The navigation was in flight at pause: progress=" + progressAtPause.get(), progressAtPause.get() < 100);
            SystemClock.sleep(2000);
            final int whilePaused = fixture.receipts().size();
            onMain(() -> instrumentation.callActivityOnResume(activityRef.get()));
            await(tor, activity -> ownedTorReady(activity), "Route lease reacquired after resume");
            SystemClock.sleep(1500);
            assertEquals("Resume does not replay the interrupted navigation", whilePaused, fixture.receipts().size());
            tor.onActivity(activity -> {
                assertFalse("Scripts stay off for the document left by the interrupted load",
                        web(activity).getSettings().getJavaScriptEnabled());
                assertEquals(text("tor_javascript_next_document"),
                        ((TextView) activity.findViewById(R.id.tor_javascript_notice)).getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_load_page).getVisibility());
            });
            final int formsBefore = count("GET", "/form");
            tor.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
            final long deadline = SystemClock.elapsedRealtime() + 15000;
            while (count("GET", "/form") <= formsBefore && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            await(tor, activity -> web(activity).getSettings().getJavaScriptEnabled()
                    && "native-form-ready".equals(web(activity).getTitle()), "Explicitly loaded contained page");
            assertEquals(formsBefore + 1, count("GET", "/form"));
            assertEquals("\"undefined\"", evaluateJs(tor, "typeof RTCPeerConnection"));
            for (final var receipt : fixture.receipts()) assertTrue(receipt.proxied);
            assertEquals(0, fixture.directConnections.get());
        }
    }

    /**
     * P-028 review 5: pausing during the about:blank replacement cancels its continuation; resume
     * loads nothing, and a new explicit Load performs the replacement and loads a contained page.
     */
    @Test public void pauseDuringBlankReplacementCancelsTheScriptedLoad() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        final var intent = new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/form"));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (final var tor = new NativeScenario(ActivityScenario.<WebActivity>launch(intent))) {
            if (!choosePrivateScripts(tor, false, "pauseDuringBlankReplacementCancelsTheScriptedLoad")) {
                assertUnsupportedScriptLifecycle(tor, "/form", "native-form-ready");
                return;
            }
            awaitTitle(tor, "native-form-ready");
            final View choice = ViewerDeviceDisclosures.reviewLoadedTorScripts(tor::onActivity, R.string.tor_javascript_off_notice);
            onView(withId(android.R.id.button2)).inRoot(withDecorView(sameInstance(choice))).perform(click());
            await(tor, activity -> activity.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE, "Explicit Load offered");
            assertEquals(1, count("GET", "/form"));
            final var activityRef = new java.util.concurrent.atomic.AtomicReference<WebActivity>();
            tor.onActivity(activity -> {
                activityRef.set(activity);
                assertTrue(activity.findViewById(R.id.tor_load_page).performClick()); // starts the about:blank step
                instrumentation.callActivityOnPause(activity);
            });
            SystemClock.sleep(2000);
            onMain(() -> instrumentation.callActivityOnResume(activityRef.get()));
            await(tor, activity -> ownedTorReady(activity), "Route lease reacquired after resume");
            SystemClock.sleep(1500);
            assertEquals("The cancelled continuation never loads", 1, count("GET", "/form"));
            tor.onActivity(activity -> {
                assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_load_page).getVisibility());
                assertTrue(activity.findViewById(R.id.tor_load_page).performClick());
            });
            final long deadline = SystemClock.elapsedRealtime() + 15000;
            while (count("GET", "/form") < 2 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            await(tor, activity -> web(activity).getSettings().getJavaScriptEnabled()
                    && "native-form-ready".equals(web(activity).getTitle()), "Explicitly loaded contained page");
            assertEquals(2, count("GET", "/form"));
            assertEquals("\"undefined\"", evaluateJs(tor, "typeof RTCPeerConnection"));
        }
    }

    /**
     * P-028 self-review: scripts chosen (Review) while a navigation is in flight with scripts off do
     * not switch on for the document that navigation leaves; it stays scriptless and its handler
     * never runs. The load and the choice run in one main-thread step, so the navigation is in
     * flight deterministically. (This checks the conservative guard; the commit-before-callback race
     * it closes cannot be produced on demand.)
     */
    @Test public void scriptsChosenDuringAnInFlightNavigationWaitForANewDocument() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        // Owned HTTPS documents use ordinary URL admission and the existing exact fixture TLS pin.
        try (final var tor = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(0, "/inflight-a"))))) {
            if (!choosePrivateScripts(tor, true, "scriptsChosenDuringAnInFlightNavigationWaitForANewDocument")) {
                assertUnsupportedScriptLifecycle(tor, "/inflight-a", "inflight-a");
                return;
            }
            await(tor, activity -> web(activity).getSettings().getJavaScriptEnabled()
                    && "inflight-a".equals(web(activity).getTitle()), "Contained scripted document");
            final View choice = ViewerDeviceDisclosures.reviewLoadedTorScripts(tor::onActivity, R.string.tor_javascript_reduced_protection);
            onView(withId(android.R.id.button2)).inRoot(withDecorView(sameInstance(choice))).check(matches(isDisplayed()));
            final var progress = new java.util.concurrent.atomic.AtomicInteger();
            tor.onActivity(activity -> {
                assertFalse("Review turns scripts off while choosing", web(activity).getSettings().getJavaScriptEnabled());
                web(activity).loadUrl(fixture.url(0, "/inflight-b"));
                progress.set(web(activity).getProgress());
                try {
                    final Field field = WebActivity.class.getDeclaredField("torJavaScriptDialog");
                    field.setAccessible(true);
                    final var dialog = (androidx.appcompat.app.AlertDialog) field.get(activity);
                    assertNotNull("The same JavaScript choice remains open during navigation", dialog);
                    assertSame(choice, dialog.getWindow().getDecorView());
                    assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick()); // continue with scripts
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            assertTrue("The navigation was in flight when scripts were chosen: progress=" + progress.get(), progress.get() < 100);
            await(tor, activity -> "inflight-b".equals(web(activity).getTitle()), "In-flight navigation committed");
            SystemClock.sleep(1000);
            tor.onActivity(activity -> {
                assertFalse("Scripts stay off for the in-flight document", web(activity).getSettings().getJavaScriptEnabled());
                ViewerDeviceDisclosures.assertInlineTorScriptNotice(activity, R.string.tor_javascript_next_document);
            });
            tapForm(tor, false);
            SystemClock.sleep(1000);
            tor.onActivity(activity -> assertEquals("Its handler never runs", "inflight-b", web(activity).getTitle()));
        }
    }

    /** P-035: a picker result before resume retains bounded ownership and opens only a scriptless snapshot. */
    @Test public void pickerResultBeforeResumeOpensSnapshotWithScriptsOff() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        useFakeTor();
        final String socket = fixture.url(0, "/ws").replace("https://", "wss://");
        final var first = new java.io.File(context.getCacheDir(), "p028-picker-a.html");
        final var html = new java.io.File(context.getCacheDir(), "p028-picker-probe.html");
        java.nio.file.Files.write(first.toPath(), "<!doctype html><html><head><title>picker-a</title></head><body>A</body></html>"
                .getBytes(StandardCharsets.UTF_8));
        java.nio.file.Files.write(html.toPath(),
                crypto.crab.app.purl.tor.ArchiveFixtureProvider.probeHtml("picker-probe", socket).getBytes(StandardCharsets.UTF_8));
        final int directBefore = fixture.directConnections.get();
        try (final var archive = new NativeScenario(ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)))) {
            deliverImport(archive, android.net.Uri.fromFile(first));
            await(archive, activity -> {
                final WebView view = web(activity);
                return view != null && !view.getSettings().getJavaScriptEnabled() && "picker-a".equals(view.getTitle());
            }, "First contained document");
            final int socksBefore = fixture.socksConnections.get();
            archive.scenario.moveToState(Lifecycle.State.STARTED); // paused for the picker
            deliverImport(archive, android.net.Uri.fromFile(html)); // result before resume
            SystemClock.sleep(500);
            archive.scenario.onActivity(activity -> assertEquals("Nothing opens while paused", "picker-a", web(activity).getTitle()));
            assertEquals(socksBefore, fixture.socksConnections.get());
            archive.scenario.moveToState(Lifecycle.State.RESUMED);
            awaitTitle(archive, "picker-probe");
            SystemClock.sleep(1000);
            archive.onActivity(activity -> assertFalse(web(activity).getSettings().getJavaScriptEnabled()));
            assertEquals("Snapshot scripts never connect", socksBefore, fixture.socksConnections.get());
            assertEquals("Never direct", directBefore, fixture.directConnections.get());
        } finally {
            assertTrue((first.delete() || !first.exists()) && (html.delete() || !html.exists()));
        }
    }

    private static void deliverImport(final NativeScenario scenario, final android.net.Uri uri) {
        scenario.onActivity(activity -> {
            try {
                final var callback = crypto.crab.app.purl.ui.web.WebViewExportActivity.class
                        .getDeclaredMethod("handleImportArchiveFileResult", androidx.activity.result.ActivityResult.class);
                callback.setAccessible(true);
                callback.invoke(activity, new androidx.activity.result.ActivityResult(android.app.Activity.RESULT_OK,
                        new Intent().setData(uri)));
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
    }

    private static String evaluateJs(final NativeScenario scenario, final String script) throws Exception {
        final var value = new java.util.concurrent.atomic.AtomicReference<String>();
        final var done = new CountDownLatch(1);
        scenario.onActivity(activity -> web(activity).evaluateJavascript(script, result -> { value.set(result); done.countDown(); }));
        assertTrue("JavaScript reply", done.await(5, TimeUnit.SECONDS));
        return value.get();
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
        final NativeScenario result = startFrom(parent, path);
        try {
            awaitTitle(result, "native-form-ready");
            result.installClient();
            return result;
        } catch (Throwable error) { result.close(); throw error; }
    }
    /** Starts a viewer from another viewer (same task) without waiting for its page. */
    private NativeScenario startFrom(final NativeScenario parent, final String path) throws Exception {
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
        return result;
    }

    private final class NativeScenario implements AutoCloseable {
        final ActivityScenario<WebActivity> scenario;
        // ActivityScenario.launch clears the task; a viewer started by another viewer keeps both alive.
        final WebActivity child;
        final List<PinnedDelegatingClient> clients = new ArrayList<>();
        boolean closed;
        NativeScenario(final ActivityScenario<WebActivity> scenario) { this.scenario = scenario; this.child = null; if (ownedTorSelected) ownedScenarios.add(this); }
        NativeScenario(final WebActivity child) { this.scenario = null; this.child = child; if (ownedTorSelected) ownedScenarios.add(this); }
        void onActivity(final ActivityScenario.ActivityAction<WebActivity> action) {
            if (scenario != null) {
                if (ownedTorSelected) BoundedActivityAction.onActivity(scenario, activity -> {
                    rememberOwnedRenderer(activity); action.perform(activity); rememberOwnedRenderer(activity);
                });
                else BoundedActivityAction.onActivity(scenario, action);
                return;
            }
            onMain(() -> {
                if (child.isDestroyed()) throw new NullPointerException("Child viewer has been destroyed already");
                if (ownedTorSelected) rememberOwnedRenderer(child);
                action.perform(child);
                if (ownedTorSelected) rememberOwnedRenderer(child);
            });
        }
        PinnedDelegatingClient client() {
            final var result = clients.get(clients.size() - 1);
            if (ownedTorSelected) onActivity(activity -> {
                assertSame("Observer belongs to current actual renderer", result.owner, web(activity));
                assertSame("Observer wraps the current production callback", result, web(activity).getWebViewClient());
            });
            return result;
        }
        void installClient() {
            onActivity(activity -> {
                final var view = web(activity);
                final var original = view.getWebViewClient();
                assertNotNull("Production inspector must already be installed", original);
                if (original instanceof PinnedDelegatingClient) return;
                final var wrapped = new PinnedDelegatingClient(view, original);
                clients.add(wrapped);
                view.setWebViewClient(wrapped);
            });
        }
        @Override public void close() {
            if (closed) return;
            if (ownedTorSelected && scenario != null) {
                if (scenario.getState() != Lifecycle.State.DESTROYED) {
                    try { onActivity(activity -> {
                        final var current = web(activity);
                        if (current != null) current.clearSslPreferences();
                        activity.finish();
                    }); } catch (AssertionError finishedDuringDispatch) {
                        if (scenario.getState() != Lifecycle.State.DESTROYED) throw finishedDuringDispatch;
                    }
                    final long deadline = SystemClock.elapsedRealtime() + 10000;
                    while (scenario.getState() != Lifecycle.State.DESTROYED && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
                    assertEquals("Owned Activity must actually be destroyed before framework close", Lifecycle.State.DESTROYED, scenario.getState());
                }
                scenario.close(); closed = true; return;
            }
            closed = true;
            if (scenario != null) {
                try {
                    // A test may finish its viewer itself; a destroyed WebView has no TLS decisions left.
                    if (scenario.getState() != Lifecycle.State.DESTROYED)
                        scenario.onActivity(activity -> { final var current = web(activity); if (current != null) current.clearSslPreferences(); });
                } finally { scenario.close(); }
                return;
            }
            onMain(() -> {
                if (!child.isDestroyed()) { final var current = web(child); if (current != null) current.clearSslPreferences(); child.finish(); }
            });
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            while (!child.isDestroyed() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertTrue("Child viewer was not destroyed", child.isDestroyed());
        }
    }

    /** Keep this forwarding list in sync with every production WebViewClient override. */
    private final class PinnedDelegatingClient extends WebViewClient {
        final WebView owner;
        final WebViewClient delegate;
        volatile CountDownLatch postCompleted = new CountDownLatch(1), networkFailure = new CountDownLatch(1);
        volatile CountDownLatch navigationFinished = new CountDownLatch(0);
        volatile String expectedNavigation;
        final AtomicBoolean nativePost = new AtomicBoolean();
        /** "METHOD /path" for every request WebView offered while this wrapper was installed. */
        final List<String> intercepted = java.util.Collections.synchronizedList(new ArrayList<>());
        PinnedDelegatingClient(final WebView owner, final WebViewClient delegate) { this.owner = owner; this.delegate = delegate; }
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
    private static void choosePageControl(int label) {
        onView(withText(label)).inRoot(isDialog()).perform(scrollTo(), click());
    }

    private void verifyConsentChoiceOffered(NativeScenario scenario) {
        openPageControls(scenario);
        onView(withText(R.string.native_forms_enable)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(R.id.debugger_dialog_close)).inRoot(isDialog()).perform(click());
    }

    private void requestConsent(final NativeScenario scenario) {
        final var inline = new AtomicBoolean();
        scenario.onActivity(activity -> {
            assertEquals(false, readField(activity, "nativeFormsConsent"));
            assertFalse(web(activity).getSettings().getJavaScriptEnabled());
        });
        await(scenario, activity -> {
            final TextView page = activity.findViewById(R.id.private_viewer_page_status);
            if (page == null || !activity.getString(R.string.nym_viewer_page_loaded).contentEquals(page.getText())) return false;
            inline.set(activity.findViewById(R.id.native_forms_actions).isShown());
            return true;
        }, "Loaded viewer has its Forms controls");
        if (inline.get()) {
            await(scenario, activity -> {
                final View button = activity.findViewById(R.id.native_forms_enable);
                if (!button.isShown() || !button.isEnabled() || button.getHeight() == 0) return false;
                final var visible = new Rect();
                button.requestRectangleOnScreen(new Rect(0, 0, button.getWidth(), button.getHeight()), true);
                return button.getGlobalVisibleRect(visible) && visible.width() == button.getWidth()
                        && visible.height() == button.getHeight();
            }, "Inline Tor Forms consent action is fully visible");
            onView(withId(R.id.native_forms_enable)).perform(click());
        } else {
            await(scenario, activity -> !activity.findViewById(R.id.native_forms_actions).isShown(),
                    "Loaded viewer offers compact Page controls");
            openPageControls(scenario);
            choosePageControl(R.string.native_forms_enable);
        }
        scenario.onActivity(activity -> {
            final var dialog = (androidx.appcompat.app.AlertDialog) readField(activity, "nativeFormsDialog");
            assertNotNull("The visible Forms action must open its confirmation", dialog);
            assertTrue(dialog.isShowing());
        });
        onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription(text("native_forms_warning"))).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button1)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button2)).inRoot(isDialog()).check(matches(isDisplayed()));
    }
    private void approveConsent(final NativeScenario scenario) {
        requestConsent(scenario);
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

    /** Actual provider/production result; never override the feature or suppress a failed action. */
    private boolean privateScriptsSupported(final NativeScenario scenario, final String use) {
        final var supported = new AtomicBoolean();
        await(scenario, activity -> {
            if (web(activity) == null) return false;
            supported.set((boolean) readField(activity, "torScriptsContainable"));
            if (!supported.get()) assertPrivateScriptsUnavailable(activity);
            return true;
        }, "Actual script containment capability");
        scenario.onActivity(activity -> {
            final boolean documentStart = androidx.webkit.WebViewFeature.isFeatureSupported(
                    androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT);
            if (supported.get()) assertTrue("Containment requires document-start support", documentStart);
            else assertPrivateScriptsUnavailable(activity);
            final String report = "script_case=" + use + ",containable=" + supported.get()
                    + ",documentStart=" + documentStart + ",sdk=" + android.os.Build.VERSION.SDK_INT;
            android.util.Log.i("P053NativeScripts", report);
            final var status = new android.os.Bundle(); status.putString("p053_native_scripts", report);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
        });
        return supported.get();
    }

    private boolean choosePrivateScripts(final NativeScenario scenario, final boolean enabled, final String use) {
        if (!privateScriptsSupported(scenario, use)) return false;
        onView(withText(R.string.tor_javascript_warning_title)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(enabled ? android.R.id.button2 : android.R.id.button1)).inRoot(isDialog()).perform(click());
        return true;
    }

    private void assertPrivateScriptsUnavailable(final WebActivity activity) {
        assertFalse(web(activity).getSettings().getJavaScriptEnabled());
        assertTrue("Local refusal preserves the ordinary preference", SharedPreferencesUtils.isAppUseJavascript(activity));
        final TextView notice = activity.findViewById(R.id.tor_javascript_notice);
        assertEquals(activity.getString(R.string.tor_javascript_unavailable), notice.getText().toString());
        assertEquals(View.GONE, activity.findViewById(R.id.tor_javascript_choice).getVisibility());
        final var dialog = (androidx.appcompat.app.AlertDialog) readField(activity, "torJavaScriptDialog");
        assertTrue(dialog == null || !dialog.isShowing());
    }

    private void verifyPrivateScriptsUnavailable(final NativeScenario scenario) {
        scenario.onActivity(this::assertPrivateScriptsUnavailable);
        ViewerDeviceDisclosures.assertLoadedUnsupportedScripts(scenario::onActivity);
    }

    /** Unsupported providers execute refusal, route-loss, no-replay and explicit recovery checks. */
    private void assertUnsupportedScriptLifecycle(final NativeScenario scenario, final String path, final String title) {
        awaitTitle(scenario, title);
        await(scenario, this::ownedTorReady, "Actual scripts-off Tor lease");
        final int before = fixture.receipts().size();
        final int pageBefore = count("GET", path);
        final int directBefore = fixture.directConnections.get();
        final var original = new AtomicReference<WebView>();
        verifyPrivateScriptsUnavailable(scenario);
        scenario.onActivity(activity -> original.set(web(activity)));
        scenario.scenario.moveToState(Lifecycle.State.CREATED);
        scenario.scenario.moveToState(Lifecycle.State.RESUMED);
        await(scenario, this::ownedTorReady, "Unavailable scripts retain a current route after resume");
        verifyPrivateScriptsUnavailable(scenario);
        assertEquals("Resume never replays the scripts-off page", before, fixture.receipts().size());
        scenario.scenario.moveToState(Lifecycle.State.CREATED);
        fakeTor.markUnavailable();
        scenario.scenario.moveToState(Lifecycle.State.RESUMED);
        await(scenario, activity -> web(activity) == null, "Route loss retires the original scripts-off renderer");
        scenario.onActivity(activity -> {
            assertEquals(Boolean.TRUE, ownedRenderers.get(original.get()));
            assertFalse(members(ownedCoordinator).containsKey(original.get()));
        });
        fakeTor.recover();
        scenario.onActivity(activity -> assertNull("Recovery restores no document", web(activity)));
        assertEquals("Transport recovery sends nothing", before, fixture.receipts().size());
        prepareEmptyRoute(scenario);
        assertEquals("Retry prepares without replay", before, fixture.receipts().size());
        scenario.onActivity(activity -> {
            assertPrivateScriptsUnavailable(activity);
            ViewerDeviceDisclosures.assertInlineTorScriptNotice(activity, R.string.tor_javascript_unavailable);
            assertTrue(activity.findViewById(R.id.tor_load_page).performClick());
        });
        awaitTitle(scenario, title);
        await(scenario, this::ownedTorReady, "Explicit new scripts-off page has its own current lease");
        verifyPrivateScriptsUnavailable(scenario);
        scenario.onActivity(activity -> assertNotSame(original.get(), web(activity)));
        assertEquals("Explicit Load fetches exactly once", pageBefore + 1, count("GET", path));
        for (final var receipt : fixture.receipts().subList(before, fixture.receipts().size())) assertTrue(receipt.proxied);
        assertEquals("Unsupported scripts never use direct transport", directBefore, fixture.directConnections.get());
        assertEquals("No native form was authorized", 0, adapterPosts.get());
        assertEquals(0, count("POST", "/post"));
    }

    private void prepareEmptyRoute(final NativeScenario scenario) {
        await(scenario, activity -> activity.findViewById(R.id.tor_retry).isShown()
                && activity.findViewById(R.id.tor_retry).isEnabled(), "Explicit empty-route Retry reachable");
        scenario.onActivity(activity -> assertTrue(activity.findViewById(R.id.tor_retry).performClick()));
        await(scenario, activity -> {
            final var view = web(activity);
            final var load = activity.findViewById(R.id.tor_load_page);
            if (view == null || !load.isShown() || !load.isEnabled()) return false;
            assertNull("Retry never loads a page", view.getUrl());
            if (ownedTorSelected) currentOwnedLease(activity);
            else assertEquals(true, readField(activity, "nativeFormsReady"));
            return true;
        }, "Current empty renderer and separate explicit Load");
    }
    private void awaitNotice(final NativeScenario scenario, final String message) {
        await(scenario, activity -> {
            final View notice = activity.findViewById(id("native_forms_notice"));
            final TextView content = activity.findViewById(id("native_forms_status"));
            assertNotNull("Native notice must provide localized status", content);
            return notice.getVisibility() == View.VISIBLE && text(message).contentEquals(content.getText());
        }, "Native forwarding status " + message);
    }
    /** Temporary actual production coordinator for the controlled Tor method. */
    private void useOwnedTor() {
        useOwnedTor(TorFixtureController::new);
    }

    @FunctionalInterface
    private interface TorFixtureFactory {
        TorFixtureController create(InetSocketAddress endpoint,
                java.util.function.Function<InetSocketAddress, OkHttpClient> clientFactory);
    }

    private void useOwnedTor(TorFixtureFactory fixtureFactory) {
        assertFalse("A selected method may allocate one owned coordinator", ownedTorSelected);
        ownedTorSelected = true;
        ownedMain(() -> {
            previousController = TorController.get(context);
            previousCoordinator = NativeFormProxyCoordinator.getInstance(context);
        });
        awaitInactive(previousCoordinator, "Previous actual coordinator must drain before replacement");
        SharedPreferencesUtils.setAppUseTor(context, true);
        fakeTor = fixtureFactory.create(new InetSocketAddress("127.0.0.1", fixture.proxyPort()),
                endpoint -> fixtureClient.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build());
        ownedMain(() -> {
            assertTrue("Previous coordinator is still inactive and detached", detached(previousCoordinator));
            previousDestroyObserver = destroyObserver();
            assertNull("No unowned renderer-destruction observer may be overwritten", previousDestroyObserver);
            assertSame(previousCoordinator, swapCoordinator(previousCoordinator, null));
            ownedCoordinatorInstalled = true;
            ownedCoordinator = NativeFormProxyCoordinator.getInstance(context); // Actual AndroidBackend factory.
            assertEquals("Production AndroidX proxy backend required", "AndroidBackend", readField(ownedCoordinator, "backend").getClass().getSimpleName());
            final var source = readField(ownedCoordinator, "source");
            assertEquals("Controller source must be production", "ControllerSource", source.getClass().getSimpleName());
            assertSame("Coordinator captures this exact current fake", fakeTor.controller(), readField(source, "controller"));
            assertSame(fakeTor.controller(), TorController.get(context));
            final var route = readyTransport();
            assertTrue(route.isCurrent());
            assertEquals(new InetSocketAddress("127.0.0.1", fixture.proxyPort()), route.endpoint);
            assertEquals(new Proxy(Proxy.Type.SOCKS, route.endpoint), route.client().proxy());
            setDestroyObserver(view -> {
                if (ownedRenderers.containsKey(view)) {
                    final var original = ownedRendererStates.get(view);
                    assertNotNull("Destruction belongs to the exact observed renderer", original);
                    if (readField(original, "lease") != null)
                        assertTrue("Actual destroy must precede exact member release", members(ownedCoordinator).containsKey(view));
                    else if (readField(original, "requestedIdentity") == null)
                        assertFalse("Renderer without a route request never acquires a native member", members(ownedCoordinator).containsKey(view));
                    ownedRenderers.put(view, true);
                }
            });
        });
    }

    private TorController.ReadyRoute readyTransport() {
        try { return fakeTor.controller().requireReadyRoute(); }
        catch (java.io.IOException unavailable) { throw new AssertionError("Controlled route must actually be current", unavailable); }
    }

    private boolean ownedTorReady(final WebActivity activity) {
        final var view = web(activity);
        if (view == null) return false;
        final var owner = readField(activity, "renderer");
        if (owner == null || Boolean.TRUE.equals(readField(owner, "retired"))) return false;
        final var lease = (NativeFormProxyCoordinator.RouteLease) readField(owner, "lease");
        if (lease == null || !ownedCoordinator.isRouteReady(view, lease)) return false;
        currentOwnedLease(activity);
        return true;
    }

    private void assertOfflineSnapshot(final WebActivity activity) {
        final var view = web(activity);
        assertNotNull(view);
        assertFalse(view.getSettings().getJavaScriptEnabled());
        assertTrue(view.getSettings().getBlockNetworkLoads());
        assertNull("An imported snapshot acquires no online lease", readField(readField(activity, "renderer"), "lease"));
        assertFalse("Local reader is not a native route member", members(ownedCoordinator).containsKey(view));
        assertEquals(View.GONE, activity.findViewById(R.id.tor_connection_panel).getVisibility());
    }

    private Object snapshot(final WebActivity activity) {
        try {
            final var method = WebActivity.class.getDeclaredMethod("archiveSnapshotForTests");
            method.setAccessible(true); return method.invoke(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private NativeFormProxyCoordinator.RouteLease currentOwnedLease(final WebActivity activity) {
        final var view = web(activity);
        assertNotNull("Current actual renderer required", view);
        final var renderer = readField(activity, "renderer");
        assertNotNull(renderer); assertSame(view, readField(renderer, "view"));
        assertEquals(false, readField(renderer, "retired"));
        final var lease = (NativeFormProxyCoordinator.RouteLease) readField(renderer, "lease");
        final var transport = (TorController.ReadyRoute) readField(renderer, "transport");
        final var current = readyTransport();
        assertNotNull(lease); assertTrue(lease.isCurrent()); assertTrue(ownedCoordinator.isRouteReady(view, lease));
        assertEquals(NativeRouteIdentity.tor(current.generation, current.endpoint), lease.identity());
        assertNotNull(transport); assertTrue(transport.isCurrent());
        assertEquals(current.generation, transport.generation); assertEquals(current.endpoint, transport.endpoint);
        assertSame(current.client(), transport.client());
        return lease;
    }

    private void rememberOwnedRenderer(final WebActivity activity) {
        final var current = web(activity);
        if (current != null && !ownedRenderers.containsKey(current)) {
            final var original = readField(activity, "renderer");
            assertNotNull(original); assertSame(current, readField(original, "view"));
            ownedRendererStates.put(current, original);
            ownedRenderers.put(current, false);
        }
    }

    private static Object readField(final Object target, final String name) {
        // WebActivity subclasses retain declared production fields in WebActivity.
        final Class<?> declared = target instanceof WebActivity ? WebActivity.class : target.getClass();
        try { final var field = declared.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Owned fixture observation unavailable: " + name, failure); }
    }

    @SuppressWarnings("unchecked")
    private static IdentityHashMap<Object, ?> members(final NativeFormProxyCoordinator value) {
        return (IdentityHashMap<Object, ?>) readField(value, "members");
    }

    private static boolean inactive(final NativeFormProxyCoordinator value) {
        final var runtime = readField(value, "runtime");
        return value.availability() == NativeFormProxyCoordinator.Availability.IDLE
                && "IDLE".equals(readField(value, "state").toString()) && members(value).isEmpty()
                && Boolean.TRUE.equals(readField(value, "proxyCleared"))
                && Boolean.FALSE.equals(readField(value, "draining"))
                && Boolean.FALSE.equals(readField(value, "fixedMode"))
                && readField(value, "transportObservation") == null && readField(value, "runtimeToken") == null
                && "EMPTY".equals(readField(runtime, "state").toString())
                && Boolean.FALSE.equals(readField(runtime, "inFlight")) && readField(runtime, "token") == null;
    }

    private static boolean detached(final NativeFormProxyCoordinator value) {
        return inactive(value) && ((IdentityHashMap<?, ?>) readField(value, "observations")).isEmpty();
    }

    /** Recheck only the exact Direct lease observed on the fixture's sole live renderer. */
    private static final class DirectFixtureRetirement implements AutoCloseable {
        private NativeFormProxyCoordinator coordinator;
        private Object token;

        void observe(final NativeScenario scenario) {
            scenario.onActivity(activity -> {
                final var value = (NativeFormProxyCoordinator) readField(activity, "nativeFormsProxy");
                assertSame(NativeFormProxyCoordinator.getInstance(activity), value);
                final var view = web(activity);
                final var currentMembers = members(value);
                assertEquals("Fixture must own the sole Direct route member", 1, currentMembers.size());
                final var member = currentMembers.get(view);
                assertNotNull(member);
                final var lease = (NativeFormProxyCoordinator.RouteLease) readField(member, "lease");
                assertNotNull(lease);
                final var visit = readField(activity, "directVisit");
                assertNotNull(visit);
                assertEquals(NativeRouteIdentity.Policy.DIRECT_HTTP, lease.identity().policy());
                assertEquals(Boolean.FALSE, readField(lease.identity(), "legacy"));
                assertSame(visit, readField(lease.identity(), "ownerEpoch"));
                assertTrue(value.isRouteReady(view, lease));
                final var token = readField(value, "runtimeToken");
                assertNotNull(token);
                assertSame(token, readField(lease, "token"));
                this.coordinator = value;
                this.token = token;
            });
        }

        @Override public void close() {
            if (coordinator != null) awaitInactive(coordinator, token, "Closed fixture's Direct broker must retire");
        }
    }

    private static void awaitInactive(final NativeFormProxyCoordinator value, final String description) {
        awaitInactive(value, null, description);
    }

    private static void awaitInactive(final NativeFormProxyCoordinator value, final Object observedDirectToken,
                                      final String description) {
        assertNotNull(description, value);
        final var drained = new AtomicBoolean();
        final var checked = new AtomicBoolean();
        final var last = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10_000;
        for (long remaining = 10_000; remaining > 0; remaining = deadline - SystemClock.elapsedRealtime()) {
            ownedMain(() -> {
                drained.set(inactive(value));
                if (!drained.get()) {
                    final var runtime = readField(value, "runtime");
                    last.set(value.availability() + ", proxy=" + readField(value, "state")
                            + ", proxyCleared=" + readField(value, "proxyCleared")
                            + ", members=" + members(value).size() + ", broker=" + readField(runtime, "state")
                            + ", stopInFlight=" + readField(runtime, "inFlight"));
                    if (observedDirectToken != null
                            && value == readFieldStatic(NativeFormProxyCoordinator.class, "instance")
                            && value.availability() == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                            && Boolean.TRUE.equals(readField(value, "proxyCleared")) && members(value).isEmpty()
                            && readField(runtime, "token") == observedDirectToken
                            && checked.compareAndSet(false, true)) {
                        android.util.Log.i("P028FixtureRetirement", "Rechecking this fixture's closed Direct broker once");
                        value.retryRetirement();
                    }
                }
            }, Math.min(5000, remaining));
            if (drained.get()) return;
            SystemClock.sleep(50);
        }
        fail(description + " did not complete within 10 seconds; " + last.get());
    }

    private static NativeFormProxyCoordinator swapCoordinator(final NativeFormProxyCoordinator expected,
                                                               final NativeFormProxyCoordinator next) {
        try {
            final var singleton = NativeFormProxyCoordinator.class.getDeclaredField("instance"); singleton.setAccessible(true);
            assertSame("Only the exact admitted singleton may be replaced", expected, singleton.get(null));
            final Method swap = NativeFormProxyCoordinator.class.getDeclaredMethod("setInstanceForTests", NativeFormProxyCoordinator.class);
            swap.setAccessible(true);
            return (NativeFormProxyCoordinator) swap.invoke(null, next);
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Existing test singleton seam unavailable", failure); }
    }

    private static Object readFieldStatic(final Class<?> owner, final String name) {
        try {
            final var field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Fixture singleton observation unavailable: " + name, error);
        }
    }

    @SuppressWarnings("unchecked")
    private static Consumer<WebView> destroyObserver() {
        try { final var field = WebActivity.class.getDeclaredField("afterRendererDestroyForTests"); field.setAccessible(true);
            return (Consumer<WebView>) field.get(null);
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Existing actual-destroy observation unavailable", failure); }
    }

    private static void setDestroyObserver(final Consumer<WebView> value) {
        try { final var field = WebActivity.class.getDeclaredField("afterRendererDestroyForTests"); field.setAccessible(true); field.set(null, value); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Existing actual-destroy observation unavailable", failure); }
    }

    private static void ownedMain(final Runnable action) { ownedMain(action, 5000); }

    private static void ownedMain(final Runnable action, final long waitMs) {
        assertNotSame("Bounded fixture wait must occur off main", Looper.getMainLooper(), Looper.myLooper());
        assertTrue("Owned short action needs remaining positive budget", waitMs > 0 && waitMs <= 5000);
        final var handler = new Handler(Looper.getMainLooper());
        final var task = new FutureTask<Void>(() -> { action.run(); return null; });
        assertTrue("Main rejected short owned fixture action", handler.post(task));
        try { task.get(waitMs, TimeUnit.MILLISECONDS); }
        catch (Exception failure) { throw new AssertionError("Owned fixture main action failed within5seconds", failure); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }

    @FunctionalInterface private interface OwnedCleanup { void run() throws Exception; }
    private static void attemptCleanup(final List<Throwable> failures, final OwnedCleanup action) {
        try { action.run(); } catch (Throwable failure) { failures.add(failure); }
    }

    private void tearDownOwnedTor() throws Exception {
        final List<Throwable> failures = new ArrayList<>();
        for (final var scenario : new ArrayList<>(ownedScenarios)) attemptCleanup(failures, scenario::close);
        final var mayRestore = new AtomicBoolean();
        attemptCleanup(failures, () -> {
            if (ownedCoordinatorInstalled) {
                assertNotNull("Partial factory setup cannot be assumed retired", ownedCoordinator);
                awaitInactive(ownedCoordinator, "Actual temporary proxy clear and broker stop");
                for (final var scenario : ownedScenarios) assertTrue("Every owned scenario completed normal destruction/framework close", scenario.closed);
                ownedMain(() -> {
                    for (final var actual : ownedRenderers.entrySet()) assertTrue("Every owned renderer was actually destroyed", actual.getValue());
                    assertTrue("Temporary coordinator has no remaining Activity observations", detached(ownedCoordinator));
                    assertTrue("Captured previous coordinator remains detached", detached(previousCoordinator));
                });
            }
            mayRestore.set(true);
        });
        if (mayRestore.get()) attemptCleanup(failures, () -> {
            if (fakeTor != null) fakeTor.close();
            if (previousController != null) assertSame("Controlled close restores the captured controller", previousController, TorController.get(context));
            if (ownedCoordinatorInstalled) ownedMain(() -> {
                assertTrue(detached(ownedCoordinator)); assertTrue(detached(previousCoordinator));
                assertSame(ownedCoordinator, swapCoordinator(ownedCoordinator, previousCoordinator));
                setDestroyObserver(previousDestroyObserver);
            });
        }); // Failed destruction/clear/stop never overwrites a retained owner or closes its controller.
        if (fixture != null) {
            attemptCleanup(failures, () -> {
                final var removed = new CountDownLatch(3);
                ownedMain(() -> {
                    final var cookies = CookieManager.getInstance();
                    cookies.setCookie(fixture.url(0, "/"), fixture.seedCookie() + "=; Path=/; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(0, "/destination"), fixture.redirectCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                    cookies.setCookie(fixture.url(1, "/destination"), fixture.destinationCookie() + "=; Path=/destination; Max-Age=0", ignored -> removed.countDown());
                });
                assertTrue("Fixture cookie cleanup timed out", removed.await(5, TimeUnit.SECONDS));
            });
            attemptCleanup(failures, fixture::assertHealthy);
        }
        if (clientField != null) attemptCleanup(failures, () -> clientField.set(null, oldClient));
        if (fixture != null) attemptCleanup(failures, fixture::close);
        if (context != null) {
            attemptCleanup(failures, () -> ownedMain(() -> CookieManager.getInstance().setAcceptCookie(oldCookies)));
            attemptCleanup(failures, () -> SharedPreferencesUtils.setAppUseTor(context, oldTor));
            attemptCleanup(failures, () -> SharedPreferencesUtils.setAppUseJavascript(context, oldJs));
            attemptCleanup(failures, () -> SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe));
        }
        if (!failures.isEmpty()) {
            final Throwable first = failures.get(0);
            for (int i = 1; i < failures.size(); i++) first.addSuppressed(failures.get(i));
            if (first instanceof Error) throw (Error) first;
            if (first instanceof Exception) throw (Exception) first;
            throw new AssertionError(first);
        }
    }

    private void useFakeTor() {
        if (!ownedTorSelected) useOwnedTor();
        else {
            assertNotNull("Reuse only this method's controlled engine", fakeTor);
            assertSame(fakeTor.controller(), TorController.get(context));
            SharedPreferencesUtils.setAppUseTor(context, true);
        }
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
            await(scenario, activity -> {
                final WebView view = web(activity);
                return view != null && title.equals(view.getTitle());
            }, "Renderer title " + title);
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
                if (view == null) state.append("renderer=absent");
                else state.append("url=").append(view.getUrl()).append(" title=").append(view.getTitle())
                        .append(" progress=").append(view.getProgress());
                state.append(" visibleText=[");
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
