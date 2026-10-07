package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.SystemClock;
import android.os.Looper;
import android.net.Uri;
import android.webkit.WebResourceRequest;

import com.acsbendi.requestinspectorwebview.RequestInspectorJavaScriptInterface.RecordedRequest;
import com.acsbendi.requestinspectorwebview.WebViewRequestType;
import android.view.View;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.graphics.Rect;
import android.webkit.WebView;
import android.widget.CompoundButton;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSource;
import okio.ForwardingSource;
import okio.Okio;

/**
 * P-029: the request debugger on the production viewer with concurrent controlled requests.
 * The direct client answers in-process (no network) and counts each path that was actually sent.
 */
@RunWith(AndroidJUnit4.class)
public class RequestDebuggerDeviceTest {
    private static final String BASE = "https://debugger.purl.invalid";
    private static final String PAGE = "<!doctype html><html><head><title>debug-page</title><link rel='icon' href='data:,'></head><body>"
            + "<iframe src='/a'></iframe><iframe src='/b'></iframe></body></html>";

    private Context context;
    private boolean oldTor, oldJs;
    private Field clientField;
    private OkHttpClient oldClient;
    private long oldDelay;
    private final Map<String, AtomicInteger> sent = new ConcurrentHashMap<>();
    private final Map<String, TrackedBody> bodies = new ConcurrentHashMap<>();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            final String path = chain.request().url().encodedPath();
            sent.computeIfAbsent(path, ignored -> new AtomicInteger()).incrementAndGet();
            final String body = "/page".equals(path) ? PAGE
                    : "<!doctype html><html><head><title>frame" + path + "</title><link rel='icon' href='data:,'></head><body>F</body></html>";
            final var tracked = new TrackedBody(body);
            bodies.put(path, tracked);
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Content-Type", "text/html; charset=UTF-8").header("Cache-Control", "no-store")
                    .body(tracked).build();
        }).build();
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        clientField.set(null, client);
        oldDelay = WebActivity.debugPromptDelayMs;
    }

    @After public void tearDown() throws Exception {
        WebActivity.debugPromptDelayMs = oldDelay;
        if (clientField != null) clientField.set(null, oldClient);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
    }

    @Test public void dropAndStepTargetTheOldestPausedRequestOnly() throws Exception {
        try (final var scenario = launchLoaded()) {
            final int aBefore = count("/a"), bBefore = count("/b"); // the initial load fetched each once
            setDebug(scenario, true);
            reload(scenario);
            stepWhileHead(scenario, BASE + "/page"); // the page itself, through all its checkpoints
            await(scenario, activity -> debugger(activity).pendingCount() == 2, "Both frame requests paused");
            final String oldest = head(scenario);
            final String other = oldest.endsWith("/a") ? BASE + "/b" : BASE + "/a";
            assertTrue(oldest, oldest.equals("GET " + BASE + "/a") || oldest.equals("GET " + BASE + "/b"));
            click(scenario, R.id.action_drop);
            await(scenario, activity -> debugger(activity).pendingCount() == 1, "Only the dropped request ended");
            assertEquals("GET " + other, head(scenario));
            stepWhileHead(scenario, other);
            await(scenario, activity -> debugger(activity).pendingCount() == 0, "Queue empty");
            SystemClock.sleep(500);
            final String droppedPath = oldest.substring(("GET " + BASE).length());
            final String steppedPath = other.substring(BASE.length());
            assertEquals("The dropped request was never sent", "/a".equals(droppedPath) ? aBefore : bBefore, count(droppedPath));
            assertEquals("The stepped request was sent once", ("/a".equals(steppedPath) ? aBefore : bBefore) + 1, count(steppedPath));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse(activity.findViewById(R.id.action_step).isEnabled());
                assertFalse(activity.findViewById(R.id.action_drop).isEnabled());
            });
        }
    }

    @Test public void runReleasesEveryPausedRequestAndStopsPausing() throws Exception {
        try (final var scenario = launchLoaded()) {
            final int pagesBefore = count("/page"), aBefore = count("/a"), bBefore = count("/b");
            setDebug(scenario, true);
            reload(scenario);
            stepWhileHead(scenario, BASE + "/page");
            await(scenario, activity -> debugger(activity).pendingCount() == 2, "Both frame requests paused before RUN");
            run(scenario);
            await(scenario, activity -> "debug-page".equals(web(activity).getTitle())
                    && count("/a") == aBefore + 1 && count("/b") == bBefore + 1
                    && debugger(activity).pendingCount() == 0, "Both requests loaded after RUN without another pause");
            assertEquals(pagesBefore + 1, count("/page"));
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse(debugger(activity).isPausing()));
        }
    }

    @Test public void reloadCancelsPausedWorkWithoutSendingIt() throws Exception {
        try (final var scenario = launchLoaded()) {
            setDebug(scenario, true);
            reload(scenario);
            stepWhileHead(scenario, BASE + "/page");
            await(scenario, activity -> debugger(activity).pendingCount() == 2, "Frame requests paused");
            final int aBefore = count("/a"), bBefore = count("/b");
            // A real click: Reload must be reachable while the debugger holds the load.
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() == 1
                    && ("GET " + BASE + "/page").equals(debugger(activity).head().label), "Only the new page request paused");
            assertEquals("Cancelled frame requests were never sent", aBefore, count("/a"));
            assertEquals(bBefore, count("/b"));
            run(scenario);
        }
    }

    @Test public void archiveReloadCancelsAPausedLinkWithoutSendingIt() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                try {
                    final var callback = WebViewExportActivity.class.getDeclaredMethod("handleImportArchiveFileResult",
                            androidx.activity.result.ActivityResult.class);
                    callback.setAccessible(true);
                    callback.invoke(activity, new androidx.activity.result.ActivityResult(android.app.Activity.RESULT_OK,
                            new Intent().setData(crypto.crab.app.purl.tor.ArchiveFixtureProvider
                                    .linkUri("https://127.0.0.1:1/page"))));
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            await(scenario, activity -> "Archive link fixture".equals(web(activity).getTitle())
                    && web(activity).getProgress() == 100 && web(activity).getContentHeight() > 0, "Archive rendered");
            setDebug(scenario, true);
            tapArchiveLink(scenario);
            await(scenario, activity -> "GET https://127.0.0.1:1/page".equals(headLabel(activity)), "Archive link paused");
            final var named = new AtomicReference<RequestDebugger.Pause>();
            final var matcher = new AtomicReference<AppRequestMatcher>();
            final String captureUrl = BASE + "/stale-body";
            final String token = "x-purl-00000001-00000000-00000000-00000000";
            BoundedActivityAction.onActivity(scenario, activity -> {
                named.set(debugger(activity).head());
                assertFalse(named.get().sent);
                // Synthetic bridge capture seam: a scripted archive can have another capture
                // pending while its link is paused. Probe its actual one-use matcher after Reload.
                matcher.set(requestMatcher(activity));
                matcher.get().addRecordedRequest(new RecordedRequest(WebViewRequestType.XML_HTTP,
                        Uri.parse(captureUrl), "POST", "retired=body", Map.of(),
                        Map.of("content-language", "cs, " + token, "content-type", "text/plain"),
                        "synthetic debugger capture", null));
            });
            reload(scenario); // archive reload has no remote address to load, but must still cancel
            final var retiredCapture = matcher.get().createWebViewRequest(new WebResourceRequest() {
                @Override public Uri getUrl() { return Uri.parse(captureUrl); }
                @Override public String getMethod() { return "POST"; }
                @Override public Map<String, String> getRequestHeaders() { return Map.of("Content-Language", "cs, " + token); }
                @Override public boolean isForMainFrame() { return false; }
                @Override public boolean isRedirect() { return false; }
                @Override public boolean hasGesture() { return false; }
            });
            assertTrue("Archive Reload retires unrelated pending body captures",
                    AppRequestMatcher.hasCaptureFailure(retiredCapture));
            assertEquals("Retired body cannot be reused", "", retiredCapture.getBody());
            // The failure page can pause a new request (e.g. favicon); that is not the cancelled link.
            await(scenario, activity -> !debugger(activity).isPaused(named.get()), "Archive link cancelled");
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse("Reload did not replay the link",
                    "GET https://127.0.0.1:1/page".equals(headLabel(activity))));
            SystemClock.sleep(500);
            assertEquals("The cancelled archive link was never sent", 0, count("/page"));
            // Release any error-page resource through the actual switch; cancelled work must
            // not leave a request counted forever without its completion.
            setDebug(scenario, false);
            await(scenario, activity -> requestCountersBalanced(activity), "Archive cancellation counters balanced");
            assertEquals("Debug off did not replay the cancelled link", 0, count("/page"));
        }
    }

    /** Deliver a late page-start callback while an actual request is paused. */
    @Test public void pageStartKeepsReloadReachableWhilePaused() throws Exception {
        try (final var scenario = launchLoaded()) {
            setDebug(scenario, true);
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() == 1, "Page request paused");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var view = web(activity);
                view.getWebViewClient().onPageStarted(view, BASE + "/page", null);
                assertTrue("Page start must keep Reload enabled", activity.findViewById(R.id.action_reload).isEnabled());
            });
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() > 0
                    && activity.findViewById(R.id.action_run).isEnabled(), "Replacement request paused and RUN enabled");
            run(scenario);
        }
    }

    private static void tapArchiveLink(final ActivityScenario<WebActivity> scenario) throws Exception {
        final var ready = new CountDownLatch(1);
        final float[] point = new float[2];
        BoundedActivityAction.onActivity(scenario, activity -> web(activity).postVisualStateCallback(29, new WebView.VisualStateCallback() {
            @Override public void onComplete(final long requestId) { ready.countDown(); }
        }));
        assertTrue("Archive painted", ready.await(5, TimeUnit.SECONDS));
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var view = web(activity);
            final var visible = new Rect();
            assertTrue("Archive link visible", view.getGlobalVisibleRect(visible));
            point[0] = visible.exactCenterX(); point[1] = visible.exactCenterY();
        });
        final long downAt = SystemClock.uptimeMillis();
        final var down = MotionEvent.obtain(downAt, downAt, MotionEvent.ACTION_DOWN, point[0], point[1], 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(down); } finally { down.recycle(); }
        SystemClock.sleep(60);
        final var up = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point[0], point[1], 0);
        up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { InstrumentationRegistry.getInstrumentation().sendPointerSync(up); } finally { up.recycle(); }
    }

    @Test public void recreationStartsWithDebugOffAndExplicitLoadDoesNotPauseInAHiddenPanel() throws Exception {
        try (final var scenario = launchLoaded()) {
            final int pagesBefore = count("/page"), aBefore = count("/a"), bBefore = count("/b");
            setDebug(scenario, true);
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.advanced_layout).getVisibility());
                assertFalse(((CompoundButton) activity.findViewById(R.id.enable_debug_switch)).isChecked());
                assertFalse("Recreation cannot restore hidden pausing", debugger(activity).isPausing());
            });
            click(scenario, R.id.tor_load_page);
            await(scenario, activity -> "debug-page".equals(web(activity).getTitle())
                    && count("/page") == pagesBefore + 1 && count("/a") == aBefore + 1 && count("/b") == bBefore + 1,
                    "Explicit load after recreation completed without a pause");
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(0, debugger(activity).pendingCount());
                assertEquals(View.GONE, activity.findViewById(R.id.debug_paused).getVisibility());
            });
        }
    }

    @Test public void promptNamesTheRequestAndNothingIsSentByTime() throws Exception {
        WebActivity.debugPromptDelayMs = 1500;
        try (final var scenario = launchLoaded()) {
            final int pagesBefore = count("/page");
            setDebug(scenario, true);
            reload(scenario);
            await(scenario, activity -> prompt(activity) != null, "Prompt after the delay");
            assertPromptNamesBoundPause(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var indicator = (android.widget.TextView) activity.findViewById(R.id.debug_paused);
                assertEquals(View.VISIBLE, indicator.getVisibility());
                assertEquals(activity.getResources().getQuantityString(R.plurals.debug_paused_head, 1, 1, "GET " + BASE + "/page"),
                        indicator.getText().toString());
                // Keep waiting: the request stays paused and is asked about again later.
                clickPrompt(activity, DialogInterface.BUTTON_POSITIVE);
            });
            BoundedActivityAction.onActivity(scenario, activity -> assertNull(prompt(activity)));
            SystemClock.sleep(500);
            assertEquals("Keep waiting sends nothing", pagesBefore, count("/page"));
            await(scenario, activity -> prompt(activity) != null, "Prompt again after another delay");
            assertEquals("A paused request is never sent by elapsed time", pagesBefore, count("/page"));
            final var named = new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                named.set(promptedPause(activity));
                clickPrompt(activity, DialogInterface.BUTTON_NEGATIVE);
            });
            // The failure page may itself request e.g. a favicon, which pauses too: check the named request.
            await(scenario, activity -> !debugger(activity).isPaused((RequestDebugger.Pause) named.get()),
                    "Prompt Drop ended the named request");
            SystemClock.sleep(500);
            assertEquals("Drop from the prompt sends nothing", pagesBefore, count("/page"));
            run(scenario);
        }
    }

    @Test public void promptRunReleasesEverythingAndTurnsDebugOff() throws Exception {
        WebActivity.debugPromptDelayMs = 1500;
        try (final var scenario = launchLoaded()) {
            final int pagesBefore = count("/page");
            setDebug(scenario, true);
            reload(scenario);
            await(scenario, activity -> prompt(activity) != null, "Prompt after the delay");
            BoundedActivityAction.onActivity(scenario, activity -> clickPrompt(activity, DialogInterface.BUTTON_NEUTRAL));
            await(scenario, activity -> "debug-page".equals(web(activity).getTitle()) && count("/page") == pagesBefore + 1,
                    "Page loaded after prompt Run");
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse(debugger(activity).isPausing());
                assertFalse("Run turns the debug switch off", ((CompoundButton) activity.findViewById(R.id.enable_debug_switch)).isChecked());
                assertEquals(View.GONE, activity.findViewById(R.id.debug_paused).getVisibility());
            });
        }
    }

    /** A modal Drop ends only its named pause; the following prompt names the current oldest. */
    @Test public void promptDropEndsItsNamedPauseAndTheNextNamesTheOldest() throws Exception {
        WebActivity.debugPromptDelayMs = 1500;
        try (final var scenario = launchLoaded()) {
            final int aBefore = count("/a"), bBefore = count("/b");
            setDebug(scenario, true);
            reload(scenario);
            stepWhileHead(scenario, BASE + "/page");
            await(scenario, activity -> debugger(activity).pendingCount() == 2, "Both frame requests paused");
            await(scenario, activity -> prompt(activity) != null, "First prompt");
            assertPromptNamesBoundPause(scenario);
            final var named = new AtomicReference<RequestDebugger.Pause>();
            final var firstPrompt = new AtomicReference<AlertDialog>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                named.set(promptedPause(activity));
                firstPrompt.set(prompt(activity));
                clickPrompt(activity, DialogInterface.BUTTON_NEGATIVE);
            });
            await(scenario, activity -> !debugger(activity).isPaused(named.get())
                    && prompt(activity) != null && prompt(activity) != firstPrompt.get(), "Next prompt after modal Drop");
            BoundedActivityAction.onActivity(scenario, activity -> assertTrue(debugger(activity).head() != named.get()));
            assertPromptNamesBoundPause(scenario);
            assertEquals("Modal Drop sends neither held frame", aBefore, count("/a"));
            assertEquals(bBefore, count("/b"));
            run(scenario);
            final String droppedPath = named.get().label.substring(("GET " + BASE).length());
            final String otherPath = "/a".equals(droppedPath) ? "/b" : "/a";
            await(scenario, activity -> count(otherPath) == ("/a".equals(otherPath) ? aBefore : bBefore) + 1,
                    "Run sent only the surviving frame once");
            assertEquals("Named Drop never sent its frame", "/a".equals(droppedPath) ? aBefore : bBefore, count(droppedPath));
        }
    }

    @Test public void viewerPauseAndCloseCancelPausedWorkWithoutReplay() throws Exception {
        final int pagesBefore;
        try (final var scenario = launchLoaded()) {
            pagesBefore = count("/page");
            setDebug(scenario, true);
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() == 1, "Page request paused");
            final var named = new AtomicReference<RequestDebugger.Pause>();
            BoundedActivityAction.onActivity(scenario, activity -> named.set(debugger(activity).head()));
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
            SystemClock.sleep(1000);
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            SystemClock.sleep(1000);
            assertEquals("Viewer pause cancelled the paused request; resume does not send it", pagesBefore, count("/page"));
            await(scenario, activity -> !debugger(activity).isPaused(named.get()), "Viewer pause ended its held request");
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse("Resume did not replay the page",
                    ("GET " + BASE + "/page").equals(headLabel(activity))));
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() == 1, "New page request paused");
        }
        SystemClock.sleep(1000);
        assertEquals("Closing the viewer never sends its paused request", pagesBefore, count("/page"));
    }

    @Test public void debugOffReleasesThePausedRequest() throws Exception {
        try (final var scenario = launchLoaded()) {
            final int pagesBefore = count("/page");
            setDebug(scenario, true);
            reload(scenario);
            await(scenario, activity -> debugger(activity).pendingCount() == 1, "Page request paused");
            assertEquals(pagesBefore, count("/page"));
            setDebug(scenario, false);
            await(scenario, activity -> "debug-page".equals(web(activity).getTitle()) && count("/page") == pagesBefore + 1,
                    "Debug off released the request");
        }
    }

    /**
     * Checkpoints after sending are labelled as such: the prompt says the request was already sent,
     * and Drop discards only the response (no additional send).
     */
    @Test public void responseSidePromptSaysTheRequestWasAlreadySent() throws Exception {
        WebActivity.debugPromptDelayMs = 5000; // margin for stepping without another frame’s prompt racing it
        try (final var scenario = launchLoaded()) {
            setDebug(scenario, true);
            reload(scenario);
            stepWhileHead(scenario, BASE + "/page");
            await(scenario, activity -> debugger(activity).pendingCount() == 2, "Both frames paused");
            // A frame response also checks DROP while another request remains paused.
            final String label = head(scenario);
            final String path = label.substring(("GET " + BASE).length());
            assertTrue(path, "/a".equals(path) || "/b".equals(path));
            final int beforeSent = count(path);
            for (int steps = 0; steps < 6 && count(path) == beforeSent; steps++) {
                await(scenario, activity -> label.equals(headLabel(activity)), "Frame request paused");
                final var before = new AtomicReference<Object>();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    before.set(debugger(activity).head());
                    assertFalse("Not yet sent", debugger(activity).head().sent);
                });
                click(scenario, R.id.action_step);
                await(scenario, activity -> debugger(activity).head() != before.get(), "Next checkpoint");
                SystemClock.sleep(150);
            }
            assertEquals("Sent once", beforeSent + 1, count(path));
            await(scenario, activity -> label.equals(headLabel(activity)) && debugger(activity).head().sent
                    && debugger(activity).pendingCount() == 2, "Paused after sending");
            final var heldBody = bodies.get(path);
            assertNotNull(heldBody);
            assertEquals("Paused response is still owned", 0, heldBody.closeCalls.get());
            BoundedActivityAction.onActivity(scenario, activity -> assertEquals(
                    activity.getResources().getQuantityString(R.plurals.debug_paused_head, 2, 2,
                            activity.getString(R.string.debug_paused_response, label)),
                    ((android.widget.TextView) activity.findViewById(R.id.debug_paused)).getText().toString()));
            await(scenario, activity -> prompt(activity) != null, "Response-side prompt");
            assertPromptNamesBoundPause(scenario);
            final var named = new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                named.set(promptedPause(activity));
                assertEquals("Response prompt targets the stepped frame", label, promptedPause(activity).label);
                assertTrue("Response prompt is post-send", promptedPause(activity).sent);
                clickPrompt(activity, DialogInterface.BUTTON_NEGATIVE);
            });
            // AlertDialog dispatches button callbacks later; completion can replace the status,
            // but the actual feedback remains in the console for this frame request.
            await(scenario, activity -> consoleContains(activity,
                    "DEBUG: DROP - " + label + ": the response is discarded; the request was already sent."),
                    "Response-side DROP feedback");
            await(scenario, activity -> !debugger(activity).isPaused((RequestDebugger.Pause) named.get()),
                    "Drop ended the response-side pause");
            assertTrue("DROP disposes the held response", heldBody.closed.await(5, TimeUnit.SECONDS));
            assertEquals("Underlying response source closes once", 1, heldBody.closeCalls.get());
            assertFalse("Response disposal stays off the UI thread", heldBody.closedOnMain.get());
            SystemClock.sleep(500);
            assertEquals("Dropping a response sends nothing more", beforeSent + 1, count(path));
            run(scenario);
        }
    }

    /** Main-frame failures must not erase the phase-specific DROP confirmation. */
    @Test public void mainPageDropFeedbackSurvivesErrorPageAndDebugOff() throws Exception {
        for (final boolean afterSending : new boolean[]{false, true}) {
            try (final var scenario = launchLoaded()) {
                await(scenario, activity -> pageFinished(activity), "Initial page finished");
                final int pagesBefore = count("/page");
                setDebug(scenario, true);
                reload(scenario);
                BoundedActivityAction.onActivity(scenario, activity -> assertFalse(pageFinished(activity)));
                await(scenario, activity -> ("GET " + BASE + "/page").equals(headLabel(activity)), "Page paused");
                if (afterSending) {
                    for (int steps = 0; steps < 6 && count("/page") == pagesBefore; steps++) {
                        final var before = new AtomicReference<RequestDebugger.Pause>();
                        BoundedActivityAction.onActivity(scenario, activity -> before.set(debugger(activity).head()));
                        click(scenario, R.id.action_step);
                        await(scenario, activity -> debugger(activity).head() != before.get(), "Next page checkpoint");
                        SystemClock.sleep(150);
                    }
                    await(scenario, activity -> debugger(activity).head() != null && debugger(activity).head().sent,
                            "Page response paused after sending");
                }
                BoundedActivityAction.onActivity(scenario, activity -> assertEquals(afterSending, debugger(activity).head().sent));
                click(scenario, R.id.action_drop);
                setDebug(scenario, false); // release any error-page resources, without replaying the page
                await(scenario, activity -> pageFinished(activity), "Dropped page finished rendering its failure");
                final String feedback = "DEBUG: DROP - GET " + BASE + "/page: " + (afterSending
                        ? "the response is discarded; the request was already sent."
                        : "the paused request will not be sent.");
                BoundedActivityAction.onActivity(scenario, activity -> assertTrue("DROP confirmation survives page start and debug off",
                        consoleContains(activity, feedback)));
                assertEquals("DROP never sends or resends the page", pagesBefore + (afterSending ? 1 : 0), count("/page"));
            }
        }
    }

    private static boolean pageFinished(final WebActivity activity) {
        try {
            final Field field = WebActivity.class.getDeclaredField("pageLoaded");
            field.setAccessible(true);
            return field.getBoolean(activity) && web(activity).getProgress() == 100;
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void assertPromptNamesBoundPause(final ActivityScenario<WebActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var named = promptedPause(activity);
            assertNotNull(named);
            assertTrue(debugger(activity).isPaused(named));
            final var message = (android.widget.TextView) prompt(activity).findViewById(android.R.id.message);
            assertEquals(activity.getString(named.sent ? R.string.debug_prompt_message_sent : R.string.debug_prompt_message,
                    named.label), message.getText().toString());
        });
    }

    private ActivityScenario<WebActivity> launchLoaded() {
        final var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, BASE + "/page"));
        await(scenario, activity -> "debug-page".equals(web(activity).getTitle()) && count("/a") >= 1 && count("/b") >= 1,
                "Initial page with both frames");
        return scenario;
    }

    private static void setDebug(final ActivityScenario<WebActivity> scenario, final boolean enabled) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            if (activity.findViewById(R.id.advanced_layout).getVisibility() != View.VISIBLE)
                clickControl(activity, R.id.advanced);
        });
        // Expanding Advanced schedules Android layout; do not click its zero-sized children
        // in that same UI callback. Wait for layout/scroll just as a user must.
        awaitControlInViewport(scenario, R.id.enable_debug_switch);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final CompoundButton toggle = activity.findViewById(R.id.enable_debug_switch);
            if (toggle.isChecked() != enabled) clickControl(activity, R.id.enable_debug_switch);
            assertEquals(enabled, toggle.isChecked());
        });
    }

    private static void reload(final ActivityScenario<WebActivity> scenario) {
        click(scenario, R.id.action_reload);
    }

    /** Run uses the modal dialog if it is covering the panel. */
    private static void run(final ActivityScenario<WebActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var dialog = prompt(activity);
            if (dialog != null) {
                clickPrompt(activity, DialogInterface.BUTTON_NEUTRAL);
            } else clickControl(activity, R.id.action_run);
        });
    }

    private static void clickPrompt(final WebActivity activity, final int which) {
        final var dialog = prompt(activity);
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        final var button = dialog.getButton(which);
        assertTrue(button.isEnabled());
        assertTrue(button.isClickable());
        assertTrue(button.isShown());
        assertTrue("Modal button in viewport", button.getGlobalVisibleRect(new Rect()));
        assertTrue(button.performClick());
    }

    /** Enabled, clickable, shown controls, with no debugger prompt covering the panel. */
    private static void click(final ActivityScenario<WebActivity> scenario, final int id) {
        awaitControlInViewport(scenario, id);
        BoundedActivityAction.onActivity(scenario, activity -> clickControl(activity, id));
    }

    private static void awaitControlInViewport(final ActivityScenario<WebActivity> scenario, final int id) {
        await(scenario, activity -> {
            assertNull("A modal prompt covers the panel", prompt(activity));
            final View control = activity.findViewById(id);
            if (!control.isShown() || !control.isEnabled() || control.getWidth() == 0
                    || control.getHeight() == 0 || control.isLayoutRequested()) return false;
            control.requestRectangleOnScreen(new Rect(0, 0, control.getWidth(), control.getHeight()), true);
            return control.getGlobalVisibleRect(new Rect());
        }, "Control laid out in viewport: " + id);
    }

    private static void clickControl(final WebActivity activity, final int id) {
        assertNull("A modal prompt covers the panel", prompt(activity));
        final View control = activity.findViewById(id);
        assertTrue("Control enabled: " + activity.getResources().getResourceEntryName(id), control.isEnabled());
        assertTrue(control.isClickable());
        assertTrue(control.isShown());
        control.requestRectangleOnScreen(new Rect(0, 0, control.getWidth(), control.getHeight()), true);
        assertTrue("Control in viewport", control.getGlobalVisibleRect(new Rect()));
        if (control instanceof CompoundButton) {
            // CompoundButton toggles before super.performClick(); without an OnClickListener
            // its return value is false even though the user's toggle succeeded.
            final var toggle = (CompoundButton) control;
            final boolean before = toggle.isChecked();
            control.performClick();
            assertTrue("Toggle changed", before != toggle.isChecked());
        } else assertTrue(control.performClick());
    }

    /** STEP the head while it is {@code url}, waiting for each next checkpoint or completion. */
    private void stepWhileHead(final ActivityScenario<WebActivity> scenario, final String url) {
        final String label = "GET " + url;
        await(scenario, activity -> label.equals(headLabel(activity)), "Paused at " + label);
        for (int steps = 0; steps < 10 && label.equals(head(scenario)); steps++) {
            final var before = new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                before.set(debugger(activity).head());
                clickControl(activity, R.id.action_step);
            });
            await(scenario, activity -> debugger(activity).head() != before.get(), "Next checkpoint after STEP");
            SystemClock.sleep(150); // let the stepped request reach its next checkpoint, if any
        }
        assertFalse("Stepped through " + label, label.equals(head(scenario)));
    }

    private static String headLabel(final WebActivity activity) {
        final var head = debugger(activity).head();
        return head == null ? null : head.label;
    }

    private static String head(final ActivityScenario<WebActivity> scenario) {
        final var label = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, activity -> label.set(headLabel(activity)));
        return label.get();
    }

    private int count(final String path) {
        final var counter = sent.get(path);
        return counter == null ? 0 : counter.get();
    }

    private static AppRequestMatcher requestMatcher(final WebActivity activity) {
        try {
            final Field field = WebActivity.class.getDeclaredField("requestMatcher");
            field.setAccessible(true);
            return (AppRequestMatcher) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static RequestDebugger debugger(final WebActivity activity) {
        try {
            final Field field = WebActivity.class.getDeclaredField("debugger");
            field.setAccessible(true);
            return (RequestDebugger) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static boolean consoleContains(final WebActivity activity, final String message) {
        try {
            final Field field = WebActivity.class.getDeclaredField("consoleLogItems");
            field.setAccessible(true);
            return ((java.util.List<?>) field.get(activity)).stream()
                    .anyMatch(item -> message.equals(((WebConsoleItem) item).message));
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static RequestDebugger.Pause promptedPause(final WebActivity activity) {
        try {
            final Field field = WebActivity.class.getDeclaredField("promptedPause");
            field.setAccessible(true);
            return (RequestDebugger.Pause) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static boolean requestCountersBalanced(final WebActivity activity) {
        try {
            final var requests = WebActivity.class.getDeclaredField("requestCounter");
            final var responses = WebActivity.class.getDeclaredField("responseCounter");
            requests.setAccessible(true); responses.setAccessible(true);
            return debugger(activity).pendingCount() == 0 && requests.getInt(activity) == responses.getInt(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static AlertDialog prompt(final WebActivity activity) {
        try {
            final Field field = WebActivity.class.getDeclaredField("debugPrompt");
            field.setAccessible(true);
            return (AlertDialog) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }

    /** Observe actual source disposal without changing fixture bytes or adding blocking I/O. */
    private static final class TrackedBody extends ResponseBody {
        final AtomicInteger closeCalls = new AtomicInteger();
        final AtomicBoolean closedOnMain = new AtomicBoolean();
        final CountDownLatch closed = new CountDownLatch(1);
        final ResponseBody delegate;
        final BufferedSource source;

        TrackedBody(final String html) {
            delegate = ResponseBody.create(MediaType.parse("text/html"), html);
            source = Okio.buffer(new ForwardingSource(delegate.source()) {
                @Override public void close() throws IOException {
                    closeCalls.incrementAndGet();
                    if (Looper.myLooper() == Looper.getMainLooper()) closedOnMain.set(true);
                    try { super.close(); } finally { closed.countDown(); }
                }
            });
        }

        @Override public MediaType contentType() { return delegate.contentType(); }
        @Override public long contentLength() { return delegate.contentLength(); }
        @Override public BufferedSource source() { return source; }
    }

    private static void await(final ActivityScenario<WebActivity> scenario, final Predicate<WebActivity> condition, final String what) {
        final var met = new AtomicReference<Boolean>(false);
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> met.set(condition.test(activity)));
            if (met.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(what + " did not happen within 15 s");
    }
}
