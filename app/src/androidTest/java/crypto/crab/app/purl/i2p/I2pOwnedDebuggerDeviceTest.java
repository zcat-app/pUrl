package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.CompoundButton;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.I2pDebuggerCapacity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Exact owned-emulator original worker, route, public client and visible debugger. No fake readiness. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public final class I2pOwnedDebuggerDeviceTest {
    private static String URL;
    private static String nonce, destination;
    private enum Terminal { STOP, NETWORK, SCREEN, EXPIRY, RESOURCES, FORMS, CAPACITY, TRANSPORT }
    @Test public void ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger() throws Throwable { exercise(Terminal.STOP); }
    @Test public void ownedTlsPausedRequestNetworkLossRetiresWithoutReplay() throws Throwable { exercise(Terminal.NETWORK); }
    @Test public void ownedTlsPausedRequestScreenOffRetiresWithoutReplay() throws Throwable { exercise(Terminal.SCREEN); }
    @Test public void ownedTlsExpiryWarnsAndStepRefusesWithoutReplay() throws Throwable { exercise(Terminal.EXPIRY); }
    @Test public void ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay() throws Throwable { exercise(Terminal.RESOURCES); }
    @Test public void ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost() throws Throwable { exercise(Terminal.FORMS); }
    @Test public void ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks() throws Throwable { exercise(Terminal.CAPACITY); }
    @Test public void ownedTlsWithoutDebuggerUsesOriginalTransportAndRetires() throws Throwable { exercise(Terminal.TRANSPORT); }

    private static void exercise(Terminal terminal) throws Throwable {
        final var args=InstrumentationRegistry.getArguments();assertEquals("true",args.getString("purlI2pDebugger"));
        assertEquals(Integer.parseInt(args.getString("purlI2pDebuggerExpectedSdk")),android.os.Build.VERSION.SDK_INT);
        assertTrue(android.os.Build.VERSION.SDK_INT==30||android.os.Build.VERSION.SDK_INT==36);
        assertEquals("ranchu",android.os.Build.HARDWARE);assertEquals("x86_64",android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl",context.getPackageName());
        if(terminal!=Terminal.STOP)assertEquals("1",shell("getprop ro.kernel.qemu").trim());
        I2pRunAdmission.requireAvailable();
        nonce=args.getString("purlI2pOwnedDebuggerNonce", "");assertTrue(nonce.matches("[a-f0-9]{32}"));
        try(final var in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("p053-owned-debugger.json")) {
            final var data=new org.json.JSONObject(new String(crypto.crab.app.purl.DeviceTestInput.readBounded(in,4096),StandardCharsets.UTF_8));
            assertEquals("p053-owned-debugger",data.getString("kind"));assertEquals(nonce,data.getString("nonce"));
            destination=data.getString("destination");assertEquals(data.getString("b32"),crypto.crab.app.purl.ui.web.I2pRoutePolicy.validateMapping("purl-good.i2p",destination));
        }
        URL=terminal==Terminal.TRANSPORT?"https://purl-good.i2p/"
                :"https://purl-good.i2p/"+(terminal==Terminal.RESOURCES?"debugger-resources":"debugger")+"?nonce="+nonce;

        final boolean js=SharedPreferencesUtils.isAppUseJavascript(context),tor=SharedPreferencesUtils.isAppUseTor(context),safe=SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var prior=new ArrayList<I2pNamingCodec.Entry>();final var written=new ArrayList<I2pNamingCodec.Entry>();boolean committed=false;
        final var root=context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");final var key=root.resolve("router.keys.dat");
        final byte[] previous=Files.isRegularFile(key)?I2pLifetimeDeviceTest.boundedIdentity(key):null;
        android.util.Log.i("P053OwnedDebugger","dataset_before_start:preexisting_identity="+(previous!=null)
                +",netdb_present="+Files.isDirectory(root.resolve("netDb")));
        Throwable primaryFailure=null;
        String stage="naming";
        final var original=new AtomicReference<I2pController.Preparation>();
        final var resources=new ResourceProbe();
        final var formPosts=new AtomicInteger();final var adapterPosts=new AtomicInteger();
        final var capacityCalls=new AtomicInteger();
        final var admittedCounts=new AdmittedCounts();
        final var callObservation=new I2pDebuggerCallObservation();
        boolean eventAttempted=false;
        try {
            try(final var names=AndroidI2pNamingFiles.open(context)) {
                final var current=names.refresh();assertTrue(current.status==I2pNamingStore.Status.NEVER_INITIALIZED||current.status==I2pNamingStore.Status.PRESENT);
                if(current.snapshot!=null)prior.addAll(current.snapshot.entries);written.addAll(prior);
                final var existing=written.stream().filter(e->e.name.equals("purl-good.i2p")).findFirst();
                if(existing.isPresent())assertEquals("Existing trust is never replaced",destination,existing.get().destination);
                else written.add(new I2pNamingCodec.Entry("purl-good.i2p",destination,"Explicit owned TLS debugger fixture"));
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,names.commitAccepted(names.prepare(current,written)).status);committed=true;
            }
            SharedPreferencesUtils.setAppUseJavascript(context,false);SharedPreferencesUtils.setAppUseTor(context,true);SharedPreferencesUtils.setAppUseSafeBrowsing(context,false);
            final var sends=new AtomicInteger();
            try(final ActivityScenario<I2pVisitActivity> scenario=ActivityScenario.launch(new Intent(context,I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,URL));
                final var finish=BoundedActivityAction.finishBeforeClose(scenario);
                final AutoCloseable releaseNetworkGate=resources.allowNetwork::countDown) {
                BoundedActivityAction.onActivity(scenario,a->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                I2pBrowsingDeviceTest.await(scenario,a->I2pController.get().startRefusal(a,I2pVisitDestination.parse(URL))==I2pController.StartRefusal.NONE,15000,"Original admission");
                stage="original_start_and_ready";
                I2pBrowsingDeviceTest.start(scenario,!Files.exists(root));I2pBrowsingDeviceTest.awaitReady(scenario,600000);
                final var route=new AtomicReference<I2pController.RendererRoute>();
                BoundedActivityAction.onActivity(scenario,a->{
                    original.set(I2pBrowsingDeviceTest.preparation(a));route.set(a.i2pRendererRoute(a.findViewById(R.id.activity_web_view)));assertTrue(route.get().isCurrent());
                    try {
                        final var field=I2pController.RendererRoute.class.getDeclaredField("client");field.setAccessible(true);
                        final var client=route.get().client();final var observed=client.newBuilder().addInterceptor(chain->{
                            if(terminal==Terminal.CAPACITY&&chain.request().url().encodedPath().startsWith("/debugger-capacity/"))
                                capacityCalls.incrementAndGet();
                            if("POST".equals(chain.request().method()))adapterPosts.incrementAndGet();
                            if(!URL.equals(chain.request().url().toString()))return chain.proceed(chain.request());
                            final var attempt=callObservation.observe(chain.call());
                            try{return chain.proceed(chain.request());}
                            catch(java.io.IOException failure){if(attempt!=null)attempt.interceptorFailed(failure);throw failure;}
                        }).addNetworkInterceptor(chain->{
                            if(URL.equals(chain.request().url().toString()))sends.incrementAndGet();
                            final boolean resource=terminal==Terminal.RESOURCES&&resourceUrl(chain.request().url().toString());
                            if(resource)resources.beforeSend(chain.call());
                            final var response=chain.proceed(chain.request());
                            if(resource){resources.status.set(response.code());resources.replies.incrementAndGet();}
                            return response;
                        }).build();
                        assertSame(client.connectionPool(),observed.connectionPool());assertEquals(client.protocols(),observed.protocols());
                        assertSame(client.eventListenerFactory(),observed.eventListenerFactory());field.set(route.get(),observed);
                        if(terminal==Terminal.FORMS||terminal==Terminal.CAPACITY){
                            final var observer=WebActivity.class.getDeclaredField("admittedRequestObserverForTests");observer.setAccessible(true);
                            observer.set(a,(java.util.function.Consumer<Object>)request->{
                                if(terminal==Terminal.CAPACITY)admittedCounts.observe(request);
                                else if("POST".equals(I2pBrowsingDeviceTest.field(request,"method")))formPosts.incrementAndGet();
                            });
                        }
                    }catch(ReflectiveOperationException|java.io.IOException e){throw new AssertionError(e);}
                });
                if(terminal==Terminal.TRANSPORT) {
                    stage="transport_without_debugger_original_response";
                    BoundedActivityAction.onActivity(scenario,a->{
                        assertFalse(((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked());
                        assertNull(head(a));assertEquals(0,capacity().occupied());
                    });
                    click(scenario,R.id.i2p_visit_load);
                    I2pBrowsingDeviceTest.await(scenario,a->{
                        final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
                        if(page.startsWith(a.getString(R.string.viewer_page_failed))) {
                            final String observed=callObservation.freeze();
                            android.util.Log.i("P053OwnedDebugger","transport_failed_before_teardown:"+observed);
                            fail("Original transport-only page failed: "+observed);
                        }
                        final WebView view=a.findViewById(R.id.activity_web_view);
                        return page.equals(a.getString(R.string.viewer_page_loaded))
                                &&"pURL owned I2P TLS".equals(view.getTitle());
                    },120000,"Original owned HTTPS with debugger disabled");
                    BoundedActivityAction.onActivity(scenario,a->{
                        assertFalse(((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked());
                        assertFalse(((WebView)a.findViewById(R.id.activity_web_view)).getSettings().getJavaScriptEnabled());
                        assertTrue(route.get().isCurrent());assertNull(head(a));assertEquals(0,capacity().occupied());
                    });
                    assertEquals(1,sends.get());
                    final String observed=callObservation.freeze();
                    assertTrue(observed,observed.contains("tlsStarts=1,acquired=1,requests=1,responses=1,status=200"));
                    assertTrue(observed,observed.contains("failed=false"));
                    android.util.Log.i("P053OwnedDebugger","transport_response_before_stop:"+observed);
                    final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);
                    if(previous!=null)assertArrayEquals(previous,identity);
                    stage="transport_without_debugger_original_retirement";
                    stopOriginal(scenario,original.get());
                    assertFalse(route.get().isCurrent());assertEquals(0,capacity().occupied());assertEquals(1,sends.get());
                    assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
                    emit("owned_tls_transport_debugger_off_original_retired_identity_preserved");
                    return;
                }
                stage="enable_and_unsent_drop";
                enable(scenario);assertEquals(0,sends.get());click(scenario,R.id.i2p_visit_load);
                final Object dropped=awaitHead(scenario,false,10000);
                assertEquals("GET "+URL,I2pBrowsingDeviceTest.field(dropped,"label"));
                BoundedActivityAction.onActivity(scenario,a->{
                    assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_time)).getText().toString().contains(a.getString(R.string.i2p_debug_not_connected)));
                    assertSame(original.get(),I2pBrowsingDeviceTest.preparation(a));assertEquals(0,sends.get());
                });
                SystemClock.sleep(1200);BoundedActivityAction.onActivity(scenario,a->assertSame(dropped,head(a)));
                click(scenario,R.id.action_drop);I2pBrowsingDeviceTest.await(scenario,a->originalDisposed(work(dropped)),10000,"Original unsent disposal");assertEquals(0,sends.get());
                stage="two_steps_to_original_response";
                click(scenario,R.id.i2p_visit_load);
                final var prefix=new PrefixCheckpoints();
                for(int step=0;step<2;step++) {
                    final Object before=awaitPrefixHead(scenario,false,10000,callObservation,prefix);
                    final Object admitted=I2pBrowsingDeviceTest.field(before,"admission");
                    if(step==0){prefix.mainWork=work(before);prefix.mainAdmission=admitted;}
                    else {assertSame(prefix.mainWork,work(before));assertSame(prefix.mainAdmission,admitted);}
                    BoundedActivityAction.onActivity(scenario,a->{assertSame(before,head(a));assertTrue(a.findViewById(R.id.action_step).performClick());});
                    I2pBrowsingDeviceTest.await(scenario,a->head(a)!=before,10000,"Next original checkpoint");
                }
                final Object held=awaitPrefixHead(scenario,true,120000,callObservation,prefix);
                assertSame(prefix.mainWork,work(held));assertSame(prefix.mainAdmission,I2pBrowsingDeviceTest.field(held,"admission"));
                final Object originalWork=work(held);
                final var initial=new AtomicReference<I2pRequestTiming.Snapshot>();
                BoundedActivityAction.onActivity(scenario,a->{
                    final var observed=timing(held).snapshot();assertEquals(I2pRequestTiming.Kind.CONNECTION,observed.kind);
                    assertTrue(observed.incarnation>0&&observed.idleMs>0&&observed.idleMs<60000&&observed.activeMs>0&&observed.activeMs<900000);
                    assertNotNull(original.get().connectionTimes);assertTrue(observed.sessionMs>0);initial.set(observed);
                    assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_time)).getText().toString().contains(a.getString(R.string.i2p_debug_limit_idle)));
                });
                stage="held_original_clock_observation";
                SystemClock.sleep(2200);
                BoundedActivityAction.onActivity(scenario,a->{
                    assertSame("No timer may choose a debugger action",held,head(a));assertEquals(1,sends.get());
                    final var observed=timing(held).snapshot();assertEquals(I2pRequestTiming.Kind.CONNECTION,observed.kind);
                    assertEquals(initial.get().incarnation,observed.incarnation);
                    final var before=initial.get();
                    final String clocks="idle="+before.idleMs+"->"+observed.idleMs+",active="+before.activeMs+"->"+observed.activeMs
                            +",session="+before.sessionMs+"->"+observed.sessionMs;
                    android.util.Log.i("P053OwnedDebugger","held_original_clocks:"+clocks);
                    emit("held_original_clocks:"+clocks);
                    // Shared transport progress may refresh inactivity. Active/session
                    // walls still run; expiry34 separately checks actual idle expiry.
                    assertTrue("Original active clock must run: "+clocks,observed.activeMs>0&&observed.activeMs<before.activeMs);
                    assertTrue("Original session clock must run: "+clocks,observed.sessionMs>0&&observed.sessionMs<before.sessionMs);
                    assertTrue("Actual idle interval remains bounded: "+clocks,observed.idleMs>0&&observed.idleMs<=60000);
                });
                if(terminal==Terminal.EXPIRY) {
                    stage="held_original_expiry_warning_step_refusal";
                    expiry(scenario,route.get(),original.get(),held,initial.get(),sends,key,previous);
                    return;
                }
                if(terminal==Terminal.RESOURCES) {
                    stage="native_subresource_epochs_drop_off_on";
                    subresources(scenario,route.get(),original.get(),held,resources,sends,key,previous);
                    return;
                }
                stage="explicit_fixture_release";
                releaseFixture(route.get());
                stage="run_and_exact_page_delivery";
                BoundedActivityAction.onActivity(scenario,a->assertTrue(a.findViewById(R.id.action_run).isEnabled()));
                BoundedActivityAction.onActivity(scenario,a->{
                    final var prompt=(AlertDialog)I2pBrowsingDeviceTest.field(a,"debugPrompt");
                    if(prompt!=null){assertTrue(prompt.isShowing());assertTrue(prompt.getButton(AlertDialog.BUTTON_NEUTRAL).performClick());}
                });
                final var stillHeld=new AtomicBoolean();BoundedActivityAction.onActivity(scenario,a->stillHeld.set(head(a)!=null));
                if(stillHeld.get())click(scenario,R.id.action_run);
                I2pBrowsingDeviceTest.await(scenario,a->{
                    final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
                    if(page.startsWith(a.getString(R.string.viewer_page_failed)))fail("Actual I2P page failed: "+page);
                    return page.equals(a.getString(R.string.viewer_page_loaded))&&((WebView)a.findViewById(R.id.activity_web_view)).getTitle()!=null&&((WebView)a.findViewById(R.id.activity_web_view)).getTitle().equals("pURL owned I2P debugger");
                },90000,"RUN delivers original held response without another request");assertEquals(1,sends.get());
                // Page completion cannot substitute for original stream EOF/close. A provider
                // may retain a completely read response until navigation cancels its owner.
                BoundedActivityAction.onActivity(scenario,a->{
                    assertFalse("Uncertain original disposal",(boolean)I2pBrowsingDeviceTest.field(originalWork,"disposalFailed"));
                    android.util.Log.i("P053OwnedDebugger","loaded_original:"+workState(originalWork));
                });
                if(terminal==Terminal.FORMS){
                    stage="native_form_consent_drop_and_original_steps";
                    nativeForms(scenario,route.get(),original.get(),formPosts,adapterPosts,sends,key,previous);
                    return;
                }
                if(terminal==Terminal.CAPACITY){
                    BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                            "capacity_before_explicit_load:"+capacityBaseline(a,originalWork,admittedCounts)));
                }
                stage="new_epoch_explicit_load";
                enable(scenario);assertEquals(1,sends.get());click(scenario,R.id.i2p_visit_load);
                final Object fresh=awaitHead(scenario,false,10000);assertNotSame(originalWork,work(fresh));
                if(terminal==Terminal.CAPACITY){
                    stage="logical_capacity_original_interceptor_callbacks";
                    logicalCapacity(scenario,route.get(),original.get(),originalWork,fresh,admittedCounts,capacityCalls,sends,key,previous);
                    return;
                }
                stage="navigation_disposes_exact_original_body";
                I2pBrowsingDeviceTest.await(scenario,a->{
                    assertFalse("Uncertain original disposal: "+workState(originalWork),(boolean)I2pBrowsingDeviceTest.field(originalWork,"disposalFailed"));
                    return (boolean)I2pBrowsingDeviceTest.field(originalWork,"debuggerRetired");
                },10000,"Exact original Call/body/binding disposal after explicit navigation");
                I2pBrowsingDeviceTest.await(scenario,a->capacity().occupied()==1,10000,"Old cleanup disposed; only the fresh unsent request stays charged");assertEquals(1,sends.get());
                final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
                if(terminal==Terminal.STOP) {
                    stage="explicit_stop_original_retirement";
                    stopOriginal(scenario,original.get());
                } else {
                    stage="paused_original_"+terminal.name().toLowerCase(java.util.Locale.ROOT);
                    final var connectivity=context.getSystemService(android.net.ConnectivityManager.class);
                    final var power=context.getSystemService(android.os.PowerManager.class);
                    final var keyguard=context.getSystemService(android.app.KeyguardManager.class);
                    assertNotNull(connectivity);assertNotNull(power);assertNotNull(keyguard);
                    assertFalse("No secure lock is changed",keyguard.isKeyguardSecure());assertTrue(power.isInteractive());
                    final var network=connectivity.getActiveNetwork();assertNotNull(network);assertEquals(original.get().network,network);
                    final var caps=connectivity.getNetworkCapabilities(network);assertNotNull(caps);
                    assertTrue(caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI));
                    assertEquals("1",shell("settings get global wifi_on").trim());
                    final Object unsentWork=work(fresh);
                    BoundedActivityAction.onActivity(scenario,a->{
                        assertSame("Event targets the original unsent pause",fresh,head(a));
                        assertTrue(route.get().isCurrent());assertEquals(1,capacity().occupied());assertEquals(1,sends.get());
                    });
                    eventAttempted=true;
                    shell(terminal==Terminal.NETWORK?"svc wifi disable":"input keyevent 223");
                    awaitEvent(()->terminal==Terminal.NETWORK?!network.equals(connectivity.getActiveNetwork()):!power.isInteractive(),
                            15000,"Actual event must occur while the original request is paused");
                    // No ActivityScenario dispatch is needed while the screen is off.
                    I2pAdverseDeviceTest.retired(original.get());
                    final var cause=I2pLifetimeDeviceTest.main(()->original.get().owner.snapshot().cause);
                    if(terminal==Terminal.NETWORK)assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED,cause);
                    else assertTrue(cause==I2pGenerationOwner.Cause.LOCKED||cause==I2pGenerationOwner.Cause.BACKGROUND);
                    restoreTerminal(terminal);
                    awaitEvent(()->{
                        if(terminal==Terminal.SCREEN)return power.isInteractive();
                        final var replacement=connectivity.getActiveNetwork();
                        final var replacementCaps=connectivity.getNetworkCapabilities(replacement);
                        return replacement!=null&&!network.equals(replacement)&&replacementCaps!=null
                                &&replacementCaps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
                    },30000,"Original event restored with no automatic route restart");
                    eventAttempted=false;
                    I2pBrowsingDeviceTest.await(scenario,a->{
                        assertSame(original.get(),I2pBrowsingDeviceTest.preparation(a));
                        assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                        assertFalse((boolean)I2pBrowsingDeviceTest.field(unsentWork,"disposalFailed"));
                        return (boolean)I2pBrowsingDeviceTest.field(unsentWork,"debuggerRetired")
                                &&a.findViewById(R.id.i2p_visit_start).isEnabled();
                    },15000,"Fresh Start is required after exact paused-work disposal");
                    emit("owned_tls_paused_"+terminal.name().toLowerCase(java.util.Locale.ROOT)+"_cause_"+cause.name());
                }
                stage="post_terminal_disposal_and_identity";
                I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"Terminal event cancels original debugger work and cleanup");
                assertEquals(1,sends.get());assertFalse(route.get().isCurrent());assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
                emit(terminal==Terminal.STOP?"owned_tls_original_body_count_controls_explicit_stop_identity_preserved"
                        :"owned_tls_original_body_count_controls_"+terminal.name().toLowerCase(java.util.Locale.ROOT)+"_retired_identity_preserved");
            }
        } catch(Throwable failure) {
            primaryFailure=new AssertionError("Owned debugger failed at "+stage,failure);
            reportFailure(stage,original.get());
            throw primaryFailure;
        } finally {
            try {
                if(eventAttempted)restoreTerminal(terminal);
                if(committed) {
                    final long until=SystemClock.elapsedRealtime()+30000;
                    while(true) {
                        final var active=I2pLifetimeDeviceTest.main(()->(I2pController.Preparation)I2pBrowsingDeviceTest.field(I2pController.get(),"active"));
                        if(active==null||I2pLifetimeDeviceTest.main(()->active.owner.snapshot().retirement)==I2pGenerationOwner.Retirement.COMPLETE)break;
                        assertTrue("Original retirement before naming restoration",SystemClock.elapsedRealtime()<until);SystemClock.sleep(100);
                    }
                    try(final var names=AndroidI2pNamingFiles.open(context)) {
                        final var current=names.refresh();assertArrayEquals(entries(written),entries(current.snapshot.entries));
                        assertEquals(I2pNamingStore.CommitStatus.COMMITTED,names.commitAccepted(names.prepare(current,prior)).status);
                        assertArrayEquals(entries(prior),entries(names.refresh().snapshot.entries));
                    }
                }
            } catch(Throwable cleanupFailure) {
                reportFailure("naming_restoration_guard",original.get());
                if(primaryFailure!=null)primaryFailure.addSuppressed(cleanupFailure);
                else throw cleanupFailure;
            } finally {SharedPreferencesUtils.setAppUseJavascript(context,js);SharedPreferencesUtils.setAppUseTor(context,tor);SharedPreferencesUtils.setAppUseSafeBrowsing(context,safe);}
        }
    }
    private static void logicalCapacity(ActivityScenario<I2pVisitActivity> scenario,I2pController.RendererRoute route,
            I2pController.Preparation original,Object bodyWork,Object freshMain,AdmittedCounts admittedCounts,AtomicInteger calls,AtomicInteger mainSends,
            java.nio.file.Path key,byte[] previous)throws Exception {
        assertEquals("Capacity includes the actual explicit main request", "GET "+URL,I2pBrowsingDeviceTest.field(freshMain,"label"));
        BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                "capacity_baseline_entry:"+capacityBaseline(a,bodyWork,admittedCounts)));
        try {
            I2pBrowsingDeviceTest.await(scenario,a->{
                invoke(bodyWork,"isCurrent");
                assertFalse((boolean)I2pBrowsingDeviceTest.field(bodyWork,"disposalFailed"));
                return (boolean)I2pBrowsingDeviceTest.field(bodyWork,"debuggerRetired")
                        &&head(a)==freshMain&&capacity().occupied()==1;
            },10000,"Explicit Load disposes old work; only the fresh unsent main handle stays charged");
            BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                    "capacity_baseline_ready:"+capacityBaseline(a,bodyWork,admittedCounts)));
        } catch(AssertionError failure) {
            // Observe before ActivityScenario/renderer teardown destroys the failing owner.
            final var snapshot=new AtomicReference<>("snapshot_unavailable");
            try { BoundedActivityAction.onActivity(scenario,a->snapshot.set(capacityBaseline(a,bodyWork,admittedCounts))); }
            catch(Throwable observationFailure) { failure.addSuppressed(observationFailure); }
            throw new AssertionError("Original capacity baseline: "+snapshot.get(),failure);
        }
        final var view=new AtomicReference<WebView>();final var callback=new AtomicReference<android.webkit.WebViewClient>();
        BoundedActivityAction.onActivity(scenario,a->{view.set(a.findViewById(R.id.activity_web_view));callback.set(view.get().getWebViewClient());});
        try(final var driver=new CapacityCallbacks(view.get(),callback.get())){
            final var initial=new ArrayList<java.util.concurrent.Future<CapacityRefusal>>();
            for(int i=0;i<15;i++)initial.add(driver.submit(false,i));
            awaitCapacity(scenario,16,false,calls,mainSends);
            final var originalWorks=pausedCapacityWorks(scenario,16);
            assertEquals(0,finished(initial));
            final var overflow=driver.submit(true,16);
            assertEquals(502,overflow.get(10,TimeUnit.SECONDS).status);
            I2pBrowsingDeviceTest.await(scenario,a->{
                final TextView status=a.findViewById(R.id.status);
                if(!status.isShown()||!status.getText().toString().contains(a.getString(R.string.i2p_debug_capacity)))return false;
                status.requestRectangleOnScreen(new Rect(0,0,status.getWidth(),status.getHeight()),true);
                return status.getGlobalVisibleRect(new Rect());
            },10000,"Localized exact capacity refusal is visibly reachable");
            awaitCapacity(scenario,16,false,calls,mainSends);assertEquals(0,finished(initial));
            final Object oldest=awaitHead(scenario,false,10000),dropped=work(oldest);
            assertSame("The actual main request was admitted before the controlled subresources",freshMain,oldest);
            assertTrue(originalWorks.stream().anyMatch(value->value==dropped));
            BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                    "capacity_before_main_drop:"+capacityDropState(a,bodyWork,dropped,admittedCounts,initial)));
            click(scenario,R.id.action_drop);
            try { I2pBrowsingDeviceTest.await(scenario,a->{
                assertEquals(0,calls.get());assertEquals(1,mainSends.get());
                invoke(dropped,"isCurrent"); // Acquire original scope lock before disposal-thread fields.
                assertFalse((boolean)I2pBrowsingDeviceTest.field(dropped,"disposalFailed"));
                final int waiting=pending(a),charged=capacity().occupied();
                return (boolean)I2pBrowsingDeviceTest.field(dropped,"debuggerRetired")
                        &&waiting>=15&&waiting<=16&&charged==waiting&&finished(initial)==0
                        &&((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString()
                                .startsWith(a.getString(R.string.viewer_page_failed));
            },10000,"Exact oldest callback exits and disposes before its logical slot is reused");
                BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                        "capacity_main_drop_ready:"+capacityDropState(a,bodyWork,dropped,admittedCounts,initial)));
            } catch(AssertionError failure) {
                final var snapshot=new AtomicReference<>("snapshot_unavailable");
                try { BoundedActivityAction.onActivity(scenario,a->snapshot.set(capacityDropState(a,bodyWork,dropped,admittedCounts,initial))); }
                catch(Throwable observationFailure) { failure.addSuppressed(observationFailure); }
                throw new AssertionError("Oldest-main DROP conditions: "+snapshot.get(),failure);
            }
            // The error document may admit its own favicon into the freed slot.
            // DROP one original controlled resource too, leaving room for a bounded
            // refill regardless of whether that real browser request has arrived.
            final var resourcePause=new AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario,a->{
                resourcePause.set(head(a));assertNotNull(resourcePause.get());
                assertEquals(false,I2pBrowsingDeviceTest.field(resourcePause.get(),"sent"));
            });
            final Object droppedResource=work(resourcePause.get());
            assertNotSame(dropped,droppedResource);
            assertTrue(originalWorks.stream().anyMatch(value->value==droppedResource));
            assertTrue(((String)I2pBrowsingDeviceTest.field(resourcePause.get(),"label"))
                    .startsWith("GET https://purl-good.i2p/debugger-capacity/"));
            BoundedActivityAction.onActivity(scenario,a->android.util.Log.i("P053OwnedDebugger",
                    "capacity_before_resource_drop:"+capacityDropState(a,bodyWork,droppedResource,admittedCounts,initial)));
            click(scenario,R.id.action_drop);
            try { I2pBrowsingDeviceTest.await(scenario,a->{
                assertEquals(0,calls.get());assertEquals(1,mainSends.get());invoke(droppedResource,"isCurrent");
                assertFalse((boolean)I2pBrowsingDeviceTest.field(droppedResource,"disposalFailed"));
                final int waiting=pending(a),charged=capacity().occupied();
                return (boolean)I2pBrowsingDeviceTest.field(droppedResource,"debuggerRetired")
                        &&waiting>=14&&waiting<=15&&charged==waiting&&finished(initial)==1;
            },10000,"Original resource DROP disposes before bounded refills, including any admitted favicon");
            } catch(AssertionError failure) {
                final var snapshot=new AtomicReference<>("snapshot_unavailable");
                try { BoundedActivityAction.onActivity(scenario,a->snapshot.set(capacityDropState(a,bodyWork,droppedResource,admittedCounts,initial))); }
                catch(Throwable observationFailure) { failure.addSuppressed(observationFailure); }
                throw new AssertionError("Oldest-resource DROP conditions: "+snapshot.get(),failure);
            }
            for(final var result:initial)if(result.isDone())assertEquals(502,result.get(1,TimeUnit.SECONDS).status);
            final String firstLabel="GET https://purl-good.i2p/debugger-capacity/17?nonce="+nonce;
            final String secondLabel="GET https://purl-good.i2p/debugger-capacity/18?nonce="+nonce;
            final String faviconLabel="GET https://purl-good.i2p/favicon.ico";
            final var replacement=driver.submit(false,17);
            I2pBrowsingDeviceTest.await(scenario,a->{
                assertFalse("The first refill has an actually freed slot",replacement.isDone());
                assertEquals(0,calls.get());assertEquals(1,mainSends.get());
                final var debugger=I2pBrowsingDeviceTest.field(a,"debugger");
                synchronized(I2pBrowsingDeviceTest.field(debugger,"lock")){
                    for(final var pause:(java.util.List<?>)I2pBrowsingDeviceTest.field(debugger,"paused"))
                        if(firstLabel.equals(I2pBrowsingDeviceTest.field(pause,"label"))
                                &&I2pBrowsingDeviceTest.field(pause,"decision")==null
                                &&Boolean.FALSE.equals(I2pBrowsingDeviceTest.field(pause,"sent")))return true;
                }
                return false;
            },10000,"First controlled refill actually pauses before the second submission");
            final var secondReplacement=driver.submit(false,18);
            awaitCapacity(scenario,16,true,calls,mainSends);
            final var labels=new java.util.IdentityHashMap<Object,String>();
            final var currentWorks=pausedCapacityWorks(scenario,16,labels);
            assertFalse(currentWorks.stream().anyMatch(value->value==dropped));
            assertFalse(currentWorks.stream().anyMatch(value->value==droppedResource));
            final var added=new ArrayList<Object>();
            for(final var value:currentWorks)if(originalWorks.stream().noneMatch(old->old==value))added.add(value);
            assertEquals(2,added.size());
            final var newLabels=new java.util.HashSet<String>();for(final var value:added)newLabels.add(labels.get(value));
            assertEquals(2,newLabels.size());assertTrue(newLabels.contains(firstLabel));
            assertTrue("Only the second controlled refill or exact owned favicon may fill the final slot",
                    newLabels.contains(secondLabel)^newLabels.contains(faviconLabel));
            originalWorks.addAll(added);assertEquals(18,originalWorks.size());
            final var epoch=I2pBrowsingDeviceTest.field(invoke(dropped,"debuggerAdmission"),"epoch");
            for(final var value:currentWorks)assertSame(epoch,I2pBrowsingDeviceTest.field(invoke(value,"debuggerAdmission"),"epoch"));
            assertEquals(1,finished(initial));assertFalse(replacement.isDone());
            if(newLabels.contains(secondLabel))assertFalse(secondReplacement.isDone());
            else assertEquals(502,secondReplacement.get(10,TimeUnit.SECONDS).status);
            final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
            stopOriginal(scenario,original);
            for(final var result:initial)assertEquals(502,result.get(10,TimeUnit.SECONDS).status);
            assertEquals(502,replacement.get(10,TimeUnit.SECONDS).status);
            assertEquals(502,secondReplacement.get(10,TimeUnit.SECONDS).status);
            I2pBrowsingDeviceTest.await(scenario,a->{
                assertEquals(0,calls.get());assertEquals(1,mainSends.get());
                for(final var value:originalWorks){
                    invoke(value,"isCurrent");
                    assertFalse((boolean)I2pBrowsingDeviceTest.field(value,"disposalFailed"));
                    if(!(boolean)I2pBrowsingDeviceTest.field(value,"producerFinished")
                            ||!(boolean)I2pBrowsingDeviceTest.field(value,"debuggerRetired"))return false;
                }
                return capacity().occupied()==0&&head(a)==null;
            },10000,"All original admitted producer/disposal receipts complete after full Stop");
            assertFalse(route.isCurrent());assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
        }
        emit("owned_logical_16_actual_interceptor_17th_refusal_drop_refill_full_stop_no_capacity_call");
    }
    /** Fixed counters for owned-fixture requests; never stores/logs arbitrary URLs or bodies. UI only. */
    private static final class AdmittedCounts {
        int seen,main,mainFrames,favicon,capacity,other,post;boolean overflow;
        void observe(Object request){
            if(seen==1024){overflow=true;return;}
            seen++;
            if((boolean)I2pBrowsingDeviceTest.field(request,"mainFrame"))mainFrames++;
            final String method=(String)I2pBrowsingDeviceTest.field(request,"method");
            final String url=(String)I2pBrowsingDeviceTest.field(request,"url");
            if("POST".equals(method))post++;
            else if("GET".equals(method)&&URL.equals(url))main++;
            else if("GET".equals(method)&&"https://purl-good.i2p/favicon.ico".equals(url))favicon++;
            else if("GET".equals(method)&&url.startsWith("https://purl-good.i2p/debugger-capacity/"))capacity++;
            else other++;
        }
        String state(){return "seen="+seen+",main="+main+",mainFrames="+mainFrames+",favicon="+favicon+",capacity="+capacity
                +",other="+other+",post="+post+",overflow="+overflow;}
    }
    private static String capacityDropState(I2pVisitActivity activity,Object bodyWork,Object dropped,AdmittedCounts admitted,
            java.util.List<? extends java.util.concurrent.Future<?>> drivers){
        final String owners=capacityBaseline(activity,bodyWork,admitted);
        final var text=new StringBuilder("occupied=").append(capacity().occupied()).append(",pending=").append(pending(activity))
                .append(",driversDone=").append(finished(drivers)).append(",droppedCurrent=").append(invoke(dropped,"isCurrent"))
                .append(",dropped[");
        final var scope=I2pBrowsingDeviceTest.field(dropped,"this$0");
        synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){appendCapacityWork(text,dropped);}
        text.append(']');
        final String page=((TextView)activity.findViewById(R.id.viewer_page_summary)).getText().toString();
        final String category=page.startsWith(activity.getString(R.string.viewer_page_failed))?"FAILED"
                :page.equals(activity.getString(R.string.viewer_page_loading))?"LOADING"
                :page.equals(activity.getString(R.string.viewer_page_loaded))?"LOADED":"OTHER";
        final var displayed=I2pBrowsingDeviceTest.field(activity,"displayedPage");
        final var renderer=I2pBrowsingDeviceTest.field(activity,"renderer");
        final var actual=renderer==null?null:I2pBrowsingDeviceTest.field(renderer,"page");
        return text.append(",pageUI=").append(category).append(",samePageModel=").append(actual==displayed)
                .append(",displayedPage=").append(displayed==null?"none":invoke(displayed,"outcome"))
                .append(",rendererPage=").append(actual==null?"none":invoke(actual,"outcome"))
                .append(",owners[").append(owners).append(']').toString();
    }
    private static String capacityBaseline(I2pVisitActivity activity,Object bodyWork,AdmittedCounts admitted){
        // Never hold a scope/claim lock while entering the debugger (which reads scope validity).
        final var debugger=I2pBrowsingDeviceTest.field(activity,"debugger");
        final var pause=head(activity);
        final var text=new StringBuilder("occupied=").append(capacity().occupied()).append(",pending=").append(pending(activity))
                .append(",pausing=").append(invoke(debugger,"isPausing")).append(",head=")
                .append(pause==null?"none":System.identityHashCode(work(pause)))
                .append(",admitted[").append(admitted.state()).append(']');
        final var scope=I2pBrowsingDeviceTest.field(activity,"requestScope");
        final var bodyScope=I2pBrowsingDeviceTest.field(bodyWork,"this$0");
        text.append(",bodySameScope=").append(bodyScope==scope).append(",body[");
        synchronized(I2pBrowsingDeviceTest.field(bodyScope,"lock")){appendCapacityWork(text,bodyWork);}
        text.append(']');
        synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){
            final var active=(java.util.Set<?>)I2pBrowsingDeviceTest.field(scope,"active");
            text.append(",active=").append(active.size());int shown=0;
            for(final var work:active){
                if(shown==20){text.append(",active_truncated=true");break;}
                text.append(";work").append(++shown).append('[');appendCapacityWork(text,work);text.append(']');
            }
        }
        return text.toString();
    }
    /** Called under this exact work's original scope monitor; no I/O or lifecycle mutation. */
    private static void appendCapacityWork(StringBuilder text,Object work){
        text.append("id=").append(System.identityHashCode(work));
        for(final String name:new String[]{"terminal","producerFinished","pendingDisposals","pendingBindings","disposalFailed","debuggerRetired"})
            text.append(',').append(name).append('=').append(I2pBrowsingDeviceTest.field(work,name));
        text.append(",call=").append(I2pBrowsingDeviceTest.field(work,"call")!=null)
                .append(",response=").append(I2pBrowsingDeviceTest.field(work,"response")!=null);
        final var claim=I2pBrowsingDeviceTest.field(work,"debuggerClaim");
        if(claim==null){text.append(",claim=none");return;}
        final var owner=I2pBrowsingDeviceTest.field(claim,"capacity");
        synchronized(owner){
            text.append(",claimCurrentCapacity=").append(owner==capacity())
                    .append(",claimAttached=").append(I2pBrowsingDeviceTest.field(claim,"attached"))
                    .append(",claimReleased=").append(I2pBrowsingDeviceTest.field(claim,"released"));
        }
    }
    private static int pending(I2pVisitActivity activity){return (int)invoke(I2pBrowsingDeviceTest.field(activity,"debugger"),"pendingCount");}
    private static void awaitCapacity(ActivityScenario<I2pVisitActivity> scenario,int expected,boolean mainDropped,AtomicInteger calls,AtomicInteger sends){
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertEquals(0,calls.get());assertEquals(1,sends.get());
            final var current=a.i2pRendererRoute(a.findViewById(R.id.activity_web_view));assertNotNull(current);assertTrue(current.isCurrent());
            final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
            assertTrue("Only the explicit oldest-main DROP changes its page outcome",mainDropped
                    ?page.startsWith(a.getString(R.string.viewer_page_failed)):page.equals(a.getString(R.string.viewer_page_loading)));
            return pending(a)==expected&&capacity().occupied()==expected;
        },15000,"Original interceptor logical capacity/pause count "+expected);
    }
    private static ArrayList<Object> pausedCapacityWorks(ActivityScenario<I2pVisitActivity> scenario,int expected){
        return pausedCapacityWorks(scenario,expected,null);
    }
    private static ArrayList<Object> pausedCapacityWorks(ActivityScenario<I2pVisitActivity> scenario,int expected,
            java.util.Map<Object,String> labels){
        final var result=new ArrayList<Object>();
        BoundedActivityAction.onActivity(scenario,a->{
            final Object debugger=I2pBrowsingDeviceTest.field(a,"debugger");
            final var pauses=new ArrayList<Object>();
            synchronized(I2pBrowsingDeviceTest.field(debugger,"lock")){
                pauses.addAll((java.util.List<?>)I2pBrowsingDeviceTest.field(debugger,"paused"));
            }
            assertEquals(expected,pauses.size());final var unique=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object,Boolean>());
            Object epoch=null;
            for(final Object pause:pauses){
                assertEquals(false,I2pBrowsingDeviceTest.field(pause,"sent"));
                assertNull(I2pBrowsingDeviceTest.field(pause,"decision"));final Object value=work(pause);
                assertTrue(unique.add(value));assertFalse((boolean)I2pBrowsingDeviceTest.field(value,"terminal"));
                assertFalse((boolean)I2pBrowsingDeviceTest.field(value,"producerFinished"));
                assertNull("Capacity is reserved before any original Call",I2pBrowsingDeviceTest.field(value,"call"));
                final Object admitted=I2pBrowsingDeviceTest.field(pause,"admission"),captured=I2pBrowsingDeviceTest.field(admitted,"epoch");
                assertNotNull(captured);if(epoch==null)epoch=captured;else assertSame(epoch,captured);
                assertSame(admitted,invoke(value,"debuggerAdmission"));result.add(value);
                if(labels!=null)labels.put(value,(String)I2pBrowsingDeviceTest.field(pause,"label"));
            }
        });return result;
    }
    private static int finished(java.util.List<? extends java.util.concurrent.Future<?>> values){int count=0;for(final var value:values)if(value.isDone())count++;return count;}
    private static final class CapacityRefusal {
        final int status;
        CapacityRefusal(int status){this.status=status;}
    }
    private static final class CapacityCallbacks implements AutoCloseable {
        final WebView view;final android.webkit.WebViewClient client;
        final java.util.concurrent.ThreadPoolExecutor frames=pool(16),overflow=pool(1);
        CapacityCallbacks(WebView view,android.webkit.WebViewClient client){assertNotNull(view);assertNotNull(client);this.view=view;this.client=client;}
        private static java.util.concurrent.ThreadPoolExecutor pool(int count){
            return new java.util.concurrent.ThreadPoolExecutor(count,count,0,TimeUnit.MILLISECONDS,
                    new java.util.concurrent.ArrayBlockingQueue<>(1),task->new Thread(task,"owned-capacity-callback"),
                    new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
        }
        java.util.concurrent.Future<CapacityRefusal> submit(boolean extra,int number){
            final String url="https://purl-good.i2p/debugger-capacity/"+number+"?nonce="+nonce;
            return (extra?overflow:frames).submit(()->{
                final var response=client.shouldInterceptRequest(view,new android.webkit.WebResourceRequest(){
                    @Override public android.net.Uri getUrl(){return android.net.Uri.parse(url);}
                    @Override public boolean isForMainFrame(){return false;}
                    @Override public boolean isRedirect(){return false;}
                    @Override public boolean hasGesture(){return false;}
                    @Override public String getMethod(){return "GET";}
                    @Override public java.util.Map<String,String> getRequestHeaders(){return java.util.Map.of("Accept","text/plain");}
                });
                assertNotNull("Controlled callback must explicitly refuse rather than use platform fallback",response);
                try(final var data=response.getData()){
                    assertNotNull(data);assertEquals(502,response.getStatusCode());
                    crypto.crab.app.purl.DeviceTestInput.readBounded(data,4096);
                    return new CapacityRefusal(response.getStatusCode());
                }
            });
        }
        @Override public void close()throws InterruptedException{
            frames.shutdownNow();overflow.shutdownNow();
            final boolean framesDone=frames.awaitTermination(8,TimeUnit.SECONDS),overflowDone=overflow.awaitTermination(8,TimeUnit.SECONDS);
            assertTrue("Original capacity driver threads must retire",framesDone&&overflowDone);
        }
    }
    private static void nativeForms(ActivityScenario<I2pVisitActivity> scenario,I2pController.RendererRoute route,
            I2pController.Preparation original,AtomicInteger posts,AtomicInteger adapterPosts,
            AtomicInteger mainSends,java.nio.file.Path key,byte[] previous)throws Exception {
        final String form="https://purl-good.i2p/debugger-form?nonce="+nonce;
        final String echo="https://purl-good.i2p/debugger-form-echo?nonce="+nonce+"&case=step";
        final String[] attempts={"default","declined","drop","step"};
        for(int attempt=0;attempt<4;attempt++){
            final var enabled=new AtomicBoolean();
            BoundedActivityAction.onActivity(scenario,a->enabled.set(((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked()));
            if(enabled.get())click(scenario,R.id.enable_debug_switch);
            I2pOwnedTlsDeviceTest.navigate(scenario,form+"&case="+attempts[attempt]);
            I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"Explicit form navigation disposes preceding work");
            assertEquals(attempt,posts.get());assertEquals(0,adapterPosts.get());assertEquals(1,mainSends.get());
            if(attempt==1)I2pOwnedTlsDeviceTest.consent(scenario,false);
            if(attempt==2)I2pOwnedTlsDeviceTest.consent(scenario,true);
            final int expectedPosts=attempt+1;
            if(attempt>=2){
                I2pBrowsingDeviceTest.await(scenario,a->a.getString(R.string.native_forms_enabled).contentEquals(
                        ((TextView)a.findViewById(R.id.native_forms_status)).getText()),15000,"Explicit viewer native form consent is ready");
                enable(scenario);assertEquals(attempt,posts.get());
            }
            I2pOwnedTlsDeviceTest.tapNativeForm(scenario);
            if(attempt<2){
                I2pBrowsingDeviceTest.await(scenario,a->{
                    assertFalse((boolean)I2pBrowsingDeviceTest.field(a,"nativeFormsConsent"));
                    assertEquals(0,adapterPosts.get());
                    return posts.get()==expectedPosts&&((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString()
                            .startsWith(a.getString(R.string.viewer_page_failed));
                },15000,"Default/declined native POST is visibly refused");
                continue;
            }
            final Object first=awaitHead(scenario,false,10000),originalWork=work(first);
            final Object admission=I2pBrowsingDeviceTest.field(first,"admission");
            final Object epoch=I2pBrowsingDeviceTest.field(admission,"epoch");assertNotNull(epoch);
            BoundedActivityAction.onActivity(scenario,a->{
                assertEquals(expectedPosts,posts.get());assertEquals(0,adapterPosts.get());assertEquals(1,capacity().occupied());
                assertTrue((boolean)invoke(originalWork,"isNativeTiming"));
                assertNull("Native POST cannot gain a reconstructed adapter Call",I2pBrowsingDeviceTest.field(originalWork,"call"));
                assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_time)).getText().toString().contains(a.getString(R.string.i2p_debug_native_time)));
            });
            if(attempt==2){
                click(scenario,R.id.action_drop);
                I2pBrowsingDeviceTest.await(scenario,a->{
                    return originalDisposed(originalWork);
                },10000,"Exact unsent native POST DROP disposes its original logical handle");
                assertEquals(expectedPosts,posts.get());assertEquals(0,adapterPosts.get());
                continue;
            }
            SystemClock.sleep(1200);
            BoundedActivityAction.onActivity(scenario,a->assertSame(first,head(a)));
            click(scenario,R.id.action_step);
            final Object second=awaitWorkHead(scenario,originalWork,false);assertNotSame(first,second);
            assertSame(admission,I2pBrowsingDeviceTest.field(second,"admission"));
            assertSame(epoch,I2pBrowsingDeviceTest.field(admission,"epoch"));
            assertEquals(0,adapterPosts.get());click(scenario,R.id.action_step);
            I2pBrowsingDeviceTest.await(scenario,a->{
                assertEquals(0,adapterPosts.get());assertEquals(4,posts.get());assertEquals(1,mainSends.get());
                assertTrue(route.isCurrent());assertOnlyUnsentFaviconOrEmpty(a,originalWork);
                final WebView view=a.findViewById(R.id.activity_web_view);assertFalse(view.getSettings().getJavaScriptEnabled());
                final Object page=I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(a,"renderer"),"page");
                synchronized(page){
                    if(!Boolean.TRUE.equals(I2pBrowsingDeviceTest.field(page,"nativeForwarded"))
                            ||Boolean.TRUE.equals(I2pBrowsingDeviceTest.field(page,"responseObserved")))return false;
                }
                return echo.equals(view.getUrl())&&"pURL owned I2P echo".equals(view.getTitle())
                        &&a.getString(R.string.viewer_page_loaded).contentEquals(((TextView)a.findViewById(R.id.viewer_page_summary)).getText());
            },120000,"Original consented native POST reaches the owned echo once without an adapter response");
            I2pBrowsingDeviceTest.await(scenario,a->{
                return originalDisposed(originalWork);
            },10000,"Forwarded native POST relinquishes only its disposed logical handle");
        }
        final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
        stopOriginal(scenario,original);
        I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"No native debugger work after full Stop");
        assertFalse(route.isCurrent());assertEquals(4,posts.get());assertEquals(0,adapterPosts.get());assertEquals(1,mainSends.get());
        assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
        emit("owned_native_form_consent_unsent_drop_two_steps_original_body_no_adapter_response_retired");
    }
    private static void stopOriginal(ActivityScenario<I2pVisitActivity> scenario,I2pController.Preparation original){
        I2pBrowsingDeviceTest.stop(scenario);
        try{I2pBrowsingDeviceTest.awaitRetired(scenario);}
        catch(RuntimeException|Error failure){
            try{BoundedActivityAction.onActivity(scenario,a->{
                final String state="stop_failed_before_teardown:"+nativeBarrierObservation(a,original);
                android.util.Log.i("P053OwnedDebugger",state);emit(state);
            });}catch(Throwable unavailable){failure.addSuppressed(unavailable);}
            throw failure;
        }
    }
    private static void expiry(ActivityScenario<I2pVisitActivity> scenario,I2pController.RendererRoute route,
            I2pController.Preparation original,Object held,I2pRequestTiming.Snapshot initial,
            AtomicInteger sends,java.nio.file.Path key,byte[] previous)throws Exception {
        final Object originalWork=work(held);
        final var originalCall=new AtomicReference<okhttp3.Call>();
        final var originalResponseLease=new AtomicReference<Object>();
        final var port=new AtomicInteger();
        BoundedActivityAction.onActivity(scenario,a->{
            final var timing=timing(held);assertEquals(initial.incarnation,timing.snapshot().incarnation);
            final var binding=I2pBrowsingDeviceTest.field(timing,"binding");assertNotNull(binding);
            final var connection=(okhttp3.Connection)I2pBrowsingDeviceTest.field(binding,"connection");
            port.set(connection.socket().getLocalPort());assertTrue(port.get()>0);
            assertNotNull(original.connectionTimes.find(port.get(),initial.incarnation,SystemClock.elapsedRealtime()));
            originalCall.set((okhttp3.Call)I2pBrowsingDeviceTest.field(originalWork,"call"));
            assertNotNull(originalCall.get());assertEquals(URL,originalCall.get().request().url().toString());
            final Object scope=I2pBrowsingDeviceTest.field(originalWork,"this$0");
            synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){
                final Object lease=I2pBrowsingDeviceTest.field(originalWork,"response");assertNotNull(lease);
                assertFalse(((AtomicBoolean)I2pBrowsingDeviceTest.field(lease,"closed")).get());
                originalResponseLease.set(lease);
            }
        });
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertSame(held,head(a));assertSame(original,I2pBrowsingDeviceTest.preparation(a));assertTrue(route.isCurrent());
            assertEquals(1,sends.get());assertEquals(1,capacity().occupied());
            final var observed=timing(held).snapshot();
            if(observed.kind!=I2pRequestTiming.Kind.CONNECTION)return false;
            assertEquals(initial.incarnation,observed.incarnation);
            final var label=(TextView)a.findViewById(R.id.i2p_debugger_time);
            label.requestRectangleOnScreen(new Rect(0,0,label.getWidth(),Math.min(label.getHeight(),180)),true);
            return observed.idleMs<=15000&&observed.idleMs>0&&observed.activeMs>0&&label.isShown()
                    &&label.getGlobalVisibleRect(new Rect())
                    &&label.getText().toString().contains(a.getString(R.string.i2p_debug_final_seconds))
                    &&label.getText().toString().contains(a.getString(R.string.i2p_debug_limit_idle));
        },75000,"Actual original connection reaches the final-fifteen-second warning");
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertSame(held,head(a));assertTrue(route.isCurrent());assertEquals(1,sends.get());
            assertEquals(1,capacity().occupied());assertNull(original.owner.snapshot().cause);
            final var table=original.connectionTimes;if(table==null)return false;
            final long now=SystemClock.elapsedRealtime(),at=(long)I2pBrowsingDeviceTest.field(table,"observedAtMs");
            return now>=at&&now-at<=I2pConnectionTimes.MAX_AGE_MS
                    &&table.find(port.get(),initial.incarnation,now)==null;
        },30000,"Fresh original worker observation no longer contains the exact expired connection");
        BoundedActivityAction.onActivity(scenario,a->{
            final var prompt=(AlertDialog)I2pBrowsingDeviceTest.field(a,"debugPrompt");
            if(prompt!=null){assertTrue(prompt.isShowing());assertTrue(prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick());}
            assertSame(held,head(a));assertEquals(1,sends.get());
        });
        click(scenario,R.id.action_step);
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertEquals(1,sends.get());assertTrue(route.isCurrent());
            final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
            return page.startsWith(a.getString(R.string.viewer_page_failed))
                    &&(page.contains(a.getString(R.string.i2p_debug_time_refused))
                    ||page.contains(a.getString(R.string.i2p_debug_response_expired)));
        },15000,"Explicit STEP after expiry fails visibly without reconnecting or resending");
        I2pBrowsingDeviceTest.await(scenario,a->{
            return originalDisposed(originalWork,originalResponseLease.get());
        },10000,"Exact expired request still owes original disposal");
        assertTrue(originalCall.get().isCanceled());assertEquals(1,sends.get());
        // This explicit control request retires the separate fixture holder only;
        // it is never a reconnect/replay of the inspected main request.
        releaseFixture(route);
        final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
        I2pBrowsingDeviceTest.stop(scenario);I2pBrowsingDeviceTest.awaitRetired(scenario);
        I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"No expired work after Stop");
        assertFalse(route.isCurrent());assertEquals(1,sends.get());assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
        emit("owned_tls_actual_final_warning_expiry_step_refusal_no_replay_original_retirement");
    }
    private static boolean resourceUrl(String url) {
        return url.equals("https://purl-good.i2p/debugger-style-a?nonce="+nonce)
                ||url.equals("https://purl-good.i2p/debugger-style-b?nonce="+nonce);
    }
    private static final class ResourceProbe {
        final CountDownLatch entered=new CountDownLatch(1),allowNetwork=new CountDownLatch(1);
        final AtomicInteger sends=new AtomicInteger(),replies=new AtomicInteger(),status=new AtomicInteger();
        final AtomicReference<okhttp3.Call> original=new AtomicReference<>();
        void beforeSend(okhttp3.Call call)throws java.io.IOException {
            if(sends.incrementAndGet()!=1||!"GET".equals(call.request().method())||!original.compareAndSet(null,call))
                throw new java.io.IOException("Unexpected second owned stylesheet Call");
            entered.countDown();
            try {if(!allowNetwork.await(8,TimeUnit.SECONDS))throw new java.io.IOException("Owned stylesheet gate expired");}
            catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new java.io.IOException("Owned stylesheet gate interrupted",stopped);}
        }
    }
    private static void subresources(ActivityScenario<I2pVisitActivity> scenario,I2pController.RendererRoute route,
            I2pController.Preparation original,Object held,ResourceProbe resources,AtomicInteger sends,
            java.nio.file.Path key,byte[] previous)throws Exception {
        final Object mainWork=work(held),mainAdmission=I2pBrowsingDeviceTest.field(held,"admission");
        final Object epoch=I2pBrowsingDeviceTest.field(mainAdmission,"epoch");assertNotNull(epoch);
        releaseFixture(route);
        click(scenario,R.id.action_step);
        final Object mainLast=awaitWorkHead(scenario,mainWork,true);
        assertSame(mainAdmission,I2pBrowsingDeviceTest.field(mainLast,"admission"));
        assertEquals(0,resources.sends.get());click(scenario,R.id.action_step);
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertEquals(1,sends.get());assertEquals(0,resources.sends.get());assertTrue(route.isCurrent());
            return (int)invoke(I2pBrowsingDeviceTest.field(a,"debugger"),"pendingCount")==2;
        },30000,"Two native WebView stylesheet admissions pause without sending");
        final Object first=awaitHead(scenario,false,10000),firstWork=work(first);
        assertNotSame(mainWork,firstWork);
        assertSame(epoch,I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(first,"admission"),"epoch"));
        click(scenario,R.id.action_step);
        final Object created=awaitWorkHead(scenario,firstWork,false);
        final var droppedCall=(okhttp3.Call)I2pBrowsingDeviceTest.field(firstWork,"call");assertNotNull(droppedCall);
        assertTrue(resourceUrl(droppedCall.request().url().toString()));assertEquals(0,resources.sends.get());
        assertSame(epoch,I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(created,"admission"),"epoch"));
        click(scenario,R.id.action_drop);
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertEquals(0,resources.sends.get());assertEquals(1,sends.get());
            assertFalse((boolean)I2pBrowsingDeviceTest.field(firstWork,"disposalFailed"));
            return (boolean)I2pBrowsingDeviceTest.field(firstWork,"debuggerRetired")
                    &&(int)invoke(I2pBrowsingDeviceTest.field(a,"debugger"),"pendingCount")==1;
        },10000,"DROP disposes only the selected unsent stylesheet");
        assertTrue(droppedCall.isCanceled());
        final Object survivor=awaitHead(scenario,false,10000),survivorWork=work(survivor);
        final Object survivorAdmission=I2pBrowsingDeviceTest.field(survivor,"admission");
        assertNotSame(firstWork,survivorWork);assertSame(epoch,I2pBrowsingDeviceTest.field(survivorAdmission,"epoch"));
        BoundedActivityAction.onActivity(scenario,a->assertTrue("Original epoch switch is on",
                ((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked()));
        // CompoundButton toggles even when View.performClick reports no click listener.
        click(scenario,R.id.enable_debug_switch);
        BoundedActivityAction.onActivity(scenario,a->assertFalse("Debug off changes actual checked state",
                ((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked()));
        click(scenario,R.id.enable_debug_switch);
        BoundedActivityAction.onActivity(scenario,a->{
            assertTrue("Debug on changes actual checked state",
                    ((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked());
            final var debugger=I2pBrowsingDeviceTest.field(a,"debugger");
            assertNotSame(epoch,I2pBrowsingDeviceTest.field(debugger,"enabledEpoch"));
            assertEquals(1,sends.get());
        });
        assertTrue("Original survivor reaches the finite network gate",resources.entered.await(30000,TimeUnit.MILLISECONDS));
        final var survivorCall=(okhttp3.Call)I2pBrowsingDeviceTest.field(survivorWork,"call");
        assertSame(resources.original.get(),survivorCall);assertTrue(resourceUrl(survivorCall.request().url().toString()));
        assertNotEquals(droppedCall.request().url(),survivorCall.request().url());
        BoundedActivityAction.onActivity(scenario,a->{
            assertSame(survivorAdmission,invoke(survivorWork,"debuggerAdmission"));
            assertNull("Old eligibility cannot revive in the new epoch",head(a));
            assertTrue(((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked());
        });
        resources.allowNetwork.countDown();
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertNull("No old response can enter a new epoch's pause",head(a));
            assertEquals(1,sends.get());assertEquals(1,resources.sends.get());assertTrue(route.isCurrent());
            final WebView view=a.findViewById(R.id.activity_web_view);
            final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
            if(page.startsWith(a.getString(R.string.viewer_page_failed)))fail("Owned resource page failed");
            return resources.replies.get()==1&&view.getProgress()==100&&"pURL owned I2P debugger".equals(view.getTitle())
                    &&page.equals(a.getString(R.string.viewer_page_loaded));
        },120000,"Old resource completes after re-enable without response pause or main replay");
        assertEquals(200,resources.status.get());
        final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
        I2pBrowsingDeviceTest.stop(scenario);I2pBrowsingDeviceTest.awaitRetired(scenario);
        I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"Original main/resource disposal after Stop");
        assertEquals(1,sends.get());assertEquals(1,resources.sends.get());assertFalse(route.isCurrent());
        assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
        emit("owned_tls_subresource_epochs_targeted_drop_off_on_no_repause_no_main_replay_retired");
    }
    private static Object awaitWorkHead(ActivityScenario<I2pVisitActivity> scenario,Object expected,boolean sent) {
        final var result=new AtomicReference<Object>();
        I2pBrowsingDeviceTest.await(scenario,a->{
            final var pause=head(a);
            if(pause==null||work(pause)!=expected||!Boolean.valueOf(sent).equals(I2pBrowsingDeviceTest.field(pause,"sent")))return false;
            result.set(pause);return true;
        },10000,"Exact original work reaches its next checkpoint");return result.get();
    }
    private static void releaseFixture(I2pController.RendererRoute route)throws Exception {
        try(final var released=route.client().newCall(new okhttp3.Request.Builder()
                .url("https://purl-good.i2p/debugger-release?nonce="+nonce).build()).execute()) {
            assertEquals(200,released.code());assertEquals("released",released.body().string());
        }
    }
    private static void awaitEvent(java.util.concurrent.Callable<Boolean> condition,long timeout,String message)throws Exception {
        final long until=SystemClock.elapsedRealtime()+timeout;
        do {if(condition.call())return;SystemClock.sleep(50);}while(SystemClock.elapsedRealtime()<until);
        fail(message);
    }
    private static void restoreTerminal(Terminal terminal)throws Exception {
        if(terminal==Terminal.NETWORK)shell("svc wifi enable");
        else if(terminal==Terminal.SCREEN){shell("input keyevent 224");shell("wm dismiss-keyguard");}
    }
    private static String shell(String command)throws Exception {
        try(final var fd=InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
            final var input=new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)) {
            return new String(crypto.crab.app.purl.DeviceTestInput.readBounded(input,8192),StandardCharsets.UTF_8);
        }
    }
    private static void reportFailure(String stage,I2pController.Preparation original) {
        // Test-only bounded state labels, never URLs, nonce, names, keys or payloads.
        try {
            final String state=I2pLifetimeDeviceTest.main(()->{
                if(original==null)return "no_original_preparation";
                final var snapshot=original.owner.snapshot();
                return "retirement="+snapshot.retirement+",cause="+snapshot.cause
                        +",binderDead="+I2pBrowsingDeviceTest.field(original.owner,"binderDead")
                        +",processAbsent="+I2pBrowsingDeviceTest.field(original.owner,"processAbsent")
                        +",writersRetired="+I2pBrowsingDeviceTest.field(original.owner,"writersRetired")
                        +",nativeCleared="+I2pBrowsingDeviceTest.field(original.owner,"nativeCleared")
                        +",failed="+I2pBrowsingDeviceTest.field(original.owner,"failed");
            });
            android.util.Log.i("P053OwnedDebugger",stage+":"+state);
            emit(stage+":"+state);
        } catch(Throwable observationFailure) {
            android.util.Log.i("P053OwnedDebugger",stage+":state_observation_unavailable");
        }
    }
    private static String nativeBarrierObservation(I2pVisitActivity activity,I2pController.Preparation original){
        // Main-thread fixed labels/counts only. This reads the ORIGINAL objects and
        // performs no retry/clear/release or transport operation.
        assertNotNull(original);
        final var registry=original.registry;
        final Object runtime=I2pBrowsingDeviceTest.field(registry,"runtime");
        final var text=new StringBuilder("availability=").append(registry.availability())
                .append(",reservationCurrent=").append(original.reservation!=null&&original.reservation.isCurrent())
                .append(",renderers=").append(original.renderers.size())
                .append(",members=").append(((java.util.Map<?,?>)I2pBrowsingDeviceTest.field(registry,"members")).size())
                .append(",nativeCleanupFailed=").append(original.nativeCleanupFailed)
                .append(",rendererDestructionFailed=").append(I2pBrowsingDeviceTest.field(activity,"rendererDestructionFailed"));
        for(final String field:new String[]{"state","fixedMode","fixedRetired","proxyCleared"})
            text.append(',').append(field).append('=').append(I2pBrowsingDeviceTest.field(registry,field));
        for(final String field:new String[]{"state","inFlight"})
            text.append(",runtime_").append(field).append('=').append(I2pBrowsingDeviceTest.field(runtime,field));
        text.append(",cohortFinished=").append(original.nativeCohort!=null&&Boolean.TRUE.equals(I2pBrowsingDeviceTest.field(original.nativeCohort,"finished")));
        int shown=0;
        for(final var renderer:original.renderers.values()){
            if(shown==16)break;
            final var task=(I2pClientDisposals.Task)I2pBrowsingDeviceTest.field(renderer,"disposal");
            text.append(";renderer").append(++shown).append("[revoked=").append(I2pBrowsingDeviceTest.field(renderer,"retired"))
                    .append(",destroyed=").append(I2pBrowsingDeviceTest.field(renderer,"destroyed"))
                    .append(",clientDisposal=").append(task==null?"NOT_CREATED":task.state())
                    .append(",failureClass=").append(task==null?"none":task.failureClass()).append(']');
        }
        return text.toString();
    }
    private static byte[] entries(java.util.List<I2pNamingCodec.Entry> values)throws Exception{return I2pNamingCodec.encode(I2pNamingCodec.snapshot(1,values));}
    private static void emit(String event){final var bundle=new android.os.Bundle();bundle.putString("p053_debugger",event);InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);}
    private static Object invoke(Object owner,String name){try{final var method=owner.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(owner);}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}}
    private static Object head(I2pVisitActivity a){return invoke(I2pBrowsingDeviceTest.field(a,"debugger"),"head");}
    private static Object work(Object pause){return invoke(I2pBrowsingDeviceTest.field(pause,"admission"),"context");}
    private static String workState(Object work){
        invoke(work,"isCurrent"); // Acquire the original scope lock before reading cleanup-thread state.
        final var text=new StringBuilder();
        for(final String field:new String[]{"terminal","producerFinished","pendingDisposals","pendingBindings","disposalFailed","debuggerRetired"})
            text.append(field).append('=').append(I2pBrowsingDeviceTest.field(work,field)).append(';');
        return text.toString();
    }
    private static I2pRequestTiming timing(Object pause){return (I2pRequestTiming)invoke(work(pause),"requestTiming");}
    private static I2pDebuggerCapacity capacity(){return (I2pDebuggerCapacity)I2pBrowsingDeviceTest.field(I2pController.get(),"debuggerCapacity");}
    private static Object awaitHead(ActivityScenario<I2pVisitActivity> scenario,boolean sent,long timeout){
        return awaitHead(scenario,sent,timeout,null);
    }
    private static Object awaitHead(ActivityScenario<I2pVisitActivity> scenario,boolean sent,long timeout,I2pDebuggerCallObservation observation){
        return awaitHead(scenario,sent,timeout,observation,true);
    }
    private static Object awaitHead(ActivityScenario<I2pVisitActivity> scenario,boolean sent,long timeout,I2pDebuggerCallObservation observation,boolean matchSent){
        final var result=new AtomicReference<Object>();
        final var pageObservation=new AtomicReference<>("page_failure_not_observed");
        try{I2pBrowsingDeviceTest.await(scenario,a->{
            final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
            if(sent&&page.startsWith(a.getString(R.string.viewer_page_failed))){
                try{pageObservation.set(pageFailureObservation(a));}
                catch(Throwable unavailable){pageObservation.set("page_state_unavailable");}
                fail("Actual response failed: "+page);
            }
            final var pause=head(a);if(pause==null||(matchSent&&!Boolean.valueOf(sent).equals(I2pBrowsingDeviceTest.field(pause,"sent"))))return false;result.set(pause);return true;
        },timeout,"Original "+(sent?"response":"pre-send")+" checkpoint");}
        catch(RuntimeException|Error failure){
            // Still inside the live Activity scope: later OWNER_LOST/cancel must not
            // replace this original failure observation. Keep the primary assertion.
            if(observation!=null)try{
                final var queue=new AtomicReference<>("queue_unavailable");
                try{BoundedActivityAction.onActivity(scenario,a->queue.set(prefixQueue(a)));}
                catch(Throwable unavailable){failure.addSuppressed(unavailable);}
                final String state="response_wait_failed_before_teardown:"+observation.freeze()+";"+queue.get()+";"+pageObservation.get();
                android.util.Log.i("P053OwnedDebugger",state);emit(state);
            }catch(Throwable unavailable){failure.addSuppressed(unavailable);}
            throw failure;
        }
        return result.get();
    }
    private static final class PrefixCheckpoints {
        final java.util.Set<Object> favicons=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Object mainWork,mainAdmission;
    }
    /** Explicit bounded fixture actions; never grants STEP/RUN to an incidental request. */
    private static Object awaitPrefixHead(ActivityScenario<I2pVisitActivity> scenario,boolean sent,long timeout,
            I2pDebuggerCallObservation observation,PrefixCheckpoints prefix){
        final long until=SystemClock.elapsedRealtime()+timeout;
        while(true){
            final long remaining=until-SystemClock.elapsedRealtime();assertTrue("Original prefix checkpoint deadline",remaining>0);
            final Object pause=awaitHead(scenario,sent,remaining,observation,false);
            final String label=(String)I2pBrowsingDeviceTest.field(pause,"label");
            BoundedActivityAction.onActivity(scenario,a->{final String state="prefix_before_control:"+prefixQueue(a);android.util.Log.i("P053OwnedDebugger",state);emit(state);});
            if(("GET "+URL).equals(label)){
                assertEquals("The intended main checkpoint phase",sent,I2pBrowsingDeviceTest.field(pause,"sent"));return pause;
            }
            assertEquals("Only the exact owned incidental favicon may precede the intended main", "GET https://purl-good.i2p/favicon.ico",label);
            assertEquals(false,I2pBrowsingDeviceTest.field(pause,"sent"));
            final Object value=work(pause);assertTrue("At most two distinct fixture favicon DROPs",prefix.favicons.size()<2&&prefix.favicons.add(value));
            final Object scope=I2pBrowsingDeviceTest.field(value,"this$0");
            synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){
                assertNull("An incidental unsent request has no Call",I2pBrowsingDeviceTest.field(value,"call"));
                assertNull(I2pBrowsingDeviceTest.field(value,"response"));
            }
            BoundedActivityAction.onActivity(scenario,a->{assertSame(pause,head(a));assertTrue(a.findViewById(R.id.action_drop).performClick());});
            I2pBrowsingDeviceTest.await(scenario,a->originalDisposed(value),Math.min(10000,remaining),"Exact incidental favicon producer/disposal/claim receipt");
        }
    }
    private static boolean originalDisposed(Object value){return originalDisposed(value,null);}
    private static boolean originalDisposed(Object value,Object expectedResponseLease){
        final Object scope=I2pBrowsingDeviceTest.field(value,"this$0");
        synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){
            assertFalse((boolean)I2pBrowsingDeviceTest.field(value,"disposalFailed"));
            if(!(boolean)I2pBrowsingDeviceTest.field(value,"terminal")||!(boolean)I2pBrowsingDeviceTest.field(value,"producerFinished")
                    ||!(boolean)I2pBrowsingDeviceTest.field(value,"debuggerRetired")
                    ||(int)I2pBrowsingDeviceTest.field(value,"pendingDisposals")!=0||(int)I2pBrowsingDeviceTest.field(value,"pendingBindings")!=0)return false;
            assertNull(I2pBrowsingDeviceTest.field(value,"call"));
            assertFalse("Original disposed work must leave its active scope",
                    ((java.util.Collection<?>)I2pBrowsingDeviceTest.field(scope,"active")).contains(value));
            final Object retainedLease=I2pBrowsingDeviceTest.field(value,"response");
            if(expectedResponseLease==null)assertNull(retainedLease);
            else {
                assertSame("The exact original response identity remains the duplicate-close guard",expectedResponseLease,retainedLease);
                assertTrue("Original response closure completed with no pending/failed disposal",
                        ((AtomicBoolean)I2pBrowsingDeviceTest.field(retainedLease,"closed")).get());
            }
            final Object claim=I2pBrowsingDeviceTest.field(value,"debuggerClaim");assertNotNull(claim);
            final Object owner=I2pBrowsingDeviceTest.field(claim,"capacity");assertSame(capacity(),owner);
            synchronized(owner){assertTrue((boolean)I2pBrowsingDeviceTest.field(claim,"attached"));return (boolean)I2pBrowsingDeviceTest.field(claim,"released");}
        }
    }
    private static void assertOnlyUnsentFaviconOrEmpty(I2pVisitActivity activity,Object original){
        final Object debugger=I2pBrowsingDeviceTest.field(activity,"debugger");
        synchronized(I2pBrowsingDeviceTest.field(debugger,"lock")){
            for(final var pause:(java.util.List<?>)I2pBrowsingDeviceTest.field(debugger,"paused")){
                if(I2pBrowsingDeviceTest.field(pause,"decision")!=null)continue;
                assertNotSame("Native forwarding cannot gain a response checkpoint",original,work(pause));
                assertEquals(false,I2pBrowsingDeviceTest.field(pause,"sent"));
                assertEquals("GET https://purl-good.i2p/favicon.ico",I2pBrowsingDeviceTest.field(pause,"label"));
            }
        }
    }
    private static String prefixQueue(I2pVisitActivity activity){
        final Object debugger=I2pBrowsingDeviceTest.field(activity,"debugger");final var pauses=new ArrayList<Object>();
        synchronized(I2pBrowsingDeviceTest.field(debugger,"lock")){pauses.addAll((java.util.List<?>)I2pBrowsingDeviceTest.field(debugger,"paused"));}
        final var text=new StringBuilder("queue[count=").append(pauses.size()).append(",charged=").append(capacity().occupied());int shown=0;
        for(final Object pause:pauses){
            if(shown++==6){text.append(",truncated=true");break;}
            final String label=(String)I2pBrowsingDeviceTest.field(pause,"label");final Object value=work(pause);
            text.append(";type=").append(("GET "+URL).equals(label)?"main":"GET https://purl-good.i2p/favicon.ico".equals(label)?"favicon":"other")
                    .append(",sent=").append(I2pBrowsingDeviceTest.field(pause,"sent"));
            final Object scope=I2pBrowsingDeviceTest.field(value,"this$0");
            synchronized(I2pBrowsingDeviceTest.field(scope,"lock")){appendCapacityWork(text,value);}
        }
        return text.append(']').toString();
    }
    private static String pageFailureObservation(I2pVisitActivity activity){
        final Object page=I2pBrowsingDeviceTest.field(I2pBrowsingDeviceTest.field(activity,"renderer"),"page");
        // The production page state uses this monitor for all request/provider updates.
        synchronized(page){
            final var text=new StringBuilder("page[");
            for(final String field:new String[]{"adapterFailure","adapterHttpFailure","responseObserved","nativeForwarded","finishObserved","failureMessage","httpStatus"})
                text.append(field).append('=').append(I2pBrowsingDeviceTest.field(page,field)).append(',');
            return text.append(']').toString();
        }
    }
    private static void enable(ActivityScenario<I2pVisitActivity> scenario){
        BoundedActivityAction.onActivity(scenario,a->{if(a.findViewById(R.id.advanced_layout).getVisibility()!=View.VISIBLE)assertTrue(a.findViewById(R.id.advanced).performClick());});
        click(scenario,R.id.enable_debug_switch);
        BoundedActivityAction.onActivity(scenario,a->{assertTrue(((CompoundButton)a.findViewById(R.id.enable_debug_switch)).isChecked());assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_unavailable)).getText().toString().equals(a.getString(R.string.i2p_debug_notice)));});
    }
    private static void click(ActivityScenario<I2pVisitActivity> scenario,int id){
        I2pBrowsingDeviceTest.await(scenario,a->{
            assertNull("No modal prompt covers controls",I2pBrowsingDeviceTest.field(a,"debugPrompt"));
            final View view=a.findViewById(id);if(!view.isShown()||!view.isEnabled()||view.getWidth()==0||view.getHeight()==0||view.isLayoutRequested())return false;
            view.requestRectangleOnScreen(new Rect(0,0,view.getWidth(),view.getHeight()),true);return view.getGlobalVisibleRect(new Rect());
        },10000,"Visible reachable control "+id);
        BoundedActivityAction.onActivity(scenario,a->{final View view=a.findViewById(id);assertTrue(view.isShown()&&view.isEnabled()&&view.isClickable());if(view instanceof CompoundButton) view.performClick();else assertTrue(view.performClick());});
    }
}
