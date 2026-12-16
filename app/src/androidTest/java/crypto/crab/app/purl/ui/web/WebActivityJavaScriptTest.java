package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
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
import org.json.JSONObject;
import org.json.JSONTokener;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

@RunWith(AndroidJUnit4.class)
public class WebActivityJavaScriptTest {
    private static final String FIXTURE_URL = "https://purl.invalid/fixture";
    private static final String BLOCKED_TITLE = "script-blocked";
    private static final String EXECUTED_TITLE = "script-executed";
    private static final String POST_BODY = "fixture=value";
    private static final String HTML = "<!doctype html><html><head><title>script-blocked</title>"
            + "</head><body><script>document.title='script-executed';"
            + "function sendFixture(){var x=new XMLHttpRequest();x.open('POST','/body');"
            + "x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');"
            + "x.send('fixture=value');}</script>Fixture</body></html>";

    private static final String DIAGNOSTIC_ARGUMENT = "purlJavascriptCompatibilityDiagnostic";
    private static final String DIAGNOSTIC_TAG = "PurlJavascriptCompat";
    // Synthetic fixture observation only. No response, URL, headers, body or exception text.
    private static final String XHR_OBSERVATION = "window.__purlFixtureDiagnostic={stage:'created',"
            + "readyState:0,status:0,stateChanges:0,load:false,error:false,abort:false,timeout:false};"
            + "var d=window.__purlFixtureDiagnostic;"
            + "x.addEventListener('readystatechange',function(){d.readyState=x.readyState;"
            + "d.status=x.status;d.stateChanges++;});"
            + "['load','error','abort','timeout'].forEach(function(event){"
            + "x.addEventListener(event,function(){d[event]=true;});});";
    private static final String DIAGNOSTIC_SEND = String.join("\n",
            "(function(){var p=XMLHttpRequest.prototype;var d={};",
            "d.bridge=typeof RequestInspection;",
            "d.recordXhr=typeof RequestInspection==='undefined'?'undefined':typeof RequestInspection.recordXhr;",
            "d.nativeOpen=typeof p._open;d.nativeHeader=typeof p._setRequestHeader;d.nativeSend=typeof p._send;",
            "d.appOpen=String(p.open).indexOf('states.set')>=0;",
            "d.appSend=String(p.send).indexOf('state.capture')>=0;",
            "d.url=typeof URL;d.weakMap=typeof WeakMap;d.textEncoder=typeof TextEncoder;",
            "d.textDecoder=typeof TextDecoder;d.crypto=typeof crypto;",
            "d.random=typeof crypto==='undefined'?'undefined':typeof crypto.getRandomValues;",
            "d.padStart=typeof String.prototype.padStart;d.arrayFrom=typeof Array.from;",
            "d.objectAssign=typeof Object.assign;d.secureContext=window.isSecureContext===true;",
            "try{sendFixture();d.invocation='returned';}catch(e){d.invocation='threw';",
            "var names=['Error','TypeError','ReferenceError','SyntaxError','RangeError','DOMException',",
            "'SecurityError','InvalidStateError','NetworkError'];",
            "d.exceptionName=names.indexOf(e.name)>=0?e.name:'Other';}",
            "return JSON.stringify(d);})()");
    private static final String DIAGNOSTIC_XHR = "JSON.stringify(window.__purlFixtureDiagnostic"
            + "||{stage:'not-created'})";

