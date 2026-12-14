package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Display;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Actual Android multi-display lifecycle; not simulated callbacks or all-device coverage. */
@IsolatedTorProbe
public final class I2pSharedOwnersDeviceTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";

    @Test public void realVisibleOwnersShareRejoinAndStopWithoutReplay() throws Exception {
        Assume.assumeTrue("Explicit disposable shared-owner check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pSharedOwners")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertEquals("Only the disposable emulator may create the test display", "ranchu", android.os.Build.HARDWARE);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertTrue(context.getPackageManager().hasSystemFeature(
                android.content.pm.PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS));
        I2pRunAdmission.requireAvailable();
        final var previous = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE,
                I2pLifetimeDeviceTest.main(() -> previous.owner.snapshot().retirement));
        final var key = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1/router.keys.dat");
        final byte[] before = Files.isRegularFile(key) ? I2pLifetimeDeviceTest.boundedIdentity(key) : null;
        final byte[] acceptedNames;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var state = names.refresh();
            if (state.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        names.commitAccepted(names.prepare(state, java.util.List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, state.status);
            final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
            acceptedNames = I2pNamingCodec.encode(current.snapshot);
        }
        final var preferences = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final var frames = new AtomicInteger();
        final var frameThread = new HandlerThread("purl-test-owned-display"); frameThread.start();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final var images = ImageReader.newInstance(720, 1280, PixelFormat.RGBA_8888, 2)) {
            try {
            images.setOnImageAvailableListener(reader -> {
                try (final var image = reader.acquireLatestImage()) { if (image != null) frames.incrementAndGet(); }
            }, new Handler(frameThread.getLooper()));
            final var manager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            assertNotNull(manager);
            final android.hardware.display.VirtualDisplay display;
            final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            // AOSP API36 VIRTUAL_DISPLAY_FLAG_TRUSTED (system/test API). Ordinary
            // pURL does not allow embedding on untrusted displays. Create only
            // this owned fixture with shell permission, then drop it before any
            // app launch/admission/router operation. No mirroring/secure capture.
            automation.adoptShellPermissionIdentity("android.permission.ADD_TRUSTED_DISPLAY");
            try {
                display = manager.createVirtualDisplay("pURL owned functional display", 720, 1280, 280,
                        images.getSurface(), DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                                | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION | (1 << 10));
            } finally { automation.dropShellPermissionIdentity(); }
            assertNotNull("Actual owned display required", display);
            try {
                assertEquals("No privileged app identity during the functional check",
                        android.content.pm.PackageManager.PERMISSION_DENIED,
                        context.checkSelfPermission("android.permission.ADD_TRUSTED_DISPLAY"));
                final var secondIntent = intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                final int displayId = display.getDisplay().getDisplayId();
                assertNotEquals(Display.DEFAULT_DISPLAY, displayId);
                final var activities = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                assertNotNull(activities);
                assertTrue("Ordinary post-drop trusted-display launch admission",
                        activities.isActivityStartAllowedOnDisplay(context, displayId, secondIntent));
                try (final ActivityScenario<I2pVisitActivity> first = ActivityScenario.launch(intent(context));
                     final var closeFirst = BoundedActivityAction.finishBeforeClose(first)) {
                    I2pBrowsingDeviceTest.await(first, a -> I2pController.get().startRefusal(a,
                            I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Default-display admission");
                    I2pBrowsingDeviceTest.awaitStart(first);
                    final var original = new AtomicReference<I2pController.Preparation>();
                    final var firstRoute = new AtomicReference<I2pController.RendererRoute>();
                    final var firstActivity = new AtomicReference<I2pVisitActivity>();
                    final var identity = new AtomicReference<byte[]>();
                    BoundedActivityAction.onActivity(first, a -> {
                        assertEquals(Display.DEFAULT_DISPLAY, a.getDisplay().getDisplayId()); firstActivity.set(a);
                    });
                    try (final ActivityScenario<I2pVisitActivity> second = ActivityScenario.launch(secondIntent,
                            ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle());
                         final var closeSecond = BoundedActivityAction.finishBeforeClose(second)) {
                        final var secondActivity = new AtomicReference<I2pVisitActivity>();
                        I2pBrowsingDeviceTest.await(second, a -> {
                            assertEquals(displayId, a.getDisplay().getDisplayId()); secondActivity.set(a);
                            return I2pController.get().startRefusal(a, I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE;
                        }, 15000, "Owned-display admission");
                        I2pBrowsingDeviceTest.awaitStart(second);
                        assertNotSame(firstActivity.get(), secondActivity.get());
                        final var controller = I2pLifetimeDeviceTest.main(I2pController::get);
                        final var observations = (java.util.concurrent.Executor) I2pBrowsingDeviceTest.field(controller, "observations");
                        final var namesWorker = (java.util.concurrent.Executor) I2pBrowsingDeviceTest.field(
                                AndroidI2pNamingSession.get(context), "worker");
                        // Scheduling holds belong only to this fixture; original executors and real
                        // namespace/naming reads remain. No fabricated router/readiness observations.
                        final boolean fresh = !Files.exists(key.getParent());
                        requestConfirmation(first);
                        requestConfirmation(second);
                        try (final var identityHold = new ExecutorHold(observations);
                             final var namingHold = new ExecutorHold(namesWorker)) {
                            confirmOnly(first, fresh);
                            BoundedActivityAction.onActivity(first, a -> {
                                assertTrue("Shared admission claimed before identity completion",
                                        (Boolean) I2pBrowsingDeviceTest.field(controller, "namingRead"));
                                assertNull(I2pBrowsingDeviceTest.preparation(a)); empty(a);
                            });
                            confirmOnly(second, fresh); refusedConcurrent(second);
                            assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(controller, "active")));
                            identityHold.release();
                            I2pBrowsingDeviceTest.await(first, a -> {
                                final var read = I2pBrowsingDeviceTest.field(controller, "namingObservation");
                                if (read == null) return false;
                                final var editor = (I2pNamingSession.Editor) I2pBrowsingDeviceTest.field(read, "editor");
                                return editor != null && editor.view().phase == I2pNamingSession.Phase.READING;
                            }, 10000, "Actual naming read is queued on its held original worker");
                            // The held editor invalidates the displayed naming observation.
                            BoundedActivityAction.onActivity(second, a -> {
                                assertTrue(AndroidI2pNamingSession.get(a).isBusy());
                                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
                                assertNotNull(I2pBrowsingDeviceTest.field(a, "namingCheck"));
                                assertFalse(a.findViewById(R.id.i2p_visit_start).isEnabled());
                            });
                            I2pBrowsingDeviceTest.await(second, a -> {
                                noGrant(a);
                                return I2pBrowsingDeviceTest.offers(a, R.string.i2p_names_refresh)
                                        && a.getString(R.string.i2p_addresses_busy).contentEquals(
                                        a.<TextView>findViewById(R.id.viewer_route_reason).getText());
                            }, 8000, "Busy naming worker offers Refresh without Start authority");
                            assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(controller, "active")));
                            namingHold.release();
                            I2pBrowsingDeviceTest.await(first, a -> {
                                final var value = I2pBrowsingDeviceTest.preparation(a);
                                if (value == null) return false;
                                assertNull(value.owner.snapshot().cause);
                                assertFalse("Join must precede route readiness", value.engineReadyObserved);
                                original.set(value); return true;
                            }, 15000, "One real active preparation after local read completion");
                            BoundedActivityAction.onActivity(second, a -> {
                                noGrant(a);
                                assertTrue(I2pBrowsingDeviceTest.offers(a, R.string.i2p_names_refresh));
                                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
                            });
                            join(second);
                            BoundedActivityAction.onActivity(second, a -> {
                                assertSame("Explicit join during active preparation", original.get(), I2pBrowsingDeviceTest.preparation(a));
                                empty(a);
                            });
                        }
                        I2pBrowsingDeviceTest.awaitReady(first, 10 * 60 * 1000L);
                        I2pBrowsingDeviceTest.awaitReady(second, 15000);
                        BoundedActivityAction.onActivity(first, a -> {
                            assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                            firstRoute.set(route(a)); assertTrue(firstRoute.get().isCurrent()); empty(a);
                        });
                        identity.set(I2pLifetimeDeviceTest.boundedIdentity(key));
                        if (before != null) assertArrayEquals(before, identity.get());
                        final var secondRoute = new AtomicReference<I2pController.RendererRoute>();
                        BoundedActivityAction.onActivity(second, a -> {
                            assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                            assertEquals(Display.STATE_ON, display.getDisplay().getState());
                            final var facts = (AndroidI2pParentAdmission) I2pBrowsingDeviceTest.field(I2pController.get(), "parentFacts");
                            assertTrue(facts.isVisibleActivity(firstActivity.get())); assertTrue(facts.isVisibleActivity(a));
                            secondRoute.set(route(a)); assertTrue(secondRoute.get().isCurrent());
                            assertTrue(firstRoute.get().isCurrent()); empty(a);
                        });
                        final var instrumentation = InstrumentationRegistry.getInstrumentation();
                        final var monitor = instrumentation.addMonitor(
                                crypto.crab.app.purl.ui.SettingsActivity.class.getName(), null, false);
                        final var cover = new AtomicReference<android.app.Activity>();
                        try {
                            // ActivityScenario's generic stop driver targets the focused
                            // display in this setup. Use a genuine in-app navigation on
                            // this viewer's own display, without lifecycle injection.
                            BoundedActivityAction.onActivity(first, a -> a.startActivity(
                                    new Intent(a, crypto.crab.app.purl.ui.SettingsActivity.class),
                                    ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()));
                            cover.set(instrumentation.waitForMonitorWithTimeout(monitor, 5000));
                            assertNotNull("Actual in-app covering Activity", cover.get());
                            I2pLifetimeDeviceTest.main(() -> {
                                assertEquals(Display.DEFAULT_DISPLAY, cover.get().getDisplay().getDisplayId());
                                assertFalse(cover.get().isFinishing()); return null;
                            });
                            awaitState(first, Lifecycle.State.CREATED);
                            I2pBrowsingDeviceTest.await(second, a -> {
                                assertNull(original.get().owner.snapshot().cause);
                                assertEquals(I2pGenerationOwner.Retirement.ACTIVE, original.get().owner.snapshot().retirement);
                                assertTrue(secondRoute.get().isCurrent()); empty(a);
                                return !firstRoute.get().isCurrent();
                            }, 15000, "Remaining visible owner keeps the original generation");
                            I2pLifetimeDeviceTest.main(() -> { cover.get().finish(); return null; });
                            awaitState(first, Lifecycle.State.RESUMED);
                        } finally {
                            instrumentation.removeMonitor(monitor);
                            if (cover.get() != null)
                                I2pLifetimeDeviceTest.main(() -> { cover.get().finish(); return null; });
                        }
                        I2pBrowsingDeviceTest.await(first, a -> {
                            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                            assertNull(I2pBrowsingDeviceTest.preparation(a));
                            assertNull(route(a)); empty(a);
                            return a.findViewById(R.id.i2p_visit_start).isEnabled();
                        }, 15000, "Returned owner requires fresh explicit join");
                        // A new viewer must join on its very first Start.
                        try (final ActivityScenario<I2pVisitActivity> freshViewer = ActivityScenario.launch(intent(context)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
                                ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
                             final var closeFresh = BoundedActivityAction.finishBeforeClose(freshViewer)) {
                            join(freshViewer);
                            I2pBrowsingDeviceTest.awaitReady(freshViewer, 15000);
                            BoundedActivityAction.onActivity(freshViewer, a -> {
                                assertNotSame(firstActivity.get(), a);
                                assertNotSame(secondActivity.get(), a);
                                assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                                assertTrue(route(a).isCurrent());
                                assertTrue(secondRoute.get().isCurrent());
                                empty(a);
                            });
                        }
                        awaitState(first, Lifecycle.State.RESUMED);
                        // Losing visibility retired the first renderer. The returning owner
                        // gets a new one only after explicitly joining the live generation.
                        I2pBrowsingDeviceTest.awaitStartControl(first);
                        BoundedActivityAction.onActivity(first, a -> {
                            assertFalse(firstRoute.get().isCurrent());
                            assertTrue(secondRoute.get().isCurrent());
                            assertNull(original.get().owner.snapshot().cause);
                        });
                        confirmJoin(first);
                        I2pBrowsingDeviceTest.awaitReady(first, 15000);
                        BoundedActivityAction.onActivity(first, a -> {
                            assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                            assertTrue(route(a).isCurrent()); assertNotSame(firstRoute.get(), route(a));
                            assertTrue(secondRoute.get().isCurrent()); empty(a);
                            final var confirmation = I2pBrowsingDeviceTest.stopDecision(a);
                            assertEquals(a.getString(R.string.i2p_visit_stop_shared),
                                    ((TextView) confirmation.findViewById(android.R.id.message)).getText().toString());
                            confirmation.findViewById(R.id.i2p_connection_confirm_stop).performClick();
                        });
                        I2pBrowsingDeviceTest.awaitRetired(first);
                        assertFalse(secondRoute.get().isCurrent()); assertFalse(firstRoute.get().isCurrent());
                        assertTrue(I2pLifetimeDeviceTest.main(() -> {
                            final var p = original.get();
                            return p.binderDead.get() && p.processAbsent && p.namingReleased && p.retiredWriter != null && p.renderers.isEmpty();
                        }));
                        assertTrue(I2pProcessIdentity.retired(original.get().workerIdentity));
                        assertTrue("Actual display produced frames without secure-content capture", frames.get() > 0);
                        assertArrayEquals(identity.get(), I2pLifetimeDeviceTest.boundedIdentity(key));
                    }
                }
            } finally { display.release(); }
            } finally {
                images.setOnImageAvailableListener(null, null);
                frameThread.quitSafely(); frameThread.join(2000);
                assertFalse("Display callbacks finish before ImageReader closes", frameThread.isAlive());
            }
        } finally {
            try {
                frameThread.quitSafely(); frameThread.join(2000); assertFalse(frameThread.isAlive());
                I2pLifetimeDeviceTest.awaitControllerRetirement(previous);
                try (final var names = AndroidI2pNamingFiles.open(context)) {
                    final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
                    assertArrayEquals("Accepted naming authority is preserved", acceptedNames, I2pNamingCodec.encode(current.snapshot));
                }
            }
            finally {
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                if (!preferences.containsKey("APP_USE_JS"))
                    assertTrue(SharedPreferencesUtils.getSharedPreferences(context).edit().remove("APP_USE_JS").commit());
                assertEquals(preferences, SharedPreferencesUtils.getSharedPreferences(context).getAll());
            }
        }
    }
    private static void noGrant(I2pVisitActivity a) {
        assertNull(I2pBrowsingDeviceTest.field(a, "confirmation"));
        assertNull(I2pBrowsingDeviceTest.field(a, "initialOpen"));
        assertEquals(-1L, I2pBrowsingDeviceTest.field(a, "initialOpenAcceptedAt"));
        assertNull(I2pBrowsingDeviceTest.preparation(a));
        assertNull(route(a));
        assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
        empty(a);
    }

    private static void join(ActivityScenario<I2pVisitActivity> scenario) {
        I2pBrowsingDeviceTest.awaitStart(scenario);
        confirmJoin(scenario);
    }

    private static void confirmJoin(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, I2pSharedOwnersDeviceTest::noGrant);
        requestConfirmation(scenario);
        BoundedActivityAction.onActivity(scenario, a -> {
            final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(a, "confirmation");
            StartChoiceChecks.plain(dialog, R.string.i2p_visit_start_confirm);
            I2pBrowsingDeviceTest.consent(dialog, false);
            assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
            assertNotNull(I2pBrowsingDeviceTest.preparation(a));
            empty(a);
        });
    }

    private static void requestConfirmation(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, a -> {
            assertTrue("Losing owner can explicitly retry", a.findViewById(R.id.i2p_visit_start).isEnabled());
            a.findViewById(R.id.i2p_visit_start).performClick();
        });
        I2pBrowsingDeviceTest.awaitConfirmation(scenario);
    }
    private static void confirmOnly(ActivityScenario<I2pVisitActivity> scenario, boolean create) {
        BoundedActivityAction.onActivity(scenario, a -> {
            final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(a, "confirmation"); assertNotNull(dialog);
            I2pBrowsingDeviceTest.consent(dialog, create);
            StartChoiceChecks.selectPlain(dialog, R.string.i2p_visit_start_confirm);
            assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
    }
    private static void refusedConcurrent(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, a -> {
            assertEquals(a.getString(R.string.i2p_visit_conflict),
                    ((TextView) a.findViewById(R.id.viewer_route_reason)).getText().toString());
            assertTrue(a.findViewById(R.id.i2p_visit_start).isEnabled());
            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
            assertNull(I2pBrowsingDeviceTest.preparation(a)); empty(a);
        });
    }
    private static final class ExecutorHold implements AutoCloseable {
        private final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        private final java.util.concurrent.CountDownLatch finished = new java.util.concurrent.CountDownLatch(1);
        private final java.util.concurrent.atomic.AtomicBoolean timedOut = new java.util.concurrent.atomic.AtomicBoolean();
        ExecutorHold(java.util.concurrent.Executor executor) throws Exception {
            final var entered = new java.util.concurrent.CountDownLatch(1);
            executor.execute(() -> {
                entered.countDown();
                try { if (!release.await(30, java.util.concurrent.TimeUnit.SECONDS)) timedOut.set(true); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); timedOut.set(true); }
                finally { finished.countDown(); }
            });
            assertTrue("Original worker holds a bounded test job", entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
        }
        void release() { release.countDown(); }
        @Override public void close() throws Exception {
            release(); assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS));
            assertFalse("Scheduling hold must not expire", timedOut.get());
        }
    }
    private static Intent intent(Context context) {
        return new Intent(context, I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL);
    }
    private static void awaitState(ActivityScenario<I2pVisitActivity> scenario, Lifecycle.State expected) {
        final long limit = android.os.SystemClock.elapsedRealtime() + 5000;
        while (scenario.getState() != expected && android.os.SystemClock.elapsedRealtime() < limit)
            android.os.SystemClock.sleep(25);
        assertEquals("Actual Android lifecycle state on the selected display", expected, scenario.getState());
    }
    private static I2pController.RendererRoute route(I2pVisitActivity activity) {
        return activity.i2pRendererRoute(activity.findViewById(R.id.activity_web_view));
    }
    private static void empty(I2pVisitActivity activity) {
        assertEquals("No page replay", "0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
        final WebView view = activity.findViewById(R.id.activity_web_view);
        assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
    }
}
