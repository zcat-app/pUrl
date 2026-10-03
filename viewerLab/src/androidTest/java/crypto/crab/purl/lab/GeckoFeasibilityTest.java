package crypto.crab.purl.lab;

import static org.junit.Assert.*;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.SystemClock;
import android.util.Log;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

/** P020 bounded Gecko hook feasibility; not a complete B-6 policy or Tor claim. */
@RunWith(AndroidJUnit4.class)
public final class GeckoFeasibilityTest {
    private static final String TAG = "P020GeckoGates";

    @Test public void orderedStopRejectsAllHeldPostsWithoutReplay() throws Exception {
        try (var scenario = launch(null, true)) {
            home(scenario);
            scenario.onActivity(a -> {
                a.pause();
                a.backend.evaluate("document.getElementById('post-parallel').click()");
            });
            waitFor(scenario, "two held POST requests", a -> a.pending.values().stream()
                    .filter(c -> c.method.equals("POST") && c.stage.equalsIgnoreCase("request")).count() == 2);
            assertEquals(0, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.disconnect());
            waitFor(scenario, "ordered stop acknowledgement, session close and uninstall",
                    a -> gecko(a).stopAcknowledged && gecko(a).sessionClosed && gecko(a).controllerUninstalled);
            waitFor(scenario, "held rows resolved", a -> a.pending.isEmpty());
            scenario.onActivity(a -> { a.runAll(); a.backend.load(a.fixture.url("/post")); a.backend.reload(); });
            SystemClock.sleep(1_000);
            assertEquals("Orderly cancellation must not release or replay held requests", 0, count(scenario, "/post"));
            log(scenario, "ORDERED_REQUEST_STOP receipts=0");
        }
    }

    @Test public void orderedResponseStopDoesNotReplaySentPost() throws Exception {
        try (var scenario = launch(null, true)) {
            home(scenario);
            submitHeldForm(scenario);
            step(scenario, "request", "/post");
            checkpoint(scenario, "response", "/post");
            assertEquals(1, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.disconnect());
            waitFor(scenario, "response stop acknowledgement and cleanup",
                    a -> gecko(a).stopAcknowledged && gecko(a).sessionClosed && gecko(a).controllerUninstalled);
            waitFor(scenario, "response row resolved", a -> a.pending.isEmpty());
            SystemClock.sleep(500);
            assertEquals("Stopping a response must not resend the POST", 1, count(scenario, "/post"));
            assertFalse("Stopped response must not render", "lab-post".equals(read(scenario, a -> a.pageTitle)));
            log(scenario, "ORDERED_RESPONSE_STOP receipts=1 no replay");
        }
    }

    @Test public void nativeMessagingLossKeepsControllerAndCancelsHeldPost() throws Exception {
        try (var scenario = launch(null, true)) {
            home(scenario);
            submitHeldForm(scenario);
            checkpoint(scenario, "request", "/post");
            assertEquals(0, count(scenario, "/post"));
            scenario.onActivity(a -> gecko(a).simulateMessagingLossForProbe());
            waitFor(scenario, "messaging loss and session cleanup",
                    a -> gecko(a).messagingDisconnected && gecko(a).sessionClosed);
            waitFor(scenario, "lost messaging rows resolved", a -> a.pending.isEmpty());
            scenario.onActivity(a -> { a.runAll(); a.backend.load(a.fixture.url("/post")); a.backend.reload(); });
            SystemClock.sleep(1_000);
            assertFalse("Messaging loss must retain the extension's blocking/proxy controller until normal cleanup",
                    read(scenario, a -> gecko(a).controllerUninstalled));
            assertEquals("Messaging loss must not release or replay the held POST", 0, count(scenario, "/post"));
            log(scenario, "MESSAGING_LOSS extension_retained=true receipts=0");
        }
    }

    @Test public void actualExtensionLossHasAResumptionWindow() throws Exception {
        // Literal loopback is deliberate: DNS failure after proxy removal must not hide resumption.
        try (var scenario = launch(null, false)) {
            home(scenario);
            submitHeldForm(scenario);
            checkpoint(scenario, "request", "/post");
            assertEquals(0, count(scenario, "/post"));
            scenario.onActivity(a -> gecko(a).simulateExtensionLossForProbe(250));
            waitFor(scenario, "actual controller uninstall and delayed session cleanup",
                    a -> gecko(a).controllerUninstalled && gecko(a).sessionClosed);
            SystemClock.sleep(1_000);
            int sent = count(scenario, "/post");
            log(scenario, "EXTENSION_LOSS reaction_delay_ms=250 literal_loopback=true held_post_receipts=" + sent);
            assertEquals("Negative control: cleanup after actual extension removal cannot guarantee pre-send cancellation", 1, sent);
            assertEquals("value=fixture-post", last(scenario, "/post").body);
        }
    }

