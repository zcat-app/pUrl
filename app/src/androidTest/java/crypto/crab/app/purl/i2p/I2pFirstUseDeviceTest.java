package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Disposable ordinary-package first-use consent and shared native-registry recovery. */
@IsolatedTorProbe
public final class I2pFirstUseDeviceTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";

    @Test public void uncheckedFirstUseRefusesWithoutOwnershipAndAllowsExplicitRecovery() throws Exception {
        Assume.assumeTrue("Explicit disposable first-use check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlI2pFirstUse")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertEquals("Never alter phone authority", "ranchu", android.os.Build.HARDWARE);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        I2pRunAdmission.requireAvailable();
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        assertFalse("Require genuinely absent disposable router state", Files.exists(root, LinkOption.NOFOLLOW_LINKS));
        assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
        final byte[] acceptedNames;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var initial = names.refresh();
            assertEquals("Fresh disposable naming namespace", I2pNamingStore.Status.NEVER_INITIALIZED, initial.status);
            acceptedNames = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, java.util.List.of()));
        }
        final var preferences = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        // Readiness is controlled only for the Tor acquisition control. Actual proxy/backend,
        // broker ownership and clearing use the original shared production coordinator.
        try (final var endpoint = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
             final var tor = new TorFixtureController(new InetSocketAddress("127.0.0.1", endpoint.getLocalPort()),
                     value -> new okhttp3.OkHttpClient.Builder().proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS, value)).build());
             final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                     .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Actual initial admission");
            final var coordinator = I2pLifetimeDeviceTest.main(() -> NativeFormProxyCoordinator.getInstance(context));
            I2pBrowsingDeviceTest.awaitStart(scenario);
            namesUnchanged(context, acceptedNames);
            assertFalse(Files.exists(root, LinkOption.NOFOLLOW_LINKS));
            assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
            uncheckedOpen(scenario);
            I2pBrowsingDeviceTest.await(scenario, a -> I2pBrowsingDeviceTest.field(a, "confirmation") == null, 5000, "Cancel pending setup");
            assertFalse(Files.exists(root, LinkOption.NOFOLLOW_LINKS));
            assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
            namesUnchanged(context, acceptedNames);
            assertEquals(I2pWriterOwnership.IdentityAdmission.CONSENT_REQUIRED,
                    I2pWriterOwnership.identityAdmission(context, false));
            assertEquals(I2pWriterOwnership.IdentityAdmission.ADMITTED,
                    I2pWriterOwnership.identityAdmission(context, true));
            for (final String language : new String[]{"en", "cs", "es", "ru"}) {
                final var config = new android.content.res.Configuration(context.getResources().getConfiguration());
                config.setLocale(java.util.Locale.forLanguageTag(language));
                assertFalse(context.createConfigurationContext(config).getString(R.string.i2p_visit_identity_consent_required).isEmpty());
            }
            acquireAndRelease(context, coordinator, NativeRouteIdentity.Policy.DIRECT_HTTP);
            // Refresh the same controlled controller captured by the coordinator. Activity
            // launch/local checks must not consume its finite readiness freshness interval.
            tor.markUnavailable(); tor.recover();
            acquireAndRelease(context, coordinator, NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION);
            // A non-directory at the fixed root is unavailable, never inferred absence or repaired.
            final byte[] sentinel = "owned first-use malformed-root fixture".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            Files.write(root, sentinel, java.nio.file.StandardOpenOption.CREATE_NEW);
            try {
                assertEquals(I2pWriterOwnership.IdentityAdmission.UNAVAILABLE,
                        I2pWriterOwnership.identityAdmission(context, true));
                BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.i2p_visit_start).performClick()));
                refused(scenario, R.string.i2p_visit_saved_state_unavailable);
                assertArrayEquals(sentinel, Files.readAllBytes(root));
                assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
            } finally {
                assertArrayEquals("Only this owned fixture may be removed", sentinel, Files.readAllBytes(root));
                Files.delete(root);
            }
            constructionRevocation(scenario, context, coordinator, true);
            assertFalse("Refused construction cannot create router state", Files.exists(root, LinkOption.NOFOLLOW_LINKS));
            namesUnchanged(context, acceptedNames);
            I2pBrowsingDeviceTest.start(scenario, true);
            I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
            final byte[] identity = I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat"));
            BoundedActivityAction.onActivity(scenario, I2pFirstUseDeviceTest::empty);
            I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
            constructionRevocation(scenario, context, coordinator, false);
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));
            namesUnchanged(context, acceptedNames);
            I2pBrowsingDeviceTest.start(scenario, false);
            I2pBrowsingDeviceTest.awaitReady(scenario, 3 * 60 * 1000L);
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));
            BoundedActivityAction.onActivity(scenario, I2pFirstUseDeviceTest::empty);
            I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario);
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));
            namesUnchanged(context, acceptedNames);
        } finally {
            I2pLifetimeDeviceTest.awaitControllerRetirement(null);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            // Restore exact original key membership as well as values in this disposable package.
            final var editor = SharedPreferencesUtils.getSharedPreferences(context).edit();
            if (!preferences.containsKey("APP_USE_JS")) editor.remove("APP_USE_JS");
            assertTrue(editor.commit());
        }
        assertEquals(preferences, SharedPreferencesUtils.getSharedPreferences(context).getAll());
    }

    /** Inject only a negative observation at the real acquired-use boundary. No production hook. */
    private static void constructionRevocation(ActivityScenario<I2pVisitActivity> scenario, Context context,
                                               NativeFormProxyCoordinator coordinator, boolean firstIdentity) throws Exception {
        final var controller = I2pLifetimeDeviceTest.main(I2pController::get);
        final var parent = (AndroidI2pParentAdmission) I2pBrowsingDeviceTest.field(controller, "parentFacts");
        final var session = AndroidI2pNamingSession.get(context);
        final var routesField = I2pNamingSession.class.getDeclaredField("routes"); routesField.setAccessible(true);
        final var originalRoutes = routesField.get(session);
        final var previous = I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(controller, "active"));
        final var preferences = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        final var before = parent.snapshot();
        assertNotNull(before.fence); assertTrue(before.fence.isCurrent());
        final var network = parent.networkFor(before); assertNotNull(network);
        final var callback = (android.net.ConnectivityManager.NetworkCallback) I2pBrowsingDeviceTest.field(parent, "network");
        final var handler = new android.os.Handler(((android.os.HandlerThread)
                I2pBrowsingDeviceTest.field(parent, "networkThread")).getLooper());
        final class RevokingRoutes extends java.util.IdentityHashMap<I2pNamingSession.RouteUse, Boolean> {
            boolean injected;
            @Override public Boolean put(I2pNamingSession.RouteUse use, Boolean value) {
                assertFalse("Exactly one acquired naming use", injected);
                assertTrue(isEmpty());
                final var result = super.put(use, value);
                assertTrue(use.isCurrent()); assertEquals(1, size());
                assertTrue(java.util.Arrays.stream(Thread.currentThread().getStackTrace()).anyMatch(frame ->
                        frame.getClassName().equals(I2pController.class.getName())
                                && frame.getMethodName().equals("beginPreparation")));
                // All positive snapshots retain this fence; any intervening negative would
                // revoke it permanently and fail these assertions before our injection.
                assertSame(before.fence, parent.snapshot().fence); assertTrue(before.fence.isCurrent());
                assertEquals(network, parent.networkFor(parent.snapshot()));
                injected = true;
                networkCallback(handler, () -> callback.onBlockedStatusChanged(network, true));
                assertFalse("Same captured fence revoked before construction", before.fence.isCurrent());
                assertEquals(I2pParentAdmissionFacts.Refusal.BLOCKED, parent.snapshot().refusal);
                return result;
            }
        }
        final var injectedRoutes = new RevokingRoutes();
        I2pBrowsingDeviceTest.awaitStartControl(scenario);
        try {
            I2pLifetimeDeviceTest.main(() -> {
                assertTrue(((java.util.Map<?, ?>) originalRoutes).isEmpty());
                assertEquals(NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability());
                routesField.set(session, injectedRoutes); return null;
            });
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
            });
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(a, "confirmation"); assertNotNull(dialog);
                I2pBrowsingDeviceTest.consent(dialog, firstIdentity);
                StartChoiceChecks.selectPlain(dialog, R.string.i2p_visit_start_confirm);
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
            });
            refused(scenario, R.string.i2p_check_network_changed, (I2pController.Preparation) previous);
            I2pLifetimeDeviceTest.main(() -> {
                assertTrue("Actual insertion boundary reached", injectedRoutes.injected);
                assertTrue("Construction failure released the acquired use", injectedRoutes.isEmpty());
                assertSame("No new active preparation", previous, I2pBrowsingDeviceTest.field(controller, "active"));
                assertEquals("No native reservation", NativeFormProxyCoordinator.Availability.IDLE, coordinator.availability());
                return null;
            });
            final var manager = context.getSystemService(android.app.ActivityManager.class);
            for (final var process : manager.getRunningAppProcesses())
                assertNotEquals("No private preparation process", context.getPackageName() + ":i2p_prepare", process.processName);
            for (final var service : manager.getRunningServices(100))
                assertNotEquals("No preparation service", I2pPreparationService.class.getName(), service.service.getClassName());
            assertEquals(preferences, SharedPreferencesUtils.getSharedPreferences(context).getAll());
        } finally {
            I2pLifetimeDeviceTest.main(() -> {
                assertTrue("Never discard an outstanding claim", injectedRoutes.isEmpty());
                routesField.set(session, originalRoutes); return null;
            });
            if (injectedRoutes.injected) networkCallback(handler, () -> callback.onBlockedStatusChanged(network, false));
        }
        I2pBrowsingDeviceTest.await(scenario, a -> controller.startRefusal(a, I2pVisitDestination.parse(URL))
                == I2pController.StartRefusal.NONE, 15000, "Fresh admission after synthetic callback restoration");
        assertFalse("Old fence never resurrected", before.fence.isCurrent());
        assertNotSame(before.fence, parent.snapshot().fence);
    }

    private static void networkCallback(android.os.Handler handler, Runnable callback) {
        final var done = new CountDownLatch(1);
        final var failure = new AtomicReference<Throwable>();
        assertTrue(handler.post(() -> {
            try { callback.run(); } catch (Throwable failed) { failure.set(failed); }
            finally { done.countDown(); }
        }));
        try { assertTrue("Bounded callback on original network thread", done.await(3, TimeUnit.SECONDS)); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void uncheckedOpen(ActivityScenario<I2pVisitActivity> scenario) {
        I2pBrowsingDeviceTest.awaitStartControl(scenario);
        BoundedActivityAction.onActivity(scenario, a -> {
            assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
        });
        I2pBrowsingDeviceTest.awaitConfirmation(scenario);
        BoundedActivityAction.onActivity(scenario, a -> {
            final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(a, "confirmation"); assertNotNull(dialog);
            I2pBrowsingDeviceTest.consent(dialog, true);
            dialog.<CheckBox>findViewById(R.id.i2p_first_identity_consent).setChecked(false);
            assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
            StartChoiceChecks.eligible(dialog);
            StartChoiceChecks.selectPlain(dialog, R.string.i2p_visit_start_confirm);
            assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
            assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
        });
    }
    private static void refused(ActivityScenario<I2pVisitActivity> scenario, int reason) {
        refused(scenario, reason, null);
    }
    private static void refused(ActivityScenario<I2pVisitActivity> scenario, int reason,
                                I2pController.Preparation previous) {
        I2pBrowsingDeviceTest.await(scenario, a -> {
            empty(a);
            assertSame(previous, I2pBrowsingDeviceTest.preparation(a));
            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
            return a.findViewById(R.id.i2p_visit_start).isEnabled()
                    && a.getString(reason).equals(((TextView) a.findViewById(R.id.viewer_route_reason)).getText().toString());
        }, 15000, "Specific refusal and explicit recovery without preparation");
    }
    private static void empty(I2pVisitActivity activity) {
        assertEquals("No destination work or replay", "0",
                ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
    }
    private static void namesUnchanged(Context context, byte[] expected) throws Exception {
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
            assertArrayEquals(expected, I2pNamingCodec.encode(current.snapshot));
        }
    }
    private static void acquireAndRelease(Context context, NativeFormProxyCoordinator coordinator,
                                          NativeRouteIdentity.Policy policy) throws Exception {
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, I2pLifetimeDeviceTest.main(coordinator::availability));
        final var owner = new AtomicReference<WebView>();
        final var lease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
        final var failure = new AtomicReference<NativeFormProxyCoordinator.Failure>();
        final var done = new CountDownLatch(1);
        try {
            I2pLifetimeDeviceTest.main(() -> {
                owner.set(new WebView(context)); owner.get().getSettings().setBlockNetworkLoads(true);
                coordinator.acquire(owner.get(), coordinator.readyIdentity(policy), new NativeFormProxyCoordinator.RouteCallback() {
                    @Override public void acquired(NativeFormProxyCoordinator.RouteLease value) { lease.set(value); done.countDown(); }
                    @Override public void failed(NativeFormProxyCoordinator.Failure value) { failure.set(value); done.countDown(); }
                    @Override public void invalidated(NativeFormProxyCoordinator.Failure value) { failure.set(value); }
                }); return null;
            });
            assertTrue("Actual native acquisition callback", done.await(15, TimeUnit.SECONDS));
            assertNull(failure.get()); assertNotNull(lease.get()); assertTrue(lease.get().isCurrent());
            assertEquals(policy, lease.get().identity().policy());
        } finally {
            I2pLifetimeDeviceTest.main(() -> {
                if (owner.get() != null) { owner.get().destroy(); coordinator.releaseAfterDestroy(owner.get()); }
                return null;
            });
        }
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        while (I2pLifetimeDeviceTest.main(coordinator::availability) != NativeFormProxyCoordinator.Availability.IDLE
                && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(25);
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, I2pLifetimeDeviceTest.main(coordinator::availability));
        assertFalse(lease.get().isCurrent());
    }
}
