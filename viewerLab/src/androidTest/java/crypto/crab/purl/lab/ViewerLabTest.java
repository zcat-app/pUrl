package crypto.crab.purl.lab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

/** Release-only synthetic comparison. Observational probes are explicitly labelled in Logcat. */
@RunWith(AndroidJUnit4.class)
public final class ViewerLabTest {
    private static final String TAG = "P018ViewerLab";
    private static final long WAIT_MS = 15_000;

    @Test public void adapter() throws Exception { exercise(AdapterActivity.class, "adapter"); }
    @Test public void cdp() throws Exception { exercise(CdpActivity.class, "cdp"); }
    @Test public void gecko() throws Exception { exercise(GeckoActivity.class, "gecko"); }
    @Test public void adapterUnavailableSocks() throws Exception {
        unavailable(AdapterActivity.class, "adapter");
    }
    @Test public void cdpUnavailableSocks() throws Exception {
        unavailable(CdpActivity.class, "cdp");
    }
    @Test public void geckoUnavailableSocks() throws Exception {
        unavailable(GeckoActivity.class, "gecko");
    }

    @Test public void geckoLoopbackProxyBypassObservation() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, GeckoActivity.class).putExtra(LabActivity.PROXY, true)
                .putExtra(LabActivity.PROXY_ONLY_HOST, false).putExtra(LabActivity.UNAVAILABLE, true);
        try (ActivityScenario<LabActivity> scenario = ActivityScenario.launch(intent)) {
            waitFor(scenario, "Gecko loopback control ready", a -> a.ready);
            waitFor(scenario, "Gecko loopback bypass reproduction", a -> "lab-home".equals(a.pageTitle));
            assertTrue("Expected observed localhost bypass with unavailable proxy", count(scenario, "GET", "/") > 0);
            log(scenario, "gecko", "LOOPBACK_ROUTING_GAP reproduced with unavailable SOCKS");
            screenshot("gecko-loopback-bypass");
        }
    }

    @Test public void adapterScriptsOff() throws Exception { scriptsOff(AdapterActivity.class, "adapter"); }
    @Test public void cdpScriptsOff() throws Exception { scriptsOff(CdpActivity.class, "cdp"); }
    @Test public void geckoScriptsOff() throws Exception { scriptsOff(GeckoActivity.class, "gecko"); }

    private void scriptsOff(Class<? extends LabActivity> type, String engine) throws Exception {
        reportEnvironment(engine);
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, type).putExtra(LabActivity.SCRIPTS, false).putExtra(LabActivity.PROXY, true);
        try (ActivityScenario<LabActivity> scenario = ActivityScenario.launch(intent)) {
            waitFor(scenario, "scripts-off controller", a -> a.ready);
            home(scenario);
            scenario.onActivity(a -> { a.pause(); a.backend.load(a.fixture.url("/final")); });
            String request = waitCheckpoint(scenario, "request", "GET", "/final");
            scenario.onActivity(a -> a.backend.decide(request, true));
            String response = waitCheckpoint(scenario, "response", "GET", "/final");
            scenario.onActivity(a -> a.backend.decide(response, true));
            waitFor(scenario, "scripts-off document title", a -> "lab-final".equals(a.pageTitle));
            SystemClock.sleep(250);
            assertEquals("Page JavaScript must remain off", "lab-final", read(scenario, a -> a.pageTitle));
            log(scenario, engine, "SCRIPTS_OFF GET request/response stepping; page script did not run");
        }
    }

    private void exercise(Class<? extends LabActivity> type, String engine) throws Exception {
        reportEnvironment(engine);
        try (ActivityScenario<LabActivity> scenario = launch(type, false)) {
            try {
                waitFor(scenario, "controller ready", a -> a.ready);
                home(scenario);
                log(scenario, engine, "home");
                assertTrue("Proxy-only fixture must be reached through SOCKS",
                        read(scenario, a -> Arrays.stream(receipts(a)).anyMatch(r -> "/".equals(r.path) && r.proxied)));
                scenario.onActivity(a -> {
                    a.pause();
                    a.backend.evaluate("document.getElementById('form').requestSubmit()");
                });
                String request = waitCheckpoint(scenario, "request", "POST", "/post");
                SystemClock.sleep(200);
                assertEquals("Paused POST reached fixture before STEP", 0, count(scenario, "POST", "/post"));
                screenshot(engine + "-post-request");
                scenario.onActivity(a -> a.backend.decide(request, true));
                String response = waitCheckpoint(scenario, "response", "POST", "/post");
                assertEquals("STEP must send exactly one POST", 1, count(scenario, "POST", "/post"));
                String body = read(scenario, a -> Arrays.stream(receipts(a))
                        .filter(r -> "POST".equals(r.method) && pathMatches(r.path, "/post"))
                        .map(r -> bodyText(r.body)).findFirst().orElse("<missing>"));
                boolean faithful = "value=fixture-post".equals(body);
                Log.i(TAG, engine + " BODY_FIDELITY=" + (faithful ? "PASS" : "FAIL") + " actual=" + body);
                // Preserve the observed inspector defect as a negative comparison, not a repaired baseline.
                // Native engines must still preserve the exact browser-generated bytes.
                assertEquals("Observed fixture body (adapter has a documented unnamed-button defect)",
                        "adapter".equals(engine) ? "value=fixture-post&=" : "value=fixture-post", body);
                assertFalse("Response must not render before STEP", "lab-post".equals(read(scenario, a -> a.pageTitle)));
                log(scenario, engine, "post-response-held body=" + body);
                screenshot(engine + "-post-response");
                scenario.onActivity(a -> a.backend.decide(response, true));
                waitFor(scenario, "POST document title", a -> "lab-post".equals(a.pageTitle));
                scenario.onActivity(LabActivity::runAll);

                // Response DROP happens after transmission and must not be described as undoing it.
                home(scenario);
                int beforeResponseDrop = count(scenario, "POST", "/post");
                scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('form').requestSubmit()"); });
                String dropRequest = waitCheckpoint(scenario, "request", "POST", "/post");
                scenario.onActivity(a -> a.backend.decide(dropRequest, true));
                String dropResponse = waitCheckpoint(scenario, "response", "POST", "/post");
                scenario.onActivity(a -> a.backend.decide(dropResponse, false));
                SystemClock.sleep(400);
                assertEquals("Response DROP cannot undo the sent POST", beforeResponseDrop + 1, count(scenario, "POST", "/post"));
                assertFalse("Dropped response must not render its document", "lab-post".equals(read(scenario, a -> a.pageTitle)));
                log(scenario, engine, "response-drop-after-send");
                scenario.onActivity(LabActivity::runAll);

                // History behavior is an observation because adapter navigation is under comparison.
                scenario.onActivity(a -> a.backend.back());
                SystemClock.sleep(600);
                log(scenario, engine, "back-observation");
                home(scenario);
                int getBefore = count(scenario, "GET", "/get");
                scenario.onActivity(a -> { a.pause(); a.backend.load(a.fixture.url("/get")); });
                String get = waitCheckpoint(scenario, "request", "GET", "/get");
                scenario.onActivity(a -> a.backend.decide(get, false));
                SystemClock.sleep(600);
                assertEquals("DROP before send must prevent the GET receipt", getBefore,
                        count(scenario, "GET", "/get"));
                log(scenario, engine, "get-drop-before-send");

                home(scenario);
                int parallelBefore = count(scenario, "GET", "/parallel");
                scenario.onActivity(a -> {
                    a.pause();
                    a.backend.evaluate("document.getElementById('parallel').click()");
                });
                waitFor(scenario, "two parallel request checkpoints", a -> a.pending.values().stream()
                        .filter(c -> c.stage.equalsIgnoreCase("request") && c.url.contains("/parallel?"))
                        .count() >= 2);
                screenshot(engine + "-parallel-paused");
                scenario.onActivity(LabActivity::runAll);
                waitFor(scenario, "RUN drained parallel requests", a -> a.pending.isEmpty()
                        && "lab-parallel".equals(a.pageTitle));
                assertEquals("RUN should send both held GETs", parallelBefore + 2,
                        count(scenario, "GET", "/parallel"));
                log(scenario, engine, "parallel-run-drained");

                scenario.onActivity(a -> a.backend.load(a.fixture.url("/redirect")));
                SystemClock.sleep(2_000);
                log(scenario, engine, "redirect-observation");
                screenshot(engine + "-redirect");

                home(scenario);
                int postsBeforeDetach = count(scenario, "POST", "/post");
                scenario.onActivity(a -> {
                    a.pause();
                    a.backend.evaluate("document.getElementById('form').requestSubmit()");
                });
                waitCheckpoint(scenario, "request", "POST", "/post");
                assertEquals(postsBeforeDetach, count(scenario, "POST", "/post"));
                scenario.onActivity(a -> a.backend.disconnect());
                if ("cdp".equals(engine)) waitFor(scenario, "confirmed CDP socket teardown",
                        a -> a.lastStatus.startsWith("CDP transport closed:"));
                SystemClock.sleep(2_000);
                int continued = count(scenario, "POST", "/post") - postsBeforeDetach;
                log(scenario, engine, "DETACH_OBSERVATION post_receipt_delta=" + continued
                        + " debugger_hold_is_not_a_transport_safety_claim=true");
                screenshot(engine + "-detached");
            } catch (Exception | AssertionError error) {
                log(scenario, engine, "FAILURE " + error);
                screenshot(engine + "-failure");
                throw error;
            }
        }
    }

    private void unavailable(Class<? extends LabActivity> type, String engine) throws Exception {
        reportEnvironment(engine);
        try (ActivityScenario<LabActivity> scenario = launch(type, true)) {
            waitFor(scenario, "controller ready with unavailable SOCKS", a -> a.ready);
            SystemClock.sleep(7_000);
            int received = count(scenario, "GET", "/");
            log(scenario, engine, "UNAVAILABLE_SOCKS_OBSERVATION home_receipts=" + received
                    + " loopback_bypass_observed=" + (received > 0));
            screenshot(engine + "-unavailable-socks");
            // The reserved lab.invalid hostname exists only inside the synthetic SOCKS relay.
            // Localhost bypass has a separate explicit negative observation.
            if (received > 0) Log.e(TAG, engine + " ROUTING_GAP: home reached fixture with SOCKS unavailable");
            assertEquals("Proxy-only hostname must not reach fixture with SOCKS unavailable", 0, received);
        }
    }

    private static ActivityScenario<LabActivity> launch(Class<? extends LabActivity> type, boolean unavailable) {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, type).putExtra(LabActivity.SCRIPTS, true)
                .putExtra(LabActivity.PROXY, true).putExtra(LabActivity.UNAVAILABLE, unavailable);
        return ActivityScenario.launch(intent);
    }

    private static void home(ActivityScenario<LabActivity> scenario) {
        // Reset only the test's title observation so a preceding home title cannot satisfy this wait.
        scenario.onActivity(a -> { a.runAll(); a.pageTitle = ""; a.backend.load(a.fixture.home()); });
        waitFor(scenario, "fixture home", a -> "lab-home".equals(a.pageTitle));
        waitFor(scenario, "home checkpoints resolved", a -> a.pending.isEmpty());
    }

    private static String waitCheckpoint(ActivityScenario<LabActivity> scenario,
            String stage, String method, String path) {
        waitFor(scenario, stage + " " + method + " " + path, a -> checkpoint(a, stage, method, path) != null);
        return read(scenario, a -> checkpoint(a, stage, method, path));
    }

    private static String checkpoint(LabActivity activity, String stage, String method, String path) {
        for (var event : activity.pending.values()) {
            if (stage.equalsIgnoreCase(event.stage) && method.equalsIgnoreCase(event.method)
                    && pathMatches(android.net.Uri.parse(event.url).getPath(), path)) return event.id;
        }
        return null;
    }

    private static boolean pathMatches(String actual, String expected) {
        return expected.equals(actual) || (actual != null && actual.startsWith(expected + "?"));
    }

    private static int count(ActivityScenario<LabActivity> scenario, String method, String path) {
        return read(scenario, a -> (int) Arrays.stream(receipts(a))
                .filter(r -> method.equals(r.method) && pathMatches(r.path, path)).count());
    }

    private static LabFixture.Receipt[] receipts(LabActivity activity) {
        return activity.fixture.receipts.toArray(new LabFixture.Receipt[0]);
    }

    private static String bodyText(Object body) {
        return body instanceof byte[] ? new String((byte[]) body, StandardCharsets.UTF_8) : String.valueOf(body);
    }

    private static void waitFor(ActivityScenario<LabActivity> scenario, String what, Predicate<LabActivity> check) {
        long deadline = SystemClock.elapsedRealtime() + WAIT_MS;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (read(scenario, check::test)) return;
            SystemClock.sleep(50);
        }
        fail("Timed out: " + what + "; " + read(scenario, ViewerLabTest::state));
    }

    private static <T> T read(ActivityScenario<LabActivity> scenario, Function<LabActivity, T> getter) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(a -> result.set(getter.apply(a)));
        return result.get();
    }

    private static String state(LabActivity a) {
        StringBuilder result = new StringBuilder("ready=").append(a.ready)
                .append(" title=").append(a.pageTitle).append(" status=").append(a.lastStatus)
                .append(" pending=").append(a.pending.size());
        for (var event : a.pending.values()) result.append(" [").append(event.id).append(' ')
                .append(event.stage).append(' ').append(event.method).append(' ').append(event.url).append(']');
        return result.toString();
    }

    private static void log(ActivityScenario<LabActivity> scenario, String engine, String point) {
        Log.i(TAG, engine + " " + point + " " + read(scenario, ViewerLabTest::state));
        read(scenario, a -> {
            for (var receipt : receipts(a)) {
                Log.i(TAG, engine + " RECEIPT method=" + receipt.method + " path=" + receipt.path
                        + " proxied=" + receipt.proxied + " body=" + bodyText(receipt.body));
            }
            return true;
        });
    }

    private static void reportEnvironment(String engine) {
        var target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse("Experiment requires a non-debuggable release APK",
                (target.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        var provider = WebView.getCurrentWebViewPackage();
        Log.i(TAG, engine + " ENV release=true sdk=" + Build.VERSION.SDK_INT
                + " build=" + Build.FINGERPRINT + " webview="
                + (provider == null ? "none" : provider.packageName + "/" + provider.versionName));
    }

    private static String shell(String command) throws Exception {
        try (var input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command));
             var bytes = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024]; int count;
            while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void screenshot(String label) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.waitForIdleSync();
        SystemClock.sleep(300); // Capture the rendered frame after checkpoint UI updates.
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Unable to capture screenshot", bitmap);
        File directory = new File(instrumentation.getTargetContext().getExternalFilesDir(null), "screens");
        assertTrue("Unable to create screenshot directory", directory.isDirectory() || directory.mkdirs());
        File output = new File(directory, label.toLowerCase(Locale.ROOT) + ".png");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue("Screenshot compression failed", bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
        // Gradle uninstalls the target, including externalFiles, before runner cleanup.
        // Copy synthetic screenshots through the instrumentation shell into this run's owned directory.
        String export = InstrumentationRegistry.getArguments().getString("purlLabOutput", "/data/local/tmp/purl-viewer-lab");
        assertTrue("Unexpected screenshot export path", export.matches("/data/local/tmp/purl-viewer-lab[-A-Za-z0-9]*"));
        shell("mkdir -p " + export);
        shell("cp " + output.getAbsolutePath() + " " + export + "/");
        String size = shell("stat -c %s " + export + "/" + output.getName()).trim();
        assertTrue("Screenshot export did not produce bytes: " + size,
                size.matches("[0-9]+") && Long.parseLong(size) > 0);
        Log.i(TAG, "SCREENSHOT " + export + "/" + output.getName());
    }
}
