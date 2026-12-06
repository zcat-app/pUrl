package crypto.crab.app.purl.tor;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.ViewerDeviceDisclosures;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/** Actual viewer consent/lifecycle with controlled HTTP responses, not native isolation verification. */
@RunWith(AndroidJUnit4.class)
public class TorJavaScriptChoiceTest {
    private static final String URL = "https://purl.invalid/choice";
    private static final String AUTO_POST_URL = URL + "?post=auto";
    private static final String BODY = "choice=synthetic";
    private static final String HTML = "<!doctype html><html><head><title>scripts-off</title></head><body>Fixture"
            + "<script>document.title='scripts-on';var marker=new Image();marker.src='/executed';"
            + "function sendFixture(){var x=new XMLHttpRequest();x.open('POST','/body');"
            + "x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');x.send('" + BODY + "');}"
            + "</script></body></html>";
    private static final String AUTO_POST_HTML = HTML.replace("</script>", "sendFixture();</script>");
    private Context context;
    private boolean oldTor;
    private boolean oldJs;
    private boolean oldSafeBrowsing;
    private Field directField;
    private OkHttpClient oldDirect;
    private TorController controller;
    private TorController oldController;
    private NativeFormProxyCoordinator previousCoordinator, ownedCoordinator;
    private boolean coordinatorReplaced, controllerInstalled, clientChanged, preferencesChanged;
    private final List<ActivityScenario<WebActivity>> ownedScenarios = new ArrayList<>();
    private volatile boolean ready = true;
    private final AtomicInteger pages = new AtomicInteger();
    private final AtomicInteger executions = new AtomicInteger();
    private final AtomicInteger posts = new AtomicInteger();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        fixtureMain(() -> {
            previousCoordinator = coordinatorInstance(); // Read without creating/binding a controller source.
            android.util.Log.i("P052ScriptChoiceOwner", "beforeFixture " + coordinatorDescription(previousCoordinator));
        });
        awaitInactive(previousCoordinator, false, "Previous coordinator retirement before fixture replacement");
        preferencesChanged = true;
        SharedPreferencesUtils.setAppUseTor(context, true);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        final var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"purl.invalid".equals(request.url().host())) throw new java.io.IOException("Unexpected fixture destination");
            final var path = request.url().encodedPath();
            if ("/choice".equals(path)) pages.incrementAndGet();
            if ("/executed".equals(path)) executions.incrementAndGet();
            if ("/body".equals(path)) {
                final var buffer = new Buffer();
                if (request.body() != null) request.body().writeTo(buffer);
                receivedBody.set(buffer.readUtf8());
                posts.incrementAndGet();
            }
            final String html = AUTO_POST_URL.equals(request.url().toString()) ? AUTO_POST_HTML : HTML;
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), "/choice".equals(path) ? html : "ok")).build();
        }).build();
        directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true);
        oldDirect = (OkHttpClient) directField.get(null);
        directField.set(null, client);
        clientChanged = true;
        controller = new TorController(new Handler(Looper.getMainLooper()), new TorController.Backend() {
            @Override public void bind(TorController.BackendEvents events) { events.bound(); }
            @Override public TorController.ProbeResult probe() {
                return ready ? TorController.ProbeResult.ready(new InetSocketAddress("127.0.0.1", 19050))
                        : TorController.ProbeResult.waitingForControl();
            }
        }, SystemClock::elapsedRealtime, new TorController.Timing(15_000, 15_000, 5_000, 1_000, 60_000),
                // Like production, the Tor client proxies through the endpoint (P-028 leases it);
                // the interceptor still answers before any connection is made.
                endpoint -> client.newBuilder().proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS, endpoint)).build());
        oldController = TorController.setInstanceForTests(controller);
        controllerInstalled = true;
        fixtureMain(() -> {
            assertTrue("Previous coordinator remains inactive and detached", inactive(previousCoordinator));
            android.util.Log.i("P052ScriptChoiceOwner", "beforeReplace " + coordinatorDescription(previousCoordinator)
                    + " fixture=" + controllerDescription(controller));
            swapCoordinator(previousCoordinator, null);
            coordinatorReplaced = true;
            ownedCoordinator = NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Actual AndroidX proxy backend", "AndroidBackend", field(ownedCoordinator, "backend").getClass().getSimpleName());
            final var source = field(ownedCoordinator, "source");
            assertEquals("Actual controller source", "ControllerSource", source.getClass().getSimpleName());
            assertSame("Fixture owns its exact captured controller", controller, field(source, "controller"));
            android.util.Log.i("P052ScriptChoiceOwner", "owned " + coordinatorDescription(ownedCoordinator));
        });
    }

    @After public void tearDown() throws Exception {
        final List<Throwable> failures = new ArrayList<>();
        for (final var scenario : ownedScenarios) {
            try {
                if (scenario.getState() != Lifecycle.State.DESTROYED) {
                    BoundedActivityAction.onActivity(scenario, WebActivity::finish);
                    scenario.close();
                }
                assertEquals("Owned Activity actually destroyed", Lifecycle.State.DESTROYED, scenario.getState());
            } catch (Throwable failure) { failures.add(failure); }
        }
        try {
            if (coordinatorReplaced) {
                // Recover the actual factory result if setup failed between construction and assignment.
                if (ownedCoordinator == null) fixtureMain(() -> ownedCoordinator = coordinatorInstance());
                awaitInactive(ownedCoordinator, true, "Owned actual proxy clear and broker retirement");
                for (final var scenario : ownedScenarios) assertEquals(Lifecycle.State.DESTROYED, scenario.getState());
                fixtureMain(() -> {
                    assertTrue("Previous coordinator still detached", inactive(previousCoordinator));
                    assertTrue("Owned coordinator actually detached", inactive(ownedCoordinator));
                    android.util.Log.i("P052ScriptChoiceOwner", "restore " + coordinatorDescription(ownedCoordinator));
                    swapCoordinator(ownedCoordinator, previousCoordinator);
                });
            } else if (controllerInstalled || clientChanged || preferencesChanged) {
                awaitInactive(previousCoordinator, false, "Partial setup must leave previous coordinator inactive");
                fixtureMain(() -> assertSame(previousCoordinator, coordinatorInstance()));
            }
            if (controllerInstalled) {
                fixtureMain(() -> assertSame("Close only this exact fixture controller", controller, staticField(TorController.class, "instance")));
                fixtureMain(controller::closeForTests);
                assertSame("Restore only this fixture controller", controller, TorController.setInstanceForTests(oldController));
            }
            if (clientChanged) directField.set(null, oldDirect);
            if (preferencesChanged) {
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafeBrowsing);
            }
        } catch (Throwable failure) { failures.add(failure); } // Never overwrite/close an owner that failed retirement.
        if (!failures.isEmpty()) {
            final var failure = new AssertionError("Script-choice owned fixture cleanup failed closed");
            for (final var cause : failures) failure.addSuppressed(cause);
            throw failure;
        }
    }

    @Test public void initiallyEnabledPreferenceWaitsForChoiceAndRecommendedOffRemainsLocal() {
        requireDocumentStartSupport();
        try (final var scenario = launch()) {
            assertPending(scenario);
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            awaitPage(scenario, false, 1);
            assertEquals(0, executions.get());
            assertTrue("Tor-off choice must not rewrite the ordinary preference", SharedPreferencesUtils.isAppUseJavascript(context));
            assertNotice(scenario, R.string.tor_javascript_off_notice);
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            scenario.recreate();
            prepareEmptyTorRoute(scenario);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            BoundedActivityAction.onActivity(scenario, activity ->
                    assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            settle();
            assertEquals("Recreation and Retry must not replay navigation", 1, pages.get());
            activateVisibleControl(scenario, R.id.tor_load_page);
            awaitPage(scenario, false, 2);
            assertEquals(0, executions.get());
        }
    }

    @Test public void explicitContinuePreservesBodyInspectionAndConsentAcrossSameViewerLifecycle() {
        requireDocumentStartSupport();
        try (final var scenario = launch()) {
            assertPending(scenario);
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            awaitPage(scenario, true, 1);
            await("Enabled page script did not execute", () -> executions.get() == 1);
            assertNotice(scenario, R.string.tor_javascript_reduced_protection);
            scenario.onActivity(activity -> webView(activity).evaluateJavascript("sendFixture()", ignored -> { }));
            await("Inspected POST was not delivered", () -> posts.get() == 1);
            assertEquals(BODY, receivedBody.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            scenario.recreate();
            prepareEmptyTorRoute(scenario);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            assertNotice(scenario, R.string.tor_javascript_reduced_protection);
            settle();
            assertEquals("Recreation and Retry must not replay navigation", 1, pages.get());
            assertEquals("Recreation and Retry must not replay POST", 1, posts.get());
            activateVisibleControl(scenario, R.id.tor_load_page);
            awaitPage(scenario, true, 2);
            await("Recreated viewer did not execute its newly loaded script", () -> executions.get() == 2);
            assertNotice(scenario, R.string.tor_javascript_reduced_protection);
        }
        try (final var newViewer = launch()) {
            newViewer.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            onView(withText(R.string.tor_javascript_warning_title)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                    androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
            assertEquals("A new viewer must require its own choice", 2, pages.get());
        }
    }

    @Test public void cancelKeepsScriptsOffAndRequiresExplicitLoad() {
        requireDocumentStartSupport();
        try (final var scenario = launch()) {
            assertPending(scenario);
            onView(withId(android.R.id.button3)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertEquals(0, pages.get());
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_load_page).getVisibility());
                activity.findViewById(R.id.tor_load_page).performClick();
            });
            awaitPage(scenario, false, 1);
            assertEquals(0, executions.get());
        }
    }

    @Test public void backDismissalAndRecreationWhilePendingNeverEnableScripts() {
        requireDocumentStartSupport();
        try (final var scenario = launch()) {
            assertPending(scenario);
            scenario.recreate();
            prepareEmptyTorRoute(scenario);
            final var dialogAlreadyOpen = new AtomicBoolean();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (androidx.appcompat.app.AlertDialog) field(activity, "torJavaScriptDialog");
                dialogAlreadyOpen.set(dialog != null && dialog.isShowing());
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            });
            assertEquals("Recreation and Retry must not replay navigation", 0, pages.get());
            if (!dialogAlreadyOpen.get()) activateVisibleControl(scenario, R.id.tor_load_page);
            assertPending(scenario);
            onView(androidx.test.espresso.matcher.ViewMatchers.isRoot())
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .perform(androidx.test.espresso.action.ViewActions.pressBack());
            settle();
            assertEquals(0, pages.get());
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            assertNotice(scenario, R.string.tor_javascript_off_notice);
        }
    }

    @Test public void changedPreferenceRequiresConsentUsingRetainedTorRouteWithoutReplay() {
        requireDocumentStartSupport();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final var scenario = launch()) {
            awaitPage(scenario, false, 1);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            // This existing viewer still uses Tor even though future viewers will not.
            SharedPreferencesUtils.setAppUseTor(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            tapConsentAfterTransition(android.R.id.button2);
            settle();
            assertEquals("Preference changes must not replay the document", 1, pages.get());
            // P-028: the document loaded scripts-off never ran the WebRTC removal, so scripts start
            // only with the next document the user loads.
            assertNotice(scenario, R.string.tor_javascript_next_document);
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            scenario.moveToState(Lifecycle.State.RESUMED);
            tapConsentAfterTransition(android.R.id.button1);
            settle();
            assertEquals(1, pages.get());
            assertEquals(0, executions.get());
        }
    }

    @Test public void approvedScriptsStillWaitForTorReadiness() {
        requireDocumentStartSupport();
        ready = false;
        try (final var scenario = launch()) {
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertEquals(0, pages.get());
            assertEquals(0, executions.get());
            ready = true;
            awaitPage(scenario, true, 1);
            await("Script did not execute after verified readiness", () -> executions.get() == 1);
        }
    }

    @Test public void reviewingChoiceReusesInspectorWithoutReloadOrDuplicatePost() {
        startReadyDisclosureFixture();
        try (final var scenario = launch(); final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            awaitPage(scenario, false, 1);
            final var originalClient = new AtomicReference<android.webkit.WebViewClient>();
            BoundedActivityAction.onActivity(scenario, activity -> originalClient.set(webView(activity).getWebViewClient()));
            final View choice = ViewerDeviceDisclosures.reviewLoadedTorScripts(
                    action -> BoundedActivityAction.onActivity(scenario, action), R.string.tor_javascript_off_notice);
            onView(withId(android.R.id.button2)).inRoot(withDecorView(sameInstance(choice))).perform(click());
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(originalClient.get(), webView(activity).getWebViewClient());
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            });
            ViewerDeviceDisclosures.reviewInlineTorScripts(action -> BoundedActivityAction.onActivity(scenario, action));
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            ViewerDeviceDisclosures.reviewInlineTorScripts(action -> BoundedActivityAction.onActivity(scenario, action));
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertEquals("Changing the choice must not navigate", 1, pages.get());
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame("One inspector registration per WebView", originalClient.get(), webView(activity).getWebViewClient());
                final View load = activity.findViewById(R.id.tor_load_page);
                assertTrue("Explicit Load is shown and enabled", load.isShown() && load.isEnabled());
                assertTrue(load.performClick());
            });
            awaitPage(scenario, true, 2);
            BoundedActivityAction.onActivity(scenario, activity -> webView(activity).evaluateJavascript("sendFixture()", ignored -> { }));
            await("POST did not arrive after explicit script choice", () -> posts.get() >= 1);
            settle();
            assertEquals("Repeated choices must not stack inspector wrappers", 1, posts.get());
            assertEquals(BODY, receivedBody.get());
        }
    }

    @Test public void providerWithoutDocumentStartKeepsTorScriptsOffAndNeverSendsPagePost() {
        assumeFalse("Installed WebView supports document-start scripts", supportsDocumentStart());
        ready = false;
        try (final var scenario = launch(AUTO_POST_URL);
             final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            assertScriptChoiceUnavailable(scenario);
            settle();
            assertEquals("Tor readiness still gates the initial document", 0, pages.get());
            assertEquals(0, executions.get());
            assertEquals(0, posts.get());

            ready = true;
            awaitPage(scenario, false, 1);
            scenario.recreate();
            final boolean retryRequired = awaitEmptyTorRoute(scenario, true);
            settle();
            assertEquals("Recreation must not replay navigation", 1, pages.get());
            assertEquals(0, executions.get());
            assertEquals(0, posts.get());
            if (retryRequired) {
                onView(withId(R.id.tor_retry)).perform(click());
                awaitEmptyTorRoute(scenario, false);
                assertEquals("Retry must not replay navigation", 1, pages.get());
            }
            assertScriptChoiceUnavailable(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> assertNull(webView(activity).getUrl()));
            onView(withId(R.id.tor_load_page)).perform(click());
            awaitPage(scenario, false, 2);
            settle();
            assertEquals(0, executions.get());
            assertEquals(0, posts.get());
            assertNull(receivedBody.get());
            assertTrue("The ordinary browsing preference remains enabled",
                    SharedPreferencesUtils.isAppUseJavascript(context));
        }

        // Exercise the same provider and document after the exact Tor lease and proxy have retired.
        awaitInactive(ownedCoordinator, true, "Tor route retired before the Direct positive control");
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var scenario = launch(AUTO_POST_URL);
             final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitPage(scenario, true, 3);
            await("Direct control did not send the fixture's scripted POST", () -> posts.get() == 1);
            assertEquals(BODY, receivedBody.get());
        }
    }

    private void prepareEmptyTorRoute(final ActivityScenario<WebActivity> scenario) {
        if (awaitEmptyTorRoute(scenario, true)) {
            activateVisibleControl(scenario, R.id.tor_retry);
            awaitEmptyTorRoute(scenario, false);
        }
    }

    private static void activateVisibleControl(final ActivityScenario<WebActivity> scenario, final int id) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final View control = activity.findViewById(id);
            assertTrue(control.isShown() && control.isEnabled());
            assertTrue(control.performClick());
        });
    }

    private boolean awaitEmptyTorRoute(final ActivityScenario<WebActivity> scenario, final boolean canRetry) {
        final var retryRequired = new AtomicBoolean();
        final var available = new AtomicBoolean();
        final var last = new AtomicReference<String>();
        final String phase = canRetry ? "Recreated viewer offers explicit Tor Load or Retry"
                : "Explicit Retry prepares an empty Tor route";
        try {
            await(phase, () -> {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final View retry = activity.findViewById(R.id.tor_retry);
                    final View load = activity.findViewById(R.id.tor_load_page);
                    final boolean retryVisible = retry.isShown() && retry.isEnabled();
                    final boolean loadVisible = load.isShown() && load.isEnabled();
                    retryRequired.set(canRetry && retryVisible);
                    available.set(retryRequired.get() || webView(activity) != null && loadVisible);
                    final Object recovery = field(activity, "routeRecovery");
                    final String state = pageDescription(activity) + " retry=" + retryVisible + " load=" + loadVisible
                            + " resumed=" + field(activity, "resumed") + " recovery=" + (recovery == null ? "none"
                            : "deadline " + field(recovery, "deadline") + ", rechecked " + field(recovery, "checkedRetirement"))
                            + " routeProblem=" + field(activity, "displayedRouteProblem");
                    if (!state.equals(last.getAndSet(state))) {
                        android.util.Log.i("P052ScriptChoiceOwner", phase + " elapsed=" + SystemClock.elapsedRealtime() + ": " + state);
                    }
                });
                return available.get();
            });
        } catch (AssertionError failure) {
            throw new AssertionError(phase + ": " + last.get(), failure);
        }
        return retryRequired.get();
    }

    private static void assertScriptChoiceUnavailable(final ActivityScenario<WebActivity> scenario) {
        final var checked = new AtomicBoolean();
        await("Tor renderer configured with scripts unavailable", () -> {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var view = webView(activity);
                checked.set(view != null && activity.findViewById(R.id.tor_javascript_panel).getVisibility() == View.VISIBLE);
            });
            return checked.get();
        });
        onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
        assertNotice(scenario, R.string.tor_javascript_unavailable);
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            assertEquals(View.GONE, activity.findViewById(R.id.tor_javascript_choice).getVisibility());
        });
    }

    @Test public void ordinaryViewerKeepsPreferenceAndBodyInspectionWithoutTorPrompt() {
        SharedPreferencesUtils.setAppUseTor(context, false);
        try (final var scenario = launch()) {
            awaitPage(scenario, true, 1);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.tor_javascript_panel).getVisibility());
                webView(activity).evaluateJavascript("sendFixture()", ignored -> { });
            });
            await("Ordinary viewer lost POST body inspection", () -> posts.get() == 1);
            assertEquals(BODY, receivedBody.get());
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            settle();
            assertEquals(1, pages.get());
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
        }
    }

    /** P-035: an archive has a fixed scriptless policy, independent of ordinary consent. */
    @Test public void archivesImportWithoutScriptChoiceForEitherRouteAndPreference() {
        for (boolean tor : new boolean[]{false, true}) for (boolean scripts : new boolean[]{false, true}) {
            SharedPreferencesUtils.setAppUseTor(context, tor);
            SharedPreferencesUtils.setAppUseJavascript(context, scripts);
            try (var scenario = launchArchive()) {
                onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
                deliverArchiveResult(scenario);awaitArchive(scenario);
                scenario.onActivity(a -> assertEquals(View.GONE, a.findViewById(R.id.tor_javascript_panel).getVisibility()));
                assertEquals("Import does not rewrite browsing preference", scripts, SharedPreferencesUtils.isAppUseJavascript(context));
            }
        }
    }

    @Test public void blockedArchiveCanBeCancelledWithoutAnyScriptChoiceAndFreshImportStillWorks() {
        var blocked = android.net.Uri.parse("content://crypto.crab.app.purl.test.archive_transfer/blocked");
        context.getContentResolver().call(blocked, "reset", null, null);
        try (var scenario = launchArchive()) {
            deliverArchiveResult(scenario, blocked);
            await("Provider starts without a script choice", () -> context.getContentResolver()
                    .call(blocked, "status", null, null).getInt("opened") == 1);
            // The blocked import's progress dialog owns focus, so observe that window.
            onView(withText(R.string.tor_javascript_warning_title))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(doesNotExist());
            onView(withId(R.id.info_close)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            context.getContentResolver().call(blocked, "release", null, null);
            await("Cancelled provider stream closes", () -> context.getContentResolver()
                    .call(blocked, "status", null, null).getInt("closed") >= 1);
            settle();assertArchiveNotLoaded(scenario);
            deliverArchiveResult(scenario);awaitArchive(scenario);
        } finally { context.getContentResolver().call(blocked, "release", null, null); }
    }

    @Test public void archiveResumeAndRecreationKeepAcceptedSnapshotScriptless() {
        try (var scenario = launchArchive()) {
            deliverArchiveResult(scenario);awaitArchive(scenario);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);awaitArchive(scenario);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            scenario.moveToState(Lifecycle.State.RESUMED);awaitArchive(scenario);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            scenario.recreate();
            awaitArchive(scenario);
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
        }
    }

    @Test public void dismissedWarningCannotCancelNewOrdinaryBrowsingChoice() {
        requireDocumentStartSupport();
        try (var scenario = launch()) {
            assertPending(scenario);
            var oldDialog = new AtomicReference<androidx.appcompat.app.AlertDialog>();
            scenario.onActivity(activity -> {
                try {
                    var field = WebActivity.class.getDeclaredField("torJavaScriptDialog");field.setAccessible(true);
                    oldDialog.set((androidx.appcompat.app.AlertDialog)field.get(activity));
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            scenario.moveToState(Lifecycle.State.CREATED);scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> oldDialog.get().cancel());
            tapConsentAfterTransition(android.R.id.button1);
            awaitEmptyTorRoute(scenario, false);
            settle();
            assertEquals("Interrupted startup requires an explicit Load", 0, pages.get());
            assertEquals(0, executions.get());
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                final View load = activity.findViewById(R.id.tor_load_page);
                assertTrue(load.isShown() && load.isEnabled());
                assertTrue(load.performClick());
            });
            awaitPage(scenario, false, 1);
            assertEquals(1, pages.get());
            assertEquals(0, executions.get());
            assertNotice(scenario, R.string.tor_javascript_off_notice);
        }
    }

    private static void tapConsentAfterTransition(final int buttonId) {
        // Espresso's legacy injection can report a click while InputDispatcher has
        // no touched window during ActivityScenario's stop/resume transition.
        // UiAutomation's synchronous injection waits for window/surface animations.
        final var center = new float[2];
        onView(withId(buttonId)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                .check((view, error) -> {
                    if (error != null) throw error;
                    assertTrue(view.isShown());
                    assertTrue(view.isEnabled());
                    final var position = new int[2];
                    view.getLocationOnScreen(position);
                    center[0] = position[0] + view.getWidth() / 2f;
                    center[1] = position[1] + view.getHeight() / 2f;
                });
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final long downTime = SystemClock.uptimeMillis();
        for (final int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            final var event = android.view.MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                    center[0], center[1], 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { assertTrue("Consent touch injection failed", automation.injectInputEvent(event, true)); }
            finally { event.recycle(); }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    private ActivityScenario<WebActivity> launchArchive() {
        final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(new Intent(context, WebActivity.class));
        ownedScenarios.add(scenario); return scenario;
    }
    private static void deliverArchiveResult(final ActivityScenario<WebActivity> scenario) {
        deliverArchiveResult(scenario, ArchiveFixtureProvider.URI);
    }
    private static void deliverArchiveResult(final ActivityScenario<WebActivity> scenario, android.net.Uri uri) {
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
    private static void assertArchiveNotLoaded(final ActivityScenario<WebActivity> scenario) {
        scenario.onActivity(activity -> {
            final var view = webView(activity);
            assertNull("Pending/discarded archive must not navigate", view == null ? null : view.getUrl());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.open_archive).getVisibility());
        });
    }
    private void awaitArchive(final ActivityScenario<WebActivity> scenario) {
        final var rendered = new AtomicBoolean();
        try {
            await("Synthetic MHT did not render through the import-result path", () -> {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final var view = webView(activity);
                    rendered.set(view != null && "Archive fixture".equals(view.getTitle())
                            && view.getProgress() == 100 && view.getContentHeight() > 0);
                });
                return rendered.get();
            });
        } catch (AssertionError failure) {
            final var observed = new AtomicReference<String>();
            scenario.onActivity(activity -> {
                final var view = webView(activity);
                observed.set(view == null ? "no renderer" : "title=" + view.getTitle() + " progress=" + view.getProgress()
                        + " contentHeight=" + view.getContentHeight() + " viewHeight=" + view.getHeight()
                        + " shown=" + view.isShown() + " urlPresent=" + (view.getUrl() != null)
                        + " scripts=" + view.getSettings().getJavaScriptEnabled());
            });
            throw new AssertionError("Synthetic archive state: " + observed.get(), failure);
        }
        scenario.onActivity(activity -> {
            assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            assertTrue(webView(activity).getSettings().getLoadsImagesAutomatically());
            assertTrue(webView(activity).getSettings().getBlockNetworkLoads());
            assertFalse(webView(activity).getSettings().getAllowContentAccess());
            assertEquals(View.GONE, activity.findViewById(R.id.open_archive).getVisibility());
            assertEquals(View.VISIBLE, webView(activity).getVisibility());
        });
        assertEquals("Offline fixture must not navigate to the HTTP fixture", 0, pages.get());
        // Imported snapshots keep a fixed policy independent of ordinary browsing choices.
    }

    @Test public void englishChoicesAndNoticesRemainReadable() throws Exception {
        assertLocalizedChoicesAndNotices("en");
    }

    @Test public void czechChoicesAndNoticesRemainReadable() throws Exception {
        assertLocalizedChoicesAndNotices("cs");
    }

    @Test public void spanishChoicesAndNoticesRemainReadable() throws Exception {
        assertLocalizedChoicesAndNotices("es");
    }

    @Test public void russianChoicesAndNoticesRemainReadable() throws Exception {
        assertLocalizedChoicesAndNotices("ru");
    }

    private void assertLocalizedChoicesAndNotices(String language) throws Exception {
        startReadyDisclosureFixture();
        final String originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final java.util.Locale originalLocale = java.util.Locale.getDefault();
        SharedPreferencesUtils.setAppLanguage(context, language);
        try (final var scenario = launch(); final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            for (final int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                onView(withId(id)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check((view, error) -> {
                    if (error != null) throw error;
                    assertReadable((TextView) view);
                });
            }
            capture("dialog-" + language);
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            awaitPage(scenario, true, 1);
            await("Localized document executed its script", () -> executions.get() == 1);
            BoundedActivityAction.onActivity(scenario, activity -> assertEquals(language,
                    activity.getResources().getConfiguration().getLocales().get(0).getLanguage()));
            capture("enabled-" + language);
            final View choice = ViewerDeviceDisclosures.reviewLoadedTorScripts(
                    action -> BoundedActivityAction.onActivity(scenario, action), R.string.tor_javascript_reduced_protection);
            onView(withId(android.R.id.button1)).inRoot(withDecorView(sameInstance(choice))).perform(click());
            BoundedActivityAction.onActivity(scenario, activity -> {
                ViewerDeviceDisclosures.assertInlineTorScriptNotice(activity, R.string.tor_javascript_off_notice);
                assertReadable(activity.findViewById(R.id.tor_javascript_notice));
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            });
            assertEquals("Review and Disable do not replay the localized page", 1, pages.get());
            capture("disabled-" + language);
            android.util.Log.i("P052ScriptChoiceOwner", "completed localized disclosure locale=" + language);
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, originalLanguage);
            java.util.Locale.setDefault(originalLocale);
        }
    }

    private void startReadyDisclosureFixture() {
        requireDocumentStartSupport();
        fixtureMain(controller::start);
        await("Controlled Tor transport did not become ready before opening the viewer",
                () -> controller.snapshot().state == TorController.State.READY);
    }

    private static void assertReadable(final TextView view) {
        assertTrue("Localized control must be shown", view.isShown());
        final var layout = view.getLayout();
        assertNotNull("Text must have a layout", layout);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("Localized text must not be ellipsized", 0, layout.getEllipsisCount(line));
        }
        assertTrue("Localized text must fit its view", layout.getHeight()
                <= view.getHeight() - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom());
    }

    private void capture(final String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        final var bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull("Device screenshot unavailable", bitmap);
        final var directory = new java.io.File(context.getFilesDir(), "p009-visual");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (final var output = new java.io.FileOutputStream(new java.io.File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
        } finally { bitmap.recycle(); }
    }

    private static boolean supportsDocumentStart() {
        final boolean supported = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        android.util.Log.i("P052ScriptChoiceOwner", "documentStart=" + supported
                + " sdk=" + android.os.Build.VERSION.SDK_INT);
        return supported;
    }

    private static void requireDocumentStartSupport() {
        assumeTrue("Installed WebView must support document-start scripts for the Tor consent path",
                supportsDocumentStart());
    }

    private ActivityScenario<WebActivity> launch() {
        return launch(URL);
    }

    private ActivityScenario<WebActivity> launch(final String url) {
        final ActivityScenario<WebActivity> scenario = ActivityScenario.launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
        ownedScenarios.add(scenario);
        // The first Activity can be resumed before provider startup binds its renderer.
        final var rendererPresent = new AtomicBoolean();
        await("Initial viewer renderer", () -> {
            BoundedActivityAction.onActivity(scenario, activity -> rendererPresent.set(webView(activity) != null));
            return rendererPresent.get();
        });
        return scenario;
    }
    private void assertPending(final ActivityScenario<WebActivity> scenario) {
        onView(withText(R.string.tor_javascript_warning_title))
                .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
        scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
        settle();
        assertEquals(0, pages.get());
        assertEquals(0, executions.get());
    }
    private static void assertNotice(final ActivityScenario<WebActivity> scenario, final int resource) {
        scenario.onActivity(activity -> {
            assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_javascript_panel).getVisibility());
            final TextView notice = activity.findViewById(R.id.tor_javascript_notice);
            assertEquals(activity.getString(resource), notice.getText().toString());
        });
    }
    private void awaitPage(final ActivityScenario<WebActivity> scenario, final boolean scripts, final int minimumPages) {
        final var loaded = new AtomicBoolean();
        final var observation = new AtomicReference<String>();
        try { await("Controlled page did not finish", () -> {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var view = webView(activity);
                loaded.set(pages.get() >= minimumPages && view != null && view.getProgress() == 100
                        && (scripts ? "scripts-on" : "scripts-off").equals(view.getTitle()));
                observation.set(pageDescription(activity));
            });
            return loaded.get();
        }); } catch (AssertionError failure) {
            throw new AssertionError("Controlled page did not finish; " + observation.get(), failure);
        }
    }
    private static Object field(Object target, String name) {
        try {
            final var owner = target instanceof WebActivity ? WebActivity.class : target.getClass();
            final var field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(target);
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Fixture field unavailable: " + name, failure); }
    }
    private static Object staticField(Class<?> owner, String name) {
        try { final var field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(null); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Fixture singleton unavailable", failure); }
    }
    private static NativeFormProxyCoordinator coordinatorInstance() {
        return (NativeFormProxyCoordinator) staticField(NativeFormProxyCoordinator.class, "instance");
    }
    private static void swapCoordinator(NativeFormProxyCoordinator expected, NativeFormProxyCoordinator replacement) {
        assertSame("Replace only the exact inactive singleton", expected, coordinatorInstance());
        try {
            final var swap = NativeFormProxyCoordinator.class.getDeclaredMethod("setInstanceForTests", NativeFormProxyCoordinator.class);
            swap.setAccessible(true); assertSame(expected, swap.invoke(null, replacement));
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Existing fixture seam unavailable", failure); }
    }
    private static boolean inactive(NativeFormProxyCoordinator value) {
        if (value == null) return true;
        final var runtime = field(value, "runtime");
        return value.availability() == NativeFormProxyCoordinator.Availability.IDLE
                && "IDLE".equals(field(value, "state").toString())
                && ((IdentityHashMap<?, ?>) field(value, "members")).isEmpty()
                && ((IdentityHashMap<?, ?>) field(value, "observations")).isEmpty()
                && Boolean.TRUE.equals(field(value, "proxyCleared")) && Boolean.FALSE.equals(field(value, "draining"))
                && Boolean.FALSE.equals(field(value, "fixedMode")) && field(value, "transportObservation") == null
                && field(value, "runtimeToken") == null && "EMPTY".equals(field(runtime, "state").toString())
                && Boolean.FALSE.equals(field(runtime, "inFlight")) && field(runtime, "token") == null;
    }
    private static void awaitInactive(NativeFormProxyCoordinator value, boolean ownsCoordinator, String message) {
        if (value == null) return;
        final var done = new AtomicBoolean();
        final var checked = new AtomicBoolean();
        final var state = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            fixtureMain(() -> {
                done.set(inactive(value));
                state.set(coordinatorDescription(value));
                if (ownsCoordinator && value == coordinatorInstance()
                        && value.availability() == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                        && Boolean.TRUE.equals(field(value, "proxyCleared"))
                        && ((IdentityHashMap<?, ?>) field(value, "members")).isEmpty()
                        && checked.compareAndSet(false, true)) {
                    // A negative receipt requires an explicit check of this same fixture owner.
                    android.util.Log.i("P052ScriptChoiceOwner", "Recheck after fixture close " + state.get());
                    value.retryRetirement();
                }
            }, Math.min(5000, deadline - SystemClock.elapsedRealtime()));
            if (done.get()) return;
            SystemClock.sleep(25);
        }
        fail(message + "; " + state.get());
    }
    private static void fixtureMain(Runnable action) { fixtureMain(action, 5000); }
    private static void fixtureMain(Runnable action, long timeoutMs) {
        assertNotSame(Looper.getMainLooper(), Looper.myLooper()); assertTrue(timeoutMs > 0 && timeoutMs <= 5000);
        final var main = new Handler(Looper.getMainLooper());
        final var task = new FutureTask<Void>(() -> { action.run(); return null; });
        assertTrue("Main rejected short fixture action", main.post(task));
        try { task.get(timeoutMs, TimeUnit.MILLISECONDS); }
        catch (Exception failure) { throw new AssertionError("Bounded fixture main action failed", failure); }
        finally { task.cancel(false); main.removeCallbacks(task); }
    }
    private static String controllerDescription(TorController value) {
        if (value == null) return "none";
        final var state = value.snapshot();
        return Integer.toHexString(System.identityHashCode(value)) + "/" + state.state + "/" + state.failure + "/g" + state.generation;
    }
    private static String coordinatorDescription(NativeFormProxyCoordinator value) {
        if (value == null) return "coordinator=none";
        final var source = field(value, "source");
        final var runtime = field(value, "runtime");
        final var token = field(runtime, "token");
        final var broker = token == null ? null : field(token, "broker");
        final TorController captured = source == null ? null : (TorController) field(source, "controller");
        return "coordinator=" + Integer.toHexString(System.identityHashCode(value)) + " availability=" + value.availability()
                + " proxyState=" + field(value, "state") + " proxyCleared=" + field(value, "proxyCleared")
                + " members=" + ((IdentityHashMap<?, ?>) field(value, "members")).size()
                + " broker=" + (broker == null ? "none" : Integer.toHexString(System.identityHashCode(broker)))
                + "/" + field(runtime, "state") + "/" + field(runtime, "failure") + " inFlight=" + field(runtime, "inFlight")
                + " inactive=" + inactive(value) + " sourceController=" + controllerDescription(captured);
    }
    private String pageDescription(WebActivity activity) {
        final var view = webView(activity);
        return "fixture=" + controllerDescription(controller) + " " + coordinatorDescription(ownedCoordinator)
                + " pages=" + pages.get() + " executions=" + executions.get() + " posts=" + posts.get()
                + " renderer=" + (field(activity, "renderer") != null) + " title=" + (view == null ? "none" : view.getTitle())
                + " progress=" + (view == null ? -1 : view.getProgress()) + " url=" + (view == null ? "none" : view.getUrl())
                + " scripts=" + (view != null && view.getSettings().getJavaScriptEnabled())
                + " nativeReady=" + field(activity, "nativeFormsReady") + " nativeFailure=" + field(activity, "nativeFormsFailure")
                + " routeFailure=" + field(activity, "displayedRouteFailure") + " initialPending=" + field(activity, "initialNavigationPending")
                + " needsLoad=" + field(activity, "needsExplicitLoad") + " choice=" + field(activity, "torJavaScriptChoice")
                + " route=" + ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText()
                + " page=" + ((TextView) activity.findViewById(R.id.viewer_page_summary)).getText();
    }
    private static void await(final String message, final BooleanSupplier condition) {
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(25); }
        assertTrue(message, condition.getAsBoolean());
    }
    private static WebView webView(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void settle() { SystemClock.sleep(350); InstrumentationRegistry.getInstrumentation().waitForIdleSync(); }
}
