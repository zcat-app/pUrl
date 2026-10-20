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
import java.util.concurrent.atomic.*;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Exact owned-emulator original worker, route, public client and visible debugger. No fake readiness. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public final class I2pDebuggerDeviceTest {
    private static final String URL="http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/en/";
    @Test public void actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires() throws Exception {
        final var args=InstrumentationRegistry.getArguments();assertEquals("true",args.getString("purlI2pDebugger"));
        assertEquals(Integer.parseInt(args.getString("purlI2pDebuggerExpectedSdk")),android.os.Build.VERSION.SDK_INT);
        assertTrue(android.os.Build.VERSION.SDK_INT==30||android.os.Build.VERSION.SDK_INT==36);
        assertEquals("ranchu",android.os.Build.HARDWARE);assertEquals("x86_64",android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        I2pRunAdmission.requireAvailable();
        final boolean js=SharedPreferencesUtils.isAppUseJavascript(context),tor=SharedPreferencesUtils.isAppUseTor(context),safe=SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var prior=new ArrayList<I2pNamingCodec.Entry>();final var written=new ArrayList<I2pNamingCodec.Entry>();boolean committed=false;
        final var root=context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");final var key=root.resolve("router.keys.dat");
        final byte[] previous=Files.isRegularFile(key)?I2pLifetimeDeviceTest.boundedIdentity(key):null;
        try {
            try(final var names=AndroidI2pNamingFiles.open(context)) {
                final var current=names.refresh();assertTrue(current.status==I2pNamingStore.Status.NEVER_INITIALIZED||current.status==I2pNamingStore.Status.PRESENT);
                if(current.snapshot!=null)prior.addAll(current.snapshot.entries);written.addAll(prior);
                final String destination;
                try(final var in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("i2p-project-destination.txt")) {
                    final var bytes=crypto.crab.app.purl.DeviceTestInput.readBounded(in,16384);assertTrue(bytes.length<=16384);destination=new String(bytes,StandardCharsets.US_ASCII).trim();
                }
                final var existing=written.stream().filter(e->e.name.equals("i2p-projekt.i2p")).findFirst();
                if(existing.isPresent())assertEquals("Existing trust is never replaced",destination,existing.get().destination);
                else written.add(new I2pNamingCodec.Entry("i2p-projekt.i2p",destination,"Explicit owned debugger fixture: published I2P project Destination"));
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,names.commitAccepted(names.prepare(current,written)).status);committed=true;
            }
            SharedPreferencesUtils.setAppUseJavascript(context,false);SharedPreferencesUtils.setAppUseTor(context,true);SharedPreferencesUtils.setAppUseSafeBrowsing(context,false);
            final var sends=new AtomicInteger();
            try(final ActivityScenario<I2pVisitActivity> scenario=ActivityScenario.launch(new Intent(context,I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,URL));
                final var finish=BoundedActivityAction.finishBeforeClose(scenario)) {
                BoundedActivityAction.onActivity(scenario,a->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                I2pBrowsingDeviceTest.await(scenario,a->I2pController.get().startRefusal(a,I2pVisitDestination.parse(URL))==I2pController.StartRefusal.NONE,15000,"Original admission");
                I2pBrowsingDeviceTest.start(scenario,!Files.exists(root));I2pBrowsingDeviceTest.awaitReady(scenario,600000);
                final var original=new AtomicReference<I2pController.Preparation>();final var route=new AtomicReference<I2pController.RendererRoute>();
                BoundedActivityAction.onActivity(scenario,a->{
                    original.set(I2pBrowsingDeviceTest.preparation(a));route.set(a.i2pRendererRoute(a.findViewById(R.id.activity_web_view)));assertTrue(route.get().isCurrent());
                    try {
                        final var field=I2pController.RendererRoute.class.getDeclaredField("client");field.setAccessible(true);
                        final var client=route.get().client();final var observed=client.newBuilder().addNetworkInterceptor(chain->{if(URL.equals(chain.request().url().toString()))sends.incrementAndGet();return chain.proceed(chain.request());}).build();
                        assertSame(client.connectionPool(),observed.connectionPool());assertEquals(client.protocols(),observed.protocols());field.set(route.get(),observed);
                    }catch(ReflectiveOperationException|java.io.IOException e){throw new AssertionError(e);}
                });
                enable(scenario);assertEquals(0,sends.get());click(scenario,R.id.i2p_visit_load);
                final Object dropped=awaitHead(scenario,false,10000);
                BoundedActivityAction.onActivity(scenario,a->{
                    assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_time)).getText().toString().contains(a.getString(R.string.i2p_debug_not_connected)));
                    assertSame(original.get(),I2pBrowsingDeviceTest.preparation(a));assertEquals(0,sends.get());
                });
                SystemClock.sleep(1200);BoundedActivityAction.onActivity(scenario,a->assertSame(dropped,head(a)));
                click(scenario,R.id.action_drop);I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"Original unsent disposal");assertEquals(0,sends.get());
                click(scenario,R.id.i2p_visit_load);
                for(int step=0;step<2;step++) {
                    final Object before=awaitHead(scenario,false,10000);click(scenario,R.id.action_step);
                    I2pBrowsingDeviceTest.await(scenario,a->head(a)!=before,10000,"Next original checkpoint");
                }
                final Object held=awaitHead(scenario,true,120000);
                final var initial=new AtomicReference<I2pRequestTiming.Snapshot>();
                BoundedActivityAction.onActivity(scenario,a->{
                    final var observed=timing(held).snapshot();assertEquals(I2pRequestTiming.Kind.CONNECTION,observed.kind);
                    assertTrue(observed.incarnation>0&&observed.idleMs>0&&observed.idleMs<60000&&observed.activeMs>0&&observed.activeMs<900000);
                    assertNotNull(original.get().connectionTimes);assertTrue(observed.sessionMs>0);initial.set(observed);
                    assertTrue(((TextView)a.findViewById(R.id.i2p_debugger_time)).getText().toString().contains(a.getString(R.string.i2p_debug_limit_idle)));
                });
                I2pBrowsingDeviceTest.await(scenario,a->{
                    assertSame("No timer may choose a debugger action",held,head(a));assertEquals(1,sends.get());
                    final var observed=timing(held).snapshot();assertEquals(initial.get().incarnation,observed.incarnation);
                    assertEquals(I2pRequestTiming.Kind.CONNECTION,observed.kind);assertTrue(observed.activeMs<=initial.get().activeMs);
                    final var label=(TextView)a.findViewById(R.id.i2p_debugger_time);
                    return observed.idleMs<=15000&&label.getText().toString().contains(a.getString(R.string.i2p_debug_final_seconds));
                },75000,"Actual original-worker final-fifteen-second visible warning");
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
                    return page.equals(a.getString(R.string.viewer_page_loaded))&&((WebView)a.findViewById(R.id.activity_web_view)).getTitle()!=null&&((WebView)a.findViewById(R.id.activity_web_view)).getTitle().contains("I2P");
                },90000,"RUN delivers original held response without another request");assertEquals(1,sends.get());
                I2pBrowsingDeviceTest.await(scenario,a->capacity().occupied()==0,10000,"Actual body disposal");
                enable(scenario);assertEquals(1,sends.get());click(scenario,R.id.i2p_visit_load);awaitHead(scenario,false,10000);
                final byte[] identity=I2pLifetimeDeviceTest.boundedIdentity(key);if(previous!=null)assertArrayEquals(previous,identity);
                I2pBrowsingDeviceTest.stop(scenario);I2pBrowsingDeviceTest.awaitRetired(scenario);
                I2pBrowsingDeviceTest.await(scenario,a->head(a)==null&&capacity().occupied()==0,10000,"Stop cancels original debugger work and cleanup");
                assertEquals(1,sends.get());assertFalse(route.get().isCurrent());assertArrayEquals(identity,I2pLifetimeDeviceTest.boundedIdentity(key));
                emit("actual_worker_timing_countdown_controls_stop_retirement_identity_preserved");
            }
        } finally {
            try {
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
            } finally {SharedPreferencesUtils.setAppUseJavascript(context,js);SharedPreferencesUtils.setAppUseTor(context,tor);SharedPreferencesUtils.setAppUseSafeBrowsing(context,safe);}
        }
    }
    private static byte[] entries(java.util.List<I2pNamingCodec.Entry> values)throws Exception{return I2pNamingCodec.encode(I2pNamingCodec.snapshot(1,values));}
    private static void emit(String event){final var bundle=new android.os.Bundle();bundle.putString("p053_debugger",event);InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);}
    private static Object invoke(Object owner,String name){try{final var method=owner.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(owner);}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}}
    private static Object head(I2pVisitActivity a){return invoke(I2pBrowsingDeviceTest.field(a,"debugger"),"head");}
    private static I2pRequestTiming timing(Object pause){final var admission=I2pBrowsingDeviceTest.field(pause,"admission");final var work=invoke(admission,"context");return (I2pRequestTiming)invoke(work,"requestTiming");}
    private static I2pDebuggerCapacity capacity(){return (I2pDebuggerCapacity)I2pBrowsingDeviceTest.field(I2pController.get(),"debuggerCapacity");}
    private static Object awaitHead(ActivityScenario<I2pVisitActivity> scenario,boolean sent,long timeout){
        final var result=new AtomicReference<Object>();
        I2pBrowsingDeviceTest.await(scenario,a->{
            final String page=((TextView)a.findViewById(R.id.viewer_page_summary)).getText().toString();
            if(sent&&page.startsWith(a.getString(R.string.viewer_page_failed)))fail("Actual response failed: "+page);
            final var pause=head(a);if(pause==null||!Boolean.valueOf(sent).equals(I2pBrowsingDeviceTest.field(pause,"sent")))return false;result.set(pause);return true;
        },timeout,"Original "+(sent?"response":"pre-send")+" checkpoint");return result.get();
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
