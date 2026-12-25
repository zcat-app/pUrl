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
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;
import crypto.crab.app.purl.utils.DisplayBreaks;
import crypto.crab.app.purl.ui.SharingServersActivity;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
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
    static final long LARGE_TOR_WAIT_MS=35*60_000L;
    private final android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final ArrayList<File> ownedControls=new ArrayList<>();
    interface Check {boolean get() throws Exception;}
    static void await(Check condition,long timeout,String message)throws Exception {
        final long end=SystemClock.uptimeMillis()+timeout;
        while(SystemClock.uptimeMillis()<end){if(condition.get())return;SystemClock.sleep(50);}fail(message);
    }
    static PrivateLibrarySession session(PrivateLibraryActivity activity) {
        try {final var f=PrivateLibraryActivity.class.getDeclaredField("session");f.setAccessible(true);return (PrivateLibrarySession)f.get(activity);}
        catch(Exception failure){throw new AssertionError(failure);}
    }
    static <T> T read(ActivityScenario<PrivateLibraryActivity> screen,Function<PrivateLibrarySession,T> query) {
        final var result=new AtomicReference<T>();BoundedActivityAction.onActivity(screen,a->result.set(query.apply(session(a))));return result.get();
    }
    static View find(View view,int id){
        if(view.getId()==id)return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final var found=find(group.getChildAt(i),id);if(found!=null)return found;}return null;
    }
    private LiveFrameProbe probe;
    private void beginProbe(ActivityScenario<PrivateLibraryActivity> screen,boolean cancelling){
        if(!"1".equals(InstrumentationRegistry.getArguments().getString("purlLiveFrameProbe")))return;
        BoundedActivityAction.onActivity(screen,a->probe=new LiveFrameProbe(a,session(a),cancelling));
    }
    private void finishProbe(){
        if(probe!=null){probe.finish();probe=null;}
    }
    static void tap(ActivityScenario<PrivateLibraryActivity> screen,int id)throws Exception {
        tap(screen,id,null);
    }
    static void awaitRowsBound(ActivityScenario<PrivateLibraryActivity> screen,String label)throws Exception {
        await(()->{
            final var bound=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(screen,a->{
                final int rowsId=a.getResources().getIdentifier("library_rows","id",a.getPackageName());
                final RecyclerView rows=rowsId==0?null:a.findViewById(rowsId);
                bound.set(rows!=null && rows.getChildCount()>0 && !rows.hasPendingAdapterUpdates());
            });
            return bound.get();
        },10000,label);
    }
    private static View findByTag(View view,int key,Object expected){
        if(view==null)return null;
        if(expected.equals(view.getTag(key)))return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final var found=findByTag(group.getChildAt(i),key,expected);if(found!=null)return found;}
        return null;
    }
    private static View findVisibleText(View view,String expected){
        if(view==null || view.getVisibility()!=View.VISIBLE)return null;
        if(view instanceof TextView text && expected.contentEquals(text.getText()))return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final var found=findVisibleText(group.getChildAt(i),expected);if(found!=null)return found;}
        return null;
    }
    private static boolean containsVisibleText(View view,String expected){return findVisibleText(view,expected)!=null;}
    private static int viewOrder(View root,View target){return findOrder(root,target,new int[]{0});}
    private static int findOrder(View current,View target,int[] index){
        if(current==target)return index[0];
        index[0]++;
        if(current instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final int found=findOrder(group.getChildAt(i),target,index);if(found>=0)return found;}
        return -1;
    }
    static void assertOrdered(View root,String label,View... views){
        int previous=-1;
        for(int i=0;i<views.length;i++){
            assertNotNull(label+" missing view #"+i,views[i]);
            final int current=viewOrder(root,views[i]);
            assertTrue(label+" view #"+i+" not under root",current>=0);
            assertTrue(label+" order violated at #"+i+" ("+previous+" >= "+current+")",current>previous);
            previous=current;
        }
    }
    private static void tap(ActivityScenario<PrivateLibraryActivity> screen,int id,LiveFrameProbe timing)throws Exception {
        final boolean received=read(screen,s->s.state==PrivateLibrarySession.State.OPAQUE && !s.localFile());
        final int container=id==R.id.live_send && !received && read(screen,s->s.state==PrivateLibrarySession.State.OPAQUE)?R.id.live_save:id;
        BoundedActivityAction.onActivity(screen,a->{
            final RecyclerView rows=a.findViewById(R.id.library_rows);
            if(received)rows.scrollToPosition(0);
            else if(!LibraryControlViews.pinned(container) || LibraryControlViews.inline(a,container))
                rows.scrollToPosition(LibraryControlViews.inline(a,container)?rows.getAdapter().getItemCount()-1:0);
        });
        await(()->{final var found=new java.util.concurrent.atomic.AtomicBoolean();BoundedActivityAction.onActivity(screen,a->{
            final View scope=received?a.findViewById(android.R.id.content):LibraryControlViews.scope(a,container);
            View v=find(scope,id);
            if(v==null && id==R.id.library_cancel)v=find(a.findViewById(android.R.id.content),id);
            if(v!=null){v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);found.set(v.isShown());}});return found.get();},10000,"Live control reachable: "+id+"; "+read(screen,s->s.state+" / "+s.notice));
        if(timing==null)onView(withId(id)).perform(click());
        else onView(withId(id)).perform(new androidx.test.espresso.ViewAction(){
            final androidx.test.espresso.ViewAction action=click();
            @Override public org.hamcrest.Matcher<View> getConstraints(){return action.getConstraints();}
            @Override public String getDescription(){return action.getDescription();}
            @Override public void perform(androidx.test.espresso.UiController controller,View view){
                timing.beforeCancelClick();
                action.perform(controller,view);
            }
        });
    }
    static void state(ActivityScenario<PrivateLibraryActivity> screen,PrivateLibrarySession.State value)throws Exception {
        final long wait=read(screen,s->s.item!=null && s.item.length()>16L*1024*1024)?600000:120000;
        await(()->read(screen,s->!s.busy && (s.state==value || s.state==PrivateLibrarySession.State.UNAVAILABLE)),wait,"Expected private content state "+value);
        assertEquals(read(screen,s->s.notice.toString()),value,read(screen,s->s.state));
        if(value==PrivateLibrarySession.State.LIVE)assertNotNull(read(screen,s->s.liveServers));
        awaitRowsBound(screen,"Rows bound for state "+value);
    }
    ActivityScenario<PrivateLibraryActivity> open()throws Exception {
        // Host build/install can outlast the guest screen timeout. Keep-screen-on
        // only applies after launch; it cannot wake an already sleeping display.
        for(String command:new String[]{"input keyevent KEYCODE_WAKEUP","wm dismiss-keyguard"}) {
            try(final var input=new android.os.ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command))) {final var bytes=new byte[256];while(input.read(bytes)!=-1){}}
        }
        assertTrue("Owned guest display is interactive",((android.os.PowerManager)context.getSystemService(android.content.Context.POWER_SERVICE)).isInteractive());
        final var result=ActivityScenario.launch(PrivateLibraryActivity.class);
        try {
        BoundedActivityAction.onActivity(result,a->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        state(result,PrivateLibrarySession.State.LIBRARY);
        await(()->read(result,s->!s.busy),10000,"Library owner ready");
        final var focused=new java.util.concurrent.atomic.AtomicBoolean();
        await(()->{BoundedActivityAction.onActivity(result,a->focused.set(a.hasWindowFocus()));return focused.get();},10000,"Original Activity owns window focus");return result;
        }catch(Exception|Error failed){try{BoundedActivityAction.onActivity(result,Activity::finish);result.close();}catch(Exception|Error close){failed.addSuppressed(close);}throw failed;}
    }
    String peer(String mode,String kind,int size,String code)throws Exception {
        final String nonce=UUID.randomUUID().toString().replace("-","");
        final var run=InstrumentationRegistry.getArguments().getString("purlLiveNonce");assertNotNull(run);assertTrue(run.matches("[a-f0-9]{32}"));
        final var request=new File(context.getCacheDir(),"live-request-"+run);final var response=new File(context.getCacheDir(),"live-response-"+nonce);
        assertFalse("No unrelated pending test peer",request.exists());ownedControls.add(request);ownedControls.add(response);
        final var json=new JSONObject().put("nonce",nonce).put("Mode",mode).put("Kind",kind).put("Size",size).put("Code",code);
        final var pending=new File(request.getPath()+".pending");ownedControls.add(pending);
        Files.writeString(pending.toPath(),json.toString(),StandardCharsets.UTF_8);Files.move(pending.toPath(),request.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);return nonce;
    }
    JSONObject response(String nonce,String field)throws Exception {
        final var file=new File(context.getCacheDir(),"live-response-"+nonce);final var result=new AtomicReference<JSONObject>();
        await(()->{if(!file.exists())return false;try{final var json=new JSONObject(Files.readString(file.toPath()));if(json.has(field)){result.set(json);return true;}
            assertFalse("Original synthetic peer retired before "+field+"; setup="+json.optString("setup_failure_kind","unrecorded")
                    +" sockets="+json.optInt("sockets",-1)+" closed="+json.optInt("closed",-1),json.optBoolean("done"));
        }catch(org.json.JSONException|java.io.IOException partial){}return false;},350000,"Original synthetic peer "+field);
        assertTrue(file.delete());
        if(field.equals("done"))assertPeerRetired(result.get());
        return result.get();
    }
    private static void enterCode(ActivityScenario<PrivateLibraryActivity> screen,String code)throws Exception {
        await(()->{
            final var ready=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(screen,a->{
                final RecyclerView rows=a.findViewById(R.id.library_rows);
                final var input=(EditText)find(rows,R.id.live_code);
                if(input!=null){
                    assertFalse(input.isSaveEnabled());
                    input.setText(code);
                    ready.set(true);
                }else if(rows!=null)rows.scrollToPosition(0);
            });
            return ready.get();
        },10000,"Live code field reachable");
    }
    static void start(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        tap(screen,R.id.live_consent);tap(screen,R.id.live_start);
        onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
    }
    private static void dismissWarning(ActivityScenario<PrivateLibraryActivity> screen,int title,boolean scrollToSecondCard,boolean inDialog)throws Exception {
        final var warning=androidx.test.espresso.matcher.ViewMatchers.withTagKey(R.id.library_warning_title,org.hamcrest.Matchers.is(title));
        final var reviewDialog=new AtomicReference<androidx.appcompat.app.AlertDialog>();
        final var reviewDecor=new AtomicReference<View>();
        if(inDialog){
            await(()->{
                final var ready=new java.util.concurrent.atomic.AtomicBoolean();
                BoundedActivityAction.onActivity(screen,a->{
                    final var dialog=confirmation(a);
                    if(dialog==null || !dialog.isShowing() || dialog.getWindow()==null)return;
                    final View decor=dialog.getWindow().getDecorView();
                    final View row=find(decor,R.id.library_warning_row);
                    if(row instanceof RecyclerView list && list.isShown() && list.getChildCount()>0
                            && decor.hasWindowFocus() && !decor.isLayoutRequested()
                            && !list.isLayoutRequested() && !list.hasPendingAdapterUpdates()){
                        reviewDialog.set(dialog);
                        reviewDecor.set(decor);
                        ready.set(true);
                    }
                });
                return ready.get();
            },10000,"Review dialog ready for warning: "+title);
            final var reviewRoot=org.hamcrest.Matchers.allOf(
                androidx.test.espresso.matcher.RootMatchers.isDialog(),
                androidx.test.espresso.matcher.RootMatchers.withDecorView(
                    org.hamcrest.Matchers.sameInstance(reviewDecor.get())));
            onView(withId(R.id.library_warning_row))
                .inRoot(reviewRoot)
                .perform(androidx.test.espresso.action.ViewActions.scrollTo());
            if(scrollToSecondCard)onView(withId(R.id.library_warning_row))
                .inRoot(reviewRoot)
                .perform(new androidx.test.espresso.ViewAction(){
                    @Override public org.hamcrest.Matcher<View> getConstraints(){
                        return androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(RecyclerView.class);
                    }
                    @Override public String getDescription(){return "bring the entire warning card into view";}
                    @Override public void perform(androidx.test.espresso.UiController controller,View list){
                        final var layout=(androidx.recyclerview.widget.LinearLayoutManager)((RecyclerView)list).getLayoutManager();
                        layout.scrollToPositionWithOffset(1,0);
                        controller.loopMainThreadUntilIdle();
                    }
                });
            // Let the dialog window finish its post-expansion WM resize animation before clicking:
            // Window.Callback diagnostics showed Espresso idle while the frame was still animating
            // (warning view rect y715-799, first tap DOWN y695 / UP y709; settled tap y756 passed).
            onView(withId(R.id.library_warning_row))
                .inRoot(reviewRoot)
                .perform(new androidx.test.espresso.ViewAction(){
                    @Override public org.hamcrest.Matcher<View> getConstraints(){
                        return androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(RecyclerView.class);
                    }
                    @Override public String getDescription(){return "wait for dialog window resize animation to settle";}
                    @Override public void perform(androidx.test.espresso.UiController controller,View view){
                        controller.loopMainThreadForAtLeast(500);
                    }
                });
            onView(warning).inRoot(reviewRoot).perform(click());
        }else{
            await(()->{
                final var shown=new java.util.concurrent.atomic.AtomicBoolean();
                BoundedActivityAction.onActivity(screen,a->{
                    final View card=findByTag(a.findViewById(R.id.library_rows),R.id.library_warning_title,title);
                    if(card!=null){
                        card.requestRectangleOnScreen(new android.graphics.Rect(0,0,card.getWidth(),card.getHeight()),true);
                        shown.set(card.isShown());
                    }
                });
                return shown.get();
            },10000,"Warning card reachable: "+title);
            onView(warning).perform(click());
        }
        final var activeWarning=new AtomicReference<androidx.appcompat.app.AlertDialog>();
        final var warningDecor=new AtomicReference<View>();
        await(()->{
            final var ready=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(screen,a->{
                final var dialog=warningDialog(a);
                if(dialog==null || !dialog.isShowing() || dialog.getWindow()==null)return;
                final View decor=dialog.getWindow().getDecorView();
                if(inDialog && (dialog==reviewDialog.get() || decor==reviewDecor.get()))return;
                final View dismiss=decor.findViewById(R.id.library_warning_dismiss_action);
                if(dismiss!=null && dismiss.isShown() && dismiss.isEnabled()
                        && decor.hasWindowFocus() && !decor.isLayoutRequested()
                        && !dismiss.isLayoutRequested()){
                    activeWarning.set(dialog);
                    warningDecor.set(decor);
                    ready.set(true);
                }
            });
            return ready.get();
        },10000,"Warning dialog ready with dismiss action: "+title);
        final var warningRoot=org.hamcrest.Matchers.allOf(
            androidx.test.espresso.matcher.RootMatchers.isDialog(),
            androidx.test.espresso.matcher.RootMatchers.withDecorView(org.hamcrest.Matchers.allOf(
                org.hamcrest.Matchers.sameInstance(warningDecor.get()),
                androidx.test.espresso.matcher.ViewMatchers.hasDescendant(withId(R.id.library_warning_dismiss_action)))));
        onView(withId(R.id.library_warning_dismiss_action))
            .inRoot(warningRoot).perform(click());
        await(()->{
            final var dismissed=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(screen,a->{
                if(warningDialog(a)!=null || activeWarning.get().isShowing())return;
                if(inDialog){
                    final var dialog=confirmation(a);
                    if(dialog!=reviewDialog.get() || !dialog.isShowing() || dialog.getWindow()==null)return;
                    final View decor=dialog.getWindow().getDecorView();
                    if(!decor.hasWindowFocus())return;
                    final View card=findByTag(decor,R.id.library_warning_title,title);
                    dismissed.set(card==null || !card.isShown());
                }else{
                    if(!a.hasWindowFocus())return;
                    final View card=findByTag(a.findViewById(R.id.library_rows),R.id.library_warning_title,title);
                    dismissed.set(card==null || !card.isShown());
                }
            });
            return dismissed.get();
        },10000,"Warning dialog dismissed: "+title);
    }
    private void receive(ActivityScenario<PrivateLibraryActivity> screen,String kind,int size,boolean tor,boolean delete)throws Exception {
        receive(screen,kind,size,tor,delete,false);
    }
    private void receive(ActivityScenario<PrivateLibraryActivity> screen,String kind,int size,boolean tor,boolean delete,boolean general)throws Exception {
        tap(screen,R.id.live_receive);
        state(screen,PrivateLibrarySession.State.LIVE);
        if(read(screen,s->s.liveFileOnly)!=general)tap(screen,general?R.id.live_file_only:R.id.live_mode_preview);
        assertTrue(read(screen,s->s.liveFileOnly==general));
        route(screen,tor); // Prepare the route before starting the synthetic sender's finite lifetime.
        final String nonce=peer("send",kind,size,"");final String code=response(nonce,"code").getString("code");
        enterCode(screen,code);
        if(!tor && !general && kind.equals("opaque") && size==16*1024*1024)beginProbe(screen,false);
        start(screen);
        await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Offer or explicit failure");
        assertFalse("Original inert offer is visible",read(screen,s->s.liveOffer.isEmpty()));
        if(!tor && !general && kind.equals("post")){
            await(()->{
                final var bound=new java.util.concurrent.atomic.AtomicBoolean();
                BoundedActivityAction.onActivity(screen,a->bound.set(!session(a).liveOffer.isEmpty()
                        && find(a.findViewById(R.id.library_rows),R.id.live_offer_not_scanned)!=null));
                return bound.get();
            },10000,"Incoming offer view bound");
            assertFalse("Offer Session details start collapsed",read(screen,s->s.offerDetailsOpen));
            BoundedActivityAction.onActivity(screen,a->{
                final View retained=find(a.findViewById(R.id.library_rows),R.id.live_offer_not_scanned);
                assertNotNull(retained);
                assertEquals(View.GONE,retained.getVisibility());
            });
            dismissWarning(screen,R.string.live_received_scan_title,false,false);
            BoundedActivityAction.onActivity(screen,a->{
                final TextView retained=(TextView)find(a.findViewById(R.id.library_rows),R.id.live_offer_not_scanned);
                assertNotNull(retained);
                assertEquals(View.VISIBLE,retained.getVisibility());
                assertEquals(DisplayBreaks.text(a.getString(R.string.live_received_scan_title)),retained.getText().toString());
            });
            assertFalse(read(screen,s->s.liveOfferDecided));
        }
        tap(screen,R.id.live_accept);
        final long[] lastDiagnostic={0};
        await(()->{
            final long now=SystemClock.uptimeMillis();
            if(now-lastDiagnostic[0]>=15000){lastDiagnostic[0]=now;android.util.Log.i("GeneralFileProbe",read(screen,s->"receive bytes="+s.liveProgress+" total="+s.liveTotal+" running="+s.liveRunning+" busy="+s.busy+" state="+s.state+" end="+s.liveEnd));}
            return read(screen,s->!s.liveRunning && !s.busy);
        },size>16*1024*1024?(tor?LARGE_TOR_WAIT_MS:600000):180000,"Original receive transport/storage retirement");
        final var expected=general?PrivateLibrarySession.State.OPAQUE:kind.startsWith("post")?PrivateLibrarySession.State.POST:kind.startsWith("raw")?PrivateLibrarySession.State.RAW:PrivateLibrarySession.State.OPAQUE;
        assertEquals(read(screen,s->s.notice.toString()),expected,read(screen,s->s.state));
        if(expected==PrivateLibrarySession.State.OPAQUE)assertOpaqueOrigin(screen,false);
        final var host=response(nonce,"done");assertTrue(host.optString("error"),host.getBoolean("ack"));assertPeerRetired(host);
        finishProbe();
        if(general)assertEquals(host.has("independent_peer")?"synthetic.bin":"unverified-file.bin",read(screen,s->s.liveFileName));
        assertEquals(host.getLong("length"),(long)read(screen,s->s.item.length()));
        assertEquals(host.getString("sha256"),crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest())));
        assertFalse(read(screen,s->s.kept));
        if(kind.equals("postmax") && !general) {
            assertEquals(6,(int)read(screen,s->s.description.records().size()));assertNotNull(read(screen,s->s.picture));
            BoundedActivityAction.onActivity(screen,a->{final RecyclerView rows=a.findViewById(R.id.library_rows);rows.scrollToPosition(0);});
            await(()->{final var present=new java.util.concurrent.atomic.AtomicBoolean();BoundedActivityAction.onActivity(screen,a->{final var v=find(a.findViewById(R.id.library_rows),R.id.library_image);present.set(v instanceof android.widget.ImageView && v.isShown());});return present.get();},10000,"First complete received image is displayed");
            BoundedActivityAction.onActivity(screen,a->{final var image=(android.widget.ImageView)find(a.findViewById(R.id.library_rows),R.id.library_image);final var bitmap=session(a).picture.bitmap;
                assertSame(bitmap,((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());assertEquals(1024,bitmap.getWidth());assertEquals(1020,bitmap.getHeight());
                final int expectedColor=android.graphics.Color.argb(255,12,34,56);assertEquals(expectedColor,bitmap.getPixel(0,0));assertEquals(expectedColor,bitmap.getPixel(1023,1019));});
        }
        if(delete){tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);}
    }
    private static void assertOpaqueOrigin(ActivityScenario<PrivateLibraryActivity> screen,boolean local)throws Exception {
        assertEquals(local,read(screen,s->s.localFile()));
        onView(withId(R.id.library_title)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                androidx.test.espresso.matcher.ViewMatchers.withText(local?R.string.live_local_file_ready:R.string.library_title_received)));
        BoundedActivityAction.onActivity(screen,a->((RecyclerView)a.findViewById(R.id.library_rows)).scrollToPosition(0));
        onView(org.hamcrest.Matchers.allOf(androidx.test.espresso.matcher.ViewMatchers.withText(local?R.string.live_local_file_ready:R.string.live_received_local_title),
                org.hamcrest.Matchers.not(withId(R.id.library_title))))
            .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
        onView(androidx.test.espresso.matcher.ViewMatchers.withText(local?R.string.live_received:R.string.live_local_file_ready))
            .check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
    }
    private void rejectNonDocumentFileResults(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        ordinaryProvider("reset");
        final var secret=new File(context.getCacheDir(),"p060-private-uri-"+UUID.randomUUID());
        Files.writeString(secret.toPath(),"synthetic private bytes",StandardCharsets.UTF_8);
        try {
            final long before=read(screen,s->s.status.pending());
            for(final var uri:new android.net.Uri[]{android.net.Uri.fromFile(secret),
                    android.net.Uri.parse(ArchiveTransferProvider.uri("generic-empty")+"?long="+"a".repeat(8192))}) {
                BoundedActivityAction.onActivity(screen,a->session(a).importFile(uri));
                assertFalse(read(screen,s->s.busy));assertEquals(PrivateLibrarySession.State.LIBRARY,read(screen,s->s.state));
                assertEquals(PrivateLibrarySession.Notice.PROVIDER,read(screen,s->s.notice));
                assertNull(read(screen,s->s.item));assertFalse(read(screen,s->s.liveRunning));assertTrue(read(screen,s->s.liveCode.isEmpty()));
                assertEquals(before,(long)read(screen,s->s.status.pending()));
                assertEquals(0,ordinaryProvider("status").getInt("queried"));assertEquals(0,ordinaryProvider("status").getInt("opened"));
            }
            assertEquals("synthetic private bytes",Files.readString(secret.toPath()));
        }finally{assertTrue(secret.delete());}
    }
    private static void beginLiveLimitSave(ActivityScenario<PrivateLibraryActivity> screen,int mib)throws Exception {
        if(!read(screen,s->s.transferSettingsOpen))tap(screen,R.id.live_transfer_settings);
        tap(screen,R.id.live_limit);
        onView(withId(R.id.live_limit_value)).perform(androidx.test.espresso.action.ViewActions.replaceText(Integer.toString(mib)),androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());
    }
    private void settingCommitPreservesPreparedFile(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        final long id=read(screen,s->s.item.id());final byte[] digest=read(screen,s->s.item.digest());
        final var field=crypto.crab.app.purl.live.LiveFileSettings.class.getDeclaredField("LOCK");field.setAccessible(true);final Object lock=field.get(null);
        final var held=new java.util.concurrent.CountDownLatch(1);final var release=new java.util.concurrent.CountDownLatch(1);
        final var failure=new AtomicReference<Throwable>();
        final var holder=new Thread(()->{try{synchronized(lock){held.countDown();assertTrue(release.await(60,java.util.concurrent.TimeUnit.SECONDS));}}catch(Throwable problem){failure.set(problem);}},"held-file-limit-commit");
        holder.setDaemon(true);holder.start();
        try {
            assertTrue(held.await(5,java.util.concurrent.TimeUnit.SECONDS));beginLiveLimitSave(screen,64);
            assertTrue(read(screen,s->s.busy && s.committing()));
            onView(withId(R.id.library_cancel)).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            androidx.test.espresso.Espresso.pressBack();
            assertTrue(read(screen,s->s.busy && s.committing()));assertFalse(read(screen,s->s.cancelling()));
            assertEquals(id,(long)read(screen,s->s.item.id()));assertArrayEquals(digest,read(screen,s->s.item.digest()));
            assertFalse(read(screen,s->s.liveRunning));
        }finally{release.countDown();holder.join(5000);}
        assertFalse(holder.isAlive());if(failure.get()!=null)throw new AssertionError(failure.get());
        state(screen,PrivateLibrarySession.State.LIVE);
        assertEquals(id,(long)read(screen,s->s.item.id()));assertArrayEquals(digest,read(screen,s->s.item.digest()));
        assertEquals(64,(int)read(screen,s->s.liveLimitMiB));assertEquals(64,crypto.crab.app.purl.live.LiveFileSettings.read(context));
        beginLiveLimitSave(screen,128);state(screen,PrivateLibrarySession.State.LIVE);
        assertEquals(128,(int)read(screen,s->s.liveLimitMiB));assertEquals(128,crypto.crab.app.purl.live.LiveFileSettings.read(context));
        tap(screen,R.id.live_back);
        await(()->read(screen,s->!s.transferSettingsOpen),10000,"Returned from Transfer settings");
        awaitRowsBound(screen,"Send setup bound after File limit commit");
    }
    private void setFileLimit(ActivityScenario<PrivateLibraryActivity> screen,int mib)throws Exception {
        tap(screen,R.id.library_send_kept);onView(withId(android.R.id.button3)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
        onView(withId(R.id.live_limit_value)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.replaceText(Integer.toString(mib)),androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
        onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());state(screen,PrivateLibrarySession.State.LIBRARY);
        assertEquals(mib,(int)read(screen,s->s.liveLimitMiB));assertEquals(mib,crypto.crab.app.purl.live.LiveFileSettings.read(context));assertFalse(read(screen,s->s.liveRunning));
    }
    static void assertPeerRetired(JSONObject result)throws Exception {
        assertEquals("A process observation is not a terminal transfer receipt",Boolean.TRUE,result.opt("done"));
        assertTrue("Terminal receipt requires an explicit Boolean ACK",result.opt("ack") instanceof Boolean);
        if(result.has("independent_peer")) {
            assertEquals("magic-wormhole 0.24.0",result.getString("independent_peer"));assertEquals(Boolean.TRUE,result.opt("process_exited"));
        }else {
            assertTrue("Admitted socket count must be nonnegative",result.getInt("sockets")>=0);
            assertEquals(result.getInt("sockets"),result.getInt("closed"));
        }
    }
    private void route(ActivityScenario<PrivateLibraryActivity> screen,boolean tor)throws Exception {
        final boolean change=read(screen,s->s.liveTor)!=tor;
        if(change || tor){
            tap(screen,R.id.live_transfer_settings);
            await(()->read(screen,s->s.transferSettingsOpen),10000,"Transfer settings open");
            awaitRowsBound(screen,"Transfer settings bound");
        }
        if(change){
            tap(screen,R.id.live_tor);
            await(()->read(screen,s->s.liveTor==tor),10000,"Transfer route toggled");
            awaitRowsBound(screen,"Transfer settings bound after route toggle");
        }
        if(tor) {
            final var controller=crypto.crab.app.purl.tor.TorController.get(context);
            tap(screen,R.id.live_start_tor);
            awaitTorSettled(screen,controller);
            final var first=controller.snapshot();
            if(first.state==crypto.crab.app.purl.tor.TorController.State.FAILED
                    && first.failure==crypto.crab.app.purl.tor.TorController.Failure.TIMEOUT) {
                // Match the existing isolated readiness probe: one visible Retry, never a hidden transfer replay.
                android.util.Log.i("P053NativeTorLiveCell","explicitRetryAfterTimeout; "+torFailureObservation(screen,controller,first));
                final var original=read(screen,s->s.item);final String input=read(screen,s->s.liveCode);
                final var backend=torField(controller,"backend");final var service=torField(backend,"service");
                assertFalse(read(screen,s->s.liveRunning));assertTrue(read(screen,s->s.liveOffer.isEmpty()));
                onView(withId(R.id.live_start_tor)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                        androidx.test.espresso.matcher.ViewMatchers.withText(R.string.tor_retry)));
                tap(screen,R.id.live_start_tor);awaitTorSettled(screen,controller);
                assertTrue(controller.snapshot().generation>first.generation);
                assertSame(backend,torField(controller,"backend"));
                if(service!=null)assertSame(service,torField(backend,"service"));
                assertSame(original,read(screen,s->s.item));assertEquals(input,read(screen,s->s.liveCode));
                assertFalse(read(screen,s->s.liveRunning));assertTrue(read(screen,s->s.liveOffer.isEmpty()));
            }
            final var snapshot=controller.snapshot();
            final String observation=snapshot.state==crypto.crab.app.purl.tor.TorController.State.READY?""
                    :"; "+torFailureObservation(screen,controller,snapshot);
            assertEquals("Actual native Tor readiness"+observation,crypto.crab.app.purl.tor.TorController.State.READY,snapshot.state);
        }
        if(change || tor){
            tap(screen,R.id.live_back);
            await(()->read(screen,s->!s.transferSettingsOpen),10000,"Left Transfer settings");
            awaitRowsBound(screen,"Setup rows bound after Transfer settings");
        }
    }

    static void awaitTorSettled(ActivityScenario<PrivateLibraryActivity> screen,
            crypto.crab.app.purl.tor.TorController controller)throws Exception {
        try {await(()->controller.snapshot().state!=crypto.crab.app.purl.tor.TorController.State.STARTING,110000,"Native Tor startup settled");}
        catch(AssertionError failure) {
            throw new AssertionError("Native Tor startup did not settle; "+torFailureObservation(screen,controller,controller.snapshot()),failure);
        }
    }

    /** Fixed local fields only; no new binding, control command, worker or readiness authority. */
    static String torFailureObservation(ActivityScenario<PrivateLibraryActivity> screen,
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
    static Object torField(Object owner,String name)throws ReflectiveOperationException {
        final var field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private void send(ActivityScenario<PrivateLibraryActivity> screen,boolean tor)throws Exception {
        final long length=read(screen,s->s.item.length());final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
        tap(screen,R.id.live_send);state(screen,PrivateLibrarySession.State.LIVE);route(screen,tor);
        if(tor)start(screen);
        else{
            tap(screen,R.id.live_consent);tap(screen,R.id.live_start);
            BoundedActivityAction.onActivity(screen,a->{
                final var dialog=confirmation(a);assertNotNull(dialog);assertTrue(dialog.isShowing());
                final View retained=find(dialog.getWindow().getDecorView(),R.id.live_review_file_scan_status);
                assertNotNull(retained);assertEquals(View.GONE,retained.getVisibility());
            });
            dismissWarning(screen,R.string.live_review_scan_title,
                read(screen,s->s.item.kind()==OwnedLibraryClient.Kind.RAW_PAGE),true);
            BoundedActivityAction.onActivity(screen,a->{
                final var dialog=confirmation(a);assertNotNull(dialog);assertTrue(dialog.isShowing());
                final TextView retained=(TextView)find(dialog.getWindow().getDecorView(),R.id.live_review_file_scan_status);
                assertNotNull(retained);assertEquals(View.VISIBLE,retained.getVisibility());
                assertEquals(DisplayBreaks.text(a.getString(R.string.live_review_scan_title)),retained.getText().toString());
            });
            assertFalse(read(screen,s->s.liveRunning));assertTrue(read(screen,s->s.liveCode.isEmpty()));
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
        }
        await(()->read(screen,s->!s.liveCode.isEmpty() || !s.liveRunning),60000,"Code or explicit failure");
        final String code=read(screen,s->s.liveCode);assertTrue("Six generated words",code.matches("[1-9][0-9]*(?:-[a-z]+){6}"));
        final var same=read(screen,s->s);screen.recreate();assertSame(same,read(screen,s->s));assertTrue("Rotation retains original private code",code.equals(read(screen,s->s.liveCode)));
        if(!tor){
            verifyWaitingExpiry(screen);
            await(()->{
                final var bound=new java.util.concurrent.atomic.AtomicBoolean();
                BoundedActivityAction.onActivity(screen,a->bound.set(find(a.findViewById(R.id.library_rows),R.id.live_code_share_guidance)!=null));
                return bound.get();
            },10000,"Send code-ready view bound");
            BoundedActivityAction.onActivity(screen,a->{
                final var owner=session(a);
                final View rows=a.findViewById(R.id.library_rows);
                final View guidance=find(rows,R.id.live_code_share_guidance);
                final View codeView=find(rows,R.id.live_code);
                final View detailsToggle=find(rows,R.id.live_code_ready_details);
                final View facts=find(rows,R.id.live_code_file_facts);
                assertOrdered(rows,"Send code-ready guide order",guidance,codeView,detailsToggle);
                assertNotNull(facts);
                assertFalse("Code-ready Session details start collapsed",owner.liveCodeDetailsExpanded);
                assertFalse("File facts hidden while collapsed",facts.isShown());
                assertTrue(detailsToggle.performClick());
                assertTrue("Code-ready Session details expanded",owner.liveCodeDetailsExpanded);
                assertTrue("File facts visible when expanded",facts.isShown());
                assertTrue(detailsToggle.performClick());
                assertFalse("Code-ready Session details collapsed again",owner.liveCodeDetailsExpanded);
                assertFalse("File facts hidden after collapse",facts.isShown());
            });
        }
        final String nonce=peer("receive","opaque",0,code);
        await(()->read(screen,s->!s.liveRunning && !s.busy),240000,"Original sender transport/storage retirement");
        assertEquals(read(screen,s->s.notice.toString()),PrivateLibrarySession.LiveEnd.ACK,read(screen,s->s.liveEnd));
        assertTrue(read(screen,s->s.liveCode.isEmpty()));final var host=response(nonce,"done");
        assertTrue(host.optString("error"),host.getBoolean("ack"));assertEquals(length,host.getLong("length"));assertEquals(digest,host.getString("sha256"));
        assertPeerRetired(host);tap(screen,R.id.live_back);
        await(()->read(screen,s->!s.busy && (s.state==PrivateLibrarySession.State.POST || s.state==PrivateLibrarySession.State.RAW)),30000,"Original review retained after ACK");
    }
    private static void verifyWaitingExpiry(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        await(()->!waitingExpiry(screen).isEmpty(),10000,"The Send expiry is visible before peer connection");
        final String initial=waitingExpiry(screen);
        await(()->{
            final String current=waitingExpiry(screen);
            return !current.isEmpty() && !initial.equals(current);
        },15000,"The original Send expiry updates while waiting for a peer");
    }
    private static String waitingExpiry(ActivityScenario<PrivateLibraryActivity> screen){
        final var result=new AtomicReference<>("");
        BoundedActivityAction.onActivity(screen,a->{
            final android.widget.TextView expiry=a.findViewById(R.id.live_expiry);
            if(expiry!=null && expiry.isShown())result.set(expiry.getText().toString());
        });
        return result.get();
    }
    private void decisionsAtPollBoundary(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        final var s=read(screen,value->value);
        for(final int decision:new int[]{2,3}) {
            final var polled=new java.util.concurrent.CountDownLatch(1);final var resume=new java.util.concurrent.CountDownLatch(1);
            final var action=new java.util.concurrent.atomic.AtomicInteger();final var failure=new AtomicReference<Throwable>();
            final var poll=new Thread(()->{try {assertEquals(4,s.nextLiveAction());polled.countDown();assertTrue(resume.await(5,java.util.concurrent.TimeUnit.SECONDS));action.set(s.nextLiveAction());}catch(Throwable t){failure.set(t);}},"poll-decision-regression");
            try {
                BoundedActivityAction.onActivity(screen,a->{
                    // decideLive redraws the active operation. Use the actual Receive owner and
                    // its Library return path, then simulate only an inert zero-byte offer.
                    assertSame(s,session(a));
                    assertEquals(PrivateLibrarySession.State.LIBRARY,s.state);
                    assertFalse(s.busy || s.liveRunning);
                    s.openLive(true);
                });
                state(screen,PrivateLibrarySession.State.LIVE);
                BoundedActivityAction.onActivity(screen,a->{
                    assertSame(s,session(a));
                    assertEquals(PrivateLibrarySession.State.LIVE,s.state);
                    assertTrue(s.liveReceive);
                    assertEquals(0L,s.liveTotal);
                    assertFalse(s.busy || s.liveRunning);
                    s.busy=s.liveRunning=true;
                    s.liveOffer="synthetic inert offer";
                    s.liveOfferDecided=s.liveCancel=false;
                    s.liveDecision.set(0);
                });
                poll.start();
                assertTrue(polled.await(5,java.util.concurrent.TimeUnit.SECONDS));
                BoundedActivityAction.onActivity(screen,a->s.decideLive(decision));resume.countDown();poll.join(5000);
                assertFalse(poll.isAlive());if(failure.get()!=null)throw new AssertionError(failure.get());assertEquals(decision,action.get());assertEquals(4,s.nextLiveAction());
                // The other ordering: the tap precedes consumption. Duplicate taps cannot replay it.
                BoundedActivityAction.onActivity(screen,a->{s.liveOffer="synthetic inert offer";s.liveOfferDecided=false;s.decideLive(decision);s.decideLive(decision);});
                assertEquals(decision,s.nextLiveAction());assertEquals(4,s.nextLiveAction());
                BoundedActivityAction.onActivity(screen,a->{s.liveOffer="synthetic inert offer";s.liveOfferDecided=false;s.decideLive(decision);s.liveCancel=true;});
                assertEquals(5,s.nextLiveAction());assertEquals(0,s.liveDecision.get());
            }finally {
                resume.countDown();
                try{poll.join(5000);}
                finally{
                    BoundedActivityAction.onActivity(screen,a->{
                        s.busy=s.liveRunning=s.liveCancel=s.liveOfferDecided=false;
                        s.liveDecision.set(0);
                        s.liveEnd=PrivateLibrarySession.LiveEnd.NONE;
                        s.leaveLive();
                        assertEquals(PrivateLibrarySession.State.LIBRARY,s.state);
                        assertTrue(s.liveOffer.isEmpty());
                        assertNull(s.item);
                    });
                }
            }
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
    private static androidx.appcompat.app.AlertDialog confirmation(PrivateLibraryActivity activity) {
        try {
            final var field=PrivateLibraryActivity.class.getDeclaredField("confirmation");
            field.setAccessible(true);
            return (androidx.appcompat.app.AlertDialog)field.get(activity);
        } catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }
    private static androidx.appcompat.app.AlertDialog warningDialog(PrivateLibraryActivity activity) {
        try {
            final var field=PrivateLibraryActivity.class.getDeclaredField("warningDialog");
            field.setAccessible(true);
            return (androidx.appcompat.app.AlertDialog)field.get(activity);
        } catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }

    private static void clickVisible(int id) {
        onView(org.hamcrest.Matchers.allOf(withId(id),
                androidx.test.espresso.matcher.ViewMatchers.isDisplayed())).perform(click());
    }

    /** Exercise the stopped owner, not the fresh-Activity transfer path. */
    @Test public void homeMenuReusesLibraryAfterCleanWithoutStartingTransfer()throws Exception {
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        try(final var home=ActivityScenario.launch(crypto.crab.app.purl.ui.MainActivity.class)){
            final var monitor=instrumentation.addMonitor(PrivateLibraryActivity.class.getName(),null,false);
            try {
                clickVisible(R.id.nav_library);
                final var original=(PrivateLibraryActivity)instrumentation.waitForMonitorWithTimeout(monitor,15000);
                assertNotNull(original);
                try {
                    final var initial=new AtomicReference<PrivateLibrarySession>();
                    await(()->{
                        instrumentation.runOnMainSync(()->{
                            if(session(original)!=null && !session(original).busy && original.hasWindowFocus())
                                initial.set(session(original));
                        });
                        return initial.get()!=null;
                    },15000,"Original Library ready");
                    final int[] targets={R.id.private_library,R.id.library_send_kept,R.id.live_receive,R.id.library_send_kept};
                    for(int step=0;step<targets.length;step++){
                        final int target=targets[step];
                        final boolean returningToReceive=step==targets.length-1;
                        final String action=context.getResources().getResourceEntryName(target)+(returningToReceive?" during Receive":"");
                        final var focused=new java.util.concurrent.atomic.AtomicBoolean();
                        await(()->{
                            instrumentation.runOnMainSync(()->focused.set(original.hasWindowFocus()
                                    && confirmation(original)==null && !session(original).busy));
                            return focused.get();
                        },15000,"Library ready for Clean before "+action);
                        BoundedActivityAction.onMain(()->{
                            assertTrue("Library focused before "+action,original.hasWindowFocus());
                            assertNull(confirmation(original));
                            final View phone=original.findViewById(R.id.library_phone_navigation);
                            final View navigation=phone.isShown()?phone:original.findViewById(R.id.library_wide_navigation);
                            final View clean=navigation.findViewById(R.id.nav_clean);
                            assertNotNull("Clean present before "+action,clean);
                            assertTrue("Clean visible before "+action,clean.isShown() && clean.getGlobalVisibleRect(new android.graphics.Rect()));
                            assertTrue("Clean enabled before "+action,clean.isEnabled());
                            assertTrue("Clean activated before "+action,clean.performClick());
                        },5000);
                        await(()->home.getState()==androidx.lifecycle.Lifecycle.State.RESUMED,15000,"Home resumed before "+action);
                        BoundedActivityAction.onActivity(home,a->{
                            assertTrue(a.findViewById(R.id.home_overflow).performClick());
                            try {
                                final var field=a.getClass().getDeclaredField("choice");
                                field.setAccessible(true);
                                final var menu=(android.app.Dialog)field.get(a);
                                assertTrue(menu.isShowing());
                                if(target!=R.id.private_library)assertTrue(menu.findViewById(R.id.live_receive).performClick());
                                final var destination=(android.app.Dialog)field.get(a);
                                assertTrue(destination.isShowing());
                                assertTrue(destination.findViewById(target).performClick());
                            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                        });
                        final var ready=new java.util.concurrent.atomic.AtomicBoolean();
                        await(()->{
                            instrumentation.runOnMainSync(()->{
                                final var owner=session(original);
                                assertSame(initial.get(),owner);
                                assertFalse(owner.liveRunning || owner.liveConsent || owner.picker);
                                if(owner.busy)return;
                                if(returningToReceive){
                                    ready.set(original.hasWindowFocus() && confirmation(original)==null
                                            && owner.state==PrivateLibrarySession.State.LIVE && owner.liveReceive
                                            && owner.liveCode.isEmpty() && original.findViewById(R.id.live_code)!=null
                                            && containsText(original.getWindow().getDecorView(),original.getString(R.string.live_return_busy)));
                                }else if(target==R.id.library_send_kept){
                                    final var dialog=confirmation(original);
                                    ready.set(dialog!=null && dialog.isShowing() && dialog.getWindow().getDecorView().hasWindowFocus()
                                            && owner.state==PrivateLibrarySession.State.LIBRARY);
                                }else if(target==R.id.live_receive){
                                    ready.set(original.hasWindowFocus() && owner.state==PrivateLibrarySession.State.LIVE
                                            && owner.liveReceive && owner.liveCode.isEmpty() && original.findViewById(R.id.live_code)!=null);
                                }else ready.set(original.hasWindowFocus() && owner.state==PrivateLibrarySession.State.LIBRARY);
                            });
                            return ready.get();
                        },15000,"Existing Library did not receive Home action "+action);
                        if(target==R.id.library_send_kept && !returningToReceive)androidx.test.espresso.Espresso.pressBack();
                    }
                    androidx.test.espresso.Espresso.pressBack();
                    await(()->home.getState()==androidx.lifecycle.Lifecycle.State.RESUMED,10000,"Receive returns to Home");
                }finally{instrumentation.runOnMainSync(original::finish);}
            }finally{instrumentation.removeMonitor(monitor);}
        }
    }

    @Test public void overLimitAdviceChangesOnlyAtTheMaximum()throws Exception {
        try(final var screen=open(); final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            // Drain the opening refresh before seeding synthetic warning values.
            executor(read(screen,s->s),"limitIo").submit(()->{}).get(5,TimeUnit.SECONDS);
            final int maximum=crypto.crab.app.purl.live.LiveFilePolicy.MAX_MIB;
            for(int limit:new int[]{maximum-1,maximum}){
                BoundedActivityAction.onActivity(screen,a->{
                    final var owner=session(a);
                    owner.fileLimitNoticeMiB=limit;
                    owner.notice=PrivateLibrarySession.Notice.FILE_LIMIT;
                    redraw(owner);
                });
                BoundedActivityAction.onActivity(screen,a->((RecyclerView)a.findViewById(R.id.library_warning_row)).scrollToPosition(1));
                onView(androidx.test.espresso.matcher.ViewMatchers.withTagKey(R.id.library_warning_title,
                        org.hamcrest.Matchers.is(R.string.library_warning_file_limit_title))).perform(click());
                final int message=limit==maximum?R.string.live_maximum_error:R.string.live_file_limit_error;
                onView(withId(R.id.library_warning_message)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                        androidx.test.espresso.matcher.ViewMatchers.withText(DisplayBreaks.text(context.getString(message,limit)))));
                onView(withId(R.id.library_warning_close_action)).perform(click());
            }
        }
    }

    @Test public void homeTransferSendStopsAtSourceChoice() throws Exception {
        homeTransfer(true);
    }

    @Test public void homeTransferReceiveStopsAtEmptySetup() throws Exception {
        homeTransfer(false);
    }

    private void homeTransfer(boolean send) throws Exception {
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        try(final var home=ActivityScenario.launch(crypto.crab.app.purl.ui.MainActivity.class)){
            final var monitor=instrumentation.addMonitor(PrivateLibraryActivity.class.getName(),null,false);
            try {
                BoundedActivityAction.onActivity(home,activity->{
                    final var menu=activity.findViewById(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity)
                            ?R.id.home_tools:R.id.home_overflow);
                    assertTrue(menu.performClick());
                    try {
                        final var choice=activity.getClass().getDeclaredField("choice");
                        choice.setAccessible(true);
                        final var tools=(android.app.Dialog)choice.get(activity);
                        assertNotNull(tools.findViewById(R.id.private_library));
                        assertTrue(tools.findViewById(R.id.live_receive).performClick());
                        final var directions=(android.app.Dialog)choice.get(activity);
                        assertNotSame(tools,directions);
                        assertTrue(directions.isShowing());
                        assertFalse(directions.findViewById(R.id.live_later).isEnabled());
                        assertEquals(0,monitor.getHits());
                        assertTrue(directions.findViewById(send?R.id.library_send_kept:R.id.live_receive).performClick());
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });
                final var library=(PrivateLibraryActivity)instrumentation.waitForMonitorWithTimeout(monitor,10000);
                assertNotNull(library);
                try {
                    await(()->{
                        final var ready=new java.util.concurrent.FutureTask<Boolean>(()->{
                            final var owner=session(library);
                            assertNotNull(owner);
                            assertFalse(owner.liveRunning || owner.liveConsent || owner.picker);
                            if(owner.busy)return false;
                            if(send){
                                assertEquals(PrivateLibrarySession.State.LIBRARY,owner.state);
                                final var dialog=confirmation(library);
                                if(dialog==null || !dialog.isShowing())return false;
                                assertEquals(library.getString(R.string.live_choose_file),
                                        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().toString());
                            }else{
                                assertEquals(PrivateLibrarySession.State.LIVE,owner.state);
                                assertEquals(PrivateLibrarySession.LiveOpening.NONE,owner.liveOpening);
                                assertNotNull(owner.liveServers);
                                assertTrue(owner.liveReceive);
                                assertTrue(owner.liveCode.isEmpty());
                                if(library.findViewById(R.id.live_code)==null
                                        || library.findViewById(R.id.live_receive_guide)==null
                                        || library.findViewById(R.id.live_transfer_settings)==null)return false;
                                assertEquals(library.getString(R.string.live_entry_receive),
                                        ((TextView)library.findViewById(R.id.library_title)).getText().toString());
                            }
                            return true;
                        });
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(ready);
                        return ready.get(5,java.util.concurrent.TimeUnit.SECONDS);
                    },30000,"Home transfer setup");
                }finally{instrumentation.runOnMainSync(library::finish);}
            }finally{instrumentation.removeMonitor(monitor);}
        }
    }

    private static void redraw(PrivateLibrarySession owner){
        try{
            final var notify=PrivateLibrarySession.class.getDeclaredMethod("notifyUi");
            notify.setAccessible(true);
            notify.invoke(owner);
        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }

    /** Exercise the real renderer with inert readings. No worker, peer or transfer is started. */
    private static void stableReadings(ActivityScenario<PrivateLibraryActivity> screen,boolean receive)throws Exception{
        final var owner=read(screen,s->s);
        final var maximum=PrivateLibrarySession.class.getDeclaredField("activeReceiveMaximum");
        maximum.setAccessible(true);
        final long oldMaximum=read(screen,s->{
            try{return maximum.getLong(s);}catch(IllegalAccessException error){throw new AssertionError(error);}
        });
        final long total=read(screen,s->s.liveTotal);
        final long wall=SystemClock.elapsedRealtime()+240000;
        final boolean wasOpen=read(screen,s->s.offerDetailsOpen);
        try{
            BoundedActivityAction.onActivity(screen,a->{
                assertSame(owner,session(a));
                if(receive)try{maximum.setLong(owner,owner.receiveMaximum());}
                catch(IllegalAccessException error){throw new AssertionError(error);}
                assertEquals(receive,owner.liveReceive);
                assertEquals(PrivateLibrarySession.State.LIVE,owner.state);
                assertFalse(owner.busy || owner.liveRunning || owner.liveConsent);
                owner.liveRunning=owner.busy=true;
                owner.offerDetailsOpen=owner.liveCodeDetailsExpanded=false;
                owner.liveAbsoluteDeadline=wall;
                owner.liveDeadline=receive?wall-190000:wall;
                if(receive){owner.liveOffer="inert.bin";owner.liveTotal=1048576;}
                else owner.liveProgress=1000;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen,"Stable readings initial surface bound");
            if(receive){
                checkTick(screen,true);
                BoundedActivityAction.onActivity(screen,a->{
                    final var stale=a.findViewById(R.id.live_accept);
                    owner.liveOfferDecided=true;
                    owner.liveCodeDetailsExpanded=false;
                    owner.liveOffer="";
                    owner.liveDeadline=wall;
                    owner.liveProgress=1000;
                    redraw(owner);
                    stale.performClick();
                    assertEquals(0,owner.liveDecision.get());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                awaitRowsBound(screen,"Stable readings receiving surface bound");
            }
            checkTick(screen,false);
        }finally{
            BoundedActivityAction.onActivity(screen,a->{
                try{maximum.setLong(owner,oldMaximum);}
                catch(IllegalAccessException error){throw new AssertionError(error);}
                owner.liveRunning=owner.busy=owner.liveOfferDecided=owner.liveCodeDetailsExpanded=false;
                owner.offerDetailsOpen=wasOpen;
                owner.liveOffer="";
                owner.liveProgress=owner.liveDeadline=owner.liveAbsoluteDeadline=0;
                owner.liveTotal=total;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen,"Setup rows restored after stable readings");
        }
    }

    /** The disclosure can change row height, and keyboard navigation can scroll over multiple frames. */
    private static void settledTick(ActivityScenario<PrivateLibraryActivity> screen,View cancel,
                                    boolean requireFocus,String phase)throws Exception{
        final var last=new java.util.concurrent.atomic.AtomicInteger(Integer.MIN_VALUE);
        final var settled=new java.util.concurrent.atomic.AtomicBoolean();
        await(()->{
            BoundedActivityAction.onActivity(screen,a->{
                final RecyclerView list=a.findViewById(R.id.library_rows);
                final var row=list.getChildAt(0);
                assertSame(phase,cancel,a.findViewById(R.id.library_cancel));
                final boolean ready=a.hasWindowFocus() && row!=null && !list.isLayoutRequested()
                    && !list.hasPendingAdapterUpdates() && list.getScrollState()==RecyclerView.SCROLL_STATE_IDLE
                    && !cancel.isLayoutRequested() && cancel.isAttachedToWindow()
                    && (!requireFocus || !cancel.isInTouchMode() && cancel.isFocused()
                        && a.getCurrentFocus()==cancel && cancel.getGlobalVisibleRect(new android.graphics.Rect()));
                final int top=ready?row.getTop():Integer.MIN_VALUE;
                settled.set(last.getAndSet(top)==top && ready);
            });
            return settled.get();
        },5000,phase);
    }

    private static void checkTick(ActivityScenario<PrivateLibraryActivity> screen,boolean offer)throws Exception{
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var initialTouch=new java.util.concurrent.atomic.AtomicBoolean();
        BoundedActivityAction.onActivity(screen,a->initialTouch.set(a.findViewById(R.id.library_rows).isInTouchMode()));
        try{keyboardTick(screen,offer);}
        finally{instrumentation.setInTouchMode(initialTouch.get());}
    }

    private static void keyboardTick(ActivityScenario<PrivateLibraryActivity> screen,boolean offer)throws Exception{
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var focused=new AtomicReference<View>();
        final var original=new AtomicReference<RecyclerView.Adapter<?>>();
        final var accept=new AtomicReference<View>();
        final var decline=new AtomicReference<View>();
        final var offset=new java.util.concurrent.atomic.AtomicInteger();
        BoundedActivityAction.onActivity(screen,a->{
            final var owner=session(a);
            final RecyclerView list=a.findViewById(R.id.library_rows);
            original.set(list.getAdapter());
            if(offer){
                accept.set(a.findViewById(R.id.live_accept));
                decline.set(a.findViewById(R.id.live_decline));
                assertTrue(accept.get().isEnabled() && decline.get().isEnabled());
                assertFalse("Offer Session details start collapsed",owner.offerDetailsOpen);
                assertTrue(a.findViewById(R.id.live_offer_session_details).performClick());
                assertTrue("Offer Session details expanded on toggle",owner.offerDetailsOpen);
            }else{
                assertFalse("Active transfer Session details start collapsed",owner.liveCodeDetailsExpanded);
                assertTrue(a.findViewById(R.id.live_code_ready_details).performClick());
                assertTrue("Active transfer Session details expanded on toggle",owner.liveCodeDetailsExpanded);
            }
            focused.set(a.findViewById(R.id.library_cancel));
            assertNotNull(focused.get());
        });
        final var cancel=focused.get();
        settledTick(screen,cancel,false,"Disclosure layout settled");
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
        final var keyboard=new java.util.concurrent.atomic.AtomicBoolean();
        await(()->{
            BoundedActivityAction.onActivity(screen,a->keyboard.set(a.hasWindowFocus() && !cancel.isInTouchMode()));
            return keyboard.get();
        },5000,"Tab left touch mode");
        settledTick(screen,cancel,false,"Keyboard navigation settled");
        BoundedActivityAction.onActivity(screen,a->{
            final RecyclerView list=a.findViewById(R.id.library_rows);
            if(list.canScrollVertically(1))list.scrollBy(0,12);
            cancel.requestRectangleOnScreen(new android.graphics.Rect(0,0,cancel.getWidth(),cancel.getHeight()),true);
        });
        settledTick(screen,cancel,false,"Cancel scrolled into position");
        BoundedActivityAction.onActivity(screen,a->{
            assertFalse(cancel.isInTouchMode());
            assertTrue("Cancel accepts keyboard focus",cancel.requestFocus());
        });
        settledTick(screen,cancel,true,"Cancel owns settled keyboard focus before tick");
        BoundedActivityAction.onActivity(screen,a->{
            final RecyclerView list=a.findViewById(R.id.library_rows);
            assertSame(original.get(),list.getAdapter());
            assertSame(cancel,a.getCurrentFocus());
            offset.set(list.getChildAt(0).getTop());
            final var owner=session(a);
            assertTrue(focused.get().hasFocus());
            final TextView clock=a.findViewById(R.id.live_expiry);
            final String before=offer?clock.getText().toString():"";
            owner.liveDeadline-=10000;
            if(!offer)owner.liveProgress=2000;
            redraw(owner);
            assertSame(cancel,a.getCurrentFocus());
            if(offer){
                assertSame(clock,a.findViewById(R.id.live_expiry));
                assertNotEquals(before,clock.getText().toString());
            }else assertTrue(containsText(list,DisplayBreaks.text(a.getString(R.string.live_progress,2000L,owner.liveTotal))));
        });
        settledTick(screen,cancel,true,"Same Cancel owns keyboard focus after tick");
        BoundedActivityAction.onActivity(screen,a->{
            final RecyclerView list=a.findViewById(R.id.library_rows);
            assertSame(cancel,a.getCurrentFocus());
            assertSame(original.get(),list.getAdapter());
            assertSame(focused.get(),a.findViewById(R.id.library_cancel));
            assertTrue(focused.get().hasFocus() && focused.get().isEnabled());
            assertEquals(offset.get(),list.getChildAt(0).getTop());
            if(offer){
                assertSame(accept.get(),a.findViewById(R.id.live_accept));
                assertSame(decline.get(),a.findViewById(R.id.live_decline));
                assertTrue(session(a).offerDetailsOpen);
            }else assertTrue(session(a).liveCodeDetailsExpanded);
        });
    }

    /** Dedicated large-text entry, separate from the full Guide and file-limit regressions. */
    void isolatedTick(boolean receive,boolean zorro)throws Exception{
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            if(receive)tap(screen,R.id.live_receive);
            else chooseFile(screen,"generic-limit-edge");
            state(screen,PrivateLibrarySession.State.LIVE);
            route(screen,false);
            BoundedActivityAction.onActivity(screen,a->{
                assertEquals(zorro,crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a));
                assertEquals(2.0f,a.getResources().getConfiguration().fontScale,0.001f);
                if(!receive)assertEquals(1024L*1024+1,session(a).item.length());
            });
            stableReadings(screen,receive);
        }
    }

    @Test public void receiveGuideFollowsCodeAndConsentWithoutActingForTheUser()throws Exception {
        final String words="-adroitness-aardvark-adviser-absurd-aftermath-accrue";
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            tap(screen,R.id.live_receive);
            state(screen,PrivateLibrarySession.State.LIVE);
            route(screen,false);
            stableReadings(screen,true);
            BoundedActivityAction.onActivity(screen,a->{
                final var owner=session(a);
                final long generation=owner.actionGeneration();
                final View rows=a.findViewById(R.id.library_rows);
                final TextView guide=a.findViewById(R.id.live_receive_guide);
                final EditText code=a.findViewById(R.id.live_code);
                final android.widget.RadioButton preview=a.findViewById(R.id.live_mode_preview);
                final android.widget.RadioButton file=a.findViewById(R.id.live_file_only);
                final View settings=a.findViewById(R.id.live_transfer_settings);
                final android.widget.CheckBox consent=a.findViewById(R.id.live_consent);
                final TextView review=a.findViewById(R.id.live_start);
                final View later=a.findViewById(R.id.live_later);
                final TextView back=a.findViewById(R.id.live_back);
                final boolean zorro=crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a);
                final String prefix=zorro?"":a.getString(R.string.live_receive_next_label)+" · ";
                assertOrdered(rows,"Receive setup guide order",
                        guide,code,preview,file,settings,consent,review,later,back);
                assertEquals(a.getString(R.string.live_entry_receive),
                        ((TextView)a.findViewById(R.id.library_title)).getText().toString());
                assertEquals(DisplayBreaks.text(a.getString(R.string.live_review_connection)),review.getText().toString());
                assertFalse(later.isEnabled());
                assertEquals(DisplayBreaks.text(a.getString(R.string.close)),back.getText().toString());
                final boolean exploring=a.getSystemService(android.view.accessibility.AccessibilityManager.class)
                        .isTouchExplorationEnabled();
                final String enter=a.getString(R.string.live_receive_enter_code);
                final String check=a.getString(R.string.live_receive_check_guide);
                final String ready=a.getString(R.string.live_receive_review_guide);
                assertEquals(prefix+enter,guide.getText().toString());
                guide.performClick();
                assertTrue((exploring?code.isAccessibilityFocused():code.hasFocus()));
                final var box=code.getParent().getParent() instanceof com.google.android.material.textfield.TextInputLayout layout?layout:null;
                final int normalStroke=box==null?0:box.getBoxStrokeColor();
                code.setText("27"+words+"x");
                if(box!=null)assertEquals(a.getColor(R.color.live_receive_code_error),box.getBoxStrokeColor());
                assertTrue(containsText(rows,a.getString(R.string.live_code_words)));
                assertFalse(consent.isEnabled() || review.isEnabled());
                code.append("y");
                if(box!=null)assertEquals(normalStroke,box.getBoxStrokeColor());
                assertTrue(containsText(rows,a.getString(R.string.live_code_format)));
                code.setText("27-adroitness-aardvark");
                assertEquals(prefix+enter,guide.getText().toString());
                code.setText("27"+words);
                assertTrue((exploring?code.isAccessibilityFocused():code.hasFocus()));
                assertEquals(prefix+check,guide.getText().toString());
                file.performClick();
                guide.performClick();
                assertTrue((exploring?file.isAccessibilityFocused():file.hasFocus()) && file.isChecked() && owner.liveFileOnly);
                assertFalse(consent.isChecked() || review.isEnabled());
                consent.performClick();
                assertEquals(prefix+ready,guide.getText().toString());
                assertTrue(review.isEnabled());
                guide.performClick();
                assertTrue((exploring?review.isAccessibilityFocused():review.hasFocus()) && consent.isChecked());
                assertNull(confirmation(a));
                consent.performClick();
                assertEquals(prefix+check,guide.getText().toString());
                assertFalse(review.isEnabled());
                consent.performClick();
                code.setText("28"+words);
                assertEquals(prefix+check,guide.getText().toString());
                assertFalse(consent.isChecked() || review.isEnabled());
                code.setText("28");
                assertEquals(prefix+enter,guide.getText().toString());
                assertTrue(file.isChecked() && owner.liveFileOnly);
                assertEquals(generation,owner.actionGeneration());
                assertFalse(owner.liveRunning || owner.busy || owner.liveConsent);
                assertNull(confirmation(a));
                code.setText("27"+words);
            });
            // Transfer settings round-trip preserves draft code, mode and top guide placement.
            tap(screen,R.id.live_transfer_settings);
            await(()->read(screen,s->s.transferSettingsOpen),10000,"Receive Transfer settings open");
            awaitRowsBound(screen,"Receive Transfer settings bound");
            BoundedActivityAction.onActivity(screen,a->{
                final View rows=a.findViewById(R.id.library_rows);
                assertEquals(a.getString(R.string.live_transfer_settings),
                        ((TextView)a.findViewById(R.id.library_title)).getText().toString());
                assertNull(find(rows,R.id.live_receive_guide));
                assertNull(find(rows,R.id.live_code));
                final TextView back=(TextView)find(rows,R.id.live_back);
                assertOrdered(rows,"Receive Transfer settings order",
                        find(rows,R.id.live_route_line),find(rows,R.id.live_tor),
                        find(rows,R.id.live_servers_open),find(rows,R.id.live_limit),
                        find(rows,R.id.library_preview_storage_details),back);
                assertEquals(DisplayBreaks.text(a.getString(R.string.back)),back.getText().toString());
            });
            tap(screen,R.id.live_back);
            await(()->read(screen,s->!s.transferSettingsOpen),10000,"Returned to Receive setup");
            awaitRowsBound(screen,"Receive setup rebound after Transfer settings");
            BoundedActivityAction.onActivity(screen,a->{
                final var owner=session(a);
                final View rows=a.findViewById(R.id.library_rows);
                final boolean zorro=crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a);
                final String prefix=zorro?"":a.getString(R.string.live_receive_next_label)+" · ";
                assertEquals("27"+words,owner.liveCode);
                assertTrue(owner.liveFileOnly);
                assertEquals(prefix+a.getString(R.string.live_receive_check_guide),
                        ((TextView)find(rows,R.id.live_receive_guide)).getText().toString());
                assertOrdered(rows,"Receive setup restored order",
                        find(rows,R.id.live_receive_guide),find(rows,R.id.live_code),
                        find(rows,R.id.live_transfer_settings),find(rows,R.id.live_start));
            });
        }
    }

    @Test public void receiveCodeWrapsAtSeparatorsWithoutChangingEditableSelection()throws Exception {
        final String draft="27-adroitness-aardvark-adviser-absurd-aftermath-accruex";
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            tap(screen,R.id.live_receive);
            state(screen,PrivateLibrarySession.State.LIVE);
            route(screen,false);
            BoundedActivityAction.onActivity(screen,a->{
                final EditText input=a.findViewById(R.id.live_code);
                input.setText(draft);
                final var value=input.getText();
                assertEquals(draft,value.toString());
                assertEquals(draft,session(a).liveCode);
                final var paint=new android.text.TextPaint(input.getPaint());
                paint.setTextSize(2*16*a.getResources().getDisplayMetrics().density);
                for(String sample:new String[]{"27-adroitness-aardvark-advi","-adviser-absurd-afterm"}){
                    final int width=(int)Math.ceil(paint.measureText(sample));
                    final var layout=android.text.StaticLayout.Builder.obtain(value,0,value.length(),paint,width)
                            .setBreakStrategy(input.getBreakStrategy())
                            .setHyphenationFrequency(input.getHyphenationFrequency()).build();
                    assertTrue(layout.getLineCount()>1);
                    for(int i=1;i<layout.getLineCount();i++){
                        final int at=layout.getLineStart(i);
                        assertTrue("Break inside a code word",value.charAt(at-1)=='-' || value.charAt(at)=='-');
                    }
                }
                final int from=draft.indexOf("viser"),to=draft.indexOf("surd");
                input.setSelection(from,to);
                assertEquals("viser-ab",value.subSequence(input.getSelectionStart(),input.getSelectionEnd()).toString());
                value.delete(value.length()-1,value.length());
                assertSame(value,input.getText());
                assertEquals(from,input.getSelectionStart());
                assertEquals(to,input.getSelectionEnd());
                assertEquals(draft.substring(0,draft.length()-1),session(a).liveCode);
                assertFalse(session(a).liveConsent || session(a).liveRunning);
            });
        }
    }

    @Test public void receiveCodeRefusalAndReplacementInvalidateReviewBeforeAdmission()throws Exception {
        final String words="-adroitness-aardvark-adviser-absurd-aftermath-accrue";
        final String first="7"+words,second="8"+words;
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            tap(screen,R.id.live_receive);
            state(screen,PrivateLibrarySession.State.LIVE);
            route(screen,false);
            BoundedActivityAction.onActivity(screen,a->{
                final var owner=session(a);
                final var input=(EditText)a.findViewById(R.id.live_code);
                final var consent=(android.widget.CheckBox)a.findViewById(R.id.live_consent);
                final var review=a.findViewById(R.id.live_start);
                final long generation=owner.actionGeneration();
                final android.widget.RadioButton file=a.findViewById(R.id.live_file_only);
                final android.widget.RadioButton preview=a.findViewById(R.id.live_mode_preview);
                file.performClick();
                assertTrue(file.isChecked() && !preview.isChecked() && owner.liveFileOnly);
                file.performClick();
                assertTrue(file.isChecked() && owner.liveFileOnly);
                preview.performClick();
                assertTrue(preview.isChecked() && !file.isChecked() && !owner.liveFileOnly);
                assertFalse(owner.liveRunning || owner.busy || owner.liveConsent);
                assertNull(confirmation(a));
                assertFalse(input.isHorizontallyScrollable());
                assertEquals(0,input.getInputType() & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                assertEquals(android.view.inputmethod.EditorInfo.IME_ACTION_DONE,
                        input.getImeOptions() & android.view.inputmethod.EditorInfo.IME_MASK_ACTION);
                input.setText(first);
                input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                assertTrue(first.equals(owner.liveCode));
                for(String invalid:new String[]{"",first+"\n",first+"-adviser",first+" ".repeat(256),
                        "27-adroitness-aardvark", "0"+words, "01"+words, "1".repeat(255),
                        "1".repeat(256), "7-aardvark",first.replace("adviser","absurd")}){
                    input.setText(invalid);
                    assertFalse(consent.isEnabled());
                    assertFalse(consent.isChecked());
                    assertFalse(review.isEnabled());
                    assertTrue(invalid.equals(owner.liveCode));
                    owner.setReceiveConsent(true);
                    assertFalse(owner.liveConsent);
                    owner.startLive(owner.liveLimitMiB);
                    assertEquals(generation,owner.actionGeneration());
                    assertFalse(owner.liveRunning || owner.busy || owner.liveDone);
                    assertEquals(0L,owner.liveAbsoluteDeadline);
                    assertNull(owner.liveReady);
                    assertNull(confirmation(a));
                }
                input.setText(first);
                assertTrue(consent.isEnabled());
                assertFalse(review.isEnabled());
                consent.performClick();
                assertTrue(review.isEnabled());
                input.setText(first);
                assertTrue(consent.isChecked());
            });
            screen.recreate();
            state(screen,PrivateLibrarySession.State.LIVE);
            tap(screen,R.id.live_start);
            BoundedActivityAction.onActivity(screen,a->{
                final var dialog=confirmation(a);
                assertNotNull(dialog);
                assertTrue(dialog.isShowing());
                assertEquals(a.getString(R.string.live_receive_review_connect),
                        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().toString());
                final View decor=dialog.getWindow().getDecorView();
                final View details=find(decor,R.id.live_review_details);
                assertNotNull(details);
                final String afterConnect=DisplayBreaks.text(a.getString(R.string.live_receive_review_after_connect));
                assertFalse("Receive review Technical details start collapsed",containsVisibleText(decor,afterConnect));
                assertTrue(details.performClick());
                assertTrue("Receive review Technical details expand on toggle",containsVisibleText(decor,afterConnect));
                final View retained=find(decor,R.id.library_retained_scan_status);
                assertNotNull(retained);
                assertEquals(View.GONE,retained.getVisibility());
            });
            dismissWarning(screen,R.string.live_receive_scan_title,false,true);
            BoundedActivityAction.onActivity(screen,a->{
                final var owner=session(a);
                final var input=(EditText)a.findViewById(R.id.live_code);
                final var consent=(android.widget.CheckBox)a.findViewById(R.id.live_consent);
                final var review=a.findViewById(R.id.live_start);
                final var dialog=confirmation(a);
                assertNotNull(dialog);
                assertTrue(dialog.isShowing());
                final TextView retained=(TextView)find(dialog.getWindow().getDecorView(),R.id.library_retained_scan_status);
                assertNotNull(retained);
                assertEquals(View.VISIBLE,retained.getVisibility());
                assertEquals(DisplayBreaks.text(a.getString(R.string.live_receive_review_scan_status)),
                        retained.getText().toString());
                assertTrue(owner.warningDismissed(PrivateLibrarySession.WarningScope.REVIEW_RECEIVE,R.string.live_receive_scan_title));
                final long revision=owner.receiveRevision();
                input.setText(second);
                assertFalse(dialog.isShowing());
                assertNull(confirmation(a));
                assertFalse(consent.isChecked());
                assertFalse(review.isEnabled());
                assertFalse(owner.warningDismissed(PrivateLibrarySession.WarningScope.REVIEW_RECEIVE,R.string.live_receive_scan_title));
                input.setText(first);
                assertFalse(owner.canReviewReceive());
                consent.performClick();
                assertTrue(owner.canReviewReceive());
                assertTrue(revision!=owner.receiveRevision());
                assertFalse(owner.liveRunning || owner.busy);
                assertEquals(0L,owner.liveAbsoluteDeadline);
            });
        }
    }

    private static boolean containsText(View view,String expected){
        if(view instanceof TextView text && expected.contentEquals(text.getText()))return true;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)
            if(containsText(group.getChildAt(i),expected))return true;
        return false;
    }

    private static ExecutorService executor(Object owner,String name)throws Exception{
        final var field=owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (ExecutorService)field.get(owner);
    }

    private enum SaveExit { BACK, FAILED, SAVED }
    /** Hold the actual Settings executor until the original transfer draft has resumed. */
    private void saveAfterBack(ActivityScenario<PrivateLibraryActivity> screen,SaveExit exit)throws Exception{
        final var owner=read(screen,s->s);
        final var original=read(screen,s->s.liveServers);
        final var pending=context.getFilesDir().toPath().resolve("sharing-servers-v1.pending");
        tap(screen,R.id.live_servers_open);
        final var found=new AtomicReference<SharingServersActivity>();
        await(()->{
            BoundedActivityAction.onMain(()->{
                for(final var activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                    if(activity instanceof SharingServersActivity settings && settings.findViewById(R.id.sharing_restore).isEnabled())
                        found.set(settings);
                }
            },5000);
            return found.get()!=null;
        },15000,"Sharing settings loaded");
        final var settings=found.get();
        final var files=executor(settings,"files");
        final var release=new CountDownLatch(1);
        final var entered=new CountDownLatch(1);
        final var held=files.submit(()->{
            entered.countDown();
            assertTrue(release.await(30,TimeUnit.SECONDS));
            return null;
        });
        try{
            assertTrue(entered.await(5,TimeUnit.SECONDS));
            if(exit==SaveExit.FAILED)Files.createDirectory(pending);
            BoundedActivityAction.onMain(()->{
                ((android.widget.CompoundButton)settings.findViewById(R.id.sharing_custom)).setChecked(true);
                settings.<EditText>findViewById(R.id.sharing_mailbox).setText("wss://changed.example/v1");
                settings.<EditText>findViewById(R.id.sharing_host).setText("relay.example");
                settings.<EditText>findViewById(R.id.sharing_port).setText("5001");
                assertTrue(settings.findViewById(R.id.sharing_save).isEnabled());
                if(exit!=SaveExit.BACK)assertTrue(settings.findViewById(R.id.sharing_save).performClick());
                assertEquals(exit!=SaveExit.BACK,SharingServerSaveGate.isBusy());
                settings.finish();
            },5000);
            await(()->screen.getState()==androidx.lifecycle.Lifecycle.State.RESUMED,10000,"Original draft resumed before save");
            assertSame(owner,read(screen,s->s));
            assertTrue(read(screen,s->s.transferSettingsOpen && !s.liveServersChanged));
            assertTrue(LiveSetupRoute.sameServers(original,SharedPreferencesUtils.getSharingServerConfig(context)));
        }finally{
            release.countDown();
            held.get(5,TimeUnit.SECONDS);
            assertTrue(files.awaitTermination(10,TimeUnit.SECONDS));
            if(exit==SaveExit.FAILED)Files.deleteIfExists(pending);
        }
        assertFalse(SharingServerSaveGate.isBusy());
        // Drain the gate notification and its queued comparison, including the negative cases.
        BoundedActivityAction.onMain(()->{},5000);
        executor(owner,"limitIo").submit(()->{}).get(5,TimeUnit.SECONDS);
        assertEquals(exit==SaveExit.SAVED,(boolean)read(screen,s->s.liveServersChanged));
        assertEquals(exit==SaveExit.SAVED,!LiveSetupRoute.sameServers(original,SharedPreferencesUtils.getSharingServerConfig(context)));
        assertSame(original,read(screen,s->s.liveServers));
        assertTrue(read(screen,s->s.liveConsent && !s.liveTor && !s.liveRunning && !s.busy));
        if(exit==SaveExit.SAVED)BoundedActivityAction.onActivity(screen,a->
            assertTrue(containsText(a.findViewById(R.id.library_rows),DisplayBreaks.text(
                a.getString(R.string.live_setup_servers_back,a.getString(R.string.back))))));
    }

    @Test public void setupBlockersPreserveOriginalPairUntilFreshEntry()throws Exception {
        assertEquals("ranchu",android.os.Build.HARDWARE);
        assertNull(context.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork());
        final var file=context.getFilesDir().toPath().resolve("sharing-servers-v1");
        assertTrue("Fresh disposable server preferences",Files.notExists(file));
        final var onion=SharingServerConfig.custom("wss://mail.example",
                "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion","4001");
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            chooseFile(screen,"generic-empty");
            state(screen,PrivateLibrarySession.State.LIVE);
            final var original=read(screen,s->s.liveServers);
            assertEquals(SharingServerConfig.Mode.OFFICIAL,original.mode());
            assertFalse(read(screen,s->s.liveServersChanged));
            BoundedActivityAction.onActivity(screen,a->{
                final View rows=a.findViewById(R.id.library_rows);
                assertEquals(a.getString(R.string.live_entry_send),
                        ((TextView)a.findViewById(R.id.library_title)).getText().toString());
                final View warningRow=find(rows,R.id.library_warning_row);
                final View retained=find(rows,R.id.library_retained_scan_status);
                assertNotNull(retained);
                assertEquals(View.GONE,retained.getVisibility());
                if(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a)){
                    assertOrdered(rows,"Zorro Send setup order",
                            findVisibleText(rows,a.getString(R.string.live_setup_cue_consent)),
                            warningRow,find(rows,R.id.live_transfer_settings),find(rows,R.id.live_consent),
                            find(rows,R.id.live_start),find(rows,R.id.live_later),find(rows,R.id.live_back));
                }else{
                    assertOrdered(rows,"Clear Send setup order",
                            warningRow,find(rows,R.id.live_transfer_settings),find(rows,R.id.live_consent),
                            find(rows,R.id.live_start),find(rows,R.id.live_later),find(rows,R.id.live_back));
                }
            });
            dismissWarning(screen,R.string.live_review_scan_title,false,false);
            BoundedActivityAction.onActivity(screen,a->{
                final TextView retained=(TextView)find(a.findViewById(R.id.library_rows),R.id.library_retained_scan_status);
                assertNotNull(retained);
                assertEquals(View.VISIBLE,retained.getVisibility());
                assertEquals(DisplayBreaks.text(a.getString(R.string.live_review_scan_title)),retained.getText().toString());
                assertTrue(session(a).warningDismissed(PrivateLibrarySession.WarningScope.SEND_SETUP,R.string.live_review_scan_title));
            });
            tap(screen,R.id.live_transfer_settings);
            await(()->read(screen,s->s.transferSettingsOpen),10000,"Send Transfer settings open");
            awaitRowsBound(screen,"Send Transfer settings bound");
            if(!read(screen,s->s.liveTor)){
                tap(screen,R.id.live_tor);
                await(()->read(screen,s->s.liveTor),10000,"Send Tor enabled");
                awaitRowsBound(screen,"Send Transfer settings rebound");
            }
            tap(screen,R.id.live_back);
            await(()->read(screen,s->!s.transferSettingsOpen),10000,"Left Send Transfer settings");
            awaitRowsBound(screen,"Send setup bound");
            tap(screen,R.id.live_consent);
            BoundedActivityAction.onActivity(screen,a->{
                final View rows=a.findViewById(R.id.library_rows);
                assertFalse(TorController.get(a).hasStarted());
                assertFalse(a.findViewById(R.id.live_start).isEnabled());
                assertTrue(containsText(rows,a.getString(R.string.live_setup_start,
                    a.getString(R.string.live_setup_off),a.getString(R.string.live_start_tor),a.getString(R.string.live_transfer_settings))));
                if(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a)){
                    assertOrdered(rows,"Zorro blocked Send guidance points to Transfer settings",
                            findVisibleText(rows,a.getString(R.string.live_transfer_settings)),
                            find(rows,R.id.live_transfer_settings));
                }
                assertNull(confirmation(a));
            });
            route(screen,false);
            BoundedActivityAction.onActivity(screen,a->{
                if(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(a)){
                    assertTrue(containsVisibleText(a.findViewById(R.id.library_rows),
                            a.getString(R.string.live_setup_cue_review)));
                }
            });
            final var sealed=read(screen,s->s.item);
            tap(screen,R.id.live_transfer_settings);
            await(()->read(screen,s->s.transferSettingsOpen),10000,"Send Transfer settings open for server save");
            awaitRowsBound(screen,"Send Transfer settings bound for server save");
            for(final var exit:SaveExit.values())saveAfterBack(screen,exit);
            tap(screen,R.id.live_back);
            await(()->read(screen,s->!s.transferSettingsOpen),10000,"Returned from Send Transfer settings");
            awaitRowsBound(screen,"Send setup bound after server save");
            assertSame(sealed,read(screen,s->s.item));
            tap(screen,R.id.live_start);
            final var review=new AtomicReference<androidx.appcompat.app.AlertDialog>();
            BoundedActivityAction.onActivity(screen,a->{
                final var dialog=confirmation(a);
                review.set(dialog);
                assertNotNull(dialog);
                assertTrue(dialog.isShowing());
                assertEquals(a.getString(R.string.live_create_reviewed_code),
                        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().toString());
                final View decor=dialog.getWindow().getDecorView();
                final View details=find(decor,R.id.live_review_details);
                assertNotNull(details);
                final String security=DisplayBreaks.text(a.getString(R.string.live_review_security));
                assertFalse("Send review Technical details start collapsed",containsVisibleText(decor,security));
                assertTrue(details.performClick());
                assertTrue("Send review Technical details expand on toggle",containsVisibleText(decor,security));
                assertTrue(details.performClick());
                assertFalse("Send review Technical details collapse again",containsVisibleText(decor,security));
                final View retained=find(decor,R.id.live_review_file_scan_status);
                assertNotNull(retained);
                assertEquals(View.GONE,retained.getVisibility());
            });
            assertNotNull(review.get());
            try(final var save=SharingServerSaveGate.tryAcquire()){
                assertNotNull(save);
                assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,original));
            }
            await(()->!read(screen,s->s.liveServersChanged),10000,"Reverted pair clears the notice without dismissing review");
            BoundedActivityAction.onActivity(screen,a->{
                assertSame(review.get(),confirmation(a));
                assertTrue(review.get().isShowing());
                assertTrue(session(a).liveConsent);
            });
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,onion));
            assertSame(original,read(screen,s->s.liveServers));
            onView(withId(android.R.id.button2)).perform(click());
            screen.recreate();
            state(screen,PrivateLibrarySession.State.LIVE);
            await(()->read(screen,s->s.liveServersChanged),10000,"Changed pair shown after recreation");
            assertSame(original,read(screen,s->s.liveServers));
            assertFalse(read(screen,s->s.liveRunning || s.liveDone));
            BoundedActivityAction.onActivity(screen,a->assertTrue(containsText(a.findViewById(R.id.library_rows),
                DisplayBreaks.text(a.getString(R.string.live_setup_servers_changed,a.getString(R.string.close),a.getString(R.string.live_send))))));
            // Let an old draft comparison finish only after the same file has a new draft.
            final var reads=executor(read(screen,s->s),"limitIo");
            final var release=new CountDownLatch(1);
            final var held=reads.submit(()->{assertTrue(release.await(30,TimeUnit.SECONDS));return null;});
            final var stale=new java.util.concurrent.atomic.AtomicBoolean();
            try{
                BoundedActivityAction.onActivity(screen,a->session(a).refreshLiveServerNotice(()->stale.set(true)));
                tap(screen,R.id.live_back);
                state(screen,PrivateLibrarySession.State.OPAQUE);
                assertSame(sealed,read(screen,s->s.item));
                tap(screen,R.id.live_send);
                state(screen,PrivateLibrarySession.State.LIVE);
            }finally{release.countDown();held.get(5,TimeUnit.SECONDS);}
            reads.submit(()->{}).get(5,TimeUnit.SECONDS);
            assertSame(sealed,read(screen,s->s.item));
            assertFalse(stale.get());
            assertTrue(read(screen,s->LiveSetupRoute.sameServers(onion,s.liveServers)));
            assertFalse(read(screen,s->s.liveConsent || s.liveServersChanged || s.liveRunning || s.busy || s.liveDone));
            assertFalse(read(screen,s->s.warningDismissed(PrivateLibrarySession.WarningScope.SEND_SETUP,R.string.live_review_scan_title)));
            assertTrue(read(screen,s->s.liveCode.isEmpty()));
            tap(screen,R.id.live_back);
            state(screen,PrivateLibrarySession.State.OPAQUE);
            tap(screen,R.id.library_delete);
            state(screen,PrivateLibrarySession.State.LIBRARY);
            tap(screen,R.id.live_receive);
            state(screen,PrivateLibrarySession.State.LIVE);
            route(screen,false);
            assertTrue(read(screen,s->LiveSetupRoute.sameServers(onion,s.liveServers)));
            assertFalse(read(screen,s->s.liveConsent || s.liveServersChanged));
            BoundedActivityAction.onActivity(screen,a->{
                ((EditText)a.findViewById(R.id.live_code)).setText("7-adroitness-aardvark-adviser-absurd-aftermath-accrue");
                a.findViewById(R.id.live_consent).performClick();
                assertTrue(session(a).canReviewReceive());
                assertFalse(a.findViewById(R.id.live_start).isEnabled());
                assertTrue(containsText(a.findViewById(R.id.library_rows),a.getString(R.string.live_setup_onion,
                    a.getString(R.string.live_transfer_settings))));
                a.findViewById(R.id.live_receive_guide).performClick();
                assertFalse(a.findViewById(R.id.live_start).isEnabled());
                assertFalse(TorController.get(a).hasStarted());
                assertNull(confirmation(a));
                assertFalse(session(a).busy || session(a).liveRunning);
            });
        }finally{Files.deleteIfExists(file);}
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
            tap(screen,R.id.live_receive);state(screen,PrivateLibrarySession.State.LIVE);enterCode(screen,earlyCode);route(screen,false);start(screen);
            beginProbe(screen,true);tap(screen,R.id.library_cancel,probe);
            assertTrue("Actual Cancel tap fences the original live operation",read(screen,s->s.liveCancel));
            await(()->read(screen,s->!s.liveRunning && !s.busy),60000,"Original early cancellation drains");
            assertEquals(PrivateLibrarySession.State.LIVE,read(screen,s->s.state));assertEquals(PrivateLibrarySession.LiveEnd.CANCELLED,read(screen,s->s.liveEnd));
            assertNull(read(screen,s->s.item));assertFalse(response(early,"done").optBoolean("ack"));finishProbe();tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            for(int decision=0;decision<5;decision++) {
                // Prepare the screen and route before starting the synthetic sender's finite lifetime.
                tap(screen,R.id.live_receive);state(screen,PrivateLibrarySession.State.LIVE);route(screen,false);
                final String nonce=peer(decision==1?"send-cancel":decision==2 || decision==4?"send-expire":"send",decision==3?"malformed":"opaque",32769,"");final String allocated=response(nonce,"code").getString("code");
                final String code=decision==4?allocated.substring(0,allocated.lastIndexOf('-')+1)+(allocated.endsWith("aardvark")?"absurd":"aardvark"):allocated;
                enterCode(screen,code);start(screen);
                try{await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Inert original offer or wrong-code refusal; case="+decision);}
                catch(AssertionError failure){throw new AssertionError("Original negative transfer case="+decision+"; "+read(screen,s->
                        "state="+s.state+",notice="+s.notice+",end="+s.liveEnd+",running="+s.liveRunning+",busy="+s.busy
                        +",progress="+s.liveProgress+",total="+s.liveTotal+",offerDecided="+s.liveOfferDecided),failure);}
                if(decision!=4)assertFalse(read(screen,s->s.liveOffer.isEmpty()));
                if(decision==0)tap(screen,R.id.live_decline);
                if(decision==1)tap(screen,R.id.library_cancel);
                if(decision==2){
                    final var owner=read(screen,s->s);
                    final long token=read(screen,PrivateLibrarySession::actionGeneration);
                    final long wall=read(screen,s->s.liveAbsoluteDeadline);
                    final long offer=read(screen,s->s.liveDeadline);
                    final var pair=read(screen,s->s.liveServers);
                    final var stale=new java.util.concurrent.atomic.AtomicBoolean();
                    BoundedActivityAction.onActivity(screen,a->owner.refreshLiveServerNotice(()->stale.set(true)));
                    screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
                    assertEquals(androidx.lifecycle.Lifecycle.State.CREATED,screen.getState());
                    SystemClock.sleep(800); // Stay stopped for longer than the initial 500 ms poll interval.
                    screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
                    assertSame(owner,read(screen,s->s));
                    assertEquals(token,(long)read(screen,PrivateLibrarySession::actionGeneration));
                    assertEquals(wall,(long)read(screen,s->s.liveAbsoluteDeadline));
                    assertEquals(offer,(long)read(screen,s->s.liveDeadline));
                    assertSame(pair,read(screen,s->s.liveServers));
                    assertFalse(stale.get());
                    assertTrue(read(screen,s->s.liveRunning && !s.liveOfferDecided && !s.liveOffer.isEmpty()));
                    assertNull(read(screen,s->s.item));
                }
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
    void requireNativeTorCell()throws Exception {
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
    }
    private void torReceiptLossLifecycle(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        boolean disabled=false;
        try {
            tap(screen,R.id.live_receive);state(screen,PrivateLibrarySession.State.LIVE);route(screen,true);
            final String nonce=peer("send-expire","opaque",32769,"");final String code=response(nonce,"code").getString("code");
            enterCode(screen,code);start(screen);
            await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Original Tor offer");assertFalse(read(screen,s->s.liveOffer.isEmpty()));
            nativeNetwork(false);disabled=true;
            await(()->read(screen,s->!s.liveRunning && !s.busy),60000,"Pre-receipt route loss retires original owner");
            assertEquals(PrivateLibrarySession.LiveEnd.ROUTE_LOST,read(screen,s->s.liveEnd));assertNull(read(screen,s->s.item));
            assertEquals(PrivateLibrarySession.State.LIVE,read(screen,s->s.state));
            assertFalse(response(nonce,"done").getBoolean("ack"));tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);
            nativeNetwork(true);disabled=false;
            SystemClock.sleep(1000);
            assertFalse("Route restoration cannot replay a transfer",read(screen,s->s.liveRunning));
            assertTrue(read(screen,s->s.liveCode.isEmpty()));assertNull(read(screen,s->s.item));
            // route() invokes the visible explicit Retry; native recovery alone grants no restart.
            receive(screen,"post",0,true,false);final long local=read(screen,s->s.item.id());
            final byte[] digest=read(screen,s->s.item.digest()).clone();
            final var receivedRoute=read(screen,s->s.liveReady);assertNotNull(receivedRoute);assertTrue(receivedRoute.isCurrent());
            assertTrue(read(screen,s->s.liveTransportRetired));
            nativeNetwork(false);disabled=true;
            await(()->!receivedRoute.isCurrent(),15000,"Original received route becomes unavailable");
            assertEquals(PrivateLibrarySession.State.POST,read(screen,s->s.state));assertEquals(local,(long)read(screen,s->s.item.id()));
            assertArrayEquals(digest,read(screen,s->s.item.digest()));
            assertFalse(read(screen,s->s.liveRunning));tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }finally{if(disabled)nativeNetwork(true);}
    }
    @NativeTorLiveCase
    @Test public void torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt()throws Exception {
        requireNativeTorCell();
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            receive(screen,"post",0,true,false);send(screen,true);tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            receive(screen,"opaque",16*1024*1024,true,true);
            torReceiptLossLifecycle(screen);
        }
    }
    @NativeTorLiveCase @TorLifecycleLiveCase
    @Test public void torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision()throws Exception {
        assertNotNull("Targeted lifecycle requires an owned native-Tor cell",InstrumentationRegistry.getArguments().getString("purlNativeTorLiveExpectedSdk"));
        requireNativeTorCell();
        for(int status:new int[]{0,7}) {
            final var exited=new JSONObject().put("done",true).put("process_exited",true).put("process_exit_status",status);
            assertThrows(AssertionError.class,()->assertPeerRetired(exited));
        }
        final var genuine=new JSONObject().put("done",true).put("ack",false).put("sockets",2).put("closed",2);
        assertPeerRetired(genuine);
        assertThrows(AssertionError.class,()->assertPeerRetired(new JSONObject(genuine.toString()).put("done",false)));
        assertThrows(AssertionError.class,()->assertPeerRetired(new JSONObject(genuine.toString()).put("done","true")));
        assertThrows(AssertionError.class,()->assertPeerRetired(new JSONObject(genuine.toString()).put("ack","false")));
        assertThrows(AssertionError.class,()->assertPeerRetired(new JSONObject(genuine.toString()).put("closed",1)));
        android.util.Log.i("P060PeerReceiptProbe","Missing/coerced outcomes and mismatched closure rejected; genuine negative receipt accepted");
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            torReceiptLossLifecycle(screen);
        }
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
        final int previous=LiveFileSettings.read(context);
        LiveFileSettings.save(context,16);
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            for(final String mode:marker==null?new String[]{"send-stall","send-slow"}:new String[]{"send-slow"}) {
                final String nonce=peer(mode,"opaque",16*1024*1024,"");final String code=response(nonce,"code").getString("code");
                final long codeRetrieved=SystemClock.elapsedRealtime();
                tap(screen,R.id.live_receive);state(screen,PrivateLibrarySession.State.LIVE);
                if(read(screen,s->s.liveFileOnly))tap(screen,R.id.live_mode_preview);
                assertFalse(read(screen,s->s.liveFileOnly));
                assertEquals(16,(int)read(screen,s->s.liveLimitMiB));
                assertEquals(16L*1024*1024,(long)read(screen,PrivateLibrarySession::receiveMaximum));
                enterCode(screen,code);route(screen,false);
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
                final var host=response(nonce,"done");assertFalse(host.optString("error"),host.optBoolean("ack"));assertPeerRetired(host);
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
        } finally { LiveFileSettings.save(context,previous); }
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
            save(screen,false);state(screen,PrivateLibrarySession.State.OPAQUE);assertEquals(0,exportProvider("status").getInt("created"));assertFalse(read(screen,s->s.opaqueSaved()));
            exportProvider("fail");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);
            assertFalse(read(screen,s->s.opaqueSaved()));assertEquals(original,(long)read(screen,s->s.item.id()));
            exportProvider("reset");exportProvider("block");save(screen,true);
            await(()->exportProvider("status").getInt("opened")==1,10000,"Actual provider open entered");
            tap(screen,R.id.library_cancel);assertFalse(read(screen,s->s.opaqueSaved()));exportProvider("release");state(screen,PrivateLibrarySession.State.OPAQUE);
            assertEquals(PrivateLibrarySession.Notice.COPY_CANCELLED,read(screen,s->s.notice));
            assertEquals(original,(long)read(screen,s->s.item.id()));assertFalse(read(screen,s->s.opaqueSaved()));
            await(()->exportProvider("status").getInt("closed")==1,10000,"Cancelled destination actually closed");
            exportProvider("reset");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);assertTrue(read(screen,s->s.opaqueSaved()));
            await(()->exportProvider("status").getInt("closed")==1,10000,"Original export destination closed");
            final var result=exportProvider("status");assertEquals(1,result.getInt("created"));assertEquals(32769,result.getLong("length"));assertEquals(digest,result.getString("sha256"));
            assertEquals(original,(long)read(screen,s->s.item.id()));assertFalse(read(screen,s->s.kept));tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            chooseFile(screen,"generic-empty");state(screen,PrivateLibrarySession.State.LIVE);tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.OPAQUE);
            assertOpaqueOrigin(screen,true);assertFalse(read(screen,s->s.opaqueSaved()));
            onView(androidx.test.espresso.matcher.ViewMatchers.withText(R.string.live_saved)).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }finally{try{exportProvider("release");exportProvider("reset");}finally{ordinaryProvider("revoke-live-export");}}
    }
    private void receiveAcrossExternalFileLimitChange(ActivityScenario<PrivateLibraryActivity> screen)throws Exception {
        final var originalOwner=read(screen,s->s);
        setFileLimit(screen,1);
        final int aboveOriginalLimit=1024*1024+1;
        tap(screen,R.id.live_receive);state(screen,PrivateLibrarySession.State.LIVE);if(!read(screen,s->s.liveFileOnly))tap(screen,R.id.live_file_only);route(screen,false);
        final String refusedNonce=peer("send","opaque",aboveOriginalLimit,"");final String refusedCode=response(refusedNonce,"code").getString("code");
        enterCode(screen,refusedCode);start(screen);
        await(()->read(screen,s->!s.liveOffer.isEmpty() || !s.liveRunning),90000,"Offer above captured local limit");
        assertEquals(aboveOriginalLimit,(long)read(screen,s->s.liveTotal));
        LiveFileSettings.save(context,2);
        assertEquals("The already-started connection retains its 1 MiB offer limit",
                1024L*1024,(long)read(screen,PrivateLibrarySession::receiveMaximum));
        onView(withId(R.id.live_accept)).check(androidx.test.espresso.assertion.ViewAssertions.matches(org.hamcrest.Matchers.not(androidx.test.espresso.matcher.ViewMatchers.isEnabled())));
        BoundedActivityAction.onActivity(screen,a->session(a).decideLive(2));assertFalse(read(screen,s->s.liveOffer.isEmpty()));assertEquals(PrivateLibrarySession.Notice.LIMIT,read(screen,s->s.notice));
        tap(screen,R.id.live_decline);await(()->read(screen,s->!s.liveRunning && !s.busy),60000,"Over-limit offer declined without payload admission");
        final var refused=response(refusedNonce,"done");assertFalse(refused.getBoolean("ack"));assertPeerRetired(refused);assertNull(read(screen,s->s.item));
        tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.LIBRARY);

        // A new connection on the same Library owner admits the exact size it just refused.
        assertEquals(2,LiveFileSettings.read(context));
        receive(screen,"opaque",aboveOriginalLimit,false,true,true);
        assertSame(originalOwner,read(screen,s->s));
        assertEquals(2,(int)read(screen,s->s.liveLimitMiB));
    }
    @Test public void activeReceiveRetainsLimitAndNextReceiveUsesExternalChange()throws Exception {
        final String nonce=InstrumentationRegistry.getArguments().getString("purlLiveNonce","");
        assertTrue("Owned synthetic peer required",nonce.matches("[a-f0-9]{32}"));
        assertEquals("ranchu",android.os.Build.HARDWARE);
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            receiveAcrossExternalFileLimitChange(screen);
        }
    }
    @GeneralFileLiveCase
    @Test public void generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview()throws Exception {
        ordinaryProvider("grant-live-export");exportProvider("reset");
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimit(screen,64);
            receiveAcrossExternalFileLimitChange(screen);
            setFileLimit(screen,128);
            for(String kind:new String[]{"opaque","malformed","post"}) {
                receive(screen,kind,kind.equals("opaque")?0:32769,false,false,true);
                assertNull(read(screen,s->s.review));assertFalse(read(screen,s->s.kept));
                final long receivedLength=read(screen,s->s.item.length());final String receivedDigest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
                exportProvider("reset");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);assertTrue(read(screen,s->s.opaqueSaved()));
                assertEquals(receivedLength,exportProvider("status").getLong("length"));assertEquals(receivedDigest,exportProvider("status").getString("sha256"));
                tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            }
            for(int length:new int[]{16*1024*1024+1,128*1024*1024}) {
                receive(screen,"opaque",length,false,false,true);
                final long id=read(screen,s->s.item.id());final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
                exportProvider("reset");save(screen,true);state(screen,PrivateLibrarySession.State.OPAQUE);assertTrue(read(screen,s->s.opaqueSaved()));
                final var saved=exportProvider("status");assertEquals(length,saved.getLong("length"));assertEquals(digest,saved.getString("sha256"));assertEquals(id,(long)read(screen,s->s.item.id()));
                tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
            }
        }finally{try{exportProvider("reset");}finally{ordinaryProvider("revoke-live-export");}}
    }
    private static void chooseFile(ActivityScenario<PrivateLibraryActivity> screen,String path)throws Exception {
            final var instrumentation=InstrumentationRegistry.getInstrumentation();
            final var filter=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);filter.addCategory(Intent.CATEGORY_OPENABLE);filter.addDataType("*/*");
            final var monitor=instrumentation.addMonitor(filter,
                new android.app.Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(ArchiveTransferProvider.uri(path)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)),true);
            try{tap(screen,R.id.library_send_kept);onView(withId(android.R.id.button1)).perform(click());assertEquals(1,monitor.getHits());}
            finally{instrumentation.removeMonitor(monitor);}
    }
    private void savePair(SharingServerConfig pair){
        try(final var save=SharingServerSaveGate.tryAcquire()){
            assertNotNull(save);
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context,pair));
        }
    }

    private void refuseWhileComparingServers(ActivityScenario<PrivateLibraryActivity> screen)throws Exception{
        final var owner=read(screen,s->s);
        final var original=read(screen,s->s.liveServers);
        final var sealed=read(screen,s->s.item);
        final var generation=read(screen,PrivateLibrarySession::actionGeneration);
        assertEquals(SharingServerConfig.Mode.OFFICIAL,original.mode());
        assertFalse(read(screen,s->s.liveServersChanged));
        final var paused=new java.util.concurrent.atomic.AtomicBoolean();
        final androidx.lifecycle.LifecycleEventObserver lifecycle=(source,event)->{
            if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE)paused.set(true);
        };
        BoundedActivityAction.onActivity(screen,a->a.getLifecycle().addObserver(lifecycle));
        final var entered=new CountDownLatch(1);
        final var release=new CountDownLatch(1);
        final var reads=executor(owner,"limitIo");
        final var held=reads.submit(()->{
            entered.countDown();
            assertTrue(release.await(30,TimeUnit.SECONDS));
            return null;
        });
        try{
            assertTrue(entered.await(5,TimeUnit.SECONDS));
            savePair(SharingServerConfig.custom("wss://mail.example","relay.example","4001"));
            // Drain the gate callbacks on main while the comparison is queued behind the latch.
            BoundedActivityAction.onActivity(screen,a->{
                assertFalse(session(a).liveServersChanged);
                assertTrue(session(a).liveConsent);
                assertTrue(confirmation(a).isShowing());
            });
            LiveFileSettings.save(context,1);
            onView(withId(android.R.id.button1)).perform(click());
            state(screen,PrivateLibrarySession.State.LIVE);
            assertEquals(generation+1,(long)read(screen,PrivateLibrarySession::actionGeneration));
            assertEquals(PrivateLibrarySession.Notice.FILE_LIMIT,read(screen,s->s.notice));
            assertFalse(read(screen,s->s.liveServersChanged || s.liveConsent));
        }finally{release.countDown();held.get(5,TimeUnit.SECONDS);}
        await(()->read(screen,s->s.liveServersChanged),10000,"Refused draft compares saved servers again");
        BoundedActivityAction.onActivity(screen,a->{
            assertNull(confirmation(a));
            assertTrue(containsText(a.findViewById(R.id.library_rows),DisplayBreaks.text(
                a.getString(R.string.live_setup_servers_changed,a.getString(R.string.close),a.getString(R.string.live_send)))));
        });
        assertSame(original,read(screen,s->s.liveServers));
        assertSame(sealed,read(screen,s->s.item));
        assertFalse(read(screen,s->s.liveRunning || s.liveDone || s.liveConsent || !s.liveCode.isEmpty()));
        // The rejected confirmation must not have issued even the first live control.
        final var poll=PrivateLibrarySession.class.getDeclaredField("livePoll");
        final var remaining=LivePoll.class.getDeclaredField("remaining");
        poll.setAccessible(true);
        remaining.setAccessible(true);
        assertEquals(crypto.crab.app.purl.live.OwnedTransferService.MAX_LIVE_CONTROLS-LivePoll.DRAIN_CALLS,
            remaining.getInt(poll.get(owner)));
        savePair(original);
        await(()->!read(screen,s->s.liveServersChanged),10000,"Reverting servers clears refused draft notice");
        BoundedActivityAction.onActivity(screen,a->{
            a.getLifecycle().removeObserver(lifecycle);
            assertFalse(paused.get());
            assertSame(owner,session(a));
            assertSame(original,owner.liveServers);
            assertEquals(generation+1,owner.actionGeneration());
            assertFalse(owner.busy || owner.liveTransportRetired || TorController.get(a).hasStarted());
            assertTrue(owner.liveOffer.isEmpty());
            assertNull(confirmation(a));
        });
    }

    private void verifyIdleLimitRefresh(ActivityScenario<PrivateLibraryActivity> screen,PrivateLibrarySession owner,
            boolean available,PrivateLibrarySession.Notice expected)throws Exception {
        final long generation=read(screen,PrivateLibrarySession::actionGeneration);
        BoundedActivityAction.onActivity(screen,a->session(a).refreshFileLimit());
        executor(owner,"limitIo").submit(()->{}).get(5,TimeUnit.SECONDS);
        BoundedActivityAction.onActivity(screen,a->{
            assertSame(owner,session(a));
            assertEquals(generation,owner.actionGeneration());
            assertEquals(PrivateLibrarySession.State.LIBRARY,owner.state);
            assertEquals(expected,owner.notice);
            assertEquals(available,owner.liveLimitAvailable);
            assertFalse(owner.busy || owner.liveConsent || owner.liveRunning || owner.picker);
            assertNull(owner.item);
            assertNull(confirmation(a));
        });
        assertEquals(0,ordinaryProvider("status").getInt("queried"));
        assertEquals(0,ordinaryProvider("status").getInt("opened"));
    }

    @Test public void externalFileLimitAppliesToNextPreparationAndRejectsAnOpenSendReview()throws Exception {
        final var arguments=InstrumentationRegistry.getArguments();
        assertEquals("Owned disposable guest only","true",arguments.getString("purlP071LimitOffline"));
        assertEquals("ranchu",android.os.Build.HARDWARE);
        assertEquals("x86_64",android.os.Build.SUPPORTED_ABIS[0]);
        assertNull(context.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork());
        final var limitFile=context.getFilesDir().toPath().resolve("live-file-limit-v1");
        assertTrue("Start with a fresh disposable file limit",Files.notExists(limitFile));
        final var serverFile=limitFile.resolveSibling("sharing-servers-v1");
        assertTrue("Start with fresh disposable servers",Files.notExists(serverFile));

        try{
            LiveFileSettings.save(context,2);
            try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
                final var owner=read(screen,s->s);
                LiveFileSettings.save(context,1);
                chooseFile(screen,"generic-limit-edge");
                state(screen,PrivateLibrarySession.State.LIBRARY);
                assertSame(owner,read(screen,s->s));
                assertEquals(1,(int)read(screen,s->s.fileLimitNoticeMiB));
                assertEquals(PrivateLibrarySession.Notice.FILE_LIMIT,read(screen,s->s.notice));
                assertNull(read(screen,s->s.item));

                ordinaryProvider("reset");
                verifyIdleLimitRefresh(screen,owner,true,PrivateLibrarySession.Notice.FILE_LIMIT);
                Files.writeString(limitFile,"invalid\n");
                verifyIdleLimitRefresh(screen,owner,false,PrivateLibrarySession.Notice.FILE_LIMIT);
                LiveFileSettings.save(context,1);
                verifyIdleLimitRefresh(screen,owner,true,PrivateLibrarySession.Notice.FILE_LIMIT);
                LiveFileSettings.save(context,2);
                // Simulate an already updated cache. Only the captured refusal still refers to 1 MiB.
                BoundedActivityAction.onActivity(screen,a->owner.liveLimitMiB=2);
                verifyIdleLimitRefresh(screen,owner,true,PrivateLibrarySession.Notice.NONE);

                Files.writeString(limitFile,"invalid\n");
                chooseFile(screen,"generic-limit-edge");
                state(screen,PrivateLibrarySession.State.LIBRARY);
                assertEquals(PrivateLibrarySession.Notice.STORAGE,read(screen,s->s.notice));
                assertFalse(read(screen,s->s.liveLimitAvailable));
                assertNull(read(screen,s->s.item));
                assertEquals(0,ordinaryProvider("status").getInt("queried"));
                assertEquals(0,ordinaryProvider("status").getInt("opened"));

                LiveFileSettings.save(context,2);
                chooseFile(screen,"generic-limit-edge");
                state(screen,PrivateLibrarySession.State.LIVE);
                final var reviewed=read(screen,s->s.item);
                assertEquals(1024L*1024+1,reviewed.length());
                route(screen,false);
                stableReadings(screen,false);
                tap(screen,R.id.live_consent);
                tap(screen,R.id.live_start);
                refuseWhileComparingServers(screen);

                state(screen,PrivateLibrarySession.State.LIVE);
                assertSame(owner,read(screen,s->s));
                assertSame(reviewed,read(screen,s->s.item));
                assertArrayEquals(reviewed.digest(),read(screen,s->s.item.digest()));
                assertEquals(1,(int)read(screen,s->s.liveLimitMiB));
                assertEquals(PrivateLibrarySession.Notice.FILE_LIMIT,read(screen,s->s.notice));
                assertFalse(read(screen,s->s.liveRunning || s.liveDone || s.liveConsent));
                assertTrue(read(screen,s->s.liveCode.isEmpty()));

                // The Library editor uses the same whole-value admission as Sharing settings.
                if(!read(screen,s->s.transferSettingsOpen))tap(screen,R.id.live_transfer_settings);
                tap(screen,R.id.live_limit);
                final var normalUnderline=new java.util.concurrent.atomic.AtomicReference<android.content.res.ColorStateList>();
                onView(withId(R.id.live_limit_value)).check((view,missing)->normalUnderline.set(view.getBackgroundTintList()));
                for(String invalid:new String[]{"0","2048","1x2","10000"}){
                    onView(withId(R.id.live_limit_value)).perform(
                            androidx.test.espresso.action.ViewActions.replaceText(invalid),
                            androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
                    onView(withId(R.id.live_limit_value)).check((view,missing)->
                            assertEquals(normalUnderline.get(),view.getBackgroundTintList()));
                    onView(withId(android.R.id.button1)).perform(click());
                    onView(withId(R.id.live_limit_value)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.withText(invalid)));
                    onView(withId(R.id.live_limit_value)).check((view,missing)->
                            assertEquals(crypto.crab.app.purl.utils.AppearanceResources.color(view.getContext(),R.attr.purlDanger),
                                    view.getBackgroundTintList().getDefaultColor()));
                    assertEquals(1,LiveFileSettings.read(context));
                }
                screen.recreate();
                // The restored dialog can attach before the new Activity decor. Target its window explicitly.
                onView(withId(R.id.live_limit_value))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                        androidx.test.espresso.matcher.ViewMatchers.withText("10000")));
                onView(withId(android.R.id.button2))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .perform(click());
                assertSame(owner,read(screen,s->s));
                assertSame(reviewed,read(screen,s->s.item));
                assertFalse(read(screen,s->s.liveRunning || s.liveConsent));
                assertEquals(1,LiveFileSettings.read(context));

                final var pendingWrite=limitFile.resolveSibling("live-file-limit-v1.new");
                Files.createDirectory(pendingWrite);
                try{
                    beginLiveLimitSave(screen,3);
                    state(screen,PrivateLibrarySession.State.LIVE);
                    assertEquals(PrivateLibrarySession.Notice.STORAGE,read(screen,s->s.notice));
                    assertSame(reviewed,read(screen,s->s.item));
                    assertEquals(1,LiveFileSettings.read(context));
                    assertEquals(1,(int)read(screen,s->s.liveLimitMiB));
                    assertTrue(read(screen,s->s.liveLimitAvailable));
                }finally{Files.deleteIfExists(pendingWrite);}

                // Returning from Settings refreshes the same open Library's File limit off-main.
                if(!read(screen,s->s.transferSettingsOpen))tap(screen,R.id.live_transfer_settings);
                BoundedActivityAction.onActivity(screen,a->a.startActivity(
                        new android.content.Intent(a,crypto.crab.app.purl.ui.SettingsActivity.class)));
                final var settingsRef=new java.util.concurrent.atomic.AtomicReference<crypto.crab.app.purl.ui.SettingsActivity>();
                await(()->{
                    BoundedActivityAction.onMain(()->{
                        for(final var activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                            if(activity instanceof crypto.crab.app.purl.ui.SettingsActivity s
                                    && s.findViewById(R.id.settings_file_limit).isEnabled())settingsRef.set(s);
                        }
                    },10000);
                    return settingsRef.get()!=null;
                },15000,"Settings screen loaded above open Library");
                final var settings=settingsRef.get();
                BoundedActivityAction.onMain(()->{
                    assertTrue(settings.findViewById(R.id.settings_file_limit).performClick());
                },10000);
                onView(withId(R.id.live_limit_value))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .perform(androidx.test.espresso.action.ViewActions.replaceText("4"),
                                androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
                onView(withId(android.R.id.button1))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .perform(click());
                await(()->LiveFileSettings.read(context)==4,10000,"Settings saved updated 4 MiB File limit");
                BoundedActivityAction.onMain(settings::finish,10000);
                await(()->read(screen,s->s.liveLimitMiB==4 && s.liveLimitAvailable),15000,"Returning from Settings refreshes open Library File limit");
                awaitRowsBound(screen,"Transfer settings rows bound after File limit refresh");
                assertSame(owner,read(screen,s->s));
                BoundedActivityAction.onActivity(screen,a->{
                    final var btn=(android.widget.TextView)find(a.findViewById(R.id.library_rows),R.id.live_limit);
                    assertNotNull(btn);
                    assertEquals(crypto.crab.app.purl.utils.DisplayBreaks.text(context.getString(R.string.live_limit_action,4)).toString(),
                            btn.getText().toString());
                });

                // External write before openLive(true) refreshes Receive setup on the same open Library.
                tap(screen,R.id.live_back); // leave Transfer settings
                await(()->read(screen,s->!s.transferSettingsOpen),10000,"Left Transfer settings");
                awaitRowsBound(screen,"Send setup bound before leaving");
                tap(screen,R.id.live_back); // leave Send setup -> OPAQUE
                state(screen,PrivateLibrarySession.State.OPAQUE);
                tap(screen,R.id.library_delete);
                state(screen,PrivateLibrarySession.State.LIBRARY);
                LiveFileSettings.save(context,3);
                tap(screen,R.id.live_receive);
                state(screen,PrivateLibrarySession.State.LIVE);
                await(()->read(screen,s->s.liveLimitMiB==3 && s.liveLimitAvailable),10000,"Opening Receive refreshes externally saved File limit");
                if(!read(screen,s->s.liveFileOnly))tap(screen,R.id.live_file_only);
                assertEquals(3L*1024*1024,(long)read(screen,PrivateLibrarySession::receiveMaximum));
                tap(screen,R.id.live_back);
                state(screen,PrivateLibrarySession.State.LIBRARY);
            }
        }finally{Files.deleteIfExists(limitFile);Files.deleteIfExists(serverFile);}
    }
    @GeneralFileLiveCase
    @Test public void documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview()throws Exception {
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            rejectNonDocumentFileResults(screen);
            setFileLimit(screen,1);chooseFile(screen,"generic-max");state(screen,PrivateLibrarySession.State.LIBRARY);
            assertEquals(PrivateLibrarySession.Notice.FILE_LIMIT,read(screen,s->s.notice));assertFalse(read(screen,s->s.liveRunning));assertNull(read(screen,s->s.item));
            BoundedActivityAction.onActivity(screen,a->((RecyclerView)a.findViewById(R.id.library_warning_row)).scrollToPosition(1));
            onView(androidx.test.espresso.matcher.ViewMatchers.withTagKey(R.id.library_warning_title,
                org.hamcrest.Matchers.is(R.string.library_warning_file_limit_title))).perform(click());
            onView(withId(R.id.library_warning_message)).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                androidx.test.espresso.matcher.ViewMatchers.withText(crypto.crab.app.purl.utils.DisplayBreaks.text(context.getString(R.string.live_file_limit_error,1)))));
            onView(withId(R.id.library_warning_close_action)).perform(click());
            setFileLimit(screen,128);
            for(String path:new String[]{"generic-empty","generic-max"}) {
            chooseFile(screen,path);
            await(()->read(screen,s->!s.busy),180000,"Generic snapshot preparation finishes");
            assertEquals(read(screen,s->s.state+" / "+s.notice),PrivateLibrarySession.State.LIVE,read(screen,s->s.state));
            awaitRowsBound(screen,"Send setup bound after file import");
            assertNull(read(screen,s->s.review));assertEquals("shared-file.bin",read(screen,s->s.liveFileName));
            if(path.equals("generic-empty"))settingCommitPreservesPreparedFile(screen);
            tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.OPAQUE);assertOpaqueOrigin(screen,true);
            assertFalse(read(screen,s->s.opaqueSaved()));assertTrue(read(screen,s->s.liveCode.isEmpty()));
            tap(screen,R.id.live_send);state(screen,PrivateLibrarySession.State.LIVE);
            final long length=read(screen,s->s.item.length());final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
            assertEquals(path.equals("generic-empty")?0:128L*1024*1024,length);
            route(screen,false);start(screen);await(()->read(screen,s->!s.liveCode.isEmpty() || !s.liveRunning),60000,"Generic sender code or failure");
            final String code=read(screen,s->s.liveCode);assertFalse(code.isEmpty());final String nonce=peer("receive","opaque",(int)length,code);
            final long[] sendDiagnostic={0};
            await(()->{final long now=SystemClock.uptimeMillis();if(now-sendDiagnostic[0]>=15000){sendDiagnostic[0]=now;android.util.Log.i("GeneralFileProbe",read(screen,s->"send bytes="+s.liveProgress+" total="+s.liveTotal+" running="+s.liveRunning+" busy="+s.busy+" state="+s.state+" end="+s.liveEnd));}return read(screen,s->!s.liveRunning && !s.busy);},length>16L*1024*1024?600000:240000,"Generic sender retires");
            assertEquals(read(screen,s->s.state+" / "+s.notice+" / bytes="+s.liveProgress),PrivateLibrarySession.LiveEnd.ACK,read(screen,s->s.liveEnd));final var peer=response(nonce,"done");
            assertTrue(peer.optString("error"),peer.getBoolean("ack"));assertPeerRetired(peer);if(peer.has("filename"))assertEquals("shared-file.bin",peer.getString("filename"));assertEquals(length,peer.getLong("length"));assertEquals(digest,peer.getString("sha256"));
            tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.OPAQUE);assertOpaqueOrigin(screen,true);
            tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }
    }
    }
    @NativeTorLiveCase
    @Test public void generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute()throws Exception {
        try(final var screen=open();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimit(screen,128);
            receive(screen,"opaque",128*1024*1024,true,false,true);
            final long length=read(screen,s->s.item.length());final String digest=crypto.crab.app.purl.DeviceTestDigest.hex(read(screen,s->s.item.digest()));
            tap(screen,R.id.live_send);state(screen,PrivateLibrarySession.State.LIVE);route(screen,true);start(screen);
            await(()->read(screen,s->!s.liveCode.isEmpty() || !s.liveRunning),60000,"Original Tor generic sender code");
            final String code=read(screen,s->s.liveCode);assertFalse(code.isEmpty());final String nonce=peer("receive","opaque",(int)length,code);
            await(()->read(screen,s->!s.liveRunning && !s.busy),LARGE_TOR_WAIT_MS,"Original Tor generic sender retirement");
            assertEquals(PrivateLibrarySession.LiveEnd.ACK,read(screen,s->s.liveEnd));final var host=response(nonce,"done");
            assertTrue(host.optString("error"),host.getBoolean("ack"));assertPeerRetired(host);assertEquals(length,host.getLong("length"));assertEquals(digest,host.getString("sha256"));
            tap(screen,R.id.live_back);state(screen,PrivateLibrarySession.State.OPAQUE);tap(screen,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
        }
    }
    @After public void cleanup()throws Exception {
        try{await(()->{final var f=PrivateLibrarySession.class.getDeclaredField("active");f.setAccessible(true);return f.get(null)==null;},30000,"Original library owner retired");}
        finally{
            try{for(final var file:ownedControls)if(file.exists())assertTrue("Owned ephemeral peer control removed",file.delete());}
            finally{finishProbe();}
        }
    }
}