    @Test public void nativeCookieControl() throws Exception { cookies("NATIVE_CONTROL"); }
    @Test public void filteredCookieCandidate() throws Exception { cookies("FILTER"); }

    private void cookies(String mode) throws Exception {
        boolean filter = mode.equals("FILTER");
        try (var scenario = launch(mode, true)) {
            home(scenario);
            clearCookies(scenario);
            seed(scenario, false, "root", "original", "/cookie/");
            seed(scenario, false, "destOnly", "secret", "/cookie/same-final");
            seed(scenario, true, "foreign", "credential", "/cookie/");
            source(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.querySelector(\"a[href='/cookie/same-start']\").click()"); });
            step(scenario, "request", "/cookie/same-start");
            checkpoint(scenario, "response", "/cookie/same-start");
            assertSourceReferer(scenario, "/cookie/same-start");
            String sameAtPause = jar(scenario, false, "/cookie/same-final");
            Log.i(TAG, mode + " SAME_ORIGIN_JAR_AT_RESPONSE_PAUSE " + sameAtPause);
            assertFalse("Gecko response pause must precede native storage", sameAtPause.contains("issued=one"));
            assertFalse(sameAtPause.contains("issuedTwo=two"));
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "same origin final", a -> a.pageTitle.equals("lab-cookie-same-final"));
            String sameWire = cookie(last(scenario, "/cookie/same-final"));
            assertTrue(sameWire.contains("root=original"));
            assertTrue("Allowed first response cookie reaches same-origin redirect", sameWire.contains("issued=one"));
            assertTrue("Separate Set-Cookie lines both survive", sameWire.contains("issuedTwo=two"));
            assertNoReferer(scenario, "/cookie/same-final");
            // Destination-only authority is intentionally not implemented by this hook feasibility slice.
            assertTrue("Known remaining B-6 gap must remain visible", sameWire.contains("destOnly=secret"));
            log(scenario, mode + " SAME_ORIGIN destination_only_authority_unimplemented=true");

