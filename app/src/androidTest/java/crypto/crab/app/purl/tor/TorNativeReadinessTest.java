package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.torproject.jni.TorService;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import okhttp3.Request;

/** Isolated opt-in public-network readiness probe; never falls back to a direct request. */
@IsolatedTorProbe
public class TorNativeReadinessTest {
    @Test
    public void networkEnabledReadinessUsesDiscoveredEndpointAndSurvivesViewerLifecycle() throws Exception {
        assumeTrue("Isolated native readiness probe", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNativeReadiness")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse("Requires fresh process", TorActivity.isServiceRunning(context, TorService.class));
        final var torrc = TorService.getTorrc(context).toPath();
        final byte[] previousConfig = Files.exists(torrc) ? Files.readAllBytes(torrc) : null;
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var service = new AtomicReference<TorService>();
        final var bound = new CountDownLatch(1);
        final ServiceConnection observer = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                service.set(((TorService.LocalBinder) binder).getService());
                bound.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        boolean observerBound = false;
        final var controller = TorController.get(context);
        final TorController.Listener readinessObserver = snapshot -> { };
        // Force the library's auto-port path; no process may silently keep using 9050.
        try (var occupied = new ServerSocket(9050, 1, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}))) {
            Files.write(torrc, "DisableNetwork 0\n".getBytes(StandardCharsets.UTF_8));
            SharedPreferencesUtils.setAppUseTor(context, true);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            // Explicit diagnostic owner: local archive viewers do not start/observe Tor.
            controller.addListener(readinessObserver);
            controller.start();
            final long started = SystemClock.elapsedRealtime();
            // Local archive entry creates no page requests; the diagnostic owns bootstrap.
            try (var viewer = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
                awaitSettled(viewer, controller);
                Log.i("PurlNativeReady", "initialState=" + controller.snapshot().state
                        + "; failure=" + controller.snapshot().failure
                        + "; elapsedMs=" + (SystemClock.elapsedRealtime() - started));
                if (controller.snapshot().state == TorController.State.FAILED
                        && controller.snapshot().failure == TorController.Failure.TIMEOUT) {
                    // One explicit recheck, equivalent to the accepted Retry action; no navigation.
                    viewer.onActivity(activity -> controller.retry());
                    awaitSettled(viewer, controller);
                    Log.i("PurlNativeReady", "explicitRetryState=" + controller.snapshot().state
                            + "; failure=" + controller.snapshot().failure);
                }
                assertEquals("Network-enabled circuit readiness was not established",
                        TorController.State.READY, controller.snapshot().state);
                var client = controller.requireReadyClient();
                assertNotNull(client.proxy());
                assertEquals(Proxy.Type.SOCKS, client.proxy().type());
                var endpoint = (InetSocketAddress) client.proxy().address();
                assertTrue(endpoint.getAddress().isLoopbackAddress());
                assertNotEquals("Occupied default port must not be used", 9050, endpoint.getPort());
                Log.i("PurlNativeReady", "verified=true; discoveredPort=" + endpoint.getPort()
                        + "; sdk=" + Build.VERSION.SDK_INT + "; abi=" + Build.SUPPORTED_ABIS[0]);
                viewer.onActivity(activity -> {
                    final var webViewPackage = WebView.getCurrentWebViewPackage();
                    Log.i("PurlNativeReady", "webView=" + (webViewPackage == null
                            ? "unavailable" : webViewPackage.versionName));
                });
                // Fixed public diagnostic only; consume but never log returned exit address/body.
                try (var response = client.newBuilder().callTimeout(45, TimeUnit.SECONDS).build()
                        .newCall(new Request.Builder().url("https://check.torproject.org/api/ip").build()).execute()) {
                    assertTrue("Tor check endpoint failed", response.isSuccessful());
                    final var result = new JSONObject(response.peekBody(65536).string());
                    assertTrue("Diagnostic endpoint did not recognize Tor", result.getBoolean("IsTor"));
                    Log.i("PurlNativeReady", "torCheckRecognized=true");
                }
                observerBound = context.getApplicationContext().bindService(
                        new Intent(context, TorService.class), observer, Context.BIND_AUTO_CREATE);
                assertTrue(observerBound);
                assertTrue("Native observer did not bind", bound.await(5, TimeUnit.SECONDS));
                configureNetwork(service.get(), false);
                final long lossDeadline = SystemClock.elapsedRealtime() + 15_000;
                while (controller.snapshot().state == TorController.State.READY
                        && SystemClock.elapsedRealtime() < lossDeadline) SystemClock.sleep(100);
                assertEquals("DisableNetwork must close the request gate",
                        TorController.State.FAILED, controller.snapshot().state);
                try {
                    controller.requireReadyClient();
                    fail("DisableNetwork yielded a ready client");
                } catch (java.io.IOException expected) { }
                configureNetwork(service.get(), true);
                SystemClock.sleep(1000);
                assertEquals("Native recovery must wait for explicit Retry",
                        TorController.State.FAILED, controller.snapshot().state);
                viewer.onActivity(activity -> controller.retry());
                awaitSettled(viewer, controller);
                assertEquals("Explicit Retry did not recover native readiness",
                        TorController.State.READY, controller.snapshot().state);
                client = controller.requireReadyClient();
                try (var response = client.newBuilder().callTimeout(45, TimeUnit.SECONDS).build()
                        .newCall(new Request.Builder().url("https://check.torproject.org/api/ip").build()).execute()) {
                    assertTrue(response.isSuccessful());
                    assertTrue(new JSONObject(response.peekBody(65536).string()).getBoolean("IsTor"));
                }
                Log.i("PurlNativeReady", "controlledDisableBlocked=true; explicitRetryRecovered=true; recoveredTorCheck=true");
                viewer.recreate();
                awaitSettled(viewer, controller);
                assertEquals(TorController.State.READY, controller.snapshot().state);
                assertSame("Lifecycle must retain the verified proxy client", client, controller.requireReadyClient());
            }
            try (var reopened = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
                awaitSettled(reopened, controller);
                assertEquals(TorController.State.READY, controller.snapshot().state);
                assertNotNull(controller.requireReadyClient());
            }
            Log.i("PurlNativeReady", "lifecycle=true; totalMs=" + (SystemClock.elapsedRealtime() - started));
        } finally {
            controller.removeListener(readinessObserver);
            if (observerBound) context.getApplicationContext().unbindService(observer);
            SharedPreferencesUtils.setAppUseTor(context, previousTor);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
            if (previousConfig == null) Files.deleteIfExists(torrc);
            else Files.write(torrc, previousConfig);
            // Keep production binding until the isolated instrumentation process ends.
        }
    }

    private static void configureNetwork(TorService service, boolean enabled) throws Exception {
        // Sequential bounded fixture commands; production probes retain their independent deadline.
        final var task = new FutureTask<Void>(() -> {
            service.getTorControlConnection().setConf("DisableNetwork", enabled ? "0" : "1");
            return null;
        });
        final var thread = new Thread(task, "purl-native-fixture-control");
        thread.setDaemon(true);
        thread.start();
        try { task.get(5, TimeUnit.SECONDS); }
        finally { if (!task.isDone()) task.cancel(true); }
    }

    private static void awaitSettled(ActivityScenario<WebActivity> viewer, TorController controller) {
        final long deadline = SystemClock.elapsedRealtime() + 110_000;
        while (controller.snapshot().state == TorController.State.STARTING
                && SystemClock.elapsedRealtime() < deadline) {
            viewer.onActivity(activity -> assertFalse("Viewer became unresponsive", activity.isFinishing()));
            SystemClock.sleep(200);
        }
    }
}
