package crypto.crab.purl.lab;

import static org.junit.Assert.*;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

/** pURL fit only: a small original repair and existing archive feature, not browser conformance. */
@RunWith(AndroidJUnit4.class)
public final class PurlFitTest {
    private static final String TAG = "P021PurlFit";

    @Test public void repairedOriginalFormAndControls() throws Exception { forms(OriginalFitActivity.class); }
    @Test public void geckoSameFormAndControls() throws Exception { forms(GeckoActivity.class); }

    private void forms(Class<? extends LabActivity> type) throws Exception {
        try (var scenario = launch(type)) {
            home(scenario);
            submit(scenario);
            final String request = checkpoint(scenario, "REQUEST", "/post");
            assertEquals("Held POST must not reach the fixture", 0, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.decide(request, true));
            final String response = checkpoint(scenario, "RESPONSE", "/post");
            assertEquals("value=fixture-post", last(scenario, "/post").body);
            assertFalse("Held response must not render", "lab-post".equals(read(scenario, a -> a.pageTitle)));
            scenario.onActivity(a -> a.backend.decide(response, true));
            waitFor(scenario, "approved response renders", a -> "lab-post".equals(a.pageTitle));

            scenario.onActivity(a -> { a.runAll(); a.backend.load(a.fixture.url("/fit/form")); });
            waitFor(scenario, "second real form", a -> "fit-form".equals(a.pageTitle));
            submit(scenario);
            final String second = checkpoint(scenario, "REQUEST", "/post");
            assertEquals(1, count(scenario, "/post"));
            scenario.onActivity(a -> a.backend.decide(second, true));
            final String secondResponse = checkpoint(scenario, "RESPONSE", "/post");
            assertEquals("Unnamed controls omitted; named empty value preserved",
                    "value=fixture-post&empty=", last(scenario, "/post").body);
            scenario.onActivity(a -> a.backend.decide(secondResponse, false));
            waitFor(scenario, "response DROP resolved", a -> !a.pending.containsKey(secondResponse));
            SystemClock.sleep(300);
            assertFalse("Dropped response must not render", "lab-post".equals(read(scenario, a -> a.pageTitle)));

            scenario.onActivity(a -> { a.runAll(); a.backend.load(a.fixture.url("/fit/form")); });
            waitFor(scenario, "new form after DROP", a -> "fit-form".equals(a.pageTitle));
            submit(scenario);
            final String dropped = checkpoint(scenario, "REQUEST", "/post");
            scenario.onActivity(a -> a.backend.decide(dropped, false));
            waitFor(scenario, "request DROP resolved", a -> !a.pending.containsKey(dropped));
            SystemClock.sleep(300);
            assertEquals("Dropped third form must not be sent", 2, count(scenario, "/post"));
            assertTrue(read(scenario, a -> Arrays.stream(receipts(a)).allMatch(r -> r.proxied)));
            Log.i(TAG, type.getSimpleName() + " FORM_PARITY exact_bodies=true named_empty_retained=true"
                    + " request_step_drop=true response_step_drop=true post_receipts=2 proxy=true");
        }
    }

