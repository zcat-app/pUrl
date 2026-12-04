package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import net.freehaven.tor.control.TorControlConnection;

import org.junit.Test;
import org.torproject.jni.TorService;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CompatibilityProbe;
import crypto.crab.app.purl.DeviceCompatibilityTest;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Positive real-native control proof, alone in a fresh process; networking stays disabled. */
@CompatibilityProbe
@IsolatedTorProbe
public class TorNativeCompatibilityTest {
    @Test
    public void disabledNetworkExecutesNativeTorAndAnswersControl() throws Exception {
        assertEquals("Explicit isolated compatibility opt-in required", "true",
                InstrumentationRegistry.getArguments().getString("purlTorCompatibility"));
        DeviceCompatibilityTest.assertRequestedEnvironment();
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final Context app = context.getApplicationContext();
        assertFalse("Requires fresh isolated process", TorActivity.isServiceRunning(context, TorService.class));
        // getTorrc initializes the real TorService class and its System.loadLibrary("tor").
        final var torrc = TorService.getTorrc(context).toPath();
        final byte[] previousConfig = Files.exists(torrc) ? Files.readAllBytes(torrc) : null;
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        // Only adapter-client substitution: never reflect into the native service or engine.
        final Field directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true);
        final var previousClient = (OkHttpClient) directField.get(null);
        final var directHits = new AtomicInteger();
        final var tripwire = previousClient.newBuilder().addInterceptor(chain -> {
            directHits.incrementAndGet();
            throw new IOException("Compatibility fixture direct tripwire");
        }).build();
        final var service = new AtomicReference<TorService>();
        final var bound = new CountDownLatch(1);
        final ServiceConnection observer = new ServiceConnection() {
            @Override public void onServiceConnected(final ComponentName name, final IBinder binder) {
                if (binder instanceof TorService.LocalBinder) {
                    service.set(((TorService.LocalBinder) binder).getService());
                }
                bound.countDown();
            }
            @Override public void onServiceDisconnected(final ComponentName name) { service.set(null); }
        };
        // One fixture worker, sequential calls only. A stuck call is never replaced/retried.
        final ExecutorService controlWorker = Executors.newSingleThreadExecutor(action -> {
            final var thread = new Thread(action, "purl-compatibility-control");
            thread.setDaemon(true);
            return thread;
        });
        boolean observerBound = false;
        directField.set(null, tripwire);
        try {
            try {
                TorUtils.getHttpClient(false).newCall(new Request.Builder()
                        .url("https://purl.invalid/compatibility-tripwire").build()).execute().close();
                fail("Tripwire must reject the positive control");
            } catch (IOException expected) { }
            assertEquals("Direct-client tripwire positive control absent", 1, directHits.get());
            directHits.set(0);
            Files.write(torrc, "DisableNetwork 1\n".getBytes(StandardCharsets.UTF_8));
            SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            final var controller = TorController.get(context);
            assertEquals("Fresh controller must not carry an earlier outcome",
                    TorController.State.STARTING, controller.snapshot().state);
            final long started = SystemClock.elapsedRealtime();
            final long proofDeadline = started + 30_000;
            // Explicit diagnostic startup; archive import itself never starts Tor (B-4).
            controller.start();
            // No destination request is authorized by this local archive entry.
            try (var viewer = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
                try {
                    observerBound = app.bindService(new Intent(app, TorService.class), observer,
                            Context.BIND_AUTO_CREATE);
                    assertTrue("Production service observer bind refused", observerBound);
                    assertTrue("Production service binder unavailable",
                            bound.await(Math.min(5_000, remaining(proofDeadline)), TimeUnit.MILLISECONDS));
                    assertNotNull("Binder did not expose the production service", service.get());
                    final var control = awaitAuthenticatedControl(service, controller, directHits, proofDeadline);
                    assertDisabledNetwork(bounded(controlWorker, proofDeadline, () -> control.getConf("DisableNetwork")));
                    final String version = bounded(controlWorker, proofDeadline, () -> control.getInfo("version"));
                    assertNotNull("Native GETINFO version response absent", version);
                    assertFalse("Native GETINFO version response empty", version.trim().isEmpty());
                    assertEquals("Disabled native Tor must have no circuit", "0",
                            bounded(controlWorker, proofDeadline, () -> control.getInfo("status/circuit-established")));
                    assertDisabledNetwork(bounded(controlWorker, proofDeadline, () -> control.getConf("DisableNetwork")));
                    assertGateClosed(controller, directHits);
                    BoundedActivityAction.onActivity(viewer, activity -> {
                        assertFalse("Viewer unexpectedly finishing", activity.isFinishing());
                        assertEquals("Local archive must not expose an online Tor startup panel", View.GONE,
                                activity.findViewById(R.id.tor_connection_panel).getVisibility());
                        final WebView webView = activity.findViewById(R.id.activity_web_view);
                        assertFalse("Compatibility archive entry must keep scripts off",
                                webView.getSettings().getJavaScriptEnabled());
                        assertTrue("Unavailable Tor must retain browser network blocking",
                                webView.getSettings().getBlockNetworkLoads());
                    });
                    assertGateClosed(controller, directHits);
                    Log.i("PurlCompatibility", "nativeControlVersion=" + version.replace('\n', ' ').replace('\r', ' ')
                            + "; DisableNetwork=1; circuitEstablished=0; requestGateClosed=true; directHits=0"
                            + "; controllerState=" + controller.snapshot().state
                            + "; elapsedMs=" + (SystemClock.elapsedRealtime() - started));
                } finally {
                    // Normal finish before framework close's idle wait; no native stop/restart.
                    BoundedActivityAction.onActivity(viewer, activity -> activity.finish());
                }
            }
            assertGateClosed(controller, directHits);
        } finally {
            controlWorker.shutdownNow(); // Best effort; daemon/production binding live until process exit.
            if (observerBound) app.unbindService(observer);
            directField.set(null, previousClient);
            SharedPreferencesUtils.setAppUseTor(context, previousTor);
            SharedPreferencesUtils.setAppUseJavascript(context, previousScripts);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
            if (previousConfig == null) Files.deleteIfExists(torrc);
            else Files.write(torrc, previousConfig);
            // Production application binding deliberately remains until isolated process exit.
            // Restoring torrc bytes does not reconfigure/restart the still-disabled live engine.
        }
    }

    private static TorControlConnection awaitAuthenticatedControl(final AtomicReference<TorService> service,
                                                                  final TorController controller,
                                                                  final AtomicInteger directHits,
                                                                  final long deadline) {
        while (SystemClock.elapsedRealtime() < deadline) {
            assertGateClosed(controller, directHits);
            final var current = service.get();
            assertNotNull("Native service disconnected before proof", current);
            final var control = current.getTorControlConnection();
            // Library listener discovery follows authentication; object publication alone is insufficient.
            if (control != null && current.getSocksPort() >= 0) return control;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Real native authenticated control unavailable within 30 s");
    }

    private static void assertDisabledNetwork(final java.util.List<net.freehaven.tor.control.ConfigEntry> values) {
        assertNotNull("GETCONF DisableNetwork absent", values);
        assertEquals("GETCONF DisableNetwork must return exactly one value", 1, values.size());
        assertEquals("DisableNetwork", values.get(0).key());
        assertEquals("Native networking must stay disabled", "1", values.get(0).value());
    }

    private static void assertGateClosed(final TorController controller, final AtomicInteger directHits) {
        assertNotEquals("Disabled networking must never authorize Tor requests",
                TorController.State.READY, controller.snapshot().state);
        try {
            controller.requireReadyClient();
            fail("Disabled native networking produced a ready request client");
        } catch (IOException expected) { }
        assertEquals("Unavailable Tor must not use the direct adapter", 0, directHits.get());
    }

    private static long remaining(final long deadline) {
        final long remaining = deadline - SystemClock.elapsedRealtime();
        assertTrue("Native proof exceeded total 30 s deadline", remaining > 0);
        return remaining;
    }

    private static <T> T bounded(final ExecutorService worker, final long deadline,
                                 final Callable<T> command) throws Exception {
        final long timeout = Math.min(5_000, remaining(deadline));
        final var task = worker.submit(command);
        try {
            final T result = task.get(timeout, TimeUnit.MILLISECONDS);
            remaining(deadline); // Late replies cannot win a delayed test-thread timeout.
            return result;
        } catch (ExecutionException failure) {
            final var cause = failure.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof Exception) throw (Exception) cause;
            throw new AssertionError("Native control command failed", cause);
        } finally {
            if (!task.isDone()) task.cancel(true);
        }
    }
}
