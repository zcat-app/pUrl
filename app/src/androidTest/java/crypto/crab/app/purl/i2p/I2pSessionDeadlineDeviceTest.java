package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Natural fixed-clock functional expiry, without shortened deadlines or traffic generation. */
@IsolatedTorProbe
public final class I2pSessionDeadlineDeviceTest {
    @Test public void naturalSessionExpiryRetiresWorkerWhileParentMainIsUnavailable() throws Exception {
        Assume.assumeTrue("Explicit natural session-expiry check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pSessionDeadline")));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.VERSION.SDK_INT >= 29);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        I2pRunAdmission.requireAvailable();
        final var previous = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE,
                I2pLifetimeDeviceTest.main(() -> previous.owner.snapshot().retirement));
        final var key = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1/router.keys.dat");
        assertTrue("Existing accepted router identity required", Files.isRegularFile(key));
        final byte[] identity = I2pLifetimeDeviceTest.boundedIdentity(key);
        final byte[] acceptedNames;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
            acceptedNames = I2pNamingCodec.encode(current.snapshot);
        }
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final String url = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(url)) == I2pController.StartRefusal.NONE, 15000, "Actual foreground/unmetered admission");
            I2pBrowsingDeviceTest.start(scenario, false);
            I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
            final var original = new AtomicReference<I2pController.Preparation>();
            final var route = new AtomicReference<I2pController.RendererRoute>();
            final long expiry = I2pLifetimeDeviceTest.main(() -> {
                final var p = (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active");
                assertNotNull(p); original.set(p);
                final var state = p.owner.snapshot(); assertNotNull(state.firstReady);
                return Math.min(Math.addExact(p.confirmedStart, 2400000L),
                        Math.addExact(I2pPreparationProtocol.firstReadyAt(state.firstReady), 1800000L));
            });
            BoundedActivityAction.onActivity(scenario, a -> {
                route.set(a.i2pRendererRoute(a.findViewById(R.id.activity_web_view)));
                assertNotNull(route.get()); assertTrue(route.get().isCurrent()); empty(a);
            });
            final var p = original.get(); assertNotNull(p.binder); assertNotNull(p.workerIdentity);
            assertTrue("The ordinary thirty-minute interval was not shortened",
                    expiry - SystemClock.elapsedRealtime() > 1790000L);
            final var startStatus = new android.os.Bundle();
            startStatus.putString("i2p_deadline_phase", "natural-session-wait");
            startStatus.putInt("sdk", android.os.Build.VERSION.SDK_INT);
            startStatus.putString("abi", android.os.Build.SUPPORTED_ABIS[0]);
            startStatus.putLong("expiry_elapsed_ms", expiry);
            startStatus.putString("webview", WebView.getCurrentWebViewPackage().versionName);
            instrumentation.sendStatus(2, startStatus);
            final var fiveMinuteNotice = new AtomicBoolean(); final var oneMinuteNotice = new AtomicBoolean();
            // No Load, traffic producer, timer reset or clock mutation. Observe
            // current admission while the unchanged production interval elapses.
            while (SystemClock.elapsedRealtime() < expiry - 1000) {
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertSame(p, I2pBrowsingDeviceTest.preparation(a));
                    assertNull(p.owner.snapshot().cause); assertTrue(route.get().isCurrent());
                    assertTrue(p.binder.isBinderAlive()); assertTrue(p.firstReadySent); empty(a);
                    final long remaining = expiry - SystemClock.elapsedRealtime();
                    if (remaining < 290000 && remaining > 70000) {
                        assertEquals(a.getString(R.string.i2p_visit_five_minutes),
                                ((TextView) a.findViewById(R.id.i2p_visit_notice)).getText().toString());
                        fiveMinuteNotice.set(true);
                    }
                    if (remaining < 50000 && remaining > 5000) {
                        assertEquals(a.getString(R.string.i2p_visit_one_minute),
                                ((TextView) a.findViewById(R.id.i2p_visit_notice)).getText().toString());
                        oneMinuteNotice.set(true);
                    }
                });
                SystemClock.sleep(Math.min(5000, Math.max(1, expiry - 1000 - SystemClock.elapsedRealtime())));
            }
            assertTrue("Actual five-minute notice observed", fiveMinuteNotice.get());
            assertTrue("Actual one-minute notice observed", oneMinuteNotice.get());
            final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
            final var heldTooLong = new AtomicBoolean(); final var interrupted = new AtomicBoolean();
            final var handler = new Handler(Looper.getMainLooper());
            final Runnable holdMain = () -> {
                entered.countDown();
                try { if (!release.await(3, TimeUnit.SECONDS)) heldTooLong.set(true); }
                catch (InterruptedException stopped) { interrupted.set(true); Thread.currentThread().interrupt(); }
            };
            long observedRetirement = -1;
            try {
                assertTrue(handler.post(holdMain)); assertTrue(entered.await(500, TimeUnit.MILLISECONDS));
                assertTrue("Parent main held before the actual ceiling", SystemClock.elapsedRealtime() < expiry);
                // Deliberately do not call owner/controller/renderer state or
                // send Stop here. Only original Binder and kernel facts are read.
                while (SystemClock.elapsedRealtime() < expiry + 1500) {
                    final boolean dead = !p.binder.isBinderAlive();
                    final boolean retired = I2pProcessIdentity.retired(p.workerIdentity);
                    final long at = SystemClock.elapsedRealtime();
                    if (at < expiry) assertFalse("No premature private retirement", dead || retired);
                    if (dead && retired) { observedRetirement = at; break; }
                    SystemClock.sleep(10);
                }
                assertTrue("Private deadline retirement occurs while main cannot dispatch Stop", observedRetirement >= expiry);
            } finally { release.countDown(); handler.removeCallbacks(holdMain); }
            I2pLifetimeDeviceTest.main(() -> null);
            assertFalse("Main hold is bounded below the ANR threshold", heldTooLong.get()); assertFalse(interrupted.get());
            I2pBrowsingDeviceTest.awaitRetired(scenario);
            assertTrue(I2pLifetimeDeviceTest.main(() -> p.binderDead.get() && p.processAbsent && p.namingReleased
                    && p.retiredWriter != null && p.renderers.isEmpty()));
            assertEquals(I2pGenerationDeadlines.Reason.SESSION_LIMIT,
                    I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().deadlines.reason));
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.i2p_visit_session_limit),
                        ((TextView) a.findViewById(R.id.viewer_route_reason)).getText().toString());
                assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                assertTrue(a.findViewById(R.id.i2p_visit_start).isEnabled()); empty(a);
                // A new Start still requires its own confirmation; Cancel does
                // not create a replacement generation or replay any request.
                a.findViewById(R.id.i2p_visit_start).performClick();
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(a, "confirmation"); assertNotNull(dialog);
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
                assertSame(p, I2pBrowsingDeviceTest.preparation(a)); empty(a);
            });
            assertFalse(route.get().isCurrent());
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
            final var endStatus = new android.os.Bundle(); endStatus.putString("i2p_deadline_phase", "verified-retirement");
            endStatus.putLong("expiry_elapsed_ms", expiry); endStatus.putLong("retired_elapsed_ms", observedRetirement);
            instrumentation.sendStatus(2, endStatus);
        } finally {
            try {
                I2pLifetimeDeviceTest.awaitControllerRetirement(previous);
                assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
                try (final var names = AndroidI2pNamingFiles.open(context)) {
                    final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
                    assertArrayEquals(acceptedNames, I2pNamingCodec.encode(current.snapshot));
                }
            } finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); }
        }
    }
    private static void empty(I2pVisitActivity a) {
        assertEquals("No automatic page request", "0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
        final WebView view = a.findViewById(R.id.activity_web_view);
        assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
    }
}
