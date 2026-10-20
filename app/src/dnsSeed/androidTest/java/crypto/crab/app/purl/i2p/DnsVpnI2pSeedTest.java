package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.dnsvpn.DnsVpnDeviceTest;
import crypto.crab.app.purl.dnsvpn.DnsVpnTrialActivity;
import crypto.crab.app.purl.dnsvpn.DnsVpnTrialService;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.net.InetAddress;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Approved excluded network-bound bootstrap discriminator. Original owner/TLS/seed; no reset. */
@IsolatedTorProbe
public final class DnsVpnI2pSeedTest {
    private static final String URL="http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
    private static final String SEED="reseed.stormycloud.org";
    @Test public void originalFreshBootstrapUsesBoundSeedWhilePageSeedHintIsRefused() throws Exception {
        final var args=InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit disposable bootstrap discriminator","true".equals(args.getString("purlDnsVpnI2pSeed")));
        final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl",context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(Integer.parseInt(args.getString("purlDnsVpnExpectedSdk")),android.os.Build.VERSION.SDK_INT);
        assertTrue(android.os.Build.VERSION.SDK_INT>=30);assertEquals("x86_64",android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final var provider=WebView.getCurrentWebViewPackage();assertNotNull(provider);
        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_bootstrap_identity").put("sdk",android.os.Build.VERSION.SDK_INT)
                .put("abi","x86_64").put("page_size",4096).put("provider",provider.packageName).put("version",provider.versionName)
                .put("uid",android.os.Process.myUid()).put("fingerprint",android.os.Build.FINGERPRINT));
        final var root=context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        assertFalse("Fresh original bootstrap required; no authority is removed",Files.exists(root,java.nio.file.LinkOption.NOFOLLOW_LINKS));
        assertNull(I2pLifetimeDeviceTest.main(()->I2pBrowsingDeviceTest.field(I2pController.get(),"active")));
        final var manager=context.getSystemService(android.app.ActivityManager.class);assertNotNull(manager.getRunningAppProcesses());
        for(final var p:manager.getRunningAppProcesses())assertNotEquals(context.getPackageName()+":i2p_prepare",p.processName);
        I2pRunAdmission.requireAvailable();
        final var cm=context.getSystemService(ConnectivityManager.class);assertFalse("Never replace another VPN",DnsVpnDeviceTest.hasVpn(cm));
        // The original worker must be the first seed lookup in this fresh guest;
        // an earlier positive resolver control would populate the underlying cache.
        outsideResolverControl("before");
        final boolean oldJs=SharedPreferencesUtils.isAppUseJavascript(context),oldTor=SharedPreferencesUtils.isAppUseTor(context),oldSafe=SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        DnsVpnTrialService.Session session=null;
        try {
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context,false));assertTrue(SharedPreferencesUtils.setAppUseTor(context,false));
            assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context,false));
            final byte[] naming=acceptedNaming(context);
            try(final var binding=new DnsVpnDeviceTest.TrialBinding(context.getApplicationContext());
                final ActivityScenario<DnsVpnTrialActivity> trial=ActivityScenario.launch(new Intent(context,DnsVpnTrialActivity.class))) {
                DnsVpnDeviceTest.awaitTrial(trial,DnsVpnTrialActivity::connected,"Original trial binding");
                assertNotNull("Fresh disposable system consent required",android.net.VpnService.prepare(context));
                BoundedActivityAction.onActivity(trial,DnsVpnTrialActivity::prepareTrial);DnsVpnDeviceTest.chooseConsent(true);
                DnsVpnDeviceTest.awaitTrial(trial,a->a.prepared,"Actual VPN consent");
                final var owned=new AtomicReference<DnsVpnTrialService.Session>();
                BoundedActivityAction.onActivity(trial,a->{try{a.beginTrial();owned.set(a.session);}catch(Exception e){throw new AssertionError(e);}});
                session=owned.get();assertNotNull(session);final var guard=session;
                await(()->DnsVpnDeviceTest.hasVpn(cm),5000,"Original VPN network");DnsVpnDeviceTest.networks(cm,"fresh_i2p_guarded");
                DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_bootstrap_guard_started").put("original_fd",session.originalFd));
                final boolean hintRefused=pageSeedHint(context, guard);
                final var previous=(I2pController.Preparation)null;
                try(final ActivityScenario<I2pVisitActivity> viewer=ActivityScenario.launch(new Intent(context,I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,URL));
                    final var finish=BoundedActivityAction.finishBeforeClose(viewer)) {
                    BoundedActivityAction.onActivity(viewer,a->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                    I2pBrowsingDeviceTest.await(viewer,a->I2pController.get().startRefusal(a,I2pVisitDestination.parse(URL))==I2pController.StartRefusal.NONE,
                            15000,"Actual guarded foreground/unmetered/current admission");
                    DnsVpnDeviceTest.assertHealthy(guard);I2pBrowsingDeviceTest.start(viewer,true);
                    I2pBrowsingDeviceTest.await(viewer,a->I2pBrowsingDeviceTest.preparation(a)!=null,15000,"Original confirmed preparation");
                    final var original=read(viewer,I2pBrowsingDeviceTest::preparation);assertNotNull(original);
                    try {
                        await(()->{
                            DnsVpnDeviceTest.assertHealthy(guard);
                            return read(viewer,a->{
                                assertSame(original,I2pBrowsingDeviceTest.preparation(a));
                                assertNotEquals(I2pGenerationOwner.Retirement.BLOCKED,original.owner.snapshot().retirement);
                                return a.findViewById(R.id.i2p_visit_load).isEnabled()
                                        || original.owner.snapshot().retirement==I2pGenerationOwner.Retirement.COMPLETE;
                            });
                        },Math.max(1,guard.startedMs+95000-SystemClock.elapsedRealtime()),"Original guarded bootstrap result");
                        final boolean ready=read(viewer,a->a.findViewById(R.id.i2p_visit_load).isEnabled());
                        final var lookup=DnsVpnSeedPermit.observation();
                        assertTrue("Actual original-worker lookup required",lookup.getBoolean("began"));
                        assertEquals(original.workerIdentity.pid,lookup.getInt("workerPid"));
                        boolean pageLoaded=false;
                        if(ready){
                            assertTrue("Public network-bound lookup returned",lookup.getBoolean("returned"));
                            assertTrue(lookup.getInt("addresses")>0);
                            assertTrue(Files.exists(root.resolve("enrollment-v1")));
                            BoundedActivityAction.onActivity(viewer,a->{
                                assertEquals("0",((TextView)a.findViewById(R.id.request_counter_value)).getText().toString());
                                final WebView web=a.findViewById(R.id.activity_web_view);
                                assertTrue(a.i2pRendererRoute(web).isCurrent());assertFalse(web.getSettings().getJavaScriptEnabled());
                                assertTrue(a.findViewById(R.id.i2p_visit_load).performClick());
                            });
                            await(()->read(viewer,a->{
                                final var page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
                                if(page.startsWith(a.getString(R.string.viewer_page_failed)))throw new AssertionError("Real page failed: "+" (original request failure)");
                                final WebView web=a.findViewById(R.id.activity_web_view);
                                return page.equals(a.getString(R.string.viewer_page_loaded))&&web.getTitle()!=null&&web.getTitle().contains("I2P");
                            }),Math.max(1,guard.startedMs+108000-SystemClock.elapsedRealtime()),"Actual guarded I2P page");
                            pageLoaded=true;
                            I2pBrowsingDeviceTest.stop(viewer);
                            await(()->I2pLifetimeDeviceTest.main(()->original.owner.snapshot().retirement)==I2pGenerationOwner.Retirement.COMPLETE,
                                    10000,"Original explicit Stop retirement");
                            assertEquals(I2pGenerationOwner.Cause.STOP,original.owner.snapshot().cause);
                        }
                        I2pLifetimeDeviceTest.main(()->{
                            assertTrue(original.binderDead.get());assertTrue(original.processAbsent);assertTrue(original.namingReleased);
                            assertNotNull(original.retiredWriter);assertTrue(original.renderers.isEmpty());return null;
                        });
                        assertTrue(I2pProcessIdentity.retired(original.workerIdentity));
                        final String destinationRequests=read(viewer,a->((TextView)a.findViewById(R.id.request_counter_value)).getText().toString());
                        if(!ready)assertEquals("0",destinationRequests);
                        final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat"));
                        final boolean enrolled=Files.exists(root.resolve("enrollment-v1"));
                        assertEquals("Only real engine readiness grants enrollment",ready,enrolled);
                        assertArrayEquals(naming,currentNaming(context));
                        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_result").put("stage",original.observedStage)
                                .put("cause",original.owner.snapshot().cause.name()).put("worker_pid",original.workerIdentity.pid)
                                .put("worker_uid",original.workerIdentity.uid).put("underlying_network",lookup.getLong("underlying"))
                                .put("resolver_began",lookup.getBoolean("began")).put("resolver_returned",lookup.getBoolean("returned"))
                                .put("addresses",lookup.getInt("addresses")).put("lookup_ms",lookup.getLong("lookupMs"))
                                .put("lookup_began_ms",lookup.getLong("lookupBegan")).put("lookup_returned_ms",lookup.getLong("lookupReturned"))
                                .put("lookup_began_wall_ms",lookup.getLong("lookupBeganWall")).put("lookup_returned_wall_ms",lookup.getLong("lookupReturnedWall"))
                                .put("destination_requests",Integer.parseInt(destinationRequests)).put("page_seed_hint_refused",hintRefused).put("real_engine_ready",ready).put("real_page_loaded",pageLoaded).put("enrolled",enrolled)
                                .put("binder_dead",original.binderDead.get()).put("process_absent",original.processAbsent)
                                .put("writer_retired",original.retiredWriter!=null).put("naming_released",original.namingReleased)
                                .put("outcome",ready?"SCOPED_BOOTSTRAP_AND_PAGE_COMPATIBLE":lookup.getBoolean("returned")?"BOOTSTRAP_FAILED_AFTER_RESOLUTION":"NETWORK_BOUND_RESOLUTION_UNSUPPORTED"));
                        guard.stop();assertTrue("Original TUN reader and descriptor retirement",guard.awaitRetired(2000));
                        DnsVpnDeviceTest.receipts(guard,"i2p_bootstrap_guard_retired");await(()->!DnsVpnDeviceTest.hasVpn(cm),5000,"Original VPN removed");
                        BoundedActivityAction.onActivity(viewer,a->{
                            assertSame(original,I2pBrowsingDeviceTest.preparation(a));
                            assertEquals(I2pGenerationOwner.Retirement.COMPLETE,original.owner.snapshot().retirement);
                            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                            assertEquals(destinationRequests,((TextView)a.findViewById(R.id.request_counter_value)).getText().toString());
                        });
                        assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));assertArrayEquals(naming,currentNaming(context));
                        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_discriminator_complete")
                                .put("guarded_bootstrap_compatible",ready).put("identity_preserved",true).put("naming_preserved",true).put("page_seed_hint_refused",hintRefused)
                                .put("automatic_restart",false).put("dns_containment_verified",false));
                        positiveOriginalResolver(); // Positive after original worker and TUN retirement.
                        outsideResolverControl("after");
                        assertTrue("Missing actual page-seed TUN receipt still fails acceptance",hintRefused);
                    } finally {if(viewer.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)BoundedActivityAction.onActivity(viewer,android.app.Activity::finish);I2pLifetimeDeviceTest.awaitControllerRetirement(previous);}
                }
            }
        } finally {
            try {if(session!=null){session.stop();assertTrue("Final original TUN retirement",session.awaitRetired(2000));DnsVpnDeviceTest.receipts(session,"i2p_seed_final_guard_retired");}}
            finally {SharedPreferencesUtils.setAppUseJavascript(context,oldJs);SharedPreferencesUtils.setAppUseTor(context,oldTor);SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe);}
        }
    }
    private static boolean pageSeedHint(Context context,DnsVpnTrialService.Session guard)throws Exception {
        final var field=crypto.crab.app.purl.utils.TorUtils.class.getDeclaredField("httpClientNoTor");field.setAccessible(true);
        final var previous=crypto.crab.app.purl.utils.TorUtils.getHttpClient(false);
        final String url="https://purl-seed-hint.invalid/",title="owned_original_seed_hint";
        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_hint_start").put("host",SEED));
        final String html="<!doctype html><html><head><title>"+title+"</title><link rel=icon href='data:,'><link rel='dns-prefetch' href='//reseed.stormycloud.org'></head><body>Owned seed hint</body></html>";
        final var controlled=previous.newBuilder().dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool(0,1,TimeUnit.SECONDS))
                .addInterceptor(chain->{
                    if(!url.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))throw new java.io.IOException("Only owned hint document");
                    return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("Owned hint")
                            .header("Content-Type","text/html; charset=utf-8").header("Cache-Control","no-store")
                            .body(okhttp3.ResponseBody.create(html,okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
                }).build();
        try{
            field.set(null,controlled);
            try(final ActivityScenario<WebActivity> view=ActivityScenario.launch(new Intent(context,WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,url));
                final var finish=BoundedActivityAction.finishBeforeClose(view)){
                await(()->{
                    final var loaded=new java.util.concurrent.atomic.AtomicBoolean();
                    BoundedActivityAction.onActivity(view,a->{final WebView web=a.findViewById(R.id.activity_web_view);
                        if(title.equals(web.getTitle())&&web.getProgress()==100){assertFalse(web.getSettings().getJavaScriptEnabled());loaded.set(true);}});
                    return loaded.get();
                },15000,"Actual scripts-off seed hint document");
                final long hintUntil=SystemClock.elapsedRealtime()+5000;
                boolean refused;
                do { refused=guard.snapshot().receipts.stream().anyMatch(r->SEED.equals(r.host)&&(r.type==1||r.type==28));
                    if(refused)break;SystemClock.sleep(25);
                }while(SystemClock.elapsedRealtime()<hintUntil);
                assertFalse("A page cannot mint an engine bypass",DnsVpnSeedPermit.observation().getBoolean("began"));
                DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_page_hint_refused").put("host",SEED).put("scripts",false).put("actual_tun_refusal",refused));
                return refused;
            }
        }finally{field.set(null,previous);controlled.dispatcher().executorService().shutdownNow();controlled.connectionPool().evictAll();}
    }
    private static void outsideResolverControl(String phase)throws Exception {
        final String host="purl-i2p-seed-"+phase+"-"+Long.toHexString(SystemClock.elapsedRealtimeNanos())+".example.com";
        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_resolver_control").put("phase",phase).put("state","start").put("host",host));
        final var task=new FutureTask<Boolean>(()->{try{InetAddress.getAllByName(host);return true;}catch(java.net.UnknownHostException expected){return false;}});
        final var thread=new Thread(task,"p053-seed-"+phase+"-control");thread.setDaemon(true);thread.start();
        final boolean resolved;
        try{resolved=task.get(7,TimeUnit.SECONDS);}finally{task.cancel(true);thread.join(1000);assertFalse("Original outside control thread retired",thread.isAlive());}
        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_seed_resolver_control").put("phase",phase).put("state","end").put("host",host).put("resolved",resolved).put("thread_joined",true));
    }
    private static void positiveOriginalResolver() throws Exception {
        final var task=new FutureTask<Integer>(()->InetAddress.getAllByName(SEED).length);
        final var thread=new Thread(task,"p053-positive-seed-resolver");thread.setDaemon(true);thread.start();
        final int count;
        try {count=task.get(7,TimeUnit.SECONDS);}finally{task.cancel(true);thread.join(1000);assertFalse("Original positive resolver thread retired",thread.isAlive());}
        assertTrue(count>0);DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_bootstrap_resolver_positive").put("host",SEED).put("addresses",count).put("thread_joined",true));
    }
    private static byte[] acceptedNaming(Context context) throws Exception {
        try(final var store=AndroidI2pNamingFiles.open(context)) {
            final var current=store.refresh();assertTrue(current.status==I2pNamingStore.Status.NEVER_INITIALIZED||current.status==I2pNamingStore.Status.PRESENT);
            if(current.status==I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,store.commitAccepted(store.prepare(current,List.of())).status);
        }return currentNaming(context);
    }
    private static byte[] currentNaming(Context context) throws Exception {try(final var store=AndroidI2pNamingFiles.open(context)){final var value=store.refresh();assertEquals(I2pNamingStore.Status.PRESENT,value.status);return I2pNamingCodec.encode(value.snapshot);}}
    private static <T>T read(ActivityScenario<I2pVisitActivity> viewer,java.util.function.Function<I2pVisitActivity,T> query){final var value=new AtomicReference<T>();BoundedActivityAction.onActivity(viewer,a->value.set(query.apply(a)));return value.get();}
    @FunctionalInterface private interface Check {boolean get() throws Exception;}
    private static void await(Check check,long millis,String label) throws Exception {final long end=SystemClock.elapsedRealtime()+millis;do{if(check.get())return;SystemClock.sleep(25);}while(SystemClock.elapsedRealtime()<end);fail(label+" did not complete");}
}