            source(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.querySelector(\"a[href='/cookie/cross-start']\").click()"); });
            step(scenario, "request", "/cookie/cross-start");
            step(scenario, "response", "/cookie/cross-start");
            step(scenario, "request", "/cookie/cross-mid");
            checkpoint(scenario, "response", "/cookie/cross-mid");
            assertSourceReferer(scenario, "/cookie/cross-start");
            String crossAtPause = jar(scenario, true, "/cookie/cross-mid");
            Log.i(TAG, mode + " CROSS_ORIGIN_JAR_AT_RESPONSE_PAUSE " + crossAtPause);
            assertFalse("Cross-origin response has not yet stored cookies", crossAtPause.contains("crossIssued=blocked"));
            String crossWire = cookie(last(scenario, "/cookie/cross-mid"));
            if (filter) assertEquals("Cross-host request Cookie removal must hold on the wire", "", crossWire);
            else assertTrue("Native control must send pre-existing destination cookie", crossWire.contains("foreign=credential"));
            assertNoReferer(scenario, "/cookie/cross-mid");
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "returned original origin", a -> a.pageTitle.equals("lab-cookie-back-final"));
            assertEquals("Response filtering must take effect before native cookie storage", !filter,
                    jar(scenario, true, "/cookie/cross-mid").contains("crossIssued=blocked"));
            String returnWire = cookie(last(scenario, "/cookie/back-final"));
            assertTrue("Returning to initial origin retains its existing cookie", returnWire.contains("root=original"));
            assertTrue("Returning to initial origin permits its newly issued cookie", returnWire.contains("initial=ok"));
            assertFalse(returnWire.contains("foreign=credential"));
            assertFalse(returnWire.contains("crossIssued=blocked"));
            assertNoReferer(scenario, "/cookie/back-final");
            log(scenario, mode + " CROSS_ORIGIN_RETURN");

            source(scenario);
            scenario.onActivity(a -> a.backend.evaluate("document.querySelector(\"a[href='/cookie/port-start']\").click()"));
            waitFor(scenario, "alternate port final", a -> a.pageTitle.equals("lab-cookie-port-final"));
            assertSourceReferer(scenario, "/cookie/port-start");
            String portWire = cookie(last(scenario, "/cookie/port-final"));
            if (filter) assertEquals("Effective port change must remove Cookie on the wire", "", portWire);
            else assertTrue("Native cookies are shared across ports", portWire.contains("root=original"));
            assertNoReferer(scenario, "/cookie/port-final");
            log(scenario, mode + " CROSS_PORT");

            seed(scenario, false, "expired", "present", "/cookie/");
            source(scenario);
            assertTrue(jar(scenario, false, "/cookie/").contains("expired=present"));
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.querySelector(\"a[href='/cookie/expire-start']\").click()"); });
            step(scenario, "request", "/cookie/expire-start");
            checkpoint(scenario, "response", "/cookie/expire-start");
            assertTrue("Expiry must wait for response approval", jar(scenario, false, "/cookie/").contains("expired=present"));
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "expiry final", a -> a.pageTitle.equals("lab-cookie-same-final"));
            assertFalse(jar(scenario, false, "/cookie/").contains("expired="));
            assertFalse(cookie(last(scenario, "/cookie/same-final")).contains("expired="));
            log(scenario, mode + " EXPIRY");

            source(scenario);
            requestResource(scenario);
            step(scenario, "request", "/cookie/resource");
            checkpoint(scenario, "response", "/cookie/resource");
            assertFalse("Subresource pause precedes cookie storage", jar(scenario, false, "/cookie/resource").contains("resourceIssued="));
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "resource delivered", a -> a.pageTitle.equals("resource-delivered"));
            assertEquals("Allowed subresource response applies the selected cookie filter", !filter,
                    jar(scenario, false, "/cookie/resource").contains("resourceIssued=blocked"));
            log(scenario, mode + " RESOURCE_CONTINUE storage=" + jar(scenario, false, "/cookie/resource"));

            clearCookies(scenario);
            source(scenario);
            requestResource(scenario);
            step(scenario, "request", "/cookie/resource");
            String response = checkpoint(scenario, "response", "/cookie/resource");
            assertFalse(jar(scenario, false, "/cookie/resource").contains("resourceIssued="));
            scenario.onActivity(a -> a.backend.decide(response, false));
            waitFor(scenario, "resource DROP row resolved", a -> !a.pending.containsKey(response));
            SystemClock.sleep(500);
            assertFalse("DROP must prevent native cookie storage", jar(scenario, false, "/cookie/resource").contains("resourceIssued="));
            assertFalse("DROP must prevent response delivery", "resource-delivered".equals(read(scenario, a -> a.pageTitle)));
            log(scenario, mode + " RESOURCE_DROP storage_absent=true");
            clearCookies(scenario);
        }
    }

    private static ActivityScenario<LabActivity> launch(String mode, boolean proxyOnlyHost) {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("Non-debuggable lab required", 0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        Intent intent = new Intent(context, GeckoActivity.class).putExtra(LabActivity.SCRIPTS, true)
                .putExtra(LabActivity.PROXY, true).putExtra(LabActivity.PROXY_ONLY_HOST, proxyOnlyHost)
                .putExtra(GeckoActivity.PROTECTIVE_STOP, true);
        if (mode != null) intent.putExtra(GeckoActivity.COOKIE_PROBE, mode);
        return ActivityScenario.launch(intent);
    }
    private static GeckoBackend gecko(LabActivity activity) { return (GeckoBackend) activity.backend; }
    private static void home(ActivityScenario<LabActivity> scenario) {
        waitFor(scenario, "ready/home", a -> a.ready && a.pageTitle.equals("lab-home"));
        waitFor(scenario, "home holds cleared", a -> a.pending.isEmpty());
    }
    private static void source(ActivityScenario<LabActivity> scenario) {
        scenario.onActivity(a -> { a.runAll(); a.pageTitle = ""; a.backend.load(a.fixture.url("/cookie/source")); });
        waitFor(scenario, "cookie source", a -> a.pageTitle.equals("lab-cookie-source"));
        waitFor(scenario, "source holds cleared", a -> a.pending.isEmpty());
    }
    private static void submitHeldForm(ActivityScenario<LabActivity> scenario) {
        scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('form').requestSubmit()"); });
    }
    private static void requestResource(ActivityScenario<LabActivity> scenario) {
        scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('cookie-resource').click()"); });
    }
    private static JSONObject cookieProbe(ActivityScenario<LabActivity> scenario, String operation,
                                          String url, JSONObject cookie) throws Exception {
        CompletableFuture<JSONObject> future = read(scenario, a -> gecko(a).cookieProbe(operation, url, cookie));
        JSONObject reply = future.get(8, TimeUnit.SECONDS);
        assertFalse("Cookie probe failed: " + reply, reply.has("error"));
        return reply;
    }
    private static void clearCookies(ActivityScenario<LabActivity> scenario) throws Exception {
        cookieProbe(scenario, "clear", "", new JSONObject());
    }
    private static void seed(ActivityScenario<LabActivity> scenario, boolean cross, String name,
                             String value, String path) throws Exception {
        String url = read(scenario, a -> cross ? a.fixture.crossUrl(path) : a.fixture.url(path));
        JSONObject cookie = new JSONObject().put("name", name).put("value", value).put("path", path)
                .put("httpOnly", true).put("sameSite", "lax");
        JSONObject result = cookieProbe(scenario, "set", url, cookie).optJSONObject("result");
        assertNotNull("Cookie seeding must be accepted", result);
        assertEquals(name, result.getString("name"));
        assertTrue("Seed must exercise HttpOnly visibility", result.getBoolean("httpOnly"));
    }
    private static String jar(ActivityScenario<LabActivity> scenario, boolean cross, String path) throws Exception {
        String url = read(scenario, a -> cross ? a.fixture.crossUrl(path) : a.fixture.url(path));
        JSONArray cookies = cookieProbe(scenario, "get", url, new JSONObject()).getJSONArray("result");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < cookies.length(); i++) {
            JSONObject cookie = cookies.getJSONObject(i);
            if (result.length() > 0) result.append("; ");
            result.append(cookie.getString("name")).append('=').append(cookie.getString("value"));
        }
        return result.toString();
    }
    private static String checkpoint(ActivityScenario<LabActivity> scenario, String stage, String path) {
        waitFor(scenario, stage + " " + path, a -> find(a, stage, path) != null);
        return read(scenario, a -> find(a, stage, path));
    }
    private static String find(LabActivity activity, String stage, String path) {
        for (var event : activity.pending.values())
            if (event.stage.equalsIgnoreCase(stage) && path.equals(android.net.Uri.parse(event.url).getPath())) return event.id;
        return null;
    }
    private static void step(ActivityScenario<LabActivity> scenario, String stage, String path) {
        String id = checkpoint(scenario, stage, path);
        scenario.onActivity(a -> a.backend.decide(id, true));
        waitFor(scenario, "resolved " + stage + " " + path, a -> !a.pending.containsKey(id));
    }
    private static LabFixture.Receipt[] receipts(LabActivity activity) { return activity.fixture.receipts.toArray(new LabFixture.Receipt[0]); }
    private static int count(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> (int) Arrays.stream(receipts(a)).filter(r -> r.path.equals(path)).count());
    }
    private static LabFixture.Receipt last(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> {
            LabFixture.Receipt found = null;
            for (var r : receipts(a)) if (r.path.equals(path)) found = r;
            assertNotNull("Missing receipt " + path, found);
            return found;
        });
    }
    private static String cookie(LabFixture.Receipt receipt) { return receipt.headers.getOrDefault("cookie", ""); }
    private static void assertNoReferer(ActivityScenario<LabActivity> scenario, String path) {
        assertFalse("Native no-referrer must survive filtering for " + path, last(scenario, path).headers.containsKey("referer"));
    }
    private static void assertSourceReferer(ActivityScenario<LabActivity> scenario, String path) {
        String expected = read(scenario, a -> a.fixture.url("/cookie/source"));
        assertEquals("Page-owned navigation must provide the positive Referrer-Policy control for " + path,
                expected, last(scenario, path).headers.get("referer"));
    }
    private static void waitFor(ActivityScenario<LabActivity> scenario, String what, Predicate<LabActivity> condition) {
        long end = SystemClock.elapsedRealtime() + 15_000;
        while (SystemClock.elapsedRealtime() < end) {
            if (read(scenario, condition::test)) return;
            SystemClock.sleep(30);
        }
        fail("Timed out " + what + ": " + read(scenario, a -> a.lastStatus + " title=" + a.pageTitle + " pending=" + a.pending.size()));
    }
    private static <T> T read(ActivityScenario<LabActivity> scenario, Function<LabActivity, T> getter) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(a -> result.set(getter.apply(a)));
        return result.get();
    }
    private static void log(ActivityScenario<LabActivity> scenario, String point) {
        Log.i(TAG, point + " status=" + read(scenario, a -> a.lastStatus) + " stop=" + read(scenario, a -> gecko(a).stopOutcome));
        read(scenario, a -> {
            for (var r : receipts(a)) Log.i(TAG, "RECEIPT " + r.method + " " + r.path + " proxy=" + r.proxied
                    + " Cookie=" + r.headers.getOrDefault("cookie", "<absent>")
                    + " Referer=" + r.headers.getOrDefault("referer", "<absent>"));
            return true;
        });
    }
}