    private boolean compatibilityDiagnostic;
    private Context context;
    private boolean previousJavaScript;
    private boolean previousTor;
    private boolean previousSafeBrowsing;
    private Field clientField;
    private OkHttpClient previousClient;
    private final AtomicInteger pageRequests = new AtomicInteger();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private final CountDownLatch postReceived = new CountDownLatch(1);

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        previousJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        previousTor = SharedPreferencesUtils.isAppUseTor(context);
        previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var argument = InstrumentationRegistry.getArguments().getString(DIAGNOSTIC_ARGUMENT);
        assertTrue(DIAGNOSTIC_ARGUMENT + " must be true or false when supplied",
                argument == null || "true".equals(argument) || "false".equals(argument));
        compatibilityDiagnostic = "true".equals(argument);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        previousClient = (OkHttpClient) clientField.get(null);
        // Exercise the real WebView/adapter without contacting a network destination.
        clientField.set(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"purl.invalid".equals(request.url().host())) {
                throw new java.io.IOException("Unexpected fixture destination");
            }
            if ("POST".equals(request.method())) {
                final var buffer = new Buffer();
                if (request.body() != null) {
                    request.body().writeTo(buffer);
                }
                receivedBody.set(buffer.readUtf8());
                postReceived.countDown();
            }
            var responseHtml = compatibilityDiagnostic ? diagnosticHtml() : HTML;
            if ("/fixture".equals(request.url().encodedPath())) {
                final var documentId = pageRequests.incrementAndGet();
                responseHtml = responseHtml.replace(BLOCKED_TITLE, BLOCKED_TITLE + "-" + documentId)
                        .replace(EXECUTED_TITLE, EXECUTED_TITLE + "-" + documentId);
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                    .header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"), responseHtml)).build();
        }).build());
    }

    @After
    public void tearDown() throws Exception {
        if (clientField != null) {
            clientField.set(null, previousClient);
        }
        SharedPreferencesUtils.setAppUseJavascript(context, previousJavaScript);
        SharedPreferencesUtils.setAppUseTor(context, previousTor);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
    }

    @Test
    public void javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation() {
        try (final var scenario = launchViewer()) {
            awaitRenderer(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> assertFalse(
                    "JavaScript-off was overridden during setup",
                    webView(activity).getSettings().getJavaScriptEnabled()));
            awaitPage(scenario, BLOCKED_TITLE, 1);
            scenario.onActivity(activity -> {
                assertFalse("JavaScript-off was overridden during setup",
                        webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getDomStorageEnabled());
                assertEquals(SharedPreferencesUtils.isAppUseSafeBrowsing(context),
                        webView(activity).getSettings().getSafeBrowsingEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
            final var beforeReload = pageRequests.get();
            scenario.onActivity(activity -> activity.findViewById(R.id.action_reload).performClick());
            awaitPage(scenario, BLOCKED_TITLE, beforeReload + 1);
            final var beforeRecreation = pageRequests.get();
            scenario.recreate();
            int load = awaitDirectControl(scenario, true);
            if (load == R.id.tor_retry) {
                activateVisibleControl(scenario, load);
                load = awaitDirectControl(scenario, false);
            }
            SystemClock.sleep(250);
            assertEquals("Recreation and Retry must not replay navigation", beforeRecreation, pageRequests.get());
            activateVisibleControl(scenario, load);
            awaitPage(scenario, BLOCKED_TITLE, beforeRecreation + 1);
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
        }
    }

    @Test
    public void javascriptOffIsReappliedWhenViewerResumes() {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer()) {
            awaitPage(scenario, EXECUTED_TITLE, 1);
            scenario.moveToState(Lifecycle.State.CREATED);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var beforeResume = pageRequests.get();
            scenario.moveToState(Lifecycle.State.RESUMED);
            SystemClock.sleep(250);
            assertEquals("Resume must apply settings without reloading", beforeResume, pageRequests.get());
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getSafeBrowsingEnabled());
            });
            scenario.onActivity(activity -> activity.findViewById(R.id.action_reload).performClick());
            awaitPage(scenario, BLOCKED_TITLE, beforeResume + 1);
            scenario.onActivity(activity -> {
                assertFalse(webView(activity).getSettings().getJavaScriptEnabled());
                assertFalse(webView(activity).getSettings().getSafeBrowsingEnabled());
                assertInspectionNotice(activity, View.VISIBLE);
            });
        }
    }

    @Test
    public void javascriptOnExecutesScriptsAndPreservesPostBodyInspection() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        try (final var scenario = launchViewer();
             final BoundedActivityAction.Cleanup finish = compatibilityDiagnostic
                     ? BoundedActivityAction.finishBeforeClose(scenario) : () -> { }) {
            awaitPage(scenario, EXECUTED_TITLE, 1);
            if (compatibilityDiagnostic) {
                diagnoseInspectedPost(scenario);
            } else {
                scenario.onActivity(activity -> {
                    assertTrue(webView(activity).getSettings().getJavaScriptEnabled());
                    assertTrue(webView(activity).getSettings().getDomStorageEnabled());
                    assertInspectionNotice(activity, View.GONE);
                    webView(activity).evaluateJavascript("sendFixture()", value -> { });
                });
                assertTrue("Inspected POST did not reach the adapter", postReceived.await(15, TimeUnit.SECONDS));
                assertEquals("Inspector must preserve the request body", POST_BODY, receivedBody.get());
            }
        }
    }

    @Test public void delayedSettingsUpdateOnlyTheCurrentDocumentPolicyWithoutNavigation() throws Exception {
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, true));
        try (var scenario = launchViewer()) {
            awaitPage(scenario, BLOCKED_TITLE, 1);
            final var original = new AtomicReference<WebView>();
            scenario.onActivity(a -> original.set(webView(a)));
            int count = pageRequests.get();
            for (boolean old : new boolean[]{false, true}) {
                for (boolean reject : new boolean[]{true, false}) {
                    crypto.crab.app.purl.ui.DelayedSettings.change(scenario, WebActivity.class, reject,
                            R.id.js_switch, R.id.safe_browsing_switch, R.id.tor_switch);
                    boolean enabled = reject ? old : !old;
                    assertEquals(enabled, SharedPreferencesUtils.isAppUseJavascript(context));
                    assertEquals(!enabled, SharedPreferencesUtils.isAppUseSafeBrowsing(context));
                    assertEquals(enabled, SharedPreferencesUtils.isAppUseTor(context));
                    scenario.onActivity(a -> {
                        org.junit.Assert.assertSame(original.get(), webView(a));
                        assertEquals("DIRECT", a.viewerRoute().name());
                        assertEquals(enabled, webView(a).getSettings().getJavaScriptEnabled());
                        assertEquals(!enabled, webView(a).getSettings().getSafeBrowsingEnabled());
                    });
                    assertEquals("Settings cannot replay the page", count, pageRequests.get());
                }
            }
        }
    }

    private static String diagnosticHtml() {
        return HTML.replace("var x=new XMLHttpRequest();", "var x=new XMLHttpRequest();" + XHR_OBSERVATION)
                .replace("x.open('POST','/body');", "x.open('POST','/body');d.stage='opened';")
                .replace("x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');",
                        "x.setRequestHeader('Content-Type','application/x-www-form-urlencoded');d.stage='header-set';")
                .replace("x.send('fixture=value');", "d.stage='sending';x.send('fixture=value');d.stage='sent';");
    }

    private void diagnoseInspectedPost(final ActivityScenario<WebActivity> scenario) throws Exception {
        final var invocation = new DiagnosticResult("invocation");
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(webView(activity).getSettings().getJavaScriptEnabled());
            assertTrue(webView(activity).getSettings().getDomStorageEnabled());
            assertInspectionNotice(activity, View.GONE);
            final var provider = WebView.getCurrentWebViewPackage();
            assertTrue("Diagnostic provider identity unavailable", provider != null);
            Log.i(DIAGNOSTIC_TAG, "provider=" + provider.packageName + "; version=" + provider.versionName
                    + "; versionCode=" + provider.versionCode);
            for (final var feature : new String[]{WebViewFeature.DOCUMENT_START_SCRIPT,
                    WebViewFeature.PROXY_OVERRIDE, WebViewFeature.START_SAFE_BROWSING,
                    WebViewFeature.SERVICE_WORKER_BASIC_USAGE}) {
                Log.i(DIAGNOSTIC_TAG, "feature=" + feature + "; supported="
                        + WebViewFeature.isFeatureSupported(feature));
            }
            webView(activity).evaluateJavascript(DIAGNOSTIC_SEND, invocation::accept);
        });
        // Exactly the original POST admission window. Later observations cannot turn failure into success.
        final boolean received = postReceived.await(15, TimeUnit.SECONDS);
        final var xhr = new DiagnosticResult("xhr-after-window");
        try {
            BoundedActivityAction.onActivity(scenario, activity ->
                    webView(activity).evaluateJavascript(DIAGNOSTIC_XHR, xhr::accept));
            xhr.arrived.await(2, TimeUnit.SECONDS);
        } catch (AssertionError observationFailure) {
            // Preserve the primary POST assertion; do not log an Activity/error message or external content.
            Log.i(DIAGNOSTIC_TAG, "xhr-after-window=ui-observation-unavailable");
        }
        Log.i(DIAGNOSTIC_TAG, "invocationCallback=" + (invocation.arrived.getCount() == 0)
                + "; xhrCallback=" + (xhr.arrived.getCount() == 0) + "; postWithinWindow=" + received);
        assertTrue("Inspected POST did not reach the adapter", received);
        assertEquals("Inspector must preserve the request body", POST_BODY, receivedBody.get());
        assertTrue("Diagnostic invocation callback absent/invalid", invocation.valid.get());
        assertTrue("Diagnostic XHR callback absent/invalid", xhr.valid.get());
    }

    private static final class DiagnosticResult {
        private final String phase;
        private final CountDownLatch arrived = new CountDownLatch(1);
        private final AtomicBoolean valid = new AtomicBoolean();

        private DiagnosticResult(final String phase) { this.phase = phase; }

        private void accept(final String value) {
            try {
                final var decoded = new JSONTokener(value).nextValue();
                final var raw = new JSONObject((String) decoded);
                final var safe = new JSONObject();
                for (final var key : new String[]{"bridge", "recordXhr", "nativeOpen", "nativeHeader",
                        "nativeSend", "url", "weakMap", "textEncoder", "textDecoder", "crypto", "random",
                        "padStart", "arrayFrom", "objectAssign", "invocation", "exceptionName", "stage"}) {
                    if (!raw.has(key)) continue;
                    final var item = raw.getString(key);
                    assertTrue("Unexpected diagnostic category", Arrays.asList("undefined", "object", "function",
                            "boolean", "number", "string", "symbol", "bigint", "returned", "threw", "Error",
                            "TypeError", "ReferenceError", "SyntaxError", "RangeError", "DOMException",
                            "SecurityError", "InvalidStateError", "NetworkError", "Other", "created", "opened",
                            "header-set", "sending", "sent", "not-created").contains(item));
                    safe.put(key, item);
                }
                for (final var key : new String[]{"appOpen", "appSend", "secureContext", "load", "error",
                        "abort", "timeout"}) {
                    if (raw.has(key)) {
                        assertTrue("Unexpected diagnostic boolean", raw.get(key) instanceof Boolean);
                        safe.put(key, raw.getBoolean(key));
                    }
                }
                for (final var key : new String[]{"readyState", "status", "stateChanges"}) {
                    if (raw.has(key)) {
                        assertTrue("Unexpected diagnostic integer", raw.get(key) instanceof Number);
                        final int item = raw.getInt(key);
                        assertTrue("Unexpected diagnostic range", item >= 0
                                && item <= ("readyState".equals(key) ? 4 : "status".equals(key) ? 599 : 1000));
                        safe.put(key, item);
                    }
                }
                assertTrue("Empty diagnostic receipt", safe.length() > 0);
                valid.set(true);
                Log.i(DIAGNOSTIC_TAG, phase + "=" + safe);
            } catch (Exception | AssertionError invalidReceipt) {
                Log.i(DIAGNOSTIC_TAG, phase + "=invalid-receipt");
            } finally {
                arrived.countDown();
            }
        }
    }

    private ActivityScenario<WebActivity> launchViewer() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, FIXTURE_URL);
        return ActivityScenario.launch(intent);
    }

    private static WebView webView(final WebActivity activity) {
        return activity.findViewById(R.id.activity_web_view);
    }

    private static void awaitRenderer(final ActivityScenario<WebActivity> scenario) {
        final var ready = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> ready.set(webView(activity) != null));
            if (ready.get()) return;
            SystemClock.sleep(50);
        }
        fail("Viewer renderer did not mount");
    }

    private static int awaitDirectControl(final ActivityScenario<WebActivity> scenario, final boolean canRetry) {
        final var controlId = new AtomicInteger();
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                if (canRetry && visibleAction(activity, R.id.tor_retry)) {
                    controlId.set(R.id.tor_retry);
                } else if (webView(activity) != null && visibleAction(activity, R.id.tor_load_page)) {
                    controlId.set(R.id.tor_load_page);
                }
            });
            if (controlId.get() != 0) return controlId.get();
            SystemClock.sleep(50);
        }
        throw new AssertionError(canRetry ? "Recreated Direct viewer did not offer Load or Retry"
                : "Direct Retry did not restore the Load control");
    }

    private static boolean visibleAction(final WebActivity activity, final int id) {
        final View view = activity.findViewById(id);
        return view != null && view.isShown() && view.isEnabled();
    }

    private static void activateVisibleControl(final ActivityScenario<WebActivity> scenario, final int id) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(visibleAction(activity, id));
            assertTrue(activity.findViewById(id).performClick());
        });
    }

    private static void assertInspectionNotice(final WebActivity activity, final int visibility) {
        final TextView notice = activity.findViewById(R.id.request_body_inspection_notice);
        assertEquals(visibility, notice.getVisibility());
        assertEquals(activity.getString(R.string.request_body_inspection_unavailable), notice.getText().toString());
    }

    private void awaitPage(final ActivityScenario<WebActivity> scenario,
                           final String expectedTitle, final int minimumRequests) {
        final var finished = new AtomicBoolean();
        final var title = new AtomicReference<String>();
        final var expectedDocumentTitle = new AtomicReference<String>();
        final var deadline = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final WebView view = webView(activity);
                title.set(view == null ? null : view.getTitle());
                final int requests = pageRequests.get();
                expectedDocumentTitle.set(expectedTitle + "-" + requests);
                finished.set(view != null && view.getVisibility() == View.VISIBLE && view.getProgress() == 100
                        && expectedDocumentTitle.get().equals(title.get()) && requests >= minimumRequests);
            });
            if (finished.get()) {
                return;
            }
            SystemClock.sleep(50);
        }
        assertEquals("Controlled page produced the wrong script-execution result", expectedDocumentTitle.get(), title.get());
        assertTrue("Controlled page did not finish through the HTTP adapter", finished.get());
    }
}
