package crypto.crab.app.purl.tor;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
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
    private static final String BODY = "choice=synthetic";
    private static final String HTML = "<!doctype html><html><head><title>scripts-off</title></head><body>Fixture"
            + "<script>document.title='scripts-on';var marker=new Image();marker.src='/executed';"
            + "function sendFixture(){var x=new XMLHttpRequest();x.open('POST','/body');"
            + "x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');x.send('" + BODY + "');}"
            + "</script></body></html>";
    private Context context;
    private boolean oldTor;
    private boolean oldJs;
    private boolean oldSafeBrowsing;
    private Field directField;
    private OkHttpClient oldDirect;
    private TorController controller;
    private TorController oldController;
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
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), "/choice".equals(path) ? HTML : "ok")).build();
        }).build();
        directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true);
        oldDirect = (OkHttpClient) directField.get(null);
        directField.set(null, client);
        controller = new TorController(new Handler(Looper.getMainLooper()), new TorController.Backend() {
            @Override public void bind(TorController.BackendEvents events) { events.bound(); }
            @Override public TorController.ProbeResult probe() {
                return ready ? TorController.ProbeResult.ready(new InetSocketAddress("127.0.0.1", 19050))
                        : TorController.ProbeResult.waitingForControl();
            }
        }, SystemClock::elapsedRealtime, new TorController.Timing(15000, 15000, 3000, 50, 60000),
                // Like production, the Tor client proxies through the endpoint (P-028 leases it);
                // the interceptor still answers before any connection is made.
                endpoint -> client.newBuilder().proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS, endpoint)).build());
        oldController = TorController.setInstanceForTests(controller);
    }

    @After public void tearDown() throws Exception {
        if (controller != null) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(controller::closeForTests);
            TorController.setInstanceForTests(oldController);
        }
        if (directField != null) directField.set(null, oldDirect);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafeBrowsing);
    }

    @Test public void initiallyEnabledPreferenceWaitsForChoiceAndRecommendedOffRemainsLocal() {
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
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            scenario.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            settle();
            assertEquals("Recreation must not replay navigation", 1, pages.get());
            scenario.onActivity(activity -> activity.findViewById(R.id.tor_load_page).performClick());
            awaitPage(scenario, false, 2);
            assertEquals(0, executions.get());
        }
    }

    @Test public void explicitContinuePreservesBodyInspectionAndConsentAcrossSameViewerLifecycle() {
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
            onView(withText(R.string.tor_javascript_warning_title)).check(doesNotExist());
            assertNotice(scenario, R.string.tor_javascript_reduced_protection);
            settle();
            assertEquals(1, pages.get());
            assertEquals(1, posts.get());
            scenario.onActivity(activity -> activity.findViewById(R.id.tor_load_page).performClick());
            awaitPage(scenario, true, 2);
            await("Recreated viewer did not execute its newly loaded script", () -> executions.get() == 2);
        }
        try (final var newViewer = launch()) {
            newViewer.onActivity(activity -> assertFalse(webView(activity).getSettings().getJavaScriptEnabled()));
            onView(withText(R.string.tor_javascript_warning_title)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                    androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
            assertEquals("A new viewer must require its own choice", 2, pages.get());
        }
    }

    @Test public void cancelKeepsScriptsOffAndRequiresExplicitLoad() {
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
        try (final var scenario = launch()) {
            assertPending(scenario);
            scenario.recreate();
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
        try (final var scenario = launch()) {
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            awaitPage(scenario, false, 1);
            final var originalClient = new AtomicReference<android.webkit.WebViewClient>();
            scenario.onActivity(activity -> {
                originalClient.set(webView(activity).getWebViewClient());
                activity.findViewById(R.id.tor_javascript_choice).performClick();
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
            });
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            scenario.onActivity(activity -> {
                assertSame(originalClient.get(), webView(activity).getWebViewClient());
                activity.findViewById(R.id.tor_javascript_choice).performClick();
            });
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            scenario.onActivity(activity -> activity.findViewById(R.id.tor_javascript_choice).performClick());
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertEquals("Changing the choice must not navigate", 1, pages.get());
            scenario.onActivity(activity -> {
                assertSame("One inspector registration per WebView", originalClient.get(), webView(activity).getWebViewClient());
                activity.findViewById(R.id.tor_load_page).performClick();
            });
            awaitPage(scenario, true, 2);
            scenario.onActivity(activity -> webView(activity).evaluateJavascript("sendFixture()", ignored -> { }));
            await("POST did not arrive after explicit script choice", () -> posts.get() >= 1);
            settle();
            assertEquals("Repeated choices must not stack inspector wrappers", 1, posts.get());
            assertEquals(BODY, receivedBody.get());
        }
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

    @Test public void pendingConsentDoesNotOpenProviderAndCancelDiscardsSelectedUri() {
        final var blocked = android.net.Uri.parse("content://crypto.crab.app.purl.test.archive_transfer/blocked");
        context.getContentResolver().call(blocked, "reset", null, null);
        try (final var scenario = launchArchive()) {
            deliverArchiveResult(scenario, blocked);
            settle();
            assertEquals("No provider work before consent", 0,
                    context.getContentResolver().call(blocked, "status", null, null).getInt("opened"));
            onView(withId(android.R.id.button3)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            scenario.onActivity(activity -> activity.findViewById(R.id.tor_javascript_choice).performClick());
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertEquals("Review must not revive the cancelled selection", 0,
                    context.getContentResolver().call(blocked, "status", null, null).getInt("opened"));
            assertArchiveNotLoaded(scenario);
            deliverArchiveResult(scenario);
            awaitArchive(scenario, true);
        } finally { context.getContentResolver().call(blocked, "release", null, null); }
    }

    @Test public void freshSelectionReplacesUriHeldBeforePreferenceChange() {
        final var blocked = android.net.Uri.parse("content://crypto.crab.app.purl.test.archive_transfer/blocked");
        context.getContentResolver().call(blocked, "reset", null, null);
        try (final var scenario = launchArchive()) {
            deliverArchiveResult(scenario, blocked);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            scenario.moveToState(Lifecycle.State.RESUMED);
            deliverArchiveResult(scenario);
            awaitArchive(scenario, false);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            scenario.moveToState(Lifecycle.State.RESUMED);
            tapConsentAfterTransition(android.R.id.button1);
            settle();
            assertEquals("A later consent must not revive the replaced URI", 0,
                    context.getContentResolver().call(blocked, "status", null, null).getInt("opened"));
            awaitArchive(scenario, false);
        } finally { context.getContentResolver().call(blocked, "release", null, null); }
    }

    @Test public void archivePositiveControlImportsThroughContentResult() {
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final var scenario = launchArchive()) {
            deliverArchiveResult(scenario);
            awaitArchive(scenario, false);
        }
    }

    @Test public void pendingArchiveRendersAfterEitherAllowedChoice() {
        for (final boolean scripts : new boolean[]{false, true}) {
            try (final var scenario = launchArchive()) {
                deliverArchiveResult(scenario);
                assertArchiveNotLoaded(scenario);
                onView(withId(scripts ? android.R.id.button2 : android.R.id.button1))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                awaitArchive(scenario, scripts);
                assertNotice(scenario, scripts ? R.string.tor_javascript_reduced_protection : R.string.tor_javascript_off_notice);
            }
        }
    }

    @Test public void archiveCancelAndBackDiscardPendingSelection() {
        for (final boolean back : new boolean[]{false, true}) {
            try (final var scenario = launchArchive()) {
                deliverArchiveResult(scenario);
                assertArchiveNotLoaded(scenario);
                if (back) onView(androidx.test.espresso.matcher.ViewMatchers.isRoot())
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .perform(androidx.test.espresso.action.ViewActions.pressBack());
                else onView(withId(android.R.id.button3)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                settle();
                assertArchiveNotLoaded(scenario);
                scenario.onActivity(activity -> activity.findViewById(R.id.tor_javascript_choice).performClick());
                onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                settle();
                assertArchiveNotLoaded(scenario);
                // A fresh explicit selection still works: cancellation did not damage import mode.
                deliverArchiveResult(scenario);
                awaitArchive(scenario, true);
            }
        }
    }

    @Test public void archivePendingLifecycleNeverLoadsWithoutChoiceOrReplaysAfterRecreation() {
        try (final var scenario = launchArchive()) {
            deliverArchiveResult(scenario);
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            assertArchiveNotLoaded(scenario);
            tapConsentAfterTransition(android.R.id.button1);
            awaitArchive(scenario, false);
            scenario.recreate();
            assertArchiveNotLoaded(scenario);
        }
        try (final var scenario = launchArchive()) {
            deliverArchiveResult(scenario);
            scenario.recreate();
            assertArchiveNotLoaded(scenario);
            onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
            settle();
            assertArchiveNotLoaded(scenario);
            deliverArchiveResult(scenario);
            awaitArchive(scenario, true);
        }
    }

    @Test public void dismissedWarningCannotCancelNewArchiveChoice() {
        try (final var scenario = launchArchive()) {
            final var oldDialog = new AtomicReference<androidx.appcompat.app.AlertDialog>();
            scenario.onActivity(activity -> {
                try {
                    final var field = WebActivity.class.getDeclaredField("torJavaScriptDialog");
                    field.setAccessible(true);
                    oldDialog.set((androidx.appcompat.app.AlertDialog) field.get(activity));
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            deliverArchiveResult(scenario);
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            // Deliver the old dialog's asynchronous cancellation after its replacement exists.
            scenario.onActivity(activity -> oldDialog.get().cancel());
            tapConsentAfterTransition(android.R.id.button1);
            awaitArchive(scenario, false);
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
        return ActivityScenario.launch(new Intent(context, WebActivity.class));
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
            assertNull("Pending/discarded archive must not navigate", webView(activity).getUrl());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.open_archive).getVisibility());
        });
    }
    private void awaitArchive(final ActivityScenario<WebActivity> scenario, final boolean scripts) {
        final var rendered = new AtomicBoolean();
        try {
            await("Synthetic MHT did not render through the import-result path", () -> {
                scenario.onActivity(activity -> rendered.set("Archive fixture".equals(webView(activity).getTitle())
                        && webView(activity).getProgress() == 100 && webView(activity).getContentHeight() > 0));
                return rendered.get();
            });
        } catch (AssertionError failure) {
            final var observed = new AtomicReference<String>();
            scenario.onActivity(activity -> {
                final var view = webView(activity);
                observed.set("title=" + view.getTitle() + " progress=" + view.getProgress()
                        + " contentHeight=" + view.getContentHeight() + " viewHeight=" + view.getHeight()
                        + " shown=" + view.isShown() + " urlPresent=" + (view.getUrl() != null)
                        + " scripts=" + view.getSettings().getJavaScriptEnabled());
            });
            throw new AssertionError("Synthetic archive state: " + observed.get(), failure);
        }
        scenario.onActivity(activity -> {
            assertEquals(scripts, webView(activity).getSettings().getJavaScriptEnabled());
            assertEquals(View.GONE, activity.findViewById(R.id.open_archive).getVisibility());
            assertEquals(View.VISIBLE, webView(activity).getVisibility());
        });
        assertEquals("Offline fixture must not navigate to the HTTP fixture", 0, pages.get());
        // MHT script execution is provider-dependent; effective settings are the contract here.
    }

    @Test public void localizedChoicesAndNoticesRemainReadable() throws Exception {
        final String originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final java.util.Locale originalLocale = java.util.Locale.getDefault();
        try {
            for (final String language : new String[]{"en", "cs", "es", "ru"}) {
                SharedPreferencesUtils.setAppLanguage(context, language);
                try (final var scenario = launch()) {
                    for (final int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                        onView(withId(id)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check((view, error) -> {
                            if (error != null) throw error;
                            assertReadable((TextView) view);
                        });
                    }
                    capture("dialog-" + language);
                    onView(withId(android.R.id.button2)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                    await("Localized viewer did not load", () -> executions.get() >= 1);
                    scenario.onActivity(activity -> assertReadable(activity.findViewById(R.id.tor_javascript_notice)));
                    capture("enabled-" + language);
                    scenario.onActivity(activity -> activity.findViewById(R.id.tor_javascript_choice).performClick());
                    onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                    scenario.onActivity(activity -> assertReadable(activity.findViewById(R.id.tor_javascript_notice)));
                    capture("disabled-" + language);
                }
            }
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, originalLanguage);
            java.util.Locale.setDefault(originalLocale);
        }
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

    private ActivityScenario<WebActivity> launch() {
        return ActivityScenario.launch(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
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
        await("Controlled page did not finish", () -> {
            scenario.onActivity(activity -> loaded.set(pages.get() >= minimumPages && webView(activity).getProgress() == 100
                    && (scripts ? "scripts-on" : "scripts-off").equals(webView(activity).getTitle())));
            return loaded.get();
        });
    }
    private static void await(final String message, final BooleanSupplier condition) {
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(25); }
        assertTrue(message, condition.getAsBoolean());
    }
    private static WebView webView(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static void settle() { SystemClock.sleep(350); InstrumentationRegistry.getInstrumentation().waitForIdleSync(); }
}
