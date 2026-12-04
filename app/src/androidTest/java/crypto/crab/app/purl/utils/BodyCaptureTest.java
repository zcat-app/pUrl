package crypto.crab.app.purl.utils;

import static crypto.crab.app.purl.utils.RedirectCookieFixture.A;
import static crypto.crab.app.purl.utils.RedirectCookieFixture.B;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;
import android.view.MotionEvent;
import android.view.InputDevice;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

/** Exact production capture/wire assertions over local TLS and synthetic SOCKS, not native Tor. */
@RunWith(AndroidJUnit4.class)
public class BodyCaptureTest {
    private static final String READY = "/p026/ready";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient oldClient;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
    }

    @After public void tearDown() throws Exception {
        if (clientField != null) clientField.set(null, oldClient);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void interleavedOpenAndConcurrentSameNormalizedUrlKeepEachMethodHeadersAndBody() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    final String sharedAbsolute = fixture.url(A, "/p026/./shared#second");
                    final String sharedExpected = fixture.url(A, "/p026/shared");
                    // All four native requests are opened before any is sent, including two
                    // equivalent URLs whose distinct bodies cannot be matched by URL/latest order.
                    evaluate(scenario, "(function(){var specs=["
                            + "['POST','/p026/a','alpha','alpha=žluťoučký'," + JSONObject.quote(fixture.url(A, "/p026/a")) + "],"
                            + "['PUT','/p026/b','beta','beta=second'," + JSONObject.quote(fixture.url(A, "/p026/b")) + "],"
                            + "['POST','/p026/shared#first','first','same=first'," + JSONObject.quote(sharedExpected) + "],"
                            + "['POST'," + JSONObject.quote(sharedAbsolute) + ",'second','same=second'," + JSONObject.quote(sharedExpected) + "]];"
                            + "var requests=specs.map(function(s){var x=new XMLHttpRequest();x.open(s[0],s[1]);return x;});"
                            + "var done=0;requests.forEach(function(x,i){var s=specs[i];"
                            + "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                            + "x.setRequestHeader('Content-Language','cs');x.setRequestHeader('X-P026-Request',s[2]);"
                            + "x.onload=function(){if(x.status!==200 || x.responseURL!==s[4]){document.title='parallel-invalid-'+i;return;}"
                            + "if(++done===requests.length)document.title='parallel-complete';};"
                            + "x.onerror=function(){document.title='parallel-error-'+i;};x.send(s[3]);});})()");
                    awaitTitle(scenario, "parallel-complete");
                    final var receipts = since(fixture, before);
                    assertEquals("Four sends must produce four receipts with no replay", 4, receipts.size());
                    final var byId = new HashMap<String, RedirectCookieFixture.Receipt>();
                    for (final var receipt : receipts) {
                        assertNull("Every opened XHR keeps a unique original header", byId.put(receipt.headers.get("x-p026-request"), receipt));
                        assertEquals(proxied, receipt.proxied);
                        assertEquals("cs", receipt.headers.get("content-language"));
                        assertNoInternalHeaders(receipt);
                    }
                    assertCaptured(byId.get("alpha"), "/p026/a", "POST", "alpha=žluťoučký");
                    assertCaptured(byId.get("beta"), "/p026/b", "PUT", "beta=second");
                    assertCaptured(byId.get("first"), "/p026/shared", "POST", "same=first");
                    assertCaptured(byId.get("second"), "/p026/shared", "POST", "same=second");
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void sequentialReuseAndBodylessRequestNeverReuseEarlierCaptureAndFrameRemainsIsolated() throws Exception {
        final boolean canCaptureFrameBody = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        try (final var fixture = fixture()) {
            fixture.page(A, "/p026/frame/page", html("frame-ready",
                    "<script>function frameSend(method,path,body){var x=new XMLHttpRequest();"
                    + "x.open(method,path);if(body!==null)x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                    + "x.onloadend=function(){window[path+'Outcome']=JSON.stringify([x.status,x.responseURL]);};"
                    + "x.send(body);}</script>"));
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    singleXhr(scenario, "POST", "/p026/reuse", "first=body", "first", true);
                    awaitTitle(scenario, "first|200");
                    singleXhr(scenario, "PUT", "/p026/reuse", "second=body", "second", true);
                    awaitTitle(scenario, "second|200");
                    singleXhr(scenario, "POST", "/p026/reuse", "", "empty-post", true);
                    awaitTitle(scenario, "empty-post|200");
                    singleXhr(scenario, "GET", "/p026/reuse", null, "bodyless", false);
                    awaitTitle(scenario, "bodyless|200");
                    final var receipts = since(fixture, before);
                    assertEquals(4, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/reuse", "POST", "first=body");
                    assertCaptured(receipts.get(1), "/p026/reuse", "PUT", "second=body");
                    assertCaptured(receipts.get(2), "/p026/reuse", "POST", "");
                    assertCaptured(receipts.get(3), "/p026/reuse", "GET", "");
                    assertEquals("first", receipts.get(0).headers.get("x-p026-request"));
                    assertEquals("second", receipts.get(1).headers.get("x-p026-request"));
                    assertEquals("empty-post", receipts.get(2).headers.get("x-p026-request"));
                    assertNull("Plain GET must not reuse the preceding captured headers", receipts.get(3).headers.get("x-p026-request"));
                    assertNull(receipts.get(3).headers.get("content-type"));
                    for (final var receipt : receipts) {
                        assertEquals(proxied, receipt.proxied);
                        assertNull("No internal marker reaches the wire", receipt.headers.get("content-language"));
                        assertNoInternalHeaders(receipt);
                    }
                    final int frameBefore = fixture.receipts().size();
                    evaluate(scenario, "var frame=document.createElement('iframe');frame.id='frame';"
                            + "frame.addEventListener('load',function(){frame.dataset.loaded='1';},{once:true});"
                            + "frame.src='/p026/frame/page';document.body.appendChild(frame);");
                    awaitTrue(scenario, "document.getElementById('frame').dataset.loaded==='1'");
                    assertEquals("frame-ready", evaluateString(scenario,
                            "document.getElementById('frame').contentDocument.title"));
                    assertEquals(fixture.url(A, "/p026/frame/page"),
                            evaluateString(scenario, "document.getElementById('frame').contentWindow.location.href"));
                    final String frame = "document.getElementById('frame').contentWindow";
                    evaluate(scenario, frame + ".frameSend('GET','read',null)");
                    awaitTrue(scenario, "typeof " + frame + ".readOutcome==='string'");
                    final var frameGet = new JSONArray(evaluateString(scenario, frame + ".readOutcome"));
                    assertEquals("Bodyless frame XHR works on either provider", 200, frameGet.getInt(0));
                    assertEquals(fixture.url(A, "/p026/frame/read"), frameGet.getString(1));

                    evaluate(scenario, frame + ".frameSend('POST','body','frame=žluťoučký')");
                    awaitTrue(scenario, "typeof " + frame + ".bodyOutcome==='string'");
                    final var framePost = new JSONArray(evaluateString(scenario, frame + ".bodyOutcome"));
                    assertEquals("Frame POST requires document-start capture", canCaptureFrameBody ? 200 : 502,
                            framePost.getInt(0));
                    assertEquals(fixture.url(A, "/p026/frame/body"), framePost.getString(1));
                    final var frameReceipts = since(fixture, frameBefore);
                    assertEquals("An uncaptured POST sends no bytes to the upstream fixture",
                            canCaptureFrameBody ? 3 : 2, frameReceipts.size());
                    assertCaptured(frameReceipts.get(0), "/p026/frame/page", "GET", "");
                    assertCaptured(frameReceipts.get(1), "/p026/frame/read", "GET", "");
                    if (canCaptureFrameBody)
                        assertCaptured(frameReceipts.get(2), "/p026/frame/body", "POST", "frame=žluťoučký");
                    for (final var receipt : frameReceipts) {
                        assertEquals(proxied, receipt.proxied);
                        assertNull(receipt.headers.get("content-language"));
                        assertNoInternalHeaders(receipt);
                    }
                    scenario.onActivity(activity -> assertEquals(fixture.url(A, READY), web(activity).getUrl()));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void crossOriginSimpleTextPostKeepsUrlWithoutAnInternalMarkerPreflight() throws Exception {
        try (final var fixture = fixture()) {
            final String target = fixture.url(B, "/p026/cross-text");
            final var origin = HttpUrl.get(fixture.url(A, READY));
            final String originHeader = origin.scheme() + "://" + origin.host() + ":" + origin.port();
            for (final boolean proxied : new boolean[]{false, true}) {
                fixture.reply(B, "/p026/cross-text", 200, "Content-Type: text/plain; charset=UTF-8\r\n"
                        + "Access-Control-Allow-Origin: " + originHeader + "\r\n", "cross-response");
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "(function(){var x=new XMLHttpRequest();x.open('POST'," + JSONObject.quote(target) + ");"
                            + "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');"
                            + "x.onload=function(){document.title='cross|'+x.status+'|'+x.responseURL+'|'+x.responseText;};"
                            + "x.onerror=function(){document.title='cross-error';};x.send('cross=žluťoučký café');})()");
                    awaitTitle(scenario, "cross|200|" + target + "|cross-response");
                    final var receipts = since(fixture, before);
                    assertEquals("Simple cross-origin POST must not gain an OPTIONS/preflight or replay", 1, receipts.size());
                    final var receipt = receipts.get(0);
                    assertEquals(B, receipt.host);
                    assertCaptured(receipt, "/p026/cross-text", "POST", "cross=žluťoučký café");
                    assertEquals(proxied, receipt.proxied);
                    assertNull("Capture identity must not leak as Content-Language", receipt.headers.get("content-language"));
                    assertNoInternalHeaders(receipt);
                    scenario.onActivity(activity -> assertEquals(fixture.url(A, READY), web(activity).getUrl()));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void fetchStringAndRequestTextBodiesRemainMatchedToTheirOriginalRequests() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    final String first = fixture.url(A, "/p026/fetch-string");
                    final String second = fixture.url(A, "/p026/fetch-request");
                    evaluate(scenario, "(function(){var request=new Request(" + JSONObject.quote(second) + ","
                            + "{method:'PUT',headers:{'Content-Type':'text/plain; charset=UTF-8','X-P026-Request':'request'},body:'request=žluťoučký'});"
                            + "Promise.all([fetch(" + JSONObject.quote(first) + ",{method:'POST',"
                            + "headers:{'Content-Type':'text/plain; charset=UTF-8','X-P026-Request':'string'},body:'string=café'}),fetch(request)])"
                            + ".then(function(results){document.title='fetch|'+results[0].status+'|'+results[0].url+'|'+results[1].status+'|'+results[1].url;})"
                            + ".catch(function(){document.title='fetch-error';});})()");
                    awaitTitle(scenario, "fetch|200|" + first + "|200|" + second);
                    final var receipts = since(fixture, before);
                    assertEquals("Each fetch is issued once", 2, receipts.size());
                    final var byId = new HashMap<String, RedirectCookieFixture.Receipt>();
                    for (final var receipt : receipts) {
                        assertNull(byId.put(receipt.headers.get("x-p026-request"), receipt));
                        assertEquals(proxied, receipt.proxied);
                        assertNull(receipt.headers.get("content-language"));
                        assertNoInternalHeaders(receipt);
                    }
                    assertCaptured(byId.get("string"), "/p026/fetch-string", "POST", "string=café");
                    assertCaptured(byId.get("request"), "/p026/fetch-request", "PUT", "request=žluťoučký");
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void nativeFormDataFiresOnceAndPreservesSuccessfulControlsSubmitterAndListenerEdits() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<iframe name='sink' id='sink'></iframe><form id='form' action='/unused' method='get' target='sink'>"
                            + "<input disabled name='disabled' value='drop'><input type='checkbox' name='unchecked' value='drop'>"
                            + "<input value='unnamed'><input name='a&amp;b' value='café'><input name='dup' value='one'><input name='dup' value='two'>"
                            + "<textarea name='notes'>line1\nline2</textarea><select name='many' multiple><option selected>A</option>"
                            + "<option selected>B</option><option selected disabled>drop</option></select>"
                            + "<button id='submitter' name='go' value='yes' formmethod='get' formaction='/unused-submitter' "
                            + "formenctype='text/plain'>Send</button></form>") + ";"
                            + "document.getElementById('form').addEventListener('submit',function(e){e.submitter.formMethod='post';"
                            + "e.submitter.formAction='/p026/form-result';e.submitter.formEnctype='application/x-www-form-urlencoded';});"
                            + "window.formClicks=0;window.formSubmits=0;document.getElementById('submitter').addEventListener('click',function(){++formClicks;});"
                            + "document.getElementById('form').addEventListener('submit',function(){++formSubmits;});"
                            + "window.formDataEvents=0;document.getElementById('form').addEventListener('formdata',function(e){"
                            + "++window.formDataEvents;e.formData.set('a&b','changed=café');e.formData.append('event',String(window.formDataEvents));});"
                            + "var b=document.getElementById('submitter');b.style.cssText='position:fixed;top:20px;left:20px;width:180px;height:48px;z-index:9999';");
                    tapElement(scenario, "submitter");
                    try {
                        awaitTrue(scenario, "document.getElementById('sink').contentDocument.body.textContent==='OK'");
                    } catch (AssertionError error) {
                        throw new AssertionError("Native form input/capture diagnostic: " + evaluate(scenario,
                                "JSON.stringify({clicks:formClicks,submits:formSubmits,events:formDataEvents,"
                                + "body:document.getElementById('sink').contentDocument.body.textContent})")
                                + "; receipts=" + since(fixture, before), error);
                    }
                    assertEquals("1", evaluate(scenario, "window.formClicks"));
                    assertEquals("1", evaluate(scenario, "window.formSubmits"));
                    final var receipts = since(fixture, before);
                    assertEquals(1, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/form-result", "POST",
                            "a%26b=changed%3Dcaf%C3%A9&dup=one&dup=two&notes=line1%0D%0Aline2&many=A&many=B&go=yes&event=1");
                    assertEquals("1", evaluate(scenario, "window.formDataEvents"));
                    assertEquals(proxied, receipts.get(0).proxied);
                    assertNoInternalHeaders(receipts.get(0));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void canceledFormDoesNotPoisonLaterSubmitOrDirectSubmitInsidePreventDefault() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<iframe name='sink' id='sink'></iframe><form id='form' action='/p026/cancel-form' method='post' target='sink'>"
                            + "<input id='value' name='value' value='canceled'><button id='submitter'>Send</button></form>") + ";"
                            + "window.formDataEvents=0;var f=document.getElementById('form');f.addEventListener('formdata',function(){++window.formDataEvents;});"
                            + "f.onsubmit=function(e){e.preventDefault();};f.requestSubmit();"
                            + "Promise.resolve().then(function(){document.title='canceled';});");
                    awaitTitle(scenario, "canceled");
                    assertEquals("0", evaluate(scenario, "window.formDataEvents"));
                    assertEquals(before, fixture.receipts().size());
                    evaluate(scenario, "var f=document.getElementById('form');f.onsubmit=null;"
                            + "document.getElementById('value').value='sent';f.submit();");
                    awaitReceipts(fixture, before, 1);
                    awaitTrue(scenario, "document.getElementById('sink').contentDocument.body.textContent==='OK'");
                    assertCaptured(since(fixture, before).get(0), "/p026/cancel-form", "POST", "value=sent");
                    evaluate(scenario, "var f=document.getElementById('form');f.onsubmit=function(e){e.preventDefault();"
                            + "document.getElementById('value').value='direct';this.submit();};f.requestSubmit();");
                    awaitReceipts(fixture, before, 2);
                    final var receipts = since(fixture, before);
                    assertEquals(2, receipts.size());
                    assertCaptured(receipts.get(1), "/p026/cancel-form", "POST", "value=direct");
                    // Native event totals for nested/canceled submissions are provider-specific.
                    // Exact wire count and both distinct bodies above establish capture fidelity.
                    for (final var receipt : receipts) {
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void effectiveRequestOverridesAndRelativeFetchPreserveExactUtf8IncludingBom() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    final String override = fixture.url(A, "/p026/nested/override");
                    final String relative = fixture.url(A, "/p026/relative?x=1");
                    evaluate(scenario, "var base=document.createElement('base');base.href='/p026/nested/';document.head.appendChild(base);"
                            + "var original=new Request('override',{method:'POST',headers:{'X-P026-Old':'old'},body:'old'});"
                            + "Promise.all([fetch(original,{method:'PUT',headers:[['Content-Type','text/plain; charset=ISO-8859-1'],['X-P026-Request','override']],"
                            + "body:'\\ufeffnew=é'}),fetch('../relative?x=1#fragment',{method:'POST',body:new URLSearchParams([['q','a b']])})])"
                            + ".then(function(r){document.title='overrides|'+r[0].status+'|'+r[0].url+'|'+r[1].status+'|'+r[1].url;})"
                            + ".catch(function(){document.title='overrides-error';});");
                    awaitTitle(scenario, "overrides|200|" + override + "|200|" + relative);
                    final var receipts = since(fixture, before);
                    assertEquals(2, receipts.size());
                    for (final var receipt : receipts) {
                        if (receipt.path.equals("/p026/nested/override")) {
                            assertCaptured(receipt, "/p026/nested/override", "PUT", "\ufeffnew=é");
                            assertEquals("override", receipt.headers.get("x-p026-request"));
                            assertNull(receipt.headers.get("x-p026-old"));
                        } else assertCaptured(receipt, "/p026/relative?x=1", "POST", "q=a+b");
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void unsupportedCaptureRejectsClearlyWithoutSendingEmptyOrReplayedBodies() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "(async function(){var failures=[];var x=new XMLHttpRequest();x.open('POST','/p026/binary-xhr');"
                            + "try{x.send(new Uint8Array([255]));failures.push('sent');}catch(e){failures.push(e.name);}"
                            + "try{await fetch('/p026/binary-fetch',{method:'POST',headers:{'Content-Type':'application/octet-stream'},body:new Uint8Array([255])});failures.push('sent');}catch(e){failures.push(e.name);}"
                            + "try{await fetch('/p026/invalid-utf8',{method:'POST',headers:{'Content-Type':'text/plain'},body:new Uint8Array([255])});failures.push('sent');}catch(e){failures.push(e.name);}"
                            + "var abort=new AbortController();abort.abort();try{await fetch('/p026/aborted',{method:'POST',body:'do-not-send',signal:abort.signal});failures.push('sent');}catch(e){failures.push(e.name);}"
                            + "var y=new XMLHttpRequest();y.open('POST','/p026/no-marker-room');y.setRequestHeader('Content-Language','a'.repeat(100));y.setRequestHeader('Accept-Language','b'.repeat(100));"
                            + "try{y.send('do-not-send');failures.push('sent');}catch(e){failures.push(e.name);}"
                            + "document.title=failures.join('|');})()");
                    awaitTitle(scenario, "TypeError|TypeError|TypeError|AbortError|TypeError");
                    scenario.onActivity(activity -> {
                        final android.view.View notice = activity.findViewById(R.id.request_body_failure_notice);
                        assertEquals(android.view.View.VISIBLE, notice.getVisibility());
                        assertEquals(activity.getString(R.string.web_request_body_unavailable),
                                ((android.widget.TextView) notice.findViewById(R.id.info_view)).getText().toString());
                    });
                    assertEquals("Rejected captures must not reach either transport", before, fixture.receipts().size());
scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED);
scenario.onActivity(activity -> assertEquals("Pausing retires the old capture notice",
        android.view.View.GONE, activity.findViewById(R.id.request_body_failure_notice).getVisibility()));
scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
scenario.onActivity(activity -> {
    assertTrue(web(activity).getSettings().getJavaScriptEnabled());
    assertEquals("Resuming must not restore a retired notice", android.view.View.GONE,
            activity.findViewById(R.id.request_body_failure_notice).getVisibility());
});
assertEquals("Pause/resume must not replay a rejected body", before, fixture.receipts().size());
evaluate(scenario, "var again=new XMLHttpRequest();again.open('POST','/p026/unsupported-after-resume');"
        + "try{again.send(new Uint8Array([255]));document.title='unexpected-dispatch';}"
        + "catch(e){document.title='resumed-capture|'+e.name;}");
awaitTitle(scenario, "resumed-capture|TypeError");
scenario.onActivity(activity -> {
    final android.view.View notice = activity.findViewById(R.id.request_body_failure_notice);
    assertEquals("A new workload failure can show fresh feedback", android.view.View.VISIBLE, notice.getVisibility());
    assertEquals(activity.getString(R.string.web_request_body_unavailable),
            ((android.widget.TextView) notice.findViewById(R.id.info_view)).getText().toString());
});
assertEquals("The new rejected body must not reach transport", before, fixture.receipts().size());

                    singleXhr(scenario, "POST", "/p026/after-errors", "valid=body", "after-errors", true);
                    awaitTitle(scenario, "after-errors|200");
                    final var receipts = since(fixture, before);
                    assertEquals(1, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/after-errors", "POST", "valid=body");
                    assertEquals(proxied, receipts.get(0).proxied);
                    assertNoInternalHeaders(receipts.get(0));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void languageFallbackPreservesBothAuthoredValuesWithoutANewCorsPreflight() throws Exception {
        try (final var fixture = fixture()) {
            final String target = fixture.url(B, "/p026/language-fallback");
            final var origin = HttpUrl.get(fixture.url(A, READY));
            final String originHeader = origin.scheme() + "://" + origin.host() + ":" + origin.port();
            fixture.reply(B, "/p026/language-fallback", 200, "Access-Control-Allow-Origin: " + originHeader + "\r\n", "OK");
            final String language = "a".repeat(100);
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "var x=new XMLHttpRequest();x.open('POST'," + JSONObject.quote(target) + ");"
                            + "x.setRequestHeader('Content-Type','text/plain');x.setRequestHeader('Content-Language','a'.repeat(100));"
                            + "x.setRequestHeader('Accept-Language','en, cs;q=0.5');x.onload=function(){document.title='fallback|'+x.status+'|'+x.responseURL;};"
                            + "x.onerror=function(){document.title='fallback-error';};x.send('fallback=text');");
                    awaitTitle(scenario, "fallback|200|" + target);
                    final var receipts = since(fixture, before);
                    assertEquals(1, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/language-fallback", "POST", "fallback=text");
                    assertEquals(language, receipts.get(0).headers.get("content-language"));
                    assertEquals("en, cs;q=0.5", receipts.get(0).headers.get("accept-language"));
                    assertEquals(proxied, receipts.get(0).proxied);
                    assertNoInternalHeaders(receipts.get(0));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void existingCorsPreflightIsBodylessAndRetainsItsOriginalRequestedHeaderNames() throws Exception {
        try (final var fixture = fixture()) {
            final var origin = HttpUrl.get(fixture.url(A, READY));
            final String originHeader = origin.scheme() + "://" + origin.host() + ":" + origin.port();
            for (final boolean proxied : new boolean[]{false, true}) {
                final String path = "/p026/preflight-" + (proxied ? "proxy" : "direct");
                final String target = fixture.url(B, path);
                fixture.reply(B, path, 200, "Access-Control-Allow-Origin: " + originHeader
                        + "\r\nAccess-Control-Allow-Methods: POST, OPTIONS\r\nAccess-Control-Allow-Headers: X-P026-Request\r\n", "OK");
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "var x=new XMLHttpRequest();x.open('POST'," + JSONObject.quote(target) + ");"
                            + "x.setRequestHeader('Content-Type','text/plain');x.setRequestHeader('X-P026-Request','preflight');"
                            + "x.onload=function(){document.title='preflight|'+x.status;};x.onerror=function(){document.title='preflight-error';};x.send('preflight=body');");
                    awaitTitle(scenario, "preflight|200");
                    final var receipts = since(fixture, before);
                    assertEquals(2, receipts.size());
                    assertCaptured(receipts.get(0), path, "OPTIONS", "");
                    assertEquals("POST", receipts.get(0).headers.get("access-control-request-method"));
                    assertEquals("x-p026-request", receipts.get(0).headers.get("access-control-request-headers"));
                    assertCaptured(receipts.get(1), path, "POST", "preflight=body");
                    for (final var receipt : receipts) {
                        assertEquals(proxied, receipt.proxied);
                        assertNull(receipt.headers.get("content-language"));
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void xhrUnicodeWithLegacyCharsetLabelStillTransmitsNativeUtf8Bytes() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "var x=new XMLHttpRequest();x.open('POST','/p026/legacy-label');"
                            + "x.setRequestHeader('Content-Type','text/plain; charset=ISO-8859-1');"
                            + "x.onload=function(){document.title='legacy|'+x.status;};x.send('café=žluťoučký'+String.fromCharCode(0xd800,0xfeff));");
                    awaitTitle(scenario, "legacy|200");
                    final var receipts = since(fixture, before);
                    assertEquals(1, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/legacy-label", "POST", "café=žluťoučký\uFFFD\uFEFF");
                    assertEquals(proxied, receipts.get(0).proxied);
                    assertNoInternalHeaders(receipts.get(0));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void legacyFormEncodingFailsBeforeWireAndDoesNotPoisonLaterUtf8Submission() throws Exception {
        try (final var fixture = fixture()) {
            fixture.page(A, "/p026/form-sink", html("sink-ready", "Ready"));
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<iframe id='sink' name='sink' src='/p026/form-sink'></iframe>"
                                    + "<form id='form' method='post' action='/p026/encoding-form' target='sink' accept-charset='ISO-8859-1'>"
                                    + "<input name='value' value='café'></form>") + ";");
                    awaitTrue(scenario, "document.getElementById('sink').contentDocument.title==='sink-ready'");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "document.getElementById('sink').onload=function(){document.title='legacy-form-blocked';};"
                            + "document.getElementById('form').submit();");
                    awaitTitle(scenario, "legacy-form-blocked");
                    assertEquals("Legacy form bytes must not silently become UTF8", before, fixture.receipts().size());
                    evaluate(scenario, "document.getElementById('sink').onload=function(){document.title='utf8-form-done';};"
                            + "var f=document.getElementById('form');f.acceptCharset='UTF-8';f.submit();");
                    awaitTitle(scenario, "utf8-form-done");
                    final var receipts = since(fixture, before);
                    assertEquals(1, receipts.size());
                    assertCaptured(receipts.get(0), "/p026/encoding-form", "POST", "value=caf%C3%A9");
                    assertEquals(proxied, receipts.get(0).proxied);
                    assertNoInternalHeaders(receipts.get(0));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void ordinaryTopLevelPostKeepsDisplayedAddressAndExplicitReloadUsesGetWithoutBodyReplay() throws Exception {
        try (final var fixture = fixture()) {
            fixture.page(A, "/p026/top-form", html("top-form-done", "Accepted"));
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<form id='form' method='post' action='/p026/top-form'><input name='value' value='once'></form>")
                            + ";document.getElementById('form').submit();");
                    awaitTitle(scenario, "top-form-done");
                    awaitReceipts(fixture, before, 1);
                    assertCaptured(since(fixture, before).get(0), "/p026/top-form", "POST", "value=once");
                    scenario.onActivity(activity -> {
                        assertEquals(fixture.url(A, "/p026/top-form"), web(activity).getUrl());
                        assertEquals(fixture.url(A, "/p026/top-form"),
                                ((android.widget.TextView) activity.findViewById(R.id.web_url)).getText().toString());
                        activity.findViewById(R.id.action_reload).performClick();
                    });
                    awaitReceipts(fixture, before, 2);
                    awaitTitle(scenario, "top-form-done");
                    final var receipts = since(fixture, before);
                    assertEquals(2, receipts.size());
                    assertCaptured(receipts.get(1), "/p026/top-form", "GET", "");
                    for (final var receipt : receipts) {
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    /** A real input event leaves the JS stack empty between native event listeners. */
    private static void tapElement(final ActivityScenario<WebActivity> scenario, final String id) throws Exception {
        final var painted = new CountDownLatch(1);
        scenario.onActivity(activity -> web(activity).postVisualStateCallback(26, new WebView.VisualStateCallback() {
            @Override public void onComplete(final long requestId) { painted.countDown(); }
        }));
        assertTrue("Updated form layout did not reach the compositor", painted.await(5, TimeUnit.SECONDS));
        final var center = new org.json.JSONArray(evaluate(scenario,
                "(function(){var r=document.getElementById(" + JSONObject.quote(id)
                        + ").getBoundingClientRect();return [r.left+r.width/2,r.top+r.height/2];})()"));
        final double x = center.getDouble(0), y = center.getDouble(1);
        final var point = new float[2];
        scenario.onActivity(activity -> {
            final var view = web(activity);
            final var origin = new int[2];
            view.getLocationOnScreen(origin);
            point[0] = origin[0] + (float) x * view.getScale();
            point[1] = origin[1] + (float) y * view.getScale();
        });
        final long now = SystemClock.uptimeMillis();
        final var down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, point[0], point[1], 0);
        var up = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, point[0], point[1], 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try {
            InstrumentationRegistry.getInstrumentation().sendPointerSync(down);
            SystemClock.sleep(60);
            up.recycle();
            up = MotionEvent.obtain(now, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point[0], point[1], 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            InstrumentationRegistry.getInstrumentation().sendPointerSync(up);
        } finally { down.recycle(); up.recycle(); }
    }

    private static void awaitReceipts(final RedirectCookieFixture fixture, final int before, final int expected) {
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (fixture.receipts().size() < before + expected && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
        assertEquals(before + expected, fixture.receipts().size());
    }

    private static RedirectCookieFixture fixture() throws Exception {
        final var fixture = new RedirectCookieFixture();
        fixture.page(A, READY, html("capture-ready", "Capture fixture"));
        return fixture;
    }
    private static String html(final String title, final String body) {
        return "<!doctype html><html><head><title>" + title + "</title><link rel='icon' href='data:,'></head><body>" + body + "</body></html>";
    }
    private void select(final RedirectCookieFixture fixture, final boolean proxied) throws Exception {
        clientField.set(null, oldClient);
        clientField.set(null, fixture.client(proxied));
    }
    private ActivityScenario<WebActivity> launch(final RedirectCookieFixture fixture) {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, READY));
        return ActivityScenario.launch(intent);
    }
    private static List<RedirectCookieFixture.Receipt> since(final RedirectCookieFixture fixture, final int before) {
        final var all = fixture.receipts();
        return new ArrayList<>(all.subList(before, all.size()));
    }
    private static void assertCaptured(final RedirectCookieFixture.Receipt receipt, final String path,
                                       final String method, final String body) {
        assertNotNull("Missing request receipt", receipt);
        assertEquals(path, receipt.path);
        assertEquals(method, receipt.method);
        assertEquals(body, receipt.body);
    }
    private static void assertNoInternalHeaders(final RedirectCookieFixture.Receipt receipt) {
        for (final var name : new String[]{"content-language", "accept-language"}) {
            assertFalse("Capture token leaked in language header", receipt.headers.getOrDefault(name, "").contains("x-purl-"));
        }
        for (final var header : receipt.headers.keySet()) {
            assertFalse("Internal capture header reached the wire", header.startsWith("x-purl-"));
        }
    }
    private static void singleXhr(final ActivityScenario<WebActivity> scenario, final String method,
                                  final String path, final String body, final String label, final boolean headers) throws Exception {
        evaluate(scenario, "(function(){var x=new XMLHttpRequest();x.open('" + method + "','" + path + "');"
                + (headers ? "x.setRequestHeader('Content-Type','text/plain; charset=UTF-8');x.setRequestHeader('X-P026-Request','" + label + "');" : "")
                + "x.onload=function(){document.title='" + label + "|'+x.status;};"
                + "x.onerror=function(){document.title='sequential-error';};x.send(" + (body == null ? "" : JSONObject.quote(body)) + ");})()");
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
        scenario.onActivity(activity -> web(activity).evaluateJavascript(script, value -> { result.set(value); done.countDown(); }));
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
            scenario.onActivity(activity -> {
                final var page = web(activity);
                actual.set(page == null ? null : page.getTitle());
            });
            if (expected.equals(actual.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(expected, actual.get());
    }
    // This intentionally never calls evaluateJavascript or temporarily enables scripts.
    @Test public void scriptsOffNativeFormShowsLocalizedFailureWithoutSendingAnEmptyPost() throws Exception {
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        // Connect accessibility before launch so WebView exposes its native document text tree.
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        assertNotNull(automation);
        try (final var fixture = fixture()) {
            fixture.page(A, READY, "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                    + "<title>js-off-form-ready</title><link rel='icon' href='data:,'></head><body style='margin:0'>"
                    + "<form method='post' action='/p026/js-off-form'><input type='hidden' name='value' value='must-not-be-lost'>"
                    + "<button type='submit' style='width:100%;height:320px'>Send native form</button></form>"
                    + "<script>document.title='unexpected-script-execution';</script></body></html>");
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                final int before = fixture.receipts().size();
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "js-off-form-ready");
                    final var initial = since(fixture, before);
                    assertEquals("Initial GET must work with scripts disabled", 1, initial.size());
                    assertCaptured(initial.get(0), READY, "GET", "");
                    assertEquals(proxied, initial.get(0).proxied);
                    final var expected = new AtomicReference<String>();
                    scenario.onActivity(activity -> {
                        assertFalse(web(activity).getSettings().getJavaScriptEnabled());
                        expected.set(activity.getString(R.string.web_request_body_unavailable));
                        assertEquals(android.view.View.GONE,
                                activity.findViewById(R.id.request_body_failure_notice).getVisibility());
                    });

                    tapNativeWebViewCenter(scenario);
                    try {
                        awaitLocalizedWebBody(expected.get());
                    } catch (AssertionError missing) {
                        // Synthetic fixture state only; distinguishes a missed tap, a sent POST and a render gap.
                        final var state = new StringBuilder("proxied=" + proxied);
                        scenario.onActivity(activity -> state.append(" url=").append(web(activity).getUrl())
                                .append(" title=").append(web(activity).getTitle())
                                .append(" progress=").append(web(activity).getProgress())
                                .append(" notice=").append(activity.findViewById(R.id.request_body_failure_notice).getVisibility()));
                        for (final var receipt : since(fixture, before)) state.append(" receipt=").append(receipt.method).append(' ').append(receipt.path);
                        throw new AssertionError(missing.getMessage() + "; " + state, missing);
                    }
                    scenario.onActivity(activity -> {
                        assertFalse("Failure must not enable JavaScript", web(activity).getSettings().getJavaScriptEnabled());
                        assertEquals(fixture.url(A, "/p026/js-off-form"), web(activity).getUrl());
                        final android.view.View notice = activity.findViewById(R.id.request_body_failure_notice);
                        assertEquals(android.view.View.VISIBLE, notice.getVisibility());
                        final var message = (android.widget.TextView) notice.findViewById(R.id.info_view);
                        assertEquals(expected.get(), message.getText().toString());
                        assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE, message.getAccessibilityLiveRegion());
                    });
                    final var receipts = since(fixture, before);
                    // The generated error document may request its own favicon. Admit only
                    // that exact bodyless resource; every other extra receipt is a failure.
                    assertTrue("Initial GET receipt disappeared: " + receipts, !receipts.isEmpty());
                    assertCaptured(receipts.get(0), READY, "GET", "");
                    for (int index = 0; index < receipts.size(); index++) {
                        final var receipt = receipts.get(index);
                        assertEquals("Wrong selected transport: " + receipts, proxied, receipt.proxied);
                        assertEquals(A, receipt.host);
                        if (index > 0) assertCaptured(receipt, "/favicon.ico", "GET", "");
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    /** Fixture button covers the viewport, so native bounds suffice without executing JS. */
    private static void tapNativeWebViewCenter(final ActivityScenario<WebActivity> scenario) throws Exception {
        final var bounds = new android.graphics.Rect();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            scenario.onActivity(activity -> {
                final var view = web(activity);
                final var origin = new int[2];
                if (view.getWidth() > 0 && view.getHeight() > 0) {
                    view.requestRectangleOnScreen(new android.graphics.Rect(0, 0, view.getWidth(),
                            Math.min(view.getHeight(), 320)), true);
                }
                if (view.getProgress() == 100 && view.getLocalVisibleRect(bounds)) {
                    view.getLocationOnScreen(origin);
                    bounds.offset(origin[0], origin[1]);
                } else bounds.setEmpty();
            });
            if (!bounds.isEmpty()) break;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertFalse("Loaded WebView must be visible for native input", bounds.isEmpty());
        final var painted = new CountDownLatch(1);
        scenario.onActivity(activity -> web(activity).postVisualStateCallback(26, new WebView.VisualStateCallback() {
            @Override public void onComplete(final long requestId) { painted.countDown(); }
        }));
        assertTrue("Native form was not ready for input", painted.await(5, TimeUnit.SECONDS));
        final long now = SystemClock.uptimeMillis();
        final var down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN,
                bounds.exactCenterX(), bounds.exactCenterY(), 0);
        var up = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_UP,
                bounds.exactCenterX(), bounds.exactCenterY(), 0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try {
            InstrumentationRegistry.getInstrumentation().sendPointerSync(down);
            SystemClock.sleep(60);
            up.recycle();
            up = android.view.MotionEvent.obtain(now, SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_UP,
                    bounds.exactCenterX(), bounds.exactCenterY(), 0);
            up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            InstrumentationRegistry.getInstrumentation().sendPointerSync(up);
        } finally { down.recycle(); up.recycle(); }
    }

    private static void awaitLocalizedWebBody(final String expected) {
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            final var root = automation.getRootInActiveWindow();
            if (root != null) {
                try { if (hasTextInsideWebView(root, expected, false)) return; }
                finally { root.recycle(); }
            }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Localized failure text was not exposed inside the actual script-disabled WebView document");
    }

    /** The native notice has the same text; only a WebView descendant proves the response body. */
    private static boolean hasTextInsideWebView(final android.view.accessibility.AccessibilityNodeInfo node,
                                               final String expected, final boolean parentIsWebView) {
        final boolean insideWebView = parentIsWebView || android.text.TextUtils.equals("android.webkit.WebView", node.getClassName());
        if (insideWebView && node.getText() != null && expected.equals(node.getText().toString().trim())) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            final var child = node.getChild(i);
            if (child == null) continue;
            try { if (hasTextInsideWebView(child, expected, insideWebView)) return true; }
            finally { child.recycle(); }
        }
        return false;
    }
    @Test public void fetchUtf8TextWithCustomMimeTypesPreservesTheActualBytesAndType() throws Exception {
        final String[] types = {"application/graphql", "application/octet-stream", "multipart/form-data; boundary=p026-boundary"};
        final String[] bodies = {"query { item(name: \"café\") { id } }", "raw=žluťoučký café",
                "--p026-boundary\r\nContent-Disposition: form-data; name=\"value\"\r\n\r\ncafé\r\n--p026-boundary--\r\n"};
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "var types=" + new org.json.JSONArray(java.util.Arrays.asList(types))
                            + ";var bodies=" + new org.json.JSONArray(java.util.Arrays.asList(bodies)) + ";"
                            + "Promise.all(types.map(function(type,i){var url='/p026/custom-mime/'+i;"
                            + "var options={method:'POST',headers:{'Content-Type':type},body:bodies[i]};"
                            + "return i===2?fetch(new Request(url,options)):fetch(url,options);}))"
                            + ".then(function(r){document.title='mime|'+r.map(function(x){return x.status;}).join('|');})"
                            + ".catch(function(e){document.title='mime-error|'+e.name;});");
                    awaitTitle(scenario, "mime|200|200|200");
                    final var receipts = since(fixture, before);
                    assertEquals(3, receipts.size());
                    final var byPath = new HashMap<String, RedirectCookieFixture.Receipt>();
                    for (final var receipt : receipts) {
                        assertNull(byPath.put(receipt.path, receipt));
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                    for (int i = 0; i < types.length; i++) {
                        final var receipt = byPath.get("/p026/custom-mime/" + i);
                        assertCaptured(receipt, "/p026/custom-mime/" + i, "POST", bodies[i]);
                        assertEquals(types[i], receipt.headers.get("content-type"));
                    }
                    scenario.onActivity(activity -> assertEquals(android.view.View.GONE,
                            activity.findViewById(R.id.request_body_failure_notice).getVisibility()));
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void observingFormDataInSubmitListenerDoesNotDispatchCanceledDataOrPoisonLaterSubmission() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                for (final boolean nativeInput : new boolean[]{false, true}) {
                    select(fixture, proxied);
                    try (final var scenario = launch(fixture)) {
                        awaitTitle(scenario, "capture-ready");
                        final int before = fixture.receipts().size();
                        evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                                "<form id='observed' method='post' action='/p026/observed-form' target='observedSink'>"
                                        + "<input type='hidden' id='observedValue' name='value' value='canceled-before'>"
                                        + "<button id='observedSubmit' style='display:block;width:100%;height:180px'>Submit</button></form>"
                                        + "<iframe id='observedSink' name='observedSink'></iframe>") + ";"
                                + "window.cancelObserved=true;window.inObservedSubmit=false;window.observedValues=[];"
                                + "window.observationEvents=0;window.submissionEvents=0;window.observedSubmitCount=0;window.observedClickCount=0;"
                                + "document.getElementById('observedSubmit').onclick=function(){++observedClickCount;};"
                                + "var f=document.getElementById('observed');f.addEventListener('formdata',function(e){"
                                + "if(inObservedSubmit)++observationEvents;else ++submissionEvents;"
                                + "e.formData.append('event-kind',inObservedSubmit?'observation':'submission');});"
                                + "f.onsubmit=function(e){++observedSubmitCount;inObservedSubmit=true;"
                                + "var snapshot=new FormData(this);observedValues.push(snapshot.get('value')+'|'+snapshot.get('event-kind'));"
                                + "inObservedSubmit=false;document.getElementById('observedValue').value=cancelObserved?'canceled-after':'wire=café';"
                                + "if(cancelObserved){e.preventDefault();document.title='observed-canceled';}};");
                        if (nativeInput) tapElement(scenario, "observedSubmit");
                        else evaluate(scenario, "document.getElementById('observed').requestSubmit(document.getElementById('observedSubmit'));");
                        awaitTitle(scenario, "observed-canceled");
                        assertEquals("Page-created FormData still fires its own event", "1", evaluate(scenario, "observationEvents"));
                        assertEquals("Canceled submission must not construct native submitted data", "0", evaluate(scenario, "submissionEvents"));
                        assertEquals(before, fixture.receipts().size());
                        evaluate(scenario, "cancelObserved=false;document.getElementById('observedValue').value='sent-before';");
                        if (nativeInput) tapElement(scenario, "observedSubmit");
                        else evaluate(scenario, "document.getElementById('observed').requestSubmit(document.getElementById('observedSubmit'));");
                        awaitReceipts(fixture, before, 1);
                        awaitTrue(scenario, "document.getElementById('observedSink').contentDocument.body.textContent==='OK'");
                        final var receipts = since(fixture, before);
                        assertEquals("Only the successful later submission reaches transport", 1, receipts.size());
                        assertCaptured(receipts.get(0), "/p026/observed-form", "POST", "value=wire%3Dcaf%C3%A9&event-kind=submission");
                        assertEquals(proxied, receipts.get(0).proxied);
                        assertNoInternalHeaders(receipts.get(0));
                        assertEquals("2", evaluate(scenario, "observationEvents"));
                        assertEquals("2", evaluate(scenario, "observedSubmitCount"));
                        assertEquals(nativeInput ? "2" : "0", evaluate(scenario, "observedClickCount"));
                        assertEquals("canceled-before|observation,sent-before|observation",
                                evaluateString(scenario, "observedValues.join(',')"));
                        // The submitted event's own mutation must survive; no global native-event total is assumed.
                        awaitTrue(scenario, "submissionEvents>=1");
                    }
                    fixture.assertHealthy();
                }
            }
        }
    }

    /** The browser sends the entry list as it stands when formdata dispatch ends, not later edits. */
    @Test public void formBodyIsTheEntryListFinalizedWhenFormDataDispatchEnds() throws Exception {
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<iframe name='snapSink' id='snapSink'></iframe><form id='snapForm' method='post' target='snapSink'>"
                            + "<input id='snapValue' name='q'><button id='snapButton'>Send</button></form>") + ";"
                            + "window.snap={mode:''};var f=document.getElementById('snapForm');"
                            + "f.addEventListener('formdata',function(e){var d=e.formData;"
                            + "if(snap.mode==='sync')d.set('q','sync-edit');"
                            + "if(snap.mode==='microtask')queueMicrotask(function(){d.set('q','microtask-edit');});"
                            + "if(snap.mode==='timer')setTimeout(function(){d.set('q','timer-edit');});"
                            + "if(snap.mode==='stop'){d.set('q','stop-edit');e.stopPropagation();}"
                            + "if(snap.mode==='immediate'){d.set('q','immediate-edit');e.stopImmediatePropagation();}"
                            + "if(snap.mode==='ancestor')d.set('q','temporary');"
                            + "if(snap.mode==='dynamic')window.addEventListener('formdata',function(w){w.formData.set('q','dynamic-edit');},{once:true});"
                            + "if(snap.mode==='foreign'){var fr=document.createElement('iframe');document.body.appendChild(fr);"
                            + "fr.contentWindow.FormData.prototype.set.call(d,'q','foreign-edit');}});"
                            + "document.body.addEventListener('formdata',function(e){if(snap.mode==='ancestor'){"
                            + "e.formData.set('q','ancestor-edit');e.stopPropagation();}});"
                            + "var b=document.getElementById('snapButton');b.style.cssText='position:fixed;top:20px;left:20px;width:180px;height:48px;z-index:9999';");
                    // {mode, trigger, expected body}. Script-initiated click()/requestSubmit() run queued
                    // microtasks only after submission; a user tap runs them between listeners.
                    final String[][] cases = {
                            {"sync", "tap", "q=sync-edit"},
                            {"timer", "tap", "q=original"},
                            {"microtask", "tap", "q=microtask-edit"},
                            {"microtask", "click", "q=original"},
                            {"microtask", "requestSubmit", "q=original"},
                            {"stop", "click", "q=stop-edit"},
                            {"immediate", "tap", "q=immediate-edit"},
                            // An ancestor edits then stops propagation; a window listener is added during dispatch.
                            {"ancestor", "tap", "q=ancestor-edit"},
                            {"ancestor", "click", "q=ancestor-edit"},
                            {"ancestor", "requestSubmit", "q=ancestor-edit"},
                            {"dynamic", "tap", "q=dynamic-edit"},
                            {"dynamic", "click", "q=dynamic-edit"},
                            {"dynamic", "requestSubmit", "q=dynamic-edit"},
                            // After a script click() the page edits a field and observes the form
                            // (new FormData), synchronously or in a microtask: not the submitted body.
                            {"", "clickObserve", "q=original"},
                            {"", "clickObserveMicrotask", "q=original"},
                    };
                    for (int i = 0; i < cases.length; i++) {
                        final String path = "/p026/snapshot/" + i;
                        evaluate(scenario, "snap.mode=" + JSONObject.quote(cases[i][0]) + ";var f=document.getElementById('snapForm');"
                                + "f.action=" + JSONObject.quote(path) + ";document.getElementById('snapValue').value='original';"
                                + ("click".equals(cases[i][1]) ? "document.getElementById('snapButton').click();"
                                : "requestSubmit".equals(cases[i][1]) ? "f.requestSubmit();"
                                : "clickObserve".equals(cases[i][1]) ? "document.getElementById('snapButton').click();"
                                        + "document.getElementById('snapValue').value='observed';new FormData(f);"
                                : "clickObserveMicrotask".equals(cases[i][1]) ? "document.getElementById('snapButton').click();"
                                        + "queueMicrotask(function(){document.getElementById('snapValue').value='observed';new FormData(f);});"
                                : ""));
                        if ("tap".equals(cases[i][1])) tapElement(scenario, "snapButton");
                        awaitReceipts(fixture, before, i + 1);
                        awaitTrue(scenario, "document.getElementById('snapSink').contentWindow.location.pathname===" + JSONObject.quote(path)
                                + "&&document.getElementById('snapSink').contentDocument.body.textContent==='OK'");
                        final var receipt = since(fixture, before).get(i);
                        assertCaptured(receipt, path, "POST", cases[i][2]);
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                    // A mutator borrowed from another frame bypasses observation: fail rather than guess.
                    final int sent = fixture.receipts().size();
                    evaluate(scenario, "snap.mode='foreign';var f=document.getElementById('snapForm');f.action='/p026/snapshot/foreign';"
                            + "document.getElementById('snapValue').value='original';f.requestSubmit();");
                    SystemClock.sleep(1500); // bounded observation: no substitute body may reach the wire
                    assertEquals("An unfinalized form capture must not be sent", sent, fixture.receipts().size());
                    // The failure is per submission; a later ordinary submission still works.
                    evaluate(scenario, "snap.mode='';var f=document.getElementById('snapForm');f.action='/p026/snapshot/after';"
                            + "document.getElementById('snapValue').value='after';f.requestSubmit();");
                    awaitReceipts(fixture, sent, 1);
                    assertCaptured(since(fixture, sent).get(0), "/p026/snapshot/after", "POST", "q=after");
                }
                fixture.assertHealthy();
            }
        }
    }

    /** HTML form submission uses UTF-8 for UTF-16 documents without accept-charset. */
    @Test public void utf16DocumentFormsSubmitUtf8BodiesWithoutAcceptCharset() throws Exception {
        final String[] charsets = {"UTF-16LE", "UTF-16BE"};
        try (final var fixture = fixture()) {
            for (int c = 0; c < charsets.length; c++) {
                final String page = "/p026/utf16/" + c;
                final String document = "<!doctype html><html><head><title>utf16-ready-" + c + "</title>"
                        + "<link rel='icon' href='data:,'></head><body><iframe name='utfSink' id='utfSink'></iframe>"
                        + "<form id='utfForm' method='post' action='/p026/utf16-post/" + c + "' target='utfSink'>"
                        + "<input name='q' value='café ž'><button>Send</button></form></body></html>";
                fixture.replyBytes(A, page, 200, "Content-Type: text/html; charset=" + charsets[c] + "\r\n",
                        document.getBytes(java.nio.charset.Charset.forName(charsets[c])), false);
            }
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                for (int c = 0; c < charsets.length; c++) {
                    final int before = fixture.receipts().size();
                    final var intent = new Intent(context, WebActivity.class)
                            .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(A, "/p026/utf16/" + c));
                    try (final var scenario = ActivityScenario.<WebActivity>launch(intent)) {
                        awaitTitle(scenario, "utf16-ready-" + c);
                        assertEquals(JSONObject.quote(charsets[c]), evaluate(scenario, "document.characterSet"));
                        evaluate(scenario, "document.getElementById('utfForm').requestSubmit();");
                        awaitReceipts(fixture, before, 2);
                        awaitTrue(scenario, "document.getElementById('utfSink').contentDocument.body.textContent==='OK'");
                        final var receipt = since(fixture, before).get(1);
                        assertCaptured(receipt, "/p026/utf16-post/" + c, "POST", "q=caf%C3%A9+%C5%BE");
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void asciiLegacyFormsAndUtf8SelectedFromCharsetListsPreserveSuccessfulBodies() throws Exception {
        // ISO-2022-JP encodes ESC/SO/SI as errors, sent as U+FFFD character references (P-027);
        // other legacy encoders keep ASCII control characters byte-identical.
        final String[] labels = {"ISO-8859-1", "windows-1252", "UTF-8 ISO-8859-1", "UTF-8,ISO-8859-1", "not-a-charset UTF-8",
                "ISO-2022-JP", "ISO-2022-JP", "Shift_JIS"};
        final String[] values = {"plain + & =", "plain + & =", "café", "café", "café",
                "\u001Ba\u000Eb\u000F", "plain", "\u001Bx\u000E"};
        final String[] expected = {"q=plain+%2B+%26+%3D", "q=plain+%2B+%26+%3D", "q=caf%C3%A9", "q=caf%C3%A9", "q=caf%C3%A9",
                "q=%26%2365533%3Ba%26%2365533%3Bb%26%2365533%3B", "q=plain", "q=%1Bx%0E"};
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    evaluate(scenario, "document.body.innerHTML=" + JSONObject.quote(
                            "<iframe id='charsetSink' name='charsetSink'></iframe><form id='charsetForm' method='post' target='charsetSink'>"
                                    + "<input id='charsetValue' name='q'><button>Send</button></form>") + ";");
                    final int before = fixture.receipts().size();
                    for (int i = 0; i < labels.length; i++) {
                        final String path = "/p026/charset/" + i;
                        evaluate(scenario, "var f=document.getElementById('charsetForm');f.action=" + JSONObject.quote(path)
                                + ";f.acceptCharset=" + JSONObject.quote(labels[i]) + ";document.getElementById('charsetValue').value="
                                + JSONObject.quote(values[i]) + ";f.requestSubmit();");
                        awaitReceipts(fixture, before, i + 1);
                        awaitTrue(scenario, "document.getElementById('charsetSink').contentWindow.location.pathname===" + JSONObject.quote(path)
                                + "&&document.getElementById('charsetSink').contentDocument.body.textContent==='OK'");
                        final var receipt = since(fixture, before).get(i);
                        assertCaptured(receipt, path, "POST", expected[i]);
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                    assertEquals(labels.length, since(fixture, before).size());
                    // text/plain uses the same ISO-2022-JP error handling.
                    final String plainPath = "/p026/charset/plain";
                    evaluate(scenario, "var f=document.getElementById('charsetForm');f.action=" + JSONObject.quote(plainPath)
                            + ";f.enctype='text/plain';f.acceptCharset='ISO-2022-JP';document.getElementById('charsetValue').value="
                            + JSONObject.quote("\u001Bx\u000E") + ";f.requestSubmit();");
                    awaitReceipts(fixture, before, labels.length + 1);
                    final var plain = since(fixture, before).get(labels.length);
                    assertCaptured(plain, plainPath, "POST", "q=&#65533;x&#65533;\r\n");
                    assertEquals(proxied, plain.proxied);
                    assertNoInternalHeaders(plain);
                }
                fixture.assertHealthy();
            }
        }
    }

    @Test public void bodylessXhrAndFetchDoNotRequireMarkerSpaceOrAlterLongValidLanguageHeaders() throws Exception {
        final String contentLanguage = "a".repeat(128), acceptLanguage = "b".repeat(128);
        try (final var fixture = fixture()) {
            for (final boolean proxied : new boolean[]{false, true}) {
                select(fixture, proxied);
                try (final var scenario = launch(fixture)) {
                    awaitTitle(scenario, "capture-ready");
                    final int before = fixture.receipts().size();
                    evaluate(scenario, "var languages={'Content-Language':'a'.repeat(128),'Accept-Language':'b'.repeat(128)};"
                            + "function emptyXhr(method,id){return new Promise(function(resolve,reject){var x=new XMLHttpRequest();"
                            + "x.open(method,'/p026/no-room/'+id);Object.keys(languages).forEach(function(k){x.setRequestHeader(k,languages[k]);});"
                            + "x.onload=function(){resolve(x.status);};x.onerror=reject;x.send();});}"
                            + "Promise.all([emptyXhr('GET','xhr-get'),emptyXhr('HEAD','xhr-head'),"
                            + "fetch('/p026/no-room/fetch-get',{method:'GET',headers:languages}).then(function(r){return r.status;}),"
                            + "fetch('/p026/no-room/fetch-head',{method:'HEAD',headers:languages}).then(function(r){return r.status;})])"
                            + ".then(function(status){document.title='bodyless|'+status.join('|');})"
                            + ".catch(function(e){document.title='bodyless-error|'+e.name;});");
                    awaitTitle(scenario, "bodyless|200|200|200|200");
                    final var receipts = since(fixture, before);
                    assertEquals(4, receipts.size());
                    final var seen = new java.util.HashSet<String>();
                    for (final var receipt : receipts) {
                        assertTrue(seen.add(receipt.path));
                        assertTrue(receipt.path.startsWith("/p026/no-room/"));
                        assertCaptured(receipt, receipt.path, receipt.path.endsWith("head") ? "HEAD" : "GET", "");
                        assertEquals(contentLanguage, receipt.headers.get("content-language"));
                        assertEquals(acceptLanguage, receipt.headers.get("accept-language"));
                        assertNull(receipt.headers.get("content-type"));
                        assertEquals(proxied, receipt.proxied);
                        assertNoInternalHeaders(receipt);
                    }
                    assertEquals(java.util.Set.of("/p026/no-room/xhr-get", "/p026/no-room/xhr-head",
                            "/p026/no-room/fetch-get", "/p026/no-room/fetch-head"), seen);
                    scenario.onActivity(activity -> assertEquals("Bodyless requests must not raise a false capture warning",
                            android.view.View.GONE, activity.findViewById(R.id.request_body_failure_notice).getVisibility()));
                }
                fixture.assertHealthy();
            }
        }
    }
}
