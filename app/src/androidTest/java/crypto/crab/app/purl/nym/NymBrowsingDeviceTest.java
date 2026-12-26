package crypto.crab.app.purl.nym;

import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebView;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.i2p.I2pProcessIdentity;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.ViewerAdapterProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.RequestUtils;

import static org.junit.Assert.*;

/** Public-network acceptance check for the ordinary Nym viewer and private worker. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class NymBrowsingDeviceTest {
    private static final String PACKAGE = "crypto.crab.app.purl.nymacceptance";
    private static final String URL = "https://zecsite.org/";
    private static final long STOPPED_WINDOW_MS = 120_000;
    private static final long READY_WINDOW_MS = 180_000;

    private enum Attempt { OPEN, PLAIN, REFUSE, CANCEL, EXPIRE, REPLACE }

    /** Local worker protocol and adapter response, real Start UI, controller, lease and WebView. */
    @Test public void controlledFirstVisitUsesOnlyItsOriginalAdmission() {
        Assume.assumeTrue("Explicit controlled Nym acceptance required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymControlled")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        final var connectivity = context.getSystemService(ConnectivityManager.class);
        assertTrue("Start requires a validated unmetered network",
                NymWorkerService.eligible(connectivity.getNetworkCapabilities(connectivity.getActiveNetwork())));
        final var component = new android.content.ComponentName(context, NymWorkerService.class);
        final var manager = context.getPackageManager();
        final int previous = manager.getComponentEnabledSetting(component);
        // Fail closed even if the fixture cannot intercept the deferred bind on this runtime.
        manager.setComponentEnabledSetting(component, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        try {
            for (var attempt : Attempt.values()) controlledVisit(context, attempt);
        } finally {
            manager.setComponentEnabledSetting(component, previous, android.content.pm.PackageManager.DONT_KILL_APP);
        }
    }

    private static void controlledVisit(Context context, Attempt attempt) {
        final var worker = new LocalWorker(context);
        try (var proxy = new crypto.crab.app.purl.ui.web.NymProxyFixture();
             var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitStartAction(scenario);
            if (attempt == Attempt.OPEN) {
                BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.nym_visit_start).performClick()));
                awaitConfirmation(scenario);
                BoundedActivityAction.onActivity(scenario, a -> {
                    final var dialog = confirmation(a);
                    StartChoiceChecks.selectPlain(dialog, R.string.nym_start);
                    assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
                });
                awaitStartAction(scenario);
            }
            BoundedActivityAction.onActivity(scenario, a -> {
                assertNull(controller(a));
                assertNotLoaded(a);
                assertTrue(a.findViewById(R.id.nym_visit_start).performClick());
            });
            awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                final var dialog = confirmation(a);
                StartChoiceChecks.eligible(dialog);
                StartChoiceChecks.centeredHint(dialog, a.getString(R.string.start_auto_open));
                assertTrue(text(dialog.findViewById(R.id.nym_start_destination)).contains(URL));
                if (attempt == Attempt.PLAIN) {
                    StartChoiceChecks.selectPlain(dialog, R.string.nym_start);
                    StartChoiceChecks.visibleCopy(dialog, a.getString(R.string.viewer_connect_only_benefit,
                            a.getString(R.string.nym_viewer_load)));
                    StartChoiceChecks.centeredHint(dialog, a.getString(R.string.start_open_later));
                    StartChoiceChecks.informationGroup(dialog, R.string.nym_start_connection,
                            R.string.nym_start_technical, R.string.nym_start_exit);
                }
                assertNull(controller(a));
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
                worker.owner = controller(a);
                assertNotNull(worker.owner);
                assertEquals(NymVisitController.State.STARTING, worker.owner.state());
                // The reservation callback cannot bind until this main-thread action returns.
                replaceField(worker.owner, "app", worker);
                assertNotLoaded(a);
            });
            await(scenario, a -> worker.start != null, 5000, attempt + " Start command");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertNotLoaded(a);
                if (attempt == Attempt.EXPIRE) replaceField(worker.owner, "startUntil", SystemClock.uptimeMillis());
                if (attempt == Attempt.CANCEL) {
                    final var panel = readField(WebActivity.class, a, "visitProgress", View.class);
                    assertNotNull(panel);
                    assertTrue(StartChoiceChecks.visibleCopy(panel, a.getString(R.string.i2p_visit_cancel)).performClick());
                }
                if (attempt == Attempt.REFUSE) worker.reply(NymWorkerService.UNAVAILABLE, worker.start);
                else worker.ready();
            });
            if (attempt == Attempt.CANCEL || attempt == Attempt.EXPIRE || attempt == Attempt.REFUSE) {
                awaitRetired(scenario, worker);
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertEquals(attempt == Attempt.EXPIRE ? NymVisitController.Failure.START_TIMEOUT
                            : attempt == Attempt.REFUSE ? NymVisitController.Failure.UNAVAILABLE
                            : NymVisitController.Failure.NONE, worker.owner.failure());
                    assertNotLoaded(a);
                    assertNull(worker.arm);
                });
                return;
            }
            await(scenario, a -> proxy.waiting(), 5000, attempt + " renderer preparation");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(NymVisitController.State.WORKER_READY, worker.owner.state());
                assertNull(worker.arm);
                assertNotLoaded(a);
                final var panel = readField(WebActivity.class, a, "visitProgress", View.class);
                assertNotNull(panel);
                StartChoiceChecks.visibleCopy(panel, a.getString(R.string.vp_viewer));
                assertFalse(a.findViewById(R.id.main).isShown());
                worker.original = webView(a);
                assertNotNull(worker.original);
                proxy.release();
            });
            if (attempt == Attempt.PLAIN) {
                await(scenario, a -> a.findViewById(R.id.nym_visit_load).isShown()
                        && a.findViewById(R.id.nym_visit_load).isEnabled(), 5000, "Plain Load");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertNotLoaded(a);
                    assertNull(worker.arm);
                    assertFalse(worker.owner.rendererRoute(worker.original).permitsRequests());
                    assertTrue(a.findViewById(R.id.nym_visit_stop).performClick());
                });
            } else {
                await(scenario, a -> worker.arm != null, 5000, "Original renderer requests worker authorization");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertNotLoaded(a);
                    assertSame(worker.original, webView(a));
                    worker.installResponse();
                });
                if (attempt == Attempt.REPLACE) {
                    scenario.recreate();
                    BoundedActivityAction.onActivity(scenario, a -> worker.acknowledge());
                    awaitStartAction(scenario);
                    BoundedActivityAction.onActivity(scenario, a -> {
                        assertNotSame(worker.original, webView(a));
                        assertNotNull(webView(a));
                        assertNull(controller(a));
                        assertNotLoaded(a);
                    });
                } else {
                    BoundedActivityAction.onActivity(scenario, a -> worker.acknowledge());
                    awaitPublicPage(scenario, 15000);
                    BoundedActivityAction.onActivity(scenario, a -> assertSame(worker.original, webView(a)));
                    stopLoaded(scenario);
                }
            }
            awaitRetired(scenario, worker);
            assertEquals(attempt == Attempt.OPEN ? java.util.List.of("GET " + URL) : java.util.List.of(),
                    new java.util.ArrayList<>(worker.requests));
        }
    }

    private static void awaitRetired(ActivityScenario<NymVisitActivity> scenario, LocalWorker worker) {
        await(scenario, a -> worker.owner.state() == NymVisitController.State.STOPPED, 20000, "Local worker retirement");
        assertNull(worker.owner.rendererRoute(worker.original));
    }

    private static void replaceField(Object target, String name, Object value) {
        try {
            final var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
            assertEquals(value, field.get(target));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name, e);
        }
    }

    /** No private process or SDK. Hold the original protocol replies until assertions are complete. */
    private static final class LocalWorker extends android.content.ContextWrapper {
        private NymVisitController owner;
        private WebView original;
        private Bundle start, arm;
        private android.os.Messenger replies;
        private final java.util.concurrent.ConcurrentLinkedQueue<String> requests = new java.util.concurrent.ConcurrentLinkedQueue<>();
        private final android.os.Messenger endpoint = new android.os.Messenger(
                new android.os.Handler(android.os.Looper.getMainLooper(), command -> {
                    switch (command.what) {
                        case NymWorkerService.START -> {
                            assertNull(start);
                            start = new Bundle(command.getData());
                            replies = command.replyTo;
                        }
                        case NymWorkerService.ARM_LOAD -> {
                            assertNull(arm);
                            arm = new Bundle(command.getData());
                        }
                        case NymWorkerService.STOP -> {
                            // A local Messenger has no kernel death callback.
                            replaceField(owner, "binderDead", true);
                            owner.checkRetirement();
                        }
                        default -> fail("Unexpected worker command");
                    }
                    return true;
                }));

        LocalWorker(Context context) { super(context); }

        @Override public boolean bindService(android.content.Intent intent, android.content.ServiceConnection connection, int flags) {
            assertSame(owner, connection);
            assertEquals(NymWorkerService.class.getName(), intent.getComponent().getClassName());
            connection.onServiceConnected(intent.getComponent(), endpoint.getBinder());
            return true;
        }

        @Override public void unbindService(android.content.ServiceConnection connection) { assertSame(owner, connection); }

        void ready() {
            start.putInt(NymWorkerService.BROKER_PORT, 1);
            reply(NymWorkerService.READY, start);
        }

        void acknowledge() { reply(NymWorkerService.LOAD_ARMED, arm); }

        private void reply(int event, Bundle data) {
            final var message = android.os.Message.obtain(null, event);
            message.replyTo = endpoint;
            message.setData(data);
            try { replies.send(message); }
            catch (android.os.RemoteException e) { throw new AssertionError(e); }
        }

        void installResponse() {
            final var route = owner.rendererRoute(original);
            assertNotNull(route);
            assertFalse(route.permitsRequests());
            // Retain the production request guard. Answer before the network interceptor chain.
            replaceField(route, "client", route.client().newBuilder().addInterceptor(chain -> {
                requests.add(chain.request().method() + " " + chain.request().url());
                if (owner.rendererRoute(original) != route || !route.permitsRequests())
                    throw new java.io.IOException("Stale renderer");
                return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                        .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(
                                okhttp3.MediaType.parse("text/html"),
                                "<!doctype html><title>Controlled Nym page</title><link rel='icon' href='data:,'><p>Ready</p>"))
                        .build();
            }).build());
        }
    }

    /** One explicit request for one candidate. Never run this via the ordinary suite. */
    @Test public void candidateDnsRequiresExactPairAndExplicitStartLoadStop() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        final String pair = args.getString("purlNymDnsPublic");
        Assume.assumeNotNull(pair);
        assertEquals(getClass().getName() + "#candidateDnsRequiresExactPairAndExplicitStartLoadStop",
                args.getString("class"));
        assertTrue(java.util.Set.of("google-sofia", "google-lille", "cloudflare-sofia", "cloudflare-lille")
                .contains(pair));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.nymdnscheck", context.getPackageName());
        assertEquals(NymReleaseAdmission.Result.AVAILABLE, NymReleaseAdmission.offerResult(context));
        final var mode = pair.startsWith("google-") ? NymRequesterPolicy.Resolver.GOOGLE_PUBLIC
                : NymRequesterPolicy.Resolver.CLOUDFLARE_STANDARD;
        assertSame(mode, NymRequesterPolicy.DEFAULT_RESOLVER);
        final var policy = NymRequesterPolicy.PRODUCTION;
        for (var candidate : NymRequesterPolicy.Resolver.values()) {
            assertEquals(candidate == mode ? 1 : 0, policy.configuredProfiles(candidate).size());
        }
        final var profile = policy.select(mode);
        assertNotNull(profile);
        assertEquals("dns-check-" + pair, profile.evidenceId());
        assertEquals(pair.endsWith("-sofia")
                        ? "870ECA666A2FF1A7A72144B1D00BDEE308C48936AD843AFC22F899EF4F292EAD"
                        : "0C6D1BA24F8397E009CA198B9F6F3D7FE3BB637104B31786BCAC54D8CCC8BEEF",
                NymRequesterPolicy.fingerprint(profile.requester()));
        assertNull(NymExitPicker.savedRequester(context));
        assertNull(NymEntryPicker.savedGateway(context));
        final String target = "https://example.org/";
        try (var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, target));
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            startReady(scenario, profile, target);
            final var worker = workerIdentity(context, scenario);
            BoundedActivityAction.onActivity(scenario, activity -> assertSame(profile, controller(activity).profile()));
            final var receipt = new Bundle();
            receipt.putString("dns_candidate", pair);
            receipt.putString("dns_stage", "READY_NO_LOAD");
            InstrumentationRegistry.getInstrumentation().sendStatus(2, receipt);
            loadPublicPage(scenario);
            assertTrue(worker.same(workerIdentity(context, scenario)));
            stopLoaded(scenario);
            assertTrue(I2pProcessIdentity.retired(worker));
            receipt.putString("dns_stage", "EXPLICIT_HTTPS_LOAD_AND_RETIREMENT");
            InstrumentationRegistry.getInstrumentation().sendStatus(2, receipt);
        }
    }

    @Test public void quad9PublicPageRequiresStartAndLoadAndStopRetires() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        Assume.assumeTrue("Explicit Nym network acceptance required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymBrowsing")));
        final Context context = instrumentation.getTargetContext();
        assertEquals("A separate acceptance installation is required", PACKAGE, context.getPackageName());
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull("Build the exact Quad9 requester profile under test", profile);

        try (final var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitStartAction(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(activity.getString(R.string.nym_viewer_route_off), text(activity.findViewById(R.id.viewer_route_summary)));
                assertNotLoaded(activity);
                assertNull(controller(activity));
                assertTrue(activity.findViewById(R.id.nym_visit_start).performClick());
            });
            awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var confirmation = confirmation(activity);
                final String disclosure = text(confirmation.findViewById(R.id.nym_start_disclosure));
                assertTrue(text(confirmation.findViewById(R.id.nym_start_destination)).contains(URL));
                assertEquals(activity.getString(R.string.start_resolver, profile.resolver().endpoint.host()), disclosure);
                StartChoiceChecks.visibleCopy(confirmation, activity.getString(R.string.start_nym_privacy));
                StartChoiceChecks.visibleCopy(confirmation, activity.getString(R.string.start_nym_network));
                final var choice = StartChoiceChecks.eligible(confirmation);
                final TextView details = confirmation.findViewById(R.id.viewer_start_details);
                assertNotNull(details);
                assertEquals(activity.getString(R.string.viewer_start_more), text(details));
                assertTrue(details.performClick());
                StartChoiceChecks.advanced(confirmation, true);
                choice.performClick();
                assertTrue(choice.isChecked());
                StartChoiceChecks.primary(confirmation, R.string.viewer_connect_only);
                assertEquals(disclosure, text(confirmation.findViewById(R.id.nym_start_disclosure)));
                assertTrue(details.performClick());
                assertEquals(activity.getString(R.string.viewer_start_more), text(details));
                assertNotLoaded(activity);
                assertNull(controller(activity));
                assertTrue(confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
            });
            startReady(scenario, profile);
            loadPublicPage(scenario);
            stopLoaded(scenario);

            final var result = new Bundle();
            result.putString("p063_nym_browser", "quad9, scripts off, Start/Load/Stop, API "
                    + android.os.Build.VERSION.SDK_INT + ", " + android.os.Build.SUPPORTED_ABIS[0]);
            instrumentation.sendStatus(2, result);
        }
    }

    @Test public void liveCatalogGatewayRequiresExactEntryAndRetiresAfterLoad() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit live Nym gateway check required",
                "true".equals(args.getString("purlNymLiveEntry")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        assertNull(NymEntryPicker.savedGateway(context));
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull(profile);
        final var rows = NymEntryCatalog.fetch(context).get(90, java.util.concurrent.TimeUnit.SECONDS);
        assertFalse("Expected a live Nym gateway directory", rows.isEmpty());
        final int index = Integer.parseInt(args.getString("purlNymEntryIndex", "0"));
        final var entry = rows.get(index);
        assertEquals(entry, NymEntryCatalog.recentGateway(entry.identity()));
        stage("LIVE_DIRECTORY_ROWS_" + rows.size() + "_SELECTED_INDEX_" + index);
        final var prefs = crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharedPreferences(context);
        try {
            assertTrue(prefs.edit().putString("APP_NYM_DEFAULT_GATEWAY", entry.identity()).commit());
            assertEquals(entry.identity(), NymEntryPicker.savedGateway(context));
            try (var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
                 var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                startReady(scenario, profile);
                BoundedActivityAction.onActivity(scenario, activity ->
                        assertEquals(entry.identity(), readField(NymVisitController.class,
                                controller(activity), "exactGateway", String.class)));
                loadPublicPage(scenario);
                stopLoaded(scenario);
                stage("EXACT_GATEWAY_HTTPS_LOADED_STOPPED");
            }
        } finally {
            assertTrue(prefs.edit().remove("APP_NYM_DEFAULT_GATEWAY").commit());
        }
    }

    @Test public void packagedNativeRefusesMalformedRequesterWithoutOpeningListener() {
        Assume.assumeTrue("Explicit isolated native refusal check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymNativeRefusal")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        final var canary = "invalid-requester-" + UUID.randomUUID();
        final long since = System.currentTimeMillis();
        Log.i("PurlNymReceipt", "refusal-start");
        assertTrue(NymNative.initializeVerifier(context));
        try {
            assertEquals(0, NymNative.boundPort());
            assertEquals("Requester identity refusal", -2, NymNative.start(canary));
            assertEquals(0, NymNative.boundPort());
        } finally {
            NymNative.stop();
        }
        assertEquals(0, NymNative.boundPort());
        assertScopedLogging(Process.myPid(), since, "refusal-start", canary);
    }

    @Test public void quad9WorkerLossRequiresFreshStartAndLoadAndKeepsLogsPrivate() throws Exception {
        Assume.assumeTrue("Explicit isolated worker loss and log checks required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymWorkerRecoveryLogging")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull(profile);

        final var canary = "nym-log-" + UUID.randomUUID();
        final boolean alternate = "example".equals(
                InstrumentationRegistry.getArguments().getString("purlNymLoggingTarget"));
        final String address = (alternate ? "https://example.org/" : URL) + "?probe=" + canary;
        final long since = System.currentTimeMillis();
        Log.i("PurlNymReceipt", "viewer-start");
        try (final var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, address));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            startAutomaticReady(scenario, profile);
            final var worker = workerIdentity(context, scenario);
            stage("ORIGINAL_READY");
            loadPublicPage(scenario);
            stage("ORIGINAL_HTTPS_LOADED");
            final var original = new AtomicReference<NymVisitController>();
            final var oldRoute = new AtomicReference<NymVisitController.RendererRoute>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                original.set(controller(activity));
                oldRoute.set(loadedRoute(activity));
            });
            assertTrue(worker.same(workerIdentity(context, scenario)));
            Process.killProcess(worker.pid);
            await(scenario, activity -> original.get().state() == NymVisitController.State.STOPPED,
                    20_000, "Original worker death and route retirement");
            assertTrue(I2pProcessIdentity.retired(worker));
            stage("ORIGINAL_WORKER_RETIRED");
            assertFalse(oldRoute.get().permitsRequests());
            assertFalse(oldRoute.get().isCurrent());
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(original.get(), controller(activity));
                assertEquals(NymVisitController.Failure.ROUTE_LOST, original.get().failure());
                assertNull(webView(activity));
                assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
            });

            startAutomaticReady(scenario, profile);
            final var replacement = workerIdentity(context, scenario);
            stage("REPLACEMENT_READY");
            assertFalse(worker.same(replacement));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNotSame(original.get(), controller(activity));
                assertNotLoaded(activity);
                assertFalse(oldRoute.get().permitsRequests());
            });
            loadPublicPage(scenario);
            stage("REPLACEMENT_HTTPS_LOADED");
            stopLoaded(scenario);
            assertTrue(I2pProcessIdentity.retired(replacement));
            assertScopedLogging(Process.myPid(), since, "viewer-start", canary);
            assertScopedLogging(worker.pid, since, "worker-start", canary);
            assertScopedLogging(replacement.pid, since, "worker-start", canary);
            stage("WORKER_LOST_REFUSED_RECOVERED_WITH_EXPLICIT_START_AND_LOAD");
            stage("MAIN_AND_BOTH_WORKERS_LOG_CONTROLS_PRESENT_CANARY_ABSENT");
        }
    }

    @Test public void quad9FirstConnectAndOpenReachesTheConfirmedPageWithoutSeparateLoad() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        Assume.assumeTrue("Explicit P-077 live-network acceptance required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymConnectAndOpen")));
        final var context = instrumentation.getTargetContext();
        assertEquals("A separate acceptance installation is required", PACKAGE, context.getPackageName());
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull("Build the exact Quad9 requester profile under test", profile);
        try (final var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitStartAction(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNotLoaded(activity);
                assertTrue(activity.findViewById(R.id.nym_visit_start).performClick());
            });
            awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = confirmation(activity);
                assertTrue(text(dialog.findViewById(R.id.nym_start_destination)).contains(URL));
                assertTrue(text(dialog.findViewById(R.id.nym_start_disclosure)).contains(profile.resolver().endpoint.host()));
                assertNull(controller(activity));
                StartChoiceChecks.eligible(dialog);
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
            });
            awaitPublicPage(scenario, 210_000);
            stopLoaded(scenario);
            awaitStartAction(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(activity.findViewById(R.id.nym_visit_start).performClick());
            });
            awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = confirmation(activity);
                StartChoiceChecks.plain(dialog, R.string.nym_start);
                assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
            });
        }
    }

    private static void startAutomaticReady(ActivityScenario<NymVisitActivity> scenario,
            NymRequesterPolicy.Profile profile) {
        BoundedActivityAction.onActivity(scenario, activity ->
                assertNull("Exercise the real Automatic start", NymExitPicker.savedRequester(activity)));
        startReady(scenario, profile);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var selected = controller(activity).profile();
            assertEquals("Sofia", selected.location().city());
            stage("AUTOMATIC_EXIT_SOFIA");
        });
    }

    private static I2pProcessIdentity.Snapshot workerIdentity(Context context,
            ActivityScenario<NymVisitActivity> scenario) throws Exception {
        final var epoch = new AtomicReference<String>();
        BoundedActivityAction.onActivity(scenario, activity -> epoch.set(
                readField(NymVisitController.class, controller(activity), "epoch", String.class)));
        // Android can hide the private worker's proc directory from the viewer.
        // Match the worker's own published identity to Android's live process service.
        final var read = NymWorkerOwnership.class.getDeclaredMethod("read");
        read.setAccessible(true);
        final var record = read.invoke(NymWorkerOwnership.open(context));
        assertNotNull(record);
        assertEquals(epoch.get(), readField(record.getClass(), record, "epoch", String.class));
        final var identity = readField(record.getClass(), record, "worker", I2pProcessIdentity.Snapshot.class);
        assertNotNull(identity);
        assertEquals(Process.myUid(), identity.uid);
        final var manager = context.getSystemService(ActivityManager.class);
        assertNotNull(manager);
        final var processes = manager.getRunningAppProcesses();
        assertNotNull(processes);
        final var workers = processes.stream().filter(process -> process.uid == Process.myUid()
                && process.processName.equals(context.getPackageName() + NymWorkerService.PROCESS_SUFFIX)).toList();
        assertEquals("Exactly one original private worker", 1, workers.size());
        assertEquals(identity.pid, workers.get(0).pid);
        assertNotEquals(Process.myPid(), identity.pid);
        android.system.Os.kill(identity.pid, 0);
        return identity;
    }

    /** Inspect this disposable app's exact PID and UID over the current test window. Keep no raw logs. */
    private static void assertScopedLogging(int pid, long since, String marker, String canary) {
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final var dump = automation.executeShellCommand(
                "logcat -b main -b system -b crash -d -v epoch --pid=" + pid + " --uid=" + Process.myUid());
        boolean found = false;
        try (var input = new BufferedReader(new InputStreamReader(
                new ParcelFileDescriptor.AutoCloseInputStream(dump), StandardCharsets.UTF_8))) {
            for (String line; (line = input.readLine()) != null; ) {
                final var fields = line.stripLeading().split("\\s+", 2);
                if (fields.length < 2 || !fields[0].matches("[0-9]+\\.[0-9]+")) continue;
                if (Double.parseDouble(fields[0]) * 1000 < since) continue;
                assertFalse("Synthetic request value appeared in scoped routine logs", line.contains(canary));
                if (line.contains("PurlNymReceipt") && line.endsWith(marker)) found = true;
            }
        } catch (java.io.IOException failure) {
            throw new AssertionError("Could not read PID-scoped log receipt", failure);
        }
        assertTrue("Missing positive log control for " + marker, found);
    }

    @Test public void quad9PublicPageRequiresFreshStartAfterActualWifiLoss() throws Exception {
        Assume.assumeTrue("Explicit live Wi-Fi recovery acceptance required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymWifiRecovery")));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context context = instrumentation.getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull(profile);
        final var connectivity = context.getSystemService(ConnectivityManager.class);
        assertNotNull(connectivity);
        assertNotNull("Validated, unmetered Wi-Fi without a VPN is required",
                activeWifi(connectivity));

        try (final var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            startReady(scenario, profile);
            loadPublicPage(scenario);
            final var original = new AtomicReference<NymVisitController>();
            final var oldRoute = new AtomicReference<NymVisitController.RendererRoute>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                original.set(controller(activity));
                oldRoute.set(loadedRoute(activity));
            });
            final var selected = selectedNetwork(original.get());
            assertEquals(selected, activeWifi(connectivity));

            final var disconnected = new CountDownLatch(1);
            final var watch = new ConnectivityManager.NetworkCallback() {
                @Override public void onLost(Network network) {
                    if (selected.equals(network)) disconnected.countDown();
                }
            };
            connectivity.registerDefaultNetworkCallback(watch);
            try {
                assertEquals(selected, activeWifi(connectivity));
                assertTrue(oldRoute.get().permitsRequests());
                stage("WIFI_CHANGE_READY");
                assertTrue("The original app-default network must disconnect",
                        disconnected.await(150, TimeUnit.SECONDS));
            } finally {
                connectivity.unregisterNetworkCallback(watch);
            }
            await(scenario, activity -> {
                assertSame(original.get(), controller(activity));
                return original.get().state() == NymVisitController.State.STOPPED;
            }, 20_000, "Retirement of the original worker and renderer lease after Wi-Fi loss");
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(NymVisitController.Failure.ROUTE_LOST, original.get().failure());
                assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
                assertNull(webView(activity));
            });
            assertFalse(oldRoute.get().permitsRequests());
            stage("ORIGINAL_RETIRED");

            final var restored = awaitWifi(connectivity);
            awaitStartAction(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(original.get(), controller(activity));
                assertEquals(NymVisitController.State.STOPPED, original.get().state());
                assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
                assertNull(webView(activity));
            });

            startReady(scenario, profile);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNotSame(original.get(), controller(activity));
                assertEquals(restored, selectedNetwork(controller(activity)));
                assertFalse(oldRoute.get().isCurrent());
            });
            loadPublicPage(scenario);
            stopLoaded(scenario);
            stage("RECOVERED_START_LOAD_STOP");
        }
    }

    @Test public void quad9ReadyIdleDataUsesTheOriginalViewerAndOwnUid() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        Assume.assumeTrue("Explicit data-only idle measurement required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymIdleData")));
        assertEquals("Select only the idle measurement method",
                NymBrowsingDeviceTest.class.getName() + "#quad9ReadyIdleDataUsesTheOriginalViewerAndOwnUid",
                InstrumentationRegistry.getArguments().getString("class"));
        final Context context = instrumentation.getTargetContext();
        assertEquals(PACKAGE, context.getPackageName());
        assertEquals("Measure the disposable pURL app's UID", context.getApplicationInfo().uid, Process.myUid());
        final var profile = NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.Resolver.QUAD9_SECURE);
        assertNotNull(profile);
        final var connectivity = context.getSystemService(ConnectivityManager.class);
        assertNotNull(connectivity);
        final var network = activeWifi(connectivity);
        assertNotNull("Validated, unmetered Wi-Fi without a VPN is required", network);
        final var networkChanged = new AtomicBoolean();
        final var watch = new NymDefaultNetworkWatch(network, () -> networkChanged.set(true));
        connectivity.registerDefaultNetworkCallback(watch);
        try (final var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitStartAction(scenario);
            final Runnable sameNetwork = () -> {
                assertFalse("The original default network must remain eligible", networkChanged.get());
                assertEquals(network, activeWifi(connectivity));
            };
            final var before = measureUidTraffic(STOPPED_WINDOW_MS, () -> {
                sameNetwork.run();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(activity.hasWindowFocus());
                    assertNotLoaded(activity);
                    assertNull(controller(activity));
                    assertNull(activity.nymRendererRoute(webView(activity)));
                });
            });

            startReady(scenario, profile);
            final var owner = new AtomicReference<NymVisitController>();
            final var renderer = new AtomicReference<NymVisitController.RendererRoute>();
            BoundedActivityAction.onActivity(scenario, activity -> {
                owner.set(controller(activity));
                assertEquals(network, selectedNetwork(owner.get()));
                renderer.set(activity.nymRendererRoute(webView(activity)));
                assertNotNull(renderer.get());
            });
            final var idle = measureUidTraffic(READY_WINDOW_MS, () -> {
                sameNetwork.run();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(activity.hasWindowFocus());
                    assertNotLoaded(activity);
                    assertSame(owner.get(), controller(activity));
                    assertEquals(NymVisitController.State.WORKER_READY, owner.get().state());
                    assertSame(renderer.get(), activity.nymRendererRoute(webView(activity)));
                    assertTrue(renderer.get().isCurrent());
                    assertFalse(renderer.get().permitsRequests());
                });
            });

            loadPublicPage(scenario);
            sameNetwork.run();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(owner.get(), controller(activity));
                assertSame(renderer.get(), loadedRoute(activity));
            });
            stopLoaded(scenario);
            final var after = measureUidTraffic(STOPPED_WINDOW_MS, () -> {
                sameNetwork.run();
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertTrue(activity.hasWindowFocus());
                    assertSame(owner.get(), controller(activity));
                    assertEquals(NymVisitController.State.STOPPED, owner.get().state());
                    assertNull(webView(activity));
                    assertFalse(renderer.get().isCurrent());
                    assertFalse(renderer.get().permitsRequests());
                });
            });

            final var result = new Bundle();
            result.putString("p063_nym_idle_before", before.summary());
            result.putString("p063_nym_idle_ready_without_load", idle.summary());
            result.putString("p063_nym_idle_after", after.summary());
            result.putString("p063_nym_idle_battery", "Unavailable in this data-only measurement");
            instrumentation.sendStatus(2, result);
        } finally {
            connectivity.unregisterNetworkCallback(watch);
        }
    }

    private record UidTraffic(long milliseconds, long received, long sent) {
        static UidTraffic sample() {
            final int uid = Process.myUid();
            final long received = TrafficStats.getUidRxBytes(uid);
            final long sent = TrafficStats.getUidTxBytes(uid);
            assertTrue("Own-UID traffic counters must be supported", received >= 0 && sent >= 0);
            return new UidTraffic(SystemClock.elapsedRealtime(), received, sent);
        }

        String summary() {
            return milliseconds + " ms, " + received + " RX bytes, " + sent + " TX bytes";
        }
    }

    private static UidTraffic measureUidTraffic(long duration, Runnable verifyWindow) {
        verifyWindow.run();
        final var first = UidTraffic.sample();
        var current = first;
        final long deadline = first.milliseconds() + duration;
        while (current.milliseconds() < deadline) {
            SystemClock.sleep(Math.min(1_000, deadline - current.milliseconds()));
            verifyWindow.run();
            final var next = UidTraffic.sample();
            assertTrue("Own-UID receive counter must be monotonic", next.received() >= current.received());
            assertTrue("Own-UID send counter must be monotonic", next.sent() >= current.sent());
            current = next;
        }
        return new UidTraffic(current.milliseconds() - first.milliseconds(),
                current.received() - first.received(), current.sent() - first.sent());
    }

    private static Network selectedNetwork(NymVisitController controller) {
        return readField(NymVisitController.class, controller, "network", Network.class);
    }

    private static Network activeWifi(ConnectivityManager connectivity) {
        final var network = connectivity.getActiveNetwork();
        if (network == null) return null;
        final var capabilities = connectivity.getNetworkCapabilities(network);
        return NymWorkerService.eligible(capabilities)
                && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) ? network : null;
    }

    private static Network awaitWifi(ConnectivityManager connectivity) {
        final long deadline = SystemClock.elapsedRealtime() + 150_000;
        do {
            final var network = activeWifi(connectivity);
            if (network != null) return network;
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("The app-default Wi-Fi did not return in the test window");
    }

    private static void stage(String value) {
        final var result = new Bundle();
        result.putString("p063_nym_wifi", value);
        InstrumentationRegistry.getInstrumentation().sendStatus(2, result);
    }

    private static void startReady(ActivityScenario<NymVisitActivity> scenario,
                                   NymRequesterPolicy.Profile profile) {
        startReady(scenario, profile, null);
    }

    private static void startReady(ActivityScenario<NymVisitActivity> scenario,
                                   NymRequesterPolicy.Profile profile, String expectedTarget) {
        awaitStartAction(scenario);
        final var previous = new AtomicReference<NymVisitController>();
        final var confirmed = new AtomicReference<NymRequesterPolicy.Profile>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            previous.set(controller(activity));
            if (previous.get() != null) assertEquals(NymVisitController.State.STOPPED, previous.get().state());
            assertTrue(activity.findViewById(R.id.nym_visit_start).performClick());
        });
        awaitConfirmation(scenario);
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var pending = readField(NymVisitActivity.class, activity, "pendingStart", Object.class);
            assertNotNull(pending);
            final var selected = readField(pending.getClass(), pending, "profile", NymRequesterPolicy.Profile.class);
            assertNotNull(selected);
            assertEquals(profile.resolver(), selected.resolver());
            assertSame(NymRequesterPolicy.PRODUCTION.select(profile.resolver(), selected.requester()), selected);
            final var start = confirmation(activity);
            if (expectedTarget != null) {
                assertSame(profile, selected);
                assertTrue(text(start.findViewById(R.id.nym_start_destination)).contains(expectedTarget));
                assertEquals(activity.getString(R.string.start_resolver, profile.resolver().endpoint.host()),
                        text(start.findViewById(R.id.nym_start_disclosure)));
                assertNotLoaded(activity);
            }
            final String requested = readField(pending.getClass(), pending, "requester", String.class);
            assertEquals(NymExitPicker.summary(activity, requested, selected),
                    text(start.findViewById(R.id.nym_start_exit_summary)));
            confirmed.set(selected);
            if (previous.get() == null) StartChoiceChecks.eligible(start);
            StartChoiceChecks.selectPlain(start, R.string.nym_start);
            assertTrue(start.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
        await(scenario, activity -> controller(activity) != null && controller(activity) != previous.get(),
                5_000, "Confirmed Start creates a fresh controller");

        final var firstFailure = new AtomicLong();
        await(scenario, activity -> {
            final var owner = controller(activity);
            if (owner.failure() != NymVisitController.Failure.NONE) {
                final long now = SystemClock.elapsedRealtime();
                firstFailure.compareAndSet(0, now);
                final var stage = acceptanceStage(owner);
                if (stage == null && now - firstFailure.get() < 2_000) return false;
                fail("Nym startup failed: " + owner.failure() + ", stage " + stage);
            }
            return activity.findViewById(R.id.nym_visit_load).isEnabled();
        }, 105_000, "Original listener and matching renderer lease");
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertNotLoaded(activity);
            assertEquals(NymVisitController.State.WORKER_READY, controller(activity).state());
            assertSame(confirmed.get(), controller(activity).profile());
            final var route = activity.nymRendererRoute(webView(activity));
            assertNotNull(route);
            assertTrue(route.isCurrent());
            assertFalse(route.permitsRequests());
        });
    }

    private static void loadPublicPage(ActivityScenario<NymVisitActivity> scenario) {
        final var observation = new AtomicReference<ViewerAdapterProbe>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            observation.set(ViewerAdapterProbe.install(activity));
            assertTrue(activity.findViewById(R.id.nym_visit_load).performClick());
        });
        try {
            await(scenario, activity -> {
                failIfRouteFailed(activity);
                final var outcome = pageOutcome(activity);
                if ("FAILED".equals(outcome)) {
                    fail("Public Nym page failed. Adapter outcome " + observation.get().main()
                            + ", viewer reason " + text(activity.findViewById(R.id.nym_viewer_page_reason))
                            + ", diagnostic " + requestFailure(activity));
                }
                return "LOADED".equals(outcome);
            }, 100_000, "Public HTTPS success rendered through the Nym HTTP adapter");
            BoundedActivityAction.onActivity(scenario, NymBrowsingDeviceTest::loadedRoute);
        } finally {
            BoundedActivityAction.onActivity(scenario, activity -> observation.get().uninstall(activity));
        }
    }

    private static void awaitPublicPage(ActivityScenario<NymVisitActivity> scenario, long timeoutMs) {
        await(scenario, activity -> {
            failIfRouteFailed(activity);
            final var outcome = pageOutcome(activity);
            assertFalse("Viewer page failure: " + text(activity.findViewById(R.id.viewer_page_summary)),
                    "FAILED".equals(outcome));
            return "LOADED".equals(outcome);
        }, timeoutMs, "Public HTTPS success rendered through the Nym HTTP adapter");
        BoundedActivityAction.onActivity(scenario, NymBrowsingDeviceTest::loadedRoute);
    }

    private static String requestFailure(NymVisitActivity activity) {
        final String status = text(activity.findViewById(R.id.status));
        final String delimiter = " failed: ";
        final int offset = status.indexOf(delimiter);
        if (offset < 0) return "unavailable";
        // Keep only the bounded error tail. Strip addresses and the synthetic request value.
        final String reason = status.substring(offset + delimiter.length())
                .replaceAll("https?://\\S+", "[address]")
                .replaceAll("nym-log-[0-9a-f-]+", "[synthetic value]")
                .replaceAll("[\\r\\n]", " ");
        return reason.substring(0, Math.min(140, reason.length()));
    }

    private static NymVisitController.RendererRoute loadedRoute(NymVisitActivity activity) {
        final var view = webView(activity);
        assertNotNull(view);
        assertEquals(activity.getIntent().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW), view.getUrl());
        assertNotNull(view.getTitle());
        assertFalse(view.getTitle().isBlank());
        assertTrue(view.getSettings().getBlockNetworkLoads());
        assertFalse(view.getSettings().getJavaScriptEnabled());
        final var route = activity.nymRendererRoute(view);
        assertNotNull(route);
        assertTrue(route.permitsRequests());
        return route;
    }

    private static void stopLoaded(ActivityScenario<NymVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            loadedRoute(activity);
            final var view = webView(activity);
            final View tools = activity.findViewById(R.id.nym_viewer_tools);
            assertTrue(tools.isShown());
            assertTrue(tools.performClick());
            final var layout = readField(WebActivity.class, activity, "nymViewerLayout", Object.class);
            final var popup = readField(layout.getClass(), layout, "menu", PopupWindow.class);
            assertTrue(popup.isShowing());
            final var items = (ViewGroup) popup.getContentView();
            final var stop = (TextView) items.getChildAt(0);
            assertEquals(activity.getString(R.string.nym_stop), text(stop));
            assertTrue(stop.isShown() && stop.isEnabled());
            assertTrue(stop.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
            assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
            assertNull(activity.nymRendererRoute(view));
        });
        await(scenario, activity -> controller(activity).state() == NymVisitController.State.STOPPED,
                20_000, "Original worker death and renderer/proxy retirement");
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertEquals(NymVisitController.Failure.NONE, controller(activity).failure());
            assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
        });
    }

    private static void assertNotLoaded(NymVisitActivity activity) {
        assertEquals("0", text(activity.findViewById(R.id.request_counter_value)));
        assertEquals("NOT_LOADED", pageOutcome(activity));
        final var view = webView(activity);
        if (view != null) {
            assertNull(view.getUrl());
            assertTrue(view.getSettings().getBlockNetworkLoads());
            assertFalse(view.getSettings().getJavaScriptEnabled());
        }
    }

    private static void failIfRouteFailed(NymVisitActivity activity) {
        final var owner = controller(activity);
        assertNotNull(owner);
        assertEquals("Route summary " + text(activity.findViewById(R.id.viewer_route_summary)),
                NymVisitController.Failure.NONE, owner.failure());
    }

    private static void awaitStartAction(ActivityScenario<NymVisitActivity> scenario) {
        await(scenario, activity -> {
            final View start = activity.findViewById(R.id.nym_visit_start);
            return activity.hasWindowFocus() && pendingConfirmation(activity) == null
                    && start.isShown() && start.isEnabled();
        }, 20_000, "Foreground viewer with enabled Start and no pending confirmation");
    }

    private static String text(TextView view) { return view.getText().toString(); }

    private static String pageOutcome(NymVisitActivity activity) {
        final Object outcome = activity.findViewById(R.id.viewer_page_summary).getTag(R.id.viewer_page_summary);
        assertTrue("The page status must have a viewer observation", outcome instanceof Enum<?>);
        return ((Enum<?>) outcome).name();
    }

    private static void await(ActivityScenario<NymVisitActivity> scenario, Predicate<NymVisitActivity> ready,
                              long timeout, String stage) {
        final long deadline = SystemClock.elapsedRealtime() + timeout;
        final var observed = new AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, activity -> observed.set(ready.test(activity)));
            if (observed.get()) return;
            SystemClock.sleep(200);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail(stage + " did not complete");
    }

    private static NymVisitController controller(NymVisitActivity activity) {
        return readField(NymVisitActivity.class, activity, "controller", NymVisitController.class);
    }

    private static void awaitConfirmation(ActivityScenario<NymVisitActivity> scenario) {
        await(scenario, a -> StartChoiceChecks.ready(pendingConfirmation(a)), 5000, "Start actions laid out");
    }

    private static AlertDialog confirmation(NymVisitActivity activity) {
        final var dialog = pendingConfirmation(activity);
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static AlertDialog pendingConfirmation(NymVisitActivity activity) {
        return readField(NymVisitActivity.class, activity, "confirmation", AlertDialog.class);
    }

    private static WebView webView(NymVisitActivity activity) {
        return readField(WebActivity.class, activity, "webView", WebView.class);
    }

    /** The separately built acceptance copy can include a fixed, redacted Binder receipt. */
    private static String acceptanceStage(NymVisitController controller) {
        try {
            final var field = NymVisitController.class.getDeclaredField("acceptanceStage");
            field.setAccessible(true);
            return (String) field.get(controller);
        } catch (NoSuchFieldException ordinaryArtifact) {
            return null;
        } catch (IllegalAccessException inaccessible) {
            throw new AssertionError("Acceptance receipt inaccessible", inaccessible);
        }
    }

    private static <T> T readField(Class<?> owner, Object target, String name, Class<T> type) {
        try {
            final Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(target));
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(name + " unavailable", failure);
        }
    }
}
