package crypto.crab.purl.lab;

import static org.junit.Assert.*;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.CookieManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

/** P019 feasibility, including explicit negative outcomes; synthetic HTTP only. */
@RunWith(AndroidJUnit4.class)
public final class CdpFeasibilityTest {
    private static final String TAG = "P019CdpGates";
    @Test public void orderedStopRejectsAllHeldPostsWithoutReplay() throws Exception {
        try (var scenario = launch(null)) {
            home(scenario);
            scenario.onActivity(a -> {
                a.pause();
                a.backend.evaluate("fetch('/post',{method:'POST',body:'first'}).catch(()=>{});"
                        + "fetch('/post',{method:'POST',body:'second'}).catch(()=>{})");
            });
            waitFor(scenario, "two held POSTs", a -> a.pending.values().stream()
                    .filter(c -> c.method.equals("POST") && c.stage.equals("request")).count() == 2);
            assertEquals(0, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.disconnect());
            waitFor(scenario, "ordered stop and actual transport closure", a -> cdp(a).transportClosed
                    && cdp(a).viewerDestroyed && cdp(a).stopOutcome.equals("ordered stop acknowledged"));
            scenario.onActivity(a -> { a.runAll(); a.backend.load(a.fixture.url("/post")); a.backend.reload(); });
            SystemClock.sleep(1_000);
            assertEquals("Orderly cancellation must not release or replay either held request", 0, count(scenario, "/post"));
            log(scenario, "ORDERED_REQUEST_STOP receipts=0");
        }
    }
    @Test public void orderedResponseStopDoesNotReplaySentPost() throws Exception {
        try (var scenario = launch(null)) {
            home(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('form').requestSubmit()"); });
            step(scenario, "request", "/post");
            checkpoint(scenario, "response", "/post");
            assertEquals(1, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.disconnect());
            waitFor(scenario, "response stop", a -> cdp(a).transportClosed && cdp(a).viewerDestroyed);
            SystemClock.sleep(500);
            assertEquals(1, count(scenario, "/post"));
            assertFalse("Stopped response must not render", "lab-post".equals(read(scenario, a -> a.pageTitle)));
            log(scenario, "ORDERED_RESPONSE_STOP receipts=1 no replay");
        }
    }
    @Test public void unexpectedTransportLossHasAResumptionWindow() throws Exception {
        try (var scenario = launch(null)) {
            home(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('form').requestSubmit()"); });
            checkpoint(scenario, "request", "/post");
            assertEquals(0, count(scenario, "/post"));
            scenario.onActivity(a -> cdp(a).simulateTransportLossForProbe(250));
            waitFor(scenario, "loss cleanup", a -> cdp(a).transportClosed && cdp(a).viewerDestroyed);
            SystemClock.sleep(1_000);
            int sent = count(scenario, "/post");
            log(scenario, "UNEXPECTED_LOSS reaction_delay_ms=250 held_post_receipts=" + sent);
            assertEquals("Negative control: post-notification teardown cannot guarantee pre-send cancellation", 1, sent);
        }
    }
    @Test public void nativeCookieControl() throws Exception { cookies(CdpCookieProbePolicy.Mode.NATIVE_CONTROL); }
    @Test public void filterWithRefererControl() throws Exception { cookies(CdpCookieProbePolicy.Mode.FILTER_KEEP_REFERER); }
    @Test public void filterWithoutRefererCandidate() throws Exception { cookies(CdpCookieProbePolicy.Mode.FILTER_OMIT_REFERER); }

    private void cookies(CdpCookieProbePolicy.Mode mode) throws Exception {
        try (var scenario = launch(mode)) {
            home(scenario);
            clearCookies(scenario);
            seed(scenario, false, "root=original; Path=/cookie/; HttpOnly; SameSite=Lax");
            seed(scenario, false, "destOnly=secret; Path=/cookie/same-final; HttpOnly; SameSite=Lax");
            seed(scenario, true, "foreign=credential; Path=/cookie/; HttpOnly; SameSite=Lax");
            source(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("location.href='/cookie/same-start'"); });
            step(scenario, "request", "/cookie/same-start");
            checkpoint(scenario, "response", "/cookie/same-start");
            String sameJarAtPause = jar(scenario, false, "/cookie/same-final");
            Log.i(TAG, mode + " SAME_ORIGIN_JAR_AT_RESPONSE_PAUSE " + sameJarAtPause);
            assertTrue("Positive control: native Set-Cookie stored before CDP response decision", sameJarAtPause.contains("issued=one"));
            assertTrue(sameJarAtPause.contains("issuedTwo=two"));
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "same origin final", a -> a.pageTitle.equals("lab-cookie-same-final"));
            log(scenario, mode + " SAME_ORIGIN");
            assertTrue(last(scenario, "/cookie/same-final").headers.getOrDefault("cookie", "").contains("issued=one"));
            if (mode == CdpCookieProbePolicy.Mode.NATIVE_CONTROL)
                assertFalse(last(scenario, "/cookie/same-final").headers.containsKey("referer"));

            source(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("location.href='/cookie/cross-start'"); });
            step(scenario, "request", "/cookie/cross-start");
            step(scenario, "response", "/cookie/cross-start");
            step(scenario, "request", "/cookie/cross-mid");
            checkpoint(scenario, "response", "/cookie/cross-mid");
            String crossJarAtPause = jar(scenario, true, "/cookie/cross-mid");
            Log.i(TAG, mode + " CROSS_ORIGIN_JAR_AT_RESPONSE_PAUSE " + crossJarAtPause);
            assertTrue("Negative gate: cross-origin response cookie is already stored before response filtering",
                    crossJarAtPause.contains("crossIssued=blocked"));
            scenario.onActivity(LabActivity::runAll);
            waitFor(scenario, "returned original origin", a -> a.pageTitle.equals("lab-cookie-back-final"));
            assertTrue("Stripping response Set-Cookie later cannot undo its storage",
                    jar(scenario, true, "/cookie/cross-mid").contains("crossIssued=blocked"));
            if (mode == CdpCookieProbePolicy.Mode.NATIVE_CONTROL)
                assertTrue(last(scenario, "/cookie/cross-mid").headers.getOrDefault("cookie", "").contains("foreign=credential"));
            log(scenario, mode + " CROSS_ORIGIN_RETURN");

            source(scenario);
            scenario.onActivity(a -> a.backend.evaluate("location.href='/cookie/port-start'"));
            waitFor(scenario, "alternate port final", a -> a.pageTitle.equals("lab-cookie-port-final"));
            log(scenario, mode + " CROSS_PORT");

            source(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.evaluate("fetch('/cookie/resource').then(()=>document.title='resource-delivered').catch(()=>{})"); });
            step(scenario, "request", "/cookie/resource");
            String response = checkpoint(scenario, "response", "/cookie/resource");
            String resourceJar = jar(scenario, false, "/cookie/resource");
            assertTrue("Negative gate: subresource cookie stored even before response DROP", resourceJar.contains("resourceIssued=blocked"));
            scenario.onActivity(a -> a.backend.decide(response, false));
            SystemClock.sleep(400);
            assertTrue(jar(scenario, false, "/cookie/resource").contains("resourceIssued=blocked"));
            assertFalse("Response DROP must prevent delivery", "resource-delivered".equals(read(scenario, a -> a.pageTitle)));
            log(scenario, mode + " RESOURCE_STORAGE_SURVIVES_DROP jar=" + resourceJar);
            clearCookies(scenario);
        }
    }

    private static ActivityScenario<LabActivity> launch(CdpCookieProbePolicy.Mode mode) {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("Non-debuggable lab required", 0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        Intent intent = new Intent(context, CdpActivity.class).putExtra(LabActivity.SCRIPTS, true)
                .putExtra(LabActivity.PROXY, true).putExtra(CdpActivity.PROTECTIVE_STOP, true);
        if (mode != null) intent.putExtra(CdpActivity.COOKIE_PROBE, mode.name());
        return ActivityScenario.launch(intent);
    }
    private static CdpBackend cdp(LabActivity activity) { return (CdpBackend) activity.backend; }
    private static void home(ActivityScenario<LabActivity> scenario) {
        waitFor(scenario, "ready/home", a -> a.ready && a.pageTitle.equals("lab-home"));
        waitFor(scenario, "home holds cleared", a -> a.pending.isEmpty());
    }
    private static void source(ActivityScenario<LabActivity> scenario) {
        scenario.onActivity(a -> { a.runAll(); a.pageTitle=""; a.backend.load(a.fixture.url("/cookie/source")); });
        waitFor(scenario, "cookie source", a -> a.pageTitle.equals("lab-cookie-source"));
        waitFor(scenario, "source holds cleared", a -> a.pending.isEmpty());
    }
    private static void clearCookies(ActivityScenario<LabActivity> scenario) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        scenario.onActivity(a -> CookieManager.getInstance().removeAllCookies(ignored -> done.countDown()));
        assertTrue("Cookie cleanup callback", done.await(5, TimeUnit.SECONDS));
    }
    private static void seed(ActivityScenario<LabActivity> scenario, boolean cross, String cookie) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Boolean> accepted = new AtomicReference<>();
        scenario.onActivity(a -> CookieManager.getInstance().setCookie(cross ? a.fixture.crossUrl("/cookie/") : a.fixture.url("/cookie/"),
                cookie, value -> { accepted.set(value); done.countDown(); }));
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(Boolean.TRUE, accepted.get());
    }
    private static String jar(ActivityScenario<LabActivity> scenario, boolean cross, String path) {
        return read(scenario, a -> {
            String value = CookieManager.getInstance().getCookie(cross ? a.fixture.crossUrl(path) : a.fixture.url(path));
            return value == null ? "" : value;
        });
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
        String id=checkpoint(scenario,stage,path);
        scenario.onActivity(a -> a.backend.decide(id,true));
    }
    private static LabFixture.Receipt[] receipts(LabActivity activity) { return activity.fixture.receipts.toArray(new LabFixture.Receipt[0]); }
    private static int count(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> (int) Arrays.stream(receipts(a)).filter(r -> r.path.equals(path)).count());
    }
    private static LabFixture.Receipt last(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> {
            LabFixture.Receipt found=null;
            for (var r:receipts(a)) if (r.path.equals(path)) found=r;
            assertNotNull("Missing receipt " + path,found); return found;
        });
    }
    private static void waitFor(ActivityScenario<LabActivity> scenario, String what, Predicate<LabActivity> condition) {
        long end=SystemClock.elapsedRealtime()+15_000;
        while (SystemClock.elapsedRealtime()<end) { if (read(scenario, condition::test)) return; SystemClock.sleep(30); }
        fail("Timed out " + what + ": " + read(scenario, a -> a.lastStatus + " title=" + a.pageTitle + " pending=" + a.pending.size()));
    }
    private static <T> T read(ActivityScenario<LabActivity> scenario, Function<LabActivity,T> getter) {
        AtomicReference<T> result=new AtomicReference<>(); scenario.onActivity(a -> result.set(getter.apply(a))); return result.get();
    }
    private static void log(ActivityScenario<LabActivity> scenario, String point) {
        Log.i(TAG, point + " status=" + read(scenario, a -> a.lastStatus));
        read(scenario, a -> {
            for (var r:receipts(a)) Log.i(TAG, "RECEIPT " + r.method + " " + r.path + " proxy=" + r.proxied + " Cookie="
                    + r.headers.getOrDefault("cookie", "<absent>") + " Referer=" + r.headers.getOrDefault("referer", "<absent>"));
            return true;
        });
    }
}
