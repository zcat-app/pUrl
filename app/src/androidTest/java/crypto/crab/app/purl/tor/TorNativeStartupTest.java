package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.torproject.jni.TorService;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Run alone in a fresh app process with -e purlNativeProbe true. No public circuit claim. */
@IsolatedTorProbe
public class TorNativeStartupTest {
    @Test
    public void disabledNativeNetworkFailsWithinDeadlineAndViewerStaysResponsive() throws Exception {
        assumeTrue("Isolated opt-in native probe", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNativeProbe")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse("Requires fresh process", TorActivity.isServiceRunning(context, TorService.class));
        final var torrc = TorService.getTorrc(context).toPath();
        final byte[] previousConfig = Files.exists(torrc) ? Files.readAllBytes(torrc) : null;
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        Field field = TorUtils.class.getDeclaredField("httpClientNoTor");
        field.setAccessible(true);
        final var previousClient = (OkHttpClient) field.get(null);
        final var directHits = new AtomicInteger();
        // Fixed-message tripwire, with a positive control, catches any direct adapter fallback.
        final var tripwire = previousClient.newBuilder().addInterceptor(chain -> {
            directHits.incrementAndGet();
            throw new IOException("Native fixture direct tripwire");
        }).build();
        field.set(null, tripwire);
        try {
            try {
                TorUtils.getHttpClient(false).newCall(new Request.Builder()
                        .url("https://purl.invalid/native-fixture").build()).execute().close();
            } catch (IOException expected) { }
            assertEquals(1, directHits.get());
            directHits.set(0);
            Files.write(torrc, "DisableNetwork 1\n".getBytes(StandardCharsets.UTF_8));
            SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var controller = TorController.get(context);
            final var intent = new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "https://purl.invalid/native-fixture");
            long started = SystemClock.elapsedRealtime();
            try (var viewer = ActivityScenario.<WebActivity>launch(intent)) {
                if (SharedPreferencesUtils.isAppUseJavascript(context)) {
                    onView(withId(android.R.id.button1)).perform(click());
                }
                final long deadline = started + 110_000;
                while (controller.snapshot().state == TorController.State.STARTING
                        && SystemClock.elapsedRealtime() < deadline) {
                    viewer.onActivity(activity -> assertFalse(activity.isFinishing()));
                    SystemClock.sleep(200);
                }
                assertEquals("Disabled networking must never authorize a page",
                        TorController.State.FAILED, controller.snapshot().state);
                Log.i("PurlNativeProbe", "Bounded native failure: " + controller.snapshot().failure
                        + "; elapsedMs=" + (SystemClock.elapsedRealtime() - started));
                viewer.onActivity(activity -> {
                    assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_connection_panel).getVisibility());
                    assertEquals(View.VISIBLE, activity.findViewById(R.id.tor_retry).getVisibility());
                });
                viewer.recreate();
                assertEquals(TorController.State.FAILED, controller.snapshot().state);
                try {
                    controller.requireReadyClient();
                    fail("Native failure must keep the request gate closed");
                } catch (IOException expected) { }
                assertEquals("Native failure did not use direct client", 0, directHits.get());
            }
            try (var reopened = ActivityScenario.<WebActivity>launch(intent)) {
                if (SharedPreferencesUtils.isAppUseJavascript(context)) {
                    onView(withId(android.R.id.button1)).perform(click());
                }
                reopened.onActivity(activity -> assertEquals(View.VISIBLE,
                        activity.findViewById(R.id.tor_retry).getVisibility()));
                assertEquals("Reopen must not silently retry", TorController.State.FAILED,
                        controller.snapshot().state);
                assertEquals(0, directHits.get());
            }
        } finally {
            field.set(null, previousClient);
            SharedPreferencesUtils.setAppUseTor(context, previousTor);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
            if (previousConfig == null) Files.deleteIfExists(torrc);
            else Files.write(torrc, previousConfig);
            // The production application retains its binding until this isolated process ends.
        }
    }
}
