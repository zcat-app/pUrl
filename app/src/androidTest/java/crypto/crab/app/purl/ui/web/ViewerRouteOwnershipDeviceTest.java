package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.security.NetworkSecurityPolicy;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;

/** Actual renderer/process-proxy ownership; controlled readiness is not native Tor evidence. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ViewerRouteOwnershipDeviceTest {
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private String oldLanguage;
    private Field directField;
    private OkHttpClient oldClient;
    private ArchivePolicyFixture origin;
    private ViewerOwnedSocksFixture socks;
    private TorFixtureController tor;
    private NativeFormProxyCoordinator previous, coordinator;
    private java.util.concurrent.ExecutorService recoveryWorker;
    private NativeRouteRuntime recoveryRuntime;
    private RecoveryBackend recoveryBackend;
    private final AtomicInteger recoveryFactories = new AtomicInteger();
    private final List<ActivityScenario<WebActivity>> scenarios = new ArrayList<>();
    private final IdentityHashMap<WebView,NativeFormProxyCoordinator.RouteLease> initialLeases = new IdentityHashMap<>();

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        origin = new ArchivePolicyFixture();
        for (String path : new String[]{"/one", "/two", "/conflict"})
            origin.html(path, "<!doctype html><title>" + path.substring(1) + "</title><link rel='icon' href='data:,'><p>Owned</p>");
        directField = TorUtils.class.getDeclaredField("httpClientNoTor");
        directField.setAccessible(true); oldClient = (OkHttpClient) directField.get(null);
        directField.set(null, origin.client);
        onMain(() -> { previous=NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Fixture may only replace an idle process coordinator",NativeFormProxyCoordinator.Availability.IDLE,previous.availability());
            NativeFormProxyCoordinator.setInstanceForTests(null); });
    }

    @After public void after() throws Exception {
        final List<Throwable> failures=new ArrayList<>();
        for(var scenario:new ArrayList<>(scenarios)) attemptCleanup(failures,() -> closeScenario(scenario));
        if(coordinator!=null) attemptCleanup(failures,() -> await(() -> onMainRead(() -> coordinator.availability()
                ==NativeFormProxyCoordinator.Availability.IDLE),"Actual proxy/broker drain",10000));
        if(recoveryWorker!=null) attemptCleanup(failures,() -> {
            recoveryWorker.shutdownNow(); assertTrue("Owned recovery worker retired",recoveryWorker.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS));
        });
        if(origin!=null) attemptCleanup(failures,origin::healthy);
        WebActivity.afterRendererDestroyForTests=null;
        attemptCleanup(failures,() -> onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(previous)));
        if(tor!=null) attemptCleanup(failures,tor::close);
        if(directField!=null) attemptCleanup(failures,() -> directField.set(null,oldClient));
        if(socks!=null) attemptCleanup(failures,socks::close);
        if(origin!=null) attemptCleanup(failures,origin::close);
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseTor(context,oldTor));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseJavascript(context,oldJs));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppLanguage(context,oldLanguage));
        throwCleanupFailures(failures);
    }

    @Test public void actualProviderCapabilityControlsOnlineAdmission() throws Exception {
        String selected=InstrumentationRegistry.getArguments().getString("purlExpectedSdk");
        assertTrue("The provider admission measurement requires exact API30 or API36", "30".equals(selected) || "36".equals(selected));
        assertEquals("Actual SDK must match selected provider cell",Integer.parseInt(selected),android.os.Build.VERSION.SDK_INT);
        assertNull("Actual provider measurement uses no controlled Tor fixture",tor);
        assertFalse(SharedPreferencesUtils.isAppUseTor(context));
        assertEquals(0,origin.connections.get()); assertEquals(0,count("/one"));
        final var controller=crypto.crab.app.purl.tor.TorController.get(context);
        Field nativeBackend=crypto.crab.app.purl.tor.TorController.class.getDeclaredField("backend"); nativeBackend.setAccessible(true);
        assertEquals("Retain production controller dependency","NativeBackend",nativeBackend.get(controller).getClass().getSimpleName());
        final var viewer=launch(false,"/one");
        final boolean supported=onMainRead(() -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));
        final var provider=onMainRead(WebView::getCurrentWebViewPackage);
        assertNotNull("Record the actual installed provider used by this renderer",provider);
        Field proxyBackend=NativeFormProxyCoordinator.class.getDeclaredField("backend"); proxyBackend.setAccessible(true);
        assertEquals("Actual proxy capability must use production AndroidX backend","AndroidBackend",proxyBackend.get(coordinator).getClass().getSimpleName());
        android.util.Log.i("PurlProviderAdmission","SDK="+android.os.Build.VERSION.SDK_INT+" provider="+provider.packageName
                +" version="+provider.versionName+" PROXY_OVERRIDE="+supported);
        if(supported) {
            rendered(viewer,"one"); rememberLease(viewer);
            assertEquals("Exact initial destination GET is delivered once",1,count("/one"));
            assertEquals(java.util.List.of("GET /one"),origin.receipts());
            BoundedActivityAction.onActivity(viewer,activity -> {
                NativeFormProxyCoordinator.RouteLease acquired=lease(web(activity));
                assertNotNull(acquired); assertEquals(NativeRouteIdentity.Policy.DIRECT_HTTP,acquired.identity().policy());
                assertTrue(acquired.isCurrent()); assertTrue(coordinator.isRouteReady(web(activity),acquired));
                assertEquals(origin.url("/one"),web(activity).getUrl());
                assertFalse(web(activity).getSettings().getJavaScriptEnabled());
            });
            android.util.Log.i("PurlProviderAdmission","branch=SUPPORTED_ADMISSION originGET="+count("/one")+" lease=true title=one");
        } else {
            await(() -> read(viewer,activity -> panel(activity)
                    && ((TextView)activity.findViewById(R.id.tor_connection_message)).getText().toString()
                    .equals(activity.getString(R.string.archive_direct_unsupported))),"Actual unsupported provider explains visible refusal");
            BoundedActivityAction.onActivity(viewer,activity -> {
                assertTrue(activity.findViewById(R.id.tor_connection_message).isShown());
                assertTrue(activity.findViewById(R.id.tor_retry).isShown());
                assertNull("Unsupported provider cannot grant a native route",lease(web(activity)));
                assertNull("Unsupported provider leaves no current WebView",web(activity));
                assertFalse("Unsupported provider leaves no current renderer",activity.hasRendererForTests());
            });
            SystemClock.sleep(500);
            assertEquals("Unsupported real provider sends no origin request",0,count("/one"));
            assertEquals(0,origin.receipts().size());
            assertEquals("No direct connection fallback for unsupported real provider",0,origin.connections.get());
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE,onMainRead(coordinator::availability));
            android.util.Log.i("PurlProviderAdmission","branch=UNSUPPORTED_REFUSAL originGET=0 originConnections=0 lease=false");
        }
    }

    @Test public void actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest() throws Exception {
        for (String language:new String[]{"en","cs","es","ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context,language));
            for (boolean preference : new boolean[]{false,true}) {
                assertTrue(SharedPreferencesUtils.setAppUseTor(context,preference));
                actualOnionOverrideCancelInCurrentLocale(preference);
            }
        }
    }
    private void actualOnionOverrideCancelInCurrentLocale(boolean preference) throws Exception {
        assertFalse("This acceptance cell requires actual native service absent in a fresh process",
                crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
        assertNotNull("Actual service inventory must be available",context.getSystemService(Context.ACTIVITY_SERVICE));
        assertEquals("Requested ordinary route preference",preference,SharedPreferencesUtils.isAppUseTor(context));
        assertNull("No synthetic Tor controller is installed by this method",tor);
        final var controller=crypto.crab.app.purl.tor.TorController.get(context);
        final Field started=crypto.crab.app.purl.tor.TorController.class.getDeclaredField("started"); started.setAccessible(true);
        final Field backend=crypto.crab.app.purl.tor.TorController.class.getDeclaredField("backend"); backend.setAccessible(true);
        assertEquals("Observe the actual production native backend","NativeBackend",backend.get(controller).getClass().getSimpleName());
        final BooleanSupplier bootstrapped=() -> onMainRead(() -> {
            try { return started.getBoolean(controller); }
            catch(IllegalAccessException failure) { throw new AssertionError(failure); }
        });
        assertFalse("A previously started controller is not a fresh-service acceptance cell",bootstrapped.getAsBoolean());
        final var initial=controller.snapshot();
        final String destination="http://"+ONION+"/cancel?exact=one&second=two#saved";
        final AtomicInteger destinationRequests=new AtomicInteger();
        // A regression must fail before an accidental unconfirmed direct connection or DNS lookup.
        directField.set(null,origin.client.newBuilder().addInterceptor(chain -> {
            destinationRequests.incrementAndGet(); throw new java.io.IOException("Unconfirmed entry attempted destination transport");
        }).build());
        final var viewer=ActivityScenario.<WebActivity>launch(new Intent(context,WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,destination));
        scenarios.add(viewer); onMain(() -> coordinator=NativeFormProxyCoordinator.getInstance(context));
        final var actual=new AtomicReference<WebActivity>();
        try {
            await(() -> read(viewer,activity -> {
                actual.set(activity);
                try {
                    Field field=WebActivity.class.getDeclaredField("onionOverrideDialog"); field.setAccessible(true);
                    var dialog=(androidx.appcompat.app.AlertDialog)field.get(activity);
                    if(dialog==null || !dialog.isShowing()) return false;
                    assertEquals(SharedPreferencesUtils.getAppLanguage(context),activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                    // Exact destination and required Tor route must be disclosed, with the complete warning and both answers (P-054 cycle 8 composition)
                    final String missing=crypto.crab.app.purl.OnionDisclosure.problem(activity,dialog,destination,true);
                    if("destination not visible".equals(missing)) return false;
                    assertNull("Exact destination and required Tor route must be disclosed: "+missing,missing);
                    return true;
                } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); }
            }),"Actual onion Open/Cancel dialog before authorization");
            SystemClock.sleep(350);
            assertFalse("Showing the dialog cannot bootstrap native Tor",bootstrapped.getAsBoolean());
            assertFalse(crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class));
            assertSame(initial,controller.snapshot());
            assertEquals(0,destinationRequests.get()); assertEquals(0,origin.connections.get());
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE,onMainRead(coordinator::availability));
            BoundedActivityAction.onActivity(viewer,activity -> {
                try {
                    Field field=WebActivity.class.getDeclaredField("onionOverrideDialog"); field.setAccessible(true);
                    var dialog=(androidx.appcompat.app.AlertDialog)field.get(activity);
                    assertNotNull(dialog); assertTrue(dialog.isShowing());
                    assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
                } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
            await(() -> actual.get().isDestroyed(),"Explicit Cancel destroys the actual current viewer");
            SystemClock.sleep(350);
            assertFalse("Cancel cannot start a delayed native Tor service",bootstrapped.getAsBoolean());
            assertFalse(crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class));
            assertSame(initial,controller.snapshot());
            assertEquals("Cancel retains the global route preference",preference,SharedPreferencesUtils.isAppUseTor(context));
            assertFalse(SharedPreferencesUtils.isAppUseJavascript(context));
            assertFalse(SharedPreferencesUtils.isAppUseSafeBrowsing(context));
            assertEquals(0,destinationRequests.get()); assertEquals(0,origin.connections.get());
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE,onMainRead(coordinator::availability));
        } finally {
            closeScenario(viewer);
        }
    }

    @Test public void actualDirectCohortOwnsBothScriptlessRenderersAndRejectsTor() throws Exception {
        requireProvider(); controlledTor();
        ActivityScenario<WebActivity> first = launchSeparateTask(false, "/one"); rendered(first, "one");
        rememberLease(first);
        ActivityScenario<WebActivity> second = launchSeparateTask(false, "/two"); rendered(second, "two");
        rememberLease(second);
        final int survivorTask=read(second,WebActivity::getTaskId);
        final WebActivity survivor=read(second,a -> a);
        final WebView survivorView=read(second,ViewerRouteOwnershipDeviceTest::web);
        assertCohort(first, second, NativeRouteIdentity.Policy.DIRECT_HTTP);
        int before = origin.receipts().size();
        ActivityScenario<WebActivity> conflict = launchRejectedCandidate(first,second,true);
        assertEquals(before, origin.receipts().size());
        assertEquals("No direct-to-Tor cohort stealing", 0, socks.connects.get());
        assertCohort(first, second, NativeRouteIdentity.Policy.DIRECT_HTTP);
        // The surviving owner still sends on its original route after the conflicting launch.
        closeScenario(conflict);
        moveOwnTaskToFront(second,survivorTask,survivor,survivorView);
        awaitOwnerForeground(second,survivorTask);
        BoundedActivityAction.onActivity(second,a -> {
            assertSame("Foreground selection preserves exact owner",survivor,a);
            assertSame("Foreground selection preserves exact renderer",survivorView,web(a)); assertTrue(a.hasWindowFocus());
            android.util.Log.i("P049ViewerFixture","ownerForeground "+ownerDiagnostic(a));
        });
        await(() -> read(second,a -> lease(web(a))!=null && coordinator.isRouteReady(web(a),lease(web(a)))),
                "Surviving actual renderer regains its exact current lease");
        rememberLease(second);
        explicitReload(second, false); await(() -> count("/two") == 2, "Surviving Direct owner sends");
        assertEquals(0, count("/conflict"));
    }

    @Test public void actualTorCohortUsesSameProxyAndRejectsDirectWithoutStealing() throws Exception {
        requireProvider(); controlledTor();
        ActivityScenario<WebActivity> first = launchSeparateTask(true, "/one"); rendered(first, "one");
        rememberLease(first);
        ActivityScenario<WebActivity> second = launchSeparateTask(true, "/two"); rendered(second, "two");
        rememberLease(second);
        final int survivorTask=read(second,WebActivity::getTaskId);
        final WebActivity survivor=read(second,a -> a);
        final WebView survivorView=read(second,ViewerRouteOwnershipDeviceTest::web);
        assertCohort(first, second, NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION);
        assertTrue("Real selected SOCKS client reached local origin", socks.connects.get() >= 2);
        int before = origin.receipts().size();
        ActivityScenario<WebActivity> conflict = launchRejectedCandidate(first,second,false);
        BoundedActivityAction.onActivity(conflict, activity ->
                assertFalse("The blocked card owns the visible reason", activity.findViewById(R.id.viewer_route_reason).isShown()));
        assertEquals(before, origin.receipts().size());
        assertCohort(first, second, NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION);
        closeScenario(conflict);
        moveOwnTaskToFront(second,survivorTask,survivor,survivorView);
        awaitOwnerForeground(second,survivorTask);
        BoundedActivityAction.onActivity(second,a -> {
            assertSame("Foreground selection preserves exact owner",survivor,a);
            assertSame("Foreground selection preserves exact renderer",survivorView,web(a)); assertTrue(a.hasWindowFocus());
            android.util.Log.i("P049ViewerFixture","ownerForeground "+ownerDiagnostic(a));
        });
        await(() -> read(second,a -> lease(web(a))!=null && coordinator.isRouteReady(web(a),lease(web(a)))),
                "Surviving actual renderer regains its exact current lease");
        rememberLease(second);
        explicitReload(second, true); await(() -> count("/two") == 2, "Surviving Tor owner sends");
        assertEquals(0, count("/conflict"));
    }

    @Test public void samePortNewGenerationRevokesOldLeaseAndRetryCannotReplay() throws Exception {
        requireProvider(); controlledTor();
        ActivityScenario<WebActivity> viewer = launch(true, "/one"); rendered(viewer, "one");
        NativeFormProxyCoordinator.RouteLease oldLease = read(viewer, a -> lease(web(a)));
        WebView retiredView = read(viewer, ViewerRouteOwnershipDeviceTest::web);
        android.webkit.WebViewClient retiredClient = read(viewer, a -> web(a).getWebViewClient());
        long oldGeneration = tor.controller().requireReadyRoute().generation;
        InetSocketAddress endpoint = tor.controller().requireReadyRoute().endpoint;
        int before = count("/one");
        tor.markUnavailable();
        await(() -> !oldLease.isCurrent(), "Old native generation revoked");
        await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),
                "Retired actual renderer releases and old proxy drains before Retry");
        tor.recover();
        assertEquals(endpoint, tor.controller().requireReadyRoute().endpoint);
        assertTrue(tor.controller().requireReadyRoute().generation > oldGeneration);
        BoundedActivityAction.onActivity(viewer, a -> a.findViewById(R.id.tor_retry).performClick());
        await(() -> read(viewer, a -> a.findViewById(R.id.tor_load_page).getVisibility() == View.VISIBLE), "Recovery offers explicit Load");
        SystemClock.sleep(500);
        assertEquals("Recovery/Retry never replays the retired GET", before, count("/one"));
        assertFalse(oldLease.isCurrent());
        android.webkit.WebResourceRequest late = new android.webkit.WebResourceRequest() {
            @Override public android.net.Uri getUrl() { return android.net.Uri.parse(origin.url("/one")); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return "GET"; }
            @Override public java.util.Map<String,String> getRequestHeaders() { return java.util.Map.of(); }
        };
        android.webkit.WebResourceResponse rejected = retiredClient.shouldInterceptRequest(retiredView, late);
        assertNotNull("A retired actual-renderer callback returns refusal", rejected);
        if (rejected.getData() != null) rejected.getData().close();
        assertEquals("Late old-renderer callback cannot send on the replacement transport", before, count("/one"));
        BoundedActivityAction.onActivity(viewer, a -> assertTrue(a.findViewById(R.id.tor_load_page).performClick()));
        await(() -> count("/one") == before + 1, "Only explicit Load sends a new GET");
        rendered(viewer, "one");
    }

    @Test public void sameGenerationReplacedExactClientRefusesLateRendererCallbackWithoutSend() throws Exception {
        requireProvider(); controlledTor(); ActivityScenario<WebActivity> viewer=launch(true,"/one"); rendered(viewer,"one");
        NativeFormProxyCoordinator.RouteLease lease=read(viewer,a -> lease(web(a)));
        WebView retired=read(viewer,ViewerRouteOwnershipDeviceTest::web);
        android.webkit.WebViewClient callback=read(viewer,a -> web(a).getWebViewClient());
        var authority=tor.controller().requireReadyRoute(); int before=count("/one");
        try(var changed=new ViewerTransportReplacement(tor.controller(),authority.client().newBuilder().build())) {
            assertEquals(authority.generation,tor.controller().requireReadyRoute().generation);
            assertEquals(authority.endpoint,tor.controller().requireReadyRoute().endpoint);
            assertFalse("Same generation/port is insufficient when selected client identity changes",authority.isCurrent());
            assertFalse(lease.isCurrent());
            android.webkit.WebResourceResponse refusal=callback.shouldInterceptRequest(retired,request(origin.url("/one")));
            assertNotNull(refusal); if(refusal.getData()!=null) refusal.getData().close();
            assertEquals("Preconnection transport check sends zero on replacement",before,count("/one"));
        }
    }

    @Test public void actualDestroyCompletesBeforeNativeMemberReleaseAndProxyDrain() throws Exception {
        requireProvider(); ActivityScenario<WebActivity> viewer = launch(false, "/one"); rendered(viewer, "one");
        WebView owned = read(viewer, ViewerRouteOwnershipDeviceTest::web);
        AtomicReference<Boolean> stillMember = new AtomicReference<>(); AtomicInteger completed = new AtomicInteger();
        WebActivity.afterRendererDestroyForTests = destroyed -> { if (destroyed == owned) {
            stillMember.set(hasMember(destroyed)); completed.incrementAndGet();
        } };
        closeScenario(viewer);
        assertEquals("Actual destroy returned once", 1, completed.get());
        assertEquals("Member release must follow actual destroy", Boolean.TRUE, stillMember.get());
        await(() -> onMainRead(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE), "Actual clear and broker stop receipt");
        assertFalse(onMainRead(() -> hasMember(owned)));
    }

    @Test public void unsupportedFailedAndLateProxyCompletionNeverSendDirect() throws Exception {
        for(int mode=0;mode<3;mode++) {
            final NegativeBackend backend=new NegativeBackend(mode);
            onMain(() -> coordinator=new NativeFormProxyCoordinator(backend));
            onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(coordinator));
            ActivityScenario<WebActivity> viewer=launch(false,"/conflict");
            Throwable primary=null;
            try {
                final int message=mode==0?R.string.archive_direct_unsupported:R.string.archive_direct_failed;
                if(mode<2) await(() -> read(viewer,a -> panel(a) && ((TextView)a.findViewById(R.id.tor_connection_message))
                        .getText().toString().equals(a.getString(message))),"Exact visible Direct proxy failure");
                else {
                    await(() -> backend.applies.get()==1,"Proxy completion deliberately held");
                    await(() -> read(viewer,a -> panel(a) && ((TextView)a.findViewById(R.id.tor_connection_message)).getText()
                            .toString().equals(a.getString(R.string.archive_direct_failed))),"Hung proxy visibly times out without send",14000);
                }
                BoundedActivityAction.onActivity(viewer,a -> {
                    assertTrue(a.findViewById(R.id.tor_retry).isShown());
                    assertFalse("A failed pending owner is actually retired",a.hasRendererForTests());
                    assertNull("No failed renderer survives for indefinite reacquisition",web(a));
                });
                assertEquals(0,count("/conflict")); assertEquals(0,origin.connections.get());
                if(mode==2) {
                    viewer.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
                    onMain(backend::complete);
                    viewer.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
                }
                SystemClock.sleep(500);
                assertEquals("No request after unsupported/failed/stale apply "+mode,0,count("/conflict"));
                assertEquals("No direct connection fallback",0,origin.connections.get());
            } catch(Exception|AssertionError failure) { primary=failure; throw failure; }
            finally {
                final List<Throwable> failures=new ArrayList<>();
                // Retire the exact renderer before unwinding ONLY this fixture's held application.
                attemptCleanup(failures,() -> closeScenario(viewer));
                attemptCleanup(failures,() -> onMain(backend::complete));
                attemptCleanup(failures,() -> await(() -> onMainRead(() -> coordinator.availability()
                        ==NativeFormProxyCoordinator.Availability.IDLE),"Negative fixture retirement"));
                attemptCleanup(failures,() -> assertEquals("Fixture unwind never sends",0,count("/conflict")));
                if(primary!=null) { for(Throwable failure:failures) primary.addSuppressed(failure); }
                else throwCleanupFailures(failures);
            }
        }
    }

    @Test public void oneTimePartialApplyFailureRecoversOnlyThroughRetryThenLoad() throws Exception {
        pendingFailureRecovery(0,false);
    }
    @Test public void oneTimeBrokerConstructionFailureDestroysPendingOwnerBeforeRecovery() throws Exception {
        pendingFailureRecovery(1,false);
    }
    @Test public void pendingApplyTimeoutDestroysOwnerAndLateCompletionCannotReplay() throws Exception {
        pendingFailureRecovery(2,false);
    }
    @Test public void pendingTorInvalidationDestroysOwnerBeforeExplicitRecovery() throws Exception {
        pendingFailureRecovery(3,true);
    }

    private void pendingFailureRecovery(int mode,boolean useTor) throws Exception {
        requireProvider(); if(useTor) controlledTor(); installRecovery(mode,null,null);
        final AtomicReference<WebView> destroyed=new AtomicReference<>();
        WebActivity.afterRendererDestroyForTests=view -> {
            assertTrue("Old member is retained until actual WebView.destroy returns",hasMember(view)); destroyed.set(view);
        };
        final var viewer=launch(useTor,"/conflict");
        Throwable primary=null;
        try {
            if(mode==3) {
                await(() -> recoveryBackend.applies.get()==1,"Actual apply pending before transport loss");
                BoundedActivityAction.onActivity(viewer,a -> {
                    try {
                        final Field rendererField=WebActivity.class.getDeclaredField("renderer"); rendererField.setAccessible(true);
                        final Object owner=rendererField.get(a);
                        final Field transportField=owner.getClass().getDeclaredField("transport"); transportField.setAccessible(true);
                        final var captured=(crypto.crab.app.purl.tor.TorController.ReadyRoute)transportField.get(owner);
                        assertNotNull("Pending owner retains exact Tor authority before grant",captured);
                        assertTrue(captured.isCurrent()); assertSame(tor.controller().requireReadyRoute().client(),captured.client());
                    } catch(ReflectiveOperationException|java.io.IOException failure) { throw new AssertionError(failure); }
                });
                tor.markUnavailable();
            }
            await(() -> destroyed.get()!=null && read(viewer,a -> !a.hasRendererForTests() && a.findViewById(R.id.tor_retry).isShown()),
                    "Failed initial owner destroyed and visible Retry",mode==2?14000:10000);
            assertFalse(hasMember(destroyed.get())); assertEquals(0,count("/conflict")); assertEquals(0,origin.connections.get());
            if(mode==2 || mode==3) {
                await(() -> onMainRead(() -> recoveryBackend.pending!=null),"Actual held provider completion captured");
                onMain(recoveryBackend::complete);
            }
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Old clear and true broker stop");
            if(useTor) tor.recover();
            // Recovery callbacks and prior initial navigation still must not visit.
            assertEquals(0,count("/conflict"));
            BoundedActivityAction.onActivity(viewer,a -> { assertTrue(a.findViewById(R.id.tor_retry).isShown()); a.findViewById(R.id.tor_retry).performClick(); });
            await(() -> read(viewer,a -> a.hasRendererForTests() && a.findViewById(R.id.tor_load_page).isShown()),"New empty current route offers Load");
            assertEquals("Retry sends no destination GET",0,count("/conflict"));
            BoundedActivityAction.onActivity(viewer,a -> {
                assertNotSame(destroyed.get(),web(a)); assertTrue(coordinator.isRouteReady(web(a),lease(web(a))));
                assertTrue(a.findViewById(R.id.tor_load_page).performClick());
            });
            rendered(viewer,"conflict"); assertEquals("Explicit Load sends exactly one fresh GET",1,count("/conflict"));
            WebActivity.afterRendererDestroyForTests=null;
        } catch(Exception|AssertionError failure) { primary=failure; throw failure; }
        finally {
            if(mode==2 || mode==3) {
                final List<Throwable> failures=new ArrayList<>();
                // Actual destruction precedes unholding even when the method predicate fails.
                attemptCleanup(failures,() -> closeScenario(viewer));
                attemptCleanup(failures,() -> onMain(recoveryBackend::complete));
                if(primary!=null) { for(Throwable failure:failures) primary.addSuppressed(failure); }
                else throwCleanupFailures(failures);
            }
        }
    }

    @Test public void firstLoadDirectRendererTerminationShowsRecoveryWithoutReplay() throws Exception {
        firstLoadRendererTermination(false);
    }
    @Test public void firstLoadTorRendererTerminationShowsRecoveryWithoutReplay() throws Exception {
        firstLoadRendererTermination(true);
    }
    private void firstLoadRendererTermination(boolean useTor) throws Exception {
        if(android.os.Build.VERSION.SDK_INT<29) throw new AssertionError("Actual renderer-process API unavailable");
        assertEquals("Actual renderer termination cell is API36",36,android.os.Build.VERSION.SDK_INT); requireProvider();
        final var entered=new java.util.concurrent.CountDownLatch(1);
        final var release=new java.util.concurrent.CountDownLatch(1);
        final var first=new java.util.concurrent.atomic.AtomicBoolean(true);
        final OkHttpClient held=origin.client.newBuilder().addInterceptor(chain -> {
            final var response=chain.proceed(chain.request());
            if(chain.request().url().encodedPath().equals("/one") && first.compareAndSet(true,false)) {
                entered.countDown();
                try { if(!release.await(4,java.util.concurrent.TimeUnit.SECONDS)) { response.close(); throw new java.io.IOException("Owned first response deadline"); } }
                catch(InterruptedException cancelled) { response.close(); Thread.currentThread().interrupt(); throw new java.io.IOException("Owned first response cancelled"); }
            }
            return response;
        }).build();
        directField.set(null,held);
        if(useTor) {
            socks=new ViewerOwnedSocksFixture(origin.url("/"));
            tor=new TorFixtureController(socks.endpoint(),endpoint -> held.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS,endpoint)).build());
        }
        final AtomicReference<WebView> destroyed=new AtomicReference<>();
        WebActivity.afterRendererDestroyForTests=view -> { assertTrue(hasMember(view)); destroyed.set(view); };
        final var viewer=launch(useTor,"/one");
        try {
            assertTrue("Owned actual first response reached before finish",entered.await(3,java.util.concurrent.TimeUnit.SECONDS));
            BoundedActivityAction.onActivity(viewer,a -> {
                assertNotNull(lease(web(a))); assertTrue(lease(web(a)).isCurrent());
                assertFalse("First load is not finished",(Boolean)fieldValue(a,"pageLoaded"));
                final var process=web(a).getWebViewRenderProcess();
                assertNotNull("Actual provider must expose its renderer",process);
                android.util.Log.i("P049RecoveryFixture","actualRendererTerminationRequested=true; tor="+useTor);
                assertTrue("Actual renderer termination requested",process.terminate());
            });
            await(() -> destroyed.get()!=null && read(viewer,a -> !a.hasRendererForTests() && a.findViewById(R.id.tor_retry).isShown()),"Actual render-process-gone offers Retry");
            release.countDown(); assertFalse(hasMember(destroyed.get()));
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Lost renderer destruction, proxy clear and actual stop");
            assertEquals("Interrupted first request never replays",1,count("/one"));
            BoundedActivityAction.onActivity(viewer,a -> a.findViewById(R.id.tor_retry).performClick());
            await(() -> read(viewer,a -> a.findViewById(R.id.tor_load_page).isShown()),"Explicit recovery offers new Load");
            assertEquals("Retry cannot replay",1,count("/one"));
            BoundedActivityAction.onActivity(viewer,a -> { assertNotSame(destroyed.get(),web(a)); assertTrue(lease(web(a)).isCurrent()); a.findViewById(R.id.tor_load_page).performClick(); });
            rendered(viewer,"one"); assertEquals(2,count("/one"));
        } finally { release.countDown(); WebActivity.afterRendererDestroyForTests=null; }
    }

    @Test public void productionRetryRechecksRealBlockedBrokerWithoutReplacementOrReplay() throws Exception {
        requireProvider(); final var entered=new java.util.concurrent.CountDownLatch(1); final var release=new java.util.concurrent.CountDownLatch(1);
        installRecovery(4,entered,release); final var socket=new java.net.Socket();
        try {
            final var viewer=launch(false,"/one"); rendered(viewer,"one");
            final WebView old=read(viewer,ViewerRouteOwnershipDeviceTest::web); final var oldLease=onMainRead(() -> lease(old));
            socket.connect(oldLease.endpoint(),1000); socket.setSoTimeout(1000);
            socket.getOutputStream().write(new byte[]{5,1,0}); assertEquals(5,socket.getInputStream().read()); assertEquals(0,socket.getInputStream().read());
            socket.getOutputStream().write(new byte[]{5,1,0,1,127,0,0,1,1,(byte)187});
            assertTrue("Owned real broker connector entered",entered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            onMain(recoveryRuntime::retire);
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED)
                    && recoveryBackend.cleared.get()==1
                    && read(viewer,a -> !a.hasRendererForTests() && a.findViewById(R.id.tor_retry).isShown()),"Actual slow connector stays retained after renderer destruction/clear");
            assertFalse(hasMember(old)); assertFalse(oldLease.isCurrent()); assertEquals(1,recoveryFactories.get());
            BoundedActivityAction.onActivity(viewer,a -> { assertTrue(a.findViewById(R.id.tor_retry).isShown()); for(int i=0;i<20;i++) a.findViewById(R.id.tor_retry).performClick(); });
            viewer.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); viewer.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED)
                    && read(viewer,a -> a.findViewById(R.id.tor_retry).isShown()),"Coalesced true blocked receipt remains actionable refusal");
            assertEquals("No replacement while original worker lives",1,recoveryFactories.get()); assertEquals(1,count("/one"));
            release.countDown();
            await(() -> brokerStopped(recoveryBackend.oldBroker),"Actual owned broker workers finish before next Retry");
            BoundedActivityAction.onActivity(viewer,a -> a.findViewById(R.id.tor_retry).performClick());
            await(() -> read(viewer, activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                return load.isShown() && load.isEnabled();
            }), "Verified retirement makes the separate Load usable");
            assertEquals(2,recoveryFactories.get()); assertEquals("Recovery sends no request",1,count("/one"));
            BoundedActivityAction.onActivity(viewer,a -> a.findViewById(R.id.tor_load_page).performClick()); rendered(viewer,"one"); assertEquals(2,count("/one"));
        } finally { release.countDown(); socket.close(); }
    }

    @Test public void recreatedDirectWaitsForItsRetiringBrokerAndStillRequiresExplicitLoad() throws Exception {
        requireProvider();
        installRecovery(5, null, null);
        final var viewer = launch(false, "/one");
        rendered(viewer, "one");
        final WebView original = read(viewer, ViewerRouteOwnershipDeviceTest::web);
        try {
            viewer.recreate();
            await(() -> onMainRead(() -> recoveryBackend.heldClear != null), "Original proxy clear is awaiting its receipt");
            assertEquals(1, count("/one"));
            assertEquals(1, recoveryFactories.get());
            assertFalse(read(viewer, activity -> activity.findViewById(R.id.tor_retry).isShown()));
            onMain(recoveryBackend::complete);
            await(() -> read(viewer, activity -> {
                final View load = activity.findViewById(R.id.tor_load_page);
                return load.isShown() && load.isEnabled();
            }), "The recreated viewer acquires its new route and offers a separate Load");
            assertNotSame(original, read(viewer, ViewerRouteOwnershipDeviceTest::web));
            assertEquals(2, recoveryFactories.get());
            assertEquals("Recreation never replays", 1, count("/one"));
            BoundedActivityAction.onActivity(viewer, activity ->
                    assertTrue(activity.findViewById(R.id.tor_load_page).performClick()));
            rendered(viewer, "one");
            assertEquals(2, count("/one"));
        } finally {
            onMain(recoveryBackend::complete);
        }
    }

    @Test public void freshDirectVisitChecksRetainedBrokerAndLoadsOnlyAfterRetirement() throws Exception {
        requireProvider();
        final var entered = new java.util.concurrent.CountDownLatch(1);
        final var release = new java.util.concurrent.CountDownLatch(1);
        installRecovery(4, entered, release);
        try (final var socket = new java.net.Socket()) {
            final var original = launch(false, "/one");
            rendered(original, "one");
            final var oldLease = read(original, activity -> lease(web(activity)));
            socket.connect(oldLease.endpoint(), 1000);
            socket.setSoTimeout(1000);
            socket.getOutputStream().write(new byte[]{5, 1, 0});
            assertEquals(5, socket.getInputStream().read());
            assertEquals(0, socket.getInputStream().read());
            socket.getOutputStream().write(new byte[]{5, 1, 0, 1, 127, 0, 0, 1, 1, (byte) 187});
            assertTrue("The original broker owns a held connector",
                    entered.await(2, java.util.concurrent.TimeUnit.SECONDS));
            closeScenario(original);
            await(() -> onMainRead(coordinator::availability) == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED,
                    "Closing retained the original unverified broker");
            assertFalse(oldLease.isCurrent());

            final var refused = launch(false, "/two");
            await(() -> read(refused, activity -> !activity.hasRendererForTests()
                            && activity.findViewById(R.id.tor_retry).isShown()),
                    "A fresh visit still refuses while the same broker has an occupied worker");
            closeScenario(refused);
            assertEquals(1, recoveryFactories.get());
            assertEquals(0, count("/two"));

            release.countDown();
            await(() -> brokerStopped(recoveryBackend.oldBroker), "The original owned broker actually stopped");
            assertEquals(NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED, onMainRead(coordinator::availability));

            final var fresh = launch(false, "/two");
            rendered(fresh, "two");
            assertEquals(2, recoveryFactories.get());
            assertEquals("The old page was never replayed", 1, count("/one"));
            assertEquals("Only the fresh visit loaded", 1, count("/two"));
            assertFalse(oldLease.isCurrent());
            assertTrue(read(fresh, activity -> lease(web(activity)).isCurrent()));
        } finally {
            release.countDown();
        }
    }

    @Test public void torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect() throws Exception {
        assertEquals("The positive script-choice notice check requires explicit SDK36", "36",
                InstrumentationRegistry.getArguments().getString("purlExpectedSdk"));
        assertEquals("Actual SDK must match the selected notice cell",36,android.os.Build.VERSION.SDK_INT);
        android.util.Log.i("P053PrivacyNotice","sdk="+android.os.Build.VERSION.SDK_INT+",abi="+android.os.Build.SUPPORTED_ABIS[0]
                +",is64Bit="+android.os.Process.is64Bit()+",page="+android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)+",hardware="+android.os.Build.HARDWARE);
        requireProvider();
        // The process coordinator retains its original TorController. Keep that controller
        // and SOCKS endpoint for the whole test, changing only the owned response fixture.
        var responses = new AtomicReference<okhttp3.Interceptor>(chain -> chain.proceed(chain.request()));
        socks = new ViewerOwnedSocksFixture(origin.url("/"));
        tor = new TorFixtureController(socks.endpoint(), endpoint -> origin.client.newBuilder()
                .proxy(new Proxy(Proxy.Type.SOCKS, endpoint))
                .addInterceptor(chain -> responses.get().intercept(chain)).build());
        for(String language:new String[]{"en","cs","es","ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context,language)); SharedPreferencesUtils.setAppUseJavascript(context,false);
            final int beforeOff=count("/one"); final var localized=launch(true,"/one"); rendered(localized,"one");
            awaitNativeNotice(localized);
            BoundedActivityAction.onActivity(localized,a -> { assertEquals(language,a.getResources().getConfiguration().getLocales().get(0).getLanguage()); assertPrivacyNotice(a,true); });
            verifyFullPrivacyWarning(localized);
            assertEquals("Notice does not add a request",beforeOff+1,count("/one")); closeScenario(localized);
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Localized off owner drains");
            SharedPreferencesUtils.setAppUseJavascript(context,true); final int beforeOn=count("/two"); final var enabled=launch(true,"/two");
            await(() -> read(enabled,a -> fieldValue(a,"torJavaScriptDialog")!=null),"Visible actual script decision");
            awaitNativeNotice(enabled);
            recordTorHandoff(enabled, language, "pending");
            BoundedActivityAction.onActivity(enabled,a -> {
                assertPrivacyNotice(a,true); final var dialog=(androidx.appcompat.app.AlertDialog)fieldValue(a,"torJavaScriptDialog");
                assertNotNull(dialog); assertTrue(dialog.isShowing());
                final var enable = dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                assertTrue("The actual Enable action is shown and enabled", enable.isShown() && enable.isEnabled());
                assertTrue(enable.performClick());
            });
            try {
                rendered(enabled,"two");
            } finally {
                recordTorHandoff(enabled, language, "renderer");
            }
            awaitNativeNotice(enabled);
            BoundedActivityAction.onActivity(enabled,a -> { assertTrue(web(a).getSettings().getJavaScriptEnabled()); assertPrivacyNotice(a,true); });
            verifyFullPrivacyWarning(enabled);
            assertEquals("Choice completes only original explicit visit",beforeOn+1,count("/two")); closeScenario(enabled);
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Localized on owner drains");
        }
        SharedPreferencesUtils.setAppUseJavascript(context,false); final var viewer=launch(true,"/one"); rendered(viewer,"one");
        awaitNativeNotice(viewer);
        BoundedActivityAction.onActivity(viewer,a -> assertPrivacyNotice(a,true));
        final int before=count("/one"); SharedPreferencesUtils.setAppUseJavascript(context,true);
        viewer.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); viewer.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
        awaitNativeNotice(viewer);
        BoundedActivityAction.onActivity(viewer,a -> {
            assertPrivacyNotice(a,true); assertFalse(web(a).getSettings().getJavaScriptEnabled());
            final var dialog=(androidx.appcompat.app.AlertDialog)fieldValue(a,"torJavaScriptDialog"); assertNotNull(dialog); assertTrue(dialog.isShowing());
            assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
        });
        assertEquals("Notice/script choice never replay a visit",before,count("/one"));
        final var retained = read(viewer, ViewerRouteOwnershipDeviceTest::web);
        crypto.crab.app.purl.ui.DelayedSettings.change(viewer, WebActivity.class, false, R.id.js_switch);
        assertFalse(SharedPreferencesUtils.isAppUseJavascript(context));
        crypto.crab.app.purl.ui.DelayedSettings.change(viewer, WebActivity.class, false, R.id.js_switch, R.id.tor_switch);
        assertFalse(SharedPreferencesUtils.isAppUseTor(context));
        assertTrue(SharedPreferencesUtils.isAppUseJavascript(context));
        BoundedActivityAction.onActivity(viewer, a -> {
            assertSame(retained, web(a));
            assertEquals(WebActivity.ViewerRoute.TOR, a.viewerRoute());
            assertFalse(web(a).getSettings().getJavaScriptEnabled());
            var choice = (androidx.appcompat.app.AlertDialog) fieldValue(a, "torJavaScriptDialog");
            assertNotNull(choice);
            assertTrue(choice.isShowing());
            assertTrue(choice.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
        });
        await(() -> read(viewer, a -> fieldValue(a, "torJavaScriptDialog") == null), "Explicit script choice completed");
        BoundedActivityAction.onActivity(viewer, a -> {
            assertSame(retained, web(a));
            assertFalse("Already committed without scripts", web(a).getSettings().getJavaScriptEnabled());
        });
        assertEquals("Delayed preference and consent cannot replay a visit", before, count("/one"));
        closeScenario(viewer); await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Tor notice owner drains");
        SharedPreferencesUtils.setAppUseJavascript(context,false); final var direct=launch(false,"/two"); rendered(direct,"two");
        BoundedActivityAction.onActivity(direct,a -> assertPrivacyNotice(a,false));
        closeScenario(direct);
        await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE), "Direct owner drains");
        acceptedOnionWarning(responses);
        android.util.Log.i("P053PrivacyNotice","completed=en,cs,es,ru;scripts=off,pending,on;direct=hidden");
    }

    private void recordTorHandoff(ActivityScenario<WebActivity> viewer, String language, String stage) {
        BoundedActivityAction.onActivity(viewer, a -> {
            final WebView view = web(a);
            final var acquired = view == null ? null : lease(view);
            android.util.Log.i("P053PrivacyNotice", language + "/" + stage
                    + " title=" + (view == null ? "no renderer" : view.getTitle())
                    + " progress=" + (view == null ? -1 : view.getProgress())
                    + " scripts=" + (view != null && view.getSettings().getJavaScriptEnabled())
                    + " choice=" + fieldValue(a, "torJavaScriptChoice")
                    + " initial=" + fieldValue(a, "initialNavigationPending")
                    + " loadRequired=" + fieldValue(a, "needsExplicitLoad")
                    + " routeFailure=" + fieldValue(a, "displayedRouteFailure")
                    + " lease=" + (acquired != null && acquired.isCurrent())
                    + " proxy=" + coordinator.availability()
                    + " transport=" + tor.controller().snapshot().state
                    + " gets=" + count("/two"));
        });
    }

    @Test public void compactTorWarningRevealsFullTextWhileDetailsAlreadyOpen() throws Exception {
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        final var args = InstrumentationRegistry.getArguments();
        assertEquals("36", args.getString("purlExpectedSdk"));
        final var skin = Appearance.Skin.valueOf(args.getString("purlTorWideSkin", "CLEAR"));
        final float scale = Float.parseFloat(args.getString("purlTorWideScale", "2.0"));
        final boolean capture = "true".equals(args.getString("purlTorWideCapture"));
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldProtection = SharedPreferencesUtils.isAppProtectScreenContent(context);
        requireProvider();
        controlledTor();
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        try {
            SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                    .mode(skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT));
            if (capture) SharedPreferencesUtils.setAppProtectScreenContent(context, false);
            assertTrue(automation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_90));
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, "cs"));
            final var viewer = launch(true, "/one");
            rendered(viewer, "one");
            await(() -> read(viewer, a -> {
                final var config = a.getResources().getConfiguration();
                final TorWarningLead banner = a.findViewById(R.id.tor_privacy_notice);
                return config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp
                        && Math.abs(config.fontScale - scale) < .01f && banner.isShown() && banner.isCompact()
                        && banner.getGlobalVisibleRect(new android.graphics.Rect());
            }), "Loaded Czech compact Tor banner in the selected landscape profile");
            final String imagePrefix = "tor-wide-" + skin.name().toLowerCase(java.util.Locale.ROOT) + "-" + Math.round(100 * scale);
            if (capture) captureTorWide(automation, imagePrefix + "-viewer");
            final int requests = count("/one");
            final var initialScroll = new java.util.concurrent.atomic.AtomicInteger();
            BoundedActivityAction.onActivity(viewer, a -> {
                final View open = a.findViewById(R.id.viewer_network_details_toggle);
                assertTrue(open.isShown() && open.performClick());
                final View address = a.findViewById(R.id.viewer_details_address);
                assertTrue(address.isShown() && address.performClick());
                final View inspection = a.findViewById(R.id.viewer_details_request_inspection);
                assertTrue(inspection.isShown() && inspection.performClick());
            });
            await(() -> read(viewer, a -> {
                final android.widget.ScrollView scroll = a.findViewById(R.id.viewer_details_scroll);
                return scroll.isShown() && scroll.canScrollVertically(1);
            }), "Real open Details scroll viewport");
            final var tapTarget = new android.graphics.Rect();
            BoundedActivityAction.onActivity(viewer, a -> {
                final android.widget.ScrollView scroll = a.findViewById(R.id.viewer_details_scroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                initialScroll.set(scroll.getScrollY());
                final View full = a.findViewById(R.id.viewer_privacy_full);
                assertTrue("The full warning starts out of view", !full.getGlobalVisibleRect(new android.graphics.Rect()));
                final TorWarningLead banner = a.findViewById(R.id.tor_privacy_notice);
                assertEquals(a.getString(R.string.tor_network_privacy_limits), banner.getContentDescription().toString());
                assertTrue("The warning remains a visible tap target beside the open pane", banner.getGlobalVisibleRect(tapTarget));
                final var pane = new android.graphics.Rect();
                assertTrue(scroll.getGlobalVisibleRect(pane));
                assertFalse("The Details pane leaves the warning tap target exposed", pane.contains(tapTarget.centerX(), tapTarget.centerY()));
                assertTrue("The fixed warning row fits both lines", banner.getLayout().getHeight()
                        <= banner.getHeight() - banner.getTotalPaddingTop() - banner.getTotalPaddingBottom());
            });
            tapTorWarning(automation, tapTarget);
            await(() -> read(viewer, a -> torWarningStartVisible(a, initialScroll.get())),
                    "Banner action automatically reveals the first line of the full warning in the existing pane");
            if (capture) captureTorWide(automation, imagePrefix + "-details");
            assertTrue("The full DNS warning stays in view after layout settles",
                    read(viewer, a -> torWarningStartVisible(a, initialScroll.get())));
            assertEquals("Reveal never loads another page", requests, count("/one"));
            closeScenario(viewer);
            await(() -> onMainRead(() -> coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE),
                    "Original Tor route and proxy retire");
            android.util.Log.i("P053PrivacyNotice", imagePrefix + " existing Details physical reveal completed; no replay");
        } finally {
            automation.setRotation(android.app.UiAutomation.ROTATION_UNFREEZE);
            SharedPreferencesUtils.updateAppearance(context, current -> oldAppearance);
            if (capture) SharedPreferencesUtils.setAppProtectScreenContent(context, oldProtection);
        }
    }

    private static boolean torWarningStartVisible(WebActivity activity, int priorScroll) {
        final android.widget.ScrollView scroll = activity.findViewById(R.id.viewer_details_scroll);
        final TextView full = activity.findViewById(R.id.viewer_privacy_full);
        assertTrue("Details stays open throughout reveal", scroll.isShown());
        assertEquals(activity.getString(R.string.tor_network_privacy_limits), full.getText().toString());
        final var bounds = new android.graphics.Rect();
        final var origin = new android.graphics.Point();
        final var layout = full.getLayout();
        if (scroll.getScrollY() >= priorScroll || layout == null || !full.getGlobalVisibleRect(bounds, origin)) return false;
        final int textTop = origin.y + full.getTotalPaddingTop();
        return textTop >= bounds.top - 1 && textTop + layout.getLineBottom(0) <= bounds.bottom + 1;
    }

    private void captureTorWide(android.app.UiAutomation automation, String name) throws Exception {
        // The layout assertions run before SurfaceFlinger publishes the composed frame.
        SystemClock.sleep(350);
        final var screen = automation.takeScreenshot();
        assertNotNull("Capture the actual viewer", screen);
        try (final var output = context.openFileOutput(name + ".png", Context.MODE_PRIVATE)) {
            assertTrue(screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            screen.recycle();
        }
    }

    private static void tapTorWarning(android.app.UiAutomation automation, android.graphics.Rect target) {
        final long down = SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            final var event = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                    target.centerX(), target.centerY(), 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try {
                assertTrue("Physical tap reaches the viewer window", automation.injectInputEvent(event, true));
            } finally {
                event.recycle();
            }
        }
    }

    private static boolean brokerStopped(NativeRouteBroker broker) {
        try { return broker.awaitStopped(1); }
        catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private static Object fieldValue(Object owner,String name) {
        try { Field f=WebActivity.class.getDeclaredField(name); f.setAccessible(true); return f.get(owner); }
        catch(ReflectiveOperationException unavailable) { throw new AssertionError(unavailable); }
    }
    private void acceptedOnionWarning(AtomicReference<okhttp3.Interceptor> responses) throws Exception {
        final var original = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                        .mode(skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
                checkOnionVisit(responses);
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> original));
        }
    }

    private void checkOnionVisit(AtomicReference<okhttp3.Interceptor> responses) throws Exception {
        final var direct = new AtomicInteger();
        final var requests = new AtomicInteger();
        final var release = new java.util.concurrent.CountDownLatch(1);
        final String destination = "http://" + ONION + "/notice";
        directField.set(null, origin.client.newBuilder().addInterceptor(chain -> {
            direct.incrementAndGet();
            throw new java.io.IOException("Unexpected Direct request");
        }).build());
        // Install after the preceding viewer and proxy have drained. Answer before DNS or I/O.
        responses.set(chain -> {
            var request = chain.request();
            int number = requests.incrementAndGet();
            if (!destination.equals(request.url().toString()) || !"GET".equals(request.method()))
                throw new java.io.IOException("Unexpected onion request");
            if (number == 2) {
                try {
                    if (!release.await(15, java.util.concurrent.TimeUnit.SECONDS))
                        throw new java.io.IOException("Held onion reload timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new java.io.IOException(interrupted);
                }
            }
            String html = "<!doctype html><title>notice" + number + "</title><link rel='icon' href='data:,'><p>Owned</p>";
            return new okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", "text/html").header("Cache-Control", "no-store")
                    .body(okhttp3.ResponseBody.create(html, okhttp3.MediaType.get("text/html"))).build();
        });
        try {
            assertFalse(SharedPreferencesUtils.isAppUseTor(context));
            var viewer = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, destination));
            scenarios.add(viewer);
            onMain(() -> coordinator = NativeFormProxyCoordinator.getInstance(context));
            await(() -> read(viewer, a -> fieldValue(a, "onionOverrideDialog")
                    instanceof androidx.appcompat.app.AlertDialog dialog && dialog.isShowing()), "Onion consent from Direct");
            assertEquals(0, requests.get());
            BoundedActivityAction.onActivity(viewer, a -> {
                assertEquals(WebActivity.ViewerRoute.DIRECT, a.viewerRoute());
                var dialog = (androidx.appcompat.app.AlertDialog) fieldValue(a, "onionOverrideDialog");
                assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
            });
            rendered(viewer, "notice1");
            assertOverrideWarning(viewer, ViewerPageState.Outcome.LOADED);
            assertEquals(1, requests.get());
            BoundedActivityAction.onActivity(viewer, a -> assertTrue(a.findViewById(R.id.action_reload).performClick()));
            await(() -> requests.get() == 2, "Explicit onion reload entered the controlled client");
            assertOverrideWarning(viewer, ViewerPageState.Outcome.LOADING);
            release.countDown();
            rendered(viewer, "notice2");
            assertOverrideWarning(viewer, ViewerPageState.Outcome.LOADED);
            BoundedActivityAction.onActivity(viewer, a -> {
                View dismiss = a.findViewById(R.id.tor_privacy_dismiss_button);
                assertTrue(dismiss.isShown() && dismiss.performClick());
                assertFalse(a.findViewById(R.id.tor_privacy_notice).isShown());
            });
            viewer.recreate();
            checkRecreatedOnion(viewer, requests);
            closeScenario(viewer);
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE), "Onion owner drains");
            assertFalse(SharedPreferencesUtils.isAppUseTor(context));
            assertEquals(0, direct.get());
            assertEquals("Only initial consent and explicit reload issue GET", 2, requests.get());
        } finally {
            release.countDown();
        }
    }

    private void checkRecreatedOnion(ActivityScenario<WebActivity> viewer, AtomicInteger requests) {
        try {
            // Like ViewerNetworkDisplayDeviceTest, only the previous broker's BUSY barrier
            // permits one explicit Retry. Retry must still leave Load to the user.
            await(() -> read(viewer, a -> a.findViewById(R.id.tor_load_page).isShown()
                    || a.findViewById(R.id.tor_retry).isShown()), "Recreated Tor viewer offers Load or refusal");
            boolean refused = read(viewer, a -> {
                View retry = a.findViewById(R.id.tor_retry);
                if (!retry.isShown()) return false;
                assertEquals(NativeFormProxyCoordinator.Failure.BUSY, fieldValue(a, "displayedRouteFailure"));
                TextView route = a.findViewById(R.id.viewer_route_summary);
                assertTrue(route.getText().toString().contains(a.getString(R.string.viewer_route_conflict)));
                assertTrue(retry.isEnabled());
                assertFalse(a.hasRendererForTests());
                assertFalse(a.findViewById(R.id.tor_load_page).isShown());
                return true;
            });
            assertEquals("Recreation cannot replay", 2, requests.get());
            if (refused) {
                await(() -> onMainRead(coordinator::availability) == NativeFormProxyCoordinator.Availability.IDLE,
                        "Previous Tor owner drains before explicit Retry");
                BoundedActivityAction.onActivity(viewer, a -> {
                    View retry = a.findViewById(R.id.tor_retry);
                    assertTrue(retry.isShown() && retry.isEnabled() && retry.performClick());
                });
            }
            await(() -> read(viewer, a -> {
                View load = a.findViewById(R.id.tor_load_page);
                return load.isShown() && load.isEnabled();
            }), "Explicit Load after recreation");
            assertEquals("Route recovery cannot replay", 2, requests.get());
            BoundedActivityAction.onActivity(viewer, a -> {
                assertEquals(WebActivity.ViewerRoute.TOR, a.viewerRoute());
                assertTrue(((InspectorWorkspace) fieldValue(a, "compactDebugger")).torWarningDismissed());
                assertFalse(a.findViewById(R.id.tor_privacy_notice).isShown());
                assertTrue(a.findViewById(R.id.viewer_network_details_toggle).performClick());
            });
            assertFullPrivacyWarning(viewer);
        } catch (AssertionError failure) {
            String state = read(viewer, a -> {
                View load = a.findViewById(R.id.tor_load_page), retry = a.findViewById(R.id.tor_retry);
                var inspector = (InspectorWorkspace) fieldValue(a, "compactDebugger");
                return "route=" + a.viewerRoute() + " proxy=" + coordinator.availability()
                        + " transport=" + tor.controller().snapshot().state + " renderer=" + a.hasRendererForTests()
                        + " recovery=" + (fieldValue(a, "routeRecovery") != null)
                        + " failure=" + fieldValue(a, "displayedRouteFailure")
                        + " problem=" + fieldValue(a, "displayedRouteProblem")
                        + " consent=" + (fieldValue(a, "onionOverrideDialog") != null)
                        + " panel=" + panel(a) + " required=" + fieldValue(a, "needsExplicitLoad")
                        + " load=" + load.isShown() + "/" + load.isEnabled()
                        + " retry=" + retry.isShown() + "/" + retry.isEnabled()
                        + " dock=" + a.findViewById(R.id.action_reload).isShown()
                        + " dismissed=" + (inspector == null ? "missing" : inspector.torWarningDismissed())
                        + " gets=" + requests.get();
            });
            throw new AssertionError("Recreated onion viewer: " + state, failure);
        }
    }

    private void assertOverrideWarning(ActivityScenario<WebActivity> viewer, ViewerPageState.Outcome state) {
        await(() -> read(viewer, a -> fieldValue(a, "displayedPage") instanceof ViewerPageState page
                && page.outcome() == state && a.findViewById(R.id.viewer_active_warnings).isShown()
                && !a.findViewById(R.id.viewer_notices).isShown()), "Fixed warning row during " + state);
        awaitNativeNotice(viewer);
        BoundedActivityAction.onActivity(viewer, a -> {
            assertEquals(WebActivity.ViewerRoute.TOR, a.viewerRoute());
            assertPrivacyNotice(a, true);
            assertTrue(a.findViewById(R.id.tor_privacy_notice).isClickable());
            assertNull(a.webDnsAction());
            assertTrue(a.findViewById(R.id.tor_privacy_notice).performClick());
        });
        await(() -> read(viewer, a -> a.findViewById(R.id.viewer_details_connection).isShown()), "Tor Details opened");
        BoundedActivityAction.onActivity(viewer, a -> {
            View connection = a.findViewById(R.id.viewer_details_connection);
            String expanded = a.getString(R.string.design_disclosure_expanded);
            if (!expanded.equals(connection.getStateDescription())) assertTrue(connection.performClick());
            assertEquals(expanded, connection.getStateDescription());
            var actions = new ArrayList<View>();
            a.findViewById(R.id.viewer_network_details).findViewsWithText(actions,
                    a.getString(R.string.web_dns_change), View.FIND_VIEWS_WITH_TEXT);
            for (View action : actions) assertFalse("No Direct DNS shortcut under Tor", action.isShown());
        });
        assertFullPrivacyWarning(viewer);
    }

    private void awaitNativeNotice(ActivityScenario<WebActivity> viewer) {
        await(() -> read(viewer,a -> {
            final TextView notice=a.findViewById(R.id.tor_privacy_notice);
            if(notice==null || notice.getWidth()<=0 || notice.getHeight()<=0 || !notice.isShown()) return false;
            notice.requestRectangleOnScreen(new android.graphics.Rect(0,0,notice.getWidth(),notice.getHeight()),true);
            final var rectangle=new android.graphics.Rect(); return notice.getGlobalVisibleRect(rectangle) && rectangle.width()>0 && rectangle.height()>0;
        }),"Native limitation notice is laid out and reachable by scrolling");
    }
    private static void assertPrivacyNotice(WebActivity activity,boolean visible) {
        final TorWarningLead notice=activity.findViewById(R.id.tor_privacy_notice); assertNotNull(notice);
        if (visible) ViewerDeviceDisclosures.assertTorLead(activity, notice);
        assertEquals(activity.getString(R.string.tor_network_privacy_limits),notice.getContentDescription().toString());
        assertEquals(visible?View.VISIBLE:View.GONE,notice.getVisibility());
        if(visible) {
            notice.requestRectangleOnScreen(new android.graphics.Rect(0,0,notice.getWidth(),notice.getHeight()),true);
            final var rectangle=new android.graphics.Rect();
            assertTrue(notice.isShown()); assertTrue("Native notice text intersects actual viewport",notice.getGlobalVisibleRect(rectangle) && rectangle.width()>0 && rectangle.height()>0);
        }
    }

    private void verifyFullPrivacyWarning(ActivityScenario<WebActivity> viewer) {
        BoundedActivityAction.onActivity(viewer, a -> assertTrue(a.findViewById(R.id.tor_privacy_notice).performClick()));
        assertFullPrivacyWarning(viewer);
    }

    private void assertFullPrivacyWarning(ActivityScenario<WebActivity> viewer) {
        await(() -> read(viewer, a -> {
            final TextView warning = a.findViewById(R.id.viewer_privacy_full);
            assertEquals(a.getString(R.string.tor_network_privacy_limits), warning.getText().toString());
            if (!warning.isShown() || warning.getWidth() <= 0 || warning.getHeight() <= 0) return false;
            warning.requestRectangleOnScreen(new android.graphics.Rect(0, 0, warning.getWidth(), warning.getHeight()), true);
            final var visible = new android.graphics.Rect();
            return warning.getGlobalVisibleRect(visible) && !visible.isEmpty();
        }), "Details reached from the banner shows the complete Tor warning");
        BoundedActivityAction.onActivity(viewer, a -> assertTrue(a.findViewById(R.id.viewer_details_close).performClick()));
    }

    private void installRecovery(int mode,java.util.concurrent.CountDownLatch entered,java.util.concurrent.CountDownLatch release) throws Exception {
        final Field backend=NativeFormProxyCoordinator.class.getDeclaredField("backend"); backend.setAccessible(true);
        recoveryBackend=new RecoveryBackend((NativeFormProxyCoordinator.Backend)backend.get(previous),mode);
        recoveryWorker=java.util.concurrent.Executors.newSingleThreadExecutor(action -> { final var thread=new Thread(action,"p049-owned-recovery"); thread.setDaemon(true); return thread; });
        onMain(() -> {
            final var main=new NativeRouteRuntime.Main() {
                @Override public void assertMainThread() { recoveryBackend.assertMainThread(); }
                @Override public void post(Runnable action) { recoveryBackend.post(action); }
            };
            recoveryRuntime=new NativeRouteRuntime(main,recoveryWorker,(identity,current,closed) -> {
                final int call=recoveryFactories.incrementAndGet();
                if(mode==1 && call==1) throw new java.io.IOException("Owned one-time broker construction refusal");
                final boolean useTor=identity.policy()==NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
                NativeRouteBroker.Connector connector=useTor?NativeRouteConnector.tor(identity.upstream()):NativeRouteConnector.direct();
                if(mode==4 && call==1) connector=(host,port,owner) -> {
                    final var upstream=new java.net.Socket(); if(!owner.own(upstream)) throw new java.io.IOException("Retired owner");
                    entered.countDown(); boolean interrupted=false;
                    while(true) { try { release.await(); break; } catch(InterruptedException cancelled) { interrupted=true; } }
                    if(interrupted) Thread.currentThread().interrupt(); return upstream;
                };
                final var broker=new NativeRouteBroker(useTor,current,connector,closed);
                if(mode==4 && call==1) recoveryBackend.oldBroker=broker;
                return broker;
            },250);
            coordinator=new NativeFormProxyCoordinator(recoveryBackend,null,recoveryRuntime); NativeFormProxyCoordinator.setInstanceForTests(coordinator);
        });
    }

    private static final class RecoveryBackend implements NativeFormProxyCoordinator.Backend {
        final NativeFormProxyCoordinator.Backend delegate; final int mode; final AtomicInteger applies=new AtomicInteger(), cleared=new AtomicInteger();
        volatile NativeRouteBroker oldBroker; Runnable pending, heldClear; boolean unheld;
        RecoveryBackend(NativeFormProxyCoordinator.Backend delegate,int mode) { this.delegate=delegate; this.mode=mode; }
        @Override public void assertMainThread() { delegate.assertMainThread(); }
        @Override public boolean isSupported() { return delegate.isSupported(); }
        @Override public void post(Runnable action) { delegate.post(action); }
        @Override public void apply(InetSocketAddress endpoint,Runnable completion) {
            final int call=applies.incrementAndGet();
            delegate.apply(endpoint,() -> { if(call==1 && (mode==2 || mode==3) && !unheld) pending=completion; else completion.run(); });
            if(mode==0 && call==1) throw new IllegalStateException("Owned one-time partial apply failure");
        }
        void complete() {
            unheld = true;
            final var completion = pending;
            pending = null;
            if (completion != null) delegate.post(completion);
            final var clear = heldClear;
            heldClear = null;
            if (clear != null) delegate.post(clear);
        }
        @Override public void clear(Runnable completion) {
            delegate.clear(() -> {
                final int call = cleared.incrementAndGet();
                if (mode == 5 && call == 1 && !unheld) heldClear = completion;
                else completion.run();
            });
        }
    }

    @Test public void scopedHttpRetainsOrdinaryPolicyAndSpecialEntriesNeverLaunchExternally() {
        NetworkSecurityPolicy policy = NetworkSecurityPolicy.getInstance();
        String baseline = InstrumentationRegistry.getArguments().getString("purlOrdinaryCleartextBaseline");
        assertTrue("Root must supply the measured unchanged-manifest baseline for this exact API cell",
                "true".equals(baseline) || "false".equals(baseline));
        boolean expected = Boolean.parseBoolean(baseline);
        assertEquals("Ordinary HTTP retains measured platform policy", expected, policy.isCleartextTrafficPermitted("ordinary.invalid"));
        assertEquals(expected, policy.isCleartextTrafficPermitted("127.0.0.1"));
        assertTrue("Onion HTTP has the declared domain scope", policy.isCleartextTrafficPermitted(ONION));
        assertTrue(policy.isCleartextTrafficPermitted("news." + ONION));
        List<Intent> launched = new ArrayList<>();
        Context capture = new ContextWrapper(context) {
            @Override public void startActivity(Intent intent) { launched.add(new Intent(intent)); }
        };
        for (String target : new String[]{"http://" + ONION + "/exact", "http://bad.onion/", "http://site.i2p/"}) {
            launched.clear(); onMain(() -> RequestUtils.websiteVisitRequest(capture, target, false));
            if(target.contains(ONION)) assertEquals("Supported onion entry opens exactly one app-owned viewer",1,launched.size());
            for (Intent intent : launched) {
                assertNotNull("Special destination must stay inside the app", intent.getComponent());
                assertEquals(WebActivity.class.getName(), intent.getComponent().getClassName());
                assertEquals(target, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            }
        }
        assertEquals("Entry classification never sends", 0, origin.connections.get());
    }

    private static android.webkit.WebResourceRequest request(String url) {
        return new android.webkit.WebResourceRequest() {
            @Override public android.net.Uri getUrl() { return android.net.Uri.parse(url); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return "GET"; }
            @Override public java.util.Map<String,String> getRequestHeaders() { return java.util.Map.of(); }
        };
    }
    private void requireProvider() {
        assertTrue("This runtime cell requires an actual provider with PROXY_OVERRIDE; unavailable is a failed gate", onMainRead(() -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)));
    }
    private void controlledTor() throws Exception {
        socks = new ViewerOwnedSocksFixture(origin.url("/"));
        tor = new TorFixtureController(socks.endpoint(), endpoint -> origin.client.newBuilder()
                .proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build());
    }
    private ActivityScenario<WebActivity> launch(boolean useTor,String path) { return launch(useTor,path,false); }
    private ActivityScenario<WebActivity> launchSeparateTask(boolean useTor,String path) { return launch(useTor,path,true); }
    private ActivityScenario<WebActivity> launch(boolean useTor,String path,boolean separateTask) {
        SharedPreferencesUtils.setAppUseTor(context,useTor);
        Intent intent=new Intent(context,WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,origin.url(path));
        if(separateTask) intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        ActivityScenario<WebActivity> result=ActivityScenario.launch(intent);
        scenarios.add(result); onMain(() -> coordinator=NativeFormProxyCoordinator.getInstance(context)); return result;
    }
    private void rendered(ActivityScenario<WebActivity> viewer, String title) {
        await(() -> read(viewer, a -> a.hasRendererForTests() && title.equals(web(a).getTitle())), "Actual renderer title " + title);
    }
    private void conflict(ActivityScenario<WebActivity> viewer) {
        await(() -> read(viewer, a -> panel(a) && ((TextView) a.findViewById(R.id.tor_connection_message)).getText()
                .toString().equals(a.getString(R.string.viewer_route_conflict))), "Visible incompatible-route conflict");
    }
    private static boolean panel(WebActivity activity) { return activity.findViewById(R.id.tor_connection_panel).getVisibility() == View.VISIBLE; }
    private void assertCohort(ActivityScenario<WebActivity> a, ActivityScenario<WebActivity> b, NativeRouteIdentity.Policy policy) {
        WebActivity firstActivity=read(a,activity -> activity),secondActivity=read(b,activity -> activity);
        assertNotSame("Two actual live Activities",firstActivity,secondActivity);
        assertNotEquals("Separate actual task ownership prevents scenario CLEAR_TASK eviction",firstActivity.getTaskId(),secondActivity.getTaskId());
        WebView first=read(a,ViewerRouteOwnershipDeviceTest::web),second=read(b,ViewerRouteOwnershipDeviceTest::web);
        assertNotSame(first,second);
        onMain(() -> {
            assertFalse(firstActivity.isDestroyed()); assertFalse(firstActivity.isFinishing());
            assertFalse(secondActivity.isDestroyed()); assertFalse(secondActivity.isFinishing());
            assertTrue((firstActivity.getIntent().getFlags()&Intent.FLAG_ACTIVITY_MULTIPLE_TASK)!=0);
            assertTrue((secondActivity.getIntent().getFlags()&Intent.FLAG_ACTIVITY_MULTIPLE_TASK)!=0);
            try { Field proxy=WebActivity.class.getDeclaredField("nativeFormsProxy"); proxy.setAccessible(true);
                assertSame("First WebView is in this process coordinator",coordinator,proxy.get(firstActivity));
                assertSame("Second WebView is in the same process coordinator",coordinator,proxy.get(secondActivity));
            } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); }
            NativeFormProxyCoordinator.RouteLease one = initialLeases.get(first), two = initialLeases.get(second);
            assertNotNull("Every online scriptless renderer owns a native lease before form consent", one); assertNotNull(two);
            assertEquals(policy, one.identity().policy()); assertEquals(one.identity(), two.identity()); assertEquals(one.endpoint(), two.endpoint());
            assertTrue("Paused renderer retains native member ownership", hasMember(first));
            assertTrue("Second actual renderer joins the same native cohort", hasMember(second));
            assertEquals(NativeFormProxyCoordinator.Availability.READY, coordinator.availability());
            try { Field members=NativeFormProxyCoordinator.class.getDeclaredField("members"); members.setAccessible(true);
                assertEquals("Incompatible candidate cannot join or evict this two-renderer cohort",2,((IdentityHashMap<?,?>)members.get(coordinator)).size());
            } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); }
            assertFalse(first.getSettings().getJavaScriptEnabled()); assertFalse(second.getSettings().getJavaScriptEnabled());
        });
    }
    private ActivityScenario<WebActivity> launchRejectedCandidate(ActivityScenario<WebActivity> first,
                                                                  ActivityScenario<WebActivity> second,boolean useTor) {
        WebActivity one=read(first,a -> a),two=read(second,a -> a);
        WebView firstView=read(first,ViewerRouteOwnershipDeviceTest::web),secondView=read(second,ViewerRouteOwnershipDeviceTest::web);
        final AtomicReference<WebView> destroyed=new AtomicReference<>();
        final AtomicInteger destroyCount=new AtomicInteger();
        onMain(() -> {
            assertNull("Conflict observation owns the destruction callback",WebActivity.afterRendererDestroyForTests);
            // Installed before launch because route refusal may destroy synchronously during creation.
            WebActivity.afterRendererDestroyForTests=view -> {
                destroyed.compareAndSet(null,view); destroyCount.incrementAndGet();
            };
        });
        try {
            final var candidate=launchSeparateTask(useTor,"/conflict");
            conflict(candidate);
            await(() -> destroyed.get()!=null,"Rejected candidate's actual WebView.destroy returned");
            BoundedActivityAction.onActivity(candidate,a -> {
                final WebView rejected=destroyed.get();
                assertEquals("Exactly the rejected renderer was destroyed",1,destroyCount.get());
                assertNotNull(rejected);
                assertSame("Destruction receipt belongs to this candidate Activity",a,rejected.getContext());
                assertNotSame(one,a); assertNotSame(two,a); assertFalse(a.isDestroyed());
                assertNotEquals(one.getTaskId(),a.getTaskId()); assertNotEquals(two.getTaskId(),a.getTaskId());
                assertNotSame(firstView,rejected); assertNotSame(secondView,rejected);
                assertSame("First survivor retains its exact renderer",firstView,web(one));
                assertSame("Second survivor retains its exact renderer",secondView,web(two));
                assertNull("Destroyed candidate is detached",rejected.getParent());
                assertFalse("Conflicting renderer cannot remain a cohort member",hasMember(rejected));
                assertNull("Rejected candidate retains no WebView",web(a));
                assertFalse("Rejected candidate retains no renderer",a.hasRendererForTests());
                assertTrue(a.findViewById(R.id.tor_connection_message).isShown());
                assertEquals(a.getString(R.string.viewer_route_conflict),
                        ((TextView)a.findViewById(R.id.tor_connection_message)).getText().toString());
            });
            return candidate;
        } finally {
            onMain(() -> WebActivity.afterRendererDestroyForTests=null);
        }
    }
    private void rememberLease(ActivityScenario<WebActivity> viewer) {
        BoundedActivityAction.onActivity(viewer, a -> { NativeFormProxyCoordinator.RouteLease acquired = lease(web(a));
            assertNotNull(acquired); assertTrue(coordinator.isRouteReady(web(a), acquired)); initialLeases.put(web(a), acquired);
            try { Field consent=WebActivity.class.getDeclaredField("nativeFormsConsent"); consent.setAccessible(true);
                assertFalse("Native ownership exists before native-form consent",consent.getBoolean(a));
            } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); } });
    }
    private boolean hasMember(WebView owner) {
        try { Field members = NativeFormProxyCoordinator.class.getDeclaredField("members"); members.setAccessible(true);
            return ((IdentityHashMap<?, ?>) members.get(coordinator)).containsKey(owner);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private NativeFormProxyCoordinator.RouteLease lease(WebView owner) {
        try {
            Field members = NativeFormProxyCoordinator.class.getDeclaredField("members"); members.setAccessible(true);
            Object member = ((IdentityHashMap<?, ?>) members.get(coordinator)).get(owner);
            if (member == null) return null;
            Field lease = member.getClass().getDeclaredField("lease"); lease.setAccessible(true);
            return (NativeFormProxyCoordinator.RouteLease) lease.get(member);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private void explicitReload(ActivityScenario<WebActivity> viewer, boolean withTor) { BoundedActivityAction.onActivity(viewer, a -> a.restCalls(withTor)); }
    private int count(String path) { return (int) origin.receipts().stream().filter(x -> x.equals("GET " + path)).count(); }
    private static WebView web(WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static <T> T read(ActivityScenario<WebActivity> scenario, Function<WebActivity,T> action) {
        AtomicReference<T> result = new AtomicReference<>(); BoundedActivityAction.onActivity(scenario, a -> result.set(action.apply(a))); return result.get();
    }
    private static void onMain(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static <T> T onMainRead(java.util.function.Supplier<T> action) {
        AtomicReference<T> result = new AtomicReference<>(); onMain(() -> result.set(action.get())); return result.get();
    }
    private static void await(BooleanSupplier condition, String what) { await(condition, what, 10000); }
    private static void await(BooleanSupplier condition, String what, long timeout) {
        long deadline = SystemClock.elapsedRealtime() + timeout;
        do { if (condition.getAsBoolean()) return; SystemClock.sleep(25); } while (SystemClock.elapsedRealtime() < deadline);
        fail(what + " did not complete within " + timeout + "ms");
    }
    private void moveOwnTaskToFront(ActivityScenario<WebActivity> scenario,int taskId,
                                    WebActivity expected,WebView expectedView) {
        BoundedActivityAction.onActivity(scenario,a -> {
            assertSame(expected,a); assertSame(expectedView,web(a)); assertEquals(taskId,a.getTaskId());
            var manager=(android.app.ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.AppTask selected=null;
            for(var task:manager.getAppTasks()) if(task.getTaskInfo().id==taskId) {
                assertNull("Captured own task must match exactly once",selected); selected=task;
            }
            assertNotNull("Exact own task exists; "+ownerDiagnostic(a),selected);
            selected.moveToFront();
            android.util.Log.i("P049ViewerFixture","moveOwnTaskToFront "+ownerDiagnostic(a));
        });
    }
    private void awaitOwnerForeground(ActivityScenario<WebActivity> scenario,int taskId) {
        AtomicReference<String> last=new AtomicReference<>("not observed");
        try { await(() -> read(scenario,a -> { last.set(ownerDiagnostic(a)); return a.hasWindowFocus(); }),
                "Surviving owner is actually foreground task="+taskId); }
        catch(AssertionError failure) { throw new AssertionError("Foreground observation: "+last.get(),failure); }
    }
    private String ownerDiagnostic(WebActivity a) {
        return "activity="+a.getClass().getSimpleName()+"@"+Integer.toHexString(System.identityHashCode(a))
                +" task="+a.getTaskId()+" lifecycle="+androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(a)
                +" focus="+a.hasWindowFocus()+" destroyed="+a.isDestroyed()+" renderer="+a.hasRendererForTests()
                +" member="+(web(a)!=null && hasMember(web(a)))+" proxy="+coordinator.availability();
    }
    private void closeScenario(ActivityScenario<WebActivity> scenario) throws Exception {
        final List<Throwable> failures=new ArrayList<>();
        if(scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED) attemptCleanup(failures,() -> {
            try { BoundedActivityAction.onActivity(scenario,WebActivity::finish); }
            catch(NullPointerException destroyedRace) {
                if(scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED) throw destroyedRace;
            }
        });
        attemptCleanup(failures,() -> await(() -> scenario.getState()==androidx.lifecycle.Lifecycle.State.DESTROYED,
                "Exact Activity destroy is observed before framework close"));
        attemptCleanup(failures,scenario::close); scenarios.remove(scenario); throwCleanupFailures(failures);
    }
    @FunctionalInterface private interface CleanupAction { void run() throws Exception; }
    private static void attemptCleanup(List<Throwable> failures,CleanupAction action) {
        try { action.run(); } catch(Exception|AssertionError failure) { failures.add(failure); }
    }
    private static void throwCleanupFailures(List<Throwable> failures) throws Exception {
        if(failures.isEmpty()) return; Throwable first=failures.get(0);
        for(int i=1;i<failures.size();i++) first.addSuppressed(failures.get(i));
        if(first instanceof Error) throw (Error)first; throw (Exception)first;
    }
    private static final class NegativeBackend implements NativeFormProxyCoordinator.Backend {
        final Handler main = new Handler(Looper.getMainLooper()); final int mode;
        final AtomicInteger applies = new AtomicInteger(); Runnable pending;
        NegativeBackend(int mode) { this.mode = mode; }
        @Override public void assertMainThread() { assertEquals(Looper.getMainLooper(), Looper.myLooper()); }
        @Override public boolean isSupported() { return mode != 0; }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            applies.incrementAndGet(); if (mode == 1) throw new IllegalStateException("Synthetic provider failure"); pending = completion;
        }
        void complete() { if (pending != null) { Runnable completion = pending; pending = null; main.post(completion); } }
        @Override public void clear(Runnable completion) { main.post(completion); }
        @Override public void post(Runnable action) { main.post(action); }
    }
}
