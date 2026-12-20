package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveLimitSettings;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.DisplayBreaks;
import crypto.crab.app.purl.utils.SharingServerConfig;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ViewTapReadiness;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.i2p.I2pVisitDestination;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveAdmissionException;
import crypto.crab.app.purl.model.RawStorageProbe.*;
import static crypto.crab.app.purl.model.RawStorageProbe.balance;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.ViewerDestination;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static org.hamcrest.Matchers.sameInstance;
import static crypto.crab.app.purl.ui.web.PrivateLibrarySession.State.*;

/** Disposable guests only for large profiles. Seed and cold must be separate
 * processes with a force-stop and a lower intake build between them. */
@RunWith(AndroidJUnit4.class)
public final class RawLargeDeviceTest {
    private static final int MIB=1024*1024;
    private static final String TAG="ArchiveS3";
    private final android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
    private ActivityScenario<PrivateLibraryActivity> screen;
    private static Object field(Object owner,String name){
        try{
            var f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private <T> T read(Function<PrivateLibrarySession,T> fn){
        var value=new AtomicReference<T>();
        BoundedActivityAction.onActivity(screen,a->value.set(fn.apply((PrivateLibrarySession)field(a,"session"))));
        return value.get();
    }
    private void run(Consumer<PrivateLibrarySession> fn){read(s->{fn.accept(s);return true;});}
    private RawPageRenderer renderer(){
        var value=new AtomicReference<RawPageRenderer>();
        BoundedActivityAction.onActivity(screen,a->value.set((RawPageRenderer)field(a,"rawRenderer")));
        return value.get();
    }
    private void await(PrivateLibrarySession.State target){
        long start=SystemClock.uptimeMillis();
        while(SystemClock.uptimeMillis()-start<180000){
            String result=read(s->{
                if(s.busy || s.state==OPENING || target==UNAVAILABLE && s.state==RAW)return null;
                if(s.state!=target)return s.state+" / "+s.notice;
                if(target==RAW && !s.rawReady)return null;
                return "ok";
            });
            if(result!=null){
                assertEquals("Expected "+target,"ok",result);
                android.util.Log.i(TAG,target+" ms="+(SystemClock.uptimeMillis()-start));return;
            }
            SystemClock.sleep(100);
        }
        fail("Timeout "+target+" got "+read(s->s.state+" / "+s.notice));
    }
    private static byte[] digest(int mib)throws IOException{
        return digest(mib,false,false);
    }
    private static byte[] digest(int mib,boolean legacy)throws IOException{
        return digest(mib,legacy,false);
    }
    private static byte[] digest(int mib,boolean legacy,boolean twoLinks)throws IOException{
        var hash=ArchiveWalk.sha256();
        RawLargeFixture.write(new java.security.DigestOutputStream(new java.io.OutputStream(){
            @Override public void write(int b){}
            @Override public void write(byte[] b,int at,int n){}
        },hash),mib,legacy,twoLinks);
        return hash.digest();
    }
    private void acquire(int mib)throws Exception{
        run(s->s.importSaved(ArchiveTransferProvider.uri("s3-"+mib)));await(CHOICE);
        var original=read(s->s.original);
        assertEquals((long)mib*MIB,original.length());assertArrayEquals(digest(mib),original.digest());
    }
    private void display(int mib)throws Exception{
        display(mib,false,false);
    }
    private void display(int mib,boolean legacy)throws Exception{
        display(mib,legacy,false);
    }
    private void display(int mib,boolean legacy,boolean twoLinks)throws Exception{
        await(RAW);
        var page=read(s->s.raw);
        assertArrayEquals(digest(mib,legacy,twoLinks),page.document.sourceDigest());
        assertEquals(ViewerDestination.Kind.ORDINARY,page.document.sourceKind);
        var renderer=renderer();assertNotNull(renderer);
        var image=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        try{
            for(int i=0;i<100;i++){
                boolean pixel=read(s->{
                    var view=renderer.view;
                    assertFalse(view.getSettings().getJavaScriptEnabled());
                    assertTrue(view.getSettings().getBlockNetworkLoads());
                    assertFalse(view.getSettings().getAllowContentAccess());
                    assertFalse(view.getSettings().getAllowFileAccess());
                    image.eraseColor(0);view.draw(new Canvas(image));
                    return ("S3-"+mib).equals(view.getTitle()) && image.getPixel(12,12)==0xffff00ff;
                });
                if(pixel){android.util.Log.i(TAG,"pixel=magenta title=S3-"+mib+" bytes="+page.document.index.bytes);return;}
                SystemClock.sleep(100);
            }
            fail("No intercepted image, title="+read(s->renderer.view.getTitle())+" pixel="+Integer.toHexString(image.getPixel(12,12)));
        }finally{image.recycle();}
    }
    private void tracedDisplay(int mib)throws Exception{
        try(var gate=new Gate(client(),Point.TRACE)){
            run(PrivateLibrarySession::previewRaw);display(mib);
            int bytes=RawLargeFixture.png().length;assertTrue(bytes>3*32768);
            for(int i=0;i<(bytes+32767)/32768;i++)assertTrue("missing frame "+i,gate.frames.contains(i));
            assertTrue(gate.indexBlocks>=3);
            android.util.Log.i(TAG,"2048x2048 PNG bytes="+bytes+" WebView frames="+gate.frames+" index blocks="+gate.indexBlocks);
        }
    }
    private void keep(){
        var id=read(s->s.item.id());
        run(PrivateLibrarySession::keep);await(RAW);
        assertTrue(read(s->s.kept && s.item.id()==id.longValue() && s.items.stream().anyMatch(i->i.id()==id)));
    }
    private void child(int mib)throws Exception{
        var monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
        try{
            var original=read(s->s.raw);
            PrivateLibraryDeviceTest.rawI2pConfirmation(screen,RawLargeFixture.LINK,true);
            var child=(I2pVisitActivity)inst.waitForMonitorWithTimeout(monitor,15000);
            assertNotNull(child);
            inst.runOnMainSync(()->{
                assertFalse(original.hasRenderer());assertNull(field(child,"preparation"));child.finish();
            });
            for(int i=0;i<300 && !child.isDestroyed();i++)SystemClock.sleep(50);
            assertTrue(child.isDestroyed());
            for(int i=0;i<300 && !read(s->!s.rawDisplayRequested);i++)SystemClock.sleep(50);
            assertNull(renderer());assertSame(original,read(s->s.raw));
            PrivateLibraryDeviceTest.tap(screen,0,R.id.library_display_raw);
            display(mib);assertSame(original,read(s->s.raw));
            android.util.Log.i(TAG,"explicit I2P entry, no Start, local return "+mib);
        }finally{inst.removeMonitor(monitor);}
    }
    private void exercise(int mib)throws Exception{
        var page=read(s->s.raw);
        long token=(long)field(renderer(),"generation");
        assertNull(page.open(token,"POST","cid:pixel"));
        assertNull(page.open(token,"GET","content://forbidden.test/image"));
        assertNull(page.open(token,"GET","https://["));
        assertNull(page.open(token,"GET","https://other.invalid/test.svg"));
        for(String url:new String[]{"cid:pixel","cid:pad",page.base.replace("/page","/test.svg")}){
            try(var stream=page.open(token,"GET",url)){
                assertNotNull(stream);
                if(url.equals("cid:pad"))assertEquals('x',stream.read());
                else {
                    byte[] expected=RawLargeFixture.svg().getBytes(java.nio.charset.StandardCharsets.US_ASCII);
                    byte[] actual=new byte[expected.length];new java.io.DataInputStream(stream).readFully(actual);
                    assertArrayEquals(expected,actual);assertEquals(-1,stream.read());
                }
            }
        }
        var owner=(ThreadPoolExecutor)field(page,"owner");
        var gate=new CountDownLatch(1);
        var waiting=new CountDownLatch(1);
        var threads=Executors.newFixedThreadPool(32);
        var calls=new ArrayList<Future<Boolean>>();
        var source=RawSavedPage.class.getDeclaredField("frames");source.setAccessible(true);
        var original=(RawSavedPage.Frames)source.get(page);
        source.set(page,(RawSavedPage.Frames)number->{
            var block=original.read(number);
            waiting.countDown();
            try{if(!gate.await(45,TimeUnit.SECONDS))throw new IOException("Synthetic gate deadline");}
            catch(InterruptedException e){throw new IOException(e);}
            return block;
        });
        try{
            for(int i=0;i<32;i++){
                var stream=page.open(token,"GET","cid:pixel");
                calls.add(threads.submit(()->{try(stream){stream.read();return false;}catch(IOException expected){return true;}}));
            }
            assertThrows(RawSavedPage.Limit.class,()->page.open(token,"GET","cid:pixel"));
            assertTrue(waiting.await(5,TimeUnit.SECONDS));
            for(int i=0;i<200 && owner.getQueue().size()<31;i++)SystemClock.sleep(20);
            assertEquals(31,owner.getQueue().size());
            screen.recreate();
            for(var call:calls)assertTrue(call.get(5,TimeUnit.SECONDS));
            assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
            assertSame(page,read(s->s.raw));assertNotNull(read(s->field(s,"rawMemory")));
            android.util.Log.i(TAG,"one active and 31 queued readers fenced, 33rd refused, recreated "+mib);
        }finally{source.set(page,original);gate.countDown();threads.shutdownNow();}
        display(mib);
    }
    private void rotate(int mib,int requested,int orientation)throws Exception{
        var original=renderer();
        BoundedActivityAction.onActivity(screen,a->a.setRequestedOrientation(requested));
        var rotated=new java.util.concurrent.atomic.AtomicBoolean();
        for(int i=0;i<200 && !rotated.get();i++){
            SystemClock.sleep(100);
            if(screen.getState()!=androidx.lifecycle.Lifecycle.State.RESUMED)continue;
            BoundedActivityAction.onActivity(screen,a->rotated.set(a.hasWindowFocus()
                    && a.getResources().getConfiguration().orientation==orientation
                    && field(a,"rawRenderer")!=original));
        }
        assertTrue(rotated.get());
        display(mib);
        android.util.Log.i(TAG,"rotated "+mib+" orientation="+orientation);
    }
    private void profile(int mib) throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("purlRawLarge")));
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(mib);
    }
    @org.junit.After public void retired()throws Exception{
        if(screen==null)return;
        var active=PrivateLibrarySession.class.getDeclaredField("active");active.setAccessible(true);
        for(int i=0;i<600;i++){
            synchronized(PrivateLibrarySession.class){if(active.get(null)==null)return;}
            SystemClock.sleep(50);
        }
        fail("Library owner retirement missing");
    }
    @Test public void ordinary16()throws Exception{
        assertEquals(64*MIB,ArchiveLimits.current().inputBytes);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            acquire(16);run(PrivateLibrarySession::backToLibrary);await(LIBRARY);
            acquire(1);run(PrivateLibrarySession::previewRaw);display(1);
            run(PrivateLibrarySession::delete);await(LIBRARY);
        }
    }
    private OwnedLibraryClient client(){return read(s->(OwnedLibraryClient)field(s,"client"));}
    private static void clean(int files)throws IOException{
        var state=balance();
        assertEquals(files,state.files());assertEquals(0,state.temporary());
        assertEquals(0,state.derivedReaders());assertEquals(0,state.renderers());
        android.util.Log.i(TAG,"settled "+state);
    }
    private void heldChild(OwnedLibraryClient.Item item,boolean cancel)throws Exception{
        var monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
        try(var gate=new Gate(client(),Point.FRAME)){
            run(s->s.open(item));gate.await();
            var page=read(s->s.raw);assertNotNull(page);
            var view=renderer();long token=(long)field(view,"generation");
            var during=balance();
            assertEquals(1,during.temporary());assertEquals(1,during.derivedReaders());assertEquals(1,during.renderers());
            PrivateLibraryDeviceTest.rawI2pConfirmation(screen,RawLargeFixture.LINK,true);
            assertNull(renderer());assertFalse(page.hasRenderer());
            assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
            assertNull(monitor.waitForActivityWithTimeout(300));assertEquals(0,monitor.getHits());
            gate.assertBlocked();assertEquals(during,balance());
            if(cancel){
                screen.moveToState(androidx.lifecycle.Lifecycle.State.STARTED);
                screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
                screen.recreate();
            }
            gate.release();gate.assertDrained();
            if(cancel){
                assertNull(monitor.waitForActivityWithTimeout(500));assertEquals(0,monitor.getHits());
            }else{
                var child=(I2pVisitActivity)inst.waitForMonitorWithTimeout(monitor,15000);
                assertNotNull(child);
                try{assertNull(field(child,"preparation"));assertEquals(0,balance().derivedReaders());}
                finally{inst.runOnMainSync(child::finish);}
                for(int i=0;i<300 && !child.isDestroyed();i++)SystemClock.sleep(50);
                assertTrue(child.isDestroyed());
            }
            var drained=balance();assertEquals(0,drained.derivedReaders());assertEquals(1,drained.temporary());
            assertEquals(during.actors()-1,drained.actors());assertEquals(during.pending(),drained.pending());
            assertSame(page,read(s->s.raw));assertNull(renderer());
            PrivateLibraryDeviceTest.tap(screen,0,R.id.library_display_raw);display(1);
            assertSame(page,read(s->s.raw));assertEquals(during,balance());
            assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
            android.util.Log.i(TAG,"WebView held before FRAME, actual close then "+(cancel?"cancelled confirmation":"child")+" and explicit local recovery");
        }finally{inst.removeMonitor(monitor);}
    }
    @Test @IsolatedTorProbe public void seedLegacy16()throws Exception{
        profile(16);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);assertTrue(read(s->s.items.isEmpty()));
            for(boolean legacy:new boolean[]{true,false}){
                if(legacy){run(s->s.importSaved(ArchiveTransferProvider.uri("s3-legacy")));await(CHOICE);}
                else acquire(1);
                run(PrivateLibrarySession::previewRaw);display(1,legacy);keep();
                android.util.Log.i(TAG,"v12 kept legacy="+legacy+" id="+read(s->s.item.id()));
                run(PrivateLibrarySession::backToLibrary);await(LIBRARY);
            }
            clean(2);assertEquals(12,balance().version());
        }
    }
    @Test @IsolatedTorProbe public void upgrade128()throws Exception{
        profile(128);
        verifyUpgrade();
    }
    private void verifyUpgrade()throws Exception{
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);var items=read(s->s.items);
            assertEquals(2,items.size());assertEquals(13,balance().version());assertEquals(2,balance().legacy());
            var before=balance();
            run(s->s.importSaved(ArchiveTransferProvider.uri("s3-legacy")));await(LIBRARY);
            assertEquals(PrivateLibrarySession.Notice.SOURCE,read(s->s.notice));
            assertEquals(before,balance());
            int migrated=0;
            for(var item:items){
                boolean legacy=java.security.MessageDigest.isEqual(item.digest(),digest(1,true));
                if(legacy)migrated++;
                assertEquals(ViewerDestination.Kind.ORDINARY,read(s->LibrarySourceProjection.source(s.sourceRows,item)));
                run(s->s.open(item));display(1,legacy);
                android.util.Log.i(TAG,"v13 reopened legacy="+legacy+" id="+item.id());
                run(PrivateLibrarySession::delete);await(LIBRARY);
            }
            assertEquals(1,migrated);assertTrue(read(s->s.items.isEmpty()));clean(0);
        }
    }
    @Test @IsolatedTorProbe public void interrupted128() throws Exception { interruptedExact(128); }
    @Test @IsolatedTorProbe public void a13Interrupted64() throws Exception { interruptedExact(64); }
    private void interruptedExact(int mib) throws Exception {
        profile(mib);
        // Intentionally leave the original binding, file and derived reader
        // live for the host's force-stop. No WebView or renderer lease exists.
        var client=new OwnedLibraryClient(inst.getTargetContext());
        assertTrue(client.list().isEmpty());client.reserveMemory(8L*MIB);
        var bytes=new java.io.ByteArrayOutputStream();RawLargeFixture.write(bytes,1);
        var item=client.store(OwnedLibraryClient.Kind.RAW_PAGE,bytes.toByteArray());
        var decision=client.review(item,1);
        client.openRaw(decision,()->false);assertEquals(32768,client.resourceFrame(decision,0).length);
        var held=balance();assertEquals(1,held.derivedReaders());assertEquals(2,held.files());assertEquals(0,held.renderers());
        android.util.Log.i(TAG,"abandoned before force-stop "+held);
    }
    @Test @IsolatedTorProbe public void recovered128() throws Exception { recoveredExact(128); }
    @Test @IsolatedTorProbe public void a13Recovered64() throws Exception { recoveredExact(64); }
    private void recoveredExact(int mib) throws Exception {
        profile(mib);
        try(var client=new OwnedLibraryClient(inst.getTargetContext())){
            assertTrue(client.list().isEmpty());assertFalse(client.refresh().recoveryBlocked());
            clean(0);assertEquals(1,balance().actors());
            assertEquals(client.status().pending(),balance().pending());
            assertEquals(0,client.status().tombstones());
        }
    }
    @Test @IsolatedTorProbe public void faults128() throws Exception { faultsExact(128); }
    @Test @IsolatedTorProbe public void a13Faults64() throws Exception { faultsExact(64); }
    private void faultsExact(int mib) throws Exception {
        profile(mib);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);assertTrue(read(s->s.items.isEmpty()));
            acquire(1);run(PrivateLibrarySession::previewRaw);display(1);
            keep();var item=read(s->s.item);
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);clean(1);
            var baseline=balance();
            for(var point:new Point[]{Point.CATEGORY,Point.OPEN,Point.INDEX}){
                try(var gate=new Gate(client(),point)){
                    if(point==Point.CATEGORY)run(s->{s.sourceRows=java.util.Map.of();s.reload();});
                    else run(s->s.open(item));
                    gate.await();
                    run(PrivateLibrarySession::cancel);gate.cancellation();gate.release();
                    await(LIBRARY);assertEquals(PrivateLibrarySession.Notice.CANCELLED,read(s->s.notice));
                    assertNull(renderer());assertEquals(baseline,balance());
                    android.util.Log.i(TAG,"cancelled delayed Binder "+point+" "+baseline);
                }
                run(PrivateLibrarySession::reload);await(LIBRARY);
                assertEquals(ViewerDestination.Kind.ORDINARY,read(s->LibrarySourceProjection.source(s.sourceRows,item)));
            }
            for(boolean cancel:new boolean[]{true,false}){
                heldChild(item,cancel);
                run(PrivateLibrarySession::backToLibrary);await(LIBRARY);assertEquals(baseline,balance());
            }
            try(var gate=new Gate(client(),Point.FRAME)){
                run(s->s.open(item));gate.await();var held=balance();
                run(PrivateLibrarySession::delete);assertNull(renderer());assertEquals(held,balance());
                gate.release();await(LIBRARY);clean(0);
                assertEquals(baseline.pending(),balance().pending());assertEquals(baseline.actors(),balance().actors());
            }
        }
    }
    private <T> T readActivity(Function<PrivateLibraryActivity,T> fn){
        var value=new AtomicReference<T>();
        BoundedActivityAction.onActivity(screen,a->value.set(fn.apply(a)));
        return value.get();
    }
    private <T> T awaitResult(Function<PrivateLibraryActivity,T> probe,String label){
        long deadline=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<deadline){
            T result=readActivity(probe);
            if(result!=null)return result;
            SystemClock.sleep(20);
        }
        String state=readActivity(a->{
            var s=(PrivateLibrarySession)field(a,"session");
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var d=links==null?null:(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            return "focus="+a.hasWindowFocus()+" resumed="+field(a,"resumed")+" childPaused="+field(a,"childPaused")
                    +" state="+(s==null?"null":s.state)+" busy="+(s!=null && s.busy)
                    +" child="+(field(a,"child")!=null)+" dialog="+(d==null?"null":"showing="+d.isShowing());
        });
        fail("Timeout: "+label+" ("+state+")");
        return null;
    }
    private static View rawConsentScope(androidx.appcompat.app.AlertDialog dialog){
        View inline=dialog.findViewById(R.id.library_raw_links_list);
        return inline==null?dialog.getWindow().getDecorView():inline;
    }
    private static View findView(View root,int id){
        if(root==null)return null;
        if(root.getId()==id)return root;
        if(root instanceof ViewGroup group){
            for(int i=0;i<group.getChildCount();i++){
                View found=findView(group.getChildAt(i),id);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private static String consentMessage(View scope){
        var matches=new ArrayList<ViewerUrlTextView>();
        collectConsentMessages(scope,matches);
        return matches.size()==1?matches.get(0).getText().toString():null;
    }
    private static void collectConsentMessages(View view,ArrayList<ViewerUrlTextView> matches){
        if(!view.isShown())return;
        if(view instanceof ViewerUrlTextView text && text.getId()==android.R.id.message)matches.add(text);
        if(view instanceof ViewGroup group){
            for(int i=0;i<group.getChildCount();i++)collectConsentMessages(group.getChildAt(i),matches);
        }
    }
    private static void tapView(View target,String command){
        var events=new java.util.concurrent.atomic.AtomicInteger();
        var location=new AtomicReference<String>();
        onView(sameInstance(target)).inRoot(withDecorView(sameInstance(target.getRootView()))).perform(
                new androidx.test.espresso.ViewAction(){
                    @Override public org.hamcrest.Matcher<View> getConstraints(){return isDisplayed();}
                    @Override public String getDescription(){return "Observe touch delivery to Raw "+command;}
                    @Override public void perform(androidx.test.espresso.UiController ui,View view){
                        int[] xy=new int[2];
                        view.getLocationOnScreen(xy);
                        location.set(xy[0]+","+xy[1]+" "+view.getWidth()+"x"+view.getHeight());
                        view.setOnTouchListener((v,event)->{
                            if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)events.getAndUpdate(x->x|1);
                            if(event.getActionMasked()==android.view.MotionEvent.ACTION_UP){
                                events.getAndUpdate(x->x|2);
                                v.setOnTouchListener(null);
                            }
                            return false;
                        });
                    }
                },click());
        assertEquals("Raw "+command+" must receive DOWN and UP at "+location.get(),3,events.get());
    }
    private void tapActivityControl(int id,String label){
        awaitResult(a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var linksDialog=links==null?null:(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            var confirmDialog=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
            return a.hasWindowFocus() && linksDialog==null && confirmDialog==null?Boolean.TRUE:null;
        },"Activity window settled before "+label);
        View target=ViewTapReadiness.await(screen,a->{
            View scope=id==R.id.library_back?a.findViewById(R.id.library_main):LibraryControlViews.scope(a,id);
            View button=findView(scope,id);
            if(button==null){
                if(id!=R.id.library_back && (!LibraryControlViews.pinned(id) || LibraryControlViews.inline(a,id))){
                    androidx.recyclerview.widget.RecyclerView rows=a.findViewById(R.id.library_rows);
                    if(rows!=null && rows.getAdapter()!=null && rows.getAdapter().getItemCount()>0)
                        rows.scrollToPosition(LibraryControlViews.inline(a,id)?rows.getAdapter().getItemCount()-1:0);
                }
                return null;
            }
            if(!button.isAttachedToWindow() || !button.isShown() || button.getWidth()<=0 || button.getHeight()<=0)
                return null;
            var visible=new android.graphics.Rect();
            if(!button.getGlobalVisibleRect(visible)
                    || visible.width()<button.getWidth() || visible.height()<button.getHeight()){
                button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true);
                return null;
            }
            return button;
        },label);
        tapView(target,label);
    }
    private void rawLinkAction(int linkIndex,String target,boolean positive)throws Exception{
        tapActivityControl(R.id.archive_links,"Raw Links");
        var listDialog=awaitResult(a->{
            assertNull("Reopening Raw Links must immediately invalidate any pending child",field(a,"child"));
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var dialog=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            if(dialog==null || !dialog.isShowing())return null;
            android.widget.ListView rows=dialog.findViewById(R.id.library_raw_links_list);
            if(rows==null)return null;
            assertEquals(2,rows.getCount()-rows.getHeaderViewsCount()-rows.getFooterViewsCount());
            return dialog;
        },"Raw Links dialog open");
        View row=ViewTapReadiness.await(screen,a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            if(field(links,"dialog")!=listDialog)return null;
            android.widget.ListView rows=listDialog.findViewById(R.id.library_raw_links_list);
            if(rows==null)return null;
            int pos=rows.getHeaderViewsCount()+linkIndex;
            int childIdx=pos-rows.getFirstVisiblePosition();
            if(childIdx<0 || childIdx>=rows.getChildCount()){
                rows.setSelection(pos);
                return null;
            }
            View card=rows.getChildAt(childIdx);
            View item=card==null?null:card.findViewById(android.R.id.text1);
            if(item==null || item.getHeight()<=0)return null;
            var visible=new android.graphics.Rect();
            if(!item.getGlobalVisibleRect(visible) || visible.height()<item.getHeight()){
                if(rows.canScrollVertically(1))rows.scrollListBy(Math.max(1,rows.getHeight()/4));
                else rows.setSelection(pos);
                return null;
            }
            return item;
        },"Raw Links row "+linkIndex);
        tapView(row,"link "+linkIndex);
        var consentDialog=awaitResult(a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var dialog=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            if(dialog==null || !dialog.isShowing())return null;
            View scope=rawConsentScope(dialog);
            String actual=consentMessage(scope);
            if(actual==null){
                if(scope instanceof android.widget.ListView rows && rows.canScrollVertically(1))
                    rows.scrollListBy(Math.max(1,rows.getHeight()/4));
                return null;
            }
            String expected=a.getString(R.string.archive_i2p_confirmation,target,
                    a.getString(R.string.i2p_visit_start),a.getString(R.string.load_page));
            assertEquals(expected,actual);
            return dialog;
        },"Raw Links consent "+target);
        int command=positive?android.R.id.button1:android.R.id.button2;
        boolean inline=readActivity(a->rawConsentScope(consentDialog) instanceof android.widget.ListView);
        View action=ViewTapReadiness.await(screen,a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            if(field(links,"dialog")!=consentDialog)return null;
            View scope=rawConsentScope(consentDialog);
            View button=scope.findViewById(command);
            if(scope instanceof android.widget.ListView rows){
                var visible=new android.graphics.Rect();
                if(button==null || !button.getGlobalVisibleRect(visible) || visible.height()<button.getHeight()){
                    if(rows.canScrollVertically(1))rows.scrollListBy(Math.max(1,rows.getHeight()/4));
                    return null;
                }
            }
            return button;
        },positive?"Raw I2P confirm "+target:"Raw I2P cancel "+target);
        tapView(action,positive?"Confirm":"Cancel");
        if(!positive && inline){
            View close=ViewTapReadiness.await(screen,a->{
                var links=(ArchiveLinksController)field(a,"rawLinks");
                if(field(links,"dialog")!=consentDialog || (int)field(links,"expandedLink")!=-1
                        || rawConsentScope(consentDialog).findViewById(android.R.id.button2)!=null)return null;
                return consentDialog.findViewById(R.id.library_raw_links_close);
            },"Close after inline I2P cancel");
            tapView(close,"Close");
        }
        awaitResult(a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            return a.hasWindowFocus() && field(links,"dialog")==null?Boolean.TRUE:null;
        },"Raw Links dialog dismissed");
    }
    private void reconfirmViaRealControls(int linkIndex,String target,boolean settleFocus){
        BoundedActivityAction.onActivity(screen,a->{
            View linksButton=findView(a.findViewById(R.id.library_rows),R.id.archive_links);
            if(linksButton==null){
                androidx.recyclerview.widget.RecyclerView list=a.findViewById(R.id.library_rows);
                list.scrollToPosition(0);
                linksButton=findView(list,R.id.archive_links);
            }
            assertNotNull(linksButton);
            assertTrue(linksButton.isEnabled());
            assertTrue(linksButton.performClick());
        });
        awaitResult(a->{
            assertNull("Reopening Raw Links must invalidate prior child",field(a,"child"));
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var dialog=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            if(dialog==null || !dialog.isShowing())return null;
            android.widget.ListView rows=dialog.findViewById(R.id.library_raw_links_list);
            if(rows==null)return null;
            int pos=rows.getHeaderViewsCount()+linkIndex;
            int childIdx=pos-rows.getFirstVisiblePosition();
            if(childIdx<0 || childIdx>=rows.getChildCount()){
                rows.setSelection(pos);
                return null;
            }
            View card=rows.getChildAt(childIdx);
            View item=card==null?null:card.findViewById(android.R.id.text1);
            if(item==null || !item.isAttachedToWindow())return null;
            assertTrue(item.performClick());
            return Boolean.TRUE;
        },"Raw Links cycle row click");
        awaitResult(a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            var dialog=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            if(dialog==null || !dialog.isShowing())return null;
            View scope=rawConsentScope(dialog);
            View confirm=scope.findViewById(android.R.id.button1);
            if(confirm==null || !confirm.isAttachedToWindow()){
                if(scope instanceof android.widget.ListView rows){
                    if(rows.canScrollVertically(1))rows.scrollListBy(Math.max(1,rows.getHeight()/3));
                    else rows.setSelection(rows.getHeaderViewsCount()+linkIndex);
                }
                return null;
            }
            String actual=consentMessage(scope);
            if(actual==null)return null;
            String expected=a.getString(R.string.archive_i2p_confirmation,target,
                    a.getString(R.string.i2p_visit_start),a.getString(R.string.load_page));
            assertEquals(expected,actual);
            assertTrue(confirm.performClick());
            return Boolean.TRUE;
        },"Raw Links cycle confirm click");
        awaitResult(a->{
            var links=(ArchiveLinksController)field(a,"rawLinks");
            return field(links,"dialog")==null && (!settleFocus || a.hasWindowFocus())?Boolean.TRUE:null;
        },"Raw Links cycle dialog closed");
    }
    private Object activeDrainObserver(){
        return read(s->{
            var drain=field(s,"rawDrain");
            return drain==null?null:field(drain,"observer");
        });
    }
    private void repeatPauseAndReconfirm(ThreadPoolExecutor sessionWorker,int cycles)throws Exception{
        rawLinkAction(0,RawLargeFixture.LINK,true);
        assertEquals(1,sessionWorker.getQueue().size());
        assertNotNull(activeDrainObserver());
        for(int i=1;i<cycles;i++){
            screen.moveToState(androidx.lifecycle.Lifecycle.State.STARTED);
            assertNull(readActivity(a->field(a,"child")));
            assertNull("Pause must detach cancelled drain observer",activeDrainObserver());
            assertEquals(1,sessionWorker.getQueue().size());
            screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            int idx=i%2;
            String target=idx==0?RawLargeFixture.LINK:RawLargeFixture.SECOND_LINK;
            if(i==cycles-1){
                rawLinkAction(idx,target,true);
            }else{
                reconfirmViaRealControls(idx,target,i==cycles-2);
            }
            assertEquals(target,readActivity(a->{
                var c=field(a,"child");
                return c==null?null:field(c,"destination");
            }));
            assertEquals(1,sessionWorker.getQueue().size());
            assertTrue(sessionWorker.getQueue().remainingCapacity()>=1);
        }
    }
    @Test @IsolatedTorProbe public void supersession128() throws Exception { supersessionExact(128); }
    @Test @IsolatedTorProbe public void a13Supersession64() throws Exception { supersessionExact(64); }
    private void supersessionExact(int mib) throws Exception {
        profile(mib);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);assertTrue(read(s->s.items.isEmpty()));
            run(s->s.importSaved(ArchiveTransferProvider.uri("s3-links")));await(CHOICE);
            var original=read(s->s.original);
            assertEquals((long)MIB,original.length());assertArrayEquals(digest(1,false,true),original.digest());
            run(PrivateLibrarySession::previewRaw);display(1,false,true);
            keep();var item=read(s->s.item);
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);clean(1);
            var baseline=balance();
            var sessionWorker=read(s->(ThreadPoolExecutor)field(s,"worker"));
            // 1. Supersession under held real FRAME: confirm A, reopen Links and confirm B -> only B launches (never Start).
            var monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
            try(var gate=new Gate(client(),Point.FRAME)){
                run(s->s.open(item));gate.await();
                var page=read(s->s.raw);assertNotNull(page);
                long token=(long)field(renderer(),"generation");
                var during=balance();
                assertEquals(1,during.temporary());assertEquals(1,during.derivedReaders());assertEquals(1,during.renderers());
                rawLinkAction(0,RawLargeFixture.LINK,true);
                assertNull(renderer());assertFalse(page.hasRenderer());
                assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
                assertEquals(RawLargeFixture.LINK,readActivity(a->{var c=field(a,"child");return c==null?null:field(c,"destination");}));
                assertEquals(0,monitor.getHits());gate.assertBlocked();assertEquals(during,balance());
                assertEquals(1,sessionWorker.getQueue().size());
                rawLinkAction(1,RawLargeFixture.SECOND_LINK,true);
                assertEquals(RawLargeFixture.SECOND_LINK,readActivity(a->{var c=field(a,"child");return c==null?null:field(c,"destination");}));
                assertNull(monitor.waitForActivityWithTimeout(300));assertEquals(0,monitor.getHits());
                gate.assertBlocked();assertEquals(during,balance());
                assertEquals(1,sessionWorker.getQueue().size());
                gate.release();gate.assertDrained();
                var launched=(I2pVisitActivity)inst.waitForMonitorWithTimeout(monitor,15000);
                assertNotNull(launched);
                try{
                    inst.runOnMainSync(()->{
                        assertEquals(RawLargeFixture.SECOND_LINK,launched.getIntent().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                        var dest=(I2pVisitDestination)field(launched,"destination");
                        assertNotNull(dest);assertEquals(RawLargeFixture.SECOND_LINK,dest.exactUrl);
                        assertNotNull(field(launched,"archiveEntry"));
                        assertNull(field(launched,"preparation"));
                        assertFalse(page.hasRenderer());
                    });
                    assertEquals(0,balance().derivedReaders());
                }finally{inst.runOnMainSync(launched::finish);}
                for(int i=0;i<300 && !launched.isDestroyed();i++)SystemClock.sleep(50);
                assertTrue(launched.isDestroyed());
                assertEquals(1,monitor.getHits());
                var drained=balance();assertEquals(0,drained.derivedReaders());assertEquals(1,drained.temporary());
                assertEquals(during.actors()-1,drained.actors());assertEquals(during.pending(),drained.pending());
                assertSame(page,read(s->s.raw));assertNull(renderer());
                tapActivityControl(R.id.library_display_raw,"Display page");display(1,false,true);
                assertSame(page,read(s->s.raw));assertEquals(during,balance());
                assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
                android.util.Log.i(TAG,"supersession A->B launched exact destination B with single coalesced drain");
            }finally{inst.removeMonitor(monitor);}
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);assertEquals(baseline,balance());
            // 2. Reopening Raw Links and cancelling the second chooser immediately revokes earlier pending A.
            monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
            try(var gate=new Gate(client(),Point.FRAME)){
                run(s->s.open(item));gate.await();
                var page=read(s->s.raw);assertNotNull(page);
                long token=(long)field(renderer(),"generation");
                var during=balance();
                rawLinkAction(0,RawLargeFixture.LINK,true);
                assertNull(renderer());assertFalse(page.hasRenderer());
                assertEquals(1,sessionWorker.getQueue().size());
                rawLinkAction(1,RawLargeFixture.SECOND_LINK,false);
                assertNull(readActivity(a->field(a,"child")));
                assertNull(activeDrainObserver());
                assertEquals(1,sessionWorker.getQueue().size());
                gate.assertBlocked();
                gate.release();gate.assertDrained();
                assertNull(monitor.waitForActivityWithTimeout(500));assertEquals(0,monitor.getHits());
                var drained=balance();assertEquals(0,drained.derivedReaders());assertEquals(1,drained.temporary());
                assertEquals(during.actors()-1,drained.actors());assertEquals(during.pending(),drained.pending());
                assertSame(page,read(s->s.raw));assertNull(renderer());
                tapActivityControl(R.id.library_display_raw,"Display page");display(1,false,true);
                assertSame(page,read(s->s.raw));assertEquals(during,balance());
                assertThrows(IOException.class,()->page.open(token,"GET","cid:pixel"));
                android.util.Log.i(TAG,"second chooser cancel invalidated earlier pending A without launch");
            }finally{inst.removeMonitor(monitor);}
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);assertEquals(baseline,balance());
            // 3. 36 pause/reconfirm cycles (>34 queue slots) under held real FRAME, then real Back succeeds.
            monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
            try(var gate=new Gate(client(),Point.FRAME)){
                run(s->s.open(item));gate.await();
                repeatPauseAndReconfirm(sessionWorker,36);
                screen.moveToState(androidx.lifecycle.Lifecycle.State.STARTED);
                assertNull(readActivity(a->field(a,"child")));
                assertNull(activeDrainObserver());
                screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
                assertEquals(1,sessionWorker.getQueue().size());
                tapActivityControl(R.id.library_back,"Back");
                awaitResult(a->((PrivateLibrarySession)field(a,"session")).busy?Boolean.TRUE:null,"Back started");
                assertEquals(2,sessionWorker.getQueue().size());
                gate.assertBlocked();
                gate.release();gate.assertDrained();
                await(LIBRARY);
                assertNull(monitor.waitForActivityWithTimeout(500));assertEquals(0,monitor.getHits());
                assertEquals(baseline,balance());
                android.util.Log.i(TAG,"36 pause/reconfirm cycles under hold kept queue=1 and real Back settled");
            }finally{inst.removeMonitor(monitor);}
            // 4. 36 pause/reconfirm cycles (>34 queue slots) under held real FRAME, then real Delete succeeds.
            monitor=inst.addMonitor(I2pVisitActivity.class.getName(),null,false);
            try(var gate=new Gate(client(),Point.FRAME)){
                run(s->s.open(item));gate.await();
                repeatPauseAndReconfirm(sessionWorker,36);
                assertEquals(1,sessionWorker.getQueue().size());
                tapActivityControl(R.id.library_delete,"Delete");
                var deleteDialog=awaitResult(a->{
                    assertNull("Delete confirmation must cancel pending child",field(a,"child"));
                    var dialog=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
                    return dialog!=null && dialog.isShowing()?dialog:null;
                },"Delete confirmation dialog open");
                assertNull(activeDrainObserver());
                View confirmDelete=ViewTapReadiness.await(screen,a->{
                    if(field(a,"confirmation")!=deleteDialog)return null;
                    return deleteDialog.findViewById(android.R.id.button1);
                },"Delete confirm button");
                tapView(confirmDelete,"Delete confirm");
                awaitResult(a->((PrivateLibrarySession)field(a,"session")).busy?Boolean.TRUE:null,"Delete started");
                assertEquals(2,sessionWorker.getQueue().size());
                gate.assertBlocked();
                gate.release();gate.assertDrained();
                await(LIBRARY);
                assertNull(monitor.waitForActivityWithTimeout(500));assertEquals(0,monitor.getHits());
                assertTrue(read(s->s.items.isEmpty()));clean(0);
                assertEquals(baseline.pending(),balance().pending());assertEquals(baseline.actors(),balance().actors());
                android.util.Log.i(TAG,"36 pause/reconfirm cycles under hold and real Delete settled empty");
            }finally{inst.removeMonitor(monitor);}
        }
    }
    private static void sampleUnresolvedMain(boolean after,long releasedAt,Thread mainThread,CountDownLatch resolved){
        for(int seconds:new int[]{1,2,4}){
            long waitMs=releasedAt+seconds*1000L-SystemClock.uptimeMillis();
            try{
                if(waitMs>0 && resolved.await(waitMs,TimeUnit.MILLISECONDS))return;
                if(resolved.getCount()==0)return;
            }catch(InterruptedException done){return;}
            long elapsedMs=SystemClock.uptimeMillis()-releasedAt;
            var traces=Thread.getAllStackTraces();
            var mainStack=traces.get(mainThread);
            if(mainStack==null)mainStack=mainThread.getStackTrace();
            logStack("refusal afterReady="+after+" +"+seconds+"s elapsedMs="+elapsedMs
                    +" thread="+mainThread.getName()+" state="+mainThread.getState(),mainStack);
            for(var entry:traces.entrySet()){
                var thread=entry.getKey();
                if("private-library".equals(thread.getName())){
                    logStack("refusal afterReady="+after+" +"+seconds+"s elapsedMs="+elapsedMs
                            +" thread="+thread.getName()+" state="+thread.getState(),entry.getValue());
                }
            }
        }
    }
    private static void logStack(String header,StackTraceElement[] stack){
        var out=new StringBuilder(header);
        if(stack==null || stack.length==0){
            android.util.Log.w(TAG,out.append(" (empty stack)").toString());
            return;
        }
        int part=0;
        for(var frame:stack){
            String line="\n  at "+frame;
            if(out.length()+line.length()>3500){
                android.util.Log.w(TAG,out.toString());
                out.setLength(0);
                out.append(header).append(" [cont ").append(++part).append(']');
            }
            out.append(line);
        }
        android.util.Log.w(TAG,out.toString());
    }
    private void refusal(boolean after)throws Exception{
        profile(64);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);assertTrue(read(s->s.items.isEmpty()));
            acquire(1);
            if(after){run(PrivateLibrarySession::previewRaw);display(1);}
            var client=client();
            try(var gate=new Gate(client,Point.REFUSAL)){
                var worker=Executors.newSingleThreadExecutor();
                try{
                    Future<?> request=null;
                    if(after){
                        var page=read(s->s.raw);long token=(long)field(renderer(),"generation");
                        var stream=page.open(token,"GET","cid:pixel");
                        request=worker.submit(()->{try(stream){assertThrows(IOException.class,()->stream.read());}return null;});
                    }else run(PrivateLibrarySession::previewRaw);
                    gate.await();assertEquals(after,read(s->s.rawReady));assertTrue(gate.alive());
                    var resolved=new CountDownLatch(1);
                    var mainThread=android.os.Looper.getMainLooper().getThread();
                    long releasedAt=SystemClock.uptimeMillis();
                    var sampler=new Thread(()->sampleUnresolvedMain(after,releasedAt,mainThread,resolved),
                            "refusal-main-sampler");
                    sampler.setDaemon(true);
                    sampler.start();
                    try{
                        gate.release();await(UNAVAILABLE);
                    }finally{
                        resolved.countDown();
                        sampler.interrupt();
                        try{sampler.join(1000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
                    }
                    if(request!=null)request.get(10,TimeUnit.SECONDS);
                    assertTrue(gate.alive());assertFalse(client.isAlive());assertNull(renderer());
                    assertFalse(read(s->s.rawReady || s.kept || s.liveRunning || s.raw.hasRenderer()));
                    assertEquals(PrivateLibrarySession.Notice.CLEANUP,read(s->s.notice));
                    assertEquals(1,balance().renderers()); // Unknown closure retains the original charge.
                    android.util.Log.i(TAG,"live Binder refused FRAME afterReady="+after+" fenced and retained");
                    // This disposable process must end here. An unreachable
                    // owner cannot acknowledge cleanup of its renderer lease.
                    screen=null;
                }finally{worker.shutdownNow();}
            }
        }
    }
    @Test @IsolatedTorProbe public void refusedBefore64()throws Exception{refusal(false);}
    @Test @IsolatedTorProbe public void refusedAfter64()throws Exception{refusal(true);}
    @Test @IsolatedTorProbe public void seed128() throws Exception { seedExact(128); }
    @Test @IsolatedTorProbe public void a13Seed64() throws Exception { seedExact(64); }
    private void seedExact(int mib) throws Exception {
        profile(mib);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);assertTrue(read(s->s.items.isEmpty()));
            for(int i=0;i<256/mib;i++){
                acquire(mib);tracedDisplay(mib);
                if(i==0){
                    exercise(mib);
                    rotate(mib,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                            android.content.res.Configuration.ORIENTATION_LANDSCAPE);
                    rotate(mib,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                            android.content.res.Configuration.ORIENTATION_PORTRAIT);
                    child(mib);
                }
                keep();run(PrivateLibrarySession::backToLibrary);await(LIBRARY);
            }
            assertEquals(256/mib,(int)read(s->s.items.size()));
            assertEquals(256L*MIB,(long)read(s->s.status.kept()));
            var baseline=balance();
            acquire(1);run(PrivateLibrarySession::previewRaw);display(1);
            run(PrivateLibrarySession::keep);await(RAW);
            assertEquals(PrivateLibrarySession.Notice.LIMIT,read(s->s.notice));assertFalse(read(s->s.kept));
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);assertEquals(baseline,balance());
            android.util.Log.i(TAG,"full kept=256 MiB ids="+read(s->s.items.get(0).id()+","+s.items.get(1).id()));
        }
    }
    @Test @IsolatedTorProbe public void cold64() throws Exception { coldExact(128, 64); }
    @Test @IsolatedTorProbe public void a13Cold64() throws Exception { coldExact(64, 64); }
    @Test @IsolatedTorProbe public void a13Cold128() throws Exception { coldExact(128, 128); }
    private void coldExact(int stored, int active) throws Exception {
        profile(active);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            var items=read(s->s.items);assertEquals(256/stored,items.size());assertNotEquals(items.get(0).id(),items.get(1).id());
            var baseline=balance();
            run(s->s.importSaved(ArchiveTransferProvider.uri(active==64?"s3-over":"s3-128-over")));await(LIBRARY);
            assertEquals(PrivateLibrarySession.Notice.ARCHIVE_SIZE,read(s->s.notice));
            assertEquals(baseline,balance());assertEquals(256/stored,(int)read(s->s.items.size()));
            android.util.Log.i(TAG,active+" MiB + 1 refused with 256 MiB retained");
            for(var item:items){
                assertEquals((long)stored*MIB,item.length());assertArrayEquals(digest(stored),item.digest());
                assertEquals(ViewerDestination.Kind.ORDINARY,read(s->LibrarySourceProjection.source(s.sourceRows,item)));
                android.util.Log.i(TAG,"cold exact "+stored+" MiB source id="+item.id());
                run(s->s.open(item));display(stored);assertEquals(item.id(),(long)read(s->s.item.id()));
                if(active==128)run(PrivateLibrarySession::backToLibrary);
                else run(PrivateLibrarySession::delete);
                await(LIBRARY);
            }
            if(active==128){assertEquals(baseline,balance());return;}
            acquire(64);tracedDisplay(64);exercise(64);child(64);
            keep();run(PrivateLibrarySession::delete);await(LIBRARY);
            assertTrue(read(s->s.items.isEmpty() && s.status.kept()==0 && s.status.tombstones()==0));
            android.util.Log.i(TAG,"retired "+stored+" and 64 MiB originals and derived files");
        }
    }

    private void assertFreshDefault() throws Exception {
        var context = inst.getTargetContext();
        assertTrue(java.nio.file.Files.notExists(context.getFilesDir().toPath().resolve("archive-limit-v1")));
        assertEquals(64, ArchiveLimitSettings.read(context));
        assertEquals(128 * MIB, crypto.crab.app.purl.model.ArchiveTestLimits.profile(64).supportedBytes);
    }

    @Test @IsolatedTorProbe public void a13Fresh64() throws Exception {
        requireS6();
        assertFreshDefault();
        try (var settings = ActivityScenario.launch(SettingsActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(settings)) {
            awaitSummary(settings, 64);
        }
        try (var activity = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(activity)) {
            screen = activity;
            await(LIBRARY);
            assertEquals(13, balance().version());
            assertTrue(read(s -> s.items.isEmpty()));
        }
        assertFreshDefault();
    }

    @Test @IsolatedTorProbe public void a13Upgrade64() throws Exception {
        requireS6();
        assertFreshDefault();
        verifyUpgrade();
        assertFreshDefault();
    }

    @Test @IsolatedTorProbe public void a13Select128() throws Exception {
        requireS6();
        changeArchiveLimit(64, 128);
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(128);
    }

    @Test @IsolatedTorProbe public void a13Select64() throws Exception {
        requireS6();
        changeArchiveLimit(128, 64);
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(64);
    }

    @Test @IsolatedTorProbe public void a13Verify128() throws Exception {
        requireS6();
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(128);
        try (var settings = ActivityScenario.launch(SettingsActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(settings)) {
            awaitSummary(settings, 128);
        }
    }

    // Run each method in a fresh
    // process, retaining app data across Choose128AndKeep and LowerAndReopen.
    private void requireS6(){
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("purlS6")));
        assertTrue(ArchiveLimitSettings.available());
        assertEquals(64*MIB,ArchiveLimits.current().inputBytes);
    }

    @Test @IsolatedTorProbe public void s6FirstImport()throws Exception{
        requireS6();
        try(var web=ActivityScenario.launch(WebActivity.class);var finish=BoundedActivityAction.finishBeforeClose(web)){
            LiveDeliveryDeviceTest.await(()->{
                var ready=new java.util.concurrent.atomic.AtomicBoolean();
                BoundedActivityAction.onActivity(web,a->{
                    android.widget.TextView label=a.findViewById(R.id.archive_import_limits);
                    ready.set(a.hasWindowFocus() && label.isShown()
                            && a.getString(R.string.size_import_limits,64).contentEquals(label.getText()));
                });
                return ready.get();
            },15000,"first import limit");
            BoundedActivityAction.onActivity(web,a->{
                for(int id:new int[]{R.id.open_archive,R.id.archive_choose_visual,R.id.archive_import_limits}){
                    View v=a.findViewById(id);
                    assertTrue(v.isShown() && v.getGlobalVisibleRect(new android.graphics.Rect()));
                }
                View choose=a.findViewById(R.id.archive_choose_visual);
                assertTrue(choose.isEnabled() && choose.isClickable());
                for(int id:new int[]{R.id.native_forms_notice,R.id.native_forms_javascript,
                        R.id.tor_javascript_panel,R.id.native_forms_enable}){
                    assertFalse(a.getResources().getResourceEntryName(id),a.findViewById(id).isShown());
                }
            });
        }
    }

    private void awaitSummary(ActivityScenario<SettingsActivity> settings,int mib)throws Exception{
        LiveDeliveryDeviceTest.await(()->{
            var ready=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(settings,a->{
                android.widget.TextView summary=a.findViewById(R.id.settings_archive_limit_value);
                ready.set(a.findViewById(R.id.settings_archive_limit).isEnabled()
                        && a.getString(R.string.size_archive_summary,mib).contentEquals(summary.getText()));
            });
            return ready.get();
        },15000,"saved archive limit "+mib);
    }

    private void changeArchiveLimit(int from,int to)throws Exception{
        assertEquals(from,ArchiveLimitSettings.read(inst.getTargetContext()));
        try(var settings=ActivityScenario.launch(SettingsActivity.class);var finish=BoundedActivityAction.finishBeforeClose(settings)){
            awaitSummary(settings,from);
            BoundedActivityAction.onActivity(settings,a->assertTrue(a.findViewById(R.id.settings_archive_limit).performClick()));
            onView(withId(from==64?R.id.archive_limit_64:R.id.archive_limit_128)).inRoot(isDialog()).check(matches(isChecked()));
            onView(withId(to==64?R.id.archive_limit_64:R.id.archive_limit_128)).inRoot(isDialog()).perform(click());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            awaitSummary(settings,to);
            assertEquals(to,ArchiveLimitSettings.read(inst.getTargetContext()));
        }
    }

    @Test @IsolatedTorProbe public void s6EditorAccessibilityAndBack()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int archive=ArchiveLimitSettings.read(context),file=LiveFileSettings.read(context);
        try(var settings=ActivityScenario.launch(SettingsActivity.class);var finish=BoundedActivityAction.finishBeforeClose(settings)){
            awaitSummary(settings,archive);
            for(int id:new int[]{R.id.settings_archive_limit,R.id.settings_file_limit}){
                BoundedActivityAction.onActivity(settings,a->{
                    View row=a.findViewById(id);
                    assertTrue(row.isEnabled() && row.isFocusable() && row.isScreenReaderFocusable());
                    assertTrue(row.requestFocusFromTouch());
                    assertTrue(row.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
                });
                if(id==R.id.settings_archive_limit){
                    onView(withId(archive==64?R.id.archive_limit_128:R.id.archive_limit_64))
                            .inRoot(isDialog()).perform(click());
                }else{
                    onView(withId(R.id.live_limit_value)).inRoot(isDialog()).perform(
                            androidx.test.espresso.action.ViewActions.replaceText(file==32?"31":"32"),
                            androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
                }
                androidx.test.espresso.Espresso.pressBack();
                LiveDeliveryDeviceTest.await(()->{
                    var returned=new java.util.concurrent.atomic.AtomicBoolean();
                    BoundedActivityAction.onActivity(settings,a->{
                        View row=a.findViewById(id);
                        returned.set(a.hasWindowFocus() && row.isEnabled() && row.isShown()
                                && field(field(field(a,"sections"),"sizes"),"dialog")==null);
                    });
                    return returned.get();
                },10000,"Back returns to Settings");
                assertEquals(archive,ArchiveLimitSettings.read(context));
                assertEquals(file,LiveFileSettings.read(context));
            }
        }
    }

    @Test @IsolatedTorProbe public void s6Choose128AndKeep()throws Exception{
        requireS6();
        assertTrue(java.nio.file.Files.notExists(inst.getTargetContext().getFilesDir().toPath().resolve("archive-limit-v1")));
        changeArchiveLimit(64,128);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            assertTrue(read(s->s.items.isEmpty()));
            acquire(128);run(PrivateLibrarySession::previewRaw);display(128);keep();
            run(PrivateLibrarySession::backToLibrary);await(LIBRARY);
            assertEquals(1,(int)read(s->s.items.size()));
        }
    }

    @Test @IsolatedTorProbe public void s6LowerAndReopen()throws Exception{
        requireS6();
        changeArchiveLimit(128,64);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            var items=read(s->s.items);assertEquals(1,items.size());
            var item=items.get(0);
            assertEquals(128L*MIB,item.length());assertArrayEquals(digest(128),item.digest());
            var before=balance();
            run(s->s.importSaved(ArchiveTransferProvider.uri("s3-over")));await(LIBRARY);
            assertEquals(PrivateLibrarySession.Notice.ARCHIVE_SIZE,read(s->s.notice));
            assertEquals(before,balance());
            run(s->s.open(item));display(128);
            assertTrue(read(s->s.kept));assertEquals(item.id(),(long)read(s->s.item.id()));
        }
    }

    private void receiveSetup(int archive,int file)throws Exception{
        var context=inst.getTargetContext();
        LiveFileSettings.save(context,file);ArchiveLimitSettings.save(context,archive);
        LiveDeliveryDeviceTest.tap(screen,R.id.live_receive);
        LiveDeliveryDeviceTest.state(screen,LIVE);
        if(read(s->s.liveFileOnly))LiveDeliveryDeviceTest.tap(screen,R.id.live_mode_preview);
        assertFalse(read(s->s.liveFileOnly));
        assertEquals(archive*MIB,(int)read(s->s.liveArchive.inputBytes));
        assertEquals((long)Math.min(archive,file)*MIB,(long)read(s->s.receiveMaximum()));
    }

    private static boolean containsLabel(View view,String label){
        if(view instanceof android.widget.TextView text && text.getText().toString().contains(DisplayBreaks.text(label)))return true;
        if(view instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++)if(containsLabel(group.getChildAt(i),label))return true;
        return false;
    }

    private void refuseChangedLimit(boolean file)throws Exception{
        BoundedActivityAction.onActivity(screen,a->{
            android.widget.EditText input=a.findViewById(R.id.live_code);
            input.setText("7-adroitness-aardvark-adviser-absurd-aftermath-accrue");
            android.widget.CheckBox consent=a.findViewById(R.id.live_consent);
            assertTrue(consent.isEnabled() && !consent.isChecked());
            assertFalse(a.findViewById(R.id.live_start).isEnabled());
            consent.performClick();
            assertTrue(consent.isChecked());
            assertTrue(a.findViewById(R.id.live_start).isEnabled());
        });
        LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
        long generation=read(s->s.actionGeneration());
        if(file)LiveFileSettings.save(inst.getTargetContext(),31);
        else ArchiveLimitSettings.save(inst.getTargetContext(),64);
        BoundedActivityAction.onActivity(screen,a->{
            var dialog=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
            assertNotNull(dialog);assertTrue(dialog.isShowing());
            var connect=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
            assertEquals(a.getString(R.string.live_receive_review_connect),connect.getText().toString());
            assertTrue(connect.performClick());
        });
        LiveDeliveryDeviceTest.await(()->read(s->s.actionGeneration()>generation && !s.liveRunning && !s.busy),
                15000,"changed limit refused");
        assertTrue(read(s->s.state==LIVE && !s.liveDone && !s.liveConsent
                && s.liveAbsoluteDeadline==0 && s.notice==PrivateLibrarySession.Notice.LIMITS_CHANGED));
        int expected=file?31:64;
        LiveDeliveryDeviceTest.awaitRowsBound(screen,"refreshed limits");
        assertEquals((long)expected*MIB,(long)read(s->s.receiveMaximum()));
        BoundedActivityAction.onActivity(screen,a->{
            assertTrue(containsLabel(a.findViewById(R.id.library_rows),a.getString(R.string.size_limits_changed)));
            assertTrue(containsLabel(a.findViewById(R.id.live_mode_preview),
                    a.getString(R.string.live_mode_preview_limit_split,expected,16)));
            assertFalse(a.findViewById(R.id.live_start).isEnabled());
            var consent=a.<android.widget.CheckBox>findViewById(R.id.live_consent);
            assertFalse(consent.isChecked());
            consent.performClick();
            assertTrue(a.findViewById(R.id.live_start).isEnabled());
        });
        LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
        BoundedActivityAction.onActivity(screen,a->{
            var retry=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
            assertTrue(retry.isShowing());
            assertTrue(containsLabel(retry.getWindow().getDecorView(),a.getString(R.string.live_offer_limit_split,expected,16)));
            retry.cancel();
        });
        assertTrue(read(s->!s.liveRunning && !s.busy && s.actionGeneration()==generation+1));
    }

    @Test @IsolatedTorProbe public void s6ReceiveLimitDrift()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int file=LiveFileSettings.read(context),archive=ArchiveLimitSettings.read(context);
        var servers=SharedPreferencesUtils.getSharingServerConfig(context);
        boolean tor=SharedPreferencesUtils.isAppUseTor(context);
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            // The admission refusal must precede transport, even on a usable Direct setup.
            assertTrue(SharedPreferencesUtils.setAppUseTor(context,false));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,
                    SharingServerConfig.custom("wss://mail.example.invalid","relay.example.invalid","4001")));
            receiveSetup(64,32);
            run(PrivateLibrarySession::leaveLive);await(LIBRARY);
            receiveSetup(128,32);refuseChangedLimit(true);
            run(PrivateLibrarySession::leaveLive);await(LIBRARY);
            receiveSetup(128,128);refuseChangedLimit(false);
            // The same reviewed form must recover even if the preference becomes unreadable.
            LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
            long generation=read(s->s.actionGeneration());
            java.nio.file.Files.writeString(context.getFilesDir().toPath().resolve("archive-limit-v1"),"bad");
            BoundedActivityAction.onActivity(screen,a->{
                var dialog=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
                assertTrue(dialog.isShowing());
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
            });
            LiveDeliveryDeviceTest.await(()->read(s->s.actionGeneration()>generation && !s.busy && !s.liveRunning),
                    15000,"unreadable archive preference refused");
            LiveDeliveryDeviceTest.awaitRowsBound(screen,"unreadable archive limit");
            assertTrue(read(s->s.liveArchive==null && !s.liveConsent && s.liveLimitAvailable && !s.liveDone));
            BoundedActivityAction.onActivity(screen,a->{
                var rows=a.findViewById(R.id.library_rows);
                assertTrue(containsLabel(rows,a.getString(R.string.size_preview_unavailable)));
                assertTrue(containsLabel(a.findViewById(R.id.live_mode_preview),a.getString(R.string.live_limit_unavailable)));
                a.findViewById(R.id.live_consent).performClick();
                assertFalse(a.findViewById(R.id.live_start).isEnabled());
                a.findViewById(R.id.live_file_only).performClick();
                assertTrue(a.findViewById(R.id.live_start).isEnabled());
            });
            assertEquals(128L*MIB,(long)read(s->s.receiveMaximum()));
            LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
            BoundedActivityAction.onActivity(screen,a->{
                var review=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
                assertTrue(review.isShowing());
                assertTrue(containsLabel(review.getWindow().getDecorView(),a.getString(R.string.live_offer_limit_value,128)));
                review.cancel();
            });
        }finally{
            assertTrue(SharedPreferencesUtils.setAppUseTor(context,tor));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,servers));
            LiveFileSettings.save(context,file);ArchiveLimitSettings.save(context,archive);
        }
    }

    @Test @IsolatedTorProbe public void s6UnreadableLimitStopsBeforeProvider()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int previous=ArchiveLimitSettings.read(context);
        var uri=ArchiveTransferProvider.uri("import");
        var resolver=context.getContentResolver();
        var record=context.getFilesDir().toPath().resolve("archive-limit-v1");
        boolean missing=java.nio.file.Files.notExists(record);
        try{
            java.nio.file.Files.writeString(record,"bad");
            resolver.call(uri,"reset",null,null);
            try(var web=ActivityScenario.launch(WebActivity.class);var finish=BoundedActivityAction.finishBeforeClose(web)){
                LiveDeliveryDeviceTest.await(()->{
                    var ready=new java.util.concurrent.atomic.AtomicBoolean();
                    BoundedActivityAction.onActivity(web,a->ready.set(a.snapshotOwners()!=null && a.hasWindowFocus()
                            && a.getString(R.string.size_archive_repair).contentEquals(
                            a.<android.widget.TextView>findViewById(R.id.archive_import_limits).getText())));
                    return ready.get();
                },15000,"browser ready with unreadable preference");
                BoundedActivityAction.onActivity(web,a->a.onArchiveSelected(uri));
                var field=WebViewExportActivity.class.getDeclaredField("dialog");
                field.setAccessible(true);
                LiveDeliveryDeviceTest.await(()->{
                    var refused=new java.util.concurrent.atomic.AtomicBoolean();
                    BoundedActivityAction.onActivity(web,a->{
                        try{
                            var dialog=(android.app.Dialog)field.get(a);
                            if(dialog!=null && dialog.isShowing())
                                refused.set(a.getString(R.string.size_archive_repair).contentEquals(
                                        dialog.<android.widget.TextView>findViewById(R.id.info_label).getText()));
                        }catch(IllegalAccessException error){throw new AssertionError(error);}
                    });
                    return refused.get();
                },15000,"browser policy refusal");
            }
            try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
                screen=activity;await(LIBRARY);
                var before=balance();
                run(s->s.importSaved(uri));await(LIBRARY);
                assertEquals(PrivateLibrarySession.Notice.ARCHIVE_SETTING,read(s->s.notice));
                assertEquals(before,balance());
            }
            var counts=resolver.call(uri,"status",null,null);
            assertEquals(0,counts.getInt("queried",-1));
            assertEquals(0,counts.getInt("opened",-1));
            assertEquals("bad",java.nio.file.Files.readString(record));
        }finally{
            if(missing)java.nio.file.Files.deleteIfExists(record);
            else ArchiveLimitSettings.save(context,previous);
        }
    }

    @Test @IsolatedTorProbe public void s6SendLimitRepair()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int file=LiveFileSettings.read(context);
        var servers=SharedPreferencesUtils.getSharingServerConfig(context);
        boolean tor=SharedPreferencesUtils.isAppUseTor(context);
        try{
            LiveFileSettings.save(context,128);
            assertTrue(SharedPreferencesUtils.setAppUseTor(context,false));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,
                    SharingServerConfig.custom("wss://mail.example.invalid","relay.example.invalid","4001")));
            try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
                screen=activity;await(LIBRARY);
                run(s->s.importFile(ArchiveTransferProvider.uri("generic-limit-edge")));
                LiveDeliveryDeviceTest.state(screen,LIVE);
                var staged=read(s->s.item);
                assertEquals(MIB+1L,staged.length());
                var before=balance();
                LiveDeliveryDeviceTest.tap(screen,R.id.live_consent);
                LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
                long generation=read(s->s.actionGeneration());
                java.nio.file.Files.writeString(context.getFilesDir().toPath().resolve("live-file-limit-v1"),"invalid\n");
                BoundedActivityAction.onActivity(screen,a->{
                    var review=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
                    assertTrue(review.isShowing());
                    assertTrue(containsLabel(review.getWindow().getDecorView(),a.getString(R.string.live_limit_value_text,128)));
                    review.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
                });
                LiveDeliveryDeviceTest.await(()->read(s->s.actionGeneration()>generation && !s.busy && !s.liveRunning),
                        15000,"unreadable Send limit refused");
                LiveDeliveryDeviceTest.state(screen,LIVE);
                assertSame(staged,read(s->s.item));
                assertTrue(read(s->!s.liveDone && !s.liveConsent && !s.liveLimitAvailable && !s.canReviewSend()
                        && s.liveCode.isEmpty() && s.shareableSendCode().isEmpty()));
                assertEquals(before,balance());
                BoundedActivityAction.onActivity(screen,a->{
                    View rows=a.findViewById(R.id.library_rows);
                    assertTrue(containsLabel(rows,a.getString(R.string.size_send_repair)));
                    assertFalse(containsLabel(rows,a.getString(R.string.live_limit_action,128)));
                    assertFalse(a.findViewById(R.id.live_consent).isEnabled());
                    View review=a.findViewById(R.id.live_start);
                    assertFalse(review.isEnabled());
                    review.performClick();
                    assertNull(field(a,"confirmation"));
                });
                long refused=read(s->s.actionGeneration());
                run(s->s.startLive(128));
                assertEquals(refused,(long)read(s->s.actionGeneration()));
                LiveDeliveryDeviceTest.tap(screen,R.id.live_transfer_settings);
                LiveDeliveryDeviceTest.tap(screen,R.id.live_limit);
                onView(withId(R.id.live_limit_value)).inRoot(isDialog()).check(matches(
                        androidx.test.espresso.matcher.ViewMatchers.withText("")));
                onView(withId(R.id.live_limit_feedback)).inRoot(isDialog()).check(matches(
                        androidx.test.espresso.matcher.ViewMatchers.withText(R.string.live_limit_read_error)));
                onView(withId(R.id.live_limit_value)).inRoot(isDialog()).perform(
                        androidx.test.espresso.action.ViewActions.replaceText("32"),
                        androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                LiveDeliveryDeviceTest.state(screen,LIVE);
                assertEquals(32,LiveFileSettings.read(context));
                LiveDeliveryDeviceTest.tap(screen,R.id.live_back);
                LiveDeliveryDeviceTest.awaitRowsBound(screen,"repaired Send setup");
                assertTrue(read(s->s.liveLimitAvailable && s.liveLimitMiB==32 && !s.liveConsent && !s.canReviewSend()));
                BoundedActivityAction.onActivity(screen,a->{
                    assertTrue(a.findViewById(R.id.live_consent).isEnabled());
                    assertFalse(a.findViewById(R.id.live_start).isEnabled());
                    assertTrue(containsLabel(a.findViewById(R.id.library_rows),a.getString(R.string.live_limit_action,32)));
                });
                LiveDeliveryDeviceTest.tap(screen,R.id.live_consent);
                LiveDeliveryDeviceTest.tap(screen,R.id.live_start);
                BoundedActivityAction.onActivity(screen,a->{
                    var retry=(androidx.appcompat.app.AlertDialog)field(a,"confirmation");
                    assertTrue(retry.isShowing());
                    assertTrue(containsLabel(retry.getWindow().getDecorView(),a.getString(R.string.live_limit_value_text,32)));
                    retry.cancel();
                });
                assertTrue(read(s->s.liveCode.isEmpty() && !s.liveRunning && !s.liveDone));
                assertEquals(staged.id(),(long)read(s->s.item.id()));
                assertArrayEquals(staged.digest(),read(s->s.item.digest()));
                assertEquals(before,balance());
            }
        }finally{
            LiveFileSettings.save(context,file);
            assertTrue(SharedPreferencesUtils.setAppUseTor(context,tor));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,servers));
        }
    }

    @Test @IsolatedTorProbe public void s6RawReservationDrift()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int previous=ArchiveLimitSettings.read(context);
        var uri=ArchiveTransferProvider.uri("s3-1");
        var resolver=context.getContentResolver();
        try(var activity=ActivityScenario.launch(PrivateLibraryActivity.class);var finish=BoundedActivityAction.finishBeforeClose(activity)){
            screen=activity;await(LIBRARY);
            ArchiveLimitSettings.save(context,128);
            resolver.call(uri,"reset",null,null);
            var baseline=balance();
            try(var gate=new Gate(client(),Point.BEFORE_BEGIN)){
                run(s->s.importSaved(uri));
                gate.await();
                assertEquals(128,(int)read(s->s.archiveNoticeMiB));
                ArchiveLimitSettings.save(context,64);
                gate.release();
                await(LIBRARY);
            }
            assertEquals(PrivateLibrarySession.Notice.ARCHIVE_CHANGED,read(s->s.notice));
            assertEquals(baseline,balance());
            var counts=resolver.call(uri,"status",null,null);
            assertEquals(0,counts.getInt("queried",-1));
            assertEquals(0,counts.getInt("opened",-1));
            acquire(64);
            assertEquals(64,(int)read(s->s.archiveNoticeMiB));
        }finally{ArchiveLimitSettings.save(context,previous);}
    }

    @Test @IsolatedTorProbe public void s6RawReservationQuota()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int previous=ArchiveLimitSettings.read(context);
        try(var client=new OwnedLibraryClient(context)){
            ArchiveLimitSettings.save(context,128);
            var baseline=balance();
            long first=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,128L*MIB);
            long second=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,128L*MIB);
            var held=balance();
            assertEquals(baseline.pending()+256L*MIB,held.pending());
            ArchiveLimitSettings.save(context,64);
            assertEquals(OwnedLibraryClient.LIMIT_CHANGED,assertThrows(OwnedLibraryClient.Refused.class,
                    ()->client.begin(OwnedLibraryClient.Kind.RAW_PAGE,128L*MIB)).code);
            assertEquals(OwnedLibraryClient.CAPACITY_LIMIT,assertThrows(OwnedLibraryClient.Refused.class,
                    ()->client.begin(OwnedLibraryClient.Kind.RAW_PAGE,64L*MIB)).code);
            assertEquals(held,balance());
            client.discard(first);client.discard(second);
            assertEquals(baseline,balance());
            long retry=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,64L*MIB);
            client.discard(retry);
            assertEquals(baseline,balance());
        }finally{ArchiveLimitSettings.save(context,previous);}
    }

    @Test @IsolatedTorProbe public void s6ExtractionReservationDrift()throws Exception{
        requireS6();
        var context=inst.getTargetContext();
        int previous=ArchiveLimitSettings.read(context);
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var active=PrivateLibrarySession.class.getDeclaredField("active");
        active.setAccessible(true);
        try{
            ArchiveLimitSettings.save(context,128);
            Balance baseline=null;
            for(boolean reduce:new boolean[]{true,false}){
                var session=new AtomicReference<PrivateLibrarySession>();
                var result=new AtomicReference<PrivateLibrarySession>();
                var ready=new CountDownLatch(1);
                Gate gate;
                // The worker binds before taking the synchronized preference snapshot.
                // Hold that read only until the test proxy is on the original connection.
                synchronized(ArchiveLimitSettings.class){
                    BoundedActivityAction.onMain(()->session.set(PrivateLibrarySession.capturePage(context,sink->{
                        calls.incrementAndGet();
                        var hash=ArchiveWalk.sha256();
                        try(var output=new java.security.DigestOutputStream(sink,hash)){
                            ExtractLargeFixture.write(output,1);
                        }
                        return new ArchiveTransferWorker.Receipt(MIB,hash.digest());
                    },owner->{result.set(owner);ready.countDown();})),5000);
                    assertNotNull(session.get());
                    LiveDeliveryDeviceTest.await(()->field(session.get(),"client")!=null,20000,"capture storage owner");
                    gate=new Gate((OwnedLibraryClient)field(session.get(),"client"),Point.BEFORE_BEGIN);
                }
                try(gate){
                    gate.await();
                    assertEquals(reduce?128:64,session.get().archiveNoticeMiB);
                    if(reduce){
                        baseline=balance();
                        ArchiveLimitSettings.save(context,64);
                    }else assertEquals("No leaked reservation before fresh capture",baseline,balance());
                    assertEquals(0,calls.get());
                }
                assertTrue("capture result",ready.await(60,TimeUnit.SECONDS));
                if(reduce){
                    assertNull(result.get());
                    assertEquals(0,calls.get());
                    assertEquals(ArchiveAdmissionException.Reason.CHANGED,session.get().captureAdmission);
                    assertFalse(session.get().captureCapacityLimit || session.get().captureCleanupUncertain);
                    assertEquals(R.string.size_archive_changed,
                            WebViewExportActivity.admissionMessage(session.get().captureAdmission));
                }else{
                    assertSame(session.get(),result.get());
                    assertEquals(1,calls.get());
                    BoundedActivityAction.onMain(()->{
                        try{assertTrue(session.get().canHandOff());}
                        finally{session.get().close();}
                    },5000);
                }
                LiveDeliveryDeviceTest.await(()->{
                    synchronized(PrivateLibrarySession.class){return active.get(null)==null;}
                },30000,"capture owner retirement");
            }
        }finally{ArchiveLimitSettings.save(context,previous);}
    }
}