    @Test public void originalArchiveRoundTripWithoutNetworkOrScripts() throws Exception {
        File archive = File.createTempFile("purl-fit-", ".mht",
                InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
        try {
            try (var scenario = launch(OriginalFitActivity.class)) {
                home(scenario);
                scenario.onActivity(a -> a.backend.load(a.fixture.url("/fit/archive")));
                waitFor(scenario, "archive page and resource", a -> a.pageTitle.equals("fit-archive")
                        && Arrays.stream(receipts(a)).anyMatch(r -> r.path.equals("/fit/archive.svg"))
                        && Arrays.stream(receipts(a)).anyMatch(r -> r.path.equals("/fit/archive-ping")));
                waitForGreenImage();
                String saved = read(scenario, a -> original(a).saveArchive(archive.getAbsolutePath()))
                        .get(12, TimeUnit.SECONDS);
                assertEquals(archive.getAbsolutePath(), saved);
                assertTrue("Nonempty bounded MHT", archive.length() > 0 && archive.length() < 1024 * 1024);
                String mime = new String(Files.readAllBytes(archive.toPath()), StandardCharsets.UTF_8);
                assertTrue(mime.contains("multipart/related"));
                assertTrue(mime.contains("/fit/archive.svg"));
                assertTrue(mime.contains("image/svg+xml"));
                Log.i(TAG, "ARCHIVE_SAVE bytes=" + archive.length() + " html_and_image_parts=true");
            }
            // New Activity/backend/WebView: cached pixels from the live page cannot satisfy import.
            try (var scenario = launch(OriginalFitActivity.class)) {
                home(scenario);
                int before = read(scenario, a -> a.fixture.receipts.size());
                scenario.onActivity(a -> { a.pageTitle = ""; original(a).loadArchive(archive.getAbsolutePath()); });
                waitFor(scenario, "MHT title", a -> a.pageTitle.equals("fit-archive"));
                assertTrue("Archive renderer must have scripts and network disabled",
                        read(scenario, a -> original(a).isArchiveOffline()));
                waitForGreenImage();
                SystemClock.sleep(500);
                assertEquals("Import must not contact the new fixture", before,
                        (int) read(scenario, a -> a.fixture.receipts.size()));
                Log.i(TAG, "ARCHIVE_OPEN new_webview=true title_and_image_rendered=true scripts_off=true"
                        + " network_off=true new_fixture_receipts=0 original_fixture_closed=true");
            }
        } finally { Files.deleteIfExists(archive.toPath()); }
    }

    private static ActivityScenario<LabActivity> launch(Class<? extends LabActivity> type) {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        return ActivityScenario.launch(new Intent(context, type).putExtra(LabActivity.SCRIPTS, true)
                .putExtra(LabActivity.PROXY, true).putExtra(GeckoActivity.PROTECTIVE_STOP, true));
    }
    private static OriginalFitBackend original(LabActivity activity) { return (OriginalFitBackend) activity.backend; }
    private static void home(ActivityScenario<LabActivity> scenario) {
        waitFor(scenario, "home", a -> a.ready && a.pageTitle.equals("lab-home") && a.pending.isEmpty());
    }
    private static void submit(ActivityScenario<LabActivity> scenario) {
        scenario.onActivity(a -> { a.pause(); a.backend.evaluate("document.getElementById('form').requestSubmit()"); });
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
    private static LabFixture.Receipt[] receipts(LabActivity activity) {
        return activity.fixture.receipts.toArray(new LabFixture.Receipt[0]);
    }
    private static int count(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> (int) Arrays.stream(receipts(a)).filter(r -> r.path.equals(path)).count());
    }
    private static LabFixture.Receipt last(ActivityScenario<LabActivity> scenario, String path) {
        return read(scenario, a -> {
            LabFixture.Receipt found = null;
            for (var r : receipts(a)) if (r.path.equals(path)) found = r;
            assertNotNull("Missing receipt " + path, found); return found;
        });
    }
    private static void waitFor(ActivityScenario<LabActivity> scenario, String what, Predicate<LabActivity> condition) {
        long end = SystemClock.elapsedRealtime() + 15_000;
        while (SystemClock.elapsedRealtime() < end) {
            if (read(scenario, condition::test)) return;
            SystemClock.sleep(30);
        }
        fail("Timed out " + what + ": " + read(scenario, a -> a.lastStatus + " title=" + a.pageTitle));
    }
    private static <T> T read(ActivityScenario<LabActivity> scenario, Function<LabActivity,T> getter) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(a -> result.set(getter.apply(a))); return result.get();
    }
    private static void waitForGreenImage() {
        long end = SystemClock.elapsedRealtime() + 5_000;
        while (SystemClock.elapsedRealtime() < end) {
            Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            if (bitmap != null) {
                int green = 0;
                for (int y=0; y<bitmap.getHeight(); y+=4) for (int x=0; x<bitmap.getWidth(); x+=4) {
                    int pixel=bitmap.getPixel(x,y);
                    if (Math.abs(android.graphics.Color.red(pixel)-17)<8
                            && Math.abs(android.graphics.Color.green(pixel)-203)<8
                            && Math.abs(android.graphics.Color.blue(pixel)-119)<8) green++;
                }
                bitmap.recycle();
                if (green > 100) return;
            }
            SystemClock.sleep(100);
        }
        fail("Archive fixture image not visibly rendered");
    }
}
