package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

/** Explicit ordinary-package UI/public-protocol checks. Synthetic peers only; no app-data clearing. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public final class LiveDeliveryDeviceTest {
    private final android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final ArrayList<File> ownedControls=new ArrayList<>();
    private interface Check {boolean get() throws Exception;}
    private static void await(Check condition,long timeout,String message)throws Exception {
        final long end=SystemClock.uptimeMillis()+timeout;
        while(SystemClock.uptimeMillis()<end){if(condition.get())return;SystemClock.sleep(50);}fail(message);
    }
    private static PrivateLibrarySession session(PrivateLibraryActivity activity) {
        try {final var f=PrivateLibraryActivity.class.getDeclaredField("session");f.setAccessible(true);return (PrivateLibrarySession)f.get(activity);}
        catch(Exception failure){throw new AssertionError(failure);}
    }
    private static <T> T read(ActivityScenario<PrivateLibraryActivity> screen,Function<PrivateLibrarySession,T> query) {
        final var result=new AtomicReference<T>();BoundedActivityAction.onActivity(screen,a->result.set(query.apply(session(a))));return result.get();
    }
    private static View find(View view,int id){
        if(view.getId()==id)return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final var found=find(group.getChildAt(i),id);if(found!=null)return found;}return null;
    }
    private static void tap(ActivityScenario<PrivateLibraryActivity> screen,int id)throws Exception {
        BoundedActivityAction.onActivity(screen,a->{if(!LibraryControlViews.pinned(id) || LibraryControlViews.inline(a,id)){final RecyclerView rows=a.findViewById(R.id.library_rows);rows.scrollToPosition(LibraryControlViews.inline(a,id)?rows.getAdapter().getItemCount()-1:0);}});
        await(()->{final var found=new java.util.concurrent.atomic.AtomicBoolean();BoundedActivityAction.onActivity(screen,a->{final var v=find(LibraryControlViews.scope(a,id),id);
            if(v!=null){v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);found.set(v.isShown());}});return found.get();},10000,"Live control reachable: "+id+"; "+read(screen,s->s.state+" / "+s.notice));
        onView(withId(id)).perform(click());
    }
    private static void state(ActivityScenario<PrivateLibraryActivity> screen,PrivateLibrarySession.State value)throws Exception {
        await(()->read(screen,s->!s.busy && s.state==value),120000,"Expected private content state "+value);
    }
    private ActivityScenario<PrivateLibraryActivity> open()throws Exception {
        final var result=ActivityScenario.launch(PrivateLibraryActivity.class);
        BoundedActivityAction.onActivity(result,a->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        state(result,PrivateLibrarySession.State.LIBRARY);return result;
    }
    private String peer(String mode,String kind,int size,String code)throws Exception {
        final String nonce=UUID.randomUUID().toString().replace("-","");
        final var run=InstrumentationRegistry.getArguments().getString("purlLiveNonce");assertNotNull(run);assertTrue(run.matches("[a-f0-9]{32}"));
        final var request=new File(context.getCacheDir(),"live-request-"+run);final var response=new File(context.getCacheDir(),"live-response-"+nonce);
        assertFalse("No unrelated pending test peer",request.exists());ownedControls.add(request);ownedControls.add(response);
        final var json=new JSONObject().put("nonce",nonce).put("Mode",mode).put("Kind",kind).put("Size",size).put("Code",code);
        final var pending=new File(request.getPath()+".pending");ownedControls.add(pending);
        Files.writeString(pending.toPath(),json.toString(),StandardCharsets.UTF_8);Files.move(pending.toPath(),request.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);return nonce;
    }
    private JSONObject response(String nonce,String field)throws Exception {
        final var file=new File(context.getCacheDir(),"live-response-"+nonce);final var result=new AtomicReference<JSONObject>();
        await(()->{if(!file.exists())return false;try{final var json=new JSONObject(Files.readString(file.toPath()));if(json.has(field)){result.set(json);return true;}
            assertFalse("Original synthetic peer retired before "+field+"; setup="+json.optString("setup_failure_kind","unrecorded")
                    +" sockets="+json.optInt("sockets",-1)+" closed="+json.optInt("closed",-1),json.optBoolean("done"));
        }catch(org.json.JSONException|java.io.IOException partial){}return false;},350000,"Original synthetic peer "+field);
        assertTrue(file.delete());return result.get();
    }
    private static void start(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        tap(screen,R.id.live_consent);tap(screen,R.id.live_start);onView(withId(android.R.id.button1)).perform(click());
    }
    private void receive(ActivityScenario<PrivateLibraryActivity> screen,String kind,int size,boolean tor,boolean delete)throws Exception {
        tap(screen,R.id.live_receive);
        route(screen,tor); // Prepare the route before starting the synthetic sender's finite lifetime.
        final String nonce=peer("send",kind,size,"");final String code=response(nonce,"code").getString("code");
        BoundedActivityAction.onActivity(screen,a->{final var input=(EditText)find(a.findViewById(R.id.library_rows),R.id.live_code);assertNotNull(input);assertFalse(input.isSaveEnabled());input.setText(code);});
        start(screen);
        await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Offer or explicit failure");
        assertFalse("Original inert offer is visible",read(screen,s->s.liveOffer.isEmpty()));
        tap(screen,R.id.live_accept);
        await(()->read(screen,s->!s.liveRunning && !s.busy),180000,"Original receive transport/storage retirement");
        final var expected=kind.startsWith("post")?PrivateLibrarySession.State.POST:kind.startsWith("raw")?PrivateLibrarySession.State.RAW:PrivateLibrarySession.State.OPAQUE;
        assertEquals(read(screen,s->s.notice.toString()),expected,read(screen,s->s.state));
        final var host=response(nonce,"done");assertTrue(host.optString("error"),host.getBoolean("ack"));assertEquals(host.getInt("sockets"),host.getInt("closed"));
        assertEquals(host.getLong("length"),(long)read(screen,s->s.item.length()));
        assertEquals(host.getString("sha256"),crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest())));
        assertFalse(read(screen,s->s.kept));
        if(kind.equals("postmax")) {
            assertEquals(6,(int)read(screen,s->s.description.records().size()));assertNotNull(read(screen,s->s.picture));
            BoundedActivityAction.onActivity(screen,a->{final RecyclerView rows=a.findViewById(R.id.library_rows);rows.scrollToPosition(1);});
            await(()->{final var present=new java.util.concurrent.atomic.AtomicBoolean();BoundedActivityAction.onActivity(screen,a->{final var v=find(a.findViewById(R.id.library_rows),R.id.library_image);present.set(v instanceof android.widget.ImageView && v.isShown());});return present.get();},10000,"First complete received image is displayed");
            BoundedActivityAction.onActivity(screen,a->{final var image=(android.widget.ImageView)find(a.findViewById(R.id.library_rows),R.id.library_image);final var bitmap=session(a).picture.bitmap;
                assertSame(bitmap,((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());assertEquals(1024,bitmap.getWidth());assertEquals(1020,bitmap.getHeight());
                final int expectedColor=android.graphics.Color.argb(255,12,34,56);assertEquals(expectedColor,bitmap.getPixel(0,0));assertEquals(expectedColor,bitmap.getPixel(1023,1019));});
        }
        if(delete){tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);}
    }
    private void route(ActivityScenario<PrivateLibraryActivity> screen,boolean tor)throws Exception {
        if(read(screen,s->s.liveTor)!=tor)tap(screen,R.id.live_tor);
        if(tor) {
            final var controller=crypto.crab.app.purl.tor.TorController.get(context);
            tap(screen,R.id.live_start_tor);
            try {await(()->controller.snapshot().state!=crypto.crab.app.purl.tor.TorController.State.STARTING,110000,"Native Tor startup settled");}
            catch(AssertionError failure) {
                throw new AssertionError("Native Tor startup did not settle; "+torFailureObservation(screen,controller,controller.snapshot()),failure);
            }
            final var snapshot=controller.snapshot();
            final String observation=snapshot.state==crypto.crab.app.purl.tor.TorController.State.READY?""
                    :"; "+torFailureObservation(screen,controller,snapshot);
            assertEquals("Actual native Tor readiness"+observation,crypto.crab.app.purl.tor.TorController.State.READY,snapshot.state);
        }
    }

    /** Fixed local fields only; no new binding, control command, worker or readiness authority. */
    private static String torFailureObservation(ActivityScenario<PrivateLibraryActivity> screen,
            crypto.crab.app.purl.tor.TorController controller,crypto.crab.app.purl.tor.TorController.Snapshot snapshot) {
        final var result=new AtomicReference<String>();
        try {
            BoundedActivityAction.onActivity(screen,a->{
                try {
                    final boolean controlSeen=(boolean)torField(controller,"controlSeen");
                    final var timing=torField(controller,"timing");
                    final long deadline=(long)torField(timing,controlSeen?"startupTimeoutMs":"controlTimeoutMs");
                    final long age=SystemClock.elapsedRealtime()-(long)torField(controller,"attemptStartedAt");
                    final var worker=(Thread)torField(controller,"worker");
                    final var text=new StringBuilder("state=").append(snapshot.state).append(",failure=").append(snapshot.failure)
                            .append(",generation=").append(snapshot.generation).append(",controlSeen=").append(controlSeen)
                            .append(",backendBound=").append(torField(controller,"backendBound"))
                            .append(",workerAlive=").append(worker!=null&&worker.isAlive())
                            .append(",attemptAgeMs=").append(age>=0&&age<=999999999?age:-1)
                            .append(",configuredDeadlineMs=").append(deadline);
                    final var backend=torField(controller,"backend");
                    final boolean nativeBackend=backend.getClass().getName().equals("crypto.crab.app.purl.tor.TorController$NativeBackend");
                    text.append(",nativeBackend=").append(nativeBackend);
                    if(nativeBackend) {
                        final var service=(org.torproject.jni.TorService)torField(backend,"service");
                        text.append(",engineFailed=").append(torField(backend,"engineFailed"))
                                .append(",servicePresent=").append(service!=null)
                                .append(",controlPublished=").append(service!=null&&service.getTorControlConnection()!=null)
                                .append(",socksListenerDiscovered=").append(service!=null&&service.getSocksPort()>0)
                                .append(",ownershipTaken=").append(torField(backend,"ownedConnection")!=null);
                    }
                    result.set(text.toString());
                } catch(ReflectiveOperationException|RuntimeException unavailable) {result.set("observation_unavailable");}
            });
        } catch(Throwable unavailable) {result.set("activity_observation_unavailable");}
        final String observation=result.get()==null?"observation_unavailable":result.get();
        final var status=new android.os.Bundle();status.putString("p053_tor_startup",observation);
        try {InstrumentationRegistry.getInstrumentation().sendStatus(2,status);}
        catch(RuntimeException unavailable) { /* The original readiness assertion remains the failure. */ }
        return observation;
    }
    private static Object torField(Object owner,String name)throws ReflectiveOperationException {
        final var field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private void send(ActivityScenario<PrivateLibraryActivity> screen,boolean tor)throws Exception {
        final long length=read(screen,s->s.item.length());final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
        tap(screen,R.id.live_send);route(screen,tor);start(screen);
        await(()->read(screen,s->!s.liveCode.isEmpty() || !s.liveRunning),60000,"Code or explicit failure");
        final String code=read(screen,s->s.liveCode);assertTrue("Six generated words",code.matches("[1-9][0-9]*(?:-[a-z]+){6}"));
        final var same=read(screen,s->s);screen.recreate();assertSame(same,read(screen,s->s));assertTrue("Rotation retains original private code",code.equals(read(screen,s->s.liveCode)));
        final String nonce=peer("receive","opaque",0,code);
        await(()->read(screen,s->!s.liveRunning && !s.busy),240000,"Original sender transport/storage retirement");
        assertEquals(read(screen,s->s.notice.toString()),PrivateLibrarySession.LiveEnd.ACK,read(screen,s->s.liveEnd));
        assertTrue(read(screen,s->s.liveCode.isEmpty()));final var host=response(nonce,"done");
        assertTrue(host.optString("error"),host.getBoolean("ack"));assertEquals(length,host.getLong("length"));assertEquals(digest,host.getString("sha256"));
        assertEquals(host.getInt("sockets"),host.getInt("closed"));tap(screen,R.id.live_back);
        await(()->read(screen,s->!s.busy && (s.state==PrivateLibrarySession.State.POST || s.state==PrivateLibrarySession.State.RAW)),30000,"Original review retained after ACK");
    }
    private void decisionsAtPollBoundary(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        final var s=read(screen,value->value);
        for(final int decision:new int[]{2,3}) {
            final var polled=new java.util.concurrent.CountDownLatch(1);final var resume=new java.util.concurrent.CountDownLatch(1);
            final var action=new java.util.concurrent.atomic.AtomicInteger();final var failure=new AtomicReference<Throwable>();
            BoundedActivityAction.onActivity(screen,a->{s.liveRunning=true;s.liveOffer="synthetic inert offer";s.liveOfferDecided=false;s.liveCancel=false;s.liveDecision.set(0);});
            final var poll=new Thread(()->{try {assertEquals(4,s.nextLiveAction());polled.countDown();assertTrue(resume.await(5,java.util.concurrent.TimeUnit.SECONDS));action.set(s.nextLiveAction());}catch(Throwable t){failure.set(t);}},"poll-decision-regression");
            poll.start();try {
                assertTrue(polled.await(5,java.util.concurrent.TimeUnit.SECONDS));
                BoundedActivityAction.onActivity(screen,a->s.decideLive(decision));resume.countDown();poll.join(5000);
                assertFalse(poll.isAlive());if(failure.get()!=null)throw new AssertionError(failure.get());assertEquals(decision,action.get());assertEquals(4,s.nextLiveAction());
                // The other ordering: the tap precedes consumption. Duplicate taps cannot replay it.
                BoundedActivityAction.onActivity(screen,a->{s.liveOffer="synthetic inert offer";s.liveOfferDecided=false;s.decideLive(decision);s.decideLive(decision);});
                assertEquals(decision,s.nextLiveAction());assertEquals(4,s.nextLiveAction());
                BoundedActivityAction.onActivity(screen,a->{s.liveOffer="synthetic inert offer";s.liveOfferDecided=false;s.decideLive(decision);s.liveCancel=true;});
                assertEquals(5,s.nextLiveAction());assertEquals(0,s.liveDecision.get());
            }finally {resume.countDown();poll.join(5000);BoundedActivityAction.onActivity(screen,a->{s.liveRunning=false;s.liveCancel=false;s.liveOffer="";s.liveOfferDecided=false;s.liveDecision.set(0);s.liveEnd=PrivateLibrarySession.LiveEnd.NONE;s.openLive(true);s.leaveLive();});}
        }
    }
    private android.os.Bundle ordinaryProvider(String method) {
        return context.getContentResolver().call(ArchiveTransferProvider.uri("import"),method,null,null);
    }
    private void cancelOrdinaryImport(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        ordinaryProvider("reset");
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var filter=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);filter.addCategory(Intent.CATEGORY_OPENABLE);filter.addDataType("*/*");
        final var monitor=instrumentation.addMonitor(filter,new android.app.Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(ArchiveTransferProvider.uri("blocked"))),true);
        try {tap(screen,R.id.library_import);assertEquals(1,monitor.getHits());}
        finally {instrumentation.removeMonitor(monitor);}
        try {
            await(()->ordinaryProvider("status").getInt("opened")==1,10000,"Original ordinary import entered");
            tap(screen,R.id.library_cancel);
        }finally {ordinaryProvider("release");}
        state(screen,PrivateLibrarySession.State.LIBRARY);assertTrue(read(screen,s->s.cancelling()));
        await(()->ordinaryProvider("status").getInt("closed")==1,10000,"Original cancelled provider closed");
    }
    @Test public void directEmptySmallMaximumOpaqueAndRawStayExactAndFresh()throws Exception {
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            decisionsAtPollBoundary(screen);receive(screen,"opaque",0,false,true);receive(screen,"opaque",32769,false,true);receive(screen,"opaque",16*1024*1024,false,true);
            cancelOrdinaryImport(screen);receive(screen,"postmax",0,false,false);send(screen,false);
            tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            cancelOrdinaryImport(screen);receive(screen,"raw",0,false,false);await(()->read(screen,s->s.rawReady),30000,"Fixed Raw snapshot ready");send(screen,false);
            tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }
    }
    @Test public void declineCancelExpiryAndMalformedNeverPublish()throws Exception {
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            final String early=peer("send-cancel","opaque",32769,"");final String earlyCode=response(early,"code").getString("code");
            tap(screen,R.id.live_receive);BoundedActivityAction.onActivity(screen,a->((EditText)find(a.findViewById(R.id.library_rows),R.id.live_code)).setText(earlyCode));route(screen,false);start(screen);tap(screen,R.id.library_cancel);
            assertTrue("Actual Cancel tap fences the original live operation",read(screen,s->s.liveCancel));
            await(()->read(screen,s->!s.liveRunning && !s.busy),60000,"Original early cancellation drains");
            assertEquals(PrivateLibrarySession.State.LIVE,read(screen,s->s.state));assertEquals(PrivateLibrarySession.LiveEnd.CANCELLED,read(screen,s->s.liveEnd));
            assertNull(read(screen,s->s.item));assertFalse(response(early,"done").optBoolean("ack"));tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            for(int decision=0;decision<5;decision++) {
                final String nonce=peer(decision==1?"send-cancel":decision==2 || decision==4?"send-expire":"send",decision==3?"malformed":"opaque",32769,"");final String allocated=response(nonce,"code").getString("code");
                final String code=decision==4?allocated.substring(0,allocated.lastIndexOf('-')+1)+(allocated.endsWith("aardvark")?"absurd":"aardvark"):allocated;
                tap(screen,R.id.live_receive);BoundedActivityAction.onActivity(screen,a->((EditText)find(a.findViewById(R.id.library_rows),R.id.live_code)).setText(code));route(screen,false);start(screen);
                await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Inert original offer or wrong-code refusal");if(decision!=4)assertFalse(read(screen,s->s.liveOffer.isEmpty()));
                if(decision==0)tap(screen,R.id.live_decline);
                if(decision==1)tap(screen,R.id.library_cancel);
                if(decision==3)tap(screen,R.id.live_accept);
                await(()->read(screen,s->!s.liveRunning && !s.busy),120000,"Negative operation retires without preview");
                assertEquals(read(screen,s->s.notice.toString()),PrivateLibrarySession.State.LIVE,read(screen,s->s.state));assertNull(read(screen,s->s.item));
                final var expected=decision==0?PrivateLibrarySession.LiveEnd.DECLINED:decision==1?PrivateLibrarySession.LiveEnd.CANCELLED:decision==2?PrivateLibrarySession.LiveEnd.EXPIRED:decision==3?PrivateLibrarySession.LiveEnd.REFUSED:PrivateLibrarySession.LiveEnd.FAILED;
                assertEquals(expected,read(screen,s->s.liveEnd));assertTrue(read(screen,s->s.liveCode.isEmpty()));
                final var host=response(nonce,"done");if(decision==3)assertTrue(host.getBoolean("ack"));else assertFalse(host.optBoolean("ack"));
                tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            }
        }
    }
    private void nativeNetwork(boolean enabled)throws Exception {
        final var service=new AtomicReference<org.torproject.jni.TorService>();final var bound=new java.util.concurrent.CountDownLatch(1);
        final var connection=new android.content.ServiceConnection(){
            @Override public void onServiceConnected(android.content.ComponentName name,android.os.IBinder binder){service.set(((org.torproject.jni.TorService.LocalBinder)binder).getService());bound.countDown();}
            @Override public void onServiceDisconnected(android.content.ComponentName name){}
        };
        assertTrue(context.bindService(new Intent(context,org.torproject.jni.TorService.class),connection,android.content.Context.BIND_AUTO_CREATE));
        try {
            assertTrue(bound.await(5,java.util.concurrent.TimeUnit.SECONDS));
            final var command=new java.util.concurrent.FutureTask<Void>(()->{service.get().getTorControlConnection().setConf("DisableNetwork",enabled?"0":"1");return null;});
            final var worker=new Thread(command,"purl-live-fixture-control");worker.setDaemon(true);worker.start();
            try{command.get(5,java.util.concurrent.TimeUnit.SECONDS);}finally{if(!command.isDone())command.cancel(true);}
        }finally{context.unbindService(connection);}
    }
    @NativeTorLiveCase
    @Test public void torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt()throws Exception {
        final String selectedSdk=InstrumentationRegistry.getArguments().getString("purlNativeTorLiveExpectedSdk");
        if(selectedSdk!=null) {
            assertTrue("Owned native-Tor live cell is SDK30 or36","30".equals(selectedSdk)||"36".equals(selectedSdk));
            assertEquals(Integer.parseInt(selectedSdk),android.os.Build.VERSION.SDK_INT);
            assertEquals("ranchu",android.os.Build.HARDWARE);assertEquals("x86_64",android.os.Build.SUPPORTED_ABIS[0]);
            assertTrue(android.os.Process.is64Bit());assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
            final var controller=crypto.crab.app.purl.tor.TorController.get(context);
            assertEquals("NativeBackend",torField(controller,"backend").getClass().getSimpleName());
        }
        android.util.Log.i("P053NativeTorLiveCell","sdk="+android.os.Build.VERSION.SDK_INT+",abi="+android.os.Build.SUPPORTED_ABIS[0]
                +",is64Bit="+android.os.Process.is64Bit()+",page="+android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                +",hardware="+android.os.Build.HARDWARE);
        boolean disabled=false;
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            receive(screen,"post",0,true,false);send(screen,true);tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            receive(screen,"opaque",16*1024*1024,true,true);
            final String nonce=peer("send-expire","opaque",32769,"");final String code=response(nonce,"code").getString("code");
            tap(screen,R.id.live_receive);BoundedActivityAction.onActivity(screen,a->((EditText)find(a.findViewById(R.id.library_rows),R.id.live_code)).setText(code));route(screen,true);start(screen);
            await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Original Tor offer");assertFalse(read(screen,s->s.liveOffer.isEmpty()));
            nativeNetwork(false);disabled=true;
            await(()->read(screen,s->!s.liveRunning && !s.busy),60000,"Pre-receipt route loss retires original owner");
            assertEquals(PrivateLibrarySession.LiveEnd.ROUTE_LOST,read(screen,s->s.liveEnd));assertNull(read(screen,s->s.item));
            assertFalse(response(nonce,"done").optBoolean("ack"));tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            nativeNetwork(true);disabled=false;
            // route() invokes the visible explicit Retry; native recovery alone grants no restart.
            receive(screen,"post",0,true,false);final long local=read(screen,s->s.item.id());
            nativeNetwork(false);disabled=true;SystemClock.sleep(6000);
            assertEquals(PrivateLibrarySession.State.POST,read(screen,s->s.state));assertEquals(local,(long)read(screen,s->s.item.id()));
            assertFalse(read(screen,s->s.liveRunning));tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }finally{if(disabled)nativeNetwork(true);}
    }
    @Test public void directSelectedPostUsesActualEntryOfferClosedReceiptAndNativePreview()throws Exception {
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            receive(screen,"post",0,false,false);
            screen.recreate();state(screen,PrivateLibrarySession.State.POST);
            send(screen,false);
            tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }
    }
    @Test public void receiverAbsoluteAndNoProgressRetireOriginalOperationWithoutPublishing()throws Exception {
        final var marker=InstrumentationRegistry.getArguments().getString("purlOwnerLossCheckpoint");
        if(marker!=null)assertTrue(marker.matches("[a-f0-9]{32}"));
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            for(final String mode:marker==null?new String[]{"send-stall","send-slow"}:new String[]{"send-slow"}) {
                final String nonce=peer(mode,"opaque",16*1024*1024,"");final String code=response(nonce,"code").getString("code");
                final long codeRetrieved=SystemClock.elapsedRealtime();
                tap(screen,R.id.live_receive);BoundedActivityAction.onActivity(screen,a->((EditText)find(a.findViewById(R.id.library_rows),R.id.live_code)).setText(code));route(screen,false);
                final boolean held=marker==null && mode.equals("send-slow");
                final var prepEntered=new java.util.concurrent.CountDownLatch(1);final var prepRelease=new java.util.concurrent.CountDownLatch(1);
                if(held) {
                    final var executor=read(screen,value->{try{final var f=PrivateLibrarySession.class.getDeclaredField("worker");f.setAccessible(true);return (java.util.concurrent.ThreadPoolExecutor)f.get(value);}catch(Exception e){throw new AssertionError(e);}});
                    executor.execute(()->{prepEntered.countDown();try{prepRelease.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}});
                    assertTrue(prepEntered.await(5,java.util.concurrent.TimeUnit.SECONDS));
                }
                final long connected=SystemClock.elapsedRealtime();
                try {start(screen);if(held)SystemClock.sleep(10000);}finally{prepRelease.countDown();}
                await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Original deadline test offer");assertFalse(read(screen,s->s.liveOffer.isEmpty()));tap(screen,R.id.live_accept);
                if(marker!=null) {
                    await(()->read(screen,value->value.liveProgress)>0,90000,"Actual original incoming payload before owner loss");
                    final var checkpoint=new File(context.getCacheDir(),"live-owner-loss-"+marker);ownedControls.add(checkpoint);
                    Files.writeString(checkpoint.toPath(),"accepted original live receive\n",StandardCharsets.UTF_8);
                }
                final var mainEntered=new java.util.concurrent.atomic.AtomicBoolean();final var mainExited=new java.util.concurrent.atomic.AtomicBoolean();
                if(held) {
                    final long deadline=read(screen,value->value.liveAbsoluteDeadline);
                    final var handler=new android.os.Handler(android.os.Looper.getMainLooper());
                    final Runnable block=()->{mainEntered.set(true);try{SystemClock.sleep(15000);}finally{mainExited.set(true);}};
                    assertTrue(handler.postDelayed(block,Math.max(0,deadline-SystemClock.elapsedRealtime()-5000)));
                    try {SystemClock.sleep(Math.max(0,deadline-SystemClock.elapsedRealtime()+17000));}
                    finally {handler.removeCallbacks(block);}
                    assertTrue("Main UI Looper actually spanned original expiry",mainEntered.get() && mainExited.get());
                }
                await(()->read(screen,s->!s.liveRunning && !s.busy),340000,"Original transport deadline and retirement");
                final long elapsed=SystemClock.elapsedRealtime()-connected;
                assertEquals(read(screen,s->s.notice.toString()),PrivateLibrarySession.State.LIVE,read(screen,s->s.state));assertNull(read(screen,s->s.item));assertTrue(read(screen,s->s.liveCode.isEmpty()));
                final var host=response(nonce,"done");assertFalse(host.optString("error"),host.optBoolean("ack"));assertEquals(host.getInt("sockets"),host.getInt("closed"));
                if(mode.equals("send-slow")) {
                    assertTrue("Actual positive payload writes continued",host.getInt("payload_writes")>=10);
                    assertTrue("Actual received payload progress",read(screen,s->s.liveProgress)>0);
                    assertTrue("Original five-minute receiver deadline",elapsed>=295000 && elapsed<330000);
                    assertEquals(PrivateLibrarySession.LiveEnd.EXPIRED,read(screen,s->s.liveEnd));
                    if(held) {
                        final long afterCode=host.getLong("peer_close_after_code_ms"),connectAfterCode=connected-codeRetrieved;
                        assertFalse("No ACK/data consumed by partial-transfer EOF observer",host.getBoolean("unexpected_peer_bytes"));
                        assertTrue("Actual peer EOF/close at original deadline independently of main/polling: "+afterCode+" / "+connectAfterCode,
                            afterCode>=connectAfterCode+295000 && afterCode<=connectAfterCode+303000);
                        final var observed=new android.os.Bundle();observed.putLong("receiver_elapsed_ms",elapsed);observed.putLong("connect_after_code_ms",connectAfterCode);observed.putLong("peer_close_after_code_ms",afterCode);
                        InstrumentationRegistry.getInstrumentation().sendStatus(2,observed);
                    }
                } else {
                    assertTrue("Native no-progress expiry before absolute deadline",elapsed>=55000 && elapsed<100000);
                    assertEquals(PrivateLibrarySession.LiveEnd.FAILED,read(screen,s->s.liveEnd));
                }
                tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            }
        }
    }
    private android.os.Bundle exportProvider(String method){return context.getContentResolver().call(LiveExportProvider.tree(),method,null,null);}
    private void save(ActivityScenario<PrivateLibraryActivity> screen,boolean selected)throws Exception {
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var monitor=instrumentation.addMonitor(new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT_TREE),
            new android.app.Instrumentation.ActivityResult(selected?Activity.RESULT_OK:Activity.RESULT_CANCELED,selected?new Intent().setData(LiveExportProvider.tree()):null),true);
        try{tap(screen,R.id.live_save);onView(withId(android.R.id.button1)).perform(click());assertEquals(1,monitor.getHits());}
        finally{instrumentation.removeMonitor(monitor);}
    }
    @Test public void opaqueExportRequiresWarningCreatesNewExactCopyAndPreservesCancelledOrFailedDecision()throws Exception {
        // Grant from the provider's own test-APK UID, as the picker would. Shell does not own this URI.
        ordinaryProvider("grant-live-export");exportProvider("reset");
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            receive(screen,"opaque",32769,false,false);final long original=read(screen,s->s.item.id());
            final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
            save(screen,false);state(screen,PrivateLibrarySession.State.OPAQUE);assertEquals(0,exportProvider("status").getInt("created"));assertFalse(read(screen,s->s.opaqueSaved));
            exportProvider("fail");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);
            assertFalse(read(screen,s->s.opaqueSaved));assertEquals(original,(long)read(screen,s->s.item.id()));
            exportProvider("reset");exportProvider("block");save(screen,true);
            await(()->exportProvider("status").getInt("opened")==1,10000,"Actual provider open entered");
            tap(screen,R.id.library_cancel);assertFalse(read(screen,s->s.opaqueSaved));exportProvider("release");state(screen,PrivateLibrarySession.State.OPAQUE);
            assertEquals(original,(long)read(screen,s->s.item.id()));assertFalse(read(screen,s->s.opaqueSaved));
            await(()->exportProvider("status").getInt("closed")==1,10000,"Cancelled destination actually closed");
            exportProvider("reset");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);assertTrue(read(screen,s->s.opaqueSaved));
            await(()->exportProvider("status").getInt("closed")==1,10000,"Original export destination closed");
            final var result=exportProvider("status");assertEquals(1,result.getInt("created"));assertEquals(32769,result.getLong("length"));assertEquals(digest,result.getString("sha256"));
            assertEquals(original,(long)read(screen,s->s.item.id()));assertFalse(read(screen,s->s.kept));tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }finally{try{exportProvider("release");exportProvider("reset");}finally{ordinaryProvider("revoke-live-export");}}
    }
    @After public void cleanup()throws Exception {
        try{await(()->{final var f=PrivateLibrarySession.class.getDeclaredField("active");f.setAccessible(true);return f.get(null)==null;},30000,"Original library owner retired");}
        finally{for(final var file:ownedControls)if(file.exists())assertTrue("Owned ephemeral peer control removed",file.delete());}
    }
}
