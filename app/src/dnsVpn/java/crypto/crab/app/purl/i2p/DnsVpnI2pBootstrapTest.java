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

/** Negative fresh-bootstrap discriminator only. No fake resolver, engine, seed or recovery reset. */
@IsolatedTorProbe
public final class DnsVpnI2pBootstrapTest {
    private static final String URL="http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
    private static final String SEED="reseed.stormycloud.org";
    @Test public void originalFreshBootstrapReachesRefusingGuardAndRetiresWithoutReset() throws Exception {
        final var args=InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit disposable bootstrap discriminator","true".equals(args.getString("purlDnsVpnI2pBootstrap")));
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
        assertFalse("Fresh original bootstrap required; no authority is removed",Files.exists(root));
        assertNull(I2pLifetimeDeviceTest.main(()->I2pBrowsingDeviceTest.field(I2pController.get(),"active")));
        final var manager=context.getSystemService(android.app.ActivityManager.class);assertNotNull(manager.getRunningAppProcesses());
        for(final var p:manager.getRunningAppProcesses())assertNotEquals(context.getPackageName()+":i2p_prepare",p.processName);
        I2pRunAdmission.requireAvailable();
        final var cm=context.getSystemService(ConnectivityManager.class);assertFalse("Never replace another VPN",DnsVpnDeviceTest.hasVpn(cm));
        positiveOriginalResolver(); // Runs before VPN and before the fresh private VM exists.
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
                                assertFalse("Unexpected readiness is not negative compatibility proof",a.findViewById(R.id.i2p_visit_load).isEnabled());
                                assertEquals("Start must never load a page","0",((TextView)a.findViewById(R.id.request_counter_value)).getText().toString());
                                assertNotEquals("Retirement uncertainty cannot pass",I2pGenerationOwner.Retirement.BLOCKED,original.owner.snapshot().retirement);
                                return original.owner.snapshot().retirement==I2pGenerationOwner.Retirement.COMPLETE;
                            });
                        },60000,"Actual guarded fresh bootstrap terminal retirement");
                        final var receipt=guard.snapshot().receipts.stream().filter(r->SEED.equals(r.host)&&(r.type==1||r.type==28)).findFirst();
                        assertTrue("Positive original private-worker seed question/refusal required",receipt.isPresent());
                        I2pLifetimeDeviceTest.main(()->{
                            assertEquals("https-fetch",original.observedStage);
                            assertEquals(I2pGenerationOwner.Cause.PROCESS_LOST,original.owner.snapshot().cause);
                            assertTrue(original.binderDead.get());assertTrue(original.processAbsent);assertTrue(original.namingReleased);
                            assertNotNull(original.retiredWriter);assertTrue(original.renderers.isEmpty());
                            assertEquals(android.os.Process.myUid(),original.workerIdentity.uid);return null;
                        });
                        assertTrue(I2pProcessIdentity.retired(original.workerIdentity));
                        final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat"));
                        final boolean enrolled=Files.exists(root.resolve("enrollment-v1"));
                        assertFalse("Failed first bootstrap is not silently enrolled",enrolled);
                        assertArrayEquals(naming,currentNaming(context));
                        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_bootstrap_guard_refusal").put("host",SEED)
                                .put("stage",original.observedStage).put("cause",original.owner.snapshot().cause.name())
                                .put("worker_pid",original.workerIdentity.pid).put("worker_uid",original.workerIdentity.uid)
                                .put("binder_dead",original.binderDead.get()).put("process_absent",original.processAbsent)
                                .put("naming_released",original.namingReleased).put("writer_retired",original.retiredWriter!=null)
                                .put("identity_present",identity.length>0).put("enrolled",enrolled).put("destination_requests",0));
                        guard.stop();assertTrue("Original TUN reader and descriptor retirement",guard.awaitRetired(2000));
                        DnsVpnDeviceTest.receipts(guard,"i2p_bootstrap_guard_retired");await(()->!DnsVpnDeviceTest.hasVpn(cm),5000,"Original VPN removed");
                        BoundedActivityAction.onActivity(viewer,a->{
                            assertSame(original,I2pBrowsingDeviceTest.preparation(a));
                            assertEquals(I2pGenerationOwner.Retirement.COMPLETE,original.owner.snapshot().retirement);
                            assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                            assertEquals("0",((TextView)a.findViewById(R.id.request_counter_value)).getText().toString());
                        });
                        assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));assertArrayEquals(naming,currentNaming(context));
                        DnsVpnDeviceTest.emit(new JSONObject().put("event","i2p_bootstrap_discriminator_complete")
                                .put("guarded_bootstrap_compatible",false).put("identity_preserved",true).put("naming_preserved",true)
                                .put("automatic_restart",false).put("dns_containment_verified",false));
                    } finally {if(viewer.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)BoundedActivityAction.onActivity(viewer,android.app.Activity::finish);I2pLifetimeDeviceTest.awaitControllerRetirement(previous);}
                }
            }
        } finally {
            try {if(session!=null){session.stop();assertTrue("Final original TUN retirement",session.awaitRetired(2000));}}
            finally {SharedPreferencesUtils.setAppUseJavascript(context,oldJs);SharedPreferencesUtils.setAppUseTor(context,oldTor);SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe);}
        }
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
