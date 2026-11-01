package crypto.crab.app.purl.ui.addressbook;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferDatabaseFixture;
import crypto.crab.app.purl.model.BookmarkTransferCodec;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.BookmarkTransferRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class BookmarkTransferDeviceTest {
    private Context context;
    private File directory;
    private RealmConfiguration previous,configuration;
    private BookmarkTransferCoordinator owner;
    private String token;
    @Before public void setUp()throws Exception{
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory=Files.createTempDirectory(context.getCacheDir().toPath(),"p039-provider-").toFile();
        previous=Realm.getDefaultConfiguration();configuration=BookmarkTransferDatabaseFixture.configuration(directory,"fixture.realm");Realm.setDefaultConfiguration(configuration);
        call("reset",null);owner=BookmarkTransferCoordinator.get(context);token=owner.create().token;
    }
    @After public void tearDown()throws Exception{
        owner.cancel(token);call("release",null);await(()->!owner.snapshot(token).busy,"Worker release");
        Realm.setDefaultConfiguration(previous);Realm.deleteRealm(configuration);
        final var files=directory.listFiles();if(files!=null)for(final var file:files)file.delete();directory.delete();call("reset",null);
    }
    @Test public void immutableProviderSnapshotSelectionAndAtomicApplication()throws Exception{
        final var a=row("a","original",Long.MIN_VALUE);final var b=row("b","second",Long.MAX_VALUE);
        source(a,b);assertTrue(owner.chooseImport(token));assertTrue(owner.read(token,BookmarkTransferProvider.uri("source")));
        awaitState(BookmarkTransferCoordinator.State.PREVIEW);assertEquals(2,owner.snapshot(token).preview.counts[0]);
        source(row("replacement","mutated",50));owner.select(token,1,false);
        assertTrue(owner.apply(token));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        assertEquals(1,owner.snapshot(token).added);assertEquals("original",UrlRecordDao.findByUrl(a.url).name);
        assertEquals(Long.MIN_VALUE,UrlRecordDao.findByUrl(a.url).timestamp);assertNull(UrlRecordDao.findByUrl(b.url));
        assertNull(UrlRecordDao.findByUrl(row("replacement","x",0).url));assertEquals(0,ownedStages());
    }
    @Test public void lateConflictRefreshRequiresExplicitConfirmationAndKeepsExcludedRowsExcluded()throws Exception{
        final var a=row("a","a",1);final var b=row("b","b",2);final var excluded=row("excluded","same",3);
        UrlRecordDao.importNew(Collections.singletonList(excluded));source(a,b,excluded);
        owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("source"));awaitState(BookmarkTransferCoordinator.State.PREVIEW);
        UrlRecordDao.deleteAddress(excluded.url);UrlRecordDao.importNew(Collections.singletonList(b));
        owner.apply(token);awaitState(BookmarkTransferCoordinator.State.PREVIEW);
        final var snapshot=owner.snapshot(token);assertTrue(snapshot.refreshed);assertNull(UrlRecordDao.findByUrl(a.url));
        assertEquals(BookmarkTransferPreview.Status.SAVED,snapshot.preview.statuses.get(2));
        owner.select(token,2,true);assertFalse(owner.snapshot(token).selected[2]);
        assertTrue(owner.apply(token));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        assertNotNull(UrlRecordDao.findByUrl(a.url));assertNull(UrlRecordDao.findByUrl(excluded.url));
    }
    @Test public void blockedProviderCancelRetainsAdmissionAndNeverPublishesLatePreview()throws Exception{
        source(row("a","a",1));owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("blocked"));
        await(()->call("status",null).getInt("opened")==1,"Blocked provider opened");owner.cancel(token);
        assertEquals(BookmarkTransferCoordinator.State.CANCELLED,owner.snapshot(token).state);
        assertFalse(owner.chooseImport(token));assertEquals(1,call("status",null).getInt("opened"));
        call("release",null);await(()->!owner.snapshot(token).busy,"Cancelled worker returned");
        await(()->call("status",null).getInt("closed")>=1,"Worker-owned source closed");
        assertEquals(BookmarkTransferCoordinator.State.CANCELLED,owner.snapshot(token).state);assertNull(owner.snapshot(token).preview);
        assertEquals(0,ownedStages());assertNull(UrlRecordDao.findByUrl(row("a","a",1).url));
    }
    @Test public void completeAllBookExportRoundTripsAndProviderOpenFailureIsVisible()throws Exception{
        // A small isolated cache makes the actual worker's cleanup order deterministic within 64 entries.
        context=new android.content.ContextWrapper(context){@Override public File getCacheDir(){return directory;}};
        final var constructor=BookmarkTransferCoordinator.class.getDeclaredConstructor(Context.class);constructor.setAccessible(true);
        owner=constructor.newInstance(context);token=owner.create().token;
        final var unrelated=new File(directory,"unrelated-cache-value.txt");final var orphan=new File(directory,"purl-bookmarks-orphan.json");
        Files.write(unrelated.toPath(),new byte[]{42});Files.write(orphan.toPath(),new byte[]{1});
        final var a=row("a","🦀",1);final var b=row("b","b",2);UrlRecordDao.importNew(Arrays.asList(a,b));
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);assertEquals(0,call("status",null).getInt("opened"));
        assertFalse("Owned orphan removed",orphan.exists());assertArrayEquals("Unrelated cache preserved",new byte[]{42},Files.readAllBytes(unrelated.toPath()));
        owner.write(token,BookmarkTransferProvider.uri("destination"));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        await(()->call("status",null).getInt("closed")>=1,"Destination closed");
        final var doc=BookmarkTransferCodec.read(new ByteArrayInputStream(call("output",null).getByteArray("bytes")));
        assertEquals(2,doc.records.size());assertTrue(a.sameFields(doc.records.get(0)));assertTrue(b.sameFields(doc.records.get(1)));assertEquals(0,ownedStages());
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);owner.write(token,BookmarkTransferProvider.uri("fail"));
        awaitState(BookmarkTransferCoordinator.State.FAILED);assertEquals(BookmarkTransferCoordinator.Failure.PROVIDER,owner.snapshot(token).failure);assertEquals(0,ownedStages());
        assertArrayEquals(new byte[]{42},Files.readAllBytes(unrelated.toPath()));
    }
    @Test public void malformedOversizedAndCancelledPickerDoNotWrite()throws Exception{
        for(final boolean oversized:new boolean[]{false,true}){
            final var extras=new Bundle();extras.putByteArray("bytes","{broken".getBytes(StandardCharsets.UTF_8));
            if(oversized)call("oversize",null);else call("source",extras);
            owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("source"));awaitState(BookmarkTransferCoordinator.State.FAILED);
            assertEquals(BookmarkTransferCoordinator.Failure.FORMAT,owner.snapshot(token).failure);
            assertTrue(UrlRecordDao.transferOccupancy(Collections.singletonList(row("a","a",1))).isEmpty());assertEquals(0,ownedStages());
        }
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);final int opens=call("status",null).getInt("opened");
        owner.cancel(token);await(()->!owner.snapshot(token).busy,"Picker cancellation cleanup");assertEquals(opens,call("status",null).getInt("opened"));assertEquals(0,ownedStages());
    }
    @Test public void realPickerEntryIsLocalOnlyAndRotationDoesNotReplayOrApply()throws Exception{
        final var seen=new AtomicReference<Intent>();
        final var launches=new java.util.concurrent.atomic.AtomicInteger();
        source(row("a","a",1));
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())){
                    seen.set(intent);launches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(BookmarkTransferProvider.uri("source")));
                }return null;
            }
        };
        final var instrumentation=InstrumentationRegistry.getInstrumentation();instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->{
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            BoundedActivityAction.onActivity(scenario,activity->assertTrue(activity.findViewById(R.id.transfer_import).performClick()));
            await(()->seen.get()!=null,"Picker entry");assertTrue(seen.get().getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
            assertTrue(seen.get().hasCategory(Intent.CATEGORY_OPENABLE));assertEquals("application/json",seen.get().getType());
            awaitState(BookmarkTransferCoordinator.State.PREVIEW);final var preview=owner.snapshot(token).preview;
            scenario.recreate();assertEquals(1,launches.get());assertSame(preview,owner.snapshot(token).preview);
            assertEquals(1,call("status",null).getInt("opened"));assertNull(UrlRecordDao.findByUrl(row("a","a",1).url));
            BoundedActivityAction.onActivity(scenario,activity->assertTrue(activity.findViewById(R.id.transfer_apply).isEnabled()));
        }finally{instrumentation.removeMonitor(monitor);}
    }
    @Test public void addressBookTransferEntryIsReachable()throws Exception{
        final var seen=new AtomicReference<Intent>();
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(intent.getComponent()!=null&&BookmarkTransferActivity.class.getName().equals(intent.getComponent().getClassName())){
                    seen.set(intent);return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null);
                }return null;
            }
        };
        final var instrumentation=InstrumentationRegistry.getInstrumentation();instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(AddressBookActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->assertTrue(activity.findViewById(R.id.bookmark_transfer).performClick()));
            await(()->seen.get()!=null,"Address Book transfer entry");assertEquals(context.getPackageName(),seen.get().getComponent().getPackageName());
        }finally{instrumentation.removeMonitor(monitor);}
    }
    @Test public void shortScreenVisibleSelectionImportsOnlyOneAcrossLocales()throws Exception{
        // Root also selects this exact method on its owned 800x320dp guest profile.
        final var a=row("visible-a","visible first",1);final var b=row("visible-b","visible second",2);
        source(a,b);
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var launches=new java.util.concurrent.atomic.AtomicInteger();
        final String oldLanguage=SharedPreferencesUtils.getAppLanguage(context);
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())){
                    launches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(BookmarkTransferProvider.uri("source")));
                }return null;
            }
        };
        instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->{
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            onView(withId(R.id.transfer_import)).perform(scrollTo()).check(matches(isDisplayed())).perform(click());
            awaitState(BookmarkTransferCoordinator.State.PREVIEW);
            final var preview=owner.snapshot(token).preview;
            for(final String[] language:new String[][]{{"en","Bookmark transfer"},{"cs","Přenos záložek"},
                    {"es","Transferir marcadores"},{"ru","Перенос закладок"}}){
                SharedPreferencesUtils.setAppLanguage(context,language[0]);scenario.recreate();
                onView(withId(R.id.transfer_title_text)).perform(scrollTo()).check(matches(isDisplayed())).check(matches(withText(language[1])));
                assertSame(preview,owner.snapshot(token).preview);
            }
            assertEquals(1,launches.get());assertEquals(1,call("status",null).getInt("opened"));
            for(final int index:new int[]{0,1}){
                onView(withId(R.id.transfer_rows)).perform(scrollTo()).check(matches(isDisplayed()));
                BoundedActivityAction.onActivity(scenario,activity->{
                    final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                    assertTrue(list.getHeight()>0);
                    ((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(index,0);
                });
                onView(allOf(withId(R.id.transfer_row_detail),withTagValue(equalTo(index))))
                        .check(matches(isDisplayed())).check(matches(withText(containsString(index==0?a.name+"\n"+a.url:b.name+"\n"+b.url))));
                onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(index))))
                        .perform(scrollTo()).check(matches(isDisplayed())).perform(click());
            }
            logApplyGeometry(scenario,"before-disabled-scroll");
            try{
                onView(withId(R.id.transfer_apply)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).check(matches(not(isEnabled())));
                logApplyGeometry(scenario,"after-disabled-scroll");
            }catch(RuntimeException|Error failure){
                try{logApplyGeometry(scenario,"failed-disabled-scroll");}
                catch(RuntimeException|Error diagnosticFailure){android.util.Log.e("P039Reachability","Geometry capture failed",diagnosticFailure);}
                throw failure;
            }
            assertFalse(owner.snapshot(token).selected[0]);assertFalse(owner.snapshot(token).selected[1]);
            assertFalse(owner.apply(token));assertNull(UrlRecordDao.findByUrl(a.url));assertNull(UrlRecordDao.findByUrl(b.url));
            onView(withId(R.id.transfer_rows)).perform(scrollTo()).check(matches(isDisplayed()));
            BoundedActivityAction.onActivity(scenario,activity->{
                final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                ((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(0,0);
            });
            onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(0)))).perform(scrollTo()).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.transfer_apply)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).check(matches(isEnabled())).perform(click());
            awaitState(BookmarkTransferCoordinator.State.COMPLETE);
            assertEquals(1,owner.snapshot(token).added);assertEquals(a.name,UrlRecordDao.findByUrl(a.url).name);
            assertEquals(1,UrlRecordDao.findByUrl(a.url).timestamp);assertNull(UrlRecordDao.findByUrl(b.url));
        }finally{instrumentation.removeMonitor(monitor);SharedPreferencesUtils.setAppLanguage(context,oldLanguage);}
    }
    /** Clear pins Apply in a bar outside the ScrollView (always reachable); Zorro keeps it inside, where scrollTo applies. */
    private static androidx.test.espresso.ViewAction scrollWhenScrollable(){
        return new androidx.test.espresso.ViewAction(){
            @Override public org.hamcrest.Matcher<android.view.View> getConstraints(){return org.hamcrest.Matchers.<android.view.View>any(android.view.View.class);}
            @Override public String getDescription(){return "scroll to the view only when it is inside a ScrollView";}
            @Override public void perform(androidx.test.espresso.UiController controller,android.view.View view){
                for(android.view.ViewParent parent=view.getParent();parent!=null;parent=parent.getParent())
                    if(parent instanceof android.widget.ScrollView){androidx.test.espresso.action.ViewActions.scrollTo().perform(controller,view);return;}
            }
        };
    }
    private void logApplyGeometry(ActivityScenario<BookmarkTransferActivity> scenario,String phase){
        BoundedActivityAction.onActivity(scenario,activity->{
            final var snapshot=owner.snapshot(token);int selected=0;
            if(snapshot.selected!=null)for(final boolean value:snapshot.selected)if(value)selected++;
            final android.view.View apply=activity.findViewById(R.id.transfer_apply);
            final android.widget.ScrollView scroll=activity.findViewById(R.id.transfer_scroll);
            final var clipped=new android.graphics.Rect();final boolean visible=apply.getGlobalVisibleRect(clipped);
            final int[] position=new int[2];apply.getLocationOnScreen(position);
            final var full=new android.graphics.Rect(position[0],position[1],position[0]+apply.getWidth(),position[1]+apply.getHeight());
            final var viewport=new android.graphics.Rect();scroll.getGlobalVisibleRect(viewport);
            final var window=new android.graphics.Rect();apply.getWindowVisibleDisplayFrame(window);
            final var focus=activity.getCurrentFocus();
            final var configuration=activity.getResources().getConfiguration();
            android.util.Log.i("P039Reachability",phase+" state="+snapshot.state+" selected="+selected
                    +" screenDp="+configuration.screenWidthDp+"x"+configuration.screenHeightDp
                    +" fontScale="+configuration.fontScale+" orientation="+configuration.orientation
                    +" applyVisibility="+apply.getVisibility()+" enabled="+apply.isEnabled()+" shown="+apply.isShown()
                    +" full="+full+" clipped="+clipped+" visible="+visible+" window="+window
                    +" scrollViewport="+viewport+" scrollY="+scroll.getScrollY()+" scrollHeight="+scroll.getHeight()
                    +" padding="+scroll.getPaddingLeft()+","+scroll.getPaddingTop()+","+scroll.getPaddingRight()+","+scroll.getPaddingBottom()
                    +" childHeight="+scroll.getChildAt(0).getHeight()+" focus="+(focus==null?"none":focus.getClass().getSimpleName()+"#"+focus.getId()));
        });
    }
    @Test public void missingRetainedSessionShowsUncertaintyWithoutReplaying()throws Exception{
        try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->{
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);field.set(activity,"lost-process-session");}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario,activity->{
                assertEquals(activity.getString(R.string.transfer_lost),((TextView)activity.findViewById(R.id.transfer_info)).getText().toString());
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            assertEquals(0,call("status",null).getInt("opened"));assertFalse(owner.snapshot(token).busy);
        }
    }
    @Test public void copyOwnsNullOpenReadWriteFlushAndCloseFailures()throws Exception{
        for(final String mode:new String[]{"null-input","null-output","read","write","flush","close"}){
            final var session=new BookmarkTransferCoordinator.Session();final boolean[]closed={false,false};
            final InputStream input=new ByteArrayInputStream(new byte[]{1}){
                @Override public synchronized int read(byte[] bytes,int offset,int length){if(mode.equals("read"))throw new IllegalStateException("Synthetic read");return super.read(bytes,offset,length);}
                @Override public void close()throws IOException{closed[0]=true;super.close();}
            };
            final OutputStream output=new ByteArrayOutputStream(){
                @Override public synchronized void write(byte[] bytes,int offset,int length){if(mode.equals("write"))throw new IllegalStateException("Synthetic write");super.write(bytes,offset,length);}
                @Override public void flush()throws IOException{if(mode.equals("flush"))throw new IOException("Synthetic flush");}
                @Override public void close()throws IOException{closed[1]=true;if(mode.equals("close"))throw new IOException("Synthetic close");}
            };
            try{BookmarkTransferCoordinator.copy(session,()->mode.equals("null-input")?null:input,()->mode.equals("null-output")?null:output);fail();}
            catch(IOException|IllegalStateException expected){}
            if(!mode.equals("null-input"))assertTrue(closed[0]);if(!mode.startsWith("null"))assertTrue(closed[1]);
        }
    }
    private void source(BookmarkTransferRecord...rows)throws Exception{
        final var bytes=new ByteArrayOutputStream();try(final var writer=BookmarkTransferCodec.writer(bytes)){
            BookmarkTransferCodec.start(writer);for(int i=0;i<rows.length;i++)BookmarkTransferCodec.writeRecord(writer,rows[i],i!=0);BookmarkTransferCodec.finish(writer);
        }
        final var extras=new Bundle();extras.putByteArray("bytes",bytes.toByteArray());call("source",extras);
    }
    private Bundle call(String method,Bundle extras){return context.getContentResolver().call(BookmarkTransferProvider.uri("source"),method,null,extras);}
    private void awaitState(BookmarkTransferCoordinator.State state)throws Exception{await(()->owner.snapshot(token).state==state&&!owner.snapshot(token).busy,"Transfer state "+state);}
    private static void await(BooleanSupplier condition,String message)throws Exception{final long deadline=SystemClock.elapsedRealtime()+10000;while(!condition.getAsBoolean()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(25);assertTrue(message,condition.getAsBoolean());}
    private int ownedStages(){final var files=context.getCacheDir().listFiles((dir,name)->name.startsWith("purl-bookmarks-")&&name.endsWith(".json"));return files==null?0:files.length;}
    private static BookmarkTransferRecord row(String path,String name,long timestamp){return new BookmarkTransferRecord("https://example.invalid/"+path,name,null,"",timestamp,true);}
}
