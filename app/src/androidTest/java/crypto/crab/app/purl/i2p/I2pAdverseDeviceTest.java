package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Device-wide events are permitted only in the runner's disposable qemu cell. */
@IsolatedTorProbe
public final class I2pAdverseDeviceTest {
    @Test public void screenOffRetiresOriginalGenerationWithoutReturnReplay() throws Exception { exercise(false); }
    @Test public void networkLossAndReplacementRetireOriginalGenerationWithoutReplay() throws Exception { exercise(true); }

    private static void exercise(boolean network) throws Exception {
        Assume.assumeTrue("Explicit disposable-emulator profile required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pAdverse")));
        // All identity checks precede every global command, including cleanup commands.
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(36, Build.VERSION.SDK_INT); assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertTrue(Process.is64Bit()); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        assertEquals("1", shell("getprop ro.kernel.qemu").trim());
        final var keyguard = context.getSystemService(KeyguardManager.class);
        assertNotNull(keyguard); assertFalse("No secure lock is altered", keyguard.isKeyguardSecure());
        assertEquals("1", shell("settings get global wifi_on").trim());
        final var power = context.getSystemService(PowerManager.class); assertNotNull(power); assertTrue(power.isInteractive());
        final var connectivity = context.getSystemService(ConnectivityManager.class); assertNotNull(connectivity);
        final var beforeNetwork = connectivity.getActiveNetwork(); assertNotNull(beforeNetwork);
        final var caps = connectivity.getNetworkCapabilities(beforeNetwork); assertNotNull(caps);
        assertTrue(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
        final var previous = main(() -> (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE, main(() -> previous.owner.snapshot().retirement));
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final byte[] prior = Files.isRegularFile(key) ? Files.readAllBytes(key) : null;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var accepted = names.refresh();
            if (accepted.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, names.commitAccepted(names.prepare(accepted, java.util.List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, accepted.status);
        }
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final var owned = new AtomicReference<I2pController.Preparation>();
        boolean eventAttempted = false;
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,
                        "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/en/"));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, activity -> I2pController.get().startRefusal(activity,
                    I2pVisitDestination.parse("http://" + "a".repeat(52) + ".b32.i2p/")) == I2pController.StartRefusal.NONE,
                    15000, "Actual unmetered foreground admission");
            I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
            I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
            final var route = new AtomicReference<I2pController.RendererRoute>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                owned.set(I2pBrowsingDeviceTest.preparation(activity));
                route.set(activity.i2pRendererRoute(activity.findViewById(R.id.activity_web_view)));
                assertTrue(route.get().isCurrent());
                assertEquals("No page is authorized", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
            });
            final byte[] identity = Files.readAllBytes(key);
            if (prior != null) assertArrayEquals(prior, identity);
            assertEquals(beforeNetwork, owned.get().network);
            eventAttempted = true;
            shell(network ? "svc wifi disable" : "input keyevent 223");
            await(() -> network ? !beforeNetwork.equals(connectivity.getActiveNetwork()) : !power.isInteractive(),
                    15000, "Actual Android event");
            retired(owned.get()); assertFalse(route.get().isCurrent());
            final var cause = main(() -> owned.get().owner.snapshot().cause);
            if (network) assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, cause);
            else assertTrue("Screen/lifecycle first-winner is recorded", cause == I2pGenerationOwner.Cause.LOCKED
                    || cause == I2pGenerationOwner.Cause.BACKGROUND);
            final var status = new android.os.Bundle(); status.putString("i2p_adverse_cause", cause.name());
            status.putInt("i2p_original_worker_pid", owned.get().workerIdentity.pid);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
            restore(network);
            if (network) await(() -> {
                final var replacement = connectivity.getActiveNetwork();
                final var replacementCaps = connectivity.getNetworkCapabilities(replacement);
                return replacement != null && !beforeNetwork.equals(replacement) && replacementCaps != null
                        && replacementCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }, 30000, "Actual replacement Wi-Fi network");
            else await(power::isInteractive, 15000, "Actual screen return");
            I2pBrowsingDeviceTest.await(scenario, activity -> {
                assertSame("Event recovery cannot create a generation", owned.get(), I2pBrowsingDeviceTest.preparation(activity));
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals("Return never loads", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                final WebView view = activity.findViewById(R.id.activity_web_view);
                assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
                return activity.findViewById(R.id.i2p_visit_start).isEnabled();
            }, 15000, "Explicit Start remains required after recovery");
            assertArrayEquals(identity, Files.readAllBytes(key));
        } finally {
            try {
                if (eventAttempted) restore(network);
                if (owned.get() != null) retired(owned.get());
                if (prior != null) assertArrayEquals(prior, Files.readAllBytes(key));
            } finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); }
        }
    }
    private static void restore(boolean network) throws Exception {
        if (network) shell("svc wifi enable");
        else { shell("input keyevent 224"); shell("wm dismiss-keyguard"); }
    }
    static void retired(I2pController.Preparation p) throws Exception {
        await(() -> main(() -> {
            final var state = p.owner.snapshot();
            assertNotEquals("Unproved retirement remains failure", I2pGenerationOwner.Retirement.BLOCKED, state.retirement);
            return state.retirement == I2pGenerationOwner.Retirement.COMPLETE;
        }), 30000, "Original generation retirement");
        assertTrue(main(() -> p.binderDead.get() && p.processAbsent && p.namingReleased
                && p.retiredWriter != null && p.renderers.isEmpty()));
        assertTrue(I2pProcessIdentity.retired(p.workerIdentity));
    }
    private static void await(Callable<Boolean> condition, long ms, String message) throws Exception {
        final long until = SystemClock.elapsedRealtime() + ms;
        do { if (condition.call()) return; SystemClock.sleep(50); } while (SystemClock.elapsedRealtime() < until);
        fail(message);
    }
    private static String shell(String command) throws Exception {
        try (final var fd = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
             final var input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)) {
            final var bytes = crypto.crab.app.purl.DeviceTestInput.readBounded(input,8192); assertTrue(bytes.length <= 8192);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
    private static <T> T main(Callable<T> action) throws Exception {
        final var task = new FutureTask<T>(action); final var handler = new android.os.Handler(android.os.Looper.getMainLooper());
        assertTrue(handler.post(task));
        try { return task.get(2, TimeUnit.SECONDS); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }
}
